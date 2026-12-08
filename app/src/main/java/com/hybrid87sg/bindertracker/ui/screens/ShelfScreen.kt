package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import com.hybrid87sg.bindertracker.ui.theme.windowBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.hybrid87sg.bindertracker.data.BinderFill
import com.hybrid87sg.bindertracker.data.ChecklistProgress
import com.hybrid87sg.bindertracker.ui.components.holoBrush
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import com.hybrid87sg.bindertracker.ui.components.Motion
import com.hybrid87sg.bindertracker.ui.components.arrive
import com.hybrid87sg.bindertracker.ui.components.pressSquish
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.ui.components.ShelfPlank
import com.hybrid87sg.bindertracker.ui.components.SpineArt
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.components.verticalText
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.ui.theme.AppShapes
import com.hybrid87sg.bindertracker.ui.components.HoloBar
import com.hybrid87sg.bindertracker.ui.components.leatherCover
import com.hybrid87sg.bindertracker.ui.components.ColorMath
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import com.hybrid87sg.bindertracker.data.CoverPicture
import com.hybrid87sg.bindertracker.data.ShelfLook
import com.hybrid87sg.bindertracker.ui.components.BinderTurn
import com.hybrid87sg.bindertracker.ui.components.CoverLook
import com.hybrid87sg.bindertracker.ui.components.ShelfFit
import com.hybrid87sg.bindertracker.ui.components.rememberCoverBitmaps
import com.hybrid87sg.bindertracker.ui.components.turnedBinder
import com.hybrid87sg.bindertracker.ui.components.drawCover
import androidx.compose.foundation.layout.aspectRatio

private const val SPINES_PER_ROW = 5
private val SpineHeight = 280.dp

/** One slot on a shelf row: either a binder, or the "Add binder" button. */
private sealed interface ShelfItem {
    data class BinderItem(val binder: Binder) : ShelfItem
    data object AddItem : ShelfItem
}

