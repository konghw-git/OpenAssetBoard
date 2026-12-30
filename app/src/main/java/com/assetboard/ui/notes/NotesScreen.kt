package com.assetboard.ui.notes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Drafts
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected as selectedSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.assetboard.AppContainer
import com.assetboard.data.Note
import com.assetboard.data.NoteDraft
import com.assetboard.data.NoteText
import com.assetboard.data.NoteTopic
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import com.assetboard.domain.notes.NoteTags
import com.assetboard.ui.ActionViewModel
import com.assetboard.ui.LocalContainer
import com.assetboard.ui.TabPageBottomInset
import com.assetboard.ui.components.CarryBadge
import com.assetboard.ui.components.ConfirmDialog
import com.assetboard.ui.components.ErrorDialog
import com.assetboard.ui.components.GlassSheet
import com.assetboard.ui.components.GlassSnackbarHost
import com.assetboard.ui.components.HeaderAction
import com.assetboard.ui.components.LocalAmbient
import com.assetboard.ui.components.LocalBackdrop
import com.assetboard.ui.components.LocalDust
import com.assetboard.ui.components.PrimaryActionButton
import com.assetboard.ui.components.PullToCreateBox
import com.assetboard.ui.components.RecoveryDraftPreview
import com.assetboard.ui.components.SettingsAction
import com.assetboard.ui.components.SheetGroupCard
import com.assetboard.ui.components.SheetHeader
import com.assetboard.ui.components.SwipeAction
import com.assetboard.ui.components.SwipeActionsBox
import com.assetboard.ui.components.TabHeader
import com.assetboard.ui.components.UndoEvent
import com.assetboard.ui.components.UndoMessages
import com.assetboard.ui.components.ambient
import com.assetboard.ui.components.appear
import com.assetboard.ui.components.backdropSource
import com.assetboard.ui.components.contrastingInkOn
import com.assetboard.ui.components.dissolvable
import com.assetboard.ui.components.foldedAway
import com.assetboard.ui.components.frosted
import com.assetboard.ui.components.glass
import com.assetboard.ui.components.glassFieldColors
import com.assetboard.ui.components.pressScale
import com.assetboard.ui.components.rememberAmbient
import com.assetboard.ui.components.rememberBackdrop
import com.assetboard.ui.components.rememberPullToCreate
import com.assetboard.ui.components.rememberReorderState
import com.assetboard.ui.components.rememberSheetAction
import com.assetboard.ui.components.rememberSheetDismiss
import com.assetboard.ui.components.rememberSwipeGroup
import com.assetboard.ui.components.reorderable
import com.assetboard.ui.components.scrollIndicator
import com.assetboard.ui.components.stackUnder
import com.assetboard.ui.components.verticalScrollWithIndicator
import com.assetboard.ui.theme.AppTheme
import com.assetboard.ui.theme.NumberStyle
import com.assetboard.ui.todo.rememberToday
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** How the list is ordered. Only the hand-set order can be changed by dragging. */
enum class NoteSort(val label: String, val note: String) {
    UPDATED("最近更新", "改过的笔记排到前面"),
    CREATED("最近创建", "新写的排到前面"),
    CUSTOM("自定义顺序", "长按拖动排序，按住不动是多选；新笔记排在最上面"),
}

/** Whether the notes tab shows a single-column list or a two-column card grid. */
enum class NoteLayout(val label: String) {
    LIST("列表视图"),
    GRID("双列视图"),
}

class NotesViewModel(private val container: AppContainer) : ActionViewModel(container) {
    private val notes = container.notes
    val topics: StateFlow<List<NoteTopic>> = notes.observeTopics().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val all: StateFlow<List<Note>?> = notes.observeNotes().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val drafts: StateFlow<List<NoteDraft>> = notes.observeDrafts().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** [ALL], [UNSORTED] or a topic id; kept while the tab is swiped away. */
    val filter = MutableStateFlow(ALL)

    /** Active `#tag` filter (without leading `#`), combined with [filter]. */
    val tagFilter = MutableStateFlow<String?>(null)

