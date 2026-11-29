package com.hybrid87sg.bindertracker.pokedex

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** One Pokédex entry from a game (or from the card itself). */
data class DexEntry(val text: String, val source: String)

/** One Pokémon in an evolution line: its PokéAPI name ("charmander") and how we show it ("Charmander"). */
data class EvoMon(val slug: String, val name: String)

/** The Pokédex facts the card screen shows for one Pokémon. */
data class PokedexInfo(
    val dexId: Int,
    val slug: String,
    val name: String,
    // "Mouse Pokémon".
    val genus: String?,
    // Game types, e.g. ["Fire", "Flying"].
    val types: List<String>,
    val heightM: Double?,
    val weightKg: Double?,
    // 1 = Red & Blue / Kanto, 9 = Scarlet & Violet / Paldea.
    val generation: Int?,
    val legendary: Boolean,
    val mythical: Boolean,
    // Newest game first.
    val entries: List<DexEntry>,
    // Stage by stage; a stage can hold several (Eevee's many evolutions).
    val evolution: List<List<EvoMon>>,
) {
    val firstGame: String? get() = generation?.let { GAMES.getOrNull(it - 1) }
    val region: String? get() = generation?.let { REGIONS.getOrNull(it - 1) }

    companion object {
        val GAMES = listOf("Red & Blue", "Gold & Silver", "Ruby & Sapphire", "Diamond & Pearl", "Black & White", "X & Y", "Sun & Moon", "Sword & Shield", "Scarlet & Violet")
        val REGIONS = listOf("Kanto", "Johto", "Hoenn", "Sinnoh", "Unova", "Kalos", "Alola", "Galar", "Paldea")
    }
}

/**
 * Pokédex facts from PokéAPI (https://pokeapi.co), a free, open Pokémon
 * database. In plain words: the first time you open a card of a Pokémon, the
 * app asks PokéAPI about it (3 small questions) and saves the answer in
 * pokedex.json in the app's own storage. After that it never asks again for
 * that Pokémon, so it works with no internet. No AI: every fact is from the
 * official games.
 */
object Pokedex {
    private const val BASE = "https://pokeapi.co/api/v2"
    private const val FILE = "pokedex.json"

    private val known = mutableMapOf<Int, PokedexInfo>()
    private var loaded = false
    private val lock = Mutex()

    /** The facts for National Pokédex number [dexId]: saved ones, or fetched and saved. */
    suspend fun get(context: Context, dexId: Int): PokedexInfo = lock.withLock {
        withContext(Dispatchers.IO) {
            val file = File(context.filesDir, FILE)
            if (!loaded) {
                runCatching { decodeAll(file.readText()) }.getOrNull()?.let { known.putAll(it) }
                loaded = true
            }
            known[dexId] ?: fetch(dexId).also { info ->
                known[dexId] = info
                runCatching { file.writeText(encodeAll(known)) }
            }
        }
    }

    private fun fetch(dexId: Int): PokedexInfo {
        val species = JSONObject(get("$BASE/pokemon-species/$dexId"))
        val pokemon = runCatching { JSONObject(get("$BASE/pokemon/$dexId")) }.getOrNull()
        val chain = species.optJSONObject("evolution_chain")?.optString("url")?.ifEmpty { null }
            ?.let { url -> runCatching { JSONObject(get(url)) }.getOrNull() }
        return parse(species, pokemon, chain)
    }

    // ---- Reading PokéAPI's replies (kept apart so tests can check them) ----

