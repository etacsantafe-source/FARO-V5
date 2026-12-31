package ar.com.faro.v5.app

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.control.voice.VoiceInputPort
import ar.com.faro.v5.control.voice.VoiceInputRequest
import ar.com.faro.v5.platform.android.voice.AndroidVoiceRecognitionIntentAdapter
import ar.com.faro.v5.platform.android.update.AndroidInstalledUpdateIdentityPort
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.workspace.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh synthetic Alpha79 only. No acoustic claim or network/IA request. */
@RunWith(AndroidJUnit4::class)
class FaroV5PrivateAlphaG2Api35Test {
    @get:Rule val rule=createAndroidComposeRule<FaroV5PrivateAlphaActivity>()
    private val instr get()=InstrumentationRegistry.getInstrumentation()
    private val ctx get()=instr.targetContext
    private fun shell(cmd:String):String = ParcelFileDescriptor.AutoCloseInputStream(
        instr.uiAutomation.executeShellCommand(cmd)).bufferedReader().use{it.readText()}
    private fun expect(m:SemanticsMatcher) = rule.waitUntil(90_000) {
        runCatching{rule.onAllNodes(m).fetchSemanticsNodes().size==1}.getOrDefault(false)
    }
    private fun click(m:SemanticsMatcher) {
        expect(m)
        rule.activityRule.scenario.onActivity { a -> a.window.insetsController?.hide(android.view.WindowInsets.Type.ime()) }
        rule.waitUntil(60_000) {
            var ok=false;rule.activityRule.scenario.onActivity { a ->
                ok=a.hasWindowFocus() && a.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false
            };ok
        }
        val node=rule.onNode(m)
        if(!node.isDisplayed())node.performScrollTo()
        node.assertIsEnabled().performClick();rule.waitForIdle()
    }
    private fun awaitAppFocus() {
        rule.waitUntil(60_000) {
            var focus=false
            rule.activityRule.scenario.onActivity { focus=it.hasWindowFocus() }
            focus
        }
    }
    private fun clickPermissionButton(id:String) {
        val ui=instr.uiAutomation
        val info=ui.serviceInfo
        info.flags=info.flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        ui.serviceInfo=info
        val deadline=android.os.SystemClock.uptimeMillis()+60_000L
        var seen="none"
        while(android.os.SystemClock.uptimeMillis()<deadline) {
            val root=ui.rootInActiveWindow
            val pkg=root?.packageName?.toString()
            if(root!=null && (pkg=="com.android.permissioncontroller" || pkg=="com.google.android.permissioncontroller")) {
                seen=pkg ?: "unknown"
                val nodes=listOf("com.android.permissioncontroller","com.google.android.permissioncontroller")
                    .flatMap { prefix -> root.findAccessibilityNodeInfosByViewId("$prefix:id/$id") }
                val node=nodes.firstOrNull { it.isVisibleToUser && it.isEnabled && it.isClickable }
                if(node!=null) {
                    assertTrue("Actual permission button $id",node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))
                    android.util.Log.i("FARO_G2","PERMISSION_BUTTON_CLICKED_"+id)
                    return
                }
            }
            android.os.SystemClock.sleep(250L)
        }
        fail("Permission controller button $id not observed; controller=$seen")
    }
    private fun typeDraft(value:String) {
        awaitAppFocus()
        val node=rule.onNodeWithTag("alpha-g1-draft")
        node.assertIsEnabled().performClick()
        rule.waitForIdle()
        node.assertIsFocused().performTextInput(value)
        rule.waitForIdle()
        assertEquals(value,draft())
    }
    private fun tag(value:String)=hasTestTag(value)
    private fun waitStatus(value:String) {
        try { rule.waitUntil(300_000) { runCatching {
            rule.onAllNodes(tag("alpha-g2-status") and hasText(value,substring=true)).fetchSemanticsNodes().size==1
        }.getOrDefault(false) } } catch(failure: Throwable) {
            val observed=runCatching { rule.onNodeWithTag("alpha-g2-status").fetchSemanticsNode()
                .config[SemanticsProperties.Text].joinToString { it.text } }.getOrDefault("status ausente")
            throw AssertionError("Expected status "+value+"; observed="+observed,failure)
        }
    }
    private fun draft():String {
        expect(tag("alpha-g1-draft"))
        return rule.onNodeWithTag("alpha-g1-draft").fetchSemanticsNode().config[SemanticsProperties.EditableText].text
    }
    private fun capture(name:String) {
        var ime = false
        rule.activityRule.scenario.onActivity { ime = it.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true }
        if(ime) {
            shell("input keyevent KEYCODE_BACK")
            rule.waitUntil(60_000) {
                var hidden=false
                rule.activityRule.scenario.onActivity { hidden=it.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime())==false }
                hidden
            }
        }
        rule.waitUntil(60_000) {
            var ok=false
            rule.activityRule.scenario.onActivity{ok=it.hasWindowFocus()}
            ok
        }
        val path="/data/local/tmp/faro-alpha-g2-"+name+".png"
        shell("screencap -p $path")
        assertTrue(shell("stat -c %s $path").trim().toLong()>10000)
    }
    private fun themeLight() {
        click(hasContentDescription("Abrir menú"));expect(tag("ux01-drawer"))
        click(hasText("Ajustes") and hasClickAction())
        val choice=tag("ajustes-theme-choice-1")
        expect(choice)
        if(rule.onAllNodes(choice and isSelected()).fetchSemanticsNodes().isEmpty()) click(choice)
        rule.waitUntil(90_000) {
            var ok=false
            runCatching { rule.activityRule.scenario.onActivity {
                ok=it.hasWindowFocus()&&(it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_NO
            } };ok
        }
        if(rule.onAllNodes(tag("ux01-title") and hasText("FARO")).fetchSemanticsNodes().isEmpty()) {
            click(hasContentDescription("Abrir menú"));click(tag("alpha-g1-drawer-chat"))
        }
        expect(tag("alpha-g2-chat"))
    }
    private fun workspace(): WorkspaceRevisionSnapshot {
        val platform=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        return BetaGenesisAlphaChatRead.open(platform,FaroV5PrivateAlphaFinanceRoot.materialGate).use { owner->
            owner.foregroundEntered();owner.confirm()
            (owner.workspace() as BetaGenesisReadResult.Available<WorkspaceRevisionSnapshot>).value
        }
    }
    @Test fun g2CleanLocalVoiceAndExplicitSave() {
        assertEquals(79L,AndroidInstalledUpdateIdentityPort(ctx).current().versionCode)
        expect(tag("alpha-g2-chat"))
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        @Suppress("DEPRECATION") val info=ctx.packageManager.getPackageInfo(ctx.packageName,PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.orEmpty().contains(Manifest.permission.RECORD_AUDIO))
        val adapter=AndroidVoiceRecognitionIntentAdapter()
        val req=VoiceInputRequest("Hablar con FARO","es-AR",12_000)
        val intent=adapter.createOnDeviceIntent(req)
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,false))
        assertEquals(RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY,intent.getStringExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING))
        assertEquals("es-AR",intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        val bundle=Bundle().apply{putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION,arrayListOf("No cobré $800."))}
        val parsed=adapter.parseOnDeviceResults(bundle,req)
        assertEquals(VoiceInputPort.Kind.TRANSCRIPT,parsed.kind())
        assertEquals("No cobré $800.",parsed.transcript())
        assertEquals(VoiceInputPort.Kind.ERROR,adapter.parseOnDeviceResults(Bundle(),req).kind())
        assertTrue(draft().isEmpty())
        rule.onNodeWithTag("alpha-g1-send").assertIsNotEnabled()
        val available=adapter.isOnDeviceAvailable(ctx)
        if(!available) rule.onNodeWithTag("alpha-g1-mic").assertIsNotEnabled()
        // Verify explicit deny/no recording and grant state on this isolated emulator.
        // Acoustic recognition is not assumed available; no synthetic callback is wired into the app.
        if(available) {
            click(tag("alpha-g1-mic"))
            clickPermissionButton("permission_deny_button")
            awaitAppFocus()
            assertEquals(PackageManager.PERMISSION_DENIED,ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
            waitStatus("Permiso denegado")
            click(tag("alpha-g1-mic"))
            clickPermissionButton("permission_allow_foreground_only_button")
            awaitAppFocus()
            waitStatus("Permiso concedido")
        } else {
            // No recognizer: verify that granting permission alone does not create a conversation.
            instr.uiAutomation.grantRuntimePermission(ctx.packageName,Manifest.permission.RECORD_AUDIO)
        }
        assertEquals(PackageManager.PERMISSION_GRANTED,ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO))
        assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        typeDraft("Temporal sin guardar")
        click(tag("alpha-g2-discard"))
        assertEquals("",draft());assertFalse(FaroV5PrivateAlphaFinanceRoot.isEnrollmentPresent(ctx))
        typeDraft("No cobré $800.")
        click(tag("alpha-g2-save"));waitStatus("guardada localmente")
        val snapshot=workspace()
        val saved=snapshot.workspace.conversations.single { isAlphaChatId(it.id) }
        assertEquals(2,snapshot.workspace.conversations.size)
        assertTrue(snapshot.workspace.conversations.any {it.id==ALPHA_FINANCE_WORKSPACE})
        assertEquals(saved.id,snapshot.workspace.activeConversationId)
        // Same authenticated namespace, explicit stored draft, no dispatched turn.
        val platform=FaroV5PrivateAlphaFinanceRoot.financePlatform(ctx)
        BetaGenesisAlphaChatRead.open(platform,FaroV5PrivateAlphaFinanceRoot.materialGate).use { owner->
            owner.foregroundEntered();owner.confirm()
            val selected=(owner.selected(saved.id,snapshot.revision) as BetaGenesisReadResult.Available<BetaWorkspaceSelectedReadback>).value
            assertEquals("No cobré $800.",selected.draft.text);assertTrue(selected.timeline.messages.isEmpty())
            assertTrue(owner.selected(ALPHA_FINANCE_WORKSPACE,snapshot.revision) is BetaGenesisReadResult.Denied)
        }
        BetaGenesisAlphaChatWorkspace.open(platform,FaroV5PrivateAlphaFinanceRoot.materialGate).use { owner->
            owner.foregroundEntered()
            val forbidden=BetaWorkspaceIntent.Select(BetaWorkspaceContext(snapshot.revision,saved.id),ALPHA_FINANCE_WORKSPACE,
                ar.com.faro.v5.kernel.contracts.IdempotencyKey("g2-reserved-denied"))
            assertTrue(runCatching{owner.confirm(forbidden)}.isFailure)
            assertTrue(owner.execute(forbidden) is BetaWorkspaceMutationResult.Denied)
        }
        capture("chat-dark")
        themeLight()
        click(tag("alpha-g2-refresh"));waitStatus("actualizados")
        click(tag("alpha-g2-open-"+saved.id.value));waitStatus("Conversación abierta")
        assertEquals("No cobré $800.",draft())
        capture("chat-light")
        rule.onNodeWithTag("alpha-g1-send").assertIsNotEnabled()
        android.util.Log.i("FARO_G2","G2_CLEAN_EXPLICIT_SAVE_LOCAL_VOICE_CONTRACT_PASS")
        android.util.Log.i("FARO_G2","G2_ACOUSTIC_ON_DEVICE_NOT_CERTIFIED available="+available)
    }
}
