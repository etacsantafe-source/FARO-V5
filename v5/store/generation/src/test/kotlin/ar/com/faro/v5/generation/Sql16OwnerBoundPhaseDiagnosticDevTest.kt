package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.StorageGenerationId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * B3C2 20 new synthetic DTO tests. B3C1 previously tested actual owner
 * filesystem binding 65/65; these tests prove diagnostic composition ONLY,
 * not a live owner, PRE/POST authority, SQLite16, CAS or Android.
 */
class Sql16OwnerBoundPhaseDiagnosticDevTest {
    private val operation = MaintenanceOperationId("b3c2-diagnostic-restore")
    private val source = StorageGenerationId("b3c2-sql15")
    private val target = StorageGenerationId("b3c2-sql16")
    private val origin = ActiveGenerationPointer(31L, source)
    private val switched = ActiveGenerationPointer(32L, target)
    private val returned = ActiveGenerationPointer(33L, source)

    private val stopP = Sql16PreSwitchPhasePolicyDev.Decision.STOP
    private val pre = Sql16PreSwitchPhasePolicyDev.Decision.PRE_POINTER_INSPECTION_REQUIRED
    private val post = Sql16PreSwitchPhasePolicyDev.Decision.POST_POINTER_RUNTIME_WITNESS_REQUIRED
    private val stopR = Sql16FullPointerRecoveryPolicyDev.Decision.STOP
    private val needsPre = Sql16FullPointerRecoveryPolicyDev.Decision.PRE_WITNESS_REQUIRED
    private val needsPost = Sql16FullPointerRecoveryPolicyDev.Decision.POST_WITNESS_REQUIRED
    private val recheck =
        Sql16FullPointerRecoveryPolicyDev.Decision.TARGET_FENCED_UNACCEPTED_RECHECK_REQUIRED
    private val noRollback =
        Sql16FullPointerRecoveryPolicyDev.Decision.TARGET_ACCEPTED_WRITES_NO_ROLLBACK
    private val rollbackTarget =
        Sql16FullPointerRecoveryPolicyDev.Decision.ROLLBACK_TARGET_REQUIRES_NEW_WITNESS

    private fun snapshot(
        phase: BootstrapPhase = BootstrapPhase.VALIDATED,
        selected: ActiveGenerationPointer = origin,
        fenced: Boolean = false,
        accepted: Boolean = false,
        original: ActiveGenerationPointer = origin,
        targetId: StorageGenerationId = target,
        journalSequence: Long = 1L,
        ticketSha256: String = "a".repeat(64),
    ): FileSql16DevRootLeaseOwner.ObservedDevOwnerPointerPhaseFence {
        val journal = FileSql16DevRootLeaseOwner.ObservedDevOwnerOperationPhase(
            operationId = operation,
            origin = original,
            targetGenerationId = targetId,
            journalSequence = journalSequence,
            phase = phase,
            materialWritesAccepted = accepted,
            ticketSha256 = ticketSha256,
        )
        val full = FileSql16DevRootLeaseOwner.ObservedDevOwnerPointerPhase(
            operationPhase = journal, selected = selected,
        )
        return FileSql16DevRootLeaseOwner.ObservedDevOwnerPointerPhaseFence(
            pointerPhase = full,
            replayFence = if (fenced) {
                FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.PRESENT_MATCHING
            } else {
                FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.ABSENT
            },
        )
    }

    private fun expect(
        observation: FileSql16DevRootLeaseOwner.ObservedDevOwnerPointerPhaseFence,
        expectedPhase: Sql16PreSwitchPhasePolicyDev.Decision,
        expectedRecovery: Sql16FullPointerRecoveryPolicyDev.Decision,
    ) {
        val result = Sql16OwnerBoundPhaseDiagnosticDev.classifyObservedDevOnly(observation)
        assertEquals(expectedPhase, result.phase)
        assertEquals(expectedRecovery, result.recovery)
    }

    @Test fun b3c2ValidatedAtOriginalAbsentFenceDiagnosesFreshPre() {
        expect(snapshot(), pre, needsPre)
    }

