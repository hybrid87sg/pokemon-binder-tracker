package com.hybrid87sg.bindertracker.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import android.media.MediaActionSound
import com.hybrid87sg.bindertracker.scan.DetailMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Size as GeoSize
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.hybrid87sg.bindertracker.GuideRect
import com.hybrid87sg.bindertracker.scan.CardFit
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.PocketWithCard
import com.hybrid87sg.bindertracker.scan.LiveCheck
import com.hybrid87sg.bindertracker.scan.LiveStep
import com.hybrid87sg.bindertracker.scan.PageReader
import com.hybrid87sg.bindertracker.scan.ReadCard
import com.hybrid87sg.bindertracker.ui.components.BackButton
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.max
import kotlin.math.roundToInt

private val CamDark = Color(0xFF121211)
private val CamLight = Color(0xFFF6F4EF)
private val CamMuted = Color(0xFFB8B4A8)
private val LockGreen = Color(0xFF8CF0C8)
internal val WaitGold = Color(0xFFFFD36E)
private val FailRed = Color(0xFFFFB4AB)

// Scanning a missing card: how many failed tries before we suggest searching for it.
const val MISSING_SCAN_TRIES = 5
// How often the camera picture is read (at most).
private const val LOOK_EVERY_MS = 200L

/** How far each check got, for the list under the camera. */
enum class StepState { Waiting, Checking, Found, NotFound, Skipped }

data class StepRow(val state: StepState = StepState.Waiting, val note: String = "")

/** The four checks, in order: number, name, moves, artwork. */
data class Ladder(
    val number: StepRow = StepRow(),
    val name: StepRow = StepRow(),
    val moves: StepRow = StepRow(),
    val artwork: StepRow = StepRow(),
)

/** What live scanning has to work with: the checks and what to do with the answer. */
class LiveScanActions(
    val check: suspend (ReadCard) -> LiveCheck,
    val artwork: suspend (ReadCard, Bitmap, List<Card>) -> Card?,
    // Put the card in a pocket.
    val place: (position: Int, card: Card, picture: Bitmap?) -> Unit,
    // Not sure: open search for this pocket with the name typed in.
    val unsure: (position: Int, name: String, picture: Bitmap?, guesses: List<Card>) -> Unit,
    // "Choose from list" without a name.
    val chooseFromList: (position: Int) -> Unit,
    // "Take a photo instead": the old way.
    val photo: (position: Int, file: File, guide: GuideRect) -> Unit,
    val done: () -> Unit,
)

/** Where the frame sits on the camera preview (in screen pixels), to cut it out of each camera picture. */
private data class CropBox(val previewW: Float, val previewH: Float, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    /**
     * Cuts the frame out of a camera picture. [seen] is the part of the
     * picture the preview shows (the camera's crop rect, in the sideways
     * picture's pixels); with none, it's worked out the way the preview fills
     * the screen and trims the picture's edges ("fill centre"). A little extra
     * round the frame is kept ([MARGIN]), so the card's edges are in.
     */
    fun cut(picture: Bitmap, turn: Int = 0, seen: android.graphics.Rect? = null): Bitmap? {
        // The camera's picture may be sideways ([turn] degrees clockwise to be
        // upright). Work out the frame in the upright picture, then find the same
        // part of the sideways one, so only that small part is copied and turned
        // (not the whole picture: that was ~20 MB of copying 5 times a second).
        val quarter = turn == 90 || turn == 270
        val rawW = picture.width
        val rawH = picture.height
        val upW = if (quarter) rawH else rawW
        val upH = if (quarter) rawW else rawH
        if (upW <= 0 || upH <= 0 || previewW <= 0f || previewH <= 0f) return null
        // The part the preview shows, in the upright picture: left, top, width, height.
        val crop = seen?.takeIf { it.width() > 0 && it.height() > 0 && it.right <= rawW && it.bottom <= rawH }
        val (vx, vy, vw, vh) = if (crop != null) {
            // "Line it up" (2026-12-16): the camera says exactly which part the preview shows,
            // so the cut-out matches the brackets on every phone instead of being guessed.
            when (turn) {
                90 -> listOf(rawH - crop.bottom, crop.left, crop.height(), crop.width())
                180 -> listOf(rawW - crop.right, rawH - crop.bottom, crop.width(), crop.height())
                270 -> listOf(crop.top, rawW - crop.right, crop.height(), crop.width())
                else -> listOf(crop.left, crop.top, crop.width(), crop.height())
            }.map { it.toFloat() }
        } else {
            val scale = max(previewW / upW, previewH / upH)
            val shownW = previewW / scale
            val shownH = previewH / scale
            listOf((upW - shownW) / 2f, (upH - shownH) / 2f, shownW, shownH)
        }
        val sx = vw / previewW
        val sy = vh / previewH
        val margin = (right - left) * MARGIN
        val l = (vx + (left - margin) * sx).roundToInt().coerceIn(0, upW - 1)
        val t = (vy + (top - margin) * sy).roundToInt().coerceIn(0, upH - 1)
        val r = (vx + (right + margin) * sx).roundToInt().coerceIn(l + 1, upW)
        val b = (vy + (bottom + margin) * sy).roundToInt().coerceIn(t + 1, upH)
        // The same box in the sideways picture: x0, y0, x1, y1.
        val (x0, y0, x1, y1) = when (turn) {
            90 -> listOf(t, rawH - r, b, rawH - l)
            180 -> listOf(rawW - r, rawH - b, rawW - l, rawH - t)
            270 -> listOf(rawW - b, l, rawW - t, r)
            else -> listOf(l, t, r, b)
        }
        // Big enough for the small print, small enough to read quickly.
        val maxH = 1400
        val shrink = if (b - t > maxH) maxH.toFloat() / (b - t) else 1f
        val m = Matrix().apply {
            if (turn != 0) postRotate(turn.toFloat())
            if (shrink < 1f) postScale(shrink, shrink)
        }
        val cut = Bitmap.createBitmap(picture, x0, y0, x1 - x0, y1 - y0, m, true)
        // The camera's picture is filled again for the next look, so never hand it on itself.
        return if (cut === picture) picture.copy(picture.config ?: Bitmap.Config.ARGB_8888, false) else cut
    }

    companion object {
        // Extra kept round the frame on every side, as a share of the frame's width.
        const val MARGIN = 0.06f
    }
}

