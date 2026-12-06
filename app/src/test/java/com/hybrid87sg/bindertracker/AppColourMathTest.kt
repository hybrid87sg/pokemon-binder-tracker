package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.ui.theme.AppColourMath
import com.hybrid87sg.bindertracker.ui.theme.ColourChoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppColourMathTest {
    private val white = 0xFFFFFFFF.toInt()

    /** Every hue, at soft, middle and vivid strength. */
    private fun everyChoice() = (0 until 360 step 5).flatMap { h ->
        listOf(0f, 0.5f, 1f).flatMap { s -> listOf(0f, 0.5f, 1f).map { b -> ColourChoice(h.toFloat(), s, b) } }
    }

    @Test
    fun textIsReadableForEveryColourInBothModes() {
        for (dark in listOf(false, true)) {
            for (c in everyChoice()) {
                val b = AppColourMath.build(listOf(c), dark)
                val where = "hue ${c.hue}, strength ${c.strength}, dark $dark"
                assertTrue("white on button: $where", AppColourMath.contrast(white, b.accent) >= 4.5)
                assertTrue("ink on paper: $where", AppColourMath.contrast(b.ink, b.paper) >= 4.5)
                assertTrue("ink on surface: $where", AppColourMath.contrast(b.ink, b.surface) >= 4.5)
                assertTrue("muted on surface: $where", AppColourMath.contrast(b.muted, b.surface) >= 4.5)
                for (stop in b.background) {
                    assertTrue("ink on background: $where", AppColourMath.contrast(b.ink, stop) >= 4.5)
                    assertTrue("muted on background: $where", AppColourMath.contrast(b.muted, stop) >= 4.5)
                    assertTrue("coloured words on background: $where", AppColourMath.contrast(b.accentText, stop) >= 4.5)
                }
            }
        }
    }

    @Test
    fun extraColoursStayReadable() {
        for (dark in listOf(false, true)) {
            for (h in 0 until 360 step 30) {
                val picks = listOf(ColourChoice(h.toFloat(), 1f), ColourChoice((h + 90f) % 360f, 1f), ColourChoice((h + 180f) % 360f, 0f), ColourChoice((h + 270f) % 360f, 0.5f))
                val b = AppColourMath.build(picks, dark)
                assertEquals(AppColourMath.BACKGROUND_STOPS, b.background.size)
                for (stop in b.background) {
                    assertTrue("muted, hue $h dark $dark", AppColourMath.contrast(b.muted, stop) >= 4.5)
                    assertTrue("ink, hue $h dark $dark", AppColourMath.contrast(b.ink, stop) >= 4.5)
                }
            }
        }
    }

    @Test
    fun savedTextComesBackTheSame() {
        val picks = listOf(ColourChoice(214f, 0.65f), ColourChoice(286f, 0.3f, 0.2f))
        assertEquals(picks, AppColourMath.decode(AppColourMath.encode(picks)))
        // Colours saved before the brightness ring existed read back as Auto.
        assertEquals(listOf(ColourChoice(214f, 0.65f, 0.5f)), AppColourMath.decode("214.0:0.65"))
        assertNull(AppColourMath.decode(null))
        assertNull(AppColourMath.decode("rubbish"))
        // Never more than four colours, even if the saved text has more.
        assertEquals(4, AppColourMath.decode("1:0,2:0,3:0,4:0,5:0")!!.size)
    }

    @Test
    fun namesAndWords() {
        assertEquals("Holo Violet", AppColourMath.nameFor(248f))
        assertEquals("Ocean", AppColourMath.nameFor(215f))
        assertEquals("Soft", AppColourMath.strengthWord(0f))
        assertEquals("Vivid", AppColourMath.strengthWord(1f))
        assertEquals("Off", AppColourMath.glitterWord(0f))
        assertEquals("Full holo", AppColourMath.glitterWord(1f))
        assertTrue(AppColourMath.isClassic(listOf(AppColourMath.CLASSIC)))
        assertEquals("Off", AppColourMath.tiltWord(0f))
        assertEquals("Medium", AppColourMath.tiltWord(0.6f))
        assertEquals("Strong", AppColourMath.tiltWord(1f))
        assertEquals("Auto", AppColourMath.brightnessWord(0.5f))
        assertEquals("Darker", AppColourMath.brightnessWord(0.3f))
        assertEquals(0.5f, AppColourMath.snapBrightness(0.52f), 0.0001f)
        assertEquals(0.6f, AppColourMath.snapBrightness(0.6f), 0.0001f)
    }

    @Test
    fun resampleAlwaysGivesFive() {
        assertEquals(5, AppColourMath.resample(listOf(1, 2, 3)).size)
        assertEquals(5, AppColourMath.resample(listOf(0xFF000000.toInt())).size)
    }

    @Test
    fun whiteIsPlainAndReadable() {
        for (dark in listOf(false, true)) {
            for (b in listOf(0f, 0.5f, 1f)) {
                val c = AppColourMath.build(listOf(ColourChoice(248f, 0f, b, white = true)), dark)
                val where = "white, brightness $b, dark $dark"
                assertTrue("white on button: $where", AppColourMath.contrast(white, c.accent) >= 4.5)
                assertTrue("ink on surface: $where", AppColourMath.contrast(c.ink, c.surface) >= 4.5)
                for (stop in c.background) {
                    assertTrue("ink on background: $where", AppColourMath.contrast(c.ink, stop) >= 4.5)
                    // No colour at all: red, green and blue are the same.
                    val r = (stop shr 16) and 0xFF; val g = (stop shr 8) and 0xFF; val bl = stop and 0xFF
                    assertTrue("grey background: $where", r == g && g == bl)
                }
            }
        }
        // At Auto in light mode the top of the background is pure white.
        assertEquals(white, AppColourMath.build(listOf(ColourChoice(248f, 0f, white = true)), false).background.first())
    }

    @Test
    fun whiteIsSavedAndReadBack() {
        val picks = listOf(ColourChoice(248f, 0f, 0.5f, white = true), ColourChoice(214f, 0.6f))
        assertEquals(picks, AppColourMath.decode(AppColourMath.encode(picks)))
    }
}
