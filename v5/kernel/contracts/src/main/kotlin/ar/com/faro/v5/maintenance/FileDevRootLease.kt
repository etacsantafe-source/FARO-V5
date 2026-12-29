package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.security.MessageDigest
import java.security.KeyStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKey
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributes

/** Cooperative root lease shared by the DEV C4J1 and WAL INTENT owners. */
class FileDevRootLease private constructor(
    val root: Path,
    private val gate: SingleProcessMaterialWriteGate,
    private val rootKey: Any,
    private val lockKey: Any,
    private val channel: FileChannel,
    private val lock: FileLock,
) : AutoCloseable {
    private class BorrowStamp(val thread: Thread) {
        val betaNonce = UUID.randomUUID().toString()
        var betaChallenge: Any? = null
    }
    @Volatile private var borrowStamp: BorrowStamp? = null
    private var borrowed = false
    private val identityMonitor = Any()
    private var compromised = false
    private var quarantineCause: Throwable? = null

    fun requireLive() = gate.withQuiescedMaterialWrites { checkIdentity() }

    /** Checks the physical lease using the same reentrant admission as a host callback. */
    fun requireLiveForMaterialAdmission() = gate.withMaterialWrite { checkIdentity() }

    private fun checkIdentity() = synchronized(identityMonitor) {
        check(!compromised && channel.isOpen && lock.isValid) { "DEV root lease is not live" }
        try {
            check(directoryKey(root) == rootKey && root.toRealPath() == root) {
                "DEV root directory identity changed"
            }
            check(lockFileKey(root.resolve(LOCK_NAME)) == lockKey) {
                "DEV root lock identity changed"
            }
        } catch (failure: Exception) {
            compromised = true
            throw failure
        }
    }

    fun <T> withBorrowed(
        expectedRoot: Path,
        expectedGate: SingleProcessMaterialWriteGate,
        block: () -> T,
    ): T {
        check(expectedRoot == root && expectedGate === gate) {
            "DEV root lease belongs to another root or material write gate"
        }
        return gate.withQuiescedMaterialWrites {
            check(!borrowed) { "DEV root lease is already borrowed" }
            requireLive()
            borrowed = true
            borrowStamp = BorrowStamp(Thread.currentThread())
            try {
                block().also { requireLive() }
            } finally {
                borrowStamp = null
                borrowed = false
            }
        }
    }

    /**
     * DEV fail-closed retention only. The caller supplies a verified-close failure;
     * this does not inspect SQLite or grant the caller root authority.
     * A quarantined lease has no automatic release; human recovery is separate.
     */
    fun quarantineAfterUnverifiedClose(cause: Throwable): Unit = gate.withQuiescedMaterialWrites {
        synchronized(identityMonitor) {
            if (quarantineCause == null) {
                check(channel.isOpen && lock.isValid) {
                    "Cannot quarantine a DEV root whose OS lock is already lost"
                }
                synchronized(heldRoots) {
                    check(heldRoots[root] == rootKey) {
                        "Cannot quarantine a DEV root without its original registry entry"
                    }
                    quarantineCause = cause
                    compromised = true
                    quarantinedLeases[root] = this
                }
            }
        }
    }

    /**
     * Cross-module physical evidence, not SQL/write authority. Usable only in
     * the original synchronous borrow and with the exact selected material pin.
     */
    class W06RealityWitness internal constructor(
        private val owner: FileDevRootLease,
        private val stamp: Any,
        private val gate: SingleProcessMaterialWriteGate,
        private val generation: String,
        private val sequence: Long,
        private val expectedPinSha256: String,
        private val requireSelection: () -> Unit,
    ) {
        private val root = owner.root
        private val pointer = root.resolve("bootstrap/active/active-" + sequence.toString().padStart(20, '0') + ".bin")
        private val generationName = "generation-" + digest(generation.toByteArray(Charsets.UTF_8))
        private val directory = root.resolve("generations").resolve(generationName)
        private val pin = root.resolve(".sql16-dev-material-pin")
        private val marker = root.resolve(".sql16-p2-dev-pointer")
        private val markerKey = regularKey(marker)
        private val pinKey = regularKey(pin)

        fun requireRealityFile(
            expectedGate: SingleProcessMaterialWriteGate, selectedGeneration: String, selectedSequence: Long,
        ): Path {
            check(expectedGate === gate && selectedGeneration == generation && selectedSequence == sequence) {
                "W06 witness belongs to a different gate or full pointer"
            }
            owner.requireW06Borrow(stamp, gate)
            requirePinnedFiles()
            requireSelection()
            owner.requireW06Borrow(stamp, gate)
            requirePinnedFiles()
            return directory.resolve("reality.db")
        }

        private fun requirePinnedFiles() {
            check(root.fileName.toString().startsWith("faro-p2-sql16-") && root.toRealPath() == root)
            check(regularKey(marker) == markerKey)
            check(readBounded(marker, 64).contentEquals("FARO_P2_SQL16_POINTER_DEV_V1\n".toByteArray(Charsets.US_ASCII)))
            check(regularKey(marker) == markerKey && regularKey(pin) == pinKey)
            val bytes = readBounded(pin, 4096)
            check(digest(bytes) == expectedPinSha256 && regularKey(pin) == pinKey) { "W06 material pin changed" }
            val lines = bytes.toString(Charsets.US_ASCII).removeSuffix("\n").split('\n')
            val names = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
            check(lines.size == 8 + names.size && lines[0] == "FARO_SQL16_DEV_MATERIAL_PIN_V1" &&
                lines[1].matches(HEX) && lines[2].matches(HEX) && lines[3] == sequence.toString() && lines[4] == generationName)
            check(directory.toRealPath() == directory)
            directoryKey(directory)
            check(pointer.toRealPath() == pointer)
            regularKey(pointer)
            check(lines[5] == inode(root) && lines[6] == inode(directory) && lines[7] == inode(pointer)) {
                "W06 selected root, generation or active record inode changed"
            }
            names.forEachIndexed { index, name ->
                val file = directory.resolve(name)
                regularKey(file)
                check(lines[8 + index] == name + "\t" + inode(file)) { "W06 selected store inode changed" }
            }
            check(regularKey(pin) == pinKey)
        }

        private fun readBounded(path: Path, length: Int): ByteArray =
            Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(length + 1) }
                .also { check(it.size in 1..length) }

        private fun regularKey(path: Path): Any {
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attrs.isRegularFile && (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
            return checkNotNull(attrs.fileKey())
        }

        private fun inode(path: Path): String {
            val attrs = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
            return (attrs.getValue("dev") as Number).toLong().toString() + ":" +
                (attrs.getValue("ino") as Number).toLong().toString()
        }

        private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

        private companion object {
            val HEX = Regex("[0-9a-f]{64}")
        }
    }

    fun issueW06RealityWitness(
        expectedGate: SingleProcessMaterialWriteGate,
        generation: String,
        sequence: Long,
        expectedPinSha256: String,
        requireSelection: () -> Unit,
    ): W06RealityWitness {
        require(generation.isNotBlank() && generation.length <= 256 && sequence > 0L)
        require(expectedPinSha256.matches(Regex("[0-9a-f]{64}")))
        val stamp = checkNotNull(borrowStamp) { "W06 requires an active root borrow" }
        requireW06Borrow(stamp, expectedGate)
        requireSelection()
        return W06RealityWitness(this, stamp, expectedGate, generation, sequence, expectedPinSha256, requireSelection)
            .also { it.requireRealityFile(expectedGate, generation, sequence) }
    }

    /** R3-C4B: independently authenticated, lease-local beta physical witness.
     * The key is retrieved from the existing AndroidKeyStore alias, never supplied by the caller.
     * The original pin/phase MACs and inode identities must match before a challenge can exist.
     * A signed challenge is not a grant, nor is it durable or reusable. */
    internal data class BetaPhysical(val ids: Map<String, Pair<Long, Long>>, val hashes: Map<String, String>)

    class BetaAuxiliaryChallenge internal constructor(
        internal val lease: FileDevRootLease, internal val stamp: Any,
        internal val generation: String, internal val sequence: Long,
        internal val phaseSha: String, internal val pinSha: String,
        internal val installation: String, internal val snapshot: BetaPhysical,
        internal val payload: ByteArray,
    ) {
        internal var used = false
        fun bytesToAuthenticate(): ByteArray = payload.clone()
    }

    class BetaAuxiliaryWitness internal constructor(
        private val owner: FileDevRootLease,
        private val challenge: BetaAuxiliaryChallenge,
        private val gate: SingleProcessMaterialWriteGate,
    ) {
        fun requireAuxiliaryFile(expectedGate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long): Path {
            check(expectedGate === gate && generation == challenge.generation && sequence == challenge.sequence)
            owner.requireBetaBorrow(challenge.stamp, expectedGate)
            check(owner.betaPhysical(challenge.installation, generation, sequence) == challenge.snapshot) {
                "Original beta material identity changed"
            }
            owner.requireBetaBorrow(challenge.stamp, expectedGate)
            return owner.betaStage(generation).resolve("auxiliary.db")
        }
    }

    class BetaRealityChallenge internal constructor(
        internal val lease: FileDevRootLease, internal val stamp: Any,
        internal val generation: String, internal val sequence: Long,
        internal val phaseSha: String, internal val pinSha: String,
        internal val installation: String, internal val snapshot: BetaPhysical,
        internal val payload: ByteArray,
        internal val alphaFinance: Boolean,
    ) {
        internal var used = false
        fun bytesToAuthenticate(): ByteArray = payload.clone()
    }

    class BetaRealityWitness internal constructor(
        private val owner: FileDevRootLease,
        private val challenge: BetaRealityChallenge,
        private val gate: SingleProcessMaterialWriteGate,
    ) {
        val isAlphaFinance: Boolean get() = challenge.alphaFinance
        fun requireRealityFile(expectedGate: SingleProcessMaterialWriteGate,
            generation: String, sequence: Long): Path {
            check(expectedGate === gate && generation == challenge.generation && sequence == challenge.sequence)
            owner.requireBetaBorrow(challenge.stamp, expectedGate)
            check(owner.betaPhysical(challenge.installation, generation, sequence, challenge.alphaFinance) == challenge.snapshot) {
                "Original beta material identity changed"
            }
            owner.requireBetaBorrow(challenge.stamp, expectedGate)
            return owner.betaStage(generation).resolve("reality.db")
        }
    }

    private fun requireBetaBorrow(stamp: Any, expectedGate: SingleProcessMaterialWriteGate) {
        val active = borrowStamp
        check(active === stamp && active?.thread === Thread.currentThread() && expectedGate === gate) {
            "Beta root borrow expired or belongs to another thread or gate"
        }
        requireLiveForMaterialAdmission()
    }

    private fun betaSha(bytes: ByteArray): String = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun betaStage(generation: String) = root.resolve("generations").resolve("generation-" + betaSha(generation.toByteArray(Charsets.UTF_8)))
    private fun betaAnchor() = root.parent.parent.resolve("independent-anchor")
    private fun betaKey(installation: String, alphaFinance: Boolean = false): SecretKey {
        val storage = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val prefix = if (alphaFinance) "faro_alpha_finance_v1_" else "faro_beta_android_dev_v1_"
        val key = storage.getKey(prefix + installation, null) as? SecretKey
        check(key != null && key.encoded == null && key.algorithm.equals("HmacSHA256", true))
        return key
    }
    private fun betaMac(key: SecretKey, bytes: ByteArray) = Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(bytes)
    private fun betaRead(path: Path): ByteArray =
        Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { it.readNBytes(8193) }.also { check(it.size in 1..8192) }

    private fun betaPhysical(installation: String, generation: String, sequence: Long,
        alphaFinance: Boolean = false): BetaPhysical {
        check(UUID.fromString(installation).toString() == installation && generation.isNotBlank() && generation.length <= 256 && sequence == 1L)
        check(root.fileName.toString() == "faro-beta-genesis-" + installation &&
            root.parent.fileName.toString() == "root-parent" &&
            root.parent.parent.fileName.toString() ==
                (if (alphaFinance) "faro-alpha-finance-platform-" else "faro-beta-platform-dev-") + installation)
        val stage = betaStage(generation)
        val anchor = betaAnchor()
        val dirs = linkedMapOf("root" to root, "bootstrap" to root.resolve("bootstrap"),
            "active" to root.resolve("bootstrap/active"), "generations" to stage.parent, "stage" to stage,
            "parent" to root.parent, "container" to root.parent.parent, "anchor" to anchor)
        val dbNames = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
        val fixed = linkedMapOf(
            "lock" to root.resolve("finance9-dev-root.lock"),
            "pointer" to root.resolve("bootstrap/active/active-00000000000000000001.bin"),
            "rootMarker" to root.resolve(".faro-beta-genesis-dev-intent"),
            "platform" to root.parent.parent.resolve("beta-android-platform-identity-v1.bin"),
            "prior" to anchor.resolve("beta-genesis-intent-v1.bin"),
            "seal" to anchor.resolve("beta-genesis-seal-v1.bin"),
            "selection" to anchor.resolve("beta-genesis-first-pointer-intent-v1.bin"),
            "reservation" to anchor.resolve("beta-genesis-material-reservation-v1.bin"),
            "pin" to anchor.resolve("beta-genesis-material-pin-v1.bin"),
            "phase" to anchor.resolve("beta-genesis-mutable-material-phase-v1.bin"),
            "generation-format-00000000000000000001.bin" to stage.resolve("generation-format-00000000000000000001.bin"),
            "descriptor-00000000000000000001.bin" to stage.resolve("descriptor-00000000000000000001.bin"))
        val files = fixed + dbNames.associateWith { stage.resolve(it) }
        val owner = Files.getOwner(root, NOFOLLOW_LINKS)
        fun id(path: Path, dir: Boolean): Pair<Long, Long> {
            val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(path.toRealPath() == path && !a.isSymbolicLink && Files.getOwner(path, NOFOLLOW_LINKS) == owner)
            check(if (dir) a.isDirectory else a.isRegularFile && (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L)
            val u = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
            check(Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() == a.fileKey())
            return (u.getValue("dev") as Number).toLong() to (u.getValue("ino") as Number).toLong()
        }
        val ids = dirs.mapValues { id(it.value, true) } + files.mapValues { id(it.value, false) }
        check(ids.values.toSet().size == ids.size)
        val immutable = fixed.filterKeys { it != "lock" }
        val hashes = immutable.mapValues { (name, path) ->
            val bytes = betaRead(path)
            check(id(path, false) == ids.getValue(name))
            if (name == "rootMarker") check(bytes.contentEquals("FARO_BETA_GENESIS_DEV_INTENT_V1\n".toByteArray(Charsets.US_ASCII)))
            betaSha(bytes)
        }
        check(Files.size(fixed.getValue("lock")) == 0L)
        check(dirs.all { (name, path) -> id(path, true) == ids.getValue(name) })
        check(files.all { (name, path) -> id(path, false) == ids.getValue(name) })
        return BetaPhysical(ids, hashes)
    }

    private fun betaAuthenticateOriginal(installation: String, generation: String, sequence: Long,
        observed: BetaPhysical, phaseSha: String, pinSha: String, alphaFinance: Boolean = false) {
        check(observed.hashes["phase"] == phaseSha && observed.hashes["pin"] == pinSha)
        val key = betaKey(installation, alphaFinance)
        fun verified(name: String, path: Path): DataInputStream {
            val original = betaRead(path)
            check(betaSha(original) == observed.hashes.getValue(name) && original.size > 32)
            val body = original.copyOfRange(0, original.size - 32)
            check(MessageDigest.isEqual(betaMac(key, body), original.copyOfRange(body.size, original.size)))
            return DataInputStream(ByteArrayInputStream(body))
        }
        fun DataInputStream.identity(name: String) { check((readLong() to readLong()) == observed.ids.getValue(name)) }
        val anchor = betaAnchor()
        val pointerBytes = betaRead(root.resolve("bootstrap/active/active-00000000000000000001.bin"))
        fun DataInputStream.pointer() {
            val length = readInt()
            check(length == pointerBytes.size)
            val data = ByteArray(length); readFully(data)
            check(data.contentEquals(pointerBytes))
        }
        var operation = ""
        var schema = ""
        var created = 0L
        if (alphaFinance) {
            verified("platform", root.parent.parent.resolve("beta-android-platform-identity-v1.bin")).use { d ->
                check(d.readUTF() == "FARO_ALPHA_FINANCE_ANDROID_PLATFORM_IDENTITY_V1")
                check(d.readUTF() == "ar.com.faro.alpha.productbeta")
                val uid = d.readInt()
                check(uid > 0)
                check(d.readUTF() == "341994c516d63020da91c168f1d46fabcd5f5af4d32e1275e854c6e6aa0e6282")
                check(d.readUTF() == installation)
                val op = d.readUTF()
                check(d.readUTF() == generation)
                val schemaId = d.readUTF()
                val creation = d.readLong()
                check(d.readUTF() == "faro_alpha_finance_v1_" + installation)
                val base = root.parent.parent.parent
                val pin = Files.readAttributes(base, "unix:dev,ino,uid", NOFOLLOW_LINKS)
                check(base.toRealPath() == base && (pin.getValue("uid") as Number).toInt() == uid)
                check(d.readUTF() == "base" &&
                    (d.readLong() to d.readLong()) == ((pin.getValue("dev") as Number).toLong() to (pin.getValue("ino") as Number).toLong()))
                for (name in listOf("container", "parent", "anchor", "record")) {
                    check(d.readUTF() == name)
                    d.identity(if (name == "record") "platform" else name)
                }
                check(d.read() == -1 && op.isNotBlank() && schemaId.isNotBlank() && creation >= 0L)
            }
        }
        verified("pin", anchor.resolve("beta-genesis-material-pin-v1.bin")).use { d ->
            check(d.readUTF() == "FARO_BETA_MATERIAL_PIN_ANDROID_DEV_V1")
            check(d.readUTF() == observed.hashes.getValue("platform") && d.readUTF() == installation)
            operation = d.readUTF()
            check(d.readUTF() == generation)
            schema = d.readUTF(); created = d.readLong()
            check(d.readUTF() == observed.hashes.getValue("prior")); d.readUTF()
            check(d.readUTF() == observed.hashes.getValue("seal")); d.readUTF()
            check(d.readUTF() == observed.hashes.getValue("selection")); d.readUTF()
            check(d.readLong() == sequence && d.readUTF() == generation); d.pointer()
            d.identity("lock"); d.identity("pointer")
            val dirs = listOf("active", "bootstrap", "generations", "root", "stage")
            check(d.readInt() == dirs.size)
            dirs.forEach { check(d.readUTF() == it); d.identity(it) }
            val dbs = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
            val members = (dbs + listOf("descriptor-00000000000000000001.bin", "generation-format-00000000000000000001.bin")).sorted()
            check(d.readInt() == members.size)
            members.forEach {
                check(d.readUTF() == it); d.identity(it)
                if (it !in dbs) check(d.readUTF() == observed.hashes.getValue(it))
            }
            d.identity("pin")
            check(d.readUTF() == observed.hashes.getValue("reservation") && d.read() == -1)
        }
        verified("phase", anchor.resolve("beta-genesis-mutable-material-phase-v1.bin")).use { d ->
            check(d.readUTF() == "FARO_BETA_MUTABLE_MATERIAL_PHASE_ANDROID_DEV_V1")
            check(d.readUTF() == observed.hashes.getValue("platform") && d.readUTF() == installation &&
                d.readUTF() == operation && d.readUTF() == generation && d.readUTF() == schema && d.readLong() == created)
            d.pointer()
            check(d.readUTF() == observed.hashes.getValue("seal") && d.readUTF() == observed.hashes.getValue("reservation") &&
                d.readUTF() == pinSha)
            d.identity("phase")
            val dbs = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
            check(d.readInt() == dbs.size)
            dbs.forEach { check(d.readUTF() == it && d.readUTF().matches(Regex("[0-9a-f]{64}"))) }
            check(d.read() == -1)
        }
    }

    fun prepareBetaAuxiliaryChallenge(expectedGate: SingleProcessMaterialWriteGate,
        installation: String, generation: String, sequence: Long, phaseSha: String, pinSha: String): BetaAuxiliaryChallenge {
        val stamp = checkNotNull(borrowStamp)
        requireBetaBorrow(stamp, expectedGate)
        check(stamp.betaChallenge == null)
        val observed = betaPhysical(installation, generation, sequence)
        betaAuthenticateOriginal(installation, generation, sequence, observed, phaseSha, pinSha)
        check(betaPhysical(installation, generation, sequence) == observed)
        val bytes = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeUTF("FARO_BETA_AUXILIARY_LEASE_CHALLENGE_ANDROID_DEV_V1")
                d.writeUTF(stamp.betaNonce); d.writeUTF(root.toString()); d.writeUTF(installation)
                d.writeUTF(generation); d.writeLong(sequence); d.writeUTF(phaseSha); d.writeUTF(pinSha)
                d.writeInt(observed.ids.size)
                observed.ids.toSortedMap().forEach { (name, id) -> d.writeUTF(name); d.writeLong(id.first); d.writeLong(id.second) }
                d.writeInt(observed.hashes.size)
                observed.hashes.toSortedMap().forEach { (name, digest) -> d.writeUTF(name); d.writeUTF(digest) }
            }; b.toByteArray()
        }
        return BetaAuxiliaryChallenge(this, stamp, generation, sequence, phaseSha, pinSha, installation, observed, bytes)
            .also { stamp.betaChallenge = it }
    }

    fun issueBetaAuxiliaryWitness(expectedGate: SingleProcessMaterialWriteGate,
        challenge: BetaAuxiliaryChallenge, signature: ByteArray): BetaAuxiliaryWitness {
        requireBetaBorrow(challenge.stamp, expectedGate)
        val stamp = checkNotNull(borrowStamp)
        check(challenge.lease === this && stamp.betaChallenge === challenge && !challenge.used)
        challenge.used = true
        check(MessageDigest.isEqual(betaMac(betaKey(challenge.installation), challenge.payload), signature)) {
            "Beta lease challenge MAC denied"
        }
        return BetaAuxiliaryWitness(this, challenge, expectedGate).also {
            it.requireAuxiliaryFile(expectedGate, challenge.generation, challenge.sequence)
        }
    }

    fun prepareBetaRealityChallenge(expectedGate: SingleProcessMaterialWriteGate,
        installation: String, generation: String, sequence: Long, phaseSha: String, pinSha: String): BetaRealityChallenge =
        prepareRealityBound(expectedGate, installation, generation, sequence, phaseSha, pinSha, false)

    fun prepareAlphaFinanceRealityChallenge(expectedGate: SingleProcessMaterialWriteGate,
        installation: String, generation: String, sequence: Long, phaseSha: String, pinSha: String): BetaRealityChallenge =
        prepareRealityBound(expectedGate, installation, generation, sequence, phaseSha, pinSha, true)

    private fun prepareRealityBound(expectedGate: SingleProcessMaterialWriteGate,
        installation: String, generation: String, sequence: Long, phaseSha: String, pinSha: String,
        alphaFinance: Boolean): BetaRealityChallenge {
        val stamp = checkNotNull(borrowStamp)
        requireBetaBorrow(stamp, expectedGate)
        check(stamp.betaChallenge == null)
        val observed = betaPhysical(installation, generation, sequence, alphaFinance)
        betaAuthenticateOriginal(installation, generation, sequence, observed, phaseSha, pinSha, alphaFinance)
        check(betaPhysical(installation, generation, sequence, alphaFinance) == observed)
        val bytes = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeUTF(if (alphaFinance) "FARO_ALPHA_FINANCE_REALITY_LEASE_CHALLENGE_V1" else "FARO_BETA_REALITY_LEASE_CHALLENGE_ANDROID_DEV_V1")
                d.writeUTF(stamp.betaNonce); d.writeUTF(root.toString()); d.writeUTF(installation)
                d.writeUTF(generation); d.writeLong(sequence); d.writeUTF(phaseSha); d.writeUTF(pinSha)
                d.writeInt(observed.ids.size)
                observed.ids.toSortedMap().forEach { (name, id) -> d.writeUTF(name); d.writeLong(id.first); d.writeLong(id.second) }
                d.writeInt(observed.hashes.size)
                observed.hashes.toSortedMap().forEach { (name, digest) -> d.writeUTF(name); d.writeUTF(digest) }
            }; b.toByteArray()
        }
        return BetaRealityChallenge(this, stamp, generation, sequence, phaseSha, pinSha, installation, observed, bytes, alphaFinance)
            .also { stamp.betaChallenge = it }
    }

    fun issueBetaRealityWitness(expectedGate: SingleProcessMaterialWriteGate,
        challenge: BetaRealityChallenge, signature: ByteArray): BetaRealityWitness {
        requireBetaBorrow(challenge.stamp, expectedGate)
        val stamp = checkNotNull(borrowStamp)
        check(challenge.lease === this && stamp.betaChallenge === challenge && !challenge.used)
        challenge.used = true
        check(MessageDigest.isEqual(betaMac(betaKey(challenge.installation, challenge.alphaFinance), challenge.payload), signature)) {
            "Beta lease challenge MAC denied"
        }
        return BetaRealityWitness(this, challenge, expectedGate).also {
            it.requireRealityFile(expectedGate, challenge.generation, challenge.sequence)
        }
    }

    /** Full identities, not interchangeable even when a generation ID repeats. */
    data class W06UndoStageSelection(
        val sourceGeneration: String,
        val sourceSequence: Long,
        val targetGeneration: String,
        val targetSequence: Long,
    ) {
        init {
            require(sourceGeneration.isNotBlank() && sourceGeneration.length <= 256)
            require(targetGeneration.isNotBlank() && targetGeneration.length <= 256)
            require(sourceGeneration != targetGeneration && sourceSequence > 0L && targetSequence > 0L)
        }
    }

    /**
     * Physical evidence for an inactive, disposable Undo stage on Linux. The
     * trusted staging caller must supply its prior expected manifest digest.
     * This checks no SQLite contents, sidecar lifecycle or business authority,
     * and only excludes writers cooperating with the DEV FileLock.
     */
    class W06UndoStageWitness internal constructor(
        private val owner: FileDevRootLease,
        private val stamp: Any,
        private val gate: SingleProcessMaterialWriteGate,
        private val selection: W06UndoStageSelection,
        private val expectedPinSha256: String,
    ) {
        private val root = owner.root
        private val stage = root.resolve("stage")
        private val pin = root.resolve(".w06-undo-stage-pin")
        private var poisoned = false // only accessed on original borrow thread
        private val pinIdentity = owner.undoInode(pin, directory = false)

        fun requireCurrentStage(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection) {
            check(expected == selection) { "Undo stage source or target identity changed" }
            owner.requireW06Borrow(stamp, expectedGate)
            check(!poisoned) { "Undo stage custody is permanently invalidated" }
            try {
                check(root.fileName.toString().startsWith("faro-w06-undo-stage-"))
                check(owner.undoInode(pin, directory = false) == pinIdentity) { "Undo stage manifest identity changed" }
                val before = snapshot()
                val bytes = Files.newInputStream(pin, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
                check(bytes.size in 1..4096 && owner.undoPinDigest(bytes) == expectedPinSha256) {
                    "Undo stage manifest digest mismatch"
                }
                val canonical = owner.undoManifest(selection, before)
                check(bytes.contentEquals(canonical)) { "Undo stage manifest does not bind the selected five-store copy" }
                owner.requireW06Borrow(stamp, gate)
                check(snapshot() == before && owner.undoInode(pin, directory = false) == pinIdentity) {
                    "Undo stage changed during attestation"
                }
            } catch (failure: Exception) {
                poisoned = true
                throw failure
            }
        }

        /** Path evidence only. No connection, write authority or live-owner role is exported. */
        fun requireCurrentRealityFile(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection): Path {
            requireCurrentStage(expectedGate, expected)
            return stage.resolve("reality.db")
        }

        /** Ready-stage seal is expected from the authenticated creator, not self-attested from disk. */
        fun requireReadyStage(
            expectedGate: SingleProcessMaterialWriteGate,
            expected: W06UndoStageSelection,
            expectedArchiveSha256: String,
            expectedManifestSha256: String,
            expectedReadySha256: String,
        ) {
            requireCurrentStage(expectedGate, expected)
            check(expectedManifestSha256 == expectedPinSha256 && expectedArchiveSha256.matches(Regex("[0-9a-f]{64}")) &&
                expectedReadySha256.matches(Regex("[0-9a-f]{64}"))) { "Wrong expected Undo seal scope" }
            try {
                val ready = root.resolve(".w06-undo-stage-ready")
                val key = owner.undoInode(ready, directory = false)
                val bytes = Files.newInputStream(ready, READ, NOFOLLOW_LINKS).use { it.readNBytes(4097) }
                val canonical = listOf("FARO_W06_UNDO_READY_DEV_V1", expectedArchiveSha256, expectedManifestSha256)
                    .joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)
                check(bytes.contentEquals(canonical) && owner.undoPinDigest(bytes) == expectedReadySha256 &&
                    owner.undoInode(ready, directory = false) == key) { "Undo stage READY seal changed" }
                requireCurrentStage(expectedGate, expected)
            } catch (failure: Exception) {
                poisoned = true
                throw failure
            }
        }

        fun requireCurrentWorkspaceFile(expectedGate: SingleProcessMaterialWriteGate, expected: W06UndoStageSelection): Path {
            requireCurrentStage(expectedGate, expected)
            return stage.resolve("workspace.db")
        }

        /** An uncertain native close must keep its OS lock, even if this pin was invalidated. */
        fun retainAfterUnverifiedClose(expectedGate: SingleProcessMaterialWriteGate, cause: Throwable) {
            val current = owner.borrowStamp
            check(expectedGate === gate && current === stamp && current?.thread === Thread.currentThread())
            owner.quarantineAfterUnverifiedClose(cause)
        }

        private fun snapshot(): List<String> {
            val fields = owner.undoStageFields(stage)
            check(fields.none { it.substringAfter('\t') == pinIdentity }) {
                "Undo stage manifest aliases a store"
            }
            return fields
        }
    }

    /** Publish only on a never-pinned, closed five-store copy owned by this borrow. */
    fun publishFreshW06UndoStagePin(expectedGate: SingleProcessMaterialWriteGate, selection: W06UndoStageSelection): String {
        val stamp = checkNotNull(borrowStamp) { "Undo stage needs an active borrow" }
        requireW06Borrow(stamp, expectedGate)
        check(root.fileName.toString().startsWith("faro-w06-undo-stage-"))
        val stage = root.resolve("stage")
        fun sealedFields(): List<String> {
            val identities = undoStageFields(stage)
            for (name in W06_UNDO_STORES) {
                val header = Files.newInputStream(stage.resolve(name), READ, NOFOLLOW_LINKS).use { it.readNBytes(20) }
                check(header.size == 20 && header[18] == 2.toByte() && header[19] == 2.toByte()) {
                    "Undo stage requires sealed SQLite WAL images"
                }
                for (suffix in listOf("-wal", "-shm", "-journal")) {
                    check(Files.notExists(stage.resolve(name + suffix), NOFOLLOW_LINKS)) { "Undo stage has open sidecars" }
                }
            }
            check(undoStageFields(stage) == identities)
            return identities
        }
        val before = sealedFields()
        val bytes = undoManifest(selection, before)
        val pin = root.resolve(".w06-undo-stage-pin")
        FileChannel.open(pin, CREATE_NEW, WRITE, NOFOLLOW_LINKS).use { channel ->
            val buffer = java.nio.ByteBuffer.wrap(bytes)
            while (buffer.hasRemaining()) channel.write(buffer)
            channel.force(true)
        }
        FileChannel.open(root, READ, NOFOLLOW_LINKS).use { it.force(true) }
        requireW06Borrow(stamp, expectedGate)
        check(sealedFields() == before)
        val sha256 = undoPinDigest(bytes)
        issueW06UndoStageWitness(expectedGate, selection, sha256).requireCurrentStage(expectedGate, selection)
        return sha256
    }

    private fun undoStageFields(stage: Path): List<String> {
        check(stage.toRealPath() == stage) { "Undo stage directory must be canonical" }
        val rootId = undoInode(root, directory = true)
        val stageId = undoInode(stage, directory = true)
        val stores = W06_UNDO_STORES.map { undoInode(stage.resolve(it), directory = false) }
        check((listOf(rootId, stageId) + stores).toSet().size == 7) { "Undo stage contains aliased file identities" }
        return listOf(rootId, stageId) + W06_UNDO_STORES.zip(stores).map { (name, id) -> "$name\t$id" }
    }

    private fun undoInode(path: Path, directory: Boolean): String {
        val attrs = Files.readAttributes(path, "unix:dev,ino,nlink,isDirectory,isRegularFile", NOFOLLOW_LINKS)
        check(if (directory) attrs["isDirectory"] == true else
            attrs["isRegularFile"] == true && (attrs["nlink"] as Number).toLong() == 1L
        ) { "Undo stage requires unaliased regular files and real directories" }
        return (attrs.getValue("dev") as Number).toLong().toString() + ":" +
            (attrs.getValue("ino") as Number).toLong().toString()
    }

    private fun undoManifest(selection: W06UndoStageSelection, fields: List<String>): ByteArray =
        (listOf("FARO_W06_UNDO_STAGE_PIN_V1",
            undoPinDigest(selection.sourceGeneration.toByteArray(Charsets.UTF_8)), selection.sourceSequence.toString(),
            undoPinDigest(selection.targetGeneration.toByteArray(Charsets.UTF_8)), selection.targetSequence.toString()) + fields)
            .joinToString("\n", postfix = "\n").toByteArray(Charsets.US_ASCII)

    private fun undoPinDigest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    fun issueW06UndoStageWitness(
        expectedGate: SingleProcessMaterialWriteGate,
        selection: W06UndoStageSelection,
        expectedPinSha256: String,
    ): W06UndoStageWitness {
        require(expectedPinSha256.matches(Regex("[0-9a-f]{64}")))
        val stamp = checkNotNull(borrowStamp) { "Undo stage requires an active root borrow" }
        requireW06Borrow(stamp, expectedGate)
        check(root.fileName.toString().startsWith("faro-w06-undo-stage-")) { "Not an inactive Undo stage" }
        return W06UndoStageWitness(this, stamp, expectedGate, selection, expectedPinSha256)
            .also { it.requireCurrentStage(expectedGate, selection) }
    }

    private fun requireW06Borrow(stamp: Any, expectedGate: SingleProcessMaterialWriteGate) {
        val active = borrowStamp
        // Fail before acquiring the gate on another thread; no scope can escape.
        check(active === stamp && active?.thread === Thread.currentThread() && expectedGate === gate) {
            "W06 root borrow expired or belongs to another thread or gate"
        }
        requireLiveForMaterialAdmission()
    }

    override fun close(): Unit = gate.withQuiescedMaterialWrites {
        synchronized(identityMonitor) {
            quarantineCause?.let { cause ->
                throw IllegalStateException(
                    "DEV root lease is quarantined after an unverified store close", cause,
                )
            }
        }
        check(!borrowed) { "Cannot close a borrowed DEV root lease" }
        synchronized(heldRoots) {
            if (channel.isOpen) {
                try {
                    channel.close()
                } finally {
                    if (!channel.isOpen) heldRoots.remove(root)
                }
            }
        }
    }

    companion object {
        private val W06_UNDO_STORES = listOf("auxiliary.db", "commercial-evidence.db", "reality.db", "web-evidence.db", "workspace.db")
        private const val LOCK_NAME = "finance9-dev-root.lock"
        private val heldRoots = mutableMapOf<Path, Any>()
        // Deliberate strong refs: an uncertain native close must not drop the OS lock to GC.
        private val quarantinedLeases = mutableMapOf<Path, FileDevRootLease>()

        fun acquire(storageRoot: Path, gate: SingleProcessMaterialWriteGate): FileDevRootLease =
            acquire(storageRoot, gate, existingOnly = false)

        fun acquireExisting(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
        ): FileDevRootLease = acquire(storageRoot, gate, existingOnly = true)

        private fun acquire(
            storageRoot: Path,
            gate: SingleProcessMaterialWriteGate,
            existingOnly: Boolean,
        ): FileDevRootLease = gate.withQuiescedMaterialWrites {
            val root = storageRoot.toAbsolutePath().normalize()
            val rootKey = directoryKey(root)
            check(root.toRealPath() == root) { "DEV root must be a canonical directory" }
            synchronized(heldRoots) {
                if (heldRoots.containsKey(root) || heldRoots.containsValue(rootKey)) {
                    throw OverlappingFileLockException()
                }
                heldRoots[root] = rootKey
                try {
                    open(root, gate, rootKey, existingOnly)
                } catch (failure: Throwable) {
                    heldRoots.remove(root)
                    throw failure
                }
            }
        }

        private fun open(
            root: Path,
            gate: SingleProcessMaterialWriteGate,
            rootKey: Any,
            existingOnly: Boolean,
        ): FileDevRootLease {
            val path = root.resolve(LOCK_NAME)
            val previousKey = if (!existingOnly && Files.notExists(path, NOFOLLOW_LINKS)) {
                null
            } else {
                lockFileKey(path)
            }
            val channel = if (previousKey == null) {
                FileChannel.open(path, CREATE_NEW, WRITE, NOFOLLOW_LINKS)
            } else {
                FileChannel.open(path, WRITE, NOFOLLOW_LINKS)
            }
            try {
                val lockKey = lockFileKey(path)
                check(previousKey == null || lockKey == previousKey) { "DEV root lock changed on open" }
                val lock = checkNotNull(channel.tryLock()) { "DEV root lease is occupied" }
                return FileDevRootLease(root, gate, rootKey, lockKey, channel, lock).also {
                    it.requireLive()
                }
            } catch (failure: Throwable) {
                runCatching { channel.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

        private fun directoryKey(path: Path): Any {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attributes.isDirectory) { "DEV root must be a real directory" }
            return checkNotNull(attributes.fileKey()) { "DEV root directory requires a file key" }
        }

        private fun lockFileKey(path: Path): Any {
            val attributes = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attributes.isRegularFile && attributes.size() == 0L &&
                (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L) {
                "DEV root lock must be an empty, unaliased regular file"
            }
            return checkNotNull(attributes.fileKey()) { "DEV root lock requires a file key" }
        }
    }
}