/**
 * Scans one card: when the card is in the frame the camera snaps one photo
 * (see [CardCamera.snap]) and reads it. Checks, in order, stopping at the first that's sure:
 * 1. the card number and set size (e.g. 025/198),
 * 2. the name,
 * 3. the moves (to tell apart cards with the same name),
 * 4. the artwork (once, only when the others couldn't decide).
 * A card found by its number alone (name unreadable) needs a second photo
 * that agrees. If nothing is sure, search opens with the name already typed in.
 */
@Composable
fun LiveScanRoute(
    startPosition: Int,
    pockets: List<PocketWithCard>,
    autoNext: Boolean,
    onAutoNextChange: (Boolean) -> Unit,
    picturesListReady: Boolean,
    actions: LiveScanActions,
    onBack: () -> Unit,
    // Scanning a missing card in: its name. Then the camera doesn't jump to search when it
    // isn't sure; it counts a failed try instead, and after 5 suggests searching for this card.
    wantedName: String? = null,
) {
    val context = LocalContext.current
    val camera = rememberCardCamera()
    val controller = camera.controller
    val textReader = camera.textReader
    var previewBounds by camera::previewBounds
    var guideBounds by camera::guideBounds

    var position by remember { mutableIntStateOf(startPosition) }
    var ladder by remember { mutableStateOf(Ladder()) }
    var status by remember { mutableStateOf("Line the card up, then tap the ball") }
    var locked by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    // Missing card: failed tries so far, and whether we've stopped to suggest searching.
    var fails by remember { mutableIntStateOf(0) }
    var giveUp by remember { mutableStateOf(false) }
    var lastPicture by remember { mutableStateOf<Bitmap?>(null) }
    val currentPockets by rememberUpdatedState(pockets)
    val currentAutoNext by rememberUpdatedState(autoNext)

    LaunchedEffect(Unit) {
        var misses = 0
        // A card found by its number alone (name unreadable) must be found the same way on a second photo.
        var numberOnlyId: String? = null
        val placed = mutableSetOf<Int>()

        // Missing card: this try didn't work. Count it, and after 5 stop and suggest searching.
        suspend fun failedTry(picture: Bitmap) {
            fails += 1
            lastPicture = picture
            locked = false
            if (fails >= MISSING_SCAN_TRIES) {
                giveUp = true
                status = "Couldn't match this card"
            } else {
                status = "Couldn't match it. Try again ($fails of $MISSING_SCAN_TRIES)" +
                    if (fails == 1) ". Move closer, or tilt it away from the light." else ". Take it out of a shiny sleeve if you can."
                // Time to read the tip and move the card before the next photo.
                delay(1_500)
            }
        }

        // The photo couldn't be read: snap again straight away.
        fun missed() {
            misses++
            ladder = Ladder()
            locked = false
            status = if (misses >= 3) "Can't read this card. Move closer, or tilt it away from the light." else "Couldn't read it. Line it up and tap again."
        }

        // Puts the card in the pocket. Returns true when the screen is finished.
        suspend fun place(card: Card, picture: Bitmap): Boolean {
            locked = true
            actions.place(position, card, picture)
            placed += position
            added = "Caught ${card.name}! In pocket ${position + 1}"
            status = "Got it"
            val next = if (currentAutoNext) nextPocketToScan(currentPockets, position, placed) else null
            delay(900)
            added = null
            if (next == null) {
                actions.done()
                return true
            }
            position = next
            ladder = Ladder()
            locked = false
            status = "Now pocket ${next + 1}. Line up the next card and tap the ball."
            return false
        }

        while (true) {
            // Waiting for "Search for it" or "Keep scanning".
            if (giveUp) snapshotFlow { giveUp }.first { !it }
            val shot = camera.snap()
            val picture = shot.picture
            status = "Got it. Reading the card…"
            ladder = Ladder(number = StepRow(StepState.Checking, ""))
            val read = shot.read ?: runCatching { PageReader.readCard(textReader, picture) }.getOrNull()
            if (read == null || (read.name == null && read.number == null)) { missed(); continue }
            val check = runCatching { actions.check(read) }.getOrDefault(LiveCheck.NoCard)
            ladder = ladderFor(read, check)
            when (check) {
                is LiveCheck.NoCard -> missed()
                is LiveCheck.Sure -> {
                    if (check.step == LiveStep.Number && read.name == null && check.card.id != numberOnlyId) {
                        numberOnlyId = check.card.id
                        missed()
                        continue
                    }
                    misses = 0
                    numberOnlyId = null
                    if (place(check.card, picture)) break
                }
                is LiveCheck.Unsure -> {
                    status = if (picturesListReady) "Comparing the artwork…" else "Getting the card pictures list (one time)…"
                    ladder = ladder.copy(artwork = StepRow(StepState.Checking, ""))
                    val card = if (check.name != null || check.shortlist.isNotEmpty()) {
                        runCatching { actions.artwork(read, picture, check.shortlist) }.getOrNull()
                    } else null
                    if (card != null) {
                        misses = 0
                        ladder = ladder.copy(artwork = StepRow(StepState.Found, "1 clear match"))
                        if (place(card, picture)) break
                        continue
                    }
                    ladder = ladder.copy(artwork = StepRow(StepState.NotFound, "no sure match"))
                    when {
                        wantedName != null -> failedTry(picture)
                        check.name != null -> {
                            actions.unsure(position, check.name, picture, check.shortlist)
                            break
                        }
                        else -> missed()
                    }
                }
            }
        }
    }

    fun takePhoto() {
        val preview = previewBounds ?: return
        val guide = guideBounds ?: return
        capturing = true
        val fractions = GuideRect(
            left = ((guide.left - preview.left) / preview.width).coerceIn(0f, 1f),
            top = ((guide.top - preview.top) / preview.height).coerceIn(0f, 1f),
            right = ((guide.right - preview.left) / preview.width).coerceIn(0f, 1f),
            bottom = ((guide.bottom - preview.top) / preview.height).coerceIn(0f, 1f),
        )
        val file = File(context.filesDir, "pages/${UUID.randomUUID()}.jpg").apply { parentFile?.mkdirs() }
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    capturing = false
                    actions.photo(position, file, fractions)
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    status = "Couldn't take the photo. Hold the phone still and try again."
                }
            },
        )
    }

    LiveScanScreen(
        position = position,
        ladder = ladder,
        status = if (camera.hold > 0f && camera.snapped == null) "Hold still…" else status,
        locked = locked || camera.snapped != null || camera.cardInFrame,
        ready = camera.cardInFrame,
        hold = camera.hold,
        tip = camera.tip,
        added = added,
        autoNext = autoNext,
        onAutoNextChange = onAutoNextChange,
        capturing = capturing,
        onBack = onBack,
        onChooseFromList = { actions.chooseFromList(position) },
        onTakePhoto = ::takePhoto,
        tries = if (wantedName != null) fails else null,
        giveUp = giveUp,
        wantedName = wantedName,
        onSearchWanted = { wantedName?.let { actions.unsure(position, it, lastPicture, emptyList()) } },
        onKeepScanning = {
            fails = 0
            giveUp = false
            status = "Line the card up, then tap the ball"
        },
        onPreviewPositioned = { previewBounds = it },
        onGuidePositioned = { guideBounds = it },
        onSnap = { camera.snapNow.set(true) },
        overlay = { SnapOverlay(camera) },
        cameraPreview = { modifier ->
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        // Draws like a normal view, so it slides smoothly with the screen.
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        this.controller = controller
                    }
                },
                modifier = modifier,
            )
        },
    )
}

