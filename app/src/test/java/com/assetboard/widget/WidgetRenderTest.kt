package com.assetboard.widget

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import java.io.File
import java.io.FileOutputStream
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import com.assetboard.PinnedClock
import com.assetboard.data.Account
import com.assetboard.data.AccountGroup
import com.assetboard.data.ChecklistItem
import com.assetboard.data.Countdown
import com.assetboard.data.Note
import com.assetboard.data.Profile
import com.assetboard.data.Snapshot
import com.assetboard.data.SnapshotItem
import com.assetboard.data.Todo
import com.assetboard.data.TodoData
import com.assetboard.data.Valuation
import com.assetboard.domain.AppClock
import com.assetboard.domain.LedgerData
import com.assetboard.ui.components.MASKED
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Inflates Glance RemoteViews across launcher cell sizes, font scaling, and mismatched reported
 * sizes (e.g. vivo) to assert widget rendering, privacy masking, and Board calculations.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class WidgetRenderTest {
    @get:Rule val clock = PinnedClock()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun renderTexts(
        w: Int,
        h: Int,
        scale: Float = 1f,
        told: DpSize? = null,
        content: @Composable () -> Unit,
    ): List<String> {
        RuntimeEnvironment.setFontScale(scale)
        try {
            val probe = object : GlanceAppWidget() {
                override val sizeMode = SizeMode.Exact
                override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { content() }
            }
            val rv = runBlocking { probe.compose(context, size = told ?: DpSize(w.dp, h.dp)) }
            val d = context.resources.displayMetrics.density
            val frame = FrameLayout(context)
            frame.addView(rv.apply(context, frame), FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, frame.measuredWidth, frame.measuredHeight)
            assertTrue("Widget view must have positive width", frame.measuredWidth > 0)
            assertTrue("Widget view must have positive height", frame.measuredHeight > 0)
            return collectTexts(frame)
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun collectTexts(view: View): List<String> = buildList {
        if (view is TextView) {
            view.text?.toString()?.takeIf { it.isNotEmpty() }?.let(::add)
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                addAll(collectTexts(view.getChildAt(i)))
            }
        }
    }

    private val oneCountdown = listOf(
        Countdown("a", "甜甜恋爱纪念日", "2027-05-20", yearly = false, pinned = true, createdAt = 0, updatedAt = 0),
    )

    private val sampleBoard = Board(
        netWorth = 1_774_682,
        assets = 3_774_682,
        debts = 2_000_000,
        change = 0,
        lastStocktakeAt = PinnedClock.PINNED.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
        line = listOf(1_200_000L, 1_210_000, 3_400_000, 3_420_000, 3_380_000, 1_500_000, 3_300_000, 3_350_000, 1_800_000, 1_790_000, 1_774_682, 1_774_682),
        groups = listOf(
            Triple("投资账户", 3_200_000L, 4),
            Triple("负债账户", 2_000_000L, 3),
            Triple("虚拟账户", 308_021L, 2),
            Triple("储蓄账户", 271_366L, 1),
        ),
        goal = 5_000_000,
    )

    @Test fun countdownWidgetRendersAcrossSizes() {
        val expectedDays = ChronoUnit.DAYS.between(AppClock.today(), LocalDate.of(2027, 5, 20)).toString()
        val cases = listOf(
            Triple(150, 150, 1f to null),
            Triple(355, 165, 1f to null),
            Triple(330, 440, 1f to null),
            Triple(150, 150, 1.3f to null),
            Triple(355, 165, 1.3f to null),
            // A vivo launcher told a 4x2 countdown about two thirds of the width it drew.
            Triple(370, 165, 1f to DpSize(245.dp, 150.dp)),
        )
        for ((w, h, opts) in cases) {
            val (scale, told) = opts
            val texts = renderTexts(w, h, scale = scale, told = told) { CountdownContent(oneCountdown) }
            assertTrue("Expected title at ${w}x$h (scale=$scale, told=$told): $texts", "甜甜恋爱纪念日" in texts)
            assertTrue("Expected day count $expectedDays at ${w}x$h (scale=$scale, told=$told): $texts", expectedDays in texts)
            assertTrue("Expected non-empty day unit at ${w}x$h: $texts", "天" in texts)
        }

        // Empty countdown list renders safely without crashing.
        for ((w, h) in listOf(150 to 150, 355 to 165)) {
            val emptyTexts = renderTexts(w, h) { CountdownContent(emptyList()) }
            assertTrue("Empty widget should show header at ${w}x$h: $emptyTexts", "倒数日" in emptyTexts)
            assertTrue("Empty widget should show prompt at ${w}x$h: $emptyTexts", "记下第一个日子" in emptyTexts)
        }
    }

    @Test fun assetWidgetRendersNetWorthAndRespectsPrivacyMask() {
        val visibleFullSizes = listOf(
            Triple(150, 150, 1f to null),
            Triple(355, 165, 1f to null),
            Triple(330, 440, 1f to null),
            Triple(355, 165, 1.3f to null),
            Triple(370, 260, 1f to DpSize(245.dp, 230.dp)),
        )
        for ((w, h, opts) in visibleFullSizes) {
            val (scale, told) = opts
            val texts = renderTexts(w, h, scale = scale, told = told) { AssetContent(sampleBoard, hide = false, upIsRed = true) }
            assertTrue("Expected net worth 17,746.82 at ${w}x$h (scale=$scale, told=$told): $texts", texts.any { it.contains("17,746.82") })
        }

        // At 150x150 with 1.3x font scale, compact fallback still renders safely with the net worth figure.
        val compactScaledTexts = renderTexts(150, 150, scale = 1.3f) { AssetContent(sampleBoard, hide = false, upIsRed = true) }
        assertTrue(
            "Expected net worth at 150x150@1.3x: $compactScaledTexts",
            compactScaledTexts.any { it.contains("17,746.82") || it.contains("1.77万") },
        )

        // Tall size renders group names alongside net worth.
        val tallTexts = renderTexts(330, 440) { AssetContent(sampleBoard, hide = false, upIsRed = true) }
        assertTrue("Tall widget should show net worth: $tallTexts", tallTexts.any { it.contains("17,746.82") })
        for (group in listOf("投资账户", "负债账户", "虚拟账户", "储蓄账户")) {
            assertTrue("Tall widget should show group $group: $tallTexts", group in tallTexts)
        }

        // With hide = true, renders MASKED and leaks NO real amounts across sizes (including non-zero change).
        val hiddenBoard = sampleBoard.copy(change = 12_345L)
        val forbidden = listOf(
            "17,746.82", "1.77万",
            "37,746.82", "3.77万",
            "20,000.00", "2.00万",
            "3.20万", "3,080.21", "2,713.66",
            "5.00万", "35%", "123.45",
        )
        val hiddenSizes = listOf(
            Triple(150, 150, 1f to null),
            Triple(355, 165, 1f to null),
            Triple(330, 440, 1f to null),
            Triple(150, 150, 1.3f to null),
            Triple(355, 165, 1.3f to null),
            Triple(370, 260, 1f to DpSize(245.dp, 230.dp)),
        )
        for ((w, h, opts) in hiddenSizes) {
            val (scale, told) = opts
            val texts = renderTexts(w, h, scale = scale, told = told) { AssetContent(hiddenBoard, hide = true, upIsRed = true) }
            assertTrue("Hidden widget must show $MASKED at ${w}x$h: $texts", texts.any { it.contains(MASKED) })
            for (secret in forbidden) {
                assertFalse(
                    "Hidden widget leaked '$secret' at ${w}x$h (scale=$scale, told=$told): $texts",
                    texts.any { it.contains(secret) },
                )
            }
        }
    }

    @Test fun boardOfComputesTotalsAndOrdersGroups() {
        val groups = listOf(
            AccountGroup("g1", "储蓄账户", isLiability = false, colorIndex = 0, sortOrder = 0),
            AccountGroup("g2", "负债账户", isLiability = true, colorIndex = 1, sortOrder = 1),
            AccountGroup("g3", "投资账户", isLiability = false, colorIndex = 2, sortOrder = 2),
            AccountGroup("g4", "空账户组", isLiability = false, colorIndex = 3, sortOrder = 3),
        )
        val accounts = listOf(
            Account(id = "a1", groupId = "g1", name = "储蓄卡", baselineAt = 1_000L, createdAt = 1_000L),
            Account(id = "a2", groupId = "g2", name = "校园贷款", baselineAt = 1_000L, createdAt = 1_000L),
            Account(id = "a3", groupId = "g3", name = "债券基金", baselineAt = 1_000L, createdAt = 1_000L),
            Account(id = "a4", groupId = "g1", name = "不计入总资产", baselineAt = 1_000L, includeInTotal = false, createdAt = 1_000L),
            Account(id = "a5", groupId = "g1", name = "已停用账户", baselineAt = 1_000L, isDisabled = true, createdAt = 1_000L),
        )
        val valuations = listOf(
            Valuation(id = "v1", accountId = "a1", at = 1_000L, value = 200_000L, createdAt = 1_000L),
            Valuation(id = "v2", accountId = "a2", at = 1_000L, value = -2_000_000L, createdAt = 1_000L),
            Valuation(id = "v3", accountId = "a3", at = 1_000L, value = 3_000_000L, createdAt = 1_000L),
            Valuation(id = "v4", accountId = "a4", at = 1_000L, value = 999_999L, createdAt = 1_000L),
            Valuation(id = "v5", accountId = "a5", at = 1_000L, value = 888_888L, createdAt = 1_000L),
            Valuation(id = "vs1", accountId = "a1", at = 2_000L, value = 200_000L, snapshotId = "s1", createdAt = 2_000L),
            Valuation(id = "vs2", accountId = "a2", at = 2_000L, value = -2_000_000L, snapshotId = "s1", createdAt = 2_000L),
            Valuation(id = "vs3", accountId = "a3", at = 2_000L, value = 3_000_000L, snapshotId = "s1", createdAt = 2_000L),
            Valuation(id = "v1b", accountId = "a1", at = 3_000L, value = 300_000L, createdAt = 3_000L),
            Valuation(id = "v3b", accountId = "a3", at = 3_000L, value = 3_200_000L, createdAt = 3_000L),
        )
        val snapshots = listOf(Snapshot(id = "s1", at = 2_000L))
        val snapshotItems = listOf(
            SnapshotItem(snapshotId = "s1", accountId = "a1", valuationId = "vs1", included = true),
            SnapshotItem(snapshotId = "s1", accountId = "a2", valuationId = "vs2", included = true),
            SnapshotItem(snapshotId = "s1", accountId = "a3", valuationId = "vs3", included = true),
        )
        val ledger = LedgerData(groups, accounts, valuations, emptyList(), snapshots, snapshotItems)

        val result = Board.of(ledger, goal = 5_000_000L)

        assertEquals(3_500_000L, result.assets)
        assertEquals(2_000_000L, result.debts)
        assertEquals(1_500_000L, result.netWorth)
        assertEquals(300_000L, result.change)
        assertEquals(2_000L, result.lastStocktakeAt)
        assertEquals(listOf(1_200_000L, 1_500_000L), result.line)
        assertEquals(5_000_000L, result.goal)
        assertEquals(
            listOf(
                Triple("投资账户", 3_200_000L, 2),
                Triple("负债账户", 2_000_000L, 1),
                Triple("储蓄账户", 300_000L, 0),
            ),
            result.groups,
        )
    }

    @Test fun todoWidgetRendersDualProgressAndChecklistPillsAcrossSizes() {
        val today = AppClock.today()
        val now = PinnedClock.PINNED.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val todos = listOf(
            Todo(id = "t1", title = "收拾东西", planDate = today.toString(), sortOrder = 0, createdAt = now, updatedAt = now),
            Todo(id = "t2", title = "写引言", planDate = today.minusDays(2).toString(), important = true, sortOrder = 1, createdAt = now, updatedAt = now),
        )
        val checklist = listOf(
            ChecklistItem(id = "c1", todoId = "t1", text = "衣服", done = true, sortOrder = 0),
            ChecklistItem(id = "c2", todoId = "t1", text = "护照", done = false, sortOrder = 1),
            ChecklistItem(id = "c3", todoId = "t1", text = "充电器", done = false, sortOrder = 2),
        )
        val data = TodoData(emptyList(), emptyList(), todos, checklist)
        for ((w, h) in listOf(155 to 160, 320 to 220)) {
            val texts = renderTexts(w, h) { TodoContent(data, emptyMap(), Profile.LOCAL_ID, epoch = 1L) }
            assertTrue("Expected header at ${w}x$h: $texts", "今天" in texts)
            assertTrue("Expected remaining pill at ${w}x$h: $texts", "剩 2 项" in texts)
            assertTrue("Expected dual checklist summary at ${w}x$h: $texts", texts.any { it.contains("细项 1/4") })
        }
    }

    @Test fun noteWidgetRendersPinnedSingleAndMultiLayouts() {
        val now = PinnedClock.PINNED.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val notes = listOf(
            Note(id = "n1", body = "读书笔记\n第一章讲了复利与长期主义", pinned = true, createdAt = now, updatedAt = now),
            Note(id = "n2", body = "购物清单\n鸡蛋 牛奶 全麦面包", pinned = false, createdAt = now - 3_600_000L, updatedAt = now - 3_600_000L),
        )
        val smallTexts = renderTexts(155, 155) { NoteContent(notes) }
        assertTrue("Small note widget should show pinned tag: $smallTexts", "置顶笔记" in smallTexts)
        assertTrue("Small note widget should show pinned note title: $smallTexts", "读书笔记" in smallTexts)

        val wideTexts = renderTexts(320, 200) { NoteContent(notes) }
        assertTrue("Wide note widget should show header: $wideTexts", "笔记" in wideTexts)
        assertTrue("Wide note widget should show count pill: $wideTexts", "2 篇" in wideTexts)
    }

    @Test fun countdownWidgetMultiRowSplitAndStackedRenderSafely() {
        val list = listOf(
            Countdown("a", "甜甜恋爱纪念日", "2027-05-20", yearly = true, pinned = true, createdAt = 0, updatedAt = 0),
            Countdown("b", "英语考试", "2026-12-20", yearly = false, pinned = false, createdAt = 0, updatedAt = 0),
            Countdown("c", "入职纪念", "2026-10-25", yearly = true, pinned = false, createdAt = 0, updatedAt = 0),
        )
        for ((w, h) in listOf(355 to 170, 180 to 320)) {
            val texts = renderTexts(w, h) { CountdownContent(list) }
            assertTrue("Expected pinned hero title at ${w}x$h: $texts", "甜甜恋爱纪念日" in texts)
        }
    }

    @Test fun exportWidgetPreviewsWhenRequested() {
        if (System.getenv("UPDATE_WIDGET_PREVIEWS") != "true") return
        val dir = File("src/main/res/drawable-nodpi").takeIf { it.isDirectory }
            ?: File("app/src/main/res/drawable-nodpi")
        dir.mkdirs()

        fun dump(name: String, w: Int, h: Int, content: @Composable () -> Unit) {
            val probe = object : GlanceAppWidget() {
                override val sizeMode = SizeMode.Exact
                override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent { content() }
            }
            val rv = runBlocking { probe.compose(context, size = DpSize(w.dp, h.dp)) }
            val d = context.resources.displayMetrics.density
            val pw = (w * d).toInt()
            val ph = (h * d).toInt()
            val frame = FrameLayout(context)
            frame.addView(rv.apply(context, frame), FrameLayout.LayoutParams(pw, ph))
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, pw, ph)
            // Second pass lets AdapterView/ListView children settle when backed by RemoteCollectionItems.
            frame.measure(
                View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY),
            )
            frame.layout(0, 0, pw, ph)
            val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            frame.draw(Canvas(bmp))
            FileOutputStream(File(dir, name)).use { out ->
                bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 92, out)
            }
            bmp.recycle()
        }

        val today = AppClock.today()
        val now = PinnedClock.PINNED.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val sampleBoardWithGain = sampleBoard.copy(change = 128_500L)
        dump("widget_preview_net_worth.webp", 336, 168) {
            AssetContent(sampleBoardWithGain, hide = false, upIsRed = true)
        }
        dump("widget_preview_countdown.webp", 176, 176) {
            CountdownContent(oneCountdown)
        }
        val todos = listOf(
            Todo(id = "t1", title = "收拾行李清单", planDate = today.toString(), sortOrder = 0, createdAt = now, updatedAt = now),
            Todo(id = "t2", title = "写论文引言", planDate = today.minusDays(1).toString(), remindTime = "09:30", important = true, sortOrder = 1, createdAt = now, updatedAt = now),
            Todo(id = "t3", title = "跑步 5 公里", planDate = today.toString(), sortOrder = 2, createdAt = now, updatedAt = now),
        )
        val checklist = listOf(
            ChecklistItem(id = "c1", todoId = "t1", text = "衣服", done = true, sortOrder = 0),
            ChecklistItem(id = "c2", todoId = "t1", text = "护照", done = true, sortOrder = 1),
            ChecklistItem(id = "c3", todoId = "t1", text = "充电器", done = false, sortOrder = 2),
        )
        dump("widget_preview_todo.webp", 296, 238) {
            TodoContent(TodoData(emptyList(), emptyList(), todos, checklist), emptyMap(), Profile.LOCAL_ID, epoch = 1L, staticPreview = true)
        }
        val notes = listOf(
            Note(id = "n1", body = "读书笔记\n第一章讲了复利效应与长期主义的耐心", pinned = true, createdAt = now, updatedAt = now),
            Note(id = "n2", body = "周末采购清单\n牛奶、全麦面包、咖啡豆与新鲜蓝莓", pinned = false, createdAt = now - 3_600_000L, updatedAt = now - 3_600_000L),
        )
        dump("widget_preview_note.webp", 296, 212) {
            NoteContent(notes, staticPreview = true)
        }
    }
}
