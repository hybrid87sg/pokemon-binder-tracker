package com.hybrid87sg.bindertracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hybrid87sg.bindertracker.ui.components.PrimaryButton
import com.hybrid87sg.bindertracker.ui.components.TonalButton
import com.hybrid87sg.bindertracker.ui.theme.AppColors

// Scanning: how many scans in a row can fail before the help box asks about adding the card manually (Ril, 2026-12-17).
const val SCAN_TRIES = 3

private val TroubleTips = listOf(
    "Move closer so the card fills the frame",
    "Tilt it away from lights to stop glare",
    "Take it out of a shiny sleeve if you can",
    "Lay it on a plain, dark surface",
)

/**
 * The help box after [SCAN_TRIES] failed scans in a row (Scan tab, pocket and
 * Missing card scanning): tips, then "add this card manually instead?".
 * Closing it any way other than "Yes" keeps scanning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTroubleSheet(onManual: () -> Unit, onKeepScanning: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onKeepScanning,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppColors.Paper,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Can't read this card", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AppColors.Ink)
            Text("$SCAN_TRIES scans in a row didn't work. These usually help:", style = MaterialTheme.typography.bodyMedium, color = AppColors.Muted)
            TroubleTips.forEachIndexed { i, tip ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(28.dp).background(AppColors.Surface, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AppColors.Ink)
                    }
                    Text(tip, style = MaterialTheme.typography.bodyMedium, color = AppColors.Ink)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("Do you want to add this card manually instead?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = AppColors.Ink)
            PrimaryButton("Yes, add it manually", onClick = onManual, icon = com.hybrid87sg.bindertracker.R.drawable.ic_search)
            TonalButton("Keep scanning", onClick = onKeepScanning)
        }
    }
}
