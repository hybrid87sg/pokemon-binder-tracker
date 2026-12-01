package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/*
 * The small "alive" touches added in the animation refresh (thread "Spruce up
 * app animations"). Every one of them only moves, fades or paints over a card
 * in the drawing step, so nothing is rebuilt on each frame and scrolling stays
 * smooth (the lesson from the last animation fix).
 */

/**
 * A number (or any text with numbers in it, like "42%" or "12 of 80") whose
 * digits roll like a scoreboard. The first time it shows, each digit rolls up
 * from 0; after that, only the digits that change roll, up when the number
 * grows and down when it shrinks.
 */
@Composable
fun RollingText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    delayMillis: Int = 0,
) {
    val zeros = remember { text.map { if (it.isDigit()) '0' else it }.joinToString("") }
    var shown by remember { mutableStateOf(zeros) }
    LaunchedEffect(text) {
        if (shown == zeros && delayMillis > 0) delay(delayMillis.toLong())
        shown = text
    }
    // Same-width digits, so the number doesn't wobble while it rolls.
    val style = TextStyle(fontFeatureSettings = "tnum")
    Row(modifier) {
        val n = shown.length
        shown.forEachIndexed { i, ch ->
            // Counted from the right, so 99 → 100 keeps the ones and tens in place.
            key(n - i) {
                if (ch.isDigit()) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            val up = targetState > initialState
                            (slideInVertically(tween(Motion.Long, easing = Motion.Ease)) { if (up) it else -it } + fadeIn(tween(Motion.Short))) togetherWith
                                (slideOutVertically(tween(Motion.Long, easing = Motion.Ease)) { if (up) -it else it } + fadeOut(tween(Motion.Short))) using
                                SizeTransform(clip = true)
                        },
                        label = "digit",
                    ) { d ->
                        Text(d.toString(), color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, style = style, maxLines = 1)
                    }
                } else {
                    Text(ch.toString(), color = color, fontSize = fontSize, fontWeight = fontWeight, fontFamily = fontFamily, style = style, maxLines = 1)
                }
            }
        }
    }
}

/**
 * True for a short moment after [key] changes (a new search, a screen opening).
 * Rows built in that moment get "dealt" in; rows that scroll into view later
 * simply appear, so scrolling never looks busy.
 */
@Composable
fun dealMoment(key: Any?, millis: Long = 450): Boolean {
    var open by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        delay(millis)
        open = false
    }
    return open
}

/** Goes from 0 to 1 once, after [delayMillis], when [play] is on; otherwise it's simply 1. */
@Composable
fun rememberPlayOnce(play: Boolean, delayMillis: Int, durationMillis: Int): Animatable<Float, AnimationVector1D> {
    val value = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (value.value < 1f) {
            delay(delayMillis.toLong())
            value.animateTo(1f, tween(durationMillis, easing = Motion.Ease))
        }
    }
    return value
}

/**
 * Dealt in like a card from a deck: it flies up from below, a little to the
 * side and turned, then settles. [t] goes 0 → 1; [fromX] is how many of its own
 * widths it starts to the side; [tilt] is its starting turn in degrees.
 */
fun Modifier.dealtIn(t: () -> Float, fromX: Float, tilt: Float): Modifier = graphicsLayer {
    val p = t()
    if (p < 1f) {
        val r = 1f - p
        alpha = (p * 2.5f).coerceAtMost(1f)
        translationX = r * fromX * size.width
        translationY = r * 140.dp.toPx()
        rotationZ = r * tilt
    }
}

/**
 * A band of light that sweeps once across, like tilting a foil card or light
 * catching a plastic sleeve. [p] goes 0 → 1 (nothing is drawn outside that).
 */
fun Modifier.lightSweep(strength: Float = 0.8f, p: () -> Float): Modifier = drawWithContent {
    drawContent()
    val v = p()
    if (v > 0f && v < 1f) {
        val band = size.width * 0.6f
        val x = -band + (size.width + band * 2f) * v
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.38f to Color.White.copy(alpha = strength * 0.2f),
                0.5f to Color.White.copy(alpha = strength),
                0.6f to Color(0xFFFFE9FF).copy(alpha = strength * 0.45f),
                1f to Color.Transparent,
                start = Offset(x - band, 0f),
                end = Offset(x + band, size.height * 0.35f),
            ),
        )
    }
}

/**
 * The page-complete wave: a flash of foil over the card. [a] is how strong it
 * is right now (0 = none).
 */
fun Modifier.foilWash(a: () -> Float): Modifier = drawWithContent {
    drawContent()
    val v = a()
    if (v > 0f) drawRect(holoBrush(size.width), alpha = 0.7f * v, blendMode = BlendMode.Screen)
}

/** How strong the page-complete wave is on one pocket: [p] is the wave's progress in ms, [startMs] when it reaches this pocket. */
fun waveAt(p: Float, startMs: Float, lengthMs: Float = 700f): Float {
    val local = (p - startMs) / lengthMs
    if (local <= 0f || local >= 1f) return 0f
    return if (local < 0.35f) local / 0.35f else 1f - (local - 0.35f) / 0.65f
}

/** The round green tick that pops in when a missing card arrives. [scale] is read while drawing. */
@Composable
fun TickBadge(scale: () -> Float, modifier: Modifier = Modifier) {
    Box(
        modifier.size(20.dp).graphicsLayer {
            val s = scale()
            scaleX = s; scaleY = s
            alpha = if (s <= 0.01f) 0f else 1f
        }.clip(CircleShape).background(Color(0xFF1FB57A)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(11.dp)) {
            val w = size.width
            val path = Path().apply {
                moveTo(w * 0.2f, w * 0.52f)
                lineTo(w * 0.4f, w * 0.71f)
                lineTo(w * 0.8f, w * 0.29f)
            }
            drawPath(path, Color.White, style = Stroke(width = w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
