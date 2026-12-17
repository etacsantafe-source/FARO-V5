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
import java.nio.file.Files
import java.nio.file.Path
import java.time.YearMonth
import java.security.MessageDigest
import androidx.lifecycle.Lifecycle
import ar.com.faro.v5.maintenance.GenerationStoreFiles
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import org.junit.Assert.assertArrayEquals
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


/** Real independently authenticated D25 DEV observation, not a mocked UI. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4FinanceD25DashboardAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private fun nav(key: String) = hasTestTag("d14-nav-$key") and hasClickAction()
    private fun View.cleared() = text("d25-free-value")=="No disponible" &&
        findViewWithTag<View>("d25-daily-chart")==null &&
        findViewWithTag<View>("d25-dashboard-committed")==null
    private fun View.shown(code: String) = text("d25-dashboard-status")?.startsWith("Panel DEV $code · Corte")==true &&
        findViewWithTag<View>("d25-daily-chart")!=null
    private fun query(code: String="ARS") {
        press("Consultar panel DEV $code")
        awaitNative { shown(code) }
    }
    private fun root(): Path {
        var path:Path?=null
        rule.activityRule.scenario.onActivity {
            assertEquals(35,Build.VERSION.SDK_INT)
            val expected=checkNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
            assertEquals(expected,it.resources.configuration.fontScale,.01f)
            assertEquals(PackageManager.PERMISSION_DENIED,it.checkSelfPermission("android.permission.INTERNET"))
            path=it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.DASHBOARD_ROOT)
        }
        return checkNotNull(path)
    }
    @Test fun s01RealCurrencyCutAndNoCrossProfile() {
        finance()
        withView { assertTrue(cleared()) }
        query()
        val path=root()
        val bytes=durableRealityFiles(path)
        assertTrue(bytes.isNotEmpty())
        withView {
            assertEquals("ARS 1.630,00",text("d25-total-value"))
            assertEquals("ARS 1.520,00",text("d25-free-value"))
            assertTrue(text("d25-dashboard-committed")!!.contains("ARS 110,00"))
            assertTrue(text("d25-attention-state")!!.contains("avisos"))
            assertTrue(button("Consultar panel DEV USD").performClick())
            assertTrue(cleared())
        }
        awaitNative { shown("USD") }
        withView {
            assertEquals("USD 275,00",text("d25-total-value"))
            assertEquals("USD 275,00",text("d25-free-value"))
            assertTrue(button("Consultar saldo y cuentas").performClick())
            assertTrue(cleared())
        }
        awaitNative { text("m4b-status")?.startsWith("Corte DEV")==true }
        withView { assertEquals("ARS 50,00\nUSD 275,00",text("d25-total-value"));assertTrue(cleared()) }
        assertEquals(bytes,durableRealityFiles(path))
    }
    @Test fun s02LayersDateAndMovementPagination() {
        finance()
        query()
        withView {
            val detail=text("d25-daily-detail")
            checkNotNull(findViewWithTag<android.widget.CheckBox>("d25-daily-layer-1")).performClick()
            assertTrue(text("d25-daily-detail")!!.contains("Libre:"))
            assertTrue(button("Día siguiente").performClick())
            assertTrue(text("d25-daily-detail")!=detail)
            assertTrue(button("Más movimientos").performClick())
            assertTrue(checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-movements")).nodes()
                .filterIsInstance<TextView>().any{it.text.toString().contains("Página 2")})
            assertTrue(button("Movimientos anteriores").performClick())
            assertTrue(checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-plan")).nodes()
                .filterIsInstance<TextView>().any{it.text.toString().contains("Presupuesto por mes")})
        }
    }
    @Test fun s03ThemesAndOriginalCaptures() {
        try {
            for((mode,dark) in listOf("yes" to true,"no" to false)) {
                shell("cmd uimode night $mode")
                awaitTheme(dark)
                finance()
                query()
                val theme=if(dark)"dark" else "light"
                withView { reveal("d25-free-value") }
                capture("dashboard-overview-$theme","d25-free-value")
                query()
                withView { reveal("d25-daily-chart") }
                capture("dashboard-daily-$theme","d25-daily-chart")
                query()
                withView { reveal("d25-dashboard-attention-row") }
                capture("dashboard-attention-$theme","d25-dashboard-attention-row")
                query()
                withView { reveal("d25-dashboard-committed") }
                capture("dashboard-plan-$theme","d25-dashboard-committed")
                for ((state,tag) in listOf("accounts" to "m4b-row",
                    "recent" to "d25-dashboard-movement-title","obligation" to "d25-dashboard-obligation",
                    "budget" to "d25-dashboard-budget-row","movements" to "d25-dashboard-full-movement")) {
                    query()
                    withView { reveal(tag) }
                    capture("dashboard-$state-$theme",tag)
                    if(state=="accounts") withView {
                        val row=checkNotNull(findViewWithTag<Button>("m4b-row"))
                        assertTrue(row.text.toString().contains("ARS 1.240,00"))
                        assertTrue(row.minimumHeight>=(48*resources.displayMetrics.density).toInt())
                        val layout=checkNotNull(row.layout)
                        for(line in 0 until layout.lineCount) assertEquals(0,layout.getEllipsisCount(line))
                        assertEquals("ARS 1.630,00",text("m4b-distribution-total"))
                    }
                }
                query()
                withView { assertTrue(checkNotNull(findViewWithTag<Button>("m4b-row")).performClick()) }
                awaitNative { text("m4a-account-title")=="Cuenta sueldo DEV" }
                withView { reveal("m4a-account-value") }
                capture("dashboard-selected-$theme","m4a-account-value")
            }
        } finally { shell("cmd uimode night no") }
    }
    @Test fun s04ExpiryWitnessAndExit() {
        finance();query()
        awaitNative(40_000){cleared()}
        query()
        val witness=root().resolveSibling(FaroV5ProductFinanceSyntheticRead.DASHBOARD_RECORD)
        val original=Files.readAllBytes(witness)
        try {
            Files.write(witness,"revoked d25 witness".toByteArray())
            awaitNative { cleared() }
        } finally { Files.write(witness,original) }
        query()
        navigate("Inicio")
        awaitNative { findViewWithTag<View>("p003a-finance")==null }
        finance()
        withView { assertTrue(cleared()) }
    }

    @Test fun s05CanonicalRowsAndRealChartGesture() {
        finance()
        query()
        var previous=""
        withView {
            assertNotNull(findViewWithTag<View>("m4b-donut"))
            for(code in listOf("ARS","USD")) {
                val control=checkNotNull(findViewWithTag<Button>("d25-dashboard-query-$code"))
                assertEquals("Consultar panel DEV $code",control.text.toString())
                assertTrue(control.minimumHeight>=(48*resources.displayMetrics.density).toInt())
            }
            val recent=checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-recent"))
            assertTrue(recent.nodes().filterIsInstance<TextView>().any { it.text.toString()=="Compra DEV" })
            assertTrue(recent.nodes().filterIsInstance<TextView>().any { it.text.toString().contains("Traspaso interno") })
            assertTrue(checkNotNull(text("d25-dashboard-obligation")).contains("ARS"))
            assertTrue(checkNotNull(text("d25-dashboard-budget-row")).contains("Gasto:"))
            checkNotNull(findViewWithTag<android.widget.CheckBox>("d25-daily-layer-1")).performClick()
            checkNotNull(findViewWithTag<android.widget.CheckBox>("d25-daily-layer-2")).performClick()
            assertTrue(text("d25-daily-detail")!!.contains("Compromisos:"))
            previous=checkNotNull(text("d25-daily-detail"))
            reveal("d25-daily-chart")
        }
        rule.waitForIdle()
        val bounds=android.graphics.Rect()
        awaitNative { checkNotNull(findViewWithTag<View>("d25-daily-chart")).getGlobalVisibleRect(bounds) && bounds.width()>0 && bounds.height()>0 }
        val now=android.os.SystemClock.uptimeMillis()
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        val x=bounds.right-5f
        val y=bounds.exactCenterY()
        for(action in listOf(android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP)) {
            val event=android.view.MotionEvent.obtain(now,android.os.SystemClock.uptimeMillis(),action,x,y,0)
            try {
                event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                assertTrue(automation.injectInputEvent(event,true))
            } finally { event.recycle() }
        }
        awaitNative { text("d25-daily-detail")?.let { it.substringBefore("\n")!=previous.substringBefore("\n") }==true }
        query()
        withView { assertTrue(checkNotNull(findViewWithTag<Button>("m4b-row")).performClick()) }
        awaitNative { text("m4a-account-title")=="Cuenta sueldo DEV" && text("m4a-account-value")=="ARS 1.240,00" }
        navigate("Inicio")
        finance()
        withView { assertTrue(cleared());assertEquals("No disponible",text("m4a-account-value")) }
    }

    private fun durableRealityFiles(root: Path): Map<String, List<Byte>> = Files.walk(root).use { files ->
        files.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }

    private fun View.reveal(tag: String) {
        val target = checkNotNull(findViewWithTag<View>(tag))
        target.requestRectangleOnScreen(android.graphics.Rect(0, 0, target.width, target.height), true)
        // Capture the content, not a sliver at the edge of the viewport.
        // Keep the overview at its normal entry position when possible.
        val scroll=findViewWithTag<android.widget.ScrollView>("p003a-finance")
        if(tag!="d25-free-value" && scroll!=null && target.height in 1..scroll.height) {
            val targetXY=IntArray(2);val scrollXY=IntArray(2)
            target.getLocationOnScreen(targetXY);scroll.getLocationOnScreen(scrollXY)
            scroll.scrollBy(0,targetXY[1]+target.height/2-scrollXY[1]-scroll.height/2)
        }
    }

    private fun contrast(a: Int, b: Int): Double {
        fun luminance(color: Int): Double {
            fun linear(c: Int): Double {
                val f = c / 255.0
                return if (f <= 0.04045) f / 12.92 else Math.pow((f + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * linear(Color.red(color)) + 0.7152 * linear(Color.green(color)) + 0.0722 * linear(Color.blue(color))
        }
        val x = luminance(a)
        val y = luminance(b)
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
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
            throw AssertionError("D25 dashboard navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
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
            assertTrue("Target horizontally clipped in $name: $targetTag", rect.width()>=visible.width-1)
        }
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,
            "finance-dashboard").apply { mkdirs() }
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
