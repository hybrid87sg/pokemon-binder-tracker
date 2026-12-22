package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.data.BinderSection
import com.hybrid87sg.bindertracker.data.BinderSections
import com.hybrid87sg.bindertracker.data.SectionInfo
import com.hybrid87sg.bindertracker.ui.components.TickSwitch
import com.hybrid87sg.bindertracker.ui.components.colorFromHex
import com.hybrid87sg.bindertracker.ui.theme.AppColors

/*
 * Named sections inside a binder (see BinderSection): the name label above
 * the binder page, and the pieces Edit pages uses to make and change them.
 */

/** A section's tab colour; a section with none takes the binder's colour. */
fun sectionColor(info: SectionInfo, binderColorHex: String): Color =
    colorFromHex(info.colorHex.ifBlank { binderColorHex })

/**
 * The name label above the binder page: "● Duplicates ▾  page 2 of 4 in this
 * section". Tap it for a list of the binder's sections; picking one jumps to
 * its first page. Only shown when the binder has more than one section.
 */
@Composable
fun SectionLabel(
    sections: List<BinderSection>,
    current: BinderSection,
    pageInSection: Int,
    binderColorHex: String,
    onJump: (sectionId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Row(modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Row(
                Modifier.clip(CircleShape).background(AppColors.Surface)
                    .clickable(onClickLabel = "Choose a section", role = Role.Button) { open = true }
                    .heightIn(min = 40.dp)
                    .padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
                    .semantics { contentDescription = "Section ${current.label}. Tap to go to another section." },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(sectionColor(current.info, binderColorHex)))
                Spacer(Modifier.width(8.dp))
                Text(current.label, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null, tint = AppColors.Muted, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                sections.forEach { s ->
                    DropdownMenuItem(
                        leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(sectionColor(s.info, binderColorHex))) },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    s.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (s.id == current.id) FontWeight.Bold else FontWeight.Normal,
                                    color = if (s.id == current.id) AppColors.AccentText else AppColors.Ink,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(16.dp))
                                Text(pagesText(s.pages.size), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                            }
                        },
                        onClick = { open = false; onJump(s.id) },
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "page $pageInSection of ${current.pages.size} in this section",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun pagesText(n: Int) = if (n == 1) "1 page" else "$n pages"
internal fun cardsText(n: Int) = if (n == 1) "1 card" else "$n cards"

/**
 * A section's heading in the Glossary. In Edit pages it also has the
 * rename (tap the name), up, down and delete buttons, and the grey missing
 * cards switch (only for binders that collect an expansion).
 */
@Composable
internal fun SectionHeader(
    section: BinderSection,
    binderColorHex: String,
    editing: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    collecting: Boolean,
    onJump: () -> Unit,
    onRename: () -> Unit,
    onMove: (by: Int) -> Unit,
    onDelete: () -> Unit,
    onMissing: (Boolean) -> Unit,
) {
    val color = sectionColor(section.info, binderColorHex)
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(14.dp)).background(AppColors.Surface)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 6.dp, height = 28.dp).clip(RoundedCornerShape(3.dp)).background(color))
            Spacer(Modifier.width(10.dp))
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = if (editing) "Rename ${section.label}" else "Go to ${section.label}") { if (editing) onRename() else onJump() }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(section.label, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (editing) {
                        Spacer(Modifier.width(6.dp))
                        Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = AppColors.AccentText, modifier = Modifier.size(14.dp))
                    }
                }
                Text(
                    "${pagesText(section.pages.size)} · ${cardsText(section.cards)}",
                    fontSize = 12.sp, color = AppColors.Muted, maxLines = 1,
                )
            }
            if (editing) {
                SmallSquareButton("↑", "Move ${section.label} up", enabled = canMoveUp) { onMove(-1) }
                SmallSquareButton("↓", "Move ${section.label} down", enabled = canMoveDown) { onMove(1) }
                // Main always stays (it's where the binder's cards start).
                if (!section.info.isMain) {
                    Box(
                        Modifier.padding(start = 4.dp).size(40.dp).clip(RoundedCornerShape(10.dp))
                            .background(AppColors.Danger.copy(alpha = 0.10f))
                            .clickable(onClickLabel = "Delete ${section.label}", onClick = onDelete),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_trash), contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (editing && collecting) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Switch) { onMissing(!section.info.showMissing) }
                    .padding(start = 16.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Show grey missing cards here", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.weight(1f))
                TickSwitch(checked = section.info.showMissing, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun SmallSquareButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.padding(start = 4.dp).size(40.dp).clip(RoundedCornerShape(10.dp))
            .background(AppColors.Surface2.copy(alpha = if (enabled) 1f else 0.4f))
            .then(if (enabled) Modifier.clickable(onClickLabel = label, onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = if (enabled) AppColors.Ink else AppColors.Muted)
    }
}

/**
 * Making a section (name, tab colour, how many empty pages it starts with)
 * or changing one (name and colour). [isMain]: Main's name can be left blank
 * (it shows "Main").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SectionDialog(
    making: Boolean,
    startName: String,
    startColor: String,
    binderColorHex: String,
    isMain: Boolean,
    onDismiss: () -> Unit,
    // Making a section for cards from the hold menu or batch edit ("Charmander", "3 cards"):
    // it starts with one page (more if needed) and the cards go in its first pockets.
    forCards: String? = null,
    onSave: (name: String, colorHex: String, pages: Int) -> Unit,
) {
    var name by remember { mutableStateOf(startName) }
    var color by remember { mutableStateOf(startColor) }
    var pages by remember { mutableIntStateOf(1) }
    val ok = name.isNotBlank() || (isMain && !making)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (making) "New section" else "Rename section") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(SectionInfo.MAX_NAME) },
                    label = { Text("Section name") },
                    placeholder = { Text(if (isMain) SectionInfo.MAIN_NAME else "e.g. Shiny pulls") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (making) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        BinderSections.QuickNames.forEach { q ->
                            Surface(
                                onClick = { name = q },
                                shape = CircleShape,
                                color = if (name == q) AppColors.Tonal else AppColors.Surface2,
                                border = BorderStroke(1.dp, AppColors.Border),
                            ) {
                                Text(q, fontSize = 13.sp, color = AppColors.Ink, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                            }
                        }
                    }
                }
                Text("Tab colour", style = MaterialTheme.typography.labelLarge, color = AppColors.Muted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // "" = the binder's own colour.
                    (listOf("") + BinderSections.Colors).forEach { hex ->
                        val picked = hex.equals(color, ignoreCase = true)
                        Box(
                            Modifier.size(36.dp).clip(CircleShape)
                                .background(colorFromHex(hex.ifBlank { binderColorHex }))
                                .border(if (picked) 3.dp else 1.dp, if (picked) AppColors.Ink else AppColors.Border, CircleShape)
                                .clickable(onClickLabel = if (hex.isBlank()) "Binder colour" else "Colour $hex") { color = hex },
                        )
                    }
                }
                if (making && forCards != null) {
                    Text(
                        if (SectionInfo.holdsCopies(name)) "It starts with one page. A copy of $forCards goes in its first pocket, and the card you held stays where it is."
                        else "It starts with one page, and $forCards goes in its first pocket.",
                        style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                    )
                } else if (making) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Starts with", color = AppColors.Ink, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pages-- }, enabled = pages > 1) { Text("−", fontSize = 22.sp) }
                        Text("$pages", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AppColors.Ink)
                        TextButton(onClick = { pages++ }, enabled = pages < 20) { Text("+", fontSize = 22.sp) }
                        Text(if (pages == 1) "empty page" else "empty pages", color = AppColors.Ink)
                    }
                    Text(
                        "It goes after the last section. Grey missing cards start switched off, so it shows plain card backs.",
                        style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                    )
                } else {
                    Text("Cards stay where they are.", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim(), color, pages) }, enabled = ok) {
                Text(
                    when {
                        forCards != null && SectionInfo.holdsCopies(name) -> "Make section and add copy"
                        forCards != null -> "Make section and move"
                        making -> "Add section"
                        else -> "Save"
                    },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Moving one whole page (with its cards) to another section. */
@Composable
internal fun MovePageDialog(
    pageNumber: Int,
    cards: Int,
    sections: List<BinderSection>,
    binderColorHex: String,
    onDismiss: () -> Unit,
    onMove: (sectionId: String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move page $pageNumber to") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sections.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.Surface)
                            .clickable(onClickLabel = "Move to ${s.label}") { onMove(s.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(sectionColor(s.info, binderColorHex)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.label, fontWeight = FontWeight.Bold, color = AppColors.Ink)
                            Text("Goes in as its last page", fontSize = 12.sp, color = AppColors.Muted)
                        }
                    }
                }
                Text(
                    if (cards == 0) "The page is empty." else "${cardsText(cards).replaceFirstChar { it.uppercase() }} on it stay in their pockets.",
                    style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                )
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Delete Trades?" for a section whose pages are all empty. */
@Composable
internal fun DeleteSectionDialog(section: BinderSection, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${section.label}?") },
        text = { Text("Its ${pagesText(section.pages.size)} ${if (section.pages.size == 1) "has" else "have"} no cards and go too. The pages after it move up.") },
        confirmButton = {
            TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = AppColors.Danger)) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
    )
}


/** A section in the "Move to a section" list, and where the card would land in it. */
internal data class SectionSpot(
    val info: SectionInfo,
    // e.g. "First free pocket: page 4, pocket 2" or "Full · a new page is added at the end".
    val where: String,
    // The card is in this section already (can't pick it).
    val here: Boolean = false,
)

/**
 * The hold menu's (and batch edit's) "Move to a section" list: each section
 * with where the card goes, then "New section…". A section for spare copies
 * ("Duplicates") says "Add copy to this section" instead (see [SectionInfo.holdsCopies]).
 */
@Composable
internal fun SectionMovePicker(
    title: String,
    spots: List<SectionSpot>,
    binderColorHex: String,
    footnote: String,
    onBack: () -> Unit,
    onPick: (sectionId: String) -> Unit,
    onNewSection: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        Text(title, style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
        spots.forEach { spot ->
            val copies = spot.info.forCopies && !spot.here
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(AppColors.Surface)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(16.dp))
                    .then(
                        if (spot.here) Modifier
                        else Modifier.clickable(onClickLabel = if (copies) "Add copy to ${spot.info.label}" else "Move to ${spot.info.label}") { onPick(spot.info.id) },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val alpha = if (spot.here) 0.5f else 1f
                Box(Modifier.size(12.dp).clip(CircleShape).background(sectionColor(spot.info, binderColorHex).copy(alpha = alpha)))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    if (copies) {
                        Text("ADD COPY TO THIS SECTION", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = AppColors.AccentText, letterSpacing = 0.5.sp)
                    }
                    Text(spot.info.label, fontWeight = FontWeight.Bold, color = AppColors.Ink.copy(alpha = alpha))
                    Text(if (spot.here) "It's in this section now" else spot.where, fontSize = 12.sp, color = AppColors.Muted)
                }
                if (spot.here) {
                    Text(
                        "Here", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AppColors.AccentText,
                        modifier = Modifier.clip(CircleShape).background(AppColors.Tonal).padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }
        Surface(
            onClick = onNewSection,
            shape = RoundedCornerShape(16.dp),
            color = AppColors.Surface,
            border = BorderStroke(1.dp, AppColors.Border),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("＋ New section…", fontWeight = FontWeight.Bold, color = AppColors.AccentText, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
        }
        Text(footnote, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
    }
}
