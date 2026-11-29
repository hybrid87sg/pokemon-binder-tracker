package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.data.Checklist
import com.hybrid87sg.bindertracker.data.ExpansionOption
import com.hybrid87sg.bindertracker.data.SearchFilter
import com.hybrid87sg.bindertracker.data.SearchFilterCounts
import com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance
import com.hybrid87sg.bindertracker.ui.components.SmallIcon
import com.hybrid87sg.bindertracker.ui.theme.AppColors

/** How a picked value reads in "Your filters": "Paldea Evolved", "All of Scarlet & Violet", "Pokémon". */
internal fun searchFilterValueName(s: SearchFilter.Section, v: String, expansions: List<ExpansionOption>): String = when (s) {
    SearchFilter.Section.Expansion -> when {
        v.startsWith("set:") -> v.removePrefix("set:").let { id -> expansions.firstOrNull { it.id == id }?.name ?: id }
        else -> v.removePrefix("series:").let { id -> "All of " + (expansions.firstOrNull { it.seriesId == id }?.seriesName ?: id) }
    }
    SearchFilter.Section.Kind -> SearchFilter.kindLabel(v)
    else -> v
}

/** The floating Filter button on the Search tab: bottom right, just above the tab bar. */
@Composable
internal fun BoxScope.SearchFilterFab(count: Int, open: Boolean, onClick: () -> Unit) {
    Box(Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = LocalTabBarClearance.current + 12.dp)) {
        FilterIconButton(count, open, onClick = onClick)
    }
}

/**
 * The Search tab's Filter menu. Looks and works like the binder page's
 * Filter menu: quick picks, lists to tick, "Your filters" when reopened, and
 * a button saying how many cards you'll get. Rises from the Filter button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoxScope.SearchFilterMenu(
    visible: Boolean,
    filter: SearchFilter,
    onChange: (SearchFilter) -> Unit,
    onClose: () -> Unit,
    counts: SearchFilterCounts,
    expansions: List<ExpansionOption>,
) {
    val neon = BatchNeon
    // The screen darkens a little behind the menu; a tap there closes it.
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.matchParentSize()) {
        Box(
            Modifier.fillMaxSize().background(Color(0x66080418))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
    }
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.66f).dp
    AnimatedVisibility(
        visible,
        enter = fadeIn() + scaleIn(initialScale = 0.92f, transformOrigin = TransformOrigin(1f, 1f)),
        exit = fadeOut() + scaleOut(targetScale = 0.95f, transformOrigin = TransformOrigin(1f, 1f)),
        // Just above the Filter button, lined up with its right edge.
        modifier = Modifier.align(Alignment.BottomEnd).statusBarsPadding()
            .padding(bottom = LocalTabBarClearance.current + 84.dp, start = 8.dp, end = 8.dp, top = 8.dp).widthIn(max = 520.dp),
    ) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(max = maxHeight)
                .shadow(18.dp, shape).clip(shape).background(AppColors.Surface)
                .border(1.dp, AppColors.Border, shape)
                // Taps inside the menu shouldn't reach the list underneath.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", style = MaterialTheme.typography.titleLarge, color = AppColors.Ink, modifier = Modifier.weight(1f))
                if (filter.active) {
                    Text(
                        "Clear all", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onChange(SearchFilter()) }.padding(8.dp),
                    )
                }
            }
            val open = remember { mutableStateMapOf<SearchFilter.Section, Boolean>() }
            // Opened with filters on: just "Your filters" (+ Add another filter for the full list).
            var adding by remember { mutableStateOf(false) }
            LaunchedEffect(visible) { if (visible) adding = false }
            val tick: (SearchFilter) -> Unit = { adding = true; onChange(it) }
            var findExpansion by remember { mutableStateOf("") }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                if (filter.active && !adding) {
                    SmallLabel("Your filters")
                    val picked = filter.quick.map { q -> Triple<String, String, () -> Unit>("Quick pick", q.label) { onChange(filter.toggle(q)) } } +
                        filter.picks.flatMap { (s, vs) ->
                            vs.map { v -> Triple<String, String, () -> Unit>(s.title, searchFilterValueName(s, v, expansions)) { onChange(filter.toggle(s, v)) } }
                        }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        picked.forEach { (title, value, remove) -> PickedRow(title, value, remove) }
                    }
                    Box(
                        Modifier.padding(top = 8.dp, bottom = 10.dp).fillMaxWidth().heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.5.dp, AppColors.AccentText.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { adding = true },
                        contentAlignment = Alignment.Center,
                    ) { Text("+ Add another filter", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = AppColors.AccentText) }
                } else {
                    if (filter.active) {
                        Text(
                            "‹ Back to your filters", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = AppColors.AccentText,
                            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { adding = false }.padding(vertical = 6.dp),
                        )
                    }
                    SmallLabel("Quick picks")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        SearchFilter.Quick.entries.forEach { q ->
                            val on = q in filter.quick
                            Row(
                                Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50))
                                    .background(if (on) neon else AppColors.Surface)
                                    .border(1.5.dp, if (on) neon else AppColors.Border, RoundedCornerShape(50))
                                    .clickable(role = Role.Checkbox) { tick(filter.toggle(q)) }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(q.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) OnNeon else AppColors.Ink)
                                counts.quick[q]?.let { Text("%,d".format(it), fontSize = 11.sp, color = if (on) OnNeon.copy(alpha = 0.7f) else AppColors.Muted) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SearchFilter.Section.entries.forEach { s ->
                        val picked = filter.picked(s)
                        val isOpen = open[s] == true
                        Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Border))
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { open[s] = !isOpen }.padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(s.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Ink)
                            Spacer(Modifier.weight(1f))
                            Text(
                                if (picked.isEmpty()) "Any" else picked.joinToString(", ") { searchFilterValueName(s, it, expansions) },
                                fontSize = 13.sp,
                                fontWeight = if (picked.isEmpty()) FontWeight.Normal else FontWeight.SemiBold,
                                color = if (picked.isEmpty()) AppColors.Muted else AppColors.AccentText,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp).padding(end = 6.dp),
                            )
                            SmallIcon(com.hybrid87sg.bindertracker.R.drawable.ic_chevron_right, AppColors.Muted, Modifier.rotate(if (isOpen) 90f else 0f))
                        }
                        if (isOpen) {
                            val found = counts.options[s].orEmpty()
                            Column(Modifier.padding(bottom = 10.dp)) {
                                when (s) {
                                    SearchFilter.Section.Expansion -> ExpansionChoices(expansions, found, picked, findExpansion, { findExpansion = it }) { tick(filter.toggle(s, it)) }
                                    SearchFilter.Section.Type ->
                                        if (found.isEmpty() && picked.isEmpty()) NoDetailsYet()
                                        else TypePicker(found.keys, picked) { tick(filter.toggle(s, it)) }
                                    SearchFilter.Section.Kind -> {
                                        val kinds = listOf("Pokemon", "Trainer", "Energy").filter { it in found || it in picked }
                                        if (kinds.isEmpty()) NoDetailsYet()
                                        kinds.forEach { k -> TickRow(SearchFilter.kindLabel(k), found[k] ?: 0, k in picked) { tick(filter.toggle(s, k)) } }
                                    }
                                    SearchFilter.Section.Rarity -> {
                                        val rarities = (found.keys + picked).sortedBy(Checklist::rarityRank)
                                        if (rarities.isEmpty()) Text("No rarities to pick.", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 4.dp))
                                        rarities.forEach { r -> TickRow(r, found[r] ?: 0, r in picked) { tick(filter.toggle(s, r)) } }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(AppColors.Border))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                val n = counts.total
                Text(
                    if (filter.active) "%,d card%s match%s".format(n, if (n == 1) "" else "s", if (n == 1) "es" else "") else "No filters yet",
                    fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.weight(1f),
                )
                Text(
                    if (filter.active) "Show %,d".format(n) else "Close",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold, color = OnNeon,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(neon)
                        .clickable(role = Role.Button, onClick = onClose)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Shown when the card list on the phone was downloaded before types were added. */
