@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.maintenance.*
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/**
 * S0B1C2B: real C4J1 ticket, durable INTENT, S0B1B original physical receipt
 * and C1 five-store/Kitchen reader, now under ONE borrowed root FileLock.
 * No SQL16 ACTIVE, preSwitch grant, phase transition, pointer CAS or writing.
 */
class FaroV5Household16BorrowedRootPrePointerWitnessTest {
    @TempDir lateinit var root: Path
    private val gate = SingleProcessMaterialWriteGate()
    private val pointer get() = FileActiveGenerationPointer(root)
    private val operation = MaintenanceOperationId("w05-a3a1c4j1-v13-sql16-only")
    private val key = "w05-a2b0c1-typed-fixture-only".toCharArray()
    private val ok = FaroV5Household16Evidence2DevJournaledCutover.Status.VALIDATED_ONLY
    private val blocked = FaroV5Household16Evidence2DevJournaledCutover.Status.BLOCKED

    private data class Fixture(
        val origin: ActiveGenerationPointer,
        val stage: StagedStorageGeneration,
        val archive: ByteArray,
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> member(source: Any, field: String): T =
        source.javaClass.getDeclaredField(field).apply { isAccessible = true }.get(source) as T

    private fun fixture(): Fixture {
        // Reuse the original C1/B1B fixture; do NOT duplicate or mock J1 or SQL15 COMPLETED.
        val original = FaroV5Household16WalPhysicalVerifiedReceiptTest()
        original.root = root
        val m = original.javaClass.getDeclaredMethod("fixture").apply { isAccessible = true }
        val f = checkNotNull(m.invoke(original))
        val fixture = Fixture(member(f, "origin"), member(f, "stage"), member(f, "archive"))
        assertEquals(FileSql16WalPhysicalVerificationReceiptDev.Status.PHYSICAL_VERIFIED_DEV_ONLY,
            FaroV5GenerationStoreGraph.verifySql16CanonicalPhysicalDevOnly(
                root, fixture.origin, fixture.stage, operation, gate, { true },
            ))
        unchanged(fixture)
        return fixture
    }

    private fun observe(
        f: Fixture,
        op: MaintenanceOperationId = operation,
        foreground: () -> Boolean = { true },
        ownerAdmission: () -> Boolean = { true },
        before: () -> Unit = {},
        after: () -> Unit = {},
    ): FaroV5Household16Evidence2DevJournaledCutover.Outcome =
        FaroV5Household16Evidence2DevJournaledCutover.acquire(
            root, gate, ownerAdmission, CanonicalPreparedPlanEnvelopeVerifier,
        ).use { owner ->
            owner.inspectBorrowedRootPrePointerDevOnly(
                op, f.stage, f.origin, f.archive, key, foreground, before, after,
            )
        }

    private fun unchanged(f: Fixture) {
        assertEquals(f.origin, pointer.read())
        val journal = checkNotNull(FileBootstrapJournal(root).read(operation))
        assertEquals(BootstrapPhase.VALIDATED, journal.phase)
        assertFalse(journal.materialWritesAccepted)
        assertFalse(FileGenerationReplayFence(root).isInstalled(
            MaintenanceOperationKind.RESTORE, f.stage.descriptor.generationId,
        ))
    }

    private fun sha(s: String) = MessageDigest.getInstance("SHA-256")
        .digest(s.toByteArray(Charsets.UTF_8)).joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }

