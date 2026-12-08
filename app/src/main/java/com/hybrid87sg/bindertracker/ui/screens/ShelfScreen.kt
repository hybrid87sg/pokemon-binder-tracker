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
import com.hybrid87sg.bindertracker.ui.components.Eyebrow
import com.hybrid87sg.bindertracker.ui.components.GroupButton
import com.hybrid87sg.bindertracker.ui.components.IconButtonGroup
import androidx.compose.foundation.layout.heightIn
import com.hybrid87sg.bindertracker.ui.components.Motion
import com.hybrid87sg.bindertracker.ui.components.StatTile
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
        // Header: small eyebrow with the buttons joined in one strip on the right,
        // and the big title underneath (2026 refresh).
        val headerConfig = androidx.compose.ui.platform.LocalConfiguration.current
        val headerWide = headerConfig.screenWidthDp >= 600 && headerConfig.screenHeightDp >= 480
        val headerButtons = buildList {
            if (onSearch != null) add(GroupButton(R.drawable.ic_search, "Search cards", onClick = onSearch))
            if (onJoin != null) add(GroupButton(R.drawable.ic_qr, "Scan or share a binder code", onClick = { qrMenu = true }))
            if (onLookChange != null) add(GroupButton(R.drawable.ic_edit, "Edit shelf", onClick = { editing = true }))
            else if (onEditShelf != null) add(GroupButton(R.drawable.ic_edit, "Edit shelf", onClick = onEditShelf))
            if (onOpenAccount != null) add(GroupButton(R.drawable.ic_person, "Account", onClick = onOpenAccount))
        }
        Column(
            headerFade.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Eyebrow("Your collection", Modifier.weight(1f))
                if (headerButtons.isNotEmpty()) Box {
                    IconButtonGroup(headerButtons)
                    if (onJoin != null) {
                        QrMenu(
                            expanded = qrMenu,
                            onDismiss = { qrMenu = false },
                            onScan = { qrMenu = false; onJoin() },
                            onShare = onShare?.let { { qrMenu = false; pickingShare = true } },
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // A bigger, bolder title (Material 3 Expressive).
                Text("My binders", style = MaterialTheme.typography.headlineLarge.copy(fontSize = 44.sp, lineHeight = 46.sp), maxLines = 1, modifier = Modifier.weight(1f))
            }
            // Spine side / Cover side as one joined button group.
            if (onLookChange != null && binders.isNotEmpty()) {
                val views = listOf(com.hybrid87sg.bindertracker.data.ShelfView.Spine, com.hybrid87sg.bindertracker.data.ShelfView.Cover)
                com.hybrid87sg.bindertracker.ui.components.ButtonGroup(
                    options = listOf("Spine side", "Cover side"),
                    selected = views.indexOf(look.view).coerceAtLeast(0),
                    onSelect = { i -> if (views[i] != look.view) onLookChange(look.copy(view = views[i])) },
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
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
        Row(
            headerFade.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)
                .graphicsLayer { alpha = statsIn; translationY = (1f - statsIn) * 12.dp.toPx() },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatTile("$cards", if (cards == 1) "card" else "cards", Modifier.weight(1f), delayMillis = 150)
            StatTile("${binders.size}", if (binders.size == 1) "binder" else "binders", Modifier.weight(1f), delayMillis = 150)
            StatTile("${if (pockets == 0) 0 else cards * 100 / pockets}%", "filled", Modifier.weight(1f), delayMillis = 150)
        }
        Text(
            if (binders.isEmpty()) "No binders yet · add your first one" else "Tap to open, hold to edit",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.Muted,
            modifier = headerFade.padding(start = 20.dp, end = 20.dp, top = 6.dp)
                .onGloballyPositioned { headerBottom = it.boundsInWindow().bottom },
        )

        if (!use3D && coverSide) {
            // Cover side: the binders' front covers in a grid, with name and count under each.
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 28.dp + com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + (if (wide) 0.dp else NewBinderClearance)),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(coverRows) { rowIndex, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
        // LazyColumn only builds the rows that are on screen, so a shelf
        // with many binders still scrolls smoothly.
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp + com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + (if (wide) 0.dp else NewBinderClearance)),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            itemsIndexed(rows) { rowIndex, row ->
                // Each shelf is a soft box the gradient shows through, shaded at the top like a real shelf.
                Column(
                    Modifier.padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(AppColors.ShelfBackground.copy(alpha = 0.7f))
                        .drawBehind {
                            drawRect(
                                Brush.verticalGradient(listOf(AppColors.Shadow.copy(alpha = AppColors.Shadow.alpha * 0.6f), Color.Transparent), endY = 18.dp.toPx()),
                            )
                        }
                        .padding(top = 16.dp),
                ) {
                    BoxWithConstraints(Modifier.fillMaxWidth().height(SpineHeight).padding(horizontal = 12.dp)) {
                    val setup = shelfSetup(look, maxWidth, perRow)
                    Row(
                        Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(setup.gap),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        // Covers on the left stick out past the first binder, so leave room for them.
                        if (setup.turn != null && !look.coversOnRight) Spacer(Modifier.width((setup.reach - setup.gap).coerceAtLeast(0.dp)))
                        row.forEachIndexed { i, item ->
                            // Each binder slides up onto the shelf, one after another.
                            val order = rowIndex * perRow + i
                            val inT = arrive(playIntro, delayMillis = 80 + order * 70, durationMillis = 460)
                            val slide = Modifier
                                // The binder nearer you stands in front of its neighbour's cover.
                                .zIndex(if (look.coversOnRight) i.toFloat() else -i.toFloat())
                                .graphicsLayer {
                                    // (Hidden while it's flying off to open, or back onto the shelf.)
                                    alpha = if (item is ShelfItem.BinderItem && com.hybrid87sg.bindertracker.ui.components.BinderOpen.hides(item.binder.id)) 0f else inT
                                    translationY = (1f - inT) * 48.dp.toPx()
                                    // Fade without an off-screen picture, so the cover isn't cut off.
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                            when (item) {
                                is ShelfItem.BinderItem -> Box(slide) {
                                    BinderSpine(
                                        item.binder,
                                        fill = fill[item.binder.id]?.fraction ?: 0f,
                                        grow = inT,
                                        setup = setup,
                                        cover = coverLook(item.binder.name, item.binder.colorHex, coverBitmaps[item.binder.id], covers[item.binder.id], item.binder.coverTexture),
                                        onClick = { openFromShelf(item.binder, true) },
                                        onPlaced = { spots[item.binder.id] = it },
                                        // Hold: Edit binder, for binders you can edit.
                                        onLongClick = { if (item.binder.canEdit) onEditBinder(item.binder) },
                                        picture = coverBitmaps[item.binder.id],
                                    )
                                    missing[item.binder.id]?.takeIf { it.total > 0 }?.let { p ->
                                        MissingBadge(p.missing, pop = inT, modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-8).dp))
                                    }
                                }
                                ShelfItem.AddItem -> AddBinderSpine(
                                    onAddBinder,
                                    // Stand clear of the last binder's cover.
                                    slide.padding(start = if (setup.turn != null && look.coversOnRight) setup.reach else 0.dp),
                                    width = setup.spineWidth,
                                    height = setup.spineHeight,
                                )
                            }
                        }
                    }
                    }
                    ShelfPlank(sideMargin = 0.dp)
                }
            }
        }
        }
    }
        // Folded: a big floating "New binder" button above the tab bar (Material 3 Expressive
        // extended button). Unfolded, the + on the side rail does this.
        if (!wide && !editing) {
            val press = remember { MutableInteractionSource() }
            // Its corners get tighter while pressed, then spring back.
            val fabPressed by press.collectIsPressedAsState()
            val fabCorner by androidx.compose.animation.core.animateDpAsState(
                if (fabPressed) 12.dp else 20.dp, com.hybrid87sg.bindertracker.ui.components.expressiveSpring(), label = "fabCorner",
            )
            androidx.compose.material3.ExtendedFloatingActionButton(
                onClick = onAddBinder,
                interactionSource = press,
                shape = RoundedCornerShape(fabCorner),
                containerColor = AppColors.Accent,
                contentColor = AppColors.White,
                icon = { Icon(painterResource(R.drawable.ic_plus), contentDescription = null, modifier = Modifier.size(22.dp)) },
                text = { Text("New binder", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current + 12.dp)
                    .navigationBarsPadding()
                    .then(headerFade)
                    .pressSquish(press),
            )
        }

        // Edit shelf: a sheet over the bottom of the shelf, or a panel on the right when unfolded.
        if (onLookChange != null && (editing || editIn > 0.001f)) {
            val shape = if (wide) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val clearance = com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current
            EditShelfSheet(
                look = look,
                onChange = onLookChange,
                onDone = { editing = false },
                wide = wide,
                bottomPadding = if (wide) 0.dp else clearance,
                modifier = (if (wide) {
                    Modifier.align(Alignment.TopEnd).statusBarsPadding()
                        .padding(top = 8.dp, end = 16.dp, bottom = 16.dp + clearance)
                        .width(SheetWidth).fillMaxSize()
                        .graphicsLayer { translationX = (1f - editIn) * (size.width + 24.dp.toPx()) }
                } else {
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheetHeight(screenH))
                        .graphicsLayer { translationY = (1f - editIn) * size.height * 1.05f }
                })
                    .shadow(16.dp, shape, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
                    .clip(shape)
                    .background(AppColors.Surface),
            )
        }
    }
}

