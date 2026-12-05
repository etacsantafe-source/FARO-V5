package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind
import ar.com.faro.v5.maintenance.StorageGenerationId

/**
 * S1A DEV: pure, phase-aware recovery classification for SQL16 RESTORE.
 *
 * A decision is NEVER a switch/rollback authority, write grant, cached token,
 * host opening permission, or result of physical inspection.
 * No IO, pointer publication, journal mutation, locks, or Apply here.
 */
internal object Sql16FullPointerRecoveryPolicyDev {
    enum class Decision {
        STOP,
        PRE_WITNESS_REQUIRED,
        POST_WITNESS_REQUIRED,
        TARGET_FENCED_UNACCEPTED_RECHECK_REQUIRED,
        TARGET_ACCEPTED_WRITES_NO_ROLLBACK,
        ROLLBACK_TARGET_REQUIRES_NEW_WITNESS,
        ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS,
    }

    fun classify(
        journal: BootstrapJournalEntry?,
        operation: MaintenanceOperationId,
        originSql15: ActiveGenerationPointer,
        targetSql16: StorageGenerationId,
        selected: ActiveGenerationPointer?,
        replayFenceInstalled: Boolean,
    ): Decision {
        if (journal == null || selected == null ||
            journal.operationId != operation ||
            journal.kind != MaintenanceOperationKind.RESTORE ||
            journal.previousGenerationId != originSql15.generationId ||
            journal.targetGenerationId != targetSql16 ||
            originSql15.generationId == targetSql16 ||
            originSql15.sequence > Long.MAX_VALUE - 2L
        ) return Decision.STOP

        // A switch is exactly N -> N+1; an eligible rollback is N+1 -> N+2.
        // A reused generationId with any other sequence is never equivalent.
        val switched = ActiveGenerationPointer(originSql15.sequence + 1L, targetSql16)
        val returned = ActiveGenerationPointer(
            originSql15.sequence + 2L, originSql15.generationId,
        )

        if (journal.materialWritesAccepted) {
            // Only an already-fenced target in these two phases can be
            // observed as NO_ROLLBACK. This confers no new write authority.
            return if (selected == switched && replayFenceInstalled &&
                journal.phase in setOf(BootstrapPhase.HEALTH_VERIFIED, BootstrapPhase.COMPLETED)
            ) Decision.TARGET_ACCEPTED_WRITES_NO_ROLLBACK else Decision.STOP
        }

        return when (journal.phase) {
            BootstrapPhase.VALIDATED,
            BootstrapPhase.SWITCH_PREPARED,
            BootstrapPhase.SWITCHED,
            BootstrapPhase.HEALTH_VERIFIED -> {
                if (journal.phase == BootstrapPhase.HEALTH_VERIFIED &&
                    selected == switched && replayFenceInstalled
                ) {
                    // replayFence.install precedes markMaterialWritesAccepted:
                    // this state is recoverable, but NEVER a write grant.
                    Decision.TARGET_FENCED_UNACCEPTED_RECHECK_REQUIRED
                } else if (replayFenceInstalled) {
                    Decision.STOP
                } else {
                    when (Sql16PreSwitchPhasePolicyDev.classify(
                        journal, operation, originSql15, targetSql16,
                        selected, replayFenceInstalled = false,
                    )) {
                        Sql16PreSwitchPhasePolicyDev.Decision.PRE_POINTER_INSPECTION_REQUIRED ->
                            Decision.PRE_WITNESS_REQUIRED
                        Sql16PreSwitchPhasePolicyDev.Decision.POST_POINTER_RUNTIME_WITNESS_REQUIRED ->
                            Decision.POST_WITNESS_REQUIRED
                        Sql16PreSwitchPhasePolicyDev.Decision.STOP -> Decision.STOP
                    }
                }
            }
            BootstrapPhase.ROLLBACK_PREPARED -> when (selected) {
                switched -> Decision.ROLLBACK_TARGET_REQUIRES_NEW_WITNESS
                returned -> Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS
                else -> Decision.STOP
            }
            BootstrapPhase.ROLLED_BACK_POST_SWITCH,
            BootstrapPhase.ROLLBACK_VERIFIED ->
                if (selected == returned) Decision.ROLLBACK_SOURCE_REQUIRES_NEW_WITNESS
                else Decision.STOP
            else -> Decision.STOP
        }
    }
}
