package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.ui.components.PageBend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/** Checks the page-turn maths: a sheet that bends at the gaps between its columns. */
class PageBendTest {
    private val width = 300f
    private val hinges = PageBend.hinges(width, columns = 3, holeSide = 26f, edge = 10f, gap = 8f)

    @Test fun bendsInTheMiddleOfEachGap() {
        // Pockets are (300 - 26 - 10 - 16) / 3 = 82.67 wide.
        assertEquals(4, hinges.size)
        assertEquals(0f, hinges[0], 0.001f)
        assertEquals(26f + 82.667f + 4f, hinges[1], 0.01f)
        assertEquals(26f + 2 * 82.667f + 8f + 4f, hinges[2], 0.01f)
        assertEquals(width, hinges[3], 0.001f)
    }

    @Test fun oneColumnIsOnePanel() {
        assertEquals(listOf(0f, width), PageBend.hinges(width, 1, 26f, 10f, 8f))
    }

    @Test fun flatAtTheStartAndTurnedAtTheEnd() {
        PageBend.angles(0f, 3).forEach { assertEquals(0f, it, 0.001f) }
        PageBend.angles(1f, 3).forEach { assertEquals(PI.toFloat(), it, 0.001f) }
    }

    @Test fun outerEdgeLeads() {
        val a = PageBend.angles(0.4f, 3)
        assertTrue("$a", a[2] > a[1] && a[1] > a[0])
    }

    @Test fun notTurnedLiesWhereItIs() {
        val c = PageBend.corners(hinges, PageBend.angles(0f, 3))
        c.forEachIndexed { i, (x, z) ->
            assertEquals(hinges[i], x, 0.001f)
            assertEquals(0f, z, 0.001f)
        }
    }

    @Test fun turnedSpreadLandsExactlyOnTheOtherPage() {
        val gap = 16f
        val c = PageBend.corners(hinges, PageBend.angles(1f, 3), tab = gap / 2f)
        // Point s of the sheet ends at -gap - s: mirrored onto the left page.
        c.forEachIndexed { i, (x, z) ->
            assertEquals(-gap - hinges[i], x, 0.01f)
            assertEquals(0f, z, 0.01f)
        }
    }

    @Test fun liftsTowardsYouWhileTurning() {
        val c = PageBend.corners(hinges, PageBend.angles(0.5f, 3))
        assertTrue(c.last().second > 0f)
    }
}