@Composable
fun ShelfScreen(
    binders: List<Binder>,
    onOpenBinder: (Binder) -> Unit,
    onChangeColor: (Binder, String) -> Unit,
    onAddBinder: () -> Unit,
    // Null hides the button (the tab bar has Search and Me instead).
    onOpenAccount: (() -> Unit)?,
    onSearch: (() -> Unit)?,
    // How full each binder is, by binder ID (for the bars and totals).
    fill: Map<String, BinderFill> = emptyMap(),
    // A short green note, e.g. "3 binders added to your account.", or null.
    notice: String? = null,
    onDismissNotice: () -> Unit = {},
    // The QR button's menu: "Scan a binder code" opens the Join screen (a binder a friend
    // shared), and "Share a binder" under it picks one of yours to share. Null hides the button.
    onJoin: (() -> Unit)? = null,
    onShare: ((Binder) -> Unit)? = null,
    // Missing cards per collecting binder, by binder ID, for the badges.
    missing: Map<String, ChecklistProgress> = emptyMap(),
    // How the binders stand: straight, or turned to show their covers (Edit shelf).
    look: ShelfLook = ShelfLook(),
    // Your own cover pictures, by binder ID (shown when the binders are turned).
    covers: Map<String, CoverPicture> = emptyMap(),
    // Opens Edit shelf. Null hides the pencil button.
    onEditShelf: (() -> Unit)? = null,
    // Hold a binder: opens Edit binder (only for binders you can edit).
    onEditBinder: (Binder) -> Unit = {},
    // Each binder's first page, by binder ID: the 3D binder opens onto it.
    firstPages: Map<String, com.hybrid87sg.bindertracker.ui.three.SheetLook> = emptyMap(),
    // A 3D binder opened onto its first page (binder, page ID). Null: open the binder as usual.
    onOpenPage: ((Binder, String) -> Unit)? = null,
    // Saves a change made in Edit shelf. When set, the pencil opens Edit shelf as a
    // sheet over the shelf (so every change shows live) instead of [onEditShelf].
    onLookChange: ((ShelfLook) -> Unit)? = null,
) {
    val coverBitmaps = rememberCoverBitmaps(covers)
    // The shelf is always the flat drawn one now: binders are "2.5D" drawings that
    // turn and open with perspective (see BinderOpen). The 3D engine isn't used.
    val use3D = false
    // How far a binder has got opening (0 to 1); the title fades out as it opens.
    var opening by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    // Edit shelf, open as a sheet over the shelf. Back closes it.
    var editing by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = editing) { editing = false }
    val editIn by animateFloatAsState(if (editing) 1f else 0f, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow), label = "edit")
    val wideConfig = androidx.compose.ui.platform.LocalConfiguration.current
    val wide = wideConfig.screenWidthDp >= 600 && wideConfig.screenHeightDp >= 480
    // Folded, the sheet covers the bottom of the screen, so the title makes room for the shelf.
    val headerFade = Modifier.graphicsLayer { alpha = (1f - opening * 2.2f).coerceIn(0f, 1f) * (if (wide) 1f else 1f - editIn) }
    // The slide-in plays once each time the app starts, not every time you come back.
    val playIntro = remember { !ShelfIntro.played }
    SideEffect { ShelfIntro.played = true }
    val cards = binders.sumOf { fill[it.id]?.filled ?: 0 }
    val pockets = binders.sumOf { fill[it.id]?.total ?: 0 }
    // All binders, then the "Add binder" slot, cut into rows of 4.
    // (Folded, the floating "New binder" button adds binders instead of the empty slot.)
    val items: List<ShelfItem> = binders.map { ShelfItem.BinderItem(it) } + (if (wide) listOf(ShelfItem.AddItem) else emptyList())
    // Spine side: 5 binders a row folded, 8 unfolded.
    val perRow = if (wide) 8 else SPINES_PER_ROW
    val rows = items.chunked(perRow)
    // Cover side: 2 covers a row folded, 4 unfolded.
    val coverRows = binders.chunked(if (wide) 4 else 2)
    val coverSide = look.view == com.hybrid87sg.bindertracker.data.ShelfView.Cover
    // Where each binder stands on the screen, so it can fly from there when opened.
    val spots = remember { HashMap<String, androidx.compose.ui.geometry.Rect>() }
    // Tap a binder: it opens with the 2.5D opening (if it has pages), then shows its first page.
    // Tap a binder in List view: no flight, its page fades in and slides up from the bottom (see MainActivity).
    val openFromList: (Binder) -> Unit = { b ->
        com.hybrid87sg.bindertracker.ui.components.BinderOpen.rise()
        onOpenBinder(b)
    }
    val openFromShelf: (Binder, Boolean) -> Unit = { b, fromSpine ->
        val spot = spots[b.id]
        if (spot != null && firstPages.containsKey(b.id)) {
            com.hybrid87sg.bindertracker.ui.components.BinderOpen.open(
                id = b.id,
                source = spot,
                fromSpine = fromSpine,
                wide = wide,
                cover = coverLook(b.name, b.colorHex, coverBitmaps[b.id], covers[b.id], b.coverTexture),
                spineName = b.name,
                spineTag = if (b.isShared) "Shared" else b.sizeLabel,
                spinePicture = coverBitmaps[b.id],
                spineFill = fill[b.id]?.fraction ?: 0f,
            )
        }
        onOpenBinder(b)
    }

    // Where the title and totals end (in the window), so the 3D shelf keeps its binders below them.
    var headerBottom by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    BoxWithConstraints(Modifier.fillMaxSize().windowBackground()) {
        val screenH = maxHeight
        if (use3D) {
            val cardBack = com.hybrid87sg.bindertracker.ui.components.LocalCardBack.current.choice
            val context = androidx.compose.ui.platform.LocalContext.current
            val screen = androidx.compose.ui.platform.LocalConfiguration.current
            val sheetColor = AppColors.Surface.toArgb()
            // On the 3D shelf the covers are always to the right of the spine.
            val dir = 1
            val looks = binders.map { b ->
                val c = covers[b.id]
                com.hybrid87sg.bindertracker.ui.three.BinderLook3D(
                    id = b.id,
                    name = b.name,
                    tag = if (b.isShared) "Shared" else b.sizeLabel,
                    colorHex = b.colorHex,
                    fill = fill[b.id]?.fraction ?: 0f,
                    dir = dir,
                    picturePath = c?.path,
                    pictureVersion = c?.version ?: 0L,
                    placement = c?.placement ?: com.hybrid87sg.bindertracker.data.CoverPlacement(),
                    // Drawn where the page screen will show its cards (see PageLanding),
                    // so the camera lands on them exactly and the page screen takes over seamlessly.
                    sheet = firstPages[b.id]?.let { s ->
                        // (For this fold state: the closest screen size seen folded, or unfolded.)
                        val landing = com.hybrid87sg.bindertracker.ui.three.PageLanding.getNear(context, s.columns, s.rows, screen.screenWidthDp, screen.screenHeightDp)
                        s.copy(landing = landing, surface = sheetColor)
                    },
                    back = cardBack,
                )
            }
            // The words under each cover on Cover side: "74 of 102", or "Shared · 12 cards".
            val plates = binders.map { b ->
                val f = fill[b.id]
                com.hybrid87sg.bindertracker.ui.three.ShelfPlate(
                    b.name,
                    when {
                        b.isShared -> "Shared · ${f?.filled ?: 0} ${if ((f?.filled ?: 0) == 1) "card" else "cards"}"
                        f == null || f.total == 0 -> "No pages yet"
                        else -> "${f.filled} of ${f.total}"
                    },
                )
            }
            val density = LocalDensity.current
            val statusTop = WindowInsets.statusBars.getTop(density).toFloat()
            com.hybrid87sg.bindertracker.ui.three.Shelf3D(
                binders = looks,
                look = look,
                colors = com.hybrid87sg.bindertracker.ui.three.ShelfColors(AppColors.Paper, AppColors.isDark),
                plates = plates,
                // Cover side: 2 covers a row folded (any phone), 4 when unfolded.
                columns = if (wide) 4 else 2,
                // Edit shelf takes the bottom of the screen (folded) or a panel on the right (unfolded);
                // the shelf glides into the space that's left.
                bottomInset = if (!wide && editing) with(density) { sheetHeight(screenH).toPx() } else 0f,
                rightInset = if (wide && editing) with(density) { (SheetWidth + 24.dp).toPx() } else 0f,
                // Always keep binders and their names clear of the floating tab bar (folded)
                // and the phone's own navigation bar (folded and unfolded); scroll for the rest.
                bottomClear = with(density) {
                    val navBar = WindowInsets.navigationBars.getBottom(density).toFloat()
                    kotlin.math.max(com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current.toPx(), navBar) + 12.dp.toPx() +
                        // Folded, also keep clear of the floating "New binder" button.
                        (if (wide) 0f else NewBinderClearance.toPx())
                },
                onOpen = { id, pageId ->
                    binders.firstOrNull { it.id == id }?.let { b ->
                        if (pageId != null && onOpenPage != null) onOpenPage(b, pageId) else onOpenBinder(b)
                    }
                },
                onEdit = { id -> binders.firstOrNull { it.id == id }?.let { if (it.canEdit) onEditBinder(it) else onOpenBinder(it) } },
                onOpening = { opening = it },
                // The whole screen, behind the title (binders stay below it), so the
                // opening binder can glide right up to where the page screen draws its page.
                // (Folded with Edit shelf open, the title is hidden: the shelf can use that space.)
                headerBottom = if (editing && !wide) statusTop else headerBottom,
                modifier = Modifier.fillMaxSize(),
            )
        }
    // The QR button's menu, and "Share a binder"'s list of your binders.
    var qrMenu by remember { mutableStateOf(false) }
    var pickingShare by rememberSaveable { mutableStateOf(false) }
    if (pickingShare && onShare != null) {
        ShareBinderPicker(
            binders = binders.filter { it.isOwner },
            onPick = { pickingShare = false; onShare(it) },
            onDismiss = { pickingShare = false },
        )
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Header (2026-12 tidy): a plain top row with the QR button, the title, then the
        // totals (a summary card in List view, one quiet line in Cover view) and the
        // List / Covers switch.
        Column(
            headerFade.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                if (onJoin != null) Box {
                    PlainIconButton(R.drawable.ic_qr, "Scan or share a binder code") { qrMenu = true }
                    QrMenu(
                        expanded = qrMenu,
                        onDismiss = { qrMenu = false },
                        onScan = { qrMenu = false; onJoin() },
                        onShare = onShare?.let { { qrMenu = false; pickingShare = true } },
                    )
                }
            }
            Text("My binders", style = MaterialTheme.typography.headlineLarge, color = AppColors.Ink, maxLines = 1)
        }

        if (notice != null) {
            // The note goes away by itself after 6 seconds, or when tapped.
            LaunchedEffect(notice) {
                delay(6_000)
                onDismissNotice()
            }
            SuccessNotice(notice, onDismissNotice)
        }

        // Totals: cards in pockets, binders, and how full they are overall.
        val statsIn = arrive(playIntro, durationMillis = Motion.Medium)
        val filledPercent = if (pockets == 0) 0 else cards * 100 / pockets
        Column(
            headerFade.fillMaxWidth().padding(horizontal = 20.dp)
                .graphicsLayer { alpha = statsIn; translationY = (1f - statsIn) * 12.dp.toPx() }
                .onGloballyPositioned { headerBottom = it.boundsInWindow().bottom },
        ) {
            if (binders.isEmpty()) {
                Text("No binders yet. Tap + to add your first one.", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.padding(top = 6.dp))
            } else if (coverSide) {
                TotalsLine(cards, binders.size, filledPercent, Modifier.padding(top = 4.dp, bottom = 16.dp))
            } else {
                TotalsCard(cards, binders.size, filledPercent, if (pockets == 0) 0f else cards.toFloat() / pockets, Modifier.padding(top = 12.dp, bottom = 16.dp))
            }
            if (onLookChange != null && binders.isNotEmpty()) {
                ViewSwitch(look.view, onPick = { onLookChange(look.copy(view = it)) }, modifier = Modifier.padding(bottom = 4.dp))
            }
        }

        if (!use3D && coverSide) {
            // Cover side: the binders' front covers in a grid, with name and count under each.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp + com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + (if (wide) 0.dp else NewBinderClearance)),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                itemsIndexed(coverRows) { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        row.forEachIndexed { i, b ->
                            val order = rowIndex * (if (wide) 4 else 2) + i
                            val inT = arrive(playIntro, delayMillis = 80 + order * 70, durationMillis = 460)
                            CoverTile(
                                binder = b,
                                fill = fill[b.id],
                                cover = coverLook(b.name, b.colorHex, coverBitmaps[b.id], covers[b.id], b.coverTexture),
                                missing = missing[b.id]?.takeIf { it.total > 0 }?.missing,
                                hidden = com.hybrid87sg.bindertracker.ui.components.BinderOpen.hides(b.id),
                                inT = inT,
                                onPlaced = { spots[b.id] = it },
                                onClick = { openFromShelf(b, false) },
                                onLongClick = { if (b.canEdit) onEditBinder(b) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        // Keep the last row's covers the same size as the others.
                        repeat((if (wide) 4 else 2) - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        } else if (!use3D) {
            // List view (2026-12 tidy): one row per binder, each with a small picture of its cover.
            // LazyColumn only builds the rows that are on screen, so many binders still scroll smoothly.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp + com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + (if (wide) 0.dp else NewBinderClearance)),
            ) {
                itemsIndexed(binders, key = { _, b -> b.id }) { i, b ->
                    val inT = arrive(playIntro, delayMillis = 120 + i * 60, durationMillis = 420)
                    BinderRow(
                        binder = b,
                        fill = fill[b.id],
                        missing = missing[b.id]?.takeIf { it.total > 0 },
                        cover = coverLook(b.name, b.colorHex, coverBitmaps[b.id], covers[b.id], b.coverTexture),
                        inT = inT,
                        onClick = { openFromList(b) },
                        onLongClick = { if (b.canEdit) onEditBinder(b) },
                    )
                }
                if (wide) item(key = "add") {
                    TextButtonRow("Add a binder", onAddBinder)
                }
            }
        }
    }
        // Folded: a big floating "New binder" button above the tab bar (Material 3 Expressive
        // extended button). Unfolded, the + on the side rail does this.
        if (!wide && !editing) {
            val press = remember { MutableInteractionSource() }
            androidx.compose.material3.FloatingActionButton(
                onClick = onAddBinder,
                interactionSource = press,
                shape = AppShapes.Medium,
                containerColor = AppColors.Accent,
                contentColor = AppColors.White,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + 12.dp)
                    .navigationBarsPadding()
                    .size(56.dp)
                    .then(headerFade)
                    .pressSquish(press)
                    .semantics { contentDescription = "New binder" },
            ) {
                Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }

    }
}

