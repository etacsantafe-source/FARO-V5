package ar.com.faro.v5.evidence

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import ar.com.faro.v5.kernel.contracts.MaterialWriteGate
import ar.com.faro.v5.kernel.contracts.SingleProcessMaterialWriteGate
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class EvidenceConstructorCleanupT2Test {
    @TempDir lateinit var directory: Path

    @Test fun webClosesAfterAdmissionRejectionAndCanReopen() {
        val file = directory.resolve("web.db").toString()
        val gate = SingleProcessMaterialWriteGate()
        val driver = TrackingDriver()
        gate.closeMaterialWriteAdmission()

        val failure = assertThrows(IllegalStateException::class.java) {
            WebEvidenceStore(file, driver, materialWriteGate = gate)
        }
        assertTrue(failure.message!!.contains("material writes are suspended"))
        assertTrue(failure.suppressed.isEmpty())
        assertEquals(1, driver.closeCalls)

        gate.openMaterialWriteAdmission()
        WebEvidenceStore(file, driver, materialWriteGate = gate).use {
            assertEquals(0L, it.recordCount())
        }
        assertEquals(2, driver.closeCalls)
    }

    @Test fun commercialClosesAfterAdmissionRejectionAndCanReopen() {
        val file = directory.resolve("commercial.db").toString()
        val gate = SingleProcessMaterialWriteGate()
        val driver = TrackingDriver()
        gate.closeMaterialWriteAdmission()

        val failure = assertThrows(IllegalStateException::class.java) {
            CommercialEvidenceStore(file, driver, materialWriteGate = gate)
        }
        assertTrue(failure.message!!.contains("material writes are suspended"))
        assertTrue(failure.suppressed.isEmpty())
        assertEquals(1, driver.closeCalls)

        gate.openMaterialWriteAdmission()
        CommercialEvidenceStore(file, driver, materialWriteGate = gate).use {
            assertEquals(0L, it.recordCount())
        }
        assertEquals(2, driver.closeCalls)
    }

    @Test fun commercialClosesAfterInvalidFlagsAndCanReopen() {
        val file = directory.resolve("commercial-flags.db").toString()
        val driver = TrackingDriver()
        val failure = assertThrows(IllegalArgumentException::class.java) {
            CommercialEvidenceStore(file, driver, stagedSemanticBackupV2 = true)
        }
        assertTrue(failure.message!!.contains("explicit staged Evidence2"))
        assertEquals(1, driver.closeCalls)

        CommercialEvidenceStore(file, driver).use { assertEquals(0L, it.recordCount()) }
        assertEquals(2, driver.closeCalls)
    }

    @Test fun webKeepsAdmissionFailureAndSuppressesCloseFailure() {
        assertAdmissionAndCloseFailures { driver, gate ->
            WebEvidenceStore(":memory:", driver, materialWriteGate = gate)
        }
    }

    @Test fun commercialKeepsAdmissionFailureAndSuppressesCloseFailure() {
        assertAdmissionAndCloseFailures { driver, gate ->
            CommercialEvidenceStore(":memory:", driver, materialWriteGate = gate)
        }
    }

    @Test fun bothCloseOnSchemaReadFailure() {
        val primary = IllegalStateException("schema read failed")
        val webDriver = TrackingDriver(schemaFailure = primary)
        val commercialDriver = TrackingDriver(schemaFailure = primary)

        assertSame(primary, assertThrows(IllegalStateException::class.java) {
            WebEvidenceStore(":memory:", webDriver)
        })
        assertSame(primary, assertThrows(IllegalStateException::class.java) {
            CommercialEvidenceStore(":memory:", commercialDriver)
        })
        assertEquals(1, webDriver.closeCalls)
        assertEquals(1, commercialDriver.closeCalls)
    }

    @Test fun bothPreserveOpenFailureWithoutClosing() {
        val primary = IllegalStateException("driver open failed")
        val driver = TrackingDriver(openFailure = primary)
        assertSame(primary, assertThrows(IllegalStateException::class.java) {
            WebEvidenceStore(":memory:", driver)
        })
        assertSame(primary, assertThrows(IllegalStateException::class.java) {
            CommercialEvidenceStore(":memory:", driver)
        })
        assertTrue(primary.suppressed.isEmpty())
        assertEquals(0, driver.closeCalls)
    }

    private fun assertAdmissionAndCloseFailures(open: (SQLiteDriver, MaterialWriteGate) -> AutoCloseable) {
        val primary = IllegalStateException("admission rejected")
        val cleanup = IllegalStateException("close failed")
        val gate = object : MaterialWriteGate {
            override fun <T> withMaterialWrite(block: () -> T): T = throw primary
            override fun <T> withQuiescedMaterialWrites(block: () -> T): T = block()
        }
        val driver = TrackingDriver(closeFailure = cleanup)

        assertSame(primary, assertThrows(IllegalStateException::class.java) { open(driver, gate) })
        assertEquals(listOf(cleanup), primary.suppressed.toList())
        assertEquals(1, driver.closeCalls)
    }

    private class TrackingDriver(
        private val openFailure: Throwable? = null,
        private val schemaFailure: Throwable? = null,
        private val closeFailure: Throwable? = null,
    ) : SQLiteDriver {
        private val bundled = BundledSQLiteDriver()
        var closeCalls = 0
            private set

        override fun open(fileName: String): SQLiteConnection {
            openFailure?.let { throw it }
            val delegate = bundled.open(fileName)
            return object : SQLiteConnection by delegate {
                override fun prepare(sql: String): SQLiteStatement {
                    if (sql == "PRAGMA user_version") schemaFailure?.let { throw it }
                    return delegate.prepare(sql)
                }

                override fun close() {
                    closeCalls++
                    delegate.close()
                    closeFailure?.let { throw it }
                }
            }
        }
    }
}
