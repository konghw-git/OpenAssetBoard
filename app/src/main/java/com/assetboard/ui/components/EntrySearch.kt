package com.assetboard.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.domain.Dates
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

private const val RESULTS_PER_PAGE = 50

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> EntrySearch(
    title: String,
    prompt: String,
    countLabel: (Int) -> String,
    dateLabel: String,
    search: (String, LocalDate?, LocalDate?, Int) -> Flow<List<T>>,
    rowKey: (T) -> String,
    onBack: () -> Unit,
    reader: @Composable (T, String, () -> Unit) -> Unit,
    row: @Composable (T, String, () -> Unit) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf<String?>(null) }
    var to by rememberSaveable { mutableStateOf<String?>(null) }
    var rangePicker by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var autoFocus by rememberSaveable { mutableStateOf(true) }
    val term = query.trim()
    var limit by rememberSaveable(term, from, to) { mutableIntStateOf(RESULTS_PER_PAGE) }
    // Declared outside AnimatedContent so entering and exiting the reader never loses scroll position.
    val list = key(term, from, to) { rememberLazyListState() }
    val hits by key(term, from, to) {
        produceState<List<T>?>(null, limit) {
            if (term.isEmpty()) return@produceState
            if (value == null) delay(200)
            search(term, from?.let(LocalDate::parse), to?.let(LocalDate::parse), limit + 1)
                .collect { value = it }
        }
    }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val rows = hits
    val selected = selectedId?.let { id -> rows?.firstOrNull { rowKey(it) == id } }

    LaunchedEffect(selectedId, rows) {
        if (rows != null && selectedId != null && selected == null) selectedId = null
    }
    LaunchedEffect(query) {
        if (query.isNotEmpty()) autoFocus = false
    }
    DelayedFocusEffect(
        focusRequester = focus,
        enabled = autoFocus && selected == null && query.isEmpty(),
        onFocused = { autoFocus = false },
    )
    BackHandler(enabled = selected != null) { selectedId = null }

    if (rangePicker && selected == null) {
        val range = rememberDateRangePickerState(
            initialSelectedStartDateMillis = from?.let { Dates.dateToPicker(LocalDate.parse(it)) },
            initialSelectedEndDateMillis = to?.let { Dates.dateToPicker(LocalDate.parse(it)) },
        )
        GlassSheet(
            onDismissRequest = { rangePicker = false },
            accent = cs.primary,
        ) {
            val dismissRange = rememberSheetDismiss { rangePicker = false }
            val runAfterRangeHide = rememberSheetAction { rangePicker = false }
            val applySource = remember { MutableInteractionSource() }
            val cancelSource = remember { MutableInteractionSource() }
            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 4.dp)
                    .padding(bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetHeader(
                    title = dateLabel,
                    icon = Icons.Outlined.DateRange,
                    accent = cs.primary,
                    onClose = dismissRange,
                )
                SheetGroupCard(contentPadding = PaddingValues(vertical = 6.dp)) {
                    DateRangePicker(
                        state = range,
                        title = null,
                        showModeToggle = false,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (from != null || to != null) {
                        val clearBtnSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale(clearBtnSource, 0.96f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.errorContainer.copy(alpha = 0.55f))
                                .clickable(
                                    interactionSource = clearBtnSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) {
                                    runAfterRangeHide {
                                        from = null
                                        to = null
                                        rangePicker = false
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("不限日期", style = MaterialTheme.typography.labelLarge, color = cs.error)
                        }
                    } else {
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .pressScale(cancelSource, 0.96f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.onSurface.copy(alpha = 0.06f))
                                .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = cancelSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                    onClick = dismissRange,
                                )
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("取消", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                        }
                    }
                    Button(
                        enabled = range.selectedEndDateMillis != null,
                        onClick = {
                            val pickedFrom = range.selectedStartDateMillis?.let { Dates.pickerToDate(it).toString() }
                            val pickedTo = range.selectedEndDateMillis?.let { Dates.pickerToDate(it).toString() }
                            runAfterRangeHide {
                                from = pickedFrom
                                to = pickedTo
                                rangePicker = false
                            }
                        },
                        shape = RoundedCornerShape(50),
                        interactionSource = applySource,
                        modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).pressScale(applySource, 0.96f),
                    ) { Text("应用", style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }

    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = selected,
        contentKey = { it?.let(rowKey) },
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            } else if (targetState != null) {
                (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { it } +
                    fadeIn(tween(Motion.SHORT, easing = Motion.Decelerate), initialAlpha = 0.92f)) togetherWith
                    (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { -it / 5 } +
                        fadeOut(tween(Motion.MEDIUM, easing = Motion.Emphasized), targetAlpha = 0.88f))
            } else {
                (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { -it / 5 } +
                    fadeIn(tween(Motion.MEDIUM, easing = Motion.Emphasized), initialAlpha = 0.88f)) togetherWith
                    (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { it } +
                        fadeOut(tween(Motion.SHORT, easing = Motion.Accelerate), targetAlpha = 0.92f))
            }.apply {
                targetContentZIndex = if (targetState != null) 1f else 0f
            }
        },
        label = "entrySearchReaderTransition",
    ) { activeSelection ->
        if (activeSelection != null) {
            val close = { selectedId = null }
            key(rowKey(activeSelection)) { reader(activeSelection, term, close) }
        } else {
            val hasRange = from != null && to != null
            GlassScaffold(topBar = {
                EntrySearchBar(title, query, { query = it }, focus, onBack, actions = {
                    HeaderAction(
                        Icons.Outlined.DateRange,
                        dateLabel,
                        onClick = { keyboard?.hide(); rangePicker = true },
                        tint = if (hasRange) cs.primary else cs.onSurface,
                    )
                })
            }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    if (hasRange) {
                        val clearRangeSource = remember { MutableInteractionSource() }
                        Row(
                            Modifier
                                .padding(horizontal = 16.dp, vertical = 2.dp)
                                .heightIn(min = 48.dp)
                                .pressScale(clearRangeSource, 0.97f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.primaryContainer.copy(alpha = 0.78f))
                                .border(0.75.dp, cs.primary.copy(alpha = 0.35f), RoundedCornerShape(50))
                                .clickable(
                                    interactionSource = clearRangeSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { from = null; to = null }
                                .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.DateRange, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(15.dp))
                            Text(
                                "$dateLabel · $from 至 $to",
                                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                color = cs.onPrimaryContainer,
                                fontWeight = FontWeight.Medium,
                            )
                            Icon(Icons.Default.Close, "清除日期范围", tint = cs.onPrimaryContainer, modifier = Modifier.size(15.dp))
                        }
                    }
                    if (term.isNotEmpty() && rows == null) {
                        Text(
                            "搜索中…",
                            Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.onSurfaceVariant,
                        )
                    } else {
                        LazyColumn(
                            Modifier.fillMaxSize().scrollIndicator(list),
                            state = list,
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val visible = rows.orEmpty().take(limit)
                            val more = rows != null && rows.size > limit
                            if (term.isEmpty() || visible.isEmpty()) {
                                item {
                                    val message = if (term.isEmpty()) prompt else "没有找到「$term」"
                                    SearchEmptyState(
                                        icon = if (term.isEmpty()) Icons.Outlined.Search else Icons.Outlined.SearchOff,
                                        message = message,
                                    )
                                }
                            } else {
                                item {
                                    val message = if (more) "已显示 " + countLabel(visible.size) else countLabel(visible.size)
                                    Text(
                                        message,
                                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                }
                            }
                            items(visible, key = rowKey) { entry ->
                                row(entry, term) {
                                    focusManager.clearFocus()
                                    keyboard?.hide()
                                    selectedId = rowKey(entry)
                                }
                            }
                            if (more) {
                                item {
                                    val moreSource = remember { MutableInteractionSource() }
                                    OutlinedButton(
                                        onClick = { limit += RESULTS_PER_PAGE },
                                        shape = RoundedCornerShape(50),
                                        interactionSource = moreSource,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp)
                                            .heightIn(min = 48.dp)
                                            .pressScale(moreSource, 0.97f),
                                    ) { Text("加载更多") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Calm centered illustrated state for blank or zero-result searches. */
@Composable
internal fun SearchEmptyState(icon: androidx.compose.ui.graphics.vector.ImageVector, message: String) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(cs.primary.copy(alpha = 0.08f))
                .border(0.75.dp, cs.primary.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(50.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.13f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = cs.primary, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun EntrySearchBar(
    title: String,
    query: String,
    onQueryChange: (String) -> Unit,
    focus: FocusRequester,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val cs = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    val pillShape = RoundedCornerShape(50)
    val borderColor by animateColorAsState(
        if (focused) cs.primary.copy(alpha = 0.55f) else Color.Transparent,
        tween(160),
        label = "searchFocusBorder",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 6.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .frosted(LocalBackdrop.current, pillShape, glass, elevation = 6.dp)
                .clip(pillShape)
                .border(1.2.dp, borderColor, pillShape)
                .padding(start = 14.dp, end = if (query.isEmpty()) 14.dp else 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                tint = if (focused) cs.primary else cs.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f).padding(vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = cs.onSurface),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (query.isNotEmpty()) {
                val clearSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .pressScale(clearSource, 0.92f)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = clearSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            onQueryChange("")
                            runCatching { focus.requestFocus() }
                            keyboard?.show()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, "清空搜索", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
            }
        }
        actions()
    }
}
