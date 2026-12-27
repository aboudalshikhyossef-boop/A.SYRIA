package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V9ScreensLogicTest {

    @Test
    fun resolvesSplashEntryBasedOnOnboardingState() {
        assertNull(resolveSplashEntryDestination(isDataLoaded = false, onboardingCompleted = false))
        assertNull(resolveSplashEntryDestination(isDataLoaded = false, onboardingCompleted = true))
        assertEquals(
            V9StartupDestination.INTRO,
            resolveSplashEntryDestination(isDataLoaded = true, onboardingCompleted = false)
        )
        assertEquals(
            V9StartupDestination.DASHBOARD,
            resolveSplashEntryDestination(isDataLoaded = true, onboardingCompleted = true)
        )
    }

    @Test
    fun sanitizesPinKeysAndComputesLockoutAndMessages() {
        for (d in 0..9) assertEquals(d.toString(), sanitizePinKey(d.toString()))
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
                mode = V9PinMode.LOCK,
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
                mode = V9PinMode.LOCK,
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
                mode = V9PinMode.LOCK,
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
    fun evaluatesSecurityPostureResourcesQiblaAndMasking() {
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

        assertEquals("https://www.virustotal.com", resolveVerifiedResourceUrl("open:virustotal"))
        assertEquals("https://owasp.org", resolveVerifiedResourceUrl("open:owasp"))
        assertNull(resolveVerifiedResourceUrl("open:javascript:alert(1)"))
        assertNull(resolveVerifiedResourceUrl("https://evil.example"))

        assertTrue(isSafeExternalHttpsUrl("https://sunnah.com/bukhari:1"))
        assertFalse(isSafeExternalHttpsUrl("http://insecure.example"))
        assertFalse(isSafeExternalHttpsUrl("javascript:alert(1)"))

        assertEquals("غير مُعدّ حالياً", maskApiKeyStatus("", isArabic = true))
        val masked = maskApiKeyStatus("SECRET-KEY-123456", isArabic = true)
        assertFalse(masked.contains("SECRET-KEY"))
        assertTrue(masked.contains("3456"))

        val aligned = computeQiblaCompassGuidance(
            qiblaDegrees = 165.0,
            azimuthDegrees = 163f,
            hasCompassSensors = true,
            hasOrientationReading = true,
            isArabic = true
        )
        assertTrue(aligned.isAligned)
        assertEquals(2, aligned.deltaDegrees)

        val wrapRight = computeQiblaCompassGuidance(
            qiblaDegrees = 10.0,
            azimuthDegrees = 350f,
            hasCompassSensors = true,
            hasOrientationReading = true,
            isArabic = false
        )
        assertFalse(wrapRight.isAligned)
        assertEquals(20, wrapRight.deltaDegrees)

        val turnLeft = computeQiblaCompassGuidance(
            qiblaDegrees = 150.0,
            azimuthDegrees = 180f,
            hasCompassSensors = true,
            hasOrientationReading = true,
            isArabic = false
        )
        assertEquals(-30, turnLeft.deltaDegrees)
    }
}
