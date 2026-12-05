package com.hybrid87sg.bindertracker.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the name and number under each binder card look: no tag, one tag for both lines, or a tag per line. */
enum class NameTagStyle(val label: String) { Off("Off"), Both("One tag"), Each("Per line") }

/** How strong the tag's tint of the app colour is. */
enum class NameTagStrength(val label: String, val alpha: Float) { Light("Light", 0.10f), Medium("Medium", 0.18f), Strong("Strong", 0.28f) }

/**
 * Me > Appearance > Name tags: a soft tint of the app colour behind each
 * card's name and number on binder pages. This phone's own choice (like the
 * theme). Ril's pick, one tag for both lines at Strong, is the default.
 */
object NameTagSetting {
    private const val FILE = "settings"
    private const val STYLE = "name_tag_style"
    private const val STRENGTH = "name_tag_strength"

    var style by mutableStateOf(NameTagStyle.Both)
        private set
    var strength by mutableStateOf(NameTagStrength.Strong)
        private set

    /** Reads the saved choice. Called once when the app opens. */
    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        style = NameTagStyle.entries.firstOrNull { it.name == prefs.getString(STYLE, null) } ?: NameTagStyle.Both
        strength = NameTagStrength.entries.firstOrNull { it.name == prefs.getString(STRENGTH, null) } ?: NameTagStrength.Strong
    }

    fun setStyle(context: Context, value: NameTagStyle) {
        style = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(STYLE, value.name).apply()
    }

    fun setStrength(context: Context, value: NameTagStrength) {
        strength = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(STRENGTH, value.name).apply()
    }
}
