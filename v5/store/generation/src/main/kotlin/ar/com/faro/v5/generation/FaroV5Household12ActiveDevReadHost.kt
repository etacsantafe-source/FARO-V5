package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.store.reality.RealityHousehold12PurchaseReceiptRows
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path

/** Root-pinned DEV read host. No SQL12 promotion, Apply or production authority. */
internal class FaroV5Household12ActiveDevReadHost private constructor(
    private val graph: FaroV5GenerationStoreGraph,
    private val gate: MaterialWriteGate,
    private val rootLease: FileDevRootLease,
    private val isCurrent: () -> Boolean,
) : AutoCloseable {
    @Volatile private var closed = false

    fun readPurchaseReceipts(): RealityHousehold12PurchaseReceiptRows? = gate.withMaterialWrite {
        if (closed || !isCurrent()) return@withMaterialWrite null
        val read = runCatching { graph.reality.snapshotActiveHousehold12RowsForTrustedHost() }.getOrNull()
        read?.takeIf { !closed && isCurrent() }
    }

    override fun close() = gate.withQuiescedMaterialWrites {
        if (!closed) {
            try {
                graph.closeVerifiedDev()
                // File-key checks MUST precede release, including after a prior failed read.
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
            expected: ActiveGenerationPointer,
            gate: MaterialWriteGate,
            ownerAdmission: () -> Boolean,
            planVerifier: PreparedPlanEnvelopeVerificationPort? = null,
        ): FaroV5Household12ActiveDevReadHost {
            check(ownerAdmission() && Files.isDirectory(storageRoot, NOFOLLOW_LINKS)) {
                "Reality12 ACTIVE DEV admission denied"
            }
            // Acquire WRITE before entering READ. A wrapped/custom gate has no shared lease contract.
            val concreteGate = gate as? SingleProcessMaterialWriteGate
                ?: error("Reality12 DEV root lease requires the shared single-process gate")
            val root = storageRoot.toRealPath()
            val lease = try {
                FileDevRootLease.acquire(root, concreteGate)
            } catch (occupied: OverlappingFileLockException) {
                throw IllegalStateException("DEV root is already leased", occupied)
            }
            var openingStarted = false
            var opened: FaroV5GenerationStoreGraph? = null
            try {
                return gate.withMaterialWrite {
                    val pointer = FileActiveGenerationPointer(root)
                    val fence = {
                        runCatching {
                            lease.requireLiveForMaterialAdmission()
                            ownerAdmission() && pointer.read() == expected
                        }.getOrDefault(false)
                    }
                    check(fence()) { "Reality12 ACTIVE DEV pointer is no longer current" }
                    val canonical = FileStorageGenerationLayout(root).requireStaged(expected.generationId)
                    check(canonical.directory.toRealPath() == canonical.directory) {
                        "Reality12 stage path is aliased"
                    }
                    openingStarted = true
                    opened = FaroV5GenerationStoreGraph.openActiveHousehold12ForHeldDevHost(
                        canonical, gate, fence, planVerifier,
                    )
                    check(fence()) { "Reality12 ACTIVE DEV selection drifted during open" }
                    FaroV5Household12ActiveDevReadHost(checkNotNull(opened), gate, lease, fence)
                }
            } catch (failure: Throwable) {
                try {
                    val graph = opened
                    if (graph != null) {
                        graph.closeVerifiedDev()
                        lease.requireLive()
                        lease.close()
                    } else if (openingStarted) {
                        // The opener may have touched SQLite before throwing; no false safe release.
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
