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
import ar.com.faro.v5.kernel.apply.ReviewedConversationApplyResult
import ar.com.faro.v5.kernel.contracts.ConversationId
import ar.com.faro.v5.kernel.contracts.ConversationPlanReviewState
import ar.com.faro.v5.maintenance.Sql16DevBootstrapImage
import ar.com.faro.v5.maintenance.Sql16DevObjectiveCreateGrant
import ar.com.faro.v5.maintenance.Sql16DevObjectiveCreateHost
import ar.com.faro.v5.owner.objectives.api.ObjectiveDetail
import ar.com.faro.v5.owner.objectives.api.ObjectiveId
import ar.com.faro.v5.owner.objectives.api.ObjectiveReviewedEdit
import ar.com.faro.v5.owner.objectives.api.ObjectiveTitle
import ar.com.faro.v5.store.reality.RealityMaintenanceInspection
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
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
class S4W10Sql16ObjectiveCreateAndroidTest {
    @Test fun independentObjectiveReviewCreatesOneSql16ReceiptWithoutTouchingOtherOwners() {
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
        val before = inspection(app, e)
        val epoch = AtomicLong(71L)
        val actor = grant("w10-objective-owner-test", 71L, epoch)
        assertTrue(runCatching {
            Sql16DevObjectiveCreateGrant("w10-objective-owner-test", 71L, epoch::get, { true },
                ConversationId("kitchen-dev-chat"),
                ObjectiveReviewedEdit(ObjectiveId.of("unrelated-objective"), ObjectiveTitle.of("Objetivo ajeno"),
                    ObjectiveDetail.of("Sólo la prueba de rechazo")))
        }.isFailure)
        val expired = pinned(app, e, actor) { host ->
            val review = checkNotNull(runBlocking { host.submit("before-revocation", 1_760_000_000_000L) })
            assertEquals(ConversationPlanReviewState.PENDING, review.state)
            assertTrue(host.apply(review.context()) is ReviewedConversationApplyResult.Denied)
            checkNotNull(runBlocking { host.approve(review.context()) })
        }
        assertEquals(before, inspection(app, e))
        pinned(app, e, grant("w10-other-owner-test", 71L, epoch)) { host ->
            assertTrue(host.apply(expired.context()) is ReviewedConversationApplyResult.Denied)
            assertNull(runBlocking { host.observe() })
        }
        epoch.incrementAndGet()
        assertTrue(runCatching { pinned(app, e, actor) { it.apply(expired.context()) } }.isFailure)
        val replacement = grant("w10-objective-owner-test", 72L, epoch)
        val approved = pinned(app, e, replacement) { host ->
            assertTrue(host.apply(expired.context()) is ReviewedConversationApplyResult.Denied)
            val review = checkNotNull(runBlocking { host.submit("fresh-objective", 1_760_000_000_123L) })
            checkNotNull(runBlocking { host.approve(review.context()) })
        }
        assertEquals(before, inspection(app, e))
        val commit = pinned(app, e, replacement) { host ->
            val result = host.apply(approved.context()) as ReviewedConversationApplyResult.Committed
            assertEquals(result.receipt, (host.apply(result.review.context()) as ReviewedConversationApplyResult.Committed).receipt)
            result
        }
        epoch.incrementAndGet()
        pinned(app, e, grant("w10-objective-owner-test", 73L, epoch)) { host ->
            val proof = checkNotNull(runBlocking { host.observe() })
            assertEquals(commit.receipt, proof.receipt)
            assertEquals(e.expected.pointer, proof.generation)
            assertEquals("w10-objective-fixed-dev", proof.record.id.value)
            assertEquals("Objetivo sintético W10", proof.record.title.value)
        }
        val after = inspection(app, e)
        assertEquals(before.objectiveCount + 1, after.objectiveCount)
        assertEquals(before.objectiveRevision + 1, after.objectiveRevision)
        assertEquals(before.applyAttemptCount + 1, after.applyAttemptCount)
        assertEquals(before.executionReceiptCount + 1, after.executionReceiptCount)
        assertEquals(before.financeEntryCount, after.financeEntryCount)
        assertEquals(before.financeRevision, after.financeRevision)
        assertEquals(before.matterCount, after.matterCount)
        assertEquals(before.matterRevision, after.matterRevision)
        assertEquals(before.outboxEffectCount, after.outboxEffectCount)
    }

    private fun grant(principal: String, epoch: Long, live: AtomicLong): Sql16DevObjectiveCreateGrant =
        Sql16DevObjectiveCreateGrant(principal, epoch, live::get, { true }, ConversationId("kitchen-dev-chat"),
            ObjectiveReviewedEdit(ObjectiveId.of("w10-objective-fixed-dev"), ObjectiveTitle.of("Objetivo sintético W10"),
                ObjectiveDetail.of("Sólo DEV, sin vínculos ni importes")))

    private fun <T> pinned(app: android.content.Context, e: FaroV5W10ReviewSyntheticSetup.Enrolled,
        grant: Sql16DevObjectiveCreateGrant, block: (Sql16DevObjectiveCreateHost) -> T): T =
        FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, SingleProcessMaterialWriteGate(), { true },
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use { owner ->
            owner.withPinnedObjectiveCreateDevOnly(Sql16DevBootstrapImage.Result(e.root, e.expected.seal), e.expected.operation,
                e.expected.pointer, e.pin, grant, block)
        }

    private fun inspection(app: android.content.Context, e: FaroV5W10ReviewSyntheticSetup.Enrolled): RealityMaintenanceInspection {
        val gate = SingleProcessMaterialWriteGate()
        return FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(e.root, gate, { true },
            FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)).use { owner ->
            Sql16DevSyntheticEnrollment.verify(e.root, owner, e.expected, e.pin)
            val selected = FileActiveGenerationPointer(e.root)
            val database = FileStorageGenerationLayout(e.root).requireStaged(e.expected.pointer.generationId)
                .directory.resolve(GenerationStoreFiles.REALITY)
            RealityStore(database.toString(), planningStage8 = true, materialWriteGate = gate,
                householdActive16DevReadOnly = { selected.read() == e.expected.pointer }).use { reality ->
                reality.maintenance.inspect()
            }
        }
    }

    private fun views(view: View): Sequence<View> = sequence {
        yield(view)
        if (view is ViewGroup) for (i in 0 until view.childCount) yieldAll(views(view.getChildAt(i)))
    }
}
