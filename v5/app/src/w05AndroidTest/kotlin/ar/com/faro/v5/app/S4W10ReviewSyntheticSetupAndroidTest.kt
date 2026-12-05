@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10ReviewSyntheticSetupAndroidTest {
    @Test fun bothSyntheticRootsAreIndependentAndForeignEnrollmentReceiptIsDenied() {
        val test = InstrumentationRegistry.getInstrumentation()
        val app = test.targetContext.applicationContext as FaroV5V2CoreDevApplication
        assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val parent = app.noBackupFilesDir.toPath().toRealPath()
        val readRoot = parent.resolve(FaroV5W09Sql16SyntheticSetup.ROOT)
        val readReceipt = parent.resolve(FaroV5W09Sql16SyntheticSetup.RECORD)
        val reviewRoot = parent.resolve(FaroV5W10ReviewSyntheticSetup.ROOT)
        val reviewReceipt = parent.resolve(FaroV5W10ReviewSyntheticSetup.RECORD)
        assertNotEquals(readRoot, reviewRoot)
        val launcher = checkNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        launcher.putExtra("sql16Root", readRoot.toString()).putExtra("reviewRoot", readRoot.toString())
        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<FaroV5V2CoreDevActivity>(launcher).use { scenario ->
            scenario.onActivity { assertTrue(it.resources.configuration.fontScale >= 1.9f) }
            click(scenario, "Preparar o verificar copia SQL16 sintética")
            waitFor(scenario, "Copia SQL16 sintética verificada. Sin permisos de lectura.")
            val read = checkNotNull(FaroV5W09Sql16SyntheticSetup.existing(app))
            val baseline = snapshot(readRoot)
            val readBytes = Files.readAllBytes(readReceipt)
            assertNull(FaroV5W10ReviewSyntheticSetup.existing(app))
            assertTrue(Files.notExists(reviewRoot))
            assertTrue(Files.notExists(reviewReceipt))

            Files.createDirectory(reviewRoot)
            click(scenario, SETUP)
            waitFor(scenario, DENIED)
            Files.list(reviewRoot).use { assertEquals(0L, it.count()) }
            assertTrue(Files.notExists(reviewReceipt))
            Files.delete(reviewRoot)
            click(scenario, SETUP)
            waitFor(scenario, READY)
            val review = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
            val reviewBytes = Files.readAllBytes(reviewReceipt)
            assertEquals("w10-review-original", review.expected.operation.value)
            assertEquals("w10-review-sql16", review.expected.pointer.generationId.value)
            assertNotEquals(read.expected.operation, review.expected.operation)
            assertNotEquals(read.expected.pointer.generationId, review.expected.pointer.generationId)
            assertNotEquals(read.expected.seal, review.expected.seal)
            assertNotEquals(read.pin, review.pin)
            assertEquals(review.expected.pointer, FileActiveGenerationPointer(reviewRoot).read())
            assertNull(app.kitchenDevTicket)
            assertNull(app.kitchenOperatorHandoff)

            scenario.recreate()
            waitFor(scenario, INITIAL)
            click(scenario, SETUP)
            waitFor(scenario, READY)
            assertArrayEquals(reviewBytes, Files.readAllBytes(reviewReceipt))
            Files.write(reviewReceipt, readBytes)
            assertNull(FaroV5W10ReviewSyntheticSetup.existing(app))
            click(scenario, SETUP)
            waitFor(scenario, DENIED)
            assertArrayEquals(readBytes, Files.readAllBytes(reviewReceipt))
            assertEquals(review.expected.pointer, FileActiveGenerationPointer(reviewRoot).read())
            Files.write(reviewReceipt, reviewBytes) // Restore only this test's own W10 receipt.
            assertEquals(review.pin, checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app)).pin)
            assertEquals(read.expected.pointer, FileActiveGenerationPointer(readRoot).read())
            assertArrayEquals(readBytes, Files.readAllBytes(readReceipt))
            assertEquals(baseline, snapshot(readRoot))
            assertNull(app.kitchenDevTicket)
            assertNull(app.kitchenOperatorHandoff)
        }
    }

    private fun snapshot(root: Path): Map<String, List<Byte>> = Files.walk(root).use { paths ->
        paths.iterator().asSequence().filter { Files.isRegularFile(it) }.associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }

    private fun click(scenario: ActivityScenario<FaroV5V2CoreDevActivity>, label: String) = scenario.onActivity { activity ->
        val button = views(activity.window.decorView).filterIsInstance<Button>().single { it.text == label }
        assertTrue(button.isEnabled)
        assertTrue(button.performClick())
    }

    private fun waitFor(scenario: ActivityScenario<FaroV5V2CoreDevActivity>, expected: String) {
        val until = System.nanoTime() + 60_000_000_000L
        while (System.nanoTime() < until) {
            var found = false
            scenario.onActivity { activity ->
                found = views(activity.window.decorView).filterIsInstance<TextView>().any { it.text == expected }
            }
            if (found) return
            Thread.sleep(100)
        }
        fail("Did not observe: $expected")
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }

    private companion object {
        const val SETUP = "Preparar o verificar copia sintética de Review"
        const val INITIAL = "Copia de Review sin verificar. No concede permisos."
        const val READY = "Copia de Review verificada. No concede permisos de owners."
        const val DENIED = "Copia de Review no disponible. No se concedieron permisos."
    }
}
