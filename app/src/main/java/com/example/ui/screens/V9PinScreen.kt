package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adaptive.LocalAdaptiveConfig
import com.example.ui.brand.AyriaColors
import com.example.ui.v9.LocalV9Palette
import com.example.ui.v9.LocalV9ThemeController
import com.example.ui.v9.ProvideV9Theme
import com.example.ui.v9.V9BackDropButton
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GradientText
import com.example.ui.v9.V9HangingLanternRow
import com.example.ui.v9.V9HueOrbButton
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9KeypadShape
import com.example.ui.v9.V9LiquidGlassBackdrop
import com.example.ui.v9.V9Palette
import com.example.ui.v9.V9UnlockFloodOverlay
import kotlinx.coroutines.delay
import java.security.MessageDigest

private const val V9_PIN_LENGTH = 6

/**
 * Native Jetpack Compose App Lock screen matching `#pin` in `a_syria_v9_93e1619c.html`:
 * 6 interactive Damascus hanging glass lanterns (each digit lights a lantern with
 * flickering flame and spring-pendulum physics), optical frosted glass keypad,
 * lockout cooldown, biometric recovery, and rising liquid water-flood unlock wave.
 */
@Composable
fun V9PinLockScreen(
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
    // Cannot bypass the app lock screen using the system Back button.
    BackHandler(enabled = true) {}

    val initialMode = if (recoveryMode) V9PinMode.RECOVERY_CREATE else V9PinMode.LOCK
    V9PinScreenContent(
        modeKey = recoveryMode,
        initialMode = initialMode,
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
        onCancel = null,
        onSuccessBeforeFlood = onUnlockAnimationStarted,
        onSuccessAfterFlood = onUnlockAnimationComplete
    )
}

/**
 * Native Jetpack Compose PIN entry screen used inside `AppPinSettingsScreen`
 * (`verify_change`, `verify_disable`, `create`, `confirm`).
 */
@Composable
fun V9PinEntryScreen(
    initialMode: V9PinMode,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: ((Boolean) -> Unit) -> Unit,
    onCancel: () -> Unit,
    onCompleted: () -> Unit
) {
    BackHandler(enabled = true) { onCancel() }

    V9PinScreenContent(
        modeKey = initialMode,
        initialMode = initialMode,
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
        onCancel = onCancel,
        onSuccessBeforeFlood = {},
        onSuccessAfterFlood = onCompleted
    )
}

