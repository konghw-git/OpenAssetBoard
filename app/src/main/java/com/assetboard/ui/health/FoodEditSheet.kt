package com.assetboard.ui.health

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodEntry
import com.assetboard.data.FoodRepository
import com.assetboard.data.FoodUnit
import com.assetboard.domain.AppClock
import com.assetboard.domain.LedgerException
import com.assetboard.domain.health.Energy
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.SegmentStyle
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.animatedCents
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Streamlined food recording sheet built around logging what was eaten first:
 * - Recording just the food name works immediately with calories left empty (can be added later);
 * - Recording just calories (quick estimate or package label conversion) also works directly;
 * - Compact single-screen layout without an oversized empty calorie hero card.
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
    onSaveAgain: ((FoodDraft, () -> Unit) -> Unit)? = null,
) {
    val container = LocalContainer.current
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
    // Only leave blank when calories were genuinely unrecorded; an explicit 0-kcal drink echoes "0".
    val initialEnergy = existing?.takeUnless { Energy.isUnrecordedEnergy(it) }
        ?.let { Energy.energyInput(it.energyCal, it.inKj) } ?: ""
    var energy by rememberSaveable { mutableStateOf(initialEnergy) }
    var protein by rememberSaveable { mutableStateOf(existing?.proteinMg?.let(Energy::gramsInput) ?: "") }
    var fat by rememberSaveable { mutableStateOf(existing?.fatMg?.let(Energy::gramsInput) ?: "") }
    var carb by rememberSaveable { mutableStateOf(existing?.carbMg?.let(Energy::gramsInput) ?: "") }
    var sodium by rememberSaveable { mutableStateOf(existing?.sodiumMg?.toString() ?: "") }
    var day by rememberSaveable { mutableStateOf(existing?.date ?: date.toString()) }
    var nutrients by rememberSaveable { mutableStateOf(existing?.let { hasNutrients(it) } ?: false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var recentOpen by rememberSaveable { mutableStateOf(false) }
    var savedCount by rememberSaveable { mutableIntStateOf(0) }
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
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val amountFocus = remember { FocusRequester() }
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
        energy = if (!Energy.isUnrecordedEnergy(e)) Energy.energyInput(e.energyCal, e.inKj) else ""
        protein = e.proteinMg?.let(Energy::gramsInput) ?: ""
        fat = e.fatMg?.let(Energy::gramsInput) ?: ""
        carb = e.carbMg?.let(Energy::gramsInput) ?: ""
        sodium = e.sodiumMg?.toString() ?: ""
        nutrients = hasNutrients(e)
        filled++
    }

    // ------------------------------------------------------------ validation & live preview
    fun bad(text: String, parsed: Any?) = text.isNotBlank() && parsed == null
    val hasName = name.trim().isNotEmpty()
    val perV = Energy.parseAmount(per)?.takeIf { it in 1..Energy.PER_MAX }
    val amountV = Energy.parseAmount(amount)?.takeIf { it in 1..Energy.AMOUNT_MAX }
    val proteinV = Energy.parseGrams(protein)
    val fatV = Energy.parseGrams(fat)
    val carbV = Energy.parseGrams(carb)
    val sodiumV = Energy.parseMilligrams(sodium)
    val typed = Energy.parseEnergy(energy, kj)
    val atwater = if (proteinV != null && fatV != null && carbV != null) Energy.atwaterCal(proteinV, fatV, carbV) else null
    val explicitEnergyCal = if (energy.isBlank()) atwater else typed
    val hasExplicitEnergy = explicitEnergyCal != null
    val energyUnrecorded = !hasExplicitEnergy
    val resolvedEnergyCal = when {
        explicitEnergyCal != null -> explicitEnergyCal
        !labelled && hasName -> 0L
        else -> null
    }
    val fieldError = bad(energy, typed) || bad(protein, proteinV) || bad(fat, fatV) || bad(carb, carbV) || bad(sodium, sodiumV) ||
        (labelled && (bad(per, perV) || bad(amount, amountV)))
    val counted = !labelled && halves != Energy.SERVING_PER
    val entry = resolvedEnergyCal?.takeIf { !fieldError && (!labelled || (perV != null && amountV != null)) }?.let {
        FoodEntry(
            id = existing?.id ?: "", date = day, eatenAt = 0, name = name.trim().takeIf { n -> n.isNotEmpty() },
            per = if (labelled) perV else if (counted) Energy.SERVING_PER else null,
            amount = if (labelled) amountV else if (counted) halves else null,
            unit = if (labelled) unit else if (counted) FoodUnit.SERVING else null,
            energyCal = it, energyUnrecorded = energyUnrecorded, inKj = kj,
            proteinMg = proteinV, fatMg = fatV, carbMg = carbV, sodiumMg = sodiumV,
            createdAt = 0, updatedAt = 0,
        )
    }
    val rule = entry?.let { e ->
        runCatching { FoodRepository.check(e) }.exceptionOrNull()?.let { (it as? LedgerException)?.message ?: "数字不对" }
    }
    val ready = entry != null && rule == null && !saving
    val parsedDay = LocalDate.parse(day)
    val dateFormatted = dayLabel(day).let { if (it.contains("月")) it else "$it · ${parsedDay.monthValue}/${parsedDay.dayOfMonth}" }
    val showLivePreview = (entry != null && (hasExplicitEnergy || hasNutrients(entry))) || rule != null

    GlassSheet(onDismissRequest = onDismiss, sheetState = sheetState, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Compact single-line header with integrated date pill and >=48dp glass actions.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accent.copy(alpha = if (dark) 0.28f else 0.18f),
                                    accent.copy(alpha = if (dark) 0.12f else 0.07f),
                                ),
                            ),
                        )
                        .border(0.7.dp, accent.copy(alpha = if (dark) 0.40f else 0.26f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.Restaurant, null, tint = accent, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    if (existing == null) "记一笔饮食" else "编辑饮食",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (savedCount > 0) {
                    Text(
                        "已记 $savedCount 笔",
                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = if (dark) 0.20f else 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                val dateSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clickable(interactionSource = dateSource, indication = null, role = Role.Button) { picking = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier
                            .pressScale(dateSource, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = if (dark) 0.18f else 0.10f))
                            .border(0.6.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.CalendarMonth, null, tint = accent, modifier = Modifier.size(13.dp))
                        Text(
                            dateFormatted,
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            fontWeight = FontWeight.Medium,
                            color = cs.onSurface,
                            maxLines = 1,
                        )
                    }
                }
                if (existing != null) {
                    SheetCircleButton(Icons.Outlined.Delete, "删除", tint = cs.error) {
                        onDelete(existing)
                    }
                }
                SheetCloseButton(onClick = dismiss)
            }

            // Primary input: what was eaten (first text field, sufficient on its own to save).
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(Energy.NAME_MAX) },
                label = { Text("吃了什么") },
                placeholder = { Text("如 擀面皮、拿铁、水煮蛋（不填热量也能记）") },
                trailingIcon = if (name.isNotEmpty()) {
                    {
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { name = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Default.Close, "清空名称", tint = cs.onSurfaceVariant, modifier = Modifier.size(17.dp))
                        }
                    }
                } else null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = FieldShape,
                colors = glassFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )

            // Compact recent-foods pill strip.
            if (existing == null && recent.isNotEmpty()) {
                val q = name.trim()
                val matches = if (q.isEmpty()) recent else recent.filter { it.name.orEmpty().contains(q, ignoreCase = true) }
                if (matches.isNotEmpty()) {
                    val foldedLimit = 6
                    val folded = q.isEmpty() && !recentOpen && matches.size > foldedLimit
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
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
                                val toggleSource = remember { MutableInteractionSource() }
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clickable(
                                            interactionSource = toggleSource,
                                            indication = null,
                                            role = Role.Button,
                                        ) { recentOpen = !recentOpen },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        if (recentOpen) "收起" else "展开全部",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = accent,
                                        modifier = Modifier
                                            .pressScale(toggleSource, 0.95f)
                                            .clip(RoundedCornerShape(50))
                                            .background(accent.copy(alpha = if (dark) 0.18f else 0.10f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp),
                        ) {
                            (if (folded) matches.take(foldedLimit) else matches).forEach { item ->
                                RecentPill(item, highlighted = q.isNotEmpty()) { fill(item) }
                            }
                        }
                    }
                }
            }

            // Unified compact optional calories, portions, and nutrients card.
            SheetGroupCard(contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.LocalFireDepartment, null, tint = accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "热量 · 可选",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurface,
                                maxLines = 1,
                            )
                        }
                        SegmentedControl(
                            listOf(false, true),
                            labelled,
                            { if (it) "按包装换算" else "填热量" },
                            { labelled = it; if (energy.isBlank()) kj = it },
                            modifier = Modifier.width(178.dp),
                            style = SegmentStyle.SOFT,
                            height = 34.dp,
                        )
                    }

                    AnimatedVisibility(
                        labelled,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumberField(per, { per = it }, "每", unit.label, bad(per, perV), Modifier.weight(1f), integer = true, unitInLabel = false)
                            SegmentedControl(
                                FoodUnit.labelUnits, unit, { it.label }, { unit = it },
                                Modifier.padding(top = 8.dp).width(104.dp),
                                style = SegmentStyle.SOFT,
                                height = 42.dp,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val what = when {
                            labelled -> "能量"
                            halves == Energy.SERVING_PER -> "热量"
                            else -> "每份热量"
                        }
                        NumberField(energy, { energy = it }, what, if (kj) "kJ" else "kcal", bad(energy, typed), Modifier.weight(1f), last = !labelled)
                        SegmentedControl(
                            listOf(true, false), kj, { if (it) "kJ" else "kcal" }, { kj = it },
                            Modifier.padding(top = 8.dp).width(104.dp),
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
                        CompactServingRow(halves) { halves = it }
                    }

                    // Inline live calculation strip: only unfolds when calories or nutrients are filled.
                    AnimatedVisibility(
                        showLivePreview,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        LiveCalorieStrip(
                            entry = entry,
                            typed = typed,
                            atwater = atwater,
                            kj = kj,
                            energyBlank = energy.isBlank(),
                            rule = rule,
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant.copy(alpha = 0.45f))

                    NutrientsToggle(open = nutrients, filled = listOf(protein, fat, carb, sodium).count { it.isNotBlank() }) {
                        nutrients = !nutrients
                    }
                    AnimatedVisibility(
                        nutrients,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumberField(protein, { protein = it }, "蛋白质", "g", bad(protein, proteinV), Modifier.weight(1f))
                                NumberField(fat, { fat = it }, "脂肪", "g", bad(fat, fatV), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumberField(carb, { carb = it }, "碳水", "g", bad(carb, carbV), Modifier.weight(1f))
                                NumberField(sodium, { sodium = it }, "钠", "mg", bad(sodium, sodiumV), Modifier.weight(1f), integer = true, last = true)
                            }
                        }
                    }
                }
            }

            fun buildDraft(e: FoodEntry) = FoodDraft(
                id = existing?.id,
                date = LocalDate.parse(day),
                name = e.name,
                per = e.per,
                amount = e.amount,
                unit = e.unit,
                energyCal = if (hasExplicitEnergy) e.energyCal else 0L,
                inKj = e.inKj,
                proteinMg = e.proteinMg,
                fatMg = e.fatMg,
                carbMg = e.carbMg,
                sodiumMg = e.sodiumMg,
                energyUnrecorded = !hasExplicitEnergy,
            )

            fun resetForNext() {
                labelled = false
                name = ""
                per = "100"
                amount = ""
                halves = Energy.SERVING_PER
                energy = ""
                protein = ""
                fat = ""
                carb = ""
                sodium = ""
                nutrients = false
                saving = false
                savedCount++
            }

            // Full-pill primary CTA (with left-hand "再记一笔" when creating), visible in the first viewport.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (existing == null) {
                    val againSource = remember { MutableInteractionSource() }
                    OutlinedButton(
                        onClick = {
                            val e = entry ?: return@OutlinedButton
                            if (saving) return@OutlinedButton
                            saving = true
                            val draft = buildDraft(e)
                            if (onSaveAgain != null) {
                                onSaveAgain(draft, ::resetForNext)
                            } else {
                                scope.launch(container.gate.bound()) {
                                    runCatching { container.food.save(draft) }
                                        .onSuccess { resetForNext() }
                                        .onFailure { saving = false }
                                }
                            }
                        },
                        enabled = ready,
                        shape = RoundedCornerShape(50),
                        interactionSource = againSource,
                        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = if (ready) 0.55f else 0.25f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
                        modifier = Modifier.heightIn(min = 50.dp).pressScale(againSource, 0.98f),
                    ) {
                        Text(
                            "再记一笔",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        val e = entry ?: return@Button
                        if (saving) return@Button
                        saving = true
                        onSave(buildDraft(e))
                    },
                    enabled = ready,
                    shape = RoundedCornerShape(50),
                    interactionSource = saveSource,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accent,
                        contentColor = cs.onSecondary,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 50.dp).pressScale(saveSource, 0.98f),
                ) {
                    Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    val ctaLabel = if (entry != null && rule == null && hasExplicitEnergy) {
                        "保存 · ${amount(Energy.kcal(Energy.energyOf(entry)))} kcal"
                    } else {
                        "保存"
                    }
                    Text(
                        ctaLabel,
                        style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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

/** Compact live conversion strip shown only once calories, nutrients, or a rule warning exist. */
@Composable
private fun LiveCalorieStrip(
    entry: FoodEntry?,
    typed: Long?,
    atwater: Long?,
    kj: Boolean,
    energyBlank: Boolean,
    rule: String?,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val accent = cs.secondary
    val totalCal = entry?.let { Energy.energyOf(it) } ?: 0L
    val shownCal = animatedCents(totalCal, durationMs = 220)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = if (dark) 0.14f else 0.08f))
            .border(0.6.dp, accent.copy(alpha = if (dark) 0.28f else 0.18f), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (entry != null) {
            val hidden = LocalHideAmounts.current
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("预计摄入", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(
                    "${amount(Energy.kcal(if (hidden) totalCal else shownCal))} kcal",
                    style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            val how = buildList {
                val serving = entry.unit == FoodUnit.SERVING
                val base = when {
                    serving -> "每份 "
                    entry.per != null && entry.unit != null -> "每 ${amount(entry.per.toString())} ${entry.unit.label} "
                    else -> "这一份 "
                }
                when {
                    energyBlank && atwater != null -> add(base + "按营养素估算 ${amount(Energy.energyInput(entry.energyCal, false))} kcal")
                    kj && typed != null -> add(base + "${amount(Energy.energyInput(typed, true))} kJ = ${amount(Energy.energyInput(typed, false))} kcal")
                    entry.per != null && entry.energyCal > 0L -> add(base + "${amount(Energy.energyInput(entry.energyCal, false))} kcal")
                }
                if (serving) {
                    add("共 ${Energy.servings(Energy.servingHalves(entry))} 份")
                } else if (entry.per != null && entry.amount != null && entry.unit != null) {
                    add("吃了 ${amount(entry.amount.toString())} ${entry.unit.label}（${amount(ratio(entry.amount, entry.per))} 倍）")
                }
            }
            if (how.isNotEmpty()) {
                Text(how.joinToString(" · "), style = MaterialTheme.typography.labelSmall.merge(NumberStyle), color = cs.onSurfaceVariant)
            }
            val macroPills = listOfNotNull(
                Energy.proteinOf(entry)?.let { "蛋白质 ${amount(Energy.grams(it))} g" to cs.primary },
                Energy.fatOf(entry)?.let { "脂肪 ${amount(Energy.grams(it))} g" to cs.secondary },
                Energy.carbOf(entry)?.let { "碳水 ${amount(Energy.grams(it))} g" to cs.tertiary },
                Energy.sodiumOf(entry)?.let { "钠 ${amount(Energy.milligrams(it))} mg" to cs.onSurfaceVariant },
            )
            if (macroPills.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    macroPills.forEach { (text, tone) ->
                        Text(
                            text,
                            style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                            color = tone,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(tone.copy(alpha = if (dark) 0.18f else 0.11f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (typed != null && atwater != null && Energy.disagrees(typed, atwater)) {
                Text(
                    "按营养素推算约 ${amount(Energy.energyInput(atwater, false))} kcal，请核对单位（kJ / kcal）或数字",
                    style = MaterialTheme.typography.labelSmall,
                    color = accent,
                )
            }
        }
        rule?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = cs.error) }
    }
}

/** 48dp touch-target circular button housing a 34dp micro-glass circle for sheet header actions. */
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
    val fill = if (dark) Color(0x1CFFFFFF) else cs.onSurface.copy(alpha = 0.055f)
    val border = if (dark) Color(0x26FFFFFF) else cs.outlineVariant.copy(alpha = 0.58f)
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
            Icon(icon, description, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

/** Single-line compact serving stepper with >=48dp touch targets and one-tap 0.5 portion toggle. */
@Composable
private fun CompactServingRow(halves: Int, onChange: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val one = Energy.SERVING_PER
    val isHalf = halves == 1
    val halfSource = remember { MutableInteractionSource() }
    val reducedMotion = rememberReducedMotion()
    val halfBg by animateColorAsState(
        targetValue = if (isHalf) cs.secondary.copy(alpha = if (dark) 0.24f else 0.14f)
        else cs.onSurface.copy(alpha = if (dark) 0.06f else 0.04f),
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "halfServingBg",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(cs.onSurface.copy(alpha = if (dark) 0.055f else 0.032f))
            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.48f), RoundedCornerShape(13.dp))
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            "吃了几份",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier
                .heightIn(min = 48.dp)
                .clickable(interactionSource = halfSource, indication = null, role = Role.Button) {
                    onChange(if (isHalf) one else 1)
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .pressScale(halfSource, 0.94f)
                    .clip(RoundedCornerShape(50))
                    .background(halfBg)
                    .border(
                        0.6.dp,
                        if (isHalf) cs.secondary.copy(alpha = 0.52f) else cs.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(50),
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "0.5份",
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = if (isHalf) cs.secondary else cs.onSurfaceVariant,
                    fontWeight = if (isHalf) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
        StepButton(Icons.Default.Remove, "少一份", enabled = halves > 1) {
            onChange(if (halves > one) halves - one else 1)
        }
        Text(
            Energy.servings(halves),
            style = MaterialTheme.typography.titleSmall.merge(NumberStyle),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(32.dp).semantics { contentDescription = "${Energy.servings(halves)} 份" },
        )
        StepButton(Icons.Default.Add, "多一份", enabled = halves < Energy.SERVINGS_MAX_HALVES) {
            onChange(if (halves < one) one else halves + one)
        }
    }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = source,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .pressScale(source, 0.90f)
                .clip(CircleShape)
                .background(cs.secondary.copy(alpha = if (enabled) 0.16f else 0.05f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = if (enabled) cs.secondary else cs.outline.copy(alpha = 0.45f), modifier = Modifier.size(17.dp))
        }
    }
}

@Composable
private fun NutrientsToggle(open: Boolean, filled: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val turn by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else Motion.soft(),
        label = "nutrients",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("营养素", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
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
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        }
        Icon(
            Icons.Default.ExpandMore,
            if (open) "收起营养素" else "展开营养素",
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(19.dp).rotate(turn),
        )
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
        label = { Text(if (unitInLabel) "$label $unit" else label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        suffix = if (unitInLabel) null else { { Text(unit, style = MaterialTheme.typography.bodyMedium) } },
        singleLine = true,
        isError = error,
        supportingText = if (error) ({ Text(if (integer) "请输入有效整数" else "请检查数值") }) else null,
        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal,
            imeAction = if (last) ImeAction.Done else ImeAction.Next,
        ),
        modifier = modifier,
        shape = FieldShape,
        colors = glassFieldColors(),
    )
}

/** Compact single-line recent food pill: name + optional kcal badge (omitted when logged without calories). */
@Composable
private fun RecentPill(e: FoodEntry, highlighted: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val source = remember { MutableInteractionSource() }
    val fill = cs.secondary.copy(
        alpha = when {
            highlighted && dark -> 0.22f
            highlighted -> 0.14f
            dark -> 0.13f
            else -> 0.08f
        },
    )
    val rim = cs.secondary.copy(alpha = if (highlighted) 0.45f else if (dark) 0.28f else 0.20f)
    val kcal = Energy.energyOf(e)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(
                interactionSource = source,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .pressScale(source, 0.96f)
                .clip(RoundedCornerShape(50))
                .background(fill)
                .border(0.65.dp, rim, RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                e.name.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!Energy.isUnrecordedEnergy(e)) {
                Text(
                    "${amount(Energy.kcal(kcal))} kcal",
                    style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                    color = cs.secondary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun hasNutrients(e: FoodEntry) = e.proteinMg != null || e.fatMg != null || e.carbMg != null || e.sodiumMg != null

/** 500 / 100 -> "5", 250 / 100 -> "2.5", 30 / 45 -> "0.67". */
private fun ratio(amount: Int, per: Int): String =
    BigDecimal(amount).divide(BigDecimal(per), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
