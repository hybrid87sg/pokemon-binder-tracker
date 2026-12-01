package com.hybrid87sg.bindertracker.ui.components

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The maths for a binder sheet turning by bending at the gaps between its
 * pocket columns, like a real page. Kept apart from the drawing so it can be
 * tested on a computer.
 *
 * Picture the sheet lying flat, hinged at the rings on its left edge (x = 0).
 * It is cut into flat panels, one per pocket column, joined at the middle of
 * the gaps between the columns. As the page turns, every panel tips over
 * towards the rings, the outer one first, so the sheet curves over like paper.
 * An angle of 0 is lying flat; pi is lying face down past the rings.
 */
object PageBend {
    /**
     * Where the panels meet, measured from the rings: 0, the middle of each gap
     * between pocket columns, and [width]. Matches BinderSheet's layout:
     * [holeSide] of room for the ring holes, [edge] on the far side, [gap] between pockets.
     */
    fun hinges(width: Float, columns: Int, holeSide: Float, edge: Float, gap: Float): List<Float> {
        val cols = columns.coerceAtLeast(1)
        val cell = (width - holeSide - edge - gap * (cols - 1)) / cols
        val inner = (1 until cols).map { c -> holeSide + c * cell + (c - 1) * gap + gap / 2f }
            .filter { it > 0f && it < width }
        return listOf(0f) + inner + listOf(width)
    }

    /**
     * How far each of [panels] panels has turned (0 to pi) at [progress] 0 to 1.
     * Panel 0 is at the rings. Each panel starts a little after the one outside
     * it ([lag] of the turn), so the outer edge leads and the sheet bends.
     */
    fun angles(progress: Float, panels: Int, lag: Float = 0.22f): List<Float> {
        val n = panels.coerceAtLeast(1)
        val stretch = 1f + lag * (n - 1)
        return List(n) { k ->
            val t = (progress * stretch - lag * (n - 1 - k)).coerceIn(0f, 1f)
            PI.toFloat() * (t * t * (3f - 2f * t))
        }
    }

    /**
     * Where each panel edge in [hinges] ends up: x across the screen (from the
     * sheet's ring edge) and z lifted towards you. The sheet swings round a
     * point [tab] beyond its ring edge (half the spine gap in an open binder,
     * so a turned sheet lands exactly on the other page; 0 for a folded binder).
     */
    fun corners(hinges: List<Float>, angles: List<Float>, tab: Float = 0f): List<Pair<Float, Float>> {
        val a0 = angles.firstOrNull() ?: 0f
        var x = -tab + tab * cos(a0)
        var z = tab * sin(a0)
        val out = mutableListOf(x to z)
        for (k in 0 until hinges.size - 1) {
            val len = hinges[k + 1] - hinges[k]
            val a = angles.getOrElse(k) { 0f }
            x += len * cos(a)
            z += len * sin(a)
            out += x to z
        }
        return out
    }
}

/** Remembers whether a page is being turned, and which way. */
class PageTurnState {
    /** 1 = turning to the next page, -1 = back to the previous one, 0 = still. */
    var direction by mutableIntStateOf(0)
        internal set
    internal var progress by mutableFloatStateOf(0f)
    internal var picture by mutableStateOf<ImageBitmap?>(null)
    internal var request by mutableIntStateOf(0)
    internal var requestCount by mutableIntStateOf(0)
    internal var generation = 0

    /** Turn the page with an animation, as if flicked (used by the arrow buttons). */
    fun turn(direction: Int) {
        if (this.direction != 0) return
        request = direction
        requestCount++
    }
}

@Composable
fun rememberPageTurnState(): PageTurnState = remember { PageTurnState() }

/**
 * Shows one binder sheet, and turns it like a real binder page when dragged
 * sideways (or when [state].turn is called).
 *
 * [sheet] draws a page: 0 = this page, 1 = the next one, -1 = the previous one.
 * When a turn finishes, [onTurned] is called with 1 or -1, and the caller then
 * shows that page as page 0.
 */
