package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.PagePocket
import com.hybrid87sg.bindertracker.data.ScanFiling
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the Scan tab's choice of binder and pocket for a scanned card. */
class ScanFilingTest {
    private fun card(set: String, number: String) =
        Card(id = "$set-$number", localId = number, name = "Card $number", setId = set, setName = set.uppercase(), imageUrl = null, setOfficial = 10)

    private fun binder(id: String, collects: String = "", role: String = Binder.ROLE_OWNER) =
        Binder(id = id, ownerId = "t", name = id, colorHex = "#000000", columns = 3, rows = 1, followedSets = collects, role = role)

    /** One page of 3 pockets per entry: card ID, or null = free, or "-" = marked empty. */
    private fun pockets(vararg pages: List<String?>): List<PagePocket> = pages.flatMapIndexed { p, cards ->
        cards.mapIndexed { i, c ->
            PagePocket(pageId = "p$p", position = i, isEmpty = c == "-", cardId = c?.takeIf { it != "-" }, cardName = null, cardNumber = null, setName = null, imageUrl = null)
        }
    }

    private val set = (1..6).map { card("s1", "$it") }

    @Test
    fun collectingBinderPutsTheCardInNumberOrder() {
        // #1 and #2 are in; #3 goes in the pocket right after #2.
        val t = ScanFiling.target(card("s1", "3"), binder("b", collects = "s1"), pockets(listOf("s1-1", "s1-2", null), listOf(null, null, null)), set)
        assertTrue(t.collects)
        assertEquals("p0", t.spot?.pageId)
        assertEquals(2, t.spot?.position)
        assertEquals(1, t.spot?.pageNumber)
    }

    @Test
    fun otherBindersUseTheFirstFreePocketSkippingMarkedEmpty() {
        val t = ScanFiling.target(card("s9", "1"), binder("b"), pockets(listOf("x", "-", null)), emptyList())
        assertFalse(t.collects)
        assertEquals(2, t.spot?.position)
        assertFalse(t.wasEmpty)
        // Only a marked-empty pocket left: use it, and remember it was marked.
        val onlyMarked = ScanFiling.target(card("s9", "1"), binder("b"), pockets(listOf("x", "-", "y")), emptyList())
        assertEquals(1, onlyMarked.spot?.position)
        assertTrue(onlyMarked.wasEmpty)
    }

    @Test
    fun fullBinderHasNoSpot() {
        val t = ScanFiling.target(card("s9", "1"), binder("b"), pockets(listOf("x", "y", "z")), emptyList())
        assertNull(t.spot)
        assertFalse(t.usable)
    }

    @Test
    fun collectingBindersComeFirstAndViewOnlyLast() {
        val c = card("s1", "1")
        val p = pockets(listOf(null, null, null))
        val viewer = ScanFiling.target(c, binder("viewer", collects = "s1", role = Binder.ROLE_VIEWER), p, set)
        val plain = ScanFiling.target(c, binder("plain"), p, set)
        val collecting = ScanFiling.target(c, binder("collecting", collects = "s1"), p, set)
        val ordered = ScanFiling.order(listOf(viewer, plain, collecting))
        assertEquals(listOf("collecting", "plain", "viewer"), ordered.map { it.binder.id })
        assertEquals("collecting", ScanFiling.Options(c, ordered, emptyList()).best?.binder?.id)
    }

    @Test
    fun findsWhereYouAlreadyHaveTheCard() {
        val places = ScanFiling.placesOf("s1-2", binder("b"), pockets(listOf("s1-1", null, null), listOf(null, "s1-2", null)))
        assertEquals(1, places.size)
        assertEquals(2, places[0].pageNumber)
        assertEquals(1, places[0].position)
    }
}
