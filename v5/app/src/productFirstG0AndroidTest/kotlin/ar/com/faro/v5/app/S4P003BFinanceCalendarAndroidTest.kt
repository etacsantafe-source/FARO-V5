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
class S4P003BFinanceCalendarAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private val menu = hasContentDescription("Abrir menú") and hasClickAction()
    private val pesos = "Consultar cuenta demo ARS"
    private val dollars = "Consultar cuenta demo USD"
    private val usdBalance = "Saldo al corte: USD 275,00"
    private val arsBalance = "Saldo al corte: ARS 50,00"
    private val none = "Elegí una cuenta para consultar."

    @Test fun calendarWindowsPreserveChartAccountAndLifecycle() {
        mounted()
        var financeRoot: Path? = null
        var objectiveRoot: Path? = null
        var record: Path? = null
        rule.activityRule.scenario.onActivity {
            assertEquals(2f, it.resources.configuration.fontScale, 0.001f)
            val home = it.noBackupFilesDir.toPath()
            financeRoot = home.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
            objectiveRoot = home.resolve(FaroV5ProductObjectiveSyntheticEnrollment.ROOT)
            record = home.resolve(FaroV5ProductFinanceSyntheticRead.RECORD)
        }
        val root = checkNotNull(financeRoot)
        val witness = checkNotNull(record)
        assertFalse(Files.exists(root))
        finance()
        awaitNative { text("p003a-status") == none && text("p003a-current") == null }
        assertFalse(Files.exists(root))
        press(pesos)
        awaitNative(50_000) { text("p003a-current") == arsBalance }
        assertTrue(Files.isRegularFile(witness))
        assertFalse(Files.exists(checkNotNull(objectiveRoot)))
        val before = durableRealityFiles(root)
        assertTrue(before.size >= 2)
        awaitNative {
            val monthly = monthly()
            monthly.size == 12 && monthly.any { "Importe no disponible" in it } &&
                monthly.any { "ARS -30,00" in it && "Observado" in it } &&
                monthly.any { "Estimado" in it } && monthly.none { "USD" in it }
        }
        val baselineMonths = java.util.concurrent.atomic.AtomicReference<List<String>>()
        val selectedMonth = java.time.YearMonth.now()
        val fmt = java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.forLanguageTag("es-AR"))
        withFocusedView { baselineMonths.set(monthly()) }
        for (offset in listOf(7, 12, 36)) {
            press("Desde +$offset meses")
            awaitNative {
                val detail = nodes().filterIsInstance<TextView>().filter { it.tag == "p003b-detail" }.toList()
                text("p003b-window")?.startsWith("Meses M+$offset a M+${offset + 5}") == true &&
                    detail.size == 6 && detail.mapIndexed { i, row ->
                        row.text.startsWith(fmt.format(selectedMonth.plusMonths(offset.toLong() + i))) &&
                            "Estimado" in row.text && "USD" !in row.text
                    }.all { it } && text("p003a-current") == arsBalance && monthly() == baselineMonths.get()
            }
        }
        press("Mes actual")
        awaitNative { text("p003b-window")?.startsWith("Meses M+0 a M+5") == true }

        // Two gestures before an IO result can be rendered: the later selection wins.
        withFocusedView {
            assertTrue(button(pesos).performClick())
            assertTrue(button(dollars).performClick())
            assertNull(text("p003a-current"))
        }
        awaitNative { text("p003a-current") == usdBalance && monthly().all { "ARS" !in it } &&
            text("p003b-window")?.startsWith("Meses M+0 a M+5") == true }
        press("Desde +36 meses")
        awaitNative { text("p003a-current") == usdBalance &&
            text("p003b-window")?.startsWith("Meses M+36 a M+41") == true }
        assertEquals(before, durableRealityFiles(root))

        val original = Files.readAllBytes(witness)
        val damaged = "witness altered in disposable DEV test".toByteArray(Charsets.US_ASCII)
        try {
            Files.write(witness, damaged)
            awaitNative { text("p003a-current") == null && text("p003b-window") == null && text("p003a-status") == none }
            press(dollars)
            awaitNative { text("p003a-status") == "Proyección no disponible. No se muestran importes." }
            assertArrayEquals(damaged, Files.readAllBytes(witness))
        } finally {
            Files.write(witness, original)
        }
        press(pesos)
        awaitNative { text("p003a-current") == arsBalance }
        // Negative callback while still RESUMED; then Android must supply a real positive transition.
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        awaitNative { text("p003a-current") == null && text("p003b-window") == null && text("p003a-status") == none }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        mounted()
        if (!hasFinance()) finance()
        awaitNative { text("p003a-current") == null }
        assertEquals(before, durableRealityFiles(root))
    }

    @Test fun productPackageKeepsFinancePrivateAndOffline() {
        mounted()
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            val assets = it.assets.list("")!!.toSet()
            assertTrue("faro-product-finance-enrollment.zip" in assets)
            assertTrue("faro-product-finance-enrollment.properties" in assets)
            assertFalse(assets.any { asset ->
                asset.startsWith("faro-product-objective-enrollment") ||
                    asset.startsWith("faro-w09-synthetic-dev-enrollment") ||
                    asset.startsWith("faro-w10-synthetic-review-enrollment")
            })
            assertNull(rootView(it).findViewWithTag<View>("p003a-finance"))
        }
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
        rule.activityRule.scenario.onActivity { status = rootView(it).text("p003a-status") }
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
