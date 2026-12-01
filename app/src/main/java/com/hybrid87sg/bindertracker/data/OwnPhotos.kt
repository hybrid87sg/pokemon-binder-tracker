package com.hybrid87sg.bindertracker.data

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Your own picture of a card, used when no website has one.
 *
 * Brand-new sets (like 30th Celebration Classic Collection) can take weeks
 * to get pictures on TCGdex or pokemontcg.io, and some older cards never get
 * one. Your picture fills the gap in two ways:
 *  - When you scan a card, the app keeps the straightened photo.
 *  - "Use my picture" on the card screen: a picture you choose, once the
 *    app has checked it really is that card (see PictureCheck).
 * Once an official picture exists, that one is shown instead.
 *
 * Signed in with Google, your pictures are also kept in your account (see
 * CardPictureSync), so they come back on a new phone. Pictures from people
 * you share binders with are kept apart ([findShared]) and only used when
 * you have none of your own.
 */
object OwnPhotos {
    private const val FOLDER = "card-photos"
    private const val SHARED_FOLDER = "card-photos-shared"
    private const val MAX_HEIGHT = 700
    private const val PREFS = "own_photos"
    // Pictures changed on this phone and not yet sent to your account.
    private const val CHANGED = "changed"
    // Pictures removed on this phone and not yet removed from your account.
    private const val REMOVED = "removed"

    // Goes up each time a picture is saved or removed, so card pictures on screen look again.
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    /** Where a card's picture is kept, e.g. card-photos/me02.5-017.jpg. */
    fun file(context: Context, cardId: String): File =
        File(File(context.filesDir, FOLDER), fileName(cardId))

    /** The card's picture, or null if you haven't scanned it or chosen one. */
    fun find(context: Context, cardId: String?): File? =
        cardId?.let { file(context, it) }?.takeIf { it.isFile }

    /** A picture of the card from someone you share a binder with, or null. */
    fun findShared(context: Context, cardId: String?): File? =
        cardId?.let { sharedFile(context, it) }?.takeIf { it.isFile }

    fun sharedFile(context: Context, cardId: String): File =
        File(File(context.filesDir, SHARED_FOLDER), fileName(cardId))

    /**
     * Keeps [photo] as [cardId]'s picture (replacing an older one). [chosen]
     * is true for "Use my picture"; a later scan of the card doesn't replace a
     * picture you chose.
     */
    fun save(context: Context, cardId: String, photo: Bitmap, chosen: Boolean = false) {
        if (!chosen && isChosen(context, cardId) && find(context, cardId) != null) return
        val scaled = if (photo.height > MAX_HEIGHT) {
            Bitmap.createScaledBitmap(photo, (photo.width * MAX_HEIGHT / photo.height).coerceAtLeast(1), MAX_HEIGHT, true)
        } else photo
        val target = file(context, cardId)
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        temp.renameTo(target)
        mark(context, cardId, changed = true)
        val p = prefs(context)
        val picked = p.getStringSet(CHOSEN, emptySet()).orEmpty()
        p.edit().putStringSet(CHOSEN, if (chosen) picked + cardId else picked - cardId).apply()
        _version.value++
    }

    /** True if you chose this card's picture with "Use my picture" (not a scan). */
    fun isChosen(context: Context, cardId: String): Boolean =
        cardId in prefs(context).getStringSet(CHOSEN, emptySet()).orEmpty()

    /** Removes your picture of [cardId] (the website's or a friend's picture shows again, if any). */
    fun remove(context: Context, cardId: String) {
        file(context, cardId).delete()
        mark(context, cardId, changed = false)
        val p = prefs(context)
        p.edit().putStringSet(CHOSEN, p.getStringSet(CHOSEN, emptySet()).orEmpty() - cardId).apply()
        _version.value++
    }

    /** Writes a picture that came from your account (another phone). Not sent back. */
    fun saveFromAccount(context: Context, cardId: String, jpeg: ByteArray) {
        writeBytes(file(context, cardId), jpeg)
        val p = prefs(context)
        p.edit().putStringSet(IDS, p.getStringSet(IDS, emptySet()).orEmpty() + cardId).apply()
        _version.value++
    }

    /** Removed in your account (on another phone): removed here too. */
    fun removeFromAccount(context: Context, cardId: String) {
        val p = prefs(context)
        p.edit().putStringSet(IDS, p.getStringSet(IDS, emptySet()).orEmpty() - cardId).apply()
        if (file(context, cardId).delete()) _version.value++
    }

    /** Writes a friend's picture of [cardId]. */
    fun saveShared(context: Context, cardId: String, jpeg: ByteArray) {
        writeBytes(sharedFile(context, cardId), jpeg)
        _version.value++
    }

    fun removeShared(context: Context, cardId: String) {
        if (sharedFile(context, cardId).delete()) _version.value++
    }

    /** The card IDs of every picture of yours on this phone. */
    fun allIds(context: Context): Set<String> {
        val names = prefs(context).getStringSet(IDS, emptySet()).orEmpty()
        // Older scans were saved before IDs were remembered: keep only ones whose file is there.
        return names.filter { find(context, it) != null }.toSet()
    }

    /** Pictures saved or removed here since the last send to your account. */
    fun changedIds(context: Context): Set<String> = prefs(context).getStringSet(CHANGED, emptySet()).orEmpty()
    fun removedIds(context: Context): Set<String> = prefs(context).getStringSet(REMOVED, emptySet()).orEmpty()

    /** Sent to (or removed from) your account: no longer waiting. */
    fun markSent(context: Context, cardId: String) {
        val p = prefs(context)
        p.edit()
            .putStringSet(CHANGED, p.getStringSet(CHANGED, emptySet()).orEmpty() - cardId)
            .putStringSet(REMOVED, p.getStringSet(REMOVED, emptySet()).orEmpty() - cardId)
            .apply()
    }

    /**
     * Scans saved before this update only have a file, no remembered ID.
     * File names are the card ID with unsafe characters swapped, so this
     * recovers the IDs (exact for every normal TCGdex ID) and marks them to be sent.
     */
    fun adoptOldScans(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(ADOPTED, false)) return
        val dir = File(context.filesDir, FOLDER)
        val ids = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".jpg") }.map { it.name.removeSuffix(".jpg") }.toSet()
        p.edit()
            .putStringSet(IDS, p.getStringSet(IDS, emptySet()).orEmpty() + ids)
            .putStringSet(CHANGED, p.getStringSet(CHANGED, emptySet()).orEmpty() + ids)
            .putBoolean(ADOPTED, true)
            .apply()
    }

    /** Card ids can hold characters a file name can't, so keep only safe ones. */
    fun fileName(cardId: String): String = cardId.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".jpg"

    private fun mark(context: Context, cardId: String, changed: Boolean) {
        val p = prefs(context)
        val ids = p.getStringSet(IDS, emptySet()).orEmpty()
        val waiting = p.getStringSet(CHANGED, emptySet()).orEmpty()
        val gone = p.getStringSet(REMOVED, emptySet()).orEmpty()
        p.edit()
            .putStringSet(IDS, if (changed) ids + cardId else ids - cardId)
            .putStringSet(CHANGED, if (changed) waiting + cardId else waiting - cardId)
            .putStringSet(REMOVED, if (changed) gone - cardId else gone + cardId)
            .apply()
    }

    private fun writeBytes(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, target.name + ".tmp")
        temp.writeBytes(bytes)
        temp.renameTo(target)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val IDS = "ids"
    private const val CHOSEN = "chosen"
    private const val ADOPTED = "adopted_old_scans"
}
