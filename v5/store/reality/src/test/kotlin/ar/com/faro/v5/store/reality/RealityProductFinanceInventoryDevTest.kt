package ar.com.faro.v5.store.reality

import ar.com.faro.v5.owner.finance.api.*
import ar.com.faro.v5.owner.finance.api.W08BalanceProjection as W
import java.time.ZoneId
import java.nio.file.Files
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class RealityProductFinanceInventoryDevTest {
    private val zone = ZoneId.of("UTC")
    private val stamp = W.Stamp("dev", 32, 3, 1_800_000_000_000L)
    private fun acct(id: String, currency: String, value: Long) =
        FinanceAccountSnapshot(FinanceAccountId.of(id), FinanceAccountDisplayName.of(id),
            FinanceCurrencyCode.of(currency), FinanceAccountNature.CASH, value)
    private val a = acct("a", "ARS", 100)
    private val b = acct("b", "ARS", 200)
    private val c = acct("c", "USD", 300)
    private fun catalog(accounts: List<FinanceAccountSnapshot>) = accounts.map {
        RealityW08ProjectionReadPort.Account(it.accountId, it.displayName, it.currency)
    }
    private fun openings(accounts: List<FinanceAccountSnapshot>) = accounts.associate {
        it.accountId to W.Opening(it.openingBalanceMinor, 1L)
    }
    private fun read(accounts: List<FinanceAccountSnapshot>, open: Map<FinanceAccountId, W.Opening> = openings(accounts),
                     entries: List<FinanceEntrySnapshot> = emptyList(), live: () -> Boolean = { true }) =
        productFinanceInventory(stamp, zone, FinanceSnapshot(accounts, stamp.revision, entries),
            catalog(accounts), open, live)

    @Test fun completeSameCurrencyAndSeparateUsd() {
        val result = checkNotNull(read(listOf(a,b,c)))
        assertEquals(stamp.revision, result.revision)
        assertEquals(stamp.asOfMillis, result.asOfMillis)
        assertEquals(listOf("ARS","USD"), result.currencies.map { it.code })
        assertEquals(listOf(300L,300L), result.currencies.map { it.totalMinor })
        assertEquals(listOf(100L,200L), result.currencies.first().rows.map { it.minor })
        assertTrue(result.currencies.all { it.canDistribute })
    }
    @Test fun confirmedEmptyAndDeniedAreDifferent() {
        assertTrue(checkNotNull(read(emptyList())).currencies.isEmpty())
        assertNull(read(listOf(a), live = { false }))
    }
    @Test fun missingOrFutureOpeningPreventsFalseTotal() {
        for (opening in listOf(emptyMap(), mapOf(b.accountId to W.Opening(200L, stamp.asOfMillis + 1)))) {
            val group = checkNotNull(read(listOf(a,b), openings(listOf(a)) + opening)).currencies.single()
            assertNull(group.totalMinor)
            assertFalse(group.canDistribute)
            assertEquals(listOf(100L,null), group.rows.map { it.minor })
        }
    }
    @Test fun overflowZeroAndNegativeNeverBecomeDonut() {
        val overflow = checkNotNull(read(listOf(acct("large","ARS",Long.MAX_VALUE), b))).currencies.single()
        assertNull(overflow.totalMinor)
        assertFalse(overflow.canDistribute)
        val zero = checkNotNull(read(listOf(acct("zero","ARS",0)))).currencies.single()
        assertEquals(0L, zero.totalMinor)
        assertFalse(zero.canDistribute)
        val expense = FinanceEntrySnapshot(FinanceEntryId.of("expense"), a.accountId, 150L, FinanceEntryKind.EXPENSE,
            a.currency, FinanceEntryConcept.of("local"), FinanceEntryCategory.of("dev"), 2L, 2L)
        val negative = checkNotNull(read(listOf(a,b), entries = listOf(expense))).currencies.single()
        assertEquals(150L, negative.totalMinor)
        assertEquals(-50L, negative.rows.first().minor)
        assertFalse(negative.canDistribute)
    }
    @Test fun catalogRevisionAndBoundsFailClosed() {
        val ledger = FinanceSnapshot(listOf(a), stamp.revision, emptyList())
        assertThrows(IllegalArgumentException::class.java) {
            productFinanceInventory(stamp, zone, ledger, catalog(listOf(b)), openings(listOf(a))) { true }
        }
        assertThrows(IllegalArgumentException::class.java) {
            productFinanceInventory(stamp, zone, ledger.copy(revision = 4), catalog(listOf(a)), openings(listOf(a))) { true }
        }
        assertThrows(IllegalArgumentException::class.java) {
            read((1..101).map { acct("x$it","ARS",1) })
        }
    }
    @Test fun revokedDuringProjectionDoesNotReturnPartialInventory() {
        var n = 0
        assertThrows(IllegalStateException::class.java) { read(listOf(a,b,c), live = { ++n < 3 }) }
    }
    @Test fun ordinaryStoreCannotUsePinnedRead() {
        val db = Files.createTempDirectory("m4b-denied").resolve("reality.db")
        try {
            RealityStore(db.toString()).use { reality ->
                val prior = reality.financePersistence.read()
                assertThrows(IllegalStateException::class.java) {
                    reality.snapshotPinnedSql16ProductFinanceInventoryDevOnly("p003a-product-finance-sql16",32,zone,
                        stamp.asOfMillis) { true }
                }
                assertEquals(prior, reality.financePersistence.read())
            }
        } finally { db.parent.toFile().deleteRecursively() }
    }
}
