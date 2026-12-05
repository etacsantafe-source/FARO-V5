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
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W09Sql16SyntheticSetupAndroidTest {
    @Test fun normalLauncherEnrollsOnlyAuthenticSyntheticCopyAndRevalidatesAfterRotation() {
        val test = InstrumentationRegistry.getInstrumentation()
        val app = test.targetContext.applicationContext as FaroV5V2CoreDevApplication
        assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val parent = app.noBackupFilesDir.toPath().toRealPath()
        val root = parent.resolve(FaroV5W09Sql16SyntheticSetup.ROOT)
        val receipt = parent.resolve(FaroV5W09Sql16SyntheticSetup.RECORD)
        val launcher = checkNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        // Inputs to the exported ordinary launcher cannot claim an enrollment.
        launcher.putExtra("sql16Root", root.toString()).putExtra("expectedSeal", "0".repeat(64))
        launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<FaroV5V2CoreDevActivity>(launcher).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(activity.resources.configuration.fontScale >= 1.9f)
                assertNotNull(views(activity.window.decorView).filterIsInstance<Button>().firstOrNull { it.text == SETUP })
            }
            assertTrue(Files.notExists(root))
            assertTrue(Files.notExists(receipt))
            Files.createDirectory(root)
            click(scenario)
            waitFor(scenario, DENIED)
            Files.list(root).use { assertEquals(0L, it.count()) }
            assertTrue(Files.notExists(receipt))
            Files.delete(root) // The test removes only its own empty adversarial directory.
            click(scenario)
            waitFor(scenario, READY)
            val pointer = checkNotNull(FileActiveGenerationPointer(root).read())
            val accepted = Files.readAllBytes(receipt)
            assertEquals(130, accepted.size)
            assertNull(app.kitchenDevTicket)

            scenario.recreate()
            waitFor(scenario, INITIAL)
            click(scenario)
            waitFor(scenario, READY)
            assertEquals(pointer, FileActiveGenerationPointer(root).read())
            assertArrayEquals(accepted, Files.readAllBytes(receipt))
            assertNull(app.kitchenDevTicket)

            val corrupt = accepted.clone().also { data ->
                data[65] = if (data[65] == '0'.code.toByte()) '1'.code.toByte() else '0'.code.toByte()
            }
            Files.write(receipt, corrupt)
            click(scenario)
            waitFor(scenario, DENIED)
            assertArrayEquals(corrupt, Files.readAllBytes(receipt))
            assertEquals(pointer, FileActiveGenerationPointer(root).read())
            assertNull(app.kitchenDevTicket)
        }
    }

    private fun click(scenario: ActivityScenario<FaroV5V2CoreDevActivity>) = scenario.onActivity { activity ->
        val button = views(activity.window.decorView).filterIsInstance<Button>().single { it.text == SETUP }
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
        const val SETUP = "Preparar o verificar copia SQL16 sintética"
        const val INITIAL = "Copia sintética sin verificar. No concede acceso a datos."
        const val READY = "Copia SQL16 sintética verificada. Sin permisos de lectura."
        const val DENIED = "Copia SQL16 sintética no disponible. No se concedieron permisos."
    }
}
