package com.assetboard.ui.widget

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NextPlan
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.AppContainer
import com.assetboard.MainActivity
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.Countdown
import com.assetboard.data.Epoch
import com.assetboard.data.NoteSession
import com.assetboard.data.TodoKind
import com.assetboard.data.UndoOutcome
import com.assetboard.domain.AppClock
import com.assetboard.domain.CountdownState
import com.assetboard.domain.Countdowns
import com.assetboard.domain.Dates
import com.assetboard.domain.LedgerException
import com.assetboard.domain.calendar.ChineseCalendar
import com.assetboard.domain.todo.DateBadge
import com.assetboard.domain.todo.TodoViews
import com.assetboard.reminder.ReminderScheduler
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.LocalHostShell
import com.assetboard.ui.components.LocalGlassSheetDismiss
import com.assetboard.ui.components.LocalGlassSheetRunAfterHide
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.todo.QuickAddDefaults
import com.assetboard.ui.todo.QuickAddForm
import com.assetboard.ui.todo.rememberDeadlineNow
import com.assetboard.ui.todo.rememberToday
import com.assetboard.widget.CountdownWidgetReceiver
import com.assetboard.widget.NetWorthWidgetReceiver
import com.assetboard.widget.NoteWidgetReceiver
import com.assetboard.widget.TodoWidgetReceiver
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What a widget asked the sheet to show: one of [WidgetSheetActivity]'s modes, on [id]. */
data class SheetRequest(val mode: String, val id: String?)

private val SheetRequestSaver: Saver<SheetRequest, List<String>> = Saver(
    save = { listOf(it.mode, it.id.orEmpty()) },
    restore = { SheetRequest(it[0], it.getOrNull(1)?.takeIf { s -> s.isNotEmpty() }) },
)

/** Warm terracotta flame tone shared with v1.6.8 [com.assetboard.widget.CountdownWidget]. */
private fun countdownAccent(dark: Boolean): Color =
    if (dark) Color(0xFFF0A676) else Color(0xFFC85A3A)

@Composable
private fun sheetAccentFor(mode: String): Color {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    return when (mode) {
        WidgetSheetActivity.NOTE_NEW,
        WidgetSheetActivity.NOTE_EDIT,
        -> cs.secondary
        WidgetSheetActivity.COUNTDOWN_ADD,
        WidgetSheetActivity.COUNTDOWN_EDIT,
        WidgetSheetActivity.COUNTDOWN_LIST,
        -> countdownAccent(dark)
        else -> cs.primary
    }
}