    @Test fun b3c2SwitchPreparedAtOriginalAbsentFenceDiagnosesPre() {
        expect(snapshot(phase = BootstrapPhase.SWITCH_PREPARED), pre, needsPre)
    }

    @Test fun b3c2SwitchPreparedAfterPointerAbsentFenceDiagnosesPost() {
        expect(snapshot(phase = BootstrapPhase.SWITCH_PREPARED, selected = switched),
            post, needsPost)
    }

    @Test fun b3c2SwitchedAtTargetAbsentFenceDiagnosesPost() {
        expect(snapshot(phase = BootstrapPhase.SWITCHED, selected = switched),
            post, needsPost)
    }

    @Test fun b3c2HealthVerifiedAtTargetAbsentFenceDiagnosesPost() {
        expect(snapshot(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched),
            post, needsPost)
    }

    @Test fun b3c2HealthVerifiedWithFenceNoAcceptedWritesNeedsRecheck() {
        expect(snapshot(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched,
            fenced = true), stopP, recheck)
    }

    @Test fun b3c2HealthVerifiedWithFenceAndAcceptedWritesIsNoRollbackDiagnostic() {
        expect(snapshot(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched,
            fenced = true, accepted = true), stopP, noRollback)
    }

    @Test fun b3c2CompletedWithFenceAndAcceptedWritesIsNoRollbackDiagnostic() {
        expect(snapshot(phase = BootstrapPhase.COMPLETED, selected = switched,
            fenced = true, accepted = true), stopP, noRollback)
    }

    @Test fun b3c2ValidatedAtOriginButPrematureFenceStopsBoth() {
        expect(snapshot(fenced = true), stopP, stopR)
    }

    @Test fun b3c2SwitchPreparedTargetWithFenceStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.SWITCH_PREPARED, selected = switched,
            fenced = true), stopP, stopR)
    }

    @Test fun b3c2SwitchedTargetWithFenceButNotHealthVerifiedStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.SWITCHED, selected = switched,
            fenced = true), stopP, stopR)
    }

    @Test fun b3c2CompletedNoAcceptedWritesWithFenceStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.COMPLETED, selected = switched,
            fenced = true), stopP, stopR)
    }

    @Test fun b3c2SwitchedAcceptedWritesWithFenceStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.SWITCHED, selected = switched,
            fenced = true, accepted = true), stopP, stopR)
    }

    @Test fun b3c2HealthAcceptedWritesWithoutFenceStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.HEALTH_VERIFIED, selected = switched,
            accepted = true), stopP, stopR)
    }

    @Test fun b3c2RollbackPreparedAtTargetOnlyReportsNewWitnessRequired() {
        expect(snapshot(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = switched,
            fenced = true), stopP, rollbackTarget)
    }

    @Test fun b3c2RollbackPreparedAtOriginalSourceSequenceStopsBoth() {
        expect(snapshot(phase = BootstrapPhase.ROLLBACK_PREPARED),
            stopP, stopR)
    }

    @Test fun b3c2RollbackNPlusTwoCannotEnterBoundedOwnerContract() {
        expect(snapshot(phase = BootstrapPhase.ROLLBACK_PREPARED, selected = returned,
            fenced = true), stopP, stopR)
    }

    @Test fun b3c2ForeignOrSameGenerationTargetCannotEnterOwnerSnapshot() {
        expect(snapshot(selected = ActiveGenerationPointer(31L, target)),
            stopP, stopR)
        expect(snapshot(targetId = source), stopP, stopR)
    }

    @Test fun b3c2ZeroJournalSequenceAndMalformedTicketHashBothStop() {
        expect(snapshot(journalSequence = 0L), stopP, stopR)
        expect(snapshot(ticketSha256 = "tampered"), stopP, stopR)
    }

    @Test fun b3c2SequenceOverflowAndAcceptedBeforeSwitchBothStop() {
        val overflowOrigin = ActiveGenerationPointer(Long.MAX_VALUE - 1L, source)
        expect(snapshot(original = overflowOrigin, selected = overflowOrigin),
            stopP, stopR)
        expect(snapshot(accepted = true), stopP, stopR)
    }
}
