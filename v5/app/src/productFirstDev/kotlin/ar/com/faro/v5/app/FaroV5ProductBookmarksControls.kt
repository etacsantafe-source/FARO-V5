package ar.com.faro.v5.app

import android.app.Activity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ar.com.faro.v5.surface.FaroV5BookmarkSourceTarget
import ar.com.faro.v5.surface.FaroV5ProductNativeStyle
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking

/** ProductFirst only. Mounting the destination is not a grant: the visible read
 * button admits the existing owner bindings, and each mutation requires review. */
internal class FaroV5ProductBookmarksControls(
    private val activity: Activity,
    private val session: FaroV5V2CoreDevAuthority.Session?,
    private val executor: Executor,
    private val foregroundGesture: () -> Boolean,
    private val hostLive: () -> Boolean,
    private val destinationCurrent: () -> Boolean,
    private val onSource: (FaroV5BookmarkSourceTarget, () -> Boolean) -> Unit,
) : ScrollView(activity) {
    private val visualOnly = session == null
    init {
        require(!visualOnly || (activity.packageName == "ar.com.faro.alpha.productbeta" &&
            activity.javaClass.name == "ar.com.faro.v5.app.FaroV5PrivateAlphaActivity" &&
            (activity.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) == 0))
    }
    private val style = FaroV5ProductNativeStyle(activity)
    private val sequence = AtomicLong(0)
    @Volatile private var attached = false
    @Volatile private var visible = false
    private var reader: FaroV5BookmarkReadHostBinding? = null
    private var controls: FaroV5V2CoreDevBookmarkFolderControls? = null
    private val contents = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val padding = style.dp(16)
        setPadding(padding,padding,padding,padding)
    }
    private val status = TextView(activity).apply {
        text = if (visualOnly) "Guardados todavía no está habilitado." else "No se consultaron Guardados."
        tag = "m4d-bookmarks-status"
        setTextColor(style.muted)
        textSize = 14f
        setPadding(0, style.dp(8), 0, style.dp(8))
        accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val query = Button(activity).apply {
        text = "Consultar Guardados"
        tag = "m4d-query"
        isAllCaps = false
        style.button(this, primaryAction = true)
        isEnabled = !visualOnly
        setOnClickListener { consult() }
    }
    private val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    init {
        tag = "m4d-bookmarks"
        isFillViewport = true
        background = style.pageSurface()
        addView(contents)
        contents.addView(TextView(activity).apply {
            text = "Guardados locales"; textSize = 22f; setTextColor(style.ink)
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        })
        contents.addView(TextView(activity).apply {
            text = "Referencias a mensajes. El contenido permanece en el Chat original."
            textSize = 14f; setTextColor(style.muted); setPadding(0, style.dp(4), 0, style.dp(10))
        })
        contents.addView(query, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        contents.addView(status)
        contents.addView(rows)
    }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        visible = isShown
    }
    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
        if (!isVisible) revoke()
    }
    override fun onDetachedFromWindow() {
        attached = false
        visible = false
        revoke()
        super.onDetachedFromWindow()
    }

    private fun live(ticket: Long): Boolean = attached && visible && hostLive() &&
        destinationCurrent() && sequence.get() == ticket

    fun revoke() {
        sequence.incrementAndGet()
        controls?.close()
        controls = null
        reader?.let { reader -> session?.revokeBookmarkReadingIfCurrent(reader) }
        reader = null
        rows.removeAllViews()
        status.text = if (visualOnly) "Guardados todavía no está habilitado." else "No se consultaron Guardados."
        query.isEnabled = !visualOnly
    }

    private fun consult() {
        val session = session ?: return
        if (!isShown || !foregroundGesture() || !hostLive() || !destinationCurrent()) return
        revoke()
        val ticket = sequence.incrementAndGet()
        if (!live(ticket)) return
        query.isEnabled = false
        status.text = "Consultando referencias autorizadas…"
        val current = { live(ticket) }
        executor.execute {
            val admitted = runCatching {
                if (current()) session.openBookmarksAfterTrustedForegroundRequest(activity.application, current) else null
            }.getOrNull()
            activity.runOnUiThread {
                if (!current()) {
                    admitted?.let(session::revokeBookmarkReadingIfCurrent)
                    return@runOnUiThread
                }
                query.isEnabled = true
                if (admitted == null) {
                    status.text = "Guardados no disponible. Volvé a consultar."
                    return@runOnUiThread
                }
                reader = admitted
                lateinit var mounted: FaroV5V2CoreDevBookmarkFolderControls
                mounted = FaroV5V2CoreDevBookmarkFolderControls(
                    activity, admitted, executor, current,
                    onOpenSource = { page, item ->
                        val sourceCurrent = { current() && mounted.isSourceRequestCurrent(page) }
                        executor.execute {
                            val nav = if (sourceCurrent())
                                session.bookmarkSourceAfterTrustedForegroundRequest(activity.application, admitted, sourceCurrent) else null
                            val target = runCatching { runBlocking { nav?.open(page,item) } }.getOrNull()
                                ?.takeIf { nav?.isCurrent(it) == true }
                            activity.runOnUiThread {
                                if (!sourceCurrent()) { nav?.close(); return@runOnUiThread }
                                val verified = {
                                    sourceCurrent() && target != null && nav?.isCurrent(target) == true &&
                                        session.isBookmarkReadCurrent(admitted,page,sourceCurrent)
                                }
                                if (target == null || !verified()) {
                                    status.text = "No disponible. Volvé a consultar Guardados."
                                    nav?.close()
                                } else onSource(target, verified)
                            }
                        }
                    },
                    inlineConfirmation = true,
                ) { session.openBookmarkFolderActionsAfterTrustedForegroundRequest(activity.application,current) }
                controls = mounted
                status.text = "Guardados autorizados para esta consulta."
                rows.addView(mounted.view)
                mounted.loadActive()
            }
        }
    }
}
