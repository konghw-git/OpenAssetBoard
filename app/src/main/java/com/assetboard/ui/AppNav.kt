package com.assetboard.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.assetboard.AppContainer
import com.assetboard.R
import com.assetboard.data.Epoch
import com.assetboard.domain.LedgerException
import com.assetboard.ui.account.AccountDetailScreen
import com.assetboard.ui.components.Backdrop
import com.assetboard.ui.components.DustHost
import com.assetboard.ui.components.DustState
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.LocalHostShell
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.frosted
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.account.AccountEditScreen
import com.assetboard.ui.diary.DiaryCalendarScreen
import com.assetboard.ui.diary.DiaryScreen
import com.assetboard.ui.diary.DiarySearchScreen
import com.assetboard.ui.health.FoodScreen
import com.assetboard.ui.health.HealthScreen
import com.assetboard.ui.notes.NoteScreen
import com.assetboard.ui.notes.NoteSearchScreen
import com.assetboard.ui.notes.NotesScreen
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.record.FlowEditScreen
import com.assetboard.ui.bill.BillScreen
import com.assetboard.ui.record.ValuationEditScreen
import com.assetboard.ui.settings.GroupsScreen
import com.assetboard.ui.settings.PreRestoreScreen
import com.assetboard.ui.settings.ReminderGuideScreen
import com.assetboard.ui.settings.UpdatePrompt
import com.assetboard.ui.settings.SettingsScreen
import com.assetboard.ui.settings.TrashScreen
import com.assetboard.ui.stocktake.StocktakeScreen
import com.assetboard.ui.stocktake.StocktakeReceiptNotice
import com.assetboard.ui.sync.AccountScreen
import com.assetboard.ui.todo.TodoHomeScreen
import com.assetboard.ui.todo.TodoDetailScreen
import com.assetboard.ui.assistant.AssistantScreen
import com.assetboard.ui.todo.TodoSearchScreen
import com.assetboard.ui.trend.TrendScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.roundToInt

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/**
 * Shared error plumbing: rule violations surface as a dialog, never as a crash. The data epoch is
 * bound when the ViewModel is created and travels with every write it launches, so a screen
 * opened before a restore cannot write into the restored data.
 */
open class ActionViewModel(private val appContainer: AppContainer) : ViewModel() {
    val error = MutableStateFlow<String?>(null)

    protected var epoch: Epoch = appContainer.gate.bound()
        private set

    init {
        viewModelScope.launch {
            appContainer.mergeGeneration.drop(1).collect {
                epoch = appContainer.gate.bound()
            }
        }
    }

    /** viewModelScope plus the bound epoch; launch every write from here. */
    protected fun launchBound(block: suspend CoroutineScope.() -> Unit) = viewModelScope.launch(epoch, block = block)

    protected fun action(onSuccess: () -> Unit = {}, onFailure: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch(epoch) {
            try {
                block()
                onSuccess()
            } catch (e: CancellationException) {
                throw e
            } catch (e: LedgerException) {
                onFailure()
                error.value = e.message
            } catch (e: Exception) {
                onFailure()
                error.value = friendlyActionError(e)
            }
        }
    }
}

private val rawJavaClassPrefix = Regex("""^(?:[a-z_][a-z0-9_]*\.)+[A-Z][A-Za-z0-9_$]*(?:Exception|Error):\s*""")
private val bareJavaClassName = Regex("""^(?:[a-z_][a-z0-9_]*\.)+[A-Z][A-Za-z0-9_$]*$""")

private fun friendlyActionError(e: Throwable): String {
    val clean = e.message?.trim()?.replace(rawJavaClassPrefix, "")?.trim()
    return if (!clean.isNullOrEmpty() && !bareJavaClassName.matches(clean)) clean else "操作未能完成，请稍后重试"
}

