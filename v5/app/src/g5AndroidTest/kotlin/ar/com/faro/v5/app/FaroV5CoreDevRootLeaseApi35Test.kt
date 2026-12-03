package ar.com.faro.v5.app

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileDevRootLease
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.util.Comparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FaroV5CoreDevRootLeaseApi35Test {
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
