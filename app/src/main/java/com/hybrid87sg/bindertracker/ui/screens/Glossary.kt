package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.Binder
import com.hybrid87sg.bindertracker.data.BinderSection
import com.hybrid87sg.bindertracker.data.BinderSections
import com.hybrid87sg.bindertracker.data.ChecklistProgress
import com.hybrid87sg.bindertracker.data.PageSummary
import com.hybrid87sg.bindertracker.data.PocketWithCard
import com.hybrid87sg.bindertracker.ui.components.pressSquish
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import kotlinx.coroutines.delay

/**
 * The Glossary: every page of the binder as a grid of little tiles, in a pop-up
 * window over the card page. Tapping "Page 2 of 6" under the page opens it; tap a
 * tile to jump to that page. Missing cards sits on top.
 * (Edit, Share and Delete live in Me > Your binders and the shelf's QR button now.)
 *
 * Edit pages (owners and Editors): Add pages, or tap empty pages to pick them and
 * delete them. Done sits where the Edit pages button was.
 * Only a fully empty page can go: no card in any pocket. Pockets marked empty and
 * not-scanned "?" pockets are fine; the grey missing cards are only reminders.
 * A page with cards shakes and says why. A binder always keeps one page.
 *
 * Sections (see [BinderSection]): with more than one, the tiles are grouped
 * under section headings. Edit pages makes, renames, recolours, reorders and
 * deletes sections (only empty ones), adds pages to the end of a section
 * (the dashed + tile) and moves a whole page to another section (hold it).
 */
