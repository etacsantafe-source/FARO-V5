package ar.com.faro.v5.app

import android.app.Activity
import android.app.AlertDialog
import android.widget.*
import ar.com.faro.v5.kernel.contracts.*
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.runBlocking

/** Native DEV controls. Construction/render/resume never loads REMOVED or grants mutation. */
internal class FaroV5V2CoreDevBookmarkFolderControls(
    private val activity: Activity,
    private val reader: FaroV5BookmarkReadHostBinding,
    private val executor: Executor,
    private val foreground: () -> Boolean,
    private val onOpenSource: (FaroV5BookmarkHostPage, FaroV5BookmarkHostItem) -> Unit = { _, _ -> },
    private val inlineConfirmation: Boolean = false,
    private val actions: () -> FaroV5BookmarkFolderActionBinding?,
) : AutoCloseable {
    private val productStyle = if (inlineConfirmation) ar.com.faro.v5.surface.FaroV5ProductNativeStyle(activity) else null
    val view = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val rows = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    private val status = TextView(activity).apply {
        productStyle?.let { style ->
            setTextColor(style.ink); textSize = 15f
            setPadding(0, style.dp(4), 0, style.dp(6))
        }
    }
    private val sequence = AtomicLong(0)
    @Volatile private var sourceRequest: Pair<Long, FaroV5BookmarkHostPage>? = null
    private val inlinePanel = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
    @Volatile private var inlineActive = false
    private var inlineCancel: (() -> Unit)? = null
    private var dialog: AlertDialog? = null
    @Volatile private var closed = false
    private fun live() = !closed && foreground()
    private fun button(parent: LinearLayout, label: String, inlineAction: Boolean = false, action: () -> Unit) {
        val control = Button(activity).apply {
            text = label
            productStyle?.let { style ->
                style.button(this, primaryAction = label == "Abrir fuente" || label == "Confirmar",
                    symbol = if (label == "Crear carpeta") "plus" else null)
            }
            setOnClickListener { if (live() && (!inlineActive || inlineAction)) action() }
        }
        val style = productStyle
        if (style == null) parent.addView(control)
        else parent.addView(control, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = style.dp(4)
        })
    }
    private fun textLabel(label: String, title: Boolean = false) = TextView(activity).apply {
        text = label
        productStyle?.let { style ->
            setTextColor(if (title) style.ink else style.muted)
            textSize = if (title) 16f else 14f
            if (title) typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            setPadding(0, style.dp(3), 0, style.dp(3))
        }
    }
    private fun card(parent: LinearLayout): LinearLayout {
        val style = productStyle ?: return parent
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = style.cardSurface()
            val p = style.dp(12); setPadding(p,p,p,p)
            parent.addView(this, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = style.dp(8)
            })
        }
    }
    private fun clearInline(cancel: Boolean) {
        val action = inlineCancel
        inlineCancel = null
        inlineActive = false
        inlinePanel.removeAllViews()
        if (cancel) action?.invoke()
    }
    init {
        view.addView(status)
        button(view, "Ver activos") { loadActive() }
        button(view, "Ver quitados") { loadRemoved() }
        button(view, "Crear carpeta") { askName("Crear carpeta") { name ->
            prepare(BookmarkMutation.FolderCreate(BookmarkFolder(BookmarkFolderId(UUID.randomUUID().toString()), name)))
        } }
        if (inlineConfirmation) view.addView(inlinePanel)
        view.addView(rows)
    }
    fun loadActive(cursor: BookmarkId? = null) {
        val ticket = sequence.incrementAndGet(); rows.removeAllViews(); status.text = "Cargando…"
        executor.execute {
            val page = runCatching { runBlocking { reader.readAuthorized(cursor) } }.getOrNull()
            activity.runOnUiThread {
                if (!live() || sequence.get() != ticket) return@runOnUiThread
                if (page == null || !reader.isPageCurrent(page)) { unavailable(); return@runOnUiThread }
                status.text = if (page.items.isEmpty()) "Vacío" else "Referencias activas"
                page.folders.forEach { folder ->
                    val group = card(rows)
                    group.addView(textLabel("Carpeta: ${folder.name}", title = true))
                    button(group, "Renombrar carpeta") { askName("Renombrar carpeta") { prepare(BookmarkMutation.FolderRename(folder.id, it)) } }
                    button(group, "Eliminar carpeta vacía") { prepare(BookmarkMutation.FolderDelete(folder.id)) }
                }
                page.items.forEachIndexed { index, item ->
                    val group = card(rows)
                    group.addView(textLabel("Referencia ${index + 1}", title = true))
                    if (productStyle != null) {
                        val folderName = page.folders.singleOrNull { it.id == item.folderId }?.name
                        val metadata = listOfNotNull(if (item.favorite) "Favorito" else null,
                            if (item.folderId == null) "Sin carpeta" else folderName?.let { "Carpeta: $it" })
                        if (metadata.isNotEmpty()) group.addView(textLabel(metadata.joinToString(" · ")))
                    }
                    val sourceClick = FaroV5BookmarkSourceClick(page, item) {
                        live() && !inlineActive && dialog?.isShowing != true && sequence.get() == ticket && reader.isPageCurrent(page)
                    }
                    button(group, "Abrir fuente") {
                        if (sourceClick.consume()) {
                            sourceRequest = sequence.incrementAndGet() to page
                            rows.removeAllViews(); status.text = "Verificando fuente…"
                            onOpenSource(page, item)
                        }
                    }
                    button(group, if (item.favorite) "Quitar favorito" else "Marcar favorito") { prepare(BookmarkMutation.FavoriteSet(item.id, !item.favorite), item) }
                    button(group, "Quitar referencia") { prepare(BookmarkMutation.LifecycleSet(item.id, BookmarkLifecycle.REMOVED), item) }
                    button(group, "Mover a raíz") { prepare(BookmarkMutation.FolderAssign(item.id, null), item) }
                    page.folders.forEach { folder -> button(group, "Mover a «${folder.name}»") { prepare(BookmarkMutation.FolderAssign(item.id, folder.id), item) } }
                }
                if (page.hasMore) button(rows, "Siguiente") { loadActive(page.items.lastOrNull()?.id) }
            }
        }
    }
    private fun loadRemoved(cursor: BookmarkId? = null) {
        val ticket = sequence.incrementAndGet(); rows.removeAllViews(); status.text = "Cargando…"
        executor.execute {
            val page = runCatching { runBlocking { reader.readRemovedAfterExplicitRequest(cursor) } }.getOrNull()
            activity.runOnUiThread {
                if (!live() || sequence.get() != ticket) return@runOnUiThread
                if (page == null || !reader.isRecoveryCurrent(page)) { unavailable(); return@runOnUiThread }
                status.text = if (page.items.isEmpty()) "Vacío" else "Referencias quitadas"
                page.items.forEachIndexed { index, item ->
                    val group = card(rows)
                    group.addView(textLabel("Referencia quitada ${index + 1}", title = true))
                    button(group, "Restaurar") { prepare(BookmarkMutation.LifecycleSet(item.id, BookmarkLifecycle.ACTIVE)) }
                }
                if (page.hasMore) button(rows, "Siguiente") { loadRemoved(page.items.lastOrNull()?.id) }
            }
        }
    }
    private fun askName(title: String, accept: (String) -> Unit) {
        val input = EditText(activity)
        if (inlineConfirmation) {
            clearInline(true)
            inlineActive = true
            inlinePanel.addView(textLabel(title, title = true))
            inlinePanel.addView(input.apply {
                hint = "Nombre de carpeta"; tag = "m4d-folder-name"
                productStyle?.let { style ->
                    setTextColor(style.ink); setHintTextColor(style.muted); background = style.shape(style.card)
                    val p = style.dp(10); setPadding(p,p,p,p)
                }
            })
            button(inlinePanel, "Revisar", inlineAction = true) {
                val name = input.text.toString()
                clearInline(false)
                if (live()) runCatching { BookmarkPolicy.requireFolderName(name); accept(name) }
                    .onFailure { status.text = "Nombre inválido (1–80 caracteres, sin espacios en los extremos)" }
            }
            button(inlinePanel, "Cancelar", inlineAction = true) { clearInline(true) }
            return
        }
        dialog?.dismiss()
        dialog = AlertDialog.Builder(activity).setTitle(title).setView(input)
            .setNegativeButton("Cancelar", null).setPositiveButton("Revisar") { _, _ ->
                if (live()) runCatching { BookmarkPolicy.requireFolderName(input.text.toString()); accept(input.text.toString()) }
                    .onFailure { status.text = "Nombre inválido (1–80 caracteres, sin espacios en los extremos)" }
            }.show()
    }
    private fun prepare(mutation: BookmarkMutation, item: FaroV5BookmarkHostItem? = null) {
        val ticket = sequence.incrementAndGet(); rows.removeAllViews(); status.text = "Cargando revisión…"
        executor.execute {
            val binding = if (live()) actions() else null
            val review = runCatching { runBlocking { binding?.prepare(mutation, item) } }.getOrNull()
            activity.runOnUiThread {
                if (!live() || sequence.get() != ticket) { binding?.close(); return@runOnUiThread }
                if (binding == null || review == null || !binding.isCurrent(review)) { unavailable(); return@runOnUiThread }
                if (inlineConfirmation) {
                    clearInline(true)
                    inlineActive = true
                    inlineCancel = { binding.cancel(review) }
                    inlinePanel.addView(textLabel(review.label, title = true))
                    button(inlinePanel, "Cancelar", inlineAction = true) {
                        clearInline(true); status.text = "Cancelado. Volvé a consultar."
                    }
                    button(inlinePanel, "Confirmar", inlineAction = true) {
                        clearInline(false)
                        if (!live()) { binding.cancel(review); return@button }
                        inlineActive = true
                        status.text = "Confirmando…"
                        executor.execute {
                            val result = runCatching { runBlocking { binding.confirm(review) } }.getOrDefault("Resultado pendiente de verificar")
                            activity.runOnUiThread {
                                if (live() && sequence.get() == ticket) {
                                    inlineActive = false
                                    status.text = if (result == "Guardados actualizado" && !binding.isSuccessCurrent())
                                        "Resultado pendiente de verificar" else result
                                }
                            }
                        }
                    }
                    return@runOnUiThread
                }
                dialog?.dismiss()
                dialog = AlertDialog.Builder(activity).setTitle("Confirmar Guardados").setMessage(review.label)
                    .setOnCancelListener { binding.cancel(review) }
                    .setNegativeButton("Cancelar") { _, _ -> binding.cancel(review); status.text = "Cancelado. Volvé a consultar." }
                    .setPositiveButton("Confirmar") { _, _ ->
                        if (!live()) { binding.cancel(review); return@setPositiveButton }
                        status.text = "Confirmando…"
                        executor.execute {
                            val result = runCatching { runBlocking { binding.confirm(review) } }.getOrDefault("Resultado pendiente de verificar")
                            activity.runOnUiThread {
                                if (live() && sequence.get() == ticket) status.text =
                                    if (result == "Guardados actualizado" && !binding.isSuccessCurrent()) "Resultado pendiente de verificar" else result
                            }
                        }
                    }.show()
            }
        }
    }
    fun isSourceRequestCurrent(page: FaroV5BookmarkHostPage): Boolean {
        val request = sourceRequest ?: return false
        return live() && !inlineActive && dialog?.isShowing != true && request.first == sequence.get() && request.second === page && reader.isPageCurrent(page)
    }
    private fun unavailable() { rows.removeAllViews(); status.text = "No disponible. Volvé a abrir Guardados." }
    override fun close() { closed = true; sequence.incrementAndGet(); clearInline(true); dialog?.dismiss(); dialog = null; rows.removeAllViews(); status.text = "No disponible" }
}

/** Object identity + one-shot consumption prevents forged rows and repeated button callbacks. */
internal class FaroV5BookmarkSourceClick(
    private val page: FaroV5BookmarkHostPage, private val item: FaroV5BookmarkHostItem,
    private val current: () -> Boolean,
) {
    private val consumed = java.util.concurrent.atomic.AtomicBoolean(false)
    fun consume(): Boolean = consumed.compareAndSet(false, true) && page.items.any { it === item } && current()
}
