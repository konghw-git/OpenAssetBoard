package com.assetboard.ui.health

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
import com.assetboard.data.HealthProfile
import com.assetboard.data.MeasurementDraft
import com.assetboard.data.Sex
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.domain.health.Energy
import com.assetboard.domain.health.Health
import com.assetboard.domain.health.HealthTrend
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.PullToCreateBox
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SwapText
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.SwipeGroup
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSwipeGroup
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The profile and every record, oldest first. */
data class HealthState(val profile: HealthProfile?, val records: List<BodyMeasurement>) {
    val latest: BodyMeasurement? get() = records.lastOrNull()
    val previous: BodyMeasurement? get() = records.getOrNull(records.size - 2)
}

class HealthViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val repo = container.health
    val state: StateFlow<HealthState?> = combine(repo.profile, repo.measurements, ::HealthState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<UndoEvent> = _events

    fun save(draft: MeasurementDraft, overwrite: Boolean, onSaved: () -> Unit) = action(onSuccess = onSaved) { repo.save(draft, overwrite) }

    fun delete(id: String, onDone: () -> Unit = {}) = action(onSuccess = onDone) { repo.delete(id) }

    fun deleteWithUndo(m: BodyMeasurement) = action {
        repo.delete(m.id)
        _events.tryEmit(UndoEvent("已删除 ${dayLabel(m.date)} 的记录") { repo.restore(m) })
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    fun saveProfile(sex: Sex, birth: LocalDate, heightMm: Int, targetG: Long?, onSaved: () -> Unit) =
        action(onSuccess = onSaved) { repo.saveProfile(sex, birth, heightMm, targetG) }
}

/** The day's derived figures, each null when its inputs are missing. */
class Reading(val m: BodyMeasurement, profile: HealthProfile?) {
    val bmi: Double? = profile?.let { Health.bmi(m.weightG, it.heightMm) }
    val bmiGrade: Health.Grade? = bmi?.let(Health::bmiGrade)
    val age: Int? = profile?.let { Health.ageOn(LocalDate.parse(it.birthDate), LocalDate.parse(m.date)) }
    val fatGrade: Health.FatGrade? = if (profile != null && m.bodyFatBp != null && age != null) Health.fatGrade(m.bodyFatBp, profile.sex, age) else null
    val fatMass: Long? = Health.fatMassG(m.weightG, m.bodyFatBp)
    val leanMass: Long? = Health.leanMassG(m.weightG, m.bodyFatBp)
    val bodyType: Health.BodyType? = Health.bodyType(bmi, m.bodyFatBp)
}

@Composable
fun gradeColor(g: Health.Grade): Color = when (g) {
    Health.Grade.LOW -> MaterialTheme.colorScheme.tertiary
    Health.Grade.STANDARD -> MaterialTheme.colorScheme.primary
    Health.Grade.HIGH -> MaterialTheme.colorScheme.secondary
    Health.Grade.OBESE -> MaterialTheme.colorScheme.error
}

@Composable
fun fatGradeColor(g: Health.FatGrade): Color = when (g) {
    Health.FatGrade.LOW -> MaterialTheme.colorScheme.tertiary
    Health.FatGrade.STANDARD -> MaterialTheme.colorScheme.primary
    Health.FatGrade.HIGH -> MaterialTheme.colorScheme.secondary
}

fun dayLabel(date: String, today: LocalDate = AppClock.today()): String {
    val d = LocalDate.parse(date)
    return when (ChronoUnit.DAYS.between(d, today)) {
        0L -> "今天"
        1L -> "昨天"
        else -> if (d.year == today.year) "${d.monthValue}月${d.dayOfMonth}日" else "${d.year}年${d.monthValue}月${d.dayOfMonth}日"
    }
}

/**
 * Health dashboard: ocean-blue luminous hero card, smooth monotone-Bezier trend curve, derived
 * body figures, target progress, 9-cell body-type matrix, and virtualized records drawer.
 */
@Composable
fun HealthScreen(onBack: () -> Unit, startRecording: Boolean = false) {
    val container = LocalContainer.current
    val vm: HealthViewModel = viewModel { HealthViewModel(container) }
    val state by vm.state.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val snackbar = remember { SnackbarHostState() }
    UndoMessages(vm.events, snackbar, vm::undo)
    var editing by rememberSaveable { mutableStateOf<String?>(if (startRecording) NEW else null) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var askedProfile by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<BodyMeasurement?>(null) }
    val pull = rememberPullToCreate(enabled = editing == null && !profileOpen) { editing = NEW }

    // The first visit without a profile asks for it once; cancelling leaves a weight-only page.
    LaunchedEffect(state) {
        val s = state ?: return@LaunchedEffect
        if (s.profile == null && !askedProfile && editing == null) {
            askedProfile = true
            profileOpen = true
        }
    }

    GlassScaffold(
        topBar = { HealthArtHeader(onBack = onBack, onProfile = { profileOpen = true }) },
        snackbarHost = { GlassSnackbarHost(snackbar) },
    ) { padding ->
        val s = state
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@GlassScaffold
        }
        PullToCreateBox(pull, "下拉称重", "松手称重", Modifier.fillMaxSize().padding(padding), icon = Icons.Outlined.MonitorWeight) {
            HealthContent(
                s,
                onRecord = { editing = NEW },
                onOpen = { editing = it.id },
                onDelete = { deleting = it },
                onSwipeDelete = vm::deleteWithUndo,
                onProfile = { profileOpen = true },
            )
        }
    }

    val s = state
    if (s != null) {
        editing?.let { id ->
            HealthEditSheet(
                existing = if (id == NEW) null else s.records.firstOrNull { it.id == id },
                records = s.records,
                profile = s.profile,
                onDismiss = { editing = null },
                onSave = { draft, overwrite -> vm.save(draft, overwrite) { editing = null } },
                onDelete = { m -> editing = null; deleting = m },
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
    deleting?.let { m ->
        val dust = LocalDust.current
        val scope = rememberCoroutineScope()
        val cell = with(LocalDensity.current) { 3.dp.toPx() }
        ConfirmDialog(
            title = "删除${dayLabel(m.date)}的记录？",
            text = "${amount(Health.kg(m.weightG))} kg" + (m.bodyFatBp?.let { " · 体脂 ${amount(Health.percent(it))}%" } ?: "") + "。删除后这一天就是空的，不会补点。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                deleting = null
                scope.launch {
                    dust?.dissolve(listOf(recordKey(m.id)), cell = cell)
                    vm.delete(m.id)
                }
            },
            onDismiss = { deleting = null },
        )
    }
}

private const val NEW = "new"
private const val INITIAL_RECORDS_PREVIEW = 15

/** Editorial art top bar for Health: glass back action + hand-drawn ocean-blue doodle + serif "健康" + profile chip. */
@Composable
private fun HealthArtHeader(onBack: () -> Unit, onProfile: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val wordBrush = if (dark) {
        Brush.linearGradient(listOf(Color(0xFFF0F6FC), Color(0xFFA7C6F0)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF12233B), Color(0xFF395D91), Color(0xFF1F6658)))
    }
    val flourishColor = if (dark) Color(0xFF9AC0F2) else Color(0xFF476999)
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回", onBack)
        Spacer(Modifier.width(4.dp))
        HealthDoodleIcon(Modifier.size(30.dp))
        Spacer(Modifier.width(7.dp))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                "健康",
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
                    moveTo(1.dp.toPx(), size.height * 0.72f)
                    quadraticTo(size.width * 0.35f, 0f, size.width * 0.65f, size.height * 0.55f)
                    quadraticTo(size.width * 0.85f, size.height, size.width - 1.dp.toPx(), size.height * 0.35f)
                }
                drawPath(
                    p,
                    color = flourishColor.copy(alpha = 0.56f),
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        HeaderAction(Icons.Outlined.ManageAccounts, "健康档案", onProfile)
    }
}