@Composable
private fun NoDetailsYet() {
    Text(
        "Not in your card list yet. Tap Update at the bottom of Search to download it.",
        fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun PickedRow(title: String, value: String, remove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppColors.Surface2)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 11.sp, color = AppColors.Muted)
            Text(value, fontSize = 14.sp, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClick = remove)
                .semantics { contentDescription = "Remove $value" },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(28.dp).clip(CircleShape).background(AppColors.Surface), contentAlignment = Alignment.Center) {
                SmallIcon(com.hybrid87sg.bindertracker.R.drawable.ic_close, AppColors.Ink, size = 16.dp)
            }
        }
    }
}

@Composable
private fun TickRow(label: String, n: Int, checked: Boolean, bold: Boolean = false, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Checkbox, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(checkedColor = AppColors.Accent, uncheckedColor = AppColors.BorderStrong),
        )
        Text(
            label, fontSize = 14.sp, color = AppColors.Ink, fontWeight = if (bold) FontWeight.SemiBold else null,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text("%,d".format(n), fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.padding(end = 6.dp))
    }
}

/**
 * Every expansion that has matching cards, newest first under its series.
 * The series row ticks the whole series. A find box narrows the list.
 */
@Composable
private fun ExpansionChoices(
    expansions: List<ExpansionOption>,
    found: Map<String, Int>,
    picked: Set<String>,
    find: String,
    onFind: (String) -> Unit,
    onToggle: (String) -> Unit,
) {
    val text = find.trim()
    val shown = expansions.filter { e ->
        (found.containsKey(e.id) || "set:${e.id}" in picked) &&
            (text.isEmpty() || e.name.contains(text, ignoreCase = true) || e.seriesName.contains(text, ignoreCase = true))
    }
    if (expansions.size > 8) SearchBox(find, "Find an expansion", onFind)
    if (shown.isEmpty()) {
        Text(
            if (text.isEmpty()) "No expansion has matching cards." else "No expansion matches \"$text\".",
            fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 4.dp),
        )
    }
    // The list is already newest first with each series together, so this keeps that order.
    shown.groupBy { it.seriesId }.forEach { (seriesId, sets) ->
        val seriesName = sets.first().seriesName.ifEmpty { "Other" }
        if (seriesId.isNotEmpty()) {
            TickRow("All of $seriesName", sets.sumOf { found[it.id] ?: 0 }, "series:$seriesId" in picked, bold = true) { onToggle("series:$seriesId") }
        } else {
            Text(seriesName.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
        }
        Column(Modifier.padding(start = if (seriesId.isNotEmpty()) 16.dp else 0.dp)) {
            sets.forEach { e -> TickRow(e.name, found[e.id] ?: 0, "set:${e.id}" in picked) { onToggle("set:${e.id}") } }
        }
    }
}