@Composable
fun PageTurnStage(
    state: PageTurnState,
    canPrev: Boolean,
    canNext: Boolean,
    onTurned: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // The colour of the sheet's back while it turns (the binder page's own colour).
    sheetColor: Color = AppColors.Surface,
    // The binder's pocket layout, so the back of a turning sheet shows the same
    // grid as its front (0 rows = as many as fit).
    columns: Int = 3,
    rows: Int = 0,
    // A name for each sheet (e.g. its page ID), so a sheet is never rebuilt
    // just because it moved from "next page" to "this page".
    keyOf: (which: Int) -> Any = { it },
    sheet: @Composable (which: Int) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    // The back of the turning sheet shows the card back picked in Me > Card back
    // in every pocket. It's painted once into a picture and reused while turning.
    val backSetting = LocalCardBack.current
    val binderColor = (LocalBinderColor.current ?: AppColors.Accent).toArgb()
    val blue = CardBackArt.Blue(
        AppColors.CardBack.toArgb(), AppColors.CardBackDeep.toArgb(), AppColors.CardBackFrame.toArgb(),
        AppColors.CardBackSwirl.toArgb(), AppColors.CardBackSpark.toArgb(),
    )
    val backCache = remember { SheetBackCache() }
    val turned by rememberUpdatedState(onTurned)
    val okPrev by rememberUpdatedState(canPrev)
    val okNext by rememberUpdatedState(canNext)

    fun allowed(d: Int) = (d > 0 && okNext) || (d < 0 && okPrev)

    // Start a turn: show the right pages, then take a picture of the sheet
    // that will curl (a picture bends smoothly; live buttons would not).
    suspend fun begin(d: Int) {
        val gen = ++state.generation
        state.picture = null
        state.progress = if (d > 0) 0f else 1f
        state.direction = d
        withFrameNanos { }
        withFrameNanos { }
        if (state.generation == gen && state.direction == d) {
            val shot = runCatching { layer.toImageBitmap() }.getOrNull()
            if (state.generation == gen && state.direction == d) state.picture = shot
        }
    }

    suspend fun finish(done: Boolean) {
        val d = state.direction
        if (d == 0) return
        val target = if (done == (d > 0)) 1f else 0f
        val distance = abs(target - state.progress)
        animate(
            initialValue = state.progress,
            targetValue = target,
            animationSpec = tween((950 * distance).toInt().coerceAtLeast(160), easing = FastOutSlowInEasing),
        ) { value, _ -> state.progress = value }
        if (done) turned(d)
        state.generation++
        state.direction = 0
        state.picture = null
        state.progress = 0f
    }

    // The arrow buttons.
    LaunchedEffect(state.requestCount) {
        val d = state.request
        if (d == 0 || state.direction != 0) return@LaunchedEffect
        if (!allowed(d)) return@LaunchedEffect
        begin(d)
        finish(true)
    }

    val tracker = remember { VelocityTracker() }
    Box(
        modifier.pointerInput(Unit) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f; tracker.resetTracking() },
                onDragEnd = {
                    if (state.direction != 0) {
                        val v = tracker.calculateVelocity().x
                        val forward = state.direction > 0
                        val done = if (forward) state.progress > 0.4f || v < -900f else state.progress < 0.6f || v > 900f
                        scope.launch { finish(done) }
                    }
                },
                onDragCancel = { if (state.direction != 0) scope.launch { finish(false) } },
                onHorizontalDrag = { change, dx ->
                    total += dx
                    tracker.addPosition(change.uptimeMillis, change.position)
                    if (state.direction == 0) {
                        val d = if (total < 0) 1 else -1
                        if (allowed(d)) {
                            // Set the direction straight away, so a quick flick can't be missed.
                            state.direction = d
                            state.progress = if (d > 0) 0f else 1f
                            scope.launch { begin(d) }
                        }
                    }
                    if (state.direction != 0) {
                        val k = (abs(total) / (size.width * 1.05f)).coerceIn(0f, 1f)
                        state.progress = if (state.direction > 0) {
                            if (total < 0) k else 0f
                        } else {
                            if (total > 0) 1f - k else 1f
                        }
                        change.consume()
                    }
                },
            )
        },
    ) {
        val d = state.direction
        // Underneath: the page that is revealed (or simply this page when still).
        // On top, hidden: the sheet that curls. It is drawn into a layer, and we
        // draw that ourselves, bent. Both go through one keyed loop, so when a
        // turn ends the page you turned to carries on as it is: no rebuild,
        // no cards popping in again, no pictures reloading.
        val sheets = when {
            d > 0 -> listOf(1 to false, 0 to true)
            d < 0 -> listOf(0 to false, -1 to true)
            else -> listOf(0 to false)
        }
        sheets.forEach { (which, curls) ->
            key(keyOf(which)) {
                Box(if (curls) Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() } } else Modifier) {
                    sheet(which)
                }
            }
        }

        if (d != 0) {
            val holeColor = AppColors.Paper
            Canvas(Modifier.matchParentSize()) {
                val picture = state.picture
                val back = if (picture == null) null else backCache.get(
                    size.width, size.height,
                    listOf(columns, rows, sheetColor, holeColor, backSetting, binderColor, blue.top, blue.frame),
                ) { canvas, w, h ->
                    drawSheetBack(canvas, w, h, sheetColor, holeColor, columns, rows, backSetting, binderColor, blue)
                }
                if (picture == null) {
                    // Picture not taken yet (a frame or two): show the sheet flat.
                    if (d > 0) drawLayer(layer)
                } else {
                    // The rings are drawn in the middle of the turn: over the panels still
                    // lying flat, but under the ones lifting up as it turns.
                    drawCurl(picture, back!!, state.progress, columns)
                }
                if (picture == null) drawRings()
            }
        } else {
            // The binder rings, on top of the still page.
            Canvas(Modifier.matchParentSize()) { drawRings() }
        }
    }
}

