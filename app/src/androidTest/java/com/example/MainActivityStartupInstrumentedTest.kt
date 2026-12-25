package com.example

import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies that the real launcher Activity starts and renders its HTML splash.
 *
 * The splash destination decision and the WebView bridge's first-run transition
 * are tested independently with explicit state in HtmlPreviewScreen tests.
 */
@RunWith(AndroidJUnit4::class)
class MainActivityStartupInstrumentedTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun launcherActivityRendersItsHtmlSplashScreen() {
        val webViewRef = AtomicReference<WebView?>()

        composeRule.waitUntil(timeoutMillis = 30_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                webViewRef.set(
                    findWebView(composeRule.activity.findViewById(android.R.id.content))
                )
            }
            webViewRef.get() != null
        }

        val startupWebView = webViewRef.get()
        assertNotNull("Expected MainActivity to render its HTML startup WebView", startupWebView)

        assertTrue(
            "The Arabic splash screen did not finish loading in WebView",
            waitForJavaScriptCondition(
                checkNotNull(startupWebView),
                "document.readyState === 'complete' && " +
                    "document.querySelector('#splash.on') !== null && " +
                    "document.getElementById('splashBtn')?.textContent.trim() === 'ادخل إلى التطبيق'"
            )
        )
    }

    private fun waitForJavaScriptCondition(
        webView: WebView,
        condition: String,
        timeoutMillis: Long = 30_000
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

    private fun findWebView(root: View): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                findWebView(root.getChildAt(index))?.let { return it }
            }
        }
        return null
    }
}
