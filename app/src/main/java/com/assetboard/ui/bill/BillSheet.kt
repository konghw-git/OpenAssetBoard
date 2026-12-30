package com.assetboard.ui.bill

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.AppContainer
import com.assetboard.data.BillCategoryRow
import com.assetboard.data.FlowKind
import com.assetboard.data.MoneyFlow
import com.assetboard.domain.BillCategory
import com.assetboard.domain.Bills
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerData
import com.assetboard.domain.Money
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.AccountAvatar
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.ListPickerDialog
import com.assetboard.ui.components.LocalCurrency
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * Writes 记账 entries. Every save and delete comes back as an [UndoEvent] for the page that
 * opened the sheet; the account last used for each kind is remembered for the next one.
 */
class BillViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val repo = container.repository
    private val settings = container.settings
    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events
    val billCategories = repo.billCategories

    fun lastAccount(income: Boolean): String? = settings.string(lastKey(income))

    fun saveCategory(key: String?, label: String, income: Boolean, onSaved: (String) -> Unit = {}) = action {
        val savedKey = repo.saveBillCategory(key, label, income)
        onSaved(savedKey)
    }

    fun setCategoryHidden(key: String, hidden: Boolean) = action {
        repo.setBillCategoryHidden(key, hidden)
    }

    fun deleteCustomCategory(key: String) = action {
        repo.deleteCustomBillCategory(key)
    }

    private fun draftKey(existingId: String?) = "bill_draft_${container.profile.id}_${existingId ?: "new"}"

    private fun putDraft(key: String, draft: SavedBillDraft?) {
        if (!container.gate.frozen.value && container.gate.epochNow() == epoch.value) {
            settings.putString(key, draft?.let { Json.encodeToString(it) })
        }
    }

    internal suspend fun openEditor(ledger: LedgerData, existing: MoneyFlow?, day: LocalDate, preset: String?): BillEditor {
        val key = draftKey(existing?.id)
        val rawInitial = BillForm.initial(ledger, existing, day, preset, lastAccount(false))
        val custom = repo.billCategories.value
        val initial = when {
            existing != null && existing.kind == FlowKind.INCOME && Bills.offsetTargetKey(existing) != null ->
                rawInitial.copy(incomeCategory = existing.category!!)
            existing == null && custom.isNotEmpty() -> {
                val visExp = Bills.categories(false, custom)
                val visInc = Bills.categories(true, custom)
                rawInitial.copy(
                    expenseCategory = rawInitial.expenseCategory.takeIf { k -> visExp.any { it.key == k } } ?: visExp.first().key,
                    incomeCategory = rawInitial.incomeCategory.takeIf { k -> visInc.any { it.key == k } } ?: visInc.first().key,
                )
            }
            else -> rawInitial
        }
        val stored = settings.string(key)
        val draft = stored?.let { runCatching { Json.decodeFromString<SavedBillDraft>(it) }.getOrNull() }
            ?.takeIf { container.gate.acceptsDraft(it.epoch, epoch.value) }
            // A commit can reach Room before the process gets to clear its local draft.
            ?.takeIf { existing != null || ledger.flows.none { flow -> flow.id == it.form.id } }
        if (stored != null && draft == null) putDraft(key, null)
        return BillEditor(initial, draft, sourceChanged = draft != null && existing != null && draft.sourceChange != existing.changeId) { changed ->
            putDraft(key, changed?.let { SavedBillDraft(epoch.value, it, existing?.changeId) })
        }
    }

    /** [before] is the bill as it was when edited, null for a new one. */
    fun save(bill: MoneyFlow, before: MoneyFlow?, hide: Boolean, onDone: () -> Unit, onFailure: () -> Unit = {}) =
        action(onSuccess = onDone, onFailure = onFailure) {
            repo.saveBill(bill, before)
            clearSavedDraft(before?.id, bill.id)
            settings.putString(lastKey(bill.kind == FlowKind.INCOME), Bills.accountOf(bill))
            val what = describe(bill, hide)
            _events.tryEmit(
                if (before == null) UndoEvent("已记一笔 · $what") { repo.deleteFlow(bill.id) }
                else UndoEvent("已保存 · $what") { repo.saveFlow(before) },
            )
        }

    fun delete(bill: MoneyFlow, hide: Boolean, onDone: () -> Unit = {}) = action(onDone) {
        repo.deleteFlow(bill.id)
        clearSavedDraft(bill.id, bill.id)
        _events.tryEmit(UndoEvent("已删除 · ${describe(bill, hide)}") { repo.saveFlow(bill) })
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    private fun clearSavedDraft(existingId: String?, formId: String) {
        val key = draftKey(existingId)
        val stored = settings.string(key) ?: return
        if (runCatching { Json.decodeFromString<SavedBillDraft>(stored) }.getOrNull()?.form?.id == formId) putDraft(key, null)
    }

    private fun describe(bill: MoneyFlow, hide: Boolean): String {
        val custom = repo.billCategories.value
        val c = Bills.category(bill, custom).label
        val offset = Bills.offsetTargetCategory(bill, custom)?.let { "（冲销${it.label}）" }.orEmpty()
        return if (hide) "$c$offset" else "$c$offset ${if (bill.kind == FlowKind.INCOME) "+" else "−"}${Money.format(bill.amount)}"
    }

    private fun lastKey(income: Boolean) = if (income) "bill_account_income" else "bill_account_expense"
}

