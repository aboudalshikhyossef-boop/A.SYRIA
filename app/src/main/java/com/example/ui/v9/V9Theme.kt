package com.example.ui.v9

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import com.asyria.v4.R
import com.example.adaptive.LocalAdaptiveConfig

/**
 * Exact color tokens from the A.SYRIA v9 Frosted & Liquid Glass design system.
 * Supports Cobalt (default), Amber, and Emerald Night palettes seamlessly.
 */
@Immutable
data class V9Palette(
    val themeKey: String,
    val isAmber: Boolean,
    val bg: Color,
    val a: Color,
    val b: Color,
    val c: Color,
    val ink: Color,
    val soft: Color,
    val t1: Color,
    val t2: Color
) {
    companion object {
        val Cobalt = V9Palette(
            themeKey = "blue",
            isAmber = false,
            bg = Color(0xFF070D2B),
            a = Color(0xFF2F6BFF),
            b = Color(0xFF35E0D0),
            c = Color(0xFF7A3DF0),
            ink = Color(0xFFD6EBFF),
            soft = Color(0xFF9FB8E3),
            t1 = Color(0xFFEEFAFF),
            t2 = Color(0xFF74D6F2)
        )

        val Amber = V9Palette(
            themeKey = "amber",
            isAmber = true,
            bg = Color(0xFF1A0D08),
            a = Color(0xFFE8892B),
            b = Color(0xFFFFD58A),
            c = Color(0xFFA8324A),
            ink = Color(0xFFFFE7C6),
            soft = Color(0xFFD9BB98),
            t1 = Color(0xFFFFF3DC),
            t2 = Color(0xFFF2B35E)
        )

        val Emerald = V9Palette(
            themeKey = "emerald",
            isAmber = false,
            bg = Color(0xFF061A16),
            a = Color(0xFF149674),
            b = Color(0xFF56E6B8),
            c = Color(0xFF1B6B7A),
            ink = Color(0xFFD8F7EE),
            soft = Color(0xFF93C9BB),
            t1 = Color(0xFFEEFFF9),
            t2 = Color(0xFF6CE2C1)
        )

        fun forTheme(isAmber: Boolean): V9Palette = if (isAmber) Amber else Cobalt

        fun forThemeKey(themeKey: String?): V9Palette = when (themeKey?.lowercase()) {
            "amber" -> Amber
            "emerald" -> Emerald
            else -> Cobalt
        }

        fun nextThemeKey(current: String?): String = when (current?.lowercase()) {
            "amber" -> "emerald"
            "emerald" -> "blue"
            else -> "amber"
        }

        fun displayName(themeKey: String?, isArabic: Boolean): String = when (themeKey?.lowercase()) {
            "amber" -> if (isArabic) "العنبر" else "Amber"
            "emerald" -> if (isArabic) "الزمرد الليلي" else "Emerald Night"
            else -> if (isArabic) "الكوبالت" else "Cobalt"
        }
    }
}

/**
 * Bundled Google Fonts matching `a_syria_v9_93e1619c.html`.
 */
object V9Fonts {
    val Alexandria = FontFamily(
        Font(R.font.alexandria_300, FontWeight.Light),
        Font(R.font.alexandria_500, FontWeight.Normal),
        Font(R.font.alexandria_500, FontWeight.Medium),
        Font(R.font.alexandria_700, FontWeight.SemiBold),
        Font(R.font.alexandria_700, FontWeight.Bold)
    )

    val ReemKufi = FontFamily(
        Font(R.font.reem_kufi_500, FontWeight.Normal),
        Font(R.font.reem_kufi_500, FontWeight.Medium),
        Font(R.font.reem_kufi_700, FontWeight.SemiBold),
        Font(R.font.reem_kufi_700, FontWeight.Bold)
    )
}

/**
 * Tracks the root backdrop bounds and slow ambient blob drift so every
 * [V9GlassSurface] can optically sample and blur the exact region behind it.
 */
@Stable
class V9BackdropState {
    var originInRoot by mutableStateOf(Offset.Zero)
    var sizePx by mutableStateOf(Size.Zero)
    var driftPhase by mutableStateOf(0f)
    var prismAngle by mutableStateOf(200f)
}

val LocalV9Palette = compositionLocalOf { V9Palette.Cobalt }
val LocalV9BackdropState = compositionLocalOf<V9BackdropState?> { null }
val LocalV9ThemeController = compositionLocalOf<((String) -> Unit)?> { null }
private val LocalV9FontScaleApplied = compositionLocalOf { false }

@Composable
fun ProvideV9Theme(
    themeKey: String,
    content: @Composable () -> Unit
) {
    val config = LocalAdaptiveConfig.current
    val baseDensity = LocalDensity.current
    val alreadyScaled = LocalV9FontScaleApplied.current

    val palette = remember(themeKey) { V9Palette.forThemeKey(themeKey) }
    val scaleFactor = (config.fontSize / 14f).coerceIn(0.82f, 1.45f)
    val effectiveDensity = remember(baseDensity, scaleFactor, alreadyScaled) {
        if (alreadyScaled) {
            baseDensity
        } else {
            Density(baseDensity.density, baseDensity.fontScale * scaleFactor)
        }
    }

    CompositionLocalProvider(
        LocalV9Palette provides palette,
        LocalDensity provides effectiveDensity,
        LocalV9FontScaleApplied provides true
    ) {
        content()
    }
}

@Composable
fun ProvideV9Theme(
    isAmber: Boolean,
    content: @Composable () -> Unit
) {
    ProvideV9Theme(themeKey = if (isAmber) "amber" else "blue", content = content)
}
