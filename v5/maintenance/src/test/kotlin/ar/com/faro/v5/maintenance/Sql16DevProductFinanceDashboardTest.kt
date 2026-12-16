package ar.com.faro.v5.maintenance

import ar.com.faro.v5.owner.finance.api.FinanceCurrencyCode
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Path
import java.time.ZoneOffset
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class Sql16DevProductFinanceDashboardTest {
    @TempDir lateinit var root: Path
    private val profile=Sql16DevSyntheticEnrollment
    private fun ticket(currency: String="ARS",epoch: String="d25-epoch",sequence: Long=32L) =
        Sql16DevProductFinanceDashboardTicket(MaintenanceOperationId(profile.PRODUCT_DASHBOARD_OPERATION),
            ActiveGenerationPointer(sequence,StorageGenerationId(profile.PRODUCT_DASHBOARD_GENERATION)),
            "a".repeat(64),"b".repeat(64),"c".repeat(64),epoch,FinanceCurrencyCode.of(currency),ZoneOffset.UTC,100L,30100L)

    @Test fun oneShotAndIdentityAndCutoffFailClosed() {
        val first=ticket()
        assertTrue(first.begin(first,100))
        assertTrue(first.admitted(first,30099))
        assertFalse(first.begin(first,101))
        assertFalse(first.admitted(first,101))
        val different=ticket()
        assertFalse(different.begin(ticket("USD"),100))
        assertFalse(different.admitted(different,100))
        val expired=ticket()
        assertFalse(expired.begin(expired,30100))
        assertFalse(expired.admitted(expired,100))
        val rollback=ticket()
        assertFalse(rollback.begin(rollback,99))
        assertFalse(rollback.admitted(rollback,100))
    }
    @Test fun unsupportedCurrencyAndMalformedEpochDenied() {
        assertThrows(IllegalArgumentException::class.java){ticket("EUR")}
        assertThrows(IllegalArgumentException::class.java){ticket(epoch=" ")}
    }
    @Test fun explicitRevocationAndForeignRoot() {
        val revoked=ticket()
        revoked.reject()
        assertFalse(revoked.begin(revoked,100))
        val foreign=ticket()
        FileSql16DevRootLeaseOwner.acquire(root,SingleProcessMaterialWriteGate()){true}.use { owner ->
            assertNull(owner.observePinnedProductFinanceDashboardDevOnly(foreign,{foreign}){100L})
            assertFalse(foreign.admitted(foreign,100))
        }
    }
}
