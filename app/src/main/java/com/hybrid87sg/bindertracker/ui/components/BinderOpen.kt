package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.ui.theme.windowBackground
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Opening a binder from the shelf (the "2.5D" binder).
 *
 * The binders on the shelf are flat drawings. When you tap one, it lifts off
 * the shelf, turns to face you (from its spine on Spine side), glides to where
 * the page screen shows the page, and its cover swings open onto the page.
 * The page under the cover is the page screen's own drawing of the binder
 * (shared through a [GraphicsLayer], see PageScreen), so when the page screen
 * appears there's nothing to change: no saved photos, no backup openings.
 * Back plays it in reverse, from a picture of the page taken as you leave.
 *
 * Everything is drawn by [BinderOpenOverlay], over every screen, while the
 * shelf stays underneath and the app's background fades in between.
 */
object BinderOpen {
    const val OpenMillis = 1800
    const val CloseMillis = 1200

    enum class Phase { Idle, Opening, Closing }

    /**
     * True when the last binder was opened from List view: no flight, its page fades in and
     * slides up from the bottom, and Back slides it down again (see MainActivity).
     */
    var rising by mutableStateOf(false)
        private set

    /** A binder is opening from List view (no flight). Forgets the last flight so Back can't fly to an old spot. */
    fun rise() {
        reset()
        rising = true
    }

    /** What the overlay is doing. */
    var phase by mutableStateOf(Phase.Idle)
        private set

    // The binder last opened from the shelf, and where it stood (in the window, in pixels).
    var binderId by mutableStateOf<String?>(null)
        private set
    internal var source: Rect? = null
    internal var fromSpine = true
    internal var wide = false
    internal var cover: CoverLook? = null
    internal var spineName = ""
    internal var spineTag = ""
    internal var spinePicture: ImageBitmap? = null
    internal var spineFill: Float? = null

    // The page screen's binder area: its drawing and where it sits (in the window, in pixels).
    internal var pageLayer by mutableStateOf<GraphicsLayer?>(null)
    internal var pageRect by mutableStateOf<Rect?>(null)
    private var pageFor: String? = null
    internal var closingPicture: ImageBitmap? = null

    // When the move started (frame clock, nanoseconds); 0 = waiting for the page to be laid out.
    internal var startNanos by mutableLongStateOf(0L)

    /** True while [id]'s binder is flying, so the shelf hides its own drawing of it. */
    fun hides(id: String) = phase != Phase.Idle && binderId == id

    /**
     * Starts opening [id] from [source] (its spine or cover on the shelf, in the
     * window). The page screen should be shown straight away (see MainActivity:
     * it stays hidden until the binder has landed).
     */
    fun open(
        id: String,
        source: Rect,
        fromSpine: Boolean,
        wide: Boolean,
        cover: CoverLook,
        spineName: String,
        spineTag: String,
        spinePicture: ImageBitmap?,
        spineFill: Float? = null,
    ) {
        rising = false
        binderId = id
        this.source = source
        this.fromSpine = fromSpine
        this.wide = wide
        this.cover = cover
        this.spineName = spineName
        this.spineTag = spineTag
        this.spinePicture = spinePicture
        this.spineFill = spineFill
        pageLayer = null
        pageRect = null
        pageFor = id
        closingPicture = null
        startNanos = 0L
        phase = Phase.Opening
        // The page screen waits (hidden) until the binder has landed, and its cards
        // don't pop in: they're already in place under the cover.
        com.hybrid87sg.bindertracker.ui.three.PageLanding.arrive(OpenMillis + 80L)
    }

    /** The page screen of binder [id] shares its binder area (call whenever it changes). */
    fun pageShows(id: String, layer: GraphicsLayer, rect: Rect?) {
        if (id != pageFor) return
        pageLayer = layer
        if (rect != null && rect.width > 1f && rect.height > 1f) pageRect = rect
    }

    /** The page screen of binder [id] went away. */
    fun pageGone(id: String, layer: GraphicsLayer) {
        if (id == pageFor && pageLayer === layer && phase != Phase.Closing) pageLayer = null
    }

