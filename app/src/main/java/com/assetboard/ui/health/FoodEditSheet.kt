package com.assetboard.ui.health

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Restaurant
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodEntry
import com.assetboard.data.FoodRepository
import com.assetboard.data.FoodUnit
import com.assetboard.domain.LedgerException
import com.assetboard.domain.health.Energy
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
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
 * One thing eaten. Most food has no label, so the sheet opens on a single number: roughly how many
 * kcal one portion was, and how many portions (水煮蛋 × 2); the nutrients are optional and folded
 * away. With a label: its reference amount, energy in kJ or kcal and how much went down, worked
 * out as it is typed; energy left empty is estimated from the three nutrients. Something eaten
 * before fills everything in one tap, so a daily carton of milk is a tap and 保存.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodEditSheet(
    existing: FoodEntry?,
    /** The day a new entry goes to. */
    date: LocalDate,
    recent: List<FoodEntry>,
    onDismiss: () -> Unit,
    onSave: (FoodDraft) -> Unit,
    onDelete: (FoodEntry) -> Unit,
) {
    val today = AppClock.today()
    val label = existing?.takeIf { it.unit in FoodUnit.labelUnits }
    var labelled by rememberSaveable { mutableStateOf(label != null) }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var per by rememberSaveable { mutableStateOf(label?.per?.toString() ?: "100") }
    var unit by rememberSaveable { mutableStateOf(label?.unit ?: FoodUnit.G) }
    var amount by rememberSaveable { mutableStateOf(label?.amount?.toString() ?: "") }
    // Without a label: how many portions, in halves.
    var halves by rememberSaveable { mutableIntStateOf(existing?.let(Energy::servingHalves) ?: Energy.SERVING_PER) }
    var kj by rememberSaveable { mutableStateOf(existing?.inKj ?: false) }
    var energy by rememberSaveable { mutableStateOf(existing?.let { Energy.energyInput(it.energyCal, it.inKj) } ?: "") }
    var protein by rememberSaveable { mutableStateOf(existing?.proteinMg?.let(Energy::gramsInput) ?: "") }
    var fat by rememberSaveable { mutableStateOf(existing?.fatMg?.let(Energy::gramsInput) ?: "") }
    var carb by rememberSaveable { mutableStateOf(existing?.carbMg?.let(Energy::gramsInput) ?: "") }
    var sodium by rememberSaveable { mutableStateOf(existing?.sodiumMg?.toString() ?: "") }
    var day by rememberSaveable { mutableStateOf(existing?.date ?: date.toString()) }
    // The optional nutrients, folded away until asked for or already filled in; they fold up again.
    var nutrients by rememberSaveable { mutableStateOf(existing?.let { hasNutrients(it) } ?: false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    // The recent foods past the first two rows, unfolded.
    var recentOpen by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(saving) {
        if (saving) {
            delay(650)
            saving = false
        }
    }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = cs.secondary
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun dismissSmoothly() {
        scope.launch { sheetState.hide() }.invokeOnCompletion { if (!sheetState.isVisible) onDismiss() }
    }

    val amountFocus = remember { FocusRequester() }
    // Bumped by picking something eaten before: the amount takes the focus, ready to change.
    var filled by remember { mutableIntStateOf(0) }
    LaunchedEffect(filled) { if (filled > 0 && labelled) runCatching { amountFocus.requestFocus() } }

    fun fill(e: FoodEntry) {
        labelled = e.unit in FoodUnit.labelUnits
        name = e.name.orEmpty()
        if (labelled) {
            per = e.per.toString()
            unit = e.unit!!
            amount = e.amount.toString()
        }
        halves = Energy.servingHalves(e)
        kj = e.inKj
        energy = Energy.energyInput(e.energyCal, e.inKj)
        protein = e.proteinMg?.let(Energy::gramsInput) ?: ""
        fat = e.fatMg?.let(Energy::gramsInput) ?: ""
        carb = e.carbMg?.let(Energy::gramsInput) ?: ""
        sodium = e.sodiumMg?.toString() ?: ""
        nutrients = hasNutrients(e)
        filled++
    }

    // ------------------------------------------------------------ what the fields say
    fun bad(text: String, parsed: Any?) = text.isNotBlank() && parsed == null
    val perV = Energy.parseAmount(per)?.takeIf { it in 1..Energy.PER_MAX }
    val amountV = Energy.parseAmount(amount)?.takeIf { it in 1..Energy.AMOUNT_MAX }
    val proteinV = Energy.parseGrams(protein)
    val fatV = Energy.parseGrams(fat)
    val carbV = Energy.parseGrams(carb)
    val sodiumV = Energy.parseMilligrams(sodium)
    val typed = Energy.parseEnergy(energy, kj)
    val atwater = if (proteinV != null && fatV != null && carbV != null) Energy.atwaterCal(proteinV, fatV, carbV) else null
    val energyCal = if (energy.isBlank()) atwater else typed
    val fieldError = bad(energy, typed) || bad(protein, proteinV) || bad(fat, fatV) || bad(carb, carbV) || bad(sodium, sodiumV) ||
        (labelled && (bad(per, perV) || bad(amount, amountV)))
    // One portion is stored as no count at all, as before portions could be counted.
    val counted = !labelled && halves != Energy.SERVING_PER
    val entry = energyCal?.takeIf { !fieldError && (!labelled || (perV != null && amountV != null)) }?.let {
        FoodEntry(
            id = existing?.id ?: "", date = day, eatenAt = 0, name = name.trim().takeIf { n -> n.isNotEmpty() },
            per = if (labelled) perV else if (counted) Energy.SERVING_PER else null,
            amount = if (labelled) amountV else if (counted) halves else null,
            unit = if (labelled) unit else if (counted) FoodUnit.SERVING else null,
            energyCal = it, inKj = kj, proteinMg = proteinV, fatMg = fatV, carbMg = carbV, sodiumMg = sodiumV,
            createdAt = 0, updatedAt = 0,
        )
    }
    val rule = entry?.let { e -> runCatching { FoodRepository.check(e) }.exceptionOrNull()?.let { (it as? LedgerException)?.message ?: "数字不对" } }
    val ready = entry != null && rule == null && !saving
    val cardBg = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.62f) else cs.surfaceContainerLowest
    val cardBorder = cs.outlineVariant.copy(alpha = if (dark) 0.42f else 0.52f)
    val dateFormatted = dayLabel(day).let { if (it.contains("月")) it else "$it · ${LocalDate.parse(day).monthValue}月${LocalDate.parse(day).dayOfMonth}日" }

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
            // Refined ambient header with dual-tone badge and glass icon actions.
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
                    Icon(Icons.Outlined.Restaurant, null, tint = accent, modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        if (existing == null) "记一笔饮食" else "编辑饮食",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (labelled) "照包装营养表填，自动按份量换算" else "直接估热量，或按营养表换算",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (existing != null) {
                    SheetCircleButton(Icons.Outlined.Delete, "删除", tint = cs.error) { onDelete(existing) }
                }
                SheetCircleButton(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant, onClick = ::dismissSmoothly)
            }

            // Always-visible Hero Energy Card: live animated kcal + date switcher + formula & macro pills.
            Box(Modifier.appear(0)) {
                FoodHeroCard(
                    entry = entry,
                    typed = typed,
                    atwater = atwater,
                    kj = kj,
                    energyBlank = energy.isBlank(),
                    rule = rule,
                    dateLabel = dateFormatted,
                    onPickDate = { picking = true },
                )
            }

            // Recent foods quick-fill card.
            if (existing == null && recent.isNotEmpty()) {
                val q = name.trim()
                val matches = if (q.isEmpty()) recent else recent.filter { it.name.orEmpty().contains(q, ignoreCase = true) }
                if (matches.isNotEmpty()) {
                    Box(Modifier.appear(1)) {
                        BoxWithConstraints(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .border(0.65.dp, cardBorder, RoundedCornerShape(18.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            val cols = if (maxWidth / LocalDensity.current.fontScale >= 285.dp) 3 else 2
                            val foldedLimit = cols * 2
                            val folded = q.isEmpty() && !recentOpen && matches.size > foldedLimit
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        if (q.isEmpty()) "最近吃过 · 点一下填好" else "最近吃过里有 ${matches.size} 项「$q」",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (q.isEmpty()) cs.onSurfaceVariant else accent,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (q.isEmpty() && matches.size > foldedLimit) {
                                        Text(
                                            if (recentOpen) "收起" else "展开全部",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = accent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .background(accent.copy(alpha = if (dark) 0.20f else 0.11f))
                                                .clickable { recentOpen = !recentOpen }
                                                .padding(horizontal = 10.dp, vertical = 3.5.dp),
                                        )
                                    }
                                }
                                RecentGrid(
                                    items = if (folded) matches.take(foldedLimit) else matches,
                                    columns = cols,
                                    highlighted = q.isNotEmpty(),
                                    onPick = ::fill,
                                )
                            }
                        }
                    }
                }
            }

            // Core input card: name, mode switch, energy/unit, serving stepper or package weight.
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(Energy.NAME_MAX) },
                    label = { Text("名称（可选）") },
                    placeholder = { Text("食物名称（可选，如 拿铁、水煮蛋）") },
                    trailingIcon = if (name.isNotEmpty()) {
                        {
                            Box(
                                Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .clickable { name = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Default.Close, "清空名称", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                // A portion is usually guessed in kcal, labels give kJ: an empty energy field follows the mode.
                SegmentedControl(
                    listOf(false, true),
                    labelled,
                    { if (it) "按包装换算" else "填热量" },
                    { labelled = it; if (energy.isBlank()) kj = it },
                )
                AnimatedVisibility(
                    labelled,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NumberField(per, { per = it }, "每", unit.label, bad(per, perV), Modifier.weight(1f), integer = true, unitInLabel = false)
                        SegmentedControl(
                            FoodUnit.labelUnits, unit, { it.label }, { unit = it },
                            Modifier.padding(top = 8.dp).width(114.dp),
                            style = SegmentStyle.SOFT,
                            height = 42.dp,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val what = when {
                        labelled -> "能量"
                        halves == Energy.SERVING_PER -> "热量"
                        else -> "每份热量"
                    }
                    NumberField(energy, { energy = it }, what, if (kj) "kJ" else "kcal", bad(energy, typed), Modifier.weight(1f), last = !labelled)
                    SegmentedControl(
                        listOf(true, false), kj, { if (it) "kJ" else "kcal" }, { kj = it },
                        Modifier.padding(top = 8.dp).width(114.dp),
                        style = SegmentStyle.SOFT,
                        height = 42.dp,
                    )
                }
                if (labelled) {
                    NumberField(
                        amount, { amount = it }, "吃了多少", unit.label, bad(amount, amountV),
                        Modifier.fillMaxWidth().focusRequester(amountFocus), integer = true, last = true,
                    )
                } else {
                    ServingStepper(halves) { halves = it }
                }
            }

            // Optional nutrients drawer card.
            Column(
                Modifier
                    .appear(3)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(cardBg)
                    .border(0.65.dp, cardBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NutrientsToggle(open = nutrients, filled = listOf(protein, fat, carb, sodium).count { it.isNotBlank() }) { nutrients = !nutrients }
                AnimatedVisibility(
                    nutrients,
                    enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                    exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumberField(protein, { protein = it }, "蛋白质", "g", bad(protein, proteinV), Modifier.weight(1f))
                            NumberField(fat, { fat = it }, "脂肪", "g", bad(fat, fatV), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NumberField(carb, { carb = it }, "碳水", "g", bad(carb, carbV), Modifier.weight(1f))
                            NumberField(sodium, { sodium = it }, "钠", "mg", bad(sodium, sodiumV), Modifier.weight(1f), integer = true, last = true)
                        }
                    }
                }
            }

            // Polished full-pill CTA button.
            val saveSource = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    val e = entry ?: return@Button
                    if (saving) return@Button
                    saving = true
                    onSave(FoodDraft(existing?.id, LocalDate.parse(day), e.name, e.per, e.amount, e.unit, e.energyCal, e.inKj, e.proteinMg, e.fatMg, e.carbMg, e.sodiumMg))
                },
                enabled = ready,
                shape = RoundedCornerShape(50),
                interactionSource = saveSource,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = cs.onSecondary,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).pressScale(saveSource, 0.98f),
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    entry?.takeIf { rule == null }?.let { "保存 · ${Energy.kcal(Energy.energyOf(it))} kcal" } ?: "保存",
                    style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
    if (picking) {
        DatePickDialog(
            initial = LocalDate.parse(day),
            maxDate = today,
            onDismiss = { picking = false },
            onPick = { day = it.toString(); picking = false },
        )
    }
}

@Composable
private fun FoodHeroCard(
    entry: FoodEntry?,
    typed: Long?,
    atwater: Long?,
    kj: Boolean,
    energyBlank: Boolean,
    rule: String?,
    dateLabel: String,
    onPickDate: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = cs.secondary
    val totalCal = entry?.let { Energy.energyOf(it) } ?: 0L
    val shownCal = animatedCents(totalCal, durationMs = 260)
    val shape = RoundedCornerShape(20.dp)
    val bgBrush = Brush.linearGradient(
        listOf(
            accent.copy(alpha = if (dark) 0.22f else 0.13f),
            cs.primary.copy(alpha = if (dark) 0.10f else 0.05f),
        ),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgBrush)
            .border(0.75.dp, accent.copy(alpha = if (dark) 0.36f else 0.24f), shape)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.LocalFireDepartment, null, tint = accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                "预计摄入",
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
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                if (entry != null) Energy.kcal(shownCal) else "0",
                style = MaterialTheme.typography.headlineMedium.merge(NumberStyle),
                fontWeight = FontWeight.Bold,
                color = if (entry != null) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.45f),
            )
            Text(
                " kcal",
                style = MaterialTheme.typography.titleSmall,
                color = if (entry != null) accent else cs.onSurfaceVariant.copy(alpha = 0.55f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp),
            )
        }
        if (entry != null) {
            val how = buildList {
                val serving = entry.unit == FoodUnit.SERVING
                val base = when {
                    serving -> "每份 "
                    entry.per != null && entry.unit != null -> "每 ${entry.per} ${entry.unit.label} "
                    else -> "这一份 "
                }
                when {
                    energyBlank -> add(base + "按营养素估算 ${Energy.energyInput(entry.energyCal, false)} kcal")
                    kj && typed != null -> add(base + "${Energy.energyInput(typed, true)} kJ = ${Energy.energyInput(typed, false)} kcal")
                    entry.per != null -> add(base + "${Energy.energyInput(entry.energyCal, false)} kcal")
                }
                if (serving) {
                    add("吃了 ${Energy.servings(Energy.servingHalves(entry))} 份")
                } else if (entry.per != null && entry.amount != null && entry.unit != null) {
                    add("吃了 ${entry.amount} ${entry.unit.label}，是它的 ${ratio(entry.amount, entry.per)} 倍")
                }
            }
            if (how.isNotEmpty()) {
                Text(how.joinToString(" · "), style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.onSurfaceVariant)
            }
            val nutrients = listOfNotNull(
                Energy.proteinOf(entry)?.let { ("蛋白质 ${Energy.grams(it)} g") to cs.primary },
                Energy.fatOf(entry)?.let { ("脂肪 ${Energy.grams(it)} g") to cs.secondary },
                Energy.carbOf(entry)?.let { ("碳水 ${Energy.grams(it)} g") to cs.tertiary },
                Energy.sodiumOf(entry)?.let { ("钠 ${Energy.milligrams(it)} mg") to cs.onSurfaceVariant },
            )
            if (nutrients.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    nutrients.forEach { (text, tone) ->
                        Text(
                            text,
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            color = tone,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tone.copy(alpha = if (dark) 0.20f else 0.12f))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            if (typed != null && atwater != null && Energy.disagrees(typed, atwater)) {
                Text(
                    "按营养素推算约 ${Energy.energyInput(atwater, false)} kcal，和填的能量相差较大，看看单位（kJ / kcal）或数字",
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            rule?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = cs.error) }
        } else {
            Text(
                "填好热量或点选最近吃过，实时换算今日摄入",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant.copy(alpha = 0.80f),
            )
        }
    }
}

