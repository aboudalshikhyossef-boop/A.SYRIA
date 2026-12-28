package com.example.ui.v9

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import android.graphics.Matrix
import android.graphics.SweepGradient as AndroidSweepGradient
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.adaptive.LocalAdaptiveConfig
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ── Shared Shapes matching v9 CSS border-radius rules ──────────────────────────

val V9ArchShape = RoundedCornerShape(
    topStart = 105.dp,
    topEnd = 105.dp,
    bottomStart = 44.dp,
    bottomEnd = 44.dp
)

val V9ArchInnerShape = RoundedCornerShape(
    topStart = 92.dp,
    topEnd = 92.dp,
    bottomStart = 31.dp,
    bottomEnd = 31.dp
)

val V9DropShape = RoundedCornerShape(
    topStartPercent = 50,
    topEndPercent = 36,
    bottomEndPercent = 50,
    bottomStartPercent = 50
)

val V9StepShape = RoundedCornerShape(
    topStartPercent = 50,
    topEndPercent = 18,
    bottomEndPercent = 50,
    bottomStartPercent = 50
)

val V9KeypadShape = RoundedCornerShape(
    topStart = 32.dp,
    topEnd = 32.dp,
    bottomStart = 26.dp,
    bottomEnd = 26.dp
)

val V9PillButtonShape = RoundedCornerShape(32.dp)

val V9WellShape = RoundedCornerShape(
    topStartPercent = 50,
    topEndPercent = 50,
    bottomStartPercent = 32,
    bottomEndPercent = 32
)

/**
 * Exact pointy-top hexagon from v9 CSS:
 * `clip-path: polygon(50% 0, 100% 25%, 100% 75%, 50% 100%, 0 75%, 0 25%)`
 */
val V9HexagonShape: Shape = object : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, 0f)
            lineTo(w, h * 0.25f)
            lineTo(w, h * 0.75f)
            lineTo(w * 0.5f, h)
            lineTo(0f, h * 0.75f)
            lineTo(0f, h * 0.25f)
            close()
        }
        return Outline.Generic(path)
    }
}

// ── Water Ripple model ─────────────────────────────────────────────────────────

private class WaterRipple(
    val id: Long,
    val origin: Offset,
    val progress: Animatable<Float, *> = Animatable(0f)
)

// ── Organic Liquid Blob renderer (shared by Backdrop + Glass optical blur) ────

private fun DrawScope.drawV9LiquidBlobs(
    palette: V9Palette,
    canvasSize: Size,
    driftPhase: Float,
    density: Density
) {
    val w = canvasSize.width
    val h = canvasSize.height
    if (w <= 0f || h <= 0f) return

    val sway1X = sin(driftPhase * 2f * PI.toFloat()) * with(density) { 8.dp.toPx() }
    val sway1Y = cos(driftPhase * 2f * PI.toFloat()) * with(density) { 6.dp.toPx() }
    val sway2X = cos(driftPhase * 2f * PI.toFloat() + 1.4f) * with(density) { 10.dp.toPx() }
    val sway2Y = sin(driftPhase * 2f * PI.toFloat() + 0.9f) * with(density) { 8.dp.toPx() }
    val sway3X = sin(driftPhase * 2f * PI.toFloat() + 2.5f) * with(density) { 6.dp.toPx() }
    val sway3Y = cos(driftPhase * 2f * PI.toFloat() + 2.1f) * with(density) { 7.dp.toPx() }

    // Blob 1: top-right sapphire/amber (250x280dp, top -60dp, right -70dp)
    val b1W = with(density) { 250.dp.toPx() }
    val b1H = with(density) { 280.dp.toPx() }
    val b1Left = w - b1W + with(density) { 70.dp.toPx() } + sway1X
    val b1Top = with(density) { -60.dp.toPx() } + sway1Y
    drawOrganicBlob(
        rect = Rect(b1Left, b1Top, b1Left + b1W, b1Top + b1H),
        color = palette.a,
        alpha = 0.80f,
        rotationDeg = -6f
    )

    // Blob 2: mid-left violet/rose (210x230dp, top ~41%, left -90dp, rotate 40deg)
    val b2W = with(density) { 210.dp.toPx() }
    val b2H = with(density) { 230.dp.toPx() }
    val b2Left = with(density) { -90.dp.toPx() } + sway2X
    val b2Top = h * 0.41f + sway2Y
    drawOrganicBlob(
        rect = Rect(b2Left, b2Top, b2Left + b2W, b2Top + b2H),
        color = palette.c,
        alpha = 0.80f,
        rotationDeg = 40f
    )

    // Blob 3: bottom-right aqua/gold (150x150dp, bottom 40dp, right -30dp)
    val b3Size = with(density) { 150.dp.toPx() }
    val b3Left = w - b3Size + with(density) { 30.dp.toPx() } + sway3X
    val b3Top = h - b3Size - with(density) { 40.dp.toPx() } + sway3Y
    drawOrganicBlob(
        rect = Rect(b3Left, b3Top, b3Left + b3Size, b3Top + b3Size),
        color = palette.b,
        alpha = 0.68f,
        rotationDeg = -18f
    )
}

