package ar.com.faro.v5.generation

import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.ExistingGenerationFormatReader
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFormat
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaterialWriteQuiescencePort
import ar.com.faro.v5.maintenance.RestoreArchiveIdentityPort
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.store.auxiliary.AuxiliaryReceiptBackupSnapshot
import ar.com.faro.v5.store.reality.RealityFbs2BackupSnapshot
import ar.com.faro.v5.store.reality.RealityPlanningBackupSnapshot
import java.nio.file.Path

enum class FiveStoreStagedRestoreBlock {
    TARGET_NOT_QUARANTINED,
    WRITE_PAUSE_UNAVAILABLE,
    INVALID_ARCHIVE,
    SOURCE_TARGET_IDENTITY_CONFLICT,
    STAGED_RESTORE_FAILED,
    ARCHIVE_IDENTITY_CONFLICT,
    /** A valid FBS2 v2 G4 section cannot be dropped by this legacy restore. */
    UNSUPPORTED_G4_ARCHIVE,
    /** v3 Planning has no schema8 durable restore port: never drop its section. */
    UNSUPPORTED_PLANNING_ARCHIVE,
    /** M0C1: never drop a Finance9 v4 section on a legacy restore. */
    UNSUPPORTED_FINANCE9_ARCHIVE,
}

sealed interface FiveStoreStagedRestoreResult {
    /** Staged data only: NOT a journal validation, active pointer or replay fence. */
    data class StagedVerified(val targetGenerationId: String) : FiveStoreStagedRestoreResult

    data class Blocked(
        val reason: FiveStoreStagedRestoreBlock,
        val archiveFailure: FiveStorePortableBackupOpenFailure? = null,
    ) : FiveStoreStagedRestoreResult
}

enum class FiveStoreStagedRestoreSection {
    REALITY, COMMERCIAL_EVIDENCE, WEB_EVIDENCE, AUXILIARY, WORKSPACE,
}

/**
 * Quarantined FBS2/FAROBAK2 restore ONLY into a pre-existing, initialized and
 * version-marked V2 stage. NEVER opens or changes the active pointer.
 *
 * This helper is deliberately NOT bound to CompositionRoot, export, or recovery.
 * The supplied quiescence MUST cover writes to all five stores and generation
 * activation; that real host binding remains an uncertified S2.A6 blocker.
 * A crash may leave an INCOMPLETE staged target: no automatic activation,
 * deletion, adoption, or fallback to V1 is permitted.
 *
 * A graph with prepared-plan records must have the trusted canonical plan
 * verifier injected through openValidatedV2WithPlanVerifier. Deny-all remains
 * the default; Workspace refuses any unverifiable plan on restore.
 */
