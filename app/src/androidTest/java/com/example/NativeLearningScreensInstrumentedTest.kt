package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.adaptive.UIConfig
import com.example.ui.screens.HtmlAcademyScreen
import com.example.ui.screens.HtmlGeminiChatScreen
import com.example.ui.screens.HtmlLibraryScreen
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.GeminiChatViewModel
import com.example.ui.viewmodel.PrayerViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeLearningScreensInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun libraryRendersAsANativePage() {
        composeRule.setContent {
            val dashboard: DashboardViewModel = viewModel()
            val prayer: PrayerViewModel = viewModel()
            HtmlLibraryScreen(
                viewModel = dashboard,
                prayerViewModel = prayer,
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_library_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("native_page_title").assertIsDisplayed()
        composeRule.onNodeWithTag("native_page_content").assertIsDisplayed()
    }

    @Test
    fun academyRendersAndNavigatesToGlossary() {
        var glossaryOpened = false
        composeRule.setContent {
            val dashboard: DashboardViewModel = viewModel()
            HtmlAcademyScreen(
                viewModel = dashboard,
                onBack = {},
                onNavigateToGlossary = { glossaryOpened = true },
                onNavigateToChecklist = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_academy_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("native_page_title").assertIsDisplayed()
        val englishGlossary = composeRule.onAllNodesWithText("Glossary").fetchSemanticsNodes()
        if (englishGlossary.isNotEmpty()) {
            composeRule.onNodeWithText("Glossary").performClick()
        } else {
            composeRule.onNodeWithText("القاموس").performClick()
        }
        composeRule.waitForIdle()
        assertTrue(glossaryOpened)
    }

    @Test
    fun geminiChatComposerSendsAndClearsTheDraft() {
        composeRule.setContent {
            val chat: GeminiChatViewModel = viewModel()
            HtmlGeminiChatScreen(
                viewModel = chat,
                uiConfig = UIConfig(),
                isArabic = false,
                onBack = {}
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_gemini_chat_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("native_page_composer")
            .performTextInput("How do I protect my account?")
        composeRule.onNodeWithText("Send").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_page_composer").assertTextEquals("")
    }
}
