package com.hybrid87sg.bindertracker.scan

import java.text.Normalizer

/**
 * Checks that a picture you chose for a card ("Use my picture") really shows
 * that card, so random photos can't be added by mistake.
 *
 * These cards have no official picture to compare with, so instead it reads
 * the card the same way scanning does:
 *  1. Card shape: is there a card in the picture? (see PictureChecker)
 *  2. Number: is this card's number printed on it, e.g. 017/088?
 *  3. Name: is this card's name printed on it?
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
        val outcome: Outcome
            get() = when {
                shape != Mark.Ok -> Outcome.NotThisCard
                number == Mark.Ok && name == Mark.Ok -> Outcome.Match
                // Right name, other number: reprint sets (like the Classic Collections)
                // print the original card's number, e.g. Uxie 43/146 in a set where it's 010.
                // So you decide, instead of the picture being refused.
                number == Mark.Wrong && name == Mark.Ok -> Outcome.Unsure
                number == Mark.Wrong -> Outcome.NotThisCard
                number == Mark.Ok -> Outcome.Unsure
                name == Mark.Ok -> Outcome.Unsure
                else -> Outcome.NotThisCard
            }
    }

    /** No card in the picture: the other two checks are skipped. */
    val noCard = Result(Mark.Wrong, Mark.Skipped, Mark.Skipped)

    /**
     * Compares the text read from the picture ([lines]) with the card's own
     * [cardNumber] (e.g. "017" or "TG05") and [cardName].
     */
    fun judge(lines: List<TextLine>, cardNumber: String, cardName: String): Result {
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

        // Name: any line holding the card's name wins; otherwise the name at the top.
        val nameLine = sorted.firstOrNull { line -> CardTextParser.cleanName(line.text)?.let { sameName(it, cardName) } == true }
        val topName = sorted.firstNotNullOfOrNull { CardTextParser.cleanName(it.text) }
        val name = when {
            nameLine != null -> Mark.Ok
            topName != null -> Mark.Wrong
            else -> Mark.Unread
        }
        val shownName = nameLine?.let { CardTextParser.cleanName(it.text) } ?: topName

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
     * matter, one can hold the other ("Pikachu" in "Pikachu ex"), and a letter
     * or two may be read wrong in longer names.
     */
    fun sameName(read: String, card: String): Boolean {
        val a = tidyName(read)
        val b = tidyName(card)
        if (a.length < 3 || b.length < 3) return false
        if (a == b || a.contains(b) || b.contains(a)) return true
        val allowed = if (b.length >= 6) 2 else 1
        return distance(a, b) <= allowed
    }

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
