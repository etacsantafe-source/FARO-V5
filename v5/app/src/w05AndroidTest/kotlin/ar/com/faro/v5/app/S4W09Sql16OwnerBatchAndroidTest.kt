@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")
package ar.com.faro.v5.app

import android.app.Application
import android.os.Build
import android.os.Process
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.view.ViewGroup
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import ar.com.faro.v5.maintenance.*
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.nio.file.StandardOpenOption.WRITE
import java.security.MessageDigest
import java.time.ZoneOffset
import java.util.Properties
import java.util.UUID
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Android process and lease; synthetic owner decisions do not authorize a launcher. */
@RunWith(AndroidJUnit4::class)
class S4W09Sql16OwnerBatchAndroidTest {
    @Test fun ownerBatchUsesPrivateSql16AndSeparatesBothReadDecisions() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        assertEquals("ar.com.faro.alpha.v2coredev", app.packageName)
        assertEquals(app.applicationInfo.uid, Process.myUid())
        assertEquals(35, Build.VERSION.SDK_INT)
        assertFalse(FaroV5HostCertification.V2_ACTIVE_ENABLED)
        withFixture(app) { (root, operation, selected, seal, pin) ->
            val gate = SingleProcessMaterialWriteGate()
            val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
            val directory = root.resolve("generations").resolve(Sql16DevBootstrapImage.generationName(selected.generationId))
            fun stores() = GenerationStoreFiles.WORKSPACE_V2.associateWith { digest(Files.readAllBytes(directory.resolve(it))) }
            val before = stores()
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                lateinit var activity: FaroV5V2CoreDevActivity
                scenario.onActivity { a ->
                    activity = a
                    assertTrue(a.resources.configuration.fontScale >= 1.9f)
                    assertTrue(a.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                }
                val epoch = UUID.randomUUID().toString()
                val pointer = FileActiveGenerationPointer(root)
                FaroV5AndroidSandboxPrincipal(app.packageName, selected, pointer, epoch,
                    { epoch.takeIf { activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) } },
                    AndroidPlatformSandboxFactsReader(app),
                ).use { sandbox ->
                    val uid = checkNotNull(sandbox.currentEvidenceOrNull())
                    val principal = digest("${uid.sessionNonce}:${uid.applicationId}:${uid.applicationUid}".toByteArray())
                    fun live(): Boolean = sandbox.currentEvidenceOrNull() == uid
                    val now = System.currentTimeMillis()
                    val selection = W08BalanceProjection.Selection(FinanceCurrencyCode.of("ARS"), FinanceAccountId.of("w06-cash"))
                    fun finance() = Sql16DevFinanceProjectionTicket(
                        operation, selected, seal, pin, principal, epoch, selection, now - 1, now + 20_000,
                    )
                    val ctx = Sql16DevCommerceReadContext(operation, selected, seal, pin, principal, epoch, now - 1, now + 20_000)
                    val need = Sql16DevCommerceReadTicket.Need(ctx, HouseholdNeedId("w09-selected-need"))
                    val sku = CommercialProductKey("w09-selected-yerba")
                    val product = Sql16DevCommerceReadTicket.Product(ctx, sku)
                    val request = RealityW08ProjectionReadPort.Request(selection, ZoneOffset.UTC, now)
                    FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(root, gate, ::live, transport).use { owner ->
                        val f = finance()
                        val all = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(selected,
                            Sql16DevRadarFinanceQuery(f, request) { f.takeIf { live() } },
                            Sql16DevRadarCommerceQuery(need, product, { need.takeIf { live() } }, { product.takeIf { live() } }),
                        ) { now })
                        assertEquals(500L, checkNotNull(all.finance).chart[6].valueMinor)
                        assertEquals(W08BalanceProjection.Certainty.REAL, all.finance?.chart?.get(6)?.certainty)
                        assertEquals(W08BalanceProjection.Certainty.ESTIMATED, all.finance?.presentClose?.certainty)
                        assertEquals(need.id, checkNotNull(all.commerce).need.id)
                        assertEquals(sku.value, all.commerce?.evidence?.records?.single()?.observation?.productKey)

                        val withoutEvidence = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(selected,
                            Sql16DevRadarFinanceQuery(f, request) { f.takeIf { live() } },
                            Sql16DevRadarCommerceQuery(need, product, { need.takeIf { live() } }, { null }),
                        ) { now })
                        assertEquals(500L, checkNotNull(withoutEvidence.finance).chart[6].valueMinor)
                        assertNull(withoutEvidence.commerce)

                        val freshProduct = Sql16DevCommerceReadTicket.Product(ctx, sku)
                        val withoutFinance = checkNotNull(owner.observePinnedRadarOwnerBatchDevOnly(selected,
                            Sql16DevRadarFinanceQuery(f, request) { null },
                            Sql16DevRadarCommerceQuery(need, freshProduct, { need.takeIf { live() } }, { freshProduct.takeIf { live() } }),
                        ) { now })
                        assertNull(withoutFinance.finance)
                        assertEquals(sku.value, checkNotNull(withoutFinance.commerce).evidence.records.single().observation.productKey)
                    }
                    assertEquals(selected, pointer.read())
                    assertEquals(before, stores())
                }
            }
        }
    }

    @Test fun nativeOwnerConsentRequiresThreeScopedGesturesAndClearsOnPause() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        withFixture(app) { fixture ->
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                val account = FaroV5W09Sql16NativeRadarReadConsent.Selection.Finance(
                    FinanceAccountId.of("w06-cash"), FinanceCurrencyCode.of("ARS"),
                )
                val need = FaroV5W09Sql16NativeRadarReadConsent.Selection.Need(HouseholdNeedId("w09-selected-need"))
                val product = FaroV5W09Sql16NativeRadarReadConsent.Selection.Product(CommercialProductKey("w09-selected-yerba"))
                val scope = FaroV5W09Sql16NativeRadarReadConsent.Selections(account, need, product)
                lateinit var owner: FaroV5W09Sql16NativeRadarReadConsent
                lateinit var financeButton: Button
                lateinit var needButton: Button
                lateinit var productButton: Button
                scenario.onActivity { activity ->
                    assertTrue(activity.resources.configuration.fontScale >= 1.9f)
                    assertNull(FaroV5W09Sql16NativeRadarReadConsent.open(activity, fixture.root,
                        fixture.selected.copy(sequence = fixture.selected.sequence + 1), scope))
                    owner = checkNotNull(FaroV5W09Sql16NativeRadarReadConsent.open(
                        activity, fixture.root, fixture.selected, scope,
                    ))
                    val column = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                    financeButton = Button(activity).apply { text = "Confirmar lectura de cuenta" }
                    needButton = Button(activity).apply { text = "Confirmar lectura de necesidad" }
                    productButton = Button(activity).apply { text = "Confirmar lectura de producto" }
                    listOf(financeButton, needButton, productButton).forEach { column.addView(it) }
                    activity.addContentView(column, ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    ))
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertFalse(owner.bind(financeButton, financeButton, productButton))
                    assertTrue(owner.bind(financeButton, needButton, productButton))
                    assertNull(owner.current(account))
                    assertNull(owner.current(need))
                    assertNull(owner.current(product))
                    assertTrue(financeButton.performClick())
                    val a = checkNotNull(owner.current(account))
                    assertNull(owner.current(need))
                    assertNull(owner.current(product))
                    assertNull(owner.current(account.copy(currency = FinanceCurrencyCode.of("USD"))))
                    assertTrue(productButton.performClick())
                    assertNotNull(owner.current(product))
                    assertNull(owner.current(need))
                    assertTrue(needButton.performClick())
                    assertNotNull(owner.current(need))
                    assertSame(a, owner.current(account))
                }
                scenario.moveToState(Lifecycle.State.STARTED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                scenario.onActivity {
                    assertNull(owner.current(account))
                    assertNull(owner.current(need))
                    assertNull(owner.current(product))
                    assertFalse(financeButton.performClick())
                    assertFalse(owner.bind(financeButton, needButton, productButton))
                }
            }
        }
    }

    @Test fun nativeReadFencesDriveOnlyAdmittedSql16SourcesOffMain() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        assertFalse(Looper.myLooper() == Looper.getMainLooper())
        withFixture(app) { fixture ->
            ActivityScenario.launch(FaroV5V2CoreDevActivity::class.java).use { scenario ->
                val finance = FaroV5W09Sql16NativeRadarReadConsent.Selection.Finance(
                    FinanceAccountId.of("w06-cash"), FinanceCurrencyCode.of("ARS"),
                )
                val need = FaroV5W09Sql16NativeRadarReadConsent.Selection.Need(HouseholdNeedId("w09-selected-need"))
                val product = FaroV5W09Sql16NativeRadarReadConsent.Selection.Product(CommercialProductKey("w09-selected-yerba"))
                lateinit var owner: FaroV5W09Sql16NativeRadarReadConsent
                lateinit var container: LinearLayout
                lateinit var financeButton: Button
                lateinit var needButton: Button
                lateinit var productButton: Button
                lateinit var financeFence: FaroV5W09Sql16NativeRadarReadConsent.ReadFence
                lateinit var needFence: FaroV5W09Sql16NativeRadarReadConsent.ReadFence
                lateinit var productFence: FaroV5W09Sql16NativeRadarReadConsent.ReadFence
                scenario.onActivity { activity ->
                    assertTrue(activity.resources.configuration.fontScale >= 1.9f)
                    owner = checkNotNull(FaroV5W09Sql16NativeRadarReadConsent.open(activity, fixture.root,
                        fixture.selected, FaroV5W09Sql16NativeRadarReadConsent.Selections(finance, need, product)))
                    container = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                    financeButton = Button(activity).apply { text = "Leer cuenta seleccionada" }
                    needButton = Button(activity).apply { text = "Leer necesidad seleccionada" }
                    productButton = Button(activity).apply { text = "Leer evidencia del producto" }
                    listOf(financeButton, needButton, productButton).forEach { container.addView(it) }
                    activity.addContentView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT))
                }
                instrumentation.waitForIdleSync()
                scenario.onActivity {
                    assertTrue(owner.bind(financeButton, needButton, productButton))
                    assertTrue(financeButton.performClick())
                    financeFence = checkNotNull(owner.captureReadFence(finance))
                    assertNull(owner.captureReadFence(need))
                    assertNull(owner.captureReadFence(product))
                }
                val gate = SingleProcessMaterialWriteGate()
                val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
                val principal = digest("w09-dev-read:${app.packageName}:${Process.myUid()}".toByteArray())
                val epoch = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val selected = fixture.selected
                val account = W08BalanceProjection.Selection(finance.currency, finance.account)
                val request = RealityW08ProjectionReadPort.Request(account, ZoneOffset.UTC, now)
                val f = Sql16DevFinanceProjectionTicket(fixture.operation, selected, fixture.seal, fixture.pin,
                    principal, epoch, account, now - 1, now + 20_000)
                val ctx = Sql16DevCommerceReadContext(fixture.operation, selected, fixture.seal, fixture.pin,
                    principal, epoch, now - 1, now + 20_000)
                val h = Sql16DevCommerceReadTicket.Need(ctx, need.id)
                val c = Sql16DevCommerceReadTicket.Product(ctx, product.key)
                // Keep the maintenance-internal result in the test's read lambda and assert typed values.
                data class ReadOutcome(val financePresent: Boolean, val cutoff: Long?, val commercePresent: Boolean, val sku: String?)
                fun read(commercial: Boolean): ReadOutcome =
                    FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(fixture.root, gate, { true }, transport).use { holder ->
                        val result = holder.observePinnedRadarOwnerBatchDevOnly(selected,
                            Sql16DevRadarFinanceQuery(f, request) { f.takeIf { financeFence.isCurrent() } },
                            if (commercial) Sql16DevRadarCommerceQuery(h, c, {
                                h.takeIf { needFence.isCurrent() }
                            }, {
                                c.takeIf { productFence.isCurrent() }
                            }) else null,
                        ) { now } ?: error("Pinned result unavailable")
                        val balance: W08BalanceProjection.Result? = result.finance
                        val cutoff: Long? = balance?.chart?.getOrNull(6)?.valueMinor
                        val observedProduct: String? = result.commerce?.evidence?.records?.singleOrNull()?.observation?.productKey
                        ReadOutcome(balance != null, cutoff, result.commerce != null, observedProduct)
                    }
                val first = read(false)
                assertEquals(500L, first.cutoff ?: error("Missing authorized cutoff"))
                assertFalse(first.commercePresent)
                scenario.onActivity {
                    assertTrue(needButton.performClick())
                    needFence = checkNotNull(owner.captureReadFence(need))
                    assertNull(owner.captureReadFence(product))
                }
                assertFalse(read(false).commercePresent)
                scenario.onActivity {
                    assertTrue(productButton.performClick())
                    productFence = checkNotNull(owner.captureReadFence(product))
                }
                val both = read(true)
                assertEquals(500L, both.cutoff ?: error("Missing authorized cutoff"))
                assertTrue(both.commercePresent)
                assertEquals(product.key.value, both.sku)
                scenario.onActivity { container.removeView(productButton) }
                assertFalse(productFence.isCurrent())
                assertTrue(needFence.isCurrent())
                assertTrue(financeFence.isCurrent())
                val removedEvidence = read(true)
                assertEquals(500L, removedEvidence.cutoff ?: error("Missing authorized cutoff"))
                assertFalse(removedEvidence.commercePresent)
                scenario.moveToState(Lifecycle.State.STARTED)
                scenario.moveToState(Lifecycle.State.RESUMED)
                assertFalse(financeFence.isCurrent())
                assertFalse(needFence.isCurrent())
                val paused = read(true)
                assertFalse(paused.financePresent)
                assertFalse(paused.commercePresent)
                assertEquals(selected, FileActiveGenerationPointer(fixture.root).read())
            }
        }
    }

    private data class Fixture(
        val root: Path, val operation: MaintenanceOperationId, val selected: ActiveGenerationPointer,
        val seal: String, val pin: String,
    )

    private fun <T> withFixture(app: Application, run: (Fixture) -> T): T {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val descriptor = Properties().apply { assets.open("faro-w09-owner-batch-fixture.properties").use { load(it) } }
        val operation = MaintenanceOperationId(checkNotNull(descriptor.getProperty("operation")))
        val compressed = assets.open("faro-w09-owner-batch-fixture.zip").use { it.readNBytes(16 * 1024 * 1024 + 1) }
        check(compressed.size <= 16 * 1024 * 1024 && digest(compressed) == descriptor.getProperty("bundle"))
        val root = Files.createTempDirectory(app.noBackupFilesDir.toPath().toRealPath(), "faro-p2-sql16-w09-radar-test-")
        try {
            expandFixture(root, compressed)
            val seal = checkNotNull(descriptor.getProperty("seal"))
            val image = Sql16DevBootstrapImage.Result(root, seal)
            val transport = FaroV5Sql16AndroidNoReplace.forIsolatedDevApp(app)
            val gate = SingleProcessMaterialWriteGate()
            val (selected, pin) = FileSql16DevRootLeaseOwner.acquireExistingAndroidTreeDevOnly(
                root, gate, { true }, transport,
            ).use { owner ->
                val pointer = owner.executeBootstrapCutoverDevOnly(image, operation).selected
                owner.reserveBootstrapMaterialFenceDevOnly(image, operation, pointer)
                pointer to owner.materialTargetPinDevOnly(image, operation, pointer)
            }
            return run(Fixture(root, operation, selected, seal, pin))
        } finally {
            Files.walk(root).use { files -> files.sorted(Comparator.reverseOrder()).forEach { Files.delete(it) } }
        }
    }

    private fun digest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun expandFixture(root: Path, bytes: ByteArray) = ZipInputStream(bytes.inputStream()).use { zip ->
        val seen = mutableSetOf<Path>()
        val validPart = Regex("[a-zA-Z0-9._-]{1,140}")
        var total = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            val names = entry.name.removeSuffix("/").split("/")
            check(names.size <= 8 && names.all { validPart.matches(it) && it != "." && it != ".." })
            val path = names.fold(root) { base, name -> base.resolve(name) }
            check(path.startsWith(root) && path != root && seen.add(path) && seen.size <= 200)
            if (entry.isDirectory) Files.createDirectory(path)
            else Files.newOutputStream(path, CREATE_NEW, WRITE).use { out ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = zip.read(buf)
                    if (n < 0) break
                    total += n
                    check(total <= 32 * 1024 * 1024)
                    out.write(buf, 0, n)
                }
            }
            zip.closeEntry()
        }
        check(seen.size > 20)
    }
}
