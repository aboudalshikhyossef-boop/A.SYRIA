package com.example.ui.screens

import android.content.Context

internal object HtmlThemePrefs {
    private const val PREFS_NAME = "html_ui_theme"
    private const val KEY_IS_AMBER = "is_amber"
    private const val COBALT_BG = 0xFF070D2B.toInt()
    private const val AMBER_BG = 0xFF1A0D08.toInt()

    fun isAmber(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_AMBER, false)

    fun setAmber(context: Context, isAmber: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IS_AMBER, isAmber)
            .apply()
    }

    fun backgroundColor(isAmber: Boolean): Int = if (isAmber) AMBER_BG else COBALT_BG

    fun applyThemeJs(isAmber: Boolean): String =
        "window.__setTheme && window.__setTheme($isAmber);"
}
