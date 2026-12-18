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

/** M4A real selected-account presentation, existing admitted W08 read only. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4FinanceM4ASelectedAccountAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private fun nav(key: String) = hasTestTag("d14-nav-$key") and hasClickAction()
    private val pesos = "Consultar cuenta demo ARS"
    private val dollars = "Consultar cuenta demo USD"
    private val idle = "Elegí una cuenta para consultar."

    private fun View.cleared(): Boolean =
        text("m4a-account-value") == "No disponible" &&
            text("m4a-account-title") == "Cuenta seleccionada" &&
            text("m4a-account-detail")?.contains("W08 DEV") == false

    private fun View.hasBalance(currency: String, balance: String): Boolean =
        text("m4a-account-title") == "Cuenta demo $currency" &&
            text("m4a-account-value") == "$currency $balance" &&
            text("p003a-current") == "Saldo al corte: $currency $balance" &&
            text("m4a-account-detail")?.contains("Saldo al corte · Observado · cobertura completa") == true &&
            text("m4a-account-detail")?.contains("W08 DEV ·") == true

    private fun View.globalUnknown() {
        assertEquals("No disponible", text("d25-total-value"))
        assertEquals("No disponible", text("d25-free-value"))
        assertEquals("Estado global: No disponible", text("d25-attention-state"))
        assertNotNull(findViewWithTag<View>("d25-daily-unavailable"))
    }

    @Test fun a01InitialUnknownAndNoRead() {
        finance()
        openAccounts()
        withView {
            assertTrue(cleared())
            assertEquals(idle, text("p003a-status"))
            assertNull(findViewWithTag<View>("p003a-chart"))
            globalUnknown()
            assertTrue(button("Ver análisis anual por cuenta").performClick())
            assertTrue(cleared())
            assertNull(findViewWithTag<View>("p003a-current"))
        }
        rule.activityRule.scenario.onActivity {
            assertFalse(Files.exists(it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.ROOT)))
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
            assertEquals(35, Build.VERSION.SDK_INT)
            val expected = checkNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
            assertEquals(expected, it.resources.configuration.fontScale, 0.01f)
        }
    }

    @Test fun a02ArsExactBalanceAndThemeEvidence() {
        try {
            for ((mode, dark) in listOf("yes" to true, "no" to false)) {
                // Match the certified M4B theme test: transition only from a mounted,
                // foreground host; cold-start/theme overlap is a distinct scenario.
                mounted("before theme $mode")
                awaitNative { hasWindowFocus() }
                rule.activityRule.scenario.onActivity {
                    assertTrue(it.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                }
                shell("cmd uimode night $mode")
                awaitTheme(dark)
                finance("after theme $mode")
                awaitNative { cleared() && text("p003a-status") == idle }
                val theme = if (dark) "dark" else "light"
                openAccounts()
                withView { reveal("m4a-account-value") }
                capture("finance-empty-$theme", "m4a-account-value")
                openAccounts();press(pesos)
                awaitNative { hasBalance("ARS", "50,00") }
                withView {
                    globalUnknown()
                    assertTrue(months().size == 12)
                    val card = checkNotNull(findViewWithTag<LinearLayout>("m4a-selected-account"))
                    for (tag in listOf("m4a-account-title", "m4a-account-value", "m4a-account-detail")) {
                        val v = checkNotNull(card.findViewWithTag<TextView>(tag))
                        assertTrue(v.width > 0 && v.height > 0)
                        assertTrue(v.layout.height <= v.height - v.paddingTop - v.paddingBottom)
                        for (line in 0 until v.layout.lineCount) assertEquals(0, v.layout.getEllipsisCount(line))
                        val bg = if (dark) Color.rgb(34, 32, 38) else Color.WHITE
                        assertTrue(contrast(v.currentTextColor, bg) >= 4.5)
                    }
                    assertTrue(button("Ver análisis anual por cuenta").minimumHeight >=
                        (48 * resources.displayMetrics.density).toInt())
                    reveal("m4a-account-value")
                }
                capture("finance-selected-$theme", "m4a-account-value")
            }
        } finally { shell("cmd uimode night no") }
    }

    @Test fun a03LatestAccountWinsAndNoCrossCurrency() {
        finance()
        openAccounts();press(pesos)
        awaitNative { hasBalance("ARS", "50,00") }
        withView {
            assertTrue(button(pesos).performClick())
            assertTrue(button(dollars).performClick())
            assertTrue(cleared())
            assertNull(findViewWithTag<View>("p003a-current"))
        }
        awaitNative { hasBalance("USD", "275,00") && months().size == 12 && months().none { "ARS" in it } }
        withView {
            globalUnknown()
            assertTrue(button("Ver análisis anual por cuenta").performClick())
            assertNotNull(findViewWithTag<View>("p003a-chart"))
            assertTrue(findViewWithTag<View>("p003a-chart").isShown)
            assertTrue(hasBalance("USD", "275,00"))
        }
    }

    @Test fun a04ExpiryWitnessFocusAndExitClearBothViews() {
        finance()
        openAccounts();press(pesos)
        awaitNative { hasBalance("ARS", "50,00") }
        // Real 30s lifetime; no gesture refresh or fake clock.
        awaitNative(40_000) { cleared() && text("p003a-status") == idle && text("p003a-current") == null }
        openAccounts();press(dollars)
        awaitNative { hasBalance("USD", "275,00") }
        var witness: Path? = null
        rule.activityRule.scenario.onActivity {
            witness = it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.RECORD)
        }
        val file = checkNotNull(witness)
        val original = Files.readAllBytes(file)
        val damaged = "witness altered in disposable M4A DEV test".toByteArray(Charsets.US_ASCII)
        try {
            Files.write(file, damaged)
            awaitNative { cleared() && text("p003a-current") == null && text("p003a-status") == idle }
            openAccounts();press(dollars)
            awaitNative { cleared() && text("p003a-status") == "Proyección no disponible. No se muestran importes." }
            assertArrayEquals(damaged, Files.readAllBytes(file))
        } finally { Files.write(file, original) }
        openAccounts();press(pesos)
        awaitNative { hasBalance("ARS", "50,00") }
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        awaitNative { cleared() && text("p003a-current") == null }
        rule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        finance()
        awaitNative { cleared() && text("p003a-status") == idle }
        openAccounts();press(pesos)
        awaitNative { hasBalance("ARS", "50,00") }
        var leaving: View? = null
        withView { leaving = checkNotNull(findViewWithTag<View>("p003a-finance")) }
        navigate("Inicio")
        awaitNative { findViewWithTag<View>("p003a-finance") == null }
        rule.activityRule.scenario.onActivity {
            val old = checkNotNull(leaving)
            assertFalse(old.isAttachedToWindow)
            assertTrue(old.cleared())
            assertNull(old.findViewWithTag<View>("p003a-current"))
        }
        finance()
        awaitNative { cleared() && text("p003a-status") == idle }
    }

    @Test fun a05IncompleteOrEstimatedPointsCannotProduceAnAmount() {
        // Isolated presentation policy oracle, never injected into the live host.
        val month = YearMonth.of(2026, 12)
        for (coverage in W.Coverage.entries) for (certainty in W.Certainty.entries) {
            val point = W.Point(month, 12345L, certainty, coverage, "isolated test")
            assertEquals(if (coverage == W.Coverage.COMPLETE && certainty == W.Certainty.REAL) 12345L else null,
                selectedFinanceAccountMinor(point))
        }
        assertNull(selectedFinanceAccountMinor(W.Point(month, null, W.Certainty.REAL, W.Coverage.COMPLETE, "test")))
        assertEquals(-125L, selectedFinanceAccountMinor(W.Point(month, -125L, W.Certainty.REAL, W.Coverage.COMPLETE, "test")))
        rule.activityRule.scenario.onActivity { activity ->
            val renderer = FaroV5ProductFinanceD25Presentation(activity)
            val panel = renderer.selectedAccountPanel()
            renderer.showSelectedAccount(panel, "Cuenta demo ARS", "ARS 123,45", "W08 DEV test")
            renderer.showSelectedAccount(panel, detail = "Cobertura parcial.")
            assertTrue(panel.cleared())
            assertEquals("Cobertura parcial.", panel.text("m4a-account-detail"))
            assertNull(panel.parent)
        }
    }

    @Test fun a06ExistingReviewAndAnnualAnchorRemainReadOnly() {
        finance()
        var before: List<Any?> = emptyList()
        var root: Path? = null
        withView {
            val native = checkNotNull(findViewWithTag<View>("p003a-finance"))
            before = listOf("budget", "account", "expense", "income", "transfer").map {
                native.javaClass.getDeclaredField(it).apply { isAccessible = true }.get(native)
            }
            assertNotNull(before[0])
        }
        openAccounts();press(pesos)
        awaitNative { hasBalance("ARS", "50,00") }
        rule.activityRule.scenario.onActivity {
            root = it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
        }
        val path = checkNotNull(root)
        val bytes = durableRealityFiles(path)
        assertTrue(bytes.size >= 2)
        withView {
            val native = checkNotNull(findViewWithTag<View>("p003a-finance"))
            val after = listOf("budget", "account", "expense", "income", "transfer").map {
                native.javaClass.getDeclaredField(it).apply { isAccessible = true }.get(native)
            }
            before.indices.forEach { i -> assertSame(before[i], after[i]) }
            val chart = checkNotNull(findViewWithTag<View>("p003a-chart"))
            assertTrue(button("Ver análisis anual por cuenta").performClick())
            assertSame(chart, findViewWithTag<View>("p003a-chart"))
            assertTrue(hasBalance("ARS", "50,00"))
            globalUnknown()
        }
        assertEquals(bytes, durableRealityFiles(path))
    }

    private fun durableRealityFiles(root: Path): Map<String, List<Byte>> = Files.walk(root).use { files ->
        files.filter { it.fileName.toString() == GenerationStoreFiles.REALITY }.toList().associate {
            root.relativize(it).toString() to MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(it)).toList()
        }
    }

    private fun View.reveal(tag: String) {
        val target = checkNotNull(findViewWithTag<View>(tag))
        target.requestRectangleOnScreen(android.graphics.Rect(0, 0, target.width, target.height), true)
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

    private fun finance(phase: String = "navigation") {
        mounted(phase)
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
            throw AssertionError("M4A navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
        }
    }

    private fun mounted(phase: String = "navigation") {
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
            val failure = AssertionError("M4A shell mount ($phase): d14-navigation matches=$count; $state", original)
            lastFailure?.let { if (it !== original) failure.addSuppressed(it) }
            diagnostic.exceptionOrNull()?.let { if (it !== original) failure.addSuppressed(it) }
            throw failure
        }
    }

    // Navigate via a shown native action, bringing its target on screen before clicking.
    private fun press(label: String) {
        awaitNative { val b=button(label); b.isShown && b.width>0 && b.height>0 }
        withView {
            val b=button(label)
            assertTrue("Missing enabled action: $label",b.isShown && b.isEnabled)
            b.requestRectangleOnScreen(android.graphics.Rect(0,0,b.width,b.height),true)
        }
        awaitNative {
            val b=button(label)
            b.isShown && b.getGlobalVisibleRect(android.graphics.Rect())
        }
        withView { assertTrue(button(label).performClick()) }
    }

    private fun openHome() {
        var home=false
        withView { home=findViewWithTag<View>("d25-home").isShown }
        if(!home) press("Volver a Finanzas")
        awaitNative { findViewWithTag<View>("d25-home").isShown }
    }

    private fun openAccounts() {
        var accounts=false
        withView { accounts=findViewWithTag<View>("d25-account-detail").isShown }
        if(!accounts) { openHome();press("Ver cuentas") }
        awaitNative { findViewWithTag<View>("d25-account-detail").isShown }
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
        .single { it.text.toString() == label && it.isShown }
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
            assertTrue("Target not visible in $name: $targetTag", visible.isShown && visible.getGlobalVisibleRect(rect))
            assertTrue("Target clipped in $name: $targetTag", rect.height() >= visible.height)
        }
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir,
            "finance-m4a").apply { mkdirs() }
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
