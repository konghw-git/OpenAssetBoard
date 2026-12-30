package com.assetboard.ui.notes

import com.assetboard.domain.AppClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.ripple
import com.assetboard.ui.components.glass
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.assetboard.data.Note
import com.assetboard.data.NoteText
import com.assetboard.data.NoteTopic
import com.assetboard.domain.Dates
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.domain.notes.NoteTags
import com.assetboard.ui.components.Motion
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import java.time.LocalDate

/** A topic's colour follows its place in the list, like the todo lists' do; 未归类 stays neutral. */
@Composable
fun topicColor(topics: List<NoteTopic>, topicId: String?): Color {
    val i = topics.indexOfFirst { it.id == topicId }
    return if (i < 0) MaterialTheme.colorScheme.onSurfaceVariant else AppTheme.extra.group(i)
}

/** Today's edits by the clock, older ones by the day. */
fun whenLabel(at: Long, now: Long = AppClock.millis()): String =
    if (Dates.daysBetween(at, now) == 0L) Dates.time(at) else Dates.relative(at, now)

/** "10月12日", with the year only when it is not this one. */
fun dayLabel(date: LocalDate, today: LocalDate = AppClock.today()): String =
    if (date.year == today.year) "${date.monthValue}月${date.dayOfMonth}日" else "${date.year}年${date.monthValue}月${date.dayOfMonth}日"

/** `#标签` in [color], excluding code spans and URL anchors via single-source [NoteTags.validTagsInLine]. */
fun tagged(text: String, color: Color): AnnotatedString = buildAnnotatedString {
    if ('#' !in text) {
        append(text)
        return@buildAnnotatedString
    }
    val doc = NoteMarkdown.parse(text)
    val ranges = doc.lines.flatMap { line -> NoteTags.validTagsInLine(text, line).map { it.first } }
        .sortedBy { it.first }
    var at = 0
    for (r in ranges) {
        if (r.first < at || r.last >= text.length) continue
        append(text.substring(at, r.first))
        withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) {
            append(text.substring(r.first, r.last + 1))
        }
        at = r.last + 1
    }
    append(text.substring(at))
}

/** A small rounded label in a topic's colour. */
@Composable
fun TopicTag(name: String, color: Color, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.11f)).padding(start = 7.dp, end = 9.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(name, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp))
    }
}

/** Compact inline checklist progress pill (e.g. "1/3") derived from [NoteMarkdown]. */
@Composable
private fun TaskProgressBadge(done: Int, total: Int, compact: Boolean = false, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val allDone = done == total
    val fg = if (allDone) cs.primary else cs.onSurfaceVariant
    val bg = if (allDone) cs.primary.copy(alpha = 0.11f) else cs.surfaceVariant.copy(alpha = 0.72f)
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Outlined.CheckBox, null, tint = fg, modifier = Modifier.size(if (compact) 11.dp else 12.dp))
        Text(
            "$done/$total",
            style = (if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium).merge(NumberStyle),
            color = fg,
            maxLines = 1,
        )
    }
}

val NoteCardShape = RoundedCornerShape(16.dp)

/**
 * The note title and excerpt get the full measure. Topic, checklist progress and edit time share
 * a quiet footer. [lifted] while being dragged; [selected] tints and rings it in the accent;
 * [draggable] adds a subtle trailing handle hint in custom-order mode.
 */
