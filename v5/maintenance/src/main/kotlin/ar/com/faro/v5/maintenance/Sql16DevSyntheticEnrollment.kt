package ar.com.faro.v5.maintenance

import ar.com.faro.v5.evidence.CommercialProductKey
import ar.com.faro.v5.owner.finance.api.FinanceAccountId
import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection
import ar.com.faro.v5.owner.household.api.HouseholdNeedId
import ar.com.faro.v5.owner.matters.api.MatterRecord
import ar.com.faro.v5.store.reality.RealityW08ProjectionReadPort
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.READ
import java.security.MessageDigest
import java.time.ZoneId

/**
 * Technical setup only. The Android launcher supplies the expected values from its
 * independently packaged, synthetic-only manifest and protects the returned pin.
 * This neither issues an owner grant nor opens any business store.
 */
object Sql16DevSyntheticEnrollment {
    class Expected(
        val operation: MaintenanceOperationId,
        val pointer: ActiveGenerationPointer,
        val seal: String,
    ) {
        init { require(HEX.matches(seal)) }
    }

    fun enrollFresh(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected,
    ): String {
        val image = Sql16DevBootstrapImage.Result(root, expected.seal)
        Sql16DevBootstrapImage.requirePristine(image)
        val original = checkNotNull(FileSql16DevExistingRecordSnapshotReader(root)
            .readOriginalJ1TicketAndIntentDevOnly(expected.operation))
        check(expected.pointer == ActiveGenerationPointer(
            Math.addExact(original.origin.sequence, 1L), original.target,
        ))
        check(owner.executeBootstrapCutoverDevOnly(image, expected.operation).selected == expected.pointer)
        check(owner.reserveBootstrapMaterialFenceDevOnly(image, expected.operation, expected.pointer) == expected.pointer)
        return owner.materialTargetPinDevOnly(image, expected.operation, expected.pointer)
    }

    fun verify(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, externallyRecordedPin: String,
    ) {
        require(HEX.matches(externallyRecordedPin))
        val image = Sql16DevBootstrapImage.Result(root, expected.seal)
        check(owner.materialTargetPinDevOnly(image, expected.operation, expected.pointer,
            externallyRecordedPin) == externallyRecordedPin)
        check(FileActiveGenerationPointer(root).read() == expected.pointer)
    }

    // Use the protected SQL16 DEV namespace without sharing W09 or W10 identity.
    const val PRODUCT_OBJECTIVE_ROOT = "faro-p2-sql16-productfirst-objective-read-v1"
    const val PRODUCT_OBJECTIVE = "p002b-demo-objective"
    const val PRODUCT_OPERATION = "p002b-product-objective-original"
    const val PRODUCT_GENERATION = "p002b-product-objective-sql16"
    const val PRODUCT_OBJECTIVE_SEQUENCE = 32L

    /** Only one build-authored Objective in ProductFirst's independently authenticated DEV image. */
    fun readProductObjective(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        current: () -> Boolean,
    ): Deadline? {
        check(root.fileName.toString() == PRODUCT_OBJECTIVE_ROOT &&
            expected.operation.value == PRODUCT_OPERATION && expected.pointer.generationId.value == PRODUCT_GENERATION)
        if (!current()) return null
        verify(root, owner, expected, pin)
        return owner.observePinnedSyntheticDeadline(expected, pin,
            Sql16DevSyntheticPlanningRows.Source.OBJECTIVE, PRODUCT_OBJECTIVE, current)
    }

    data class ProductObjectiveSnapshot(
        val revision: Long,
        val record: ar.com.faro.v5.owner.objectives.api.ObjectiveRecord,
        val detailsRecorded: Boolean,
    ) {
        init { require(revision >= 0 && record.id.value == PRODUCT_OBJECTIVE) }
    }

    private fun requireProductObjectiveIdentity(root: Path, expected: Expected) {
        check(root.fileName.toString() == PRODUCT_OBJECTIVE_ROOT &&
            expected.operation.value == PRODUCT_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_GENERATION &&
            expected.pointer.sequence == PRODUCT_OBJECTIVE_SEQUENCE)
    }

    /** Exact selected Objective details, independent of Home's deadline authorization. */
    fun readProductObjectiveDetails(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        selector: String, current: () -> Boolean,
    ): ProductObjectiveSnapshot? {
        if (!current() || selector != PRODUCT_OBJECTIVE) return null
        requireProductObjectiveIdentity(root, expected)
        verify(root, owner, expected, pin)
        return owner.observePinnedProductObjectiveDetails(expected, pin, selector, current)?.takeIf { current() }
    }

    internal fun verifyProductObjectiveReadOnlyImage(root: Path, expected: Expected, directory: Path,
        current: () -> Unit): MatterReadSeal {
        requireProductObjectiveIdentity(root, expected)
        return verifyCheckpointedReadOnlyImage(root, expected, directory, current)
    }

    const val PRODUCT_MATTER_ROOT = "faro-p2-sql16-productfirst-matter-read-v1"
    const val PRODUCT_MATTER_OPERATION = "p0c-product-matter-original"
    const val PRODUCT_MATTER_GENERATION = "p0c-product-matter-sql16"
    const val PRODUCT_MATTER_SEQUENCE = 32L
    val productMatterIds: List<String> get() = (1..6).map { "p0c-matter-$it" }

