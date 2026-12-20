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
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
import ar.com.faro.v5.surface.FaroV5ProductIndicatorTone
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
        openHome()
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
        withView {
            assertTrue(cleared())
            assertTrue(text("d25-attention-title")=="Atención")
            assertTrue(findViewWithTag<TextView>("d25-attention-title").contentDescription.toString().contains("no disponible"))
            for(tag in listOf("d25-account-detail","d25-movement-detail","d25-plan","d25-analysis","d25-attention-detail","d25-load-detail"))
                assertFalse(findViewWithTag<View>(tag).isShown)
        }
        query()
        val path=root()
        val bytes=durableRealityFiles(path)
        assertTrue(bytes.isNotEmpty())
        withView {
            assertEquals("ARS 1.630,00",text("d25-total-value"))
            assertEquals("ARS 1.520,00",text("d25-free-value"))
            assertTrue(text("d25-attention-state")!!.contains("avisos"))
            assertTrue(findViewWithTag<TextView>("d25-accounts-title").contentDescription.toString().contains("Sin prioridad confirmada"))
            assertTrue(findViewWithTag<TextView>("d25-movements-title").contentDescription.toString().contains("Sin prioridad confirmada"))
        }
        press("Plan")
        withView {
            assertTrue(findViewWithTag<View>("d25-plan").isShown)
            assertTrue(text("d25-dashboard-committed")!!.contains("ARS 110,00"))
            assertFalse(findViewWithTag<View>("d25-home").isShown)
        }
        openHome()
        withView {
            assertTrue(button("Consultar panel DEV USD").performClick())
            assertTrue(cleared())
        }
        awaitNative { shown("USD") }
        withView {
            assertEquals("USD 275,00",text("d25-total-value"))
            assertEquals("USD 275,00",text("d25-free-value"))
        }
        openAccounts()
        withView {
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
        press("Ver análisis")
        withView {
            assertTrue(findViewWithTag<View>("d25-analysis").isShown)
            assertTrue(findViewWithTag<View>("d25-daily-chart").isShown)
            val detail=text("d25-daily-detail")
            checkNotNull(findViewWithTag<android.widget.CheckBox>("d25-daily-layer-1")).performClick()
            assertTrue(text("d25-daily-detail")!!.contains("Libre:"))
            assertTrue(button("Día siguiente").performClick())
            assertTrue(text("d25-daily-detail")!=detail)
        }
        openHome()
        withView { assertTrue(text("d25-daily-detail")!!.contains("Libre:")) }
        press("Ver todos")
        withView {
            assertTrue(findViewWithTag<View>("d25-movement-detail").isShown)
            assertTrue(button("Más movimientos").performClick())
            assertTrue(checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-movements")).nodes()
                .filterIsInstance<TextView>().any{it.text.toString().contains("Página 2")})
            assertTrue(button("Movimientos anteriores").performClick())
        }
        openHome()
        press("Plan")
        withView {
            assertTrue(findViewWithTag<View>("d25-plan").isShown)
            assertTrue(checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-plan")).nodes()
                .filterIsInstance<TextView>().any{it.text.toString().contains("Presupuesto por mes")})
        }
    }
    @Test fun s03ThemesAndOriginalCaptures() {
        try {
            for((mode,dark) in listOf("yes" to true,"no" to false)) {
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
                press("Plan")
                withView { reveal("d25-dashboard-committed") }
                capture("dashboard-plan-$theme","d25-dashboard-committed")
                for ((state,tag) in listOf("accounts" to "m4b-row",
                    "recent" to "d25-dashboard-movement-title","obligation" to "d25-dashboard-obligation",
                    "budget" to "d25-dashboard-budget-row","movements" to "d25-dashboard-full-movement")) {
                    query()
                    when(state) {
                        "obligation","budget" -> press("Plan")
                        "movements" -> press("Ver todos")
                    }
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
        press("Ver todas")
        awaitNative(40_000){cleared()}
        withView {
            assertTrue(findViewWithTag<View>("d25-attention-detail").isShown)
            assertEquals("Estado global: No disponible",text("d25-attention-detail-state"))
            assertNull(findViewWithTag<View>("d25-dashboard-attention-detail-row"))
            assertTrue(findViewWithTag<TextView>("d25-attention-title").contentDescription.toString().contains("no disponible"))
        }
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
            val total=checkNotNull(findViewWithTag<TextView>("d25-total-value"))
            val free=checkNotNull(findViewWithTag<TextView>("d25-free-value"))
            assertEquals(total.textSize,free.textSize,.01f)
            for(i in 0..2) {
                val chip=checkNotNull(findViewWithTag<android.widget.CheckBox>("d25-daily-layer-$i"))
                assertTrue(chip.minimumHeight>=(48*resources.displayMetrics.density).toInt())
                assertTrue(chip.height>=(48*resources.displayMetrics.density).toInt())
            }
            val recent=checkNotNull(findViewWithTag<ViewGroup>("d25-dashboard-recent"))
            assertTrue(recent.nodes().filterIsInstance<TextView>().any { it.text.toString()=="Compra DEV" })
            assertTrue(recent.nodes().filterIsInstance<TextView>().any { it.text.toString().contains("Traspaso interno") })
            assertTrue(recent.nodes().count { it.tag=="d25-dashboard-movement-title" }<=3)
            assertFalse(findViewWithTag<View>("d25-dashboard-plan").isShown)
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
        press("Ver todas")
        withView {
            assertTrue(findViewWithTag<View>("d25-attention-detail").isShown)
            assertFalse(findViewWithTag<View>("d25-home").isShown)
            val fact=checkNotNull(findViewWithTag<TextView>("d25-dashboard-attention-detail-row"))
            assertTrue(listOf("Sin prioridad confirmada","Atención preventiva").any{fact.contentDescription.toString().contains(it)})
        }
        openHome()
        press("Plan")
        withView {
            assertTrue(checkNotNull(text("d25-dashboard-obligation")).contains("ARS"))
            assertTrue(checkNotNull(text("d25-dashboard-budget-row")).contains("Gasto:"))
        }
        openHome()
        openAccounts()
        withView {
            assertTrue(checkNotNull(findViewWithTag<Button>("m4b-row")).isShown)
            assertTrue(checkNotNull(findViewWithTag<Button>("m4b-row")).performClick())
        }
        awaitNative { text("m4a-account-title")=="Cuenta sueldo DEV" && text("m4a-account-value")=="ARS 1.240,00" }
        navigate("Inicio")
        finance()
        withView { assertTrue(cleared());assertEquals("No disponible",text("m4a-account-value")) }
        // Pure typed mapping: no fake red/green/urgent; incomplete data is unknown even with a number.
        for(coverage in W.Coverage.entries) {
            val expected=if(coverage==W.Coverage.COMPLETE)D25IconState.ATTENTION else D25IconState.UNAVAILABLE
            assertEquals(expected,d25BalanceIconState(W.DailyValue(-1L,W.Certainty.REAL,coverage)))
            assertEquals(expected,d25BalanceIconState(W.DailyValue(-1L,W.Certainty.ESTIMATED,coverage)))
        }
        assertEquals(D25IconState.UNAVAILABLE,d25BalanceIconState(W.DailyValue(null,W.Certainty.REAL,W.Coverage.COMPLETE)))
        assertEquals(D25IconState.NORMAL,d25BalanceIconState(W.DailyValue(1L,W.Certainty.REAL,W.Coverage.COMPLETE)))
        assertEquals(D25IconState.UNAVAILABLE,d25BalanceIconState(W.DailyValue(-1L,W.Certainty.SIMULATED,W.Coverage.COMPLETE)))
        // The real renderer uses the exact tint for each admitted presentation state.
        withView {
            // Shared native bridge must preserve both themes and touch targets.
            for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
                val cfg = Configuration(context.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                }
                val themed = context.createConfigurationContext(cfg)
                val shared = FaroV5ProductNativeStyle(themed)
                val d25 = FinanceProductStyle(themed)
                assertEquals(night == Configuration.UI_MODE_NIGHT_YES, d25.dark)
                assertEquals(shared.page, d25.page)
                assertEquals(shared.card, d25.card)
                assertEquals(shared.primary, d25.primary)
                assertEquals(shared.outline, d25.outline)
                assertEquals(FaroV5ProductIndicatorTone.NEUTRAL.color(d25.dark), d25.iconColor(D25IconState.NORMAL))
                assertEquals(FaroV5ProductIndicatorTone.PREVENTIVE.color(d25.dark), d25.iconColor(D25IconState.ATTENTION))
                assertEquals(FaroV5ProductIndicatorTone.UNAVAILABLE.color(d25.dark), d25.iconColor(D25IconState.UNAVAILABLE))
                val button = Button(themed)
                shared.button(button, symbol = "next")
                assertEquals(shared.dp(48), button.minimumWidth)
                assertEquals(shared.dp(48), button.minimumHeight)
                assertNotNull(button.compoundDrawablesRelative[0])
            }
            val style=FinanceProductStyle(context)
            val renderer=FaroV5ProductFinanceD25Presentation(context)
            val title=TextView(context).apply { text="Saldo" }
            assertEquals(3,D25IconState.entries.map(style::iconColor).toSet().size)
            assertTrue(style.card != style.cardEnd)
            assertTrue(style.page != style.pageEnd)
            assertTrue(contrast(style.selectedInk,style.selectedChip)>=4.5)
            for(surface in listOf(style.card,style.cardEnd,style.elevatedEnd)) {
                assertTrue(contrast(style.ink,surface)>=4.5)
                assertTrue(contrast(style.muted,surface)>=4.5)
            }
            for(state in D25IconState.entries) {
                renderer.iconState(title,"attention",state)
                assertTrue(title.contentDescription.toString().contains(state.label))
                for(surface in listOf(style.card,style.cardEnd,style.elevatedEnd)) {
                    assertTrue(contrast(style.iconColor(state),surface)>=3.0)
                }
                val d=checkNotNull(title.compoundDrawablesRelative[0])
                val bitmap=Bitmap.createBitmap(d.bounds.width(),d.bounds.height(),Bitmap.Config.ARGB_8888)
                try {
                    d.draw(Canvas(bitmap))
                    assertTrue((0 until bitmap.width).any { x ->
                        (0 until bitmap.height).any { y -> bitmap.getPixel(x,y)==style.iconColor(state) }
                    })
                } finally { bitmap.recycle() }
            }
        }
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
            throw AssertionError("D25 dashboard navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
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
            val failure = AssertionError("D25 Dashboard shell mount ($phase): d14-navigation matches=$count; $state", original)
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