/** Playful hand-drawn editorial doodle: soft ocean watercolor glow + sketched vital wave badge + sparkle. */
@Composable
private fun HealthDoodleIcon(modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val ink = if (dark) Color(0xFFEAF3FA) else Color(0xFF152538)
    val ocean = if (dark) Color(0xFF9AC0F2) else Color(0xFF3F68A0)
    val mint = if (dark) Color(0xFF7ADDC0) else Color(0xFF28856E)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawCircle(ocean.copy(alpha = if (dark) 0.26f else 0.19f), w * 0.34f, Offset(w * 0.45f, h * 0.56f))
        drawCircle(mint.copy(alpha = if (dark) 0.22f else 0.16f), w * 0.22f, Offset(w * 0.70f, h * 0.32f))

        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val body = Path().apply {
            moveTo(w * 0.26f, h * 0.26f)
            cubicTo(w * 0.48f, h * 0.22f, w * 0.74f, h * 0.24f, w * 0.76f, h * 0.48f)
            cubicTo(w * 0.78f, h * 0.76f, w * 0.64f, h * 0.86f, w * 0.45f, h * 0.85f)
            cubicTo(w * 0.22f, h * 0.84f, w * 0.15f, h * 0.68f, w * 0.17f, h * 0.46f)
            cubicTo(w * 0.18f, h * 0.34f, w * 0.21f, h * 0.28f, w * 0.26f, h * 0.26f)
        }
        drawPath(body, color = ink, style = stroke)

        val wave = Path().apply {
            moveTo(w * 0.25f, h * 0.58f)
            lineTo(w * 0.37f, h * 0.58f)
            lineTo(w * 0.44f, h * 0.40f)
            lineTo(w * 0.52f, h * 0.68f)
            lineTo(w * 0.59f, h * 0.52f)
            lineTo(w * 0.68f, h * 0.52f)
        }
        drawPath(wave, color = ocean, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

        val sx = w * 0.82f
        val sy = h * 0.22f
        val sr = w * 0.10f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx, sy, sx + sr, sy)
            quadraticTo(sx, sy, sx, sy + sr)
            quadraticTo(sx, sy, sx - sr, sy)
            quadraticTo(sx, sy, sx, sy - sr)
            close()
        }
        drawPath(star, color = mint)
        drawCircle(ink.copy(alpha = 0.72f), 1.25.dp.toPx(), Offset(w * 0.20f, h * 0.22f))
    }
}

