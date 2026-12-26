package com.example.ui.screens

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import com.example.ui.design.GlassSurface
import com.example.ui.design.system.AyriaDesignSystem
import com.example.ui.design.system.AyriaDurationTokens
import com.example.ui.design.system.AyriaLiquidBackground
import com.example.ui.design.system.AyriaPalette
import com.example.ui.design.system.LocalAyriaFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.withFrameNanos
import java.security.MessageDigest

private const val NATIVE_PIN_LENGTH = 6
private const val NATIVE_PIN_LOCKOUT_MS = 30_000L
private const val NATIVE_PIN_FLOOD_MS = 1_150

private val PinKeyShape = RoundedCornerShape(
    topStart = 38.dp,
    topEnd = 38.dp,
    bottomEnd = 30.dp,
    bottomStart = 30.dp
)
private val PinVesselShape = RoundedCornerShape(
    topStart = 999.dp,
    topEnd = 999.dp,
    bottomEnd = 44.dp,
    bottomStart = 44.dp
)

/**
 * Native Compose replacement for the HTML #pin startup lock surface.
 *
 * The HTML source and HtmlPinLockScreen remain intact for reference and screenshot
 * comparison until the native screen is approved. PIN checks, lockout, encrypted
 * record creation, and DataStore writes continue through the existing callbacks.
 */
@Composable
fun NativePinLockScreen(
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    recoveryMode: Boolean,
    onVerify: (String, (Boolean) -> Unit) -> Unit,
    onForgotPin: () -> Unit,
    onResetPin: (String, (Boolean) -> Unit) -> Unit,
    onUnlockAnimationStarted: () -> Unit,
    onUnlockAnimationComplete: () -> Unit
) {
    BackHandler(enabled = true) {}

    NativePinScreen(
        initialMode = if (recoveryMode) HtmlPinMode.RECOVERY_CREATE else HtmlPinMode.LOCK,
        modeKey = recoveryMode,
        isArabic = isArabic,
        failedAttempts = failedAttempts,
        lockoutUntilMillis = lockoutUntilMillis,
        isLockOverlay = true,
        onVerifyCurrent = onVerify,
        onSaveNewPin = onResetPin,
        onBiometricTap = {
            if (failedAttempts >= 5) {
                onForgotPin()
                null
            } else {
                if (isArabic) "استرداد البصمة متاح بعد 5 محاولات خاطئة"
                else "Biometric recovery is available after 5 failed attempts"
            }
        },
        onDisablePin = null,
        onSuccessBeforeFlood = onUnlockAnimationStarted,
        onSuccessAfterFlood = onUnlockAnimationComplete
    )
}

/** Native Compose replacement for the App Lock create/change/disable PIN steps. */
@Composable
fun NativePinEntryScreen(
    initialMode: HtmlPinMode,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: (((Boolean) -> Unit) -> Unit)?,
    onCancel: () -> Unit,
    onCompleted: () -> Unit
) {
    BackHandler(enabled = true) { onCancel() }

    NativePinScreen(
        initialMode = initialMode,
        modeKey = initialMode,
        isArabic = isArabic,
        failedAttempts = failedAttempts,
        lockoutUntilMillis = lockoutUntilMillis,
        isLockOverlay = false,
        onVerifyCurrent = onVerifyCurrent,
        onSaveNewPin = onSaveNewPin,
        onDisablePin = onDisablePin,
        onBiometricTap = {
            if (isArabic) "أدخل الرمز المكوّن من 6 أرقام"
            else "Enter your 6-digit PIN"
        },
        onSuccessBeforeFlood = {},
        onSuccessAfterFlood = onCompleted
    )
}

