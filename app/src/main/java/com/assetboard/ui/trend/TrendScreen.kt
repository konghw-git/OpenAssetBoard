package com.assetboard.ui.trend

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthPoint
import com.assetboard.domain.NetWorthTrend
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.ChartRange
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.OnAurora
import java.util.Locale
import kotlin.math.abs

/**
 * Net worth over a period: the headline change, the net worth line, assets against debts per
 * stocktake, which groups made the change, and every stocktake. One pick (tap or drag on either
 * chart) is shared by both charts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendScreen(
    onBack: () -> Unit,
    onOpenStocktake: (String) -> Unit,
    onNewStocktake: () -> Unit,
    onOpenAccount: (String, LongRange) -> Unit = { _, _ -> },
) {
    val container = LocalContainer.current
    val ledger by container.repository.ledger.collectAsStateWithLifecycle()
    val groupIcons by container.settings.groupIcons.collectAsStateWithLifecycle()
    val pendingSnapshotUndo by container.repository.pendingSnapshotUndo.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var actionError by remember { mutableStateOf<String?>(null) }
    ErrorDialog(actionError) { actionError = null }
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
                .onFailure { actionError = it.message ?: "恢复盘点失败" }
        }
    }
    val all = remember(ledger) { ledger?.netWorthSeries().orEmpty() }
    var range by rememberSaveable { mutableStateOf(ChartRange.Y1) }
    val period = remember(all, range) { NetWorthTrend.period(all, range.days, AppClock.millis()) }
    var selected by remember(period) { mutableStateOf<Int?>(null) }
    val cs = MaterialTheme.colorScheme

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text("净值趋势", fontWeight = FontWeight.Bold) },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack) },
                actions = { StocktakeAction(onNewStocktake) },
                colors = glassBarColors(),
            )
        },
        snackbarHost = { GlassSnackbarHost(snackbar) },
    ) { padding ->
        val barState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState),
            state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (period == null) {
                item { EmptyTrend(onNewStocktake) }
                return@LazyColumn
            }
            item { Box(Modifier.appear(0)) { Headline(period, range) } }
            item { RangeTabs(range) { range = it } }
            item {
                ChartCard(Modifier.appear(1), "净资产走势", if (period.points.size > 1) "虚线标记期初净资产" else null) {
                    NetWorthChart(period.points, selected, { selected = it }, Modifier.fillMaxWidth().height(234.dp))
                    if (period.points.size > 1) {
                        val index = selected ?: period.points.lastIndex
                        val point = period.points[index]
                        val spacing = AppTheme.spacing
                        Row(
                            Modifier.fillMaxWidth().padding(top = spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(Dates.date(point.snapshot.at), style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.onSurfaceVariant)
                                MoneyText(point.netWorth, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, showCurrency = true)
                            }
                            StepperCircleButton(
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                description = "上一次盘点",
                                enabled = index > 0,
                                onClick = { selected = index - 1 },
                            )
                            StepperCircleButton(
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                description = "下一次盘点",
                                enabled = index < period.points.lastIndex,
                                onClick = { selected = index + 1 },
                            )
                        }
                    }
                }
            }
            item { Box(Modifier.appear(2)) { BalanceCard(period, selected) { selected = it } } }
            if (period.points.size > 1) {
                item { Box(Modifier.appear(3)) { ChangeCard(period, ledger, groupIcons, onOpenAccount) } }
            }
            item { Box(Modifier.appear(4)) { Stocktakes(all, onOpenStocktake) } }
        }
    }
}

@Composable
private fun StepperCircleButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = cs.onSurface.copy(alpha = if (!enabled) 0.03f else if (dark) 0.10f else 0.06f)
    val rim = cs.outlineVariant.copy(alpha = if (enabled) 0.52f else 0.25f)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .pressScale(source, 0.92f)
                .clip(CircleShape)
                .background(fill)
                .border(0.65.dp, rim, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                description,
                tint = if (enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** Liquid Glass header capsule chip matching the left [HeaderAction] family. */
@Composable
private fun StocktakeAction(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val chipStyle = glass
    val pillShape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .padding(end = 8.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(36.dp)
                .pressScale(source, 0.94f)
                .glassControlSurface(pillShape, chipStyle)
                .clip(pillShape)
                .padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Checklist, null, tint = cs.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text("盘点", style = MaterialTheme.typography.labelLarge, color = cs.primary, maxLines = 1)
        }
    }
}

/** What the period amounts to: where net worth stands, how far it moved, its high and low. */
@Composable
private fun Headline(p: NetWorthTrend.Period, range: ChartRange) {
    // The same frosted glass as the net worth card on the assets tab: one figure, one look.
    Box(Modifier.fillMaxWidth().auroraSurface(MaterialTheme.shapes.extraLarge, AppTheme.extra.aurora, elevation = 12.dp)) {
        OnAurora { HeadlineContent(p, range) }
    }
}

