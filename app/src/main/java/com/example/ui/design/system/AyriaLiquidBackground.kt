package com.example.ui.design.system

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.max
import kotlin.math.sin

/**
 * CSS-derived liquid background. One Canvas is the single Haze source, so glass
 * surfaces do not blur other glass surfaces or stack multiple backdrop passes.
 *
 * The static wave paths, blob paths, gradients, and bead positions are created in
 * drawWithCache. The 18-second drift value is read only in the draw phase.
 */
@Composable
fun AyriaLiquidBackground(
    modifier: Modifier = Modifier,
    palette: AyriaPalette = LocalAyriaPalette.current,
    content: @Composable BoxScope.(HazeState) -> Unit
) {
    val hazeState = remember { HazeState() }
    val transition = rememberInfiniteTransition(label = "ayria_liquid_background")
    val drift = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ayria_blob_drift"
    )

    Box(
        modifier = modifier.background(palette.background)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .drawWithCache {
                    val density = this.density
                    val cssScale = max(
                        size.width / (390f * density),
                        size.height / (800f * density)
                    ) * density
                    val originX = (size.width - 390f * cssScale) / 2f
                    val originY = (size.height - 800f * cssScale) / 2f
                    fun css(x: Float, y: Float) = Offset(
                        originX + x * cssScale,
                        originY + y * cssScale
                    )
                    fun cssPath(block: Path.() -> Unit) = Path().apply {
                        block()
                        transform(
                            androidx.compose.ui.graphics.Matrix().apply {
                                scale(cssScale, cssScale)
                                translate(originX / cssScale, originY / cssScale)
                            }
                        )
                    }

                    val baseGradient = Brush.linearGradient(
                        colors = listOf(
                            palette.background,
                            Color(
                                red = palette.background.red * 0.88f + palette.accentA.red * 0.12f,
                                green = palette.background.green * 0.88f + palette.accentA.green * 0.12f,
                                blue = palette.background.blue * 0.88f + palette.accentA.blue * 0.12f
                            ),
                            palette.background
                        ),
                        start = css(0f, 0f),
                        end = css(390f, 800f)
                    )
                    val waveGradient = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to palette.accentB.copy(alpha = 0.50f),
                            0.55f to palette.accentA.copy(alpha = 0.15f),
                            1f to palette.accentC.copy(alpha = 0.55f)
                        ),
                        start = css(0f, 0f),
                        end = css(390f, 800f)
                    )
                    val waveOne = cssPath {
                        moveTo(-30f, 215f)
                        cubicTo(60f, 140f, 150f, 290f, 250f, 235f)
                        cubicTo(350f, 180f, 380f, 130f, 420f, 165f)
                        lineTo(420f, 265f)
                        cubicTo(330f, 235f, 295f, 345f, 190f, 345f)
                        cubicTo(45f, 250f, -30f, 320f, -30f, 320f)
                        close()
                    }
                    val waveTwo = cssPath {
                        moveTo(-30f, 525f)
                        cubicTo(60f, 435f, 165f, 465f, 235f, 540f)
                        cubicTo(305f, 615f, 350f, 605f, 420f, 530f)
                        lineTo(420f, 645f)
                        cubicTo(340f, 725f, 250f, 690f, 180f, 625f)
                        cubicTo(45f, 560f, -30f, 645f, -30f, 645f)
                        close()
                    }

                    fun blobPath(width: Float, height: Float) = Path().apply {
                        moveTo(width * 0.52f, 0f)
                        cubicTo(width * 0.86f, -height * 0.04f, width * 1.03f, height * 0.25f, width * 0.94f, height * 0.56f)
                        cubicTo(width * 0.87f, height * 0.91f, width * 0.61f, height * 1.04f, width * 0.34f, height * 0.94f)
                        cubicTo(width * 0.03f, height * 0.83f, -width * 0.07f, height * 0.57f, width * 0.03f, height * 0.29f)
                        cubicTo(width * 0.11f, height * 0.08f, width * 0.31f, -height * 0.03f, width * 0.52f, 0f)
                        close()
                    }

                    val blobOne = blobPath(250f * cssScale, 280f * cssScale)
                    val blobTwo = blobPath(210f * cssScale, 230f * cssScale)
                    val blobThree = blobPath(150f * cssScale, 150f * cssScale)
                    val blobBrushA = Brush.radialGradient(
                        colors = listOf(
                            palette.accentA.copy(alpha = 0.92f),
                            palette.accentA.copy(alpha = 0.74f),
                            palette.accentA.copy(alpha = 0.22f)
                        ),
                        center = Offset(125f * cssScale, 92f * cssScale),
                        radius = 190f * cssScale
                    )
                    val blobBrushC = Brush.radialGradient(
                        colors = listOf(
                            palette.accentC.copy(alpha = 0.92f),
                            palette.accentC.copy(alpha = 0.70f),
                            palette.accentC.copy(alpha = 0.20f)
                        ),
                        center = Offset(110f * cssScale, 88f * cssScale),
                        radius = 175f * cssScale
                    )
                    val blobBrushB = Brush.radialGradient(
                        colors = listOf(
                            palette.accentB.copy(alpha = 0.92f),
                            palette.accentB.copy(alpha = 0.72f),
                            palette.accentB.copy(alpha = 0.16f)
                        ),
                        center = Offset(78f * cssScale, 72f * cssScale),
                        radius = 130f * cssScale
                    )
                    val beads = listOf(
                        Triple(58f, 128f, 19f),
                        Triple(86f, 158f, 7f),
                        Triple(345f, 395f, 27f),
                        Triple(42f, 455f, 11f),
                        Triple(312f, 715f, 17f)
                    )
                    val beadBrushes = beads.map { (x, y, radius) ->
                        Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to Color.White.copy(alpha = 0.80f),
                                0.20f to palette.accentB.copy(alpha = 0.30f),
                                0.75f to palette.accentA.copy(alpha = 0.18f),
                                1f to palette.accentB.copy(alpha = 0.55f)
                            ),
                            center = css(x, y),
                            radius = radius * cssScale * 1.55f
                        )
                    }
                    onDrawBehind {
                        val phase = drift.value
                        drawRect(baseGradient)

                        // Three soft liquid blobs. They are translated as one draw pass.
                        withTransform({
                            translate(
                                left = css(210f + sin(phase * 3.14159f) * 7f, 0f).x,
                                top = css(0f, -60f + sin(phase * 3.14159f) * 5f).y - originY
                            )
                        }) {
                            drawPath(blobOne, blobBrushA)
                            drawPath(
                                blobOne,
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.16f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.12f)
                                    ),
                                    start = Offset(0f, 0f),
                                    end = Offset(250f * cssScale, 280f * cssScale)
                                )
                            )
                        }

                        withTransform({
                            translate(
                                left = css(-90f + sin(phase * 3.14159f + 1.2f) * 5f, 0f).x,
                                top = css(0f, 330f + sin(phase * 3.14159f + 1.2f) * 6f).y - originY
                            )
                            rotate(
                                degrees = 40f,
                                pivot = Offset(105f * cssScale, 115f * cssScale)
                            )
                        }) {
                            drawPath(blobTwo, blobBrushC)
                        }

                        withTransform({
                            translate(
                                left = css(270f, 0f).x,
                                top = css(0f, 800f - 40f - 75f).y - originY
                            )
                        }) {
                            drawPath(blobThree, blobBrushB, alpha = 0.75f)
                        }

                        drawPath(waveOne, waveGradient)
                        drawPath(waveTwo, waveGradient, alpha = 0.80f)
                        drawPath(
                            waveOne,
                            Color.White.copy(alpha = 0.28f),
                            style = Stroke(width = 1.5f * cssScale)
                        )
                        drawPath(
                            waveTwo,
                            Color.White.copy(alpha = 0.28f),
                            style = Stroke(width = 1.5f * cssScale)
                        )

                        beads.forEachIndexed { index, bead ->
                            val (x, y, radius) = bead
                            val pulse = 0.92f + 0.08f * sin(phase * 6.28318f + index * 1.13f)
                            drawCircle(
                                brush = beadBrushes[index],
                                radius = radius * cssScale * pulse,
                                center = css(x, y)
                            )
                        }
                    }
                }
        ) {
            // drawWithCache owns all drawing and caches the static paths/brushes.
        }

        CompositionLocalProvider(LocalAyriaHazeState provides hazeState) {
            content(hazeState)
        }
    }
}
