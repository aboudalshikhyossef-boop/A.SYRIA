package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.webkit.WebView
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.runtime.mutableStateOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.ui.screens.HtmlPinLockScreen
import com.example.ui.screens.HtmlThemePrefs
import com.example.ui.screens.NativePinLockScreen
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Captures the untouched HTML #pin and native Compose PIN in matching language/theme
 * configurations. The test draws the WebView/Compose views through their normal
 * rendering APIs; it never clears FLAG_SECURE or changes the app window protection.
 *
 * Files are written to the target app's external files directory so CI can collect
 * them with adb pull and publish a workflow artifact.
 */
@RunWith(AndroidJUnit4::class)
class PinVisualComparisonScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before
    fun freezeInfiniteBackgroundClock() {
        composeRule.mainClock.autoAdvance = false
    }

    @Test
    fun capturesHtmlVsComposeForBothThemesAndLanguages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val showHtml = mutableStateOf(true)
        val arabicMode = mutableStateOf(true)
        composeRule.setContent {
            if (showHtml.value) {
                HtmlPinLockScreen(
                    isArabic = arabicMode.value,
                    failedAttempts = 0,
                    lockoutUntilMillis = 0L,
                    recoveryMode = false,
                    onVerify = { _, result -> result(false) },
                    onForgotPin = {},
                    onResetPin = { _, result -> result(false) },
                    onUnlockAnimationStarted = {},
                    onUnlockAnimationComplete = {}
                )
            } else {
                NativePinLockScreen(
                    isArabic = arabicMode.value,
                    failedAttempts = 0,
                    lockoutUntilMillis = 0L,
                    recoveryMode = false,
                    onVerify = { _, result -> result(false) },
                    onForgotPin = {},
                    onResetPin = { _, result -> result(false) },
                    onUnlockAnimationStarted = {},
                    onUnlockAnimationComplete = {}
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        val outputDir = File(context.getExternalFilesDir(null), "pin-comparison")
        outputDir.deleteRecursively()
        assertTrue("Could not create screenshot output directory", outputDir.mkdirs() || outputDir.isDirectory)
        val originalAmber = HtmlThemePrefs.isAmber(context)

        try {
            listOf(false, true).forEach { amber ->
                listOf(true, false).forEach { arabic ->
                    HtmlThemePrefs.setAmber(context, amber)
                    composeRule.runOnUiThread {
                        arabicMode.value = arabic
                        showHtml.value = true
                    }
                    composeRule.mainClock.advanceTimeByFrame()
                    composeRule.waitForIdle()

                    val html = captureHtmlPin(arabic)
                    composeRule.runOnUiThread { showHtml.value = false }
                    composeRule.mainClock.advanceTimeByFrame()
                    composeRule.waitForIdle()
                    val native = captureNativePin()
                    val pair = combineSideBySide(html, native)

                    val themeName = if (amber) "amber" else "cobalt"
                    val languageName = if (arabic) "ar" else "en"
                    val file = File(outputDir, "pin-$themeName-$languageName.png")
                    FileOutputStream(file).use { stream ->
                        assertTrue("PNG encoder failed for $file", pair.compress(Bitmap.CompressFormat.PNG, 100, stream))
                    }

                    pair.recycle()
                    html.recycle()
                    native.recycle()
                }
            }
        } finally {
            HtmlThemePrefs.setAmber(context, originalAmber)
        }
    }

    private fun captureHtmlPin(isArabic: Boolean): Bitmap {
        composeRule.onNodeWithTag("html_pin_lock_webview").assertIsDisplayed()

        val viewRef = AtomicReference<WebView?>()
        composeRule.waitUntil(timeoutMillis = 20_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                viewRef.set(findWebView(composeRule.activity.findViewById(android.R.id.content)))
            }
            viewRef.get()?.let { webView ->
                evaluateJavaScript(webView, "document.readyState === 'complete' && " +
                    "document.querySelector('#pin.on') !== null") == "true"
            } ?: false
        }

        val webView = checkNotNull(viewRef.get())
        evaluateJavaScript(webView, "window.__setLocale($isArabic); true;")
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()

        val bitmapRef = AtomicReference<Bitmap>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val width = webView.width.coerceAtLeast(1)
            val height = webView.height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            webView.draw(Canvas(bitmap))
            bitmapRef.set(bitmap)
        }
        return checkNotNull(bitmapRef.get())
    }

    private fun captureNativePin(): Bitmap {
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        return composeRule
            .onNodeWithTag("native_pin_lock_screen")
            .captureToImage()
            .asAndroidBitmap()
            .copy(Bitmap.Config.ARGB_8888, false)
    }

    private fun combineSideBySide(html: Bitmap, compose: Bitmap): Bitmap {
        val height = maxOf(html.height, compose.height)
        val htmlWidth = (html.width.toFloat() * height / html.height).toInt().coerceAtLeast(1)
        val composeWidth = (compose.width.toFloat() * height / compose.height).toInt().coerceAtLeast(1)
        val result = Bitmap.createBitmap(htmlWidth + composeWidth, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(html, null, Rect(0, 0, htmlWidth, height), paint)
        canvas.drawBitmap(compose, null, Rect(htmlWidth, 0, htmlWidth + composeWidth, height), paint)
        return result
    }

    private fun findWebView(view: android.view.View): WebView? {
        if (view is WebView) return view
        if (view is android.view.ViewGroup) {
            for (index in 0 until view.childCount) {
                findWebView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    private fun evaluateJavaScript(webView: WebView, script: String): String? {
        val result = AtomicReference<String?>()
        val completed = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            webView.evaluateJavascript(script) {
                result.set(it)
                completed.countDown()
            }
        }
        return if (completed.await(3, TimeUnit.SECONDS)) result.get()?.removeSurrounding("\"") else null
    }
}