/** Where the three ring holes sit down the sheet, as fractions of its height. */
val RingSpots = listOf(0.17f, 0.5f, 0.83f)

/**
 * The strip of binder cover left of a folded page, drawn like the right half of the
 * open binder's spine. The rings come in from its edge.
 */
val FoldedSpine = 22.dp

/**
 * The rings of a folded binder: the right halves of the open binder's rings
 * (same size), coming in from the cover's left edge into the page's holes, as if
 * the left page is folded away behind.
 */
private fun DrawScope.drawRings() {
    val w = 46.dp.toPx()
    val h = 16.dp.toPx()
    // The hole is 12 in from the sheet's edge; the ring ends just past it.
    val right = 15.dp.toPx()
    val left = right - w
    clipRect(left = -FoldedSpine.toPx(), top = -h, right = right + 4.dp.toPx(), bottom = size.height + h) {
        RingSpots.forEach { f ->
            val top = size.height * f - h / 2
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.18f),
                topLeft = Offset(left, top + 2.dp.toPx()),
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2),
                style = Stroke(3.dp.toPx()),
            )
            drawRoundRect(
                color = Color(0xFF8D90A0),
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(h / 2),
                style = Stroke(3.dp.toPx()),
            )
            drawRoundRect(
                color = Color(0xFFD5D7E0),
                topLeft = Offset(left + 3.dp.toPx(), top + 1.dp.toPx()),
                size = Size(w - 6.dp.toPx(), h - 2.dp.toPx()),
                cornerRadius = CornerRadius(h / 2),
                style = Stroke(1.dp.toPx()),
            )
        }
    }
}

