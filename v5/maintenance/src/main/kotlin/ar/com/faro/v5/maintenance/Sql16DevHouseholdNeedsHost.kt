package ar.com.faro.v5.maintenance

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.driver.bundled.SQLITE_OPEN_NOFOLLOW
import androidx.sqlite.driver.bundled.SQLITE_OPEN_READONLY
import ar.com.faro.v5.kernel.apply.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.BuiltInContractCatalog
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.owner.household.api.*
import ar.com.faro.v5.store.reality.*
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.nio.file.Path

/** Borrow only the authenticated, pinned stores. Non-Apply never opens writable Reality. */
internal fun useSql16DevHouseholdNeedsHost(
    directory:Path,gate:SingleProcessMaterialWriteGate,physical:FileDevRootLease.BetaRealityWitness,
    action:BetaHouseholdNeedsAction,generation:HouseholdReviewGeneration,id:String,
    requireFresh:()->Unit,quarantine:(Throwable)->Unit,
    workspaceFence:ProductChatCommitFence,reserveFence:ProductChatCommitFence,realityFence:ProductChatCommitFence,
    afterBegin:()->Unit,beforeCommit:()->Unit,afterCommit:()->Unit,
):BetaHouseholdNeedsResult {
    val resources=mutableListOf<AutoCloseable>()
    val thread=Thread.currentThread()
    var live=true
    var primary:Throwable?=null
    fun requireHost() {
        check(live && Thread.currentThread()===thread);requireFresh()
        check(physical.requireRealityFile(gate,generation.id,generation.sequence)==directory.resolve(GenerationStoreFiles.REALITY))
    }
    fun <R:AutoCloseable> retain(open:()->R):R=try {
        open().also { resources.add(it) }
    } catch(failure:Throwable) {
        if(failure.suppressed.isNotEmpty())runCatching { quarantine(failure) }
        throw failure
    }
    try {
        requireHost()
        val native=BundledSQLiteDriver()
        for(name in GenerationStoreFiles.WORKSPACE_V2.filterNot {
            it==GenerationStoreFiles.REALITY || it==GenerationStoreFiles.WORKSPACE
        }) {
            requireHost()
            val db=retain { native.open(directory.resolve(name).toString(),SQLITE_OPEN_READONLY or SQLITE_OPEN_NOFOLLOW) }
            Sql16DevOfflineStageValidation.requireHealthyDatabase(db,Sql16DevOfflineStageValidation.expectedVersion(name,target=true))
        }
        val catalog=BuiltInContractCatalog.create()
        val descriptor=catalog.current(action.operation.operationId) ?: return BetaHouseholdNeedsResult.Denied
        val sealed=action.payload?.let { HouseholdNeedReview.decode(it) ?: return BetaHouseholdNeedsResult.Denied }
        if(sealed!=null && sealed.generation!=generation)return BetaHouseholdNeedsResult.Denied
        val writable=action.gesture==BetaHouseholdNeedsGesture.APPLY
        val admission=Sql16DevHouseholdNeedsAdmission(physical,gate,generation,sealed,descriptor,id,
            ::requireHost,quarantine,reserveFence.takeIf { writable },realityFence.takeIf { writable },beforeCommit)
        val workspace=retain { ConversationWorkspaceStore.openSql16RecipeDevExisting(
            directory.resolve(GenerationStoreFiles.WORKSPACE).toString(),CanonicalPreparedPlanEnvelopeVerifier,gate,::requireHost) }
        val reality=retain { RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
            planningStage8=true,materialWriteGate=gate,householdActive16DevReadOnly={requireHost();true},
            householdNeedsSql16Dev=admission) }
        val health=reality.maintenance.inspect()
        check(health.schemaVersion==16 && health.integrityHealthy && health.foreignKeysHealthy)
        requireHost()
        return ExactHouseholdNeedsHost(workspace,reality,action,generation,id,catalog,descriptor,sealed,
            workspaceFence,::requireHost,afterBegin,afterCommit).execute().also { requireHost() }
    } catch(failure:Throwable) {
        primary=failure;throw failure
    } finally {
        live=false;closePinnedHouseholdStoresDevOnly(resources,primary,quarantine)
    }
}

