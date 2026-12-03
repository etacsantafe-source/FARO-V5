package ar.com.faro.v5.app

import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import java.nio.file.Path

internal sealed interface V2RuntimeHealth {
    data class Verified(val generationId: String) : V2RuntimeHealth
    data object Blocked : V2RuntimeHealth
}

internal interface V2RuntimeGraph : AutoCloseable {
    val generationId: String
    val hasWorkspace: Boolean
    fun isHealthy(): Boolean
}

internal fun interface V2RuntimeOpener {
    fun open(staged: StagedStorageGeneration): V2RuntimeGraph
}

/** Isolated post-switch V2 health. Does not publish pointers, replay or admit writes. */
internal class FaroV5V2RecoveryRuntimeHealthOwner(
    private val layout: FileStorageGenerationLayout,
    private val journal: BootstrapJournalPort,
    private val pointer: ActiveGenerationPointerPort,
    private val quiescence: MaterialWriteQuiescencePort,
    private val opener: V2RuntimeOpener,
    private val acquireCanonicalLease: (() -> FileDevRootLease)? = null,
) {
    fun verify(id: MaintenanceOperationId): V2RuntimeHealth {
        val lease = try {
            acquireCanonicalLease?.invoke()
        } catch (failure: Throwable) {
            if (failure is InterruptedException) Thread.currentThread().interrupt()
            return V2RuntimeHealth.Blocked
        }

        fun retain(root: FileDevRootLease, failure: Throwable) {
            try {
                root.quarantineAfterUnverifiedClose(failure)
            } catch (quarantine: Throwable) {
                if (failure !== quarantine) failure.addSuppressed(quarantine)
            }
        }

        return try {
            val result = quiescence.withMaterialWritesQuiesced(id) {
                lease?.requireLive()
                val entry = journal.read(id)
                    ?: return@withMaterialWritesQuiesced V2RuntimeHealth.Blocked
                // The complete pointer is the authority: generation ID alone
                // misses ABA when a switch leaves and re-enters the same ID.
                val pointerBefore = pointer.read()
                    ?: return@withMaterialWritesQuiesced V2RuntimeHealth.Blocked
                if (entry.kind != MaintenanceOperationKind.RESTORE ||
                    entry.previousGenerationId == null ||
                    entry.phase !in setOf(BootstrapPhase.SWITCHED, BootstrapPhase.HEALTH_VERIFIED) ||
                    entry.materialWritesAccepted ||
                    pointerBefore.generationId != entry.targetGenerationId ||
                    journal.pending().any { it.operationId != id }
                ) return@withMaterialWritesQuiesced V2RuntimeHealth.Blocked

                val staged = layout.requireStaged(entry.targetGenerationId)
                if (ExistingGenerationFormatReader.requireAndRead(staged) !=
                        GenerationStoreFormat.WORKSPACE_V2 ||
                    pointer.read() != pointerBefore
                ) return@withMaterialWritesQuiesced V2RuntimeHealth.Blocked

                lease?.requireLive()
                val observed = opener.open(staged).use { graph ->
                    if (graph.generationId != entry.targetGenerationId.value ||
                        !graph.hasWorkspace ||
                        !graph.isHealthy() ||
                        pointer.read() != pointerBefore ||
                        journal.read(id) != entry) V2RuntimeHealth.Blocked
                    else V2RuntimeHealth.Verified(entry.targetGenerationId.value)
                }
                // The closes above are part of admission, not cleanup after Verified.
                lease?.requireLive()
                if (lease != null && (pointer.read() != pointerBefore || journal.read(id) != entry))
                    V2RuntimeHealth.Blocked
                else observed
            }
            lease?.requireLive()
            lease?.close()
            result
        } catch (failure: Throwable) {
            if (failure is InterruptedException) Thread.currentThread().interrupt()
            if (lease != null) {
                val terminal = FaroV5ActiveGenerationGraphOwner.terminalDevClose(failure, lease)
                if (terminal != null) retain(lease, terminal)
                else try {
                    lease.requireLive()
                    lease.close()
                } catch (release: Throwable) {
                    if (failure !== release) failure.addSuppressed(release)
                    retain(lease, failure)
                }
            }
            V2RuntimeHealth.Blocked
        }
    }

    companion object {
        fun canonical(
            storageRoot: Path,
            layout: FileStorageGenerationLayout,
            journal: BootstrapJournalPort,
            pointer: ActiveGenerationPointerPort,
            gate: MaterialWriteGate,
        ): FaroV5V2RecoveryRuntimeHealthOwner {
            val sharedGate = gate as? SingleProcessMaterialWriteGate
                ?: error("F2 diagnostic requires the shared single-process gate")
            val root = storageRoot.toRealPath()
            return FaroV5V2RecoveryRuntimeHealthOwner(
                layout, journal, pointer, MaterialWriteGateQuiescence(sharedGate),
                V2RuntimeOpener { staged ->
                    check(staged.directory.toRealPath().parent == root.resolve("generations"))
                    // Inspect live committed WAL, never reopen as STAGED or change admission.
                    val graph = FaroV5GenerationStoreGraph.openActiveV2ForF2HealthWithVerifiedPartialClose(
                        staged, CanonicalPreparedPlanEnvelopeVerifier, sharedGate,
                    )
                    object : V2RuntimeGraph {
                        override val generationId get() = graph.generationId
                        override val hasWorkspace get() = graph.workspace != null
                        override fun isHealthy() = graph.verifyHealthy()
                        override fun close() = graph.closeVerifiedDev()
                    }
                },
                acquireCanonicalLease = { FileDevRootLease.acquire(root, sharedGate) },
            )
        }
    }
}