object Routes {
    /** The five tabs, side by side in one pager. */
    const val HOME = "home"
    const val TREND = "trend"
    const val SETTINGS = "settings"
    const val GROUPS = "groups"
    const val TRASH = "trash"
    const val PRE_RESTORE = "pre_restore"
    const val SYNC_ACCOUNT = "sync_account"
    const val REMINDER_GUIDE = "reminder_guide"
    const val BILLS = "bills"
    const val DIARY_SEARCH = "diary_search"
    const val TODO_SEARCH = "todo_search"
    const val NOTE_SEARCH = "note_search"
    /** A note's page; without [id] a new note, placed in [topicId] on its first write. */
    fun note(id: String? = null, topicId: String? = null) = "note?id=${id.orEmpty()}&topic=${topicId.orEmpty()}"
    fun health(record: Boolean = false) = "health?record=${if (record) "1" else ""}"
    fun food(record: Boolean = false) = "food?record=${if (record) "1" else ""}"
    fun stocktake(snapshotId: String? = null) = "stocktake?snapshotId=${snapshotId.orEmpty()}"
    fun account(id: String, period: LongRange? = null) =
        if (period == null) "account/$id" else "account/$id?from=${period.first}&to=${period.last}"
    fun accountEdit(id: String? = null, groupId: String? = null) = "account_edit?id=${id.orEmpty()}&groupId=${groupId.orEmpty()}"
    fun valuation(accountId: String, id: String? = null) = "valuation?accountId=$accountId&id=${id.orEmpty()}"
    fun flow(accountId: String? = null, id: String? = null, kind: String? = null) =
        "flow?accountId=${accountId.orEmpty()}&id=${id.orEmpty()}&kind=${kind.orEmpty()}"
    fun diaryCalendar(date: String) = "diary_calendar?date=$date"
}

/** Something outside asked for a page: a shortcut, a notification, the widget. */
sealed interface OpenRequest {
    data object Bill : OpenRequest
    data object Stocktake : OpenRequest
    data class Todo(val id: String) : OpenRequest
    data object TodoToday : OpenRequest
    data object Diary : OpenRequest
    data object QuickAdd : OpenRequest
    data object Assets : OpenRequest
    data object Notes : OpenRequest
    data class Note(val id: String) : OpenRequest
}

/** The tabs in pager order. */
private enum class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    ASSETS("资产", Icons.Outlined.AccountBalanceWallet, Icons.Filled.AccountBalanceWallet),
    TODO("待办", Icons.Outlined.TaskAlt, Icons.Filled.TaskAlt),
    AI("AI", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome),
    DIARY("日记", Icons.Outlined.EditNote, Icons.Filled.EditNote),
    NOTES("笔记", Icons.Outlined.AutoStories, Icons.Filled.AutoStories),
}

private const val PICKED_DATE = "picked_date"

/** Finger speed along the bottom bar, px/s, past which a release goes on to the next tab. */
private const val BAR_FLICK = 700f

/**
 * The floating tab bar: its height, the gap under it, and how far the pages run on beneath its
 * top edge, so what scrolls past shows frosted through it.
 */
private val BarHeight = 56.dp
private val BarMargin = 10.dp
private val BarOverlap = 22.dp

/**
 * What a tab page keeps clear at its foot for the floating bar: the pages run on under it by
 * [BarOverlap], so a snackbar or button set at a page's bottom edge would sit behind the bar.
 */
val TabPageBottomInset: Dp = BarOverlap + 8.dp

private fun optional(name: String) = navArgument(name) { type = NavType.StringType; defaultValue = "" }

private fun NavBackStackEntry.arg(name: String): String? = arguments?.getString(name)?.takeIf { it.isNotEmpty() }

/**
 * The app shell: five tabs in a pager (swipe the page, tap the bar or slide along it), pages pushed over them, rebuilt from scratch after every restore
 * (fresh ViewModels, fresh epoch). Cold start always lands on the assets tab.
 */
