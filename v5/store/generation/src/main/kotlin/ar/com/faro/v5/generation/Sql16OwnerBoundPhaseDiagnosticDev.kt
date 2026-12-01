package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.BootstrapJournalEntry
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaintenanceOperationKind

/**
 * B3C2 DEV-only, in-memory diagnostic adapter for the existing B3C1 owner
 * observation and the ORIGINAL two generation policies.
 *
 * NO PRE/POST witness or admission; NO CAS, SQL, WAL, journal mutation, Apply,
 * recovered rollback, host opening or SQL16 ACTIVE. The owner uses an advisory
 * FileLock and cooperative host predicate; a returned DTO is NOT a snapshot
 * certificate. The synthetic captured input is forgeable and NEVER a credential.
 */
internal object Sql16OwnerBoundPhaseDiagnosticDev {
    data class DiagnosticOnly(
        val phase: Sql16PreSwitchPhasePolicyDev.Decision,
        val recovery: Sql16FullPointerRecoveryPolicyDev.Decision,
    )

    private val stopped = DiagnosticOnly(
        Sql16PreSwitchPhasePolicyDev.Decision.STOP,
        Sql16FullPointerRecoveryPolicyDev.Decision.STOP,
    )
    private val canonicalTicketHash = Regex("[0-9a-f]{64}")

    /** Reads the original bounded records through ONE already acquired owner. */
    fun observeAndClassifyDevOnly(
        owner: FileSql16DevRootLeaseOwner,
        operationId: MaintenanceOperationId,
    ): DiagnosticOnly =
        classifyObservedDevOnly(owner.observeOriginalOperationPointerPhaseFenceDevOnly(operationId))

    /**
     * Purely interpret an inert B3C1 DTO. Public constructors on source DTOs
     * permit synthetic test inputs: no caller may turn this function into
     * authorization, especially by supplying a fabricated or cached record.
     */
    fun classifyObservedDevOnly(
        observation: FileSql16DevRootLeaseOwner.ObservedDevOwnerPointerPhaseFence,
    ): DiagnosticOnly {
        val bound = observation.pointerPhase.operationPhase
        val origin = bound.origin
        val target = bound.targetGenerationId
        val selected = observation.pointerPhase.selected
        if (bound.journalSequence <= 0L ||
            !canonicalTicketHash.matches(bound.ticketSha256) ||
            target == origin.generationId ||
            origin.sequence > Long.MAX_VALUE - 2L
        ) return stopped

        // B3C0/B3C1 never returned rollback N+2. Do not silently expand their
        // limited owner contract because the pure recovery policy knows N+2.
        val switched = ActiveGenerationPointer(origin.sequence + 1L, target)
        if (selected != origin && selected != switched) return stopped

        val original = try {
            BootstrapJournalEntry(
                operationId = bound.operationId,
                kind = MaintenanceOperationKind.RESTORE,
                previousGenerationId = origin.generationId,
                targetGenerationId = target,
                phase = bound.phase,
                materialWritesAccepted = bound.materialWritesAccepted,
            )
        } catch (_: IllegalArgumentException) {
            // Invalid synthetic phase/accepted combinations are STOP, not a
            // fabricated diagnostic with authority.
            return stopped
        }
        val installed = when (observation.replayFence) {
            FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.ABSENT -> false
            FileSql16DevRootLeaseOwner.OriginalDevReplayFenceState.PRESENT_MATCHING -> true
        }
        return DiagnosticOnly(
            phase = Sql16PreSwitchPhasePolicyDev.classify(
                original, bound.operationId, origin, target, selected, installed,
            ),
            recovery = Sql16FullPointerRecoveryPolicyDev.classify(
                original, bound.operationId, origin, target, selected, installed,
            ),
        )
    }
}