/** Draws the turning sheet bent at its column gaps, plus the shadow it casts on the page below. */
private fun DrawScope.drawCurl(
    picture: ImageBitmap,
    back: android.graphics.Bitmap,
    progress: Float,
    columns: Int,
) {
    val width = size.width
    val height = size.height
    val camera = width * 6f
    val cx = width / 2f
    val cy = height / 2f
    drawBentSheet(
        front = picture.asAndroidBitmap(),
        back = back,
        backColor = Color.Transparent,
        progress = progress,
        width = width,
        columns = columns,
        tab = 0f,
        mirrored = false,
        project = { x, y, z ->
            val scale = camera / (camera - z)
            Offset(cx + (x - cx) * scale, cy + (y - cy) * scale)
        },
        rings = { drawRings() },
    )
}

/**
 * Draws a sheet hinged on its left edge, turning by bending at the gaps between
 * its pocket columns (see [PageBend]). [project] turns a point on the sheet
 * (x from its ring edge, y down, z lifted) into a point on the screen. Panels
 * still lying flat are drawn first, then [rings], then the lifted panels from
 * the lowest to the highest, so the rings never show through the turning page.
 * When [mirrored], the caller has flipped the canvas (a left sheet turning to
 * the right), and the pictures are read from the other side to stay the right
 * way round. With no [back] picture the back is filled with [backColor].
 */
internal fun DrawScope.drawBentSheet(
    front: android.graphics.Bitmap,
    back: android.graphics.Bitmap?,
    backColor: Color,
    progress: Float,
    width: Float,
    columns: Int,
    tab: Float,
    mirrored: Boolean,
    project: (Float, Float, Float) -> Offset,
    rings: DrawScope.() -> Unit,
) {
    val height = size.height
    val hinges = PageBend.hinges(width, columns, 26.dp.toPx(), 10.dp.toPx(), 8.dp.toPx())
    val panels = hinges.size - 1
    val angles = PageBend.angles(progress, panels)
    val corners = PageBend.corners(hinges, angles, tab)
    val lifted = (0 until panels).filter { angles[it] > 0.001f }

    // Soft shadow on the page underneath, just past the lifted part of the sheet.
    val strength = min(1f, min(progress * 6f, (1f - progress) * 6f)).coerceAtLeast(0f)
    if (strength > 0f && lifted.isNotEmpty()) {
        val edge = lifted.flatMap { listOf(corners[it].first, corners[it + 1].first) }.max()
        if (edge > 0f && edge < width) {
            val shadowWidth = 40.dp.toPx()
            val x0 = project(edge, 0f, 0f).x
            val x1 = project(min(width, edge + shadowWidth), 0f, 0f).x
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.35f * strength), Color.Transparent), startX = x0, endX = x1),
                topLeft = Offset(x0, 0f),
                size = Size(x1 - x0, height),
            )
        }
    }

    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val matrix = Matrix()
    fun panel(k: Int) = drawIntoCanvas { c ->
        val canvas = c.nativeCanvas
        val s0 = hinges[k]
        val s1 = hinges[k + 1]
        val (x0, z0) = corners[k]
        val (x1, z1) = corners[k + 1]
        val a0 = project(x0, 0f, z0)
        val a1 = project(x1, 0f, z1)
        val b1 = project(x1, height, z1)
        val b0 = project(x0, height, z0)
        val dst = floatArrayOf(a0.x, a0.y, a1.x, a1.y, b1.x, b1.y, b0.x, b0.y)
        val angle = angles[k]
        val onFront = angle < PI / 2
        // A sheet hinged on its left reads point s at x = s; one hinged on its
        // right reads it at x = width - s. The front is hinged on the left and
        // the back on the right (swapped when mirrored).
        val hingedLeft = onFront != mirrored
        val u0 = if (hingedLeft) s0 else width - s0
        val u1 = if (hingedLeft) s1 else width - s1
        matrix.setPolyToPoly(floatArrayOf(u0, 0f, u1, 0f, u1, height, u0, height), 0, dst, 0, 4)
        val clip = RectF(min(u0, u1) - 0.6f, 0f, maxOf(u0, u1) + 0.6f, height)
        canvas.save()
        canvas.concat(matrix)
        canvas.clipRect(clip)
        val bitmap = if (onFront) front else back
        if (bitmap != null) {
            canvas.drawBitmap(bitmap, 0f, 0f, paint)
        } else {
            fill.color = backColor.toArgb()
            canvas.drawRect(clip, fill)
        }
        // Darker where the panel is tilted away from the light.
        val shade = sin(angle) * if (onFront) 0.42f else 0.3f
        if (shade > 0.01f) {
            fill.color = Color.Black.copy(alpha = shade).toArgb()
            canvas.drawRect(clip, fill)
        }
        canvas.restore()
    }
    (0 until panels).filter { it !in lifted }.forEach { panel(it) }
    rings()
    lifted.sortedBy { corners[it].second + corners[it + 1].second }.forEach { panel(it) }
}

