package ar.com.faro.v5.maintenance

import androidx.sqlite.execSQL
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.owner.matters.api.*
import kotlin.coroutines.startCoroutine
import ar.com.faro.v5.owner.household.api.HouseholdNeedUnit
import ar.com.faro.v5.store.reality.*
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import ar.com.faro.v5.evidence.*
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W09Projection
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort as W09ProjectionPort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** B3B2: 16 NEW owner-bound, inert observation tests. Linux/JDK21 only. */
class Sql16DevOwnerOperationPhaseBindingT2Test {
    @TempDir lateinit var sandbox: Path

    private data class Fixture(
        val root: Path,
        val ticket: Sql16OriginalTicket,
        val ticketFile: Path,
        val intentFile: Path,
        val journalFile: Path,
        val hostClosed: AtomicBoolean,
    )

    private fun digest(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 255) }

    private fun ticketBytes(ticket: Sql16OriginalTicket): ByteArray {
        val payload = ByteArrayOutputStream().use { bytes ->
            DataOutputStream(bytes).use { out ->
                out.writeUTF("FARO_SQL16_EVIDENCE2_PREPARED_V1")
                out.writeUTF(ticket.operation.value)
                out.writeLong(ticket.origin.sequence)
                out.writeUTF(ticket.origin.generationId.value)
                out.writeUTF(ticket.target.value)
                out.writeUTF(ticket.source.value)
                out.writeUTF(ticket.archiveHash)
                out.writeUTF(ticket.sourceHash)
                out.writeUTF(ticket.targetHash)
                out.writeUTF(ticket.priorTicketHash)
                out.writeUTF(ticket.priorOperation.value)
            }
            bytes.toByteArray()
        }
        return payload + digest(payload)
    }

    private fun fixture(
        phase: BootstrapPhase = BootstrapPhase.VALIDATED,
        accepted: Boolean = false,
        reviewEnrollment: Boolean = false,
        productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false,
        productDashboardEnrollment: Boolean = false,
        productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false,
        productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false,
    ): Fixture {
        check(listOf(reviewEnrollment, productObjectiveEnrollment, productFinanceEnrollment, productFinanceWriteEnrollment, productAccountEnrollment, productExpenseEnrollment, productIncomeEnrollment, productMatterEnrollment, productMatterWriteEnrollment, productObjectiveWriteEnrollment, productObligationEnrollment, productTransferEnrollment, productDashboardEnrollment, productKitchenEnrollment, productKitchenMenuEnrollment, productSmartCompraEnrollment, productCommerceEnrollment).count { it } <= 1)
        val root = Files.createTempDirectory(sandbox, "existing-")
        val bootstrap = Files.createDirectory(root.resolve("bootstrap"))
        Files.createDirectory(bootstrap.resolve("active"))
        val journalDir = Files.createDirectory(bootstrap.resolve("journal"))
        val intentDir = Files.createDirectory(bootstrap.resolve("sql16-wal-intents"))
        Files.createDirectory(bootstrap.resolve("replay-fences"))
        Files.createDirectory(root.resolve("generations"))
        Files.createFile(root.resolve("finance9-dev-root.lock"))
        val op = MaintenanceOperationId(when {
            productExpenseEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_OPERATION
            productIncomeEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_INCOME_OPERATION
            productTransferEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_OPERATION
            productAccountEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_OPERATION
            productFinanceWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_OPERATION
            productCommerceEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_OPERATION
            productSmartCompraEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_OPERATION
            productKitchenMenuEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_OPERATION
            productKitchenEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_OPERATION
            productDashboardEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_OPERATION
            productFinanceEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_OPERATION
            productObjectiveEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_OPERATION
            productMatterWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_OPERATION
            productObjectiveWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_OPERATION
            productMatterEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_MATTER_OPERATION
            productObligationEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_OPERATION
            reviewEnrollment -> "w10-review-original"
            else -> "b3b2-original"
        })
        val source = StorageGenerationId(when {
            productExpenseEnrollment -> "p004d2-product-expense-sql15"
            productIncomeEnrollment -> "p0b-product-income-sql15"
            productTransferEnrollment -> "p004d3-product-transfer-sql15"
            productAccountEnrollment -> "p004d1b-product-account-sql15"
            productFinanceWriteEnrollment -> "p004c1-product-finance-write-sql15"
            productCommerceEnrollment -> "smartcompra-m4c-sql15"
            productSmartCompraEnrollment -> "smartcompra-m4b2-sql15"
            productKitchenMenuEnrollment -> "cocina-m4b-kitchen-sql15"
            productKitchenEnrollment -> "cocina-m4a-kitchen-sql15"
            productDashboardEnrollment -> "d25-dashboard-sql15"
            productFinanceEnrollment -> "p003a-product-finance-sql15"
            productObjectiveEnrollment -> "p002b-product-objective-sql15"
            productMatterWriteEnrollment -> "asuntos-m4b1-create-sql15"
            productObjectiveWriteEnrollment -> "objetivos-m4b1-sql15"
            productMatterEnrollment -> "p0c-product-matter-sql15"
            productObligationEnrollment -> "p0a-product-obligation-sql15"
            reviewEnrollment -> "w10-review-sql15"
            else -> "sql15-origin"
        })
        val target = StorageGenerationId(when {
            productExpenseEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_GENERATION
            productIncomeEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_INCOME_GENERATION
            productTransferEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_TRANSFER_GENERATION
            productAccountEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_ACCOUNT_GENERATION
            productFinanceWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_WRITE_GENERATION
            productCommerceEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_GENERATION
            productSmartCompraEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_GENERATION
            productKitchenMenuEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_GENERATION
            productKitchenEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_GENERATION
            productDashboardEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_DASHBOARD_GENERATION
            productFinanceEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION
            productObjectiveEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_GENERATION
            productMatterWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_MATTER_WRITE_GENERATION
            productObjectiveWriteEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE_WRITE_GENERATION
            productMatterEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_MATTER_GENERATION
            productObligationEnrollment -> Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_GENERATION
            reviewEnrollment -> "w10-review-sql16"
            else -> "sql16-target"
        })
        val ticket = Sql16OriginalTicket(
            op, ActiveGenerationPointer(31L, source), target, source,
            "a".repeat(64), "b".repeat(64), "c".repeat(64),
            "d".repeat(64), MaintenanceOperationId("sql15-prior"),
        )
        val ticketFile = bootstrap.resolve("sql16-evidence2-cutover.ticket")
        val raw = ticketBytes(ticket)
        Files.write(ticketFile, raw)
        val intentFile = intentDir.resolve(
            "intent-" + MaintenancePathIdentity.sha256Hex(op.value) +
                "-00000000000000000001.bin"
        )
        Files.write(intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(ticket, hex(digest(raw)))
        ))
        val journalFile = journalDir.resolve(
            "journal-" + MaintenancePathIdentity.sha256Hex(op.value) +
                "-00000000000000000001.bin"
        )
        Files.write(journalFile, BootstrapJournalCodec.encode(1L, BootstrapJournalEntry(
            operationId = op,
            kind = MaintenanceOperationKind.RESTORE,
            previousGenerationId = source,
            targetGenerationId = target,
            phase = phase,
            materialWritesAccepted = accepted,
        )))
        return Fixture(root, ticket, ticketFile, intentFile, journalFile, AtomicBoolean(true))
    }

    private fun owner(f: Fixture): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            f.root, SingleProcessMaterialWriteGate(), { f.hostClosed.get() },
        )

    private data class Entry(
        val path: String, val key: String, val size: Long, val symlink: Boolean,
    )
    private fun tree(root: Path): List<Entry> = Files.walk(root).use { paths ->
        paths.map { path ->
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            Entry(root.relativize(path).toString(),
                checkNotNull(attrs.fileKey()).toString(), attrs.size(), attrs.isSymbolicLink)
        }.toList().sortedBy { it.path }
    }

    private fun replaceJournal(
        f: Fixture,
        previous: StorageGenerationId = f.ticket.source,
        target: StorageGenerationId = f.ticket.target,
    ) {
        Files.write(f.journalFile, BootstrapJournalCodec.encode(1L, BootstrapJournalEntry(
            operationId = f.ticket.operation,
            kind = MaintenanceOperationKind.RESTORE,
            previousGenerationId = previous,
            targetGenerationId = target,
            phase = BootstrapPhase.VALIDATED,
        )))
    }

    @Test fun b3b2ValidOwnerBoundOriginalPhaseAndTreeUnchanged() {
        val f = fixture()
        val before = tree(f.root)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            assertEquals(f.ticket.operation, result.operationId)
            assertEquals(f.ticket.origin, result.origin)
            assertEquals(f.ticket.target, result.targetGenerationId)
            assertEquals(1L, result.journalSequence)
            assertEquals(BootstrapPhase.VALIDATED, result.phase)
            assertFalse(result.materialWritesAccepted)
            assertEquals(hex(digest(Files.readAllBytes(f.ticketFile))), result.ticketSha256)
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3b2CompletedJournalIsObservedWithoutGrantingActivation() {
        val f = fixture(BootstrapPhase.COMPLETED, accepted = true)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            assertEquals(BootstrapPhase.COMPLETED, result.phase)
            assertTrue(result.materialWritesAccepted)
        }
    }

    @Test fun b3b2AbortedJournalStillVisibleInOwnerObservation() {
        val f = fixture(BootstrapPhase.ABORTED_PRE_SWITCH)
        owner(f).use { owned ->
            assertEquals(BootstrapPhase.ABORTED_PRE_SWITCH,
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation).phase)
        }
    }

    @Test fun b3b2ForeignOperationCannotBorrowOriginalTicket() {
        val f = fixture()
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(MaintenanceOperationId("other"))
            }
        }
    }

    @Test fun b3b2MissingJournalFailsWithoutCreatingAnother() {
        val f = fixture()
        Files.delete(f.journalFile)
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3b2MissingIntentFailsClosed() {
        val f = fixture()
        Files.delete(f.intentFile)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
        assertFalse(Files.exists(f.intentFile, NOFOLLOW_LINKS))
    }

    @Test fun b3b2TicketChecksumTamperingFailsClosed() {
        val f = fixture()
        val bytes = Files.readAllBytes(f.ticketFile)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(f.ticketFile, bytes)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2FullPointerSequenceMismatchInIntentFailsClosed() {
        val f = fixture()
        val different = f.ticket.copy(origin = f.ticket.origin.copy(sequence = 999L))
        val hash = hex(digest(Files.readAllBytes(f.ticketFile)))
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(different, hash)
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2JournalWrongPreviousGenerationFailsClosed() {
        val f = fixture()
        replaceJournal(f, previous = StorageGenerationId("forged-source"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2JournalWrongTargetGenerationFailsClosed() {
        val f = fixture()
        replaceJournal(f, target = StorageGenerationId("forged-target"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2CorruptJournalRecordFailsClosed() {
        val f = fixture()
        val bytes = Files.readAllBytes(f.journalFile)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(f.journalFile, bytes)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2SymlinkJournalRecordFailsClosed() {
        val f = fixture()
        val outside = sandbox.resolve("outside-journal")
        Files.move(f.journalFile, outside)
        Files.createSymbolicLink(f.journalFile, outside)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2ClosedOwnerCannotObserve() {
        val f = fixture()
        val closed = owner(f)
        closed.close()
        assertThrows(Exception::class.java) {
            closed.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3b2RevokedHostPoisonsOwnerPermanently() {
        val f = fixture()
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
            f.hostClosed.set(true)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2RenamedRootLockPoisonsOwnerEvenIfRestored() {
        val f = fixture()
        owner(f).use { owned ->
            val original = f.root.resolve("finance9-dev-root.lock")
            val moved = f.root.resolve("moved-root-lock")
            Files.move(original, moved)
            Files.createFile(original)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
            Files.delete(original)
            Files.move(moved, original)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3b2RootPathReplacementRejectsOldOwner() {
        val f = fixture()
        owner(f).use { owned ->
            Files.move(f.root, sandbox.resolve("relocated-root"))
            Files.createDirectory(f.root)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    private fun writeSelected(
        f: Fixture,
        pointer: ActiveGenerationPointer,
        nameSequence: Long = pointer.sequence,
    ): Path = Files.write(
        f.root.resolve("bootstrap/active/active-" +
            nameSequence.toString().padStart(20, '0') + ".bin"),
        ActiveGenerationPointerCodec.encode(pointer),
    )

    @Test fun b3c0OriginFullPointerBoundToSameOwnerAndTreeUnchanged() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val before = tree(f.root)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            assertEquals(f.ticket.origin, result.selected)
            assertEquals(f.ticket.origin, result.operationPhase.origin)
            assertEquals(BootstrapPhase.VALIDATED, result.operationPhase.phase)
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c0TargetPlusOneFullPointerObservedWithoutActivation() {
        val f = fixture(phase = BootstrapPhase.SWITCHED)
        val target = ActiveGenerationPointer(32L, f.ticket.target)
        writeSelected(f, f.ticket.origin)
        writeSelected(f, target)
        owner(f).use { owned ->
            val observed = owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            assertEquals(target, observed.selected)
            assertEquals(BootstrapPhase.SWITCHED, observed.operationPhase.phase)
            assertFalse(observed.operationPhase.materialWritesAccepted)
        }
    }

    @Test fun b3c0ForeignGenerationCannotMasqueradeAsSelectedPointer() {
        val f = fixture()
        writeSelected(f, ActiveGenerationPointer(31L, StorageGenerationId("foreign")))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0SameIdSequencePlusTwoABARejected() {
        val f = fixture()
        writeSelected(f, ActiveGenerationPointer(33L, f.ticket.origin.generationId))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0MissingPointerFailsClosedWithoutCreatingRecords() {
        val f = fixture()
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
            assertEquals(before, tree(f.root))
        }
    }

    @Test fun b3c0CorruptActivePointerEnvelopeFailsClosed() {
        val f = fixture()
        val file = writeSelected(f, f.ticket.origin)
        val bytes = Files.readAllBytes(file)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(file, bytes)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0PointerFilenameSequenceMismatchFailsClosed() {
        val f = fixture()
        writeSelected(f, f.ticket.origin, nameSequence = 32L)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0ActivePointerSymlinkFailsClosed() {
        val f = fixture()
        val file = writeSelected(f, f.ticket.origin)
        val outside = sandbox.resolve("pointer-outside")
        Files.move(file, outside)
        Files.createSymbolicLink(file, outside)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0ActivePointerHardlinkFailsClosed() {
        val f = fixture()
        val file = writeSelected(f, f.ticket.origin)
        Files.createLink(sandbox.resolve("pointer-hardlink"), file)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0ClosedOwnerCannotObservePointer() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val closed = owner(f)
        closed.close()
        assertThrows(Exception::class.java) {
            closed.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3c0HostRevocationPoisonsOwnerBeforePointerObservation() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
            f.hostClosed.set(true)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c0RootReplacementRejectedUnderOldLease() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        owner(f).use { owned ->
            Files.move(f.root, sandbox.resolve("moved-b3c0-root"))
            Files.createDirectory(f.root)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation)
            }
        }
    }

    private fun originalFenceFile(
        f: Fixture,
        generation: StorageGenerationId = f.ticket.target,
    ): Path = f.root.resolve("bootstrap/replay-fences/fence-" +
        MaintenancePathIdentity.sha256Hex(generation.value) +
        "-00000000000000000001.bin")

    private fun installOriginalFence(
        f: Fixture,
        kind: MaintenanceOperationKind = MaintenanceOperationKind.RESTORE,
        generation: StorageGenerationId = f.ticket.target,
    ): Path {
        FileGenerationReplayFence(f.root).install(kind, generation)
        return originalFenceFile(f, generation)
    }

    @Test fun b3c1AbsentFenceIsDistinctAndDoesNotMutateExistingTree() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val before = tree(f.root)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            assertEquals(FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.ABSENT,
                result.replayFence)
            assertEquals(f.ticket.origin, result.pointerPhase.selected)
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c1OriginalRestorationFenceMatchingAndTreeUnchanged() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        installOriginalFence(f)
        val before = tree(f.root)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            assertEquals(FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.PRESENT_MATCHING,
                result.replayFence)
            assertEquals(f.ticket.operation, result.pointerPhase.operationPhase.operationId)
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c1SelectedTargetPlusOneWithFenceOnlyObservedNotActivated() {
        val f = fixture(phase = BootstrapPhase.SWITCHED)
        writeSelected(f, f.ticket.origin)
        val target = ActiveGenerationPointer(32L, f.ticket.target)
        writeSelected(f, target)
        installOriginalFence(f)
        owner(f).use { owned ->
            val result = owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            assertEquals(target, result.pointerPhase.selected)
            assertEquals(FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.PRESENT_MATCHING,
                result.replayFence)
        }
    }

    @Test fun b3c1ForeignFenceKindCannotAppearAsAbsent() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val other = MaintenanceOperationKind.values().first {
            it != MaintenanceOperationKind.RESTORE && it != MaintenanceOperationKind.RESET
        }
        installOriginalFence(f, kind = other)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1ForeignFenceGenerationOnExpectedPrefixRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val foreign = StorageGenerationId("b3c1-foreign-generation")
        val oldFile = installOriginalFence(f, generation = foreign)
        Files.move(oldFile, originalFenceFile(f))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1UnexpectedFenceSequenceTwoRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val original = installOriginalFence(f)
        Files.move(original, original.resolveSibling(
            original.fileName.toString().replace(
                "00000000000000000001.bin", "00000000000000000002.bin",
            )
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1CorruptOriginalEnvelopeRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = installOriginalFence(f)
        val bytes = Files.readAllBytes(file)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(file, bytes)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1ReplayFenceSymlinkRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = installOriginalFence(f)
        val external = sandbox.resolve("b3c1-outside-fence")
        Files.move(file, external)
        Files.createSymbolicLink(file, external)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1ReplayFenceHardlinkRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = installOriginalFence(f)
        Files.createLink(sandbox.resolve("b3c1-fence-hardlink"), file)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1OwnerHostRevocationPoisonsFenceObservation() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        installOriginalFence(f)
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c1ClosedOwnerCannotObserveOriginalFence() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        installOriginalFence(f)
        val owned = owner(f)
        owned.close()
        assertThrows(Exception::class.java) {
            owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
        }
    }

    @Test fun b3c1RootReplacementUnderOldLeaseFailsClosed() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        installOriginalFence(f)
        owner(f).use { owned ->
            Files.move(f.root, sandbox.resolve("b3c1-moved-root"))
            Files.createDirectory(f.root)
            assertThrows(Exception::class.java) {
                owned.observeOriginalOperationPointerPhaseFenceDevOnly(f.ticket.operation)
            }
        }
    }


    private fun b3c3aCreateFiveMainFiles(f: Fixture): Path {
        val target = Files.createDirectory(
            f.root.resolve("generations").resolve(
                "generation-" + MaintenancePathIdentity.sha256Hex(f.ticket.target.value)
            )
        )
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            Files.write(target.resolve(name), byteArrayOf(1, 2, 3))
        }
        return target
    }

    @Test fun b3c3aFiveExistingFilesAndEmptyWalSidecarsWithoutMutation() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.write(target.resolve("reality.db-wal"), ByteArray(32))
        Files.write(target.resolve("reality.db-shm"), ByteArray(4096))
        val before = tree(f.root)
        owner(f).use { owned ->
            val observed = owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            assertEquals(f.ticket.operation, observed.operationId)
            assertEquals(f.ticket.target, observed.targetGenerationId)
            assertEquals(GenerationStoreFiles.WORKSPACE_V2.toSet(),
                observed.files.map { it.name }.toSet())
            assertTrue(observed.files.all { it.mainBytes == 3L })
            assertEquals(32L, observed.files.single { it.name == "reality.db" }.walBytes)
            assertEquals(4096L, observed.files.single { it.name == "reality.db" }.shmBytes)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3aMissingGenerationNeverCreatedByObservation() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3aMissingOneDatabaseFailsClosed() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.delete(target.resolve("workspace.db"))
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3aSymlinkDatabaseCannotPassAnchoredProfile() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.delete(target.resolve("workspace.db"))
        Files.createSymbolicLink(target.resolve("workspace.db"), Path.of("reality.db"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3aHardlinkDatabaseCannotPassAnchoredProfile() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.delete(target.resolve("workspace.db"))
        Files.createLink(target.resolve("workspace.db"), target.resolve("reality.db"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3aMaterialWalFramesAreNotAnEmptyMetadataSidecar() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.write(target.resolve("reality.db-wal"), ByteArray(33))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3aJournalSidecarRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        Files.write(target.resolve("reality.db-journal"), byteArrayOf(1))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3aForeignFullPointerRejected() {
        val f = fixture()
        b3c3aCreateFiveMainFiles(f)
        writeSelected(f, ActiveGenerationPointer(33L, f.ticket.source))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3aClosedHostRevokesAndPoisonsProfile() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3aCreateFiveMainFiles(f)
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
            f.hostClosed.set(true)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalWalFileProfileDevOnly(f.ticket.operation)
            }
        }
    }


    private fun b3c3bBindOriginalTargetDigest(f: Fixture): String {
        val target = f.root.resolve("generations").resolve(
            "generation-" + MaintenancePathIdentity.sha256Hex(f.ticket.target.value)
        )
        val combined = MessageDigest.getInstance("SHA-256")
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            combined.update(digest(Files.readAllBytes(target.resolve(name))))
        }
        val expected = hex(combined.digest())
        val original = f.ticket.copy(targetHash = expected)
        val raw = ticketBytes(original)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(original, hex(digest(raw)))
        ))
        return expected
    }

    @Test fun b3c3bFiveOriginalDbDigestMatchesTicketAndDoesNotMutateTree() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3aCreateFiveMainFiles(f)
        val expected = b3c3bBindOriginalTargetDigest(f)
        val before = tree(f.root)
        owner(f).use { owned ->
            val observed = owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            assertEquals(expected, observed.sha256)
            assertEquals(f.ticket.target, observed.targetGenerationId)
            assertEquals(f.ticket.operation, observed.operationId)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3bSameSizeModifiedBytesDoNotPassOriginalDigest() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        Files.write(target.resolve("reality.db"), byteArrayOf(3, 2, 1))
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3bCoherentJ1IntentWithWrongTargetHashRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        val changed = f.ticket.copy(targetHash = "0".repeat(64))
        val raw = ticketBytes(changed)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(changed, hex(digest(raw)))
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3bMissingOriginalDbRejectedWithoutCreatingIt() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        Files.delete(target.resolve("workspace.db"))
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3bSymlinkOriginalDbRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        Files.delete(target.resolve("workspace.db"))
        Files.createSymbolicLink(target.resolve("workspace.db"), Path.of("reality.db"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3bMaterialWalSidecarRejectedBeforeHash() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val target = b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        Files.write(target.resolve("reality.db-wal"), ByteArray(33))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3bClosedHostFailsAndPoisonsOwner() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
            f.hostClosed.set(true)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3bForeignOperationCannotBorrowHash() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3aCreateFiveMainFiles(f)
        b3c3bBindOriginalTargetDigest(f)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalTargetFingerprintDevOnly(
                    MaintenanceOperationId("another-operation-b3c3b")
                )
            }
        }
    }


    private fun b3c3c0PriorJournalFile(f: Fixture): Path =
        f.root.resolve("bootstrap/journal/journal-" +
            MaintenancePathIdentity.sha256Hex(f.ticket.priorOperation.value) +
            "-00000000000000000001.bin")

    private fun b3c3c0PrepareOriginalSource(f: Fixture): Path {
        b3c3aCreateFiveMainFiles(f)
        val targetHash = b3c3bBindOriginalTargetDigest(f)
        val source = Files.createDirectory(
            f.root.resolve("generations").resolve(
                "generation-" + MaintenancePathIdentity.sha256Hex(f.ticket.source.value)
            )
        )
        val compound = MessageDigest.getInstance("SHA-256")
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            val data = byteArrayOf(4, 5, 6)
            Files.write(source.resolve(name), data)
            compound.update(digest(data))
        }
        val sourceHash = hex(compound.digest())
        val ticket = f.ticket.copy(sourceHash = sourceHash, targetHash = targetHash)
        val raw = ticketBytes(ticket)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(ticket, hex(digest(raw)))
        ))
        Files.write(b3c3c0PriorJournalFile(f), BootstrapJournalCodec.encode(
            1L, BootstrapJournalEntry(
                f.ticket.priorOperation, MaintenanceOperationKind.RESTORE,
                StorageGenerationId("sql14-previous"), f.ticket.source,
                BootstrapPhase.COMPLETED, materialWritesAccepted = true
            )
        ))
        return source
    }

    @Test fun b3c3c0OriginalSourceDigestMatchesAndTreeUnchanged() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c0PrepareOriginalSource(f)
        val original = Sql16OriginalTicketIntentCodec.decodeTicket(
            Files.readAllBytes(f.ticketFile)
        ).first
        val before = tree(f.root)
        owner(f).use { owned ->
            val observed = owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            assertEquals(original.sourceHash, observed.sha256)
            assertEquals(f.ticket.source, observed.sourceGenerationId)
            assertEquals(f.ticket.operation, observed.operationId)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c0SameSizeCorruptedSourceBytesFailClosed() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val source = b3c3c0PrepareOriginalSource(f)
        Files.write(source.resolve("reality.db"), byteArrayOf(6, 5, 4))
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c0CoherentJ1IntentWithWrongSourceHashRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c0PrepareOriginalSource(f)
        val old = Sql16OriginalTicketIntentCodec.decodeTicket(
            Files.readAllBytes(f.ticketFile)
        ).first
        val changed = old.copy(sourceHash = "0".repeat(64))
        val raw = ticketBytes(changed)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(changed, hex(digest(raw)))
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c0MissingCompletedPriorJournalRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c0PrepareOriginalSource(f)
        Files.delete(b3c3c0PriorJournalFile(f))
        val before = tree(f.root)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c0PriorJournalWithoutAcceptedWritesRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c0PrepareOriginalSource(f)
        Files.write(b3c3c0PriorJournalFile(f), BootstrapJournalCodec.encode(
            1L, BootstrapJournalEntry(
                f.ticket.priorOperation, MaintenanceOperationKind.RESTORE,
                StorageGenerationId("sql14-previous"), f.ticket.source,
                BootstrapPhase.COMPLETED, materialWritesAccepted = false
            )
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c0MissingSourceDatabaseRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val source = b3c3c0PrepareOriginalSource(f)
        Files.delete(source.resolve("workspace.db"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c0MaterialSourceWalSidecarRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val source = b3c3c0PrepareOriginalSource(f)
        Files.write(source.resolve("reality.db-wal"), ByteArray(33))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c0RevokedHostPoisonsSourceObserver() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c0PrepareOriginalSource(f)
        owner(f).use { owned ->
            f.hostClosed.set(false)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
            f.hostClosed.set(true)
            assertThrows(IllegalStateException::class.java) {
                owned.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
        }
    }


    private fun b3c3c1aRebindJ1PriorHash(f: Fixture, hash: String) {
        val old = Sql16OriginalTicketIntentCodec.decodeTicket(
            Files.readAllBytes(f.ticketFile),
        ).first
        val next = old.copy(priorTicketHash = hash)
        val raw = ticketBytes(next)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(
            Sql16OriginalIntent(next, hex(digest(raw))),
        ))
    }

    /** Only a synthetic original-ticket/fence fixture; NOT real SQLite15 admission. */
    private fun b3c3c1aHistoricalSql15Ticket(
        f: Fixture, target: StorageGenerationId = f.ticket.source,
        sql14PriorHash: String = "d".repeat(64),
    ): Path {
        b3c3c0PrepareOriginalSource(f)
        val sql14 = StorageGenerationId("sql14-previous")
        val payload = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { out ->
                out.writeUTF("FARO_SQL15_EVIDENCE2_CUTOVER_V1")
                out.writeUTF(f.ticket.priorOperation.value)
                out.writeLong(f.ticket.origin.sequence - 1L)
                out.writeUTF(sql14.value)
                out.writeUTF(target.value)
                out.writeUTF(sql14.value)
                out.writeUTF("a".repeat(64))
                out.writeUTF("b".repeat(64))
                out.writeUTF("c".repeat(64))
                out.writeUTF(sql14PriorHash)
                out.writeUTF("sql14-prior")
            }
            b.toByteArray()
        }
        val raw = payload + digest(payload)
        val path = f.root.resolve("bootstrap/sql15-evidence2-cutover.ticket")
        Files.write(path, raw)
        b3c3c1aRebindJ1PriorHash(f, hex(digest(raw)))
        installOriginalFence(f, generation = f.ticket.source)
        return path
    }

    @Test fun b3c3c1aOriginalHistoricalTicketFenceTreeUnchanged() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val ticket = b3c3c1aHistoricalSql15Ticket(f)
        val before = tree(f.root)
        owner(f).use { owned ->
            val observed = owned.observeOriginalSql15PredecessorTicketFenceDevOnly(
                f.ticket.operation,
            )
            assertEquals(f.ticket.origin, observed.selectedSql15)
            assertEquals(f.ticket.priorOperation, observed.completedSql15Operation)
            assertEquals(hex(digest(Files.readAllBytes(ticket))), observed.originalSql15TicketSha256)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c1aMissingOriginalSql15TicketRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        Files.delete(b3c3c1aHistoricalSql15Ticket(f))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1aTicketChecksumCorruptionRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val path = b3c3c1aHistoricalSql15Ticket(f)
        val bytes = Files.readAllBytes(path)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(path, bytes)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1aCoherentIntentWrongPriorHashRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1aHistoricalSql15Ticket(f)
        b3c3c1aRebindJ1PriorHash(f, "0".repeat(64))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1aMissingPriorRestoreFenceRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1aHistoricalSql15Ticket(f)
        Files.delete(originalFenceFile(f, f.ticket.source))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1aMigrationFenceCannotImpersonateRestore() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1aHistoricalSql15Ticket(f)
        Files.delete(originalFenceFile(f, f.ticket.source))
        installOriginalFence(f, MaintenanceOperationKind.MIGRATION, f.ticket.source)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1aWrongHistoricalSql15TargetWithCoherentHashRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1aHistoricalSql15Ticket(f, StorageGenerationId("foreign-sql15"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql15PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }


    private fun b3c3c1bOriginalSql14JournalFile(
        f: Fixture,
        operation: MaintenanceOperationId = MaintenanceOperationId("sql14-prior"),
    ): Path = f.root.resolve("bootstrap/journal/journal-" +
        MaintenancePathIdentity.sha256Hex(operation.value) +
        "-00000000000000000001.bin")

    /** Mutating fixture setup ONLY, never inside observed Maintenance owner. */
    private fun b3c3c1bOriginalSql14Ticket(
        f: Fixture,
        operation: MaintenanceOperationId = MaintenanceOperationId("sql14-prior"),
        target: StorageGenerationId = StorageGenerationId("sql14-previous"),
        archiveSource: StorageGenerationId = StorageGenerationId("sql13-previous"),
        writeLinkedHistory: Boolean = true,
    ): Path {
        val sql13 = StorageGenerationId("sql13-previous")
        val origin = ActiveGenerationPointer(f.ticket.origin.sequence - 2L, sql13)
        val payload = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { out ->
                out.writeUTF("FARO_SQL14_EVIDENCE2_CUTOVER_V1")
                out.writeUTF(operation.value)
                out.writeLong(origin.sequence)
                out.writeUTF(origin.generationId.value)
                out.writeUTF(target.value)
                out.writeUTF(archiveSource.value)
                out.writeUTF("a".repeat(64))
                out.writeUTF("b".repeat(64))
                out.writeUTF("c".repeat(64))
            }
            b.toByteArray()
        }
        val raw = payload + digest(payload)
        val path = f.root.resolve("bootstrap/sql14-evidence2-cutover.ticket")
        Files.write(path, raw)
        if (!writeLinkedHistory) return path
        b3c3c1aHistoricalSql15Ticket(f, sql14PriorHash = hex(digest(raw)))
        Files.write(b3c3c1bOriginalSql14JournalFile(f, operation), BootstrapJournalCodec.encode(
            1L, BootstrapJournalEntry(
                operation, MaintenanceOperationKind.RESTORE, sql13, target,
                BootstrapPhase.COMPLETED, materialWritesAccepted = true,
            )
        ))
        installOriginalFence(f, generation = target)
        return path
    }

    @Test fun b3c3c1bArchiveSourceDistinctFromLiveOriginUsesTheOriginalLinkedTicket() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val provenance = StorageGenerationId("sql13-archived-copy")
        val ticket = b3c3c1bOriginalSql14Ticket(f, archiveSource = provenance)
        val before = tree(f.root)
        owner(f).use { hold ->
            val record = checkNotNull(FileSql16DevExistingRecordSnapshotReader(f.root).readOriginalSql14TicketDevOnly())
            assertEquals(provenance, record.source)
            assertEquals(StorageGenerationId("sql13-previous"), record.origin.generationId)
            val attested = hold.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            assertEquals(hex(digest(Files.readAllBytes(ticket))), attested.originalSql14TicketSha256)
            assertEquals(record.selectedSql14, attested.selectedSql14)
            assertEquals(f.ticket.origin, attested.selectedSql15)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c1bArchiveSourceCannotBeTheTargetEvenWithLinkedChecksums() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f, archiveSource = StorageGenerationId("sql14-previous"))
        owner(f).use { hold ->
            assertThrows(IllegalStateException::class.java) {
                hold.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bLiveOriginCannotBeTheTargetEvenWithDifferentArchiveSource() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        // Invalid raw ticket only: a real journal constructor independently forbids origin==target.
        b3c3c1bOriginalSql14Ticket(f, target = StorageGenerationId("sql13-previous"),
            archiveSource = StorageGenerationId("sql13-archived-copy"), writeLinkedHistory = false)
        owner(f).use {
            assertThrows(IllegalStateException::class.java) {
                FileSql16DevExistingRecordSnapshotReader(f.root).readOriginalSql14TicketDevOnly()
            }
        }
    }

    @Test fun b3c3c1bOriginalSql14TicketFenceTreeUnchanged() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val ticket = b3c3c1bOriginalSql14Ticket(f)
        val before = tree(f.root)
        owner(f).use { owned ->
            val observed = owned.observeOriginalSql14PredecessorTicketFenceDevOnly(
                f.ticket.operation,
            )
            assertEquals(MaintenanceOperationId("sql14-prior"), observed.completedSql14Operation)
            assertEquals(StorageGenerationId("sql14-previous"), observed.selectedSql14.generationId)
            assertEquals(f.ticket.origin, observed.selectedSql15)
            assertEquals(hex(digest(Files.readAllBytes(ticket))), observed.originalSql14TicketSha256)
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun b3c3c1bMissingOriginalSql14TicketRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        Files.delete(b3c3c1bOriginalSql14Ticket(f))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14ChecksumCorruptionRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = b3c3c1bOriginalSql14Ticket(f)
        val raw = Files.readAllBytes(file)
        raw[raw.lastIndex] = (raw.last().toInt() xor 1).toByte()
        Files.write(file, raw)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bCoherentSql14PayloadWithChangedHashRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = b3c3c1bOriginalSql14Ticket(f)
        val raw = Files.readAllBytes(file)
        val payload = raw.copyOfRange(0, raw.size - 32)
        payload[payload.lastIndex] = 'd'.code.toByte()
        Files.write(file, payload + digest(payload))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14OperationMismatchRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f, operation = MaintenanceOperationId("foreign-prior"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14TargetMismatchRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f, target = StorageGenerationId("foreign-sql14"))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14JournalMissingRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f)
        Files.delete(b3c3c1bOriginalSql14JournalFile(f))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14JournalWithoutAcceptanceRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f)
        Files.write(b3c3c1bOriginalSql14JournalFile(f), BootstrapJournalCodec.encode(
            1L, BootstrapJournalEntry(
                MaintenanceOperationId("sql14-prior"), MaintenanceOperationKind.RESTORE,
                StorageGenerationId("sql13-previous"), StorageGenerationId("sql14-previous"),
                BootstrapPhase.COMPLETED, materialWritesAccepted = false,
            )
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14JournalWrongPhaseRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f)
        Files.write(b3c3c1bOriginalSql14JournalFile(f), BootstrapJournalCodec.encode(
            1L, BootstrapJournalEntry(
                MaintenanceOperationId("sql14-prior"), MaintenanceOperationKind.RESTORE,
                StorageGenerationId("sql13-previous"), StorageGenerationId("sql14-previous"),
                BootstrapPhase.VALIDATED, materialWritesAccepted = false,
            )
        ))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14RestoreFenceMissingRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f)
        Files.delete(originalFenceFile(f, StorageGenerationId("sql14-previous")))
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14MigrationFenceRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        b3c3c1bOriginalSql14Ticket(f)
        val target = StorageGenerationId("sql14-previous")
        Files.delete(originalFenceFile(f, target))
        installOriginalFence(f, MaintenanceOperationKind.MIGRATION, target)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }

    @Test fun b3c3c1bSql14TicketHardlinkRejected() {
        val f = fixture()
        writeSelected(f, f.ticket.origin)
        val file = b3c3c1bOriginalSql14Ticket(f)
        Files.createLink(sandbox.resolve("sql14-ticket-linked"), file)
        owner(f).use { owned ->
            assertThrows(Exception::class.java) {
                owned.observeOriginalSql14PredecessorTicketFenceDevOnly(f.ticket.operation)
            }
        }
    }


    private fun validG2EpochFixture(
        reviewEnrollment: Boolean = false, productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false,
        productDashboardEnrollment: Boolean = false,
        productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false,
        productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false,
    ): Fixture = fixture(reviewEnrollment = reviewEnrollment, productObjectiveEnrollment = productObjectiveEnrollment,
        productFinanceEnrollment = productFinanceEnrollment, productFinanceWriteEnrollment = productFinanceWriteEnrollment, productAccountEnrollment = productAccountEnrollment, productExpenseEnrollment = productExpenseEnrollment,
        productIncomeEnrollment = productIncomeEnrollment, productMatterEnrollment = productMatterEnrollment, productMatterWriteEnrollment = productMatterWriteEnrollment, productObjectiveWriteEnrollment = productObjectiveWriteEnrollment, productObligationEnrollment = productObligationEnrollment, productTransferEnrollment = productTransferEnrollment, productDashboardEnrollment = productDashboardEnrollment, productKitchenEnrollment = productKitchenEnrollment, productKitchenMenuEnrollment = productKitchenMenuEnrollment, productSmartCompraEnrollment = productSmartCompraEnrollment, productCommerceEnrollment = productCommerceEnrollment).also {
        writeSelected(it, it.ticket.origin)
        b3c3c1bOriginalSql14Ticket(it)
    }

    private fun g2OriginStoreFile(f: Fixture): Path = f.root.resolve("generations").resolve(
        "generation-" + MaintenancePathIdentity.sha256Hex(f.ticket.source.value)
    ).resolve(GenerationStoreFiles.WORKSPACE_V2.first())

    @Test fun g2EpochValidAndTreeUnchangedThenExpires() {
        val f = validG2EpochFixture()
        val original = tree(f.root)
        lateinit var escaped: FileSql16DevRootLeaseOwner.SnapshotEpochDevOnly
        owner(f).use { o ->
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) {
                escaped = it
                val start = it.requireCurrentDevOnly()
                assertEquals(start, it.requireCurrentDevOnly())
                assertEquals(original, tree(f.root))
                start
            }
            assertEquals(original, tree(f.root))
            assertThrows(IllegalStateException::class.java) { escaped.requireCurrentDevOnly() }
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) {
                it.requireCurrentDevOnly()
                assertThrows(IllegalStateException::class.java) { escaped.requireCurrentDevOnly() }
            }
            assertEquals(original, tree(f.root))
        }
    }

    @Test fun g2EpochForeignThreadRejectedWithoutWaitingForGate() {
        val f = validG2EpochFixture()
        owner(f).use { o ->
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                val result = java.util.concurrent.atomic.AtomicReference<Throwable>()
                val worker = Thread {
                    result.set(runCatching { epoch.requireCurrentDevOnly() }.exceptionOrNull())
                }.apply { isDaemon = true }
                worker.start()
                worker.join(3000)
                assertFalse(worker.isAlive, "The foreign thread must not wait on the owner's lock")
                assertTrue(result.get() is IllegalStateException)
                epoch.requireCurrentDevOnly()
            }
        }
    }

    @Test fun g2EpochSameOwnerCannotNest() {
        val f = validG2EpochFixture()
        owner(f).use { o ->
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                var second = false
                assertThrows(IllegalStateException::class.java) {
                    o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { second = true }
                }
                assertFalse(second)
                epoch.requireCurrentDevOnly()
            }
        }
    }

    @Test fun g2EpochSameContentNewInodePoisonsEvenIfOriginalRestored() {
        val f = validG2EpochFixture()
        val db = g2OriginStoreFile(f)
        val original = db.resolveSibling("g2-test-hold-original")
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                    Files.move(db, original)
                    Files.copy(original, db)
                    try {
                        assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                    } finally {
                        Files.delete(db)
                        Files.move(original, db)
                    }
                    assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                }
            }
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { it.requireCurrentDevOnly() }
        }
    }

    @Test fun p2S1BRejectsByteIdenticalReplacementOfSelectedPointer() {
        val f = validG2EpochFixture()
        val selected = writeSelected(f, f.ticket.origin)
        val original = f.root.resolve("pointer-kept-original")
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                    Files.move(selected, original)
                    Files.copy(original, selected, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
                    try {
                        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(f.root).readPointerFull())
                        assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                    } finally {
                        Files.delete(selected)
                        Files.move(original, selected)
                    }
                    assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                }
            }
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { it.requireCurrentDevOnly() }
        }
    }

    @Test fun p2S1BRejectsNewActiveDirectoryEvenWhenPointerInodeIsUnchanged() {
        val f = validG2EpochFixture()
        val selected = writeSelected(f, f.ticket.origin)
        val active = selected.parent
        val stable = active.resolveSibling("active-kept-original")
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                    Files.move(active, stable)
                    Files.createDirectory(active)
                    Files.move(stable.resolve(selected.fileName), selected)
                    try {
                        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(f.root).readPointerFull())
                        assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                    } finally {
                        Files.move(selected, stable.resolve(selected.fileName))
                        Files.delete(active)
                        Files.move(stable, active)
                    }
                    assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                }
            }
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { it.requireCurrentDevOnly() }
        }
    }

    @Test fun g2EpochDisallowsFullPointerAba() {
        val f = validG2EpochFixture()
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) {
                    val before = f.ticket.origin
                    writeSelected(f, ActiveGenerationPointer(before.sequence + 1L, f.ticket.target))
                    writeSelected(f, ActiveGenerationPointer(before.sequence + 2L, before.generationId))
                }
            }
        }
    }

    @Test fun g2EpochRejectsNewOptionalSidecarAfterCapture() {
        val f = validG2EpochFixture()
        val db = g2OriginStoreFile(f)
        val wal = db.resolveSibling(db.fileName.toString() + "-wal")
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) {
                    Files.createFile(wal)
                }
            }
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) {
                it.requireCurrentDevOnly()
            }
        }
    }

    @Test fun g2EpochHostRevokedCannotReauthorizeTheSameOwner() {
        val f = validG2EpochFixture()
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { epoch ->
                    f.hostClosed.set(false)
                    assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                    f.hostClosed.set(true)
                    assertThrows(IllegalStateException::class.java) { epoch.requireCurrentDevOnly() }
                }
            }
            assertThrows(IllegalStateException::class.java) { o.assertFilesystemLeaseLiveDevOnly() }
        }
    }

    @Test fun g2EpochOriginalTicketCannotBeBorrowedForAnotherOperation() {
        val f = validG2EpochFixture()
        owner(f).use { o ->
            var observed = false
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(MaintenanceOperationId("g2-other-operation")) {
                    observed = true
                }
            }
            assertFalse(observed)
            o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { it.requireCurrentDevOnly() }
        }
    }

    private fun g3Generation(f: Fixture, id: StorageGenerationId): Path =
        f.root.resolve("generations").resolve("generation-" + MaintenancePathIdentity.sha256Hex(id.value))

    // Test exporter instance only. Null is the original, stable 2020 fixture.
    private var d01MatterAnchor: java.time.LocalDate? = null

    private fun g3NativeFifteen(file: Path, planningDemo: Boolean = false, productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false,
        productDashboardEnrollment: Boolean = false,
        productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false,
        productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false,
    ) {
        RealityStore(file.toString(), planningStage8 = true).use { db ->
            if (planningDemo) seedSyntheticPlanningDemo(db)
            if (productMatterEnrollment) db.run(TransactionId("p0c-build-matter")) { scope ->
                val selected = Sql16DevSyntheticEnrollment.productMatterIds
                (selected + "p0c-matter-forbidden").forEachIndexed { index, id ->
                    val number = index + 1
                    db.matterPersistence.upsert(MatterRecord(
                        MatterId.of(id), MatterTitle.of("Asunto demo $number"), MatterDetail.of("Sólo ProductFirst DEV"),
                        if (number == 6) MatterStatus.OPEN else MatterStatus.WAITING,
                        when {
                            number == 6 -> null
                            number in 2..5 && d01MatterAnchor != null ->
                                checkNotNull(d01MatterAnchor).minusDays(2).atStartOfDay(java.time.ZoneOffset.UTC)
                                    .toInstant().toEpochMilli()
                            else -> 1_606_780_800_000L + number * 86_400_000L
                        },
                        1_600_000_000_000L,
                    ), scope)
                }
                AtomicApplyTransactionDecision.Commit(Unit)
            }
            if (productObjectiveEnrollment) db.run(TransactionId("p002b-build-objective")) { scope ->
                db.objectivePersistence.upsert(ObjectiveRecord(
                    ObjectiveId.of(Sql16DevSyntheticEnrollment.PRODUCT_OBJECTIVE),
                    ObjectiveTitle.of("Practicar dibujo técnico"),
                    ObjectiveDetail.of("Objetivo de la imagen sintética ProductFirst DEV"),
                    ObjectiveStatus.ACTIVE, 1_600_000_000_000L,
                    details = ObjectiveDetails(dueDate = java.time.LocalDate.of(2020, 12, 1)),
                ), scope)
                AtomicApplyTransactionDecision.Commit(Unit)
            }
        }
        if (!productKitchenMenuEnrollment && !productKitchenEnrollment && !productDashboardEnrollment && !productObjectiveEnrollment && !productFinanceEnrollment && !productObligationEnrollment && !productFinanceWriteEnrollment && !productAccountEnrollment && !productExpenseEnrollment && !productIncomeEnrollment && !productTransferEnrollment && !productMatterWriteEnrollment && !productObjectiveWriteEnrollment) androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { sql ->
            sql.execSQL("PRAGMA foreign_keys=ON")
            sql.execSQL("INSERT INTO finance_account VALUES ('g3-fixture','Efectivo','ARS','CASH')")
            sql.execSQL("INSERT INTO finance_account_opening VALUES ('g3-fixture','opening',100)")
        }
        ar.com.faro.v5.store.reality.RealityFinance9StagedFilePort.migrateTrustedStagedEight(
            file, "g3-fixture", "e".repeat(64), 1L
        )
        ar.com.faro.v5.store.reality.RealityHousehold10StagedFilePort.migrateTrustedStagedNine(file)
        ar.com.faro.v5.store.reality.RealityHousehold11StagedFilePort.migrateTrustedStagedTen(file)
        ar.com.faro.v5.store.reality.RealityHousehold12StagedFilePort.migrateTrustedStagedEleven(file) {}
        ar.com.faro.v5.store.reality.RealityHousehold13StagedFilePort.migrateTrustedStagedTwelve(file)
        ar.com.faro.v5.store.reality.RealityHousehold14StagedFilePort.migrateOrVerifyTrustedStagedFourteen(file) {}
        ar.com.faro.v5.store.reality.RealityHousehold15StagedFilePort.migrateOrVerifyTrustedStagedFifteen(file) {}
    }

    /** Build-only staging input; no Android principal, grants, exported fixture hook or live writes. */
    private fun seedSyntheticPlanningDemo(db: RealityStore) {
        db.run(TransactionId("w09-build-synthetic-planning-v2")) { scope ->
            fun objective(id: String, title: String) = ObjectiveRecord(
                ObjectiveId.of(id), ObjectiveTitle.of(title), ObjectiveDetail.of("Sólo imagen sintética DEV"),
                ObjectiveStatus.ACTIVE, 1_600_000_000_000L,
                details = ObjectiveDetails(dueDate = java.time.LocalDate.of(2020, 12, 1)),
            )
            fun matter(id: String, title: String) = MatterRecord(
                MatterId.of(id), MatterTitle.of(title), MatterDetail.of("Sólo imagen sintética DEV"),
                MatterStatus.OPEN, 1_606_780_800_000L, 1_600_000_000_000L,
            )
            db.objectivePersistence.upsert(objective(Sql16DevSyntheticEnrollment.DEMO_OBJECTIVE, "Capacitación sintética"), scope)
            db.objectivePersistence.upsert(objective("w09-other-objective", "Objetivo demo ajeno"), scope)
            db.matterPersistence.upsert(matter(Sql16DevSyntheticEnrollment.DEMO_MATTER, "Trámite sintético"), scope)
            db.matterPersistence.upsert(matter("w09-other-matter", "Asunto demo ajeno"), scope)
            AtomicApplyTransactionDecision.Commit(Unit)
        }
    }

    private fun g3BindOriginalBytes(f: Fixture) {
        fun compound(dir: Path): String {
            val sum = MessageDigest.getInstance("SHA-256")
            GenerationStoreFiles.WORKSPACE_V2.forEach { sum.update(digest(Files.readAllBytes(dir.resolve(it)))) }
            return hex(sum.digest())
        }
        val before = checkNotNull(
            FileSql16DevExistingRecordSnapshotReader(f.root).readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation)
        )
        val ticket = f.ticket.copy(
            sourceHash = compound(g3Generation(f,f.ticket.source)),
            targetHash = compound(g3Generation(f,f.ticket.target)),
            priorTicketHash = before.priorTicketHash,
        )
        val raw = ticketBytes(ticket)
        Files.write(f.ticketFile, raw)
        Files.write(f.intentFile, Sql16OriginalTicketIntentCodec.encodeIntent(Sql16OriginalIntent(ticket, hex(digest(raw)))))
    }

    private fun g3NativeFixture(
        planningDemo: Boolean = false, reviewEnrollment: Boolean = false, productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false,
        productDashboardEnrollment: Boolean = false,
        productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false,
        productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false,
    ): Fixture = validG2EpochFixture(reviewEnrollment, productObjectiveEnrollment, productFinanceEnrollment, productFinanceWriteEnrollment, productAccountEnrollment, productExpenseEnrollment, productIncomeEnrollment, productMatterEnrollment, productMatterWriteEnrollment, productObjectiveWriteEnrollment, productObligationEnrollment, productTransferEnrollment, productDashboardEnrollment, productKitchenEnrollment, productKitchenMenuEnrollment, productSmartCompraEnrollment, productCommerceEnrollment).also { f ->
        val source = g3Generation(f, f.ticket.source)
        val target = g3Generation(f, f.ticket.target)
        for (dir in listOf(source, target))
            GenerationStoreFiles.WORKSPACE_V2.forEach { Files.delete(dir.resolve(it)) }
        val sourceReality = source.resolve(GenerationStoreFiles.REALITY)
        val targetReality = target.resolve(GenerationStoreFiles.REALITY)
        g3NativeFifteen(sourceReality, planningDemo, productObjectiveEnrollment, productFinanceEnrollment, productFinanceWriteEnrollment, productAccountEnrollment, productExpenseEnrollment, productIncomeEnrollment, productMatterEnrollment, productMatterWriteEnrollment, productObjectiveWriteEnrollment, productObligationEnrollment, productTransferEnrollment, productDashboardEnrollment, productKitchenEnrollment, productKitchenMenuEnrollment, productSmartCompraEnrollment, productCommerceEnrollment)
        Files.copy(sourceReality, targetReality)
        ar.com.faro.v5.store.reality.RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(targetReality) {}
        for (dir in listOf(source, target)) for (name in GenerationStoreFiles.WORKSPACE_V2) {
            if (name == GenerationStoreFiles.REALITY) continue
            val version = Sql16DevOfflineStageValidation.expectedVersion(name, dir == target)
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(dir.resolve(name).toString()).use { sql ->
                sql.execSQL("PRAGMA user_version=$version")
                sql.execSQL("CREATE TABLE stage_probe(id INTEGER PRIMARY KEY, note TEXT NOT NULL)")
                sql.execSQL("INSERT INTO stage_probe VALUES (1, 'fixture')")
            }
        }
        g3BindOriginalBytes(f)
    }

    private fun assertG3NoOutput(parent: Path) = Files.list(parent).use { assertEquals(0L, it.count()) }

    @Test fun g3AStagesTenActualDatabasesAndPreservesAllOriginals() {
        val f = g3NativeFixture()
        // Empty optional WAL: supported by the existing authenticated profile.
        val walName = GenerationStoreFiles.WORKSPACE + "-wal"
        Files.createFile(g3Generation(f, f.ticket.source).resolve(walName))
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("g3-private-dest"))
        owner(f).use { o ->
            val staged = o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, parent)
            assertTrue(staged.path.startsWith(parent))
            assertFalse(staged.path.startsWith(f.root))
            assertEquals(11, staged.manifest.size)
            assertEquals(0L, staged.manifest.single { it.generation == "source" && it.name == walName }.bytes)
            for (m in staged.manifest) {
                assertEquals(m.sha256, hex(digest(Files.readAllBytes(staged.path.resolve(m.generation).resolve(m.name)))))
            }
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun g3ARejectsWrongCopiedUserVersionWithoutLeavingOutput() {
        val f = g3NativeFixture()
        val db = g3Generation(f,f.ticket.target).resolve(GenerationStoreFiles.WORKSPACE)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(db.toString()).use { it.execSQL("PRAGMA user_version=3") }
        g3BindOriginalBytes(f)
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("g3-version-dest"))
        owner(f).use { o ->
            val e = assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, parent)
            }
            assertTrue(e.message.orEmpty().contains("wrong copied schema version"))
        }
        assertEquals(before, tree(f.root))
        assertG3NoOutput(parent)
    }

    @Test fun g3ARejectsForeignKeyViolationsOnCopiedDatabase() {
        val f = g3NativeFixture()
        val db = g3Generation(f,f.ticket.target).resolve(GenerationStoreFiles.WORKSPACE)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(db.toString()).use { sql ->
            sql.execSQL("PRAGMA foreign_keys=OFF")
            sql.execSQL("CREATE TABLE g3_parent(id INTEGER PRIMARY KEY)")
            sql.execSQL("CREATE TABLE g3_child(id INTEGER REFERENCES g3_parent(id))")
            sql.execSQL("INSERT INTO g3_child VALUES (17)")
        }
        g3BindOriginalBytes(f)
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("g3-fk-dest"))
        owner(f).use { o ->
            val e = assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, parent)
            }
            assertTrue(e.message.orEmpty().contains("foreign-key violations"))
        }
        assertEquals(before, tree(f.root))
        assertG3NoOutput(parent)
    }

    @Test fun g3ARejectsOutputInsideOriginalTreeOrAliasedParent() {
        val f = g3NativeFixture()
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("g3-alias-dest"))
        val alias = Files.createSymbolicLink(sandbox.resolve("g3-dest-link"), parent)
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, f.root.resolve("generations"))
            }
            assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, alias)
            }
        }
        assertEquals(before, tree(f.root))
        assertG3NoOutput(parent)
    }

    @Test fun g3ARejectsRollbackJournalBeforeCreatingPrivateCopy() {
        val f = g3NativeFixture()
        Files.createFile(g3Generation(f,f.ticket.source).resolve(GenerationStoreFiles.WORKSPACE + "-journal"))
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("g3-journal-dest"))
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, parent)
            }
        }
        assertEquals(before, tree(f.root))
        assertG3NoOutput(parent)
    }

    private fun g3BMaterialFixture(): Pair<Fixture, Path> {
        val f = g3NativeFixture()
        val original = g3Generation(f, f.ticket.source).resolve(GenerationStoreFiles.WORKSPACE)
        val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
        // Build real committed WAL in a separate fixture replica. Once files are copied
        // into the DEV source fixture, no SQLite connection has that source open.
        driver.open(original.toString()).use {
            it.prepare("PRAGMA journal_mode=WAL").use { row ->
                assertTrue(row.step())
                assertEquals("wal", row.getText(0))
            }
        }
        val replica = Files.createTempDirectory(sandbox, "g3b-replica-").resolve("fixture.db")
        Files.copy(original, replica)
        driver.open(replica.toString()).use { connection ->
            connection.execSQL("PRAGMA wal_autocheckpoint=0")
            connection.execSQL("INSERT INTO stage_probe VALUES (42, 'g3b-committed-in-sidecar')")
            assertTrue(Files.readAllBytes(original).contentEquals(Files.readAllBytes(replica)))
            for (suffix in listOf("-wal", "-shm")) {
                val sidecar = replica.resolveSibling(replica.fileName.toString() + suffix)
                assertTrue(Files.size(sidecar) > 32L)
                Files.copy(sidecar, original.resolveSibling(original.fileName.toString() + suffix))
            }
        }
        g3BindOriginalBytes(f)
        return f to original
    }

    private fun g3BMarkerCount(database: Path): Long =
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(database.toString()).use { db ->
            db.prepare("SELECT count(*) FROM stage_probe WHERE id=42 AND note='g3b-committed-in-sidecar'").use {
                assertTrue(it.step())
                it.getLong(0)
            }
        }

    @Test fun g3BPreservesCommittedWalOnlyRowAndRawShmWithoutTouchingOriginal() {
        val (f, db) = g3BMaterialFixture()
        val before = tree(f.root)
        val bare = Files.createTempDirectory(sandbox, "g3b-main-only-").resolve("main.db")
        Files.copy(db, bare)
        assertEquals(0L, g3BMarkerCount(bare))
        val dest = Files.createDirectory(sandbox.resolve("g3b-wal-dest"))
        owner(f).use { o ->
            val result = o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertTrue(result.path.startsWith(dest))
            val captured = result.path.resolve("source")
            assertFalse(Files.exists(result.path.resolve(".verification"), NOFOLLOW_LINKS))
            for (suffix in listOf("-wal", "-shm")) {
                val name = db.fileName.toString() + suffix
                val expected = Files.readAllBytes(db.resolveSibling(name))
                assertTrue(Files.readAllBytes(captured.resolve(name)).contentEquals(expected))
                assertEquals(hex(digest(expected)), result.manifest.single {
                    it.generation == "source" && it.name == name
                }.sha256)
            }
            val logical = Files.createTempDirectory(sandbox, "g3b-logical-")
            for (suffix in listOf("", "-wal"))
                Files.copy(captured.resolve(db.fileName.toString() + suffix), logical.resolve(db.fileName.toString() + suffix))
            assertEquals(1L, g3BMarkerCount(logical.resolve(db.fileName)))
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun g3BRejectsDamagedWalChecksumWithoutLeakingStage() {
        val (f, db) = g3BMaterialFixture()
        val wal = db.resolveSibling(db.fileName.toString() + "-wal")
        val bytes = Files.readAllBytes(wal)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        Files.write(wal, bytes)
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g3b-corrupt-dest"))
        owner(f).use { o ->
            val e = assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertTrue(e.message.orEmpty().contains("invalid WAL checksum"))
        }
        assertG3NoOutput(dest)
        assertEquals(before, tree(f.root))
    }

    @Test fun g3BRejectsPartialWalFrameWithoutLeakingStage() {
        val (f, db) = g3BMaterialFixture()
        val wal = db.resolveSibling(db.fileName.toString() + "-wal")
        val bytes = Files.readAllBytes(wal)
        Files.write(wal, bytes.copyOf(bytes.size - 1))
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g3b-partial-dest"))
        owner(f).use { o ->
            val e = assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertTrue(e.message.orEmpty().contains("partial WAL frame"))
        }
        assertG3NoOutput(dest)
        assertEquals(before, tree(f.root))
    }

    @Test fun g3BMaterialSuccessNeverWidensLegacyEpochOrFingerprint() {
        val (f, _) = g3BMaterialFixture()
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g3b-full-dest"))
        val strict = Files.createDirectory(sandbox.resolve("g3b-strict-dest"))
        owner(f).use { o ->
            o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertThrows(IllegalStateException::class.java) {
                o.stageAuthenticatedSnapshotDevOnly(f.ticket.operation, strict)
            }
            assertThrows(IllegalStateException::class.java) {
                o.observeOriginalSourceFingerprintDevOnly(f.ticket.operation)
            }
            var legacyEntered = false
            assertThrows(IllegalStateException::class.java) {
                o.withAuthenticatedSnapshotEpochDevOnly(f.ticket.operation) { legacyEntered = true }
            }
            assertFalse(legacyEntered)
        }
        assertG3NoOutput(strict)
        assertEquals(before, tree(f.root))
    }

    @Test fun g3BRequiresOriginalIntentBeforeCreatingOutputEvenWithValidWal() {
        val (f, _) = g3BMaterialFixture()
        Files.delete(f.intentFile)
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g3b-no-intent-dest"))
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
        }
        assertG3NoOutput(dest)
        assertEquals(before, tree(f.root))
    }

    private fun g4OutputStarted(dest: Path): Boolean = Files.list(dest).use { list -> list.findAny().isPresent }

    private fun g4Child(mode: String, f: Fixture, dest: Path): Process {
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val paths = (generateSequence(javaClass.classLoader) { it.parent }
            .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
            .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
            listOf(FaroSql16OfflineStageG4Child::class.java, FileSql16DevRootLeaseOwner::class.java,
                SingleProcessMaterialWriteGate::class.java, kotlin.Unit::class.java,
                androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                androidx.sqlite.SQLiteConnection::class.java,
                ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort::class.java).map {
                Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
            }).distinct()
        return ProcessBuilder(javaBin.toString(), "-cp", paths.joinToString(java.io.File.pathSeparator),
            FaroSql16OfflineStageG4Child::class.java.name, mode, f.root.toString(), dest.toString(),
            f.ticket.operation.value).redirectErrorStream(true).start()
    }

    private fun g4ProcessOutput(process: Process, code: Int): String {
        try {
            assertTrue(process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS), "G4 child timeout")
            val result = process.inputStream.bufferedReader().use { it.readText() }
            assertEquals(code, process.exitValue(), result)
            return result.trim()
        } finally {
            if (process.isAlive) {
                process.destroyForcibly()
                process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    @Test fun g4OfflineGateTimeoutLeavesOriginalAndDestinationUntouched() {
        val (f, _) = g3BMaterialFixture()
        val original = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g4-timeout"))
        val gate = SingleProcessMaterialWriteGate()
        val entered = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val live = FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(f.root, gate) { true }
        live.use { o ->
            val t = Thread {
                gate.withMaterialWrite {
                    entered.countDown()
                    release.await(15, java.util.concurrent.TimeUnit.SECONDS)
                }
            }.apply { isDaemon = true }
            t.start()
            try {
                assertTrue(entered.await(5, java.util.concurrent.TimeUnit.SECONDS))
                val error = assertThrows(java.util.concurrent.TimeoutException::class.java) {
                    o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest, timeoutMillis = 100L)
                }
                assertTrue(error.message.orEmpty().contains("Material quiescence deadline"))
                assertEquals(original, tree(f.root))
                assertG3NoOutput(dest)
            } finally {
                release.countDown()
                t.join(5000)
            }
            assertFalse(t.isAlive)
            o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertEquals(original, tree(f.root))
        }
    }

    @Test fun g4OfflineObserverInterruptedBeforeCopyKeepsTheOriginal() {
        val (f, _) = g3BMaterialFixture()
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g4-interrupt"))
        owner(f).use { o ->
            Thread.currentThread().interrupt()
            try {
                assertThrows(InterruptedException::class.java) { o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest) }
                assertTrue(Thread.currentThread().isInterrupted)
            } finally {
                Thread.interrupted()
            }
            assertG3NoOutput(dest)
            assertEquals(before, tree(f.root))
        }
    }

    @Test fun g4OfflineHostRevokedAfterStagingNeverReturnsCopyOrReauthorizes() {
        val (f, _) = g3BMaterialFixture()
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g4-revoke"))
        val observed = AtomicBoolean(false)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(f.root, SingleProcessMaterialWriteGate()) {
            if (g4OutputStarted(dest)) {
                observed.set(true)
                false
            } else true
        }.use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertTrue(observed.get(), "Revocation must occur after private staging was created")
            assertG3NoOutput(dest)
            assertThrows(IllegalStateException::class.java) { o.assertFilesystemLeaseLiveDevOnly() }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun g4OfflineFinalPointerAbaCannotPublishPrivateCopy() {
        val (f, db) = g3BMaterialFixture()
        val expected = Files.readAllBytes(db)
        val dest = Files.createDirectory(sandbox.resolve("g4-aba"))
        val changed = AtomicBoolean(false)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(f.root, SingleProcessMaterialWriteGate()) {
            if (g4OutputStarted(dest) && changed.compareAndSet(false, true)) {
                // Synthetic external movement of the pin, never an admitted material writer.
                val pin = f.ticket.origin
                writeSelected(f, ActiveGenerationPointer(pin.sequence + 1L, f.ticket.target))
                writeSelected(f, ActiveGenerationPointer(pin.sequence + 2L, pin.generationId))
            }
            true
        }.use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertTrue(changed.get())
        }
        assertG3NoOutput(dest)
        assertTrue(Files.readAllBytes(db).contentEquals(expected))
        assertEquals(f.ticket.origin.copy(sequence = f.ticket.origin.sequence + 2L),
            FileActiveGenerationPointer(f.root).read())
    }

    @Test fun g4OfflineWalReplacementSameBytesRejectedAfterStaging() {
        val (f, db) = g3BMaterialFixture()
        val wal = db.resolveSibling(db.fileName.toString() + "-wal")
        val expected = Files.readAllBytes(wal)
        val originalKey = Files.readAttributes(wal, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey()
        val dest = Files.createDirectory(sandbox.resolve("g4-replacement"))
        val changed = AtomicBoolean(false)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(f.root, SingleProcessMaterialWriteGate()) {
            if (g4OutputStarted(dest) && changed.compareAndSet(false, true)) {
                val saved = wal.resolveSibling("g4-original-test-inode")
                Files.move(wal, saved)
                Files.copy(saved, wal)
                Files.delete(saved)
            }
            true
        }.use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertTrue(changed.get())
        }
        assertG3NoOutput(dest)
        assertTrue(Files.readAllBytes(wal).contentEquals(expected))
        assertFalse(originalKey == Files.readAttributes(wal, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
    }

    @Test fun g4OfflineRealPeerCannotAcquireWhileOwnerIsLive() {
        val (f, _) = g3BMaterialFixture()
        val original = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g4-peer"))
        owner(f).use { o ->
            assertEquals("G4_PEER_BUSY", g4ProcessOutput(g4Child("peer", f, dest), 0))
            o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
        }
        assertEquals("G4_PEER_ACQUIRED", g4ProcessOutput(g4Child("peer", f, dest), 0))
        assertEquals(original, tree(f.root))
    }

    @Test fun g4OfflineRealChildCrashAfterRawStageAllowsFreshOwnerWithoutAcceptingOldCopy() {
        val (f, _) = g3BMaterialFixture()
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g4-child-crash"))
        assertEquals("G4_CHILD_HALTED_BEFORE_STAGE_RETURN", g4ProcessOutput(g4Child("crash", f, dest), 79))
        val abandoned = Files.list(dest).use { it.toList().single() }
        assertTrue(Files.isDirectory(abandoned.resolve("source"), NOFOLLOW_LINKS))
        assertFalse(Files.exists(abandoned.resolve(".verification"), NOFOLLOW_LINKS))
        assertEquals(before, tree(f.root))
        owner(f).use { o ->
            val fresh = o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertFalse(fresh.path == abandoned)
            assertTrue(Files.isDirectory(abandoned, NOFOLLOW_LINKS))
            assertEquals(before, tree(f.root))
        }
    }
    private fun g5SeedAllKitchenSections(f: Fixture): Household16KitchenBackupRows {
        val reality = g3Generation(f, f.ticket.target).resolve(GenerationStoreFiles.REALITY)
        // Synthetic, already sealed disposable SQL16. No runtime Apply or payment.
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(reality.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('purchase','item',10000,'UNIT','human',1,'MANUAL_EXPLICIT',1)")
            db.execSQL("INSERT INTO household_stock_receipt VALUES ('r7','i7','purchase','item',7000,'UNIT',0,20,1)")
            db.execSQL("UPDATE household_stock_receipt_state SET revision=1")
            db.execSQL("INSERT INTO household_stock_consumption_event VALUES ('consume','consume-key','CONSUME','consume','item','UNIT',1000,'human','purchase',NULL,50,60,2)")
            for (tx in listOf("fixture", "recipe-tx", "meal-tx", "prep-tx", "food-tx")) {
                db.execSQL("INSERT INTO apply_attempt VALUES ('$tx','fingerprint-$tx','COMMITTED')")
                db.execSQL("INSERT INTO execution_receipt VALUES ('receipt-$tx','$tx','fingerprint-$tx',1)")
            }
            db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use {
                assertTrue(it.step())
                assertEquals(0L, it.getLong(0))
            }
        }
        val unit = HouseholdNeedUnit.UNIT
        val expected = Household16KitchenBackupRows(
            recipes = listOf(KitchenRecipeRow("r", "recipe", "human", 1, KitchenRecipeChange.SAVE, "Soup", 2, "recipe-tx")),
            ingredients = listOf(KitchenIngredientRow("r", "human", 0, "item", unit, 1000, "purchase")),
            meals = listOf(KitchenMealRow("m", "meal", "human", 1, KitchenMealChange.PLAN, "r", 0, 2, "meal-tx")),
            preparations = listOf(KitchenPreparationRow(
                "p", "human", KitchenPreparationChange.PREPARED, "r", "m", null, 2, "prep-tx",
            )),
            consumptionLinks = listOf(KitchenConsumptionLink("consume", "p", "human", KitchenPreparationChange.PREPARED)),
            preparedFood = listOf(KitchenPreparedFoodRow(
                "food", "p", "human", KitchenFoodChange.CONFIRM_LEFTOVER, null, unit, 500, 1, "food-tx",
            )),
        )
        assertEquals(RealityHousehold16KitchenRestoreDisposition.INSTALLED,
            RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(reality, expected) {})
        g3BindOriginalBytes(f)
        return expected
    }


    private fun seedP2Descriptors(f: Fixture) {
        for (id in listOf(f.ticket.source, f.ticket.target)) {
            val dir = g3Generation(f, id)
            val descriptor = StorageGenerationDescriptor(id, "p2-bootstrap-fixture", 0)
            val records = DurableRecordDirectory(dir)
            records.publish("descriptor", 1L, StorageGenerationDescriptorCodec.encode(descriptor))
            records.publish(ExistingGenerationFormatReader.RECORD_PREFIX, 1L, GenerationFormatMarkerCodec.encode(descriptor))
        }
    }

    @Test fun p2BootstrapReopensCanonicalCopyWithOriginalControlAndWal() {
        val (f, original) = g3BMaterialFixture()
        seedP2Descriptors(f)
        val before = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("p2-boot-positive"))
        val image = owner(f).use { it.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent) }
        Sql16DevBootstrapImage.requirePristine(image)
        val reader = FileSql16DevExistingRecordSnapshotReader(image.root)
        val projected = checkNotNull(reader.readOriginalJ1TicketAndIntentDevOnly(f.ticket.operation))
        assertEquals(f.ticket.origin, projected.origin)
        assertTrue(Files.readAllBytes(f.ticketFile).contentEquals(
            Files.readAllBytes(image.root.resolve("bootstrap/sql16-evidence2-cutover.ticket"))))
        val layout = FileStorageGenerationLayout(image.root)
        val dirs = listOf(f.ticket.source, f.ticket.target).map { layout.requireStaged(it).directory }
        for (dir in dirs) for (name in GenerationStoreFiles.WORKSPACE_V2) assertTrue(Files.isRegularFile(dir.resolve(name)))
        val copied = dirs.first().resolve(original.fileName)
        for (suffix in listOf("-wal", "-shm")) assertTrue(
            Files.readAllBytes(copied.resolveSibling(copied.fileName.toString() + suffix)).contentEquals(
                Files.readAllBytes(original.resolveSibling(original.fileName.toString() + suffix))))
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { true },
        ).use { reopened ->
            assertEquals(f.ticket.origin, reopened.observeOriginalOperationPointerPhaseDevOnly(f.ticket.operation).selected)
        }
        assertEquals(1L, g3BMarkerCount(copied))
        assertEquals(before, tree(f.root))
    }

    @Test fun p2BootstrapMissingDescriptorAndForeignOperationCannotAllocate() {
        val f = g3NativeFixture()
        val parent = Files.createDirectory(sandbox.resolve("p2-boot-missing"))
        val before = tree(f.root)
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent)
            }
            assertThrows(IllegalStateException::class.java) {
                o.materializeAuthenticatedBootstrapDevOnly(MaintenanceOperationId("different-operation"), parent)
            }
        }
        assertG3NoOutput(parent)
        assertEquals(before, tree(f.root))
    }

    @Test fun p2BootstrapRefusesOutputWithinOriginalRoot() {
        val f = g3NativeFixture()
        seedP2Descriptors(f)
        val before = tree(f.root)
        owner(f).use { o ->
            assertThrows(IllegalArgumentException::class.java) {
                o.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, f.root.resolve("bootstrap"))
            }
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun p2BootstrapReopenRejectsChangedWalExtraEntryAndMissingSeal() {
        val (f, original) = g3BMaterialFixture()
        seedP2Descriptors(f)
        val parent = Files.createDirectory(sandbox.resolve("p2-boot-drift"))
        val result = owner(f).use { it.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent) }
        val path = FileStorageGenerationLayout(result.root).requireStaged(f.ticket.source).directory
            .resolve(original.fileName.toString() + "-wal")
        val bytes = Files.readAllBytes(path)
        Files.write(path, bytes.copyOf().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() })
        assertThrows(IllegalStateException::class.java) { Sql16DevBootstrapImage.requirePristine(result) }
        Files.write(path, bytes)
        val extra = Files.createDirectory(result.root.resolve("unattested"))
        assertThrows(IllegalStateException::class.java) { Sql16DevBootstrapImage.requirePristine(result) }
        Files.delete(extra)
        Sql16DevBootstrapImage.requirePristine(result)
        Files.delete(result.root.resolve(Sql16DevBootstrapImage.SEAL))
        assertThrows(java.nio.file.NoSuchFileException::class.java) { Sql16DevBootstrapImage.requirePristine(result) }
    }


    private fun p2AdmissionImage(label: String): Pair<Fixture, Sql16DevBootstrapImage.Result> {
        val (f, _) = g3BMaterialFixture()
        seedP2Descriptors(f)
        val parent = Files.createDirectory(sandbox.resolve(label))
        return f to owner(f).use { it.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent) }
    }

    @Test fun p2AdmissionPreIsOwnerAndOperationBoundAndExpires() {
        val (f, image) = p2AdmissionImage("pre-admission")
        lateinit var escaped: FileSql16DevRootLeaseOwner.BootstrapAdmissionDevOnly
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { true },
        ).use { o ->
            o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.PRE) {
                escaped = it
                it.requireFresh(f.ticket.operation, f.ticket.origin, f.ticket.target)
                assertThrows(IllegalStateException::class.java) {
                    it.requireFresh(MaintenanceOperationId("foreign"), f.ticket.origin, f.ticket.target)
                }
            }
            assertThrows(IllegalStateException::class.java) {
                escaped.requireFresh(f.ticket.operation, f.ticket.origin, f.ticket.target)
            }
            assertThrows(IllegalStateException::class.java) {
                o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.POST) {
                    error("PRE cannot serve as POST")
                }
            }
        }
    }

    @Test fun p2AdmissionPostAcceptsOnlyCanonicalPointerAndTwoJournalAdvances() {
        val (f, image) = p2AdmissionImage("post-admission")
        val gate = SingleProcessMaterialWriteGate()
        val r = FileSql16DevTypedCoreRecordsReader(image.root)
        val j = checkNotNull(r.readJournal(f.ticket.operation))
        val prepare = BootstrapTransitionPolicy.transition(j.entry, BootstrapPhase.SWITCH_PREPARED)
        val switched = BootstrapTransitionPolicy.transition(prepare, BootstrapPhase.SWITCHED)
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(f.ticket.operation.value)
        val records = DurableRecordDirectory(image.root.resolve("bootstrap/journal"))
        FileDevRootLease.acquire(image.root, gate).use { lease ->
            records.publish(prefix, j.sequence + 1, BootstrapJournalCodec.encode(j.sequence + 1, prepare))
            val pointer = checkNotNull(r.readPointerWithIdentity())
            assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target),
                Sql16DevExactPointerAppend(image.root, lease, gate).append(pointer, f.ticket.target))
            records.publish(prefix, j.sequence + 2, BootstrapJournalCodec.encode(j.sequence + 2, switched))
        }
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(image.root, gate, { true }).use { o ->
            val mode = FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.POST
            o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, mode) {
                it.requireFresh(f.ticket.operation, f.ticket.origin, f.ticket.target)
            }
            Files.writeString(image.root.resolve("unexpected"), "not in the sealed image")
            assertThrows(IllegalStateException::class.java) {
                o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, mode) { error("must not enter") }
            }
        }
    }

    @Test fun p2AdmissionWrongSealOrRootCannotOpenScope() {
        val (f, image) = p2AdmissionImage("wrong-admission")
        val mode = FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.PRE
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, mode) { error("wrong root entered") }
            }
        }
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { true },
        ).use { o ->
            val bad = image.copy(expectedSealSha256 = "c".repeat(64))
            assertThrows(IllegalStateException::class.java) {
                o.withBootstrapAdmissionDevOnly(bad, f.ticket.operation, mode) { error("wrong seal entered") }
            }
        }
    }

    @Test fun p2AdmissionForeignThreadAndRevocationFailClosed() {
        val (f, image) = p2AdmissionImage("revoked-admission")
        val allowed = AtomicBoolean(true)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { allowed.get() },
        ).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.withBootstrapAdmissionDevOnly(image, f.ticket.operation, FileSql16DevRootLeaseOwner.BootstrapAdmissionPhase.PRE) {
                    val failure = java.util.concurrent.atomic.AtomicReference<Throwable>()
                    val thread = Thread {
                        failure.set(runCatching { it.requireFresh(f.ticket.operation, f.ticket.origin, f.ticket.target) }.exceptionOrNull())
                    }
                    thread.start()
                    thread.join(5_000)
                    assertFalse(thread.isAlive)
                    assertTrue(failure.get() is IllegalStateException)
                    allowed.set(false)
                    assertThrows(IllegalStateException::class.java) {
                        it.requireFresh(f.ticket.operation, f.ticket.origin, f.ticket.target)
                    }
                }
            }
        }
    }


    private fun p2CutoverOwner(image: Sql16DevBootstrapImage.Result): FileSql16DevRootLeaseOwner =
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { true },
        )

    @Test fun p2CutoverSwitchIsIdempotentAndNeverAltersTheOriginal() {
        val (f, image) = p2AdmissionImage("switch-image")
        val before = tree(f.root)
        val expected = ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target)
        val first = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(Sql16DevBootstrapCutover.Outcome.SWITCHED_NO_WRITES, first.outcome)
        assertEquals(expected, first.selected)
        val after = tree(image.root)
        assertEquals(first, p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) })
        assertEquals(after, tree(image.root))
        assertEquals(before, tree(f.root))
    }

    @Test fun p2CutoverResumesAfterFreshProcessFindsDurableSwitchPointer() {
        val (f, image) = p2AdmissionImage("cutover-crash")
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val paths = (generateSequence(javaClass.classLoader) { it.parent }
            .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
            .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
            listOf(FaroSql16DevCutoverChild::class.java, FileSql16DevRootLeaseOwner::class.java,
                SingleProcessMaterialWriteGate::class.java, kotlin.Unit::class.java,
                androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                androidx.sqlite.SQLiteConnection::class.java,
                ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort::class.java).map {
                Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
            }).distinct()
        val child = ProcessBuilder(javaBin.toString(), "-cp", paths.joinToString(java.io.File.pathSeparator),
            FaroSql16DevCutoverChild::class.java.name, image.root.toString(), image.expectedSealSha256,
            f.ticket.operation.value).redirectErrorStream(true).start()
        g4ProcessOutput(child, 76)
        val journal = FileSql16DevTypedCoreRecordsReader(image.root)
        assertEquals(BootstrapPhase.SWITCH_PREPARED, journal.readJournal(f.ticket.operation)?.entry?.phase)
        val outcome = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(Sql16DevBootstrapCutover.Outcome.SWITCHED_NO_WRITES, outcome.outcome)
        assertEquals(BootstrapPhase.SWITCHED, journal.readJournal(f.ticket.operation)?.entry?.phase)
        assertEquals(f.ticket.origin.sequence + 1, outcome.selected.sequence)
    }

    @Test fun p2CutoverRecoversPreparedThenResumesInterruptedRollback() {
        val (f, image) = p2AdmissionImage("cutover-resume-rollback")
        p2CutoverOwner(image).use {
            assertThrows(IllegalStateException::class.java) {
                it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) { edge ->
                    if (edge == Sql16DevBootstrapCutover.DurableEdge.SWITCH_PREPARED) error("fixture exit after preparation")
                }
            }
        }
        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
        p2CutoverOwner(image).use {
            it.executeBootstrapCutoverDevOnly(image, f.ticket.operation)
            assertThrows(IllegalStateException::class.java) {
                it.executeBootstrapCutoverDevOnly(image, f.ticket.operation, Sql16DevBootstrapCutover.Request.ROLLBACK) { edge ->
                    if (edge == Sql16DevBootstrapCutover.DurableEdge.ROLLBACK_POINTER) error("fixture exit during rollback")
                }
            }
        }
        val outcome = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(Sql16DevBootstrapCutover.Outcome.ROLLBACK_VERIFIED_NO_WRITES, outcome.outcome)
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 2, f.ticket.source), outcome.selected)
        assertEquals(BootstrapPhase.ROLLBACK_VERIFIED,
            FileSql16DevTypedCoreRecordsReader(image.root).readJournal(f.ticket.operation)?.entry?.phase)
    }

    @Test fun p2CutoverNeverRollsBackAnAcceptedWrite() {
        val (f, image) = p2AdmissionImage("cutover-accepted-write")
        p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        val typed = FileSql16DevTypedCoreRecordsReader(image.root)
        val current = checkNotNull(typed.readJournal(f.ticket.operation))
        DurableRecordDirectory(image.root.resolve("bootstrap/journal")).publish(
            "journal-" + MaintenancePathIdentity.sha256Hex(f.ticket.operation.value), current.sequence + 1,
            BootstrapJournalCodec.encode(current.sequence + 1, BootstrapTransitionPolicy.acceptMaterialWrites(current.entry)),
        )
        val before = tree(image.root)
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, f.ticket.operation, Sql16DevBootstrapCutover.Request.ROLLBACK)
            }
        }
        assertEquals(before, tree(image.root))
        assertEquals(f.ticket.target, typed.readPointerFull()?.generationId)
    }

    @Test fun p2CutoverDoesNotAdoptUnknownPublicationResidueOrForeignOperation() {
        val (f, image) = p2AdmissionImage("cutover-unknown")
        val enemy = image.root.resolve("bootstrap/active/.p2-pointer-unknown.tmp")
        Files.writeString(enemy, "unknown")
        val before = tree(image.root)
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, f.ticket.operation)
            }
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, MaintenanceOperationId("foreign-cutover"))
            }
        }
        assertEquals(before, tree(image.root))
        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
    }


    private fun p2HaltAtPointerEdge(
        f: Fixture, image: Sql16DevBootstrapImage.Result, edge: Sql16DevBootstrapCutover.DurableEdge,
        pin: String? = null,
    ) {
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val paths = (generateSequence(javaClass.classLoader) { it.parent }
            .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
            .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
            listOf(FaroSql16DevCutoverChild::class.java, FileSql16DevRootLeaseOwner::class.java,
                SingleProcessMaterialWriteGate::class.java, kotlin.Unit::class.java,
                androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                androidx.sqlite.SQLiteConnection::class.java,
                ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort::class.java).map {
                Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
            }).distinct()
        val child = ProcessBuilder(javaBin.toString(), "-cp", paths.joinToString(java.io.File.pathSeparator),
            FaroSql16DevCutoverChild::class.java.name, image.root.toString(), image.expectedSealSha256,
            f.ticket.operation.value, if (pin == null) edge.name else "PIN_WAL", pin.orEmpty()).redirectErrorStream(true).start()
        g4ProcessOutput(child, 76)
    }

    @Test fun a3FenceRecordsExactlyOneDurableReservationWithoutChangingStores() {
        val (f, image) = p2AdmissionImage("a3-fence")
        val originals = hardenP1OriginalSha256(f.root)
        val operation = f.ticket.operation
        val typed = FileSql16DevTypedCoreRecordsReader(image.root)
        val selected = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, operation).selected }
        val before = hardenP1OriginalSha256(image.root)
        val switched = checkNotNull(typed.readJournal(operation))
        assertEquals(selected, p2CutoverOwner(image).use {
            it.reserveBootstrapMaterialFenceDevOnly(image, operation, selected)
        })
        val journal = checkNotNull(typed.readJournal(operation))
        assertEquals(switched.sequence + 1L, journal.sequence)
        assertEquals(BootstrapTransitionPolicy.acceptMaterialWrites(switched.entry), journal.entry)
        val armed = hardenP1OriginalSha256(image.root)
        assertEquals(before, armed.filterKeys { it in before })
        assertTrue((armed.keys - before.keys).single().startsWith("bootstrap/journal/journal-"))
        p2CutoverOwner(image).use {
            assertEquals(selected, it.reserveBootstrapMaterialFenceDevOnly(image, operation, selected))
            assertThrows(IllegalStateException::class.java) {
                it.executeBootstrapCutoverDevOnly(image, operation, Sql16DevBootstrapCutover.Request.ROLLBACK)
            }
        }
        assertEquals(armed, hardenP1OriginalSha256(image.root))
        assertEquals(originals, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3FenceRejectsPreSwitchForeignOperationPointerAbaSealAndRevocation() {
        val (f, image) = p2AdmissionImage("a3-fence-negative")
        val originals = hardenP1OriginalSha256(f.root)
        val operation = f.ticket.operation
        val expected = ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target)
        val pristine = hardenP1OriginalSha256(image.root)
        p2CutoverOwner(image).use {
            assertThrows(IllegalStateException::class.java) {
                it.reserveBootstrapMaterialFenceDevOnly(image, operation, expected)
            }
        }
        assertEquals(pristine, hardenP1OriginalSha256(image.root))
        p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, operation) }
        val switched = hardenP1OriginalSha256(image.root)
        val live = java.util.concurrent.atomic.AtomicBoolean(true)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), live::get,
        ).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.reserveBootstrapMaterialFenceDevOnly(image, operation, expected.copy(sequence = expected.sequence + 1))
            }
            assertThrows(IllegalStateException::class.java) {
                o.reserveBootstrapMaterialFenceDevOnly(image, MaintenanceOperationId("a3-foreign"), expected)
            }
            assertThrows(IllegalStateException::class.java) {
                o.reserveBootstrapMaterialFenceDevOnly(image.copy(expectedSealSha256 = "0".repeat(64)), operation, expected)
            }
            live.set(false)
            assertThrows(IllegalStateException::class.java) {
                o.reserveBootstrapMaterialFenceDevOnly(image, operation, expected)
            }
        }
        assertEquals(switched, hardenP1OriginalSha256(image.root))
        assertEquals(originals, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3FenceProcessDeathBeforePublicationLeavesRollbackAvailable() {
        val (f, image) = p2AdmissionImage("a3-fence-crash-before")
        val originals = hardenP1OriginalSha256(f.root)
        val operation = f.ticket.operation
        p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, operation) }
        val before = hardenP1OriginalSha256(image.root)
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.MATERIAL_FENCE_BEFORE_PUBLISH)
        assertEquals(before, hardenP1OriginalSha256(image.root))
        assertEquals(Sql16DevBootstrapCutover.Outcome.ROLLBACK_VERIFIED_NO_WRITES,
            p2CutoverOwner(image).use {
                it.executeBootstrapCutoverDevOnly(image, operation, Sql16DevBootstrapCutover.Request.ROLLBACK).outcome
            })
        assertEquals(originals, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3FenceProcessDeathAfterFsyncNeverReopensRollback() {
        val (f, image) = p2AdmissionImage("a3-fence-crash-after")
        val originals = hardenP1OriginalSha256(f.root)
        val operation = f.ticket.operation
        val selected = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, operation).selected }
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.MATERIAL_FENCE_DURABLE)
        assertTrue(checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readJournal(operation)).entry.materialWritesAccepted)
        val armed = hardenP1OriginalSha256(image.root)
        p2CutoverOwner(image).use {
            assertThrows(IllegalStateException::class.java) {
                it.executeBootstrapCutoverDevOnly(image, operation, Sql16DevBootstrapCutover.Request.ROLLBACK)
            }
            assertEquals(selected, it.reserveBootstrapMaterialFenceDevOnly(image, operation, selected))
        }
        assertEquals(armed, hardenP1OriginalSha256(image.root))
        assertEquals(originals, hardenP1OriginalSha256(f.root))
    }

    private fun a3PinnedFixture(label: String): Triple<Fixture, Sql16DevBootstrapImage.Result, Pair<ActiveGenerationPointer, String>> {
        val (f, image) = p2AdmissionImage(label)
        val operation = f.ticket.operation
        val pair = p2CutoverOwner(image).use { o ->
            val selected = o.executeBootstrapCutoverDevOnly(image, operation).selected
            o.reserveBootstrapMaterialFenceDevOnly(image, operation, selected)
            selected to o.materialTargetPinDevOnly(image, operation, selected)
        }
        return Triple(f, image, pair)
    }

    @Test fun a3PinRequiresDurableFenceAndPublishesAnExactIdempotentAnchor() {
        val (f, image) = p2AdmissionImage("a3-pin-order")
        val original = hardenP1OriginalSha256(f.root)
        val op = f.ticket.operation
        p2CutoverOwner(image).use { owner ->
            val selected = owner.executeBootstrapCutoverDevOnly(image, op).selected
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, op, selected) }
            assertFalse(Files.exists(image.root.resolve(Sql16DevBootstrapImage.MATERIAL_PIN)))
            owner.reserveBootstrapMaterialFenceDevOnly(image, op, selected)
            val fenced = hardenP1OriginalSha256(image.root)
            val pin = owner.materialTargetPinDevOnly(image, op, selected)
            val pinned = hardenP1OriginalSha256(image.root)
            assertEquals(setOf(Sql16DevBootstrapImage.MATERIAL_PIN), pinned.keys - fenced.keys)
            assertEquals(fenced, pinned.filterKeys { it in fenced })
            assertEquals(pin, owner.materialTargetPinDevOnly(image, op, selected))
            assertEquals(pin, owner.materialTargetPinDevOnly(image, op, selected, pin))
            assertEquals(pinned, hardenP1OriginalSha256(image.root))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3PinReopensFiveSqliteStoresAfterWalOnlyCommitAndProcessDeath() {
        val (f, image, binding) = a3PinnedFixture("a3-pin-wal")
        val original = hardenP1OriginalSha256(f.root)
        val (pointer, pin) = binding
        val target = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val workspace = target.resolve(GenerationStoreFiles.WORKSPACE)
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.SWITCH_POINTER, pin)
        assertTrue(Files.size(workspace.resolveSibling(workspace.fileName.toString() + "-wal")) > 32L)
        // WAL mode can change the main header. Prove the committed data itself is
        // absent without WAL by opening a separate copy with no adjacent sidecars.
        val mainOnly = Files.copy(workspace, sandbox.resolve("a3-pin-main-without-sidecars.db"))
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            mainOnly.toUri().toString() + "?mode=ro&immutable=1",
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_URI,
        ).use { db ->
            db.prepare("SELECT count(*) FROM sqlite_master WHERE type='table' AND name='a3_pin_probe'").use { row ->
                assertTrue(row.step())
                assertEquals(0L, row.getLong(0))
            }
        }
        p2CutoverOwner(image).use { owner ->
            assertEquals(pin, owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin))
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer) }
            val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
            for (name in GenerationStoreFiles.WORKSPACE_V2) {
                driver.open(target.resolve(name).toString(),
                    androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
                    Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, true))
                    if (name == GenerationStoreFiles.WORKSPACE) db.prepare("SELECT id FROM a3_pin_probe").use { row ->
                        assertTrue(row.step())
                        assertEquals(7L, row.getLong(0))
                        assertFalse(row.step())
                    }
                }
            }
            assertEquals(pin, owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3PinRejectsSameBytesDifferentTargetInode() {
        val (f, image, binding) = a3PinnedFixture("a3-pin-inode")
        val (pointer, pin) = binding
        val original = hardenP1OriginalSha256(f.root)
        val path = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
            .resolve(GenerationStoreFiles.REALITY)
        val held = sandbox.resolve("a3-pin-held-reality.db")
        Files.move(path, held)
        Files.copy(held, path)
        p2CutoverOwner(image).use { owner ->
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin) }
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3PinRejectsLinkedSidecarExtraAndChangedSource() {
        val (f, image, binding) = a3PinnedFixture("a3-pin-namespace")
        val (pointer, pin) = binding
        val original = hardenP1OriginalSha256(f.root)
        val target = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val source = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(f.ticket.origin.generationId))
        val sidecar = target.resolve(GenerationStoreFiles.REALITY + "-wal")
        val extra = target.resolve("unexpected.db")
        p2CutoverOwner(image).use { owner ->
            Files.createSymbolicLink(sidecar, source.resolve(GenerationStoreFiles.REALITY))
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin) }
            assertTrue(Files.isSymbolicLink(sidecar))
            Files.delete(sidecar)
            Files.writeString(extra, "extra")
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin) }
            assertTrue(Files.exists(extra))
            Files.delete(extra)
            Files.writeString(source.resolve(GenerationStoreFiles.REALITY), "changed private copy")
            assertThrows(IllegalStateException::class.java) { owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin) }
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3PinRejectsForeignExpectationAndRevokedOwner() {
        val (f, image, binding) = a3PinnedFixture("a3-pin-denied")
        val (pointer, pin) = binding
        val before = hardenP1OriginalSha256(image.root)
        val admission = java.util.concurrent.atomic.AtomicBoolean(true)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), admission::get,
        ).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, "0".repeat(64))
            }
            assertThrows(IllegalStateException::class.java) {
                owner.materialTargetPinDevOnly(image, MaintenanceOperationId("foreign-pin"), pointer, pin)
            }
            admission.set(false)
            assertThrows(IllegalStateException::class.java) {
                owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer, pin)
            }
        }
        assertEquals(before, hardenP1OriginalSha256(image.root))
    }

    @Test fun a3SessionReadsKitchenWhileSameRootLockExcludesOtherProcess() {
        val (f, image) = p2AdmissionImage("a3-session")
        val originals = hardenP1OriginalSha256(f.root)
        val lock = image.root.resolve("finance9-dev-root.lock")
        fun childCanLock(): Boolean {
            val child = ProcessBuilder("python3", "-c", """
                import errno, fcntl, sys
                with open(sys.argv[1], 'r+b') as handle:
                    try:
                        fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    except OSError as e:
                        if e.errno not in (errno.EAGAIN, errno.EACCES):
                            raise
                        sys.exit(17)
            """.trimIndent(), lock.toString()).redirectErrorStream(true).start()
            try {
                assertTrue(child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS))
                val code = child.exitValue()
                assertTrue(code == 0 || code == 17, child.inputStream.bufferedReader().readText())
                return code == 0
            } finally {
                child.destroyForcibly()
            }
        }
        assertTrue(childCanLock())
        p2CutoverOwner(image).use { owner ->
            assertFalse(childCanLock(), "open owner holds the root")
            val pointer = owner.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected
            assertFalse(childCanLock(), "cutover and seal verification retained the root")
            owner.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            assertFalse(childCanLock(), "durable material fence retained the root")
            val pin = owner.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
            assertFalse(childCanLock(), "publication and readback of pin retained the root")
            val rows = owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, { true }) {
                assertFalse(childCanLock())
                assertThrows(java.nio.channels.OverlappingFileLockException::class.java) { p2CutoverOwner(image).close() }
                assertThrows(IllegalStateException::class.java) { owner.close() }
                assertThrows(IllegalStateException::class.java) {
                    owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, { true }) {
                        error("Nested session must not run")
                    }
                }
                it.snapshotKitchen()
            }
            assertEquals(Household16KitchenBackupRows(), rows)
            assertFalse(childCanLock())
        }
        assertTrue(childCanLock())
        assertEquals(originals, hardenP1OriginalSha256(f.root))
    }

    @Test fun a3SessionRejectsCrossThreadEscapedAndStickyRevokedScopes() {
        val (f, image, bound) = a3PinnedFixture("a3-session-revoked")
        val (pointer, pin) = bound
        val foreground = AtomicBoolean(true)
        lateinit var escaped: Sql16DevPinnedHouseholdSession
        p2CutoverOwner(image).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, foreground::get) { scope ->
                    escaped = scope
                    val result = java.util.concurrent.FutureTask(
                        java.util.concurrent.Callable { runCatching { scope.snapshotKitchen() }.exceptionOrNull() },
                    )
                    Thread(result).apply { isDaemon = true; start() }
                    assertTrue(result.get(5, java.util.concurrent.TimeUnit.SECONDS) is IllegalStateException)
                    foreground.set(false)
                    assertThrows(IllegalStateException::class.java) { scope.snapshotKitchen() }
                    foreground.set(true)
                    assertThrows(IllegalStateException::class.java) { scope.snapshotKitchen() }
                }
            }
            assertThrows(IllegalStateException::class.java) { escaped.snapshotKitchen() }
            owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, foreground::get) {
                assertEquals(Household16KitchenBackupRows(), it.snapshotKitchen())
            }
        }
    }

    @Test fun a3SessionDeniesWrongPinAndRevalidatesInodeBeforeReturningRows() {
        val (f, image, bound) = a3PinnedFixture("a3-session-inode")
        val (pointer, pin) = bound
        val target = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val workspace = target.resolve(GenerationStoreFiles.WORKSPACE)
        p2CutoverOwner(image).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, "0".repeat(64), { true }) {
                    throw AssertionError("Untrusted pin admitted")
                }
            }
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, { true }) { scope ->
                    val replaced = Files.move(workspace, sandbox.resolve("owned-original.db"))
                    Files.copy(replaced, workspace)
                    assertThrows(IllegalStateException::class.java) { scope.snapshotKitchen() }
                    Files.move(replaced, workspace, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
                    assertThrows(IllegalStateException::class.java) { scope.snapshotKitchen() }
                }
            }
        }
    }

    @Test fun a3SessionClosesNativePartialOpenBeforeOwnerReleases() {
        val (f, image, bound) = a3PinnedFixture("a3-session-partial")
        val (pointer, pin) = bound
        val target = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val workspace = target.resolve(GenerationStoreFiles.WORKSPACE)
        val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
        driver.open(workspace.toString()).use { it.execSQL("PRAGMA user_version=3") }
        p2CutoverOwner(image).use { owner ->
            val failure = assertThrows(IllegalStateException::class.java) {
                owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, { true }) {
                    throw AssertionError("Unhealthy Workspace admitted")
                }
            }
            assertTrue(failure.message.orEmpty().contains("wrong copied schema version"))
            Files.list(Path.of("/proc/self/fd")).use { descriptors ->
                assertFalse(descriptors.anyMatch { fd ->
                    runCatching { Files.readSymbolicLink(fd).startsWith(target) }.getOrDefault(false)
                })
            }
            assertThrows(java.nio.channels.OverlappingFileLockException::class.java) { p2CutoverOwner(image).close() }
        }
        driver.open(workspace.toString()).use { it.execSQL("PRAGMA user_version=4") }
        p2CutoverOwner(image).use { owner ->
            owner.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, pointer, pin, { true }) {
                assertEquals(Household16KitchenBackupRows(), it.snapshotKitchen())
            }
        }
    }

    @Test fun a3SessionClosesAllInReverseAndQuarantinesWithoutMaskingPrimaryFailure() {
        val completed = mutableListOf<Int>()
        val primary = IllegalArgumentException("body")
        val later = IllegalStateException("second close")
        val first = IllegalStateException("third close")
        var quarantineCause: Throwable? = null
        closePinnedHouseholdStoresDevOnly(
            listOf(AutoCloseable { completed += 1 }, AutoCloseable { completed += 2; throw later },
                AutoCloseable { completed += 3; throw first }),
            primary,
        ) { quarantineCause = it }
        assertEquals(listOf(3, 2, 1), completed)
        assertTrue(quarantineCause === first)
        assertEquals(listOf(first), primary.suppressed.toList())
        assertEquals(listOf(later), first.suppressed.toList())
        val closeOnly = IllegalStateException("only close")
        assertTrue(assertThrows(IllegalStateException::class.java) {
            closePinnedHouseholdStoresDevOnly(listOf(AutoCloseable { throw closeOnly }), null) {
                quarantineCause = it
            }
        } === closeOnly)
        assertTrue(quarantineCause === closeOnly)
    }

    private data class RecipeRig(
        val f: Fixture, val image: Sql16DevBootstrapImage.Result,
        val selected: ActiveGenerationPointer, val pin: String,
    ) {
        val target: Path get() = image.root.resolve("generations").resolve(
            Sql16DevBootstrapImage.generationName(selected.generationId))
    }

    @Test fun w06WitnessUsesThePinnedRealityOfTheAuthenticFiveStoreRoot() {
        val rig = recipeRig("w06-physical-witness")
        val gate = SingleProcessMaterialWriteGate()
        val before = tree(rig.image.root)
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                assertEquals(rig.target.resolve(GenerationStoreFiles.REALITY),
                    proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence))
            }
        }
        assertEquals(before, tree(rig.image.root))
    }

    @Test fun w06WitnessRejectsWrongGateEpochThreadAndEscapedBorrow() {
        val rig = recipeRig("w06-witness-lifetime")
        val gate = SingleProcessMaterialWriteGate()
        lateinit var escaped: FileDevRootLease.W06RealityWitness
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                escaped = proof
                val generation = rig.selected.generationId.value
                val seq = rig.selected.sequence
                assertThrows(IllegalStateException::class.java) { proof.requireRealityFile(SingleProcessMaterialWriteGate(), generation, seq) }
                assertThrows(IllegalStateException::class.java) { proof.requireRealityFile(gate, generation, seq + 1) }
                val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
                try {
                    assertTrue(worker.submit<Boolean> {
                        try { proof.requireRealityFile(gate, generation, seq); false }
                        catch (_: IllegalStateException) { true }
                    }.get(5, java.util.concurrent.TimeUnit.SECONDS))
                } finally { worker.shutdownNow() }
            }
            assertThrows(IllegalStateException::class.java) {
                escaped.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
            }
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) {
                assertThrows(IllegalStateException::class.java) {
                    escaped.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
                }
            }
        }
    }

    @Test fun w06WitnessRefusesAByteIdenticalReplacementOfReality() {
        val rig = recipeRig("w06-witness-inode")
        val gate = SingleProcessMaterialWriteGate()
        val backup = sandbox.resolve("w06-original-reality.db")
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                val original = proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
                Files.move(original, backup)
                try {
                    Files.copy(backup, original)
                    assertThrows(IllegalStateException::class.java) {
                        proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
                    }
                } finally {
                    Files.deleteIfExists(original)
                    Files.move(backup, original)
                }
            }
        }
    }

    private val w06Currency get() = ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS")
    private val w06Cash get() = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("w06-cash")

    private fun w06HostRig(label: String) = recipeRig(label) { path ->
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
            db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Caja W06','ARS','CASH')")
        }
    }

    private fun w06Command(rig: RecipeRig) = Sql16DevW06PurchaseExpense(
        HouseholdManualPurchaseReview(
            HouseholdReviewGeneration(rig.selected.generationId.value, rig.selected.sequence),
            "w06-human", "host-w06", "w06-purchase", "rice", HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT),
        ),
        ar.com.faro.v5.owner.finance.api.FinanceEntryRecord(
            ar.com.faro.v5.owner.finance.api.FinanceEntryId.of("draft"), w06Cash, 125L,
            ar.com.faro.v5.owner.finance.api.FinanceEntryKind.EXPENSE,
            ar.com.faro.v5.owner.finance.api.FinanceEntryConcept.of("Compra"),
            ar.com.faro.v5.owner.finance.api.FinanceEntryCategory.of("Cocina"), 1L, 1L,
        ),
    )

    private fun w06Household() = Sql16DevW06HouseholdAuthority("w06-human", "host-w06") {
        Sql16DevW06HouseholdAuthority.Quote(w06Currency, 125L, 7L).takeIf { _ -> it.purchaseRef == "w06-purchase" }
    }

    private fun w06Admin(allow: Boolean) = Sql16DevW06FinanceAdministrator { account, currency, _ ->
        allow && account == w06Cash && currency == w06Currency
    }

    private fun <T> withW06Host(
        rig: RecipeRig, household: Sql16DevW06HouseholdAuthority, finance: Sql16DevW06FinanceAdministrator,
        block: (Sql16DevW06PinnedHost) -> T,
    ): T = p2CutoverOwner(rig.image).use { owner ->
        owner.withPinnedW06ReviewApplyDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin,
            { true }, household, finance, { 100L }, block = block)
    }

    private fun verifyW06Rows(rig: RecipeRig, expected: Long) {
        val path = rig.target.resolve(GenerationStoreFiles.REALITY)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
            fun count(sql: String) = db.prepare(sql).use { check(it.step()); it.getLong(0) }
            assertEquals(expected, count("SELECT count(*) FROM household_confirmed_purchase WHERE purchase_ref='w06-purchase'"))
            assertEquals(expected, count("SELECT count(*) FROM finance_entry WHERE account_id='w06-cash' AND amount_minor=125 AND provenance_label GLOB 'w06:v2:*'"))
            assertEquals(expected, count("SELECT count(*) FROM finance_apply_grant WHERE receipt_id IS NOT NULL"))
            assertEquals(expected, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(0L, count("SELECT count(*) FROM reality_outbox"))
            assertEquals(0L, count("SELECT count(*) FROM household_stock_receipt"))
        }
    }

    private fun w06FromChat(cmd: Sql16DevW06PurchaseExpense) = Sql16DevW06Intake.ChatProposal(
        cmd.purchase.payload, ar.com.faro.v5.owner.finance.api.FinanceEntryRecordPayload.payload(cmd.expense))
    private fun w06Selection(cmd: Sql16DevW06PurchaseExpense) = Sql16DevW06Intake.Selection(
        cmd.purchase.generation, cmd.purchase.principal, cmd.purchase.purchaseRef)

    @Test fun w06MatrixChatAndSmartCompraConvergeOnOneRealReviewAndReceipt() {
        for (chatFirst in listOf(true, false)) {
            val rig = w06HostRig("w06-matrix-order-" + chatFirst)
            val cmd = w06Command(rig)
            var selections = 0
            withW06Host(rig, w06Household(), w06Admin(true)) { host ->
                assertEquals(1L, host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
                val intake = Sql16DevW06Intake(host) { s ->
                    selections++
                    cmd.purchase.takeIf { it.purchaseRef == s.purchaseRef && it.generation == s.target }
                }
                fun chat() = recipeSynchronous { intake.fromChat(RECIPE_CHAT, w06FromChat(cmd)) }
                fun smart() = recipeSynchronous { intake.fromSmartCompra(RECIPE_CHAT, w06Selection(cmd),
                    cmd.expense.copy(entryId=ar.com.faro.v5.owner.finance.api.FinanceEntryId.of("smart-ui-draft"))) }
                val first = checkNotNull(if (chatFirst) chat() else smart())
                val second = checkNotNull(if (chatFirst) smart() else chat())
                assertEquals(first, second)
                assertEquals(ConversationPlanReviewState.PENDING, second.state)
                val approved = checkNotNull(recipeSynchronous { host.approve(second.context(), cmd) })
                val done = host.apply(approved.context(), cmd) as ReviewedConversationApplyResult.Committed
                assertEquals(approved.planFingerprint, done.receipt.planFingerprint)
                assertTrue(host.apply(approved.context(), cmd) is ReviewedConversationApplyResult.Denied)
            }
            assertEquals(1, selections)
            verifyW06Rows(rig, 1L)
            assertEquals(ConversationPlanReviewState.COMMITTED, w06CrashReview(rig).state)
        }
    }

    @Test fun w06MatrixIngressRejectsConflictingTermsAndMalformedPayload() {
        val rig = w06HostRig("w06-matrix-conflict")
        val cmd = w06Command(rig)
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            val intake = Sql16DevW06Intake(host) { s -> cmd.purchase.takeIf { it.purchaseRef == s.purchaseRef } }
            val first = checkNotNull(recipeSynchronous { intake.fromSmartCompra(RECIPE_CHAT, w06Selection(cmd), cmd.expense) })
            val malformed = w06FromChat(cmd).copy(expense=CanonicalPayload.fromEncoded("wrong.intent", byteArrayOf(0)))
            assertNull(recipeSynchronous { intake.fromChat(RECIPE_CHAT, malformed) })
            val mismatch = cmd.copy(purchase=cmd.purchase.copy(quantity=HouseholdNeedQuantity(2000L, HouseholdNeedUnit.UNIT)))
            assertNull(recipeSynchronous { intake.fromChat(RECIPE_CHAT, w06FromChat(mismatch)) })
            assertNull(recipeSynchronous { intake.fromSmartCompra(RECIPE_CHAT, w06Selection(cmd).copy(principal="wrong"), cmd.expense) })
            assertEquals(first, recipeSynchronous { intake.fromChat(RECIPE_CHAT, w06FromChat(cmd)) })
        }
        verifyW06Rows(rig, 0L)
        assertEquals(ConversationPlanReviewState.PENDING, w06CrashReview(rig).state)
    }

    @Test fun w06MatrixFirstOwnerConflictLeavesNoFinanceMutationOrReceipt() {
        val rig = recipeRig("w06-first-binding-conflict") { path ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
                db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Caja W06','ARS','CASH')")
                db.execSQL("INSERT INTO household_confirmed_purchase(purchase_ref,stock_item_ref,quantity_thousandths,unit,confirmed_by,confirmed_at_ms,provenance,revision) " +
                    "VALUES ('w06-purchase','rice',1000,'UNIT','fixture-existing',0,'" + HouseholdManualPurchaseReview.PROVENANCE + "',1)")
            }
        }
        val command = w06Command(rig)
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.apply(approved.context(), command))
        }
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(rig.target.resolve(GenerationStoreFiles.REALITY).toString()).use { db ->
            for (table in listOf("finance_entry","finance_apply_grant","execution_receipt","household_stock_receipt","reality_outbox")) {
                db.prepare("SELECT count(*) FROM " + table).use { assertTrue(it.step()); assertEquals(0L, it.getLong(0)) }
            }
            db.prepare("SELECT confirmed_by FROM household_confirmed_purchase WHERE purchase_ref='w06-purchase'").use {
                assertTrue(it.step()); assertEquals("fixture-existing", it.getText(0)); assertFalse(it.step())
            }
        }
        assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, w06CrashReview(rig).state)
    }

    @Test fun w06MatrixFinanceRevokedAfterReviewBeforeApplyDoesNotEnterReality() {
        val rig = w06HostRig("w06-matrix-revoked")
        val cmd = w06Command(rig)
        val approved = withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            val epoch = checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, cmd) })
            val ready = checkNotNull(recipeSynchronous { host.approve(pending.context(), cmd) })
            assertTrue(checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Revoke(epoch))) > epoch)
            assertEquals(ReviewedConversationApplyResult.Denied("w06_finance_policy_unavailable"), host.apply(ready.context(), cmd))
            ready
        }
        assertEquals(approved, w06CrashReview(rig))
        verifyW06Rows(rig, 0L)
    }

    private class W07CashFixture(
        val rig: RecipeRig, val command: Sql16DevW06PurchaseExpense, val amount: Long,
        var offer: Sql16DevW07PaidTerms.Offer, var paid: Sql16DevW07PaidTerms.ConfirmedLocal?,
    )

    private fun w07CashFixture(label: String, cashback: Boolean = false, rig: RecipeRig = w06HostRig(label)): W07CashFixture {
        val base = w06Command(rig)
        val ref = base.purchase.purchaseRef
        val priceSource = ar.com.faro.v5.owner.household.api.W07EconomicQuote.Source("price-dev", 1L, 20L, 20L, 500L)
        val promoSource = priceSource.copy(reference = "promo-dev")
        val price = ar.com.faro.v5.owner.household.api.W07EconomicQuote.Price(ref, "ARS", 100_000L, priceSource)
        val immediate = if (cashback) null else
            ar.com.faro.v5.owner.household.api.W07EconomicQuote.Immediate(ref, "ARS", 20_000L, "one-local-medium", promoSource)
        val deferred = if (!cashback) null else
            ar.com.faro.v5.owner.household.api.W07EconomicQuote.Deferred(ref, "ARS", 20_000L, "one-local-medium", "sujeto a acreditación", promoSource)
        val due = if (cashback) 100_000L else 80_000L
        val paid = Sql16DevW07PaidTerms.ConfirmedLocal(ref, ref, base.purchase.principal, base.purchase.generation,
            w06Cash, w06Currency, due, 75L, 500L,
            ar.com.faro.v5.owner.household.api.W07EconomicQuote.Eligibility("one-local-medium", priceSource.copy(reference="finance-local")))
        return W07CashFixture(rig, base.copy(paymentRef=ref,
            expense=base.expense.copy(amountMinor=due, effectiveAtEpochMillis=75L, recordedAtEpochMillis=90L)),
            due, Sql16DevW07PaidTerms.Offer(price, immediate, deferred), paid)
    }

    private fun <T> withW07Cash(
        f: W07CashFixture, beforeCommit: () -> Unit = {}, now: Long = 100L,
        accreditation: ((ReceiptId) -> ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Accreditation?)? = null,
        grantCredit: Boolean = false, afterCommit: () -> Unit = {},
        block: (Sql16DevW06PinnedHost) -> T,
    ): T = p2CutoverOwner(f.rig.image).use { owner ->
        val household = Sql16DevW06HouseholdAuthority("w06-human", "host-w06",
            archiveReader = { purchase -> f.offer.takeIf { purchase == f.command.purchase } }) { purchase ->
            Sql16DevW06HouseholdAuthority.Quote(w06Currency, f.amount, 7L, f.offer).takeIf { purchase == f.command.purchase }
        }
        val finance = Sql16DevW06FinanceAdministrator(paidReader = { ref -> f.paid?.takeIf { it.paymentRef == ref } },
            accreditationReader = accreditation,
            creditAdminAllowed = { account, currency, _ -> grantCredit && account == w06Cash && currency == w06Currency }) { account, currency, _ ->
            account == w06Cash && currency == w06Currency
        }
        owner.withPinnedW06ReviewApplyDevOnly(f.rig.image, f.rig.f.ticket.operation, f.rig.selected, f.rig.pin,
            { true }, household, finance, clock = { now }, beforeCommitFixture = beforeCommit, afterCommitFixture = afterCommit,
            w07PaidMode = true, block = block)
    }

    private fun verifyW07Cash(f: W07CashFixture, count: Long) {
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            f.rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db ->
            fun scalar(q: String) = db.prepare(q).use { check(it.step()); it.getLong(0) }
            assertEquals(count, scalar("SELECT count(*) FROM household_confirmed_purchase"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_entry"))
            assertEquals(f.amount * count, scalar("SELECT coalesce(sum(amount_minor),0) FROM finance_entry WHERE kind='EXPENSE'"))
            assertEquals(0L, scalar("SELECT count(*) FROM finance_entry WHERE kind='INCOME'"))
            assertEquals(count, scalar("SELECT count(*) FROM execution_receipt"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_apply_grant WHERE receipt_id IS NOT NULL"))
            assertEquals(0L, scalar("SELECT count(*) FROM household_stock_receipt"))
            assertEquals(0L, scalar("SELECT count(*) FROM reality_outbox"))
        }
    }

    @Test fun w07CashDealHasOneApprovedReviewAndReceiptAcrossIntakes() {
        val f = w07CashFixture("w07-paid-discount")
        withW07Cash(f) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val c = f.command
            val intake = Sql16DevW06Intake(host) { c.purchase }
            val chat = w06FromChat(c).copy(paymentRef=c.paymentRef)
            val first = checkNotNull(recipeSynchronous { intake.fromChat(RECIPE_CHAT, chat) })
            val second = checkNotNull(recipeSynchronous { intake.fromSmartCompra(RECIPE_CHAT, w06Selection(c), c.expense, c.paymentRef) })
            assertEquals(first, second)
            assertTrue(first.reviewText.contains("80000"))
            assertTrue(host.apply(first.context(), c) is ReviewedConversationApplyResult.Denied)
            val approved = checkNotNull(recipeSynchronous { host.approve(first.context(), c) })
            val result = host.apply(approved.context(), c) as ReviewedConversationApplyResult.Committed
            assertEquals(approved.planFingerprint, result.receipt.planFingerprint)
            assertTrue(host.apply(approved.context(), c) is ReviewedConversationApplyResult.Denied)
        }
        verifyW07Cash(f, 1L)
    }

    @Test fun w07CashDeferredBenefitDoesNotReducePaidAmountOrBecomeIncome() {
        val f = w07CashFixture("w07-paid-deferred", cashback = true)
        withW07Cash(f) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
            assertTrue(pending.reviewText.contains("100000"))
            assertTrue(pending.reviewText.contains("no acreditado"))
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), f.command) })
            assertTrue(host.apply(approved.context(), f.command) is ReviewedConversationApplyResult.Committed)
        }
        verifyW07Cash(f, 1L)
    }

    @Test fun w07CashMissingPaymentOrWrongEligibilityCannotFallBackToW06() {
        val f = w07CashFixture("w07-paid-missing")
        withW07Cash(f) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command.copy(paymentRef=null)) })
            val paid = checkNotNull(f.paid)
            f.paid = null
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
            f.paid = paid.copy(eligibility = paid.eligibility.copy(scope="wrong-medium"))
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
        }
        assertEquals(0L, recipeCount(f.rig, "apply_attempt"))
        verifyW07Cash(f, 0L)
    }

    @Test fun w07CashSourceChangeAtSameAmountInvalidatesApprovedReview() {
        val f = w07CashFixture("w07-paid-stale-terms")
        withW07Cash(f) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), f.command) })
            f.offer = f.offer.copy(price=f.offer.price.copy(source=f.offer.price.source.copy(revision=2L)))
            assertTrue(host.apply(approved.context(), f.command) is ReviewedConversationApplyResult.Denied)
        }
        assertEquals(0L, recipeCount(f.rig, "apply_attempt"))
        verifyW07Cash(f, 0L)
    }

    @Test fun w07CashLossOfFinanceFactAtFinalGateRollsBackBoth() {
        val f = w07CashFixture("w07-paid-late-loss")
        var fixtureReached = false
        withW07Cash(f, { f.paid = null; fixtureReached = true }) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), f.command) })
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.apply(approved.context(), f.command))
        }
        assertTrue(fixtureReached)
        verifyW07Cash(f, 0L)
        assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, w06CrashReview(f.rig).state)
    }

    @Test fun w07CashRegressionW06ModeAcceptsOnlyUnstampedLegacyIntake() {
        val r = w06HostRig("w07-legacy-shape")
        val cmd = w06Command(r)
        withW06Host(r, w06Household(), w06Admin(true)) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, cmd.copy(paymentRef=cmd.purchase.purchaseRef)) })
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, cmd) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), cmd) })
            assertTrue(host.apply(approved.context(), cmd) is ReviewedConversationApplyResult.Committed)
        }
        verifyW06Rows(r, 1L)
    }


    private class W07FinancedFixture(
        val rig: RecipeRig, val command: Sql16DevW07FinancedPurchase,
        var fact: ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Financing?,
    )

    private fun w07FinancedFixture(label: String): W07FinancedFixture {
        val rig = w06HostRig(label)
        val purchase = w06Command(rig).purchase
        val scope = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Scope(purchase.principal,
            purchase.generation.id, purchase.generation.sequence, w06Cash, w06Currency)
        return W07FinancedFixture(rig, Sql16DevW07FinancedPurchase(purchase, w06Cash),
            ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Financing(
                ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Purchase(scope, purchase.purchaseRef), 120_000L, 3,
                ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Observation("finance-terms", 1L, 50L),
                java.time.YearMonth.of(1970,1), java.time.YearMonth.of(1970,2), 6_000L))
    }

    private fun <T> withW07Financed(
        f: W07FinancedFixture, grantAdmin: Boolean = true, before: () -> Unit = {}, after: () -> Unit = {},
        block: (Sql16DevW06PinnedHost) -> T,
    ): T = p2CutoverOwner(f.rig.image).use { owner ->
        val household = Sql16DevW06HouseholdAuthority("w06-human", "host-w06") {
            Sql16DevW06HouseholdAuthority.Quote(w06Currency, 120_000L, 7L).takeIf { _ -> it == f.command.purchase }
        }
        val finance = Sql16DevW06FinanceAdministrator(financingReader = { ref -> f.fact?.takeIf { it.purchase.reference == ref } },
            scheduleAdminAllowed = { account, currency, _ -> grantAdmin && account == w06Cash && currency == w06Currency }) { _, _, _ -> true }
        owner.withPinnedW06ReviewApplyDevOnly(f.rig.image, f.rig.f.ticket.operation, f.rig.selected, f.rig.pin,
            { true }, household, finance, clock = { 100L }, beforeCommitFixture = before, afterCommitFixture = after,
            w07FinancedMode = true, block = block)
    }

    private fun approveW07Financed(host: Sql16DevW06PinnedHost, f: W07FinancedFixture): ConversationPlanReviewSnapshot {
        val pending = checkNotNull(recipeSynchronous { host.submitFinanced(RECIPE_CHAT, f.command) })
        assertEquals(pending, recipeSynchronous { host.submitFinanced(RECIPE_CHAT, f.command) })
        assertTrue(pending.reviewText.contains("120000"))
        assertTrue(pending.reviewText.contains("3 cuotas de 40000"))
        assertTrue(pending.reviewText.contains("w06-cash"))
        assertTrue(host.applyFinanced(pending.context(), f.command) is ReviewedConversationApplyResult.Denied)
        return checkNotNull(recipeSynchronous { host.approveFinanced(pending.context(), f.command) })
    }

    private fun verifyW07Financed(f: W07FinancedFixture, count: Long) {
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            f.rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db ->
            fun scalar(q: String) = db.prepare(q).use { check(it.step()); it.getLong(0) }
            assertEquals(count, scalar("SELECT count(*) FROM household_confirmed_purchase"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_schedule"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_schedule WHERE currency_code='ARS' AND total_count=3 AND installment_minor=40000 AND recurrence='MONTHLY' AND start_period='1970-02' AND debt_id IS NULL"))
            assertEquals(count, scalar("SELECT count(*) FROM execution_receipt"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_apply_grant WHERE receipt_id IS NOT NULL AND operation_id='finance.schedule.create' AND object_scope='w06-cash'"))
            assertEquals(0L, scalar("SELECT count(*) FROM finance_entry"))
            assertEquals(0L, scalar("SELECT count(*) FROM household_stock_receipt"))
        }
    }


    private fun commitW07AfterSaleCash(f: W07CashFixture): ConversationPlanReviewSnapshot = withW07Cash(f) { host ->
        checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
        val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, f.command) })
        val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), f.command) })
        assertEquals(ar.com.faro.v5.owner.finance.api.W07DeferredFinance.BenefitAssessment.Denied,
            host.previewW07Benefit(approved.context(), f.command))
        (host.apply(approved.context(), f.command) as ReviewedConversationApplyResult.Committed).review
    }

    private fun w07AfterSaleEvent(
        f: W07CashFixture, receipt: ReceiptId,
    ): ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Accreditation {
        val fact = checkNotNull(f.paid)
        val s = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Scope(fact.principal, fact.generation.id,
            fact.generation.sequence, fact.account, fact.currency)
        val purchase = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Purchase(s, fact.purchaseRef)
        val origin = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.PaidOrigin(purchase, receipt, fact.amountMinor, fact.paidAt)
        return ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Accreditation(origin, "cashback-recorded", 20_000L,
            590L, ar.com.faro.v5.owner.finance.api.W07DeferredFinance.Observation("dev-finance-credit", 1L, 595L))
    }

    @Test fun w07AfterSaleReadsCommittedOriginAfterOfferExpiryAndNeverPostsCandidate() {
        val f = w07CashFixture("w07-aftersale-present", cashback = true)
        f.offer = f.offer.copy(accrualWindow = Sql16DevW07PaidTerms.BenefitWindow("cashback-recorded", 110L, 1000L))
        val original = commitW07AfterSaleCash(f)
        val id = checkNotNull(original.receipt).receiptId
        withW07Cash(f, now = 600L) { host ->
            val projected = host.previewW07Benefit(original.context(), f.command)
                as ar.com.faro.v5.owner.finance.api.W07DeferredFinance.BenefitAssessment.Expected
            assertEquals(id, projected.benefit.origin.receipt)
            assertEquals(1000L, projected.benefit.deadlineExclusive)
        }
        withW07Cash(f, now = 600L, accreditation = { if (it == id) w07AfterSaleEvent(f, id) else null }) { host ->
            val projected = host.previewW07Benefit(original.context(), f.command)
                as ar.com.faro.v5.owner.finance.api.W07DeferredFinance.BenefitAssessment.AccreditedCandidate
            assertEquals(id, projected.fact.origin.receipt)
            assertEquals(20_000L, projected.fact.amountMinor)
        }
        verifyW07Cash(f, 1L)
    }

    @Test fun w07AfterSaleRejectsAnotherReceiptAndReplacementCommercialWindow() {
        val f = w07CashFixture("w07-aftersale-altered", cashback = true)
        f.offer = f.offer.copy(accrualWindow = Sql16DevW07PaidTerms.BenefitWindow("cashback-recorded", 110L, 1000L))
        val original = commitW07AfterSaleCash(f)
        val id = checkNotNull(original.receipt).receiptId
        val denied = ar.com.faro.v5.owner.finance.api.W07DeferredFinance.BenefitAssessment.Denied
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, ReceiptId("foreign-receipt")) }) { host ->
            assertEquals(denied, host.previewW07Benefit(original.context(), f.command))
        }
        f.offer = f.offer.copy(accrualWindow = Sql16DevW07PaidTerms.BenefitWindow("cashback-recorded", 110L, 1001L))
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, id) }) { host ->
            assertEquals(denied, host.previewW07Benefit(original.context(), f.command))
        }
        verifyW07Cash(f, 1L)
    }

    @Test fun w07AfterSaleUnsealedWindowCannotBecomeMoney() {
        val f = w07CashFixture("w07-aftersale-no-window", cashback = true)
        val original = commitW07AfterSaleCash(f)
        val id = checkNotNull(original.receipt).receiptId
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, id) }) { host ->
            assertEquals(ar.com.faro.v5.owner.finance.api.W07DeferredFinance.BenefitAssessment.Denied,
                host.previewW07Benefit(original.context(), f.command))
        }
        verifyW07Cash(f, 1L)
    }


    private fun setupW07Credit(label: String): Pair<W07CashFixture, ConversationPlanReviewSnapshot> {
        val f = w07CashFixture(label, cashback = true)
        f.offer = f.offer.copy(accrualWindow = Sql16DevW07PaidTerms.BenefitWindow("cashback-recorded", 110L, 1000L))
        return f to commitW07AfterSaleCash(f)
    }

    private fun approveW07Credit(
        host: Sql16DevW06PinnedHost, f: W07CashFixture, original: ConversationPlanReviewSnapshot,
    ): ConversationPlanReviewSnapshot {
        val pending = checkNotNull(recipeSynchronous { host.submitCredit(original.context(), f.command) })
        assertEquals(pending, recipeSynchronous { host.submitCredit(original.context(), f.command) })
        assertTrue(host.applyCredit(pending.context(), original.context(), f.command) is ReviewedConversationApplyResult.Denied)
        assertTrue(pending.reviewText.contains("20000"))
        return checkNotNull(recipeSynchronous { host.approveCredit(pending.context(), original.context(), f.command) })
    }

    private fun verifyW07Credit(f: W07CashFixture, count: Long) {
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            f.rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db ->
            fun scalar(q: String) = db.prepare(q).use { check(it.step()); it.getLong(0) }
            assertEquals(1L, scalar("SELECT count(*) FROM household_confirmed_purchase"))
            assertEquals(1L, scalar("SELECT count(*) FROM finance_entry WHERE kind='EXPENSE' AND amount_minor=100000 AND provenance_label GLOB 'w06:v2:*'"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_entry WHERE kind='INCOME' AND amount_minor=20000 AND provenance_label GLOB 'w07-credit:v1:*'"))
            assertEquals(1L + count, scalar("SELECT count(*) FROM finance_entry"))
            assertEquals(1L + count, scalar("SELECT count(*) FROM execution_receipt"))
            assertEquals(count, scalar("SELECT count(*) FROM finance_apply_grant WHERE intent_key GLOB 'w07-credit:*' AND receipt_id IS NOT NULL"))
            assertEquals(0L, scalar("SELECT count(*) FROM household_stock_receipt"))
        }
    }

    @Test fun w07CreditPostsOneLinkedIncomeAndPreservesOriginal() {
        val (f, original) = setupW07Credit("w07-credit-positive")
        val id = checkNotNull(original.receipt).receiptId
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, id) }, grantCredit = true) { host ->
            checkNotNull(host.creditPolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val ready = approveW07Credit(host, f, original)
            val result = host.applyCredit(ready.context(), original.context(), f.command) as ReviewedConversationApplyResult.Committed
            assertTrue(id != result.receipt.receiptId)
            assertEquals(ready.planFingerprint, result.receipt.planFingerprint)
            assertTrue(host.applyCredit(ready.context(), original.context(), f.command) is ReviewedConversationApplyResult.Denied)
        }
        verifyW07Credit(f, 1L)
    }

    @Test fun w07CreditEstimateAndCashGrantCannotAuthorizeIncome() {
        val (f, original) = setupW07Credit("w07-credit-scope")
        val id = checkNotNull(original.receipt).receiptId
        withW07Cash(f, now = 600L) { host ->
            assertNull(recipeSynchronous { host.submitCredit(original.context(), f.command) })
        }
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, id) }) { host ->
            val ready = approveW07Credit(host, f, original)
            assertEquals(ReviewedConversationApplyResult.Denied("w07_credit_policy_unavailable"),
                host.applyCredit(ready.context(), original.context(), f.command))
        }
        verifyW07Credit(f, 0L)
    }

    @Test fun w07CreditLossOfEvidenceDuringCommitRollsBack() {
        val (f, original) = setupW07Credit("w07-credit-rollback")
        var reached = false
        val id = checkNotNull(original.receipt).receiptId
        withW07Cash(f, beforeCommit = { reached = true }, now = 600L,
            accreditation = { if (reached) null else w07AfterSaleEvent(f, id) }, grantCredit = true) { host ->
            checkNotNull(host.creditPolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val ready = approveW07Credit(host, f, original)
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.applyCredit(ready.context(), original.context(), f.command))
        }
        assertTrue(reached)
        verifyW07Credit(f, 0L)
    }

    @Test fun w07CreditDurableReceiptRecoversWithoutLiveCreditFact() {
        val (f, original) = setupW07Credit("w07-credit-recover")
        val id = checkNotNull(original.receipt).receiptId
        var key = ""
        withW07Cash(f, now = 600L, accreditation = { w07AfterSaleEvent(f, id) }, grantCredit = true,
            afterCommit = { error("fixture: COMMITTED observation lost") }) { host ->
            checkNotNull(host.creditPolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val ready = approveW07Credit(host, f, original)
            key = ready.reviewId
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.applyCredit(ready.context(), original.context(), f.command))
        }
        verifyW07Credit(f, 1L)
        val gate = SingleProcessMaterialWriteGate()
        val proof = FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(f.rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(f.rig.image, f.rig.f.ticket.operation, f.rig.selected, f.rig.pin, { true }) { witness ->
                val dir = witness.requireRealityFile(gate, f.rig.selected.generationId.value, f.rig.selected.sequence).parent
                ar.com.faro.v5.workspace.ConversationWorkspaceStore.openExistingWithPlanVerifier(
                    dir.resolve(GenerationStoreFiles.WORKSPACE).toString(), ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier,
                    materialWriteGate = gate,
                ).use { ws -> recipeSynchronous { ws.reviews(RECIPE_CHAT) }.single { it.reviewId == key } }
            }
        }
        withW07Cash(f, now = 610L) { host ->
            val result = host.recoverCredit(proof.context(), original.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(proof.transactionId, result.receipt.transactionId)
        }
        verifyW07Credit(f, 1L)
    }

    @Test fun w07AfterSaleRegressionCashDoesNotPostEstimatedIncome() {
        w07CashDeferredBenefitDoesNotReducePaidAmountOrBecomeIncome()
    }

    @Test fun w07FinancedOnePurchaseAndMonthlyScheduleCommitWithoutExpense() {
        val f = w07FinancedFixture("w07-financed-commit")
        withW07Financed(f) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val approval = approveW07Financed(host, f)
            val result = host.applyFinanced(approval.context(), f.command) as ReviewedConversationApplyResult.Committed
            assertEquals(approval.planFingerprint, result.receipt.planFingerprint)
            assertEquals(result.receipt, result.review.receipt)
            assertTrue(host.applyFinanced(approval.context(), f.command) is ReviewedConversationApplyResult.Denied)
        }
        verifyW07Financed(f, 1L)
    }

    @Test fun w07FinancedCashPermissionAndOtherTenderCannotAuthorizeSchedule() {
        val f = w07FinancedFixture("w07-financed-scope")
        val cash = w06Command(f.rig)
        withW06Host(f.rig, w06Household(), w06Admin(true)) { cashHost ->
            checkNotNull(cashHost.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            assertNull(recipeSynchronous { cashHost.submitFinanced(RECIPE_CHAT, f.command) })
        }
        withW07Financed(f, grantAdmin = false) { host ->
            assertNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, cash) })
            val approval = approveW07Financed(host, f)
            assertEquals(ReviewedConversationApplyResult.Denied("w06_finance_policy_unavailable"), host.applyFinanced(approval.context(), f.command))
        }
        assertEquals(0L, recipeCount(f.rig, "apply_attempt"))
        verifyW07Financed(f, 0L)
    }

    @Test fun w07FinancedLateEvidenceLossRollsBackBothAndReceipt() {
        val f = w07FinancedFixture("w07-financed-late")
        var entered = false
        withW07Financed(f, before = { entered = true; f.fact = null }) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val approval = approveW07Financed(host, f)
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.applyFinanced(approval.context(), f.command))
        }
        assertTrue(entered)
        assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, w06CrashReview(f.rig).state)
        verifyW07Financed(f, 0L)
    }

    @Test fun w07FinancedLostObservationRecoversCommittedReceiptWithoutReplay() {
        val f = w07FinancedFixture("w07-financed-recover")
        var reached = false
        withW07Financed(f, after = { reached = true; error("fixture: lost COMMITTED observation") }) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60000L)))
            val approval = approveW07Financed(host, f)
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.applyFinanced(approval.context(), f.command))
        }
        assertTrue(reached)
        verifyW07Financed(f, 1L)
        val applying = w06CrashReview(f.rig)
        assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
        f.fact = null
        withW06Host(f.rig, w06Household(), w06Admin(true)) { legacy ->
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, legacy.reconcile(applying.context()))
        }
        withW07Financed(f, grantAdmin = false) { host ->
            val observed = host.reconcile(applying.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(applying.transactionId, observed.receipt.transactionId)
        }
        verifyW07Financed(f, 1L)
    }

    @Test fun w07FinancedRegressionCashStillCommitsExistingContract() {
        w07CashDealHasOneApprovedReviewAndReceiptAcrossIntakes()
    }

    @Test fun w06HostLinksRealReviewAndBothOwnersOnThePinnedRoot() {
        val rig = w06HostRig("w06-host-positive")
        val command = w06Command(rig)
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            val epoch = checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            assertTrue(epoch > 0)
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertTrue(host.apply(pending.context(), command) is ReviewedConversationApplyResult.Denied)
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
            val committed = host.apply(approved.context(), command) as ReviewedConversationApplyResult.Committed
            assertEquals(ConversationPlanReviewState.COMMITTED, committed.review.state)
            assertEquals(committed.receipt, committed.review.receipt)
            assertTrue(host.apply(approved.context(), command) is ReviewedConversationApplyResult.Denied)
        }
        verifyW06Rows(rig, 1L)
    }

    @Test fun w06HostReviewCannotIssueFinancePolicyOrApplyWithoutIt() {
        val rig = w06HostRig("w06-host-no-finance")
        val command = w06Command(rig)
        withW06Host(rig, w06Household(), w06Admin(false)) { host ->
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
            assertEquals(null, host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            assertEquals(ReviewedConversationApplyResult.Denied("w06_finance_policy_unavailable"), host.apply(approved.context(), command))
        }
        verifyW06Rows(rig, 0L)
    }

    @Test fun w06HostFinancePolicyCannotReplaceARevokedHouseholdLease() {
        val rig = w06HostRig("w06-host-home-revoked")
        val command = w06Command(rig)
        val household = w06Household()
        withW06Host(rig, household, w06Admin(true)) { host ->
            checkNotNull(host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
            household.revoke()
            assertEquals(ReviewedConversationApplyResult.Denied("w06_household_lease_unavailable"), host.apply(approved.context(), command))
        }
        verifyW06Rows(rig, 0L)
    }

    private fun w06WithFinalGate(
        rig: RecipeRig,
        household: Sql16DevW06HouseholdAuthority,
        clock: () -> Long,
        beforeCommit: () -> Unit,
    ): ReviewedConversationApplyResult = p2CutoverOwner(rig.image).use { owner ->
        owner.withPinnedW06ReviewApplyDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin,
            { true }, household, w06Admin(true), clock, beforeCommitFixture = beforeCommit) { host ->
            assertEquals(1L, host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
            val command = w06Command(rig)
            val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
            val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
            host.apply(approved.context(), command)
        }
    }

    @Test fun w06FinalGateRejectsReentrantHouseholdRevocation() {
        val rig = w06HostRig("w06-final-household-revoked")
        val household = w06Household()
        var reached = false
        val result = w06WithFinalGate(rig, household, { 100L }) {
            reached = true
            household.revoke()
        }
        assertTrue(reached)
        assertEquals(ReviewedConversationApplyResult.RecoveryRequired, result)
        verifyW06Rows(rig, 0L)
    }

    @Test fun w06MatrixAbsentFinanceAccountNeverPrepares() {
        val rig = w06HostRig("w06-matrix-account-absent")
        val cmd = w06Command(rig)
        val missing = cmd.copy(expense=cmd.expense.copy(accountId=ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("absent-finance")))
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            assertNull(recipeSynchronous { host.submit(RECIPE_CHAT, missing) })
        }
        assertEquals(0L, recipeCount(rig, "apply_attempt"))
        verifyW06Rows(rig, 0L)
    }

    @Test fun w06MatrixLateFinanceOwnerRevocationRollsBackBothAndReceipt() {
        val rig = w06HostRig("w06-final-finance-live-revoke")
        val command = w06Command(rig)
        val authority = w06Admin(true)
        val household = w06Household()
        var revokedInCommitWindow = false
        p2CutoverOwner(rig.image).use { owner ->
            owner.withPinnedW06ReviewApplyDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin,
                { true }, household, authority, { 100L }, beforeCommitFixture = {
                    check(household.terms(command.purchase) != null)
                    authority.revoke()
                    revokedInCommitWindow = true
                }) { host ->
                assertEquals(1L, host.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)))
                val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
                val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
                assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.apply(approved.context(), command))
            }
        }
        assertTrue(revokedInCommitWindow)
        verifyW06Rows(rig, 0L)
        val path = rig.target.resolve(GenerationStoreFiles.REALITY)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
            fun count(sql: String) = db.prepare(sql).use { check(it.step()); it.getLong(0) }
            assertEquals(1L, count("SELECT count(*) FROM finance_acl_policy WHERE revoked=0"))
            assertEquals(0L, count("SELECT count(*) FROM finance_apply_grant"))
            assertEquals(1L, count("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
        }
        assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, w06CrashReview(rig).state)
    }

    @Test fun w06FinalGateRejectsGrantExpiry() {
        val rig = w06HostRig("w06-final-finance-expired")
        var now = 100L
        val result = w06WithFinalGate(rig, w06Household(), { now }) { now = 6000L }
        assertEquals(6000L, now)
        assertEquals(ReviewedConversationApplyResult.RecoveryRequired, result)
        verifyW06Rows(rig, 0L)
    }

    @Test fun w06FinalGateExcludesCompetingFinanceProcess() {
        val rig = w06HostRig("w06-final-other-process")
        fun revokeProcess(expectedExit: Int) {
            val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
            val classpath = checkNotNull(System.getProperty("faro.maintenance.test.runtimeClasspath"))
            val child = ProcessBuilder(javaBin.toString(), "-cp", classpath, FaroSql16DevCutoverChild::class.java.name,
                rig.image.root.toString(), rig.image.expectedSealSha256, rig.f.ticket.operation.value,
                "W06_REVOKE_OWNER", rig.pin).redirectErrorStream(true).start()
            g4ProcessOutput(child, expectedExit)
        }
        val result = w06WithFinalGate(rig, w06Household(), { 100L }) { revokeProcess(81) }
            as ReviewedConversationApplyResult.Committed
        assertEquals(result.receipt, result.review.receipt)
        verifyW06Rows(rig, 1L)
        revokeProcess(0)
        verifyW06Rows(rig, 1L)
        assertEquals(result.receipt, w06CrashReview(rig).receipt)
    }

    private fun w06CrashChild(rig: RecipeRig, before: Boolean) {
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val classpath = checkNotNull(System.getProperty("faro.maintenance.test.runtimeClasspath"))
        val child = ProcessBuilder(javaBin.toString(), "-cp", classpath, FaroSql16DevCutoverChild::class.java.name,
            rig.image.root.toString(), rig.image.expectedSealSha256, rig.f.ticket.operation.value,
            if (before) "W06_CRASH_BEFORE" else "W06_CRASH_AFTER", rig.pin).redirectErrorStream(true).start()
        g4ProcessOutput(child, if (before) 78 else 79)
    }

    private fun w06CrashReview(rig: RecipeRig): ConversationPlanReviewSnapshot {
        val gate = SingleProcessMaterialWriteGate()
        return FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                val dir = proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence).parent
                ar.com.faro.v5.workspace.ConversationWorkspaceStore.openExistingWithPlanVerifier(
                    dir.resolve(GenerationStoreFiles.WORKSPACE).toString(),
                    ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate,
                ).use { ws -> recipeSynchronous { ws.reviews(RECIPE_CHAT) }.single() }
            }
        }
    }

    @Test fun w06CrashAfterCommitReconcilesWithoutOwnerGrantsOrCurrentClock() {
        val rig = w06HostRig("w06-crash-after")
        val originals = hardenP1OriginalSha256(rig.f.root)
        w06CrashChild(rig, before = false)
        val applying = w06CrashReview(rig)
        assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
        verifyW06Rows(rig, 1L)
        withW06Host(rig, w06Household(), w06Admin(true)) {
            assertEquals(2L, it.financePolicy(w06Cash, w06Currency, RealityW06Sql16PinnedCore.PolicyChange.Revoke(1L)))
        }
        val deniedHousehold = w06Household().also { it.revoke() }
        p2CutoverOwner(rig.image).use { owner ->
            owner.withPinnedW06ReviewApplyDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin,
                { true }, deniedHousehold, w06Admin(false), clock = { error("Recovery must not depend on a new clock") }) { host ->
                val committed = host.reconcile(applying.context()) as ReviewedConversationApplyResult.Committed
                assertEquals(applying.transactionId, committed.receipt.transactionId)
                assertEquals(applying.planFingerprint, committed.receipt.planFingerprint)
                assertEquals(committed.receipt, committed.review.receipt)
                assertTrue(host.apply(committed.review.context(), w06Command(rig)) is ReviewedConversationApplyResult.Denied)
            }
        }
        assertEquals(ConversationPlanReviewState.COMMITTED, w06CrashReview(rig).state)
        verifyW06Rows(rig, 1L)
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    private data class W06PhysicalRecovery(
        val mainOnly: Path, val replay: Path, val originals: Map<String, String>, val predecessor: Map<String, String>,
    )

    private fun recoverW06PhysicalCopy(rig: RecipeRig, dest: Path): W06PhysicalRecovery {
        val predecessor = hardenP1OriginalSha256(rig.f.root)
        w06CrashChild(rig, before = false)
        val original = hardenP1OriginalSha256(rig.image.root)
        val mainOnly = dest.resolve("reality-main-only.db")
        val replay = Files.createDirectory(dest.resolve("five-stores"))
        check(!replay.startsWith(rig.image.root) && !replay.startsWith(rig.f.root))
        val gate = SingleProcessMaterialWriteGate()
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                fun exactTarget() = proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
                val reality = exactTarget()
                assertEquals(rig.target.resolve(GenerationStoreFiles.REALITY), reality)
                val wal = reality.resolveSibling(reality.fileName.toString() + "-wal")
                assertTrue(Files.isRegularFile(wal, NOFOLLOW_LINKS) && Files.size(wal) > 32)
                fun copyExact(source: Path, target: Path) {
                    val initial = Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                    check(initial.isRegularFile && initial.fileKey() != null && initial.size() in 0L..8_388_608L)
                    check((Files.getAttribute(source, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
                    val before = digest(Files.newInputStream(source, NOFOLLOW_LINKS).use { it.readAllBytes() })
                    Files.copy(source, target, NOFOLLOW_LINKS)
                    val copied = Files.readAttributes(target, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                    check(copied.isRegularFile && copied.fileKey() != initial.fileKey() && copied.size() == initial.size())
                    assertTrue(before.contentEquals(digest(Files.readAllBytes(target))))
                    assertTrue(before.contentEquals(digest(Files.newInputStream(source, NOFOLLOW_LINKS).use { it.readAllBytes() })))
                    assertEquals(initial.fileKey(), Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
                }
                copyExact(reality, mainOnly)
                for (name in GenerationStoreFiles.WORKSPACE_V2) {
                    copyExact(reality.parent.resolve(name), replay.resolve(name))
                    check(Files.notExists(reality.parent.resolve(name + "-journal"), NOFOLLOW_LINKS))
                    for (suffix in listOf("-wal", "-shm")) {
                        val sidecar = reality.parent.resolve(name + suffix)
                        if (!Files.notExists(sidecar, NOFOLLOW_LINKS)) copyExact(sidecar, replay.resolve(name + suffix))
                    }
                    assertEquals(reality, exactTarget())
                }
                assertEquals(original, hardenP1OriginalSha256(rig.image.root))
            }
        }
        return W06PhysicalRecovery(mainOnly, replay, original, predecessor)
    }

    private fun w09FinanceTicket(
        rig: RecipeRig,
        now: Long,
        selected: ActiveGenerationPointer = rig.selected,
    ) = Sql16DevFinanceProjectionTicket(
        rig.f.ticket.operation, selected, rig.image.expectedSealSha256, rig.pin,
        "b".repeat(64), "finance-dev-owner", W09Projection.Selection(w06Currency, w06Cash),
        now - 1, now + 20_000,
    )

    @Test fun w09FinanceProjectionSeesPinnedWalWithoutAdditionalEffects() {
        val rig = recipeRig("w09-sql16-finance-wal") { path ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
                db.execSQL("PRAGMA foreign_keys=ON")
                db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Caja W06','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('w06-cash','w09-opening',500)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('w06-cash',500,'CONFIRMED',0,'fixture-only')")
            }
        }
        val copies = recoverW06PhysicalCopy(rig, Files.createTempDirectory(sandbox, "w09-sql16-immutable-"))
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            copies.mainOnly.toUri().toString() + "?mode=ro&immutable=1",
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_URI,
        ).use { db ->
            db.prepare("SELECT count(*) FROM finance_entry WHERE account_id='w06-cash'").use {
                check(it.step())
                assertEquals(0L, it.getLong(0))
            }
        }
        val now = System.currentTimeMillis()
        val ticket = w09FinanceTicket(rig, now)
        val request = W09ProjectionPort.Request(ticket.selection, java.time.ZoneOffset.UTC, now)
        val gate = SingleProcessMaterialWriteGate()
        val result = FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            checkNotNull(owner.observePinnedFinanceRadarDevOnly(ticket, request, { ticket }) { now })
        }
        assertEquals(ticket.selection, result.selection)
        assertEquals(rig.selected.sequence, checkNotNull(result.stamp).sequence)
        assertEquals(rig.selected.generationId.value, result.stamp?.generation)
        val cutoff = result.chart[6]
        assertEquals(W09Projection.Certainty.REAL, cutoff.certainty)
        assertEquals(375L, cutoff.valueMinor)
        assertEquals(W09Projection.Certainty.ESTIMATED, result.presentClose.certainty)
        assertEquals(375L, result.presentClose.valueMinor)
        verifyW06Rows(rig, 1L)
        assertEquals(copies.predecessor, hardenP1OriginalSha256(rig.f.root))
        assertEquals(rig.selected, FileSql16DevTypedCoreRecordsReader(rig.image.root).readPointerFull())
    }

    @Test fun w09FinanceProjectionRequiresExactCurrentOwnerSelection() {
        val rig = w06HostRig("w09-finance-denial")
        val now = System.currentTimeMillis()
        val ticket = w09FinanceTicket(rig, now)
        val request = W09ProjectionPort.Request(ticket.selection, java.time.ZoneOffset.UTC, now)
        val before = hardenP1OriginalSha256(rig.f.root)
        p2CutoverOwner(rig.image).use { owner ->
            assertNull(owner.observePinnedFinanceRadarDevOnly(ticket,
                request.copy(selection = W09Projection.Selection(
                    ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("USD"), w06Cash)),
                { ticket }) { now })
            assertNull(owner.observePinnedFinanceRadarDevOnly(ticket, request.copy(offsetMonths = 6), { ticket }) { now })
            assertNull(owner.observePinnedFinanceRadarDevOnly(ticket, request, { w09FinanceTicket(rig, now) }) { now })
            // An identical claim or a later return of the old reference cannot resurrect it.
            assertNull(owner.observePinnedFinanceRadarDevOnly(ticket, request, { ticket }) { now })

            val expires = w09FinanceTicket(rig, now)
            assertNull(owner.observePinnedFinanceRadarDevOnly(expires, request, { expires }) { expires.expiresAtMs })
            val wasRevoked = w09FinanceTicket(rig, now)
            var checks = 0
            assertThrows(IllegalStateException::class.java) {
                owner.observePinnedFinanceRadarDevOnly(wasRevoked, request,
                    { if (++checks == 1) wasRevoked else null }) { now }
            }
            assertTrue(checks >= 2)
            assertNull(owner.observePinnedFinanceRadarDevOnly(wasRevoked, request, { wasRevoked }) { now })
            val changedSequence = w09FinanceTicket(rig, now, rig.selected.copy(sequence = rig.selected.sequence + 1))
            assertNull(owner.observePinnedFinanceRadarDevOnly(changedSequence, request, { changedSequence }) { now })
            assertFalse(changedSequence.admitted(changedSequence, now))
        }
        assertEquals(before, hardenP1OriginalSha256(rig.f.root))
        assertEquals(rig.selected, FileSql16DevTypedCoreRecordsReader(rig.image.root).readPointerFull())
        assertEquals(0L, recipeCount(rig, "execution_receipt"))
    }

    @Test fun productFinanceCalendarBindsWindowAndSuppressesUnassignedAmounts() {
        val now = System.currentTimeMillis()
        val zone = java.time.ZoneOffset.UTC
        val month = java.time.YearMonth.from(java.time.Instant.ofEpochMilli(now).atZone(zone))
        val due = month.plusMonths(7).atDay(1)
        val (f, pristine) = recipeImage("p003b-calendar-owner", { path ->
            seedProductFinanceSnapshot(path)
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
                db.execSQL("INSERT INTO finance_plan_item VALUES " +
                    "('unassigned-p003b',NULL,NULL,NULL,'${due.toString().take(7)}',1,'$due','ARS',9600,'PLANNED',0)")
            }
        }, productFinanceEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root, it, expected) }
        val selection = Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS.selection()
        fun ticket(window: Sql16DevSyntheticEnrollment.ProductFinanceWindow?, selected: ActiveGenerationPointer = pointer) =
            Sql16DevFinanceProjectionTicket(expected.operation, selected, expected.seal, pin,
                "7".repeat(64), "product-calendar-test", selection, now, now + 30_000L, window)
        val current = ticket(Sql16DevSyntheticEnrollment.ProductFinanceWindow.CURRENT)
        val seven = ticket(Sql16DevSyntheticEnrollment.ProductFinanceWindow.MONTH_7)
        val q = W09ProjectionPort.Request(selection, zone, now)
        val before = hardenP1OriginalSha256(f.root)
        p2CutoverOwner(image).use { owner ->
            val base = checkNotNull(owner.observePinnedProductFinanceDevOnly(current, q, { current }) { now })
            val sevenQuery = q.copy(offsetMonths = 7)
            assertNull(owner.observePinnedFinanceRadarDevOnly(seven, sevenQuery, { seven }) { now })
            assertNull(owner.observePinnedFinanceRadarDevOnly(current, q, { current }) { now })
            assertNull(owner.observePinnedProductFinanceDevOnly(current, sevenQuery, { current }) { now })
            assertNull(owner.observePinnedProductFinanceDevOnly(seven, q.copy(offsetMonths = 36), { seven }) { now })
            assertNull(owner.observePinnedProductFinanceDevOnly(seven, sevenQuery.copy(selection =
                Sql16DevSyntheticEnrollment.ProductFinanceAccount.DOLLARS.selection()), { seven }) { now })
            val legacy = ticket(null)
            assertNull(owner.observePinnedProductFinanceDevOnly(legacy, q, { legacy }) { now })
            val drift = ticket(Sql16DevSyntheticEnrollment.ProductFinanceWindow.MONTH_7, pointer.copy(sequence = pointer.sequence + 1))
            assertNull(owner.observePinnedProductFinanceDevOnly(drift, sevenQuery, { drift }) { now })
            val result = checkNotNull(owner.observePinnedProductFinanceDevOnly(seven, sevenQuery, { seven }) { now })
            assertEquals(base.chart, result.chart)
            assertEquals(base.presentClose, result.presentClose)
            assertEquals(month.plusMonths(7), result.details.first().point.period)
            assertNull(result.details.first().point.valueMinor)
            assertEquals(W09Projection.Coverage.PARTIAL, result.details.first().point.coverage)
            assertTrue(result.details.all { it.obligations.isEmpty() })
            val replaced = ticket(Sql16DevSyntheticEnrollment.ProductFinanceWindow.MONTH_7)
            assertNull(owner.observePinnedProductFinanceDevOnly(replaced, sevenQuery, { seven }) { now })
            assertNull(owner.observePinnedProductFinanceDevOnly(replaced, sevenQuery, { replaced }) { now })
        }
        // An identically named ticket is not authority in a different private root.
        val foreign = Files.move(root, root.resolveSibling("faro-p2-sql16-p003b-other"))
        val other = Sql16DevBootstrapImage.Result(foreign, image.expectedSealSha256)
        p2CutoverOwner(other).use { owner ->
            assertNull(owner.observePinnedProductFinanceDevOnly(seven, q.copy(offsetMonths = 7), { seven }) { now })
        }
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    private val w09CommerceSku get() = CommercialProductKey("w09-selected-yerba")
    private val w09CommerceNeed get() = HouseholdNeedId("w09-selected-need")

    private fun seedW09OwnerBatchFixture(path: Path, includeFinance: Boolean): String {
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("INSERT INTO household_need VALUES ('w09-selected-need','Yerba',1000,'UNIT','NORMAL','OPEN',1,NULL)")
            db.execSQL("INSERT INTO household_need VALUES ('w09-other-need','Arroz',2000,'UNIT','NORMAL','OPEN',2,NULL)")
            db.execSQL("UPDATE household_need_state SET revision=2 WHERE singleton_id=1")
            if (includeFinance) {
                db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Caja W06','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('w06-cash','w09-batch-opening',500)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('w06-cash',500,'CONFIRMED',0,'fixture-only')")
            }
        }
        // Replace only the placeholder fixture file, before authentication/materialization.
        val evidence = path.resolveSibling(GenerationStoreFiles.COMMERCIAL_EVIDENCE)
        Files.delete(evidence)
        return CommercialEvidenceStore(evidence.toString(), clock = { 980L }, stagedTypedTermsV2 = true).use { store ->
            val terms = CommercialEvidenceTypedTerms(
                localityKind = CommercialLocalityKind.KNOWN, localityCode = "AR-SF",
                validFromEpochMillis = 700L, validUntilEpochMillis = 1200L,
                presentationQuantityThousandths = 1000L, presentationUnit = CommercialPresentationUnit.UNIT,
                packCount = 1, paymentMethod = CommercialPaymentMethod.CASH,
                eligibility = CommercialEligibility.GENERAL, promotionKind = CommercialPromotionKind.NONE,
            )
            listOf(w09CommerceSku, CommercialProductKey("w09-other-sku")).forEachIndexed { i, key ->
                assertTrue(store.recordWithTypedTerms(
                    CommercialPriceObservation(key, CommercialMerchant("Comercio DEV"),
                        CommercialCurrencyCode("ARS"), 12000L + i, CommercialEvidenceSourceKind.MANUAL,
                        "manual:${key.value}", 910L),
                    terms, IdempotencyKey("w09-fixture-$i"), PayloadFingerprint("w09-fixture-fingerprint-$i"),
                ) is CommercialEvidenceRecordOutcome.Committed)
            }
            store.stagedTypedPortability.snapshot().sourceWatermark
        }
    }

    private fun w09CommerceRig(label: String, includeFinance: Boolean = false): Pair<RecipeRig, String> {
        var watermark: String? = null
        val rig = recipeRig(label) { watermark = seedW09OwnerBatchFixture(it, includeFinance) }
        return rig to checkNotNull(watermark)
    }

    private fun w09CommerceContext(rig: RecipeRig, now: Long, pointer: ActiveGenerationPointer = rig.selected) =
        Sql16DevCommerceReadContext(rig.f.ticket.operation, pointer, rig.image.expectedSealSha256, rig.pin,
            "a".repeat(64), "w09-dev-selected-commerce", now - 1, now + 20_000)

    @Test fun w09CommerceSelectsExactSql16NeedAndKeepsFullEvidenceWatermark() {
        val (rig, expectedWatermark) = w09CommerceRig("w09-selected-commerce")
        val baseline = hardenP1OriginalSha256(rig.f.root)
        val now = System.currentTimeMillis()
        val ctx = w09CommerceContext(rig, now)
        val household = Sql16DevCommerceReadTicket.Need(ctx, w09CommerceNeed)
        val evidence = Sql16DevCommerceReadTicket.Product(ctx, w09CommerceSku)
        val read = p2CutoverOwner(rig.image).use { owner ->
            checkNotNull(owner.observePinnedSelectedCommerceDevOnly(household, evidence, { household }, { evidence }) { now })
        }
        assertEquals(rig.selected, read.pointer)
        assertEquals(2L, read.householdRevision)
        assertEquals(w09CommerceNeed, read.need.id)
        assertEquals(expectedWatermark, read.evidence.sourceWatermark)
        val only = read.evidence.records.single()
        assertEquals(w09CommerceSku.value, only.observation.productKey)
        assertEquals(1200L, checkNotNull(only.terms).validUntilEpochMillis)
        assertEquals(0L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(baseline, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun w09CommerceRequiresBothIndependentOwnerDecisions() {
        val (rig, _) = w09CommerceRig("w09-commercial-denials")
        val original = hardenP1OriginalSha256(rig.f.root)
        val now = System.currentTimeMillis()
        fun pair(context: Sql16DevCommerceReadContext = w09CommerceContext(rig, now)) =
            Sql16DevCommerceReadTicket.Need(context, w09CommerceNeed) to
                Sql16DevCommerceReadTicket.Product(context, w09CommerceSku)
        p2CutoverOwner(rig.image).use { owner ->
            val (n1, p1) = pair()
            assertNull(owner.observePinnedSelectedCommerceDevOnly(n1, p1, { null }, { p1 }) { now })
            assertFalse(n1.admitted(n1, now))
            assertTrue(p1.admitted(p1, now))
            val (n2, p2) = pair()
            assertNull(owner.observePinnedSelectedCommerceDevOnly(n2, p2, { n2 }, { null }) { now })
            assertTrue(n2.admitted(n2, now))
            assertFalse(p2.admitted(p2, now))

            val (n3, p3) = pair()
            val nonSelected = Sql16DevCommerceReadTicket.Product(n3.context, CommercialProductKey("w09-other-sku"))
            assertNull(owner.observePinnedSelectedCommerceDevOnly(n3, p3, { n3 }, { nonSelected }) { now })
            assertNull(owner.observePinnedSelectedCommerceDevOnly(n3, p3, { n3 }, { p3 }) { now })

            val (n4, p4) = pair(w09CommerceContext(rig, now, rig.selected.copy(sequence = rig.selected.sequence + 1)))
            assertNull(owner.observePinnedSelectedCommerceDevOnly(n4, p4, { n4 }, { p4 }) { now })
            assertFalse(n4.admitted(n4, now))
            assertFalse(p4.admitted(p4, now))
        }
        assertEquals(rig.selected, FileSql16DevTypedCoreRecordsReader(rig.image.root).readPointerFull())
        assertEquals(0L, recipeCount(rig, "execution_receipt"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun w09OwnerBatchReadsBothIndependentSourcesUnderOneSelectedSql16Root() {
        val (rig, digest) = w09CommerceRig("w09-owner-read-batch", includeFinance = true)
        val originals = hardenP1OriginalSha256(rig.f.root)
        val now = System.currentTimeMillis()
        val finance = w09FinanceTicket(rig, now)
        val ctx = w09CommerceContext(rig, now)
        val need = Sql16DevCommerceReadTicket.Need(ctx, w09CommerceNeed)
        val product = Sql16DevCommerceReadTicket.Product(ctx, w09CommerceSku)
        val batch = p2CutoverOwner(rig.image).use { owner ->
            owner.observePinnedRadarOwnerBatchDevOnly(
                rig.selected,
                Sql16DevRadarFinanceQuery(finance, W09ProjectionPort.Request(finance.selection, java.time.ZoneOffset.UTC, now)) { finance },
                Sql16DevRadarCommerceQuery(need, product, { need }, { product }),
            ) { now }
        }
        val result = checkNotNull(batch)
        assertEquals(rig.selected, result.pointer)
        assertEquals(500L, checkNotNull(result.finance).chart[6].valueMinor)
        assertEquals(W09Projection.Certainty.REAL, result.finance?.chart?.get(6)?.certainty)
        assertEquals(W09Projection.Certainty.ESTIMATED, result.finance?.presentClose?.certainty)
        assertEquals(digest, checkNotNull(result.commerce).evidence.sourceWatermark)
        assertEquals(w09CommerceNeed, result.commerce?.need?.id)
        assertEquals(w09CommerceSku.value, result.commerce?.evidence?.records?.single()?.observation?.productKey)
        assertEquals(0L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun w09OwnerBatchRedactsRevokedDataWithoutPromotingTheOtherOwner() {
        val (rig, _) = w09CommerceRig("w09-owner-batch-revocation", includeFinance = true)
        val before = hardenP1OriginalSha256(rig.f.root)
        val now = System.currentTimeMillis()
        fun financeQuery(ticket: Sql16DevFinanceProjectionTicket, current: () -> Sql16DevFinanceProjectionTicket?) =
            Sql16DevRadarFinanceQuery(ticket, W09ProjectionPort.Request(ticket.selection, java.time.ZoneOffset.UTC, now), current)
        p2CutoverOwner(rig.image).use { owner ->
            val finance = w09FinanceTicket(rig, now)
            var financeLive: Sql16DevFinanceProjectionTicket? = finance
            val ctx = w09CommerceContext(rig, now)
            val need = Sql16DevCommerceReadTicket.Need(ctx, w09CommerceNeed)
            val product = Sql16DevCommerceReadTicket.Product(ctx, w09CommerceSku)
            var financeChecked = false
            val batch = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(
                rig.selected,
                financeQuery(finance) { financeChecked = true; financeLive },
                Sql16DevRadarCommerceQuery(need, product, { need }, {
                    assertTrue(financeChecked)
                    financeLive = null
                    product
                }),
            ) { now })
            assertNull(batch.finance)
            assertEquals(w09CommerceNeed, checkNotNull(batch.commerce).need.id)
            assertFalse(finance.admitted(finance, now))

            val renewed = w09FinanceTicket(rig, now)
            val b = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(
                rig.selected, financeQuery(renewed) { renewed },
                Sql16DevRadarCommerceQuery(need, product, { need }, { null }),
            ) { now })
            assertEquals(500L, checkNotNull(b.finance).chart[6].valueMinor)
            assertNull(b.commerce)
            val next = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(rig.selected, null, null) { now })
            assertNull(next.finance)
            assertNull(next.commerce)
        }
        assertEquals(rig.selected, FileSql16DevTypedCoreRecordsReader(rig.image.root).readPointerFull())
        assertEquals(before, hardenP1OriginalSha256(rig.f.root))
        assertEquals(0L, recipeCount(rig, "execution_receipt"))
    }

    @Test fun w06PostMaterialWalRestoresRealCommitWithoutMutatingOriginals() {
        val rig = w06HostRig("w06-real-wal")
        val (mainOnly, replay, original, predecessor) = recoverW06PhysicalCopy(
            rig, Files.createTempDirectory(sandbox, "w06-recovery-only-"),
        )
        val gate = SingleProcessMaterialWriteGate()
        val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
        driver.open(mainOnly.toUri().toString() + "?mode=ro&immutable=1",
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_URI,
        ).use { db ->
            db.prepare("SELECT count(*) FROM execution_receipt").use {
                assertTrue(it.step()); assertEquals(0L, it.getLong(0)); assertFalse(it.step())
            }
        }
        val writableCopy = androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            driver.open(replay.resolve(name).toString(), writableCopy).use { db ->
                Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, true))
            }
        }
        val review = ar.com.faro.v5.workspace.ConversationWorkspaceStore.openExistingWithPlanVerifier(
            replay.resolve(GenerationStoreFiles.WORKSPACE).toString(),
            ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier, materialWriteGate = gate,
        ).use { ws -> recipeSynchronous { ws.reviews(RECIPE_CHAT) }.single() }
        assertEquals(ConversationPlanReviewState.APPLYING, review.state)
        assertEquals(null, review.receipt)
        val tx = checkNotNull(review.transactionId).value
        val fp = review.planFingerprint.value
        driver.open(replay.resolve(GenerationStoreFiles.REALITY).toString(), writableCopy).use { db ->
            fun count(table: String) = db.prepare("SELECT count(*) FROM " + table).use {
                check(it.step()); it.getLong(0)
            }
            assertEquals(1L, count("execution_receipt"))
            assertEquals(1L, count("household_confirmed_purchase"))
            assertEquals(1L, count("finance_entry"))
            assertEquals(0L, count("household_stock_receipt"))
            assertEquals(0L, count("reality_outbox"))
            db.prepare("""
                SELECT r.receipt_id, r.commit_recorded_at_epoch_millis, p.purchase_ref, p.confirmed_by,
                       p.confirmed_at_ms, e.entry_id, e.currency_code, e.provenance_label
                FROM execution_receipt r JOIN apply_attempt a ON a.transaction_id=r.transaction_id
                JOIN finance_apply_grant g ON g.receipt_id=r.receipt_id AND g.fingerprint=r.plan_fingerprint
                JOIN finance_entry e ON e.account_id=g.object_scope
                CROSS JOIN household_confirmed_purchase p
                WHERE a.state='COMMITTED' AND a.plan_fingerprint=r.plan_fingerprint
                  AND r.transaction_id=?1 AND r.plan_fingerprint=?2 AND g.intent_key=?3
                  AND e.kind='EXPENSE' AND e.amount_minor=125 AND e.account_id='w06-cash'
                  AND p.stock_item_ref='rice' AND p.quantity_thousandths=1000 AND p.unit='UNIT'
            """.trimIndent()).use { row ->
                row.bindText(1, tx); row.bindText(2, fp); row.bindText(3, review.reviewId)
                assertTrue(row.step())
                assertEquals("w06-purchase", row.getText(2))
                assertEquals("w06-human", row.getText(3))
                assertEquals("ARS", row.getText(6))
                val link = "w06:v1:" + CanonicalHashBuilder.domain("faro.w06.receipt-link.v1")
                    .string("intent", review.reviewId).string("principal", row.getText(3))
                    .string("generation", rig.selected.generationId.value).string("sequence", rig.selected.sequence.toString())
                    .string("purchase", row.getText(2)).string("expense", row.getText(5))
                    .string("transaction", tx).string("receipt", row.getText(0)).string("fingerprint", fp).sha256Hex()
                val seal = "w06:v2:" + CanonicalHashBuilder.domain("faro.w06.receipt-link.v2")
                    .string("identity", link).string("currency", row.getText(6))
                    .string("confirmed", row.getLong(4).toString()).string("committed", row.getLong(1).toString()).sha256Hex()
                assertEquals(seal, row.getText(7))
                assertFalse(row.step())
            }
        }
        assertEquals(original, hardenP1OriginalSha256(rig.image.root))
        assertEquals(predecessor, hardenP1OriginalSha256(rig.f.root))
    }

    /** Bridge for the generation module's authenticated archive test; no production callers. */
    private fun archiveReadyRig(label: String): RecipeRig = recipeRig(label) { reality ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(reality.toString()).use { db ->
                db.execSQL("INSERT INTO finance_account VALUES ('w06-cash','Caja W06','ARS','CASH')")
            }
            fun replaceProbe(name: String): String =
                reality.resolveSibling(name).also { Files.delete(it) }.toString()
            val commercial = replaceProbe(GenerationStoreFiles.COMMERCIAL_EVIDENCE)
            ar.com.faro.v5.evidence.CommercialEvidenceStore(commercial).close()
            ar.com.faro.v5.evidence.CommercialEvidenceStore(commercial,
                stagedTypedTermsV2 = true, stagedSemanticBackupV2 = true).close()
            ar.com.faro.v5.evidence.WebEvidenceStore(replaceProbe(GenerationStoreFiles.WEB_EVIDENCE)).close()
            val auxiliary = replaceProbe(GenerationStoreFiles.AUXILIARY)
            ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore(auxiliary).close()
            ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
                .openQuarantinedStagedReceiptV4ForTrustedGeneration(auxiliary) { true }.close()
    }

    internal fun exportCanonicalW06RecoveryFixture(out: Path) {
        val rig = archiveReadyRig("w06-native-archive")
        val copy = recoverW06PhysicalCopy(rig, out)
        val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
        driver.open(copy.mainOnly.toUri().toString() + "?mode=ro&immutable=1",
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_URI or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
            db.prepare("SELECT count(*) FROM execution_receipt").use { row ->
                check(row.step() && row.getLong(0) == 0L && !row.step())
            }
        }
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            val file = copy.replay.resolve(name)
            driver.open(file.toString(), androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
                db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { status ->
                    check(status.step() && status.getLong(0) == 0L && !status.step())
                }
                Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, true))
            }
            check(listOf("-wal", "-shm", "-journal").all { Files.notExists(file.resolveSibling(name + it), NOFOLLOW_LINKS) })
        }
        assertEquals(copy.originals, hardenP1OriginalSha256(rig.image.root))
        assertEquals(copy.predecessor, hardenP1OriginalSha256(rig.f.root))
        Files.write(out.resolve("source.txt"), listOf(rig.selected.generationId.value, rig.selected.sequence.toString()))
    }


    internal fun exportCanonicalW07ReturnFixture(out: Path) {
        val rig = archiveReadyRig("w07-authenticated-return-source")
        val f = w07CashFixture("w07-authenticated-return-source", cashback = true, rig = rig)
        f.offer = f.offer.copy(accrualWindow = Sql16DevW07PaidTerms.BenefitWindow("w07-integrated-campaign", 110L, 1000L))
        val review = commitW07AfterSaleCash(f)
        check(review.state == ConversationPlanReviewState.COMMITTED && review.receipt != null)
        verifyW07Cash(f, 1L)
        val before = hardenP1OriginalSha256(rig.image.root)
        val predecessor = hardenP1OriginalSha256(rig.f.root)
        val exported = Files.createDirectory(out.resolve("five-stores"))
        val gate = SingleProcessMaterialWriteGate()
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { root ->
            root.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { witness ->
                val dir = witness.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence).parent
                for (name in GenerationStoreFiles.WORKSPACE_V2) {
                    val src = dir.resolve(name)
                    check(Files.isRegularFile(src, NOFOLLOW_LINKS))
                    check(!Files.exists(dir.resolve(name + "-journal"), NOFOLLOW_LINKS))
                    Files.copy(src, exported.resolve(name), NOFOLLOW_LINKS)
                    for (suffix in listOf("-wal", "-shm")) {
                        val side = dir.resolve(name + suffix)
                        if (Files.exists(side, NOFOLLOW_LINKS)) {
                            check(Files.isRegularFile(side, NOFOLLOW_LINKS))
                            Files.copy(side, exported.resolve(name + suffix), NOFOLLOW_LINKS)
                        }
                    }
                }
            }
        }
        val driver = androidx.sqlite.driver.bundled.BundledSQLiteDriver()
        for (name in GenerationStoreFiles.WORKSPACE_V2) {
            val copy = exported.resolve(name)
            driver.open(copy.toString(), androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE or
                androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
                db.prepare("PRAGMA wal_checkpoint(TRUNCATE)").use { status ->
                    check(status.step() && status.getLong(0) == 0L && !status.step())
                }
                Sql16DevOfflineStageValidation.requireHealthyDatabase(db, Sql16DevOfflineStageValidation.expectedVersion(name, true))
            }
            check(listOf("-wal", "-shm", "-journal").none { Files.exists(exported.resolve(name + it), NOFOLLOW_LINKS) })
        }
        check(before == hardenP1OriginalSha256(rig.image.root) && predecessor == hardenP1OriginalSha256(rig.f.root))
        Files.write(out.resolve("source.txt"), listOf(rig.selected.generationId.value, rig.selected.sequence.toString()))
    }

    @Test fun w06CrashBeforeCommitLeavesNoEffectsAndNeverReplaysApplying() {
        val rig = w06HostRig("w06-crash-before")
        val originals = hardenP1OriginalSha256(rig.f.root)
        w06CrashChild(rig, before = true)
        val applying = w06CrashReview(rig)
        assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.reconcile(applying.context()))
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.apply(applying.context(), w06Command(rig)))
        }
        assertEquals(applying, w06CrashReview(rig))
        verifyW06Rows(rig, 0L)
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun w06CrashRecoveryRejectsAChangedDurableSealWithoutApplyingAgain() {
        val rig = w06HostRig("w06-crash-tamper")
        w06CrashChild(rig, before = false)
        val applying = w06CrashReview(rig)
        val gate = SingleProcessMaterialWriteGate()
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(rig.image.root, gate, { true }).use { owner ->
            owner.withPinnedW06RealityWitnessDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) { proof ->
                val file = proof.requireRealityFile(gate, rig.selected.generationId.value, rig.selected.sequence)
                // Intentional corruption of this disposable test fixture only.
                androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
                    db.execSQL("UPDATE finance_entry SET provenance_label='w06:v2:forged' WHERE account_id='w06-cash'")
                }
            }
        }
        withW06Host(rig, w06Household(), w06Admin(true)) { host ->
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.reconcile(applying.context()))
            assertEquals(ReviewedConversationApplyResult.Denied("w06_current_terms_mismatch"), host.apply(applying.context(), w06Command(rig)))
        }
        assertEquals(applying, w06CrashReview(rig))
        verifyW06Rows(rig, 1L)
    }

    private fun recipeImage(label: String, seed: (Path) -> Unit,
        planningDemo: Boolean = false, reviewEnrollment: Boolean = false, productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false,
        productDashboardEnrollment: Boolean = false,
        productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false,
        productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false,
    ): Pair<Fixture, Sql16DevBootstrapImage.Result> {
        val f = g3NativeFixture(planningDemo, reviewEnrollment, productObjectiveEnrollment, productFinanceEnrollment, productFinanceWriteEnrollment, productAccountEnrollment, productExpenseEnrollment, productIncomeEnrollment, productMatterEnrollment, productMatterWriteEnrollment, productObjectiveWriteEnrollment, productObligationEnrollment, productTransferEnrollment, productDashboardEnrollment, productKitchenEnrollment, productKitchenMenuEnrollment, productSmartCompraEnrollment, productCommerceEnrollment)
        val target = g3Generation(f, f.ticket.target)
        val workspace = target.resolve(GenerationStoreFiles.WORKSPACE)
        Files.delete(workspace) // fixture probe only, before authentication
        ar.com.faro.v5.workspace.ConversationWorkspaceStore(workspace.toString()).use {
            if (!productFinanceWriteEnrollment && !productAccountEnrollment && !productExpenseEnrollment && !productIncomeEnrollment && !productTransferEnrollment && !productMatterWriteEnrollment && !productObjectiveWriteEnrollment) check(recipeSynchronous { it.createAndSelect(if (productSmartCompraEnrollment) ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_CHAT) else if (productKitchenMenuEnrollment) ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT) else RECIPE_CHAT, 1L, IdempotencyKey("recipe-fixture-chat")) }
                is ConversationSelectionResult.Saved)
        }
        seed(target.resolve(GenerationStoreFiles.REALITY))
        g3BindOriginalBytes(f)
        seedP2Descriptors(f)
        val parent = Files.createDirectory(sandbox.resolve(label))
        val image = owner(f).use { it.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent) }
        return f to image
    }

    @Test fun w10ObjectiveReceiptSurvivesInterruptedAcknowledgement() {
        val (f, pristine) = recipeImage("w10-objective-recovery", {}, reviewEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-w10-synthetic-review-v1"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root, it, expected) }
        val rig = RecipeRig(f, image, pointer, pin)
        val form = ObjectiveReviewedEdit(ObjectiveId.of("w10-objective-fixed-dev"), ObjectiveTitle.of("Objetivo sintético W10"),
            ObjectiveDetail.of("Recibo SQL16 DEV"))
        fun grant(epoch: Long, read: Boolean, recover: Boolean, principal: String = "w10-objective-owner-recovery",
            currentEpoch: Long = epoch) =
            Sql16DevObjectiveCreateGrant(principal, epoch, { currentEpoch }, { true }, RECIPE_CHAT, form,
                receiptOnly = read, reconciliationOnly = recover)
        fun <T> session(grant: Sql16DevObjectiveCreateGrant, block: (Sql16DevObjectiveCreateHost) -> T): T =
            p2CutoverOwner(image).use { it.withPinnedObjectiveCreateDevOnly(expected.seal, expected.operation, pointer, pin, grant, block) }
        fun objectiveCount(): Long = androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db -> db.prepare("SELECT count(*) FROM objective_record").use { check(it.step()); it.getLong(0) } }

        assertEquals(0L, objectiveCount())
        val interrupted = assertThrows(IllegalStateException::class.java) {
            p2CutoverOwner(image).use { owner ->
                owner.withPinnedObjectiveCreateFixture(expected.seal, expected.operation, pointer, pin, grant(1L, false, false),
                    { error("interrupted after genuine SQLite COMMIT") }) { host ->
                    val review = checkNotNull(recipeSynchronous { host.submit("w10-recover-objective", 1_760_000_000_000L) })
                    val approved = checkNotNull(recipeSynchronous { host.approve(review.context()) })
                    host.apply(approved.context())
                }
            }
        }
        assertEquals("interrupted after genuine SQLite COMMIT", interrupted.message)
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(1L, objectiveCount())
        session(grant(2L, true, false)) { host ->
            assertNull(recipeSynchronous { host.observe() })
            assertTrue(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertTrue(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Denied)
        }
        session(grant(3L, true, true, principal = "w10-other-objective-owner")) { host ->
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertFalse(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Committed)
        }
        assertThrows(IllegalStateException::class.java) {
            session(grant(4L, true, true, currentEpoch = 5L)) { recipeSynchronous { it.reconcileReceipt() } }
        }
        val recovered = session(grant(5L, true, true)) { host ->
            val first = recipeSynchronous { host.reconcileReceipt() } as ReviewedConversationApplyResult.Committed
            assertEquals(first.receipt, recipeSynchronous { host.observe() }?.receipt)
            assertEquals(first, recipeSynchronous { host.reconcileReceipt() })
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            first
        }
        session(grant(6L, true, false)) { host ->
            assertEquals(recovered.receipt, recipeSynchronous { host.observe() }?.receipt)
            assertNull(recipeSynchronous { host.submit("not-a-write-capability", 1_760_000_000_001L) })
        }
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(1L, objectiveCount())
    }

    @Test fun w10MatterReceiptSurvivesInterruptedAcknowledgement() {
        val (f, pristine) = recipeImage("w10-matter-recovery", {}, reviewEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-w10-synthetic-review-v1"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root, it, expected) }
        val rig = RecipeRig(f, image, pointer, pin)
        val target = MatterId.of("w10-matter-fixed-dev")
        val form = MatterReviewForm(MatterTitle.of("Asunto sintético W10"), MatterDetail.of("Recibo SQL16 DEV"))
        fun grant(epoch: Long, read: Boolean, recover: Boolean, principal: String = "w10-matter-owner-recovery",
            currentEpoch: Long = epoch) =
            Sql16DevMatterCreateGrant(principal, epoch, { currentEpoch }, { true }, RECIPE_CHAT, target, form,
                receiptOnly = read, reconciliationOnly = recover)
        fun <T> session(grant: Sql16DevMatterCreateGrant, block: (Sql16DevMatterCreateHost) -> T): T =
            p2CutoverOwner(image).use { it.withPinnedMatterCreateDevOnly(expected.seal, expected.operation, pointer, pin, grant, block) }
        fun matterCount(): Long = androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db -> db.prepare("SELECT count(*) FROM matter_record").use { check(it.step()); it.getLong(0) } }

        assertEquals(0L, matterCount())
        val interrupted = assertThrows(IllegalStateException::class.java) {
            p2CutoverOwner(image).use { owner ->
                owner.withPinnedMatterCreateFixture(expected.seal, expected.operation, pointer, pin, grant(1L, false, false),
                    { error("interrupted after genuine SQLite COMMIT") }) { host ->
                    val review = checkNotNull(recipeSynchronous { host.submit("w10-recover-matter", 1_760_000_000_000L) })
                    val approved = checkNotNull(recipeSynchronous { host.approve(review.context()) })
                    host.apply(approved.context())
                }
            }
        }
        assertEquals("interrupted after genuine SQLite COMMIT", interrupted.message)
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(1L, matterCount())
        session(grant(2L, true, false)) { host ->
            assertNull(recipeSynchronous { host.observe() })
            assertTrue(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertTrue(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Denied)
        }
        session(grant(3L, true, true, principal = "w10-other-matter-owner")) { host ->
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertFalse(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Committed)
        }
        assertThrows(IllegalStateException::class.java) {
            session(grant(4L, true, true, currentEpoch = 5L)) { recipeSynchronous { it.reconcileReceipt() } }
        }
        val recovered = session(grant(5L, true, true)) { host ->
            val first = recipeSynchronous { host.reconcileReceipt() } as ReviewedConversationApplyResult.Committed
            assertEquals(first.receipt, recipeSynchronous { host.observe() }?.receipt)
            assertEquals(first, recipeSynchronous { host.reconcileReceipt() })
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            first
        }
        session(grant(6L, true, false)) { host ->
            assertEquals(recovered.receipt, recipeSynchronous { host.observe() }?.receipt)
            assertNull(recipeSynchronous { host.submit("not-a-write-capability", 1_760_000_000_001L) })
        }
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(1L, matterCount())
    }


    @Test fun w10FinanceBudgetRecoversSameNonMonetaryCommitOnPinnedSql16() {
        val (f, pristine) = recipeImage("w10-finance-budget-recovery", {}, reviewEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-w10-synthetic-review-v1"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root, it, expected) }
        val rig = RecipeRig(f, image, pointer, pin)
        val whenRecorded = 1_760_000_000_000L
        val excludedTables = listOf(
            "finance_account", "finance_account_opening", "finance_entry", "finance_transfer", "finance_debt",
            "finance_schedule", "finance_plan_item", "finance_plan_item_payment", "household_stock_consumption_event",
            "household_kitchen_recipe_revision", "objective_record", "matter_record", "reality_outbox",
        )
        fun <T> raw(block: (androidx.sqlite.SQLiteConnection) -> T): T =
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
                rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
                androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
            ).use(block)
        fun unrelatedRows() = raw { db -> excludedTables.associateWith { table ->
            db.prepare("SELECT * FROM " + table + " ORDER BY rowid").use { st ->
                val rows = mutableListOf<List<String?>>()
                while (st.step()) rows.add((0 until st.getColumnCount()).map { if (st.isNull(it)) null else st.getText(it) })
                rows
            }
        } }
        fun budgetCount(): Long = raw { db -> db.prepare("SELECT count(*) FROM finance_budget_limit").use {
            check(it.step()); it.getLong(0)
        } }
        fun grant(epoch: Long, read: Boolean, recover: Boolean, principal: String = "w10-finance-owner",
            currentEpoch: Long = epoch) = Sql16DevFinanceBudgetGrant(principal, epoch, { currentEpoch }, { true },
            RECIPE_CHAT, receiptOnly = read, reconciliationOnly = recover)
        fun <T> session(g: Sql16DevFinanceBudgetGrant, block: (Sql16DevFinanceBudgetHost) -> T): T =
            p2CutoverOwner(image).use { it.withPinnedFinanceBudgetDevOnly(expected.seal, expected.operation, pointer, pin, g, block) }

        val before = unrelatedRows()
        assertEquals(0L, budgetCount())
        assertThrows(IllegalStateException::class.java) {
            p2CutoverOwner(image).use { it.withPinnedFinanceBudgetDevOnly(expected.seal, expected.operation, pointer,
                "0".repeat(64), grant(1L, true, false)) { error("invalid pin reached Finance host") } }
        }.also { assertFalse(it.message == "invalid pin reached Finance host") }
        val interrupted = assertThrows(IllegalStateException::class.java) {
            p2CutoverOwner(image).use { owner ->
                owner.withPinnedFinanceBudgetFixture(expected.seal, expected.operation, pointer, pin, grant(2L, false, false),
                    { error("interrupted after real budget COMMIT") }) { host ->
                    val review = checkNotNull(recipeSynchronous { host.submit("w10-budget", whenRecorded) })
                    assertEquals(ConversationPlanReviewState.PENDING, review.state)
                    assertTrue(host.apply(review.context()) is ReviewedConversationApplyResult.Denied)
                    assertEquals(0L, budgetCount())
                    assertEquals(0L, recipeCount(rig, "apply_attempt"))
                    val approved = checkNotNull(recipeSynchronous { host.approve(review.context()) })
                    assertEquals(0L, budgetCount())
                    val wrong = approved.context().copy(planFingerprint = PlanFingerprint("different-budget-plan"))
                    assertTrue(host.apply(wrong) is ReviewedConversationApplyResult.Denied)
                    assertEquals(0L, recipeCount(rig, "apply_attempt"))
                    host.apply(approved.context())
                }
            }
        }
        assertEquals("interrupted after real budget COMMIT", interrupted.message)
        assertEquals(1L, budgetCount())
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        session(grant(3L, true, false)) { host ->
            assertNull(recipeSynchronous { host.observe() })
            assertTrue(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertTrue(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Denied)
            assertNull(recipeSynchronous { host.submit("read-only-must-not-write", whenRecorded) })
        }
        session(grant(4L, true, true, principal = "w10-other-finance-owner")) { host ->
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            assertFalse(recipeSynchronous { host.reconcileReceipt() } is ReviewedConversationApplyResult.Committed)
        }
        assertThrows(IllegalStateException::class.java) {
            session(grant(5L, true, true, currentEpoch = 6L)) { recipeSynchronous { it.reconcileReceipt() } }
        }
        val recovered = session(grant(6L, true, true)) { host ->
            val first = recipeSynchronous { host.reconcileReceipt() } as ReviewedConversationApplyResult.Committed
            val proof = checkNotNull(recipeSynchronous { host.observe() })
            assertEquals(first.receipt, proof.receipt)
            assertEquals(12345L, proof.command.limitMinor)
            assertEquals("2100-01", proof.command.key.period.toString())
            assertEquals("ARS", proof.command.key.currency.value)
            assertEquals("W10-SYNTHETIC", proof.command.key.category.value)
            assertEquals(pointer, proof.generation)
            assertEquals(first, recipeSynchronous { host.reconcileReceipt() })
            assertFalse(recipeSynchronous { host.hasUnacknowledgedReceipt() })
            first
        }
        session(grant(7L, false, false)) { host ->
            assertNull(recipeSynchronous { host.submit("cannot-overwrite-limit", whenRecorded + 1) })
            assertTrue(host.apply(recovered.review.context()) is ReviewedConversationApplyResult.Denied)
        }
        session(grant(8L, true, false)) { host ->
            assertEquals(recovered.receipt, recipeSynchronous { host.observe() }?.receipt)
        }
        assertEquals(before, unrelatedRows())
        assertEquals(1L, budgetCount())
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
    }

    internal fun exportKitchenAndroidFixture(assets: Path, observedUid: String?) {
        exportKitchenAndroidImage(assets, "faro-kitchen-fixture", principal = null) {}
        if (observedUid != null) {
            require(observedUid.matches(Regex("[1-9][0-9]{3,6}")))
            val principal = CanonicalHashBuilder.domain("w05.stock.panel.principal")
                .string("package", "ar.com.faro.alpha.v2coredev").string("uid", observedUid).sha256Hex()
            exportKitchenAndroidImage(assets, "faro-kitchen-prep-fixture", principal) {
                seedBatchStockForDevFixture(it, principal)
            }
        }
    }

    internal fun exportW09RadarAndroidFixture(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-w09-owner-batch-fixture", principal = null,
    ) { seedW09OwnerBatchFixture(it, includeFinance = true) }

    internal fun exportW09SyntheticDevEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-w09-synthetic-dev-enrollment", principal = null, syntheticEnrollment = true,
    ) { seedW09OwnerBatchFixture(it, includeFinance = true) }

    internal fun exportProductObjectiveSyntheticEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-objective-enrollment", principal = null, productObjectiveEnrollment = true,
    ) {}

    internal fun exportProductMatterEnrollment(assets: Path, anchor: java.time.LocalDate? = null) {
        check(d01MatterAnchor == null)
        d01MatterAnchor = anchor
        try {
            exportKitchenAndroidImage(
                assets, "faro-product-matter-enrollment", principal = null, productMatterEnrollment = true,
            ) {}
        } finally {
            d01MatterAnchor = null
        }
    }

    internal fun exportProductObligationEnrollment(assets: Path) {
        val allocation = obligationAllocation(java.time.YearMonth.now(java.time.ZoneOffset.UTC))
        val stem = "faro-product-obligation-enrollment"
        exportKitchenAndroidImage(assets, stem, principal = null, productObligationEnrollment = true) {
            seedProductObligations(it, allocation)
        }
        Files.writeString(assets.resolve("$stem.properties"),
            "anchor=${allocation.anchor}\nassigned_account=${allocation.accountId}\n" +
                "assigned_currency=${allocation.currency}\ncurrent_item=${allocation.currentItem}\nfuture_item=${allocation.futureItem}\n",
            java.nio.file.StandardOpenOption.APPEND)
    }

    private fun obligationAllocation(anchor: java.time.YearMonth): Sql16DevSyntheticEnrollment.ProductObligationAllocation {
        val constants = Sql16DevSyntheticEnrollment
        return Sql16DevSyntheticEnrollment.ProductObligationAllocation(anchor, Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS.id,
            Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS.currency, constants.PRODUCT_OBLIGATION_CURRENT,
            constants.PRODUCT_OBLIGATION_FUTURE)
    }

    private fun seedProductObligations(file: Path, allocation: Sql16DevSyntheticEnrollment.ProductObligationAllocation) {
        seedProductFinanceSnapshot(file)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            fun seed(id: String, period: java.time.YearMonth, minor: Long) {
                db.execSQL("INSERT INTO finance_plan_item VALUES " +
                    "('$id',NULL,NULL,NULL,'$period',1,'${period.atDay(1)}','ARS',$minor,'PLANNED',0)")
            }
            seed(allocation.currentItem, allocation.anchor, 1234L)
            seed(allocation.futureItem, allocation.anchor.plusMonths(36L), 2345L)
            seed("p0a-unassigned-ars", allocation.anchor, 9999L)
        }
    }

    @Test fun productObligationExactAccountPeriodAndFixtureIntegrity() {
        val allocation = obligationAllocation(java.time.YearMonth.of(2028, 2))
        val (f, pristine) = recipeImage("p0a-obligation-owner", { seedProductObligations(it, allocation) },
            productObligationEnrollment = true)
        val spec = Sql16DevSyntheticEnrollment
        val root = Files.move(pristine.root, pristine.root.resolveSibling(spec.PRODUCT_OBLIGATION_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { spec.enrollFresh(root, it, expected) }
        val file = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
            .resolve(GenerationStoreFiles.REALITY)
        val bytes = Files.readAllBytes(file)
        val now = allocation.anchor.atDay(2).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val original = hardenP1OriginalSha256(f.root)
        p2CutoverOwner(image).use { owner ->
            fun read(
                account: Sql16DevSyntheticEnrollment.ProductFinanceAccount = Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS,
                window: Sql16DevSyntheticEnrollment.ProductFinanceWindow = Sql16DevSyntheticEnrollment.ProductFinanceWindow.CURRENT,
                exact: String? = null, actual: Sql16DevSyntheticEnrollment.Expected = expected,
                approved: Boolean = true,
            ) = spec.readProductObligation(root, owner, actual, pin, allocation, account, window,
                java.time.ZoneOffset.UTC, now, exact) { approved }
            val due = checkNotNull(read(exact = allocation.currentItem)?.item)
            assertEquals(1234L, due.expectedMinor)
            assertEquals(1234L, due.outstandingMinor)
            assertEquals(ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.DUE, due.state)
            val future = checkNotNull(read(window = Sql16DevSyntheticEnrollment.ProductFinanceWindow.MONTH_36,
                exact = allocation.futureItem)?.item)
            assertEquals(2345L, future.expectedMinor)
            assertEquals(allocation.anchor.plusMonths(36L), java.time.YearMonth.from(future.dueDate))
            assertEquals(ar.com.faro.v5.owner.finance.api.FinanceCommitmentState.PLANNED, future.state)
            assertNull(read(exact = "p0a-unassigned-ars"))
            assertNull(read(exact = allocation.futureItem))
            val usd = Sql16DevSyntheticEnrollment.ProductFinanceAccount.DOLLARS
            assertNull(checkNotNull(read(account = usd)).item)
            assertNull(read(account = usd, exact = allocation.currentItem))
            assertNull(read(approved = false))
            val other = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation,
                ActiveGenerationPointer(pointer.sequence + 1L, pointer.generationId), expected.seal)
            assertThrows(IllegalStateException::class.java) { read(actual = other) }
            assertTrue(bytes.contentEquals(Files.readAllBytes(file)))
            try {
                Files.write(file, bytes.copyOf().also { modified -> modified[modified.lastIndex] = (modified.last().toInt() xor 1).toByte() })
                assertThrows(IllegalStateException::class.java) { read() }
            } finally { Files.write(file, bytes) }
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    internal fun exportProductFinanceSyntheticEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-finance-enrollment", principal = null, productFinanceEnrollment = true,
    ) { seedProductFinanceSnapshot(it) }

    internal fun exportProductFinanceDashboardEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-finance-dashboard-enrollment", principal = null, productDashboardEnrollment = true,
    ) { seedProductFinanceDashboard(it) }

    internal fun exportProductKitchenEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-kitchen-enrollment", principal = null, productKitchenEnrollment = true,
    ) { seedProductKitchenRead(it) }

    /** Build-authored data only; no runtime business writes or owner grants. */
    internal fun exportProductSmartCompraEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-smartcompra-enrollment", principal = null, productSmartCompraEnrollment = true,
    ) {}

    internal fun exportProductKitchenMenuEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-kitchen-menu-enrollment", principal = null, productKitchenMenuEnrollment = true,
    ) { seedProductKitchenRead(it, menu = true) }

    internal fun exportProductCommerceEnrollment(assets: Path) {
        lateinit var watermark: String
        exportKitchenAndroidImage(assets, "faro-product-commerce-enrollment", principal = null,
            productCommerceEnrollment = true) { watermark = seedProductCommerce(it) }
        check(watermark.matches(Regex("[0-9a-f]{64}")))
        val output = assets.resolve("faro-product-commerce-enrollment.properties")
        val properties = java.util.Properties().apply { Files.newInputStream(output).use { load(it) } }
        properties.setProperty("commerceWatermark", watermark)
        Files.newOutputStream(output).use { properties.store(it, "Independent sealed synthetic commerce manifest") }
    }

    private fun seedProductCommerce(file: Path): String {
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("INSERT INTO household_need VALUES ('m4c-need-arroz','Arroz',2000,'UNIT','NORMAL','OPEN',1,NULL)")
            db.execSQL("INSERT INTO household_need VALUES ('m4c-need-porotos','Porotos',3000,'UNIT','NORMAL','OPEN',2,NULL)")
            db.execSQL("INSERT INTO household_need VALUES ('m4c-need-ajeno','NO MOSTRAR',1000,'UNIT','NORMAL','OPEN',3,NULL)")
            db.execSQL("UPDATE household_need_state SET revision=3 WHERE singleton_id=1")
        }
        val evidence = file.resolveSibling(GenerationStoreFiles.COMMERCIAL_EVIDENCE)
        Files.delete(evidence)
        val now = System.currentTimeMillis()
        val terms = CommercialEvidenceTypedTerms(
            localityKind = CommercialLocalityKind.KNOWN, localityCode = "AR-SF",
            validFromEpochMillis = now - 60_000L, validUntilEpochMillis = now + 7L*24*60*60*1000,
            presentationQuantityThousandths = 1000L, presentationUnit = CommercialPresentationUnit.UNIT,
            packCount = 1, paymentMethod = CommercialPaymentMethod.CASH,
            eligibility = CommercialEligibility.GENERAL, promotionKind = CommercialPromotionKind.NONE,
        )
        return CommercialEvidenceStore(evidence.toString(), clock = { now }, stagedTypedTermsV2 = true).use { store ->
            var i = 0
            fun add(product: String, merchant: String, amount: Long, currency: String = "ARS",
                supplied: CommercialEvidenceTypedTerms = terms, observed: Long = now) {
                val id = "m4c-fixture-${++i}"
                assertTrue(store.recordWithTypedTerms(
                    CommercialPriceObservation(CommercialProductKey("m4c-product-$product"),
                        CommercialMerchant(merchant), CommercialCurrencyCode(currency), amount,
                        CommercialEvidenceSourceKind.MANUAL, "manual:synthetic:$id", observed),
                    supplied, IdempotencyKey(id), PayloadFingerprint("m4c-fixture-fingerprint-$i"),
                ) is CommercialEvidenceRecordOutcome.Committed)
            }
            add("arroz", "Comercio A DEV", 100_000L)
            add("arroz", "Comercio B DEV", 120_000L)
            add("porotos", "Comercio A DEV", 150_000L)
            add("porotos", "Comercio B DEV", 140_000L)
            add("arroz", "Comercio C DEV", 130_000L)
            add("arroz", "No comparable moneda DEV", 1L, "USD")
            add("porotos", "No comparable vencido DEV", 1L, supplied=terms.copy(validFromEpochMillis=now-100_000L, validUntilEpochMillis=now-1L), observed=now-50_000L)
            add("ajeno", "NO MOSTRAR", 1L)
            store.stagedTypedPortability.snapshot().sourceWatermark
        }
    }

    @Test fun commerceM4cAuthenticComparisonAndIndependentScopes() {
        lateinit var watermark: String
        val (f, pristine) = recipeImage("m4c-compare", { watermark = seedProductCommerce(it) }, productCommerceEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation,
            ActiveGenerationPointer(32L, f.ticket.target), image.expectedSealSha256)
        p2CutoverOwner(image).use { o ->
            val pin = Sql16DevSyntheticEnrollment.enrollFresh(root, o, expected)
            var needLive = true; var productLive = true
            val n = Sql16DevSyntheticEnrollment.ReadScope("a".repeat(64), "m4c-test") { needLive }
            val p = Sql16DevSyntheticEnrollment.ReadScope("a".repeat(64), "m4c-test") { productLive }
            fun read(a: Sql16DevSyntheticEnrollment.ReadScope? = n, b: Sql16DevSyntheticEnrollment.ReadScope? = p,
                selected: List<String> = listOf("arroz", "porotos")) =
                Sql16DevSyntheticEnrollment.readProductCommerce(root, o, expected, pin, a, b, selected, System.currentTimeMillis(), watermark)
            assertNull(read(b=null)); assertNull(read(a=null)); assertNull(read(b=n)); assertNull(read(selected=listOf("ajeno")))
            val rows = checkNotNull(read())
            assertEquals(2, rows.size)
            assertEquals(1, rows.map { it.historical.sourceWatermark }.distinct().size)
            assertTrue(rows.all { line -> line.historical.history.all { it.item.observation.productKey == line.historical.productKey.value } })
            assertEquals(100_000L, rows[0].historical.groups.single { it.key.currencyCode == "ARS" }.lowestObserved?.item?.observation?.amountMinor)
            assertEquals(140_000L, rows[1].historical.groups.single { it.key.currencyCode == "ARS" }.lowestObserved?.item?.observation?.amountMinor)
            assertTrue(rows[1].historical.history.any { it.comparisonStatus.name == "OUTSIDE_VALIDITY" })
            assertNull(read(b=Sql16DevSyntheticEnrollment.ReadScope("b".repeat(64), "m4c-test") { true }))
            assertNull(read(b=Sql16DevSyntheticEnrollment.ReadScope("a".repeat(64), "foreign-epoch") { true }))
            productLive=false; assertNull(read())
            productLive=true; needLive=false; assertNull(read())
            needLive=true
            assertThrows(Exception::class.java) {
                Sql16DevSyntheticEnrollment.readProductCommerce(root, o, expected, "b".repeat(64), n, p, listOf("arroz"), System.currentTimeMillis(), watermark)
            }
            Sql16DevSyntheticEnrollment.verify(root, o, expected, pin)
        }
    }

    @Test fun commerceM4cRejectsInPlaceContentAndNeedTampering() {
        lateinit var watermark: String
        val (f, pristine) = recipeImage("m4c-rewrite", { watermark = seedProductCommerce(it) }, productCommerceEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(Sql16DevSyntheticEnrollment.PRODUCT_COMMERCE_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation,
            ActiveGenerationPointer(32L, f.ticket.target), image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root,it,expected) }
        fun read(expectedWatermark: String = watermark) = p2CutoverOwner(image).use { o ->
            val n = Sql16DevSyntheticEnrollment.ReadScope("a".repeat(64), "m4c-tamper") { true }
            val p = Sql16DevSyntheticEnrollment.ReadScope("a".repeat(64), "m4c-tamper") { true }
            Sql16DevSyntheticEnrollment.readProductCommerce(root,o,expected,pin,n,p,listOf("arroz","porotos"),
                System.currentTimeMillis(),expectedWatermark)
        }
        assertNotNull(read())
        assertNull(read("b".repeat(64)))
        val target = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(expected.pointer.generationId))
        val realityFile = target.resolve(GenerationStoreFiles.REALITY)
        val evidenceFile = target.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE)
        fun inode(file: Path) = Files.readAttributes(file,"unix:dev,ino")
        val realInode = inode(realityFile)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(realityFile.toString()).use { db ->
            db.execSQL("UPDATE household_need SET quantity_thousandths=3000 WHERE need_id='m4c-need-arroz'")
        }
        assertEquals(realInode,inode(realityFile))
        assertNull(read())
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(realityFile.toString()).use { db ->
            db.execSQL("UPDATE household_need SET quantity_thousandths=2000 WHERE need_id='m4c-need-arroz'")
        }
        assertNotNull(read())
        val evInode = inode(evidenceFile)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(evidenceFile.toString()).use { db ->
            db.execSQL("UPDATE commercial_evidence SET amount_minor=amount_minor+100 WHERE product_key='m4c-product-arroz'")
        }
        assertEquals(evInode,inode(evidenceFile))
        assertNull(read())
    }

    private fun seedProductKitchenRead(file: Path, menu: Boolean = false) {
        val principal = if (menu) Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL
            else Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_PRINCIPAL
        val prefix = if (menu) "m4b" else "m4a"
        val day = java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1).toEpochDay()
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                fun stock(id: String, item: String, bought: Int, received: Int, who: String, revision: Int) {
                    db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('$id','$item',$bought,'UNIT','$who',$revision,'MANUAL_EXPLICIT',$revision)")
                    db.execSQL("INSERT INTO household_stock_receipt VALUES ('r-$id','i-$id','$id','$item',$received,'UNIT',0,${revision+20},$revision)")
                }
                stock("$prefix-rice-lot", "arroz", 10000, 7000, principal, 1)
                stock("$prefix-beans-lot", "porotos", 5000, 3000, principal, 2)
                stock("$prefix-other-lot", "ingrediente-ajeno", 4000, 4000, "$prefix-other-principal", 3)
                db.execSQL("UPDATE household_stock_receipt_state SET revision=3")
                fun receipt(id: String) {
                    db.execSQL("INSERT INTO apply_attempt VALUES ('$id','synthetic-build-$id','COMMITTED')")
                    db.execSQL("INSERT INTO execution_receipt VALUES ('synthetic-receipt-$id','$id','synthetic-build-$id',1600000000000)")
                }
                fun recipe(id: String, who: String, title: String) {
                    receipt(id)
                    db.execSQL("INSERT INTO household_kitchen_recipe_revision(event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref) VALUES ('$id-v1','$id','$who',1,'SAVE','$title',2,'$id')")
                    db.execSQL("INSERT INTO household_kitchen_recipe_ingredient(recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref) VALUES ('$id-v1','$who','SAVE',0,'arroz','UNIT',1000,NULL)")
                    db.execSQL("INSERT INTO household_kitchen_recipe_ingredient(recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref) VALUES ('$id-v1','$who','SAVE',1,'porotos','UNIT',2000,NULL)")
                }
                recipe("$prefix-recipe", principal, "Guiso de arroz y porotos")
                recipe("$prefix-other-recipe", "$prefix-other-principal", "Receta ajena")
                for (i in 0..1) {
                    val tx = "$prefix-plan-$i"
                    receipt(tx)
                    db.execSQL("INSERT INTO household_kitchen_meal_event(event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,recipe_event_type,meal_day,servings,transaction_ref) VALUES ('$tx-v1','$tx','$principal',1,'PLAN','$prefix-recipe-v1','SAVE',${day+i},${2+2*i},'$tx')")
                }
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    private fun productMenuRig(label: String): RecipeRig {
        val (f, pristine) = recipeImage(label, { seedProductKitchenRead(it, menu = true) }, productKitchenMenuEnrollment = true)
        val spec = Sql16DevSyntheticEnrollment
        val root = Files.move(pristine.root, pristine.root.resolveSibling(spec.PRODUCT_KITCHEN_MENU_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        spec.requireProductKitchenMenuIdentity(root, expected)
        assertThrows(IllegalStateException::class.java) { spec.requireProductKitchenIdentity(root, expected) }
        val pin = p2CutoverOwner(image).use { spec.enrollFresh(root, it, expected) }
        return RecipeRig(f, image, pointer, pin)
    }
    private fun <T> RecipeRig.menu(admission: Sql16DevRecipeMenuAdmission, action: (Sql16DevRecipeMenuOperator) -> T): T =
        p2CutoverOwner(image).use { owner ->
            val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, selected, image.expectedSealSha256)
            Sql16DevSyntheticEnrollment.requireProductKitchenMenuIdentity(image.root, expected)
            Sql16DevSyntheticEnrollment.verify(image.root, owner, expected, pin)
            action(owner.bindRecipeMenuOperatorDevOnly(expected.operation, selected, expected.seal, pin, admission))
        }

    private fun productMenuAdmission(target: Sql16DevMenuTarget, epoch: Long = 20L, live: () -> Boolean = { true },
        receiptOnly: Boolean = false, principal: String = Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL,
        chat: ConversationId = ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT)) =
        Sql16DevRecipeMenuAdmission(chat, principal, epoch, live, receiptOnly = receiptOnly,
            allowReconciliation = receiptOnly, menuTarget = target)

    private fun productMenuRecipe(revision: Long = 0L, title: String = "Receta DEV nueva") =
        HouseholdRecipe(HouseholdRecipeId("m4b-new"), title, 2,
            listOf(HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("arroz"),
                HouseholdNeedQuantity(1000, HouseholdNeedUnit.UNIT))), revision)

    @Test fun productKitchenMenuFiveActionsAndFreshReceiptOnlyAdmission() {
        val rig = productMenuRig("product-menu-five")
        val original = hardenP1OriginalSha256(rig.f.root)
        val before = recipeCount(rig, "execution_receipt")
        fun commit(id: OperationId, ref: String, intent: Sql16DevRecipeMenuIntent, count: Long): Sql16DevMenuReceiptKey {
            val target = Sql16DevMenuTarget(id, ref)
            val grant = productMenuAdmission(target)
            val pending = checkNotNull(rig.menu(grant) { it.review(intent, "m4b-action-$count") })
            assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.menu(grant) { it.confirm(pending) })
            assertEquals(before + count, recipeCount(rig, "execution_receipt"))
            val approved = checkNotNull(rig.menu(grant) { it.approve(pending) })
            assertEquals(before + count, recipeCount(rig, "execution_receipt"))
            val result = rig.menu(grant) { it.confirm(approved) }
            assertTrue(result is Sql16DevRecipeMenuOutcome.Committed)
            val receiptOnly = productMenuAdmission(target, 21L, receiptOnly = true)
            val key = approved.receiptKey()
            assertEquals(result, rig.menu(receiptOnly) { it.checkMenuReceipt(key) })
            assertNull(rig.menu(receiptOnly) { it.review(intent, "must-not-review") })
            assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.menu(receiptOnly) { it.confirm(approved) })
            assertEquals(before + count + 1, recipeCount(rig, "execution_receipt"))
            return key
        }
        val save = HouseholdRecipeSaveReview.OPERATION
        commit(save, "m4b-new", Sql16DevRecipeMenuIntent.Save(productMenuRecipe()), 0)
        commit(save, "m4b-new", Sql16DevRecipeMenuIntent.Save(productMenuRecipe(1L, "Receta DEV editada")), 1)
        val plan = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.PLAN_MEAL, "m4b-meal-new", 0L,
            HouseholdRecipeId("m4b-new"), 2L, java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(2).toEpochDay(), 2)
        commit(plan.action.operationId, plan.ref, Sql16DevRecipeMenuIntent.Change(plan), 2)
        val cancel = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL, plan.ref, 1L)
        commit(cancel.action.operationId, cancel.ref, Sql16DevRecipeMenuIntent.Change(cancel), 3)
        val delete = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.DELETE_RECIPE, "m4b-new", 2L)
        commit(delete.action.operationId, delete.ref, Sql16DevRecipeMenuIntent.Change(delete), 4)
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun productKitchenMenuRejectsWrongTargetChatPrincipalStaleAndRevokedDraft() {
        val rig = productMenuRig("product-menu-negative")
        val target = Sql16DevMenuTarget(HouseholdRecipeSaveReview.OPERATION, "m4b-new")
        val intent = Sql16DevRecipeMenuIntent.Save(productMenuRecipe())
        val before = recipeCount(rig, "execution_receipt")
        val unrelated = recipeRig("m4b-wrong-root")
        p2CutoverOwner(unrelated.image).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.bindRecipeMenuOperatorDevOnly(unrelated.f.ticket.operation, unrelated.selected,
                    unrelated.image.expectedSealSha256, unrelated.pin, productMenuAdmission(target))
            }
        }
        val alive = java.util.concurrent.atomic.AtomicBoolean(true)
        val grant = productMenuAdmission(target, live = alive::get)
        val pending = checkNotNull(rig.menu(grant) { it.review(intent, "m4b-revoked") })
        val approved = checkNotNull(rig.menu(grant) { it.approve(pending) })
        alive.set(false)
        assertThrows(IllegalStateException::class.java) { rig.menu(grant) { it.confirm(approved) } }
        val wrong = productMenuAdmission(target.copy(ref = "wrong"))
        assertNull(rig.menu(wrong) { it.review(intent, "wrong-target") })
        assertThrows(IllegalStateException::class.java) {
            rig.menu(productMenuAdmission(target, chat = ConversationId("wrong-chat"))) { it.review(intent, "wrong-chat") }
        }
        val foreignTarget = Sql16DevMenuTarget(HouseholdRecipeSaveReview.OPERATION, "m4b-other-recipe")
        val foreign = HouseholdRecipe(HouseholdRecipeId(foreignTarget.ref), "Ajena", 1,
            productMenuRecipe().ingredients, 1L)
        assertNull(rig.menu(productMenuAdmission(foreignTarget)) {
            it.review(Sql16DevRecipeMenuIntent.Save(foreign), "foreign")
        })
        val fresh = productMenuAdmission(target, 25L)
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.menu(fresh) { it.confirm(approved) })
        assertNull(rig.menu(fresh) { it.review(Sql16DevRecipeMenuIntent.Save(productMenuRecipe(99L)), "stale") })
        assertEquals(before, recipeCount(rig, "execution_receipt"))
    }

    @Test fun productKitchenMenuRecoveryNeverStartsAnApprovedUnconfirmedPlan() {
        val rig = productMenuRig("product-menu-no-replay")
        val target = Sql16DevMenuTarget(HouseholdRecipeSaveReview.OPERATION, "m4b-new")
        val grant = productMenuAdmission(target)
        val pending = checkNotNull(rig.menu(grant) { it.review(Sql16DevRecipeMenuIntent.Save(productMenuRecipe()), "no-replay") })
        val approved = checkNotNull(rig.menu(grant) { it.approve(pending) })
        val before = recipeCount(rig, "apply_attempt")
        val key = approved.receiptKey()
        val recovery = productMenuAdmission(target, 30L, receiptOnly = true)
        assertEquals(Sql16DevRecipeMenuOutcome.CheckRequired, rig.menu(recovery) { it.checkMenuReceipt(key) })
        val foreign = productMenuAdmission(target, 31L, receiptOnly = true, principal = "other")
        assertThrows(IllegalStateException::class.java) { rig.menu(foreign) { it.checkMenuReceipt(key) } }
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.menu(recovery) {
            it.checkMenuReceipt(key.copy(target = target.copy(ref = "other")))
        })
        assertEquals(before, recipeCount(rig, "apply_attempt"))
    }

    @Test fun productKitchenMenuRecoveryAfterRealityCommitAcknowledgementFailure() {
        val rig = productMenuRig("product-menu-recover")
        val spec = Sql16DevSyntheticEnrollment
        val target = Sql16DevMenuTarget(HouseholdRecipeSaveReview.OPERATION, "m4b-new")
        val grant = productMenuAdmission(target)
        val pending = checkNotNull(rig.menu(grant) { it.review(Sql16DevRecipeMenuIntent.Save(productMenuRecipe()), "recovery") })
        val approved = checkNotNull(rig.menu(grant) { it.approve(pending) })
        val before = recipeCount(rig, "execution_receipt")
        val actor = Sql16DevRecipeActor(spec.PRODUCT_KITCHEN_MENU_PRINCIPAL, 20L, { 20L }, { true },
            { it.value == "m4b-new" })
        runCatching {
            p2CutoverOwner(rig.image).use { owner ->
                owner.withPinnedRecipeSaveDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, actor,
                    afterRealityCommitFixture = { error("fixture acknowledgement interrupted") }) {
                    it.apply(approved.snapshot.context())
                }
            }
        }
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
        val receiptOnly = productMenuAdmission(target, 40L, receiptOnly = true)
        val result = rig.menu(receiptOnly) { it.checkMenuReceipt(approved.receiptKey()) }
        assertTrue(result is Sql16DevRecipeMenuOutcome.Committed)
        assertEquals(result, rig.menu(receiptOnly) { it.checkMenuReceipt(approved.receiptKey()) })
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
    }

    private fun <T> RecipeRig.prep(admission: Sql16DevKitchenPrepAdmission, action: (Sql16DevKitchenPreparationOperator) -> T): T =
        p2CutoverOwner(image).use { owner ->
            val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, selected, image.expectedSealSha256)
            Sql16DevSyntheticEnrollment.verify(image.root, owner, expected, pin)
            action(owner.bindKitchenPreparationDevOnly(expected.operation, selected, expected.seal, pin, admission))
        }

    private fun productPrepAdmission(target: Sql16DevPrepTarget, epoch: Long = 20L, readOnly: Boolean = false,
        live: () -> Boolean = { true }, undo: Boolean = false) = Sql16DevKitchenPrepAdmission(
        ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT),
        Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL, epoch, live,
        productTarget = target, receiptOnly = readOnly, mayUndoPreparation = { undo })

    private fun RecipeRig.prepTarget(meal: Int = 0): Sql16DevPrepTarget = p2CutoverOwner(image).use { owner ->
        owner.withPinnedKitchenPlanningReadDevOnly(f.ticket.operation, selected, image.expectedSealSha256, pin, { true }) { rows ->
            val purchases = rows.stock.historical.historical.historical
            val ledger = maxOf(purchases.receipts.revision, purchases.purchases.maxOfOrNull { it.revision } ?: 0L,
                rows.stock.consumptions.maxOfOrNull { it.revision } ?: 0L,
                rows.stock.historical.reservations.maxOfOrNull { it.revision } ?: 0L,
                rows.stock.historical.historical.compensations.maxOfOrNull { it.revision } ?: 0L)
            Sql16DevPrepTarget(HouseholdKitchenPreparationReview.OPERATION, "m4b-recipe", "m4b-plan-$meal", 1, 1, ledger)
        }
    }

    private fun RecipeRig.productPrepIntent(t: Sql16DevPrepTarget, servings: Int = 2, epoch: Long = 20,
        riceLot: String = "m4b-rice-lot", beansLot: String = "m4b-beans-lot") = HouseholdKitchenPreparationReview(
        Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL, Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT,
        HouseholdReviewGeneration(selected.generationId.value, selected.sequence), epoch,
        HouseholdRecipeId(t.recipe), checkNotNull(t.recipeRevision), servings, t.selection, t.mealRevision, checkNotNull(t.ledgerRevision),
        listOf(HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("arroz"), HouseholdNeedQuantity(servings * 500L, HouseholdNeedUnit.UNIT),
            HouseholdRecipeSourceRef(riceLot)),
            HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("porotos"), HouseholdNeedQuantity(servings * 1000L, HouseholdNeedUnit.UNIT),
                HouseholdRecipeSourceRef(beansLot))))

    @Test fun productKitchenPreparationExactTwoLotsAndIndependentUndoReceipt() {
        val rig = productMenuRig("m4b2-two-lots")
        val original = hardenP1OriginalSha256(rig.f.root)
        val target = rig.prepTarget()
        val grant = productPrepAdmission(target)
        val before = recipeCount(rig, "execution_receipt")
        val pending = checkNotNull(rig.prep(grant) { it.review(rig.productPrepIntent(target), "prep-two") })
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.prep(grant) { it.confirm(pending) })
        val approved = checkNotNull(rig.prep(grant) { it.approve(pending) })
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(before, recipeCount(rig, "execution_receipt"))
        val result = rig.prep(grant) { it.confirm(approved) } as Sql16DevRecipeMenuOutcome.Committed
        val read = productPrepAdmission(target, 21, readOnly = true)
        assertEquals(result, rig.prep(read) { it.checkProductReceipt(approved.receiptKey()) })
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
        assertNull(rig.prep(grant) { it.review(rig.productPrepIntent(target), "repeat-prep") })
        assertNull(rig.prep(grant) { it.reviewUndo(result.receipt, target.recipe, "not-undo") })
        val undoTarget = Sql16DevPrepTarget(HouseholdKitchenUndoReview.OPERATION, target.recipe, result.receipt)
        val denied = productPrepAdmission(undoTarget, 22)
        assertNull(rig.prep(denied) { it.reviewUndo(result.receipt, target.recipe, "no-grant") })
        val undoGrant = productPrepAdmission(undoTarget, 23, undo = true)
        assertNull(rig.prep(undoGrant) { it.reviewUndo("m4b-recipe", target.recipe, "not-origin") })
        val undo = checkNotNull(rig.prep(undoGrant) { it.reviewUndo(result.receipt, target.recipe, "undo-two") })
        val undoApproved = checkNotNull(rig.prep(undoGrant) { it.approve(undo) })
        val returned = rig.prep(undoGrant) { it.confirm(undoApproved) } as Sql16DevRecipeMenuOutcome.Committed
        val undoRead = productPrepAdmission(undoTarget, 24, readOnly = true, undo = true)
        assertEquals(returned, rig.prep(undoRead) { it.checkProductReceipt(undoApproved.receiptKey()) })
        assertNull(rig.prep(undoGrant) { it.reviewUndo(result.receipt, target.recipe, "duplicate-undo") })
        val rows = p2CutoverOwner(rig.image).use { owner ->
            owner.withPinnedKitchenPlanningReadDevOnly(rig.f.ticket.operation, rig.selected,
                rig.image.expectedSealSha256, rig.pin, { true }) { it }
        }
        val returns = rows.stock.consumptions.filter { it.type == RealityHousehold15ConsumptionType.CONSUME_UNDO }
        assertEquals(setOf("m4b-rice-lot", "m4b-beans-lot"), returns.map { it.sourceRef }.toSet())
        assertEquals(2, returns.size)
        assertEquals(before + 2, recipeCount(rig, "execution_receipt"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun productKitchenPreparationRejectsForeignShortAndStaleSelection() {
        val rig = productMenuRig("m4b2-deny")
        val target = rig.prepTarget()
        val grant = productPrepAdmission(target)
        assertNull(rig.prep(grant) { it.review(rig.productPrepIntent(target, riceLot = "m4b-other-lot"), "foreign") })
        val shortTarget = rig.prepTarget(1)
        assertNull(rig.prep(productPrepAdmission(shortTarget)) {
            it.review(rig.productPrepIntent(shortTarget, servings = 4), "short")
        })
        for (stale in listOf(target.copy(recipeRevision = 99), target.copy(mealRevision = 99),
            target.copy(ledgerRevision = checkNotNull(target.ledgerRevision) + 1))) {
            assertNull(rig.prep(productPrepAdmission(stale)) { it.review(rig.productPrepIntent(stale), "stale") })
        }
        assertNull(rig.prep(grant) { it.review(rig.productPrepIntent(shortTarget, servings = 4), "wrong-meal") })
        val cancel = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL, target.selection, 1L)
        val menuGrant = productMenuAdmission(Sql16DevMenuTarget(cancel.action.operationId, cancel.ref))
        val menuPending = checkNotNull(rig.menu(menuGrant) { it.review(Sql16DevRecipeMenuIntent.Change(cancel), "cancel-before-prep") })
        val menuApproved = checkNotNull(rig.menu(menuGrant) { it.approve(menuPending) })
        assertTrue(rig.menu(menuGrant) { it.confirm(menuApproved) } is Sql16DevRecipeMenuOutcome.Committed)
        assertNull(rig.prep(grant) { it.review(rig.productPrepIntent(target), "cancelled") })
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
    }

    @Test fun productKitchenPreparationReceiptOnlyNeverAppliesUnconfirmedOrRevokedReview() {
        val rig = productMenuRig("m4b2-no-replay")
        val target = rig.prepTarget()
        val life = java.util.concurrent.atomic.AtomicBoolean(true)
        val grant = productPrepAdmission(target, live = life::get)
        val intent = rig.productPrepIntent(target)
        val pending = checkNotNull(rig.prep(grant) { it.review(intent, "no-replay") })
        val approved = checkNotNull(rig.prep(grant) { it.approve(pending) })
        life.set(false)
        val read = productPrepAdmission(target, 21, readOnly = true)
        val before = recipeCount(rig, "apply_attempt")
        assertEquals(Sql16DevRecipeMenuOutcome.CheckRequired, rig.prep(read) { it.checkProductReceipt(approved.receiptKey()) })
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.prep(read) { it.confirm(approved) })
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.prep(read) {
            it.checkProductReceipt(approved.receiptKey().copy(target = target.copy(selection = "m4b-plan-1")))
        })
        assertNull(rig.prep(read) { it.review(intent, "no-new") })
        assertEquals(before, recipeCount(rig, "apply_attempt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
    }

    @Test fun productKitchenPreparationRecoversAfterCommittedAcknowledgementFailure() {
        val rig = productMenuRig("m4b2-recovery")
        val target = rig.prepTarget()
        val grant = productPrepAdmission(target)
        val draft = checkNotNull(rig.prep(grant) { it.review(rig.productPrepIntent(target), "prep-recovery") })
        val approved = checkNotNull(rig.prep(grant) { it.approve(draft) })
        val before = recipeCount(rig, "execution_receipt")
        val actor = Sql16DevRecipeActor(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL,
            20L, { 20L }, { true }, { false }, { op, ref -> op == target.operation && ref == target.recipe })
        runCatching {
            p2CutoverOwner(rig.image).use { owner ->
                owner.withPinnedRecipeSaveDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, actor,
                    afterRealityCommitFixture = { error("fixture acknowledgement interrupted") }) {
                    it.apply(approved.snapshot.context())
                }
            }
        }
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
        val read = productPrepAdmission(target, 21, readOnly = true)
        val recovered = rig.prep(read) { it.checkProductReceipt(approved.receiptKey()) }
        assertTrue(recovered is Sql16DevRecipeMenuOutcome.Committed)
        assertEquals(recovered, rig.prep(read) { it.checkProductReceipt(approved.receiptKey()) })
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
    }

    private fun <T> RecipeRig.productFood(admission: Sql16DevPreparedFoodAdmission,
        action: (Sql16DevPreparedFoodOperator) -> T): T = p2CutoverOwner(image).use { owner ->
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, selected, image.expectedSealSha256)
        Sql16DevSyntheticEnrollment.verify(image.root, owner, expected, pin)
        action(owner.bindPreparedFoodDevOnly(expected.operation, selected, expected.seal, pin, admission))
    }

    private fun foodGrant(target: Sql16DevFoodTarget, epoch: Long = 44L, recovery: Boolean = false,
        live: () -> Boolean = { true }, principal: String = Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL,
        chat: ConversationId = ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT)) =
        Sql16DevPreparedFoodAdmission(chat, principal, epoch, live, target, recovery)

    private fun RecipeRig.foodIntent(target: Sql16DevFoodTarget, epoch: Long = 44L) = HouseholdPreparedFoodReview(
        if (target.kind == Sql16DevFoodKind.MEASURE) HouseholdPreparedFoodAction.CONFIRM_LEFTOVER else HouseholdPreparedFoodAction.USE,
        Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_PRINCIPAL, Sql16DevSyntheticEnrollment.PRODUCT_KITCHEN_MENU_CHAT,
        HouseholdReviewGeneration(selected.generationId.value, selected.sequence), epoch, target.prepRef, target.prepReceipt,
        target.revision, target.unit, target.thousandths, target.lotRef)

    private fun RecipeRig.foodRows() = p2CutoverOwner(image).use { owner ->
        owner.withPinnedKitchenPlanningReadDevOnly(f.ticket.operation, selected, image.expectedSealSha256, pin, { true }) { it }
    }

    private fun RecipeRig.prepareFoodTarget(): Sql16DevFoodTarget {
        val target = prepTarget()
        val grant = productPrepAdmission(target)
        val draft = checkNotNull(prep(grant) { it.review(productPrepIntent(target), "food-prep") })
        val approved = checkNotNull(prep(grant) { it.approve(draft) })
        assertTrue(prep(grant) { it.confirm(approved) } is Sql16DevRecipeMenuOutcome.Committed)
        val row = foodRows().kitchen.preparations.single { it.type == KitchenPreparationChange.PREPARED }
        return Sql16DevFoodTarget(Sql16DevFoodKind.MEASURE, row.eventRef, row.transactionRef, 0, HouseholdNeedUnit.GRAM, 1500)
    }

    private fun RecipeRig.commitFood(target: Sql16DevFoodTarget, label: String): Pair<Sql16DevFoodReceiptKey, Sql16DevRecipeMenuOutcome.Committed> {
        val grant = foodGrant(target)
        val before = foodRows()
        val pending = checkNotNull(productFood(grant) {
            if (target.kind == Sql16DevFoodKind.UNDO) it.reviewUndo(label) else it.review(foodIntent(target), label)
        })
        assertEquals(before, foodRows())
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, productFood(grant) { it.confirm(pending) })
        // Bypass the draft object's identity guard in the test, not the host's exact authority.
        // A distinct grant with the same operation ID must not approve the sealed pending payload.
        val wrong = target.copy(thousandths = if (target.thousandths == 1) 2 else target.thousandths - 1)
        p2CutoverOwner(image).use { owner ->
            owner.withPinnedRecipeSaveDevOnly(image, f.ticket.operation, selected, pin, foodGrant(wrong).actor()) { host ->
                assertNull(recipeSynchronous { host.approve(pending.snapshot.context()) })
            }
            owner.withPinnedRecipeSaveDevOnly(image, f.ticket.operation, selected, pin,
                foodGrant(target, recovery = true).actor()) { host ->
                assertNull(recipeSynchronous { host.approve(pending.snapshot.context()) })
            }
        }
        assertEquals(before, foodRows())
        val approved = checkNotNull(productFood(grant) { it.approve(pending) })
        assertEquals(before, foodRows())
        val receipt = productFood(grant) { it.confirm(approved) } as Sql16DevRecipeMenuOutcome.Committed
        assertEquals(receipt, productFood(foodGrant(target, 45, recovery = true)) { it.checkReceipt(approved.receiptKey()) })
        assertEquals(before.stock, foodRows().stock)
        assertEquals(before.kitchen.consumptionLinks, foodRows().kitchen.consumptionLinks)
        return approved.receiptKey() to receipt
    }

    @Test fun productKitchenFoodMeasureUseUndoExactReceiptsAndNoSecondIngredientConsumption() {
        val rig = productMenuRig("product-food-exact")
        val measure = rig.prepareFoodTarget()
        val stock = rig.foodRows().stock
        val before = recipeCount(rig, "execution_receipt")
        val (_, measured) = rig.commitFood(measure, "measure")
        val lot = rig.foodRows().kitchen.preparedFood.single()
        val use = measure.copy(kind = Sql16DevFoodKind.USE, revision = 1, lotRef = lot.eventRef, thousandths = 600)
        val (_, used) = rig.commitFood(use, "use")
        val undo = use.copy(kind = Sql16DevFoodKind.UNDO, revision = 2, originReceipt = used.receipt,
            originAction = HouseholdPreparedFoodAction.USE)
        rig.commitFood(undo, "undo-use")
        assertEquals(listOf(KitchenFoodChange.CONFIRM_LEFTOVER, KitchenFoodChange.USE, KitchenFoodChange.UNDO),
            rig.foodRows().kitchen.preparedFood.sortedBy { it.revision }.map { it.type })
        assertEquals(stock, rig.foodRows().stock)
        assertEquals(before + 3, recipeCount(rig, "execution_receipt"))
        assertNull(rig.productFood(foodGrant(undo)) { it.reviewUndo("duplicate") })
        val measureUndo = measure.copy(kind = Sql16DevFoodKind.UNDO, revision = 1, originReceipt = measured.receipt,
            originAction = HouseholdPreparedFoodAction.CONFIRM_LEFTOVER)
        assertNull(rig.productFood(foodGrant(measureUndo)) { it.reviewUndo("old-measure") })
    }

    @Test fun productKitchenFoodRejectsOveruseStaleForeignAndWrongPayloadEvenWithSharedOperationId() {
        val rig = productMenuRig("product-food-deny")
        val measure = rig.prepareFoodTarget()
        val wrongOrigin = measure.copy(kind = Sql16DevFoodKind.UNDO, revision = 1,
            originReceipt = measure.prepReceipt, originAction = HouseholdPreparedFoodAction.CONFIRM_LEFTOVER)
        assertNull(rig.productFood(foodGrant(wrongOrigin)) { it.reviewUndo("wrong-preparation-origin") })
        val before = recipeCount(rig, "execution_receipt")
        val foreign = foodGrant(measure, principal = "alien")
        assertThrows(IllegalStateException::class.java) { rig.productFood(foreign) { it.review(rig.foodIntent(measure), "foreign") } }
        assertThrows(IllegalStateException::class.java) {
            rig.productFood(foodGrant(measure, chat = ConversationId("alien"))) { it.review(rig.foodIntent(measure), "wrong-chat") }
        }
        assertNull(rig.productFood(foodGrant(measure)) { it.review(rig.foodIntent(measure).copy(prepTransactionRef = "wrong"), "wrong") })
        assertThrows(IllegalArgumentException::class.java) { measure.copy(thousandths = 0) }
        assertEquals(before, recipeCount(rig, "execution_receipt"))
        val staleGrant = foodGrant(measure)
        val stalePending = checkNotNull(rig.productFood(staleGrant) { it.review(rig.foodIntent(measure), "stale-pending") })
        rig.commitFood(measure, "measure")
        assertNull(rig.productFood(staleGrant) { it.approve(stalePending) })
        val lot = rig.foodRows().kitchen.preparedFood.single()
        val use = measure.copy(kind = Sql16DevFoodKind.USE, revision = 1, lotRef = lot.eventRef, thousandths = 1000)
        for (wrong in listOf(use.copy(thousandths = 1501), use.copy(unit = HouseholdNeedUnit.LITER),
            use.copy(revision = 0), use.copy(lotRef = "alien-lot"))) {
            assertNull(rig.productFood(foodGrant(wrong)) { it.review(rig.foodIntent(wrong), "deny") })
        }
        assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
    }

    @Test fun productKitchenFoodMeasurementUndoPreservesHistoryAndBlocksPreparationUndo() {
        val rig = productMenuRig("product-food-measure-undo")
        val measure = rig.prepareFoodTarget()
        val (_, receipt) = rig.commitFood(measure, "measure")
        val undo = measure.copy(kind = Sql16DevFoodKind.UNDO, revision = 1, originReceipt = receipt.receipt,
            originAction = HouseholdPreparedFoodAction.CONFIRM_LEFTOVER)
        rig.commitFood(undo, "undo-measure")
        assertEquals(listOf(KitchenFoodChange.CONFIRM_LEFTOVER, KitchenFoodChange.UNDO),
            rig.foodRows().kitchen.preparedFood.sortedBy { it.revision }.map { it.type })
        val prepUndo = Sql16DevPrepTarget(HouseholdKitchenUndoReview.OPERATION, "m4b-recipe", measure.prepReceipt)
        assertNull(rig.prep(productPrepAdmission(prepUndo, undo = true)) { it.reviewUndo(measure.prepReceipt, "m4b-recipe", "prep-denied") })
        val lot = rig.foodRows().kitchen.preparedFood.first { it.type == KitchenFoodChange.CONFIRM_LEFTOVER }
        val use = measure.copy(kind = Sql16DevFoodKind.USE, revision = 2, lotRef = lot.eventRef)
        assertNull(rig.productFood(foodGrant(use)) { it.review(rig.foodIntent(use), "gone") })
        rig.commitFood(measure.copy(revision = 2), "measure-again")
    }

    @Test fun productKitchenFoodReceiptOnlyNeverRunsApprovedOrRevokedPlan() {
        val rig = productMenuRig("product-food-no-replay")
        val measure = rig.prepareFoodTarget()
        val live = java.util.concurrent.atomic.AtomicBoolean(true)
        val grant = foodGrant(measure, live = live::get)
        val pending = checkNotNull(rig.productFood(grant) { it.review(rig.foodIntent(measure), "no-replay") })
        val approved = checkNotNull(rig.productFood(grant) { it.approve(pending) })
        val before = recipeCount(rig, "apply_attempt")
        live.set(false)
        assertThrows(IllegalStateException::class.java) { rig.productFood(grant) { it.confirm(approved) } }
        val read = foodGrant(measure, 45, recovery = true)
        assertEquals(Sql16DevRecipeMenuOutcome.CheckRequired, rig.productFood(read) { it.checkReceipt(approved.receiptKey()) })
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.productFood(read) { it.confirm(approved) })
        assertEquals(Sql16DevRecipeMenuOutcome.Denied, rig.productFood(read) {
            it.checkReceipt(approved.receiptKey().copy(target = measure.copy(thousandths = 1)))
        })
        assertEquals(before, recipeCount(rig, "apply_attempt"))
        assertTrue(rig.foodRows().kitchen.preparedFood.isEmpty())
    }

    @Test fun productKitchenFoodRecoversMeasurementAndUndoAfterCommitAcknowledgementFailure() {
        val rig = productMenuRig("product-food-recover")
        val measure = rig.prepareFoodTarget()
        fun recover(target: Sql16DevFoodTarget, request: String): Sql16DevRecipeMenuOutcome.Committed {
            val grant = foodGrant(target)
            val pending = checkNotNull(rig.productFood(grant) {
                if (target.kind == Sql16DevFoodKind.UNDO) it.reviewUndo(request) else it.review(rig.foodIntent(target), request)
            })
            val approved = checkNotNull(rig.productFood(grant) { it.approve(pending) })
            val before = recipeCount(rig, "execution_receipt")
            runCatching {
                p2CutoverOwner(rig.image).use { owner ->
                    owner.withPinnedRecipeSaveDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, grant.actor(),
                        afterRealityCommitFixture = { error("fixture acknowledgement interrupted") }) { it.apply(approved.snapshot.context()) }
                }
            }
            assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
            val read = foodGrant(target, 45, recovery = true)
            val result = rig.productFood(read) { it.checkReceipt(approved.receiptKey()) } as Sql16DevRecipeMenuOutcome.Committed
            assertEquals(result, rig.productFood(read) { it.checkReceipt(approved.receiptKey()) })
            assertEquals(before + 1, recipeCount(rig, "execution_receipt"))
            return result
        }
        val measured = recover(measure, "measure-recover")
        recover(measure.copy(kind = Sql16DevFoodKind.UNDO, revision = 1, originReceipt = measured.receipt,
            originAction = HouseholdPreparedFoodAction.CONFIRM_LEFTOVER), "undo-recover")
        assertEquals(2, rig.foodRows().kitchen.preparedFood.size)
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
    }

    @Test fun productObjectiveExactSealedReadAndCorrections() = objectiveReadScenario(true)
    @Test fun productObjectiveAbsentDetailsRemainUnknown() = objectiveReadScenario(false)

    private fun objectiveReadScenario(rich: Boolean) {
        val spec = Sql16DevSyntheticEnrollment
        val id = spec.PRODUCT_OBJECTIVE
        val unit = ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.MONETARY,"ARS")
        val (f, pristine) = recipeImage("objetivos-m4a-$rich", { file ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
                db.execSQL("PRAGMA foreign_keys=ON")
                db.execSQL("BEGIN IMMEDIATE")
                try {
                    if (rich) {
                        db.execSQL("UPDATE objective_details SET metric_target=10000,metric_kind='MONETARY',metric_unit='ARS',priority='HIGH' WHERE objective_id='$id'")
                        db.execSQL("INSERT INTO objective_measurement VALUES ('$id',1,1500000000000,'MONETARY','USD',999999)")
                        db.execSQL("CREATE TABLE objective_history(objective_id TEXT NOT NULL REFERENCES objective_details(objective_id), sequence INTEGER NOT NULL, event_blob BLOB NOT NULL, PRIMARY KEY(objective_id,sequence))")
                        val day=java.time.LocalDate.of(2020,11,25)
                        val report=ObjectiveProgressReport(day,"Avance inicial",ObjectiveReading(2500,unit))
                        val events=listOf(
                            ObjectiveHistoryEntry(1,1500000000001,ObjectiveHistoryChange.Progress(report)),
                            ObjectiveHistoryEntry(2,1500000000002,ObjectiveHistoryChange.Correction(1,report.copy(reading=ObjectiveReading(4000,unit)),"Corrección")),
                        )
                        for (event in events) db.prepare("INSERT INTO objective_history VALUES (?,?,?)").use { q ->
                            q.bindText(1,id);q.bindLong(2,event.sequence.toLong());q.bindBlob(3,ObjectiveHistoryEntryCodec.encode(event));q.step()
                        }
                        db.execSQL("CREATE TABLE objective_plan(objective_id TEXT NOT NULL PRIMARY KEY REFERENCES objective_details(objective_id),plan_blob BLOB NOT NULL)")
                        val plan=ObjectivePlan(listOf(ObjectiveNextStep("step-a","Paso hecho",done=true),ObjectiveNextStep("step-b","Próximo paso real")))
                        db.prepare("INSERT INTO objective_plan VALUES (?,?)").use { q ->
                            q.bindText(1,id);q.bindBlob(2,ObjectivePlanCodec.encode(plan));q.step()
                        }
                    } else db.execSQL("DELETE FROM objective_details WHERE objective_id='$id'")
                    db.execSQL("COMMIT")
                } catch (failure: Throwable) { db.execSQL("ROLLBACK"); throw failure }
            }
        },productObjectiveEnrollment=true)
        val root=Files.move(pristine.root,pristine.root.resolveSibling(spec.PRODUCT_OBJECTIVE_ROOT))
        val image=Sql16DevBootstrapImage.Result(root,pristine.expectedSealSha256)
        val pointer=ActiveGenerationPointer(f.ticket.origin.sequence+1,f.ticket.target)
        val expected=Sql16DevSyntheticEnrollment.Expected(f.ticket.operation,pointer,image.expectedSealSha256)
        val pin=p2CutoverOwner(image).use { spec.enrollFresh(root,it,expected) }
        val original=hardenP1OriginalSha256(f.root)
        fun hashes()=hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db")||it.endsWith("-wal")||it.endsWith("-shm") }
        val before=hashes()
        assertTrue(before.keys.count { it.endsWith(".db") }>=5)
        fun read(selector:String=id, exp:Sql16DevSyntheticEnrollment.Expected=expected, witness:String=pin,
                 live:()->Boolean={true})=p2CutoverOwner(image).use { spec.readProductObjectiveDetails(root,it,exp,witness,selector,live) }
        fun denied(block:()->Any?) { assertNull(runCatching(block).getOrNull()) }
        val answer=checkNotNull(read())
        assertEquals(id,answer.record.id.value)
        assertEquals("Practicar dibujo técnico",answer.record.title.value)
        assertEquals(ObjectiveStatus.ACTIVE,answer.record.status)
        assertEquals(rich,answer.detailsRecorded)
        if(rich) {
            assertEquals(ObjectivePriority.HIGH,answer.record.details.priority)
            assertEquals(ObjectiveConfirmedProgress(4000,10000),answer.record.confirmedProgress())
            assertEquals("Próximo paso real",answer.record.details.plan.steps.first { !it.done }.title)
            assertEquals(2,answer.record.details.history.size)
        } else {
            assertNull(answer.record.details.target);assertNull(answer.record.confirmedProgress())
            assertTrue(answer.record.details.plan.steps.isEmpty())
        }
        assertEquals(answer,read());assertNull(read("foreign-objective"));assertNull(read(live={false}))
        denied { read(exp=Sql16DevSyntheticEnrollment.Expected(expected.operation,pointer.copy(sequence=pointer.sequence+1),expected.seal)) }
        denied { read(witness=if(pin=="0".repeat(64)) "1".repeat(64) else "0".repeat(64)) }
        var checks=0
        denied { read(live={++checks < 10}) }
        assertTrue(checks>=10)
        val target=RecipeRig(f,image,pointer,pin).target.resolve(GenerationStoreFiles.REALITY)
        val bytes=Files.readAllBytes(target);val changed=bytes.copyOf();changed[changed.lastIndex]=(changed.last().toInt() xor 1).toByte()
        try { Files.write(target,changed);denied { read() } } finally { Files.write(target,bytes) }
        assertEquals(answer,read())
        val displaced=target.resolveSibling("objective-test-displaced")
        Files.move(target,displaced)
        try { Files.copy(displaced,target);denied { read() } }
        finally { Files.deleteIfExists(target);Files.move(displaced,target) }
        assertEquals(answer,read())
        assertEquals(before,hashes())
        assertEquals(original,hardenP1OriginalSha256(f.root))
        val wal=target.resolveSibling(target.fileName.toString()+"-wal")
        val prior=if(Files.exists(wal,NOFOLLOW_LINKS)) Files.readAllBytes(wal) else null
        try { Files.write(wal,byteArrayOf(1,2,3,4));denied { read() } }
        finally { if(prior==null) Files.deleteIfExists(wal) else Files.write(wal,prior) }
        assertEquals(answer,read()); assertEquals(before,hashes())
        Files.list(root.parent).use { children -> check(children.noneMatch { it.fileName.toString().startsWith(".faro-objective-observation-") }) }
    }

    @Test fun productMatterDetailsReadProfileExactAndSealed() {
        val profile = Sql16DevSyntheticEnrollment
        // Enrich only this disposable pre-seal JVM image; never change Android's P0C export.
        val (f, pristine) = recipeImage("asuntos-m4a-authentic-read", { file ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
                db.execSQL("PRAGMA foreign_keys=ON")
                db.execSQL("BEGIN IMMEDIATE")
                try {
                    db.execSQL("""CREATE TABLE IF NOT EXISTS matter_details (
                       matter_id TEXT NOT NULL PRIMARY KEY REFERENCES matter_record(matter_id),
                       review_epoch_day INTEGER, priority TEXT NOT NULL CHECK(priority IN ('LOW','NORMAL','HIGH')))""")
                    db.execSQL("""CREATE TABLE IF NOT EXISTS matter_history (
                       matter_id TEXT NOT NULL REFERENCES matter_details(matter_id),
                       sequence INTEGER NOT NULL CHECK(sequence BETWEEN 1 AND 100000),
                       recorded_at_ms INTEGER NOT NULL CHECK(recorded_at_ms >= 0),
                       kind TEXT NOT NULL CHECK(kind IN ('CREATED','EDITED','STATUS_CHANGED')),
                       resulting_status TEXT NOT NULL CHECK(resulting_status IN ('OPEN','IN_PROGRESS','WAITING','RESOLVED','ARCHIVED')),
                       reason TEXT NOT NULL CHECK(length(reason)<=512), PRIMARY KEY(matter_id,sequence))""")
                    db.execSQL("INSERT INTO matter_details VALUES ('p0c-matter-1',18500,'HIGH')")
                    db.execSQL("INSERT INTO matter_details VALUES ('p0c-matter-2',NULL,'LOW')")
                    db.execSQL("INSERT INTO matter_history VALUES ('p0c-matter-1',1,1500000000000,'CREATED','OPEN','')")
                    db.execSQL("INSERT INTO matter_history VALUES ('p0c-matter-1',2,1500000000001,'STATUS_CHANGED','WAITING','Espera confirmada')")
                    db.execSQL("COMMIT")
                } catch (failure: Throwable) { db.execSQL("ROLLBACK"); throw failure }
            }
        }, productMatterEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(profile.PRODUCT_MATTER_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { profile.enrollFresh(root, it, expected) }
        val original = hardenP1OriginalSha256(f.root)
        val stores = hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") || it.endsWith("-wal") || it.endsWith("-shm") }
        assertTrue(stores.keys.count { it.endsWith(".db") } >= 5)
        fun read(selectors: List<String> = profile.productMatterIds,
                 exp: Sql16DevSyntheticEnrollment.Expected = expected, witness: String = pin,
                 live: () -> Boolean = { true }) = p2CutoverOwner(image).use {
            profile.readProductMatterDetails(root,it,exp,witness,selectors,live)
        }
        val answer = checkNotNull(read())
        assertEquals(profile.productMatterIds, answer.rows.map { it.record.id.value })
        assertEquals(MatterStatus.WAITING, answer.rows.first().record.status)
        assertEquals(MatterPriority.HIGH, answer.rows.first().record.details.priority)
        assertEquals(java.time.LocalDate.ofEpochDay(18500), answer.rows.first().record.details.reviewDate)
        assertEquals(listOf(MatterHistoryKind.CREATED, MatterHistoryKind.STATUS_CHANGED), answer.rows.first().record.details.history.map { it.kind })
        assertEquals("Espera confirmada", answer.rows.first().record.details.history.last().reason)
        assertTrue(answer.rows[0].priorityRecorded && answer.rows[1].priorityRecorded)
        assertEquals(MatterPriority.LOW, answer.rows[1].record.details.priority)
        assertFalse(answer.rows[2].priorityRecorded)
        assertTrue(answer.rows[2].record.details.history.isEmpty())
        assertEquals(answer, read())
        assertNull(read(profile.productMatterIds.dropLast(1) + "p0c-matter-forbidden"))
        assertNull(read(profile.productMatterIds + profile.productMatterIds.first()))
        assertNull(read(live={false}))
        fun denied(block: () -> Any?) { assertNull(runCatching(block).getOrNull()) }
        denied { read(exp=Sql16DevSyntheticEnrollment.Expected(expected.operation,pointer.copy(sequence=pointer.sequence+1),expected.seal)) }
        denied { read(witness=if(pin=="0".repeat(64)) "1".repeat(64) else "0".repeat(64)) }
        var checks=0
        denied { read(live={ ++checks < 10 }) }
        assertTrue(checks >= 10)
        val target = RecipeRig(f,image,pointer,pin).target.resolve(GenerationStoreFiles.REALITY)
        val bytes = Files.readAllBytes(target)
        // A same-inode payload mutation is not authenticated by the material pin alone.
        val changed = bytes.copyOf()
        changed[changed.lastIndex] = (changed.last().toInt() xor 1).toByte()
        try {
            Files.write(target,changed)
            denied { read() }
        } finally { Files.write(target,bytes) }
        assertEquals(answer,read())
        val displaced = target.resolveSibling("matter-test-displaced")
        Files.move(target,displaced)
        try {
            Files.copy(displaced,target)
            denied { read() }
        } finally {
            Files.deleteIfExists(target)
            Files.move(displaced,target)
        }
        assertEquals(answer,read())
        assertEquals(stores,hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") || it.endsWith("-wal") || it.endsWith("-shm") })
        assertEquals(original,hardenP1OriginalSha256(f.root))

        // Repeat after the real bundled SQLite read-only opener used by P0C
        // creates empty WAL / SHM. The product reader must not modify that pair.
        val wal=target.resolveSibling(target.fileName.toString()+"-wal")
        val shm=target.resolveSibling(target.fileName.toString()+"-shm")
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(target.toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
            db.prepare("SELECT count(*) FROM matter_record").use { check(it.step()); check(it.getLong(0)==7L) }
            check(Files.isRegularFile(wal, NOFOLLOW_LINKS) && Files.size(wal)==0L && Files.isRegularFile(shm, NOFOLLOW_LINKS))
            val auxiliary = hardenP1OriginalSha256(root)
            assertEquals(answer,read())
            assertEquals(auxiliary,hardenP1OriginalSha256(root))
        }
        // Explicitly reject material/unrecognized WAL instead of ignoring it.
        val afterAux = hardenP1OriginalSha256(root)
        val priorWal = if(Files.exists(wal,NOFOLLOW_LINKS)) Files.readAllBytes(wal) else null
        try {
            Files.write(wal,byteArrayOf(1,2,3,4))
            denied { read() }
        } finally {
            if(priorWal==null) Files.deleteIfExists(wal) else Files.write(wal,priorWal)
        }
        assertEquals(answer,read())
        assertEquals(afterAux,hardenP1OriginalSha256(root))
        Files.list(root.parent).use { children ->
            check(children.noneMatch { it.fileName.toString().startsWith(".faro-matter-observation-") })
        }
    }

    @Test fun productMatterReadCleanupQuarantinesAndPreservesPrimary() {
        val primary=IllegalStateException("original read failure")
        val rollback=IllegalStateException("uncertain rollback")
        val close=IllegalStateException("uncertain close")
        var closeCalled=false
        var quarantined: Throwable?=null
        Sql16DevSyntheticPlanningRows.closeProductMatterRead({throw rollback},{closeCalled=true;throw close},primary) { quarantined=it }
        assertTrue(closeCalled)
        assertEquals(rollback,quarantined)
        assertEquals(listOf(rollback),primary.suppressed.toList())
        assertEquals(listOf(close),rollback.suppressed.toList())
        val onlyClose=IllegalStateException("close without primary")
        assertEquals(onlyClose,assertThrows(IllegalStateException::class.java) {
            Sql16DevSyntheticPlanningRows.closeProductMatterRead({}, {throw onlyClose}, null) { quarantined=it }
        })
        assertEquals(onlyClose,quarantined)
    }

    @Test fun productKitchenReadProfileOwnCustodyAndNoBusinessMutations() {
        val spec = Sql16DevSyntheticEnrollment
        val (f, pristine) = recipeImage("m4a-kitchen-owner", { seedProductKitchenRead(it) }, productKitchenEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(spec.PRODUCT_KITCHEN_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        spec.requireProductKitchenIdentity(root, expected)
        val pin = p2CutoverOwner(image).use { spec.enrollFresh(root, it, expected) }
        val before = hardenP1OriginalSha256(f.root)
        val dbs = hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") }
        assertTrue(dbs.isNotEmpty())
        p2CutoverOwner(image).use { owner ->
            spec.verify(root, owner, expected, pin)
            val snapshot = owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, pointer, expected.seal, pin, { true }) { rows ->
                rows.kitchen.recipes.filter { it.principal == spec.PRODUCT_KITCHEN_PRINCIPAL }.map { it.title } to
                    rows.kitchen.meals.filter { it.principal == spec.PRODUCT_KITCHEN_PRINCIPAL }.map { it.servings }
            }
            assertEquals(listOf("Guiso de arroz y porotos"), snapshot.first)
            assertEquals(listOf(2, 4), snapshot.second.sorted())
            assertThrows(IllegalStateException::class.java) {
                spec.requireProductKitchenIdentity(root, Sql16DevSyntheticEnrollment.Expected(expected.operation, pointer.copy(sequence = pointer.sequence + 1), expected.seal))
            }
            assertThrows(IllegalStateException::class.java) { spec.requireProductKitchenIdentity(root.resolveSibling(spec.PRODUCT_FINANCE_ROOT), expected) }
            assertThrows(IllegalStateException::class.java) { spec.verify(root, owner, expected, "0".repeat(64)) }
            assertThrows(IllegalStateException::class.java) {
                spec.verify(root, owner, Sql16DevSyntheticEnrollment.Expected(expected.operation, pointer,
                    "0".repeat(64)), pin)
            }
            val alive = java.util.concurrent.atomic.AtomicBoolean(true)
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, pointer, expected.seal, pin, alive::get) {
                    alive.set(false)
                    Unit
                }
            }

        }
        p2CutoverOwner(image).use { owner ->
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedKitchenPlanningReadDevOnly(expected.operation, pointer, expected.seal, pin, { false }) { error("Denied reducer ran") }
            }
        }
        assertEquals(dbs, hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") })
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    private fun seedProductFinanceDashboard(file: Path) {
        val day = java.time.LocalDate.now(java.time.ZoneOffset.UTC)
        fun at(offset: Long) = day.plusDays(offset).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val opened = at(-60)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                fun account(id: String, title: String, currency: String, amount: Long) {
                    db.execSQL("INSERT INTO finance_account VALUES ('$id','$title','$currency','CASH')")
                    db.execSQL("INSERT INTO finance_account_opening VALUES ('$id','$id-opening',$amount)")
                    db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('$id',$amount,'CONFIRMED',$opened,'fixture-only')")
                }
                account("d25-ars-a","Cuenta sueldo DEV","ARS",100000)
                account("d25-ars-b","Billetera DEV","ARS",40000)
                account("d25-usd","Caja USD DEV","USD",27500)
                fun entry(id: String, account: String, amount: Long, kind: String, concept: String, category: String, offset: Long) {
                    val time=at(offset)
                    db.execSQL("INSERT INTO finance_entry(entry_id,account_id,amount_minor,kind,currency_code,concept,category," +
                        "effective_at_epoch_millis,recorded_at_epoch_millis,provenance_label) VALUES " +
                        "('$id','$account',$amount,'$kind','ARS','$concept','$category',$time,$time,'fixture-only')")
                }
                entry("d25-income","d25-ars-a",30000,"INCOME","Ingreso DEV","ingresos",-7)
                entry("d25-payment","d25-ars-a",5000,"EXPENSE","Pago parcial DEV","cuotas",-4)
                entry("d25-purchase","d25-ars-b",2000,"EXPENSE","Compra DEV","alimentos",-1)
                entry("d25-transfer-debit","d25-ars-a",1000,"EXPENSE","Traspaso DEV","transferencia",-2)
                entry("d25-transfer-credit","d25-ars-b",1000,"INCOME","Traspaso DEV","transferencia",-2)
                db.execSQL("INSERT INTO finance_transfer VALUES ('d25-transfer','d25-ars-a','d25-ars-b','d25-transfer-debit','d25-transfer-credit','ARS',1000,${at(-2)},${at(-2)})")
                fun plan(id: String, offset: Long, amount: Long, state: String) {
                    val date=day.plusDays(offset)
                    db.execSQL("INSERT INTO finance_plan_item VALUES ('$id',NULL,NULL,NULL,'${java.time.YearMonth.from(date)}',1,'$date','ARS',$amount,'$state',$opened)")
                }
                plan("d25-overdue",-3,4000,"PLANNED")
                plan("d25-next",1,12000,"PLANNED")
                plan("d25-cancelled",3,1000,"CANCELLED")
                db.execSQL("INSERT INTO finance_plan_item_payment VALUES ('d25-next','d25-payment',5000)")
                val later=java.time.YearMonth.from(day.plusDays(60))
                db.execSQL("INSERT INTO finance_schedule VALUES ('d25-uncertain',NULL,'ARS',8000,'$later',1,'ONCE',1,1,$opened)")
                val month=java.time.YearMonth.from(day)
                db.execSQL("INSERT INTO finance_budget_limit VALUES ('$month','alimentos','ARS',15000,6,$opened,'fixture-only')")
                db.execSQL("UPDATE finance_state SET revision=10 WHERE singleton_id=1")
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    @Test fun productDashboardSeparatePinnedSnapshotDoesNotMutateOrReplay() {
        val profile=Sql16DevSyntheticEnrollment
        val (f,pristine)=recipeImage("d25-dashboard-owner",::seedProductFinanceDashboard,productDashboardEnrollment=true)
        val root=Files.move(pristine.root,pristine.root.resolveSibling(profile.PRODUCT_DASHBOARD_ROOT))
        val image=Sql16DevBootstrapImage.Result(root,pristine.expectedSealSha256)
        val pointer=ActiveGenerationPointer(f.ticket.origin.sequence+1L,f.ticket.target)
        val expected=Sql16DevSyntheticEnrollment.Expected(f.ticket.operation,pointer,image.expectedSealSha256)
        val pin=p2CutoverOwner(image).use { profile.enrollFresh(root,it,expected) }
        val before=hardenP1OriginalSha256(f.root)
        val selectedBytes=hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") }
        assertTrue(selectedBytes.isNotEmpty())
        val now=System.currentTimeMillis()
        val zone=java.time.ZoneOffset.UTC
        val currency=ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS")
        fun ticket(selected: ActiveGenerationPointer=pointer, operation: MaintenanceOperationId=expected.operation,
                   seal: String=expected.seal, witnessPin: String=pin) =
            Sql16DevProductFinanceDashboardTicket(operation,selected,seal,witnessPin,"7".repeat(64),
                "dashboard-test",currency,zone,now,now+30_000L)
        p2CutoverOwner(image).use { owner ->
            val t=ticket()
            val result=checkNotNull(owner.observePinnedProductFinanceDashboardDevOnly(t,{t}){now})
            assertEquals(163000L,result.accounts?.totalMinor)
            assertEquals(152000L,result.projection.days[10].free.minor)
            assertEquals(10L,result.stamp.revision)
            assertEquals(5,result.activity.page().page.entries.size)
            assertEquals(2,result.activity.page().transferEntryIds.size)
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(t,{t}){now})
            val drift=ticket(pointer.copy(sequence=pointer.sequence+1L))
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(drift,{drift}){now})
            val other=ticket()
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(other,{null}){now})
            val wrongOperation=ticket(operation=MaintenanceOperationId("foreign-dashboard"))
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(wrongOperation,{wrongOperation}){now})
            val wrongGeneration=ticket(pointer.copy(generationId=StorageGenerationId("foreign-dashboard")))
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(wrongGeneration,{wrongGeneration}){now})
        }
        fun rejectDuringRead(t: Sql16DevProductFinanceDashboardTicket,current: () -> Sql16DevProductFinanceDashboardTicket?) {
            p2CutoverOwner(image).use { owner ->
                val observed=runCatching { owner.observePinnedProductFinanceDashboardDevOnly(t,current){now} }
                if(observed.isSuccess) assertNull(observed.getOrNull())
                else assertTrue(observed.exceptionOrNull() is IllegalStateException ||
                    observed.exceptionOrNull() is IllegalArgumentException)
                assertFalse(t.admitted(t,now))
            }
        }
        val wrongSeal=ticket(seal=if(expected.seal=="0".repeat(64)) "1".repeat(64) else "0".repeat(64))
        rejectDuringRead(wrongSeal){wrongSeal}
        val wrongPin=ticket(witnessPin=if(pin=="0".repeat(64)) "1".repeat(64) else "0".repeat(64))
        rejectDuringRead(wrongPin){wrongPin}
        val cancelled=ticket()
        var observations=0
        rejectDuringRead(cancelled){ if (++observations<3) cancelled else null }
        assertTrue(observations>=3)
        val aba=pointer.copy(sequence=pointer.sequence+2)
        val added=writeSelected(f.copy(root=root),aba)
        try {
            assertEquals(aba,FileActiveGenerationPointer(root).read())
            p2CutoverOwner(image).use { owner ->
                val stale=ticket()
                assertNull(owner.observePinnedProductFinanceDashboardDevOnly(stale,{stale}){now})
                assertFalse(stale.admitted(stale,now))
            }
        } finally { Files.delete(added) }
        assertEquals(selectedBytes,hardenP1OriginalSha256(root).filterKeys { it.endsWith(".db") })
        assertEquals(before,hardenP1OriginalSha256(f.root))
        assertEquals(pointer,FileActiveGenerationPointer(root).read())
    }

    fun exportProductAccountEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-account-enrollment", principal = null, productAccountEnrollment = true,
    ) {}


    fun exportProductObjectiveWriteEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-objective-write-enrollment", principal = null, productObjectiveWriteEnrollment = true,
    ) {}

    @Test fun productObjectiveCreateCanonicalCommitAndReceipt() = productObjectiveCreateScenario("commit")
    @Test fun productObjectiveCreateRecoverCommitWithoutRepeat() = productObjectiveCreateScenario("recover")
    @Test fun productObjectiveCreateRevocationFailsClosed() = productObjectiveCreateScenario("revoke")
    @Test fun productObjectiveCreateForeignWitnessAndProfileRejected() = productObjectiveCreateScenario("foreign")

    private fun productObjectiveCreateScenario(mode: String) {
        val (f, pristine) = recipeImage("objetivos-m4b1-$mode", {}, productObjectiveWriteEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-objetivos-m4b1-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith { hex(digest(Files.readAllBytes(dir.resolve(it)))) }
        val original = hardenP1OriginalSha256(f.root)
        val form = ar.com.faro.v5.owner.objectives.api.ObjectiveReviewedEdit(
            ObjectiveId.of(ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET),
            ObjectiveTitle.of("Alta sintética"), ObjectiveDetail.of("Sólo DEV"),
            ar.com.faro.v5.owner.objectives.api.ObjectiveMetric(12500,
                ar.com.faro.v5.owner.objectives.api.ObjectiveMetricUnit(ar.com.faro.v5.owner.objectives.api.ObjectiveMetricUnit.Kind.MONETARY, "ARS")),
            java.time.LocalDate.of(2027, 1, 3), ar.com.faro.v5.owner.objectives.api.ObjectivePriority.HIGH)
        assertThrows(IllegalArgumentException::class.java) {
            ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission(
                form, { true }, {})
        }
        var live = true
        var witness: Pair<String, Sql16DevProductObjectiveCreateHost.Proof>? = null
        val grant = Sql16DevProductObjectiveCreateHost.Grant("objetivos-m4b1-dev-principal", 12L, form, 0L) { live }
        Sql16DevProductObjectiveCreateHost.CanonicalWorkspace.openFresh(sandbox.resolve("objetivos-m4b1-$mode.db")).use { workspace ->
            val chat = ConversationId("objetivos-m4b1-chat")
            workspace.exclusively { store -> check(recipeSynchronous {
                store.createAndSelect(chat, 1L, IdempotencyKey("objetivos-m4b1-chat"))
            } is ConversationSelectionResult.Saved) }
            fun act(action: Sql16DevProductObjectiveCreateHost.Gesture, prior: Sql16DevProductObjectiveCreateHost.Display? = null,
                caller: Sql16DevProductObjectiveCreateHost.Grant = grant, active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false, selectedPin: String = pin) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactObjectiveCreateFoundation(image, f.ticket.operation, active, selectedPin, baseline,
                        workspace, "objetivos-m4b1-workspace", caller, action, prior,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductObjectiveCreateHost.Gesture.APPLY && witness != null) live = false
                            check(live); commit()
                        }) { if (interrupt) error("synthetic interruption after real COMMIT") }
                }
            }
            val g = Sql16DevProductObjectiveCreateHost.Gesture.OPEN
            val a = Sql16DevProductObjectiveCreateHost.Gesture.APPROVE
            val x = Sql16DevProductObjectiveCreateHost.Gesture.APPLY
            val r = Sql16DevProductObjectiveCreateHost.Gesture.RECOVER
            assertThrows(IllegalArgumentException::class.java) {
                ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.MONETARY, "usd")
            }
            if (mode == "foreign") {
                assertThrows(IllegalStateException::class.java) {
                    act(g, caller = grant.copy(form = form.copy(id = ObjectiveId.of("foreign-objective"))))
                }
                assertNull(witness)
            }
            val pending = checkNotNull(act(g))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertEquals(form, pending.intent.form)
            assertNull(act(x, pending))
            val approved = checkNotNull(act(a, pending))
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            assertNull(act(x, approved, caller = grant.copy(principal = "foreign")))
            val altered = form.copy(target = ObjectiveMetric(12500, ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.MONETARY, "USD")))
            assertNull(act(x, approved.copy(intent = approved.intent.copy(form = altered))))
            assertNull(witness)
            if (mode == "foreign") {
                val backup = sandbox.resolve("objective-original-reality.db")
                Files.move(file, backup)
                try {
                    Files.copy(backup, file)
                    assertThrows(IllegalStateException::class.java) { act(x, approved) }
                } finally {
                    Files.deleteIfExists(file)
                    Files.move(backup, file)
                }
                workspace.exclusively { store -> check(recipeSynchronous {
                    store.createAndSelect(ConversationId("foreign-objective-chat"), 2L, IdempotencyKey("foreign-objective-chat"))
                } is ConversationSelectionResult.Saved) }
                assertNull(act(x, approved))
                assertThrows(IllegalStateException::class.java) { act(x, approved, active = pointer.copy(sequence = pointer.sequence + 1)) }
                assertThrows(IllegalStateException::class.java) { act(x, approved, selectedPin = "0".repeat(64)) }
                assertNull(witness)
            } else if (mode == "revoke") {
                runCatching { act(x, approved) }
                assertFalse(live); live = true
                assertNotNull(witness)
                assertNull(runCatching { act(r) }.getOrNull())
            } else {
                val result = runCatching { act(x, approved, interrupt = mode == "recover") }.getOrNull()
                val committed = if (mode == "recover") checkNotNull(act(r)) else checkNotNull(result)
                assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
                assertNotNull(committed.receiptId)
                assertNull(act(x, approved))
                assertEquals(committed.receiptId, checkNotNull(act(r)).receiptId)
                val genuine = checkNotNull(witness)
                witness = genuine.first to genuine.second.copy(realityDigest = "0".repeat(64))
                assertNull(act(r))
                witness = genuine
            }
        }
        val material = mode in setOf("commit", "recover")
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY).use { db ->
            fun count(sql: String) = db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            assertEquals(if (material) 1L else 0L, count("SELECT count(*) FROM objective_record"))
            assertEquals(if (material) 1L else 0L, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(if (material) 1L else 0L, count("SELECT revision FROM objective_state WHERE singleton_id=1"))
            if (material) {
                assertEquals(1L, count("SELECT count(*) FROM objective_record WHERE objective_id='objetivos-m4b1-created-dev' AND status='PLANNED' AND title='Alta sintética'"))
                assertEquals(0L, count("SELECT count(*) FROM finance_entry"))
            }
        }
        baseline.filterKeys { it != GenerationStoreFiles.REALITY }.forEach { (name, expected) ->
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun productObjectiveMutationChainHistoryAndPlan() = productObjectiveMutationScenario("chain")
    @Test fun productObjectiveMutationRecovery() = productObjectiveMutationScenario("recover")
    @Test fun productObjectiveMutationTruncationAndRevocation() = productObjectiveMutationScenario("negative")
    @Test fun productObjectiveMutationRejectsForeignStaleAndInvalid() = productObjectiveMutationScenario("invalid")

    private fun productObjectiveMutationScenario(mode: String) {
        val (f, pristine) = recipeImage("objetivos-m4b2-$mode", {}, productObjectiveWriteEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-objetivos-m4b1-m4b2-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith { hex(digest(Files.readAllBytes(dir.resolve(it)))) }
        val original = hardenP1OriginalSha256(f.root)
        val form = ObjectiveReviewedEdit(ObjectiveId.of(ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission.PRODUCT_TARGET),
            ObjectiveTitle.of("Original DEV"), ObjectiveDetail.of("Sintético"),
            ObjectiveMetric(100, ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.QUANTITY, "páginas")))
        val changed = form.copy(title = ObjectiveTitle.of("Editado DEV"))
        var live = true
        var revokeAtCommit = false
        var anchor: Pair<String, Sql16DevProductObjectiveCreateHost.Proof>? = null
        val proofs = mutableListOf<Sql16DevProductObjectiveCreateHost.Proof>()
        val grant = Sql16DevProductObjectiveCreateHost.Grant("objetivos-m4b2-dev", 12L, form, 0L) { live }
        val g = Sql16DevProductObjectiveCreateHost.Gesture.OPEN
        val a = Sql16DevProductObjectiveCreateHost.Gesture.APPROVE
        val x = Sql16DevProductObjectiveCreateHost.Gesture.APPLY
        val r = Sql16DevProductObjectiveCreateHost.Gesture.RECOVER
        val d = Sql16DevProductObjectiveCreateHost.Gesture.DISCARD
        var committedCount = 0L
        Sql16DevProductObjectiveCreateHost.CanonicalWorkspace.openFresh(sandbox.resolve("objetivos-m4b2-$mode.db")).use { workspace ->
            val chat = ConversationId("objetivos-m4b2-chat")
            workspace.exclusively { store -> check(recipeSynchronous {
                store.createAndSelect(chat, 1L, IdempotencyKey("objetivos-m4b2-chat"))
            } is ConversationSelectionResult.Saved) }
            fun act(action: Sql16DevProductObjectiveCreateHost.Gesture, prior: Sql16DevProductObjectiveCreateHost.Display? = null,
                request: Sql16DevProductObjectiveCreateHost.MutationRequest? = null, interrupt: Boolean = false,
                caller: Sql16DevProductObjectiveCreateHost.Grant = grant): Sql16DevProductObjectiveCreateHost.Display? =
                p2CutoverOwner(image).use { owner ->
                    owner.productExactObjectiveCreateFoundation(image, f.ticket.operation, pointer, pin, baseline,
                        workspace, "objetivos-m4b2-workspace", caller, action, prior,
                        { site -> anchor?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(anchor == null); anchor = site to proof },
                        ProductChatCommitFence { commit -> check(live); commit() }, request,
                        { site, base -> check(anchor == null || anchor == (site to base)); proofs.toList() },
                        { site, base, previous, proof ->
                            check(anchor == (site to base) && previous == proofs)
                            proofs += proof
                            if (revokeAtCommit) live = false
                        }) { if (interrupt) error("interrupted after real COMMIT") }
                }
            fun commit(pending: Sql16DevProductObjectiveCreateHost.Display, interrupt: Boolean = false): Sql16DevProductObjectiveCreateHost.Display {
                assertEquals(ConversationPlanReviewState.PENDING, pending.state)
                assertNull(act(x, pending))
                val approved = checkNotNull(act(a, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                val result = runCatching { act(x, approved, interrupt = interrupt) }.getOrNull()
                val done = if (interrupt) checkNotNull(act(r)) else checkNotNull(result)
                assertEquals(ConversationPlanReviewState.COMMITTED, done.state)
                assertNotNull(done.receiptId)
                assertNull(act(x, approved))
                assertEquals(done.receiptId, checkNotNull(act(r)).receiptId)
                committedCount++
                assertEquals(committedCount.toInt(), done.receipts.size)
                assertEquals(committedCount.toInt(), done.receipts.toSet().size)
                assertEquals(committedCount, done.before!!.revision)
                return done
            }
            var current = commit(checkNotNull(act(g)))
            val firstReceipt = current.receiptId
            fun change(request: Sql16DevProductObjectiveCreateHost.MutationRequest, interrupt: Boolean = false) {
                current = commit(checkNotNull(act(g, current, request)), interrupt)
                assertEquals(firstReceipt, current.receipts.first())
            }
            val edit = Sql16DevProductObjectiveCreateHost.MutationRequest.Edit(changed)
            val stale = current
            val discard = checkNotNull(act(g, current, edit))
            current = checkNotNull(act(d, discard))
            assertEquals(firstReceipt, current.receiptId)
            change(edit, mode == "recover")
            assertEquals("Editado DEV", current.record!!.title.value)
            assertNull(act(g, stale, edit))
            assertNull(act(g, current, edit, caller = grant.copy(principal = "foreign")))
            val day = java.time.LocalDate.of(2026, 12, 24)
            val unit = checkNotNull(form.target).unit
            fun history(change: ObjectiveHistoryChange) = Sql16DevProductObjectiveCreateHost.MutationRequest.History(change)
            fun plan(change: ObjectivePlanChange) = Sql16DevProductObjectiveCreateHost.MutationRequest.Plan(change)
            val progress = ObjectiveProgressReport(day, "Avance medido", ObjectiveReading(20, unit))
            if (mode == "negative") {
                val authentic = proofs.removeAt(proofs.lastIndex)
                assertNull(act(g)); proofs += authentic.copy(realityDigest = "0".repeat(64))
                assertNull(act(g)); proofs[proofs.lastIndex] = authentic
                assertEquals(current.receiptId, checkNotNull(act(g)).receiptId)
                val pending = checkNotNull(act(g, current, history(
                    ObjectiveHistoryChange.Lifecycle(ObjectiveStatus.PLANNED, ObjectiveStatus.ACTIVE, "Activar"))))
                val approved = checkNotNull(act(a, pending))
                revokeAtCommit = true
                runCatching { act(x, approved) }
                assertFalse(live); live = true
                assertNull(runCatching { act(r) }.getOrNull())
                assertNull(runCatching { act(x, approved) }.getOrNull())
            } else if (mode == "invalid") {
                val foreign = changed.copy(id = ObjectiveId.of("foreign-target"))
                assertNull(act(g, current, Sql16DevProductObjectiveCreateHost.MutationRequest.Edit(foreign)))
                assertNull(act(g, current, history(ObjectiveHistoryChange.Progress(progress.copy(
                    reading = ObjectiveReading(10, ObjectiveMetricUnit(ObjectiveMetricUnit.Kind.MONETARY, "USD")))))))
                assertNull(act(g, current, history(ObjectiveHistoryChange.Correction(1, progress, "No existe"))))
                assertNull(act(g, current, history(ObjectiveHistoryChange.Lifecycle(ObjectiveStatus.ACTIVE, ObjectiveStatus.PAUSED, "Estado falso"))))
                assertNull(act(g, current, plan(ObjectivePlanChange.SetLink(ObjectiveLink(ObjectiveLinkOwner.FINANCE, "foreign"), true))))
                val pending = checkNotNull(act(g, current, history(ObjectiveHistoryChange.Progress(progress))))
                val approved = checkNotNull(act(a, pending))
                assertNull(act(x, approved, caller = grant.copy(principal = "otro")))
                assertEquals(2, current.receipts.size)
                current = checkNotNull(act(d, approved))
                assertEquals(2, current.receipts.size)
                workspace.exclusively { store ->
                    // Empty, unarchived chats are intentionally reused. Save a real draft first,
                    // and prove a distinct selected ID before exercising cross-chat denial.
                    val draft = checkNotNull(recipeSynchronous { store.read(chat) })
                    val saved = recipeSynchronous { store.save(ConversationDraftSaveRequest(chat,
                        draft.authorityToken, draft.revision, "Borrador sintético para conservar",
                        IdempotencyKey("objetivos-m4b2-distinct-draft"))) }
                    assertTrue(saved is ConversationDraftWriteResult.Saved)
                    assertEquals("Borrador sintético para conservar", checkNotNull(recipeSynchronous { store.read(chat) }).text)
                    val foreignChat = ConversationId("objetivos-foreign-mutation-chat")
                    check(recipeSynchronous { store.createAndSelect(foreignChat, 2L,
                        IdempotencyKey("objetivos-foreign-mutation-chat")) } is ConversationSelectionResult.Saved)
                    assertEquals(foreignChat, store.snapshot().workspace.activeConversationId)
                }
                assertNull(act(g, current, history(ObjectiveHistoryChange.Progress(progress))))
            } else {
                change(history(ObjectiveHistoryChange.Lifecycle(ObjectiveStatus.PLANNED, ObjectiveStatus.ACTIVE, "Activar")))
                assertEquals(ObjectiveStatus.ACTIVE, current.record!!.status)
                change(history(ObjectiveHistoryChange.Progress(progress)))
                assertEquals(20L, current.record!!.confirmedProgress()!!.observed)
                change(history(ObjectiveHistoryChange.Correction(2, progress.copy(reading = ObjectiveReading(25, unit)), "Corregir")))
                assertEquals(25L, current.record!!.confirmedProgress()!!.observed)
                assertEquals(ObjectiveHistoryChange.Progress(progress), current.record!!.details.history[1].change)
                val step = ObjectiveNextStep("dev-step", "Leer", day.plusDays(1))
                change(plan(ObjectivePlanChange.PutStep(step)))
                change(plan(ObjectivePlanChange.PutStep(step.copy(title = "Leer más", done = true))))
                assertTrue(current.record!!.details.plan.steps.single().done)
                change(plan(ObjectivePlanChange.RemoveStep(step.id)))
                assertTrue(current.record!!.details.plan.steps.isEmpty())
                change(history(ObjectiveHistoryChange.Lifecycle(ObjectiveStatus.ACTIVE, ObjectiveStatus.COMPLETED, "Finalizar")))
                assertEquals(ObjectiveStatus.COMPLETED, current.record!!.status)
                assertEquals(4, current.record!!.details.history.size)
            }
        }
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY).use { db ->
            fun count(sql: String) = db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            assertEquals(1L, count("SELECT count(*) FROM objective_record"))
            assertEquals(committedCount, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(committedCount, count("SELECT revision FROM objective_state WHERE singleton_id=1"))
            assertEquals(0L, count("SELECT count(*) FROM finance_entry"))
        }
        baseline.filterKeys { it != GenerationStoreFiles.REALITY }.forEach { (name, expected) ->
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    fun exportProductMatterWriteEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-matter-write-enrollment", principal = null, productMatterWriteEnrollment = true,
    ) {}

    @Test fun productMatterCreateCanonicalCommitAndReceipt() = productMatterCreateScenario("commit")
    @Test fun productMatterCreateRecoverCommitWithoutRepeat() = productMatterCreateScenario("recover")
    @Test fun productMatterCreateRevocationFailsClosed() = productMatterCreateScenario("revoke")
    @Test fun productMatterCreateForeignWitnessAndProfileRejected() = productMatterCreateScenario("foreign")

    private fun productMatterCreateScenario(mode: String) {
        val (f, pristine) = recipeImage("asuntos-m4b1-$mode", {}, productMatterWriteEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-asuntos-m4b1-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith { hex(digest(Files.readAllBytes(dir.resolve(it)))) }
        val original = hardenP1OriginalSha256(f.root)
        val form = ar.com.faro.v5.owner.matters.api.MatterReviewForm(MatterTitle.of("Alta sintética"),
            MatterDetail.of("Sólo DEV"), ar.com.faro.v5.owner.matters.api.MatterPriority.HIGH,
            java.time.LocalDate.of(2027, 1, 3), 1_800_000_000_000L)
        assertThrows(IllegalArgumentException::class.java) {
            ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission(
                MatterId.of(ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission.PRODUCT_TARGET), form, { true }, {})
        }
        var live = true
        var witness: Pair<String, Sql16DevProductMatterCreateHost.Proof>? = null
        val grant = Sql16DevProductMatterCreateHost.Grant("asuntos-m4b1-dev-principal", 12L, form, 0L) { live }
        Sql16DevProductMatterCreateHost.CanonicalWorkspace.openFresh(sandbox.resolve("asuntos-m4b1-$mode.db")).use { workspace ->
            val chat = ConversationId("asuntos-m4b1-chat")
            workspace.exclusively { store -> check(recipeSynchronous {
                store.createAndSelect(chat, 1L, IdempotencyKey("asuntos-m4b1-chat"))
            } is ConversationSelectionResult.Saved) }
            fun act(action: Sql16DevProductMatterCreateHost.Gesture, prior: Sql16DevProductMatterCreateHost.Display? = null,
                caller: Sql16DevProductMatterCreateHost.Grant = grant, active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactMatterCreateFoundation(image, f.ticket.operation, active, pin, baseline,
                        workspace, "asuntos-m4b1-workspace", caller, action, prior,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductMatterCreateHost.Gesture.APPLY && witness != null) live = false
                            check(live); commit()
                        }) { if (interrupt) error("synthetic interruption after real COMMIT") }
                }
            }
            val g = Sql16DevProductMatterCreateHost.Gesture.OPEN
            val a = Sql16DevProductMatterCreateHost.Gesture.APPROVE
            val x = Sql16DevProductMatterCreateHost.Gesture.APPLY
            val r = Sql16DevProductMatterCreateHost.Gesture.RECOVER
            val pending = checkNotNull(act(g))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertEquals(form, (pending.intent.change as ar.com.faro.v5.owner.matters.api.MatterReviewChange.Create).form)
            assertNull(act(x, pending))
            val approved = checkNotNull(act(a, pending))
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            assertNull(act(x, approved, caller = grant.copy(principal = "foreign")))
            if (mode == "foreign") {
                assertThrows(IllegalStateException::class.java) { act(x, approved, active = pointer.copy(sequence = pointer.sequence + 1)) }
                assertNull(witness)
            } else if (mode == "revoke") {
                runCatching { act(x, approved) }
                assertFalse(live); live = true
                assertNotNull(witness)
                assertNull(runCatching { act(r) }.getOrNull())
            } else {
                val result = runCatching { act(x, approved, interrupt = mode == "recover") }.getOrNull()
                val committed = if (mode == "recover") checkNotNull(act(r)) else checkNotNull(result)
                assertEquals(ConversationPlanReviewState.COMMITTED, committed.state)
                assertNotNull(committed.receiptId)
                assertNull(act(x, approved))
                assertEquals(committed.receiptId, checkNotNull(act(r)).receiptId)
                val genuine = checkNotNull(witness)
                witness = genuine.first to genuine.second.copy(realityDigest = "0".repeat(64))
                assertNull(act(r))
                witness = genuine
            }
        }
        val material = mode in setOf("commit", "recover")
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY).use { db ->
            fun count(sql: String) = db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            assertEquals(if (material) 1L else 0L, count("SELECT count(*) FROM matter_record"))
            assertEquals(if (material) 1L else 0L, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(if (material) 1L else 0L, count("SELECT revision FROM matter_state WHERE singleton_id=1"))
            if (material) assertEquals(1L, count("SELECT count(*) FROM matter_record WHERE matter_id='asuntos-m4b1-created-dev'"))
        }
        baseline.filterKeys { it != GenerationStoreFiles.REALITY }.forEach { (name, expected) ->
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun productMatterMutationChainAndUndo() = productMatterMutationScenario("chain")
    @Test fun productMatterMutationRecovery() = productMatterMutationScenario("recover")
    @Test fun productMatterMutationTruncationAndRevocation() = productMatterMutationScenario("negative")

    private fun productMatterMutationScenario(mode: String) {
        val (f, pristine) = recipeImage("asuntos-m4b2-$mode", {}, productMatterWriteEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-asuntos-m4b1-m4b2-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith { hex(digest(Files.readAllBytes(dir.resolve(it)))) }
        val original = hardenP1OriginalSha256(f.root)
        val form = ar.com.faro.v5.owner.matters.api.MatterReviewForm(MatterTitle.of("Original DEV"), MatterDetail.of("Sintético"))
        val changed = form.copy(title = MatterTitle.of("Editado DEV"))
        var live = true
        var revokeAtCommit = false
        var anchor: Pair<String, Sql16DevProductMatterCreateHost.Proof>? = null
        val proofs = mutableListOf<Sql16DevProductMatterCreateHost.Proof>()
        val grant = Sql16DevProductMatterCreateHost.Grant("asuntos-m4b2-dev", 12L, form, 0L) { live }
        val g = Sql16DevProductMatterCreateHost.Gesture.OPEN
        val a = Sql16DevProductMatterCreateHost.Gesture.APPROVE
        val x = Sql16DevProductMatterCreateHost.Gesture.APPLY
        val r = Sql16DevProductMatterCreateHost.Gesture.RECOVER
        val d = Sql16DevProductMatterCreateHost.Gesture.DISCARD
        var committedCount = 0L
        Sql16DevProductMatterCreateHost.CanonicalWorkspace.openFresh(sandbox.resolve("asuntos-m4b2-$mode.db")).use { workspace ->
            val chat = ConversationId("asuntos-m4b2-chat")
            workspace.exclusively { store -> check(recipeSynchronous {
                store.createAndSelect(chat, 1L, IdempotencyKey("asuntos-m4b2-chat"))
            } is ConversationSelectionResult.Saved) }
            fun act(action: Sql16DevProductMatterCreateHost.Gesture, prior: Sql16DevProductMatterCreateHost.Display? = null,
                request: Sql16DevProductMatterCreateHost.MutationRequest? = null, interrupt: Boolean = false,
                caller: Sql16DevProductMatterCreateHost.Grant = grant): Sql16DevProductMatterCreateHost.Display? =
                p2CutoverOwner(image).use { owner ->
                    owner.productExactMatterCreateFoundation(image, f.ticket.operation, pointer, pin, baseline,
                        workspace, "asuntos-m4b2-workspace", caller, action, prior,
                        { site -> anchor?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(anchor == null); anchor = site to proof },
                        ProductChatCommitFence { commit -> check(live); commit() }, request,
                        { site, base -> check(anchor == null || anchor == (site to base)); proofs.toList() },
                        { site, base, previous, proof ->
                            check(anchor == (site to base) && previous == proofs)
                            proofs += proof
                            if (revokeAtCommit) live = false
                        }) { if (interrupt) error("interrupted after real COMMIT") }
                }
            fun commit(pending: Sql16DevProductMatterCreateHost.Display, interrupt: Boolean = false): Sql16DevProductMatterCreateHost.Display {
                assertEquals(ConversationPlanReviewState.PENDING, pending.state)
                assertNull(act(x, pending))
                val approved = checkNotNull(act(a, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                val result = runCatching { act(x, approved, interrupt = interrupt) }.getOrNull()
                val done = if (interrupt) checkNotNull(act(r)) else checkNotNull(result)
                assertEquals(ConversationPlanReviewState.COMMITTED, done.state)
                assertNotNull(done.receiptId)
                assertNull(act(x, approved))
                assertEquals(done.receiptId, checkNotNull(act(r)).receiptId)
                committedCount++
                assertEquals(committedCount.toInt(), done.receipts.size)
                assertEquals(committedCount.toInt(), done.receipts.toSet().size)
                assertEquals(committedCount.toInt(), done.record!!.details.history.size)
                return done
            }
            var current = commit(checkNotNull(act(g)))
            val firstReceipt = current.receiptId
            fun change(change: ar.com.faro.v5.owner.matters.api.MatterReviewChange, interrupt: Boolean = false) {
                current = commit(checkNotNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(change))), interrupt)
                assertEquals(firstReceipt, current.receipts.first())
            }
            fun undo() {
                assertTrue(current.canUndo)
                current = commit(checkNotNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(undo = true))))
                assertFalse(current.canUndo)
                assertNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(undo = true)))
            }
            assertFalse(current.canUndo)
            assertNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(undo = true)))
            val edit = ar.com.faro.v5.owner.matters.api.MatterReviewChange.Edit(changed, "Edición")
            val stale = current
            val discard = checkNotNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(edit)))
            current = checkNotNull(act(d, discard))
            assertEquals(firstReceipt, current.receiptId)
            change(edit, mode == "recover")
            assertEquals("Editado DEV", current.record!!.title.value)
            assertNull(act(g, stale, Sql16DevProductMatterCreateHost.MutationRequest(edit)))
            assertNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(edit), caller = grant.copy(principal = "foreign")))
            if (mode == "negative") {
                val authentic = proofs.removeAt(proofs.lastIndex)
                assertNull(act(g)); proofs += authentic.copy(realityDigest = "0".repeat(64))
                assertNull(act(g)); proofs[proofs.lastIndex] = authentic
                assertEquals(current.receiptId, checkNotNull(act(g)).receiptId)
                val pending = checkNotNull(act(g, current, Sql16DevProductMatterCreateHost.MutationRequest(
                    ar.com.faro.v5.owner.matters.api.MatterReviewChange.Snooze(1_900_000_000_000L, "Posponer"))))
                val approved = checkNotNull(act(a, pending))
                revokeAtCommit = true
                runCatching { act(x, approved) }
                assertFalse(live); live = true
                assertNull(runCatching { act(r) }.getOrNull())
                assertNull(runCatching { act(x, approved) }.getOrNull())
            } else {
                undo()
                assertEquals(form.title, current.record!!.title)
                change(ar.com.faro.v5.owner.matters.api.MatterReviewChange.Transition(
                    ar.com.faro.v5.owner.matters.api.MatterStatus.OPEN,
                    ar.com.faro.v5.owner.matters.api.MatterStatus.IN_PROGRESS, "Seguimiento"))
                assertEquals(ar.com.faro.v5.owner.matters.api.MatterStatus.IN_PROGRESS, current.record!!.status)
                undo()
                assertEquals(ar.com.faro.v5.owner.matters.api.MatterStatus.OPEN, current.record!!.status)
                change(ar.com.faro.v5.owner.matters.api.MatterReviewChange.Snooze(1_900_000_000_000L, "Posponer"))
                assertEquals(1_900_000_000_000L, current.record!!.dueAtEpochMillis)
                undo()
                assertNull(current.record!!.dueAtEpochMillis)
            }
        }
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY).use { db ->
            fun count(sql: String) = db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            assertEquals(1L, count("SELECT count(*) FROM matter_record"))
            assertEquals(committedCount, count("SELECT count(*) FROM execution_receipt"))
            assertEquals(committedCount, count("SELECT revision FROM matter_state WHERE singleton_id=1"))
        }
        baseline.filterKeys { it != GenerationStoreFiles.REALITY }.forEach { (name, expected) ->
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    fun exportProductExpenseEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-expense-enrollment", principal = null, productExpenseEnrollment = true,
    ) { seedProductExpense(it) }

    private fun seedProductExpense(file: Path) {
        // Build-only illustrative balance. No receipt, attempt or app grant is seeded.
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                db.execSQL("INSERT INTO finance_account VALUES ('p004d2-fixture-ars','Caja ficticia DEV','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('p004d2-fixture-ars','p004d2-fixture-opening',5000)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('p004d2-fixture-ars',5000,'CONFIRMED',4102401600000,'fixture-only')")
                db.execSQL("UPDATE finance_state SET revision=1 WHERE singleton_id=1")
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    fun exportProductIncomeEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-income-enrollment", principal = null, productIncomeEnrollment = true,
    ) { seedProductIncome(it) }

    private fun seedProductIncome(file: Path, currency: String = "ARS") {
        require(currency == "ARS" || currency == "USD")
        // Build-only illustrative balance. No receipt, attempt or app grant is seeded.
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                db.execSQL("INSERT INTO finance_account VALUES ('p0b-fixture-ars','Caja ficticia DEV','$currency','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('p0b-fixture-ars','p0b-fixture-opening',5000)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('p0b-fixture-ars',5000,'CONFIRMED',4102401600000,'fixture-only')")
                db.execSQL("UPDATE finance_state SET revision=1 WHERE singleton_id=1")
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    fun exportProductTransferEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-transfer-enrollment", principal = null, productTransferEnrollment = true,
    ) { seedProductTransfer(it) }

    private fun seedProductTransfer(file: Path) {
        // Build-only illustrative balance. No receipt, attempt or app grant is seeded.
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                db.execSQL("INSERT INTO finance_account VALUES ('p004d3-fixture-origin-ars','Caja origen DEV','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('p004d3-fixture-origin-ars','p004d3-fixture-opening',5000)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('p004d3-fixture-origin-ars',5000,'CONFIRMED',4102401600000,'fixture-only')")
                db.execSQL("INSERT INTO finance_account VALUES ('p004d3-fixture-destination-ars','Caja destino DEV','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('p004d3-fixture-destination-ars','p004d3-fixture-destination-opening',1000)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('p004d3-fixture-destination-ars',1000,'CONFIRMED',4102401600000,'fixture-only')")
                db.execSQL("UPDATE finance_state SET revision=2 WHERE singleton_id=1")
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    internal fun exportProductFinanceWriteEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-product-finance-write-enrollment", principal = null, productFinanceWriteEnrollment = true,
    ) {}

    @Test fun productFinanceWriteSeedIsSeparatePristineAndHasNoBusinessEffects() {
        val (f, pristine) = recipeImage("p004c1-write-seed", {}, productFinanceWriteEnrollment = true)
        val profile = Sql16DevSyntheticEnrollment
        val root = Files.move(pristine.root, pristine.root.resolveSibling(profile.PRODUCT_FINANCE_WRITE_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        assertEquals(profile.PRODUCT_FINANCE_WRITE_OPERATION, f.ticket.operation.value)
        assertEquals(profile.PRODUCT_FINANCE_WRITE_GENERATION, pointer.generationId.value)
        assertEquals(profile.PRODUCT_FINANCE_WRITE_SEQUENCE, pointer.sequence)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val predecessor = hardenP1OriginalSha256(f.root)
        val pin = p2CutoverOwner(image).use { profile.enrollFresh(root, it, expected) }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val reality = dir.resolve(GenerationStoreFiles.REALITY)
        for (name in GenerationStoreFiles.WORKSPACE_V2) assertTrue(Files.isRegularFile(dir.resolve(name)))
        p2CutoverOwner(image).use { o ->
            profile.verifyProductFinanceWriteSeed(root, o, expected, pin) { true }
            assertThrows(IllegalStateException::class.java) {
                profile.verifyProductFinanceWriteSeed(root, o, expected, pin) { false }
            }
            val drift = Sql16DevSyntheticEnrollment.Expected(expected.operation,
                pointer.copy(sequence = pointer.sequence + 1), expected.seal)
            assertThrows(IllegalStateException::class.java) {
                profile.verifyProductFinanceWriteSeed(root, o, drift, pin) { true }
            }
            val wrong = Sql16DevSyntheticEnrollment.Expected(MaintenanceOperationId(profile.PRODUCT_FINANCE_OPERATION),
                pointer, expected.seal)
            assertThrows(IllegalStateException::class.java) {
                profile.verifyProductFinanceWriteSeed(root, o, wrong, pin) { true }
            }
            val file = Files.copy(reality, sandbox.resolve("write-seed-evidence.db"))
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
                file.toString(), androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY,
            ).use { db ->
                for (table in listOf("finance_account", "finance_budget_limit", "finance_entry", "execution_receipt")) {
                    db.prepare("SELECT count(*) FROM $table").use {
                        check(it.step())
                        assertEquals(0L, it.getLong(0), table)
                    }
                }
            }
            // Same inode and size, changed bytes: an inode pin alone would not prove a pristine seed.
            val original = Files.readAllBytes(reality)
            val tampered = original.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
            Files.write(reality, tampered)
            assertThrows(IllegalStateException::class.java) {
                profile.verifyProductFinanceWriteSeed(root, o, expected, pin) { true }
            }
            assertTrue(Files.readAllBytes(reality).contentEquals(tampered))
            Files.write(reality, original)
            profile.verifyProductFinanceWriteSeed(root, o, expected, pin) { true }
        }
        assertEquals(predecessor, hardenP1OriginalSha256(f.root))
    }

    @Test fun productExactBudgetAcknowledgesOriginalAfterCommitInterruption() {
        productBudgetScenario(revoke = false)
    }

    @Test fun productExactBudgetRevocationAtCommitRollsBackMaterialEffect() {
        productBudgetScenario(revoke = true)
    }

    private fun productBudgetScenario(revoke: Boolean) {
        val (f, pristine) = recipeImage("p004c2-budget", {}, productFinanceWriteEnrollment = true)
        val profile = Sql16DevSyntheticEnrollment
        val root = Files.move(pristine.root, pristine.root.resolveSibling(profile.PRODUCT_FINANCE_WRITE_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, pointer, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { profile.enrollFresh(root, it, expected) }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val reality = dir.resolve(GenerationStoreFiles.REALITY)
        val otherStores = GenerationStoreFiles.WORKSPACE_V2.filter { it != GenerationStoreFiles.REALITY }
            .associateWith { Files.readAllBytes(dir.resolve(it)).toList() }
        val gate = SingleProcessMaterialWriteGate()
        val canonical = sandbox.resolve("product-workspace-canonical.db")
        val verifier = ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
        var sealed: Pair<String, Sql16DevProductFinanceBudgetHost.Proof>? = null
        var live = true
        val original = hardenP1OriginalSha256(f.root)
        ar.com.faro.v5.workspace.ConversationWorkspaceStore.withPlanVerifier(
            canonical.toString(), verifier, materialWriteGate = gate,
        ).use { workspace ->
            val chat = ConversationId("p004c2-canonical-chat")
            check(recipeSynchronous { workspace.createAndSelect(chat, 1L, IdempotencyKey("p004c2-chat")) }
                is ConversationSelectionResult.Saved)
            fun act(
                action: Sql16DevProductFinanceBudgetHost.Gesture,
                previous: Sql16DevProductFinanceBudgetHost.Display? = null,
                failFollowingCommit: Boolean = false,
            ) = gate.withQuiescedMaterialWrites {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactFinanceBudgetFixture(expected, pin, workspace, "canonical-workspace-1",
                        action, previous,
                        { file -> sealed?.let { (expectedFile, proof) -> check(file == expectedFile); proof } },
                        { file, proof -> check(sealed == null); sealed = file to proof },
                        { live }, ar.com.faro.v5.kernel.contracts.ProductChatCommitFence { commit ->
                            if (revoke && action == Sql16DevProductFinanceBudgetHost.Gesture.APPLY && sealed != null)
                                live = false
                            check(live)
                            commit()
                        },
                    ) {
                        if (failFollowingCommit) error("p004c2 interrupted after Reality COMMIT")
                    }
                }
            }
            val first = checkNotNull(act(Sql16DevProductFinanceBudgetHost.Gesture.OPEN))
            assertEquals(ConversationPlanReviewState.PENDING, first.state)
            assertNull(act(Sql16DevProductFinanceBudgetHost.Gesture.APPLY, first))
            val approved = checkNotNull(act(Sql16DevProductFinanceBudgetHost.Gesture.APPROVE, first))
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            if (revoke) {
                assertThrows(IllegalStateException::class.java) {
                    act(Sql16DevProductFinanceBudgetHost.Gesture.APPLY, approved)
                }
                live = true
                assertNull(act(Sql16DevProductFinanceBudgetHost.Gesture.RECOVER))
                assertNull(act(Sql16DevProductFinanceBudgetHost.Gesture.APPLY, approved))
            } else {
                val error = assertThrows(IllegalStateException::class.java) {
                    act(Sql16DevProductFinanceBudgetHost.Gesture.APPLY, approved, failFollowingCommit = true)
                }
                assertEquals("p004c2 interrupted after Reality COMMIT", error.message)
                val notAcknowledged = checkNotNull(act(Sql16DevProductFinanceBudgetHost.Gesture.OPEN))
                assertEquals(ConversationPlanReviewState.APPLYING, notAcknowledged.state)
                assertNull(notAcknowledged.receiptId)
                assertNull(act(Sql16DevProductFinanceBudgetHost.Gesture.APPLY, approved))
                val recovered = checkNotNull(act(Sql16DevProductFinanceBudgetHost.Gesture.RECOVER))
                assertEquals(ConversationPlanReviewState.COMMITTED, recovered.state)
                assertEquals(checkNotNull(sealed).second.receipt, recovered.receiptId)
                assertEquals(recovered, act(Sql16DevProductFinanceBudgetHost.Gesture.RECOVER))
                val originalProof = checkNotNull(sealed)
                sealed = originalProof.first to originalProof.second.copy(receipt = "foreign-receipt")
                assertNull(act(Sql16DevProductFinanceBudgetHost.Gesture.RECOVER))
                sealed = originalProof
            }
        }
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            reality.toString(), androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY,
        ).use { db ->
            for (table in listOf("finance_budget_limit", "execution_receipt"))
                db.prepare("SELECT count(*) FROM $table").use { stmt ->
                    assertTrue(stmt.step()); assertEquals(if (revoke) 0L else 1L, stmt.getLong(0), table)
                }
            for (table in listOf("finance_account", "finance_entry", "finance_transfer", "reality_outbox"))
                db.prepare("SELECT count(*) FROM $table").use { stmt ->
                    assertTrue(stmt.step()); assertEquals(0L, stmt.getLong(0), table)
                }
        }
        for ((name, bytes) in otherStores) assertEquals(bytes, Files.readAllBytes(dir.resolve(name)).toList())
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun productExactAccountDiscardsWithoutWriting() = productExactAccountScenario("discard")
    @Test fun productExactAccountRecoversOriginalZeroOpeningCommit() = productExactAccountScenario("recover")
    @Test fun productExactAccountRevocationRollsBackBeforeCommit() = productExactAccountScenario("revoke")
    @Test fun productExactAccountRejectsForeignProfileAndReplacedFile() = productExactAccountScenario("replace")

    private fun productExactAccountScenario(mode: String) {
        val (f, pristine) = recipeImage("p004d1a-$mode", {})
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-p004d1a-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            hex(digest(Files.readAllBytes(dir.resolve(it))))
        }
        val source = hardenP1OriginalSha256(f.root)
        fun counts(sql: String, pristineProbe: Boolean = false): Long {
            val path = if (pristineProbe) {
                for (suffix in listOf("-wal", "-shm", "-journal"))
                    check(Files.notExists(file.resolveSibling(file.fileName.toString() + suffix), NOFOLLOW_LINKS))
                file.toUri().toString() + "?mode=ro&immutable=1"
            } else file.toString()
            val mode = androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or
                (if (pristineProbe) androidx.sqlite.driver.bundled.SQLITE_OPEN_URI else 0)
            return androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path, mode).use { db ->
                db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            }
        }
        val revision = counts("SELECT revision FROM finance_state WHERE singleton_id=1", pristineProbe = true)
        val accounts = counts("SELECT count(*) FROM finance_account", pristineProbe = true)
        val openings = counts("SELECT count(*) FROM finance_account_opening", pristineProbe = true)
        val confirmations = counts("SELECT count(*) FROM finance_opening_confirmation", pristineProbe = true)
        val command = ar.com.faro.v5.owner.finance.api.FinanceAccountCreate(
            ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("p004d1a-cuenta-ars"),
            ar.com.faro.v5.owner.finance.api.FinanceAccountDisplayName.of("Cuenta sintética DEV"),
            ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS"),
            ar.com.faro.v5.owner.finance.api.FinanceAccountNature.CASH,
        )
        var live = true
        var witness: Pair<String, Sql16DevProductFinanceAccountHost.Proof>? = null
        val grant = Sql16DevProductFinanceAccountHost.Grant("p004d1a-dev-principal", 12L, command, revision) { live }
        assertThrows(IllegalArgumentException::class.java) { grant.copy(command = command.copy(openingBalanceMinor = 1L)) }
        Sql16DevProductFinanceAccountHost.CanonicalWorkspace.openFresh(
            sandbox.resolve("p004d1a-canonical-workspace.db"),
        ).use { workspace ->
            val chat = ConversationId("p004d1a-canonical-chat")
            workspace.exclusively { store ->
                check(recipeSynchronous { store.createAndSelect(chat, 1L, IdempotencyKey("p004d1a-chat")) }
                    is ConversationSelectionResult.Saved)
            }
            fun act(action: Sql16DevProductFinanceAccountHost.Gesture,
                previous: Sql16DevProductFinanceAccountHost.Display? = null,
                caller: Sql16DevProductFinanceAccountHost.Grant = grant,
                active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false,
            ) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactFinanceAccountFoundation(image, f.ticket.operation, active, pin, baseline, workspace,
                        "p004d1a-workspace", caller, action, previous,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductFinanceAccountHost.Gesture.APPLY &&
                                witness != null) live = false
                            check(live)
                            commit()
                        },
                    ) { if (interrupt) error("p004d1a interrupted after SQLite COMMIT") }
                }
            }
            val open = Sql16DevProductFinanceAccountHost.Gesture.OPEN
            val apply = Sql16DevProductFinanceAccountHost.Gesture.APPLY
            val recover = Sql16DevProductFinanceAccountHost.Gesture.RECOVER
            val pending = checkNotNull(act(open))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertNull(act(apply, pending))
            if (mode == "discard") {
                workspace.exclusively { store ->
                    val second = ConversationId("p004d1a-other-chat")
                    check(recipeSynchronous { store.createAndSelect(second, 2L, IdempotencyKey("p004d1a-select-b")) }
                        is ConversationSelectionResult.Saved)
                    check(recipeSynchronous { store.select(chat, IdempotencyKey("p004d1a-return-a")) }
                        is ConversationSelectionResult.Saved)
                }
                assertNull(act(Sql16DevProductFinanceAccountHost.Gesture.APPROVE, pending))
                val fresh = checkNotNull(act(open))
                val discarded = checkNotNull(act(Sql16DevProductFinanceAccountHost.Gesture.DISCARD, fresh))
                assertEquals(ConversationPlanReviewState.DISCARDED, discarded.state)
                assertNull(act(apply, discarded))
                assertNull(witness)
            } else {
                val approved = checkNotNull(act(Sql16DevProductFinanceAccountHost.Gesture.APPROVE, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                assertNull(act(apply, approved, caller = grant.copy(principal = "foreign")))
                if (mode == "replace") {
                    val unselectedSequence = pointer.sequence + 1L
                    val missing = assertThrows(java.nio.file.NoSuchFileException::class.java) {
                        act(apply, approved, active = ActiveGenerationPointer(unselectedSequence, pointer.generationId))
                    }
                    val expectedMissing = "active-" + unselectedSequence.toString().padStart(20, '0') + ".bin"
                    assertEquals(expectedMissing, Path.of(missing.file).fileName.toString())
                    val original = Files.move(file, sandbox.resolve("p004d1a-held-original-reality.db"))
                    Files.copy(original, file)
                    try {
                        val denied = assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                        assertEquals("DEV SQL16 material pin identity differs", denied.message)
                    } finally {
                        Files.delete(file)
                        Files.move(original, file)
                    }
                    assertNull(witness)
                } else if (mode == "revoke") {
                    assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                    live = true
                    checkNotNull(witness)
                    assertNull(act(recover))
                    assertNull(act(apply, approved))
                } else {
                    val failure = assertThrows(IllegalStateException::class.java) { act(apply, approved, interrupt = true) }
                    assertEquals("p004d1a interrupted after SQLite COMMIT", failure.message)
                    assertNull(act(apply, approved))
                    assertNull(act(recover, caller = grant.copy(epoch = grant.epoch + 1L)))
                    val original = checkNotNull(witness)
                    witness = original.first to original.second.copy(receipt = "p004c2-foreign-receipt")
                    assertNull(act(recover))
                    witness = original
                    val result = checkNotNull(act(recover))
                    assertEquals(ConversationPlanReviewState.COMMITTED, result.state)
                    assertEquals(original.second.receipt, result.receiptId)
                    assertEquals(result, act(recover))
                }
            }
        }
        val changes = if (mode == "recover") 1L else 0L
        assertEquals(accounts + changes, counts("SELECT count(*) FROM finance_account"))
        assertEquals(openings, counts("SELECT count(*) FROM finance_account_opening"))
        assertEquals(revision + changes, counts("SELECT revision FROM finance_state WHERE singleton_id=1"))
        assertEquals(confirmations + changes, counts("SELECT count(*) FROM finance_opening_confirmation"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_account WHERE account_id='p004d1a-cuenta-ars' AND currency_code='ARS'"))
        if (changes != 0L) {
            val receipt = checkNotNull(witness).second.receipt
            check(receipt.matches(Regex("[a-zA-Z0-9_-]+")))
            assertEquals(1L, counts("SELECT count(*) FROM finance_opening_confirmation " +
                "WHERE account_id='p004d1a-cuenta-ars' AND amount_minor=0 AND confirmation_state='CONFIRMED' " +
                "AND provenance='p004d1a-review-receipt:$receipt'"))
        }
        assertEquals(changes, counts("SELECT count(*) FROM execution_receipt"))
        assertEquals(changes, counts("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        for (table in listOf("finance_entry", "finance_transfer", "finance_budget_limit", "reality_outbox"))
            assertEquals(0L, counts("SELECT count(*) FROM $table"), table)
        for ((name, expected) in baseline) if (name != GenerationStoreFiles.REALITY)
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        assertEquals(source, hardenP1OriginalSha256(f.root))
    }

    @Test fun productExactExpenseDiscardsWithoutWriting() = productExactExpenseScenario("discard")
    @Test fun productExactExpenseRecoversOriginalCommit() = productExactExpenseScenario("recover")
    @Test fun productExactExpenseRevocationRollsBackBeforeCommit() = productExactExpenseScenario("revoke")
    @Test fun productExactExpenseRejectsForeignProfileAndReplacedFile() = productExactExpenseScenario("replace")

    private fun productExactExpenseScenario(mode: String) {
        val (f, pristine) = recipeImage("p004d2-$mode", ::seedProductExpense, productExpenseEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-p004d2-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            hex(digest(Files.readAllBytes(dir.resolve(it))))
        }
        val source = hardenP1OriginalSha256(f.root)
        fun counts(sql: String, pristineProbe: Boolean = false): Long {
            val path = if (pristineProbe) {
                for (suffix in listOf("-wal", "-shm", "-journal"))
                    check(Files.notExists(file.resolveSibling(file.fileName.toString() + suffix), NOFOLLOW_LINKS))
                file.toUri().toString() + "?mode=ro&immutable=1"
            } else file.toString()
            val mode = androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or
                (if (pristineProbe) androidx.sqlite.driver.bundled.SQLITE_OPEN_URI else 0)
            return androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path, mode).use { db ->
                db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            }
        }
        val revision = counts("SELECT revision FROM finance_state WHERE singleton_id=1", pristineProbe = true)
        val accounts = counts("SELECT count(*) FROM finance_account", pristineProbe = true)
        val openings = counts("SELECT count(*) FROM finance_account_opening", pristineProbe = true)
        val confirmations = counts("SELECT count(*) FROM finance_opening_confirmation", pristineProbe = true)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceExpenseAdmission.exactCommand()
        var live = true
        var witness: Pair<String, Sql16DevProductFinanceExpenseHost.Proof>? = null
        val grant = Sql16DevProductFinanceExpenseHost.Grant("p004d2-dev-principal", 12L, command, revision) { live }
        for (altered in listOf(
            command.copy(amountMinor = 1235L),
            command.copy(kind = ar.com.faro.v5.owner.finance.api.FinanceEntryKind.INCOME),
            command.copy(accountId = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("other-account")),
            command.copy(concept = ar.com.faro.v5.owner.finance.api.FinanceEntryConcept.of("other concept")),
        )) assertThrows(IllegalArgumentException::class.java) { grant.copy(command = altered) }
        assertThrows(IllegalArgumentException::class.java) { grant.copy(expectedRevision = revision + 1) }
        Sql16DevProductFinanceExpenseHost.CanonicalWorkspace.openFresh(
            sandbox.resolve("p004d2-canonical-workspace.db"),
        ).use { workspace ->
            val chat = ConversationId("p004d2-canonical-chat")
            workspace.exclusively { store ->
                check(recipeSynchronous { store.createAndSelect(chat, 1L, IdempotencyKey("p004d2-chat")) }
                    is ConversationSelectionResult.Saved)
            }
            fun act(action: Sql16DevProductFinanceExpenseHost.Gesture,
                previous: Sql16DevProductFinanceExpenseHost.Display? = null,
                caller: Sql16DevProductFinanceExpenseHost.Grant = grant,
                active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false,
            ) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactFinanceExpenseFoundation(image, f.ticket.operation, active, pin, baseline, workspace,
                        "p004d2-workspace", caller, action, previous,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductFinanceExpenseHost.Gesture.APPLY &&
                                witness != null) live = false
                            check(live)
                            commit()
                        },
                    ) { if (interrupt) error("p004d2 interrupted after SQLite COMMIT") }
                }
            }
            val open = Sql16DevProductFinanceExpenseHost.Gesture.OPEN
            val apply = Sql16DevProductFinanceExpenseHost.Gesture.APPLY
            val recover = Sql16DevProductFinanceExpenseHost.Gesture.RECOVER
            val pending = checkNotNull(act(open))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertNull(act(apply, pending))
            if (mode == "discard") {
                workspace.exclusively { store ->
                    val second = ConversationId("p004d2-other-chat")
                    check(recipeSynchronous { store.createAndSelect(second, 2L, IdempotencyKey("p004d2-select-b")) }
                        is ConversationSelectionResult.Saved)
                    check(recipeSynchronous { store.select(chat, IdempotencyKey("p004d2-return-a")) }
                        is ConversationSelectionResult.Saved)
                }
                assertNull(act(Sql16DevProductFinanceExpenseHost.Gesture.APPROVE, pending))
                val fresh = checkNotNull(act(open))
                val discarded = checkNotNull(act(Sql16DevProductFinanceExpenseHost.Gesture.DISCARD, fresh))
                assertEquals(ConversationPlanReviewState.DISCARDED, discarded.state)
                assertNull(act(apply, discarded))
                assertNull(witness)
            } else {
                val approved = checkNotNull(act(Sql16DevProductFinanceExpenseHost.Gesture.APPROVE, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                assertNull(act(apply, approved, caller = grant.copy(principal = "foreign")))
                if (mode == "replace") {
                    val unselectedSequence = pointer.sequence + 1L
                    val missing = assertThrows(java.nio.file.NoSuchFileException::class.java) {
                        act(apply, approved, active = ActiveGenerationPointer(unselectedSequence, pointer.generationId))
                    }
                    val expectedMissing = "active-" + unselectedSequence.toString().padStart(20, '0') + ".bin"
                    assertEquals(expectedMissing, Path.of(missing.file).fileName.toString())
                    val original = Files.move(file, sandbox.resolve("p004d2-held-original-reality.db"))
                    Files.copy(original, file)
                    try {
                        val denied = assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                        assertEquals("DEV SQL16 material pin identity differs", denied.message)
                    } finally {
                        Files.delete(file)
                        Files.move(original, file)
                    }
                    assertNull(witness)
                } else if (mode == "revoke") {
                    assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                    live = true
                    checkNotNull(witness)
                    assertNull(act(recover))
                    assertNull(act(apply, approved))
                } else {
                    val failure = assertThrows(IllegalStateException::class.java) { act(apply, approved, interrupt = true) }
                    assertEquals("p004d2 interrupted after SQLite COMMIT", failure.message)
                    assertNull(act(apply, approved))
                    assertNull(act(recover, caller = grant.copy(epoch = grant.epoch + 1L)))
                    val original = checkNotNull(witness)
                    witness = original.first to original.second.copy(receipt = "p004c2-foreign-receipt")
                    assertNull(act(recover))
                    witness = original
                    val result = checkNotNull(act(recover))
                    assertEquals(ConversationPlanReviewState.COMMITTED, result.state)
                    assertEquals(original.second.receipt, result.receiptId)
                    assertEquals(result, act(recover))
                }
            }
        }
        val changes = if (mode == "recover") 1L else 0L
        assertEquals(accounts, counts("SELECT count(*) FROM finance_account"))
        assertEquals(openings, counts("SELECT count(*) FROM finance_account_opening"))
        assertEquals(revision + changes, counts("SELECT revision FROM finance_state WHERE singleton_id=1"))
        assertEquals(confirmations, counts("SELECT count(*) FROM finance_opening_confirmation"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry WHERE entry_id='p004d2-single-expense' " +
            "AND account_id='p004d2-fixture-ars' AND amount_minor=1234 AND kind='EXPENSE' " +
            "AND currency_code='ARS' AND concept='Gasto ficticio DEV' AND category='prueba-dev' " +
            "AND effective_at_epoch_millis=4102488000000 AND recorded_at_epoch_millis=4102488000000 " +
            "AND provenance_label='p004d2-dev-fixture'"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry"))
        assertEquals(changes, counts("SELECT count(*) FROM execution_receipt"))
        assertEquals(changes, counts("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        for (table in listOf("finance_transfer", "finance_budget_limit", "reality_outbox"))
            assertEquals(0L, counts("SELECT count(*) FROM $table"), table)
        for ((name, expected) in baseline) if (name != GenerationStoreFiles.REALITY)
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        assertEquals(source, hardenP1OriginalSha256(f.root))
    }

    @Test fun productExactIncomeDiscardsWithoutWriting() = productExactIncomeScenario("discard")
    @Test fun productExactIncomeRecoversOriginalCommit() = productExactIncomeScenario("recover")
    @Test fun productExactIncomeRevocationRollsBackBeforeCommit() = productExactIncomeScenario("revoke")
    @Test fun productExactIncomeRejectsForeignProfileAndReplacedFile() = productExactIncomeScenario("replace")

    @Test fun productExactIncomeRejectsWrongCurrency() = productExactIncomeScenario("currency")

    private fun productExactIncomeScenario(mode: String) {
        val (f, pristine) = recipeImage("p0b-$mode", { seedProductIncome(it, if (mode == "currency") "USD" else "ARS") },
            productIncomeEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-p0b-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            hex(digest(Files.readAllBytes(dir.resolve(it))))
        }
        val source = hardenP1OriginalSha256(f.root)
        fun counts(sql: String, pristineProbe: Boolean = false): Long {
            val path = if (pristineProbe) {
                for (suffix in listOf("-wal", "-shm", "-journal"))
                    check(Files.notExists(file.resolveSibling(file.fileName.toString() + suffix), NOFOLLOW_LINKS))
                file.toUri().toString() + "?mode=ro&immutable=1"
            } else file.toString()
            val mode = androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or
                (if (pristineProbe) androidx.sqlite.driver.bundled.SQLITE_OPEN_URI else 0)
            return androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path, mode).use { db ->
                db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            }
        }
        val revision = counts("SELECT revision FROM finance_state WHERE singleton_id=1", pristineProbe = true)
        val accounts = counts("SELECT count(*) FROM finance_account", pristineProbe = true)
        val openings = counts("SELECT count(*) FROM finance_account_opening", pristineProbe = true)
        val confirmations = counts("SELECT count(*) FROM finance_opening_confirmation", pristineProbe = true)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceIncomeAdmission.exactCommand()
        var live = true
        var witness: Pair<String, Sql16DevProductFinanceIncomeHost.Proof>? = null
        val grant = Sql16DevProductFinanceIncomeHost.Grant("p0b-dev-principal", 12L, command, revision) { live }
        for (altered in listOf(
            command.copy(amountMinor = 1235L),
            command.copy(kind = ar.com.faro.v5.owner.finance.api.FinanceEntryKind.EXPENSE),
            command.copy(accountId = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("other-account")),
            command.copy(concept = ar.com.faro.v5.owner.finance.api.FinanceEntryConcept.of("other concept")),
        )) assertThrows(IllegalArgumentException::class.java) { grant.copy(command = altered) }
        assertThrows(IllegalArgumentException::class.java) { grant.copy(expectedRevision = revision + 1) }
        Sql16DevProductFinanceIncomeHost.CanonicalWorkspace.openFresh(
            sandbox.resolve("p0b-canonical-workspace.db"),
        ).use { workspace ->
            val chat = ConversationId("p0b-canonical-chat")
            workspace.exclusively { store ->
                check(recipeSynchronous { store.createAndSelect(chat, 1L, IdempotencyKey("p0b-chat")) }
                    is ConversationSelectionResult.Saved)
            }
            fun act(action: Sql16DevProductFinanceIncomeHost.Gesture,
                previous: Sql16DevProductFinanceIncomeHost.Display? = null,
                caller: Sql16DevProductFinanceIncomeHost.Grant = grant,
                active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false,
            ) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactFinanceIncomeFoundation(image, f.ticket.operation, active, pin, baseline, workspace,
                        "p0b-workspace", caller, action, previous,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductFinanceIncomeHost.Gesture.APPLY &&
                                witness != null) live = false
                            check(live)
                            commit()
                        },
                    ) { if (interrupt) error("p0b interrupted after SQLite COMMIT") }
                }
            }
            val open = Sql16DevProductFinanceIncomeHost.Gesture.OPEN
            val apply = Sql16DevProductFinanceIncomeHost.Gesture.APPLY
            val recover = Sql16DevProductFinanceIncomeHost.Gesture.RECOVER
            val pending = checkNotNull(act(open))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertNull(act(apply, pending))
            if (mode == "discard") {
                workspace.exclusively { store ->
                    val second = ConversationId("p0b-other-chat")
                    check(recipeSynchronous { store.createAndSelect(second, 2L, IdempotencyKey("p0b-select-b")) }
                        is ConversationSelectionResult.Saved)
                    check(recipeSynchronous { store.select(chat, IdempotencyKey("p0b-return-a")) }
                        is ConversationSelectionResult.Saved)
                }
                assertNull(act(Sql16DevProductFinanceIncomeHost.Gesture.APPROVE, pending))
                val fresh = checkNotNull(act(open))
                val discarded = checkNotNull(act(Sql16DevProductFinanceIncomeHost.Gesture.DISCARD, fresh))
                assertEquals(ConversationPlanReviewState.DISCARDED, discarded.state)
                assertNull(act(apply, discarded))
                assertNull(witness)
            } else {
                val approved = checkNotNull(act(Sql16DevProductFinanceIncomeHost.Gesture.APPROVE, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                assertNull(act(apply, approved, caller = grant.copy(principal = "foreign")))
                if (mode == "currency") {
                    assertNull(act(apply, approved))
                    assertNull(witness)
                    assertNull(act(recover))
                } else if (mode == "replace") {
                    val unselectedSequence = pointer.sequence + 1L
                    assertThrows(IllegalStateException::class.java) {
                        act(apply, approved, active = ActiveGenerationPointer(unselectedSequence, pointer.generationId))
                    }
                    assertThrows(IllegalStateException::class.java) {
                        act(apply, approved, active = ActiveGenerationPointer(pointer.sequence,
                            StorageGenerationId(Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_GENERATION)))
                    }
                    val original = Files.move(file, sandbox.resolve("p0b-held-original-reality.db"))
                    Files.copy(original, file)
                    try {
                        val denied = assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                        assertEquals("DEV SQL16 material pin identity differs", denied.message)
                    } finally {
                        Files.delete(file)
                        Files.move(original, file)
                    }
                    assertNull(witness)
                } else if (mode == "revoke") {
                    assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                    live = true
                    checkNotNull(witness)
                    assertNull(act(recover))
                    assertNull(act(apply, approved))
                } else {
                    val failure = assertThrows(IllegalStateException::class.java) { act(apply, approved, interrupt = true) }
                    assertEquals("p0b interrupted after SQLite COMMIT", failure.message)
                    assertNull(act(apply, approved))
                    assertNull(act(recover, caller = grant.copy(epoch = grant.epoch + 1L)))
                    val original = checkNotNull(witness)
                    witness = original.first to original.second.copy(receipt = "p004c2-foreign-receipt")
                    assertNull(act(recover))
                    witness = original
                    val result = checkNotNull(act(recover))
                    assertEquals(ConversationPlanReviewState.COMMITTED, result.state)
                    assertEquals(original.second.receipt, result.receiptId)
                    assertEquals(result, act(recover))
                }
            }
        }
        val changes = if (mode == "recover") 1L else 0L
        assertEquals(accounts, counts("SELECT count(*) FROM finance_account"))
        assertEquals(openings, counts("SELECT count(*) FROM finance_account_opening"))
        assertEquals(revision + changes, counts("SELECT revision FROM finance_state WHERE singleton_id=1"))
        assertEquals(confirmations, counts("SELECT count(*) FROM finance_opening_confirmation"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry WHERE entry_id='p0b-single-income' " +
            "AND account_id='p0b-fixture-ars' AND amount_minor=1234 AND kind='INCOME' " +
            "AND currency_code='ARS' AND concept='Ingreso ficticio DEV' AND category='prueba-dev' " +
            "AND effective_at_epoch_millis=4102488000000 AND recorded_at_epoch_millis=4102488000000 " +
            "AND provenance_label='p0b-dev-fixture'"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry"))
        assertEquals(changes, counts("SELECT count(*) FROM execution_receipt"))
        assertEquals(changes, counts("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        for (table in listOf("finance_transfer", "finance_budget_limit", "reality_outbox"))
            assertEquals(0L, counts("SELECT count(*) FROM $table"), table)
        for ((name, expected) in baseline) if (name != GenerationStoreFiles.REALITY)
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        assertEquals(source, hardenP1OriginalSha256(f.root))
    }

    @Test fun productExactTransferDiscardsWithoutWriting() = productExactTransferScenario("discard")
    @Test fun productExactTransferRecoversOriginalCommit() = productExactTransferScenario("recover")
    @Test fun productExactTransferRevocationRollsBackBeforeCommit() = productExactTransferScenario("revoke")
    @Test fun productExactTransferRejectsForeignProfileAndReplacedFile() = productExactTransferScenario("replace")

    @Test fun productExactTransferCreditFailureRollsBackDebit() = productExactTransferScenario("credit-failure")

    private fun productExactTransferScenario(mode: String) {
        val (f, pristine) = recipeImage("p004d3-$mode", { file ->
            seedProductTransfer(file)
            if (mode == "credit-failure") androidx.sqlite.driver.bundled.BundledSQLiteDriver()
                .open(file.toString()).use { db ->
                    // This trigger exists only in this authenticated JVM failure fixture.
                    db.execSQL("""
                        CREATE TRIGGER p004d3_fail_fixture_credit BEFORE INSERT ON finance_entry
                        WHEN NEW.kind='INCOME' AND NEW.provenance_label='transfer:p004d3-single-transfer'
                        BEGIN
                            SELECT CASE WHEN NOT EXISTS(
                                SELECT 1 FROM finance_entry WHERE kind='EXPENSE'
                                AND provenance_label='transfer:p004d3-single-transfer'
                            ) THEN RAISE(ABORT,'fixture credit must follow debit')
                            ELSE RAISE(ABORT,'fixture credit failed after debit') END;
                        END
                    """.trimIndent())
                }
        }, productTransferEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling("faro-p2-sql16-p004d3-$mode"))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val pointer = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val pin = p2CutoverOwner(image).use { o ->
            assertEquals(pointer, o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected)
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            o.materialTargetPinDevOnly(image, f.ticket.operation, pointer)
        }
        val dir = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
        val file = dir.resolve(GenerationStoreFiles.REALITY)
        val baseline = GenerationStoreFiles.WORKSPACE_V2.associateWith {
            hex(digest(Files.readAllBytes(dir.resolve(it))))
        }
        val source = hardenP1OriginalSha256(f.root)
        fun counts(sql: String, pristineProbe: Boolean = false): Long {
            val path = if (pristineProbe) {
                for (suffix in listOf("-wal", "-shm", "-journal"))
                    check(Files.notExists(file.resolveSibling(file.fileName.toString() + suffix), NOFOLLOW_LINKS))
                file.toUri().toString() + "?mode=ro&immutable=1"
            } else file.toString()
            val mode = androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or
                (if (pristineProbe) androidx.sqlite.driver.bundled.SQLITE_OPEN_URI else 0)
            return androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path, mode).use { db ->
                db.prepare(sql).use { st -> check(st.step()); st.getLong(0) }
            }
        }
        val revision = counts("SELECT revision FROM finance_state WHERE singleton_id=1", pristineProbe = true)
        val accounts = counts("SELECT count(*) FROM finance_account", pristineProbe = true)
        val openings = counts("SELECT count(*) FROM finance_account_opening", pristineProbe = true)
        val confirmations = counts("SELECT count(*) FROM finance_opening_confirmation", pristineProbe = true)
        val command = ar.com.faro.v5.store.reality.Sql16DevFinanceTransferAdmission.exactCommand()
        var live = true
        var witness: Pair<String, Sql16DevProductFinanceTransferHost.Proof>? = null
        val grant = Sql16DevProductFinanceTransferHost.Grant("p004d3-dev-principal", 12L, command, revision) { live }
        for (altered in listOf(
            command.copy(amountMinor = 851L),
            command.copy(currency = ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("USD")),
            command.copy(toAccountId = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("other-account")),
            command.copy(balanceWarningAccepted = true),
            command.copy(concept = ar.com.faro.v5.owner.finance.api.FinanceEntryConcept.of("other concept")),
        )) assertThrows(IllegalArgumentException::class.java) { grant.copy(command = altered) }
        assertThrows(IllegalArgumentException::class.java) { grant.copy(expectedRevision = revision + 1) }
        Sql16DevProductFinanceTransferHost.CanonicalWorkspace.openFresh(
            sandbox.resolve("p004d3-canonical-workspace.db"),
        ).use { workspace ->
            val chat = ConversationId("p004d3-canonical-chat")
            workspace.exclusively { store ->
                check(recipeSynchronous { store.createAndSelect(chat, 1L, IdempotencyKey("p004d3-chat")) }
                    is ConversationSelectionResult.Saved)
            }
            fun act(action: Sql16DevProductFinanceTransferHost.Gesture,
                previous: Sql16DevProductFinanceTransferHost.Display? = null,
                caller: Sql16DevProductFinanceTransferHost.Grant = grant,
                active: ActiveGenerationPointer = pointer,
                interrupt: Boolean = false,
            ) = workspace.exclusively {
                p2CutoverOwner(image).use { owner ->
                    owner.productExactFinanceTransferFoundation(image, f.ticket.operation, active, pin, baseline, workspace,
                        "p004d3-workspace", caller, action, previous,
                        { site -> witness?.let { (expected, proof) -> check(site == expected); proof } },
                        { site, proof -> check(witness == null); witness = site to proof },
                        ProductChatCommitFence { commit ->
                            if (mode == "revoke" && action == Sql16DevProductFinanceTransferHost.Gesture.APPLY &&
                                witness != null) live = false
                            check(live)
                            commit()
                        },
                    ) { if (interrupt) error("p004d3 interrupted after SQLite COMMIT") }
                }
            }
            val open = Sql16DevProductFinanceTransferHost.Gesture.OPEN
            val apply = Sql16DevProductFinanceTransferHost.Gesture.APPLY
            val recover = Sql16DevProductFinanceTransferHost.Gesture.RECOVER
            val pending = checkNotNull(act(open))
            assertEquals(ConversationPlanReviewState.PENDING, pending.state)
            assertNull(act(apply, pending))
            if (mode == "discard") {
                workspace.exclusively { store ->
                    val second = ConversationId("p004d3-other-chat")
                    check(recipeSynchronous { store.createAndSelect(second, 2L, IdempotencyKey("p004d3-select-b")) }
                        is ConversationSelectionResult.Saved)
                    check(recipeSynchronous { store.select(chat, IdempotencyKey("p004d3-return-a")) }
                        is ConversationSelectionResult.Saved)
                }
                assertNull(act(Sql16DevProductFinanceTransferHost.Gesture.APPROVE, pending))
                val fresh = checkNotNull(act(open))
                val discarded = checkNotNull(act(Sql16DevProductFinanceTransferHost.Gesture.DISCARD, fresh))
                assertEquals(ConversationPlanReviewState.DISCARDED, discarded.state)
                assertNull(act(apply, discarded))
                assertNull(witness)
            } else {
                val approved = checkNotNull(act(Sql16DevProductFinanceTransferHost.Gesture.APPROVE, pending))
                assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
                assertNull(act(apply, approved, caller = grant.copy(principal = "foreign")))
                if (mode == "replace") {
                    val unselectedSequence = pointer.sequence + 1L
                    val missing = assertThrows(java.nio.file.NoSuchFileException::class.java) {
                        act(apply, approved, active = ActiveGenerationPointer(unselectedSequence, pointer.generationId))
                    }
                    val expectedMissing = "active-" + unselectedSequence.toString().padStart(20, '0') + ".bin"
                    assertEquals(expectedMissing, Path.of(missing.file).fileName.toString())
                    val original = Files.move(file, sandbox.resolve("p004d3-held-original-reality.db"))
                    Files.copy(original, file)
                    try {
                        val denied = assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                        assertEquals("DEV SQL16 material pin identity differs", denied.message)
                    } finally {
                        Files.delete(file)
                        Files.move(original, file)
                    }
                    assertNull(witness)
                } else if (mode == "credit-failure") {
                    val observed = act(apply, approved)
                    assertEquals(ConversationPlanReviewState.RECOVERING_UNKNOWN, observed?.state)
                    assertNull(witness)
                    // PREPARED is durable outside the rolled-back material transaction.
                    // Absent a commit witness, the pinned seed no longer authorizes a mount.
                    assertThrows(IllegalStateException::class.java) { act(recover) }
                    assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                    assertEquals(1L, counts("SELECT count(*) FROM apply_attempt WHERE state='PREPARED'"))
                } else if (mode == "revoke") {
                    assertThrows(IllegalStateException::class.java) { act(apply, approved) }
                    live = true
                    checkNotNull(witness)
                    assertNull(act(recover))
                    assertNull(act(apply, approved))
                } else {
                    val failure = assertThrows(IllegalStateException::class.java) { act(apply, approved, interrupt = true) }
                    assertEquals("p004d3 interrupted after SQLite COMMIT", failure.message)
                    assertNull(act(apply, approved))
                    assertNull(act(recover, caller = grant.copy(epoch = grant.epoch + 1L)))
                    val original = checkNotNull(witness)
                    witness = original.first to original.second.copy(receipt = "p004c2-foreign-receipt")
                    assertNull(act(recover))
                    witness = original
                    val result = checkNotNull(act(recover))
                    assertEquals(ConversationPlanReviewState.COMMITTED, result.state)
                    assertEquals(original.second.receipt, result.receiptId)
                    assertEquals(result, act(recover))
                }
            }
        }
        val changes = if (mode == "recover") 1L else 0L
        assertEquals(accounts, counts("SELECT count(*) FROM finance_account"))
        assertEquals(openings, counts("SELECT count(*) FROM finance_account_opening"))
        assertEquals(revision + 2L * changes, counts("SELECT revision FROM finance_state WHERE singleton_id=1"))
        assertEquals(confirmations, counts("SELECT count(*) FROM finance_opening_confirmation"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry WHERE account_id='p004d3-fixture-origin-ars' " +
            "AND amount_minor=850 AND kind='EXPENSE' AND currency_code='ARS' AND provenance_label='transfer:p004d3-single-transfer'"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_entry WHERE account_id='p004d3-fixture-destination-ars' " +
            "AND amount_minor=850 AND kind='INCOME' AND currency_code='ARS' AND provenance_label='transfer:p004d3-single-transfer'"))
        assertEquals(changes * 2L, counts("SELECT count(*) FROM finance_entry"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_transfer t " +
            "JOIN finance_entry d ON d.entry_id=t.debit_entry_id JOIN finance_entry c ON c.entry_id=t.credit_entry_id " +
            "WHERE t.transfer_id='p004d3-single-transfer' AND t.amount_minor=850 AND t.currency_code='ARS' " +
            "AND d.account_id=t.from_account_id AND c.account_id=t.to_account_id AND d.kind='EXPENSE' AND c.kind='INCOME'"))
        assertEquals(changes, counts("SELECT count(*) FROM finance_transfer"))
        assertEquals(6000L, counts("SELECT SUM(amount_minor) FROM finance_account_opening") +
            counts("SELECT COALESCE(SUM(CASE WHEN kind='INCOME' THEN amount_minor ELSE -amount_minor END),0) FROM finance_entry"))
        assertEquals(changes, counts("SELECT count(*) FROM execution_receipt"))
        assertEquals(changes, counts("SELECT count(*) FROM apply_attempt WHERE state='COMMITTED'"))
        for (table in listOf("finance_budget_limit", "reality_outbox"))
            assertEquals(0L, counts("SELECT count(*) FROM $table"), table)
        for ((name, expected) in baseline) if (name != GenerationStoreFiles.REALITY)
            assertEquals(expected, hex(digest(Files.readAllBytes(dir.resolve(name)))))
        assertEquals(source, hardenP1OriginalSha256(f.root))
    }

    /** The offline author is test-only; these are illustrative ledger rows, never Android receipts. */
    private fun seedProductFinanceSnapshot(file: Path) {
        val current = java.time.YearMonth.now(java.time.ZoneOffset.UTC)
        fun recorded(offset: Long) = current.plusMonths(offset).atDay(10)
            .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val ars = Sql16DevSyntheticEnrollment.ProductFinanceAccount.PESOS.id
        val usd = Sql16DevSyntheticEnrollment.ProductFinanceAccount.DOLLARS.id
        val start = recorded(-4)
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                db.execSQL("INSERT INTO finance_account VALUES ('$ars','Caja demo ARS','ARS','CASH')")
                db.execSQL("INSERT INTO finance_account VALUES ('$usd','Caja demo USD','USD','CASH')")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('$ars','p003a-ars-opening',10000)")
                db.execSQL("INSERT INTO finance_account_opening VALUES ('$usd','p003a-usd-opening',27500)")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('$ars',10000,'CONFIRMED',$start,'fixture-only')")
                db.execSQL("INSERT INTO finance_opening_confirmation VALUES ('$usd',27500,'CONFIRMED',$start,'fixture-only')")
                val expense = recorded(-2)
                val income = recorded(-1)
                db.execSQL("INSERT INTO finance_entry(entry_id,account_id,amount_minor,kind,currency_code,concept,category," +
                    "effective_at_epoch_millis,recorded_at_epoch_millis,provenance_label) VALUES " +
                    "('p003a-ars-expense','$ars',13000,'EXPENSE','ARS','Egreso demo','demo',$expense,$expense,'fixture-only')," +
                    "('p003a-ars-income','$ars',8000,'INCOME','ARS','Ingreso demo','demo',$income,$income,'fixture-only')")
                db.execSQL("UPDATE finance_state SET revision=4 WHERE singleton_id=1")
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    internal fun exportW10ReviewSyntheticEnrollment(assets: Path) = exportKitchenAndroidImage(
        assets, "faro-w10-synthetic-review-enrollment", principal = null, reviewEnrollment = true,
    ) {}

    /** Data authored before sealing; these illustrative records are not Android Apply receipts or permission. */
    private fun seedBuildOnlyKitchenForecast(path: Path) {
        val principal = Sql16DevSyntheticEnrollment.DEMO_KITCHEN
        val first = java.time.LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1).toEpochDay()
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("BEGIN IMMEDIATE")
            try {
                fun receipt(id: String) {
                    db.execSQL("INSERT INTO apply_attempt VALUES ('$id','synthetic-build-$id','COMMITTED')")
                    db.execSQL("INSERT INTO execution_receipt VALUES ('synthetic-receipt-$id','$id','synthetic-build-$id',1600000000000)")
                }
                val recipeTx = "w09-synthetic-recipe"
                receipt(recipeTx)
                db.prepare("""
                    INSERT INTO household_kitchen_recipe_revision
                        (event_ref,recipe_ref,principal,revision,event_type,title,base_servings,transaction_ref)
                    VALUES ('w09-demo-recipe-v1','w09-demo-recipe',?,1,'SAVE','Guiso sintético',2,?)
                """.trimIndent()).use {
                    it.bindText(1, principal)
                    it.bindText(2, recipeTx)
                    check(!it.step())
                }
                listOf("arroz", "lentejas", "tomate").forEachIndexed { i, item ->
                    db.prepare("""
                        INSERT INTO household_kitchen_recipe_ingredient
                            (recipe_event_ref,principal,recipe_event_type,line,stock_item_ref,unit,quantity_thousandths,source_ref)
                        VALUES ('w09-demo-recipe-v1',?,'SAVE',?,?,'UNIT',1000,NULL)
                    """.trimIndent()).use {
                        it.bindText(1, principal)
                        it.bindLong(2, i.toLong())
                        it.bindText(3, item)
                        check(!it.step())
                    }
                }
                for (i in 0..1) {
                    val tx = "w09-synthetic-menu-$i"
                    receipt(tx)
                    db.prepare("""
                        INSERT INTO household_kitchen_meal_event
                            (event_ref,meal_ref,principal,revision,event_type,recipe_event_ref,recipe_event_type,meal_day,servings,transaction_ref)
                        VALUES (?,?,?,1,'PLAN','w09-demo-recipe-v1','SAVE',?,2,?)
                    """.trimIndent()).use {
                        it.bindText(1, "w09-demo-meal-$i")
                        it.bindText(2, "w09-demo-menu-$i")
                        it.bindText(3, principal)
                        it.bindLong(4, first + i)
                        it.bindText(5, tx)
                        check(!it.step())
                    }
                }
                db.execSQL("COMMIT")
            } catch (failure: Throwable) {
                runCatching { db.execSQL("ROLLBACK") }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }
    }

    private fun exportKitchenAndroidImage(
        assets: Path, name: String, principal: String?, syntheticEnrollment: Boolean = false,
        reviewEnrollment: Boolean = false, productObjectiveEnrollment: Boolean = false,
        productFinanceEnrollment: Boolean = false, productFinanceWriteEnrollment: Boolean = false,
        productAccountEnrollment: Boolean = false,
        productExpenseEnrollment: Boolean = false,
        productIncomeEnrollment: Boolean = false,
        productMatterEnrollment: Boolean = false, productMatterWriteEnrollment: Boolean = false, productObjectiveWriteEnrollment: Boolean = false,
        productObligationEnrollment: Boolean = false,
        productTransferEnrollment: Boolean = false, productDashboardEnrollment: Boolean = false, productKitchenEnrollment: Boolean = false, productKitchenMenuEnrollment: Boolean = false, productSmartCompraEnrollment: Boolean = false,
        productCommerceEnrollment: Boolean = false, seed: (Path) -> Unit,
    ) {
        check(listOf(syntheticEnrollment, reviewEnrollment, productObjectiveEnrollment, productFinanceEnrollment, productFinanceWriteEnrollment, productAccountEnrollment, productExpenseEnrollment, productIncomeEnrollment, productMatterEnrollment, productMatterWriteEnrollment, productObjectiveWriteEnrollment, productObligationEnrollment, productTransferEnrollment, productDashboardEnrollment, productKitchenEnrollment, productKitchenMenuEnrollment, productSmartCompraEnrollment, productCommerceEnrollment)
            .count { it } <= 1)
        val (f, image) = recipeImage(name, { file ->
            seed(file)
            if (syntheticEnrollment) seedBuildOnlyKitchenForecast(file)
        }, planningDemo = syntheticEnrollment, reviewEnrollment = reviewEnrollment,
            productObjectiveEnrollment = productObjectiveEnrollment,
            productFinanceEnrollment = productFinanceEnrollment, productFinanceWriteEnrollment = productFinanceWriteEnrollment, productAccountEnrollment = productAccountEnrollment, productExpenseEnrollment = productExpenseEnrollment,
            productIncomeEnrollment = productIncomeEnrollment, productMatterEnrollment = productMatterEnrollment, productMatterWriteEnrollment = productMatterWriteEnrollment, productObjectiveWriteEnrollment = productObjectiveWriteEnrollment, productObligationEnrollment = productObligationEnrollment, productTransferEnrollment = productTransferEnrollment, productDashboardEnrollment = productDashboardEnrollment, productKitchenEnrollment = productKitchenEnrollment, productKitchenMenuEnrollment = productKitchenMenuEnrollment, productSmartCompraEnrollment = productSmartCompraEnrollment, productCommerceEnrollment = productCommerceEnrollment)
        Files.createDirectories(assets)
        val zip = assets.resolve("$name.zip")
        java.util.zip.ZipOutputStream(Files.newOutputStream(zip)).use { out ->
            Files.walk(image.root).use { tree ->
                tree.filter { it != image.root }.sorted().forEach { file ->
                    val name = image.root.relativize(file).joinToString("/")
                    val directory = Files.isDirectory(file, NOFOLLOW_LINKS)
                    check(directory || Files.isRegularFile(file, NOFOLLOW_LINKS))
                    out.putNextEntry(java.util.zip.ZipEntry(if (directory) "$name/" else name))
                    if (!directory) Files.copy(file, out)
                    out.closeEntry()
                }
            }
        }
        java.util.Properties().apply {
            setProperty("operation", f.ticket.operation.value)
            setProperty("seal", image.expectedSealSha256)
            if (principal != null) setProperty("principal", principal)
            if (productCommerceEnrollment || productSmartCompraEnrollment || productKitchenMenuEnrollment || productKitchenEnrollment || productDashboardEnrollment || syntheticEnrollment || reviewEnrollment || productObjectiveEnrollment || productFinanceEnrollment || productFinanceWriteEnrollment || productAccountEnrollment || productExpenseEnrollment || productIncomeEnrollment || productMatterEnrollment || productMatterWriteEnrollment || productObjectiveWriteEnrollment || productObligationEnrollment || productTransferEnrollment) {
                check(principal == null)
                setProperty("purpose", when {
                    productExpenseEnrollment -> "FARO_PRODUCT_EXPENSE_ENROLLMENT_V1"
                    productIncomeEnrollment -> "FARO_PRODUCT_INCOME_ENROLLMENT_V1"
                    productTransferEnrollment -> "FARO_PRODUCT_TRANSFER_ENROLLMENT_V1"
                    productAccountEnrollment -> "FARO_PRODUCT_ACCOUNT_ENROLLMENT_V1"
                    productFinanceWriteEnrollment -> "FARO_PRODUCT_FINANCE_WRITE_ENROLLMENT_V1"
                    productCommerceEnrollment -> "FARO_PRODUCT_COMMERCE_ENROLLMENT_V1"
                    productSmartCompraEnrollment -> "FARO_PRODUCT_SMARTCOMPRA_ENROLLMENT_V1"
                    productKitchenMenuEnrollment -> "FARO_PRODUCT_KITCHEN_MENU_ENROLLMENT_V1"
                    productKitchenEnrollment -> "FARO_PRODUCT_KITCHEN_ENROLLMENT_V1"
                    productDashboardEnrollment -> "FARO_PRODUCT_FINANCE_DASHBOARD_ENROLLMENT_V1"
                    productFinanceEnrollment -> "FARO_PRODUCT_FINANCE_ENROLLMENT_V1"
                    productObjectiveEnrollment -> "FARO_PRODUCT_OBJECTIVE_ENROLLMENT_V1"
                    productMatterWriteEnrollment -> "FARO_PRODUCT_MATTER_WRITE_ENROLLMENT_V1"
                    productObjectiveWriteEnrollment -> "FARO_PRODUCT_OBJECTIVE_WRITE_ENROLLMENT_V1"
                    productMatterEnrollment -> "FARO_PRODUCT_MATTER_ENROLLMENT_V1"
                    productObligationEnrollment -> "FARO_PRODUCT_OBLIGATION_ENROLLMENT_V1"
                    reviewEnrollment -> "FARO_W10_SYNTHETIC_REVIEW_ENROLLMENT_V1"
                    else -> "FARO_W09_SYNTHETIC_DEV_ENROLLMENT_V3"
                })
                setProperty("target", f.ticket.target.value)
                setProperty("sequence", Math.addExact(f.ticket.origin.sequence, 1L).toString())
            }
            setProperty("bundle", Files.newInputStream(zip).use { source ->
                val sha = MessageDigest.getInstance("SHA-256")
                val bytes = ByteArray(8192)
                while (true) {
                    val n = source.read(bytes)
                    if (n < 0) break
                    sha.update(bytes, 0, n)
                }
                hex(sha.digest())
            })
        }.let { manifest ->
            Files.newOutputStream(assets.resolve("$name.properties")).use {
                manifest.store(it, "Pre-cutover sealed test image; no Linux inode pin")
            }
        }
    }

    private fun recipeRig(label: String, seed: (Path) -> Unit = {}): RecipeRig {
        val (f, image) = recipeImage(label, seed)
        return p2CutoverOwner(image).use { o ->
            val pointer = o.executeBootstrapCutoverDevOnly(image, f.ticket.operation).selected
            o.reserveBootstrapMaterialFenceDevOnly(image, f.ticket.operation, pointer)
            RecipeRig(f, image, pointer, o.materialTargetPinDevOnly(image, f.ticket.operation, pointer))
        }
    }

    private fun RecipeRig.withRecipe(
        actor: Sql16DevRecipeActor = recipeTestActor(),
        block: (Sql16DevRecipeSaveHost) -> Unit,
    ) {
        p2CutoverOwner(image).use { it.withPinnedRecipeSaveDevOnly(image, f.ticket.operation, selected, pin, actor, block = block) }
    }

    private fun recipeCount(rig: RecipeRig, table: String): Long {
        check(table in setOf("execution_receipt", "apply_attempt", "household_kitchen_recipe_revision",
            "household_kitchen_recipe_ingredient", "household_stock_consumption_event", "reality_outbox", "finance_account"))
        return androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db ->
            db.prepare("SELECT count(*) FROM $table").use { check(it.step()); it.getLong(0) }
        }
    }

    private fun smartRig(label: String, seed: (Path) -> Unit = {}): RecipeRig {
        val (f, pristine) = recipeImage(label, seed, productSmartCompraEnrollment = true)
        val root = Files.move(pristine.root, pristine.root.resolveSibling(Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_ROOT))
        val image = Sql16DevBootstrapImage.Result(root, pristine.expectedSealSha256)
        val selected = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        val expected = Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, selected, image.expectedSealSha256)
        val pin = p2CutoverOwner(image).use { Sql16DevSyntheticEnrollment.enrollFresh(root, it, expected) }
        return RecipeRig(f, image, selected, pin)
    }

    private fun <T> RecipeRig.smart(grant: Sql16DevSmartCompraGrant,
        after: () -> Unit = {}, block: (Sql16DevSmartCompraHost) -> T): T =
        p2CutoverOwner(image).use { it.withPinnedSmartCompraDevOnly(
            Sql16DevSyntheticEnrollment.Expected(f.ticket.operation, selected, image.expectedSealSha256), pin, grant, after, block) }

    private fun Sql16DevSmartCompraHost.confirmSmart(): ReviewedConversationApplyResult.Committed {
        val draft = checkNotNull(submit())
        val approved = checkNotNull(approve(draft.context()))
        return apply(approved.context()) as ReviewedConversationApplyResult.Committed
    }

    private fun smartScalar(rig: RecipeRig, statement: String): Long =
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            rig.target.resolve(GenerationStoreFiles.REALITY).toString(),
            androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
        ).use { db -> db.prepare(statement).use { check(it.step()); it.getLong(0) } }

    @Test fun smartT01T02T03PurchasePartialReceiveAndUniqueRealReceipts() {
        val rig = smartRig("smart-purchase-receive")
        val originals = hardenP1OriginalSha256(rig.f.root)
        val initialReceipts = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
        val finance = smartScalar(rig, "SELECT count(*) FROM finance_account")
        val purchase = smartPurchase()
        val committed = rig.smart(smartGrant("purchase", purchase)) { host ->
            val draft = checkNotNull(host.submit())
            assertEquals(draft, host.submit())
            val approved = checkNotNull(host.approve(draft.context()))
            val result = host.apply(approved.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(result, host.apply(result.review.context()))
            result
        }
        assertEquals(1L, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase"))
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_receipt"))
        val received = rig.smart(smartGrant("first-receive", smartReceive(3000, 0, "first-receipt"))) { it.confirmSmart() }
        assertTrue(received.receipt != committed.receipt)
        assertEquals(3000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_receipt"))
        rig.smart(smartGrant("second-receive", smartReceive(2000, 1, "second-receipt"))) { it.confirmSmart() }
        assertEquals(5000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_receipt"))
        assertEquals(2L, smartScalar(rig, "SELECT count(*) FROM household_stock_receipt"))
        assertEquals(initialReceipts + 3L, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
        rig.smart(smartGrant("purchase", purchase, epoch = 12L, receiptOnly = true)) {
            assertNull(it.submit()); assertTrue(it.apply(committed.review.context()) is ReviewedConversationApplyResult.Denied)
            assertEquals(committed, it.recover())
        }
        assertEquals(finance, smartScalar(rig, "SELECT count(*) FROM finance_account"))
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM reality_outbox"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun smartT04RejectMissingExcessWrongUnitStaleAndForeign() {
        val rig = smartRig("smart-negatives")
        rig.smart(smartGrant("missing", smartReceive(1000, 0, "missing"))) { assertNull(it.submit()) }
        rig.smart(smartGrant("purchase", smartPurchase())) { it.confirmSmart() }
        for ((i, wrong) in listOf(
            smartReceive(6000, 0, "excess"),
            smartReceive(1000, 0, "wrong-unit", unit = HouseholdNeedUnit.GRAM),
            smartReceive(1000, 1, "stale"),
            smartReceive(1000, 0, "wrong-product", item = "beans"),
        ).withIndex()) rig.smart(smartGrant("bad-$i", wrong)) { assertNull(it.submit()) }
        assertThrows(IllegalArgumentException::class.java) {
            smartGrant("foreign", Sql16DevSmartCompraCommand.Purchase(smartPurchase().review.copy(principal = "other")))
        }
        assertThrows(IllegalArgumentException::class.java) { smartGrant("epoch", smartPurchase(), epoch = 12L) }
        assertThrows(IllegalArgumentException::class.java) {
            Sql16DevSmartCompraGrant(ConversationId("other-chat"), "bad-chat", smartPurchase(), 11L,
                { 11L }, { true }, false, ProductChatCommitFence { it() })
        }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_receipt"))
    }

    @Test fun smartT05RevocationAtFinalCommitRollsBackAndNeverReplays() {
        val rig = smartRig("smart-revoked")
        val live = AtomicBoolean(true)
        var applying = false
        var commits = 0
        val before = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
        val grant = smartGrant("purchase", smartPurchase(), live = { live.get() },
            fence = ProductChatCommitFence { action ->
                if (applying && ++commits == 2) { live.set(false); error("revoked before Reality COMMIT") }
                action()
            })
        assertThrows(IllegalStateException::class.java) {
            rig.smart(grant) { host ->
                val approved = checkNotNull(host.approve(checkNotNull(host.submit()).context()))
                applying = true
                host.apply(approved.context())
            }
        }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase"))
        assertEquals(before, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
        rig.smart(smartGrant("purchase", smartPurchase(), epoch = 12L, receiptOnly = true)) {
            assertTrue(it.recover() !is ReviewedConversationApplyResult.Committed)
        }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase"))
    }

    @Test fun smartT06CrashBeforeAndAfterCommitReconcilesOnlyOriginalReceipt() {
        for (before in listOf(true,false)) {
            val rig = smartRig("smart-crash-$before")
            val original = hardenP1OriginalSha256(rig.f.root)
            val receipts = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
            val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
            val paths = (generateSequence(javaClass.classLoader) { it.parent }
                .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
                .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
                listOf(FaroSql16DevCutoverChild::class.java, FileSql16DevRootLeaseOwner::class.java, kotlin.Unit::class.java,
                    SingleProcessMaterialWriteGate::class.java, androidx.sqlite.SQLiteConnection::class.java,
                    androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                    ar.com.faro.v5.kernel.runtime.PreparedPlan::class.java,
                    ReviewedConversationApplyResult::class.java,
                    ar.com.faro.v5.workspace.ConversationWorkspaceStore::class.java,
                    RealityStore::class.java, HouseholdManualPurchaseReview::class.java).map {
                    Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
                }).distinct()
            val classpath = System.getProperty("faro.maintenance.test.runtimeClasspath").orEmpty()
                .split(java.io.File.pathSeparator).filter { it.isNotBlank() }
            val child = ProcessBuilder(javaBin.toString(), "-cp", (classpath + paths).distinct().joinToString(java.io.File.pathSeparator),
                FaroSql16DevCutoverChild::class.java.name, rig.image.root.toString(), rig.image.expectedSealSha256,
                rig.f.ticket.operation.value, if (before) "SMART_CRASH_BEFORE" else "SMART_CRASH_AFTER", rig.pin)
                .redirectErrorStream(true).start()
            g4ProcessOutput(child, if (before) 86 else 87)
            val expected = if (before) 0L else 1L
            assertEquals(expected, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase"))
            assertEquals(receipts + expected, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
            rig.smart(smartGrant("purchase", smartPurchase(), epoch = 12L, receiptOnly = true)) {
                val result = it.recover()
                if (before) assertTrue(result !is ReviewedConversationApplyResult.Committed)
                else {
                    assertTrue(result is ReviewedConversationApplyResult.Committed)
                    assertEquals(result, it.recover())
                }
            }
            assertEquals(receipts + expected, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
            assertEquals(original, hardenP1OriginalSha256(rig.f.root))
        }
    }

    @Test fun smartT07ForeignRootAndWrongPinCannotMount() {
        val kitchen = recipeRig("smart-foreign-root")
        assertThrows(IllegalStateException::class.java) {
            kitchen.smart(smartGrant("purchase", smartPurchase())) { error("foreign root mounted") }
        }
        val rig = smartRig("smart-wrong-pin")
        assertThrows(IllegalStateException::class.java) {
            rig.copy(pin = "0".repeat(64)).smart(smartGrant("purchase", smartPurchase())) { error("wrong pin mounted") }
        }
        rig.smart(smartGrant("purchase", smartPurchase())) {
            val child = ProcessBuilder("python3", "-c", """
                import errno, fcntl, sys
                with open(sys.argv[1], 'r+b') as handle:
                    try:
                        fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    except OSError as e:
                        if e.errno in (errno.EACCES, errno.EAGAIN): sys.exit(17)
                        raise
            """.trimIndent(), rig.image.root.resolve("finance9-dev-root.lock").toString()).redirectErrorStream(true).start()
            try {
                assertTrue(child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals(17, child.exitValue(), child.inputStream.bufferedReader().readText())
            } finally { child.destroyForcibly() }
        }
        // Replacement is limited to this disposable test root; the pinned inode must reject it.
        val reality = rig.target.resolve(GenerationStoreFiles.REALITY)
        val previous = Files.move(reality, reality.resolveSibling("reality-old-test.db"))
        Files.copy(previous, reality)
        assertThrows(IllegalStateException::class.java) {
            rig.smart(smartGrant("purchase", smartPurchase())) { error("replaced file mounted") }
        }
    }

    @Test fun smartT04SeededPurchaseWithoutCanonicalReceiptCannotAuthorizeReception() {
        val rig = smartRig("smart-seeded-no-review") { file ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
                db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('smart-purchase-1','rice',5000,'UNIT','smartcompra-m4b2-demo',1,'MANUAL_EXPLICIT',1)")
            }
        }
        rig.smart(smartGrant("receive", smartReceive(3000, 0, "seeded-receipt"))) { assertNull(it.submit()) }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_receipt"))
    }

    @Test fun smartProductFacadeBlocksUnresolvedAndMissingLocator() {
        val rig = smartRig("smart-product-facade")
        val expected = Sql16DevSyntheticEnrollment.Expected(rig.f.ticket.operation, rig.selected, rig.image.expectedSealSha256)
        val purchase = smartPurchase()
        rig.smart(smartGrant("purchase", purchase), after = { error("lost acknowledgement") }) { host ->
            val approved = checkNotNull(host.approve(checkNotNull(host.submit()).context()))
            assertTrue(host.apply(approved.context()) !is ReviewedConversationApplyResult.Committed)
        }
        p2CutoverOwner(rig.image).use { owner ->
            assertTrue(owner.productSmartCompraBlockedDevOnly(expected, rig.pin, emptySet(), { true }))
            val other = Sql16DevSmartCompraCommand.Purchase(purchase.review.copy(purchaseRef = "other-purchase"))
            val rejected = owner.productSmartCompraActionDevOnly(expected, rig.pin, smartGrant("other", other),
                Sql16DevSmartCompraGesture.SUBMIT)
            assertEquals(Sql16DevSmartCompraStatus.DENIED, rejected.status)
            val recovered = owner.productSmartCompraActionDevOnly(expected, rig.pin,
                smartGrant("purchase", purchase, epoch = 12L, receiptOnly = true), Sql16DevSmartCompraGesture.RECOVER)
            assertEquals(Sql16DevSmartCompraStatus.COMMITTED, recovered.status)
            assertTrue(recovered.receipt != null)
            assertTrue(owner.productSmartCompraBlockedDevOnly(expected, rig.pin, emptySet(), { true }))
            assertFalse(owner.productSmartCompraBlockedDevOnly(expected, rig.pin, setOf(checkNotNull(recovered.review).reviewId), { true }))
        }
        assertEquals(1L, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase"))
    }

    @Test fun smartT08RejectUnsupportedConsumptionHistory() {
        val rig = smartRig("smart-higher-ledger") { file ->
            androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
                db.execSQL("PRAGMA foreign_keys=ON")
                db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('purchase','item',10000,'UNIT','human',1,'MANUAL_EXPLICIT',1)")
                db.execSQL("INSERT INTO household_stock_receipt VALUES ('r7','i7','purchase','item',7000,'UNIT',0,20,1)")
                db.execSQL("UPDATE household_stock_receipt_state SET revision=1")
                db.execSQL("INSERT INTO household_stock_consumption_event VALUES ('consume','consume-key','CONSUME','consume','item','UNIT',1000,'human','purchase',NULL,50,60,2)")
            }
        }
        assertThrows(IllegalStateException::class.java) {
            rig.smart(smartGrant("purchase", smartPurchase())) { error("unsupported ledger mounted") }
        }
        assertEquals(1L, smartScalar(rig, "SELECT count(*) FROM household_stock_consumption_event"))
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_confirmed_purchase WHERE purchase_ref='smart-purchase-1'"))
    }

    private fun RecipeRig.committedSmartReceive(): Pair<Sql16DevSmartCompraCommand.Receive, ReviewedConversationApplyResult.Committed> {
        smart(smartGrant("purchase", smartPurchase())) { it.confirmSmart() }
        val command = smartReceive(3000, 0, "source-receipt")
        val result = smart(smartGrant("receive", command)) { it.confirmSmart() }
        return command to result
    }

    @Test fun smartT09UndoOriginalReceiptAndRereceiveNetWithoutDuplication() {
        val rig = smartRig("smart-undo-net")
        val originals = hardenP1OriginalSha256(rig.f.root)
        val finance = smartScalar(rig, "SELECT count(*) FROM finance_account")
        val initial = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
        val (receive, source) = rig.committedSmartReceive()
        val undo = smartUndo(source, receive)
        val reversed = rig.smart(smartGrant(undo.undoIntentKey, undo)) { host ->
            val draft = checkNotNull(host.submit())
            assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_compensation"))
            assertTrue(host.apply(draft.context()) is ReviewedConversationApplyResult.Denied)
            val approved = checkNotNull(host.approve(draft.context()))
            val result = host.apply(approved.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(result, host.apply(result.review.context()))
            result
        }
        assertTrue(reversed.receipt != source.receipt)
        assertEquals(3000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_receipt"))
        assertEquals(3000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_compensation"))
        assertEquals(2L, smartScalar(rig, "SELECT revision FROM household_stock_receipt_state"))
        assertEquals(initial + 3L, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
        rig.smart(smartGrant("receive", receive, epoch = 12L, receiptOnly = true)) {
            assertEquals(source, it.recover())
        }
        rig.smart(smartGrant(undo.undoIntentKey, undo, epoch = 12L, receiptOnly = true)) {
            assertNull(it.submit()); assertEquals(reversed, it.recover()); assertEquals(reversed, it.recover())
        }
        val duplicate = smartUndo(source, receive, "undo-duplicate", 2L)
        rig.smart(smartGrant(duplicate.undoIntentKey, duplicate)) { assertNull(it.submit()) }
        rig.smart(smartGrant("too-many", smartReceive(6000, 2, "too-many"))) { assertNull(it.submit()) }
        rig.smart(smartGrant("rereceive", smartReceive(5000, 2, "rereceipt"))) { it.confirmSmart() }
        assertEquals(8000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_receipt"))
        assertEquals(3000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_compensation"))
        assertEquals(3L, smartScalar(rig, "SELECT revision FROM household_stock_receipt_state"))
        assertEquals(initial + 4L, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
        assertEquals(finance, smartScalar(rig, "SELECT count(*) FROM finance_account"))
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM reality_outbox"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun smartT10UndoRejectForgedOriginAndStaleLedger() {
        val rig = smartRig("smart-undo-adversarial")
        val (receive, source) = rig.committedSmartReceive()
        val valid = smartUndo(source, receive)
        val forged = valid.copy(intent = valid.intent.copy(sourceReceipt = source.receipt.copy(receiptId = ReceiptId("forged"))),
            undoIntentKey = "forged-undo")
        val stale = valid.copy(ledgerRevision = 2L, undoIntentKey = "stale-undo")
        for (bad in listOf(forged, stale)) rig.smart(smartGrant(bad.undoIntentKey, bad)) { assertNull(it.submit()) }
        assertThrows(IllegalArgumentException::class.java) {
            valid.copy(intent = valid.intent.copy(targetObjectId = "wrong-receipt"))
        }
        assertThrows(IllegalArgumentException::class.java) { smartGrant(valid.undoIntentKey, valid, epoch = 12L) }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_compensation"))
        val draft = rig.smart(smartGrant(valid.undoIntentKey, valid)) { checkNotNull(it.submit()) }
        rig.smart(smartGrant("another-receive", smartReceive(1000, 1, "another"))) { it.confirmSmart() }
        rig.smart(smartGrant(valid.undoIntentKey, valid)) { assertNull(it.approve(draft.context())) }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_compensation"))
    }

    @Test fun smartT11UndoFenceRevokedBeforeCommitNeverReplays() {
        val rig = smartRig("smart-undo-revocation")
        val (receive, source) = rig.committedSmartReceive()
        val undo = smartUndo(source, receive)
        val initial = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
        val live = AtomicBoolean(true)
        var applying = false
        var commits = 0
        val grant = smartGrant(undo.undoIntentKey, undo, live = { live.get() }, fence = ProductChatCommitFence { action ->
            if (applying && ++commits == 2) { live.set(false); error("undo revoked at COMMIT") }
            action()
        })
        assertThrows(IllegalStateException::class.java) {
            rig.smart(grant) { host ->
                val approved = checkNotNull(host.approve(checkNotNull(host.submit()).context()))
                applying = true
                host.apply(approved.context())
            }
        }
        assertEquals(0L, smartScalar(rig, "SELECT count(*) FROM household_stock_compensation"))
        assertEquals(initial, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
        rig.smart(smartGrant(undo.undoIntentKey, undo, epoch = 12L, receiptOnly = true)) {
            assertTrue(it.recover() !is ReviewedConversationApplyResult.Committed)
        }
        assertEquals(3000L, smartScalar(rig, "SELECT sum(quantity_thousandths) FROM household_stock_receipt"))
    }

    @Test fun smartT12UndoRealCrashesBeforeAndAfterCommit() {
        for (before in listOf(true, false)) {
            val rig = smartRig("smart-undo-crash-$before")
            val (receive, source) = rig.committedSmartReceive()
            val undo = smartUndo(source, receive, "undo-crash")
            val initial = smartScalar(rig, "SELECT count(*) FROM execution_receipt")
            val original = hardenP1OriginalSha256(rig.f.root)
            val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
            val paths = (generateSequence(javaClass.classLoader) { it.parent }
                .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
                .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
                listOf(FaroSql16DevCutoverChild::class.java, FileSql16DevRootLeaseOwner::class.java, kotlin.Unit::class.java,
                    SingleProcessMaterialWriteGate::class.java, androidx.sqlite.SQLiteConnection::class.java,
                    androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                    ar.com.faro.v5.kernel.runtime.PreparedPlan::class.java,
                    ReviewedConversationApplyResult::class.java,
                    ar.com.faro.v5.workspace.ConversationWorkspaceStore::class.java,
                    RealityStore::class.java, HouseholdManualPurchaseReview::class.java).map {
                    Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
                }).distinct()
            val classpath = System.getProperty("faro.maintenance.test.runtimeClasspath").orEmpty()
                .split(java.io.File.pathSeparator).filter { it.isNotBlank() }
            val child = ProcessBuilder(javaBin.toString(), "-cp", (classpath + paths).distinct().joinToString(java.io.File.pathSeparator),
                FaroSql16DevCutoverChild::class.java.name, rig.image.root.toString(), rig.image.expectedSealSha256,
                rig.f.ticket.operation.value, if (before) "SMART_UNDO_CRASH_BEFORE" else "SMART_UNDO_CRASH_AFTER", rig.pin,
                java.util.Base64.getEncoder().encodeToString(undo.payload.copyBytes()))
                .redirectErrorStream(true).start()
            g4ProcessOutput(child, if (before) 86 else 87)
            val count = if (before) 0L else 1L
            assertEquals(count, smartScalar(rig, "SELECT count(*) FROM household_stock_compensation"))
            assertEquals(initial + count, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
            rig.smart(smartGrant(undo.undoIntentKey, undo, epoch = 12L, receiptOnly = true)) {
                val result = it.recover()
                if (before) assertTrue(result !is ReviewedConversationApplyResult.Committed)
                else {
                    assertTrue(result is ReviewedConversationApplyResult.Committed)
                    assertEquals(result, it.recover())
                }
            }
            assertEquals(initial + count, smartScalar(rig, "SELECT count(*) FROM execution_receipt"))
            assertEquals(original, hardenP1OriginalSha256(rig.f.root))
        }
    }

    @Test fun a3RecipeSaveCommitsCreateEditAndRetriesSameReceiptWithoutSideEffects() {
        val rig = recipeRig("a3-recipe-save")
        val originals = hardenP1OriginalSha256(rig.f.root)
        assertEquals(1L, recipeCount(rig, "finance_account"))
        rig.withRecipe { host ->
            val draft = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "create", testRecipe()) })
            assertEquals(ConversationPlanReviewState.PENDING, draft.state)
            assertTrue(host.apply(draft.context()) is ReviewedConversationApplyResult.Denied)
            assertEquals(0L, recipeCount(rig, "apply_attempt"))
            val approved = checkNotNull(recipeSynchronous { host.approve(draft.context()) })
            assertEquals(ConversationPlanReviewState.APPROVED, approved.state)
            val first = host.apply(approved.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(first, host.apply(first.review.context()))
            val edit = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "edit", testRecipe(1L)) })
            val approval = checkNotNull(recipeSynchronous { host.approve(edit.context()) })
            val second = host.apply(approval.context()) as ReviewedConversationApplyResult.Committed
            assertTrue(first.receipt != second.receipt)
        }
        val snapshot = p2CutoverOwner(rig.image).use { o ->
            o.withPinnedHouseholdSessionDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) {
                it.snapshotKitchen()
            }
        }
        assertEquals(listOf(1L, 2L), snapshot.recipes.map { it.revision }.sorted())
        assertEquals(2L, recipeCount(rig, "execution_receipt"))
        assertEquals(2L, recipeCount(rig, "household_kitchen_recipe_ingredient"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(1L, recipeCount(rig, "finance_account"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun a3RecipeSaveRejectsStaleRevisionAndForeignOwnerEpochBeforePrepared() {
        val rig = recipeRig("a3-recipe-stale")
        lateinit var stale: ConversationPlanReviewContext
        rig.withRecipe { host ->
            fun approval(key: String): ConversationPlanReviewContext {
                val draft = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, key, testRecipe()) })
                return checkNotNull(recipeSynchronous { host.approve(draft.context()) }).context()
            }
            stale = approval("duplicate-revision")
            assertTrue(host.apply(approval("accepted")) is ReviewedConversationApplyResult.Committed)
            assertTrue(host.apply(stale) is ReviewedConversationApplyResult.Denied)
        }
        rig.withRecipe(recipeTestActor("other-household")) {
            assertTrue(it.apply(stale) is ReviewedConversationApplyResult.Denied)
        }
        rig.withRecipe(recipeTestActor(epoch = 12L)) {
            assertTrue(it.apply(stale) is ReviewedConversationApplyResult.Denied)
        }
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
    }

    @Test fun a3RecipeSaveRecoversCommittedReceiptAfterChildHaltsBeforeWorkspaceReconciliation() {
        val rig = recipeRig("a3-recipe-crash")
        val originals = hardenP1OriginalSha256(rig.f.root)
        val javaBin = Path.of(System.getProperty("java.home"), "bin", "java")
        val paths = (generateSequence(javaClass.classLoader) { it.parent }
            .filterIsInstance<java.net.URLClassLoader>().flatMap { it.getURLs().asSequence() }
            .filter { it.protocol == "file" }.map { Path.of(it.toURI()).toString() }.toList() +
            listOf(FaroSql16DevCutoverChild::class.java, FileSql16DevRootLeaseOwner::class.java, kotlin.Unit::class.java,
                SingleProcessMaterialWriteGate::class.java, androidx.sqlite.SQLiteConnection::class.java,
                androidx.sqlite.driver.bundled.BundledSQLiteDriver::class.java,
                ar.com.faro.v5.kernel.runtime.PreparedPlan::class.java,
                ar.com.faro.v5.kernel.apply.ReviewedConversationApplyCoordinator::class.java,
                ar.com.faro.v5.workspace.ConversationWorkspaceStore::class.java,
                RealityStore::class.java, HouseholdRecipe::class.java).map {
                Path.of(it.protectionDomain.codeSource.location.toURI()).toString()
            }).distinct()
        val testClasspath = System.getProperty("faro.maintenance.test.runtimeClasspath").orEmpty()
            .split(java.io.File.pathSeparator).filter { it.isNotBlank() }
        val child = ProcessBuilder(javaBin.toString(), "-cp",
            (testClasspath + paths).distinct().joinToString(java.io.File.pathSeparator),
            FaroSql16DevCutoverChild::class.java.name, rig.image.root.toString(), rig.image.expectedSealSha256,
            rig.f.ticket.operation.value, "RECIPE_CRASH", rig.pin).redirectErrorStream(true).start()
        g4ProcessOutput(child, 76)
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        rig.withRecipe(recipeTestActor(epoch = 12L)) { host ->
            val applying = recipeSynchronous { host.reviews(RECIPE_CHAT) }.single()
            assertEquals(ConversationPlanReviewState.APPLYING, applying.state)
            val recovered = host.reconcile(applying.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(recovered.receipt.transactionId, applying.transactionId)
            assertEquals(recovered, host.apply(recovered.review.context()))
        }
        assertEquals(1L, recipeCount(rig, "household_kitchen_recipe_revision"))
        assertEquals(1L, recipeCount(rig, "apply_attempt"))
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    private fun kitchenActor(
        principal: String = "household-dev",
        mayChange: (OperationId, String) -> Boolean = { _, _ -> true },
    ) = Sql16DevRecipeActor(principal, 11L, { 11L }, { true }, { true }, mayChange, { 20_000L })

    private fun Sql16DevRecipeSaveHost.confirmKitchen(
        draft: ConversationPlanReviewSnapshot,
    ): ReviewedConversationApplyResult.Committed {
        val approved = checkNotNull(recipeSynchronous { approve(draft.context()) })
        return apply(approved.context()) as ReviewedConversationApplyResult.Committed
    }

    private fun mealPlan(
        day: Long = 20_001L, revision: Long = 0L, recipeRevision: Long = 1L,
    ) = HouseholdKitchenLifecycleChange(
        HouseholdKitchenLifecycleAction.PLAN_MEAL, "lunch", revision,
        HouseholdRecipeId("recipes:rice"), recipeRevision, day, 3,
    )

    @Test fun a3KitchenLifecyclePlansCancelsAndBlocksRecipeDeletionUntilReferenceEnds() {
        val rig = recipeRig("a3-kitchen-lifecycle")
        val originals = hardenP1OriginalSha256(rig.f.root)
        rig.withRecipe(kitchenActor()) { host ->
            fun save(key: String, revision: Long) {
                host.confirmKitchen(checkNotNull(recipeSynchronous {
                    host.submit(RECIPE_CHAT, key, testRecipe(revision))
                }))
            }
            fun draft(key: String, command: HouseholdKitchenLifecycleChange) =
                recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, key, command) }
            save("save", 0L)
            val planned = host.confirmKitchen(checkNotNull(draft("plan", mealPlan())))
            assertEquals(planned, host.apply(planned.review.context()))
            save("edit", 1L)
            val delete = HouseholdKitchenLifecycleChange(
                HouseholdKitchenLifecycleAction.DELETE_RECIPE, "recipes:rice", 2L)
            assertEquals(null, draft("still-referenced", delete))
            val cancel = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL, "lunch", 1L)
            val cancelled = host.confirmKitchen(checkNotNull(draft("cancel", cancel)))
            assertEquals(cancelled, host.apply(cancelled.review.context()))
            assertEquals(null, draft("cancel-stale", cancel))
            val deleted = host.confirmKitchen(checkNotNull(draft("delete", delete)))
            assertEquals(deleted, host.apply(deleted.review.context()))
            assertEquals(null, draft("deleted-recipe", mealPlan(revision = 2L, recipeRevision = 2L)))
        }
        val rows = p2CutoverOwner(rig.image).use { o ->
            o.withPinnedHouseholdSessionDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) {
                it.snapshotKitchen()
            }
        }
        assertEquals(KitchenRecipeChange.DELETE, rows.recipes.single { it.revision == 3L }.type)
        val planned = rows.meals.single { it.type == KitchenMealChange.PLAN }
        val cancelled = rows.meals.single { it.type == KitchenMealChange.CANCEL }
        assertEquals(planned.recipeEventRef, cancelled.recipeEventRef)
        assertEquals(planned.day, cancelled.day)
        assertEquals(planned.servings, cancelled.servings)
        assertEquals(5L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(1L, recipeCount(rig, "finance_account"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun a3KitchenLifecycleRejectsPastStaleForeignPrincipalAndUnapprovedOperation() {
        val rig = recipeRig("a3-kitchen-negative")
        val planOp = HouseholdKitchenLifecycleAction.PLAN_MEAL.operationId
        rig.withRecipe(kitchenActor(mayChange = { op, _ -> op == planOp })) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "save", testRecipe()) }))
            assertEquals(null, recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "past", mealPlan(day = 19_999L)) })
            val planned = checkNotNull(recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "stale-plan", mealPlan()) })
            val approved = checkNotNull(recipeSynchronous { host.approve(planned.context()) })
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "edit", testRecipe(1L)) }))
            assertTrue(host.apply(approved.context()) is ReviewedConversationApplyResult.Denied)
            assertEquals(null, recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "delete",
                HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.DELETE_RECIPE, "recipes:rice", 2L)) })
        }
        rig.withRecipe(kitchenActor("another-household")) { host ->
            assertEquals(null, recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "foreign",
                mealPlan(recipeRevision = 2L)) })
        }
        assertEquals(2L, recipeCount(rig, "apply_attempt"))
        assertEquals(2L, recipeCount(rig, "execution_receipt"))
    }

    @Test fun a3KitchenUndoRestoresEditAndDeleteAndReplansOnlyExactCancelledMenu() {
        val rig = recipeRig("a3-kitchen-undo")
        val originals = hardenP1OriginalSha256(rig.f.root)
        rig.withRecipe(kitchenActor()) { host ->
            fun save(key: String, rev: Long) = host.confirmKitchen(checkNotNull(recipeSynchronous {
                host.submit(RECIPE_CHAT, key, testRecipe(rev))
            }))
            fun undo(key: String, src: ReviewedConversationApplyResult.Committed) =
                host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitUndo(src.review.context(), key) }))
            fun act(key: String, change: HouseholdKitchenLifecycleChange) =
                host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, key, change) }))

            save("save", 0L)
            val updated = save("edit", 1L)
            val restored = undo("undo-edit", updated)
            assertEquals(restored, host.apply(restored.review.context()))
            val planned = act("plan", mealPlan(recipeRevision = 3L))
            val cancelled = act("cancel", HouseholdKitchenLifecycleChange(
                HouseholdKitchenLifecycleAction.CANCEL_MEAL, "lunch", 1L))
            undo("undo-cancel", cancelled)
            assertEquals(null, recipeSynchronous { host.submitUndo(planned.review.context(), "stale-plan-origin") })
            val replan = act("replan", mealPlan(day = 20_003L, revision = 3L, recipeRevision = 3L))
            undo("undo-replan", replan)
            act("cancel-again", HouseholdKitchenLifecycleChange(
                HouseholdKitchenLifecycleAction.CANCEL_MEAL, "lunch", 5L))
            val deleted = act("delete", HouseholdKitchenLifecycleChange(
                HouseholdKitchenLifecycleAction.DELETE_RECIPE, "recipes:rice", 3L))
            undo("undo-delete", deleted)
            val dinner = act("plan-dinner", mealPlan(recipeRevision = 5L).copy(ref = "dinner"))
            undo("undo-first-plan", dinner)
        }
        val rows = p2CutoverOwner(rig.image).use { o ->
            o.withPinnedHouseholdSessionDevOnly(rig.image, rig.f.ticket.operation, rig.selected, rig.pin, { true }) {
                it.snapshotKitchen()
            }
        }
        assertEquals("Arroz", rows.recipes.single { it.revision == 3L }.title)
        assertEquals("Arroz", rows.recipes.single { it.revision == 5L }.title)
        val lunch = rows.meals.filter { it.mealRef == "lunch" }
        assertEquals(KitchenMealChange.PLAN, lunch.single { it.revision == 3L }.type)
        assertEquals(20_003L, lunch.single { it.revision == 4L }.day)
        assertEquals(20_001L, lunch.single { it.revision == 5L }.day)
        assertEquals(KitchenMealChange.CANCEL, lunch.single { it.revision == 6L }.type)
        assertEquals(KitchenMealChange.CANCEL, rows.meals.single { it.mealRef == "dinner" && it.revision == 2L }.type)
        assertEquals(13L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun a3KitchenUndoRequiresIndependentGrantAndAuthenticCurrentOrigin() {
        val rig = recipeRig("a3-kitchen-undo-source")
        lateinit var origin: ConversationPlanReviewContext
        rig.withRecipe(kitchenActor(mayChange = { _, _ -> false })) { host ->
            val large = HouseholdRecipe(HouseholdRecipeId("recipes:rice"), "Receta con muchos ingredientes", 4,
                (1..90).map { line ->
                    HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("ingredient-" + line + "-"+ "x".repeat(92)),
                        HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT))
                }, 0L)
            val created = host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "save", large) }))
            origin = created.review.context()
            assertEquals(null, recipeSynchronous { host.submitUndo(origin, "no-grant") })
        }
        rig.withRecipe(kitchenActor("other-household")) { host ->
            assertEquals(null, recipeSynchronous { host.submitUndo(origin, "other-principal") })
        }
        rig.withRecipe(kitchenActor()) { host ->
            assertEquals(null, recipeSynchronous { host.submitUndo(origin.copy(planFingerprint = PlanFingerprint("a".repeat(64))), "forged") })
            val undo = host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitUndo(origin, "undo-create") }))
            assertEquals(undo, host.apply(undo.review.context()))
            assertEquals(null, recipeSynchronous { host.submitUndo(origin, "old-origin") })
            assertEquals(null, recipeSynchronous { host.submitUndo(undo.review.context(), "undo-the-undo") })
        }
        assertEquals(2L, recipeCount(rig, "execution_receipt"))
        assertEquals(2L, recipeCount(rig, "household_kitchen_recipe_revision"))
    }

    @Test fun a3KitchenPlanningReadsBothViewsUnderOnePinnedReadOnlyCustody() {
        val rig = recipeRig("a3-kitchen-planning")
        val originals = hardenP1OriginalSha256(rig.f.root)
        rig.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "save", testRecipe()) }))
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "plan", mealPlan()) }))
        }
        p2CutoverOwner(rig.image).use { owner ->
            val rows = owner.withPinnedKitchenPlanningReadDevOnly(rig.f.ticket.operation, rig.selected,
                rig.image.expectedSealSha256, rig.pin, { true }) { it }
            assertEquals("Arroz", rows.kitchen.recipes.single().title)
            assertEquals(3, rows.kitchen.meals.single().servings)
            assertTrue(rows.stock.consumptions.isEmpty() && rows.stock.historical.reservations.isEmpty())
            assertThrows(IllegalStateException::class.java) {
                owner.withPinnedKitchenPlanningReadDevOnly(rig.f.ticket.operation, rig.selected,
                    rig.image.expectedSealSha256, rig.pin, { false }) {
                    throw AssertionError("revoked read entered snapshot callback")
                }
            }
        }
        assertEquals(2L, recipeCount(rig, "execution_receipt"))
        assertEquals(originals, hardenP1OriginalSha256(rig.f.root))
    }

    private fun seedBatchStock(file: Path) = seedBatchStockForDevFixture(file, "household-dev")

    // DEV test setup only: these are inputs to preparation, not certified purchases or receipts.
    private fun seedBatchStockForDevFixture(file: Path, principal: String) {
        require(principal == "household-dev" || principal.matches(Regex("[a-f0-9]{64}")))
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(file.toString()).use { db ->
            db.execSQL("PRAGMA foreign_keys=ON")
            db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('rice-lot','rice',10000,'UNIT','$principal',1,'MANUAL_EXPLICIT',1)")
            db.execSQL("INSERT INTO household_confirmed_purchase VALUES ('beans-lot','beans',5000,'UNIT','$principal',2,'MANUAL_EXPLICIT',2)")
            db.execSQL("INSERT INTO household_stock_receipt VALUES ('r-rice','i-rice','rice-lot','rice',7000,'UNIT',0,20,1)")
            db.execSQL("INSERT INTO household_stock_receipt VALUES ('r-beans','i-beans','beans-lot','beans',3000,'UNIT',0,21,2)")
            db.execSQL("UPDATE household_stock_receipt_state SET revision=2")
        }
    }

    private fun batchAllocations(beans: Long) = listOf(
        HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("rice"),
            HouseholdNeedQuantity(2000L, HouseholdNeedUnit.UNIT), HouseholdRecipeSourceRef("rice-lot")),
        HouseholdPreparationAllocation(HouseholdRecipeStockItemRef("beans"),
            HouseholdNeedQuantity(beans, HouseholdNeedUnit.UNIT), HouseholdRecipeSourceRef("beans-lot")),
    )

    private fun batchRecipe(beans: Long) = HouseholdRecipe(HouseholdRecipeId("recipe:beans"), "Arroz con porotos", 2,
        batchAllocations(beans).map {
            HouseholdRecipeIngredient(it.item, it.quantity, it.lot)
        }, 0L)

    private fun RecipeRig.batch(beans: Long, mealRef: String? = null, mealRevision: Long? = null) = HouseholdKitchenPreparationReview(
        "household-dev", RECIPE_CHAT.value, HouseholdReviewGeneration(selected.generationId.value, selected.sequence),
        11L, HouseholdRecipeId("recipe:beans"), 1L, 2, mealRef, mealRevision, 2L, batchAllocations(beans),
    )

    @Test fun a3KitchenBatchCommitsBothLotsWithOnePreparationReceipt() {
        val rig = recipeRig("a3-kitchen-batch", ::seedBatchStock)
        val original = hardenP1OriginalSha256(rig.f.root)
        rig.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(1000L)) }))
            val draft = checkNotNull(recipeSynchronous { host.submitPreparation(RECIPE_CHAT, "prep", rig.batch(1000L)) })
            assertTrue(host.apply(draft.context()) is ReviewedConversationApplyResult.Denied)
            assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
            val committed = host.confirmKitchen(draft)
            assertEquals(committed, host.apply(committed.review.context()))
            val rows = recipeSynchronous { host.reviews(RECIPE_CHAT) }
            assertEquals(2, rows.count { it.state == ConversationPlanReviewState.COMMITTED })
        }
        val joined = p2CutoverOwner(rig.image).use { owner ->
            owner.withPinnedKitchenPlanningReadDevOnly(rig.f.ticket.operation, rig.selected,
                rig.image.expectedSealSha256, rig.pin, { true }) { it }
        }
        assertEquals(1, joined.kitchen.preparations.size)
        assertEquals(2, joined.kitchen.consumptionLinks.size)
        assertEquals(setOf("rice-lot", "beans-lot"), joined.stock.consumptions.map { it.sourceRef }.toSet())
        assertEquals(2L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun a3KitchenBatchRejectsShortLotAndRollsBackFirstNativeInsertOnFailure() {
        val short = recipeRig("a3-kitchen-short", ::seedBatchStock)
        short.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(4000L)) }))
            assertEquals(null, recipeSynchronous { host.submitPreparation(RECIPE_CHAT, "short", short.batch(4000L)) })
        }
        assertEquals(0L, recipeCount(short, "household_stock_consumption_event"))
        assertEquals(1L, recipeCount(short, "execution_receipt"))

        val fail = recipeRig("a3-kitchen-rollback", ::seedBatchStock)
        var sawNativeAppend = false
        val actor = Sql16DevRecipeActor("household-dev", 11L, { 11L }, { true }, { true },
            { _, _ -> true }, { 20_000L }, { 50L }, { index ->
                if (index == 1) { sawNativeAppend = true; error("Fixture fails after first SQL insert") }
            })
        fail.withRecipe(actor) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(1000L)) }))
            val draft = checkNotNull(recipeSynchronous { host.submitPreparation(RECIPE_CHAT, "rollback", fail.batch(1000L)) })
            val approved = checkNotNull(recipeSynchronous { host.approve(draft.context()) })
            assertTrue(host.apply(approved.context()) is ReviewedConversationApplyResult.RecoveryRequired)
        }
        assertTrue(sawNativeAppend)
        assertEquals(0L, recipeCount(fail, "household_stock_consumption_event"))
        assertEquals(1L, recipeCount(fail, "execution_receipt"))
        val after = p2CutoverOwner(fail.image).use { owner ->
            owner.withPinnedHouseholdSessionDevOnly(fail.image, fail.f.ticket.operation, fail.selected, fail.pin, { true }) {
                it.snapshotKitchen()
            }
        }
        assertTrue(after.preparations.isEmpty() && after.consumptionLinks.isEmpty())
    }

    @Test fun a3KitchenBatchDeniesPreviouslyApprovedMenuAfterCancellation() {
        val rig = recipeRig("a3-kitchen-batch-cancelled", ::seedBatchStock)
        rig.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(1000L)) }))
            val plan = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.PLAN_MEAL, "batch-lunch", 0L,
                HouseholdRecipeId("recipe:beans"), 1L, 20_001L, 2)
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "m", plan) }))
            val draft = checkNotNull(recipeSynchronous {
                host.submitPreparation(RECIPE_CHAT, "prep", rig.batch(1000L, "batch-lunch", 1L))
            })
            val approved = checkNotNull(recipeSynchronous { host.approve(draft.context()) })
            val cancel = HouseholdKitchenLifecycleChange(HouseholdKitchenLifecycleAction.CANCEL_MEAL, "batch-lunch", 1L)
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitLifecycle(RECIPE_CHAT, "cancel", cancel) }))
            assertTrue(host.apply(approved.context()) is ReviewedConversationApplyResult.Denied)
        }
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(3L, recipeCount(rig, "execution_receipt"))
    }

    private fun seedApprovedBatchChild(label: String, mode: String): RecipeRig {
        val rig = recipeRig(label, ::seedBatchStock)
        rig.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(1000L)) }))
            val draft = checkNotNull(recipeSynchronous { host.submitPreparation(RECIPE_CHAT, "prep", rig.batch(1000L)) })
            checkNotNull(recipeSynchronous { host.approve(draft.context()) })
        }
        val runtime = checkNotNull(System.getProperty("faro.maintenance.test.runtimeClasspath"))
        val jvm = Path.of(System.getProperty("java.home"), "bin", "java")
        val child = ProcessBuilder(jvm.toString(), "-cp", runtime, FaroSql16DevCutoverChild::class.java.name,
            rig.image.root.toString(), rig.image.expectedSealSha256, rig.f.ticket.operation.value, mode, rig.pin)
            .redirectErrorStream(true).start()
        g4ProcessOutput(child, 76)
        return rig
    }

    @Test fun a3KitchenBatchCrashBeforeCommitLeavesNoPartialConsumptionAndCannotReplayUnknown() {
        val rig = seedApprovedBatchChild("a3-batch-real-crash-before", "BATCH_CRASH_BEFORE")
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
        rig.withRecipe(kitchenActor()) { host ->
            val pending = recipeSynchronous { host.reviews(RECIPE_CHAT) }.single { it.state == ConversationPlanReviewState.APPLYING }
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.reconcile(pending.context()))
            assertEquals(ReviewedConversationApplyResult.RecoveryRequired, host.apply(pending.context()))
        }
        assertEquals(0L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(1L, recipeCount(rig, "execution_receipt"))
    }

    @Test fun a3KitchenBatchCrashAfterCommitReconcilesAndUndoReturnsBothLotsInOneReceipt() {
        val rig = seedApprovedBatchChild("a3-batch-real-crash-after", "BATCH_CRASH_AFTER")
        val original = hardenP1OriginalSha256(rig.f.root)
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
        lateinit var committed: ConversationPlanReviewContext
        rig.withRecipe(kitchenActor()) { host ->
            val pending = recipeSynchronous { host.reviews(RECIPE_CHAT) }.single { it.state == ConversationPlanReviewState.APPLYING }
            val recovered = host.reconcile(pending.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(pending.transactionId, recovered.receipt.transactionId)
            assertEquals(recovered, host.apply(recovered.review.context()))
            committed = recovered.review.context()
        }
        rig.withRecipe(kitchenActor(mayChange = { _, _ -> false })) { host ->
            assertEquals(null, recipeSynchronous { host.submitUndo(committed, "no-grant") })
        }
        rig.withRecipe(kitchenActor()) { host ->
            val undo = host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitUndo(committed, "return-batch") }))
            assertEquals(undo, host.apply(undo.review.context()))
            assertEquals(null, recipeSynchronous { host.submitUndo(committed, "new-cannot-repeat") })
        }
        val after = p2CutoverOwner(rig.image).use { o ->
            o.withPinnedKitchenPlanningReadDevOnly(rig.f.ticket.operation, rig.selected, rig.image.expectedSealSha256,
                rig.pin, { true }) { it }
        }
        assertEquals(3L, recipeCount(rig, "execution_receipt"))
        val returns = after.stock.consumptions.filter { it.type == RealityHousehold15ConsumptionType.CONSUME_UNDO }
        assertEquals(setOf("rice-lot", "beans-lot"), returns.map { it.sourceRef }.toSet())
        assertEquals(2, returns.size)
        val initial = after.kitchen.preparations.single { it.type == KitchenPreparationChange.PREPARED }
        val corrected = after.kitchen.preparations.single { it.type == KitchenPreparationChange.UNDO }
        assertEquals(initial.eventRef, corrected.originRef)
        assertEquals(2, after.kitchen.consumptionLinks.count { it.preparationEventRef == corrected.eventRef })
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    private fun foodActor() = Sql16DevRecipeActor("household-dev", 11L, { 11L }, { true }, { true },
        mayChange = { _, _ -> true }, todayEpochDay = { 20_000L }, mayMeasureLeftover = { true })

    private fun RecipeRig.kitchenRows() = p2CutoverOwner(image).use {
        it.withPinnedHouseholdSessionDevOnly(image, f.ticket.operation, selected, pin, { true }) { session ->
            session.snapshotKitchen()
        }
    }

    private fun confirmedFoodPrep(label: String): Pair<RecipeRig, ConversationPlanReviewContext> {
        val rig = recipeRig(label, ::seedBatchStock)
        lateinit var source: ConversationPlanReviewContext
        rig.withRecipe(kitchenActor()) { host ->
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "r", batchRecipe(1000L)) }))
            source = host.confirmKitchen(checkNotNull(recipeSynchronous {
                host.submitPreparation(RECIPE_CHAT, "prep", rig.batch(1000L))
            })).review.context()
        }
        return rig to source
    }

    private fun RecipeRig.food(
        prep: KitchenPreparationRow, action: HouseholdPreparedFoodAction,
        rev: Long, qty: Int, origin: String? = null,
    ) = HouseholdPreparedFoodReview(action, "household-dev", RECIPE_CHAT.value,
        HouseholdReviewGeneration(selected.generationId.value, selected.sequence), 11L,
        prep.eventRef, prep.transactionRef, rev, HouseholdNeedUnit.GRAM, qty, origin)

    @Test fun a3PreparedFoodMeasuresExplicitlyAndUseUndoStayOutOfIngredientLedger() {
        val (rig, _) = confirmedFoodPrep("a3-food-measure")
        val original = hardenP1OriginalSha256(rig.f.root)
        val before = rig.kitchenRows()
        val prep = before.preparations.single()
        assertTrue(before.preparedFood.isEmpty())
        val measure = rig.food(prep, HouseholdPreparedFoodAction.CONFIRM_LEFTOVER, 0L, 1500)
        rig.withRecipe(kitchenActor()) { host ->
            assertEquals(null, recipeSynchronous { host.submitPreparedFood(RECIPE_CHAT, "no-grant", measure) })
        }
        rig.withRecipe(foodActor()) { host ->
            assertEquals(null, recipeSynchronous {
                host.submitPreparedFood(RECIPE_CHAT, "untrusted", measure.copy(prepTransactionRef = "not-prep-receipt"))
            })
            val draft = checkNotNull(recipeSynchronous { host.submitPreparedFood(RECIPE_CHAT, "measure", measure) })
            assertTrue(host.apply(draft.context()) is ReviewedConversationApplyResult.Denied)
            val saved = host.confirmKitchen(draft)
            assertEquals(saved, host.apply(saved.review.context()))
        }
        val lot = rig.kitchenRows().preparedFood.single()
        rig.withRecipe(foodActor()) { host ->
            val use = rig.food(prep, HouseholdPreparedFoodAction.USE, 1L, 600, lot.eventRef)
            val first = host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitPreparedFood(RECIPE_CHAT, "use", use) }))
            assertEquals(null, recipeSynchronous {
                host.submitPreparedFood(RECIPE_CHAT, "too-much", use.copy(expectedRevision = 2L, thousandths = 901))
            })
            val undo = host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitUndo(first.review.context(), "undo-use") }))
            assertEquals(undo, host.apply(undo.review.context()))
            host.confirmKitchen(checkNotNull(recipeSynchronous {
                host.submitPreparedFood(RECIPE_CHAT, "restored-amount", use.copy(expectedRevision = 3L, thousandths = 1500))
            }))
        }
        val after = rig.kitchenRows()
        assertEquals(before.consumptionLinks, after.consumptionLinks)
        assertEquals(listOf(KitchenFoodChange.CONFIRM_LEFTOVER, KitchenFoodChange.USE,
            KitchenFoodChange.UNDO, KitchenFoodChange.USE), after.preparedFood.sortedBy { it.revision }.map { it.type })
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(6L, recipeCount(rig, "execution_receipt"))
        assertEquals(0L, recipeCount(rig, "reality_outbox"))
        assertEquals(original, hardenP1OriginalSha256(rig.f.root))
    }

    @Test fun a3PreparedFoodUndoMeasurementErasesAvailableLotNotHistoricalEvents() {
        val (rig, source) = confirmedFoodPrep("a3-food-measure-undo")
        val prep = rig.kitchenRows().preparations.single()
        rig.withRecipe(foodActor()) { host ->
            val draft = checkNotNull(recipeSynchronous {
                host.submitPreparedFood(RECIPE_CHAT, "measure", rig.food(prep, HouseholdPreparedFoodAction.CONFIRM_LEFTOVER, 0L, 1200))
            })
            val measure = host.confirmKitchen(draft)
            host.confirmKitchen(checkNotNull(recipeSynchronous { host.submitUndo(measure.review.context(), "undo-measure") }))
            assertEquals(null, recipeSynchronous { host.submitUndo(source, "prep-has-food-history") })
        }
        val rows = rig.kitchenRows().preparedFood.sortedBy { it.revision }
        assertEquals(listOf(KitchenFoodChange.CONFIRM_LEFTOVER, KitchenFoodChange.UNDO), rows.map { it.type })
        assertEquals(rows[0].eventRef, rows[1].originRef)
        rig.withRecipe(foodActor()) { host ->
            assertEquals(null, recipeSynchronous {
                host.submitPreparedFood(RECIPE_CHAT, "no-lot-left",
                    rig.food(prep, HouseholdPreparedFoodAction.USE, 2L, 1, rows[0].eventRef))
            })
        }
        assertEquals(2L, recipeCount(rig, "household_stock_consumption_event"))
        assertEquals(4L, recipeCount(rig, "execution_receipt"))
    }

    private fun p2PointerTemps(image: Sql16DevBootstrapImage.Result): List<Path> =
        Files.list(image.root.resolve("bootstrap/active")).use { files ->
            files.filter { it.fileName.toString().startsWith(".p2-pointer-") }.toList()
        }

    @Test fun p2LinkRecoveryResumesAfterRealCrashBeforeLink() {
        val (f, image) = p2AdmissionImage("p2-unlinked-owner-crash")
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.SWITCH_LINK_PENDING)
        assertEquals(1L, (Files.getAttribute(p2PointerTemps(image).single(), "unix:nlink") as Number).toLong())
        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
        val result = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target), result.selected)
        assertTrue(p2PointerTemps(image).isEmpty())
    }

    @Test fun p2LinkRecoveryRetainsExactPointerAfterRealCrashWithTwoLinks() {
        val (f, image) = p2AdmissionImage("p2-two-links-owner-crash")
        val before = tree(f.root)
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.SWITCH_LINK_CREATED)
        assertEquals(2L, (Files.getAttribute(p2PointerTemps(image).single(), "unix:nlink") as Number).toLong())
        assertThrows(IllegalStateException::class.java) { FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull() }
        val result = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 1, f.ticket.target), result.selected)
        assertTrue(p2PointerTemps(image).isEmpty())
        assertEquals(before, tree(f.root))
    }

    @Test fun p2LinkRecoveryResumesDurableRollbackIntentWithoutNewPermission() {
        val (f, image) = p2AdmissionImage("p2-two-links-rollback")
        p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        p2HaltAtPointerEdge(f, image, Sql16DevBootstrapCutover.DurableEdge.ROLLBACK_LINK_CREATED)
        assertEquals(2L, (Files.getAttribute(p2PointerTemps(image).single(), "unix:nlink") as Number).toLong())
        val result = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(Sql16DevBootstrapCutover.Outcome.ROLLBACK_VERIFIED_NO_WRITES, result.outcome)
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 2, f.ticket.source), result.selected)
        assertTrue(p2PointerTemps(image).isEmpty())
    }

    @Test fun p2LinkRecoveryRejectsCanonicalNameWithWrongBytesWithoutDeletion() {
        val (f, image) = p2AdmissionImage("p2-link-wrong-bytes")
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, f.ticket.operation) {
                    if (it == Sql16DevBootstrapCutover.DurableEdge.SWITCH_PREPARED) error("only journal prepared")
                }
            }
        }
        val temp = image.root.resolve("bootstrap/active/.p2-pointer-aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee.tmp")
        Files.write(temp, ActiveGenerationPointerCodec.encode(ActiveGenerationPointer(f.ticket.origin.sequence + 2, f.ticket.target)))
        val before = tree(image.root)
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) { o.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        }
        assertEquals(before, tree(image.root))
        assertEquals(f.ticket.origin, FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
    }


    @Test fun p2FinalAcceptsAuthenticatedFiveStoreCutoverAndRollbackWithoutTouchingOriginals() {
        val (f, _) = g3BMaterialFixture()
        val requiredKitchen = g5SeedAllKitchenSections(f)
        seedP2Descriptors(f)
        val invariant = tree(f.root)
        val parent = Files.createDirectory(sandbox.resolve("p2-final-image"))
        val image = owner(f).use { it.materializeAuthenticatedBootstrapDevOnly(f.ticket.operation, parent) }
        val switched = p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) }
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target), switched.selected)
        assertEquals(Sql16DevBootstrapCutover.Outcome.SWITCHED_NO_WRITES, switched.outcome)

        val reviewed = tree(image.root)
        val layout = FileStorageGenerationLayout(image.root)
        val copies = listOf(f.ticket.source, switched.selected.generationId).mapIndexed { index, id ->
            val from = layout.requireStaged(id).directory
            val scratch = Files.createDirectory(sandbox.resolve("p2-final-native-$index"))
            for (name in GenerationStoreFiles.WORKSPACE_V2) {
                // Rebuild SQLite's process-local WAL index only in the verification scratch.
                for (suffix in listOf("", "-wal")) {
                    val parentFile = from.resolve(name + suffix)
                    if (Files.exists(parentFile, NOFOLLOW_LINKS)) Files.copy(parentFile, scratch.resolve(name + suffix))
                }
                androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
                    scratch.resolve(name).toString(),
                    androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW,
                ).use { sql ->
                    Sql16DevOfflineStageValidation.requireHealthyDatabase(
                        sql, Sql16DevOfflineStageValidation.expectedVersion(name, target = index == 1),
                    )
                }
            }
            scratch
        }
        val capturedSource = layout.requireStaged(f.ticket.source).directory
        val originalSource = g3Generation(f, f.ticket.source)
        for (suffix in listOf("-wal", "-shm")) {
            val name = GenerationStoreFiles.WORKSPACE + suffix
            assertTrue(Files.readAllBytes(capturedSource.resolve(name)).contentEquals(Files.readAllBytes(originalSource.resolve(name))))
        }
        assertEquals(1L, g3BMarkerCount(copies.first().resolve(GenerationStoreFiles.WORKSPACE)))
        val selectedReality = copies.last().resolve(GenerationStoreFiles.REALITY)
        assertEquals(requiredKitchen, RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(selectedReality) {})
        androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(
            selectedReality.toString(), androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY,
        ).use { sql ->
            sql.prepare("SELECT count(*) FROM execution_receipt WHERE receipt_id IN ('receipt-fixture','receipt-recipe-tx','receipt-meal-tx','receipt-prep-tx','receipt-food-tx')").use { row ->
                assertTrue(row.step())
                assertEquals(5L, row.getLong(0))
            }
        }
        assertEquals(reviewed, tree(image.root))
        val rollback = p2CutoverOwner(image).use {
            it.executeBootstrapCutoverDevOnly(image, f.ticket.operation, Sql16DevBootstrapCutover.Request.ROLLBACK)
        }
        assertEquals(Sql16DevBootstrapCutover.Outcome.ROLLBACK_VERIFIED_NO_WRITES, rollback.outcome)
        assertEquals(ActiveGenerationPointer(f.ticket.origin.sequence + 2L, f.ticket.source), rollback.selected)
        val terminal = tree(image.root)
        assertEquals(rollback, p2CutoverOwner(image).use { it.executeBootstrapCutoverDevOnly(image, f.ticket.operation) })
        assertEquals(terminal, tree(image.root))
        assertEquals(invariant, tree(f.root))
    }

    @Test fun g5P1FinalAuthenticatesTenStoresSixKitchenSectionsAndWalOnlyRow() {
        val (f, _) = g3BMaterialFixture()
        val rows = g5SeedAllKitchenSections(f)
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g5-accepted-copy"))
        owner(f).use { o ->
            val copy = o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertEquals(listOf("source", "target").flatMap { role ->
                GenerationStoreFiles.WORKSPACE_V2.map { role to it }
            }.toSet(), copy.manifest.filter { it.name.endsWith(".db") }.map { it.generation to it.name }.toSet())
            assertTrue(copy.manifest.any { it.generation == "source" && it.name.endsWith("-wal") && it.bytes > 32L })
            assertTrue(copy.manifest.any { it.generation == "source" && it.name.endsWith("-shm") && it.bytes > 0L })
            val copiedTarget = copy.path.resolve("target").resolve(GenerationStoreFiles.REALITY)
            val copiedSource = copy.path.resolve("source").resolve(GenerationStoreFiles.WORKSPACE)
            assertEquals(rows, RealityHousehold16KitchenRowsPort.captureCandidateWalAwareReadOnly(copiedTarget) {
                assertTrue(copiedTarget.startsWith(dest) && !copiedTarget.startsWith(f.root))
            })
            assertEquals(1L, g3BMarkerCount(copiedSource))
            assertEquals(f.ticket.origin, FileActiveGenerationPointer(f.root).read())
            assertEquals(before, tree(f.root))
        }
        assertEquals(before, tree(f.root))
    }

    @Test fun g5P1FinalRejectsStagingAfterPostSwitchWritesWithoutMovingSelection() {
        val (f, _) = g3BMaterialFixture()
        val selected = ActiveGenerationPointer(f.ticket.origin.sequence + 1L, f.ticket.target)
        writeSelected(f, selected)
        val secondJournal = f.journalFile.resolveSibling(f.journalFile.fileName.toString()
            .replace("00000000000000000001.bin", "00000000000000000002.bin"))
        Files.write(secondJournal, BootstrapJournalCodec.encode(2L, BootstrapJournalEntry(
            operationId = f.ticket.operation,
            kind = MaintenanceOperationKind.RESTORE,
            previousGenerationId = f.ticket.origin.generationId,
            targetGenerationId = f.ticket.target,
            phase = BootstrapPhase.COMPLETED,
            materialWritesAccepted = true,
        )))
        val before = tree(f.root)
        val dest = Files.createDirectory(sandbox.resolve("g5-rejected-copy"))
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            }
            assertG3NoOutput(dest)
            assertEquals(selected, FileActiveGenerationPointer(f.root).read())
        }
        assertEquals(before, tree(f.root))
    }

    /** H1: byte-level independent witness, including ALL original material sidecars. */
    private fun hardenP1OriginalSha256(root: Path): Map<String, String> =
        Files.walk(root).use { entries ->
            entries.filter { Files.isRegularFile(it, NOFOLLOW_LINKS) }
                .map { root.relativize(it).toString() to hex(digest(Files.readAllBytes(it))) }
                .toList().toMap()
        }

    @Test fun hardenP1H1OriginalSha256PositiveIncludesWalShmAndRecords() {
        val (f, _) = g3BMaterialFixture()
        val before = hardenP1OriginalSha256(f.root)
        assertTrue(before.keys.any { it.endsWith(".db") })
        assertTrue(before.keys.any { it.endsWith("-wal") })
        assertTrue(before.keys.any { it.endsWith("-shm") })
        assertTrue(before.keys.any { it.endsWith(".ticket") })
        assertTrue(before.keys.any { it.contains("sql16-wal-intents/intent-") })
        assertTrue(before.keys.any { it.contains("journal/journal-") })
        assertTrue(before.keys.any { it.contains("replay-fences/") })
        assertTrue(before.keys.any { it.endsWith(".lock") })
        val parent = Files.createDirectory(sandbox.resolve("h1-hashes-positive"))
        owner(f).use { o ->
            val output = o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            assertTrue(output.manifest.size >= 12)
            for (record in output.manifest) {
                val captured = output.path.resolve(record.generation).resolve(record.name)
                assertEquals(record.sha256, hex(digest(Files.readAllBytes(captured))))
            }
            assertEquals(before, hardenP1OriginalSha256(f.root))
        }
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP1H1OriginalSha256NegativeWalChecksumFailureIsNonMutating() {
        val (f, source) = g3BMaterialFixture()
        val wal = source.resolveSibling(source.fileName.toString() + "-wal")
        val corrupted = Files.readAllBytes(wal)
        corrupted[corrupted.lastIndex] = (corrupted.last().toInt() xor 1).toByte()
        Files.write(wal, corrupted)
        val before = hardenP1OriginalSha256(f.root)
        val parent = Files.createDirectory(sandbox.resolve("h1-hashes-negative"))
        owner(f).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            }
        }
        assertG3NoOutput(parent)
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP1H2TransversalLeaseEpochStagingRevokeAndNewOwnerRecovery() {
        val (f, _) = g3BMaterialFixture()
        val before = hardenP1OriginalSha256(f.root)
        val parent = Files.createDirectory(sandbox.resolve("h2-transversal"))
        owner(f).use { live ->
            // G3B's material-WAL stage authenticates the scoped snapshot epoch itself.
            // G2's legacy epoch profile rejects nonempty material WAL by design.
            val accepted = live.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            assertTrue(accepted.path.startsWith(parent))
            assertEquals(before, hardenP1OriginalSha256(f.root))
            f.hostClosed.set(false)
            assertThrows(IllegalStateException::class.java) { live.assertFilesystemLeaseLiveDevOnly() }
            f.hostClosed.set(true)
            assertThrows(IllegalStateException::class.java) {
                live.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            }
            assertEquals(1L, Files.list(parent).use { it.count() })
        }
        owner(f).use { recovered ->
            // Fresh owner authenticates the new epoch under G3B material-WAL policy.
            val newCopy = recovered.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            assertTrue(Files.isDirectory(newCopy.path, NOFOLLOW_LINKS))
            assertEquals(2L, Files.list(parent).use { it.count() })
        }
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP1H3CrashOrphanIsRetainedButNeverSelectedByFreshStaging() {
        val (f, _) = g3BMaterialFixture()
        val before = hardenP1OriginalSha256(f.root)
        val parent = Files.createDirectory(sandbox.resolve("h3-orphan"))
        assertEquals("G4_CHILD_HALTED_BEFORE_STAGE_RETURN", g4ProcessOutput(g4Child("crash", f, parent), 79))
        val orphan = Files.list(parent).use { it.toList().single() }
        assertTrue(Files.isDirectory(orphan.resolve("source"), NOFOLLOW_LINKS))
        assertFalse(Files.exists(orphan.resolve(".verification"), NOFOLLOW_LINKS))
        val orphanHashes = hardenP1OriginalSha256(orphan)
        owner(f).use { fresh ->
            val stage = fresh.stageMaterialWalSnapshotDevOnly(f.ticket.operation, parent)
            assertFalse(stage.path == orphan)
            assertTrue(stage.path.startsWith(parent))
            assertEquals(2L, Files.list(parent).use { it.count() })
            assertEquals(orphanHashes, hardenP1OriginalSha256(orphan))
            assertEquals(before, hardenP1OriginalSha256(f.root))
        }
        assertTrue(Files.isDirectory(orphan, NOFOLLOW_LINKS)) // no implicit deletion or reuse
        assertEquals(before, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP1H3SealVerifiedStageOnlyAfterFullValidation() {
        val (f, _) = g3BMaterialFixture()
        val original = hardenP1OriginalSha256(f.root)
        val dest = Files.createDirectory(sandbox.resolve("h3-seal-positive"))
        owner(f).use { o ->
            val stage = o.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertTrue(stage.path.fileName.toString().startsWith("faro-g3a-verified-"))
            assertFalse(Files.exists(stage.path.resolve(".verification"), NOFOLLOW_LINKS))
            assertEquals(1L, Files.list(dest).use { it.count() })
            assertTrue(stage.manifest.any { it.name.endsWith("-wal") && it.bytes > 32L })
            for (entry in stage.manifest) {
                assertEquals(entry.sha256, hex(digest(
                    Files.readAllBytes(stage.path.resolve(entry.generation).resolve(entry.name))
                )))
            }
            assertEquals(original, hardenP1OriginalSha256(f.root))
        }
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP1H3SealCrashKeepsPendingAndFreshStagePublishesVerified() {
        val (f, _) = g3BMaterialFixture()
        val original = hardenP1OriginalSha256(f.root)
        val dest = Files.createDirectory(sandbox.resolve("h3-seal-crash"))
        assertEquals("G4_CHILD_HALTED_BEFORE_STAGE_RETURN", g4ProcessOutput(g4Child("crash", f, dest), 79))
        val orphan = Files.list(dest).use { it.toList().single() }
        assertTrue(orphan.fileName.toString().startsWith("faro-g3a-pending-"))
        assertTrue(Files.isDirectory(orphan.resolve("source"), NOFOLLOW_LINKS))
        val orphanHash = hardenP1OriginalSha256(orphan)
        owner(f).use { fresh ->
            val stage = fresh.stageMaterialWalSnapshotDevOnly(f.ticket.operation, dest)
            assertTrue(stage.path.fileName.toString().startsWith("faro-g3a-verified-"))
            assertFalse(stage.path == orphan)
            assertEquals(2L, Files.list(dest).use { it.count() })
            assertEquals(orphanHash, hardenP1OriginalSha256(orphan))
            assertEquals(original, hardenP1OriginalSha256(f.root))
        }
        assertTrue(Files.isDirectory(orphan, NOFOLLOW_LINKS))
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP2H1PrivateSealSymlinkIsNeverAdmission() {
        val (f, image) = p2AdmissionImage("harden-p2-h1-seal")
        val original = hardenP1OriginalSha256(f.root)
        val seal = image.root.resolve(Sql16DevBootstrapImage.SEAL)
        val kept = sandbox.resolve("harden-p2-h1-seal-kept")
        Files.move(seal, kept)
        Files.createSymbolicLink(seal, kept)
        assertThrows(IllegalStateException::class.java) {
            Sql16DevBootstrapImage.requirePristine(image)
        }
        assertTrue(Files.isSymbolicLink(seal))
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP2H2ForeignExpectedSealDigestCannotAdoptImage() {
        val (f, image) = p2AdmissionImage("harden-p2-h2-digest")
        val original = hardenP1OriginalSha256(f.root)
        val alien = image.copy(expectedSealSha256 = "0".repeat(64))
        assertThrows(IllegalStateException::class.java) {
            Sql16DevBootstrapImage.requirePristine(alien)
        }
        Sql16DevBootstrapImage.requirePristine(image)
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP2H3TwoValidlyNamedPointerTempsCannotBeAdoptedOrDeleted() {
        val (f, image) = p2AdmissionImage("harden-p2-h3-duplicate-pointer")
        val original = hardenP1OriginalSha256(f.root)
        val active = image.root.resolve("bootstrap/active")
        val leftovers = (1..2).map {
            active.resolve(".p2-pointer-" + java.util.UUID.randomUUID() + ".tmp").also { path ->
                Files.writeString(path, "untrusted-pointer")
            }
        }
        val copied = hardenP1OriginalSha256(image.root)
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, f.ticket.operation)
            }
        }
        assertTrue(leftovers.all { Files.isRegularFile(it, NOFOLLOW_LINKS) })
        assertEquals(copied, hardenP1OriginalSha256(image.root))
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

    @Test fun hardenP2H4UnverifiedJournalTempRejectsResumeWithoutCleanup() {
        val (f, image) = p2AdmissionImage("harden-p2-h4-journal-residue")
        val original = hardenP1OriginalSha256(f.root)
        val temp = image.root.resolve("bootstrap/journal/.p2-journal-crash.tmp")
        Files.writeString(temp, "untrusted-journal")
        val copied = hardenP1OriginalSha256(image.root)
        p2CutoverOwner(image).use { o ->
            assertThrows(IllegalStateException::class.java) {
                o.executeBootstrapCutoverDevOnly(image, f.ticket.operation)
            }
        }
        assertTrue(Files.isRegularFile(temp, NOFOLLOW_LINKS))
        assertEquals(copied, hardenP1OriginalSha256(image.root))
        assertEquals(original, hardenP1OriginalSha256(f.root))
    }

}

/** Spawned only by the two disposable root tests above. */
object FaroSql16OfflineStageG4Child {
    @JvmStatic fun main(args: Array<String>) {
        val mode = args[0]
        val root = Path.of(args[1])
        val output = Path.of(args[2])
        val operation = MaintenanceOperationId(args[3])
        val gate = SingleProcessMaterialWriteGate()
        if (mode == "peer") {
            try {
                FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(root, gate) { true }.use {
                    it.assertFilesystemLeaseLiveDevOnly()
                    println("G4_PEER_ACQUIRED")
                }
            } catch (failure: IllegalStateException) {
                if (failure.message?.contains("lease is occupied") != true) throw failure
                println("G4_PEER_BUSY")
            }
            return
        }
        check(mode == "crash")
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(root, gate) {
            if (Files.list(output).use { it.findAny().isPresent }) {
                println("G4_CHILD_HALTED_BEFORE_STAGE_RETURN")
                System.out.flush()
                Runtime.getRuntime().halt(79)
            }
            true
        }.use { it.stageMaterialWalSnapshotDevOnly(operation, output) }
        error("G4 crash fixture must not return a stage")
    }
}


/** Child process fixture; halt deliberately skips close() after the durable pointer append. */
private val RECIPE_CHAT = ConversationId("kitchen-dev-chat")

private fun recipeTestActor(principal: String = "household-dev", epoch: Long = 11L) =
    Sql16DevRecipeActor(principal, epoch, { epoch }, { true }, { true })

private fun testRecipe(revision: Long = 0L) =
    HouseholdRecipe(HouseholdRecipeId("recipes:rice"), if (revision == 0L) "Arroz" else "Arroz familiar", 4,
        listOf(HouseholdRecipeIngredient(HouseholdRecipeStockItemRef("rice"),
            HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT))), revision)

private fun smartPurchase() = Sql16DevSmartCompraCommand.Purchase(HouseholdManualPurchaseReview(
    Sql16DevSmartCompraWriteAdmission.GENERATION, Sql16DevSmartCompraWriteAdmission.PRINCIPAL,
    "11", "smart-purchase-1", "rice", HouseholdNeedQuantity(5000L, HouseholdNeedUnit.UNIT)))

private fun smartReceive(quantity: Long, ledger: Long, intent: String,
    unit: HouseholdNeedUnit = HouseholdNeedUnit.UNIT, item: String = "rice") =
    Sql16DevSmartCompraCommand.Receive(HouseholdStockReceiveReview(HouseholdStockReceiveDevRequest(
        HouseholdStockReceiveReview.OPERATION, HouseholdStockReceiveDevContext(Sql16DevSmartCompraWriteAdmission.PRINCIPAL,
            11L, Sql16DevSmartCompraWriteAdmission.GENERATION, true, true), item, "smart-purchase-1", 1L, intent,
        HouseholdNeedQuantity(quantity, unit)), ledger))

private fun smartPurchaseReviewId() = "smartcompra:" + CanonicalHashBuilder.domain("faro.smartcompra.review.v1")
    .string("principal", Sql16DevSmartCompraWriteAdmission.PRINCIPAL)
    .string("chat", Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_CHAT)
    .string("generation", Sql16DevSmartCompraWriteAdmission.GENERATION.id)
    .string("sequence", Sql16DevSmartCompraWriteAdmission.GENERATION.sequence.toString())
    .string("request", "purchase").string("source", "").sha256Hex()

private fun smartGrant(request: String, command: Sql16DevSmartCompraCommand, epoch: Long = 11L,
    receiptOnly: Boolean = false, live: () -> Boolean = { true },
    fence: ProductChatCommitFence = ProductChatCommitFence { it() }) =
    Sql16DevSmartCompraGrant(ConversationId(Sql16DevSyntheticEnrollment.PRODUCT_SMARTCOMPRA_CHAT), request,
        command, epoch, { epoch }, live, receiptOnly, fence, { 100L },
        when (command) {
            is Sql16DevSmartCompraCommand.Receive -> smartPurchaseReviewId()
            is Sql16DevSmartCompraCommand.Undo -> command.intent.sourceReview.reviewId
            is Sql16DevSmartCompraCommand.Purchase -> null
        })

private fun smartUndo(source: ReviewedConversationApplyResult.Committed, command: Sql16DevSmartCompraCommand.Receive,
    key: String = "undo-receipt", revision: Long = 1L) = Sql16DevSmartCompraCommand.Undo(
    UndoExecuteIntent(source.review.context(), source.receipt, HouseholdStockReceiveReview.OPERATION,
        command.review.request.intentKey, command.payload, 100L), key, revision, 11L)

private fun <T> recipeSynchronous(block: suspend () -> T): T {
    var result: Result<T>? = null
    block.startCoroutine(object : kotlin.coroutines.Continuation<T> {
        override val context = kotlin.coroutines.EmptyCoroutineContext
        override fun resumeWith(resumed: Result<T>) { result = resumed }
    })
    return checkNotNull(result) { "DEV recipe test expected a synchronous SQLite port" }.getOrThrow()
}

internal object FaroSql16W06RecoveryFixtureExport {
    @JvmStatic fun main(args: Array<String>) {
        val out = Files.createDirectory(Path.of(args.single()))
        Sql16DevOwnerOperationPhaseBindingT2Test().apply {
            sandbox = Files.createTempDirectory(out, "synthetic-original-")
            if (System.getenv("FARO_TEST_W07_RETURN") == "1") exportCanonicalW07ReturnFixture(out)
            else exportCanonicalW06RecoveryFixture(out)
        }
    }
}

internal object FaroSql16DevCutoverChild {
    @JvmStatic fun main(args: Array<String>) {
        val image = Sql16DevBootstrapImage.Result(Path.of(args[0]), args[1])
        val operation = MaintenanceOperationId(args[2])
        if (args.getOrNull(3) == "W06_REVOKE_OWNER") {
            val lease = try {
                FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
                    image.root, SingleProcessMaterialWriteGate(), { true },
                )
            } catch (busy: IllegalStateException) {
                if (busy.message == "DEV root lease is occupied") kotlin.system.exitProcess(81)
                throw busy
            }
            lease.use { owner ->
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                val currency = ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS")
                val cash = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("w06-cash")
                val household = Sql16DevW06HouseholdAuthority("w06-human", "host-w06") { null }
                val finance = Sql16DevW06FinanceAdministrator { account, code, _ -> account == cash && code == currency }
                owner.withPinnedW06ReviewApplyDevOnly(image, operation, pointer, args[4], { true }, household, finance,
                    clock = { 100L }) { host ->
                    check(host.financePolicy(cash, currency, RealityW06Sql16PinnedCore.PolicyChange.Revoke(1L)) == 2L)
                }
            }
            return
        }
        FileSql16DevRootLeaseOwner.acquireExistingReadTreeDevOnly(
            image.root, SingleProcessMaterialWriteGate(), { true },
        ).use { owner ->
            if (args.getOrNull(3) == "BATCH_CRASH_BEFORE" || args.getOrNull(3) == "BATCH_CRASH_AFTER") {
                val before = args[3] == "BATCH_CRASH_BEFORE"
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                val actor = Sql16DevRecipeActor("household-dev", 11L, { 11L }, { true }, { true }, { _, _ -> true },
                    { 20_000L }, { 50L }, { count -> if (before && count == 1) Runtime.getRuntime().halt(76) })
                owner.withPinnedRecipeSaveDevOnly(image, operation, pointer, args[4], actor,
                    afterRealityCommitFixture = { if (!before) Runtime.getRuntime().halt(76) }) { host ->
                    val approved = recipeSynchronous { host.reviews(RECIPE_CHAT) }
                        .single { it.state == ConversationPlanReviewState.APPROVED }
                    host.apply(approved.context())
                    error("Batch did not hit durability edge")
                }
                return
            }
            if (args.getOrNull(3) == "W06_CRASH_BEFORE" || args.getOrNull(3) == "W06_CRASH_AFTER") {
                val before = args[3] == "W06_CRASH_BEFORE"
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                val currency = ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode.of("ARS")
                val cash = ar.com.faro.v5.owner.finance.api.FinanceAccountId.of("w06-cash")
                val purchase = HouseholdManualPurchaseReview(
                    HouseholdReviewGeneration(pointer.generationId.value, pointer.sequence), "w06-human", "host-w06",
                    "w06-purchase", "rice", HouseholdNeedQuantity(1000L, HouseholdNeedUnit.UNIT),
                )
                val expense = ar.com.faro.v5.owner.finance.api.FinanceEntryRecord(
                    ar.com.faro.v5.owner.finance.api.FinanceEntryId.of("draft"), cash, 125L,
                    ar.com.faro.v5.owner.finance.api.FinanceEntryKind.EXPENSE,
                    ar.com.faro.v5.owner.finance.api.FinanceEntryConcept.of("Compra"),
                    ar.com.faro.v5.owner.finance.api.FinanceEntryCategory.of("Cocina"), 1L, 1L,
                )
                val command = Sql16DevW06PurchaseExpense(purchase, expense)
                val household = Sql16DevW06HouseholdAuthority("w06-human", "host-w06") {
                    Sql16DevW06HouseholdAuthority.Quote(currency, 125L, 7L).takeIf { _ -> it == purchase }
                }
                val finance = Sql16DevW06FinanceAdministrator { account, code, _ -> account == cash && code == currency }
                owner.withPinnedW06ReviewApplyDevOnly(image, operation, pointer, args[4], { true }, household, finance,
                    clock = { 100L },
                    beforeCommitFixture = { if (before) Runtime.getRuntime().halt(78) },
                    afterCommitFixture = { if (!before) Runtime.getRuntime().halt(79) },
                ) { host ->
                    check(host.financePolicy(cash, currency, RealityW06Sql16PinnedCore.PolicyChange.Admit(null, 60_000L)) == 1L)
                    val pending = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, command) })
                    val approved = checkNotNull(recipeSynchronous { host.approve(pending.context(), command) })
                    val outcome = host.apply(approved.context(), command)
                    error("W06 child did not reach requested transaction edge: " + outcome)
                }
                return
            }
            if (args.getOrNull(3) in setOf("SMART_UNDO_CRASH_BEFORE", "SMART_UNDO_CRASH_AFTER")) {
                val before = args[3] == "SMART_UNDO_CRASH_BEFORE"
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                val payload = CanonicalPayload.fromEncoded(UndoExecutePayload.FORMAT_ID, java.util.Base64.getDecoder().decode(args[5]))
                val command = Sql16DevSmartCompraCommand.Undo(checkNotNull(UndoExecutePayload.decode(payload)), "undo-crash", 1L, 11L)
                var applying = false
                var commits = 0
                val grant = smartGrant(command.undoIntentKey, command, fence = ProductChatCommitFence { action ->
                    if (applying && ++commits == 2 && before) Runtime.getRuntime().halt(86)
                    action()
                })
                owner.withPinnedSmartCompraDevOnly(Sql16DevSyntheticEnrollment.Expected(operation, pointer, image.expectedSealSha256),
                    args[4], grant, afterCommit = { if (!before) Runtime.getRuntime().halt(87) }) { host ->
                    val approval = checkNotNull(host.approve(checkNotNull(host.submit()).context()))
                    applying = true
                    host.apply(approval.context())
                    error("SmartCompra Undo child did not hit durability edge")
                }
                return
            }
            if (args.getOrNull(3) == "SMART_CRASH_BEFORE" || args.getOrNull(3) == "SMART_CRASH_AFTER") {
                val before = args[3] == "SMART_CRASH_BEFORE"
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                var applying = false
                var commits = 0
                val grant = smartGrant("purchase", smartPurchase(), fence = ProductChatCommitFence { action ->
                    if (applying && ++commits == 2 && before) Runtime.getRuntime().halt(86)
                    action()
                })
                owner.withPinnedSmartCompraDevOnly(Sql16DevSyntheticEnrollment.Expected(operation, pointer, image.expectedSealSha256),
                    args[4], grant, afterCommit = { if (!before) Runtime.getRuntime().halt(87) }) { host ->
                    val approval = checkNotNull(host.approve(checkNotNull(host.submit()).context()))
                    applying = true
                    host.apply(approval.context())
                    error("SmartCompra child did not hit durability edge")
                }
                return
            }
            if (args.getOrNull(3) == "RECIPE_CRASH") {
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                owner.withPinnedRecipeSaveDevOnly(image, operation, pointer, args[4], recipeTestActor(),
                    afterRealityCommitFixture = { Runtime.getRuntime().halt(76) }) { host ->
                    val draft = checkNotNull(recipeSynchronous { host.submit(RECIPE_CHAT, "crash", testRecipe()) })
                    val approved = checkNotNull(recipeSynchronous { host.approve(draft.context()) })
                    host.apply(approved.context())
                    error("Recipe child did not hit the durable Reality receipt edge")
                }
                return
            }
            if (args.getOrNull(3) == "PIN_WAL") {
                val pin = args[4]
                val pointer = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                check(owner.materialTargetPinDevOnly(image, operation, pointer, pin) == pin)
                val path = image.root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(pointer.generationId))
                    .resolve(GenerationStoreFiles.WORKSPACE)
                androidx.sqlite.driver.bundled.BundledSQLiteDriver().open(path.toString(),
                    androidx.sqlite.driver.bundled.SQLITE_OPEN_READWRITE or androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW).use { db ->
                    db.prepare("PRAGMA journal_mode=WAL").use { row -> check(row.step() && row.getText(0) == "wal") }
                    db.execSQL("PRAGMA synchronous=FULL")
                    db.execSQL("PRAGMA wal_autocheckpoint=0")
                    db.execSQL("BEGIN IMMEDIATE")
                    db.execSQL("CREATE TABLE a3_pin_probe(id INTEGER NOT NULL)")
                    db.execSQL("INSERT INTO a3_pin_probe VALUES (7)")
                    db.execSQL("COMMIT")
                    check(owner.materialTargetPinDevOnly(image, operation, pointer, pin) == pin)
                    Runtime.getRuntime().halt(76)
                }
            }
            val target = args.getOrNull(3)?.let { Sql16DevBootstrapCutover.DurableEdge.valueOf(it) }
                ?: Sql16DevBootstrapCutover.DurableEdge.SWITCH_POINTER
            if (target == Sql16DevBootstrapCutover.DurableEdge.MATERIAL_FENCE_BEFORE_PUBLISH ||
                target == Sql16DevBootstrapCutover.DurableEdge.MATERIAL_FENCE_DURABLE) {
                val selected = checkNotNull(FileSql16DevTypedCoreRecordsReader(image.root).readPointerFull())
                owner.reserveBootstrapMaterialFenceDevOnly(image, operation, selected) {
                    if (it == target) Runtime.getRuntime().halt(76)
                }
                error("Expected child fault at material fence publication")
            }
            val request = if (target == Sql16DevBootstrapCutover.DurableEdge.ROLLBACK_LINK_CREATED)
                Sql16DevBootstrapCutover.Request.ROLLBACK else Sql16DevBootstrapCutover.Request.START_OR_RESUME
            owner.executeBootstrapCutoverDevOnly(image, operation, request) {
                if (it == target) Runtime.getRuntime().halt(76)
            }
        }
        error("Expected child fault after durable SQL16 DEV pointer")
    }
}


internal object FaroSql16KitchenDevFixtureExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size in 1..2)
        val sandbox = Files.createTempDirectory("faro-w05-android-fixture-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportKitchenAndroidFixture(Path.of(args[0]), args.getOrNull(1))
            }
        } finally {
            Files.walk(sandbox).use { tree -> tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }
}

internal object FaroSql16RadarBatchAndroidFixtureExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-w09-android-fixture-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportW09RadarAndroidFixture(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree -> tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }
}

/** Offline packaging only: emits an image contract, never a user/owner ticket or inode pin. */
internal object FaroSql16SyntheticDevEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-w09-synthetic-dev-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportW09SyntheticDevEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


/** Offline synthetic image producer only. The archive contains no permissions or authentic Apply receipts. */
internal object FaroSql16ReviewSyntheticEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-w10-synthetic-review-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportW10ReviewSyntheticEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree -> tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }
}


internal object FaroProductObjectiveSyntheticEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-objective-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductObjectiveSyntheticEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductMatterEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-matter-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                val anchor = System.getenv("FARO_D01_M4_1A_MATTER_ANCHOR")?.let { raw ->
                    require(raw.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))
                    java.time.LocalDate.parse(raw).also { require(it.toString() == raw) }
                }
                exportProductMatterEnrollment(Path.of(args[0]), anchor)
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductObligationEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-obligation-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductObligationEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


internal object FaroProductFinanceSyntheticEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-finance-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductFinanceSyntheticEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


internal object FaroProductFinanceDashboardEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox=Files.createTempDirectory("faro-product-dashboard-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox=sandbox
                exportProductFinanceDashboardEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree -> tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }
}

// Separate build-time writer-seed package; no business owner granted by authoring.
internal object FaroProductFinanceWriteEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-finance-write-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductFinanceWriteEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


internal object FaroProductAccountEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-account-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductAccountEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductObjectiveWriteEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-objective-write-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductObjectiveWriteEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductMatterWriteEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-matter-write-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductMatterWriteEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductExpenseEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-expense-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductExpenseEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductIncomeEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-income-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductIncomeEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductTransferEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-transfer-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductTransferEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


internal object FaroProductKitchenEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-kitchen-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductKitchenEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}


internal object FaroProductKitchenMenuEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-kitchen-menu-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductKitchenMenuEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductSmartCompraEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-kitchen-menu-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductSmartCompraEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree ->
                tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) }
            }
        }
    }
}

internal object FaroProductCommerceEnrollmentExport {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size == 1)
        val sandbox = Files.createTempDirectory("faro-product-commerce-build-")
        try {
            Sql16DevOwnerOperationPhaseBindingT2Test().apply {
                this.sandbox = sandbox
                exportProductCommerceEnrollment(Path.of(args[0]))
            }
        } finally {
            Files.walk(sandbox).use { tree -> tree.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }
}
