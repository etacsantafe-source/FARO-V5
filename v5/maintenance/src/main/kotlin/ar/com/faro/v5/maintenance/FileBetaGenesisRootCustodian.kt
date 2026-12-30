package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.store.reality.BetaGenesisEmptyStoreReadback
import ar.com.faro.v5.store.reality.RealityAlphaFinanceCommitmentSchemaV2
import ar.com.faro.v5.store.reality.RealityAlphaFinanceProtectionSchemaV3
import ar.com.faro.v5.store.reality.RealityAlphaFinanceCreditSchemaV4
import ar.com.faro.v5.store.reality.RealityAlphaFinanceFxSchemaV5
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import javax.crypto.SecretKey

/** Denial namespace only. A name or marker never grants material authority. */
internal object BetaGenesisNamespace {
    const val PREFIX = "faro-beta-genesis-"
    const val MARKER = ".faro-beta-genesis-dev-intent"
    const val INTENT = "beta-genesis-intent-v1.bin"
    val markerBytes = "FARO_BETA_GENESIS_DEV_INTENT_V1\n".toByteArray(Charsets.US_ASCII)
    fun deniesLegacy(path: Path): Boolean =
        path.fileName?.toString()?.startsWith(PREFIX) == true ||
            !Files.notExists(path.resolve(MARKER), NOFOLLOW_LINKS) ||
            path.toRealPath().fileName?.toString()?.startsWith(PREFIX) == true
}

/**
 * R3-B1 Linux/JDK21 DEV custody only. Requires an explicitly fresh installation request
 * and independent SecretKey; never called automatically on missing storage.
 * Fresh build custody is distinct from the companion's recovery-only first-pointer lane.
 * No domain grant, Android key authority or runtime admission.
 */