/** Room left under the shelf (folded) so the floating "New binder" button doesn't cover a binder. */
private val NewBinderClearance = 72.dp

/** How wide Edit shelf is when it sits on the right (phone unfolded). */
private val SheetWidth = 340.dp

/** How tall Edit shelf is when it sits at the bottom (phone folded): just its contents, at most 60% of the screen. */
private fun sheetHeight(screenH: androidx.compose.ui.unit.Dp) = minOf(screenH * 0.6f, 460.dp)

/** The List / Covers switch under the title: two words on a soft tinted pill; the chosen one sits on a raised white pill. */
@Composable
private fun ViewSwitch(view: com.hybrid87sg.bindertracker.data.ShelfView, onPick: (com.hybrid87sg.bindertracker.data.ShelfView) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(AppShapes.Pill).background(AppColors.Surface2).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for ((v, label) in listOf(com.hybrid87sg.bindertracker.data.ShelfView.Spine to "List", com.hybrid87sg.bindertracker.data.ShelfView.Cover to "Covers")) {
            val picked = v == view
            val press = remember { MutableInteractionSource() }
            Box(
                Modifier.heightIn(min = 36.dp).pressSquish(press)
                    .then(if (picked) Modifier.shadow(1.dp, AppShapes.Pill, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow) else Modifier)
                    .clip(AppShapes.Pill)
                    .background(if (picked) AppColors.Surface else Color.Transparent)
                    .clickable(interactionSource = press, indication = androidx.compose.material3.ripple()) { if (!picked) onPick(v) }
                    .semantics { selected = picked; role = androidx.compose.ui.semantics.Role.Tab; contentDescription = "Show binders as $label" }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (picked) AppColors.Ink else AppColors.Muted)
            }
        }
    }
}

