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
import ar.com.faro.v5.kernel.contracts.AtomicApplyTransactionDecision
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.kernel.contracts.TransactionId
import ar.com.faro.v5.maintenance.FileActiveGenerationPointer
import ar.com.faro.v5.maintenance.FileSql16DevRootLeaseOwner
import ar.com.faro.v5.maintenance.FileStorageGenerationLayout
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment
import ar.com.faro.v5.store.reality.RealityStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4W10Sql16PlanningAdmissionAndroidTest {
    @Test fun readablePlanningTablesDoNotAuthorizeMaterialEntryInSignedSql16Root() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        val launch = checkNotNull(app.packageManager.getLaunchIntentForPackage(app.packageName))
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<FaroV5V2CoreDevActivity>(launch).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(activity.resources.configuration.fontScale >= 1.9f)
                val button = views(activity.window.decorView).filterIsInstance<Button>()
                    .single { it.text.toString() == "Preparar o verificar copia sintética de Review" }
                assertTrue(button.isEnabled && button.performClick())
            }
            val deadline = System.nanoTime() + 60_000_000_000L
            var ready = false
            while (!ready && System.nanoTime() < deadline) {
                scenario.onActivity { activity ->
                    ready = views(activity.window.decorView).filterIsInstance<TextView>().any {
                        it.text.toString() == "Copia de Review verificada. No concede permisos de owners."
                    }
                }
                if (!ready) Thread.sleep(100)
            }
            assertTrue("W10 technical enrollment not verified", ready)
        }

        val e = checkNotNull(FaroV5W10ReviewSyntheticSetup.existing(app))
        val gate = SingleProcessMaterialWriteGate()
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, gate, { true },
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use { owner ->
            Sql16DevSyntheticEnrollment.verify(e.root, owner, e.expected, e.pin)
            val selected = FileActiveGenerationPointer(e.root)
            assertEquals(e.expected.pointer, selected.read())
            val database = FileStorageGenerationLayout(e.root).requireStaged(e.expected.pointer.generationId)
                .directory.resolve(GenerationStoreFiles.REALITY)
            RealityStore(database.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { selected.read() == e.expected.pointer }).use { reality ->
                val health = reality.maintenance.inspect()
                assertEquals(16, health.schemaVersion)
                assertTrue(health.integrityHealthy && health.foreignKeysHealthy)
                val objectives = reality.objectivePersistence.read()
                val matters = reality.matterPersistence.read()
                var callbackEntered = false
                val blocked = TransactionId("w10-m0-denied-planning")
                val failure = runCatching {
                    // Never mutate in the denied path, even if the admission guard regresses.
                    reality.run(blocked) {
                        callbackEntered = true
                        AtomicApplyTransactionDecision.Rollback(Unit)
                    }
                }.exceptionOrNull()
                assertTrue("Expected dedicated material admission denial, got: " + failure, failure is IllegalStateException)
                assertFalse("No transaction callback may be entered without an owner write profile", callbackEntered)
                assertEquals(objectives, reality.objectivePersistence.read())
                assertEquals(matters, reality.matterPersistence.read())
                assertNull(reality.applyAttemptLookup.find(blocked))
                assertNull(reality.executionReceiptLookup.find(blocked))
                assertEquals(e.expected.pointer, selected.read())
            }
        }
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }
}
