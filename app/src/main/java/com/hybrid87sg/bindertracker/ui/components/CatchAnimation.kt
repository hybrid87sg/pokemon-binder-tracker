package com.hybrid87sg.bindertracker.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.ui.theme.CatchLength
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A card that scanning just put in a binder, for the catch animation. */
data class Caught(
    val card: Card,
    // "Kanto binder, page 3, pocket 5"
    val where: String,
    // Tells two catches of the same card apart.
    val at: Long = System.currentTimeMillis(),
)

/** The catch tune (res/raw/catch_tune.mp3, from Ril). Follows the media volume. */
object CatchTune {
    // The file starts with about half a second of quiet before the tune.
    const val LEAD_IN_MS = 480f

    fun play(context: Context): MediaPlayer? = runCatching {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val session = (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        MediaPlayer.create(context, R.raw.catch_tune, attrs, session)?.apply {
            setOnCompletionListener { it.release() }
            start()
        }
    }.getOrNull()

    fun stop(player: MediaPlayer?) {
        runCatching { player?.stop(); player?.release() }
    }
}

/** True when the phone's animations are turned off (Settings > Accessibility). */
fun animationsOff(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

// When each part happens, in milliseconds (same as the approved mockup).
private class Timeline(
    val rise: ClosedFloatingPointRange<Float>,
    val throwAt: ClosedFloatingPointRange<Float>,
    val hit: Float,
    val open: ClosedFloatingPointRange<Float>,
    val pull: ClosedFloatingPointRange<Float>,
    val close: ClosedFloatingPointRange<Float>,
    val drop: ClosedFloatingPointRange<Float>,
    val wobble: ClosedFloatingPointRange<Float>?,
    val click: Float,
    val out: ClosedFloatingPointRange<Float>,
)

private val FullTimeline = Timeline(
    rise = 0f..700f, throwAt = 350f..1000f, hit = 1000f, open = 1000f..1250f, pull = 1050f..1550f,
    close = 1550f..1700f, drop = 1700f..2350f, wobble = 2450f..4150f, click = 4250f, out = 5700f..6250f,
)
private val ShortTimeline = Timeline(
    rise = 0f..350f, throwAt = 150f..600f, hit = 600f, open = 600f..750f, pull = 620f..920f,
    close = 920f..1020f, drop = 1020f..1400f, wobble = null, click = 1450f, out = 2300f..2750f,
)

// Easing helpers: everything moves on curves, nothing stops dead.
private fun clamp(x: Float, a: Float = 0f, b: Float = 1f) = x.coerceIn(a, b)
private fun seg(t: Float, r: ClosedFloatingPointRange<Float>) = clamp((t - r.start) / (r.endInclusive - r.start))
private fun seg(t: Float, a: Float, b: Float) = clamp((t - a) / (b - a))
private fun mix(a: Float, b: Float, u: Float) = a + (b - a) * u
private fun outCubic(u: Float) = 1f - (1f - u).pow(3)
private fun inOut(u: Float) = if (u < .5f) 4f * u * u * u else 1f - (-2f * u + 2f).pow(3) / 2f
private fun bez(p0: Float, p1: Float, p2: Float, u: Float) = (1 - u) * (1 - u) * p0 + 2 * (1 - u) * u * p1 + u * u * p2

/** Settles past 1 and back, like a spring. */
private fun spring(u: Float, k: Float = 7f, z: Float = .45f): Float =
    if (u >= 1f) 1f else 1f - exp(-k * z * u) * cos(k * sqrt(1f - z * z) * u * 1.6f)

private class BallPose(val x: Float, val y: Float, val rot: Float, val s: Float)

private val BallRed = Color(0xFFE3350D)
private val BallWhite = Color(0xFFF4F4F2)
private val BallRim = Color(0xFF1B1B1B)
private val StarYellow = Color(0xFFFFE600)

/**
 * The catch: after a scanned card goes in a binder, the screen dims, the
 * card floats up, a Poké Ball is thrown at it on a curve, the card is
 * pulled inside in a red glow, the ball drops and bounces, wobbles three
 * times (Full only), clicks shut with stars and the catch tune, then
 * drops away. A tap skips it. Drawn frame by frame from one clock.
 */
@Composable
fun CatchOverlay(caught: Caught, length: CatchLength, sound: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val tl = if (length == CatchLength.Short) ShortTimeline else FullTimeline
    var t by remember(caught) { mutableFloatStateOf(0f) }
    val done by rememberUpdatedState(onDone)
    val player = remember(caught) { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(caught) { onDispose { CatchTune.stop(player[0]) } }

    LaunchedEffect(caught) {
        val start = androidx.compose.runtime.withFrameMillis { it }
        var tuneStarted = !sound
        while (t < tl.out.endInclusive) {
            androidx.compose.runtime.withFrameMillis { now -> t = (now - start).toFloat() }
            if (!tuneStarted && t >= tl.click - CatchTune.LEAD_IN_MS) {
                tuneStarted = true
                player[0] = CatchTune.play(context)
            }
        }
        // Let the tune finish on its own after the animation.
        player[0] = null
        done()
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                CatchTune.stop(player[0]); player[0] = null; done()
            }
            .semantics { contentDescription = "Caught ${caught.card.name}. Tap to skip." },
    ) {
        val density = LocalDensity.current
        val w = with(density) { maxWidth.toPx() }
        val h = with(density) { maxHeight.toPx() }
        val cx = w / 2f
        val cy = h * .34f
        val floorY = h * .62f
        val hover = cy - 10f * density.density - 30f * density.density
        val ballR = 32f * density.density
        val cardW = w * .46f
        val cardH = cardW * 88f / 63f
        val dp = density.density
        val fade = 1f - seg(t, tl.out.start + 150f, tl.out.endInclusive)
        val appear = clamp(t / 250f)

        // The dim backdrop.
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = appear * fade }
                .background(Brush.radialGradient(listOf(Color(0xF22B3F78), Color(0xF505070E)), center = Offset(cx, h * .45f), radius = w * 1.1f)),
        )

        // Where the ball is at time tt (null before it's thrown).
        fun pose(tt: Float): BallPose? {
            if (tt < tl.throwAt.start) return null
            if (tt < tl.hit) {
                val u = seg(tt, tl.throwAt)
                val e = 1f - (1f - u).pow(1.6f)
                return BallPose(bez(w * .12f, w * .3f, cx, e), bez(h + 40 * dp, h * .02f, hover, e), 1080f * e, mix(1.6f, 1f, e))
            }
            if (tt < tl.drop.start) {
                // Hops back off the card and hangs there while the card goes in.
                val u = seg(tt, tl.hit, tl.close.start)
                return BallPose(cx, hover - 26 * dp * sin(PI.toFloat() * outCubic(u) * .5f) * (1 - u * .3f), 40f * sin(u * PI.toFloat()) * (1 - u), 1f)
            }
            // Falls with gravity and bounces twice, each lower.
            val u = seg(tt, tl.drop)
            val top = hover - 26 * dp * .7f * .85f
            val hops = listOf(Triple(0f, .5f, top), Triple(.5f, .8f, floorY - 48 * dp), Triple(.8f, 1f, floorY - 14 * dp))
            var y = floorY
            for ((a, c, peak) in hops) if (u in a..c) {
                val q = (u - a) / (c - a)
                y = if (a == 0f) mix(peak, floorY, q * q) else floorY - (floorY - peak) * (1 - (2 * q - 1).pow(2))
            }
            return BallPose(cx, y, 0f, 1f)
        }

        // The card: rises with a spring, bobs, leans toward the ball, then spins and shrinks into it.
        val r = spring(seg(t, tl.rise))
        val bob = sin(t / 380f) * 4f * dp
        val pu = inOut(seg(t, tl.pull))
        val lean = -8f * outCubic(seg(t, tl.throwAt.start, tl.hit)) * (1 - seg(t, tl.pull))
        val cardScale = mix(mix(.6f, 1f, r), 0f, pu) * (1 + .06f * sin(PI.toFloat() * clamp(pu * 2)))
        val cardY = mix(cy + 80 * dp, cy + bob, r) + mix(0f, hover - cy, pu)
        val cardAlpha = if (t < tl.pull.endInclusive) clamp(r * 1.4f) * (1 - seg(pu, .75f, 1f)) else 0f
        val redness = clamp(seg(t, tl.hit, tl.pull.start + 150f) * .9f + pu * .1f)
        if (cardAlpha > 0f) {
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset((cx - cardW / 2).toInt(), (cardY - cardH / 2).toInt()) }
                    .size(with(density) { cardW.toDp() }, with(density) { cardH.toDp() })
                    .graphicsLayer {
                        alpha = cardAlpha
                        rotationZ = lean - 160f * pu * pu
                        scaleX = cardScale
                        scaleY = cardScale
                    },
            ) {
                CardImage(caught.card.largeImageUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), corner = 10.dp, cardId = caught.card.id)
                Box(
                    Modifier.fillMaxSize().graphicsLayer { alpha = redness }.clip(RoundedCornerShape(10.dp))
                        .background(Brush.radialGradient(listOf(Color.White, Color(0xFFFF4B3E)), radius = cardW * .8f)),
                )
            }
        }

        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = fade }) {
            val p = pose(t) ?: return@Canvas
            var sx = 1f
            var sy = 1f
            var angle = 0f
            // Squashes a little each time it lands.
            if (t >= tl.drop.start && t < tl.drop.endInclusive + 120f) {
                val u = seg(t, tl.drop)
                for ((c, amp) in listOf(.5f to .22f, .8f to .12f, 1f to .06f)) {
                    val d = abs(u - c) * (tl.drop.endInclusive - tl.drop.start)
                    if (d < 70f) { val k = 1 - d / 70f; sx += amp * k; sy -= amp * k }
                }
            }
            // Three wobbles, rocking on its base, each smaller; the button flashes red.
            var flash = 0f
            tl.wobble?.let { wob ->
                if (t >= wob.start && t < wob.endInclusive) {
                    val per = (wob.endInclusive - wob.start) / 3f
                    val i = floor((t - wob.start) / per).toInt().coerceIn(0, 2)
                    val q = ((t - wob.start) % per) / per
                    val live = seg(q, 0f, .72f)
                    angle = listOf(24f, 18f, 12f)[i] * sin(live * PI.toFloat() * 2) * sin(live * PI.toFloat())
                    flash = sin(live * PI.toFloat())
                }
            }
            // The click: a little pop.
            val cp = seg(t, tl.click, tl.click + 380f)
            if (cp > 0f && cp < 1f) { val k = sin(cp * PI.toFloat()) * (1 - cp); sx += .25f * k; sy += .25f * k }
            // Then it drops away into the binder.
            var x = p.x
            var y = p.y
            var s = p.s
            val ou = inOut(seg(t, tl.out))
            if (ou > 0f) {
                x = bez(cx, cx + 40 * dp, cx, ou)
                y = bez(floorY, floorY - 140 * dp, h * .9f, ou)
                s = mix(1f, .35f, ou)
            }
            val lidOpen = if (t < tl.close.start) spring(seg(t, tl.open), 8f, .5f) else 1f - outCubic(seg(t, tl.close))
            val cf = seg(t, tl.click, tl.click + 600f)
            val button = when {
                cf > 0f && cf < 1f -> lerp(StarYellow, BallWhite, cf)
                flash > 0f -> lerp(BallWhite, Color(0xFFFF4D4D), flash)
                else -> BallWhite
            }

            // Red light while the card goes in.
            val gu = seg(t, tl.hit, tl.close.endInclusive)
            if (gu > 0f && gu < 1f) {
                val gr = 110 * dp * mix(.4f, 1.2f, gu)
                drawCircle(Brush.radialGradient(listOf(Color(0xCCFF5B4B), Color(0x33FF5B4B), Color.Transparent), center = Offset(cx, hover), radius = gr), gr, Offset(cx, hover), alpha = sin(PI.toFloat() * gu) * .9f)
            }
            // Shadow on the floor, smaller and fainter the higher the ball is.
            if (t >= tl.hit && ou == 0f) {
                val height = clamp((floorY - y) / (floorY - hover))
                val sw = 35 * dp * mix(1f, .4f, height)
                drawOval(Brush.radialGradient(listOf(Color(0xAA000000), Color.Transparent), center = Offset(x, floorY + ballR), radius = sw), Offset(x - sw, floorY + ballR - sw * .2f), Size(sw * 2, sw * .4f), alpha = (1 - height) * .9f + .1f)
            }
            // A faint blur trail while it flies.
            if (t <= tl.hit + 60f) for (i in 1..5) {
                val q = pose(t - i * 22f) ?: continue
                drawBall(q.x, q.y, ballR * q.s, q.rot % 360f, 0f, 1f, 1f, BallWhite, alpha = .35f - i * .06f)
            }
            val spin = if (t < tl.drop.start) p.rot % 360f else 0f
            drawBall(x, y, ballR * s, spin + angle, lidOpen, sx, sy, button)

            // Click: a gold ring and stars drifting out.
            val ru = seg(t, tl.click, tl.click + 600f)
            if (ru > 0f && ru < 1f) drawCircle(StarYellow, 40 * dp * mix(.6f, 2.6f, outCubic(ru)), Offset(cx, floorY), alpha = 1 - ru, style = Stroke(3 * dp))
            for (i in 0 until 9) {
                val su = seg(t, tl.click + (i % 3) * 30f, tl.click + 800f + (i % 3) * 30f)
                if (su <= 0f || su >= 1f) continue
                val a = (-90f + (i - 4) * 24f) * PI.toFloat() / 180f
                val rad = mix(10 * dp, (80 + (i % 2) * 28) * dp, outCubic(su))
                drawStar(Offset(cx + cos(a) * rad, floorY + sin(a) * rad + su * su * 30 * dp), 10 * dp * mix(.4f, 1f, outCubic(su)), su * 140f, sin(PI.toFloat() * su))
            }
        }

        // "Gotcha!" springs up under the ball.
        val bu = spring(seg(t, tl.click + 120f, tl.click + 700f), 7f, .55f)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp)
                .offset { androidx.compose.ui.unit.IntOffset(0, (-h * .2f + (1 - bu) * 24 * dp).toInt()) }
                .graphicsLayer { alpha = clamp(bu) * fade },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Gotcha!", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text(
                "${caught.card.name} was caught! In ${caught.where}",
                color = Color.White.copy(alpha = .85f), fontSize = 14.sp, textAlign = TextAlign.Center,
            )
        }
    }
}