    /** True if Back from binder [id]'s page can fly the binder back onto the shelf. */
    fun canClose(id: String?, wide: Boolean): Boolean =
        id != null && id == binderId && phase == Phase.Idle && this.wide == wide &&
            source != null && pageRect != null && pageLayer != null

    /**
     * Starts putting the binder back: takes a picture of the page as it is now,
     * then the caller goes back to the shelf (the overlay covers the change).
     */
    suspend fun close() {
        val layer = pageLayer ?: return
        closingPicture = runCatching { layer.toImageBitmap() }.getOrNull()
        startNanos = 0L
        phase = Phase.Closing
    }

    /** Stops whatever is playing (e.g. Back pressed while the binder was still opening). */
    fun cancel() {
        if (phase != Phase.Idle) finish()
    }

    internal fun finish() {
        phase = Phase.Idle
        closingPicture = null
        startNanos = 0L
    }

    /** Forgets everything (Me > Fix problems > Reset animations). */
    fun reset() {
        finish()
        binderId = null
        source = null
        pageLayer = null
        pageRect = null
        pageFor = null
    }
}

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun ease(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - ((-2f * t + 2f).let { it * it * it }) / 2f
private fun out(t: Float) = 1f - (1f - t).let { it * it * it }
private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

/**
 * Draws the binder opening or closing (see [BinderOpen]) over the whole app.
 * Put it last in the app's main box, so it's on top of every screen.
 */
@Composable
fun BinderOpenOverlay() {
    val phase = BinderOpen.phase
    if (phase == BinderOpen.Phase.Idle) return
    val opening = phase == BinderOpen.Phase.Opening
    val rect = BinderOpen.pageRect
    var now by remember { mutableLongStateOf(0L) }
    // The clock: starts once the page has been laid out, runs every frame until done.
    LaunchedEffect(phase, rect != null) {
        if (rect == null) {
            // (If the page never shows, give up rather than hide the binder for ever.)
            kotlinx.coroutines.delay(1500)
            if (BinderOpen.pageRect == null) BinderOpen.finish()
            return@LaunchedEffect
        }
        while (true) {
            val frame = withFrameNanos { it }
            if (BinderOpen.startNanos == 0L) BinderOpen.startNanos = frame
            now = frame
            val ms = (frame - BinderOpen.startNanos) / 1_000_000f
            // Opening: stay a moment after landing while the page screen fades in over it.
            val end = if (opening) BinderOpen.OpenMillis + 160f + 140f else BinderOpen.CloseMillis.toFloat()
            if (ms >= end) {
                BinderOpen.finish()
                break
            }
        }
    }
    val start = BinderOpen.startNanos
    val ms = if (start == 0L || now == 0L) 0f else (now - start) / 1_000_000f
    val t = (ms / (if (opening) BinderOpen.OpenMillis else BinderOpen.CloseMillis)).coerceIn(0f, 1f)
    // Closing plays the opening backwards.
    val u = if (opening) t else 1f - t
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInWindow() }) {
        // The app's background fades in over the shelf (and out again on the way back).
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = out(seg(u, 0.04f, 0.42f)) }.windowBackground())

        val source = BinderOpen.source
        val cover = BinderOpen.cover
        if (rect == null || source == null || cover == null) {
            // Not laid out yet: show the binder where it stands on the shelf.
            return@Box
        }
        val wide = BinderOpen.wide
        // The part that flies: the whole page folded, the right-hand page unfolded.
        val front = if (wide) Rect(rect.center.x, rect.top, rect.right, rect.bottom) else rect
        val fl = front.left - origin.x
        val ft = front.top - origin.y
        val w = front.width
        val h = front.height
        val s = Rect(source.left - origin.x, source.top - origin.y, source.right - origin.x, source.bottom - origin.y)
        val spine = BinderOpen.fromSpine

        val p1 = out(seg(u, 0f, 0.12f))
        val pf = ease(seg(u, 0.06f, 0.55f))
        val po = ease(seg(u, 0.34f, 0.9f))
        val turn = if (spine) ease(seg(u, 0.04f, 0.5f)) else 1f
        // Scale at the start: the spine's height (Spine side) or the cover's size (Cover side).
        val sy0 = s.height / h
        val sx0 = if (spine) sy0 else s.width / w
        val sx = mix(sx0, 1f, pf)
        val sy = mix(sy0, 1f, pf)
        // Where the hinge (the page's left edge) starts: the spine's right edge, or the cover's left edge.
        val startX = if (spine) s.right else s.left
        val lift = with(density) { 14.dp.toPx() } * p1 * (1f - pf)
        val dx = mix(startX - fl, 0f, pf)
        val dy = mix(s.top - ft, 0f, pf) - lift
        val camera = 14f * density.density
        val layer = BinderOpen.pageLayer
        val picture = BinderOpen.closingPicture
        val measurer = rememberTextMeasurer()
        val lidAlpha = if (wide) 1f else 1f - seg(po, 0.72f, 1f)
        val wDp = with(density) { w.toDp() }
        val hDp = with(density) { h.toDp() }

        // Draws the page screen's binder area, moved so that [areaLeft] (window x) is at 0.
        fun DrawScope.page(areaLeft: Float) {
            clipRect(0f, 0f, size.width, size.height) {
                translate(left = rect.left - areaLeft, top = 0f) {
                    if (picture != null) drawImage(picture)
                    else if (layer != null) drawLayer(layer)
                }
            }
        }

        // The spine, turning away as the cover turns to face you (Spine side only).
        if (spine && turn < 1f) {
            val sw = with(density) { s.width.toDp() }
            val sh = with(density) { s.height.toDp() }
            Box(
                Modifier
                    .offset { IntOffset((fl - s.width).roundToInt(), ft.roundToInt()) }
                    .size(sw, sh)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(1f, 0f)
                        translationX = dx
                        translationY = dy
                        scaleX = sx / sx0
                        scaleY = sy / sy0
                        rotationY = -90f * turn
                        cameraDistance = camera
                    },
            ) {
                SpineArt(
                    name = BinderOpen.spineName,
                    tag = BinderOpen.spineTag,
                    color = cover.color,
                    width = sw,
                    height = sh,
                    picture = BinderOpen.spinePicture,
                    fill = BinderOpen.spineFill,
                    texture = cover.texture,
                )
            }
        }

        // The binder: the page, with the cover on top swinging open.
        val raise = sin(pf * PI.toFloat())
        Box(
            Modifier
                .offset { IntOffset(fl.roundToInt(), ft.roundToInt()) }
                .size(wDp, hDp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = dx
                    translationY = dy
                    scaleX = sx
                    scaleY = sy
                    rotationY = 90f * (1f - turn)
                    cameraDistance = camera
                }
                .shadow((4f + 18f * raise).dp, RoundedCornerShape(14.dp), clip = false, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
                .drawBehind { page(front.left) },
        ) {
            if (po < 0.5f) {
                // The front of the cover.
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0.5f)
                        rotationY = -180f * po
                        cameraDistance = camera
                        alpha = lidAlpha
                    }.drawBehind {
                        drawCover(size, cover, hingeOnLeft = true, measurer = measurer)
                        drawRect(Color.Black, alpha = 0.35f * sin(po * PI.toFloat()))
                    },
                )
            } else if (lidAlpha > 0f) {
                // The inside of the cover: the left-hand page unfolded, the cover's lining folded.
                Box(
                    Modifier
                        .offset { IntOffset(-w.roundToInt(), 0) }
                        .size(wDp, hDp)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(1f, 0.5f)
                            rotationY = 180f - 180f * po
                            cameraDistance = camera
                            alpha = lidAlpha
                        }
                        .drawBehind {
                            if (wide) page(rect.left)
                            else {
                                drawRoundRect(cover.color, cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
                                drawRect(Color.Black, alpha = 0.12f)
                            }
                            drawRect(Color.Black, alpha = 0.35f * sin(po * PI.toFloat()))
                        },
                )
            }
        }
    }
}
