package com.assetboard.ui.health

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodEntry
import com.assetboard.data.FoodUnit
import com.assetboard.data.HealthProfile
import com.assetboard.data.Sex
import com.assetboard.domain.AppClock
import com.assetboard.domain.health.Energy
import com.assetboard.domain.health.Health
import com.assetboard.domain.todo.Recurrence
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.PullToCreateBox
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SwipeAction
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.buildMonotoneCubicPath
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSwipeGroup
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Every entry, oldest first, with what the burn needs: the profile and the weigh-ins. */
data class FoodState(val entries: List<FoodEntry>, val profile: HealthProfile?, val records: List<BodyMeasurement>) {
    fun day(date: LocalDate): Energy.Day = Energy.day(date, entries, profile, records)
    val recent: List<FoodEntry> by lazy { Energy.recent(entries, RECENT_MAX) }
}

class FoodViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val repo = container.food
    val state: StateFlow<FoodState?> = combine(repo.entries, container.health.profile, container.health.measurements, ::FoodState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events

    fun save(draft: FoodDraft, onSaved: () -> Unit) = action(onSuccess = onSaved) { repo.save(draft) }

    /** Deleting is one swipe, so it is undone rather than confirmed. */
    fun delete(id: String) = action {
        val gone = repo.delete(id) ?: return@action
        _events.tryEmit(UndoEvent("已删除「${foodName(gone).take(12)}」") { repo.restore(gone) })
    }

    /**
     * Eaten again, from a right swipe or quick button, with an undo. Today's entry counted in
     * portions takes one more portion in place, so its row says how many; a label entry, or one
     * from another day, is recorded again today as an entry of its own.
     */
    fun eatAgain(e: FoodEntry) = action {
        val today = repo.today()
        if (e.date == today.toString() && e.unit !in FoodUnit.labelUnits) {
            val before = repo.oneMore(e.id)
            val now = Energy.servings(Energy.servingHalves(before) + Energy.SERVING_PER)
            _events.tryEmit(UndoEvent("「${foodName(e).take(12)}」再来一份，共 $now 份") { repo.putBack(before) })
            return@action
        }
        val id = repo.save(
            FoodDraft(
                null, today, e.name, e.per, e.amount, e.unit, e.energyCal, e.inKj,
                e.proteinMg, e.fatMg, e.carbMg, e.sodiumMg,
                energyUnrecorded = e.energyUnrecorded,
            ),
        )
        val where = if (e.date == today.toString()) "又记了一份" else "已记到今天"
        _events.tryEmit(UndoEvent("$where「${foodName(e).take(12)}」") { repo.delete(id) })
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    fun saveProfile(sex: Sex, birth: LocalDate, heightMm: Int, targetG: Long?, onSaved: () -> Unit) =
        action(onSuccess = onSaved) { container.health.saveProfile(sex, birth, heightMm, targetG) }
}

fun foodName(e: FoodEntry): String = e.name ?: "未命名"

/**
 * How much and at what rate, the same shape however the energy went in: "500 ml · 每 100 ml
 * 40.9 kcal" from a label, "2 份 · 每份 70 kcal" from a guess, a single portion as "1 份".
 */
fun foodPortion(e: FoodEntry, hide: Boolean = false): String = when {
    e.unit in FoodUnit.labelUnits && e.per != null && e.amount != null -> {
        val amtText = if (hide) MASKED else e.amount.toString()
        val perText = if (hide) MASKED else e.per.toString()
        val kcalText = if (hide) MASKED else Energy.energyInput(e.energyCal, false)
        "$amtText ${e.unit!!.label} · 每 $perText ${e.unit.label} $kcalText kcal"
    }
    Energy.isUnrecordedEnergy(e) -> {
        val halves = Energy.servingHalves(e)
        if (halves == Energy.SERVING_PER) "未记热量 · 点此补充" else "${Energy.servings(halves)} 份 · 未记热量"
    }
    else -> {
        val kcalText = if (hide) MASKED else Energy.energyInput(e.energyCal, false)
        "${Energy.servings(Energy.servingHalves(e))} 份 · 每份 $kcalText kcal"
    }
}

/** "水煮蛋×2", "燕麦奶": an entry in the folded list's summary pills. */
private fun foodShort(e: FoodEntry): String {
    val halves = Energy.servingHalves(e)
    val many = e.unit !in FoodUnit.labelUnits && halves != Energy.SERVING_PER
    return foodName(e) + if (many) "×" + Energy.servings(halves) else ""
}

/**
 * What was eaten on a day, against what that day burned: warm-amber/emerald luminous hero,
 * folded meal pills & expanded inset-grouped rows, macro & sodium breakdown, and 7-day bar chart
 * with smooth continuous resting-rate curve.
 */
@Composable
fun FoodScreen(onBack: () -> Unit, startRecording: Boolean = false, onWeigh: () -> Unit = {}) {
    val container = LocalContainer.current
    val vm: FoodViewModel = viewModel { FoodViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val snackbar = remember { SnackbarHostState() }
    UndoMessages(vm.events, snackbar, vm::undo)
    val today = AppClock.today()
    var selected by rememberSaveable { mutableStateOf(today.toString()) }
    var editing by rememberSaveable { mutableStateOf<String?>(if (startRecording) NEW else null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    val day = LocalDate.parse(selected)
    val pull = rememberPullToCreate(enabled = editing == null && !profileOpen) { editing = NEW }
    val dust = LocalDust.current
    val screenScope = rememberCoroutineScope()
    val dustCell = with(LocalDensity.current) { 3.dp.toPx() }

    GlassScaffold(
        topBar = { FoodArtHeader(onBack = onBack, onPickDate = { picking = true }) },
        snackbarHost = { GlassSnackbarHost(snackbar) },
    ) { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@GlassScaffold
        }
        PullToCreateBox(pull, "下拉记一笔", "松手记一笔", Modifier.fillMaxSize().padding(padding), icon = Icons.Outlined.Restaurant) {
            FoodContent(
                s, day, today,
                onSelect = { selected = it.toString() },
                onRecord = { editing = NEW },
                onOpen = { editing = it.id },
                onDelete = { vm.delete(it.id) },
                onAgain = vm::eatAgain,
                onProfile = { profileOpen = true },
                onWeigh = onWeigh,
            )
        }
    }

    val s = state
    if (s != null) {
        editing?.let { id ->
            val existing = if (id == NEW) null else s.entries.firstOrNull { it.id == id }
            val gone = id != NEW && existing == null
            LaunchedEffect(gone) { if (gone) editing = null }
            if (gone) return@let
            FoodEditSheet(
                existing = existing,
                date = if (day.isAfter(today)) today else day,
                recent = s.recent,
                onDismiss = { editing = null },
                onSave = { draft -> vm.save(draft) { editing = null; selected = draft.date.toString() } },
                onSaveAgain = { draft, reset -> vm.save(draft) { selected = draft.date.toString(); reset() } },
                // Deleted from its sheet, wait one frame after unmounting so the row or pill dissolves cleanly.
                onDelete = { e ->
                    editing = null
                    screenScope.launch {
                        withFrameNanos {}
                        dust?.dissolve(listOf("food:${e.id}"), cell = dustCell)
                        vm.delete(e.id)
                    }
                },
            )
        }
        if (profileOpen) {
            HealthProfileSheet(
                profile = s.profile,
                onDismiss = { profileOpen = false },
                onSave = { sex, birth, height, target -> vm.saveProfile(sex, birth, height, target) { profileOpen = false } },
            )
        }
    }
    if (picking) {
        DatePickDialog(
            initial = day,
            maxDate = today,
            onDismiss = { picking = false },
            onPick = { selected = it.toString(); picking = false },
        )
    }
}

private const val NEW = "new"
private const val RECENT_MAX = 30

/** Editorial art top bar for Diet: glass back action + hand-drawn warm bowl/leaf doodle + serif "饮食" + calendar chip. */
@Composable
private fun FoodArtHeader(onBack: () -> Unit, onPickDate: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val wordBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFFFDF7EC), Color(0xFFE7C78C)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF2B2010), Color(0xFF8A6A33), Color(0xFF256856)))
    }
    val flourishColor = if (dark) Color(0xFFE0C48E) else Color(0xFFA67C35)
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Spacer(Modifier.width(4.dp))
        FoodDoodleIcon(Modifier.size(30.dp))
        Spacer(Modifier.width(7.dp))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                "饮食",
                style = TextStyle(
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    letterSpacing = 1.2.sp,
                    brush = wordBrush,
                ),
                maxLines = 1,
                modifier = Modifier.semantics { heading() },
            )
            Canvas(Modifier.width(40.dp).height(4.dp).offset(y = (-2).dp)) {
                val p = Path().apply {
                    moveTo(1.dp.toPx(), size.height * 0.78f)
                    quadraticTo(size.width * 0.45f, 0f, size.width - 1.dp.toPx(), size.height * 0.52f)
                }
                drawPath(
                    p,
                    color = flourishColor.copy(alpha = 0.56f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        HeaderAction(Icons.Outlined.CalendarMonth, "选择日期", onPickDate)
    }
}

/** Playful hand-drawn editorial doodle: soft warm watercolor glow + sketched bowl with rising leaf + sparkle. */
@Composable
private fun FoodDoodleIcon(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val ink = if (dark) Color(0xFFF6EFE2) else Color(0xFF281F12)
    val amber = if (dark) Color(0xFFE7C78C) else Color(0xFFB5802B)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF277F67)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawCircle(amber.copy(alpha = if (dark) 0.25f else 0.20f), w * 0.34f, Offset(w * 0.46f, h * 0.60f))
        drawCircle(mint.copy(alpha = if (dark) 0.22f else 0.16f), w * 0.22f, Offset(w * 0.66f, h * 0.32f))

        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bowl = Path().apply {
            moveTo(w * 0.16f, h * 0.52f)
            lineTo(w * 0.78f, h * 0.52f)
            cubicTo(w * 0.76f, h * 0.78f, w * 0.62f, h * 0.86f, w * 0.47f, h * 0.86f)
            cubicTo(w * 0.31f, h * 0.86f, w * 0.18f, h * 0.78f, w * 0.16f, h * 0.52f)
        }
        drawPath(bowl, color = ink, style = stroke)
        drawLine(ink, Offset(w * 0.36f, h * 0.89f), Offset(w * 0.58f, h * 0.89f), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)

        val leaf = Path().apply {
            moveTo(w * 0.46f, h * 0.50f)
            quadraticTo(w * 0.46f, h * 0.28f, w * 0.64f, h * 0.24f)
            quadraticTo(w * 0.62f, h * 0.44f, w * 0.46f, h * 0.50f)
        }
        drawPath(leaf, color = mint, style = stroke)

        val sx = w * 0.82f
        val sy = h * 0.24f
        val sr = w * 0.10f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(star, color = amber)
        drawCircle(ink.copy(alpha = 0.72f), 1.25.dp.toPx(), Offset(w * 0.24f, h * 0.30f))
    }
}