/**
 * 记一笔 as a Liquid Glass sheet over the page: 支出 or 收入, live category-tinted ambient crown,
 * inset amount & note group card, tactile category grid, 48dp account/date capsules, and custom
 * arithmetic keypad with smooth slide-down dismiss across all exit paths.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun BillSheet(
    existing: MoneyFlow?,
    vm: BillViewModel,
    onDismiss: () -> Unit,
    presetAccount: String? = null,
    onAddAccount: (() -> Unit)? = null,
    initialDate: LocalDate = AppClock.today(),
) {
    val container = LocalContainer.current
    val ledger by container.repository.ledger.collectAsStateWithLifecycle()
    val customCategories by vm.billCategories.collectAsStateWithLifecycle()
    val l = ledger ?: return
    val error by vm.error.collectAsStateWithLifecycle()
    val hide = LocalHideAmounts.current
    val currency = LocalCurrency.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val extra = AppTheme.extra
    val haptic = LocalHapticFeedback.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val openingBill = remember(vm, existing?.id) { existing }
    val editorState by produceState<BillEditor?>(null, vm, existing?.id) {
        value = vm.openEditor(l, openingBill, initialDate, presetAccount)
    }
    val editor = editorState ?: return
    val form = editor.form
    val income = form.income
    val input = form.input
    val note = form.note
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableIntStateOf(0) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var pickingDate by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var managingCategories by rememberSaveable { mutableStateOf(false) }
    var overwriteOnFirstDigit by remember(openingBill?.id, editor.resumed) {
        mutableStateOf(openingBill != null && !editor.resumed)
    }
    var noteFocused by remember { mutableStateOf(false) }
    // A second tap while the first is still writing would record the same bill twice.
    var committing by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val pop = remember { Animatable(1f) }

    val accounts = remember(l, existing) { Bills.usableAccounts(l, existing?.let(Bills::accountOf)) }
    val account = accounts.firstOrNull { it.id == form.accountId }
    val category = if (income) form.incomeCategory else form.expenseCategory
    val baseCategory = Bills.baseCategoryKey(category) ?: category
    val offsetTarget = if (income) Bills.offsetTargetKey(form.incomeCategory) else null
    val activeCategoryObj = remember(baseCategory, income, customCategories) {
        Bills.category(baseCategory, income, customCategories)
    }
    val targetAccent = if (accounts.isEmpty()) cs.primary else activeCategoryObj.color()
    val accent by animateColorAsState(targetAccent, tween(Motion.MEDIUM), label = "billSheetAccent")
    val value = Bills.amountOf(input)
    val day = LocalDate.parse(form.date)
    val now = AppClock.millis()
    // An edited bill keeps its instant while its day stays; moved to another day, its time of day.
    val at = form.at(now, openingBill)

    ErrorDialog(error) { vm.error.value = null }

    fun bill(): MoneyFlow? {
        val current = editor.form
        val acc = accounts.firstOrNull { it.id == current.accountId } ?: return null
        val cents = Bills.amountOf(current.input) ?: return null
        val clock = AppClock.millis()
        return MoneyFlow(
            id = current.id,
            kind = if (current.income) FlowKind.INCOME else FlowKind.EXPENSE,
            fromAccountId = if (current.income) null else acc.id,
            toAccountId = if (current.income) acc.id else null,
            amount = cents,
            at = current.at(clock, openingBill),
            note = current.note.trim().ifEmpty { null },
            createdAt = openingBill?.createdAt ?: clock,
            category = if (current.income) current.incomeCategory else current.expenseCategory,
        )
    }

    fun commit(again: Boolean) {
        if (committing) return
        val b = bill()
        if (b == null) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            if (!reducedMotion) {
                scope.launch {
                    for (x in listOf(14f, -12f, 8f, -5f, 0f)) shake.animateTo(x, tween(45))
                }
            }
            return
        }
        focus.clearFocus()
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        committing = true
        if (again) {
            vm.save(
                b,
                openingBill,
                hide,
                onDone = {
                    committing = false
                    saved++
                    editor.nextBill()
                },
                onFailure = { committing = false },
            )
        } else {
            vm.save(
                b,
                openingBill,
                hide,
                onDone = {
                    scope.launch {
                        runCatching { sheetState.hide() }
                        committing = false
                        onDismiss()
                    }
                },
                onFailure = {
                    committing = false
                },
            )
        }
    }

    fun update(next: BillForm) {
        if (!committing) editor.update(next)
    }

    GlassSheet(
        onDismissRequest = { if (!committing) onDismiss() },
        sheetState = sheetState,
        accent = accent,
    ) {
        val dismiss = rememberSheetDismiss { if (!committing) onDismiss() }
        val runAfterHide = rememberSheetAction(onDismiss)

        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top bar: 支出 | 收入 segmented control, sequential count pill, optional delete circle & standard close button.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SegmentedControl(
                    listOf(false, true),
                    income,
                    { if (it) "收入" else "支出" },
                    onSelect = { k ->
                        val current = editor.form
                        update(current.copy(income = k, accountId = if (current.accountPicked) current.accountId else Bills.suggestAccount(l, vm.lastAccount(k))))
                    },
                    modifier = Modifier.width(156.dp).testTag(KIND_TAG),
                )
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(
                    saved > 0,
                    enter = scaleIn(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = fadeOut(tween(120)),
                ) {
                    AnimatedContent(
                        saved,
                        transitionSpec = {
                            (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                        },
                        label = "saved",
                    ) { n ->
                        Text(
                            "已记 $n 笔",
                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.11f))
                                .border(0.65.dp, cs.primary.copy(alpha = 0.28f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (existing != null) {
                    SheetDeleteButton(
                        enabled = !committing,
                        onClick = { confirmDelete = true },
                    )
                }
                SheetCloseButton(
                    onClick = { if (!committing) dismiss() },
                    description = "关闭",
                )
            }

            AnimatedVisibility(
                visible = editor.resumed,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.primary.copy(alpha = if (dark) 0.14f else 0.08f))
                        .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(12.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(Icons.Outlined.EditNote, null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    Text(
                        if (editor.sourceChanged) "原账单已有更新，请核对草稿" else "已接续上次输入",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurface,
                    )
                    val discardSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(discardSource, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                enabled = !committing,
                                interactionSource = discardSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                            ) { confirmDiscard = true }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "舍弃草稿",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                        )
                    }
                }
            }

            if (accounts.isEmpty()) {
                NoAccount(
                    onAddAccount = onAddAccount?.let { add ->
                        {
                            runAfterHide {
                                onDismiss()
                                add()
                            }
                        }
                    },
                )
                return@Column
            }

            // Inset rounded card housing the live amount figure, expression preview, and iconic note well.
            SheetGroupCard(
                modifier = Modifier.graphicsLayer { translationX = shake.value },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                val tint by animateColorAsState(if (income) extra.signed(1) else cs.onSurface, tween(220), label = "amountTint")
                val shownAmount = when {
                    input.isEmpty() -> "0"
                    hide -> MASKED
                    else -> input
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = pop.value
                            scaleY = pop.value
                            transformOrigin = TransformOrigin(0f, 1f)
                        },
                    verticalAlignment = Alignment.Bottom,
                ) {
                    if (!hide) {
                        Text(
                            (if (income) "+" else "−") + currency.symbol,
                            style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                            fontWeight = FontWeight.SemiBold,
                            color = tint.copy(alpha = 0.72f),
                            modifier = Modifier.padding(bottom = 5.dp, end = 3.dp),
                        )
                    }
                    Text(
                        shownAmount,
                        style = MaterialTheme.typography.displaySmall.merge(NumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (input.isEmpty()) cs.outline.copy(alpha = 0.65f) else tint,
                        maxLines = 2,
                        autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "金额" },
                    )
                    Row(
                        Modifier
                            .clearAndSetSemantics {}
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = if (dark) 0.18f else 0.10f))
                            .border(0.6.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(activeCategoryObj.icon(), null, tint = accent, modifier = Modifier.size(13.dp))
                        Text(
                            activeCategoryObj.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                            maxLines = 1,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = Money.isExpression(input.trimEnd('+', '−')),
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    val exprResult = value?.let { if (hide) MASKED else Money.format(it) } ?: "…"
                    Text(
                        "= $exprResult",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))
                Spacer(Modifier.height(8.dp))

                val noteShape = RoundedCornerShape(12.dp)
                val noteBg by animateColorAsState(
                    if (noteFocused) accent.copy(alpha = if (dark) 0.11f else 0.06f)
                    else cs.onSurface.copy(alpha = if (dark) 0.055f else 0.032f),
                    tween(Motion.SHORT),
                    label = "noteBg",
                )
                val noteBorder by animateColorAsState(
                    if (noteFocused) accent.copy(alpha = 0.55f)
                    else cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.48f),
                    tween(Motion.SHORT),
                    label = "noteBorder",
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(noteShape)
                        .background(noteBg)
                        .border(if (noteFocused) 1.dp else 0.65.dp, noteBorder, noteShape)
                        .padding(start = 10.dp, end = if (note.isNotEmpty()) 0.dp else 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        Icons.Outlined.EditNote,
                        null,
                        tint = if (noteFocused || note.isNotEmpty()) accent else cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    BasicTextField(
                        value = note,
                        onValueChange = { update(editor.form.copy(note = it.replace("\n", "").take(60))) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { noteFocused = it.isFocused }
                            .semantics { contentDescription = "备注" },
                        decorationBox = { inner ->
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (note.isEmpty()) {
                                    Text(
                                        "添加备注…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.80f),
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    if (note.isNotEmpty()) {
                        val clearNoteSource = remember { MutableInteractionSource() }
                        val clearFill = cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)
                        val clearBorder = cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.48f)
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = clearNoteSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { update(editor.form.copy(note = "")) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(26.dp)
                                    .pressScale(clearNoteSource, 0.90f)
                                    .clip(CircleShape)
                                    .background(clearFill)
                                    .border(0.6.dp, clearBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Default.Close,
                                    "清空备注",
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }

            CategoryGrid(
                income = income,
                picked = baseCategory,
                custom = customCategories,
                onPick = { key ->
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    val current = editor.form
                    if (current.income) {
                        val nextCat = if (key == "refund" || key == "reimburse") {
                            Bills.encodeOffsetCategory(key, Bills.offsetTargetKey(current.incomeCategory))
                        } else {
                            key
                        }
                        update(current.copy(incomeCategory = nextCat))
                    } else {
                        update(current.copy(expenseCategory = key))
                    }
                },
                onManage = { managingCategories = true },
            )

            AnimatedVisibility(
                visible = income && (baseCategory == "refund" || baseCategory == "reimburse"),
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                val visibleExpenses = remember(customCategories, offsetTarget) {
                    val base = Bills.categories(false, customCategories)
                    if (offsetTarget != null && base.none { it.key == offsetTarget }) {
                        base + Bills.category(offsetTarget, income = false, custom = customCategories)
                    } else {
                        base
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f))
                        .border(0.6.dp, cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "冲销支出分类（可选 · 抵扣当月对应支出）",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OffsetTargetPill(
                            label = "不冲销",
                            selected = offsetTarget == null,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                val current = editor.form
                                update(current.copy(incomeCategory = Bills.encodeOffsetCategory(baseCategory, null)))
                            },
                        )
                        visibleExpenses.forEach { expCat ->
                            OffsetTargetPill(
                                label = expCat.label,
                                selected = offsetTarget == expCat.key,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    val current = editor.form
                                    val nextTarget = if (offsetTarget == expCat.key) null else expCat.key
                                    update(current.copy(incomeCategory = Bills.encodeOffsetCategory(baseCategory, nextTarget)))
                                },
                            )
                        }
                    }
                }
            }

            // Account & Date capsules: >=48dp touch height, hairline border & tactile pressScale.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Chip(onClick = { picking = true }, modifier = Modifier.weight(1f, fill = false)) {
                    if (account != null) {
                        AccountAvatar(account, extra.group(l.groupById[account.groupId]?.colorIndex ?: 0), size = 24.dp)
                    } else {
                        Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(18.dp), tint = cs.primary)
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        account?.name ?: "选择账户",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Chip(onClick = { pickingDate = true }) {
                    Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(16.dp), tint = accent)
                    Spacer(Modifier.width(6.dp))
                    Text(dayLabel(day), style = MaterialTheme.typography.labelLarge.merge(NumberStyle))
                }
            }

            // A bill dated before the account's latest balance record is kept, but that record already holds the money.
            val absorbed = account?.let { a -> l.valuationsOf(a.id).lastOrNull()?.takeIf { it.at >= at && it.at != a.baselineAt } }
            val beforeStart = account != null && at <= account.baselineAt
            AnimatedVisibility(
                visible = absorbed != null || beforeStart,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.tertiary.copy(alpha = if (dark) 0.16f else 0.09f))
                        .border(0.6.dp, cs.tertiary.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Info, null, Modifier.size(15.dp), tint = cs.tertiary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            beforeStart -> "早于「${account?.name}」的期初，记不进这个账户"
                            else -> "早于 ${absorbed?.let { Dates.date(it.at) }} 的余额记录，记下来但不改当前余额"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.tertiary,
                    )
                }
            }

            Keypad(
                again = existing == null,
                ready = value != null,
                accent = cs.primary,
                onKey = { k ->
                    haptic.performHapticFeedback(HapticFeedbackType.KeyboardTap)
                    val current = editor.form
                    val isDigitOrDot = k == "." || (k.length == 1 && k[0].isDigit())
                    val baseInput = if (overwriteOnFirstDigit) {
                        overwriteOnFirstDigit = false
                        if (isDigitOrDot) "" else current.input
                    } else {
                        current.input
                    }
                    val next = Bills.press(baseInput, k)
                    if (next != current.input) {
                        update(current.copy(input = next))
                        if (!reducedMotion) {
                            scope.launch {
                                pop.snapTo(1.035f)
                                pop.animateTo(1f, Motion.snappy())
                            }
                        }
                    }
                },
                onClear = {
                    overwriteOnFirstDigit = false
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    update(editor.form.copy(input = ""))
                },
                onAgain = { commit(again = true) },
                onSave = { commit(again = false) },
            )
        }
    }

    if (managingCategories) {
        BillCategoryManageDialog(
            vm = vm,
            initialIncome = income,
            onPickedNew = { newKey, forIncome ->
                val current = editor.form
                if (forIncome == current.income) {
                    update(if (forIncome) current.copy(incomeCategory = newKey) else current.copy(expenseCategory = newKey))
                }
            },
            onDismiss = { managingCategories = false },
        )
    }

    if (picking) {
        ListPickerDialog(
            title = if (income) "收进哪个账户" else "从哪个账户付",
            items = accounts,
            label = { it.name },
            subtitle = { a ->
                val balance = if (hide) MASKED else currency.symbol + Money.format(l.toDisplay(a.id, l.currentBalance(a.id)))
                listOfNotNull(l.groupById[a.groupId]?.name, balance).joinToString(" · ")
            },
            leading = { a -> AccountAvatar(a, extra.group(l.groupById[a.groupId]?.colorIndex ?: 0), size = 32.dp) },
            selected = { a -> a.id == form.accountId },
            onPick = { a ->
                update(editor.form.copy(accountId = a.id, accountPicked = true))
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
    if (pickingDate) {
        DatePickDialog(
            initial = day,
            onDismiss = { pickingDate = false },
            onPick = { d ->
                update(editor.form.copy(date = d.toString()))
                pickingDate = false
            },
        )
    }
    if (confirmDiscard) {
        ConfirmDialog(
            title = "舍弃这份草稿？",
            text = if (existing == null) "下次记账将从空白开始。" else "这笔账会恢复为已保存的内容。",
            confirmLabel = "舍弃",
            destructive = true,
            onConfirm = {
                confirmDiscard = false
                editor.discard()
                overwriteOnFirstDigit = openingBill != null
            },
            onDismiss = { confirmDiscard = false },
        )
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            title = "删除这笔${if (existing.kind == FlowKind.INCOME) "收入" else "支出"}？",
            text = "账户余额会一起重新推算，删除后可以撤销。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                vm.delete(existing, hide) {
                    scope.launch {
                        runCatching { sheetState.hide() }
                        onDismiss()
                    }
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** The 支出 | 收入 switch, for tests. */
internal const val KIND_TAG = "bill-kind"

