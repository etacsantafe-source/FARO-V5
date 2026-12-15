package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** M3A D25 real ProductFirst host and admitted synthetic reader; no Apply. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4FinanceM3AD25VisualAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private fun nav(key: String) = hasTestTag("d14-nav-$key") and hasClickAction()
    private val pesos = "Consultar cuenta demo ARS"
    private val dollars = "Consultar cuenta demo USD"
    private val idle = "Elegí una cuenta para consultar."

    @Test fun f01NoAutoReadBeforeExplicitAccountGesture() {
        finance()
        withView {
            assertEquals(idle, text("p003a-status"))
            assertNull(findViewWithTag<View>("p003a-current"))
            assertNull(findViewWithTag<View>("p003a-chart"))
            assertNotNull(button(pesos))
            assertNotNull(button(dollars))
            assertEquals("No disponible", text("d25-total-value"))
            assertEquals("No disponible", text("d25-free-value"))
            assertEquals("Estado global: No disponible", text("d25-attention-state"))
            assertNotNull(findViewWithTag<View>("d25-daily-unavailable"))
            val root = checkNotNull(findViewWithTag<android.widget.ScrollView>("p003a-finance"))
            val contents = root.getChildAt(0) as LinearLayout
            val tags = listOf("d25-header", "d25-balances", "d25-evolution", "d25-attention",
                "d25-accounts", "d25-movements", "d25-shortcuts", "d25-account-detail",
                "d25-movement-detail", "d25-plan", "d25-analysis")
            val positions = tags.map { contents.indexOfChild(checkNotNull(root.findViewWithTag<View>(it))) }
            assertTrue(positions.all { it >= 0 })
            assertEquals(positions.sorted(), positions)
            assertEquals(positions.size, positions.distinct().size)
            assertTrue(button("Ir a").performClick())
            assertTrue(root.scrollY > 0)
            assertTrue(button("Ver cuentas").performClick())
            assertEquals(idle, text("p003a-status"))
            assertNull(findViewWithTag<View>("p003a-current"))
        }
    }

    @Test fun f02AnnualReaderKeepsTwelvePointsCurrenciesAndUnknown() {
        finance()
        press(pesos)
        awaitNative {
            text("p003a-current") == "Saldo al corte: ARS 50,00" &&
                months().size == 12 && months().any { "Importe no disponible" in it } &&
                months().any { "ARS -30,00" in it && "Observado" in it } &&
                months().none { "USD" in it } && findViewWithTag<View>("p003a-chart") != null
        }
        press(dollars)
        awaitNative {
            text("p003a-current") == "Saldo al corte: USD 275,00" &&
                months().size == 12 && months().none { "ARS" in it }
        }
    }

    @Test fun f03VisualOrderAndExtendedWindowsKeepExistingActions() {
        finance()
        press(pesos)
        awaitNative { text("p003a-current") != null && details().size == 6 }
        withView {
            val rows = checkNotNull(findViewWithTag<LinearLayout>("ux02-read-sections"))
            val chart = checkNotNull(findViewWithTag<View>("p003a-chart"))
            val summary = rows.children().filterIsInstance<TextView>().single { it.text.toString() == "Resumen de cuenta" }
            val detail = rows.children().filterIsInstance<TextView>().single { it.text.toString() == "Detalle mensual" }
            val account = checkNotNull(findViewWithTag<View>("p003a-current"))
            assertTrue(rows.indexOfChild(chart) < rows.indexOfChild(summary))
            assertTrue(rows.indexOfChild(summary) < rows.indexOfChild(account))
            assertTrue(rows.indexOfChild(account) < rows.indexOfChild(detail))
            assertTrue(details().size == 6)
            assertTrue(button("Desde +7 meses").isEnabled)
            assertTrue(button("Desde +12 meses").isEnabled)
            assertTrue(button("Desde +36 meses").isEnabled)
        }
        press("Desde +7 meses")
        awaitNative { text("p003b-window")?.contains("M+7") == true && details().size == 6 }
    }

    @Test fun f04DarkLightUsesActualChartPaletteAndFourRealScreenshots() {
        try {
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                shell("cmd uimode night " + mode)
                awaitTheme(dark)
                awaitTheme(dark)
                finance()
                awaitNative { text("p003a-status") == idle }
                val theme = if (dark) "dark" else "light"
                withView { findViewWithTag<android.widget.ScrollView>("p003a-finance")!!.scrollTo(0, 0) }
                withView { assertRefinedPortada() }
                capture("finance-empty-" + theme)
                for ((destination, file) in listOf("Movimientos" to "movements", "Cuentas" to "accounts", "Plan" to "plan")) {
                    val detailTag = when (destination) {
                        "Movimientos" -> "d25-movement-detail"
                        "Cuentas" -> "d25-account-detail"
                        else -> "d25-plan"
                    }
                    press(when (destination) {
                        "Movimientos" -> "Ver todos"
                        "Cuentas" -> "Ver cuentas"
                        else -> "Plan"
                    })
                    withView {
                        val section = checkNotNull(findViewWithTag<View>(detailTag))
                        assertTrue(section.getGlobalVisibleRect(android.graphics.Rect()))
                    }
                    capture("finance-" + file + "-" + theme, detailTag)
                }
                press(pesos)
                awaitNative { text("p003a-current") == "Saldo al corte: ARS 50,00" }
                withView {
                    val chart = checkNotNull(findViewWithTag<View>("p003a-chart"))
                    assertTrue(chart.width > 20 && chart.height > 20)
                    val bitmap = Bitmap.createBitmap(chart.width, chart.height, Bitmap.Config.ARGB_8888)
                    try {
                        chart.draw(Canvas(bitmap))
                        assertEquals(if (dark) Color.rgb(34, 32, 38) else Color.WHITE,
                            bitmap.getPixel(chart.width - 5, chart.height - 5))
                    } finally { bitmap.recycle() }
                }
                press("Ver análisis")
                withView {
                    val chart = checkNotNull(findViewWithTag<View>("p003a-chart"))
                    chart.requestRectangleOnScreen(android.graphics.Rect(0, 0, chart.width, chart.height), true)
                    assertTrue(chart.getGlobalVisibleRect(android.graphics.Rect()))
                    assertEquals("Saldo al corte: ARS 50,00", text("p003a-current"))
                }
                capture("finance-read-" + theme, "p003a-chart")
            }
        } finally { shell("cmd uimode night no") }
    }

    @Test fun f05Font200CompactWidthAndScrollableActions() {
        finance()
        rule.activityRule.scenario.onActivity {
            assertEquals(35, Build.VERSION.SDK_INT)
            val expected = checkNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
            assertEquals(expected, it.resources.configuration.fontScale, 0.01f)
            assertTrue(it.resources.configuration.screenWidthDp in 345..365)
        }
        withView {
            assertTrue(button(pesos).minimumHeight >= (48 * resources.displayMetrics.density).toInt())
            assertTrue(button(dollars).minimumHeight >= (48 * resources.displayMetrics.density).toInt())
            assertTrue(findViewWithTag<View>("p003a-finance")?.isShown == true)
            assertRefinedPortada()
            val balances = checkNotNull(findViewWithTag<LinearLayout>("d25-balances"))
            val expected = if (resources.configuration.fontScale >= 1.5f) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            assertEquals(expected, balances.orientation)
            val total = checkNotNull(findViewWithTag<TextView>("d25-total-value"))
            val free = checkNotNull(findViewWithTag<TextView>("d25-free-value"))
            assertEquals(total.textSize, free.textSize, 0.01f)
            for (v in listOf(total, free)) {
                assertTrue(v.width > 0)
                assertTrue(v.layout.height <= v.height - v.paddingTop - v.paddingBottom)
                assertEquals("No disponible", v.text.toString())
            }
            for (name in listOf("Ir a", "Ver todos", "Ver cuentas", "Plan", "Ver análisis")) {
                assertTrue(button(name).minimumHeight >= (48 * resources.displayMetrics.density).toInt())
            }
        }
        press(pesos)
        awaitNative { text("p003a-current") != null }
        withView { findViewWithTag<View>("p003a-chart")?.requestRectangleOnScreen(
            android.graphics.Rect(0, 0, 20, 20), true) }
        withView { assertNotNull(findViewWithTag<View>("p003a-chart")) }
    }

    private fun View.assertRefinedPortada() {
        val root = checkNotNull(findViewWithTag<android.widget.ScrollView>("p003a-finance"))
        root.scrollTo(0, 0)
        assertEquals(0, root.scrollY)
        val header = checkNotNull(root.findViewWithTag<LinearLayout>("d25-header"))
        assertFalse(header.children().filterIsInstance<TextView>().any { it.text.toString() == "Finanzas" })
        val disclosure = checkNotNull(header.findViewWithTag<TextView>("d25-dev-disclosure"))
        assertEquals("Datos sintéticos de desarrollo. No representan tu dinero.", disclosure.text.toString())
        fun complete(v: TextView) {
            assertTrue(v.width > 0 && v.height > 0)
            assertTrue(v.layout.height <= v.height - v.paddingTop - v.paddingBottom)
            for (line in 0 until v.layout.lineCount) assertEquals(0, v.layout.getEllipsisCount(line))
        }
        fun fullyVisible(v: View) {
            val rect = android.graphics.Rect()
            assertTrue("Not visible: ${v.tag}", v.getGlobalVisibleRect(rect))
            assertEquals("Clipped height: ${v.tag}", v.height, rect.height())
            assertEquals("Clipped width: ${v.tag}", v.width, rect.width())
        }
        complete(disclosure)
        fullyVisible(disclosure)
        val badge = checkNotNull(header.findViewWithTag<TextView>("d25-dev-badge"))
        assertEquals("Vista previa DEV", badge.text.toString())
        complete(badge)
        fullyVisible(badge)
        val layers = checkNotNull(root.findViewWithTag<LinearLayout>("d25-layer-labels"))
        assertEquals(listOf("Saldo", "Libre", "Compromisos"), layers.children().filterIsInstance<TextView>().map { it.text.toString() }.toList())
        assertTrue(layers.children().all { !it.isClickable })
        val total = checkNotNull(root.findViewWithTag<LinearLayout>("d25-total"))
        val free = checkNotNull(root.findViewWithTag<LinearLayout>("d25-free"))
        val balances = checkNotNull(root.findViewWithTag<LinearLayout>("d25-balances"))
        if (balances.orientation == LinearLayout.HORIZONTAL) {
            assertTrue(kotlin.math.abs(total.width - free.width) <= 1)
            assertEquals(total.height, free.height)
            val attention = checkNotNull(root.findViewWithTag<TextView>("d25-attention-state"))
            fullyVisible(attention)
        } else {
            assertEquals(total.width, free.width)
            assertTrue(free.top >= total.bottom)
            val attention = checkNotNull(root.findViewWithTag<LinearLayout>("d25-attention"))
            val target = checkNotNull(attention.findViewWithTag<TextView>("d25-attention-state"))
            target.requestRectangleOnScreen(android.graphics.Rect(0, 0, target.width, target.height), true)
            fullyVisible(target)
            root.scrollTo(0, 0)
        }
        for (card in listOf(total, free)) {
            card.children().filterIsInstance<TextView>().forEach { complete(it) }
        }
        assertEquals("Estado global: No disponible", text("d25-attention-state"))
        val accounts = checkNotNull(root.findViewWithTag<View>("d25-accounts"))
        val movements = checkNotNull(root.findViewWithTag<View>("d25-movements"))
        assertNull(accounts.findViewWithTag<View>("m4a-selected-account"))
        assertNull(accounts.findViewWithTag<View>("p003a-status"))
        assertNotNull(root.findViewWithTag<View>("d25-account-detail").findViewWithTag<View>("m4a-selected-account"))
        assertTrue(accounts.height < root.findViewWithTag<View>("d25-account-detail").height)
        assertNotNull(movements.findViewWithTag<TextView>("d25-movements-title"))
    }

    @Test fun f06FinancialReviewControlsKeepInstancesThroughReadOnlyPresentation() {
        finance()
        var before: List<Any?> = emptyList()
        withView {
            val root = checkNotNull(findViewWithTag<View>("p003a-finance"))
            before = listOf("budget", "account", "expense", "income", "transfer").map {
                root.javaClass.getDeclaredField(it).apply { isAccessible = true }.get(root)
            }
            assertNotNull(before[0])
        }
        press(pesos)
        awaitNative { text("p003a-current") != null }
        withView {
            val root = checkNotNull(findViewWithTag<View>("p003a-finance"))
            val after = listOf("budget", "account", "expense", "income", "transfer").map {
                root.javaClass.getDeclaredField(it).apply { isAccessible = true }.get(root)
            }
            before.indices.forEach { index -> assertSame(before[index], after[index]) }
        }
    }

    @Test fun f07RevokeWhenLeavingFinanceAndNoAutomaticRedisclosure() {
        finance()
        press(pesos)
        awaitNative { text("p003a-current") == "Saldo al corte: ARS 50,00" }
        var leaving: View? = null
        withView { leaving = checkNotNull(findViewWithTag<View>("p003a-finance")) }
        navigate("Inicio")
        awaitNative { findViewWithTag<View>("p003a-finance") == null }
        rule.activityRule.scenario.onActivity {
            val detached = checkNotNull(leaving)
            assertFalse(detached.isAttachedToWindow)
            assertEquals(idle, detached.text("p003a-status"))
            assertNull(detached.findViewWithTag<View>("p003a-current"))
            assertNull(detached.findViewWithTag<View>("p003a-chart"))
        }
        finance()
        awaitNative { text("p003a-status") == idle }
        withView {
            assertNull(findViewWithTag<View>("p003a-current"))
            assertNull(findViewWithTag<View>("p003a-chart"))
        }
    }

    @Test fun f08PackageKeepsNoInternetAndNoSyntheticReadUntilGesture() {
        finance()
        rule.activityRule.scenario.onActivity {
            assertEquals("ar.com.faro.alpha.productfirstdev", it.packageName)
            assertEquals(PackageManager.PERMISSION_DENIED,
                it.checkSelfPermission("android.permission.INTERNET"))
        }
        withView {
            assertEquals(idle, text("p003a-status"))
            assertFalse(nodes().filterIsInstance<TextView>().any {
                "Saldo al corte: ARS" in it.text.toString() || "Saldo al corte: USD" in it.text.toString()
            })
        }
    }

    @Test fun v06IsolatedCriticalPresentationHasTextAndContrast() {
        rule.activityRule.scenario.onActivity { activity ->
            val renderer = FaroV5ProductFinanceD25Presentation(activity)
            val card = renderer.attention(criticalSample = true)
            val px = (320 * activity.resources.displayMetrics.density).toInt()
            card.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
            card.layout(0, 0, px, card.measuredHeight)
            val state = checkNotNull(card.findViewWithTag<TextView>("d25-attention-state"))
            assertEquals("Crítica · ejemplo sintético de prueba", state.text.toString())
            assertTrue(state.layout.height <= state.height - state.paddingTop - state.paddingBottom)
            assertTrue(card.parent == null)
            val normal = renderer.attention()
            assertEquals("Estado global: No disponible", normal.findViewWithTag<TextView>("d25-attention-state").text.toString())
            val dark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val bg = if (dark) Color.rgb(34, 32, 38) else Color.WHITE
            fun luminance(color: Int): Double {
                fun linear(c: Int): Double {
                    val f = c / 255.0
                    return if (f <= 0.04045) f / 12.92 else Math.pow((f + 0.055) / 1.055, 2.4)
                }
                return 0.2126 * linear(Color.red(color)) + 0.7152 * linear(Color.green(color)) + 0.0722 * linear(Color.blue(color))
            }
            for (v in listOf(state, normal.findViewWithTag<TextView>("d25-attention-state"))) {
                val a = luminance(v.currentTextColor)
                val b = luminance(bg)
                assertTrue((maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05) >= 4.5)
            }
        }
    }

    private fun finance() {
        mounted()
        if (native("p003a-finance")) return
        navigate("Finanzas")
        // Same destination-read precondition used by P003A before expecting the
        // Activity's exact native Finance mount. Do not synthesize a host View.
        val destination = hasTestTag("ux01-title") and hasText("Finanzas")
        var destinationShown = false
        try {
            rule.waitUntil(45_000) {
                destinationShown = runCatching {
                    rule.onAllNodes(destination).fetchSemanticsNodes().isNotEmpty()
                }.getOrDefault(false)
                destinationShown
            }
            awaitNative { findViewWithTag<View>("p003a-finance") != null }
        } catch (original: Throwable) {
            var offered = false
            var mountedView = false
            var appFocused = false
            var appResumed = false
            var tagPresent = false
            var androidClass = ""
            rule.activityRule.scenario.onActivity { activity ->
                appFocused = activity.hasWindowFocus()
                appResumed = activity.lifecycle.currentState.isAtLeast(
                    androidx.lifecycle.Lifecycle.State.RESUMED)
                offered = FaroV5ProductFinanceSyntheticRead.isOffered(activity.applicationContext)
                val field = FaroV5ProductFirstDevActivity::class.java.getDeclaredField("financeView")
                field.isAccessible = true
                mountedView = field.get(activity) != null
                tagPresent = activity.window.decorView.findViewWithTag<View>("p003a-finance") != null
                androidClass = activity.window.decorView.javaClass.name
            }
            val fallback = runCatching {
                rule.onAllNodes(hasText("No disponible", substring = true))
                    .fetchSemanticsNodes().size
            }.getOrDefault(-1)
            throw AssertionError(
                "UX02 Finance mount unavailable: destination=$destinationShown, " +
                    "offer=$offered native=$mountedView tag=$tagPresent, " +
                    "focus=$appFocused resumed=$appResumed fallback=$fallback " +
                    "decor=$androidClass", original)
        }
    }

    private fun navigate(target: String) {
        mounted()
        val key = when (target) {
            "Inicio" -> "INICIO"
            "Finanzas" -> "FINANZAS"
            else -> error("Unsupported D25 destination: $target")
        }
        val item = nav(key)
        fun count() = runCatching { rule.onAllNodes(item).fetchSemanticsNodes().size }.getOrDefault(-1)
        try {
            rule.waitUntil(45_000) { count() == 1 }
            rule.onNode(item).assertIsDisplayed().performClick()
            rule.waitForIdle()
            rule.onNode(item).assertIsSelected()
        } catch (e: Throwable) {
            throw AssertionError("D25 navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
        }
    }

    private fun mounted() = rule.waitUntil(60_000) {
        runCatching { rule.onAllNodes(hasTestTag("d14-navigation")).fetchSemanticsNodes().size == 1 }.getOrDefault(false)
    }

    private fun press(label: String) = withView {
        assertTrue("missing enabled visible action " + label, button(label).isEnabled)
        assertTrue(button(label).performClick())
    }

    private fun withView(block: View.() -> Unit) {
        awaitNative { hasWindowFocus() && findViewWithTag<View>("p003a-finance") != null }
        rule.activityRule.scenario.onActivity { it.window.decorView.block() }
    }

    private fun awaitNative(timeout: Long = 50_000, condition: View.() -> Boolean) {
        rule.waitUntil(timeout) {
            runCatching {
                var ok = false
                rule.activityRule.scenario.onActivity { ok = it.window.decorView.condition() }
                ok
            }.getOrDefault(false)
        }
    }

    private fun native(tag: String): Boolean {
        val yes = AtomicBoolean(false)
        rule.activityRule.scenario.onActivity {
            yes.set(it.window.decorView.findViewWithTag<View>(tag) != null)
        }
        return yes.get()
    }

    private fun View.text(tag: String): String? =
        findViewWithTag<TextView>(tag)?.text?.toString()

    private fun View.months() = nodes().filterIsInstance<TextView>()
        .filter { it.tag == "p003a-month" }.map { it.text.toString() }.toList()
    private fun View.details() = nodes().filterIsInstance<TextView>()
        .filter { it.tag == "p003b-detail" }.map { it.text.toString() }.toList()
    private fun View.button(label: String) = nodes().filterIsInstance<Button>()
        .single { it.text.toString() == label }
    private fun View.nodes(): Sequence<View> = sequence {
        yield(this@nodes)
        if (this@nodes is ViewGroup) {
            val group = this@nodes
            for (i in 0 until group.childCount) yieldAll(group.getChildAt(i).nodes())
        }
    }
    private fun ViewGroup.children(): Sequence<View> = sequence {
        for (i in 0 until childCount) yield(getChildAt(i))
    }

    private fun awaitTheme(dark: Boolean) {
        rule.waitUntil(45_000) {
            val matched = AtomicBoolean(false)
            rule.activityRule.scenario.onActivity {
                matched.set((it.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
            }
            matched.get()
        }
    }

    private fun capture(name: String, targetTag: String? = null) {
        rule.waitForIdle()
        // Native ScrollView scrolling is not a Compose idling event. Wait for
        // two actual display frames and the platform UI queue before capturing.
        val frames = CountDownLatch(1)
        rule.activityRule.scenario.onActivity { activity ->
            val decor = activity.window.decorView
            decor.postOnAnimation { decor.postOnAnimation { frames.countDown() } }
        }
        assertTrue("No rendered frame for $name", frames.await(5, TimeUnit.SECONDS))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(250, 5_000)
        if (targetTag != null) withView {
            val target = checkNotNull(findViewWithTag<View>(targetTag))
            val visible = if (target is LinearLayout) target.getChildAt(0) else target
            val rect = android.graphics.Rect()
            assertTrue("Target not visible in $name: $targetTag", visible.getGlobalVisibleRect(rect))
            assertTrue("Target clipped in $name: $targetTag", rect.height() >= visible.height)
        }
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,
            "finance-m3a").apply { mkdirs() }
        val image = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        try {
            folder.resolve("$name.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { image.recycle() }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        ).bufferedReader().use { it.readText() }
}
