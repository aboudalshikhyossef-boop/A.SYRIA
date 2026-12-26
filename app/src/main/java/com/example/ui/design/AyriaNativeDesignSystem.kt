package com.example.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.asyria.v4.R
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import dev.chrisbanes.haze.blur.materials.HazeMaterials

@Immutable
data class AyriaNativePalette(
    val background: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val tertiaryAccent: Color,
    val ink: Color,
    val soft: Color,
    val t1: Color,
    val t2: Color
)

object AyriaNativePalettes {
    val cobalt = AyriaNativePalette(
        background = Color(0xFF070D2B),
        accent = Color(0xFF2F6BFF),
        secondaryAccent = Color(0xFF35E0D0),
        tertiaryAccent = Color(0xFF7A3DF0),
        ink = Color(0xFFD6EBFF),
        soft = Color(0xFF9FB8E3),
        t1 = Color(0xFFEEFAFF),
        t2 = Color(0xFF74D6F2)
    )

    val amber = AyriaNativePalette(
        background = Color(0xFF1A0D08),
        accent = Color(0xFFE8892B),
        secondaryAccent = Color(0xFFFFD58A),
        tertiaryAccent = Color(0xFFA8324A),
        ink = Color(0xFFFFE7C6),
        soft = Color(0xFFD9BB98),
        t1 = Color(0xFFFFF3DC),
        t2 = Color(0xFFF2B35E)
    )
}

object AyriaNativeType {
    val alexandria = FontFamily(
        Font(R.font.alexandria_300, FontWeight.Light),
        Font(R.font.alexandria_500, FontWeight.Medium),
        Font(R.font.alexandria_700, FontWeight.Bold)
    )
    val reemKufi = FontFamily(
        Font(R.font.reem_kufi_500, FontWeight.Medium),
        Font(R.font.reem_kufi_700, FontWeight.Bold)
    )
}

object AyriaNativeTokens {
    object Radius {
        val phone = 46.dp
        val card = 24.dp
        val control = 16.dp
        val pill = 50.dp
        val icon = 22.dp
    }

    object Space {
        val xs = 4.dp
        val sm = 8.dp
        val md = 12.dp
        val lg = 16.dp
        val xl = 24.dp
        val xxl = 32.dp
    }

    object Motion {
        const val pressMillis = 140
        const val blobMillis = 18_000
        const val selectionMillis = 300
    }

    object Glass {
        val blurRadius = 20.dp
        const val saturation = 1.70f
        const val fillTopAlpha = 0.141f
        const val fillMiddleAlpha = 0.031f
        const val fillBottomAlpha = 0.078f
        const val topHighlightAlpha = 0.333f
        const val bottomHighlightAlpha = 0.145f
        const val bottomGlowAlpha = 0.28f
    }
}

@Composable
fun AyriaAnimatedBackground(
    palette: AyriaNativePalette,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val transition = rememberInfiniteTransition(label = "ayria-native-blobs")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(AyriaNativeTokens.Motion.blobMillis),
            repeatMode = RepeatMode.Reverse
        ),
        label = "blob-drift"
    )
    Box(modifier = modifier.background(palette.background)) {
        Canvas(Modifier.matchParentSize()) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(palette.background, palette.tertiaryAccent.copy(alpha = 0.20f), palette.background),
                    start = androidx.compose.ui.geometry.Offset.Zero,
                    end = androidx.compose.ui.geometry.Offset(size.width, size.height)
                )
            )
            drawCircle(
                color = palette.accent,
                radius = 155.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(
                    size.width * (0.98f - 0.04f * drift),
                    -15.dp.toPx()
                ),
                alpha = 0.82f
            )
            drawOval(
                color = palette.tertiaryAccent,
                topLeft = androidx.compose.ui.geometry.Offset(-88.dp.toPx(), size.height * (0.39f + 0.03f * drift)),
                size = androidx.compose.ui.geometry.Size(210.dp.toPx(), 230.dp.toPx()),
                alpha = 0.78f
            )
            drawCircle(
                color = palette.secondaryAccent,
                radius = 75.dp.toPx(),
                center = androidx.compose.ui.geometry.Offset(
                    size.width * 0.91f,
                    size.height * (0.91f - 0.025f * drift)
                ),
                alpha = 0.75f
            )
        }
        content()
    }
}

/**
 * Native glass surface. The caller must place [AyriaAnimatedBackground] or another
 * visual source with the same [hazeState] behind this surface. Haze captures that
 * source; Modifier.blur is deliberately not used because it blurs the surface itself.
 */
