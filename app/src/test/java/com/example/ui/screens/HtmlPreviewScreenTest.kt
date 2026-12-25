package com.example.ui.screens

import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HtmlPreviewScreenTest {

    @Test
    fun resolvesSplashEntryBasedOnOnboardingState() {
        assertNull(resolveSplashEntryDestination(isDataLoaded = false, onboardingCompleted = false))
        assertNull(resolveSplashEntryDestination(isDataLoaded = false, onboardingCompleted = true))
        assertEquals(
            HtmlStartupDestination.INTRO,
            resolveSplashEntryDestination(isDataLoaded = true, onboardingCompleted = false)
        )
        assertEquals(
            HtmlStartupDestination.DASHBOARD,
            resolveSplashEntryDestination(isDataLoaded = true, onboardingCompleted = true)
        )
    }

    @Test
    fun sanitizesPinKeysAndComputesLockoutAndMessages() {
        ("0".."9").let {
            for (d in 0..9) assertEquals(d.toString(), sanitizePinKey(d.toString()))
        }
        assertEquals("del", sanitizePinKey("del"))
        assertEquals("touch", sanitizePinKey("touch"))
        assertNull(sanitizePinKey("000000"))
        assertNull(sanitizePinKey("12"))
        assertNull(sanitizePinKey("a"))
        assertNull(sanitizePinKey("';alert(1)"))

        assertEquals(0, computeCooldownSeconds(1000L, 1000L))
        assertEquals(0, computeCooldownSeconds(500L, 1000L))
        assertEquals(1, computeCooldownSeconds(1001L, 1000L))
        assertEquals(30, computeCooldownSeconds(31_000L, 1000L))

        assertTrue(
            buildPinSubtitle(
                mode = HtmlPinMode.LOCK,
                isArabic = true,
                digitCount = 0,
                failedAttempts = 3,
                cooldownSeconds = 0,
                transientMessage = null,
                isBusy = false
            ).contains("2")
        )
        assertTrue(
            buildPinSubtitle(
                mode = HtmlPinMode.LOCK,
                isArabic = true,
                digitCount = 0,
                failedAttempts = 5,
                cooldownSeconds = 12,
                transientMessage = null,
                isBusy = false
            ).contains("12")
        )
        assertTrue(
            buildPinSubtitle(
                mode = HtmlPinMode.LOCK,
                isArabic = true,
                digitCount = 0,
                failedAttempts = 5,
                cooldownSeconds = 0,
                transientMessage = null,
                isBusy = false
            ).contains("البصمة")
        )
    }

    @Test
    fun allowsOnlyLocalPreviewAssetUris() {
        assertTrue(isAllowedPreviewAssetUri(Uri.parse(PREVIEW_START_URL)))
        assertTrue(
            isAllowedPreviewAssetUri(
                Uri.parse("https://appassets.androidplatform.net/assets/ui/fonts/alexandria_300.ttf")
            )
        )
        assertTrue(
            isAllowedPreviewAssetUri(
                Uri.parse("https://appassets.androidplatform.net/assets/ui/fonts/reem_kufi_700.ttf")
            )
        )

        assertFalse(isAllowedPreviewAssetUri(Uri.parse("https://fonts.googleapis.com/css2?family=Alexandria")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("https://example.com/assets/ui/index.html")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("http://appassets.androidplatform.net/assets/ui/index.html")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("file:///android_asset/ui/index.html")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("javascript:alert(1)")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("data:text/html,<h1>x</h1>")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("https://appassets.androidplatform.net/assets/sovereign_knowledge.json")))
        assertFalse(isAllowedPreviewAssetUri(Uri.parse("https://appassets.androidplatform.net/assets/ui/../sovereign_knowledge.json")))
    }

    @Test
    fun previewHtmlAssetIsSelfContainedAndWiresStartupAndPinBridge() {
        val assets = RuntimeEnvironment.getApplication().assets
        val html = assets.open("ui/index.html").bufferedReader().use { it.readText() }

        assertFalse("Google Fonts link must be removed", html.contains("fonts.googleapis.com"))
        assertFalse("Google Static Fonts URL must not appear", html.contains("fonts.gstatic.com"))
        assertFalse("External http:// URL must not appear", html.contains("http://"))
        assertFalse("External https:// URL must not appear", html.contains("https://"))
        assertTrue("Host override must hide .tools", html.contains(".tools{display:none}"))
        assertTrue("Host override must make #phone full-screen borderless", html.contains("#phone{width:100%;height:100%;min-height:0;border-radius:0;border:0}"))

        assertTrue("Splash button must call onSplashEnter()", html.contains("onclick=\"onSplashEnter()\""))
        assertTrue("Intro skip button must call onIntroSkip()", html.contains("onclick=\"onIntroSkip()\""))
        assertTrue("Intro start button must call onIntroComplete()", html.contains("onIntroComplete()"))
        assertTrue("Bridge must invoke AsyriaBridge.onEnterFromSplash", html.contains("window.AsyriaBridge.onEnterFromSplash()"))
        assertTrue("Bridge must invoke AsyriaBridge.onOnboardingDone", html.contains("window.AsyriaBridge.onOnboardingDone()"))
        assertTrue("PIN keypad must delegate to AsyriaBridge.onPinKey before storing digits in JS", html.contains("if(hasPinBridge()){window.AsyriaBridge.onPinKey(String(k));return}"))
        assertTrue("HTML must expose __setPinUi", html.contains("window.__setPinUi=function"))
        assertTrue("HTML must expose __triggerUnlockFlood", html.contains("window.__triggerUnlockFlood=function"))
        assertTrue("HTML must wire home lock button", html.contains("onclick=\"onHomeLock()\""))
        assertTrue("HTML must expose __setTheme", html.contains("window.__setTheme=function"))
        assertTrue("HTML must expose __setHomeData", html.contains("window.__setHomeData=function"))
        assertTrue("HTML must route scan button to onScanNow", html.contains("window.AsyriaBridge.onScanNow()"))

        val requiredFonts = listOf(
            "alexandria_300.ttf",
            "alexandria_500.ttf",
            "alexandria_700.ttf",
            "reem_kufi_500.ttf",
            "reem_kufi_700.ttf"
        )
        requiredFonts.forEach { fileName ->
            assertTrue("Missing @font-face reference for $fileName", html.contains("./fonts/$fileName"))
            val bytes = assets.open("ui/fonts/$fileName").use { it.readBytes() }
            assertTrue("Font file $fileName should be non-empty", bytes.size > 10_000)
        }
    }

    @Test
    fun evaluatesRealLocalSecurityPostureAndSanitizesHomeActions() {
        val full = evaluateLocalSecurityPosture(
            deviceScreenLockSecure = true,
            appPinEnabled = true,
            networkValidated = true,
            apiKeyConfigured = true,
            lastCheckEpochMs = 1_700_000_000_000L,
            isArabic = true
        )
        assertEquals(4, full.passedCount)
        assertEquals(100, full.percent)
        assertTrue(full.title.contains("4"))
        assertTrue(full.subtitle.contains("آخر تحقق"))
        assertFalse(full.title.contains("لا توجد تهديدات"))

        val partial = evaluateLocalSecurityPosture(
            deviceScreenLockSecure = true,
            appPinEnabled = false,
            networkValidated = false,
            apiKeyConfigured = false,
            lastCheckEpochMs = 0L,
            isArabic = true
        )
        assertEquals(1, partial.passedCount)
        assertEquals(25, partial.percent)
        assertTrue(partial.subtitle.contains("لم يُجرَ تحقق"))
        assertTrue(partial.summaryToast.contains("قفل التطبيق"))

        assertEquals("link_scanner", sanitizeHomeAction("link_scanner"))
        assertEquals("vault", sanitizeHomeAction("vault"))
        assertEquals("prayer", sanitizeHomeAction("prayer"))
        assertNull(sanitizeHomeAction("javascript:alert(1)"))
        assertNull(sanitizeHomeAction("unknown_action"))
    }

    @Test
    fun buildsFactualAboutPayloadAndExposesPageBridge() {
        val assets = RuntimeEnvironment.getApplication().assets
        val html = assets.open("ui/index.html").bufferedReader().use { it.readText() }
        assertTrue("HTML must expose __setPage", html.contains("window.__setPage=function"))
        assertTrue("HTML must wire page back button", html.contains("onclick=\"onPageBack()\""))
        assertTrue("HTML must invoke AsyriaBridge.onPageBack", html.contains("window.AsyriaBridge.onPageBack()"))
        assertFalse("External http:// URL must not appear", html.contains("http://"))
        assertFalse("External https:// URL must not appear", html.contains("https://"))

        val arJson = buildAboutPagePayload(
            isArabic = true,
            isAmber = true,
            versionName = "5.0.0",
            versionCode = 5
        ).toString()
        assertTrue(arJson.contains("5.0.0"))
        assertTrue(arJson.contains("ABOUDA.AL.SHEKH.YOSSEF"))
        assertTrue(arJson.contains("AES-GCM (NoPadding)"))
        assertTrue(arJson.contains("العنبر"))
        assertFalse(arJson.contains("QUANTUM_SECURE"))
        assertFalse(arJson.contains("NEURAL_MESH"))
        assertFalse(arJson.contains("v4.0.0"))

        val enJson = buildAboutPagePayload(
            isArabic = false,
            isAmber = false,
            versionName = "5.0.0",
            versionCode = 5
        ).toString()
        assertTrue(enJson.contains("About App"))
        assertTrue(enJson.contains("Cobalt"))
        assertTrue(enJson.contains("\"dir\":\"ltr\""))
    }

    @Test
    fun buildsCompleteGlossaryPayloadUsingOriginalSvgSymbols() {
        val allowedIcons = setOf("home", "book", "shield", "chat", "learn", "set", "touch", "del")
        val arPayload = buildGlossaryPagePayload(isArabic = true)
        assertEquals("searchable_list", arPayload.getString("mode"))
        assertEquals("rtl", arPayload.getString("dir"))
        val items = arPayload.getJSONArray("items")
        assertEquals(com.example.data.CyberGlossaryData.terms.size, items.length())
        for (i in 0 until items.length()) {
            val item = items.getJSONObject(i)
            assertTrue(allowedIcons.contains(item.getString("icon")))
            assertTrue(item.getString("detail").isNotBlank())
        }
        val categories = arPayload.getJSONArray("categories")
        assertEquals(com.example.data.CyberGlossaryData.categories.size + 1, categories.length())
        assertEquals("الكل", categories.getString(0))

        val enPayload = buildGlossaryPagePayload(isArabic = false)
        assertEquals("ltr", enPayload.getString("dir"))
        assertEquals("All", enPayload.getJSONArray("categories").getString(0))
    }

    @Test
    fun buildsAllConvertedScreenPayloadsSecurelyAndFactually() {
        val checklist = buildChecklistPagePayload(
            isArabic = true,
            selectedFrequencyKey = "يومي",
            checkedIds = setOf("updates", "screen_lock")
        )
        assertEquals("blocks", checklist.getString("mode"))
        assertTrue(checklist.toString().contains("2 من"))

        assertEquals("https://www.virustotal.com", resolveVerifiedResourceUrl("open:virustotal"))
        assertEquals("https://owasp.org", resolveVerifiedResourceUrl("open:owasp"))
        assertNull(resolveVerifiedResourceUrl("open:javascript:alert(1)"))
        assertNull(resolveVerifiedResourceUrl("https://evil.example"))
        assertEquals(4, buildResourcesPagePayload(true).getJSONArray("blocks").length() - 1)

        val feedback = buildFeedbackPagePayload(
            isArabic = true,
            remaining = 0,
            resetSecs = 125,
            isLoading = false,
            result = null,
            selectedKeys = emptySet()
        )
        assertTrue(feedback.toString().contains("2m 5s"))

        val scanner = buildLinkScannerPagePayload(
            isArabic = true,
            isAnalyzing = false,
            analysisResult = "نتيجة"
        )
        assertTrue(scanner.toString().contains("لا يُفتح الرابط"))

        listOf("social_engineering", "mobile_security", "network_safety", "privacy_rights").forEach { id ->
            val sc = offlineAcademyScenarios(id, isAr = true)
            assertTrue("Expected offline scenarios for $id", sc.size >= 2)
        }

        assertTrue(isSafeExternalHttpsUrl("https://sunnah.com/bukhari:1"))
        assertFalse(isSafeExternalHttpsUrl("http://insecure.example"))
        assertFalse(isSafeExternalHttpsUrl("javascript:alert(1)"))

        assertEquals("غير مُعدّ حالياً", maskApiKeyStatus("", isArabic = true))
        val masked = maskApiKeyStatus("SECRET-KEY-123456", isArabic = true)
        assertFalse("Secret API key must NEVER be exposed", masked.contains("SECRET-KEY"))
        assertTrue(masked.contains("3456"))

        val settingsJson = buildSettingsPagePayload(
            isArabic = true,
            isAmber = true,
            autoTheme = false,
            appPinEnabled = true,
            canScheduleExactAlarms = false,
            apiKeyStatus = masked,
            apiKeyConfigured = true
        ).toString()
        assertFalse(settingsJson.contains("SECRET-KEY"))
        assertTrue(settingsJson.contains("request_exact_alarm"))
        assertTrue(settingsJson.contains("إشعارات الصلاة"))

        val chat = buildChatPagePayload(
            isArabic = true,
            messages = listOf(com.example.data.chat.ChatMessage(role = "user", content = "مرحبا")),
            isTyping = true,
            lastError = null,
            confirmingClear = false
        )
        assertTrue(chat.has("composer"))
        assertTrue(chat.getBoolean("scrollToBottom"))
        assertTrue(chat.toString().contains("مرحبا"))
    }
}
