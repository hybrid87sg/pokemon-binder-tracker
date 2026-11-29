package com.hybrid87sg.bindertracker

import androidx.work.Data
import androidx.work.WorkInfo
import com.hybrid87sg.bindertracker.ui.components.DownloadStripState
import com.hybrid87sg.bindertracker.ui.components.downloadStripFor
import com.hybrid87sg.bindertracker.ui.components.hideKey
import com.hybrid87sg.bindertracker.update.BackgroundDownloads
import com.hybrid87sg.bindertracker.update.UpdateInfo
import com.hybrid87sg.bindertracker.update.UpdateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

/** Checks the strip above the tabs picks the right message. */
@RunWith(RobolectricTestRunner::class)
class DownloadStripTest {
    private val info = UpdateInfo(40, "0.2.33", "https://example.com/app.apk")

    private fun work(state: WorkInfo.State, progress: Float? = null) = WorkInfo(
        UUID.randomUUID(), state, emptySet(), Data.EMPTY,
        if (progress == null) Data.EMPTY else Data.Builder().putFloat(BackgroundDownloads.KEY_PROGRESS, progress).build(),
    )

    @Test fun nothingToShow() {
        assertNull(downloadStripFor(UpdateState(), null, null))
        assertNull(downloadStripFor(UpdateState(), null, work(WorkInfo.State.SUCCEEDED)))
    }

    @Test fun readyBeatsEverything() {
        val ready = UpdateState(available = info, readyPath = "/x.apk")
        assertEquals(DownloadStripState.UpdateReady("0.2.33"), downloadStripFor(ready, null, work(WorkInfo.State.RUNNING, 0.5f)))
    }

    @Test fun showsDownloadProgress() {
        val s = downloadStripFor(UpdateState(available = info), work(WorkInfo.State.RUNNING, 0.42f), null)
        assertEquals(DownloadStripState.UpdateDownloading("0.2.33", 0.42f), s)
    }

    @Test fun cardListWhileUpdateWaitsForWifi() {
        val update = UpdateState(available = info)
        assertEquals(DownloadStripState.CardList(0.1f), downloadStripFor(update, work(WorkInfo.State.ENQUEUED), work(WorkInfo.State.RUNNING, 0.1f)))
        assertEquals(DownloadStripState.UpdateWaiting("0.2.33", wifiOnly = true), downloadStripFor(update, work(WorkInfo.State.ENQUEUED), null))
    }

    @Test fun automaticOffOffersDownload() {
        val s = downloadStripFor(UpdateState(autoDownload = false, available = info), null, null)
        assertEquals(DownloadStripState.UpdateOut("0.2.33"), s)
    }

    @Test fun hideIgnoresPercentage() {
        assertEquals(
            DownloadStripState.UpdateDownloading("0.2.33", 0.1f).hideKey(),
            DownloadStripState.UpdateDownloading("0.2.33", 0.9f).hideKey(),
        )
    }
}
