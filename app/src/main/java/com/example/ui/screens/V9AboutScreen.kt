package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.asyria.v4.BuildConfig
import com.example.adaptive.LocalAdaptiveConfig
import com.example.ui.brand.AyriaColors
import com.example.ui.v9.LocalV9ThemeController
import com.example.ui.v9.V9HeroCard
import com.example.ui.v9.V9IconType
import com.example.ui.v9.V9PageRowCard
import com.example.ui.v9.V9PageScaffold
import com.example.ui.v9.V9Palette

@Composable
fun V9AboutScreen(
    isArabic: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val uiConfig = LocalAdaptiveConfig.current
    val themeController = LocalV9ThemeController.current
    var localThemeKey by remember(context) { mutableStateOf(V9ThemePrefs.getThemeKey(context)) }
    val activeThemeKey = if (themeController != null) {
        if (uiConfig.autoVisualTheme) uiConfig.resolvedVisualTheme() else uiConfig.visualTheme
    } else {
        localThemeKey
    }
    val themeName = V9Palette.displayName(activeThemeKey, isArabic)

    V9PageScaffold(
        title = if (isArabic) "حول التطبيق" else "About App",
        subtitle = "A.SYRIA",
        isArabic = isArabic,
        onBack = onBack,
        testTag = "v9_about_screen",
        themeKeyOverride = activeThemeKey,
        onToggleTheme = {
            val nextKey = V9Palette.nextThemeKey(activeThemeKey)
            localThemeKey = nextKey
            if (themeController != null) {
                themeController(nextKey)
            } else {
                V9ThemePrefs.setThemeKey(context, nextKey)
                AyriaColors.selectTheme(nextKey)
            }
        }
    ) {
        item(key = "about_hero") {
            V9HeroCard(
                icon = V9IconType.SHIELD,
                title = "A.SYRIA",
                subtitle = if (isArabic) "السيادة الرقمية" else "Digital Sovereignty",
                description = if (isArabic) {
                    "جسر بين الوعي السيبراني والحكمة الروحية."
                } else {
                    "A bridge between cyber-awareness and spiritual wisdom."
                }
            )
        }
        item(key = "about_version") {
            V9PageRowCard(
                icon = V9IconType.INFO,
                title = if (isArabic) "الإصدار" else "Version",
                subtitle = if (isArabic) {
                    "v${BuildConfig.VERSION_NAME} (بناء ${BuildConfig.VERSION_CODE})"
                } else {
                    "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                }
            )
        }
        item(key = "about_author") {
            V9PageRowCard(
                icon = V9IconType.SPARK,
                title = if (isArabic) "التصميم والهندسة" else "Designed & Engineered by",
                subtitle = "ABOUDA.AL.SHEKH.YOSSEF"
            )
        }
        item(key = "about_cipher") {
            V9PageRowCard(
                icon = V9IconType.LOCK,
                title = if (isArabic) "حماية ملفات الخزنة" else "Vault File Protection",
                subtitle = if (isArabic) "تشفير محلي للملفات داخل جهازك" else "Encrypted locally on your device"
            )
        }
        item(key = "about_privacy") {
            V9PageRowCard(
                icon = V9IconType.VAULT,
                title = if (isArabic) "الخصوصية المحلية" else "Local Privacy",
                subtitle = if (isArabic) {
                    "بياناتك المحلية وإعدادات القفل تبقى على جهازك"
                } else {
                    "Your local data and lock settings remain on device"
                }
            )
        }
        item(key = "about_theme") {
            V9PageRowCard(
                icon = V9IconType.GLOBE,
                title = if (isArabic) "اللغة والمظهر" else "Language & Theme",
                subtitle = if (isArabic) "العربية · $themeName" else "English · $themeName"
            )
        }
    }
}
