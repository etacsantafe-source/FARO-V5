@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.system.Os
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.generation.FaroV5BetaCleanGenesisStage
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.store.reality.BetaGenesisEmptyStoreReadback
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidGenesisBootstrapApi35Test {
    private val app: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val prior = "beta-genesis-intent-v1.bin"
    private val seal = "beta-genesis-seal-v1.bin"
    private val intent = "beta-genesis-first-pointer-intent-v1.bin"
    private val tmp = ".beta-first-pointer-v1.tmp"
    private val finalName = "active-00000000000000000001.bin"
    private val record = FaroV5BetaAndroidGenesisIdentity.RECORD
    private fun request(label: String) = BetaGenesisInstallRequest(UUID.randomUUID().toString(),
        MaintenanceOperationId("android-genesis-" + label),
        StorageGenerationDescriptor(StorageGenerationId("beta-" + UUID.randomUUID()), "beta-genesis-api35", 1L))
    private fun denied(block: () -> Unit) { assertTrue("Expected fail closed", runCatching(block).isFailure) }
    private fun names(p: Path) = Files.list(p).use { it.map { q -> q.fileName.toString() }.toList().toSet() }
    private fun sha(bytes: ByteArray) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
    private fun files(p: Path) = Files.walk(p).use { paths ->
        paths.filter { Files.isRegularFile(it, NOFOLLOW_LINKS) }.toList().associate {
            p.relativize(it).toString() to sha(Files.readAllBytes(it))
        }
    }
    private fun stat(p: Path) = Os.lstat(p.toString()).let { Sql16DevUnixIdentity(it.st_dev, it.st_ino) }
    private fun ks() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private inner class Fixture(val req: BetaGenesisInstallRequest, val gate: SingleProcessMaterialWriteGate,
        val platform: FaroV5BetaAndroidGenesisIdentity.Evidence) {
        val root get() = platform.expectedRoot
        val anchor get() = platform.anchor
        val active get() = root.resolve("bootstrap/active")
        fun proof() = FaroV5BetaAndroidGenesisIdentity.platformDev(app, req)
        fun stage() = FileStorageGenerationLayout(root).requireStaged(req.descriptor.generationId).directory
        fun select() = FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, req, gate)
        fun interrupt(at: FileBetaGenesisFirstPointer.FixturePoint, action: () -> Unit = { error("injected interruption") }) {
            var reached = false
            denied { FileBetaGenesisFirstPointer.selectAndroidDevForTest(proof(), gate) { p ->
                if (p == at) { reached = true; action() }
            } }
            assertTrue("Boundary was not reached", reached)
        }
        fun recover() = FaroV5BetaAndroidGenesisProvisioner.recoverSelectionDev(app, req, SingleProcessMaterialWriteGate())
        fun pointer() = FileActiveGenerationPointer(root).read()
    }
    private fun fresh(label: String): Fixture {
        val req = request(label)
        return Fixture(req, SingleProcessMaterialWriteGate(), FaroV5BetaAndroidGenesisIdentity.createFreshDev(app, req))
    }
    private fun sealed(label: String): Fixture {
        val req = request(label); val gate = SingleProcessMaterialWriteGate()
        FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, req, gate, 2L)
        return Fixture(req, gate, FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(app, req))
    }

    @Test fun b01RealFiveStoresEmptyAndFirstPointerParked() {
        val f = sealed("b01")
        val evidence = FileBetaGenesisRootCustodian.verifySealedAndroidDev(f.proof())
        val before = files(f.stage())
        val versions = BetaGenesisEmptyStoreReadback.verify(f.stage(), f.req.operation.value, evidence.sourceFingerprint, evidence.finishedAtMillis) {
            assertEquals(before, files(f.stage()))
        }
        assertEquals(mapOf("reality.db" to 16, "commercial-evidence.db" to 2, "web-evidence.db" to 2,
            "auxiliary.db" to 4, "workspace.db" to 4), versions)
        assertEquals(7, before.size)
        assertNull(f.pointer())
        val actual = f.select()
        assertEquals(ActiveGenerationPointer(1, f.req.descriptor.generationId), actual.pointer)
        assertEquals(actual.pointer, f.pointer())
        assertEquals(setOf(finalName), names(f.active))
        assertEquals(before, files(f.stage()))
        denied { Sql16DevLegacyEvidenceBoundary.requireLegacyWritableRoot(f.root) }
        denied { FileActiveGenerationPointer(f.root).compareAndSet(actual.pointer.generationId, StorageGenerationId("forbidden")) }
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
    }

    @Test fun b02IndependentOriginalMacSealSelectionAndReopen() {
        val f = sealed("b02")
        val original = FileBetaGenesisRootCustodian.verifySealedAndroidDev(f.proof())
        val selected = f.select()
        val anchorBefore = files(f.anchor); val stageBefore = files(f.stage())
        for ((name, domain) in listOf(prior to "FARO_BETA_GENESIS_INTENT_ANDROID_DEV_V1",
            seal to "FARO_BETA_GENESIS_SEAL_ANDROID_DEV_V1", intent to "FARO_BETA_GENESIS_FIRST_POINTER_ANDROID_DEV_V1")) {
            val bytes = Files.readAllBytes(f.anchor.resolve(name)); val body = bytes.copyOfRange(0, bytes.size - 32)
            assertArrayEquals(Mac.getInstance("HmacSHA256").apply { init(f.platform.key) }.doFinal(body), bytes.copyOfRange(body.size, bytes.size))
            java.io.DataInputStream(body.inputStream()).use {
                assertEquals(domain, it.readUTF()); assertEquals(f.platform.identitySha256, it.readUTF())
            }
        }
        assertEquals(original.sealSha256, selected.sealSha256)
        assertEquals(sha(Files.readAllBytes(f.anchor.resolve(intent))), selected.publicationIntentSha256)
        assertEquals(selected, f.recover()); assertEquals(anchorBefore, files(f.anchor)); assertEquals(stageBefore, files(f.stage()))
    }

    @Test fun b03ForeignKeyExpectedIdentityAndPhysicalReplacementDeny() {
        val f = sealed("b03")
        for (r in listOf(f.req.copy(operation = MaintenanceOperationId("wrong-op")),
            f.req.copy(installationId = UUID.randomUUID().toString()),
            f.req.copy(descriptor = f.req.descriptor.copy(generationId = StorageGenerationId("other"))))) {
            denied { FaroV5BetaAndroidGenesisProvisioner.selectSealedDev(app, r, f.gate) }
        }
        val foreign = KeyGenerator.getInstance("HmacSHA256").apply { init(256) }.generateKey()
        fun proofWith(uid: Int, signer: String, key: javax.crypto.SecretKey) =
            BetaGenesisAndroidPlatform.authenticateDev(f.req, f.platform.parent, f.anchor, f.platform.packageName, uid, signer,
                f.platform.identitySha256, key, {}, { _, _ -> error("unexpected sync") },
                Sql16DevNoReplacePublisher { _, _, _, _, _ -> error("unexpected publication") })
        denied { proofWith(f.platform.uid, f.platform.signerSha256, foreign) }
        denied { proofWith(f.platform.uid + 1, f.platform.signerSha256, f.platform.key) }
        denied { proofWith(f.platform.uid, "0".repeat(64), f.platform.key) }
        val cached = f.proof()
        val p = f.platform.container.resolve(record)
        val retained = Files.move(p, f.platform.container.parent.resolve("beta-retained-" + UUID.randomUUID()))
        Files.copy(retained, p, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
        denied { FileBetaGenesisFirstPointer.selectAndroidDev(cached, f.gate) }
        denied { f.select() }
        assertTrue(names(f.active).isEmpty()); assertTrue(Files.exists(retained)); assertFalse(Files.exists(f.anchor.resolve(intent)))
    }

    private fun mutate(file: Path) {
        // Independent Android framework SQLite oracle; the app's test classpath
        // deliberately does not export the bundled driver's implementation API.
        check(Files.isRegularFile(file, NOFOLLOW_LINKS))
        SQLiteDatabase.openDatabase(file.toString(), null,
            SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
            db.execSQL("UPDATE profile_state SET display_name='synthetic mutation', provenance='DECLARED_BY_USER', revision=1 WHERE singleton_id=1")
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { check(it.moveToFirst() && it.getLong(0) == 0L) }
            db.rawQuery("SELECT display_name,provenance,revision FROM profile_state WHERE singleton_id=1", null).use {
                check(it.moveToFirst() && it.getString(0) == "synthetic mutation" && it.getString(1) == "DECLARED_BY_USER" &&
                    it.getLong(2) == 1L && !it.moveToNext())
            }
        }
    }

    @Test fun b04ActualRowChangesWalAndMemberReplacementNeverSelect() {
        val fresh = fresh("b04-before")
        var changed = false
        FileBetaGenesisRootCustodian.createFreshAndroidDev(fresh.proof(), fresh.gate).use { c ->
            denied { FaroV5BetaCleanGenesisStage { step, stage ->
                if (step == "before-genesis-seal") { mutate(stage.directory.resolve("reality.db")); changed = true }
            }.buildAndSealAuthenticatedDev(c, 2L) }
        }
        assertTrue(changed); assertFalse(Files.exists(fresh.anchor.resolve(seal))); assertTrue(names(fresh.active).isEmpty())
        for (kind in listOf("row", "wal", "member")) {
            val f = sealed("b04-" + kind)
            when (kind) {
                "row" -> mutate(f.stage().resolve("reality.db"))
                "wal" -> Files.write(f.stage().resolve("reality.db-wal"), byteArrayOf(1, 2, 3))
                else -> {
                    val p = f.stage().resolve("workspace.db")
                    val old = Files.move(p, f.platform.container.parent.resolve("beta-retained-" + UUID.randomUUID()))
                    Files.copy(old, p, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
                }
            }
            val before = files(f.root); denied { f.select() }
            assertEquals(before, files(f.root)); assertTrue(names(f.active).isEmpty()); assertFalse(Files.exists(f.anchor.resolve(intent)))
        }
    }

    @Test fun b05PriorIntentAndPartialBuildCannotRestartOrAdopt() {
        val f = fresh("b05-intent")
        FileBetaGenesisRootCustodian.createFreshAndroidDev(f.proof(), f.gate).use { it.requireCurrentDevOnly() }
        assertEquals(setOf(prior), names(f.anchor)); assertFalse(Files.exists(f.active))
        denied { FileBetaGenesisRootCustodian.createFreshAndroidDev(f.proof(), f.gate) }
        denied { f.select() }; denied { f.recover() }
        val p = fresh("b05-partial")
        var reached = false
        FileBetaGenesisRootCustodian.createFreshAndroidDev(p.proof(), p.gate).use { c ->
            denied { FaroV5BetaCleanGenesisStage { step, _ -> if (step == "finance9") { reached = true; error("interrupted") } }
                .buildAndSealAuthenticatedDev(c, 2L) }
        }
        assertTrue(reached); val before = files(p.root)
        denied { FileBetaGenesisRootCustodian.createFreshAndroidDev(p.proof(), p.gate) }
        denied { p.select() }; denied { p.recover() }
        assertEquals(before, files(p.root)); assertTrue(names(p.active).isEmpty()); assertFalse(Files.exists(p.anchor.resolve(seal)))
    }

    @Test fun b06OnlyOriginalDurableIntentCanRecoverTemp() {
        val a = sealed("b06-unknown")
        a.interrupt(FileBetaGenesisFirstPointer.FixturePoint.BEFORE_INTENT)
        assertEquals(setOf(tmp), names(a.active)); assertFalse(Files.exists(a.anchor.resolve(intent)))
        val before = files(a.root)
        denied { a.recover() }; denied { a.select() }; assertEquals(before, files(a.root))
        val b = sealed("b06-known")
        assertNull(b.pointer())
        b.interrupt(FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT)
        assertEquals(setOf(tmp), names(b.active)); val inode = stat(b.active.resolve(tmp))
        val bytes = Files.readAllBytes(b.active.resolve(tmp)); val selected = b.recover()
        assertEquals(1L, selected.pointer.sequence); assertEquals(inode, stat(b.active.resolve(finalName)))
        assertArrayEquals(bytes, Files.readAllBytes(b.active.resolve(finalName))); assertEquals(setOf(finalName), names(b.active))
    }

    @Test fun b07NativeFinalOnlyRecoveryNoSecondPointerOrRollback() {
        val f = sealed("b07")
        var original: Sql16DevUnixIdentity? = null
        var tempMatches = false
        denied { FileBetaGenesisFirstPointer.selectAndroidDevForTest(f.proof(), f.gate) { point ->
            if (point == FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) original = stat(f.active.resolve(tmp))
            if (point == FileBetaGenesisFirstPointer.FixturePoint.AFTER_UNLINK) {
                tempMatches = stat(f.active.resolve(finalName)) == original && names(f.active) == setOf(finalName)
                error("interrupted after native publication")
            }
        } }
        assertTrue(tempMatches); assertNotNull(original)
        val before = files(f.root); val beforeAnchor = files(f.anchor)
        val first = f.recover()
        assertEquals(first, f.recover()); assertEquals(original, stat(f.active.resolve(finalName)))
        denied { f.select() }; denied { FileActiveGenerationPointer(f.root).compareAndSet(first.pointer.generationId, StorageGenerationId("other")) }
        assertEquals(before, files(f.root)); assertEquals(beforeAnchor, files(f.anchor))
    }

    @Test fun b08OccupiedDestinationAndRevokedKeyPreserved() {
        val f = sealed("b08-conflict")
        val foreign = byteArrayOf(3, 9)
        f.interrupt(FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) { Files.write(f.active.resolve(finalName), foreign) }
        val state = files(f.root)
        denied { f.recover() }; denied { f.select() }
        assertArrayEquals(foreign, Files.readAllBytes(f.active.resolve(finalName))); assertEquals(state, files(f.root))
        val g = sealed("b08-revoke")
        g.interrupt(FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT)
        val cached = g.proof(); val old = files(g.root)
        ks().deleteEntry(FaroV5BetaAndroidGenesisIdentity.alias(g.req))
        denied { FileBetaGenesisFirstPointer.recoverAndroidDev(cached, g.gate) }
        denied { g.recover() }; denied { FaroV5BetaAndroidGenesisProvisioner.buildFreshDev(app, g.req, g.gate, 2L) }
        assertFalse(ks().containsAlias(FaroV5BetaAndroidGenesisIdentity.alias(g.req)))
        assertEquals(old, files(g.root)); assertEquals(setOf(tmp), names(g.active))
    }

    @Test fun b09RealOverlappingLeaseAndInjectedCloseUncertaintyRetain() {
        val f = sealed("b09")
        FileDevRootLease.acquireExisting(f.root, f.gate).use {
            val failed = runCatching { f.select() }.exceptionOrNull()
            assertTrue(failed is OverlappingFileLockException); assertTrue(names(f.active).isEmpty())
        }
        var reached = false
        val err = runCatching { FileBetaGenesisFirstPointer.selectAndroidDevForTest(f.proof(), f.gate) { point ->
            if (point == FileBetaGenesisFirstPointer.FixturePoint.AFTER_INTENT) {
                reached = true
                throw StoreCloseUnverified(IllegalStateException("injected close uncertainty"), AutoCloseable {})
            }
        } }.exceptionOrNull()
        assertTrue(reached); assertTrue(err is StoreCloseUnverified)
        assertTrue(runCatching { FileDevRootLease.acquireExisting(f.root, SingleProcessMaterialWriteGate()) }.exceptionOrNull() is OverlappingFileLockException)
        denied { f.recover() }; assertEquals(setOf(tmp), names(f.active))
        assertNull(f.pointer())
    }

    @Test fun b10SeparateEmptyGenerationsNoEgressOrLegacyAdoption() {
        val base = app.noBackupFilesDir.toPath().toRealPath()
        val before = names(base)
        val a = sealed("b10-a"); val b = sealed("b10-b")
        assertNotEquals(a.platform.identitySha256, b.platform.identitySha256)
        assertNotEquals(stat(a.root), stat(b.root)); assertNotEquals(a.req.descriptor.generationId, b.req.descriptor.generationId)
        val bStage = files(b.stage()); val selected = a.select()
        denied { FaroV5BetaAndroidGenesisProvisioner.recoverSelectionDev(app, b.req, b.gate) }
        assertNull(b.pointer()); assertEquals(bStage, files(b.stage()))
        assertNotEquals(selected.pointer, b.select().pointer)
        assertEquals(before + setOf(a.platform.container.fileName.toString(), b.platform.container.fileName.toString()), names(base))
        assertEquals(35, Build.VERSION.SDK_INT); assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, app.packageManager.checkPermission(Manifest.permission.INTERNET, app.packageName))
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
    }
}
