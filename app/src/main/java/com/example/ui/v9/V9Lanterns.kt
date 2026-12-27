package com.example.ui.v9

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

/**
 * Exact Damascus hanging lantern arch from `a_syria_v9_93e1619c.html`:
 * `$('lamps').innerHTML = [0, 20, 34, 34, 20, 0].map(e => lamp(e)).join('')`
 *
 * Each lantern acts as an interactive spring pendulum that swings when lit,
 * tapped, or brushed horizontally.
 */
@Composable
fun V9HangingLanternRow(
    litCount: Int,
    modifier: Modifier = Modifier,
    lanternWidth: Dp = 50.dp
) {
    val dropOffsets = remember { listOf(0f, 20f, 34f, 34f, 20f, 0f) }

    // Always LTR so lamps light smoothly left-to-right matching the v9 reference.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Top
        ) {
            dropOffsets.forEachIndexed { index, extraDrop ->
                V9HangingLantern(
                    isLit = index < litCount,
                    extraDrop = extraDrop,
                    width = lanternWidth
                )
            }
        }
    }
}

@Composable
fun V9HangingLantern(
    isLit: Boolean,
    extraDrop: Float,
    modifier: Modifier = Modifier,
    width: Dp = 50.dp,
    onTap: (() -> Unit)? = null
) {
    val palette = LocalV9Palette.current
    val viewBoxHeight = 114f + extraDrop
    val aspectHeight = width * (viewBoxHeight / 60f)

    // Spring-pendulum physics matching v9 JS loop:
    // v = (v - a * 0.012) * 0.975; a = clamp(-22, 22, a + v)
    var angleDeg by remember { mutableFloatStateOf(0f) }
    var velocity by remember { mutableFloatStateOf(0f) }
    var prevLit by remember { mutableStateOf(isLit) }

    LaunchedEffect(isLit) {
        if (isLit && !prevLit) {
            velocity += 2.2f
        }
        prevLit = isLit
    }

    LaunchedEffect(Unit) {
        while (true) {
            withFrameNanos {
                val vNext = (velocity - angleDeg * 0.012f) * 0.975f
                velocity = vNext
                angleDeg = (angleDeg + vNext).coerceIn(-22f, 22f)
            }
        }
    }

    val glowAlpha by animateFloatAsState(
        targetValue = if (isLit) 1f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "v9_lamp_glow"
    )

    val flickerTransition = rememberInfiniteTransition(label = "v9_flame_flicker")
    val flicker by flickerTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "v9_flame_phase"
    )

    Box(
        modifier = modifier
            .width(width)
            .height(aspectHeight)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0f)
                rotationZ = angleDeg
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val push = if (offset.x >= size.width / 2f) 1.9f else -1.9f
                    velocity = (velocity + push).coerceIn(-6f, 6f)
                    onTap?.invoke()
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    velocity = (velocity - dragAmount * 0.085f).coerceIn(-7f, 7f)
                }
            }
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val scaleFactor = size.width / 60f
            scale(scale = scaleFactor, pivot = Offset.Zero) {
                val brassBrush = Brush.linearGradient(
                    0.00f to palette.c,
                    0.35f to palette.t1,
                    0.65f to palette.t2,
                    1.00f to palette.c,
                    start = Offset(10f, 0f),
                    end = Offset(50f, 0f)
                )
                val glassBrush = Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = 0.42f),
                    0.50f to Color.White.copy(alpha = 0.06f),
                    1.00f to palette.b.copy(alpha = 0.36f),
                    start = Offset(8f, 38f),
                    end = Offset(52f, 92f)
                )

                // Chain links
                val linkCount = ceil((24f + extraDrop) / 7f).toInt()
                for (k in 0 until linkCount) {
                    val rx = if (k % 2 == 1) 1.1f else 3.0f
                    val ry = 4.4f
                    val cy = k * 7f + 3f
                    drawOval(
                        brush = brassBrush,
                        topLeft = Offset(30f - rx, cy - ry),
                        size = Size(rx * 2f, ry * 2f),
                        style = Stroke(width = 1.5f)
                    )
                }

                translate(left = 0f, top = extraDrop) {
                    // Radial luminous halo when lit (`gw`)
                    if (glowAlpha > 0.01f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    palette.b.copy(alpha = 0.80f * glowAlpha),
                                    palette.b.copy(alpha = 0.25f * glowAlpha),
                                    Color.Transparent
                                ),
                                center = Offset(30f, 66f),
                                radius = 40f
                            ),
                            radius = 40f,
                            center = Offset(30f, 66f)
                        )
                    }

                    // Curved glass globe body (`M23 38 C23 46 8 50 8 66 S22 88 30 92 C38 88 52 82 52 66 S37 46 37 38 Z`)
                    val globePath = Path().apply {
                        moveTo(23f, 38f)
                        cubicTo(23f, 46f, 8f, 50f, 8f, 66f)
                        cubicTo(8f, 82f, 22f, 88f, 30f, 92f)
                        cubicTo(38f, 88f, 52f, 82f, 52f, 66f)
                        cubicTo(52f, 50f, 37f, 46f, 37f, 38f)
                        close()
                    }
                    drawPath(path = globePath, brush = glassBrush)
                    drawPath(
                        path = globePath,
                        brush = brassBrush,
                        style = Stroke(width = 1.5f, join = StrokeJoin.Round)
                    )

                    // Flickering inner flame (`lt flame`)
                    if (glowAlpha > 0.01f) {
                        val fScaleX = 0.90f + 0.14f * (1f - flicker)
                        val fScaleY = 0.94f + 0.18f * flicker
                        val flamePivot = Offset(30f, 77f)
                        translate(
                            left = flamePivot.x * (1f - fScaleX),
                            top = flamePivot.y * (1f - fScaleY)
                        ) {
                            scale(scaleX = fScaleX, scaleY = fScaleY, pivot = Offset.Zero) {
                                val outerFlame = Path().apply {
                                    moveTo(30f, 48f)
                                    quadraticTo(45f, 66f, 30f, 77f)
                                    quadraticTo(15f, 66f, 30f, 48f)
                                    close()
                                }
                                drawPath(
                                    path = outerFlame,
                                    color = palette.b.copy(alpha = glowAlpha)
                                )
                                val innerCore = Path().apply {
                                    moveTo(30f, 60f)
                                    quadraticTo(37f, 69f, 30f, 75f)
                                    quadraticTo(23f, 69f, 30f, 60f)
                                    close()
                                }
                                drawPath(
                                    path = innerCore,
                                    color = Color.White.copy(alpha = glowAlpha)
                                )
                            }
                        }
                    }

                    // Structural brass ribs (meridians + latitude bands)
                    val ribStroke = Stroke(width = 1.0f, cap = StrokeCap.Round)
                    val ribPath = Path().apply {
                        moveTo(30f, 38f); lineTo(30f, 47f)
                        moveTo(30f, 79f); lineTo(30f, 92f)
                        moveTo(23f, 38f); cubicTo(20f, 54f, 8f, 72f, 30f, 92f)
                        moveTo(37f, 38f); cubicTo(40f, 54f, 52f, 72f, 30f, 92f)
                        moveTo(9f, 61f); quadraticTo(30f, 70f, 51f, 61f)
                        moveTo(11f, 77f); quadraticTo(30f, 86f, 49f, 77f)
                    }
                    drawPath(path = ribPath, brush = brassBrush, style = ribStroke)

                    // Top dome cap & collar (`M17 34 q2-13 13-14 q11 1 13 14z`)
                    val domePath = Path().apply {
                        moveTo(17f, 34f)
                        quadraticTo(19f, 21f, 30f, 20f)
                        quadraticTo(41f, 21f, 43f, 34f)
                        close()
                    }
                    drawPath(path = domePath, brush = brassBrush)
                    drawRect(
                        brush = brassBrush,
                        topLeft = Offset(20f, 34f),
                        size = Size(20f, 5f)
                    )

                    // Bottom finial & tassel (`M24 91 h12 l-6 7z`)
                    val finialPath = Path().apply {
                        moveTo(24f, 91f)
                        lineTo(36f, 91f)
                        lineTo(30f, 98f)
                        close()
                    }
                    drawPath(path = finialPath, brush = brassBrush)
                    drawCircle(brush = brassBrush, radius = 3f, center = Offset(30f, 100f))
                    val tasselPath = Path().apply {
                        moveTo(30f, 103f); lineTo(30f, 112f)
                        moveTo(27f, 103f); lineTo(25f, 111f)
                        moveTo(33f, 103f); lineTo(35f, 111f)
                    }
                    drawPath(path = tasselPath, brush = brassBrush, style = ribStroke)

                    // Glossy curved glass specular highlight (`M14 65 q1-10 9-15`)
                    val shinePath = Path().apply {
                        moveTo(14f, 65f)
                        quadraticTo(15f, 55f, 23f, 50f)
                    }
                    drawPath(
                        path = shinePath,
                        color = Color.White.copy(alpha = 0.80f),
                        style = Stroke(width = 2.4f, cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}
