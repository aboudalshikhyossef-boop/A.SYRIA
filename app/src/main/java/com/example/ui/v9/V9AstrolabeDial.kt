package com.example.ui.v9

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class V9AstrolabeTab(
    val index: Int,
    val icon: V9IconType,
    val labelAr: String,
    val labelEn: String,
    val titleAr: String,
    val titleEn: String
)

/**
 * Edge-to-edge liquid glass horizon astrolabe navigation dial:
 * - Spans 100% from the left screen edge to the right screen edge and flush to the bottom edge
 * - Uses exact chord geometry so the circular arc always intersects both side edges seamlessly
 * - Smooth circular liquid-glass pearl lens and orbiting glass orbs with rotating prismatic rims
 * - Supports both tapping any orb and horizontal swipe gestures
 */
@Composable
fun V9AstrolabeDial(
    tabs: List<V9AstrolabeTab>,
    selectedIndex: Int,
    isArabic: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val count = tabs.size
    if (count == 0) return

    val navBottomInsetDp = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()

    // Track continuous dial rotation so wrapping 5 -> 0 turns the shortest angular step.
    var prevIndex by remember { mutableIntStateOf(selectedIndex) }
    var continuousOffset by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        var delta = (selectedIndex - prevIndex) % count
        if (delta > count / 2) delta -= count
        if (delta < -count / 2) delta += count
        continuousOffset += delta.toFloat()
        prevIndex = selectedIndex
    }

    val animatedContinuousOffset by animateFloatAsState(
        targetValue = continuousOffset,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 260f),
        label = "v9_disc_offset"
    )

    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    // Use LTR coordinate math so orbital angles match symmetrically in Arabic and English.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .height(152.dp + navBottomInsetDp)
                .pointerInput(selectedIndex, count) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulated += dragAmount },
                        onDragEnd = {
                            val threshold = with(density) { 35.dp.toPx() }
                            if (abs(dragAccumulated) > threshold) {
                                val step = if (dragAccumulated > 0f) 1 else -1
                                val next = (selectedIndex + step + count) % count
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectTab(next)
                            }
                            dragAccumulated = 0f
                        }
                    )
                }
                .testTag("v9_astrolabe_dial")
        ) {
            val widthDp = maxWidth

            // Exact circular chord math so the frosted dome sweeps seamlessly
            // from the left edge to the right edge of ANY screen size, with zero side gap.
            val halfChordDp = widthDp / 2f
            val sagittaDp = (widthDp * 0.30f).coerceIn(106.dp, 130.dp)
            val discTopDp = 14.dp

            val halfChordVal = halfChordDp.value
            val sagittaVal = sagittaDp.value
            // R = (a^2 + s^2) / (2s), slightly expanded (+2.dp) so stroke sits flush past edges
            val radiusVal = ((halfChordVal * halfChordVal + sagittaVal * sagittaVal) / (2f * sagittaVal)) + 2f
            val discRadiusDp = radiusVal.dp
            val discSizeDp = discRadiusDp * 2f

            val widthPx = with(density) { widthDp.toPx() }
            val discCenterX = widthPx / 2f
            val discCenterY = with(density) { (discTopDp + discRadiusDp).toPx() }

            // Orbit radius hugs gracefully inside the circular edge tick track.
            val orbitInsetDp = 42.dp
            val orbitRadiusDp = (discRadiusDp - orbitInsetDp).coerceAtLeast(120.dp)
            val orbitRadiusPx = with(density) { orbitRadiusDp.toPx() }
            val lensCenterY = discTopDp + orbitInsetDp

            // Adaptive angular step ensures all 5 visible glass orbs stay framed on phones, foldables, and tablets.
            val targetArcGapDp = (widthDp * 0.175f).coerceIn(64.dp, 86.dp)
            val angularStepDeg = Math.toDegrees((targetArcGapDp.value / orbitRadiusDp.value).toDouble())
                .toFloat()
                .coerceIn(7f, 26f)
            val discRotationDeg = -animatedContinuousOffset * angularStepDeg

            // 1. Edge-to-edge rotating frosted glass horizon disc (flush left, right, and bottom)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                // Soft upper ambient horizon glow so the glass arch blends organically into the screen
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentSize(align = Alignment.TopCenter, unbounded = true)
                ) {
                    V9GlassSurface(
                        modifier = Modifier
                            .offset(y = discTopDp)
                            .size(discSizeDp),
                        shape = CircleShape,
                        borderWidth = 1.3.dp,
                        animateBorder = true,
                        backdropBlurRadius = 24.dp,
                        bottomGlowColor = palette.b
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val outerTickR = size.minDimension / 2f - 8.dp.toPx()
                            val innerTickR = outerTickR - 11.dp.toPx()

                            // Subtle radial sheen near the horizon crest
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to palette.b.copy(alpha = 0.14f),
                                    0.65f to palette.a.copy(alpha = 0.05f),
                                    1.0f to Color.Transparent,
                                    center = Offset(cx, 0f),
                                    radius = size.minDimension * 0.42f
                                ),
                                radius = size.minDimension / 2f,
                                center = Offset(cx, cy)
                            )

                            rotate(degrees = discRotationDeg, pivot = Offset(cx, cy)) {
                                var deg = 0
                                while (deg < 360) {
                                    val rad = deg * (PI / 180.0)
                                    val sx = cx + (cos(rad) * innerTickR).toFloat()
                                    val sy = cy + (sin(rad) * innerTickR).toFloat()
                                    val ex = cx + (cos(rad) * outerTickR).toFloat()
                                    val ey = cy + (sin(rad) * outerTickR).toFloat()
                                    val isMajor = deg % 24 == 0
                                    drawLine(
                                        color = palette.t2.copy(alpha = if (isMajor) 0.68f else 0.26f),
                                        start = Offset(sx, sy),
                                        end = Offset(ex, ey),
                                        strokeWidth = (if (isMajor) 1.4.dp else 0.85.dp).toPx(),
                                        cap = StrokeCap.Round
                                    )
                                    deg += 6
                                }
                            }
                        }
                    }
                }
            }

            // 2. Smooth central liquid-glass pearl lens (replaces the rigid hexagon)
            val lensSizeDp = 66.dp
            Box(
                modifier = Modifier
                    .size(lensSizeDp)
                    .align(Alignment.TopCenter)
                    .offset(y = lensCenterY - lensSizeDp / 2f)
            ) {
                // Soft luminous bloom behind the active glass pearl
                Canvas(
                    modifier = Modifier
                        .size(lensSizeDp + 28.dp)
                        .align(Alignment.Center)
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to palette.b.copy(alpha = 0.30f),
                            0.5f to palette.a.copy(alpha = 0.13f),
                            1.0f to Color.Transparent
                        )
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height

                        // Translucent liquid-glass pearl fill
                        drawCircle(
                            brush = Brush.linearGradient(
                                0.0f to Color.White.copy(alpha = 0.42f),
                                0.42f to palette.a.copy(alpha = 0.56f),
                                1.0f to palette.c.copy(alpha = 0.72f),
                                start = Offset(w * 0.15f, 0f),
                                end = Offset(w * 0.85f, h)
                            )
                        )

                        // Soft inner top water reflection highlight
                        drawCircle(
                            brush = Brush.radialGradient(
                                0.0f to Color.White.copy(alpha = 0.48f),
                                0.6f to Color.White.copy(alpha = 0.06f),
                                1.0f to Color.Transparent,
                                center = Offset(w * 0.36f, h * 0.24f),
                                radius = w * 0.46f
                            )
                        )

                        // Bottom aqua caustic inner glow
                        drawCircle(
                            brush = Brush.verticalGradient(
                                0.55f to Color.Transparent,
                                1.0f to palette.b.copy(alpha = 0.42f)
                            )
                        )

                        // Smoothly rotating conic prismatic rim
                        drawV9RotatingRim(
                            shape = CircleShape,
                            borderWidth = 1.35.dp,
                            palette = palette,
                            angleDeg = backdropState?.prismAngle ?: 200f
                        )
                    }
                }
            }

            // 3. Smooth Circular Orbiting Liquid-Glass Tab Orbs
            val btnSizeDp = 48.dp
            val btnSizePx = with(density) { btnSizeDp.toPx() }

            tabs.forEachIndexed { idx, tab ->
                var relOffset = (idx - selectedIndex + count) % count
                if (relOffset > count / 2) relOffset -= count

                val isSelected = relOffset == 0
                val isVisible = abs(relOffset) <= 2

                val targetAngle = -relOffset * angularStepDeg
                val animatedAngle by animateFloatAsState(
                    targetValue = targetAngle,
                    animationSpec = spring(dampingRatio = 0.70f, stiffness = 280f),
                    label = "v9_tab_angle_$idx"
                )
                val animatedScale by animateFloatAsState(
                    targetValue = when {
                        isSelected -> 1.18f
                        abs(relOffset) == 1 -> 0.96f
                        else -> 0.84f
                    },
                    animationSpec = spring(dampingRatio = 0.64f, stiffness = 320f),
                    label = "v9_tab_scale_$idx"
                )
                val animatedAlpha by animateFloatAsState(
                    targetValue = when {
                        !isVisible -> 0f
                        isSelected -> 1f
                        abs(relOffset) == 1 -> 0.86f
                        else -> 0.64f
                    },
                    animationSpec = tween(260),
                    label = "v9_tab_alpha_$idx"
                )

                val rad = animatedAngle * (PI / 180.0)
                val cx = discCenterX + (sin(rad) * orbitRadiusPx).toFloat()
                val cy = discCenterY - (cos(rad) * orbitRadiusPx).toFloat()

                val tabLabel = if (isArabic) tab.labelAr else tab.labelEn
                val interactionSource = remember { MutableInteractionSource() }
                val isTabPressed by interactionSource.collectIsPressedAsState()
                val pressScale by animateFloatAsState(
                    targetValue = if (isTabPressed && isVisible) 0.95f else 1f,
                    animationSpec = spring(dampingRatio = 0.62f, stiffness = 520f),
                    label = "v9_tab_press_$idx"
                )
                val pressGlow by animateColorAsState(
                    targetValue = if (isTabPressed && isVisible) palette.b.copy(alpha = 0.24f) else Color.Transparent,
                    animationSpec = tween(120),
                    label = "v9_tab_glow_$idx"
                )

                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (cx - btnSizePx / 2f).roundToInt(),
                                y = (cy - btnSizePx / 2f).roundToInt()
                            )
                        }
                        .size(btnSizeDp)
                        .scale(animatedScale * pressScale)
                        .alpha(animatedAlpha)
                        .clip(CircleShape)
                        .then(
                            if (!isSelected) {
                                Modifier.background(
                                    Brush.linearGradient(
                                        0.0f to Color.White.copy(alpha = 0.16f),
                                        1.0f to Color.White.copy(alpha = 0.05f)
                                    )
                                )
                            } else {
                                Modifier
                            }
                        )
                        .background(pressGlow)
                        .semantics {
                            contentDescription = tabLabel
                            selected = isSelected
                        }
                        .testTag("v9_dial_tab_$idx")
                        .clickable(
                            enabled = isVisible,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(idx)
                                }
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSelected) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Delicate inner specular highlight
                            drawCircle(
                                brush = Brush.radialGradient(
                                    0.0f to Color.White.copy(alpha = 0.22f),
                                    0.6f to Color.Transparent,
                                    center = Offset(size.width * 0.35f, size.height * 0.25f),
                                    radius = size.minDimension * 0.55f
                                )
                            )
                            // Smoothly rotating circular prismatic glass rim
                            drawV9RotatingRim(
                                shape = CircleShape,
                                borderWidth = 1.0.dp,
                                palette = palette,
                                angleDeg = (backdropState?.prismAngle ?: 200f) + idx * 42f,
                                alphaScale = 0.60f
                            )
                        }
                    }

                    V9GlassIcon(
                        type = tab.icon,
                        size = 24.dp,
                        strokeWidth = 2.0f
                    )
                }
            }

            // 4. Selected tab label centered gracefully below the glowing pearl lens
            val activeTab = tabs[selectedIndex]
            AnimatedContent(
                targetState = if (isArabic) activeTab.labelAr else activeTab.labelEn,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "v9_dial_label",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = lensCenterY + lensSizeDp / 2f + 10.dp)
            ) { labelText ->
                V9GradientText(
                    text = labelText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = V9Fonts.Alexandria
                )
            }
        }
    }
}
