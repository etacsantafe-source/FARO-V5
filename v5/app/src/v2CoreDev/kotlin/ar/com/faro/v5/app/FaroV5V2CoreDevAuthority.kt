package ar.com.faro.v5.app

import android.app.Application
import ar.com.faro.v5.delivery.api.NoticeAttention
import ar.com.faro.v5.delivery.api.NoticeId
import ar.com.faro.v5.evidence.CommercialEvidenceStore
import ar.com.faro.v5.evidence.WebEvidenceStore
import ar.com.faro.v5.generation.FaroV5Finance9DevCutoverRuntime
import ar.com.faro.v5.generation.FaroV5GenerationStoreGraph
import ar.com.faro.v5.kernel.contracts.*
import ar.com.faro.v5.kernel.runtime.CanonicalPreparedPlanEnvelopeVerifier
import ar.com.faro.v5.kernel.runtime.PreparedPlan
import ar.com.faro.v5.kernel.runtime.PreparedPlanEnvelopeCodec
import ar.com.faro.v5.workspace.WorkspacePlanReviewCreateRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewTransitionRequest
import ar.com.faro.v5.workspace.WorkspacePlanReviewWriteResult
import java.security.MessageDigest
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.auxiliary.AuxiliaryDeliveryStore
import ar.com.faro.v5.store.auxiliary.S4W03NoticeAttentionReceiptV4Result
import ar.com.faro.v5.store.reality.RealityStore
import ar.com.faro.v5.owner.finance.api.FinanceSnapshotReadApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import ar.com.faro.v5.workspace.ConversationWorkspaceStore
import ar.com.faro.v5.workspace.WorkspaceHistoryPage
import ar.com.faro.v5.workspace.WorkspaceHistoryQuery
import ar.com.faro.v5.surface.FaroV5SearchReadPort
import ar.com.faro.v5.surface.FaroV5AvisosReadPort
import kotlinx.coroutines.flow.MutableStateFlow
import ar.com.faro.v5.surface.FaroV5ActivityReadPort
import java.nio.file.Files
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.nio.file.LinkOption
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicBoolean
import java.util.function.BooleanSupplier
import java.util.function.Supplier

/**
 * Compiled ONLY in the v2CoreDev Android variant; not present in shipping or ordinary debug.
 * Local-only five-owner activation with a durable bootstrap journal and real active pointer.
 * No model gateway, Apply port, external action or OS-delivery port is constructed.
 */
