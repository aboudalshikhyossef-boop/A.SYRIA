package com.example.ui.v9

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adaptive.LocalAdaptiveConfig
import com.example.ui.brand.AyriaColors
import com.example.ui.screens.V9ThemePrefs
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

val V9RowShape = RoundedCornerShape(30.dp)
val V9NoteShape = RoundedCornerShape(26.dp)
val V9ChipShape = RoundedCornerShape(50)
val V9FieldShape = RoundedCornerShape(24.dp)
val V9BubbleShapeUser = RoundedCornerShape(
    topStart = 24.dp,
    topEnd = 24.dp,
    bottomStart = 24.dp,
    bottomEnd = 8.dp
)
val V9BubbleShapeAssistant = RoundedCornerShape(
    topStart = 24.dp,
    topEnd = 24.dp,
    bottomStart = 8.dp,
    bottomEnd = 24.dp
)

/**
 * Shared native Liquid Glass page scaffold used across every secondary screen and tab.
 * Features synchronized Cobalt/Amber theming, live tap water-ripples, safe-area insets,
 * floating glass toast, back drop button, and optional bottom bar (e.g., chat composer).
 */
@Composable
fun V9PageScaffold(
    title: String,
    subtitle: String,
    isArabic: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "v9_page_screen",
    toastMessage: String? = null,
    onDismissToast: (() -> Unit)? = null,
    showThemeToggle: Boolean = true,
    isAmberOverride: Boolean? = null,
    themeKeyOverride: String? = null,
    onToggleTheme: (() -> Unit)? = null,
    bottomBar: (@Composable BoxScope.() -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(top = 6.dp, bottom = 36.dp),
    content: LazyListScope.() -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val uiConfig = LocalAdaptiveConfig.current
    val themeController = LocalV9ThemeController.current
    var internalThemeKey by remember(context) { mutableStateOf(V9ThemePrefs.getThemeKey(context)) }
    val effectiveThemeKey = when {
        themeKeyOverride != null -> themeKeyOverride
        isAmberOverride != null -> if (isAmberOverride) "amber" else "blue"
        uiConfig.autoVisualTheme -> uiConfig.resolvedVisualTheme()
        else -> uiConfig.visualTheme
    }

    BackHandler(enabled = true) { onBack() }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null && onDismissToast != null) {
            delay(2400)
            onDismissToast()
        }
    }

    val layoutDir = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    ProvideV9Theme(themeKey = effectiveThemeKey) {
        val palette = LocalV9Palette.current
        CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
            V9LiquidGlassBackdrop(
                modifier = modifier
                    .fillMaxSize()
                    .testTag(testTag)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(horizontal = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Header (`.top`)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 580.dp)
                            .padding(top = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        V9BackDropButton(
                            isArabic = isArabic,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onBack()
                            }
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            if (subtitle.isNotBlank()) {
                                Text(
                                    text = subtitle,
                                    color = palette.soft,
                                    fontFamily = V9Fonts.Alexandria,
                                    fontWeight = FontWeight.Light,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            V9GradientText(
                                text = title,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = V9Fonts.ReemKufi,
                                lineHeight = 30.sp,
                                textAlign = TextAlign.Start
                            )
                        }

                        if (showThemeToggle) {
                            V9HueOrbButton(
                                themeKey = effectiveThemeKey,
                                onToggle = {
                                    if (onToggleTheme != null) {
                                        onToggleTheme()
                                    } else {
                                        val nextKey = V9Palette.nextThemeKey(effectiveThemeKey)
                                        internalThemeKey = nextKey
                                        if (themeController != null) {
                                            themeController(nextKey)
                                        } else {
                                            V9ThemePrefs.setThemeKey(context, nextKey)
                                            AyriaColors.selectTheme(nextKey)
                                        }
                                    }
                                },
                                contentDescriptionText = if (isArabic) "تبديل اللون" else "Switch theme",
                                modifier = Modifier.testTag("${testTag}_theme_toggle")
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 580.dp),
                        contentPadding = if (bottomBar != null) {
                            PaddingValues(top = 6.dp, bottom = 16.dp)
                        } else {
                            contentPadding
                        },
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content
                    )

                    if (bottomBar != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 580.dp)
                                .padding(bottom = 12.dp, top = 6.dp),
                            content = bottomBar
                        )
                    }
                }

                // Floating glass toast
                AnimatedVisibility(
                    visible = toastMessage != null,
                    enter = fadeIn(tween(220)) + slideInVertically { -it / 2 },
                    exit = fadeOut(tween(200)) + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 18.dp, start = 20.dp, end = 20.dp)
                ) {
                    toastMessage?.let { msg ->
                        V9GlassSurface(
                            shape = V9PillButtonShape,
                            borderWidth = 1.05.dp,
                            modifier = Modifier.heightIn(min = 38.dp)
                        ) {
                            Text(
                                text = msg,
                                color = palette.ink,
                                fontFamily = V9Fonts.Alexandria,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Droplet-shaped glass back button matching `V9HueOrbButton` and the lock button.
 */
@Composable
fun V9BackDropButton(
    isArabic: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = if (isArabic) "رجوع" else "Back" }
            .testTag("v9_back_button")
            .clickable(role = Role.Button, onClick = onClick),
        shape = V9DropShape,
        borderWidth = 1.1.dp
    ) {
        Canvas(modifier = Modifier.size(22.dp)) {
            val w = size.width
            val h = size.height
            val path = Path().apply {
                if (isArabic) {
                    // RTL back points right
                    moveTo(w * 0.34f, h * 0.18f)
                    lineTo(w * 0.72f, h * 0.50f)
                    lineTo(w * 0.34f, h * 0.82f)
                } else {
                    // LTR back points left
                    moveTo(w * 0.66f, h * 0.18f)
                    lineTo(w * 0.28f, h * 0.50f)
                    lineTo(w * 0.66f, h * 0.82f)
                }
            }
            drawPath(
                path = path,
                color = palette.t1,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/**
 * Shared `.well` recessed glass icon arch with smoothly rotating prismatic rim.
 */
@Composable
fun V9IconWell(
    icon: V9IconType,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    iconSize: Dp = 28.dp,
    isChecked: Boolean = false
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    Box(
        modifier = modifier
            .size(size)
            .clip(V9WellShape)
            .background(
                Brush.linearGradient(
                    0.0f to if (isChecked) palette.b.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f),
                    1.0f to if (isChecked) palette.a.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.03f)
                )
            )
            .background(
                Brush.verticalGradient(
                    0.55f to Color.Transparent,
                    1.0f to palette.b.copy(alpha = if (isChecked) 0.30f else 0.16f)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        V9GlassIcon(
            type = icon,
            size = iconSize,
            strokeWidth = 2.0f
        )
        Canvas(modifier = Modifier.matchParentSize()) {
            drawV9RotatingRim(
                shape = V9WellShape,
                borderWidth = 1.05.dp,
                palette = palette,
                angleDeg = (backdropState?.prismAngle ?: 200f) + if (isChecked) 90f else 0f,
                alphaScale = if (isChecked) 0.90f else 0.72f
            )
        }
    }
}

/**
 * Signature `.row` frosted glass card with animated `V9IconWell`, optional badge,
 * optional checked aura/strikethrough, and optional expandable detail text.
 */
@Composable
fun V9PageRowCard(
    icon: V9IconType,
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    badge: String? = null,
    isChecked: Boolean = false,
    isExpanded: Boolean = false,
    detail: String? = null,
    footnote: String? = null,
    detailActionLabel: String? = null,
    onDetailAction: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    val activeTint = if (isChecked) palette.b.copy(alpha = 0.10f) else null
    val clickableMod = if (onClick != null) {
        Modifier.clickable(
            role = Role.Button,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
        )
    } else {
        Modifier
    }

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .then(clickableMod),
        shape = V9RowShape,
        borderWidth = 1.15.dp,
        bottomGlowColor = if (isChecked) palette.b else null,
        activeTintColor = activeTint,
        contentAlignment = Alignment.CenterStart
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                V9IconWell(icon = icon, isChecked = isChecked)
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = title,
                            color = if (isChecked) palette.t1 else palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            textDecoration = if (isChecked && !isExpanded && subtitle.isNotBlank() && badge != null && badge in setOf("عالي", "متوسط", "منخفض", "High", "Medium", "Low")) {
                                TextDecoration.LineThrough
                            } else {
                                TextDecoration.None
                            },
                            modifier = Modifier.weight(1f),
                            maxLines = if (isExpanded) 4 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!badge.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(V9ChipShape)
                                    .background(
                                        if (isChecked) palette.b.copy(alpha = 0.24f)
                                        else Color.White.copy(alpha = 0.12f)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = badge,
                                    color = if (isChecked) palette.t1 else palette.t2,
                                    fontFamily = V9Fonts.Alexandria,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = subtitle,
                            color = palette.soft,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 11.sp,
                            lineHeight = 17.sp,
                            maxLines = if (isExpanded) 6 else 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (isExpanded && (!detail.isNullOrBlank() || !footnote.isNullOrBlank() || (detailActionLabel != null && onDetailAction != null))) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.12f))
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (!detail.isNullOrBlank()) {
                    Text(
                        text = detail,
                        color = palette.ink,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Light,
                        fontSize = 13.sp,
                        lineHeight = 22.sp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                if (!footnote.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = footnote,
                        color = palette.t2,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                if (!detailActionLabel.isNullOrBlank() && onDetailAction != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    V9ActionPill(
                        label = detailActionLabel,
                        onClick = onDetailAction,
                        isActive = true
                    )
                }
            }
        }
    }
}

/**
 * Signature arch hero card used on About, App Lock, and empty states.
 */
@Composable
fun V9HeroCard(
    icon: V9IconType,
    title: String,
    subtitle: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9ArchShape,
        borderWidth = 1.35.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            V9IconWell(icon = icon, size = 72.dp, iconSize = 36.dp)
            Spacer(modifier = Modifier.height(14.dp))
            V9GradientText(
                text = title,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = V9Fonts.ReemKufi,
                glowColor = palette.b
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = palette.t2,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
            if (description.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = description,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 12.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Animated liquid-wave glass gauge card used on Checklist, Posture, Academy, and Library.
 */
@Composable
fun V9GlassGaugeCard(
    icon: V9IconType,
    percent: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    val animatedPct by animateFloatAsState(
        targetValue = (percent.coerceIn(0, 100)) / 100f,
        animationSpec = tween(700),
        label = "v9_gauge_pct"
    )

    V9GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .height(116.dp),
        shape = V9RowShape,
        borderWidth = 1.2.dp,
        bottomGlowColor = palette.b
    ) {
        // Rising liquid wave background fill
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val phase = (backdropState?.driftPhase ?: 0f) * 2f * PI.toFloat()
            val fillHeight = (h * animatedPct).coerceAtLeast(8.dp.toPx())
            val topY = h - fillHeight
            val wavePath = Path().apply {
                moveTo(0f, topY)
                var x = 0f
                val step = 12f
                while (x <= w + step) {
                    val y = topY + sin((x / w) * 2.4f * PI.toFloat() + phase) * 5.dp.toPx()
                    lineTo(x, y)
                    x += step
                }
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = wavePath,
                brush = Brush.verticalGradient(
                    0.0f to palette.b.copy(alpha = 0.28f),
                    1.0f to palette.a.copy(alpha = 0.16f),
                    startY = topY,
                    endY = h
                )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            V9IconWell(icon = icon, isChecked = percent >= 100)
            Column(modifier = Modifier.weight(1f)) {
                V9GradientText(
                    text = title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.ReemKufi,
                    textAlign = TextAlign.Start
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            V9GradientText(
                text = "${percent.coerceIn(0, 100)}%",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = V9Fonts.Alexandria
            )
        }
    }
}

/**
 * Frosted note/callout glass card.
 */
@Composable
fun V9NoteCard(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    icon: V9IconType? = null
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9NoteShape,
        borderWidth = 1.05.dp,
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                V9IconWell(icon = icon, size = 44.dp, iconSize = 22.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                if (!title.isNullOrBlank()) {
                    Text(
                        text = title,
                        color = palette.t1,
                        fontFamily = V9Fonts.Alexandria,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                }
                Text(
                    text = text,
                    color = palette.soft,
                    fontFamily = V9Fonts.Alexandria,
                    fontWeight = FontWeight.Light,
                    fontSize = 12.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
fun V9SectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    Text(
        text = text,
        color = palette.t2,
        fontFamily = V9Fonts.Alexandria,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
fun V9EmptyState(
    text: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    V9GlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = V9NoteShape,
        borderWidth = 1.05.dp
    ) {
        Text(
            text = text,
            color = palette.soft,
            fontFamily = V9Fonts.Alexandria,
            fontWeight = FontWeight.Light,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp)
        )
    }
}

/**
 * Pill filter chip with 48.dp minimum touch target and rotating glass rim.
 */
@Composable
fun V9FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    V9GlassSurface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        shape = V9ChipShape,
        borderWidth = 1.05.dp,
        activeTintColor = if (selected) palette.b.copy(alpha = 0.20f) else null,
        bottomGlowColor = if (selected) palette.b else palette.a.copy(alpha = 0.4f)
    ) {
        Text(
            text = label,
            color = if (selected) palette.t1 else palette.soft,
            fontFamily = V9Fonts.Alexandria,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
        )
    }
}

/**
 * Compact glass action pill button with 48.dp minimum touch target.
 */
@Composable
fun V9ActionPill(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    enabled: Boolean = true
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    V9GlassSurface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            ),
        shape = V9ChipShape,
        borderWidth = 1.15.dp,
        activeTintColor = if (isActive && enabled) palette.a.copy(alpha = 0.28f) else null,
        bottomGlowColor = if (isActive && enabled) palette.b else null
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> palette.soft.copy(alpha = 0.45f)
                isActive -> palette.t1
                else -> palette.ink
            },
            fontFamily = V9Fonts.Alexandria,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)
        )
    }
}

/**
 * Frosted glass text field with smooth animated border.
 */
@Composable
fun V9GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    isPassword: Boolean = false,
    enabled: Boolean = true,
    maxLength: Int? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    trailing: (@Composable () -> Unit)? = null
) {
    val palette = LocalV9Palette.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = palette.t2,
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        V9GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (singleLine) 52.dp else 108.dp),
            shape = V9FieldShape,
            borderWidth = 1.15.dp,
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = palette.soft.copy(alpha = 0.65f),
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Light,
                            fontSize = 13.sp,
                            maxLines = if (singleLine) 1 else 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = { next ->
                            val clamped = if (maxLength != null) next.take(maxLength) else next
                            onValueChange(clamped)
                        },
                        enabled = enabled,
                        singleLine = singleLine,
                        minLines = minLines,
                        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
                        textStyle = TextStyle(
                            color = palette.ink,
                            fontFamily = V9Fonts.Alexandria,
                            fontWeight = FontWeight.Normal,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        ),
                        cursorBrush = SolidColor(palette.b),
                        keyboardOptions = keyboardOptions,
                        keyboardActions = keyboardActions,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                trailing?.invoke()
            }
        }
    }
}
