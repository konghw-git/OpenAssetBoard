package com.assetboard.ui.overview

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.assetboard.domain.LedgerException
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.SwipeAction
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.LocalSwipeAtRest
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import com.assetboard.ui.components.SwipeGroup
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.rememberSwipeGroup
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.StyledIconTile
import com.assetboard.ui.components.buildMonotoneCubicPath
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.domain.GoalProgress
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.ambient
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.rememberAmbient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.auroraSurface
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.theme.OnAurora
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.platform.LocalDensity
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.PullToCreateBox
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import com.assetboard.ui.bill.BillCard
import com.assetboard.ui.bill.BillSheet
import com.assetboard.ui.bill.billViewModel
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.FoodDraft
import com.assetboard.data.MeasurementDraft
import com.assetboard.domain.Dates
import com.assetboard.domain.Ledger
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.domain.Liquidity
import com.assetboard.domain.NetWorthPoint
import com.assetboard.domain.NetWorthTrend
import com.assetboard.domain.health.Energy
import com.assetboard.domain.health.Health
import com.assetboard.ui.health.FoodEditSheet
import com.assetboard.ui.health.FoodState
import com.assetboard.ui.health.HealthEditSheet
import com.assetboard.ui.health.HealthState
import com.assetboard.ui.health.gradeColor
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.ListRow
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import com.assetboard.domain.CurrencyUnit
import com.assetboard.ui.components.CuratedIconPicker
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.MoneyText
import com.assetboard.ui.components.LocalHideAmounts
import kotlinx.coroutines.launch
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.amount
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.SettingsAction
import com.assetboard.ui.components.SwapText
import com.assetboard.ui.components.glassControlSurface
import com.assetboard.ui.components.Sparkline
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.components.scrollIndicator

data class AccountRowUi(
    val account: Account,
    val colorIndex: Int,
    /** Debts positive. */
    val display: Long,
    val counted: Boolean,
    val lockDays: Long?,
    val pnl: Long?,
    /** Holds nothing but its baseline, so a left swipe deletes it; otherwise it is disabled. */
    val deletable: Boolean = false,
    val stocktakeCount: Int = 0,
)

data class GroupUi(val group: AccountGroup, val subtotal: Long, val rows: List<AccountRowUi>)

data class AllocationUi(val group: AccountGroup, val value: Long)

data class OverviewState(
    val totals: Ledger.Totals,
    val groups: List<GroupUi>,
    val disabled: List<AccountRowUi>,
    val allocation: List<AllocationUi>,
    val history: List<NetWorthPoint>,
    val changeSinceLast: Long?,
    val hasAccounts: Boolean,
    val liquidity: Liquidity,
    val comparisons: List<NetWorthTrend.PeriodComparison> = emptyList(),
)

fun buildOverview(l: LedgerData, now: Long = AppClock.millis()): OverviewState {
    val stocktakeCounts = l.snapshotItems.groupingBy { it.accountId }.eachCount()
    fun row(a: Account): AccountRowUi {
        val g = l.groupById[a.groupId]
        val snapCount = stocktakeCounts[a.id] ?: 0
        return AccountRowUi(
            account = a,
            colorIndex = g?.colorIndex ?: 0,
            display = l.toDisplay(a.id, l.currentBalance(a.id)),
            counted = a.includeInTotal && !a.isDisabled,
            lockDays = a.lockedUntil?.let { Dates.daysBetween(now, it) }?.takeIf { it > 0 },
            pnl = if (a.isInvestment) l.pnl(a) else null,
            deletable = l.flowsOf(a.id).isEmpty() && l.valuationsOf(a.id).size <= 1 && snapCount == 0,
            stocktakeCount = snapCount,
        )
    }
    val activeByGroup = l.accounts.filterNot { it.isDisabled }.groupBy { it.groupId }
    val groups = l.groups.map { g ->
        val rows = activeByGroup[g.id].orEmpty().map(::row)
        GroupUi(g, rows.filter { it.counted }.sumOf { it.display }, rows)
    }
    val allocation = groups
        .filter { !it.group.isLiability }
        .map { gu -> AllocationUi(gu.group, gu.rows.filter { it.counted }.sumOf { maxOf(0L, it.display) }) }
        .filter { it.value > 0 }
    val history = l.netWorthSeries()
    val totals = l.currentTotals()
    return OverviewState(
        totals = totals,
        groups = groups,
        disabled = l.accounts.filter { it.isDisabled }.map(::row),
        allocation = allocation,
        history = history,
        changeSinceLast = history.lastOrNull()?.let { totals.netWorth - it.netWorth },
        hasAccounts = l.accounts.isNotEmpty(),
        liquidity = l.liquidity(now),
        comparisons = NetWorthTrend.liveComparisons(l, now),
    )
}

class OverviewViewModel(private val container: AppContainer) : ActionViewModel(container) {
    /** The page's single data channel: screens collect this, never the repository directly. */
    val ledger = container.repository.ledger

