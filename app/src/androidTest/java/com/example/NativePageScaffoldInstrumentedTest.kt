package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.screens.HtmlAboutScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

@RunWith(AndroidJUnit4::class)
class NativePageScaffoldInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun nativeAboutDisplaysItsReferenceTitleAndHandlesSystemBack() {
        val backCount = AtomicInteger()
        composeRule.setContent {
            HtmlAboutScreen(
                isArabic = true,
                onBack = { backCount.incrementAndGet() }
            )
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_about_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("native_page_title").assertTextEquals("حول التطبيق")

        composeRule.activity.onBackPressedDispatcher.onBackPressed()
        composeRule.waitForIdle()
        assertEquals(1, backCount.get())
    }
}
