package com.example.ui.v9

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

import androidx.compose.ui.geometry.RoundRect

enum class V9IconType {
    SHIELD,
    CHAT,
    BOOK,
    HOME,
    LEARN,
    SETTINGS,
    TOUCH,
    DELETE,
    THEME,
    LOCK,
    VAULT,
    LINK,
    COMPASS,
    CLOCK,
    CHECK,
    NETWORK,
    KEY,
    INFO,
    SPARK,
    GLOBE,
    BELL,
    ALERT,
    NOTE
}

fun v9IconFromKey(key: String): V9IconType = when (key) {
    "shield" -> V9IconType.SHIELD
    "chat" -> V9IconType.CHAT
    "book" -> V9IconType.BOOK
    "home" -> V9IconType.HOME
    "learn" -> V9IconType.LEARN
    "set", "settings" -> V9IconType.SETTINGS
    "touch" -> V9IconType.TOUCH
    "del", "delete" -> V9IconType.DELETE
    "theme" -> V9IconType.THEME
    "lock" -> V9IconType.LOCK
    "vault" -> V9IconType.VAULT
    "link" -> V9IconType.LINK
    "compass", "qibla" -> V9IconType.COMPASS
    "clock", "time", "prayer" -> V9IconType.CLOCK
    "check" -> V9IconType.CHECK
    "network", "wifi" -> V9IconType.NETWORK
    "key" -> V9IconType.KEY
    "info", "about" -> V9IconType.INFO
    "spark", "ai" -> V9IconType.SPARK
    "globe", "lang", "web" -> V9IconType.GLOBE
    "bell", "alert_bell", "notification" -> V9IconType.BELL
    "alert", "warning" -> V9IconType.ALERT
    "note", "doc" -> V9IconType.NOTE
    else -> V9IconType.SHIELD
}

/**
 * Renders the exact layered glass-stroke SVG symbols from `a_syria_v9_93e1619c.html`
 * in crisp native Compose Canvas with 3D drop glow, translucent tinted fill (`t`),
 * and `g3` (`t1 -> t2`) gradient outline stroke.
 */
@Composable
fun V9GlassIcon(
    type: V9IconType,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    strokeWidth: Float = 2.1f,
    hasHeroGlow: Boolean = false
) {
    val palette = LocalV9Palette.current
    Canvas(modifier = modifier.size(size)) {
        val scaleFactor = this.size.minDimension / 32f
        val tx = (this.size.width - 32f * scaleFactor) / 2f
        val ty = (this.size.height - 32f * scaleFactor) / 2f

        val g3Brush = Brush.linearGradient(
            0.0f to palette.t1,
            0.45f to palette.t1,
            1.0f to palette.t2,
            start = Offset.Zero,
            end = Offset(32f, 32f)
        )
        val tintBrush = Brush.linearGradient(
            0.0f to palette.t1.copy(alpha = 0.35f),
            0.5f to palette.t1.copy(alpha = 0.30f),
            1.0f to palette.t2.copy(alpha = 0.35f),
            start = Offset.Zero,
            end = Offset(32f, 32f)
        )

        val tintPath = buildTintPath(type)
        val linePath = buildStrokePath(type)
        val lineBounds = linePath.getBounds()
        val combinedBounds = if (tintPath != null) {
            val tb = tintPath.getBounds()
            Rect(
                left = minOf(lineBounds.left, tb.left),
                top = minOf(lineBounds.top, tb.top),
                right = maxOf(lineBounds.right, tb.right),
                bottom = maxOf(lineBounds.bottom, tb.bottom)
            )
        } else {
            lineBounds
        }
        val opticalDx = 16f - (combinedBounds.left + combinedBounds.right) / 2f
        val opticalDy = 16f - (combinedBounds.top + combinedBounds.bottom) / 2f

        translate(left = tx, top = ty) {
            scale(scale = scaleFactor, pivot = Offset.Zero) {
                if (hasHeroGlow) {
                    // Ambient halo centered precisely behind the icon (`drop-shadow(0 0 12px var(--b))`)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                palette.b.copy(alpha = 0.30f),
                                palette.a.copy(alpha = 0.12f),
                                Color.Transparent
                            ),
                            center = Offset(16f, 16f),
                            radius = 18f
                        ),
                        radius = 18f,
                        center = Offset(16f, 16f)
                    )
                }

                translate(left = opticalDx, top = opticalDy) {
                    val mainStroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    val shadowStroke = Stroke(width = strokeWidth + 0.22f, cap = StrokeCap.Round, join = StrokeJoin.Round)

                    // Soft dark offset shadow
                    translate(left = 0f, top = 1.1f) {
                        drawPath(path = linePath, color = Color.Black.copy(alpha = 0.26f), style = shadowStroke)
                    }
                    // Colored glass rim extrusion
                    translate(left = 0f, top = 0.50f) {
                        drawPath(path = linePath, color = palette.a.copy(alpha = 0.45f), style = shadowStroke)
                    }

                    // Translucent inner glass layer (`.t`)
                    if (tintPath != null) {
                        drawPath(path = tintPath, brush = tintBrush)
                    }

                    // Crisp foreground glass stroke (`url(#g3)`)
                    drawPath(path = linePath, brush = g3Brush, style = mainStroke)
                }
            }
        }
    }
}

