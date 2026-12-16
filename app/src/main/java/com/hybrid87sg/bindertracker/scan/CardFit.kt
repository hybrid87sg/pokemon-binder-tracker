package com.hybrid87sg.bindertracker.scan

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/**
 * "Line it up" (Ril, 2026-12-16): checks the card's outline against the
 * frame on screen, so the corners go green and the Poké Ball lights up when it
 * lines up, and says what to change when it doesn't.
 *
 * Works on the cut-out picture, which is the frame plus [margin] (a share of
 * the frame's width) on every side.
 */
object CardFit {

    /** Is the card lined up with the frame, and if not, a short tip. */
    data class Fit(val aligned: Boolean, val tip: String?)

    // How far (share of the frame's width) each card corner may be from its bracket.
    const val CORNER_SLACK = 0.10f
    // Card smaller / bigger than the frame by more than this (share of its area) gets "Move closer" / "Move back".
    private const val TOO_SMALL = 0.80f
    private const val TOO_BIG = 1.15f
    // Tilt (degrees) that gets "Straighten the card".
    private const val MAX_TILT = 5.0

    /** The frame inside a picture of [w] x [h]: left, top, right, bottom. */
    fun frameIn(w: Int, h: Int, margin: Float): FloatArray {
        val frameW = w / (1f + 2f * margin)
        val m = frameW * margin
        return floatArrayOf(m, m, w - m, h - m)
    }

    /**
     * Puts four corners ([xy] = x0, y0, x1, y1, ...) in the order top left,
     * top right, bottom right, bottom left.
     */
    fun ordered(xy: FloatArray): FloatArray {
        val pts = (0 until 4).map { xy[it * 2] to xy[it * 2 + 1] }
        val top = pts.sortedBy { it.second }.take(2).sortedBy { it.first }
        val bottom = pts.sortedBy { it.second }.drop(2).sortedBy { it.first }
        val tl = top[0]; val tr = top[1]; val bl = bottom[0]; val br = bottom[1]
        return floatArrayOf(tl.first, tl.second, tr.first, tr.second, br.first, br.second, bl.first, bl.second)
    }

    fun fit(corners: FloatArray, w: Int, h: Int, margin: Float): Fit {
        val c = ordered(corners)
        val (l, t, r, b) = frameIn(w, h, margin).toList()
        val frameW = r - l
        val frameH = b - t
        val guide = floatArrayOf(l, t, r, t, r, b, l, b)
        var far = 0f
        for (i in 0 until 4) far = max(far, hypot(c[i * 2] - guide[i * 2], c[i * 2 + 1] - guide[i * 2 + 1]))
        if (far <= CORNER_SLACK * frameW) return Fit(true, null)

        val size = area(c) / (frameW * frameH)
        val tilt = max(
            abs(Math.toDegrees(atan2((c[3] - c[1]).toDouble(), (c[2] - c[0]).toDouble()))),
            abs(Math.toDegrees(atan2((c[6] - c[0]).toDouble(), (c[7] - c[1]).toDouble()))),
        )
        val tip = when {
            size < TOO_SMALL -> "Move closer"
            size > TOO_BIG -> "Move back a little"
            tilt > MAX_TILT -> "Straighten the card"
            else -> "Line the card up with the corners"
        }
        return Fit(false, tip)
    }

    // Area of the four-sided shape (shoelace formula).
    private fun area(c: FloatArray): Float {
        var s = 0f
        for (i in 0 until 4) {
            val j = (i + 1) % 4
            s += c[i * 2] * c[j * 2 + 1] - c[j * 2] * c[i * 2 + 1]
        }
        return abs(s) / 2f
    }
}
