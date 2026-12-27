package com.example

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.screens.V9AboutScreen
import com.example.ui.screens.V9StartupScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AyriaDesignPreviewScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun v9StartupScreenMountsVisibleInTheme() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                V9StartupScreen(
                    startOnIntro = false,
                    isDataLoaded = true,
                    onboardingCompleted = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("v9_startup_screen").assertIsDisplayed()
    }

    @Test
    fun v9AboutScreenMountsVisibleInTheme() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                V9AboutScreen(isArabic = true, onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("v9_about_screen").assertIsDisplayed()
    }
}
