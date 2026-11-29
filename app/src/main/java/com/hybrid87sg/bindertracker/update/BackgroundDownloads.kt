package com.hybrid87sg.bindertracker.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.hybrid87sg.bindertracker.data.AppDatabase
import com.hybrid87sg.bindertracker.data.CardIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

/**
 * Downloads that carry on when the app is closed, using WorkManager
 * (Android's built-in helper for jobs like this):
 * - the app update: checked every few hours, downloaded on Wi-Fi (or on
 *   mobile data, if allowed), then "Update ready to install".
 * - the card list: refreshed weekly, or when the app changes how it's stored.
 *
 * Android still asks you to confirm before installing, because only app
 * stores may update apps silently.
 */
object BackgroundDownloads {
    private const val CHECK_EVERY_FEW_HOURS = "update-check"
    private const val UPDATE_DOWNLOAD = "update-download"
    private const val CARD_LIST = "card-list"
    private const val CARD_LIST_DAILY = "card-list-daily"

    const val KEY_PROGRESS = "progress"
    const val KEY_FORCE = "force"

    /** Sets up the repeating checks. Called each time the app starts; does nothing if they're already set. */
    fun schedule(context: Context) {
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(
            CHECK_EVERY_FEW_HOURS, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(network(anyNetwork = true))
                .build(),
        )
        work.enqueueUniquePeriodicWork(
            CARD_LIST_DAILY, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<CardListWorker>(1, TimeUnit.DAYS)
                .setConstraints(network(anyNetwork = UpdateStore.load(context).useMobileData))
                .build(),
        )
    }

    /**
     * Downloads the update GitHub has. [anyNetwork] = you tapped Download, so
     * don't wait for Wi-Fi. Otherwise it waits for Wi-Fi unless mobile data is allowed.
     */
    fun downloadUpdate(context: Context, anyNetwork: Boolean = false, restart: Boolean = anyNetwork) {
        val any = anyNetwork || UpdateStore.load(context).useMobileData
        WorkManager.getInstance(context).enqueueUniqueWork(
            UPDATE_DOWNLOAD,
            if (restart) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
                .setConstraints(network(any))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build(),
        )
    }

    /**
     * Gets the card list again if it's due (or always, with [force]).
     * With no card list on the phone yet, or [force], it uses any connection;
     * otherwise it follows the mobile data switch, while the old list keeps working.
     */
    fun refreshCardList(context: Context, force: Boolean, hasCards: Boolean) {
        val any = force || !hasCards || UpdateStore.load(context).useMobileData
        WorkManager.getInstance(context).enqueueUniqueWork(
            CARD_LIST,
            if (force) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<CardListWorker>()
                .setConstraints(network(any))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .setInputData(workDataOf(KEY_FORCE to force))
                .build(),
        )
    }

    /** The switches changed: waiting downloads follow the new Wi-Fi rule. */
    fun settingsChanged(context: Context) {
        val s = UpdateStore.load(context)
        if (s.autoDownload && s.available != null && !s.ready) downloadUpdate(context, restart = true)
        if (!s.autoDownload) WorkManager.getInstance(context).cancelUniqueWork(UPDATE_DOWNLOAD)
        schedule(context)
    }

    fun updateDownload(context: Context): Flow<WorkInfo?> = latest(context, UPDATE_DOWNLOAD)
    fun cardList(context: Context): Flow<WorkInfo?> = latest(context, CARD_LIST)

    private fun latest(context: Context, name: String): Flow<WorkInfo?> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(name).map { it.lastOrNull() }

    private fun network(anyNetwork: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (anyNetwork) NetworkType.CONNECTED else NetworkType.UNMETERED)
        .build()
}

/**
 * Asks GitHub whether a newer version exists. If so it remembers it, then
 * either starts the download (Download updates automatically on) or tells you
 * it's out. Shared by the app (each time it opens) and the 6-hourly check.
 * Throws if GitHub can't be reached.
 */
object UpdateCheck {
    suspend fun run(context: Context): UpdateInfo? {
        val app = context.applicationContext
        val info = Updater(app).findNewerVersion()
        UpdateStore.setAvailable(app, info)
        if (info == null) {
            Notices.cancel(app, Notices.ID_UPDATE)
            return null
        }
        val state = UpdateStore.load(app)
        when {
            UpdateStore.readyFile(app) != null ->
                if (UpdateStore.firstNotice(app, "ready", info.versionCode)) Notices.updateReady(app, info)
            state.autoDownload -> BackgroundDownloads.downloadUpdate(app)
            UpdateStore.firstNotice(app, "out", info.versionCode) -> Notices.updateAvailable(app, info)
        }
        return info
    }
}

class UpdateCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        try { UpdateCheck.run(applicationContext); Result.success() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { Result.retry() }
}

/** Downloads the new app file, carrying on from where it stopped if it was interrupted. */
class UpdateDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val info = UpdateStore.load(app).available ?: return Result.success()
        var done = false
        try {
            if (UpdateStore.readyFile(app) == null) {
                setProgress(workDataOf(BackgroundDownloads.KEY_PROGRESS to 0f))
                Notices.downloadingUpdate(app, info.versionName, null)
                val file = Updater(app).download(info) { p ->
                    setProgress(workDataOf(BackgroundDownloads.KEY_PROGRESS to p))
                    Notices.downloadingUpdate(app, info.versionName, p)
                }
                UpdateStore.setReady(app, info, file)
            }
            done = true
            Notices.cancel(app, Notices.ID_UPDATE)
            if (UpdateStore.firstNotice(app, "ready", info.versionCode)) Notices.updateReady(app, info)
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (runAttemptCount < 8) Result.retry() else Result.failure()
        } finally {
            if (!done) Notices.cancel(app, Notices.ID_UPDATE)
        }
    }
}

/** Downloads the card list again. The old one keeps working until the new one is complete. */
class CardListWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val index = CardIndex(app, AppDatabase.get(app).cardDao())
        val force = inputData.getBoolean(BackgroundDownloads.KEY_FORCE, false)
        if (!force && !index.needsRefresh()) return Result.success()
        var shown = -1
        try {
            setProgress(workDataOf(BackgroundDownloads.KEY_PROGRESS to 0f))
            Notices.updatingCardList(app, 0f)
            index.refresh { p ->
                val percent = (p * 100).toInt()
                if (percent != shown) {
                    shown = percent
                    setProgressAsync(workDataOf(BackgroundDownloads.KEY_PROGRESS to p))
                    Notices.updatingCardList(app, p)
                }
            }
            return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        } finally {
            Notices.cancel(app, Notices.ID_CARD_LIST)
        }
    }
}
