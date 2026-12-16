package com.hybrid87sg.bindertracker.ui.screens

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.BundledArt
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.CardWhere
import com.hybrid87sg.bindertracker.data.OfflineArt
import com.hybrid87sg.bindertracker.data.OwnPhotos
import com.hybrid87sg.bindertracker.data.Pocket
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.SmallIcon
import com.hybrid87sg.bindertracker.ui.components.TonalButton
import com.hybrid87sg.bindertracker.ui.components.formatDate
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Share a card as a picture: the card screen's Share button makes one image
 * (1080 × 1350) of the card, its name and the day it went into your binder,
 * and hands it to Android's share menu or saves it in the Gallery.
 * No link and nothing online, so people without the app just see a photo.
 * Three looks (Ril picked all three from the mockup, 2026-12-16).
 */

/** The three looks of the picture. */
enum class ShareLook(val label: String) {
    Showcase("Showcase"),
    Pocket("In the pocket"),
    Label("Collector label"),
}

/** What the picture shows. Value is off at first: not everyone wants to show prices. */
data class ShareBits(
    val date: Boolean = true,
    val binder: Boolean = true,
    val set: Boolean = true,
    val value: Boolean = false,
)

/** Everything written on the picture. */
data class ShareInfo(
    val name: String,
    val setName: String?,
    val number: String,
    val rarity: String?,
    // "S$9.40", or null when there's no price.
    val value: String?,
    // When it went in (null or 0 = before the app kept dates).
    val addedAt: Long?,
    val binderName: String,
    val pageNumber: Int,
    // 1 = first pocket.
    val pocket: Int,
    val binderColour: Int,
)

fun shareInfo(card: Card, where: CardWhere, rarity: String?, value: String?): ShareInfo = ShareInfo(
    name = card.name,
    setName = card.setName,
    number = card.number,
    rarity = rarity?.takeUnless { it.isBlank() || it.equals("None", ignoreCase = true) },
    value = value,
    addedAt = where.spot.addedAt?.takeIf { it != Pocket.ADDED_BEFORE_DATES },
    binderName = where.spot.binderName,
    pageNumber = where.pageNumber,
    pocket = where.spot.position + 1,
    binderColour = runCatching { android.graphics.Color.parseColor(where.spot.colorHex) }.getOrDefault(0xFF8C2F2F.toInt()),
)

/** The look and switches you used last time, kept on this phone. */
private object SharePrefs {
    private fun prefs(c: Context) = c.getSharedPreferences("share_card", Context.MODE_PRIVATE)
    fun look(c: Context) = runCatching { ShareLook.valueOf(prefs(c).getString("look", null)!!) }.getOrDefault(ShareLook.Showcase)
    fun bits(c: Context) = prefs(c).let {
        ShareBits(it.getBoolean("date", true), it.getBoolean("binder", true), it.getBoolean("set", true), it.getBoolean("value", false))
    }
    fun save(c: Context, look: ShareLook, bits: ShareBits) = prefs(c).edit()
        .putString("look", look.name).putBoolean("date", bits.date).putBoolean("binder", bits.binder)
        .putBoolean("set", bits.set).putBoolean("value", bits.value).apply()
}

/** The round Share button next to Back on the card screen. */
@Composable
fun ShareCardButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(44.dp)
            .shadow(3.dp, CircleShape, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
            .clip(CircleShape).background(AppColors.Group)
            .clickable(onClickLabel = "Share this card as a picture", onClick = onClick)
            .semantics { contentDescription = "Share as picture" },
        contentAlignment = Alignment.Center,
    ) {
        SmallIcon(R.drawable.ic_share, AppColors.Ink, size = 22.dp)
    }
}

