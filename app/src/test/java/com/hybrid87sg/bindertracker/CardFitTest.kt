package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.scan.CardFit
import com.hybrid87sg.bindertracker.scan.ReadCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Line it up, then hold still": when a card counts as lined up with the frame. */
class CardFitTest {
    private val margin = 0.06f
    // A picture of the frame (630 x 880) plus the margin on every side.
    private val m = 630 * margin
    private val w = (630 + 2 * m).toInt()
    private val h = (880 + 2 * m).toInt()

    private fun box(l: Float, t: Float, r: Float, b: Float) = floatArrayOf(l, t, r, t, r, b, l, b)

    @Test fun cardOnTheBracketsIsLinedUp() {
        val fit = CardFit.fit(box(m, m, m + 630, m + 880), w, h, margin)
        assertTrue(fit.aligned)
    }

    @Test fun cornersInAnyOrderStillLineUp() {
        val c = floatArrayOf(m + 630, m + 880, m, m, m, m + 880, m + 630, m)
        assertTrue(CardFit.fit(c, w, h, margin).aligned)
    }

    @Test fun smallCardSaysMoveCloser() {
        val fit = CardFit.fit(box(200f, 250f, 450f, 600f), w, h, margin)
        assertFalse(fit.aligned)
        assertEquals("Move closer", fit.tip)
    }

    @Test fun crookedCardSaysStraighten() {
        // Same size as the frame, turned about 8 degrees round its middle.
        val cx = w / 2f; val cy = h / 2f
        val a = Math.toRadians(8.0)
        val pts = listOf(-315f to -440f, 315f to -440f, 315f to 440f, -315f to 440f)
        val c = FloatArray(8)
        pts.forEachIndexed { i, (x, y) ->
            c[i * 2] = (cx + x * Math.cos(a) - y * Math.sin(a)).toFloat()
            c[i * 2 + 1] = (cy + x * Math.sin(a) + y * Math.cos(a)).toFloat()
        }
        val fit = CardFit.fit(c, w, h, margin)
        assertFalse(fit.aligned)
        assertEquals("Straighten the card", fit.tip)
    }

    @Test fun cardOffToOneSideSaysLineUp() {
        val fit = CardFit.fit(box(m + 120, m, m + 750, m + 880), w, h, margin)
        assertFalse(fit.aligned)
        assertEquals("Line the card up with the corners", fit.tip)
    }

    @Test fun smallWobbleIsStillButASlideIsNot() {
        val a = box(m, m, m + 630, m + 880)
        assertTrue(CardFit.still(a, box(m + 5, m + 5, m + 635, m + 885), w, margin))
        assertFalse(CardFit.still(a, box(m + 60, m, m + 690, m + 880), w, margin))
    }

    @Test fun sameCardByNameOrNumber() {
        fun read(name: String?, number: String?) = ReadCard(0, name, number, null, "")
        assertTrue(CardFit.sameCard(read("Pikachu", null), read("pikachu", "25")))
        assertTrue(CardFit.sameCard(read(null, "25"), read("Pikachu", "25")))
        assertFalse(CardFit.sameCard(read("Pikachu", "25"), read("Raichu", "26")))
    }
}