/**
 * Keeps the painted back of a sheet, so it is only painted again when something
 * it shows changes (size, layout, colours or the chosen card back).
 */
private class SheetBackCache {
    private var key: Any? = null
    private var bitmap: android.graphics.Bitmap? = null

    fun get(
        width: Float,
        height: Float,
        what: Any,
        paint: (android.graphics.Canvas, Float, Float) -> Unit,
    ): android.graphics.Bitmap {
        val w = ceil(width).toInt().coerceAtLeast(1)
        val h = ceil(height).toInt().coerceAtLeast(1)
        val wanted = listOf(w, h, what)
        bitmap?.let { if (key == wanted) return it }
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        paint(android.graphics.Canvas(bmp), width, height)
        bitmap = bmp
        key = wanted
        return bmp
    }
}

/**
 * The back of a sheet: the backs of the cards seen through the plastic, holes
 * on the right. Every pocket shows this phone's card back (Me > Card back).
 */
private fun DrawScope.drawSheetBack(
    canvas: android.graphics.Canvas,
    width: Float,
    height: Float,
    sheetColor: Color,
    hole: Color,
    columns: Int,
    rows: Int,
    back: CardBackSetting,
    binderColor: Int,
    blue: CardBackArt.Blue,
) {
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    fill.color = sheetColor.toArgb()
    canvas.drawRoundRect(RectF(0f, 0f, width, height), 14.dp.toPx(), 14.dp.toPx(), fill)
    // The same spacing as the front of the sheet (see BinderSheet), mirrored:
    // seen from behind, the ring holes are on the right.
    val pad = 10.dp.toPx()
    val holeSide = 26.dp.toPx()
    val gapX = 8.dp.toPx()
    val gapY = 10.dp.toPx()
    val cols = columns.coerceAtLeast(1)
    val cellW = (width - pad - holeSide - gapX * (cols - 1)) / cols
    val cellH = cellW * 88f / 63f
    val rowCount = if (rows > 0) rows else ((height - pad) / (cellH + gapY)).toInt().coerceAtLeast(1)
    // Each row's share of the height (a pocket plus its card name underneath).
    val rowH = (height - 2 * pad - gapY * (rowCount - 1)) / rowCount
    val pocketH = min(cellH, rowH)
    val corner = 6.dp.toPx()
    // A thin film of the sheet's colour over each card: the plastic of the pocket.
    val plastic = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = sheetColor.copy(alpha = 0.16f).toArgb() }
    for (r in 0 until rowCount) for (col in 0 until cols) {
        val left = pad + col * (cellW + gapX)
        val top = pad + r * (rowH + gapY)
        val pocket = RectF(left, top, left + cellW, top + pocketH)
        canvas.save()
        canvas.clipPath(android.graphics.Path().apply { addRoundRect(pocket, corner, corner, android.graphics.Path.Direction.CW) })
        canvas.translate(left, top)
        CardBackArt.draw(canvas, cellW, pocketH, back.style, binderColor, back.picture, back.choice.placement, blue)
        canvas.restore()
        canvas.drawRoundRect(pocket, corner, corner, plastic)
    }
    fill.color = hole.toArgb()
    RingSpots.forEach { f -> canvas.drawCircle(width - 12.dp.toPx(), height * f, 4.5.dp.toPx(), fill) }
}
