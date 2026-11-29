package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.BootstrapPhase
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind
import ar.com.faro.v5.maintenance.StorageGenerationId

/**
 * S0B1C2A DEV: data-only phase classification for future SQL16 admission.
 *
 * Neither result permits activation. PRE requires a fresh SQL15-pinned
 * operation/lease witness; POST requires a DIFFERENT SQL16-selected runtime
 * witness. A prior receipt or a cached result can never replace either.
 * No I/O, callback, pointer CAS, mutation, or GenerationPreSwitchAdmissionPort.
 */
internal object Sql16PreSwitchPhasePolicyDev {
    enum class Decision {
        STOP,
        PRE_POINTER_INSPECTION_REQUIRED,
        POST_POINTER_RUNTIME_WITNESS_REQUIRED,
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
            journal.materialWritesAccepted || replayFenceInstalled ||
            originSql15.sequence == Long.MAX_VALUE
        ) return Decision.STOP

        // The only permitted switch edge is one full sequence step. A source
        // or target with the same generation ID but a recycled sequence is STOP.
        val publishedTarget = ActiveGenerationPointer(
            originSql15.sequence + 1L, targetSql16,
        )
        return when (journal.phase) {
            BootstrapPhase.VALIDATED ->
                if (selected == originSql15) Decision.PRE_POINTER_INSPECTION_REQUIRED
                else Decision.STOP

            BootstrapPhase.SWITCH_PREPARED ->
                when (selected) {
                    originSql15 -> Decision.PRE_POINTER_INSPECTION_REQUIRED
                    publishedTarget -> Decision.POST_POINTER_RUNTIME_WITNESS_REQUIRED
                    else -> Decision.STOP
                }

            BootstrapPhase.SWITCHED,
            BootstrapPhase.HEALTH_VERIFIED ->
                if (selected == publishedTarget) Decision.POST_POINTER_RUNTIME_WITNESS_REQUIRED
                else Decision.STOP

            else -> Decision.STOP
        }
    }
}