private fun DrawScope.drawOrganicBlob(
    rect: Rect,
    color: Color,
    alpha: Float,
    rotationDeg: Float
) {
    rotate(degrees = rotationDeg, pivot = rect.center) {
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = rect,
                    topLeft = CornerRadius(rect.width * 0.52f, rect.height * 0.48f),
                    topRight = CornerRadius(rect.width * 0.48f, rect.height * 0.52f),
                    bottomRight = CornerRadius(rect.width * 0.55f, rect.height * 0.48f),
                    bottomLeft = CornerRadius(rect.width * 0.45f, rect.height * 0.52f)
                )
            )
        }
        drawPath(path = path, color = color.copy(alpha = alpha))

        // Inner liquid glass highlight (mirrors CSS inset 16px 16px 40px #ffffff45)
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.30f * alpha),
                    Color.Transparent
                ),
                center = Offset(
                    x = rect.left + rect.width * 0.34f,
                    y = rect.top + rect.height * 0.30f
                ),
                radius = rect.maxDimension * 0.58f
            )
        )
        // Deep inner shadow (mirrors inset -20px -24px 50px #0004)
        drawPath(
            path = path,
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.Black.copy(alpha = 0.25f * alpha)
                ),
                center = Offset(
                    x = rect.left + rect.width * 0.28f,
                    y = rect.top + rect.height * 0.24f
                ),
                radius = rect.maxDimension * 0.72f
            )
        )
    }
}

// ── Full-screen Liquid Glass Backdrop with Global Tap Ripples ─────────────────

