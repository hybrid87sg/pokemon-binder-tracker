package com.hybrid87sg.bindertracker.sync

import android.content.Context
import androidx.core.content.edit
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.hybrid87sg.bindertracker.auth.AppUser
import com.hybrid87sg.bindertracker.data.OwnPhotos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps your own card pictures (scans and "Use my picture", see OwnPhotos)
 * in your Google account, so they come back on a new phone, and shows you
 * the pictures of people you share binders with.
 *
 * Online database layout:
 *   users/{uid}/cardPictures/{docId}  one picture: cardId, jpeg (small JPEG), updatedAt
 *
 * Pictures are small JPEGs kept right in the database (like binder covers),
 * so this works on Firebase's free plan. Only you can change your pictures.
 * Other signed-in people can look at them, which is how people in your
 * shared binders see them. Your own picture always wins over a friend's.
 */
class CardPictureSync(
    private val context: Context,
    private val scope: CoroutineScope,
    // Only pictures that fill a gap go online: ones you chose, and scans of
    // cards with no TCGdex picture. (A scan of every card would fill the
    // free database for nothing.)
    private val worthKeeping: suspend (cardId: String) -> Boolean,
) {
    private val isAvailable: Boolean = FirebaseApp.getApps(context).isNotEmpty()
    private val store: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    // updatedAt of the last copy of each picture sent or received, so nothing is copied twice.
    private val prefs = context.getSharedPreferences("card_picture_sync", Context.MODE_PRIVATE)
    private val lock = Mutex()

    private var uid: String? = null
    private var mine: ListenerRegistration? = null
    private val friends = mutableMapOf<String, ListenerRegistration>()

    // Pictures being sent right now, so the same one isn't sent twice at once.
    private val sending: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())

    /** Starts keeping [u]'s pictures online. "Phone only" mode never syncs. */
    fun start(u: AppUser) {
        if (!isAvailable || u.isLocalOnly) {
            stop()
            return
        }
        if (uid == u.uid) return
        stop()
        uid = u.uid
        OwnPhotos.adoptOldScans(context)
        mine = pictures(u.uid).addSnapshotListener { snap, error ->
            if (error != null || snap == null) return@addSnapshotListener
            scope.launch(Dispatchers.IO) { lock.withLock { applyMine(u.uid, snap) } }
        }
    }

    fun stop() {
        mine?.remove()
        mine = null
        friends.values.forEach { it.remove() }
        friends.clear()
        uid = null
    }

    /** Watches the pictures of everyone you share a binder with (and stops for anyone you don't any more). */
    fun watchFriends(friendIds: Set<String>) {
        val me = uid ?: return
        val wanted = friendIds - me
        (friends.keys - wanted).toList().forEach { gone ->
            friends.remove(gone)?.remove()
            scope.launch(Dispatchers.IO) { lock.withLock { dropFriend(gone) } }
        }
        (wanted - friends.keys).forEach { friend ->
            friends[friend] = pictures(friend).addSnapshotListener { snap, error ->
                if (error != null || snap == null) return@addSnapshotListener
                scope.launch(Dispatchers.IO) { lock.withLock { applyFriend(friend, snap) } }
            }
        }
    }

    /** A picture was saved or removed on this phone: send the change. */
    fun changed() {
        val me = uid ?: return
        scope.launch(Dispatchers.IO) { lock.withLock { sendWaiting(me) } }
    }

    // ---- Your own pictures ----

    private suspend fun applyMine(me: String, snap: QuerySnapshot) {
        if (uid != me) return
        val waiting = OwnPhotos.changedIds(context) + OwnPhotos.removedIds(context)
        val online = mutableSetOf<String>()
        for (doc in snap.documents) {
            val cardId = doc.getString(CARD_ID) ?: continue
            online += cardId
            if (cardId in waiting) continue // changed here: this phone's copy is sent below
            val at = doc.getLong(UPDATED_AT) ?: 0L
            if (at > stamp(cardId)) {
                val jpeg = doc.getBlob(JPEG)?.toBytes() ?: continue
                OwnPhotos.saveFromAccount(context, cardId, jpeg)
                setStamp(cardId, at)
            }
        }
        // Only trust "it isn't online" when the answer came from the server.
        if (!snap.metadata.isFromCache) {
            for (cardId in OwnPhotos.allIds(context) - online - waiting) {
                if (stamp(cardId) > 0L) {
                    // It was online before, so it was removed on another phone.
                    OwnPhotos.removeFromAccount(context, cardId)
                    clearStamp(cardId)
                }
            }
        }
        sendWaiting(me)
    }

    private suspend fun sendWaiting(me: String) {
        for (cardId in OwnPhotos.changedIds(context)) {
            if (!sending.add(cardId)) continue
            val file = OwnPhotos.find(context, cardId)
            val bytes = file?.readBytes()
            if (bytes == null || bytes.size > MAX_BYTES || !worthKeeping(cardId)) {
                // Gone meanwhile, too big, or not needed online: nothing to send.
                OwnPhotos.markSent(context, cardId)
                sending.remove(cardId)
                continue
            }
            val at = System.currentTimeMillis()
            val doc = mapOf(CARD_ID to cardId, JPEG to Blob.fromBytes(bytes), UPDATED_AT to at)
            pictures(me).document(docId(cardId)).set(doc)
                .addOnSuccessListener {
                    setStamp(cardId, at)
                    // Changed again while sending? Then it stays waiting.
                    if (file.lastModified() <= at) OwnPhotos.markSent(context, cardId)
                }
                .addOnCompleteListener { sending.remove(cardId) }
        }
        for (cardId in OwnPhotos.removedIds(context)) {
            if (!sending.add(cardId)) continue
            pictures(me).document(docId(cardId)).delete()
                .addOnSuccessListener {
                    OwnPhotos.markSent(context, cardId)
                    clearStamp(cardId)
                }
                .addOnCompleteListener { sending.remove(cardId) }
        }
    }

    // ---- Pictures of people you share binders with ----

    private fun applyFriend(friend: String, snap: QuerySnapshot) {
        if (friend !in friends) return
        val online = mutableSetOf<String>()
        for (doc in snap.documents) {
            val cardId = doc.getString(CARD_ID) ?: continue
            online += cardId
            val at = doc.getLong(UPDATED_AT) ?: 0L
            val key = "$friend:$at"
            if (prefs.getString(FRIEND + cardId, null) == key) continue
            val jpeg = doc.getBlob(JPEG)?.toBytes() ?: continue
            OwnPhotos.saveShared(context, cardId, jpeg)
            prefs.edit { putString(FRIEND + cardId, key) }
        }
        if (!snap.metadata.isFromCache) {
            friendCards(friend).filter { it !in online }.forEach(::dropShared)
        }
    }

    private fun dropFriend(friend: String) = friendCards(friend).forEach(::dropShared)

    /** The cards whose shared picture came from [friend]. */
    private fun friendCards(friend: String): List<String> =
        prefs.all.filter { (k, v) -> k.startsWith(FRIEND) && (v as? String)?.substringBeforeLast(':') == friend }
            .map { it.key.removePrefix(FRIEND) }

    private fun dropShared(cardId: String) {
        OwnPhotos.removeShared(context, cardId)
        prefs.edit { remove(FRIEND + cardId) }
    }

    // ----

    private fun pictures(uid: String) = store.collection(USERS).document(uid).collection(CARD_PICTURES)

    private fun docId(cardId: String) = OwnPhotos.fileName(cardId).removeSuffix(".jpg")

    private fun stamp(cardId: String) = prefs.getLong(MINE + cardId, 0L)
    private fun setStamp(cardId: String, at: Long) = prefs.edit { putLong(MINE + cardId, at) }
    private fun clearStamp(cardId: String) = prefs.edit { remove(MINE + cardId) }

    private companion object {
        const val USERS = "users"
        const val CARD_PICTURES = "cardPictures"
        const val CARD_ID = "cardId"
        const val JPEG = "jpeg"
        const val UPDATED_AT = "updatedAt"
        const val MINE = "mine:"
        const val FRIEND = "friend:"
        // Must match firestore.rules.
        const val MAX_BYTES = 700 * 1024
    }
}
