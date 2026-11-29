package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.pokedex.EvoMon
import com.hybrid87sg.bindertracker.pokedex.Pokedex
import com.hybrid87sg.bindertracker.tcgdex.Tcgdex
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reading PokéAPI's replies for the Pokédex box on the card screen. */
@RunWith(RobolectricTestRunner::class)
class PokedexTest {
    private val species = JSONObject(
        """
        {"id":6,"name":"charizard","is_legendary":false,"is_mythical":false,
         "generation":{"name":"generation-i"},
         "names":[{"language":{"name":"ja"},"name":"リザードン"},{"language":{"name":"en"},"name":"Charizard"}],
         "genera":[{"genus":"Flame Pokémon","language":{"name":"en"}}],
         "flavor_text_entries":[
           {"flavor_text":"Spits fire that\nis hot enough to\fmelt boulders.","language":{"name":"en"},"version":{"name":"red"}},
           {"flavor_text":"Spits fire that is hot enough to melt boulders.","language":{"name":"en"},"version":{"name":"blue"}},
           {"flavor_text":"Il crache du feu.","language":{"name":"fr"},"version":{"name":"x"}},
           {"flavor_text":"It is said that Charizard's fire burns hotter if it has experienced harsh battles.","language":{"name":"en"},"version":{"name":"shield"}}
         ]}
        """,
    )
    private val pokemon = JSONObject("""{"height":17,"weight":905,"types":[{"slot":2,"type":{"name":"flying"}},{"slot":1,"type":{"name":"fire"}}]}""")
    private val chain = JSONObject(
        """{"chain":{"species":{"name":"charmander"},"evolves_to":[{"species":{"name":"charmeleon"},"evolves_to":[{"species":{"name":"charizard"},"evolves_to":[]}]}]}}""",
    )

    @Test
    fun readsTheFacts() {
        val info = Pokedex.parse(species, pokemon, chain)
        assertEquals(6, info.dexId)
        assertEquals("Charizard", info.name)
        assertEquals("Flame Pokémon", info.genus)
        assertEquals(listOf("Fire", "Flying"), info.types)
        assertEquals(1.7, info.heightM!!, 0.001)
        assertEquals(90.5, info.weightKg!!, 0.001)
        assertEquals("Red & Blue", info.firstGame)
        assertEquals("Kanto", info.region)
        // English only, newest first, the same words only once.
        assertEquals(2, info.entries.size)
        assertEquals("Pokémon Shield", info.entries[0].source)
        assertEquals("Spits fire that is hot enough to melt boulders.", info.entries[1].text)
        assertEquals(listOf(listOf("Charmander"), listOf("Charmeleon"), listOf("Charizard")), info.evolution.map { s -> s.map { it.name } })
    }

    @Test
    fun savesAndReadsBack() {
        val info = Pokedex.parse(species, pokemon, chain)
        assertEquals(info, Pokedex.decodeAll(Pokedex.encodeAll(mapOf(6 to info)))[6])
    }

    @Test
    fun namesAndGenerations() {
        assertEquals("Mr. Mime", Pokedex.prettyName("mr-mime"))
        assertEquals("Omega Ruby", Pokedex.prettyName("omega-ruby"))
        val alola = Pokedex.parse(JSONObject("""{"id":791,"name":"solgaleo","is_legendary":true,"generation":{"name":"generation-vii"}}"""), null, null)
        assertEquals("Alola", alola.region)
        assertTrue(alola.legendary)
        assertEquals("Solgaleo", alola.name)
    }

    @Test
    fun findsOwnedPokemonByCardName() {
        val line = listOf(EvoMon("pichu", "Pichu"), EvoMon("pikachu", "Pikachu"), EvoMon("raichu", "Raichu"), EvoMon("mew", "Mew"))
        val owned = Pokedex.ownedSlugs(line, listOf("Pikachu ex", "Alolan Raichu", "Mewtwo"))
        assertEquals(setOf("pikachu", "raichu"), owned)
    }

    @Test
    fun readsDexNumberAndCardText() {
        val d = Tcgdex.parseCardDetails("""{"id":"sv03.5-025","name":"Pikachu","dexId":[25],"description":"When several of these Pokémon gather, their electricity can build."}""")
        assertEquals(listOf(25), d.dexIds)
        assertEquals("When several of these Pokémon gather, their electricity can build.", d.description)
        assertEquals(emptyList<Int>(), Tcgdex.parseCardDetails("""{"id":"x-1","name":"Potion"}""").dexIds)
    }
}
