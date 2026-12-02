package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.store.reality.RealityHousehold13CompensationRows
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Isolated read-only SQL13/Evidence2 DEV host; no generation selection or Apply grant. */
internal class FaroV5Household13ActiveDevReadHost private constructor(
    private val graph: FaroV5GenerationStoreGraph,
    private val gate: MaterialWriteGate,
    private val rootLease: FileDevRootLease,
    private val live: () -> Boolean,
) : AutoCloseable {
    @Volatile private var closed = false

    fun readHistory(): RealityHousehold13CompensationRows? = gate.withMaterialWrite {
        if (closed || !live()) return@withMaterialWrite null
        val rows = runCatching { graph.reality.snapshotActiveHousehold13RowsForTrustedHost() }.getOrNull()
        rows?.takeIf { !closed && live() }
    }

    override fun close() = gate.withQuiescedMaterialWrites {
        if (!closed) {
            try {
                graph.closeVerifiedDev()
                rootLease.requireLive()
                rootLease.close()
                closed = true
            } catch (failure: Throwable) {
                try {
                    rootLease.quarantineAfterUnverifiedClose(failure)
                } catch (quarantine: Throwable) {
                    if (quarantine !== failure) failure.addSuppressed(quarantine)
                }
                throw failure
            }
        }
    }

    companion object {
        fun reopen(
            storageRoot: Path,
            selected: ActiveGenerationPointer,
            gate: MaterialWriteGate,
            ownerAdmission: () -> Boolean,
            planVerifier: PreparedPlanEnvelopeVerificationPort? = null,
        ): FaroV5Household13ActiveDevReadHost {
            check(ownerAdmission() && Files.isDirectory(storageRoot, NOFOLLOW_LINKS)) {
                "Reality13 ACTIVE DEV admission denied"
            }
            val concreteGate = gate as? SingleProcessMaterialWriteGate
                ?: error("Reality13 DEV root lease requires the shared single-process gate")
            val root = storageRoot.toRealPath()
            val lease = try {
                FileDevRootLease.acquire(root, concreteGate)
            } catch (occupied: OverlappingFileLockException) {
                throw IllegalStateException("Reality13 DEV root already leased", occupied)
            }
            var openingStarted = false
            var opened: FaroV5GenerationStoreGraph? = null
            try {
                return gate.withMaterialWrite {
                    val pointer = FileActiveGenerationPointer(root)
                    val fence = {
                        runCatching {
                            lease.requireLiveForMaterialAdmission()
                            ownerAdmission() && pointer.read() == selected
                        }.getOrDefault(false)
                    }
                    check(fence()) { "Reality13 selected full pointer changed" }
                    val stage = FileStorageGenerationLayout(root).requireStaged(selected.generationId)
                    check(stage.directory.toRealPath() == stage.directory) { "Reality13 aliased generation" }
                    openingStarted = true
                    opened = FaroV5GenerationStoreGraph.openActiveHousehold13ForHeldDevHost(
                        stage, gate, fence, planVerifier,
                    )
                    check(fence()) { "Reality13 selection drifted during open" }
                    FaroV5Household13ActiveDevReadHost(checkNotNull(opened), gate, lease, fence)
                }
            } catch (failure: Throwable) {
                try {
                    val graph = opened
                    if (graph != null) {
                        graph.closeVerifiedDev()
                        lease.requireLive()
                        lease.close()
                    } else if (openingStarted) {
                        lease.quarantineAfterUnverifiedClose(failure)
                    } else lease.close()
                } catch (cleanup: Throwable) {
                    try {
                        lease.quarantineAfterUnverifiedClose(cleanup)
                    } catch (quarantine: Throwable) {
                        if (quarantine !== cleanup) cleanup.addSuppressed(quarantine)
                    }
                    if (cleanup !== failure) failure.addSuppressed(cleanup)
                }
                throw failure
            }
        }
    }
}
