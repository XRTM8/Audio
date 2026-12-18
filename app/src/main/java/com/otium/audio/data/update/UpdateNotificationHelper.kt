package com.otium.audio.data.update

import android.Manifest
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
import androidx.core.content.FileProvider
import com.otium.audio.BuildConfig
import com.otium.audio.R
import com.otium.audio.ui.MainActivity
import java.io.File

/**
 * Manages system notifications for app updates: available alert, download progress,
 * and tap-to-install completion.
 */
object UpdateNotificationHelper {

    private const val CHANNEL_ID = "otium_updates_channel"
    private const val NOTIF_ID = 2002

    private fun canPostNotifications(context: Context): Boolean {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.update_channel_name),
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = context.getString(R.string.update_channel_desc)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showUpdateAvailable(context: Context, info: UpdateInfo) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.update_notif_available_title, info.versionName))
            .setContentText(
                info.releaseNotes.ifBlank { context.getString(R.string.update_notif_available_body) }
            )
            .setContentIntent(pendingOpen)
            .setAutoCancel(true)
            .build()

        postNotification(context, notification)
    }

    fun showDownloadProgress(context: Context, versionName: String, percent: Int) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.update_notif_downloading, versionName))
            .setContentText("$percent%")
            .setProgress(100, percent.coerceIn(0, 100), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        postNotification(context, notification)
    }

    fun showReadyToInstall(context: Context, versionName: String, apkFile: File) {
        if (!canPostNotifications(context)) return
        ensureChannel(context)

        val installUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", apkFile)
        }.getOrNull() ?: return

        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        val pendingInstall = PendingIntent.getActivity(
            context,
            1,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.update_notif_ready_title, versionName))
            .setContentText(context.getString(R.string.update_notif_ready_body))
            .setContentIntent(pendingInstall)
            .setAutoCancel(true)
            .build()

        postNotification(context, notification)
    }

    private fun postNotification(context: Context, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun cancel(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIF_ID)
        }
    }
}
