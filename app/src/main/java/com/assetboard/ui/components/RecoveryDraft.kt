package com.assetboard.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A recovery decision may depend on the part of the draft that did not fit in the card. */
@Composable
internal fun RecoveryDraftPreview(id: String, text: String, color: Color = Color.Unspecified) {
    var truncated by remember(id, text) { mutableStateOf(false) }
    var reading by rememberSaveable(id) { mutableStateOf(false) }
    Text(
        text, style = MaterialTheme.typography.bodyMedium, color = color, maxLines = 3,
        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp, end = 10.dp),
        onTextLayout = { truncated = it.hasVisualOverflow },
    )
    if (truncated) TextButton(onClick = { reading = true }) { Text("查看全文") }
    if (reading) {
        AlertDialog(
            onDismissRequest = { reading = false },
            title = { Text("草稿全文") },
            text = {
                SelectionContainer {
                    Text(text, modifier = Modifier.heightIn(max = 420.dp).verticalScrollWithIndicator(rememberScrollState()))
                }
            },
            confirmButton = { TextButton(onClick = { reading = false }) { Text("关闭") } },
        )
    }
}

@Composable
internal fun DiscardRecoveryDraft(id: String, onDiscard: () -> Unit) {
    var confirming by rememberSaveable(id) { mutableStateOf(false) }
    TextButton(onClick = { confirming = true }) { Text("丢弃") }
    if (confirming) {
        ConfirmDialog(
            "丢弃这份草稿？", "丢弃后无法找回。", "丢弃", destructive = true,
            onConfirm = { confirming = false; onDiscard() }, onDismiss = { confirming = false },
        )
    }
}