/** The "Share as picture" sheet: preview, the three looks, the switches, Save and Share. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareCardSheet(card: Card, info: ShareInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var look by remember { mutableStateOf(SharePrefs.look(context)) }
    var bits by remember { mutableStateOf(SharePrefs.bits(context)) }
    // The card's picture, loaded once (null while loading; Missing = none found).
    var art by remember { mutableStateOf<Bitmap?>(null) }
    var artDone by remember { mutableStateOf(false) }
    LaunchedEffect(card.id) {
        art = loadShareArt(context, card)
        artDone = true
    }
    // The picture itself, drawn again whenever the look or a switch changes.
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(look, bits, artDone) {
        if (!artDone) return@LaunchedEffect
        SharePrefs.save(context, look, bits)
        picture = withContext(Dispatchers.Default) { drawSharePicture(context, info, look, bits, art) }
    }
    var busy by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = AppColors.Surface) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Share as picture", style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.widthIn(max = 300.dp).fillMaxWidth(0.78f).aspectRatio(4f / 5f)
                        .clip(RoundedCornerShape(14.dp)).background(AppColors.Surface2),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = picture
                    if (p == null) {
                        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
                    } else {
                        Image(p.asImageBitmap(), contentDescription = "Preview of the picture to share", modifier = Modifier.fillMaxWidth().aspectRatio(4f / 5f))
                    }
                }
            }
            // The three looks, as one row of pills.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(AppColors.Surface2).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ShareLook.entries.forEach { l ->
                    val on = l == look
                    Box(
                        Modifier.weight(1f).heightIn(min = 40.dp).clip(RoundedCornerShape(50))
                            .background(if (on) AppColors.Tonal else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable(onClickLabel = "Use the ${l.label} look") { look = l },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            l.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (on) AppColors.OnTonal else AppColors.Muted,
                            maxLines = 1,
                        )
                    }
                }
            }
            // What the picture shows.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ShareChip("Date added", bits.date) { bits = bits.copy(date = !bits.date) }
                ShareChip("Binder & page", bits.binder) { bits = bits.copy(binder = !bits.binder) }
                ShareChip("Set & number", bits.set) { bits = bits.copy(set = !bits.set) }
                if (info.value != null) ShareChip("Value", bits.value) { bits = bits.copy(value = !bits.value) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // Saving straight into the Gallery needs Android 10 or newer (no permission asked).
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    TonalButton(
                        text = "Save to Gallery",
                        enabled = picture != null && !busy,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val p = picture ?: return@TonalButton
                            busy = true
                            scope.launch {
                                val ok = withContext(Dispatchers.IO) { saveToGallery(context, p, fileName(info)) }
                                busy = false
                                Toast.makeText(context, if (ok) "Saved to your Gallery (Pictures/PokeBinder)" else "Couldn't save the picture", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                PrimaryButton(
                    text = "Share picture",
                    enabled = picture != null && !busy,
                    icon = R.drawable.ic_share,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val p = picture ?: return@PrimaryButton
                        busy = true
                        scope.launch {
                            val file = withContext(Dispatchers.IO) { runCatching { writeShareFile(context, p, fileName(info)) }.getOrNull() }
                            busy = false
                            if (file == null) {
                                Toast.makeText(context, "Couldn't make the picture", Toast.LENGTH_SHORT).show()
                            } else {
                                sharePicture(context, file)
                            }
                        }
                    },
                )
            }
            Text(
                "Sent as a picture, not a link, so anyone can see it without the app.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.Muted,
            )
        }
    }
}

@Composable
private fun ShareChip(label: String, on: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = on,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (on) {
            { SmallIcon(R.drawable.ic_check, AppColors.OnTonal, size = 16.dp) }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = AppColors.Tonal,
            selectedLabelColor = AppColors.OnTonal,
            labelColor = AppColors.Ink,
        ),
    )
}

/** "Mew-ex-PokeBinder.png" (letters and numbers only, so every app accepts it). */
private fun fileName(info: ShareInfo): String =
    info.name.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "Card" } + "-PokeBinder.png"

// ---- Getting the card's picture ----

/**
 * The card's sharp picture, from the same places as the card screen: TCGdex,
 * the picture inside the app, the backup site, the copy saved on the phone,
 * then your own or a friend's photo. Null if none can be found.
 */
