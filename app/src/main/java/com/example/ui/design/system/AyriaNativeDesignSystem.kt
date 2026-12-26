package com.example.ui.design.system

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState

/**
 * The two CSS palettes from index.html. CSS #RRGGBB values are represented here
 * as Compose ARGB colors (0xFFRRGGBB).
 */
@Immutable
data class AyriaPalette(
    val name: String,
    val background: Color,
    val accentA: Color,
    val accentB: Color,
    val accentC: Color,
    val ink: Color,
    val soft: Color,
    val titlePrimary: Color,
    val titleSecondary: Color
) {
    // Direct CSS variable aliases make audits against :root and .amber literal.
    val bg: Color get() = background
    val a: Color get() = accentA
    val b: Color get() = accentB
    val c: Color get() = accentC
    val t1: Color get() = titlePrimary
    val t2: Color get() = titleSecondary

    companion object {
        val Cobalt = AyriaPalette(
            name = "Cobalt",
            background = Color(0xFF070D2B),
            accentA = Color(0xFF2F6BFF),
            accentB = Color(0xFF35E0D0),
            accentC = Color(0xFF7A3DF0),
            ink = Color(0xFFD6EBFF),
            soft = Color(0xFF9FB8E3),
            titlePrimary = Color(0xFFEEFAFF),
            titleSecondary = Color(0xFF74D6F2)
        )

        val Amber = AyriaPalette(
            name = "Amber",
            background = Color(0xFF1A0D08),
            accentA = Color(0xFFE8892B),
            accentB = Color(0xFFFFD58A),
            accentC = Color(0xFFA8324A),
            ink = Color(0xFFFFE7C6),
            soft = Color(0xFFD9BB98),
            titlePrimary = Color(0xFFFFF3DC),
            titleSecondary = Color(0xFFF2B35E)
        )
    }
}

/** Exact local font families bundled beside index.html. */
@Immutable
data class AyriaFontFamilies(
    val alexandria: FontFamily,
    val reemKufi: FontFamily
)

val LocalAyriaPalette = staticCompositionLocalOf { AyriaPalette.Cobalt }
val LocalAyriaFonts = staticCompositionLocalOf<AyriaFontFamilies> {
    error("AyriaDesignSystem must provide the bundled font families.")
}
val LocalAyriaHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Installs only A.SYRIA-native composition locals. It deliberately does not change
 * MaterialTheme, AyriaColors, or any existing screen's typography or palette.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun AyriaDesignSystem(
    palette: AyriaPalette = AyriaPalette.Cobalt,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val fonts = remember(context) { loadAyriaFonts(context) }
    CompositionLocalProvider(
        LocalAyriaPalette provides palette,
        LocalAyriaFonts provides fonts,
        content = content
    )
}

@OptIn(ExperimentalTextApi::class)
private fun loadAyriaFonts(context: Context): AyriaFontFamilies {
    val assets = context.assets
    val alexandria = FontFamily(
        Font(assets, "ui/fonts/alexandria_300.ttf", FontWeight.Light),
        Font(assets, "ui/fonts/alexandria_500.ttf", FontWeight.Medium),
        Font(assets, "ui/fonts/alexandria_700.ttf", FontWeight.Bold)
    )
    val reemKufi = FontFamily(
        Font(assets, "ui/fonts/reem_kufi_500.ttf", FontWeight.Medium),
        Font(assets, "ui/fonts/reem_kufi_700.ttf", FontWeight.Bold)
    )
    return AyriaFontFamilies(alexandria = alexandria, reemKufi = reemKufi)
}

/** CSS-derived typography roles. Sizes correspond to the HTML host in CSS px/dp. */
object AyriaTypographyTokens {
    val body = TextStyle(
        fontWeight = FontWeight.Light,
        fontSize = 13.sp,
        lineHeight = 23.4.sp
    )
    val bodySmall = TextStyle(
        fontWeight = FontWeight.Light,
        fontSize = 11.sp,
        lineHeight = 17.6.sp
    )
    val label = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp
    )
    val rowTitle = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 22.sp
    )
    val sectionTitle = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 38.4.sp
    )
    val display = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 64.sp
    )
}

@Composable
fun ayriaBodyStyle(): TextStyle =
    AyriaTypographyTokens.body.copy(fontFamily = LocalAyriaFonts.current.alexandria)

