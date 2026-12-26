package com.example.ui.design

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import com.example.ui.design.system.AyriaElevationTokens
import com.example.ui.design.system.AyriaGlassTokens
import com.example.ui.design.system.AyriaPalette
import com.example.ui.design.system.AyriaRadiusTokens
import com.example.ui.design.system.AyriaSpacingTokens
import com.example.ui.design.system.LocalAyriaHazeState
import com.example.ui.design.system.LocalAyriaPalette

/**
 * Native backdrop-blurred glass. The HazeState must be sourced by an ancestor
 * AyriaLiquidBackground (or an equivalent sibling hazeSource).
 *
 * This overload is intentionally separate from the legacy GlassSurface API:
 * existing screens continue to use their previous appearance until migrated.
 */
@Composable
fun GlassSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.card,
    palette: AyriaPalette = LocalAyriaPalette.current,
    blurRadius: Dp = AyriaGlassTokens.blurRadius,
    elevation: Dp = AyriaElevationTokens.glass,
    content: @Composable BoxScope.() -> Unit
) {
    val hazeStyle = remember(palette, blurRadius) {
        HazeStyle(
            backgroundColor = Color.Transparent,
            tints = listOf(HazeTint(Color.White.copy(alpha = 0.025f))),
            blurRadius = blurRadius,
            noiseFactor = 0f,
            fallbackTint = HazeTint(Color.White.copy(alpha = 0.15f))
        )
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = AyriaGlassTokens.dropShadowAlpha),
                spotColor = Color.Black.copy(alpha = AyriaGlassTokens.dropShadowAlpha)
            )
            .clip(shape)
            // Haze samples the actual background graphics layer; Modifier.blur is not used.
            .hazeEffect(state = hazeState, style = hazeStyle)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = AyriaGlassTokens.gradientTopAlpha),
                        Color.White.copy(alpha = AyriaGlassTokens.gradientMiddleAlpha),
                        Color.White.copy(alpha = AyriaGlassTokens.gradientBottomAlpha)
                    ),
                    start = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f),
                    end = androidx.compose.ui.geometry.Offset(0f, Float.POSITIVE_INFINITY)
                )
            )
            .drawWithCache {
                val onePx = 1.dp.toPx()
                val topHighlight = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = AyriaGlassTokens.topHighlightAlpha),
                        Color.White.copy(alpha = 0.035f),
                        Color.Transparent
                    ),
                    start = androidx.compose.ui.geometry.Offset(0f, 0f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.62f)
                )
                val lowerHighlight = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = AyriaGlassTokens.bottomHighlightAlpha)
                    ),
                    start = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.40f),
                    end = androidx.compose.ui.geometry.Offset(0f, size.height)
                )
                val bottomGlow = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to palette.accentB.copy(alpha = AyriaGlassTokens.innerGlowAlpha)
                    ),
                    startY = size.height * 0.48f,
                    endY = size.height
                )
                onDrawWithContent {
                    drawContent()
                    // Two inset highlights and the CSS inner bottom glow.
                    drawRoundRect(
                        brush = topHighlight,
                        topLeft = androidx.compose.ui.geometry.Offset(onePx, onePx),
                        size = androidx.compose.ui.geometry.Size(
                            (size.width - onePx * 2).coerceAtLeast(0f),
                            (size.height - onePx * 2).coerceAtLeast(0f)
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()),
                        style = Stroke(width = onePx)
                    )
                    drawRoundRect(
                        brush = lowerHighlight,
                        topLeft = androidx.compose.ui.geometry.Offset(onePx, onePx),
                        size = androidx.compose.ui.geometry.Size(
                            (size.width - onePx * 2).coerceAtLeast(0f),
                            (size.height - onePx * 2).coerceAtLeast(0f)
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()),
                        style = Stroke(width = onePx)
                    )
                    drawRect(brush = bottomGlow)
                }
            }
    ) {
        content()
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    palette: AyriaPalette = LocalAyriaPalette.current,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.card,
    blurRadius: Dp = AyriaGlassTokens.blurRadius,
    elevation: Dp = AyriaElevationTokens.glass,
    content: @Composable BoxScope.() -> Unit
) {
    val hazeState = LocalAyriaHazeState.current
        ?: error("GlassSurface needs an AyriaLiquidBackground haze source.")
    GlassSurface(
        hazeState = hazeState,
        modifier = modifier,
        shape = shape,
        palette = palette,
        blurRadius = blurRadius,
        elevation = elevation,
        content = content
    )
}

@Composable
fun GlassCard(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    palette: AyriaPalette = LocalAyriaPalette.current,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.card,
    contentPadding: Dp = AyriaSpacingTokens.lg,
    content: @Composable ColumnScope.() -> Unit
) {
    GlassSurface(
        hazeState = hazeState,
        modifier = modifier,
        shape = shape,
        palette = palette
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    palette: AyriaPalette = LocalAyriaPalette.current,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.card,
    contentPadding: Dp = AyriaSpacingTokens.lg,
    content: @Composable ColumnScope.() -> Unit
) {
    val hazeState = LocalAyriaHazeState.current
        ?: error("GlassCard needs an AyriaLiquidBackground haze source.")
    GlassCard(
        hazeState = hazeState,
        modifier = modifier,
        palette = palette,
        shape = shape,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun GlassButton(
    hazeState: HazeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    palette: AyriaPalette = LocalAyriaPalette.current,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.pill,
    hapticFeedbackEnabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    GlassSurface(
        hazeState = hazeState,
        modifier = modifier.ayriaPressable(
            onClick = onClick,
            enabled = enabled,
            role = Role.Button,
            hapticFeedbackEnabled = hapticFeedbackEnabled
        ),
        shape = shape,
        palette = palette,
        elevation = AyriaElevationTokens.glassSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AyriaSpacingTokens.lg, vertical = AyriaSpacingTokens.md),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    palette: AyriaPalette = LocalAyriaPalette.current,
    shape: androidx.compose.ui.graphics.Shape = AyriaRadiusTokens.pill,
    hapticFeedbackEnabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    val hazeState = LocalAyriaHazeState.current
        ?: error("GlassButton needs an AyriaLiquidBackground haze source.")
    GlassButton(
        hazeState = hazeState,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        palette = palette,
        shape = shape,
        hapticFeedbackEnabled = hapticFeedbackEnabled,
        content = content
    )
}

/**
 * Touch-down press feedback and accessible click semantics in one modifier.
 * Animation frames update only the graphics layer; the content is not recomposed.
 */
@Composable
fun Modifier.ayriaPressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    hapticFeedbackEnabled: Boolean = true,
    pressedScale: Float = 0.96f
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && isPressed) pressedScale else 1f,
        animationSpec = tween(
            durationMillis = if (isPressed) AyriaDurationTokens.pressMillis else AyriaDurationTokens.releaseMillis,
            easing = FastOutSlowInEasing
        ),
        label = "ayria_press_scale"
    )
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(interactionSource, hapticFeedbackEnabled) {
        if (hapticFeedbackEnabled) {
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Press) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
        }
    }

    return this
        .then(
            Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    enabled = enabled,
                    role = role,
                    onClickLabel = onClickLabel,
                    onClick = onClick
                )
        )
}
