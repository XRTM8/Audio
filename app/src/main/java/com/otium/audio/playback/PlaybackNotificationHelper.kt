package com.otium.audio.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSessionService
import com.otium.audio.R
import com.otium.audio.data.model.Song
import com.otium.audio.ui.widget.OtiumAppWidgetProvider

/**
 * Manages the playback notification channel, foreground promotion for widget
 * starts, and home-screen widget state snapshots for [PlaybackService].
 */
internal object PlaybackNotificationHelper {

    fun createNotificationChannel(context: Context, channelId: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                context.getString(R.string.playback_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Otium Audio playback controls"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    @OptIn(UnstableApi::class)
    fun buildNotificationProvider(
        context: Context,
        channelId: String,
        notificationId: Int
    ): DefaultMediaNotificationProvider {
        createNotificationChannel(context, channelId)
        return DefaultMediaNotificationProvider.Builder(context)
            .setChannelId(channelId)
            .setChannelName(R.string.playback_notification_channel_name)
            .setNotificationId(notificationId)
            .build().apply {
                setSmallIcon(R.drawable.ic_otium_notif)
            }
    }

    fun ensureForegroundForWidgetStart(
        service: Service,
        channelId: String,
        notificationId: Int
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                createNotificationChannel(service, channelId)
                val notification = NotificationCompat.Builder(service, channelId)
                    .setSmallIcon(R.drawable.ic_otium_notif)
                    .setContentTitle(service.getString(R.string.app_name))
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    service.startForeground(
                        notificationId,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    service.startForeground(notificationId, notification)
                }
            }
        }
    }

    fun updateWidgetState(context: Context, player: Player) {
        val currentMediaItem = player.currentMediaItem
        val song = currentMediaItem?.let { item ->
            val metadata = item.mediaMetadata
            Song(
                id = item.mediaId.toLongOrNull() ?: 0L,
                title = metadata.title?.toString() ?: "Unknown Track",
                artist = metadata.artist?.toString() ?: "Unknown Artist",
                album = metadata.albumTitle?.toString() ?: "Unknown Album",
                durationMs = player.duration.coerceAtLeast(0L),
                contentUri = item.requestMetadata.mediaUri ?: Uri.EMPTY,
                albumArtUri = metadata.artworkUri ?: Uri.EMPTY,
                size = 0L,
                relativePath = "",
                dateAdded = 0L
            )
        }
        val duration = player.duration.coerceAtLeast(0L)
        val progressPercent = if (duration > 0L) {
            ((player.currentPosition.coerceAtLeast(0L) * 100L) / duration).toInt().coerceIn(0, 100)
        } else 0
        OtiumAppWidgetProvider.updateWidget(
            context = context,
            song = song,
            isPlaying = player.isPlaying,
            progressPercent = progressPercent
        )
    }
}
