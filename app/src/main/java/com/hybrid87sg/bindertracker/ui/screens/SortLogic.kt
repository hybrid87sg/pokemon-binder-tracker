package com.hybrid87sg.bindertracker.ui.screens

import android.content.Context
import com.hybrid87sg.bindertracker.data.CardFact
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * "Sort by" in the binder page's Filter menu.
 *
 * Sorting is only a way of looking: the cards are laid out in the chosen order
 * on separate "Sorted" pages, and nothing in the binder moves. (Ril's rule:
 * the app never changes where cards are; only the people using the binder do.)
 *
 * Kept free of screen code so tests can check it.
 */
object SortLogic {

    enum class By(val label: String, val hint: String, val up: String, val down: String) {
        Binder("Binder order", "Your pockets as they are", "", ""),
        Number("Number", "The number printed on the card", "1 → 999", "999 → 1"),
        Collected("Date collected", "When you put it in the binder", "Oldest first", "Newest first"),
        Release("Release date", "Expansion release order", "Oldest first", "Newest first"),
        Type("Pokémon type", "Grass → Fire → Water …", "Grass first", "Colorless first"),
        Kind("Card type", "Pokémon, Trainer, Energy", "Pokémon first", "Energy first"),
    }

    /** What's chosen. [reverse] = the second direction button (999 → 1, Newest first, …). */
    data class Sort(val by: By = By.Binder, val reverse: Boolean = false) {
        val active: Boolean get() = by != By.Binder

        fun save(): String = "${by.name}:${if (reverse) "down" else "up"}"

        companion object {
            fun restore(saved: String?): Sort {
                val parts = saved?.split(":") ?: return Sort()
                val by = By.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: return Sort()
                return Sort(by, parts.getOrNull(1) == "down")
            }
        }
    }

    /**
     * [items] in the chosen order. They should come in binder order: cards
     * that tie (same number, same date…) stay in binder order. Cards we know
     * nothing about for this sort (no type yet, unknown expansion) go last,
     * whichever direction is picked.
     */
    fun sorted(items: List<FilterLogic.Item>, sort: Sort, facts: Map<String, CardFact> = emptyMap()): List<FilterLogic.Item> {
        if (!sort.active) return items
        // Each card's main key (null = unknown, goes last) and a tie-breaker.
        fun main(i: FilterLogic.Item): Long? = when (sort.by) {
            By.Binder -> 0L
            By.Number -> numberValue(i.number)
            // Cards from before dates were kept count as the oldest.
            By.Collected -> i.addedAt ?: 0L
            By.Release -> i.seriesOrder.takeIf { it > 0 }?.toLong()
            By.Type -> typeRank(i, facts[i.cardId])?.toLong()
            By.Kind -> kindRank(i, facts[i.cardId])?.toLong()
        }
        val tie: Comparator<FilterLogic.Item> = when (sort.by) {
            By.Number -> compareBy<FilterLogic.Item> { it.seriesOrder }.thenBy { it.number }
            By.Collected -> Comparator { _, _ -> 0 }
            else -> compareBy<FilterLogic.Item> { numberValue(it.number) ?: Long.MAX_VALUE }.thenBy { it.number }
        }
        val known = items.filter { main(it) != null }
        val unknown = items.filter { main(it) == null }
        val byMain = compareBy<FilterLogic.Item> { main(it)!! }
        val order = (if (sort.reverse) byMain.reversed() else byMain).then(tie)
        return known.sortedWith(order) + unknown.sortedWith(tie)
    }

    /**
     * The short line under each card on the Sorted pages: "#025", "3 Dec",
     * "Fire". [datesSince] = when this phone started keeping dates, for cards
     * that were in the binder before then.
     */
    fun label(item: FilterLogic.Item, by: By, fact: CardFact?, datesSince: Long, locale: Locale = Locale.getDefault()): String = when (by) {
        By.Binder -> ""
        By.Number -> if (item.number.isBlank()) "No number" else "#${item.number}"
        By.Collected -> {
            val day = SimpleDateFormat("d MMM", locale)
            val at = item.addedAt
            if (at == null || at <= 0L) "Before ${day.format(Date(datesSince))}"
            else if (sameYear(at, datesSince)) day.format(Date(at))
            else SimpleDateFormat("d MMM yyyy", locale).format(Date(at))
        }
        By.Release -> item.setName.ifBlank { "Unknown expansion" }
        By.Type -> when (kind(item, fact)) {
            "trainer" -> "Trainer"
            "energy" -> "Energy"
            else -> types(item, fact).firstOrNull() ?: "Type unknown"
        }
        By.Kind -> FilterLogic.kindLabel(kind(item, fact)) ?: "Kind unknown"
    }

    /** The digits of a card number as a number: "025" -> 25, "TG05" -> 5, "SWSH001" -> 1. None -> null. */
    fun numberValue(number: String): Long? = Regex("""\d+""").find(number)?.value?.take(9)?.toLongOrNull()

    // Energy types: from the card list on the phone, or failing that the details Filter downloads.
    private fun types(item: FilterLogic.Item, fact: CardFact?): List<String> =
        item.types.split(",").map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { fact?.types.orEmpty() }

    private fun kind(item: FilterLogic.Item, fact: CardFact?): String? =
        item.category.ifBlank { null }?.lowercase() ?: fact?.category?.lowercase()

    /** Grass, Fire, Water … Colorless (as printed on cards), then Trainers, then Energy. */
    private fun typeRank(item: FilterLogic.Item, fact: CardFact?): Int? {
        val kind = kind(item, fact)
        if (kind == "trainer") return 100
        if (kind == "energy") return 101
        val first = types(item, fact).firstOrNull() ?: return null
        return FilterLogic.Types.indexOfFirst { it.first.equals(first, ignoreCase = true) }.takeIf { it >= 0 } ?: 99
    }

    private fun kindRank(item: FilterLogic.Item, fact: CardFact?): Int? = when (kind(item, fact)) {
        "pokemon" -> 0
        "trainer" -> 1
        "energy" -> 2
        else -> null
    }

    private fun sameYear(a: Long, b: Long): Boolean {
        val y = SimpleDateFormat("yyyy", Locale.ROOT)
        return y.format(Date(a)) == y.format(Date(b))
    }
}

/**
 * This phone's Sort by choice for each binder, and the day it started saving
 * when cards go in. Like Main/Master set, it's personal: never sent online.
 */
class SortPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("sort", Context.MODE_PRIVATE)

    fun get(binderId: String): SortLogic.Sort = SortLogic.Sort.restore(prefs.getString(binderId, null))

    fun set(binderId: String, sort: SortLogic.Sort) {
        prefs.edit().putString(binderId, sort.save()).apply()
    }

    /** When this phone first had the sort update: cards already in binders then show "Before <that day>". */
    val datesSince: Long
        get() = prefs.getLong(KEY_SINCE, 0L).takeIf { it > 0 } ?: System.currentTimeMillis().also {
            prefs.edit().putLong(KEY_SINCE, it).apply()
        }

    private companion object {
        const val KEY_SINCE = "dates_since"
    }
}
