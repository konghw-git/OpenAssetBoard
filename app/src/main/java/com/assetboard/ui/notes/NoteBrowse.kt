package com.assetboard.ui.notes

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.assetboard.data.Note
import com.assetboard.data.NoteText
import com.assetboard.data.NoteTopic
import com.assetboard.domain.notes.NoteMarkdown
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.components.EntrySearch
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.RowDivider
import com.assetboard.ui.components.SheetCloseButton
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.snippet
import com.assetboard.ui.theme.NumberStyle
import kotlinx.coroutines.flow.map

private val WHITESPACE_SPLIT = Regex("\\s+")

/** Splits a user search query into distinct non-empty whitespace-separated tokens. */
internal fun queryTerms(query: String): List<String> =
    query.trim().split(WHITESPACE_SPLIT).filter { it.isNotEmpty() }.distinct()

/** About 40 characters around the earliest hit of any token in [terms]. */
internal fun multiSnippet(body: String, terms: List<String>): String {
    if (body.isEmpty()) return ""
    if (terms.isEmpty()) return body.take(120).replace('\n', ' ')
    val hit = terms.mapNotNull { t ->
        body.indexOf(t, ignoreCase = true).takeIf { it >= 0 }?.let { it to t }
    }.minByOrNull { it.first } ?: return body.take(120).replace('\n', ' ')
    return snippet(body, hit.second)
}

/** Highlights every non-overlapping hit of any token in [terms], longest match first. */
internal fun multiHighlight(text: String, terms: List<String>, color: Color): AnnotatedString = buildAnnotatedString {
    val active = terms.filter { it.isNotEmpty() }.sortedByDescending { it.length }
    if (text.isEmpty() || active.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }
    val ranges = ArrayList<IntRange>()
    for (t in active) {
        var from = 0
        while (from <= text.length - t.length) {
            val found = text.indexOf(t, from, ignoreCase = true)
            if (found < 0) break
            val candidate = found until (found + t.length)
            if (ranges.none { candidate.first <= it.last && candidate.last >= it.first }) {
                ranges += candidate
            }
            from = found + t.length
        }
    }
    ranges.sortBy { it.first }
    var cursor = 0
    val span = SpanStyle(color = color, fontWeight = FontWeight.Bold, background = color.copy(alpha = 0.12f))
    for (r in ranges) {
        if (r.first < cursor) continue
        if (r.first > cursor) append(text.substring(cursor, r.first))
        withStyle(span) { append(text.substring(r.first, r.last + 1)) }
        cursor = r.last + 1
    }
    if (cursor < text.length) append(text.substring(cursor))
}

/** Full-text search over all live notes, pinned and recent first, with the hits highlighted. */
@Composable
fun NoteSearchScreen(onBack: () -> Unit, onOpen: (String) -> Unit) {
    val repo = LocalContainer.current.notes
    val topics by remember(repo) { repo.observeTopics() }.collectAsStateWithLifecycle(emptyList())
    val tint = MaterialTheme.colorScheme.primary
    EntrySearch(
        title = "搜索笔记", prompt = "搜索标题和正文，包括 #标签", countLabel = { "$it 篇笔记" },
        dateLabel = "更新日期",
        search = { q, from, to, limit ->
            val terms = queryTerms(q)
            if (terms.size <= 1) {
                repo.searchResults(q, from, to, limit)
            } else {
                val anchor = terms.maxBy { it.length }
                repo.searchResults(anchor, from, to, Int.MAX_VALUE).map { rows ->
                    rows.filter { n -> terms.all { t -> n.body.contains(t, ignoreCase = true) } }.take(limit)
                }
            }
        },
        rowKey = { it.id }, onBack = onBack,
        reader = { note, term, close ->
            val titleEnd = remember(note.body) { NoteMarkdown.parse(note.body).titleLine?.end ?: 0 }
            SearchEntryReader(note.title, note.body, term, isNote = true, onBack = close,
                onOpen = { close(); onOpen(note.id) }, previewStart = titleEnd)
        },
    ) { note, term, read ->
        val terms = remember(term) { queryTerms(term) }
        val body = remember(note.body, terms, tint) {
            val doc = NoteMarkdown.parse(note.body)
            val titleEnd = doc.titleLine?.end ?: 0
            val rawRest = if (titleEnd < note.body.length) note.body.substring(titleEnd).trim() else ""
            val cleanRest = NoteMarkdown.plainText(rawRest).trim()
            if (cleanRest.isEmpty()) AnnotatedString("")
            else multiHighlight(multiSnippet(cleanRest, terms), terms, tint)
        }
        NoteCard(note, topics, read, preview = body)
    }
}