/**
 * The sheet over the home screen (or opened in-place from Settings). Countdowns navigate from the
 * list into edit/create and back inside the same sheet with horizontal slide + system back support;
 * incoming widget taps via `onNewIntent` transition smoothly without tearing down the sheet window.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSheets(
    request: SheetRequest,
    mergeGeneration: Int = 0,
    requestVersion: Int = 0,
    onClose: () -> Unit,
) {
    val container = LocalContainer.current
    val writer = rememberWriter(mergeGeneration)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var page by rememberSaveable(stateSaver = SheetRequestSaver) { mutableStateOf(request) }
    var cameFromList by rememberSaveable { mutableStateOf(request.mode == WidgetSheetActivity.COUNTDOWN_LIST) }
    var handledVersion by rememberSaveable { mutableIntStateOf(requestVersion) }
    val reducedMotion = rememberReducedMotion()
    val hasHostShell = LocalHostShell.current || LocalBackdrop.current != null

    LaunchedEffect(request, requestVersion) {
        if (handledVersion != requestVersion) {
            handledVersion = requestVersion
            page = request
            cameFromList = request.mode == WidgetSheetActivity.COUNTDOWN_LIST
        }
    }

    val latestClose by rememberUpdatedState(onClose)
    val dismiss: () -> Unit = remember(scope, sheet, hasHostShell) {
        {
            if (hasHostShell) {
                scope.launch {
                    withTimeoutOrNull(450L) { runCatching { sheet.hide() } }
                    latestClose()
                }
            } else {
                scope.launch { runCatching { sheet.hide() } }
                latestClose()
            }
        }
    }

    val canBackToList = cameFromList &&
        (page.mode == WidgetSheetActivity.COUNTDOWN_ADD || page.mode == WidgetSheetActivity.COUNTDOWN_EDIT)
    BackHandler(enabled = canBackToList) {
        page = SheetRequest(WidgetSheetActivity.COUNTDOWN_LIST, null)
    }

    val targetAccent = sheetAccentFor(page.mode)
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = if (reducedMotion) snap() else tween(Motion.MEDIUM),
        label = "widgetSheetAccent",
    )

    SheetSurface(
        onDismissRequest = onClose,
        sheetState = sheet,
        accent = animatedAccent,
        snackbar = snackbar,
    ) {
        AnimatedContent(
            targetState = page,
            contentKey = { "${it.mode}:${it.id.orEmpty()}" },
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(80)) togetherWith fadeOut(tween(80))
                } else {
                    val forward = targetState.mode != WidgetSheetActivity.COUNTDOWN_LIST
                    (
                        slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w ->
                            if (forward) w / 4 else -w / 4
                        } + fadeIn(tween(Motion.SHORT))
                        ).togetherWith(
                        slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w ->
                            if (forward) -w / 4 else w / 4
                        } + fadeOut(tween(Motion.SHORT)),
                    ).using(SizeTransform(clip = false))
                }
            },
            label = "sheet-page",
        ) { r ->
            Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                when (r.mode) {
                    WidgetSheetActivity.TODO_ADD -> TodoAddPage(onClose = dismiss, writer = writer)
                    WidgetSheetActivity.TODO_EDIT -> TodoEditPage(r.id.orEmpty(), dismiss, writer = writer)
                    WidgetSheetActivity.NOTE_NEW, WidgetSheetActivity.NOTE_EDIT -> NotePage(r.id, dismiss, writer = writer)
                    WidgetSheetActivity.COUNTDOWN_ADD, WidgetSheetActivity.COUNTDOWN_EDIT -> CountdownEditPage(
                        id = r.id,
                        onDone = {
                            if (cameFromList) {
                                page = SheetRequest(WidgetSheetActivity.COUNTDOWN_LIST, null)
                            } else {
                                dismiss()
                            }
                        },
                        onClose = dismiss,
                        onBackToList = if (cameFromList) {
                            { page = SheetRequest(WidgetSheetActivity.COUNTDOWN_LIST, null) }
                        } else null,
                        onDeleted = { deleted ->
                            page = SheetRequest(WidgetSheetActivity.COUNTDOWN_LIST, null)
                            cameFromList = true
                            scope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                val res = snackbar.showSnackbar(
                                    message = "已删除「${deleted.title}」",
                                    actionLabel = "撤销",
                                    duration = SnackbarDuration.Short,
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    writer.write {
                                        container.countdowns.restore(deleted)
                                        runCatching { container.reminders.syncCountdowns() }
                                    }
                                }
                            }
                        },
                        writer = writer,
                    )
                    WidgetSheetActivity.COUNTDOWN_LIST -> CountdownListPage(
                        onOpen = { id -> page = SheetRequest(WidgetSheetActivity.COUNTDOWN_EDIT, id) },
                        onAdd = { page = SheetRequest(WidgetSheetActivity.COUNTDOWN_ADD, null) },
                        onClose = dismiss,
                    )
                    WidgetSheetActivity.WIDGET_GALLERY -> WidgetGalleryPage(onClose = dismiss)
                    else -> LaunchedEffect(Unit) { dismiss() }
                }
            }
        }
    }
}

/** Standalone bottom sheet to add or edit a countdown in-app (e.g. from the diary mood card). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownEditorSheet(id: String?, onDismiss: () -> Unit, onDeleted: (Countdown) -> Unit = {}) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val hasHostShell = LocalHostShell.current || LocalBackdrop.current != null
    val latestDismiss by rememberUpdatedState(onDismiss)
    val dismiss: () -> Unit = remember(scope, sheet, hasHostShell) {
        {
            if (hasHostShell) {
                scope.launch {
                    withTimeoutOrNull(450L) { runCatching { sheet.hide() } }
                    latestDismiss()
                }
            } else {
                scope.launch { runCatching { sheet.hide() } }
                latestDismiss()
            }
        }
    }
    SheetSurface(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        accent = countdownAccent(dark),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
            CountdownEditPage(
                id = id,
                onDone = dismiss,
                onClose = dismiss,
                onBackToList = null,
                onDeleted = { deleted ->
                    onDeleted(deleted)
                    dismiss()
                },
            )
        }
    }
}

/**
 * Aligned with [com.assetboard.ui.components.GlassSheet] two-layer material discipline (28dp top
 * corners, elevated `cs.surfaceContainer` with `LocalAmbient provides null`, 0.75dp bevel rim,
 * top [accent] glow, and micro-scale entrance), while extending seamlessly under the navigation bar
 * on transparent home-screen hosts (`contentWindowInsets = WindowInsets(0)`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetSurface(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    accent: Color? = null,
    snackbar: SnackbarHostState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val space = AppTheme.spacing
    val reducedMotion = rememberReducedMotion()
    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            entrance.animateTo(1f, tween(Motion.MEDIUM, easing = Motion.Decelerate))
        } else {
            entrance.snapTo(1f)
        }
    }
    val scope = rememberCoroutineScope()
    val hasHostShell = LocalHostShell.current || LocalBackdrop.current != null
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val pendingAfterHide = remember { AtomicReference<(() -> Unit)?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            pendingAfterHide.getAndSet(null)?.invoke()
        }
    }
    val smoothDismiss: () -> Unit = remember(scope, sheetState, hasHostShell) {
        {
            if (hasHostShell) {
                scope.launch {
                    withTimeoutOrNull(450L) { runCatching { sheetState.hide() } }
                    pendingAfterHide.getAndSet(null)?.invoke()
                    latestDismiss()
                }
            } else {
                scope.launch { runCatching { sheetState.hide() } }
                pendingAfterHide.getAndSet(null)?.invoke()
                latestDismiss()
            }
        }
    }
    val runAfterHide: ((() -> Unit) -> Unit) = remember(scope, sheetState, hasHostShell) {
        { block ->
            if (pendingAfterHide.compareAndSet(null, block)) {
                if (hasHostShell) {
                    scope.launch {
                        withTimeoutOrNull(450L) { runCatching { sheetState.hide() } }
                        pendingAfterHide.getAndSet(null)?.invoke()
                    }
                } else {
                    scope.launch { runCatching { sheetState.hide() } }
                    pendingAfterHide.getAndSet(null)?.invoke()
                }
            }
        }
    }
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val rimTop = if (dark) Color(0x29FFFFFF) else Color(0xD9FFFFFF)
    val rimBottom = if (dark) Color(0x05FFFFFF) else cs.outlineVariant.copy(alpha = 0.18f)

    ModalBottomSheet(
        onDismissRequest = {
            pendingAfterHide.getAndSet(null)?.invoke()
            onDismissRequest()
        },
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = cs.surfaceContainer,
        contentColor = cs.onSurface,
        scrimColor = Color.Black.copy(alpha = if (dark) 0.52f else 0.34f),
        tonalElevation = 0.dp,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0) },
    ) {
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.isNavigationBarContrastEnforced = false
        }
        CompositionLocalProvider(
            LocalAmbient provides null,
            LocalGlassSheetDismiss provides smoothDismiss,
            LocalGlassSheetRunAfterHide provides runAfterHide,
        ) {
            Box(Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(sheetShape)
                        .drawBehind {
                            if (accent != null && size.width > 0f && size.height > 0f) {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to accent.copy(alpha = if (dark) 0.15f else 0.09f),
                                        0.32f to Color.Transparent,
                                    ),
                                )
                                val c = Offset(size.width * 0.86f, 0f)
                                val r = size.width * 0.65f
                                drawCircle(
                                    Brush.radialGradient(
                                        listOf(accent.copy(alpha = if (dark) 0.17f else 0.11f), Color.Transparent),
                                        center = c,
                                        radius = r,
                                    ),
                                    radius = r,
                                    center = c,
                                )
                            }
                        }
                        .border(0.75.dp, Brush.verticalGradient(listOf(rimTop, rimBottom)), sheetShape),
                ) {
                    Box(
                        Modifier.fillMaxWidth().padding(top = space.md, bottom = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(width = 38.dp, height = 4.dp)
                                .clip(RoundedCornerShape(50))
                                .background((accent ?: cs.onSurface).copy(alpha = if (accent != null) 0.34f else 0.20f)),
                        )
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = entrance.value
                                alpha = 0.25f + 0.75f * p
                                translationY = (1f - p) * 14.dp.toPx()
                                val s = 0.985f + 0.015f * p
                                scaleX = s
                                scaleY = s
                            },
                        content = content,
                    )
                }
                if (snackbar != null) {
                    GlassSnackbarHost(
                        snackbar,
                        Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = 12.dp),
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------ writing from the sheet

/**
 * Writes started from the sheet: on the app scope with the epoch bound when the sheet opened (and
 * advanced on non-destructive cloud sync merges), so one started as the sheet goes away still lands.
 * A refused write says why in a toast; the sheet may be gone by then.
 */
