package com.hybrid87sg.bindertracker

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hybrid87sg.bindertracker.data.AppDatabase
import com.hybrid87sg.bindertracker.data.Page
import com.hybrid87sg.bindertracker.data.Pocket
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When each card went into the binder (Sort by: Date collected), and that moving keeps it. */
@RunWith(RobolectricTestRunner::class)
class PocketDateTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
        .allowMainThreadQueries().build()
    private val pages = db.pageDao()

    @After fun close() = db.close()

    @Test
    fun newCardsAreDatedAndKeepTheirDate() = runTest {
        pages.createPage(Page(id = "p1", binderId = "b", photoPath = null), 4)
        val before = System.currentTimeMillis()
        val saved = pages.upsertPocket(Pocket("p1", 0, cardId = "base1-4"))
        assertTrue(saved.addedAt!! >= before)

        // Saving the same card again (e.g. from another phone) keeps the date.
        assertEquals(saved.addedAt, pages.upsertPocket(Pocket("p1", 0, cardId = "base1-4")).addedAt)

        // Moving it to another pocket keeps the date too.
        pages.swapPockets("p1", 0, "p1", 2)
        assertEquals(saved.addedAt, pages.getPocket("p1", 2)!!.addedAt)
        assertNull(pages.getPocket("p1", 0)!!.addedAt)

        // A card from before dates were kept stays that way when moved.
        pages.writePocket(Pocket("p1", 1, cardId = "base1-58", addedAt = Pocket.ADDED_BEFORE_DATES))
        pages.swapPockets("p1", 1, "p1", 3)
        assertEquals(Pocket.ADDED_BEFORE_DATES, pages.getPocket("p1", 3)!!.addedAt)

        // Clearing a pocket clears its date; a different card gets a new date.
        assertNull(pages.upsertPocket(Pocket("p1", 3)).addedAt)
        assertNotNull(pages.upsertPocket(Pocket("p1", 3, cardId = "base1-1")).addedAt)
    }
}
