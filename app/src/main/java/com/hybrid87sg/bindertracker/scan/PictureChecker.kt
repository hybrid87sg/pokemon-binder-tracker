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
    // Height the card is enlarged to before reading (see check).
    private const val WHOLE_HEIGHT = 1600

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
        val (lines, strip) = try {
            // Small saved pictures are enlarged first, so the text is big enough to read.
            val whole = withContext(Dispatchers.Default) { enlarge(card, WHOLE_HEIGHT) }
            read(recognizer, whole) to NameStrip.lines(recognizer, card)
        } finally {
            recognizer.close()
        }
        return Checked(PictureCheck.judge(lines, cardNumber, cardName, nameStrip = strip), card)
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
