package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.data.BinderMissing
import com.hybrid87sg.bindertracker.data.Checklist
import com.hybrid87sg.bindertracker.ui.components.holoBrush
import com.hybrid87sg.bindertracker.ui.components.openingMoment
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.ui.theme.appBackground

/**
 * The Missing tab: the Missing cards lists of every collecting binder in
 * one place. Chips at the top narrow it to one binder. Tap a card to see it
 * (and put it in); tap "Open list" for that binder's full Missing cards page.
 */
@Composable
fun MissingTabScreen(
    binders: List<BinderMissing>,
    onOpenCard: (binder: BinderMissing, index: Int) -> Unit,
    onOpenList: (binderId: String) -> Unit,
) {
    // Which binder the chips show: null = all of them. Remembered by ID so it survives rotating.
    var onlyId by rememberSaveable { mutableStateOf<String?>(null) }
    val shown = binders.filter { onlyId == null || it.binder.id == onlyId }
    val config = LocalConfiguration.current
    val unfolded = config.screenWidthDp >= 600 && config.screenHeightDp >= 480
    val grid = rememberLazyGridState()
    val opening = openingMoment()

    Column(Modifier.fillMaxSize().appBackground().statusBarsPadding()) {
        // 2026-12 tidy: the title on its own (no eyebrow), the same size as the other tabs.
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 56.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Missing", style = MaterialTheme.typography.headlineLarge, color = AppColors.Ink)
            // One line that sums up everything still to find.
            if (binders.isNotEmpty()) {
                val toGo = binders.sumOf { it.progress.missing }
                Text(
                    if (toGo == 0) "Every binder is complete!"
                    else "$toGo ${if (toGo == 1) "card" else "cards"} to go across ${binders.size} ${if (binders.size == 1) "binder" else "binders"}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                    color = AppColors.Muted,
                )
            }
        }
        if (binders.isEmpty()) {
            Text(
                "None of your binders is collecting an expansion yet. Open a binder, tap Missing cards and choose the expansion it collects. Its missing cards then show up here.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.Muted,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            return@Column
        }
        if (binders.size > 1) {
            // Which binder to show, as one soft dropdown pill (2026-12 tidy).
            BinderPicker(
                names = listOf("All binders") + binders.map { it.binder.name },
                selected = if (onlyId == null) 0 else binders.indexOfFirst { it.binder.id == onlyId } + 1,
                onSelect = { i -> onlyId = if (i == 0) null else binders[i - 1].binder.id },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
            )
        }
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(if (unfolded) 6 else 3),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp + com.hybrid87sg.bindertracker.ui.components.LocalTabBarClearance.current),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            shown.forEach { b ->
                item(key = "head-${b.binder.id}", span = { GridItemSpan(maxLineSpan) }) {
                    BinderHeading(b) { onOpenList(b.binder.id) }
                }
                if (b.entries.isEmpty()) {
                    item(key = "done-${b.binder.id}", span = { GridItemSpan(maxLineSpan) }) {
                        Text("Complete! Nothing missing.", fontWeight = FontWeight.SemiBold, color = AppColors.SuccessText)
                    }
                }
                items(b.entries, key = { "${b.binder.id}/${it.card.id}" }, contentType = { "card" }) { e: Checklist.Entry ->
                    Tile(e, pop = opening, index = b.entries.indexOf(e), columns = if (unfolded) 6 else 3) { onOpenCard(b, b.entries.indexOf(e)) }
                }
            }
        }
    }
}

@Composable
private fun BinderHeading(b: BinderMissing, onOpenList: () -> Unit) {
    val have = b.progress.total - b.progress.missing
    val percent = (b.progress.fraction * 100).toInt()
    // A white summary card (2026-12 tidy): binder colour dot, name, counts, one foil bar and the
    // percent. Tap anywhere for the full list.
    Column(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp)
            .clip(com.hybrid87sg.bindertracker.ui.theme.AppShapes.Large).background(AppColors.Surface)
            .clickable(onClickLabel = "Open the full list", onClick = onOpenList)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ringColour(com.hybrid87sg.bindertracker.ui.components.colorFromHex(b.binder.colorHex))))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(b.binder.name, style = MaterialTheme.typography.titleMedium, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("$have of ${b.progress.total} · ${b.progress.missing} to go", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.Muted)
            }
            androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(com.hybrid87sg.bindertracker.R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = AppColors.Muted,
                modifier = Modifier.size(20.dp),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.hybrid87sg.bindertracker.ui.components.HoloBar(b.progress.fraction, Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            Text("$percent%", style = MaterialTheme.typography.labelMedium, color = AppColors.Ink)
        }
    }
}

/** "Fire team ▾": a soft tinted pill that opens a menu of the binders. */
@Composable
private fun BinderPicker(names: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var open by androidx.compose.runtime.remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.clip(com.hybrid87sg.bindertracker.ui.theme.AppShapes.Pill).background(AppColors.Surface2)
                .clickable(onClickLabel = "Choose a binder") { open = true }
                .heightIn(min = 40.dp)
                .padding(start = 16.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(names.getOrElse(selected) { names.first() }, style = MaterialTheme.typography.labelMedium, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(4.dp))
            androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(com.hybrid87sg.bindertracker.R.drawable.ic_expand_more),
                contentDescription = null,
                tint = AppColors.Muted,
                modifier = Modifier.size(20.dp),
            )
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            names.forEachIndexed { i, name ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(name, style = MaterialTheme.typography.bodyLarge, color = if (i == selected) AppColors.AccentText else AppColors.Ink) },
                    onClick = { open = false; onSelect(i) },
                )
            }
        }
    }
}

/** The binder's colour for its ring, nudged lighter in dark mode (or darker in light mode) if it would vanish. */
private fun ringColour(c: Color): Color {
    val lum = c.luminance()
    return when {
        AppColors.isDark && lum < 0.08f -> androidx.compose.ui.graphics.lerp(c, Color.White, 0.45f)
        !AppColors.isDark && lum > 0.75f -> androidx.compose.ui.graphics.lerp(c, Color.Black, 0.35f)
        else -> c
    }
}