/** A Poké Ball centred at (x, y); it rocks and squashes on its base, and the lid hinges open on the left. */
private fun DrawScope.drawBall(x: Float, y: Float, r: Float, rotation: Float, lidOpen: Float, sx: Float, sy: Float, button: Color, alpha: Float = 1f) {
    val base = Offset(x, y + r)
    rotate(rotation, base) {
        scale(sx, sy, base) {
            val tl = Offset(x - r, y - r)
            val box = Size(r * 2, r * 2)
            val rimW = r * .09f
            drawArc(BallWhite, 0f, 180f, useCenter = true, topLeft = tl, size = box, alpha = alpha)
            drawArc(BallRim, 0f, 180f, useCenter = false, topLeft = tl, size = box, style = Stroke(rimW), alpha = alpha)
            rotate(-78f * lidOpen, Offset(x - r, y)) {
                drawArc(BallRed, 180f, 180f, useCenter = true, topLeft = tl, size = box, alpha = alpha)
                drawArc(BallRim, 180f, 180f, useCenter = false, topLeft = tl, size = box, style = Stroke(rimW), alpha = alpha)
                drawArc(Color.White.copy(alpha = .5f), 200f, 40f, useCenter = false, topLeft = Offset(x - r * .62f, y - r * .62f), size = Size(r * 1.24f, r * 1.24f), style = Stroke(r * .12f), alpha = alpha)
                drawRect(BallRim, Offset(x - r, y - r * .08f), Size(r * 2, r * .08f), alpha = alpha)
            }
            drawRect(BallRim, Offset(x - r, y), Size(r * 2, r * .08f), alpha = alpha)
            drawCircle(BallRim, r * .3f, Offset(x, y), alpha = alpha)
            drawCircle(button, r * .2f, Offset(x, y), alpha = alpha)
        }
    }
}

private fun DrawScope.drawStar(c: Offset, r: Float, turn: Float, alpha: Float) {
    val path = Path()
    for (i in 0 until 10) {
        val rr = if (i % 2 == 0) r else r * .45f
        val a = (-90f + i * 36f) * PI.toFloat() / 180f
        val px = c.x + cos(a) * rr
        val py = c.y + sin(a) * rr
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    rotate(turn, c) { drawPath(path, StarYellow, alpha = alpha.coerceIn(0f, 1f)) }
}
