package ar.com.faro.v5.app

import android.os.Build
import android.system.OsConstants
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.SecureDirectoryStream
import java.nio.file.StandardOpenOption.READ
import java.nio.file.attribute.BasicFileAttributes
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W05KitchenSql16PlatformApi35Test {
    private fun fixture(): Path {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(35, Build.VERSION.SDK_INT)
        assertEquals("ar.com.faro.alpha.v2coredev", context.packageName)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        assertFalse(context.packageManager.getPackageInfo(context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
            .contains("android.permission.INTERNET"))
        return Files.createTempDirectory(context.cacheDir.toPath().toRealPath(), "faro-kitchen-api35-probe-")
    }

    private external fun renameNoClobber(directory: String, source: String, target: String): Int

    @Test fun providerAndNativeRenamePublishWithoutClobbering() {
        System.loadLibrary("faro_sql16_rename_probe")
        val root = fixture()
        val lane = Files.createDirectory(root.resolve("nested"))
        val source = Files.write(lane.resolve("source"), byteArrayOf(7))
        Files.createSymbolicLink(lane.resolve("symlink"), Path.of("source"))
        Files.newDirectoryStream(root).use { stream ->
            assertTrue("No Path fallback: Android provider must expose SecureDirectoryStream", stream is SecureDirectoryStream<*>)
            @Suppress("UNCHECKED_CAST")
            val secure = stream as SecureDirectoryStream<Path>
            secure.newDirectoryStream(Path.of("nested"), NOFOLLOW_LINKS).use { anchored ->
                anchored.newByteChannel(Path.of("source"), setOf(READ, NOFOLLOW_LINKS)).use {
                    assertEquals(1L, it.size())
                }
                assertTrue(runCatching {
                    anchored.newByteChannel(Path.of("symlink"), setOf(READ, NOFOLLOW_LINKS)).close()
                }.exceptionOrNull() is IOException)
            }
        }
        val identity = Files.readAttributes(source, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey()
        assertNotNull(identity)
        val unix = Files.readAttributes(source, "unix:dev,ino", NOFOLLOW_LINKS)
        assertTrue(unix["dev"] is Number && unix["ino"] is Number)
        val existing = Files.write(lane.resolve("exists"), byteArrayOf(3))
        assertEquals(OsConstants.EEXIST, renameNoClobber(lane.toString(), "source", "exists"))
        assertArrayEquals(byteArrayOf(3), Files.readAllBytes(existing))
        assertArrayEquals(byteArrayOf(7), Files.readAllBytes(source))
        assertEquals(OsConstants.EINVAL, renameNoClobber(lane.toString(), "symlink", "no-alias"))
        assertFalse(Files.exists(lane.resolve("no-alias"), NOFOLLOW_LINKS))
        assertEquals(OsConstants.EINVAL, renameNoClobber(lane.toString(), "../source", "no-traversal"))
        assertEquals(0, renameNoClobber(lane.toString(), "source", "renamed"))
        assertFalse(Files.exists(source, NOFOLLOW_LINKS))
        val moved = lane.resolve("renamed")
        assertArrayEquals(byteArrayOf(7), Files.readAllBytes(moved))
        assertEquals(identity, Files.readAttributes(moved, BasicFileAttributes::class.java, NOFOLLOW_LINKS).fileKey())
        assertEquals(1L, (Files.getAttribute(moved, "unix:nlink", NOFOLLOW_LINKS) as Number).toLong())
    }

    @Test fun nativeSqliteFixtureReadsWalAndReadOnlyCannotCreateMissingFile() {
        val root = fixture()
        val file = root.resolve("probe.db")
        SQLiteDatabase.openOrCreateDatabase(file.toFile(), null).use { writer ->
            assertTrue(writer.enableWriteAheadLogging())
            writer.version = 16
            writer.execSQL("CREATE TABLE probe(id INTEGER PRIMARY KEY)")
            writer.execSQL("INSERT INTO probe VALUES(16)")
            SQLiteDatabase.openDatabase(file.toString(), null, SQLiteDatabase.OPEN_READONLY).use { reader ->
                assertEquals(16, reader.version)
                reader.rawQuery("SELECT id FROM probe", null).use { assertTrue(it.moveToFirst()); assertEquals(16, it.getInt(0)) }
                assertTrue(runCatching { reader.execSQL("INSERT INTO probe VALUES(17)") }.isFailure)
            }
        }
        val missing = root.resolve("missing.db")
        assertTrue(runCatching {
            SQLiteDatabase.openDatabase(missing.toString(), null, SQLiteDatabase.OPEN_READONLY).close()
        }.isFailure)
        assertFalse(Files.exists(missing, NOFOLLOW_LINKS))
    }
}