    fun parse(species: JSONObject, pokemon: JSONObject?, chain: JSONObject?): PokedexInfo {
        val slug = species.optString("name")
        return PokedexInfo(
            dexId = species.optInt("id"),
            slug = slug,
            name = english(species.optJSONArray("names"), "name") ?: prettyName(slug),
            genus = english(species.optJSONArray("genera"), "genus"),
            types = pokemon?.optJSONArray("types")?.let { t ->
                (0 until t.length()).mapNotNull { t.optJSONObject(it) }
                    .sortedBy { it.optInt("slot") }
                    .mapNotNull { it.optJSONObject("type")?.optString("name")?.ifEmpty { null }?.let(::capital) }
            }.orEmpty(),
            // PokéAPI uses tenths of a metre and tenths of a kilogram.
            heightM = pokemon?.optInt("height", 0)?.takeIf { it > 0 }?.let { it / 10.0 },
            weightKg = pokemon?.optInt("weight", 0)?.takeIf { it > 0 }?.let { it / 10.0 },
            generation = species.optJSONObject("generation")?.optString("name")?.let(::generationNumber),
            legendary = species.optBoolean("is_legendary"),
            mythical = species.optBoolean("is_mythical"),
            entries = entries(species.optJSONArray("flavor_text_entries")),
            evolution = chain?.optJSONObject("chain")?.let(::stages).orEmpty(),
        )
    }

    private fun english(list: JSONArray?, key: String): String? {
        list ?: return null
        return (0 until list.length()).mapNotNull { list.optJSONObject(it) }
            .firstOrNull { it.optJSONObject("language")?.optString("name") == "en" }
            ?.optString(key)?.trim()?.ifEmpty { null }
    }

    /** English entries, newest game first, without repeats. */
    private fun entries(list: JSONArray?): List<DexEntry> {
        list ?: return emptyList()
        val seen = mutableSetOf<String>()
        return (0 until list.length()).mapNotNull { list.optJSONObject(it) }
            .filter { it.optJSONObject("language")?.optString("name") == "en" }
            .map { DexEntry(cleanText(it.optString("flavor_text")), "Pokémon " + prettyName(it.optJSONObject("version")?.optString("name").orEmpty())) }
            .filter { it.text.isNotEmpty() }
            .reversed()
            .filter { seen.add(it.text.lowercase(Locale.ROOT)) }
    }

    /** Old game text has line breaks, page breaks and "POKéMON" in capitals. */
    fun cleanText(raw: String): String =
        raw.replace('\n', ' ').replace('\u000c', ' ').replace("­ ", "").replace("­", "")
            .replace("POKéMON", "Pokémon").replace("POKÉMON", "Pokémon")
            .replace(Regex("\\s+"), " ").trim()

    private fun stages(root: JSONObject): List<List<EvoMon>> {
        val out = mutableListOf<List<EvoMon>>()
        var level = listOf(root)
        while (level.isNotEmpty() && out.size < 6) {
            out += level.mapNotNull { it.optJSONObject("species")?.optString("name")?.ifEmpty { null } }
                .distinct().map { EvoMon(it, prettyName(it)) }
            level = level.flatMap { node ->
                val next = node.optJSONArray("evolves_to") ?: return@flatMap emptyList()
                (0 until next.length()).mapNotNull { next.optJSONObject(it) }
            }
        }
        return out.filter { it.isNotEmpty() }
    }

    private fun generationNumber(name: String): Int? {
        val roman = name.substringAfter("generation-", "").uppercase(Locale.ROOT)
        val values = mapOf('I' to 1, 'V' to 5, 'X' to 10)
        if (roman.isEmpty() || roman.any { it !in values }) return null
        var total = 0
        roman.forEachIndexed { i, c ->
            val v = values.getValue(c)
            val nextV = roman.getOrNull(i + 1)?.let { values.getValue(it) } ?: 0
            total += if (v < nextV) -v else v
        }
        return total.takeIf { it > 0 }
    }

    private fun capital(word: String) = word.replaceFirstChar { it.titlecase(Locale.ROOT) }

    // PokéAPI names whose plain capitalised form looks wrong.
    private val SPECIAL_NAMES = mapOf(
        "mr-mime" to "Mr. Mime", "mime-jr" to "Mime Jr.", "mr-rime" to "Mr. Rime",
        "nidoran-f" to "Nidoran♀", "nidoran-m" to "Nidoran♂", "farfetchd" to "Farfetch'd", "sirfetchd" to "Sirfetch'd",
        "ho-oh" to "Ho-Oh", "porygon-z" to "Porygon-Z", "jangmo-o" to "Jangmo-o", "hakamo-o" to "Hakamo-o",
        "kommo-o" to "Kommo-o", "type-null" to "Type: Null", "flabebe" to "Flabébé", "wo-chien" to "Wo-Chien",
        "chien-pao" to "Chien-Pao", "ting-lu" to "Ting-Lu", "chi-yu" to "Chi-Yu",
        "lets-go-pikachu" to "Let's Go Pikachu", "lets-go-eevee" to "Let's Go Eevee",
    )

