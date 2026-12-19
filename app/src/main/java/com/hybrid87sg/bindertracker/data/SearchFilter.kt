package com.hybrid87sg.bindertracker.data

/**
 * What's ticked in the Search tab's Filter menu.
 *
 * Same rule as the binder page filter: inside one list any tick counts
 * (Fire or Water), across lists everything must match (Fire AND Illustration
 * rare). Quick picks work like separate lists, except "In my binders" and
 * "Not in my binders" together simply means both.
 */
data class SearchFilter(
    val quick: Set<Quick> = emptySet(),
    val picks: Map<Section, Set<String>> = emptyMap(),
) {
    enum class Quick(val label: String) {
        Mine("In my binders"),
        NotMine("Not in my binders"),
        Holo("✦ Holo & shiny"),
        Secret("Secret rares"),
    }

    /**
     * The lists you can tick several things in. Expansion values are
     * "set:sv02" for one expansion or "series:sv" for a whole series.
     * Kind values are TCGdex's words: "Pokemon", "Trainer", "Energy".
     */
    enum class Section(val title: String) {
        Expansion("Expansion"),
        Rarity("Rarity"),
        Type("Type"),
        Kind("Card kind"),
    }

    val count: Int get() = quick.size + picks.values.sumOf { it.size }
    val active: Boolean get() = count > 0
    fun picked(s: Section): Set<String> = picks[s].orEmpty()
    fun toggle(q: Quick) = copy(quick = if (q in quick) quick - q else quick + q)
    fun toggle(s: Section, v: String): SearchFilter {
        val now = picked(s).let { if (v in it) it - v else it + v }
        return copy(picks = if (now.isEmpty()) picks - s else picks + (s to now))
    }

    /** Saved as a short list of words, so it survives the phone unfolding. */
    fun save(): List<String> = quick.map { "q:${it.name}" } + picks.flatMap { (s, vs) -> vs.map { "s:${s.name}:$it" } }

    companion object {
        fun restore(saved: List<String>): SearchFilter = saved.fold(SearchFilter()) { f, w ->
            val parts = w.split(":", limit = 3)
            when {
                parts[0] == "q" && parts.size == 2 -> Quick.entries.firstOrNull { it.name == parts[1] }?.let { f.toggle(it) } ?: f
                parts[0] == "s" && parts.size == 3 -> Section.entries.firstOrNull { it.name == parts[1] }?.let { f.toggle(it, parts[2]) } ?: f
                else -> f
            }
        }

        fun kindLabel(kind: String): String = if (kind == "Pokemon") "Pokémon" else kind
    }
}

/** How many cards each choice in the Filter menu would give (taking the other ticks into account). */
data class SearchFilterCounts(
    val total: Int = 0,
    val quick: Map<SearchFilter.Quick, Int> = emptyMap(),
    val options: Map<SearchFilter.Section, Map<String, Int>> = emptyMap(),
)

/**
 * Turns the typed text + the filter into a database question. Kept free of
 * Android so tests can check it. Everything is passed as "?" arguments, so
 * nothing typed can change the question itself.
 */
object SearchSql {
    data class Where(val sql: String, val args: List<Any>)

    /** Cards in any binder on this phone. */
    private const val OWNED = "id IN (SELECT cardId FROM pockets WHERE cardId IS NOT NULL)"

    /**
     * A secret rare: numbered past the set's size, or letters in the number
     * (same as [Checklist.isSecret]). Sets with an unknown size have none.
     */
    const val SECRET = "(setOfficial > 0 AND (localId GLOB '*[^0-9]*' OR CAST(localId AS INTEGER) > setOfficial))"

    /**
     * [shiny] = the rarities that count as holo/shiny. [skip] leaves one list
     * out (to count its choices).
     */
    fun where(
        query: CardIndex.Companion.Query?,
        filter: SearchFilter,
        shiny: Collection<String>,
        skip: SearchFilter.Section? = null,
    ): Where {
        val parts = mutableListOf<String>()
        val args = mutableListOf<Any>()
        if (query != null) {
            if (query.name.isNotEmpty()) {
                parts += "name LIKE '%' || ? || '%'"; args.add(query.name)
            }
            if (query.number != null) {
                // Also reprints that show it as their old number (Classic Charizard says 4/102).
                val reprints = ClassicNumbers.idsWithNumber(query.number)
                val alsoIds = if (reprints.isEmpty()) "" else " OR id IN (${reprints.joinToString(",") { "?" }})"
                parts += "(localId = ? OR ltrim(localId, '0') = ltrim(?, '0')$alsoIds)"; args.add(query.number); args.add(query.number)
                args.addAll(reprints)
            }
        }
        val q = filter.quick
        val mine = SearchFilter.Quick.Mine in q
        val notMine = SearchFilter.Quick.NotMine in q
        if (mine && !notMine) parts += OWNED
        if (notMine && !mine) parts += "NOT $OWNED"
        if (SearchFilter.Quick.Holo in q) parts += inList("rarity", shiny.toList(), args)
        if (SearchFilter.Quick.Secret in q) parts += SECRET
        for ((s, picked) in filter.picks) {
            if (s == skip || picked.isEmpty()) continue
            parts += when (s) {
                SearchFilter.Section.Expansion -> {
                    val sets = picked.filter { it.startsWith("set:") }.map { it.removePrefix("set:") }
                    val series = picked.filter { it.startsWith("series:") }.map { it.removePrefix("series:") }
                    "(" + listOfNotNull(
                        sets.takeIf { it.isNotEmpty() }?.let { inList("setId", it, args) },
                        series.takeIf { it.isNotEmpty() }?.let { inList("seriesId", it, args) },
                    ).ifEmpty { listOf("0") }.joinToString(" OR ") + ")"
                }
                SearchFilter.Section.Rarity -> inList("rarity", picked.toList(), args)
                // types is "Fire" or "Water,Psychic", so look for ",Fire," inside ",Water,Psychic,".
                SearchFilter.Section.Type -> "(" + picked.joinToString(" OR ") { t ->
                    args.add("%,$t,%"); "(',' || types || ',') LIKE ?"
                } + ")"
                SearchFilter.Section.Kind -> inList("category", picked.toList(), args)
            }
        }
        return Where(if (parts.isEmpty()) "1" else parts.joinToString(" AND "), args)
    }

    /**
     * The order: when a name is typed, names that START with it first (as
     * before). With nothing typed, newest expansion first, then card number.
     */
    fun orderBy(query: CardIndex.Companion.Query?, args: MutableList<Any>): String = when {
        query != null && query.name.isNotEmpty() && query.number == null -> {
            args.add(query.name)
            "CASE WHEN name LIKE ? || '%' THEN 0 ELSE 1 END, name, setName"
        }
        query != null -> "name, setName"
        else -> "seriesOrder DESC, setId, (localId GLOB '*[^0-9]*'), CAST(localId AS INTEGER), localId"
    }

    private fun inList(column: String, values: List<String>, args: MutableList<Any>): String {
        if (values.isEmpty()) return "0"
        args.addAll(values)
        return "$column IN (" + values.joinToString(",") { "?" } + ")"
    }
}
