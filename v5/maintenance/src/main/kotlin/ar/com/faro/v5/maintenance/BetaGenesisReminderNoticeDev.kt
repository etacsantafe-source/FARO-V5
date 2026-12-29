package ar.com.faro.v5.maintenance

import ar.com.faro.v5.delivery.api.*
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.owner.matters.api.MatterId
import ar.com.faro.v5.owner.reminders.api.*
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.auxiliary.S4W03NoticeAttentionReceiptV4Result
import ar.com.faro.v5.store.reality.RealityStore
import java.nio.file.Path
import java.util.UUID

data class BetaReminderNoticeRoot(val installation: String, val generation: String)
sealed interface BetaReminderNoticeAction {
    val root: BetaReminderNoticeRoot
    data class Reminders(override val root: BetaReminderNoticeRoot, val after: String? = null,
        val limit: Int = 64) : BetaReminderNoticeAction { init { require(limit in 1..128) } }
    data class Notices(override val root: BetaReminderNoticeRoot, val after: String? = null,
        val limit: Int = 64) : BetaReminderNoticeAction { init { require(limit in 1..128) } }
    data class Reconcile(override val root: BetaReminderNoticeRoot, val from: Long, val until: Long,
        val max: Int = 64) : BetaReminderNoticeAction {
        init { require(from >= 0L && until > from && until-from <= 370L*86_400_000L && max in 1..128) }
    }
    data class Attention(override val root: BetaReminderNoticeRoot, val notice: NoticeId,
        val key: String, val revision: Long, val target: NoticeAttention) : BetaReminderNoticeAction {
        init {
            require(key.matches(Regex("[A-Za-z0-9][A-Za-z0-9._:/-]{0,191}")) && revision in 1 until Long.MAX_VALUE)
            require(target == NoticeAttention.SEEN || target == NoticeAttention.DISMISSED)
        }
    }
}
enum class BetaReminderNoticeGrant { REMINDER_READ, NOTICE_READ, RECONCILE_LOCAL, ATTENTION }
sealed interface BetaReminderNoticeResult {
    data class ReminderPage(val revision: Long,val rules: List<ReminderRule>,val occurrences: List<ReminderOccurrence>,
        val next: String?,val omitted: Int,val occurrencesTruncated: Boolean) : BetaReminderNoticeResult
    data class NoticePage(val revision: Long,val rows: List<NoticeSnapshot>,val next: String?,val omitted: Int) : BetaReminderNoticeResult
    data class Reconciled(val result: ReminderLocalNoticeReconcileCore.Result) : BetaReminderNoticeResult
    data class AttentionResult(val result: S4W03NoticeAttentionReceiptV4Result) : BetaReminderNoticeResult
    data object Denied : BetaReminderNoticeResult
    data object Unavailable : BetaReminderNoticeResult
    data object Unknown : BetaReminderNoticeResult
}

