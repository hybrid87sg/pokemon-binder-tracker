package com.hybrid87sg.bindertracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Questions and changes for binder pages and their pockets. */
@Dao
interface PageDao {
    @Query(
        """
        SELECT pages.id, pages.binderId, pages.photoPath, pages.createdAt,
          (SELECT COUNT(*) FROM pockets p WHERE p.pageId = pages.id AND p.cardId IS NOT NULL) AS identified,
          (SELECT COUNT(*) FROM pockets p WHERE p.pageId = pages.id AND p.isEmpty = 1) AS empty,
          pages.sectionId, pages.sectionName, pages.sectionColor, pages.sectionPos, pages.sectionMissing
        FROM pages WHERE binderId = :binderId ORDER BY sectionPos, createdAt
        """,
    )
    fun observePages(binderId: String): Flow<List<PageSummary>>

    /** How full every binder is, for the shelf. Binders with no pages aren't listed. */
    @Query(
        """
        SELECT pages.binderId AS binderId,
          COUNT(DISTINCT pages.id) AS pages,
          SUM(CASE WHEN pockets.cardId IS NOT NULL THEN 1 ELSE 0 END) AS filled,
          COUNT(pockets.position) AS total
        FROM pages INNER JOIN pockets ON pockets.pageId = pages.id
        GROUP BY pages.binderId
        """,
    )
    fun observeBinderFill(): Flow<List<BinderFill>>

    @Query("SELECT * FROM pages WHERE id = :id")
    fun observePage(id: String): Flow<Page?>

    @Query("SELECT * FROM pages WHERE binderId = :binderId")
    suspend fun pagesOf(binderId: String): List<Page>

    /** A page's number in its binder (1 = first): pages go in section order, then oldest first. */
    @Query(
        """
        SELECT COUNT(*) FROM pages WHERE binderId = :binderId
          AND (sectionPos < :sectionPos OR (sectionPos = :sectionPos AND createdAt <= :createdAt))
        """,
    )
    suspend fun pageNumber(binderId: String, sectionPos: Int, createdAt: Long): Int

    @Query(
        """
        SELECT pockets.position, pockets.isEmpty, pockets.cardId,
          cards.name AS cardName, cards.localId AS cardNumber, cards.setName, cards.imageUrl,
          cards.rarity, cards.setId, cards.seriesId,
          pockets.addedAt, cards.seriesOrder, cards.types, cards.category
        FROM pockets LEFT JOIN cards ON cards.id = pockets.cardId
        WHERE pockets.pageId = :pageId ORDER BY pockets.position
        """,
    )
    fun observePockets(pageId: String): Flow<List<PocketWithCard>>

    /**
     * Every pocket in a binder, page by page, with its card. The "Move to
     * another page" picker uses it to draw each page.
     */
    @Query(
        """
        SELECT pockets.pageId, pockets.position, pockets.isEmpty, pockets.cardId,
          cards.name AS cardName, cards.localId AS cardNumber, cards.setName, cards.imageUrl,
          cards.rarity, cards.setId, cards.seriesId,
          pockets.addedAt, cards.seriesOrder, cards.types, cards.category,
          pages.sectionId AS sectionId, pages.sectionMissing AS sectionMissing
        FROM pockets INNER JOIN pages ON pages.id = pockets.pageId
        LEFT JOIN cards ON cards.id = pockets.cardId
        WHERE pages.binderId = :binderId ORDER BY pages.sectionPos, pages.createdAt, pockets.position
        """,
    )
    fun observeBinderPockets(binderId: String): Flow<List<PagePocket>>

    /**
     * Where a card is in your binders (the pocket it went into first), for
     * sharing it as a picture. Null when it isn't in any of your binders.
     */
    @Query(
        """
        SELECT binders.id AS binderId, binders.name AS binderName, binders.colorHex AS colorHex,
          pockets.pageId AS pageId, pages.createdAt AS pageCreatedAt, pockets.position AS position,
          pockets.addedAt AS addedAt, pages.sectionPos AS pageSectionPos
        FROM pockets INNER JOIN pages ON pages.id = pockets.pageId
        INNER JOIN binders ON binders.id = pages.binderId
        WHERE pockets.cardId = :cardId AND binders.ownerId = :ownerId
        ORDER BY CASE WHEN pockets.addedAt IS NULL OR pockets.addedAt = 0 THEN 1 ELSE 0 END, pockets.addedAt
        LIMIT 1
        """,
    )
    suspend fun findCard(cardId: String, ownerId: String): CardSpot?

    @Query("SELECT * FROM pockets WHERE pageId = :pageId AND position = :position")
    suspend fun getPocket(pageId: String, position: Int): Pocket?

    /**
     * Swaps what two pockets hold (they can be on different pages), in one
     * go, so the screen never shows the same card in both. Returns the two
     * pockets as they are now.
     */
    @Transaction
    suspend fun swapPockets(pageA: String, positionA: Int, pageB: String, positionB: Int): List<Pocket> {
        val a = getPocket(pageA, positionA) ?: Pocket(pageA, positionA)
        val b = getPocket(pageB, positionB) ?: Pocket(pageB, positionB)
        // Each card takes its "added" date with it, so moving never changes it.
        val newA = a.copy(cardId = b.cardId, isEmpty = b.isEmpty, addedAt = b.addedAt ?: b.cardId?.let { Pocket.ADDED_BEFORE_DATES })
        val newB = b.copy(cardId = a.cardId, isEmpty = a.isEmpty, addedAt = a.addedAt ?: a.cardId?.let { Pocket.ADDED_BEFORE_DATES })
        writePocket(newA)
        writePocket(newB)
        return listOf(newA, newB)
    }

