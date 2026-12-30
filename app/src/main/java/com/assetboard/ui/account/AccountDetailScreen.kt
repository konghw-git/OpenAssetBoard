package com.assetboard.ui.account

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CreditScore
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.BillCategoryRow
import com.assetboard.data.FlowKind
import com.assetboard.domain.BillCategory
import com.assetboard.domain.Bills
import com.assetboard.domain.Dates
import com.assetboard.domain.Ledger
import com.assetboard.domain.LedgerData
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.domain.SeriesPoint
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.bill.BillSheet
import com.assetboard.ui.bill.CategoryDot
import com.assetboard.ui.bill.billViewModel
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.ChartPoint
import com.assetboard.ui.components.ChartRange
import com.assetboard.ui.components.ChartSeries
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LineChart
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.RangeChips
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import kotlinx.coroutines.launch

enum class EntryType { BASELINE, STOCKTAKE, VALUATION, FLOW }

data class TimelineEntry(
    val key: String,
    val at: Long,
    val type: EntryType,
    val title: String,
    val subtitle: String?,
    /** Valuations: the value. Flows: the change to this account. Both in display sign. */
    val amount: Long,
    /** Valuations only: change versus what the ledger implied, in display sign. */
    val delta: Long?,
    /** Effect of [delta] on net worth, used for coloring. */
    val netEffect: Long?,
    val valuationId: String? = null,
    val flowId: String? = null,
    val snapshotId: String? = null,
    /** A 记账 entry, edited on its sheet rather than the flow page. */
    val bill: Boolean = false,
    /** Bill category visual when [bill] is true. */
    val billCategory: BillCategory? = null,
)

data class AccountDetail(
    val account: Account,
    val group: AccountGroup?,
    val isLiability: Boolean,
    val balance: Long,
    val pnl: Long?,
    val invested: Long?,
    val series: List<SeriesPoint>,
    val timeline: List<TimelineEntry>,
)

