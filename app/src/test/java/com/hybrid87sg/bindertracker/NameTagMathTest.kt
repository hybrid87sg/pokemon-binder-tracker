package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.ui.theme.AppColourMath
import com.hybrid87sg.bindertracker.ui.theme.NameTagMath
import com.hybrid87sg.bindertracker.ui.theme.NameTagStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameTagMathTest {
    private val black = 0xFF0B0B0E.toInt()
    private val plain = 0xFFF4F2F8.toInt()
    private val brightRed = 0xFFB8322B.toInt()
    private val accents = listOf(262f, 214f, 146f, 44f, 336f, 0f).map { AppColourMath.hsl(it, 75f, 62f) }

    @Test fun darkPageGetsLightTagAndDarkWords() {
        val c = NameTagMath.colours(black, accents[0], NameTagStrength.Strong.alpha)
        assertEquals(NameTagMath.DARK_INK, c.ink)
    }

    @Test fun lightPageGetsDeepTagAndLightWords() {
        val c = NameTagMath.colours(plain, accents[0], NameTagStrength.Strong.alpha)
        assertEquals(NameTagMath.LIGHT_INK, c.ink)
    }

    @Test fun wordsAreAlwaysEasyToRead() {
        for (page in listOf(black, plain, brightRed, 0xFF14254A.toInt())) for (accent in accents) for (s in NameTagStrength.entries) {
            val c = NameTagMath.colours(page, accent, s.alpha)
            val seen = AppColourMath.mix(page, c.tag or 0xFF000000.toInt(), s.alpha)
            assertTrue("page ${Integer.toHexString(page)} accent ${Integer.toHexString(accent)} $s", AppColourMath.contrast(seen, c.ink) >= 4.5)
        }
    }

    @Test fun hueOfKnownColours() {
        assertEquals(0f, NameTagMath.hueOf(0xFFFF0000.toInt()), 0.5f)
        assertEquals(120f, NameTagMath.hueOf(0xFF00FF00.toInt()), 0.5f)
        assertEquals(240f, NameTagMath.hueOf(0xFF0000FF.toInt()), 0.5f)
        assertEquals(262f, NameTagMath.hueOf(AppColourMath.hsl(262f, 75f, 62f)), 1.5f)
    }
}