/** A round icon button with no frame or fill (the top row of the main screens). */
@Composable
internal fun PlainIconButton(@androidx.annotation.DrawableRes icon: Int, description: String, onClick: () -> Unit) {
    androidx.compose.material3.IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(painterResource(icon), contentDescription = description, tint = AppColors.Ink, modifier = Modifier.size(24.dp))
    }
}

/** "412 cards · 5 binders · 62% filled" as one quiet line (Cover view). */
@Composable
private fun TotalsLine(cards: Int, binders: Int, percent: Int, modifier: Modifier = Modifier) {
    Text(totalsText(cards, binders, percent, withPercent = true), style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = modifier)
}

private fun totalsText(cards: Int, binders: Int, percent: Int, withPercent: Boolean) = androidx.compose.ui.text.buildAnnotatedString {
    val strong = androidx.compose.ui.text.SpanStyle(color = AppColors.Ink, fontWeight = FontWeight.SemiBold)
    withStyle(strong) { append("$cards") }
    append(if (cards == 1) " card · " else " cards · ")
    withStyle(strong) { append("$binders") }
    append(if (binders == 1) " binder" else " binders")
    if (withPercent) {
        append(" · ")
        withStyle(strong) { append("$percent%") }
        append(" filled")
    }
}

/** The totals on a white card with one foil bar for how full all the binders are (List view). */
@Composable
private fun TotalsCard(cards: Int, binders: Int, percent: Int, fraction: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(AppShapes.Large).background(AppColors.Surface).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(totalsText(cards, binders, percent, withPercent = false), style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.weight(1f))
            Text("$percent% filled", style = MaterialTheme.typography.labelMedium, color = AppColors.Ink)
        }
        HoloBar(fraction)
    }
}