@Composable
internal fun SheetCircleButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(38.dp)
            .pressScale(source, 0.92f)
            .clip(CircleShape)
            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.06f))
            .border(0.6.dp, cs.outlineVariant.copy(alpha = 0.45f), CircleShape)
            .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = tint, modifier = Modifier.size(18.dp))
    }
}

/**
 * How many portions, on a frosted pill bar like the fields: − and + a whole portion at a time,
 * plus quick half-serving preset pills underneath.
 */
@Composable
private fun ServingStepper(halves: Int, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val one = Energy.SERVING_PER
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f))
                .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.52f), RoundedCornerShape(14.dp))
                .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("吃了几份", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
            StepButton(Icons.Default.Remove, "少一份", enabled = halves > 1) { onChange(if (halves > one) halves - one else 1) }
            Text(
                Energy.servings(halves),
                style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(48.dp).semantics { contentDescription = "${Energy.servings(halves)} 份" },
            )
            StepButton(Icons.Default.Add, "多一份", enabled = halves < Energy.SERVINGS_MAX_HALVES) { onChange(if (halves < one) one else halves + one) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "0.5份", 2 to "1份", 3 to "1.5份", 4 to "2份").forEach { (preset, label) ->
                val active = halves == preset
                val source = remember { MutableInteractionSource() }
                val bg by animateColorAsState(
                    if (active) cs.secondary.copy(alpha = if (dark) 0.24f else 0.14f)
                    else cs.onSurface.copy(alpha = if (dark) 0.055f else 0.035f),
                    tween(Motion.SHORT),
                    label = "servingChipBg",
                )
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 34.dp)
                        .pressScale(source, 0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(bg)
                        .border(
                            0.65.dp,
                            if (active) cs.secondary.copy(alpha = 0.52f) else cs.outlineVariant.copy(alpha = 0.48f),
                            RoundedCornerShape(50),
                        )
                        .clickable(interactionSource = source, indication = LocalIndication.current) { onChange(preset) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = if (active) cs.secondary else cs.onSurfaceVariant,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(40.dp)
            .pressScale(source, 0.90f)
            .clip(CircleShape)
            .background(cs.secondary.copy(alpha = if (enabled) 0.15f else 0.05f))
            .clickable(enabled = enabled, role = Role.Button, interactionSource = source, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (enabled) cs.secondary else cs.outline.copy(alpha = 0.45f), modifier = Modifier.size(19.dp))
    }
}

/** The fold over the nutrients: a quiet tinted bar saying what is in it, the chevron turning. */
@Composable
private fun NutrientsToggle(open: Boolean, filled: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(Motion.SHORT), label = "nutrients")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("营养素", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
        if (filled > 0) {
            Spacer(Modifier.width(8.dp))
            Text(
                "已填 $filled 项",
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = cs.secondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(cs.secondary.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                "蛋白质 · 脂肪 · 碳水 · 钠，可选",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        }
        Icon(Icons.Default.ExpandMore, if (open) "收起营养素" else "展开营养素", tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp).rotate(turn))
    }
}

@Composable
private fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    unit: String,
    error: Boolean,
    modifier: Modifier,
    integer: Boolean = false,
    last: Boolean = false,
    unitInLabel: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        // The unit goes in the label, which shows while the field is empty; a suffix would not.
        label = { Text(if (unitInLabel) "$label $unit" else label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = if (unitInLabel) null else { { Text(unit, style = MaterialTheme.typography.bodyMedium) } },
        singleLine = true,
        isError = error,
        supportingText = if (error) ({ Text(if (integer) "请输入有效整数" else "请检查数值") }) else null,
        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
        keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal, imeAction = if (last) ImeAction.Done else ImeAction.Next),
        modifier = modifier,
        shape = FieldShape,
        colors = glassFieldColors(),
    )
}