    val state: StateFlow<OverviewState?> = container.repository.ledger
        .map { it?.let { l -> buildOverview(l) } }
        .flowOn(Dispatchers.Default)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            container.repository.ledger.value?.let { buildOverview(it) },
        )

    val health: StateFlow<HealthState?> = combine(container.health.profile, container.health.measurements, ::HealthState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val food: StateFlow<FoodState?> = combine(container.food.entries, container.health.profile, container.health.measurements, ::FoodState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val goal: StateFlow<Long?> = container.goal.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setGoal(cents: Long?) = action { container.goal.set(cents) }

    fun setCurrencyCode(code: String) = action { container.goal.setCurrencyCode(code) }

    fun moveAccountInGroup(accountId: String, delta: Int) = action { container.repository.moveAccountInGroup(accountId, delta) }

    fun emitDeletedSnapshotUndo(deleted: com.assetboard.data.DeletedSnapshot) {
        _events.tryEmit(UndoEvent("已删除 ${Dates.date(deleted.snapshot.at)} 的盘点") { container.repository.restoreSnapshot(deleted) })
    }

    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events

    /**
     * A left swipe on an account: one holding only its baseline is deleted, one with history is
     * disabled (its records stay; it moves to 已停用). Either can be undone.
     */
    fun remove(r: AccountRowUi) = action {
        val repo = container.repository
        val name = "「" + r.account.name.take(12) + "」"
        if (r.deletable && repo.canDelete(r.account.id)) {
            val gone = repo.deleteAccount(r.account.id)
            _events.tryEmit(UndoEvent("已删除$name") { repo.restoreAccount(gone) })
        } else {
            repo.setDisabled(r.account.id, true)
            // The undo bar is a sentence, not a MoneyText: it is masked here when amounts are hidden.
            val shown = if (container.settings.hideAmounts.value) MASKED else Money.format(r.display)
            val note = if (r.counted && r.display != 0L) "，$shown 不再计入" else ""
            _events.tryEmit(UndoEvent("已停用$name$note") { repo.setDisabled(r.account.id, false) })
        }
    }

    fun enableAccount(r: AccountRowUi) = action {
        val repo = container.repository
        repo.setDisabled(r.account.id, false)
        _events.tryEmit(UndoEvent("已恢复启用「${r.account.name.take(12)}」") { repo.setDisabled(r.account.id, true) })
    }

    fun deleteAccountPermanently(r: AccountRowUi) = action {
        val repo = container.repository
        val gone = repo.deleteAccountCascade(r.account.id)
        _events.tryEmit(UndoEvent("已彻底删除「${r.account.name.take(12)}」") { repo.restoreAccount(gone) })
    }

    /** The inline edit after a right swipe: a valuation now, if the amount changed. */
    fun setBalance(r: AccountRowUi, input: String, noun: String, onDone: () -> Unit) = action(onDone) {
        val value = Money.parse(input) ?: throw LedgerException("金额格式不对")
        if (value == r.display) return@action
        val repo = container.repository
        val id = repo.addValuation(r.account.id, AppClock.millis(), value, null)
        val shown = if (container.settings.hideAmounts.value) MASKED else Money.format(value)
        _events.tryEmit(UndoEvent("「${r.account.name.take(12)}」$noun 改为 $shown") { repo.deleteValuation(id) })
    }

    fun saveFood(draft: FoodDraft, onDone: () -> Unit) = action(onSuccess = onDone) {
        val savedId = container.food.save(draft)
        val totalCal = Energy.scaled(draft.energyCal, draft.per, draft.amount)
        val trimmedName = draft.name?.trim()?.takeIf { it.isNotEmpty() }?.take(12)
        val summary = when {
            draft.energyUnrecorded && trimmedName != null -> "「$trimmedName」"
            else -> {
                val shown = if (container.settings.hideAmounts.value) MASKED else "${Energy.kcal(totalCal)} kcal"
                val label = trimmedName?.let { "「$it」 " }.orEmpty()
                "$label$shown"
            }
        }
        _events.tryEmit(UndoEvent("已记一笔饮食 · $summary") { container.food.delete(savedId) })
    }

    fun saveHealth(draft: MeasurementDraft, overwrite: Boolean, onDone: () -> Unit) = action(onSuccess = onDone) {
        val savedId = container.health.save(draft, overwrite)
        val shown = if (container.settings.hideAmounts.value) MASKED else "${Health.kg(draft.weightG)} kg"
        if (overwrite) {
            _events.tryEmit(UndoEvent("已更新体重 $shown", undo = null))
        } else {
            _events.tryEmit(UndoEvent("已记录体重 $shown") { container.health.delete(savedId) })
        }
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    private var startingAccount = false

    fun startFirstAccount(open: () -> Unit) {
        if (startingAccount) return
        startingAccount = true
        action(onSuccess = { startingAccount = false; open() }, onFailure = { startingAccount = false }) {
            container.repository.seedDefaultGroups()
            ledger.first { it?.groups?.isNotEmpty() == true }
        }
    }
}

@Composable
fun OverviewScreen(
    onOpenAccount: (String) -> Unit,
    onStocktake: () -> Unit,
    onEditStocktake: (String) -> Unit,
    onTrend: () -> Unit,
    onSettings: () -> Unit,
    onAddAccount: (String?) -> Unit,
    onHealth: (record: Boolean) -> Unit = {},
    onFood: (record: Boolean) -> Unit = {},
    onBills: () -> Unit = {},
    onGroups: () -> Unit = {},
    onRestoreBackup: () -> Unit = onSettings,
    onOpenSyncAccount: () -> Unit = onSettings,
    onOpenAccountPeriod: ((String, LongRange) -> Unit)? = null,
    billRequested: Boolean = false,
    onBillHandled: () -> Unit = {},
) {
    val container = LocalContainer.current
    val vm: OverviewViewModel = viewModel { OverviewViewModel(container) }
    val billVm = billViewModel("overview")
    val ledger by vm.ledger.collectAsStateWithLifecycle()
    val pendingSnapshotUndo by container.repository.pendingSnapshotUndo.collectAsStateWithLifecycle()
    LaunchedEffect(pendingSnapshotUndo?.snapshot?.id) {
        val deleted = pendingSnapshotUndo ?: return@LaunchedEffect
        container.repository.consumeSnapshotUndo(deleted.snapshot.id) ?: return@LaunchedEffect
        vm.emitDeletedSnapshotUndo(deleted)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val foodState by vm.food.collectAsStateWithLifecycle()
    val healthState by vm.health.collectAsStateWithLifecycle()
    val goal by vm.goal.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val snackbar = remember { SnackbarHostState() }
    UndoMessages(vm.events, snackbar, vm::undo)
    UndoMessages(billVm.events, snackbar, billVm::undo)
    // Account rows: one open by a swipe at a time, one being edited in place at a time.
    val swipe = rememberSwipeGroup()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(editing != null) { editing = null }
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) swipe.closeAll() }
    // 记一笔: a new bill (true), or quick health/diet sheets.
    var recording by rememberSaveable { mutableStateOf(false) }
    var quickFoodOpen by rememberSaveable { mutableStateOf(false) }
    var quickHealthOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(billRequested) {
        if (billRequested) {
            editing = null
            recording = true
            onBillHandled()
        }
    }
    if (recording) BillSheet(null, billVm, onDismiss = { recording = false }, onAddAccount = { onAddAccount(null) })
    if (quickFoodOpen) {
        FoodEditSheet(
            existing = null,
            date = AppClock.today(),
            recent = foodState?.recent.orEmpty(),
            onDismiss = { quickFoodOpen = false },
            onSave = { draft -> vm.saveFood(draft) { quickFoodOpen = false } },
            onSaveAgain = { draft, reset -> vm.saveFood(draft) { reset() } },
            onDelete = { quickFoodOpen = false },
        )
    }
    if (quickHealthOpen) {
        HealthEditSheet(
            existing = null,
            records = healthState?.records.orEmpty(),
            profile = healthState?.profile,
            onDismiss = { quickHealthOpen = false },
            onSave = { draft, overwrite -> vm.saveHealth(draft, overwrite) { quickHealthOpen = false } },
            onDelete = { quickHealthOpen = false },
        )
    }
    // Pull and the header shortcut open the same bill editor.
    val pull = rememberPullToCreate(
        enabled = editing == null && !recording && !quickFoodOpen && !quickHealthOpen,
    ) { swipe.closeAll(); editing = null; recording = true }
    val rows = RowActions(
        swipe = swipe,
        editing = editing,
        onEdit = { id -> swipe.closeAll(); editing = id },
        onRemove = vm::remove,
        onSetBalance = { r, input, noun -> vm.setBalance(r, input, noun) { if (editing == r.account.id) editing = null } },
        onMove = vm::moveAccountInGroup,
    )
    var cashOpen by rememberSaveable { mutableStateOf(false) }
    state?.takeIf { cashOpen }?.let { s ->
        CashSheet(s, onOpenAccount = { cashOpen = false; onOpenAccount(it) }, onDismiss = { cashOpen = false })
    }
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    state?.takeIf { goalOpen }?.let { s ->
        GoalDialog(goal, s.totals.netWorth, onDismiss = { goalOpen = false }) { vm.setGoal(it) }
    }
    var selectedPeriodKey by rememberSaveable { mutableStateOf(NetWorthTrend.ComparePeriod.YESTERDAY.key) }
    var changeOpen by rememberSaveable { mutableStateOf(false) }
    if (changeOpen) {
        ledger?.let {
            LiveChangeSheet(
                ledger = it,
                initialPeriodKey = selectedPeriodKey,
                onOpenAccount = { id ->
                    changeOpen = false
                    onOpenAccount(id)
                },
                onOpenAccountWithPeriod = { id, period ->
                    changeOpen = false
                    if (onOpenAccountPeriod != null) {
                        onOpenAccountPeriod(id, period)
                    } else {
                        container.repository.setPendingAccountPeriod(id, period)
                        onOpenAccount(id)
                    }
                },
                onDismiss = { changeOpen = false },
            )
        }
    }
    var currencyOpen by rememberSaveable { mutableStateOf(false) }
    val activeCurrency by container.settings.currency.collectAsStateWithLifecycle()
    if (currencyOpen) {
        ListPickerDialog(
            title = "货币单位",
            items = CurrencyUnit.entries,
            label = { it.displayName },
            subtitle = { if (it == activeCurrency) "当前使用" else it.code },
            selected = { it == activeCurrency },
            onPick = {
                container.settings.setCurrency(it)
                vm.setCurrencyCode(it.code)
                currencyOpen = false
            },
            onDismiss = { currencyOpen = false },
        )
    }
    var iconPickerGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    val groupIcons by container.settings.groupIcons.collectAsStateWithLifecycle()
    iconPickerGroupId?.let { gid ->
        val targetGroup = state?.groups?.firstOrNull { it.group.id == gid }?.group
        if (targetGroup == null) {
            iconPickerGroupId = null
        } else {
            GroupIconPickerDialog(
                group = targetGroup,
                selected = groupIcons[gid],
                onPick = { key -> container.settings.setGroupIcon(gid, key) },
                onDismiss = { iconPickerGroupId = null },
            )
        }
    }
    val hero: @Composable (OverviewState) -> Unit = { s ->
        Hero(
            s, goal, selectedPeriodKey, onStocktake,
            onGoal = { goalOpen = true },
            onCash = { cashOpen = true },
            onChange = { changeOpen = true },
            onSelectPeriod = { selectedPeriodKey = it },
            onCurrency = { currencyOpen = true },
        )
    }

    val ambient = rememberAmbient()
    Box(Modifier.fillMaxSize().ambient(ambient)) {
        CompositionLocalProvider(LocalAmbient provides ambient, LocalCurrency provides activeCurrency) {
        Scaffold(
            containerColor = Color.Transparent,
            // Clear of the floating tab bar, which the page runs on under.
            snackbarHost = { GlassSnackbarHost(snackbar, Modifier.padding(bottom = TabPageBottomInset)) },
            topBar = {
                val actions: @Composable RowScope.() -> Unit = {
                    HeaderAction(Icons.AutoMirrored.Filled.ShowChart, "净值趋势", onTrend)
                    if (state?.hasAccounts == true) {
                        val billSource = remember { MutableInteractionSource() }
                        val chipStyle = glass
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 2.dp)
                                .clickable(
                                    interactionSource = billSource,
                                    indication = null,
                                    role = androidx.compose.ui.semantics.Role.Button,
                                    onClick = { recording = true },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                Modifier
                                    .height(36.dp)
                                    .pressScale(billSource, 0.95f)
                                    .glassControlSurface(RoundedCornerShape(50), chipStyle)
                                    .clip(RoundedCornerShape(50))
                                    .padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.ReceiptLong, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("记一笔", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                            }
                        }
                    } else if (state != null) {
                        HeaderAction(Icons.Default.Add, "新建账户", { vm.startFirstAccount { onAddAccount(null) } })
                    }
                    SettingsAction(onSettings)
                }
                AssetsArtHeader(actions = actions)
            },
        ) { padding ->
            val s = state
            when {
                s == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                !s.hasAccounts -> Welcome(
                    Modifier.padding(padding),
                    onStart = { vm.startFirstAccount { onAddAccount(null) } },
                    onRestore = onRestoreBackup,
                    onSyncAccount = onOpenSyncAccount,
                )
                else -> BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
                    if (maxWidth >= 600.dp) {
                        val wideScroll = rememberScrollState()
                        LaunchedEffect(wideScroll.isScrollInProgress) { if (wideScroll.isScrollInProgress) swipe.closeAll() }
                        PullToCreateBox(pull, PULL_HINT, PULL_ARMED, Modifier.fillMaxSize(), icon = Icons.AutoMirrored.Outlined.ReceiptLong) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .imePadding()
                                    .verticalScrollWithIndicator(wideScroll)
                                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                            ) {
                                AdaptiveBentoColumns(horizontalGap = 14.dp, verticalGap = 12.dp) {
                                    Box(Modifier.appear(0)) { hero(s) }
                                    Box(Modifier.appear(1)) {
                                        Tiles(
                                            food = foodState,
                                            health = healthState,
                                            onFood = { onFood(false) },
                                            onQuickFood = { quickFoodOpen = true },
                                            onHealth = { onHealth(false) },
                                            onQuickHealth = { quickHealthOpen = true },
                                        )
                                    }
                                    ledger?.let { l -> Box(Modifier.appear(2)) { BillCard(l, onBills, onRecord = { recording = true }) } }
                                    if (s.history.isNotEmpty()) Box(Modifier.appear(3)) { TrendCard(s, onTrend) }
                                    Box(Modifier.appear(4)) {
                                        AccountsCard(
                                            s, groupIcons, onOpenAccount, onAddAccount, onGroups,
                                            onPickGroupIcon = { iconPickerGroupId = it.id },
                                            rows = rows,
                                        )
                                    }
                                    if (s.history.isNotEmpty()) Box(Modifier.appear(5)) { RecentStocktakes(s, onEditStocktake) }
                                    if (s.disabled.isNotEmpty()) DisabledCard(s.disabled, onOpenAccount, vm::enableAccount, vm::deleteAccountPermanently)
                                }
                            }
                        }
                    } else {
                        PullToCreateBox(pull, PULL_HINT, PULL_ARMED, Modifier.fillMaxSize(), icon = Icons.AutoMirrored.Outlined.ReceiptLong) {
                            LazyColumn(
                                Modifier.fillMaxSize().imePadding().scrollIndicator(listState),
                                state = listState,
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                item(key = "hero") { Box(Modifier.appear(0)) { hero(s) } }
                                item(key = "tiles") {
                                    Box(Modifier.appear(1)) {
                                        Tiles(
                                            food = foodState,
                                            health = healthState,
                                            onFood = { onFood(false) },
                                            onQuickFood = { quickFoodOpen = true },
                                            onHealth = { onHealth(false) },
                                            onQuickHealth = { quickHealthOpen = true },
                                        )
                                    }
                                }
                                ledger?.let { l -> item(key = "bills") { Box(Modifier.appear(2)) { BillCard(l, onBills, onRecord = { recording = true }) } } }
                                accountSections(
                                    s, groupIcons, onOpenAccount, onAddAccount, onGroups,
                                    onPickGroupIcon = { iconPickerGroupId = it.id },
                                    onEnableDisabled = vm::enableAccount, onDeleteDisabled = vm::deleteAccountPermanently,
                                    rows = rows, first = 3,
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private const val PULL_HINT = "下拉记一笔"
private const val PULL_ARMED = "松手记一笔"

/**
 * Adaptive 2-column masonry layout for wide/foldable screens: measures every dashboard card at its
 * true height and greedily places each card into whichever column is currently shorter, preventing
 * lopsided dead whitespace as groups expand or cards appear/disappear.
 */
@Composable
private fun AdaptiveBentoColumns(
    horizontalGap: Dp,
    verticalGap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val hGap = horizontalGap.roundToPx()
        val vGap = verticalGap.roundToPx()
        val colWidth = ((constraints.maxWidth - hGap) / 2).coerceAtLeast(0)
        val childConstraints = constraints.copy(minWidth = colWidth, maxWidth = colWidth, minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity)
        val colY = intArrayOf(0, 0)
        val placed = measurables.map { m ->
            val p = m.measure(childConstraints)
            val col = if (colY[0] <= colY[1]) 0 else 1
            val y = colY[col]
            colY[col] = y + p.height + vGap
            Triple(p, col, y)
        }
        val totalHeight = (maxOf(colY[0], colY[1]) - vGap).coerceAtLeast(0)
        layout(constraints.maxWidth, totalHeight) {
            placed.forEach { (p, col, y) ->
                val x = if (col == 0) 0 else colWidth + hGap
                p.placeRelative(x, y)
            }
        }
    }
}

/**
 * Compact editorial top bar for the Assets tab: a hand-drawn doodle icon beside stylized serif
 * "资产" wordmark with subtle brush flourish, zero subtitle clutter, and glass action chips.
 */
@Composable
private fun AssetsArtHeader(actions: @Composable RowScope.() -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val wordBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFFF6FBF9), Color(0xFFAEDDCE)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF0E1D19), Color(0xFF1E5649), Color(0xFF2B6978)))
    }
    val flourishColor = if (dark) Color(0xFF7BC4FA) else Color(0xFF2E7D6B)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 4.dp),
    ) {
        val stack = maxWidth / LocalDensity.current.fontScale < 285.dp
        val brand: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssetsDoodleIcon(Modifier.size(32.dp))
                Spacer(Modifier.width(7.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text(
                        "资产",
                        style = TextStyle(
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Black,
                            fontSize = 27.sp,
                            letterSpacing = 1.5.sp,
                            brush = wordBrush,
                        ),
                        maxLines = 1,
                        modifier = Modifier.semantics { heading() },
                    )
                    Canvas(Modifier.width(44.dp).height(4.dp).offset(y = (-2).dp)) {
                        val p = Path().apply {
                            moveTo(1.dp.toPx(), size.height * 0.78f)
                            quadraticTo(size.width * 0.45f, 0f, size.width - 1.dp.toPx(), size.height * 0.52f)
                        }
                        drawPath(
                            p,
                            color = flourishColor.copy(alpha = 0.52f),
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
            }
        }
        if (stack) {
            Column(Modifier.fillMaxWidth()) {
                brand()
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                brand()
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, content = actions)
            }
        }
    }
}

