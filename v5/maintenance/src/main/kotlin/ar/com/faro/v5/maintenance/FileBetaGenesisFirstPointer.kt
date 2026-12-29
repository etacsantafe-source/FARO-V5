package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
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
import java.nio.file.attribute.PosixFilePermissions
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * R3-B2b: first pointer only in a private, sealed Linux/JDK21 DEV root.
 * The selection is parked, NEVER a domain grant or runtime admission.
 * Reconciliation cannot build or reseal a root. Keep unknown residue intact.
 */
object FileBetaGenesisFirstPointer {
    internal const val INTENT = "beta-genesis-first-pointer-intent-v1.bin"
    internal const val TEMP = ".beta-first-pointer-v1.tmp"
    internal const val FINAL = "active-00000000000000000001.bin"
    private const val DOMAIN = "FARO_BETA_GENESIS_FIRST_POINTER_LINUX_DEV_V1"
    private val privateFile = PosixFilePermissions.fromString("rw-------")

    enum class FixturePoint { BEFORE_INTENT, AFTER_INTENT, AFTER_LINK, AFTER_UNLINK }
    data class Evidence(
        val request: BetaGenesisInstallRequest, val pointer: ActiveGenerationPointer,
        val sealSha256: String, val publicationIntentSha256: String,
    )
    private data class FilePin(val physical: Sql16DevUnixIdentity, val key: Any, val size: Long, val modified: String)
    private val tempOnly = setOf(TEMP)
    private val both = setOf(TEMP, FINAL)
    private val finalOnly = setOf(FINAL)

    /** Separate entry: refuse even a valid existing selection. Recovery uses recoverDev. */
    fun selectDev(parent: Path, anchor: Path, expected: BetaGenesisInstallRequest, key: SecretKey,
        gate: SingleProcessMaterialWriteGate, fixtureFault: (FixturePoint) -> Unit = {}): Evidence =
        FileBetaGenesisRootCustodian.withFirstPointerCustody(parent, anchor, expected, key, gate, false) {
            execute(it, key, recovery = false, fixtureFault = fixtureFault)
        }

    /** No creation of a new intent or temp; only finish a proven original publication. */
    fun recoverDev(parent: Path, anchor: Path, expected: BetaGenesisInstallRequest, key: SecretKey,
        gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisRootCustodian.withFirstPointerCustody(parent, anchor, expected, key, gate, true) {
            execute(it, key, recovery = true, fixtureFault = {})
        }

    fun selectAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        selectAndroidDevForTest(platform, gate) {}

    internal fun selectAndroidDevForTest(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        fixtureFault: (FixturePoint) -> Unit): Evidence =
        FileBetaGenesisRootCustodian.withFirstPointerCustody(platform.parent, platform.anchor, platform.request, platform.key, gate, false, platform) {
            execute(it, platform.key, recovery = false, fixtureFault = fixtureFault)
        }

    fun recoverAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        FileBetaGenesisRootCustodian.withFirstPointerCustody(platform.parent, platform.anchor, platform.request, platform.key, gate, true, platform) {
            execute(it, platform.key, recovery = true, fixtureFault = {})
        }

    fun selectAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        selectAndroidAlphaFinanceForTest(platform, gate) {}

    internal fun selectAndroidAlphaFinanceForTest(platform: BetaGenesisAlphaFinancePlatform,
        gate: SingleProcessMaterialWriteGate, fixtureFault: (FixturePoint) -> Unit): Evidence =
        selectAndroidDevForTest(platform.protectedPlatform, gate, fixtureFault)

    fun recoverAndroidAlphaFinance(platform: BetaGenesisAlphaFinancePlatform, gate: SingleProcessMaterialWriteGate): Evidence =
        platform.protectedPlatform.let { bound ->
            FileBetaGenesisRootCustodian.withFirstPointerCustody(bound.parent, bound.anchor, bound.request, bound.key, gate, true, bound) {
                execute(it, bound.key, recovery = true, fixtureFault = {})
            }
        }

    /** Final-only material certification cannot resolve a temp-only or unknown publication.
     * The callback never leaves this synchronous, original authenticated lease. */
    internal fun materialAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        mode: BetaGenesisMaterialPin.Mode, fault: (BetaGenesisMaterialPin.Fault) -> Unit): BetaGenesisMaterialPin.Evidence =
        withMaterial(platform, gate, mode, fault, {}).pin