/**
 * Picks the note an extract goes to: live notes, pinned and recent first, filtered by what is
 * typed. A page of the diary's extract sheet, so there is never a dialog over the sheet.
 */
@Composable
fun NotePicker(
    notes: List<Note>,
    topics: List<NoteTopic>,
    onBack: () -> Unit,
    onPick: (Note) -> Unit,
    modifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    var q by rememberSaveable { mutableStateOf("") }
    val cs = MaterialTheme.colorScheme
    val shown = remember(notes, q) {
        val terms = queryTerms(q)
        if (terms.isEmpty()) notes else notes.filter { n -> terms.all { t -> n.body.contains(t, ignoreCase = true) } }
    }
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeaderAction(Icons.AutoMirrored.Filled.ArrowBack, "返回勾选", onBack)
            Spacer(Modifier.width(4.dp))
            Text(
                "追加到哪篇笔记？",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (onClose != null) {
                SheetCloseButton(onClick = onClose, description = "关闭")
            }
        }
        OutlinedTextField(
            q, { q = it }, singleLine = true, placeholder = { Text("搜索笔记") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = if (q.isEmpty()) null else ({
                IconButton(onClick = { q = "" }) { Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp)) }
            }),
            shape = RoundedCornerShape(50),
            colors = glassFieldColors(),
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp),
        )
        if (shown.isEmpty()) {
            Text(
                if (notes.isEmpty()) "还没有笔记，先存为新笔记吧" else "没有找到",
                color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
            )
        } else {
            val barState = rememberLazyListState()
            SheetGroupCard(contentPadding = PaddingValues(vertical = 4.dp, horizontal = 4.dp)) {
                LazyColumn(Modifier.heightIn(max = 400.dp).scrollIndicator(barState), state = barState) {
                    itemsIndexed(shown, key = { _, n -> n.id }) { index, n ->
                        if (index > 0) RowDivider(startIndent = 44.dp)
                        val topic = topics.firstOrNull { it.id == n.topicId }
                        val dotColor = topicColor(topics, topic?.id)
                        val rowSource = remember { MutableInteractionSource() }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .pressScale(rowSource, 0.985f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    interactionSource = rowSource,
                                    indication = LocalIndication.current,
                                ) { onPick(n) }
                                .heightIn(min = 54.dp)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(18.dp).clip(CircleShape).background(dotColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    n.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOf(topic?.name ?: "未归类", whenLabel(n.updatedAt)).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall.merge(NumberStyle),
                                    color = cs.onSurfaceVariant,
                                )
                            }
                            if (n.pinned) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(cs.primary.copy(alpha = 0.11f))
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Filled.PushPin, "已置顶", tint = cs.primary, modifier = Modifier.size(13.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The title a note extracted from [date] gets when none is typed. */
fun extractTitle(date: java.time.LocalDate): String = "${dayLabel(date)} 日记摘录"

/**
 * Where an extract comes from: how the sheet names it, the title a new note gets when none is
 * typed, the header of an appended block and the source the note records.
 */
data class ExtractOrigin(val label: String, val defaultTitle: String, val blockHeader: String, val source: com.assetboard.data.SourceRef) {
    companion object {
        fun day(date: java.time.LocalDate) = ExtractOrigin("${dayLabel(date)}的日记", extractTitle(date), date.toString(), com.assetboard.data.SourceRef.day(date))
    }
}

/**
 * The extract as it will read in the note: always a title line of its own ([title], or
 * [fallback] when it is blank), so a long paragraph never becomes the title.
 */
fun extractBody(title: String, fallback: String, paragraphs: List<String>): String =
    (title.trim().ifEmpty { fallback }) + "\n\n" + paragraphs.joinToString("\n\n")

/** The block an append adds, headed by where it came from. */
fun extractBlock(header: String, paragraphs: List<String>): String = NoteText.block(header, paragraphs.joinToString("\n\n"))