    /**
     * Saves a pocket and returns it as saved. When [pocket] doesn't say when
     * its card went in ([Pocket.addedAt] null), it is worked out here: the
     * same card that was already in this pocket keeps its date, a different
     * card gets "now", and a pocket with no card has no date.
     */
    @Transaction
    suspend fun upsertPocket(pocket: Pocket): Pocket {
        val saved = when {
            pocket.cardId == null -> pocket.copy(addedAt = null)
            pocket.addedAt != null -> pocket
            else -> {
                val before = getPocket(pocket.pageId, pocket.position)
                val kept = before?.addedAt?.takeIf { before.cardId == pocket.cardId }
                pocket.copy(addedAt = kept ?: System.currentTimeMillis())
            }
        }
        writePocket(saved)
        return saved
    }

    @Insert
    suspend fun insertPage(page: Page)

    /** Saves exactly this pocket. Most code wants [upsertPocket], which also dates new cards. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun writePocket(pocket: Pocket)

    /**
     * Fills a pocket with a card the camera recognised, but only if the
     * person hasn't already chosen a card or marked it empty. Returns 1 if
     * the pocket was filled, 0 if it was left alone.
     */
    @Query(
        """
        UPDATE pockets SET cardId = :cardId, addedAt = :addedAt
        WHERE pageId = :pageId AND position = :position AND cardId IS NULL AND isEmpty = 0
        """,
    )
    suspend fun fillPocketIfUnset(pageId: String, position: Int, cardId: String, addedAt: Long = System.currentTimeMillis()): Int

    @Query("SELECT * FROM pockets WHERE pageId = :pageId")
    suspend fun pocketsOf(pageId: String): List<Pocket>

    /** Swaps a page's photo for a newer one (rescanning the page). */
    @Query(
        """
        UPDATE pages SET photoPath = :photoPath, guideLeft = :left, guideTop = :top,
          guideRight = :right, guideBottom = :bottom
        WHERE id = :pageId
        """,
    )
    suspend fun updatePhoto(pageId: String, photoPath: String, left: Float, top: Float, right: Float, bottom: Float)

    @Insert
    suspend fun insertPockets(pockets: List<Pocket>)

    /** Saves a new page together with its empty pockets. */
    @Transaction
    suspend fun createPage(page: Page, pocketCount: Int) {
        insertPage(page)
        insertPockets(List(pocketCount) { Pocket(pageId = page.id, position = it) })
    }

    @Query("DELETE FROM pockets WHERE pageId = :pageId")
    suspend fun deletePockets(pageId: String)

    /** Removes the pockets numbered [from] and up (a binder made smaller). */
    @Query("DELETE FROM pockets WHERE pageId = :pageId AND position >= :from")
    suspend fun deletePocketsFrom(pageId: String, from: Int)

    /** Adds pockets, skipping any that already exist (a binder made bigger). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPocketsIfMissing(pockets: List<Pocket>)

    /**
     * The pocket numbers that hold a card, across all of a binder's pages.
     * Edit binder uses it to count how many cards a smaller size would move.
     */
    @Query(
        """
        SELECT pockets.position FROM pockets INNER JOIN pages ON pages.id = pockets.pageId
        WHERE pages.binderId = :binderId AND pockets.cardId IS NOT NULL
        """,
    )
    fun observeFilledPositions(binderId: String): Flow<List<Int>>

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deletePageRow(pageId: String)

    @Query("SELECT id FROM pages WHERE binderId = :binderId")
    suspend fun pageIdsOf(binderId: String): List<String>

    // ---- Online sync ----

    @Query("SELECT * FROM pages WHERE id = :id")
    suspend fun getPage(id: String): Page?

    // ---- Sections (see [BinderSection]) ----

    /** Renames a section and changes its tab colour, on every one of its pages. */
    @Query("UPDATE pages SET sectionName = :name, sectionColor = :colorHex WHERE binderId = :binderId AND sectionId = :sectionId")
    suspend fun renameSection(binderId: String, sectionId: String, name: String, colorHex: String)

    /** Grey missing cards on or off for a section. */
    @Query("UPDATE pages SET sectionMissing = :on WHERE binderId = :binderId AND sectionId = :sectionId")
    suspend fun setSectionMissing(binderId: String, sectionId: String, on: Boolean)

    /** Where a section sits in the binder (0 = first). */
    @Query("UPDATE pages SET sectionPos = :position WHERE binderId = :binderId AND sectionId = :sectionId")
    suspend fun setSectionPos(binderId: String, sectionId: String, position: Int)

    @androidx.room.Update
    suspend fun updatePage(page: Page)

    @Transaction
    suspend fun deletePage(pageId: String) {
        deletePockets(pageId)
        deletePageRow(pageId)
    }
}
