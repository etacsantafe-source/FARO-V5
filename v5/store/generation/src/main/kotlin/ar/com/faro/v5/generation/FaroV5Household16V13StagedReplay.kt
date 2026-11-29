package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileRestoreArchiveIdentity
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaterialWriteQuiescencePort
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.store.reality.Household16KitchenBackupRows
import ar.com.faro.v5.store.reality.RealityHousehold11NeedsRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold16StagedFilePort
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.security.MessageDigest

/** Isolated B1: original authenticated V13 to a SEALED, INACTIVE SQL16 stage only. */
internal enum class Household16StagePhase {
    BASE_SQL15_VERIFIED, MIGRATED_SQL16, BEFORE_KITCHEN_COMMIT, KITCHEN_VERIFIED,
}

internal class FaroV5Household16V13StagedReplay(
    storageRoot: Path,
    private val quiescence: MaterialWriteQuiescencePort,
    assertExclusiveClosedDevHost: () -> Unit,
    private val afterPhase: (Household16StagePhase) -> Unit = {},
    planVerifier: PreparedPlanEnvelopeVerificationPort? = null,
) {
    private val root = storageRoot.toAbsolutePath().normalize()
    private val files = FaroV5Household12PurchaseSql12Port(root, assertExclusiveClosedDevHost)
    private val pin = FileRestoreArchiveIdentity(root)

    /** Inner replay uses exactly the OUTER material-writes lease, not a new admission. */
    private val underOuterLease = object : MaterialWriteQuiescencePort {
        override fun <T> withMaterialWritesQuiesced(operationId: MaintenanceOperationId, block: () -> T): T =
            block()
    }
    private val historical = FaroV5Household15V12StagedReplay(
        root, underOuterLease, assertExclusiveClosedDevHost, planVerifier = planVerifier,
    )
    private val semantic = FaroV5Household13V10StagedReplay(
        root, underOuterLease, assertExclusiveClosedDevHost, planVerifier = planVerifier,
    )

    fun restoreAuthenticatedV13(
        operation: MaintenanceOperationId,
        stage: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult = try {
        quiescence.withMaterialWritesQuiesced(operation) {
            try {
                restoreUnderLease(operation, stage, origin, archive, passphrase)
            } catch (failure: InterruptedException) {
                throw failure
            } catch (_: IllegalArgumentException) {
                blocked(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE)
            } catch (_: Exception) {
                blocked(FiveStoreStagedRestoreBlock.STAGED_RESTORE_FAILED)
            }
        }
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        blocked(FiveStoreStagedRestoreBlock.WRITE_PAUSE_UNAVAILABLE)
    } catch (_: Exception) {
        blocked(FiveStoreStagedRestoreBlock.WRITE_PAUSE_UNAVAILABLE)
    }

    private fun restoreUnderLease(
        operation: MaintenanceOperationId,
        stage: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
    ): FiveStoreStagedRestoreResult {
        val (authenticated, snapshot) = when (
            val opened = AuthenticatedHousehold13RestoreArchive.openV13Projection(archive, passphrase)
        ) {
            is FiveStoreAuthenticatedPayload.Opened -> opened.payload
            is FiveStoreAuthenticatedPayload.Rejected ->
                return blocked(FiveStoreStagedRestoreBlock.INVALID_ARCHIVE)
        }
        if (!snapshot.matchesSource(origin)) {
            return blocked(FiveStoreStagedRestoreBlock.ARCHIVE_IDENTITY_CONFLICT)
        }
        if (origin.generationId == stage.descriptor.generationId) {
            return blocked(FiveStoreStagedRestoreBlock.SOURCE_TARGET_IDENTITY_CONFLICT)
        }
        // Freeze the original encrypted envelope, not a resealed V12 or plaintext hash.
        val original = authenticated.copyEncryptedBytes()
        try {
            val fence = {
                files.requireLogicalStage(stage, origin)
                pin.requireExistingPinnedArchive(operation, stage.descriptor.generationId, original)
            }
            val reality = files.requireSealedStage(stage, origin)
            val version = RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(reality)
            if (version !in 9L..16L) {
                return blocked(FiveStoreStagedRestoreBlock.TARGET_NOT_QUARANTINED)
            }
            if (version == 16L) {
                // A crash may leave SQL16 empty before Kitchen COMMIT. Complete it
                // only from the SAME original authenticated V13 and pinned origin.
                fence()
                val before = fingerprints(stage)
                val current = RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(
                    files.requireSealedStage(stage, origin), fence,
                )
                if (current != snapshot.kitchen) {
                    check(current == Household16KitchenBackupRows()) {
                        "SQL16 resume refuses a partially populated or divergent Kitchen"
                    }
                    // The base must match the authenticated archive BEFORE inserting Kitchen.
                    val expectedBase = snapshot.base.base.base
                    check(semantic.observeForVerification(
                        operation, stage, origin, expectedBase, stageSixteen = true,
                    ) == expectedBase) { "SQL16 resumed base differs from V13" }
                    fence()
                    afterPhase(Household16StagePhase.BEFORE_KITCHEN_COMMIT)
                    RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(
                        files.requireSealedStage(stage, origin), snapshot.kitchen, fence,
                    )
                    files.force(reality)
                    afterPhase(Household16StagePhase.KITCHEN_VERIFIED)
                } else {
                    check(fingerprints(stage) == before) {
                        "Resumed SQL16 readback changed stage before equality"
                    }
                }
                verifyFiveStoreReadback(operation, stage, origin, snapshot, fence)
                if (current == snapshot.kitchen) check(fingerprints(stage) == before) {
                    "Resumed populated SQL16 stage was modified during readback"
                }
                return verified(stage)
            }

            val restored = historical.restoreVerifiedV13BaseUnderLease(
                operation, stage, origin, authenticated, snapshot,
            )
            if (restored !is FiveStoreStagedRestoreResult.StagedVerified) return restored
            afterPhase(Household16StagePhase.BASE_SQL15_VERIFIED)
            fence()
            val sealedFifteen = files.requireSealedStage(stage, origin)
            check(RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(sealedFifteen) == 15L) {
                "Authenticated V13 replay must reach exact sealed SQL15 before SQL16 migration"
            }
            RealityHousehold16StagedFilePort.migrateOrVerifyTrustedStagedSixteen(
                sealedFifteen, snapshot.kitchen, fence,
            )
            files.force(sealedFifteen)
            fence()
            afterPhase(Household16StagePhase.MIGRATED_SQL16)
            check(RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(
                files.requireSealedStage(stage, origin),
            ) == 16L) { "SQL16 migration did not durably commit" }
            afterPhase(Household16StagePhase.BEFORE_KITCHEN_COMMIT)
            RealityHousehold16KitchenRowsPort.restoreOrVerifyTrustedSealedStageSixteen(
                files.requireSealedStage(stage, origin), snapshot.kitchen, fence,
            )
            files.force(sealedFifteen)
            afterPhase(Household16StagePhase.KITCHEN_VERIFIED)
            verifyFiveStoreReadback(operation, stage, origin, snapshot, fence)
            return verified(stage)
        } finally {
            original.fill(0)
        }
    }

    /** A fixed original archive pin is checked before/after both semantic reads. */
    private fun verifyFiveStoreReadback(
        operation: MaintenanceOperationId,
        stage: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        snapshot: FaroV5Household16Fbs2Snapshot,
        fence: () -> Unit,
    ) {
        fence()
        val before = fingerprints(stage)
        val expected = snapshot.base.base.base
        val observed = semantic.observeForVerification(
            operation, stage, origin, expected, stageSixteen = true,
        )
        check(observed == expected) { "SQL16 five-store semantics differ from authenticated V13" }
        check(RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(
            files.requireSealedStage(stage, origin), fence,
        ) == snapshot.kitchen) {
            "SQL16 six Kitchen sections differ from authenticated V13"
        }
        fence()
        check(fingerprints(stage) == before) { "SQL16 readback changed five stores" }
        files.requireSealedStage(stage, origin)
    }

    private fun fingerprints(stage: StagedStorageGeneration): Map<String, List<Byte>> =
        GenerationStoreFiles.WORKSPACE_V2.associateWith { name ->
            val path = stage.directory.resolve(name)
            check(Files.isRegularFile(path, NOFOLLOW_LINKS) && !Files.isSymbolicLink(path)) {
                "SQL16 staged readback requires regular store files"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(path, NOFOLLOW_LINKS).use { input ->
                val chunk = ByteArray(8192)
                while (true) {
                    val count = input.read(chunk)
                    if (count < 0) break
                    if (count > 0) digest.update(chunk, 0, count)
                }
                chunk.fill(0)
            }
            digest.digest().toList()
        }

    private fun verified(stage: StagedStorageGeneration) =
        FiveStoreStagedRestoreResult.StagedVerified(stage.descriptor.generationId.value)

    private fun blocked(reason: FiveStoreStagedRestoreBlock) =
        FiveStoreStagedRestoreResult.Blocked(reason)
}