class FileBetaGenesisRootCustodian private constructor(
    private val parent: Path,
    private val anchor: Path,
    val root: Path,
    val request: BetaGenesisInstallRequest,
    private val key: SecretKey,
    private val gate: SingleProcessMaterialWriteGate,
    private val lease: FileDevRootLease,
    private val initial: Observation,
    private val platform: BetaGenesisAndroidPlatform? = null,
) : AutoCloseable {
    data class PriorIntentEvidence(val request: BetaGenesisInstallRequest, val root: Path, val sha256: String)
    data class SealEvidence(val request: BetaGenesisInstallRequest, val root: Path, val priorSha256: String,
        val sealSha256: String, val closedFingerprint: String, val sourceFingerprint: String, val finishedAtMillis: Long)
    private var publishedSeal: EntryRead? = null
    private var started = false
    private var activeStamp: Any? = null
    private var activeThread: Thread? = null

    /** Borrow is ephemeral and cannot export the OS lock, key, or gate. */
    inner class BuildScope internal constructor(private val stamp: Any) {
        val root: Path get() { requireLive(); return this@FileBetaGenesisRootCustodian.root }
        val request: BetaGenesisInstallRequest get() { requireLive(); return this@FileBetaGenesisRootCustodian.request }
        val protectedMarkerName: String get() { requireLive(); return BetaGenesisNamespace.MARKER }
        val alphaFinanceV5: Boolean get() { requireLive(); return platform?.isAlphaFinance==true && request.descriptor.schemaSetFingerprint==RealityAlphaFinanceFxSchemaV5.FINGERPRINT }
        val alphaFinanceV4: Boolean get() { requireLive(); return platform?.isAlphaFinance==true && request.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT) }
        val alphaFinanceV3: Boolean get() { requireLive(); return platform?.isAlphaFinance==true && request.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT) }
        val alphaFinanceV2: Boolean get() { requireLive(); return platform?.isAlphaFinance==true && request.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCommitmentSchemaV2.FINGERPRINT,RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT) }
        /** Fresh only: establish exact private child directory modes before sealing. */
        fun prepareFreshAndroidDirectories(vararg paths: Path) {
            requireLive()
            if (platform == null) return
            check(publishedSeal == null)
            val allowed = setOf(root.resolve("bootstrap"), root.resolve("bootstrap/active"),
                root.resolve("generations"), BetaGenesisSeal.stagePath(root, request))
            for (p in paths) {
                check(p in allowed && p.toRealPath() == p && Files.isDirectory(p, NOFOLLOW_LINKS) &&
                    Files.getOwner(p, NOFOLLOW_LINKS) == Files.getOwner(root, NOFOLLOW_LINKS))
                val before = Files.readAttributes(p, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey()
                Files.setPosixFilePermissions(p, privateDir)
                check(directory(p).fileKey == before)
                requireLive()
            }
        }

        fun requireLive() {
            check(activeStamp === stamp && activeThread === Thread.currentThread()) { "Genesis custody borrow expired or foreign thread" }
            requireCurrentDevOnly()
        }

        /** Only valid inside the once-only construction borrow. Recheck independent SQLite
         * readback and exact physical bytes rather than trusting a returned builder Result. */
        fun sealCompletedDev(source: String, closed: String, finished: Long, requireBuilderFence: () -> Unit): SealEvidence {
            requireLive()
            check(publishedSeal == null)
            requireBuilderFence()
            val header = BetaGenesisSeal.Header(source, closed, finished)
            val before = BetaGenesisSeal.capture(root, request, platform = platform)
            check(before.closedFingerprint() == closed)
            fun fence() {
                requireLive()
                requireBuilderFence()
                check(BetaGenesisSeal.capture(root, request, platform = platform) == before)
            }
            BetaGenesisEmptyStoreReadback.verifyProfile(BetaGenesisSeal.stagePath(root, request), request.operation.value, source, finished, ::fence,alphaFinanceV2,alphaFinanceV3,alphaFinanceV4,alphaFinanceV5)
            fence()
            check(BetaGenesisSeal.capture(root, request, sync = true, platform = platform) == before)
            fence()
            val prior = requireCurrentDevOnly()
            val encoded = BetaGenesisSeal.encode(prior.sha256, initial.physicalPrior(), request, header, before, key, platform)
            val anchorPin = directory(anchor)
            check(anchorPin.identity == initial.intent.anchorIdentity)
            writeNew(anchor, anchorPin, BetaGenesisSeal.RECORD, encoded, platform)
            val observed = readBound(anchor, anchorPin, BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
            check(MessageDigest.isEqual(encoded, observed.bytes))
            publishedSeal = observed
            fence()
            val verified = verifySealedState(parent, anchor, request, key, emptySet(), false, platform)
            check(verified.sealSha256 == BetaGenesisSeal.sha(encoded) && verified.closedFingerprint == closed)
            fence()
            return verified
        }

        fun quarantineAfterUnverifiedClose(cause: StoreCloseUnverified) {
            check(activeStamp === stamp && activeThread === Thread.currentThread())
            // Do not require still-valid path identities to retain an uncertain native resource.
            lease.quarantineAfterUnverifiedClose(cause)
        }
    }

    fun requireCurrentDevOnly(): PriorIntentEvidence = gate.withQuiescedMaterialWrites {
        lease.requireLive()
        val record = publishedSeal
        val observed = observe(parent, anchor, request, key, sealed = record != null, platform = platform)
        if (record != null) {
            val current = readBound(anchor, directory(anchor), BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
            check(current.pin == record.pin && MessageDigest.isEqual(current.bytes, record.bytes))
            BetaGenesisSeal.authenticate(current.bytes, observed.evidence.sha256, observed.physicalPrior(), request,
                BetaGenesisSeal.capture(root, request, platform = platform), key, platform)
        }
        check(observed.intent == initial.intent && observed.anchorRecord == initial.anchorRecord &&
            observed.marker == initial.marker && observed.evidence == initial.evidence) {
            "Genesis prior intent or physical custody changed"
        }
        observed.evidence
    }

    fun <T> withFreshStageBuild(block: (BuildScope) -> T): T = lease.withBorrowed(root, gate) {
        requireCurrentDevOnly()
        check(!started && names(root) == setOf(LOCK, BetaGenesisNamespace.MARKER)) {
            "Genesis construction cannot resume, duplicate or adopt a prior tree"
        }
        started = true
        val stamp = Any()
        activeStamp = stamp
        activeThread = Thread.currentThread()
        try {
            block(BuildScope(stamp)).also {
                requireCurrentDevOnly()
                checkNoPointerRecords(root)
            }
        } catch (failure: StoreCloseUnverified) {
            // A builder may already have retained this uncertainty; quarantine is idempotent.
            try { lease.quarantineAfterUnverifiedClose(failure) }
            catch (retentionFailure: Throwable) {
                if (retentionFailure !== failure) failure.addSuppressed(retentionFailure)
            }
            throw failure
        } finally {
            activeThread = null
            activeStamp = null
        }
    }

    override fun close() = lease.close()

    private data class DirPin(val identity: Sql16DevUnixIdentity, val fileKey: Any)
    private data class EntryPin(val fileKey: Any, val size: Long, val modified: FileTime, val identity: Sql16DevUnixIdentity)
    private data class EntryRead(val pin: EntryPin, val bytes: ByteArray)
    private data class Observation(
        val intent: BetaGenesisIntent, val anchorRecord: EntryPin, val marker: EntryPin, val evidence: PriorIntentEvidence,
    ) {
        fun physicalPrior(): String = listOf(anchorRecord, marker).joinToString(";") {
            "${it.identity.device}:${it.identity.inode}:${it.size}:${it.modified}"
        }
    }

    /** Internal first-pointer custody. The caller cannot obtain this context without an
     * original authenticated prior intent and seal, canonical parent/anchor and existing root lock. */
    internal class FirstPointerContext(
        val root: Path, val request: BetaGenesisInstallRequest, val sealIdentity: String,
        val platform: BetaGenesisAndroidPlatform?,
        val requireBound: (Boolean) -> Unit,
        val seal: (Set<String>, Boolean) -> SealEvidence,
        val readSelectionIntent: () -> ByteArray,
        val writeSelectionIntent: (ByteArray) -> Unit,
        val material: ((FileBetaGenesisFirstPointer.Evidence, BetaGenesisSeal.Snapshot, Sql16DevUnixIdentity, () -> Unit) -> BetaGenesisMaterialPin.Outcome)?,
        val snapshot: (Set<String>) -> BetaGenesisSeal.Snapshot,
        val historical: Boolean,
    )

    companion object {
        private const val LOCK = "finance9-dev-root.lock"
        private val privateDir = PosixFilePermissions.fromString("rwx------")
        private val privateFile = PosixFilePermissions.fromString("rw-------")

        /**
         * Explicit once-only creation. Both caller-owned private directories must preexist
         * empty and distinct. Any residue is a failure requiring a later recovery contract.
         */
        fun createFreshDev(
            privateParent: Path,
            privateAnchor: Path,
            expected: BetaGenesisInstallRequest,
            key: SecretKey,
            gate: SingleProcessMaterialWriteGate,
        ): FileBetaGenesisRootCustodian = createFresh(privateParent, privateAnchor, expected, key, gate, null)

        fun createFreshAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): FileBetaGenesisRootCustodian =
            createFresh(platform.parent, platform.anchor, platform.request, platform.key, gate, platform)

        fun createFreshAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform,
            gate: SingleProcessMaterialWriteGate): FileBetaGenesisRootCustodian =
            platform.protectedPlatform.let { createFresh(it.parent, it.anchor, it.request, it.key, gate, it) }

        private fun createFresh(privateParent: Path, privateAnchor: Path, expected: BetaGenesisInstallRequest,
            key: SecretKey, gate: SingleProcessMaterialWriteGate, platform: BetaGenesisAndroidPlatform?): FileBetaGenesisRootCustodian =
            gate.withQuiescedMaterialWrites {
            requirePlatform(privateParent, privateAnchor, expected, platform)
            val parent = privateParent
            val anchor = privateAnchor
            val parentPin = directory(parent)
            val anchorPin = directory(anchor)
            requireIndependent(parent, anchor)
            check(names(parent).isEmpty() && names(anchor).isEmpty()) { "Genesis caller directories are not fresh" }
            val root = parent.resolve(BetaGenesisNamespace.PREFIX + expected.installationId)
            check(Files.notExists(root, NOFOLLOW_LINKS))
            Files.createDirectory(root, PosixFilePermissions.asFileAttribute(privateDir))
            check(directory(parent) == parentPin && directory(anchor) == anchorPin)
            val rootPin = directory(root)
            writeNew(root, rootPin, BetaGenesisNamespace.MARKER, BetaGenesisNamespace.markerBytes, platform)
            forceDirectory(parent, parentPin, platform)
            check(directory(root) == rootPin && directory(anchor) == anchorPin)
            val lease = FileDevRootLease.acquire(root, gate)
            try {
                val intent = BetaGenesisIntent(expected, parent.toString(), anchor.toString(), root.toString(),
                    parentPin.identity, anchorPin.identity, rootPin.identity)
                val encoded = BetaGenesisIntentCodec.encode(intent, key, platform)
                lease.requireLive()
                check(directory(parent) == parentPin && directory(anchor) == anchorPin && directory(root) == rootPin)
                writeNew(anchor, anchorPin, BetaGenesisNamespace.INTENT, encoded, platform)
                forceDirectory(root, rootPin, platform)
                forceDirectory(parent, parentPin, platform)
                val observed = observe(parent, anchor, expected, key, platform = platform)
                check(observed.intent == intent && names(root) == setOf(LOCK, BetaGenesisNamespace.MARKER))
                lease.requireLive()
                FileBetaGenesisRootCustodian(parent, anchor, root, expected, key, gate, lease, observed, platform)
            } catch (failure: Throwable) {
                // No SQLite opened here. Preserve all partial marker/intent files, never replace.
                runCatching { lease.close() }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
        }

        /** Pure readback, NOT an owner or a way to resume creation. Requires independent expected request and key. */
        fun verifyExistingDev(
            privateParent: Path, privateAnchor: Path, expected: BetaGenesisInstallRequest, key: SecretKey,
        ): PriorIntentEvidence = observe(privateParent, privateAnchor, expected, key).evidence

        /** Pure readback of a never-active sealed candidate, not an admission or recovery writer.
         * No create, no delete, no reseal. Independent expected installation and key remain required. */
        fun verifySealedDev(privateParent: Path, privateAnchor: Path, expected: BetaGenesisInstallRequest, key: SecretKey): SealEvidence =
            verifySealedState(privateParent, privateAnchor, expected, key, emptySet(), false)

        fun verifySealedAndroidDev(platform: BetaGenesisAndroidPlatform): SealEvidence =
            verifySealedState(platform.parent, platform.anchor, platform.request, platform.key, emptySet(), false, platform)

        fun verifySealedAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform): SealEvidence =
            platform.protectedPlatform.let { verifySealedState(it.parent, it.anchor, it.request, it.key, emptySet(), false, it) }

        private fun verifySealedState(privateParent: Path, privateAnchor: Path, expected: BetaGenesisInstallRequest,
            key: SecretKey, activeNames: Set<String>, selectionIntent: Boolean, platform: BetaGenesisAndroidPlatform? = null,
            materialNames: Set<String> = emptySet()): SealEvidence {
            val prior = observe(privateParent, privateAnchor, expected, key, sealed = true, selectionIntent = selectionIntent, platform = platform, materialNames = materialNames)
            val anchorPin = directory(privateAnchor)
            check(anchorPin.identity == prior.intent.anchorIdentity)
            val record = readBound(privateAnchor, anchorPin, BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
            val root = prior.evidence.root
            val snapshot = BetaGenesisSeal.capture(root, expected, exactActiveNames = activeNames, platform = platform)
            val header = BetaGenesisSeal.authenticate(record.bytes, prior.evidence.sha256, prior.physicalPrior(), expected, snapshot, key, platform)
            fun fence() {
                val again = observe(privateParent, privateAnchor, expected, key, sealed = true, selectionIntent = selectionIntent, platform = platform, materialNames = materialNames)
                val seal = readBound(privateAnchor, anchorPin, BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
                check(again == prior && seal.pin == record.pin && MessageDigest.isEqual(seal.bytes, record.bytes))
                check(BetaGenesisSeal.capture(root, expected, exactActiveNames = activeNames, platform = platform) == snapshot)
            }
            BetaGenesisEmptyStoreReadback.verifyProfile(BetaGenesisSeal.stagePath(root, expected), expected.operation.value,
                header.source, header.finished, ::fence,platform?.isAlphaFinance==true && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCommitmentSchemaV2.FINGERPRINT,RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT),
                platform?.isAlphaFinance==true && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT),
                platform?.isAlphaFinance==true && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT),
                platform?.isAlphaFinance==true && expected.descriptor.schemaSetFingerprint==RealityAlphaFinanceFxSchemaV5.FINGERPRINT)
            fence()
            return SealEvidence(expected, root, prior.evidence.sha256, BetaGenesisSeal.sha(record.bytes),
                header.closed, header.source, header.finished)
        }

        internal fun <T> withFirstPointerCustody(parent: Path, anchor: Path, expected: BetaGenesisInstallRequest,
            key: SecretKey, gate: SingleProcessMaterialWriteGate, recovery: Boolean, platform: BetaGenesisAndroidPlatform? = null,
            materialMode: BetaGenesisMaterialPin.Mode = BetaGenesisMaterialPin.Mode.NONE,
            materialFault: (BetaGenesisMaterialPin.Fault) -> Unit = {},
            admissionFault: (BetaGenesisMaterialAdmission.Fault) -> Unit = {},
            runtimeBorrow: ((BetaGenesisReadMaterialScope) -> Unit)? = null,
            workspaceBorrow: ((BetaGenesisWorkspaceMaterialScope) -> Unit)? = null,
            financeBorrow: ((BetaGenesisFinanceMaterialScope) -> Unit)? = null,
            combinedPurchaseBorrow: ((BetaGenesisCombinedPurchaseMaterialScope) -> Unit)? = null,
            kitchenMenuBorrow: ((BetaGenesisKitchenMenuMaterialScope) -> Unit)? = null,
            stockReceiptBorrow: ((BetaGenesisStockReceiptMaterialScope) -> Unit)? = null,
            householdNeedsBorrow: ((BetaGenesisHouseholdNeedsMaterialScope) -> Unit)? = null,
            planningBorrow: ((BetaGenesisPlanningMaterialScope) -> Unit)? = null,
            bookmarkBorrow: ((BetaGenesisBookmarkMaterialScope) -> Unit)? = null,
            reminderNoticeBorrow: ((BetaGenesisReminderNoticeMaterialScope) -> Unit)? = null, block: (FirstPointerContext) -> T): T {
            val borrowCount = listOf(runtimeBorrow, workspaceBorrow, financeBorrow, combinedPurchaseBorrow, kitchenMenuBorrow, stockReceiptBorrow, householdNeedsBorrow, planningBorrow, bookmarkBorrow, reminderNoticeBorrow).count { it != null }
            check(borrowCount <= 1)
            check(borrowCount == 0 || materialMode == BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY)
            check(materialMode == BetaGenesisMaterialPin.Mode.NONE || (recovery && platform != null))
            val pinnedNames = setOf(BetaGenesisMaterialPin.RESERVATION, BetaGenesisMaterialPin.RECORD)
            val materialNames = when (materialMode) {
                BetaGenesisMaterialPin.Mode.VERIFY, BetaGenesisMaterialPin.Mode.RUNTIME_CREATE -> pinnedNames
                BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY -> pinnedNames + BetaGenesisMaterialAdmission.RECORD
                else -> emptySet()
            }
            val historical = materialMode == BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY
            val original = observe(parent, anchor, expected, key, sealed = true, selectionIntent = recovery, platform = platform, materialNames = materialNames)
            val anchorPin = directory(anchor)
            check(anchorPin.identity == original.intent.anchorIdentity)
            val originalSeal = readBound(anchor, anchorPin, BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
            val root = original.evidence.root
            val lease = FileDevRootLease.acquireExisting(root, gate)
            return lease.use {
                lease.withBorrowed(root, gate) {
                    var selection: EntryRead? = if (recovery)
                        readBound(anchor, anchorPin, FileBetaGenesisFirstPointer.INTENT, BetaGenesisIntentCodec.MAX_BYTES) else null
                    val materialRecords = materialNames.associateWith { readBound(anchor, anchorPin, it, BetaGenesisIntentCodec.MAX_BYTES) }.toMutableMap()
                    val borrowerThread = Thread.currentThread()
                    fun bound(selected: Boolean) {
                        check(Thread.currentThread() === borrowerThread)
                        lease.requireLive()
                        val now = observe(parent, anchor, expected, key, sealed = true, selectionIntent = selected, platform = platform, materialNames = materialRecords.keys)
                        check(now == original && directory(anchor) == anchorPin)
                        val seal = readBound(anchor, anchorPin, BetaGenesisSeal.RECORD, BetaGenesisIntentCodec.MAX_BYTES)
                        check(seal.pin == originalSeal.pin && MessageDigest.isEqual(seal.bytes, originalSeal.bytes))
                        if (selected) {
                            val old = checkNotNull(selection)
                            val current = readBound(anchor, anchorPin, FileBetaGenesisFirstPointer.INTENT, BetaGenesisIntentCodec.MAX_BYTES)
                            check(current.pin == old.pin && MessageDigest.isEqual(current.bytes, old.bytes))
                        } else check(selection == null)
                        for ((name, old) in materialRecords) {
                            val current = readBound(anchor, anchorPin, name, BetaGenesisIntentCodec.MAX_BYTES)
                            check(current.pin == old.pin && MessageDigest.isEqual(current.bytes, old.bytes))
                        }
                    }
                    fun historicalSnapshot(active: Set<String>): Pair<BetaGenesisSeal.Header, BetaGenesisSeal.Snapshot> {
                        check(historical && active == setOf(FileBetaGenesisFirstPointer.FINAL))
                        bound(true)
                        return BetaGenesisSeal.captureHistorical(root, expected, original.evidence.sha256,
                            original.physicalPrior(), originalSeal.bytes, checkNotNull(platform)).also { bound(true) }
                    }
                    fun snapshot(active: Set<String>): BetaGenesisSeal.Snapshot =
                        if (historical) historicalSnapshot(active).second
                        else BetaGenesisSeal.capture(root, expected, exactActiveNames = active, platform = platform)
                    fun tag(pin: EntryPin) = "${pin.identity.device}:${pin.identity.inode}:${pin.size}:${pin.modified}"
                    fun lockIdentity(): Sql16DevUnixIdentity {
                        lease.requireLive()
                        val path = root.resolve(LOCK)
                        val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
                        val u = Files.readAttributes(path, "unix:dev,ino,nlink", NOFOLLOW_LINKS)
                        check(a.isRegularFile && a.size() == 0L && (u.getValue("nlink") as Number).toLong() == 1L &&
                            Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(root, NOFOLLOW_LINKS) &&
                            Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() == a.fileKey())
                        lease.requireLive()
                        return Sql16DevUnixIdentity((u.getValue("dev") as Number).toLong(), (u.getValue("ino") as Number).toLong())
                    }
                    fun material(selected: FileBetaGenesisFirstPointer.Evidence, snapshot: BetaGenesisSeal.Snapshot,
                        pointer: Sql16DevUnixIdentity, validateFinal: () -> Unit): BetaGenesisMaterialPin.Outcome {
                        val android = checkNotNull(platform)
                        check(materialMode != BetaGenesisMaterialPin.Mode.NONE)
                        val lock = lockIdentity()
                        val history = BetaGenesisMaterialPin.History(selected, original.evidence.sha256, original.physicalPrior(),
                            tag(originalSeal.pin), tag(checkNotNull(selection).pin), lock, pointer, snapshot)
                        fun fence() {
                            bound(true); validateFinal(); check(lockIdentity() == lock); bound(true)
                        }
                        fun create(name: String, reservationHash: String?): EntryRead {
                            fence()
                            val result = writeMaterialNew(anchor, anchorPin, name, android,
                                { if (name == BetaGenesisMaterialPin.RECORD) materialFault(BetaGenesisMaterialPin.Fault.AFTER_PIN_CREATE) },
                                { own -> BetaGenesisMaterialPin.encode(android, history, own, reservationHash) })
                            materialRecords[name] = result
                            fence()
                            return result
                        }
                        fence()
                        val reservation = if (materialMode == BetaGenesisMaterialPin.Mode.CREATE) {
                            materialFault(BetaGenesisMaterialPin.Fault.BEFORE_RESERVATION)
                            create(BetaGenesisMaterialPin.RESERVATION, null).also {
                                materialFault(BetaGenesisMaterialPin.Fault.AFTER_RESERVATION)
                            }
                        } else materialRecords.getValue(BetaGenesisMaterialPin.RESERVATION)
                        BetaGenesisMaterialPin.authenticate(reservation.bytes, android, history, reservation.pin.identity, null)
                        val reservationHash = BetaGenesisSeal.sha(reservation.bytes)
                        val record = if (materialMode == BetaGenesisMaterialPin.Mode.CREATE) {
                            create(BetaGenesisMaterialPin.RECORD, reservationHash).also {
                                materialFault(BetaGenesisMaterialPin.Fault.AFTER_DURABLE_PIN)
                            }
                        } else materialRecords.getValue(BetaGenesisMaterialPin.RECORD)
                        BetaGenesisMaterialPin.authenticate(record.bytes, android, history, record.pin.identity, reservationHash)
                        fence()
                        val material = BetaGenesisMaterialPin.Evidence(expected, selected.pointer, android.identitySha256,
                            selected.sealSha256, reservationHash, BetaGenesisSeal.sha(record.bytes))
                        if (materialMode != BetaGenesisMaterialPin.Mode.RUNTIME_CREATE && !historical)
                            return BetaGenesisMaterialPin.Outcome(material)
                        val stage = BetaGenesisSeal.stagePath(root, expected)
                        val phase: EntryRead
                        val schemas: Map<String, String>
                        val alphaV5=android.isAlphaFinance && expected.descriptor.schemaSetFingerprint==RealityAlphaFinanceFxSchemaV5.FINGERPRINT
                        val alphaV4=android.isAlphaFinance && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT)
                        val alphaV3=android.isAlphaFinance && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT)
                        val alphaV2=android.isAlphaFinance && expected.descriptor.schemaSetFingerprint in setOf(RealityAlphaFinanceCommitmentSchemaV2.FINGERPRINT,RealityAlphaFinanceProtectionSchemaV3.FINGERPRINT,RealityAlphaFinanceCreditSchemaV4.FINGERPRINT,RealityAlphaFinanceFxSchemaV5.FINGERPRINT)
                        if (historical) {
                            // Authenticate original phase before ANY read-only SQLite connection.
                            phase = materialRecords.getValue(BetaGenesisMaterialAdmission.RECORD)
                            schemas = BetaGenesisMaterialAdmission.authenticate(phase.bytes, android, material, phase.pin.identity)
                            fence()
                            check(BetaGenesisEmptyStoreReadback.verifyMaterialSchemaProfile(stage, pristine = false, requireMaterialIdentity = ::fence,alphaFinanceV2=alphaV2,alphaFinanceV3=alphaV3,alphaFinanceV4=alphaV4,alphaFinanceV5=alphaV5) == schemas) {
                                "Mutable material schema identity changed"
                            }
                        } else {
                            check(materialMode == BetaGenesisMaterialPin.Mode.RUNTIME_CREATE)
                            schemas = BetaGenesisEmptyStoreReadback.verifyMaterialSchemaProfile(stage, pristine = true, requireMaterialIdentity = ::fence,alphaFinanceV2=alphaV2,alphaFinanceV3=alphaV3,alphaFinanceV4=alphaV4,alphaFinanceV5=alphaV5)
                            fence()
                            admissionFault(BetaGenesisMaterialAdmission.Fault.BEFORE_CREATE)
                            fence()
                            phase = writeMaterialNew(anchor, anchorPin, BetaGenesisMaterialAdmission.RECORD, android,
                                { admissionFault(BetaGenesisMaterialAdmission.Fault.AFTER_CREATE) },
                                { own -> BetaGenesisMaterialAdmission.encode(android, material, own, schemas) })
                            materialRecords[BetaGenesisMaterialAdmission.RECORD] = phase
                            fence()
                            admissionFault(BetaGenesisMaterialAdmission.Fault.AFTER_DURABLE)
                            check(BetaGenesisMaterialAdmission.authenticate(phase.bytes, android, material, phase.pin.identity) == schemas)
                        }
                        fence()
                        val evidence = BetaGenesisMaterialAdmission.Evidence(material, BetaGenesisSeal.sha(phase.bytes), schemas.toMap())
                        if (runtimeBorrow != null) {
                            val scope = BetaGenesisReadMaterialScope(stage, gate, evidence, ::fence) { cause ->
                                lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                runtimeBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (workspaceBorrow != null) {
                            val scope = BetaGenesisWorkspaceMaterialScope(stage.resolve(GenerationStoreFiles.WORKSPACE),
                                gate, evidence, ::fence) { cause -> lease.quarantineAfterUnverifiedClose(cause) }
                            try {
                                scope.requireLive()
                                workspaceBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (financeBorrow != null) {
                            fence()
                            val challenge = if (android.isAlphaFinance)
                                lease.prepareAlphaFinanceRealityChallenge(gate, expected.installationId,
                                    selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                    material.materialPinSha256)
                            else lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisFinanceMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                financeBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (planningBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisPlanningMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                planningBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (combinedPurchaseBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisCombinedPurchaseMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                combinedPurchaseBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (kitchenMenuBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisKitchenMenuMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                kitchenMenuBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (stockReceiptBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisStockReceiptMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                stockReceiptBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (householdNeedsBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaRealityChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaRealityWitness(gate, challenge, signature)
                            val scope = BetaGenesisHouseholdNeedsMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                householdNeedsBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (bookmarkBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaAuxiliaryChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaAuxiliaryWitness(gate, challenge, signature)
                            val scope = BetaGenesisBookmarkMaterialScope(stage.resolve(GenerationStoreFiles.WORKSPACE), gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                bookmarkBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        if (reminderNoticeBorrow != null) {
                            fence()
                            val challenge = lease.prepareBetaAuxiliaryChallenge(gate, expected.installationId,
                                selected.pointer.generationId.value, selected.pointer.sequence, evidence.phaseSha256,
                                material.materialPinSha256)
                            val signature = javax.crypto.Mac.getInstance("HmacSHA256").apply { init(android.key) }
                                .doFinal(challenge.bytesToAuthenticate())
                            val witness = lease.issueBetaAuxiliaryWitness(gate, challenge, signature)
                            val scope = BetaGenesisReminderNoticeMaterialScope(stage, gate, evidence, witness, ::fence) {
                                cause -> lease.quarantineAfterUnverifiedClose(cause)
                            }
                            try {
                                scope.requireLive()
                                reminderNoticeBorrow(scope)
                                scope.requireLive()
                            } finally { scope.invalidate() }
                        }
                        return BetaGenesisMaterialPin.Outcome(material, evidence)
                    }
                    try {
                        bound(recovery)
                        val pin = originalSeal.pin
                        val context = FirstPointerContext(root, expected,
                            "${pin.identity.device}:${pin.identity.inode}:${pin.size}:${pin.modified}",
                            platform, ::bound,
                            { active, selected ->
                                bound(selected)
                                if (historical) {
                                    check(selected)
                                    val header = historicalSnapshot(active).first
                                    SealEvidence(expected, root, original.evidence.sha256, BetaGenesisSeal.sha(originalSeal.bytes),
                                        header.closed, header.source, header.finished)
                                } else verifySealedState(parent, anchor, expected, key, active, selected, platform, materialRecords.keys).also { bound(selected) }
                            },
                            { bound(true); checkNotNull(selection).bytes.clone() },
                            { bytes ->
                                bound(false)
                                writeNew(anchor, anchorPin, FileBetaGenesisFirstPointer.INTENT, bytes, platform)
                                selection = readBound(anchor, anchorPin, FileBetaGenesisFirstPointer.INTENT, BetaGenesisIntentCodec.MAX_BYTES)
                                check(MessageDigest.isEqual(checkNotNull(selection).bytes, bytes))
                                bound(true)
                            }, if (materialMode == BetaGenesisMaterialPin.Mode.NONE) null else ::material, ::snapshot, historical)
                        block(context)
                    } catch (failure: Throwable) {
                        val pending = java.util.ArrayDeque<Throwable>()
                        val seen = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Throwable, Boolean>())
                        pending.add(failure)
                        while (pending.isNotEmpty()) {
                            val e = pending.removeFirst()
                            if (!seen.add(e)) continue
                            if (e is StoreCloseUnverified) {
                                try { lease.quarantineAfterUnverifiedClose(e) }
                                catch (retention: Throwable) { if (retention !== failure) failure.addSuppressed(retention) }
                                break
                            }
                            e.cause?.let { pending.add(it) }
                            e.suppressed.forEach { pending.add(it) }
                        }
                        throw failure
                    }
                }
            }
        }

        private fun requirePlatform(parent: Path, anchor: Path, request: BetaGenesisInstallRequest, platform: BetaGenesisAndroidPlatform?) {
            if (platform == null) requireLinuxDev() else platform.requireCurrent(parent, anchor, request)
        }

        private fun requireLinuxDev() {
            check(System.getProperty("os.name") == "Linux" &&
                System.getProperty("java.specification.version") == "21" &&
                !System.getProperty("java.vm.name").contains("Dalvik", ignoreCase = true)) {
                "Genesis custody B1 is Linux JDK21 DEV only"
            }
        }

        private fun requireIndependent(parent: Path, anchor: Path) {
            check(parent != anchor && !parent.startsWith(anchor) && !anchor.startsWith(parent) &&
                Files.getOwner(parent, NOFOLLOW_LINKS) == Files.getOwner(anchor, NOFOLLOW_LINKS)) {
                "Genesis requires separate private parent and independently supplied anchor"
            }
        }

        private fun observe(parent: Path, anchor: Path, expected: BetaGenesisInstallRequest, key: SecretKey, sealed: Boolean = false,
            selectionIntent: Boolean = false, platform: BetaGenesisAndroidPlatform? = null,
            materialNames: Set<String> = emptySet()): Observation {
            check(!selectionIntent || sealed)
            check(materialNames.isEmpty() || (platform != null && sealed && selectionIntent &&
                materialNames in setOf(setOf(BetaGenesisMaterialPin.RESERVATION), setOf(BetaGenesisMaterialPin.RESERVATION, BetaGenesisMaterialPin.RECORD),
                    setOf(BetaGenesisMaterialPin.RESERVATION, BetaGenesisMaterialPin.RECORD, BetaGenesisMaterialAdmission.RECORD))))
            requirePlatform(parent, anchor, expected, platform)
            val parentPin = directory(parent)
            val anchorPin = directory(anchor)
            requireIndependent(parent, anchor)
            val root = parent.resolve(BetaGenesisNamespace.PREFIX + expected.installationId)
            check(names(parent) == setOf(root.fileName.toString()) && names(anchor) == (setOf(BetaGenesisNamespace.INTENT) +
                (if (sealed) setOf(BetaGenesisSeal.RECORD) else emptySet()) +
                (if (selectionIntent) setOf(FileBetaGenesisFirstPointer.INTENT) else emptySet()) + materialNames))
            val rootPin = directory(root)
            check(Files.getOwner(root, NOFOLLOW_LINKS) == Files.getOwner(parent, NOFOLLOW_LINKS))
            val marker = readBound(root, rootPin, BetaGenesisNamespace.MARKER, BetaGenesisNamespace.markerBytes.size)
            check(MessageDigest.isEqual(marker.bytes, BetaGenesisNamespace.markerBytes)) { "Genesis denial marker malformed" }
            val record = readBound(anchor, anchorPin, BetaGenesisNamespace.INTENT, BetaGenesisIntentCodec.MAX_BYTES)
            val expectedIntent = BetaGenesisIntent(expected, parent.toString(), anchor.toString(), root.toString(),
                parentPin.identity, anchorPin.identity, rootPin.identity)
            val actual = BetaGenesisIntentCodec.authenticatedDecode(record.bytes, expectedIntent, key, platform)
            check(directory(parent) == parentPin && directory(anchor) == anchorPin && directory(root) == rootPin)
            platform?.requireCurrent(parent, anchor, expected)
            return Observation(actual, record.pin, marker.pin, PriorIntentEvidence(expected, root,
                MessageDigest.getInstance("SHA-256").digest(record.bytes).joinToString("") { "%02x".format(it) }))
        }

        private fun directory(path: Path): DirPin {
            check(path == path.toAbsolutePath().normalize() && path.toRealPath() == path)
            val attrs = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(attrs.isDirectory && Files.getPosixFilePermissions(path, NOFOLLOW_LINKS) == privateDir)
            val unix = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
            val id = Sql16DevUnixIdentity((unix.getValue("dev") as Number).toLong(), (unix.getValue("ino") as Number).toLong())
            check(Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() == attrs.fileKey())
            return DirPin(id, checkNotNull(attrs.fileKey()))
        }

        private fun names(path: Path): Set<String> =
            Files.newDirectoryStream(path).use { stream -> stream.map { it.fileName.toString() }.toSet() }

        private fun requireBound(dir: SecureDirectoryStream<Path>, path: Path, pin: DirPin) {
            val attrs = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
            check(attrs.isDirectory && attrs.fileKey() == pin.fileKey && directory(path) == pin) { "Genesis directory replaced" }
        }

        private fun entryPin(dir: SecureDirectoryStream<Path>, directory: Path, leaf: Path): EntryPin {
            val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
            val path = directory.resolve(leaf)
            val b = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
            check(a.isRegularFile && !a.isSymbolicLink && b.isRegularFile && b.fileKey() == a.fileKey() &&
                (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == 1L &&
                Files.getPosixFilePermissions(path, NOFOLLOW_LINKS) == privateFile &&
                Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(directory, NOFOLLOW_LINKS))
            val unix = Files.readAttributes(path, "unix:dev,ino", NOFOLLOW_LINKS)
            check(Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey() == a.fileKey())
            val id = Sql16DevUnixIdentity((unix.getValue("dev") as Number).toLong(), (unix.getValue("ino") as Number).toLong())
            return EntryPin(checkNotNull(a.fileKey()), a.size(), a.lastModifiedTime(), id)
        }

        private fun readBound(path: Path, pin: DirPin, name: String, max: Int): EntryRead {
            Files.newDirectoryStream(path).use { raw ->
                check(raw is SecureDirectoryStream<*>) { "No insecure directory fallback" }
                @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
                requireBound(dir, path, pin)
                val leaf = Path.of(name)
                val before = entryPin(dir, path, leaf)
                check(before.size in 1..max.toLong())
                val bytes = dir.newByteChannel(leaf, setOf<OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                    check(ch.size() == before.size)
                    val buffer = ByteBuffer.allocate(before.size.toInt())
                    while (buffer.hasRemaining()) check(ch.read(buffer) > 0)
                    check(ch.read(ByteBuffer.allocate(1)) == -1 && ch.size() == before.size)
                    buffer.array()
                }
                requireBound(dir, path, pin)
                check(entryPin(dir, path, leaf) == before)
                return EntryRead(before, bytes)
            }
        }

        private fun writeNew(path: Path, pin: DirPin, name: String, bytes: ByteArray, platform: BetaGenesisAndroidPlatform? = null) {
            check(bytes.isNotEmpty() && bytes.size <= BetaGenesisIntentCodec.MAX_BYTES)
            Files.newDirectoryStream(path).use { raw ->
                check(raw is SecureDirectoryStream<*>)
                @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
                requireBound(dir, path, pin)
                val leaf = Path.of(name)
                dir.newByteChannel(leaf, setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
                    PosixFilePermissions.asFileAttribute(privateFile)).use { ch ->
                    check(ch is FileChannel)
                    val buffer = ByteBuffer.wrap(bytes)
                    while (buffer.hasRemaining()) check(ch.write(buffer) > 0)
                    ch.force(true)
                }
                requireBound(dir, path, pin)
                check(entryPin(dir, path, leaf).size == bytes.size.toLong())
            }
            forceDirectory(path, pin, platform)
            check(MessageDigest.isEqual(readBound(path, pin, name, bytes.size).bytes, bytes))
        }

        /** CREATE_NEW only. Bind the record's own inode before authenticating bytes,
         * retain even an empty/partial file on failure; never attempt a replacement. */
        private fun writeMaterialNew(path: Path, pin: DirPin, name: String, platform: BetaGenesisAndroidPlatform,
            afterCreate: () -> Unit, encode: (Sql16DevUnixIdentity) -> ByteArray): EntryRead {
            check(name in setOf(BetaGenesisMaterialPin.RESERVATION, BetaGenesisMaterialPin.RECORD, BetaGenesisMaterialAdmission.RECORD))
            lateinit var bytes: ByteArray
            lateinit var created: EntryPin
            Files.newDirectoryStream(path).use { raw ->
                check(raw is SecureDirectoryStream<*>)
                @Suppress("UNCHECKED_CAST") val dir = raw as SecureDirectoryStream<Path>
                requireBound(dir, path, pin)
                val leaf = Path.of(name)
                dir.newByteChannel(leaf, setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
                    PosixFilePermissions.asFileAttribute(privateFile)).use { ch ->
                    check(ch is FileChannel)
                    created = entryPin(dir, path, leaf)
                    check(created.size == 0L && ch.size() == 0L)
                    afterCreate()
                    check(entryPin(dir, path, leaf) == created)
                    bytes = encode(created.identity)
                    check(bytes.size in 1..BetaGenesisIntentCodec.MAX_BYTES)
                    val buffer = ByteBuffer.wrap(bytes)
                    while (buffer.hasRemaining()) check(ch.write(buffer) > 0)
                    ch.force(true)
                    requireBound(dir, path, pin)
                    val written = entryPin(dir, path, leaf)
                    check(written.identity == created.identity && written.fileKey == created.fileKey &&
                        written.size == bytes.size.toLong())
                }
            }
            forceDirectory(path, pin, platform)
            return readBound(path, pin, name, BetaGenesisIntentCodec.MAX_BYTES).also {
                check(it.pin.identity == created.identity && it.pin.fileKey == created.fileKey &&
                    MessageDigest.isEqual(bytes, it.bytes))
            }
        }

        private fun forceDirectory(path: Path, pin: DirPin, platform: BetaGenesisAndroidPlatform? = null) {
            check(directory(path) == pin)
            syncGenesisDirectory(path, pin.identity, platform)
            check(directory(path) == pin)
        }

        private fun checkNoPointerRecords(root: Path) {
            val bootstrap = root.resolve("bootstrap")
            if (Files.notExists(bootstrap, NOFOLLOW_LINKS)) return
            check(Files.isDirectory(bootstrap, NOFOLLOW_LINKS) && bootstrap.toRealPath() == bootstrap)
            val active = bootstrap.resolve("active")
            if (Files.notExists(active, NOFOLLOW_LINKS)) return
            check(Files.isDirectory(active, NOFOLLOW_LINKS) && active.toRealPath() == active && names(active).isEmpty())
        }
    }
}
