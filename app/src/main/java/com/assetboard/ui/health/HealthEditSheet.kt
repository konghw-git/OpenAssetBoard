package com.assetboard.ui.health

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.HealthProfile
import com.assetboard.data.MeasurementDraft
import com.assetboard.domain.health.Health
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.MASKED
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * One screen: weight (required), body fat (optional), live BMI / delta / composition preview,
 * the day (today unless changed, never the future), and a toggled note. Saving onto a day that
 * already has a record asks first, and only a confirmation overwrites it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthEditSheet(
    existing: BodyMeasurement?,
    records: List<BodyMeasurement>,
    profile: HealthProfile?,
    onDismiss: () -> Unit,
    onSave: (MeasurementDraft, overwrite: Boolean) -> Unit,
    onDelete: (BodyMeasurement) -> Unit,
) {
    val container = LocalContainer.current
    val settings = container.settings
    val preferJin by settings.weightInJin.collectAsStateWithLifecycle()
    val hidden = LocalHideAmounts.current
    val today = AppClock.today()
    var inJin by rememberSaveable { mutableStateOf(settings.weightInJin.value) }
    var weight by rememberSaveable {
        mutableStateOf(existing?.let { Health.measuredWeightInput(it.weightG, settings.weightInJin.value) } ?: "")
    }
    LaunchedEffect(preferJin) {
        if (preferJin != inJin) {
            Health.parseMeasuredWeight(weight, inJin)?.let { parsedG ->
                weight = Health.measuredWeightInput(parsedG, preferJin)
            }
            inJin = preferJin
        }
    }
    var fat by rememberSaveable { mutableStateOf(existing?.bodyFatBp?.let(Health::percentInput) ?: "") }
    var date by rememberSaveable { mutableStateOf(existing?.date ?: today.toString()) }
    val previous = records.lastOrNull { it.date < date && it.id != existing?.id }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var showNote by rememberSaveable { mutableStateOf(!existing?.note.isNullOrBlank()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(saving) {
        if (saving) {
            delay(650)
            saving = false
        }
    }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = cs.tertiary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun dismissSmoothly() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) onDismiss() }
    }

    val focus = remember { FocusRequester() }
    // Delay focus slightly so the bottom sheet entrance settles smoothly before the IME slides up.
    LaunchedEffect(Unit) {
        if (existing == null) {
            delay(260)
            runCatching { focus.requestFocus() }
        }
    }

    val weightG = Health.parseMeasuredWeight(weight, inJin)
    val weightError = when {
        weight.isBlank() -> null
        weightG == null -> if (inJin) "请输入有效体重，例如 138.5 斤" else "请输入有效体重，例如 69.25 kg"
        weightG !in Health.WEIGHT_MIN_G..Health.WEIGHT_MAX_G -> if (inJin) "体重需在 40–600 斤之间" else "体重需在 20–300 kg 之间"
        else -> null
    }
    val fatBp = Health.parsePercent(fat)
    val fatError = when {
        fat.isBlank() -> null
        fatBp == null -> "请输入数字，例如 25.8"
        fatBp < Health.FAT_MIN_BP || fatBp > Health.FAT_MAX_BP -> "体脂率需在 3%–70% 之间"
        else -> null
    }
    val occupant = records.firstOrNull { it.date == date && it.id != existing?.id }
    val validWeight = weightG.takeIf { weightError == null }
    val validFatBp = fatBp.takeIf { fatError == null && fat.isNotBlank() }
    val ready = validWeight != null && fatError == null && !saving
    val draft = { MeasurementDraft(existing?.id, LocalDate.parse(date), validWeight!!, validFatBp, note.takeIf { showNote }) }
    val cardBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.62f) else cs.surfaceContainerLowest
    val cardBorder = cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f)
    val dateFormatted = dayLabel(date).let { if (it.contains("月")) it else "$it · ${LocalDate.parse(date).monthValue}月${LocalDate.parse(date).dayOfMonth}日" }

    fun adjustWeight(deltaG: Long) {
        val baseG = validWeight ?: previous?.weightG ?: return
        val nextG = (baseG + deltaG).coerceIn(Health.WEIGHT_MIN_G, Health.WEIGHT_MAX_G)
        weight = Health.measuredWeightInput(nextG, inJin)
    }

    GlassSheet(onDismissRequest = onDismiss, sheetState = sheetState, accent = accent) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Refined ambient header with dual-tone badge and glass circle close button.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(accent.copy(alpha = if (dark) 0.30f else 0.20f), accent.copy(alpha = if (dark) 0.14f else 0.08f))))
                        .border(0.75.dp, accent.copy(alpha = if (dark) 0.42f else 0.28f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.MonitorWeight, null, tint = accent, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        if (existing == null) "记录体重" else "编辑记录",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        when {
                            occupant != null -> "这一天已有记录（${amount(Health.kg(occupant.weightG))} kg），保存会覆盖它"
                            previous != null -> "上次 ${dayLabel(previous.date)} · ${amount(Health.kg(previous.weightG))} kg" + (previous.bodyFatBp?.let { " · ${amount(Health.percent(it))}%" } ?: "")
                            else -> "体重必填，体脂率没称可以不填"
                        },
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = if (occupant != null) cs.secondary else cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (existing != null) {
                    SheetCircleButton(Icons.Outlined.Delete, "删除", tint = cs.error) { onDelete(existing) }
                }
                SheetCircleButton(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant, onClick = ::dismissSmoothly)
            }

            // Always-visible Hero Health Card: live weight/BMI/delta/composition preview + date pill.
            Box(Modifier.appear(0)) {
                HealthHeroCard(
                    validWeight = validWeight,
                    validFatBp = validFatBp,
                    inJin = inJin,
                    profile = profile,
                    previous = previous,
                    dateLabel = dateFormatted,
                    onPickDate = { picking = true },
                )
            }

            // Quick nudge strip from last weigh-in for one-tap morning logging.
            if (existing == null && previous != null) {
                Box(Modifier.appear(1)) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NudgeChip(
                            label = "上次 ${if (hidden) MASKED else Health.measuredWeightInput(previous.weightG, inJin)}",
                            emphasized = validWeight == null,
                            accent = accent,
                        ) {
                            weight = Health.measuredWeightInput(previous.weightG, inJin)
                        }
                        val stepBig = if (inJin) 250L else 500L
                        val stepSmall = if (inJin) 50L else 100L
                        listOf(
                            -stepBig to (if (inJin) "−0.5斤" else "−0.5"),
                            -stepSmall to (if (inJin) "−0.1斤" else "−0.1"),
                            stepSmall to (if (inJin) "+0.1斤" else "+0.1"),
                            stepBig to (if (inJin) "+0.5斤" else "+0.5"),
                        ).forEach { (delta, label) ->
                            NudgeChip(label = label, emphasized = false, accent = accent) { adjustWeight(delta) }
                        }
                    }
                }
            }

            // Primary form card: weight + unit switcher + body fat.
            Column(
                Modifier
                    .appear(2)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(0.65.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { weight = it },
                        label = { Text("体重") },
                        suffix = { Text(if (inJin) "斤" else "kg", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        isError = weightError != null,
                        supportingText = weightError?.let { { Text(it) } },
                        textStyle = MaterialTheme.typography.titleLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f).focusRequester(focus),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                    SegmentedControl(
                        listOf(false, true),
                        inJin,
                        { if (it) "斤" else "kg" },
                        { newUnit ->
                            if (newUnit != inJin) {
                                weightG?.let { weight = Health.measuredWeightInput(it, newUnit) }
                                inJin = newUnit
                                settings.setBool(settings.weightInJin, newUnit)
                            }
                        },
                        Modifier.padding(top = 8.dp).width(108.dp),
                        style = SegmentStyle.SOFT,
                        height = 42.dp,
                    )
                }
                HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))
                OutlinedTextField(
                    value = fat,
                    onValueChange = { fat = it },
                    label = { Text("体脂率（可选）") },
                    suffix = { Text("%", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    isError = fatError != null,
                    supportingText = (fatError ?: "只有普通体重秤时留空").let { { Text(it) } },
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
            }

            // Secondary card: note toggle / field.
            Column(
                Modifier
                    .appear(3)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.65.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!showNote) {
                    val noteSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(interactionSource = noteSource, indication = LocalIndication.current) { showNote = true }
                            .padding(horizontal = 2.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(accent.copy(alpha = if (dark) 0.18f else 0.10f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.EditNote, null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                        Text("添加备注", style = MaterialTheme.typography.labelLarge, color = cs.onSurface, modifier = Modifier.weight(1f))
                        Text("如 晨起空腹、运动后", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
                AnimatedVisibility(
                    showNote,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text("备注") },
                        placeholder = { Text("如 晨起空腹、运动后") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
            }

            // Full-pill CTA button.
            val saveSource = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    if (saving) return@Button
                    if (occupant != null) {
                        confirm = true
                    } else {
                        saving = true
                        onSave(draft(), false)
                    }
                },
                enabled = ready,
                shape = RoundedCornerShape(50),
                interactionSource = saveSource,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = cs.onTertiary,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).pressScale(saveSource, 0.98f),
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (occupant != null) "覆盖这一天" else "保存",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    if (picking) {
        DatePickDialog(
            initial = LocalDate.parse(date),
            maxDate = today,
            onDismiss = { picking = false },
            onPick = { date = it.toString(); picking = false },
        )
    }
    if (confirm && occupant != null) {
        ConfirmDialog(
            title = "覆盖${dayLabel(date)}的记录？",
            text = "这一天已有 ${amount(Health.kg(occupant.weightG))} kg" + (occupant.bodyFatBp?.let { " · 体脂 ${amount(Health.percent(it))}%" } ?: "") +
                " 的记录。一天只保留一条，保存后会被这次的数字替换。",
            confirmLabel = "覆盖",
            onConfirm = {
                confirm = false
                if (!saving) {
                    saving = true
                    onSave(draft(), true)
                }
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun HealthHeroCard(
    validWeight: Long?,
    validFatBp: Int?,
    inJin: Boolean,
    profile: HealthProfile?,
    previous: BodyMeasurement?,
    dateLabel: String,
    onPickDate: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val accent = cs.tertiary
    val shape = RoundedCornerShape(20.dp)
    val bmi = validWeight?.let { w -> profile?.let { Health.bmi(w, it.heightMm) } }
    val bmiGrade = bmi?.let(Health::bmiGrade)
    val delta = if (validWeight != null && previous != null) validWeight - previous.weightG else null
    val fatMass = validWeight?.let { Health.fatMassG(it, validFatBp) }
    val leanMass = validWeight?.let { Health.leanMassG(it, validFatBp) }
    val animatedWeight = animatedCents(validWeight ?: 0L, durationMs = 240)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (dark) 0.22f else 0.12f),
                        cs.primary.copy(alpha = if (dark) 0.11f else 0.05f),
                    ),
                ),
            )
            .border(0.75.dp, accent.copy(alpha = if (dark) 0.36f else 0.24f), shape)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (validWeight != null) "本次体重" else "今日体征",
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val dateSource = remember { MutableInteractionSource() }
            Row(
                Modifier
                    .pressScale(dateSource, 0.95f)
                    .clip(RoundedCornerShape(50))
                    .background(cs.surface.copy(alpha = if (dark) 0.55f else 0.78f))
                    .border(0.6.dp, accent.copy(alpha = 0.26f), RoundedCornerShape(50))
                    .clickable(interactionSource = dateSource, indication = LocalIndication.current, role = Role.Button, onClick = onPickDate)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Default.CalendarMonth, null, tint = accent, modifier = Modifier.size(13.dp))
                Text(dateLabel, style = MaterialTheme.typography.labelSmall.merge(NumberStyle), fontWeight = FontWeight.Medium, color = cs.onSurface)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (validWeight != null) {
                val shownText = if (hidden) MASKED else if (inJin) Health.measuredWeightInput(animatedWeight, true) else Health.kg(animatedWeight)
                Text(
                    shownText,
                    style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                )
                Text(
                    if (inJin) "斤" else "kg",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            } else {
                Text(
                    "—",
                    style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurfaceVariant.copy(alpha = 0.45f),
                )
                Text(
                    if (inJin) "斤" else "kg",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (delta != null) {
                Text(
                    "较上次 ${amount(Health.kgDelta(delta))} kg",
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(bottom = 3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = if (dark) 0.22f else 0.13f))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
        if (bmi != null && bmiGrade != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "BMI ${amount(Health.bmiText(bmi))}",
                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurface,
                )
                if (!hidden) {
                    Pill(bmiGrade.label, gradeColor(bmiGrade))
                }
            }
        } else if (validWeight == null) {
            Text(
                "输入体重后实时预览 BMI、较上次变化与身体成分",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.80f),
            )
        }
        if (fatMass != null && leanMass != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MetricChip("脂肪量 ${amount(Health.kg(fatMass))} kg")
                MetricChip("去脂体重 ${amount(Health.kg(leanMass))} kg")
            }
        }
    }
}

@Composable
private fun NudgeChip(
    label: String,
    emphasized: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
        fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
        color = if (emphasized) accent else cs.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier
            .pressScale(source, 0.94f)
            .clip(shape)
            .background(
                if (emphasized) accent.copy(alpha = if (dark) 0.22f else 0.12f)
                else cs.onSurface.copy(alpha = if (dark) 0.07f else 0.045f),
            )
            .border(
                0.65.dp,
                if (emphasized) accent.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.52f),
                shape,
            )
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
private fun MetricChip(text: String) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
        color = cs.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(cs.onSurface.copy(alpha = if (dark) 0.11f else 0.06f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}
