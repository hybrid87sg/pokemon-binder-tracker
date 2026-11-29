package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.data.CardFact
import com.hybrid87sg.bindertracker.ui.screens.FilterLogic
import com.hybrid87sg.bindertracker.ui.screens.SortLogic
import com.hybrid87sg.bindertracker.ui.screens.SortLogic.By
import com.hybrid87sg.bindertracker.ui.screens.SortLogic.Sort
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/** Sort by on the binder page: the orders, and the line shown under each card. */
class SortLogicTest {
    private fun item(
        name: String, number: String, addedAt: Long? = 0L, order: Int = 0,
        types: String = "", category: String = "Pokemon", setName: String = "Set", position: Int = 0,
    ) = FilterLogic.Item(
        pageId = "p", position = position, cardId = name, name = name, rarity = "", setName = setName, owned = true,
        number = number, addedAt = addedAt, seriesOrder = order, types = types, category = category,
    )

    private val bulbasaur = item("Bulbasaur", "001", addedAt = 0L, order = 9010, types = "Grass", position = 0)
    private val pikachu = item("Pikachu", "057", addedAt = 3_000L, order = 9030, types = "Lightning", position = 1)
    private val candy = item("Rare Candy", "191", addedAt = 2_000L, order = 9001, category = "Trainer", position = 2)
    private val eevee = item("Eevee", "TG05", addedAt = 0L, order = 0, types = "Colorless", position = 3)
    private val energy = item("Fire Energy", "002", addedAt = 1_000L, order = 9001, category = "Energy", position = 4)
    private val binder = listOf(bulbasaur, pikachu, candy, eevee, energy)

    private fun names(sort: Sort, facts: Map<String, CardFact> = emptyMap()) = SortLogic.sorted(binder, sort, facts).map { it.name }

    @Test
    fun binderOrderChangesNothing() {
        assertEquals(binder.map { it.name }, names(Sort()))
    }

    @Test
    fun numberUsesTheDigits() {
        assertEquals(listOf("Bulbasaur", "Fire Energy", "Eevee", "Pikachu", "Rare Candy"), names(Sort(By.Number)))
        assertEquals(listOf("Rare Candy", "Pikachu", "Eevee", "Fire Energy", "Bulbasaur"), names(Sort(By.Number, reverse = true)))
    }

    @Test
    fun dateCollectedKeepsOldCardsInBinderOrder() {
        // Bulbasaur and Eevee were there before dates were kept: oldest, in binder order.
        assertEquals(listOf("Bulbasaur", "Eevee", "Fire Energy", "Rare Candy", "Pikachu"), names(Sort(By.Collected)))
        assertEquals(listOf("Pikachu", "Rare Candy", "Fire Energy", "Bulbasaur", "Eevee"), names(Sort(By.Collected, reverse = true)))
    }

    @Test
    fun releaseDatePutsUnknownExpansionsLast() {
        assertEquals(listOf("Fire Energy", "Rare Candy", "Bulbasaur", "Pikachu", "Eevee"), names(Sort(By.Release)))
        assertEquals(listOf("Pikachu", "Bulbasaur", "Fire Energy", "Rare Candy", "Eevee"), names(Sort(By.Release, reverse = true)))
    }

    @Test
    fun typeGoesGrassFirstThenTrainersAndEnergy() {
        assertEquals(listOf("Bulbasaur", "Pikachu", "Eevee", "Rare Candy", "Fire Energy"), names(Sort(By.Type)))
    }

    @Test
    fun typeFallsBackToDownloadedDetails() {
        val noType = item("Charmander", "004", types = "", category = "")
        val facts = mapOf("Charmander" to CardFact(null, "Pokemon", listOf("Fire"), null, null, 0L))
        val sorted = SortLogic.sorted(listOf(noType, bulbasaur), Sort(By.Type), facts).map { it.name }
        assertEquals(listOf("Bulbasaur", "Charmander"), sorted)
        assertEquals("Fire", SortLogic.label(noType, By.Type, facts["Charmander"], 0L))
        // Nothing known at all: goes last.
        assertEquals(listOf("Bulbasaur", "Charmander"), SortLogic.sorted(listOf(noType, bulbasaur), Sort(By.Type, reverse = true)).map { it.name })
    }

    @Test
    fun cardType() {
        assertEquals(listOf("Bulbasaur", "Eevee", "Pikachu", "Rare Candy", "Fire Energy"), names(Sort(By.Kind)))
        assertEquals(listOf("Fire Energy", "Rare Candy", "Bulbasaur", "Eevee", "Pikachu"), names(Sort(By.Kind, reverse = true)))
    }

    @Test
    fun labels() {
        val since = java.util.GregorianCalendar(2026, 10, 29, 12, 0).timeInMillis
        val dec3 = java.util.GregorianCalendar(2026, 11, 3, 12, 0).timeInMillis
        assertEquals("#057", SortLogic.label(pikachu, By.Number, null, since))
        assertEquals("Before 29 Nov", SortLogic.label(bulbasaur, By.Collected, null, since, Locale.UK))
        assertEquals("3 Dec", SortLogic.label(pikachu.copy(addedAt = dec3), By.Collected, null, since, Locale.UK))
        assertEquals("Trainer", SortLogic.label(candy, By.Type, null, since))
        assertEquals("Energy", SortLogic.label(energy, By.Kind, null, since))
    }

    @Test
    fun savesAndRestores() {
        val s = Sort(By.Collected, reverse = true)
        assertEquals(s, Sort.restore(s.save()))
        assertEquals(Sort(), Sort.restore(null))
        assertEquals(Sort(), Sort.restore("Nonsense:up"))
    }
}