private suspend fun loadShareArt(context: Context, card: Card): Bitmap? = withContext(Dispatchers.IO) {
    val loader = SingletonImageLoader.get(context)
    val files = listOfNotNull(OwnPhotos.find(context, card.id), OwnPhotos.findShared(context, card.id))
    // A photo you chose for this card ("Use my picture") is what you see, so it goes first.
    files.firstOrNull { it.exists() }?.let { f -> decode(f)?.let { return@withContext it } }
    val sources: List<Any> = listOfNotNull(card.largeImageUrl, BundledArt.find(context, card.id), card.largeBackupUrl, OfflineArt.find(context, card.id))
    for (source in sources) {
        val request = ImageRequest.Builder(context).data(source).size(ART_PX, ART_PX * 88 / 63).allowHardware(false).build()
        val result = runCatching { loader.execute(request) }.getOrNull()
        if (result is SuccessResult) runCatching { result.image.toBitmap() }.getOrNull()?.let { return@withContext it }
    }
    null
}

private const val ART_PX = 720

private fun decode(file: File): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= ART_PX) sample *= 2
    BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()

// ---- Drawing the picture (1080 × 1350, like the mockup) ----

private const val W = 1080
private const val H = 1350
// One step = 1% of the width, the same units as the mockup.
private const val U = W / 100f

private class Fonts(context: Context) {
    val bold: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.figtree_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    val semi: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.figtree_semibold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    val regular: Typeface = runCatching { ResourcesCompat.getFont(context, R.font.figtree_regular) }.getOrNull() ?: Typeface.DEFAULT
}

fun drawSharePicture(context: Context, info: ShareInfo, look: ShareLook, bits: ShareBits, art: Bitmap?): Bitmap {
    val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val f = Fonts(context)
    when (look) {
        ShareLook.Showcase -> drawShowcase(c, f, info, bits, art)
        ShareLook.Pocket -> drawPocket(c, f, info, bits, art)
        ShareLook.Label -> drawLabel(c, f, info, bits, art)
    }
    return bmp
}

private const val DARK_INK = 0xFF2A1712.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()

/** White writing on dark binder colours, dark writing on light ones (like a white binder). */
private fun inkOn(colour: Int): Int = if (ColorUtils.calculateLuminance(colour) > 0.55) DARK_INK else WHITE

private fun lighter(colour: Int, amount: Float) = ColorUtils.blendARGB(colour, WHITE, amount)

private fun textPaint(typeface: Typeface, size: Float, colour: Int, align: Paint.Align = Paint.Align.LEFT) =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textSize = size; color = colour; textAlign = align }

/** Writes one line, shrinking it a little (down to 75%) and then cutting it with … to fit [maxWidth]. */
private fun Canvas.line(text: String, x: Float, y: Float, paint: TextPaint, maxWidth: Float) {
    val start = paint.textSize
    while (paint.measureText(text) > maxWidth && paint.textSize > start * 0.75f) paint.textSize -= 2f
    val fitted = TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
    drawText(fitted, x, y, paint)
    paint.textSize = start
}

private fun dateText(info: ShareInfo, pattern: String = "d MMM yyyy"): String? = info.addedAt?.let {
    if (pattern == "d MMM yyyy") formatDate(it)
    else DateTimeFormatter.ofPattern(pattern, Locale.UK).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
}

