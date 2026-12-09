package ar.com.faro.v5.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment as Enrollment
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneOffset
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P004C1FinanceWriteEnrollmentAndroidTest {
    @Test fun separateFinanceSeedRequiresExplicitPreparationAndRejectsForeignWitness() {
        val app: Context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ar.com.faro.alpha.productfirstdev", app.packageName)
        assertEquals(PackageManager.PERMISSION_DENIED, app.checkSelfPermission("android.permission.INTERNET"))
        val parent = app.noBackupFilesDir.toPath().toRealPath()
        val read = parent.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        val write = parent.resolve(FaroV5ProductFinanceWriteEnrollment.ROOT)
        val readWitness = parent.resolve(FaroV5ProductFinanceSyntheticRead.RECORD)
        val writeWitness = parent.resolve(FaroV5ProductFinanceWriteEnrollment.RECORD)

        assertFalse(Files.exists(read))
        assertFalse(Files.exists(write))
        assertFalse(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { true })
        assertFalse(FaroV5ProductFinanceWriteEnrollment.prepareFromExplicitDevGesture(app) { false })
        assertFalse(Files.exists(write))
        assertFalse(Files.exists(writeWitness))

        // Establish the independently certified read profile in this disposable installation.
        val result = FaroV5ProductFinanceSyntheticRead.read(app, Enrollment.ProductFinanceAccount.PESOS,
            Enrollment.ProductFinanceWindow.CURRENT, "8".repeat(64), "p004c1-read-instrumentation",
            ZoneOffset.UTC, System.currentTimeMillis()) { true }
        assertEquals(5000L, checkNotNull(result).chart[6].valueMinor)
        val before = tree(read)
        val oldWitness = Files.readAllBytes(readWitness)

        assertTrue(FaroV5ProductFinanceWriteEnrollment.prepareFromExplicitDevGesture(app) { true })
        assertTrue(Files.isDirectory(write))
        assertTrue(Files.isRegularFile(writeWitness))
        val pointer = checkNotNull(FileActiveGenerationPointer(write).read())
        assertEquals(Enrollment.PRODUCT_FINANCE_WRITE_GENERATION, pointer.generationId.value)
        assertEquals(Enrollment.PRODUCT_FINANCE_WRITE_SEQUENCE, pointer.sequence)
        assertNotEquals(FileActiveGenerationPointer(read).read(), pointer)
        val selected = write.resolve("generations").resolve("generation-" + sha(pointer.generationId.value.toByteArray()))
        assertTrue(GenerationStoreFiles.WORKSPACE_V2.all { Files.isRegularFile(selected.resolve(it)) })
        val originalWitness = Files.readAllBytes(writeWitness)
        val installed = tree(write)

        assertTrue(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { true })
        assertTrue(FaroV5ProductFinanceWriteEnrollment.prepareFromExplicitDevGesture(app) { true })
        assertFalse(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { false })
        assertArrayEquals(originalWitness, Files.readAllBytes(writeWitness))
        assertEquals(installed, tree(write))

        // A real local read-profile witness cannot authenticate the isolated write seed.
        try {
            Files.write(writeWitness, oldWitness)
            assertFalse(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { true })
            assertFalse(FaroV5ProductFinanceWriteEnrollment.prepareFromExplicitDevGesture(app) { true })
            assertArrayEquals(oldWitness, Files.readAllBytes(writeWitness))
            assertEquals(installed, tree(write))
        } finally {
            Files.write(writeWitness, originalWitness)
        }
        val reality = selected.resolve(GenerationStoreFiles.REALITY)
        val original = Files.readAllBytes(reality)
        val altered = original.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        try {
            Files.write(reality, altered)
            assertFalse(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { true })
            assertFalse(FaroV5ProductFinanceWriteEnrollment.prepareFromExplicitDevGesture(app) { true })
            assertArrayEquals(altered, Files.readAllBytes(reality))
        } finally {
            Files.write(reality, original)
        }
        assertTrue(FaroV5ProductFinanceWriteEnrollment.verifyExisting(app) { true })
        assertEquals(before, tree(read))
        assertArrayEquals(oldWitness, Files.readAllBytes(readWitness))
        assertEquals(installed, tree(write))
    }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }

    private fun tree(root: Path): Map<String, String> = Files.walk(root).use { paths ->
        paths.filter { Files.isRegularFile(it) }.toList().associate {
            root.relativize(it).toString() to sha(Files.readAllBytes(it))
        }
    }
}
