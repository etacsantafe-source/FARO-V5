package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class S4P0AExactObligationAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val pesos = "Consultar cuenta demo ARS"
    private val dollars = "Consultar cuenta demo USD"
    private val usdBalance = "Saldo al corte: USD 275,00"
    private val arsBalance = "Saldo al corte: ARS 50,00"
    private val none = "Elegí una cuenta para consultar."

    @Test fun onlyTheAccountAndWindowCanOpenTheVerifiedExactObligation() {
        mounted()
        lateinit var financeRoot: Path
        lateinit var demoRoot: Path
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(35, android.os.Build.VERSION.SDK_INT)
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            val parent = it.noBackupFilesDir.toPath()
            financeRoot = parent.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
            demoRoot = parent.resolve(ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_ROOT)
        }
        finance()
        awaitNative { text("p003a-status") == none && text("p0a-obligation-detail") == null }
        press(pesos)
        awaitNative { text("p003a-current") == arsBalance && text("p0a-obligation-detail") == null }
        var baseline = emptyList<String>()
        withFocusedView { baseline = monthly() }
        assertEquals(12, baseline.size)
        val original = durableRealityFiles(financeRoot)
        press("Consultar obligaciones de este período")
        awaitNative(55_000) { text("p0a-obligation-row") == "Abrir obligación p0a-ars-current" }
        assertTrue(durableRealityFiles(demoRoot).isNotEmpty())
        val before = durableRealityFiles(demoRoot)
        withFocusedView {
            assertNull(text("p0a-obligation-detail"))
            assertFalse(nodes().filterIsInstance<TextView>().any { "p0a-unassigned" in it.text.toString() })
        }
        press("Abrir obligación p0a-ars-current")
        awaitNative { text("p0a-obligation-detail") != null }
        withFocusedView {
            val detail = checkNotNull(text("p0a-obligation-detail"))
            assertTrue("Detalle observado: $detail",
                detail.contains("p0a-ars-current") && detail.contains("p003a-caja-ars · ARS") &&
                    detail.contains("Importe ARS 12,34") && (detail.contains("Vencida") || detail.contains("Vence hoy")))
        }
        press("Desde +36 meses")
        awaitNative { text("p003b-window")?.startsWith("Meses M+36") == true &&
            text("p0a-obligation-detail") == null && monthly() == baseline }
        press("Consultar obligaciones de este período")
        awaitNative(55_000) { text("p0a-obligation-row") == "Abrir obligación p0a-ars-m36" }
        press("Abrir obligación p0a-ars-m36")
        awaitNative { text("p0a-obligation-detail")?.let {
            "Importe ARS 23,45" in it && "Planificada" in it &&
                java.time.YearMonth.now().plusMonths(36).toString() in it
        } == true }
        press(dollars)
        awaitNative { text("p003a-current") == usdBalance && text("p0a-obligation-detail") == null }
        press("Consultar obligaciones de este período")
        awaitNative { nodes().filterIsInstance<TextView>().any {
            it.text.toString() == "Sin obligaciones asignadas en esta copia y período."
        } && text("p0a-obligation-row") == null && text("p0a-obligation-detail") == null }
        assertEquals(before, durableRealityFiles(demoRoot))
        assertEquals(original, durableRealityFiles(financeRoot))
        rule.onNode(menu).performClick()
        val start = hasText("Inicio") and hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(start).fetchSemanticsNodes().size == 1 }
        rule.onNode(start).performScrollTo().performClick()
        awaitNative { findViewWithTag<View>("p0a-obligation-detail") == null }
    }

    @Test fun invalidWitnessAndLostFocusRedactTheExactDetail() {
        mounted()
        lateinit var witness: Path
        rule.activityRule.scenario.onActivity {
            witness = it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.OBLIGATION_RECORD)
        }
        finance()
        press(pesos)
        awaitNative { text("p003a-current") == arsBalance }
        press("Consultar obligaciones de este período")
        awaitNative(55_000) { text("p0a-obligation-row") == "Abrir obligación p0a-ars-current" }
        press("Abrir obligación p0a-ars-current")
        awaitNative { text("p0a-obligation-detail") != null }

        val authentic = Files.readAllBytes(witness)
        try {
            Files.write(witness, "invalid disposable observation witness".toByteArray())
            awaitNative { text("p0a-obligation-detail") == null && text("p0a-obligation-row") == null }
            press(pesos)
            awaitNative { text("p003a-current") == arsBalance }
            press("Consultar obligaciones de este período")
            awaitNative { nodes().filterIsInstance<TextView>().any {
                it.text.toString() == "Obligaciones no disponibles; no se muestran datos."
            } && text("p0a-obligation-row") == null }
        } finally { Files.write(witness, authentic) }

        press("Consultar obligaciones de este período")
        awaitNative { text("p0a-obligation-row") == "Abrir obligación p0a-ars-current" }
        press("Abrir obligación p0a-ars-current")
        awaitNative { text("p0a-obligation-detail") != null }
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        awaitNative { text("p0a-obligation-detail") == null && text("p003a-current") == null }
    }

    private fun mounted() = rule.waitUntil(60_000) {
        try { rule.onAllNodes(menu).fetchSemanticsNodes().size == 1 }
        catch (e: IllegalStateException) {
            if (e.message?.startsWith("No compose hierarchies found in the app") != true) throw e
            false
        }
    }

    private fun finance() {
        // Drawer selection is navigation, not permission to access Finance.
        // Use its canonical accessibility action, then verify destination before a real owner gesture.
        rule.onNode(menu).performClick()
        val entry = hasText("Finanzas") and hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(entry).fetchSemanticsNodes().size == 1 }
        rule.onNode(entry).performScrollTo().performClick()
        val destination = hasText("Finanzas") and !hasClickAction()
        rule.waitUntil(45_000) { rule.onAllNodes(destination).fetchSemanticsNodes().isNotEmpty() }
        android.util.Log.i("FaroP003ADev", "Finance destination reached by drawer action")
        try {
            awaitNative { findViewWithTag<View>("p003a-finance") != null }
        } catch (failure: AssertionError) {
            val fallback = rule.onAllNodesWithText("No disponible", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
            var focused = false
            var composedHost = false
            rule.activityRule.scenario.onActivity {
                focused = it.hasWindowFocus()
                val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("financeView")
                field.isAccessible = true
                composedHost = field.get(it) != null
            }
            throw AssertionError("Finance route reached: nativeMount=$composedHost, fallback=$fallback, focus=$focused", failure)
        }
    }

    private fun press(label: String) = withFocusedView { assertTrue(button(label).performClick()) }

    private fun withFocusedView(block: View.() -> Unit) {
        awaitNative { hasWindowFocus() && findViewWithTag<View>("p003a-finance") != null }
        rule.activityRule.scenario.onActivity { activity ->
            assertTrue(activity.hasWindowFocus())
            rootView(activity).block()
        }
    }

    private fun awaitNative(limit: Long = 35_000, condition: View.() -> Boolean) {
        val stop = SystemClock.elapsedRealtime() + limit
        while (SystemClock.elapsedRealtime() < stop) {
            var ready = false
            rule.activityRule.scenario.onActivity { ready = rootView(it).condition() }
            if (ready) return
            SystemClock.sleep(100)
        }
        var status: String? = null
        rule.activityRule.scenario.onActivity { activity ->
            val root = rootView(activity)
            status = listOf(root.text("p003a-status"), root.text("p0a-obligation-row"),
                root.text("p0a-obligation-detail"), root.nodes().filterIsInstance<TextView>()
                    .map { it.text.toString() }.filter { it.startsWith("Detalle no disponible") ||
                        it.startsWith("Obligaciones no disponibles") }.toList()).toString()
        }
        throw AssertionError("No se alcanzó estado de Finanzas; estado=$status")
    }

    private fun hasFinance(): Boolean {
        var present = false
        rule.activityRule.scenario.onActivity { present = rootView(it).findViewWithTag<View>("p003a-finance") != null }
        return present
    }

    private fun rootView(activity: FaroV5ProductFirstDevActivity) = activity.window.decorView
    private fun View.text(name: String): String? = findViewWithTag<TextView>(name)?.text?.toString()
    private fun View.monthly() = nodes().filterIsInstance<TextView>().filter { it.tag == "p003a-month" }
        .map { it.text.toString() }.toList()
    private fun View.button(label: String) = nodes().filterIsInstance<Button>().single { it.text.toString() == label }
    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes)
        if (this@nodes is ViewGroup) {
            val group = this@nodes
            for (index in 0 until group.childCount) yieldAll(group.getChildAt(index).nodes())
        }
    }

    private fun durableRealityFiles(root: Path): Map<String, List<Byte>> = Files.walk(root).use { files ->
        files.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }
}
