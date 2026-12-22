package com.hybrid87sg.bindertracker.ui.screens

import android.graphics.Bitmap
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.hybrid87sg.bindertracker.data.Card
import com.hybrid87sg.bindertracker.data.ScanFiling
import com.hybrid87sg.bindertracker.scan.LiveCheck
import com.hybrid87sg.bindertracker.scan.LiveStep
import com.hybrid87sg.bindertracker.scan.PageReader
import com.hybrid87sg.bindertracker.scan.ReadCard
import com.hybrid87sg.bindertracker.ui.components.CardImage
import com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.TickSwitch
import com.hybrid87sg.bindertracker.ui.components.TonalButton
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val ScanDark = Color(0xFF121211)
private val ScanLight = Color(0xFFF6F4EF)
private val ScanGreen = Color(0xFF8CF0C8)

private const val IDLE = "Line any card up in the frame, then tap the ball"

/** What the Scan tab shows over the camera after a scan. */
private sealed interface ScanSheet {
    // Sure which card it is: choose the binder. [extraCopy] = you already have it and asked to add another.
    data class Choose(val options: ScanFiling.Options, val picture: Bitmap?, val extraCopy: Boolean = false) : ScanSheet
    // Not sure: best guesses, or search for it.
    data class Unsure(val name: String?, val guesses: List<Card>, val picture: Bitmap?) : ScanSheet
}

/**
 * The Scan tab: the camera is ready as soon as the tab opens. Show it any
 * card; when it knows which card it is, you choose the binder (the one that
 * collects the card's expansion is on top, marked Best fit) and the card
 * goes in that binder's right pocket. Quick mode skips the choice when a
 * binder collects the card's expansion.
 */