internal class FaroV5V2CoreDevAuthority(
    private val root: Path,
    private val admission: FaroV5DevOpenAdmission? = null,
    private val w01Finance9: Boolean = false,
    private val searchMode: SearchMode = SearchMode.LEGACY_FEDERATED,
    private val productChatCommit: ProductChatCommitFence? = null,
) {
    /** Product First G0 must not even mint Reality search epochs. Existing DEV defaults unchanged. */
    internal enum class SearchMode { LEGACY_FEDERATED, WORKSPACE_ONLY }

    companion object {
        // One DEV material-write authority for all Activity sessions in this process.
        private val sharedGate = SingleProcessMaterialWriteGate()
    }
    private val gate = sharedGate
    private val initialId = StorageGenerationId("v2-core-dev-legacy-base-1")
    private val targetId = StorageGenerationId("v2-core-dev-workspace-1")
    private val operationId = MaintenanceOperationId("v2-core-dev-first-activation-1")

    fun open(): Session = openWithLease()

    private fun openWithLease(
        planningUpgrade: (() -> Boolean)? = null,
        financeUpgrade: (() -> Boolean)? = null,
        auxiliaryUpgrade: (() -> Boolean)? = null,
    ): Session {
        val normalized = root.toAbsolutePath().normalize()
        if (productChatCommit != null) {
            check(searchMode == SearchMode.WORKSPACE_ONLY && !w01Finance9 && admission == null &&
                normalized.fileName.toString() == "faro-product-first-dev-root")
        }
        check(!Files.isSymbolicLink(normalized)) { "DEV root must not be a symlink" }
        if (planningUpgrade == null && auxiliaryUpgrade == null) Files.createDirectories(normalized)
        check(Files.isDirectory(normalized, LinkOption.NOFOLLOW_LINKS))
        val runtime = if (w01Finance9) FaroV5Finance9DevCutoverRuntime.acquire(
            normalized, gate, CanonicalPreparedPlanEnvelopeVerifier,
        ) else null
        // The ordinary V2 Core DEV host owns the SAME filesystem root lock as Finance9.
        // Never acquire twice when the Finance9 runtime already owns it.
        val coreRootLease = if (runtime == null) FaroV5CoreDevRootLease.acquire(normalized, gate) else null
        return try {
            coreRootLease?.assertLive()
            openSession(normalized, runtime, coreRootLease, planningUpgrade, financeUpgrade, auxiliaryUpgrade)
        } catch (failure: Throwable) {
            var terminal = FaroV5ActiveGenerationGraphOwner.terminalDevClose(failure)
            if (terminal == null) {
                try {
                    if (coreRootLease != null) coreRootLease.assertLive()
                    else checkNotNull(runtime).requireExternalGraphRootLiveDev()
                } catch (lost: Throwable) {
                    if (lost !== failure) failure.addSuppressed(lost)
                    terminal = StoreCloseUnverified(failure, coreRootLease ?: checkNotNull(runtime))
                }
            }
            if (terminal != null) {
                try {
                    if (coreRootLease != null) coreRootLease.quarantineAfterUnverifiedClose(terminal)
                    else checkNotNull(runtime).quarantineExternalGraphCloseDev(terminal)
                } catch (quarantine: Throwable) {
                    if (quarantine !== terminal) terminal.addSuppressed(quarantine)
                }
                throw terminal
            }
            runCatching { runtime?.close() }.exceptionOrNull()?.let(failure::addSuppressed)
            runCatching { coreRootLease?.close() }.exceptionOrNull()?.let(failure::addSuppressed)
            throw failure
        }
    }

    private fun openSession(
        normalized: Path,
        runtime: FaroV5Finance9DevCutoverRuntime?,
        coreRootLease: FaroV5CoreDevRootLease?,
        planningUpgrade: (() -> Boolean)?,
        financeUpgrade: (() -> Boolean)?,
        auxiliaryUpgrade: (() -> Boolean)?,
    ): Session {
        fun requireHeldRoot() {
            if (coreRootLease != null) coreRootLease.assertLive()
            else checkNotNull(runtime).requireExternalGraphRootLiveDev()
        }
        fun <T> probeHealth(open: () -> FaroV5GenerationStoreGraph, inspect: (FaroV5GenerationStoreGraph) -> T): T {
            requireHeldRoot()
            return FaroV5ActiveGenerationGraphOwner.useHeldDevHealth(open, inspect).also { requireHeldRoot() }
        }
        requireHeldRoot()
        val recovered = runtime?.recover()
        // Initial bootstrap checks pristine transport before any journal or
        // replay-fence constructor can materialize its directories.
        val pointer = FileActiveGenerationPointer(normalized)
        if (pointer.read() == null) {
            check(recovered == null && planningUpgrade == null && auxiliaryUpgrade == null)
            val locator = ActiveGenerationStorageLocator(normalized)
            check(runtime != null || coreRootLease != null) { "DEV bootstrap requires root lease" }
            locator.ensureInitialGenerationAndGetDirectoryUnderFinance9DevLease(
                initialId.value, "v2-core-dev-recovery-base-1",
            )
        }
        val planning8 = FaroV5V2Planning8DevHost(normalized, gate, requireHeldDevLease = {
            try {
                requireHeldRoot()
            } catch (failure: Throwable) {
                // Never authorize a rollback after losing the root.
                throw StoreCloseUnverified(failure, coreRootLease ?: checkNotNull(runtime))
            }
        })
        if (planningUpgrade != null) {
            check(recovered == null) { "DEV root already has a Finance9 cutover record" }
            planning8.promoteAfterExplicitForegroundRequest(planningUpgrade)
        }
        if (recovered == null) planning8.recoverPreviouslyAuthorizedOrFail()
        val finance9 = if (
            financeUpgrade != null && recovered?.status != FaroV5Finance9DevCutoverRuntime.Status.ACTIVE_NINE
        ) {
            val origin = checkNotNull(pointer.read())
            if (recovered == null) planning8.requireCompleted(origin)
            else {
                check(checkNotNull(runtime).isCurrent(recovered))
                planning8.requireFinance9Predecessor(origin)
            }
            val id = "w01-finance9-" + UUID.randomUUID()
            val now = System.currentTimeMillis()
            checkNotNull(runtime).start(
                MaintenanceOperationId(id),
                StorageGenerationDescriptor(StorageGenerationId(id), "w01-finance9-dev-v1", now),
                origin,
                now,
                financeUpgrade,
            )
        } else recovered
        val activeNine = FaroV5Finance9DevCutoverRuntime.Status.ACTIVE_NINE
        val alreadyAuxiliary4 = finance9?.let { it.auxiliary4 && it.status == activeNine } == true
        val financeSelection = if (auxiliaryUpgrade != null && !alreadyAuxiliary4) {
            val active = checkNotNull(finance9) { "Auxiliary4 requires a completed Finance9 generation" }
            val owner = checkNotNull(runtime)
            check((active.status == activeNine || active.auxiliary4) && owner.isCurrent(active))
            val id = "w03-auxiliary4-" + UUID.randomUUID()
            val now = System.currentTimeMillis()
            owner.startAuxiliary4(
                MaintenanceOperationId(id),
                StorageGenerationDescriptor(StorageGenerationId(id), "w03-auxiliary4-dev-v1", now),
                active.pointer, now, auxiliaryUpgrade,
            )
        } else finance9
        val financeOwnsGraph = financeSelection?.let { it.status == activeNine || it.auxiliary4 } == true
        val auxiliary4Selected = financeSelection?.let { it.status == activeNine && it.auxiliary4 } == true
        if (financeSelection != null) {
            check(checkNotNull(runtime).isCurrent(financeSelection))
            if (!financeOwnsGraph) planning8.requireFinance9Predecessor(financeSelection.pointer)
        }
        val layout = FileStorageGenerationLayout(normalized)
        val journal = FileBootstrapJournal(normalized)
        val replayFence = FileGenerationReplayFence(normalized)
        val quiescence = MaterialWriteGateQuiescence(gate)
        val coordinator = ValidatedGenerationActivationCoordinator(
            journal = journal,
            activePointer = pointer,
            generationLayout = layout,
            quiescence = quiescence,
            generationSwitch = GenerationSwitchCoordinator(journal, pointer, layout),
            runtime = GenerationRuntimeActivationPort { _, generationId ->
                val pinned = checkNotNull(pointer.read()).also { check(it.generationId == generationId) }
                probeHealth(open = {
                    FaroV5ActiveGenerationGraphOwner.openForHeldCoreDev(
                        normalized, pinned, gate, ::requireHeldRoot,
                    )
                }) { graph -> graph.workspace != null && graph.verifyHealthy() }
            },
            replayFence = replayFence,
            // No delivery projection is made by this development-only authority.
            projections = GenerationProjectionReconciliationPort { _, _ -> Unit },
            preSwitchAdmission = FaroV5PreSwitchHostAdmission(
                layout = layout,
                activePointer = pointer,
                v2HostCertified = true,
                verifyQuarantinedV2 = { staged ->
                    probeHealth(open = {
                        FaroV5GenerationStoreGraph.openStagedV2ForHeldDevWithVerifiedPartialClose(
                            staged, CanonicalPreparedPlanEnvelopeVerifier, gate,
                        )
                    }) { it.workspace != null && it.verifyHealthy() }
                },
            ),
        )

        val descriptor = StorageGenerationDescriptor(
            targetId, "v2-core-dev-five-store-schema-1", 1L,
        )
        fun advance(from: BootstrapJournalEntry, phase: BootstrapPhase): BootstrapJournalEntry {
            val next = BootstrapTransitionPolicy.transition(from, phase)
            check(journal.compareAndSet(from, next)) { "DEV bootstrap CAS transition failed" }
            return next
        }
        fun initializeFiveStores(dir: Path) {
            RealityStore(dir.resolve(GenerationStoreFiles.REALITY).toString()).use { }
            CommercialEvidenceStore(
                dir.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString(),
            ).use { }
            WebEvidenceStore(dir.resolve(GenerationStoreFiles.WEB_EVIDENCE).toString()).use { }
            AuxiliaryDeliveryStore(dir.resolve(GenerationStoreFiles.AUXILIARY).toString()).use { }
            ConversationWorkspaceStore(dir.resolve(GenerationStoreFiles.WORKSPACE).toString()).use { }
        }

        if (financeSelection == null) when (pointer.read()?.generationId) {
            initialId -> {
                // Resume only the exact pending DEV operation. A completed, foreign
                // or already-writing journal cannot be replayed against the V1 pointer.
                val pending = journal.pending()
                check(pending.all { it.operationId == operationId }) {
                    "DEV startup found a foreign pending bootstrap"
                }
                val prior = journal.read(operationId)
                var entry = if (prior == null) {
                    check(pending.isEmpty()) { "DEV startup has an unexpected pending bootstrap" }
                    BootstrapJournalEntry(
                        operationId, MaintenanceOperationKind.RESTORE,
                        initialId, targetId, BootstrapPhase.PREPARING,
                    ).also { journal.create(it) }
                } else {
                    check(pending.size == 1 && pending.single() == prior &&
                        prior.kind == MaintenanceOperationKind.RESTORE &&
                        prior.previousGenerationId == initialId &&
                        prior.targetGenerationId == targetId &&
                        !prior.materialWritesAccepted) {
                        "DEV recovery journal identity, owner or phase mismatch"
                    }
                    prior
                }
                check(pointer.read()?.generationId == initialId) {
                    "DEV V1 pointer changed before bootstrap recovery"
                }
                when (entry.phase) {
                    BootstrapPhase.PREPARING -> {
                        // Existing V2 pre-database metadata can be resumed exactly.
                        // If none exists, stageWorkspaceV2 requires a never-used path.
                        // SQLite residue, symlinks or an orphaned empty directory
                        // fail closed in BOTH paths: never delete or adopt them.
                        val staged = try {
                            layout.resumeWorkspaceV2(descriptor)
                        } catch (_: IllegalStateException) {
                            layout.stageWorkspaceV2(descriptor)
                        }
                        initializeFiveStores(staged.directory)
                        entry = advance(entry, BootstrapPhase.STAGED)
                    }
                    BootstrapPhase.STAGED,
                    BootstrapPhase.VALIDATED -> Unit
                    else -> error("DEV V1 recovery does not admit bootstrap phase ${entry.phase}")
                }
                if (entry.phase == BootstrapPhase.STAGED) {
                    // Never reinitialize a partially written SQLite set.
                    val staged = layout.requireStaged(targetId)
                    probeHealth(open = {
                        FaroV5GenerationStoreGraph.openStagedV2ForHeldDevWithVerifiedPartialClose(
                            staged, CanonicalPreparedPlanEnvelopeVerifier, gate,
                        )
                    }) { check(it.workspace != null && it.verifyHealthy()) }
                    entry = advance(entry, BootstrapPhase.VALIDATED)
                }
                check(entry.phase == BootstrapPhase.VALIDATED)
                check(pointer.read()?.generationId == initialId) {
                    "DEV V1 pointer changed before validated activation"
                }
                val result = if (prior == null) {
                    coordinator.activate(operationId)
                } else {
                    coordinator.recover(operationId)
                }
                check(result is GenerationActivationResult.Activated) {
                    "DEV five-owner recovery/promotion not admitted: $result"
                }
            }
            targetId -> {
                // Crash recovery is allowed only for the same durable operation.
                check(journal.pending().all { it.operationId == operationId }) {
                    "DEV encountered a foreign maintenance operation"
                }
                val pending = journal.pending()
                if (pending.isNotEmpty()) {
                    check(pending.single().phase in setOf(
                        BootstrapPhase.VALIDATED,
                        BootstrapPhase.SWITCH_PREPARED,
                        BootstrapPhase.SWITCHED,
                        BootstrapPhase.HEALTH_VERIFIED,
                        BootstrapPhase.COMPLETED,
                    )) { "DEV pending journal phase requires manual recovery" }
                    check(coordinator.recover(operationId) is GenerationActivationResult.Activated) {
                        "DEV activation recovery did not converge"
                    }
                }
            }
            planning8.targetId -> {
                // Exact Reality8 operation was already recovered or verified.
                planning8.requireCompleted(checkNotNull(pointer.read()))
            }
            else -> error("DEV active generation has unexpected identity")
        }

        // Pin FULL pointer on every session: a past generation ID is never an
        // adequate authorization token after ABA or a Reality7→8 cutover.
        val openingPointer = checkNotNull(pointer.read()) { "DEV active pointer missing" }
        check(financeSelection == null || financeSelection.pointer == openingPointer)
        val activeId = openingPointer.generationId
        val oldFinalEntry = if (financeSelection != null) null else if (activeId == targetId) {
            checkNotNull(journal.read(operationId)).also {
                check(it.phase == BootstrapPhase.COMPLETED && it.materialWritesAccepted &&
                    replayFence.isInstalled(MaintenanceOperationKind.RESTORE, targetId))
            }
        } else {
            check(activeId == planning8.targetId)
            planning8.requireCompleted(openingPointer)
            null
        }
        val graph = if (financeOwnsGraph) {
            checkNotNull(runtime).openCommittedFinance9ForCoreDev(checkNotNull(financeSelection))
        } else if (activeId == planning8.targetId)
            FaroV5ActiveGenerationGraphOwner.openExistingPlanning8ForCertifiedHost(
                normalized, activeId.value, openingPointer.sequence, gate, true, ::requireHeldRoot,
            )
        else FaroV5ActiveGenerationGraphOwner.openForHeldCoreDev(
            normalized, openingPointer, gate, ::requireHeldRoot,
        )
        val readAccesses = mutableListOf<FaroV5V2CoreDevSearchReadAuthority>()
        var pointerObserver: Runnable? = null
        val alive = AtomicBoolean(true)
        return try {
            requireHeldRoot()
            val workspace = checkNotNull(graph.workspace)
            val current = Supplier { pointer.read()?.generationId?.value ?: "" }
            val ready = BooleanSupplier {
                val observed = pointer.read()
                alive.get() && admission?.live?.get() != false && observed == openingPointer &&
                    runCatching { requireHeldRoot() }.isSuccess &&
                    if (financeSelection != null) {
                        checkNotNull(runtime).isCurrent(financeSelection) &&
                            (financeOwnsGraph || runCatching {
                                planning8.requireFinance9Predecessor(openingPointer)
                            }.isSuccess)
                    } else if (activeId == targetId)
                        journal.read(operationId) == oldFinalEntry &&
                            replayFence.isInstalled(MaintenanceOperationKind.RESTORE, targetId)
                    else planning8.isCommittedCurrent(openingPointer)
            }
            val reads = FaroV5ActiveChatReadSession(
                activeId.value, workspace, workspace, current, ready,
            )
            val productFence = productChatCommit?.let { foreground ->
                ProductChatCommitFence { commit ->
                    foreground.commitWhileCurrent {
                        check(ready.getAsBoolean() && current.get() == activeId.value)
                        commit()
                    }
                }
            }
            val selectionBinding: ConversationWorkspaceSelectionPort = if (productFence == null) workspace
            else object : ConversationWorkspaceSelectionPort by workspace {
                override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey) =
                    workspace.createProductChat(id, atMillis, key, productFence)
            }
            val composerBinding: ConversationComposerPort = if (productFence == null) workspace
            else object : ConversationComposerPort by workspace {
                override suspend fun sendDraft(request: ConversationDraftSendRequest) =
                    workspace.sendProductDraft(request, productFence)
            }
            val selection = FaroV5ActiveChatSelectionSession(
                activeId.value, selectionBinding, gate, current, ready,
            )
            val productSelection: ConversationWorkspaceSelectionPort = if (productFence == null) selection.port
            else object : ProductConversationRestorePort {
                override suspend fun createAndSelect(id: ConversationId, atMillis: Long, key: IdempotencyKey) =
                    selection.port.createAndSelect(id, atMillis, key)

                override suspend fun select(id: ConversationId, key: IdempotencyKey) = selection.port.select(id, key)

                override suspend fun restoreArchived(id: ConversationId, key: IdempotencyKey) =
                    gate.withMaterialWrite {
                        check(ready.getAsBoolean() && pointer.read() == openingPointer)
                        workspace.restoreProductArchivedChat(id, key,
                            "${openingPointer.generationId.value}:${openingPointer.sequence}", productFence)
                    }
            }
            val composer = FaroV5ActiveChatComposerSession(
                activeId.value, composerBinding, gate, current, ready,
            )
            // DEV search authority is scoped to THIS verified host session.
            // Never persist a grant or reuse a Workspace write authority token.
            val access = FaroV5V2CoreDevSearchReadAuthority {
                ready.getAsBoolean()
            }
            readAccesses += access
            access.grantAfterVerifiedOpen()
            val observer = Runnable { readAccesses.forEach { it.invalidate() } }
            pointer.addChangeListener(observer)
            pointerObserver = observer
            val canonical = FaroV5WorkspaceSearchReadSource(
                activeId.value, workspace,
                { pointer.read()?.generationId?.value },
                { access.epochOrNull() },
                { ready.getAsBoolean() },
            )
            val workspaceSearch = FaroV5WorkspaceSearchSurfaceAdapter(
                canonical, selection.port, access.invalidations,
            )
            // G0 fail-closed: Workspace-only opens NO Finance/Objectives/Matters search
            // owner epochs or canonical Reality read sources. Legacy DEV remains federated.
            val search: FaroV5SearchReadPort = if (searchMode == SearchMode.WORKSPACE_ONLY) {
                workspaceSearch
            } else {
            // Independent DEV-only grants for Reality Finance, Objectives and
            // Matters; none of these epochs reuses the Workspace read grant.
            fun grantRealityRead(): FaroV5V2CoreDevSearchReadAuthority =
                FaroV5V2CoreDevSearchReadAuthority { ready.getAsBoolean() }.also {
                    readAccesses += it
                    it.grantAfterVerifiedOpen()
                }
            val financeGrant = grantRealityRead()
            val objectiveGrant = grantRealityRead()
            val matterGrant = grantRealityRead()
            val financeSource = FaroV5FinanceSearchReadSource(
                activeId.value,
                FinanceSnapshotReadApi { graph.reality.financePersistence.read() },
                { pointer.read()?.generationId?.value },
                { financeGrant.epochOrNull() },
                { ready.getAsBoolean() },
            )
            val objectiveSource = FaroV5ObjectivesSearchReadSource(
                activeId.value, graph.reality.objectivePersistence,
                { pointer.read()?.generationId?.value },
                { objectiveGrant.epochOrNull() },
                { ready.getAsBoolean() },
            )
            val matterSource = FaroV5MattersSearchReadSource(
                activeId.value, graph.reality.matterPersistence,
                { pointer.read()?.generationId?.value },
                { matterGrant.epochOrNull() },
                { ready.getAsBoolean() },
            )
            FaroV5FederatedSearchSurfaceAdapter(
                canonical, workspaceSearch, financeSource, objectiveSource, matterSource,
                merge(
                    workspaceSearch.invalidations,
                    financeGrant.invalidations,
                    objectiveGrant.invalidations,
                    matterGrant.invalidations,
                ),
            )
            }
            Session(
                graph, alive, reads.workspaceReadPort, reads.timelineReadPort,
                productSelection, composer.port, search, readAccesses.toList(), pointer, observer, openingPointer,
                gate, current, ready, admission, runtime, coreRootLease, financeOwnsGraph, auxiliary4Selected,
                productFence,
            )
        } catch (failure: Throwable) {
            alive.set(false)
            val failedRevocation = collectCoreDevRevocationFailure(
                { pointerObserver?.let { pointer.removeChangeListener(it) } },
                *readAccesses.map { access -> { access.close() } }.toTypedArray(),
            )
            if (failedRevocation != null) {
                if (failedRevocation !== failure) failure.addSuppressed(failedRevocation)
                throw StoreCloseUnverified(failure, graph)
            }
            if (!financeOwnsGraph) {
                try {
                    gate.withQuiescedMaterialWrites { graph.closeVerifiedDev() }
                } catch (closing: Throwable) {
                    val unverified = if (closing is StoreCloseUnverified) closing
                        else StoreCloseUnverified(closing, graph)
                    try {
                        if (coreRootLease != null) coreRootLease.quarantineAfterUnverifiedClose(unverified)
                        else checkNotNull(runtime).quarantineExternalGraphCloseDev(unverified)
                    } catch (quarantine: Throwable) {
                        if (quarantine !== unverified) unverified.addSuppressed(quarantine)
                    }
                    if (failure !== unverified) unverified.addSuppressed(failure)
                    throw unverified
                }
            }
            throw failure
        }
    }

    /**
     * Dedicated native foreground button only. The existing Android Session
     * must have been closed by the caller BEFORE requesting this operation.
     * Normal Chat/Activity/Pendientes never enter this path.
     */
    internal fun upgradePlanning8AfterExplicitForegroundRequest(
        foreground: () -> Boolean,
    ): Session {
        check(foreground()) { "DEV upgrade denied without foreground click" }
        return openWithLease(planningUpgrade = foreground)
    }

    internal fun upgradeFinance9AfterExplicitForegroundRequest(foreground: () -> Boolean): Session {
        check(w01Finance9 && foreground()) { "DEV Finance9 requires a W01 foreground click" }
        return openWithLease(financeUpgrade = foreground)
    }

    /** The previous session must be closed before requesting this native DEV upgrade. */
    internal fun upgradeAuxiliary4AfterExplicitForegroundRequest(foreground: () -> Boolean): Session {
        check(w01Finance9 && foreground()) { "DEV Auxiliary4 requires an explicit foreground click" }
        return openWithLease(auxiliaryUpgrade = foreground)
    }

    class Session internal constructor(
        private val graph: FaroV5GenerationStoreGraph,
        private val alive: AtomicBoolean,
        val workspaceReadPort: ConversationWorkspaceReadPort,
        val timelineReadPort: ConversationTimelineReadPort,
        val selectionPort: ConversationWorkspaceSelectionPort,
        val composerPort: ConversationComposerPort,
        val searchReadPort: FaroV5SearchReadPort,
        private val searchAccesses: List<FaroV5V2CoreDevSearchReadAuthority>,
        private val pointer: FileActiveGenerationPointer,
        private val pointerObserver: Runnable,
        private val openingPointer: ActiveGenerationPointer,
        private val gate: MaterialWriteGate,
        private val current: Supplier<String>,
        private val ready: BooleanSupplier,
        private val admission: FaroV5DevOpenAdmission?,
        private val financeRuntime: FaroV5Finance9DevCutoverRuntime?,
        private val coreRootLease: AutoCloseable?,
        private val financeOwnsGraph: Boolean,
        internal val auxiliary4Selected: Boolean,
        private val productChatCommit: ProductChatCommitFence? = null,
    ) : AutoCloseable {
        private fun available() = alive.get() && ready.getAsBoolean()

        internal fun resolveProductColdStart(proposed: ConversationId, time: Long, key: IdempotencyKey):
            ConversationSelectionResult {
            val fence = productChatCommit ?: return ConversationSelectionResult.Rejected
            return gate.withMaterialWrite {
                check(available() && pointer.read() == openingPointer)
                val owner = checkNotNull(graph.workspace)
                owner.openProductChat(proposed, time, key,
                    "${openingPointer.generationId.value}:${openingPointer.sequence}", fence)
            }
        }
        internal class BudgetPreview private constructor(
            val chatTitle: String, val state: ConversationPlanReviewState,
            internal val context: ConversationPlanReviewContext, internal val workspaceRevision: Long,
        ) {
            companion object {
                internal fun of(title: String, row: ConversationPlanReviewSnapshot, revision: Long) =
                    BudgetPreview(title, row.state, row.context(), revision)
            }
        }

        private fun previewPlan(): PreparedPlan = PreparedPlan.of(ApplyPlanNode(
            nodeId = PlanNodeId("p004b-budget-preview"),
            preparedOperation = PreparedOperation(
                OperationContractDescriptor(OperationId("finance.dev_budget_preview_only"),
                    CapabilityId("product-dev-preview"), ExecutorId("unbound-dev-preview"),
                    ExecutionProfile.READ_ONLY, ContractVersion("1"),
                    ContractFingerprint("product-dev-preview-v1"), ContractExposure.INTERNAL_ONLY),
                CanonicalPayload.fromEncoded("p004b-preview-v1", "sandbox-only:ARS:12345".toByteArray(Charsets.UTF_8)),
                DependencyStampSet.empty(), IdempotencyKey("p004b-preview-node"),
            ),
            dependsOn = emptySet(),
        ))

        private fun previewId(chat: ConversationId) = "p004b-preview:" +
            MessageDigest.getInstance("SHA-256").digest(chat.value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        private fun previewOwnerCurrent() = productChatCommit != null && coreRootLease != null &&
            !financeOwnsGraph && available() && pointer.read() == openingPointer

        /** Dedicated read projection, never a grant to Reality or a Workspace mutation. */
        internal fun readProductWorkspaceActivity(live: () -> Boolean): WorkspaceHistoryPage? =
            gate.withQuiescedMaterialWrites {
                if (!previewOwnerCurrent() || !live()) return@withQuiescedMaterialWrites null
                val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
                val page = owner.readHistoryPage(WorkspaceHistoryQuery(limit = 50))
                page.takeIf { previewOwnerCurrent() && live() && owner.snapshot().revision == page.ownerRevision }
            }

        internal fun isProductWorkspaceActivityCurrent(revision: Long, live: () -> Boolean): Boolean =
            gate.withQuiescedMaterialWrites {
                if (!previewOwnerCurrent() || !live()) return@withQuiescedMaterialWrites false
                val owner = graph.workspace ?: return@withQuiescedMaterialWrites false
                owner.snapshot().revision == revision && previewOwnerCurrent() && live()
            }

        private fun previewCommit(gesture: ProductChatCommitFence): ProductChatCommitFence =
            ProductChatCommitFence { commit ->
                checkNotNull(productChatCommit).commitWhileCurrent {
                    gesture.commitWhileCurrent {
                        check(previewOwnerCurrent()) { "Product preview Workspace lease changed" }
                        commit()
                    }
                }
            }

        internal fun openBudgetPreview(gesture: ProductChatCommitFence, live: () -> Boolean): BudgetPreview? =
            gate.withMaterialWrite {
                if (!previewOwnerCurrent() || !live()) return@withMaterialWrite null
                val owner = graph.workspace ?: return@withMaterialWrite null
                val snapshot = owner.snapshot()
                val chat = snapshot.workspace.activeConversationId ?: return@withMaterialWrite null
                val title = snapshot.workspace.conversations.singleOrNull { it.id == chat && !it.archived }?.title
                    ?: return@withMaterialWrite null
                val id = previewId(chat)
                val (token, old) = owner.snapshotSelectedPlanReview(chat, id, snapshot.revision)
                    ?: return@withMaterialWrite null
                val plan = previewPlan()
                val (row, revision) = if (old != null) old to snapshot.revision else {
                    if (!live()) return@withMaterialWrite null
                    val result = owner.createPlanReviewForSelected(WorkspacePlanReviewCreateRequest(
                        chat, id, token, snapshot.revision, plan.planFingerprint,
                        "Presupuesto ficticio ARS 123,45. No aplica cambios.",
                        PreparedPlanEnvelopeCodec.encode(plan), IdempotencyKey("$id:create"),
                    ), previewCommit(gesture)) as? WorkspacePlanReviewWriteResult.Saved ?: return@withMaterialWrite null
                    if (result.replayed) return@withMaterialWrite null
                    result.review to Math.addExact(snapshot.revision, 1)
                }
                if (row.planFingerprint != plan.planFingerprint || !previewOwnerCurrent() || !live() ||
                    row.state !in setOf(ConversationPlanReviewState.PENDING, ConversationPlanReviewState.APPROVED,
                        ConversationPlanReviewState.DISCARDED) || row.transactionId != null || row.receipt != null ||
                    owner.snapshotSelectedPlanReview(chat, id, revision)?.second != row) return@withMaterialWrite null
                BudgetPreview.of(title, row, revision)
            }

        internal fun decideBudgetPreview(
            preview: BudgetPreview, confirm: Boolean, gesture: ProductChatCommitFence, live: () -> Boolean,
        ): BudgetPreview? = gate.withMaterialWrite {
            val canDecide = preview.state == ConversationPlanReviewState.PENDING ||
                (!confirm && preview.state == ConversationPlanReviewState.APPROVED)
            if (!previewOwnerCurrent() || !live() || !canDecide) return@withMaterialWrite null
            val c = preview.context
            val owner = graph.workspace ?: return@withMaterialWrite null
            val id = previewId(c.conversationId)
            if (c.reviewId != id || c.planFingerprint != previewPlan().planFingerprint ||
                owner.snapshotSelectedPlanReview(c.conversationId, id, preview.workspaceRevision)?.second?.context() != c)
                return@withMaterialWrite null
            val intent = if (confirm) ConversationPlanReviewIntent.Approve(c) else ConversationPlanReviewIntent.Discard(c)
            val result = owner.transitionPlanReviewForSelected(WorkspacePlanReviewTransitionRequest(
                intent, IdempotencyKey("$id:decision:${preview.workspaceRevision}:$confirm"),
            ), preview.workspaceRevision, previewCommit(gesture)) as? WorkspacePlanReviewWriteResult.Saved
                ?: return@withMaterialWrite null
            val revision = Math.addExact(preview.workspaceRevision, 1)
            if (!previewOwnerCurrent() || !live() || result.replayed || result.review.receipt != null ||
                result.review.transactionId != null ||
                owner.snapshotSelectedPlanReview(c.conversationId, id, revision)?.second != result.review) return@withMaterialWrite null
            BudgetPreview.of(preview.chatTitle, result.review, revision)
        }

        /** No V2Core or production host has the ProductFirst gesture fence. */
        internal fun <T> withExactProductBudgetWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-finance-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal fun <T> withExactProductAccountWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-account-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        /** Minimal selected-Chat observation. This is not a Finance/Reality receipt lookup. */
        internal data class ProductExpenseReviewRead(
            val state: ConversationPlanReviewState?,
            val receiptId: String?,
            val workspaceRevision: Long,
        )

        internal suspend fun readProductExpenseReviewForSelectedChat(
            chat: ConversationId, live: () -> Boolean,
        ): ProductExpenseReviewRead? {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return null
            val owner = graph.workspace ?: return null
            val before = owner.snapshot()
            fun selected(snapshot: ar.com.faro.v5.workspace.WorkspaceRevisionSnapshot): Boolean =
                snapshot.workspace.activeConversationId == chat &&
                    snapshot.workspace.conversations.any { it.id == chat && !it.archived }
            if (!selected(before) || !current()) return null
            // readPlanReviewInternal verifies the sealed envelope and receipt association.
            // No owner call acquiring Finance, no OPEN, no transition and no receipt creation.
            val rows = owner.reviews(chat)
            if (rows.size >= 128 || !current()) return null // bounded projection may be incomplete
            val candidates = rows.filter { it.reviewId.startsWith("p004d2:") }
            if (candidates.size > 1 || candidates.any { it.conversationId != chat ||
                    !it.reviewId.matches(Regex("p004d2:[0-9a-f]{64}")) }) return null
            val row = candidates.singleOrNull()
            val after = owner.snapshot()
            if (after.revision != before.revision || !selected(after) || !current()) return null
            if (row != null) {
                val verified = owner.snapshotSelectedPlanReview(chat, row.reviewId, before.revision) ?: return null
                if (verified.first != row.authorityToken || verified.second != row) return null
            }
            val receipt = row?.receipt
            if (row?.state == ConversationPlanReviewState.COMMITTED) {
                if (receipt == null || receipt.transactionId != row.transactionId ||
                    receipt.planFingerprint != row.planFingerprint) return null
            } else if (receipt != null) return null
            if (!current() || owner.snapshot().let { it.revision != before.revision || !selected(it) }) return null
            if (!current()) return null
            return ProductExpenseReviewRead(row?.state, receipt?.receiptId?.value, before.revision)
        }

        internal fun <T> withExactProductObjectiveCreateWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-objective-create-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal fun <T> withExactProductMatterCreateWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-matter-create-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal fun <T> withExactProductExpenseWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-expense-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal fun <T> withExactProductIncomeWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-income-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal fun <T> withExactProductTransferWorkspace(
            gesture: ProductChatCommitFence, live: () -> Boolean,
            block: (ConversationWorkspaceStore, String, ProductChatCommitFence, () -> Boolean) -> T?,
        ): T? = gate.withQuiescedMaterialWrites {
            fun current() = live() && previewOwnerCurrent()
            if (!current()) return@withQuiescedMaterialWrites null
            val owner = graph.workspace ?: return@withQuiescedMaterialWrites null
            val identity = CanonicalHashBuilder.domain("product-transfer-workspace-root.v1")
                .string("generation", openingPointer.generationId.value)
                .string("sequence", openingPointer.sequence.toString()).sha256Hex()
            block(owner, identity, previewCommit(gesture), ::current).takeIf { current() }
        }

        internal var assistantPorts: FaroV5DevAssistantSessionPorts? = null
            private set

        /** Only native integrated opening supplies trusted components; default CORE never calls this. */
        @Synchronized
        internal fun openAssistantPorts(trusted: FaroV5TrustedAssistantComponents?) {
            check(admission != null && available() && assistantPorts == null)
            assistantPorts = FaroV5DevAssistantSessionPorts.open(graph, gate, current, ready, trusted)
        }

        @Volatile private var bookmarkFolders: FaroV5BookmarkFolderActionBinding? = null
        @Volatile private var bookmarkFoldersProbe: FaroV5AndroidSandboxPrincipal? = null
        @Volatile private var bookmarkReview: FaroV5BookmarkReviewPreparationBinding? = null
        @Volatile private var bookmarkReviewProbe: FaroV5AndroidSandboxPrincipal? = null
        private var bookmarkEpoch: String? = null
        @Volatile private var bookmarkSource: FaroV5BookmarkSourceNavigationBinding? = null
        private var bookmarkAuthority: FaroV5LocalInstallReadAuthority? = null
        private var bookmarkBinding: FaroV5BookmarkReadHostBinding? = null
        private var historyAuthority: FaroV5LocalInstallReadAuthority? = null
        private var historyBinding: FaroV5RealHistoryActivityHostBinding? = null
        private var pendingAuthority: FaroV5LocalInstallReadAuthority? = null
        private var pendingBinding: FaroV5N031ThreeOwnerDueHostBinding? = null

        private var avisosAuthority: FaroV5LocalInstallReadAuthority? = null
        private var avisosProductReadOnly = false
        private var avisosOwnerListener: Runnable? = null
        private var avisosPointerListener: Runnable? = null
        private val avisosChanges = MutableStateFlow(0L)

        /** Native RESUMED gesture only; no other source grants Auxiliary access. */
        @Synchronized
        internal fun openAvisosAfterTrustedForegroundRequest(
            application: Application,
            foreground: () -> Boolean,
        ): FaroV5AvisosReadPort? = openPinnedAvisos(application, foreground, product = false)

        /** Dedicated ProductFirst entry: no generic package-policy widening or attention action. */
        @Synchronized
        internal fun openProductAvisosAfterTrustedForegroundRequest(
            application: Application,
            foreground: () -> Boolean,
        ): FaroV5AvisosReadPort? = openPinnedAvisos(application, foreground, product = true)

        private fun openPinnedAvisos(
            application: Application,
            foreground: () -> Boolean,
            product: Boolean,
        ): FaroV5AvisosReadPort? {
            fun hostAllowed() = if (product) {
                application.packageName == "ar.com.faro.alpha.productfirstdev" &&
                    (application.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                    previewOwnerCurrent()
            } else FaroV5V2CoreDevPackagePolicy.accepts(application.packageName)
            if (!available() || avisosAuthority != null ||
                !runCatching { hostAllowed() && foreground() }.getOrDefault(false)
            ) return null
            val pinned = runCatching { pointer.read() }.getOrNull() ?: return null
            if (pinned != openingPointer || pinned.generationId.value != graph.generationId) return null
            val epoch = UUID.randomUUID().toString()
            val hostReady = {
                available() && runCatching {
                    pointer.read() == pinned && (!product || hostAllowed())
                }.getOrDefault(false)
            }
            val probe = FaroV5AndroidSandboxPrincipal(
                expectedApplicationId = application.packageName,
                pinned = pinned, activePointer = pointer,
                expectedHostEpoch = epoch,
                hostEpochOrNull = { if (available()) epoch else null },
                facts = AndroidPlatformSandboxFactsReader(application),
            )
            val access = FaroV5LocalInstallReadAuthority(probe, pointer, hostReady, foreground)
            var mounted = false
            val ownerListener = Runnable { synchronized(avisosChanges) {
                avisosChanges.value += 1L
            } }
            val pointerListener = Runnable {
                // Poison the authority on structural pointer drift, including A-B-A.
                access.technicalPrincipalOrNull()
                ownerListener.run()
            }
            try {
                val principal = access.technicalPrincipalOrNull() ?: return null
                if (!access.grantAfterTrustedForegroundReadAction(
                        setOf(FaroV5LocalReadDomain.AUXILIARY_NOTICE))) return null
                val grant = access.epochOrNull(principal, FaroV5LocalReadDomain.AUXILIARY_NOTICE,
                    pinned) ?: return null
                val port = FaroV5ActiveAvisosBindingFactory.createPinned(
                    readCanonical = Supplier { graph.auxiliary.readNotices() },
                    expectedGeneration = graph.generationId,
                    activeGeneration = Supplier { pointer.read()?.generationId?.value ?: "" },
                    startupReady = BooleanSupplier { hostReady() },
                    pinnedPointerCurrent = BooleanSupplier {
                        access.epochOrNull(principal, FaroV5LocalReadDomain.AUXILIARY_NOTICE,
                            pinned) == grant
                    },
                    invalidations = merge(access.invalidations,
                        avisosChanges.map { Unit }),
                    attentionClick = if (!product && application.packageName == W03_MATTERS_DEV_ID) {
                        { id: String, revision: Long, seen: Boolean ->
                            val result = runCatching {
                                applyAvisosAttentionAfterExplicitClick(
                                    UUID.randomUUID().toString(), NoticeId.of(id), revision,
                                    if (seen) NoticeAttention.SEEN else NoticeAttention.DISMISSED,
                                    foreground,
                                )
                            }.getOrNull()
                            when (result) {
                                is S4W03NoticeAttentionReceiptV4Result.Committed ->
                                    "Recibo de atención · revisión " + result.resultRevision
                                else -> null
                            }
                        }
                    } else null,
                )
                graph.auxiliary.addNoticeCommitListener(ownerListener)
                avisosOwnerListener = ownerListener
                pointer.addChangeListener(pointerListener)
                avisosPointerListener = pointerListener
                avisosAuthority = access
                avisosProductReadOnly = product
                if (!hostReady() || access.epochOrNull(principal,
                        FaroV5LocalReadDomain.AUXILIARY_NOTICE, pinned) != grant) return null
                mounted = true
                ownerListener.run()
                return port
            } catch (_: Exception) {
                return null
            } finally {
                if (!mounted) {
                    graph.auxiliary.removeNoticeCommitListener(ownerListener)
                    pointer.removeChangeListener(pointerListener)
                    avisosOwnerListener = null
                    avisosPointerListener = null
                    avisosAuthority = null
                    avisosProductReadOnly = false
                    access.close()
                }
            }
        }

        @Synchronized
        internal fun applyAvisosAttentionAfterExplicitClick(
            requestKey: String,
            noticeId: NoticeId,
            expectedRevision: Long,
            target: NoticeAttention,
            foreground: () -> Boolean,
        ): S4W03NoticeAttentionReceiptV4Result {
            val denied = S4W03NoticeAttentionReceiptV4Result.Denied
            if (avisosProductReadOnly || !auxiliary4Selected || !available() || !runCatching(foreground).getOrDefault(false)) return denied
            val access = avisosAuthority ?: return denied
            val principal = access.technicalPrincipalOrNull() ?: return denied
            val domain = FaroV5LocalReadDomain.AUXILIARY_NOTICE
            val readGrant = access.epochOrNull(principal, domain, openingPointer) ?: return denied
            val operation = when (target) {
                NoticeAttention.SEEN -> OperationId("notice.seen.set")
                NoticeAttention.DISMISSED -> OperationId("notice.dismiss")
                else -> return denied
            }
            val epoch = UUID.randomUUID().toString()
            val activeEpoch = {
                epoch.takeIf {
                    available() && foreground() &&
                        access.epochOrNull(principal, domain, openingPointer) == readGrant
                }
            }
            val policy = Planning8TrustedObjectPolicyPort { observed, scope, observedPointer ->
                if (observed == principal && observedPointer == openingPointer && scope.objectId == noticeId.value &&
                    (scope.operationId == OperationId("notice.read") || scope.operationId == operation)
                ) activeEpoch() else null
            }
            return S4W03NoticeAttentionCasHost(
                openingPointer, pointer, graph.auxiliary, gate,
                principal, epoch, activeEpoch, { available() }, foreground, policy,
            ).use { it.explicitClickWithReceipt(requestKey, noticeId, expectedRevision, target) }
        }

        @Synchronized
        internal fun isProductAvisosReadingCurrent(): Boolean {
            if (!avisosProductReadOnly) return false
            val access = avisosAuthority ?: return false
            val principal = access.technicalPrincipalOrNull() ?: return false
            return access.epochOrNull(principal, FaroV5LocalReadDomain.AUXILIARY_NOTICE, openingPointer) != null
        }

        @Synchronized
        internal fun revokeAvisosReadingOnPause() {
            avisosAuthority?.close()
            avisosAuthority = null
            avisosProductReadOnly = false
            avisosOwnerListener?.let { graph.auxiliary.removeNoticeCommitListener(it) }
            avisosOwnerListener = null
            avisosPointerListener?.let { pointer.removeChangeListener(it) }
            avisosPointerListener = null
            synchronized(avisosChanges) { avisosChanges.value += 1L }
        }

        /**
         * DEV-only entry: the caller MUST be the dedicated native button callback
         * while this exact Activity remains RESUMED. Never called on bootstrap,
         * normal Chat open, a model response or background task.
         */
        @Synchronized
        internal fun openActivityAfterTrustedForegroundRequest(
            application: Application,
            foreground: () -> Boolean,
        ): FaroV5ActivityReadPort? {
            if (!available() || historyBinding != null ||
                !FaroV5V2CoreDevPackagePolicy.accepts(application.packageName) ||
                !runCatching { foreground() }.getOrDefault(false)
            ) return null
            val pinned = runCatching { pointer.read() }.getOrNull() ?: return null
            if (pinned != openingPointer || pinned.generationId.value != graph.generationId) return null
            val workspace = graph.workspace ?: return null
            val epoch = UUID.randomUUID().toString()
            val hostReady: () -> Boolean = {
                available() && runCatching {
                    foreground() && pointer.read() == pinned
                }.getOrDefault(false)
            }
            var probe: FaroV5AndroidSandboxPrincipal? = null
            var access: FaroV5LocalInstallReadAuthority? = null
            var binding: FaroV5RealHistoryActivityHostBinding? = null
            var mounted = false
            return try {
                probe = FaroV5AndroidSandboxPrincipal(
                    expectedApplicationId = application.packageName,
                    pinned = pinned,
                    activePointer = pointer,
                    expectedHostEpoch = epoch,
                    hostEpochOrNull = { if (available()) epoch else null },
                    facts = AndroidPlatformSandboxFactsReader(application),
                )
                access = FaroV5LocalInstallReadAuthority(
                    sandbox = probe,
                    activePointer = pointer,
                    hostReady = hostReady,
                    foregroundReady = foreground,
                )
                val principal = access.technicalPrincipalOrNull()
                if (principal == null || !hostReady() ||
                    !access.grantAfterTrustedForegroundReadAction(
                        setOf(FaroV5LocalReadDomain.REALITY_RECEIPT,
                              FaroV5LocalReadDomain.WORKSPACE_MESSAGE)
                    )
                ) null else {
                    binding = FaroV5RealHistoryActivityHostBinding(
                        generationId = graph.generationId,
                        pinned = pinned,
                        activePointer = pointer,
                        reality = graph.reality,
                        workspace = workspace,
                        principalId = principal,
                        expectedHostEpoch = epoch,
                        hostEpochOrNull = { if (available()) epoch else null },
                        hostReady = hostReady,
                        readPolicy = access.historyReadPolicy(),
                        invalidations = access.invalidations,
                    )
                    if (!hostReady()) null else {
                        historyAuthority = access
                        historyBinding = binding
                        mounted = true
                        binding
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                if (!mounted) {
                    binding?.close()
                    access?.close()
                    probe?.close()
                }
            }
        }


        /** Only bookmark-specific admission may accept the isolated ProductFirst host.
         * Never extend the generic V2Core DEV package policy. */
        private fun bookmarkHostAllowed(application: Application): Boolean =
            FaroV5V2CoreDevPackagePolicy.accepts(application.packageName) ||
                (application.packageName == "ar.com.faro.alpha.productfirstdev" && previewOwnerCurrent())

        /** Explicit native Guardados click while the exact host is foreground. */
        @Synchronized
        internal fun openBookmarksAfterTrustedForegroundRequest(
            application: Application,
            foreground: () -> Boolean,
        ): FaroV5BookmarkReadHostBinding? {
            if (!available() || bookmarkBinding != null ||
                !bookmarkHostAllowed(application) ||
                !runCatching { foreground() && pointer.read() == openingPointer }.getOrDefault(false)
            ) return null
            val workspace = graph.workspace ?: return null
            val epoch = UUID.randomUUID().toString()
            val hostReady: () -> Boolean = {
                available() && bookmarkHostAllowed(application) && runCatching {
                    foreground() && pointer.read() == openingPointer
                }.getOrDefault(false)
            }
            var probe: FaroV5AndroidSandboxPrincipal? = null
            var access: FaroV5LocalInstallReadAuthority? = null
            var binding: FaroV5BookmarkReadHostBinding? = null
            var mounted = false
            return try {
                probe = FaroV5AndroidSandboxPrincipal(
                    expectedApplicationId = application.packageName,
                    pinned = openingPointer, activePointer = pointer,
                    expectedHostEpoch = epoch,
                    hostEpochOrNull = { if (available()) epoch else null },
                    facts = AndroidPlatformSandboxFactsReader(application),
                )
                access = FaroV5LocalInstallReadAuthority(
                    sandbox = probe, activePointer = pointer,
                    hostReady = hostReady, foregroundReady = foreground,
                )
                val principal = access.technicalPrincipalOrNull()
                if (principal == null || !hostReady() ||
                    !access.grantAfterTrustedForegroundReadAction(setOf(
                        FaroV5LocalReadDomain.BOOKMARK_METADATA,
                        FaroV5LocalReadDomain.WORKSPACE_MESSAGE,
                    ))
                ) null else {
                    binding = FaroV5BookmarkReadHostBinding(
                        pinned = openingPointer, activePointer = pointer,
                        workspace = workspace, auxiliary = graph.auxiliary,
                        principalId = principal, expectedHostEpoch = epoch,
                        hostEpochOrNull = { if (available()) epoch else null },
                        hostReady = hostReady, readAuthority = access,
                    )
                    if (!hostReady()) null else {
                        bookmarkEpoch = epoch
                        bookmarkAuthority = access
                        bookmarkBinding = binding
                        mounted = true
                        binding
                    }
                }
            } catch (_: Exception) { null }
            finally {
                if (!mounted) {
                    binding?.close()
                    access?.close()
                    probe?.close()
                }
            }
        }

        /** Existing page grants only, requested by the ACTIVE row's explicit button. */
        internal fun bookmarkSourceAfterTrustedForegroundRequest(
            application: Application, reader: FaroV5BookmarkReadHostBinding,
            foreground: () -> Boolean,
        ): FaroV5BookmarkSourceNavigationBinding? {
            bookmarkSource?.close(); bookmarkSource = null
            val access = bookmarkAuthority ?: return null
            val epoch = bookmarkEpoch ?: return null
            val principal = access.technicalPrincipalOrNull() ?: return null
            val workspace = graph.workspace ?: return null
            if (!bookmarkHostAllowed(application) || bookmarkBinding !== reader) return null
            val ready = { available() && bookmarkHostAllowed(application) && bookmarkBinding === reader && bookmarkEpoch == epoch &&
                foreground() && pointer.read() == openingPointer }
            if (!ready()) return null
            return FaroV5BookmarkSourceNavigationBinding(openingPointer, pointer, workspace, graph.auxiliary,
                reader, access, principal, ready, selectionPort, workspaceReadPort, timelineReadPort)
                .also { bookmarkSource = it }
        }

        /** Fresh explicit folder/lifecycle action. Preview receives read grants only. */
        internal fun openBookmarkFolderActionsAfterTrustedForegroundRequest(
            application: Application, foreground: () -> Boolean,
        ): FaroV5BookmarkFolderActionBinding? {
            revokeBookmarkFolderActionsOnPause()
            if (!bookmarkHostAllowed(application) || !available() || !foreground() ||
                pointer.read() != openingPointer) return null
            val workspace = graph.workspace ?: return null
            val epoch = UUID.randomUUID().toString()
            val ready = { available() && bookmarkHostAllowed(application) && foreground() && pointer.read() == openingPointer }
            val probe = FaroV5AndroidSandboxPrincipal(application.packageName, openingPointer, pointer,
                epoch, { if (available()) epoch else null }, AndroidPlatformSandboxFactsReader(application))
            val reads = FaroV5LocalInstallReadAuthority(probe, pointer, ready, foreground)
            val mutations = FaroV5LocalInstallBookmarkMutationAuthority(probe, pointer, ready, foreground)
            val principal = reads.technicalPrincipalOrNull()
            if (principal == null || mutations.technicalPrincipalOrNull() != principal ||
                !reads.grantAfterTrustedForegroundReadAction(setOf(FaroV5LocalReadDomain.BOOKMARK_METADATA,
                    FaroV5LocalReadDomain.WORKSPACE_MESSAGE))) {
                reads.close(); mutations.close(); probe.close(); return null
            }
            val binding = FaroV5BookmarkFolderActionBinding(openingPointer, pointer, workspace,
                graph.auxiliary, principal, epoch, { if (available()) epoch else null }, ready, reads, mutations)
            synchronized(this) {
                if (!ready()) { binding.close(); probe.close(); return null }
                bookmarkFolders = binding; bookmarkFoldersProbe = probe
            }
            return binding
        }

        @Synchronized internal fun revokeBookmarkFolderActionsOnPause() {
            bookmarkFolders?.close(); bookmarkFolders = null
            bookmarkFoldersProbe?.close(); bookmarkFoldersProbe = null
        }

        /** Explicit per-message action only. Constructing this adapter grants nothing. */
        internal fun bookmarkChatActions(application: Application, foreground: () -> Boolean): ar.com.faro.v5.surface.FaroV5BookmarkChatActions =
            object : ar.com.faro.v5.surface.FaroV5BookmarkChatActions {
                override suspend fun prepare(conversationId: ConversationId, messageId: ConversationMessageId,
                    action: ar.com.faro.v5.surface.FaroV5BookmarkChatAction): ar.com.faro.v5.surface.FaroV5BookmarkChatReview? {
                    revokeBookmarkReviewOnPause()
                    if (!bookmarkHostAllowed(application) || !available() || !foreground() ||
                        pointer.read() != openingPointer) return null
                    val workspace = graph.workspace ?: return null
                    val epoch = UUID.randomUUID().toString()
                    val ready = { available() && bookmarkHostAllowed(application) && foreground() && pointer.read() == openingPointer }
                    val probe = FaroV5AndroidSandboxPrincipal(application.packageName, openingPointer, pointer,
                        epoch, { if (available()) epoch else null }, AndroidPlatformSandboxFactsReader(application))
                    val reads = FaroV5LocalInstallReadAuthority(probe, pointer, ready, foreground)
                    val mutations = FaroV5LocalInstallBookmarkMutationAuthority(probe, pointer, ready, foreground)
                    val principal = reads.technicalPrincipalOrNull()
                    if (principal == null || mutations.technicalPrincipalOrNull() != principal ||
                        !reads.grantAfterTrustedForegroundReadAction(setOf(FaroV5LocalReadDomain.BOOKMARK_METADATA,
                            FaroV5LocalReadDomain.WORKSPACE_MESSAGE))) {
                        reads.close(); mutations.close(); probe.close(); return null
                    }
                    val binding = FaroV5BookmarkReviewPreparationBinding(openingPointer, pointer, workspace,
                        graph.auxiliary, principal, epoch, { if (available()) epoch else null }, ready, reads, mutations)
                    synchronized(this@Session) {
                        if (!ready()) { binding.close(); probe.close(); return null }
                        bookmarkReview = binding; bookmarkReviewProbe = probe
                    }
                    return binding.prepare(conversationId, messageId, action)
                }
                override fun isCurrent(review: ar.com.faro.v5.surface.FaroV5BookmarkChatReview) =
                    bookmarkReview?.isCurrent(review) == true
                override suspend fun confirm(review: ar.com.faro.v5.surface.FaroV5BookmarkChatReview) =
                    bookmarkReview?.confirm(review) ?: "Guardados no disponible"
                override fun cancel(review: ar.com.faro.v5.surface.FaroV5BookmarkChatReview) { bookmarkReview?.cancel(review) }
            }

        @Synchronized
        internal fun revokeBookmarkReviewOnPause() {
            bookmarkReview?.close(); bookmarkReview = null
            bookmarkReviewProbe?.close(); bookmarkReviewProbe = null
        }

        @Synchronized
        internal fun isBookmarkReadCurrent(
            binding: FaroV5BookmarkReadHostBinding,
            page: FaroV5BookmarkHostPage,
            foreground: () -> Boolean,
        ): Boolean = available() && bookmarkBinding === binding &&
            runCatching { foreground() && pointer.read() == openingPointer }.getOrDefault(false) &&
            binding.isPageCurrent(page)

        @Synchronized
        internal fun revokeBookmarkReadingIfCurrent(binding: FaroV5BookmarkReadHostBinding) {
            if (bookmarkBinding === binding) revokeBookmarkReadingOnPause()
        }

        @Synchronized
        internal fun revokeBookmarkReadingOnPause() {
            bookmarkSource?.close(); bookmarkSource = null
            bookmarkEpoch = null
            revokeBookmarkFolderActionsOnPause()
            bookmarkBinding?.close()
            bookmarkBinding = null
            bookmarkAuthority?.close()
            bookmarkAuthority = null
        }

        /** Strictly DEV-only; called solely by the Pendientes native button. */
        @Synchronized
        internal fun openPendingAfterTrustedForegroundRequest(
            application: Application,
            foreground: () -> Boolean,
        ): FaroV5N031ThreeOwnerDueHostBinding? {
            if (!available() || pendingBinding != null ||
                !FaroV5V2CoreDevPackagePolicy.accepts(application.packageName) ||
                !runCatching { foreground() }.getOrDefault(false)
            ) return null
            val pinned = runCatching { pointer.read() }.getOrNull() ?: return null
            if (pinned != openingPointer || pinned.generationId.value != graph.generationId) return null
            val epoch = UUID.randomUUID().toString()
            val hostReady: () -> Boolean = {
                available() && runCatching {
                    foreground() && pointer.read() == pinned
                }.getOrDefault(false)
            }
            var probe: FaroV5AndroidSandboxPrincipal? = null
            var access: FaroV5LocalInstallReadAuthority? = null
            var binding: FaroV5N031ThreeOwnerDueHostBinding? = null
            var mounted = false
            return try {
                probe = FaroV5AndroidSandboxPrincipal(
                    expectedApplicationId = application.packageName,
                    pinned = pinned,
                    activePointer = pointer,
                    expectedHostEpoch = epoch,
                    hostEpochOrNull = { if (available()) epoch else null },
                    facts = AndroidPlatformSandboxFactsReader(application),
                )
                access = FaroV5LocalInstallReadAuthority(
                    sandbox = probe,
                    activePointer = pointer,
                    hostReady = hostReady,
                    foregroundReady = foreground,
                )
                val principal = access.technicalPrincipalOrNull()
                if (principal == null || !hostReady() ||
                    !access.grantAfterTrustedForegroundReadAction(
                        setOf(
                            FaroV5LocalReadDomain.MATTER_DUE,
                            FaroV5LocalReadDomain.REMINDER_OCCURRENCE,
                            FaroV5LocalReadDomain.MONTHLY_PLAN_ITEM,
                        )
                    )
                ) null else {
                    // Existing DEV Reality7 fails CLOSED inside the REALITY8 reader.
                    // Never migrate ACTIVE data to render a screen.
                    binding = FaroV5N031ThreeOwnerDueHostBinding(
                        generationId = graph.generationId,
                        pinned = pinned,
                        activePointer = pointer,
                        reality = graph.reality,
                        principalId = principal,
                        expectedHostEpoch = epoch,
                        hostEpochOrNull = { if (available()) epoch else null },
                        hostReady = hostReady,
                        readAuthority = access,
                    )
                    if (!hostReady()) null else {
                        pendingAuthority = access
                        pendingBinding = binding
                        mounted = true
                        binding
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                if (!mounted) {
                    binding?.close()
                    access?.close()
                    probe?.close()
                }
            }
        }

        /** Final UI publish must revalidate three grants after async SQL. */
        @Synchronized
        internal fun isPendingReadCurrent(
            binding: FaroV5N031ThreeOwnerDueHostBinding,
            foreground: () -> Boolean,
        ): Boolean {
            if (!available() || pendingBinding !== binding ||
                !runCatching { foreground() }.getOrDefault(false)
            ) return false
            val access = pendingAuthority ?: return false
            val principal = access.technicalPrincipalOrNull() ?: return false
            val pinned = runCatching { pointer.read() }.getOrNull() ?: return false
            return listOf(
                FaroV5LocalReadDomain.MATTER_DUE,
                FaroV5LocalReadDomain.REMINDER_OCCURRENCE,
                FaroV5LocalReadDomain.MONTHLY_PLAN_ITEM,
            ).all { access.epochOrNull(principal, it, pinned) != null }
        }

        @Synchronized
        internal fun revokePendingReadingOnPause() {
            pendingBinding?.close()
            pendingBinding = null
            pendingAuthority?.close()
            pendingAuthority = null
        }

        /** Backgrounding revokes all four DEV Search owners, not only the UI.
         * A future onResume cannot restore these grants: an explicit native
         * user action must open a new verified host session.
         */
        @Synchronized
        internal fun revokeSearchReadingOnPause() {
            searchAccesses.forEach { it.close() }
        }

        /** A paused or changed host cannot reuse a previous user request. */
        @Synchronized
        internal fun revokeActivityReadingOnPause() {
            historyBinding?.close()
            historyBinding = null
            historyAuthority?.close()
            historyAuthority = null
        }


        @Volatile private var w01FinanceBorrow: S4W01D1B1BActiveFinanceBorrow? = null

        /**
         * D1B1B: borrow the SAME ACTIVE Finance owner of this Session.
         * The only trusted caller is a W01 non-exported RESUMED Activity reached
         * via an in-process, one-shot launcher handoff. Opens no second graph.
         */
        @Synchronized
        internal fun borrowW01ActiveFinanceRead(
            application: Application,
            foreground: () -> Boolean,
        ): S4W01D1B1BActiveFinanceBorrow? {
            if (application.packageName != S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID ||
                application.applicationInfo.uid <= 0 || !available() ||
                w01FinanceBorrow != null || !runCatching { foreground() }.getOrDefault(false) ||
                !runCatching { pointer.read() == openingPointer }.getOrDefault(false) ||
                graph.generationId != openingPointer.generationId.value
            ) return null
            val epoch = UUID.randomUUID().toString()
            val acl = UUID.randomUUID().toString()
            val leaseAlive = AtomicBoolean(true)
            val ownerReady = {
                leaseAlive.get() && available() &&
                    runCatching { pointer.read() == openingPointer }.getOrDefault(false)
            }
            val probe = FaroV5AndroidSandboxPrincipal(
                expectedApplicationId = S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID,
                pinned = openingPointer,
                activePointer = pointer,
                expectedHostEpoch = epoch,
                hostEpochOrNull = { if (ownerReady()) epoch else null },
                facts = AndroidPlatformSandboxFactsReader(application),
            )
            val reader = runCatching {
                S4W01D1B1AActiveFinanceSnapshotRead(
                    pinned = openingPointer,
                    pointer = pointer,
                    expectedApplicationUid = application.applicationInfo.uid,
                    expectedHostEpoch = epoch,
                    hostEpochOrNull = { if (ownerReady()) epoch else null },
                    ownerReady = ownerReady,
                    foregroundReady = foreground,
                    sessionAclEpochOrNull = {
                        if (ownerReady() && runCatching { foreground() }.getOrDefault(false)) acl else null
                    },
                    sandboxEvidenceOrNull = { probe.currentEvidenceOrNull() },
                    owner = FinanceSnapshotReadApi { graph.reality.financePersistence.read() },
                )
            }.getOrNull()
            if (reader == null) {
                probe.close()
                return null
            }
            var loan: S4W01D1B1BActiveFinanceBorrow? = null
            loan = S4W01D1B1BActiveFinanceBorrow(reader, probe, leaseAlive) {
                synchronized(this@Session) {
                    if (w01FinanceBorrow === loan) w01FinanceBorrow = null
                }
            }
            if (!ownerReady() || !runCatching { foreground() }.getOrDefault(false)) {
                loan.close()
                return null
            }
            w01FinanceBorrow = loan
            return loan
        }

        internal fun mountW03OwnerActions(
            application: Application,
            foreground: () -> Boolean,
        ): S4W03OwnerSessionActions? = runCatching {
            if (!auxiliary4Selected || application.packageName != W03_MATTERS_DEV_ID || !foreground()) {
                return@runCatching null
            }
            val workspace = graph.workspace ?: return@runCatching null
            val epoch = UUID.randomUUID().toString()
            val ownerCurrent = { available() && pointer.read() == openingPointer }
            if (!ownerCurrent()) return@runCatching null
            val probe = FaroV5AndroidSandboxPrincipal(
                W03_MATTERS_DEV_ID, openingPointer, pointer, epoch,
                { if (ownerCurrent()) epoch else null }, AndroidPlatformSandboxFactsReader(application),
            )
            val evidence = probe.currentEvidenceOrNull()
            if (evidence == null || !foreground()) {
                probe.close()
                return@runCatching null
            }
            S4W03OwnerSessionActions(
                openingPointer, pointer, workspace, graph.reality, graph.auxiliary, gate,
                evidence.sessionNonce, epoch, { ownerCurrent() && probe.currentEvidenceOrNull() != null },
                foreground, probe::close,
            )
        }.getOrNull()

        internal fun mountW02ObjectiveActions(
            application: Application,
            foreground: () -> Boolean,
        ): S4W02ObjectiveSessionActions? = runCatching {
            if (application.packageName != W02_OBJECTIVES_DEV_ID || !foreground()) return@runCatching null
            val workspace = graph.workspace ?: return@runCatching null
            val epoch = UUID.randomUUID().toString()
            val ownerCurrent = { available() && pointer.read() == openingPointer }
            if (!ownerCurrent()) return@runCatching null
            val probe = FaroV5AndroidSandboxPrincipal(
                W02_OBJECTIVES_DEV_ID, openingPointer, pointer, epoch,
                { if (ownerCurrent()) epoch else null }, AndroidPlatformSandboxFactsReader(application),
            )
            val evidence = probe.currentEvidenceOrNull()
            if (evidence == null || !foreground()) {
                probe.close()
                return@runCatching null
            }
            S4W02ObjectiveSessionActions(
                openingPointer, pointer, workspace, graph.reality, gate, probe, ownerCurrent, foreground,
                epoch, evidence.sessionNonce,
            )
        }.getOrNull()

        @Synchronized
        /** Owner-native Radar uses the live W01 loan, never the Apply/Review binding. */
        internal fun mountW01RadarRead(
            application: Application,
            foreground: () -> Boolean,
        ): S4W09FinanceRadarRead? {
            val loan = w01FinanceBorrow ?: return null
            if (!financeOwnsGraph || application.packageName != S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID) return null
            val admitted = {
                runCatching {
                    w01FinanceBorrow === loan && available() && foreground() &&
                        pointer.read() == openingPointer && loan.isAdmittedForW01()
                }.getOrDefault(false)
            }
            return runCatching {
                if (!admitted()) return@runCatching null
                val source = graph.reality.w08ProjectionInActiveFinance9Dev(
                    openingPointer.generationId.value, openingPointer.sequence, admitted,
                )
                S4W09FinanceRadarRead(source, openingPointer, UUID.randomUUID().toString(), admitted)
            }.getOrNull()
        }

        internal fun mountW01FinanceActions(
            application: Application,
            foreground: () -> Boolean,
        ): S4W01F2FinanceSessionActions? {
            val loan = w01FinanceBorrow ?: return null
            if (!financeOwnsGraph || application.packageName != S4W01D1B1AActiveFinanceSnapshotRead.DEV_APPLICATION_ID) return null
            val workspace = graph.workspace ?: return null
            val epoch = UUID.randomUUID().toString()
            val admitted = {
                w01FinanceBorrow === loan && available() && foreground() &&
                    pointer.read() == openingPointer && loan.isAdmittedForW01()
            }
            return runCatching {
                if (!admitted()) return@runCatching null
                val identity = "${application.packageName}:${application.applicationInfo.uid}"
                val principal = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(identity.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
                S4W01F2FinanceSessionActions(openingPointer, pointer, workspace, graph.reality,
                    gate, principal, epoch, admitted)
            }.getOrNull()
        }

        internal var beforeRevocationForTest: (() -> Unit)? = null

        @Synchronized
        override fun close() {
            if (alive.compareAndSet(true, false)) {
                admission?.revoke()
                val failedRevocation = collectCoreDevRevocationFailure(
                    { beforeRevocationForTest.also { beforeRevocationForTest = null }?.invoke() },
                    { try { w01FinanceBorrow?.close() } finally { w01FinanceBorrow = null } },
                    { revokeAvisosReadingOnPause() },
                    { revokeActivityReadingOnPause() },
                    { revokePendingReadingOnPause() },
                    { revokeBookmarkReviewOnPause() },
                    { revokeBookmarkReadingOnPause() },
                    *searchAccesses.map { access -> { access.close() } }.toTypedArray(),
                    { pointer.removeChangeListener(pointerObserver) },
                    { assistantPorts?.close() },
                )
                if (failedRevocation != null) throw quarantineSessionClose(failedRevocation)
                if (!financeOwnsGraph) gate.withQuiescedMaterialWrites {
                    try {
                        graph.closeVerifiedDev()
                    } catch (closing: Throwable) {
                        throw quarantineSessionClose(closing)
                    }
                }
                financeRuntime?.close()
                // Release ONLY after verified closing of every store in the session.
                coreRootLease?.close()
                admission?.close()
            }
        }

        private fun quarantineSessionClose(failure: Throwable): StoreCloseUnverified {
            val terminal = if (failure is StoreCloseUnverified) failure else StoreCloseUnverified(failure, graph)
            try {
                val core = coreRootLease as? FaroV5CoreDevRootLease
                if (core != null) core.quarantineAfterUnverifiedClose(terminal)
                else checkNotNull(financeRuntime).quarantineExternalGraphCloseDev(terminal)
            } catch (quarantine: Throwable) {
                if (quarantine !== terminal) terminal.addSuppressed(quarantine)
            }
            return terminal
        }
    }
}

/** Fail closed but still attempt independent revocations; do not take the material gate here. */
internal fun collectCoreDevRevocationFailure(vararg tasks: () -> Unit): Throwable? {
    var primary: Throwable? = null
    var interrupted = false
    for (task in tasks) {
        try {
            task()
        } catch (failure: Throwable) {
            if (failure is InterruptedException) interrupted = true
            val previous = primary
            if (previous == null) primary = failure
            else if (previous !== failure) previous.addSuppressed(failure)
        }
    }
    if (interrupted) Thread.currentThread().interrupt()
    return primary
}


/** One short-lived, read-only W01 loan. It never owns or closes the graph. */
/** Typed reader with session admission; does not own the underlying loan or store. */
internal class S4W09FinanceRadarRead(
    val source: ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort,
    val pin: ActiveGenerationPointer,
    private val epoch: String,
    private val admitted: () -> Boolean,
) {
    fun stamp(): String? = epoch.takeIf { admitted() }
}

internal class S4W01D1B1BActiveFinanceBorrow(
    private val reader: S4W01D1B1AActiveFinanceSnapshotRead,
    private val probe: FaroV5AndroidSandboxPrincipal,
    private val alive: AtomicBoolean,
    private val onClose: () -> Unit,
) : AutoCloseable {
    fun isAdmittedForW01(): Boolean =
        alive.get() && !reader.isClosed() && probe.currentEvidenceOrNull() != null

    fun observedForDevOnly(): S4W01D1B1AActiveFinanceObservation? {
        if (!alive.get()) return null
        val observation = reader.observedForDevOnly()
        return observation?.takeIf { alive.get() && !reader.isClosed() }
    }

    override fun close() {
        if (alive.compareAndSet(true, false)) {
            reader.close()
            probe.close()
            onClose()
        }
    }
}

/**
 * Normal V2 Core DEV five-store session lease. It has no pointer, journal,
 * Apply or SQL16 authority. Unlike the Finance9 cutover runtime it cannot
 * interpret/consume finance tickets. Both use the ONE cooperative root lock.
 * Not available to shipping production variants.
 */
/**
 * The Core DEV host now uses exactly the same cooperatively registered root owner as Finance9.
 * No independent channel, FileLock or alias registration is permitted.
 */
private class FaroV5CoreDevRootLease private constructor(
    private val registered: FileDevRootLease,
) : AutoCloseable {
    fun assertLive() {
        registered.requireLiveForMaterialAdmission()
    }

    fun quarantineAfterUnverifiedClose(failure: Throwable) {
        registered.quarantineAfterUnverifiedClose(failure)
    }

    override fun close() {
        registered.close()
    }

    companion object {
        fun acquire(root: Path, gate: SingleProcessMaterialWriteGate): FaroV5CoreDevRootLease =
            FaroV5CoreDevRootLease(FileDevRootLease.acquire(root, gate)).also { it.assertLive() }
    }
}
