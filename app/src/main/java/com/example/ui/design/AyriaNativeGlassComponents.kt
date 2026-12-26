package com.example.ui.design

import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asComposeRenderEffect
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
import com.example.ui.design.system.AyriaDurationTokens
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

    val pointerPosition = remember { mutableStateOf<Offset?>(null) }
    val saturationEffect = remember {
        AndroidRenderEffect.createColorFilterEffect(
            ColorMatrixColorFilter(
                AndroidColorMatrix().apply {
                    setSaturation(AyriaGlassTokens.saturationTarget)
                }
            )
        ).asComposeRenderEffect()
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
            .pointerInput(pointerPosition) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pointerPosition.value = down.position
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val active = event.changes.firstOrNull { it.pressed }
                            if (active == null) break
                            pointerPosition.value = active.position
                        }
                    } finally {
                        pointerPosition.value = null
                    }
                }
            }
    ) {
        // Blur one shared background source. Saturation is applied to this blurred
        // layer only, not to sharp text or controls drawn above it.
        Box(
            modifier = Modifier
                .matchParentSize()
                .hazeEffect(state = hazeState, style = hazeStyle)
                .graphicsLayer {
                    renderEffect = saturationEffect
                }
        )

        // CSS linear-gradient(165deg, #ffffff24, #ffffff08 45%, #ffffff14).
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val glassFill = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to Color.White.copy(alpha = AyriaGlassTokens.gradientTopAlpha),
                            0.45f to Color.White.copy(alpha = AyriaGlassTokens.gradientMiddleAlpha),
                            1f to Color.White.copy(alpha = AyriaGlassTokens.gradientBottomAlpha)
                        ),
                        start = Offset(size.width * 0.94f, size.height * 0.02f),
                        end = Offset(size.width * 0.06f, size.height * 0.98f)
                    )
                    val pointerRadius = 150.dp.toPx()
                    onDrawBehind {
                        drawRect(brush = glassFill)
                        // CSS inset bottom glow is part of the glass background,
                        // so it stays beneath sharp foreground content.
                        // Read pointer state in the draw phase so the CSS reflection
                        // does not rebuild the cached gradients or recompose content.
                        pointerPosition.value?.let { pointer ->
                            drawRect(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0f to Color.White.copy(alpha = 0x38 / 255f),
                                        0.70f to Color.Transparent,
                                        1f to Color.Transparent
                                    ),
                                    center = pointer,
                                    radius = pointerRadius
                                )
                            )
                        }
                    }
                }
        )

        content()

        // CSS inset highlights and inner bottom glow, drawn once above content.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val onePx = 1.dp.toPx()
                    val surfaceSize = androidx.compose.ui.geometry.Size(
                        (size.width - onePx * 2).coerceAtLeast(0f),
                        (size.height - onePx * 2).coerceAtLeast(0f)
                    )
                    val surfaceTopLeft = androidx.compose.ui.geometry.Offset(onePx, onePx)
                    val corner = androidx.compose.ui.geometry.CornerRadius(24.dp.toPx())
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
                    onDrawBehind {
                        drawRoundRect(
                            brush = topHighlight,
                            topLeft = surfaceTopLeft,
                            size = surfaceSize,
                            cornerRadius = corner,
                            style = Stroke(width = onePx)
                        )
                        drawRoundRect(
                            brush = lowerHighlight,
                            topLeft = surfaceTopLeft,
                            size = surfaceSize,
                            cornerRadius = corner,
                            style = Stroke(width = onePx)
                        )
                        drawRect(brush = bottomGlow)
                    }
                }
        )
    }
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
