package com.assetboard.ui.account

import com.assetboard.domain.AppClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.CuratedIconPicker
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
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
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
        if (group.isLiability) lockedUntil = null
        if (accountId == null && !pickedType) {
            kind = if (group.id == "default-investment" || (!group.isLiability && group.name == "投资账户")) {
                AccountKind.INVESTMENT
            } else AccountKind.NORMAL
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

    // New accounts only: start of today (00:00:00.000) so same-day flows and bills are legal immediately.
    var baselineAt by mutableStateOf(Dates.startOfDay(AppClock.today()))
    var baselineInput by mutableStateOf("0")
    var costInput by mutableStateOf("")

    private var initialGroupIdSnapshot: String? = initialGroupId
    private var initialKindSnapshot: AccountKind = AccountKind.NORMAL
    private var initialBaselineAtSnapshot: Long = baselineAt
    private var savedExit by mutableStateOf(false)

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
            initialGroupIdSnapshot = groupId
            initialKindSnapshot = kind
            initialBaselineAtSnapshot = baselineAt
            loaded = true
        }
    }

    val group: AccountGroup? get() = groups.firstOrNull { it.id == groupId }
    val isLiability: Boolean get() = group?.isLiability == true

    val isDirty: Boolean
        get() {
            if (!loaded || missing || saving || savedExit) return false
            val a = original
            return if (a == null) {
                name.isNotBlank() ||
                    purpose.isNotBlank() ||
                    institution.isNotBlank() ||
                    cardTail.isNotBlank() ||
                    (kind == AccountKind.INVESTMENT && code.isNotBlank()) ||
                    (!isLiability && lockedUntil != null) ||
                    !includeInTotal ||
                    icon != null ||
                    note.isNotBlank() ||
                    baselineInput != "0" ||
                    (kind == AccountKind.INVESTMENT && costInput.isNotBlank()) ||
                    groupId != initialGroupIdSnapshot ||
                    kind != initialKindSnapshot ||
                    baselineAt != initialBaselineAtSnapshot
            } else {
                val effectiveCode = if (kind == AccountKind.INVESTMENT) code.trim().ifEmpty { null } else null
                val effectiveLock = if (!isLiability) lockedUntil else null
                name.trim() != a.name ||
                    purpose.trim().ifEmpty { null } != a.purpose ||
                    groupId != a.groupId ||
                    kind != a.kind ||
                    institution.trim().ifEmpty { null } != a.institution ||
                    cardTail.trim().ifEmpty { null } != a.cardTail ||
                    effectiveCode != a.code ||
                    effectiveLock != a.lockedUntil ||
                    includeInTotal != a.includeInTotal ||
                    icon?.trim()?.ifEmpty { null } != a.icon ||
                    note.trim().ifEmpty { null } != a.note
            }
        }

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
        code = if (kind == AccountKind.INVESTMENT) code else null,
        lockedUntil = if (!isLiability) lockedUntil else null,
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
            saving = true
            action(
                onSuccess = { saving = false; savedExit = true; onSaved() },
                onFailure = { saving = false },
            ) { repo.updateAccount(id, draft()) }
            return
        }
        // The gate is set before the write starts, so a second tap cannot slip in; a failure
        // (a bad amount, a rejected write) has to release it or 保存 stays disabled for good.
        saving = true
        action(onFailure = { saving = false }) {
            val base = Money.parse(baselineInput) ?: throw LedgerException("期初金额格式不对")
            val cost = costInput.takeIf { it.isNotBlank() }?.let { Money.parse(it) ?: throw LedgerException("期初成本格式不对") }
            val newId = repo.createAccount(draft(), baselineAt, base, cost)
            savedExit = true
            onCreated(newId)
        }
    }

    fun setDisabled(disabled: Boolean, onDone: () -> Unit) {
        val id = accountId ?: return
        action({ savedExit = true; onDone() }) { repo.setDisabled(id, disabled) }
    }

    fun delete(onDone: () -> Unit) {
        val id = accountId ?: return
        val accountName = original?.name ?: name
        action({ savedExit = true; onDone() }) {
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
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    val isNew = accountId == null
    val accountTint = extra.group(vm.group?.colorIndex ?: 0)

    var pickGroup by rememberSaveable { mutableStateOf(false) }
    var iconOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var pickLock by rememberSaveable { mutableStateOf(false) }
    var baselineDialog by rememberSaveable { mutableStateOf(false) }
    var disableDialog by rememberSaveable { mutableStateOf(false) }
    var deleteDialog by rememberSaveable { mutableStateOf(false) }
    var discardDialog by rememberSaveable { mutableStateOf(false) }

    val requestBack = { if (vm.isDirty) discardDialog = true else onBack() }
    BackHandler(enabled = vm.isDirty && !discardDialog) { discardDialog = true }

    GlassScaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "新建账户" else "账户设置") },
                navigationIcon = { HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", requestBack) },
                actions = {
                    val saveSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { vm.save(onCreated, onBack) },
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
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScrollWithIndicator(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(contentPadding = PaddingValues(20.dp)) {
                if (isNew) {
                    SelectField(label = "账户分组", value = vm.group?.name ?: "请选择", onClick = { pickGroup = true })
                    Spacer(Modifier.height(12.dp))
                }
                // The tile next to the name is the account as the list will show it; a corner edit
                // badge signals that tapping opens the icon picker.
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
                    Box(
                        Modifier
                            .size(54.dp)
                            .clickable(onClickLabel = "更换图标") { iconOpen = !iconOpen },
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
                        vm.name,
                        { vm.name = it },
                        label = { Text("名称") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
                if (isNew) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        vm.baselineInput,
                        { vm.baselineInput = it },
                        label = { Text(if (vm.isLiability) "期初欠款" else if (vm.kind == AccountKind.INVESTMENT) "期初市值" else "期初余额") },
                        prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                        singleLine = true,
                        isError = Money.parse(vm.baselineInput) == null,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { iconOpen = !iconOpen }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("图标", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        if (vm.icon == null) "自动匹配" else "自定义",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (vm.icon == null) cs.onSurfaceVariant else accountTint,
                    )
                    Icon(
                        if (iconOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).size(18.dp),
                    )
                }
                AnimatedVisibility(iconOpen) {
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
                if (vm.kind == AccountKind.INVESTMENT) {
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
                    Text("期初", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "从这一天的零点开始记录，期初当天即可正常记账与记流水。以后要补更早的数据，可以把期初前移。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    )
                    BaselineDateField("期初时间", vm.baselineAt, { vm.baselineAt = it })
                    if (vm.kind == AccountKind.INVESTMENT) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            vm.costInput,
                            { vm.costInput = it },
                            label = { Text("期初成本") },
                            prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                            placeholder = { Text("留空则等于期初市值") },
                            supportingText = { Text("这笔钱当初实际投入了多少。填了，盈亏从买入时算起。") },
                            singleLine = true,
                            isError = vm.costInput.isNotBlank() && Money.parse(vm.costInput) == null,
                            textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                            visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                    }
                }
            } else {
                val a = vm.original!!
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
                        trailing = { TextButton(onClick = { baselineDialog = true }) { Text("修改") } },
                    )
                }
            }

            SectionCard {
                ListRow(
                    title = "更多信息",
                    subtitle = "用途、机构、卡号后四位" + when {
                        vm.kind == AccountKind.INVESTMENT -> "、代码、锁定日期"
                        !vm.isLiability -> "、锁定日期"
                        else -> ""
                    },
                    onClick = { moreOpen = !moreOpen },
                    chevron = false,
                    trailing = { Icon(if (moreOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = cs.onSurfaceVariant) },
                )
                AnimatedVisibility(moreOpen) {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(vm.purpose, { vm.purpose = it }, label = { Text("用途") }, placeholder = { Text("如：日常消费、周转资金") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = FieldShape, colors = glassFieldColors())
                        OutlinedTextField(vm.institution, { vm.institution = it }, label = { Text("机构") }, placeholder = { Text("如：中国农业银行、支付宝") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = FieldShape, colors = glassFieldColors())
                        OutlinedTextField(
                            vm.cardTail, { t -> vm.cardTail = t.filter { it.isDigit() }.take(4) },
                            label = { Text("卡号后四位") }, singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = FieldShape,
                            colors = glassFieldColors(),
                        )
                        if (vm.kind == AccountKind.INVESTMENT) {
                            OutlinedTextField(vm.code, { vm.code = it }, label = { Text("基金 / 股票代码") }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = FieldShape, colors = glassFieldColors())
                        }
                        if (!vm.isLiability) {
                            SelectField(
                                label = "锁定至",
                                value = vm.lockedUntil?.let { Dates.date(it) } ?: "不锁定",
                                onClick = { pickLock = true },
                                supportingText = "定期存单、持有期基金等取不出来的到期日，首页会显示剩余天数",
                                icon = if (vm.lockedUntil != null) {
                                    { IconButton(onClick = { vm.lockedUntil = null }) { Icon(Icons.Default.Close, "清除") } }
                                } else null,
                            )
                        }
                    }
                }
            }

            SectionCard {
                ListRow(
                    title = "计入净资产",
                    subtitle = "关掉后照常记录，但不算进总资产和净资产，比如替别人保管的钱",
                    trailing = { Switch(checked = vm.includeInTotal, onCheckedChange = { vm.includeInTotal = it }) },
                    chevron = false,
                )
                RowDivider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    OutlinedTextField(vm.note, { vm.note = it }, label = { Text("备注") }, minLines = 2, modifier = Modifier.fillMaxWidth(), shape = FieldShape, colors = glassFieldColors())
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
            leading = { Dot(extra.group(it.colorIndex)) },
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
        BaselineDialog(vm, onDismiss = { baselineDialog = false })
    }
    if (disableDialog) {
        AlertDialog(
            onDismissRequest = { disableDialog = false },
            title = { Text("停用账户？") },
            text = {
                Text(
                    "余额仍为 ${amount(currency.symbol + Money.format(vm.balanceDisplay))}，停用后不计入净资产。" +
                        "\n\n如果这笔钱已经转走，请先记一笔转出，否则净资产会凭空少掉这笔钱。",
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { disableDialog = false; onRecordOutflow(vm.accountId!!) }) { Text("记一笔转出") }
                    TextButton(onClick = { disableDialog = false; vm.setDisabled(true, onBack) }) { Text("仍然停用") }
                }
            },
            dismissButton = { TextButton(onClick = { disableDialog = false }) { Text("取消") } },
        )
    }
    if (discardDialog) {
        ConfirmDialog(
            title = "放弃未保存的修改？",
            text = "当前对账户设置的修改尚未保存，离开后不会生效。",
            confirmLabel = "放弃修改",
            destructive = true,
            onConfirm = { discardDialog = false; onBack() },
            onDismiss = { discardDialog = false },
        )
    }
    if (deleteDialog) {
        val a = vm.original
        val hasHistory = !vm.canDelete && vm.counts.hasHistory
        val hasStocktakes = vm.counts.stocktakes > 0
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text(if (hasHistory) "彻底删除账户？" else "删除账户？") },
            text = {
                Text(
                    if (hasHistory) {
                        buildString {
                            if (hasStocktakes) {
                                append("该账户参与过 ${vm.counts.stocktakes} 次历史盘点，彻底删除将重算历史净值曲线；若仅不再使用，推荐选择「停用账户」以完整保留历史净值点。\n\n")
                            }
                            append("将彻底删除「${a?.name.orEmpty()}」及其 ${vm.counts.valuations} 条估值")
                            if (vm.counts.flows > 0) append("、${vm.counts.flows} 笔关联流水")
                            if (vm.counts.stocktakes > 0) append("、${vm.counts.stocktakes} 次盘点明细")
                            append("。与其他账户之间的转账/买卖会自动转为对方账户的外部转入或转出，其他账户的余额和成本不受影响。")
                            if (!hasStocktakes && a?.isDisabled == false) {
                                append("\n\n如果只想从首页隐藏并保留历史，可选择「改为停用账户」。")
                            }
                        }
                    } else {
                        "账户「${a?.name.orEmpty()}」和它的期初记录会被删除。"
                    },
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (hasHistory && (hasStocktakes || a?.isDisabled == false)) {
                        Button(
                            onClick = {
                                deleteDialog = false
                                if (a?.isDisabled == true) onBack() else vm.setDisabled(true, onBack)
                            },
                            shape = RoundedCornerShape(50),
                        ) {
                            Text("改为停用账户")
                        }
                    }
                    TextButton(onClick = { deleteDialog = false; vm.delete(onDeleted) }) {
                        Text(if (hasHistory) "彻底删除" else "删除", color = cs.error)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun BaselineDateField(
    label: String,
    at: Long,
    onPick: (Long) -> Unit,
    maxDate: java.time.LocalDate = AppClock.today(),
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val isMidnight = at == Dates.startOfDay(Dates.localDate(at))
    SelectField(
        label = label,
        value = if (isMidnight) Dates.date(at) else Dates.dateTime(at),
        onClick = { open = true },
        icon = { Icon(Icons.Default.CalendarMonth, null) },
    )
    if (open) {
        DatePickDialog(
            initial = Dates.localDate(at),
            maxDate = maxDate,
            onDismiss = { open = false },
            onPick = { date ->
                open = false
                onPick(Dates.startOfDay(date))
            },
        )
    }
}

@Composable
private fun IconPicker(selected: String?, tint: Color, onPick: (String?) -> Unit) {
    CuratedIconPicker(selected = selected, tint = tint, onPick = onPick)
}

@Composable
private fun BaselineDialog(vm: AccountEditViewModel, onDismiss: () -> Unit) {
    val a = vm.original ?: return
    val cs = MaterialTheme.colorScheme
    val currency = LocalCurrency.current
    val hidden = LocalHideAmounts.current
    var at by rememberSaveable { mutableStateOf(a.baselineAt) }
    var value by rememberSaveable { mutableStateOf(Money.toInput(vm.baselineDisplay)) }
    var cost by rememberSaveable {
        mutableStateOf(a.baselineCost?.let { Money.toInput(if (vm.isLiability) -it else it) }.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改期初") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "期初只能前移。选定日期后记为当天零点（00:00），方便补记当天流水；原期初记录保留为一条普通记录。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                BaselineDateField(
                    label = "期初时间",
                    at = at,
                    onPick = { pickedStart -> at = minOf(pickedStart, a.baselineAt) },
                    maxDate = Dates.localDate(a.baselineAt),
                )
                OutlinedTextField(
                    value,
                    { value = it },
                    label = { Text(if (vm.isLiability) "期初欠款" else "期初金额") },
                    prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                    singleLine = true,
                    isError = Money.parse(value) == null,
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                if (a.isInvestment) {
                    OutlinedTextField(
                        cost,
                        { cost = it },
                        label = { Text("期初成本") },
                        prefix = { Text(currency.symbol + " ", style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), color = cs.onSurfaceVariant) },
                        placeholder = { Text("留空则等于期初金额") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.updateBaseline(at, value, cost, onDismiss) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