/** The card's picture with rounded corners and a soft shadow (or a blank card if there's none). */
private fun Canvas.card(art: Bitmap?, rect: RectF, radius: Float, shadow: Boolean = true, outline: Int? = null, outlineWidth: Float = 0f) {
    if (shadow) {
        val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); setShadowLayer(5 * U, 0f, 3 * U, 0xAA000000.toInt()) }
        drawRoundRect(rect, radius, radius, sp)
    }
    if (outline != null) {
        val o = RectF(rect).apply { inset(-outlineWidth, -outlineWidth) }
        drawRoundRect(o, radius + outlineWidth, radius + outlineWidth, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = outline })
    }
    save()
    clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
    if (art != null) {
        drawBitmap(art, null, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    } else {
        drawRect(rect, Paint().apply { color = 0xFFE4E0D4.toInt() })
        val inner = RectF(rect.left + rect.width() * 0.08f, rect.top + rect.width() * 0.08f, rect.right - rect.width() * 0.08f, rect.top + rect.width() * 0.68f)
        drawRoundRect(inner, 8f, 8f, Paint().apply { color = 0xFFD4CFC0.toInt() })
    }
    restore()
}

/** The little Poké Ball and "PokeBinder" in a corner. [right] and [baseline] place its right end. */
private fun Canvas.watermark(f: Fonts, ink: Int, right: Float, baseline: Float) {
    val p = textPaint(f.bold, 4.2f * U, ink, Paint.Align.RIGHT).apply { alpha = 220 }
    drawText("PokeBinder", right, baseline, p)
    val r = 2.3f * U
    val cx = right - p.measureText("PokeBinder") - 1.6f * U - r
    val cy = baseline - 1.5f * U
    val ball = RectF(cx - r, cy - r, cx + r, cy + r)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    fill.color = WHITE; drawOval(ball, fill)
    fill.color = 0xFFE8402C.toInt(); drawArc(ball, 180f, 180f, true, fill)
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.5f * U; color = 0xFF111111.toInt() }
    drawOval(ball, stroke)
    drawLine(cx - r, cy, cx + r, cy, stroke)
    fill.color = WHITE; drawCircle(cx, cy, 0.8f * U, fill); drawCircle(cx, cy, 0.8f * U, stroke)
}

private fun tagLabel(f: Fonts, s: Float) = textPaint(f.bold, 2.6f * U * s, 0xFF3A2306.toInt()).apply { alpha = 205; letterSpacing = 0.06f }
private fun tagPrice(f: Fonts, s: Float) = textPaint(f.bold, 7 * U * s, 0xFF3A2306.toInt())
private fun tagHeight(s: Float) = 12 * U * s
private fun tagWidth(f: Fonts, text: String, s: Float) =
    maxOf(tagPrice(f, s).measureText(text), tagLabel(f, s).measureText("VALUE")) + 6 * U * s

/** A gold "VALUE S$31.20" price tag with its top left corner at [left], [top]. */
private fun Canvas.valueTag(f: Fonts, text: String, left: Float, top: Float, scale: Float = 1f, rotate: Float = 0f, shadow: Boolean = true) {
    val w = tagWidth(f, text, scale)
    val h = tagHeight(scale)
    val box = RectF(left, top, left + w, top + h)
    save()
    rotate(rotate, box.centerX(), box.centerY())
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(box.left, box.top, box.right, box.bottom, 0xFFFFE58A.toInt(), 0xFFE9AD2C.toInt(), Shader.TileMode.CLAMP)
        if (shadow) setShadowLayer(3 * U * scale, 0f, 1.6f * U * scale, 0x8C000000.toInt())
    }
    drawRoundRect(box, 2.4f * U * scale, 2.4f * U * scale, fill)
    val label = tagLabel(f, scale).apply { textAlign = Paint.Align.CENTER }
    drawText("VALUE", box.centerX(), box.top + 4.2f * U * scale, label)
    val price = tagPrice(f, scale).apply { textAlign = Paint.Align.CENTER }
    drawText(text, box.centerX(), box.bottom - 2.2f * U * scale, price)
    restore()
}