/** One binder in List view: a small picture of its cover, name, what it's doing, card count and a progress ring. Tap opens, hold edits. */
@Composable
private fun BinderRow(
    binder: Binder,
    fill: BinderFill?,
    missing: ChecklistProgress?,
    cover: CoverLook,
    inT: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val filled = fill?.filled ?: 0
    val subtitle = buildList {
        if (missing != null) add(if (missing.missing == 0) "Complete set" else "Collecting · ${missing.missing} missing")
        else add(if (fill == null || fill.total == 0) "No pages yet" else "${binder.sizeLabel} · ${fill.pages} ${if (fill.pages == 1) "page" else "pages"}")
        if (binder.isShared) add(if (binder.isOwner) "Shared" else "Shared by ${binder.ownerName ?: "a friend"}")
    }.joinToString(" · ")
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer { alpha = inT; translationY = (1f - inT) * 16.dp.toPx() }
            .combinedClickable(
                onClickLabel = "Open",
                onLongClickLabel = "Edit binder",
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 72.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // The real cover (colour, material, picture, stitching), drawn full size and shrunk
        // so it looks like a tiny copy of the Covers view tile.
        Box(
            Modifier.size(width = ThumbWidth, height = ThumbWidth / 0.78f)
                .shadow(3.dp, ThumbShape, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
                .clip(ThumbShape)
                .drawBehind {
                    val full = ThumbDrawWidth.toPx()
                    val k = size.width / full
                    scale(k, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                        drawCover(androidx.compose.ui.geometry.Size(full, full / 0.78f), cover, hingeOnLeft = true, measurer = measurer)
                    }
                },
        )
        Column(Modifier.weight(1f)) {
            Text(binder.name, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.Muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Text("$filled", style = MaterialTheme.typography.labelMedium, color = AppColors.Muted)
        ProgressRing(fill?.fraction ?: 0f, Modifier.size(28.dp))
    }
}

private val ThumbWidth = 40.dp
// The size the thumbnail's cover is drawn at before shrinking (about a Covers view tile).
private val ThumbDrawWidth = 150.dp
private val ThumbShape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 4.dp, bottomEnd = 4.dp)

/**
 * A small foil ring that fills clockwise from the top, with the gentle wiggle the
 * foil progress bars have (see [com.hybrid87sg.bindertracker.ui.components.HoloBar]).
 * The whole rainbow always fits in the filled part, so even a nearly empty binder
 * shows every foil colour. A full binder gets a whole foil circle and a small
 * twinkling sparkle in the middle. It fills in when the list appears.
 */
@Composable
private fun ProgressRing(fraction: Float, modifier: Modifier = Modifier) {
    val target = fraction.coerceIn(0f, 1f)
    val anim = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(target) {
        anim.animateTo(target, androidx.compose.animation.core.tween(Motion.Long, easing = Motion.Ease))
    }
    val track = AppColors.Surface2
    val holo = AppColors.Holo
    val full = target >= 0.999f
    // Only a full ring's sparkle twinkles, so half-filled rows cost nothing extra.
    val twinkle = if (full) {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "sparkle").animateFloat(
            0.85f, 1f,
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "twinkle",
        )
    } else null
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "${(target * 100).toInt()}% full" }) {
        val stroke = 3.5.dp.toPx()
        val amp = 1.dp.toPx()
        val c = center
        val r = size.minDimension / 2f - stroke / 2f - amp
        drawCircle(track, radius = r, center = c, style = Stroke(stroke))
        val f = anim.value
        if (f <= 0.001f) return@Canvas
        // Rainbow squeezed into the filled part. A full ring wraps back to the first colour so there's no seam.
        val colours = if (f >= 0.999f) holo + holo.first() else holo
        val stops = colours.mapIndexed { i, col -> (f * i / (colours.size - 1)).coerceAtLeast(0.0001f * i) to col }.toTypedArray()
        val brush = Brush.sweepGradient(*stops, center = c)
        // Sweep gradients and angles start at 3 o'clock; turn the drawing so both start at the top.
        rotate(-90f, pivot = c) {
            val waves = 8
            val end = (2 * Math.PI * f).toFloat()
            val path = androidx.compose.ui.graphics.Path()
            var a = 0f
            while (true) {
                val rr = r + amp * kotlin.math.sin(a * waves)
                val x = c.x + rr * kotlin.math.cos(a)
                val y = c.y + rr * kotlin.math.sin(a)
                if (a == 0f) path.moveTo(x, y) else path.lineTo(x, y)
                if (a >= end) break
                a = kotlin.math.min(a + 0.04f, end)
            }
            drawPath(path, brush, style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        if (f >= 0.999f) {
            // A small four-pointed foil sparkle in the middle.
            val big = 4.dp.toPx() * (twinkle?.value ?: 1f)
            val star = androidx.compose.ui.graphics.Path()
            for (i in 0 until 8) {
                val ang = (i * Math.PI / 4 - Math.PI / 2).toFloat()
                val rad = if (i % 2 == 0) big else big * 0.32f
                val x = c.x + rad * kotlin.math.cos(ang)
                val y = c.y + rad * kotlin.math.sin(ang)
                if (i == 0) star.moveTo(x, y) else star.lineTo(x, y)
            }
            star.close()
            drawPath(star, Brush.linearGradient(holo, start = androidx.compose.ui.geometry.Offset(c.x - big, c.y - big), end = androidx.compose.ui.geometry.Offset(c.x + big, c.y + big)))
        }
    }
}

/** "Add a binder" as a quiet text row at the end of List view (unfolded; folded uses the + button). */
@Composable
private fun TextButtonRow(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(20.dp), tint = AppColors.AccentText)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = AppColors.AccentText)
    }
}

