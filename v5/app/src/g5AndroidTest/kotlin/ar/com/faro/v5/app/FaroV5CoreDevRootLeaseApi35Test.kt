package ar.com.faro.v5.app

import android.os.Build
import android.os.Process as AndroidProcess
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.util.Comparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5CoreDevRootLeaseApi35Test {
    @Test
    fun terminalRevocationQuarantinesRealAndroidCoreRoot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val fixture = Files.createDirectory(context.cacheDir.toPath().resolve("faro-g1b-terminal-proof"))
        val temporaryRoot = Files.createDirectory(fixture.resolve("root")).toRealPath()
        assertFalse(temporaryRoot.startsWith(context.noBackupFilesDir.toPath().toRealPath()))

        var externallyReleased = 0
        val admission = FaroV5DevOpenAdmission(false) { externallyReleased++ }
        val owner = FaroV5V2CoreDevAuthority(temporaryRoot, admission = admission).open()
        val pointer = FileActiveGenerationPointer(temporaryRoot)
        val pin = checkNotNull(pointer.read())
        val staged = FileStorageGenerationLayout(temporaryRoot).requireStaged(pin.generationId)
        GenerationStoreFiles.WORKSPACE_V2.forEach {
            assertTrue(Files.isRegularFile(staged.directory.resolve(it), NOFOLLOW_LINKS))
        }
        val cause = IllegalStateException("synthetic Android revocation failure")
        owner.beforeRevocationForTest = { throw cause }
        val error = runCatching { owner.close() }.exceptionOrNull()
        assertTrue(error is StoreCloseUnverified && error.cause === cause)
        assertFalse(admission.live.get())
        assertEquals(0, externallyReleased)
        assertEquals(pin, pointer.read())
        val competing = runCatching {
            FileDevRootLease.acquire(temporaryRoot, SingleProcessMaterialWriteGate()).close()
        }.exceptionOrNull()
        assertTrue(competing is OverlappingFileLockException)
        owner.close()
        assertEquals(0, externallyReleased)
        // The workflow stops only this test package between invocations.
        // This witness stores no user data or access capability.
        Files.write(fixture.resolve("witness.txt"), listOf(
            AndroidProcess.myPid().toString(), pin.sequence.toString(), pin.generationId.value,
        ).joinToString("\n").toByteArray(Charsets.UTF_8), CREATE_NEW, WRITE)
    }

    @Test
    fun newAndroidProcessReopensTheSameFiveStoresAfterTerminalExit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val fixture = context.cacheDir.toPath().resolve("faro-g1b-terminal-proof").toRealPath()
        val proof = Files.readAllBytes(fixture.resolve("witness.txt")).toString(Charsets.UTF_8).split('\n')
        assertEquals(3, proof.size)
        val oldPid = proof[0].toInt()
        assertTrue(oldPid > 0 && oldPid != AndroidProcess.myPid())
        val temporaryRoot = fixture.resolve("root").toRealPath()
        val pointer = FileActiveGenerationPointer(temporaryRoot)
        FaroV5V2CoreDevAuthority(temporaryRoot).open().use {
            val pinned = checkNotNull(pointer.read())
            assertEquals(proof[1].toLong(), pinned.sequence)
            assertEquals(proof[2], pinned.generationId.value)
            val active = FileStorageGenerationLayout(temporaryRoot).requireStaged(pinned.generationId)
            GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
                assertTrue(name, Files.isRegularFile(active.directory.resolve(name), NOFOLLOW_LINKS))
            }
        }
        FileDevRootLease.acquire(temporaryRoot, SingleProcessMaterialWriteGate()).use { it.requireLive() }
        Files.walk(fixture).use { paths ->
            paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }

    @Test
    fun fiveStoreSessionTransfersRootOnlyAfterVerifiedClose() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)

        val root = Files.createTempDirectory(context.cacheDir.toPath(), "faro-core-lease-").toRealPath()
        assertFalse(root.startsWith(context.noBackupFilesDir.toPath().toRealPath()))
        val peerGate = SingleProcessMaterialWriteGate()
        val pointer = FileActiveGenerationPointer(root)
        val layout = FileStorageGenerationLayout(root)
        try {
            val pin = FaroV5V2CoreDevAuthority(root).open().use {
                val live = checkNotNull(pointer.read())
                val active = layout.requireStaged(live.generationId)
                GenerationStoreFiles.WORKSPACE_V2.forEach { name ->
                    val file = active.directory.resolve(name)
                    assertTrue(name, Files.isRegularFile(file, NOFOLLOW_LINKS) && Files.size(file) >= 100)
                }
                val rejected = runCatching { FileDevRootLease.acquire(root, peerGate).close() }
                assertTrue(rejected.exceptionOrNull() is OverlappingFileLockException)
                assertEquals(live, pointer.read())
                live
            }
            FileDevRootLease.acquire(root, peerGate).use { peer ->
                peer.requireLive()
                val rejected = runCatching { FaroV5V2CoreDevAuthority(root).open().close() }
                assertTrue(rejected.exceptionOrNull() is OverlappingFileLockException)
                assertEquals(pin, pointer.read())
            }
            FaroV5V2CoreDevAuthority(root).open().use { assertEquals(pin, pointer.read()) }
            FileDevRootLease.acquire(root, peerGate).use { it.requireLive() }
            assertEquals(pin, pointer.read())
        } finally {
            Files.walk(root).use { paths ->
                paths.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
    }
}
