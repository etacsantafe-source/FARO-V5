package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.RealityW06DevUndoStageMigration
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest

/**
 * Authenticates the archive and copies an already verified, inactive restored
 * stage into a separate private DEV root; it never changes the selected pointer.
 * Returned evidence is local to this construction, not an Apply grant or API.
 */
internal class FaroV5W06DevUndoStaging(private val verifier: PreparedPlanEnvelopeVerificationPort) {
    data class Prepared(
        val root: Path,
        val selection: FileDevRootLease.W06UndoStageSelection,
        val pinSha256: String,
        val archiveSha256: String,
        val readySealSha256: String,
        val sealedRestoreDigests: Map<String, String>,
    )

    fun authenticateAndStage(
        restoreOwner: FileDevRootLease,
        restoreGate: SingleProcessMaterialWriteGate,
        operation: MaintenanceOperationId,
        receiver: StagedStorageGeneration,
        original: ActiveGenerationPointer,
        archive: ByteArray,
        key: CharArray,
        separateParent: Path,
    ): Prepared {
        val root = restoreOwner.root
        val destParent = separateParent.toAbsolutePath().normalize()
        check(destParent.toRealPath() == destParent && Files.isDirectory(destParent, NOFOLLOW_LINKS) &&
            !root.startsWith(destParent) && !destParent.startsWith(root)) { "Undo needs a separate disposable DEV parent" }
        require(archive.size in 1..32_000_000) { "Authenticated Undo archive exceeds DEV budget" }
        val snapshot = archive.copyOf()
        val password = key.copyOf()
        try {
            return restoreOwner.withBorrowed(root, restoreGate) {
                val pointer = FileActiveGenerationPointer(root)
                fun current() {
                    restoreOwner.requireLiveForMaterialAdmission()
                    check(pointer.read() == original && original.generationId != receiver.descriptor.generationId)
                }
                current()
                val replay = FaroV5Household16V13StagedReplay(root, MaterialWriteGateQuiescence(restoreGate),
                    ::current, planVerifier = verifier)
                check(replay.restoreAuthenticatedV13(operation, receiver, original, snapshot, password) ==
                    FiveStoreStagedRestoreResult.StagedVerified(receiver.descriptor.generationId.value)) {
                    "Undo requires an authenticated exact five-store restore"
                }
                val files = FaroV5Household12PurchaseSql12Port(root, ::current)
                val sealed = files.requireSealedStage(receiver, original).parent
                val names = GenerationStoreFiles.WORKSPACE_V2.sorted()
                check(names.size == 5)
                val before = names.associateWith { digest(sealed.resolve(it)) }
                val target = Files.createTempDirectory(destParent, "faro-w06-undo-stage-").toRealPath()
                check(target.parent == destParent && !target.startsWith(root))
                val selection = FileDevRootLease.W06UndoStageSelection(original.generationId.value, original.sequence,
                    receiver.descriptor.generationId.value, Math.addExact(original.sequence, 1L))
                val gate = SingleProcessMaterialWriteGate()
                val archiveSha = bytesDigest(snapshot)
                val (pin, sealSha) = FileDevRootLease.acquire(target, gate).use { owner ->
                    owner.withBorrowed(target, gate) {
                        val stage = Files.createDirectory(target.resolve("stage"))
                        for (name in names) {
                            current()
                            val copy = Files.copy(sealed.resolve(name), stage.resolve(name), NOFOLLOW_LINKS)
                            check(digest(copy) == before.getValue(name))
                            FileChannel.open(copy, WRITE, NOFOLLOW_LINKS).use { it.force(true) }
                        }
                        FileChannel.open(stage, READ, NOFOLLOW_LINKS).use { it.force(true) }
                        val pin = owner.publishFreshW06UndoStagePin(gate, selection)
                        val witness = owner.issueW06UndoStageWitness(gate, selection, pin)
                        RealityW06DevUndoStageMigration.migrateNewIsolatedStage(witness, gate, selection)
                        for (name in names.filterNot { it == GenerationStoreFiles.REALITY }) {
                            check(digest(stage.resolve(name)) == before.getValue(name))
                        }
                        witness.requireCurrentStage(gate, selection)
                        check(files.requireSealedStage(receiver, original).parent == sealed &&
                            names.associateWith { digest(sealed.resolve(it)) } == before)
                        current()
                        val seal = listOf("FARO_W06_UNDO_READY_DEV_V1", archiveSha, pin)
                            .joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)
                        FileChannel.open(target.resolve(".w06-undo-stage-ready"), CREATE_NEW, WRITE, NOFOLLOW_LINKS).use {
                            val writer = java.nio.ByteBuffer.wrap(seal)
                            while (writer.hasRemaining()) it.write(writer)
                            it.force(true)
                        }
                        FileChannel.open(target, READ, NOFOLLOW_LINKS).use { it.force(true) }
                        witness.requireCurrentStage(gate, selection)
                        pin to bytesDigest(seal)
                    }
                }
                check(files.requireSealedStage(receiver, original).parent == sealed &&
                    names.associateWith { digest(sealed.resolve(it)) } == before)
                current()
                Prepared(target, selection, pin, archiveSha, sealSha, before)
            }
        } finally {
            snapshot.fill(0)
            password.fill('\u0000')
        }
    }

    /** Compose Workspace with the same sealed DEV root; no normal graph registration. */
    fun <T> withPreparedUndo(
        prepared: Prepared,
        catalog: ar.com.faro.v5.kernel.contracts.OperationContractLookupPort,
        decode: (ByteArray) -> ar.com.faro.v5.kernel.contracts.PreparedPlanView,
        clock: () -> Long = System::currentTimeMillis,
        block: (ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession,
                ar.com.faro.v5.workspace.ConversationWorkspaceStore) -> T,
    ): T {
        val gate = SingleProcessMaterialWriteGate()
        return FileDevRootLease.acquireExisting(prepared.root, gate).use { lock ->
            lock.withBorrowed(prepared.root, gate) {
                val witness = lock.issueW06UndoStageWitness(gate, prepared.selection, prepared.pinSha256)
                fun ready() = witness.requireReadyStage(gate, prepared.selection, prepared.archiveSha256,
                    prepared.pinSha256, prepared.readySealSha256)
                ready()
                val workspacePath = witness.requireCurrentWorkspaceFile(gate, prepared.selection)
                val workspace = ar.com.faro.v5.workspace.ConversationWorkspaceStore.withPlanVerifier(workspacePath.toString(), verifier)
                var cause: Throwable? = null
                try {
                    ready()
                    val session = ar.com.faro.v5.store.reality.RealityW06DevUndoAuthenticatedSession(
                        witness, gate, prepared.selection, workspace, workspace, catalog, decode,
                        { workspace.snapshot().workspace.activeConversationId == it },
                        prepared.archiveSha256, prepared.pinSha256, prepared.readySealSha256, clock,
                    )
                    block(session, workspace).also { ready() }
                } catch (failure: Throwable) {
                    cause = failure
                    throw failure
                } finally {
                    try { workspace.close() } catch (close: Throwable) {
                        try { witness.retainAfterUnverifiedClose(gate, close) } catch (quarantine: Throwable) {
                            if (quarantine !== close) close.addSuppressed(quarantine)
                        }
                        val before = cause
                        if (before == null) throw close
                        if (before !== close) before.addSuppressed(close)
                    }
                }
            }
        }
    }

    private fun digest(path: Path): String {
        check(Files.isRegularFile(path, NOFOLLOW_LINKS))
        val size = Files.size(path)
        check(size in 1L..32_000_000L) { "Undo DEV stage file exceeds sealed-copy budget" }
        val bytes = Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes((size + 1L).toInt()) }
        check(bytes.size.toLong() == size)
        return try { bytesDigest(bytes) } finally { bytes.fill(0) }
    }

    private fun bytesDigest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
}
