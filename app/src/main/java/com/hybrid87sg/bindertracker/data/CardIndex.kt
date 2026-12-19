package com.hybrid87sg.bindertracker.data

import android.content.Context
import androidx.core.content.edit
import androidx.sqlite.db.SimpleSQLiteQuery
import com.hybrid87sg.bindertracker.tcgdex.Tcgdex

/**
 * The searchable list of all cards, kept on the phone.
 *
 * It's downloaded from TCGdex the first time the app runs, then refreshed
 * weekly (new sets come out every few months). Searching never needs the
 * internet once it's downloaded.
 */
class CardIndex(context: Context, private val dao: CardDao) {
    private val prefs = context.getSharedPreferences("card_index", Context.MODE_PRIVATE)

    val countFlow = dao.observeCount()

    /** When the list was last downloaded (milliseconds), or 0 if never. */
    val lastUpdated: Long get() = prefs.getLong(KEY_UPDATED, 0L)

    suspend fun needsRefresh(): Boolean =
        dao.count() == 0 || System.currentTimeMillis() - lastUpdated > REFRESH_AFTER_MS ||
            // Downloaded in an older format: get it again so the filters work.
            prefs.getInt(KEY_FORMAT, 1) < FORMAT

    /**
     * Downloads the latest list and replaces the old one. The old list keeps
     * working until the new one is complete, then is swapped in one go.
     * [onProgress] gets 0.0 to 1.0.
     */
    suspend fun refresh(onProgress: (Float) -> Unit = {}) {
        val cards = Tcgdex.downloadCardIndex(onProgress)
        onProgress(0.92f)
        dao.replaceAll(cards)
        onProgress(1f)
        prefs.edit { putLong(KEY_UPDATED, System.currentTimeMillis()); putInt(KEY_FORMAT, FORMAT) }
    }

    /**
     * Finds cards by name, number, or both. Examples:
     * "pikachu", "025/165", "#25", "charizard 4".
     */
    suspend fun search(query: String, seriesId: String = "", setId: String = "", limit: Int = 100): List<Card> {
        val parsed = parseQuery(query) ?: return emptyList()
        return if (parsed.number != null) {
            // Reprints that show this as their old number (Classic Charizard says 4/102) come first.
            val reprints = ClassicNumbers.idsWithNumber(parsed.number).takeIf { it.isNotEmpty() }?.let { dao.getMany(it) }.orEmpty()
                .filter { (setId.isEmpty() || it.setId == setId) && (seriesId.isEmpty() || it.seriesId == seriesId) && it.name.contains(parsed.name, ignoreCase = true) }
            reprints + dao.searchByNumber(parsed.number, parsed.name, limit = limit, seriesId = seriesId, setId = setId)
        } else {
            dao.searchByName(parsed.name, limit = limit, seriesId = seriesId, setId = setId)
        }
    }

    /**
     * The Search tab with its Filter: [text] can be empty when a filter is
     * on (then every matching card, newest expansion first). [isShiny] says
     * which rarities count for "Holo & shiny".
     */
    suspend fun filtered(text: String, filter: SearchFilter, isShiny: (String) -> Boolean, limit: Int = 100): List<Card> {
        val query = parseQuery(text)
        if (query == null && !filter.active) return emptyList()
        val where = SearchSql.where(query, filter, shinyRarities(isShiny))
        val args = where.args.toMutableList()
        val order = SearchSql.orderBy(query, args)
        args.add(limit)
        return dao.cardsWhere(SimpleSQLiteQuery("SELECT * FROM cards WHERE ${where.sql} ORDER BY $order LIMIT ?", args.toTypedArray()))
    }

