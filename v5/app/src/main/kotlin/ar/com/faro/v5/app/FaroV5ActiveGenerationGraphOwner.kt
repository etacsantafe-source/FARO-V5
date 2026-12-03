package ar.com.faro.v5.app

import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.kernel.contracts.suppressResourceClose
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import java.util.IdentityHashMap
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.ExistingGenerationFormatReader
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFormat
import ar.com.faro.v5.maintenance.StorageGenerationId
import java.nio.file.Path

/**
 * Single active-authority graph selector. The durable pointer, immutable descriptor
 * and V2 format marker are checked before *any* store opens, then rechecked.
 *
 * The shipping Android root MUST supply v2HostCertified=false until complete
 * A6 F1-F4 certification and a separate V2 activation admission are authorized.
 * Opening a V2 graph here never switches a pointer or accepts material writes.
 */
object FaroV5ActiveGenerationGraphOwner {
    @JvmStatic
    fun open(
        storageRoot: Path,
        expectedGenerationId: String,
        materialWriteGate: MaterialWriteGate,
        v2HostCertified: Boolean,
    ): FaroV5GenerationStoreGraph =
        openSelected(storageRoot, expectedGenerationId, materialWriteGate, v2HostCertified)

    internal fun openForHeldCoreDev(
        storageRoot: Path,
        expected: ActiveGenerationPointer,
        materialWriteGate: MaterialWriteGate,
        requireHeldLease: () -> Unit,
    ): FaroV5GenerationStoreGraph = try {
        openSelected(storageRoot, expected.generationId.value, materialWriteGate, true,
            pinned = expected, requireHeldLease = requireHeldLease)
    } catch (failure: Throwable) {
        throw terminalDevClose(failure) ?: failure
    }

    private fun openSelected(
        storageRoot: Path,
        expectedGenerationId: String,
        materialWriteGate: MaterialWriteGate,
        v2HostCertified: Boolean,
        pinned: ActiveGenerationPointer? = null,
        requireHeldLease: (() -> Unit)? = null,
    ): FaroV5GenerationStoreGraph {
        requireHeldLease?.invoke()
        val expected = StorageGenerationId(expectedGenerationId)
        val pointer = FileActiveGenerationPointer(storageRoot)
        check(pointer.read().let { it?.generationId == expected && (pinned == null || it == pinned) }) {
            "active generation pointer differs from requested runtime authority"
        }
        val staged = FileStorageGenerationLayout(storageRoot).requireStaged(expected)
        val format = ExistingGenerationFormatReader.requireAndRead(staged)
        // No SQLite open (not even read-only) is permitted for unapproved V2.
        if (format == GenerationStoreFormat.WORKSPACE_V2) {
            check(v2HostCertified) {
                "active V2 host is not certified and cannot become material authority"
            }
        }
        requireHeldLease?.invoke()
        if (pinned != null) check(pointer.read() == pinned)
        val graph = when (format) {
            GenerationStoreFormat.LEGACY_V1 ->
                FaroV5GenerationStoreGraph.open(staged.directory, expectedGenerationId)
            GenerationStoreFormat.WORKSPACE_V2 ->
                if (requireHeldLease == null) FaroV5GenerationStoreGraph.openActiveV2WithSharedGate(
                    staged, CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate,
                ) else FaroV5GenerationStoreGraph.openActiveV2ForHeldDevWithVerifiedPartialClose(
                    staged, CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate,
                )
        }
        try {
            requireHeldLease?.invoke()
            check(pointer.read().let { it?.generationId == expected && (pinned == null || it == pinned) }) {
                "active generation pointer changed while opening runtime graph"
            }
            check(graph.generationId == expectedGenerationId && graph.verifyHealthy()) {
                "selected active generation failed five-owner health verification"
            }
            requireHeldLease?.invoke()
            if (pinned != null) check(pointer.read() == pinned)
            return graph
        } catch (failure: Throwable) {
            closeAfterFailedSelection(graph, failure, requireHeldLease != null)
        }
    }


