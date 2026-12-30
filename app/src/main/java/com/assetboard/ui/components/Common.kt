package com.assetboard.ui.components

import com.assetboard.domain.AppClock
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
import com.assetboard.domain.CurrencyUnit
import com.assetboard.domain.Dates
import com.assetboard.domain.Money
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.theme.AppTheme
import java.time.LocalDate
import androidx.compose.foundation.lazy.rememberLazyListState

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
    val symbolSize = (style.fontSize.value * 0.78f).coerceAtLeast(10f).sp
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
    val operators = listOf(
        "+" to "加",
        "−" to "减",
        "×" to "乘",
        "÷" to "除",
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
        operators.forEach { (op, spoken) ->
            Box(
                Modifier
                    .size(48.dp)
                    .clickable(
                        role = Role.Button,
                        onClick = { onInput(input.trimEnd().trimEnd('+', '-', '−', '×', '÷', '*', '/') + op) },
                    )
                    .semantics { contentDescription = "运算符$spoken" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(op, style = MaterialTheme.typography.titleMedium, color = cs.primary)
                }
            }
        }
        if (Money.isExpression(input)) {
            val result = Money.parse(input)
            Text(
                if (result != null) "= " + amount(Money.format(result)) else "算式不完整",
                style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                color = if (result != null) cs.primary else cs.error,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp),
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
) {
    val space = AppTheme.spacing
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            val barState = rememberLazyListState()
            LazyColumn(
                Modifier.heightIn(max = 420.dp).scrollIndicator(barState),
                state = barState,
            ) {
                itemsIndexed(items) { index, item ->
                    if (index > 0) RowDivider(startIndent = if (leading != null) 44.dp else 12.dp)
                    val sub = subtitle(item)
                    val isSelected = selected?.invoke(item) ?: (sub == "当前使用")
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(if (isSelected) cs.primary.copy(alpha = 0.10f) else Color.Transparent)
                            .clickable { onPick(item) }
                            .semantics { this.selected = isSelected }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        leading?.invoke(item)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                label(item),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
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
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "已选中",
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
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

@Composable
fun DatePickDialog(
    initial: LocalDate,
    onDismiss: () -> Unit,
    onPick: (LocalDate) -> Unit,
    maxDate: LocalDate? = AppClock.today(),
    minDate: LocalDate? = null,
) {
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
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { state.selectedDateMillis?.let { onPick(Dates.pickerToDate(it)) } ?: onDismiss() }) { Text("确定") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    ) {
        DatePicker(state = state, showModeToggle = false)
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun ErrorDialog(message: String?, onDismiss: () -> Unit) {
    if (message == null) return
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("无法完成") },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("知道了") } },
    )
}