@Composable
private fun V9PinScreenContent(
    modeKey: Any,
    initialMode: V9PinMode,
    isArabic: Boolean,
    failedAttempts: Int,
    lockoutUntilMillis: Long,
    isLockOverlay: Boolean,
    onVerifyCurrent: (String, (Boolean) -> Unit) -> Unit,
    onSaveNewPin: (String, (Boolean) -> Unit) -> Unit,
    onDisablePin: (((Boolean) -> Unit) -> Unit)? = null,
    onBiometricTap: () -> String?,
    onCancel: (() -> Unit)?,
    onSuccessBeforeFlood: () -> Unit,
    onSuccessAfterFlood: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiConfig = LocalAdaptiveConfig.current
    val themeController = LocalV9ThemeController.current
    var localThemeKey by remember(context) { mutableStateOf(V9ThemePrefs.getThemeKey(context)) }
    val activeThemeKey = if (themeController != null) {
        if (uiConfig.autoVisualTheme) uiConfig.resolvedVisualTheme() else uiConfig.visualTheme
    } else {
        localThemeKey
    }

    val pinBuffer = remember { CharArray(V9_PIN_LENGTH) }
    val firstEntryBuffer = remember { CharArray(V9_PIN_LENGTH) }
    var digitCount by remember { mutableIntStateOf(0) }
    var currentMode by remember(modeKey) { mutableStateOf(initialMode) }
    var transientMessage by remember(modeKey) { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var unlockAnimating by remember { mutableStateOf(false) }
    var waveCoveredMidpoint by remember { mutableStateOf(false) }
    var completionDelivered by remember { mutableStateOf(false) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun clearEntryBuffer() {
        pinBuffer.fill('\u0000')
        digitCount = 0
    }

    fun clearFirstEntryBuffer() {
        firstEntryBuffer.fill('\u0000')
    }

    fun toggleTheme() {
        val nextKey = V9Palette.nextThemeKey(activeThemeKey)
        localThemeKey = nextKey
        if (themeController != null) {
            themeController(nextKey)
        } else {
            V9ThemePrefs.setThemeKey(context, nextKey)
            AyriaColors.selectTheme(nextKey)
        }
    }

    LaunchedEffect(modeKey) {
        clearEntryBuffer()
        clearFirstEntryBuffer()
        isBusy = false
        transientMessage = null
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
            clearEntryBuffer()
            clearFirstEntryBuffer()
        }
    }

    val cooldownSeconds = if (currentMode == V9PinMode.LOCK) {
        computeCooldownSeconds(lockoutUntilMillis, nowMillis)
    } else {
        0
    }

    val latestBeforeFlood by rememberUpdatedState(onSuccessBeforeFlood)
    val latestAfterFlood by rememberUpdatedState(onSuccessAfterFlood)

    fun deliverCompletionOnce() {
        if (!completionDelivered) {
            completionDelivered = true
            clearEntryBuffer()
            clearFirstEntryBuffer()
            latestAfterFlood()
        }
    }

    fun triggerFloodUnlock() {
        if (unlockAnimating) return
        unlockAnimating = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        latestBeforeFlood()
    }

    fun handleSixDigits() {
        val candidate = String(pinBuffer, 0, V9_PIN_LENGTH)
        clearEntryBuffer()
        when (val mode = currentMode) {
            V9PinMode.LOCK -> {
                isBusy = true
                transientMessage = null
                onVerifyCurrent(candidate) { valid ->
                    isBusy = false
                    if (valid) {
                        transientMessage = null
                        digitCount = V9_PIN_LENGTH // Keep all 6 lanterns glowing during wave!
                        triggerFloodUnlock()
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        transientMessage = if (isArabic) "رمز غير صحيح." else "Incorrect app PIN."
                    }
                }
            }
            V9PinMode.VERIFY_CURRENT_CHANGE -> {
                isBusy = true
                transientMessage = null
                onVerifyCurrent(candidate) { valid ->
                    isBusy = false
                    if (valid) {
                        clearFirstEntryBuffer()
                        transientMessage = null
                        currentMode = V9PinMode.SETUP_CREATE
                    } else {
                        transientMessage = if (isArabic) {
                            "الرمز غير صحيح أو مهلة الانتظار فعّالة."
                        } else {
                            "Incorrect PIN or cooldown is active."
                        }
                    }
                }
            }
            V9PinMode.VERIFY_CURRENT_DISABLE -> {
                isBusy = true
                transientMessage = null
                onVerifyCurrent(candidate) { valid ->
                    if (!valid) {
                        isBusy = false
                        transientMessage = if (isArabic) {
                            "الرمز غير صحيح أو مهلة الانتظار فعّالة."
                        } else {
                            "Incorrect PIN or cooldown is active."
                        }
                        return@onVerifyCurrent
                    }
                    if (onDisablePin != null) {
                        onDisablePin { disabled ->
                            isBusy = false
                            if (disabled) {
                                deliverCompletionOnce()
                            } else {
                                transientMessage = if (isArabic) {
                                    "تعذّر إيقاف القفل. حاول مجدداً."
                                } else {
                                    "Could not disable app lock. Retry."
                                }
                            }
                        }
                    } else {
                        isBusy = false
                        deliverCompletionOnce()
                    }
                }
            }
            V9PinMode.RECOVERY_CREATE,
            V9PinMode.SETUP_CREATE -> {
                candidate.toCharArray().copyInto(firstEntryBuffer)
                transientMessage = null
                currentMode = if (mode == V9PinMode.RECOVERY_CREATE) {
                    V9PinMode.RECOVERY_CONFIRM
                } else {
                    V9PinMode.SETUP_CONFIRM
                }
            }
            V9PinMode.RECOVERY_CONFIRM,
            V9PinMode.SETUP_CONFIRM -> {
                val firstBytes = String(firstEntryBuffer, 0, V9_PIN_LENGTH).toByteArray(Charsets.UTF_8)
                val secondBytes = candidate.toByteArray(Charsets.UTF_8)
                val matches = try {
                    MessageDigest.isEqual(firstBytes, secondBytes)
                } finally {
                    firstBytes.fill(0)
                    secondBytes.fill(0)
                }
                clearFirstEntryBuffer()
                if (!matches) {
                    transientMessage = if (isArabic) {
                        "الرمزان غير متطابقين. ابدأ من جديد."
                    } else {
                        "PINs do not match. Start again."
                    }
                    currentMode = if (mode == V9PinMode.RECOVERY_CONFIRM) {
                        V9PinMode.RECOVERY_CREATE
                    } else {
                        V9PinMode.SETUP_CREATE
                    }
                } else {
                    isBusy = true
                    transientMessage = null
                    onSaveNewPin(candidate) { saved ->
                        isBusy = false
                        if (saved) {
                            transientMessage = null
                            digitCount = V9_PIN_LENGTH
                            triggerFloodUnlock()
                        } else {
                            transientMessage = if (isArabic) {
                                "تعذّر حفظ الرمز بأمان. حاول مجدداً."
                            } else {
                                "Could not save PIN securely. Retry."
                            }
                            currentMode = if (mode == V9PinMode.RECOVERY_CONFIRM) {
                                V9PinMode.RECOVERY_CREATE
                            } else {
                                V9PinMode.SETUP_CREATE
                            }
                        }
                    }
                }
            }
        }
    }

    fun handleKeyPress(key: String) {
        if (isBusy || unlockAnimating) return
        val sanitized = sanitizePinKey(key) ?: return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (sanitized) {
            "touch" -> {
                clearEntryBuffer()
                transientMessage = onBiometricTap()
            }
            "del" -> {
                if (currentMode == V9PinMode.LOCK && cooldownSeconds > 0) return
                if (digitCount > 0) {
                    digitCount -= 1
                    pinBuffer[digitCount] = '\u0000'
                }
                transientMessage = null
            }
            else -> {
                if (currentMode == V9PinMode.LOCK && cooldownSeconds > 0) return
                if (digitCount < V9_PIN_LENGTH) {
                    transientMessage = null
                    pinBuffer[digitCount] = sanitized[0]
                    digitCount += 1
                    if (digitCount == V9_PIN_LENGTH) {
                        handleSixDigits()
                    }
                }
            }
        }
    }

    val title = buildPinTitle(currentMode, isArabic)
    val subtitle = if (
        currentMode == V9PinMode.LOCK &&
        digitCount == 0 &&
        failedAttempts == 0 &&
        cooldownSeconds == 0 &&
        transientMessage.isNullOrBlank() &&
        !isBusy
    ) {
        if (isArabic) "كل رقم يضيء قنديلاً" else "Each digit lights a lantern"
    } else {
        buildPinSubtitle(
            mode = currentMode,
            isArabic = isArabic,
            digitCount = digitCount,
            failedAttempts = failedAttempts,
            cooldownSeconds = cooldownSeconds,
            transientMessage = transientMessage,
            isBusy = isBusy
        )
    }

    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    ProvideV9Theme(themeKey = activeThemeKey) {
        val palette = LocalV9Palette.current
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(if (isLockOverlay) "v9_pin_lock_screen" else "v9_pin_entry_screen")
            ) {
                if (!waveCoveredMidpoint) {
                    V9LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
                // Hanging Damascus lanterns anchored right from the top ceiling
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        V9HangingLanternRow(
                            litCount = if (unlockAnimating) V9_PIN_LENGTH else digitCount,
                            lanternWidth = 50.dp,
                            modifier = Modifier.padding(top = 2.dp)
                        )

                        // Optional top utility actions (theme toggle + back button for settings entry)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onCancel != null) {
                                V9BackDropButton(
                                    isArabic = isArabic,
                                    onClick = onCancel
                                )
                            } else {
                                Spacer(modifier = Modifier.size(48.dp))
                            }

                            V9HueOrbButton(
                                themeKey = activeThemeKey,
                                onToggle = ::toggleTheme,
                                contentDescriptionText = if (isArabic) "تبديل اللون" else "Switch theme",
                                modifier = Modifier.testTag("v9_pin_theme_toggle")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Title (`<h2>`)
                    V9GradientText(
                        text = title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = V9Fonts.ReemKufi,
                        lineHeight = 36.sp,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Status / lantern count (`<p id="count">`)
                    Text(
                        text = subtitle,
                        color = if (!transientMessage.isNullOrBlank()) palette.b else palette.soft,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .padding(horizontal = 28.dp)
                            .widthIn(max = 320.dp)
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    // Numeric keypad (strictly LTR 3x4 grid matching `.pad`)
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        val rows = remember {
                            listOf(
                                listOf("1", "2", "3"),
                                listOf("4", "5", "6"),
                                listOf("7", "8", "9"),
                                listOf("touch", "0", "del")
                            )
                        }
                        Column(
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 18.dp)
                                .widthIn(max = 292.dp),
                            verticalArrangement = Arrangement.spacedBy(11.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            rows.forEach { rowKeys ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                                ) {
                                    rowKeys.forEach { key ->
                                        V9KeypadKey(
                                            key = key,
                                            isArabic = isArabic,
                                            enabled = !isBusy && !unlockAnimating &&
                                                !(key != "touch" && currentMode == V9PinMode.LOCK && cooldownSeconds > 0),
                                            onPress = { handleKeyPress(key) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }
                }
                }

                // Liquid water flood wave sweeping up when PIN unlocks / saves
                V9UnlockFloodOverlay(
                    trigger = unlockAnimating,
                    onMidpoint = {
                        // Wave covers 100% of screen: drop the lock backdrop so the
                        // receding wave reveals the dashboard cleanly underneath.
                        waveCoveredMidpoint = true
                    },
                    onComplete = {
                        deliverCompletionOnce()
                    }
                )
            }
        }
    }
}

@Composable
private fun V9KeypadKey(
    key: String,
    isArabic: Boolean,
    enabled: Boolean,
    onPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 560f),
        label = "v9_key_scale_$key"
    )
    val pressTint by animateColorAsState(
        targetValue = if (isPressed && enabled) palette.a.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(100),
        label = "v9_key_tint_$key"
    )

    val label = when (key) {
        "del" -> if (isArabic) "حذف" else "Delete"
        "touch" -> if (isArabic) "البصمة" else "Biometric"
        else -> key
    }

    V9GlassSurface(
        modifier = modifier
            .height(68.dp)
            .scale(scale)
            .clip(V9KeypadShape)
            .testTag("v9_pin_key_$key")
            .semantics { contentDescription = label }
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onPress
            ),
        shape = V9KeypadShape,
        borderWidth = 1.15.dp,
        activeTintColor = pressTint,
        backdropBlurRadius = 22.dp
    ) {
        when (key) {
            "touch" -> V9GlassIcon(type = V9IconType.TOUCH, size = 32.dp, strokeWidth = 2.0f)
            "del" -> V9GlassIcon(type = V9IconType.DELETE, size = 30.dp, strokeWidth = 2.0f)
            else -> Text(
                text = key,
                color = if (enabled) palette.ink else palette.soft.copy(alpha = 0.4f),
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Normal,
                fontSize = 24.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}
