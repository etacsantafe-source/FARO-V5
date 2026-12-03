package ar.com.faro.v5.generation

import ar.com.faro.v5.evidence.CommercialEvidenceStore
import ar.com.faro.v5.evidence.WebEvidenceStore
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.maintenance.StorageGenerationDescriptor
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import java.nio.file.Path

/**
 * Explicit, NOT YET WIRED, fresh V2 stage owner for future recovery/restore.
 *
 * This only prepares and verifies an isolated generation. It does not move the
 * authoritative pointer, import a backup, create a conversation, or register a
 * runtime with CompositionRoot. Material backup/cutover belongs to A1.3c.
 *
 * Crash/failure leaves the unactivated directory in quarantine for explicit
 * lifecycle reconciliation; NEVER auto-deletes an unknown partial database.
 */
class FaroV5WorkspaceV2StageOwner internal constructor(
    storageRoot: Path,
    private val afterMaterialized: (String) -> Unit,
) {
    constructor(storageRoot: Path) : this(storageRoot, {})

    private val pointer = FileActiveGenerationPointer(storageRoot)
    private val layout = FileStorageGenerationLayout(storageRoot)

    /**
     * A5: create one NEW quarantined five-owner Reality8 generation.
     * No active pointer publication, migration of ACTIVE7, data deletion or
     * implicit recovery of a partially initialized target is permitted.
     *
     * Pointer ABA, even a switch-away-and-back, invalidates this attempt.
     * Failure leaves the candidate staged for explicit owner reconciliation.
     */
    @Synchronized
    fun stageFreshPlanning8AndVerify(
        descriptor: StorageGenerationDescriptor,
    ): StagedStorageGeneration {
        val initialPointer = pointer.read()
        check(initialPointer?.generationId != descriptor.generationId) {
            "Planning8 fresh staging must never target the active generation"
        }
        val candidate = stageFreshAndVerify(descriptor, verified = true)
        check(pointer.read() == initialPointer) {
            "Active generation changed during fresh five-owner staging"
        }
        FaroV5GenerationStoreGraph.openValidatedV2PlanningStage8(candidate, verifiedDevPartialClose = true)
            .useVerifiedStagedOwner(close = FaroV5GenerationStoreGraph::closeVerifiedDev) { graph ->
            check(graph.workspace != null &&
                graph.reality.maintenance.inspect().schemaVersion == 8 &&
                graph.verifyHealthy()) {
                "Fresh STAGED Reality8 failed exact five-owner validation"
            }
        }
        check(pointer.read() == initialPointer) {
            "Active generation changed during quarantined Reality8 upgrade"
        }
        return candidate
    }

    @Synchronized
    fun stageFreshAndVerify(descriptor: StorageGenerationDescriptor): StagedStorageGeneration =
        stageFreshAndVerify(descriptor, verified = false)

    private fun <T : AutoCloseable> T.materialize(verified: Boolean, name: String) {
        if (verified) useVerifiedStagedOwner { afterMaterialized(name) }
        else use { afterMaterialized(name) }
    }

    private fun stageFreshAndVerify(
        descriptor: StorageGenerationDescriptor, verified: Boolean,
    ): StagedStorageGeneration {
        check(pointer.read()?.generationId != descriptor.generationId) {
            "active generation cannot be restaged as V2"
        }
        val staged = layout.stageWorkspaceV2(descriptor)
        val directory = staged.directory

        // These constructors are the sole explicit initializers for a NEW,
        // marker-bound V2 generation; every store is closed before verification.
        // A partial stage after crash is NOT implicitly resumed or overwritten.
        RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString()).materialize(verified, GenerationStoreFiles.REALITY)
        CommercialEvidenceStore(
            directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString()
        ).materialize(verified, GenerationStoreFiles.COMMERCIAL_EVIDENCE)
        WebEvidenceStore(
            directory.resolve(GenerationStoreFiles.WEB_EVIDENCE).toString()
        ).materialize(verified, GenerationStoreFiles.WEB_EVIDENCE)
        AuxiliaryDeliveryStore(
            directory.resolve(GenerationStoreFiles.AUXILIARY).toString()
        ).materialize(verified, GenerationStoreFiles.AUXILIARY)
        ConversationWorkspaceStore(
            directory.resolve(GenerationStoreFiles.WORKSPACE).toString()
        ).materialize(verified, GenerationStoreFiles.WORKSPACE)

        val verify: (FaroV5GenerationStoreGraph) -> Unit = { graph ->
            check(graph.verifyHealthy() && graph.workspace?.snapshot()?.revision == 0L) {
                "fresh V2 generation failed five-store verification"
            }
        }
        if (verified) FaroV5GenerationStoreGraph.openValidatedV2ForFreshDevStage(staged)
            .useVerifiedStagedOwner(close = FaroV5GenerationStoreGraph::closeVerifiedDev, block = verify)
        else FaroV5GenerationStoreGraph.openValidatedV2(staged).use(verify)
        check(pointer.read()?.generationId != descriptor.generationId) {
            "V2 target became active unexpectedly during isolated staging"
        }
        return staged
    }
}

/** Keep uncertain resources and primary failures reachable until the root owner decides quarantine. */
internal fun <T : AutoCloseable, R> T.useVerifiedStagedOwner(
    close: (T) -> Unit = { it.close() },
    block: (T) -> R,
): R {
    var primary: Throwable? = null
    try {
        return block(this)
    } catch (failure: Throwable) {
        primary = failure
        throw failure
    } finally {
        try {
            close(this)
        } catch (failure: Throwable) {
            val original = primary
            val terminal = if (failure === original) StoreCloseUnverified(
                IllegalStateException("close repeated the primary staging failure"), this,
            ) else failure.terminalUnverifiedDevClose(this) ?: StoreCloseUnverified(failure, this)
            if (original == null) throw terminal
            if (terminal !== original) original.addSuppressed(terminal)
            throw original.terminalUnverifiedDevClose(this) ?: terminal
        }
    }
}