/** The live camera: its controller, the text reader, and the cut-out pictures of the frame it sends a few times a second. */
internal class CardCamera(
    val controller: LifecycleCameraController,
    val textReader: com.google.mlkit.vision.text.TextRecognizer,
    val frames: Channel<Bitmap>,
    // True while a picture is being read; no new pictures are sent until it's set back to false.
    val busy: AtomicBoolean,
) {
    // Where the preview and the frame are on screen, to cut the frame out of each picture.
    var previewBounds by mutableStateOf<Rect?>(null)
    var guideBounds by mutableStateOf<Rect?>(null)
    // A whole card is inside the frame right now (the corners go green).
    var cardInFrame by mutableStateOf(false)
    // The photo that was snapped, shown small in the corner while it's read.
    var snapped by mutableStateOf<Bitmap?>(null)
    // Goes up by one for each snap, to flash the screen.
    var snaps by mutableIntStateOf(0)
    // The shutter button was tapped: snap once the shake from the tap has settled.
    val snapNow = AtomicBoolean(false)
    // After the shutter is tapped: how far through taking the photo (0 to 1); "Hold still…".
    var hold by mutableFloatStateOf(0f)
    // What to change so the card lines up ("Move closer"), or null.
    var tip by mutableStateOf<String?>(null)
}