@Composable
fun ScanTabRoute(
    picturesListReady: Boolean,
    check: suspend (ReadCard) -> LiveCheck,
    artwork: suspend (ReadCard, Bitmap, List<Card>) -> Card?,
    options: suspend (Card) -> ScanFiling.Options,
    filed: List<ScanFiling.Filed>,
    quick: Boolean,
    onQuickChange: (Boolean) -> Unit,
    // A card chosen from the list (after an unsure scan), to file now; then [onPickedTaken].
    picked: Card?,
    onPickedTaken: () -> Unit,
    onFile: (ScanFiling.Target, Card, Bitmap?) -> ScanFiling.Filed?,
    onUndo: (ScanFiling.Filed) -> Unit,
    onShowWhere: (pageId: String, position: Int) -> Unit,
    onChooseFromList: (name: String?) -> Unit,
) {
    val camera = rememberCardCamera()
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf<ScanSheet?>(null) }
    var status by remember { mutableStateOf(IDLE) }
    var locked by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var toast by remember { mutableStateOf<ScanFiling.Filed?>(null) }
    // Photos in a row that couldn't be read; after SCAN_TRIES the help box opens (Ril, 2026-12-17).
    var misses by remember { mutableIntStateOf(0) }
    var trouble by remember { mutableStateOf(false) }

    val currentOptions by rememberUpdatedState(options)
    val currentQuick by rememberUpdatedState(quick)
    val currentOnFile by rememberUpdatedState(onFile)
    val currentCheck by rememberUpdatedState(check)
    val currentArtwork by rememberUpdatedState(artwork)

    fun finish(cardId: String?) {
        sheet = null
        locked = false
        status = IDLE
    }

    fun file(target: ScanFiling.Target, card: Card, picture: Bitmap?) {
        val done = currentOnFile(target, card, picture)
        finish(card.id)
        if (done != null) toast = done
    }

    fun decide(card: Card, picture: Bitmap?) {
        locked = true
        working = true
        status = "Caught ${card.name}!"
        scope.launch {
            val o = runCatching { currentOptions(card) }.getOrNull()
            working = false
            if (o == null) {
                finish(card.id)
                return@launch
            }
            val best = o.best
            if (currentQuick && best != null && o.alreadyIn.isEmpty()) file(best, card, picture) else sheet = ScanSheet.Choose(o, picture)
        }
    }

    // A card chosen from the list comes back here to be filed.
    LaunchedEffect(picked) {
        picked?.let {
            onPickedTaken()
            decide(it, null)
        }
    }

    LaunchedEffect(toast) {
        if (toast != null) {
            delay(4_000)
            toast = null
        }
    }

    // The ball (see CardCamera.snap): when it's tapped, one photo is taken and
    // read, so the card doesn't need holding still. Same as pocket scanning.
    LaunchedEffect(Unit) {
        // A card found by its number alone (name unreadable) must be found the same way on a second photo.
        var numberOnlyId: String? = null

        fun missed() {
            misses++
            locked = false
            status = "Couldn't read it. Line it up and tap again."
            if (misses >= SCAN_TRIES) trouble = true
        }

        while (true) {
            // Wait while the binder choice or the help box is open, or a card is being filed.
            snapshotFlow { sheet == null && !working && !trouble }.first { it }
            val shot = camera.snap()
            // A card was chosen from the list (or a sheet opened) while waiting: start again.
            if (sheet != null || working) continue
            val picture = shot.picture
            status = "Got it. Reading the card…"
            val read = shot.read ?: runCatching { PageReader.readCard(camera.textReader, picture) }.getOrNull()
            if (read == null || (read.name == null && read.number == null)) { missed(); continue }
            when (val result = runCatching { currentCheck(read) }.getOrDefault(LiveCheck.NoCard)) {
                is LiveCheck.NoCard -> missed()
                is LiveCheck.Sure -> {
                    if (result.step == LiveStep.Number && read.name == null && result.card.id != numberOnlyId) {
                        numberOnlyId = result.card.id
                        missed()
                        continue
                    }
                    misses = 0
                    numberOnlyId = null
                    decide(result.card, picture)
                }
                is LiveCheck.Unsure -> {
                    status = if (picturesListReady) "Comparing the artwork…" else "Getting the card pictures list (one time)…"
                    val card = if (result.name != null || result.shortlist.isNotEmpty()) {
                        runCatching { currentArtwork(read, picture, result.shortlist) }.getOrNull()
                    } else null
                    when {
                        card != null -> {
                            misses = 0
                            decide(card, picture)
                        }
                        result.name != null -> {
                            misses = 0
                            status = "Not sure which card"
                            locked = false
                            sheet = ScanSheet.Unsure(result.name, result.shortlist.take(6), picture)
                        }
                        else -> missed()
                    }
                }
            }
        }
    }

    ScanTabScreen(
        status = if (camera.hold > 0f && camera.snapped == null) "Hold still…" else status,
        locked = locked || camera.snapped != null || camera.cardInFrame,
        ready = camera.cardInFrame,
        hold = camera.hold,
        tip = camera.tip,
        filed = filed,
        quick = quick,
        onQuickChange = onQuickChange,
        toast = toast,
        onUndo = { f ->
            toast = null
            onUndo(f)
        },
        onTrayTap = { f -> onShowWhere(f.pageId, f.position) },
        onPreviewPositioned = { camera.previewBounds = it },
        onGuidePositioned = { camera.guideBounds = it },
        onSnap = { camera.snapNow.set(true) },
        overlay = { SnapOverlay(camera) },
        cameraPreview = { modifier ->
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        // Draws like a normal view, so it slides smoothly with the tab.
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        controller = camera.controller
                    }
                },
                modifier = modifier,
            )
        },
    )

    when (val s = sheet) {
        is ScanSheet.Choose -> ChooseBinderSheet(
            sheet = s,
            quick = quick,
            onQuickChange = onQuickChange,
            onDismiss = { finish(s.options.card.id) },
            onPick = { target -> file(target, s.options.card, s.picture) },
            onShowWhere = { place ->
                finish(s.options.card.id)
                onShowWhere(place.pageId, place.position)
            },
            onExtraCopy = { sheet = s.copy(extraCopy = true) },
            onWrongCard = {
                finish(s.options.card.id)
                onChooseFromList(s.options.card.name)
            },
        )
        is ScanSheet.Unsure -> UnsureSheet(
            sheet = s,
            onDismiss = { finish(null) },
            onGuess = { card ->
                sheet = null
                decide(card, s.picture)
            },
            onSearch = {
                finish(null)
                onChooseFromList(s.name)
            },
        )
        null -> Unit
    }

    // After SCAN_TRIES failed scans in a row: tips, and "add this card manually instead?".
    if (trouble) {
        fun reset() {
            misses = 0
            trouble = false
            locked = false
            status = IDLE
        }
        ScanTroubleSheet(
            onManual = {
                reset()
                onChooseFromList(null)
            },
            onKeepScanning = ::reset,
        )
    }
}

