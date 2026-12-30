package com.assetboard.ui.record

import com.assetboard.domain.AppClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.CalcKeys
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DateField
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SectionCard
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

class ValuationEditViewModel(
    private val container: AppContainer,
    private val accountId: String,
    private val valuationId: String?,
) : ActionViewModel(container) {
    private val repo = container.repository

    var loaded by mutableStateOf(false)
    /** The account is gone (deleted, or restored away): there is nothing to edit. */
    var missing by mutableStateOf(false)
    var account by mutableStateOf<Account?>(null)
    var groupColor by mutableStateOf(0)
    var isLiability by mutableStateOf(false)
    var inStocktake by mutableStateOf(false)
    var isBaseline by mutableStateOf(false)
    var at by mutableStateOf(AppClock.millis())
    var input by mutableStateOf("")
    var note by mutableStateOf("")

    private var initialAtSnap = at
    private var initialInputSnap = ""
    private var initialNoteSnap = ""
    private var savedExit by mutableStateOf(false)

    /** A second tap while the first is still writing would create a duplicate valuation. */
    var saving by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            val l = repo.ledger.filterNotNull().first()
            val a = l.accountById[accountId] ?: run {
                missing = true
                loaded = true
                return@launch
            }
            account = a
            groupColor = l.groupById[a.groupId]?.colorIndex ?: 0
            isLiability = l.isLiability(a.id)
            val v = valuationId?.let { l.valuationById[it] }
            if (v != null) {
                at = v.at
                input = Money.toInput(l.toDisplay(a.id, v.value))
                note = v.note.orEmpty().takeIf { it != "期初" }.orEmpty()
                inStocktake = v.snapshotId != null || l.snapshotItems.any { it.valuationId == v.id }
                isBaseline = l.isBaseline(v)
            } else {
                input = Money.toInput(l.toDisplay(a.id, l.currentBalance(a.id)))
            }
            initialAtSnap = at
            initialInputSnap = input
            initialNoteSnap = note
            loaded = true
        }
    }

    val isDirty: Boolean
        get() {
            if (!loaded || missing || isBaseline || saving || savedExit) return false
            return at != initialAtSnap || input != initialInputSnap || note != initialNoteSnap
        }

    /** What the ledger would say at [at] without this record, in display sign. */
    fun implied(): Long? {
        val l = repo.ledger.value ?: return null
        val a = account ?: return null
        val existing = valuationId?.let { l.valuationById[it] }
        val raw = if (existing != null && existing.at == at) l.impliedBefore(existing) else l.balanceAt(a.id, at)
        return raw?.let { l.toDisplay(a.id, it) }
    }

    fun save(onDone: () -> Unit) {
        if (saving) return
        saving = true
        action(onSuccess = { savedExit = true; onDone() }, onFailure = { saving = false }) {
            val value = Money.parse(input) ?: throw LedgerException("金额格式不对")
            if (valuationId == null) repo.addValuation(accountId, at, value, note)
            else repo.updateValuation(valuationId, at, value, note)
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = valuationId ?: return
        action({ savedExit = true; onDone() }) { repo.deleteValuation(id) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValuationEditScreen(accountId: String, valuationId: String?, onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: ValuationEditViewModel = viewModel(key = "valuation-$accountId-$valuationId") {
        ValuationEditViewModel(container, accountId, valuationId)
    }
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var discardDialog by rememberSaveable { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val focusManager = LocalFocusManager.current
    val a = vm.account
    val noun = when {
        a?.isInvestment == true -> "市值"
        vm.isLiability -> "欠款"
        else -> "余额"
    }
    val parsed = Money.parse(vm.input)
    val canSave = vm.loaded && !vm.isBaseline && !vm.saving && parsed != null
    val amountFocus = remember { FocusRequester() }

    val initialText = remember(accountId, valuationId, vm.loaded) { vm.input }
    var userEdited by remember(accountId, valuationId, vm.loaded) { mutableStateOf(false) }
    var fieldValue by remember(accountId, valuationId, vm.loaded) {
        mutableStateOf(TextFieldValue(text = vm.input, selection = TextRange(0, vm.input.length)))
    }
    LaunchedEffect(vm.input) {
        if (fieldValue.text != vm.input) {
            fieldValue = TextFieldValue(text = vm.input, selection = TextRange(vm.input.length))
        }
    }

    DelayedFocusEffect(
        focusRequester = amountFocus,
        enabled = vm.loaded && !vm.missing && a != null && !vm.isBaseline,
        onFocused = {
            if (!userEdited && fieldValue.text == initialText) {
                fieldValue = fieldValue.copy(selection = TextRange(0, fieldValue.text.length))
            }
        },
    )

    val requestBack = { if (vm.isDirty) discardDialog = true else onBack() }
    BackHandler(enabled = vm.isDirty && !discardDialog) { discardDialog = true }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (valuationId == null) "更新$noun" else "编辑记录", fontWeight = FontWeight.Bold) },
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
        if (vm.loaded && vm.missing) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("账户不存在", style = MaterialTheme.typography.titleMedium)
                    Text("它可能已被删除，或恢复备份后不在了。", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onBack) { Text("返回") }
                }
            }
            return@GlassScaffold
        }
        if (!vm.loaded || a == null) {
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
                    title = a.name,
                    subtitle = a.purpose,
                    leading = { AccountAvatar(a, extra.group(vm.groupColor)) },
                    chevron = false,
                    trailing = {
                        when {
                            vm.isBaseline -> Pill("期初", cs.secondary)
                            vm.inStocktake -> Pill("盘点", cs.primary)
                        }
                    },
                )
            }
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                val invalidInput = vm.input.isNotBlank() && parsed == null
                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { next ->
                        userEdited = true
                        fieldValue = next
                        vm.input = next.text
                    },
                    label = { Text(noun) },
                    prefix = {
                        Text(
                            currency.symbol + " ",
                            style = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    isError = invalidInput,
                    supportingText = if (invalidInput) ({ Text("请输入有效金额或算式") }) else null,
                    enabled = !vm.isBaseline,
                    textStyle = MaterialTheme.typography.headlineSmall.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSave) {
                                focusManager.clearFocus()
                                vm.save(onBack)
                            }
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(amountFocus),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                if (!vm.isBaseline) {
                    CalcKeys(
                        input = vm.input,
                        onInput = { nextText ->
                            userEdited = true
                            vm.input = nextText
                            fieldValue = TextFieldValue(text = nextText, selection = TextRange(nextText.length))
                        },
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                val implied = vm.implied()
                if (implied != null) {
                    val hasDelta = parsed != null && parsed != implied
                    var cachedDelta by remember { mutableLongStateOf(0L) }
                    if (hasDelta) cachedDelta = parsed!! - implied

                    val previewShape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(previewShape)
                            .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), previewShape)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "此前推算 ${amount(currency.symbol + Money.format(implied))}",
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        AnimatedVisibility(
                            visible = hasDelta,
                            enter = fadeIn(tween(Motion.SHORT)) + scaleIn(Motion.soft(), initialScale = 0.88f),
                            exit = fadeOut(tween(120)),
                        ) {
                            val tone = if (hidden) cs.onSurfaceVariant else extra.signed(if (vm.isLiability) -cachedDelta else cachedDelta)
                            Row {
                                Spacer(Modifier.width(8.dp))
                                Pill(amount(Money.format(cachedDelta, signed = true)), tone)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                DateField(
                    label = "时间",
                    at = vm.at,
                    onPick = { vm.at = it },
                    enabled = !vm.inStocktake && !vm.isBaseline,
                    supportingText = when {
                        vm.isBaseline -> "期初请在账户设置里修改"
                        vm.inStocktake -> "属于一次盘点，日期随那次盘点修改"
                        else -> "只选日期时记为当天 23:59:59；同一时刻的流水视为已包含在估值里"
                    },
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = vm.note,
                    onValueChange = { vm.note = it },
                    label = { Text("备注") },
                    enabled = !vm.isBaseline,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
            }
            if (valuationId != null && !vm.inStocktake && !vm.isBaseline) {
                SectionCard {
                    ListRow(
                        title = "删除这条记录",
                        onClick = { confirmDelete = true },
                        chevron = false,
                        trailing = { Text("删除", color = cs.error, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
            Text(
                if (a.isInvestment) "市值变化里没被申购、赎回、分红解释的部分，会计入累计盈亏。"
                else "两次记录之间没被转账解释的变化，就是没逐笔记的日常收支。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
    if (discardDialog) {
        ConfirmDialog(
            title = "放弃未保存的修改？",
            text = "当前编辑的金额或备注尚未保存，离开后不会生效。",
            confirmLabel = "放弃修改",
            destructive = true,
            onConfirm = { discardDialog = false; onBack() },
            onDismiss = { discardDialog = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "删除记录？",
            text = "删除后，这段时间的余额会按上一条记录和流水重新推算。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = { confirmDelete = false; vm.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}