/** The little foil-rimmed number on a spine: cards still missing, or a green tick when complete. */
@Composable
private fun MissingBadge(count: Int, pop: Float, modifier: Modifier = Modifier) {
    val done = count == 0
    Box(
        modifier
            .graphicsLayer { val s = pop.coerceIn(0f, 1f); scaleX = s; scaleY = s }
            .semantics { contentDescription = if (done) "Complete" else "$count cards missing" }
            .clip(RoundedCornerShape(50))
            .drawBehind { drawRect(holoBrush(size.width)) }
            .padding(2.dp)
            .clip(RoundedCornerShape(50))
            .background(if (done) AppColors.Success else AppColors.White)
            .heightIn(min = 20.dp)
            .widthIn(min = 22.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (done) {
            Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = AppColors.White, modifier = Modifier.size(14.dp))
        } else {
            Text(
                if (count > 999) "999+" else "$count",
                color = AppColors.Black,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BinderSpine(
    binder: Binder,
    fill: Float,
    grow: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    setup: ShelfSetup? = null,
    cover: CoverLook? = null,
    picture: ImageBitmap? = null,
    // Where the binder is on the screen (in the window), whenever it moves.
    onPlaced: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    // False leaves out the little fill bar (List view's short strip has the ring in each row instead).
    showFill: Boolean = true,
) {
    val turn = setup?.turn
    val haptics = LocalHapticFeedback.current
    // Pressing a binder lifts it off the shelf a little, like pulling it out.
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val lift by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "lift")
    val shape = RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
    // "combinedClickable" listens for both a normal tap and a tap and hold.
    // The little buzz on hold tells you the press was noticed.
    SpineArt(
        name = binder.name,
        // Shared binders say so at the bottom of the spine (the full story is inside the binder).
        tag = if (binder.isShared) "Shared" else binder.sizeLabel,
        color = colorFromHex(binder.colorHex),
        width = setup?.binderWidth ?: 64.dp,
        height = setup?.spineHeight ?: SpineHeight,
        // The fill bar grows as the binder arrives on the shelf.
        fill = if (showFill) fill * grow else null,
        picture = picture,
        texture = binder.coverTexture,
        modifier = modifier
            .onGloballyPositioned { onPlaced(it.boundsInWindow()) }
            .graphicsLayer {
                translationY = -lift * 12.dp.toPx()
                scaleX = 1f + lift * 0.05f
                scaleY = 1f + lift * 0.05f
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            // The binder's shadow on the shelf (the cover is clipped to its shape inside it).
            // A turned binder draws its own shadow, and its cover reaches outside this box.
            .then(if (turn == null) Modifier.shadow(6.dp, shape, clip = true, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow) else Modifier)
            .combinedClickable(
                interactionSource = press,
                indication = LocalIndication.current,
                onClickLabel = "Open",
                onLongClickLabel = "Edit binder",
                onClick = onClick,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .semantics {
                contentDescription = "Binder ${binder.name}, ${binder.sizeLabel}" +
                    if (binder.isOwner) { if (binder.isShared) ", shared" else "" } else ", shared by ${binder.ownerName ?: "a friend"}"
            }
            .then(if (turn != null && cover != null) Modifier.turnedBinder(turn, cover) else Modifier),
    )
}

/** Sizes for one shelf row: how big the binders are, the gaps, and how they're turned (null = straight). */
internal class ShelfSetup(
    val turn: BinderTurn?,
    val binderWidth: Dp,
    val spineWidth: Dp,
    val spineHeight: Dp,
    val gap: Dp,
    val reach: Dp,
)

/** Works out [ShelfSetup] for a shelf [available] wide holding [perRow] binders. */
@Composable
internal fun shelfSetup(look: ShelfLook, available: Dp, perRow: Int): ShelfSetup {
    val density = LocalDensity.current
    return remember(look, available, perRow, density) {
        with(density) {
            val fit = ShelfFit.of(
                angleDegrees = look.angle.toFloat(),
                coverOnRight = look.coversOnRight,
                width = 64.dp.toPx(),
                height = SpineHeight.toPx(),
                gapStraight = 8.dp.toPx(),
                gapExtra = 40.dp.toPx(),
                available = available.toPx(),
                perRow = perRow,
            )
            val w = 64.dp.toPx() * fit.scale
            val h = SpineHeight.toPx() * fit.scale
            ShelfSetup(
                turn = if (look.turned) BinderTurn.of(w, h, look.angle.toFloat(), look.coversOnRight) else null,
                binderWidth = w.toDp(),
                spineWidth = fit.spineWidth.toDp(),
                spineHeight = h.toDp(),
                gap = fit.gap.toDp(),
                reach = fit.coverReach.toDp(),
            )
        }
    }
}

/** What to paint on a binder's cover. */
internal fun coverLook(
    name: String,
    colorHex: String,
    picture: ImageBitmap?,
    saved: CoverPicture?,
    texture: com.hybrid87sg.bindertracker.data.BinderTexture = com.hybrid87sg.bindertracker.data.BinderTexture.Default,
) = CoverLook(
    color = colorFromHex(colorHex),
    name = name,
    picture = picture,
    placement = saved?.placement ?: com.hybrid87sg.bindertracker.data.CoverPlacement(),
    texture = texture,
)

/** A pretend binder for the previews on Edit shelf and Edit binder. */
class PreviewBinder(val name: String, val tag: String, val colorHex: String, val fill: Float?, val picture: ImageBitmap? = null, val placement: com.hybrid87sg.bindertracker.data.CoverPlacement = com.hybrid87sg.bindertracker.data.CoverPlacement())

/**
 * A small shelf showing [binders] standing the way [look] says, for previews.
 * [perRow] sets how many would fit on a row (fewer = bigger binders).
 */
@Composable
internal fun ShelfPreview(binders: List<PreviewBinder>, look: ShelfLook, perRow: Int, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.ShelfBackground.copy(alpha = 0.7f))
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(AppColors.Shadow.copy(alpha = AppColors.Shadow.alpha * 0.6f), Color.Transparent), endY = 18.dp.toPx()))
            }
            .padding(top = 16.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(SpineHeight).padding(horizontal = 12.dp)) {
            val setup = shelfSetup(look, maxWidth, perRow)
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(setup.gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (setup.turn != null && !look.coversOnRight) Spacer(Modifier.width((setup.reach - setup.gap).coerceAtLeast(0.dp)))
                binders.forEachIndexed { i, b ->
                    val cover = CoverLook(colorFromHex(b.colorHex), b.name, b.picture, b.placement)
                    SpineArt(
                        name = b.name,
                        tag = b.tag,
                        color = colorFromHex(b.colorHex),
                        width = setup.binderWidth,
                        height = setup.spineHeight,
                        fill = b.fill,
                        picture = b.picture,
                        modifier = Modifier
                            .zIndex(if (look.coversOnRight) i.toFloat() else -i.toFloat())
                            .then(if (setup.turn != null) Modifier.turnedBinder(setup.turn, cover) else Modifier),
                    )
                }
                if (setup.turn != null && look.coversOnRight) Spacer(Modifier.width((setup.reach - setup.gap).coerceAtLeast(0.dp)))
            }
        }
        ShelfPlank(sideMargin = 0.dp)
    }
}

