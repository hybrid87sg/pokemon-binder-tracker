package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.BinderSize
import com.hybrid87sg.bindertracker.ui.components.ColorMath
import com.hybrid87sg.bindertracker.ui.theme.AppColourMath
import com.hybrid87sg.bindertracker.ui.theme.ColourChoice
import com.hybrid87sg.bindertracker.ui.theme.PagePatternMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EditBinderRefreshTest {
    @Test
    fun binderSizesStayBetweenOneAndFour() {
        assertEquals(BinderSize(4, 3), BinderSize.of(4, 3))
        assertEquals(BinderSize(1, 4), BinderSize.of(0, 9))
        assertEquals(12, BinderSize(4, 3).pockets)
        assertEquals("2 × 3", BinderSize(2, 3).label)
    }

    @Test
    fun pageColourReachesWhiteAndStaysDarkAtAuto() {
        assertEquals(0xFFFFFFFF.toInt(), PagePatternMath.pageColour(ColourChoice(0f, 0f, 1f)))
        assertTrue(AppColourMath.luminance(PagePatternMath.pageColour(ColourChoice(42f, 0.45f, 0.95f))) > 0.6)
        assertTrue(AppColourMath.luminance(PagePatternMath.pageColour(ColourChoice(42f, 0.45f))) < 0.1)
    }

    @Test
    fun spineRingsReachWhiteAndRoundTrip() {
        assertEquals(0xFFFFFFFF.toInt(), ColorMath.spineColour(120f, 0.6f, 1f))
        val c = ColorMath.spineColour(210f, 0.7f, 0.4f)
        val (h, s, b) = ColorMath.spineRings(c)
        val back = ColorMath.spineColour(h, s, b)
        assertTrue(AppColourMath.contrast(c, back) < 1.1)
        // The classic red sits somewhere sensible on the rings.
        val (rh, rs, rb) = ColorMath.spineRings(ColorMath.parseHex("#8C2F2F")!!)
        assertTrue(rh < 5f || rh > 355f)
        assertTrue(rs in 0.3f..1f && rb in 0.3f..0.7f)
    }
}
