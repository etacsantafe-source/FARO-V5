package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.objectives.api.*
import ar.com.faro.v5.owner.matters.api.*
import ar.com.faro.v5.owner.reminders.api.*
import ar.com.faro.v5.store.reality.Sql16DevReminderAdmission
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.store.reality.Sql16DevObjectiveCreateAdmission
import ar.com.faro.v5.store.reality.Sql16DevMatterCreateAdmission
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path
import java.util.UUID

sealed interface BetaPlanningCreateIntent {
    val requestId: String
    val chat: ConversationId
    val operation: OperationId
    val payload: CanonicalPayload
    val expectedRevision: Long
    val isObjective get() = this is Objective || this is ObjectiveMutation
    val isMatter get() = this is Matter || this is MatterMutation
    val isMutation get() = this is ObjectiveMutation || this is MatterMutation || this is Reminder
    data class Reminder(override val requestId: String, override val chat: ConversationId,
        val intent: S4W03ReminderIntent) : BetaPlanningCreateIntent {
        override val operation get() = intent.operation
        override val payload get() = S4W03ReminderMutationPayload.encode(intent)
        override val expectedRevision get() = intent.expectedRevision
    }
    data class ObjectiveMutation(override val requestId: String, override val chat: ConversationId,
        val intent: Sql16DevObjectiveCreateAdmission.BetaMutationIntent) : BetaPlanningCreateIntent {
        override val operation get() = intent.operation
        override val payload get() = intent.payload
        override val expectedRevision get() = intent.expectedRevision
    }
    data class MatterMutation(override val requestId: String, override val chat: ConversationId,
        val intent: MatterReviewIntent) : BetaPlanningCreateIntent {
        override val operation get() = intent.operation
        override val payload get() = MatterReviewPayload.encode(intent)
        override val expectedRevision get() = intent.expectedRevision
        init {
            require(expectedRevision in 1L until Long.MAX_VALUE && intent.change !is MatterReviewChange.Create &&
                intent.undoOfSequence == null)
        }
    }
    data class Objective(override val requestId: String, override val chat: ConversationId,
        val intent: ObjectiveEditIntent) : BetaPlanningCreateIntent {
        override val operation get() = ObjectiveReviewOperations.CREATE
        override val payload get() = ObjectiveEditPayload.encode(intent)
        override val expectedRevision get() = intent.expectedRevision
        init { require(expectedRevision in 0L until Long.MAX_VALUE) }
    }
    data class Matter(override val requestId: String, override val chat: ConversationId,
        val intent: MatterReviewIntent) : BetaPlanningCreateIntent {
        override val operation get() = MatterReviewOperations.CREATE
        override val payload get() = MatterReviewPayload.encode(intent)
        override val expectedRevision get() = intent.expectedRevision
        init {
            require(expectedRevision in 0L until Long.MAX_VALUE && intent.change is MatterReviewChange.Create &&
                intent.undoOfSequence == null)
        }
    }
}
enum class BetaPlanningGesture { OPEN_REVIEW, APPROVE, DISCARD, APPLY, RECOVER }
data class BetaPlanningAction(val intent: BetaPlanningCreateIntent, val gesture: BetaPlanningGesture,
    val expectedWorkspaceRevision: Long, val reviewContext: ConversationPlanReviewContext? = null) {
    init {
        require(intent.requestId.matches(Regex("[A-Za-z0-9:_-]{1,90}")) && expectedWorkspaceRevision >= 0L)
        require((gesture == BetaPlanningGesture.OPEN_REVIEW) == (reviewContext == null))
        require(reviewContext == null || reviewContext.conversationId == intent.chat)
    }
    val requiresOwner get() = gesture == BetaPlanningGesture.APPLY || gesture == BetaPlanningGesture.RECOVER
}

data class BetaPlanningDisplay(val context: ConversationPlanReviewContext, val workspaceRevision: Long,
    val state: ConversationPlanReviewState, val receipt: ExecutionReceipt? = null)
sealed interface BetaPlanningResult {
    data class Observed(val display: BetaPlanningDisplay) : BetaPlanningResult
    data object Denied : BetaPlanningResult
    data object Unavailable : BetaPlanningResult
    data object Unknown : BetaPlanningResult
}

/** Exclusive authenticated C2 phase borrow; only the typed Objective/Matter CREATE host
 * receives these two private handles. No generic mutable graph. */