    /** Bounded selectors over the separate authenticated ProductFirst DEV image; never a list API. */
    fun readProductMatters(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        selectors: List<String>, current: () -> Boolean,
    ): List<Deadline>? {
        if (!current() || selectors.isEmpty() || selectors.distinct().size != selectors.size ||
            selectors.any { it !in productMatterIds }) return null
        check(root.fileName.toString() == PRODUCT_MATTER_ROOT &&
            expected.operation.value == PRODUCT_MATTER_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_MATTER_GENERATION &&
            expected.pointer.sequence == PRODUCT_MATTER_SEQUENCE)
        verify(root, owner, expected, pin)
        val rows = selectors.map { id ->
            owner.observePinnedSyntheticDeadline(expected, pin,
                Sql16DevSyntheticPlanningRows.Source.MATTER, id, current) ?: return null
        }
        return rows.takeIf { current() && it.map(Deadline::revision).distinct().size == 1 }
    }

    /** Explicit extension provenance prevents coloring a legacy default as recorded priority. */
    data class ProductMatterRecord(val record: MatterRecord, val priorityRecorded: Boolean)
    data class ProductMatterSnapshot(val revision: Long, val rows: List<ProductMatterRecord>) {
        init {
            require(revision >= 0L && rows.map { it.record.id.value } == Sql16DevSyntheticEnrollment.productMatterIds)
        }
    }

    /** Separate, exact six-item consultation against the existing read-only profile. */
    fun readProductMatterDetails(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        selectors: List<String>, current: () -> Boolean,
    ): ProductMatterSnapshot? {
        if (!current() || selectors != productMatterIds) return null
        check(root.fileName.toString() == PRODUCT_MATTER_ROOT &&
            expected.operation.value == PRODUCT_MATTER_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_MATTER_GENERATION &&
            expected.pointer.sequence == PRODUCT_MATTER_SEQUENCE)
        verify(root, owner, expected, pin)
        return owner.observePinnedProductMatterDetails(expected, pin, selectors, current)?.takeIf { current() }
    }

    /**
     * A material pin protects file identity, deliberately not material bytes on
     * write-enabled profiles. This read-only Matter profile additionally must
     * match the independently packaged seal for every selected store and sidecar.
     */
    internal data class MatterReadSeal(val size: Long, val sha256: String, val auxiliary: Map<String,String>)

    internal fun verifyProductMatterReadOnlyImage(root: Path, expected: Expected, directory: Path, current: () -> Unit): MatterReadSeal {
        current()
        check(root.fileName.toString() == PRODUCT_MATTER_ROOT && expected.operation.value == PRODUCT_MATTER_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_MATTER_GENERATION && expected.pointer.sequence == PRODUCT_MATTER_SEQUENCE)
        return verifyCheckpointedReadOnlyImage(root, expected, directory, current)
    }

