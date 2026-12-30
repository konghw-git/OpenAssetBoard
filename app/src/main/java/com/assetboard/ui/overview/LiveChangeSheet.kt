package com.assetboard.ui.overview

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthTrend
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlin.math.abs

private data class PeriodTab(
    val key: String,
    val shortLabel: String,
    val change: NetWorthTrend.BalanceChange,
    val interval: String,
    val changeRatio: Double?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveChangeSheet(
    ledger: LedgerData,
    initialPeriodKey: String? = null,
    onOpenAccount: (String) -> Unit,
    onOpenAccountWithPeriod: ((String, LongRange) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val now = AppClock.millis()
    val today = Dates.localDate(now)
    val comparisons = remember(ledger, today) { NetWorthTrend.liveComparisons(ledger, now) }
    val liveLast = remember(ledger) { NetWorthTrend.liveChange(ledger) }
    if (comparisons.isEmpty()) {
        if (liveLast == null) {
            LaunchedEffect(Unit) { onDismiss() }
            return
        }
        BalanceChangeSheet(
            ledger = ledger,
            change = liveLast,
            title = "较上次盘点的变化",
            interval = Dates.dateTime(liveLast.baseline.snapshot.at) + " 盘点 → 当前账面余额",
            onOpenAccount = onOpenAccount,
            onOpenAccountForChange = { id, chosen ->
                val period = chosen.baseline.snapshot.at..AppClock.millis()
                if (onOpenAccountWithPeriod != null) onOpenAccountWithPeriod(id, period) else onOpenAccount(id)
            },
            onDismiss = onDismiss,
        )
        return
    }
    val tabs = remember(comparisons, liveLast) {
        buildList {
            comparisons.forEach { comp ->
                add(
                    PeriodTab(
                        key = comp.period.key,
                        shortLabel = comp.period.shortLabel,
                        change = comp.change,
                        interval = Dates.dateTime(comp.change.baseline.snapshot.at) + " 盘点 → 当前账面余额",
                        changeRatio = comp.changeRatio,
                    ),
                )
            }
            if (liveLast != null && comparisons.none { it.change.baseline.snapshot.id == liveLast.baseline.snapshot.id }) {
                add(
                    PeriodTab(
                        key = "last",
                        shortLabel = "上次盘点",
                        change = liveLast,
                        interval = Dates.dateTime(liveLast.baseline.snapshot.at) + " 盘点 → 当前账面余额",
                        changeRatio = if (liveLast.baseline.netWorth <= 0L) null else liveLast.effect.toDouble() / liveLast.baseline.netWorth,
                    ),
                )
            }
        }
    }
    PeriodChangeSheet(
        ledger = ledger,
        tabs = tabs,
        initialKey = initialPeriodKey,
        title = "资产变化对比",
        onOpenAccount = { id, chosen ->
            val period = chosen.baseline.snapshot.at..AppClock.millis()
            if (onOpenAccountWithPeriod != null) onOpenAccountWithPeriod(id, period) else onOpenAccount(id)
        },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BalanceChangeSheet(
    ledger: LedgerData,
    change: NetWorthTrend.BalanceChange,
    title: String,
    interval: String,
    onOpenAccount: (String) -> Unit,
    onDismiss: () -> Unit,
    periods: List<Pair<String, NetWorthTrend.BalanceChange>> = emptyList(),
    endLabel: String? = null,
    onOpenAccountForChange: ((String, NetWorthTrend.BalanceChange) -> Unit)? = null,
) {
    val tabs = remember(periods, change, interval, endLabel) {
        if (periods.isNotEmpty()) {
            periods.mapIndexed { idx, (label, itemChange) ->
                val ratio = if (itemChange.baseline.netWorth <= 0L) null else itemChange.effect.toDouble() / itemChange.baseline.netWorth
                val itemInterval = when {
                    endLabel != null -> Dates.dateTime(itemChange.baseline.snapshot.at) + " → " + endLabel
                    idx == 0 -> interval
                    else -> Dates.dateTime(itemChange.baseline.snapshot.at) + " 盘点 → 当前账面余额"
                }
                PeriodTab(
                    key = "p-$idx-${itemChange.baseline.snapshot.id}",
                    shortLabel = label,
                    change = itemChange,
                    interval = itemInterval,
                    changeRatio = ratio,
                )
            }
        } else {
            val ratio = if (change.baseline.netWorth <= 0L) null else change.effect.toDouble() / change.baseline.netWorth
            listOf(
                PeriodTab(
                    key = "single-${change.baseline.snapshot.id}",
                    shortLabel = "",
                    change = change,
                    interval = interval,
                    changeRatio = ratio,
                ),
            )
        }
    }
    PeriodChangeSheet(
        ledger = ledger,
        tabs = tabs,
        initialKey = tabs.first().key,
        title = title,
        onOpenAccount = { id, chosen ->
            if (onOpenAccountForChange != null) onOpenAccountForChange(id, chosen) else onOpenAccount(id)
        },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodChangeSheet(
    ledger: LedgerData,
    tabs: List<PeriodTab>,
    initialKey: String?,
    title: String,
    onOpenAccount: (String, NetWorthTrend.BalanceChange) -> Unit,
    onDismiss: () -> Unit,
) {
    if (tabs.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current

    var selectedKey by rememberSaveable(initialKey) {
        mutableStateOf(tabs.firstOrNull { it.key == initialKey }?.key ?: tabs.first().key)
    }
    val activeTab = tabs.firstOrNull { it.key == selectedKey } ?: tabs.first()
    val activeChange = activeTab.change
    val rows = remember(activeChange, hidden) {
        if (hidden) activeChange.accounts.sortedBy { it.account.name } else activeChange.accounts
    }
    val deltaColor = if (hidden || activeChange.effect == 0L) cs.onSurface else extra.signed(activeChange.effect)

    GlassSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant)
                    }
                }
            }

            if (tabs.size > 1) {
                item(key = "period-strip") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(tabs, key = { it.key }) { tab ->
                            val isSelected = tab.key == activeTab.key
                            val effect = tab.change.effect
                            val tabTone = if (hidden || effect == 0L) cs.onSurface else extra.signed(effect)
                            val cardShape = RoundedCornerShape(14.dp)
                            val cardFill = if (isSelected) {
                                cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)
                            } else {
                                cs.surfaceContainerHigh.copy(alpha = if (dark) 0.55f else 0.55f)
                            }
                            val cardBorder = if (isSelected) {
                                cs.primary.copy(alpha = if (dark) 0.72f else 0.60f)
                            } else {
                                cs.outlineVariant.copy(alpha = 0.65f)
                            }
                            val source = remember { MutableInteractionSource() }
                            val compactDelta = if (hidden) {
                                MASKED
                            } else {
                                val sign = when {
                                    effect > 0L -> "+"
                                    effect < 0L -> "-"
                                    else -> ""
                                }
                                "$sign${currency.symbol}${Money.short(abs(effect))}"
                            }
                            Column(
                                modifier = Modifier
                                    .widthIn(min = 86.dp)
                                    .pressScale(source, 0.96f)
                                    .clip(cardShape)
                                    .background(cardFill)
                                    .border(if (isSelected) 1.2.dp else 0.75.dp, cardBorder, cardShape)
                                    .clickable(
                                        interactionSource = source,
                                        indication = LocalIndication.current,
                                        role = Role.Tab,
                                    ) { selectedKey = tab.key }
                                    .semantics { selected = isSelected }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = tab.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                Text(
                                    text = compactDelta,
                                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = tabTone,
                                    maxLines = 1,
                                )
                                if (!hidden && tab.changeRatio != null) {
                                    Text(
                                        text = NetWorthTrend.formatRatio(tab.changeRatio, effect),
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = if (effect == 0L) cs.onSurfaceVariant else tabTone.copy(alpha = 0.85f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "summary") {
                val summaryShape = RoundedCornerShape(18.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .clip(summaryShape)
                        .background(cs.surfaceContainerHigh.copy(alpha = if (dark) 0.55f else 0.50f))
                        .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.65f), summaryShape)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        activeTab.interval,
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        MoneyText(
                            cents = activeChange.effect,
                            signed = true,
                            showCurrency = true,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = deltaColor,
                        )
                        if (!hidden && activeTab.changeRatio != null) {
                            Pill(
                                text = NetWorthTrend.formatRatio(activeTab.changeRatio, activeChange.effect),
                                color = if (activeChange.effect == 0L) cs.onSurfaceVariant else deltaColor,
                            )
                        }
                    }
                    val sym = if (hidden) "" else currency.symbol
                    Text(
                        text = "净资产 $sym${amount(Money.format(activeChange.baseline.netWorth))} → $sym${amount(Money.format(activeChange.current))}",
                        style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            item(key = "accounts") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (rows.isNotEmpty()) {
                        Text(
                            "变动账户 · ${rows.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    }
                    SectionCard(contentPadding = PaddingValues(0.dp)) {
                        if (rows.isEmpty()) {
                            Text(
                                "与该基准盘点相比，各账户余额均无变化。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                            )
                        } else {
                            rows.forEachIndexed { index, row ->
                                if (index > 0) RowDivider(startIndent = 56.dp)
                                val id = row.account.id
                                val colorIndex = ledger.groupById[row.account.groupId]?.colorIndex ?: 0
                                val from = row.start?.let { amount(Money.format(ledger.toDisplay(id, it))) } ?: "未计入"
                                val to = row.end?.let { amount(Money.format(ledger.toDisplay(id, it))) } ?: "未计入"
                                val label = when {
                                    row.start == null -> "新增计入"
                                    row.end == null -> "移出统计"
                                    ledger.isLiability(id) -> "欠款"
                                    else -> "余额"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenAccount(id, activeChange) }
                                        .heightIn(min = 52.dp)
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AccountAvatar(row.account, extra.group(colorIndex), size = 30.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            row.account.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "$label · $from → $to",
                                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                            color = cs.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    MoneyText(
                                        cents = row.effect,
                                        signed = true,
                                        showCurrency = true,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (hidden || row.effect == 0L) cs.onSurface else extra.signed(row.effect),
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        null,
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "done") {
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.primaryContainer,
                        contentColor = cs.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .heightIn(min = 48.dp),
                ) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
