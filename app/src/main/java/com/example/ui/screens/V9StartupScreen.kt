package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.ui.v9.V9ArchInnerShape
import com.example.ui.v9.V9ArchShape
import com.example.ui.v9.V9Fonts
import com.example.ui.v9.V9Palette
import com.example.ui.v9.V9GlassButton
import com.example.ui.v9.V9GlassIcon
import com.example.ui.v9.V9GlassSurface
import com.example.ui.v9.V9GradientText
import com.example.ui.v9.V9HueOrbButton
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9LiquidGlassBackdrop
import com.example.ui.v9.V9StepShape

private data class V9IntroSlide(
    val icon: V9IconType,
    val titleAr: String,
    val titleEn: String,
    val bodyAr: String,
    val bodyEn: String
)

private val V9_INTRO_SLIDES = listOf(
    V9IntroSlide(
        icon = V9IconType.SHIELD,
        titleAr = "خصوصيتك أولاً",
        titleEn = "Privacy First",
        bodyAr = "ملفاتك وصورك تبقى مشفّرة ولا يفتحها أحد سواك.",
        bodyEn = "Your files and photos stay encrypted on-device, accessible only to you."
    ),
    V9IntroSlide(
        icon = V9IconType.CHAT,
        titleAr = "مساعد يرافقك",
        titleEn = "A Guiding Assistant",
        bodyAr = "اسأل بالعربية واحصل على إجابة واضحة في أي وقت.",
        bodyEn = "Ask in Arabic or English and get clear guidance anytime."
    ),
    V9IntroSlide(
        icon = V9IconType.BOOK,
        titleAr = "معرفة موثوقة",
        titleEn = "Trusted Knowledge",
        bodyAr = "مقالات ومراجع مختارة بواجهة مريحة للعين.",
        bodyEn = "Curated articles and references in a calm, eye-friendly space."
    )
)

/**
 * Native Kotlin + Jetpack Compose implementation of `#splash` and `#intro`
 * from `a_syria_v9_93e1619c.html`, featuring genuine optical frosted glass blur,
 * animated prismatic conic rims, layered glass icons, and Cobalt/Amber switching.
 */