    /** "charmander" -> "Charmander", "omega-ruby" -> "Omega Ruby". */
    fun prettyName(slug: String): String =
        SPECIAL_NAMES[slug] ?: slug.split('-').filter { it.isNotEmpty() }.joinToString(" ") { capital(it) }

    // ---- Saving on the phone ----

    fun encodeAll(all: Map<Int, PokedexInfo>): String = JSONObject().apply {
        all.forEach { (id, p) ->
            put(id.toString(), JSONObject().apply {
                put("dexId", p.dexId); put("slug", p.slug); put("name", p.name)
                p.genus?.let { put("genus", it) }
                put("types", JSONArray(p.types))
                p.heightM?.let { put("heightM", it) }
                p.weightKg?.let { put("weightKg", it) }
                p.generation?.let { put("generation", it) }
                put("legendary", p.legendary); put("mythical", p.mythical)
                put("entries", JSONArray().apply { p.entries.forEach { e -> put(JSONObject().put("text", e.text).put("source", e.source)) } })
                put("evolution", JSONArray().apply {
                    p.evolution.forEach { stage -> put(JSONArray().apply { stage.forEach { m -> put(JSONObject().put("slug", m.slug).put("name", m.name)) } }) }
                })
            })
        }
    }.toString()

    fun decodeAll(json: String): Map<Int, PokedexInfo> {
        val root = JSONObject(json)
        return root.keys().asSequence().mapNotNull { key ->
            val o = root.optJSONObject(key) ?: return@mapNotNull null
            fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.optString(i) } }.orEmpty()
            fun objects(a: JSONArray?) = a?.let { (0 until it.length()).mapNotNull { i -> it.optJSONObject(i) } }.orEmpty()
            val info = PokedexInfo(
                dexId = o.optInt("dexId"),
                slug = o.optString("slug"),
                name = o.optString("name"),
                genus = o.optString("genus").ifEmpty { null },
                types = strings(o.optJSONArray("types")),
                heightM = if (o.has("heightM")) o.optDouble("heightM") else null,
                weightKg = if (o.has("weightKg")) o.optDouble("weightKg") else null,
                generation = if (o.has("generation")) o.optInt("generation") else null,
                legendary = o.optBoolean("legendary"),
                mythical = o.optBoolean("mythical"),
                entries = objects(o.optJSONArray("entries")).map { DexEntry(it.optString("text"), it.optString("source")) },
                evolution = o.optJSONArray("evolution")?.let { stages ->
                    (0 until stages.length()).mapNotNull { stages.optJSONArray(it) }
                        .map { stage -> objects(stage).map { EvoMon(it.optString("slug"), it.optString("name")) } }
                }.orEmpty(),
            )
            info.dexId to info
        }.toMap()
    }

    /**
     * Which of [mons] are in your binders, going by the names of the cards
     * in them ("Dark Charizard" and "Charizard ex" both count as Charizard).
     */
    fun ownedSlugs(mons: List<EvoMon>, cardNames: Collection<String>): Set<String> {
        val names = cardNames.map { it.lowercase(Locale.ROOT) }
        return mons.filter { mon ->
            val word = Regex("(^|[\\s'’])" + Regex.escape(mon.name.lowercase(Locale.ROOT)) + "($|[\\s'’])")
            names.any { word.containsMatchIn(it) }
        }.map { it.slug }.toSet()
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        val code = connection.responseCode
        if (code !in 200..299) throw IOException("PokéAPI replied with code $code")
        return connection.inputStream.bufferedReader().use { it.readText() }
    }
}
