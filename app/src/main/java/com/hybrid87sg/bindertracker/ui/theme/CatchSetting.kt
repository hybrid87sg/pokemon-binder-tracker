package com.hybrid87sg.bindertracker.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How long the Poké Ball catch plays after a scanned card goes in a binder. */
enum class CatchLength(val label: String) { Full("Full"), Short("Short"), Off("Off") }

/**
 * Me > Appearance > Catch animation (Ril, 2026-12-17): after a scanned card
 * goes into a binder, a Poké Ball catches it and the catch tune plays.
 * Full is about 6 seconds, Short about 2 (handy when scanning a pile in a
 * row), Off skips the animation. The tune has its own on/off.
 * This phone's own choice (like the theme).
 */
object CatchSetting {
    private const val FILE = "settings"
    private const val LENGTH = "catch_length"
    private const val SOUND = "catch_sound"

    var length by mutableStateOf(CatchLength.Full)
        private set
    var sound by mutableStateOf(true)
        private set

    /** Reads the saved choice. Called once when the app opens. */
    fun load(context: Context) {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        length = CatchLength.entries.firstOrNull { it.name == prefs.getString(LENGTH, null) } ?: CatchLength.Full
        sound = prefs.getBoolean(SOUND, true)
    }

    fun setLength(context: Context, value: CatchLength) {
        length = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(LENGTH, value.name).apply()
    }

    fun setSound(context: Context, value: Boolean) {
        sound = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(SOUND, value).apply()
    }
}