private class SheetWriter(val container: AppContainer, val context: Context) {
    @Volatile private var epoch: Epoch = container.gate.bound()
    val scope: CoroutineScope get() = container.appScope + epoch

    fun advanceEpoch() {
        epoch = container.gate.bound()
    }

    fun write(onDone: () -> Unit = {}, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                withContext(Dispatchers.Main) { onDone() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(context, (e as? LedgerException)?.message ?: "没有保存成功，请再试一次")
            }
        }
    }
}

@Composable
private fun rememberWriter(mergeGeneration: Int? = null): SheetWriter {
    val container = LocalContainer.current
    val context = LocalContext.current.applicationContext
    val liveMergeGen by container.mergeGeneration.collectAsStateWithLifecycle()
    val writer = remember(container) { SheetWriter(container, context) }
    LaunchedEffect(mergeGeneration, liveMergeGen) { writer.advanceEpoch() }
    return writer
}

private suspend fun toast(context: Context, text: String) = withContext(Dispatchers.Main) {
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

private fun openApp(context: Context, open: String, id: String? = null) {
    context.startActivity(
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN, open)
            .apply { if (id != null) putExtra(MainActivity.EXTRA_ID, id) },
    )
}

// ------------------------------------------------------------ shared pieces

/** 48dp touch-target circular action button for sheet headers, housing a 34dp micro-glass chip. */
@Composable
private fun SheetIconAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    accent: Color = MaterialTheme.colorScheme.primary,
    active: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = when {
        active -> accent.copy(alpha = if (dark) 0.24f else 0.14f)
        dark -> Color(0x1CFFFFFF)
        else -> cs.onSurface.copy(alpha = 0.055f)
    }
    val border = when {
        active -> accent.copy(alpha = if (dark) 0.48f else 0.34f)
        dark -> Color(0x26FFFFFF)
        else -> cs.outlineVariant.copy(alpha = 0.58f)
    }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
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
                icon,
                contentDescription = description,
                tint = if (active) accent else tint,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Tactile Bento action tile inside [TodoEditPage] with >= 48dp touch area and theme-safe
 * high-contrast foreground via [contrastingInkOn] in both light and dark modes.
 */
@Composable
private fun RowScope.ActionTile(
    index: Int,
    icon: ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit,
    filled: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(16.dp)
    val tileBg by animateColorAsState(
        targetValue = when {
            filled -> color.copy(alpha = if (dark) 0.22f else 0.14f)
            dark -> cs.surfaceContainerHigh.copy(alpha = 0.55f)
            else -> cs.surfaceContainerLowest
        },
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "actionTileBg",
    )
    val badgeBg by animateColorAsState(
        targetValue = if (filled) color else color.copy(alpha = if (dark) 0.20f else 0.12f),
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "actionBadgeBg",
    )
    val iconTint = if (filled) contrastingInkOn(color) else color
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 68.dp)
            .appear(index)
            .pressScale(source, 0.94f)
            .clip(shape)
            .background(tileBg)
            .border(
                width = 0.65.dp,
                color = if (filled) color.copy(alpha = 0.42f) else cs.outlineVariant.copy(alpha = if (dark) 0.40f else 0.52f),
                shape = shape,
            )
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (filled) FontWeight.SemiBold else FontWeight.Medium,
            color = if (filled) color else cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Modern capsule primary CTA button with checkmark, [pressScale], >= 48dp touch height, and WCAG-safe ink. */
