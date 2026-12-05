package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.scan.CardTextParser
import com.hybrid87sg.bindertracker.scan.PocketMatcher
import com.hybrid87sg.bindertracker.scan.ReadCard
import com.hybrid87sg.bindertracker.scan.ReadingSummary
import com.hybrid87sg.bindertracker.scan.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Checks that we pick the right name and number out of the text the camera
 * reads. These run on the computer, no phone or camera needed.
 */
class CardTextParserTest {
    private fun line(text: String, top: Int, left: Int = 10) = TextLine(text, left, top, left + 200, top + 20)

    @Test fun readsNameAndNumberFromACard() {
        val lines = listOf(
            line("BASIC", top = 5),
            line("Pikachu HP 60", top = 30),
            line("Gnaw 10", top = 500),
            line("Illus. Mitsuhiro Arita", top = 880),
            line("025/165", top = 900),
        )
        val card = CardTextParser.readPocket(0, lines, pocketTop = 0, pocketHeight = 1000)
        assertEquals("Pikachu", card.name)
        assertEquals("025", card.number)
        assertEquals(165, card.setTotal)
        assertEquals("025/165", card.printedNumber)
    }

    @Test fun stripsStageWordsAndHp() {
        assertEquals("Charizard ex", CardTextParser.cleanName("STAGE 2 Charizard ex 330HP"))
        assertEquals("Ivysaur", CardTextParser.cleanName("STAGE1 Ivysaur HP 90"))
        assertEquals("Porygon2", CardTextParser.cleanName("Porygon2"))
        assertNull(CardTextParser.cleanName("Evolves from Charmeleon"))
        assertNull(CardTextParser.cleanName("V"))
        // "Pokémon" alone is a label, but it can start a real card name.
        assertNull(CardTextParser.cleanName("Pokémon"))
        assertEquals("Pokémon Catcher", CardTextParser.cleanName("Pokémon Catcher"))
    }

    @Test fun readsLetterNumbersAndFixesLookAlikes() {
        assertEquals("TG05" to 30, CardTextParser.findNumber(listOf(line("TG05/TG30", top = 0))))
        assertEquals("010" to 102, CardTextParser.findNumber(listOf(line("Ol0/1O2", top = 0))))
        assertNull(CardTextParser.findNumber(listOf(line("Pikachu", top = 0))))
    }

    @Test fun ignoresNameLinesLowDownOnTheCard() {
        // Only text in the top part of the pocket can be the name.
        val lines = listOf(line("Thunder Shock 20", top = 600))
        assertNull(CardTextParser.findName(lines, pocketTop = 0, pocketHeight = 1000))
    }

    @Test fun sortsLinesIntoPockets() {
        // A 3 × 3 page that is 300 × 300 pixels: each pocket is 100 × 100.
        val lines = listOf(
            TextLine("top-left", 10, 10, 40, 20),
            TextLine("middle", 120, 140, 180, 150),
            TextLine("bottom-right", 250, 280, 290, 290),
        )
        val pockets = CardTextParser.splitIntoPockets(lines, 300, 300, columns = 3, rows = 3)
        assertEquals(9, pockets.size)
        assertEquals("top-left", pockets[0].single().text)
        assertEquals("middle", pockets[4].single().text)
        assertEquals("bottom-right", pockets[8].single().text)
        assertTrue(pockets[1].isEmpty())
    }

    private fun card(id: String, number: String, name: String, set: String = "Set") =
        Card(id = id, localId = number, name = name, setId = id.substringBefore('-'), setName = set, imageUrl = null)

    @Test fun matcherNeedsNumberAndName() {
        val read = ReadCard(0, "Pikachu", "025", 165, "Pikachu\n025/165")
        val pikachu = card("sv3pt5-25", "25", "Pikachu", "151")
        val notPikachu = card("base1-25", "25", "Dewgong", "Base Set")
        assertEquals(pikachu, PocketMatcher.pick(read, listOf(notPikachu, pikachu)))
        // Number matches but the name doesn't: leave it for the person.
        assertNull(PocketMatcher.pick(read, listOf(notPikachu)))
        // No number read: not sure enough.
        assertNull(PocketMatcher.pick(read.copy(number = null), listOf(pikachu)))
    }

    @Test fun matcherAcceptsCloseNames() {
        val read = ReadCard(0, "Charizard", "006", 165, "")
        val card = card("sv3pt5-6", "006", "Charizard ex")
        assertEquals(card, PocketMatcher.pick(read, listOf(card)))
        assertEquals(PocketMatcher.simplify("Flabébé"), PocketMatcher.simplify("FLABEBE"))
        // Same number, but Mew is not Mewtwo.
        val mew = card("x-25", "25", "Mew")
        assertNull(PocketMatcher.pick(ReadCard(0, "Mewtwo", "025", null, ""), listOf(mew)))
    }