@Composable
fun GlossaryPopup(
    binder: Binder,
    pages: List<PageSummary>,
    // Each page's pockets, for the tiny drawing of the page.
    pockets: Map<String, List<PocketWithCard>>,
    currentPageId: String,
    progress: ChecklistProgress?,
    collectingLabel: String,
    onDismiss: () -> Unit,
    onJump: (pageId: String) -> Unit,
    onAddPages: (count: Int) -> Unit,
    onOpenMissing: () -> Unit,
    // Delete these (empty) pages. Null = no Edit pages button.
    // [done] says how many went and how many were kept (they got a card meanwhile).
    onDeletePages: ((pageIds: List<String>, done: (deleted: Int, kept: Int) -> Unit) -> Unit)? = null,
    // Adding pages to the end of one section. Null = use [onAddPages] (the binder's last section).
    onAddPagesTo: ((sectionId: String, count: Int) -> Unit)? = null,
    // Making and changing sections. Null = no section buttons.
    sectionActions: SectionActions? = null,
) {
    val sections = remember(pages) { BinderSections.of(pages) }
    // Section dialogs: new / rename, delete, and moving a page.
    var makingSection by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<BinderSection?>(null) }
    var deletingSection by remember { mutableStateOf<BinderSection?>(null) }
    var movingPage by remember { mutableStateOf<Pair<Int, PageSummary>?>(null) }
    var addingTo by remember { mutableStateOf<String?>(null) }
    var addingPages by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var confirming by remember { mutableStateOf(false) }
    // The little message at the bottom of the window ("Page 3 still has 7 cards…").
    var note by remember { mutableStateOf<String?>(null) }
    var noteTick by remember { mutableIntStateOf(0) }
    // Which tile shakes, and a counter so tapping it again shakes it again.
    var shakeId by remember { mutableStateOf<String?>(null) }
    var shakeTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(noteTick) { if (note != null) { delay(4000); note = null } }
    // Pages that went (or got a card) since they were picked drop out of the pick.
    val emptyIds = pages.filter { it.identified == 0 }.map { it.id }.toSet()
    LaunchedEffect(emptyIds) { picked = picked intersect emptyIds }
    val canDelete = onDeletePages != null && binder.canEdit
    fun say(text: String) { note = text; noteTick++ }
    fun leaveEditing() { editing = false; picked = emptySet(); note = null }

    Dialog(
        onDismissRequest = { if (editing) leaveEditing() else onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // The window pops in: a little small and low, growing into place.
        val pop = remember { Animatable(0f) }
        LaunchedEffect(Unit) { pop.animateTo(1f, tween(260, easing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f))) }

        BoxWithConstraints(
            Modifier.fillMaxSize()
                // Tapping outside the window closes it.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (!editing) onDismiss() }
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Unfolded: a wider window with 6 tiles a row (4 when folded).
            val wideWindow = maxWidth >= 600.dp
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = AppColors.Paper,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .widthIn(max = if (wideWindow) 720.dp else 520.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight * 0.88f)
                    .graphicsLayer {
                        val t = pop.value
                        alpha = t
                        val s = 0.92f + 0.08f * t
                        scaleX = s; scaleY = s
                        translationY = (1f - t) * 16.dp.toPx()
                    }
                    // Taps inside the window stay inside.
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .semantics { contentDescription = "Glossary of ${binder.name}" },
            ) {
                Box {
                Column {
                    GlossaryHeader(
                        binder = binder,
                        pages = pages,
                        editing = editing,
                        sectionCount = if (sectionActions != null) sections.size else 0,
                        onEditPages = if (canDelete) ({ editing = true; picked = emptySet() }) else null,
                        onDone = { leaveEditing() },
                        onDismiss = onDismiss,
                    )
                    HorizontalDivider(color = AppColors.Border)
                    val perRow = if (wideWindow) 6 else 4
                    val canSection = sectionActions != null && binder.canEdit
                    // Headings show once there's more than one section (and always in Edit pages).
                    val showSections = sections.size > 1 || (editing && canSection)
                    val numberOf = pages.withIndex().associate { it.value.id to it.index }
                    // Each section: its heading, then its tiles in rows (plus the dashed + tile in Edit pages).
                    val blocks = sections.map { s ->
                        val tiles: List<IndexedValue<PageSummary>?> = s.pages.map { IndexedValue(numberOf.getValue(it.id), it) } +
                            if (editing && canSection) listOf(null) else emptyList()
                        s to tiles.chunked(perRow)
                    }
                    // Which list row the page you're on is in (headings count as rows too).
                    val currentRow = blocks.flatMap { (_, rows) ->
                        (if (showSections) listOf(false) else emptyList()) + rows.map { r -> r.any { it?.value?.id == currentPageId } }
                    }.indexOf(true)
                    val listState = rememberLazyListState(
                        // Start with the page you're on in view (the strip on top is item 0).
                        initialFirstVisibleItemIndex = currentRow.coerceAtLeast(0),
                    )
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    ) {
                        if (editing && emptyIds.size > 1) {
                            item(key = "all") {
                                Text(
                                    "Select all empty (${emptyIds.size})",
                                    color = AppColors.AccentText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            // Keep at least one page: if every page is empty, leave the first one.
                                            val all = pages.map { it.id }.filter { it in emptyIds }
                                            picked = (if (all.size == pages.size) all.drop(1) else all).toSet()
                                            if (all.size == pages.size) say("A binder needs at least one page, so page 1 stays.")
                                        }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                )
                            }
                        }
                        if (!editing && (progress != null || binder.isOwner)) {
                            item(key = "missing") { MissingStrip(progress, collectingLabel, onOpenMissing) }
                        }
                        blocks.forEachIndexed { si, (section, rows) ->
                        if (showSections) {
                            item(key = "sec" + section.id) {
                                SectionHeader(
                                    section = section,
                                    binderColorHex = binder.colorHex,
                                    editing = editing && canSection,
                                    canMoveUp = si > 0,
                                    canMoveDown = si < sections.size - 1,
                                    collecting = binder.followedSetIds.isNotEmpty(),
                                    onJump = { onJump(section.pages.first().id) },
                                    onRename = { renaming = section },
                                    onMove = { by -> sectionActions?.move?.invoke(section.id, by) },
                                    onDelete = {
                                        when {
                                            section.cards > 0 -> say(
                                                "${section.label} still has ${cardsText(section.cards)}, so it can't be deleted. " +
                                                    "Move ${if (section.cards == 1) "it" else "them"} out first. The app won't move cards for you.",
                                            )
                                            section.pages.size >= pages.size -> say("A binder needs at least one page.")
                                            else -> deletingSection = section
                                        }
                                    },
                                    onMissing = { on ->
                                        sectionActions?.missing?.invoke(section.id, on)
                                        say(if (on) "${section.label} now shows grey missing cards in free pockets." else "${section.label} now shows plain card backs in free pockets.")
                                    },
                                )
                            }
                        }
                        items(rows.size, key = { "row" + section.id + "_" + (rows[it].first()?.value?.id ?: "add") }) { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows[r].forEach { tile ->
                                    if (tile == null) {
                                        AddPageTile(
                                            label = "Add a page to ${section.label}",
                                            onClick = { addingTo = section.id },
                                            modifier = Modifier.weight(1f),
                                        )
                                        return@forEach
                                    }
                                    val (index, page) = tile
                                    GlossaryTile(
                                        number = index + 1,
                                        pockets = pockets[page.id].orEmpty(),
                                        filled = page.identified,
                                        total = binder.pocketsPerPage,
                                        columns = binder.columns,
                                        here = page.id == currentPageId,
                                        editing = editing,
                                        picked = page.id in picked,
                                        shakeKey = if (shakeId == page.id) shakeTick else 0,
                                        onClick = {
                                            when {
                                                !editing -> onJump(page.id)
                                                page.identified > 0 -> {
                                                    shakeId = page.id; shakeTick++
                                                    val n = page.identified
                                                    say(
                                                        "Page ${index + 1} still has ${if (n == 1) "1 card" else "$n cards"}, so it can't be deleted. " +
                                                            "Move or clear ${if (n == 1) "it" else "them"} first." +
                                                            if (canSection && sections.size > 1) " Hold it to move the whole page to another section." else "",
                                                    )
                                                }
                                                page.id in picked -> picked = picked - page.id
                                                picked.size >= pages.size - 1 -> say("A binder needs at least one page.")
                                                else -> picked = picked + page.id
                                            }
                                        },
                                        onLongClick = if (editing && canSection && sections.size > 1) ({ movingPage = index to page }) else null,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(perRow - rows[r].size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        }
                        // Lots of pages: quick jumps to either end.
                        if (!editing && pages.size > 8) {
                            item(key = "ends") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EndButton("First page", Modifier.weight(1f)) { pages.firstOrNull()?.let { onJump(it.id) } }
                                    EndButton("Last page", Modifier.weight(1f)) { pages.lastOrNull()?.let { onJump(it.id) } }
                                }
                            }
                        }
                        // Add pages lives in Edit pages, with deleting.
                        if (editing && binder.canEdit) {
                            item(key = "add") {
                                Surface(
                                    onClick = { if (canSection) makingSection = true else addingPages = true },
                                    shape = RoundedCornerShape(16.dp),
                                    color = androidx.compose.ui.graphics.Color.Transparent,
                                    border = BorderStroke(1.dp, AppColors.BorderStrong),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(vertical = 12.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(painterResource(R.drawable.ic_plus), contentDescription = null, tint = AppColors.AccentText, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (canSection) "New section" else "Add pages", fontWeight = FontWeight.Bold, color = AppColors.AccentText)
                                    }
                                }
                            }
                        }
                    }
                    if (editing) {
                        HorizontalDivider(color = AppColors.Border)
                        EditPagesBar(
                            count = picked.size,
                            onDelete = { confirming = true },
                        )
                    }
                }
                note?.let { text ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF26233A),
                        shadowElevation = 8.dp,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .padding(start = 10.dp, end = 10.dp, bottom = if (editing) 76.dp else 12.dp),
                    ) {
                        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(text, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
                            TextButton(onClick = { note = null }) { Text("OK", color = Color(0xFFB9ADFF), fontWeight = FontWeight.ExtraBold) }
                        }
                    }
                }
                }
            }
        }

        if (confirming) {
            val numbers = pages.withIndex().filter { it.value.id in picked }.map { it.index + 1 }
            val list = if (numbers.size == 1) "Page ${numbers[0]}" else "Pages ${numbers.dropLast(1).joinToString(", ")} and ${numbers.last()}"
            AlertDialog(
                onDismissRequest = { confirming = false },
                title = { Text(if (numbers.size == 1) "Delete 1 empty page?" else "Delete ${numbers.size} empty pages?") },
                text = {
                    Text(
                        "$list ${if (numbers.size == 1) "has" else "have"} no cards. The pages after ${if (numbers.size == 1) "it" else "them"} move up." +
                            if (currentPageId in picked) " You're on one of them, so you'll go to the page before." else "",
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            confirming = false
                            val ids = pages.map { it.id }.filter { it in picked }
                            picked = emptySet()
                            onDeletePages?.invoke(ids) { deleted, kept ->
                                say(
                                    (if (deleted == 1) "Deleted 1 page." else "Deleted $deleted pages.") +
                                        if (kept > 0) " ${if (kept == 1) "1 page was" else "$kept pages were"} kept because a card went in." else "",
                                )
                            }
                        },
                        colors = ButtonDefaults.textButtonColors(contentColor = AppColors.Danger),
                    ) { Text("Delete") }
                },
                dismissButton = { TextButton(onClick = { confirming = false }) { Text("Keep") } },
            )
        }

        if (addingPages) {
            AddPagesDialog(
                onDismiss = { addingPages = false },
                onAdd = { count -> addingPages = false; onAddPages(count) },
            )
        }
        addingTo?.let { sectionId ->
            AddPagesDialog(
                onDismiss = { addingTo = null },
                onAdd = { count ->
                    addingTo = null
                    if (onAddPagesTo != null) onAddPagesTo(sectionId, count) else onAddPages(count)
                    val name = sections.firstOrNull { it.id == sectionId }?.label
                    if (name != null) say("Added ${pagesText(count)} at the end of $name.")
                },
            )
        }
        if (makingSection) {
            SectionDialog(
                making = true,
                startName = "",
                startColor = BinderSections.nextColor(sections),
                binderColorHex = binder.colorHex,
                isMain = false,
                onDismiss = { makingSection = false },
                onSave = { name, color, count ->
                    makingSection = false
                    sectionActions?.add?.invoke(name, color, count)
                    say("Added $name at the end of the binder.")
                },
            )
        }
        renaming?.let { section ->
            SectionDialog(
                making = false,
                startName = section.info.name,
                startColor = section.info.colorHex,
                binderColorHex = binder.colorHex,
                isMain = section.info.isMain,
                onDismiss = { renaming = null },
                onSave = { name, color, _ ->
                    renaming = null
                    sectionActions?.rename?.invoke(section.id, name, color)
                },
            )
        }
        deletingSection?.let { section ->
            DeleteSectionDialog(
                section = section,
                onDismiss = { deletingSection = null },
                onDelete = {
                    deletingSection = null
                    // On a page that's going: move to the page before the section first.
                    if (section.pages.any { it.id == currentPageId }) {
                        val first = pages.indexOfFirst { it.id == section.pages.first().id }
                        (pages.getOrNull(first - 1) ?: pages.firstOrNull { p -> section.pages.none { it.id == p.id } })?.let { onJump(it.id) }
                    }
                    sectionActions?.delete?.invoke(section.id) { ok ->
                        say(if (ok) "Deleted ${section.label} and its empty ${if (section.pages.size == 1) "page" else "pages"}." else "${section.label} wasn't deleted: a card went in meanwhile.")
                    }
                },
            )
        }
        movingPage?.let { (index, page) ->
            MovePageDialog(
                pageNumber = index + 1,
                cards = page.identified,
                sections = sections.filter { it.id != page.sectionId },
                binderColorHex = binder.colorHex,
                onDismiss = { movingPage = null },
                onMove = { sectionId ->
                    movingPage = null
                    sectionActions?.movePage?.invoke(page.id, sectionId)
                    val to = sections.firstOrNull { it.id == sectionId }?.label.orEmpty()
                    val left = sections.firstOrNull { it.id == page.sectionId }?.takeIf { it.pages.size == 1 }
                    say("Moved page ${index + 1} to the end of $to." + (left?.let { " ${it.label} had no pages left, so it's gone." } ?: ""))
                },
            )
        }
    }
}