/** A photo snapped for reading, and what was already read on it (if anything). */
internal class Snap(val picture: Bitmap, val read: ReadCard?)

// The shutter: wait this long for the shake from the tap to settle, then keep the sharpest of this many looks.
private const val SHUTTER_SETTLE_MS = 300L
private const val SHUTTER_LOOKS = 3

/** Takes the next picture from the camera, then lets it send another. */
private suspend fun CardCamera.nextLook(): Bitmap {
    val picture = frames.receive()
    busy.set(false)
    return picture
}

/**
 * Waits for the shutter (Ril, 2026-12-16: no more snapping by itself). Until
 * it's tapped, each look checks the card against the frame's corners
 * ([CardFit]): [CardCamera.tip] says what to change, and [CardCamera.cardInFrame]
 * turns the corners green and lights up the ball when it lines up. After the
 * tap it waits [SHUTTER_SETTLE_MS] for the shake to settle, then snaps the
 * sharpest of the next [SHUTTER_LOOKS] looks.
 */
internal suspend fun CardCamera.snap(): Snap {
    snapped = null
    hold = 0f
    tip = null
    // A tap from before (while the last photo was read) doesn't count.
    snapNow.set(false)
    // A picture left waiting from before is old: start from a fresh one.
    frames.tryReceive()
    busy.set(false)
    // When the shutter was tapped (0 = not yet), and the sharpest look since.
    var tappedAt = 0L
    var tapLooks = 0
    var best: Bitmap? = null
    var bestSharp = -1.0
    while (true) {
        val picture = nextLook()
        val now = SystemClock.elapsedRealtime()
        if (tappedAt == 0L && snapNow.getAndSet(false)) {
            tappedAt = now
            tip = null
            hold = 0.01f
        }
        if (tappedAt > 0 && now - tappedAt < SHUTTER_SETTLE_MS) continue
        val look = withContext(Dispatchers.Default) { DetailMatcher.look(picture) }
        if (tappedAt > 0) {
            if (look.sharpness > bestSharp) { best = picture; bestSharp = look.sharpness }
            hold = (++tapLooks).toFloat() / SHUTTER_LOOKS
            if (tapLooks >= SHUTTER_LOOKS) return taken(Snap(best ?: picture, null))
            continue
        }
        val corners = look.corners
        if (look.card && corners != null) {
            val fit = CardFit.fit(corners, picture.width, picture.height, CropBox.MARGIN)
            cardInFrame = fit.aligned
            tip = fit.tip
        } else {
            cardInFrame = false
            tip = null
        }
    }
}

private fun CardCamera.taken(shot: Snap): Snap {
    cardInFrame = false
    tip = null
    hold = 0f
    snapped = shot.picture
    snaps += 1
    return shot
}

