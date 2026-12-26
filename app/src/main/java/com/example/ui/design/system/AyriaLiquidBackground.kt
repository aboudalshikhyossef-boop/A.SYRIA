package com.example.ui.design.system

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.max
import kotlin.math.sin

/**
 * CSS-derived liquid background. Each background plane is its own Haze source:
 * the solid base and SVG artwork are static, while only the blob plane animates.
 * Haze composes the ordered source layers and blurs them for glass consumers.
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

    Box(modifier = modifier.background(palette.background)) {
        // The opaque CSS --bg plane is static and is captured only once.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState, zIndex = -1f)
        ) {
            drawRect(palette.background)
        }

        // CSS .blob plane: isolated so animation invalidates only this source.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState, zIndex = 0f)
                .drawWithCache {
                    val densityScale = this.density
                    val cssScale = max(
                        size.width / (390f * densityScale),
                        size.height / (800f * densityScale)
                    ) * densityScale
                    val originX = (size.width - 390f * cssScale) / 2f
                    val originY = (size.height - 800f * cssScale) / 2f

                    fun blobPath(width: Float, height: Float) = Path().apply {
                        moveTo(width * 0.52f, 0f)
                        cubicTo(width * 0.86f, -height * 0.04f, width * 1.03f, height * 0.25f, width * 0.94f, height * 0.56f)
                        cubicTo(width * 0.87f, height * 0.91f, width * 0.61f, height * 1.04f, width * 0.34f, height * 0.94f)
                        cubicTo(width * 0.03f, height * 0.83f, -width * 0.07f, height * 0.57f, width * 0.03f, height * 0.29f)
                        cubicTo(width * 0.11f, height * 0.08f, width * 0.31f, -height * 0.03f, width * 0.52f, 0f)
                        close()
                    }

                    val blobOne = blobPath(250f, 280f)
                    val blobTwo = blobPath(210f, 230f)
                    val blobThree = blobPath(150f, 150f)
                    val blobBrushA = Brush.radialGradient(
                        colors = listOf(
                            palette.accentA.copy(alpha = 0.92f),
                            palette.accentA.copy(alpha = 0.74f),
                            palette.accentA.copy(alpha = 0.22f)
                        ),
                        center = Offset(125f, 92f),
                        radius = 190f
                    )
                    val blobBrushC = Brush.radialGradient(
                        colors = listOf(
                            palette.accentC.copy(alpha = 0.92f),
                            palette.accentC.copy(alpha = 0.70f),
                            palette.accentC.copy(alpha = 0.20f)
                        ),
                        center = Offset(110f, 88f),
                        radius = 175f
                    )
                    val blobBrushB = Brush.radialGradient(
                        colors = listOf(
                            palette.accentB.copy(alpha = 0.92f),
                            palette.accentB.copy(alpha = 0.72f),
                            palette.accentB.copy(alpha = 0.16f)
                        ),
                        center = Offset(78f, 72f),
                        radius = 130f
                    )
                    val blobHighlight = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0x45 / 255f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0x44 / 255f)
                        ),
                        start = Offset.Zero,
                        end = Offset(250f, 280f)
                    )
                    onDrawBehind {
                        val phase = drift.value
                        withTransform({
                            translate(left = originX, top = originY)
                            scale(cssScale, cssScale, pivot = Offset.Zero)
                        }) {
                            // CSS right:-70px places the first blob at x=210.
                            withTransform({
                                translate(
                                    left = 210f + sin(phase * 3.14159f) * 7f,
                                    top = -60f + sin(phase * 3.14159f) * 5f
                                )
                            }) {
                                drawPath(blobOne, blobBrushA)
                                drawPath(blobOne, blobHighlight)
                            }

                            withTransform({
                                translate(
                                    left = -90f + sin(phase * 3.14159f + 1.2f) * 5f,
                                    top = 330f + sin(phase * 3.14159f + 1.2f) * 6f
                                )
                                rotate(degrees = 40f, pivot = Offset(105f, 115f))
                            }) {
                                drawPath(blobTwo, blobBrushC)
                            }

                            withTransform({
                                translate(left = 270f, top = 685f)
                            }) {
                                drawPath(blobThree, blobBrushB, alpha = 0.75f)
                            }
                        }
                    }
                }
        ) { }

        // The SVG wave ribbons and water beads are static; geometry and brushes are cached.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState, zIndex = 1f)
                .drawWithCache {
                    val densityScale = this.density
                    val cssScale = max(
                        size.width / (390f * densityScale),
                        size.height / (800f * densityScale)
                    ) * densityScale
                    val originX = (size.width - 390f * cssScale) / 2f
                    val originY = (size.height - 800f * cssScale) / 2f

                    val waveGradient = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to palette.accentB.copy(alpha = 0.50f),
                            0.55f to palette.accentA.copy(alpha = 0.15f),
                            1f to palette.accentC.copy(alpha = 0.55f)
                        ),
                        start = Offset.Zero,
                        end = Offset(390f, 800f)
                    )
                    val waveOne = Path().apply {
                        moveTo(-30f, 215f)
                        cubicTo(60f, 140f, 150f, 290f, 250f, 235f)
                        cubicTo(350f, 180f, 380f, 130f, 420f, 165f)
                        lineTo(420f, 265f)
                        cubicTo(330f, 235f, 295f, 345f, 190f, 345f)
                        cubicTo(45f, 250f, -30f, 320f, -30f, 320f)
                        close()
                    }
                    val waveTwo = Path().apply {
                        moveTo(-30f, 525f)
                        cubicTo(60f, 435f, 165f, 465f, 235f, 540f)
                        cubicTo(305f, 615f, 350f, 605f, 420f, 530f)
                        lineTo(420f, 645f)
                        cubicTo(340f, 725f, 250f, 690f, 180f, 625f)
                        cubicTo(45f, 560f, -30f, 645f, -30f, 645f)
                        close()
                    }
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
                            center = Offset(x - radius * 0.24f, y - radius * 0.36f),
                            radius = radius * 1.55f
                        )
                    }

                    onDrawBehind {
                        withTransform({
                            translate(left = originX, top = originY)
                            scale(cssScale, cssScale, pivot = Offset.Zero)
                        }) {
                            drawPath(waveOne, waveGradient)
                            drawPath(waveTwo, waveGradient, alpha = 0.80f)
                            drawPath(
                                waveOne,
                                Color.White.copy(alpha = 0.28f),
                                style = Stroke(width = 1.5f)
                            )
                            drawPath(
                                waveTwo,
                                Color.White.copy(alpha = 0.28f),
                                style = Stroke(width = 1.5f)
                            )
                            beads.forEachIndexed { index, bead ->
                                val (x, y, radius) = bead
                                drawCircle(
                                    brush = beadBrushes[index],
                                    radius = radius,
                                    center = Offset(x, y)
                                )
                            }
                        }
                    }
                }
        ) { }

        CompositionLocalProvider(LocalAyriaHazeState provides hazeState) {
            content(hazeState)
        }
    }
}
