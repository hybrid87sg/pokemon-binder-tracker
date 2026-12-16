package com.hybrid87sg.bindertracker.scan

import java.text.Normalizer

/**
 * Checks that a picture you chose for a card ("Use my picture") really shows
 * that card, so random photos can't be added by mistake.
 *
 * These cards have no official picture to compare with, so instead it reads
 * the card the same way scanning does:
 *  1. Card shape: is there a card in the picture? (see PictureChecker)
 *  2. Name: is this card's name printed on it?
 * (The number is still read, but doesn't decide anything; see Result.outcome.)
 *
 * This part is plain Kotlin with no camera involved, so it can be tested on
 * a computer (see PictureCheckTest).
 */
object PictureCheck {

    /** How one of the three checks went. */
    enum class Mark {
        Ok,
        // Read clearly, but it's a different card's number or name.
        Wrong,
        // Couldn't read it (blurry, or not printed in letters the phone reads).
        Unread,
        // Not checked, because there's no card in the picture.
        Skipped,
    }

    enum class Outcome {
        // All three match: the picture is used.
        Match,
        // Nothing disagrees, but one thing couldn't be read: you choose.
        Unsure,
        // Not a card, or a different card: the picture isn't used.
        NotThisCard,
    }

    data class Result(
        val shape: Mark,
        val number: Mark,
        val name: Mark,
        // What was read, to show beside the marks ("Reads 017/088").
        val readNumber: String? = null,
        val readName: String? = null,
    ) {
        // Only the card shape and the name decide (Ril's choice, 2026-12-01). The
        // number isn't used: reprints like the Classic Collections print the
        // original card's number (Uxie 43/146 where the set lists 010), and the
        // tiny print is often misread.
        val outcome: Outcome
            get() = when {
                shape != Mark.Ok -> Outcome.NotThisCard
                name == Mark.Ok -> Outcome.Match
                name == Mark.Unread -> Outcome.Unsure
                else -> Outcome.NotThisCard
            }
    }

    /** No card in the picture: the other two checks are skipped. */
    val noCard = Result(Mark.Wrong, Mark.Skipped, Mark.Skipped)

    /**
     * Compares the text read from the picture ([lines]) with the card's own
     * [cardNumber] (e.g. "017" or "TG05") and [cardName].
     */
    fun judge(lines: List<TextLine>, cardNumber: String, cardName: String, nameStrip: List<TextLine> = emptyList()): Result {
        val sorted = lines.sortedWith(compareBy({ it.top }, { it.left }))

        // Number: any printed number that matches wins; otherwise the one nearest the bottom.
        val numbers = sorted.mapNotNull { CardTextParser.findNumber(listOf(it)) }
        val matching = numbers.firstOrNull { sameNumber(it.first, cardNumber) }
        // The number is tiny, so the phone sometimes misreads one digit (8 for 0, 7 for 1).
        // One digit off counts as "couldn't read it clearly", not as a different card.
        val nearly = matching == null && numbers.any { nearlySameNumber(it.first, cardNumber) }
        val number = when {
            matching != null -> Mark.Ok
            nearly -> Mark.Unread
            numbers.isNotEmpty() -> Mark.Wrong
            else -> Mark.Unread
        }
        // "017/088": the total is printed with as many digits as the number.
        val shownNumber = (matching ?: numbers.lastOrNull())?.let { (n, total) ->
            "$n/${total.toString().padStart(n.count(Char::isDigit), '0')}"
        }

        // Name: first the name read from just the top strip of the card (enlarged, so clearest);
        // then any line holding the card's name; otherwise the name at the top.
        val stripName = CardTextParser.nameFromStrip(nameStrip)
        val nameLine = sorted.firstOrNull { line -> CardTextParser.cleanName(line.text)?.let { sameName(it, cardName) } == true }
        val topName = stripName ?: sorted.firstNotNullOfOrNull { CardTextParser.cleanName(it.text) }
        val stripOk = stripName != null && sameName(stripName, cardName)
        // A one- or two-letter name (the Supporter "N") is too short to read for sure
        // anywhere on the card, so only an exact match in the top strip counts, and
        // not finding it means "couldn't read it", never "a different card".
        val short = tidyName(cardName).length < 3
        val shortLine = if (!short) null else nameStrip.firstNotNullOfOrNull { line ->
            CardTextParser.bareText(line.text)?.takeIf { tidyName(it) == tidyName(cardName) }
        }
        val name = when {
            stripOk || nameLine != null || shortLine != null -> Mark.Ok
            short -> Mark.Unread
            topName != null -> Mark.Wrong
            else -> Mark.Unread
        }
        val shownName = when {
            shortLine != null -> shortLine
            stripOk -> stripName
            else -> nameLine?.let { CardTextParser.cleanName(it.text) } ?: topName
        }

        return Result(Mark.Ok, number, name, shownNumber, shownName)
    }

