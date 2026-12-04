package com.assetboard.ui.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthTrend
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.amount
import com.assetboard.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LiveChangeSheet(ledger: LedgerData, onOpenAccount: (String) -> Unit, onDismiss: () -> Unit) {
    val change = remember(ledger) { NetWorthTrend.liveChange(ledger) }
    if (change == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    BalanceChangeSheet(ledger, change, "较上次盘点的变化",
        Dates.dateTime(change.baseline.snapshot.at) + " 盘点 → 当前账面余额", onOpenAccount, onDismiss)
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
) {
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    val rows = remember(change, hidden) { if (hidden) change.accounts.sortedBy { it.account.name } else change.accounts }
    GlassSheet(onDismissRequest = onDismiss) {
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 12.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(interval, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    MoneyText(change.effect, signed = true, style = MaterialTheme.typography.headlineMedium)
                    Text("净资产 " + amount(Money.format(change.baseline.netWorth)) + " → " + amount(Money.format(change.current)),
                        style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            if (rows.isEmpty()) item {
                Text("各账户的余额和统计范围均与上次盘点一致。", modifier = Modifier.padding(20.dp), color = cs.onSurfaceVariant)
            }
            items(rows, key = { it.account.id }) { row ->
                val id = row.account.id
                val from = row.start?.let { amount(Money.format(ledger.toDisplay(id, it))) } ?: "未计入"
                val to = row.end?.let { amount(Money.format(ledger.toDisplay(id, it))) } ?: "未计入"
                val label = when {
                    row.start == null -> "新增计入"
                    row.end == null -> "移出统计"
                    ledger.isLiability(id) -> "欠款"
                    else -> "余额"
                }
                ListRow(
                    title = row.account.name, subtitle = "$label · $from → $to",
                    onClick = { onOpenAccount(id) },
                    trailing = { MoneyText(row.effect, signed = true, color = if (hidden) cs.onSurface else AppTheme.extra.signed(row.effect)) },
                )
            }
            item { TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("完成") } }
        }
    }
}