/** Playful hand-drawn editorial doodle icon: watercolor glow + sketched coin-sprout + sparkles. */
@Composable
private fun AssetsDoodleIcon(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val ink = if (dark) Color(0xFFEAF6F2) else Color(0xFF152924)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF28856E)
    val gold = if (dark) Color(0xFFF0CF85) else Color(0xFFD99A2E)
    val sky = if (dark) Color(0xFF7BC4FA) else Color(0xFF3E8EE0)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // Soft pastel watercolor splashes behind the ink sketch.
        drawCircle(mint.copy(alpha = if (dark) 0.24f else 0.18f), w * 0.34f, Offset(w * 0.44f, h * 0.56f))
        drawCircle(gold.copy(alpha = if (dark) 0.22f else 0.20f), w * 0.22f, Offset(w * 0.72f, h * 0.30f))
        drawCircle(sky.copy(alpha = if (dark) 0.16f else 0.12f), w * 0.18f, Offset(w * 0.26f, h * 0.30f))

        val stroke = Stroke(width = 1.75.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        // Hand-sketched slightly organic coin circle.
        val coin = Path().apply {
            moveTo(w * 0.46f, h * 0.26f)
            cubicTo(w * 0.69f, h * 0.25f, w * 0.76f, h * 0.42f, w * 0.74f, h * 0.60f)
            cubicTo(w * 0.72f, h * 0.79f, w * 0.56f, h * 0.87f, w * 0.38f, h * 0.84f)
            cubicTo(w * 0.19f, h * 0.80f, w * 0.14f, h * 0.63f, w * 0.18f, h * 0.45f)
            cubicTo(w * 0.22f, h * 0.31f, w * 0.33f, h * 0.26f, w * 0.46f, h * 0.26f)
        }
        drawPath(coin, color = ink, style = stroke)

        // Sketchy rising growth curve inside the coin.
        val curve = Path().apply {
            moveTo(w * 0.30f, h * 0.64f)
            quadraticTo(w * 0.42f, h * 0.58f, w * 0.47f, h * 0.49f)
            quadraticTo(w * 0.52f, h * 0.41f, w * 0.60f, h * 0.43f)
        }
        drawPath(curve, color = mint, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))

        // Playful hand-drawn 4-point star sparkle top-right.
        val sx = w * 0.80f
        val sy = h * 0.21f
        val sr = w * 0.11f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(star, color = gold)
        // Tiny companion dot sparkle.
        drawCircle(ink.copy(alpha = 0.75f), 1.3.dp.toPx(), Offset(w * 0.20f, h * 0.22f))
    }
}

private fun LazyListScope.accountSections(
    s: OverviewState,
    groupIcons: Map<String, String>,
    onOpenAccount: (String) -> Unit,
    onAddAccount: (String?) -> Unit,
    onGroups: () -> Unit,
    onPickGroupIcon: (AccountGroup) -> Unit,
    onEnableDisabled: (AccountRowUi) -> Unit,
    onDeleteDisabled: (AccountRowUi) -> Unit,
    rows: RowActions,
    first: Int,
) {
    item(key = "accounts") { Box(Modifier.appear(first)) { AccountsCard(s, groupIcons, onOpenAccount, onAddAccount, onGroups, onPickGroupIcon, rows) } }
    if (s.disabled.isNotEmpty()) item(key = "disabled") { DisabledCard(s.disabled, onOpenAccount, onEnableDisabled, onDeleteDisabled) }
}

/**
 * Complete, always-visible macOS clear frosted glass net-worth card: primary figure, currency
 * switcher, change pill, asset/debt totals, inline allocation bar and compact cash/goal tiles.
 */
@Composable
private fun Hero(
    s: OverviewState,
    goal: Long?,
    selectedPeriodKey: String,
    onStocktake: () -> Unit,
    onGoal: () -> Unit,
    onCash: () -> Unit,
    onChange: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onCurrency: () -> Unit,
) {
    val aurora = AppTheme.extra.aurora
    Box(Modifier.fillMaxWidth().auroraSurface(MaterialTheme.shapes.extraLarge, aurora).padding(horizontal = 18.dp, vertical = 14.dp)) {
        OnAurora { HeroContent(s, goal, selectedPeriodKey, onStocktake, onGoal, onCash, onChange, onSelectPeriod, onCurrency) }
    }
}

@Composable
private fun HeroContent(
    s: OverviewState,
    goal: Long?,
    selectedPeriodKey: String,
    onStocktake: () -> Unit,
    onGoal: () -> Unit,
    onCash: () -> Unit,
    onChange: () -> Unit,
    onSelectPeriod: (String) -> Unit,
    onCurrency: () -> Unit,
) {
    val extra = AppTheme.extra
    val aurora = extra.aurora
    val settings = LocalContainer.current.settings
    val currency = LocalCurrency.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hairline = if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF101917).copy(alpha = 0.08f)
    val net = s.totals.netWorth
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // The eye hides every amount, here and wherever else one is shown, and on the widget.
                val container = LocalContainer.current
                val context = androidx.compose.ui.platform.LocalContext.current
                val hidden = LocalHideAmounts.current
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("净资产", color = extra.onHeroMuted, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    val eyeSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = eyeSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = {
                                    settings.setBool(settings.hideAmounts, !hidden)
                                    container.appScope.launch { com.assetboard.widget.NetWorthWidget.refresh(context) }
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .pressScale(eyeSource, 0.90f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                if (hidden) "显示金额" else "隐藏金额",
                                tint = extra.onHeroMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    val currencySource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = currencySource,
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "切换货币单位",
                                onClick = onCurrency,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            currency.code,
                            color = extra.onHeroMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier
                                .pressScale(currencySource, 0.93f)
                                .clip(RoundedCornerShape(50))
                                .background(aurora.pane)
                                .border(0.65.dp, aurora.paneRim, RoundedCornerShape(50))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    s.history.lastOrNull()?.let { "上次盘点 · ${Dates.relative(it.snapshot.at)}" } ?: "还没有盘点过",
                    color = extra.onHeroMuted.copy(alpha = 0.80f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (s.hasAccounts) {
                PrimaryActionButton(
                    Icons.Rounded.Checklist,
                    "盘点",
                    onStocktake,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (dark) Color(0xFFF0F6F8) else Color(0xFF15221F),
                        contentColor = if (dark) Color(0xFF10191C) else Color.White,
                    ),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            if (!LocalHideAmounts.current) {
                Text(
                    currency.symbol,
                    style = MaterialTheme.typography.titleLarge, color = extra.onHeroMuted,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp, end = 4.dp),
                )
            }
            Text(
                amount(Money.format(net)),
                style = MaterialTheme.typography.displayMedium.merge(NumberStyle), color = extra.onHero,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }
        if (s.comparisons.isNotEmpty()) {
            val active = s.comparisons.firstOrNull { it.period.key == selectedPeriodKey } ?: s.comparisons.first()
            val c = active.effect
            val hidden = LocalHideAmounts.current
            val reducedMotion = rememberReducedMotion()
            val haptic = LocalHapticFeedback.current
            val shownChange = if (hidden || reducedMotion) c else animatedCents(c, durationMs = 240)
            val tone = if (hidden || c == 0L) extra.onHeroMuted else extra.signed(c)
            val prefix = if (active.period == NetWorthTrend.ComparePeriod.YESTERDAY && !active.exactAnchor) {
                "较 ${Dates.short(active.change.baseline.snapshot.at)} "
            } else {
                "${active.period.label} "
            }
            val ratioText = if (!hidden) active.changeRatio?.let { NetWorthTrend.formatRatio(it, c) } else null
            val changeSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(
                        interactionSource = changeSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "查看资产变化对比",
                        onClick = onChange,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    Modifier
                        .pressScale(changeSource, 0.97f)
                        .clip(RoundedCornerShape(50))
                        .background(aurora.pane)
                        .border(0.75.dp, aurora.paneRim, RoundedCornerShape(50))
                        .padding(start = 10.dp, end = 8.dp, top = 3.5.dp, bottom = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!hidden && c != 0L) {
                        Icon(if (c > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, null, tint = tone, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                    }
                    if (reducedMotion) {
                        Text(prefix, color = extra.onHeroMuted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    } else {
                        SwapText(prefix, color = extra.onHeroMuted, style = MaterialTheme.typography.labelMedium)
                    }
                    Text(
                        amount(Money.format(shownChange, signed = true)),
                        color = tone,
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (ratioText != null) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            ratioText,
                            color = tone.copy(alpha = 0.88f),
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = extra.onHeroMuted, modifier = Modifier.size(14.dp))
                }
            }
            if (s.comparisons.size > 1) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    s.comparisons.forEach { comp ->
                        val isSelected = comp.period.key == active.period.key
                        val chipShape = RoundedCornerShape(50)
                        val chipSource = remember(comp.period.key) { MutableInteractionSource() }
                        val chipBg by animateColorAsState(
                            if (isSelected) {
                                extra.onHeroAccent.copy(alpha = if (dark) 0.24f else 0.15f)
                            } else {
                                aurora.pane.copy(alpha = aurora.pane.alpha * 0.65f)
                            },
                            tween(Motion.SHORT),
                            label = "heroChipBg",
                        )
                        val chipBorder by animateColorAsState(
                            if (isSelected) {
                                extra.onHeroAccent.copy(alpha = if (dark) 0.58f else 0.44f)
                            } else {
                                aurora.paneRim.copy(alpha = 0.65f)
                            },
                            tween(Motion.SHORT),
                            label = "heroChipBorder",
                        )
                        Box(
                            Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(chipShape)
                                .clickable(
                                    interactionSource = chipSource,
                                    indication = null,
                                    role = Role.Tab,
                                ) {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        onSelectPeriod(comp.period.key)
                                    }
                                }
                                .semantics { selected = isSelected },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = comp.period.shortLabel,
                                color = if (isSelected) extra.onHeroAccent else extra.onHeroMuted,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .pressScale(chipSource, 0.93f)
                                    .clip(chipShape)
                                    .background(chipBg)
                                    .border(if (isSelected) 0.9.dp else 0.6.dp, chipBorder, chipShape)
                                    .padding(horizontal = 9.5.dp, vertical = 3.5.dp),
                            )
                        }
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }
        } else {
            s.changeSinceLast?.let { c ->
                val hidden = LocalHideAmounts.current
                val tone = if (hidden || c == 0L) extra.onHeroMuted else extra.signed(c)
                val changeSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = changeSource,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "查看盘点后账户变化",
                            onClick = onChange,
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        Modifier
                            .pressScale(changeSource, 0.97f)
                            .clip(RoundedCornerShape(50))
                            .background(aurora.pane)
                            .border(0.75.dp, aurora.paneRim, RoundedCornerShape(50))
                            .padding(start = 10.dp, end = 8.dp, top = 3.5.dp, bottom = 3.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!hidden && c != 0L) {
                            Icon(if (c > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward, null, tint = tone, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(3.dp))
                        }
                        Text("较上次盘点 ", color = extra.onHeroMuted, style = MaterialTheme.typography.labelMedium)
                        Text(amount(Money.format(c, signed = true)), color = tone, style = MaterialTheme.typography.labelMedium.merge(NumberStyle), fontWeight = FontWeight.SemiBold)
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = extra.onHeroMuted, modifier = Modifier.size(14.dp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Box(Modifier.fillMaxWidth().height(0.65.dp).background(hairline))
        Spacer(Modifier.height(9.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val debtLabel = "总负债" + if (s.totals.assets > 0) " · " + amount(Money.percent(-s.totals.liabilities, s.totals.assets)) else ""
            if (maxWidth / LocalDensity.current.fontScale < 235.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    HeroStatInline("总资产", s.totals.assets)
                    HeroStatInline(debtLabel, -s.totals.liabilities)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HeroStat("总资产", s.totals.assets, Modifier.weight(1f))
                    Box(Modifier.padding(horizontal = 12.dp).width(0.75.dp).height(26.dp).background(hairline))
                    HeroStat(debtLabel, -s.totals.liabilities, Modifier.weight(1f))
                }
            }
        }
        if (s.allocation.isNotEmpty()) {
            Spacer(Modifier.height(9.dp))
            AllocationStrip(s.allocation)
        }
        if (s.hasAccounts) {
            Spacer(Modifier.height(10.dp))
            HeroGauges(s, goal, onCash, onGoal)
        }
    }
}

/**
 * Cash at hand and the goal side by side at the bottom of the hero: two compact interactive pills.
 * Cash opens [CashSheet]; the goal tile changes the goal, or sets one when there is none.
 */
@Composable
private fun HeroGauges(s: OverviewState, goal: Long?, onCash: () -> Unit, onGoal: () -> Unit) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val l = s.liquidity
    val reducedMotion = rememberReducedMotion()
    val progress = remember(s, goal) { goal?.let { GoalProgress.of(it, s.totals.netWorth, s.history.map { p -> p.snapshot.at to p.netWorth }) } }
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(l, reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tileCount = if (l.total > 0) 2 else 1
        val tileWidth = (maxWidth - if (tileCount == 2) 8.dp else 0.dp) / tileCount
        val inlineCaption = tileWidth / LocalDensity.current.fontScale >= 128.dp
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tile = Modifier.weight(1f).fillMaxHeight()
            if (l.total > 0) {
                val a = extra.aurora
                val investedColor = if (dark) Color.White.copy(alpha = 0.22f) else Color(0xFF101917).copy(alpha = 0.14f)
                val parts = listOf(l.cash to a.flame.first(), l.locked to a.flame.last().copy(alpha = 0.85f), l.invested to investedColor)
                    .filter { it.first > 0 }
                GaugeTile(
                    Icons.Outlined.Payments, a.flame.first(), "可用现金", amount(currency.symbol + Money.short(animatedCents(l.cash))), extra.onHero,
                    "占 " + amount(Money.percent(l.cash, l.total)), tile, onCash, inlineCaption = inlineCaption, showBar = !hidden,
                ) {
                    Row(Modifier.fillMaxWidth(reveal.value).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        parts.forEach { (cents, color) -> Box(Modifier.weight(cents.toFloat()).fillMaxHeight().clip(RoundedCornerShape(50)).background(color)) }
                    }
                }
            }
            if (progress == null) {
                GaugeTile(Icons.Outlined.Flag, extra.onHeroAccent, "攒钱目标", "设定目标", extra.onHero, "定个方向", tile, onGoal, inlineCaption = inlineCaption, showBar = false) {}
            } else {
                GoalTile(progress, tile, inlineCaption, onGoal)
            }
        }
    }
}

/** The goal's tile: a bounded progress transition and the time to go at the recent pace. */
@Composable
private fun GoalTile(p: GoalProgress, modifier: Modifier, inlineCaption: Boolean, onClick: () -> Unit) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val reducedMotion = rememberReducedMotion()
    val shown = remember { Animatable(if (reducedMotion) p.fraction else 0f) }
    LaunchedEffect(p.fraction, reducedMotion) {
        if (reducedMotion) shown.snapTo(p.fraction)
        else shown.animateTo(p.fraction, tween(320, easing = FastOutSlowInEasing))
    }
    val accent = extra.onHeroAccent
    GaugeTile(
        Icons.Outlined.Flag, accent, "目标 " + amount(currency.symbol + Money.compact(p.goal)),
        if (hidden) MASKED else if (p.reached) "已达成" else Money.percent(p.net.coerceAtLeast(0), p.goal),
        if (!hidden && p.reached) accent else extra.onHero,
        when {
            hidden -> "编辑目标"
            p.reached -> "设新目标"
            p.monthsToGo != null -> "约 ${monthsText(p.monthsToGo)}"
            else -> "差 " + amount(currency.symbol + Money.short(p.remaining))
        },
        modifier, onClick, inlineCaption = inlineCaption, showBar = !hidden,
    ) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val h = size.height
                val w = size.width * shown.value
                if (w <= 0f) return@drawBehind
                val fill = Size(w.coerceAtLeast(h), h)
                val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
                drawRoundRect(Brush.horizontalGradient(extra.aurora.flame, endX = fill.width), size = fill, cornerRadius = r)
            },
        )
    }
}

