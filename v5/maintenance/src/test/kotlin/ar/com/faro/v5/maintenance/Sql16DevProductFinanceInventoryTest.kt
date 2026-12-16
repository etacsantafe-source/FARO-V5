package ar.com.faro.v5.maintenance

import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Path
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class Sql16DevProductFinanceInventoryTest {
    @TempDir lateinit var root: Path
    private fun ticket(epoch: String = "m4b-epoch", asOf: Long = 100L,
                       operation: String = Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_OPERATION) =
        Sql16DevProductFinanceInventoryTicket(MaintenanceOperationId(operation),
            ActiveGenerationPointer(32L, StorageGenerationId(Sql16DevSyntheticEnrollment.PRODUCT_FINANCE_GENERATION)),
            "a".repeat(64), "b".repeat(64), "c".repeat(64), epoch, asOf, asOf+30_000L)

    @Test fun identityMismatchPermanentlyRevokes() {
        val a = ticket()
        val b = ticket()
        assertFalse(a.admitted(b,100))
        assertFalse(a.begin(a,100))
    }
    @Test fun expiryAndClockRollbackNeverReopen() {
        val a = ticket()
        assertTrue(a.begin(a,100))
        assertTrue(a.admitted(a,30_099))
        assertFalse(a.admitted(a,30_100))
        assertFalse(a.admitted(a,100))
        val b = ticket()
        assertFalse(b.begin(b,99))
        assertFalse(b.begin(b,100))
    }
    @Test fun singleObservationNotReusable() {
        val a = ticket()
        assertTrue(a.begin(a,100))
        assertFalse(a.begin(a,101))
        assertFalse(a.admitted(a,101))
    }
    @Test fun explicitRevocationAndInvalidEpoch() {
        val a = ticket()
        a.reject()
        assertFalse(a.begin(a,100))
        assertThrows(IllegalArgumentException::class.java) { ticket(" ") }
    }
    @Test fun foreignRootCannotReturnInventoryEvenWithValidTicket() {
        FileSql16DevRootLeaseOwner.acquire(root,SingleProcessMaterialWriteGate()) { true }.use { owner ->
            val a = ticket()
            assertNull(owner.observePinnedProductFinanceInventoryDevOnly(a, ZoneId.of("UTC"), { a }) { 100L })
            assertFalse(a.begin(a,100))
        }
    }
}
