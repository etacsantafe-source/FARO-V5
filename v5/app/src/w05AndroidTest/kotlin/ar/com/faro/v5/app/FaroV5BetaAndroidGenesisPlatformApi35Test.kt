@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.system.Os
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.OpenOption
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.PosixFilePermissions
import java.security.KeyStore
import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKey
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5BetaAndroidGenesisPlatformApi35Test {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val record = FaroV5BetaAndroidGenesisIdentity.RECORD
    private val tmp = ".beta-first-pointer-v1.tmp"
    private val finalName = "active-00000000000000000001.bin"
    private val privateDir = PosixFilePermissions.fromString("rwx------")
    private val privateFile = PosixFilePermissions.fromString("rw-------")
    private fun request(label: String) = BetaGenesisInstallRequest(UUID.randomUUID().toString(),
        MaintenanceOperationId("android-platform-" + label),
        StorageGenerationDescriptor(StorageGenerationId("android-" + label), "beta-platform-dev", 1L))
    private fun newIdentity(label: String) = FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, request(label))
    private fun reopen(expected: BetaGenesisInstallRequest) = FaroV5BetaAndroidGenesisIdentity.verifyExistingDev(context, expected)
    private fun denied(block: () -> Unit) { assertTrue(runCatching(block).isFailure) }
    private fun names(p: Path) = Files.list(p).use { it.map { q -> q.fileName.toString() }.toList().toSet() }
    private fun directory(p: Path) = Files.createDirectory(p, PosixFilePermissions.asFileAttribute(privateDir))
    private fun sha(b: ByteArray) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b))
    private fun mac(key: SecretKey, value: ByteArray) = Mac.getInstance("HmacSHA256").apply { init(key) }.doFinal(value)
    private fun stat(p: Path): Sql16DevUnixIdentity = Os.lstat(p.toString()).let { Sql16DevUnixIdentity(it.st_dev, it.st_ino) }
    private fun write(p: Path, bytes: ByteArray) {
        Files.newByteChannel(p, setOf<OpenOption>(CREATE_NEW, WRITE, NOFOLLOW_LINKS),
            PosixFilePermissions.asFileAttribute(privateFile)).use { ch ->
            check(ch is FileChannel)
            val b = ByteBuffer.wrap(bytes)
            while (b.hasRemaining()) check(ch.write(b) > 0)
            ch.force(true)
        }
    }
    private fun container(req: BetaGenesisInstallRequest) =
        context.noBackupFilesDir.toPath().toRealPath().resolve("faro-beta-platform-dev-" + req.installationId)
    private fun ks() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private class Transport(val identity: FaroV5BetaAndroidGenesisIdentity.Evidence,
        val publisher: Sql16DevNoReplacePublisher, val active: Path, val gate: SingleProcessMaterialWriteGate)
    private fun transport(label: String): Transport {
        val e = newIdentity(label)
        val root = directory(e.expectedRoot)
        val boot = directory(root.resolve("bootstrap"))
        val active = directory(boot.resolve("active"))
        return Transport(e, FaroV5Sql16AndroidNoReplace.forBetaGenesisDev(context, e.request), active, SingleProcessMaterialWriteGate())
    }

    @Suppress("DEPRECATION")
    @Test fun a01ActualPackageUidCertificateAndPrivateDirectories() {
        assertEquals(35, Build.VERSION.SDK_INT)
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        val e = newIdentity("a01")
        val signers = checkNotNull(context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo).apkContentsSigners
        assertEquals(sha(signers.single().toByteArray()), e.signerSha256)
        assertEquals(Process.myUid(), e.uid)
        assertTrue(e.container.startsWith(context.noBackupFilesDir.toPath().toRealPath()))
        for (p in listOf(e.container, e.parent, e.anchor)) {
            val s = Os.lstat(p.toString())
            assertEquals(Process.myUid(), s.st_uid)
            assertEquals(448, s.st_mode and 511)
            assertEquals(p, p.toRealPath())
        }
        assertNotEquals(stat(e.parent), stat(e.anchor))
        assertTrue(names(e.parent).isEmpty()); assertTrue(names(e.anchor).isEmpty())
        assertEquals(setOf("root-parent", "independent-anchor", record), names(e.container))
        assertEquals(e.identitySha256, sha(Files.readAllBytes(e.container.resolve(record))))
        assertFalse(Files.exists(e.expectedRoot, NOFOLLOW_LINKS))
    }

    @Test fun a02NonExportableHmacAndIndependentReopen() {
        val e = newIdentity("a02")
        assertNull(e.key.encoded)
        val input = "independent platform witness".toByteArray()
        val original = Files.readAllBytes(e.container.resolve(record))
        val body = original.copyOfRange(0, original.size - 32)
        assertArrayEquals(mac(e.key, body), original.copyOfRange(body.size, original.size))
        val reopened = reopen(e.request)
        assertNull(reopened.key.encoded)
        assertEquals(e.identitySha256, reopened.identitySha256)
        assertArrayEquals(mac(e.key, input), mac(reopened.key, input))
        assertArrayEquals(original, Files.readAllBytes(e.container.resolve(record)))
        denied { FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, e.request) }
    }

    @Test fun a03WrongRequestCrossRecordAndLostKeyNeverRegenerated() {
        val e = newIdentity("a03")
        for (bad in listOf(e.request.copy(operation = MaintenanceOperationId("other")),
            e.request.copy(installationId = UUID.randomUUID().toString()),
            e.request.copy(descriptor = e.request.descriptor.copy(generationId = StorageGenerationId("other"))))) denied { reopen(bad) }
        val f = newIdentity("a03-foreign")
        val path = e.container.resolve(record)
        Files.write(path, Files.readAllBytes(f.container.resolve(record)))
        denied { reopen(e.request) }
        val g = newIdentity("a03-lost")
        val alias = FaroV5BetaAndroidGenesisIdentity.alias(g.request)
        val original = Files.readAllBytes(g.container.resolve(record))
        ks().deleteEntry(alias) // only the newly created isolated test key
        denied { reopen(g.request) }
        denied { FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, g.request) }
        assertFalse(ks().containsAlias(alias))
        assertArrayEquals(original, Files.readAllBytes(g.container.resolve(record)))
    }

    @Test fun a04PhysicalReplacementAliasAndPartialStateDeny() {
        for (kind in listOf("parent", "anchor", "record", "alias")) {
            val e = newIdentity("a04-" + kind)
            val p = when (kind) {
                "parent" -> e.parent
                "record" -> e.container.resolve(record)
                else -> e.anchor
            }
            val old = Files.move(p, e.container.parent.resolve("beta-retained-" + UUID.randomUUID()))
            if (kind == "alias") Files.createSymbolicLink(p, old)
            else if (kind == "record") Files.copy(old, p, java.nio.file.StandardCopyOption.COPY_ATTRIBUTES)
            else directory(p)
            denied { reopen(e.request) }
            assertTrue(Files.exists(old))
        }
    }

    @Test fun a05NativeSeqOnePublishesOnlyExpectedInodeAndNoAuthority() {
        val f = transport("a05")
        val r = f.identity.request
        val pointer = ActiveGenerationPointer(1L, r.descriptor.generationId)
        val payload = ActiveGenerationPointerCodec.encode(pointer)
        write(f.active.resolve(tmp), payload)
        val source = stat(f.active.resolve(tmp))
        FileDevRootLease.acquire(f.identity.expectedRoot, f.gate).use { lease ->
            lease.requireLive()
            assertEquals(Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED, f.publisher.publish(f.active, stat(f.active), tmp, source, finalName))
            lease.requireLive()
            assertEquals(source, stat(f.active.resolve(finalName)))
            assertFalse(Files.exists(f.active.resolve(tmp), NOFOLLOW_LINKS))
            assertArrayEquals(payload, Files.readAllBytes(f.active.resolve(finalName)))
            assertEquals(pointer, FileActiveGenerationPointer(f.identity.expectedRoot).read())
            denied { FileActiveGenerationPointer(f.identity.expectedRoot).compareAndSet(pointer.generationId, StorageGenerationId("forbidden")) }
        }
    }

    @Test fun a06NativeConflictsWrongIdentityWrongNameAndForeignRootPreserve() {
        val f = transport("a06"); val x = transport("a06-other")
        val original = byteArrayOf(6, 7, 8); val winning = byteArrayOf(1, 2, 3)
        write(f.active.resolve(tmp), original); write(f.active.resolve(finalName), winning)
        val source = stat(f.active.resolve(tmp)); val dir = stat(f.active)
        FileDevRootLease.acquire(f.identity.expectedRoot, f.gate).use {
            assertEquals(Sql16DevNoReplaceResult.EXISTS, f.publisher.publish(f.active, dir, tmp, source, finalName))
            denied { f.publisher.publish(f.active, dir.copy(inode = dir.inode + 1), tmp, source, finalName) }
            denied { f.publisher.publish(f.active, dir, tmp, source.copy(inode = source.inode + 1), finalName) }
            denied { f.publisher.publish(f.active, dir, tmp, source, "active-00000000000000000002.bin") }
            denied { f.publisher.publish(x.active, stat(x.active), tmp, source, finalName) }
            assertArrayEquals(original, Files.readAllBytes(f.active.resolve(tmp)))
            assertArrayEquals(winning, Files.readAllBytes(f.active.resolve(finalName)))
        }
        val g = transport("a06-alias")
        val kept = g.active.resolve("retained")
        write(kept, original)
        Files.createSymbolicLink(g.active.resolve(tmp), kept)
        FileDevRootLease.acquire(g.identity.expectedRoot, g.gate).use {
            denied { g.publisher.publish(g.active, stat(g.active), tmp, stat(g.active.resolve(tmp)), finalName) }
            assertFalse(Files.exists(g.active.resolve(finalName), NOFOLLOW_LINKS))
            assertArrayEquals(original, Files.readAllBytes(kept))
        }
    }

    @Test fun a07IndependentRootsNoEgressAndLinuxGenesisNotAdmittedOnAndroid() {
        val a = newIdentity("a07-a"); val b = newIdentity("a07-b")
        assertNotEquals(a.parent, b.parent); assertNotEquals(a.anchor, b.anchor)
        assertNotEquals(a.identitySha256, b.identitySha256)
        assertFalse(MessageDigest.isEqual(mac(a.key, byteArrayOf(1)), mac(b.key, byteArrayOf(1))))
        assertEquals(PackageManager.PERMISSION_DENIED, context.packageManager.checkPermission(Manifest.permission.INTERNET, context.packageName))
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        denied { FileBetaGenesisRootCustodian.createFreshDev(a.parent, a.anchor, a.request, a.key, SingleProcessMaterialWriteGate()) }
        denied { FileBetaGenesisFirstPointer.selectDev(a.parent, a.anchor, a.request, a.key, SingleProcessMaterialWriteGate()) }
        assertTrue(names(a.parent).isEmpty()); assertTrue(names(a.anchor).isEmpty())
        assertTrue(names(b.parent).isEmpty()); assertTrue(names(b.anchor).isEmpty())
    }

    @Test fun a08InterruptionLeavesKeystoreResidueOrOriginalPublication() {
        for (point in listOf(FaroV5BetaAndroidGenesisIdentity.FixturePoint.AFTER_FRESH_CONTAINER,
            FaroV5BetaAndroidGenesisIdentity.FixturePoint.AFTER_KEY,
            FaroV5BetaAndroidGenesisIdentity.FixturePoint.AFTER_RECORD)) {
            val r = request("a08-" + point.name)
            var reached = false
            denied { FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, r) { at ->
                if (at == point) { reached = true; error("injected interruption") }
            } }
            assertTrue(reached)
            assertTrue(Files.exists(container(r)))
            denied { FaroV5BetaAndroidGenesisIdentity.createFreshDev(context, r) }
            if (point == FaroV5BetaAndroidGenesisIdentity.FixturePoint.AFTER_RECORD) assertEquals(r, reopen(r).request)
            else denied { reopen(r) }
        }
        val f = transport("a08-native")
        val original = ActiveGenerationPointerCodec.encode(ActiveGenerationPointer(1L, f.identity.request.descriptor.generationId))
        write(f.active.resolve(tmp), original)
        val source = stat(f.active.resolve(tmp))
        // Interim return before call retains temp; after native call, the canonical
        // final remains observable even if the caller abandons the operation.
        assertTrue(Files.exists(f.active.resolve(tmp)))
        FileDevRootLease.acquire(f.identity.expectedRoot, f.gate).use {
            assertEquals(Sql16DevNoReplaceResult.PUBLISHED_AND_SYNCED,
                f.publisher.publish(f.active, stat(f.active), tmp, source, finalName))
        }
        assertEquals(f.identity.identitySha256, reopen(f.identity.request).identitySha256)
        assertEquals(source, stat(f.active.resolve(finalName)))
        assertArrayEquals(original, Files.readAllBytes(f.active.resolve(finalName)))
        assertFalse(Files.exists(f.active.resolve(tmp), NOFOLLOW_LINKS))
    }
}