@Composable
fun ayriaBodySmallStyle(): TextStyle =
    AyriaTypographyTokens.bodySmall.copy(fontFamily = LocalAyriaFonts.current.alexandria)

@Composable
fun ayriaLabelStyle(): TextStyle =
    AyriaTypographyTokens.label.copy(fontFamily = LocalAyriaFonts.current.alexandria)

@Composable
fun ayriaRowTitleStyle(): TextStyle =
    AyriaTypographyTokens.rowTitle.copy(fontFamily = LocalAyriaFonts.current.alexandria)

@Composable
fun ayriaSectionTitleStyle(): TextStyle =
    AyriaTypographyTokens.sectionTitle.copy(fontFamily = LocalAyriaFonts.current.reemKufi)

@Composable
fun ayriaDisplayStyle(): TextStyle =
    AyriaTypographyTokens.display.copy(fontFamily = LocalAyriaFonts.current.reemKufi)

/** Shared spacing from the existing HTML layout and android-host-overrides. */
object AyriaSpacingTokens {
    val xxs = 4.dp
    val xs = 6.dp
    val sm = 8.dp
    val row = 12.dp
    val md = 16.dp
    val pageHorizontal = 18.dp
    val pageHorizontalLarge = 22.dp
    val lg = 24.dp
    val xl = 30.dp
    val section = 34.dp
    val contentBottom = 28.dp
    val homeBottomReserve = 180.dp
}

/** Radii are taken from the HTML controls and surfaces rather than the legacy kit. */
object AyriaRadiusTokens {
    val phone = 46.dp
    val card = RoundedCornerShape(32.dp)
    val cardRadius = 32.dp
    val row = 32.dp
    val niche = 40.dp
    val scan = 30.dp
    val field = 28.dp
    val well = 22.dp
    val iconDrop: Shape = GenericShape { size, _ ->
        moveTo(size.width * 0.50f, 0f)
        cubicTo(size.width * 0.80f, 0f, size.width, size.height * 0.19f, size.width, size.height * 0.48f)
        cubicTo(size.width, size.height * 0.78f, size.width * 0.73f, size.height, size.width * 0.50f, size.height)
        cubicTo(size.width * 0.25f, size.height, 0f, size.height * 0.76f, 0f, size.height * 0.48f)
        cubicTo(0f, size.height * 0.21f, size.width * 0.16f, 0f, size.width * 0.50f, 0f)
        close()
    }
    val pill = CircleShape
    val arch: Shape = RoundedCornerShape(
        topStart = 999.dp,
        topEnd = 999.dp,
        bottomEnd = 44.dp,
        bottomStart = 44.dp
    )
}

/**
 * Android host layout offsets from the override block. Insets themselves are
 * supplied at runtime by WindowInsets; these are the CSS base offsets.
 */
object AyriaHostLayoutTokens {
    val screenHorizontal = 22.dp
    val screenTop = 34.dp
    val screenBottom = 22.dp
    val homeHorizontal = 18.dp
    val homeTop = 30.dp
    val pageTop = 30.dp
    val pageBottom = 28.dp
    val homeBottomReserve = 180.dp
}

/** Durations from the HTML transitions, kept centralized for native components. */

object AyriaDurationTokens {
    const val pressMillis = 110
    const val releaseMillis = 180
    const val shortTransitionMillis = 300
    const val dialTransitionMillis = 550
    const val waterTransitionMillis = 1200
    const val floodTransitionMillis = 1150
}

/** Elevations are the Compose approximation of the CSS soft drop shadows. */
object AyriaElevationTokens {
    val glass = 20.dp
    val glassSubtle = 12.dp
    val glassRaised = 24.dp
}

/** CSS blur is 20px. Haze receives the matching 20dp radius; see gallery for tuning. */
object AyriaGlassTokens {
    val blurRadius = 20.dp
    const val saturationTarget = 1.70f
    const val topHighlightAlpha = 0x55 / 255f
    const val bottomHighlightAlpha = 0x25 / 255f
    const val gradientTopAlpha = 0x24 / 255f
    const val gradientMiddleAlpha = 0x08 / 255f
    const val gradientBottomAlpha = 0x14 / 255f
    const val innerGlowAlpha = 0.26f
    const val dropShadowAlpha = 0xBB / 255f
}
