package com.assetboard.ui.bill

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.newId
import com.assetboard.domain.Bills
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** Keep the expression as entered, including a trailing operator that cannot be saved yet. */
@Serializable
internal data class BillForm(
    val id: String,
    val income: Boolean,
    val expenseCategory: String,
    val incomeCategory: String,
    val input: String,
    val note: String,
    val date: String,
    val accountId: String?,
    val accountPicked: Boolean,
) {
    fun at(now: Long, existing: MoneyFlow?): Long {
        val day = LocalDate.parse(date)
        return if (existing != null && Dates.localDate(existing.at) == day) existing.at
        else Bills.at(day, now, existing?.at ?: now)
    }

    companion object {
        fun initial(ledger: LedgerData, existing: MoneyFlow?, day: LocalDate, preset: String?, lastAccount: String?): BillForm {
            val allowedPreset = preset?.takeIf { id -> Bills.usableAccounts(ledger).any { it.id == id } }
            fun category(income: Boolean): String {
                val kind = if (income) FlowKind.INCOME else FlowKind.EXPENSE
                return existing?.takeIf { it.kind == kind }?.let { Bills.category(it).key }
                    ?: Bills.recentCategories(ledger.flows, income).firstOrNull() ?: Bills.categories(income).first().key
            }
            return BillForm(
                id = existing?.id ?: newId(), income = existing?.kind == FlowKind.INCOME,
                expenseCategory = category(false), incomeCategory = category(true),
                input = existing?.let { Money.toInput(it.amount).removeSuffix(".00") }.orEmpty(),
                note = existing?.note.orEmpty(), date = (existing?.at?.let(Dates::localDate) ?: day).toString(),
                accountId = existing?.let(Bills::accountOf) ?: allowedPreset ?: Bills.suggestAccount(ledger, lastAccount),
                accountPicked = existing != null || allowedPreset != null,
            )
        }
    }
}

@Serializable
internal data class SavedBillDraft(val epoch: Long, val form: BillForm, val sourceChange: String?)

internal class BillEditor(
    initial: BillForm,
    draft: SavedBillDraft?,
    val sourceChanged: Boolean,
    private val persist: (BillForm?) -> Unit,
) {
    private var baseline = initial.copy(id = draft?.form?.id ?: initial.id)
    var form by mutableStateOf(draft?.form ?: baseline)
        private set
    var resumed by mutableStateOf(draft != null)
        private set

    fun update(next: BillForm) {
        if (form == next) return
        form = next
        // Picking the preselected account explicitly changes the next suggestion, but on its
        // own it does not represent a receipt the user would expect to recover.
        val dirty = form != baseline.copy(accountPicked = form.accountPicked)
        if (!dirty) resumed = false
        persist(form.takeIf { dirty })
    }

    fun discard() {
        persist(null)
        form = baseline
        resumed = false
    }

    fun nextBill() {
        baseline = form.copy(id = newId(), input = "", note = "")
        form = baseline
        resumed = false
    }
}
