package com.hybrid87sg.bindertracker.tcgdex

import com.hybrid87sg.bindertracker.data.Card
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Talks to TCGdex (https://tcgdex.dev), a free, open card database.
 * No account or API key is needed.
 */
object Tcgdex {
    private const val BASE = "https://api.tcgdex.net/v2/en"

    /**
     * Downloads every English card (about 24,000) with its set and series names.
     * [onProgress] gets a rough 0.0 to 0.9 as the pieces arrive (the last
     * 10% is saving them on the phone, done by the caller).
     */
    suspend fun downloadCardIndex(onProgress: (Float) -> Unit = {}): List<Card> = withContext(Dispatchers.IO) {
        // Each part of the download moves the bar along its own stretch.
        fun step(from: Float, to: Float, done: Int, total: Int) =
            onProgress(from + (to - from) * done / total.coerceAtLeast(1))
        onProgress(0f)
        val setsJson = get("$BASE/sets")
        val sets = parseSetNames(setsJson)
        // Which series each set belongs to: one small download per series (about 20).
        val seriesOfSet = mutableMapOf<String, SeriesInfo>()
        val seriesList = parseSeriesList(get("$BASE/series"))
        seriesList.forEachIndexed { seriesIndex, (id, name) ->
            step(0.02f, 0.2f, seriesIndex, seriesList.size)
            runCatching { parseSeriesSets(get("$BASE/series/${URLEncoder.encode(id, "UTF-8")}")) }
                .getOrDefault(emptyList())
                .forEachIndexed { setIndex, setId -> seriesOfSet[setId] = SeriesInfo(id, name, releaseOrder(seriesIndex, setIndex)) }
        }
        val official = runCatching { parseSetOfficialCounts(setsJson) }.getOrDefault(emptyMap())
        // Rarity isn't in the card list, so ask for each rarity's cards (about 40 small lists).
        // If this fails the cards still work; the Missing cards page just can't group by rarity.
        val rarityOf = mutableMapOf<String, String>()
        val rarities = runCatching { parseRarityNames(get("$BASE/rarities")) }.getOrDefault(emptyList())
        rarities.forEachIndexed { i, rarity ->
            step(0.2f, 0.55f, i, rarities.size)
            runCatching { parseRarityCards(get("$BASE/rarities/${encodePath(rarity)}")) }
                .getOrDefault(emptyList())
                .forEach { id -> rarityOf[id] = rarity }
        }
        // Energy types work the same way: about 11 lists, one per type (for the Search filter).
        val typesOf = mutableMapOf<String, MutableList<String>>()
        val typeNames = runCatching { parseRarityNames(get("$BASE/types")) }.getOrDefault(emptyList())
        typeNames.forEachIndexed { i, type ->
            step(0.55f, 0.72f, i, typeNames.size)
            runCatching { parseRarityCards(get("$BASE/types/${encodePath(type)}")) }
                .getOrDefault(emptyList())
                .forEach { id -> typesOf.getOrPut(id) { mutableListOf() } += type }
        }
        // Trainer and Energy cards (2 lists). Every other card with a type is a Pokémon.
        val kindOf = mutableMapOf<String, String>()
        listOf("Trainer", "Energy").forEach { kind ->
            runCatching { parseRarityCards(get("$BASE/categories/$kind")) }
                .getOrDefault(emptyList())
                .forEach { id -> kindOf[id] = kind }
        }
        onProgress(0.75f)
        val cardsJson = get("$BASE/cards")
        onProgress(0.88f)
        parseCardList(cardsJson, sets, seriesOfSet).map { card ->
            val types = typesOf[card.id].orEmpty()
            card.copy(
                rarity = rarityOf[card.id].orEmpty(),
                setOfficial = official[card.setId] ?: 0,
                types = types.joinToString(","),
                category = categoryOf(kindOf[card.id], types),
            )
        }
    }

    /** "Trainer"/"Energy" from TCGdex's lists; otherwise a card with a type is a Pokémon; else unknown (""). */
    fun categoryOf(listed: String?, types: List<String>): String = listed ?: if (types.isNotEmpty()) "Pokemon" else ""

    /** Spaces as %20 (not "+"), because this goes in the address itself, e.g. "Rare%20Holo". */
    private fun encodePath(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** [{"id":"base1",...,"cardCount":{"total":102,"official":102}}] -> {"base1": 102} */
    fun parseSetOfficialCounts(json: String): Map<String, Int> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { i ->
            val set = array.getJSONObject(i)
            val official = set.optJSONObject("cardCount")?.optInt("official", 0) ?: 0
            if (official > 0) set.getString("id") to official else null
        }.toMap()
    }

    /** ["Common","Uncommon","Rare Holo",...] -> the same list. */
    fun parseRarityNames(json: String): List<String> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { array.optString(it).ifEmpty { null } }
    }

    /** {"name":"Rare","cards":[{"id":"base1-17",...}]} (or just the list) -> card ids. */
    fun parseRarityCards(json: String): List<String> {
        val trimmed = json.trimStart()
        val cards = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("cards") ?: JSONArray()
        return (0 until cards.length()).mapNotNull { cards.optJSONObject(it)?.optString("id")?.ifEmpty { null } }
    }

    /** A series, e.g. "swsh" / "Sword & Shield"; [order] counts up from the oldest (see [releaseOrder]). */
    data class SeriesInfo(val id: String, val name: String, val order: Int)

    /**
     * One number that sorts both series and the expansions inside them by release:
     * series 3, expansion 7 -> 3007. TCGdex lists both oldest first, so a bigger
     * number is newer. A series never has anywhere near 1,000 expansions.
     */
    fun releaseOrder(seriesIndex: Int, setIndex: Int): Int = seriesIndex * 1000 + setIndex

    /** [{"id":"base","name":"Base"},...] -> [("base", "Base"), ...] in TCGdex's order (oldest first). */
    fun parseSeriesList(json: String): List<Pair<String, String>> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i -> array.getJSONObject(i).let { it.getString("id") to it.getString("name") } }
    }

    /** {"id":"swsh","sets":[{"id":"swsh1"},...]} -> ["swsh1", ...] */
    fun parseSeriesSets(json: String): List<String> {
        val sets = JSONObject(json).optJSONArray("sets") ?: return emptyList()
        return (0 until sets.length()).map { sets.getJSONObject(it).getString("id") }
    }

    /** Full details for one card, including market prices. */
    suspend fun cardDetails(id: String): CardDetails = withContext(Dispatchers.IO) {
        parseCardDetails(get("$BASE/cards/${URLEncoder.encode(id, "UTF-8")}"))
    }

    // ---- Reading TCGdex's replies (kept separate so tests can check them) ----

    /** [{"id":"base1","name":"Base Set",...}] -> {"base1": "Base Set"} */
    fun parseSetNames(json: String): Map<String, String> {
        val array = JSONArray(json)
        return (0 until array.length()).associate { i ->
            val set = array.getJSONObject(i)
            set.getString("id") to set.getString("name")
        }
    }

    /** [{"id":"swsh3-136","localId":"136","name":"Furret","image":"https://..."}] -> cards */
    fun parseCardList(json: String, setNames: Map<String, String>, seriesOfSet: Map<String, SeriesInfo> = emptyMap()): List<Card> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val c = array.getJSONObject(i)
            val id = c.getString("id")
            val localId = c.getString("localId")
            // A card's id is always "<set id>-<number>", so the set id is what's before the number.
            val setId = id.removeSuffix("-$localId")
            Card(
                id = id,
                localId = localId,
                name = c.getString("name"),
                setId = setId,
                setName = setNames[setId] ?: setId,
                imageUrl = c.optString("image").ifEmpty { null },
                seriesId = seriesOfSet[setId]?.id.orEmpty(),
                seriesName = seriesOfSet[setId]?.name.orEmpty(),
                seriesOrder = seriesOfSet[setId]?.order ?: 0,
            )
        }
    }

    fun parseCardDetails(json: String): CardDetails {
        val c = JSONObject(json)
        val prices = mutableListOf<MarketPrice>()
        val pricing = c.optJSONObject("pricing")

        // TCGplayer (United States), in US dollars. One price per print variant.
        pricing?.optJSONObject("tcgplayer")?.let { tp ->
            val currency = tp.optString("unit", "USD")
            val updated = tp.optString("updated").ifEmpty { null }
            VARIANT_NAMES.forEach { (key, label) ->
                val variant = tp.optJSONObject(key) ?: return@forEach
                val market = variant.optDoubleOrNull("marketPrice") ?: variant.optDoubleOrNull("midPrice")
                if (market != null) {
                    prices += MarketPrice("TCGplayer", label, market, currency, updated)
                }
            }
        }

        // Cardmarket (Europe), in euros. "trend" is their market price.
        pricing?.optJSONObject("cardmarket")?.let { cm ->
            val currency = cm.optString("unit", "EUR")
            val updated = cm.optString("updated").ifEmpty { null }
            cm.optDoubleOrNull("trend")?.let { prices += MarketPrice("Cardmarket", "Normal", it, currency, updated) }
            cm.optDoubleOrNull("trend-holo")?.let { prices += MarketPrice("Cardmarket", "Holo", it, currency, updated) }
        }

        return CardDetails(
            id = c.getString("id"),
            name = c.getString("name"),
            rarity = c.optString("rarity").ifEmpty { null },
            setName = c.optJSONObject("set")?.optString("name"),
            illustrator = c.optString("illustrator").ifEmpty { null },
            prices = prices,
            moves = parseMoves(c),
            category = c.optString("category").ifEmpty { null },
            types = c.optJSONArray("types")?.let { t -> (0 until t.length()).mapNotNull { t.optString(it).ifEmpty { null } } }.orEmpty(),
            dexIds = c.optJSONArray("dexId")?.let { d -> (0 until d.length()).map { d.optInt(it) }.filter { it > 0 } }.orEmpty(),
            description = c.optString("description").trim().ifEmpty { null },
        )
    }

    /**
     * The names of a card's moves: its attacks and abilities, e.g.
     * ["Static", "Thunder Shock"]. Trainer and energy cards have none.
     */
    fun parseMoves(card: JSONObject): List<String> =
        listOf("abilities", "attacks").flatMap { key ->
            val list = card.optJSONArray(key) ?: return@flatMap emptyList()
            (0 until list.length()).mapNotNull { list.optJSONObject(it)?.optString("name")?.trim()?.ifEmpty { null } }
        }

    // TCGdex's names for print variants, and how we show them.
    private val VARIANT_NAMES = listOf(
        "normal" to "Normal",
        "holofoil" to "Holo",
        "reverse-holofoil" to "Reverse holo",
        "1st-edition" to "1st edition",
        "1st-edition-holofoil" to "1st edition holo",
        "unlimited" to "Unlimited",
        "unlimited-holofoil" to "Unlimited holo",
    )

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        val code = connection.responseCode
        if (code !in 200..299) throw IOException("TCGdex replied with code $code")
        return connection.inputStream.bufferedReader().use { it.readText() }
    }
}