@Composable
fun V9LiquidGlassBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalV9Palette.current
    val animationsEnabled = LocalAdaptiveConfig.current.animationsEnabled
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val backdropState = remember { V9BackdropState() }

    val driftPhase: Float
    val prismAngle: Float
    if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "v9_backdrop")
        val animatedDrift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "v9_blob_drift"
        )
        val animatedPrism by transition.animateFloat(
            initialValue = 200f,
            targetValue = 560f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "v9_prism_angle"
        )
        driftPhase = animatedDrift
        prismAngle = animatedPrism
    } else {
        driftPhase = 0f
        prismAngle = 200f
    }
    backdropState.driftPhase = driftPhase
    backdropState.prismAngle = prismAngle

    val animatedBg by animateColorAsState(
        targetValue = palette.bg,
        animationSpec = tween(if (animationsEnabled) 420 else 0),
        label = "v9_bg"
    )

    val ripples = remember { mutableStateListOf<WaterRipple>() }
    var nextRippleId by remember { mutableLongStateOf(0L) }

    CompositionLocalProvider(LocalV9BackdropState provides backdropState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(animatedBg)
                .onGloballyPositioned { coords ->
                    backdropState.originInRoot = coords.positionInRoot()
                    backdropState.sizePx = Size(
                        coords.size.width.toFloat(),
                        coords.size.height.toFloat()
                    )
                }
                .pointerInput(animationsEnabled) {
                    if (!animationsEnabled) return@pointerInput
                    awaitPointerEventScope {
                        var wasPressed = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull() ?: continue
                            if (change.pressed && !wasPressed) {
                                wasPressed = true
                                val id = ++nextRippleId
                                val ripple = WaterRipple(id = id, origin = change.position)
                                if (ripples.size >= 5) ripples.removeAt(0)
                                ripples.add(ripple)
                                scope.launch {
                                    ripple.progress.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(650, easing = FastOutSlowInEasing)
                                    )
                                    ripples.remove(ripple)
                                }
                            } else if (!change.pressed) {
                                wasPressed = false
                            }
                        }
                    }
                }
        ) {
            // Layer 1: GPU-blurred liquid glass blobs (matches `.blob { filter: blur(14px); opacity: .8 }`)
            val isLightBlur = LocalAdaptiveConfig.current.glassBlurIntensity == "light"
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(
                        radius = if (isLightBlur) 10.dp else 24.dp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                    )
            ) {
                drawV9LiquidBlobs(
                    palette = palette,
                    canvasSize = size,
                    driftPhase = driftPhase,
                    density = density
                )
            }

            // Layer 2: Screen content
            content()

            // Layer 3: Expanding water ripples on tap (mirrors CSS `.rip`)
            if (ripples.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    ripples.forEach { ripple ->
                        val p = ripple.progress.value
                        val radius = with(density) { (7.dp + 42.dp * p).toPx() }
                        val alpha = (1f - p).coerceIn(0f, 1f)
                        drawCircle(
                            color = palette.b.copy(alpha = 0.28f * alpha),
                            radius = radius,
                            center = ripple.origin,
                            style = Stroke(width = 4.dp.toPx())
                        )
                        drawCircle(
                            color = palette.t1.copy(alpha = 0.85f * alpha),
                            radius = radius,
                            center = ripple.origin,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

// ── Authentic Frosted & Liquid Glass Surface (`.glass`) ───────────────────────

@Composable
fun V9GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = V9PillButtonShape,
    borderWidth: Dp = 1.2.dp,
    animateBorder: Boolean = true,
    bottomGlowColor: Color? = null,
    activeTintColor: Color? = null,
    backdropBlurRadius: Dp = 24.dp,
    contentAlignment: Alignment = Alignment.Center,
    onClick: (() -> Unit)? = null,
    clickEnabled: Boolean = true,
    clickRole: Role = Role.Button,
    pressScale: Float = 0.95f,
    useBackdropBlur: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalV9Palette.current
    val backdropState = LocalV9BackdropState.current
    val adaptiveConfig = LocalAdaptiveConfig.current
    val density = LocalDensity.current
    val isLightBlur = adaptiveConfig.glassBlurIntensity == "light" || !useBackdropBlur

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scaleFactor by animateFloatAsState(
        targetValue = if (onClick != null && isPressed && clickEnabled) pressScale else 1f,
        animationSpec = if (adaptiveConfig.animationsEnabled) {
            spring(dampingRatio = 0.62f, stiffness = 520f)
        } else {
            tween(0)
        },
        label = "v9_glass_press_scale"
    )
    val pressGlowColor by animateColorAsState(
        targetValue = if (onClick != null && isPressed && clickEnabled) {
            palette.b.copy(alpha = 0.18f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(if (adaptiveConfig.animationsEnabled) 120 else 0),
        label = "v9_glass_press_glow"
    )

    var positionInRoot by remember { mutableStateOf(Offset.Zero) }
    var touchPoint by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = modifier
            .scale(scaleFactor)
            .then(
                if (!isLightBlur) {
                    Modifier.onGloballyPositioned { coords ->
                        positionInRoot = coords.positionInRoot()
                    }
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        enabled = clickEnabled,
                        interactionSource = interactionSource,
                        indication = null,
                        role = clickRole,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull() ?: continue
                        touchPoint = if (change.pressed) change.position else null
                    }
                }
            },
        contentAlignment = contentAlignment
    ) {
        // 1. Optical blurred backdrop sampling (skipped in Light blur mode for mid-range smoothness)
        if (!isLightBlur && backdropState != null && backdropState.sizePx.width > 0f) {
            val localOffset = positionInRoot - backdropState.originInRoot
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { clip = true }
                    .blur(radius = backdropBlurRadius, edgeTreatment = BlurredEdgeTreatment.Rectangle)
            ) {
                drawRect(palette.bg)
                translate(left = -localOffset.x, top = -localOffset.y) {
                    drawV9LiquidBlobs(
                        palette = palette,
                        canvasSize = backdropState.sizePx,
                        driftPhase = backdropState.driftPhase,
                        density = density
                    )
                }
            }
        }

        // 2. Frosted translucent glass fill + inner specular highlights + bottom caustic glow
        val effectiveBottomGlow = bottomGlowColor ?: palette.b
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    if (isLightBlur) {
                        // Crisp translucent tinted backing with zero per-card blur cost
                        drawRect(color = palette.bg.copy(alpha = 0.56f))
                    }

                    // Soft frosted surface veil for silky glass clarity
                    drawRect(
                        brush = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = if (isLightBlur) 0.11f else 0.13f),
                            0.46f to Color.White.copy(alpha = 0.025f),
                            1.0f to Color.White.copy(alpha = if (isLightBlur) 0.06f else 0.07f),
                            start = Offset.Zero,
                            end = Offset(size.width * 0.35f, size.height)
                        )
                    )

                    // Optional pressed/active tint (e.g., keypad button press `--a`)
                    if (activeTintColor != null && activeTintColor.alpha > 0f) {
                        drawRect(color = activeTintColor)
                    }

                    // Subtle inner press glow (never bleeds outside clipped shape)
                    if (pressGlowColor.alpha > 0f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    pressGlowColor,
                                    Color.White.copy(alpha = pressGlowColor.alpha * 0.55f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = size.maxDimension * 0.72f
                            )
                        )
                    }

                    // Bottom inner caustic glow (softened for calm eye comfort)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.58f to Color.Transparent,
                            1.0f to effectiveBottomGlow.copy(alpha = 0.20f)
                        )
                    )

                    // Top subtle specular rim
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.12f),
                            0.14f to Color.Transparent
                        )
                    )

                    // Interactive touch reflection (`radial-gradient(150px at --mx --my, #ffffff38, transparent 70%)`)
                    touchPoint?.let { point ->
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.Transparent
                                ),
                                center = point,
                                radius = with(density) { 150.dp.toPx() }
                            ),
                            radius = with(density) { 150.dp.toPx() },
                            center = point
                        )
                    }
                }
        )

        // 3. Content
        content()

        // 4. Conic-gradient prismatic glass rim (`.glass::before`)
        // Reading prismAngle inside DrawScope gives 60fps draw-phase-only rotation
        // with zero extra recompositions, while keeping the outline strictly locked.
        val animationsEnabled = LocalAdaptiveConfig.current.animationsEnabled
        Canvas(modifier = Modifier.matchParentSize()) {
            val angle = if (animateBorder && animationsEnabled && backdropState != null) {
                backdropState.prismAngle
            } else {
                200f
            }
            drawV9RotatingRim(
                shape = shape,
                borderWidth = borderWidth,
                palette = palette,
                angleDeg = angle
            )
        }
    }
}

