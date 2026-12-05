package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.PreparedPlanEnvelopeVerificationPort
import ar.com.faro.v5.maintenance.ActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileRestoreArchiveIdentity
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.MaintenanceOperationId
import ar.com.faro.v5.maintenance.MaterialWriteQuiescencePort
import ar.com.faro.v5.maintenance.StagedStorageGeneration
import ar.com.faro.v5.maintenance.StorageGenerationId
import ar.com.faro.v5.store.reality.RealityHousehold11NeedsRowsPort
import ar.com.faro.v5.store.reality.RealityHousehold16KitchenRowsPort
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.security.MessageDigest

/** C3B2: isolated, evidence-only original V13 -> SQL16 STAGED pre-cutover readback.
 *  Cannot migrate, repair Kitchen, create tickets, select ACTIVE or run Apply.
 */
internal class FaroV5Household16PreCutoverReadback(
    storageRoot: Path,
    private val quiescence: MaterialWriteQuiescencePort,
    private val assertExclusiveClosedDevHost: () -> Unit,
    planVerifier: PreparedPlanEnvelopeVerificationPort? = null,
) {
    internal data class EvidenceOnly(
        val sourceGenerationId: StorageGenerationId,
        val stageGenerationId: StorageGenerationId,
        val authenticatedArchiveSha256: String,
    )

    private val root = storageRoot.toAbsolutePath().normalize()
    private val files = FaroV5Household12PurchaseSql12Port(root, assertExclusiveClosedDevHost)
    private val pin = FileRestoreArchiveIdentity(root)
    /** The inner semantic reader borrows the already-held outer material-write lease. */
    private val underOuterLease = object : MaterialWriteQuiescencePort {
        override fun <T> withMaterialWritesQuiesced(operationId: MaintenanceOperationId, block: () -> T): T = block()
    }
    private val semantic = FaroV5Household13V10StagedReplay(
        root, underOuterLease, assertExclusiveClosedDevHost, planVerifier = planVerifier,
        verifiedArchiveClose = true,
    )

    fun verifyOnly(
        operation: MaintenanceOperationId,
        stage: StagedStorageGeneration,
        origin: ActiveGenerationPointer,
        archive: ByteArray,
        passphrase: CharArray,
    ): EvidenceOnly = quiescence.withMaterialWritesQuiesced(operation) {
        assertExclusiveClosedDevHost()
        val reality = files.requireSealedStage(stage, origin)
        check(RealityHousehold11NeedsRowsPort.readTrustedSealedSchemaVersion(reality) == 16L) {
            "Pre-cutover evidence requires exact sealed INACTIVE SQL16"
        }
        val (authenticated, snapshot) = when (
            val opened = AuthenticatedHousehold13RestoreArchive.openV13Projection(archive, passphrase)
        ) {
            is FiveStoreAuthenticatedPayload.Opened -> opened.payload
            is FiveStoreAuthenticatedPayload.Rejected -> error("Original authenticated FBS2v13 required")
        }
        check(snapshot.matchesSource(origin)) { "V13 source generation and sequence differ" }
        val source = snapshot.fiveStores.fourStore.manifest.sourceGenerationId
        check(source == origin.generationId && source != stage.descriptor.generationId) {
            "SQL16 original source/target identity differs"
        }
        val original = authenticated.copyEncryptedBytes()
        try {
            check(MessageDigest.isEqual(original, archive)) { "Original V13 encrypted envelope differs" }
            val fence: () -> Unit = {
                assertExclusiveClosedDevHost()
                files.requireLogicalStage(stage, origin)
                pin.requireExistingPinnedArchive(operation, stage.descriptor.generationId, original)
            }
            fence()
            val before = fingerprints(stage)
            val expected = snapshot.base.base.base
            check(semantic.observeForVerification(
                operation, stage, origin, expected, stageSixteen = true,
            ) == expected) { "SQL16 five-store semantics differ from authenticated V13" }
            check(RealityHousehold16KitchenRowsPort.captureTrustedSealedStageSixteen(
                files.requireSealedStage(stage, origin), fence,
            ) == snapshot.kitchen) { "SQL16 six Kitchen sections differ from authenticated V13" }
            fence()
            check(fingerprints(stage) == before) { "Read-only SQL16 inspection changed five stores" }
            files.requireSealedStage(stage, origin)
            EvidenceOnly(source, stage.descriptor.generationId, sha256(original))
        } finally {
            original.fill(0)
        }
    }

    private fun fingerprints(stage: StagedStorageGeneration): Map<String, List<Byte>> =
        GenerationStoreFiles.WORKSPACE_V2.associateWith { name ->
            val path = stage.directory.resolve(name)
            check(Files.isRegularFile(path, NOFOLLOW_LINKS) && !Files.isSymbolicLink(path)) {
                "SQL16 pre-cutover requires regular, non-aliased files"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(path, NOFOLLOW_LINKS).use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
                buffer.fill(0)
            }
            digest.digest().toList()
        }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
}
