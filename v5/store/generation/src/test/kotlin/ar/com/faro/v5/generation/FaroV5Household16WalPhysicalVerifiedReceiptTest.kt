@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S0B1B: signed-by-durable-checksum witness emitted AFTER the real full
 * canonical five-store SQLite/Kitchen inspection. NEVER ACTIVE, Apply or stock.
 */
class FaroV5Household16WalPhysicalVerifiedReceiptTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)
    private val operation = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val passphrase = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val verified = FileSql16WalPhysicalVerificationReceiptDev.Status.PHYSICAL_VERIFIED_DEV_ONLY

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
        val archive: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, name: String): T =
        source.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(source) as T

    private fun fixture(): Fixture {
        val old = FaroV5Household16TicketJournalPrepareTest()
        old.root = root
        val m = old.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val raw = checkNotNull(m.invoke(old))
        val f = Fixture(member(raw, "selectedSql15"), member(raw, "stage16"),
            member(raw, "originalV13"))
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, { true }, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            assertEquals(FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY,
                owner.authorize(operation, f.stage, f.origin, f.archive, passphrase) { true }.status)
        }
        assertEquals(f.origin, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(operation)?.phase)
        return f
    }

    private fun publish(
        f: Fixture,
        owner: () -> Boolean = { true },
        before: () -> Unit = {},
        after: () -> Unit = {},
    ): FileSql16WalPhysicalVerificationReceiptDev.Status =
        FaroV5GenerationStoreGraph.verifySql16CanonicalPhysicalDevOnly(
            root, f.origin, f.stage, operation, gate, owner, before, after,
        )

    private fun inspect(
        f: Fixture,
        owner: () -> Boolean = { true },
    ): FileSql16WalPhysicalVerificationReceiptDev.Status? =
        FaroV5GenerationStoreGraph.inspectSql16CanonicalPhysicalReceiptDevOnly(
            root, f.origin, f.stage, operation, gate, owner,
        )

    private fun operationHash(): String = sha(operation.value.toByteArray(Charsets.UTF_8))

    private fun receiptDirectory() = root.resolve("bootstrap/sql16-wal-physical-verified")
    private fun receiptFile() = receiptDirectory().resolve(
        "verified-" + operationHash() + "-00000000000000000001.bin"
    )
    private fun intentFile() = root.resolve("bootstrap/sql16-wal-intents").resolve(
        "intent-" + operationHash() + "-00000000000000000001.bin"
    )

    private fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    private fun receiptCount(): Long =
        if (Files.notExists(receiptDirectory(), NOFOLLOW_LINKS)) 0L else
            Files.list(receiptDirectory()).use { stream ->
                stream.filter { it.fileName.toString().endsWith(".bin") }.count()
            }

    private fun requireNoSwitch(f: Fixture) {
        assertEquals(f.origin, pointer.read())
        val entry = checkNotNull(FileBootstrapJournal(root).read(operation))
        assertEquals(BootstrapPhase.VALIDATED, entry.phase)
        assertFalse(entry.materialWritesAccepted)
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage.descriptor.generationId,
        ))
    }

    @Test
    fun c4j2s0b1bOnlyFiveRealSql16ReadsCanPublishOneDurableVerifiedReceipt() {
        val f = fixture()
        val before = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            sha(Files.readAllBytes(f.stage.directory.resolve(it)))
        }
        assertEquals(0L, receiptCount())
        assertEquals(verified, publish(f))
        assertEquals(verified, inspect(f))
        assertEquals(1L, receiptCount())
        assertTrue(Files.size(receiptFile()) > 32)
        assertEquals(before, GenerationStoreFiles.WORKSPACE_V2.associateWith {
            sha(Files.readAllBytes(f.stage.directory.resolve(it)))
        })
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bRestartDoesNotCreateAnotherVerifiedRecord() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val before = Files.readAllBytes(receiptFile())
        assertEquals(verified, inspect(f))
        assertEquals(verified, publish(f))
        assertTrue(before.contentEquals(Files.readAllBytes(receiptFile())))
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bCrashBeforeReceiptLeavesOnlyIntentAndRequiresPhysicalReplay() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) {
            publish(f, before = { error("injected process death after all five reads") })
        }
        assertNull(inspect(f))
        assertEquals(0L, receiptCount())
        assertEquals(verified, publish(f))
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bCrashAfterFsyncRecoversWithoutFabricatingAnotherReceipt() {
        val f = fixture()
        assertThrows(IllegalStateException::class.java) {
            publish(f, after = { error("injected crash after durable receipt publication") })
        }
        assertEquals(1L, receiptCount())
        val durable = Files.readAllBytes(receiptFile())
        assertEquals(verified, inspect(f))
        assertEquals(verified, publish(f))
        assertTrue(durable.contentEquals(Files.readAllBytes(receiptFile())))
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bBitFlipInVerifiedReceiptFailsClosedWithoutReplacement() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val bytes = Files.readAllBytes(receiptFile())
        bytes[8] = (bytes[8].toInt() xor 1).toByte()
        Files.write(receiptFile(), bytes, WRITE)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertThrows(IllegalStateException::class.java) { publish(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bChangedCanonicalDatabaseInvalidatesExistingReceipt() {
        val f = fixture()
        assertEquals(verified, publish(f))
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY),
            byteArrayOf(1), WRITE)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bSql15FullPointerAbaInvalidatesExistingReceipt() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val foreign = checkNotNull(pointer.compareAndSet(f.origin.generationId,
            StorageGenerationId("s0b1b-foreign")))
        val returned = checkNotNull(pointer.compareAndSet(foreign.generationId,
            f.origin.generationId))
        assertNotEquals(f.origin, returned)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        assertEquals(returned, pointer.read())
    }

    @Test
    fun c4j2s0b1bMaterialWalFrameAfterDurableReceiptRejectsRecovery() {
        val f = fixture()
        assertEquals(verified, publish(f))
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-wal"),
            ByteArray(33))
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bSymlinkedReceiptCannotBeAdoptedAsVerified() {
        val f = fixture()
        Files.createDirectory(receiptDirectory())
        Files.createSymbolicLink(receiptFile(), root.resolve("forged-receipt"))
        assertThrows(IllegalStateException::class.java) { publish(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bRevokedOwnerAfterFiveReadsCannotPublish() {
        val f = fixture()
        var admitted = true
        assertThrows(IllegalStateException::class.java) {
            publish(f, owner = { admitted }, before = { admitted = false })
        }
        assertEquals(0L, receiptCount())
        assertEquals(verified, publish(f))
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bOccupiedRootLeaseCannotCreateIntentOrReceipt() {
        val f = fixture()
        FileChannel.open(root.resolve("finance9-dev-root.lock"), WRITE).use { channel ->
            channel.lock().use {
                assertThrows(IllegalStateException::class.java) { publish(f) }
            }
        }
        assertEquals(0L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bJ1TicketCorruptionRevokesDurableVerifiedReceipt() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val ticket = root.resolve("bootstrap/sql16-evidence2-cutover.ticket")
        val bytes = Files.readAllBytes(ticket)
        bytes[16] = (bytes[16].toInt() xor 1).toByte()
        Files.write(ticket, bytes, WRITE)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bDurableIntentCorruptionRevokesVerifiedReceipt() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val bytes = Files.readAllBytes(intentFile())
        bytes[12] = (bytes[12].toInt() xor 1).toByte()
        Files.write(intentFile(), bytes, WRITE)
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }

    @Test
    fun c4j2s0b1bLinkedJournalSidecarAfterVerifiedNeverAdmitted() {
        val f = fixture()
        assertEquals(verified, publish(f))
        val linkedJournal = f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-journal")
        Files.createSymbolicLink(linkedJournal, root.resolve("fake-rollback-journal"))
        assertThrows(IllegalStateException::class.java) { inspect(f) }
        assertEquals(1L, receiptCount())
        requireNoSwitch(f)
    }
}