/** The look of the Scan tab: camera, frame, what it's doing, and the cards filed so far. */
@Composable
fun ScanTabScreen(
    status: String,
    locked: Boolean,
    filed: List<ScanFiling.Filed>,
    quick: Boolean,
    onQuickChange: (Boolean) -> Unit,
    toast: ScanFiling.Filed?,
    onUndo: (ScanFiling.Filed) -> Unit,
    onTrayTap: (ScanFiling.Filed) -> Unit,
    onPreviewPositioned: (androidx.compose.ui.geometry.Rect) -> Unit,
    onGuidePositioned: (androidx.compose.ui.geometry.Rect) -> Unit,
    cameraPreview: @Composable (Modifier) -> Unit,
    // The shutter button (null = none), and the snap flash + photo drawn over everything.
    onSnap: (() -> Unit)? = null,
    overlay: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
    // Holding still: how far through (0 to 1), and what to change so the card lines up.
    hold: Float = 0f,
    tip: String? = null,
    // The card lines up with the frame: the ball's centre lights up.
    ready: Boolean = false,
) {
    Box(Modifier.fillMaxSize().background(ScanDark)) {
        cameraPreview(Modifier.fillMaxSize().onGloballyPositioned { onPreviewPositioned(it.boundsInRoot()) })
        // Darker outside the frame (Ril, 2026-12-16), so the card stands out.
        var guide by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
        ScanVeil(guide)

        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().background(ScanDark.copy(alpha = 0.6f)).statusBarsPadding()
                    .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Scan", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = ScanLight, modifier = Modifier.weight(1f))
                QuickChip(quick, onQuickChange)
            }

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 56.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                val aspect = 63f / 88f
                val frameWidth = if (maxWidth < maxHeight * aspect) maxWidth else maxHeight * aspect
                val corner by animateColorAsState(if (locked) ScanGreen else ScanLight, label = "corners")
                val held by animateFloatAsState(hold, tween(180), label = "hold")
                Box(
                    Modifier.width(frameWidth).aspectRatio(aspect)
                        .onGloballyPositioned { it.boundsInRoot().let { r -> guide = r; onGuidePositioned(r) } }
                        .drawBehind { drawScanCorners(corner, if (locked) 0f else held) },
                )
                ScanTip(tip, Modifier.align(Alignment.TopCenter))
                Text(
                    status,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .background(ScanDark.copy(alpha = 0.7f), RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }

            if (onSnap != null) SnapButton(onSnap, ready, Modifier.fillMaxWidth().padding(bottom = 10.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Tray(filed, onTrayTap)
            }
            Spacer(Modifier.height(LocalTabBarClearance.current + 10.dp))
        }

        // "Charmander → Kanto, page 1 pocket 4" with Undo, just above the tray.
        AnimatedVisibility(
            visible = toast != null,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = LocalTabBarClearance.current + 88.dp),
        ) {
            val last = remember { arrayOfNulls<ScanFiling.Filed>(1) }
            toast?.let { last[0] = it }
            last[0]?.let { f ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Surface)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${f.card.name} → ${f.binder.name}, page ${f.pageNumber} pocket ${f.position + 1}",
                        style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                    )
                    TextButton(onClick = { onUndo(f) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Undo", fontWeight = FontWeight.Bold, color = AppColors.AccentText)
                    }
                }
            }
        }
        overlay()
    }
}