/** Everything the card screen shows. */
data class CardDetails(
    val id: String,
    val name: String,
    val rarity: String?,
    val setName: String?,
    val illustrator: String?,
    val prices: List<MarketPrice>,
    // The names of its attacks and abilities (see [Tcgdex.parseMoves]).
    val moves: List<String> = emptyList(),
    // "Pokemon", "Trainer" or "Energy" (null if TCGdex didn't say).
    val category: String? = null,
    // Its energy types, e.g. ["Fire"]. Trainers have none.
    val types: List<String> = emptyList(),
    // The National Pokédex numbers of the Pokémon on the card, e.g. [25] for
    // Pikachu (two for tag team cards). Trainers and Energy have none.
    val dexIds: List<Int> = emptyList(),
    // The Pokédex line printed on the card, if TCGdex has it.
    val description: String? = null,
)

/**
 * A market price: what the card typically sells for on a marketplace.
 * Always called "market price", never "sold price".
 */
data class MarketPrice(
    val source: String,   // "TCGplayer" or "Cardmarket"
    val variant: String,  // "Normal", "Holo", "Reverse holo"...
    val amount: Double,
    val currency: String, // "USD" or "EUR"
    val updated: String?, // when the source last updated it, e.g. "2026-11-20T22:16:31Z"
)
