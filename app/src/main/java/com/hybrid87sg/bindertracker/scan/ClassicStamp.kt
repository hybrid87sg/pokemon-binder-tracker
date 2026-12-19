package com.hybrid87sg.bindertracker.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Looks for the Pikachu "30" logo that every 30th Classic Collection card has
 * (Ril, 2026-12-19). It's the one thing that tells a Classic card from the
 * old card it copies: same picture, same number, same words.
 *
 * How: the card is split into three see-through layers: Pikachu yellow, the
 * red of the "3" and "0", and the black ear tips. The logo cut from Classic
 * Charizard (inside the app) is slid over every spot of the card, at a few
 * sizes and turned four ways (it's sideways on the sideways cards), and the
 * best fit is the score.
 *
 * Tested on the 30 Classic card pictures and 27 old cards (and blurred,
 * tinted copies of them, like a phone photo): no old card ever scored above
 * 0.46, and most Classic cards score 0.55 to 0.9. Below [FOUND] the app asks.
 * Same steps as the Python test in the PR (cv2 is the same library).
 */
object ClassicStamp {
    /** At least this score: the logo is there, so it's the Classic card. */
    const val FOUND = 0.50f

    private const val W = 400
    private const val H = 557
    private val SCALES = (0 until 9).map { 0.75 + it * (0.55 / 8) }
    private val TURNS = listOf(-1, Core.ROTATE_90_CLOCKWISE, Core.ROTATE_90_COUNTERCLOCKWISE, Core.ROTATE_180)

    private val ready: Boolean by lazy { runCatching { OpenCVLoader.initLocal() }.getOrDefault(false) }
    @Volatile private var logo: Mat? = null

    // The logo on Classic Charizard (30th-c-001), as layers, once.
    private fun logo(context: Context): Mat? = logo ?: synchronized(this) {
        logo ?: runCatching {
            val art = context.assets.open("card-art/30th-c-001.webp").use { BitmapFactory.decodeStream(it) }
            val card = Bitmap.createScaledBitmap(art, W, H, true)
            val spot = Bitmap.createBitmap(card, 308, 222, 85, 73)
            layers(spot)
        }.getOrNull()?.also { logo = it }
    }

    // Yellow, red and black layers, each 0 or 1.
    private fun layers(picture: Bitmap): Mat {
        val rgba = Mat().also { Utils.bitmapToMat(picture.copy(Bitmap.Config.ARGB_8888, false), it) }
        val rgb = Mat().also { Imgproc.cvtColor(rgba, it, Imgproc.COLOR_RGBA2RGB) }
        val hsv = Mat().also { Imgproc.cvtColor(rgb, it, Imgproc.COLOR_RGB2HSV) }
        val yellow = Mat().also { Core.inRange(hsv, Scalar(20.0, 140.0, 170.0), Scalar(34.0, 255.0, 255.0), it) }
        val red = Mat().also { Core.inRange(hsv, Scalar(0.0, 130.0, 110.0), Scalar(8.0, 255.0, 255.0), it) }
        val red2 = Mat().also { Core.inRange(hsv, Scalar(170.0, 130.0, 110.0), Scalar(180.0, 255.0, 255.0), it) }
        Core.bitwise_or(red, red2, red)
        val black = Mat().also { Core.inRange(hsv, Scalar(0.0, 0.0, 0.0), Scalar(180.0, 255.0, 69.0), it) }
        val merged = Mat().also { Core.merge(listOf(yellow, red, black), it) }
        val out = Mat().also { merged.convertTo(it, CvType.CV_32FC3, 1.0 / 255) }
        listOf(rgba, rgb, hsv, yellow, red, red2, black, merged).forEach { it.release() }
        return out
    }

    /**
     * How sure it is that [card] (cut out and straightened, see
     * DetailMatcher.straighten) has the logo, about 0 to 1, or null if it
     * couldn't look. Takes about a third of a second, so only run it when a
     * Classic card and its old original both match.
     */
    fun score(context: Context, card: Bitmap): Float? {
        if (!ready) return null
        val template = logo(context) ?: return null
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(card, W, H, true)
            val picture = layers(scaled)
            var best = 0.0
            for (turn in TURNS) {
                val turned = if (turn < 0) template else Mat().also { Core.rotate(template, it, turn) }
                for (s in SCALES) {
                    val t = Mat().also { Imgproc.resize(turned, it, Size(), s, s, Imgproc.INTER_NEAREST) }
                    if (t.cols() < picture.cols() && t.rows() < picture.rows()) {
                        val result = Mat().also { Imgproc.matchTemplate(picture, t, it, Imgproc.TM_CCOEFF_NORMED) }
                        // A flat spot can give "not a number"; those never count.
                        Core.patchNaNs(result, 0.0)
                        best = maxOf(best, Core.minMaxLoc(result).maxVal)
                        result.release()
                    }
                    t.release()
                }
                if (turned !== template) turned.release()
            }
            picture.release()
            best.toFloat()
        }.getOrNull()
    }

}
