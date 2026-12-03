package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.kernel.contracts.suppressResourceClose
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.ActiveGenerationPointerPort
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapJournalPort
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.GenerationReplayFencePort
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Path
import java.util.IdentityHashMap

/** DEV closed-host lease. Mutating delegates recheck at each durable boundary. */
internal class FaroV5DevCutoverLeaseFence private constructor(
    private val gate: SingleProcessMaterialWriteGate,
    private val lease: FileDevRootLease,
    private val closedDevHost: () -> Boolean,
) : AutoCloseable {
    private var closed = false

    fun requireLive() {
        try {
            lease.requireLive()
        } catch (failure: Throwable) {
            retainRoot(failure)
            throw failure
        }
        check(closedDevHost()) { "Cutover requires a closed DEV host" }
    }

    fun <T> checked(action: () -> T): T = try {
        requireLive()
        action().also { requireLive() }
    } catch (failure: Throwable) {
        if (failure is InterruptedException) Thread.currentThread().interrupt()
        if (!containsUnverifiedStoreClose(failure)) throw failure
        // The coordinator must see the typed failure, not treat it as false health or roll back.
        val terminal = if (failure is StoreCloseUnverified) failure else StoreCloseUnverified(failure, lease)
        retainRoot(terminal)
        throw terminal
    }

    /** Borrow the existing root: close all five graph owners before yielding health. */
    fun <T> useVerifiedGraph(
        open: () -> FaroV5GenerationStoreGraph,
        action: (FaroV5GenerationStoreGraph) -> T,
    ): T = checked {
        val graph = open()
        var primary: Throwable? = null
        try {
            action(graph)
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            val failed = primary
            if (failed == null) graph.closeVerifiedDev()
            else failed.suppressResourceClose(AutoCloseable { graph.closeVerifiedDev() })
        }
    }

    private fun retainRoot(failure: Throwable) {
        try {
            lease.quarantineAfterUnverifiedClose(failure)
        } catch (quarantine: Throwable) {
            if (quarantine !== failure) failure.addSuppressed(quarantine)
        }
    }

    private fun containsUnverifiedStoreClose(failure: Throwable): Boolean {
        val seen = IdentityHashMap<Throwable, Boolean>()
        val pending = ArrayDeque<Throwable>()
        pending.add(failure)
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            if (seen.put(next, true) != null) continue
            if (next is StoreCloseUnverified) return true
            next.cause?.let(pending::add)
            next.suppressed.forEach(pending::add)
        }
        return false
    }

    fun pointer(delegate: ActiveGenerationPointerPort): ActiveGenerationPointerPort =
        object : ActiveGenerationPointerPort by delegate {
            override fun compareAndSet(
                expectedGenerationId: StorageGenerationId?,
                targetGenerationId: StorageGenerationId,
            ): ActiveGenerationPointer? = checked {
                delegate.compareAndSet(expectedGenerationId, targetGenerationId)
            }
        }

    fun journal(delegate: BootstrapJournalPort): BootstrapJournalPort =
        object : BootstrapJournalPort by delegate {
            override fun create(entry: BootstrapJournalEntry): Unit = checked { delegate.create(entry) }

            override fun compareAndSet(expected: BootstrapJournalEntry, updated: BootstrapJournalEntry): Boolean =
                checked { delegate.compareAndSet(expected, updated) }
        }

    fun replay(delegate: GenerationReplayFencePort): GenerationReplayFencePort =
        GenerationReplayFencePort { kind, id -> checked { delegate.install(kind, id) } }

    override fun close(): Unit = gate.withQuiescedMaterialWrites {
        if (closed) return@withQuiescedMaterialWrites
        try {
            // A revoked owner can still safely release if identity and closure are known.
            lease.requireLive()
            lease.close()
            closed = true
        } catch (failure: Throwable) {
            retainRoot(failure)
            throw failure
        }
    }

    companion object {
        fun acquire(
            root: Path,
            gate: SingleProcessMaterialWriteGate,
            closedDevHost: () -> Boolean,
        ): FaroV5DevCutoverLeaseFence = gate.withQuiescedMaterialWrites {
            check(closedDevHost()) { "Cutover requires a closed DEV host" }
            val lease = try {
                FileDevRootLease.acquire(root, gate)
            } catch (occupied: OverlappingFileLockException) {
                throw IllegalStateException("Cutover DEV root is already leased", occupied)
            }
            FaroV5DevCutoverLeaseFence(gate, lease, closedDevHost)
        }
    }
}
