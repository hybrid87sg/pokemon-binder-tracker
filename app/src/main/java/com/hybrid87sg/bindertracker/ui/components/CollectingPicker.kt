package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.data.ExpansionOption
import com.hybrid87sg.bindertracker.ui.theme.AppColors

/**
 * A panel for choosing which expansions a binder collects. Tap expansions to
 * tick them (as many as you like), then "Done".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectingSheet(
    expansions: List<ExpansionOption>,
    selected: List<String>,
    onDismiss: () -> Unit,
    onDone: (List<String>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // Kept in the order they were ticked, so the first one stays first on the Missing page.
    var picked by remember { mutableStateOf(selected) }
    var find by rememberSaveable { mutableStateOf("") }
    val text = find.trim()
    val shown = if (text.isEmpty()) expansions else expansions.filter {
        it.name.contains(text, ignoreCase = true) || it.seriesName.contains(text, ignoreCase = true)
    }
    val groups = shown.groupBy { it.seriesId }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = AppColors.Surface) {
        Column(Modifier.fillMaxHeight(0.9f).navigationBarsPadding()) {
            Column(Modifier.padding(start = 20.dp, end = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("What does this binder collect?", style = MaterialTheme.typography.titleLarge, color = AppColors.Ink)
                        Text(
                            if (picked.isEmpty()) "Tick one or more expansions" else "${picked.size} ticked",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppColors.Muted,
                        )
                    }
                    TextButton(onClick = { onDone(picked) }) { Text("Done", fontWeight = FontWeight.Bold, color = AppColors.AccentText) }
                }
                OutlinedTextField(
                    value = find,
                    onValueChange = { find = it },
                    label = { Text("Find an expansion") },
                    placeholder = { Text("e.g. 151") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = AppColors.Surface,
                        focusedContainerColor = AppColors.Surface,
                        unfocusedBorderColor = AppColors.BorderStrong,
                    ),
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                )
            }
            if (expansions.isEmpty()) {
                Text(
                    "The card list hasn't downloaded yet. Connect to the internet and open Search once, then try again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Muted,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
                groups.forEach { (seriesId, sets) ->
                    item(key = "series-$seriesId") {
                        Text(
                            sets.first().seriesName.ifEmpty { "Other" }.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = AppColors.Muted,
                            modifier = Modifier.padding(start = 12.dp, top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(sets, key = { "set-${it.id}" }) { set ->
                        val on = set.id in picked
                        Surface(
                            onClick = { picked = if (on) picked - set.id else picked + set.id },
                            shape = RoundedCornerShape(10.dp),
                            color = if (on) AppColors.Surface2 else AppColors.Surface,
                            modifier = Modifier.fillMaxWidth().semantics { role = Role.Checkbox; this.selected = on },
                        ) {
                            Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    set.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (on) FontWeight.SemiBold else null,
                                    color = if (on) AppColors.AccentText else AppColors.Ink,
                                    modifier = Modifier.weight(1f),
                                )
                                TickBox(on)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Collecting" as a dropdown: a box saying how many expansions are ticked that
 * opens, in place, into a search box and a list with tick boxes (as many as you
 * like). Ticks count straight away; tap the box again to close the list.
 */
@Composable
fun CollectingDropdown(
    expansions: List<ExpansionOption>,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var find by rememberSaveable { mutableStateOf("") }
    val shape = RoundedCornerShape(14.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            onClick = { open = !open },
            shape = shape,
            color = AppColors.Surface,
            border = androidx.compose.foundation.BorderStroke(1.5.dp, if (open) AppColors.AccentText else AppColors.BorderStrong),
            modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        ) {
            Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (selected.size) {
                        0 -> "Choose expansions"
                        1 -> "1 expansion ticked"
                        else -> "${selected.size} expansions ticked"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = AppColors.Ink,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.Icon(
                    androidx.compose.ui.res.painterResource(com.hybrid87sg.bindertracker.R.drawable.ic_expand_more),
                    contentDescription = null,
                    tint = AppColors.Muted,
                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = if (open) 180f else 0f },
                )
            }
        }
        if (open) {
            val text = find.trim()
            val shown = if (text.isEmpty()) expansions else expansions.filter {
                it.name.contains(text, ignoreCase = true) || it.seriesName.contains(text, ignoreCase = true)
            }
            Column(
                Modifier.fillMaxWidth().clip(shape).background(AppColors.Surface).border(1.dp, AppColors.Border, shape).padding(8.dp),
            ) {
                OutlinedTextField(
                    value = find,
                    onValueChange = { find = it },
                    placeholder = { Text("Search expansions") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = AppColors.Surface2,
                        focusedContainerColor = AppColors.Surface2,
                        unfocusedBorderColor = AppColors.Border,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                when {
                    expansions.isEmpty() -> Text(
                        "The card list hasn't downloaded yet. Connect to the internet and open Search once, then try again.",
                        style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.padding(12.dp),
                    )
                    shown.isEmpty() -> Text("No expansion matches", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted, modifier = Modifier.padding(12.dp))
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    shown.groupBy { it.seriesId }.forEach { (seriesId, sets) ->
                        item(key = "series-$seriesId") {
                            Text(
                                sets.first().seriesName.ifEmpty { "Other" }.uppercase(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.Muted,
                                modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp),
                            )
                        }
                        items(sets, key = { "set-${it.id}" }) { set ->
                            val on = set.id in selected
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    // Kept in the order they were ticked, so the first one stays first on the Missing page.
                                    .clickable { onChange(if (on) selected - set.id else selected + set.id) }
                                    .semantics { role = Role.Checkbox; this.selected = on }
                                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TickBox(on)
                                androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                                Text(
                                    set.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (on) FontWeight.SemiBold else null,
                                    color = if (on) AppColors.AccentText else AppColors.Ink,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A small rounded square that fills in with a tick when [on]. */
@Composable
fun TickBox(on: Boolean) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.size(22.dp).clip(shape)
            .background(if (on) AppColors.Accent else AppColors.Surface)
            .border(1.5.dp, if (on) AppColors.Accent else AppColors.BorderStrong, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (on) com.hybrid87sg.bindertracker.ui.components.SmallIcon(com.hybrid87sg.bindertracker.R.drawable.ic_check, AppColors.White, size = 16.dp)
    }
}