@Composable
fun AppNav(open: OpenRequest?, onOpenHandled: () -> Unit) {
    val container = LocalContainer.current
    val generation by container.restoreGeneration.collectAsStateWithLifecycle()
    val frozen by container.gate.frozen.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(container) {
        container.announcements.collect {
            container.announcementHandled()
            snackbar.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long)
        }
    }
    val dust = remember { DustState() }
    val backdrop = rememberBackdrop()
    Box(Modifier.fillMaxSize()) {
        // Never expose root [backdrop] inside [Shell] (which wraps Scaffold in backdropSource(backdrop)),
        // preventing child RenderNodes (e.g. PullHint) from forming cyclic DisplayLists in libhwui.
        CompositionLocalProvider(LocalDust provides dust, LocalHostShell provides true, LocalBackdrop provides null) {
            key(generation) { Shell(open, onOpenHandled, backdrop, snackbar, frozen) }
        }
        // Above every page, so a deleted card's dust can drift over the rest of the list.
        DustHost(dust)
        GlassSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = BarHeight + BarMargin + 10.dp), backdrop)
        UpdatePrompt()
        if (frozen) {
            val cs = MaterialTheme.colorScheme
            val frozenShape = RoundedCornerShape(24.dp)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .frosted(backdrop, frozenShape, glass)
                        .clip(frozenShape)
                        .padding(horizontal = 26.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        Modifier.size(22.dp),
                        strokeWidth = 2.6.dp,
                        color = cs.primary,
                    )
                    Text(
                        "正在恢复数据…",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Shell(
    open: OpenRequest?,
    onOpenHandled: () -> Unit,
    backdrop: Backdrop,
    snackbar: SnackbarHostState,
    frozen: Boolean,
) {
    val nav = rememberNavController()
    // Todo requests are handed to the todo tab, which shows them in place (sheet, view, composer).
    var todoRequest by remember { mutableStateOf<OpenRequest?>(null) }
    var billRequested by rememberSaveable { mutableStateOf(false) }
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    // Swiping is off while the diary is being typed in, so a sideways stroke never leaves the page.
    var diaryEditing by remember { mutableStateOf(false) }
    var assistantEditing by remember { mutableStateOf(false) }
    fun showTab(tab: Tab) {
        nav.popBackStack(Routes.HOME, inclusive = false)
        scope.launch { pager.scrollToPage(tab.ordinal) }
    }
    // A note's source: the diary tab, on that day. Only setting the date would leave it pending
    // until the diary page happened to be composed.
    val openDiary: (java.time.LocalDate) -> Unit = { d ->
        nav.getBackStackEntry(Routes.HOME).savedStateHandle[PICKED_DATE] = d.toString()
        showTab(Tab.DIARY)
    }
    val openNote: (String) -> Unit = { id -> nav.navigate(Routes.note(id)) }
    LaunchedEffect(open) {
        if (open != null && nav.currentBackStackEntry == null) nav.currentBackStackEntryFlow.first()
        when (open) {
            null -> return@LaunchedEffect
            OpenRequest.Bill -> { showTab(Tab.ASSETS); billRequested = true }
            OpenRequest.Stocktake -> { showTab(Tab.ASSETS); nav.navigate(Routes.stocktake()) { launchSingleTop = true } }
            is OpenRequest.Todo, OpenRequest.TodoToday, OpenRequest.QuickAdd -> {
                showTab(Tab.TODO)
                todoRequest = open
            }
            OpenRequest.Diary -> showTab(Tab.DIARY)
            OpenRequest.Assets -> showTab(Tab.ASSETS)
            OpenRequest.Notes -> showTab(Tab.NOTES)
            is OpenRequest.Note -> { showTab(Tab.NOTES); openNote(open.id) }
        }
        onOpenHandled()
    }
    val back: () -> Unit = { nav.popBackStack() }
    val entry by nav.currentBackStackEntryAsState()
    entry?.let { owner ->
        val handle = owner.savedStateHandle
        val savedId by handle.getStateFlow<String?>("savedStocktake", null).collectAsStateWithLifecycle()
        savedId?.let { id ->
            key(owner, id) {
                DisposableEffect(Unit) { onDispose { handle["savedStocktake"] = null } }
                StocktakeReceiptNotice(id, snackbar,
                    onOpenAccount = { account, period -> nav.navigate(Routes.account(account, period)) { launchSingleTop = true } },
                    onDismiss = { handle["savedStocktake"] = null })
            }
        }
    }
    val imeVisible = WindowInsets.isImeVisible
    val isHomeRoute = entry?.destination?.route == Routes.HOME
    val showBar by remember(isHomeRoute, pager, imeVisible) {
        derivedStateOf { isHomeRoute && !(pager.currentPage == Tab.AI.ordinal && imeVisible) }
    }
    val hasSnackbar by remember(snackbar) {
        derivedStateOf { snackbar.currentSnackbarData != null }
    }
    val recordBackdrop = showBar || hasSnackbar || frozen
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    // A finger sliding along the bar drags the pages with it, a tab's width per page, the
    // highlight following the finger; let go, and it settles on the nearest tab.
    var barWidth by remember { mutableIntStateOf(0) }
    var barDragging by remember { mutableStateOf(false) }
    val barDrag = rememberDraggableState { d ->
        val tab = barWidth.toFloat() / Tab.entries.size
        val page = pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing
        if (tab > 0f) pager.dispatchRawDelta(d * page / tab)
    }
    LaunchedEffect(pager.currentPage) { if (barDragging) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick) }

    Box(Modifier.fillMaxSize()) {
        // The bar floats over the pages and frosts what scrolls under it, so it stays outside the
        // backdrop it blurs; bypass full-screen offscreen layer recording on secondary pages when
        // neither the floating bar nor a snackbar is visible.
        Scaffold(
            modifier = if (recordBackdrop) Modifier.backdropSource(backdrop) else Modifier,
            containerColor = cs.background,
            bottomBar = {
                if (showBar) Spacer(Modifier.fillMaxWidth().navigationBarsPadding().height(BarHeight + BarMargin - BarOverlap))
            },
            contentWindowInsets = WindowInsets(0),
        ) { padding ->
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
            val reducedMotion = rememberReducedMotion()
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                modifier = Modifier.padding(bottom).consumeWindowInsets(bottom),
                // Symmetric spatial path: underlying page shifts gently left with subtle parallax
                // recession (never fading to 0 alpha to expose bare scaffold ground) while pushed
                // pages glide in from the right; pop mirrors the exact reverse trajectory.
                enterTransition = {
                    if (reducedMotion) {
                        fadeIn(tween(120))
                    } else {
                        slideInHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { it } +
                            fadeIn(tween(Motion.SHORT, easing = Motion.Decelerate), initialAlpha = 0.92f)
                    }
                },
                exitTransition = {
                    if (reducedMotion) {
                        fadeOut(tween(120), targetAlpha = 0.92f)
                    } else {
                        slideOutHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { -it / 5 } +
                            scaleOut(tween(Motion.LONG, easing = Motion.Emphasized), targetScale = 0.97f) +
                            fadeOut(tween(Motion.LONG, easing = Motion.Emphasized), targetAlpha = 0.88f)
                    }
                },
                popEnterTransition = {
                    if (reducedMotion) {
                        fadeIn(tween(120), initialAlpha = 0.92f)
                    } else {
                        slideInHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { -it / 5 } +
                            scaleIn(tween(Motion.LONG, easing = Motion.Emphasized), initialScale = 0.97f) +
                            fadeIn(tween(Motion.LONG, easing = Motion.Emphasized), initialAlpha = 0.88f)
                    }
                },
                popExitTransition = {
                    if (reducedMotion) {
                        fadeOut(tween(120))
                    } else {
                        slideOutHorizontally(tween(Motion.LONG, easing = Motion.Emphasized)) { it } +
                            fadeOut(tween(Motion.MEDIUM, easing = Motion.Accelerate), targetAlpha = 0.92f)
                    }
                },
            ) {
                val settings = { nav.navigate(Routes.SETTINGS) }
                composable(Routes.HOME) { e ->
                    // Back from another tab goes to the assets tab first, as the bar did before.
                    BackHandler(pager.currentPage != Tab.ASSETS.ordinal) { scope.launch { pager.animateScrollToPage(Tab.ASSETS.ordinal) } }
                    // Strokes over a row work the row; everything that is not a row turns the tabs.
                    HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !(diaryEditing && pager.currentPage == Tab.DIARY.ordinal) && !(assistantEditing && pager.currentPage == Tab.AI.ordinal), key = { it }) { page ->
                        when (Tab.entries[page]) {
                            Tab.ASSETS -> OverviewScreen(
                                billRequested = billRequested,
                                onBillHandled = { billRequested = false },
                                onOpenAccount = { nav.navigate(Routes.account(it)) },
                                onStocktake = { nav.navigate(Routes.stocktake()) },
                                onEditStocktake = { nav.navigate(Routes.stocktake(it)) },
                                onTrend = { nav.navigate(Routes.TREND) },
                                onSettings = settings,
                                onRestoreBackup = { nav.navigate("${Routes.SETTINGS}?restore=true") },
                                onOpenSyncAccount = { nav.navigate(Routes.SYNC_ACCOUNT) },
                                onAddAccount = { groupId -> nav.navigate(Routes.accountEdit(groupId = groupId)) },
                                onHealth = { record -> nav.navigate(Routes.health(record)) },
                                onFood = { record -> nav.navigate(Routes.food(record)) },
                                onBills = { nav.navigate(Routes.BILLS) },
                                onGroups = { nav.navigate(Routes.GROUPS) },
                            )
                            Tab.TODO -> TodoHomeScreen(
                                onSettings = settings,
                                onSearch = { nav.navigate(Routes.TODO_SEARCH) },
                                onGuide = { nav.navigate(Routes.REMINDER_GUIDE) },
                                request = todoRequest,
                                onRequestHandled = { todoRequest = null },
                            )
                            Tab.AI -> AssistantScreen(
                                onEditingChange = { assistantEditing = it },
                                onSettings = settings,
                                onOpenSource = { source ->
                                    when (source.kind) {
                                        "note" -> openNote(source.id)
                                        "diary" -> nav.navigate("assistant_diary/${source.id}")
                                        "todo" -> nav.navigate("assistant_todo/${source.id}")
                                        "account" -> nav.navigate(Routes.account(source.id))
                                        "assets" -> showTab(Tab.ASSETS)
                                    }
                                },
                            )
                            Tab.DIARY -> {
                                val picked by e.savedStateHandle.getStateFlow<String?>(PICKED_DATE, null).collectAsStateWithLifecycle()
                                DisposableEffect(Unit) { onDispose { diaryEditing = false } }
                                DiaryScreen(
                                    pickedDate = picked,
                                    onPickedHandled = { e.savedStateHandle[PICKED_DATE] = null },
                                    onCalendar = { day -> nav.navigate(Routes.diaryCalendar(day.toString())) },
                                    onSearch = { nav.navigate(Routes.DIARY_SEARCH) },
                                    onSettings = settings,
                                    onStocktake = { nav.navigate(Routes.stocktake()) },
                                    onOpenStocktake = { nav.navigate(Routes.stocktake(it)) },
                                    // Leaving the tab ends the typing first; the focused text keeps the
                                    // page composed, so its own dispose would never come.
                                    active = pager.targetPage == Tab.DIARY.ordinal,
                                    onEditingChange = { diaryEditing = it },
                                    onOpenNote = openNote,
                                )
                            }
                            Tab.NOTES -> NotesScreen(
                                onOpen = openNote,
                                onNew = { topicId -> nav.navigate(Routes.note(topicId = topicId)) },
                                onSearch = { nav.navigate(Routes.NOTE_SEARCH) },
                                onSettings = settings,
                            )
                        }
                    }
                }
                val pickDate: (java.time.LocalDate) -> Unit = { d ->
                    nav.previousBackStackEntry?.savedStateHandle?.set(PICKED_DATE, d.toString())
                    nav.popBackStack()
                }
                composable("diary_calendar?date={date}", arguments = listOf(optional("date"))) {
                    DiaryCalendarScreen(initial = it.arg("date"), onBack = back, onPick = pickDate)
                }
                composable(Routes.DIARY_SEARCH) {
                    DiarySearchScreen(onBack = back, onPick = { nav.navigate("diary_result/$it") })
                }
                composable("diary_result/{date}") { e ->
                    val date by e.savedStateHandle.getStateFlow<String?>(PICKED_DATE, e.arg("date")).collectAsStateWithLifecycle()
                    DiaryScreen(date, {},
                        onCalendar = { nav.navigate(Routes.diaryCalendar(it.toString())) },
                        onSearch = back, onSettings = settings, onStocktake = { nav.navigate(Routes.stocktake()) },
                        onOpenStocktake = { nav.navigate(Routes.stocktake(it)) },
                        onOpenNote = openNote,
                        onBackToResults = { if (nav.currentBackStackEntry == e) nav.popBackStack() })
                }
                composable(Routes.TODO_SEARCH) { TodoSearchScreen(onBack = back) }
                composable("assistant_todo/{id}") { entry ->
                    TodoDetailScreen(entry.arg("id").orEmpty(), onBack = back,
                        onOpenTodo = { nav.navigate("assistant_todo/$it") })
                }
                composable("assistant_diary/{date}") { e ->
                    val date by e.savedStateHandle.getStateFlow<String?>(PICKED_DATE, e.arg("date")).collectAsStateWithLifecycle()
                    DiaryScreen(date, {},
                        onCalendar = { nav.navigate(Routes.diaryCalendar(it.toString())) },
                        onSearch = back, onSettings = settings,
                        onStocktake = { nav.navigate(Routes.stocktake()) },
                        onOpenStocktake = { nav.navigate(Routes.stocktake(it)) },
                        onOpenNote = openNote,
                        onBackToResults = back, backDescription = "返回 AI 对话")
                }
                composable("note?id={id}&topic={topic}", arguments = listOf(optional("id"), optional("topic"))) {
                    NoteScreen(onBack = back, onOpenDiary = openDiary)
                }
                composable(Routes.NOTE_SEARCH) {
                    // The results stay underneath: back from a note returns to them.
                    NoteSearchScreen(onBack = back, onOpen = openNote)
                }
                composable(Routes.TRASH) { TrashScreen(onBack = back) }
                composable(Routes.PRE_RESTORE) { PreRestoreScreen(onBack = back) }
                composable(Routes.REMINDER_GUIDE) { ReminderGuideScreen(onBack = back) }
                composable(Routes.BILLS) { BillScreen(onBack = back, onAddAccount = { nav.navigate(Routes.accountEdit()) }) }
                composable("stocktake?snapshotId={snapshotId}", arguments = listOf(optional("snapshotId"))) { e ->
                    StocktakeScreen(snapshotId = e.arg("snapshotId"), onBack = back, onSaved = { id ->
                        if (nav.currentBackStackEntry == e) {
                            nav.previousBackStackEntry?.savedStateHandle?.set("savedStocktake", id)
                            nav.popBackStack()
                        }
                    })
                }
                composable("health?record={record}", arguments = listOf(optional("record"))) {
                    HealthScreen(onBack = back, startRecording = it.arg("record") != null)
                }
                composable("food?record={record}", arguments = listOf(optional("record"))) {
                    FoodScreen(onBack = back, startRecording = it.arg("record") != null, onWeigh = { nav.navigate(Routes.health(record = true)) })
                }
                composable(Routes.TREND) {
                    TrendScreen(
                        onBack = back,
                        onOpenStocktake = { id -> nav.navigate(Routes.stocktake(id)) },
                        onNewStocktake = { nav.navigate(Routes.stocktake()) },
                        onOpenAccount = { account, period -> nav.navigate(Routes.account(account, period)) },
                    )
                }
                composable("account/{id}?from={from}&to={to}", arguments = listOf(navArgument("id") { type = NavType.StringType }, optional("from"), optional("to"))) {
                    val id = it.arg("id")!!
                    val from = it.arg("from")?.toLongOrNull()
                    val to = it.arg("to")?.toLongOrNull()
                    AccountDetailScreen(
                        accountId = id,
                        period = if (from != null && to != null && from < to) from..to else null,
                        onBack = back,
                        onEdit = { nav.navigate(Routes.accountEdit(id)) },
                        onNewValuation = { nav.navigate(Routes.valuation(id)) },
                        onOpenValuation = { vid -> nav.navigate(Routes.valuation(id, vid)) },
                        onNewFlow = { kind -> nav.navigate(Routes.flow(accountId = id, kind = kind)) },
                        onOpenFlow = { fid -> nav.navigate(Routes.flow(accountId = id, id = fid)) },
                        onOpenStocktake = { sid -> nav.navigate(Routes.stocktake(sid)) },
                    )
                }
                composable("account_edit?id={id}&groupId={groupId}", arguments = listOf(optional("id"), optional("groupId"))) {
                    AccountEditScreen(
                        accountId = it.arg("id"),
                        initialGroupId = it.arg("groupId"),
                        onBack = back,
                        onCreated = { newId ->
                            nav.popBackStack()
                            nav.navigate(Routes.account(newId))
                        },
                        onDeleted = { nav.popBackStack(Routes.HOME, inclusive = false) },
                        onRecordOutflow = { accountId -> nav.navigate(Routes.flow(accountId = accountId, kind = "EXTERNAL_OUT")) },
                    )
                }
                composable("valuation?accountId={accountId}&id={id}", arguments = listOf(optional("accountId"), optional("id"))) {
                    ValuationEditScreen(accountId = it.arg("accountId")!!, valuationId = it.arg("id"), onBack = back)
                }
                composable("flow?accountId={accountId}&id={id}&kind={kind}", arguments = listOf(optional("accountId"), optional("id"), optional("kind"))) {
                    FlowEditScreen(accountId = it.arg("accountId"), flowId = it.arg("id"), initialKind = it.arg("kind"), onBack = back)
                }
                composable("${Routes.SETTINGS}?restore={restore}", arguments = listOf(optional("restore"))) { entry ->
                    SettingsScreen(
                        onBack = back,
                        startRestore = entry.arg("restore") == "true",
                        onGroups = { nav.navigate(Routes.GROUPS) },
                        onTrash = { nav.navigate(Routes.TRASH) },
                        onPreRestore = { nav.navigate(Routes.PRE_RESTORE) },
                        onGuide = { nav.navigate(Routes.REMINDER_GUIDE) },
                        onSyncAccount = { nav.navigate(Routes.SYNC_ACCOUNT) },
                    )
                }
                composable(Routes.SYNC_ACCOUNT) { AccountScreen(onBack = back) }
                composable(Routes.GROUPS) {
                    GroupsScreen(onBack = back)
                }
            }
        }
        // Soft scroll-edge feather behind the floating tab bar so scrolling content dissolves into
        // the glass chrome instead of stopping behind a hard cut.
        AnimatedVisibility(
            showBar,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            enter = fadeIn(tween(Motion.MEDIUM)),
            exit = fadeOut(tween(Motion.SHORT)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(BarHeight + BarMargin + 22.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to cs.background.copy(alpha = 0.45f),
                            1f to cs.background.copy(alpha = 0.82f),
                        ),
                    ),
            )
        }
        AnimatedVisibility(
            showBar,
            Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(tween(Motion.MEDIUM, easing = Motion.Decelerate)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(Motion.SHORT, easing = Motion.Accelerate)) { it } + fadeOut(tween(Motion.SHORT)),
        ) {
            TabBar(
                pager, backdrop,
                onSelect = { scope.launch { pager.animateScrollToPage(it, animationSpec = Motion.soft()) } },
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = BarMargin)
                    .onSizeChanged { barWidth = it.width }
                    .draggable(
                        barDrag, Orientation.Horizontal,
                        onDragStarted = {
                            pager.stopScroll(MutatePriority.UserInput)
                            barDragging = true
                        },
                        onDragStopped = { v ->
                            barDragging = false
                            val at = pager.currentPage + pager.currentPageOffsetFraction
                            val to = when {
                                v > BAR_FLICK -> ceil(at)
                                v < -BAR_FLICK -> floor(at)
                                else -> round(at)
                            }.toInt().coerceIn(0, Tab.entries.lastIndex)
                            pager.animateScrollToPage(to, animationSpec = Motion.soft())
                        },
                    ),
            )
        }
    }
}

