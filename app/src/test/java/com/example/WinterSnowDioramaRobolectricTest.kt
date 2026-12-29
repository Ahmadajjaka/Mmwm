package com.example

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.preferences.WinterSnowEffectMode
import com.example.ui.components.WinterSnowDioramaOverlay
import com.example.ui.components.WinterSnowHost
import com.example.ui.components.isWinterSnowEffectAllowed
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.theme.ThemeMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xxhdpi")
class WinterSnowDioramaRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun isWinterSnowEffectAllowed_respectsModeAndSeason() {
        assertTrue(isWinterSnowEffectAllowed(WinterSnowEffectMode.WINTER_AUTO, Calendar.DECEMBER))
        assertTrue(isWinterSnowEffectAllowed(WinterSnowEffectMode.WINTER_AUTO, Calendar.JANUARY))
        assertTrue(isWinterSnowEffectAllowed(WinterSnowEffectMode.WINTER_AUTO, Calendar.FEBRUARY))
        assertFalse(isWinterSnowEffectAllowed(WinterSnowEffectMode.WINTER_AUTO, Calendar.JULY))

        assertTrue(isWinterSnowEffectAllowed(WinterSnowEffectMode.ALWAYS_ON, Calendar.JULY))
        assertFalse(isWinterSnowEffectAllowed(WinterSnowEffectMode.OFF, Calendar.DECEMBER))
    }

    @Test
    fun winterSnowHost_showsOnPreviewTriggerAndAllowsContentInteraction() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MamoAccountingTheme(themeMode = ThemeMode.LIGHT) {
                WinterSnowHost(
                    mode = WinterSnowEffectMode.WINTER_AUTO,
                    previewTrigger = 1,
                    idleTimeoutMs = 60_000L
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Text("محتوى التطبيق", modifier = Modifier)
                    }
                }
            }
        }

        composeRule.mainClock.advanceTimeBy(1_000L)
        composeRule.onNodeWithTag("winter_snow_diorama_overlay").assertIsDisplayed()
        composeRule.onNodeWithText("أجواء شتوية • المس الشاشة للمتابعة").assertIsDisplayed()
        composeRule.onNodeWithText("محتوى التطبيق").assertIsDisplayed()
    }

    @Test
    fun winterSnowDioramaOverlay_rendersInDarkMode() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            MamoAccountingTheme(themeMode = ThemeMode.DARK) {
                WinterSnowDioramaOverlay(modifier = Modifier.fillMaxSize())
            }
        }

        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.onNodeWithText("أجواء شتوية • المس الشاشة للمتابعة").assertIsDisplayed()
    }
}
