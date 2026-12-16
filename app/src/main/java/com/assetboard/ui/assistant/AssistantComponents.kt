package com.assetboard.ui.assistant

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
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
                            TextButton(
                                onClick = { onSource(src) },
                                colors = ButtonDefaults.textButtonColors(contentColor = cs.primary),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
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
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSource(AssistantSource("account", item.id, item.title)) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyMedium, color = aurora.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (item.subtitle.isNotBlank()) {
                                        Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = aurora.inkMuted)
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
                            Text(card.title, style = MaterialTheme.typography.titleSmall, color = pal.replyText)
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
                                .heightIn(min = 44.dp)
                                .padding(vertical = 4.dp),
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
                                modifier = Modifier.size(36.dp).semantics { contentDescription = "勾选待办：${item.title}" },
                            )
                            Spacer(Modifier.width(4.dp))
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable { onSource(AssistantSource("todo", item.id, item.title)) },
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
                                        style = MaterialTheme.typography.labelSmall,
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
                        Column(Modifier.weight(1f)) {
                            Text(card.title, style = MaterialTheme.typography.titleSmall, color = pal.replyText)
                            if (card.subtitle.isNotBlank()) {
                                Text(card.subtitle, style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
                            }
                        }
                        card.source?.let { src ->
                            IconButton(onClick = { onSource(src) }, modifier = Modifier.size(32.dp)) {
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
                                        Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = pal.actionMuted)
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
                        style = MaterialTheme.typography.titleSmall,
                        color = if (activeCount == 0) pal.actionMuted else pal.replyText,
                    )
                    Text(
                        "每项均可单独撤回，或一键撤回整批修改",
                        style = MaterialTheme.typography.labelSmall,
                        color = pal.actionMuted,
                    )
                }
                if (activeCount >= 2 && !turnId.isNullOrBlank()) {
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onUndoTurn(turnId)
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = pal.starterAssetBg,
                            contentColor = pal.starterAssetFg,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 30.dp),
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
                            receipt.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = pal.actionMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (linkedDiary != null) {
                        IconButton(
                            onClick = { onPreviewDiary(linkedDiary) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Outlined.Article, "查看全文", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                    if (!receipt.reverted && receipt.sources.isNotEmpty()) {
                        IconButton(
                            onClick = { onSource(receipt.sources.first()) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Outlined.OpenInNew, "打开记录", tint = pal.brandEmerald, modifier = Modifier.size(15.dp))
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (receipt.reverted) onRedo(receipt.checkpointId) else onUndo(receipt.checkpointId)
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = pal.replyCard,
                            contentColor = pal.starterAssetFg,
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .semantics {
                                contentDescription = if (receipt.reverted) "重做：${receipt.summary}" else "撤回：${receipt.summary}"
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
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSource: (AssistantSource) -> Unit,
    onPreviewDiary: ((DiaryProposal) -> Unit)? = null,
) {
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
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
                    receipt.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = pal.actionMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (linkedDiary != null && onPreviewDiary != null) {
                IconButton(
                    onClick = { onPreviewDiary(linkedDiary) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Outlined.Article, "查看全文", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
                }
            }
            if (!receipt.reverted && receipt.sources.isNotEmpty()) {
                IconButton(
                    onClick = { onSource(receipt.sources.first()) },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Outlined.OpenInNew, "打开记录", tint = pal.brandEmerald, modifier = Modifier.size(16.dp))
                }
            }
            FilledTonalButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (receipt.reverted) onRedo() else onUndo()
                },
                enabled = !busy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = pal.starterAssetBg,
                    contentColor = pal.starterAssetFg,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 32.dp),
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
                    style = MaterialTheme.typography.labelLarge,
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
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onConfirmAll()
                },
                enabled = !busy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.heightIn(min = 32.dp),
            ) {
                Text("一键确认", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(
                onClick = onRejectAll,
                enabled = !busy,
                modifier = Modifier.size(32.dp),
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
    onConfirmDiary: (DiaryProposal) -> Unit,
    onRejectDiary: (DiaryProposal) -> Unit,
    onPreviewDiary: (DiaryProposal) -> Unit,
    onConfirmAction: (AssistantActionProposal) -> Unit,
    onRejectAction: (AssistantActionProposal) -> Unit,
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
                        style = MaterialTheme.typography.titleSmall,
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
                    TextButton(
                        onClick = { checkedIds = if (selectedCount == pendingTotal) emptySet() else allIds },
                        enabled = !anyBusy,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.heightIn(min = 28.dp),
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
                    val diff = remember(proposal.before, proposal.after) { computeLineDiff(proposal.before, proposal.after) }
                    val added = diff.count { it.kind == '+' }
                    val removed = diff.count { it.kind == '-' }
                    val snippet = remember(proposal.after) {
                        proposal.after.trim().lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(48)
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
                            modifier = Modifier.size(34.dp),
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPreviewDiary(proposal) }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.EditNote, null, tint = pal.brandEmerald, modifier = Modifier.size(15.dp))
                                Text("${proposal.date} · 日记修改", style = MaterialTheme.typography.labelLarge, color = pal.replyText)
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
                        TextButton(
                            onClick = { onPreviewDiary(proposal) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 30.dp),
                        ) { Text("预览", style = MaterialTheme.typography.labelSmall) }
                        IconButton(onClick = { onRejectDiary(proposal) }, enabled = !anyBusy, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Outlined.Close, "放弃 ${proposal.date} 日记修改", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                pendingActions.forEach { action ->
                    if (rowIdx++ > 0) RowDivider(startIndent = 38.dp)
                    val checked = action.id in checkedIds
                    val hasDiff = !action.diffBefore.isNullOrBlank() || !action.diffAfter.isNullOrBlank()
                    val diffExpanded = action.id in expandedDiffIds
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    checkedIds = if (isChecked) checkedIds + action.id else checkedIds - action.id
                                },
                                enabled = !anyBusy,
                                colors = CheckboxDefaults.colors(checkedColor = pal.brandEmerald),
                                modifier = Modifier.size(34.dp),
                            )
                            Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(action.title, style = MaterialTheme.typography.labelLarge, color = pal.replyText)
                                    if (action.riskTier == "high") {
                                        Text("高危", style = MaterialTheme.typography.labelSmall, color = cs.error)
                                    }
                                }
                                Text(action.summary, style = MaterialTheme.typography.bodySmall, color = pal.actionMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            if (hasDiff) {
                                TextButton(
                                    onClick = {
                                        expandedDiffIds = if (diffExpanded) expandedDiffIds - action.id else expandedDiffIds + action.id
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 30.dp),
                                ) { Text(if (diffExpanded) "收起" else "对比", style = MaterialTheme.typography.labelSmall) }
                            }
                            IconButton(onClick = { onRejectAction(action) }, enabled = !anyBusy, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Close, "放弃此项", tint = pal.actionMuted, modifier = Modifier.size(15.dp))
                            }
                        }
                        if (hasDiff && diffExpanded) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = pal.codeBg,
                                border = BorderStroke(0.5.dp, pal.replyBorder),
                                modifier = Modifier.fillMaxWidth().padding(start = 38.dp, bottom = 6.dp),
                            ) {
                                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (!action.diffBefore.isNullOrBlank()) {
                                        Text(
                                            "- ${action.diffBefore}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = cs.error,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(cs.error.copy(alpha = 0.08f)).padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (!action.diffAfter.isNullOrBlank()) {
                                        Text(
                                            "+ ${action.diffAfter}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = pal.brandEmerald,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(pal.brandEmerald.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirmBatch(selectedDiaries, selectedActions)
                        },
                        enabled = !anyBusy && selectedCount > 0,
                        colors = if (selectedHasHighRisk) {
                            ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                        } else ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Outlined.DoneAll, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (selectedCount == pendingTotal) "一键确认全部 ($pendingTotal)"
                            else "一键确认已选 ($selectedCount/$pendingTotal)",
                        )
                    }
                    TextButton(
                        onClick = { onRejectBatch(pendingDiaries, pendingActions) },
                        enabled = !anyBusy,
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
                onConfirm = { onConfirmAction(action) },
                onReject = { onRejectAction(action) },
            )
        }
        pendingDiaries.forEach { proposal ->
            DiaryProposalCard(
                proposal = proposal,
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
            onConfirm = { onConfirmAction(action) },
            onReject = { onRejectAction(action) },
        )
    }
    diaries.filter { (states[it.id] ?: "expired") != "pending" }.forEach { proposal ->
        val status = states[proposal.id] ?: "expired"
        if (status == "applied" && proposal.id in receiptProposalIds) return@forEach
        DiaryProposalCard(
            proposal = proposal,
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
    status: String,
    busy: Boolean,
    onConfirm: () -> Unit,
    onReject: () -> Unit,
    onPreview: () -> Unit,
    onOpenDiary: () -> Unit,
) {
    val pal = assistantPalette
    val haptics = LocalHapticFeedback.current
    val diff = remember(proposal.before, proposal.after) { computeLineDiff(proposal.before, proposal.after) }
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
                Text("${proposal.date} · 日记修改", style = MaterialTheme.typography.titleSmall, color = pal.replyText, modifier = Modifier.weight(1f))
                if (added > 0 || removed > 0) {
                    Text(
                        buildString {
                            if (added > 0) append("+$added 行")
                            if (added > 0 && removed > 0) append(" ")
                            if (removed > 0) append("-$removed 行")
                        },
                        style = MaterialTheme.typography.labelSmall,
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
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onConfirm()
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 34.dp),
                    ) {
                        Icon(Icons.Outlined.DoneAll, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("一键确认", style = MaterialTheme.typography.labelMedium)
                    }
                }
                TextButton(
                    onClick = onPreview,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) { Text("查看全文") }
                if (status == "pending") {
                    TextButton(
                        onClick = onReject,
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) { Text("放弃修改") }
                }
                if (status == "applied") {
                    TextButton(
                        onClick = onOpenDiary,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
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
    onConfirm: () -> Unit,
    onReject: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    val isHighRisk = action.riskTier == "high"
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
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(k, style = MaterialTheme.typography.labelMedium, color = pal.actionMuted, modifier = Modifier.widthIn(min = 56.dp))
                        Text(v, style = MaterialTheme.typography.bodySmall, color = pal.replyText, modifier = Modifier.weight(1f))
                    }
                }
            }
            // Inline Diff block for content edits (note patch/replace, bill update, valuation update)
            if (!action.diffBefore.isNullOrBlank() || !action.diffAfter.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pal.codeBg,
                    border = BorderStroke(0.5.dp, pal.replyBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!action.diffBefore.isNullOrBlank()) {
                            Text(
                                "- ${action.diffBefore}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.error,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(cs.error.copy(alpha = 0.08f)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (!action.diffAfter.isNullOrBlank()) {
                            Text(
                                "+ ${action.diffAfter}",
                                style = MaterialTheme.typography.bodySmall,
                                color = pal.brandEmerald,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(pal.brandEmerald.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }
            if (status == "pending") {
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onConfirm,
                        enabled = !busy,
                        colors = if (isHighRisk) ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError)
                        else ButtonDefaults.buttonColors(containerColor = pal.userBubbleStart, contentColor = pal.userText),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    ) { Text("确认执行") }
                    TextButton(onClick = onReject, enabled = !busy) { Text("放弃") }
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
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.replyCard,
        border = BorderStroke(0.75.dp, pal.replyBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().heightIn(max = 148.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (mode == "slash") "快捷指令" else "引用本地记录（直注上下文）",
                    style = MaterialTheme.typography.labelMedium,
                    color = pal.brandEmerald,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.Close, "关闭提示", tint = pal.actionMuted, modifier = Modifier.size(16.dp))
                }
            }
            if (mode == "slash") {
                val filtered = SLASH_WORKFLOWS.filter {
                    (!hidden || !it.requiresAssets) &&
                        (query.isBlank() || it.command.contains(query, ignoreCase = true) || it.label.contains(query, ignoreCase = true))
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.forEach { wf ->
                        SuggestionChip(
                            onClick = { onPickSlash(wf) },
                            icon = { Icon(wf.icon, null, modifier = Modifier.size(15.dp), tint = pal.brandEmerald) },
                            label = { Text("${wf.command} ${wf.label}", style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            } else {
                val filtered = pinCandidates.filter {
                    query.isBlank() || it.title.contains(query, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    Text("没有匹配的本地记录", style = MaterialTheme.typography.bodySmall, color = pal.actionMuted)
                } else {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        filtered.take(12).forEach { pin ->
                            val prefix = when (pin.kind) { "account" -> "💳 "; "todo" -> "✅ "; "diary" -> "📔 "; "note" -> "📝 "; else -> "" }
                            SuggestionChip(
                                onClick = { onPickPin(pin) },
                                label = { Text("$prefix${pin.title.take(18)}", style = MaterialTheme.typography.labelMedium) },
                            )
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
    onUndo: (String) -> Unit,
    onRedo: (String) -> Unit,
    onRollbackToBefore: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.History, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                Column(Modifier.weight(1f)) {
                    Text("AI 操作时光机", style = MaterialTheme.typography.titleLarge)
                    Text("所有 AI 写入（含删除）均可按单条或时间节点安全回退，且自动同步多端", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
            if (checkpoints.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "当前还没有 AI 写入记录。今后 AI 帮你记账、建待办、改笔记或删除条目时，这里会自动记录可随时回退的检查点。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 440.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(checkpoints, key = { it.id }) { cp ->
                        var expanded by remember(cp.id) { mutableStateOf(false) }
                        SectionCard(contentPadding = PaddingValues(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable { expanded = !expanded },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier.size(8.dp).clip(CircleShape)
                                        .background(if (cp.reverted) cs.outlineVariant else cs.primary),
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        cp.title + if (cp.reverted) "（已撤回）" else "",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (cp.reverted) cs.onSurfaceVariant else cs.onSurface,
                                    )
                                    Text(
                                        cp.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${formatCheckpointTime(cp.createdAt)} · 涉及 ${cp.changes.size + if (cp.goalChanged) 1 else 0} 行数据",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.75f),
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { if (cp.reverted) onRedo(cp.id) else onUndo(cp.id) },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(50),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                ) {
                                    Text(if (cp.reverted) "重做" else "撤回", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            AnimatedVisibility(visible = expanded) {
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
                                        Text("${RollbackEngine.tableLabel(tbl)}：$parts", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                    }
                                    if (!cp.reverted) {
                                        TextButton(
                                            onClick = { onRollbackToBefore(cp.id) },
                                            enabled = !busy,
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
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
    canExportCurrent: Boolean = false,
    onMode: (AssistantAutonomyMode) -> Unit,
    onThinkingDisplayMode: (ThinkingDisplayMode) -> Unit,
    onWebToggle: (Boolean) -> Unit,
    onOpenMemorySheet: () -> Unit,
    onShareCurrentHtml: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val pal = assistantPalette
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Agent 自治权限与增强能力", style = MaterialTheme.typography.titleLarge)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val modes = listOf(
                    Triple(AssistantAutonomyMode.SMART, "⚡ 智能执行（推荐）", "单条新建、记账、打卡、改待办自动落库并附一键撤回；改原文、盘点、批量与删除弹预览确认。"),
                    Triple(AssistantAutonomyMode.CONFIRM_ALL, "🛡 步步确认", "所有写操作均先生成预览卡（支持批量勾选确认），落库后同样可撤回。"),
                    Triple(AssistantAutonomyMode.READ_ONLY, "👁 只读咨询", "完全关闭写工具，仅查阅与分析本地数据。"),
                )
                modes.forEach { (mode, title, desc) ->
                    val selected = autonomyMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) pal.pillActiveFill else cs.surfaceContainerLow,
                        border = BorderStroke(if (selected) 1.dp else 0.5.dp, if (selected) pal.brandEmerald else cs.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onMode(mode) },
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(title, style = MaterialTheme.typography.titleSmall, color = if (selected) pal.brandEmerald else cs.onSurface)
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            RowDivider(startIndent = 0.dp)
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) pal.thinkingCard else cs.surfaceContainerLow,
                            border = BorderStroke(if (active) 1.dp else 0.5.dp, if (active) pal.thinkingAccent else cs.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onThinkingDisplayMode(tm) },
                        ) {
                            Column(
                                Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    tm.label,
                                    style = MaterialTheme.typography.labelLarge,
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
            RowDivider(startIndent = 0.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("联网参考（只读抓取网址）", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (networkEnabled) "开启后 AI 可只读抓取你提供的公开网页用于摘要或存笔记" else "请先在设置中开启全局联网开关",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = webEnabled && networkEnabled,
                    onCheckedChange = onWebToggle,
                    enabled = networkEnabled,
                )
            }
            RowDivider(startIndent = 0.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onDismiss(); onOpenMemorySheet() }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Psychology, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("本机长期记忆（${memories.size} 条）", style = MaterialTheme.typography.titleSmall)
                    Text("透明查看、新增或删除 AI 记住的偏好与个人规则", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
            if (canExportCurrent) {
                RowDivider(startIndent = 0.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onDismiss(); onShareCurrentHtml() }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CoreMemorySheet(
    memories: List<AssistantMemoryItem>,
    onAdd: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var draft by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("preference") }
    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("本机长期记忆", style = MaterialTheme.typography.titleLarge)
            Text("仅保存在本机，每次提问自动生效；你可随时手动增删。", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(240) },
                placeholder = { Text("例如：每月 10 号发薪，日常消费默认记在微信零钱") },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("preference" to "偏好", "finance" to "财务", "routine" to "作息", "fact" to "事实").forEach { (k, label) ->
                        FilterChip(
                            selected = category == k,
                            onClick = { category = k },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Button(
                    onClick = { onAdd(draft, category); draft = "" },
                    enabled = draft.isNotBlank(),
                    shape = RoundedCornerShape(50),
                ) { Text("添加") }
            }
            if (memories.isEmpty()) {
                Text("暂无记忆。聊天时说「记住我…」也会自动存入这里。", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            } else {
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(memories, key = { it.id }) { item ->
                        SectionCard(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(AssistantMemoryStore.categoryLabel(item.category), style = MaterialTheme.typography.labelSmall, color = cs.primary)
                                    Text(item.content, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(onClick = { onDelete(item.id) }, modifier = Modifier.size(34.dp)) {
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

@Composable
internal fun StaleConflictDialog(
    conflict: RollbackOutcome.StaleConflict,
    onSkipStale: () -> Unit,
    onForceAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("检测到后续手动修改") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "「${conflict.checkpoint.title}」涉及的记录中，有 ${conflict.conflicts.size} 项在 AI 写入后被你手动或其他设备修改过（${conflict.conflicts.take(3).joinToString("、") { it.label }}）。",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "建议跳过已手动修改的记录，仅撤回未冲突的 ${conflict.cleanCount} 项。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (conflict.cleanCount > 0) {
                Button(onClick = onSkipStale, shape = RoundedCornerShape(50)) {
                    Text("仅撤回未冲突项 (${conflict.cleanCount})")
                }
            } else {
                Button(onClick = onForceAll, colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError), shape = RoundedCornerShape(50)) {
                    Text("全部强制还原")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (conflict.cleanCount > 0) {
                    TextButton(onClick = onForceAll) { Text("强制全部还原", color = cs.error) }
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

private fun formatCheckpointTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return ""
    val dt = Instant.ofEpochMilli(epochMillis).atZone(AppClock.clock.zone)
    return if (dt.toLocalDate() == AppClock.today()) dt.format(DateTimeFormatter.ofPattern("HH:mm"))
    else dt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))
}
