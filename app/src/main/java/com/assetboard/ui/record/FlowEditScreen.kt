package com.assetboard.ui.record

import com.assetboard.domain.AppClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.data.FeeOn
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.data.newId
import com.assetboard.domain.Bills
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.CalcKeys
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

class FlowEditViewModel(
    private val container: AppContainer,
    private val contextAccountId: String?,
    private val flowId: String?,
    initialKind: String?,
) : ActionViewModel(container) {
    private val repo = container.repository

    var loaded by mutableStateOf(false)
    var accounts by mutableStateOf<List<Account>>(emptyList())
    var kind by mutableStateOf(runCatching { FlowKind.valueOf(initialKind ?: "") }.getOrDefault(FlowKind.TRANSFER))
    var fromId by mutableStateOf<String?>(null)
    var toId by mutableStateOf<String?>(null)
    var amountInput by mutableStateOf("")
    var feeInput by mutableStateOf("")
    var feeOn by mutableStateOf(kind.defaultFeeOn)
    var category by mutableStateOf<String?>(null)
    var at by mutableStateOf(AppClock.millis())
    var note by mutableStateOf("")
    private var createdAt: Long? = null
    private var ledger: LedgerData? = null
    private var originalFlow: MoneyFlow? = null

    private var initialKindSnap = kind
    private var initialFromSnap: String? = null
    private var initialToSnap: String? = null
    private var initialAmountSnap = ""
    private var initialFeeSnap = ""
    private var initialFeeOnSnap = feeOn
    private var initialCategorySnap: String? = null
    private var initialAtSnap = at
    private var initialNoteSnap = ""
    private var savedExit by mutableStateOf(false)

    init {
        viewModelScope.launch {
            val l = repo.ledger.filterNotNull().first()
            ledger = l
            val f = flowId?.let { id -> l.flows.firstOrNull { it.id == id } }
            if (f != null) {
                originalFlow = f
                kind = f.kind
                fromId = f.fromAccountId
                toId = f.toAccountId
                amountInput = Money.toInput(f.amount)
                feeInput = if (f.fee > 0) Money.toInput(f.fee) else ""
                feeOn = f.feeOn
                category = f.category
                at = f.at
                note = f.note.orEmpty()
                createdAt = f.createdAt
            } else {
                applyKind(kind)
            }
            accounts = l.accounts.filter { !it.isDisabled || it.id == fromId || it.id == toId || it.id == contextAccountId }
            initialKindSnap = kind
            initialFromSnap = fromId
            initialToSnap = toId
            initialAmountSnap = amountInput
            initialFeeSnap = feeInput
            initialFeeOnSnap = feeOn
            initialCategorySnap = category
            initialAtSnap = at
            initialNoteSnap = note
            loaded = true
        }
    }

    val isNew: Boolean get() = flowId == null

    val isDirty: Boolean
        get() {
            if (!loaded || saving || savedExit) return false
            return kind != initialKindSnap ||
                fromId != initialFromSnap ||
                toId != initialToSnap ||
                amountInput != initialAmountSnap ||
                feeInput != initialFeeSnap ||
                feeOn != initialFeeOnSnap ||
                category != initialCategorySnap ||
                at != initialAtSnap ||
                note != initialNoteSnap
        }

    fun account(id: String?): Account? = id?.let { i -> accounts.firstOrNull { it.id == i } }

    private fun isLiability(a: Account) = ledger?.isLiability(a.id) == true

    /**
     * Puts the relevant account on the side the kind implies and preserves existing amount/time/note,
     * allowing lossless conversion between ordinary bills (EXPENSE/INCOME) and EXTERNAL_IN/EXTERNAL_OUT/TRANSFER.
     */
    fun applyKind(k: FlowKind) {
        kind = k
        feeOn = k.defaultFeeOn
        val custom = repo.billCategories.value
        if (!isNew) {
            when (k) {
                FlowKind.EXPENSE -> {
                    val active = fromId ?: toId ?: contextAccountId ?: ledger?.let { Bills.suggestAccount(it, null) }
                    fromId = active
                    toId = null
                    feeInput = ""
                    val validCats = Bills.categories(false, custom)
                    if (category == null || validCats.none { it.key == Bills.baseCategoryKey(category) }) {
                        category = validCats.first().key
                    } else {
                        category = Bills.baseCategoryKey(category)
                    }
                }
                FlowKind.INCOME -> {
                    val active = toId ?: fromId ?: contextAccountId ?: ledger?.let { Bills.suggestAccount(it, null) }
                    toId = active
                    fromId = null
                    feeInput = ""
                    val validCats = Bills.categories(true, custom)
                    val base = Bills.baseCategoryKey(category)
                    if (base == null || validCats.none { it.key == base }) {
                        category = validCats.first().key
                    }
                }
                FlowKind.EXTERNAL_IN -> {
                    toId = toId ?: fromId ?: contextAccountId
                    fromId = null
                    category = null
                }
                FlowKind.EXTERNAL_OUT -> {
                    fromId = fromId ?: toId ?: contextAccountId
                    toId = null
                    category = null
                }
                else -> {
                    category = null
                    if (fromId == null && toId != null) {
                        val anchor = ledger?.accountById?.get(toId)
                        fromId = anchor?.let { suggestCounterpart(k, it) }
                    } else if (toId == null && fromId != null) {
                        val anchor = ledger?.accountById?.get(fromId)
                        toId = anchor?.let { suggestCounterpart(k, it) }
                    }
                }
            }
            return
        }
        if (k.isBill) {
            val defaultCat = Bills.categories(k == FlowKind.INCOME, custom).first().key
            category = defaultCat
            feeInput = ""
        } else {
            category = null
        }
        val x = (contextAccountId ?: fromId ?: toId)?.let { ledger?.accountById?.get(it) }
            ?: if (k.isBill) ledger?.let { l -> Bills.suggestAccount(l, null)?.let { l.accountById[it] } } else null
        if (x == null) return
        val other = listOf(fromId, toId).firstOrNull { it != null && it != x.id }
        val xOnFrom = when (k) {
            FlowKind.BUY -> !x.isInvestment
            FlowKind.SELL, FlowKind.DIVIDEND -> x.isInvestment
            FlowKind.TRANSFER, FlowKind.EXTERNAL_OUT, FlowKind.EXPENSE -> true
            FlowKind.REPAY -> !isLiability(x)
            FlowKind.BORROW -> isLiability(x)
            FlowKind.EXTERNAL_IN, FlowKind.INCOME -> false
        }
        val otherSide = when (k) {
            FlowKind.EXTERNAL_IN, FlowKind.EXTERNAL_OUT, FlowKind.EXPENSE, FlowKind.INCOME -> null
            else -> other ?: suggestCounterpart(k, x)
        }
        if (xOnFrom) { fromId = x.id; toId = otherSide } else { toId = x.id; fromId = otherSide }
    }

    /** A sensible other side so two-account flows never default to "outside the app". */
    private fun suggestCounterpart(k: FlowKind, x: Account): String? {
        val l = ledger ?: return null
        val candidates = l.accounts.filter { !it.isDisabled && it.id != x.id }
        fun cash() = candidates.filter { !it.isInvestment && !l.isLiability(it.id) }.maxByOrNull { l.currentBalance(it.id) }
        fun investment() = candidates.filter { it.isInvestment }.maxByOrNull { l.currentBalance(it.id) }
        fun debt() = candidates.filter { l.isLiability(it.id) }.minByOrNull { l.currentBalance(it.id) }
        val pick = when (k) {
            FlowKind.BUY, FlowKind.SELL, FlowKind.DIVIDEND -> if (x.isInvestment) cash() else investment()
            FlowKind.REPAY, FlowKind.BORROW -> if (l.isLiability(x.id)) cash() else debt()
            else -> cash()
        }
        return pick?.id
    }

    fun swap() {
        val f = fromId
        fromId = toId
        toId = f
    }

    /** A second tap while the first is still writing would record the same flow twice. */
    var saving by mutableStateOf(false)
        private set

    fun save(onDone: () -> Unit) {
        if (saving) return
        saving = true
        action(onSuccess = { savedExit = true; onDone() }, onFailure = { saving = false }) {
            val amount = Money.parse(amountInput) ?: throw LedgerException("金额格式不对")
            val fee = if (kind.isBill || feeInput.isBlank()) 0L else Money.parse(feeInput) ?: throw LedgerException("手续费格式不对")
            val resolvedCategory = if (kind.isBill) {
                category ?: Bills.categories(kind == FlowKind.INCOME, repo.billCategories.value).first().key
            } else null
            repo.saveFlow(
                MoneyFlow(
                    id = flowId ?: newId(),
                    kind = kind,
                    fromAccountId = if (kind == FlowKind.INCOME) null else fromId,
                    toAccountId = if (kind == FlowKind.EXPENSE) null else toId,
                    amount = amount,
                    fee = fee,
                    feeOn = if (kind.isBill) kind.defaultFeeOn else feeOn,
                    at = at,
                    note = note.ifBlank { null },
                    createdAt = createdAt ?: AppClock.millis(),
                    category = resolvedCategory,
                ),
            )
        }
    }

    fun delete(onDeletedWithUndo: ((MoneyFlow) -> Unit)?, onDone: () -> Unit) {
        val id = flowId ?: return
        action({ savedExit = true; onDone() }) {
            val deleted = repo.deleteFlow(id) ?: originalFlow
            if (deleted != null) {
                if (onDeletedWithUndo != null) onDeletedWithUndo(deleted)
                else repo.offerFlowUndo(deleted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlowEditScreen(
    accountId: String?,
    flowId: String?,
    initialKind: String?,
    onBack: () -> Unit,
    onDeletedWithUndo: ((MoneyFlow) -> Unit)? = null,
) {
    val container = LocalContainer.current
    val vm: FlowEditViewModel = viewModel(key = "flow-$accountId-$flowId-$initialKind") { FlowEditViewModel(container, accountId, flowId, initialKind) }
    val customCategories by container.repository.billCategories.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val groupColor: (Account) -> Int = { a -> container.repository.ledger.value?.groupById?.get(a.groupId)?.colorIndex ?: 0 }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingKind by rememberSaveable { mutableStateOf(false) }
    var pickingCategory by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var amountFocused by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var discardDialog by rememberSaveable { mutableStateOf(false) }

    val requestBack = { if (vm.isDirty) discardDialog = true else onBack() }
    BackHandler(enabled = vm.isDirty && !discardDialog) { discardDialog = true }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "记一笔" + vm.kind.label else "编辑流水") },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", requestBack) },
                actions = {
                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { vm.save(onBack) },
                        enabled = vm.loaded && !vm.saving,
                        shape = RoundedCornerShape(50),
                        interactionSource = saveSource,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp).heightIn(min = 36.dp).pressScale(saveSource, 0.96f),
                    ) {
                        Text("保存", style = MaterialTheme.typography.labelLarge)
                    }
                },
                colors = glassBarColors(),
            )
        },
    ) { padding ->
        if (!vm.loaded) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@GlassScaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScrollWithIndicator(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                ListRow(
                    title = "流水类型",
                    trailing = { Text(vm.kind.label, style = MaterialTheme.typography.bodyLarge, color = cs.primary, fontWeight = FontWeight.SemiBold) },
                    onClick = { pickingKind = true },
                )
                if (vm.kind.isBill) {
                    val activeCat = Bills.category(vm.category, vm.kind == FlowKind.INCOME, customCategories)
                    ListRow(
                        title = "记账分类",
                        trailing = { Text(activeCat.label, style = MaterialTheme.typography.bodyLarge, color = cs.primary, fontWeight = FontWeight.Medium) },
                        onClick = { pickingCategory = true },
                    )
                }
            }
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                val fromAccount = vm.account(vm.fromId)
                val toAccount = vm.account(vm.toId)
                if (vm.kind == FlowKind.EXPENSE) {
                    AccountSelectField(
                        label = "付款账户",
                        account = fromAccount,
                        tint = fromAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                        onClick = { picking = "from" },
                    )
                } else if (vm.kind == FlowKind.INCOME) {
                    AccountSelectField(
                        label = "收款账户",
                        account = toAccount,
                        tint = toAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                        onClick = { picking = "to" },
                    )
                } else {
                    AccountSelectField(
                        label = "转出",
                        account = fromAccount,
                        tint = fromAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                        onClick = { picking = "from" },
                    )
                    Box(Modifier.fillMaxWidth().padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                        IconButton(onClick = vm::swap) {
                            Icon(Icons.Default.SwapVert, "交换转出和转入", tint = cs.primary)
                        }
                    }
                    AccountSelectField(
                        label = "转入",
                        account = toAccount,
                        tint = toAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                        onClick = { picking = "to" },
                    )
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    vm.amountInput,
                    { vm.amountInput = it },
                    label = { Text(if (vm.kind.isBill) "金额" else "金额（转出方付出）") },
                    prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.titleLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                    singleLine = true,
                    isError = vm.amountInput.isNotEmpty() && Money.parse(vm.amountInput) == null,
                    textStyle = MaterialTheme.typography.headlineSmall.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { amountFocused = it.hasFocus },
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                if (amountFocused) CalcKeys(vm.amountInput, { vm.amountInput = it }, Modifier.padding(top = AppTheme.spacing.sm))
                if (!vm.kind.isBill) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        vm.feeInput,
                        { vm.feeInput = it },
                        label = { Text("手续费") },
                        prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                        placeholder = { Text("0") },
                        singleLine = true,
                        isError = vm.feeInput.isNotEmpty() && Money.parse(vm.feeInput) == null,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
                val fee = if (vm.kind.isBill) 0L else Money.parse(vm.feeInput) ?: 0L
                if (!vm.kind.isBill && fee > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text("手续费算谁的成本", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    SegmentedControl(listOf(FeeOn.FROM, FeeOn.TO), vm.feeOn, { if (it == FeeOn.FROM) "转出方" else "转入方" }, { vm.feeOn = it })
                    Text(
                        "只影响投资账户的累计盈亏：申购费算基金的，赎回费也算基金的。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                val parsedAmount = Money.parse(vm.amountInput)
                if (parsedAmount != null && parsedAmount > 0) {
                    Spacer(Modifier.height(12.dp))
                    val fromPart = fromAccount?.let { "${it.name} −${amount(currency.symbol + Money.format(parsedAmount))}" }
                    val toPart = toAccount?.let { "${it.name} +${amount(currency.symbol + Money.format(parsedAmount - fee))}" }
                    val previewText = listOfNotNull(fromPart, toPart).joinToString("  →  ")
                    if (previewText.isNotEmpty()) {
                        val previewShape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(previewShape)
                                .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.08f))
                                .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.34f else 0.22f), previewShape)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Dot(cs.primary, 7.dp)
                            Text(
                                previewText,
                                style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                                color = cs.primary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    SelectField(
                        label = "日期",
                        value = Dates.date(vm.at),
                        onClick = { pickingDate = true },
                        modifier = Modifier.weight(1f),
                        icon = { Icon(Icons.Default.CalendarMonth, null) },
                    )
                    SelectField(
                        label = "具体时刻",
                        value = Dates.time(vm.at),
                        onClick = { pickingTime = true },
                        modifier = Modifier.weight(0.68f),
                        icon = { Icon(Icons.Outlined.AccessTime, null) },
                    )
                }
                Text(
                    "历史日期默认保留当前时刻，避开当天 23:59:59 的盘点点；可点选具体时刻精确微调",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
                )
                OutlinedTextField(vm.note, { vm.note = it }, label = { Text("备注") }, modifier = Modifier.fillMaxWidth(), shape = FieldShape, colors = glassFieldColors())
            }
            if (!vm.isNew) {
                SectionCard {
                    ListRow(
                        title = "删除这笔流水",
                        onClick = { confirmDelete = true },
                        chevron = false,
                        trailing = { Text("删除", color = cs.error, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
        }
    }

    if (pickingKind) {
        ListPickerDialog(
            title = "流水类型",
            items = FlowKind.entries,
            label = { it.label },
            subtitle = { k ->
                when {
                    k == vm.kind -> "当前类型"
                    k == FlowKind.EXPENSE -> "普通记账支出（计入月度账单）"
                    k == FlowKind.INCOME -> "普通记账收入（计入月度账单）"
                    k == FlowKind.EXTERNAL_IN -> "不计入日常账单的资金流入"
                    k == FlowKind.EXTERNAL_OUT -> "不计入日常账单的资金流出"
                    k == FlowKind.TRANSFER -> "内部账户之间划转"
                    else -> null
                }
            },
            selected = { it == vm.kind },
            onPick = { vm.applyKind(it); pickingKind = false },
            onDismiss = { pickingKind = false },
        )
    }
    if (pickingCategory && vm.kind.isBill) {
        val cats = Bills.categories(vm.kind == FlowKind.INCOME, customCategories)
        ListPickerDialog(
            title = "选择分类",
            items = cats,
            label = { it.label },
            selected = { it.key == Bills.baseCategoryKey(vm.category) },
            onPick = { c -> vm.category = c.key; pickingCategory = false },
            onDismiss = { pickingCategory = false },
        )
    }
    picking?.let { side ->
        val options: List<Account?> = if (vm.kind.isBill) vm.accounts else listOf<Account?>(null) + vm.accounts
        ListPickerDialog(
            title = if (side == "from") "转出账户" else "转入账户",
            items = options,
            label = { it?.name ?: "外部（app 之外）" },
            subtitle = { it?.purpose ?: if (it == null) "工资、消费等 app 不记录的去处" else null },
            leading = { a -> if (a != null) AccountAvatar(a, extra.group(groupColor(a)), size = 32.dp) },
            onPick = { a ->
                if (side == "from") vm.fromId = a?.id else vm.toId = a?.id
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    if (pickingDate) {
        DatePickDialog(
            initial = Dates.localDate(vm.at),
            maxDate = AppClock.today(),
            onDismiss = { pickingDate = false },
            onPick = { pickedDate ->
                pickingDate = false
                vm.at = Dates.flowPickedAt(pickedDate, AppClock.millis(), vm.at)
            },
        )
    }
    if (pickingTime) {
        val localTime = remember(vm.at) { Instant.ofEpochMilli(vm.at).atZone(ZoneId.systemDefault()).toLocalTime() }
        val timeState = rememberTimePickerState(
            initialHour = localTime.hour,
            initialMinute = localTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text("选择具体时刻") },
            text = {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TimePicker(state = timeState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.at = Dates.withTime(vm.at, timeState.hour, timeState.minute)
                        pickingTime = false
                    },
                ) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text("取消") }
            },
        )
    }
    if (discardDialog) {
        ConfirmDialog(
            title = "放弃未保存的修改？",
            text = "当前填写的流水内容尚未保存，离开后不会生效。",
            confirmLabel = "放弃修改",
            destructive = true,
            onConfirm = { discardDialog = false; onBack() },
            onDismiss = { discardDialog = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "删除流水？",
            text = "两端账户的余额会一起重新推算，删除后可撤销。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.delete(onDeletedWithUndo, onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun AccountSelectField(label: String, account: Account?, tint: Color, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val well = glassFieldColors()
    OutlinedTextField(
        value = account?.name ?: "外部（app 之外）",
        onValueChange = {},
        readOnly = true,
        enabled = false,
        shape = FieldShape,
        label = { Text(label) },
        leadingIcon = {
            if (account != null) {
                AccountAvatar(account, tint, size = 28.dp, muted = account.isDisabled)
            } else {
                Box(Modifier.size(28.dp).clip(CircleShape).background(cs.onSurface.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Public, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                }
            }
        },
        trailingIcon = { Icon(Icons.Default.UnfoldMore, null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = well.copy(
            disabledTextColor = cs.onSurface,
            disabledLabelColor = cs.onSurfaceVariant,
            disabledLeadingIconColor = cs.onSurfaceVariant,
            disabledTrailingIconColor = cs.onSurfaceVariant,
        ),
    )
}