private class ExactHouseholdNeedsHost(
    private val workspace:ConversationWorkspaceStore,private val reality:RealityStore,
    private val a:BetaHouseholdNeedsAction,private val generation:HouseholdReviewGeneration,private val id:String,
    private val catalog:OperationContractLookupPort,private val descriptor:OperationContractDescriptor,
    private val sealed:HouseholdNeedReview?,private val fence:ProductChatCommitFence,
    private val requireHost:()->Unit,private val afterBegin:()->Unit,private val afterCommit:()->Unit,
) {
    private var revision=a.expectedWorkspaceRevision
    private fun selected():Boolean {
        requireHost()
        val s=workspace.snapshot()
        return s.workspace.activeConversationId==a.chat && s.revision==revision
    }

    fun execute():BetaHouseholdNeedsResult {
        if(!selected())return BetaHouseholdNeedsResult.Denied
        val selection=workspace.snapshotSelectedPlanReview(a.chat,id,revision) ?: return BetaHouseholdNeedsResult.Denied
        val token=selection.first
        val prior=selection.second
        val review=sealed ?: run {
            // A duplicate request cannot rewrite a Review even after its rows have changed.
            if(prior!=null)return BetaHouseholdNeedsResult.Denied
            val snapshot=reality.readBetaHouseholdNeeds()
            if(snapshot.revision!=a.expectedNeedsRevision)return BetaHouseholdNeedsResult.Denied
            (HouseholdNeedReview.propose(generation,snapshot,checkNotNull(a.request),id) as?
                HouseholdNeedReviewResult.Ready)?.review ?: return BetaHouseholdNeedsResult.Denied
        }
        if(review.action!=a.operation || review.generation!=generation || review.expectedRevision!=a.expectedNeedsRevision)
            return BetaHouseholdNeedsResult.Denied
        val node=ApplyPlanNode(PlanNodeId("beta-needs-exact"),
            PreparedOperation(descriptor,review.payload,DependencyStampSet.empty(),IdempotencyKey(id)),emptySet())
        val plan=PreparedPlan.of(node)
        val envelope=PreparedPlanEnvelopeCodec.encode(plan)
        fun observed(row:ConversationPlanReviewSnapshot,receipt:ExecutionReceipt?=null):BetaHouseholdNeedsResult {
            requireHost()
            return BetaHouseholdNeedsResult.Observed(BetaHouseholdNeedsDisplay(row.context(),workspace.snapshot().revision,
                row.state,review.payload,review.summary,receipt))
        }
        if(a.gesture==BetaHouseholdNeedsGesture.OPEN_REVIEW) {
            if(!reality.canMutateBetaHouseholdNeeds(review))return BetaHouseholdNeedsResult.Denied
            val created=workspace.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(a.chat,id,token,revision,
                plan.planFingerprint,review.summary,envelope,IdempotencyKey("draft:"+id)),fence)
                as? WorkspacePlanReviewWriteResult.Saved ?: return BetaHouseholdNeedsResult.Denied
            return observed(created.review)
        }
        val row=prior ?: return BetaHouseholdNeedsResult.Denied
        val supplied=checkNotNull(a.reviewContext);val ctx=row.context()
        if(supplied.reviewId!=id || supplied.authorityToken!=token || supplied.planFingerprint!=plan.planFingerprint ||
            row.planFingerprint!=plan.planFingerprint || (a.gesture!=BetaHouseholdNeedsGesture.RECOVER && supplied!=ctx))
            return BetaHouseholdNeedsResult.Denied
        if(a.gesture==BetaHouseholdNeedsGesture.APPROVE || a.gesture==BetaHouseholdNeedsGesture.DISCARD) {
            if(row.state!=ConversationPlanReviewState.PENDING ||
                (a.gesture==BetaHouseholdNeedsGesture.APPROVE && !reality.canMutateBetaHouseholdNeeds(review)))
                return BetaHouseholdNeedsResult.Denied
            val transition=if(a.gesture==BetaHouseholdNeedsGesture.APPROVE)ConversationPlanReviewIntent.Approve(ctx)
                else ConversationPlanReviewIntent.Discard(ctx)
            val result=workspace.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(transition,
                IdempotencyKey("beta-needs:"+CanonicalHashBuilder.domain("faro.beta.needs.transition.v1")
                    .string("gesture",a.gesture.name).string("id",id).string("revision",ctx.expectedRevision.toString()).sha256Hex())),
                revision,fence) as? WorkspacePlanReviewWriteResult.Saved ?: return BetaHouseholdNeedsResult.Denied
            return observed(result.review)
        }
        fun convert(result:ReviewedConversationApplyResult):BetaHouseholdNeedsResult=when(result) {
            is ReviewedConversationApplyResult.Committed -> observed(result.review,result.receipt)
            is ReviewedConversationApplyResult.Denied -> BetaHouseholdNeedsResult.Denied
            ReviewedConversationApplyResult.RecoveryRequired -> BetaHouseholdNeedsResult.Unknown
        }
        if(a.gesture==BetaHouseholdNeedsGesture.RECOVER) {
            if(row.state==ConversationPlanReviewState.COMMITTED) {
                val loaded=workspace.loadCommitted(ctx) ?: return BetaHouseholdNeedsResult.Unknown
                val receipt=loaded.review.receipt ?: return BetaHouseholdNeedsResult.Unknown
                if(!loaded.envelope().contentEquals(envelope) ||
                    reality.proveBetaHouseholdNeedsReceipt(receipt.transactionId,plan)!=receipt)return BetaHouseholdNeedsResult.Unknown
                return observed(row,receipt)
            }
            if(row.state !in setOf(ConversationPlanReviewState.APPLYING,ConversationPlanReviewState.RECOVERING_UNKNOWN))
                return BetaHouseholdNeedsResult.Unknown
            val loaded=workspace.load(ctx) ?: return BetaHouseholdNeedsResult.Unknown
            if(!loaded.envelope().contentEquals(envelope))return BetaHouseholdNeedsResult.Denied
            return convert(coordinator(ctx,review,node,plan,envelope).reconcileCommittedOnly(ctx))
        }
        if(row.state!=ConversationPlanReviewState.APPROVED)return BetaHouseholdNeedsResult.Unknown
        val loaded=workspace.load(ctx) ?: return BetaHouseholdNeedsResult.Denied
        if(!loaded.envelope().contentEquals(envelope) || !reality.canMutateBetaHouseholdNeeds(review))
            return BetaHouseholdNeedsResult.Denied
        return convert(coordinator(ctx,review,node,plan,envelope).apply(ctx))
    }

    private fun coordinator(context:ConversationPlanReviewContext,review:HouseholdNeedReview,
        node:ApplyPlanNode,expectedPlan:PreparedPlan,envelope:ByteArray):ReviewedConversationApplyCoordinator {
        var promoted:ApplyAttemptIdentity?=null
        var consumed=false
        val verifiedReceipts=ExecutionReceiptLookupPort { tx -> reality.proveBetaHouseholdNeedsReceipt(tx,expectedPlan) }
        val trusted=object:TrustedConversationApplyReviewPort by workspace {
            override fun load(context:ConversationPlanReviewContext):TrustedApprovedConversationPlan? {
                if(!selected())return null
                return workspace.load(context)?.takeIf { it.envelope().contentEquals(envelope) }
            }
            override fun advance(intent:ConversationPlanReviewIntent,key:IdempotencyKey,
                attempts:ApplyAttemptLookupPort,receipts:ExecutionReceiptLookupPort):ConversationReviewDecision {
                requireHost()
                if(intent is ConversationPlanReviewIntent.ObserveCommitted && a.gesture==BetaHouseholdNeedsGesture.APPLY)afterCommit()
                val result=workspace.advanceBetaHouseholdNeeds(intent,key,attempts,receipts,revision,fence)
                if(result is ConversationReviewDecision.Saved && !result.replayed) {
                    val current=workspace.snapshot().revision;check(current>revision);revision=current
                    if(intent is ConversationPlanReviewIntent.BeginApply)afterBegin()
                }
                return result
            }
        }
        fun currentGrant():Boolean { requireHost();return true }
        val binding=object:OperationBindingPort,OperationRevalidationPort {
            override val operationId=review.action.operationId
            override val descriptor=OperationBindingDescriptor(operationId,ExecutorId("household"),ExecutionProfile.REALITY_MUTATION)
            override fun revalidate(preparedOperation:PreparedOperation):OperationRevalidationResult=
                if(preparedOperation==node.preparedOperation && currentGrant() && reality.canMutateBetaHouseholdNeeds(review))
                    OperationRevalidationResult.Valid
                else OperationRevalidationResult.Rejected(OperationRevalidationFailure.PRECONDITION_FAILED,"needs_stale")
            override fun execute(preparedOperation:PreparedOperation,transactionScope:RealityTransactionScope):OperationBindingExecutionResult=
                if(preparedOperation==node.preparedOperation && currentGrant() && reality.mutateBetaHouseholdNeeds(review,transactionScope))
                    OperationBindingExecutionResult.Completed else OperationBindingExecutionResult.Rejected("needs_stale")
        }
        val authorized=ApplyTransactionAuthorizationPort { plan,identity,n,scope ->
            !consumed && promoted==identity && plan.planFingerprint==context.planFingerprint &&
                scope.transactionId==identity.transactionId && n==node && currentGrant()
        }
        val final=ApplyTransactionFinalCommitGate { plan,identity,receipt,nodes,scope ->
            (nodes.singleOrNull()==node && receipt.transactionId==identity.transactionId &&
                receipt.planFingerprint==plan.planFingerprint && authorized.isAuthorized(plan,identity,node,scope)).also { if(it)consumed=true }
        }
        val identityPort=ApplyAttemptIdentityPort { plan ->
            check(a.gesture==BetaHouseholdNeedsGesture.APPLY && plan.planFingerprint==context.planFingerprint && selected())
            val current=workspace.load(context)
            check(current?.review?.state==ConversationPlanReviewState.APPROVED && current.envelope().contentEquals(envelope))
            reality.reserveBetaHouseholdNeeds(plan)
        }
        return ReviewedConversationApplyCoordinator(trusted,PreparedPlanEnvelopeCodec::decode,
            ApplyRetryReceiptGate(identityPort,verifiedReceipts),
            ApplyPreflightGate(catalog,reality,listOf(binding)),ApplyBindingResolutionGate(listOf(binding)),
            ApplyTransactionExecutor(reality,reality,authorized,final),reality.applyAttemptLookup,verifiedReceipts) { applying,identity ->
            val current=workspace.load(applying.context())
            val ok=applying.state==ConversationPlanReviewState.APPLYING && applying.transactionId==identity.transactionId &&
                applying.planFingerprint==context.planFingerprint && current?.review==applying &&
                current.envelope().contentEquals(envelope) && selected()
            if(ok) { reality.promoteBetaHouseholdNeeds(identity);promoted=identity }
            ok
        }
    }
}