/**
 * The tabs as a frosted Liquid Glass pill floating over the pages. The highlight glides with the
 * pager or a finger along the bar, with subtle optical lift and crisp monochrome/accent balance.
 */
@Composable
private fun TabBar(pager: PagerState, backdrop: Backdrop, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = RoundedCornerShape(50)
    val haptic = LocalHapticFeedback.current
    fun position() = pager.currentPage + pager.currentPageOffsetFraction
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(BarHeight)
            .frosted(backdrop, shape, glass, blur = 26.dp, elevation = 14.dp)
            .clip(shape)
            .padding(4.dp),
    ) {
        val w = maxWidth / Tab.entries.size
        val pillTop = if (dark) cs.primary.copy(alpha = 0.24f) else cs.primary.copy(alpha = 0.14f)
        val pillBottom = if (dark) cs.primary.copy(alpha = 0.13f) else cs.primary.copy(alpha = 0.08f)
        val pillRimTop = if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f)
        val pillRimBottom = if (dark) cs.primary.copy(alpha = 0.14f) else cs.primary.copy(alpha = 0.12f)
        Box(
            Modifier
                .offset { IntOffset((w.toPx() * position()).roundToInt(), 0) }
                .width(w)
                .fillMaxHeight()
                .clip(shape)
                .background(Brush.verticalGradient(listOf(pillTop, pillBottom)))
                .border(0.75.dp, Brush.verticalGradient(listOf(pillRimTop, pillRimBottom)), shape),
        )
        Row(Modifier.fillMaxSize()) {
            Tab.entries.forEach { tab ->
                val selected = pager.currentPage == tab.ordinal
                // How much of the highlight is under this tab, from 0 to 1.
                fun proximity() = (1f - abs(position() - tab.ordinal)).coerceIn(0f, 1f)
                val color = if (selected) cs.primary else cs.onSurfaceVariant
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shape)
                        .selectable(selected, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                            if (!selected) {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(tab.ordinal)
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer {
                        val near = proximity()
                        val s = 1f + 0.10f * near
                        scaleX = s; scaleY = s
                        translationY = -1.5.dp.toPx() * near
                    }) {
                        if (tab == Tab.AI) {
                            Icon(
                                painterResource(R.drawable.ic_gain_mark),
                                null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - proximity() },
                            )
                            Image(
                                painterResource(R.drawable.ic_gain_brand_icon),
                                null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .graphicsLayer { alpha = proximity() },
                            )
                        } else {
                            Icon(tab.icon, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - proximity() })
                            Icon(tab.selectedIcon, null, tint = cs.primary, modifier = Modifier.size(22.dp).graphicsLayer { alpha = proximity() })
                        }
                    }
                    Spacer(Modifier.height(1.dp))
                    Text(tab.label, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}
