package com.assetboard.ui

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.assetboard.AppContainer
import com.assetboard.CloseTestContainers
import com.assetboard.PinnedClock
import com.assetboard.TestContainers
import com.assetboard.data.AccountDraft
import com.assetboard.data.ThemeMode
import com.assetboard.domain.AppClock
import com.assetboard.ui.overview.OverviewScreen
import com.assetboard.ui.theme.AssetBoardTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w400dp-h880dp-xxhdpi")
class OverviewQuickRecordTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(PinnedClock()).around(CloseTestContainers()).around(compose)

    private fun openOverview(
        onFood: (Boolean) -> Unit = {},
        onHealth: (Boolean) -> Unit = {},
    ): AppContainer {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) {
            val g = c.repository.createGroup("现金", false, 0)
            c.repository.createAccount(AccountDraft(g, "钱包"), AppClock.millis() - 86_400_000L, 100_00L, null)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContainer provides c) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) {
                    OverviewScreen(
                        onOpenAccount = {},
                        onStocktake = {},
                        onEditStocktake = {},
                        onTrend = {},
                        onSettings = {},
                        onAddAccount = {},
                        onHealth = onHealth,
                        onFood = onFood,
                    )
                }
            }
        }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasContentDescription("记一笔饮食")).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasContentDescription("记录体重")).fetchSemanticsNodes().isNotEmpty()
        }
        return c
    }

    @Test fun quickFoodPlusOpensSheetInPlaceAndPersistsEntry() {
        val foodNavCalls = mutableListOf<Boolean>()
        val c = openOverview(onFood = { foodNavCalls += it })

        compose.onNodeWithContentDescription("记一笔饮食").performClick()
        assertTrue("tapping + on food tile must not navigate away", foodNavCalls.isEmpty())

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("热量 kcal")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("热量 kcal")).performTextInput("320")
        compose.onNode(hasText("保存 · 320 kcal") and hasClickAction()).performScrollTo().performClick()

        compose.waitUntil(5_000) { runBlocking { c.food.onDate(AppClock.today()) }.isNotEmpty() }
        val saved = runBlocking { c.food.onDate(AppClock.today()) }.single()
        assertEquals(320_000L, saved.energyCal)
        assertTrue("saving quick food must stay on overview without calling onFood", foodNavCalls.isEmpty())
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("热量 kcal")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasText("资产") and isHeading()).assertExists()
    }

    @Test fun quickHealthPlusOpensSheetInPlaceAndPersistsWeight() {
        val healthNavCalls = mutableListOf<Boolean>()
        val c = openOverview(onHealth = { healthNavCalls += it })

        compose.onNodeWithContentDescription("记录体重").performClick()
        assertTrue("tapping + on health tile must not navigate away", healthNavCalls.isEmpty())

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("体重")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasSetTextAction() and hasText("体重")).performTextInput("70.5")
        compose.onNode(hasText("保存") and hasClickAction()).performScrollTo().performClick()

        compose.waitUntil(5_000) { runBlocking { c.health.onDate(AppClock.today()) } != null }
        val saved = runBlocking { c.health.onDate(AppClock.today()) }!!
        assertEquals(70_500L, saved.weightG)
        assertTrue("saving quick weight must stay on overview without calling onHealth", healthNavCalls.isEmpty())
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction() and hasText("体重")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNode(hasText("资产") and isHeading()).assertExists()
    }

    @Test fun tappingFoodAndHealthCardBodiesNavigatesWithoutAutoRecording() {
        val foodNavCalls = mutableListOf<Boolean>()
        val healthNavCalls = mutableListOf<Boolean>()
        openOverview(
            onFood = { foodNavCalls += it },
            onHealth = { healthNavCalls += it },
        )

        compose.onNodeWithText("饮食").performClick()
        compose.onNodeWithText("健康").performClick()

        assertEquals(listOf(false), foodNavCalls)
        assertEquals(listOf(false), healthNavCalls)
    }
}
