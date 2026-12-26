package ar.com.faro.v5.maintenance

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Independently supplied DEV installation identity; not a domain grant or startup admission. */
data class BetaGenesisInstallRequest(
    val installationId: String,
    val operation: MaintenanceOperationId,
    val descriptor: StorageGenerationDescriptor,
) {
    init {
        require(UUID.fromString(installationId).toString() == installationId)
        require(operation.value.length <= 128)
    }
}

/** Bounded immutable prior intent. The MAC key belongs to the caller's independent custody, never to the SQL root. */
internal data class BetaGenesisIntent(
    val request: BetaGenesisInstallRequest,
    val parentPath: String,
    val anchorPath: String,
    val rootPath: String,
    val parentIdentity: Sql16DevUnixIdentity,
    val anchorIdentity: Sql16DevUnixIdentity,
    val rootIdentity: Sql16DevUnixIdentity,
) {
    init {
        require(listOf(parentPath, anchorPath, rootPath).all { it.isNotBlank() && it.length <= 1024 })
    }
}

internal object BetaGenesisIntentCodec {
    private const val DOMAIN = "FARO_BETA_GENESIS_INTENT_LINUX_DEV_V1"
    private const val PROFILE = "reality:16;commercial-evidence:2;web-evidence:2;auxiliary:4;workspace:4"
    private const val MAC_BYTES = 32
    const val MAX_BYTES = 8192

    private fun payload(intent: BetaGenesisIntent, platform: BetaGenesisAndroidPlatform?): ByteArray = ByteArrayOutputStream().use { buffer ->
        DataOutputStream(buffer).use { d ->
            d.writeGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_INTENT_ANDROID_DEV_V1", platform)
            d.writeUTF(PROFILE)
            d.writeUTF(intent.request.installationId)
            d.writeUTF(intent.request.operation.value)
            d.writeUTF(intent.request.descriptor.generationId.value)
            d.writeUTF(intent.request.descriptor.schemaSetFingerprint)
            d.writeLong(intent.request.descriptor.createdAtEpochMillis)
            d.writeUTF(intent.parentPath)
            d.writeUTF(intent.anchorPath)
            d.writeUTF(intent.rootPath)
            for (id in listOf(intent.parentIdentity, intent.anchorIdentity, intent.rootIdentity)) {
                d.writeLong(id.device)
                d.writeLong(id.inode)
            }
        }
        buffer.toByteArray()
    }

    private fun mac(bytes: ByteArray, key: SecretKey): ByteArray =
        Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(bytes)

    fun encode(intent: BetaGenesisIntent, key: SecretKey, platform: BetaGenesisAndroidPlatform? = null): ByteArray {
        val body = payload(intent, platform)
        check(body.size in 1..(MAX_BYTES - MAC_BYTES))
        return body + mac(body, key)
    }

    fun authenticatedDecode(encoded: ByteArray, expected: BetaGenesisIntent, key: SecretKey, platform: BetaGenesisAndroidPlatform? = null): BetaGenesisIntent {
        check(encoded.size in (MAC_BYTES + 1)..MAX_BYTES) { "Invalid bounded genesis intent size" }
        val body = encoded.copyOfRange(0, encoded.size - MAC_BYTES)
        val tag = encoded.copyOfRange(body.size, encoded.size)
        check(MessageDigest.isEqual(mac(body, key), tag)) { "Genesis intent authentication failed" }
        val decoded = DataInputStream(ByteArrayInputStream(body)).use { d ->
            d.requireGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_INTENT_ANDROID_DEV_V1", platform)
            check(d.readUTF() == PROFILE) { "Wrong genesis intent domain or profile" }
            val request = BetaGenesisInstallRequest(
                d.readUTF(), MaintenanceOperationId(d.readUTF()),
                StorageGenerationDescriptor(StorageGenerationId(d.readUTF()), d.readUTF(), d.readLong()),
            )
            val parent = d.readUTF()
            val anchor = d.readUTF()
            val root = d.readUTF()
            fun identity() = Sql16DevUnixIdentity(d.readLong(), d.readLong())
            val result = BetaGenesisIntent(request, parent, anchor, root, identity(), identity(), identity())
            check(d.available() == 0) { "Genesis intent has trailing bytes" }
            result
        }
        check(decoded == expected && MessageDigest.isEqual(payload(decoded, platform), body)) {
            "Genesis intent does not match independently expected installation, generation or physical identity"
        }
        return decoded
    }
}
