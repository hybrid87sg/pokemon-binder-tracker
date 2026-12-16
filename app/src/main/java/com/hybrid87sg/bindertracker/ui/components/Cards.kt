package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.mutableStateOf
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.hybrid87sg.bindertracker.data.BundledArt
import com.hybrid87sg.bindertracker.data.OfflineArt
import com.hybrid87sg.bindertracker.data.OwnPhotos
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

/** Pokémon cards are 63 × 88 mm, so every card picture uses this shape. */
const val CARD_ASPECT = 63f / 88f

/** Where the picture on show came from (see CardImage's onShowing). */
enum class PictureFrom { Website, Mine, Friend, Nothing }

/**
 * A card picture, with a plain placeholder while it loads. It tries, in order:
 * [url] (TCGdex), then [backupUrl] (another site, see CardPictures), then your
 * own picture of the card if you have one (a scan or "Use my picture", see
 * OwnPhotos), then a picture from someone you share a binder with. Brand-new
 * sets often have no picture anywhere yet, so your picture fills the gap.
 */
@Composable
fun CardImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 6.dp,
    backupUrl: String? = null,
    cardId: String? = null,
    // A card you don't have yet: the picture in grey and a little faded (Missing cards).
    grey: Boolean = false,
    // Shown instead of the blank card when no picture can be found anywhere.
    noPicture: (@Composable () -> Unit)? = null,
    // Told which picture is showing (or that none could be found).
    onShowing: ((PictureFrom) -> Unit)? = null,
) {
    val shape = RoundedCornerShape(corner)
    // When you put the card in, its colour washes back in.
    val greyness by animateFloatAsState(if (grey) 1f else 0f, tween(1100), label = "grey")
    val context = LocalContext.current
    val photoVersion by OwnPhotos.version.collectAsState()
    // Your own and friends' pictures can change while the app is open, so each
    // version gets its own cache key (the file name stays the same).
    val ownPhoto = remember(cardId, photoVersion) { OwnPhotos.find(context, cardId)?.let { photoRequest(context, it) } }
    val friendPhoto = remember(cardId, photoVersion) { OwnPhotos.findShared(context, cardId)?.let { photoRequest(context, it) } }
    // The picture saved on the phone for offline use (see OfflineArt), if there is one.
    val saved = remember(cardId) { OfflineArt.find(context, cardId) }
    // A picture that comes inside the app, for cards no website has a picture of (see BundledArt).
    val bundled = remember(cardId) { BundledArt.find(context, cardId) }
    // The big card view asks for the sharp picture; everywhere else uses the small one.
    val large = url?.endsWith("/high.webp") == true
    // Every place to get the picture from, best first. Move on when one fails.
    // Small pictures: the saved copy first, so no internet is needed at all.
    // Big pictures: the sharp one from the internet first, the saved copy when offline.
    // The picture inside the app goes before the backup site, which has none of those cards.
    val sources = remember(url, backupUrl, ownPhoto, friendPhoto, saved, bundled) {
        if (large) listOfNotNull(url, bundled, backupUrl, saved, ownPhoto, friendPhoto) else listOfNotNull(saved, url, bundled, backupUrl, ownPhoto, friendPhoto)
    }
    var tried by remember(sources) { mutableIntStateOf(0) }
    val shown = sources.getOrNull(tried)
    if (onShowing != null) {
        val from = when {
            shown == null -> PictureFrom.Nothing
            shown === ownPhoto -> PictureFrom.Mine
            shown === friendPhoto -> PictureFrom.Friend
            else -> PictureFrom.Website
        }
        LaunchedEffect(from) { onShowing(from) }
    }
    Box(modifier.aspectRatio(CARD_ASPECT).clip(shape).background(CardPlaceholder).border(1.dp, CardPlaceholderBorder, shape)) {
        if (shown != null) {
            // The blank card shows until the picture arrives. (AsyncImage, not
            // SubcomposeAsyncImage: the "sub" version is much slower in long
            // scrolling lists like Missing cards.)
            var loaded by remember(shown) { mutableStateOf(false) }
            if (!loaded) BlankCard()
            AsyncImage(
                model = shown,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onSuccess = { loaded = true },
                onError = { if (tried < sources.size) tried++ },
                colorFilter = greyFilter(greyness),
            )
        } else {
            if (noPicture != null) noPicture() else BlankCard()
        }
    }
}

/** A picture file on the phone, cached by its file name and when it last changed. */
private fun photoRequest(context: android.content.Context, file: java.io.File): ImageRequest =
    ImageRequest.Builder(context)
        .data(file)
        .memoryCacheKey("${file.path}@${file.lastModified()}")
        .diskCachePolicy(CachePolicy.DISABLED)
        .build()

/**
 * Grey and a little faded: the "Medium" fade Ril picked in the prototype
 * (no colour, 62% brightness, 80% opacity).
 */
private fun greyFilter(amount: Float): ColorFilter? {
    if (amount <= 0f) return null
    val k = 0.62f
    val r = 0.2126f * k
    val g = 0.7152f * k
    val b = 0.0722f * k
    // Blend between the normal picture (amount 0) and fully grey (amount 1).
    fun mix(normal: Float, grey: Float) = normal + (grey - normal) * amount
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                mix(1f, r), mix(0f, g), mix(0f, b), 0f, 0f,
                mix(0f, r), mix(1f, g), mix(0f, b), 0f, 0f,
                mix(0f, r), mix(0f, g), mix(1f, b), 0f, 0f,
                0f, 0f, 0f, mix(1f, 0.8f), 0f,
            ),
        ),
    )
}

@Composable
private fun BlankCard() {
    // Same simple "card" drawing as the prototype: a panel for the artwork.
    Box(Modifier.fillMaxSize().padding(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(3.dp)).background(CardArtPlaceholder))
    }
}

private val CardPlaceholder get() = androidx.compose.ui.graphics.Color(if (AppColors.isDark) 0xFF34332F else 0xFFE4E0D4)
private val CardPlaceholderBorder get() = androidx.compose.ui.graphics.Color(if (AppColors.isDark) 0xFF4A4843 else 0xFFCFCABD)
private val CardArtPlaceholder get() = androidx.compose.ui.graphics.Color(if (AppColors.isDark) 0xFF3E3C38 else 0xFFD4CFC0)

/** 0.26 + "USD" -> "US$0.26"; 0.14 + "EUR" -> "€0.14". */
fun formatMoney(amount: Double, currencyCode: String): String {
    val format = NumberFormat.getCurrencyInstance(Locale.UK)
    runCatching { format.currency = Currency.getInstance(currencyCode) }
    if (currencyCode == "USD") return "US$" + "%,.2f".format(Locale.UK, amount)
    if (currencyCode == "SGD") return "S$" + "%,.2f".format(Locale.UK, amount)
    return format.format(amount)
}

/** "2026-11-20T22:16:31.016Z" -> "20 Nov 2026". */
fun formatDate(iso: String?): String? = iso?.let {
    runCatching {
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK).withZone(ZoneId.systemDefault()).format(Instant.parse(it))
    }.getOrNull()
}

/** Milliseconds -> "21 Nov 2026". */
fun formatDate(millis: Long): String =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))
