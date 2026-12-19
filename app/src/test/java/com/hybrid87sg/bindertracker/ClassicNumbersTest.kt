package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.ClassicNumbers
import com.hybrid87sg.bindertracker.scan.PocketMatcher
import com.hybrid87sg.bindertracker.scan.ReadCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassicNumbersTest {
    private fun card(id: String, localId: String, name: String, official: Int) =
        Card(id = id, localId = localId, name = name, setId = id.substringBeforeLast('-'), setName = "Set", imageUrl = null, setOfficial = official)

    private val baseCharizard = card("base1-4", "4", "Charizard", 102)
    private val classicCharizard = card("30th-c-001", "001", "Charizard", 30)
    private val otherFour = card("sv1-4", "4", "Charmander", 198)

    @Test
    fun allThirtyClassicCardsHaveAPrintedNumber() {
        for (n in 1..30) assertTrue("30th-c-%03d".format(n), ClassicNumbers.isReprint("30th-c-%03d".format(n)))
        assertEquals(ClassicNumbers.Printed("101", 101), ClassicNumbers.printed("30th-c-021"))
        assertNull(ClassicNumbers.printed("base1-4"))
    }

    @Test
    fun printedNumberFindsTheClassicCard() {
        assertEquals(listOf("30th-c-001"), ClassicNumbers.idsWithNumber("004"))
        assertEquals(listOf("30th-c-001"), ClassicNumbers.idsWithNumber("4", 102))
        assertEquals(emptyList<String>(), ClassicNumbers.idsWithNumber("4", 165))
        // 106 is on three Classic cards; the set size tells them apart.
        assertEquals(3, ClassicNumbers.idsWithNumber("106").size)
        assertEquals(listOf("30th-c-024"), ClassicNumbers.idsWithNumber("106", 105))
        // Raikou prints 050/185.
        assertEquals(listOf("30th-c-012"), ClassicNumbers.idsWithNumber("50", 185))
        assertEquals(102, ClassicNumbers.totalOf(classicCharizard))
        assertEquals("4", ClassicNumbers.numberOf(classicCharizard))
    }

    @Test
    fun scanningFourOf102PutsTheClassicCharizardFirst() {
        val read = ReadCard(0, "Charizard", "4", 102, "Charizard\n4/102")
        assertEquals("30th-c-001", PocketMatcher.pick(read, listOf(baseCharizard, otherFour, classicCharizard))?.id)
        // Without the Classic card in the list, the original is still found.
        assertEquals("base1-4", PocketMatcher.pick(read, listOf(baseCharizard, otherFour))?.id)
        // The Classic card's own TCGdex number (001) isn't what's printed on it.
        assertNull(PocketMatcher.pick(ReadCard(0, "Charizard", "1", null, ""), listOf(classicCharizard)))
    }

    @Test
    fun classicCardAndItsOriginalArePairedUp() {
        val pair = classicCharizard to baseCharizard
        assertEquals(pair, ClassicNumbers.twin(baseCharizard, listOf(baseCharizard, otherFour, classicCharizard)))
        assertEquals(pair, ClassicNumbers.twin(classicCharizard, listOf(baseCharizard, classicCharizard)))
        assertEquals(pair, ClassicNumbers.pairIn(listOf(otherFour, baseCharizard, classicCharizard)))
        // A different Charizard (Legendary Collection 3/110) isn't the one the Classic card copies.
        val lc = card("lc-3", "3", "Charizard", 110)
        assertNull(ClassicNumbers.twin(lc, listOf(lc, classicCharizard)))
        assertNull(ClassicNumbers.twin(baseCharizard, listOf(baseCharizard)))
        assertNull(ClassicNumbers.pairIn(listOf(lc, otherFour)))
    }
}
