package dev.saviola.personalworkout

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
        for ((tab, content) in listOf(
            "Exercises" to "The exercise library is empty.",
            "History" to "No recorded workouts yet.",
            "Settings" to "Appearance and language follow your device settings.",
        )) {
            ui.onNodeWithText(tab).performClick()
            ui.onNodeWithText(content).assertIsDisplayed()
        }
        ui.runOnIdle { ui.activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("No saved programs yet.").assertIsDisplayed()
    }
}
