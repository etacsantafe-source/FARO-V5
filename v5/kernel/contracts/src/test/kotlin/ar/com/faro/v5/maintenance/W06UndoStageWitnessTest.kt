package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileDevRootLease.W06UndoStageSelection
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class W06UndoStageWitnessTest {
    @TempDir lateinit var sandbox: Path

    private val names = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
    private val selection = W06UndoStageSelection("source", 41L, "undo-stage", 42L)

    private data class Fixture(val root: Path, val stage: Path, val digest: String)

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun inode(path: Path): String {
        val attrs = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
        return attrs.getValue("dev").toString() + ":" + attrs.getValue("ino").toString()
    }

    private fun fixture(label: String): Fixture {
        val root = Files.createDirectory(sandbox.resolve("faro-w06-undo-stage-$label")).toRealPath()
        val stage = Files.createDirectory(root.resolve("stage"))
        for (name in names) Files.writeString(stage.resolve(name), name)
        val text = (listOf(
            "FARO_W06_UNDO_STAGE_PIN_V1", sha("source".toByteArray()), "41",
            sha("undo-stage".toByteArray()), "42", inode(root), inode(stage),
        ) + names.map { "$it\t" + inode(stage.resolve(it)) }).joinToString("\n", postfix = "\n")
        val bytes = text.toByteArray(Charsets.US_ASCII)
        Files.write(root.resolve(".w06-undo-stage-pin"), bytes)
        return Fixture(root, stage, sha(bytes))
    }

    @Test fun w06CustodyRequiresLiveBorrowAndDoesNotMutateTheFiveFiles() {
        val f = fixture("good")
        val gate = SingleProcessMaterialWriteGate()
        val before = names.associateWith { Files.readAllBytes(f.stage.resolve(it)) }
        FileDevRootLease.acquire(f.root, gate).use { lease ->
            assertThrows(IllegalStateException::class.java) {
                lease.issueW06UndoStageWitness(gate, selection, f.digest)
            }
            val escaped = lease.withBorrowed(f.root, gate) {
                lease.issueW06UndoStageWitness(gate, selection, f.digest)
                    .also { it.requireCurrentStage(gate, selection) }
            }
            lease.withBorrowed(f.root, gate) {
                assertThrows(IllegalStateException::class.java) { escaped.requireCurrentStage(gate, selection) }
                lease.issueW06UndoStageWitness(gate, selection, f.digest).requireCurrentStage(gate, selection)
            }
        }
        FileDevRootLease.acquireExisting(f.root, gate).use { it.requireLive() }
        for (name in names) assertArrayEquals(before.getValue(name), Files.readAllBytes(f.stage.resolve(name)))
    }

    @Test fun w06CustodyRejectsWrongSelectionDigestAndGateWithoutLosingCorrectProof() {
        val f = fixture("wrong")
        val gate = SingleProcessMaterialWriteGate()
        FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val wrong = selection.copy(targetSequence = 43L)
                assertThrows(IllegalStateException::class.java) { lease.issueW06UndoStageWitness(gate, wrong, f.digest) }
                assertThrows(IllegalStateException::class.java) {
                    lease.issueW06UndoStageWitness(gate, selection, "0".repeat(64))
                }
                val witness = lease.issueW06UndoStageWitness(gate, selection, f.digest)
                assertThrows(IllegalStateException::class.java) { witness.requireCurrentStage(gate, wrong) }
                assertThrows(IllegalStateException::class.java) {
                    witness.requireCurrentStage(SingleProcessMaterialWriteGate(), selection)
                }
                witness.requireCurrentStage(gate, selection)
            }
        }
    }

    @Test fun w06CustodyPermanentlyInvalidatesAfterByteIdenticalStoreReplacement() {
        val f = fixture("aba")
        val gate = SingleProcessMaterialWriteGate()
        val file = f.stage.resolve("workspace.db")
        val old = f.stage.resolve("held-old-workspace")
        FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, selection, f.digest)
                Files.move(file, old)
                Files.copy(old, file)
                assertThrows(IllegalStateException::class.java) { witness.requireCurrentStage(gate, selection) }
                Files.move(old, file, REPLACE_EXISTING)
                assertThrows(IllegalStateException::class.java) { witness.requireCurrentStage(gate, selection) }
            }
        }
    }

    @Test fun w06CustodyRejectsWrongThreadAndAliasedStore() {
        val f = fixture("aliases")
        val gate = SingleProcessMaterialWriteGate()
        FileDevRootLease.acquire(f.root, gate).use { lease ->
            lease.withBorrowed(f.root, gate) {
                val witness = lease.issueW06UndoStageWitness(gate, selection, f.digest)
                val worker = Executors.newSingleThreadExecutor()
                try {
                    worker.submit {
                        assertThrows(IllegalStateException::class.java) { witness.requireCurrentStage(gate, selection) }
                    }.get(3L, TimeUnit.SECONDS)
                } finally {
                    worker.shutdownNow()
                }
                witness.requireCurrentStage(gate, selection)
                Files.createLink(f.root.resolve("aliased-reality"), f.stage.resolve("reality.db"))
                assertThrows(IllegalStateException::class.java) { witness.requireCurrentStage(gate, selection) }
            }
        }
    }
}