@Composable
private fun SheetDeleteButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = cs.error.copy(alpha = if (dark) 0.16f else 0.10f)
    val border = cs.error.copy(alpha = if (dark) 0.34f else 0.24f)
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .pressScale(source, 0.92f)
                .clip(CircleShape)
                .background(fill)
                .border(0.75.dp, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "删除这笔",
                tint = if (enabled) cs.error else cs.error.copy(alpha = 0.4f),
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

private fun dayLabel(day: LocalDate): String {
    val today = AppClock.today()
    return when (day) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        today.minusDays(2) -> "前天"
        else -> if (day.year == today.year) "${day.monthValue}月${day.dayOfMonth}日" else Dates.date(Dates.endOfDay(day))
    }
}

@Composable
private fun Chip(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    val fill = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.65f) else cs.surfaceContainerLowest
    val border = cs.outlineVariant.copy(alpha = if (dark) 0.48f else 0.58f)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(source, 0.96f)
            .clip(shape)
            .background(fill)
            .border(0.65.dp, border, shape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun OffsetTargetPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(50)
    val bg = if (selected) cs.primary.copy(alpha = if (dark) 0.22f else 0.13f) else cs.surface.copy(alpha = if (dark) 0.45f else 0.80f)
    val rim = if (selected) cs.primary.copy(alpha = 0.48f) else cs.outlineVariant.copy(alpha = 0.48f)
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        color = if (selected) cs.primary else cs.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(bg)
            .border(0.65.dp, rim, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun CategoryGrid(
    income: Boolean,
    picked: String,
    custom: List<BillCategoryRow>,
    onPick: (String) -> Unit,
    onManage: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    AnimatedContent(
        income,
        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
        label = "categories",
    ) { inc ->
        val items = remember(inc, custom, picked) {
            val base = Bills.categories(inc, custom)
            if (picked.isNotBlank() && base.none { it.key == picked }) {
                base + Bills.category(picked, inc, custom)
            } else {
                base
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = (maxWidth / maxOf(52.dp, 44.dp * LocalDensity.current.fontScale)).toInt().coerceIn(1, 5)
            val slots: List<BillCategory?> = items + listOf(null)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                slots.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { c ->
                            val shape = RoundedCornerShape(15.dp)
                            if (c != null) {
                                val on = c.key == picked
                                val tone = c.color()
                                val source = remember(c.key) { MutableInteractionSource() }
                                val bg by animateColorAsState(
                                    if (on) tone.copy(alpha = if (dark) 0.22f else 0.13f)
                                    else cs.onSurface.copy(alpha = if (dark) 0.048f else 0.028f),
                                    tween(Motion.SHORT),
                                    label = "catBg",
                                )
                                val rim by animateColorAsState(
                                    if (on) tone.copy(alpha = if (dark) 0.50f else 0.38f)
                                    else cs.outlineVariant.copy(alpha = if (dark) 0.28f else 0.38f),
                                    tween(Motion.SHORT),
                                    label = "catRim",
                                )
                                val fg by animateColorAsState(
                                    if (on) tone else cs.onSurfaceVariant,
                                    tween(Motion.SHORT),
                                    label = "catFg",
                                )
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .pressScale(source, 0.94f)
                                        .clip(shape)
                                        .background(bg)
                                        .border(if (on) 0.9.dp else 0.6.dp, rim, shape)
                                        .selectable(
                                            selected = on,
                                            interactionSource = source,
                                            indication = LocalIndication.current,
                                            role = Role.RadioButton,
                                            onClick = { onPick(c.key) },
                                        )
                                        .heightIn(min = 52.dp)
                                        .padding(vertical = 7.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(c.icon(), null, tint = fg, modifier = Modifier.size(21.dp))
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        c.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = fg,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                val manageSource = remember { MutableInteractionSource() }
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .pressScale(manageSource, 0.94f)
                                        .clip(shape)
                                        .background(cs.onSurface.copy(alpha = if (dark) 0.048f else 0.028f))
                                        .border(0.6.dp, cs.outlineVariant.copy(alpha = if (dark) 0.28f else 0.38f), shape)
                                        .clickable(
                                            interactionSource = manageSource,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                            onClick = onManage,
                                        )
                                        .heightIn(min = 52.dp)
                                        .padding(vertical = 7.dp, horizontal = 2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.Tune,
                                        "管理分类",
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.78f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        "管理",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BillCategoryManageDialog(
    vm: BillViewModel,
    initialIncome: Boolean = false,
    onPickedNew: (String, Boolean) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val custom by vm.billCategories.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }

    var income by rememberSaveable { mutableStateOf(initialIncome) }
    var newLabel by rememberSaveable { mutableStateOf("") }

    val builtIn = if (income) Bills.income else Bills.expense
    val builtInKeys = remember(builtIn) { builtIn.mapTo(HashSet()) { it.key } }
    val allRows = remember(income, custom) {
        val side = custom.filter { it.income == income }
        if (side.isEmpty()) {
            builtIn.mapIndexed { idx, c -> BillCategoryRow(c.key, c.label, income, hidden = false, sortOrder = idx) }
        } else {
            val byKey = side.associateBy { it.key }
            buildList {
                builtIn.forEachIndexed { idx, c ->
                    add(byKey[c.key] ?: BillCategoryRow(c.key, c.label, income, hidden = false, sortOrder = idx))
                }
                side.filter { it.key !in builtInKeys }.sortedBy { it.sortOrder }.forEach(::add)
            }.sortedBy { it.sortOrder }
        }
    }
    val visibleCount = allRows.count { !it.hidden }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("管理分类", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                SegmentedControl(
                    listOf(false, true),
                    income,
                    { if (it) "收入" else "支出" },
                    { income = it },
                    modifier = Modifier.width(128.dp),
                    height = 32.dp,
                    textStyle = MaterialTheme.typography.labelMedium,
                )
            }
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it.take(8) },
                        label = { Text(if (income) "新增收入分类（≤8字）" else "新增支出分类（≤8字）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                    Button(
                        enabled = newLabel.trim().isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        onClick = {
                            val labelToSave = newLabel.trim()
                            val side = income
                            vm.saveCategory(null, labelToSave, side) { savedKey ->
                                newLabel = ""
                                onPickedNew(savedKey, side)
                            }
                        },
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("新增")
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    allRows.forEachIndexed { idx, row ->
                        if (idx > 0) RowDivider(startIndent = 40.dp)
                        val cat = BillCategory(row.key, row.label, row.income)
                        val isCustom = row.key !in builtInKeys
                        val canHide = row.hidden || visibleCount > 1
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryDot(cat, 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    row.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (row.hidden) cs.onSurfaceVariant.copy(alpha = 0.6f) else cs.onSurface,
                                    fontWeight = if (isCustom) FontWeight.Medium else FontWeight.Normal,
                                )
                                if (row.hidden || isCustom) {
                                    Text(
                                        listOfNotNull("自定义".takeIf { isCustom }, "已隐藏".takeIf { row.hidden }).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                enabled = canHide,
                                onClick = { vm.setCategoryHidden(row.key, !row.hidden) },
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    if (row.hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = if (row.hidden) "恢复「${row.label}」" else "隐藏「${row.label}」",
                                    tint = if (!canHide) cs.outline.copy(alpha = 0.35f) else if (row.hidden) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (isCustom) {
                                IconButton(
                                    enabled = row.hidden || visibleCount > 1,
                                    onClick = { vm.deleteCustomCategory(row.key) },
                                    modifier = Modifier.size(36.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "删除「${row.label}」",
                                        tint = if (row.hidden || visibleCount > 1) cs.error else cs.outline.copy(alpha = 0.35f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
}

/**
 * The sheet's own keys. ⌫ held clears; the bottom row is 再记 (save and go on with the next) or,
 * when editing, 清空, then 保存, styled as a high-contrast capsule CTA with immediate pressScale.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Keypad(
    again: Boolean,
    ready: Boolean,
    accent: Color,
    onKey: (String) -> Unit,
    onClear: () -> Unit,
    onAgain: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val rows = listOf(listOf("1", "2", "3", "⌫"), listOf("4", "5", "6", "+"), listOf("7", "8", "9", "−"))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                row.forEach { k ->
                    val isDigit = k.first().isDigit()
                    Key(
                        Modifier.weight(1f),
                        onClick = { onKey(k) },
                        onLongClick = if (k == "⌫") onClear else null,
                        tint = if (isDigit) null else cs.primary.copy(alpha = if (dark) 0.15f else 0.09f),
                        borderColor = if (isDigit) null else cs.primary.copy(alpha = if (dark) 0.30f else 0.20f),
                        description = if (k == "⌫") "退格" else k,
                    ) {
                        if (k == "⌫") {
                            Icon(Icons.AutoMirrored.Outlined.Backspace, null, tint = cs.primary, modifier = Modifier.size(21.dp))
                        } else {
                            Text(
                                k,
                                style = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                                fontWeight = if (isDigit) FontWeight.SemiBold else FontWeight.Bold,
                                color = if (isDigit) cs.onSurface else cs.primary,
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Key(
                Modifier.weight(1f),
                onClick = if (again) onAgain else onClear,
                tint = cs.primary.copy(alpha = if (dark) 0.15f else 0.09f),
                borderColor = cs.primary.copy(alpha = if (dark) 0.30f else 0.20f),
                description = if (again) "再记" else "清空",
            ) {
                Text(
                    if (again) "再记" else "清空",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                )
            }
            Key(Modifier.weight(1f), onClick = { onKey("0") }, description = "0") {
                Text("0", style = MaterialTheme.typography.titleLarge.merge(NumberStyle), fontWeight = FontWeight.SemiBold, color = cs.onSurface)
            }
            Key(Modifier.weight(1f), onClick = { onKey(".") }, description = ".") {
                Text(".", style = MaterialTheme.typography.titleLarge.merge(NumberStyle), fontWeight = FontWeight.Bold, color = cs.onSurface)
            }
            val lit by animateFloatAsState(if (ready) 1f else 0.46f, tween(Motion.SHORT), label = "ready")
            val saveSource = remember { MutableInteractionSource() }
            val saveShape = RoundedCornerShape(50)
            val saveInk = if (accent == cs.primary) cs.onPrimary else contrastingInkOn(accent)
            Row(
                Modifier
                    .weight(1.08f)
                    .height(52.dp)
                    .pressScale(saveSource, pressed = 0.93f)
                    .graphicsLayer { alpha = lit }
                    .clip(saveShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.94f),
                                accent,
                            ),
                        ),
                    )
                    .border(0.75.dp, Color.White.copy(alpha = if (dark) 0.22f else 0.28f), saveShape)
                    .clickable(
                        interactionSource = saveSource,
                        indication = LocalIndication.current,
                        onClick = onSave,
                    )
                    .semantics {
                        contentDescription = "保存"
                        role = Role.Button
                    }
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Check, null, tint = saveInk, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text(
                    "保存",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = saveInk,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Key(
    modifier: Modifier,
    onClick: () -> Unit,
    description: String,
    onLongClick: (() -> Unit)? = null,
    tint: Color? = null,
    borderColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(17.dp)
    val fill = tint ?: if (dark) cs.surfaceContainerHigh.copy(alpha = 0.65f) else cs.surfaceContainerLowest
    val rim = borderColor ?: cs.outlineVariant.copy(alpha = if (dark) 0.40f else 0.52f)
    Box(
        modifier
            .height(52.dp)
            .pressScale(source, pressed = 0.92f)
            .clip(shape)
            .background(fill)
            .border(0.6.dp, rim, shape)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Nothing to spend from yet: 记账 goes through an account. */
@Composable
private fun NoAccount(onAddAccount: (() -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val badgeShape = RoundedCornerShape(18.dp)
    SheetGroupCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 28.dp)) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(badgeShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                cs.primary.copy(alpha = if (dark) 0.28f else 0.18f),
                                cs.primary.copy(alpha = if (dark) 0.12f else 0.07f),
                            ),
                        ),
                    )
                    .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.40f else 0.26f), badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(28.dp), tint = cs.primary)
            }
            Text("先建一个账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "每笔支出和收入都记在一个账户上，账户余额会跟着自动推算。",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            if (onAddAccount != null) {
                Spacer(Modifier.height(4.dp))
                PrimaryActionButton(Icons.Default.Add, "新建账户", onAddAccount)
            }
        }
    }
}
