package ir.nexa.messenger

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeScreenShowsOfflineDesign() {
        composeRule.onNodeWithText("گفت‌وگوها").assertExists()
        composeRule.onNodeWithText("کاملاً آفلاین").assertExists()
        composeRule.onNodeWithText("پیدا کردن دستگاه‌ها").assertExists()
    }

    @Test
    fun deviceTabOpensTheDeviceScreen() {
        composeRule.onNodeWithText("دستگاه‌ها").performClick()
        composeRule.onNodeWithText("اتصال به دستگاه‌های نزدیک").assertExists()
        composeRule.onNodeWithText("Wi‑Fi Direct").assertExists()
    }
}
