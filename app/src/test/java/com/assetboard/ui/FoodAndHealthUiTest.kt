package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.FoodDraft
import com.assetboard.data.FoodUnit
import com.assetboard.data.MeasurementDraft
import com.assetboard.data.Sex
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.domain.health.Energy
import com.assetboard.ui.health.FoodScreen
import com.assetboard.ui.health.HealthScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Behavioral UI tests for the Food and Health screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class FoodAndHealthUiTest {
    private val composeRule = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(composeRule)
    private val compose get() = composeRule

    private val today: LocalDate get() = AppClock.today()
    private val noop: () -> Unit = {}

    private fun container(): AppContainer = TestContainers.open(ApplicationProvider.getApplicationContext())

    private fun show(
        c: AppContainer,
        sheet: Boolean = false,
        until: () -> Boolean = { true },
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { content() }
            }
        }
        compose.waitUntil(30_000) {
            compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        if (sheet) compose.waitUntil(10_000) { compose.onAllNodes(isRoot()).fetchSemanticsNodes().size > 1 }
        compose.waitUntil(30_000, until)
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    private fun waitFor(text: String) = compose.waitUntil(8_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    /**
     * About three months of weigh-ins toward today's 92.1 kg: most mornings, body fat on most of
     * them, and two trips with nothing recorded at all.
     */
    private fun withHealth(c: AppContainer, profile: Boolean = true): AppContainer {
        runBlocking(c.gate.bound()) {
            if (profile) c.health.saveProfile(Sex.MALE, LocalDate.of(2001, 8, 2), 1820, null)
            val d = AppClock.today()
            for (i in 90 downTo 0) {
                if (i in 40..49 || i in 12..15 || i % 5 == 3) continue
                val g = 92_100L + i * 32L + ((i * 37) % 7 - 3) * 120L
                val fat = if (i % 3 == 1) null else 2_580 + i * 4 + ((i * 13) % 5 - 2) * 10
                c.health.save(MeasurementDraft(null, d.minusDays(i.toLong()), g, fat, null))
            }
        }
        return c
    }

    /** A week of eating: labels and portions most days, one day not recorded at all. */
    private fun withFood(c: AppContainer): AppContainer {
        runBlocking(c.gate.bound()) {
            val d0 = AppClock.today()
            suspend fun label(d: LocalDate, name: String, per: Int, amount: Int, unit: FoodUnit, cal: Long, p: Long, f: Long, carb: Long, na: Long?, kj: Boolean = true) =
                c.food.save(FoodDraft(null, d, name, per, amount, unit, cal, kj, p, f, carb, na)).also { Thread.sleep(2) }
            suspend fun portion(d: LocalDate, name: String, cal: Long) =
                c.food.save(FoodDraft(null, d, name, null, null, null, cal, false, null, null, null, null)).also { Thread.sleep(2) }
            for (i in 6 downTo 0) {
                if (i == 4) continue
                val d = d0.minusDays(i.toLong())
                label(d, "燕麦奶", 100, 500, FoodUnit.ML, 40_870, 600, 1_600, 6_000, 40)
                label(d, "全麦面包", 100, 80, FoodUnit.G, 250_960, 11_200, 4_100, 47_000, 380)
                portion(d, "午饭 · 鸡胸肉沙拉", 520_000L + i * 35_000L)
                if (i != 0) portion(d, "晚饭", 610_000L + (i % 3) * 90_000L)
                if (i == 1) c.food.save(FoodDraft(null, d, "水煮蛋", Energy.SERVING_PER, 4, FoodUnit.SERVING, 70_000, false, 6_500, 5_000, 600, 70))
            }
            label(d0, "希腊酸奶", 100, 150, FoodUnit.G, 97_000, 9_000, 4_000, 6_200, 45, kj = false)
        }
        return c
    }

    /** Picking something eaten before fills the label in; the result works itself out. */
    @Test fun foodRecentAutofillsForm() {
        val c = withFood(withHealth(container()))
        show(c, sheet = true, until = {
            compose.onAllNodes(hasText("希腊酸奶") and hasClickAction() and hasText("kcal", substring = true))
                .fetchSemanticsNodes().isNotEmpty()
        }) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasText("希腊酸奶") and hasClickAction() and hasText("kcal", substring = true)).performClick()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNode(hasSetTextAction() and hasText("希腊酸奶")).assertExists()
    }

    /** Most food has no label: a guessed kcal is all it takes, every other number stays empty. */
    @Test fun foodQuickEstimate() {
        val c = withHealth(container())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("350")
        compose.mainClock.advanceTimeBy(500)
        compose.onNode(hasText("保存 · 350 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val e = runBlocking { c.food.onDate(AppClock.today()) }.single()
        assertEquals(350_000L, e.energyCal)
        assertNull(e.per)
        assertNull(e.proteinMg)
        assertNull(e.name)
    }

    /** Logging just what was eaten works with calories left empty, and calories can be added later. */
    @Test fun foodNameOnlySavesWithoutCaloriesAndCanAddCaloriesLater() {
        val c = withHealth(container())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("红烧牛肉面")
        compose.mainClock.advanceTimeBy(400)
        compose.onNode(hasText("保存") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val saved = runBlocking { c.food.onDate(AppClock.today()) }.single()
        assertEquals("红烧牛肉面", saved.name)
        assertEquals(0L, saved.energyCal)

        // Open the saved entry from today's list and fill in calories afterward.
        waitFor("吃了什么")
        compose.onNodeWithText("吃了什么").performClick()
        waitFor("未记热量 · 点此补充")
        compose.onNodeWithText("红烧牛肉面").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction() and hasText("热量 kcal")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("580")
        compose.mainClock.advanceTimeBy(400)
        compose.onNode(hasText("保存 · 580 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.single().energyCal == 580_000L }
    }

    @Test fun pastedDecimalInFoodKeepsItsValue() {
        val c = withHealth(container())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("40,5")
        compose.onNode(hasText("保存 · 41 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        assertEquals(40_500L, runBlocking { c.food.onDate(AppClock.today()) }.single().energyCal)
    }

    /** 水煮蛋 × 2: one portion's kcal and a tap on +; the nutrients open and fold again. */
    @Test fun foodServingsAndNutrientsDrawer() {
        val c = withHealth(container())
        show(c, sheet = true) { FoodScreen(noop, startRecording = true) }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("70")
        compose.onNode(hasContentDescription("多一份") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction() and hasText("每份热量 kcal")).assertExists()
        compose.onNode(hasText("营养素") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNode(hasSetTextAction() and hasText("蛋白质 g")).performTextInput("6.5")
        compose.mainClock.advanceTimeBy(500)
        compose.onNode(hasText("营养素") and hasClickAction()).performClick()
        compose.mainClock.advanceTimeBy(800)
        compose.onNode(hasSetTextAction() and hasText("蛋白质 g")).assertDoesNotExist()
        compose.onNode(hasText("已填 1 项")).assertExists()
        compose.onNode(hasText("保存 · 140 kcal") and hasClickAction()).performClick()
        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val e = runBlocking { c.food.onDate(AppClock.today()) }.single()
        assertEquals(FoodUnit.SERVING, e.unit)
        assertEquals(4, e.amount)
        assertEquals(70_000L, e.energyCal)
        assertEquals(140_000L, Energy.energyOf(e))
        assertEquals(13_000L, Energy.proteinOf(e))
    }

    /** No profile: the food page still records, and asks for the profile for the burn. */
    @Test fun foodWithoutProfileShowsBmrHint() {
        val c = withFood(container())
        show(c, until = {
            compose.onAllNodes(hasText("填写健康档案后估算基础代谢")).fetchSemanticsNodes().isNotEmpty()
        }) { FoodScreen(noop) }
        compose.onNodeWithText("填写健康档案后估算基础代谢").assertExists()
    }

    @Test fun foodEatAgainCountsAnotherPortionInPlace() {
        val c = container()
        runBlocking(c.gate.bound()) {
            c.food.save(FoodDraft(null, today, "燕麦奶", 100, 250, FoodUnit.ML, 40_870, true, 600, 1_600, 6_000, 40))
            c.food.save(FoodDraft(null, today, "鸡胸肉沙拉", null, null, null, 420_000, false, null, null, null, null))
        }
        show(c) { FoodScreen(noop) }
        // Folded to a line of names until its head is tapped.
        waitFor("吃了什么")
        compose.onNodeWithText("吃了什么").performClick()
        waitFor("鸡胸肉沙拉")
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("鸡胸肉沙拉").performTouchInput { down(center); repeat(8) { moveBy(Offset(10f, 0f)) }; moveBy(Offset(120f, 0f)) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("鸡胸肉沙拉").performTouchInput { up() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("再来一份").performClick()
        // Today's portion takes one more in place, and its row says so.
        compose.waitUntil(5_000) { runBlocking { c.food.entries.first().singleOrNull { it.name == "鸡胸肉沙拉" }?.amount } == 4 }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("2 份 · 每份 420 kcal")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("no second row", 2, runBlocking { c.food.entries.first().size })
    }

    @Test fun foodShowsRestingRateComparisonWhenProfileExists() {
        val c = container()
        runBlocking(c.gate.bound()) {
            c.health.saveProfile(Sex.MALE, LocalDate.of(2001, 8, 2), 1820, null)
            c.health.save(MeasurementDraft(null, today.minusDays(3), 92_100, null, null))
            c.food.save(FoodDraft(null, today, "燕麦奶", 100, 250, FoodUnit.ML, 40_870, true, 600, 1_600, 6_000, 40))
            c.food.save(FoodDraft(null, today, "鸡胸肉沙拉", null, null, null, 420_000, false, null, null, null, null))
            c.food.save(FoodDraft(null, today.minusDays(1), "火锅", null, null, null, 2_300_000, false, null, null, null, null))
        }
        show(c) { FoodScreen(noop) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("已记摄入占基础代谢")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("已记摄入占基础代谢").assertExists()
    }

    @Test fun foodFoldsAndRecentFoodsFilterByName() {
        val c = container()
        runBlocking(c.gate.bound()) {
            val names = listOf("燕麦奶", "水煮蛋", "鸡胸肉沙拉", "全麦面包", "希腊酸奶配蓝莓", "米饭", "番茄炒蛋", "拿铁")
            names.forEachIndexed { i, n ->
                c.food.save(FoodDraft(null, today.minusDays(1L + i), n, null, null, null, 150_000L + 40_000L * i, false, null, null, null, null))
            }
            c.food.save(FoodDraft(null, today, "燕麦奶", 100, 250, FoodUnit.ML, 40_870, true, 600, 1_600, 6_000, 40))
            c.food.save(FoodDraft(null, today, "水煮蛋", Energy.SERVING_PER, 4, FoodUnit.SERVING, 70_000, false, null, null, null, null))
            c.food.save(FoodDraft(null, today, "午饭", null, null, null, 650_000, false, null, null, null, null))
        }
        show(c) { FoodScreen(noop) }
        waitFor("吃了什么")
        compose.onNodeWithText("吃了什么").performClick()
        // Every row in the same shape, however its energy went in.
        waitFor("1 份 · 每份 650 kcal")
        waitFor("2 份 · 每份 70 kcal")
        compose.onNodeWithText("1 份 · 每份 650 kcal").assertExists()
        compose.onNodeWithText("2 份 · 每份 70 kcal").assertExists()
        compose.onNodeWithText("记一笔").performClick()
        waitFor("最近吃过 · 点一下填好")
        compose.mainClock.advanceTimeBy(800)
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("蛋")
        waitFor("最近吃过里有 2 项「蛋」")
        compose.onNodeWithText("最近吃过里有 2 项「蛋」").assertExists()
    }

    /** No profile yet: weight only, and the first visit asks for the profile. */
    @Test fun healthWithoutProfilePromptsProfileSheet() {
        val c = withHealth(container(), profile = false)
        show(c, sheet = true) { HealthScreen(noop) }
        assertTrue("Profile sheet window should open", compose.onAllNodes(isRoot()).fetchSemanticsNodes().size > 1)
        compose.onNodeWithText("健康档案").assertExists()
    }

    @Test fun healthCardsAreCompactAndRecordsFold() {
        val c = container()
        runBlocking(c.gate.bound()) {
            c.health.saveProfile(Sex.MALE, LocalDate.of(2001, 8, 2), 1820, null)
            listOf(20L to 93_400L, 16L to 93_000L, 9L to 92_600L, 5L to 92_300L, 2L to 92_100L, 0L to 91_800L).forEach { (ago, g) ->
                c.health.save(MeasurementDraft(null, today.minusDays(ago), g, 2_400 + (g / 1_000).toInt(), null))
            }
        }
        show(c) { HealthScreen(noop) }
        waitFor("最新体重")
        compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(3)
        compose.mainClock.advanceTimeBy(1_500)
        // Folded to its head until tapped.
        compose.onAllNodes(hasScrollToIndexAction())[0].performScrollToIndex(6)
        compose.mainClock.advanceTimeBy(800)
        compose.onNodeWithText("6 条").assertExists()
        compose.onNodeWithText("全部记录").performClick()
        waitFor("6 条 · 长按删除")
        compose.onNodeWithText("6 条 · 长按删除").assertExists()
    }
}
