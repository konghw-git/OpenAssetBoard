package com.assetboard.ui.health

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MonitorWeight
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.BodyMeasurement
import com.assetboard.data.HealthProfile
import com.assetboard.data.MeasurementDraft
import com.assetboard.domain.health.Health
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.IconTile
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * One screen: weight (required), body fat (optional), live BMI / delta / composition preview,
 * the day (today unless changed, never the future), and a toggled note. Saving onto a day that
 * already has a record asks first, and only a confirmation overwrites it.
 */
@Composable
fun HealthEditSheet(
    existing: BodyMeasurement?,
    records: List<BodyMeasurement>,
    profile: HealthProfile?,
    onDismiss: () -> Unit,
    onSave: (MeasurementDraft, overwrite: Boolean) -> Unit,
    onDelete: (BodyMeasurement) -> Unit,
) {
    val today = AppClock.today()
    var inJin by rememberSaveable { mutableStateOf(false) }
    var weight by rememberSaveable { mutableStateOf(existing?.let { Health.kgInput(it.weightG) } ?: "") }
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
    val focus = remember { FocusRequester() }
    // A new record starts in the weight field: two numbers and save.
    LaunchedEffect(Unit) { if (existing == null) runCatching { focus.requestFocus() } }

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
    val validFatBp = fatBp.takeIf { fatError == null && fat.isNotBlank() }
    val ready = weightG != null && weightError == null && fatError == null && !saving
    val draft = { MeasurementDraft(existing?.id, LocalDate.parse(date), weightG!!, validFatBp, note.takeIf { showNote }) }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScrollWithIndicator(rememberScrollState()).padding(bottom = 18.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Icons.Outlined.MonitorWeight, cs.tertiary, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (existing == null) "记录体重" else "编辑记录", style = MaterialTheme.typography.titleLarge)
                    Text(
                        when {
                            occupant != null -> "这一天已有记录（${Health.kg(occupant.weightG)} kg），保存会覆盖它"
                            previous != null -> "上次 ${dayLabel(previous.date)} · ${Health.kg(previous.weightG)} kg" + (previous.bodyFatBp?.let { " · ${Health.percent(it)}%" } ?: "")
                            else -> "体重必填，体脂率没称可以不填"
                        },
                        style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                        color = if (occupant != null) cs.secondary else cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (existing != null) {
                    IconButton(onClick = { onDelete(existing) }) {
                        Icon(Icons.Outlined.Delete, "删除", tint = cs.error)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant)
                }
            }

            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                            }
                        },
                        Modifier.padding(top = 8.dp).width(108.dp),
                        style = SegmentStyle.SOFT,
                        height = 42.dp,
                    )
                }

                // Live metric preview glass card: BMI + grade, delta vs previous, fat & lean mass.
                val validWeight = weightG.takeIf { weightError == null }
                val hasPreview = validWeight != null && (profile != null || previous != null || validFatBp != null)
                AnimatedVisibility(hasPreview, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    if (validWeight != null) {
                        val bmi = profile?.let { Health.bmi(validWeight, it.heightMm) }
                        val bmiGrade = bmi?.let(Health::bmiGrade)
                        val delta = previous?.let { validWeight - it.weightG }
                        val fatMass = Health.fatMassG(validWeight, validFatBp)
                        val leanMass = Health.leanMassG(validWeight, validFatBp)
                        val cardShape = RoundedCornerShape(16.dp)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            cs.tertiary.copy(alpha = if (dark) 0.18f else 0.10f),
                                            cs.primary.copy(alpha = if (dark) 0.11f else 0.05f),
                                        ),
                                    ),
                                )
                                .border(0.75.dp, cs.tertiary.copy(alpha = if (dark) 0.34f else 0.24f), cardShape)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (bmi != null && bmiGrade != null) {
                                    Text(
                                        "BMI ${Health.bmiText(bmi)}",
                                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                    )
                                    Pill(bmiGrade.label, gradeColor(bmiGrade))
                                } else {
                                    Text(
                                        "${Health.kg(validWeight)} kg",
                                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                if (delta != null) {
                                    Text(
                                        "较上次 ${Health.kgDelta(delta)} kg",
                                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                        color = cs.tertiary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (fatMass != null && leanMass != null) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    MetricChip("脂肪量 ${Health.kg(fatMass)} kg")
                                    MetricChip("去脂体重 ${Health.kg(leanMass)} kg")
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fat,
                    onValueChange = { fat = it },
                    label = { Text("体脂率（可选）") },
                    suffix = { Text("%", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    isError = fatError != null,
                    supportingText = (fatError ?: "只有普通体重秤时留空").let { { Text(it) } },
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                SelectField(
                    label = "日期",
                    value = dayLabel(date).let { if (it.contains("月")) it else "$it · ${LocalDate.parse(date).monthValue}月${LocalDate.parse(date).dayOfMonth}日" },
                    onClick = { picking = true },
                    icon = { Icon(Icons.Default.CalendarMonth, null) },
                    supportingText = "出差回来可以补录之前的日子",
                )
                AnimatedVisibility(showNote, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    OutlinedTextField(
                        note,
                        { note = it },
                        label = { Text("备注") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3,
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
                if (!showNote) {
                    val noteSource = remember { MutableInteractionSource() }
                    Row(
                        Modifier
                            .pressScale(noteSource, 0.96f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.tertiary.copy(alpha = if (dark) 0.16f else 0.09f))
                            .border(0.65.dp, cs.tertiary.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .clickable(interactionSource = noteSource, indication = LocalIndication.current) { showNote = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(Icons.Outlined.EditNote, null, tint = cs.tertiary, modifier = Modifier.size(16.dp))
                        Text("添加备注", style = MaterialTheme.typography.labelLarge, color = cs.tertiary)
                    }
                }
                Spacer(Modifier.height(2.dp))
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
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).pressScale(saveSource, 0.98f),
                ) {
                    Text(if (occupant != null) "覆盖这一天" else "保存", style = MaterialTheme.typography.titleSmall)
                }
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
            text = "这一天已有 ${Health.kg(occupant.weightG)} kg" + (occupant.bodyFatBp?.let { " · 体脂 ${Health.percent(it)}%" } ?: "") +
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
private fun MetricChip(text: String) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
        color = cs.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(cs.onSurface.copy(alpha = if (dark) 0.10f else 0.06f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}
