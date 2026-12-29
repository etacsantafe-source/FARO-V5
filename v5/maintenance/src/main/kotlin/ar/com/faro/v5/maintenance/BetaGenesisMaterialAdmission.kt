package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import javax.crypto.Mac

/** Authenticated material phase DEV only. Evidence is NOT a grant or store handle. */
object BetaGenesisMaterialAdmission {
    internal const val RECORD = "beta-genesis-mutable-material-phase-v1.bin"
    private const val DOMAIN = "FARO_BETA_MUTABLE_MATERIAL_PHASE_ANDROID_DEV_V1"
    internal enum class Fault { BEFORE_CREATE, AFTER_CREATE, AFTER_DURABLE }

    data class Evidence(
        val material: BetaGenesisMaterialPin.Evidence,
        val phaseSha256: String,
        val schemaFingerprints: Map<String, String>,
    )

    /** The pristine C1 proof is checked under the SAME existing exclusive lease.
     * Starts only a material phase record; no business data is written. */
    fun prepareAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        prepareForTest(platform, gate) {}

    internal fun prepareForTest(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        fault: (Fault) -> Unit): Evidence =
        FileBetaGenesisFirstPointer.admissionAndroidDev(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_CREATE, fault)

    /** Authenticate original records before any SQLite read, then compare the
     * current WAL-visible schema/health, not initial mutable database hashes. */
    fun inspectAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.admissionAndroidDev(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY) {}

    fun prepareAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.admissionAndroidDev(platform.protectedPlatform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_CREATE) {}

    fun inspectAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisFirstPointer.admissionAndroidDev(platform.protectedPlatform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY) {}

    /** Synchronous internal borrow; caller never receives an unbound path or store. */
    internal fun borrowAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        block: (BetaGenesisReadMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowAndroidDev(platform, gate, block)

    internal fun borrowWorkspaceMutationAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisWorkspaceMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowWorkspaceMutationAndroidDev(platform, gate, block)

    internal fun borrowFinanceAccountAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisFinanceMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowFinanceAccountAndroidDev(platform, gate, block)

    internal fun borrowPlanningCreateAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisPlanningMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowPlanningCreateAndroidDev(platform, gate, block)

    internal fun borrowCombinedPurchaseAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisCombinedPurchaseMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowCombinedPurchaseAndroidDev(platform, gate, block)

    internal fun borrowKitchenMenuAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisKitchenMenuMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowKitchenMenuAndroidDev(platform, gate, block)

    internal fun borrowStockReceiptAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisStockReceiptMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowStockReceiptAndroidDev(platform, gate, block)

    internal fun borrowHouseholdNeedsAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisHouseholdNeedsMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowHouseholdNeedsAndroidDev(platform, gate, block)

    internal fun borrowBookmarksAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisBookmarkMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowBookmarksAndroidDev(platform, gate, block)

    internal fun borrowReminderNoticeAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisReminderNoticeMaterialScope) -> Unit) =
        FileBetaGenesisFirstPointer.borrowReminderNoticeAndroidDev(platform, gate, block)

    private val dbNames = GenerationStoreFiles.WORKSPACE_V2.sorted()
    private val hex = Regex("[0-9a-f]{64}")
    private fun mac(p: BetaGenesisAndroidPlatform, bytes: ByteArray) =
        Mac.getInstance("HmacSHA256").apply { init(p.key) }.doFinal(bytes)

    private fun prefix(d: DataOutputStream, p: BetaGenesisAndroidPlatform, pin: BetaGenesisMaterialPin.Evidence,
        own: Sql16DevUnixIdentity) {
        val r = p.request
        check(pin.request == r && pin.platformIdentitySha256 == p.identitySha256 &&
            pin.pointer == ActiveGenerationPointer(1L, r.descriptor.generationId))
        d.writeUTF(DOMAIN); d.writeUTF(p.identitySha256)
        d.writeUTF(r.installationId); d.writeUTF(r.operation.value)
        d.writeUTF(r.descriptor.generationId.value); d.writeUTF(r.descriptor.schemaSetFingerprint)
        d.writeLong(r.descriptor.createdAtEpochMillis)
        val pointer = ActiveGenerationPointerCodec.encode(pin.pointer)
        d.writeInt(pointer.size); d.write(pointer)
        d.writeUTF(pin.originalSealSha256); d.writeUTF(pin.reservationSha256); d.writeUTF(pin.materialPinSha256)
        d.writeLong(own.device); d.writeLong(own.inode)
    }

    internal fun encode(p: BetaGenesisAndroidPlatform, pin: BetaGenesisMaterialPin.Evidence,
        own: Sql16DevUnixIdentity, schemas: Map<String, String>): ByteArray {
        check(schemas.keys == dbNames.toSet() && schemas.values.all { it.matches(hex) })
        val body = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                prefix(d, p, pin, own)
                d.writeInt(dbNames.size)
                for (name in dbNames) { d.writeUTF(name); d.writeUTF(schemas.getValue(name)) }
            }
            b.toByteArray()
        }
        check(body.size in 1..(BetaGenesisIntentCodec.MAX_BYTES - 32))
        return body + mac(p, body)
    }

    /** Only MAC-authenticated canonical original phase bytes yield expected schema identities. */
    internal fun authenticate(bytes: ByteArray, p: BetaGenesisAndroidPlatform, pin: BetaGenesisMaterialPin.Evidence,
        own: Sql16DevUnixIdentity): Map<String, String> {
        check(bytes.size in 33..BetaGenesisIntentCodec.MAX_BYTES)
        val body = bytes.copyOfRange(0, bytes.size - 32)
        check(MessageDigest.isEqual(mac(p, body), bytes.copyOfRange(body.size, bytes.size)))
        val prefix = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { prefix(it, p, pin, own) }; b.toByteArray()
        }
        val observed = DataInputStream(ByteArrayInputStream(body)).use { d ->
            val actual = ByteArray(prefix.size); d.readFully(actual)
            check(MessageDigest.isEqual(prefix, actual) && d.readInt() == dbNames.size)
            val result = linkedMapOf<String, String>()
            for (name in dbNames) {
                check(d.readUTF() == name)
                result[name] = d.readUTF().also { check(it.matches(hex)) }
            }
            check(d.read() == -1)
            result.toMap()
        }
        check(MessageDigest.isEqual(bytes, encode(p, pin, own, observed)))
        return observed
    }
}
