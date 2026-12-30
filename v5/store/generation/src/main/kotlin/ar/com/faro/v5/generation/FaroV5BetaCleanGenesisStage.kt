package ar.com.faro.v5.generation

import ar.com.faro.v5.evidence.CommercialEvidenceStore
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.*
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

/**
 * R3-A: construction only, under a caller-owned, fresh DEV root lease.
 * No active pointer, bootstrap enrollment, grant, host, recovery or production admission.
 * A failed root is never adopted or cleaned up by this factory.
 */
internal class FaroV5BetaCleanGenesisStage(
    private val afterClosedStep: (String, StagedStorageGeneration) -> Unit = { _, _ -> },
) {
    data class Result(
        val staged: StagedStorageGeneration,
        val operation: MaintenanceOperationId,
        val financeSourceFingerprint: String,
        val closedStageFingerprint: String,
        val finishedAtMillis: Long,
        val storeVersions: Map<String, Int>,
    )

    fun build(
        root: Path,
        gate: SingleProcessMaterialWriteGate,
        lease: FileDevRootLease,
        descriptor: StorageGenerationDescriptor,
        operation: MaintenanceOperationId,
        finishedAtMillis: Long,
    ): Result = lease.withBorrowed(root, gate) {
        // The original unprotected R3-A lane must never adopt a reserved beta/P2 root.
        Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(root)
        buildUnderCustody(root, descriptor, operation, finishedAtMillis,
            setOf("finance9-dev-root.lock"), lease::requireLive, lease::quarantineAfterUnverifiedClose)
    }

    /** Separate, authenticated DEV entry; no generic Boolean/callback grants admission. */
    fun buildAuthenticatedDev(custodian: FileBetaGenesisRootCustodian, finishedAtMillis: Long): Result =
        custodian.withFreshStageBuild { scope ->
            val request = scope.request
            buildUnderCustody(scope.root, request.descriptor, request.operation, finishedAtMillis,
                setOf("finance9-dev-root.lock", scope.protectedMarkerName), scope::requireLive,
                scope::quarantineAfterUnverifiedClose, prepareDirectories = { scope.prepareFreshAndroidDirectories(*it.toTypedArray()) },alphaFinanceV2=scope.alphaFinanceV2,alphaFinanceV3=scope.alphaFinanceV3,alphaFinanceV4=scope.alphaFinanceV4,alphaFinanceV5=scope.alphaFinanceV5)
        }

    /** The builder's physical member fence remains live until seal publication completes. */
    fun buildAndSealAuthenticatedDev(custodian: FileBetaGenesisRootCustodian, finishedAtMillis: Long): FileBetaGenesisRootCustodian.SealEvidence =
        custodian.withFreshStageBuild { scope ->
            val request = scope.request
            var evidence: FileBetaGenesisRootCustodian.SealEvidence? = null
            buildUnderCustody(scope.root, request.descriptor, request.operation, finishedAtMillis,
                setOf("finance9-dev-root.lock", scope.protectedMarkerName), scope::requireLive,
                scope::quarantineAfterUnverifiedClose, prepareDirectories = { scope.prepareFreshAndroidDirectories(*it.toTypedArray()) },alphaFinanceV2=scope.alphaFinanceV2,alphaFinanceV3=scope.alphaFinanceV3,alphaFinanceV4=scope.alphaFinanceV4,alphaFinanceV5=scope.alphaFinanceV5) { result, fence ->
                afterClosedStep("before-genesis-seal", result.staged)
                fence()
                evidence = scope.sealCompletedDev(result.financeSourceFingerprint, result.closedStageFingerprint,
                    result.finishedAtMillis, fence)
                afterClosedStep("after-genesis-seal", result.staged)
                fence()
            }
            checkNotNull(evidence)
        }

    private fun buildUnderCustody(
        root: Path,
        descriptor: StorageGenerationDescriptor,
        operation: MaintenanceOperationId,
        finishedAtMillis: Long,
        initialNames: Set<String>,
        requireCustody: () -> Unit,
        quarantine: (StoreCloseUnverified) -> Unit,
        prepareDirectories: (List<Path>) -> Unit = {},
        alphaFinanceV2:Boolean=false,
        alphaFinanceV3:Boolean=false,
        alphaFinanceV4:Boolean=false,
        alphaFinanceV5:Boolean=false,
        afterVerified: (Result, () -> Unit) -> Unit = { _, _ -> },
    ): Result {
        requireCustody()
        check(root == root.toAbsolutePath().normalize() && root.toRealPath() == root)
        check(operation.value.length <= 128 && finishedAtMillis >= descriptor.createdAtEpochMillis)
        // Check BEFORE constructing FileActiveGenerationPointer or layout (which make directories).
        check(names(root) == initialNames) {
            "Genesis requires an unused DEV root; existing/partial roots require separate recovery"
        }
        return try {
            val pointer = FileActiveGenerationPointer(root)
            check(pointer.read() == null)
            val initialBootstrap = root.resolve("bootstrap")
            val initialActive = initialBootstrap.resolve("active")
            prepareDirectories(listOf(initialBootstrap, initialActive))
            val bootstrapKey = directoryKey(initialBootstrap)
            val activeKey = directoryKey(initialActive)
            fun requireNoSelection() {
                requireCustody()
                check(directoryKey(initialBootstrap) == bootstrapKey &&
                    directoryKey(initialActive) == activeKey && names(initialActive).isEmpty()) {
                    "Genesis pointer namespace changed"
                }
                check(pointer.read() == null) { "Genesis may never select an active generation" }
            }
            requireNoSelection()
            val staged = (if (initialNames.size == 1) FaroV5WorkspaceV2StageOwner(root)
                else FaroV5WorkspaceV2StageOwner(root) { requireNoSelection() })
                .stageFreshPlanning8AndVerify(descriptor)
            val directory = staged.directory
            val generations = root.resolve("generations")
            check(directory.parent == generations && directory.toRealPath() == directory)
            prepareDirectories(listOf(generations, directory))
            val generationsKey = directoryKey(generations)
            val stageKey = directoryKey(directory)
            val stores = GenerationStoreFiles.WORKSPACE_V2
            val markers = listOf("generation-format-00000000000000000001.bin", "descriptor-00000000000000000001.bin")
            val members = (stores + markers).associateWith { fileKey(directory.resolve(it)) }
            check(members.values.toSet().size == members.size)
            val markerHashes = markers.associateWith { digest(directory.resolve(it)) }
            val exactNames = members.keys
            fun fence() {
                requireNoSelection()
                check(names(root) == initialNames + setOf("bootstrap", "generations") &&
                    names(initialBootstrap) == setOf("active") &&
                    directoryKey(generations) == generationsKey &&
                    directoryKey(directory) == stageKey &&
                    names(generations) == setOf(directory.fileName.toString())) {
                    "Genesis generation namespace changed"
                }
                members.forEach { (name, key) ->
                    check(fileKey(directory.resolve(name)) == key) { "Genesis member identity changed: " + name }
                }
                markerHashes.forEach { (name, hash) ->
                    check(digest(directory.resolve(name)) == hash) { "Genesis marker changed" }
                }
                val allowedSidecars = stores.flatMap { listOf(it + "-wal", it + "-shm", it + "-journal") }.toSet()
                val observed = names(directory)
                check(observed.containsAll(exactNames) && observed.all { it in exactNames || it in allowedSidecars })
                (observed - exactNames).forEach { fileKey(directory.resolve(it)) }
                check(FileStorageGenerationLayout(root).requireStaged(descriptor.generationId) == staged &&
                    ExistingGenerationFormatReader.requireAndRead(staged) == GenerationStoreFormat.WORKSPACE_V2)
            }
            fun sealed() {
                fence()
                check(names(directory) == exactNames) { "Genesis closed step has an unexpected SQLite sidecar" }
            }
            fun step(name: String, action: () -> Unit) {
                sealed()
                action()
                sealed()
                afterClosedStep(name, staged)
                sealed()
            }
            sealed()
            afterClosedStep("planning8", staged)
            sealed()
            val source = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(staged, false)
            val db = directory.resolve(GenerationStoreFiles.REALITY)
            step("finance9") { RealityFinance9StagedFilePort.migrateTrustedStagedEight(db, operation.value, source, finishedAtMillis) }
            step("auxiliary4") {
                FaroV5GenerationStoreGraph.openQuarantinedAuxiliaryReceiptV4Stage(staged, pointer)
                    .useVerifiedStagedOwner { }
            }
            step("evidence2") {
                CommercialEvidenceStore(
                    fileName = directory.resolve(GenerationStoreFiles.COMMERCIAL_EVIDENCE).toString(),
                    stagedTypedTermsV2 = true, stagedSemanticBackupV2 = true,
                ).useVerifiedStagedOwner { }
            }
            step("household10") { RealityHousehold10StagedFilePort.migrateTrustedStagedNine(db) }
            step("household11") { RealityHousehold11StagedFilePort.migrateTrustedStagedTen(db) }
            step("household12") { RealityHousehold12StagedFilePort.migrateTrustedStagedEleven(db, ::fence) }
            step("household13") { RealityHousehold13StagedFilePort.migrateTrustedStagedTwelve(db, ::fence) }
            step("household14") { RealityHousehold14StagedFilePort.migrateTrustedStagedThirteen(db, ::fence) }
            step("household15") { RealityHousehold15StagedFilePort.migrateTrustedStagedFourteen(db, ::fence) }
            step("household16") { RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(db, ::fence) }
            // Materialize canonical planning extension definitions only in a new, no-pointer
            // genesis before the authentic original seal binds sqlite_master.
            step("planning16-schema") { RealityBetaPlanningGenesisSchemaDev.prepareFreshStagedSixteen(db, ::fence) }
            if(alphaFinanceV2) step("alpha-finance-v2-schema") { RealityAlphaFinanceCommitmentSchemaV2.prepareFreshStagedSixteen(db,::fence) }
            if(alphaFinanceV3) step("alpha-finance-v3-schema") { check(alphaFinanceV2); RealityAlphaFinanceProtectionSchemaV3.prepareFreshStagedSixteen(db,::fence) }
            if(alphaFinanceV4) step("alpha-finance-v4-schema") { check(alphaFinanceV2 && alphaFinanceV3); RealityAlphaFinanceCreditSchemaV4.prepareFreshStagedSixteen(db,::fence) }
            if(alphaFinanceV5) step("alpha-finance-v5-schema") { check(alphaFinanceV4); RealityAlphaFinanceFxSchemaV5.prepareFreshStagedSixteen(db,::fence) }
            sealed()
            val before = FaroV5Household13Evidence2DevJournaledCutover.fingerprint(staged, false)
            FaroV5GenerationStoreGraph.requireSealedHousehold16ArchiveStage(staged, evidence2 = true)
            sealed()
            val versions = BetaGenesisEmptyStoreReadback.verifyProfile(directory, operation.value, source, finishedAtMillis, ::sealed,alphaFinanceV2,alphaFinanceV3,alphaFinanceV4,alphaFinanceV5)
            sealed()
            check(before == FaroV5Household13Evidence2DevJournaledCutover.fingerprint(staged, false)) {
                "Genesis verification changed closed database bytes"
            }
            Result(staged, operation, source, before, finishedAtMillis, versions).also { afterVerified(it, ::sealed) }
        } catch (failure: Throwable) {
            // The existing tracked connections surface StoreCloseUnverified even when suppressed.
            // Retain the original resource and fail closed; never retry a partial stage.
            failure.terminalUnverifiedDevClose()?.let { uncertain ->
                try {
                    quarantine(uncertain)
                } catch (retentionFailure: Throwable) {
                    if (retentionFailure !== failure) failure.addSuppressed(retentionFailure)
                }
            }
            throw failure
        }
    }

    private fun names(path: Path): Set<String> =
        Files.newDirectoryStream(path).use { entries -> entries.map { it.fileName.toString() }.toSet() }

    private fun directoryKey(path: Path): Any {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isDirectory && path.toRealPath() == path)
        return checkNotNull(attrs.fileKey())
    }

    private fun fileKey(path: Path): Any {
        val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        check(attrs.isRegularFile && (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
        return checkNotNull(attrs.fileKey())
    }

    private fun digest(path: Path): String = MessageDigest.getInstance("SHA-256")
        .digest(Files.readAllBytes(path)).joinToString("") { "%02x".format(it) }
}

/** Explicit isolated DEV genesis only. No automatic launcher or material owner. */
object FaroV5BetaAndroidGenesisStage {
    fun buildAndSealDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        finishedAtMillis: Long): FileBetaGenesisRootCustodian.SealEvidence =
        FileBetaGenesisRootCustodian.createFreshAndroidDev(platform, gate).use { custodian ->
            FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(custodian, finishedAtMillis)
        }

    fun buildAndSealAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate,
        finishedAtMillis: Long): FileBetaGenesisRootCustodian.SealEvidence =
        FileBetaGenesisRootCustodian.createFreshAndroidAlphaFinance(platform, gate).use { custodian ->
            FaroV5BetaCleanGenesisStage().buildAndSealAuthenticatedDev(custodian, finishedAtMillis)
        }
}
