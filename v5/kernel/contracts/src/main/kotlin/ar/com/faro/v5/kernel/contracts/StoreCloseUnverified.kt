package ar.com.faro.v5.kernel.contracts

/** Retains the affected resource while the caller holds an uncertain close in quarantine. */
class StoreCloseUnverified(
    cause: Throwable,
    @Suppress("unused") private val retainedResource: AutoCloseable,
) : IllegalStateException("store close could not be verified", cause)

/** Keeps a failed initialization as the primary error while closing its partial resources. */
fun Throwable.suppressResourceClose(resource: AutoCloseable?) {
    try {
        resource?.close()
    } catch (cleanup: Throwable) {
        if (cleanup !== this) addSuppressed(cleanup)
    }
}
