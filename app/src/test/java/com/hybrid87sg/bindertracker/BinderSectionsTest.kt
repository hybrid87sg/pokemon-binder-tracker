package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.BinderPocket
import com.hybrid87sg.bindertracker.data.BinderSections
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.Checklist
import com.hybrid87sg.bindertracker.data.PagePocket
import com.hybrid87sg.bindertracker.data.PageSummary
import com.hybrid87sg.bindertracker.data.ScanFiling
import com.hybrid87sg.bindertracker.data.SectionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Named sections inside a binder: grouping pages, reordering, grey missing cards and filing extra copies. */
class BinderSectionsTest {
    private fun page(id: String, section: String = "", name: String = "", pos: Int = 0, cards: Int = 0, missing: Boolean = true) =
        PageSummary(id, "b", null, 0L, cards, 0, sectionId = section, sectionName = name, sectionPos = pos, sectionMissing = missing)

    private val pages = listOf(
        page("p1"), page("p2", cards = 4),
        page("d1", "dup", "Duplicates", 1, cards = 3, missing = false),
        page("t1", "tr", "Trades", 2, missing = false),
    )

    @Test
    fun pagesGroupIntoSectionsInBinderOrder() {
        val sections = BinderSections.of(pages)
        assertEquals(listOf("", "dup", "tr"), sections.map { it.id })
        assertEquals(listOf("Main", "Duplicates", "Trades"), sections.map { it.label })
        assertEquals(listOf("p1", "p2"), sections[0].pages.map { it.id })
        assertEquals(4, sections[0].cards)
        assertTrue(sections[0].info.isMain)
        assertFalse(sections[1].info.showMissing)
    }

    @Test
    fun movingASectionKeepsTheOthersInOrder() {
        val sections = BinderSections.of(pages)
        assertEquals(listOf("", "tr", "dup"), BinderSections.moved(sections, "tr", -1))
        assertEquals(listOf("dup", "", "tr"), BinderSections.moved(sections, "", 1))
        // Already first: nothing changes.
        assertEquals(listOf("", "dup", "tr"), BinderSections.moved(sections, "", -1))
    }

    @Test
    fun newSectionsHaveTheirOwnIdAndNoGreyCards() {
        val s = SectionInfo.new("  Shiny pulls  ", "#D9532B", 3)
        assertEquals("Shiny pulls", s.name)
        assertFalse(s.isMain)
        assertFalse(s.showMissing)
        assertEquals(3, s.position)
        // The next colour is one no section uses yet.
        val used = BinderSections.of(listOf(page("x", "a", "A", 0).copy(sectionColor = BinderSections.Colors[0])))
        assertEquals(BinderSections.Colors[1], BinderSections.nextColor(used))
    }

    private fun card(n: Int) = Card(id = "s1-$n", localId = "$n", name = "Card $n", setId = "s1", setName = "S1", imageUrl = null, setOfficial = 10)

    @Test
    fun greyMissingCardsSkipSectionsThatHaveThemOff() {
        val set = (1..4).map(::card)
        val entries = Checklist.entries(set, listOf("s1"), setOf("s1-1"), countSecret = false)
        // Main: #1 then a free pocket. Duplicates (off): 2 free pockets. Main again would follow.
        val pockets = listOf(
            BinderPocket("A", 1, 0, "s1-1"), BinderPocket("A", 1, 1, null),
            BinderPocket("D", 2, 0, null, missingHere = false), BinderPocket("D", 2, 1, null, missingHere = false),
        )
        val ghosts = Checklist.ghosts(entries, pockets)
        assertEquals(mapOf(("A" to 1) to "s1-2"), ghosts.mapValues { it.value.id })
        // #3 isn't shown anywhere: it goes in Main, never into Duplicates (Main is full, so nowhere).
        val full = pockets.take(1) + BinderPocket("A", 1, 1, "s1-2") + pockets.drop(2)
        assertNull(Checklist.suggestSpot(card(3), Checklist.entries(set, listOf("s1"), setOf("s1-1", "s1-2"), false), full))
    }

    private fun pp(page: String, pos: Int, card: String?, section: String, missing: Boolean) =
        PagePocket(pageId = page, position = pos, isEmpty = false, cardId = card, cardName = null, cardNumber = null, setName = null, imageUrl = null, sectionId = section, sectionMissing = missing)

    @Test
    fun extraCopiesCanGoInAnySectionLastUsedFirst() {
        val binder = Binder(id = "b", ownerId = "t", name = "Kanto", colorHex = "#000000", columns = 2, rows = 1)
        val pockets = listOf(
            pp("A", 0, "x", "", true), pp("A", 1, null, "", true),
            pp("D", 0, "y", "dup", false), pp("D", 1, null, "dup", false),
        )
        val sections = listOf(SectionInfo("", "", "", 0, true), SectionInfo("dup", "Duplicates", "", 1, false))
        val targets = ScanFiling.extraTargets(card(1), binder, pockets, emptyList(), sections, lastSection = "dup")
        assertEquals(listOf("dup", ""), targets.map { it.section?.id })
        assertTrue(targets[0].lastUsed)
        assertEquals("D", targets[0].spot?.pageId)
        assertEquals(2, targets[0].spot?.pageNumber)
        // Not an extra copy: other cards go to Main's free pocket first.
        assertEquals("A", ScanFiling.firstFree(pockets)?.pageId)
        // One section only: the usual single choice.
        assertEquals(1, ScanFiling.extraTargets(card(1), binder, pockets, emptyList(), sections.take(1), null).size)
    }

    @Test
    fun duplicateSectionsTakeCopies() {
        // Ril, 2026-12-22: any name with "duplicate" in it, any capitals.
        assertEquals(true, SectionInfo.holdsCopies("Duplicates"))
        assertEquals(true, SectionInfo.holdsCopies("my DUPLICATE pulls"))
        assertEquals(false, SectionInfo.holdsCopies("Trades"))
        assertEquals(false, SectionInfo.holdsCopies(""))
        assertEquals(true, SectionInfo.new("Duplicates", "", 1).forCopies)
    }
}
