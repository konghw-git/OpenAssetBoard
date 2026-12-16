package com.assetboard.ui.settings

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.AccountGroup
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.CuratedIconPicker
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.ListRow
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SectionCard
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme

class GroupsViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val repo = container.repository
    fun save(id: String?, name: String, liability: Boolean, color: Int, iconKey: String?, onDone: () -> Unit) = action(onDone) {
        val savedId = if (id == null) repo.createGroup(name, liability, color) else {
            repo.updateGroup(id, name, liability, color)
            id
        }
        container.settings.setGroupIcon(savedId, iconKey)
    }
    fun delete(id: String, onDone: () -> Unit) = action(onDone) { repo.deleteGroup(id) }
    fun deleteWithAccounts(id: String, moveToGroupId: String?, onDone: () -> Unit) = action(onDone) {
        repo.deleteGroupWithAccounts(id, moveToGroupId)
    }
    fun move(id: String, delta: Int) = action { repo.moveGroup(id, delta) }
}

@Composable
fun GroupsScreen(onBack: () -> Unit) {
    val container = LocalContainer.current
    val vm: GroupsViewModel = viewModel { GroupsViewModel(container) }
    val ledger by container.repository.ledger.collectAsStateWithLifecycle()
    val groupIcons by container.settings.groupIcons.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    ErrorDialog(error) { vm.error.value = null }
    val groups = ledger?.groups.orEmpty()
    val counts = ledger?.accounts.orEmpty().groupingBy { it.groupId }.eachCount()
    val indexById = remember(groups) { groups.withIndex().associate { (i, g) -> g.id to i } }
    val assetGroups = remember(groups) { groups.filter { !it.isLiability } }
    val liabilityGroups = remember(groups) { groups.filter { it.isLiability } }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val extra = AppTheme.extra
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f

    GlassScaffold(
        topBar = {
            SettingsSubHeader(
                title = "分组管理",
                onBack = onBack,
                trailing = {
                    PrimaryActionButton(
                        icon = Icons.Default.Add,
                        text = "新建",
                        onClick = { creating = true },
                    )
                },
            )
        },
    ) { padding ->
        if (ledger == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@GlassScaffold
        }
        if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.padding(horizontal = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = if (dark) 0.18f else 0.10f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Outlined.Category, null, tint = cs.primary, modifier = Modifier.size(30.dp))
                    }
                    Text("还没有账户分组", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "创建资产或负债分组来归类账户，总览页将按分组汇总统计。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    PrimaryActionButton(Icons.Default.Add, "新建分组", onClick = { creating = true })
                }
            }
            return@GlassScaffold
        }

        val barState = rememberLazyListState()
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState),
            state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (assetGroups.isNotEmpty()) {
                item(key = "assets") {
                    GroupSection(
                        title = "资产分组",
                        groups = assetGroups,
                        isLiabilitySection = false,
                        indexById = indexById,
                        counts = counts,
                        groupIcons = groupIcons,
                        onEdit = { editing = it },
                        onMove = vm::move,
                        modifier = Modifier.appear(0),
                    )
                }
            }
            if (liabilityGroups.isNotEmpty()) {
                item(key = "liabilities") {
                    GroupSection(
                        title = "负债分组",
                        groups = liabilityGroups,
                        isLiabilitySection = true,
                        indexById = indexById,
                        counts = counts,
                        groupIcons = groupIcons,
                        onEdit = { editing = it },
                        onMove = vm::move,
                        modifier = Modifier.appear(if (assetGroups.isNotEmpty()) 1 else 0),
                    )
                }
            }
            item(key = "hint") {
                Text(
                    "点击任意分组可修改名称、颜色与图标；使用上下箭头可调整其在总览页的展示顺序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    val target = groups.firstOrNull { it.id == editing }
    var confirmDeleteGroup by rememberSaveable { mutableStateOf<String?>(null) }
    if (creating || target != null) {
        GroupEditorSheet(
            group = target,
            initialIcon = target?.let { groupIcons[it.id] },
            accountCount = target?.let { counts[it.id] } ?: 0,
            nextColor = groups.size,
            onSave = { name, liab, color, iconKey ->
                vm.save(target?.id, name.trim(), liab, color, iconKey) { creating = false; editing = null }
            },
            onDelete = target?.let { g ->
                {
                    if ((counts[g.id] ?: 0) == 0) vm.delete(g.id) { editing = null }
                    else { editing = null; confirmDeleteGroup = g.id }
                }
            },
            onDismiss = { creating = false; editing = null },
        )
    }

    val deletingGroup = groups.firstOrNull { it.id == confirmDeleteGroup }
    if (deletingGroup != null) {
        val candidates = groups.filter { it.id != deletingGroup.id && it.isLiability == deletingGroup.isLiability }
        val count = counts[deletingGroup.id] ?: 0
        AlertDialog(
            onDismissRequest = { confirmDeleteGroup = null },
            title = { Text("删除分组「${deletingGroup.name}」？", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    Modifier.verticalScrollWithIndicator(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(cs.errorContainer.copy(alpha = if (dark) 0.55f else 0.80f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = cs.error, modifier = Modifier.size(18.dp))
                        Text(
                            "该分组下还有 $count 个账户，请选择迁移目标或一并删除：",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    candidates.forEach { dest ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceVariant.copy(alpha = 0.50f))
                                .clickable {
                                    val gid = deletingGroup.id
                                    confirmDeleteGroup = null
                                    vm.deleteWithAccounts(gid, dest.id) {}
                                }
                                .heightIn(min = 48.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            GroupAvatar(dest, groupIcons[dest.id], extra.group(dest.colorIndex), size = 28.dp)
                            Text(
                                "将账户移至「${dest.name}」并删除此分组",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.08f))
                            .border(0.5.dp, cs.error.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .clickable {
                                val gid = deletingGroup.id
                                confirmDeleteGroup = null
                                vm.deleteWithAccounts(gid, null) {}
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SettingsIconTile(Icons.Outlined.Delete, cs.error, size = 28.dp)
                        Text(
                            "连同组内 $count 个账户一起彻底删除",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = cs.error,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { confirmDeleteGroup = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun GroupSection(
    title: String,
    groups: List<AccountGroup>,
    isLiabilitySection: Boolean,
    indexById: Map<String, Int>,
    counts: Map<String, Int>,
    groupIcons: Map<String, String>,
    onEdit: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val accent = if (isLiabilitySection) cs.error else cs.primary
    SectionCard(modifier) {
        SectionHeader(
            title = title,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (isLiabilitySection) Pill("负债", cs.error)
                    Pill("${groups.size} 个", accent)
                }
            },
        )
        groups.forEachIndexed { i, g ->
            if (i > 0) RowDivider(startIndent = SettingsRowIndent)
            val count = counts[g.id] ?: 0
            ListRow(
                title = g.name,
                subtitle = if (g.isLiability) "计入总负债 · $count 个账户" else "$count 个账户",
                leading = { GroupAvatar(g, groupIcons[g.id], extra.group(g.colorIndex), size = 32.dp) },
                onClick = { onEdit(g.id) },
                chevron = false,
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val cur = indexById[g.id] ?: return@IconButton
                                val prev = indexById[groups[i - 1].id] ?: return@IconButton
                                onMove(g.id, prev - cur)
                            },
                            enabled = i > 0,
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, "上移", modifier = Modifier.size(20.dp))
                        }
                        IconButton(
                            onClick = {
                                val cur = indexById[g.id] ?: return@IconButton
                                val next = indexById[groups[i + 1].id] ?: return@IconButton
                                onMove(g.id, next - cur)
                            },
                            enabled = i < groups.lastIndex,
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, "下移", modifier = Modifier.size(20.dp))
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun GroupEditorSheet(
    group: AccountGroup?,
    initialIcon: String?,
    accountCount: Int,
    nextColor: Int,
    onSave: (String, Boolean, Int, String?) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val extra = AppTheme.extra
    val cs = MaterialTheme.colorScheme
    var name by rememberSaveable(group?.id) { mutableStateOf(group?.name.orEmpty()) }
    var liability by rememberSaveable(group?.id) { mutableStateOf(group?.isLiability ?: false) }
    var color by rememberSaveable(group?.id) { mutableIntStateOf(group?.colorIndex ?: (nextColor % extra.groupPalette.size)) }
    var iconKey by rememberSaveable(group?.id) { mutableStateOf(initialIcon) }
    val previewGroup = remember(group?.id, name, liability, color) {
        AccountGroup(
            id = group?.id.orEmpty(),
            name = name.ifBlank { if (liability) "负债" else "储蓄" },
            isLiability = liability,
            colorIndex = color,
        )
    }
    val saveInteraction = remember { MutableInteractionSource() }

    GlassSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 18.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GroupAvatar(previewGroup, iconKey, extra.group(color), size = 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    if (group == null) "新建分组" else "编辑分组",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "关闭")
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("分组名称") },
                placeholder = { Text("例如：现金、证券、信用卡") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
                shape = FieldShape,
                colors = glassFieldColors(),
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("分组颜色", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    extra.groupPalette.forEachIndexed { i, c ->
                        val picked = i == color
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { color = i }
                                .semantics {
                                    contentDescription = "颜色 ${i + 1}"
                                    this.selected = picked
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .then(if (picked) Modifier.border(2.dp, cs.onSurface, CircleShape).padding(3.dp) else Modifier)
                                    .clip(CircleShape)
                                    .background(c),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (picked) {
                                    Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("分组图标", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                CuratedIconPicker(selected = iconKey, tint = extra.group(color), onPick = { iconKey = it })
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.surfaceVariant.copy(alpha = 0.45f))
                    .toggleable(
                        value = liability,
                        enabled = accountCount == 0,
                        role = Role.Switch,
                        onValueChange = { liability = it },
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("负债分组", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Text(
                        if (accountCount > 0) "组内已有 $accountCount 个账户，不能切换类型" else "里面的账户按欠款记，计入总负债",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Switch(checked = liability, onCheckedChange = null, enabled = accountCount == 0)
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("删除分组", color = cs.error)
                    }
                } else {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) {
                        Text("取消")
                    }
                }
                Button(
                    onClick = { onSave(name, liability, color, iconKey) },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    interactionSource = saveInteraction,
                    modifier = Modifier
                        .weight(if (onDelete != null) 1f else 2f)
                        .heightIn(min = 48.dp)
                        .pressScale(saveInteraction, 0.97f),
                ) {
                    Text("保存", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
