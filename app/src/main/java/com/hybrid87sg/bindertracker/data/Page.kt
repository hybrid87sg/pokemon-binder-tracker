package com.hybrid87sg.bindertracker.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * One scanned binder page: a photo, plus where the page sat in the photo.
 *
 * The guide numbers are fractions (0.0–1.0) of the photo's width and height,
 * marking the frame the person lined the page up with. The app cuts that
 * area into pockets (e.g. 3 × 3) to show each card on its own.
 */
@Entity(tableName = "pages", indices = [Index("binderId")])
data class Page(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val binderId: String,
    val photoPath: String?,
    val guideLeft: Float = 0f,
    val guideTop: Float = 0f,
    val guideRight: Float = 1f,
    val guideBottom: Float = 1f,
    val createdAt: Long = System.currentTimeMillis(),
    // Which named section of the binder this page is in (see [BinderSection]).
    // Every page carries its section's details, so the section travels with the
    // page online too. "" = the binder's first, built-in section, "Main".
    @ColumnInfo(defaultValue = "") val sectionId: String = "",
    // The section's name ("" shows as "Main") and tab colour ("" = the binder's colour).
    @ColumnInfo(defaultValue = "") val sectionName: String = "",
    @ColumnInfo(defaultValue = "") val sectionColor: String = "",
    // Where the section sits in the binder: pages are in section order, then oldest first.
    @ColumnInfo(defaultValue = "0") val sectionPos: Int = 0,
    // True = free pockets in this section show the grey missing cards (Main does; a
    // "Duplicates" section usually doesn't).
    @ColumnInfo(defaultValue = "1") val sectionMissing: Boolean = true,
) {
    /** This page's section, without its pages. */
    val section: SectionInfo get() = SectionInfo(sectionId, sectionName, sectionColor, sectionPos, sectionMissing)

    /** The same page, moved into [s]. */
    fun inSection(s: SectionInfo) = copy(
        sectionId = s.id, sectionName = s.name, sectionColor = s.colorHex, sectionPos = s.position, sectionMissing = s.showMissing,
    )
}

/**
 * What one pocket on a page holds. Position counts left to right, top to
 * bottom, starting at 0. [cardId] is null until the card is identified.
 *
 * [addedAt] is when the card went into the binder (for "Sort by Date
 * collected"), in milliseconds. Moving a card keeps its date.
 * - null when writing = "work it out": the same card stays → keeps its date,
 *   a new card → now (see [PageDao.upsertPocket]).
 * - [ADDED_BEFORE_DATES] (0) = the card was there before the app kept dates.
 */
@Entity(tableName = "pockets", primaryKeys = ["pageId", "position"])
data class Pocket(
    val pageId: String,
    val position: Int,
    val cardId: String? = null,
    val isEmpty: Boolean = false,
    val addedAt: Long? = null,
) {
    companion object {
        const val ADDED_BEFORE_DATES = 0L
    }
}

/** A page plus how many of its pockets have a card identified (for lists). */
data class PageSummary(
    val id: String,
    val binderId: String,
    val photoPath: String?,
    val createdAt: Long,
    val identified: Int,
    val empty: Int,
    val sectionId: String = "",
    val sectionName: String = "",
    val sectionColor: String = "",
    val sectionPos: Int = 0,
    val sectionMissing: Boolean = true,
) {
    val section: SectionInfo get() = SectionInfo(sectionId, sectionName, sectionColor, sectionPos, sectionMissing)
}

/** One pocket joined with its card (if identified), for showing a page. */
data class PocketWithCard(
    val position: Int,
    val isEmpty: Boolean,
    val cardId: String?,
    val cardName: String?,
    val cardNumber: String?,
    val setName: String?,
    val imageUrl: String?,
    // For the page's look: holo shine on shiny cards, and the expansion's pattern.
    val rarity: String? = null,
    val setId: String? = null,
    val seriesId: String? = null,
    // For Sort by: when it went in, the expansion's release order, energy types and kind.
    val addedAt: Long? = null,
    val seriesOrder: Int? = null,
    val types: String? = null,
    val category: String? = null,
)

/** One pocket and its card, plus which page it is on (for the page picker). */
data class PagePocket(
    val pageId: String,
    val position: Int,
    val isEmpty: Boolean,
    val cardId: String?,
    val cardName: String?,
    val cardNumber: String?,
    val setName: String?,
    val imageUrl: String?,
    val rarity: String? = null,
    val setId: String? = null,
    val seriesId: String? = null,
    val addedAt: Long? = null,
    val seriesOrder: Int? = null,
    val types: String? = null,
    val category: String? = null,
    // The page's section, and whether it shows grey missing cards (see [Page.sectionMissing]).
    val sectionId: String = "",
    val sectionMissing: Boolean = true,
) {
    fun withoutPage() = PocketWithCard(
        position, isEmpty, cardId, cardName, cardNumber, setName, imageUrl, rarity, setId, seriesId,
        addedAt, seriesOrder, types, category,
    )
}

/** One pocket a card is in, with its binder (see [PageDao.findCard]). */
data class CardSpot(
    val binderId: String,
    val binderName: String,
    val colorHex: String,
    val pageId: String,
    val pageCreatedAt: Long,
    val position: Int,
    val addedAt: Long?,
    val pageSectionPos: Int = 0,
)

/** [spot] plus its page number in the binder (1 = first page). */
data class CardWhere(val spot: CardSpot, val pageNumber: Int)