private fun buildTintPath(type: V9IconType): Path? = when (type) {
    V9IconType.SHIELD -> Path().apply {
        // M9 6h20v10c0 7-5 11-10 14-5-3-10-7-10-14z
        moveTo(9f, 6f)
        lineTo(29f, 6f)
        lineTo(29f, 16f)
        cubicTo(29f, 23f, 24f, 27f, 19f, 30f)
        cubicTo(14f, 27f, 9f, 23f, 9f, 16f)
        close()
    }
    V9IconType.CHAT -> Path().apply {
        // M29 4v13a9 9 0 1 1-9-9c2 0 5-1 9-4z
        moveTo(29f, 4f)
        lineTo(29f, 17f)
        arcTo(Rect(11f, 8f, 29f, 26f), 0f, 270f, false)
        cubicTo(22f, 8f, 25f, 7f, 29f, 4f)
        close()
    }
    V9IconType.BOOK -> Path().apply {
        // M17 27V13c2-5 7-7 12-6v17c-5-1-9 0-12 3z
        moveTo(17f, 27f)
        lineTo(17f, 13f)
        cubicTo(19f, 8f, 24f, 6f, 29f, 7f)
        lineTo(29f, 24f)
        cubicTo(24f, 23f, 20f, 24f, 17f, 27f)
        close()
    }
    V9IconType.HOME -> Path().apply {
        // M11 28V15c0-6 5-9 9-11 4 2 9 5 9 11v13z
        moveTo(11f, 28f)
        lineTo(11f, 15f)
        cubicTo(11f, 9f, 16f, 6f, 20f, 4f)
        cubicTo(24f, 6f, 29f, 9f, 29f, 15f)
        lineTo(29f, 28f)
        close()
    }
    V9IconType.LEARN -> Path().apply {
        addOval(Rect(11f, 11f, 29f, 29f))
    }
    V9IconType.SETTINGS -> Path().apply {
        moveTo(23f, 5f)
        lineTo(23f, 11f)
        lineTo(17f, 11f)
        arcTo(Rect(17f, 5f, 29f, 17f), 180f, 90f, false)
        close()
        moveTo(15f, 19f)
        lineTo(15f, 25f)
        lineTo(9f, 25f)
        arcTo(Rect(9f, 19f, 21f, 31f), 180f, 90f, false)
        close()
    }
    V9IconType.THEME -> {
        val outer = Path().apply { addOval(Rect(7.5f, 7f, 27.5f, 27f)) }
        val inner = Path().apply { addOval(Rect(14f, 4f, 30f, 20f)) }
        Path().apply { op(outer, inner, PathOperation.Difference) }
    }
    V9IconType.LOCK -> Path().apply {
        addRoundRect(RoundRect(Rect(9.5f, 15f, 27.5f, 28f), CornerRadius(3.5f, 3.5f)))
    }
    V9IconType.VAULT -> Path().apply {
        addRoundRect(RoundRect(Rect(8.5f, 8.5f, 28.5f, 27.5f), CornerRadius(4f, 4f)))
    }
    V9IconType.LINK -> Path().apply {
        addRoundRect(RoundRect(Rect(12f, 11f, 27f, 20f), CornerRadius(4.5f, 4.5f)))
    }
    V9IconType.COMPASS -> Path().apply {
        addOval(Rect(8f, 8f, 28f, 28f))
    }
    V9IconType.CLOCK -> Path().apply {
        addOval(Rect(8.5f, 8.5f, 28.5f, 28.5f))
    }
    V9IconType.CHECK -> Path().apply {
        addOval(Rect(8.5f, 8.5f, 28.5f, 28.5f))
    }
    V9IconType.NETWORK -> Path().apply {
        addOval(Rect(15.5f, 21f, 21.5f, 27f))
    }
    V9IconType.KEY -> Path().apply {
        addOval(Rect(8.5f, 10.5f, 19.5f, 21.5f))
    }
    V9IconType.INFO -> Path().apply {
        addOval(Rect(8.5f, 8.5f, 28.5f, 28.5f))
    }
    V9IconType.SPARK -> Path().apply {
        moveTo(17.5f, 5.5f)
        quadraticTo(17.5f, 16f, 28f, 16f)
        quadraticTo(17.5f, 16f, 17.5f, 26.5f)
        quadraticTo(17.5f, 16f, 7f, 16f)
        quadraticTo(17.5f, 16f, 17.5f, 5.5f)
        close()
    }
    V9IconType.GLOBE -> Path().apply {
        addOval(Rect(8.5f, 8.5f, 28.5f, 28.5f))
    }
    V9IconType.BELL -> Path().apply {
        moveTo(10f, 23f)
        lineTo(27f, 23f)
        lineTo(24.5f, 17.5f)
        lineTo(24.5f, 14f)
        arcTo(Rect(12.5f, 7f, 24.5f, 21f), 0f, -180f, false)
        lineTo(12.5f, 17.5f)
        close()
    }
    V9IconType.ALERT -> Path().apply {
        moveTo(18f, 6.5f)
        lineTo(28.5f, 26.5f)
        lineTo(7.5f, 26.5f)
        close()
    }
    V9IconType.NOTE -> Path().apply {
        addRoundRect(RoundRect(Rect(9.5f, 6.5f, 27.5f, 28.5f), CornerRadius(3.5f, 3.5f)))
    }
    V9IconType.TOUCH, V9IconType.DELETE -> null
}

