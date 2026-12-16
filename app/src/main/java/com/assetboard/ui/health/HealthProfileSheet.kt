package com.assetboard.ui.health

import com.assetboard.domain.AppClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ManageAccounts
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.HealthProfile
import com.assetboard.data.Sex
import com.assetboard.domain.health.Health
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.DatePickDialog
import com.assetboard.ui.components.Dot
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.IconTile
import com.assetboard.ui.components.SegmentedControl
import com.assetboard.ui.components.SelectField
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * Sex, birthday, height and an optional target weight. Height turns weight into BMI (changing
 * it recomputes every past BMI, which is never stored); the birthday gives the age of each
 * measurement day for the body fat bands.
 */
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

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScrollWithIndicator(rememberScrollState()).padding(bottom = 18.dp).imePadding().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Icons.Outlined.ManageAccounts, cs.tertiary, size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("健康档案", style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (account.signedIn) "写入本机备份，并在下次同步时保存到账号" else "用于计算 BMI、体脂区间与基础代谢，写入本机备份",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "关闭", tint = cs.onSurfaceVariant)
                }
            }

            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SegmentedControl(Sex.entries, sex, { if (it == Sex.MALE) "男" else "女" }, { sex = it })
                SelectField(
                    label = "生日",
                    value = birth?.let { LocalDate.parse(it).let { d -> "${d.year}年${d.monthValue}月${d.dayOfMonth}日" } } ?: "选择生日",
                    onClick = { picking = true },
                    icon = { Icon(Icons.Default.CalendarMonth, null) },
                )
                OutlinedTextField(
                    value = height,
                    onValueChange = { height = it },
                    label = { Text("身高") },
                    suffix = { Text("cm", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    isError = heightError != null,
                    supportingText = heightError?.let { { Text(it) } },
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                AnimatedVisibility(healthyRange != null && bmi22 != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    if (healthyRange != null && bmi22 != null) {
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            cs.tertiary.copy(alpha = if (dark) 0.17f else 0.09f),
                                            cs.primary.copy(alpha = if (dark) 0.13f else 0.06f),
                                        ),
                                    ),
                                )
                                .border(0.75.dp, cs.primary.copy(alpha = if (dark) 0.32f else 0.22f), shape)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Dot(cs.primary, 8.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "健康体重区间 ${Health.kg(healthyRange.first)}–${Health.kg(healthyRange.last + 1)} kg",
                                    style = MaterialTheme.typography.labelLarge.merge(NumberStyle),
                                    color = cs.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "按 BMI 18.5–24.0 · BMI 22 参考 ${Health.kg(bmi22)} kg",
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
                    supportingText = { Text(targetError ?: (bmi22?.let { "留空就按 BMI 22 计算：${Health.kg(it)} kg" } ?: "留空就按 BMI 22 计算")) },
                    textStyle = MaterialTheme.typography.bodyLarge.merge(NumberStyle),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                    shape = FieldShape,
                    colors = glassFieldColors(),
                )
                Spacer(Modifier.height(2.dp))
                val saveSource = remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        if (saving) return@Button
                        saving = true
                        onSave(sex, LocalDate.parse(birth), heightMm!!, targetG.takeIf { target.isNotBlank() })
                    },
                    enabled = ready,
                    shape = RoundedCornerShape(50),
                    interactionSource = saveSource,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).pressScale(saveSource, 0.98f),
                ) {
                    Text("保存", style = MaterialTheme.typography.titleSmall)
                }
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