@Composable
private fun DoneButton(
    text: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val ink = when (accent) {
        cs.primary -> cs.onPrimary
        cs.secondary -> cs.onSecondary
        cs.tertiary -> cs.onTertiary
        cs.error -> cs.onError
        else -> contrastingInkOn(accent)
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        interactionSource = source,
        colors = ButtonDefaults.buttonColors(
            containerColor = accent,
            contentColor = ink,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .pressScale(source, 0.96f),
    ) {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

/** A >= 48dp touch-target capsule toggle with theme-calibrated high-contrast active foreground. */
@Composable
private fun Toggle(
    label: String,
    icon: ImageVector,
    on: Boolean,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    val bg by animateColorAsState(
        targetValue = if (on) color else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f),
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "toggleBg",
    )
    val fg = if (on) contrastingInkOn(color) else cs.onSurface
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .heightIn(min = 48.dp)
            .pressScale(source, 0.95f)
            .clip(shape)
            .background(bg)
            .border(
                width = 0.65.dp,
                color = if (on) color.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.55f),
                shape = shape,
            )
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Switch,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (on) fg else cs.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

// ------------------------------------------------------------ todos

/** Quick add, as in the app: Enter saves and keeps the sheet open for the next one. */
@Composable
private fun TodoAddPage(onClose: () -> Unit, writer: SheetWriter = rememberWriter()) {
    val container = LocalContainer.current
    val cs = MaterialTheme.colorScheme
    val lists = container.todos.data.collectAsState().value?.lists?.filter { it.archivedAt == null }.orEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(bottom = 8.dp),
    ) {
        SheetHeader(
            title = "新建待办",
            subtitle = "回车可连记多条，支持识别「明天下午 3 点」",
            icon = Icons.Outlined.CheckCircle,
            accent = cs.primary,
            onClose = onClose,
            modifier = Modifier.padding(start = 18.dp, end = 12.dp, bottom = 6.dp),
        )
        QuickAddForm(
            lists = lists,
            defaults = QuickAddDefaults(plan = AppClock.today()),
            onSave = { draft, onResult ->
                writer.scope.launch {
                    val ok = try {
                        container.todos.create(draft)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        toast(writer.context, (e as? LedgerException)?.message ?: "添加失败，内容已保留")
                        false
                    }
                    withContext(Dispatchers.Main) { onResult(ok) }
                }
            },
            onEmptyDone = onClose,
        )
    }
}

/**
 * One todo: standard [SheetHeader], interactive squircle checkbox matching v1.6.8 [com.assetboard.widget.TodoWidget],
 * title & checklist neatly grouped in [SheetGroupCard] with [RowDivider], and refined Bento action tiles.
 */
@Composable
private fun TodoEditPage(id: String, dismiss: () -> Unit, writer: SheetWriter = rememberWriter()) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val data by container.todos.data.collectAsState()
    val today = rememberToday()
    val todo = data?.todos?.firstOrNull { it.id == id }
    if (data != null && todo == null) {
        LaunchedEffect(Unit) {
            toast(context, "这条待办已不在了")
            dismiss()
        }
        return
    }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(Motion.soft())
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val done = todo != null && !TodoViews.isOpen(todo)
        val listName = todo?.listId?.let { data?.listById?.get(it)?.name }
        SheetHeader(
            title = if (done) "已完成待办" else "待办事项",
            subtitle = listName?.let { "所属清单 · $it" } ?: "修改标题自动保存，勾选即时同步桌面",
            icon = Icons.Outlined.CheckCircle,
            accent = cs.primary,
            onClose = dismiss,
        )

        if (todo == null) {
            Box(Modifier.fillMaxWidth().height(96.dp))
            return@Column
        }

        var title by rememberSaveable(id) { mutableStateOf(todo.title) }
        val latestTitle by rememberUpdatedState(title)
        DisposableEffect(id) {
            onDispose {
                val t = latestTitle.trim()
                if (t.isNotEmpty() && t != todo.title && todo.kind != TodoKind.COMPLETION) {
                    writer.write { container.todos.setTitle(id, t) }
                }
            }
        }

        val tick = remember { Animatable(if (done) 1f else 0f) }
        LaunchedEffect(done, reducedMotion) {
            if (reducedMotion) tick.snapTo(if (done) 1f else 0f)
            else tick.animateTo(if (done) 1f else 0f, Motion.soft())
        }
        val scope = rememberCoroutineScope()

        fun toggleCompleteInPlace() {
            if (done) {
                writer.write {
                    if (container.todos.uncomplete(id) == UndoOutcome.NEEDS_CONFIRM) {
                        throw LedgerException("这条重复待办已在别处改过，请在 App 里撤销")
                    }
                }
            } else {
                writer.write { container.todos.complete(id, todo.stateSeq) }
            }
        }

        val items = data?.checklist?.filter { it.todoId == id }?.sortedBy { it.sortOrder }.orEmpty()
        val badge = TodoViews.trailing(todo, today, now = rememberDeadlineNow())
        val meta = listOfNotNull(
            todo.remindTime,
            listName,
            if (todo.repeatRule != null) "重复" else null,
        )

        SheetGroupCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                SquircleCheckbox(
                    progress = tick.value,
                    checked = done,
                    alert = !done && (todo.important || TodoViews.isOverdue(todo, today)),
                    onToggle = ::toggleCompleteInPlace,
                )
                Spacer(Modifier.width(6.dp))
                Column(
                    Modifier.weight(1f).padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicTextField(
                        value = title,
                        onValueChange = { title = it.replace("\n", "") },
                        enabled = todo.kind != TodoKind.COMPLETION,
                        textStyle = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (done) cs.onSurfaceVariant else cs.onSurface,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                        ),
                        cursorBrush = SolidColor(cs.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { dismiss() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (badge != null || meta.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (badge != null) {
                                val badgeColor = when (badge.tone) {
                                    DateBadge.Tone.ALERT -> cs.error
                                    DateBadge.Tone.WARN -> AppTheme.extra.group(2)
                                    DateBadge.Tone.PLAIN -> cs.onSurfaceVariant
                                }
                                Text(
                                    badge.text,
                                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                    fontWeight = FontWeight.SemiBold,
                                    color = badgeColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(badgeColor.copy(alpha = if (dark) 0.18f else 0.11f))
                                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                                )
                            }
                            if (meta.isNotEmpty()) {
                                Text(
                                    meta.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 2.5.dp),
                                )
                            }
                        }
                    }
                    if (todo.notes.isNotBlank()) {
                        Text(
                            todo.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (items.isNotEmpty()) {
                val doneCount = items.count { it.done }
                Spacer(Modifier.height(10.dp))
                RowDivider(startIndent = 0.dp)
                Row(
                    Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "细项清单",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "$doneCount / ${items.size}",
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
                Column(Modifier.fillMaxWidth()) {
                    items.forEachIndexed { idx, item ->
                        if (idx > 0) RowDivider(startIndent = 34.dp)
                        val itemColor by animateColorAsState(
                            targetValue = if (item.done) cs.primary else cs.outline,
                            animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
                            label = "checklistItem",
                        )
                        val checkShape = RoundedCornerShape(6.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !done) {
                                    writer.write { container.todos.toggleChecklist(item.id) }
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .clip(checkShape)
                                    .background(if (item.done) itemColor else Color.Transparent)
                                    .border(1.6.dp, itemColor, checkShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (item.done) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = contrastingInkOn(itemColor),
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                item.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (item.done) cs.onSurfaceVariant else cs.onSurface,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (done) {
                ActionTile(
                    index = 0,
                    icon = Icons.AutoMirrored.Outlined.Undo,
                    label = "撤销完成",
                    color = cs.primary,
                    onClick = {
                        writer.write(onDone = dismiss) {
                            if (container.todos.uncomplete(id) == UndoOutcome.NEEDS_CONFIRM) {
                                throw LedgerException("这条重复待办已在别处改过，请在 App 里撤销")
                            }
                        }
                    },
                )
            } else {
                ActionTile(
                    index = 0,
                    icon = Icons.Default.Check,
                    label = "完成",
                    color = cs.primary,
                    filled = true,
                    onClick = {
                        scope.launch {
                            if (!reducedMotion) tick.animateTo(1f, Motion.soft()) else tick.snapTo(1f)
                            writer.write(onDone = {
                                scope.launch {
                                    if (!reducedMotion) delay(160)
                                    dismiss()
                                }
                            }) {
                                container.todos.complete(id, todo.stateSeq)
                            }
                        }
                    },
                )
                ActionTile(
                    index = 1,
                    icon = Icons.Outlined.NextPlan,
                    label = "推到明天",
                    color = cs.tertiary,
                    onClick = {
                        writer.write(onDone = dismiss) {
                            container.todos.reschedule(listOf(id), today.plusDays(1), someday = false)
                        }
                    },
                )
                ActionTile(
                    index = 2,
                    icon = if (todo.important) Icons.Default.Flag else Icons.Outlined.Flag,
                    label = if (todo.important) "取消重要" else "重要",
                    color = cs.secondary,
                    filled = todo.important,
                    onClick = {
                        writer.write { container.todos.setImportant(id, !todo.important) }
                    },
                )
            }
            ActionTile(
                index = 3,
                icon = Icons.Outlined.DeleteOutline,
                label = "删除",
                color = cs.error,
                onClick = {
                    writer.write(onDone = dismiss) {
                        container.todos.delete(id)
                        toast(writer.context, "已移到回收站，30 天内可在设置里找回")
                    }
                },
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val openSource = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .heightIn(min = 48.dp)
                    .pressScale(openSource, 0.96f)
                    .clip(RoundedCornerShape(50))
                    .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(50))
                    .clickable(
                        interactionSource = openSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                    ) {
                        dismiss()
                        openApp(context, MainActivity.OPEN_TODO, id)
                    }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("详情与提醒", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            DoneButton("好了", accent = cs.primary, enabled = title.isNotBlank(), onClick = dismiss)
        }
    }
}

/**
 * Interactive 48dp touch-target squircle checkbox matching v1.6.8 [com.assetboard.widget.TodoWidget].
 */
@Composable
private fun SquircleCheckbox(
    progress: Float,
    checked: Boolean,
    alert: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val p = progress.coerceIn(0f, 1f)
    val boxShape = RoundedCornerShape(8.dp)
    val ringColor = when {
        p > 0.5f -> cs.primary
        alert -> cs.error
        else -> cs.outline
    }
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = LocalIndication.current,
                role = Role.Checkbox,
                onClick = onToggle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .pressScale(source, 0.88f)
                .graphicsLayer {
                    val s = 1f + 0.12f * kotlin.math.sin(p * Math.PI).toFloat()
                    scaleX = s
                    scaleY = s
                }
                .clip(boxShape)
                .background(cs.primary.copy(alpha = p))
                .border(1.8.dp, ringColor, boxShape),
            contentAlignment = Alignment.Center,
        ) {
            if (p > 0.05f) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = if (checked) "已完成，点击撤销" else "点击完成",
                    tint = contrastingInkOn(cs.primary).copy(alpha = p),
                    modifier = Modifier.size((15 * p).dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------ notes

/**
 * A note written straight on the sheet with warm brass paper-feel accent, auto-saving via
 * [NoteSession], 260ms delayed focus, tabular word count, and destructive delete confirmation.
 */
@Composable
private fun NotePage(id: String?, dismiss: () -> Unit, writer: SheetWriter = rememberWriter()) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val accent = cs.secondary
    var session by remember { mutableStateOf<NoteSession?>(null) }
    var noteId by remember { mutableStateOf(id) }
    var pinned by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var leaveFailed by remember { mutableStateOf(false) }

    LaunchedEffect(id) {
        val n = id?.let { container.notes.note(it) }
        if (id != null && (n == null || n.deletedAt != null)) {
            toast(context, "这篇笔记已被删除")
            dismiss()
            return@LaunchedEffect
        }
        pinned = n?.pinned == true
        session = NoteSession(container.notes, writer.scope, onCreated = { created -> noteId = created }).also {
            it.open(n)
            launch { it.messages.collect { m -> toast(context, m) } }
        }
    }
    val s = session
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { s?.let { writer.scope.launch { it.saveNow() } } }
    DisposableEffect(s) {
        onDispose { s?.let { writer.scope.launch { it.saveBeforeLeaving(); it.close() } } }
    }
    val savedAt = s?.savedAt?.collectAsState()?.value

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(Motion.soft())
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader(
            title = if (id == null) "新笔记" else "笔记",
            subtitle = savedAt?.let { "已保存 " + Dates.time(it) }
                ?: if (id == null) "写下自动保存 · 第一行为标题" else "改动会自动保存",
            icon = Icons.Outlined.EditNote,
            accent = accent,
            onClose = dismiss,
            trailing = {
                if (noteId != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SheetIconAction(
                            icon = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            description = if (pinned) "取消置顶" else "置顶",
                            accent = accent,
                            active = pinned,
                            onClick = {
                                val target = noteId ?: return@SheetIconAction
                                pinned = !pinned
                                writer.write { container.notes.setPinned(target, pinned) }
                            },
                        )
                        SheetIconAction(
                            icon = Icons.Outlined.DeleteOutline,
                            description = "删除笔记",
                            tint = cs.error,
                            accent = cs.error,
                            onClick = { confirmDelete = true },
                        )
                        SheetIconAction(
                            icon = Icons.AutoMirrored.Outlined.OpenInNew,
                            description = "在 App 里打开",
                            accent = accent,
                            onClick = {
                                val target = noteId ?: return@SheetIconAction
                                writer.scope.launch {
                                    val ok = s?.saveBeforeLeaving() ?: true
                                    withContext(Dispatchers.Main) {
                                        if (ok) {
                                            dismiss()
                                            openApp(context, MainActivity.OPEN_NOTE, target)
                                        } else {
                                            leaveFailed = true
                                            toast(
                                                context,
                                                if (container.gate.frozen.value) "正在恢复数据，请稍后重试或先复制全文"
                                                else "保存失败，请先复制全文再离开",
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            },
        )

        if (s == null) {
            Box(Modifier.fillMaxWidth().height(160.dp))
            return@Column
        }

        val text by s.text.collectAsState()
        val status by s.status.collectAsState()
        val savedAt by s.savedAt.collectAsState()
        var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
        LaunchedEffect(text) {
            if (text != field.text) field = field.copy(text = text, selection = TextRange(text.length))
        }
        LaunchedEffect(savedAt) {
            if (savedAt != null) leaveFailed = false
        }
        val focus = remember { FocusRequester() }
        DelayedFocusEffect(focusRequester = focus, enabled = id == null)

        if (status == NoteSession.Status.UNSAVED || leaveFailed) {
            Surface(
                color = cs.errorContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "无法保存，请先复制全文以免丢失",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("笔记", field.text))
                            Toast.makeText(context, "已复制全文到剪贴板", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("一键复制全文", color = cs.onErrorContainer, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        SheetGroupCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
            Box(Modifier.fillMaxWidth()) {
                if (field.text.isEmpty()) {
                    Text(
                        "第一行是标题，接着写正文…",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 25.sp),
                        color = cs.outline,
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = {
                        field = it
                        s.onInput(it.text)
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = cs.onSurface,
                        fontSize = 16.sp,
                        lineHeight = 25.sp,
                    ),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 176.dp, max = 360.dp)
                        .focusRequester(focus),
                )
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val words = field.text.count { !it.isWhitespace() }
            Text(
                if (words == 0) "实时自动保存" else "$words 字",
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            DoneButton(
                text = "完成",
                accent = accent,
                onClick = {
                    writer.scope.launch {
                        val ok = s.saveBeforeLeaving()
                        withContext(Dispatchers.Main) {
                            if (ok) {
                                dismiss()
                            } else {
                                leaveFailed = true
                                toast(
                                    context,
                                    if (container.gate.frozen.value) "正在恢复数据，请稍后重试或先复制全文"
                                    else "保存失败，内容已保留，请先复制全文或重试",
                                )
                            }
                        }
                    }
                },
            )
        }
    }

    if (confirmDelete && s != null) {
        ConfirmDialog(
            title = "删除这篇笔记？",
            text = "删除后会移入回收站，30 天内可在「设置 → 回收站」中恢复。",
            confirmLabel = "移入回收站",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                writer.write(onDone = dismiss) {
                    s.saveNow()
                    (s.noteId ?: noteId)?.let { container.notes.delete(it) }
                    s.close()
                    toast(writer.context, "笔记已移到回收站")
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

// ------------------------------------------------------------ countdowns

/**
 * Countdown editor with sculptural warm-terracotta preview card matching [com.assetboard.widget.CountdownWidget],
 * explicit "返回列表" navigation when entered from [CountdownListPage], and 260ms delayed focus.
 */
@Composable
private fun CountdownEditPage(
    id: String?,
    onDone: () -> Unit,
    onClose: () -> Unit,
    onBackToList: (() -> Unit)?,
    onDeleted: (Countdown) -> Unit = { onDone() },
    writer: SheetWriter = rememberWriter(),
) {
    val container = LocalContainer.current
    val context = LocalContext.current
    val today = rememberToday()
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = countdownAccent(dark)
    val reducedMotion = rememberReducedMotion()

    var loaded by remember(id) { mutableStateOf(id == null) }
    var title by rememberSaveable(id) { mutableStateOf("") }
    var date by rememberSaveable(id) { mutableStateOf(today.plusDays(30).toString()) }
    var yearly by rememberSaveable(id) { mutableStateOf(false) }
    var lunar by rememberSaveable(id) { mutableStateOf(false) }
    var remindCode by rememberSaveable(id) { mutableIntStateOf(-1) }
    var pinned by rememberSaveable(id) { mutableStateOf(false) }
    var createdAt by remember(id) { mutableStateOf(0L) }
    var picking by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(id) {
        if (id == null) return@LaunchedEffect
        val c = container.countdowns.get(id)
        if (c == null) {
            toast(context, "这个倒数日已被删除")
            onDone()
            return@LaunchedEffect
        }
        title = c.title
        date = c.date
        yearly = c.yearly
        lunar = c.yearly && c.lunar
        remindCode = c.remindDaysBefore ?: -1
        pinned = c.pinned
        createdAt = c.createdAt
        loaded = true
    }

    val effectiveLunar = yearly && lunar
    val remindDaysBefore = remindCode.takeIf { it >= 0 }
    val parsedDate = LocalDate.parse(date)

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(Motion.soft())
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader(
            title = if (id == null) "新倒数日" else "编辑倒数日",
            subtitle = if (onBackToList != null) "修改后返回倒数日列表" else "支持公历/农历纪念日与到期提醒",
            icon = Icons.Outlined.Event,
            accent = accent,
            onClose = onClose,
            trailing = {
                if (onBackToList != null) {
                    val backSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(backSource, 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .clickable(
                                interactionSource = backSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onBackToList,
                            )
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = cs.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            "返回列表",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            },
        )

        if (!loaded) {
            Box(Modifier.fillMaxWidth().height(160.dp))
            return@Column
        }

        val preview = Countdowns.state(
            Countdown(
                id = "preview",
                title = title.ifBlank { "重要的日子" },
                date = date,
                yearly = yearly,
                pinned = pinned,
                createdAt = createdAt,
                updatedAt = 0,
                lunar = effectiveLunar,
                remindDaysBefore = remindDaysBefore,
            ),
            today,
        )
        val lunarPreviewText = remember(parsedDate, effectiveLunar, preview?.target) {
            if (!effectiveLunar) null
            else {
                val (_, lm, ld) = ChineseCalendar.lunarYmdOf(parsedDate)
                val lunarLabel = "农历" + ChineseCalendar.lunarMonthName(lm) + ChineseCalendar.lunarDayName(ld)
                val nextSolar = preview?.target?.let { "${it.year}年${it.monthValue}月${it.dayOfMonth}日" }
                if (nextSolar != null) "每年按$lunarLabel 重复 · 下次公历 $nextSolar" else "每年按$lunarLabel 重复"
            }
        }
        if (preview != null) {
            CountdownSculpturalPreview(preview, today, accent)
        }

        val focus = remember { FocusRequester() }
        DelayedFocusEffect(focusRequester = focus, enabled = id == null)

        SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.replace("\n", "").take(Countdowns.MAX_TITLE) },
                    label = { Text("名称") },
                    placeholder = { Text("生日、纪念日、考试、出发…") },
                    singleLine = true,
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                SelectField(
                    label = if (yearly) "起始纪念日" else "目标日期",
                    value = parsedDate.let {
                        "${it.year}年${it.monthValue}月${it.dayOfMonth}日 " + Countdowns.dateLabel(it, it).substringAfter(' ')
                    },
                    onClick = { picking = true },
                    icon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                    supportingText = lunarPreviewText ?: if (yearly) "每年这一天自动循环倒数，并标记第几年" else null,
                )
            }
        }

        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Toggle(
                label = "每年重复",
                icon = Icons.Outlined.EventRepeat,
                on = yearly,
                onClick = { yearly = !yearly },
                color = accent,
            )
            if (yearly) {
                Toggle(
                    label = "农历每年重复",
                    icon = Icons.Outlined.CalendarMonth,
                    on = lunar,
                    onClick = { lunar = !lunar },
                    color = accent,
                )
            }
            Toggle(
                label = "小组件置顶主卡",
                icon = if (pinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                on = pinned,
                onClick = { pinned = !pinned },
                color = cs.secondary,
            )
        }

        SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        "到期提醒",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Countdowns.REMIND_CHOICES.forEach { choice ->
                        val code = choice ?: -1
                        val selected = remindCode == code
                        val label = when (choice) {
                            null -> "不提醒"
                            0 -> "当天"
                            else -> "提前 $choice 天"
                        }
                        val choiceSource = remember { MutableInteractionSource() }
                        val pillShape = RoundedCornerShape(50)
                        val pillBg by animateColorAsState(
                            targetValue = if (selected) accent else cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f),
                            animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
                            label = "remindChoiceBg",
                        )
                        val pillFg = if (selected) contrastingInkOn(accent) else cs.onSurface
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(pillShape)
                                .clickable(
                                    interactionSource = choiceSource,
                                    indication = LocalIndication.current,
                                    role = Role.RadioButton,
                                ) {
                                    remindCode = code
                                    if (choice != null && Build.VERSION.SDK_INT >= 33 && !ReminderScheduler.hasNotificationPermission(context)) {
                                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .pressScale(choiceSource, 0.95f)
                                    .clip(pillShape)
                                    .background(pillBg)
                                    .border(
                                        width = 0.65.dp,
                                        color = if (selected) accent.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.55f),
                                        shape = pillShape,
                                    )
                                    .padding(horizontal = 13.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                    color = pillFg,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (id != null) {
                val delSource = remember { MutableInteractionSource() }
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .pressScale(delSource, 0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                        .border(0.65.dp, cs.error.copy(alpha = 0.30f), RoundedCornerShape(50))
                        .clickable(
                            interactionSource = delSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { confirmDelete = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = cs.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("删除", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.error)
                }
            }
            Spacer(Modifier.weight(1f))
            DoneButton(
                text = "保存",
                accent = accent,
                enabled = title.isNotBlank(),
                onClick = {
                    writer.write(onDone = onDone) {
                        container.countdowns.save(
                            id = id,
                            title = title,
                            date = parsedDate,
                            yearly = yearly,
                            pinned = pinned,
                            lunar = effectiveLunar,
                            remindDaysBefore = remindDaysBefore,
                        )
                        runCatching { container.reminders.syncCountdowns() }
                    }
                },
            )
        }
    }

    if (picking) {
        DatePickDialog(
            initial = parsedDate,
            maxDate = null,
            onDismiss = { picking = false },
            onPick = { date = it.toString(); picking = false },
        )
    }
    if (confirmDelete && id != null) {
        ConfirmDialog(
            title = "删除「$title」？",
            text = "删除后可立即从底部提示条撤销。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                var deletedRow: Countdown? = null
                writer.write(onDone = {
                    val deleted = deletedRow
                    if (deleted != null) onDeleted(deleted) else onDone()
                }) {
                    deletedRow = container.countdowns.delete(id)
                    runCatching { container.reminders.syncCountdowns() }
                }
            },
            onDismiss = { confirmDelete = false },
        )
    }
}

/**
 * Warm jade / terracotta sculptural preview card sharing the exact visual DNA and progress track
 * of v1.6.8 [com.assetboard.widget.CountdownWidget] (never misusing cold-blue net-worth aurora).
 */
@Composable
private fun CountdownSculpturalPreview(
    s: CountdownState,
    today: LocalDate,
    accent: Color,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val cardShape = RoundedCornerShape(24.dp)
    val washTop = if (dark) Color(0xFF28201C) else Color(0xFFFFFAF4)
    val washBottom = if (dark) Color(0xFF1F1916) else Color(0xFFF9EFE4)
    val ink = if (dark) Color(0xFFF7F1EC) else Color(0xFF201814)
    val muted = if (dark) Color(0xFFBBAE9F) else Color(0xFF6B5B50)
    val rimTop = if (dark) Color(0x36FFFFFF) else Color(0xF0FFFFFF)
    val rimBottom = accent.copy(alpha = if (dark) 0.30f else 0.22f)
    val rawProgress = Countdowns.progress(s, today)
    val progress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "countdownPreviewProgress",
    )
    val tagText = when {
        s.isToday -> "就是今天"
        s.countdown.pinned -> "置顶"
        s.countdown.yearly -> "纪念日"
        s.passed -> "已过"
        else -> "倒数日"
    }
    val tagTone = if (s.passed) muted else accent

    Column(
        Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(Brush.linearGradient(listOf(washTop, washBottom)))
            .drawBehind {
                if (size.width > 0f && size.height > 0f) {
                    val glowCenter = Offset(size.width * 0.88f, size.height * 0.12f)
                    val glowRadius = (size.width * 0.72f).coerceAtLeast(1f)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = if (dark) 0.22f else 0.13f), Color.Transparent),
                            center = glowCenter,
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = glowCenter,
                    )
                }
            }
            .border(0.8.dp, Brush.linearGradient(listOf(rimTop, rimBottom)), cardShape)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                tagText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tagTone,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(tagTone.copy(alpha = if (dark) 0.20f else 0.12f))
                    .padding(horizontal = 9.dp, vertical = 2.5.dp),
            )
            if (s.countdown.pinned && s.countdown.yearly) {
                Text(
                    "每年纪念日",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.secondary.copy(alpha = if (dark) 0.20f else 0.12f))
                        .padding(horizontal = 8.dp, vertical = 2.5.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = tagTone,
            )
        }

        Text(
            s.countdown.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        AnimatedContent(
            targetState = s.days,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(80)) togetherWith fadeOut(tween(80))
                } else {
                    val up = targetState > initialState
                    (
                        slideInVertically(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { h -> if (up) h else -h } +
                            fadeIn(tween(Motion.SHORT))
                        ).togetherWith(
                        slideOutVertically(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { h -> if (up) -h else h } +
                            fadeOut(tween(120)),
                    ).using(SizeTransform(clip = true))
                }
            },
            label = "countdownDays",
        ) { days ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
            ) {
                if (days == 0L) {
                    Text(
                        "就是今天",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                } else {
                    Text(
                        if (days < 0) "已经" else "还有",
                        style = MaterialTheme.typography.labelLarge,
                        color = muted,
                        modifier = Modifier.padding(end = 6.dp, bottom = 9.dp),
                    )
                    Text(
                        abs(days).toString(),
                        style = MaterialTheme.typography.displayMedium.merge(NumberStyle),
                        fontWeight = FontWeight.Bold,
                        color = if (days < 0) muted else ink,
                    )
                    Text(
                        "天",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (days < 0) muted else accent,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                }
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(tagTone.copy(alpha = if (dark) 0.18f else 0.14f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(tagTone),
            )
        }

        Text(
            Countdowns.subtitle(s, today),
            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Every countdown, nearest first: tap one to change it, + for a new one. */
@Composable
private fun CountdownListPage(
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onClose: () -> Unit,
) {
    val container = LocalContainer.current
    val items by remember { container.countdowns.observe() }.collectAsState(null)
    val today = rememberToday()
    val states = items?.let { Countdowns.ordered(it, today) }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = countdownAccent(dark)

    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(Motion.soft())
            .padding(horizontal = 18.dp)
            .padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader(
            title = "倒数日",
            subtitle = states?.let { if (it.isEmpty()) "记下重要的纪念日与目标日" else "共 ${it.size} 个 · 轻点任意条目修改" },
            icon = Icons.Outlined.Event,
            accent = accent,
            onClose = onClose,
            trailing = {
                SheetIconAction(
                    icon = Icons.Outlined.Add,
                    description = "添加倒数日",
                    accent = accent,
                    active = true,
                    onClick = onAdd,
                )
            },
        )

        when {
            states == null -> Box(Modifier.fillMaxWidth().height(120.dp))
            states.isEmpty() -> Box(
                Modifier
                    .fillMaxWidth()
                    .verticalScrollWithIndicator(rememberScrollState()),
            ) {
                SheetGroupCard(contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp)) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val badgeShape = RoundedCornerShape(20.dp)
                        Box(
                            Modifier
                                .size(64.dp)
                                .clip(badgeShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accent.copy(alpha = if (dark) 0.28f else 0.18f),
                                            cs.secondary.copy(alpha = if (dark) 0.14f else 0.08f),
                                        ),
                                    ),
                                )
                                .border(0.75.dp, accent.copy(alpha = if (dark) 0.42f else 0.26f), badgeShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Event,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Text(
                            "还没有倒数日",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "生日、恋爱纪念日、考试与旅行出发日，可放到桌面小组件随时倒数",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        val addSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = onAdd,
                            shape = RoundedCornerShape(50),
                            interactionSource = addSource,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = contrastingInkOn(accent),
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                                .pressScale(addSource, 0.96f),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("新建倒数日", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            else -> {
                val listState = rememberLazyListState()
                LazyColumn(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .scrollIndicator(listState),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(states, key = { _, s -> s.countdown.id }) { i, s ->
                        CountdownListRow(i, s, today, accent) { onOpen(s.countdown.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CountdownListRow(
    index: Int,
    s: CountdownState,
    today: LocalDate,
    accent: Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    val cardBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.65f) else cs.surfaceContainerLowest
    val cardBorder = if (s.countdown.pinned) {
        accent.copy(alpha = if (dark) 0.42f else 0.30f)
    } else {
        cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f)
    }
    val barColor = when {
        s.isToday -> accent
        s.passed -> cs.outline
        s.countdown.pinned -> accent
        else -> cs.secondary
    }

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .appear(index)
            .pressScale(source, 0.98f)
            .clip(shape)
            .background(cardBg)
            .border(0.65.dp, cardBorder, shape)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.5.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(barColor),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    s.countdown.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (s.countdown.pinned) {
                    Text(
                        "置顶",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = if (dark) 0.18f else 0.11f))
                            .padding(horizontal = 7.dp, vertical = 1.5.dp),
                    )
                }
            }
            Text(
                Countdowns.subtitle(s, today),
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        when {
            s.isToday -> Text(
                "今天",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(accent.copy(alpha = if (dark) 0.20f else 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            s.passed -> Text(
                "已 ${-s.days} 天",
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
            else -> Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "${s.days}",
                    style = MaterialTheme.typography.headlineSmall.merge(NumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
                Text(
                    " 天",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
    }
}

// ------------------------------------------------------------ adding widgets from the app

private data class WidgetKind(
    val name: String,
    val text: String,
    val receiver: Class<*>,
    val icon: ImageVector,
    val color: Color,
    val previewRes: Int,
)

/** The four v1.6.8 Bento widgets with real rendered preview art and one-tap launcher pinning. */
@Composable
private fun WidgetGalleryPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val palette = AppTheme.extra
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canPin = remember { manager.isRequestPinAppWidgetSupported }
    val kinds = listOf(
        WidgetKind(
            name = "今天待办",
            text = "双轨任务/细项进度条，圆角勾选框一键完成，点标题原地编辑",
            receiver = TodoWidgetReceiver::class.java,
            icon = Icons.Outlined.CheckCircle,
            color = palette.group(0),
            previewRes = R.drawable.widget_preview_todo,
        ),
        WidgetKind(
            name = "笔记",
            text = "温润纸感置顶与近期笔记卡片，轻点在桌面直接速记保存",
            receiver = NoteWidgetReceiver::class.java,
            icon = Icons.Outlined.EditNote,
            color = palette.group(2),
            previewRes = R.drawable.widget_preview_note,
        ),
        WidgetKind(
            name = "倒数日",
            text = "暖玉赤陶雕塑计数与时间进度，支持生日纪念日每年循环",
            receiver = CountdownWidgetReceiver::class.java,
            icon = Icons.Outlined.Event,
            color = countdownAccent(dark),
            previewRes = R.drawable.widget_preview_countdown,
        ),
        WidgetKind(
            name = "资产看板",
            text = "清透净资产、涨跌走势与分组占比，支持一键盘点与金额隐藏",
            receiver = NetWorthWidgetReceiver::class.java,
            icon = Icons.AutoMirrored.Outlined.TrendingUp,
            color = palette.aurora.accent,
            previewRes = R.drawable.widget_preview_net_worth,
        ),
    )

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScrollWithIndicator(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetHeader(
            title = "桌面小组件",
            subtitle = if (canPin) "点「添加」固定到桌面，放好后可自由拖拽边角调整尺寸" else "长按桌面空白处 → 小组件 → 搜索「日盈」添加",
            icon = Icons.Outlined.Widgets,
            accent = cs.primary,
            onClose = onClose,
        )

        kinds.forEachIndexed { i, k ->
            SheetGroupCard(
                modifier = Modifier.appear(i),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val iconShape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(iconShape)
                            .background(k.color.copy(alpha = if (dark) 0.22f else 0.13f))
                            .border(0.65.dp, k.color.copy(alpha = if (dark) 0.40f else 0.26f), iconShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(k.icon, contentDescription = null, tint = k.color, modifier = Modifier.size(20.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(k.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            k.text,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (canPin) {
                        val pinSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clickable(
                                    interactionSource = pinSource,
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    runCatching {
                                        manager.requestPinAppWidget(ComponentName(context, k.receiver), null, null)
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                Modifier
                                    .pressScale(pinSource, 0.94f)
                                    .clip(RoundedCornerShape(50))
                                    .background(k.color.copy(alpha = if (dark) 0.22f else 0.13f))
                                    .border(0.65.dp, k.color.copy(alpha = 0.36f), RoundedCornerShape(50))
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = k.color, modifier = Modifier.size(15.dp))
                                Text(
                                    "添加",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = k.color,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                val stageShape = RoundedCornerShape(14.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(stageShape)
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    k.color.copy(alpha = if (dark) 0.12f else 0.07f),
                                    cs.onSurface.copy(alpha = if (dark) 0.05f else 0.025f),
                                ),
                            ),
                        )
                        .border(0.5.dp, cs.outlineVariant.copy(alpha = if (dark) 0.36f else 0.45f), stageShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(k.previewRes),
                        contentDescription = "${k.name}桌面小组件预览",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 168.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
}
