package com.assetboard.ui.components

import com.assetboard.domain.AppClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.assetboard.domain.CurrencyUnit
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate

/** Reading and settings groups share the same surface and row rhythm. */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(vertical = AppTheme.spacing.sm),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    val click = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    val style = glass
    if (LocalAmbient.current != null) {
        val cs = MaterialTheme.colorScheme
        CompositionLocalProvider(LocalContentColor provides cs.onSurface) {
            Column(
                modifier.fillMaxWidth().glass(shape, style).clip(shape)
                    .then(click).padding(contentPadding),
                content = content,
            )
        }
        return
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(0.75.dp, style.cardOutline),
    ) {
        Column(click.padding(contentPadding), content = content)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    val space = AppTheme.spacing
    Row(
        modifier = modifier.fillMaxWidth().padding(start = space.lg, end = space.lg, top = space.sm, bottom = space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).semantics { heading() })
        trailing?.invoke()
    }
}

/** Whether amounts show as [MASKED]: the 隐藏金额 eye on the overview, set app-wide. */
val LocalHideAmounts = staticCompositionLocalOf { false }

/** The user's display currency symbol, defaulting to CNY (¥). */
val LocalCurrency = staticCompositionLocalOf { CurrencyUnit.CNY }

/** What a hidden amount reads as. */
const val MASKED = "****"

/** [text] unless amounts are hidden; for amounts written outside [MoneyText]. */
@Composable
fun amount(text: String): String = if (LocalHideAmounts.current) MASKED else text

@Composable
fun MoneyText(
    cents: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    signed: Boolean = false,
    fontWeight: FontWeight? = null,
    showCurrency: Boolean = false,
    symbolColor: Color = Color.Unspecified,
) {
    val hidden = LocalHideAmounts.current
    val formatted = amount(Money.format(cents, signed))
    if (!showCurrency || hidden) {
        Text(
            text = formatted,
            modifier = modifier,
            style = style.merge(NumberStyle),
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
        )
        return
    }
    val currency = LocalCurrency.current
    val effectiveSymbolColor = if (symbolColor != Color.Unspecified) symbolColor else color.takeIf { it != Color.Unspecified }?.copy(alpha = 0.68f) ?: MaterialTheme.colorScheme.onSurfaceVariant
    val symbolSize = (style.fontSize.value * 0.78f).coerceAtLeast(11f).sp
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            text = currency.symbol,
            style = style.copy(fontSize = symbolSize, fontWeight = FontWeight.Medium),
            color = effectiveSymbolColor,
            maxLines = 1,
            modifier = Modifier.padding(end = 1.5.dp, bottom = 0.5.dp),
        )
        Text(
            text = formatted,
            style = style.merge(NumberStyle),
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
        )
    }
}

/**
 * + − × ÷ under an amount field, which the number keyboard lacks: each adds its sign to [input]
 * (replacing a sign already at the end), and once [input] is a sum, what it comes to. The field
 * itself reads the sum through [Money.parse].
 */
@Composable
fun CalcKeys(input: String, onInput: (String) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val haptic = LocalHapticFeedback.current
    val pillShape = RoundedCornerShape(50)
    val operators = listOf(
        "+" to "加",
        "−" to "减",
        "×" to "乘",
        "÷" to "除",
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        operators.forEach { (op, spoken) ->
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(width = 48.dp, height = 48.dp)
                    .clip(pillShape)
                    .clickable(
                        interactionSource = source,
                        indication = null,
                        role = Role.Button,
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onInput(input.trimEnd().trimEnd('+', '-', '−', '×', '÷', '*', '/') + op)
                    }
                    .semantics { contentDescription = "运算符$spoken" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = 38.dp, height = 32.dp)
                        .pressScale(source, 0.92f)
                        .clip(pillShape)
                        .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.10f))
                        .border(0.65.dp, cs.primary.copy(alpha = if (dark) 0.34f else 0.24f), pillShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        op,
                        style = MaterialTheme.typography.titleMedium.merge(NumberStyle),
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                    )
                }
            }
        }
        if (Money.isExpression(input)) {
            val result = Money.parse(input)
            Text(
                if (result != null) "= " + amount(Money.format(result)) else "算式不完整",
                style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                fontWeight = FontWeight.SemiBold,
                color = if (result != null) cs.primary else cs.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 2.dp),
        color = color,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
    )
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