class FaroV5FiveStoreStagedRestore(
    private val storageRoot: Path,
    private val target: StagedStorageGeneration,
    private val graph: FaroV5GenerationStoreGraph,
    private val quiescence: MaterialWriteQuiescencePort,
    private val afterSection: (FiveStoreStagedRestoreSection) -> Unit = {},
    private val archiveIdentity: RestoreArchiveIdentityPort,
) {
    fun restoreAuthenticated(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(operationId, encryptedArchive, passphrase, allowG4StageOnly = false)

    /**
     * Deliberately module-internal: isolated staged-restore tests only.
     * This is NOT wired to Android host, public restore or external G4 export.
     * The public method above retains the UNSUPPORTED_G4_ARCHIVE fence.
     */
    internal fun restoreAuthenticatedG4StageOnly(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(operationId, encryptedArchive, passphrase, allowG4StageOnly = true)

    /** Private, isolated schema8 stage-only replay; NEVER bound to public host. */
    internal fun restoreAuthenticatedPlanningStageOnly(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(
            operationId, encryptedArchive, passphrase,
            allowG4StageOnly = true, allowPlanningStageOnly = true,
        )

    /**
     * INTERNAL Finance9 base replay. Restores only the legacy Reality/G4/Planning
     * and remaining four stores; Finance9 is restored AFTER this graph closes by
     * the separately authenticated, sealed SQL9 port. Never a public entrypoint.
     */
    internal fun restoreAuthenticatedFinance9BaseStageOnly(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(
            operationId, encryptedArchive, passphrase,
            allowG4StageOnly = true, allowPlanningStageOnly = true,
            allowFinance9BaseStageOnly = true,
        )

    internal fun restoreAuthenticatedAuxiliary4StageOnly(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
        expectedActive: ActiveGenerationPointer,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(
            operationId, encryptedArchive, passphrase,
            allowG4StageOnly = true, allowPlanningStageOnly = true,
            allowFinance9BaseStageOnly = true, auxiliary4Origin = expectedActive,
        )

    /** Accept only the typed result of opening an authenticated FBS2v6 envelope. */
    internal fun restoreVerifiedHousehold10BaseStageOnly(
        operationId: MaintenanceOperationId,
        archive: AuthenticatedHousehold10RestoreArchive,
        expectedActive: ActiveGenerationPointer,
        verifiedArchiveClose: Boolean = false,
    ): FiveStoreStagedRestoreResult =
        restoreAuthenticatedImpl(
            operationId, archive.copyEncryptedBytes(), CharArray(0),
            allowG4StageOnly = true, allowPlanningStageOnly = true,
            allowFinance9BaseStageOnly = true, auxiliary4Origin = expectedActive,
            householdArchive = archive, verifiedArchiveClose = verifiedArchiveClose,
        )

    /** Replay only the already-authenticated five-store base from v8 or v9.
     * Pin the original ciphertext. H10, H11R and purchases have their own replay.
     * Existing public legacy/v6/v7 entrypoints remain unchanged.
     */
    internal fun restoreVerifiedHousehold11BaseStageOnly(
        operationId: MaintenanceOperationId,
        archive: AuthenticatedHouseholdReceiptBaseArchive,
        expectedActive: ActiveGenerationPointer,
        verifiedArchiveClose: Boolean = false,
    ): FiveStoreStagedRestoreResult = restoreAuthenticatedImpl(
        operationId, archive.copyEncryptedBytes(), CharArray(0),
        allowG4StageOnly = true, allowPlanningStageOnly = true,
        allowFinance9BaseStageOnly = true, auxiliary4Origin = expectedActive,
        household11Archive = archive, verifiedArchiveClose = verifiedArchiveClose,
    )

    private fun restoreAuthenticatedImpl(
        operationId: MaintenanceOperationId,
        encryptedArchive: ByteArray,
        passphrase: CharArray,
        allowG4StageOnly: Boolean,
        allowPlanningStageOnly: Boolean = false,
        allowFinance9BaseStageOnly: Boolean = false,
        auxiliary4Origin: ActiveGenerationPointer? = null,
        householdArchive: AuthenticatedHousehold10RestoreArchive? = null,
        household11Archive: AuthenticatedHouseholdReceiptBaseArchive? = null,
        verifiedArchiveClose: Boolean = false,
    ): FiveStoreStagedRestoreResult {
        return try {
            quiescence.withMaterialWritesQuiesced(operationId) {
                try {
                    requireStagedNonActiveTarget(auxiliary4Origin)
                } catch (failure: Exception) {
                    if (verifiedArchiveClose) failure.terminalUnverifiedDevClose()?.let { throw it }
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.TARGET_NOT_QUARANTINED,
                    )
                }
                val (backup, receiptBackup) = try {
                    val crypto = FaroV5FiveStorePortableBackupCrypto()
                    if (household11Archive != null) {
                        checkNotNull(auxiliary4Origin)
                        val snapshot = household11Archive.snapshot.base.base
                        snapshot.base to AuxiliaryReceiptBackupSnapshot(
                            snapshot.base.fourStore.auxiliary, snapshot.receipts,
                        )
                    } else if (householdArchive != null) {
                        checkNotNull(auxiliary4Origin)
                        val snapshot = householdArchive.snapshot.base
                        snapshot.base to AuxiliaryReceiptBackupSnapshot(
                            snapshot.base.fourStore.auxiliary, snapshot.receipts,
                        )
                    } else if (auxiliary4Origin == null) {
                        when (val opened = crypto.open(encryptedArchive, passphrase)) {
                            is FiveStorePortableBackupOpenResult.Opened -> opened.backupSet to null
                            is FiveStorePortableBackupOpenResult.Rejected ->
                                return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                                    FiveStoreStagedRestoreBlock.INVALID_ARCHIVE, opened.reason,
                                )
                        }
                    } else {
                        when (val opened = crypto.openWithReceipts(encryptedArchive, passphrase)) {
                            is FiveStoreAuthenticatedPayload.Opened -> {
                                val snapshot = opened.payload
                                snapshot.base to AuxiliaryReceiptBackupSnapshot(
                                    snapshot.base.fourStore.auxiliary, snapshot.receipts,
                                )
                            }
                            is FiveStoreAuthenticatedPayload.Rejected ->
                                return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                                    FiveStoreStagedRestoreBlock.INVALID_ARCHIVE, opened.reason,
                                )
                        }
                    }
                } catch (failure: Exception) {
                    if (verifiedArchiveClose) failure.terminalUnverifiedDevClose()?.let { throw it }
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.INVALID_ARCHIVE,
                    )
                }
                // M0C1: no legacy restore may accept v4 before archive pin or writes.
                // Public/legacy entrypoints still reject v4 before archive pin.
                // Only the internal full-archive orchestrator may restore its
                // five legacy sections while Finance9 remains sealed for phase 2.
                val realitySchema = graph.reality.maintenance.inspect().schemaVersion
                if ((backup.finance9 != null && !allowFinance9BaseStageOnly) ||
                    (allowFinance9BaseStageOnly && (
                        backup.finance9 == null || backup.g4Domains == null ||
                            backup.planningDomains == null || realitySchema != 9))
                ) {
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.UNSUPPORTED_FINANCE9_ARCHIVE,
                    )
                }
                // FBS2 v2 can carry G4 Objective/Matter data. This legacy staged
                // restore only knows the old Reality four-store segment, so accepting
                // the new section would silently lose canonical owner data.
                // Reject BEFORE archive pinning, SQLite writes or any UI state change.
                // FBS2 v3 Planning MUST NOT reach archive pin, Reality or Workspace.
                // This also applies to the internal G4-stage-only entrypoint.
                val realityStage8 = realitySchema == 8 ||
                    (allowFinance9BaseStageOnly && realitySchema == 9)
                // Never silently drop a v3 section, and never interpret v1/v2
                // as a certified empty Planning owner of a schema8 target.
                if ((backup.planningDomains != null && !allowPlanningStageOnly) ||
                    (realityStage8 && !allowPlanningStageOnly) ||
                    (allowPlanningStageOnly && (
                        !realityStage8 || backup.planningDomains == null ||
                            backup.g4Domains == null))
                ) {
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.UNSUPPORTED_PLANNING_ARCHIVE,
                    )
                }
                if (backup.g4Domains != null && !allowG4StageOnly) {
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.UNSUPPORTED_G4_ARCHIVE,
                    )
                }
                if (backup.fourStore.manifest.sourceGenerationId == target.descriptor.generationId) {
                    return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.SOURCE_TARGET_IDENTITY_CONFLICT,
                    )
                }
                try {
                    // Pin the EXACT authenticated archive under the same held lease
                    // before the first of five store writes. An interrupted retry
                    // cannot substitute another authenticated backup or target.
                    try {
                        archiveIdentity.pinOrVerify(
                            operationId, target.descriptor.generationId, encryptedArchive,
                        )
                    } catch (failure: Exception) {
                        if (verifiedArchiveClose) failure.terminalUnverifiedDevClose()?.let { throw it }
                        return@withMaterialWritesQuiesced FiveStoreStagedRestoreResult.Blocked(
                            FiveStoreStagedRestoreBlock.ARCHIVE_IDENTITY_CONFLICT,
                        )
                    }
                    // All semantic bytes are authenticated/decoded before the
                    // first store changes. Each store refuses nonfresh targets,
                    // except exact idempotent replays of its prior restore.
                    requireAuxiliary4Origin(auxiliary4Origin)
                    val expectedG4 = backup.g4Domains
                    if (expectedG4 == null) {
                        graph.reality.backup.restoreOrVerify(backup.fourStore.reality)
                    } else {
                        // Stage-only paired replay. The FBS1 legacy port deliberately
                        // refuses ANY nonempty G4 owner, even for an exact retry.
                        // Preserve that guard: bypass it ONLY when the complete
                        // paired Reality snapshot already equals this archive.
                        val current = graph.reality.fbs2Backup.snapshot()
                        val expectedPlanning = backup.planningDomains?.let { planning ->
                            RealityPlanningBackupSnapshot(
                                planning.schemaVersion, planning.reminders, planning.monthlyPlan,
                            )
                        }
                        val expected = RealityFbs2BackupSnapshot(
                            legacy = backup.fourStore.reality, g4Domains = expectedG4,
                            planningDomains = expectedPlanning,
                        )
                        if (current != expected) {
                            val currentG4 = current.g4Domains
                            val g4Fresh = currentG4.objectives.objectives.isEmpty() &&
                                currentG4.matters.matters.isEmpty() &&
                                currentG4.objectives.revision == 0L &&
                                currentG4.matters.revision == 0L
                            check(g4Fresh || currentG4 == expectedG4) {
                                "foreign nonfresh G4 owner cannot be replaced"
                            }
                            // Local immutable snapshot avoids cross-module
                            // smart-cast instability on public nullable property.
                            val currentPlanning = current.planningDomains
                            check(currentPlanning == null ||
                                currentPlanning.isFresh ||
                                currentPlanning == expectedPlanning
                            ) { "foreign nonfresh Planning owner cannot be replaced" }
                            // Crash replay: legacy->G4->Planning; skip any already
                            // restored section and retain the old FBS1 no-G4 gate.
                            if (current.legacy != expected.legacy) {
                                check(g4Fresh &&
                                    (currentPlanning?.isFresh != false)
                                ) { "legacy Reality cannot overwrite restored owners" }
                                graph.reality.backup.restoreOrVerify(backup.fourStore.reality)
                            }
                            if (currentG4 != expectedG4) {
                                graph.reality.domainBackupRestore.restoreOrVerify(expectedG4)
                            }
                            if (expectedPlanning != null &&
                                currentPlanning != expectedPlanning
                            ) {
                                graph.reality.planningBackupRestore.restoreOrVerify(expectedPlanning)
                            }
                        }
                        check(graph.reality.fbs2Backup.snapshot() == expected) {
                            "paired G4 Reality restore differs from authenticated archive"
                        }
                    }
                    afterSection(FiveStoreStagedRestoreSection.REALITY)
                    graph.commercialEvidence.backup.restoreOrVerify(backup.fourStore.commercialEvidence)
                    afterSection(FiveStoreStagedRestoreSection.COMMERCIAL_EVIDENCE)
                    graph.webEvidence.backup.restoreOrVerify(backup.fourStore.webEvidence)
                    afterSection(FiveStoreStagedRestoreSection.WEB_EVIDENCE)
                    if (receiptBackup == null) {
                        graph.auxiliary.backup.restoreOrVerify(backup.fourStore.auxiliary)
                    } else {
                        graph.auxiliary.restoreOrVerifyStagedReceiptBackup(receiptBackup)
                    }
                    afterSection(FiveStoreStagedRestoreSection.AUXILIARY)
                    checkNotNull(graph.workspace).backup.restoreOrVerify(backup.workspace)
                    afterSection(FiveStoreStagedRestoreSection.WORKSPACE)

                    check(graph.verifyHealthy()) { "staged V2 graph not healthy after restore" }
                    val realityMatches = if (expectedG4 == null) {
                        graph.reality.backup.snapshot() == backup.fourStore.reality
                    } else {
                        graph.reality.fbs2Backup.snapshot() ==
                            RealityFbs2BackupSnapshot(
                                backup.fourStore.reality, expectedG4,
                                backup.planningDomains?.let {
                                    RealityPlanningBackupSnapshot(
                                        it.schemaVersion, it.reminders, it.monthlyPlan,
                                    )
                                },
                            )
                    }
                    val auxiliaryMatches = if (receiptBackup == null) {
                        graph.auxiliary.backup.snapshot() == backup.fourStore.auxiliary
                    } else {
                        graph.auxiliary.snapshotStagedReceiptBackup() == receiptBackup
                    }
                    check(realityMatches &&
                        graph.commercialEvidence.backup.snapshot() == backup.fourStore.commercialEvidence &&
                        graph.webEvidence.backup.snapshot() == backup.fourStore.webEvidence &&
                        auxiliaryMatches &&
                        graph.workspace!!.backup.snapshot() == backup.workspace
                    ) { "five-store restored snapshot differs from authenticated backup" }
                    requireStagedNonActiveTarget(auxiliary4Origin)
                    FiveStoreStagedRestoreResult.StagedVerified(target.descriptor.generationId.value)
                } catch (failure: Exception) {
                    if (verifiedArchiveClose) failure.terminalUnverifiedDevClose()?.let { throw it }
                    FiveStoreStagedRestoreResult.Blocked(
                        FiveStoreStagedRestoreBlock.STAGED_RESTORE_FAILED,
                    )
                }
            }
        } catch (failure: Exception) {
            if (verifiedArchiveClose) failure.terminalUnverifiedDevClose()?.let { throw it }
            // No store is deliberately written if admission itself fails.
            // Even after a partial staging fault the active pointer is untouched.
            FiveStoreStagedRestoreResult.Blocked(
                FiveStoreStagedRestoreBlock.WRITE_PAUSE_UNAVAILABLE,
            )
        }
    }

    private fun requireAuxiliary4Origin(origin: ActiveGenerationPointer?) {
        check(origin == null || FileActiveGenerationPointer(storageRoot).read() == origin) {
            "Auxiliary4 restore origin pointer changed"
        }
    }

    private fun requireStagedNonActiveTarget(auxiliary4Origin: ActiveGenerationPointer?) {
        requireAuxiliary4Origin(auxiliary4Origin)
        val canonical = FileStorageGenerationLayout(storageRoot)
            .requireStaged(target.descriptor.generationId)
        check(canonical.descriptor == target.descriptor &&
            canonical.directory.toAbsolutePath().normalize() ==
                target.directory.toAbsolutePath().normalize()
        ) { "staged V2 descriptor/directory identity mismatch" }
        check(ExistingGenerationFormatReader.requireAndRead(canonical) ==
            GenerationStoreFormat.WORKSPACE_V2
        ) { "target is not a marked V2 generation" }
        check(graph.generationId == target.descriptor.generationId.value &&
            graph.generationDirectory.toAbsolutePath().normalize() ==
                canonical.directory.toAbsolutePath().normalize() &&
            graph.workspace != null
        ) { "graph does not own all five target stores" }
        check(FileActiveGenerationPointer(storageRoot).read()?.generationId !=
            target.descriptor.generationId
        ) { "active generation must never be a restore target" }
        check(graph.verifyHealthy()) { "target staged graph is unhealthy" }
    }
}
