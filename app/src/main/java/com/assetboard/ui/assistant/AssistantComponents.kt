package com.assetboard.ui.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.ai.AssistantMemoryItem
import com.assetboard.data.ai.AssistantMemoryStore
import com.assetboard.data.ai.RollbackEngine
import com.assetboard.data.ai.RollbackOutcome
import com.assetboard.data.ai.UndoCheckpoint
import com.assetboard.domain.AppClock
import com.assetboard.domain.AssistantActionProposal
import com.assetboard.domain.AssistantAutonomyMode
import com.assetboard.domain.AssistantContextPin
import com.assetboard.domain.AssistantExecutionReceipt
import com.assetboard.domain.AssistantGenerativeCard
import com.assetboard.domain.AssistantSource
import com.assetboard.domain.DiaryProposal
import com.assetboard.domain.ThinkingDisplayMode
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Curated `/` slash commands for one-tap multi-module Agent workflows. */
internal data class SlashWorkflow(
    val command: String,
    val label: String,
    val prompt: String,
    val icon: ImageVector,
    val requiresAssets: Boolean = false,
)

internal val SLASH_WORKFLOWS = listOf(
    SlashWorkflow("/盘点", "60秒盘点", "请列出我当前各活跃账户的最近余额和距今时间，准备帮我快速盘点更新。", Icons.Outlined.AccountBalanceWallet, requiresAssets = true),
    SlashWorkflow("/记账", "快速记账", "帮我记一笔：", Icons.AutoMirrored.Outlined.ReceiptLong, requiresAssets = true),
    SlashWorkflow("/周总结", "近 7 天回顾", "请并行汇总我最近 7 天的日记、习惯打卡、健康饮食、待办完成情况与支出变化，帮我总结这一周的亮点与下周安排。", Icons.Outlined.DateRange),
    SlashWorkflow("/整理待办", "整理待办", "请检查我所有未完成和逾期的待办，按截止日和重要程度帮我整理优先级并给出批量改期建议。", Icons.Outlined.TaskAlt),
    SlashWorkflow("/今日计划", "今日简报", "请结合我今天的待办、打卡和倒数日，给我一份清晰的今日行动计划。", Icons.Outlined.WbSunny),
    SlashWorkflow("/清空已完成", "回收站与清理", "请查看我已完成的旧待办或回收站内容，帮我确认哪些可以清理。", Icons.Outlined.CleaningServices),
)

private val ASSET_ACTION_KINDS = setOf(
    "record_bill", "update_bill", "delete_bill", "propose_bill", "manage_bill",
    "create_flow", "update_flow", "delete_flow", "manage_flow",
    "add_valuation", "stocktake", "delete_valuation", "delete_snapshot", "record_valuation_or_stocktake",
    "create_account", "update_account", "toggle_account", "delete_account",
    "create_group", "update_group", "delete_group", "manage_account_and_group",
    "set_goal", "set_net_worth_goal",
)

private val NOTE_PREVIEW_KINDS = setOf("create_note", "append_note", "patch_note", "replace_note")

private val ASSET_AMOUNT_FIELD_KEYS = setOf("金额", "原余额", "新余额", "期初金额", "当前金额", "目标金额", "手续费")

private val ISO_DATE_TOKEN = Regex("""\b\d{4}-\d{2}-\d{2}\b""")
private val CURRENCY_OR_AMOUNT_TOKEN = Regex(
    """[+-]?\s*(?:JP¥|HK\$|[¥￥$€£])\s*\d[\d,]*(?:\.\d+)?(?:\s*[万亿])?|[+-]?\d[\d,]*(?:\.\d+)?\s*(?:[万亿]?\s*[元块]|[万亿])|[+-]?\d{1,3}(?:,\d{3})+(?:\.\d+)?|[+-]?\d+\.\d+""",
)
private val FINANCE_PLAIN_AMOUNT = Regex("""(?<![-\d])\d{3,}(?![-\d])|[一二三四五六七八九十百千万两]+\s*[万亿块元]""")

internal fun isAssetRelatedKind(kind: String): Boolean =
    kind in ASSET_ACTION_KINDS ||
        kind.contains("bill") || kind.contains("flow") ||
        kind.contains("stocktake") || kind.contains("valuation") ||
        kind.contains("account") || kind.contains("goal")

internal fun isNotePreviewableAction(action: AssistantActionProposal): Boolean =
    action.kind in NOTE_PREVIEW_KINDS ||
        (action.diffAfter?.length ?: 0) > 120 ||
        (action.diffBefore?.length ?: 0) > 120 ||
        (action.diffAfter?.count { it == '\n' } ?: 0) >= 4 ||
        (action.diffBefore?.count { it == '\n' } ?: 0) >= 4

/** Masks financial numbers with `****` when `hideAmounts` is active, while keeping ISO dates intact. */
internal fun maskAssetFigures(text: String, aggressivePlainNumbers: Boolean = false): String {
    if (text.isBlank()) return text
    val dates = mutableListOf<String>()
    val protectedDates = ISO_DATE_TOKEN.replace(text) { m ->
        val idx = dates.size
        dates += m.value
        "\u0000DATE$idx\u0000"
    }
    var masked = CURRENCY_OR_AMOUNT_TOKEN.replace(protectedDates, "****")
    if (aggressivePlainNumbers) {
        masked = FINANCE_PLAIN_AMOUNT.replace(masked, "****")
    }
    dates.forEachIndexed { idx, d ->
        masked = masked.replace("\u0000DATE$idx\u0000", d)
    }
    return masked
}