@Composable
private fun GlossaryHeader(
    binder: Binder,
    pages: List<PageSummary>,
    editing: Boolean,
    sectionCount: Int,
    onEditPages: (() -> Unit)?,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (editing) "EDIT PAGES" else "GLOSSARY",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.9.sp,
                    color = if (editing) AppColors.Danger else AppColors.AccentText,
                )
                Text(
                    binder.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (editing) {
                // Done sits exactly where Edit pages was, so the same spot goes in and out.
                Surface(
                    onClick = onDone,
                    shape = CircleShape,
                    color = AppColors.Accent.copy(alpha = 0.14f),
                    modifier = Modifier.heightIn(min = 40.dp),
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp).heightIn(min = 32.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = AppColors.AccentText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Done", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentText)
                    }
                }
            } else if (onEditPages != null) {
                // "Edit" over "pages" in small letters, so the button stays narrow.
                Surface(
                    onClick = onEditPages,
                    shape = CircleShape,
                    color = AppColors.Accent.copy(alpha = 0.14f),
                    modifier = Modifier.heightIn(min = 40.dp).semantics { contentDescription = "Edit pages" },
                ) {
                    Row(
                        Modifier.padding(start = 10.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = AppColors.AccentText, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("Edit", fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentText)
                            Text("pages", fontSize = 11.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentText)
                        }
                    }
                }
            }
            if (!editing) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Close the Glossary", onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    com.hybrid87sg.bindertracker.ui.components.SmallIcon(com.hybrid87sg.bindertracker.R.drawable.ic_close, AppColors.Muted, size = 20.dp)
                }
            } else {
                // Keeps Done in the same place as Edit pages (where the ✕ was).
                Spacer(Modifier.size(44.dp))
            }
        }
        val cards = pages.sumOf { it.identified }
        val slots = pages.size * binder.pocketsPerPage
        if (editing) {
            Text(
                (if (pages.any { it.identified == 0 }) "Tap empty pages to delete them, or add new ones." else "No empty pages to delete. You can add new ones.") +
                    if (sectionCount > 1) " Hold a page to move it to another section." else "",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.Muted,
            )
            return@Column
        }
        Text(
            buildList {
                add("${pages.size} ${if (pages.size == 1) "page" else "pages"}")
                if (pages.isNotEmpty()) add("$cards of $slots cards")
                sharedLabel(binder)?.let { add(it) }
            }.joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.Muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One page in the Glossary: a tiny drawing of it, its number and how full it is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlossaryTile(
    number: Int,
    pockets: List<PocketWithCard>,
    filled: Int,
    total: Int,
    columns: Int,
    here: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    picked: Boolean = false,
    // Changes each time the tile should shake (a page with cards was tapped in Edit pages).
    shakeKey: Int = 0,
    // Holding the tile (Edit pages, with sections): move the page to another section.
    onLongClick: (() -> Unit)? = null,
) {
    val press = remember { MutableInteractionSource() }
    val shake = remember { Animatable(0f) }
    LaunchedEffect(shakeKey) {
        if (shakeKey == 0) return@LaunchedEffect
        listOf(-5f, 5f, -3f, 3f, 0f).forEach { shake.animateTo(it, tween(70)) }
    }
    val deletable = filled == 0
    val locked = editing && !deletable
    Box(modifier.graphicsLayer { translationX = shake.value.dp.toPx() }) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = when {
            editing && picked -> AppColors.Danger.copy(alpha = 0.12f)
            here && !editing -> AppColors.Surface2
            else -> AppColors.Surface
        },
        border = when {
            editing && picked -> BorderStroke(2.dp, AppColors.Danger)
            here && !editing -> BorderStroke(2.dp, AppColors.AccentText)
            else -> BorderStroke(1.dp, AppColors.Border)
        },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 6.dp).pressSquish(press, 0.97f)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                interactionSource = press,
                indication = LocalIndication.current,
                onLongClickLabel = if (onLongClick != null) "Move to another section" else null,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .graphicsLayer { alpha = if (locked) 0.55f else 1f }
            .semantics {
                contentDescription = "Page $number, $filled of $total cards" + when {
                    editing && picked -> ", picked to delete"
                    editing && deletable -> ", empty, tap to pick"
                    editing -> ", has cards, can't be deleted"
                    here -> ", you're here"
                    else -> ""
                }
            },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Box(Modifier.width(44.dp)) {
                if (pockets.isNotEmpty()) MiniGrid(pockets.sortedBy { it.position }, columns)
            }
            Text("$number", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.Ink)
            Text("$filled/$total", fontSize = 11.sp, color = AppColors.Muted, maxLines = 1)
            if (here && !editing) {
                Text("YOU'RE HERE", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.4.sp, color = AppColors.AccentText, maxLines = 1)
            }
        }
    }
    if (editing && deletable) {
        // Red minus on empty pages; a tick once picked.
        Box(
            Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape)
                .background(if (picked) AppColors.Danger else AppColors.Surface)
                .border(2.dp, AppColors.Danger, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (picked) {
                Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            } else {
                Box(Modifier.width(10.dp).height(2.dp).background(AppColors.Danger))
            }
        }
    }
    }
}

