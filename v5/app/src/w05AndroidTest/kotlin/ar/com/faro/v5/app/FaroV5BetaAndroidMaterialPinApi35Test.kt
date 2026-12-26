@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.os.Build
import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.COPY_ATTRIBUTES
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidMaterialPinApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val reservation = BetaGenesisMaterialPin.RESERVATION
    private val pin = BetaGenesisMaterialPin.RECORD
    private val prior = "beta-genesis-intent-v1.bin"
    private val seal = "beta-genesis-seal-v1.bin"
    private val intent = "beta-genesis-first-pointer-intent-v1.bin"
    private val finalName = "active-00000000000000000001.bin"
    private fun deny(block: () -> Unit) { assertTrue("Expected fail closed", runCatching(block).isFailure) }
    private fun sha(bytes: ByteArray) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun names(p: Path) = Files.list(p).use { it.map { q -> q.fileName.toString() }.toList().toSet() }
    private fun files(p: Path) = Files.walk(p).use { paths ->
        paths.filter { Files.isRegularFile(it, NOFOLLOW_LINKS) }.toList().associate {
            p.relativize(it).toString() to sha(Files.readAllBytes(it))
        }
    }
    private fun stat(p: Path) = Os.lstat(p.toString()).let { Sql16DevUnixIdentity(it.st_dev, it.st_ino) }
    private fun replace(p: Path): Path {
        val held = Files.move(p, app.noBackupFilesDir.toPath().toRealPath().resolve("retained-material-" + UUID.randomUUID()))
        Files.copy(held, p, COPY_ATTRIBUTES)
        assertNotEquals(stat(held), stat(p))
        return held
    }
    private inner class Fixture(val req: BetaGenesisInstallRequest, val gate: SingleProcessMaterialWriteGate,
        val evidence: FaroV5BetaAndroidGenesisIdentity.Evidence) {
        val root get() = evidence.expectedRoot
        val anchor get() = evidence.anchor
        val active get() = root.resolve("bootstrap/active")
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        fun stage() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun enroll() = BetaGenesisMaterialPin.certifyAndroidDev(proof(), gate)
        fun reopen() = BetaGenesisMaterialPin.verifyPristineAndroidDev(proof(), SingleProcessMaterialWriteGate())
        fun interrupt(at: BetaGenesisMaterialPin.Fault, stop: () -> Unit = { error("interrupted") }) {
            var reached = false
            deny { BetaGenesisMaterialPin.certifyForTest(proof(), gate) { if (it == at) { reached = true; stop() } } }
            assertTrue("Fault boundary not reached", reached)
        }
        fun verifyNoChange(block: () -> Unit) {
            val state = files(root); val history = files(anchor)
            deny(block); assertEquals(state, files(root)); assertEquals(history, files(anchor))
        }
    }
    private fun selected(label: String, select: Boolean = true): Fixture {
        val req = BetaGenesisInstallRequest(UUID.randomUUID().toString(), MaintenanceOperationId("material-" + label),
            StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
        val gate = SingleProcessMaterialWriteGate()
        FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
        val f = Fixture(req, gate, FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req))
        if (select) FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
        return f
    }

    @Test fun c01AuthenticSelectedFiveStoresAndDurableMaterialPin() {
        val f = selected("c01"); val stage = files(f.stage()); val root = files(f.root); val original = files(f.anchor)
        val result = f.enroll()
        assertEquals(ActiveGenerationPointer(1L, f.req.descriptor.generationId), result.pointer)
        assertEquals(f.evidence.identitySha256, result.platformIdentitySha256)
        assertEquals(original.getValue(seal), result.originalSealSha256)
        assertEquals(sha(Files.readAllBytes(f.anchor.resolve(pin))), result.materialPinSha256)
        assertEquals(sha(Files.readAllBytes(f.anchor.resolve(reservation))), result.reservationSha256)
        assertEquals(original + mapOf(pin to result.materialPinSha256, reservation to result.reservationSha256), files(f.anchor))
        assertEquals(root, files(f.root)); assertEquals(stage, files(f.stage())); assertEquals(7, stage.size)
        for ((name, domain) in listOf(reservation to "FARO_BETA_MATERIAL_RESERVATION_ANDROID_DEV_V1", pin to "FARO_BETA_MATERIAL_PIN_ANDROID_DEV_V1")) {
            val bytes = Files.readAllBytes(f.anchor.resolve(name)); val body = bytes.copyOfRange(0, bytes.size - 32)
            assertArrayEquals(Mac.getInstance("HmacSHA256").apply { init(f.evidence.key) }.doFinal(body), bytes.copyOfRange(body.size, bytes.size))
            java.io.DataInputStream(body.inputStream()).use {
                assertEquals(domain, it.readUTF()); assertEquals(f.evidence.identitySha256, it.readUTF())
            }
        }
    }

    @Test fun c02ReopenOriginalWithNewProofAndGateNoSecondEnrollment() {
        val f = selected("c02"); val e = f.enroll(); val all = files(f.anchor); val id = stat(f.anchor.resolve(pin))
        assertEquals(e, f.reopen()); assertEquals(e, f.reopen()); assertEquals(id, stat(f.anchor.resolve(pin)))
        f.verifyNoChange { f.enroll() }
        assertEquals(all, files(f.anchor))
        // Surviving reservation is an irreversible denial of re-enrollment even if the pin is missing.
        val lost = Files.move(f.anchor.resolve(pin), app.noBackupFilesDir.toPath().resolve("missing-pin-" + UUID.randomUUID()))
        f.verifyNoChange { f.enroll() }; f.verifyNoChange { f.reopen() }; assertTrue(Files.exists(lost))
    }

    @Test fun c03WrongInstallGenerationPointerAndRevokedKeyDeny() {
        val f = selected("c03"); f.enroll()
        for (r in listOf(f.req.copy(installationId = UUID.randomUUID().toString()),
            f.req.copy(operation = MaintenanceOperationId("wrong-op")),
            f.req.copy(descriptor = f.req.descriptor.copy(generationId = StorageGenerationId("alien"))))) {
            deny { BetaGenesisMaterialPin.verifyPristineAndroidDev(FaroV5BetaAndroidGenesisIdentity.platformDev(app, r), f.gate) }
        }
        val p = f.active.resolve(finalName)
        Files.write(p, ActiveGenerationPointerCodec.encode(ActiveGenerationPointer(2L, f.req.descriptor.generationId)))
        f.verifyNoChange { f.reopen() }
        val cached = f.proof()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(FaroV5BetaAndroidGenesisIdentity.alias(f.req))
        f.verifyNoChange { BetaGenesisMaterialPin.verifyPristineAndroidDev(cached, f.gate) }
    }

    @Test fun c04PhysicalAbaOfAllFiveStoresPointerPinAndLockDeny() {
        for (name in listOf("reality.db", "commercial-evidence.db", "web-evidence.db", "auxiliary.db", "workspace.db",
            finalName, pin, reservation, "finance9-dev-root.lock")) {
            val f = selected("c04-" + name); f.enroll()
            val path = when (name) {
                finalName -> f.active.resolve(name)
                pin, reservation -> f.anchor.resolve(name)
                "finance9-dev-root.lock" -> f.root.resolve(name)
                else -> f.stage().resolve(name)
            }
            val old = replace(path)
            f.verifyNoChange { f.reopen() }; assertTrue(Files.exists(old))
        }
        val f = selected("c04-directory"); f.enroll()
        val stage = f.stage()
        val old = Files.move(stage, app.noBackupFilesDir.toPath().resolve("retained-stage-" + UUID.randomUUID()))
        Files.createDirectory(stage, java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
            java.nio.file.attribute.PosixFilePermissions.fromString("rwx------")))
        Files.list(old).use { it.toList().forEach { p -> Files.move(p, stage.resolve(p.fileName)) } }
        f.verifyNoChange { f.reopen() }
    }

    @Test fun c05OriginalCustodyRecordsMissingOrReplacedDeny() {
        for (name in listOf(prior, seal, intent, FaroV5BetaAndroidGenesisIdentity.RECORD)) {
            val f = selected("c05-" + name); f.enroll()
            val path = if (name == FaroV5BetaAndroidGenesisIdentity.RECORD) f.evidence.container.resolve(name) else f.anchor.resolve(name)
            replace(path); f.verifyNoChange { f.reopen() }
        }
        val f = selected("c05-missing")
        Files.move(f.anchor.resolve(seal), app.noBackupFilesDir.toPath().resolve("retained-seal-" + UUID.randomUUID()))
        f.verifyNoChange { f.enroll() }
    }

    @Test fun c06InterruptedReservationPinAndDurableRecovery() {
        val a = selected("c06-before")
        a.interrupt(BetaGenesisMaterialPin.Fault.BEFORE_RESERVATION)
        assertFalse(Files.exists(a.anchor.resolve(reservation))); a.enroll(); a.reopen()
        val b = selected("c06-reservation")
        b.interrupt(BetaGenesisMaterialPin.Fault.AFTER_RESERVATION)
        assertTrue(Files.size(b.anchor.resolve(reservation)) > 32); assertFalse(Files.exists(b.anchor.resolve(pin)))
        b.verifyNoChange { b.enroll() }; b.verifyNoChange { b.reopen() }
        val c = selected("c06-partial")
        c.interrupt(BetaGenesisMaterialPin.Fault.AFTER_PIN_CREATE)
        assertEquals(0L, Files.size(c.anchor.resolve(pin)))
        c.verifyNoChange { c.enroll() }; c.verifyNoChange { c.reopen() }
        val d = selected("c06-durable")
        d.interrupt(BetaGenesisMaterialPin.Fault.AFTER_DURABLE_PIN)
        val record = stat(d.anchor.resolve(pin)); val actual = d.reopen()
        assertEquals(actual, d.reopen()); assertEquals(record, stat(d.anchor.resolve(pin)))
        d.verifyNoChange { d.enroll() }
    }

    @Test fun c07OccupiedAndForeignPinPreservedNoAdoption() {
        val a = selected("c07-a"); val b = selected("c07-b"); a.enroll(); b.enroll()
        Files.write(b.anchor.resolve(pin), Files.readAllBytes(a.anchor.resolve(pin)))
        b.verifyNoChange { b.reopen() }; b.verifyNoChange { b.enroll() }
        val c = selected("c07-occupied")
        Files.write(c.anchor.resolve(pin), byteArrayOf(1, 2))
        c.verifyNoChange { c.enroll() }; c.verifyNoChange { c.reopen() }
        assertArrayEquals(byteArrayOf(1, 2), Files.readAllBytes(c.anchor.resolve(pin)))
    }

    @Test fun c08LeaseExclusionAndQuarantineActualExistingLock() {
        val f = selected("c08")
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            assertTrue(runCatching { f.enroll() }.exceptionOrNull() is OverlappingFileLockException)
            assertFalse(Files.exists(f.anchor.resolve(reservation)))
        }
        f.interrupt(BetaGenesisMaterialPin.Fault.AFTER_RESERVATION) {
            throw StoreCloseUnverified(IllegalStateException("test retained resource"), AutoCloseable {})
        }
        assertTrue(runCatching { FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()) }.exceptionOrNull() is OverlappingFileLockException)
        f.verifyNoChange { f.enroll() }; f.verifyNoChange { f.reopen() }
    }

    @Test fun c09MaterialDataOrWalBeforePinNeverCertified() {
        val f = selected("c09-row")
        SQLiteDatabase.openDatabase(f.stage().resolve("reality.db").toString(), null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
            db.execSQL("UPDATE profile_state SET display_name='synthetic mutation', provenance='DECLARED_BY_USER', revision=1 WHERE singleton_id=1")
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { check(it.moveToFirst() && it.getLong(0) == 0L) }
            db.rawQuery("SELECT display_name,provenance,revision FROM profile_state WHERE singleton_id=1", null).use {
                check(it.moveToFirst() && it.getString(0) == "synthetic mutation" && it.getString(1) == "DECLARED_BY_USER" && it.getLong(2) == 1L)
            }
        }
        f.verifyNoChange { f.enroll() }; assertFalse(Files.exists(f.anchor.resolve(reservation)))
        val w = selected("c09-wal")
        Files.write(w.stage().resolve("reality.db-wal"), byteArrayOf(1, 2, 3))
        w.verifyNoChange { w.enroll() }
    }

    @Test fun c10LegacySelectionAndUnparkedRootNeverAcquireAuthority() {
        val a = selected("c10-unselected", false)
        a.verifyNoChange { a.enroll() }; a.verifyNoChange { a.reopen() }
        val b = selected("c10-selected"); b.enroll()
        b.verifyNoChange { FileBetaGenesisFirstPointer.recoverAndroidDev(b.proof(), b.gate) }
        b.verifyNoChange { FileBetaGenesisFirstPointer.selectAndroidDev(b.proof(), b.gate) }
        b.verifyNoChange { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(b.root) }
        b.verifyNoChange { FileActiveGenerationPointer(b.root).compareAndSet(b.req.descriptor.generationId, StorageGenerationId("wrong")) }
        assertEquals(35, Build.VERSION.SDK_INT); assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, app.packageManager.checkPermission(Manifest.permission.INTERNET, app.packageName))
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
    }
}