internal class BetaGenesisPlanningMaterialScope(
    private val directory: Path,
    private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    internal val physical: FileDevRootLease.BetaRealityWitness,
    private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val ownerThread = Thread.currentThread()
    private var live = true
    private var used = false
    private val pointer = evidence.material.pointer
    internal fun requirePhysical() {
        check(live && Thread.currentThread() === ownerThread)
        check(physical.requireRealityFile(gate, pointer.generationId.value, pointer.sequence) ==
            directory.resolve(GenerationStoreFiles.REALITY))
    }
    internal fun requireLive() { requirePhysical(); fence(); requirePhysical() }
    internal fun invalidate() { check(Thread.currentThread() === ownerThread); live = false }

    private val catalog = BuiltInContractCatalog.create()

    private fun matchesMatterMutation(intent: MatterReviewIntent, record: MatterRecord): Boolean {
        if (record.id != intent.id || record.updatedAtEpochMillis != intent.recordedAtEpochMillis ||
            intent.undoOfSequence != null) return false
        val event = record.details.history.lastOrNull() ?: return false
        if (event.recordedAtEpochMillis != intent.recordedAtEpochMillis || event.resultingStatus != record.status) return false
        return when (val change = intent.change) {
            is MatterReviewChange.Create -> false
            is MatterReviewChange.Edit -> event.kind == MatterHistoryKind.EDITED && event.reason == change.reason &&
                record.title == change.form.title && record.detail == change.form.detail &&
                record.details.priority == change.form.priority && record.details.reviewDate == change.form.reviewDate &&
                record.dueAtEpochMillis == change.form.dueAtEpochMillis
            is MatterReviewChange.Transition -> event.kind == MatterHistoryKind.STATUS_CHANGED && event.reason == change.reason &&
                record.status == change.after &&
                record.details.history.getOrNull(record.details.history.size - 2)?.resultingStatus == change.before
            is MatterReviewChange.Snooze -> event.kind == MatterHistoryKind.EDITED && event.reason == change.reason &&
                record.dueAtEpochMillis == change.dueAtEpochMillis
        }
    }

    private fun describeObjectiveMutation(intent: Sql16DevObjectiveCreateAdmission.BetaMutationIntent): String {
        fun report(value: ObjectiveProgressReport): String =
            "Fecha: ${value.localDate}\nInforme: ${value.explanation}\nMedición: " +
                (value.reading?.let { "${it.value} ${it.unit.label} (${it.unit.kind})" } ?: "sin medición")
        val change = when (intent) {
            is Sql16DevObjectiveCreateAdmission.BetaMutationIntent.Edit -> intent.value.form.let { f ->
                "Editar objetivo: ${f.title.value}\nDetalle: ${f.detail.value}\nPrioridad: ${f.priority}\nFecha: ${f.dueDate ?: "sin fecha"}\nMeta: " +
                    (f.target?.let { "${it.value} ${it.unit.label} (${it.unit.kind})" } ?: "sin meta")
            }
            is Sql16DevObjectiveCreateAdmission.BetaMutationIntent.History -> when (val event = intent.value.entry.change) {
                is ObjectiveHistoryChange.Progress -> "Registrar progreso\n" + report(event.report)
                is ObjectiveHistoryChange.Correction -> "Corregir progreso #${event.originalSequence}\nMotivo: ${event.explanation}\n" + report(event.replacement)
                is ObjectiveHistoryChange.Lifecycle -> "Cambiar estado: ${event.before} → ${event.after}\nMotivo: ${event.explanation}"
            }
            is Sql16DevObjectiveCreateAdmission.BetaMutationIntent.Plan -> when (val step = intent.value.change) {
                is ObjectivePlanChange.PutStep -> "Guardar paso ${step.step.id}: ${step.step.title}\nFecha: ${step.step.dueDate ?: "sin fecha"}\nCompletado: ${step.step.done}"
                is ObjectivePlanChange.RemoveStep -> "Quitar paso ${step.id}"
                is ObjectivePlanChange.SetLink -> error("Links outside exact beta mutation scope")
            }
        }
        return "Objetivo ${intent.id.value}\n" + change
    }

    private fun describeMatterMutation(intent: MatterReviewIntent): String {
        val change = when (val action = intent.change) {
            is MatterReviewChange.Create -> error("CREATE uses separate review")
            is MatterReviewChange.Edit -> action.form.let { f ->
                "Editar asunto: ${f.title.value}\nDetalle: ${f.detail.value}\nPrioridad: ${f.priority}\nRevisión: ${f.reviewDate ?: "sin fecha"}\nVencimiento: ${f.dueAtEpochMillis ?: "sin fecha"}\nMotivo: ${action.reason}"
            }
            is MatterReviewChange.Transition -> "Cambiar estado: ${action.before} → ${action.after}\nMotivo: ${action.reason}"
            is MatterReviewChange.Snooze -> "Posponer vencimiento: ${action.dueAtEpochMillis ?: "sin fecha"}\nMotivo: ${action.reason}"
        }
        return "Asunto ${intent.id.value}\n" + change
    }

    private fun describeReminder(intent: S4W03ReminderIntent): String {
        fun rule(r: ReminderRule) = r.id.value + " — " + r.title + "\n" + r.anchorLocalDate + " " + r.anchorLocalTime + " " + r.zoneId +
            "\n" + r.recurrence + "; activo=" + r.enabled + "; asunto=" + (r.linkedMatterId ?: "sin vínculo")
        return when(val c = intent.change) {
            is S4W03ReminderChange.Create -> "Crear recordatorio\n"+rule(c.rule)
            is S4W03ReminderChange.Update -> "Editar recordatorio\nAnterior: "+rule(c.original)+"\nNuevo: "+rule(c.revised)
            is S4W03ReminderChange.Cancel -> "Cancelar recordatorio\n"+rule(c.original)
            is S4W03ReminderChange.Attend -> "Atender recordatorio "+c.acknowledged.ruleId.value+"\nOcurrencia: "+c.acknowledged.id.value+
                "\nVence: "+c.acknowledged.dueAtEpochMillis+"\nAtendido: "+c.acknowledged.acknowledgedAtEpochMillis
        }
    }

    internal fun execute(action: BetaPlanningAction, grantCurrent: () -> Unit, linkGranted: (String) -> Boolean,
        workspaceFence: ProductChatCommitFence, realityFence: ProductChatCommitFence,
        onAttempt: () -> Unit, afterBegin: () -> Unit, afterCommitBeforeAck: () -> Unit,
        beforeClose: () -> Unit): BetaPlanningResult {
        requireLive(); check(!used); used = true
        grantCurrent()
        val requested = action.intent
        val objective = (requested as? BetaPlanningCreateIntent.Objective)?.intent
        val objectiveMutation = (requested as? BetaPlanningCreateIntent.ObjectiveMutation)?.intent
        val matter = when (requested) {
            is BetaPlanningCreateIntent.Matter -> requested.intent
            is BetaPlanningCreateIntent.MatterMutation -> requested.intent
            else -> null
        }
        val reminder = (requested as? BetaPlanningCreateIntent.Reminder)?.intent
        val op = requested.operation
        val contract = checkNotNull(catalog.current(op))
        check(when {
            requested.isObjective -> ObjectiveHistoryOperations.allows(contract)
            requested.isMatter -> MatterReviewOperations.allows(contract)
            reminder != null -> S4W03ReminderOperations.allows(contract)
            else -> false
        })
        val prefix = when (requested) {
            is BetaPlanningCreateIntent.Objective -> "beta-objective-create"
            is BetaPlanningCreateIntent.Matter -> "beta-matter-create"
            is BetaPlanningCreateIntent.ObjectiveMutation -> "beta-objective-mutation"
            is BetaPlanningCreateIntent.MatterMutation -> "beta-matter-mutation"
            is BetaPlanningCreateIntent.Reminder -> "beta-reminder"
        }
        val domain = if (requested.isMutation) "faro.beta.planning.mutation" else "faro.beta.planning.create"
        val id = prefix + ":" + CanonicalHashBuilder.domain("$domain.review.v1")
            .string("installation", evidence.material.request.installationId)
            .string("operation", evidence.material.request.operation.value)
            .string("phase", evidence.phaseSha256)
            .string("principal", evidence.material.platformIdentitySha256)
            .string("generation", pointer.generationId.value)
            .string("sequence", pointer.sequence.toString())
            .string("owner-operation", op.value)
            .string("chat", requested.chat.value)
            .string("request", requested.requestId).sha256Hex()
        val key = id + ":" + CanonicalHashBuilder.domain("$domain.intent.v1")
            .bytes("payload", requested.payload.copyBytes()).sha256Hex()
        val plan = PreparedPlan.of(ApplyPlanNode(PlanNodeId(prefix),
            PreparedOperation(contract, requested.payload, DependencyStampSet.empty(), IdempotencyKey(key)), emptySet()))
        if (action.reviewContext?.let { it.planFingerprint != plan.planFingerprint || it.reviewId != id } == true)
            return BetaPlanningResult.Denied
        val envelope = PreparedPlanEnvelopeCodec.encode(plan)
        val exact = plan.applyPlan.nodesInTopologicalOrder().single()
        val verifier = PreparedPlanEnvelopeVerificationPort { bytes, fingerprint ->
            fingerprint == plan.planFingerprint && bytes.contentEquals(envelope) &&
                CanonicalPreparedPlanEnvelopeVerifier.verify(bytes, fingerprint)
        }
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        fun current() { grantCurrent(); requirePhysical() }
        fun fullCurrent() { current(); requireLive(); grantCurrent() }
        fun <R : AutoCloseable> opened(factory: () -> R): R {
            fullCurrent()
            val resource = try { factory() } catch (failure: Throwable) {
                if (failure.suppressed.isNotEmpty()) {
                    try { quarantine(failure) } catch (retention: Throwable) {
                        if (retention !== failure) failure.addSuppressed(retention)
                    }
                }
                throw failure
            }
            resources.add(AutoCloseable {
                var boundary: Throwable? = null
                try { requirePhysical() } catch (failure: Throwable) { boundary = failure }
                try { resource.close() } catch (failure: Throwable) {
                    val uncertain = StoreCloseUnverified(failure, resource)
                    boundary?.let { uncertain.addSuppressed(it) }
                    throw uncertain
                }
                requirePhysical()
                boundary?.let { throw it }
            })
            fullCurrent()
            return resource
        }
        try {
            val workspace = opened {
                val file = directory.resolve(GenerationStoreFiles.WORKSPACE).toString()
                when (requested) {
                    is BetaPlanningCreateIntent.Objective -> ConversationWorkspaceStore.openBetaObjectiveCreateReviewExistingDev(
                        file, verifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                    is BetaPlanningCreateIntent.Matter -> ConversationWorkspaceStore.openBetaMatterCreateReviewExistingDev(
                        file, verifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                    is BetaPlanningCreateIntent.ObjectiveMutation -> ConversationWorkspaceStore.openBetaObjectiveMutationReviewExistingDev(
                        file, verifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                    is BetaPlanningCreateIntent.Reminder -> ConversationWorkspaceStore.openBetaReminderReviewExistingDev(
                        file, verifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                    is BetaPlanningCreateIntent.MatterMutation -> ConversationWorkspaceStore.openBetaMatterMutationReviewExistingDev(
                        file, verifier, gate, ::requirePhysical, requested.chat, id, plan.planFingerprint)
                }
            }
            // Open the writable Reality profile only for a fresh exact APPLY. A genuine
            // recovery, an approval or a review is physically read-only on Reality.
            val selected = workspace.selected(requested.chat, id, action.expectedWorkspaceRevision)
                ?: return BetaPlanningResult.Denied
            val token = selected.first
            val prior = selected.second
            if (prior != null && prior.planFingerprint != plan.planFingerprint) return BetaPlanningResult.Denied
            if (action.gesture != BetaPlanningGesture.OPEN_REVIEW) {
                val supplied = checkNotNull(action.reviewContext)
                if (prior == null || supplied.reviewId != id || supplied.authorityToken != token ||
                    supplied.planFingerprint != plan.planFingerprint ||
                    (action.gesture != BetaPlanningGesture.RECOVER && supplied != prior.context()))
                    return BetaPlanningResult.Denied
            }
            val writable = action.gesture == BetaPlanningGesture.APPLY && prior?.state == ConversationPlanReviewState.APPROVED
            fun witness(receipt: ExecutionReceipt, digest: String) {
                fullCurrent()
                check(receipt.planFingerprint == plan.planFingerprint && digest.matches(Regex("[a-f0-9]{64}")))
            }
            val objectiveAdmission = if (!writable) null else when {
                objective != null -> Sql16DevObjectiveCreateAdmission.betaCreate(
                    physical, gate, pointer.generationId.value, pointer.sequence, objective, ::current, quarantine,
                    realityFence, ::witness)
                objectiveMutation != null -> Sql16DevObjectiveCreateAdmission.betaMutation(
                    physical, gate, pointer.generationId.value, pointer.sequence, objectiveMutation, ::current, quarantine,
                    realityFence, ::witness)
                else -> null
            }
            val matterAdmission = if (!writable || matter == null) null else
                if (requested.isMutation) Sql16DevMatterCreateAdmission.betaMutation(
                    physical, gate, pointer.generationId.value, pointer.sequence, matter, ::current, quarantine,
                    realityFence, ::witness)
                else Sql16DevMatterCreateAdmission.betaCreate(
                    physical, gate, pointer.generationId.value, pointer.sequence, matter, ::current, quarantine,
                    realityFence, ::witness)
            val reminderAdmission = if (!writable || reminder == null) null else
                Sql16DevReminderAdmission(physical, gate, pointer.generationId.value, pointer.sequence,
                    reminder, ::current, quarantine, realityFence, ::witness, linkGranted)
            val reality = opened {
                RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
                    planningStage8 = true, materialWriteGate = gate,
                    householdActive16DevReadOnly = { requirePhysical(); true },
                    objectiveCreateSql16Dev = objectiveAdmission, matterCreateSql16Dev = matterAdmission, reminderSql16Dev = reminderAdmission)
            }
            val inspection = reality.maintenance.inspect()
            check(inspection.schemaVersion == 16 && inspection.integrityHealthy && inspection.foreignKeysHealthy)
            fullCurrent()
            fun reminderSnapshot() = reality.planningDueReadOwnersForTrustedHost().reminders.read()
            fun linkedAllowed(snapshot: ReminderSnapshot): Boolean = reminder == null ||
                reminder.linkedMatterIds(snapshot).all { linkGranted(it) &&
                    reality.matterPersistence.read().matters.any { matter -> matter.id.value == it } }
            if (reminder != null && !linkedAllowed(reminderSnapshot())) return BetaPlanningResult.Denied
            fun observed(row: ConversationPlanReviewSnapshot, receipt: ExecutionReceipt? = null): BetaPlanningResult {
                fullCurrent()
                return BetaPlanningResult.Observed(BetaPlanningDisplay(row.context(), workspace.snapshot().revision, row.state, receipt))
            }
            fun validEffect(receipt: ExecutionReceipt, row: ConversationPlanReviewSnapshot): Boolean {
                fullCurrent()
                val attempt = reality.applyAttemptLookup.find(receipt.transactionId) ?: return false
                val effectMatches = if (objective != null) {
                    val snapshot = reality.objectivePersistence.read()
                    val f = objective.form
                    val expected = ObjectiveRecord(f.id, f.title, f.detail, ObjectiveStatus.PLANNED,
                        objective.editedAtEpochMillis, ObjectiveDetails(target = f.target, dueDate = f.dueDate, priority = f.priority))
                    snapshot.revision >= Math.addExact(objective.expectedRevision, 1L) &&
                        snapshot.objectives.singleOrNull { it.id == f.id } == expected
                } else if (objectiveMutation != null) {
                    val snapshot = reality.objectivePersistence.read()
                    snapshot.revision >= Math.addExact(objectiveMutation.expectedRevision, 1L) &&
                        snapshot.objectives.singleOrNull { it.id == objectiveMutation.id }?.let(objectiveMutation::matches) == true
                } else if (reminder != null) {
                    val snapshot = reminderSnapshot()
                    linkedAllowed(snapshot) && snapshot.revision == Math.addExact(reminder.expectedRevision, 1L) &&
                        when (val c = reminder.change) {
                            is S4W03ReminderChange.Create -> snapshot.rules.singleOrNull { it.id == c.rule.id } == c.rule
                            is S4W03ReminderChange.Update -> snapshot.rules.singleOrNull { it.id == c.revised.id } == c.revised
                            is S4W03ReminderChange.Cancel -> snapshot.rules.singleOrNull { it.id == c.original.id } ==
                                c.original.copy(enabled = false, updatedAtEpochMillis = c.atEpochMillis)
                            is S4W03ReminderChange.Attend -> snapshot.occurrences.singleOrNull { it.id == c.acknowledged.id } == c.acknowledged
                        }
                } else {
                    val m = checkNotNull(matter)
                    val snapshot = reality.matterPersistence.read()
                    snapshot.revision >= Math.addExact(m.expectedRevision, 1L) &&
                        (if (requested.isMutation) snapshot.matters.singleOrNull { it.id == m.id }?.let {
                            matchesMatterMutation(m, it)
                        } == true else snapshot.matters.singleOrNull { it.id == m.id } ==
                            checkNotNull(m.applyOn(MatterSnapshot(m.expectedRevision, emptyList()))))
                }
                return effectMatches && row.transactionId == receipt.transactionId &&
                    receipt.planFingerprint == plan.planFingerprint && attempt.state == ApplyAttemptJournalState.COMMITTED &&
                    attempt.transactionId == receipt.transactionId && attempt.planFingerprint == plan.planFingerprint &&
                    reality.executionReceiptLookup.find(receipt.transactionId) == receipt
            }
            fun canApply(): Boolean = if (objective != null) {
                val snapshot = reality.objectivePersistence.read()
                snapshot.revision == objective.expectedRevision && snapshot.objectives.none { it.id == objective.form.id }
            } else if (objectiveMutation != null) objectiveMutation.applyOn(reality.objectivePersistence.read()) != null
            else if (reminder != null) reminderSnapshot().let { reminder.validOn(it) && linkedAllowed(it) }
            else checkNotNull(matter).applyOn(reality.matterPersistence.read()) != null
            if (action.gesture == BetaPlanningGesture.OPEN_REVIEW) {
                if (prior != null) {
                    // Do not manufacture a committed receipt in the Review lane.
                    return if (prior.state == ConversationPlanReviewState.COMMITTED)
                        BetaPlanningResult.Denied else observed(prior)
                }
                if (!canApply()) return BetaPlanningResult.Denied
                val description = if (objective != null) objective.form.let { f ->
                    "Crear objetivo local: " + f.title.value + "\nDetalle: " + f.detail.value +
                        "\nPrioridad: " + f.priority + "\nFecha: " + (f.dueDate ?: "sin fecha") +
                        "\nMeta: " + (f.target?.let { t -> "${t.value} ${t.unit.label} (${t.unit.kind})" } ?: "sin meta")
                } else if (objectiveMutation != null) describeObjectiveMutation(objectiveMutation)
                else if (reminder != null) describeReminder(reminder)
                else if (requested.isMutation) describeMatterMutation(checkNotNull(matter))
                else (checkNotNull(matter).change as MatterReviewChange.Create).form.let { f ->
                    "Crear asunto local: " + f.title.value + "\nDetalle: " + f.detail.value +
                        "\nPrioridad: " + f.priority + "\nRevisión: " + (f.reviewDate ?: "sin fecha") +
                        "\nVencimiento: " + (f.dueAtEpochMillis ?: "sin fecha")
                }
                if (description.length > 4000 || description.any {
                        (it.code < 32 || (requested.isMutation && it.isISOControl())) && it != '\n' && it != '\t'
                    }) return BetaPlanningResult.Denied
                val created = workspace.create(WorkspacePlanReviewCreateRequest(
                    requested.chat, id, token, action.expectedWorkspaceRevision, plan.planFingerprint,
                    description,
                    envelope, IdempotencyKey(id + ":create")), workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaPlanningResult.Denied
                beforeClose()
                return observed(created.review)
            }
            val row = checkNotNull(prior)
            val context = row.context()
            if (action.gesture == BetaPlanningGesture.APPROVE || action.gesture == BetaPlanningGesture.DISCARD) {
                val transition = if (action.gesture == BetaPlanningGesture.APPROVE)
                    ConversationPlanReviewIntent.Approve(context) else ConversationPlanReviewIntent.Discard(context)
                val saved = workspace.transition(WorkspacePlanReviewTransitionRequest(transition,
                    IdempotencyKey(id + ":" + action.gesture.name + ":" + context.expectedRevision)),
                    action.expectedWorkspaceRevision, workspaceFence) as? WorkspacePlanReviewWriteResult.Saved
                    ?: return BetaPlanningResult.Denied
                beforeClose()
                return observed(saved.review)
            }
            if (action.gesture == BetaPlanningGesture.RECOVER) {
                // No identity resolution, executor or writable Reality on this lane.
                if (row.state !in setOf(ConversationPlanReviewState.APPLYING, ConversationPlanReviewState.RECOVERING_UNKNOWN,
                        ConversationPlanReviewState.COMMITTED)) return BetaPlanningResult.Unknown
                val originalEnvelope = if (row.state == ConversationPlanReviewState.COMMITTED)
                    workspace.loadCommitted(context)?.envelope() else workspace.load(context)?.envelope()
                if (originalEnvelope?.contentEquals(envelope) != true) return BetaPlanningResult.Unknown
                val tx = row.transactionId ?: return BetaPlanningResult.Unknown
                val receipt = reality.executionReceiptLookup.find(tx) ?: return BetaPlanningResult.Unknown
                if (!validEffect(receipt, row)) return BetaPlanningResult.Unknown
                fullCurrent()
                if (row.state == ConversationPlanReviewState.COMMITTED)
                    return if (row.receipt == receipt) observed(row, receipt) else BetaPlanningResult.Unknown
                val approved = workspace.advance(ConversationPlanReviewIntent.ObserveCommitted(context, receipt),
                    IdempotencyKey(id + ":recover"), reality.applyAttemptLookup, reality.executionReceiptLookup,
                    action.expectedWorkspaceRevision, workspaceFence) as? ConversationReviewDecision.Saved
                    ?: return BetaPlanningResult.Unknown
                beforeClose()
                return if (approved.review.state == ConversationPlanReviewState.COMMITTED && approved.review.receipt == receipt)
                    observed(approved.review, receipt) else BetaPlanningResult.Unknown
            }
            if (!writable || row.state != ConversationPlanReviewState.APPROVED ||
                workspace.load(context)?.envelope()?.contentEquals(envelope) != true)
                return BetaPlanningResult.Unknown
            if (!canApply()) return BetaPlanningResult.Denied
            val binding: OperationBindingPort = if (requested.isObjective)
                ObjectiveReviewedEditBinding(op, reality.objectivePersistence, catalog)
            else if (reminder != null) reality.reminderMutationBindingsForTrustedHost(catalog) { linkGranted(it) }
                .single { it.operationId == op }
            else MatterReviewBinding(op, reality.matterPersistence, catalog)
            val revalidator = object : OperationRevalidationPort {
                override val operationId = op
                override fun revalidate(preparedOperation: PreparedOperation): OperationRevalidationResult {
                    fullCurrent()
                    return if (preparedOperation == exact.preparedOperation &&
                        canApply()) OperationRevalidationResult.Valid
                    else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED, "beta_planning_create_stale")
                }
            }
            var revision = action.expectedWorkspaceRevision
            var promoted: ApplyAttemptIdentity? = null
            val identityPort = ApplyAttemptIdentityPort { candidate ->
                fullCurrent()
                check(candidate.planFingerprint == plan.planFingerprint)
                onAttempt()
                reality.applyAttemptIdentities.resolve(candidate)
            }
            val authorize = ApplyTransactionAuthorizationPort { candidate, identity, node, scopeTx ->
                fullCurrent()
                candidate.planFingerprint == plan.planFingerprint && identity == promoted &&
                    node == exact && scopeTx.transactionId == identity.transactionId
            }
            val final = ApplyTransactionFinalCommitGate { candidate, identity, receipt, nodes, tx ->
                nodes.singleOrNull() == exact && receipt.transactionId == identity.transactionId &&
                    receipt.planFingerprint == plan.planFingerprint && authorize.isAuthorized(candidate, identity, exact, tx)
            }
            val trusted = object : TrustedConversationApplyReviewPort {
                override fun load(context: ConversationPlanReviewContext): TrustedApprovedConversationPlan? {
                    fullCurrent()
                    if (context.reviewId != id || workspace.selected(requested.chat, id, revision)?.second?.context() != context)
                        return null
                    return workspace.load(context)
                }
                override fun advance(intent: ConversationPlanReviewIntent, key: IdempotencyKey,
                    attempts: ApplyAttemptLookupPort, receipts: ExecutionReceiptLookupPort): ConversationReviewDecision {
                    fullCurrent()
                    if (intent.context.reviewId != id) return ConversationReviewDecision.Rejected
                    // The SQLite transaction has returned successfully. Inject loss
                    // ONLY at the canonical acknowledgement boundary, never inside
                    // RealityStore's COMMIT/rollback scope or quarantine path.
                    if (intent is ConversationPlanReviewIntent.ObserveCommitted) {
                        check(receipts.find(intent.receipt.transactionId) == intent.receipt)
                        val committedAttempt = checkNotNull(attempts.find(intent.receipt.transactionId))
                        check(committedAttempt.state == ApplyAttemptJournalState.COMMITTED &&
                            committedAttempt.planFingerprint == intent.receipt.planFingerprint &&
                            committedAttempt.transactionId == intent.receipt.transactionId)
                        afterCommitBeforeAck()
                        fullCurrent()
                    }
                    val result = workspace.advance(intent, key, attempts, receipts, revision, workspaceFence)
                    if (result is ConversationReviewDecision.Saved) revision = workspace.snapshot().revision
                    return result
                }
            }
            val execution = ReviewedConversationApplyCoordinator(
                trusted, PreparedPlanEnvelopeCodec::decode, ApplyRetryReceiptGate(identityPort, reality.executionReceiptLookup),
                ApplyPreflightGate(catalog, reality, listOf(revalidator)), ApplyBindingResolutionGate(listOf(binding)),
                ApplyTransactionExecutor(reality, reality, authorize, final),
                reality.applyAttemptLookup, reality.executionReceiptLookup,
            ) { applying, identity ->
                fullCurrent()
                afterBegin()
                fullCurrent()
                val ok = applying.reviewId == id && applying.transactionId == identity.transactionId &&
                    applying.planFingerprint == plan.planFingerprint && applying.state == ConversationPlanReviewState.APPLYING &&
                    workspace.selected(requested.chat, id, revision)?.second == applying
                if (ok) {
                    if (requested.isObjective) reality.promoteSql16ObjectiveCreateDevOnly(identity)
                    else if (requested.isMatter) reality.promoteSql16MatterCreateDevOnly(identity)
                    else reality.promoteSql16ReminderDevOnly(identity)
                    promoted = identity
                }
                ok
            }.apply(context)
            beforeClose()
            return when (execution) {
                is ReviewedConversationApplyResult.Committed ->
                    if (validEffect(execution.receipt, execution.review)) observed(execution.review, execution.receipt)
                    else BetaPlanningResult.Unknown
                is ReviewedConversationApplyResult.Denied -> BetaPlanningResult.Denied
                ReviewedConversationApplyResult.RecoveryRequired -> BetaPlanningResult.Unknown
            }
        } catch (failure: Throwable) {
            primary = failure
            throw failure
        } finally {
            closePinnedHouseholdStoresDevOnly(resources, primary, quarantine)
            try { requireLive() } catch (failure: Throwable) {
                if (primary == null) throw failure
                if (failure !== primary) primary.addSuppressed(failure)
            }
        }
    }
}

class BetaGenesisPlanningCreateDev private constructor(
    private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate,
    private val phase: BetaGenesisMaterialAdmission.Evidence,
) : AutoCloseable {
    private val mutex = Any()
    private var closed = false
    private var foreground = false
    private var session = UUID.randomUUID()
    private data class Grant(val action: BetaPlanningAction, val session: UUID, val principal: String,
        val phase: BetaGenesisMaterialAdmission.Evidence, val issued: Long, val lifetime: Long)
    private var workspaceGrant: Grant? = null
    private var ownerGrant: Grant? = null
    private val linkGrants = mutableMapOf<String, Grant>()
    private var running = false
    private class Revoked : IllegalStateException("Exact local Planning owner or Workspace grant revoked")
    internal enum class Edge { AFTER_BEGIN, BEFORE_REALITY_COMMIT, AFTER_REALITY_COMMIT, BEFORE_CLOSE }

    private val principal = phase.material.platformIdentitySha256
    private fun newGrant(action: BetaPlanningAction, validForMillis: Long): Grant {
        check(!closed && foreground && !running)
        require(validForMillis in 1L..120_000L)
        return Grant(action, session, principal, phase, System.nanoTime(), validForMillis * 1_000_000L)
    }
    fun foregroundEnteredDev(): Unit = synchronized(mutex) {
        check(!closed)
        if (!foreground) { foreground = true; session = UUID.randomUUID(); workspaceGrant = null; ownerGrant = null; linkGrants.clear() }
    }
    fun foregroundLostDev(): Unit = synchronized(mutex) {
        foreground = false; session = UUID.randomUUID(); workspaceGrant = null; ownerGrant = null; linkGrants.clear()
    }
    fun confirmWorkspaceGestureDev(action: BetaPlanningAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) { workspaceGrant = newGrant(action, validForMillis) }
    fun confirmObjectiveGestureDev(action: BetaPlanningAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) {
            require(action.intent.isObjective && action.requiresOwner)
            ownerGrant = newGrant(action, validForMillis)
        }
    fun confirmMatterGestureDev(action: BetaPlanningAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) {
            require(action.intent.isMatter && action.requiresOwner)
            ownerGrant = newGrant(action, validForMillis)
        }
    fun confirmReminderGestureDev(action: BetaPlanningAction, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) {
            require(action.intent is BetaPlanningCreateIntent.Reminder && action.requiresOwner)
            ownerGrant = newGrant(action, validForMillis)
        }
    fun confirmReminderMatterLinkDev(action: BetaPlanningAction, matter: String, validForMillis: Long = 120_000L): Unit =
        synchronized(mutex) {
            require(action.intent is BetaPlanningCreateIntent.Reminder)
            MatterId.of(matter)
            linkGrants[matter] = newGrant(action, validForMillis)
        }
    fun revokeReminderMatterLinksDev(): Unit = synchronized(mutex) { linkGrants.clear() }
    fun revokeWorkspaceDev(): Unit = synchronized(mutex) { workspaceGrant = null }
    fun revokeOwnerDev(): Unit = synchronized(mutex) { ownerGrant = null }
    override fun close(): Unit = synchronized(mutex) {
        closed = true; foreground = false; session = UUID.randomUUID(); workspaceGrant = null; ownerGrant = null; linkGrants.clear()
    }
    private fun valid(g: Grant, action: BetaPlanningAction): Boolean {
        val age = System.nanoTime() - g.issued
        return !closed && foreground && g.session == session && g.principal == principal &&
            g.phase == phase && g.action == action && age >= 0L && age < g.lifetime
    }
    fun execute(action: BetaPlanningAction): BetaPlanningResult = executeExact(action) {}
    internal fun executeForTest(action: BetaPlanningAction, fault: (Edge) -> Unit): BetaPlanningResult = executeExact(action, fault)
    internal fun executeExact(action: BetaPlanningAction, fault: (Edge) -> Unit): BetaPlanningResult {
        val grants = synchronized(mutex) {
            if (running) return BetaPlanningResult.Denied
            val w = workspaceGrant ?: return BetaPlanningResult.Denied
            val f = if (action.requiresOwner) ownerGrant ?: return BetaPlanningResult.Denied else null
            if (!valid(w, action) || (f != null && !valid(f, action))) return BetaPlanningResult.Denied
            running = true
            Triple(w, f, if(action.intent is BetaPlanningCreateIntent.Reminder) linkGrants.filterValues { valid(it,action) } else emptyMap())
        }
        var started = false
        var workspaceCommitAttempted = false
        var realityCommitAttempted = false
        var acknowledgementLost = false
        fun checkCurrent() {
            if (acknowledgementLost || workspaceGrant !== grants.first || !valid(grants.first, action) ||
                (grants.second != null && (ownerGrant !== grants.second || !valid(checkNotNull(grants.second), action))))
                throw Revoked()
        }
        fun current() = synchronized(mutex) {
            checkCurrent()
            if (grants.third.any { (id, g) -> linkGrants[id] !== g || !valid(g, action) }) throw Revoked()
        }
        fun linkGranted(id: String): Boolean = synchronized(mutex) {
            checkCurrent()
            grants.third[id]?.let { linkGrants[id] === it && valid(it, action) } == true
        }
        var result: BetaPlanningResult = BetaPlanningResult.Unavailable
        return try {
            current()
            BetaGenesisMaterialAdmission.borrowPlanningCreateAndroidDev(platform, gate) { material ->
                check(material.evidence == phase)
                current()
                val workspaceFence = ProductChatCommitFence { commit ->
                    synchronized(mutex) {
                        current(); material.requireLive(); current(); workspaceCommitAttempted = true; commit()
                    }
                }
                val realityFence = ProductChatCommitFence { commit ->
                    fault(Edge.BEFORE_REALITY_COMMIT)
                    synchronized(mutex) {
                        check(action.gesture == BetaPlanningGesture.APPLY && !realityCommitAttempted)
                        current(); material.requireLive(); current()
                        realityCommitAttempted = true
                        commit()
                    }
                }
                result = material.execute(action, ::current, ::linkGranted, workspaceFence, realityFence,
                    { started = true }, { fault(Edge.AFTER_BEGIN) }, {
                        check(realityCommitAttempted)
                        try { fault(Edge.AFTER_REALITY_COMMIT) } catch (failure: Throwable) {
                            acknowledgementLost = true
                            throw failure
                        }
                    }, { fault(Edge.BEFORE_CLOSE) })
                current()
            }
            current()
            if (started && result == BetaPlanningResult.Denied) BetaPlanningResult.Unknown else result
        } catch (_: Revoked) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaPlanningResult.Unknown else BetaPlanningResult.Denied
        } catch (_: Exception) {
            if (started || workspaceCommitAttempted || realityCommitAttempted) BetaPlanningResult.Unknown else BetaPlanningResult.Unavailable
        } finally {
            synchronized(mutex) {
                if (workspaceGrant === grants.first) workspaceGrant = null
                if (ownerGrant === grants.second) ownerGrant = null
                grants.third.forEach { (id,g) -> if (linkGrants[id] === g) linkGrants.remove(id) }
                running = false
            }
        }
    }

    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): BetaGenesisPlanningCreateDev =
            BetaGenesisPlanningCreateDev(platform, gate, BetaGenesisMaterialAdmission.inspectAndroidDev(platform, gate))
    }
}