@Composable
private fun NativePinScreen(
    initialMode: HtmlPinMode,
    modeKey: Any,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    isLockOverlay: Boolean,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: (((Boolean) -> Unit) -> Unit)?,
    onBiometricTap: () -> String?,
    onSuccessBeforeFlood: () -> Unit,
    onSuccessAfterFlood: () -> Unit
) {
    val context = LocalContext.current
    val isAmber = remember(context) { HtmlThemePrefs.isAmber(context) }
    val palette = if (isAmber) AyriaPalette.Amber else AyriaPalette.Cobalt
    val scope = rememberCoroutineScope()
    val pinBuffer = remember { CharArray(NATIVE_PIN_LENGTH) }
    val firstEntryBuffer = remember { CharArray(NATIVE_PIN_LENGTH) }

    var digitCount by remember { mutableIntStateOf(0) }
    var currentMode by remember(modeKey) { mutableStateOf(initialMode) }
    var transientMessage by remember(modeKey) { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    var isUnlocking by remember { mutableStateOf(false) }
    var completionDelivered by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val latestArabic by rememberUpdatedState(isArabic)
    val latestMode by rememberUpdatedState(currentMode)
    val latestVerify by rememberUpdatedState(onVerifyCurrent)
    val latestSave by rememberUpdatedState(onSaveNewPin)
    val latestDisable by rememberUpdatedState(onDisablePin)
    val latestBiometric by rememberUpdatedState(onBiometricTap)
    val latestBeforeFlood by rememberUpdatedState(onSuccessBeforeFlood)
    val latestAfterFlood by rememberUpdatedState(onSuccessAfterFlood)

    fun clearEntryBuffer() {
        pinBuffer.fill('\u0000')
        digitCount = 0
    }

    fun clearFirstEntryBuffer() {
        firstEntryBuffer.fill('\u0000')
    }

    fun deliverCompletionOnce() {
        if (completionDelivered) return
        completionDelivered = true
        clearEntryBuffer()
        clearFirstEntryBuffer()
        latestAfterFlood()
    }

    LaunchedEffect(modeKey) {
        clearEntryBuffer()
        clearFirstEntryBuffer()
        isVerifying = false
        isUnlocking = false
        transientMessage = null
        completionDelivered = false
    }

    LaunchedEffect(lockoutUntilMillis) {
        while (lockoutUntilMillis > System.currentTimeMillis()) {
            nowMillis = System.currentTimeMillis()
            delay(200)
        }
        nowMillis = System.currentTimeMillis()
    }

    DisposableEffect(Unit) {
        onDispose {
            pinBuffer.fill('\u0000')
            firstEntryBuffer.fill('\u0000')
        }
    }

    // A persisted cooldown blocks password verification/change/disable, but a
    // successful device-biometric recovery is explicitly allowed to replace the PIN.
    val cooldownApplies = currentMode == HtmlPinMode.LOCK ||
        currentMode == HtmlPinMode.VERIFY_CURRENT_CHANGE ||
        currentMode == HtmlPinMode.VERIFY_CURRENT_DISABLE
    val cooldownSeconds = if (cooldownApplies) {
        computeCooldownSeconds(lockoutUntilMillis, nowMillis)
    } else {
        0
    }
    val cooldownFraction = if (cooldownSeconds > 0) {
        ((lockoutUntilMillis - nowMillis).coerceAtLeast(0L).toFloat() /
            NATIVE_PIN_LOCKOUT_MS.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val waterTarget = when {
        cooldownSeconds > 0 -> cooldownFraction
        isVerifying || isUnlocking -> 1f
        else -> digitCount / NATIVE_PIN_LENGTH.toFloat()
    }
    val waterFraction by animateFloatAsState(
        targetValue = waterTarget,
        animationSpec = when {
            isVerifying || isUnlocking -> snap()
            cooldownSeconds > 0 -> tween(durationMillis = 180)
            else -> tween(
                durationMillis = 450,
                easing = CubicBezierEasing(0.3f, 1.5f, 0.5f, 1f)
            )
        },
        label = "native_pin_water_fill"
    )

    val isNumericInputBlocked = isVerifying || isUnlocking || cooldownSeconds > 0
    val isAllInputBlocked = isVerifying || isUnlocking

    fun showTransientMessage(message: String?) {
        if (!message.isNullOrBlank()) transientMessage = message
    }

    fun finishVerificationFailure(message: String) {
        isVerifying = false
        clearEntryBuffer()
        transientMessage = message
    }

    fun startUnlockFlood() {
        if (isUnlocking) return
        isUnlocking = true
        clearEntryBuffer()
        clearFirstEntryBuffer()
        isVerifying = false
        transientMessage = null
    }

    fun submitCurrentPin(candidate: String, mode: HtmlPinMode) {
        isVerifying = true
        transientMessage = null
        // Keep digitCount == 6 until the callback completes. This presents the
        // fully filled vessel and verifying status in the same Compose frame.
        scope.launch {
            withFrameNanos { }
            latestVerify(candidate) { valid ->
                scope.launch {
                    if (!valid) {
                        finishVerificationFailure(
                            when (mode) {
                                HtmlPinMode.LOCK -> if (latestArabic) "رمز غير صحيح." else "Incorrect app PIN."
                                else -> if (latestArabic) {
                                    "الرمز غير صحيح أو مهلة الانتظار فعّالة."
                                } else {
                                    "Incorrect PIN or cooldown is active."
                                }
                            }
                        )
                        return@launch
                    }
                    when (mode) {
                        HtmlPinMode.LOCK -> startUnlockFlood()
                        HtmlPinMode.VERIFY_CURRENT_CHANGE -> {
                            isVerifying = false
                            clearEntryBuffer()
                            clearFirstEntryBuffer()
                            transientMessage = null
                            currentMode = HtmlPinMode.SETUP_CREATE
                        }
                        HtmlPinMode.VERIFY_CURRENT_DISABLE -> {
                            val disable = latestDisable
                            if (disable == null) {
                                isVerifying = false
                                deliverCompletionOnce()
                            } else {
                                disable { disabled ->
                                    scope.launch {
                                        isVerifying = false
                                        if (disabled) {
                                            deliverCompletionOnce()
                                        } else {
                                            finishVerificationFailure(
                                                if (latestArabic) "تعذّر إيقاف القفل. حاول مجدداً."
                                                else "Could not disable app lock. Retry."
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> isVerifying = false
                    }
                }
            }
        }
    }

    fun submitNewPin(candidate: String, mode: HtmlPinMode) {
        isVerifying = true
        transientMessage = null
        scope.launch {
            withFrameNanos { }
            latestSave(candidate) { saved ->
                scope.launch {
                    if (saved) {
                        startUnlockFlood()
                    } else {
                        isVerifying = false
                        clearEntryBuffer()
                        currentMode = if (mode == HtmlPinMode.RECOVERY_CONFIRM) {
                            HtmlPinMode.RECOVERY_CREATE
                        } else {
                            HtmlPinMode.SETUP_CREATE
                        }
                        transientMessage = if (latestArabic) {
                            "تعذّر حفظ الرمز بأمان. حاول مجدداً."
                        } else {
                            "Could not save PIN securely. Retry."
                        }
                        clearFirstEntryBuffer()
                    }
                }
            }
        }
    }

    fun handleSixDigits() {
        val mode = latestMode
        val candidate = String(pinBuffer, 0, NATIVE_PIN_LENGTH)

        when (mode) {
            HtmlPinMode.LOCK,
            HtmlPinMode.VERIFY_CURRENT_CHANGE,
            HtmlPinMode.VERIFY_CURRENT_DISABLE -> submitCurrentPin(candidate, mode)

            HtmlPinMode.RECOVERY_CREATE,
            HtmlPinMode.SETUP_CREATE -> {
                candidate.toCharArray().copyInto(firstEntryBuffer)
                clearEntryBuffer()
                transientMessage = null
                currentMode = if (mode == HtmlPinMode.RECOVERY_CREATE) {
                    HtmlPinMode.RECOVERY_CONFIRM
                } else {
                    HtmlPinMode.SETUP_CONFIRM
                }
            }

            HtmlPinMode.RECOVERY_CONFIRM,
            HtmlPinMode.SETUP_CONFIRM -> {
                val firstBytes = ByteArray(NATIVE_PIN_LENGTH) { firstEntryBuffer[it].code.toByte() }
                val secondBytes = ByteArray(NATIVE_PIN_LENGTH) { pinBuffer[it].code.toByte() }
                val matches = try {
                    MessageDigest.isEqual(firstBytes, secondBytes)
                } finally {
                    firstBytes.fill(0)
                    secondBytes.fill(0)
                }
                if (!matches) {
                    clearEntryBuffer()
                    clearFirstEntryBuffer()
                    transientMessage = if (latestArabic) {
                        "الرمزان غير متطابقين. ابدأ من جديد."
                    } else {
                        "PINs do not match. Start again."
                    }
                    currentMode = if (mode == HtmlPinMode.RECOVERY_CONFIRM) {
                        HtmlPinMode.RECOVERY_CREATE
                    } else {
                        HtmlPinMode.SETUP_CREATE
                    }
                } else {
                    clearFirstEntryBuffer()
                    submitNewPin(candidate, mode)
                }
            }
        }
    }

    fun handleKey(key: String) {
        // Read the source states directly in the event callback rather than a
        // derived value captured by the previous composition. This closes the
        // same-frame window after digit six sets isVerifying.
        if (isVerifying || isUnlocking) return
        val lockoutActive = (
            currentMode == HtmlPinMode.LOCK ||
                currentMode == HtmlPinMode.VERIFY_CURRENT_CHANGE ||
                currentMode == HtmlPinMode.VERIFY_CURRENT_DISABLE
            ) && computeCooldownSeconds(
                lockoutUntilMillis,
                System.currentTimeMillis()
            ) > 0

        if (key == "touch") {
            clearEntryBuffer()
            transientMessage = latestBiometric()
            return
        }
        if (key == "del") {
            if (lockoutActive) return
            if (digitCount > 0) {
                digitCount -= 1
                pinBuffer[digitCount] = '\u0000'
            }
            transientMessage = null
            return
        }
        if (lockoutActive || key.length != 1 || key[0] !in '0'..'9') return
        if (digitCount >= NATIVE_PIN_LENGTH) return
        transientMessage = null
        pinBuffer[digitCount] = key[0]
        digitCount += 1
        if (digitCount == NATIVE_PIN_LENGTH) handleSixDigits()
    }

    val title = buildPinTitle(currentMode, isArabic)
    val subtitle = if (cooldownSeconds > 0) {
        if (isArabic) "تم إيقاف المحاولات · انتظر $cooldownSeconds ثانية"
        else "Paused · retry in $cooldownSeconds seconds"
    } else {
        buildPinSubtitle(
            mode = currentMode,
            isArabic = isArabic,
            digitCount = digitCount,
            failedAttempts = failedAttempts,
            cooldownSeconds = 0,
            transientMessage = transientMessage,
            isBusy = isVerifying
        )
    }
    val statusDescription = when {
        isVerifying -> if (isArabic) "جارٍ التحقق" else "Verifying"
        cooldownSeconds > 0 -> if (isArabic) "القفل المؤقت مفعّل" else "Temporary lockout active"
        digitCount > 0 -> if (isArabic) "$digitCount من 6" else "$digitCount of 6"
        else -> if (isArabic) "أدخل ستة أرقام" else "Enter six digits"
    }

    val floodProgress = remember { Animatable(1f) }
    LaunchedEffect(isUnlocking) {
        if (isUnlocking) {
            latestBeforeFlood()
            floodProgress.snapTo(1f)
            floodProgress.animateTo(
                targetValue = -1.60f,
                animationSpec = keyframes {
                    durationMillis = NATIVE_PIN_FLOOD_MS
                    1f at 0 using CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
                    (-0.14f) at (NATIVE_PIN_FLOOD_MS / 2) using
                        CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
                    (-1.60f) at NATIVE_PIN_FLOOD_MS
                }
            )
            deliverCompletionOnce()
        }
    }

    AyriaDesignSystem(palette = palette) {
        AyriaLiquidBackground(
            modifier = Modifier
                .fillMaxSize()
                .testTag(if (isLockOverlay) "native_pin_lock_screen" else "native_pin_entry_screen"),
            palette = palette
        ) { hazeState ->
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(
                            start = 22.dp,
                            top = 34.dp,
                            end = 22.dp,
                            bottom = 22.dp
                        )
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(6.dp))
                        PinWaterVessel(
                            hazeState = hazeState,
                            palette = palette,
                            fillFraction = waterFraction
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = title,
                            style = TextStyle(
                                brush = Brush.linearGradient(
                                    colorStops = arrayOf(
                                        0f to palette.titlePrimary,
                                        0.20f to palette.titlePrimary,
                                        0.80f to palette.titleSecondary,
                                        1f to palette.titleSecondary
                                    )
                                ),
                                fontFamily = LocalAyriaFonts.current.reemKufi,
                                fontWeight = FontWeight.Medium,
                                fontSize = 24.sp,
                                lineHeight = 38.4.sp
                            ),
                            modifier = Modifier.testTag("native_pin_title")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .semantics {
                                    contentDescription = statusDescription
                                    liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .padding(end = 8.dp)
                                        .size(16.dp),
                                    color = palette.accentB,
                                    strokeWidth = 2.dp
                                )
                            }
                            Text(
                                text = subtitle,
                                color = palette.soft,
                                fontFamily = LocalAyriaFonts.current.alexandria,
                                fontWeight = FontWeight.Light,
                                fontSize = 13.sp,
                                lineHeight = 23.4.sp,
                                modifier = Modifier.testTag("native_pin_status")
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        PinKeypad(
                            hazeState = hazeState,
                            palette = palette,
                            isArabic = isArabic,
                            isNumericBlocked = isNumericInputBlocked,
                            isBiometricBlocked = isAllInputBlocked || (cooldownSeconds > 0 && !isLockOverlay),
                            onKey = ::handleKey
                        )
                    }

                    if (isUnlocking) {
                        PinUnlockFlood(
                            palette = palette,
                            progress = floodProgress.value,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                }
            }
        }
    }
}

@Composable
private fun PinWaterVessel(
    hazeState: dev.chrisbanes.haze.HazeState,
    palette: AyriaPalette,
    fillFraction: Float
) {
    val density = LocalDensity.current.density
    val beforeShape = remember(density) {
        androidx.compose.foundation.shape.GenericShape { size, _ ->
            val leftY = 14f * density
            val rightY = 10f * density
            moveTo(0f, leftY)
            cubicTo(0f, leftY * 0.45f, size.width * 0.16f, 0f, size.width * 0.42f, 0f)
            lineTo(size.width * 0.54f, 0f)
            cubicTo(size.width * 0.82f, 0f, size.width, rightY * 0.45f, size.width, rightY)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    }
    val afterShape = remember(density) {
        androidx.compose.foundation.shape.GenericShape { size, _ ->
            val leftY = 10f * density
            val rightY = 14f * density
            moveTo(0f, leftY)
            cubicTo(0f, leftY * 0.45f, size.width * 0.18f, 0f, size.width * 0.50f, 0f)
            lineTo(size.width * 0.60f, 0f)
            cubicTo(size.width * 0.82f, 0f, size.width, rightY * 0.45f, size.width, rightY)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
    }

    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier
            .size(width = 104.dp, height = 132.dp)
            .testTag("native_pin_water_vessel"),
        palette = palette,
        shape = PinVesselShape,
        blurRadius = 20.dp,
        elevation = 20.dp
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier = Modifier
                    .requiredWidth(187.dp)
                    .fillMaxHeight(fillFraction.coerceIn(0f, 1f))
                    .clip(beforeShape)
                    .background(palette.accentB.copy(alpha = 0.50f))
            )
            Box(
                modifier = Modifier
                    .requiredWidth(187.dp)
                    .fillMaxHeight(fillFraction.coerceIn(0f, 1f))
                    .padding(top = 7.dp)
                    .clip(afterShape)
                    .background(palette.accentA)
            )
        }
    }
}
@Composable
private fun PinKeypad(
    hazeState: dev.chrisbanes.haze.HazeState,
    palette: AyriaPalette,
    isArabic: Boolean,
    isNumericBlocked: Boolean,
    isBiometricBlocked: Boolean,
    onKey: (String) -> Unit
) {
    val keys = listOf(
        "1", "2", "3",
        "4", "5", "6",
        "7", "8", "9",
        "touch", "0", "del"
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(
            modifier = Modifier
                .width(264.dp)
                .testTag("native_pin_keypad"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            keys.chunked(3).forEach { rowKeys ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    rowKeys.forEach { key ->
                        val enabled = when (key) {
                            "touch" -> !isBiometricBlocked
                            else -> !isNumericBlocked
                        }
                        val label = when (key) {
                            "touch" -> if (isArabic) "البصمة" else "Biometric"
                            "del" -> if (isArabic) "حذف" else "Delete"
                            else -> key
                        }
                        PinKeyButton(
                            hazeState = hazeState,
                            key = key,
                            label = label,
                            palette = palette,
                            enabled = enabled,
                            onClick = { onKey(key) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    hazeState: dev.chrisbanes.haze.HazeState,
    key: String,
    label: String,
    palette: AyriaPalette,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    val latestOnClick by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.92f else 1f,
        animationSpec = tween(
            durationMillis = if (pressed) AyriaDurationTokens.pressMillis else AyriaDurationTokens.releaseMillis,
            easing = FastOutSlowInEasing
        ),
        label = "pin_key_press_scale"
    )
    val pressedColor by animateColorAsState(
        targetValue = if (pressed && enabled) palette.accentA else Color.Transparent,
        animationSpec = tween(durationMillis = 90),
        label = "pin_key_press_color"
    )

    GlassSurface(
        hazeState = hazeState,
        modifier = Modifier
            .size(width = 76.dp, height = 68.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(key, enabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!enabled) return@awaitEachGesture
                    pressed = true
                    try {
                        // View.performHapticFeedback honors the user's system haptic setting.
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        val up = waitForUpOrCancellation()
                        if (up != null) latestOnClick()
                    } finally {
                        pressed = false
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
                onClick(label) {
                    if (enabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        latestOnClick()
                        true
                    } else {
                        false
                    }
                }
                if (!enabled) disabled()
            }
            .testTag("native_pin_key_$key"),
        palette = palette,
        shape = PinKeyShape,
        blurRadius = 20.dp,
        elevation = 12.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(pressedColor),
            contentAlignment = Alignment.Center
        ) {
            when (key) {
                "touch" -> Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(25.dp)
                )
                "del" -> Icon(
                    imageVector = Icons.Filled.Backspace,
                    contentDescription = null,
                    tint = palette.ink,
                    modifier = Modifier.size(23.dp)
                )
                else -> Text(
                    text = key,
                    color = palette.ink,
                    fontFamily = LocalAyriaFonts.current.alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 24.sp,
                    lineHeight = 38.sp
                )
            }
        }
    }
}

@Composable
private fun PinUnlockFlood(
    palette: AyriaPalette,
    progress: Float,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .testTag("native_pin_unlock_flood")
            .clearAndSetSemantics { }
    ) {
        val height = maxHeight * 1.35f
        val density = LocalDensity.current
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .requiredWidth(maxWidth * 1.60f)
                .height(height)
                .offset(y = with(density) { (maxHeight.toPx() * progress).toDp() })
                .clip(
                    androidx.compose.foundation.shape.GenericShape { size, _ ->
                        val leftVertical = with(density) { 80.dp.toPx() }
                        val rightVertical = with(density) { 55.dp.toPx() }
                        moveTo(0f, leftVertical)
                        cubicTo(
                            0f, leftVertical * 0.45f,
                            size.width * 0.16f, 0f,
                            size.width * 0.45f, 0f
                        )
                        lineTo(size.width * 0.45f, 0f)
                        cubicTo(
                            size.width * 0.76f, 0f,
                            size.width, rightVertical * 0.42f,
                            size.width, rightVertical
                        )
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                )
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0f to palette.accentB,
                            0.45f to palette.accentA,
                            1f to palette.accentC
                        )
                    )
                )
                .drawWithCache {
                    val highlightHeight = 6.dp.toPx()
                    val topHighlight = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0xEE / 255f),
                            Color.White.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = highlightHeight
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(
                            brush = topHighlight,
                            size = Size(size.width, highlightHeight)
                        )
                    }
                }
        )
    }
}

