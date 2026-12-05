package com.hybrid87sg.bindertracker.scan

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognizer
import kotlinx.coroutines.tasks.await

/**
 * Reads the card's name from just the strip across its top (Ril, 2026-12-05:
 * "OCR the name on top"). The strip is cut out and enlarged before reading,
 * so the name is big and clear and nothing else on the card (attacks, rules
 * text, "Evolves from ...") can be mistaken for it.
 */
object NameStrip {
    // The name bar is in the top ~16% of a card (63 x 88 mm, name about 4-12 mm down).
    private const val STRIP = 0.16f
    // The strip is enlarged to this width, so the letters are big for the reader.
    private const val WIDTH = 1400

    /** The top strip of [card], enlarged. Null if the picture is too small to cut. */
    fun cut(card: Bitmap): Bitmap? = runCatching {
        val h = (card.height * STRIP).toInt()
        if (h < 8 || card.width < 16) return null
        val strip = Bitmap.createBitmap(card, 0, 0, card.width, h)
        if (strip.width >= WIDTH) strip
        else Bitmap.createScaledBitmap(strip, WIDTH, (h.toLong() * WIDTH / card.width).toInt().coerceAtLeast(1), true)
    }.getOrNull()

    /** The lines read from the top strip of [card] (in the strip's own pixels). */
    suspend fun lines(recognizer: TextRecognizer, card: Bitmap): List<TextLine> {
        val strip = cut(card) ?: return emptyList()
        return runCatching {
            recognizer.process(InputImage.fromBitmap(strip, 0)).await().textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    TextLine(line.text, box.left, box.top, box.right, box.bottom)
                }
            }
        }.getOrDefault(emptyList())
    }

    /** The card's name from its top strip, or null if it couldn't be read. */
    suspend fun name(recognizer: TextRecognizer, card: Bitmap): String? =
        CardTextParser.nameFromStrip(lines(recognizer, card))
}
