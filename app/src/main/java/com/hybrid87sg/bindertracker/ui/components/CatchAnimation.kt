package com.hybrid87sg.bindertracker.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.airbnb.lottie.LottieProperty
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.rememberLottieComposition
import com.airbnb.lottie.compose.rememberLottieDynamicProperties
import com.airbnb.lottie.compose.rememberLottieDynamicProperty
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.BundledArt
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.OfflineArt
import com.hybrid87sg.bindertracker.data.OwnPhotos
import com.hybrid87sg.bindertracker.ui.theme.CatchLength
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.withTimeoutOrNull
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Angle
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.emitter.Emitter
import nl.dionsegijn.konfetti.core.models.Shape
import nl.dionsegijn.konfetti.core.models.Size
import kotlin.math.max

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

/*
 * The catch is a Lottie motion graphic (res/raw/catch_ball.json, Ril approved the
 * 2.5D mockup on 2026-12-18). It is made by make_catch_lottie.py in the project
 * files (catch-animation/lottie) and drawn at 720 x 1280, 60 frames a second:
 *   0-62 card stands up, ball thrown | 62-126 hit, lid hinges open at the back,
 *   card pulled in | 132-208 drop and bounces | 214-292 three wobbles |
 *   300 click | 372-400 ball goes away.
 * The picture slot named "card" gets the real picture of the card just scanned.
 * The app adds the dim backdrop, the Konfetti star burst on the click, the tune
 * and the "Gotcha!" text (so it uses the app's font).
 */
private const val FPS = 60f
private const val LAST_FRAME = 400f
private const val CLICK_FRAME = 300f
private const val GOTCHA_FROM = 308f
private const val GOTCHA_TO = 372f
private const val FADE_FROM = 376f
// Where the ball rests, in the animation's 720 x 1280 picture.
private const val BALL_Y = 860f
// Short plays at double speed and skips the wobbles.
private const val SHORT_SPEED = 2f
private const val SKIP_FROM = 210f
private const val SKIP_TO = 292f
// The card picture slot is 330 x 461; the picture is made at twice that for sharpness.
private const val SLOT_W = 660
private const val SLOT_H = 922

/** Which animation frame to show [ms] after the start. */
private fun frameAt(ms: Float, short: Boolean): Float {
    if (!short) return ms * FPS / 1000f
    val f = ms * SHORT_SPEED * FPS / 1000f
    return if (f >= SKIP_FROM) f + (SKIP_TO - SKIP_FROM) else f
}

/** When (ms after the start) the ball clicks shut. */
private fun clickMs(short: Boolean): Float =
    if (short) (CLICK_FRAME - (SKIP_TO - SKIP_FROM)) / (SHORT_SPEED * FPS) * 1000f else CLICK_FRAME / FPS * 1000f

private fun clamp(x: Float) = x.coerceIn(0f, 1f)

/**
 * The catch: after a card goes in a binder, the screen dims, the card stands
 * up, a Poké Ball is thrown at it, the lid swings open and the card is pulled
 * in, the ball drops, wobbles three times (Full only) and clicks shut with a
 * star burst and the catch tune, then goes away. A tap skips it.
 */