    @Test fun c4j2s0b1c2bBorrowedOwnerReadsFiveCanonicalStoresWithoutSwitch() {
        val f = fixture()
        var inside = 0
        assertEquals(ok, observe(f, before = { inside++ }, after = { inside++ }).status)
        assertEquals(2, inside)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bRestartReobservesSameReceiptWithoutNewRecord() {
        val f = fixture()
        val receipt = root.resolve("bootstrap/sql16-wal-physical-verified")
            .resolve("verified-" + sha(operation.value) + "-00000000000000000001.bin")
        val bytes = Files.readAllBytes(receipt)
        assertEquals(ok, observe(f).status)
        assertEquals(ok, observe(f).status)
        assertArrayEquals(bytes, Files.readAllBytes(receipt))
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bSecondAcquireIsRejectedWhileBorrowedOwnerStillRuns() {
        val f = fixture()
        assertEquals(ok, observe(f, before = {
            assertThrows(IllegalStateException::class.java) {
                FileSql16WalIntentLedger.acquire(root, gate, { true }).use {}
            }
        }).status)
        FileSql16WalIntentLedger.acquire(root, gate, { true }).use {}
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bBorrowedScopeExpiresAfterCallback() {
        val f = fixture()
        FileDevRootLease.acquire(root, gate).use { held ->
            var escaped: FileSql16WalIntentLedger.BorrowedOriginalIntentScopeDev? = null
            FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly(
                root, gate, held, { true }, operation, f.origin, f.stage,
            ) { scope ->
                scope.requireFresh(root, operation, f.origin, f.stage.descriptor.generationId)
                escaped = scope
            }
            assertThrows(IllegalStateException::class.java) {
                checkNotNull(escaped).requireFresh(
                    root, operation, f.origin, f.stage.descriptor.generationId,
                )
            }
        }
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bForegroundInitiallyDeniedCannotUseReceipt() {
        val f = fixture()
        assertEquals(blocked, observe(f, foreground = { false }).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bForegroundRevokedBeforeActiveReadStops() {
        val f = fixture()
        var allowed = true
        assertEquals(blocked, observe(f, foreground = { allowed },
            before = { allowed = false }).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bForegroundRevokedAfterActiveReadStops() {
        val f = fixture()
        var allowed = true
        assertEquals(blocked, observe(f, foreground = { allowed },
            after = { allowed = false }).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bForeignOperationCannotBorrowOriginalTicket() {
        val f = fixture()
        assertEquals(blocked, observe(f, op = MaintenanceOperationId("foreign-operation")).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bFullPointerAbaStopsBeforePhysicalRead() {
        val f = fixture()
        val away = checkNotNull(pointer.compareAndSet(
            f.origin.generationId, StorageGenerationId("borrowed-pre-foreign"),
        ))
        val returned = checkNotNull(pointer.compareAndSet(
            away.generationId, f.origin.generationId,
        ))
        assertNotEquals(f.origin, returned)
        assertEquals(blocked, observe(f).status)
        assertEquals(returned, pointer.read())
        assertEquals(BootstrapPhase.VALIDATED, FileBootstrapJournal(root).read(operation)?.phase)
    }

    @Test fun c4j2s0b1c2bMaterialWalFramesBlockBorrowedRead() {
        val f = fixture()
        Files.write(f.stage.directory.resolve(GenerationStoreFiles.REALITY + "-wal"), ByteArray(33))
        assertEquals(blocked, observe(f).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bCorruptedOriginalReceiptBlocks() {
        val f = fixture()
        val receipt = root.resolve("bootstrap/sql16-wal-physical-verified")
            .resolve("verified-" + sha(operation.value) + "-00000000000000000001.bin")
        val bytes = Files.readAllBytes(receipt)
        bytes[8] = (bytes[8].toInt() xor 1).toByte()
        Files.write(receipt, bytes)
        assertEquals(blocked, observe(f).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bInjectedCrashDuringActiveReadDoesNotPublishGrant() {
        val f = fixture()
        assertEquals(blocked, observe(f, after = { error("injected S0B1C2B crash") }).status)
        unchanged(f)
        assertEquals(ok, observe(f).status)
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bSwitchPreparedPhaseIsNotPreWitnessAuthority() {
        val f = fixture()
        val journal = FileBootstrapJournal(root)
        val entry = checkNotNull(journal.read(operation))
        assertTrue(journal.compareAndSet(
            entry, BootstrapTransitionPolicy.transition(entry, BootstrapPhase.SWITCH_PREPARED),
        ))
        assertEquals(blocked, observe(f).status)
        assertEquals(f.origin, pointer.read())
    }

    @Test fun c4j2s0b1c2bUnrelatedRootLeaseCannotImpersonateRootOwner() {
        val f = fixture()
        val otherRoot = Files.createDirectory(root.resolve("unrelated-root"))
        FileDevRootLease.acquire(otherRoot, gate).use { held ->
            assertThrows(IllegalStateException::class.java) {
                FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly(
                    root, gate, held, { true }, operation, f.origin, f.stage,
                ) { error("Foreign root entered the observation") }
            }
        }
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bBorrowRequiresTheOwnersGate() {
        val f = fixture()
        FileDevRootLease.acquire(root, gate).use { held ->
            assertThrows(IllegalStateException::class.java) {
                FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly(
                    root, SingleProcessMaterialWriteGate(), held, { true }, operation, f.origin, f.stage,
                ) { error("Foreign gate entered the observation") }
            }
            held.requireLive()
        }
        unchanged(f)
    }

    @Test fun c4j2s0b1c2bOwnerCannotCloseInItsBorrowedCallback() {
        val f = fixture()
        FileDevRootLease.acquire(root, gate).use { held ->
            FileSql16WalIntentLedger.observeCanonicalWithBorrowedRootLeaseDevOnly(
                root, gate, held, { true }, operation, f.origin, f.stage,
            ) { scoped ->
                assertThrows(IllegalStateException::class.java) { held.close() }
                scoped.requireFresh(root, operation, f.origin, f.stage.descriptor.generationId)
            }
        }
        FileDevRootLease.acquire(root, gate).use { it.requireLive() }
        unchanged(f)
    }
}