@Composable
fun NoteCard(
    note: Note,
    topics: List<NoteTopic>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTopic: Boolean = true,
    preview: AnnotatedString? = null,
    lifted: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    draggable: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val topic = topics.firstOrNull { it.id == note.topicId }
    val doc = remember(note.body) { NoteMarkdown.parse(note.body) }
    val title = remember(note.body) { note.title }
    val body = preview ?: remember(note.body, cs.primary) { tagged(NoteText.preview(note.body), cs.primary) }
    val taskTotal = doc.tasks.size
    val taskDone = doc.doneTasks
    val lift by animateFloatAsState(if (lifted) 1f else 0f, Motion.snappy(), label = "lift")
    val ring by animateColorAsState(
        when {
            selected -> cs.primary.copy(alpha = 0.72f)
            note.pinned -> cs.primary.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        tween(180),
        label = "noteRing",
    )
    val borderWidth = if (selected) 1.5.dp else 0.75.dp
    val tint = when {
        selected -> cs.primary.copy(alpha = 0.11f)
        note.pinned -> cs.primary.copy(alpha = 0.035f)
        else -> Color.Unspecified
    }
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .graphicsLayer { scaleX = 1f + 0.025f * lift; scaleY = scaleX }
            .glass(NoteCardShape, glass, tint, elevation = 24.dp * lift)
            .border(borderWidth, ring, NoteCardShape)
            .clip(NoteCardShape)
            .combinedClickable(interactionSource = source, indication = ripple(), onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = if (draggable) 10.dp else 16.dp, top = 13.dp, bottom = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.1).sp,
                        lineHeight = 22.sp,
                    ),
                    color = if (title == NoteText.UNTITLED) cs.onSurfaceVariant else cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (note.pinned) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(cs.primary.copy(alpha = 0.10f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.PushPin, "已置顶", tint = cs.primary, modifier = Modifier.size(12.dp))
                    }
                }
            }
            if (body.isNotEmpty()) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val showTopicPill = showTopic && topic != null
            val hasLeftMeta = showTopicPill || taskTotal > 0
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasLeftMeta) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showTopicPill && topic != null) {
                            val tColor = topicColor(topics, topic.id)
                            Row(
                                Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(50))
                                    .background(tColor.copy(alpha = 0.10f))
                                    .padding(start = 6.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(tColor))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    topic.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 112.dp),
                                )
                            }
                        }
                        if (taskTotal > 0) {
                            TaskProgressBadge(done = taskDone, total = taskTotal)
                        }
                    }
                }
                Text(
                    whenLabel(note.updatedAt),
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        if (draggable) {
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Outlined.DragHandle,
                contentDescription = null,
                tint = cs.onSurfaceVariant.copy(alpha = 0.42f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Two-column grid card for browsing notes visually: title, up to 4 lines of excerpt, and a bottom
 * meta row with topic dot, checklist progress and edit time. Pair with `Row(Modifier.height(IntrinsicSize.Max))`
 * and `Modifier.weight(1f).fillMaxHeight()` to keep cards in the same row height-aligned.
 */
@Composable
fun NoteGridCard(
    note: Note,
    topics: List<NoteTopic>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTopic: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val topic = topics.firstOrNull { it.id == note.topicId }
    val doc = remember(note.body) { NoteMarkdown.parse(note.body) }
    val title = remember(note.body) { note.title }
    val body = remember(note.body, cs.primary) { tagged(NoteText.preview(note.body), cs.primary) }
    val taskTotal = doc.tasks.size
    val taskDone = doc.doneTasks
    val ring by animateColorAsState(
        when {
            selected -> cs.primary.copy(alpha = 0.72f)
            note.pinned -> cs.primary.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        tween(180),
        label = "gridNoteRing",
    )
    val borderWidth = if (selected) 1.5.dp else 0.75.dp
    val tint = when {
        selected -> cs.primary.copy(alpha = 0.11f)
        note.pinned -> cs.primary.copy(alpha = 0.035f)
        else -> Color.Unspecified
    }
    Column(
        modifier
            .heightIn(min = 128.dp)
            .pressScale(source, 0.98f)
            .glass(NoteCardShape, glass, tint)
            .border(borderWidth, ring, NoteCardShape)
            .clip(NoteCardShape)
            .combinedClickable(interactionSource = source, indication = ripple(), onClick = onClick, onLongClick = onLongClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                    lineHeight = 20.sp,
                ),
                color = if (title == NoteText.UNTITLED) cs.onSurfaceVariant else cs.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (note.pinned) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Filled.PushPin,
                    "已置顶",
                    tint = cs.primary,
                    modifier = Modifier.padding(top = 3.dp).size(12.dp),
                )
            }
        }
        if (body.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = cs.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showTopic && topic != null) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(topicColor(topics, topic.id)))
            }
            if (taskTotal > 0) {
                TaskProgressBadge(done = taskDone, total = taskTotal, compact = true)
            }
            Spacer(Modifier.weight(1f))
            Text(
                whenLabel(note.updatedAt),
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** A diary day a note came from; tapping it opens that day. */
@Composable
fun SourceChip(date: LocalDate, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .pressScale(source, 0.96f)
            .clip(shape)
            .background(cs.tertiary.copy(alpha = 0.10f))
            .border(0.6.dp, cs.tertiary.copy(alpha = 0.22f), shape)
            .clickable(interactionSource = source, indication = ripple(bounded = true), onClick = onClick)
            .padding(start = 10.dp, end = 13.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Event, null, tint = cs.tertiary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text("${dayLabel(date)}的日记", style = MaterialTheme.typography.labelMedium.merge(NumberStyle), color = cs.tertiary)
    }
}
