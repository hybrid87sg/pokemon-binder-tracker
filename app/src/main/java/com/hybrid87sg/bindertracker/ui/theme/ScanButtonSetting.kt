package com.hybrid87sg.bindertracker.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the Poké Ball shutter on the scan screens looks. */
enum class ScanButtonStyle(val label: String) { Classic("Classic red"), AppColour("App colour"), Outline("White outline") }

/**
 * Me > Appearance > Scan button (Ril, 2026-12-16): the look of the Poké Ball
 * you tap to take the photo. This phone's own choice (like the theme).
 */
object ScanButtonSetting {
    private const val FILE = "settings"
    private const val STYLE = "scan_button_style"

    var style by mutableStateOf(ScanButtonStyle.Classic)
        private set

    /** Reads the saved choice. Called once when the app opens. */
    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        style = ScanButtonStyle.entries.firstOrNull { it.name == prefs.getString(STYLE, null) } ?: ScanButtonStyle.Classic
    }

    fun setStyle(context: Context, value: ScanButtonStyle) {
        style = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(STYLE, value.name).apply()
    }
}