/** One compact interactive frosted tile at the foot of the hero card. */
@Composable
private fun GaugeTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    valueColor: Color,
    caption: String,
    modifier: Modifier,
    onClick: (() -> Unit)?,
    inlineCaption: Boolean = true,
    showBar: Boolean = true,
    bar: @Composable BoxScope.() -> Unit,
) {
    val extra = AppTheme.extra
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val barTrack = if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFF101917).copy(alpha = 0.08f)
    val source = remember { MutableInteractionSource() }
    val tileShape = RoundedCornerShape(14.dp)
    Column(
        modifier
            .then(if (onClick != null) Modifier.pressScale(source) else Modifier)
            .clip(tileShape)
            .background(Brush.verticalGradient(listOf(extra.aurora.pane, extra.aurora.pane.copy(alpha = extra.aurora.pane.alpha * 0.65f))))
            .border(0.75.dp, Brush.verticalGradient(listOf(extra.aurora.paneRim, extra.aurora.paneRim.copy(alpha = 0.20f))), tileShape)
            .then(if (onClick != null) Modifier.clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = extra.onHeroMuted.copy(alpha = 0.65f), modifier = Modifier.size(13.dp))
            }
        }
        if (inlineCaption) {
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.Bottom) {
                Text(
                    value, color = valueColor, style = MaterialTheme.typography.titleSmall.merge(NumberStyle), fontWeight = FontWeight.SemiBold,
                    maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 14.sp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    caption, color = extra.onHeroMuted.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                )
            }
        } else {
            Text(
                value, color = valueColor, style = MaterialTheme.typography.titleSmall.merge(NumberStyle), fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
            )
            Text(
                caption, color = extra.onHeroMuted.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp),
            )
        }
        Spacer(Modifier.weight(1f).heightIn(min = 4.dp))
        if (showBar) {
            Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(50)).background(barTrack), content = bar)
        }
    }
}

@Composable
private fun HeroStat(label: String, cents: Long, modifier: Modifier) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val shown = animatedCents(cents)
    Column(modifier) {
        Text(label, color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.Bottom) {
            if (!hidden) {
                Text(
                    currency.symbol,
                    color = extra.onHeroMuted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 2.dp, bottom = 1.dp),
                )
            }
            Text(
                amount(Money.format(shown)), color = extra.onHero,
                style = MaterialTheme.typography.titleMedium.merge(NumberStyle), fontWeight = FontWeight.SemiBold,
                maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp),
            )
        }
    }
}

@Composable
private fun HeroStatInline(label: String, cents: Long) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val shown = animatedCents(cents)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            if (!hidden) {
                Text(
                    currency.symbol,
                    color = extra.onHeroMuted,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 1.5.dp, bottom = 0.5.dp),
                )
            }
            Text(
                amount(Money.format(shown)), color = extra.onHero,
                style = MaterialTheme.typography.titleSmall.merge(NumberStyle), fontWeight = FontWeight.SemiBold,
                maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
            )
        }
    }
}