/** The Quick mode switch at the top: a dot (green when on) and its name. */
@Composable
private fun QuickChip(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 44.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(if (on) ScanGreen else Color(0xFF8A8780), CircleShape))
        Spacer(Modifier.width(8.dp))
        Text("Quick mode", color = ScanLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The cards filed since the app opened, newest first. Tap one to see it in its binder. */
@Composable
private fun Tray(filed: List<ScanFiling.Filed>, onTap: (ScanFiling.Filed) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (filed.isEmpty()) {
            Text("Cards you file show up here", color = Color(0xFFD8D3CB), fontSize = 13.sp)
        } else {
            Text("${filed.size} filed", color = ScanLight, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                items(filed.asReversed(), key = { "${it.pageId}/${it.position}/${it.card.id}" }) { f ->
                    CardImage(
                        f.card.thumbnailUrl,
                        contentDescription = "${f.card.name}, in ${f.binder.name}",
                        modifier = Modifier.width(34.dp).clickable(onClickLabel = "Show in binder") { onTap(f) },
                        corner = 3.dp,
                        backupUrl = f.card.thumbnailBackupUrl,
                        cardId = f.card.id,
                    )
                }
            }
        }
    }
}

/** The card that was scanned: small picture, name, expansion and number. */
@Composable
private fun ScannedCard(card: Card) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CardImage(card.thumbnailUrl, contentDescription = null, modifier = Modifier.width(58.dp), backupUrl = card.thumbnailBackupUrl, cardId = card.id)
        Column(Modifier.weight(1f)) {
            Text(card.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AppColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${card.setName} · #${card.number}", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted)
        }
    }
}

/** After a sure scan: which binder should it go in? (Or: you already have it.) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChooseBinderSheet(
    sheet: ScanSheet.Choose,
    quick: Boolean,
    onQuickChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onPick: (ScanFiling.Target) -> Unit,
    onShowWhere: (ScanFiling.Place) -> Unit,
    onExtraCopy: () -> Unit,
    onWrongCard: () -> Unit,
) {
    val o = sheet.options
    val card = o.card
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Paper,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScannedCard(card)
            val have = o.alreadyIn.firstOrNull()
            if (have != null && !sheet.extraCopy) {
                // Already in a binder: say where, instead of filing it twice.
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Tonal).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Spine(have.binder.colorHex)
                    Column(Modifier.weight(1f)) {
                        Text("You already have this one", fontWeight = FontWeight.Bold, color = AppColors.Ink)
                        Text(
                            "${have.binder.name} · page ${have.pageNumber}, pocket ${have.position + 1}" +
                                if (o.alreadyIn.size > 1) " (and ${o.alreadyIn.size - 1} more)" else "",
                            style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted,
                        )
                    }
                }
                PrimaryButton("Show me where it is", onClick = { onShowWhere(have) })
                if (o.extraTargets.any { it.usable }) TonalButton("Add it as an extra copy", onClick = onExtraCopy)
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Skip, scan the next card", color = AppColors.AccentText, fontWeight = FontWeight.SemiBold)
                }
            } else {
                BinderList(o, sheet.extraCopy, quick, onQuickChange, onPick, onWrongCard)
            }
        }
    }
}

/** The binders to choose from, the "wrong card" link and the Quick mode switch. */
@Composable
private fun BinderList(
    o: ScanFiling.Options,
    extraCopy: Boolean,
    quick: Boolean,
    onQuickChange: (Boolean) -> Unit,
    onPick: (ScanFiling.Target) -> Unit,
    onWrongCard: () -> Unit,
) {
    val card = o.card
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val best = o.best
            if (o.targets.isEmpty()) {
                Text("Make a binder on the Binders tab first, then scan cards into it.", color = AppColors.Muted)
            } else if (o.targets.none { it.collects }) {
                Text(
                    "None of your binders collect ${card.setName}, so it goes in the first free pocket of the binder you choose.",
                    style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Tonal).padding(14.dp),
                )
            }
            if (o.targets.isNotEmpty()) {
                Text(
                    if (extraCopy) "Put the extra copy in" else "Put it in",
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AppColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            // An extra copy: one choice per section of binders that have sections (e.g. "Duplicates").
            val choices = if (extraCopy) o.extraTargets else o.targets
            choices.forEach { t -> BinderChoice(t, card, isBest = !extraCopy && t === best, onClick = { onPick(t) }) }
            TextButton(onClick = onWrongCard, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Wrong card? Choose from list", color = AppColors.AccentText, fontWeight = FontWeight.SemiBold)
            }
            if (best != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Surface)
                        .toggleable(value = quick, role = Role.Switch, onValueChange = onQuickChange)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Quick mode", fontWeight = FontWeight.SemiBold, color = AppColors.Ink)
                        Text("Skip this step when a binder collects the card's expansion", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    }
                    Spacer(Modifier.width(10.dp))
                    TickSwitch(checked = quick, onCheckedChange = null)
                }
            }
    }
}

