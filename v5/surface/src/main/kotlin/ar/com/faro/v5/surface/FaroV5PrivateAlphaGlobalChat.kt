package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.StateFlow
import ar.com.faro.v5.kernel.contracts.ConversationWorkspaceEntry
import ar.com.faro.v5.kernel.contracts.ConversationTimelineSnapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp

/** Only the authenticated Alpha Activity may provide this narrow G2 surface port. */
data class FaroV5AlphaChatState(
    val text: String = "",
    val saved: List<ConversationWorkspaceEntry> = emptyList(),
    val selected: String? = null,
    val timeline: ConversationTimelineSnapshot? = null,
    val busy: Boolean = false,
    val voiceAvailable: Boolean = false,
    val recording: Boolean = false,
    val dirty: Boolean = false,
    val status: String = "Chat · configurá IA Free en Ajustes",
    val sendAvailable:Boolean=false,
    val proposal:String?=null,
    val review:String?=null,
    val reviewState:String?=null,
)
interface FaroV5AlphaChatPort {
    val state: StateFlow<FaroV5AlphaChatState>
    fun edit(text: String)
    fun refresh()
    fun save()
    fun open(id: String)
    fun newTemporary()
    fun discard()
    fun toggleVoice()
    fun cancelVoice()
    fun send()
    fun prepareProposal()
    fun dismissProposal()
    fun financeGesture(gesture:String)
}
internal val LocalFaroV5AlphaChatPort = staticCompositionLocalOf<FaroV5AlphaChatPort?> { null }

// G1 layout reused with one G2 port; no assistant dispatch.
@Composable
internal fun FaroV5PrivateAlphaGlobalChat(
    expanded: Boolean,
    hidden: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    canReturn: Boolean,
    onExpand: () -> Unit,
    onReduce: () -> Unit,
    onHide: () -> Unit,
    onShow: () -> Unit,
    chatState: FaroV5AlphaChatState? = null,
    onVoice: () -> Unit = {},
    onSend: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.End) {
        if (hidden && !expanded) {
            FilledTonalButton(onClick = onShow,
                modifier = Modifier.heightIn(min = 48.dp).testTag("alpha-g1-launcher")) {
                Icon(ProductChatIcon, contentDescription = null)
                Spacer(Modifier.width(6.dp)); Text("FARO")
            }
        } else Surface(
            modifier = Modifier.fillMaxWidth().testTag("alpha-g1-composer"),
            shape = MaterialTheme.shapes.extraLarge,
            color = colors.surfaceContainerHigh,
            tonalElevation = 3.dp,
            shadowElevation = 4.dp,
        ) {
            val narrow = LocalConfiguration.current.screenWidthDp < 350 ||
                LocalDensity.current.fontScale >= 1.5f
            val actions: @Composable RowScope.() -> Unit = {
                if (!expanded || canReturn) {
                    IconButton(
                        onClick = if (expanded) onReduce else onExpand,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag(if (expanded) "alpha-g1-reduce" else "alpha-g1-expand"),
                    ) {
                        Icon(if (expanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                            contentDescription = if (expanded) "Volver al módulo anterior" else "Abrir chat activo")
                    }
                }
                IconButton(
                    onClick = onVoice, enabled = chatState?.let { !it.busy && (it.voiceAvailable || it.recording) } == true,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("alpha-g1-mic").semantics { stateDescription = when { chatState?.recording == true -> "Cancelar dictado"; chatState?.voiceAvailable == true -> "Dictado local"; else -> "Dictado local no disponible" } },
                ) { Icon(if (chatState?.recording == true) Icons.Default.Close else AlphaG1MicIcon, contentDescription = if (chatState?.recording == true) "Cancelar dictado" else "Micrófono") }
                IconButton(
                    onClick = onSend, enabled = chatState?.let { it.sendAvailable && !it.busy && !it.recording &&
                        it.text.isNotBlank() && it.review==null && it.proposal==null } == true,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("alpha-g1-send").semantics { stateDescription = if(chatState?.sendAvailable==true) "Enviar a Groq" else "Configurá Groq Free en Ajustes" },
                ) { Icon(Icons.Default.Send, contentDescription = "Enviar") }
                if (!expanded) {
                    IconButton(onClick = onHide,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("alpha-g1-close")) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar barra FARO")
                    }
                }
            }
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(chatState?.let { if (it.recording) "Escuchando en el dispositivo…" else it.status } ?: "Chat y dictado aún no disponibles", color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, maxLines=2,
                    modifier = Modifier.testTag("alpha-g1-availability"))
                val editor: @Composable (Modifier) -> Unit = { mod ->
                    OutlinedTextField(
                        value = draft, onValueChange = onDraftChange, enabled = chatState?.let { !it.busy && !it.recording } ?: true,
                        modifier = mod.testTag("alpha-g1-draft"),
                        placeholder = { Text("Escribile a FARO…", maxLines = 1) },
                        minLines = 1, maxLines = if (expanded) 4 else 2,
                        shape = MaterialTheme.shapes.large,
                    )
                }
                if (narrow) {
                    editor(Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically, content = actions)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        editor(Modifier.weight(1f))
                        actions()
                    }
                }
            }
        }
    }
}

