package ar.com.faro.v5.maintenance

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

internal class Sql16DevIsolatedControlWritersT2Test {
    @TempDir lateinit var sandbox: Path

    private val id = MaintenanceOperationId("p2-control-fixture")
    private val origin = StorageGenerationId("sql15-dev")
    private val target = StorageGenerationId("sql16-dev")
    private val preparing =
        BootstrapJournalEntry(id, MaintenanceOperationKind.RESTORE, origin, target, BootstrapPhase.PREPARING)
    private val staged = BootstrapTransitionPolicy.transition(preparing, BootstrapPhase.STAGED)

    @Test fun legacyJournalCannotCreateInsideIsolatedRoot() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        val journal = FileBootstrapJournal(root)
        assertThrows(IllegalStateException::class.java) { journal.create(preparing) }
        assertNull(journal.read(id))
        assertTrue(journal.pending().isEmpty())
    }

    @Test fun legacyJournalCannotAdvanceExistingRecordViaAliasedRoot() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        val alias = Files.createSymbolicLink(sandbox.resolve("journal-root-alias"), root)
        val prefix = "journal-" + MaintenancePathIdentity.sha256Hex(id.value)
        DurableRecordDirectory(root.resolve("bootstrap/journal")).publish(
            prefix, 1, BootstrapJournalCodec.encode(1, preparing),
        )
        val journal = FileBootstrapJournal(alias)
        assertEquals(preparing, journal.read(id))
        assertThrows(IllegalStateException::class.java) { journal.compareAndSet(preparing, staged) }
        assertEquals(preparing, journal.read(id))
    }

    @Test fun legacyReplayFenceCannotPublishEvenIfMarkerDisappears() {
        val root = Sql16DevPointerRoot.allocate(sandbox)
        Files.delete(root.resolve(Sql16DevPointerRoot.MARKER))
        val fence = FileGenerationReplayFence(root)
        assertThrows(IllegalStateException::class.java) { fence.install(MaintenanceOperationKind.RESTORE, target) }
        assertFalse(fence.isInstalled(MaintenanceOperationKind.RESTORE, target))
    }

    @Test fun ordinaryRootsStillPermitLegacyJournalAndFence() {
        val root = Files.createDirectory(sandbox.resolve("ordinary"))
        val journal = FileBootstrapJournal(root)
        val fence = FileGenerationReplayFence(root)
        journal.create(preparing)
        assertTrue(journal.compareAndSet(preparing, staged))
        assertEquals(staged, journal.read(id))
        fence.install(MaintenanceOperationKind.RESTORE, target)
        fence.install(MaintenanceOperationKind.RESTORE, target)
        assertTrue(fence.isInstalled(MaintenanceOperationKind.RESTORE, target))
    }
}