    /** "017" = "17", "TG05" = "TG5", "SV107" = "sv107". */
    fun sameNumber(read: String, card: String): Boolean {
        val a = tidyNumber(read)
        val b = tidyNumber(card)
        return a.isNotEmpty() && a == b
    }

    /** Same number except for one misread character, e.g. "018" for "017". */
    fun nearlySameNumber(read: String, card: String): Boolean {
        val a = tidyNumber(read)
        val b = tidyNumber(card)
        return a.length == b.length && a.length >= 2 && a.zip(b).count { (x, y) -> x != y } == 1
    }

    private fun tidyNumber(n: String): String {
        val m = Regex("""^([A-Z]*)0*(\d+)([A-Z]?)$""").matchEntire(n.trim().uppercase()) ?: return n.trim().uppercase()
        return m.groupValues[1] + m.groupValues[2] + m.groupValues[3]
    }

    /**
     * Same name, allowing for small misreads: accents and spaces don't
     * matter, endings like GX or ex and words around the name are left out, and a letter
     * or two may be read wrong in longer names.
     */
    fun sameName(read: String, card: String): Boolean {
        val a = tidyName(read)
        val b = tidyName(card)
        if (a.length < 3 || b.length < 3) return false
        if (a == b) return true
        if (distance(a, b) <= allowedFor(b)) return true
        return samePokemonName(read, card)
    }

    // Endings printed after the Pokémon's name, often in a fancy font the phone misreads
    // (Ril, 2026-12-01: "Solgaleo GX" read as "SolgaleoX").
    private val suffixes = listOf("vmax", "vstar", "vunion", "gmax", "lvx", "gx", "ex", "v", "x")

    private fun allowedFor(name: String) = if (name.length >= 6) 2 else 1

    /**
     * Only the Pokémon's own name counts: words around it (like a misread
     * "STAGE 2") and endings like GX, EX or V are left out. "sTAGEZ) SolgaleoX"
     * holds "Solgaleo", so it matches "Solgaleo GX". A different Pokémon whose
     * name starts the same (Mewtwo for Mew) still doesn't match.
     */
    private fun samePokemonName(read: String, card: String): Boolean {
        val mega = PocketMatcher.isMega(card)
        val cardWords = words(card).let { all -> all.filter { it !in suffixes }.ifEmpty { all } }
            // A Mega card's "M" or "Mega" isn't part of the Pokémon's name ("M Gardevoir EX").
            .let { w -> if (mega && w.size > 1) w.drop(1) else w }
        val core = cardWords.joinToString("")
        if (core.length < 3) return false
        val size = cardWords.size
        val readWords = words(read)
        return readWords.indices.any { start ->
            val joined = readWords.drop(start).take(size).joinToString("")
            val trimmed = suffixes.firstOrNull { joined.length > it.length + 2 && joined.endsWith(it) }
                ?.let { joined.removeSuffix(it) }
            val plain = listOfNotNull(joined, trimmed)
            // The fancy Mega "M" is often read stuck onto the name ("MGardevoirEX") or as
            // another letter, so on a Mega card up to two letters in front are let go.
            val tries = if (!mega) plain else plain.flatMap { t ->
                val rest = t.removePrefix("mega")
                listOf(t, rest, rest.drop(1), rest.drop(2)).filter { it.length >= core.length - 1 }
            }
            tries.any { it == core || distance(it, core) <= allowedFor(core) }
        }
    }

    private fun words(s: String): List<String> =
        s.split(Regex("""[^\p{L}\p{N}]+""")).map(::tidyName).filter { it.isNotEmpty() }

    private fun tidyName(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .lowercase()
            .filter { it.isLetterOrDigit() }

    /** How many letters must change to turn [a] into [b] (Levenshtein distance). */
    private fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /** Card pictures are 63 × 88 mm. True if [width] × [height] is that shape (a picture of just the card). */
    fun isCardShaped(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        val ratio = width.toFloat() / height
        return kotlin.math.abs(ratio - 63f / 88f) <= 0.04f
    }
}
