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
    val change = receipt?.change
    val hidden = LocalHideAmounts.current
    var details by remember(snapshotId) { mutableStateOf(false) }
    val message = when {
        receipt == null -> "盘点已保存"
        change == null -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存，作为比较起点"
        hidden -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存，金额已隐藏"
        else -> "${Dates.date(receipt.point.snapshot.at)} 盘点已保存 · 较前次 ${Money.format(change.effect, signed = true)}"
    }
    if (details && receipt != null && change != null) {
        BalanceChangeSheet(saved, change, "本次盘点变化",
            Dates.dateTime(change.baseline.snapshot.at) + " → " + Dates.dateTime(receipt.point.snapshot.at),
            onOpenAccount = { id ->
                onDismiss()
                onOpenAccount(id, change.baseline.snapshot.at..receipt.point.snapshot.at)
            }, onDismiss = onDismiss)
    } else {
        LaunchedEffect(snapshotId, message) {
            val result = snackbar.showSnackbar(message, actionLabel = change?.let { "明细" }, duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) details = true else onDismiss()
        }
    }
}
