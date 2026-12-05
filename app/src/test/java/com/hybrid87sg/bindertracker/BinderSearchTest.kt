package com.hybrid87sg.bindertracker

import com.hybrid87sg.bindertracker.ui.screens.BinderSearchLogic
import com.hybrid87sg.bindertracker.ui.screens.FilterLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The search inside one binder: by name or number, with or without missing cards. */
class BinderSearchTest {
    private fun item(name: String, number: String, owned: Boolean = true, position: Int = 0) =
        FilterLogic.Item("p1", position, "s-$number", name, "Common", "Set", owned, number = number)

    private val pikachu = item("Pikachu", "025")
    private val raichu = item("Raichu", "26/165")
    private val flabebe = item("Flabébé", "125", owned = false)

    @Test fun findsByPartOfTheName() {
        assertTrue(BinderSearchLogic.matches(pikachu, "pika"))
        assertTrue(BinderSearchLogic.matches(pikachu, "  PIKA "))
        assertFalse(BinderSearchLogic.matches(raichu, "pika"))
    }

    @Test fun ignoresAccents() {
        assertTrue(BinderSearchLogic.matches(flabebe, "flabebe"))
    }

    @Test fun findsByNumberWithOrWithoutZerosAndHash() {
        assertTrue(BinderSearchLogic.matches(pikachu, "25"))
        assertTrue(BinderSearchLogic.matches(pikachu, "#025"))
        assertTrue(BinderSearchLogic.matches(raichu, "26"))
        // 25 isn't 125.
        assertFalse(BinderSearchLogic.matches(flabebe, "25"))
    }

    @Test fun emptySearchShowsEverythingAndMissingCanBeLeftOut() {
        val all = listOf(pikachu, raichu, flabebe)
        assertEquals(all, BinderSearchLogic.results(all, "", includeMissing = true))
        assertEquals(listOf(pikachu, raichu), BinderSearchLogic.results(all, "", includeMissing = false))
    }
}