@Composable
private fun HeadlineContent(p: NetWorthTrend.Period, range: ChartRange) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val reducedMotion = rememberReducedMotion()
    val shownEnd = if (hidden || reducedMotion) p.end.netWorth else animatedCents(p.end.netWorth, durationMs = 280)
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("净资产 · ${Dates.date(p.end.snapshot.at)} 盘点", color = extra.onHeroMuted, style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            if (!hidden) {
                Text(
                    currency.symbol,
                    style = MaterialTheme.typography.titleLarge,
                    color = extra.onHeroMuted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 4.dp, end = 4.dp),
                )
            }
            Text(
                amount(Money.format(shownEnd)),
                style = MaterialTheme.typography.displaySmall.merge(NumberStyle),
                color = extra.onHero,
                maxLines = 1,
                modifier = Modifier.weight(1f),
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
            )
        }
        Spacer(Modifier.height(10.dp))
        if (p.points.size < 2) {
            Text(
                if (p.anchored) "${range.label}内没有新的盘点，这是最近一次的结果"
                else "已记录第一次盘点，下次盘点后可以比较净资产变化。",
                color = extra.onHeroMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            val c = p.change
            val shownChange = if (hidden || reducedMotion) c else animatedCents(c, durationMs = 260)
            val changeColor = if (hidden || c == 0L) extra.onHeroMuted else extra.signed(c)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(extra.aurora.pane)
                        .border(0.75.dp, extra.aurora.paneRim, RoundedCornerShape(50))
                        .padding(start = 8.dp, end = 10.dp, top = 3.dp, bottom = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hidden && c != 0L) {
                        Icon(if (c > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, null, tint = changeColor, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    val ratio = if (hidden) "" else p.changeRatio?.let {
                        " (" + (if (it >= 0) "+" else "") + String.format(Locale.US, "%.2f", it * 100) + "%)"
                    }.orEmpty()
                    Text(
                        amount(Money.format(shownChange, signed = true)) + ratio,
                        color = changeColor,
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    )
                }
                Text("较 ${Dates.date(p.start.snapshot.at)}", color = extra.onHeroMuted, style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.height(16.dp))
            Row {
                HeadStat("期间最高", p.high, Modifier.weight(1f))
                HeadStat("期间最低", p.low, Modifier.weight(1f))
                Column(Modifier.weight(0.7f), horizontalAlignment = Alignment.End) {
                    Text("盘点", color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall)
                    Text("${p.points.size} 次", color = extra.onHero, style = MaterialTheme.typography.titleSmall.merge(NumberStyle))
                }
            }
            if (p.anchored) {
                Text(
                    "从${range.label}前最近的一次盘点算起",
                    color = extra.onHeroMuted,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun HeadStat(label: String, p: NetWorthPoint, modifier: Modifier) {
    val extra = AppTheme.extra
    val sym = LocalCurrency.current.symbol
    Column(modifier) {
        Text("$label · ${Dates.short(p.snapshot.at)}", color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Text(amount(sym + Money.short(p.netWorth)), color = extra.onHero, style = MaterialTheme.typography.titleSmall.merge(NumberStyle), maxLines = 1)
    }
}

/** 3月 / 半年 / 1年 / 全部: the one control this page is about. */
@Composable
private fun RangeTabs(range: ChartRange, onSelect: (ChartRange) -> Unit) {
    SegmentedControl(ChartRange.entries, range, { it.label }, onSelect, style = SegmentStyle.SOLID)
}

@Composable
private fun ChartCard(modifier: Modifier, title: String, hint: String?, content: @Composable () -> Unit) {
    SectionCard(modifier, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

/** Assets and debts of each stocktake, with the picked (or latest) one's numbers as the legend. */
@Composable
private fun BalanceCard(p: NetWorthTrend.Period, selected: Int?, onSelect: (Int?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val assets = extra.group(0)
    val debts = extra.group(3)
    val net = cs.onSurface
    val shown = selected?.let { p.points.getOrNull(it) } ?: p.end
    ChartCard(Modifier, "资产与负债", "柱子向上是资产、向下是负债，曲线是两者相减的净资产") {
        Text(
            if (selected != null) Dates.date(shown.snapshot.at) else "最近一次 · ${Dates.date(shown.snapshot.at)}",
            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
            color = cs.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp)) {
            Legend("资产", shown.assets, assets, Modifier.weight(1f))
            Legend("负债", shown.liabilities, debts, Modifier.weight(1f))
            Legend("净资产", shown.netWorth, net, Modifier.weight(1f))
        }
        BalanceBars(p.points, selected, onSelect, assets, debts, net, Modifier.fillMaxWidth().height(190.dp))
    }
}

@Composable
private fun Legend(label: String, cents: Long, color: Color, modifier: Modifier) {
    val sym = LocalCurrency.current.symbol
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(amount(sym + Money.short(cents)), style = MaterialTheme.typography.titleSmall.merge(NumberStyle), maxLines = 1)
    }
}

/**
 * Where the period's change came from: the start, what assets and debts each added, the end;
 * then the groups behind it, biggest effect first, with [GroupAvatar], animated contribution bars,
 * and an inset rounded sub-well for expanded accounts.
 */
@Composable
private fun ChangeCard(
    p: NetWorthTrend.Period,
    ledger: LedgerData?,
    groupIcons: Map<String, String>,
    onOpenAccount: (String, LongRange) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val sym = LocalCurrency.current.symbol
    val trackColor = cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)
    val rawGroups = remember(p, ledger) { ledger?.let { NetWorthTrend.groupChanges(it, p) }.orEmpty() }
    val groups = remember(rawGroups, hidden) {
        if (hidden) rawGroups.sortedBy { it.group.name } else rawGroups
    }
    var expandedGroup by rememberSaveable(p.start.snapshot.id, p.end.snapshot.id) { mutableStateOf<String?>(null) }

    SectionCard(contentPadding = PaddingValues(vertical = 16.dp)) {
        Column(Modifier.padding(horizontal = 18.dp)) {
            Text("变化来自哪里", style = MaterialTheme.typography.titleMedium)
            Text("${Dates.date(p.start.snapshot.at)} → ${Dates.date(p.end.snapshot.at)}", style = MaterialTheme.typography.bodySmall.merge(NumberStyle), color = cs.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            StepRow("期初净资产", p.start.netWorth, null)
            StepRow(if (hidden) "资产变动" else if (p.assetsChange >= 0) "资产增加" else "资产减少", p.assetsChange, p.assetsChange)
            StepRow(if (hidden) "负债变动" else if (p.debtsChange > 0) "负债增加" else if (p.debtsChange < 0) "负债减少" else "负债不变", -p.debtsChange, -p.debtsChange)
            Box(Modifier.padding(vertical = 6.dp).fillMaxWidth().height(0.65.dp).background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.08f)))
            StepRow("期末净资产", p.end.netWorth, null, strong = true)
        }
        if (groups.isNotEmpty()) {
            Text(
                "按分组",
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 4.dp),
            )
            val biggest = groups.maxOf { abs(it.effect) }.coerceAtLeast(1L)
            groups.forEachIndexed { gi, g ->
                if (gi > 0) RowDivider(startIndent = 58.dp)
                val expanded = expandedGroup == g.group.id
                val groupColor = extra.group(g.group.colorIndex)
                val turn by animateFloatAsState(
                    if (expanded) 180f else 0f,
                    if (reducedMotion) snap() else Motion.soft(),
                    label = "groupExpand",
                )
                val effectColor = if (hidden || g.effect == 0L) cs.onSurfaceVariant else extra.signed(g.effect)
                val targetBarFraction = if (hidden || g.effect == 0L) 0f else (abs(g.effect).toFloat() / biggest).coerceIn(0.03f, 1f)
                val barFraction by animateFloatAsState(
                    targetValue = targetBarFraction,
                    animationSpec = if (reducedMotion) snap() else Motion.soft(),
                    label = "contributionBar",
                )
                val groupRowSource = remember(g.group.id) { MutableInteractionSource() }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pressScale(groupRowSource, 0.99f)
                        .clickable(
                            interactionSource = groupRowSource,
                            indication = LocalIndication.current,
                            onClickLabel = if (expanded) "收起账户" else "展开账户",
                        ) {
                            expandedGroup = if (expanded) null else g.group.id
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GroupAvatar(
                            group = g.group,
                            customIconKey = groupIcons[g.group.id],
                            color = groupColor,
                            size = 30.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    g.group.name + if (g.group.isLiability) "（负债）" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                MoneyText(
                                    g.effect,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = effectColor,
                                    signed = true,
                                    fontWeight = FontWeight.SemiBold,
                                    showCurrency = true,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(Icons.Default.ExpandMore, null, Modifier.size(19.dp).rotate(turn), tint = cs.onSurfaceVariant)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(50)).background(trackColor)) {
                                    if (!hidden && barFraction > 0f) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(barFraction)
                                                .height(5.dp)
                                                .clip(RoundedCornerShape(50))
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(effectColor.copy(alpha = 0.62f), effectColor.copy(alpha = 0.90f)),
                                                    ),
                                                ),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    amount(sym + Money.short(g.start)) + " → " + amount(sym + Money.short(g.end)),
                                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                    color = cs.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = expanded && ledger != null,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    if (ledger != null) {
                        val accounts = remember(ledger, p, g.group.id, hidden) {
                            val list = NetWorthTrend.accountsInChange(ledger, p, g.group.id)
                            if (hidden) list.sortedBy { it.account.name } else list
                        }
                        val drawerShape = RoundedCornerShape(14.dp)
                        val drawerBg = if (dark) cs.surfaceContainerLowest.copy(alpha = 0.78f) else cs.surfaceContainerLow.copy(alpha = 0.92f)
                        val drawerRim = groupColor.copy(alpha = if (dark) 0.26f else 0.18f)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 10.dp)
                                .clip(drawerShape)
                                .background(drawerBg)
                                .border(0.65.dp, drawerRim, drawerShape)
                                .padding(vertical = 3.dp),
                        ) {
                            accounts.forEachIndexed { ai, change ->
                                if (ai > 0) RowDivider(startIndent = 56.dp)
                                val start = change.start?.let { amount(sym + Money.format(ledger.toDisplay(change.account.id, it))) } ?: "未计入"
                                val end = change.end?.let { amount(sym + Money.format(ledger.toDisplay(change.account.id, it))) } ?: "未计入"
                                val accountTone = if (hidden || change.effect == 0L) cs.onSurfaceVariant else extra.signed(change.effect)
                                val itemSource = remember(change.account.id) { MutableInteractionSource() }
                                ListRow(
                                    title = change.account.name,
                                    subtitle = "$start → $end",
                                    modifier = Modifier.pressScale(itemSource, 0.985f),
                                    leading = { AccountAvatar(change.account, groupColor, size = 30.dp, muted = change.account.isDisabled) },
                                    onClick = { onOpenAccount(change.account.id, p.start.snapshot.at..p.end.snapshot.at) },
                                    interactionSource = itemSource,
                                    trailing = {
                                        MoneyText(
                                            change.effect,
                                            signed = true,
                                            showCurrency = true,
                                            color = accountTone,
                                            fontWeight = FontWeight.SemiBold,
                                        )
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

/** One line of the change: a plain amount, or (with [effect]) a signed one colored by its effect. */
@Composable
private fun StepRow(label: String, cents: Long, effect: Long?, strong: Boolean = false) {
    val extra = AppTheme.extra
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        MoneyText(
            cents,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = effect?.let { if (hidden || it == 0L) cs.onSurfaceVariant else extra.signed(it) } ?: Color.Unspecified,
            signed = effect != null,
            fontWeight = if (strong) FontWeight.SemiBold else null,
            showCurrency = effect == null,
        )
    }
}

@Composable
private fun Stocktakes(all: List<NetWorthPoint>, onOpen: (String) -> Unit) {
    val extra = AppTheme.extra
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    val sym = LocalCurrency.current.symbol
    SectionCard {
        SectionHeader("全部盘点（${all.size}）")
        val desc = all.asReversed()
        desc.forEachIndexed { i, p ->
            if (i > 0) RowDivider()
            val prev = desc.getOrNull(i + 1)
            val sub = buildString {
                append("资产 ")
                append(amount(sym + Money.short(p.assets)))
                append(" · 负债 ")
                append(amount(sym + Money.short(p.liabilities)))
                p.snapshot.note?.takeIf { it.isNotBlank() }?.let {
                    append(" · ")
                    append(it)
                }
            }
            ListRow(
                title = Dates.date(p.snapshot.at),
                subtitle = sub,
                onClick = { onOpen(p.snapshot.id) },
                trailing = {
                    Column(horizontalAlignment = Alignment.End) {
                        MoneyText(p.netWorth, fontWeight = FontWeight.SemiBold, showCurrency = true)
                        prev?.let {
                            val d = p.netWorth - it.netWorth
                            MoneyText(
                                d,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (hidden || d == 0L) cs.onSurfaceVariant else extra.signed(d),
                                signed = true,
                            )
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun EmptyTrend(onNewStocktake: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val badgeShape = RoundedCornerShape(20.dp)
    SectionCard(contentPadding = PaddingValues(28.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(60.dp)
                    .clip(badgeShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                cs.primary.copy(alpha = if (dark) 0.28f else 0.18f),
                                cs.primary.copy(alpha = if (dark) 0.12f else 0.07f),
                            ),
                        ),
                    )
                    .border(0.75.dp, cs.primary.copy(alpha = 0.30f), badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Checklist, null, tint = cs.primary, modifier = Modifier.size(30.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("还没有盘点", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "净值曲线只在盘点时记点：每次盘点记下当时所有账户的余额，连起来就是这里的走势。",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            PrimaryActionButton(Icons.Rounded.Checklist, "开始盘点", onNewStocktake)
        }
    }
}
