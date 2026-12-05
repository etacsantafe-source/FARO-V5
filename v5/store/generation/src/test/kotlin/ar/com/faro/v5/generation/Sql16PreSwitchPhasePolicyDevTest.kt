package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind
import ar.com.faro.v5.maintenance.StorageGenerationId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** S0B1C2A only: NO SQLite, no locks and absolutely no pointer switch. */
class Sql16PreSwitchPhasePolicyDevTest {
    private val operation = MaintenanceOperationId("s0b1c2a-operation")
    private val source = StorageGenerationId("s0b1c2a-sql15-source")
    private val target = StorageGenerationId("s0b1c2a-sql16-target")
    private val origin = ActiveGenerationPointer(31L, source)
    private val published = ActiveGenerationPointer(32L, target)
    private val pre = Sql16PreSwitchPhasePolicyDev.Decision.PRE_POINTER_INSPECTION_REQUIRED
    private val post = Sql16PreSwitchPhasePolicyDev.Decision.POST_POINTER_RUNTIME_WITNESS_REQUIRED
    private val stop = Sql16PreSwitchPhasePolicyDev.Decision.STOP

    private fun entry(
        phase: BootstrapPhase = BootstrapPhase.VALIDATED,
        accepted: Boolean = false,
        kind: MaintenanceOperationKind = MaintenanceOperationKind.RESTORE,
    ) = BootstrapJournalEntry(operation, kind, source, target, phase, accepted)

    private fun classify(
        journal: BootstrapJournalEntry? = entry(),
        op: MaintenanceOperationId = operation,
        initial: ActiveGenerationPointer = origin,
        selected: ActiveGenerationPointer? = initial,
        targetId: StorageGenerationId = target,
        replayFenceInstalled: Boolean = false,
    ) = Sql16PreSwitchPhasePolicyDev.classify(
        journal, op, initial, targetId, selected, replayFenceInstalled,
    )

    @Test fun c4j2s0b1c2aValidatedSql15DemandsFreshPreWitness() {
        assertEquals(pre, classify())
    }

    @Test fun c4j2s0b1c2aSwitchPreparedBeforeCasDemandsPreWitness() {
        assertEquals(pre, classify(journal = entry(BootstrapPhase.SWITCH_PREPARED)))
    }

    @Test fun c4j2s0b1c2aCrashAfterPointerBeforeJournalRequiresNewPostWitness() {
        assertEquals(post, classify(journal = entry(BootstrapPhase.SWITCH_PREPARED), selected = published))
    }

    @Test fun c4j2s0b1c2aSwitchedRequiresIndependentRuntimeWitness() {
        assertEquals(post, classify(journal = entry(BootstrapPhase.SWITCHED), selected = published))
    }

    @Test fun c4j2s0b1c2aHealthVerifiedStillNeedsIndependentRuntimeWitness() {
        assertEquals(post, classify(journal = entry(BootstrapPhase.HEALTH_VERIFIED), selected = published))
    }

    @Test fun c4j2s0b1c2aMissingJournalStops() {
        assertEquals(stop, classify(journal = null))
    }

    @Test fun c4j2s0b1c2aForeignOperationCannotBorrowJournal() {
        assertEquals(stop, classify(op = MaintenanceOperationId("s0b1c2a-other-operation")))
    }

    @Test fun c4j2s0b1c2aNonRestoreKindNeverHasSql16Authority() {
        assertEquals(stop, classify(journal = entry(kind = MaintenanceOperationKind.MIGRATION)))
        assertEquals(stop, classify(journal = entry(kind = MaintenanceOperationKind.RESET)))
    }

    @Test fun c4j2s0b1c2aChangedOriginOrTargetIsRefused() {
        assertEquals(stop, classify(journal = entry().copy(previousGenerationId = StorageGenerationId("foreign-source"))))
        assertEquals(stop, classify(journal = entry().copy(targetGenerationId = StorageGenerationId("foreign-target"))))
        assertEquals(stop, classify(targetId = source))
    }

    @Test fun c4j2s0b1c2aMissingSelectedPointerStops() {
        assertEquals(stop, classify(selected = null))
    }

    @Test fun c4j2s0b1c2aSourceGenerationIdSameButSequenceAbaStops() {
        assertEquals(stop, classify(selected = ActiveGenerationPointer(33L, source)))
    }

    @Test fun c4j2s0b1c2aTargetGenerationIdSameButExtraSequenceStops() {
        assertEquals(stop, classify(journal = entry(BootstrapPhase.SWITCHED),
            selected = ActiveGenerationPointer(34L, target)))
    }

    @Test fun c4j2s0b1c2aUnknownSelectedTargetStops() {
        assertEquals(stop, classify(journal = entry(BootstrapPhase.SWITCH_PREPARED),
            selected = ActiveGenerationPointer(32L, StorageGenerationId("foreign-target"))))
    }

    @Test fun c4j2s0b1c2aAcceptedWritesOrReplayFenceStop() {
        assertEquals(stop, classify(journal = entry(BootstrapPhase.SWITCHED, accepted = true),
            selected = published))
        assertEquals(stop, classify(replayFenceInstalled = true))
    }

    @Test fun c4j2s0b1c2aAllOtherBootstrapPhasesStop() {
        val stopped = listOf(
            BootstrapPhase.PREPARING, BootstrapPhase.STAGED,
            BootstrapPhase.CLEANUP_PENDING, BootstrapPhase.COMPLETED,
            BootstrapPhase.ROLLBACK_PREPARED, BootstrapPhase.ROLLED_BACK_POST_SWITCH,
            BootstrapPhase.ROLLBACK_VERIFIED, BootstrapPhase.ABORTED_PRE_SWITCH,
        )
        for (phase in stopped) {
            assertEquals(stop, classify(journal = entry(phase), selected = published), phase.name)
            assertEquals(stop, classify(journal = entry(phase)), phase.name)
        }
    }

    @Test fun c4j2s0b1c2aSequenceOverflowStopsBeforeAnyFutureCas() {
        val nearOverflow = ActiveGenerationPointer(Long.MAX_VALUE, source)
        assertEquals(stop, classify(initial = nearOverflow, selected = nearOverflow))
    }
}