/** A tappable row inside a [SectionCard]. */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    chevron: Boolean = onClick != null,
    subtitleMaxLines: Int = 2,
    interactionSource: MutableInteractionSource? = null,
) {
    val space = AppTheme.spacing
    val clickModifier = when {
        onClick == null -> Modifier
        interactionSource != null -> Modifier.clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
        )
        else -> Modifier.clickable(onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .heightIn(min = 48.dp)
            .padding(horizontal = space.lg, vertical = space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(space.md))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(space.xs)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = subtitleMaxLines, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(space.md))
            trailing()
        }
        if (chevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(start = space.xs).size(18.dp),
            )
        }
    }
}

/** Hairline row separator inset past the leading icon, matching Apple's inset-grouped list rhythm. */
@Composable
fun RowDivider(startIndent: Dp = AppTheme.spacing.xl) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hairline = if (dark) Color.White.copy(alpha = 0.09f) else cs.onSurface.copy(alpha = 0.07f)
    HorizontalDivider(Modifier.padding(start = startIndent), thickness = 0.5.dp, color = hairline)
}

/**
 * Draws a continuous hairline card perimeter across lazy-loaded items belonging to one visual group
 * card: full rounded outline for a single item, top cap + vertical sides for the first item,
 * vertical sides only for middle items, and bottom cap + vertical sides for the last item.
 */
fun Modifier.groupedCardBorder(
    isFirst: Boolean,
    isLast: Boolean,
    borderWidth: Dp = 0.65.dp,
    color: Color,
    cornerRadius: Dp = 18.dp,
): Modifier = when {
    isFirst && isLast -> border(borderWidth, color, RoundedCornerShape(cornerRadius))
    isFirst -> drawWithCache {
        val stroke = borderWidth.toPx()
        val half = stroke / 2f
        val r = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) - half)
        val path = Path().apply {
            moveTo(half, size.height)
            lineTo(half, half + r)
            arcTo(Rect(half, half, half + 2 * r, half + 2 * r), 180f, 90f, false)
            lineTo(size.width - half - r, half)
            arcTo(Rect(size.width - half - 2 * r, half, size.width - half, half + 2 * r), 270f, 90f, false)
            lineTo(size.width - half, size.height)
        }
        onDrawWithContent {
            drawContent()
            drawPath(path, color, style = Stroke(stroke))
        }
    }
    isLast -> drawWithCache {
        val stroke = borderWidth.toPx()
        val half = stroke / 2f
        val r = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) - half)
        val path = Path().apply {
            moveTo(half, 0f)
            lineTo(half, size.height - half - r)
            arcTo(Rect(half, size.height - half - 2 * r, half + 2 * r, size.height - half), 180f, -90f, false)
            lineTo(size.width - half - r, size.height - half)
            arcTo(Rect(size.width - half - 2 * r, size.height - half - 2 * r, size.width - half, size.height - half), 90f, -90f, false)
            lineTo(size.width - half, 0f)
        }
        onDrawWithContent {
            drawContent()
            drawPath(path, color, style = Stroke(stroke))
        }
    }
    else -> drawWithCache {
        val stroke = borderWidth.toPx()
        val half = stroke / 2f
        onDrawWithContent {
            drawContent()
            drawLine(color, Offset(half, 0f), Offset(half, size.height), strokeWidth = stroke)
            drawLine(color, Offset(size.width - half, 0f), Offset(size.width - half, size.height), strokeWidth = stroke)
        }
    }
}

