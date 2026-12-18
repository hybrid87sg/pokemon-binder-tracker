package com.hybrid87sg.bindertracker.scan

import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.ClassicNumbers
import java.text.Normalizer

/**
 * Decides which card from the card index is in a pocket, from what the
 * camera read. It only answers when it's fairly sure: the number printed on
 * the card AND its name must both match. Otherwise the pocket is left for
 * the person to choose, which is better than filling in a wrong card.
 */
object PocketMatcher {

    fun pick(read: ReadCard, candidates: List<Card>): Card? {
        val number = read.number?.let(::numberKey) ?: return null
        val name = read.name?.let(::simplify)?.takeIf { it.length >= 3 } ?: return null
        // A reprint like 30th Classic Charizard is checked against the number printed on it
        // (4/102), and comes before the original: Ril collects the Classic cards, and the
        // two look the same to the camera.
        val sameNumber = candidates.filter { numberKey(ClassicNumbers.numberOf(it)) == number }
            .sortedByDescending { ClassicNumbers.isReprint(it.id) }
        // Exact name first ("Pikachu" = "Pikachu"), then a close one
        // (the camera read "Charizard" but the card is "Charizard ex").
        return sameNumber.firstOrNull { simplify(it.name) == name }
            ?: sameNumber.firstOrNull { sameApartFromSuffix(simplify(it.name), name) }
            // Then the closest by the looser check (a Mega "M" stuck on beats one wrong letter).
            ?: sameNumber.mapNotNull { c -> nameScore(c.name, read.name)?.let { c to it } }.minByOrNull { it.second }?.first
    }

    /**
     * The cards whose name matches what was read (exactly, or apart from an
     * ending like "ex"). The picture then only has to choose between these.
     */
    fun sameName(readName: String, candidates: List<Card>): List<Card> {
        val name = simplify(readName).takeIf { it.length >= 3 } ?: return emptyList()
        // An ending was read clearly ("Charizard ex"): cards with exactly that name come first,
        // so "Charizard" (a different card) isn't mixed in. Without an ending, both stay,
        // because the small "ex" is often missed.
        if (name != core(readName)) {
            candidates.filter { simplify(it.name) == name }.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return candidates.filter { simplify(it.name).let { n -> n == name || sameApartFromSuffix(n, name) } || samePokemon(it.name, readName) }
    }

    // A Mega Pokémon's name starts with a fancy "M" (older cards: "M Gardevoir EX") or "Mega".
    private val megaWords = setOf("m", "mega")

    /**
     * The Pokémon's own name, simplified: endings like EX or VMAX (even stuck
     * on, "GardevoirEX") and the Mega "M" in front are left out.
     * "M Gardevoir EX" -> "gardevoir", "Charizard VMAX" -> "charizard".
     */
    fun core(name: String): String {
        var words = words(name)
        while (words.size > 1 && words.last() in suffixes) words = words.dropLast(1)
        if (words.size > 1 && words.first() in megaWords) words = words.drop(1)
        var joined = words.joinToString("")
        suffixes.sortedByDescending { it.length }
            .firstOrNull { joined.length > it.length + 3 && joined.endsWith(it) }
            ?.let { joined = joined.removeSuffix(it) }
        return joined
    }

    /**
     * The reading with its first word left off, then the first two, and so on
     * ("Stagel Nidorina" -> "Nidorina"), for when a misread label in front of
     * the name stops it being found. Only parts of 3+ letters.
     */
    fun withoutLeadingWords(name: String): List<String> {
        val parts = name.trim().split(Regex("""\s+"""))
        return (1 until parts.size).map { parts.drop(it).joinToString(" ") }.filter { simplify(it).length >= 3 }
    }

    /** True for a Mega Pokémon's card ("M Gardevoir EX", "Mega Lucario ex"). */
    fun isMega(name: String): Boolean = words(name).let { it.size > 1 && it.first() in megaWords }

    /**
     * Looser check for the camera's reading of a name: the Pokémon's own
     * name must match (one wrong letter is fine in longer names), and endings
     * don't matter. On a Mega card the fancy "M" is often read stuck onto
     * the name ("MGardevoir") or as another letter, so up to two extra
     * letters in front are allowed there. "Mew" and "Mewtwo" still never mix.
     */
    fun samePokemon(cardName: String, readName: String): Boolean = nameScore(cardName, readName) != null

    /**
     * How well a reading fits a card name by [samePokemon]: 0 = the same
     * Pokémon name, 1 = a Mega card with its "M" read stuck on, 2 = one
     * letter off. Null = not this card.
     */
    fun nameScore(cardName: String, readName: String): Int? {
        val card = core(cardName)
        val read = core(readName)
        if (card.length < 3 || read.length < 3) return null
        if (read == card) return 0
        if (isMega(cardName)) {
            val rest = read.removePrefix("mega")
            if (rest == card) return 1
            if (rest.length - card.length in 1..2 && rest.endsWith(card)) return 1
        }
        if (closeEnough(read, card)) return 2
        return null
    }

    /**
     * Card names worth searching for when a reading found nothing (a letter
     * was misread, or a Mega "M" was stuck on): the names from [allNames]
     * that match it by [samePokemon].
     */
    fun closestNames(readName: String, allNames: List<String>): List<String> =
        allNames.filter { samePokemon(it, readName) }

    // One wrong letter is allowed in names of 6 letters or more ("Charlzard").
    private fun closeEnough(a: String, b: String): Boolean =
        b.length >= 6 && kotlin.math.abs(a.length - b.length) <= 1 && distance(a, b) <= 1

    private fun words(s: String): List<String> =
        s.split(Regex("""[^\p{L}\p{N}]+""")).map(::simplify).filter { it.isNotEmpty() }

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

    // Endings printed after a Pokémon's name, like "Charizard ex" or "Pikachu VMAX".
    // Only these count as "close", so "Mew" and "Mewtwo" never get mixed up.
    private val suffixes = setOf("ex", "gx", "v", "vmax", "vstar", "vunion", "break", "lvx", "prime", "star")

    /** True when one name is the other plus a known ending ("charizard" / "charizardex"). */
    fun sameApartFromSuffix(a: String, b: String): Boolean {
        val (short, long) = if (a.length <= b.length) a to b else b to a
        return long.startsWith(short) && long.removePrefix(short) in suffixes
    }

    /** "025" and "25" are the same number; letters like "TG" stay. */
    fun numberKey(number: String): String = number.uppercase().trimStart('0').ifEmpty { "0" }

    /** "Pokémon Farfetch'd" -> "pokemonfarfetchd": ignores accents, capitals and spaces. */
    fun simplify(name: String): String =
        Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .filter { it.isLetterOrDigit() }
}