/** The flash, the click, and the snapped photo parked in the top corner while it's read. */
@Composable
internal fun BoxScope.SnapOverlay(camera: CardCamera) {
    val flash = remember { Animatable(0f) }
    val sound = remember { runCatching { MediaActionSound().apply { load(MediaActionSound.SHUTTER_CLICK) } }.getOrNull() }
    DisposableEffect(Unit) { onDispose { sound?.release() } }
    LaunchedEffect(camera.snaps) {
        if (camera.snaps > 0) {
            runCatching { sound?.play(MediaActionSound.SHUTTER_CLICK) }
            flash.snapTo(0.8f)
            flash.animateTo(0f, tween(350))
        }
    }
    Box(Modifier.matchParentSize().graphicsLayer { alpha = flash.value }.background(Color.White))
    val photo = camera.snapped
    androidx.compose.animation.AnimatedVisibility(
        visible = photo != null,
        enter = androidx.compose.animation.scaleIn(initialScale = 2.2f) + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.fadeOut(),
        modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 68.dp, end = 16.dp),
    ) {
        val last = remember { arrayOfNulls<Bitmap>(1) }
        photo?.let { last[0] = it }
        last[0]?.let { b ->
            val image = remember(b) { b.asImageBitmap() }
            androidx.compose.foundation.Image(
                image,
                contentDescription = "The photo being read",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.width(64.dp).aspectRatio(63f / 88f)
                    .shadow(10.dp, RoundedCornerShape(8.dp))
                    .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

/**
 * The shutter, a Poké Ball (Ril, 2026-12-16): the only way to take the photo.
 * Its centre lights up when the card lines up ([ready]); tapping presses it in
 * and gives it a little wobble. Its look is Me > Appearance > Scan button.
 */
@Composable
internal fun SnapButton(onClick: () -> Unit, ready: Boolean = false, modifier: Modifier = Modifier) {
    val style = com.hybrid87sg.bindertracker.ui.theme.ScanButtonSetting.style
    val wobble = remember { Animatable(0f) }
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        PokeBall(
            style = style,
            ready = ready,
            modifier = Modifier.size(80.dp)
                .graphicsLayer { rotationZ = wobble.value; scaleX = press.value; scaleY = press.value }
                .clip(CircleShape)
                .clickable(onClickLabel = "Take the photo", role = androidx.compose.ui.semantics.Role.Button) {
                    onClick()
                    scope.launch {
                        press.animateTo(0.9f, tween(90))
                        press.animateTo(1f, tween(140))
                    }
                    scope.launch {
                        for (angle in listOf(-14f, 10f, -5f, 0f)) wobble.animateTo(angle, tween(110))
                    }
                }
                .semantics { contentDescription = "Take the photo" },
        )
        Text("Tap to snap", color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A Poké Ball drawn in one of the [com.hybrid87sg.bindertracker.ui.theme.ScanButtonStyle]s. */
@Composable
internal fun PokeBall(
    style: com.hybrid87sg.bindertracker.ui.theme.ScanButtonStyle,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val glow by animateFloatAsState(if (ready) 1f else 0f, tween(250), label = "ready")
    val appColour = AppColors.Accent
    Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = center
        val outline = style == com.hybrid87sg.bindertracker.ui.theme.ScanButtonStyle.Outline
        val rim = if (outline) Color.White else Color(0xFF1B1B1B)
        val band = r * 0.16f
        val rimW = r * 0.08f
        if (!outline) {
            val top = if (style == com.hybrid87sg.bindertracker.ui.theme.ScanButtonStyle.AppColour) appColour else Color(0xFFE3350D)
            drawArc(top, 180f, 180f, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = GeoSize(r * 2, r * 2))
            drawArc(Color(0xFFF4F4F2), 0f, 180f, useCenter = true, topLeft = Offset(c.x - r, c.y - r), size = GeoSize(r * 2, r * 2))
        } else {
            drawCircle(Color.Black.copy(alpha = 0.25f), r)
        }
        drawRect(rim, topLeft = Offset(c.x - r, c.y - band / 2f), size = GeoSize(r * 2, band))
        drawCircle(rim, r - rimW / 2f, style = Stroke(rimW))
        // The centre button: glows green when the card lines up.
        val inner = r * 0.34f
        if (glow > 0f) drawCircle(LockGreen.copy(alpha = 0.55f * glow), inner * (1.4f + 0.4f * glow))
        drawCircle(rim, inner)
        val face = if (outline) lerp(Color.Transparent, LockGreen, glow) else lerp(Color(0xFFF4F4F2), Color.White, glow)
        drawCircle(if (outline && glow == 0f) Color(0xFF121211) else face, inner * 0.7f)
    }
}

/** Starts the camera for live card reading (used by pocket scanning and the Scan tab). */
@Composable
internal fun rememberCardCamera(): CardCamera {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            // Preview and live pictures in the same shape, so the frame lines up with both.
            setPreviewResolutionSelector(
                ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build(),
            )
            setImageAnalysisResolutionSelector(
                ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    // Sharp enough to read the small card number.
                    .setResolutionStrategy(ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                    .build(),
            )
            setImageAnalysisBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            setImageAnalysisOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
        }
    }
    // The camera starts once the screen has finished sliding in (the screen is
    // only "resumed" then), so starting it doesn't make the slide stutter.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
        controller.bindToLifecycle(lifecycleOwner)
    }
    DisposableEffect(lifecycleOwner) {
        onDispose { controller.unbind() }
    }

    val textReader = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val frames = remember { Channel<Bitmap>(Channel.CONFLATED) }
    val busy = remember { AtomicBoolean(false) }
    val crop = remember { AtomicReference<CropBox?>(null) }
    val camera = remember { CardCamera(controller, textReader, frames, busy) }
    LaunchedEffect(camera.previewBounds, camera.guideBounds) {
        val p = camera.previewBounds
        val g = camera.guideBounds
        crop.set(if (p == null || g == null) null else CropBox(p.width, p.height, g.left - p.left, g.top - p.top, g.right - p.left, g.bottom - p.top))
    }

    DisposableEffect(Unit) {
        val executor = Executors.newSingleThreadExecutor()
        var last = 0L
        // One picture, filled again for each look, instead of a new big one every time.
        var reuse: Bitmap? = null
        controller.setImageAnalysisAnalyzer(executor) { proxy ->
            try {
                val now = SystemClock.elapsedRealtime()
                val box = crop.get()
                if (box != null && !busy.get() && now - last >= LOOK_EVERY_MS) {
                    last = now
                    val plane = proxy.planes.firstOrNull()
                    val full = if (plane != null && plane.pixelStride == 4 && plane.rowStride == proxy.width * 4) {
                        val b = reuse?.takeIf { it.width == proxy.width && it.height == proxy.height }
                            ?: Bitmap.createBitmap(proxy.width, proxy.height, Bitmap.Config.ARGB_8888).also { reuse = it }
                        plane.buffer.rewind()
                        b.copyPixelsFromBuffer(plane.buffer)
                        b
                    } else proxy.toBitmap()
                    box.cut(full, proxy.imageInfo.rotationDegrees, proxy.cropRect.takeIf { full.width == proxy.width && full.height == proxy.height })?.let { picture ->
                        busy.set(true)
                        frames.trySend(picture)
                    }
                }
            } catch (_: Throwable) {
                busy.set(false)
            } finally {
                proxy.close()
            }
        }
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            executor.shutdown()
            textReader.close()
        }
    }
    return camera
}

/**
 * The next pocket on the page still waiting for a card: after [from] first,
 * then from the start. Skips pockets marked empty and ones just filled.
 */
fun nextPocketToScan(pockets: List<PocketWithCard>, from: Int, placed: Set<Int>): Int? {
    val open = pockets.filter { it.cardId == null && !it.isEmpty && it.position != from && it.position !in placed }.map { it.position }.sorted()
    return open.firstOrNull { it > from } ?: open.firstOrNull()
}

/** Fills in the list of checks from one look. */
fun ladderFor(read: ReadCard, check: LiveCheck, artwork: StepRow = StepRow()): Ladder {
    val printed = read.printedNumber
    return when (check) {
        is LiveCheck.NoCard -> Ladder()
        is LiveCheck.Sure -> when (check.step) {
            LiveStep.Number -> Ladder(
                number = StepRow(StepState.Found, printed.orEmpty()),
                name = if (read.name != null) StepRow(StepState.Found, "matches") else StepRow(StepState.Skipped, "not needed"),
                moves = StepRow(StepState.Skipped, "not needed"),
                artwork = StepRow(StepState.Skipped, "not needed"),
            )
            LiveStep.Name -> Ladder(
                number = numberRow(read),
                name = StepRow(StepState.Found, check.card.name),
                moves = StepRow(StepState.Skipped, "not needed"),
                artwork = StepRow(StepState.Skipped, "not needed"),
            )
            LiveStep.Moves -> Ladder(
                number = numberRow(read),
                name = StepRow(StepState.Found, "${check.card.name} · ${check.sameName} cards"),
                moves = StepRow(StepState.Found, "1 match"),
                artwork = StepRow(StepState.Skipped, "not needed"),
            )
            LiveStep.Artwork -> Ladder(
                number = numberRow(read),
                name = StepRow(StepState.Found, check.card.name),
                moves = StepRow(StepState.Skipped, ""),
                artwork = StepRow(StepState.Found, "1 clear match"),
            )
        }
        is LiveCheck.Unsure -> Ladder(
            number = numberRow(read),
            name = when {
                check.name == null -> StepRow(StepState.Checking, "reading…")
                check.sameName == 0 -> StepRow(StepState.NotFound, "no card called ${check.name}")
                else -> StepRow(StepState.Found, "${check.name} · ${check.sameName} cards")
            },
            moves = when {
                check.name == null || check.sameName == 0 -> StepRow(StepState.Waiting, "")
                check.movesNarrowed -> StepRow(StepState.Found, "${check.sameName} → ${check.shortlist.size} cards")
                else -> StepRow(StepState.NotFound, "didn't narrow it")
            },
            artwork = artwork,
        )
    }
}

private fun numberRow(read: ReadCard): StepRow =
    read.printedNumber?.let { StepRow(StepState.NotFound, "$it not found") } ?: StepRow(StepState.NotFound, "can't read")

/** The look of the live camera screen. [cameraPreview] is swapped for a plain box in tests. */
@Composable
fun LiveScanScreen(
    position: Int,
    ladder: Ladder,
    status: String,
    locked: Boolean,
    added: String?,
    autoNext: Boolean,
    onAutoNextChange: (Boolean) -> Unit,
    capturing: Boolean,
    onBack: () -> Unit,
    onChooseFromList: () -> Unit,
    onTakePhoto: () -> Unit,
    onPreviewPositioned: (Rect) -> Unit,
    onGuidePositioned: (Rect) -> Unit,
    cameraPreview: @Composable (Modifier) -> Unit,
    // Scanning a missing card: failed tries so far (null = an ordinary scan).
    tries: Int? = null,
    // After 5 failed tries: suggest searching for [wantedName] instead.
    giveUp: Boolean = false,
    wantedName: String? = null,
    onSearchWanted: () -> Unit = {},
    onKeepScanning: () -> Unit = {},
    // The shutter button (null = none), and the snap flash + photo drawn over everything.
    onSnap: (() -> Unit)? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    // Holding still: how far through (0 to 1), and what to change so the card lines up.
    hold: Float = 0f,
    tip: String? = null,
    // The card lines up with the frame: the ball's centre lights up.
    ready: Boolean = false,
) {
    Box(Modifier.fillMaxSize().background(CamDark)) {
        cameraPreview(Modifier.fillMaxSize().onGloballyPositioned { onPreviewPositioned(it.boundsInRoot()) })
        // Darker outside the frame (Ril, 2026-12-16), so the card stands out.
        var guide by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        ScanVeil(guide)

        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(CamDark.copy(alpha = 0.6f)).statusBarsPadding().padding(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton("Back", onBack, color = CamLight)
                Spacer(Modifier.weight(1f))
                Text(wantedName?.let { "Scan $it · pocket ${position + 1}" } ?: "Scan pocket ${position + 1}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = CamLight)
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 48.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
                val aspect = 63f / 88f
                val frameWidth = if (maxWidth < maxHeight * aspect) maxWidth else maxHeight * aspect
                val corner by animateColorAsState(if (locked) LockGreen else CamLight, label = "corners")
                val held by animateFloatAsState(hold, tween(180), label = "hold")
                Box(
                    Modifier.width(frameWidth).aspectRatio(aspect)
                        .onGloballyPositioned { it.boundsInRoot().let { r -> guide = r; onGuidePositioned(r) } }
                        .drawBehind { drawScanCorners(corner, if (locked) 0f else held) },
                )
                ScanTip(tip, Modifier.align(Alignment.TopCenter))
                Text(
                    added ?: status,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .background(if (added != null) AppColors.Success else CamDark.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
            if (onSnap != null && !giveUp) SnapButton(onSnap, ready, Modifier.fillMaxWidth().padding(bottom = 10.dp))
            // Missing card: one dot per try, red once it has failed.
            if (tries != null) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp)
                        .semantics(mergeDescendants = true) { contentDescription = "$tries of $MISSING_SCAN_TRIES tries failed" },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                ) {
                    repeat(MISSING_SCAN_TRIES) { i ->
                        Box(Modifier.size(10.dp).background(if (i < tries) FailRed else Color.White.copy(alpha = 0.3f), CircleShape))
                    }
                }
            }

            // The checks, and the other ways to fill the pocket.
            Column(
                Modifier.fillMaxWidth()
                    .background(AppColors.Surface, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .navigationBarsPadding()
                    .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              if (giveUp && wantedName != null) {
                // 5 failed scans: search for the card instead (or keep trying).
                Text("Still can't match it?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AppColors.Ink)
                Text(
                    "$MISSING_SCAN_TRIES scans didn't work. Lighting, sleeves and glare can get in the way. You can search for the card and put it in yourself.",
                    style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted,
                )
                Spacer(Modifier.size(4.dp))
                com.hybrid87sg.bindertracker.ui.components.PrimaryButton(
                    text = "Search for $wantedName", onClick = onSearchWanted,
                    icon = com.hybrid87sg.bindertracker.R.drawable.ic_search,
                )
                com.hybrid87sg.bindertracker.ui.components.TonalButton("Keep scanning", onClick = onKeepScanning)
              } else {
                LadderRow(1, "Card number & set", ladder.number)
                LadderRow(2, "Name", ladder.name)
                LadderRow(3, "Moves", ladder.moves)
                LadderRow(4, "Artwork", ladder.artwork)
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Then scan the next empty pocket", style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink, modifier = Modifier.weight(1f))
                    com.hybrid87sg.bindertracker.ui.components.TickSwitch(checked = autoNext, onCheckedChange = onAutoNextChange)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    // A missing card goes in by scanning, so we know you have it: no list until 5 tries fail.
                    if (tries == null) {
                        TextButton(onClick = onChooseFromList) { Text("Choose from list", color = AppColors.AccentText, fontWeight = FontWeight.SemiBold) }
                    } else Spacer(Modifier.size(1.dp))
                    TextButton(onClick = onTakePhoto, enabled = !capturing) {
                        Text(if (capturing) "Taking photo…" else "Take a photo instead", color = AppColors.AccentText, fontWeight = FontWeight.SemiBold)
                    }
                }
              }
            }
        }
        overlay()
    }
}

@Composable
private fun LadderRow(number: Int, label: String, row: StepRow) {
    val (dot, onDot) = when (row.state) {
        StepState.Found -> AppColors.Success to AppColors.White
        StepState.Checking -> AppColors.Accent to AppColors.White
        StepState.NotFound -> AppColors.CheckFill to AppColors.Black
        StepState.Waiting, StepState.Skipped -> AppColors.Surface2 to AppColors.Muted
    }
    val faded = row.state == StepState.Skipped
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(24.dp).background(dot, CircleShape)
                .then(if (row.state == StepState.Checking) Modifier.border(2.dp, WaitGold, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (row.state == StepState.Found) "✓" else "$number", color = onDot, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (faded) AppColors.Muted else AppColors.Ink, modifier = Modifier.weight(1f))
        Text(
            row.note,
            fontSize = 13.sp,
            color = when (row.state) {
                StepState.Found -> AppColors.SuccessText
                StepState.NotFound -> AppColors.Check
                else -> AppColors.Muted
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.2f, fill = false),
        )
    }
}

/** The frame's corner brackets; while the card is held still they fill up gold from each corner ([hold], 0 to 1). */
internal fun DrawScope.drawScanCorners(corner: Color, hold: Float) {
    val len = 24.dp.toPx()
    val w = 3.5.dp.toPx()
    val s = size
    listOf(
        Offset(0f, 0f) to Offset(1f, 1f), Offset(s.width, 0f) to Offset(-1f, 1f),
        Offset(0f, s.height) to Offset(1f, -1f), Offset(s.width, s.height) to Offset(-1f, -1f),
    ).forEach { (p, d) ->
        drawLine(corner, p, Offset(p.x + d.x * len, p.y), w, cap = StrokeCap.Round)
        drawLine(corner, p, Offset(p.x, p.y + d.y * len), w, cap = StrokeCap.Round)
        if (hold > 0f) {
            val f = len * hold.coerceIn(0f, 1f)
            drawLine(WaitGold, p, Offset(p.x + d.x * f, p.y), w + 1.dp.toPx(), cap = StrokeCap.Round)
            drawLine(WaitGold, p, Offset(p.x, p.y + d.y * f), w + 1.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** What to change so the card lines up ("Move closer"), above the frame. */
@Composable
internal fun ScanTip(tip: String?, modifier: Modifier = Modifier) {
    if (tip == null) return
    Text(
        tip,
        color = WaitGold,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .background(CamDark.copy(alpha = 0.7f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

// How dark the camera picture is outside the frame (Ril picked Medium).
private const val VEIL_ALPHA = 0.6f

/** A dark, see-through layer over the camera picture, with a card-shaped window at [guide] (root coordinates). */
@Composable
internal fun ScanVeil(guide: androidx.compose.ui.geometry.Rect?, modifier: Modifier = Modifier) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    Canvas(modifier.fillMaxSize().onGloballyPositioned { origin = it.boundsInRoot().topLeft }) {
        val g = guide ?: return@Canvas
        val window = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(g.translate(-origin), androidx.compose.ui.geometry.CornerRadius(10.dp.toPx())))
        }
        clipPath(window, androidx.compose.ui.graphics.ClipOp.Difference) {
            drawRect(Color.Black.copy(alpha = VEIL_ALPHA))
        }
    }
}
