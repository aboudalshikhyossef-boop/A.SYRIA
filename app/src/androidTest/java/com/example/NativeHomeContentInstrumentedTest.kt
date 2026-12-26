package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.screens.NativeHomeContent
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NativeHomeContentInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun nativeHomeDialSelectsSecurityTabAndRoutesItsAction() {
        val payload = JSONObject().apply {
            put("gaugePercent", 75)
            put("gaugeTitle", "3 of 4 active")
            put("gaugeSubtitle", "Not checked yet")
            put("homeRows", JSONArray())
            put("tabRows", JSONObject().put("2", JSONArray().put(
                JSONObject().put("action", "link_scanner")
                    .put("icon", "shield")
                    .put("title", "Link Scanner")
                    .put("subtitle", "Inspect suspicious URL structure")
            )))
        }
        var selectedAction = ""
        composeRule.setContent {
            var selectedTab by remember { mutableIntStateOf(0) }
            NativeHomeContent(
                payload = payload,
                isArabic = false,
                isAmber = false,
                selectedTab = selectedTab,
                onTabChanged = { selectedTab = it },
                onLock = {},
                onScan = {},
                onAction = { selectedAction = it }
            )
        }

        composeRule.onNodeWithTag("native_home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("native_home_title").assertTextEquals("Your Safe Space")
        composeRule.onNodeWithTag("native_home_tab_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_home_title").assertTextEquals("Security Center")
        composeRule.onNodeWithTag("native_home_action_link_scanner").assertIsDisplayed()
        composeRule.onNodeWithTag("native_home_action_link_scanner").performClick()
        assertEquals("link_scanner", selectedAction)
    }
}