/** Showcase: the card big on the binder's colour, the name under it and a "date added" pill. */
private fun drawShowcase(c: Canvas, f: Fonts, info: ShareInfo, bits: ShareBits, art: Bitmap?) {
    val base = info.binderColour
    val ink = inkOn(base)
    val bg = Paint().apply {
        shader = RadialGradient(W / 2f, H * 0.3f, W * 1.2f, intArrayOf(lighter(base, 0.45f), base, base), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
    }
    c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), bg)
    c.watermark(f, ink, W - 4 * U, 7 * U)
    // With the value tag the card is a little smaller, so the tag fits under the text
    // and never covers the card (Ril).
    val value = if (bits.value) info.value else null
    val cw = if (value != null) 45 * U else 54 * U
    val ch = cw * 88 / 63
    val top = 11 * U
    val rect = RectF((W - cw) / 2, top, (W + cw) / 2, top + ch)
    c.save()
    c.rotate(-3f, rect.centerX(), rect.centerY())
    c.card(art, rect, 2.6f * U)
    c.restore()
    var y = rect.bottom + 6 * U + 8 * U * 0.8f
    c.line(info.name, W / 2f, y, textPaint(f.bold, 8 * U, ink, Paint.Align.CENTER), W - 12 * U)
    // The bottom of the writing so far, for the value tag underneath.
    var below = y + 2 * U
    val sub = listOfNotNull(
        if (bits.set) listOfNotNull(info.setName, info.number.let { "#$it" }).joinToString(" · ") else null,
    ).joinToString(" · ")
    if (sub.isNotEmpty()) {
        y += 5.4f * U
        c.line(sub, W / 2f, y, textPaint(f.regular, 3.8f * U, ink, Paint.Align.CENTER).apply { alpha = 220 }, W - 12 * U)
        below = y + 1.2f * U
    }
    val pill = listOfNotNull(
        if (bits.date) dateText(info)?.let { "Added $it" } ?: "In my binder" else null,
        if (bits.binder) info.binderName else null,
    ).joinToString(" · ")
    if (pill.isNotEmpty()) {
        val p = textPaint(f.semi, 3.8f * U, ink, Paint.Align.CENTER)
        val tw = minOf(p.measureText(pill), W - 20 * U)
        val ph = 3.8f * U + 3.6f * U
        val pt = y + 3.4f * U
        val box = RectF(W / 2f - tw / 2 - 4 * U, pt, W / 2f + tw / 2 + 4 * U, pt + ph)
        c.drawRoundRect(box, ph / 2, ph / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (ink == WHITE) 0x47000000 else 0x33FFFFFF })
        c.line(pill, W / 2f, box.centerY() + 1.35f * U, p, tw)
        below = box.bottom
    }
    // The value on its own gold price tag under the name and date, tilted a little like a sticker.
    value?.let { c.valueTag(f, it, W / 2f - tagWidth(f, it, 1f) / 2, below + 3 * U, rotate = -3f) }
}

