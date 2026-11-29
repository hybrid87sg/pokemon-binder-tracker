package com.hybrid87sg.bindertracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import com.hybrid87sg.bindertracker.R
import com.hybrid87sg.bindertracker.ui.theme.AppColors
import com.hybrid87sg.bindertracker.update.BackgroundDownloads
import com.hybrid87sg.bindertracker.update.UpdateState

/** What the small strip above the tab bar is showing. */
sealed interface DownloadStripState {
    /** The new version has downloaded: one tap to install. */
    data class UpdateReady(val version: String) : DownloadStripState
    /** The new version is downloading. [progress] 0.0 to 1.0, or null before it starts. */
    data class UpdateDownloading(val version: String, val progress: Float?) : DownloadStripState
    /** Waiting to download (for Wi-Fi, or to try again after the internet dropped). */
    data class UpdateWaiting(val version: String, val wifiOnly: Boolean) : DownloadStripState
    /** Download updates automatically is off: tap to download. */
    data class UpdateOut(val version: String) : DownloadStripState
    /** The card list is downloading again. */
    data class CardList(val progress: Float?) : DownloadStripState
}

/** Same key = same message, so Hide keeps it hidden while only the percentage changes. */
fun DownloadStripState.hideKey(): DownloadStripState = when (this) {
    is DownloadStripState.UpdateDownloading -> copy(progress = null)
    is DownloadStripState.CardList -> DownloadStripState.CardList(null)
    else -> this
}

/** Picks the most useful thing to show. Ready beats downloading beats the card list beats waiting. */
fun downloadStripFor(update: UpdateState, updateWork: WorkInfo?, cardWork: WorkInfo?): DownloadStripState? {
    val version = update.available?.versionName
    val progress = { w: WorkInfo -> w.progress.getFloat(BackgroundDownloads.KEY_PROGRESS, -1f).takeIf { it >= 0f } }
    return when {
        version != null && update.ready -> DownloadStripState.UpdateReady(version)
        version != null && updateWork?.state == WorkInfo.State.RUNNING ->
            DownloadStripState.UpdateDownloading(version, progress(updateWork))
        cardWork?.state == WorkInfo.State.RUNNING -> DownloadStripState.CardList(progress(cardWork))
        version != null && updateWork?.state == WorkInfo.State.ENQUEUED ->
            DownloadStripState.UpdateWaiting(version, wifiOnly = !update.useMobileData)
        version != null && !update.autoDownload && updateWork?.state != WorkInfo.State.RUNNING ->
            DownloadStripState.UpdateOut(version)
        else -> null
    }
}

/**
 * A small card floating just above the tab bar: "Downloading update 42%",
 * "Update ready · Install", or "Updating card list". You can keep using
 * the app underneath; Hide tucks it away (the download carries on).
 */
@Composable
fun DownloadStrip(
    state: DownloadStripState,
    onInstall: () -> Unit,
    onDownloadNow: () -> Unit,
    onHide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title: String
    val detail: String
    var progress: Float? = null
    var showBar = false
    var action: Pair<String, () -> Unit>? = null
    var icon = R.drawable.ic_download
    when (state) {
        is DownloadStripState.UpdateReady -> {
            title = "Update ${state.version} is ready"
            detail = "Takes a few seconds. Your binders stay as they are."
            action = "Install" to onInstall
            icon = R.drawable.ic_check
        }
        is DownloadStripState.UpdateDownloading -> {
            title = "Downloading update ${state.version}"
            detail = (state.progress?.let { "${(it * 100).toInt()}% · " } ?: "") + "keep using the app"
            progress = state.progress
            showBar = true
        }
        is DownloadStripState.UpdateWaiting -> {
            title = "Update ${state.version} is waiting"
            detail = if (state.wifiOnly) "Downloads when you're on Wi-Fi" else "Tries again in a moment"
            action = "Download now" to onDownloadNow
        }
        is DownloadStripState.UpdateOut -> {
            title = "Update ${state.version} is out"
            detail = "Download it now, or turn on automatic downloads in Me"
            action = "Download" to onDownloadNow
        }
        is DownloadStripState.CardList -> {
            title = "Updating card list"
            detail = (state.progress?.let { "${(it * 100).toInt()}% · " } ?: "") + "search still works"
            progress = state.progress
            showBar = true
            icon = R.drawable.ic_search
        }
    }
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = AppColors.Shadow, spotColor = AppColors.Shadow)
            .clip(shape)
            .background(AppColors.Surface)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(AppColors.Tonal), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), contentDescription = null, tint = AppColors.OnTonal, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showBar) {
                val bar = Modifier.fillMaxWidth().padding(top = 4.dp)
                val p = progress
                if (p != null) LinearProgressIndicator(progress = { p }, modifier = bar, color = AppColors.Accent, trackColor = AppColors.Tonal)
                else LinearProgressIndicator(modifier = bar, color = AppColors.Accent, trackColor = AppColors.Tonal)
            }
        }
        action?.let { (label, onClick) ->
            TextButton(onClick = onClick) { Text(label, color = AppColors.AccentText, fontWeight = FontWeight.SemiBold) }
        }
        IconButton(onClick = onHide) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = "Hide", tint = AppColors.Muted, modifier = Modifier.size(18.dp))
        }
    }
}