internal class BetaGenesisReminderNoticeMaterialScope(
    private val directory: Path, private val gate: SingleProcessMaterialWriteGate,
    internal val evidence: BetaGenesisMaterialAdmission.Evidence,
    private val physical: FileDevRootLease.BetaAuxiliaryWitness, private val fence: () -> Unit,
    private val quarantine: (Throwable) -> Unit,
) {
    private val thread = Thread.currentThread()
    private var live = true
    private var used = false
    private val pointer = evidence.material.pointer
    internal fun requireLive() {
        check(live && Thread.currentThread() === thread); fence()
        check(physical.requireAuxiliaryFile(gate,pointer.generationId.value,pointer.sequence) ==
            directory.resolve(GenerationStoreFiles.AUXILIARY))
    }
    internal fun invalidate() { check(Thread.currentThread() === thread); live = false }
    fun execute(action: BetaReminderNoticeAction, granted: () -> Boolean,
        linkGranted: (String) -> Boolean, onWrite: () -> Unit): BetaReminderNoticeResult {
        requireLive();check(!used);used=true
        check(action.root == BetaReminderNoticeRoot(evidence.material.request.installationId,pointer.generationId.value))
        fun admitted(): Boolean = granted() && runCatching { requireLive(); true }.getOrDefault(false)
        check(admitted())
        val resources = mutableListOf<AutoCloseable>()
        var primary: Throwable? = null
        fun <T : AutoCloseable> opened(open: () -> T): T {
            check(admitted())
            val store = try { open() } catch (failure: Throwable) {
                if (failure.suppressed.isNotEmpty()) quarantine(failure)
                throw failure
            }
            resources += store
            check(admitted())
            return store
        }
        try {
            val reality = opened { RealityStore(directory.resolve(GenerationStoreFiles.REALITY).toString(),
                planningStage8=true,materialWriteGate=gate,householdActive16DevReadOnly={ requireLive(); true }) }
            fun snapshot() = reality.planningDueReadOwnersForTrustedHost().reminders.read()
            val initial=snapshot()
            val matters=reality.matterPersistence.read()
            fun links(id: String): Boolean = linkGranted(id) && matters.matters.any { it.id.value == id }
            fun visible(rule: ReminderRule) = rule.linkedMatterId?.let(::links) != false
            fun sourceCurrent() = admitted() && snapshot() == initial && reality.matterPersistence.read() == matters
            // A linked rule is omitted rather than downgraded to an unlinked rule.
            val allowed=initial.rules.filter(::visible)
            val allowedIds=allowed.map { it.id.value }.toSet()
            if(action is BetaReminderNoticeAction.Reminders) {
                val rows=allowed.sortedBy { it.id.value }.filter { action.after == null || it.id.value > action.after }
                val page=rows.take(action.limit)
                val ids=page.map { it.id }.toSet()
                val occurrences=initial.occurrences.filter { it.ruleId in ids }
                check(sourceCurrent())
                return BetaReminderNoticeResult.ReminderPage(initial.revision,page,occurrences.take(128),
                    if(rows.size>page.size) page.last().id.value else null,initial.rules.size-allowed.size,occurrences.size>128)
            }
            val purpose=when(action) {
                is BetaReminderNoticeAction.Notices -> AuxiliaryDeliveryStore.Companion.BetaNoticePurpose.READ
                is BetaReminderNoticeAction.Reconcile -> AuxiliaryDeliveryStore.Companion.BetaNoticePurpose.RECONCILE_LOCAL
                is BetaReminderNoticeAction.Attention -> AuxiliaryDeliveryStore.Companion.BetaNoticePurpose.ATTENTION
                else -> error("Reminder read has no Auxiliary access")
            }
            val attention=(action as? BetaReminderNoticeAction.Attention)?.let {
                AuxiliaryDeliveryStore.Companion.BetaNoticeAttentionRequest(it.key,it.notice,it.revision,it.target)
            }
            val aux=opened { AuxiliaryDeliveryStore.openBetaNoticeExistingDev(physical,gate,pointer.generationId.value,
                pointer.sequence,purpose,attention,::admitted) }
            fun noticeVisible(n: NoticeSnapshot) = n.sourceRef.value.removePrefix("reminder:") in allowedIds
            return when(action) {
                is BetaReminderNoticeAction.Notices -> {
                    val all=aux.read()
                    val visible=all.filter(::noticeVisible)
                    val rows=visible.sortedBy { it.noticeId.value }.filter { action.after == null || it.noticeId.value > action.after }
                    val page=rows.take(action.limit)
                    check(sourceCurrent())
                    BetaReminderNoticeResult.NoticePage(initial.revision,page,
                        if(rows.size>page.size) page.last().noticeId.value else null,all.size-visible.size)
                }
                is BetaReminderNoticeAction.Reconcile -> {
                    val result=ReminderLocalNoticeReconcileCore.reconcile(initial,action.from,action.until,action.max,::links,
                        ::admitted,::sourceCurrent,aux::current,{ c -> onWrite(); aux.route(c) },aux::read,
                        { id -> onWrite(); aux.resolve(id) })
                    BetaReminderNoticeResult.Reconciled(result)
                }
                is BetaReminderNoticeAction.Attention -> {
                    val row=aux.read().singleOrNull { it.noticeId == action.notice } ?: return BetaReminderNoticeResult.Denied
                    if(!noticeVisible(row) || !sourceCurrent()) return BetaReminderNoticeResult.Denied
                    onWrite()
                    val result=aux.attention(action.key,action.notice,action.revision,action.target)
                    if(!sourceCurrent()) BetaReminderNoticeResult.Unknown else BetaReminderNoticeResult.AttentionResult(result)
                }
                else -> error("Reminder read has no Auxiliary access")
            }
        } catch(failure: Throwable) { primary=failure;throw failure }
        finally { closePinnedHouseholdStoresDevOnly(resources,primary,quarantine) }
    }
}

