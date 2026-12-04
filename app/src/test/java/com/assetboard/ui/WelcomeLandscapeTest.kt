package com.assetboard.ui

import android.app.Application
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.assetboard.CloseTestContainers
import com.assetboard.TestContainers
import com.assetboard.data.ThemeMode
import com.assetboard.data.AccountKind
import com.assetboard.ui.account.AccountEditViewModel
import kotlinx.coroutines.runBlocking
import com.assetboard.ui.theme.AssetBoardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A fresh install in a 960 × 540 landscape window with accessibility text enabled. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w480dp-h270dp-land-xhdpi")
class WelcomeLandscapeTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val rules: TestRule = RuleChain.outerRule(compose).around(CloseTestContainers())

    private fun tapWelcomeAction(label: String) {
        val container = TestContainers.open(ApplicationProvider.getApplicationContext())
        container.settings.setBool(container.settings.networkEnabled, false)
        compose.setContent {
            CompositionLocalProvider(
                LocalContainer provides container,
                LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.6f),
            ) {
                AssetBoardTheme(ThemeMode.LIGHT, upIsRed = true) { AppNav(open = null, onOpenHandled = {}) }
            }
        }
        waitFor(label)
        val verticalScroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        if (compose.onAllNodes(hasText(label) and hasAnyAncestor(verticalScroll)).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText(label).performScrollTo()
        }
        compose.onNodeWithText(label).assertIsDisplayed().performTouchInput { click() }
    }

    private fun waitFor(label: String) = compose.waitUntil(5_000) {
        compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun addAccountOpensTheEditor() {
        tapWelcomeAction("添加第一个账户")
        waitFor("新建账户")
        compose.onNodeWithText("新建账户").assertIsDisplayed()
    }

    @Test fun abandoningFirstAccountStillOffersRestore() {
        tapWelcomeAction("添加第一个账户")
        waitFor("新建账户")
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitFor("恢复已有备份")
    }

    @Test fun investmentGroupSuggestsItsTypeAndRespectsAnExplicitChoice() {
        val c = TestContainers.open(ApplicationProvider.getApplicationContext())
        runBlocking(c.gate.bound()) { c.repository.seedDefaultGroups() }
        val vm = compose.runOnIdle { AccountEditViewModel(c, null, "default-investment") }
        compose.waitUntil(5_000) { vm.loaded }
        compose.runOnIdle {
            assertEquals(AccountKind.INVESTMENT, vm.kind)
            vm.chooseGroup(vm.groups.first { it.id == "default-cash" })
            assertEquals(AccountKind.NORMAL, vm.kind)
            vm.chooseType(AccountKind.NORMAL)
            vm.chooseGroup(vm.groups.first { it.id == "default-investment" })
            assertEquals(AccountKind.NORMAL, vm.kind)
        }
    }

    @Test fun restoreOpensTheDocumentPicker() {
        tapWelcomeAction("恢复已有备份")
        waitFor("从备份恢复")
        compose.waitForIdle()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, shadowOf(compose.activity).nextStartedActivityForResult?.intent?.action)
    }
}
