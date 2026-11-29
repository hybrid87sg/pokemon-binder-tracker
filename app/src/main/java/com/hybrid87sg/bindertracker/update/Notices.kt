package com.hybrid87sg.bindertracker.update

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hybrid87sg.bindertracker.MainActivity
import com.hybrid87sg.bindertracker.R

/**
 * The phone notifications for background downloads:
 * - a quiet progress bar while the app update or card list downloads
 * - "Update ready to install" (tap = install) once the app file is here.
 * If notifications aren't allowed, nothing is shown and the app still works.
 */
object Notices {
    const val ACTION_INSTALL = "com.hybrid87sg.bindertracker.INSTALL_UPDATE"

    private const val CHANNEL_PROGRESS = "downloads"
    private const val CHANNEL_UPDATES = "updates"
    const val ID_UPDATE = 1
    const val ID_CARD_LIST = 2

    fun downloadingUpdate(context: Context, versionName: String, progress: Float?) =
        progress(context, ID_UPDATE, "Downloading app update $versionName", progress)

    fun updatingCardList(context: Context, progress: Float?) =
        progress(context, ID_CARD_LIST, "Updating card list", progress)

    fun updateReady(context: Context, info: UpdateInfo) {
        val tap = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).setAction(ACTION_INSTALL).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        show(
            context, ID_UPDATE,
            builder(context, CHANNEL_UPDATES)
                .setContentTitle("Update ready to install")
                .setContentText("Version ${info.versionName} has downloaded. Tap to install.")
                .setContentIntent(tap)
                .setAutoCancel(true)
                .addAction(0, "Install", tap),
        )
    }

    fun updateAvailable(context: Context, info: UpdateInfo) {
        show(
            context, ID_UPDATE,
            builder(context, CHANNEL_UPDATES)
                .setContentTitle("App update ${info.versionName} is out")
                .setContentText("Open the app to download it.")
                .setContentIntent(openApp(context))
                .setAutoCancel(true),
        )
    }

    fun cancel(context: Context, id: Int) = NotificationManagerCompat.from(context).cancel(id)

    private fun progress(context: Context, id: Int, title: String, progress: Float?) {
        show(
            context, id,
            builder(context, CHANNEL_PROGRESS)
                .setContentTitle(title)
                .setContentText(progress?.let { "${(it * 100).toInt()}%" })
                .setProgress(100, ((progress ?: 0f) * 100).toInt(), progress == null)
                .setContentIntent(openApp(context))
                .setOnlyAlertOnce(true)
                .setSilent(true),
        )
    }

    private fun openApp(context: Context) = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun builder(context: Context, channel: String): NotificationCompat.Builder {
        makeChannels(context)
        return NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_download)
            .setPriority(if (channel == CHANNEL_PROGRESS) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
    }

    @SuppressLint("MissingPermission") // checked just above
    private fun show(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!allowed(context)) return
        runCatching { NotificationManagerCompat.from(context).notify(id, builder.build()) }
    }

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun makeChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "App updates and the card list downloading in the background" },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "App updates", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "When a new version is ready to install" },
        )
    }
}
