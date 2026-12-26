package com.example.ui.design.gallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.design.GlassButton
import com.example.ui.design.GlassCard
import com.example.ui.design.GlassSurface
import com.example.ui.design.ayriaPressable
import com.example.ui.design.system.AyriaDesignSystem
import com.example.ui.design.system.AyriaLiquidBackground
import com.example.ui.design.system.AyriaPalette
import com.example.ui.design.system.AyriaRadiusTokens
import com.example.ui.design.system.ayriaBodySmallStyle
import com.example.ui.design.system.ayriaBodyStyle
import com.example.ui.design.system.ayriaDisplayStyle
import com.example.ui.design.system.ayriaLabelStyle
import com.example.ui.design.system.ayriaRowTitleStyle
import com.example.ui.design.system.ayriaSectionTitleStyle

/** Debug-only activity. It is not registered in the release manifest. */
class AyriaDesignGalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AyriaDesignGalleryScreen()
        }
    }
}

@Composable
private fun AyriaDesignGalleryScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF03050F))
            .verticalScroll(rememberScrollState())
    ) {
        PaletteGallery(palette = AyriaPalette.Cobalt)
        PaletteGallery(palette = AyriaPalette.Amber)
    }
}

@Composable
private fun PaletteGallery(palette: AyriaPalette) {
    AyriaDesignSystem(palette = palette) {
        AyriaLiquidBackground(
            modifier = Modifier
                .fillMaxWidth()
                .height(840.dp),
            palette = palette
        ) { hazeState ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "A.SYRIA · ${palette.name.uppercase()}",
                    color = palette.titlePrimary,
                    style = ayriaDisplayStyle()
                )
                Text(
                    text = "Native Compose design system",
                    color = palette.titleSecondary,
                    style = ayriaBodyStyle()
                )

                GlassCard(
                    hazeState = hazeState,
                    modifier = Modifier.fillMaxWidth(),
                    palette = palette
                ) {
                    Text(
                        text = "GlassCard",
                        color = palette.titlePrimary,
                        style = ayriaSectionTitleStyle()
                    )
                    Text(
                        text = "A real backdrop blur sampled from the liquid background.",
                        color = palette.ink,
                        style = ayriaBodyStyle()
                    )
                    Text(
                        text = "Alexandria Light · 13sp",
                        color = palette.soft,
                        style = ayriaBodySmallStyle()
                    )
                }

                GlassSurface(
                    hazeState = hazeState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(126.dp),
                    palette = palette,
                    shape = AyriaRadiusTokens.arch
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "GlassSurface",
                            color = palette.titlePrimary,
                            style = ayriaSectionTitleStyle()
                        )
                        Text(
                            text = "Two inset highlights · inner accent glow",
                            color = palette.soft,
                            style = ayriaBodySmallStyle()
                        )
                    }
                }

                GlassButton(
                    hazeState = hazeState,
                    onClick = { },
                    modifier = Modifier.fillMaxWidth(),
                    palette = palette,
                    hapticFeedbackEnabled = true
                ) {
                    Text(
                        text = "GlassButton · tap to press",
                        color = palette.titlePrimary,
                        style = ayriaLabelStyle()
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Alexandria 300",
                        modifier = Modifier
                            .weight(1f)
                            .ayriaPressable(onClick = { }, hapticFeedbackEnabled = false)
                            .background(
                                palette.accentA.copy(alpha = 0.22f),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(14.dp),
                        color = palette.ink,
                        style = ayriaBodyStyle()
                    )
                    Text(
                        text = "Alexandria 700",
                        modifier = Modifier
                            .weight(1f)
                            .ayriaPressable(onClick = { }, hapticFeedbackEnabled = false)
                            .background(
                                palette.accentC.copy(alpha = 0.22f),
                                RoundedCornerShape(22.dp)
                            )
                            .padding(14.dp),
                        color = palette.ink,
                        style = ayriaLabelStyle()
                    )
                }

                Text(
                    text = "Reem Kufi 500 / 700",
                    color = palette.titlePrimary,
                    style = ayriaSectionTitleStyle()
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ink · Soft · T1 · T2",
                    color = palette.ink,
                    style = ayriaRowTitleStyle()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Swatch("ink", palette.ink, Modifier.weight(1f))
                    Swatch("soft", palette.soft, Modifier.weight(1f))
                    Swatch("t1", palette.titlePrimary, Modifier.weight(1f))
                    Swatch("t2", palette.titleSecondary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun Swatch(label: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(color.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
            .padding(9.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .background(color, RoundedCornerShape(8.dp))
        )
        Text(
            text = label,
            modifier = Modifier.padding(top = 6.dp),
            color = color,
            fontSize = 10.sp
        )
    }
}
