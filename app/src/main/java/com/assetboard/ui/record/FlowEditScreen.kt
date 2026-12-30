package com.assetboard.ui.record

import com.assetboard.domain.AppClock
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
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
        if (xOnFrom) {
            fromId = x.id
            toId = otherSide
        } else {
            toId = x.id
            fromId = otherSide
        }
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
    val vm: FlowEditViewModel = viewModel(key = "flow-$accountId-$flowId-$initialKind") {
        FlowEditViewModel(container, accountId, flowId, initialKind)
    }
    val currentLedger by container.repository.ledger.collectAsStateWithLifecycle()
    val customCategories by container.repository.billCategories.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val reducedMotion = rememberReducedMotion()
    val groupColor: (Account) -> Int = { a -> currentLedger?.groupById?.get(a.groupId)?.colorIndex ?: 0 }

    var picking by rememberSaveable { mutableStateOf<String?>(null) }
    var pickingKind by rememberSaveable { mutableStateOf(false) }
    var pickingCategory by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var amountFocused by remember { mutableStateOf(false) }
    var feeFocused by remember { mutableStateOf(false) }
    var feeExpanded by rememberSaveable { mutableStateOf(false) }
    var requestFeeFocus by remember { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var discardDialog by rememberSaveable { mutableStateOf(false) }
    var swapTurns by remember { mutableIntStateOf(0) }
    val swapRotation by animateFloatAsState(
        targetValue = swapTurns * 180f,
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "swapRotation",
    )
    val amountFocus = remember { FocusRequester() }
    val feeFocus = remember { FocusRequester() }

    val requestBack = { if (vm.isDirty) discardDialog = true else onBack() }
    BackHandler(enabled = vm.isDirty && !discardDialog) { discardDialog = true }

    LaunchedEffect(vm.loaded) {
        if (vm.loaded && vm.feeInput.isNotEmpty()) {
            feeExpanded = true
        }
    }
    val showFeeField = feeExpanded || vm.feeInput.isNotEmpty()
    LaunchedEffect(requestFeeFocus, showFeeField) {
        if (requestFeeFocus && showFeeField) {
            requestFeeFocus = false
            delay(if (reducedMotion) 20L else 120L)
            runCatching { feeFocus.requestFocus() }
        }
    }

    val parsedAmount = Money.parse(vm.amountInput)
    val parsedFee = if (vm.kind.isBill || vm.feeInput.isBlank()) 0L else Money.parse(vm.feeInput)
    val canSave = vm.loaded && !vm.saving && parsedAmount != null && parsedAmount > 0L && parsedFee != null && parsedFee >= 0L

    DelayedFocusEffect(
        focusRequester = amountFocus,
        enabled = vm.isNew && vm.loaded,
    )

    fun accountSummary(a: Account?): String? {
        if (a == null) return "工资、消费等 app 不记录的去处"
        val l = currentLedger ?: return a.purpose
        val groupName = l.groupById[a.groupId]?.name
        val noun = when {
            l.isLiability(a.id) -> "欠款"
            a.isInvestment -> "市值"
            else -> "余额"
        }
        val bal = if (hidden) MASKED else currency.symbol + Money.format(l.toDisplay(a.id, l.currentBalance(a.id)))
        return listOfNotNull(groupName, "$noun $bal", a.purpose?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "记一笔" + vm.kind.label else "编辑流水", fontWeight = FontWeight.Bold) },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", requestBack) },
                actions = {
                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { vm.save(onBack) },
                        enabled = canSave,
                        shape = RoundedCornerShape(50),
                        interactionSource = saveSource,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 10.dp).heightIn(min = 38.dp).pressScale(saveSource, 0.96f),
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
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard {
                ListRow(
                    title = "流水类型",
                    trailing = {
                        Text(
                            vm.kind.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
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

            // Integrated dual-account direction card with rotating tactile swap hub.
            SectionCard(contentPadding = PaddingValues(16.dp)) {
                val fromAccount = vm.account(vm.fromId)
                val toAccount = vm.account(vm.toId)
                when (vm.kind) {
                    FlowKind.EXPENSE -> {
                        AccountFlowSlot(
                            label = "付款账户",
                            account = fromAccount,
                            subtitle = accountSummary(fromAccount),
                            tint = fromAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                            reserveSwapSpace = false,
                            onClick = { picking = "from" },
                        )
                    }
                    FlowKind.INCOME -> {
                        AccountFlowSlot(
                            label = "收款账户",
                            account = toAccount,
                            subtitle = accountSummary(toAccount),
                            tint = toAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                            reserveSwapSpace = false,
                            onClick = { picking = "to" },
                        )
                    }
                    else -> {
                        Box(Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AccountFlowSlot(
                                    label = "转出",
                                    account = fromAccount,
                                    subtitle = accountSummary(fromAccount),
                                    tint = fromAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                                    onClick = { picking = "from" },
                                )
                                AccountFlowSlot(
                                    label = "转入",
                                    account = toAccount,
                                    subtitle = accountSummary(toAccount),
                                    tint = toAccount?.let { extra.group(groupColor(it)) } ?: cs.onSurfaceVariant,
                                    onClick = { picking = "to" },
                                )
                            }
                            val swapSource = remember { MutableInteractionSource() }
                            Box(
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 4.dp)
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = swapSource,
                                        indication = null,
                                        role = Role.Button,
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        swapTurns++
                                        vm.swap()
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .pressScale(swapSource, 0.90f)
                                        .clip(CircleShape)
                                        .background(if (dark) cs.surfaceContainerHighest else cs.surfaceContainerLowest)
                                        .border(1.dp, cs.primary.copy(alpha = if (dark) 0.55f else 0.38f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.SwapVert,
                                        contentDescription = "交换转出和转入",
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp).rotate(swapRotation),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                val amountInvalid = vm.amountInput.isNotBlank() && Money.parse(vm.amountInput) == null
                OutlinedTextField(
                    value = vm.amountInput,
                    onValueChange = { vm.amountInput = it },
                    label = { Text(if (vm.kind.isBill) "金额" else "金额（转出方付出）") },
                    prefix = {
                        Text(
                            currency.symbol + " ",
                            style = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    isError = amountInvalid,
                    supportingText = if (amountInvalid) ({ Text("请输入有效金额或算式") }) else null,
                    textStyle = MaterialTheme.typography.headlineSmall.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocus)
                        .onFocusChanged { amountFocused = it.hasFocus },
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                AnimatedVisibility(
                    visible = amountFocused,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    CalcKeys(vm.amountInput, { vm.amountInput = it }, Modifier.padding(top = AppTheme.spacing.sm))
                }

                AnimatedVisibility(
                    visible = !vm.kind.isBill && !showFeeField,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    val addFeeSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = addFeeSource,
                                indication = null,
                                role = Role.Button,
                            ) {
                                feeExpanded = true
                                requestFeeFocus = true
                            },
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            "+ 手续费",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = cs.primary,
                            modifier = Modifier
                                .pressScale(addFeeSource, 0.95f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.primary.copy(alpha = if (dark) 0.14f else 0.08f))
                                .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.30f else 0.20f), RoundedCornerShape(50))
                                .padding(horizontal = 13.dp, vertical = 6.5.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !vm.kind.isBill && showFeeField,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(Modifier.padding(top = 10.dp)) {
                        val feeInvalid = vm.feeInput.isNotBlank() && Money.parse(vm.feeInput) == null
                        OutlinedTextField(
                            value = vm.feeInput,
                            onValueChange = { vm.feeInput = it },
                            label = { Text("手续费（可选）") },
                            prefix = {
                                Text(
                                    currency.symbol + " ",
                                    style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                    color = cs.onSurfaceVariant,
                                )
                            },
                            placeholder = { Text("0") },
                            singleLine = true,
                            isError = feeInvalid,
                            supportingText = if (feeInvalid) ({ Text("请输入有效手续费") }) else null,
                            textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(feeFocus)
                                .onFocusChanged { feeFocused = it.hasFocus },
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        AnimatedVisibility(
                            visible = feeFocused,
                            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                        ) {
                            CalcKeys(vm.feeInput, { vm.feeInput = it }, Modifier.padding(top = 6.dp))
                        }
                    }
                }

                val fee = if (vm.kind.isBill) 0L else (parsedFee ?: 0L)
                AnimatedVisibility(
                    visible = !vm.kind.isBill && fee > 0L,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(Modifier.padding(top = 10.dp)) {
                        Text("手续费算谁的成本", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        SegmentedControl(
                            listOf(FeeOn.FROM, FeeOn.TO),
                            vm.feeOn,
                            { if (it == FeeOn.FROM) "转出方" else "转入方" },
                            { vm.feeOn = it },
                        )
                        Text(
                            "只影响投资账户的累计盈亏：申购费算基金的，赎回费也算基金的。",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }

                val livePreviewText = remember(parsedAmount, fee, fromAccount, toAccount, hidden, currency) {
                    if (parsedAmount != null && parsedAmount > 0L) {
                        fun fmt(cents: Long) = if (hidden) com.assetboard.ui.components.MASKED else (currency.symbol + Money.format(cents))
                        val fromPart = fromAccount?.let { "${it.name} −${fmt(parsedAmount)}" }
                        val toPart = toAccount?.let { "${it.name} +${fmt(parsedAmount - fee)}" }
                        listOfNotNull(fromPart, toPart).joinToString("  →  ")
                    } else {
                        ""
                    }
                }
                var cachedPreview by remember { mutableStateOf("") }
                if (livePreviewText.isNotEmpty()) cachedPreview = livePreviewText

                AnimatedVisibility(
                    visible = livePreviewText.isNotEmpty(),
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    val previewShape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(previewShape)
                            .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.08f))
                            .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.34f else 0.22f), previewShape)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Dot(cs.primary, 7.dp)
                        Text(
                            cachedPreview,
                            style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                            color = cs.primary,
                            fontWeight = FontWeight.Medium,
                        )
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
                OutlinedTextField(
                    value = vm.note,
                    onValueChange = { vm.note = it },
                    label = { Text("备注") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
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
        val currentSideId = if (side == "from") vm.fromId else vm.toId
        val options: List<Account?> = if (vm.kind.isBill) vm.accounts else listOf<Account?>(null) + vm.accounts
        ListPickerDialog(
            title = when {
                vm.kind == FlowKind.EXPENSE -> "付款账户"
                vm.kind == FlowKind.INCOME -> "收款账户"
                side == "from" -> "转出账户"
                else -> "转入账户"
            },
            items = options,
            label = { it?.name ?: "外部（app 之外）" },
            subtitle = { accountSummary(it) },
            leading = { a ->
                if (a != null) {
                    AccountAvatar(a, extra.group(groupColor(a)), size = 32.dp, muted = a.isDisabled)
                } else {
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(cs.onSurface.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Public, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            },
            selected = { a -> a?.id == currentSideId },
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
private fun AccountFlowSlot(
    label: String,
    account: Account?,
    subtitle: String?,
    tint: Color,
    reserveSwapSpace: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    val fill = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.55f) else cs.surfaceContainerLow
    val border = cs.outlineVariant.copy(alpha = if (dark) 0.45f else 0.58f)

    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .clip(shape)
            .background(fill)
            .border(0.65.dp, border, shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .heightIn(min = 60.dp)
            .padding(start = 14.dp, end = if (reserveSwapSpace) 56.dp else 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (account != null) {
            AccountAvatar(account, tint, size = 36.dp, muted = account.isDisabled)
        } else {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                cs.onSurface.copy(alpha = if (dark) 0.14f else 0.08f),
                                cs.onSurface.copy(alpha = if (dark) 0.06f else 0.03f),
                            ),
                        ),
                    )
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.Public, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (account != null) tint else cs.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background((if (account != null) tint else cs.onSurface).copy(alpha = if (dark) 0.18f else 0.10f))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
                Text(
                    account?.name ?: "外部（app 之外）",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.Default.UnfoldMore, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