// ============================================================ Generative UI Cards (Allowlisted Native Catalog)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GenerativeCardView(
    card: AssistantGenerativeCard,
    hidden: Boolean,
    enabled: Boolean = true,
    onSource: (AssistantSource) -> Unit,
    onToggleTodo: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val haptics = LocalHapticFeedback.current

    when (card.kind) {
        "asset_snapshot" -> {
            // Signature Aurora card matching the Assets tab hero aesthetic!
            val aurora = extra.aurora
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(0.5.dp, aurora.rim.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(aurora.wash)),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (hidden) "净资产 ****" else card.title,
                                style = MaterialTheme.typography.titleLarge.merge(NumberStyle).copy(fontWeight = FontWeight.Bold),
                                color = aurora.ink,
                            )
                            if (card.subtitle.isNotBlank()) {
                                Text(card.subtitle, style = MaterialTheme.typography.labelSmall, color = aurora.inkMuted)
                            }
                        }
                        card.source?.let { src ->
                            val viewSource = remember { MutableInteractionSource() }
                            TextButton(
                                onClick = { onSource(src) },
                                interactionSource = viewSource,
                                colors = ButtonDefaults.textButtonColors(contentColor = cs.primary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp).pressScale(viewSource, 0.95f),
                            ) {
                                Text("查看资产", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (card.metrics.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            card.metrics.forEach { m ->
                                Column {
                                    Text(m.label, style = MaterialTheme.typography.labelSmall, color = aurora.inkMuted)
                                    Text(
                                        if (hidden) "****" else m.value,
                                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle).copy(fontWeight = FontWeight.SemiBold),
                                        color = when (m.tone) {
                                            "gain" -> extra.onAuroraGain
                                            "loss" -> extra.onAuroraLoss
                                            else -> aurora.ink
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (card.items.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = aurora.ink.copy(alpha = 0.12f))
                        card.items.forEach { item ->
                            val rowSource = remember(item.id) { MutableInteractionSource() }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pressScale(rowSource, 0.985f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(
                                        interactionSource = rowSource,
                                        indication = LocalIndication.current,
                                    ) { onSource(AssistantSource("account", item.id, item.title)) }
                                    .padding(vertical = 5.dp, horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyMedium, color = aurora.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (item.subtitle.isNotBlank()) {
                                        Text(item.subtitle, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = aurora.inkMuted)
                                    }
                                }
                                Text(
                                    if (hidden) "****" else item.trailing,
                                    style = MaterialTheme.typography.bodyMedium.merge(NumberStyle).copy(fontWeight = FontWeight.Medium),
                                    color = if (item.tone == "loss") extra.onAuroraLoss else aurora.ink,
                                )
                            }
                        }
                    }
                }
            }
        }

        "todo_list" -> {
            // Interactive Todo Checklist Card: direct checkbox manipulation right inside chat!
            val pal = assistantPalette
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.replyCard,
                border = BorderStroke(0.75.dp, pal.replyBorder),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.TaskAlt, null, tint = pal.brandEmerald, modifier = Modifier.size(18.dp))
                        Column(Modifier.weight(1f)) {
                            Text(card.title, style = MaterialTheme.typography.titleSmall.merge(NumberStyle), color = pal.replyText)
                            if (card.subtitle.isNotBlank()) {
                                Text(card.subtitle, style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    card.items.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider(startIndent = 38.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.checked,
                                onCheckedChange = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleTodo(item.id)
                                },
                                enabled = enabled,
                                colors = CheckboxDefaults.colors(checkedColor = pal.brandEmerald),
                                modifier = Modifier.size(48.dp).semantics { contentDescription = "勾选待办：${item.title}" },
                            )
                            Spacer(Modifier.width(4.dp))
                            val itemSource = remember(item.id) { MutableInteractionSource() }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .pressScale(itemSource, 0.985f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(
                                        interactionSource = itemSource,
                                        indication = LocalIndication.current,
                                    ) { onSource(AssistantSource("todo", item.id, item.title)) }
                                    .padding(vertical = 2.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                                        ),
                                        color = if (item.checked) pal.actionMuted else pal.replyText,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (item.important) {
                                        Icon(Icons.Outlined.Star, null, tint = cs.secondary, modifier = Modifier.size(14.dp))
                                    }
                                }
                                if (item.subtitle.isNotBlank()) {
                                    Text(
                                        item.subtitle,
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = if (item.tone == "loss") cs.error else pal.actionMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        else -> {
            // Bill Summary or Life Pulse compact native card
            val pal = assistantPalette
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.replyCard,
                border = BorderStroke(0.75.dp, pal.replyBorder),
                shadowElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            if (card.kind == "bill_summary") Icons.AutoMirrored.Outlined.ReceiptLong else Icons.Outlined.FavoriteBorder,
                            null,
                            tint = pal.brandEmerald,
                            modifier = Modifier.size(18.dp),
                        )
                        val billMask = hidden && card.kind == "bill_summary"
                        val displayTitle = if (billMask) maskAssetFigures(card.title, aggressivePlainNumbers = true) else card.title
                        val displaySubtitle = if (billMask) maskAssetFigures(card.subtitle, aggressivePlainNumbers = true) else card.subtitle
                        Column(Modifier.weight(1f)) {
                            Text(displayTitle, style = MaterialTheme.typography.titleSmall.merge(NumberStyle), color = pal.replyText)
                            if (displaySubtitle.isNotBlank()) {
                                Text(displaySubtitle, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = pal.actionMuted)
                            }
                        }
                        card.source?.let { src ->
                            val openSource = remember { MutableInteractionSource() }
                            IconButton(
                                onClick = { onSource(src) },
                                interactionSource = openSource,
                                modifier = Modifier.size(48.dp).pressScale(openSource, 0.92f),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "打开详情", tint = pal.actionMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (card.metrics.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            card.metrics.forEach { m ->
                                Column {
                                    Text(m.label, style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
                                    Text(
                                        if (hidden && card.kind == "bill_summary") "****" else m.value,
                                        style = MaterialTheme.typography.titleSmall.merge(NumberStyle).copy(fontWeight = FontWeight.SemiBold),
                                        color = when (m.tone) {
                                            "gain" -> extra.gain
                                            "loss" -> extra.loss
                                            "accent" -> pal.brandEmerald
                                            else -> pal.replyText
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (card.items.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        RowDivider(startIndent = 0.dp)
                        card.items.forEachIndexed { idx, item ->
                            if (idx > 0) RowDivider(startIndent = 0.dp)
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodySmall, color = pal.replyText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (item.subtitle.isNotBlank()) {
                                        Text(item.subtitle, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = pal.actionMuted)
                                    }
                                }
                                Text(
                                    if (hidden && card.kind == "bill_summary") "****" else item.trailing,
                                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle).copy(fontWeight = FontWeight.Medium),
                                    color = when (item.tone) {
                                        "gain" -> extra.gain
                                        "loss" -> extra.loss
                                        else -> pal.replyText
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ Execution Receipt Group & Cards (Instant Undo / Redo)

@Composable
internal fun ExecutionReceiptGroup(
    receipts: List<AssistantExecutionReceipt>,
    proposalsById: Map<String, DiaryProposal>,
    turnId: String?,
    busy: Boolean,
    hidden: Boolean = false,
    onUndo: (String) -> Unit,
    onRedo: (String) -> Unit,
    onUndoTurn: (String) -> Unit,
    onSource: (AssistantSource) -> Unit,
    onPreviewDiary: (DiaryProposal) -> Unit,
) {
    if (receipts.isEmpty()) return
    if (receipts.size == 1) {
        val r = receipts.single()
        ExecutionReceiptCard(
            receipt = r,
            linkedDiary = r.proposalId?.let(proposalsById::get),
            busy = busy,
            hidden = hidden,
            onUndo = { onUndo(r.checkpointId) },
            onRedo = { onRedo(r.checkpointId) },
            onSource = onSource,
            onPreviewDiary = onPreviewDiary,
        )
        return
    }
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    val activeCount = receipts.count { !it.reverted }
    val revertedCount = receipts.size - activeCount
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (activeCount == 0) pal.replyCard.copy(alpha = 0.78f) else pal.pillActiveFill,
        border = BorderStroke(
            0.75.dp,
            if (activeCount == 0) pal.replyBorder else pal.pillActiveBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    if (activeCount == 0) Icons.Outlined.History else Icons.Outlined.CheckCircleOutline,
                    null,
                    tint = if (activeCount == 0) pal.actionMuted else pal.brandEmerald,
                    modifier = Modifier.size(18.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            activeCount == 0 -> "已全部撤回（${receipts.size} 项）"
                            revertedCount > 0 -> "已执行 ${receipts.size} 项 · 已撤回 $revertedCount 项"
                            else -> "已执行 ${receipts.size} 项修改"
                        },
                        style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                        color = if (activeCount == 0) pal.actionMuted else pal.replyText,
                    )
                    Text(
                        "每项均可单独撤回，或一键撤回整批修改",
                        style = MaterialTheme.typography.labelSmall,
                        color = pal.actionMuted,
                    )
                }
                if (activeCount >= 2 && !turnId.isNullOrBlank()) {
                    val undoAllSource = remember { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onUndoTurn(turnId)
                        },
                        enabled = !busy,
                        interactionSource = undoAllSource,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = pal.starterAssetBg,
                            contentColor = pal.starterAssetFg,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(undoAllSource, 0.94f),
                    ) {
                        Icon(Icons.Outlined.Undo, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("全部撤回", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            receipts.forEachIndexed { idx, receipt ->
                if (idx > 0) RowDivider(startIndent = 26.dp)
                val linkedDiary = receipt.proposalId?.let(proposalsById::get)
                val maskThis = hidden && (isAssetRelatedKind(receipt.kind) || receipt.sources.any { it.kind == "account" || it.kind == "assets" })
                val displaySummary = if (maskThis) maskAssetFigures(receipt.summary, aggressivePlainNumbers = true) else receipt.summary
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(if (receipt.reverted) pal.actionMuted.copy(alpha = 0.45f) else pal.brandEmerald),
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                receipt.title,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (receipt.reverted) pal.actionMuted else pal.replyText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            when {
                                receipt.reverted -> Text("已撤回", style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
                                receipt.kind == "write_diary" -> Text("已保存", style = MaterialTheme.typography.labelSmall, color = pal.brandEmerald)
                                else -> Text("已执行", style = MaterialTheme.typography.labelSmall, color = pal.brandEmerald)
                            }
                        }
                        Text(
                            displaySummary,
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = pal.actionMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (linkedDiary != null) {
                        val previewSource = remember(receipt.id) { MutableInteractionSource() }
                        IconButton(
                            onClick = { onPreviewDiary(linkedDiary) },
                            interactionSource = previewSource,
                            modifier = Modifier.size(48.dp).pressScale(previewSource, 0.92f),
                        ) {
                            Icon(Icons.Outlined.Article, "查看全文", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (!receipt.reverted && receipt.sources.isNotEmpty()) {
                        val openSource = remember(receipt.id) { MutableInteractionSource() }
                        IconButton(
                            onClick = { onSource(receipt.sources.first()) },
                            interactionSource = openSource,
                            modifier = Modifier.size(48.dp).pressScale(openSource, 0.92f),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, "打开记录", tint = pal.brandEmerald, modifier = Modifier.size(16.dp))
                        }
                    }
                    val actionSource = remember(receipt.id) { MutableInteractionSource() }
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (receipt.reverted) onRedo(receipt.checkpointId) else onUndo(receipt.checkpointId)
                        },
                        enabled = !busy,
                        interactionSource = actionSource,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = pal.replyCard,
                            contentColor = pal.starterAssetFg,
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(actionSource, 0.94f)
                            .semantics {
                                contentDescription = if (receipt.reverted) "重做：$displaySummary" else "撤回：$displaySummary"
                            },
                    ) {
                        Text(if (receipt.reverted) "重做" else "撤回", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExecutionReceiptCard(
    receipt: AssistantExecutionReceipt,
    linkedDiary: DiaryProposal? = null,
    busy: Boolean,
    hidden: Boolean = false,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSource: (AssistantSource) -> Unit,
    onPreviewDiary: ((DiaryProposal) -> Unit)? = null,
) {
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    val maskThis = hidden && (isAssetRelatedKind(receipt.kind) || receipt.sources.any { it.kind == "account" || it.kind == "assets" })
    val displaySummary = if (maskThis) maskAssetFigures(receipt.summary, aggressivePlainNumbers = true) else receipt.summary
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (receipt.reverted) pal.replyCard.copy(alpha = 0.72f) else pal.pillActiveFill,
        border = BorderStroke(
            0.75.dp,
            if (receipt.reverted) pal.replyBorder else pal.pillActiveBorder,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                if (receipt.reverted) Icons.Outlined.History else Icons.Outlined.CheckCircleOutline,
                null,
                tint = if (receipt.reverted) pal.actionMuted else pal.brandEmerald,
                modifier = Modifier.size(18.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        receipt.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (receipt.reverted) pal.actionMuted else pal.replyText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    when {
                        receipt.reverted -> Text("已撤回", style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
                        receipt.kind == "write_diary" -> Text("已保存", style = MaterialTheme.typography.labelSmall, color = pal.brandEmerald)
                        else -> Text("已执行", style = MaterialTheme.typography.labelSmall, color = pal.brandEmerald)
                    }
                }
                Text(
                    displaySummary,
                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                    color = pal.actionMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (linkedDiary != null && onPreviewDiary != null) {
                val previewSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { onPreviewDiary(linkedDiary) },
                    interactionSource = previewSource,
                    modifier = Modifier.size(48.dp).pressScale(previewSource, 0.92f),
                ) {
                    Icon(Icons.Outlined.Article, "查看全文", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
                }
            }
            if (!receipt.reverted && receipt.sources.isNotEmpty()) {
                val openSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = { onSource(receipt.sources.first()) },
                    interactionSource = openSource,
                    modifier = Modifier.size(48.dp).pressScale(openSource, 0.92f),
                ) {
                    Icon(Icons.Outlined.OpenInNew, "打开记录", tint = pal.brandEmerald, modifier = Modifier.size(16.dp))
                }
            }
            val actionSource = remember { MutableInteractionSource() }
            FilledTonalButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (receipt.reverted) onRedo() else onUndo()
                },
                enabled = !busy,
                interactionSource = actionSource,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = pal.starterAssetBg,
                    contentColor = pal.starterAssetFg,
                ),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(actionSource, 0.94f)
                    .semantics {
                        contentDescription = if (receipt.reverted) "重做：$displaySummary" else "撤回：$displaySummary"
                    },
            ) {
                Icon(
                    if (receipt.reverted) Icons.Outlined.Redo else Icons.Outlined.Undo,
                    null,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(if (receipt.reverted) "重做" else "撤回", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

// ============================================================ Conversation-Wide Pending Batch Confirm Banner

@Composable
internal fun PendingBatchBanner(
    pendingCount: Int,
    busy: Boolean,
    onConfirmAll: () -> Unit,
    onRejectAll: () -> Unit,
) {
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.pillActiveFill,
        border = BorderStroke(0.85.dp, pal.pillActiveBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.DoneAll, null, tint = pal.brandEmerald, modifier = Modifier.size(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    "有 $pendingCount 项待确认修改",
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = pal.replyText,
                    maxLines = 1,
                )
                Text(
                    "支持一键确认，改得不对可随时单条撤回",
                    style = MaterialTheme.typography.labelSmall,
                    color = pal.actionMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val confirmSource = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirmAll()
                },
                enabled = !busy,
                interactionSource = confirmSource,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 48.dp).pressScale(confirmSource, 0.95f),
            ) {
                Text("一键确认", style = MaterialTheme.typography.labelMedium)
            }
            val closeSource = remember { MutableInteractionSource() }
            IconButton(
                onClick = onRejectAll,
                enabled = !busy,
                interactionSource = closeSource,
                modifier = Modifier.size(48.dp).pressScale(closeSource, 0.92f),
            ) {
                Icon(Icons.Outlined.Close, "全部放弃待确认修改", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
            }
        }
    }
}

// ============================================================ Unified Risk-Tiered Single / Batch Approval Cards

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnifiedProposalApprovalGroup(
    diaries: List<DiaryProposal>,
    actions: List<AssistantActionProposal>,
    states: Map<String, String>,
    receiptProposalIds: Set<String>,
    applying: Set<String>,
    canApply: Boolean,
    hidden: Boolean = false,
    diaryEdits: Map<String, String> = emptyMap(),
    onConfirmDiary: (DiaryProposal) -> Unit,
    onRejectDiary: (DiaryProposal) -> Unit,
    onPreviewDiary: (DiaryProposal) -> Unit,
    onConfirmAction: (AssistantActionProposal) -> Unit,
    onRejectAction: (AssistantActionProposal) -> Unit,
    onPreviewAction: (AssistantActionProposal) -> Unit = {},
    onConfirmBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onRejectBatch: (List<DiaryProposal>, List<AssistantActionProposal>) -> Unit,
    onSource: (AssistantSource) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    val pendingDiaries = diaries.filter { (states[it.id] ?: "expired") == "pending" }
    val pendingActions = actions.filter { (states[it.id] ?: "expired") == "pending" }
    val pendingTotal = pendingDiaries.size + pendingActions.size

    // 1. Unified one-click batch card whenever 2+ pending diaries and/or actions exist in this turn.
    if (pendingTotal >= 2) {
        val allIds = remember(pendingDiaries, pendingActions) {
            (pendingDiaries.map { it.id } + pendingActions.map { it.id }).toSet()
        }
        var checkedIds by remember(allIds) { mutableStateOf(allIds) }
        var expandedDiffIds by remember(allIds) { mutableStateOf(emptySet<String>()) }
        val selectedDiaries = pendingDiaries.filter { it.id in checkedIds }
        val selectedActions = pendingActions.filter { it.id in checkedIds }
        val selectedCount = selectedDiaries.size + selectedActions.size
        val hasHighRisk = pendingActions.any { it.riskTier == "high" }
        val selectedHasHighRisk = selectedActions.any { it.riskTier == "high" }
        val anyBusy = !canApply || allIds.any { it in applying }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = pal.replyCard,
            border = BorderStroke(0.75.dp, if (hasHighRisk) cs.error.copy(alpha = 0.4f) else pal.replyBorder),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (hasHighRisk) Icons.Outlined.WarningAmber else Icons.Outlined.FactCheck,
                        null,
                        tint = if (hasHighRisk) cs.error else pal.brandEmerald,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        "待确认修改（$pendingTotal 项）",
                        style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                        color = pal.replyText,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasHighRisk) {
                        Surface(shape = RoundedCornerShape(50), color = cs.errorContainer) {
                            Text(
                                "含删除/高危",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                    val selectAllSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = { checkedIds = if (selectedCount == pendingTotal) emptySet() else allIds },
                        enabled = !anyBusy,
                        interactionSource = selectAllSource,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(selectAllSource, 0.95f),
                    ) {
                        Text(
                            if (selectedCount == pendingTotal) "取消全选" else "全选",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                var rowIdx = 0
                pendingDiaries.forEach { proposal ->
                    if (rowIdx++ > 0) RowDivider(startIndent = 38.dp)
                    val checked = proposal.id in checkedIds
                    val effectiveAfter = diaryEdits[proposal.id] ?: proposal.after
                    val diff = remember(proposal.before, effectiveAfter) { computeLineDiff(proposal.before, effectiveAfter) }
                    val added = diff.count { it.kind == '+' }
                    val removed = diff.count { it.kind == '-' }
                    val snippet = remember(effectiveAfter) {
                        effectiveAfter.trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(48)
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                checkedIds = if (isChecked) checkedIds + proposal.id else checkedIds - proposal.id
                            },
                            enabled = !anyBusy,
                            colors = CheckboxDefaults.colors(checkedColor = pal.brandEmerald),
                            modifier = Modifier.size(48.dp),
                        )
                        val bodySource = remember(proposal.id) { MutableInteractionSource() }
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                                .pressScale(bodySource, 0.985f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = bodySource,
                                    indication = LocalIndication.current,
                                ) { onPreviewDiary(proposal) }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.EditNote, null, tint = pal.brandEmerald, modifier = Modifier.size(15.dp))
                                Text("${proposal.date} · 日记修改", style = MaterialTheme.typography.labelLarge.merge(NumberStyle), color = pal.replyText)
                                if (added > 0 || removed > 0) {
                                    Text(
                                        buildString {
                                            if (added > 0) append("+$added")
                                            if (added > 0 && removed > 0) append(" ")
                                            if (removed > 0) append("-$removed")
                                        },
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = pal.brandEmerald,
                                    )
                                }
                            }
                            if (snippet.isNotBlank()) {
                                Text(snippet, style = MaterialTheme.typography.bodySmall, color = pal.actionMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        val previewBtnSource = remember(proposal.id) { MutableInteractionSource() }
                        TextButton(
                            onClick = { onPreviewDiary(proposal) },
                            interactionSource = previewBtnSource,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(previewBtnSource, 0.94f),
                        ) { Text("预览", style = MaterialTheme.typography.labelSmall) }
                        val rejectDiarySource = remember(proposal.id) { MutableInteractionSource() }
                        IconButton(
                            onClick = { onRejectDiary(proposal) },
                            enabled = !anyBusy,
                            interactionSource = rejectDiarySource,
                            modifier = Modifier.size(48.dp).pressScale(rejectDiarySource, 0.92f),
                        ) {
                            Icon(Icons.Outlined.Close, "放弃 ${proposal.date} 日记修改", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                pendingActions.forEach { action ->
                    if (rowIdx++ > 0) RowDivider(startIndent = 48.dp)
                    val checked = action.id in checkedIds
                    val maskThis = hidden && isAssetRelatedKind(action.kind)
                    val displaySummary = if (maskThis) maskAssetFigures(action.summary, aggressivePlainNumbers = true) else action.summary
                    val displayBefore = action.diffBefore?.let { if (maskThis) maskAssetFigures(it, aggressivePlainNumbers = true) else it }
                    val displayAfter = action.diffAfter?.let { if (maskThis) maskAssetFigures(it, aggressivePlainNumbers = true) else it }
                    val hasDiff = !displayBefore.isNullOrBlank() || !displayAfter.isNullOrBlank()
                    val canFullPreview = isNotePreviewableAction(action)
                    val diffExpanded = action.id in expandedDiffIds
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    checkedIds = if (isChecked) checkedIds + action.id else checkedIds - action.id
                                },
                                enabled = !anyBusy,
                                colors = CheckboxDefaults.colors(checkedColor = pal.brandEmerald),
                                modifier = Modifier.size(48.dp),
                            )
                            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(action.title, style = MaterialTheme.typography.labelLarge, color = pal.replyText)
                                    if (action.riskTier == "high") {
                                        Text("高危", style = MaterialTheme.typography.labelSmall, color = cs.error)
                                    }
                                }
                                Text(displaySummary, style = MaterialTheme.typography.bodySmall.merge(NumberStyle), color = pal.actionMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (canFullPreview) {
                                val previewActSource = remember(action.id) { MutableInteractionSource() }
                                TextButton(
                                    onClick = { onPreviewAction(action) },
                                    interactionSource = previewActSource,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).pressScale(previewActSource, 0.94f),
                                ) { Text("全文", style = MaterialTheme.typography.labelSmall) }
                            } else if (hasDiff) {
                                val diffBtnSource = remember(action.id) { MutableInteractionSource() }
                                TextButton(
                                    onClick = {
                                        expandedDiffIds = if (diffExpanded) expandedDiffIds - action.id else expandedDiffIds + action.id
                                    },
                                    interactionSource = diffBtnSource,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).pressScale(diffBtnSource, 0.94f),
                                ) { Text(if (diffExpanded) "收起" else "对比", style = MaterialTheme.typography.labelSmall) }
                            }
                            val rejectActSource = remember(action.id) { MutableInteractionSource() }
                            IconButton(
                                onClick = { onRejectAction(action) },
                                enabled = !anyBusy,
                                interactionSource = rejectActSource,
                                modifier = Modifier.size(48.dp).pressScale(rejectActSource, 0.92f),
                            ) {
                                Icon(Icons.Outlined.Close, "放弃此项", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                            }
                        }
                        AnimatedVisibility(
                            visible = hasDiff && diffExpanded,
                            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = pal.codeBg,
                                border = BorderStroke(0.5.dp, pal.replyBorder),
                                modifier = Modifier.fillMaxWidth().padding(start = 48.dp, bottom = 6.dp),
                            ) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (!displayBefore.isNullOrBlank()) {
                                        Text(
                                            "- $displayBefore",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.error,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(cs.error.copy(alpha = 0.08f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (!displayAfter.isNullOrBlank()) {
                                        Text(
                                            "+ $displayAfter",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = pal.brandEmerald,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(pal.brandEmerald.copy(alpha = 0.10f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val confirmBatchSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirmBatch(selectedDiaries, selectedActions)
                        },
                        enabled = !anyBusy && selectedCount > 0,
                        interactionSource = confirmBatchSource,
                        colors = if (selectedHasHighRisk) {
                            ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                        } else ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(confirmBatchSource, 0.96f),
                    ) {
                        Icon(Icons.Outlined.DoneAll, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (selectedCount == pendingTotal) "一键确认全部 ($pendingTotal)"
                            else "一键确认已选 ($selectedCount/$pendingTotal)",
                            style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        )
                    }
                    val rejectAllSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = { onRejectBatch(pendingDiaries, pendingActions) },
                        enabled = !anyBusy,
                        interactionSource = rejectAllSource,
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(rejectAllSource, 0.96f),
                    ) { Text("全部放弃") }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.History, null, tint = pal.actionMuted, modifier = Modifier.size(13.dp))
                    Text(
                        "每项均有独立撤回点，改得不对可单独或整批回退",
                        style = MaterialTheme.typography.labelSmall,
                        color = pal.actionMuted,
                    )
                }
            }
        }
    } else {
        // 2. Single pending proposal (diary or structured action).
        pendingActions.forEach { action ->
            RiskTieredProposalCard(
                action = action,
                status = "pending",
                busy = !canApply || action.id in applying,
                hidden = hidden,
                onConfirm = { onConfirmAction(action) },
                onReject = { onRejectAction(action) },
                onPreview = if (isNotePreviewableAction(action)) ({ onPreviewAction(action) }) else null,
            )
        }
        pendingDiaries.forEach { proposal ->
            DiaryProposalCard(
                proposal = proposal,
                editedAfter = diaryEdits[proposal.id],
                status = "pending",
                busy = !canApply || proposal.id in applying,
                onConfirm = { onConfirmDiary(proposal) },
                onReject = { onRejectDiary(proposal) },
                onPreview = { onPreviewDiary(proposal) },
                onOpenDiary = { onSource(AssistantSource("diary", proposal.date, proposal.date)) },
            )
        }
    }

    // 3. Non-pending items that are not already represented by a live ExecutionReceiptCard.
    actions.filter { (states[it.id] ?: "expired") != "pending" }.forEach { action ->
        val status = states[action.id] ?: "expired"
        if (status == "applied" && action.id in receiptProposalIds) return@forEach
        RiskTieredProposalCard(
            action = action,
            status = status,
            busy = !canApply || action.id in applying,
            hidden = hidden,
            onConfirm = { onConfirmAction(action) },
            onReject = { onRejectAction(action) },
            onPreview = if (isNotePreviewableAction(action)) ({ onPreviewAction(action) }) else null,
        )
    }
    diaries.filter { (states[it.id] ?: "expired") != "pending" }.forEach { proposal ->
        val status = states[proposal.id] ?: "expired"
        if (status == "applied" && proposal.id in receiptProposalIds) return@forEach
        DiaryProposalCard(
            proposal = proposal,
            editedAfter = diaryEdits[proposal.id],
            status = status,
            busy = !canApply || proposal.id in applying,
            onConfirm = { onConfirmDiary(proposal) },
            onReject = { onRejectDiary(proposal) },
            onPreview = { onPreviewDiary(proposal) },
            onOpenDiary = { onSource(AssistantSource("diary", proposal.date, proposal.date)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DiaryProposalCard(
    proposal: DiaryProposal,
    editedAfter: String? = null,
    status: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    onPreview: () -> Unit,
    onOpenDiary: () -> Unit,
) {
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    val effectiveAfter = editedAfter ?: proposal.after
    val diff = remember(proposal.before, effectiveAfter) { computeLineDiff(proposal.before, effectiveAfter) }
    val added = diff.count { it.kind == '+' }
    val removed = diff.count { it.kind == '-' }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.EditNote, null, tint = pal.brandEmerald, modifier = Modifier.size(18.dp))
                Text(
                    "${proposal.date} · 日记修改",
                    style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                    color = pal.replyText,
                    modifier = Modifier.weight(1f),
                )
                if (added > 0 || removed > 0) {
                    Text(
                        buildString {
                            if (added > 0) append("+$added 行")
                            if (added > 0 && removed > 0) append(" ")
                            if (removed > 0) append("-$removed 行")
                        },
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                        color = pal.brandEmerald,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                when (status) {
                    "applied" -> "已保存"
                    "rejected" -> "已放弃"
                    "pending" -> "等待你确认 · 尚未修改原文"
                    else -> "预览已过期，重新生成后可应用"
                },
                style = MaterialTheme.typography.bodySmall,
                color = pal.actionMuted,
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (status == "pending") {
                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirm()
                        },
                        enabled = !busy,
                        interactionSource = confirmSource,
                        colors = ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(confirmSource, 0.95f),
                    ) {
                        Icon(Icons.Outlined.DoneAll, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("一键确认", style = MaterialTheme.typography.labelMedium)
                    }
                }
                val previewSource = remember { MutableInteractionSource() }
                TextButton(
                    onClick = onPreview,
                    interactionSource = previewSource,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp).pressScale(previewSource, 0.95f),
                ) { Text("查看全文") }
                if (status == "pending") {
                    val rejectSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = onReject,
                        enabled = !busy,
                        interactionSource = rejectSource,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(rejectSource, 0.95f),
                    ) { Text("放弃修改") }
                }
                if (status == "applied") {
                    val openSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = onOpenDiary,
                        interactionSource = openSource,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(openSource, 0.95f),
                    ) { Text("打开日记") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RiskTieredProposalCard(
    action: AssistantActionProposal,
    status: String,
    busy: Boolean,
    hidden: Boolean = false,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    onPreview: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val isHighRisk = action.riskTier == "high"
    val maskThis = hidden && isAssetRelatedKind(action.kind)
    val displayBefore = action.diffBefore?.let { if (maskThis) maskAssetFigures(it, aggressivePlainNumbers = true) else it }
    val displayAfter = action.diffAfter?.let { if (maskThis) maskAssetFigures(it, aggressivePlainNumbers = true) else it }
    val icon = when {
        isHighRisk -> Icons.Outlined.DeleteOutline
        action.kind.contains("todo") -> Icons.Outlined.TaskAlt
        action.kind.contains("bill") || action.kind.contains("flow") || action.kind.contains("stocktake") -> Icons.AutoMirrored.Outlined.ReceiptLong
        action.kind.contains("note") -> Icons.Outlined.AutoStories
        else -> Icons.Outlined.AutoAwesome
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, if (isHighRisk) cs.error.copy(alpha = 0.4f) else pal.replyBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = if (isHighRisk) cs.error else pal.brandEmerald, modifier = Modifier.size(18.dp))
                Text(action.title, style = MaterialTheme.typography.titleSmall, color = pal.replyText, modifier = Modifier.weight(1f))
                if (isHighRisk && status == "pending") {
                    Surface(shape = RoundedCornerShape(50), color = cs.errorContainer) {
                        Text(
                            "需确认 · 可撤回",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else {
                    Text(
                        when (status) {
                            "applied" -> "已执行"
                            "rejected" -> "已放弃"
                            "pending" -> "待确认"
                            else -> "已过期"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == "applied") pal.brandEmerald else pal.actionMuted,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            action.fields.forEach { (k, v) ->
                if (v.isNotBlank()) {
                    val displayVal = if (!maskThis) v else if (k in ASSET_AMOUNT_FIELD_KEYS || (action.kind == "stocktake" && k != "盘点日期")) {
                        maskAssetFigures(v, aggressivePlainNumbers = true).let { if (it.any(Char::isDigit)) "****" else it }
                    } else {
                        maskAssetFigures(v, aggressivePlainNumbers = true)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = pal.actionMuted, modifier = Modifier.widthIn(min = 56.dp))
                        Text(displayVal, style = MaterialTheme.typography.bodySmall.merge(NumberStyle), color = pal.replyText, modifier = Modifier.weight(1f))
                    }
                }
            }
            // Inline Diff block for content edits (note patch/replace, bill update, valuation update)
            if (!displayBefore.isNullOrBlank() || !displayAfter.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pal.codeBg,
                    border = BorderStroke(0.5.dp, pal.replyBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!displayBefore.isNullOrBlank()) {
                            Text(
                                "- $displayBefore",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.error,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cs.error.copy(alpha = 0.08f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (!displayAfter.isNullOrBlank()) {
                            Text(
                                "+ $displayAfter",
                                style = MaterialTheme.typography.bodySmall,
                                color = pal.brandEmerald,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(pal.brandEmerald.copy(alpha = 0.10f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            if (status == "pending" || onPreview != null) {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (status == "pending") {
                        val confirmSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = onConfirm,
                            enabled = !busy,
                            interactionSource = confirmSource,
                            colors = if (isHighRisk) ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                            else ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(confirmSource, 0.95f),
                        ) { Text("确认执行") }
                    }
                    if (onPreview != null) {
                        val previewSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = onPreview,
                            interactionSource = previewSource,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(previewSource, 0.95f),
                        ) { Text("查看全文") }
                    }
                    if (status == "pending") {
                        val rejectSource = remember { MutableInteractionSource() }
                        TextButton(
                            onClick = onReject,
                            enabled = !busy,
                            interactionSource = rejectSource,
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(rejectSource, 0.95f),
                        ) { Text("放弃") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun NoteProposalPreviewSheet(
    action: AssistantActionProposal,
    status: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val clipboard = LocalClipboardManager.current
    val isHighRisk = action.riskTier == "high"
    val accent = if (isHighRisk) cs.error else pal.brandEmerald
    val pillShape = RoundedCornerShape(50)
    var copied by remember(action.id) { mutableStateOf(false) }
    val before = action.diffBefore.orEmpty()
    val after = action.diffAfter.orEmpty()
    val diff = remember(before, after) {
        if (before.isNotBlank() && after.isNotBlank() && action.kind != "append_note") computeLineDiff(before, after) else emptyList()
    }
    GlassSheet(onDismissRequest = onDismiss, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(
                title = "${action.title} · 全文预览",
                icon = Icons.Outlined.AutoStories,
                accent = accent,
                onClose = dismiss,
            )
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 460.dp)
                    .verticalScrollWithIndicator(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (diff.any { it.kind != ' ' }) {
                    Text("变更对比", color = cs.primary, style = MaterialTheme.typography.titleSmall)
                    SheetGroupCard(contentPadding = PaddingValues(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            diff.forEach { line ->
                                val bg = when (line.kind) {
                                    '+' -> cs.primary.copy(alpha = 0.12f)
                                    '-' -> cs.error.copy(alpha = 0.10f)
                                    else -> Color.Transparent
                                }
                                val fg = when (line.kind) {
                                    '+' -> cs.primary
                                    '-' -> cs.error
                                    else -> cs.onSurfaceVariant
                                }
                                Text(
                                    "${if (line.kind == ' ') "  " else "${line.kind} "}${line.text}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = fg,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(bg)
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
                if (after.isNotBlank()) {
                    Text(
                        if (action.kind == "append_note") "待追加内容" else "写入内容全文",
                        color = cs.primary,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                        AssistantMarkdown(after)
                    }
                }
                if (before.isNotBlank()) {
                    RowDivider(startIndent = 0.dp)
                    Text(
                        if (action.kind == "patch_note") "被替换的原片段" else "当前笔记原文",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                        SelectionContainer {
                            Text(before, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (after.isNotBlank()) {
                    val copySource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(after))
                            copied = true
                        },
                        interactionSource = copySource,
                        shape = pillShape,
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(copySource, 0.95f),
                    ) { Text(if (copied) "已复制全文" else "复制全文") }
                }
                if (status == "pending") {
                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            runAfterHide {
                                onConfirm()
                                onDismiss()
                            }
                        },
                        enabled = !busy,
                        interactionSource = confirmSource,
                        shape = pillShape,
                        colors = if (isHighRisk) {
                            ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                        } else {
                            ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText)
                        },
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(confirmSource, 0.96f),
                    ) {
                        Text("确认执行", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    val closeSource = remember { MutableInteractionSource() }
                    TextButton(
                        onClick = dismiss,
                        interactionSource = closeSource,
                        shape = pillShape,
                        modifier = Modifier.heightIn(min = 48.dp).pressScale(closeSource, 0.95f),
                    ) { Text("关闭预览") }
                }
            }
        }
    }
}

// ============================================================ Composer `/` Slash & `@` Context Suggestion Tray

@Composable
internal fun ComposerSuggestionTray(
    mode: String, // "slash" or "at"
    query: String,
    hidden: Boolean,
    pinCandidates: List<AssistantContextPin>,
    onPickSlash: (SlashWorkflow) -> Unit,
    onPickPin: (AssistantContextPin) -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = assistantPalette
    val pillShape = RoundedCornerShape(50)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().heightIn(max = 172.dp),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (mode == "slash") "快捷指令" else "引用本地记录（直注上下文）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = pal.brandEmerald,
                    modifier = Modifier.weight(1f),
                )
                val closeSource = remember { MutableInteractionSource() }
                IconButton(
                    onClick = onDismiss,
                    interactionSource = closeSource,
                    modifier = Modifier.size(48.dp).pressScale(closeSource, 0.92f),
                ) {
                    Icon(Icons.Outlined.Close, "关闭提示", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
                }
            }
            if (mode == "slash") {
                val filtered = SLASH_WORKFLOWS.filter {
                    (!hidden || !it.requiresAssets) &&
                        (query.isBlank() || it.command.contains(query, ignoreCase = true) || it.label.contains(query, ignoreCase = true))
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.forEach { wf ->
                        val chipSource = remember(wf.command) { MutableInteractionSource() }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(pillShape)
                                .clickable(
                                    interactionSource = chipSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { onPickSlash(wf) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                Modifier
                                    .heightIn(min = 34.dp)
                                    .pressScale(chipSource, 0.95f)
                                    .clip(pillShape)
                                    .background(pal.pillFill)
                                    .border(0.75.dp, pal.pillBorder, pillShape)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(wf.icon, null, modifier = Modifier.size(15.dp), tint = pal.brandEmerald)
                                Text(
                                    "${wf.command} ${wf.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pal.replyText,
                                )
                            }
                        }
                    }
                }
            } else {
                val filtered = pinCandidates.filter {
                    query.isBlank() || it.title.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Text("没有匹配的本地记录", style = MaterialTheme.typography.bodySmall, color = pal.actionMuted, modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        filtered.take(24).forEach { pin ->
                            val prefix = when (pin.kind) { "account" -> "💳 "; "todo" -> "✅ "; "diary" -> "📔 "; "note" -> "📝 "; else -> "" }
                            val chipSource = remember(pin.kind, pin.id) { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(pillShape)
                                    .clickable(
                                        interactionSource = chipSource,
                                        indication = LocalIndication.current,
                                        role = Role.Button,
                                    ) { onPickPin(pin) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    Modifier
                                        .heightIn(min = 34.dp)
                                        .pressScale(chipSource, 0.95f)
                                        .clip(pillShape)
                                        .background(pal.pillFill)
                                        .border(0.75.dp, pal.pillBorder, pillShape)
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "$prefix${pin.title.take(20)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = pal.replyText,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ Time-Machine Checkpoint Sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeMachineSheet(
    checkpoints: List<UndoCheckpoint>,
    busy: Boolean,
    hidden: Boolean = false,
    onUndo: (String) -> Unit,
    onRedo: (String) -> Unit,
    onRollbackToBefore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "AI 操作时光机",
                subtitle = "所有 AI 写入（含删除）均可按单条或时间节点安全回退，且自动同步多端",
                icon = Icons.Outlined.History,
                accent = cs.primary,
                onClose = dismiss,
            )
            if (checkpoints.isEmpty()) {
                SheetGroupCard(contentPadding = PaddingValues(16.dp)) {
                    Text(
                        "当前还没有 AI 写入记录。今后 AI 帮你记账、建待办、改笔记或删除条目时，这里会自动记录可随时回退的检查点。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            } else {
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .heightIn(max = 440.dp)
                        .scrollIndicator(listState),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(checkpoints, key = { it.id }) { cp ->
                        var expanded by remember(cp.id) { mutableStateOf(false) }
                        val maskCp = hidden && (cp.domain == "assets" || cp.domain == "all" || cp.goalChanged || isAssetRelatedKind(cp.kind))
                        val displaySummary = if (maskCp) maskAssetFigures(cp.summary, aggressivePlainNumbers = true) else cp.summary
                        val chevronAngle by animateFloatAsState(
                            targetValue = if (expanded) 180f else 0f,
                            animationSpec = Motion.snappy(),
                            label = "cpChevron",
                        )
                        SectionCard(
                            modifier = Modifier.animateItem(placementSpec = Motion.soft()),
                            contentPadding = PaddingValues(12.dp),
                        ) {
                            val rowSource = remember(cp.id) { MutableInteractionSource() }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(
                                        interactionSource = rowSource,
                                        indication = LocalIndication.current,
                                    ) { expanded = !expanded },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (cp.reverted) cs.outlineVariant else cs.primary),
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        cp.title + if (cp.reverted) "（已撤回）" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (cp.reverted) cs.onSurfaceVariant else cs.onSurface,
                                    )
                                    Text(
                                        displaySummary,
                                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            "${formatCheckpointTime(cp.createdAt)} · 涉及 ${cp.changes.size + if (cp.goalChanged) 1 else 0} 行数据",
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                        )
                                        Icon(
                                            Icons.Outlined.ExpandMore,
                                            contentDescription = if (expanded) "收起变更明细" else "展开变更明细",
                                            tint = cs.onSurfaceVariant.copy(alpha = 0.75f),
                                            modifier = Modifier.size(16.dp).rotate(chevronAngle),
                                        )
                                    }
                                }
                                val btnSource = remember(cp.id) { MutableInteractionSource() }
                                FilledTonalButton(
                                    onClick = { if (cp.reverted) onRedo(cp.id) else onUndo(cp.id) },
                                    enabled = !busy,
                                    interactionSource = btnSource,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 48.dp).pressScale(btnSource, 0.94f),
                                ) {
                                    Text(if (cp.reverted) "重做" else "撤回", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            AnimatedVisibility(
                                visible = expanded,
                                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                            ) {
                                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    RowDivider(startIndent = 0.dp)
                                    val byTable = cp.changes.groupBy { it.table }
                                    byTable.forEach { (tbl, rows) ->
                                        val ins = rows.count { it.op == "insert" }
                                        val upd = rows.count { it.op == "update" }
                                        val del = rows.count { it.op == "delete" }
                                        val parts = listOfNotNull(
                                            ins.takeIf { it > 0 }?.let { "+$it 新增" },
                                            upd.takeIf { it > 0 }?.let { "✎$it 修改" },
                                            del.takeIf { it > 0 }?.let { "-$it 删除" },
                                        ).joinToString(" · ")
                                        Text(
                                            "${RollbackEngine.tableLabel(tbl)}：$parts",
                                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                    if (!cp.reverted) {
                                        val rollbackSource = remember(cp.id) { MutableInteractionSource() }
                                        TextButton(
                                            onClick = { onRollbackToBefore(cp.id) },
                                            enabled = !busy,
                                            interactionSource = rollbackSource,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.heightIn(min = 48.dp).pressScale(rollbackSource, 0.96f),
                                        ) {
                                            Text("连同之后所有操作一起回退到此节点之前", style = MaterialTheme.typography.labelSmall, color = cs.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================ Autonomy Mode, Web Switch & Core Memory Sheet

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun AgentControlSheet(
    autonomyMode: AssistantAutonomyMode,
    thinkingDisplayMode: ThinkingDisplayMode,
    webEnabled: Boolean,
    networkEnabled: Boolean,
    memories: List<AssistantMemoryItem>,
    configured: Boolean = true,
    canConfigureAi: Boolean = true,
    canExportCurrent: Boolean = false,
    onMode: (AssistantAutonomyMode) -> Unit,
    onThinkingDisplayMode: (ThinkingDisplayMode) -> Unit,
    onWebToggle: (Boolean) -> Unit,
    onOpenMemorySheet: () -> Unit,
    onOpenAiConfig: () -> Unit = {},
    onExportCurrentHtml: () -> Unit = {},
    onShareCurrentHtml: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    GlassSheet(onDismissRequest = onDismiss, accent = pal.brandEmerald) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction(onDismiss)
        val scrollState = rememberScrollState()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(scrollState)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "Agent 自治权限与增强能力",
                subtitle = "随时切换写权限级别、思考展示与本机记忆",
                icon = Icons.Outlined.Bolt,
                accent = pal.brandEmerald,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val modes = listOf(
                        Triple(AssistantAutonomyMode.SMART, "⚡ 智能执行（推荐）", "单条新建、记账、打卡、改待办自动落库并附一键撤回；改原文、盘点、批量与删除弹预览确认。"),
                        Triple(AssistantAutonomyMode.CONFIRM_ALL, "🛡 步步确认", "所有写操作均先生成预览卡（支持批量勾选确认），落库后同样可撤回。"),
                        Triple(AssistantAutonomyMode.READ_ONLY, "👁 只读咨询", "完全关闭写工具，仅查阅与分析本地数据。"),
                    )
                    modes.forEach { (mode, title, desc) ->
                        val selected = autonomyMode == mode
                        val modeSource = remember(mode) { MutableInteractionSource() }
                        val itemShape = RoundedCornerShape(14.dp)
                        Surface(
                            shape = itemShape,
                            color = if (selected) pal.pillActiveFill else cs.surfaceContainerLow,
                            border = BorderStroke(
                                if (selected) 1.dp else 0.5.dp,
                                if (selected) pal.brandEmerald else cs.outlineVariant.copy(alpha = 0.55f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale(modeSource, 0.975f)
                                .clip(itemShape)
                                .clickable(
                                    interactionSource = modeSource,
                                    indication = LocalIndication.current,
                                    role = Role.RadioButton,
                                ) {
                                    runAfterHide { onMode(mode) }
                                },
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) pal.brandEmerald else cs.onSurface,
                                )
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("思考过程显示", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "控制深度思考与本地操作轨迹的展示程度（导出的完整 HTML 始终保留可折叠记录）",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThinkingDisplayMode.entries.forEach { tm ->
                            val active = thinkingDisplayMode == tm
                            val tmSource = remember(tm) { MutableInteractionSource() }
                            val tmShape = RoundedCornerShape(12.dp)
                            Surface(
                                shape = tmShape,
                                color = if (active) pal.thinkingCard else cs.surfaceContainerLow,
                                border = BorderStroke(
                                    if (active) 1.dp else 0.5.dp,
                                    if (active) pal.thinkingAccent else cs.outlineVariant.copy(alpha = 0.55f),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .pressScale(tmSource, 0.96f)
                                    .clip(tmShape)
                                    .clickable(
                                        interactionSource = tmSource,
                                        indication = LocalIndication.current,
                                        role = Role.RadioButton,
                                    ) { onThinkingDisplayMode(tm) },
                            ) {
                                Column(
                                    Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        tm.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (active) pal.thinkingAccent else cs.onSurface,
                                        maxLines = 1,
                                    )
                                    Text(
                                        when (tm) {
                                            ThinkingDisplayMode.FULL -> "思考时展开"
                                            ThinkingDisplayMode.COMPACT -> "单行折叠"
                                            ThinkingDisplayMode.OFF -> "完全隐藏"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                val webRowSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = networkEnabled,
                            interactionSource = webRowSource,
                            indication = LocalIndication.current,
                        ) { onWebToggle(!(webEnabled && networkEnabled)) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("联网参考（只读抓取网址）", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (networkEnabled) "开启后 AI 可只读抓取你提供的公开网页用于摘要或存笔记" else "请先在设置中开启全局联网开关",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = webEnabled && networkEnabled,
                        onCheckedChange = onWebToggle,
                        enabled = networkEnabled,
                    )
                }

                RowDivider(startIndent = 0.dp)

                val memSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(memSource, 0.985f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = memSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            runAfterHide {
                                onDismiss()
                                onOpenMemorySheet()
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Psychology, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "本机长期记忆（${memories.size} 条）",
                            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                        )
                        Text("透明查看、新增或删除 AI 记住的偏好与个人规则", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
                }

                RowDivider(startIndent = 0.dp)
                val cfgRowSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(cfgRowSource, 0.985f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            enabled = canConfigureAi,
                            interactionSource = cfgRowSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            runAfterHide {
                                onDismiss()
                                onOpenAiConfig()
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Tune, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("AI 模型与接口配置", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (configured) "切换百炼、DeepSeek、OpenAI 兼容服务或测试连接" else "尚未配置 API Key，点击立即设置",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
                }

                if (canExportCurrent) {
                    RowDivider(startIndent = 0.dp)
                    val exportRowSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(exportRowSource, 0.985f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = exportRowSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                runAfterHide {
                                    onDismiss()
                                    onExportCurrentHtml()
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Download, null, tint = pal.brandEmerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("导出当前对话为 HTML", style = MaterialTheme.typography.titleSmall)
                            Text("保存包含思考轨迹与排版卡片的单文件离线网页到本机", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
                    }
                    RowDivider(startIndent = 0.dp)
                    val shareSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(shareSource, 0.985f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(
                                interactionSource = shareSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                runAfterHide {
                                    onDismiss()
                                    onShareCurrentHtml()
                                }
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Share, null, tint = pal.brandEmerald, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("分享当前完整对话（HTML）", style = MaterialTheme.typography.titleSmall)
                            Text("生成离线网页并通过系统分享发送到浏览器、微信或电脑", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CoreMemorySheet(
    memories: List<AssistantMemoryItem>,
    hidden: Boolean = false,
    onAdd: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var draft by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("preference") }
    var pendingDelete by remember { mutableStateOf<AssistantMemoryItem?>(null) }

    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SheetHeader(
                title = "本机长期记忆",
                subtitle = "仅保存在本机，每次提问自动生效；你可随时手动增删。",
                icon = Icons.Outlined.Psychology,
                accent = cs.primary,
                onClose = dismiss,
            )

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(240) },
                placeholder = { Text("例如：每月 10 号发薪，日常消费默认记在微信零钱") },
                singleLine = false,
                maxLines = 3,
                shape = FieldShape,
                colors = glassFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            val pillShape = RoundedCornerShape(50)
            val selectedInk = contrastingInkOn(cs.primary)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("preference" to "偏好", "finance" to "财务", "routine" to "作息", "fact" to "事实").forEach { (k, label) ->
                        val selected = category == k
                        val chipSource = remember(k) { MutableInteractionSource() }
                        val chipFill = if (selected) cs.primary else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f)
                        val chipBorder = if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.55f)
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(pillShape)
                                .semantics { this.selected = selected }
                                .clickable(
                                    interactionSource = chipSource,
                                    indication = LocalIndication.current,
                                    role = Role.RadioButton,
                                ) { category = k },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .heightIn(min = 34.dp)
                                    .pressScale(chipSource, 0.94f)
                                    .clip(pillShape)
                                    .background(chipFill)
                                    .border(0.65.dp, chipBorder, pillShape)
                                    .padding(horizontal = 13.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) selectedInk else cs.onSurface,
                                )
                            }
                        }
                    }
                }
                val addSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { onAdd(draft, category); draft = "" },
                    enabled = draft.isNotBlank(),
                    interactionSource = addSource,
                    shape = pillShape,
                    modifier = Modifier.heightIn(min = 48.dp).pressScale(addSource, 0.95f),
                ) { Text("添加") }
            }

            if (memories.isEmpty()) {
                SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                    Text(
                        "暂无记忆。聊天时说「记住我…」也会自动存入这里。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    memories.forEach { item ->
                        key(item.id) {
                            val maskedContent = if (hidden && item.category == "finance") {
                                maskAssetFigures(item.content, aggressivePlainNumbers = true)
                            } else {
                                item.content
                            }
                            SectionCard(
                                contentPadding = PaddingValues(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            AssistantMemoryStore.categoryLabel(item.category),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = cs.primary,
                                        )
                                        Text(maskedContent, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    val delSource = remember(item.id) { MutableInteractionSource() }
                                    IconButton(
                                        onClick = { pendingDelete = item },
                                        interactionSource = delSource,
                                        modifier = Modifier.size(48.dp).pressScale(delSource, 0.92f),
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, "删除记忆", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { item ->
        val previewContent = if (hidden && item.category == "finance") {
            maskAssetFigures(item.content, aggressivePlainNumbers = true)
        } else {
            item.content
        }
        ConfirmDialog(
            title = "删除这条长期记忆？",
            text = "删除后，后续对话将不再自动携带「${previewContent.take(40)}」。",
            confirmLabel = "删除记忆",
            onConfirm = {
                onDelete(item.id)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
            destructive = true,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StaleConflictDialog(
    conflict: RollbackOutcome.StaleConflict,
    onSkipStale: () -> Unit,
    onForceAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val pillShape = RoundedCornerShape(50)
    GlassSheet(onDismissRequest = onDismiss, accent = cs.error) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "检测到后续手动修改",
                icon = Icons.Outlined.WarningAmber,
                accent = cs.error,
                onClose = dismiss,
            )
            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "「${conflict.checkpoint.title}」涉及的记录中，有 ${conflict.conflicts.size} 项在 AI 写入后被你手动或其他设备修改过（${conflict.conflicts.take(3).joinToString("、") { it.label }}）。",
                        style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                        color = cs.onSurface,
                    )
                    Text(
                        "建议跳过已手动修改的记录，仅撤回未冲突的 ${conflict.cleanCount} 项。",
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (conflict.cleanCount > 0) {
                    val skipSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { runAfterHide { onSkipStale() } },
                        interactionSource = skipSource,
                        shape = pillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(skipSource, 0.96f),
                    ) {
                        Text(
                            "仅撤回未冲突项 (${conflict.cleanCount})",
                            style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    val forceSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(forceSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.10f))
                            .border(0.65.dp, cs.error.copy(alpha = 0.42f), pillShape)
                            .clickable(
                                interactionSource = forceSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { runAfterHide { onForceAll() } }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "强制全部还原",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                    }
                } else {
                    val forceAllSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { runAfterHide { onForceAll() } },
                        interactionSource = forceAllSource,
                        colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                        shape = pillShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(forceAllSource, 0.96f),
                    ) {
                        Text(
                            "全部强制还原",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                }
            }
        }
    }
}

private fun formatCheckpointTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val dt = Instant.ofEpochMilli(epochMillis).atZone(AppClock.clock.zone)
    return if (dt.toLocalDate() == AppClock.today()) dt.format(DateTimeFormatter.ofPattern("HH:mm"))
    else dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
}