    internal fun admissionAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        mode: BetaGenesisMaterialPin.Mode, fault: (BetaGenesisMaterialAdmission.Fault) -> Unit): BetaGenesisMaterialAdmission.Evidence {
        check(mode == BetaGenesisMaterialPin.Mode.RUNTIME_CREATE || mode == BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY)
        return checkNotNull(withMaterial(platform, gate, mode, {}, fault).phase)
    }

    internal fun borrowAndroidDev(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        block: (BetaGenesisReadMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, block)
    }

    internal fun borrowWorkspaceMutationAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisWorkspaceMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, workspaceBorrow = block)
    }

    internal fun borrowFinanceAccountAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisFinanceMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, financeBorrow = block)
    }

    internal fun borrowPlanningCreateAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisPlanningMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, planningBorrow = block)
    }

    internal fun borrowCombinedPurchaseAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisCombinedPurchaseMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, combinedPurchaseBorrow = block)
    }

    internal fun borrowKitchenMenuAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisKitchenMenuMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, kitchenMenuBorrow = block)
    }

    internal fun borrowStockReceiptAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisStockReceiptMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, stockReceiptBorrow = block)
    }

    internal fun borrowHouseholdNeedsAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisHouseholdNeedsMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, householdNeedsBorrow = block)
    }

    internal fun borrowBookmarksAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisBookmarkMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, bookmarkBorrow = block)
    }

    internal fun borrowReminderNoticeAndroidDev(platform: BetaGenesisAndroidPlatform,
        gate: SingleProcessMaterialWriteGate, block: (BetaGenesisReminderNoticeMaterialScope) -> Unit) {
        withMaterial(platform, gate, BetaGenesisMaterialPin.Mode.RUNTIME_VERIFY, {}, {}, reminderNoticeBorrow = block)
    }

    private fun withMaterial(platform: BetaGenesisAndroidPlatform, gate: SingleProcessMaterialWriteGate,
        mode: BetaGenesisMaterialPin.Mode, fault: (BetaGenesisMaterialPin.Fault) -> Unit,
        admissionFault: (BetaGenesisMaterialAdmission.Fault) -> Unit,
        runtimeBorrow: ((BetaGenesisReadMaterialScope) -> Unit)? = null,
        workspaceBorrow: ((BetaGenesisWorkspaceMaterialScope) -> Unit)? = null,
        financeBorrow: ((BetaGenesisFinanceMaterialScope) -> Unit)? = null,
        combinedPurchaseBorrow: ((BetaGenesisCombinedPurchaseMaterialScope) -> Unit)? = null,
        kitchenMenuBorrow: ((BetaGenesisKitchenMenuMaterialScope) -> Unit)? = null,
        stockReceiptBorrow: ((BetaGenesisStockReceiptMaterialScope) -> Unit)? = null,
        householdNeedsBorrow: ((BetaGenesisHouseholdNeedsMaterialScope) -> Unit)? = null,
        planningBorrow: ((BetaGenesisPlanningMaterialScope) -> Unit)? = null,
        bookmarkBorrow: ((BetaGenesisBookmarkMaterialScope) -> Unit)? = null,
        reminderNoticeBorrow: ((BetaGenesisReminderNoticeMaterialScope) -> Unit)? = null): BetaGenesisMaterialPin.Outcome =
        FileBetaGenesisRootCustodian.withFirstPointerCustody(platform.parent, platform.anchor, platform.request,
            platform.key, gate, true, platform, mode, fault, admissionFault, runtimeBorrow, workspaceBorrow, financeBorrow, combinedPurchaseBorrow, kitchenMenuBorrow, stockReceiptBorrow, householdNeedsBorrow, planningBorrow, bookmarkBorrow, reminderNoticeBorrow) { context ->
            var material: BetaGenesisMaterialPin.Outcome? = null
            execute(context, platform.key, recovery = true, fixtureFault = {}, finalMaterial = { material = it })
            checkNotNull(material)
        }

    private fun execute(context: FileBetaGenesisRootCustodian.FirstPointerContext, key: SecretKey, recovery: Boolean,
        fixtureFault: (FixturePoint) -> Unit,
        finalMaterial: ((BetaGenesisMaterialPin.Outcome) -> Unit)? = null): Evidence {
        val root = context.root
        val platform = context.platform
        val active = root.resolve("bootstrap/active")
        val pointer = ActiveGenerationPointer(1L, context.request.descriptor.generationId)
        val payload = ActiveGenerationPointerCodec.encode(pointer)
        val initialNames = names(active)
        if (finalMaterial != null) check(recovery && platform != null && initialNames == finalOnly && context.material != null)
        else check(context.material == null)
        check(if (recovery) initialNames in (if (platform == null) setOf(tempOnly, both, finalOnly) else setOf(tempOnly, finalOnly)) else initialNames.isEmpty()) {
            "Genesis first-pointer namespace contains unknown residue"
        }
        val seal = context.seal(initialNames, recovery)
        val pins = context.snapshot(initialNames).directories
        val rootPin = pins.getValue("root")
        val bootPin = pins.getValue("bootstrap")
        val activePin = pins.getValue("active")
        Files.newDirectoryStream(root).use { raw ->
            check(raw is SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST") val rooted = raw as SecureDirectoryStream<Path>
            rooted.newDirectoryStream(Path.of("bootstrap"), NOFOLLOW_LINKS).use { boot ->
                boot.newDirectoryStream(Path.of("active"), NOFOLLOW_LINKS).use { dir ->
                    fun bound(expectedNames: Set<String>, selected: Boolean) {
                        context.requireBound(selected)
                        checkDirectory(rooted, root, rootPin)
                        checkDirectory(boot, root.resolve("bootstrap"), bootPin)
                        checkDirectory(dir, active, activePin)
                        check(names(active) == expectedNames)
                    }
                    fun verifySeal(expectedNames: Set<String>, selected: Boolean) {
                        bound(expectedNames, selected)
                        check(context.seal(expectedNames, selected) == seal)
                        bound(expectedNames, selected)
                    }
                    fun read(name: String, expectedNames: Set<String>, selected: Boolean, links: Long, sync: Boolean = false): FilePin {
                        bound(expectedNames, selected)
                        val leaf = Path.of(name)
                        val before = filePin(dir, active, leaf, links)
                        check(before.size == payload.size.toLong())
                        dir.newByteChannel(leaf, setOf<OpenOption>(READ, NOFOLLOW_LINKS)).use { ch ->
                            val buffer = ByteBuffer.allocate(payload.size)
                            check(ch.size() == payload.size.toLong())
                            while (buffer.hasRemaining()) check(ch.read(buffer) > 0)
                            check(ch.read(ByteBuffer.allocate(1)) == -1 && MessageDigest.isEqual(buffer.array(), payload))
                            check(ActiveGenerationPointerCodec.decode(buffer.array()) == pointer)
                            if (sync) { check(ch is FileChannel); ch.force(true) }
                        }
                        bound(expectedNames, selected)
                        check(filePin(dir, active, leaf, links) == before)
                        return before
                    }
                    fun syncDir(expectedNames: Set<String>, selected: Boolean) {
                        bound(expectedNames, selected)
                        syncGenesisDirectory(active, activePin.id, platform)
                        bound(expectedNames, selected)
                    }
                    fun pinFor(state: Set<String>, selected: Boolean): FilePin = when (state) {
                        tempOnly -> read(TEMP, state, selected, 1)
                        both -> read(TEMP, state, selected, 2).also { check(read(FINAL, state, selected, 2) == it) }
                        finalOnly -> read(FINAL, state, selected, 1)
                        else -> error("Unknown pointer state")
                    }
                    var state = initialNames
                    val originalPin: FilePin
                    val intentBytes: ByteArray
                    if (!recovery) {
                        verifySeal(emptySet(), false)
                        dir.newByteChannel(Path.of(TEMP), setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
                            PosixFilePermissions.asFileAttribute(privateFile)).use { ch ->
                            check(ch is FileChannel)
                            val buffer = ByteBuffer.wrap(payload)
                            while (buffer.hasRemaining()) check(ch.write(buffer) > 0)
                            ch.force(true)
                        }
                        state = tempOnly
                        originalPin = pinFor(state, false)
                        syncDir(state, false)
                        verifySeal(state, false)
                        fixtureFault(FixturePoint.BEFORE_INTENT)
                        check(pinFor(state, false) == originalPin)
                        verifySeal(state, false)
                        intentBytes = encode(context, seal, pins, originalPin, payload, key)
                        context.writeSelectionIntent(intentBytes)
                        fixtureFault(FixturePoint.AFTER_INTENT)
                    } else {
                        // Authenticate the original immutable intent before any mutation,
                        // including when final already exists and only readback is needed.
                        originalPin = pinFor(state, true)
                        intentBytes = context.readSelectionIntent()
                    }

                    fun verifiedState(expectedNames: Set<String>) {
                        val actualIntent = context.readSelectionIntent()
                        check(MessageDigest.isEqual(actualIntent, intentBytes))
                        val pin = pinFor(expectedNames, true)
                        check(pin == originalPin)
                        check(MessageDigest.isEqual(intentBytes, encode(context, seal, pins, pin, payload, key))) {
                            "First-pointer intent does not authenticate the surviving original inode and full pointer"
                        }
                        verifySeal(expectedNames, true)
                        check(pinFor(expectedNames, true) == originalPin)
                    }
                    verifiedState(state)
                    if (state == tempOnly) {
                        // Existing no-replace link edge, restricted to cooperative private Linux
                        // root writers; never ATOMIC_MOVE over a destination. Keep uncertainty.
                        check(pinFor(state, true) == originalPin)
                        check(Files.notExists(active.resolve(FINAL), NOFOLLOW_LINKS))
                        if (platform == null) {
                            Files.createLink(active.resolve(FINAL), active.resolve(TEMP))
                            state = both
                            fixtureFault(FixturePoint.AFTER_LINK)
                        } else {
                            platform.publish(active, activePin.id, originalPin.physical)
                            state = finalOnly
                            fixtureFault(FixturePoint.AFTER_UNLINK)
                        }
                        verifiedState(state)
                    }
                    if (state == both) {
                        check(platform == null)
                        check(read(FINAL, state, true, 2, sync = true) == originalPin)
                        syncDir(state, true) // durable final before unlinking the sole known temp
                        verifiedState(state)
                        dir.deleteFile(Path.of(TEMP))
                        state = finalOnly
                        fixtureFault(FixturePoint.AFTER_UNLINK)
                    }
                    check(state == finalOnly)
                    check(read(FINAL, state, true, 1, sync = !context.historical) == originalPin)
                    if (!context.historical) syncDir(state, true)
                    verifiedState(state)
                    val observed = checkNotNull(FileSql16DevTypedCoreRecordsReader(root).readPointerWithIdentity())
                    check(observed.pointer == pointer && observed.identity.fileKey == originalPin.key &&
                        observed.identity.bootstrapKey == bootPin.key && observed.identity.directoryKey == activePin.key)
                    verifiedState(state)
                    val evidence = Evidence(context.request, pointer, seal.sealSha256, BetaGenesisSeal.sha(intentBytes))
                    if (finalMaterial != null) {
                        val snapshot = context.snapshot(finalOnly)
                        fun fence() {
                            verifiedState(finalOnly)
                            check(context.snapshot(finalOnly) == snapshot)
                            check(pinFor(finalOnly, true) == originalPin)
                        }
                        fence()
                        finalMaterial(checkNotNull(context.material)(evidence, snapshot, originalPin.physical, ::fence))
                        fence()
                    }
                    return evidence
                }
            }
        }
    }

    private fun names(p: Path): Set<String> =
        Files.newDirectoryStream(p).use { it.map { path -> path.fileName.toString() }.toSet() }
    private fun attrs(p: Path) = Files.readAttributes(p, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
    private fun physical(p: Path): Sql16DevUnixIdentity {
        val a = Files.readAttributes(p, "unix:dev,ino", NOFOLLOW_LINKS)
        return Sql16DevUnixIdentity((a.getValue("dev") as Number).toLong(), (a.getValue("ino") as Number).toLong())
    }
    private fun checkDirectory(dir: SecureDirectoryStream<Path>, path: Path, pin: BetaGenesisSeal.Pin) {
        val a = checkNotNull(dir.getFileAttributeView(BasicFileAttributeView::class.java)).readAttributes()
        check(a.isDirectory && a.fileKey() == pin.key && path.toRealPath() == path &&
            attrs(path).fileKey() == pin.key && physical(path) == pin.id)
    }
    private fun filePin(dir: SecureDirectoryStream<Path>, active: Path, leaf: Path, links: Long): FilePin {
        val a = checkNotNull(dir.getFileAttributeView(leaf, BasicFileAttributeView::class.java, NOFOLLOW_LINKS)).readAttributes()
        val path = active.resolve(leaf)
        check(a.isRegularFile && !a.isSymbolicLink && attrs(path).fileKey() == a.fileKey() &&
            Files.getOwner(path, NOFOLLOW_LINKS) == Files.getOwner(active, NOFOLLOW_LINKS) &&
            Files.getPosixFilePermissions(path, NOFOLLOW_LINKS) == privateFile &&
            (Files.getAttribute(path, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong() == links)
        val id = physical(path)
        check(attrs(path).fileKey() == a.fileKey())
        return FilePin(id, checkNotNull(a.fileKey()), a.size(), a.lastModifiedTime().toString())
    }

    /** Canonical encoding, not caller-controlled signing input. Only the original
     * seal/request, physical inode and canonical next pointer are allowed. */
    private fun encode(context: FileBetaGenesisRootCustodian.FirstPointerContext,
        seal: FileBetaGenesisRootCustodian.SealEvidence, pins: Map<String, BetaGenesisSeal.Pin>,
        file: FilePin, payload: ByteArray, key: SecretKey): ByteArray {
        val request = context.request
        val body = ByteArrayOutputStream().use { b ->
            DataOutputStream(b).use { d ->
                d.writeGenesisDomain(DOMAIN, "FARO_BETA_GENESIS_FIRST_POINTER_ANDROID_DEV_V1", context.platform)
                d.writeUTF(request.installationId); d.writeUTF(request.operation.value)
                d.writeUTF(request.descriptor.generationId.value); d.writeUTF(request.descriptor.schemaSetFingerprint)
                d.writeLong(request.descriptor.createdAtEpochMillis)
                d.writeUTF(seal.priorSha256); d.writeUTF(seal.sealSha256); d.writeUTF(context.sealIdentity)
                for (name in listOf("root", "bootstrap", "active")) {
                    val pin = pins.getValue(name)
                    d.writeUTF(name); d.writeLong(pin.id.device); d.writeLong(pin.id.inode)
                }
                d.writeUTF(TEMP); d.writeUTF(FINAL)
                d.writeLong(file.physical.device); d.writeLong(file.physical.inode)
                d.writeLong(file.size); d.writeUTF(file.modified)
                d.writeLong(1L); d.writeUTF(BetaGenesisSeal.sha(payload))
                d.writeInt(payload.size); d.write(payload)
            }
            b.toByteArray()
        }
        check(body.size in 1..(BetaGenesisIntentCodec.MAX_BYTES - 32))
        return body + Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(body)
    }
}