    /** How many cards match in all, and how many each choice in the Filter menu would give. */
    suspend fun filterCounts(text: String, filter: SearchFilter, isShiny: (String) -> Boolean): SearchFilterCounts {
        val query = parseQuery(text)
        val shiny = shinyRarities(isShiny)
        suspend fun count(w: SearchSql.Where): Int =
            dao.countsWhere(SimpleSQLiteQuery("SELECT '' AS value, COUNT(*) AS n FROM cards WHERE ${w.sql}", w.args.toTypedArray()))
                .firstOrNull()?.n ?: 0
        suspend fun groups(column: String, s: SearchFilter.Section): Map<String, Int> {
            val w = SearchSql.where(query, filter, shiny, skip = s)
            return dao.countsWhere(
                SimpleSQLiteQuery("SELECT $column AS value, COUNT(*) AS n FROM cards WHERE ${w.sql} AND $column != '' GROUP BY $column", w.args.toTypedArray()),
            ).associate { it.value to it.n }
        }
        val total = count(SearchSql.where(query, filter, shiny))
        // Each quick pick's number = what you'd get with it ticked (and everything else as it is).
        // "In my binders" and "Not in my binders" each count without the other.
        val quick = SearchFilter.Quick.entries.associateWith { q ->
            val other = when (q) {
                SearchFilter.Quick.Mine -> SearchFilter.Quick.NotMine
                SearchFilter.Quick.NotMine -> SearchFilter.Quick.Mine
                else -> null
            }
            count(SearchSql.where(query, filter.copy(quick = filter.quick - setOfNotNull(other) + q), shiny))
        }
        val sets = groups("setId", SearchFilter.Section.Expansion)
        // A dual-type card is counted under both of its types.
        val types = mutableMapOf<String, Int>()
        groups("types", SearchFilter.Section.Type).forEach { (combo, n) ->
            combo.split(",").filter { it.isNotBlank() }.forEach { types[it] = (types[it] ?: 0) + n }
        }
        return SearchFilterCounts(
            total = total,
            quick = quick,
            options = mapOf(
                SearchFilter.Section.Expansion to sets,
                SearchFilter.Section.Rarity to groups("rarity", SearchFilter.Section.Rarity),
                SearchFilter.Section.Type to types,
                SearchFilter.Section.Kind to groups("category", SearchFilter.Section.Kind),
            ),
        )
    }

    // The rarities that count as holo/shiny, worked out once from the card list.
    private var shinyCache: Pair<Int, List<String>>? = null
    private suspend fun shinyRarities(isShiny: (String) -> Boolean): List<String> {
        val count = dao.count()
        shinyCache?.takeIf { it.first == count }?.let { return it.second }
        return dao.rarities().filter(isShiny).also { shinyCache = count to it }
    }

    /** Every series, newest first, for the series filter. */
    suspend fun series(): List<SeriesOption> = dao.series()

    /** Every expansion, newest first, grouped by series, for the expansion filter. */
    suspend fun expansions(): List<ExpansionOption> = dao.expansions()

    suspend fun get(id: String): Card? = dao.get(id)

    /** Many cards at once, by ID (in batches, because SQLite limits how many IDs one question can hold). */
    suspend fun getMany(ids: Collection<String>): List<Card> =
        ids.distinct().chunked(900).flatMap { dao.getMany(it) }

    companion object {
        private const val KEY_UPDATED = "updated_at"
        private const val KEY_FORMAT = "format"
        // 2 = cards include their series. 3 = expansions are in release order too.
        // 4 = cards include their rarity and their set's size (Missing cards page).
        // 5 = cards include their energy types and kind (Search tab filter).
        private const val FORMAT = 5
        private const val REFRESH_AFTER_MS = 7L * 24 * 60 * 60 * 1000 // one week

        /** What the person typed, split into a name part and a card number. */
        data class Query(val name: String, val number: String?)

        /**
         * "Pikachu 025/165" -> name "Pikachu", number "025".
         * The part after "/" is the set size, which we don't need.
         */
        fun parseQuery(text: String): Query? {
            val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return null
            var number: String? = null
            val nameWords = mutableListOf<String>()
            for (word in words) {
                val cleaned = word.removePrefix("#").substringBefore("/")
                if (number == null && cleaned.isNotEmpty() && cleaned.any { it.isDigit() } &&
                    cleaned.all { it.isLetterOrDigit() } && cleaned.first().isDigit()
                ) {
                    number = cleaned
                } else {
                    nameWords += word
                }
            }
            return Query(name = nameWords.joinToString(" "), number = number)
        }
    }
}
