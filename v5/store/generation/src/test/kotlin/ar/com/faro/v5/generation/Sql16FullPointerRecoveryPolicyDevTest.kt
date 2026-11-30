package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind
import ar.com.faro.v5.maintenance.StorageGenerationId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Pure S1A decisions. No SQLite, FileLock, pointer or journal writes. */
class Sql16FullPointerRecoveryPolicyDevTest {
    private val operation = MaintenanceOperationId("s1a-original-operation")
    private val source = StorageGenerationId("s1a-sql15")
    private val target = StorageGenerationId("s1a-sql16")
    private val origin = ActiveGenerationPointer(101L, source)
    private val switched = ActiveGenerationPointer(102L, target)
    private val returned = ActiveGenerationPointer(103L, source)
    private val d = Sql16FullPointerRecoveryPolicyDev.Decision

    private fun classify(
        phase: BootstrapPhase = BootstrapPhase.VALIDATED,
        selected: ActiveGenerationPointer? = origin,
        accepted: Boolean = false,
        fenced: Boolean = false,
        operationArg: MaintenanceOperationId = operation,
        kind: MaintenanceOperationKind = MaintenanceOperationKind.RESTORE,
        previous: StorageGenerationId = source,
        journalTarget: StorageGenerationId = target,
        originArg: ActiveGenerationPointer = origin,
        absent: Boolean = false,
    ): Sql16FullPointerRecoveryPolicyDev.Decision =
        Sql16FullPointerRecoveryPolicyDev.classify(
            if (absent) null else BootstrapJournalEntry(
                operation, kind, previous, journalTarget, phase, accepted,
            ),
            operationArg, originArg, target, selected, fenced,
        )

    @Test fun s1aValidatedNeedsPre() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.PRE_WITNESS_REQUIRED, classify())
    }

    @Test fun s1aSwitchPreparedAtOriginNeedsPre() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.PRE_WITNESS_REQUIRED, classify(phase = BootstrapPhase.SWITCH_PREPARED))
    }

    @Test fun s1aSwitchPreparedAfterPointerPublishNeedsPost() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.POST_WITNESS_REQUIRED, classify(phase = BootstrapPhase.SWITCH_PREPARED, selected = switched))
    }

    @Test fun s1aSwitchedNeedsPost() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.POST_WITNESS_REQUIRED, classify(phase = BootstrapPhase.SWITCHED, selected = switched))
    }

    @Test fun s1aHealthWithoutFenceNeedsPost() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.POST_WITNESS_REQUIRED, classify(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched))
    }

    @Test fun s1aHealthFenceBeforeWriteAcceptanceNeedsRecheck() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.TARGET_FENCED_UNACCEPTED_RECHECK_REQUIRED, classify(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched, fenced = true))
    }

    @Test fun s1aHealthAcceptedWritesForbidsRollback() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.TARGET_ACCEPTED_WRITES_NO_ROLLBACK, classify(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched, accepted = true, fenced = true))
    }

    @Test fun s1aCompletedAcceptedWritesForbidsRollback() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.TARGET_ACCEPTED_WRITES_NO_ROLLBACK, classify(phase = BootstrapPhase.COMPLETED, selected = switched, accepted = true, fenced = true))
    }

    @Test fun s1aRollbackPreparedStillAtTargetNeedsWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_TARGET_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = switched))
    }

    @Test fun s1aRollbackPreparedTargetWithExistingFenceNeedsWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_TARGET_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = switched, fenced = true))
    }

    @Test fun s1aRollbackPreparedAfterRollbackCasNeedsSourceWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = returned))
    }

    @Test fun s1aRollbackPreparedAfterCasWithFenceNeedsSourceWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = returned, fenced = true))
    }

    @Test fun s1aRolledBackPostSwitchNeedsSourceWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLED_BACK_POST_SWITCH, selected = returned))
    }

    @Test fun s1aRollbackVerifiedFenceRemainsNeedsSourceWitness() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS, classify(phase = BootstrapPhase.ROLLBACK_VERIFIED, selected = returned, fenced = true))
    }

    @Test fun s1aMissingJournalStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(absent = true))
    }

    @Test fun s1aMissingSelectedStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(selected = null))
    }

    @Test fun s1aOtherOperationStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(operationArg = MaintenanceOperationId("foreign-s1a-operation")))
    }

    @Test fun s1aMigrationKindStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(kind = MaintenanceOperationKind.MIGRATION))
    }

    @Test fun s1aResetKindStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(kind = MaintenanceOperationKind.RESET))
    }

    @Test fun s1aDifferentJournalSourceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(previous = StorageGenerationId("foreign-source")))
    }

    @Test fun s1aDifferentJournalTargetStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(journalTarget = StorageGenerationId("foreign-target")))
    }

    @Test fun s1aOriginFullPointerMismatchStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(originArg = ActiveGenerationPointer(109L, source)))
    }

    @Test fun s1aOriginSameIdDifferentSequenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(selected = returned))
    }

    @Test fun s1aTargetSequenceAbaStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.SWITCHED, selected = ActiveGenerationPointer(104L, target)))
    }

    @Test fun s1aRollbackAtOriginalSequenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = origin))
    }

    @Test fun s1aRollbackSequenceAbaStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = ActiveGenerationPointer(105L, source)))
    }

    @Test fun s1aSwitchedAcceptedEvenWithFenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.SWITCHED, selected = switched, accepted = true, fenced = true))
    }

    @Test fun s1aHealthAcceptedWithoutFenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched, accepted = true))
    }

    @Test fun s1aCompletedUnacceptedFenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.COMPLETED, selected = switched, fenced = true))
    }

    @Test fun s1aValidatedFenceBeforeSwitchStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(fenced = true))
    }

    @Test fun s1aSwitchPreparedTargetWithFenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.SWITCH_PREPARED, selected = switched, fenced = true))
    }

    @Test fun s1aRollbackJournalAtTargetAfterRollbackStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.ROLLED_BACK_POST_SWITCH, selected = switched))
    }

    @Test fun s1aUnsupportedPreparingStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.PREPARING))
    }

    @Test fun s1aUnsupportedStagedStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.STAGED))
    }

    @Test fun s1aUnsupportedCleanupPendingStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.CLEANUP_PENDING, selected = switched))
    }

    @Test fun s1aUnsupportedAbortedStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.ABORTED_PRE_SWITCH))
    }

    @Test fun s1aOriginSequenceOverflowStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(originArg = ActiveGenerationPointer(Long.MAX_VALUE - 1L, source), selected = ActiveGenerationPointer(Long.MAX_VALUE - 1L, source)))
    }

    @Test fun s1aPostWithSelectedSourceReturnsStop() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.SWITCHED))
    }

    @Test fun s1aAcceptedTargetAtWrongSequenceStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.COMPLETED, selected = ActiveGenerationPointer(104L, target), accepted = true, fenced = true))
    }

    @Test fun s1aRollbackVerifiedAtOriginalPointerStops() {
        assertEquals(Sql16FullPointerRecoveryPolicyDev.Decision.STOP, classify(phase = BootstrapPhase.ROLLBACK_VERIFIED, selected = origin))
    }

}
