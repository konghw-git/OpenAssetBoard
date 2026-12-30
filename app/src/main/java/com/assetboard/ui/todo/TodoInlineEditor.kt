package com.assetboard.ui.todo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.assetboard.data.ChecklistItem
import com.assetboard.data.InlineItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoKind
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberReducedMotion
import java.util.UUID

/**
 * A todo edited where it sits on the list: its title and its checklist as fields, nothing else
 * (the notes, the date and the rest stay in the full editor). The keys work as in a notes app:
 *
 * - Enter splits the line at the cursor; at the end of a line that makes a new, empty item below;
 * - Enter on an empty item drops it and ends the edit, so a run of Enters never leaves blanks;
 * - Backspace at the start of an item joins it to the line above, which for an empty item
 *   deletes it;
 * - several lines pasted at once become as many items.
 *
 * Every item starts with an invisible [MARK], so that Backspace at its start reaches the field
 * as a change of text whatever the keyboard sends (soft keyboards often send nothing for a
 * Backspace in an empty field). Nothing is written while editing: [onCommit] gets the result
 * once, when the editor leaves the screen (保存, Back, another row, the app going to the
 * background), so a save never comes back to move the cursor. With [blankTitle] the title starts
 * empty under the stored one as a hint (a todo just made, still to be named); left empty, it keeps
 * the stored one. [onUndo], for a todo just made from others, offers to take it apart again for as
 * long as the edit lasts, where the snackbar's undo may be under the keyboard.
 */
