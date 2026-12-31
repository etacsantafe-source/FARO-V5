package ar.com.faro.v5.app

import android.os.Process
import android.content.res.Configuration
import android.widget.TextView
import android.view.View
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import ar.com.faro.v5.platform.android.update.AndroidUpdateArtifactInspector
import ar.com.faro.v5.platform.android.update.AndroidUpdateInstallReadiness
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Only the newly introduced alpha update boundary. A1 navigation originals are retained. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaUpdateApi35Test {
    @get:Rule val rule = createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instr.targetContext
    private val app get() = ctx.applicationContext as FaroV5PrivateAlphaApplication
    private val configuration get() = FaroV5PrivateAlphaUpdateController.configuration()
    private fun title(label: String) = hasTestTag("ux01-title") and hasText(label)
    private fun expect(m: SemanticsMatcher) {
        rule.waitUntil(60_000) { runCatching { rule.onAllNodes(m).fetchSemanticsNodes().size == 1 }.getOrDefault(false) }
    }
    private fun foreground() {
        rule.waitUntil(60_000) {
            var ok = false
            runCatching { rule.activityRule.scenario.onActivity {
                ok = it.hasWindowFocus() && it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            } }
            ok
        }
        rule.waitForIdle()
    }
    private fun click(m: SemanticsMatcher, scroll: Boolean = false) {
        expect(m); val n = rule.onNode(m)
        if(scroll && !n.isDisplayed()) n.performScrollTo()
        foreground(); n.assertIsDisplayed().performTouchInput { click(center) }; rule.waitForIdle()
    }
    private fun isG1Host():Boolean = AndroidInstalledUpdateIdentityPort(ctx).current().versionCode>=78L
    private fun openDrawer() {
        click(if(isG1Host()) hasContentDescription("Abrir menú") else hasTestTag("d14-nav-MORE"))
        expect(hasTestTag("ux01-drawer"))
    }
    private fun chat() {
        if(isG1Host()) { openDrawer();click(hasTestTag("alpha-g1-drawer-chat"), true) }
        else click(hasTestTag("d14-nav-CHAT"))
        expect(title("FARO"))
    }
    private fun ajustes() {
        openDrawer()
        click(hasText("Ajustes") and hasClickAction(), true); expect(title("Ajustes"))
    }
    private fun assertDarkSaved() {
        rule.waitUntil(60_000) {
            var ok = false
            runCatching { rule.activityRule.scenario.onActivity {
                ok = it.hasWindowFocus() &&
                    (it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            } }
            ok
        }
        expect(title("FARO") or title("Ajustes"))
        if (rule.onAllNodes(title("FARO")).fetchSemanticsNodes().isNotEmpty()) ajustes()
        val choice = hasTestTag("ajustes-theme-choice-2")
        expect(choice); rule.onNode(choice).assertIsSelected()
    }

    @Test fun u01AlphaLabelsAndUpdateControls() {
        expect(title("FARO")); ajustes()
        expect(hasText("Datos locales")); expect(hasText(if(AndroidInstalledUpdateIdentityPort(ctx).current().versionCode>=80L) "Internet: actualizaciones e IA con consentimiento" else "Internet solo para actualizaciones"))
        click(hasTestTag("ajustes-update-detail"), true)
        expect(hasTestTag("alpha-update-status"))
        expect(hasTestTag("alpha-update-check"))
        assertEquals(0, rule.onAllNodes(hasTestTag("alpha-update-install")).fetchSemanticsNodes().size)
        click(hasTestTag("d14-nav-FINANZAS")); expect(title("Finanzas"))
        rule.waitUntil(60_000) {
            var shown = false
            rule.activityRule.scenario.onActivity {
                shown = it.window.decorView.findViewWithTag<View>("d25-dev-badge")?.isShown == true
            }
            shown
        }
        rule.activityRule.scenario.onActivity {
            assertEquals("FARO Alfa", it.window.decorView.findViewWithTag<TextView>("d25-dev-badge").text.toString())
            assertTrue(it.window.decorView.findViewWithTag<TextView>("d25-dev-disclosure").text.toString().contains("Sin datos cargados"))
            assertEquals("No disponible", it.window.decorView.findViewWithTag<TextView>("d25-total-value").text.toString())
        }
    }

    private fun asset(name: String): File = File(ctx.cacheDir, name).apply {
        instr.context.assets.open(name).use { source -> outputStream().use { source.copyTo(it) } }
    }

    @Test fun u02StageRejectAndCommitWithAndroidConsent() {
        expect(title("FARO")); ajustes(); foreground()
        val choice = hasTestTag("ajustes-theme-choice-2")
        expect(choice)
        if(rule.onAllNodes(choice and isSelected()).fetchSemanticsNodes().isEmpty()) click(choice,true)
        assertDarkSaved(); chat(); foreground()
        val runtime = app.updateRuntime
        assertEquals(AndroidUpdateInstallReadiness.BlockReason.NONE, runtime.readiness())
        val installedPort = AndroidInstalledUpdateIdentityPort(ctx)
        val installed = installedPort.current()
        val inspector = AndroidUpdateArtifactInspector(ctx)
        val apk = asset("faro-alpha-update-b.apk")
        val wrong = asset("faro-alpha-wrong-signer.apk")
        val identity = inspector.inspect(apk)
        val wrongIdentity = inspector.inspect(wrong)
        assertEquals(ctx.packageName, identity.packageName)
        assertTrue(identity.versionCode > installed.versionCode)
        assertEquals(installed.signingIdentity, identity.signingIdentity)
        assertNotEquals(installed.signingIdentity, wrongIdentity.signingIdentity)
        val candidate = UpdateManifestCandidate(
            sourceIdentity = configuration.manifestUrl, channel = configuration.channel,
            packageName = identity.packageName, versionCode = identity.versionCode, versionName = identity.versionName,
            minimumSourceVersionCode = installed.versionCode,
            artifactUri = FaroV5PrivateAlphaUpdateController.RELEASE_ROOT + "FARO-alpha-" + identity.versionCode + ".apk",
            artifactSha256 = identity.sha256, declaredSizeBytes = identity.byteCount,
        )
        fun stage(file: File, manifest: UpdateManifestCandidate): VerifiedStagedUpdate {
            val stagePort = FileUpdateArtifactStagePort(
                stagingRoot = File(ctx.noBackupFilesDir, "faro-v5-update-staging").toPath(),
                download = UpdateArtifactDownloadPort { Files.newInputStream(file.toPath()) })
            return UpdateStageUseCase(stagePort, stagePort,
                UpdateArtifactInspectionPort { inspector.inspect(stagePort.pathFor(it).toFile()) },
                installedPort, configuration.channel).stage(manifest)
        }
        assertTrue(UpdateCheckPolicy.evaluate(installed, candidate, configuration.channel) is UpdateEligibility.Available)
        assertTrue(UpdateCheckPolicy.evaluate(installed, candidate.copy(channel="other"), configuration.channel) is UpdateEligibility.Rejected)
        assertTrue(UpdateCheckPolicy.evaluate(installed, candidate.copy(packageName="ar.com.invalid"), configuration.channel) is UpdateEligibility.Rejected)
        assertTrue(UpdateCheckPolicy.evaluate(installed, candidate.copy(versionCode=installed.versionCode-1,
            minimumSourceVersionCode=installed.versionCode-1), configuration.channel) is UpdateEligibility.Rejected)
        assertTrue("Wrong hash must fail",runCatching {stage(apk,candidate.copy(artifactSha256=UpdateSha256("0".repeat(64))))}.isFailure)
        assertTrue("Wrong signing certificate must fail",runCatching {stage(wrong,candidate.copy(
            artifactSha256=wrongIdentity.sha256,declaredSizeBytes=wrongIdentity.byteCount))}.isFailure)
        val verified=stage(apk,candidate)
        apk.delete(); wrong.delete()
        File(ctx.filesDir,"a2-before").writeText("${Process.myPid()}\n${ctx.applicationInfo.uid}\n${installed.versionCode}\n")
        val result=runtime.install(configuration,verified)
        assertTrue(result is FaroV5UpdateInstallResult.Attempted)
        val attempted=result as FaroV5UpdateInstallResult.Attempted
        assertEquals(UpdateInstallObservationKind.SESSION_ACTIVE,attempted.observation.kind)
        File(ctx.filesDir,"a2-install-id").writeText(attempted.expectedInstallId)
        val store=FileUpdateControlStore(app.updateRoot)
        val deadline=System.nanoTime()+30_000_000_000L
        while(System.nanoTime()<deadline) {
            val observed=store.read(ExpectedInstallId(attempted.expectedInstallId))
            if(observed?.phase==UpdateLifecyclePhase.AWAITING_USER_ACTION) {
                File(ctx.filesDir,"a2-pending").writeText(observed.phase.name)
                android.util.Log.i("FARO_A2","AWAITING_USER_ACTION ${attempted.expectedInstallId}")
                return
            }
            if(observed?.phase in listOf(UpdateLifecyclePhase.FAILED, UpdateLifecyclePhase.EFFECT_UNKNOWN,UpdateLifecyclePhase.CANCELLED)) error("Unexpected phase ${observed?.phase}")
            Thread.sleep(100)
        }
        error("Android consent callback was not observed")
    }
    @Test fun u03VerifyAfterReplacementAndColdRestart() {
        expect(title("FARO"))
        val before=File(ctx.filesDir,"a2-before").readLines()
        assertNotEquals(before[0].toInt(),Process.myPid())
        assertEquals(before[1].toInt(),ctx.applicationInfo.uid)
        val id=ExpectedInstallId(File(ctx.filesDir,"a2-install-id").readText().trim())
        assertEquals("AWAITING_USER_ACTION",File(ctx.filesDir,"a2-pending").readText())
        val store=FileUpdateControlStore(app.updateRoot)
        var entry: UpdateControlEntry?=null
        val deadline=System.nanoTime()+60_000_000_000L
        while(System.nanoTime()<deadline) {
            entry=store.read(id)
            if(entry?.phase==UpdateLifecyclePhase.INSTALLED) break
            Thread.sleep(100)
        }
        val completed=requireNotNull(entry)
        assertEquals(UpdateLifecyclePhase.INSTALLED,completed.phase)
        assertTrue(store.pending().isEmpty())
        val now=AndroidInstalledUpdateIdentityPort(ctx).current()
        assertEquals(completed.expectedInstall.packageName,now.packageName)
        assertEquals(completed.expectedInstall.targetVersionCode,now.versionCode)
        assertTrue(now.versionCode>before[2].toLong())
        assertEquals(completed.expectedInstall.installedIdentityAtPreparation.signingIdentity,now.signingIdentity)
        val stage=FileUpdateArtifactStagePort(File(ctx.noBackupFilesDir,"faro-v5-update-staging").toPath(), UpdateArtifactDownloadPort { error("no download") })
        assertFalse(Files.exists(stage.pathFor(completed.expectedInstall.staged.artifactId)))
        ajustes(); assertDarkSaved()
        android.util.Log.i("FARO_A2","INSTALLED same_uid=${ctx.applicationInfo.uid} version=${now.versionCode} preference=DARK")
    }
}
