package com.assetboard.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.GridCells
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.LazyVerticalGrid
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.assetboard.AssetBoardApp
import com.assetboard.MainActivity
import com.assetboard.R
import com.assetboard.WidgetSheetActivity
import com.assetboard.data.Note
import com.assetboard.data.NoteText
import com.assetboard.domain.AppClock
import com.assetboard.domain.Dates
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Refined paper-feel Bento notes widget: pinned notes first with brass accent bars, clean 14dp
 * cards, and direct home-screen sheet editing.
 */
class NoteWidget : GlanceAppWidget() {
    override val sizeMode = responsive(110 to 110, 220 to 130, 380 to 130)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as AssetBoardApp
        val initialSession = app.sessionGeneration.value
        val initial = runCatching { app.container.notes.observeNotes().first() }.getOrDefault(emptyList())
        provideContent {
            val currentContext = LocalContext.current
            val session by (currentContext.applicationContext as AssetBoardApp).sessionGeneration.collectAsState()
            val container = remember(session) { currentContext.container }
            val live by remember(container) { container.notes.observeNotes() }.collectAsState(
                if (session == initialSession) initial else emptyList(),
            )
            val today = AppClock.today()
            NoteContent(live, today = today)
        }
    }

    companion object {
        suspend fun refresh(context: Context) {
            runCatching { NoteWidget().updateAll(context) }
        }
    }
}

@Composable
internal fun NoteContent(
    notes: List<Note>,
    staticPreview: Boolean = false,
    today: LocalDate = AppClock.today(),
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val small = size.width < 220.dp || size.height < 130.dp
    val add = sheetAction(context, WidgetSheetActivity.NOTE_NEW)

    if (small) {
        val n = notes.firstOrNull()
        WidgetFrame(
            background = R.drawable.widget_glass_paper,
            padding = 12.dp,
            onClick = n?.let { sheetAction(context, WidgetSheetActivity.NOTE_EDIT, it.id) } ?: add,
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Chip(
                    text = if (n?.pinned == true) "置顶笔记" else "笔记",
                    color = WColors.brass,
                    chip = R.drawable.widget_chip_brass,
                    size = 10.sp,
                    horizontalPad = 7.dp,
                    verticalPad = 2.dp,
                )
                Spacer(GlanceModifier.defaultWeight())
                RoundButton(
                    icon = R.drawable.ic_w_add,
                    description = "写笔记",
                    body = R.drawable.widget_btn_soft,
                    onClick = add,
                    size = 26.dp,
                    iconSize = 14.dp,
                    tint = WColors.ink,
                )
            }
            Spacer(GlanceModifier.height(6.dp))
            if (n == null) {
                EmptyState("还没有笔记", "点这里写第一篇", GlanceModifier.fillMaxSize())
            } else {
                WText(NoteText.title(n.body), 14.5.sp, WColors.ink, bold = true, maxLines = 2)
                Spacer(GlanceModifier.height(3.dp))
                val preview = NoteText.preview(n.body)
                if (preview.isNotEmpty()) {
                    WText(preview, 11.5.sp, WColors.muted, maxLines = 5, modifier = GlanceModifier.defaultWeight())
                } else {
                    Spacer(GlanceModifier.defaultWeight())
                }
                WText(Dates.relative(n.updatedAt), 10.sp, WColors.faint)
            }
        }
        return
    }

    WidgetFrame(background = R.drawable.widget_glass_paper, padding = 13.dp) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight().clickable(appAction(context, MainActivity.OPEN_NOTES))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WText("笔记", 17.sp, WColors.ink, bold = true)
                    if (notes.isNotEmpty()) {
                        Spacer(GlanceModifier.width(6.dp))
                        Chip("${notes.size} 篇", WColors.brass, R.drawable.widget_chip_brass, size = 10.sp, horizontalPad = 7.dp, verticalPad = 1.dp)
                    }
                }
                WText(if (notes.any { it.pinned }) "置顶在前 · 轻点即改" else "轻点卡片直接编辑", 10.5.sp, WColors.muted)
            }
            RoundButton(R.drawable.ic_w_add, "写笔记", R.drawable.widget_btn_brass, add, size = 30.dp, iconSize = 15.dp)
        }
        Spacer(GlanceModifier.height(8.dp))
        if (notes.isEmpty()) {
            EmptyState("还没有笔记", "点这里或右上角 + 写一篇", GlanceModifier.fillMaxSize(), onClick = add)
        } else if (staticPreview) {
            Column(GlanceModifier.fillMaxSize()) {
                for (n in notes.take(3)) {
                    Box(GlanceModifier.padding(bottom = 6.dp)) { NoteTile(n, lines = 2) }
                }
            }
        } else if (size.width >= 380.dp) {
            LazyVerticalGrid(GridCells.Fixed(2), GlanceModifier.fillMaxSize()) {
                items(notes.take(MAX_SHOWN), itemId = { it.id.hashCode().toLong() and 0x7FFFFFFFL }) { n ->
                    Box(GlanceModifier.padding(end = 3.dp, start = 3.dp, bottom = 6.dp)) { NoteTile(n, lines = 3) }
                }
                if (notes.size > MAX_SHOWN) item { MoreNotes(notes.size) }
            }
        } else {
            LazyColumn(GlanceModifier.fillMaxSize()) {
                items(notes.take(MAX_SHOWN), itemId = { it.id.hashCode().toLong() and 0x7FFFFFFFL }) { n ->
                    Box(GlanceModifier.padding(bottom = 6.dp)) { NoteTile(n, lines = 2) }
                }
                if (notes.size > MAX_SHOWN) item { MoreNotes(notes.size) }
            }
        }
    }
}

/** Every row of a widget list travels to the launcher in one parcel, so a long list is cut short. */
private const val MAX_SHOWN = 24

@Composable
private fun MoreNotes(total: Int) {
    val context = LocalContext.current
    Box(GlanceModifier.fillMaxWidth().padding(vertical = 6.dp).clickable(appAction(context, MainActivity.OPEN_NOTES)), contentAlignment = Alignment.Center) {
        WText("在 App 里看全部 $total 篇", 12.sp, WColors.brass, medium = true)
    }
}

@Composable
private fun NoteTile(n: Note, lines: Int) {
    val context = LocalContext.current
    val preview = NoteText.preview(n.body)
    Row(
        GlanceModifier
            .fillMaxWidth()
            .cornerRadius(R.dimen.widget_card_radius)
            .background(ImageProvider(R.drawable.widget_tile))
            .clickable(sheetAction(context, WidgetSheetActivity.NOTE_EDIT, n.id))
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentBar(
            color = if (n.pinned) WColors.brass else WColors.primarySoft,
            height = if (preview.isNotEmpty()) 30.dp else 18.dp,
        )
        Spacer(GlanceModifier.width(9.dp))
        Column(GlanceModifier.defaultWeight()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (n.pinned) WIcon(R.drawable.ic_w_pin, WColors.brass, 11.dp, GlanceModifier.padding(end = 4.dp))
                WText(NoteText.title(n.body), 13.5.sp, WColors.ink, medium = true, modifier = GlanceModifier.defaultWeight())
                WText(Dates.relative(n.updatedAt), 10.sp, WColors.faint, modifier = GlanceModifier.padding(start = 6.dp))
            }
            if (preview.isNotEmpty()) {
                Spacer(GlanceModifier.height(2.dp))
                WText(preview, 11.5.sp, WColors.muted, maxLines = lines)
            }
        }
    }
}

class NoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NoteWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetDay.schedule(context)
    }
}