private fun buildStrokePath(type: V9IconType): Path = Path().apply {
    when (type) {
        V9IconType.SHIELD -> {
            // Outer shield: M4 4h22v11c0 7-6 11-11 14C10 26 4 22 4 15z
            moveTo(4f, 4f)
            lineTo(26f, 4f)
            lineTo(26f, 15f)
            cubicTo(26f, 22f, 20f, 26f, 15f, 29f)
            cubicTo(10f, 26f, 4f, 22f, 4f, 15f)
            close()
            // Inner Damascus square: M11 11h8v8h-8z
            moveTo(11f, 11f); lineTo(19f, 11f); lineTo(19f, 19f); lineTo(11f, 19f); close()
            // Rotated diamond star: M15 9.3 L20.7 15 L15 20.7 L9.3 15z
            moveTo(15f, 9.3f); lineTo(20.7f, 15f); lineTo(15f, 20.7f); lineTo(9.3f, 15f); close()
        }
        V9IconType.CHAT -> {
            // M3 29V17a10 10 0 1 1 10 10c-3 0-6 0-10 2z
            moveTo(3f, 29f)
            lineTo(3f, 17f)
            arcTo(Rect(3f, 7f, 23f, 27f), 180f, 270f, false)
            cubicTo(10f, 27f, 7f, 27f, 3f, 29f)
            close()
            // Inner wave: M8 17q2.5-3 5 0t5 0
            moveTo(8f, 17f)
            quadraticTo(10.5f, 14f, 13f, 17f)
            quadraticTo(15.5f, 20f, 18f, 17f)
        }
        V9IconType.BOOK -> {
            // M16 27V13c-2-5-7-7-12-6v17c5-1 9 0 12 3 3-3 7-4 12-3V7c-5-1-10 1-12 6
            moveTo(16f, 27f)
            lineTo(16f, 13f)
            cubicTo(14f, 8f, 9f, 6f, 4f, 7f)
            lineTo(4f, 24f)
            cubicTo(9f, 23f, 13f, 24f, 16f, 27f)
            cubicTo(19f, 24f, 23f, 23f, 28f, 24f)
            lineTo(28f, 7f)
            cubicTo(23f, 6f, 18f, 8f, 16f, 13f)
        }
        V9IconType.HOME -> {
            moveTo(4f, 28f)
            lineTo(4f, 15f)
            cubicTo(4f, 9f, 10f, 6f, 14f, 4f)
            cubicTo(18f, 6f, 24f, 9f, 24f, 15f)
            lineTo(24f, 28f)
            moveTo(11f, 28f)
            lineTo(11f, 21f)
            arcTo(Rect(11f, 18f, 17f, 24f), 180f, 180f, false)
            lineTo(17f, 28f)
        }
        V9IconType.LEARN -> {
            addOval(Rect(4f, 6f, 26f, 28f))
            moveTo(15f, 2f); lineTo(15f, 6f)
            moveTo(7f, 23f); lineTo(23f, 11f)
            moveTo(12f, 15f); lineTo(18f, 19f)
        }
        V9IconType.SETTINGS -> {
            moveTo(4f, 11f); lineTo(17f, 11f)
            moveTo(27f, 11f); lineTo(28f, 11f)
            moveTo(4f, 23f); lineTo(9f, 23f)
            moveTo(19f, 23f); lineTo(28f, 23f)
            addOval(Rect(17f, 6f, 27f, 16f))
            addOval(Rect(9f, 18f, 19f, 28f))
        }
        V9IconType.TOUCH -> {
            // M6 20v-5a10 10 0 0 1 20 0v3
            moveTo(6f, 20f)
            lineTo(6f, 15f)
            arcTo(Rect(6f, 5f, 26f, 25f), 180f, 180f, false)
            lineTo(26f, 18f)
            // M11 26c1-3 0-8 0-11a5 5 0 0 1 10 0c0 5 0 9-2 13
            moveTo(11f, 26f)
            cubicTo(12f, 23f, 11f, 18f, 11f, 15f)
            arcTo(Rect(11f, 10f, 21f, 20f), 180f, 180f, false)
            cubicTo(21f, 20f, 21f, 24f, 19f, 28f)
            // M16 15c0 6 0 9-2 13
            moveTo(16f, 15f)
            cubicTo(16f, 21f, 16f, 24f, 14f, 28f)
        }
        V9IconType.DELETE -> {
            // M4 16 L12 7h16v18H12z
            moveTo(4f, 16f)
            lineTo(12f, 7f)
            lineTo(28f, 7f)
            lineTo(28f, 25f)
            lineTo(12f, 25f)
            close()
            // M16 12l8 8M24 12l-8 8
            moveTo(16f, 12f); lineTo(24f, 20f)
            moveTo(24f, 12f); lineTo(16f, 20f)
        }
        V9IconType.THEME -> {
            val outer = Path().apply { addOval(Rect(4.5f, 6f, 24.5f, 26f)) }
            val inner = Path().apply { addOval(Rect(11f, 3f, 27f, 19f)) }
            val crescent = Path().apply { op(outer, inner, PathOperation.Difference) }
            addPath(crescent)
            // Small crisp 4-point star
            moveTo(22.5f, 5.5f)
            quadraticTo(22.5f, 9.2f, 26.2f, 9.2f)
            quadraticTo(22.5f, 9.2f, 22.5f, 12.9f)
            quadraticTo(22.5f, 9.2f, 18.8f, 9.2f)
            quadraticTo(22.5f, 9.2f, 22.5f, 5.5f)
            close()
        }
        V9IconType.LOCK -> {
            // Rounded body
            addRoundRect(RoundRect(Rect(6.5f, 14f, 24.5f, 27f), CornerRadius(3.5f, 3.5f)))
            // Shackle arch
            moveTo(10.5f, 14f)
            lineTo(10.5f, 10f)
            arcTo(Rect(10.5f, 5f, 20.5f, 15f), 180f, 180f, false)
            lineTo(20.5f, 14f)
            // Keyhole
            addOval(Rect(14f, 18.5f, 17f, 21.5f))
            moveTo(15.5f, 21.5f)
            lineTo(15.5f, 23.8f)
        }
        V9IconType.VAULT -> {
            // Safe outer frame
            addRoundRect(RoundRect(Rect(5.5f, 6.5f, 25.5f, 25.5f), CornerRadius(4f, 4f)))
            // Central vault dial ring
            addOval(Rect(11.5f, 12f, 19.5f, 20f))
            // Radial lock spokes
            moveTo(15.5f, 10f); lineTo(15.5f, 12f)
            moveTo(15.5f, 20f); lineTo(15.5f, 22f)
            moveTo(9.5f, 16f); lineTo(11.5f, 16f)
            moveTo(19.5f, 16f); lineTo(21.5f, 16f)
            // Small feet
            moveTo(9.5f, 25.5f); lineTo(9.5f, 27.5f)
            moveTo(21.5f, 25.5f); lineTo(21.5f, 27.5f)
        }
        V9IconType.LINK -> {
            // Diagonal interlocking chain links
            addRoundRect(RoundRect(Rect(5f, 15.5f, 18.5f, 23.5f), CornerRadius(4f, 4f)))
            addRoundRect(RoundRect(Rect(12.5f, 9f, 26f, 17f), CornerRadius(4f, 4f)))
            moveTo(11.5f, 16f); lineTo(19.5f, 16f)
        }
        V9IconType.COMPASS -> {
            // Outer compass ring
            addOval(Rect(5f, 5f, 26f, 26f))
            // Diamond needle pointing north-east
            moveTo(15.5f, 10.5f)
            lineTo(19f, 15.5f)
            lineTo(15.5f, 20.5f)
            lineTo(12f, 15.5f)
            close()
            // Center pivot line
            moveTo(12f, 15.5f); lineTo(19f, 15.5f)
        }
        V9IconType.CLOCK -> {
            addOval(Rect(5.5f, 5.5f, 26.5f, 26.5f))
            moveTo(16f, 10f)
            lineTo(16f, 16.5f)
            lineTo(20.5f, 19.5f)
        }
        V9IconType.CHECK -> {
            addOval(Rect(5.5f, 5.5f, 26.5f, 26.5f))
            moveTo(11f, 16.5f)
            lineTo(14.5f, 20f)
            lineTo(21.5f, 12.5f)
        }
        V9IconType.NETWORK -> {
            // Three concentric Wi-Fi arcs
            addArc(Rect(3.5f, 8f, 27.5f, 32f), -138f, 96f)
            addArc(Rect(7.5f, 12.5f, 23.5f, 28.5f), -135f, 90f)
            addArc(Rect(11.5f, 17f, 19.5f, 25f), -130f, 80f)
            addOval(Rect(14f, 22.5f, 17f, 25.5f))
        }
        V9IconType.KEY -> {
            addOval(Rect(5f, 11f, 15.5f, 21.5f))
            addOval(Rect(8.8f, 14.8f, 11.7f, 17.7f))
            moveTo(15.5f, 16.2f); lineTo(27f, 16.2f)
            moveTo(22.5f, 16.2f); lineTo(22.5f, 20.5f)
            moveTo(26f, 16.2f); lineTo(26f, 19.5f)
        }
        V9IconType.INFO -> {
            addOval(Rect(5.5f, 5.5f, 26.5f, 26.5f))
            moveTo(16f, 14.5f); lineTo(16f, 21.5f)
            moveTo(14f, 21.5f); lineTo(18f, 21.5f)
            addOval(Rect(15.2f, 10f, 16.8f, 11.6f))
        }
        V9IconType.SPARK -> {
            // Main 4-point star
            moveTo(14.5f, 5f)
            quadraticTo(14.5f, 15.5f, 25f, 15.5f)
            quadraticTo(14.5f, 15.5f, 14.5f, 26f)
            quadraticTo(14.5f, 15.5f, 4f, 15.5f)
            quadraticTo(14.5f, 15.5f, 14.5f, 5f)
            close()
            // Secondary glint
            moveTo(24f, 5.5f)
            quadraticTo(24f, 9f, 27.5f, 9f)
            quadraticTo(24f, 9f, 24f, 12.5f)
            quadraticTo(24f, 9f, 20.5f, 9f)
            quadraticTo(24f, 9f, 24f, 5.5f)
            close()
        }
        V9IconType.GLOBE -> {
            addOval(Rect(5.5f, 5.5f, 26.5f, 26.5f))
            addOval(Rect(11.5f, 5.5f, 20.5f, 26.5f))
            moveTo(5.8f, 16f); lineTo(26.2f, 16f)
            moveTo(7.5f, 11f); lineTo(24.5f, 11f)
            moveTo(7.5f, 21f); lineTo(24.5f, 21f)
        }
        V9IconType.BELL -> {
            moveTo(7f, 22f)
            lineTo(24f, 22f)
            lineTo(21.5f, 17f)
            lineTo(21.5f, 13f)
            arcTo(Rect(9.5f, 7f, 21.5f, 19f), 0f, -180f, false)
            lineTo(9.5f, 17f)
            close()
            moveTo(15.5f, 4.5f); lineTo(15.5f, 7f)
            addArc(Rect(12.8f, 22f, 18.2f, 26.5f), 0f, 180f)
        }
        V9IconType.ALERT -> {
            moveTo(15.5f, 5.5f)
            lineTo(26.5f, 25f)
            lineTo(4.5f, 25f)
            close()
            moveTo(15.5f, 12f); lineTo(15.5f, 18.5f)
            addOval(Rect(14.7f, 20.8f, 16.3f, 22.4f))
        }
        V9IconType.NOTE -> {
            addRoundRect(RoundRect(Rect(6.5f, 4.5f, 24.5f, 26.5f), CornerRadius(3.5f, 3.5f)))
            moveTo(10.5f, 10.5f); lineTo(20.5f, 10.5f)
            moveTo(10.5f, 15.5f); lineTo(20.5f, 15.5f)
            moveTo(10.5f, 20.5f); lineTo(17f, 20.5f)
        }
    }
}
