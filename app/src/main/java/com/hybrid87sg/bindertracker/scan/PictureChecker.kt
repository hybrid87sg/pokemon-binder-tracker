package com.hybrid87sg.bindertracker.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * The phone side of [PictureCheck]: loads the picture you picked, finds the
 * card in it, and reads its text with ML Kit (the same on-phone reader
 * scanning uses, so no internet is needed).
 */
object PictureChecker {
    // Big enough for the small card number to be readable.
    private const val MAX_SIDE = 2000
    // Sizes the card is enlarged to before reading (see check).
    private const val WHOLE_HEIGHT = 1600
    private const val STRIP_WIDTH = 2400

    /** The checked picture: [card] is the card cut out and straightened (null if none was found). */
    class Checked(val result: PictureCheck.Result, val card: Bitmap?)

    suspend fun check(context: Context, uri: Uri, cardNumber: String, cardName: String): Checked? {
        val photo = withContext(Dispatchers.IO) { load(context, uri) } ?: return null
        val card = withContext(Dispatchers.Default) {
            // A picture of just the card (like artwork saved from a website) is used as it is.
            // A photo of a card on a table is cut out and straightened, like scanning does.
            if (PictureCheck.isCardShaped(photo.width, photo.height)) photo else DetailMatcher.straighten(photo)
        } ?: return Checked(PictureCheck.noCard, null)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val lines = try {
            // The card number is printed very small. On a saved picture it can be
            // only a few pixels tall, too small for the text reader, which then
            // misreads digits. So the card is read twice: enlarged as a whole
            // (for the name), and its bottom strip enlarged a lot more (for the number).
            val whole = withContext(Dispatchers.Default) { enlarge(card, WHOLE_HEIGHT) }
            val bottom = withContext(Dispatchers.Default) { bottomStrip(card) }
            read(recognizer, whole) + (bottom?.let { read(recognizer, it, topOffset = whole.height) } ?: emptyList())
        } finally {
            recognizer.close()
        }
        return Checked(PictureCheck.judge(lines, cardNumber, cardName), card)
    }

    private suspend fun read(recognizer: com.google.mlkit.vision.text.TextRecognizer, picture: Bitmap, topOffset: Int = 0): List<TextLine> =
        runCatching {
            recognizer.process(InputImage.fromBitmap(picture, 0)).await().textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    // The strip's lines are placed below the whole card's, so they count as "at the bottom".
                    TextLine(line.text, box.left, box.top + topOffset, box.right, box.bottom + topOffset)
                }
            }
        }.getOrDefault(emptyList())

    /** [picture] scaled up (never down) to [height] pixels tall. */
    private fun enlarge(picture: Bitmap, height: Int): Bitmap {
        if (picture.height >= height) return picture
        val width = (picture.width.toLong() * height / picture.height).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(picture, width, height, true)
    }

    /** The bottom 14% of the card (where the number is), enlarged so the number is easy to read. */
    private fun bottomStrip(card: Bitmap): Bitmap? = runCatching {
        val top = (card.height * 0.86f).toInt()
        val strip = Bitmap.createBitmap(card, 0, top, card.width, card.height - top)
        val scale = (STRIP_WIDTH.toFloat() / strip.width).coerceAtLeast(1f)
        if (scale == 1f) strip else Bitmap.createScaledBitmap(strip, STRIP_WIDTH, (strip.height * scale).toInt().coerceAtLeast(1), true)
    }.getOrNull()

    /** The picked picture, the right way up and no bigger than [MAX_SIDE]. */
    private fun load(context: Context, uri: Uri): Bitmap? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null
        // Phone cameras save photos sideways and note the turn needed in the "EXIF" data.
        val degrees = resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val big = maxOf(raw.width, raw.height)
        val shrink = if (big > MAX_SIDE) MAX_SIDE.toFloat() / big else 1f
        if (degrees == 0f && shrink == 1f) {
            raw
        } else {
            val m = Matrix().apply { postScale(shrink, shrink); postRotate(degrees) }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        }
    }.getOrNull()
}
