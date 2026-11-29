package com.hybrid87sg.bindertracker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hybrid87sg.bindertracker.data.AppDatabase
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.CardIndex
import com.hybrid87sg.bindertracker.data.Pocket
import com.hybrid87sg.bindertracker.data.SearchFilter
import com.hybrid87sg.bindertracker.data.SearchFilter.Quick
import com.hybrid87sg.bindertracker.data.SearchFilter.Section
import com.hybrid87sg.bindertracker.tcgdex.Tcgdex
import com.hybrid87sg.bindertracker.ui.components.isShinyRarity
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Search tab's Filter: the real database questions, against a small card list. */
@RunWith(RobolectricTestRunner::class)
class SearchFilterTest {
    private lateinit var db: AppDatabase
    private lateinit var index: CardIndex
    private val shiny: (String) -> Boolean = ::isShinyRarity

    private fun card(id: String, name: String, set: String, series: String, order: Int, rarity: String, types: String, category: String, official: Int) =
        Card(
            id = id, localId = id.substringAfterLast("-"), name = name, setId = set, setName = set.uppercase(), imageUrl = null,
            seriesId = series, seriesName = series.uppercase(), seriesOrder = order, rarity = rarity, setOfficial = official,
            types = types, category = category,
        )

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        index = CardIndex(context, db.cardDao())
        db.cardDao().insertAll(
            listOf(
                card("sv02-62", "Pikachu", "sv02", "sv", 9002, "Common", "Lightning", "Pokemon", official = 193),
                card("sv02-250", "Pikachu ex", "sv02", "sv", 9002, "Special illustration rare", "Lightning", "Pokemon", official = 193),
                card("sv03.5-6", "Charizard ex", "sv03.5", "sv", 9003, "Double rare", "Fire", "Pokemon", official = 165),
                card("sv03.5-170", "Squirtle", "sv03.5", "sv", 9003, "Illustration rare", "Water", "Pokemon", official = 165),
                card("sv03.5-80", "Erika's Invitation", "sv03.5", "sv", 9003, "Uncommon", "", "Trainer", official = 165),
                card("swsh7-215", "Umbreon VMAX", "swsh7", "swsh", 8007, "Rare Secret", "Darkness", "Pokemon", official = 203),
                card("swsh7-TG05", "Duo", "swsh7", "swsh", 8007, "Rare", "Water,Psychic", "Pokemon", official = 203),
            ),
        )
        // Pikachu (common) and Squirtle are in a binder.
        db.pageDao().insertPockets(listOf(Pocket("p1", 0, "sv02-62"), Pocket("p1", 1, "sv03.5-170")))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun ids(text: String, f: SearchFilter) = index.filtered(text, f, shiny).map { it.id }

    @Test
    fun nothingTypedAndNoFilterFindsNothing() = runTest {
        assertEquals(emptyList<String>(), ids("", SearchFilter()))
    }

    @Test
    fun filterAloneListsNewestExpansionFirstThenByNumber() = runTest {
        val f = SearchFilter().toggle(Section.Kind, "Pokemon")
        assertEquals(listOf("sv03.5-6", "sv03.5-170", "sv02-62", "sv02-250", "swsh7-215", "swsh7-TG05"), ids("", f))
    }

    @Test
    fun ownershipQuickPicks() = runTest {
        assertEquals(setOf("sv02-62", "sv03.5-170"), ids("", SearchFilter().toggle(Quick.Mine)).toSet())
        assertEquals(listOf("sv02-250"), ids("pikachu", SearchFilter().toggle(Quick.NotMine)))
        // Both ticked means both.
        assertEquals(7, ids("", SearchFilter().toggle(Quick.Mine).toggle(Quick.NotMine)).size)
    }

    @Test
    fun holoSecretRarityTypeAndExpansion() = runTest {
        assertEquals(setOf("sv02-250", "sv03.5-6", "sv03.5-170", "swsh7-215"), ids("", SearchFilter().toggle(Quick.Holo)).toSet())
        // 250/193, 170/165, 215/203 and TG05 are secret rares.
        assertEquals(setOf("sv02-250", "sv03.5-170", "swsh7-215", "swsh7-TG05"), ids("", SearchFilter().toggle(Quick.Secret)).toSet())
        // Inside one list any tick counts; a dual type is found under each of its types.
        assertEquals(setOf("sv03.5-170", "swsh7-TG05"), ids("", SearchFilter().toggle(Section.Type, "Water")).toSet())
        assertEquals(setOf("sv03.5-6", "swsh7-TG05"), ids("", SearchFilter().toggle(Section.Type, "Fire").toggle(Section.Type, "Psychic")).toSet())
        // Across lists everything must match.
        val f = SearchFilter().toggle(Section.Expansion, "series:sv").toggle(Section.Rarity, "Common")
        assertEquals(listOf("sv02-62"), ids("", f))
        assertEquals(listOf("swsh7-215"), ids("", SearchFilter().toggle(Section.Expansion, "set:swsh7").toggle(Section.Type, "Darkness")))
    }

    @Test
    fun typedNameAndNumberStillWork() = runTest {
        val f = SearchFilter().toggle(Section.Expansion, "set:sv02")
        assertEquals(listOf("sv02-62", "sv02-250"), ids("pika", f))
        assertEquals(listOf("sv02-250"), ids("250", f))
        // Something typed can't break the question.
        assertEquals(emptyList<String>(), ids("'; DROP TABLE cards; --", f))
        assertEquals(7, db.cardDao().count())
    }

    @Test
    fun countsForTheMenu() = runTest {
        val f = SearchFilter().toggle(Section.Expansion, "series:sv")
        val c = index.filterCounts("", f, shiny)
        assertEquals(5, c.total)
        assertEquals(2, c.quick[Quick.Mine])
        assertEquals(3, c.quick[Quick.NotMine])
        // A list's own numbers ignore its own ticks, so you can see the other choices.
        assertEquals(mapOf("sv02" to 2, "sv03.5" to 3, "swsh7" to 2), c.options[Section.Expansion])
        assertEquals(1, c.options[Section.Type]!!["Water"])
        assertEquals(mapOf("Pokemon" to 4, "Trainer" to 1), c.options[Section.Kind])
    }

    @Test
    fun savesAndRestores() {
        val f = SearchFilter().toggle(Quick.Holo).toggle(Section.Expansion, "set:sv03.5").toggle(Section.Type, "Fire")
        assertEquals(f, SearchFilter.restore(f.save()))
        assertEquals(3, f.count)
        assertTrue(f.toggle(Quick.Holo).toggle(Section.Expansion, "set:sv03.5").toggle(Section.Type, "Fire").picks.isEmpty())
    }

    @Test
    fun cardKindFromTcgdexLists() {
        assertEquals("Trainer", Tcgdex.categoryOf("Trainer", emptyList()))
        assertEquals("Pokemon", Tcgdex.categoryOf(null, listOf("Fire")))
        assertEquals("", Tcgdex.categoryOf(null, emptyList()))
    }
}