/** Room left under the shelf (folded) so the floating "New binder" button doesn't cover a binder. */
private val NewBinderClearance = 72.dp

/** How wide Edit shelf is when it sits on the right (phone unfolded). */
private val SheetWidth = 340.dp

/** How tall Edit shelf is when it sits at the bottom (phone folded): just its contents, at most 60% of the screen. */
private fun sheetHeight(screenH: androidx.compose.ui.unit.Dp) = minOf(screenH * 0.6f, 460.dp)

/** The Spines / Covers switch in the corner of the 3D shelf. */
@Composable
private fun ViewPill(view: com.hybrid87sg.bindertracker.data.ShelfView, onPick: (com.hybrid87sg.bindertracker.data.ShelfView) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(percent = 50),
        color = AppColors.Surface,
        shadowElevation = 3.dp,
        modifier = modifier,
    ) {
        Row(Modifier.padding(3.dp)) {
            for ((v, label) in listOf(com.hybrid87sg.bindertracker.data.ShelfView.Spine to "Spines", com.hybrid87sg.bindertracker.data.ShelfView.Cover to "Covers")) {
                val picked = v == view
                val press = remember { MutableInteractionSource() }
                Box(
                    Modifier.heightIn(min = 36.dp).pressSquish(press).clip(RoundedCornerShape(percent = 50))
                        .background(if (picked) AppColors.Accent else Color.Transparent)
                        .clickable(interactionSource = press, indication = androidx.compose.material3.ripple()) { if (!picked) onPick(v) }
                        .semantics { selected = picked; role = androidx.compose.ui.semantics.Role.Tab; contentDescription = "Show binders by $label" }
                        .padding(horizontal = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (picked) AppColors.White else AppColors.Muted)
                }
            }
        }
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
        Text(
            if (done) "✓" else if (count > 999) "999+" else "$count",
            color = if (done) AppColors.White else AppColors.Black,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
        )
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
        fill = fill * grow,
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
        Spacer(Modifier.height(6.dp))
        Text(binder.name, style = MaterialTheme.typography.titleSmall, color = AppColors.Ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
        Text(
            when {
                binder.isShared -> "Shared · ${fill?.filled ?: 0} ${if ((fill?.filled ?: 0) == 1) "card" else "cards"}"
                fill == null || fill.total == 0 -> "No pages yet"
                else -> "${fill.filled} of ${fill.total}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Muted,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