@Composable
internal fun FaroV5PrivateAlphaChatUnavailable() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tu espacio para conversar con FARO", style = MaterialTheme.typography.headlineSmall)
        Text("Todavía no hay una conversación conectada. El texto de la barra es temporal y no se envía.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("alpha-g1-chat-unbound"))
    }
}

@Composable
internal fun FaroV5PrivateAlphaChatContent(state: FaroV5AlphaChatState, port: FaroV5AlphaChatPort) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)
        .testTag("alpha-g2-chat"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Tu espacio para conversar con FARO", style = MaterialTheme.typography.headlineSmall)
        Text(if (state.selected == null) "Consulta temporal · no se guarda sola"
            else "Conversación guardada · borrador local", style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("alpha-g2-mode"))
        Text(if(state.sendAvailable) "Groq Free autorizado por vos. Enviar comparte el texto con Groq; Finanzas se consulta localmente."
            else "Configurá Groq Free en Ajustes. Podés editar y guardar sin enviar.")
        Text(state.status, modifier=Modifier.testTag("alpha-g2-status"), color=MaterialTheme.colorScheme.onSurfaceVariant)
        val enabled = !state.busy && !state.recording
        Button(onClick=port::save, enabled=enabled && state.review==null && state.proposal==null && ((state.text.isNotBlank() && state.dirty) ||
            (state.selected==null && state.timeline?.messages?.isNotEmpty()==true)),
            modifier=Modifier.fillMaxWidth().testTag("alpha-g2-save")) { Text("Guardar conversación") }
        OutlinedButton(onClick=port::discard, enabled=enabled && state.dirty,
            modifier=Modifier.fillMaxWidth().testTag("alpha-g2-discard")) { Text("Descartar cambios sin guardar") }
        OutlinedButton(onClick=port::newTemporary, enabled=enabled && !state.dirty,
            modifier=Modifier.fillMaxWidth().testTag("alpha-g2-new")) { Text("Nueva consulta temporal") }
        state.proposal?.let { summary ->
            Text(summary,modifier=Modifier.testTag("alpha-g3-proposal"))
            Button(onClick=port::prepareProposal,enabled=enabled,modifier=Modifier.testTag("alpha-g3-prepare")) { Text("Preparar revisión") }
            OutlinedButton(onClick=port::dismissProposal,enabled=enabled) { Text("Descartar propuesta") }
        }
        state.review?.let { preview ->
            Text(preview,modifier=Modifier.testTag("alpha-g3-review"))
            Button(onClick={port.financeGesture("confirm")},enabled=enabled && state.reviewState=="PENDING",modifier=Modifier.testTag("alpha-g3-confirm")) { Text("Confirmar registro") }
            OutlinedButton(onClick={port.financeGesture("recover")},enabled=enabled,modifier=Modifier.testTag("alpha-g3-recover")) { Text("Recuperar original") }
            OutlinedButton(onClick={port.financeGesture("discard")},enabled=enabled && state.reviewState in setOf("PENDING","APPROVED"),modifier=Modifier.testTag("alpha-g3-discard-review")) { Text("Descartar revisión") }
        }
        Text("Conversaciones guardadas", style=MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick=port::refresh, enabled=enabled,
            modifier=Modifier.fillMaxWidth().testTag("alpha-g2-refresh")) { Text("Consultar chats guardados") }
        state.saved.forEach { entry ->
            TextButton(onClick={port.open(entry.id.value)}, enabled=enabled && !state.dirty,
                modifier=Modifier.fillMaxWidth().testTag("alpha-g2-open-"+entry.id.value)) {
                Text(entry.title+" · "+entry.lastActivityEpochMillis.let { java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) })
            }
        }
        state.timeline?.messages?.forEach { message ->
            Text(message.text, modifier = Modifier.testTag("alpha-g2-message-"+message.id.value))
        }
    }
}

private val AlphaG1MicIcon = ImageVector.Builder("Micrófono", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 3f); curveTo(10.3f, 3f, 9f, 4.3f, 9f, 6f)
        lineTo(9f, 12f); curveTo(9f, 13.7f, 10.3f, 15f, 12f, 15f)
        curveTo(13.7f, 15f, 15f, 13.7f, 15f, 12f)
        lineTo(15f, 6f); curveTo(15f, 4.3f, 13.7f, 3f, 12f, 3f); close()
    }
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 11f); lineTo(7f, 11f); lineTo(7f, 12f)
        curveTo(7f, 14.8f, 9.2f, 17f, 12f, 17f)
        curveTo(14.8f, 17f, 17f, 14.8f, 17f, 12f)
        lineTo(17f, 11f); lineTo(19f, 11f); lineTo(19f, 12f)
        curveTo(19f, 15.5f, 16.4f, 18.4f, 13f, 18.9f)
        lineTo(13f, 21f); lineTo(11f, 21f); lineTo(11f, 18.9f)
        curveTo(7.6f, 18.4f, 5f, 15.5f, 5f, 12f); close()
    }
}.build()