/**
 * Draws a smoothly rotating conic prismatic glass rim strictly locked to [shape]'s outline.
 * Call inside a DrawScope reading `LocalV9BackdropState.current.prismAngle` for smooth 60fps shimmer.
 */
fun DrawScope.drawV9RotatingRim(
    shape: Shape,
    borderWidth: Dp,
    palette: V9Palette,
    angleDeg: Float,
    alphaScale: Float = 1f
) {
    val strokePx = borderWidth.toPx()
    // Inset slightly beyond half-stroke so `.clip(shape)` never shaves anti-aliased edge pixels.
    val halfStroke = strokePx * 0.56f
    val innerW = (size.width - strokePx * 1.12f).coerceAtLeast(1f)
    val innerH = (size.height - strokePx * 1.12f).coerceAtLeast(1f)
    val cx = size.width / 2f
    val cy = size.height / 2f

    val outline = shape.createOutline(
        size = Size(innerW, innerH),
        layoutDirection = layoutDirection,
        density = this
    )
    val rimPath = Path().apply {
        when (outline) {
            is Outline.Rounded -> addRoundRect(outline.roundRect)
            is Outline.Generic -> addPath(outline.path)
            is Outline.Rectangle -> addRect(outline.rect)
        }
    }

    // Feathered crystal sheen stops (calm peak highlight, gentle bridges, no harsh zero-alpha jumps)
    val colorStops = intArrayOf(
        Color.White.copy(alpha = (0.56f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        palette.b.copy(alpha = (0.58f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        palette.a.copy(alpha = (0.28f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        Color.White.copy(alpha = (0.06f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        palette.a.copy(alpha = (0.16f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        palette.c.copy(alpha = (0.52f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        Color.White.copy(alpha = (0.42f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        palette.b.copy(alpha = (0.10f * alphaScale).coerceIn(0f, 1f)).toArgb(),
        Color.White.copy(alpha = (0.56f * alphaScale).coerceIn(0f, 1f)).toArgb()
    )
    val positions = floatArrayOf(0.00f, 0.13f, 0.25f, 0.39f, 0.50f, 0.62f, 0.74f, 0.87f, 1.00f)

    val sweepBrush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val shader = AndroidSweepGradient(cx - halfStroke, cy - halfStroke, colorStops, positions)
            val matrix = Matrix()
            // CSS conic-gradient starts at top (-90deg); rotate gently by angleDeg.
            matrix.setRotate(angleDeg - 90f, cx - halfStroke, cy - halfStroke)
            shader.setLocalMatrix(matrix)
            return shader
        }
    }

    translate(left = halfStroke, top = halfStroke) {
        drawPath(
            path = rimPath,
            brush = sweepBrush,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

// ── Gradient Text matching `h1, h2, h3` CSS gradient clip ─────────────────────

@Composable
fun V9GradientText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 24.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    fontFamily: FontFamily = V9Fonts.ReemKufi,
    letterSpacing: TextUnit = 0.sp,
    lineHeight: TextUnit = TextUnit.Unspecified,
    textAlign: TextAlign = TextAlign.Center,
    glowColor: Color? = null
) {
    val palette = LocalV9Palette.current
    val gradientBrush = remember(palette) {
        Brush.linearGradient(
            0.18f to palette.t1,
            0.84f to palette.t2
        )
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (glowColor != null) {
            Text(
                text = text,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                    fontSize = fontSize,
                    letterSpacing = letterSpacing,
                    lineHeight = lineHeight,
                    color = glowColor.copy(alpha = 0.42f)
                ),
                textAlign = textAlign,
                modifier = Modifier.blur(12.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
            )
        }
        Text(
            text = text,
            style = LocalTextStyle.current.copy(
                fontFamily = fontFamily,
                fontWeight = fontWeight,
                fontSize = fontSize,
                letterSpacing = letterSpacing,
                lineHeight = lineHeight,
                brush = gradientBrush
            ),
            textAlign = textAlign
        )
    }
}

// ── Full-Width Liquid Glass Primary CTA Button (`.go.glass`) ──────────────────

@Composable
fun V9GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val palette = LocalV9Palette.current
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "v9_go_scale"
    )
    val pressTint by animateColorAsState(
        targetValue = if (isPressed && enabled) palette.a.copy(alpha = 0.30f) else Color.Transparent,
        animationSpec = tween(140),
        label = "v9_go_tint"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .scale(scale)
            .drawBehind {
                // Soft outer bloom (`0 0 30px -8px var(--b)`)
                if (enabled) {
                    drawRoundRect(
                        color = palette.b.copy(alpha = 0.18f),
                        topLeft = Offset(-4.dp.toPx(), 4.dp.toPx()),
                        size = Size(size.width + 8.dp.toPx(), size.height),
                        cornerRadius = CornerRadius(34.dp.toPx())
                    )
                }
            }
    ) {
        V9GlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(V9PillButtonShape)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                ),
            shape = V9PillButtonShape,
            borderWidth = 1.25.dp,
            bottomGlowColor = palette.a,
            activeTintColor = pressTint
        ) {
            Text(
                text = text,
                color = if (enabled) palette.ink else palette.soft.copy(alpha = 0.5f),
                fontFamily = V9Fonts.Alexandria,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
        }
    }
}

// ── Theme Switch Drop Button (clean layered-glass icon matching all icons) ────

@Composable
fun V9HueOrbButton(
    themeKey: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescriptionText: String = "تبديل اللون"
) {
    val haptic = LocalHapticFeedback.current
    val nextPalette = remember(themeKey) {
        V9Palette.forThemeKey(V9Palette.nextThemeKey(themeKey))
    }

    V9GlassSurface(
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = contentDescriptionText },
        shape = V9DropShape,
        borderWidth = 1.1.dp,
        bottomGlowColor = nextPalette.b,
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onToggle()
        },
        pressScale = 0.95f
    ) {
        V9GlassIcon(
            type = V9IconType.THEME,
            size = 24.dp,
            strokeWidth = 2.0f
        )
    }
}

@Composable
fun V9HueOrbButton(
    isAmber: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescriptionText: String = "تبديل اللون"
) {
    V9HueOrbButton(
        themeKey = if (isAmber) "amber" else "blue",
        onToggle = onToggle,
        modifier = modifier,
        contentDescriptionText = contentDescriptionText
    )
}

// ── Water Flood Unlock Wave (`#flood.run`) ────────────────────────────────────

@Composable
fun V9UnlockFloodOverlay(
    trigger: Boolean,
    onMidpoint: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalV9Palette.current
    val progress = remember { Animatable(0f) }

    LaunchedEffect(trigger) {
        if (!trigger) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        var midpointFired = false
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = 1150,
                easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
            )
        ) {
            if (!midpointFired && value >= 0.49f) {
                midpointFired = true
                onMidpoint()
            }
        }
        if (!midpointFired) onMidpoint()
        onComplete()
    }

    if (progress.value <= 0f || progress.value >= 1f) return

    Canvas(modifier = modifier.fillMaxSize()) {
        val p = progress.value
        val w = size.width
        val h = size.height
        val waveHeight = h * 1.38f

        // Matches CSS keyframes: 0% -> top:100%, 50% -> top:-14%, 100% -> top:-160%
        val topY = if (p <= 0.5f) {
            val t = p / 0.5f
            h + (-h * 0.14f - h) * t
        } else {
            val t = (p - 0.5f) / 0.5f
            -h * 0.14f + (-h * 1.60f + h * 0.14f) * t
        }

        val leftX = -w * 0.30f
        val rightX = w * 1.30f
        val crestOffset = sin(p * PI.toFloat() * 3f) * 18.dp.toPx()

        val wavePath = Path().apply {
            moveTo(leftX, topY + 60.dp.toPx())
            cubicTo(
                w * 0.10f, topY - 40.dp.toPx() + crestOffset,
                w * 0.65f, topY + 80.dp.toPx() - crestOffset,
                rightX, topY + 25.dp.toPx()
            )
            lineTo(rightX, topY + waveHeight)
            lineTo(leftX, topY + waveHeight)
            close()
        }

        drawPath(
            path = wavePath,
            brush = Brush.verticalGradient(
                0.00f to palette.b,
                0.45f to palette.a,
                1.00f to palette.c,
                startY = topY,
                endY = topY + waveHeight
            )
        )

        // Luminous top crest foam highlight (`inset 0 3px 6px #fffa`)
        val crestPath = Path().apply {
            moveTo(leftX, topY + 60.dp.toPx())
            cubicTo(
                w * 0.10f, topY - 40.dp.toPx() + crestOffset,
                w * 0.65f, topY + 80.dp.toPx() - crestOffset,
                rightX, topY + 25.dp.toPx()
            )
        }
        drawPath(
            path = crestPath,
            color = Color.White.copy(alpha = 0.72f),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