    /**
     * A5: exact-schema8 / full-pointer host opener for a previously certified
     * DEV or product host. NOT a fallback of open(), not an activation, and
     * does not authorize person/domain reads or material writes.
     *
     * The ordinary shipping open() keeps its schema7 admission unchanged.
     */
    internal fun openExistingPlanning8ForCertifiedHost(
        storageRoot: Path,
        expectedGenerationId: String,
        expectedPointerSequence: Long,
        materialWriteGate: MaterialWriteGate,
        v2HostCertified: Boolean,
        requireHeldLease: (() -> Unit)? = null,
    ): FaroV5GenerationStoreGraph {
        requireHeldLease?.invoke()
        check(v2HostCertified) { "Active Reality8 requires certified host" }
        require(expectedGenerationId.isNotBlank() && expectedPointerSequence > 0L)
        val expected = StorageGenerationId(expectedGenerationId)
        val pointer = FileActiveGenerationPointer(storageRoot)
        val pinned = checkNotNull(pointer.read()) { "Active Reality8 pointer missing" }
        check(pinned.generationId == expected &&
            pinned.sequence == expectedPointerSequence) {
            "Active Reality8 full pointer mismatch"
        }
        val staged = FileStorageGenerationLayout(storageRoot).requireStaged(expected)
        check(ExistingGenerationFormatReader.requireAndRead(staged) ==
            GenerationStoreFormat.WORKSPACE_V2) { "Active Reality8 requires V2 marker" }
        requireHeldLease?.invoke()
        val graph = try {
            if (requireHeldLease == null) FaroV5GenerationStoreGraph.openActivePlanning8ForCertifiedHost(
                storageRoot, staged, expectedPointerSequence,
                CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate,
                v2HostCertified = true,
            ) else FaroV5GenerationStoreGraph.openActivePlanning8ForHeldCoreDev(
                storageRoot, staged, expectedPointerSequence,
                CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate, requireHeldLease,
            )
        } catch (failure: Throwable) {
            if (requireHeldLease == null) throw failure
            throw terminalDevClose(failure) ?: failure
        }
        try {
            requireHeldLease?.invoke()
            check(pointer.read() == pinned && graph.generationId == expectedGenerationId &&
                graph.workspace != null &&
                graph.reality.maintenance.inspect().schemaVersion == 8 &&
                graph.verifyHealthy() && pointer.read() == pinned) {
                "Active Reality8 host graph health or identity changed"
            }
            requireHeldLease?.invoke()
            if (requireHeldLease != null) check(pointer.read() == pinned)
            return graph
        } catch (failure: Throwable) {
            closeAfterFailedSelection(graph, failure, requireHeldLease != null)
        }
    }


    private fun closeAfterFailedSelection(
        graph: FaroV5GenerationStoreGraph,
        failure: Throwable,
        verifiedDev: Boolean,
    ): Nothing {
        if (!verifiedDev) {
            graph.close()
            throw failure
        }
        failure.suppressResourceClose(AutoCloseable { closeHeldDevGraph(graph) })
        throw terminalDevClose(failure, graph) ?: failure
    }

    private fun closeHeldDevGraph(graph: FaroV5GenerationStoreGraph) {
        // Legacy V1 is a four-store graph; do not claim the V2 five-owner close contract.
        if (graph.workspace == null) graph.close() else graph.closeVerifiedDev()
    }

    internal fun terminalDevClose(failure: Throwable, retained: AutoCloseable? = null): StoreCloseUnverified? {
        if (failure is StoreCloseUnverified) return failure
        val seen = IdentityHashMap<Throwable, Boolean>()
        val pending = ArrayDeque<Throwable>()
        pending.add(failure)
        while (pending.isNotEmpty()) {
            val next = pending.removeLast()
            if (seen.put(next, true) != null) continue
            if (next is StoreCloseUnverified) {
                // The primary cause tree retains the originating uncertain store or graph.
                return StoreCloseUnverified(failure, retained ?: AutoCloseable {})
            }
            next.cause?.let(pending::add)
            next.suppressed.forEach(pending::add)
        }
        return null
    }

    internal fun <T> useHeldDevHealth(
        open: () -> FaroV5GenerationStoreGraph,
        inspect: (FaroV5GenerationStoreGraph) -> T,
    ): T {
        val graph = try { open() } catch (failure: Throwable) {
            throw terminalDevClose(failure) ?: failure
        }
        var primary: Throwable? = null
        try {
            return inspect(graph)
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            val failed = primary
            if (failed == null) closeHeldDevGraph(graph)
            else {
                failed.suppressResourceClose(AutoCloseable { closeHeldDevGraph(graph) })
                terminalDevClose(failed, graph)?.let { throw it }
            }
        }
    }

    /**
     * N033C2B2: one-shot schema8 readiness of an ALREADY active V2 candidate.
     * No runtime graph, ACL, Review or Apply authority escapes. This method
     * is not wired into shipping CompositionRoot; V2_ACTIVE_ENABLED stays false.
     * Any later operation MUST acquire fresh pointer + object authorization.
     */
    internal fun isActivePlanning8ReadyForCertifiedHost(
        storageRoot: Path,
        expectedGenerationId: String,
        materialWriteGate: MaterialWriteGate,
        v2HostCertified: Boolean,
    ): Boolean {
        // Deny before even attempting any SQLite opens when uncertified.
        if (!v2HostCertified || expectedGenerationId.isBlank()) return false
        return runCatching {
            val pointer = FileActiveGenerationPointer(storageRoot)
            val pinned = pointer.read() ?: return@runCatching false
            if (pinned.generationId.value != expectedGenerationId) {
                return@runCatching false
            }
            val staged = FileStorageGenerationLayout(storageRoot)
                .requireStaged(pinned.generationId)
            if (ExistingGenerationFormatReader.requireAndRead(staged) !=
                    GenerationStoreFormat.WORKSPACE_V2) {
                return@runCatching false
            }
            FaroV5GenerationStoreGraph.isActivePlanning8HealthyForHost(
                storageRoot, staged, pinned.sequence,
                CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate,
            ) && pointer.read() == pinned
        }.getOrDefault(false)
    }
}