/** Inline allocation bar + compact group share legend on the hero card. */
@Composable
private fun AllocationStrip(allocation: List<AllocationUi>) {
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val parts = remember(allocation, hidden) {
        if (hidden) allocation.sortedBy { it.group.name } else allocation.sortedByDescending { it.value }
    }
    val total = parts.sumOf { it.value }
    if (total <= 0) return
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("资产配置", color = extra.onHeroMuted.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            if (!hidden) {
                Spacer(Modifier.width(8.dp))
                Row(Modifier.weight(1f).height(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    parts.forEach { p ->
                        Box(
                            Modifier
                                .weight(p.value.toFloat().coerceAtLeast(1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(50))
                                .background(extra.group(p.group.colorIndex)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { StripShare(it.group.name, it.value, total, extra.group(it.group.colorIndex)) }
        }
    }
}

@Composable
private fun StripShare(name: String, value: Long, total: Long, dot: Color) {
    val extra = AppTheme.extra
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Dot(dot, 5.dp)
        Spacer(Modifier.width(4.dp))
        Text(name, color = extra.onHeroMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text(amount(Money.percent(value, total)), color = extra.onHero, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun monthsText(m: Int): String = when {
    m < 12 -> "$m 个月"
    m % 12 == 0 -> "${m / 12} 年"
    else -> "${m / 12} 年 ${m % 12} 个月"
}

/** Setting the goal: an amount in the active currency ("100万" works too) or quick round milestones. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalDialog(current: Long?, net: Long, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val accent = cs.secondary
    var text by rememberSaveable { mutableStateOf(current?.let { Money.toInput(it).removeSuffix(".00") } ?: "") }
    val parsed = GoalProgress.parseInput(text)
    val suggestions = remember(net) { GoalProgress.suggestions(net) }
    val focus = remember { FocusRequester() }

    GlassSheet(onDismissRequest = onDismiss, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        DelayedFocusEffect(focus)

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
                title = if (current == null) "设个攒钱目标" else "目标资产",
                subtitle = "净资产达到多少？主卡会实时展示进度和预计达成时间",
                icon = Icons.Outlined.Flag,
                accent = accent,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(20) },
                    singleLine = true,
                    label = { Text("目标金额") },
                    prefix = {
                        Text(
                            currency.symbol + " ",
                            style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                        )
                    },
                    placeholder = { Text("如 1000000 或 100万") },
                    isError = text.isNotBlank() && parsed == null,
                    supportingText = when {
                        text.isNotBlank() && parsed == null -> ({ Text("请输入有效正数金额，如 500000 或 50万") })
                        !hidden && parsed != null -> ({
                            val compactGoal = if (currency == CurrencyUnit.CNY) {
                                "${Money.compact(parsed)} 元"
                            } else {
                                "${currency.symbol}${Money.compact(parsed)}"
                            }
                            Text(
                                "目标 $compactGoal（${currency.symbol}${Money.format(parsed)}）",
                                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            )
                        })
                        else -> null
                    },
                    textStyle = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (parsed != null) {
                                onSave(parsed)
                                dismiss()
                            }
                        },
                    ),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )

                if (!hidden && suggestions.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "快捷目标",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        suggestions.forEach { c ->
                            val isPicked = parsed == c
                            val pillSource = remember(c) { MutableInteractionSource() }
                            val pillShape = RoundedCornerShape(50)
                            val pillBg by animateColorAsState(
                                if (isPicked) accent.copy(alpha = if (dark) 0.24f else 0.14f)
                                else cs.onSurface.copy(alpha = if (dark) 0.06f else 0.038f),
                                tween(Motion.SHORT),
                                label = "goalSuggestBg",
                            )
                            val pillBorder by animateColorAsState(
                                if (isPicked) accent.copy(alpha = 0.55f)
                                else cs.outlineVariant.copy(alpha = 0.52f),
                                tween(Motion.SHORT),
                                label = "goalSuggestBorder",
                            )
                            Box(
                                Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(pillShape)
                                    .clickable(
                                        interactionSource = pillSource,
                                        indication = null,
                                        role = Role.RadioButton,
                                    ) { text = Money.toInput(c).removeSuffix(".00") }
                                    .semantics { selected = isPicked },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    currency.symbol + Money.compact(c),
                                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                    fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isPicked) accent else cs.onSurface,
                                    modifier = Modifier
                                        .pressScale(pillSource, 0.94f)
                                        .clip(pillShape)
                                        .background(pillBg)
                                        .border(if (isPicked) 0.9.dp else 0.65.dp, pillBorder, pillShape)
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }

            val saveSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Button(
                onClick = {
                    if (parsed != null) {
                        onSave(parsed)
                        dismiss()
                    }
                },
                enabled = parsed != null,
                shape = pillShape,
                interactionSource = saveSource,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .pressScale(saveSource, 0.97f),
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("保存", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (current != null) {
                    val clearSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(clearSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.65.dp, cs.error.copy(alpha = 0.34f), pillShape)
                            .clickable(
                                interactionSource = clearSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) {
                                onSave(null)
                                dismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "清除目标",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                    }
                }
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
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "取消",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GroupIconPickerDialog(
    group: AccountGroup,
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val color = AppTheme.extra.group(group.colorIndex)
    GlassSheet(onDismissRequest = onDismiss, accent = color) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GroupAvatar(group, selected, color, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        "更换「${group.name}」图标",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "点选图标立即应用，选「自动」恢复默认匹配",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SheetCloseButton(onClick = dismiss)
            }

            SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                CuratedIconPicker(
                    selected = selected,
                    tint = color,
                    onPick = { key ->
                        onPick(key)
                        dismiss()
                    },
                )
            }

            val doneSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(doneSource, 0.97f)
                    .clip(pillShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                    .clickable(
                        interactionSource = doneSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = dismiss,
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "完成",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
            }
        }
    }
}

/**
 * All account groups unified inside one clean inset-grouped card: every group sits on a single
 * crisp horizontal row (glossy icon + name + inline count + water-droplet share meter + currency
 * subtotal + chevron), expanding flush single-line account rows underneath.
 */
@Composable
private fun AccountsCard(
    s: OverviewState,
    groupIcons: Map<String, String>,
    onOpenAccount: (String) -> Unit,
    onAddAccount: (String?) -> Unit,
    onGroups: () -> Unit,
    onPickGroupIcon: (AccountGroup) -> Unit,
    rows: RowActions,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    val all = s.groups.map { it.group.id }
    val allOpen = all.isNotEmpty() && open.containsAll(all)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                Text("账户", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                Text("${s.groups.sumOf { it.rows.size }} 个", style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val addSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = addSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                            onClick = { onAddAccount(null) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .pressScale(addSource, 0.92f)
                            .clip(CircleShape)
                            .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.Add, "新建账户", modifier = Modifier.size(18.dp), tint = cs.onSurface)
                    }
                }
                val groupSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = groupSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onGroups,
                        )
                        .padding(horizontal = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "分组",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier
                            .pressScale(groupSource, 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f))
                            .border(0.6.dp, cs.outlineVariant.copy(alpha = 0.48f), RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
                val foldSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = foldSource,
                            indication = null,
                            role = Role.Button,
                        ) { open = if (allOpen) emptyList() else all }
                        .padding(start = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (allOpen) "全部收起" else "全部展开",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                        modifier = Modifier
                            .pressScale(foldSource, 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.6.dp, cs.primary.copy(alpha = if (dark) 0.32f else 0.22f), RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            s.groups.forEach { g ->
                val id = g.group.id
                SectionCard(contentPadding = PaddingValues(0.dp)) {
                    GroupSection(
                        g, groupIcons[id], s.totals.assets, id in open,
                        onToggle = { open = if (id in open) open - id else open + id },
                        onPickIcon = { onPickGroupIcon(g.group) },
                        onOpenAccount = onOpenAccount, onAddAccount = onAddAccount, rows = rows,
                    )
                }
            }
        }
    }
}

/** Translucent glass water-droplet meter filled from the bottom up to [fraction] (0f..1f). */
@Composable
private fun WaterDropMeter(fraction: Float, color: Color, modifier: Modifier = Modifier, emptyAccent: Boolean = false) {
    val reducedMotion = rememberReducedMotion()
    val fill by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        if (reducedMotion) snap() else tween(380, easing = FastOutSlowInEasing),
        label = "dropFill",
    )
    Canvas(modifier.size(width = 15.dp, height = 19.dp)) {
        val w = size.width
        val h = size.height
        val drop = Path().apply {
            moveTo(w * 0.5f, h * 0.06f)
            cubicTo(w * 0.80f, h * 0.42f, w * 0.94f, h * 0.62f, w * 0.90f, h * 0.76f)
            cubicTo(w * 0.85f, h * 0.92f, w * 0.68f, h * 0.96f, w * 0.50f, h * 0.96f)
            cubicTo(w * 0.32f, h * 0.96f, w * 0.15f, h * 0.92f, w * 0.10f, h * 0.76f)
            cubicTo(w * 0.06f, h * 0.62f, w * 0.20f, h * 0.42f, w * 0.50f, h * 0.06f)
            close()
        }
        // Subtle frosted glass interior inside the droplet.
        drawPath(drop, color = color.copy(alpha = if (emptyAccent) 0.08f else 0.11f))
        // Liquid fill clipped to the droplet silhouette, with gentle meniscus curve.
        val effective = if (fill > 0f) fill.coerceIn(0.14f, 1f) else 0f
        if (effective > 0f) {
            val waterTop = h * (0.96f - 0.86f * effective)
            clipPath(drop) {
                val wave = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, waterTop)
                    quadraticTo(w * 0.28f, waterTop - 1.2.dp.toPx(), w * 0.50f, waterTop)
                    quadraticTo(w * 0.72f, waterTop + 1.2.dp.toPx(), w, waterTop)
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    wave,
                    brush = Brush.verticalGradient(
                        listOf(color.copy(alpha = 0.68f), color),
                        startY = waterTop,
                        endY = h,
                    ),
                )
            }
        }
        // Crisp glass outline & specular highlight.
        drawPath(drop, color = color.copy(alpha = if (effective > 0f) 0.54f else 0.42f), style = Stroke(width = 1.1.dp.toPx(), join = StrokeJoin.Round))
        val shine = Path().apply {
            moveTo(w * 0.34f, h * 0.54f)
            quadraticTo(w * 0.26f, h * 0.66f, w * 0.31f, h * 0.76f)
        }
        drawPath(shine, color = Color.White.copy(alpha = if (effective > 0f) 0.74f else 0.55f), style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round))
    }
}

private fun shortPercent(part: Long, total: Long): String {
    if (total <= 0L || part <= 0L) return "0%"
    val pct = part * 100.0 / total
    return if (pct >= 10.0) String.format(java.util.Locale.US, "%.0f%%", pct)
    else String.format(java.util.Locale.US, "%.1f%%", pct)
}

@Composable
private fun GroupSection(
    g: GroupUi,
    customIconKey: String?,
    totalAssets: Long,
    open: Boolean,
    onToggle: () -> Unit,
    onPickIcon: () -> Unit,
    onOpenAccount: (String) -> Unit,
    onAddAccount: (String?) -> Unit,
    rows: RowActions,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val color = AppTheme.extra.group(g.group.colorIndex)
    val reducedMotion = rememberReducedMotion()
    val turn by animateFloatAsState(if (open) 180f else 0f, if (reducedMotion) snap() else Motion.soft(), label = "fold")
    val wash by animateColorAsState(if (open) color.copy(alpha = if (dark) 0.11f else 0.06f) else Color.Transparent, tween(220), label = "wash")
    val share = if (totalAssets > 0 && g.subtotal > 0) (g.subtotal.toFloat() / totalAssets).coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().background(wash)) {
            val narrow = maxWidth / LocalDensity.current.fontScale < 285.dp
            val maxAmountWidth = (maxWidth - if (narrow) 174.dp else 166.dp).coerceAtLeast(88.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .heightIn(min = 50.dp)
                    .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GroupAvatar(
                    group = g.group,
                    customIconKey = customIconKey,
                    color = color,
                    size = 32.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClickLabel = "更换分组图标", onClick = onPickIcon),
                )
                Spacer(Modifier.width(10.dp))
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        g.group.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (g.rows.isNotEmpty() && !narrow) {
                        Text(
                            "${g.rows.size}",
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cs.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    when {
                        g.group.isLiability -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                WaterDropMeter(fraction = if (hidden) 0f else share, color = color, emptyAccent = share <= 0f)
                                if (!narrow) {
                                    Text(
                                        if (!hidden && totalAssets > 0 && g.subtotal > 0) "负 ${shortPercent(g.subtotal, totalAssets)}" else "负债",
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = color,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        !hidden -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                WaterDropMeter(fraction = share, color = color, emptyAccent = share <= 0f)
                                if (!narrow) {
                                    Text(
                                        shortPercent(g.subtotal, totalAssets),
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier.widthIn(max = maxAmountWidth),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (!hidden) {
                        Text(
                            currency.symbol,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(end = 1.5.dp, bottom = 0.5.dp),
                        )
                    }
                    Text(
                        amount(Money.format(g.subtotal)),
                        style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
                        textAlign = TextAlign.End,
                    )
                }
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.ExpandMore, if (open) "收起" else "展开", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp).rotate(turn))
            }
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(200, delayMillis = 40)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
        ) {
            val drawerShape = RoundedCornerShape(14.dp)
            val drawerBg = if (dark) cs.surfaceContainerLowest.copy(alpha = 0.78f) else cs.surfaceContainerLow.copy(alpha = 0.92f)
            val drawerRim = color.copy(alpha = if (dark) 0.24f else 0.16f)
            val itemBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.56f) else cs.surfaceContainerLowest
            val itemRim = cs.outlineVariant.copy(alpha = if (dark) 0.34f else 0.45f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 10.dp)
                    .clip(drawerShape)
                    .background(drawerBg)
                    .border(0.65.dp, drawerRim, drawerShape)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (g.rows.isEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(AccountPaneShape)
                            .background(itemBg)
                            .border(0.5.dp, itemRim, AccountPaneShape),
                    ) {
                        ListRow(
                            title = "添加账户",
                            onClick = { onAddAccount(g.group.id) },
                            leading = { Icon(Icons.Default.Add, null, tint = cs.primary, modifier = Modifier.size(18.dp)) },
                            chevron = false,
                        )
                    }
                }
                g.rows.forEachIndexed { i, r ->
                    key(r.account.id) {
                        Box(Modifier.appear(i)) {
                            SwipeAccountPane(
                                r = r,
                                liability = g.group.isLiability,
                                rows = rows,
                                baseFill = itemBg,
                                baseRim = itemRim,
                                accentColor = color,
                                canMoveUp = i > 0,
                                canMoveDown = i < g.rows.lastIndex,
                                onOpen = { onOpenAccount(r.account.id) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private val AccountPaneShape = RoundedCornerShape(12.dp)

/** What a swipe on an account row can do, from the screen that keeps the state. */
private class RowActions(
    val swipe: SwipeGroup,
    /** The account being edited in place, if any. */
    val editing: String?,
    val onEdit: (String?) -> Unit,
    val onRemove: (AccountRowUi) -> Unit,
    val onSetBalance: (AccountRowUi, String, String) -> Unit,
    val onMove: (String, Int) -> Unit,
)

/** What a valuation of the account is called: market value, debt or balance. */
private fun noun(r: AccountRowUi, liability: Boolean) = when {
    liability -> "欠款"
    r.account.isInvestment -> "市值"
    else -> "余额"
}

/**
 * An account row with the todo rows' swipes: left turns it to dust and deletes it (or
 * disables it, once it has history); right offers 改余额, and a full swipe or a tap on it turns the
 * row itself into the amount field, keyboard up, the old amount selected.
 */
@Composable
private fun SwipeAccountPane(
    r: AccountRowUi,
    liability: Boolean,
    rows: RowActions,
    baseFill: Color = Color.Transparent,
    baseRim: Color = Color.Transparent,
    accentColor: Color? = null,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onOpen: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val id = r.account.id
    val editing = rows.editing == id
    val noun = noun(r, liability)
    var reorderMenu by remember { mutableStateOf(false) }
    val ring by animateColorAsState(if (editing) cs.primary.copy(alpha = 0.55f) else baseRim, tween(200), label = "editRing")
    val editFill by animateColorAsState(if (editing) accountPane() else baseFill, tween(200), label = "editFill")
    SwipeActionsBox(
        key = "account:$id",
        group = rows.swipe,
        shape = AccountPaneShape,
        enabled = !editing,
        actions = listOf(SwipeAction("改$noun", Icons.Outlined.Edit, cs.primary) { rows.onEdit(id) }),
        onDelete = { rows.onRemove(r) },
        deleteLabel = if (r.deletable) "删除" else "停用",
        deleteIcon = if (r.deletable) Icons.Outlined.Delete else Icons.Outlined.Block,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(AccountPaneShape)
                .background(editFill)
                .border(if (editing) 1.5.dp else 0.5.dp, ring, AccountPaneShape),
        ) {
            AnimatedContent(
                editing,
                transitionSpec = { (fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.97f)) togetherWith fadeOut(tween(120)) using SizeTransform(clip = false) },
                label = "accountEdit",
            ) { on ->
                if (on) {
                    AccountRowEditor(r, noun, onSave = { input -> rows.onSetBalance(r, input, noun) }, onCancel = { rows.onEdit(null) })
                } else {
                    AccountRow(
                        r = r,
                        onClick = onOpen,
                        onLongClick = if (canMoveUp || canMoveDown) ({ reorderMenu = true }) else null,
                        horizontalPadding = 10.dp,
                        leadingRail = accentColor,
                    )
                }
            }
            DropdownMenu(expanded = reorderMenu, onDismissRequest = { reorderMenu = false }) {
                DropdownMenuItem(
                    text = { Text("在组内上移") },
                    leadingIcon = { Icon(Icons.Default.ArrowUpward, null, modifier = Modifier.size(18.dp)) },
                    enabled = canMoveUp,
                    onClick = { reorderMenu = false; rows.onMove(id, -1) },
                )
                DropdownMenuItem(
                    text = { Text("在组内下移") },
                    leadingIcon = { Icon(Icons.Default.ArrowDownward, null, modifier = Modifier.size(18.dp)) },
                    enabled = canMoveDown,
                    onClick = { reorderMenu = false; rows.onMove(id, 1) },
                )
            }
        }
    }
}

/** The row as an amount field: avatar and name kept, the amount editable where it stood. */
@Composable
private fun AccountRowEditor(r: AccountRowUi, noun: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val start = Money.toInput(r.display)
    // Kept across a rotation, and re-read per account so another row never shows the last amount.
    var text by rememberSaveable(r.account.id) { mutableStateOf(start) }
    var value by remember(r.account.id) { mutableStateOf(TextFieldValue(text, TextRange(0, text.length))) }
    val focus = remember { FocusRequester() }
    // Once the pane has slid back from the swipe (see LocalSwipeAtRest).
    val atRest = LocalSwipeAtRest.current
    LaunchedEffect(r.account.id) {
        snapshotFlow { atRest() }.first { it }
        runCatching { focus.requestFocus() }
    }
    val valid = Money.parse(value.text) != null
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < 290.dp
        val fieldWidth = if (compact) 88.dp else 110.dp
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(r.account, extra.group(r.colorIndex), size = AccountRowAvatar)
            Spacer(Modifier.width(if (compact) 7.dp else 10.dp))
            Column(Modifier.weight(1f)) {
                Text(r.account.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (valid) "改$noun" else "检查金额", style = MaterialTheme.typography.labelSmall, color = if (valid) cs.primary else cs.error, maxLines = 1)
            }
            Spacer(Modifier.width(6.dp))
            // The field as wide as its text, at the end of the box: aligned to the end inside a wider
            // field instead, its cursor sat a fraction of a pixel past the edge, and the field kept
            // scrolling to show it, a scroll that went on to the tabs and had them creep sideways.
            Box(
                Modifier
                    .width(fieldWidth)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cs.primary.copy(alpha = 0.08f))
                    .clickable(interactionSource = null, indication = null) { runCatching { focus.requestFocus() } }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = { v ->
                        value = v
                        text = v.text
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.merge(NumberStyle).copy(color = if (valid) cs.onSurface else cs.error),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardActions = KeyboardActions(onDone = { if (valid) onSave(value.text) }),
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.width(IntrinsicSize.Max).focusRequester(focus),
                )
            }
            val saveSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        enabled = valid,
                        interactionSource = saveSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = { if (valid) onSave(value.text) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .pressScale(saveSource, 0.90f)
                        .clip(CircleShape)
                        .background(if (valid) cs.primary else cs.outlineVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Check,
                        "保存",
                        tint = if (valid) cs.onPrimary else cs.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
            val cancelSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = cancelSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = onCancel,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(30.dp)
                        .pressScale(cancelSource, 0.90f)
                        .clip(CircleShape)
                        .background(cs.onSurface.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, "取消", tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                }
            }
        }
    }
}

/** Subtle elevated fill used when an account row switches into its inline balance editor. */
@Composable
private fun accountPane(): Color {
    val cs = MaterialTheme.colorScheme
    return if (cs.background.luminance() < 0.5f) Color.White.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.85f)
}

/** Compact account avatar so long groups scan cleanly in a single glance. */
private val AccountRowAvatar = 26.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AccountRow(
    r: AccountRowUi,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    horizontalPadding: Dp = 14.dp,
    leadingRail: Color? = null,
) {
    val extra = AppTheme.extra
    val cs = MaterialTheme.colorScheme
    val foreground = if (r.counted) cs.onSurface else cs.onSurfaceVariant
    val tag = r.lockDays?.let { "锁定${it}天" }
        ?: "不计入".takeIf { !r.counted && !r.account.isDisabled }
        ?: r.account.purpose?.takeIf { it.isNotBlank() }
    val clickMod = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth().then(clickMod).heightIn(min = 48.dp)
            .padding(horizontal = horizontalPadding, vertical = 7.dp),
    ) {
        val narrow = maxWidth / LocalDensity.current.fontScale < 255.dp
        val maxAmountWidth = (maxWidth - AccountRowAvatar - 10.dp - 82.dp).coerceAtLeast(88.dp)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leadingRail != null) {
                Box(
                    Modifier
                        .width(2.5.dp)
                        .height(18.dp)
                        .clip(RoundedCornerShape(50))
                        .background(leadingRail.copy(alpha = if (r.counted) 0.55f else 0.24f)),
                )
            }
            AccountAvatar(r.account, extra.group(r.colorIndex), muted = !r.counted, size = AccountRowAvatar)
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    r.account.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = foreground,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!tag.isNullOrBlank() && !narrow) {
                    Text(
                        tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(cs.onSurface.copy(alpha = 0.055f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            AccountFigures(r, foreground, Alignment.End, Modifier.widthIn(max = maxAmountWidth))
        }
    }
}

@Composable
private fun AccountFigures(r: AccountRowUi, foreground: Color, alignment: Alignment.Horizontal, modifier: Modifier = Modifier) {
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    Column(modifier, horizontalAlignment = alignment) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (!hidden) {
                Text(
                    currency.symbol,
                    style = MaterialTheme.typography.labelSmall,
                    color = foreground.copy(alpha = 0.62f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 1.5.dp, bottom = 0.5.dp),
                )
            }
            Text(
                amount(Money.format(r.display)),
                style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = foreground,
                maxLines = 1,
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
                textAlign = TextAlign.End,
            )
        }
        r.pnl?.takeIf { it != 0L }?.let {
            MoneyText(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = if (hidden) foreground else AppTheme.extra.signed(it),
                signed = true,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DisabledCard(
    rows: List<AccountRowUi>,
    onOpenAccount: (String) -> Unit,
    onEnable: (AccountRowUi) -> Unit,
    onDelete: (AccountRowUi) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val disabledSwipe = rememberSwipeGroup()
    var open by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<AccountRowUi?>(null) }
    val turn by animateFloatAsState(
        if (open) 180f else 0f,
        if (reducedMotion) snap() else Motion.soft(),
        label = "disabledFold",
    )
    SectionCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    disabledSwipe.closeAll()
                    open = !open
                }
                .heightIn(min = 54.dp)
                .padding(start = 14.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StyledIconTile(Icons.Outlined.Block, cs.onSurfaceVariant, size = 32.dp, muted = true)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    "已停用（${rows.size}）",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "不计入净资产 · 右滑启用，左滑彻底删除",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Default.ExpandMore,
                if (open) "收起" else "展开",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(19.dp).rotate(turn),
            )
        }
        AnimatedVisibility(
            open,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(200, delayMillis = 40)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
        ) {
            val drawerShape = RoundedCornerShape(14.dp)
            val drawerBg = if (dark) cs.surfaceContainerLowest.copy(alpha = 0.78f) else cs.surfaceContainerLow.copy(alpha = 0.92f)
            val drawerRim = cs.outlineVariant.copy(alpha = if (dark) 0.34f else 0.48f)
            val itemBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.56f) else cs.surfaceContainerLowest
            val itemRim = cs.outlineVariant.copy(alpha = if (dark) 0.34f else 0.45f)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, top = 2.dp, bottom = 10.dp)
                    .clip(drawerShape)
                    .background(drawerBg)
                    .border(0.65.dp, drawerRim, drawerShape)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                rows.forEach { r ->
                    key(r.account.id) {
                        SwipeActionsBox(
                            key = "disabled:${r.account.id}",
                            group = disabledSwipe,
                            shape = AccountPaneShape,
                            actions = listOf(
                                SwipeAction("启用", Icons.Default.Check, cs.primary) { onEnable(r) },
                            ),
                            onDelete = { confirmDelete = r },
                            deleteLabel = "删除",
                            deleteIcon = Icons.Outlined.Delete,
                        ) {
                            BoxWithConstraints(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(AccountPaneShape)
                                    .background(itemBg)
                                    .border(0.5.dp, itemRim, AccountPaneShape),
                            ) {
                                val stackActions = maxWidth / LocalDensity.current.fontScale < 295.dp
                                val actionButtons: @Composable () -> Unit = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        val enableSource = remember(r.account.id) { MutableInteractionSource() }
                                        Box(
                                            Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable(
                                                    interactionSource = enableSource,
                                                    indication = null,
                                                    role = Role.Button,
                                                ) { onEnable(r) }
                                                .padding(horizontal = 3.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "启用",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.primary,
                                                modifier = Modifier
                                                    .pressScale(enableSource, 0.94f)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f))
                                                    .border(0.6.dp, cs.primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                                                    .padding(horizontal = 10.dp, vertical = 4.5.dp),
                                            )
                                        }
                                        val deleteSource = remember(r.account.id) { MutableInteractionSource() }
                                        Box(
                                            Modifier
                                                .heightIn(min = 48.dp)
                                                .clickable(
                                                    interactionSource = deleteSource,
                                                    indication = null,
                                                    role = Role.Button,
                                                ) { confirmDelete = r }
                                                .padding(end = 4.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                "删除",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = cs.error,
                                                modifier = Modifier
                                                    .pressScale(deleteSource, 0.94f)
                                                    .clip(RoundedCornerShape(50))
                                                    .background(cs.error.copy(alpha = if (dark) 0.15f else 0.08f))
                                                    .border(0.6.dp, cs.error.copy(alpha = 0.28f), RoundedCornerShape(50))
                                                    .padding(horizontal = 10.dp, vertical = 4.5.dp),
                                            )
                                        }
                                    }
                                }
                                if (stackActions) {
                                    Column(Modifier.fillMaxWidth()) {
                                        AccountRow(r, onClick = { onOpenAccount(r.account.id) }, horizontalPadding = 10.dp)
                                        Row(
                                            Modifier.fillMaxWidth().padding(end = 6.dp),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            actionButtons()
                                        }
                                    }
                                } else {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.weight(1f)) {
                                            AccountRow(r, onClick = { onOpenAccount(r.account.id) }, horizontalPadding = 10.dp)
                                        }
                                        actionButtons()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    confirmDelete?.let { target ->
        val hasStocktakes = target.stocktakeCount > 0
        GlassSheet(
            onDismissRequest = { confirmDelete = null },
            accent = cs.error,
        ) {
            val dismiss = rememberSheetDismiss { confirmDelete = null }
            val pillShape = RoundedCornerShape(50)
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
                    title = "彻底删除「${target.account.name}」？",
                    subtitle = if (hasStocktakes) "参与过 ${target.stocktakeCount} 次历史盘点" else "已停用账户彻底移除",
                    icon = Icons.Outlined.Delete,
                    accent = cs.error,
                    onClose = dismiss,
                )
                SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                    if (hasStocktakes) {
                        Text(
                            "该账户参与过 ${target.stocktakeCount} 次历史盘点，彻底删除将重算历史净值曲线；若仅不再使用，推荐选择「停用账户」以完整保留历史净值点。",
                            style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                            fontWeight = FontWeight.Medium,
                            color = cs.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Text(
                        "该账户及其估值、单边流水会一并删除；与其它存活账户之间的转账会保留对方账户的进出记录，支持撤销。",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                if (hasStocktakes) {
                    val keepDisabledSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = dismiss,
                        shape = pillShape,
                        interactionSource = keepDisabledSource,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .pressScale(keepDisabledSource, 0.97f),
                    ) {
                        Text("改为停用账户", fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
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
                        onClick = {
                            val chosen = target
                            confirmDelete = null
                            onDelete(chosen)
                        },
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
                        Text("彻底删除", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

/** Today's food and the latest weigh-in, side by side right under the net worth hero. */
@Composable
private fun Tiles(
    food: FoodState?,
    health: HealthState?,
    onFood: () -> Unit,
    onQuickFood: () -> Unit,
    onHealth: () -> Unit,
    onQuickHealth: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val tile = Modifier.weight(1f).fillMaxHeight()
        if (food != null) FoodTile(food, onOpen = onFood, onQuickAdd = onQuickFood, modifier = tile) else Spacer(tile)
        if (health != null) HealthTile(health, onOpen = onHealth, onQuickAdd = onQuickHealth, modifier = tile) else Spacer(tile)
    }
}

/** A compact half-width card washed in [accent]: an icon chip, label and + button on top. */
@Composable
private fun Tile(
    accent: Color,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier,
    action: @Composable (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.pressScale(source).glass(shape, glass).clip(shape)) {
        Column(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    if (size.width > 0f && size.height > 0f) {
                        drawRect(Brush.verticalGradient(listOf(accent.copy(alpha = 0.11f), Color.Transparent)))
                        val c = Offset(size.width, 0f)
                        val r = (size.width * 0.85f).coerceAtLeast(1f)
                        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.16f), Color.Transparent), c, r), r, c)
                    }
                }
                .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(accent.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(14.dp))
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (action != null) {
                    Spacer(Modifier.width(32.dp))
                }
            }
            Spacer(Modifier.height(4.dp))
            content()
        }
        if (action != null) {
            Box(Modifier.align(Alignment.TopEnd)) {
                action()
            }
        }
    }
}

@Composable
private fun TileQuickAddButton(
    accent: Color,
    description: String,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(28.dp)
                .pressScale(source, 0.90f)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.15f))
                .border(0.65.dp, accent.copy(alpha = 0.28f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, description, tint = accent, modifier = Modifier.size(16.dp))
        }
    }
}

/**
 * The tile's primary figure. Steps down cleanly when [sizeFor] is long so a half-width tile never
 * wraps; [note] sits at the far end on the same baseline.
 */
@Composable
private fun TileNumber(value: String, sizeFor: String, prefix: String? = null, suffix: String? = null, note: String? = null) {
    val cs = MaterialTheme.colorScheme
    val style = when {
        sizeFor.length <= 9 -> MaterialTheme.typography.titleLarge
        sizeFor.length <= 12 -> MaterialTheme.typography.titleMedium
        else -> MaterialTheme.typography.titleSmall
    }.merge(NumberStyle)
    Row(Modifier.fillMaxWidth().padding(end = 4.dp)) {
        prefix?.let { Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.alignByBaseline().padding(end = 2.dp)) }
        Text(value, style = style, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.alignByBaseline())
        suffix?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, maxLines = 1, modifier = Modifier.alignByBaseline().padding(start = 3.dp)) }
        if (note != null) {
            Spacer(Modifier.width(4.dp))
            Text(
                note,
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
        }
    }
}

/**
 * Today's food: what was eaten counting up, the deficit against today's resting rate, and the last
 * seven days as small bars under it. The + opens quick recording in place.
 */
@Composable
private fun FoodTile(f: FoodState, onOpen: () -> Unit, onQuickAdd: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val today = AppClock.today()
    val week = remember(f, today) { (6 downTo 0).map { f.day(today.minusDays(it.toLong())) } }
    val day = week.last()
    Tile(
        cs.secondary, Icons.Outlined.Restaurant, "饮食", onOpen, modifier,
        action = { TileQuickAddButton(cs.secondary, "记一笔饮食", onQuickAdd) },
    ) {
        if (f.entries.isEmpty()) {
            Text("记录今日饮食", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 4.dp))
            Text("写下吃了什么即可快记", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp, end = 4.dp))
            return@Tile
        }
        // The eye on the hero hides these figures too.
        val unrecordedOnly = day.entries.isNotEmpty() && !day.hasRecordedEnergy
        if (unrecordedOnly) {
            TileNumber("未记热量", sizeFor = "未记热量", suffix = null)
        } else {
            TileNumber(amount(Energy.kcal(animatedCents(day.intakeCal))), sizeFor = Energy.kcal(day.intakeCal), suffix = "kcal")
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 3.dp, end = 4.dp),
        ) {
            val deficit = day.deficitCal
            if (day.entries.isNotEmpty() && deficit != null) {
                Pill(if (deficit >= 0) "缺口 ${amount(Energy.kcal(deficit))}" else "超出 ${amount(Energy.kcal(-deficit))}", cs.secondary)
            }
            Text(
                when {
                    day.entries.isEmpty() -> "今天还没记"
                    day.partialEnergy -> "另有 ${day.unrecordedEnergyCount} 笔待补"
                    deficit == null -> "今天 ${day.entries.size} 笔"
                    else -> "今天"
                },
                style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.heightIn(min = 6.dp).weight(1f))
        FoodWeek(week, cs.secondary, Modifier.fillMaxWidth().padding(end = 4.dp).height(18.dp))
    }
}