/** Looks like an outlined text field, opens something on tap. */
@Composable
fun SelectField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    supportingText: String? = null,
    icon: @Composable (() -> Unit)? = { Icon(Icons.Default.UnfoldMore, null) },
) {
    val cs = MaterialTheme.colorScheme
    val well = glassFieldColors()
    val description = buildString {
        append(label)
        if (value.isNotBlank()) append("，").append(value)
        if (!supportingText.isNullOrBlank()) append("，").append(supportingText)
    }
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        enabled = false,
        shape = FieldShape,
        label = { Text(label) },
        trailingIcon = icon,
        supportingText = supportingText?.let { { Text(it) } },
        singleLine = true,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                this[SemanticsProperties.Text] = buildList {
                    add(AnnotatedString(label))
                    if (value.isNotBlank()) add(AnnotatedString(value))
                    if (!supportingText.isNullOrBlank()) add(AnnotatedString(supportingText))
                }
            },
        colors = well.copy(
            disabledTextColor = if (enabled) cs.onSurface else cs.onSurface.copy(alpha = 0.45f),
            disabledLabelColor = cs.onSurfaceVariant,
            disabledTrailingIconColor = cs.onSurfaceVariant,
            disabledSupportingTextColor = cs.onSurfaceVariant,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ListPickerDialog(
    title: String,
    items: List<T>,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    subtitle: (T) -> String? = { null },
    leading: (@Composable (T) -> Unit)? = null,
    selected: ((T) -> Boolean)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = title,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
            )
            SheetGroupCard(contentPadding = PaddingValues(6.dp)) {
                val barState = rememberLazyListState()
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 400.dp).scrollIndicator(barState),
                    state = barState,
                ) {
                    itemsIndexed(items) { index, item ->
                        val sub = subtitle(item)
                        val isSelected = selected?.invoke(item) ?: (sub == "当前使用")
                        val prevSelected = index > 0 && (selected?.invoke(items[index - 1]) ?: (subtitle(items[index - 1]) == "当前使用"))
                        if (index > 0 && !isSelected && !prevSelected) {
                            RowDivider(startIndent = if (leading != null) 48.dp else 14.dp)
                        }
                        val rowSource = remember { MutableInteractionSource() }
                        val rowShape = RoundedCornerShape(14.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressScale(rowSource, 0.985f)
                                .clip(rowShape)
                                .background(
                                    if (isSelected) cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)
                                    else Color.Transparent,
                                )
                                .then(
                                    if (isSelected) {
                                        Modifier.border(0.75.dp, cs.primary.copy(alpha = 0.35f), rowShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = rowSource,
                                    indication = LocalIndication.current,
                                ) { runAfterHide { onPick(item) } }
                                .semantics { this.selected = isSelected }
                                .heightIn(min = 50.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            leading?.invoke(item)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    label(item),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) cs.primary else cs.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                sub?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isSelected) cs.primary.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (isSelected) {
                                Box(
                                    Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = "已选中",
                                        tint = cs.onPrimary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val cancelSource = remember { MutableInteractionSource() }
            val pillShape = RoundedCornerShape(50)
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .pressScale(cancelSource, 0.97f)
                    .clip(pillShape)
                    .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                    .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                    .clickable(
                        interactionSource = cancelSource,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClick = dismiss,
                    )
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "取消",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Date field. Picking today yields "now"; any other day yields 23:59:59 of that day,
 * so back-filled records sit after that day's flows.
 */
@Composable
fun DateField(
    label: String,
    at: Long,
    onPick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    maxDate: LocalDate = AppClock.today(),
    minDate: LocalDate? = null,
    supportingText: String? = null,
    showTime: Boolean = true,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    SelectField(
        label = label,
        value = if (showTime) Dates.dateTime(at) else Dates.date(at),
        onClick = { open = true },
        modifier = modifier,
        enabled = enabled,
        supportingText = supportingText,
        icon = { Icon(Icons.Default.CalendarMonth, null) },
    )
    if (open) {
        DatePickDialog(
            initial = Dates.localDate(at),
            maxDate = maxDate,
            minDate = minDate,
            onDismiss = { open = false },
            onPick = { date -> open = false; onPick(Dates.pickedAt(date)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
    maxDate: LocalDate? = AppClock.today(),
    minDate: LocalDate? = null,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val selectable = remember(maxDate, minDate) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = Dates.pickerToDate(utcTimeMillis)
                return (maxDate == null || !d.isAfter(maxDate)) && (minDate == null || !d.isBefore(minDate))
            }
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = Dates.dateToPicker(initial),
        selectableDates = selectable,
    )
    val reducedMotion = rememberReducedMotion()
    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) entrance.animateTo(1f, Motion.soft()) else entrance.snapTo(1f)
    }
    val dialogShape = RoundedCornerShape(26.dp)
    val surfaceColor = if (dark) cs.surfaceContainerHigh else cs.surfaceContainerLowest
    val rimTop = if (dark) Color(0x38FFFFFF) else Color(0xF0FFFFFF)
    val rimBottom = if (dark) Color(0x12FFFFFF) else cs.outlineVariant.copy(alpha = 0.45f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        CompositionLocalProvider(LocalAmbient provides null) {
            Column(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .widthIn(max = 392.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = entrance.value
                        alpha = (0.35f + 0.65f * p).coerceIn(0f, 1f)
                        val s = 0.95f + 0.05f * p
                        scaleX = s
                        scaleY = s
                    }
                    .shadow(
                        elevation = 20.dp,
                        shape = dialogShape,
                        ambientColor = Color.Black.copy(alpha = if (dark) 0.55f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (dark) 0.65f else 0.22f),
                    )
                    .clip(dialogShape)
                    .background(surfaceColor)
                    .drawBehind {
                        if (size.width > 0f && size.height > 0f) {
                            val center = Offset(size.width * 0.85f, 0f)
                            val radius = size.width * 0.7f
                            drawCircle(
                                Brush.radialGradient(
                                    listOf(cs.primary.copy(alpha = if (dark) 0.16f else 0.09f), Color.Transparent),
                                    center = center,
                                    radius = radius,
                                ),
                                radius = radius,
                                center = center,
                            )
                        }
                    }
                    .border(
                        width = 0.75.dp,
                        brush = Brush.linearGradient(
                            listOf(rimTop, cs.primary.copy(alpha = if (dark) 0.24f else 0.18f), rimBottom),
                        ),
                        shape = dialogShape,
                    ),
            ) {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScrollWithIndicator(rememberScrollState()),
                ) {
                    DatePicker(
                        state = state,
                        showModeToggle = false,
                        colors = DatePickerDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val cancelSource = remember { MutableInteractionSource() }
                    val pillShape = RoundedCornerShape(50)
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(cancelSource, 0.96f)
                            .clip(pillShape)
                            .background(cs.onSurface.copy(alpha = if (dark) 0.09f else 0.055f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), pillShape)
                            .clickable(
                                interactionSource = cancelSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = onDismiss,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "取消",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                        )
                    }
                    val confirmSource = remember { MutableInteractionSource() }
                    Button(
                        onClick = { state.selectedDateMillis?.let { onPick(Dates.pickerToDate(it)) } ?: onDismiss() },
                        shape = pillShape,
                        interactionSource = confirmSource,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.primary,
                            contentColor = cs.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.15f)
                            .heightIn(min = 48.dp)
                            .pressScale(confirmSource, 0.96f),
                    ) {
                        Text(
                            "确定",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    GlassDialog(
        title = title,
        text = text,
        confirmLabel = confirmLabel,
        onConfirm = onConfirm,
        onDismissRequest = onDismiss,
        dismissLabel = "取消",
        onDismissButton = onDismiss,
        icon = if (destructive) Icons.Outlined.WarningAmber else null,
        accent = if (destructive) cs.error else cs.primary,
        destructive = destructive,
    )
}

@Composable
fun ErrorDialog(message: String?, onDismiss: () -> Unit) {
    if (message == null) return
    GlassDialog(
        title = "无法完成",
        text = message,
        confirmLabel = "知道了",
        onConfirm = onDismiss,
        onDismissRequest = onDismiss,
        icon = Icons.Outlined.WarningAmber,
        accent = MaterialTheme.colorScheme.error,
        destructive = true,
    )
}
