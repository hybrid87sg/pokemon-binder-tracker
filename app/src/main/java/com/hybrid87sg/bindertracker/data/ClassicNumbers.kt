package com.hybrid87sg.bindertracker.data

/**
 * Reprint sets whose cards show the number from their ORIGINAL set.
 *
 * The 30th Classic Collection (Ril, 2026-12-18) reprints 30 famous cards with
 * a gold border and a "30" stamp, but each one still says its old number:
 * Classic Charizard (TCGdex "30th-c-001") says 4/102, like the 1999 Base Set
 * Charizard. TCGdex only knows them as 001 to 030, so without this table a
 * scan of "4/102" only ever finds the old card.
 *
 * Read off the cards themselves (app/src/main/assets/card-art/).
 * Plain Kotlin, no phone needed, so it can be tested on a computer.
 */
object ClassicNumbers {

    /** The number printed on a reprint: [number] out of [total] ("4" and 102 for 4/102). */
    data class Printed(val number: String, val total: Int)

    private val printed: Map<String, Printed> = listOf(
        "30th-c-001" to "4/102",    // Charizard
        "30th-c-002" to "5/109",    // Delcatty
        "30th-c-003" to "11/113",   // Metagross
        "30th-c-004" to "11/101",   // Genesect EX
        "30th-c-005" to "18/132",   // Misty
        "30th-c-006" to "19/109",   // Dark Tyranitar
        "30th-c-007" to "25/111",   // Sneasel
        "30th-c-008" to "33/181",   // Pikachu & Zekrom GX
        "30th-c-009" to "41/122",   // Greninja BREAK
        "30th-c-010" to "43/146",   // Uxie
        "30th-c-011" to "47/127",   // Crobat G
        "30th-c-012" to "50/185",   // Raikou
        "30th-c-013" to "57/111",   // Buzzwole GX
        "30th-c-014" to "58/102",   // Pikachu
        "30th-c-015" to "69/132",   // Erika's Jigglypuff
        "30th-c-016" to "85/124",   // Rayquaza EX
        "30th-c-017" to "89/149",   // Solgaleo GX
        "30th-c-018" to "94/102",   // Gengar
        "30th-c-019" to "99/102",   // Darkrai & Cresselia LEGEND (Darkrai half)
        "30th-c-020" to "100/102",  // Darkrai & Cresselia LEGEND (Cresselia half)
        "30th-c-021" to "101/101",  // N
        "30th-c-022" to "106/106",  // Palkia
        "30th-c-023" to "106/160",  // M Gardevoir EX
        "30th-c-024" to "106/105",  // Shining Celebi
        "30th-c-025" to "108/115",  // Scizor ex
        "30th-c-026" to "114/264",  // Mew VMAX
        "30th-c-027" to "123/172",  // Arceus VSTAR
        "30th-c-028" to "138/202",  // Zacian V
        "30th-c-029" to "149/147",  // Lugia
        "30th-c-030" to "203/193",  // Magikarp
    ).associate { (id, text) ->
        id to Printed(text.substringBefore('/'), text.substringAfter('/').toInt())
    }

    /** "025" and "25" are the same number. */
    private fun key(number: String): String = number.uppercase().trimStart('0').ifEmpty { "0" }

    /** The number printed on [cardId], or null if it prints its own TCGdex number. */
    fun printed(cardId: String): Printed? = printed[cardId]

    /** True for a reprint that shows its original set's number. */
    fun isReprint(cardId: String): Boolean = cardId in printed

    /** The reprints that show [number] (and [total], if it was read), e.g. "4" -> Classic Charizard. */
    fun idsWithNumber(number: String, total: Int? = null): List<String> {
        val wanted = key(number)
        return printed.filter { (_, p) -> key(p.number) == wanted && (total == null || p.total == total) }.keys.toList()
    }

    /** The number the scanner should compare with: the printed one for a reprint. */
    fun numberOf(card: Card): String = printed[card.id]?.number ?: card.number

    /** The set size printed after the slash: the original set's for a reprint. */
    fun totalOf(card: Card): Int = printed[card.id]?.total ?: card.setOfficial

    /**
     * [card] and its look-alike among [candidates]: a Classic reprint and the
     * old card it copies (same name, and the reprint prints the old card's
     * number and set size). Returned as (reprint, original), or null if
     * [card] has no look-alike there. The camera then has to look for the
     * Pikachu "30" logo to tell them apart (see scan/ClassicStamp).
     */
    fun twin(card: Card, candidates: List<Card>): Pair<Card, Card>? {
        fun same(reprint: Card, original: Card): Boolean {
            val p = printed[reprint.id] ?: return false
            return !isReprint(original.id) && key(original.number) == key(p.number) &&
                original.setOfficial == p.total && original.name.equals(reprint.name, ignoreCase = true)
        }
        return if (isReprint(card.id)) {
            candidates.firstOrNull { same(card, it) }?.let { card to it }
        } else {
            candidates.firstOrNull { same(it, card) }?.let { it to card }
        }
    }

    /** The first look-alike pair in [cards] (see [twin]), or null. */
    fun pairIn(cards: List<Card>): Pair<Card, Card>? = cards.firstNotNullOfOrNull { twin(it, cards) }
}