/** Seven small bars ending in today's solid one, today's resting rate a dashed level over them; a day without entries is a dot. */
@Composable
private fun FoodWeek(week: List<Energy.Day>, color: Color, modifier: Modifier) {
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    val burn = week.last().burn?.restingCal
    Canvas(modifier) {
        val top = maxOf(week.maxOf { if (it.hasRecordedEnergy) it.intakeCal else 0L }, burn ?: 0).coerceAtLeast(1)
        val slot = size.width / week.size
        val w = minOf(slot * 0.5f, 7.dp.toPx())
        week.forEachIndexed { i, d ->
            val cx = slot * i + slot / 2
            when {
                d.entries.isEmpty() -> {
                    drawCircle(color.copy(alpha = 0.25f), 1.5.dp.toPx(), Offset(cx, size.height - 1.5.dp.toPx()))
                }
                !d.hasRecordedEnergy -> {
                    val r = 2.1.dp.toPx()
                    drawCircle(
                        color = color.copy(alpha = if (i == week.lastIndex) 0.85f else 0.50f),
                        radius = r,
                        center = Offset(cx, size.height - r - 0.5.dp.toPx()),
                        style = Stroke(width = 1.1.dp.toPx()),
                    )
                }
                else -> {
                    val h = if (hidden) {
                        (size.height * 0.52f * reveal.value).coerceAtLeast(2.dp.toPx())
                    } else {
                        (size.height * d.intakeCal / top * reveal.value).coerceAtLeast(2.dp.toPx())
                    }
                    drawRoundRect(
                        color.copy(alpha = if (i == week.lastIndex) 1f else 0.45f), Offset(cx - w / 2, size.height - h), Size(w, h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2),
                    )
                }
            }
        }
        if (burn != null && !hidden) {
            val y = size.height - size.height * burn / top
            drawLine(
                color.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
        }
    }
}

/**
 * Health as one more asset: the latest weight counting up, the change since the previous
 * weigh-in, BMI with its grade, and the last 30 records drawn in. The + opens quick recording in place.
 */
@Composable
private fun HealthTile(h: HealthState, onOpen: () -> Unit, onQuickAdd: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    val latest = h.latest
    Tile(
        cs.tertiary, Icons.Outlined.MonitorWeight, "健康", onOpen, modifier,
        action = { TileQuickAddButton(cs.tertiary, "记录体重", onQuickAdd) },
    ) {
        if (latest == null) {
            Text("记录今日体重", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 4.dp))
            Text("追踪体重与 BMI", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp, end = 4.dp))
            return@Tile
        }
        // The eye on the hero hides these figures too.
        TileNumber(
            amount(Health.kg(animatedCents(latest.weightG))), sizeFor = Health.kg(latest.weightG), suffix = "kg",
            note = h.previous?.let { amount(Health.kgDelta(latest.weightG - it.weightG)) },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 3.dp, end = 4.dp),
        ) {
            h.profile?.let { Health.bmi(latest.weightG, it.heightMm) }?.let { bmi ->
                if (hidden) {
                    Pill("BMI $MASKED", cs.tertiary)
                } else {
                    val g = Health.bmiGrade(bmi)
                    Pill("BMI ${Health.bmiText(bmi)} ${g.label}", gradeColor(g))
                }
            }
            Text(
                com.assetboard.ui.health.dayLabel(latest.date), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.heightIn(min = 6.dp).weight(1f))
        val recent = h.records.takeLast(30).map { it.weightG }
        if (recent.size >= 2) {
            val plotted = if (hidden) List(recent.size) { 1L } else recent
            Sparkline(plotted, cs.tertiary, Modifier.fillMaxWidth().padding(end = 4.dp).height(18.dp), animate = true)
        } else {
            // One weigh-in is not a line yet: a dashed level ending in today's dot.
            val line = cs.tertiary
            Canvas(Modifier.fillMaxWidth().padding(end = 4.dp).height(18.dp)) {
                val y = size.height / 2
                val r = 3.dp.toPx()
                drawLine(
                    line.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width - r * 2, y), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
                )
                drawCircle(line, r, Offset(size.width - r, y))
            }
        }
    }
}

