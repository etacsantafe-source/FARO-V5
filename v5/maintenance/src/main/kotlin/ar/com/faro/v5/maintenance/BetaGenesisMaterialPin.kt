package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import javax.crypto.Mac

/**
 * Android DEV, pristine selected genesis only. This is provenance, not authority
 * to open a writable store. No runtime grant, repair, adoption or new generation.
 */
object BetaGenesisMaterialPin {
    internal const val RESERVATION = "beta-genesis-material-reservation-v1.bin"
    internal const val RECORD = "beta-genesis-material-pin-v1.bin"
    internal enum class Mode { NONE, CREATE, VERIFY, RUNTIME_CREATE, RUNTIME_VERIFY }
    internal data class Outcome(val pin: Evidence, val phase: BetaGenesisMaterialAdmission.Evidence? = null)
    internal enum class Fault { BEFORE_RESERVATION, AFTER_RESERVATION, AFTER_PIN_CREATE, AFTER_DURABLE_PIN }

    data class Evidence(
        val request: BetaGenesisInstallRequest,
        val pointer: ActiveGenerationPointer,
        val platformIdentitySha256: String,
        val originalSealSha256: String,
        val reservationSha256: String,
        val materialPinSha256: String,
    )

    /** Explicit enrollment, not automatic recovery. A surviving reservation or pin
     * including partial bytes forbids re-enrollment. Never delete either record. */
    fun certifyAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        certifyForTest(platform, gate) {}

    internal fun certifyForTest(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        fault: (Fault) -> Unit): Evidence =
        FileBetaGenesisFirstPointer.materialAndroidDev(platform, gate, Mode.CREATE, fault)

    /** Only checks original complete provenance while all five stores remain pristine.
     * The later mutable-data admission phase must keep its own validated contract. */
    fun verifyPristineAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.materialAndroidDev(platform, gate, Mode.VERIFY) {}

    fun certifyAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.materialAndroidDev(platform.protectedPlatform, gate, Mode.CREATE) {}

    fun verifyPristineAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.materialAndroidDev(platform.protectedPlatform, gate, Mode.VERIFY) {}

    internal data class History(
        val selection: FileBetaGenesisFirstPointer.Evidence,
        val priorSha256: String,
        val priorPhysical: String,
        val sealPhysical: String,
        val selectionPhysical: String,
        val lock: Sql16DevUnixIdentity,
        val pointer: Sql16DevUnixIdentity,
        val snapshot: BetaGenesisSeal.Snapshot,
    )

    /** Deterministic domain separated encoding. Only the custodian constructs History
     * after authenticating original records under the existing lease. The database
     * content hashes remain in the original initial seal; only DB physical identities
     * enter the material pin. Immutable marker and descriptor hashes remain binding. */
    internal fun encode(platform: BetaGenesisAndroidPlatform, history: History,
        own: Sql16DevUnixIdentity, reservationSha256: String?): ByteArray {
        val req = platform.request
        check(history.selection.request == req)
        val pointer = history.selection.pointer
        check(pointer == ActiveGenerationPointer(1L, req.descriptor.generationId))
        val payload = ActiveGenerationPointerCodec.encode(pointer)
        val body = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeUTF(if (reservationSha256 == null) "FARO_BETA_MATERIAL_RESERVATION_ANDROID_DEV_V1"
                    else "FARO_BETA_MATERIAL_PIN_ANDROID_DEV_V1")
                d.writeUTF(platform.identitySha256)
                d.writeUTF(req.installationId); d.writeUTF(req.operation.value)
                d.writeUTF(req.descriptor.generationId.value); d.writeUTF(req.descriptor.schemaSetFingerprint)
                d.writeLong(req.descriptor.createdAtEpochMillis)
                d.writeUTF(history.priorSha256); d.writeUTF(history.priorPhysical)
                d.writeUTF(history.selection.sealSha256); d.writeUTF(history.sealPhysical)
                d.writeUTF(history.selection.publicationIntentSha256); d.writeUTF(history.selectionPhysical)
                d.writeLong(pointer.sequence); d.writeUTF(pointer.generationId.value)
                d.writeInt(payload.size); d.write(payload)
                fun identity(id: Sql16DevUnixIdentity) { d.writeLong(id.device); d.writeLong(id.inode) }
                identity(history.lock); identity(history.pointer)
                val directories = history.snapshot.directories.toSortedMap()
                d.writeInt(directories.size)
                directories.forEach { (name, pin) -> d.writeUTF(name); identity(pin.id) }
                val files = history.snapshot.files.toSortedMap()
                check(files.keys == GenerationStoreFiles.WORKSPACE_V2.toSet() + setOf(
                    "generation-format-00000000000000000001.bin", "descriptor-00000000000000000001.bin"))
                d.writeInt(files.size)
                files.forEach { (name, member) ->
                    d.writeUTF(name); identity(member.pin.id)
                    if (name !in GenerationStoreFiles.WORKSPACE_V2) d.writeUTF(member.hash)
                }
                identity(own)
                if (reservationSha256 != null) d.writeUTF(reservationSha256)
            }
            b.toByteArray()
        }
        check(body.size in 1..(BetaGenesisIntentCodec.MAX_BYTES - 32))
        return body + Mac.getInstance("HmacSHA256").apply { init(platform.key) }.doFinal(body)
    }

    internal fun authenticate(bytes: ByteArray, platform: BetaGenesisAndroidPlatform, history: History,
        own: Sql16DevUnixIdentity, reservationSha256: String?) {
        check(MessageDigest.isEqual(bytes, encode(platform, history, own, reservationSha256))) {
            "Material identity MAC or original physical history mismatch"
        }
    }
}
