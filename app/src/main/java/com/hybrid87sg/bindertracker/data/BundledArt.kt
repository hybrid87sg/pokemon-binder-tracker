package com.hybrid87sg.bindertracker.data

import android.content.Context

/**
 * Card pictures that come inside the app, for cards that have no picture on
 * TCGdex or pokemontcg.io (Ril, 2026-12-16: the 30th Classic Collection and the
 * R/G/B Mew cards of 30th Celebration).
 *
 * They live in app/src/main/assets/card-art/, one file per card, named by the
 * card's TCGdex id: "30th-c-021.webp" is N. To add more, drop a picture named
 * like that into the folder (webp, about 600 x 838).
 */
object BundledArt {
    private const val FOLDER = "card-art"

    // The file names in the folder, read once (the folder never changes while the app runs).
    @Volatile private var names: Map<String, String>? = null

    private fun names(context: Context): Map<String, String> = names ?: synchronized(this) {
        names ?: runCatching { context.assets.list(FOLDER)?.toList() }.getOrNull().orEmpty()
            .associateBy { it.substringBeforeLast('.') }
            .also { names = it }
    }

    /** The picture inside the app for [cardId] (a URI the picture loader reads), or null. */
    fun find(context: Context, cardId: String?): String? {
        val id = cardId ?: return null
        val file = names(context)[id] ?: return null
        return "file:///android_asset/$FOLDER/$file"
    }
}