    /** Corpus-wide `#tag` counts sorted by note frequency descending, then alphabetically. */
    val allTags: StateFlow<List<Pair<String, Int>>> = all
        .map { list -> NoteTags.collectCounts(list.orEmpty().map { it.body }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sort = MutableStateFlow(
        runCatching { NoteSort.valueOf(container.settings.string(KEY_SORT) ?: "") }.getOrDefault(NoteSort.UPDATED),
    )

    private val _layout = MutableStateFlow(
        runCatching { NoteLayout.valueOf(container.settings.string(KEY_LAYOUT) ?: "") }.getOrDefault(NoteLayout.LIST),
    )
    val layout: StateFlow<NoteLayout> = _layout.asStateFlow()

    private val _events = MutableSharedFlow<UndoEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UndoEvent> = _events

    private val reviewId = MutableStateFlow<String?>(null)
    private var reviewDay: LocalDate? = null
    /** Today's review card, kept live as the note changes. */
    val review: StateFlow<Note?> = combine(all, reviewId) { list, id -> list?.firstOrNull { it.id == id && !it.pinned } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Picks (or reloads) today's review. Runs on every resume and whenever the list changes, so
     * a pick that was deleted or pinned meanwhile is replaced. Failing quietly is fine: the card
     * is a nicety.
     */
    fun refreshReview(today: LocalDate) = launchBound {
        val list = all.value ?: return@launchBound
        val id = reviewId.value
        if (reviewDay == today && (id == null || list.any { it.id == id && !it.pinned })) return@launchBound
        reviewId.value = runCatching { notes.reviewPick(today)?.id }.getOrNull()
        reviewDay = today
    }

    fun openReview(n: Note) = launchBound { runCatching { notes.setReviewed(n.id) } }

    fun dismissReview(n: Note, today: LocalDate) = action {
        notes.dismissReview(today, n.id)
        reviewId.value = null
    }

    fun setSort(s: NoteSort) {
        container.settings.putString(KEY_SORT, s.name)
        sort.value = s
    }

    fun setLayout(value: NoteLayout) {
        container.settings.putString(KEY_LAYOUT, value.name)
        _layout.value = value
    }

    fun toggleLayout() = setLayout(if (_layout.value == NoteLayout.LIST) NoteLayout.GRID else NoteLayout.LIST)

    /** The selected notes to the trash together, with one undo. */
    fun deleteMany(ids: List<String>) = action {
        if (ids.isEmpty()) return@action
        val batch = notes.deleteMany(ids)
        _events.tryEmit(UndoEvent("${ids.size} 篇笔记已移到回收站") { notes.restore(batch) })
    }

    fun draftToNote(d: NoteDraft, onDone: (String) -> Unit) = action { onDone(notes.draftToNote(d.id)) }
    fun discardDraft(d: NoteDraft) = action { notes.discardDraft(d.id) }

    fun togglePin(n: Note) = action { notes.setPinned(n.id, !n.pinned) }

    /** Creates a note from the quick-capture sheet through [NoteRepository]. */
    fun quickCreate(body: String, topicId: String?, announce: Boolean = true, onDone: (String) -> Unit = {}) = action {
        val clean = body.trim()
        if (clean.isEmpty()) return@action
        val id = notes.create(clean, source = null, topicId = topicId)
        if (announce) _events.tryEmit(UndoEvent("已记下笔记"))
        onDone(id)
    }

    fun fileNotes(ids: List<String>, topic: String?, newName: String?, onFiled: () -> Unit) = action(onFiled) {
        val count = notes.fileNotes(ids, topic, newName)
        _events.tryEmit(UndoEvent(if (count == 0) "没有需要移动的笔记" else "已移动 ${count} 篇笔记"))
    }
    fun createTopic(name: String, onCreated: (String) -> Unit = {}) = action { onCreated(notes.createTopic(name)) }
    fun renameTopic(id: String, name: String) = action { notes.renameTopic(id, name) }
    fun reorder(ids: List<String>) = action { notes.reorder(ids) }
    fun reorderTopics(ids: List<String>) = action { notes.reorderTopics(ids) }

    /** The topic goes and its notes fall to 未归类; one undo brings the topic back. */
    fun deleteTopic(id: String) = action {
        val d = notes.deleteTopic(id) ?: return@action
        _events.tryEmit(UndoEvent("主题「${d.topic.name}」已删除，笔记移到未归类") { notes.undoDeleteTopic(d) })
    }

    fun delete(n: Note) = action {
        val batch = notes.delete(n.id)
        val t = n.title.let { if (it.length > 12) it.take(12) + "…" else it }
        _events.tryEmit(UndoEvent("《$t》已移到回收站") { notes.restore(batch) })
    }

    fun undo(e: UndoEvent) {
        val u = e.undo ?: return
        action { u() }
    }

    companion object {
        const val ALL = "*"
        const val UNSORTED = "-"
        private const val KEY_SORT = "note_sort"
        private const val KEY_LAYOUT = "note_layout"
    }
}

/** The dust and swipe key of a note's card. */
private fun noteKey(id: String) = "note:$id"

/**
 * The notes tab: browse notes in single-column list or two-column grid view, filter by horizontal
 * topic capsules in one tap, and manage topics from a clean bottom sheet. Writing happens on its
 * own page and searching on another, so nothing here takes the keyboard and swiping between tabs
 * never fights with typing.
 */
@Composable
fun NotesScreen(
    onOpen: (String) -> Unit,
    onNew: (topicId: String?) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
) {
    val container = LocalContainer.current
    val vm: NotesViewModel = viewModel { NotesViewModel(container) }
    val topics by vm.topics.collectAsStateWithLifecycle()
    val all by vm.all.collectAsStateWithLifecycle()
    val drafts by vm.drafts.collectAsStateWithLifecycle()
    val filterRaw by vm.filter.collectAsStateWithLifecycle()
    val tagFilterRaw by vm.tagFilter.collectAsStateWithLifecycle()
    val allTags by vm.allTags.collectAsStateWithLifecycle()
    val sort by vm.sort.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val today = rememberToday()
    LaunchedEffect(today, all) { vm.refreshReview(today) }
    var draftsOpen by rememberSaveable { mutableStateOf(false) }
    var manageTopicsOpen by rememberSaveable { mutableStateOf(false) }
    var tagSheetOpen by rememberSaveable { mutableStateOf(false) }
    var quickNoteOpen by rememberSaveable { mutableStateOf(false) }
    var filingIds by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    ErrorDialog(error) { vm.error.value = null }
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    val snackbar = remember { SnackbarHostState() }
    UndoMessages(vm.events, snackbar, vm::undo)
    val backdrop = rememberBackdrop()
    val ambient = rememberAmbient()
    val swipe = rememberSwipeGroup()
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) { if (listState.isScrollInProgress) swipe.closeAll() }

    // A topic deleted meanwhile falls back to everything.
    val filter = if (filterRaw == NotesViewModel.ALL || filterRaw == NotesViewModel.UNSORTED || topics.any { it.id == filterRaw }) filterRaw else NotesViewModel.ALL
    val activeTag = tagFilterRaw?.takeIf { t -> allTags.any { it.first == t } }
    LaunchedEffect(allTags, tagFilterRaw) {
        if (tagFilterRaw != null && allTags.none { it.first == tagFilterRaw }) {
            vm.tagFilter.value = null
        }
    }
    // The selected notes' ids; a note gone meanwhile (deleted elsewhere, an undo) drops out.
    var selection by remember { mutableStateOf(setOf<String>()) }
    BackHandler(selection.isNotEmpty()) { selection = emptySet() }
    val notes = all.orEmpty()
    LaunchedEffect(all) {
        val live = all?.mapTo(hashSetOf()) { it.id } ?: return@LaunchedEffect
        if (selection.isNotEmpty()) selection = selection.intersect(live)
        if (filingIds.isNotEmpty()) filingIds = filingIds.filterTo(arrayListOf()) { it in live }
    }
    LaunchedEffect(filter, activeTag) { selection = emptySet() }
    val counts = remember(notes) { notes.groupingBy { it.topicId }.eachCount() }
    val tagsByNoteId = remember(notes) { notes.associate { it.id to NoteTags.extract(it.body).toSet() } }
    val byTopic = remember(notes, filter) {
        when (filter) {
            NotesViewModel.ALL -> notes
            NotesViewModel.UNSORTED -> notes.filter { it.topicId == null }
            else -> notes.filter { it.topicId == filter }
        }
    }
    val scopedTags = remember(byTopic, activeTag) {
        val countsInScope = NoteTags.collectCounts(byTopic.map { it.body })
        if (activeTag != null && countsInScope.none { it.first == activeTag }) {
            listOf(activeTag to 0) + countsInScope
        } else {
            countsInScope
        }
    }
    val shown = remember(byTopic, activeTag, sort, tagsByNoteId) {
        val picked = if (activeTag == null) byTopic else byTopic.filter { activeTag in tagsByNoteId[it.id].orEmpty() }
        when (sort) {
            NoteSort.CUSTOM -> picked
            NoteSort.UPDATED -> picked.sortedByDescending { it.updatedAt }
            NoteSort.CREATED -> picked.sortedByDescending { it.createdAt }
        }
    }
    // The order on screen; a drag rearranges it here and saves it on release.
    var order by remember(shown) { mutableStateOf(shown) }
    // Picking up one of several selected notes carries the others of its section (pinned or not)
    // along: they fold away while it moves and land right after it, in their order.
    var carried by remember(shown) { mutableStateOf(emptyList<Note>()) }
    val custom = sort == NoteSort.CUSTOM && layout == NoteLayout.LIST
    val reorder = rememberReorderState(
        listState,
        onMove = { from, to ->
            val a = order.indexOfFirst { noteKey(it.id) == from }
            val b = order.indexOfFirst { noteKey(it.id) == to }
            if (a < 0 || b < 0 || order[a].pinned != order[b].pinned) {
                false
            } else {
                order = order.toMutableList().apply { add(b, removeAt(a)) }
                true
            }
        },
        onDrop = { key ->
            if (carried.isNotEmpty()) {
                val rest = order - carried.toSet()
                val at = rest.indexOfFirst { noteKey(it.id) == key }
                if (at >= 0) order = rest.toMutableList().apply { addAll(at + 1, carried) }
            }
            carried = emptyList()
            val moved = order.firstOrNull { noteKey(it.id) == key } ?: return@rememberReorderState
            vm.reorder(order.filter { it.pinned == moved.pinned }.map { it.id })
        },
        // Held without moving: the long press selects.
        onHold = { key ->
            carried = emptyList()
            order.firstOrNull { noteKey(it.id) == key }?.let { n -> selection = if (n.id in selection) selection - n.id else selection + n.id }
        },
        onStart = start@{ key ->
            val me = order.firstOrNull { noteKey(it.id) == key }
            if (me == null || me.id !in selection || selection.size < 2) return@start
            carried = order.filter { it.id != me.id && it.id in selection && it.pinned == me.pinned }
        },
    )
    // Pull the list down to start a note, in the topic being looked at; not while selecting or dragging.
    val newNote: () -> Unit = {
        onNew(filter.takeIf { it != NotesViewModel.ALL && it != NotesViewModel.UNSORTED })
    }
    val pull = rememberPullToCreate(enabled = selection.isEmpty() && reorder.dragging == null, onCreate = newNote)
    val pinSwipeColor = if (dark) cs.primaryContainer else cs.primary
    val topicSwipeColor = if (dark) cs.tertiaryContainer else cs.tertiary

    Box(Modifier.fillMaxSize().ambient(ambient)) {
        CompositionLocalProvider(LocalAmbient provides ambient) {
            Box(Modifier.fillMaxSize().backdropSource(backdrop)) {
                Scaffold(
                    containerColor = Color.Transparent,
                    topBar = {
                        if (selection.isNotEmpty()) {
                            TabHeader("已选 ${selection.size} 篇", if (custom) "拖动选中的一篇，其余跟着一起走" else "点按卡片可继续多选") {
                                HeaderAction(Icons.AutoMirrored.Outlined.Label, "批量设置主题", { filingIds = ArrayList(selection) })
                                val dust = LocalDust.current
                                val scope = rememberCoroutineScope()
                                HeaderAction(Icons.Outlined.Delete, "删除选中的笔记", {
                                    // In the order they show, so an undo brings them back as they were;
                                    // the cards turn to dust first, as a swiped one does.
                                    val ids = order.filter { it.id in selection }.map { it.id }
                                    selection = emptySet()
                                    scope.launch {
                                        dust?.dissolve(ids.map(::noteKey))
                                        vm.deleteMany(ids)
                                    }
                                }, tint = cs.error)
                                HeaderAction(Icons.Default.Close, "取消选择", { selection = emptySet() })
                            }
                        } else {
                            TabHeader(
                                titleContent = { NotesArtTitle() },
                                subtitle = subtitle(notes.size, topics.size),
                            ) {
                                HeaderAction(Icons.Outlined.Search, "搜索笔记", onSearch)
                                HeaderAction(
                                    icon = if (layout == NoteLayout.LIST) Icons.Outlined.GridView else Icons.Outlined.ViewAgenda,
                                    description = if (layout == NoteLayout.LIST) "切换为双列视图" else "切换为列表视图",
                                    onClick = vm::toggleLayout,
                                )
                                SortAction(sort, vm::setSort)
                                SettingsAction(onSettings)
                            }
                        }
                    },
                ) { padding ->
                    val list = all
                    PullToCreateBox(pull, "下拉新建笔记", "松手新建笔记", Modifier.fillMaxSize().padding(padding)) {
                        LazyColumn(
                            Modifier.fillMaxSize().scrollIndicator(listState),
                            state = listState,
                            contentPadding = PaddingValues(
                                bottom = TabPageBottomInset + 84.dp,
                            ),
                            verticalArrangement = Arrangement.Top,
                        ) {
                            item(key = "topics") {
                                TopicFilterRail(
                                    topics = topics,
                                    counts = counts,
                                    totalCount = notes.size,
                                    filter = filter,
                                    tagCount = scopedTags.size,
                                    activeTag = activeTag,
                                    onSelect = { vm.filter.value = it },
                                    onOpenTags = { tagSheetOpen = true },
                                    onManage = { manageTopicsOpen = true },
                                    modifier = Modifier.appear(0),
                                )
                            }
                            if (activeTag != null) {
                                item(key = "activeTag") {
                                    ActiveTagBanner(
                                        tag = activeTag,
                                        matchCount = shown.size,
                                        onPickOther = { tagSheetOpen = true },
                                        onClear = { vm.tagFilter.value = null },
                                        modifier = Modifier.animateItem().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                                    )
                                }
                            }
                            if (drafts.isNotEmpty()) {
                                item(key = "drafts") {
                                    DraftBanner(
                                        drafts.size,
                                        Modifier.animateItem().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                                    ) { draftsOpen = true }
                                }
                            }
                            review?.takeIf { filter == NotesViewModel.ALL && activeTag == null }?.let { r ->
                                item(key = "review") {
                                    ReviewCard(
                                        r,
                                        onOpen = { vm.openReview(r); onOpen(r.id) },
                                        onDismiss = { vm.dismissReview(r, today) },
                                        modifier = Modifier.animateItem().padding(horizontal = 16.dp).padding(bottom = 10.dp),
                                    )
                                }
                            }
                            when {
                                list == null -> Unit
                                notes.isEmpty() -> item(key = "empty") {
                                    EmptyNotes("还没有笔记", newNote, Modifier.appear(1).padding(horizontal = 16.dp))
                                }
                                shown.isEmpty() -> item(key = "emptyTopic") {
                                    if (activeTag != null) {
                                        EmptyNotes(
                                            title = "没有带 #$activeTag 标签的笔记",
                                            onNew = { vm.tagFilter.value = null },
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            actionLabel = "清除标签筛选",
                                        )
                                    } else {
                                        EmptyNotes(
                                            if (filter == NotesViewModel.UNSORTED) "所有笔记都有主题了" else "这个主题下还没有笔记",
                                            newNote,
                                            Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                                else -> {
                                    val pinned = order.filter { it.pinned }
                                    val rest = order.filterNot { it.pinned }
                                    val showTopic = filter == NotesViewModel.ALL
                                    val selecting = selection.isNotEmpty()
                                    val stackColor = cs.primary
                                    fun toggleSelection(id: String) {
                                        selection = if (id in selection) selection - id else selection + id
                                    }

                                    if (layout == NoteLayout.GRID) {
                                        val gridRow: @Composable LazyItemScope.(List<Note>) -> Unit = { pair ->
                                            Row(
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Max)
                                                    .animateItem()
                                                    .padding(horizontal = 16.dp)
                                                    .padding(bottom = 10.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                pair.forEach { n ->
                                                    NoteGridCard(
                                                        note = n,
                                                        topics = topics,
                                                        onClick = { if (selecting) toggleSelection(n.id) else onOpen(n.id) },
                                                        onLongClick = { toggleSelection(n.id) },
                                                        showTopic = showTopic,
                                                        selected = n.id in selection,
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .fillMaxHeight()
                                                            .dissolvable(noteKey(n.id)),
                                                    )
                                                }
                                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                                            }
                                        }
                                        if (pinned.isNotEmpty()) {
                                            item(key = "pinnedLabel") { Label("置顶", Modifier.animateItem().padding(horizontal = 16.dp)) }
                                            items(pinned.chunked(2), key = { "grid:${it.first().id}" }) { gridRow(it) }
                                            if (rest.isNotEmpty()) {
                                                item(key = "restLabel") {
                                                    Label(
                                                        if (sort == NoteSort.CUSTOM) "笔记" else sort.label,
                                                        Modifier.animateItem().padding(horizontal = 16.dp).padding(top = 6.dp),
                                                    )
                                                }
                                            }
                                        }
                                        items(rest.chunked(2), key = { "grid:${it.first().id}" }) { gridRow(it) }
                                    } else {
                                        val card: @Composable LazyItemScope.(Note) -> Unit = { n ->
                                            val key = noteKey(n.id)
                                            val dragged = reorder.dragging == key
                                            val stack = if (dragged) carried.size else 0
                                            Box(
                                                Modifier
                                                    .padding(horizontal = 16.dp)
                                                    .then(if (n in carried) Modifier.foldedAway() else Modifier)
                                                    .padding(bottom = 8.dp)
                                                    .zIndex(if (reorder.isLifted(key)) 1f else 0f)
                                                    .graphicsLayer { translationY = reorder.translationOf(key) }
                                                    .then(if (dragged) Modifier else Modifier.animateItem())
                                                    // The notes carried along peek out under the one held.
                                                    .then(if (stack > 0) Modifier.drawBehind { stackUnder(stack, stackColor, side = 0f, top = 0f, corner = 16.dp.toPx()) } else Modifier),
                                            ) {
                                                SwipeActionsBox(
                                                    key = key,
                                                    group = swipe,
                                                    shape = NoteCardShape,
                                                    actions = listOf(
                                                        SwipeAction(
                                                            if (n.pinned) "取消置顶" else "置顶",
                                                            if (n.pinned) Icons.Outlined.PushPin else Icons.Filled.PushPin,
                                                            pinSwipeColor,
                                                        ) { vm.togglePin(n) },
                                                        SwipeAction(
                                                            "主题",
                                                            Icons.AutoMirrored.Outlined.Label,
                                                            topicSwipeColor,
                                                        ) { filingIds = arrayListOf(n.id) },
                                                    ),
                                                    onDelete = { vm.delete(n) },
                                                    enabled = reorder.dragging == null && !selecting,
                                                ) {
                                                    NoteCard(
                                                        n, topics,
                                                        onClick = {
                                                            when {
                                                                // The lift after a long press that picked the card up (and selected it, held still).
                                                                reorder.ownsClick(key) -> {}
                                                                selecting -> toggleSelection(n.id)
                                                                else -> onOpen(n.id)
                                                            }
                                                        },
                                                        modifier = Modifier.reorderable(reorder, key, enabled = custom),
                                                        showTopic = showTopic,
                                                        lifted = dragged,
                                                        // Where a long press cannot pick the card up, it only selects.
                                                        onLongClick = if (custom) null else ({ toggleSelection(n.id) }),
                                                        selected = n.id in selection,
                                                        draggable = custom,
                                                    )
                                                }
                                                if (stack > 0) {
                                                    CarryBadge(
                                                        "${stack + 1} 篇",
                                                        Modifier.align(Alignment.TopEnd).padding(end = 10.dp).graphicsLayer { translationY = -6.dp.toPx() },
                                                    )
                                                }
                                            }
                                        }
                                        if (pinned.isNotEmpty()) {
                                            item(key = "pinnedLabel") { Label("置顶", Modifier.animateItem().padding(horizontal = 16.dp)) }
                                            items(pinned, key = { noteKey(it.id) }) { card(it) }
                                            if (rest.isNotEmpty()) {
                                                item(key = "restLabel") {
                                                    Label(
                                                        if (custom) "笔记" else sort.label,
                                                        Modifier.animateItem().padding(horizontal = 16.dp).padding(top = 8.dp),
                                                    )
                                                }
                                            }
                                        }
                                        items(rest, key = { noteKey(it.id) }) { card(it) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (listState.canScrollForward && selection.isEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(TabPageBottomInset + 72.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                1f to cs.background.copy(alpha = 0.56f),
                            ),
                        ),
                )
            }
            CompositionLocalProvider(LocalBackdrop provides backdrop) {
                if (selection.isEmpty()) {
                    Row(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = TabPageBottomInset + 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickNoteFab(onClick = { quickNoteOpen = true })
                        PrimaryActionButton(
                            Icons.Outlined.Edit,
                            "新建笔记",
                            newNote,
                        )
                    }
                }
                GlassSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = TabPageBottomInset), backdrop)
            }
        }
    }

    if (manageTopicsOpen) {
        TopicManageSheet(
            topics = topics,
            counts = counts,
            onCreate = { name -> vm.createTopic(name) },
            onRename = { id, name -> vm.renameTopic(id, name) },
            onReorder = { ids -> vm.reorderTopics(ids) },
            onDelete = { id -> vm.deleteTopic(id) },
            onDismiss = { manageTopicsOpen = false },
            undoEvents = vm.events,
            onUndo = vm::undo,
        )
    }
    if (filingIds.isNotEmpty()) {
        val picked = notes.filter { it.id in filingIds }
        if (picked.isNotEmpty()) {
            val current = picked.map { it.topicId ?: NotesViewModel.UNSORTED }.distinct().singleOrNull().orEmpty()
            fun file(topic: String?, newName: String? = null) {
                vm.fileNotes(filingIds, topic, newName) {
                    filingIds = arrayListOf()
                    selection = emptySet()
                }
            }
            TopicSheet(
                if (picked.size == 1) "放到哪个主题" else "将 ${picked.size} 篇笔记放到主题",
                topics, counts, current, showAll = false,
                onPick = { file(it.takeIf { key -> key != NotesViewModel.UNSORTED }) },
                onCreate = { file(null, it) },
                onDismiss = { filingIds = arrayListOf() },
            )
        }
    }
    if (draftsOpen) {
        DraftsSheet(
            drafts, notes,
            onDismiss = { draftsOpen = false },
            onToNote = { d -> vm.draftToNote(d) { id -> draftsOpen = false; onOpen(id) } },
            onOpenNote = { id -> draftsOpen = false; onOpen(id) },
            onDiscard = vm::discardDraft,
        )
    }
    if (tagSheetOpen) {
        TagFilterSheet(
            tags = scopedTags,
            selected = activeTag,
            onPick = { tag ->
                vm.tagFilter.value = tag
                tagSheetOpen = false
            },
            onDismiss = { tagSheetOpen = false },
        )
    }
    if (quickNoteOpen) {
        val initialTopic = filter.takeIf { it != NotesViewModel.ALL && it != NotesViewModel.UNSORTED }
        QuickNoteSheet(
            topics = topics,
            initialTopicId = initialTopic,
            topTags = remember(allTags) { allTags.take(5).map { it.first } },
            onSave = { body, topicId ->
                quickNoteOpen = false
                vm.quickCreate(body, topicId, announce = true)
            },
            onExpand = { body, topicId ->
                quickNoteOpen = false
                if (body.isBlank()) {
                    onNew(topicId)
                } else {
                    vm.quickCreate(body, topicId, announce = false) { id -> onOpen(id) }
                }
            },
            onDismiss = { quickNoteOpen = false },
        )
    }
}

private fun subtitle(notes: Int, topics: Int): String = when {
    notes == 0 -> "把值得留下的想法沉淀下来"
    topics == 0 -> "$notes 篇笔记"
    else -> "$notes 篇笔记 · $topics 个主题"
}

/**
 * Horizontal topic capsule rail for one-tap filtering, with a trailing icon button to manage topics.
 * Long-pressing any real topic capsule also opens the topic management sheet.
 */
@Composable
private fun TopicFilterRail(
    topics: List<NoteTopic>,
    counts: Map<String?, Int>,
    totalCount: Int,
    filter: String,
    tagCount: Int,
    activeTag: String?,
    onSelect: (String) -> Unit,
    onOpenTags: () -> Unit,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val showUnsorted = topics.isNotEmpty() && ((counts[null] ?: 0) > 0 || filter == NotesViewModel.UNSORTED)
    LazyRow(
        modifier = modifier.fillMaxWidth().testTag("topic-filter-rail").padding(top = 2.dp, bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = NotesViewModel.ALL) {
            TopicFilterChip(
                label = "全部",
                count = totalCount,
                selected = filter == NotesViewModel.ALL,
                accent = cs.primary,
                dot = null,
                onClick = { onSelect(NotesViewModel.ALL) },
            )
        }
        itemsIndexed(topics, key = { _, t -> t.id }) { i, t ->
            val accent = AppTheme.extra.group(i)
            TopicFilterChip(
                label = t.name,
                count = counts[t.id] ?: 0,
                selected = filter == t.id,
                accent = accent,
                dot = accent,
                onClick = { onSelect(t.id) },
                onLongClick = onManage,
            )
        }
        if (showUnsorted) {
            item(key = NotesViewModel.UNSORTED) {
                TopicFilterChip(
                    label = "未归类",
                    count = counts[null] ?: 0,
                    selected = filter == NotesViewModel.UNSORTED,
                    accent = cs.onSurfaceVariant,
                    dot = cs.outline,
                    onClick = { onSelect(NotesViewModel.UNSORTED) },
                )
            }
        }
        if (tagCount > 0) {
            item(key = "tags") {
                TagFilterRailChip(
                    activeTag = activeTag,
                    tagCount = tagCount,
                    onClick = onOpenTags,
                )
            }
        }
        item(key = "manage") {
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = source,
                        indication = ripple(bounded = true, radius = 24.dp),
                        role = Role.Button,
                        onClick = onManage,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .pressScale(source, 0.94f)
                        .clip(CircleShape)
                        .background(style.fill)
                        .border(0.75.dp, style.cardOutline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Tune,
                        contentDescription = "管理主题",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    dot: Color?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val shape = RoundedCornerShape(50)
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (selected) accent else style.fill,
        tween(180),
        label = "topicChipBg",
    )
    val onColor = contrastingInkOn(accent)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .semantics { selectedSemantics = selected }
            .combinedClickable(
                interactionSource = source,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(34.dp)
                .pressScale(source, 0.96f)
                .clip(shape)
                .background(bg)
                .then(if (!selected) Modifier.border(0.75.dp, style.cardOutline, shape) else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (dot != null) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (selected) onColor.copy(alpha = 0.85f) else dot),
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) onColor else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 112.dp),
            )
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                color = if (selected) onColor.copy(alpha = 0.82f) else cs.onSurfaceVariant,
            )
        }
    }
}

/** The sort order, from a header button. */
@Composable
private fun SortAction(sort: NoteSort, onPick: (NoteSort) -> Unit) {
    val cs = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box {
        HeaderAction(Icons.AutoMirrored.Outlined.Sort, "排序", { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp), containerColor = cs.surfaceContainer) {
            NoteSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(s.label, style = MaterialTheme.typography.bodyLarge)
                            Text(s.note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                    },
                    trailingIcon = { if (s == sort) Icon(Icons.Default.Check, null, tint = cs.primary) },
                    onClick = { open = false; onPick(s) },
                )
            }
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 4.dp, bottom = 8.dp),
    )
}

/**
 * Compact warm review card for one older note each day: single-line title + elapsed days + close,
 * with at most two lines of excerpt below so it never dominates the first screen.
 */
@Composable
private fun ReviewCard(
    note: Note,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val now = AppClock.millis()
    // Since it was last written or opened, not counting today's look.
    val days = Dates.daysBetween(maxOf(note.updatedAt, note.reviewedAt?.takeIf { Dates.daysBetween(it, now) > 0 } ?: 0L), now)
    val seenToday = note.reviewedAt?.let { Dates.daysBetween(it, now) == 0L } == true
    val ageLabel = when {
        seenToday -> "今日已看"
        days < 60 -> "${days}天前"
        else -> "${days / 30}个月前"
    }
    val body = remember(note.body, cs.primary) { tagged(NoteText.preview(note.body), cs.primary) }
    Column(
        modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .glass(shape, glass, tint = cs.secondary.copy(alpha = 0.06f), elevation = 0.dp)
            .border(0.75.dp, cs.secondary.copy(alpha = 0.20f), shape)
            .clip(shape)
            .clickable(interactionSource = source, indication = ripple(), onClick = onOpen)
            .padding(start = 14.dp, end = 2.dp, top = 2.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.History, "今日回顾", tint = cs.secondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                note.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                ageLabel,
                style = MaterialTheme.typography.labelSmall.merge(NumberStyle),
                color = cs.secondary,
                maxLines = 1,
            )
            IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Close, "今天不看了", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
        }
        if (body.isNotEmpty()) {
            Text(
                body,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp, end = 10.dp),
            )
        }
    }
}

@Composable
private fun DraftBanner(count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .glass(shape, glass, cs.tertiary.copy(alpha = 0.10f), elevation = 6.dp)
            .border(0.75.dp, cs.tertiary.copy(alpha = 0.22f), shape)
            .clip(shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(interactionSource = source, indication = ripple(), onClick = onClick)
                .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(cs.tertiary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Drafts, null, tint = cs.tertiary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("有 $count 份草稿未处理", style = MaterialTheme.typography.titleSmall.merge(NumberStyle), color = cs.onSurface)
                Text("保存冲突时留下的文字，点开处理", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyNotes(
    title: String,
    onNew: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String = "写笔记",
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).background(cs.surfaceContainerHigh, MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.AutoStories, null, tint = cs.primary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "写下一个想法，或从日记里提炼一段文字。",
            style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        PrimaryActionButton(Icons.Outlined.Edit, actionLabel, onNew)
    }
}

/** Text that could not be saved into its note: keep it as a note of its own, open the note, or drop it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DraftsSheet(
    drafts: List<NoteDraft>,
    notes: List<Note>,
    onDismiss: () -> Unit,
    onToNote: (NoteDraft) -> Unit,
    onOpenNote: (String) -> Unit,
    onDiscard: (NoteDraft) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var discarding by remember { mutableStateOf<NoteDraft?>(null) }
    GlassSheet(onDismissRequest = onDismiss, accent = cs.tertiary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScrollWithIndicator(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "未处理的草稿",
                subtitle = "这些文字没能存进笔记正文。可以另存成一篇新笔记，或者对照原笔记手动合并。",
                icon = Icons.Outlined.Drafts,
                accent = cs.tertiary,
                closeDescription = "关闭",
                onClose = dismiss,
            )
            if (drafts.isEmpty()) {
                SheetGroupCard(contentPadding = PaddingValues(vertical = 24.dp, horizontal = 16.dp)) {
                    Text("都处理完了", color = cs.onSurfaceVariant, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                }
            }
            drafts.forEach { d ->
                val origin = d.noteId?.let { id -> notes.firstOrNull { it.id == id } }
                SheetGroupCard(contentPadding = PaddingValues(14.dp)) {
                    Text(
                        Dates.dateTime(d.createdAt) + " · " + d.reason,
                        style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (origin != null) {
                        Text(
                            "来自《${origin.title}》",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    RecoveryDraftPreview(d.id, d.text)
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val discardSource = remember { MutableInteractionSource() }
                        val pillShape = RoundedCornerShape(50)
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .pressScale(discardSource, 0.95f)
                                .clip(pillShape)
                                .background(cs.error.copy(alpha = if (dark) 0.16f else 0.09f))
                                .border(0.65.dp, cs.error.copy(alpha = 0.28f), pillShape)
                                .clickable(
                                    interactionSource = discardSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { discarding = d }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("丢弃", style = MaterialTheme.typography.labelLarge, color = cs.error)
                        }
                        if (origin != null) {
                            val openSource = remember { MutableInteractionSource() }
                            OutlinedButton(
                                onClick = { runAfterHide { onOpenNote(origin.id) } },
                                interactionSource = openSource,
                                shape = pillShape,
                                border = BorderStroke(0.75.dp, cs.primary.copy(alpha = 0.35f)),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 48.dp).pressScale(openSource, 0.95f),
                            ) {
                                Text("打开原笔记", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        val saveSource = remember { MutableInteractionSource() }
                        Button(
                            onClick = { runAfterHide { onToNote(d) } },
                            interactionSource = saveSource,
                            shape = pillShape,
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 48.dp).pressScale(saveSource, 0.95f),
                        ) {
                            Text("存为新笔记", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
    discarding?.let { d ->
        ConfirmDialog(
            "丢弃这份草稿？", "丢弃后无法找回。", "丢弃", destructive = true,
            onConfirm = { discarding = null; onDiscard(d) }, onDismiss = { discarding = null },
        )
    }
}

/** Circular frosted glass quick-capture button placed beside the primary "新建笔记" action. */
@Composable
private fun QuickNoteFab(onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = source,
                indication = ripple(bounded = true, radius = 24.dp),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .pressScale(source, 0.93f)
                .frosted(LocalBackdrop.current, CircleShape, glass, elevation = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Outlined.Bolt,
                contentDescription = "随手记",
                tint = cs.primary,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/** `# 标签` capsule in [TopicFilterRail], only shown when at least one tag exists across notes. */
@Composable
private fun TagFilterRailChip(
    activeTag: String?,
    tagCount: Int,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val style = glass
    val shape = RoundedCornerShape(50)
    val selected = activeTag != null
    val source = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        if (selected) cs.primary else style.fill,
        tween(180),
        label = "tagRailChipBg",
    )
    val onColor = contrastingInkOn(cs.primary)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .semantics { selectedSemantics = selected }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(34.dp)
                .pressScale(source, 0.96f)
                .clip(shape)
                .background(bg)
                .then(if (!selected) Modifier.border(0.75.dp, style.cardOutline, shape) else Modifier)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                Icons.Outlined.Tag,
                contentDescription = null,
                tint = if (selected) onColor else cs.primary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                activeTag ?: "标签",
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) onColor else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 104.dp),
            )
            if (!selected) {
                Text(
                    tagCount.toString(),
                    style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** Compact indicator shown below [TopicFilterRail] while a `#tag` filter is active. */
@Composable
private fun ActiveTagBanner(
    tag: String,
    matchCount: Int,
    onPickOther: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .glass(shape, glass, tint = cs.primary.copy(alpha = 0.08f), elevation = 0.dp)
            .border(0.75.dp, cs.primary.copy(alpha = 0.22f), shape)
            .clip(shape)
            .clickable(interactionSource = source, indication = ripple(), onClick = onPickOther)
            .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(Icons.Outlined.Tag, null, tint = cs.primary, modifier = Modifier.size(16.dp))
        Text(
            "已筛选 #$tag",
            style = MaterialTheme.typography.labelLarge,
            color = cs.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            "$matchCount 篇",
            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
            color = cs.onSurfaceVariant,
        )
        IconButton(onClick = onClear, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, "清除标签筛选", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

/** Bottom sheet listing all `#tags` across notes with counts for one-tap filtering or clearing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagFilterSheet(
    tags: List<Pair<String, Int>>,
    selected: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val dark = cs.background.luminance() < 0.5f
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().trimStart('#')
    val shown = remember(tags, q) {
        if (q.isEmpty()) tags else tags.filter { it.first.contains(q, ignoreCase = true) }
    }
    GlassSheet(onDismissRequest = onDismiss, accent = cs.primary) {
        val dismiss = rememberSheetDismiss(onDismiss)
        val runAfterHide = rememberSheetAction()
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 16.dp)
                .imePadding()
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetHeader(
                title = "按标签筛选",
                subtitle = "共 ${tags.size} 个标签",
                icon = Icons.Outlined.Tag,
                accent = cs.primary,
                closeDescription = "关闭",
                onClose = dismiss,
                trailing = {
                    if (selected != null) {
                        val clearSource = remember { MutableInteractionSource() }
                        val pillShape = RoundedCornerShape(50)
                        Box(
                            Modifier
                                .heightIn(min = 48.dp)
                                .clip(pillShape)
                                .clickable(
                                    interactionSource = clearSource,
                                    indication = LocalIndication.current,
                                    role = Role.Button,
                                ) { runAfterHide { onPick(null) } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "清除筛选",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                modifier = Modifier
                                    .pressScale(clearSource, 0.94f)
                                    .clip(pillShape)
                                    .background(cs.primary.copy(alpha = if (dark) 0.16f else 0.10f))
                                    .border(0.65.dp, cs.primary.copy(alpha = 0.28f), pillShape)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                },
            )
            if (tags.size > 8) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("找标签") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Default.Close, "清空", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    colors = glassFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScrollWithIndicator(rememberScrollState()),
            ) {
                if (shown.isEmpty()) {
                    SheetGroupCard(contentPadding = PaddingValues(vertical = 24.dp, horizontal = 16.dp)) {
                        Text(
                            "没有匹配的标签",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    SheetGroupCard(contentPadding = PaddingValues(12.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            shown.forEach { (tag, count) ->
                                val isSelected = tag == selected
                                val chipShape = RoundedCornerShape(50)
                                val source = remember { MutableInteractionSource() }
                                val onColor = contrastingInkOn(cs.primary)
                                val unselectedFill = if (dark) cs.surfaceContainerHigh.copy(alpha = 0.72f) else cs.surfaceContainer
                                val unselectedBorder = cs.outlineVariant.copy(alpha = if (dark) 0.45f else 0.65f)
                                Box(
                                    Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(chipShape)
                                        .clickable(
                                            interactionSource = source,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                        ) {
                                            runAfterHide { onPick(if (isSelected) null else tag) }
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        Modifier
                                            .heightIn(min = 38.dp)
                                            .pressScale(source, 0.95f)
                                            .clip(chipShape)
                                            .background(if (isSelected) cs.primary else unselectedFill)
                                            .then(if (!isSelected) Modifier.border(0.75.dp, unselectedBorder, chipShape) else Modifier)
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            "#$tag",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (isSelected) onColor else cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 160.dp),
                                        )
                                        Text(
                                            count.toString(),
                                            style = MaterialTheme.typography.labelMedium.merge(NumberStyle),
                                            color = if (isSelected) onColor.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