@Composable
fun V9StartupScreen(
    startOnIntro: Boolean = false,
    isDataLoaded: Boolean = true,
    onboardingCompleted: Boolean = false,
    isArabic: Boolean = true,
    onOnboardingCompleted: () -> Unit = {},
    onEnterDashboard: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiConfig = LocalAdaptiveConfig.current
    val themeController = LocalV9ThemeController.current
    var localThemeKey by remember(context) { mutableStateOf(V9ThemePrefs.getThemeKey(context)) }
    val activeThemeKey = if (themeController != null) {
        if (uiConfig.autoVisualTheme) uiConfig.resolvedVisualTheme() else uiConfig.visualTheme
    } else {
        localThemeKey
    }
    var currentScreen by remember(startOnIntro) {
        mutableStateOf(if (startOnIntro) V9StartupDestination.INTRO else V9StartupDestination.SPLASH)
    }
    var pendingSplashEnter by remember { mutableStateOf(false) }
    var completedOnce by remember { mutableStateOf(false) }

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

    fun finishToDashboard() {
        if (!completedOnce) {
            completedOnce = true
            onEnterDashboard()
        }
    }

    fun handleSplashEnter() {
        when (resolveSplashEntryDestination(isDataLoaded, onboardingCompleted)) {
            null -> pendingSplashEnter = true
            V9StartupDestination.DASHBOARD -> finishToDashboard()
            V9StartupDestination.INTRO -> currentScreen = V9StartupDestination.INTRO
            V9StartupDestination.SPLASH -> Unit
        }
    }

    fun handleOnboardingDone() {
        if (!completedOnce) {
            completedOnce = true
            onOnboardingCompleted()
            onEnterDashboard()
        }
    }

    LaunchedEffect(pendingSplashEnter, isDataLoaded, onboardingCompleted) {
        if (pendingSplashEnter && isDataLoaded) {
            pendingSplashEnter = false
            when (resolveSplashEntryDestination(isDataLoaded, onboardingCompleted)) {
                V9StartupDestination.DASHBOARD -> finishToDashboard()
                V9StartupDestination.INTRO -> currentScreen = V9StartupDestination.INTRO
                else -> Unit
            }
        }
    }

    BackHandler(enabled = currentScreen == V9StartupDestination.INTRO && !startOnIntro) {
        currentScreen = V9StartupDestination.SPLASH
    }

    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    ProvideV9Theme(themeKey = activeThemeKey) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            V9LiquidGlassBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("v9_startup_screen")
            ) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        (fadeIn(tween(380)) + scaleIn(initialScale = 0.96f, animationSpec = tween(380)))
                            .togetherWith(
                                fadeOut(tween(260)) + scaleOut(targetScale = 1.03f, animationSpec = tween(260))
                            )
                    },
                    label = "v9_startup_page",
                    modifier = Modifier.fillMaxSize()
                ) { destination ->
                    when (destination) {
                        V9StartupDestination.SPLASH -> V9SplashContent(
                            isArabic = isArabic,
                            themeKey = activeThemeKey,
                            isPending = pendingSplashEnter,
                            onToggleTheme = ::toggleTheme,
                            onEnterClick = ::handleSplashEnter
                        )
                        V9StartupDestination.INTRO,
                        V9StartupDestination.DASHBOARD -> V9IntroContent(
                            isArabic = isArabic,
                            themeKey = activeThemeKey,
                            onToggleTheme = ::toggleTheme,
                            onSkip = ::handleOnboardingDone,
                            onComplete = ::handleOnboardingDone
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun V9SplashContent(
    isArabic: Boolean,
    themeKey: String,
    isPending: Boolean,
    onToggleTheme: () -> Unit,
    onEnterClick: () -> Unit
) {
    val palette = LocalV9Palette.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Subtle top row for live Cobalt / Amber / Emerald theme switcher
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .heightIn(min = 48.dp)
        ) {
            V9HueOrbButton(
                themeKey = themeKey,
                onToggle = onToggleTheme,
                contentDescriptionText = if (isArabic) "تبديل اللون" else "Switch theme",
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .testTag("v9_splash_theme_toggle")
            )
        }

        Spacer(modifier = Modifier.weight(0.55f))

        // Hero frosted arch (`.hero.glass.arch`)
        V9HeroArch(icon = V9IconType.SHIELD)

        Spacer(modifier = Modifier.height(28.dp))

        // Title `<h1>`: A.SYRIA (always LTR with wide tracking and sapphire/amber bloom)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            V9GradientText(
                text = "A.SYRIA",
                fontSize = 40.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = V9Fonts.ReemKufi,
                letterSpacing = 3.sp,
                glowColor = palette.a
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Subtitle `<h3>`
        V9GradientText(
            text = if (isArabic) "السيادة الرقمية" else "Digital Sovereignty",
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = V9Fonts.ReemKufi,
            lineHeight = 32.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Description `<p>`
        Text(
            text = if (isArabic) {
                "مساحتك الآمنة للحماية والذكاء والمعرفة"
            } else {
                "Your secure space for protection, intelligence, and knowledge"
            },
            color = palette.soft,
            fontFamily = V9Fonts.Alexandria,
            fontWeight = FontWeight.Light,
            fontSize = 13.sp,
            lineHeight = 23.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp)
        )

        Spacer(modifier = Modifier.weight(1f))

        // Primary CTA button (`.go.glass`)
        V9GlassButton(
            text = when {
                isPending -> if (isArabic) "جارٍ التجهيز..." else "Preparing..."
                isArabic -> "ادخل إلى التطبيق"
                else -> "Enter App"
            },
            enabled = !isPending,
            onClick = onEnterClick,
            modifier = Modifier
                .widthIn(max = 460.dp)
                .testTag("v9_splash_enter_button")
        )

        Spacer(modifier = Modifier.height(6.dp))
    }
}

@Composable
private fun V9IntroContent(
    isArabic: Boolean,
    themeKey: String,
    onToggleTheme: () -> Unit,
    onSkip: () -> Unit,
    onComplete: () -> Unit
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    var stepIndex by remember { mutableIntStateOf(0) }
    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    val slide = V9_INTRO_SLIDES[stepIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 18.dp)
            .pointerInput(isArabic) {
                detectHorizontalDragGestures(
                    onDragStart = { dragAccumulated = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount },
                    onDragEnd = {
                        val threshold = 70f
                        // In RTL, dragging right advances; in LTR, dragging left advances.
                        val advance = if (isArabic) dragAccumulated > threshold else dragAccumulated < -threshold
                        val retreat = if (isArabic) dragAccumulated < -threshold else dragAccumulated > threshold
                        if (advance && stepIndex < V9_INTRO_SLIDES.lastIndex) {
                            stepIndex += 1
                        } else if (retreat && stepIndex > 0) {
                            stepIndex -= 1
                        }
                        dragAccumulated = 0f
                    }
                )
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top bar: Theme orb on start, Skip button on end (`.s button align-self: flex-end`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            V9HueOrbButton(
                themeKey = themeKey,
                onToggle = onToggleTheme,
                contentDescriptionText = if (isArabic) "تبديل اللون" else "Switch theme",
                modifier = Modifier.testTag("v9_intro_theme_toggle")
            )

            val skipInteraction = remember { MutableInteractionSource() }
            val skipPressed by skipInteraction.collectIsPressedAsState()
            val skipScale by animateFloatAsState(
                targetValue = if (skipPressed) 0.95f else 1f,
                animationSpec = spring(stiffness = 520f, dampingRatio = 0.72f),
                label = "v9_intro_skip_scale"
            )
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .graphicsLayer(scaleX = skipScale, scaleY = skipScale)
                    .clip(V9StepShape)
                    .clickable(
                        interactionSource = skipInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSkip()
                        }
                    )
                    .background(if (skipPressed) palette.b.copy(alpha = 0.14f) else Color.Transparent)
                    .padding(horizontal = 12.dp)
                    .testTag("v9_intro_skip_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isArabic) "تخطي" else "Skip",
                    color = palette.ink,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.55f))

        // Animated Hero Arch icon swap
        AnimatedContent(
            targetState = stepIndex,
            transitionSpec = {
                val forward = targetState > initialState
                val sign = if (forward) (if (isArabic) -1 else 1) else (if (isArabic) 1 else -1)
                (slideInHorizontally(tween(340)) { sign * it / 5 } + fadeIn(tween(300)))
                    .togetherWith(slideOutHorizontally(tween(260)) { -sign * it / 5 } + fadeOut(tween(220)))
            },
            label = "v9_intro_hero"
        ) { idx ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                V9HeroArch(icon = V9_INTRO_SLIDES[idx].icon)

                Spacer(modifier = Modifier.height(28.dp))

                V9GradientText(
                    text = if (isArabic) V9_INTRO_SLIDES[idx].titleAr else V9_INTRO_SLIDES[idx].titleEn,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.ReemKufi,
                    lineHeight = 36.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (isArabic) V9_INTRO_SLIDES[idx].bodyAr else V9_INTRO_SLIDES[idx].bodyEn,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 13.sp,
                    lineHeight = 24.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 280.dp)
                )
            }
        }

        // Droplet step indicators (`.steps i` / `i.on`)
        Row(
            modifier = Modifier.padding(vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V9_INTRO_SLIDES.indices.forEach { idx ->
                val isActive = idx == stepIndex
                val pillWidth by animateDpAsState(
                    targetValue = if (isActive) 26.dp else 8.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "v9_step_width_$idx"
                )
                Box(
                    modifier = Modifier
                        .size(width = pillWidth, height = 8.dp)
                        .clip(V9StepShape)
                        .background(if (isActive) palette.b else Color.White.copy(alpha = 0.27f))
                        .semantics {
                            contentDescription = if (isArabic) "الخطوة ${idx + 1}" else "Step ${idx + 1}"
                        }
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        val isLast = stepIndex == V9_INTRO_SLIDES.lastIndex
        V9GlassButton(
            text = when {
                isLast && isArabic -> "ابدأ الآن"
                isLast -> "Get Started"
                isArabic -> "التالي"
                else -> "Next"
            },
            onClick = {
                if (isLast) {
                    onComplete()
                } else {
                    stepIndex += 1
                }
            },
            modifier = Modifier
                .widthIn(max = 460.dp)
                .testTag("v9_intro_next_button")
        )

        Spacer(modifier = Modifier.height(6.dp))
    }
}

/**
 * Exact `.hero.glass.arch` container (210x270dp):
 * - Real optical frosted blur over the background liquid blobs
 * - Rotating conic prismatic border (1.45.dp, 24s serene infinite cycle)
 * - Inner arch bezel (`inset = 13.dp`, `1.dp` border `t2@38%`, soft aqua glow)
 * - Centered 120.dp layered glass icon with luminous halo
 */
@Composable
private fun V9HeroArch(
    icon: V9IconType,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    Box(
        modifier = modifier
            .size(width = 210.dp, height = 270.dp)
            .shadow(
                elevation = 18.dp,
                shape = V9ArchShape,
                ambientColor = Color.Black.copy(alpha = 0.55f),
                spotColor = palette.b.copy(alpha = 0.24f)
            )
    ) {
        V9GlassSurface(
            modifier = Modifier.fillMaxSize(),
            shape = V9ArchShape,
            borderWidth = 1.45.dp,
            animateBorder = true,
            backdropBlurRadius = 24.dp
        ) {
            // Inner frosted arch bezel (`.hero::after`)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(13.dp)
                    .border(
                        width = 1.dp,
                        color = palette.t2.copy(alpha = 0.38f),
                        shape = V9ArchInnerShape
                    )
                    .background(
                        color = palette.b.copy(alpha = 0.035f),
                        shape = V9ArchInnerShape
                    )
            )

            V9GlassIcon(
                type = icon,
                size = 120.dp,
                strokeWidth = 1.45f,
                hasHeroGlow = true
            )
        }
    }
}
