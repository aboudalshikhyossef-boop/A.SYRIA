package com.example.ui.design.system

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AyriaNativeDesignSystemTest {

    @Test
    fun cobaltPaletteMatchesHtmlRootVariables() {
        val palette = AyriaPalette.Cobalt
        assertEquals(Color(0xFF070D2B), palette.background)
        assertEquals(Color(0xFF2F6BFF), palette.accentA)
        assertEquals(Color(0xFF35E0D0), palette.accentB)
        assertEquals(Color(0xFF7A3DF0), palette.accentC)
        assertEquals(Color(0xFFD6EBFF), palette.ink)
        assertEquals(Color(0xFF9FB8E3), palette.soft)
        assertEquals(Color(0xFFEEFAFF), palette.titlePrimary)
        assertEquals(Color(0xFF74D6F2), palette.titleSecondary)
    }

    @Test
    fun amberPaletteMatchesHtmlClassVariables() {
        val palette = AyriaPalette.Amber
        assertEquals(Color(0xFF1A0D08), palette.background)
        assertEquals(Color(0xFFE8892B), palette.accentA)
        assertEquals(Color(0xFFFFD58A), palette.accentB)
        assertEquals(Color(0xFFA8324A), palette.accentC)
        assertEquals(Color(0xFFFFE7C6), palette.ink)
        assertEquals(Color(0xFFD9BB98), palette.soft)
        assertEquals(Color(0xFFFFF3DC), palette.titlePrimary)
        assertEquals(Color(0xFFF2B35E), palette.titleSecondary)
    }

    @Test
    fun glassAndMotionTokensFollowCssMeasurements() {
        assertEquals(20f, AyriaGlassTokens.blurRadius.value, 0f)
        assertEquals(1.70f, AyriaGlassTokens.saturationTarget, 0f)
        assertEquals(46f, AyriaRadiusTokens.phone.value, 0f)
        assertEquals(32f, AyriaRadiusTokens.row.value, 0f)
        assertEquals(30f, AyriaRadiusTokens.scan.value, 0f)
        assertEquals(22f, AyriaRadiusTokens.well.value, 0f)
        assertEquals(110, AyriaDurationTokens.pressMillis)
        assertEquals(550, AyriaDurationTokens.dialTransitionMillis)
        assertEquals(1150, AyriaDurationTokens.floodTransitionMillis)
        assertTrue(AyriaHostLayoutTokens.homeBottomReserve.value > AyriaHostLayoutTokens.homeTop.value)
    }
}