/** In the pocket: the card lifted out of its pocket on a binder page, with a calendar-style "Added" stamp. */
private fun drawPocket(c: Canvas, f: Fonts, info: ShareInfo, bits: ShareBits, art: Bitmap?) {
    val base = info.binderColour
    val ink = inkOn(base)
    c.drawColor(base)
    c.watermark(f, ink, W - 4 * U, 5.6f * U)
    // The page: 3 pockets across, 2 rows.
    val left = 6 * U
    val top = 7.5f * U
    val pad = 3 * U
    val gap = 2.4f * U
    val cellW = (W - 2 * left - 2 * pad - 2 * gap) / 3
    val cellH = cellW * 88 / 63
    val page = RectF(left, top, W - left, top + 2 * pad + 2 * cellH + gap)
    c.drawRoundRect(page, 3 * U, 3 * U, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF121212.toInt() })
    val pocketFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x10FFFFFF }
    val pocketLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF; style = Paint.Style.STROKE; strokeWidth = 0.4f * U }
    var mine = RectF()
    for (i in 0 until 6) {
        val x = page.left + pad + (i % 3) * (cellW + gap)
        val y = page.top + pad + (i / 3) * (cellH + gap)
        val r = RectF(x, y, x + cellW, y + cellH)
        if (i == 1) mine = r else {
            c.drawRoundRect(r, 1.4f * U, 1.4f * U, pocketFill)
            c.drawRoundRect(r, 1.4f * U, 1.4f * U, pocketLine)
        }
    }
    // Your card, a bit bigger, lifted out of the top middle pocket.
    val s = 1.32f
    val cw = mine.width() * s
    val ch = mine.height() * s
    val cx = mine.centerX()
    val cy = mine.centerY() + mine.height() * 0.04f
    c.card(art, RectF(cx - cw / 2, cy - ch / 2, cx + cw / 2, cy + ch / 2), 2 * U, outline = 0xBFFFFFFF.toInt(), outlineWidth = 0.7f * U)
    // Under the page: the name and details on the left, the date stamp on the right.
    val rowTop = page.bottom + 4 * U
    val date = if (bits.date) info.addedAt else null
    val stampW = 17 * U
    val textW = W - 2 * left - if (date != null) stampW + 3 * U else 0f
    var y = rowTop + 6.6f * U * 0.85f
    c.line(info.name, left, y, textPaint(f.bold, 6.6f * U, ink), textW)
    val small = textPaint(f.regular, 3.4f * U, ink).apply { alpha = 220 }
    val lines = listOfNotNull(
        listOfNotNull(
            if (bits.set) listOfNotNull(info.setName, "#${info.number}").joinToString(" · ") else null,
        ).joinToString(" · ").ifEmpty { null },
        if (bits.binder) "${info.binderName} · page ${info.pageNumber}, pocket ${info.pocket}" else null,
        if (bits.date && date == null) "In my binder" else null,
    )
    lines.forEach { y += 4.6f * U; c.line(it, left, y, small, textW) }
    if (date != null) {
        val box = RectF(W - left - stampW, rowTop, W - left, rowTop + 14.5f * U)
        c.drawRoundRect(box, 2 * U, 2 * U, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WHITE })
        val mid = box.centerX()
        c.drawText("ADDED", mid, box.top + 4 * U, textPaint(f.bold, 2.8f * U, DARK_INK, Paint.Align.CENTER))
        c.drawText(dateText(info, "d") ?: "", mid, box.top + 10 * U, textPaint(f.bold, 6.4f * U, DARK_INK, Paint.Align.CENTER))
        c.drawText((dateText(info, "MMM yyyy") ?: "").uppercase(Locale.UK), mid, box.top + 13.3f * U, textPaint(f.bold, 2.8f * U, DARK_INK, Paint.Align.CENTER))
    }
    // The same gold price tag, at the bottom of the page under the card (never on top of it).
    if (bits.value) info.value?.let {
        c.valueTag(f, it, mine.centerX() - tagWidth(f, it, 1f) / 2, page.bottom - pad - tagHeight(1f) - 1 * U, rotate = -3f)
    }
}

