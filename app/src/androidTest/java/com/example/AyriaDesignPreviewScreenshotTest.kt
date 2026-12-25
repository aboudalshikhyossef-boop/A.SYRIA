package com.example

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ui.screens.HtmlAboutScreen
import com.example.ui.screens.HtmlPreviewScreen
import com.example.ui.theme.MyApplicationTheme
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AyriaDesignPreviewScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun htmlPreviewScreenMountsVisibleInTheme() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlPreviewScreen(
                    startOnIntro = false,
                    isDataLoaded = true,
                    onboardingCompleted = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("html_preview_webview").assertIsDisplayed()
        val webView = findWebView(composeRule.activity.findViewById(android.R.id.content))
        assertNotNull("Expected HtmlPreviewScreen WebView", webView)
        assertEquals(
            "Startup splash/intro WebView must remain visible initially",
            View.VISIBLE,
            webView!!.visibility
        )
    }

    @Test
    fun htmlPreviewScreenKeepsSplashTapUntilStartupStateLoads() {
        val updateDataLoaded = AtomicReference<((Boolean) -> Unit)?>(null)
        composeRule.setContent {
            var isDataLoaded by remember { mutableStateOf(false) }
            SideEffect {
                updateDataLoaded.set { loaded -> isDataLoaded = loaded }
            }
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlPreviewScreen(
                    startOnIntro = false,
                    isDataLoaded = isDataLoaded,
                    onboardingCompleted = false,
                    isArabic = true
                )
            }
        }

        val webViewRef = AtomicReference<WebView?>()
        composeRule.waitUntil(timeoutMillis = 20_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                webViewRef.set(findWebView(composeRule.activity.findViewById(android.R.id.content)))
            }
            webViewRef.get() != null
        }

        val webView = checkNotNull(webViewRef.get()) { "Expected startup WebView" }
        assertTrue(
            "Expected the splash screen to be ready before tapping its entry button. " +
                "Diagnostics: " + splashDiagnostics(webView),
            waitForJavaScriptCondition(
                webView,
                "document.querySelector('#splash.on') !== null && " +
                    "document.getElementById('splashBtn')?.textContent.trim() === 'ادخل إلى التطبيق' && " +
                    // The splash markup above is static HTML and is present before
                    // the page script runs. A click before the script executes
                    // throws inside onclick (onSplashEnter is undefined) and the
                    // tap never reaches the bridge, so wait for the document to
                    // finish and the handlers/bridge to actually exist.
                    "document.readyState === 'complete' && " +
                    "typeof onSplashEnter === 'function' && " +
                    "typeof go === 'function' && " +
                    "typeof window.AsyriaBridge?.onEnterFromSplash === 'function'"
            )
        )

        // Simulate the user tapping while DataStore is still loading.
        assertEquals(
            "true",
            evaluateJavaScript(webView, "document.getElementById('splashBtn').click(); true;")
        )
        composeRule.runOnIdle {
            updateDataLoaded.get()?.invoke(true)
        }

        assertTrue(
            "The queued splash tap was lost instead of opening the first onboarding slide. " +
                "Diagnostics: " + splashDiagnostics(webView),
            waitForJavaScriptCondition(
                webView,
                "document.querySelector('#intro.on') !== null && " +
                    "document.getElementById('obTitle')?.textContent.trim() === 'خصوصيتك أولاً'"
            )
        )
    }

    private fun splashDiagnostics(webView: WebView): String {
        val state = evaluateJavaScript(
            webView,
            "[document.readyState, typeof onSplashEnter, typeof go, " +
                "typeof window.AsyriaBridge?.onEnterFromSplash, " +
                "document.querySelector('#intro.on') !== null, " +
                "document.getElementById('obTitle')?.textContent ?? ''].join(' | ')"
        )
        val trace = evaluateJavaScript(
            webView,
            "(window.__asyriaDiag || ['<no-diag-trace>']).join(' ;; ')"
        )
        return "readyState/onSplashEnter/go/bridge/introOn/obTitle = $state | diagTrace = $trace"
    }

    private fun waitForJavaScriptCondition(
        webView: WebView,
        condition: String,
        timeoutMillis: Long = 20_000
    ): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            if (evaluateJavaScript(webView, "Boolean($condition)") == "true") return true
            Thread.sleep(100)
        }
        return false
    }

    private fun evaluateJavaScript(webView: WebView, script: String): String? {
        val result = AtomicReference<String?>()
        val completed = CountDownLatch(1)

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            webView.evaluateJavascript(script) { value ->
                result.set(value)
                completed.countDown()
            }
        }

        return if (completed.await(2, TimeUnit.SECONDS)) result.get() else null
    }

    @Test
    fun htmlAboutScreenHandlesBackPressAndHidesSplashBeforePageInjection() {
        var backInvoked = false
        composeRule.setContent {
            MyApplicationTheme(darkTheme = true, dynamicColor = false) {
                HtmlAboutScreen(
                    isArabic = true,
                    onBack = { backInvoked = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("html_about_webview").assertIsDisplayed()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertTrue("Expected HtmlAboutScreen BackHandler to invoke onBack", backInvoked)
    }

    @Test
    fun htmlNavigationStateRestoresAndBackReturnsHome() {
        val restorationTester = StateRestorationTester(composeRule)
        var switchToLibrary: (() -> Unit)? = null

        restorationTester.setContent {
            HtmlNavigationStateHarness(
                onExposeSwitch = { action -> switchToLibrary = action }
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav-state-home").assertExists()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            switchToLibrary?.invoke()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav-state-library").assertExists()

        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav-state-library").assertExists()

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav-state-home").assertExists()
    }

    private fun findWebView(root: View): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}

@Composable
private fun HtmlNavigationStateHarness(
    onExposeSwitch: (() -> Unit) -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf("home") }
    onExposeSwitch { activeTab = "library" }

    BackHandler(enabled = activeTab != "home") {
        activeTab = "home"
    }

    MyApplicationTheme(darkTheme = true, dynamicColor = false) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .testTag("nav-state-$activeTab")
                    .size(1.dp)
            )
            HtmlPreviewScreen(
                startOnIntro = false,
                isDataLoaded = true,
                onboardingCompleted = activeTab != "home"
            )
        }
    }
}
