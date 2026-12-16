package com.assetboard.ui.record

import com.assetboard.domain.AppClock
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
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import com.assetboard.domain.LedgerData
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.CalcKeys
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DateField
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SegmentedControl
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
    var at by mutableStateOf(AppClock.millis())
    var note by mutableStateOf("")
    private var createdAt: Long? = null
    private var ledger: LedgerData? = null

    init {
        viewModelScope.launch {
            val l = repo.ledger.filterNotNull().first()
            ledger = l
            val f = flowId?.let { id -> l.flows.firstOrNull { it.id == id } }
            if (f != null) {
                kind = f.kind
                fromId = f.fromAccountId
                toId = f.toAccountId
                amountInput = Money.toInput(f.amount)
                feeInput = if (f.fee > 0) Money.toInput(f.fee) else ""
                feeOn = f.feeOn
                at = f.at
                note = f.note.orEmpty()
                createdAt = f.createdAt
            } else {
                applyKind(kind)
            }
            accounts = l.accounts.filter { !it.isDisabled || it.id == fromId || it.id == toId || it.id == contextAccountId }
            loaded = true
        }
    }

    val isNew: Boolean get() = flowId == null

    fun account(id: String?): Account? = id?.let { i -> accounts.firstOrNull { it.id == i } }

    private fun isLiability(a: Account) = ledger?.isLiability(a.id) == true

    /** Puts the account this screen was opened from on the side the kind implies; keeps the other side. */
    fun applyKind(k: FlowKind) {
        kind = k
        feeOn = k.defaultFeeOn
        if (!isNew) return
        val x = contextAccountId?.let { ledger?.accountById?.get(it) } ?: return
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
        action(onSuccess = onDone, onFailure = { saving = false }) {
            val amount = Money.parse(amountInput) ?: throw LedgerException("金额格式不对")
            val fee = if (feeInput.isBlank()) 0L else Money.parse(feeInput) ?: throw LedgerException("手续费格式不对")
            repo.saveFlow(
                MoneyFlow(
                    id = flowId ?: newId(),
                    kind = kind,
                    fromAccountId = fromId,
                    toAccountId = toId,
                    amount = amount,
                    fee = fee,
                    feeOn = feeOn,
                    at = at,
                    note = note.ifBlank { null },
                    createdAt = createdAt ?: AppClock.millis(),
                ),
            )
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = flowId ?: return
        action(onDone) { repo.deleteFlow(id) }
    }
}

@Composable
fun FlowEditScreen(accountId: String?, flowId: String?, initialKind: String?, onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: FlowEditViewModel = viewModel(key = "flow-$accountId-$flowId-$initialKind") { FlowEditViewModel(container, accountId, flowId, initialKind) }
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val groupColor: (Account) -> Int = { a -> container.repository.ledger.value?.groupById?.get(a.groupId)?.colorIndex ?: 0 }
    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingKind by rememberSaveable { mutableStateOf(false) }
    var amountFocused by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "记一笔" + vm.kind.label else "编辑流水") },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack) },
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
            }
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                val fromAccount = vm.account(vm.fromId)
                val toAccount = vm.account(vm.toId)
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
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    vm.amountInput,
                    { vm.amountInput = it },
                    label = { Text("金额（转出方付出）") },
                    prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.titleLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                    singleLine = true,
                    isError = vm.amountInput.isNotEmpty() && Money.parse(vm.amountInput) == null,
                    textStyle = MaterialTheme.typography.headlineSmall.merge(NumberStyle),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { amountFocused = it.hasFocus },
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                if (amountFocused) CalcKeys(vm.amountInput, { vm.amountInput = it }, Modifier.padding(top = AppTheme.spacing.sm))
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
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                val fee = Money.parse(vm.feeInput) ?: 0L
                if (fee > 0) {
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
                DateField("时间", vm.at, { vm.at = it }, supportingText = "只选日期时记为当天 23:59:59")
                Spacer(Modifier.height(4.dp))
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
            items = FlowKind.entries.filter { !it.isBill || it == vm.kind },
            label = { it.label },
            subtitle = { if (it == vm.kind) "当前类型" else null },
            onPick = { vm.applyKind(it); pickingKind = false },
            onDismiss = { pickingKind = false },
        )
    }
    picking?.let { side ->
        val options: List<Account?> = listOf<Account?>(null) + vm.accounts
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
    if (confirmDelete) {
        ConfirmDialog(
            title = "删除流水？",
            text = "两端账户的余额会一起重新推算。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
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
