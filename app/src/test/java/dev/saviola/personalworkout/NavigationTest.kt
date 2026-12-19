package dev.saviola.personalworkout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "en")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NavigationTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensEachDestinationAndReturnsToProgramsOnBack() {
        waitFor("No saved programs yet.")
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
        for ((tab, content) in listOf(
            "Exercises" to "The exercise library is empty.",
            "History" to "No recorded workouts yet.",
            "Settings" to "Appearance",
        )) {
            ui.onNodeWithText(tab).performClick()
            ui.onNodeWithText(content).assertIsDisplayed()
        }
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
    }

    @Test
    fun ukrainianAndDarkModeAreRestoredOnRecreation() {
        waitFor("Settings")
        ui.onNodeWithText("Settings").performClick()
        ui.onNodeWithText("Dark").performClick()
        ui.onNodeWithText("Ukrainian").performScrollTo().performClick()
        waitFor("Оформлення")
        ui.activityRule.scenario.recreate()
        waitFor("Оформлення")
        ui.onNodeWithText("Темна").assertIsSelected()
        ui.onNodeWithText("Українська").assertIsSelected()
        ui.activityRule.scenario.close()
        // Drop the pre-33 in-memory locale, then launch without saved Activity state.
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Налаштування")
            ui.onNodeWithText("Налаштування").performClick()
            ui.onNodeWithText("Темна").assertIsSelected()
            ui.onNodeWithText("Українська").assertIsSelected()
        }
    }

    private fun waitFor(text: String) {
        ui.waitUntil(10_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