/** One binder to choose: its colour, name and the pocket the card would go in. */
@Composable
private fun BinderChoice(t: ScanFiling.Target, card: Card, isBest: Boolean, onClick: () -> Unit) {
    val spot = t.spot
    val detail = when {
        !t.binder.canEdit -> "View only. Ask the owner to make you an Editor."
        spot == null && t.section != null -> "Full. Add a page to ${t.section.label} first."
        spot == null -> "Full. Add pages to the binder first."
        else -> "Page ${spot.pageNumber}, pocket ${spot.position + 1} · " + when {
            t.collects && spot.after != null -> "after #${spot.after.number} ${spot.after.name}"
            t.collects -> "collects ${card.setName}"
            else -> "first free pocket"
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (isBest) AppColors.Tonal else AppColors.Surface)
            .then(if (isBest) Modifier.border(2.dp, AppColors.Accent, RoundedCornerShape(20.dp)) else Modifier)
            .then(if (t.usable) Modifier.clickable(onClickLabel = "Put it in ${t.binder.name}", onClick = onClick) else Modifier.alpha(0.5f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spine(t.binder.colorHex)
        Column(Modifier.weight(1f)) {
            Text(
                t.section?.let { "${t.binder.name} · ${it.label}" } ?: t.binder.name,
                fontWeight = FontWeight.Bold, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(detail, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        }
        if (t.lastUsed) {
            Text(
                "Last used",
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = AppColors.AccentText, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AppColors.Tonal).padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        if (isBest) {
            Text(
                "Best fit",
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = AppColors.White, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AppColors.Accent).padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

/** A small binder spine in the binder's colour. */
@Composable
private fun Spine(colorHex: String) {
    Box(Modifier.width(16.dp).height(46.dp).clip(RoundedCornerShape(4.dp)).background(colorFromHex(colorHex)))
}

/** The scan wasn't sure which card it is: best guesses, or search for it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnsureSheet(sheet: ScanSheet.Unsure, onDismiss: () -> Unit, onGuess: (Card) -> Unit, onSearch: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Paper,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Which card is it?", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AppColors.Ink)
            Text(
                if (sheet.guesses.isEmpty()) "The scan couldn't tell. Search for it, or try again." else "The scan isn't sure. Tap the right one:",
                style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted,
            )
            sheet.guesses.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Surface)
                        .clickable(onClickLabel = "It's this one") { onGuess(c) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CardImage(c.thumbnailUrl, contentDescription = null, modifier = Modifier.width(40.dp), backupUrl = c.thumbnailBackupUrl, cardId = c.id)
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${c.setName} · #${c.number}", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            PrimaryButton(sheet.name?.let { "Search for $it" } ?: "Choose from list", onClick = onSearch, icon = com.hybrid87sg.bindertracker.R.drawable.ic_search)
            TonalButton("Scan again", onClick = onDismiss)
        }
    }
}