private data class Share(val label: String, val cents: Long, val color: Color)

/** Cash in the theme colour, locked a paler shade of it, investments grey: cash is the point. */
@Composable
private fun liquidityShares(l: Liquidity): List<Share> {
    val cs = MaterialTheme.colorScheme
    return listOf(
        Share("现金", l.cash, cs.primary),
        Share("锁定", l.locked, cs.primary.copy(alpha = 0.45f)),
        Share("投资", l.invested, cs.onSurfaceVariant.copy(alpha = 0.3f)),
    )
}

/** Cash, locked and invested as rounded segments of one bar, growing in from the left. */
@Composable
private fun LiquidityBar(l: Liquidity, height: Dp) {
    val reducedMotion = rememberReducedMotion()
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
    }
    val parts = liquidityShares(l).filter { it.cents > 0 }
    Row(Modifier.fillMaxWidth(reveal.value).height(height), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.forEach { Box(Modifier.weight(it.cents.toFloat()).fillMaxHeight().clip(RoundedCornerShape(50)).background(it.color)) }
    }
}

/** What the cash tile opens: the three-way split with amounts, and every cash account by balance. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CashSheet(s: OverviewState, onOpenAccount: (String) -> Unit, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val l = s.liquidity
    val currency = LocalCurrency.current
    val colorOf = remember(s) { s.groups.flatMap { g -> g.rows.map { it.account.id to g.group.colorIndex } }.toMap() }
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetHeader(
                title = "可用现金",
                subtitle = "手里随时能用的钱，不含基金投资和锁定资金",
                icon = Icons.Outlined.Payments,
                accent = cs.primary,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    if (!hidden) {
                        Text(
                            currency.symbol,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(end = 3.dp, bottom = 3.dp),
                        )
                    }
                    Text(
                        amount(Money.format(animatedCents(l.cash))),
                        style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = 28.sp),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (l.total > 0) {
                    Spacer(Modifier.height(12.dp))
                    if (!hidden) {
                        LiquidityBar(l, 9.dp)
                        Spacer(Modifier.height(12.dp))
                    }
                    val shares = liquidityShares(l).filter { it.cents > 0 || it.label == "现金" }
                    shares.forEachIndexed { idx, p ->
                        if (idx > 0) RowDivider(startIndent = 18.dp)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Dot(p.color, 8.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(p.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            MoneyText(p.cents, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, showCurrency = true)
                            Text(
                                amount(Money.percent(p.cents, l.total)),
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(62.dp),
                            )
                        }
                    }
                }
            }
            val rawAccounts = l.accounts.filter { it.second != 0L }
            val accounts = remember(rawAccounts, hidden) {
                if (hidden) rawAccounts.sortedBy { it.first.name } else rawAccounts
            }
            if (accounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "现金账户 · ${accounts.size}",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    SheetGroupCard(contentPadding = PaddingValues(0.dp)) {
                        accounts.forEachIndexed { idx, (a, v) ->
                            if (idx > 0) RowDivider(startIndent = 56.dp)
                            val rowSource = remember(a.id) { MutableInteractionSource() }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .pressScale(rowSource, 0.985f)
                                    .clickable(
                                        interactionSource = rowSource,
                                        indication = LocalIndication.current,
                                    ) { runAfterHide { onOpenAccount(a.id) } }
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AccountAvatar(a, extra.group(colorOf[a.id] ?: 0), size = 32.dp)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    a.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                MoneyText(v, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, showCurrency = true)
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    null,
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendCard(s: OverviewState, onTrend: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val period = remember(s.history) { NetWorthTrend.period(s.history, null, AppClock.millis()) }
    val points = period?.points ?: s.history
    val hasCurve = period != null && period.points.size >= 2
    val delta = if (hasCurve) period!!.change else null
    val ratioText = if (!hidden && hasCurve) period!!.changeRatio?.let { NetWorthTrend.formatRatio(it, period.change) } else null
    val lineColor = if (delta == null || hidden || delta == 0L) cs.primary else extra.signed(delta)
    SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp), onClick = onTrend) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("净值走势", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (delta != null && !hidden) {
                Spacer(Modifier.width(8.dp))
                val sign = when {
                    delta > 0L -> "+"
                    delta < 0L -> "-"
                    else -> ""
                }
                val deltaText = buildString {
                    append(sign)
                    append(currency.symbol)
                    append(Money.short(kotlin.math.abs(delta)))
                    if (ratioText != null) {
                        append(" (")
                        append(ratioText)
                        append(")")
                    }
                }
                Text(
                    deltaText,
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = lineColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(lineColor.copy(alpha = 0.11f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("详情", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        if (!hasCurve || hidden) {
            Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (hidden) "金额已隐藏" else "再盘点一次即可绘出净值曲线",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            val activePeriod = period!!
            SmoothTrendCanvas(
                values = points.map { it.netWorth },
                lineColor = lineColor,
                gridColor = cs.onSurface.copy(alpha = 0.07f),
                modifier = Modifier.fillMaxWidth().height(126.dp),
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Dates.short(activePeriod.start.snapshot.at),
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "区间 ${currency.symbol}${Money.compact(activePeriod.low.netWorth)} – ${currency.symbol}${Money.compact(activePeriod.high.netWorth)}",
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    Dates.short(activePeriod.end.snapshot.at),
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** Silky monotone-cubic area chart with soft gradient fill and glowing latest-point halo. */
@Composable
private fun SmoothTrendCanvas(
    values: List<Long>,
    lineColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = rememberReducedMotion()
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(values, reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val padH = 6.dp.toPx()
        val padTop = 10.dp.toPx()
        val padBottom = 10.dp.toPx()
        val chartW = (size.width - padH * 2).coerceAtLeast(1f)
        val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

        // Subtle horizontal guide hairlines (top, middle, bottom).
        for (i in 0..2) {
            val gy = padTop + chartH * (i / 2f)
            drawLine(gridColor, Offset(padH, gy), Offset(size.width - padH, gy), strokeWidth = 0.75.dp.toPx())
        }

        val minV = values.min()
        val maxV = values.max()
        val span = (maxV - minV).coerceAtLeast(1L).toFloat()
        val coords = values.mapIndexed { idx, v ->
            val x = padH + chartW * (idx.toFloat() / (values.lastIndex))
            val norm = if (maxV == minV) 0.5f else (v - minV).toFloat() / span
            val y = padTop + chartH * (1f - norm)
            Offset(x, y)
        }

        val strokePath = buildMonotoneCubicPath(coords)
        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(coords.last().x, padTop + chartH)
            lineTo(coords.first().x, padTop + chartH)
            close()
        }

        val clipRight = padH + chartW * reveal.value
        val clipArea = Path().apply {
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, clipRight + 8.dp.toPx(), size.height))
        }
        clipPath(clipArea) {
            drawPath(
                fillPath,
                brush = Brush.verticalGradient(
                    0f to lineColor.copy(alpha = 0.24f),
                    0.7f to lineColor.copy(alpha = 0.05f),
                    1f to Color.Transparent,
                    startY = padTop,
                    endY = padTop + chartH,
                ),
            )
            drawPath(
                strokePath,
                color = lineColor,
                style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        // Glowing endpoint halo on the latest point.
        if (reveal.value > 0.85f) {
            val end = coords.last()
            drawCircle(lineColor.copy(alpha = 0.18f), 8.dp.toPx(), end)
            drawCircle(lineColor, 4.dp.toPx(), end)
            drawCircle(Color.White, 1.8.dp.toPx(), end)
        }
    }
}