/**
 * Things eaten before in responsive 2- or 3-column rows of equal cells, so names never crush on
 * narrow or high-font-scale screens.
 */
@Composable
private fun RecentGrid(items: List<FoodEntry>, columns: Int, highlighted: Boolean, onPick: (FoodEntry) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                row.forEach { e -> RecentCell(e, highlighted, Modifier.weight(1f)) { onPick(e) } }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Something eaten before: its name over its kcal badge, on a frosted warm tile. */
@Composable
private fun RecentCell(e: FoodEntry, highlighted: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = cs.secondary.copy(alpha = when {
        highlighted && dark -> 0.22f
        highlighted -> 0.14f
        dark -> 0.13f
        else -> 0.08f
    })
    val rim = cs.secondary.copy(alpha = if (highlighted) 0.45f else if (dark) 0.28f else 0.20f)
    Column(
        modifier
            .pressScale(source, 0.96f)
            .clip(RoundedCornerShape(13.dp))
            .background(fill)
            .border(0.65.dp, rim, RoundedCornerShape(13.dp))
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(e.name.orEmpty(), style = MaterialTheme.typography.labelLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            Energy.kcal(Energy.energyOf(e)) + " kcal",
            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
            color = cs.secondary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private fun hasNutrients(e: FoodEntry) = e.proteinMg != null || e.fatMg != null || e.carbMg != null || e.sodiumMg != null

/** 500 / 100 -> "5", 250 / 100 -> "2.5", 30 / 45 -> "0.67". */
private fun ratio(amount: Int, per: Int): String =
    java.math.BigDecimal(amount).divide(java.math.BigDecimal(per), 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