@Composable
private fun FoodContent(
    s: FoodState,
    date: LocalDate,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onRecord: () -> Unit,
    onOpen: (FoodEntry) -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onAgain: (FoodEntry) -> Unit,
    onProfile: () -> Unit,
    onWeigh: () -> Unit,
) {
    val latestState by rememberUpdatedState(s)
    val barState = rememberLazyListState()
    val reducedMotion = rememberReducedMotion()
    LazyColumn(
        Modifier.fillMaxSize().scrollIndicator(barState),
        state = barState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "daySection") {
            AnimatedContent(
                targetState = date,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(60)) togetherWith fadeOut(tween(60))
                    } else {
                        val forward = targetState.isAfter(initialState)
                        (
                            slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w ->
                                if (forward) w / 6 else -w / 6
                            } + fadeIn(tween(Motion.SHORT))
                            ).togetherWith(
                            slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.Emphasized)) { w ->
                                if (forward) -w / 6 else w / 6
                            } + fadeOut(tween(120)),
                        ).using(SizeTransform(clip = false))
                    }
                },
                label = "foodDateSwitch",
            ) { targetDate ->
                val activeState = latestState
                val day = remember(activeState, targetDate) { activeState.day(targetDate) }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.appear(0)) { DayHero(activeState, day, today, onSelect, onRecord, onProfile, onWeigh) }
                    Box(Modifier.appear(1)) { EntriesCard(day, today, onOpen, onDelete, onAgain) }
                    AnimatedVisibility(
                        visible = day.totals.hasNutrients,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        NutrientsCard(day)
                    }
                }
            }
        }
        item(key = "weekCard") { Box(Modifier.appear(2)) { WeekCard(s, today, date, onSelect) } }
        item(key = "disclaimer") {
            Text(
                "基础代谢按 Mifflin-St Jeor 公式估算。优先采用当天或之前最近的体重，更早的日期采用首次称重。图中比较已记摄入与基础代谢，全天消耗还受活动等因素影响。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/** Compact label for the date pill: "今天 · 10-25", "昨天 · 10-24", or "10-21 周二". */
private fun datePillLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "今天 · ${d.monthValue}-${d.dayOfMonth}"
    today.minusDays(1) -> "昨天 · ${d.monthValue}-${d.dayOfMonth}"
    else -> "${d.monthValue}-${d.dayOfMonth} ${Recurrence.weekName(d.dayOfWeek)}"
}

/**
 * Dedicated warm-amber & emerald clear luminous day hero surface (reserving `auroraSurface` strictly
 * for net-worth assets): 48dp date stepper + capsule "记一笔" CTA, bold tabular kcal readout,
 * deficit/surplus status capsule, bounded resting-rate bar, and frosted BMR/weight sub-panes.
 */
@Composable
private fun DayHero(
    s: FoodState,
    day: Energy.Day,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onRecord: () -> Unit,
    onProfile: () -> Unit,
    onWeigh: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val amber = cs.secondary
    val mint = cs.primary
    val shape = MaterialTheme.shapes.extraLarge
    val style = glass
    val rimTop = if (dark) Color(0x42FFFFFF) else Color(0xF5FFFFFF)
    val rimBottom = amber.copy(alpha = if (dark) 0.30f else 0.22f)

    Box(
        Modifier
            .fillMaxWidth()
            .glass(shape, style, elevation = 6.dp)
            .clip(shape)
            .drawBehind {
                val topGlow = Offset(size.width * 0.88f, size.height * 0.12f)
                val topRadius = size.width.coerceAtLeast(1f) * 0.82f
                drawCircle(
                    Brush.radialGradient(
                        listOf(amber.copy(alpha = if (dark) 0.24f else 0.14f), Color.Transparent),
                        topGlow,
                        topRadius,
                    ),
                    topRadius,
                    topGlow,
                )
                val lowGlow = Offset(size.width * 0.12f, size.height * 0.94f)
                val lowRadius = size.width.coerceAtLeast(1f) * 0.68f
                drawCircle(
                    Brush.radialGradient(
                        listOf(mint.copy(alpha = if (dark) 0.16f else 0.09f), Color.Transparent),
                        lowGlow,
                        lowRadius,
                    ),
                    lowRadius,
                    lowGlow,
                )
            }
            .border(0.85.dp, Brush.linearGradient(listOf(rimTop, rimBottom)), shape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        DayHeroContent(s, day, today, onSelect, onRecord, onProfile, onWeigh)
    }
}

@Composable
private fun DayHeroContent(
    s: FoodState,
    day: Energy.Day,
    today: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onRecord: () -> Unit,
    onProfile: () -> Unit,
    onWeigh: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val hairline = if (dark) Color(0x1FFFFFFF) else cs.onSurface.copy(alpha = 0.08f)
    val paneFill = if (dark) Color(0x18FFFFFF) else Color(0x85FFFFFF)
    val paneRim = if (dark) Color(0x2EFFFFFF) else cs.secondary.copy(alpha = 0.22f)
    val intake = if (hidden) day.intakeCal else animatedCents(day.intakeCal)
    val isToday = day.date == today
    val canNext = day.date.isBefore(today)
    val burn = day.burn

    Column {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Prev/next day stepper with >=48dp touch targets around 32dp visual chips.
            Row(
                Modifier
                    .weight(1f, fill = false)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(paneFill)
                    .border(0.65.dp, paneRim, RoundedCornerShape(50)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val prevSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = prevSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { onSelect(day.date.minusDays(1)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .pressScale(prevSource, 0.90f)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            "前一天",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Text(
                    datePillLabel(day.date, today),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val nextSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(
                            enabled = canNext,
                            interactionSource = nextSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) { onSelect(day.date.plusDays(1)) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(32.dp)
                            .pressScale(nextSource, 0.90f)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            "后一天",
                            tint = if (canNext) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.28f),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
            PrimaryActionButton(
                Icons.Outlined.Restaurant,
                "记一笔",
                onRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.secondary,
                    contentColor = cs.onSecondary,
                ),
            )
        }
        Spacer(Modifier.height(8.dp))
        val unrecordedOnly = day.entries.isNotEmpty() && !day.hasRecordedEnergy
        if (unrecordedOnly) {
            Text(
                "未记热量",
                color = cs.onSurface,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    amount(Energy.kcal(intake)),
                    color = cs.onSurface,
                    style = MaterialTheme.typography.displayMedium.merge(NumberStyle),
                    autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    "kcal",
                    color = cs.secondary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 5.dp),
                )
            }
        }
        FlowRow(
            Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            val deficit = day.deficitCal
            val (statusText, statusDot) = when {
                day.entries.isEmpty() -> (if (isToday) "今日暂无记录" else "当日暂无记录") to cs.onSurfaceVariant
                unrecordedOnly -> (if (isToday) "今日已记 ${day.entries.size} 笔 · 热量待补" else "当日已记 ${day.entries.size} 笔 · 热量待补") to cs.secondary
                deficit == null -> (if (isToday) "今日已记 ${day.entries.size} 笔" else "当日已记 ${day.entries.size} 笔") to cs.secondary
                deficit >= 0 -> ("缺口 ${amount(Energy.kcal(deficit))} kcal" + if (isToday) " · 截至现在" else "") to cs.primary
                else -> ("超出 ${amount(Energy.kcal(-deficit))} kcal" + if (isToday) " · 截至现在" else "") to cs.secondary
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(paneFill)
                    .border(0.65.dp, paneRim, RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Dot(if (hidden) cs.onSurfaceVariant else statusDot, 6.dp)
                Text(statusText, color = cs.onSurface, style = MaterialTheme.typography.labelMedium.merge(NumberStyle), maxLines = 1)
            }
            if (day.partialEnergy) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(paneFill)
                        .border(0.65.dp, paneRim, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Dot(cs.secondary, 6.dp)
                    Text(
                        "已记热量 · 另有 ${day.unrecordedEnergyCount} 笔待补",
                        color = cs.onSurface,
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        maxLines = 1,
                    )
                }
            }
            if (!isToday) {
                val todaySource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(
                            interactionSource = todaySource,
                            indication = null,
                            role = Role.Button,
                        ) { onSelect(today) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "回到今天",
                        color = cs.secondary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .pressScale(todaySource, 0.94f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.secondary.copy(alpha = if (dark) 0.22f else 0.13f))
                            .border(0.6.dp, cs.secondary.copy(alpha = 0.30f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(0.65.dp).background(hairline))
        Spacer(Modifier.height(12.dp))
        if (burn != null) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "已记摄入占基础代谢",
                    color = cs.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f).padding(bottom = 2.dp),
                )
                Text(
                    when {
                        unrecordedOnly -> "—"
                        hidden -> MASKED
                        else -> day.percentOfResting?.let { "$it%" } ?: "—"
                    },
                    color = cs.onSurface,
                    style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(6.dp))
            IntakeBar(if (hidden || unrecordedOnly) 0L else day.intakeCal, burn.restingCal, hideFill = hidden)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FrostedStatPane(
                    label = "基础代谢",
                    value = "${amount(Energy.kcal(burn.restingCal))} kcal",
                    paneFill = paneFill,
                    paneRim = paneRim,
                    modifier = Modifier.weight(1f),
                )
                FrostedStatPane(
                    label = "采用体重 · ${dayLabel(burn.weight.date, today)}",
                    value = "${amount(Health.kg(burn.weight.weightG))} kg",
                    paneFill = paneFill,
                    paneRim = paneRim,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            val (text, action) = when {
                s.profile == null -> "填写健康档案后估算基础代谢" to onProfile
                s.records.isEmpty() -> "称一次体重后估算基础代谢" to onWeigh
                else -> "18 岁以下不估算基础代谢" to null
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(paneFill)
                    .border(0.65.dp, paneRim, RoundedCornerShape(14.dp))
                    .then(if (action != null) Modifier.clickable(onClick = action) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text,
                    color = if (action != null) cs.onSurface else cs.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                if (action != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FrostedStatPane(
    label: String,
    value: String,
    paneFill: Color,
    paneRim: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(paneFill)
            .border(0.65.dp, paneRim, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            label,
            color = cs.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            value,
            color = cs.onSurface,
            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/**
 * Intake against the day's resting rate on one bounded track, respecting [rememberReducedMotion].
 */
@Composable
private fun IntakeBar(intakeCal: Long, burnCal: Long, hideFill: Boolean = false) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val top = maxOf(intakeCal, burnCal).coerceAtLeast(1).toFloat()
    val fill = if (hideFill) 0f else intakeCal / top
    val mark = if (hideFill) 1f else burnCal / top
    val over = intakeCal > burnCal
    val shown = remember { Animatable(if (reducedMotion) fill else 0f) }
    LaunchedEffect(fill, reducedMotion) {
        if (reducedMotion) shown.snapTo(fill)
        else shown.animateTo(fill, tween(Motion.LONG, easing = Motion.Emphasized))
    }
    val fillStart = if (over) cs.secondary.copy(alpha = 0.72f) else cs.primary.copy(alpha = 0.72f)
    val fillEnd = if (over) cs.secondary else cs.primary
    Box(
        Modifier.fillMaxWidth().height(12.dp).drawBehind {
            val trackH = 7.dp.toPx()
            val topY = (size.height - trackH) / 2f
            val r = CornerRadius(trackH / 2f)
            drawRoundRect(
                cs.onSurface.copy(alpha = 0.12f),
                topLeft = Offset(0f, topY),
                size = Size(size.width, trackH),
                cornerRadius = r,
            )
            val w = size.width * shown.value
            if (w > 0f) {
                drawRoundRect(
                    Brush.horizontalGradient(listOf(fillStart, fillEnd), endX = w.coerceAtLeast(trackH)),
                    topLeft = Offset(0f, topY),
                    size = Size(w.coerceAtLeast(trackH).coerceAtMost(size.width), trackH),
                    cornerRadius = r,
                )
            }
            if (mark < 1f) {
                val x = (size.width * mark).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
                drawLine(
                    cs.onSurface.copy(alpha = 0.85f),
                    Offset(x, 1.dp.toPx()),
                    Offset(x, size.height - 1.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        },
    )
}

private val EntryActionShape = RoundedCornerShape(14.dp)

@Composable
private fun EntriesCard(
    day: Energy.Day,
    today: LocalDate,
    onOpen: (FoodEntry) -> Unit,
    onDelete: (FoodEntry) -> Unit,
    onAgain: (FoodEntry) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val swipe = rememberSwipeGroup()
    val again = if (day.date == today) "再来一份" else "记到今天"
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "entriesFold",
    )
    val any = day.entries.isNotEmpty()
    SectionCard(contentPadding = PaddingValues(0.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .then(if (any) Modifier.clickable(onClickLabel = if (open) "收起" else "展开") { open = !open } else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("吃了什么", style = MaterialTheme.typography.titleMedium)
            if (any) {
                Spacer(Modifier.width(8.dp))
                Text(
                    "${day.entries.size} 笔",
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.secondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(cs.secondary.copy(alpha = if (dark) 0.18f else 0.11f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (any) {
                Text(
                    if (day.hasRecordedEnergy) "${amount(Energy.kcal(day.intakeCal))} kcal" else "未记热量",
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.ExpandMore, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(22.dp).rotate(turn))
            }
        }
        if (!any) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("这一天还没有记录", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                Text(
                    "点上方「记一笔」或往下拉，记下吃了什么即可，热量随时可补",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.outline,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            return@SectionCard
        }
        if (!open) {
            val previewItems = day.entries.take(6)
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                previewItems.forEach { e ->
                    key(e.id) {
                        Text(
                            foodShort(e),
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .dissolvable("food:${e.id}")
                                .clip(RoundedCornerShape(50))
                                .background(cs.secondary.copy(alpha = if (dark) 0.14f else 0.08f))
                                .border(0.5.dp, cs.secondary.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                if (day.entries.size > previewItems.size) {
                    Text(
                        "+${day.entries.size - previewItems.size}",
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = cs.secondary,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.secondary.copy(alpha = if (dark) 0.18f else 0.12f))
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = open,
            enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
            exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
        ) {
            Column(Modifier.padding(bottom = 6.dp)) {
                Text(
                    "右滑$again · 左滑删除 · 点一下修改",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.outline,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp),
                )
                day.entries.forEachIndexed { idx, e ->
                    key(e.id) {
                        if (idx > 0) RowDivider(startIndent = 64.dp)
                        SwipeActionsBox(
                            key = "food:${e.id}",
                            group = swipe,
                            shape = EntryActionShape,
                            onDelete = { onDelete(e) },
                            actions = listOf(SwipeAction(again, Icons.Outlined.ContentCopy, cs.secondary) { onAgain(e) }),
                        ) {
                            EntryRow(e, onClick = { onOpen(e) }, onAgain = { onAgain(e) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(e: FoodEntry, onClick: () -> Unit, onAgain: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val againSource = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            cs.secondary.copy(alpha = if (dark) 0.30f else 0.22f),
                            cs.secondary.copy(alpha = if (dark) 0.14f else 0.09f),
                        ),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(e.name?.take(1) ?: "食", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.secondary)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                foodName(e),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 20.sp),
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                foodPortion(e, hide = hidden),
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        val cal = Energy.energyOf(e)
        if (!Energy.isUnrecordedEnergy(e)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    amount(Energy.kcal(cal)),
                    style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    " kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 1.dp),
                )
            }
        } else {
            Text(
                "未记热量",
                style = MaterialTheme.typography.labelMedium,
                color = cs.outline,
            )
        }
        Spacer(Modifier.width(2.dp))
        // Dedicated >=48dp touch area around "再来" capsule so quick taps never misclick into edit.
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .width(56.dp)
                .clip(RoundedCornerShape(50))
                .clickable(
                    interactionSource = againSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onAgain,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "再来",
                style = MaterialTheme.typography.labelSmall,
                color = cs.secondary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .pressScale(againSource, 0.92f)
                    .clip(RoundedCornerShape(50))
                    .background(cs.secondary.copy(alpha = if (dark) 0.20f else 0.12f))
                    .border(0.6.dp, cs.secondary.copy(alpha = 0.28f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
private fun NutrientsCard(day: Energy.Day) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val t = day.totals
    val parts = listOf(
        Triple("蛋白质", t.proteinMg, t.proteinMg * 4) to cs.primary,
        Triple("脂肪", t.fatMg, t.fatMg * 9) to cs.secondary,
        Triple("碳水", t.carbMg, t.carbMg * 4) to cs.tertiary,
    )
    val hasMacros = t.proteinMg > 0 || t.fatMg > 0 || t.carbMg > 0
    val macroEnergy = parts.sumOf { it.first.third }.coerceAtLeast(1)
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(Motion.LONG, easing = Motion.Emphasized))
    }
    SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("营养素", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (hasMacros) {
                Text("摄入量与供能占比", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
        if (hasMacros) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(reveal.value.coerceAtLeast(0.01f)).height(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val barParts = if (hidden) parts else parts.filter { it.first.third > 0 }
                barParts.forEach { (p, color) ->
                    Box(Modifier.weight(if (hidden) 1f else p.third.toFloat()).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEach { (p, color) ->
                    val share = if (hidden) MASKED else "${(p.third * 100 + macroEnergy / 2) / macroEnergy}%"
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(color.copy(alpha = if (dark) 0.14f else 0.08f))
                            .border(0.65.dp, color.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Dot(color, 6.dp)
                            Text(
                                p.first,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "${amount(Energy.grams(p.second))} g",
                            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 16.sp),
                        )
                        Text(share, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = color, maxLines = 1)
                    }
                }
            }
        }
        if (t.sodiumMg > 0) {
            val sodiumLimitMg = 2_000f
            val ratio = if (hidden) 0f else (t.sodiumMg / sodiumLimitMg).coerceIn(0f, 1f)
            val sodiumTone = if (!hidden && t.sodiumMg > 2_000L) cs.error else cs.tertiary
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = if (hasMacros) 10.dp else 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("钠", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${amount(Energy.milligrams(t.sodiumMg))} mg",
                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                        color = sodiumTone,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text("日参考 2,000 mg", style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = cs.onSurfaceVariant)
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(sodiumTone.copy(alpha = 0.14f))) {
                    if (!hidden) {
                        Box(Modifier.fillMaxWidth(ratio * reveal.value).fillMaxHeight().clip(RoundedCornerShape(50)).background(sodiumTone))
                    }
                }
            }
        }
        if (t.partial) {
            Text(
                "有几笔没填全营养素，这里只算填了的",
                style = MaterialTheme.typography.labelSmall,
                color = cs.outline,
                modifier = Modifier.padding(start = 2.dp, top = 8.dp),
            )
        }
    }
}

/**
 * Seven days around the selected day in one unified Canvas: >=11sp bar-top labels, >=48dp week
 * navigation and day selector touch targets, and smooth monotone resting-rate curve.
 */
@Composable
private fun WeekCard(s: FoodState, today: LocalDate, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val end = today.minusWeeks((today.toEpochDay() - selected.toEpochDay()).coerceAtLeast(0) / 7)
    val canNextWeek = end.isBefore(today)
    val days = remember(s, end) { (6 downTo 0).map { s.day(end.minusDays(it.toLong())) } }
    val average = remember(s, end, today) {
        val current = end == today
        Energy.averageDeficit(if (current) today else end.plusDays(1), if (current) 6 else 7, s.entries, s.profile, s.records)
    }
    val top = days.maxOf { maxOf(if (it.hasRecordedEnergy) it.intakeCal else 0L, it.burn?.restingCal ?: 0L) }.coerceAtLeast(1L)
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) reveal.snapTo(1f)
        else reveal.animateTo(1f, tween(Motion.LONG, easing = Motion.Emphasized))
    }
    val bar = cs.secondary
    val level = cs.onSurfaceVariant

    SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (end == today) "近 7 天" else "${dayLabel(days.first().date.toString(), today)}至${dayLabel(end.toString(), today)}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        average == null -> "这段时间还没有可比较的完整日记录"
                        average.first >= 0 -> "${average.second} 个已结束记录日，日均缺口 ${amount(Energy.kcal(average.first))} kcal"
                        else -> "${average.second} 个已结束记录日，日均超出 ${amount(Energy.kcal(-average.first))} kcal"
                    },
                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSelect(selected.minusDays(7)) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "上一周", tint = cs.onSurfaceVariant, modifier = Modifier.size(21.dp))
                }
                IconButton(
                    onClick = { onSelect(minOf(selected.plusDays(7), today)) },
                    enabled = canNextWeek,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        "下一周",
                        tint = if (canNextWeek) cs.onSurfaceVariant else cs.onSurfaceVariant.copy(alpha = 0.28f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        // Kcal figures above the unified bar canvas (strictly >= 11.sp).
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                val on = d.date == selected
                Box(
                    Modifier
                        .weight(1f)
                        .clickable { onSelect(d.date) }
                        .padding(bottom = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            d.entries.isEmpty() -> " "
                            !d.hasRecordedEnergy -> "—"
                            else -> amount(Energy.kcal(d.intakeCal))
                        },
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle).copy(
                            fontSize = 11.sp,
                            letterSpacing = (-0.25).sp,
                        ),
                        color = if (on) cs.onSurface else cs.onSurfaceVariant,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(88.dp)
                .pointerInput(days) {
                    detectTapGestures { offset ->
                        val idx = (offset.x / (size.width / 7f)).toInt().coerceIn(0, 6)
                        onSelect(days[idx].date)
                    }
                },
        ) {
            val colW = size.width / 7f
            val topPad = 6.dp.toPx()
            val botPad = 4.dp.toPx()
            val chartH = (size.height - topPad - botPad).coerceAtLeast(1f)
            val barW = minOf(18.dp.toPx(), colW * 0.46f)
            val baseLineY = size.height - botPad

            val selectedIndex = days.indexOfFirst { it.date == selected }
            if (selectedIndex >= 0) {
                drawRoundRect(
                    color = bar.copy(alpha = if (dark) 0.16f else 0.09f),
                    topLeft = Offset(colW * selectedIndex + 3.dp.toPx(), 0f),
                    size = Size((colW - 6.dp.toPx()).coerceAtLeast(1f), size.height),
                    cornerRadius = CornerRadius(10.dp.toPx()),
                )
            }

            days.forEachIndexed { i, d ->
                val cx = colW * i + colW / 2f
                val on = d.date == selected
                when {
                    d.entries.isEmpty() -> {
                        drawCircle(level.copy(alpha = 0.28f), 2.5.dp.toPx(), Offset(cx, baseLineY - 2.5.dp.toPx()))
                    }
                    !d.hasRecordedEnergy -> {
                        val r = 4.dp.toPx()
                        drawCircle(
                            color = if (on) bar else bar.copy(alpha = 0.56f),
                            radius = r,
                            center = Offset(cx, baseLineY - r - 1.dp.toPx()),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.5.dp.toPx(), 2.dp.toPx())),
                            ),
                        )
                    }
                    else -> {
                        val barH = if (hidden) {
                            (chartH * 0.48f * reveal.value).coerceAtLeast(5.dp.toPx())
                        } else {
                            (chartH * d.intakeCal / top * reveal.value).coerceAtLeast(5.dp.toPx())
                        }
                        val left = cx - barW / 2f
                        val topY = baseLineY - barH
                        val topColor = if (on) bar else bar.copy(alpha = 0.56f)
                        val bottomColor = if (on) bar.copy(alpha = 0.72f) else bar.copy(alpha = 0.30f)
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(topColor, bottomColor), startY = topY, endY = baseLineY),
                            topLeft = Offset(left, topY),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barW / 2f),
                        )
                        if (on) {
                            drawCircle(Color(0xD9FFFFFF), 2.dp.toPx(), Offset(cx, topY + minOf(barW / 2f, barH / 2f)))
                        }
                    }
                }
            }

            // Smooth monotone cubic dashed resting-rate curve across all 7 days (hidden when amounts are masked).
            if (!hidden) {
                val canvasWidth = size.width
                val burnCoords = buildList {
                    days.forEachIndexed { i, d ->
                        val b = d.burn ?: return@forEachIndexed
                        val y = baseLineY - chartH * b.restingCal / top
                        val x = when (i) {
                            0 -> 2.dp.toPx()
                            days.lastIndex -> canvasWidth - 2.dp.toPx()
                            else -> colW * i + colW / 2f
                        }
                        add(Offset(x, y))
                    }
                }
                if (burnCoords.isNotEmpty()) {
                    val burnPath = buildMonotoneCubicPath(burnCoords)
                    drawPath(
                        path = burnPath,
                        color = level.copy(alpha = 0.78f),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                        ),
                    )
                }
            }
        }
        // Day-of-week pills below the canvas (>=48dp touch height, >=11sp font size).
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            days.forEach { d ->
                val on = d.date == selected
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(d.date) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (on) bar.copy(alpha = if (dark) 0.22f else 0.14f) else Color.Transparent)
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (d.date == today) "今天" else Recurrence.weekName(d.date.dayOfWeek).removePrefix("周"),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = if (on) bar else cs.onSurfaceVariant,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 10.dp, height = 10.dp).clip(RoundedCornerShape(50)).background(bar))
                Spacer(Modifier.width(5.dp))
                Text("摄入", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.width(18.dp).height(8.dp)) {
                    drawLine(
                        level.copy(alpha = 0.78f),
                        Offset(0f, size.height / 2),
                        Offset(size.width, size.height / 2),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                    )
                }
                Spacer(Modifier.width(5.dp))
                Text("基础代谢", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}