/** Making and changing sections from Edit pages (see [GlossaryPopup]). */
class SectionActions(
    val add: (name: String, colorHex: String, pages: Int) -> Unit,
    val rename: (sectionId: String, name: String, colorHex: String) -> Unit,
    val move: (sectionId: String, by: Int) -> Unit,
    val delete: (sectionId: String, done: (Boolean) -> Unit) -> Unit,
    val missing: (sectionId: String, on: Boolean) -> Unit,
    val movePage: (pageId: String, sectionId: String) -> Unit,
)

/** The dashed + tile at the end of a section in Edit pages: adds pages there. */
@Composable
private fun AddPageTile(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, AppColors.BorderStrong),
        modifier = modifier.padding(top = 6.dp, end = 6.dp).heightIn(min = 96.dp).semantics { contentDescription = label },
    ) {
        Column(
            Modifier.padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(R.drawable.ic_plus), contentDescription = null, tint = AppColors.AccentText, modifier = Modifier.size(20.dp))
            Text("Page", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentText)
        }
    }
}

/** Edit pages' button at the bottom of the window: the red Delete (Done is up top). */
@Composable
private fun EditPagesBar(count: Int, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(10.dp)) {
        Surface(
            onClick = onDelete,
            enabled = count > 0,
            shape = CircleShape,
            color = AppColors.Danger.copy(alpha = if (count > 0) 1f else 0.35f),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    when (count) { 0 -> "Delete pages"; 1 -> "Delete 1 page"; else -> "Delete $count pages" },
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

/** "First page" / "Last page", under the tiles when a binder has lots of pages. */
@Composable
private fun EndButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = AppColors.Surface,
        border = BorderStroke(1.dp, AppColors.BorderStrong),
        modifier = modifier,
    ) {
        Box(Modifier.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(text, fontWeight = FontWeight.SemiBold, color = AppColors.Ink)
        }
    }
}
