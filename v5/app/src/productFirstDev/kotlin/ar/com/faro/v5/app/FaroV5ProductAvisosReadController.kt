package ar.com.faro.v5.app

import android.app.Application
import ar.com.faro.v5.surface.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Dedicated foreground gesture. One serialized mount per epoch; a stale worker
 * cannot publish a page or release a newer authority. No work on entry/resume. */
internal class FaroV5ProductAvisosReadController(
    private val application: Application,
    private val session: FaroV5V2CoreDevAuthority.Session,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
) : FaroV5ProductExplicitAvisosReadPort, AutoCloseable {
    private val monitor = Any()
    private val mounts = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow<FaroV5ProductAvisosState>(FaroV5ProductAvisosState.Idle)
    override val productState: StateFlow<FaroV5ProductAvisosState> = state.asStateFlow()
    override val invalidations: Flow<Unit> = productState.map { Unit }
    private var epoch = 0L
    private var pageRevision = 0L
    private var worker: Job? = null
    private var closed = false

    private fun live(token: Long): Boolean = synchronized(monitor) {
        !closed && epoch == token && hostLive()
    }

    override fun requestRead() {
        synchronized(monitor) {
            worker?.cancel()
            epoch = Math.addExact(epoch, 1L)
            val token = epoch
            if (closed || !foregroundGesture() || !hostLive()) {
                state.value = FaroV5ProductAvisosState.Unavailable
                return
            }
            state.value = FaroV5ProductAvisosState.Reading
            worker = scope.launch { mount(token) }
        }
    }

    override fun revoke() {
        synchronized(monitor) {
            epoch = Math.addExact(epoch, 1L)
            state.value = FaroV5ProductAvisosState.Idle
            worker?.cancel()
            worker = null
        }
    }

    override fun close() {
        synchronized(monitor) {
            closed = true
            revoke()
            scope.cancel()
        }
    }

    private fun unavailable(token: Long) = synchronized(monitor) {
        if (!closed && epoch == token) {
            epoch = Math.addExact(epoch, 1L)
            state.value = FaroV5ProductAvisosState.Unavailable
            worker?.cancel()
            worker = null
        }
    }

    private suspend fun mount(token: Long) = mounts.withLock {
        if (!live(token)) return@withLock
        var opened = false
        try {
            val port = session.openProductAvisosAfterTrustedForegroundRequest(application) { live(token) }
            if (port == null) {
                unavailable(token)
                return@withLock
            }
            opened = true
            check(!port.supportsReviewedAttention)
            // The canonical port checks full pointer and grant before and after each read.
            // Periodic checks are validity-only; no grant or data read in the background.
            coroutineScope {
                launch {
                    while (isActive) {
                        delay(500)
                        if (!live(token) || !session.isProductAvisosReadingCurrent()) {
                            unavailable(token)
                            break
                        }
                    }
                }
                port.invalidations.onStart { emit(Unit) }.collectLatest {
                    synchronized(monitor) {
                        if (live(token)) state.value = FaroV5ProductAvisosState.Reading
                    }
                    if (!live(token)) return@collectLatest
                    val page = port.readNotices()
                    currentCoroutineContext().ensureActive()
                    if (page == null) {
                        unavailable(token)
                        return@collectLatest
                    }
                    synchronized(monitor) {
                        if (live(token)) {
                            pageRevision = Math.addExact(pageRevision, 1L)
                            state.value = FaroV5ProductAvisosState.Admitted(page, pageRevision)
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            unavailable(token)
        } finally {
            // Only a successful mount is ours. The mutex covers this close even
            // on cancellation, before a later gesture can mount another grant.
            if (opened) session.revokeAvisosReadingOnPause()
        }
    }

    // Product surface collects state only; legacy consumers cannot initiate a read.
    override suspend fun readNotices(): FaroV5AvisosPage? = null
}