    /** Root/profile identity has already been checked by the narrow caller. */
    private fun verifyCheckpointedReadOnlyImage(root: Path, expected: Expected, directory: Path,
        current: () -> Unit): MatterReadSeal {
        current()
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        check(directory == root.resolve(prefix) && directory.toRealPath() == directory)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        check(entries.all { it.size == 4 } && entries.map { it[1] }.distinct().size == entries.size)
        val map = entries.associateBy { it[1] }
        fun stamp(file: Path) = Files.readAttributes(file, "unix:dev,ino,nlink,size,lastModifiedTime", NOFOLLOW_LINKS)
        fun hashFile(file: Path, size: Long): Pair<String, Map<String,Any>> {
            current()
            val before = stamp(file)
            check(size in 0..(64L * 1024 * 1024) && Files.isRegularFile(file, NOFOLLOW_LINKS) &&
                file.toRealPath() == file && (before["nlink"] as Number).toLong() == 1L &&
                (before["size"] as Number).toLong() == size)
            val hash = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { input ->
                val buffer = ByteArray(8192)
                var count = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    count += n
                    check(count <= size)
                    hash.update(buffer, 0, n)
                }
                check(count == size)
            }
            check(stamp(file) == before)
            current()
            return hex(hash.digest()) to before
        }
        val auxiliary = linkedMapOf<String,String>()
        for (main in GenerationStoreFiles.WORKSPACE_V2) {
            current()
            val row = checkNotNull(map[prefix + main])
            check(HEX.matches(row[3]) && row[2].toLong() > 0)
            check(hashFile(directory.resolve(main),row[2].toLong()).first == row[3]) { "Read-only Matter image no longer sealed" }
            // This exact P0C export is checkpointed main-only. Never discard a
            // sealed or unsealed material WAL; a different profile needs its own contract.
            check(listOf("-wal","-shm","-journal").none { map.containsKey(prefix + main + it) })
            val wal = directory.resolve("$main-wal")
            val shm = directory.resolve("$main-shm")
            check(Files.notExists(directory.resolve("$main-journal"), NOFOLLOW_LINKS))
            val walPresent = !Files.notExists(wal, NOFOLLOW_LINKS)
            val shmPresent = !Files.notExists(shm, NOFOLLOW_LINKS)
            if (walPresent || shmPresent) {
                check(main == GenerationStoreFiles.REALITY && walPresent && shmPresent)
                // Prior P0C Radar read may have created an empty WAL + SHM.
                // No WAL material is ignored; preserve auxiliary identity and bytes.
                val empty = hashFile(wal,0L)
                check(empty.first == hex(MessageDigest.getInstance("SHA-256").digest(byteArrayOf())))
                val shmSize = (stamp(shm)["size"] as Number).toLong()
                check(shmSize in 1L..(4L * 1024 * 1024))
                val shared = hashFile(shm,shmSize)
                for ((name, pair) in listOf("wal" to empty,"shm" to shared)) {
                    auxiliary[name] = pair.first + ":" + pair.second.toSortedMap().entries.joinToString("|")
                }
            }
        }
        val row = map.getValue(prefix + GenerationStoreFiles.REALITY)
        current()
        return MatterReadSeal(row[2].toLong(),row[3],auxiliary)
    }

    // Independent SmartCompra technical profile; enrollment is NOT approval or a grant.
    const val PRODUCT_SMARTCOMPRA_ROOT = "faro-p2-sql16-productfirst-smartcompra-write-v1"
    const val PRODUCT_SMARTCOMPRA_OPERATION = "smartcompra-m4b2-original"
    const val PRODUCT_SMARTCOMPRA_GENERATION = "smartcompra-m4b2-sql16"
    const val PRODUCT_SMARTCOMPRA_SEQUENCE = 32L
    const val PRODUCT_SMARTCOMPRA_PRINCIPAL = "smartcompra-m4b2-demo"
    const val PRODUCT_SMARTCOMPRA_CHAT = "smartcompra-m4b2-demo-chat"

    fun requireProductSmartCompraIdentity(root: Path, expected: Expected) {
        check(root.fileName.toString() == PRODUCT_SMARTCOMPRA_ROOT &&
            expected.operation.value == PRODUCT_SMARTCOMPRA_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_SMARTCOMPRA_GENERATION &&
            expected.pointer.sequence == PRODUCT_SMARTCOMPRA_SEQUENCE)
    }

    // An independent synthetic historical basket; no authority outside these two selections.
    const val PRODUCT_COMMERCE_ROOT = "faro-p2-sql16-productfirst-smartcompra-commerce-v1"
    const val PRODUCT_COMMERCE_OPERATION = "smartcompra-m4c-original"
    const val PRODUCT_COMMERCE_GENERATION = "smartcompra-m4c-sql16"
    const val PRODUCT_COMMERCE_SEQUENCE = 32L

    fun requireProductCommerceIdentity(root: Path, expected: Expected) {
        check(root.fileName.toString() == PRODUCT_COMMERCE_ROOT &&
            expected.operation.value == PRODUCT_COMMERCE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_COMMERCE_GENERATION &&
            expected.pointer.sequence == PRODUCT_COMMERCE_SEQUENCE)
    }

    data class ProductCommerceLine(
        val need: ar.com.faro.v5.owner.household.api.HouseholdNeed,
        val revision: Long,
        val historical: ar.com.faro.v5.evidence.CommercialTypedPriceComparisonResult,
    )

    /** Two distinct explicit owner decisions, bound to the same pre-authenticated technical root/session. */
    fun readProductCommerce(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        need: ReadScope?, product: ReadScope?, selected: List<String>, asOf: Long,
        expectedWatermark: String,
    ): List<ProductCommerceLine>? {
        if (need == null || product == null || need === product ||
            need.technicalPrincipal != product.technicalPrincipal || need.sessionEpoch != product.sessionEpoch ||
            selected.size !in 1..2 || selected.distinct().size != selected.size ||
            selected.any { it !in listOf("arroz", "porotos") } || !need.live() || !product.live()) return null
        require(HEX.matches(expectedWatermark))
        requireProductCommerceIdentity(root, expected)
        verify(root, owner, expected, pin)
        val context = Sql16DevCommerceReadContext(expected.operation, expected.pointer, expected.seal, pin,
            need.technicalPrincipal, need.sessionEpoch, asOf, Math.addExact(asOf, 30_000L))
        val queries = selected.map { item ->
            val n = Sql16DevCommerceReadTicket.Need(context, HouseholdNeedId("m4c-need-$item"))
            val p = Sql16DevCommerceReadTicket.Product(context, CommercialProductKey("m4c-product-$item"))
            Sql16DevRadarCommerceQuery(n, p, { n.takeIf { need.live() } }, { p.takeIf { product.live() } })
        }
        val result = owner.observePinnedProductCommerceDevOnly(queries, asOf) ?: return null
        if (!need.live() || !product.live() || FileActiveGenerationPointer(root).read() != expected.pointer) return null
        // The material pin permits in-place writes by design in other profiles.
        // This read-only fixture must also match its independently built content identity.
        if (result.size != selected.size || result.any { it.evidence.sourceWatermark != expectedWatermark ||
                it.comparison?.sourceWatermark != expectedWatermark }) return null
        for ((item, line) in selected.zip(result)) {
            val n = line.need
            val rice = item == "arroz"
            if (line.householdRevision != 3L || n.id.value != "m4c-need-$item" ||
                n.name.value != (if (rice) "Arroz" else "Porotos") ||
                n.quantity.thousandths != (if (rice) 2000L else 3000L) ||
                n.quantity.unit != ar.com.faro.v5.owner.household.api.HouseholdNeedUnit.UNIT ||
                n.status != ar.com.faro.v5.owner.household.api.HouseholdNeedStatus.OPEN ||
                n.priority != ar.com.faro.v5.owner.household.api.HouseholdNeedPriority.NORMAL ||
                n.revision != (if (rice) 1L else 2L) || n.dueDate != null) return null
        }
        if (!need.live() || !product.live()) return null
        return result.map { ProductCommerceLine(it.need, it.householdRevision, checkNotNull(it.comparison)) }
    }

    // Kitchen has its own technical read-only enrollment, separate from every previous profile.
    const val PRODUCT_KITCHEN_ROOT = "faro-p2-sql16-productfirst-kitchen-read-v1"
    const val PRODUCT_KITCHEN_OPERATION = "cocina-m4a-kitchen-original"
    const val PRODUCT_KITCHEN_GENERATION = "cocina-m4a-kitchen-sql16"
    const val PRODUCT_KITCHEN_SEQUENCE = 32L
    const val PRODUCT_KITCHEN_PRINCIPAL = "p4a-kitchen-demo-principal"

    fun requireProductKitchenIdentity(root: Path, expected: Expected) {
        check(root.fileName.toString() == PRODUCT_KITCHEN_ROOT &&
            expected.operation.value == PRODUCT_KITCHEN_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_KITCHEN_GENERATION &&
            expected.pointer.sequence == PRODUCT_KITCHEN_SEQUENCE)
    }

    // Separate ProductFirst DEV recipe/menu root, never the M4A read image.
    const val PRODUCT_KITCHEN_MENU_ROOT = "faro-p2-sql16-productfirst-kitchen-menu-v1"
    const val PRODUCT_KITCHEN_MENU_OPERATION = "cocina-m4b-kitchen-original"
    const val PRODUCT_KITCHEN_MENU_GENERATION = "cocina-m4b-kitchen-sql16"
    const val PRODUCT_KITCHEN_MENU_SEQUENCE = 32L
    const val PRODUCT_KITCHEN_MENU_PRINCIPAL = "p4b-kitchen-demo-principal"
    const val PRODUCT_KITCHEN_MENU_CHAT = "p4b-kitchen-demo-chat"

    fun requireProductKitchenMenuIdentity(root: Path, expected: Expected) {
        check(root.fileName.toString() == PRODUCT_KITCHEN_MENU_ROOT &&
            expected.operation.value == PRODUCT_KITCHEN_MENU_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_KITCHEN_MENU_GENERATION &&
            expected.pointer.sequence == PRODUCT_KITCHEN_MENU_SEQUENCE)
    }

    const val PRODUCT_FINANCE_ROOT = "faro-p2-sql16-productfirst-finance-read-v1"
    const val PRODUCT_FINANCE_OPERATION = "p003a-product-finance-original"
    const val PRODUCT_FINANCE_GENERATION = "p003a-product-finance-sql16"

    const val PRODUCT_FINANCE_SEQUENCE = 32L

    enum class ProductFinanceWindow(val offset: Int) {
        CURRENT(0), MONTH_7(7), MONTH_12(12), MONTH_36(36),
    }

    enum class ProductFinanceAccount(val id: String, val currency: String) {
        PESOS("p003a-caja-ars", "ARS"),
        DOLLARS("p003a-caja-usd", "USD");

        fun selection() = W08BalanceProjection.Selection(FinanceCurrencyCode.of(currency),
            FinanceAccountId.of(id))
    }

    /** A developer image is never consent. Only the selected account enters the bound owner ticket. */
    fun readProductFinance(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        account: ProductFinanceAccount, window: ProductFinanceWindow, scope: ReadScope, zone: ZoneId, asOf: Long,
    ): W08BalanceProjection.Result? {
        check(root.fileName.toString() == PRODUCT_FINANCE_ROOT &&
            expected.operation.value == PRODUCT_FINANCE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_FINANCE_GENERATION &&
            expected.pointer.sequence == PRODUCT_FINANCE_SEQUENCE)
        if (!scope.live()) return null
        verify(root, owner, expected, pin)
        if (!scope.live()) return null
        val selection = account.selection()
        val ticket = Sql16DevFinanceProjectionTicket(expected.operation, expected.pointer, expected.seal, pin,
            scope.technicalPrincipal, scope.sessionEpoch, selection, asOf, Math.addExact(asOf, 30_000L), window)
        val request = RealityW08ProjectionReadPort.Request(selection, zone, asOf, offsetMonths = window.offset)
        return owner.observePinnedProductFinanceDevOnly(ticket, request, { ticket.takeIf { scope.live() } })
            ?.takeIf { result ->
                scope.live() && result.selection == selection && result.stamp?.let {
                    it.generation == expected.pointer.generationId.value &&
                        it.sequence == expected.pointer.sequence && it.asOfMillis == asOf
                } == true
            }
    }

    /** Explicit separate inventory gesture over the authenticated synthetic READ image. */
    fun readProductFinanceInventory(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        scope: ReadScope, zone: ZoneId, asOf: Long,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceInventory? {
        check(root.fileName.toString() == PRODUCT_FINANCE_ROOT &&
            expected.operation.value == PRODUCT_FINANCE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_FINANCE_GENERATION &&
            expected.pointer.sequence == PRODUCT_FINANCE_SEQUENCE)
        if (!scope.live()) return null
        verify(root, owner, expected, pin)
        if (!scope.live()) return null
        val ticket = Sql16DevProductFinanceInventoryTicket(expected.operation, expected.pointer, expected.seal,
            pin, scope.technicalPrincipal, scope.sessionEpoch, asOf, Math.addExact(asOf, 30_000L))
        return owner.observePinnedProductFinanceInventoryDevOnly(ticket, zone, { ticket.takeIf { scope.live() } })
            ?.takeIf { scope.live() && it.generation == expected.pointer.generationId.value &&
                it.sequence == expected.pointer.sequence && it.asOfMillis == asOf }
    }

    const val PRODUCT_DASHBOARD_ROOT = "faro-p2-sql16-productfirst-finance-dashboard-read-v1"
    const val PRODUCT_DASHBOARD_OPERATION = "d25-dashboard-original"
    const val PRODUCT_DASHBOARD_GENERATION = "d25-dashboard-sql16"
    const val PRODUCT_DASHBOARD_SEQUENCE = 32L

    /** Dashboard is a separate authenticated read profile, not an inventory/Review expansion. */
    fun readProductFinanceDashboard(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        currency: FinanceCurrencyCode, scope: ReadScope, zone: ZoneId, asOf: Long,
    ): ar.com.faro.v5.store.reality.RealityProductFinanceDashboard? {
        check(root.fileName.toString() == PRODUCT_DASHBOARD_ROOT &&
            expected.operation.value == PRODUCT_DASHBOARD_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_DASHBOARD_GENERATION &&
            expected.pointer.sequence == PRODUCT_DASHBOARD_SEQUENCE)
        if (!scope.live()) return null
        verify(root,owner,expected,pin)
        if (!scope.live()) return null
        val ticket = Sql16DevProductFinanceDashboardTicket(expected.operation,expected.pointer,expected.seal,pin,
            scope.technicalPrincipal,scope.sessionEpoch,currency,zone,asOf,Math.addExact(asOf,30_000L))
        return owner.observePinnedProductFinanceDashboardDevOnly(ticket,{ ticket.takeIf { scope.live() } })
            ?.takeIf { scope.live() && it.currency == currency && it.zone == zone &&
                it.stamp.generation == expected.pointer.generationId.value && it.stamp.sequence == expected.pointer.sequence &&
                it.stamp.asOfMillis == asOf }
    }

    const val PRODUCT_OBLIGATION_ROOT = "faro-p2-sql16-productfirst-obligation-read-v1"
    const val PRODUCT_OBLIGATION_OPERATION = "p0a-product-obligation-original"
    const val PRODUCT_OBLIGATION_GENERATION = "p0a-product-obligation-sql16"
    const val PRODUCT_OBLIGATION_SEQUENCE = 32L
    const val PRODUCT_OBLIGATION_CURRENT = "p0a-ars-current"
    const val PRODUCT_OBLIGATION_FUTURE = "p0a-ars-m36"

    /** Build manifest facts for one synthetic account. Never consent or a Finance grant. */
    data class ProductObligationAllocation(
        val anchor: java.time.YearMonth, val accountId: String, val currency: String,
        val currentItem: String, val futureItem: String,
    ) {
        init {
            require(anchor.year in 2000..2096 && accountId == ProductFinanceAccount.PESOS.id &&
                currency == ProductFinanceAccount.PESOS.currency &&
                currentItem == PRODUCT_OBLIGATION_CURRENT && futureItem == PRODUCT_OBLIGATION_FUTURE)
        }
    }

    data class ProductObligationObservation(
        val period: java.time.YearMonth,
        val item: ar.com.faro.v5.owner.finance.api.FinanceCalendarItem?,
    )

    /** Full source proof for the exact immutable DEV profile, checked under owner custody. */
    internal fun verifyObligationReality(
        root: Path, expected: Expected, file: Path, current: () -> Unit,
    ) {
        current()
        check(root.fileName.toString() == PRODUCT_OBLIGATION_ROOT &&
            expected.operation.value == PRODUCT_OBLIGATION_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_OBLIGATION_GENERATION &&
            expected.pointer.sequence == PRODUCT_OBLIGATION_SEQUENCE)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val name = GenerationStoreFiles.REALITY
        check(file == root.resolve(prefix + name) && file.toRealPath() == file)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" }.toList()
        for (suffix in listOf("-wal", "-shm", "-journal")) {
            check(entries.none { it.getOrNull(1) == prefix + name + suffix })
            check(Files.notExists(file.resolveSibling(name + suffix), NOFOLLOW_LINKS))
        }
        val row = entries.single { it.getOrNull(1) == prefix + name }
        check(row.size == 4 && row[3].matches(Regex("[a-f0-9]{64}")))
        val size = row[2].toLong()
        check(size in 1..(32L * 1024 * 1024))
        fun stamp() = Files.readAttributes(file, "unix:dev,ino,nlink,size,lastModifiedTime", NOFOLLOW_LINKS)
        val initial = stamp()
        check(Files.isRegularFile(file, NOFOLLOW_LINKS) &&
            (initial["nlink"] as Number).toLong() == 1L && (initial["size"] as Number).toLong() == size)
        val hash = MessageDigest.getInstance("SHA-256")
        Files.newInputStream(file, READ, NOFOLLOW_LINKS).use { input ->
            val buffer = ByteArray(8192)
            var count = 0L
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                count += n
                check(count <= size)
                hash.update(buffer, 0, n)
            }
            check(count == size)
        }
        check(initial == stamp() && hex(hash.digest()) == row[3])
        for (suffix in listOf("-wal", "-shm", "-journal"))
            check(Files.notExists(file.resolveSibling(name + suffix), NOFOLLOW_LINKS))
        current()
    }

    fun readProductObligation(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        allocation: ProductObligationAllocation, account: ProductFinanceAccount, window: ProductFinanceWindow,
        zone: ZoneId, asOf: Long, exactId: String?, live: () -> Boolean,
    ): ProductObligationObservation? {
        if (!live()) return null
        check(root.fileName.toString() == PRODUCT_OBLIGATION_ROOT &&
            expected.operation.value == PRODUCT_OBLIGATION_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_OBLIGATION_GENERATION &&
            expected.pointer.sequence == PRODUCT_OBLIGATION_SEQUENCE)
        verify(root, owner, expected, pin)
        return owner.observePinnedProductObligationDevOnly(expected, pin, allocation, account, window, zone, asOf, exactId, live)
            ?.takeIf { live() }
    }

    const val PRODUCT_FINANCE_WRITE_ROOT = "faro-p2-sql16-productfirst-finance-write-v1"
    const val PRODUCT_FINANCE_WRITE_OPERATION = "p004c1-product-finance-write-original"
    const val PRODUCT_FINANCE_WRITE_GENERATION = "p004c1-product-finance-write-sql16"
    const val PRODUCT_FINANCE_WRITE_SEQUENCE = 32L

    /**
     * C1 can only verify an unmodified seed. The general material pin authenticates custody,
     * not the contents of the selected stores after writes. Require the build-authored bytes
     * as well, including whether each selected WAL/SHM was originally present.
     */
    fun verifyProductFinanceWriteSeed(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        live: () -> Boolean,
    ) = verifyProductFinanceWriteTree(root, owner, expected, pin, live, pristineReality = true)

    internal fun verifyProductFinanceWriteTree(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        live: () -> Boolean, pristineReality: Boolean,
    ) {
        check(root.fileName.toString() == PRODUCT_FINANCE_WRITE_ROOT &&
            expected.operation.value == PRODUCT_FINANCE_WRITE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_FINANCE_WRITE_GENERATION &&
            expected.pointer.sequence == PRODUCT_FINANCE_WRITE_SEQUENCE && live())
        verify(root, owner, expected, pin)
        val seal = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(seal.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(seal)) == expected.seal)
        val selected = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId)
        val directory = root.resolve(selected)
        check(directory.toRealPath() == directory)
        val entries = seal.toString(Charsets.US_ASCII).lineSequence()
            .map { it.split('	') }.filter { it.size == 4 && it[0] == "F" && it[1].startsWith("$selected/") }
            .associate { fields -> fields[1] to (fields[2].toLong() to fields[3]) }
        for (main in GenerationStoreFiles.WORKSPACE_V2) {
            if (!pristineReality && main == GenerationStoreFiles.REALITY) continue
            check(entries.containsKey("$selected/$main"))
            for (name in listOf(main, "$main-wal", "$main-shm")) {
                check(live())
                val path = directory.resolve(name)
                val entry = entries["$selected/$name"]
                if (entry == null) {
                    check(Files.notExists(path, NOFOLLOW_LINKS))
                    continue
                }
                val (length, digest) = entry
                fun stamp() = Files.readAttributes(path, "unix:dev,ino,nlink,size,lastModifiedTime", NOFOLLOW_LINKS)
                val before = stamp()
                check(Files.isRegularFile(path, NOFOLLOW_LINKS) &&
                    (before["nlink"] as Number).toLong() == 1L && (before["size"] as Number).toLong() == length &&
                    length in 0L..64L * 1024 * 1024)
                val hash = MessageDigest.getInstance("SHA-256")
                Files.newInputStream(path, READ, NOFOLLOW_LINKS).use { stream ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        check(live())
                        val n = stream.read(buffer)
                        if (n < 0) break
                        check(n > 0)
                        total += n
                        check(total <= length)
                        hash.update(buffer, 0, n)
                    }
                    check(total == length)
                }
                check(stamp() == before && hex(hash.digest()) == digest)
            }
        }
        verify(root, owner, expected, pin)
        check(live())
    }

    const val PRODUCT_ACCOUNT_ROOT = "faro-p2-sql16-productfirst-account-write-v1"
    const val PRODUCT_ACCOUNT_OPERATION = "p004d1b-product-account-original"
    const val PRODUCT_ACCOUNT_GENERATION = "p004d1b-product-account-sql16"
    const val PRODUCT_ACCOUNT_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productAccountSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_ACCOUNT_ROOT &&
            expected.operation.value == PRODUCT_ACCOUNT_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_ACCOUNT_GENERATION &&
            expected.pointer.sequence == PRODUCT_ACCOUNT_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductAccountEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productAccountSeedDigests(root, expected)
    }

    const val PRODUCT_EXPENSE_ROOT = "faro-p2-sql16-productfirst-expense-write-v1"
    const val PRODUCT_EXPENSE_OPERATION = "p004d2-product-expense-original"
    const val PRODUCT_EXPENSE_GENERATION = "p004d2-product-expense-sql16"
    const val PRODUCT_EXPENSE_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productExpenseSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_EXPENSE_ROOT &&
            expected.operation.value == PRODUCT_EXPENSE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_EXPENSE_GENERATION &&
            expected.pointer.sequence == PRODUCT_EXPENSE_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductExpenseEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productExpenseSeedDigests(root, expected)
    }

    const val PRODUCT_OBJECTIVE_WRITE_ROOT = "faro-p2-sql16-productfirst-objective-write-v1"
    const val PRODUCT_OBJECTIVE_WRITE_OPERATION = "objetivos-m4b1-original"
    const val PRODUCT_OBJECTIVE_WRITE_GENERATION = "objetivos-m4b1-sql16"
    const val PRODUCT_OBJECTIVE_WRITE_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productObjectiveWriteSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_OBJECTIVE_WRITE_ROOT &&
            expected.operation.value == PRODUCT_OBJECTIVE_WRITE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_OBJECTIVE_WRITE_GENERATION &&
            expected.pointer.sequence == PRODUCT_OBJECTIVE_WRITE_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductObjectiveWriteEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productObjectiveWriteSeedDigests(root, expected)
    }

    const val PRODUCT_MATTER_WRITE_ROOT = "faro-p2-sql16-productfirst-matter-write-v1"
    const val PRODUCT_MATTER_WRITE_OPERATION = "asuntos-m4b1-create-original"
    const val PRODUCT_MATTER_WRITE_GENERATION = "asuntos-m4b1-create-sql16"
    const val PRODUCT_MATTER_WRITE_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productMatterWriteSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_MATTER_WRITE_ROOT &&
            expected.operation.value == PRODUCT_MATTER_WRITE_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_MATTER_WRITE_GENERATION &&
            expected.pointer.sequence == PRODUCT_MATTER_WRITE_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductMatterWriteEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productMatterWriteSeedDigests(root, expected)
    }

    const val PRODUCT_INCOME_ROOT = "faro-p2-sql16-productfirst-income-write-v1"
    const val PRODUCT_INCOME_OPERATION = "p0b-product-income-original"
    const val PRODUCT_INCOME_GENERATION = "p0b-product-income-sql16"
    const val PRODUCT_INCOME_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productIncomeSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_INCOME_ROOT &&
            expected.operation.value == PRODUCT_INCOME_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_INCOME_GENERATION &&
            expected.pointer.sequence == PRODUCT_INCOME_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductIncomeEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productIncomeSeedDigests(root, expected)
    }

    const val PRODUCT_TRANSFER_ROOT = "faro-p2-sql16-productfirst-transfer-write-v1"
    const val PRODUCT_TRANSFER_OPERATION = "p004d3-product-transfer-original"
    const val PRODUCT_TRANSFER_GENERATION = "p004d3-product-transfer-sql16"
    const val PRODUCT_TRANSFER_SEQUENCE = 32L

    /** Expected pristine bytes come only from the authenticated build seal, never the installed DB. */
    internal fun productTransferSeedDigests(root: Path, expected: Expected): Map<String, String> {
        check(root.fileName.toString() == PRODUCT_TRANSFER_ROOT &&
            expected.operation.value == PRODUCT_TRANSFER_OPERATION &&
            expected.pointer.generationId.value == PRODUCT_TRANSFER_GENERATION &&
            expected.pointer.sequence == PRODUCT_TRANSFER_SEQUENCE)
        val bytes = Files.newInputStream(root.resolve(Sql16DevBootstrapImage.SEAL), READ, NOFOLLOW_LINKS)
            .use { it.readNBytes(32 * 1024 + 1) }
        check(bytes.size in 1..32 * 1024 && hex(MessageDigest.getInstance("SHA-256").digest(bytes)) == expected.seal)
        val prefix = "generations/" + Sql16DevBootstrapImage.generationName(expected.pointer.generationId) + "/"
        val entries = bytes.toString(Charsets.US_ASCII).lineSequence().map { it.split('\t') }
            .filter { it.firstOrNull() == "F" && it.getOrNull(1)?.startsWith(prefix) == true }.toList()
        val names = GenerationStoreFiles.WORKSPACE_V2.toSet()
        // The build seal covers the generation's two immutable structural
        // records too. They remain checked by the custody/pin gate and are not
        // SQLite stores or permission to admit an additional file.
        val structural = setOf(
            "descriptor-00000000000000000001.bin",
            "generation-format-00000000000000000001.bin",
        )
        val inventory = names + structural
        check(entries.size == inventory.size)
        val digests = entries.associate { row ->
            check(row.size == 4 && row[2].toLong() in 1L..(32L * 1024 * 1024) &&
                row[3].matches(Regex("[a-f0-9]{64}")))
            row[1].removePrefix(prefix) to row[3]
        }
        check(digests.keys == inventory)
        return digests.filterKeys { it in names }
    }

    fun verifyProductTransferEnrollment(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
    ) {
        verify(root, owner, expected, pin)
        productTransferSeedDigests(root, expected)
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    const val LAUNCHER_ROOT = "faro-p2-sql16-w09-synthetic-launcher-v3"
    const val DEMO_ACCOUNT = "w06-cash"
    const val DEMO_CURRENCY = "ARS"
    const val DEMO_NEED = "w09-selected-need"
    const val DEMO_PRODUCT = "w09-selected-yerba"
    const val DEMO_OBJECTIVE = "w09-demo-objective"
    const val DEMO_MATTER = "w09-demo-matter"
    const val DEMO_KITCHEN = "w09-synthetic-kitchen-only"

    /** Read-only witness supplied by a separately confirmed native button. Not an owner ticket. */
    class ReadScope(
        val technicalPrincipal: String,
        val sessionEpoch: String,
        val live: () -> Boolean,
    )
    data class Commercial(val revision: Long, val evidenceRef: String, val validUntilMillis: Long?)
    data class Deadline(
        val id: String, val title: String, val open: Boolean, val due: Long?,
        val updatedAtMillis: Long, val revision: Long,
    )
    data class Observations(
        val finance: W08BalanceProjection.Result?, val commerce: Commercial?,
        val objective: Deadline?, val matter: Deadline?,
    )

    /** Deliberately limited to the synthetic selectors; never returns a store or a reusable grant. */
    fun readLauncherRadar(
        root: Path, owner: FileSql16DevRootLeaseOwner, expected: Expected, pin: String,
        finance: ReadScope?, need: ReadScope?, product: ReadScope?, zone: ZoneId, asOf: Long,
        objective: ReadScope?, matter: ReadScope?,
    ): Observations? {
        check(root.fileName.toString() == LAUNCHER_ROOT)
        val f = finance?.takeIf { it.live() }
        val n = need?.takeIf { it.live() }
        val p = product?.takeIf { it.live() }
        val commerce = n != null && p != null && n !== p &&
            n.technicalPrincipal == p.technicalPrincipal && n.sessionEpoch == p.sessionEpoch
        if (f == null && !commerce && objective?.live?.invoke() != true && matter?.live?.invoke() != true) return null
        verify(root, owner, expected, pin)
        val expires = Math.addExact(asOf, 30_000L)
        val financeQuery = f?.let { accountScope ->
            val selection = W08BalanceProjection.Selection(FinanceCurrencyCode.of(DEMO_CURRENCY),
                FinanceAccountId.of(DEMO_ACCOUNT))
            val ticket = Sql16DevFinanceProjectionTicket(expected.operation, expected.pointer, expected.seal, pin,
                accountScope.technicalPrincipal, accountScope.sessionEpoch, selection, asOf, expires)
            Sql16DevRadarFinanceQuery(ticket, RealityW08ProjectionReadPort.Request(selection, zone, asOf)) {
                ticket.takeIf { accountScope.live() }
            }
        }
        val commerceQuery = if (!commerce) null else {
            val needScope = checkNotNull(n)
            val productScope = checkNotNull(p)
            val context = Sql16DevCommerceReadContext(expected.operation, expected.pointer, expected.seal, pin,
                needScope.technicalPrincipal, needScope.sessionEpoch, asOf, expires)
            val needTicket = Sql16DevCommerceReadTicket.Need(context, HouseholdNeedId(DEMO_NEED))
            val productTicket = Sql16DevCommerceReadTicket.Product(context, CommercialProductKey(DEMO_PRODUCT))
            Sql16DevRadarCommerceQuery(needTicket, productTicket,
                { needTicket.takeIf { needScope.live() } }, { productTicket.takeIf { productScope.live() } })
        }
        val out = owner.observePinnedRadarOwnerBatchDevOnly(expected.pointer, financeQuery, commerceQuery) ?: return null
        val selected = out.commerce?.takeIf { n?.live() == true && p?.live() == true }?.let {
            Commercial(it.householdRevision, it.evidence.sourceWatermark,
                it.evidence.records.singleOrNull()?.terms?.validUntilEpochMillis)
        }
        val o = objective?.let {
            owner.observePinnedSyntheticDeadline(expected, pin, Sql16DevSyntheticPlanningRows.Source.OBJECTIVE,
                DEMO_OBJECTIVE, it.live)
        }
        val m = matter?.let {
            owner.observePinnedSyntheticDeadline(expected, pin, Sql16DevSyntheticPlanningRows.Source.MATTER,
                DEMO_MATTER, it.live)
        }
        if (FileActiveGenerationPointer(root).read() != expected.pointer) return null
        return Observations(out.finance?.takeIf { f?.live() == true },
            selected?.takeIf { n?.live() == true && p?.live() == true },
            o?.takeIf { objective?.live?.invoke() == true }, m?.takeIf { matter?.live?.invoke() == true })
    }

    private val HEX = Regex("[a-f0-9]{64}")
}
