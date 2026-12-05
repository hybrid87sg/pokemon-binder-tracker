package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.ui.components.CardImage
import com.hybrid87sg.bindertracker.ui.components.SmallIcon
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.ui.theme.AppShapes
import java.text.Normalizer

/**
 * Search inside one binder: by name ("char") or number ("25", "#025").
 * Kept apart from the screen so it can be tested.
 */
object BinderSearchLogic {
    /** Lower case, without accents (so "pokemon" finds "Pokémon"), and without a leading "#". */
    fun clean(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase()
            .removePrefix("#")
            .trim()

    /** The number a card's printed number starts with: "025" and "25/165" are both 25. */
    private fun leadingNumber(number: String): Int? =
        Regex("^0*(\\d+)").find(number.trim())?.groupValues?.get(1)?.toIntOrNull()

    fun matches(item: FilterLogic.Item, query: String): Boolean {
        val q = clean(query)
        if (q.isEmpty()) return true
        // Just digits: the card number (25 finds 025 and 25/165, not 125).
        if (q.all { it.isDigit() }) return leadingNumber(item.number) == q.toIntOrNull()
        return clean(item.name).contains(q) || clean(item.number) == q
    }

    /** What to show: in page order, with or without the grey missing cards. */
    fun results(items: List<FilterLogic.Item>, query: String, includeMissing: Boolean): List<FilterLogic.Item> =
        items.filter { (includeMissing || it.owned) && matches(it, query) }
}

/**
 * The binder's own search (the round magnifying glass by "?"). Lists the cards in
 * this binder that match, each with its page and pocket. Tapping one closes the
 * search and turns the binder to that page, where the pocket glows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BinderSearchSheet(
    binderName: String,
    items: List<FilterLogic.Item>,
    pageNumberOf: (String) -> Int,
    // Only a binder collecting an expansion has grey missing cards to include.
    hasMissing: Boolean,
    onDismiss: () -> Unit,
    onPick: (FilterLogic.Item) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var includeMissing by rememberSaveable { mutableStateOf(true) }
    val found = remember(items, query, includeMissing) { BinderSearchLogic.results(items, query, includeMissing) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Paper,
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.92f).imePadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search $binderName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                shape = AppShapes.Pill,
                leadingIcon = { SmallIcon(R.drawable.ic_search, AppColors.Muted, size = 22.dp) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Clear search") { query = "" },
                            contentAlignment = Alignment.Center,
                        ) { SmallIcon(R.drawable.ic_close, AppColors.Muted, size = 20.dp) }
                    }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = AppColors.Tonal,
                    focusedContainerColor = AppColors.Surface,
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = AppColors.AccentText,
                ),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).focusRequester(focus),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${found.size} card${if (found.size == 1) "" else "s"} in this binder",
                    style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.weight(1f),
                )
                if (hasMissing) {
                    Text(
                        "Include missing cards",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (includeMissing) AppColors.White else AppColors.Ink,
                        maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp))
                            .background(if (includeMissing) AppColors.Accent else AppColors.Group)
                            .toggleable(value = includeMissing, role = Role.Checkbox, onValueChange = { includeMissing = it })
                            .heightIn(min = 40.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }
            if (found.isEmpty()) {
                Text(
                    if (query.isBlank()) "No cards in this binder yet." else "No card called \"${query.trim()}\" in this binder.",
                    style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                )
            } else {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(found, key = { "${it.pageId}/${it.position}" }) { item ->
                        ResultRow(item, pageNumberOf(item.pageId)) { onPick(item) }
                    }
                    item { Box(Modifier.size(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ResultRow(item: FilterLogic.Item, pageNumber: Int, onClick: () -> Unit) {
    val where = "Page $pageNumber · pocket ${item.position + 1}"
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(AppColors.Surface)
            .clickable(onClickLabel = "Show in binder", onClick = onClick)
            .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CardImage(
            item.thumb,
            contentDescription = null,
            modifier = Modifier.width(40.dp),
            cardId = item.cardId,
            grey = !item.owned,
        )
        Column(Modifier.weight(1f)) {
            Text(item.name, fontWeight = FontWeight.SemiBold, color = AppColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(item.number.takeIf { it.isNotBlank() }?.let { "#$it" }, item.setName.ifBlank { null }).filterNotNull().joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            if (item.owned) where else "Missing · $where",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (item.owned) AppColors.AccentText else AppColors.Muted,
            maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(AppColors.Tonal).padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}
