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

/** Real authenticated DEV journeys over the existing owner scopes. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class S4FinanceD25ConnectedJourneysAndroidTest {
    @get:Rule val rule = createAndroidComposeRule<FaroV5ProductFirstDevActivity>()
    private fun nav(key: String) = hasTestTag("d14-nav-$key") and hasClickAction()
    private val query = "Consultar saldo y cuentas"
    private fun View.inventoryCleared() = text("d25-total-value") == "No disponible" &&
        findViewWithTag<View>("m4b-row") == null && findViewWithTag<View>("m4b-donut") == null
    private fun View.inventoryShown() = text("d25-total-value") == "ARS 50,00\nUSD 275,00" &&
        text("m4b-status")?.startsWith("Corte DEV") == true
    @Test fun s01InventoryRowsOpenExactAccountsWithoutMutation() {
        finance()
        openAccounts();press(query)
        awaitNative { inventoryShown() }
        var root: Path? = null
        rule.activityRule.scenario.onActivity {
            root = it.noBackupFilesDir.toPath().resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
            val expected = checkNotNull(InstrumentationRegistry.getArguments().getString("expectedFont")).toFloat()
            assertEquals(expected, it.resources.configuration.fontScale, .01f)
            assertEquals(35, Build.VERSION.SDK_INT)
            assertEquals(PackageManager.PERMISSION_DENIED, it.checkSelfPermission("android.permission.INTERNET"))
        }
        val path = checkNotNull(root)
        val bytes = durableRealityFiles(path)
        assertTrue(bytes.isNotEmpty())
        var old: Button? = null
        withView {
            val row = checkNotNull(findViewWithTag<Button>("m4b-row"))
            assertTrue(row.text.toString().contains("ARS 50,00"))
            old = row
            assertTrue(row.performClick())
        }
        awaitNative { inventoryCleared() && text("m4a-account-value") == "ARS 50,00" }
        withView {
            assertEquals("Saldo al corte: ARS 50,00", text("p003a-current"))
            checkNotNull(old).performClick() // Detached inventory callback cannot start another query.
            assertEquals("ARS 50,00", text("m4a-account-value"))
            assertTrue(button("Volver a saldo y cuentas").performClick())
            assertTrue(inventoryCleared())
        }
        openAccounts();press(query)
        awaitNative { inventoryShown() }
        withView {
            assertTrue(button("USD").performClick())
            val row = checkNotNull(findViewWithTag<Button>("m4b-row"))
            assertTrue(row.text.toString().contains("USD 275,00"))
            assertTrue(row.performClick())
        }
        awaitNative { inventoryCleared() && text("m4a-account-value") == "USD 275,00" }
        withView {
            assertEquals("Saldo al corte: USD 275,00", text("p003a-current"))
            assertEquals("No disponible", text("d25-free-value"))
        }
        assertEquals(bytes, durableRealityFiles(path))
    }

    @Test fun s02CompactAccountsAndOriginalThemes() {
        try {
            for ((mode,dark) in listOf("yes" to true,"no" to false)) {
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
                awaitNative { inventoryCleared() }
                openAccounts();press(query)
                awaitNative { inventoryShown() }
                val theme=if(dark) "dark" else "light"
                withView {
                    assertTrue(findViewWithTag<View>("d25-account-detail").isShown)
                    assertFalse(findViewWithTag<View>("d25-home").isShown)
                    val distribution = checkNotNull(findViewWithTag<LinearLayout>("d25-inventory-layout"))
                    val expected = if (resources.configuration.fontScale < 1.5f &&
                        resources.configuration.screenWidthDp >= 360) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
                    assertEquals(expected, distribution.orientation)
                    assertNotNull(findViewWithTag<View>("m4b-donut"))
                    reveal("m4b-row")
                }
                capture("journey-accounts-$theme","m4b-row")
                withView {
                    val row = checkNotNull(findViewWithTag<Button>("m4b-row"))
                    assertTrue(row.minimumHeight >= (48 * resources.displayMetrics.density).toInt())
                    for (line in 0 until row.layout.lineCount) assertEquals(0, row.layout.getEllipsisCount(line))
                    assertTrue(row.performClick())
                }
                awaitNative { text("m4a-account-value") == "ARS 50,00" }
                withView { reveal("m4a-account-value") }
                capture("journey-detail-$theme","m4a-account-value")
            }
        } finally { shell("cmd uimode night no") }
    }

    @Test fun s03UnknownAndRevokedRowsCannotOpenAnAccount() {
        assertNull(inventoryAccountSelection("unknown", "ARS", 1L))
        assertNull(inventoryAccountSelection("p003a-caja-ars", "USD", 1L))
        assertNull(inventoryAccountSelection("p003a-caja-ars", "ARS", null))
        assertEquals("p003a-caja-ars", inventoryAccountSelection("p003a-caja-ars", "ARS", 0L)?.id)
        finance()
        withView {
            val d25 = FaroV5ProductFinanceD25Presentation(context)
            val panel = LinearLayout(context)
            d25.showInventory(d25.balances(), panel, listOf(
                FaroV5ProductFinanceD25Presentation.InventoryCurrency("ARS", "ARS 1,00",
                    listOf(FaroV5ProductFinanceD25Presentation.InventoryRow("Cuenta sin selección", "ARS 1,00", 100L)), true)
            ), canInteract = { true })
            assertFalse(checkNotNull(panel.findViewWithTag<View>("m4b-row")) is Button)
        }
        openAccounts();press(query)
        awaitNative { inventoryShown() }
        var old: Button? = null
        withView { old = checkNotNull(findViewWithTag<Button>("m4b-row")) }
        awaitNative(40_000) { inventoryCleared() }
        withView {
            checkNotNull(old).performClick()
            assertEquals("No disponible", text("m4a-account-value"))
            assertNull(findViewWithTag<View>("p003a-current"))
        }
        openAccounts();press(query)
        awaitNative { inventoryShown() }
        withView { assertTrue(checkNotNull(findViewWithTag<Button>("m4b-row")).performClick()) }
        awaitNative { text("m4a-account-value") == "ARS 50,00" }
        rule.activityRule.scenario.onActivity { it.onTopResumedActivityChanged(false) }
        awaitNative { text("m4a-account-value") == "No disponible" && inventoryCleared() }
    }

    @Test fun s04PlanAndMovementReviewUseExistingGesturesOnly() {
        finance()
        lateinit var root: Path
        lateinit var obligationRoot: Path
        lateinit var expenseRoot: Path
        rule.activityRule.scenario.onActivity {
            val parent=it.noBackupFilesDir.toPath()
            root=parent.resolve(FaroV5ProductFinanceSyntheticRead.ROOT)
            obligationRoot=parent.resolve(ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_OBLIGATION_ROOT)
            expenseRoot=parent.resolve(ar.com.faro.v5.maintenance.Sql16DevSyntheticEnrollment.PRODUCT_EXPENSE_ROOT)
            assertTrue(FaroV5ProductFinanceSyntheticRead.obligationIsOffered(it.applicationContext))
            assertTrue(FaroV5ProductFinanceSyntheticRead.expenseIsOffered(it.applicationContext))
        }
        fun realityOrEmpty(path: Path) = if (Files.exists(path)) durableRealityFiles(path) else emptyMap()
        val initial = realityOrEmpty(root)
        val initialObligation = realityOrEmpty(obligationRoot)
        val initialExpense = realityOrEmpty(expenseRoot)
        openHome()
        press("Plan")
        press("Ver ventanas y obligaciones por cuenta")
        awaitNative {
            val rect = android.graphics.Rect()
            button("Consultar cuenta demo ARS").getGlobalVisibleRect(rect)
        }
        withView { assertNull(findViewWithTag<View>("p003a-current")) }
        assertEquals(initial, realityOrEmpty(root))
        assertEquals(initialObligation, realityOrEmpty(obligationRoot))
        press("Consultar cuenta demo ARS")
        awaitNative { text("m4a-account-value") == "ARS 50,00" }
        val financeBytes=durableRealityFiles(root)
        // The native rows retain the established UX02 tag after initialization.
        withView { assertNotNull("Missing native account analysis rows", findViewWithTag<LinearLayout>("ux02-read-sections")) }
        openHome()
        press("Plan")
        press("Ver ventanas y obligaciones por cuenta")
        awaitNative {
            val rect=android.graphics.Rect()
            val query=findViewWithTag<View>("p0a-obligation-query")
            val groups=findViewWithTag<LinearLayout>("ux02-read-sections")
            val obligations=findViewWithTag<View>("d25-account-obligations")
            findViewWithTag<View>("d25-analysis").isShown &&
                query?.isShown == true && query.getGlobalVisibleRect(rect) &&
                obligations != null && groups?.getChildAt(0) === obligations
        }
        press("Consultar obligaciones de este período")
        awaitNative(55_000) { text("p0a-obligation-row") == "Abrir obligación p0a-ars-current" }
        val obligationBytes=durableRealityFiles(obligationRoot)
        press("Abrir obligación p0a-ars-current")
        awaitNative { text("p0a-obligation-detail")?.contains("Importe ARS 12,34") == true }
        assertEquals(obligationBytes,durableRealityFiles(obligationRoot))
        assertEquals(financeBytes,durableRealityFiles(root))
        openHome()
        // Returning restores the standard chart-first order without another consultation.
        withView {
            val groups=checkNotNull(findViewWithTag<LinearLayout>("ux02-read-sections"))
            val chart=checkNotNull(findViewWithTag<View>("p003a-chart"))
            val windows=checkNotNull(findViewWithTag<View>("d25-account-windows"))
            val obligations=checkNotNull(findViewWithTag<View>("d25-account-obligations"))
            val table=checkNotNull(findViewWithTag<View>("d25-account-table-heading"))
            assertTrue(groups.indexOfChild(chart) in 0 until groups.indexOfChild(windows))
            assertTrue(groups.indexOfChild(windows) < groups.indexOfChild(obligations))
            assertTrue(groups.indexOfChild(obligations) < groups.indexOfChild(table))
        }
        assertEquals(financeBytes,durableRealityFiles(root))
        assertEquals(obligationBytes,durableRealityFiles(obligationRoot))
        press("Cargar movimiento")
        awaitNative {
            val rect=android.graphics.Rect()
            findViewWithTag<View>("p004d2-open")?.getGlobalVisibleRect(rect) == true
        }
        assertEquals(initialExpense,realityOrEmpty(expenseRoot))
        assertEquals(financeBytes,durableRealityFiles(root))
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
            throw AssertionError("M4B navigation failed: target=$target tag=d14-nav-$key matches=${count()}", e)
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
            val failure = AssertionError("D25 Journeys shell mount ($phase): d14-navigation matches=$count; $state", original)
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
            "finance-journeys").apply { mkdirs() }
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