@Composable
private fun AddBinderSpine(onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 64.dp, height: Dp = SpineHeight) {
    val press = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = press,
        shape = RoundedCornerShape(6.dp),
        // Transparent, so the dashed outline drawn underneath shows through.
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = Color4A,
        modifier = modifier
            .pressSquish(press)
            .width(width)
            .height(height)
            .dashedBorder()
            .semantics { contentDescription = "Add binder" },
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(14.dp))
            Text("Add binder", modifier = Modifier.verticalText(), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private val Color4A get() = AppColors.Ink

/** Remembers, while the app is open, that the shelf's slide-in has already played. */
private object ShelfIntro {
    var played = false
}

/** Draws a dashed outline, like the empty slot in the prototype. */
private fun Modifier.dashedBorder(): Modifier = drawBehind {
    val stroke = 2.dp.toPx()
    drawRoundRect(
        color = AppColors.DashedBorder,
        topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(6.dp.toPx()),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
    )
}

/** A green "done" note with a tick, shown under the shelf's title. */
@Composable
private fun SuccessNotice(text: String, onDismiss: () -> Unit) {
    Surface(
        onClick = onDismiss,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        contentColor = AppColors.Ink,
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.Success),
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(AppColors.Success),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = AppColors.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(text, style = MaterialTheme.typography.titleSmall, color = AppColors.SuccessText)
                Text("Everything you made on this phone is kept.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
        }
    }
}