@Composable
fun TodoInlineEditor(
    todo: Todo,
    checklist: List<ChecklistItem>,
    onCommit: (title: String, items: List<InlineItem>) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    blankTitle: Boolean = false,
    onUndo: (() -> Unit)? = null,
    /** The checklist item to start in, when the edit began with a tap on one; the title otherwise. */
    focusItem: String? = null,
    shape: Shape = TodoCardShape,
    initialDraft: Pair<String, List<InlineItem>>? = null,
    onDraftChange: ((title: String, items: List<InlineItem>) -> Unit)? = null,
    /** Returns true when this instance is only unmounting across a foldable layout switch and editing continues. */
    keepDraftOnDispose: () -> Boolean = { false },
    onToggleItem: ((itemId: String) -> Unit)? = null,
    onCommitWithNewTicks: ((title: String, items: List<InlineItem>, doneNewIndices: Set<Int>) -> Unit)? = null,
    onOpenDetail: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val doneById = remember(todo.id, checklist) { checklist.associate { it.id to it.done } }
    var title by remember(todo.id) {
        val initTitle = initialDraft?.first ?: if (blankTitle) "" else todo.title
        mutableStateOf(TextFieldValue(initTitle, TextRange(initTitle.length)))
    }
    val lines = remember(todo.id) {
        mutableStateListOf<EditLine>().apply {
            if (initialDraft != null) {
                addAll(
                    initialDraft.second.map { draftItem ->
                        EditLine(
                            key = draftItem.id ?: newKey(),
                            id = draftItem.id,
                            done = draftItem.id?.let { doneById[it] } ?: false,
                            value = marked(draftItem.text),
                        )
                    },
                )
            } else {
                addAll(checklist.sortedBy { it.sortOrder }.map { EditLine(it.id, it.id, it.done, marked(it.text)) })
            }
        }
    }
    fun snapshotItems(): List<InlineItem> = lines.map { InlineItem(it.id, it.value.text.removePrefix(MARK)) }
    fun syncDraft() {
        onDraftChange?.invoke(title.text, snapshotItems())
    }
    LaunchedEffect(todo.id) { syncDraft() }

    val requesters = remember(todo.id) { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    // The field to focus once it is on screen: the title when the edit starts, or the item tapped.
    var pending by remember(todo.id) {
        val validItem = focusItem?.takeIf { id -> lines.any { it.id == id || it.key == id } }
        mutableStateOf<String?>(validItem ?: TITLE)
    }
    LaunchedEffect(pending) {
        val target = pending ?: return@LaunchedEffect
        // A new item's field exists only after the next frame; try a few.
        repeat(5) {
            withFrameNanos {}
            if (runCatching { requester(target).requestFocus() }.isSuccess) {
                pending = null
                return@LaunchedEffect
            }
        }
        pending = null
    }

    val commit by rememberUpdatedState(onCommit)
    val commitWithTicks by rememberUpdatedState(onCommitWithNewTicks)
    val shouldKeepDraft by rememberUpdatedState(keepDraftOnDispose)
    DisposableEffect(todo.id) {
        onDispose {
            val currentItems = snapshotItems()
            if (shouldKeepDraft()) {
                onDraftChange?.invoke(title.text, currentItems)
            } else {
                val newDone = lines.mapIndexedNotNull { idx, l -> if (l.id == null && l.done) idx else null }.toSet()
                val richCommit = commitWithTicks
                if (richCommit != null) {
                    richCommit(title.text, currentItems, newDone)
                } else {
                    commit(title.text, currentItems)
                }
            }
        }
    }
    val done by rememberUpdatedState(onDone)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) done() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    BackHandler { onDone() }

    /** Puts [text] into the field above line [i] (the title for the first), the cursor where they meet. */
    fun joinUp(i: Int, text: String) {
        lines.removeAt(i)
        if (i == 0) {
            val at = title.text.length
            title = TextFieldValue(title.text + text, TextRange(at))
            pending = TITLE
        } else {
            val above = lines[i - 1]
            val at = above.value.text.length
            lines[i - 1] = above.copy(value = TextFieldValue(above.value.text + text, TextRange(at)))
            pending = above.key
        }
        syncDraft()
    }

    /** New items from [parts], after line [after] (-1: right under the title); the cursor at the end of the last. */
    fun insertItems(after: Int, parts: List<String>) {
        val made = parts.map { EditLine(newKey(), null, false, marked(it)) }
        lines.addAll(after + 1, made)
        pending = made.last().key
        syncDraft()
    }

    val checklistProgress = if (lines.isNotEmpty()) lines.count { it.done }.toFloat() / lines.size else null
    val threadColor = cs.outline.copy(alpha = 0.34f)
    val doneThreadColor = cs.primary.copy(alpha = 0.50f)
    val reducedMotion = rememberReducedMotion()

    Column(
        modifier
            .fillMaxWidth()
            .glass(shape, glass, cs.primary.copy(alpha = 0.05f), elevation = 10.dp)
            .clip(shape)
            .border(1.4.dp, cs.primary.copy(alpha = 0.48f), shape)
            .then(if (reducedMotion) Modifier else Modifier.animateContentSize(Motion.soft()))
            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically) {
            // The real semantic check control, read-only while editing in place.
            CheckCircle(
                checked = false,
                important = todo.important,
                label = todo.title,
                onToggle = {},
                repeat = todo.kind == TodoKind.REPEAT_SOURCE,
                enabled = false,
                hasReminder = todo.remindTime != null,
                strongRemind = todo.strongRemind,
                checklistProgress = checklistProgress,
            )
            val titleStyle = todoTitleStyle.copy(color = cs.onSurface)
            Box(Modifier.weight(1f).padding(top = 6.dp, bottom = 6.dp)) {
                if (blankTitle && title.text.isEmpty()) Text("给新待办起个标题", style = titleStyle, color = cs.outline)
                BasicTextField(
                    value = title,
                    onValueChange = { v ->
                        if ('\n' !in v.text) {
                            title = v
                            syncDraft()
                            return@BasicTextField
                        }
                        // Enter, or lines pasted: what follows the first line becomes items at the top.
                        val parts = v.text.split('\n')
                        title = TextFieldValue(parts.first(), TextRange(parts.first().length))
                        insertItems(-1, parts.drop(1))
                    },
                    textStyle = titleStyle,
                    cursorBrush = SolidColor(cs.primary),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester(TITLE)),
                )
            }
        }
        lines.forEachIndexed { i, line ->
            key(line.key) {
                if (i > 0) RowDivider(startIndent = TodoCheckWidth)
                val isLast = i == lines.lastIndex
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .heightIn(min = 44.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val checkSource = remember { MutableInteractionSource() }
                    Box(
                        Modifier
                            .width(TodoCheckWidth)
                            .fillMaxHeight()
                            .drawBehind {
                                val x = size.width / 2f
                                val mid = size.height / 2f
                                val r = 7.dp.toPx()
                                val gap = 3.dp.toPx()
                                val w = 1.4.dp.toPx()
                                val topStart = if (i == 0) -6.dp.toPx() else 0f
                                drawLine(
                                    if (line.done) doneThreadColor else threadColor,
                                    Offset(x, topStart),
                                    Offset(x, (mid - r - gap).coerceAtLeast(topStart)),
                                    strokeWidth = w,
                                    cap = StrokeCap.Round,
                                )
                                if (!isLast) {
                                    drawLine(
                                        threadColor,
                                        Offset(x, (mid + r + gap).coerceAtMost(size.height)),
                                        Offset(x, size.height),
                                        strokeWidth = w,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                            .toggleable(
                                value = line.done,
                                interactionSource = checkSource,
                                indication = LocalIndication.current,
                                role = Role.Checkbox,
                            ) {
                                val idx = lines.indexOfFirst { it.key == line.key }
                                if (idx >= 0) {
                                    val cur = lines[idx]
                                    lines[idx] = cur.copy(done = !cur.done)
                                    cur.id?.let { id -> onToggleItem?.invoke(id) }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .clip(CheckNodeShape)
                                .background(if (line.done) cs.primary else cs.surfaceContainerHighest.copy(alpha = 0.35f))
                                .border(if (line.done) 0.dp else 1.4.dp, cs.outline, CheckNodeShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (line.done) Icon(Icons.Rounded.Check, null, tint = cs.onPrimary, modifier = Modifier.size(10.dp))
                        }
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .padding(start = 0.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
                    ) {
                        if (line.value.text.length <= 1) Text("检查项", style = checkItemStyle, color = cs.outline)
                        BasicTextField(
                            value = line.value,
                            onValueChange = { v ->
                                onItemChange(
                                    lines,
                                    line.key,
                                    v,
                                    ::joinUp,
                                    ::insertItems,
                                    onEmptyEnter = { at ->
                                        lines.removeAt(at)
                                        syncDraft()
                                        onDone()
                                    },
                                )
                                syncDraft()
                            },
                            textStyle = checkItemStyle.copy(
                                color = if (line.done) cs.outline else cs.onSurface,
                                textDecoration = if (line.done) TextDecoration.LineThrough else null,
                            ),
                            cursorBrush = SolidColor(cs.primary),
                            modifier = Modifier.fillMaxWidth().focusRequester(requester(line.key)),
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                if (lines.isEmpty()) "回车添加检查项" else "回车添加 · 空项回车结束 · 行首退格删除",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                color = cs.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.weight(1f),
            )
            if (onOpenDetail != null) {
                val detailSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(interactionSource = detailSource, indication = LocalIndication.current, role = Role.Button, onClick = onOpenDetail),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        Modifier
                            .heightIn(min = 34.dp)
                            .pressScale(detailSource, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.surfaceContainerHigh)
                            .border(0.75.dp, cs.outlineVariant, RoundedCornerShape(50))
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Outlined.OpenInFull, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(13.dp))
                        Text("展开详情", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                    }
                }
            }
            if (onUndo != null) {
                val undoSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(interactionSource = undoSource, indication = LocalIndication.current, role = Role.Button, onClick = onUndo),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .heightIn(min = 34.dp)
                            .pressScale(undoSource, 0.95f)
                            .clip(RoundedCornerShape(50))
                            .background(cs.surfaceContainerHigh)
                            .border(0.75.dp, cs.outlineVariant, RoundedCornerShape(50))
                            .padding(horizontal = 13.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("撤销", style = MaterialTheme.typography.labelLarge, color = cs.onSurface)
                    }
                }
            }
            val saveSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(interactionSource = saveSource, indication = LocalIndication.current, role = Role.Button, onClick = onDone),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .heightIn(min = 34.dp)
                        .pressScale(saveSource, 0.95f)
                        .clip(RoundedCornerShape(50))
                        .background(cs.primary)
                        .padding(horizontal = 15.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("保存", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onPrimary)
                }
            }
        }
    }
}

/** One checklist line being edited: [id] for an item already saved, [key] to tell lines apart on screen. */
internal data class EditLine(val key: String, val id: String?, val done: Boolean, val value: TextFieldValue)

/** Sits at the start of every item field; see [TodoInlineEditor]. */
internal const val MARK = "​"

private const val TITLE = "title"

private fun newKey() = UUID.randomUUID().toString()

private fun marked(text: String) = TextFieldValue(MARK + text, TextRange(MARK.length + text.length))

/**
 * Line [key] typed into: a Backspace that took the mark joins it upward, a line break splits it,
 * anything else is kept with the cursor held after the mark.
 *
 * The stable key, not the place in the list, finds the line: some keyboards deliver one Enter as
 * two changes, and the first may end the edit and take the line out. Looking the key up again
 * keeps the second change from writing to the row that moved into its place.
 */
internal fun onItemChange(
    lines: MutableList<EditLine>,
    key: String,
    v: TextFieldValue,
    joinUp: (Int, String) -> Unit,
    insertAfter: (Int, List<String>) -> Unit,
    onEmptyEnter: (Int) -> Unit,
) {
    val i = lines.indexOfFirst { it.key == key }
    if (i < 0) return
    val old = lines[i]
    val text = v.text
    if (!text.startsWith(MARK)) {
        if (old.value.text.removePrefix(MARK) == text) {
            // Backspace at the start: exactly the mark went.
            joinUp(i, text)
        } else {
            // The mark went with a selection typed over: put it back.
            lines[i] = old.copy(value = TextFieldValue(MARK + text, TextRange(v.selection.start + 1, v.selection.end + 1)))
        }
        return
    }
    val body = text.removePrefix(MARK)
    if ('\n' in body) {
        val parts = body.split('\n')
        if (parts.all { it.isEmpty() } && old.value.text.removePrefix(MARK).isEmpty()) {
            onEmptyEnter(i)
            return
        }
        lines[i] = old.copy(value = TextFieldValue(MARK + parts.first(), TextRange(MARK.length + parts.first().length)))
        insertAfter(i, parts.drop(1))
        return
    }
    val sel = TextRange(v.selection.start.coerceAtLeast(MARK.length), v.selection.end.coerceAtLeast(MARK.length))
    lines[i] = old.copy(value = v.copy(selection = sel))
}
