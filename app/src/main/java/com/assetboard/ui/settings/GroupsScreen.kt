package com.assetboard.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.AccountGroup
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.CuratedIconPicker
import com.assetboard.ui.components.DelayedFocusEffect
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.FieldShape
import com.assetboard.ui.components.GlassScaffold
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GroupAvatar
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.Pill
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.ReorderState
import com.assetboard.ui.components.SectionHeader
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import com.assetboard.ui.components.rememberReorderState
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.reorderable
import com.assetboard.ui.components.reorderableHandle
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

@OptIn(ExperimentalMaterial3Api::class)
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

    var localGroups by remember { mutableStateOf(groups) }
    val barState = rememberLazyListState()
    val reorder = rememberReorderState(
        list = barState,
        onMove = { from, to ->
            val i = localGroups.indexOfFirst { it.id == from }
            val j = localGroups.indexOfFirst { it.id == to }
            if (i < 0 || j < 0 || localGroups[i].isLiability != localGroups[j].isLiability) {
                false
            } else {
                localGroups = localGroups.toMutableList().apply { add(j, removeAt(i)) }
                true
            }
        },
        onDrop = { key ->
            val fromIdx = groups.indexOfFirst { it.id == key }
            val toIdx = localGroups.indexOfFirst { it.id == key }
            if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                val liability = groups[fromIdx].isLiability
                val sameKindChanged = groups.filter { it.isLiability == liability }.map { it.id } !=
                    localGroups.filter { it.isLiability == liability }.map { it.id }
                if (sameKindChanged) {
                    vm.move(key as String, toIdx - fromIdx)
                } else {
                    localGroups = groups
                }
            }
        },
    )
    LaunchedEffect(groups, reorder.dragging, reorder.settling) {
        if (reorder.dragging == null && reorder.settling == null) {
            localGroups = groups
        }
    }

    val indexById = remember(localGroups) { localGroups.withIndex().associate { (i, g) -> g.id to i } }
    val assetGroups = remember(localGroups) { localGroups.filter { !it.isLiability } }
    val liabilityGroups = remember(localGroups) { localGroups.filter { it.isLiability } }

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

        LazyColumn(
            Modifier.fillMaxSize().padding(padding).scrollIndicator(barState),
            state = barState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (assetGroups.isNotEmpty()) {
                item(key = "header-assets") {
                    SectionHeader(
                        title = "资产分组",
                        modifier = Modifier.appear(0),
                        trailing = { Pill("${assetGroups.size} 个", cs.primary) },
                    )
                }
                itemsIndexed(assetGroups, key = { _, g -> g.id }) { i, g ->
                    val lifted = reorder.isLifted(g.id)
                    GroupDraggableCard(
                        group = g,
                        iconKey = groupIcons[g.id],
                        accountCount = counts[g.id] ?: 0,
                        canMoveUp = i > 0,
                        canMoveDown = i < assetGroups.lastIndex,
                        canDrag = assetGroups.size > 1,
                        reorder = reorder,
                        onEdit = { if (!reorder.ownsClick(g.id)) editing = g.id },
                        onMoveUp = {
                            val cur = indexById[g.id] ?: return@GroupDraggableCard
                            val prev = indexById[assetGroups[i - 1].id] ?: return@GroupDraggableCard
                            vm.move(g.id, prev - cur)
                        },
                        onMoveDown = {
                            val cur = indexById[g.id] ?: return@GroupDraggableCard
                            val next = indexById[assetGroups[i + 1].id] ?: return@GroupDraggableCard
                            vm.move(g.id, next - cur)
                        },
                        modifier = Modifier
                            .zIndex(if (lifted) 2f else 0f)
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = if (lifted) null else Motion.soft(),
                            )
                            .appear(i),
                    )
                }
            }
            if (liabilityGroups.isNotEmpty()) {
                item(key = "header-liabilities") {
                    SectionHeader(
                        title = "负债分组",
                        modifier = Modifier.padding(top = if (assetGroups.isNotEmpty()) 6.dp else 0.dp).appear(1),
                        trailing = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Pill("负债", cs.error)
                                Pill("${liabilityGroups.size} 个", cs.error)
                            }
                        },
                    )
                }
                itemsIndexed(liabilityGroups, key = { _, g -> g.id }) { i, g ->
                    val lifted = reorder.isLifted(g.id)
                    GroupDraggableCard(
                        group = g,
                        iconKey = groupIcons[g.id],
                        accountCount = counts[g.id] ?: 0,
                        canMoveUp = i > 0,
                        canMoveDown = i < liabilityGroups.lastIndex,
                        canDrag = liabilityGroups.size > 1,
                        reorder = reorder,
                        onEdit = { if (!reorder.ownsClick(g.id)) editing = g.id },
                        onMoveUp = {
                            val cur = indexById[g.id] ?: return@GroupDraggableCard
                            val prev = indexById[liabilityGroups[i - 1].id] ?: return@GroupDraggableCard
                            vm.move(g.id, prev - cur)
                        },
                        onMoveDown = {
                            val cur = indexById[g.id] ?: return@GroupDraggableCard
                            val next = indexById[liabilityGroups[i + 1].id] ?: return@GroupDraggableCard
                            vm.move(g.id, next - cur)
                        },
                        modifier = Modifier
                            .zIndex(if (lifted) 2f else 0f)
                            .animateItem(
                                fadeInSpec = null,
                                fadeOutSpec = null,
                                placementSpec = if (lifted) null else Motion.soft(),
                            )
                            .appear(i + 1),
                    )
                }
            }
            item(key = "hint") {
                Text(
                    "点击任意分组可修改名称、颜色与图标；按住右侧手柄拖拽或点击上下箭头可调整在总览页的展示顺序。",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
        GlassSheet(
            onDismissRequest = { confirmDeleteGroup = null },
            accent = cs.error,
        ) {
            val dismiss = rememberSheetDismiss { confirmDeleteGroup = null }
            val runAfterHide = rememberSheetAction()
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScrollWithIndicator(rememberScrollState())
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 18.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SheetHeader(
                    title = "删除分组「${deletingGroup.name}」？",
                    subtitle = "该分组下还有 $count 个账户，请选择迁移目标或一并删除",
                    icon = Icons.Outlined.WarningAmber,
                    accent = cs.error,
                    onClose = dismiss,
                )

                if (candidates.isNotEmpty()) {
                    SheetGroupCard(contentPadding = PaddingValues(8.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            candidates.forEach { dest ->
                                val rowSource = remember { MutableInteractionSource() }
                                val rowShape = RoundedCornerShape(13.dp)
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .pressScale(rowSource, 0.985f)
                                        .clip(rowShape)
                                        .background(cs.onSurface.copy(alpha = if (dark) 0.06f else 0.035f))
                                        .clickable(
                                            interactionSource = rowSource,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                        ) {
                                            val gid = deletingGroup.id
                                            runAfterHide {
                                                confirmDeleteGroup = null
                                                vm.deleteWithAccounts(gid, dest.id) {}
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    GroupAvatar(dest, groupIcons[dest.id], extra.group(dest.colorIndex), size = 32.dp)
                                    Text(
                                        "将账户移至「${dest.name}」并删除此分组",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                val cascadeSource = remember { MutableInteractionSource() }
                val cascadeShape = RoundedCornerShape(16.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .pressScale(cascadeSource, 0.985f)
                        .clip(cascadeShape)
                        .background(cs.error.copy(alpha = if (dark) 0.16f else 0.08f))
                        .border(0.65.dp, cs.error.copy(alpha = 0.30f), cascadeShape)
                        .clickable(
                            interactionSource = cascadeSource,
                            indication = LocalIndication.current,
                            role = Role.Button,
                        ) {
                            val gid = deletingGroup.id
                            runAfterHide {
                                confirmDeleteGroup = null
                                vm.deleteWithAccounts(gid, null) {}
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SettingsIconTile(Icons.Outlined.Delete, cs.error, size = 32.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "连同组内 $count 个账户一起彻底删除",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.error,
                        )
                        Text(
                            "关联估值、盘点项与流水也会一并移除",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.error.copy(alpha = 0.80f),
                        )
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
}

@Composable
private fun GroupDraggableCard(
    group: AccountGroup,
    iconKey: String?,
    accountCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canDrag: Boolean,
    reorder: ReorderState,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val extra = AppTheme.extra
    val style = glass
    val shape = RoundedCornerShape(18.dp)
    val isDragging = reorder.dragging == group.id
    val lifted = reorder.isLifted(group.id)
    val accent = extra.group(group.colorIndex)

    val rowContent: @Composable () -> Unit = {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onEdit)
                .heightIn(min = 58.dp)
                .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GroupAvatar(group, iconKey, accent, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (group.isLiability) "计入总负债 · $accountCount 个账户" else "$accountCount 个账户",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, "上移", modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, "下移", modifier = Modifier.size(20.dp))
                }
                if (canDrag) {
                    Box(
                        Modifier
                            .size(48.dp)
                            .reorderableHandle(reorder, group.id, enabled = canDrag)
                            .semantics { contentDescription = "拖动排序" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Outlined.DragHandle,
                            contentDescription = null,
                            tint = if (isDragging) accent else cs.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }

    val motionMod = modifier
        .fillMaxWidth()
        .graphicsLayer {
            translationY = reorder.translationOf(group.id)
            val s = if (isDragging) 1.02f else 1f
            scaleX = s
            scaleY = s
        }
        .then(if (lifted) Modifier.shadow(10.dp, shape) else Modifier)
        .reorderable(reorder, group.id, enabled = canDrag)

    if (LocalAmbient.current != null) {
        Box(
            motionMod
                .glass(
                    shape = shape,
                    style = style,
                    tint = if (isDragging) accent.copy(alpha = 0.08f) else Color.Unspecified,
                )
                .clip(shape),
        ) {
            rowContent()
        }
    } else {
        Surface(
            modifier = motionMod,
            shape = shape,
            color = cs.surfaceContainer,
            border = BorderStroke(0.75.dp, if (isDragging) accent else style.cardOutline),
        ) {
            rowContent()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    val dark = cs.background.luminance() < 0.5f
    val reducedMotion = rememberReducedMotion()
    var name by rememberSaveable(group?.id) { mutableStateOf(group?.name.orEmpty()) }
    var liability by rememberSaveable(group?.id) { mutableStateOf(group?.isLiability ?: false) }
    var color by rememberSaveable(group?.id) { mutableIntStateOf(group?.colorIndex ?: (nextColor % extra.groupPalette.size)) }
    var iconKey by rememberSaveable(group?.id) { mutableStateOf(initialIcon) }
    val selectedAccent = extra.group(color)
    val animatedAccent by animateColorAsState(
        targetValue = selectedAccent,
        animationSpec = if (reducedMotion) snap() else tween(Motion.SHORT),
        label = "groupEditorAccent",
    )
    val previewGroup = remember(group?.id, name, liability, color) {
        AccountGroup(
            id = group?.id.orEmpty(),
            name = name.ifBlank { if (liability) "负债" else "储蓄" },
            isLiability = liability,
            colorIndex = color,
        )
    }
    val nameFocus = remember { FocusRequester() }
    DelayedFocusEffect(focusRequester = nameFocus, enabled = group == null)
    val saveInteraction = remember { MutableInteractionSource() }

    GlassSheet(onDismissRequest = onDismiss, accent = animatedAccent) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GroupAvatar(previewGroup, iconKey, animatedAccent, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        if (group == null) "新建分组" else "编辑分组",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        if (liability) "计入总负债 · 组内余额按欠款统计" else "计入总资产 · 总览页按组汇总",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                SheetCloseButton(onClick = dismiss)
            }

            SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("分组名称") },
                        placeholder = { Text("例如：现金、证券、信用卡") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth().focusRequester(nameFocus),
                        shape = FieldShape,
                        colors = glassFieldColors(),
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("分组颜色", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            extra.groupPalette.forEachIndexed { i, c ->
                                val picked = i == color
                                val swatchSource = remember { MutableInteractionSource() }
                                Box(
                                    Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable(
                                            interactionSource = swatchSource,
                                            indication = LocalIndication.current,
                                        ) { color = i }
                                        .semantics {
                                            contentDescription = "颜色 ${i + 1}"
                                            this.selected = picked
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .pressScale(swatchSource, 0.90f)
                                            .then(
                                                if (picked) {
                                                    Modifier.border(2.dp, cs.onSurface, CircleShape).padding(3.dp)
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .clip(CircleShape)
                                            .background(c),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (picked) {
                                            Icon(
                                                Icons.Default.Check,
                                                contentDescription = null,
                                                tint = contrastingInkOn(c),
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("分组图标", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                        CuratedIconPicker(selected = iconKey, tint = animatedAccent, onPick = { iconKey = it })
                    }
                }
            }

            SheetGroupCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .toggleable(
                            value = liability,
                            enabled = accountCount == 0,
                            role = Role.Switch,
                            onValueChange = { liability = it },
                        ),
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
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (onDelete != null) {
                    val delSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(delSource, 0.96f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.error.copy(alpha = if (dark) 0.16f else 0.08f))
                            .border(0.65.dp, cs.error.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .clickable(
                                interactionSource = delSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = { runAfterHide { onDelete() } },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("删除分组", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.error)
                    }
                } else {
                    val cancelSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .pressScale(cancelSource, 0.96f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.onSurface.copy(alpha = if (dark) 0.08f else 0.05f))
                            .border(0.65.dp, cs.outlineVariant.copy(alpha = 0.55f), RoundedCornerShape(50))
                            .clickable(
                                interactionSource = cancelSource,
                                indication = LocalIndication.current,
                                role = Role.Button,
                                onClick = dismiss,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("取消", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = name
                        val liab = liability
                        val col = color
                        val ic = iconKey
                        runAfterHide { onSave(trimmed, liab, col, ic) }
                    },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    interactionSource = saveInteraction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = animatedAccent,
                        contentColor = contrastingInkOn(animatedAccent),
                    ),
                    modifier = Modifier
                        .weight(if (onDelete != null) 1f else 1.5f)
                        .heightIn(min = 48.dp)
                        .pressScale(saveInteraction, 0.97f),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
