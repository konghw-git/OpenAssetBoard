package com.assetboard.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay

/** A recovery decision may depend on the part of the draft that did not fit in the card. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RecoveryDraftPreview(id: String, text: String, color: Color = Color.Unspecified) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val context = LocalContext.current
    var truncated by remember(id, text) { mutableStateOf(false) }
    var reading by rememberSaveable(id) { mutableStateOf(false) }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 4.dp, end = 10.dp),
        onTextLayout = { truncated = it.hasVisualOverflow },
    )
    val readSource = remember { MutableInteractionSource() }
    AnimatedVisibility(
        visible = truncated,
        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
    ) {
        TextButton(
            onClick = { reading = true },
            interactionSource = readSource,
            modifier = Modifier.heightIn(min = 48.dp).pressScale(readSource, 0.96f),
        ) {
            Text("查看全文", fontWeight = FontWeight.Medium)
        }
    }
    if (reading) {
        var copied by remember { mutableStateOf(false) }
        LaunchedEffect(copied) {
            if (copied) {
                delay(1800)
                copied = false
            }
        }
        val charCount = remember(text) { text.count { !it.isWhitespace() } }
        GlassSheet(onDismissRequest = { reading = false }, accent = cs.secondary) {
            val dismiss = rememberSheetDismiss { reading = false }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 16.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeader(
                    title = "草稿全文",
                    icon = Icons.Outlined.Description,
                    accent = cs.secondary,
                    closeDescription = "关闭草稿全文",
                    onClose = dismiss,
                    trailing = {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(cs.secondary.copy(alpha = if (dark) 0.20f else 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                "$charCount 字",
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.secondary,
                            )
                        }
                    },
                )
                SheetGroupCard(contentPadding = PaddingValues(16.dp)) {
                    SelectionContainer {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp)
                                .verticalScrollWithIndicator(rememberScrollState()),
                        )
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val copySource = remember { MutableInteractionSource() }
                    val pillShape = RoundedCornerShape(50)
                    Row(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(copySource, 0.96f)
                            .clip(pillShape)
                            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                            .clickable(
                                interactionSource = copySource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                context.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("草稿", text))
                                copied = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (copied) Icons.Default.Check else Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = if (copied) cs.primary else cs.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (copied) "已复制" else "复制全文",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (copied) cs.primary else cs.onSurface,
                        )
                    }
                    val closeSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = dismiss,
                        shape = pillShape,
                        interactionSource = closeSource,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.secondary,
                            contentColor = cs.onSecondary,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(closeSource, 0.96f),
                    ) {
                        Text(
                            "关闭",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiscardRecoveryDraft(id: String, onDiscard: () -> Unit) {
    var confirming by rememberSaveable(id) { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    TextButton(
        onClick = { confirming = true },
        interactionSource = source,
        modifier = Modifier.heightIn(min = 48.dp).pressScale(source, 0.96f),
    ) {
        Text("丢弃", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
    }
    if (confirming) {
        ConfirmDialog(
            "丢弃这份草稿？",
            "丢弃后无法找回。",
            "丢弃",
            destructive = true,
            onConfirm = {
                confirming = false
                onDiscard()
            },
            onDismiss = { confirming = false },
        )
    }
}
