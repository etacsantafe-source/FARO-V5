package ar.com.faro.v5.app

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.UUID

/**
 * New Product First G0 acceptance only. No W11 instruments, synthetic SQL16,
 * network, finance mutation, or user-device operation is involved.
 */
@RunWith(AndroidJUnit4::class)
class S4G0ProductFirstHostAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()

    @Test fun g0T01NewSandboxPackageAndNoNetwork() {
        rule.activityRule.scenario.onActivity { activity ->
            assertEquals(FaroV5ProductFirstDevActivity.PACKAGE_ID, activity.packageName)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
            val pm = activity.packageManager
            assertEquals(PackageManager.PERMISSION_DENIED,
                pm.checkPermission(Manifest.permission.INTERNET, activity.packageName))
            assertEquals(PackageManager.PERMISSION_DENIED,
                pm.checkPermission(Manifest.permission.ACCESS_NETWORK_STATE, activity.packageName))
        }
    }

    @Test fun g0T02ChatIsDirectLauncherWithoutDeveloperButtons() {
        expect(hasContentDescription("Abrir menú") and hasClickAction())
        rule.activityRule.scenario.onActivity { activity ->
            assertFalse(all(activity.window.decorView).filterIsInstance<Button>().any {
                it.text.toString().contains("Abrir Chat local de desarrollo")
            })
        }
    }

    @Test fun g0T03FinanceUnavailableAndNeverInventsZero() {
        openRoot("Finanzas")
        expect(hasText("Esta sección todavía no está disponible en esta versión de prueba."))
        expect(hasText("Saldo: $0"), 0)
    }

    @Test fun g0T04ConversationPersistsAfterHostRecreation() {
        // A clean G0 UID has no active conversation. Only a user gesture may create one.
        val menu = hasContentDescription("Abrir menú") and hasClickAction()
        expect(menu)
        press(menu)
        press(hasContentDescription("Crear una conversación nueva") and hasClickAction() and isEnabled())
        val value = "G0 conversación local " + UUID.randomUUID().toString().take(8)
        val editor = hasSetTextAction()
        rule.waitUntil(60_000) { count(editor) >= 1 }
        rule.onAllNodes(editor)[count(editor) - 1].performTextInput(value)
        press(hasText("Enviar") and hasClickAction() and isEnabled())
        expect(hasText(value))
        rule.activityRule.scenario.recreate()
        expect(menu)
        expect(hasText(value))
    }

    @Test fun g0T05PauseAndResumeReopenRealWorkspaceNotCachedOwner() {
        expect(hasContentDescription("Abrir menú") and hasClickAction())
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        expect(hasContentDescription("Abrir menú") and hasClickAction())
    }

    @Test fun g0T06SymlinkRootFailsClosedWithoutAdoption() {
        withTempRoot { root ->
            val other = Files.createDirectory(root.resolve("other"))
            val link = root.resolve("link")
            Files.createSymbolicLink(link, other)
            assertTrue(runCatching {
                FaroV5V2CoreDevAuthority(link,
                    searchMode = FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY).open()
            }.isFailure)
            assertTrue(Files.isDirectory(other))
            assertTrue(Files.isSymbolicLink(link))
        }
    }

    @Test fun g0T07RootLeaseExcludesSecondSession() {
        withTempRoot { root ->
            val auth = FaroV5V2CoreDevAuthority(root,
                searchMode = FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY)
            auth.open().use {
                assertTrue(runCatching { auth.open().close() }.isFailure)
            }
            auth.open().use { assertTrue(it.searchReadPort is FaroV5WorkspaceSearchSurfaceAdapter) }
        }
    }

    @Test fun g0T08ProductPackageHasDifferentIdentityFromLegacyVariants() {
        val id = FaroV5ProductFirstDevActivity.PACKAGE_ID
        listOf("ar.com.faro.alpha.w11g15dev", "ar.com.faro.alpha.v2coredev",
            "ar.com.faro.alpha.w01financedev", "ar.com.faro.alpha.s3integrateddev",
            "ar.com.faro.alpha").forEach { assertNotEquals(it, id) }
        rule.activityRule.scenario.onActivity { activity ->
            val root = activity.noBackupFilesDir.toPath().toRealPath()
                .resolve(FaroV5ProductFirstDevActivity.PRIVATE_ROOT)
            assertTrue(root.startsWith(activity.noBackupFilesDir.toPath().toRealPath()))
        }
    }

    @Test fun g0T09ManifestHasOnlyProductLauncherActivity() {
        rule.activityRule.scenario.onActivity { activity ->
            @Suppress("DEPRECATION")
            val info = activity.packageManager.getPackageInfo(
                activity.packageName, PackageManager.GET_ACTIVITIES)
            val names = info.activities.orEmpty().map { it.name }
            assertEquals(listOf(FaroV5ProductFirstDevActivity::class.java.name), names)
            assertEquals(1, info.activities.orEmpty().count { it.exported })
        }
    }

    @Test fun g0S01WorkspaceOnlyMintsExactlyOneSearchGrant() {
        withSession(FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY) { session ->
            assertTrue(session.searchReadPort is FaroV5WorkspaceSearchSurfaceAdapter)
            assertEquals(1, grants(session).size)
        }
    }

    @Test fun g0S02LegacyDevStillMintsFourFederatedGrants() {
        withSession(FaroV5V2CoreDevAuthority.SearchMode.LEGACY_FEDERATED) { session ->
            assertTrue(session.searchReadPort is FaroV5FederatedSearchSurfaceAdapter)
            assertEquals(4, grants(session).size)
        }
    }

    @Test fun g0S03RevokedWorkspaceSearchEpochCannotResurrect() {
        withSession(FaroV5V2CoreDevAuthority.SearchMode.WORKSPACE_ONLY) { session ->
            val one = grants(session).single() as FaroV5V2CoreDevSearchReadAuthority
            assertTrue(one.epochOrNull() != null)
            session.revokeSearchReadingOnPause()
            assertNull(one.epochOrNull())
            assertNull(one.epochOrNull())
        }
    }

    @Test fun g0S04NoLegacyLauncherManifestOrIntentModeSelection() {
        rule.activityRule.scenario.onActivity { activity ->
            assertNotEquals("ar.com.faro.v5.app.FaroV5V2CoreDevActivity",
                activity.componentName.className)
            assertFalse(activity.intent.hasExtra("searchMode"))
            assertFalse(activity.intent.hasExtra("financeUpgrade"))
        }
    }

    @Test fun g0S05OtherOwnersRemainUnavailableWithoutBoundPorts() {
        openRoot("Asuntos")
        expect(hasText("Esta sección todavía no está disponible en esta versión de prueba."))
        expect(hasText("Aplicar") and hasClickAction(), 0)
    }

    private fun openRoot(name: String) {
        press(hasContentDescription("Abrir menú") and hasClickAction())
        press(hasText(name) and hasClickAction())
    }

    private fun count(matcher: SemanticsMatcher): Int =
        rule.onAllNodes(matcher).fetchSemanticsNodes().size

    private fun expect(matcher: SemanticsMatcher, number: Int = 1) {
        rule.waitUntil(60_000) { runCatching { count(matcher) == number }.getOrDefault(false) }
    }

    private fun press(matcher: SemanticsMatcher) {
        expect(matcher)
        rule.onNode(matcher).performClick()
    }

    private fun grants(session: FaroV5V2CoreDevAuthority.Session): List<*> {
        val field = session.javaClass.getDeclaredField("searchAccesses")
        field.isAccessible = true
        return field.get(session) as List<*>
    }

    private fun withSession(
        mode: FaroV5V2CoreDevAuthority.SearchMode,
        body: (FaroV5V2CoreDevAuthority.Session) -> Unit,
    ) = withTempRoot { root ->
        FaroV5V2CoreDevAuthority(root, searchMode = mode).open().use(body)
    }

    private fun withTempRoot(body: (Path) -> Unit) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val root = Files.createTempDirectory(app.noBackupFilesDir.toPath().toRealPath(), "g0-isolated-")
        try { body(root) } finally {
            Files.walk(root).use { walk ->
                walk.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
    }

    private fun all(root: View): Sequence<View> = sequence {
        yield(root)
        if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(all(root.getChildAt(i)))
    }
}