@Composable
fun CatchOverlay(caught: Caught, length: CatchLength, sound: Boolean, onDone: () -> Unit) {
    val context = LocalContext.current
    val short = length == CatchLength.Short
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.catch_ball))
    var picture by remember(caught) { mutableStateOf<Bitmap?>(null) }
    var ms by remember(caught) { mutableFloatStateOf(-1f) }
    var appear by remember(caught) { mutableFloatStateOf(0f) }
    var burst by remember(caught) { mutableStateOf(emptyList<Party>()) }
    val done by rememberUpdatedState(onDone)
    val player = remember(caught) { arrayOfNulls<MediaPlayer>(1) }
    DisposableEffect(caught) { onDispose { CatchTune.stop(player[0]) } }

    // The card's picture for the slot in the animation (a plain card if none can be found quickly).
    LaunchedEffect(caught) {
        picture = withTimeoutOrNull(1500) { cardSlotPicture(context, caught.card) } ?: blankSlotPicture()
    }

    LaunchedEffect(caught, composition, picture) {
        if (composition == null || picture == null) {
            // Dim the screen while the animation file and picture get ready.
            val s = withFrameMillis { it }
            while (true) withFrameMillis { appear = clamp((it - s) / 250f) }
        }
        val fromAppear = appear
        val start = withFrameMillis { it }
        var tuneStarted = !sound
        val tuneAt = clickMs(short) - CatchTune.LEAD_IN_MS
        while (frameAt(ms.coerceAtLeast(0f), short) < LAST_FRAME) {
            withFrameMillis { now -> ms = (now - start).toFloat() }
            appear = max(fromAppear, clamp(ms / 250f))
            if (!tuneStarted && ms >= tuneAt) {
                tuneStarted = true
                player[0] = CatchTune.play(context)
            }
            if (burst.isEmpty() && frameAt(ms, short) >= CLICK_FRAME) burst = listOf(starBurst())
        }
        // Let the tune finish on its own after the animation.
        player[0] = null
        done()
    }

    val frame = if (ms < 0f) 0f else frameAt(ms, short)
    val fade = 1f - clamp((frame - FADE_FROM) / (LAST_FRAME - FADE_FROM))
    val cardPicture = picture ?: remember { blankSlotPicture() }
    val properties = rememberLottieDynamicProperties(
        rememberLottieDynamicProperty(LottieProperty.IMAGE, cardPicture, "card"),
    )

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
        // The animation fits the screen width and sits in the middle.
        val picH = w * 1280f / 720f
        val top = (h - picH) / 2f
        val ballY = top + BALL_Y / 1280f * picH

        // The dim backdrop.
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = appear * fade }
                .background(Brush.radialGradient(listOf(Color(0xF22B3F78), Color(0xF505070E)), center = Offset(w / 2f, h * .42f), radius = w * 1.1f)),
        )
        if (ms >= 0f) {
            LottieAnimation(
                composition = composition,
                progress = { clamp(frame / LAST_FRAME) },
                modifier = Modifier.fillMaxSize(),
                maintainOriginalImageBounds = true,
                dynamicProperties = properties,
                contentScale = ContentScale.Fit,
                alignment = Alignment.Center,
                clipToCompositionBounds = false,
            )
        }
        // Konfetti: real star particles that burst from the ball on the click.
        if (burst.isNotEmpty()) {
            KonfettiView(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade },
                parties = remember(burst, ballY, h) {
                    burst.map { it.copy(position = Position.Relative(.5, (ballY / h).toDouble())) }
                },
            )
        }

        // "Gotcha!" springs up under the ball.
        val bu = clamp((frame - GOTCHA_FROM) / 30f) * (1f - clamp((frame - GOTCHA_TO) / 8f))
        val rise = 1f - clamp((frame - GOTCHA_FROM) / 22f)
        val dp = density.density
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp)
                .offset { IntOffset(0, (ballY + 96 * dp + rise * rise * 24 * dp).toInt()) }
                .graphicsLayer { alpha = bu; scaleX = 1f - .08f * rise; scaleY = 1f - .08f * rise },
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

/** The star burst on the click: yellow, white and red stars spraying up from the ball. */
private fun starBurst() = Party(
    angle = Angle.TOP,
    spread = 120,
    speed = 18f,
    maxSpeed = 42f,
    damping = .9f,
    size = listOf(Size(10, 4f), Size(14), Size(18, 6f)),
    colors = listOf(0xFFE14D, 0xFFFFFF, 0xE3350D),
    shapes = listOf(Shape.Polygon.star(5, .45f)),
    timeToLive = 1800,
    position = Position.Relative(.5, .67),
    emitter = Emitter(duration = 120, TimeUnit.MILLISECONDS).max(70),
)

/**
 * The card's picture, cropped to the card slot with rounded corners. Same places
 * as CardImage: the copy saved on the phone, TCGdex, the picture inside the app,
 * then your own photo of the card.
 */
private suspend fun cardSlotPicture(context: Context, card: Card): Bitmap? {
    val loader = SingletonImageLoader.get(context)
    val sources = listOfNotNull<Any>(
        OfflineArt.find(context, card.id), card.largeImageUrl, BundledArt.find(context, card.id),
        OwnPhotos.find(context, card.id), OwnPhotos.findShared(context, card.id),
    )
    for (source in sources) {
        val request = ImageRequest.Builder(context).data(source).allowHardware(false).build()
        val result = runCatching { loader.execute(request) }.getOrNull()
        if (result is SuccessResult) runCatching { result.image.toBitmap() }.getOrNull()?.let { return roundedSlot(it) }
    }
    return null
}

/** Fills the 63:88 slot (cropping the middle if the shape differs) with rounded corners. */
private fun roundedSlot(src: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(SLOT_W, SLOT_H, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val scale = max(SLOT_W / src.width.toFloat(), SLOT_H / src.height.toFloat())
    val shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate((SLOT_W - src.width * scale) / 2f, (SLOT_H - src.height * scale) / 2f)
        })
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader }
    canvas.drawRoundRect(RectF(0f, 0f, SLOT_W.toFloat(), SLOT_H.toFloat()), 32f, 32f, paint)
    return out
}

/** A plain card for when no picture could be found. */
private fun blankSlotPicture(): Bitmap {
    val out = Bitmap.createBitmap(SLOT_W, SLOT_H, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE9E6DF.toInt() }
    canvas.drawRoundRect(RectF(0f, 0f, SLOT_W.toFloat(), SLOT_H.toFloat()), 32f, 32f, paint)
    paint.color = 0xFFC9C4B8.toInt()
    canvas.drawRoundRect(RectF(36f, 90f, SLOT_W - 36f, SLOT_H * .55f), 16f, 16f, paint)
    return out
}
