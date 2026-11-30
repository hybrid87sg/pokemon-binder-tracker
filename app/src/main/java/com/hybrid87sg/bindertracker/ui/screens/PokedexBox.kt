package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hybrid87sg.bindertracker.pokedex.DexEntry
import com.hybrid87sg.bindertracker.pokedex.Pokedex
import com.hybrid87sg.bindertracker.pokedex.PokedexInfo
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import java.util.Locale

/** One Pokémon on the card, and how far we've got looking it up. */
data class DexSlot(val dexId: Int, val info: PokedexInfo? = null, val failed: Boolean = false)

/**
 * The Pokédex box on the card screen: species, types, a Pokédex entry,
 * height, weight, first game, region and the evolution line.
 * Unfolded it is always open; folded it is one line you tap to open.
 */
@Composable
fun PokedexBox(
    slot: DexSlot,
    // The line printed on the card, shown first.
    cardText: String?,
    alwaysOpen: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    ownedNames: Set<String>,
    onRetry: () -> Unit,
) {
    val shape = RoundedCornerShape(28.dp)
    val info = slot.info
    val expanded = alwaysOpen || open
    Column(
        // A soft accent-tinted panel (Material 3 Expressive), no outline.
        Modifier.fillMaxWidth().clip(shape).background(AppColors.Tonal).animateContentSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header: "#0025  Pokédex" (or the one-line summary when closed).
        Row(
            Modifier.fillMaxWidth().then(
                if (alwaysOpen) Modifier else Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Close Pokédex facts" else "Open Pokédex facts", onClick = onToggle),
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The Pokédex number in a "cookie" badge, one of the playful expressive shapes.
            Box(
                Modifier.size(48.dp).clip(com.hybrid87sg.bindertracker.ui.components.CookieShape).background(AppColors.Accent)
                    .semantics { contentDescription = "Pokédex number ${slot.dexId}" },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "#${slot.dexId}",
                    style = MaterialTheme.typography.labelMedium, color = AppColors.White, fontWeight = FontWeight.ExtraBold, maxLines = 1,
                )
            }
            val title = when {
                expanded || info == null -> "Pokédex"
                else -> listOfNotNull(info.genus, info.types.joinToString(" / ").ifEmpty { null }).joinToString(" · ").ifEmpty { info.name }
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = AppColors.OnTonal, modifier = Modifier.weight(1f), maxLines = 1)
            if (!alwaysOpen) {
                val turn by animateFloatAsState(if (open) 0f else -90f, label = "dexChevron")
                Box(Modifier.size(28.dp).clip(CircleShape).background(AppColors.Surface), contentAlignment = Alignment.Center) {
                    Text("⌄", color = AppColors.Accent, fontWeight = FontWeight.Bold, modifier = Modifier.rotate(turn))
                }
            }
        }
        if (!expanded) return@Column
        when {
            slot.failed -> Column {
                Text("Couldn't load Pokédex facts. Check your internet connection.", style = MaterialTheme.typography.bodyMedium, color = AppColors.Danger)
                TextButton(onClick = onRetry) { Text("Try again") }
            }
            info == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("  Looking it up…", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted)
            }
            else -> DexDetails(info, cardText, ownedNames)
        }
    }
}

@Composable
private fun DexDetails(info: PokedexInfo, cardText: String?, ownedNames: Set<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        info.genus?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            info.types.forEach { type ->
                val bg = typeColour(type)
                Pill(type, bg, if (bg.luminance() > 0.5f) Color(0xFF1D1A33) else Color.White)
            }
            when {
                info.mythical -> Pill("Mythical", AppColors.Surface, AppColors.Accent)
                info.legendary -> Pill("Legendary", AppColors.Surface, AppColors.Accent)
            }
        }

        // The card's own line first, then each game's, newest first. Tap for the next one.
        val entries = buildList {
            cardText?.let { add(DexEntry(Pokedex.cleanText(it), "Pokémon card text")) }
            info.entries.filter { e -> cardText == null || !e.text.equals(Pokedex.cleanText(cardText), ignoreCase = true) }.forEach { add(it) }
        }
        if (entries.isNotEmpty()) {
            var shown by rememberSaveable(info.dexId) { mutableIntStateOf(0) }
            val entry = entries[shown % entries.size]
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).then(
                    if (entries.size > 1) Modifier.clickable(onClickLabel = "Show another Pokédex entry") { shown++ } else Modifier,
                ),
            ) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(AppColors.BorderStrong))
                Column(Modifier.padding(start = 12.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.text, style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink)
                    Text(
                        entry.source + if (entries.size > 1) " · tap for another" else "",
                        style = MaterialTheme.typography.bodySmall, color = AppColors.Muted,
                    )
                }
            }
        }

        val facts = listOfNotNull(
            info.heightM?.let { "Height" to String.format(Locale.US, "%.1f m", it) },
            info.weightKg?.let { "Weight" to String.format(Locale.US, "%.1f kg", it) },
            info.firstGame?.let { "First game" to it },
            info.region?.let { "Region" to it },
        )
        facts.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(AppColors.Surface).padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(label.uppercase(Locale.ROOT), fontSize = 11.sp, letterSpacing = 0.5.sp, color = AppColors.Muted)
                        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AppColors.Ink)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }

        if (info.evolution.flatten().size > 1) {
            val owned = Pokedex.ownedSlugs(info.evolution.flatten(), ownedNames)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("EVOLUTION LINE", fontSize = 11.sp, letterSpacing = 0.5.sp, fontWeight = FontWeight.SemiBold, color = AppColors.Muted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    info.evolution.forEachIndexed { i, stage ->
                        if (i > 0) Text("›", color = AppColors.Muted)
                        stage.forEach { mon ->
                            val me = mon.slug == info.slug
                            val has = mon.slug in owned
                            Pill(
                                mon.name + if (has) "  ✓" else "",
                                if (me) AppColors.Accent else AppColors.Surface,
                                when {
                                    me -> Color.White
                                    has -> AppColors.SuccessText
                                    else -> AppColors.Ink
                                },
                                bold = me || has,
                            )
                        }
                    }
                }
                if (owned.isNotEmpty()) {
                    Text("✓ = in your binders", style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                }
            }
        }
    }
}

@Composable
private fun Pill(text: String, background: Color, content: Color, bold: Boolean = true) {
    Text(
        text,
        color = content,
        fontSize = 12.sp,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(percent = 50)).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** The usual colour for each game type. */
private fun typeColour(type: String): Color = when (type.lowercase(Locale.ROOT)) {
    "normal" -> Color(0xFFA8A77A)
    "fire" -> Color(0xFFEE8130)
    "water" -> Color(0xFF6390F0)
    "electric" -> Color(0xFFF7D02C)
    "grass" -> Color(0xFF7AC74C)
    "ice" -> Color(0xFF96D9D6)
    "fighting" -> Color(0xFFC22E28)
    "poison" -> Color(0xFFA33EA1)
    "ground" -> Color(0xFFE2BF65)
    "flying" -> Color(0xFFA98FF3)
    "psychic" -> Color(0xFFF95587)
    "bug" -> Color(0xFFA6B91A)
    "rock" -> Color(0xFFB6A136)
    "ghost" -> Color(0xFF735797)
    "dragon" -> Color(0xFF6F35FC)
    "dark" -> Color(0xFF705746)
    "steel" -> Color(0xFFB7B7CE)
    "fairy" -> Color(0xFFD685AD)
    else -> Color(0xFF8A82B8)
}
