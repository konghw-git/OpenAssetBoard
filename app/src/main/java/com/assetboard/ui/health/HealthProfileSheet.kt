package com.assetboard.ui.health

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.HealthProfile
import com.assetboard.data.Sex
import com.assetboard.domain.AppClock
import com.assetboard.domain.health.Health
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.LocalHideAmounts
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.amount
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate
import kotlinx.coroutines.delay

/**
 * Sex, birthday, height and an optional target weight. Height turns weight into BMI (changing
 * it recomputes every past BMI, which is never stored); the birthday gives the age of each
 * measurement day for the body fat bands.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthProfileSheet(
    profile: HealthProfile?,
    onDismiss: () -> Unit,
    onSave: (Sex, LocalDate, Int, Long?) -> Unit,
) {
    val account by LocalContainer.current.account.state.collectAsStateWithLifecycle()
    val today = AppClock.today()
    var sex by rememberSaveable { mutableStateOf(profile?.sex ?: Sex.MALE) }
    var birth by rememberSaveable { mutableStateOf(profile?.birthDate) }
    var height by rememberSaveable { mutableStateOf(profile?.let { Health.cmInput(it.heightMm) } ?: "") }
    var target by rememberSaveable { mutableStateOf(profile?.targetWeightG?.let(Health::kgInput) ?: "") }
    var picking by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(saving) {
        if (saving) {
            delay(650)
            saving = false
        }
    }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val hidden = LocalHideAmounts.current
    val accent = cs.tertiary

    val heightMm = Health.parseCm(height)
    val heightError = when {
        height.isBlank() -> null
        heightMm == null -> "请输入数字，例如 182"
        heightMm < Health.HEIGHT_MIN_MM || heightMm > Health.HEIGHT_MAX_MM -> "身高需在 100–250 cm 之间"
        else -> null
    }
    val targetG = Health.parseKg(target)
    val targetError = when {
        target.isBlank() -> null
        targetG == null -> "请输入数字，例如 75"
        targetG < Health.WEIGHT_MIN_G || targetG > Health.WEIGHT_MAX_G -> "目标体重需在 20–300 kg 之间"
        else -> null
    }
    val ready = birth != null && heightMm != null && heightError == null && targetError == null && !saving
    val validHeightMm = heightMm.takeIf { heightError == null }
    val bmi22 = validHeightMm?.let { Health.bmiWeightG(it, Health.TARGET_BMI) }
    val healthyRange = validHeightMm?.let(Health::healthyRangeG)

    GlassSheet(onDismissRequest = onDismiss, accent = accent) {
        val dismiss = rememberSheetDismiss(onDismiss)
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
            SheetHeader(
                title = "健康档案",
                subtitle = if (account.signedIn) {
                    "写入本机备份，并在下次同步时保存到账号"
                } else {
                    "用于计算 BMI、体脂区间与基础代谢，写入本机备份"
                },
                icon = Icons.Outlined.ManageAccounts,
                accent = accent,
                onClose = dismiss,
            )

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SegmentedControl(
                        Sex.entries,
                        sex,
                        { if (it == Sex.MALE) "男" else "女" },
                        { sex = it },
                    )
                    SelectField(
                        label = "生日",
                        value = birth?.let {
                            LocalDate.parse(it).let { d -> "${d.year}年${d.monthValue}月${d.dayOfMonth}日" }
                        } ?: "选择生日",
                        onClick = { picking = true },
                        icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    )
                    RowDivider(startIndent = 0.dp)
                    OutlinedTextField(
                        value = height,
                        onValueChange = { height = it },
                        label = { Text("身高") },
                        suffix = { Text("cm", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        isError = heightError != null,
                        supportingText = heightError?.let { { Text(it) } },
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                    AnimatedVisibility(
                        visible = healthyRange != null && bmi22 != null,
                        enter = expandVertically(Motion.soft()) + fadeIn(tween(Motion.SHORT)),
                        exit = shrinkVertically(Motion.soft()) + fadeOut(tween(120)),
                    ) {
                        if (healthyRange != null && bmi22 != null) {
                            val shape = RoundedCornerShape(14.dp)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                accent.copy(alpha = if (dark) 0.18f else 0.10f),
                                                cs.primary.copy(alpha = if (dark) 0.13f else 0.06f),
                                            ),
                                        ),
                                    )
                                    .border(0.75.dp, accent.copy(alpha = if (dark) 0.34f else 0.24f), shape)
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Dot(accent, 8.dp)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "健康体重区间 ${amount(Health.kg(healthyRange.first))}–${amount(Health.kg(healthyRange.last + 1))} kg",
                                        style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                        color = cs.onSurface,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "按 BMI 18.5–24.0 · BMI 22 参考 ${amount(Health.kg(bmi22))} kg",
                                        style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("目标体重（可选）") },
                        suffix = { Text("kg", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        isError = targetError != null,
                        supportingText = {
                            Text(
                                targetError ?: (
                                    bmi22?.let { "留空就按 BMI 22 计算：${amount(Health.kg(it))} kg" }
                                        ?: "留空就按 BMI 22 计算"
                                    ),
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )
                }
            }

            val saveSource = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    if (saving) return@Button
                    val parsedBirth = birth?.let(LocalDate::parse) ?: return@Button
                    val parsedHeight = heightMm ?: return@Button
                    val parsedTarget = targetG.takeIf { target.isNotBlank() }
                    saving = true
                    onSave(sex, parsedBirth, parsedHeight, parsedTarget)
                },
                enabled = ready,
                shape = RoundedCornerShape(50),
                interactionSource = saveSource,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = cs.onTertiary,
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .pressScale(saveSource, 0.98f),
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("保存", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    if (picking) {
        DatePickDialog(
            initial = birth?.let(LocalDate::parse) ?: LocalDate.of(2000, 1, 1),
            maxDate = today,
            onDismiss = { picking = false },
            onPick = { birth = it.toString(); picking = false },
        )
    }
}
