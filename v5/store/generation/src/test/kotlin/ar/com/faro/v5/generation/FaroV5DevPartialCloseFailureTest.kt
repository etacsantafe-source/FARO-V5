package ar.com.faro.v5.generation

import ar.com.faro.v5.kernel.contracts.StoreCloseUnverified
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class FaroV5DevPartialCloseFailureTest {
    @Test fun rawPartialCloseFailureIsTypedWithoutReplacingInitialFailure() {
        val primary = IllegalStateException("opening failed")
        val rawClose = IllegalStateException("SQLite did not close")
        val closed = mutableListOf<String>()
        primary.suppressUnverifiedDevPartialClose(AutoCloseable {
            closed += "uncertain"
            throw rawClose
        })
        primary.suppressUnverifiedDevPartialClose(AutoCloseable { closed += "clean" })
        assertEquals(listOf("uncertain", "clean"), closed)
        assertEquals("opening failed", primary.message)
        val failure = assertInstanceOf(StoreCloseUnverified::class.java, primary.suppressed.single())
        assertSame(rawClose, failure.cause)
    }
}
