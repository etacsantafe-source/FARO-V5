package ar.com.faro.v5.surface

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import ar.com.faro.v5.kernel.contracts.ConversationDraftEditorState
import ar.com.faro.v5.kernel.contracts.ConversationDraftPolicy
import ar.com.faro.v5.kernel.contracts.ConversationDraftSendCandidate

/**
 * A2 bounded text composer. This controlled component never persists a draft
 * or submits a message on its own. Only an actual Workspace owner can provide
 * editor state and the S2.A3 delivery owner can enable onSend.
 *
 * The parent must key editor state by ConversationId and recover it from the
 * canonical Workspace after recreation. A saved Compose Bundle is not storage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FaroV5TextComposer(
    editor: ConversationDraftEditorState,
    onTextChanged: (String) -> Unit,
    onSend: ((ConversationDraftSendCandidate) -> Unit)?,
    onSubmitEditor: ((ConversationDraftEditorState) -> Unit)? = null,
    onReviewConflict: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    saving: Boolean = false,
    onSaveDraft: ((ConversationDraftEditorState) -> Unit)? = null,
    expandedMaxHeight: Dp = 320.dp,
) {
    val candidate = ConversationDraftPolicy.sendCandidate(editor)
    val visual = LocalFaroV5ProductVisual.current
    val actionHeight = if (visual) Modifier.heightIn(min = 48.dp) else Modifier
    // Visual disclosure only. The displayed text and all save/send decisions
    // stay with the single controlled Workspace editor.
    var expanded by remember(editor.persisted.conversationId, editor.persisted.authorityToken) {
        mutableStateOf(false)
    }
    val editorHeight = expandedMaxHeight.coerceIn(56.dp, 320.dp)
    Column(
        modifier = modifier.fillMaxWidth()
            .then(if (visual) Modifier.padding(horizontal = 12.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(FaroV5Spacing.small),
    ) {
        OutlinedTextField(
            value = editor.text,
            onValueChange = { value ->
                if (value.length <= ConversationDraftPolicy.MAX_TEXT_CHARS) {
                    onTextChanged(value)
                }
            },
            modifier = Modifier.fillMaxWidth()
                .then(if (visual) Modifier.testTag("chat-d13-composer-editor")
                    .then(if (expanded) Modifier.heightIn(min = minOf(136.dp, editorHeight), max = editorHeight)
                        else Modifier) else Modifier),
            placeholder = { Text("Preguntale a FARO") },
            maxLines = if (visual && expanded) 12 else if (visual) 3 else 5,
            shape = if (visual) MaterialTheme.shapes.large else androidx.compose.material3.OutlinedTextFieldDefaults.shape,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
            enabled = !editor.conflict && !saving,
            isError = editor.conflict,
            supportingText = if (editor.conflict) {
                { Text("Este borrador cambió. Revisalo antes de continuar.") }
            } else null,
        )
        if (onSaveDraft != null && !visual) {
            val canSave = !saving && !editor.conflict && editor.hasUnsavedChanges && editor.text.isNotBlank()
            FaroV5TextAction(
                label = "Guardar borrador",
                enabled = canSave,
                onClick = { if (canSave) onSaveDraft(editor) },
            )
        }
        val actions: @Composable () -> Unit = {
            if (visual) {
                FaroV5TextAction(
                    label = if (expanded) "Reducir editor" else "Ampliar editor",
                    modifier = actionHeight.testTag(if (expanded) "chat-d13-reduce-editor" else "chat-d13-expand-editor"),
                    // Collapsing/expanding is not an authority gesture; keep enabled
                    // even while the editor is read-only after a conflict.
                    onClick = { expanded = !expanded },
                )
            }
            if (visual && (saving || editor.hasUnsavedChanges)) {
                Text(
                    text = if (saving) "Guardando…" else "Cambios sin guardar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (visual && onSaveDraft != null && editor.hasUnsavedChanges && !editor.conflict &&
                editor.text.isNotBlank() && !saving) {
                FaroV5TextAction(label = "Guardar borrador", modifier = actionHeight, onClick = { onSaveDraft(editor) })
            }
            if (editor.conflict && onReviewConflict != null) {
                FaroV5TextAction(
                    label = "Revisar borrador",
                    modifier = actionHeight,
                    onClick = onReviewConflict,
                )
            }
            if (!visual && (saving || editor.hasUnsavedChanges)) {
                Text(
                    text = if (saving) "Guardando…" else "Cambios sin guardar",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = FaroV5Spacing.small),
                )
            }
            if (onSubmitEditor != null) {
                FaroV5PrimaryAction(
                    label = "Enviar",
                    modifier = actionHeight,
                    enabled = !editor.conflict && editor.text.isNotBlank() && !saving,
                    onClick = {
                        if (!editor.conflict && editor.text.isNotBlank() && !saving) {
                            // Host must acknowledge the text at canonical Workspace
                            // before invoking the owner-only atomic send.
                            onSubmitEditor(editor)
                        }
                    },
                )
            } else if (onSend != null) {
                FaroV5PrimaryAction(
                    label = "Enviar",
                    modifier = actionHeight,
                    enabled = candidate != null && !saving,
                    onClick = {
                        val currentCandidate = ConversationDraftPolicy.sendCandidate(editor)
                        if (currentCandidate != null && !saving) onSend(currentCandidate)
                    },
                )
            }
        }
        if (visual) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                actions()
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() }
        }
    }
}
