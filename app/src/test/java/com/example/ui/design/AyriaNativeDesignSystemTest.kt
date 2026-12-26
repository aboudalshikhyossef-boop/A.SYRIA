package com.example.ui.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class AyriaNativeDesignSystemTest {
    @Test
    fun cobaltPaletteMatchesHtmlSourceOfTruth() {
        val palette = AyriaNativePalettes.cobalt

        assertEquals(Color(0xFF070D2B).value, palette.background.value)
        assertEquals(Color(0xFF2F6BFF).value, palette.accent.value)
        assertEquals(Color(0xFF35E0D0).value, palette.secondaryAccent.value)
        assertEquals(Color(0xFF7A3DF0).value, palette.tertiaryAccent.value)
        assertEquals(Color(0xFFD6EBFF).value, palette.ink.value)
        assertEquals(Color(0xFF9FB8E3).value, palette.soft.value)
        assertEquals(Color(0xFFEEFAFF).value, palette.t1.value)
        assertEquals(Color(0xFF74D6F2).value, palette.t2.value)
    }

    @Test
    fun amberPaletteMatchesHtmlSourceOfTruth() {
        val palette = AyriaNativePalettes.amber

        assertEquals(Color(0xFF1A0D08).value, palette.background.value)
        assertEquals(Color(0xFFE8892B).value, palette.accent.value)
        assertEquals(Color(0xFFFFD58A).value, palette.secondaryAccent.value)
        assertEquals(Color(0xFFA8324A).value, palette.tertiaryAccent.value)
        assertEquals(Color(0xFFFFE7C6).value, palette.ink.value)
        assertEquals(Color(0xFFD9BB98).value, palette.soft.value)
        assertEquals(Color(0xFFFFF3DC).value, palette.t1.value)
        assertEquals(Color(0xFFF2B35E).value, palette.t2.value)
    }

    @Test
    fun nativeTokensPreserveHtmlMotionAndGlassValues() {
        assertEquals(300, AyriaNativeTokens.Motion.selectionMillis)
        assertEquals(20f, AyriaNativeTokens.Glass.blurRadius.value, 0f)
        assertEquals(1.70f, AyriaNativeTokens.Glass.saturation, 0f)
        assertEquals(0.333f, AyriaNativeTokens.Glass.topHighlightAlpha, 0f)
        assertEquals(0.145f, AyriaNativeTokens.Glass.bottomHighlightAlpha, 0f)
        assertEquals(0.28f, AyriaNativeTokens.Glass.bottomGlowAlpha, 0f)
    }
}