@Composable
private fun HealthContent(
    s: HealthState,
    onRecord: () -> Unit,
    onOpen: (BodyMeasurement) -> Unit,
    onDelete: (BodyMeasurement) -> Unit,
    onSwipeDelete: (BodyMeasurement) -> Unit,
    onProfile: () -> Unit,
) {
    var range by rememberSaveable { mutableStateOf(HealthRange.D90) }
    var metric by rememberSaveable { mutableStateOf(HealthMetric.WEIGHT) }
    var recordsOpen by rememberSaveable { mutableStateOf(false) }
    var recordsShowAll by rememberSaveable { mutableStateOf(false) }
    val swipe = rememberSwipeGroup()
    val latest = s.latest
    val barState = rememberLazyListState()
    LaunchedEffect(barState.isScrollInProgress) {
        if (barState.isScrollInProgress) swipe.closeAll()
    }

    val desc = remember(s.records) { s.records.asReversed() }
    val overflowRecords = if (recordsOpen && recordsShowAll && desc.size > INITIAL_RECORDS_PREVIEW) {
        desc.drop(INITIAL_RECORDS_PREVIEW)
    } else {
        emptyList()
    }

    LazyColumn(
        Modifier.fillMaxSize().scrollIndicator(barState),
        state = barState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
    ) {
        if (latest == null) {
            item { Box(Modifier.padding(bottom = 12.dp).appear(0)) { EmptyHealth(onRecord) } }
            if (s.profile == null) item { Box(Modifier.padding(bottom = 12.dp)) { ProfileBanner(onProfile) } }
            return@LazyColumn
        }
        val reading = Reading(latest, s.profile)
        item { Box(Modifier.padding(bottom = 12.dp).appear(0)) { HealthHero(s, reading, onRecord) } }
        if (s.profile == null) item { Box(Modifier.padding(bottom = 12.dp)) { ProfileBanner(onProfile) } }
        item {
            Column(Modifier.padding(bottom = 12.dp).appear(1), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val metrics = if (s.profile == null) listOf(HealthMetric.WEIGHT, HealthMetric.FAT) else HealthMetric.entries
                if (metric !in metrics) metric = HealthMetric.WEIGHT
                SegmentedControl(metrics, metric, { it.label }, { metric = it })
                SegmentedControl(HealthRange.entries, range, { it.label }, { range = it }, style = SegmentStyle.TINT, height = 34.dp)
            }
        }
        item { Box(Modifier.padding(bottom = 12.dp).appear(2)) { TrendCard(s, metric, range) } }
        item { Box(Modifier.padding(bottom = 12.dp).appear(3)) { FiguresCard(reading, s.profile != null) } }
        if (s.profile != null) {
            item { Box(Modifier.padding(bottom = 12.dp).appear(4)) { TargetCard(s, s.profile, range) } }
            item { Box(Modifier.padding(bottom = 12.dp).appear(5)) { BodyTypeCard(reading) } }
        }
        item {
            Box(
                Modifier
                    .padding(bottom = if (overflowRecords.isEmpty()) 12.dp else 0.dp)
                    .appear(6),
            ) {
                RecordsCard(
                    s = s,
                    desc = desc,
                    open = recordsOpen,
                    showAll = recordsShowAll,
                    hasOverflow = overflowRecords.isNotEmpty(),
                    swipe = swipe,
                    onToggleOpen = { recordsOpen = !recordsOpen },
                    onShowAll = { recordsShowAll = true },
                    onOpen = onOpen,
                    onDelete = onDelete,
                    onSwipeDelete = onSwipeDelete,
                )
            }
        }
        if (overflowRecords.isNotEmpty()) {
            itemsIndexed(overflowRecords, key = { _, m -> "overflow:${m.id}" }) { idx, m ->
                val absIndex = INITIAL_RECORDS_PREVIEW + idx
                val prev = s.records.getOrNull(s.records.size - 2 - absIndex)
                val isLast = idx == overflowRecords.lastIndex
                OverflowRecordItem(
                    m = m,
                    prev = prev,
                    profile = s.profile,
                    isLast = isLast,
                    swipe = swipe,
                    onOpen = { onOpen(m) },
                    onDelete = { onDelete(m) },
                    onSwipeDelete = { onSwipeDelete(m) },
                )
            }
        }
        item {
            Text(
                "本结果仅供参考，不建议作为医疗或健康状况依据。体脂率等阻抗数值由体脂秤估算，看趋势方向比看绝对值更可靠。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/**
 * Dedicated ocean-blue clear luminous health hero surface (reserving `auroraSurface` strictly for
 * net-worth assets): soft ocean/mint radial wash, directional specular rim, bold tabular weight,
 * ocean-blue capsule CTA, and balanced derived metric panes.
 */
@Composable
private fun HealthHero(s: HealthState, r: Reading, onRecord: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val ocean = cs.tertiary
    val mint = cs.primary
    val shape = MaterialTheme.shapes.extraLarge
    val style = glass
    val rimTop = if (dark) Color(0x42FFFFFF) else Color(0xF5FFFFFF)
    val rimBottom = ocean.copy(alpha = if (dark) 0.30f else 0.22f)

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
                        listOf(ocean.copy(alpha = if (dark) 0.26f else 0.15f), Color.Transparent),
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
        HealthHeroContent(s, r, onRecord)
    }
}

@Composable
private fun HealthHeroContent(s: HealthState, r: Reading, onRecord: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val hairline = if (dark) Color(0x1FFFFFFF) else cs.onSurface.copy(alpha = 0.08f)
    val paneFill = if (dark) Color(0x18FFFFFF) else Color(0x85FFFFFF)
    val paneRim = if (dark) Color(0x2EFFFFFF) else cs.tertiary.copy(alpha = 0.20f)
    val m = r.m
    val weight = if (hidden) m.weightG else animatedCents(m.weightG)
    val today = AppClock.today()
    val measureDate = LocalDate.parse(m.date)
    val daysAgo = ChronoUnit.DAYS.between(measureDate, today)
    val burn = remember(s.profile, s.records, measureDate) { Energy.burn(s.profile, s.records, measureDate) }

    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("最新体重", color = cs.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (daysAgo == 0L) {
                        "今天 " + Dates.time(m.measuredAt)
                    } else {
                        dayLabel(m.date, today) + " · " + HealthTrend.lastSeenLabel(daysAgo)
                    },
                    color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PrimaryActionButton(
                Icons.Outlined.MonitorWeight,
                "记录体重",
                onRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.tertiary,
                    contentColor = cs.onTertiary,
                ),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                amount(Health.kg(weight)),
                color = cs.onSurface,
                style = MaterialTheme.typography.displayMedium.merge(NumberStyle),
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                "kg",
                color = cs.tertiary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 5.dp),
            )
        }
        s.previous?.let { p ->
            val d = m.weightG - p.weightG
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(paneFill)
                    .border(0.65.dp, paneRim, RoundedCornerShape(50))
                    .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!hidden && d != 0L) {
                    Icon(
                        if (d > 0) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                        null,
                        tint = cs.tertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    "较上次 ${amount(Health.kgDelta(d))} kg · ${dayLabel(p.date, today)}",
                    color = cs.onSurface,
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                )
            }
        }
        if (daysAgo > 7) {
            Text(
                "没称的日子就空着，想起来再记就好",
                color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(0.65.dp).background(hairline))
        Spacer(Modifier.height(12.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val columns = if (maxWidth >= 290.dp * LocalDensity.current.fontScale) 3 else 2
            FlowRow(
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val tileModifier = Modifier.weight(1f).fillMaxRowHeight()
                if (s.profile != null) {
                    HeroMetricTile(
                        label = "BMI",
                        value = if (hidden) MASKED else r.bmi?.let(Health::bmiText) ?: "—",
                        badge = if (hidden) null else r.bmiGrade?.let { it.label to gradeColor(it) },
                        paneFill = paneFill,
                        paneRim = paneRim,
                        modifier = tileModifier,
                    )
                }
                HeroMetricTile(
                    label = "体脂率",
                    value = if (hidden) MASKED else m.bodyFatBp?.let { Health.percent(it) + "%" } ?: "—",
                    badge = if (hidden) null else r.fatGrade?.let { it.label to fatGradeColor(it) },
                    paneFill = paneFill,
                    paneRim = paneRim,
                    modifier = tileModifier,
                )
                if (s.profile != null) {
                    if (burn != null) {
                        HeroMetricTile(
                            label = "基础代谢",
                            value = "${amount(Energy.kcal(burn.restingCal))} kcal",
                            badge = null,
                            paneFill = paneFill,
                            paneRim = paneRim,
                            modifier = tileModifier,
                        )
                    } else {
                        val target = Health.targetWeightG(s.profile.heightMm, s.profile.targetWeightG)
                        HeroMetricTile(
                            label = "距目标",
                            value = "${amount(Health.kgDelta(m.weightG - target, signed = true))} kg",
                            badge = null,
                            paneFill = paneFill,
                            paneRim = paneRim,
                            modifier = tileModifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    badge: Pair<String, Color>?,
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
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(
                label,
                color = cs.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                Text(
                    badge.first,
                    color = badge.second,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        Text(
            value,
            color = cs.onSurface,
            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = 15.sp),
        )
    }
}

@Composable
private fun TrendCard(s: HealthState, metric: HealthMetric, range: HealthRange) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val accent = metric.accentColor()
    val avgColor = metric.averageColor()
    val period = remember(s.records, range) { HealthTrend.period(s.records, range.days, AppClock.millis()) } ?: return
    val chart = remember(period, metric, s.profile, accent, avgColor) {
        healthChart(metric, period.points, s.profile, accent, avgColor, s.records)
    }
    var selected by remember(chart) { mutableStateOf<Int?>(null) }
    SectionCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                SwapText("${metric.label}变化", style = MaterialTheme.typography.titleMedium)
                SwapText(
                    HealthTrend.coverageLabel(range.days, period.records),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            val first = chart.records.firstOrNull()
            val last = chart.records.lastOrNull()
            if (first != null && last != null && first !== last) {
                val h = s.profile?.heightMm
                val d = metric.value(last, h)!! - metric.value(first, h)!!
                Column(horizontalAlignment = Alignment.End) {
                    SwapText(
                        amount(metric.deltaWithUnit(d)),
                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                        color = if (hidden) cs.onSurfaceVariant else accent,
                        textAlign = TextAlign.End,
                    )
                    SwapText(
                        "自 ${dayLabel(first.date)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        val readout = selected?.let { chart.records.getOrNull(it) }
        AnimatedContent(
            readout,
            transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(120)) },
            label = "readout",
        ) { r ->
            val h = s.profile?.heightMm
            val labelText = if (r == null) {
                if (chart.records.size < 2) "新记录不足，无法比较" else "滑动或轻点曲线查看每一次记录"
            } else {
                val valText = if (hidden) MASKED else metric.withUnit(metric.format(metric.value(r, h)!!))
                dayLabel(r.date) + " · " + valText
            }
            Text(
                labelText,
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = if (r == null || hidden) cs.onSurfaceVariant else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (r == null || hidden) cs.onSurface.copy(alpha = if (dark) 0.06f else 0.04f)
                        else accent.copy(alpha = if (dark) 0.18f else 0.10f),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (hidden) {
            Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                Text("数值已隐藏", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            AnimatedContent(
                chart.takeIf { it.records.isNotEmpty() },
                contentKey = { it == null },
                transitionSpec = {
                    val enterMs = if (reducedMotion) 60 else Motion.MEDIUM
                    val exitMs = if (reducedMotion) 60 else Motion.SHORT
                    fadeIn(tween(enterMs)) togetherWith fadeOut(tween(exitMs))
                },
                label = "chart",
            ) { shown ->
                if (shown == null) {
                    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (metric == HealthMetric.FAT) "这段时间没有记录体脂率" else "这段时间没有记录",
                            color = cs.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    HealthTrendChart(
                        chart = shown,
                        metric = metric,
                        heightMm = s.profile?.heightMm,
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        onSelect = { selected = it },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Legend(accent, dashed = false, "每次记录")
            AnimatedVisibility(chart.series.size > 1, enter = fadeIn(tween(Motion.SHORT)), exit = fadeOut(tween(120))) {
                Legend(avgColor, dashed = true, "7 天平均")
            }
            val ys = chart.series.first().points.map { it.y }
            val band = chart.band
            val reached = band != null && ys.isNotEmpty() && band.first <= ys.max() && band.last >= ys.min()
            AnimatedVisibility(reached, enter = fadeIn(tween(Motion.SHORT)), exit = fadeOut(tween(120))) {
                LegendBand(if (metric == HealthMetric.FAT) "标准区间" else "健康区间")
            }
        }
    }
}

@Composable
private fun Legend(color: Color, dashed: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(18.dp).height(8.dp)) {
            drawLine(
                color,
                Offset(0f, size.height / 2),
                Offset(size.width, size.height / 2),
                strokeWidth = 2.dp.toPx(),
                pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(5f, 4f)) else null,
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendBand(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 18.dp, height = 10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        )
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FiguresCard(r: Reading, hasProfile: Boolean) {
    val space = AppTheme.spacing
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    fun maskFigure(raw: String?): String = when {
        raw == null -> "—"
        hidden -> MASKED
        else -> raw
    }
    SectionCard(contentPadding = PaddingValues(space.lg)) {
        Text("身体成分", style = MaterialTheme.typography.titleMedium)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = space.md)) {
            val minWidth = 112.dp * LocalDensity.current.fontScale
            val columns = when {
                maxWidth >= minWidth * 4 + space.md * 3 -> 4
                maxWidth >= minWidth * 2 + space.md -> 2
                else -> 1
            }
            FlowRow(
                maxItemsInEachRow = columns,
                horizontalArrangement = Arrangement.spacedBy(space.sm),
                verticalArrangement = Arrangement.spacedBy(space.sm),
            ) {
                val cell = Modifier.weight(1f).fillMaxRowHeight()
                FigureCell(
                    "BMI",
                    maskFigure(r.bmi?.let(Health::bmiText)),
                    "",
                    if (hidden) null else r.bmiGrade?.let { it.label to gradeColor(it) },
                    cs.primary,
                    cell,
                    hint = if (!hasProfile) "需要身高" else null,
                )
                FigureCell(
                    "体脂率",
                    maskFigure(r.m.bodyFatBp?.let(Health::percent)),
                    "%",
                    if (hidden) null else r.fatGrade?.let { it.label to fatGradeColor(it) },
                    cs.secondary,
                    cell,
                )
                FigureCell("脂肪量", maskFigure(r.fatMass?.let(Health::kg)), "kg", null, cs.secondary, cell)
                FigureCell("去脂体重", maskFigure(r.leanMass?.let(Health::kg)), "kg", null, cs.tertiary, cell)
            }
        }
    }
}

@Composable
private fun FigureCell(
    label: String,
    value: String,
    unit: String,
    grade: Pair<String, Color>?,
    accent: Color,
    modifier: Modifier,
    hint: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val shape = MaterialTheme.shapes.medium
    val fill = cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f)
    val rim = cs.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(0.65.dp, rim, shape)
            .padding(AppTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(accent.copy(alpha = 0.85f)))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.alignByBaseline(),
                maxLines = 1,
            )
            if (value != "—" && unit.isNotEmpty()) {
                Text(
                    unit,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline().padding(start = 3.dp),
                )
            }
        }
        grade?.let { (text, color) -> Pill(text, color) }
        hint?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) }
    }
}

@Composable
private fun TargetCard(s: HealthState, profile: HealthProfile, range: HealthRange) {
    val cs = MaterialTheme.colorScheme
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val latest = s.latest ?: return
    val target = Health.targetWeightG(profile.heightMm, profile.targetWeightG)
    val healthy = Health.healthyRangeG(profile.heightMm)
    val period = remember(s.records, range) { HealthTrend.period(s.records, range.days, AppClock.millis()) }
    val start = period?.start
    val progress = if (start != null && start !== latest) HealthTrend.targetProgress(start.weightG, latest.weightG, target) else null
    SectionCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
        val gap = latest.weightG - target
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("目标体重", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (profile.targetWeightG == null) "按 BMI 22 计算，可在档案里改" else "自定目标",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${amount(Health.kg(target))} kg",
                    style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    when {
                        hidden -> "距离目标 $MASKED"
                        gap == 0L -> "已经到达"
                        else -> "还差 ${Health.kg(abs(gap))} kg"
                    },
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = if (!hidden && gap == 0L) cs.primary else cs.onSurfaceVariant,
                )
            }
        }
        if (progress != null && start != null) {
            val shown = remember { Animatable(if (reducedMotion) progress.toFloat() else 0f) }
            LaunchedEffect(progress, reducedMotion) {
                if (reducedMotion) {
                    shown.snapTo(progress.toFloat())
                } else {
                    shown.animateTo(progress.toFloat(), tween(Motion.LONG, easing = Motion.Emphasized))
                }
            }
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)).background(cs.tertiary.copy(alpha = 0.12f))) {
                if (!hidden) {
                    Box(
                        Modifier
                            .fillMaxWidth(shown.value)
                            .height(7.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Brush.horizontalGradient(listOf(cs.tertiary, cs.primary))),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val pctText = if (hidden) MASKED else "${(progress * 100).roundToLong()}%"
            SwapText(
                "自 ${dayLabel(start.date)}（${amount(Health.kg(start.weightG))} kg）走完 $pctText",
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            "健康区间 ${amount(Health.kg(healthy.first))}–${amount(Health.kg(healthy.last + 1))} kg（BMI 18.5–24）",
            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
            color = cs.outline,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun BodyTypeCard(r: Reading) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val reducedMotion = rememberReducedMotion()
    val type = r.bodyType
    val rows = listOf(
        "BMI ≥ 24" to listOf(Health.BodyType.STRONG, Health.BodyType.PLUMP, Health.BodyType.OBESE),
        "18.5–24" to listOf(Health.BodyType.MUSCULAR, Health.BodyType.HEALTHY, Health.BodyType.HIDDEN_FAT),
        "< 18.5" to listOf(Health.BodyType.THIN, Health.BodyType.SLIM, Health.BodyType.UNDERWEIGHT),
    )
    val idleBg = cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f)
    val idleRim = cs.onSurface.copy(alpha = if (dark) 0.10f else 0.07f)
    val activeBg = cs.primary.copy(alpha = if (dark) 0.24f else 0.13f)
    val activeRim = cs.primary.copy(alpha = if (dark) 0.55f else 0.42f)

    SectionCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
        Row(Modifier.padding(start = 2.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("身体类型", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val pillLabel = if (type == null) null else if (hidden) MASKED else type.label
            AnimatedContent(pillLabel, label = "type") { t ->
                if (t != null) Pill(t, if (hidden) cs.onSurfaceVariant else cs.primary)
            }
        }
        if (type == null) {
            Text(
                "记录体脂率后显示身体类型",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
            )
            return@SectionCard
        }
        Row(Modifier.padding(start = 56.dp, bottom = 4.dp)) {
            listOf("体脂 < 10%", "10–20%", "≥ 20%").forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        rows.forEach { (label, cells) ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.width(56.dp),
                )
                cells.forEach { cell ->
                    val on = !hidden && cell == type
                    val bg by animateColorAsState(
                        targetValue = if (on) activeBg else idleBg,
                        animationSpec = if (reducedMotion) snap() else tween(Motion.MEDIUM),
                        label = "cell",
                    )
                    val pop by animateFloatAsState(
                        targetValue = if (on) 1f else 0f,
                        animationSpec = if (reducedMotion) snap() else Motion.soft(),
                        label = "dot",
                    )
                    val cellShape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 3.dp)
                            .height(38.dp)
                            .clip(cellShape)
                            .background(bg)
                            .border(if (on) 1.dp else 0.65.dp, if (on) activeRim else idleRim, cellShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            cell.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (on) cs.primary else cs.onSurfaceVariant,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (pop > 0.01f) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset((-5).dp, 5.dp)
                                    .size(7.dp)
                                    .graphicsLayer { scaleX = pop; scaleY = pop }
                                    .clip(CircleShape)
                                    .background(cs.primary),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val RecordSwipeShape = RoundedCornerShape(14.dp)

/**
 * Every record, newest first, folded under its head until opened. Uses [Motion.soft] for the
 * initial preview fold/unfold and virtualizes additional records via the parent [LazyColumn].
 */
@Composable
private fun RecordsCard(
    s: HealthState,
    desc: List<BodyMeasurement>,
    open: Boolean,
    showAll: Boolean,
    hasOverflow: Boolean,
    swipe: SwipeGroup,
    onToggleOpen: () -> Unit,
    onShowAll: () -> Unit,
    onOpen: (BodyMeasurement) -> Unit,
    onDelete: (BodyMeasurement) -> Unit,
    onSwipeDelete: (BodyMeasurement) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "recordsFold",
    )
    val preview = desc.take(INITIAL_RECORDS_PREVIEW)
    val cardShape = if (hasOverflow) {
        RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    } else {
        MaterialTheme.shapes.large
    }
    val style = glass

    val cardModifier = if (LocalAmbient.current != null) {
        Modifier.fillMaxWidth().glass(cardShape, style).clip(cardShape)
    } else {
        Modifier.fillMaxWidth()
    }

    val body: @Composable () -> Unit = {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable(onClickLabel = if (open) "收起" else "展开", onClick = onToggleOpen)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("全部记录", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    if (open) "${s.records.size} 条 · 长按删除" else "${s.records.size} 条",
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
                Icon(
                    Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp).size(22.dp).rotate(turn),
                )
            }
            AnimatedVisibility(
                visible = open,
                enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
            ) {
                Column(Modifier.padding(bottom = if (hasOverflow) 0.dp else 6.dp)) {
                    preview.forEachIndexed { i, m ->
                        val prev = s.records.getOrNull(s.records.size - 2 - i)
                        key(m.id) {
                            if (i > 0) RowDivider(startIndent = 68.dp)
                            SwipeActionsBox(
                                key = recordKey(m.id),
                                group = swipe,
                                shape = RecordSwipeShape,
                                onDelete = { onSwipeDelete(m) },
                            ) {
                                RecordRow(m, prev, s.profile, onClick = { onOpen(m) }, onLongClick = { onDelete(m) })
                            }
                        }
                    }
                    if (!showAll && desc.size > preview.size) {
                        val moreSource = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .heightIn(min = 48.dp)
                                .pressScale(moreSource, 0.98f)
                                .clip(RoundedCornerShape(50))
                                .background(cs.tertiary.copy(alpha = if (dark) 0.16f else 0.09f))
                                .clickable(
                                    interactionSource = moreSource,
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onShowAll,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "显示全部 ${desc.size} 条",
                                style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.tertiary,
                            )
                        }
                    }
                }
            }
        }
    }

    if (LocalAmbient.current != null) {
        Box(cardModifier) { body() }
    } else {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = cardShape,
            color = cs.surfaceContainer,
            border = BorderStroke(0.75.dp, style.cardOutline),
        ) { body() }
    }
}

/** Virtualized continuation row rendered lazily inside [LazyColumn] when >15 records are expanded. */
@Composable
private fun OverflowRecordItem(
    m: BodyMeasurement,
    prev: BodyMeasurement?,
    profile: HealthProfile?,
    isLast: Boolean,
    swipe: SwipeGroup,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onSwipeDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val shape = if (isLast) {
        RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    } else {
        RectangleShape
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = if (isLast) 12.dp else 0.dp)
            .clip(shape)
            .background(if (LocalAmbient.current != null) style.fill else cs.surfaceContainer)
            .padding(bottom = if (isLast) 6.dp else 0.dp),
    ) {
        RowDivider(startIndent = 68.dp)
        SwipeActionsBox(
            key = recordKey(m.id),
            group = swipe,
            shape = RecordSwipeShape,
            onDelete = onSwipeDelete,
        ) {
            RecordRow(m, prev, profile, onClick = onOpen, onLongClick = onDelete)
        }
    }
}

/** A record row's dust key, for the row to go in dust when its deletion is confirmed. */
private fun recordKey(id: String) = "health:$id"

@Composable
private fun RecordRow(
    m: BodyMeasurement,
    prev: BodyMeasurement?,
    profile: HealthProfile?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val d = LocalDate.parse(m.date)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(cs.tertiary.copy(alpha = if (dark) 0.18f else 0.10f)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(d.dayOfMonth.toString(), style = MaterialTheme.typography.titleSmall.merge(NumberStyle), color = cs.tertiary)
            Text("${d.monthValue}月", style = MaterialTheme.typography.labelSmall, color = cs.tertiary.copy(alpha = 0.80f))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(amount(Health.kg(m.weightG)), style = MaterialTheme.typography.bodyLarge.merge(NumberStyle), fontWeight = FontWeight.SemiBold)
                Text(" kg", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
            val sub = listOfNotNull(
                m.bodyFatBp?.let { "体脂 ${amount(Health.percent(it))}%" },
                profile?.let { Health.bmi(m.weightG, it.heightMm) }?.let { "BMI ${amount(Health.bmiText(it))}" },
                m.note,
            ).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (prev != null) {
            val delta = m.weightG - prev.weightG
            Column(horizontalAlignment = Alignment.End) {
                Text(amount(Health.kgDelta(delta)), style = MaterialTheme.typography.labelLarge.merge(NumberStyle), color = cs.onSurface)
                Text(dayLabel(prev.date).let { "较 $it" }, style = MaterialTheme.typography.labelSmall, color = cs.outline)
            }
        }
    }
}

/**
 * Clean clickable profile banner using a soft-tinted ocean-blue pill chip instead of a competing
 * filled primary button under [HealthHero].
 */
@Composable
private fun ProfileBanner(onProfile: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val badgeShape = RoundedCornerShape(12.dp)
    SectionCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), onClick = onProfile) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(badgeShape)
                    .background(cs.tertiary.copy(alpha = if (dark) 0.20f else 0.12f))
                    .border(0.65.dp, cs.tertiary.copy(alpha = if (dark) 0.36f else 0.24f), badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.ManageAccounts, contentDescription = null, tint = cs.tertiary, modifier = Modifier.size(20.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("完善健康档案", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                Text("补充身高生日后显示 BMI、分级与目标", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(cs.tertiary.copy(alpha = if (dark) 0.18f else 0.11f))
                    .border(0.6.dp, cs.tertiary.copy(alpha = 0.28f), RoundedCornerShape(50))
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    "填写档案",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.tertiary,
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = cs.tertiary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun EmptyHealth(onRecord: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    SectionCard(contentPadding = PaddingValues(28.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(68.dp)
                    .clip(MaterialTheme.shapes.large)
                    .background(cs.tertiary.copy(alpha = if (dark) 0.20f else 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Outlined.MonitorWeight, null, tint = cs.tertiary, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text("还没有健康记录", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                "称一次，记下体重（有体脂秤就加上体脂率），这里会画出变化曲线。没称的日子空着就好。",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            PrimaryActionButton(
                Icons.Outlined.MonitorWeight,
                "记录第一次测量",
                onRecord,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.tertiary,
                    contentColor = cs.onTertiary,
                ),
            )
        }
    }
}
