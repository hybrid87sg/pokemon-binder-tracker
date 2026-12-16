package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.scan.PictureCheck
import com.hybrid87sg.bindertracker.scan.PictureCheck.Mark
import com.hybrid87sg.bindertracker.scan.PictureCheck.Outcome
import com.hybrid87sg.bindertracker.scan.TextLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureCheckTest {
    // A card about 400 × 560 pixels: name at the top, number at the bottom.
    private fun line(text: String, top: Int) = TextLine(text, 20, top, 300, top + 20)

    @Test fun rightCardMatches() {
        val r = PictureCheck.judge(listOf(line("BASIC Pikachu HP 60", 20), line("Thunder Shock 20", 350), line("017/088", 530)), "017", "Pikachu")
        assertEquals(Mark.Ok, r.number)
        assertEquals(Mark.Ok, r.name)
        assertEquals(Outcome.Match, r.outcome)
        assertEquals("017/088", r.readNumber)
    }

    @Test fun otherCardIsRefused() {
        val r = PictureCheck.judge(listOf(line("Bulbasaur 70HP", 20), line("001/165", 530)), "017", "Pikachu")
        assertEquals(Mark.Wrong, r.name)
        assertEquals(Outcome.NotThisCard, r.outcome)
    }

    @Test fun sameNameButOtherNumberMatches() {
        // Classic Collection reprints show the original number: Uxie 43/146, listed as 010.
        val r = PictureCheck.judge(listOf(line("Uxie w.55", 20), line("43/146", 530)), "010", "Uxie")
        assertEquals(Mark.Wrong, r.number)
        assertEquals(Mark.Ok, r.name)
        assertEquals(Outcome.Match, r.outcome)
    }

    @Test fun blurryNumberStillMatches() {
        val r = PictureCheck.judge(listOf(line("Pikachu", 20)), "017", "Pikachu")
        assertEquals(Mark.Unread, r.number)
        assertEquals(Outcome.Match, r.outcome)
    }

    @Test fun otherNameWithRightNumberIsRefused() {
        val r = PictureCheck.judge(listOf(line("ピカチュウ", 20), line("017/088", 530)), "017", "Pikachu")
        assertEquals(Mark.Ok, r.number)
        assertEquals(Outcome.NotThisCard, r.outcome)
    }

    @Test fun nothingReadIsUnsure() {
        assertEquals(Outcome.Unsure, PictureCheck.judge(emptyList(), "017", "Pikachu").outcome)
        assertEquals(Outcome.NotThisCard, PictureCheck.noCard.outcome)
    }

    @Test fun numbersAndNames() {
        assertTrue(PictureCheck.sameNumber("017", "17"))
        assertTrue(PictureCheck.sameNumber("TG05", "TG5"))
        assertTrue(PictureCheck.sameNumber("SV107", "sv107"))
        assertFalse(PictureCheck.sameNumber("018", "17"))
        assertTrue(PictureCheck.sameName("Flabébé", "Flabebe"))
        assertTrue(PictureCheck.sameName("Charizard ex", "Charizard ex"))
        assertTrue(PictureCheck.sameName("Charlzard", "Charizard"))
        assertFalse(PictureCheck.sameName("Bulbasaur", "Pikachu"))
    }

    @Test fun onlyThePokemonNameCounts() {
        // Ril's Solgaleo GX: "STAGE 2" misread and the fancy GX read as X.
        assertTrue(PictureCheck.sameName("sTAGEZ) SolgaleoX", "Solgaleo GX"))
        assertTrue(PictureCheck.sameName("STAGE2 Solgaleo", "Solgaleo GX"))
        assertTrue(PictureCheck.sameName("BASIC Charizard VMAX", "Charizard VMAX"))
        assertTrue(PictureCheck.sameName("Pikachu & Zekrom GX", "Pikachu & Zekrom-GX"))
        assertFalse(PictureCheck.sameName("Mewtwo", "Mew"))
        assertFalse(PictureCheck.sameName("Mew", "Mewtwo"))
        assertFalse(PictureCheck.sameName("sTAGEZ) LunalaX", "Solgaleo GX"))
        val r = PictureCheck.judge(listOf(line("sTAGEZ) SolgaleoX", 20), line("89/149", 530)), "010", "Solgaleo GX")
        assertEquals(Outcome.Match, r.outcome)
    }

    @Test fun megaNamesMatch() {
        // Ril's M Gardevoir EX (Celebrations): the fancy Mega "M" is read stuck onto the name.
        assertTrue(PictureCheck.sameName("MGardevoirEX", "M Gardevoir EX"))
        assertTrue(PictureCheck.sameName("M Gardevoir EX", "M Gardevoir EX"))
        assertTrue(PictureCheck.sameName("MGardevoir", "M Gardevoir EX"))
        assertTrue(PictureCheck.sameName("WGardevoirX", "M Gardevoir EX"))
        assertTrue(PictureCheck.sameName("Gardevoir EX", "M Gardevoir EX"))
        assertTrue(PictureCheck.sameName("MGardevoirEX", "Mega Gardevoir ex"))
        assertFalse(PictureCheck.sameName("MGallade EX", "M Gardevoir EX"))
        val r = PictureCheck.judge(listOf(line("MEGA", 10), line("MGardevoirEX HP210", 22), line("106/160", 530)), "106", "M Gardevoir EX")
        assertEquals(Outcome.Match, r.outcome)
    }

    @Test fun nameFromTheTopStripWins() {
        // The top strip, enlarged: small "MEGA" box, the big name, the HP.
        val strip = listOf(
            TextLine("MEGA", 10, 10, 90, 40),
            TextLine("MGardevoirEX", 120, 20, 700, 110),
            TextLine("HP210", 1000, 30, 1300, 90),
        )
        assertEquals("MGardevoirEX", com.hybrid87sg.bindertracker.scan.CardTextParser.nameFromStrip(strip))
        // The whole card read something else at the top, but the strip decides.
        val r = PictureCheck.judge(listOf(line("Brilliant Arrow", 20), line("106/160", 530)), "106", "M Gardevoir EX", nameStrip = strip)
        assertEquals(Outcome.Match, r.outcome)
        assertEquals("MGardevoirEX", r.readName)
        // A strip with another Pokémon's name is refused.
        val other = listOf(TextLine("Gallade EX", 120, 20, 700, 110))
        assertEquals(Outcome.NotThisCard, PictureCheck.judge(emptyList(), "106", "M Gardevoir EX", nameStrip = other).outcome)
    }

    @Test fun cardShape() {
        assertTrue(PictureCheck.isCardShaped(630, 880))
        assertTrue(PictureCheck.isCardShaped(734, 1024))
        assertFalse(PictureCheck.isCardShaped(1080, 1920))
        assertFalse(PictureCheck.isCardShaped(1000, 1000))
    }

    @Test fun oneMisreadDigitStillMatches() {
        val r = PictureCheck.judge(listOf(line("Pikachu", 20), line("018/088", 530)), "017", "Pikachu")
        assertEquals(Mark.Unread, r.number)
        assertEquals(Outcome.Match, r.outcome)
        assertTrue(PictureCheck.nearlySameNumber("O18", "017") || PictureCheck.nearlySameNumber("018", "017"))
        assertFalse(PictureCheck.nearlySameNumber("025", "017"))
    }

    @Test fun anyReadingThatMatchesWins() {
        // A blurry first reading and a sharp one from the enlarged strip.
        val r = PictureCheck.judge(listOf(line("Pikachu", 20), line("O18/O88", 530), line("017/088", 600)), "017", "Pikachu")
        assertEquals(Mark.Ok, r.number)
        assertEquals(Outcome.Match, r.outcome)
    }

    @Test fun trainerCardLabelIsNotTheName() {
        // Ril's N Supporter (Black & White / XY layout): a big outlined "TRAINER" banner
        // with a "SUPPORTER" tag on the right, and the name "N" smaller in a bar below.
        val strip = listOf(
            TextLine("TRANNER", 20, 10, 600, 120),
            TextLine("SUPPORTER", 900, 15, 1350, 70),
            TextLine("N", 40, 150, 80, 210),
        )
        assertEquals(null, com.hybrid87sg.bindertracker.scan.CardTextParser.nameFromStrip(strip))
        val r = PictureCheck.judge(listOf(line("TRANNER", 10), line("You may draw cards", 400)), "101", "N", nameStrip = strip)
        assertEquals(Mark.Ok, r.name)
        assertEquals(Outcome.Match, r.outcome)
        assertEquals("N", r.readName)
        // "N" not read at all: unsure (you choose), not refused.
        val missed = PictureCheck.judge(listOf(line("TRANNER", 10), line("You may draw cards", 400)), "101", "N", nameStrip = strip.take(2))
        assertEquals(Outcome.Unsure, missed.outcome)
        // A longer Trainer name under the banner is found the same way.
        val boss = listOf(TextLine("TRAlNER", 20, 10, 600, 120), TextLine("SUPPORTER", 900, 15, 1350, 70), TextLine("Boss's Orders", 40, 150, 700, 210))
        assertEquals(Outcome.Match, PictureCheck.judge(emptyList(), "132", "Boss's Orders", nameStrip = boss).outcome)
    }

    @Test fun kindLabelsNeverEatRealNames() {
        val p = com.hybrid87sg.bindertracker.scan.CardTextParser
        assertTrue(p.isKindLabel("TRANNER"))
        assertTrue(p.isKindLabel("Trainer"))
        assertTrue(p.isKindLabel("SUPPORTEB"))
        assertTrue(p.isKindLabel("TRAINER SUPPORTER"))
        assertFalse(p.isKindLabel("Trainers' Mail"))
        assertFalse(p.isKindLabel("Trapinch"))
        assertFalse(p.isKindLabel("Starmie"))
        assertFalse(p.isKindLabel("Basculin"))
        assertEquals("Trainers' Mail", p.cleanName("Trainers' Mail"))
    }
}