fun buildDetail(
    l: LedgerData,
    accountId: String,
    hideAmounts: Boolean = false,
    customCategories: List<BillCategoryRow> = emptyList(),
): AccountDetail? {
    val a = l.accountById[accountId] ?: return null
    val isLiab = l.isLiability(a.id)
    // The subtitles are plain sentences, so their amounts are masked here rather than by MoneyText.
    val money: (Long) -> String = { if (hideAmounts) MASKED else Money.format(it) }
    val snapshotOfValuation = l.snapshotItems.associate { it.valuationId to it.snapshotId }
    val history = l.accountHistory(a)
    val valuationEntries = l.valuationsOf(a.id).map { v ->
        val implied = history.impliedBefore[v.at]
        val baseline = l.isBaseline(v)
        val sid = v.snapshotId ?: snapshotOfValuation[v.id]
        val type = when {
            baseline -> EntryType.BASELINE
            sid != null -> EntryType.STOCKTAKE
            else -> EntryType.VALUATION
        }
        val title = when (type) {
            EntryType.BASELINE -> "期初"
            EntryType.STOCKTAKE -> "盘点"
            else -> if (a.isInvestment) "更新市值" else if (isLiab) "更新欠款" else "更新余额"
        }
        val subtitle = buildList {
            if (baseline && a.isInvestment && a.baselineCost != null) add("成本 " + money(l.toDisplay(a.id, a.baselineCost)))
            v.note?.takeIf { it.isNotBlank() && it != "期初" }?.let(::add)
        }.joinToString(" · ").ifEmpty { null }
        TimelineEntry(
            key = "v" + v.id, at = v.at, type = type, title = title, subtitle = subtitle,
            amount = l.toDisplay(a.id, v.value),
            delta = implied?.let { l.toDisplay(a.id, v.value) - l.toDisplay(a.id, it) },
            netEffect = implied?.let { v.value - it },
            valuationId = v.id, snapshotId = sid,
        )
    }
    val flowEntries = l.flowsOf(a.id).map { f ->
        if (f.kind.isBill) {
            val cat = Bills.category(f, customCategories)
            val offsetTarget = Bills.offsetTargetCategory(f, customCategories)
            val sub = listOfNotNull(
                offsetTarget?.let { "冲销 · ${it.label}" },
                f.note?.takeIf { it.isNotBlank() },
            ).joinToString(" · ").ifEmpty { null }
            return@map TimelineEntry(
                key = "f" + f.id, at = f.at, type = EntryType.FLOW,
                title = f.kind.label + " · " + cat.label,
                subtitle = sub,
                amount = l.toDisplay(a.id, Ledger.flowDelta(f, a.id)),
                delta = null, netEffect = null, flowId = f.id, bill = true, billCategory = cat,
            )
        }
        val outgoing = f.fromAccountId == a.id
        val other = (if (outgoing) f.toAccountId else f.fromAccountId)?.let { l.accountById[it]?.name } ?: "外部"
        val fee = if (f.fee > 0) {
            val bearer = if ((f.feeOn.name == "FROM") == outgoing) "本账户承担" else "对方承担"
            "手续费 ${money(f.fee)}（$bearer）"
        } else null
        TimelineEntry(
            key = "f" + f.id, at = f.at, type = EntryType.FLOW,
            title = f.kind.label + " · " + (if (outgoing) "转入 " else "来自 ") + other,
            subtitle = listOfNotNull(fee, f.note?.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { null },
            amount = l.toDisplay(a.id, Ledger.flowDelta(f, a.id)),
            delta = null, netEffect = null, flowId = f.id,
        )
    }
    // Same instant: the valuation already includes the flow, so it reads as happening after it.
    val timeline = (valuationEntries + flowEntries).sortedWith(
        compareByDescending<TimelineEntry> { it.at }.thenBy { if (it.type == EntryType.FLOW) 1 else 0 },
    )
    return AccountDetail(
        account = a,
        group = l.groupById[a.groupId],
        isLiability = isLiab,
        balance = l.toDisplay(a.id, l.currentBalance(a.id)),
        pnl = if (a.isInvestment) l.pnl(a) else null,
        invested = if (a.isInvestment) l.netInvested(a) else null,
        series = history.series,
        timeline = timeline,
    )
}

/** [flowKind] null: a new valuation, unless [bill], which opens 记一笔. */
private data class QuickAction(val label: String, val icon: ImageVector, val flowKind: FlowKind?, val bill: Boolean = false)

private fun actionsFor(d: AccountDetail): List<QuickAction> = when {
    d.account.isInvestment -> listOf(
        QuickAction("更新市值", Icons.Default.Edit, null),
        QuickAction("申购", Icons.Default.Add, FlowKind.BUY),
        QuickAction("赎回", Icons.Default.Remove, FlowKind.SELL),
        QuickAction("分红", Icons.Default.Payments, FlowKind.DIVIDEND),
        QuickAction("转账", Icons.Default.SwapHoriz, FlowKind.TRANSFER),
    )
    d.isLiability -> listOf(
        QuickAction("更新欠款", Icons.Default.Edit, null),
        QuickAction("记一笔", Icons.AutoMirrored.Outlined.ReceiptLong, null, bill = true),
        QuickAction("还款", Icons.Default.CreditScore, FlowKind.REPAY),
        QuickAction("借款", Icons.Default.RequestQuote, FlowKind.BORROW),
    )
    else -> listOf(
        QuickAction("更新余额", Icons.Default.Edit, null),
        QuickAction("记一笔", Icons.AutoMirrored.Outlined.ReceiptLong, null, bill = true),
        QuickAction("转账", Icons.Default.SwapHoriz, FlowKind.TRANSFER),
        QuickAction("外部转入", Icons.Default.CallReceived, FlowKind.EXTERNAL_IN),
        QuickAction("外部转出", Icons.Default.CallMade, FlowKind.EXTERNAL_OUT),
    )
}

@Composable
fun AccountDetailScreen(
    accountId: String,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onNewValuation: () -> Unit,
    onOpenValuation: (String) -> Unit,
    onNewFlow: (String) -> Unit,
    onOpenFlow: (String) -> Unit,
    onOpenStocktake: (String) -> Unit,
    onDeleted: () -> Unit = onBack,
    period: LongRange? = null,
) {
    val container = LocalContainer.current
    val ledger by container.repository.ledger.collectAsStateWithLifecycle()
    val customCategories by container.repository.billCategories.collectAsStateWithLifecycle()
    val pendingSnapshotUndo by container.repository.pendingSnapshotUndo.collectAsStateWithLifecycle()
    val pendingFlowUndo by container.repository.pendingFlowUndo.collectAsStateWithLifecycle()
    val hide = LocalHideAmounts.current
    val detail = remember(ledger, accountId, hide, customCategories) { ledger?.let { buildDetail(it, accountId, hide, customCategories) } }
    val effectivePeriod = remember(accountId, period) { period ?: container.repository.consumePendingAccountPeriod(accountId) }
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val billVm = billViewModel("account")
    val snackbar = remember { SnackbarHostState() }
    UndoMessages(billVm.events, snackbar, billVm::undo)
    var actionError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingSnapshotUndo?.snapshot?.id) {
        val deleted = pendingSnapshotUndo ?: return@LaunchedEffect
        container.repository.consumeSnapshotUndo(deleted.snapshot.id) ?: return@LaunchedEffect
        val res = snackbar.showSnackbar(
            message = "已删除 ${Dates.date(deleted.snapshot.at)} 的盘点",
            actionLabel = "撤销",
            duration = SnackbarDuration.Short,
        )
        if (res == SnackbarResult.ActionPerformed) {
            runCatching { container.repository.restoreSnapshot(deleted) }
                .onFailure { actionError = (it as? LedgerException)?.message ?: "恢复盘点失败" }
        }
    }
    LaunchedEffect(pendingFlowUndo?.id) {
        val deletedFlow = pendingFlowUndo ?: return@LaunchedEffect
        container.repository.consumeFlowUndo(deletedFlow.id) ?: return@LaunchedEffect
        val res = snackbar.showSnackbar(
            message = "已删除一笔${deletedFlow.kind.label}",
            actionLabel = "撤销",
            duration = SnackbarDuration.Short,
        )
        if (res == SnackbarResult.ActionPerformed) {
            runCatching { container.repository.restoreFlow(deletedFlow) }
                .onFailure { actionError = (it as? LedgerException)?.message ?: "恢复流水失败" }
        }
    }
    // 记一笔 on this account, or a bill of its timeline being edited.
    var recording by rememberSaveable { mutableStateOf(false) }
    var billEditing by rememberSaveable { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    ErrorDialog(actionError) { actionError = null }
    if (recording) BillSheet(null, billVm, onDismiss = { recording = false }, presetAccount = accountId)
    billEditing?.let { id ->
        val f = ledger?.flows?.firstOrNull { it.id == id }
        if (f == null) billEditing = null else BillSheet(f, billVm, onDismiss = { billEditing = null })
    }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.account?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack) },
                actions = {
                    HeaderAction(Icons.Default.Tune, "账户设置", onEdit)
                    if (detail != null) {
                        Box {
                            HeaderAction(Icons.Default.MoreVert, "更多操作", { menuOpen = true })
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (detail.account.isDisabled) "重新启用" else "停用账户") },
                                    onClick = {
                                        menuOpen = false
                                        val nextDisabled = !detail.account.isDisabled
                                        scope.launch(container.gate.bound()) {
                                            runCatching { container.repository.setDisabled(accountId, nextDisabled) }
                                                .onFailure { actionError = (it as? LedgerException)?.message ?: "更改账户状态失败，请稍后重试" }
                                        }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除账户", color = cs.error) },
                                    leadingIcon = { Icon(Icons.Outlined.Delete, null, tint = cs.error) },
                                    onClick = { menuOpen = false; confirmDelete = true },
                                )
                            }
                        }
                    }
                },
                colors = glassBarColors(),
            )
        },
        snackbarHost = { GlassSnackbarHost(snackbar) },
    ) { padding ->
        val d = detail
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                if (ledger == null) CircularProgressIndicator() else Text("账户不存在")
            }
            return@GlassScaffold
        }
        var flowFilter by rememberSaveable(accountId, effectivePeriod) { mutableStateOf<Boolean?>(null) }
        var allDates by rememberSaveable(accountId, effectivePeriod) { mutableStateOf(false) }
        val interval = effectivePeriod.takeUnless { allDates }
        val timeline = remember(d.timeline, interval) {
            // The opening snapshot already includes all records at its instant.
            if (interval == null) d.timeline else d.timeline.filter { it.at > interval.first && it.at <= interval.last }
        }
        val showFilters = remember(timeline) {
            timeline.any { it.type == EntryType.FLOW } && timeline.any { it.type != EntryType.FLOW }
        }
        val selectedFilter = flowFilter.takeIf { showFilters }
        val records = remember(timeline, selectedFilter) {
            if (selectedFilter == null) timeline else timeline.filter { (it.type == EntryType.FLOW) == selectedFilter }
        }
        val barState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState), state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (interval == null) {
                item { Box(Modifier.appear(0)) { HeaderCard(d) } }
                item {
                    Box(Modifier.appear(1)) {
                        ActionsCard(actionsFor(d)) { a ->
                            when {
                                a.bill -> recording = true
                                a.flowKind == null -> onNewValuation()
                                else -> onNewFlow(a.flowKind.name)
                            }
                        }
                    }
                }
                item { Box(Modifier.appear(2)) { ChartCard(d) } }
            }
            item(key = "records-heading") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (effectivePeriod == null) {
                        SectionHeader("记录（${records.size}）")
                    } else {
                        SectionHeader(if (allDates) "记录（${records.size}）" else "期间记录（${records.size}）") {
                            TextButton(onClick = { allDates = !allDates; flowFilter = null }) {
                                Text(if (allDates) "返回所选期间" else "查看全部记录")
                            }
                        }
                        if (!allDates) Text(
                            "${Dates.dateTime(effectivePeriod.first)} 盘点后，至 ${Dates.dateTime(effectivePeriod.last)}",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    if (showFilters) SegmentedControl(
                        listOf(null, true, false), selectedFilter,
                        label = {
                            when (it) {
                                true -> "资金流水"
                                false -> "余额记录"
                                null -> "全部"
                            }
                        },
                        onSelect = { flowFilter = it },
                    )
                }
            }
            if (records.isNotEmpty()) {
                item(key = "timeline") {
                    SectionCard(Modifier.appear(3), contentPadding = PaddingValues(0.dp)) {
                        records.forEachIndexed { idx, e ->
                            if (idx > 0) RowDivider(startIndent = 64.dp)
                            TimelineRow(e) {
                                when {
                                    e.type == EntryType.BASELINE -> onEdit()
                                    e.bill -> billEditing = e.flowId
                                    e.flowId != null -> onOpenFlow(e.flowId)
                                    e.type == EntryType.STOCKTAKE && e.snapshotId != null -> onOpenStocktake(e.snapshotId)
                                    e.valuationId != null -> onOpenValuation(e.valuationId)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    if (interval != null && records.isEmpty()) "这个账户在此期间没有流水或余额记录。"
                    else "盘点产生的记录可以在这里改金额；改日期或删除请到那次盘点里操作。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (confirmDelete && detail != null) {
        val stocktakeCount = remember(ledger, accountId) {
            ledger?.snapshotItems?.count { it.accountId == accountId } ?: 0
        }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("彻底删除「${detail.account.name}」？") },
            text = {
                Text(
                    buildString {
                        if (stocktakeCount > 0) {
                            append("该账户参与过 $stocktakeCount 次历史盘点，彻底删除将重算历史净值曲线；若仅不再使用，推荐选择「停用账户」以完整保留历史净值点。\n\n")
                        }
                        append("将删除该账户及其所有估值与单边收支记录；与其他账户之间的转账/买卖会自动转为对方账户的外部转入或转出，其他账户余额不受影响。")
                    },
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (stocktakeCount > 0) {
                        Button(
                            onClick = {
                                confirmDelete = false
                                if (detail.account.isDisabled) {
                                    onBack()
                                } else {
                                    scope.launch(container.gate.bound()) {
                                        runCatching { container.repository.setDisabled(accountId, true) }
                                            .onSuccess { onBack() }
                                            .onFailure { actionError = (it as? LedgerException)?.message ?: "停用账户失败，请稍后重试" }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(50),
                        ) {
                            Text("改为停用账户")
                        }
                    }
                    TextButton(
                        onClick = {
                            confirmDelete = false
                            val name = detail.account.name
                            scope.launch(container.gate.bound()) {
                                runCatching { container.repository.deleteAccountCascade(accountId) }
                                    .onSuccess {
                                        container.announce("已删除账户「${name.take(12)}」")
                                        onDeleted()
                                    }
                                    .onFailure {
                                        actionError = (it as? LedgerException)?.message ?: "删除账户失败，请稍后重试"
                                    }
                            }
                        },
                    ) {
                        Text("彻底删除", color = cs.error)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun HeaderCard(d: AccountDetail) {
    val extra = AppTheme.extra
    val aurora = extra.aurora
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val color = extra.group(d.group?.colorIndex ?: 0)
    Box(
        Modifier
            .fillMaxWidth()
            .auroraSurface(MaterialTheme.shapes.extraLarge, aurora)
            .drawBehind {
                val glow = Offset(size.width * 0.88f, size.height * 0.14f)
                val radius = size.width.coerceAtLeast(1f) * 0.72f
                drawCircle(
                    Brush.radialGradient(
                        listOf(color.copy(alpha = if (dark) 0.18f else 0.11f), Color.Transparent),
                        glow,
                        radius,
                    ),
                    radius,
                    glow,
                )
            }
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        OnAurora { HeaderCardContent(d, color) }
    }
}

@Composable
private fun HeaderCardContent(d: AccountDetail, color: Color) {
    val extra = AppTheme.extra
    val aurora = extra.aurora
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val hairline = if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF101917).copy(alpha = 0.08f)
    var showInfo by rememberSaveable { mutableStateOf(false) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountAvatar(d.account, color, size = 44.dp, muted = d.account.isDisabled)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val tags = buildList {
                    d.group?.let { add(it.name) }
                    if (d.account.isDisabled) add("已停用") else if (!d.account.includeInTotal) add("不计入净资产")
                    d.account.lockedUntil?.let { until ->
                        val days = Dates.daysBetween(AppClock.millis(), until)
                        add(if (days > 0) "锁定剩 $days 天" else "已解锁")
                    }
                }
                if (tags.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        tags.forEach { tag ->
                            Text(
                                tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.onHeroMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(aurora.pane)
                                    .border(0.65.dp, aurora.paneRim, RoundedCornerShape(50))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                val sub = listOfNotNull(d.account.purpose, d.account.institution).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.onHeroMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (d.account.isInvestment && d.pnl != null && d.invested != null) {
                IconButton(onClick = { showInfo = !showInfo }) {
                    Icon(Icons.Outlined.Info, "口径说明", tint = extra.onHeroMuted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            when {
                d.account.isInvestment -> "当前市值"
                d.isLiability -> "当前欠款"
                else -> "当前余额"
            },
            style = MaterialTheme.typography.labelLarge,
            color = extra.onHeroMuted,
        )
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp)) {
            if (!hidden) {
                Text(
                    currency.symbol,
                    style = MaterialTheme.typography.titleLarge,
                    color = extra.onHeroMuted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 5.dp, end = 4.dp),
                )
            }
            Text(
                amount(Money.format(d.balance)),
                style = MaterialTheme.typography.displayMedium.merge(NumberStyle),
                color = extra.onHero,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 36.sp),
                modifier = Modifier.weight(1f),
            )
        }
        if (d.account.isInvestment && d.pnl != null && d.invested != null) {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(0.65.dp).background(hairline))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(aurora.pane)
                        .border(0.65.dp, aurora.paneRim, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("累计盈亏", style = MaterialTheme.typography.labelSmall, color = extra.onHeroMuted)
                    MoneyText(
                        d.pnl,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (hidden || d.pnl == 0L) extra.onHero else extra.signed(d.pnl),
                        signed = true,
                        fontWeight = FontWeight.SemiBold,
                        showCurrency = true,
                    )
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(aurora.pane)
                        .border(0.65.dp, aurora.paneRim, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("净投入", style = MaterialTheme.typography.labelSmall, color = extra.onHeroMuted)
                    MoneyText(
                        d.invested,
                        style = MaterialTheme.typography.titleMedium,
                        color = extra.onHero,
                        fontWeight = FontWeight.SemiBold,
                        showCurrency = true,
                    )
                }
            }
            AnimatedVisibility(showInfo, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Text(
                    "累计盈亏 = 当前市值 − 净投入。净投入 = 期初成本 + 之后的申购 − 赎回 − 现金分红，手续费算作成本。" +
                        "前提是这些流水都记全了：漏记一笔申购，会显示成等额盈利。净投入可能为负，所以这里不显示收益率。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.onHeroMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ActionsCard(actions: List<QuickAction>, onClick: (QuickAction) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    SectionCard(contentPadding = PaddingValues(10.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 8.dp
            val minWidth = maxOf(58.dp, 58.dp * LocalDensity.current.fontScale)
            val columns = ((maxWidth + gap) / (minWidth + gap)).toInt().coerceIn(1, actions.size)
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                actions.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        group.forEach { a ->
                            val principal = a == actions.first()
                            val source = remember { MutableInteractionSource() }
                            val tileShape = RoundedCornerShape(14.dp)
                            val bg = when {
                                principal -> cs.primary.copy(alpha = if (dark) 0.22f else 0.12f)
                                else -> cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f)
                            }
                            val rim = when {
                                principal -> cs.primary.copy(alpha = if (dark) 0.42f else 0.28f)
                                else -> cs.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)
                            }
                            Column(
                                Modifier
                                    .weight(1f)
                                    .pressScale(source, 0.95f)
                                    .clip(tileShape)
                                    .background(bg)
                                    .border(0.65.dp, rim, tileShape)
                                    .clickable(interactionSource = source, indication = LocalIndication.current) { onClick(a) }
                                    .heightIn(min = 56.dp)
                                    .padding(horizontal = 4.dp, vertical = 9.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    a.icon,
                                    null,
                                    tint = if (principal) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    a.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (principal) cs.primary else cs.onSurface,
                                    fontWeight = if (principal) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCard(d: AccountDetail) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    var range by rememberSaveable { mutableStateOf(ChartRange.ALL) }
    var selected by remember { mutableStateOf<Int?>(null) }
    // The index means nothing in another range: a shorter list would show another day.
    LaunchedEffect(range) { selected = null }
    val points = remember(d.series, range) { range.filter(d.series, { it.at }) }
    val valueColor = extra.group(d.group?.colorIndex ?: 0)
    SectionCard(contentPadding = PaddingValues(18.dp)) {
        val shown = selected?.let { points.getOrNull(it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (shown != null) Dates.date(shown.at) else if (d.account.isInvestment) "市值与净投入" else "余额变化",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (shown != null) {
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(shown.value, style = MaterialTheme.typography.titleSmall, color = valueColor, showCurrency = true)
                    shown.invested?.let { MoneyText(it, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, showCurrency = true) }
                }
            }
        }
        if (d.account.isInvestment) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(valueColor, 8.dp)
                Text(" 市值", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.width(12.dp))
                Dot(cs.onSurfaceVariant, 8.dp)
                Text(" 净投入", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(12.dp))
        val series = buildList {
            add(ChartSeries(points.map { ChartPoint(it.at, it.value) }, valueColor, fill = true))
            if (d.account.isInvestment) add(ChartSeries(points.mapNotNull { p -> p.invested?.let { ChartPoint(p.at, it) } }, cs.onSurfaceVariant, dashed = true))
        }
        LineChart(series, Modifier.fillMaxWidth().height(190.dp), onSelect = { selected = it })
        Spacer(Modifier.height(8.dp))
        RangeChips(range, { range = it })
    }
}

@Composable
private fun TimelineRow(e: TimelineEntry, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val (icon, tint) = when (e.type) {
        EntryType.BASELINE -> Icons.Default.Flag to cs.secondary
        EntryType.STOCKTAKE -> Icons.Default.Checklist to cs.primary
        EntryType.VALUATION -> Icons.Default.Edit to cs.tertiary
        EntryType.FLOW -> Icons.Default.SwapHoriz to cs.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e.billCategory != null) {
            CategoryDot(e.billCategory, 36.dp)
        } else {
            Box(Modifier.size(36.dp).clip(CircleShape).background(tint.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(Dates.dateTime(e.at), e.subtitle).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            if (e.type == EntryType.FLOW) {
                MoneyText(e.amount, signed = true, fontWeight = FontWeight.SemiBold)
            } else {
                MoneyText(e.amount, fontWeight = FontWeight.SemiBold)
                if (e.delta != null && e.delta != 0L) {
                    Text(
                        amount(Money.format(e.delta, signed = true)),
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = if (hidden) cs.onSurfaceVariant else e.netEffect?.let { extra.signed(it) } ?: Color.Unspecified,
                    )
                }
            }
        }
    }
}
