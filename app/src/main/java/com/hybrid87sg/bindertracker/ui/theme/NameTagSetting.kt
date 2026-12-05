package com.hybrid87sg.bindertracker.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How the name and number under each binder card look: no tag, one tag for both lines, or a tag per line. */
enum class NameTagStyle(val label: String) { Off("Off"), Both("One tag"), Each("Per line") }

/** How solid the tag is: how little of the page pattern shows through it. Even Light stays easy to read. */
enum class NameTagStrength(val label: String, val alpha: Float) { Light("Light", 0.78f), Medium("Medium", 0.86f), Strong("Strong", 0.96f) }

/** The colours of one name tag (ARGB ints): the tag itself, the card name on it, and the softer number / missing-card name. */
data class NameTagColours(val tag: Int, val ink: Int, val soft: Int)

/** Plain maths (no Android), so it can be unit tested. */
object NameTagMath {
    const val DARK_INK = 0xFF15131C.toInt()
    const val LIGHT_INK = 0xFFFAFAFC.toInt()

    /**
     * Picks the tag colours for a page of colour [page]: a light shade of the
     * app colour [accent] on a dark page, a deep shade on a light page, so the
     * tag always stands out. The words go black or white, whichever has more
     * contrast on the tag as it really looks (tag laid over the page).
     */
    fun colours(page: Int, accent: Int, alpha: Float): NameTagColours {
        val pageDark = AppColourMath.luminance(page) <= 0.18
        val hue = hueOf(accent)
        val shade = if (pageDark) AppColourMath.hsl(hue, 70f, 82f) else AppColourMath.hsl(hue, 60f, 20f)
        val seen = AppColourMath.mix(page or 0xFF000000.toInt(), shade, alpha)
        val ink = if (AppColourMath.contrast(seen, DARK_INK) >= AppColourMath.contrast(seen, LIGHT_INK)) DARK_INK else LIGHT_INK
        return NameTagColours(AppColourMath.withAlpha(shade, alpha), ink, AppColourMath.mix(ink, seen, 0.28f))
    }

    /** Where a colour sits on the rainbow, 0..360. */
    fun hueOf(c: Int): Float {
        val r = ((c shr 16) and 0xFF) / 255f
        val g = ((c shr 8) and 0xFF) / 255f
        val b = (c and 0xFF) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
        if (d == 0f) return 0f
        val h = when (max) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return (h + 360f) % 360f
    }
}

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