/** Collector label: the card in a clear case like a graded card, with a label in the binder's colour on top. */
private fun drawLabel(c: Canvas, f: Fonts, info: ShareInfo, bits: ShareBits, art: Bitmap?) {
    c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), Paint().apply {
        shader = LinearGradient(0f, 0f, W * 0.34f, H.toFloat(), 0xFFECE7E3.toInt(), 0xFFCFC7C1.toInt(), Shader.TileMode.CLAMP)
    })
    val base = info.binderColour
    val ink = inkOn(base)
    val slabL = 19 * U
    val slabR = W - 19 * U
    val inset = 2.6f * U
    // The label's lines: left column and right column.
    val leftLines = buildList {
        if (bits.set) { info.setName?.let { add(it) }; info.rarity?.let { add(it) } }
        if (bits.binder) add("${info.binderName} · p${info.pageNumber}")
    }
    val rightLines = buildList {
        if (bits.date) { val d = dateText(info); if (d != null) { add("Added"); add(d) } else add("In my binder") }
    }
    // The value as a small gold block under the right column, where a graded card shows its grade.
    val value = if (bits.value) info.value else null
    val tagScale = 0.7f
    val lineH = 3.8f * U
    val labelPadV = 2.4f * U
    val titleH = 5.6f * U
    val labelH = labelPadV * 2 + maxOf(titleH + leftLines.size * lineH, (if (bits.set) titleH else 0f) + rightLines.size * lineH +
        (value?.let { 1.4f * U + tagHeight(tagScale) } ?: 0f))
    val labelTop = 5 * U + inset
    val label = RectF(slabL + inset, labelTop, slabR - inset, labelTop + labelH)
    val winTop = label.bottom + inset
    val artW = label.width() - 6 * U
    val win = RectF(label.left, winTop, label.right, winTop + artW * 88 / 63 + 6 * U)
    val slab = RectF(slabL, 5 * U, slabR, win.bottom + inset)
    // The case: white plastic with a soft shadow and a thin edge.
    c.drawRoundRect(slab, 3 * U, 3 * U, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF7F7F7.toInt(); setShadowLayer(5 * U, 0f, 3 * U, 0x80000000.toInt())
    })
    c.drawRoundRect(slab, 3 * U, 3 * U, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD8D8D8.toInt(); style = Paint.Style.STROKE; strokeWidth = 0.5f * U })
    c.drawRoundRect(label, 1.8f * U, 1.8f * U, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = base })
    val l = label.left + 3 * U
    val r = label.right - 3 * U
    val rightW = 20 * U
    var y = label.top + labelPadV + 4.6f * U * 0.85f
    c.line(info.name, l, y, textPaint(f.bold, 4.6f * U, ink), r - l - rightW - 2 * U)
    y += 1.2f * U
    val small = textPaint(f.regular, 2.9f * U, ink)
    leftLines.forEach { y += lineH; c.line(it, l, y, small, r - l - rightW - 2 * U) }
    var ry = label.top + labelPadV + 4.6f * U * 0.85f
    if (bits.set) {
        c.line("#${info.number.substringBefore('/')}", r, ry, textPaint(f.bold, 4.6f * U, ink, Paint.Align.RIGHT), rightW)
        ry += 1.2f * U
    } else {
        ry -= 4.6f * U * 0.85f - 2.9f * U
    }
    val smallR = textPaint(f.regular, 2.9f * U, ink, Paint.Align.RIGHT)
    rightLines.forEach { ry += lineH; c.line(it, r, ry, smallR, rightW) }
    value?.let {
        val w = tagWidth(f, it, tagScale)
        c.valueTag(f, it, r - w, ry + 1.4f * U + (if (rightLines.isEmpty()) 0f else 1f * U), scale = tagScale, shadow = false)
    }
    // The window with the card in it.
    c.drawRoundRect(win, 1.6f * U, 1.6f * U, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE9E9E9.toInt() })
    val art0 = RectF(win.left + 3 * U, win.top + 3 * U, win.right - 3 * U, win.bottom - 3 * U)
    c.card(art, art0, 2 * U, shadow = false)
    c.watermark(f, 0xFF3A2620.toInt(), W - 4 * U, H - 3.4f * U)
}

// ---- Saving and sharing ----

/** Writes the picture into the app's own "shared" folder (see file_paths.xml) so other apps can read it. */
private fun writeShareFile(context: Context, picture: Bitmap, name: String): File {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    // Only the newest picture is kept.
    dir.listFiles()?.forEach { it.delete() }
    val file = File(dir, name)
    file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    return file
}

/** Opens Android's share menu with just the picture attached (no link, no text). */
private fun sharePicture(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        // Lets the share menu show the picture at the top.
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(Intent.createChooser(send, null)) }
        .onFailure { Toast.makeText(context, "No app on this phone can share pictures", Toast.LENGTH_SHORT).show() }
}

/** Puts the picture in the Gallery under Pictures/PokeBinder (Android 10 and newer). */
private fun saveToGallery(context: Context, picture: Bitmap, name: String): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    return runCatching {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PokeBinder")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: return false
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        true
    }.getOrDefault(false)
}
