package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.ui.screens.HtmlPinMode
import com.example.ui.screens.NativePinEntryScreen
import com.example.ui.screens.NativePinLockScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class NativePinFlowInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Before
    fun freezeInfiniteBackgroundClock() {
        composeRule.mainClock.autoAdvance = false
    }

    @Test
    fun correctPinStartsUnlockFloodOnlyAfterVerification() {
        val receivedPin = AtomicReference<String?>()
        var floodStarted = false
        var completed = false

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = false,
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                recoveryMode = false,
                onVerify = { pin, result ->
                    receivedPin.set(pin)
                    result(pin == "123456")
                },
                onForgotPin = {},
                onResetPin = { _, result -> result(false) },
                onUnlockAnimationStarted = { floodStarted = true },
                onUnlockAnimationComplete = { completed = true }
            )
        }

        enterDigits("123456")
        composeRule.waitForIdle()

        assertEquals("123456", receivedPin.get())
        assertTrue(floodStarted)
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun wrongPinClearsEntryAndShowsErrorWithoutUnlocking() {
        var floodStarted = false
        val verifyCount = AtomicInteger()

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = false,
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                recoveryMode = false,
                onVerify = { _, result ->
                    verifyCount.incrementAndGet()
                    result(false)
                },
                onForgotPin = {},
                onResetPin = { _, result -> result(false) },
                onUnlockAnimationStarted = { floodStarted = true },
                onUnlockAnimationComplete = {}
            )
        }

        enterDigits("654321")
        composeRule.waitForIdle()

        assertEquals(1, verifyCount.get())
        assertTrue(!floodStarted)
        composeRule.onNodeWithText("Incorrect app PIN.").assertIsDisplayed()
        composeRule.onNodeWithTag("native_pin_unlock_flood").assertIsNotDisplayed()
    }

    @Test
    fun fiveFailuresExposeLockoutButKeepBiometricRecoveryAvailable() {
        var biometricRequests = 0
        var verifyRequests = 0
        val lockoutUntil = System.currentTimeMillis() + 30_000L

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = false,
                failedAttempts = 5,
                lockoutUntilMillis = lockoutUntil,
                recoveryMode = false,
                onVerify = { _, result ->
                    verifyRequests++
                    result(false)
                },
                onForgotPin = { biometricRequests++ },
                onResetPin = { _, result -> result(false) },
                onUnlockAnimationStarted = {},
                onUnlockAnimationComplete = {}
            )
        }

        // The test rule freezes Compose time in @Before. Render the first frame
        // before asserting the lockout status so the initial semantics tree is committed.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_pin_status").assertTextContains("Paused · retry in ")
        composeRule.onNodeWithTag("native_pin_key_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("native_pin_key_del").assertIsNotEnabled()

        composeRule.onNodeWithTag("native_pin_key_touch").performClick()
        composeRule.waitForIdle()

        assertEquals(0, verifyRequests)
        assertEquals(1, biometricRequests)
    }

    @Test
    fun changeAndDisableModesRespectThePersistedLockout() {
        val lockoutUntil = System.currentTimeMillis() + 30_000L
        composeRule.setContent {
            NativePinEntryScreen(
                initialMode = HtmlPinMode.VERIFY_CURRENT_DISABLE,
                isArabic = false,
                failedAttempts = 5,
                lockoutUntilMillis = lockoutUntil,
                onVerifyCurrent = { _, result -> result(false) },
                onSaveNewPin = { _, result -> result(false) },
                onDisablePin = { result -> result(false) },
                onCancel = {},
                onCompleted = {}
            )
        }

        // The test rule freezes Compose time in @Before. Render the first frame
        // before asserting the lockout status so the initial semantics tree is committed.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("native_pin_status").assertTextContains("Paused · retry in ")
        composeRule.onNodeWithTag("native_pin_key_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("native_pin_key_del").assertIsNotEnabled()
        composeRule.onNodeWithTag("native_pin_key_touch").assertIsNotEnabled()
    }

    @Test
    fun rapidSixKeyInputSubmitsExactlyOneCandidate() {
        val verifyCount = AtomicInteger()
        val receivedPin = AtomicReference<String?>()

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = true,
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                recoveryMode = false,
                onVerify = { pin, result ->
                    verifyCount.incrementAndGet()
                    receivedPin.set(pin)
                    result(false)
                },
                onForgotPin = {},
                onResetPin = { _, result -> result(false) },
                onUnlockAnimationStarted = {},
                onUnlockAnimationComplete = {}
            )
        }

        enterDigits("112233")
        composeRule.waitForIdle()

        assertEquals("112233", receivedPin.get())
        assertEquals("Six fast taps must submit one PIN only", 1, verifyCount.get())
        composeRule.onNodeWithText("رمز غير صحيح.").assertIsDisplayed()
    }

    @Test
    fun arabicKeypadRemainsLeftToRightAndEveryKeyHasAnAccessibleLabel() {
        composeRule.setContent {
            NativePinLockScreen(
                isArabic = true,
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
        composeRule.waitForIdle()

        val first = composeRule.onNodeWithTag("native_pin_key_1")
            .fetchSemanticsNode().boundsInRoot
        val third = composeRule.onNodeWithTag("native_pin_key_3")
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Arabic keypad should keep 1 at the left and 3 at the right", first.left < third.left)

        (0..9).forEach { digit ->
            composeRule.onNodeWithContentDescription(digit.toString()).assertIsDisplayed()
        }
        composeRule.onNodeWithContentDescription("البصمة").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("حذف").assertIsDisplayed()
    }

    @Test
    fun slidingOffAKeyCancelsThePress() {
        val verifyCount = AtomicInteger()

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = false,
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                recoveryMode = false,
                onVerify = { _, result ->
                    verifyCount.incrementAndGet()
                    result(false)
                },
                onForgotPin = {},
                onResetPin = { _, result -> result(false) },
                onUnlockAnimationStarted = {},
                onUnlockAnimationComplete = {}
            )
        }

        val keyBounds = composeRule.onNodeWithTag("native_pin_key_1")
            .fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithTag("native_pin_key_1").performTouchInput {
            down(center)
            moveTo(androidx.compose.ui.geometry.Offset(keyBounds.right + 32f, keyBounds.center.y), delayMillis = 120)
            up()
        }

        enterDigits("23456")
        composeRule.waitForIdle()
        assertEquals(
            "A key must not register after the pointer slides outside its bounds",
            0,
            verifyCount.get()
        )
    }

    @Test
    fun biometricRecoveryCanCreateAndConfirmANewPin() {
        val saveCount = AtomicInteger()
        var floodStarted = false
        var completed = false

        composeRule.setContent {
            NativePinLockScreen(
                isArabic = false,
                failedAttempts = 5,
                lockoutUntilMillis = System.currentTimeMillis() + 30_000L,
                recoveryMode = true,
                onVerify = { _, result -> result(false) },
                onForgotPin = {},
                onResetPin = { pin, result ->
                    assertEquals("123456", pin)
                    saveCount.incrementAndGet()
                    result(true)
                },
                onUnlockAnimationStarted = { floodStarted = true },
                onUnlockAnimationComplete = { completed = true }
            )
        }

        composeRule.onNodeWithText("Create New PIN").assertIsDisplayed()
        enterDigits("123456")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Confirm New PIN").assertIsDisplayed()

        enterDigits("123456")
        composeRule.waitForIdle()

        composeRule.mainClock.advanceTimeByFrame()
        assertEquals(1, saveCount.get())
        assertTrue(floodStarted)
        composeRule.mainClock.advanceTimeBy(1_200L)
        composeRule.waitForIdle()
        assertTrue(completed)
    }

    @Test
    fun setupConfirmationMismatchDoesNotSavePin() {
        val saveCount = AtomicInteger()

        composeRule.setContent {
            NativePinEntryScreen(
                initialMode = HtmlPinMode.SETUP_CREATE,
                isArabic = false,
                failedAttempts = 0,
                lockoutUntilMillis = 0L,
                onVerifyCurrent = { _, result -> result(false) },
                onSaveNewPin = { _, result ->
                    saveCount.incrementAndGet()
                    result(true)
                },
                onDisablePin = { result -> result(true) },
                onCancel = {},
                onCompleted = {}
            )
        }

        enterDigits("111111")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Confirm New PIN").assertIsDisplayed()

        enterDigits("111112")
        composeRule.waitForIdle()

        assertEquals(0, saveCount.get())
        composeRule.onNodeWithText("PINs do not match. Start again.").assertIsDisplayed()
        composeRule.onNodeWithText("Create New PIN").assertIsDisplayed()
    }

    private fun enterDigits(value: String) {
        value.forEach { digit ->
            composeRule.onNodeWithTag("native_pin_key_$digit").performClick()
        }
        // Advance the frame that releases the sixth-digit verification callback,
        // and a second frame that commits resulting status/mode changes.
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeByFrame()
    }
}