class BetaGenesisReminderNoticeDev private constructor(private val platform: BetaGenesisAndroidPlatform,
    private val gate: SingleProcessMaterialWriteGate, private val phase: BetaGenesisMaterialAdmission.Evidence) : AutoCloseable {
    private val lock=Any()
    private var foreground=false
    private var closed=false
    private var running=false
    private var session=UUID.randomUUID()
    private data class Grant(val action: BetaReminderNoticeAction,val session: UUID,val start: Long,val life: Long)
    private val grants=mutableMapOf<BetaReminderNoticeGrant,Grant>()
    private val links=mutableMapOf<String,Grant>()
    private fun fresh(action: BetaReminderNoticeAction,lifetime: Long): Grant {
        check(foreground && !closed && !running);require(lifetime in 1..120_000L)
        return Grant(action,session,System.nanoTime(),lifetime*1_000_000L)
    }
    private fun valid(grant: Grant,action: BetaReminderNoticeAction): Boolean {
        val elapsed=System.nanoTime()-grant.start
        return foreground && !closed && grant.session==session && grant.action==action && elapsed>=0 && elapsed<grant.life
    }
    private fun scopes(action: BetaReminderNoticeAction): Set<BetaReminderNoticeGrant> = when(action) {
        is BetaReminderNoticeAction.Reminders -> setOf(BetaReminderNoticeGrant.REMINDER_READ)
        is BetaReminderNoticeAction.Notices -> setOf(BetaReminderNoticeGrant.REMINDER_READ,BetaReminderNoticeGrant.NOTICE_READ)
        is BetaReminderNoticeAction.Reconcile -> setOf(BetaReminderNoticeGrant.REMINDER_READ,BetaReminderNoticeGrant.RECONCILE_LOCAL)
        is BetaReminderNoticeAction.Attention -> setOf(BetaReminderNoticeGrant.REMINDER_READ,BetaReminderNoticeGrant.NOTICE_READ,BetaReminderNoticeGrant.ATTENTION)
    }
    fun foregroundEnteredDev()=synchronized(lock) { check(!closed);if(!foreground) { foreground=true;session=UUID.randomUUID();grants.clear();links.clear() } }
    fun foregroundLostDev()=synchronized(lock) { foreground=false;session=UUID.randomUUID();grants.clear();links.clear() }
    fun confirmDev(action: BetaReminderNoticeAction, scope: BetaReminderNoticeGrant,lifetime: Long=120_000L)=synchronized(lock) {
        require(scope in scopes(action));grants[scope]=fresh(action,lifetime)
    }
    fun confirmLinkDev(action: BetaReminderNoticeAction,id: String,lifetime: Long=120_000L)=synchronized(lock) {
        MatterId.of(id);links[id]=fresh(action,lifetime)
    }
    fun revokeDev(scope: BetaReminderNoticeGrant) { synchronized(lock) { grants.remove(scope) } }
    fun revokeLinksDev()=synchronized(lock) { links.clear() }
    override fun close()=synchronized(lock) { closed=true;foregroundLostDev() }
    fun execute(action: BetaReminderNoticeAction): BetaReminderNoticeResult {
        val copies=synchronized(lock) {
            if(running || scopes(action).any { grants[it]?.let { g -> valid(g,action) } != true }) return BetaReminderNoticeResult.Denied
            running=true
            grants.filterKeys { it in scopes(action) } to links.filterValues { valid(it,action) }
        }
        fun current(): Boolean=synchronized(lock) {
            copies.first.all { (k,g) -> grants[k]===g && valid(g,action) } &&
                copies.second.all { (k,g) -> links[k]===g && valid(g,action) }
        }
        fun link(id: String)=synchronized(lock) { copies.second[id]?.let { links[id]===it && valid(it,action) } == true }
        var attempted=false
        var result: BetaReminderNoticeResult=BetaReminderNoticeResult.Unavailable
        return try {
            check(current())
            BetaGenesisMaterialAdmission.borrowReminderNoticeAndroidDev(platform,gate) { material ->
                check(material.evidence==phase && current())
                result=material.execute(action,::current,::link) { attempted=true }
            }
            if(!current()) { if(attempted) BetaReminderNoticeResult.Unknown else BetaReminderNoticeResult.Denied } else result
        } catch(_: Exception) { if(attempted) BetaReminderNoticeResult.Unknown else BetaReminderNoticeResult.Unavailable }
        finally { synchronized(lock) {
            copies.first.forEach { (k,g) -> if(grants[k]===g) grants.remove(k) }
            copies.second.forEach { (k,g) -> if(links[k]===g) links.remove(k) }
            running=false
        } }
    }
    companion object {
        fun openAndroidDev(platform: BetaGenesisAndroidPlatform,gate: SingleProcessMaterialWriteGate)=
            BetaGenesisReminderNoticeDev(platform,gate,BetaGenesisMaterialAdmission.inspectAndroidDev(platform,gate))
    }
}