    @Test fun megaCardsAreFound() {
        // Ril's M Gardevoir EX: a "MEGA" box above the name and the fancy "M" stuck onto it.
        val lines = listOf(
            line("MEGA", top = 5),
            line("MGardevoirEX HP210", top = 30),
            line("Mega Evolution rule", top = 600),
            line("106/160", top = 900),
        )
        val read = CardTextParser.readPocket(0, lines, pocketTop = 0, pocketHeight = 1000)
        assertEquals("MGardevoirEX", read.name)
        val mega = card("cel25c-106", "106", "M Gardevoir EX")
        val plain = card("xy5-105", "106", "Gardevoir")
        assertEquals(mega, PocketMatcher.pick(read, listOf(plain, mega)))
        assertEquals("gardevoir", PocketMatcher.core("M Gardevoir EX"))
        assertEquals("gardevoir", PocketMatcher.core("MGardevoirEX").removePrefix("m"))
        assertTrue(PocketMatcher.samePokemon("Mega Gardevoir ex", "Gardevoir ex"))
        assertTrue(PocketMatcher.samePokemon("M Gardevoir EX", "WGardevoir EX"))
        assertEquals(listOf("M Gardevoir EX"), PocketMatcher.closestNames("MGardevoirEX", listOf("Gallade", "M Gardevoir EX", "Mewtwo")))
        // Still never mixes up Mew and Mewtwo, or Meganium with a Mega card.
        assertTrue(!PocketMatcher.samePokemon("Mew", "Mewtwo"))
        assertEquals("Meganium", CardTextParser.cleanName("STAGE 2 Meganium HP 150"))
        assertEquals("Charlzard".let { PocketMatcher.samePokemon("Charizard", it) }, true)
    }

    @Test fun nidorinaPromoName() {
        // Ril's Nidorina (MEP 101): the top strip holds the STAGE 1 badge, the name,
        // "Evolves from Nidoran♀" and the HP. Ways the phone might read it:
        fun strip(vararg l: Pair<String, Int>) = l.mapIndexed { i, (t, h) -> TextLine(t, 10 + i * 100, 10, 90 + i * 100, 10 + h) }
        assertEquals("Nidorina", CardTextParser.nameFromStrip(strip("STAGE1" to 30, "Nidorina" to 80, "Evolves from Nidoran ♀" to 30, "HP90" to 90)))
        assertEquals("Nidorina", CardTextParser.nameFromStrip(strip("STAGE1 Nidorina" to 80, "HP 90" to 85)))
        assertEquals("Nidorina", CardTextParser.nameFromStrip(strip("STAGE1Nidorina HP90" to 90)))
        assertEquals("Nidorina", CardTextParser.nameFromStrip(strip("STAGEl Nidorina" to 80, "90" to 90)))
        assertEquals("Nidorina", CardTextParser.nameFromStrip(strip("STAGE 1 Nidorina" to 80)))
        // The badge must not eat a real name's first letter.
        assertEquals("Lanturn", CardTextParser.cleanName("STAGE 1 Lanturn"))
        assertEquals("Ivysaur", CardTextParser.cleanName("STAGE1 Ivysaur HP 90"))
        assertEquals(listOf("Nidorina"), PocketMatcher.withoutLeadingWords("Stagel Nidorina"))
    }

    @Test fun readEndingKeepsCardsApart() {
        val plain = card("a-4", "4", "Charizard")
        val ex = card("b-6", "6", "Charizard ex")
        // "ex" read: only Charizard ex.
        assertEquals(listOf(ex), PocketMatcher.sameName("Charizard ex", listOf(plain, ex)))
        // No ending read (it's small and often missed): both stay, moves and artwork decide.
        assertEquals(listOf(plain, ex), PocketMatcher.sameName("Charizard", listOf(plain, ex)))
        // Ending misread ("X" for GX): falls back to the looser match.
        val gx = card("c-9", "9", "Solgaleo GX")
        assertEquals(listOf(gx), PocketMatcher.sameName("SolgaleoX", listOf(gx)))
    }

    @Test fun readingMessages() {
        assertEquals("Recognised all 9 cards. Tap one to check or change it.", ReadingSummary(9, 9, 9, 0, rescan = false).message())
        assertEquals(
            "Updated 2 pockets with new cards (recognised 7 of 9).",
            ReadingSummary(9, 7, 2, 0, rescan = true).message(),
        )
        assertTrue(ReadingSummary(9, 0, 0, 5, rescan = false).message().contains("recognise 5 cards"))
        assertEquals(
            "Recognised 8 of 9 cards (3 by picture). Tap the others to choose them.",
            ReadingSummary(9, 8, 8, 0, rescan = false, byPicture = 3).message(),
        )
        assertTrue(ReadingSummary(9, 6, 0, 0, rescan = true).message().contains("Nothing new"))
    }
}
