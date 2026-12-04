package com.hybrid87sg.bindertracker.pokedex

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pokémon cries (the sound each Pokémon makes in the games), from PokéAPI's
 * free cries collection on GitHub. In plain words: the first time you tap the
 * speaker for a Pokémon, the app downloads its cry (a tiny file, about 7 KB)
 * and keeps it in the app's own storage. After that it plays with no internet.
 *
 * "Classic" is the old Game Boy style cry. Only Pokémon up to Genesect (#649)
 * have one.
 */
object Cries {
    private const val BASE = "https://raw.githubusercontent.com/PokeAPI/cries/main/cries/pokemon"
    private const val FOLDER = "cries"
    const val LAST_CLASSIC = 649

    private val lock = Mutex()

    fun hasClassic(dexId: Int) = dexId in 1..LAST_CLASSIC

    /** Where the cry is (or will be) saved. The files are named .ogg but play fine either way. */
    fun file(context: Context, dexId: Int, classic: Boolean): File =
        File(File(context.filesDir, FOLDER), "$dexId-${if (classic) "classic" else "latest"}.ogg")

    fun url(dexId: Int, classic: Boolean) = "$BASE/${if (classic) "legacy" else "latest"}/$dexId.ogg"

    /** The saved cry, downloading it first if this phone doesn't have it yet. */
    suspend fun get(context: Context, dexId: Int, classic: Boolean): File = lock.withLock {
        withContext(Dispatchers.IO) {
            val target = file(context, dexId, classic)
            if (target.length() > 0) return@withContext target
            target.parentFile?.mkdirs()
            val conn = URL(url(dexId, classic)).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                if (conn.responseCode != 200) throw IOException("No cry (HTTP ${conn.responseCode})")
                // Save to a spare name first, so a half-finished download never looks like a cry.
                val part = File(target.parentFile, target.name + ".part")
                conn.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
                if (part.length() == 0L || !part.renameTo(target)) {
                    part.delete()
                    throw IOException("Couldn't save the cry")
                }
                target
            } finally {
                conn.disconnect()
            }
        }
    }
}