/** Pure single-line compact stocktake history timeline (zero vertical wrapping). */
@Composable
private fun RecentStocktakes(s: OverviewState, onEditStocktake: (String) -> Unit) {
    if (s.history.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val hidden = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val ordered = s.history.takeLast(5).asReversed()
    SectionCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("最近盘点", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(6.dp))
            Text("${s.history.size} 次", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
        ordered.forEachIndexed { i, p ->
            if (i > 0) RowDivider(startIndent = 30.dp)
            val prev = ordered.getOrNull(i + 1)
            val diff = prev?.let { p.netWorth - it.netWorth }
            val dateText = Dates.date(p.snapshot.at)
            val rel = Dates.relative(p.snapshot.at).takeIf { it != dateText }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onEditStocktake(p.snapshot.id) }
                    .heightIn(min = 42.dp)
                    .padding(start = 16.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (i == 0) cs.primary else cs.outlineVariant),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    dateText,
                    style = MaterialTheme.typography.bodyMedium.merge(NumberStyle),
                    fontWeight = if (i == 0) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
                if (rel != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        rel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (i == 0) cs.primary else cs.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (i == 0) cs.primary.copy(alpha = 0.10f) else cs.onSurface.copy(alpha = 0.055f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                if (diff != null && diff != 0L && !hidden) {
                    val sign = if (diff > 0) "+" else "-"
                    Text(
                        "$sign${currency.symbol}${Money.short(kotlin.math.abs(diff))}",
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                        color = extra.signed(diff),
                        maxLines = 1,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                MoneyText(
                    p.netWorth,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    showCurrency = true,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    null,
                    tint = cs.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun Welcome(
    modifier: Modifier,
    onStart: () -> Unit,
    onRestore: () -> Unit,
    onSyncAccount: () -> Unit = onRestore,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val compact = maxHeight < 320.dp
        val cardShape = RoundedCornerShape(if (compact) 22.dp else 28.dp)
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (compact) 6.dp else 20.dp,
                    bottom = if (compact) 16.dp else 24.dp,
                ),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .glass(cardShape, glass)
                    .clip(cardShape)
                    .drawBehind {
                        if (size.width > 0f && size.height > 0f) {
                            val c = Offset(size.width * 0.5f, 0f)
                            val r = (size.width * 0.78f).coerceAtLeast(1f)
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(
                                        cs.primary.copy(alpha = if (dark) 0.20f else 0.12f),
                                        Color.Transparent,
                                    ),
                                    center = c,
                                    radius = r,
                                ),
                                radius = r,
                                center = c,
                            )
                        }
                    }
                    .padding(
                        horizontal = if (compact) 18.dp else 24.dp,
                        vertical = if (compact) 14.dp else 28.dp,
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!compact) {
                    val badgeShape = RoundedCornerShape(22.dp)
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(badgeShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        cs.primary.copy(alpha = if (dark) 0.32f else 0.20f),
                                        cs.tertiary.copy(alpha = if (dark) 0.18f else 0.10f),
                                    ),
                                ),
                            )
                            .border(
                                0.85.dp,
                                Brush.linearGradient(
                                    listOf(
                                        cs.primary.copy(alpha = if (dark) 0.50f else 0.34f),
                                        cs.tertiary.copy(alpha = 0.18f),
                                    ),
                                ),
                                badgeShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Checklist,
                            null,
                            tint = cs.primary,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    Spacer(Modifier.height(18.dp))
                }
                Text(
                    "开始记录你的资产",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                Text(
                    "先填一个账户的当前余额。以后盘点时，只需改动有变化的数字。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (!compact) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf("本地优先", "60 秒盘点", "随时可备份").forEach { tag ->
                            Text(
                                tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f))
                                    .border(0.6.dp, cs.primary.copy(alpha = 0.24f), RoundedCornerShape(50))
                                    .padding(horizontal = 10.dp, vertical = 3.5.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                val pillShape = RoundedCornerShape(50)
                val startSource = remember { MutableInteractionSource() }
                val restoreSource = remember { MutableInteractionSource() }
                val syncSource = remember { MutableInteractionSource() }
                if (compact) {
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStart,
                            shape = pillShape,
                            interactionSource = startSource,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 11.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(startSource, 0.96f),
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("添加第一个账户", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(restoreSource, 0.96f)
                                .clip(pillShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                .clickable(
                                    interactionSource = restoreSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = onRestore,
                                )
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Restore, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("恢复已有备份", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        }
                        Row(
                            Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(syncSource, 0.96f)
                                .clip(pillShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                .clickable(
                                    interactionSource = syncSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = onSyncAccount,
                                )
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Sync, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("登录同步账号恢复", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Button(
                            onClick = onStart,
                            shape = pillShape,
                            interactionSource = startSource,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.primary,
                                contentColor = cs.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .pressScale(startSource, 0.97f),
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("添加第一个账户", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .pressScale(restoreSource, 0.97f)
                                .clip(pillShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                .clickable(
                                    interactionSource = restoreSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = onRestore,
                                )
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Restore, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("恢复已有备份", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .pressScale(syncSource, 0.97f)
                                .clip(pillShape)
                                .background(cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                                .clickable(
                                    interactionSource = syncSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = onSyncAccount,
                                )
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Sync, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("登录同步账号恢复", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        }
                    }
                }
            }
        }
    }
}
