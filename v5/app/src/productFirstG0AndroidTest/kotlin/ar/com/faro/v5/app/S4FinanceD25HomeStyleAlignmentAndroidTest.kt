package ar.com.faro.v5.app

import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.ScrollView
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

/** Actual Android product visual alignment; the W08 permission boundary is unchanged. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4FinanceD25HomeStyleAlignmentAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private fun nav(key: String) = hasTestTag("d14-nav-$key") and hasClickAction()
    private val pesos = "Consultar cuenta demo ARS"
    private val dollars = "Consultar cuenta demo USD"
    private val idle = "Elegí una cuenta para consultar."

    private fun View.full(tag: String) {
        val v = checkNotNull(findViewWithTag<View>(tag))
        v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height), true)
        val rect = android.graphics.Rect()
        assertTrue("Invisible $tag", v.getGlobalVisibleRect(rect))
        assertEquals("Clipped width $tag", v.width, rect.width())
        assertEquals("Clipped height $tag", v.height, rect.height())
    }

    private fun View.complete(tag: String) {
        val v = checkNotNull(findViewWithTag<TextView>(tag))
        assertTrue(v.width > 0 && v.height > 0)
        assertTrue(v.layout.height <= v.height - v.paddingTop - v.paddingBottom)
        for (line in 0 until v.layout.lineCount) assertEquals(0, v.layout.getEllipsisCount(line))
    }

    @Test fun s01RealPortadaAndAccountCapturesBothThemes() {
        try {
            // Exercise the real theme transition from an admitted, foreground host.
            // A cold-start/theme-change overlap is a separate lifecycle case.
            mounted()
            awaitNative("foreground focus before theme change") { hasWindowFocus() }
            rule.activityRule.scenario.onActivity {
                assertTrue(it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            }
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                shell("cmd uimode night $mode")
                awaitTheme(dark)
                finance()
                awaitNative("idle finance status") { text("p003a-status") == idle }
                val theme = if (dark) "dark" else "light"
                withView {
                    val root = checkNotNull(findViewWithTag<ScrollView>("p003a-finance"))
                    root.scrollTo(0, 0)
                    val bg = root.background as android.graphics.drawable.ColorDrawable
                    assertEquals(Color.parseColor(if (dark) "#141317" else "#FAF8FC"), bg.color)
                    assertEquals("No disponible", text("d25-total-value"))
                    assertEquals("No disponible", text("d25-free-value"))
                    assertEquals("Estado global: No disponible", text("d25-attention-state"))
                    assertNull(findViewWithTag<View>("p003a-current"))
                    assertNull(findViewWithTag<View>("p003a-chart"))
                    assertNotNull(findViewWithTag<View>("d25-daily-unavailable"))
                    assertNotNull(findViewWithTag<View>("d25-layer-labels"))
                    for (id in listOf("d25-total", "d25-free", "d25-evolution", "d25-attention", "d25-accounts", "d25-movements")) {
                        val card = checkNotNull(findViewWithTag<LinearLayout>(id))
                        assertTrue(card.background is GradientDrawable)
                        val title = when (id) {
                            "d25-evolution", "d25-accounts", "d25-movements" -> checkNotNull(card.findViewWithTag<TextView>("$id-title"))
                            else -> card.getChildAt(0) as TextView
                        }
                        assertNotNull("Missing icon $id", title.compoundDrawablesRelative[0])
                    }
                    for (name in listOf(pesos, dollars, "Ir a", "Ver cuentas", "Plan",
                        "Ver análisis anual por cuenta")) {
                        val b = button(name)
                        assertTrue(b.background is RippleDrawable)
                        assertTrue(b.minimumHeight >= (48 * resources.displayMetrics.density).toInt())
                    }
                    complete("d25-dev-disclosure")
                    complete("d25-total-value")
                    complete("d25-free-value")
                    val accounts = checkNotNull(root.findViewWithTag<View>("d25-accounts"))
                    assertNull(accounts.findViewWithTag<View>("m4a-selected-account"))
                    assertNull(accounts.findViewWithTag<View>("p003a-status"))
                    val cfg = resources.configuration
                    if (cfg.screenWidthDp >= 420 && cfg.fontScale < 1.5f) {
                        for (id in listOf("d25-accounts", "d25-movements", "d25-shortcuts")) {
                            val v = checkNotNull(root.findViewWithTag<View>(id))
                            val rect = android.graphics.Rect()
                            assertTrue("G15 dashboard missing $id", v.getGlobalVisibleRect(rect))
                            assertEquals("G15 dashboard clipped $id", v.height, rect.height())
                        }
                    }
                }
                capture("style-home-$theme", "d25-dev-disclosure")
                withView { full("d25-attention-state") }
                capture("style-attention-$theme", "d25-attention-state")
                press("Ver cuentas")
                withView { full("m4a-selected-account") }
                capture("style-empty-$theme", "m4a-account-value")
                for ((label, currency, amount) in listOf(
                    Triple(pesos, "ARS", "50,00"), Triple(dollars, "USD", "275,00"))) {
                    press(label)
                    awaitNative("selected account value") { text("m4a-account-value") == "$currency $amount" }
                    withView {
                        assertEquals("Saldo al corte: $currency $amount", text("p003a-current"))
                        assertTrue(text("m4a-account-detail")!!.contains("W08 DEV"))
                        assertEquals("No disponible", text("d25-total-value"))
                        assertEquals("No disponible", text("d25-free-value"))
                        full("m4a-selected-account")
                        complete("m4a-account-title")
                        complete("m4a-account-value")
                        complete("m4a-account-detail")
                    }
                    capture("style-${currency.lowercase(java.util.Locale.ROOT)}-$theme", "m4a-account-value")
                    withView {
                        val b = button("Ver análisis anual por cuenta")
                        b.requestRectangleOnScreen(android.graphics.Rect(0, 0, b.width, b.height), true)
                        val rect = android.graphics.Rect()
                        assertTrue(b.getGlobalVisibleRect(rect))
                        assertEquals(b.height, rect.height())
                    }
                    capture("style-action-${currency.lowercase(java.util.Locale.ROOT)}-$theme")
                }
                navigate("Inicio")
                awaitNative("finance unmounted on Home") { findViewWithTag<View>("p003a-finance") == null }
                finance()
                awaitNative("account value reset") { text("m4a-account-value") == "No disponible" }
            }
        } finally { shell("cmd uimode night no") }
    }

    @Test fun s02NarrowReflowAndRealDestinations() {
        finance()
        withView {
            val root = checkNotNull(findViewWithTag<ScrollView>("p003a-finance"))
            val c = root.getChildAt(0) as LinearLayout
            val ids = listOf("d25-header","d25-balances","d25-evolution","d25-attention",
                "d25-accounts","d25-movements","d25-shortcuts","d25-account-detail",
                "d25-movement-detail","d25-plan","d25-analysis")
            val indices = ids.map { c.indexOfChild(checkNotNull(findViewWithTag<View>(it))) }
            assertTrue(indices.all { it >= 0 })
            assertEquals(indices.sorted(), indices)
            assertEquals(indices.size, indices.distinct().size)
            val b = checkNotNull(findViewWithTag<LinearLayout>("d25-balances"))
            val narrow = resources.configuration.screenWidthDp < 340 || resources.configuration.fontScale >= 1.5f
            assertEquals(if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL, b.orientation)
            assertEquals(findViewWithTag<TextView>("d25-total-value").textSize,
                findViewWithTag<TextView>("d25-free-value").textSize, 0.01f)
            if (!narrow) {
                val left = checkNotNull(findViewWithTag<View>("d25-total"))
                val right = checkNotNull(findViewWithTag<View>("d25-free"))
                assertTrue(kotlin.math.abs(left.width - right.width) <= 1)
                assertEquals(left.height, right.height)
            }
            assertTrue(button("Ir a").performClick())
            assertTrue(button("Ver todos").performClick())
            assertTrue(findViewWithTag<View>("d25-movement-detail").getGlobalVisibleRect(android.graphics.Rect()))
            val load = button("Cargar movimiento")
            val app = root.context.applicationContext
            assertEquals(FaroV5ProductFinanceSyntheticRead.expenseIsOffered(app) ||
                FaroV5ProductFinanceSyntheticRead.incomeIsOffered(app) ||
                FaroV5ProductFinanceSyntheticRead.transferIsOffered(app), load.isEnabled)
            assertTrue(load.minimumHeight >= (48 * resources.displayMetrics.density).toInt())
            if (!load.isEnabled) assertEquals("Cargar movimiento: no disponible", load.contentDescription.toString())
            else {
                assertTrue(load.performClick())
                assertTrue(findViewWithTag<View>("d25-movement-detail").getGlobalVisibleRect(android.graphics.Rect()))
            }
            assertTrue(button("Plan").performClick())
            assertTrue(findViewWithTag<View>("d25-plan").getGlobalVisibleRect(android.graphics.Rect()))
            assertNull(findViewWithTag<View>("p003a-chart"))
            assertEquals(idle, text("p003a-status"))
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
            awaitNative("native finance mounted") { findViewWithTag<View>("p003a-finance") != null }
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
            throw AssertionError("M4A navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
        }
    }

    private fun mounted() {
        var count = -1
        var lastFailure: Throwable? = null
        try {
            rule.waitUntil(60_000) {
                val result = runCatching {
                    rule.onAllNodes(hasTestTag("d14-navigation")).fetchSemanticsNodes().size
                }
                result.onSuccess { count = it }.onFailure { lastFailure = it }
                result.isSuccess && count == 1
            }
        } catch (original: Throwable) {
            var state = "activity unavailable"
            val diagnostic = runCatching {
                rule.activityRule.scenario.onActivity { activity ->
                    val fixedStatus = activity.window.decorView.nodes()
                        .filterIsInstance<TextView>()
                        .mapNotNull {
                            when (it.text.toString()) {
                                "FARO\nAbriendo Chat local…" -> "OPENING"
                                "FARO\nChat local en pausa" -> "PAUSED"
                                "FARO\nSesión bloqueada. Volvé a revisar los datos locales." -> "BLOCKED"
                                "Chat no disponible\nNo se pudo verificar el almacenamiento local. No se cambiaron los datos." -> "STORAGE_UNAVAILABLE"
                                "FARO Producto DEV no autorizado\nIdentidad o configuración inválida. No se abrieron datos." -> "IDENTITY_REJECTED"
                                else -> null
                            }
                        }.firstOrNull() ?: "NO_FIXED_STARTUP_STATUS"
                    state = "lifecycle=${activity.lifecycle.currentState}, " +
                        "focus=${activity.hasWindowFocus()}, " +
                        "night=${activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK}, " +
                        "startup=$fixedStatus"
                }
            }
            val failure = AssertionError("Finance shell mount: d14-navigation matches=$count; $state", original)
            lastFailure?.let { if (it !== original) failure.addSuppressed(it) }
            diagnostic.exceptionOrNull()?.let { if (it !== original) failure.addSuppressed(it) }
            throw failure
        }
    }

    private fun press(label: String) = withView {
        assertTrue("missing enabled visible action " + label, button(label).isEnabled)
        assertTrue(button(label).performClick())
    }

    private fun withView(block: View.() -> Unit) {
        awaitNative("foreground focus and native finance mounted") { hasWindowFocus() && findViewWithTag<View>("p003a-finance") != null }
        rule.activityRule.scenario.onActivity { it.window.decorView.block() }
    }

    private fun awaitNative(label: String, timeout: Long = 50_000, condition: View.() -> Boolean) {
        var lastResult = "not evaluated"
        var lastFailure: Throwable? = null
        try {
            rule.waitUntil(timeout) {
                val result = runCatching {
                    var ok = false
                    rule.activityRule.scenario.onActivity { ok = it.window.decorView.condition() }
                    ok
                }
                result.onSuccess { lastResult = it.toString() }.onFailure {
                    lastResult = "predicate exception: ${it.javaClass.simpleName}"
                    lastFailure = it
                }
                result.getOrDefault(false)
            }
        } catch (original: Throwable) {
            var state = "activity unavailable"
            val activityDiagnostic = runCatching {
                rule.activityRule.scenario.onActivity { activity ->
                    val decor = activity.window.decorView
                    val power = activity.getSystemService(android.os.PowerManager::class.java)
                    val keyguard = activity.getSystemService(android.app.KeyguardManager::class.java)
                    state = "lifecycle=${activity.lifecycle.currentState}, " +
                        "activityFocus=${activity.hasWindowFocus()}, decorFocus=${decor.hasWindowFocus()}, " +
                        "decorAttached=${decor.isAttachedToWindow}, " +
                        "financeTag=${decor.findViewWithTag<View>("p003a-finance") != null}, " +
                        "interactive=${power?.isInteractive}, keyguardLocked=${keyguard?.isKeyguardLocked}, " +
                        "deviceLocked=${keyguard?.isDeviceLocked}"
                }
            }
            val windowDiagnostic = runCatching {
                shell("dumpsys window windows").lineSequence()
                    .filter { it.contains("mCurrentFocus=") || it.contains("mFocusedApp=") }
                    .take(12).joinToString(" | ").ifBlank { "no focus fields" }
            }
            val failure = AssertionError(
                "Native wait timed out: $label; last=$lastResult; $state; " +
                    "window=${windowDiagnostic.getOrDefault("unavailable")}", original)
            lastFailure?.let { if (it !== original) failure.addSuppressed(it) }
            activityDiagnostic.exceptionOrNull()?.let { if (it !== original) failure.addSuppressed(it) }
            windowDiagnostic.exceptionOrNull()?.let { if (it !== original) failure.addSuppressed(it) }
            throw failure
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
        if (name.startsWith("style-home-")) withView {
            assertEquals("Portada must be at scroll origin", 0, checkNotNull(findViewWithTag<ScrollView>("p003a-finance")).scrollY)
        }
        if (targetTag != null) withView {
            val target = checkNotNull(findViewWithTag<View>(targetTag))
            val visible = if (targetTag == "m4a-account-value") checkNotNull(findViewWithTag<View>("m4a-selected-account")) else target
            val rect = android.graphics.Rect()
            assertTrue("Target not visible in $name: $targetTag", visible.getGlobalVisibleRect(rect))
            assertTrue("Target clipped in $name: $targetTag", rect.height() >= visible.height)
        }
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,
            "finance-alignment").apply { mkdirs() }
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