/**
 * The shelf's QR button menu: "Scan a binder code" (join a friend's binder) and,
 * right under it, "Share a binder" (invite friends to one of yours).
 */
@Composable
private fun QrMenu(expanded: Boolean, onDismiss: () -> Unit, onScan: () -> Unit, onShare: (() -> Unit)?) {
    androidx.compose.material3.DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = AppColors.Surface,
    ) {
        QrMenuItem(R.drawable.ic_qr, "Scan a binder code", "Join a binder a friend shared", onScan)
        if (onShare != null) {
            androidx.compose.material3.HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 12.dp))
            QrMenuItem(R.drawable.ic_share, "Share a binder", "Invite friends to one of yours", onShare)
        }
    }
}

@Composable
private fun QrMenuItem(@androidx.annotation.DrawableRes icon: Int, title: String, hint: String, onClick: () -> Unit) {
    androidx.compose.material3.DropdownMenuItem(
        text = {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = AppColors.Ink)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
        },
        leadingIcon = {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.Tonal), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(painterResource(icon), contentDescription = null, tint = AppColors.OnTonal, modifier = Modifier.size(18.dp))
            }
        },
        onClick = onClick,
    )
}

/** "Share a binder": your own binders (only the owner can invite people). Picking one opens its invite screen. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun ShareBinderPicker(binders: List<Binder>, onPick: (Binder) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss, containerColor = AppColors.Paper) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text("Share a binder", style = MaterialTheme.typography.titleLarge)
                Text("Only binders you own can be shared.", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted)
            }
            if (binders.isEmpty()) {
                Text("You don't own any binders yet.", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.padding(horizontal = 4.dp))
            } else {
                com.hybrid87sg.bindertracker.ui.components.SettingsGroup(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    binders.forEach { b ->
                        com.hybrid87sg.bindertracker.ui.components.SettingsRow(
                            title = b.name,
                            subtitle = if (b.memberCount > 1) "Shared with ${b.memberCount - 1}" else "Not shared yet",
                            leading = {
                                Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(colorFromHex(b.colorHex)))
                            },
                            onClick = { onPick(b) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * One binder on Cover side: its front cover (lifts a little while pressed), then
 * its name and how full it is. Tap opens it, hold opens Edit binder.
 */
@Composable
private fun CoverTile(
    binder: Binder,
    fill: BinderFill?,
    cover: CoverLook,
    missing: Int?,
    hidden: Boolean,
    inT: Float,
    onPlaced: (androidx.compose.ui.geometry.Rect) -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val lift by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow), label = "lift")
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val shape = RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp, topEnd = 8.dp, bottomEnd = 8.dp)
    Column(
        modifier.graphicsLayer {
            alpha = inT
            translationY = (1f - inT) * 48.dp.toPx()
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.78f)
                    .onGloballyPositioned { onPlaced(it.boundsInWindow()) }
                    .graphicsLayer {
                        // (Hidden while it's flying off to open, or back onto the shelf.)
                        alpha = if (hidden) 0f else 1f
                        translationY = -lift * 8.dp.toPx()
                        scaleX = 1f + lift * 0.03f
                        scaleY = 1f + lift * 0.03f
                    }
                    .shadow((6f + 6f * lift).dp, shape, clip = false, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
                    .drawBehind { drawCover(size, cover, hingeOnLeft = true, measurer = measurer) }
                    .combinedClickable(
                        interactionSource = press,
                        indication = null,
                        onClickLabel = "Open",
                        onLongClickLabel = "Edit binder",
                        onClick = onClick,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        },
                    )
                    .semantics {
                        contentDescription = "Binder ${binder.name}, ${binder.sizeLabel}" +
                            if (binder.isOwner) { if (binder.isShared) ", shared" else "" } else ", shared by ${binder.ownerName ?: "a friend"}"
                    },
            )
            if (missing != null && !hidden) {
                MissingBadge(missing, pop = inT, modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-8).dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(binder.name, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            when {
                binder.isShared -> "Shared · ${fill?.filled ?: 0} ${if ((fill?.filled ?: 0) == 1) "card" else "cards"}"
                fill == null || fill.total == 0 -> "No pages yet"
                else -> "${fill.filled} of ${fill.total}"
            },
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
            color = AppColors.Muted,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        // How full it is, as a thin foil bar (Cover wall, 2026-12 tidy).
        if (fill != null && fill.total > 0) HoloBar(fill.fraction, Modifier.padding(start = 4.dp, end = 4.dp, top = 6.dp))
    }
}
