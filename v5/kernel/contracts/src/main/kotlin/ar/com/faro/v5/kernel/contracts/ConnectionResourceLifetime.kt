package ar.com.faro.v5.kernel.contracts

/**
 * Serializes resource creation and finalization against a connection's destructor.
 * The owner must keep raw handles private and route every dependent resource through [track].
 * Callbacks must not acquire host or owner locks.
 */
class ConnectionResourceLifetime(
    private val closeConnection: () -> Unit,
) : AutoCloseable {
    private val monitor = Any()
    private var liveResources = 0
    private var draining = false
    private var closing = false
    private var closed = false
    private var closeFailure: Throwable? = null

    class Resource<T : AutoCloseable> internal constructor(
        val value: T,
        private val release: () -> Unit,
    ) : AutoCloseable {
        override fun close() = release()
    }

    fun <T : AutoCloseable> track(open: () -> T): Resource<T> = synchronized(monitor) {
        check(!draining) { "connection resource admission has closed" }
        liveResources++
        val value = try {
            open()
        } catch (failure: Throwable) {
            liveResources--
            throw failure
        }
        var released = false
        Resource(value) {
            synchronized(monitor) {
                if (!released) {
                    released = true
                    try {
                        value.close()
                    } catch (failure: Throwable) {
                        draining = true
                        val primary = closeFailure
                        if (primary == null) closeFailure = failure
                        else if (primary !== failure) primary.addSuppressed(failure)
                        throw failure
                    } finally {
                        liveResources--
                    }
                }
            }
        }
    }

    override fun close() = synchronized(monitor) {
        if (closed) return@synchronized
        closeFailure?.let { throw IllegalStateException("connection close is unverified", it) }
        draining = true
        check(liveResources == 0) { "connection still has live resources: $liveResources" }
        check(!closing) { "connection close is already in progress" }
        closing = true
        try {
            closeConnection()
            closed = true
        } catch (failure: Throwable) {
            closeFailure = failure
            throw failure
        } finally {
            closing = false
        }
    }
}
