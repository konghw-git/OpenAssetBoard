package com.assetboard.ui.stocktake

import android.database.sqlite.SQLiteException
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.NetWorthTrend
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.overview.BalanceChangeSheet

/** The save has already succeeded. Read the committed snapshot even if Room's flow hasn't refreshed yet. */
@Composable
internal fun StocktakeReceiptNotice(
    snapshotId: String,
    snackbar: SnackbarHostState,
    onOpenAccount: (String, LongRange) -> Unit,
    onDismiss: () -> Unit,
) {
    val repository = LocalContainer.current.repository
    val ledger by produceState<LedgerData?>(null, repository, snapshotId) {
        try {
            value = repository.loadOnce()
        } catch (_: SQLiteException) {
            snackbar.showSnackbar("盘点已保存")
            onDismiss()
        }
    }
    val saved = ledger ?: return
    val receipt = remember(saved, snapshotId) { NetWorthTrend.stocktakeReceipt(saved, snapshotId) }
    val comparisons = remember(saved, snapshotId) { NetWorthTrend.snapshotComparisons(saved, snapshotId) }
    val primaryComparison = comparisons.firstOrNull()
    val activeChange = primaryComparison?.change ?: receipt?.change
    val hidden = LocalHideAmounts.current
    var details by remember(snapshotId) { mutableStateOf(false) }

    val message = when {
        receipt == null -> "盘点已保存"
        activeChange == null -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存，作为比较起点"
        hidden -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存，金额已隐藏"
        primaryComparison != null -> {
            val label = if (primaryComparison.exactAnchor) {
                primaryComparison.period.label
            } else {
                "较 ${Dates.short(primaryComparison.change.baseline.snapshot.at)}"
            }
            "${Dates.date(receipt.point.snapshot.at)} 盘点已保存 · $label ${Money.format(primaryComparison.effect, signed = true)}"
        }
        else -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存 · 较前次 ${Money.format(activeChange.effect, signed = true)}"
    }

    if (details && receipt != null && activeChange != null) {
        val periods = remember(comparisons, receipt) {
            if (comparisons.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    comparisons.forEach { comp ->
                        add(comp.period.shortLabel to comp.change)
                    }
                    val prev = receipt.change
                    if (prev != null && comparisons.none { it.change.baseline.snapshot.id == prev.baseline.snapshot.id }) {
                        add("较前次" to prev)
                    }
                }
            }
        }
        val endLabel = Dates.dateTime(receipt.point.snapshot.at)
        BalanceChangeSheet(
            ledger = saved,
            change = activeChange,
            title = "本次盘点变化",
            interval = Dates.dateTime(activeChange.baseline.snapshot.at) + " → " + endLabel,
            onOpenAccount = { id ->
                details = false
                onDismiss()
                onOpenAccount(id, activeChange.baseline.snapshot.at..receipt.point.snapshot.at)
            },
            onDismiss = {
                details = false
                onDismiss()
            },
            periods = periods,
            endLabel = endLabel,
            onOpenAccountForChange = { id, chosen ->
                details = false
                onDismiss()
                onOpenAccount(id, chosen.baseline.snapshot.at..receipt.point.snapshot.at)
            },
        )
    } else {
        LaunchedEffect(snapshotId, message) {
            val result = snackbar.showSnackbar(message, actionLabel = activeChange?.let { "明细" }, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) details = true else onDismiss()
        }
    }
}