@Composable
fun AyriaNativeGlassSurface(
    hazeState: HazeState,
    palette: AyriaNativePalette,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(AyriaNativeTokens.Radius.card),
    content: @Composable BoxScope.() -> Unit
) {
    val hazeStyle = remember { HazeMaterials.thin() }
    Box(
        modifier = modifier
            .clip(shape)
            .hazeBlur(
                input = HazeInput.Backdrop(hazeState),
                style = hazeStyle
            )
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = AyriaNativeTokens.Glass.fillTopAlpha),
                        Color.White.copy(alpha = AyriaNativeTokens.Glass.fillMiddleAlpha),
                        Color.White.copy(alpha = AyriaNativeTokens.Glass.fillBottomAlpha)
                    )
                )
            )
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = AyriaNativeTokens.Glass.topHighlightAlpha),
                            Color.White.copy(alpha = AyriaNativeTokens.Glass.bottomHighlightAlpha)
                        )
                    ),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(shape.topStart.toPx(size, this), shape.topStart.toPx(size, this))
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.Transparent, palette.secondaryAccent.copy(alpha = AyriaNativeTokens.Glass.bottomGlowAlpha))
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height * 0.70f),
                    size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.30f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(shape.topStart.toPx(size, this), shape.topStart.toPx(size, this))
                )
            }
            .graphicsLayer {
                shadowElevation = 20.dp.toPx()
                clip = false
            }
    ) { content() }
}

fun Modifier.ayriaPressable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Boolean = true,
    role: Role = Role.Button
): Modifier = composed {
    val hapticFeedback = LocalHapticFeedback.current
    val latestClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    androidx.compose.foundation.clickable(
        enabled = enabled,
        interactionSource = interactionSource,
        indication = null,
        role = role,
        onClick = {
            if (haptic) hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            latestClick()
        }
    ).graphicsLayer {
        // The state is read in the graphics layer so touch feedback avoids rebuilding
        // the component tree. The HTML reference uses a scale-down press response.
        val scale = if (pressed) 0.92f else 1f
        scaleX = scale
        scaleY = scale
    }.semantics { this.role = role }
}

@Composable
fun AyriaDesignGalleryScreen() {
    if (!com.asyria.v4.BuildConfig.DEBUG) return
    val hazeState = rememberHazeState()
    AyriaAnimatedBackground(
        palette = AyriaNativePalettes.cobalt,
        modifier = Modifier.fillMaxSize().hazeSource(hazeState)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(AyriaNativeTokens.Space.lg),
            verticalArrangement = Arrangement.spacedBy(AyriaNativeTokens.Space.lg)
        ) {
            Text(
                text = "A.SYRIA Native Design Gallery",
                color = AyriaNativePalettes.cobalt.t1,
                fontFamily = AyriaNativeType.reemKufi,
                fontSize = 20.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(AyriaNativeTokens.Space.lg)) {
                GalleryTheme("Cobalt", AyriaNativePalettes.cobalt, hazeState, Modifier.weight(1f))
                GalleryTheme("Amber", AyriaNativePalettes.amber, hazeState, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GalleryTheme(
    name: String,
    palette: AyriaNativePalette,
    hazeState: HazeState,
    modifier: Modifier = Modifier
) {
    AyriaNativeGlassSurface(
        hazeState = hazeState,
        palette = palette,
        modifier = modifier,
        shape = RoundedCornerShape(AyriaNativeTokens.Radius.card)
    ) {
        Column(
            modifier = Modifier.padding(AyriaNativeTokens.Space.lg),
            verticalArrangement = Arrangement.spacedBy(AyriaNativeTokens.Space.md)
        ) {
            Text(name, color = palette.t1, fontFamily = AyriaNativeType.reemKufi, fontSize = 18.sp)
            Text("Ink / soft / gradient text", color = palette.ink, fontFamily = AyriaNativeType.alexandria, fontSize = 13.sp)
            Text("Pressable glass control", color = palette.t2, fontFamily = AyriaNativeType.alexandria, fontSize = 13.sp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(AyriaNativeTokens.Radius.control))
                    .background(palette.secondaryAccent.copy(alpha = 0.16f))
                    .ayriaPressable(onClick = {}, haptic = false),
                contentAlignment = Alignment.Center
            ) {
                Text("Tap", color = palette.ink, fontFamily = AyriaNativeType.alexandria, fontWeight = FontWeight.Medium)
            }
        }
    }
}
