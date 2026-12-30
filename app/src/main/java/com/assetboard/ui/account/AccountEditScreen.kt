package com.assetboard.ui.account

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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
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
import com.assetboard.data.AccountDraft
import com.assetboard.data.AccountGroup
import com.assetboard.data.AccountKind
import com.assetboard.data.AccountRecordCounts
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerException
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.CalcKeys
import com.assetboard.ui.components.CuratedIconPicker
import com.assetboard.ui.components.DateField
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.glassBarColors
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AccountEditViewModel(
    private val container: AppContainer,
    val accountId: String?,
    initialGroupId: String?,
) : ActionViewModel(container) {
    private val repo = container.repository

    var loaded by mutableStateOf(false)
    var original by mutableStateOf<Account?>(null)

    /** The id was given but no such account exists any more (deleted or restored away). */
    var missing by mutableStateOf(false)
    var groups by mutableStateOf<List<AccountGroup>>(emptyList())
    var canDelete by mutableStateOf(false)
    var counts by mutableStateOf(AccountRecordCounts(0, 0, 0))
    var balanceDisplay by mutableStateOf(0L)
    var baselineDisplay by mutableStateOf(0L)

    var name by mutableStateOf("")
    var purpose by mutableStateOf("")
    var groupId by mutableStateOf(initialGroupId)
    private var pickedType = false
    var kind by mutableStateOf(AccountKind.NORMAL)
        private set

    fun chooseType(value: AccountKind) {
        pickedType = true
        kind = value
    }

    fun chooseGroup(group: AccountGroup) {
        groupId = group.id
        if (accountId == null && !pickedType) {
            kind = if (group.id == "default-investment" || (!group.isLiability && group.name == "投资账户")) {
                AccountKind.INVESTMENT
            } else {
                AccountKind.NORMAL
            }
        }
    }

    var institution by mutableStateOf("")
    var cardTail by mutableStateOf("")
    var code by mutableStateOf("")
    var lockedUntil by mutableStateOf<Long?>(null)
    var includeInTotal by mutableStateOf(true)
    /** Null follows the name and institution; see [com.assetboard.ui.components.AccountIcons]. */
    var icon by mutableStateOf<String?>(null)
    var note by mutableStateOf("")

    // New accounts only.
    var baselineAt by mutableStateOf(AppClock.millis())
    var baselineInput by mutableStateOf("0")
    var costInput by mutableStateOf("")

    init {
        viewModelScope.launch {
            val l = repo.ledger.filterNotNull().first()
            groups = l.groups
            val a = accountId?.let { l.accountById[it] }
            if (a != null) {
                original = a
                name = a.name
                purpose = a.purpose.orEmpty()
                groupId = a.groupId
                kind = a.kind
                institution = a.institution.orEmpty()
                cardTail = a.cardTail.orEmpty()
                code = a.code.orEmpty()
                lockedUntil = a.lockedUntil
                includeInTotal = a.includeInTotal
                icon = a.icon
                note = a.note.orEmpty()
                balanceDisplay = l.toDisplay(a.id, l.currentBalance(a.id))
                baselineDisplay = l.toDisplay(a.id, l.valuationsOf(a.id).firstOrNull { it.at == a.baselineAt }?.value ?: 0L)
                canDelete = repo.canDelete(a.id)
                counts = repo.recordCounts(a.id)
            } else if (accountId != null) {
                missing = true
            } else if (groupId == null || groups.none { it.id == groupId }) {
                groupId = groups.firstOrNull()?.id
            }
            if (accountId == null) group?.let(::chooseGroup)
            loaded = true
        }
    }

    val group: AccountGroup? get() = groups.firstOrNull { it.id == groupId }
    val isLiability: Boolean get() = group?.isLiability == true

    /** Groups this account may move into: never across the asset / liability line. */
    fun selectableGroups(): List<AccountGroup> {
        val a = original ?: return groups
        val liab = groups.firstOrNull { it.id == a.groupId }?.isLiability
        return groups.filter { it.isLiability == liab }
    }

    private fun draft() = AccountDraft(
        groupId = groupId ?: "",
        name = name,
        purpose = purpose,
        kind = kind,
        institution = institution,
        cardTail = cardTail,
        code = code,
        lockedUntil = if (kind == AccountKind.INVESTMENT) lockedUntil else null,
        includeInTotal = includeInTotal,
        icon = icon,
        note = note,
    )

    /** A second tap while the first is still writing would create a second account. */
    var saving by mutableStateOf(false)
        private set

    fun save(onCreated: (String) -> Unit, onSaved: () -> Unit) {
        if (saving) return
        val id = accountId
        if (id != null) {
            action(onSaved) { repo.updateAccount(id, draft()) }
            return
        }
        // The gate is set before the write starts, so a second tap cannot slip in; a failure
        // (a bad amount, a rejected write) has to release it or 保存 stays disabled for good.
        saving = true
        action(onFailure = { saving = false }) {
            val base = Money.parse(baselineInput) ?: throw LedgerException("期初金额格式不对")
            val cost = costInput.takeIf { it.isNotBlank() }?.let { Money.parse(it) ?: throw LedgerException("期初成本格式不对") }
            val newId = repo.createAccount(draft(), baselineAt, base, cost)
            onCreated(newId)
        }
    }

    fun setDisabled(disabled: Boolean, onDone: () -> Unit) {
        val id = accountId ?: return
        action(onDone) { repo.setDisabled(id, disabled) }
    }

    fun delete(onDone: () -> Unit) {
        val id = accountId ?: return
        val accountName = original?.name ?: name
        action(onDone) {
            if (repo.canDelete(id)) repo.deleteAccount(id) else repo.deleteAccountCascade(id)
            container.announce("已删除账户「${accountName.take(12)}」")
        }
    }

    fun updateBaseline(at: Long, valueInput: String, costInputText: String, onDone: () -> Unit) {
        val id = accountId ?: return
        action(onDone) {
            val v = Money.parse(valueInput) ?: throw LedgerException("期初金额格式不对")
            val c = costInputText.takeIf { it.isNotBlank() }?.let { Money.parse(it) ?: throw LedgerException("期初成本格式不对") }
            repo.updateBaseline(id, at, v, c)
            val l = repo.loadOnce()
            original = l.accountById[id]
            baselineDisplay = v
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountEditScreen(
    accountId: String?,
    initialGroupId: String?,
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    onDeleted: () -> Unit,
    onRecordOutflow: (String) -> Unit,
) {
    val container = LocalContainer.current
    val vm: AccountEditViewModel = viewModel(key = "account-edit-$accountId") { AccountEditViewModel(container, accountId, initialGroupId) }
    val groupIcons by container.settings.groupIcons.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val focusManager = LocalFocusManager.current
    val reducedMotion = rememberReducedMotion()
    val isNew = accountId == null
    val accountTint = extra.group(vm.group?.colorIndex ?: 0)
    val nameFocus = remember { FocusRequester() }

    var pickGroup by rememberSaveable { mutableStateOf(false) }
    var iconOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var pickLock by rememberSaveable { mutableStateOf(false) }
    var baselineDialog by rememberSaveable { mutableStateOf(false) }
    var disableDialog by rememberSaveable { mutableStateOf(false) }
    var deleteDialog by rememberSaveable { mutableStateOf(false) }
    var baselineFocused by remember { mutableStateOf(false) }
    var costFocused by remember { mutableStateOf(false) }

    DelayedFocusEffect(
        focusRequester = nameFocus,
        enabled = isNew && vm.loaded && !vm.missing && vm.name.isEmpty(),
    )

    val nameValid = vm.name.isNotBlank() && !vm.groupId.isNullOrBlank()
    val amountsValid = !isNew || (
        Money.parse(vm.baselineInput) != null &&
            (vm.kind != AccountKind.INVESTMENT || vm.costInput.isBlank() || Money.parse(vm.costInput) != null)
        )
    val canSave = vm.loaded && !vm.missing && !vm.saving && nameValid && amountsValid

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "新建账户" else "账户设置", fontWeight = FontWeight.Bold) },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack) },
                actions = {
                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { vm.save(onCreated, onBack) },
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
        if (vm.missing) {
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
        val iconTurn by animateFloatAsState(
            if (iconOpen) 180f else 0f,
            if (reducedMotion) snap() else Motion.soft(),
            label = "iconTurn",
        )
        val moreTurn by animateFloatAsState(
            if (moreOpen) 180f else 0f,
            if (reducedMotion) snap() else Motion.soft(),
            label = "moreTurn",
        )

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
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                if (isNew) {
                    SelectField(label = "账户分组", value = vm.group?.name ?: "请选择", onClick = { pickGroup = true })
                    Spacer(Modifier.height(12.dp))
                }
                val preview = Account(
                    id = "preview",
                    groupId = vm.groupId.orEmpty(),
                    name = vm.name.trim().ifEmpty { "账户" },
                    kind = vm.kind,
                    institution = vm.institution.trim().ifEmpty { null },
                    icon = vm.icon,
                    baselineAt = 0,
                    createdAt = 0,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val avatarSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(54.dp)
                            .pressScale(avatarSource, 0.94f)
                            .clickable(
                                interactionSource = avatarSource,
                                indication = null,
                                onClickLabel = "更换图标",
                            ) { iconOpen = !iconOpen },
                        contentAlignment = Alignment.Center,
                    ) {
                        AccountAvatar(preview, accountTint, size = 50.dp)
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 2.dp, y = 2.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainer)
                                .border(1.dp, cs.outlineVariant.copy(alpha = 0.6f), CircleShape)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(cs.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Edit, null, tint = cs.onPrimary, modifier = Modifier.size(11.dp))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = vm.name,
                        onValueChange = { vm.name = it },
                        label = { Text("名称") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = {
                                if (!focusManager.moveFocus(FocusDirection.Down)) focusManager.clearFocus()
                            },
                        ),
                        modifier = Modifier.weight(1f).focusRequester(nameFocus),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
                if (isNew) {
                    Spacer(Modifier.height(12.dp))
                    val baselineInvalid = vm.baselineInput.isNotBlank() && Money.parse(vm.baselineInput) == null
                    OutlinedTextField(
                        value = vm.baselineInput,
                        onValueChange = { vm.baselineInput = it },
                        label = {
                            Text(
                                when {
                                    vm.isLiability -> "期初欠款"
                                    vm.kind == AccountKind.INVESTMENT -> "期初市值"
                                    else -> "期初余额"
                                },
                            )
                        },
                        prefix = {
                            Text(
                                currency.symbol + " ",
                                style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                            )
                        },
                        singleLine = true,
                        isError = baselineInvalid,
                        supportingText = if (baselineInvalid) ({ Text("请输入有效金额或算式") }) else null,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = if (vm.kind == AccountKind.INVESTMENT) ImeAction.Next else ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                            onDone = { focusManager.clearFocus() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { baselineFocused = it.isFocused },
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                    AnimatedVisibility(
                        visible = baselineFocused,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        CalcKeys(
                            input = vm.baselineInput,
                            onInput = { vm.baselineInput = it },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val iconRowSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(iconRowSource, 0.985f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = iconRowSource,
                            indication = LocalIndication.current,
                        ) { iconOpen = !iconOpen }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("图标", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        if (vm.icon == null) "自动匹配" else "自定义",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (vm.icon != null) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (vm.icon == null) cs.onSurfaceVariant else accountTint,
                    )
                    Icon(
                        Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).size(19.dp).rotate(iconTurn),
                    )
                }
                AnimatedVisibility(
                    visible = iconOpen,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(Modifier.padding(top = 6.dp)) {
                        IconPicker(vm.icon, accountTint) { vm.icon = it }
                    }
                }
                if (!isNew) {
                    Spacer(Modifier.height(10.dp))
                    SelectField(
                        label = "分组",
                        value = vm.group?.let { it.name + if (it.isLiability) "（负债）" else "" } ?: "请选择",
                        onClick = { pickGroup = true },
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text("类型", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                SegmentedControl(
                    options = listOf(AccountKind.NORMAL, AccountKind.INVESTMENT),
                    selected = vm.kind,
                    label = { if (it == AccountKind.NORMAL) "普通" else "投资" },
                    onSelect = { vm.chooseType(it) },
                )
                AnimatedVisibility(
                    visible = vm.kind == AccountKind.INVESTMENT,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Text(
                        "投资账户会显示累计盈亏和净投入，可记申购、赎回、分红。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            if (isNew) {
                SectionCard(contentPadding = PaddingValues(20.dp)) {
                    Text("期初", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(
                        "从这一刻开始记录。期初之前不能补记流水；以后要补更早的数据，可以把期初前移。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    )
                    DateField("期初时间", vm.baselineAt, { vm.baselineAt = it })
                    AnimatedVisibility(
                        visible = vm.kind == AccountKind.INVESTMENT,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        Column(Modifier.padding(top = 10.dp)) {
                            val costInvalid = vm.costInput.isNotBlank() && Money.parse(vm.costInput) == null
                            OutlinedTextField(
                                value = vm.costInput,
                                onValueChange = { vm.costInput = it },
                                label = { Text("期初成本") },
                                prefix = {
                                    Text(
                                        currency.symbol + " ",
                                        style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                    )
                                },
                                placeholder = { Text("留空则等于期初市值") },
                                supportingText = {
                                    Text(if (costInvalid) "请输入有效金额或算式" else "这笔钱当初实际投入了多少。填了，盈亏从买入时算起。")
                                },
                                singleLine = true,
                                isError = costInvalid,
                                textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { costFocused = it.isFocused },
                                shape = FieldShape,
                                colors = glassFieldColors(),
                            )
                            AnimatedVisibility(
                                visible = costFocused,
                                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                            ) {
                                CalcKeys(
                                    input = vm.costInput,
                                    onInput = { vm.costInput = it },
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                val a = vm.original!!
                val baselineRowSource = remember { MutableInteractionSource() }
                SectionCard {
                    SectionHeader("期初")
                    ListRow(
                        title = Dates.dateTime(a.baselineAt),
                        subtitle = buildString {
                            append((if (vm.isLiability) "欠款 " else "余额 ") + amount(currency.symbol + Money.format(vm.baselineDisplay)))
                            if (a.isInvestment && a.baselineCost != null) {
                                append(" · 成本 " + amount(currency.symbol + Money.format(if (vm.isLiability) -a.baselineCost else a.baselineCost)))
                            }
                        },
                        modifier = Modifier.pressScale(baselineRowSource, 0.985f),
                        onClick = { baselineDialog = true },
                        interactionSource = baselineRowSource,
                        chevron = false,
                        trailing = {
                            Text(
                                "修改",
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f))
                                    .border(0.6.dp, cs.primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        },
                    )
                }
            }

            SectionCard {
                ListRow(
                    title = "更多信息",
                    subtitle = "用途、机构、卡号后四位" + if (vm.kind == AccountKind.INVESTMENT) "、代码、锁定日期" else "",
                    onClick = { moreOpen = !moreOpen },
                    chevron = false,
                    trailing = {
                        Icon(
                            Icons.Default.ExpandMore,
                            if (moreOpen) "收起" else "展开",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.rotate(moreTurn),
                        )
                    },
                )
                AnimatedVisibility(
                    visible = moreOpen,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = vm.purpose,
                            onValueChange = { vm.purpose = it },
                            label = { Text("用途") },
                            placeholder = { Text("如：日常消费、周转资金") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        OutlinedTextField(
                            value = vm.institution,
                            onValueChange = { vm.institution = it },
                            label = { Text("机构") },
                            placeholder = { Text("如：中国农业银行、支付宝") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        OutlinedTextField(
                            value = vm.cardTail,
                            onValueChange = { t -> vm.cardTail = t.filter { it.isDigit() }.take(4) },
                            label = { Text("卡号后四位") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = if (vm.kind == AccountKind.INVESTMENT) ImeAction.Next else ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                                onDone = { focusManager.clearFocus() },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        if (vm.kind == AccountKind.INVESTMENT) {
                            OutlinedTextField(
                                value = vm.code,
                                onValueChange = { vm.code = it },
                                label = { Text("基金 / 股票代码") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth(),
                                shape = FieldShape,
                                colors = glassFieldColors(),
                            )
                            SelectField(
                                label = "锁定至",
                                value = vm.lockedUntil?.let { Dates.date(it) } ?: "不锁定",
                                onClick = { pickLock = true },
                                supportingText = "持有期、定期等取不出来的日期，首页会显示剩余天数",
                                icon = if (vm.lockedUntil != null) {
                                    { IconButton(onClick = { vm.lockedUntil = null }) { Icon(Icons.Default.Close, "清除") } }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }

            SectionCard {
                val includeSource = remember { MutableInteractionSource() }
                ListRow(
                    title = "计入净资产",
                    subtitle = "关掉后照常记录，但不算进总资产和净资产，比如替别人保管的钱",
                    modifier = Modifier
                        .pressScale(includeSource, 0.99f)
                        .toggleable(
                            value = vm.includeInTotal,
                            interactionSource = includeSource,
                            indication = LocalIndication.current,
                            role = Role.Switch,
                            onValueChange = { vm.includeInTotal = it },
                        ),
                    trailing = { Switch(checked = vm.includeInTotal, onCheckedChange = null) },
                    chevron = false,
                )
                RowDivider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    OutlinedTextField(
                        value = vm.note,
                        onValueChange = { vm.note = it },
                        label = { Text("备注") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
            }

            if (!isNew) {
                val a = vm.original!!
                SectionCard {
                    ListRow(
                        title = if (a.isDisabled) "重新启用" else "停用账户",
                        subtitle = if (a.isDisabled) "回到首页并重新计入" else "收进「已停用」，不再计入净资产，历史保留",
                        onClick = {
                            if (a.isDisabled) vm.setDisabled(false, onBack)
                            else if (vm.balanceDisplay != 0L) disableDialog = true
                            else vm.setDisabled(true, onBack)
                        },
                    )
                    RowDivider()
                    ListRow(
                        title = "删除账户",
                        subtitle = if (vm.canDelete) {
                            "仅含期初记录，可直接删除"
                        } else {
                            "连同估值与收支一并移除，关联转账自动保留对方余额"
                        },
                        onClick = { deleteDialog = true },
                        chevron = false,
                        trailing = {
                            Text("删除", color = cs.error, style = MaterialTheme.typography.labelLarge)
                        },
                    )
                }
            }
        }
    }

    if (pickGroup) {
        ListPickerDialog(
            title = "选择分组",
            items = vm.selectableGroups(),
            label = { it.name },
            subtitle = { group ->
                when {
                    !isNew -> if (group.isLiability) "负债" else null
                    group.isLiability -> "信用卡、借款 · 填写欠款"
                    group.id == "default-investment" -> "基金、股票 · 填写市值与成本"
                    group.id == "default-savings" -> "银行卡、存折 · 填写余额"
                    group.id == "default-virtual" -> "支付钱包 · 填写余额"
                    else -> null
                }
            },
            leading = { g -> GroupAvatar(g, groupIcons[g.id], extra.group(g.colorIndex), size = 32.dp) },
            selected = { g -> g.id == vm.groupId },
            onPick = { vm.chooseGroup(it); pickGroup = false },
            onDismiss = { pickGroup = false },
        )
    }
    if (pickLock) {
        DatePickDialog(
            initial = vm.lockedUntil?.let { Dates.localDate(it) } ?: AppClock.today().plusMonths(6),
            onDismiss = { pickLock = false },
            // The day itself is unlocked, as the account page says ("已于 … 解锁").
            onPick = { vm.lockedUntil = it.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(); pickLock = false },
            maxDate = null,
        )
    }
    if (baselineDialog) {
        BaselineSheet(vm, accountTint, onDismiss = { baselineDialog = false })
    }
    if (disableDialog) {
        DisableAccountOptionSheet(
            vm = vm,
            accountTint = accountTint,
            onRecordOutflow = {
                disableDialog = false
                onRecordOutflow(vm.accountId!!)
            },
            onDisableAnyway = {
                disableDialog = false
                vm.setDisabled(true, onBack)
            },
            onDismiss = { disableDialog = false },
        )
    }
    if (deleteDialog) {
        DeleteAccountOptionSheet(
            vm = vm,
            onDisableOnly = {
                deleteDialog = false
                vm.setDisabled(true, onBack)
            },
            onDeleteConfirm = {
                deleteDialog = false
                vm.delete(onDeleted)
            },
            onDismiss = { deleteDialog = false },
        )
    }
}

@Composable
private fun IconPicker(selected: String?, tint: Color, onPick: (String?) -> Unit) {
    CuratedIconPicker(selected = selected, tint = tint, onPick = onPick)
}

/**
 * Upgraded Liquid Glass sheet for modifying an account's baseline date, balance, and cost, with
 * inline [CalcKeys] support and [LocalHideAmounts] privacy masking.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BaselineSheet(
    vm: AccountEditViewModel,
    accent: Color,
    onDismiss: () -> Unit,
) {
    val a = vm.original ?: return
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val focusManager = LocalFocusManager.current
    var at by rememberSaveable { mutableStateOf(a.baselineAt) }
    var value by rememberSaveable { mutableStateOf(Money.toInput(vm.baselineDisplay)) }
    var cost by rememberSaveable {
        mutableStateOf(a.baselineCost?.let { Money.toInput(if (vm.isLiability) -it else it) }.orEmpty())
    }
    var valueFocused by remember { mutableStateOf(false) }
    var costFocused by remember { mutableStateOf(false) }

    val valueValid = Money.parse(value) != null
    val costValid = cost.isBlank() || Money.parse(cost) != null
    val ready = valueValid && costValid

    GlassSheet(onDismissRequest = onDismiss, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "修改期初",
                subtitle = "期初只能前移，原期初记录保留为一条普通记录",
                icon = Icons.Default.Edit,
                accent = accent,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    "前移后，新期初到旧期初之间的申购、赎回或转账需要补记，才能保证累计盈亏与余额推算准确。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
                DateField(
                    label = "期初时间",
                    at = at,
                    onPick = { picked -> at = if (Dates.localDate(picked) == Dates.localDate(a.baselineAt)) a.baselineAt else picked },
                    maxDate = Dates.localDate(a.baselineAt),
                )
                Spacer(Modifier.height(10.dp))
                val valueInvalid = value.isNotBlank() && !valueValid
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(if (vm.isLiability) "期初欠款" else "期初金额") },
                    prefix = {
                        Text(
                            currency.symbol + " ",
                            style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    isError = valueInvalid,
                    supportingText = if (valueInvalid) ({ Text("请输入有效金额或算式") }) else null,
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = if (a.isInvestment) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { focusManager.clearFocus() },
                    ),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { valueFocused = it.isFocused },
                )
                AnimatedVisibility(
                    visible = valueFocused,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    CalcKeys(
                        input = value,
                        onInput = { value = it },
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                if (a.isInvestment) {
                    Spacer(Modifier.height(10.dp))
                    val costInvalid = cost.isNotBlank() && !costValid
                    OutlinedTextField(
                        value = cost,
                        onValueChange = { cost = it },
                        label = { Text("期初成本") },
                        prefix = {
                            Text(
                                currency.symbol + " ",
                                style = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                            )
                        },
                        placeholder = { Text("留空则等于期初金额") },
                        singleLine = true,
                        isError = costInvalid,
                        supportingText = if (costInvalid) ({ Text("请输入有效金额或算式") }) else null,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { costFocused = it.isFocused },
                    )
                    AnimatedVisibility(
                        visible = costFocused,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        CalcKeys(
                            input = cost,
                            onInput = { cost = it },
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val pillShape = RoundedCornerShape(50)
                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { vm.updateBaseline(at, value, cost) { dismiss() } },
                    enabled = ready,
                    shape = pillShape,
                    interactionSource = saveSource,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(saveSource, 0.96f),
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Structured Liquid Glass sheet replacing the crowded 3-button disable AlertDialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisableAccountOptionSheet(
    vm: AccountEditViewModel,
    accountTint: Color,
    onRecordOutflow: () -> Unit,
    onDisableAnyway: () -> Unit,
    onDismiss: () -> Unit,
) {
    val a = vm.original ?: return
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val currency = LocalCurrency.current

    GlassSheet(onDismissRequest = onDismiss, accent = cs.secondary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "停用账户？",
                subtitle = "收进首页底部「已停用」，历史记录完整保留",
                icon = Icons.Outlined.Block,
                accent = cs.secondary,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccountAvatar(a, accountTint, size = 38.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            (if (vm.isLiability) "当前欠款 " else "当前余额 ") + amount(currency.symbol + Money.format(vm.balanceDisplay)),
                            style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "停用后不再计入净资产。如果这笔钱已经转走，建议先记一笔转出流水，否则净资产会直接少掉这笔余额。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }

            val pillShape = RoundedCornerShape(50)
            val outflowSource = remember { MutableInteractionSource() }
            Button(
                onClick = { runAfterHide { onRecordOutflow() } },
                shape = pillShape,
                interactionSource = outflowSource,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(outflowSource, 0.97f),
            ) {
                Text("记一笔转出", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                val disableSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1.1f)
                        .heightIn(min = 48.dp)
                        .pressScale(disableSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.secondary.copy(alpha = if (dark) 0.22f else 0.14f))
                        .border(0.65.dp, cs.secondary.copy(alpha = 0.42f), pillShape)
                        .clickable(
                            interactionSource = disableSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { runAfterHide { onDisableAnyway() } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("仍然停用", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.secondary)
                }
            }
        }
    }
}

/** Structured Liquid Glass sheet replacing the crowded 3-button delete/disable AlertDialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteAccountOptionSheet(
    vm: AccountEditViewModel,
    onDisableOnly: () -> Unit,
    onDeleteConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val a = vm.original
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hasHistory = !vm.canDelete && vm.counts.hasHistory

    GlassSheet(onDismissRequest = onDismiss, accent = cs.error) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = if (hasHistory) "彻底删除账户？" else "删除账户？",
                subtitle = a?.name?.let { "「$it」" },
                icon = Icons.Outlined.Delete,
                accent = cs.error,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    if (hasHistory) {
                        buildString {
                            append("将彻底删除「${a?.name.orEmpty()}」及其 ${vm.counts.valuations} 条估值")
                            if (vm.counts.flows > 0) append("、${vm.counts.flows} 笔关联流水")
                            if (vm.counts.stocktakes > 0) append("、${vm.counts.stocktakes} 次盘点明细")
                            append("。")
                        }
                    } else {
                        "账户「${a?.name.orEmpty()}」和它的期初记录会被一并删除。"
                    },
                    style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                    color = cs.onSurface,
                )
                if (hasHistory) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "与其他账户之间的转账/买卖会自动转为对方账户的外部转入或转出，其他账户的余额和成本不受影响。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    if (a?.isDisabled == false) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "如果只想从首页隐藏并保留历史，建议选择「仅停用」。",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            val pillShape = RoundedCornerShape(50)
            if (hasHistory && a?.isDisabled == false) {
                val disableSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .pressScale(disableSource, 0.97f)
                        .clip(pillShape)
                        .background(cs.primary.copy(alpha = if (dark) 0.20f else 0.11f))
                        .border(0.7.dp, cs.primary.copy(alpha = 0.38f), pillShape)
                        .clickable(
                            interactionSource = disableSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { runAfterHide { onDisableOnly() } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("仅停用", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.primary)
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val cancelSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .pressScale(cancelSource, 0.96f)
                        .clip(pillShape)
                        .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                        .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                        .clickable(
                            interactionSource = cancelSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = dismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                val deleteSource = remember { MutableInteractionSource() }
                Button(
                    onClick = { runAfterHide { onDeleteConfirm() } },
                    shape = pillShape,
                    interactionSource = deleteSource,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.error,
                        contentColor = cs.onError,
                    ),
                    modifier = Modifier
                        .weight(1.15f)
                        .heightIn(min = 48.dp)
                        .pressScale(deleteSource, 0.96f),
                ) {
                    Text(
                        if (hasHistory) "彻底删除" else "删除",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
