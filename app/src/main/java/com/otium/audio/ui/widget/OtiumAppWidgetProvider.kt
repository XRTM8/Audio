package com.otium.audio.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.RemoteViews
import com.otium.audio.R
import com.otium.audio.data.model.Song
import com.otium.audio.playback.PlaybackService
import com.otium.audio.ui.MainActivity
import kotlinx.coroutines.launch

class OtiumAppWidgetProvider : AppWidgetProvider() {

    private val widgetScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
    )

    companion object {
        const val ACTION_PLAY_PAUSE = "com.otium.audio.ACTION_PLAY_PAUSE"
        const val ACTION_SKIP_NEXT = "com.otium.audio.ACTION_SKIP_NEXT"
        const val ACTION_SKIP_PREVIOUS = "com.otium.audio.ACTION_SKIP_PREVIOUS"

        private const val PREFS_NAME = "otium_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ART_URI = "art_uri"
        private const val KEY_PLAYING = "is_playing"

        private val sharedScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        )
        private var pendingUpdateJob: kotlinx.coroutines.Job? = null

        fun updateWidget(context: Context, song: Song?, isPlaying: Boolean) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (song != null) {
                prefs.edit()
                    .putString(KEY_TITLE, song.displayTitle)
                    .putString(KEY_ARTIST, song.artist)
                    .putString(KEY_ART_URI, song.albumArtUri.toString())
                    .putBoolean(KEY_PLAYING, isPlaying)
                    .apply()
            } else {
                prefs.edit().putBoolean(KEY_PLAYING, isPlaying).apply()
            }

            val title = song?.displayTitle ?: prefs.getString(KEY_TITLE, null)
            val artist = song?.artist ?: prefs.getString(KEY_ARTIST, null)
            val artUriStr = song?.albumArtUri?.toString() ?: prefs.getString(KEY_ART_URI, null)

            pendingUpdateJob?.cancel()
            pendingUpdateJob = sharedScope.launch {
                val artBitmap = loadSmallArtwork(context.applicationContext, artUriStr)
                renderWidget(context.applicationContext, title, artist, artBitmap, isPlaying)
            }
        }

        private fun loadSmallArtwork(context: Context, uriString: String?): Bitmap? {
            if (uriString.isNullOrBlank()) return null
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
            if (uri == Uri.EMPTY) return null
            return runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                    context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
                } else {
                    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOpts)
                    }
                    var sampleSize = 1
                    val maxDim = 256
                    while (boundsOpts.outWidth / sampleSize > maxDim || boundsOpts.outHeight / sampleSize > maxDim) {
                        sampleSize *= 2
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
            }.getOrNull()
        }

        private fun renderWidget(
            context: Context,
            title: String?,
            artist: String?,
            artwork: Bitmap?,
            isPlaying: Boolean
        ) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val componentName = ComponentName(context, OtiumAppWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(componentName)
            if (appWidgetIds.isEmpty()) return

            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_otium_player)

                if (!title.isNullOrBlank()) {
                    views.setTextViewText(R.id.widget_title, title)
                    views.setTextViewText(R.id.widget_artist, artist ?: "")
                } else {
                    views.setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
                    views.setTextViewText(R.id.widget_artist, context.getString(R.string.widget_default_artist))
                }

                if (artwork != null) {
                    views.setImageViewBitmap(R.id.widget_album_art, artwork)
                } else {
                    views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_launcher_foreground)
                }

                val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                views.setImageViewResource(R.id.widget_btn_play_pause, playPauseIcon)

                val mainIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val mainPendingIntent = PendingIntent.getActivity(context, 0, mainIntent, pendingFlags)
                views.setOnClickPendingIntent(R.id.widget_container, mainPendingIntent)

                val playPauseIntent = Intent(context, OtiumAppWidgetProvider::class.java).apply {
                    action = ACTION_PLAY_PAUSE
                }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_play_pause,
                    PendingIntent.getBroadcast(context, 1, playPauseIntent, pendingFlags)
                )

                val nextIntent = Intent(context, OtiumAppWidgetProvider::class.java).apply {
                    action = ACTION_SKIP_NEXT
                }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_next,
                    PendingIntent.getBroadcast(context, 2, nextIntent, pendingFlags)
                )

                val prevIntent = Intent(context, OtiumAppWidgetProvider::class.java).apply {
                    action = ACTION_SKIP_PREVIOUS
                }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_prev,
                    PendingIntent.getBroadcast(context, 3, prevIntent, pendingFlags)
                )

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        widgetScope.launch {
            try {
                val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val title = prefs.getString(KEY_TITLE, null)
                val artist = prefs.getString(KEY_ARTIST, null)
                val artUriStr = prefs.getString(KEY_ART_URI, null)
                val isPlaying = prefs.getBoolean(KEY_PLAYING, false)
                renderWidget(appContext, title, artist, loadSmallArtwork(appContext, artUriStr), isPlaying)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val serviceIntent = Intent(context, PlaybackService::class.java)

        when (intent.action) {
            ACTION_PLAY_PAUSE -> {
                serviceIntent.action = ACTION_PLAY_PAUSE
                startServiceSafely(context, serviceIntent)
            }
            ACTION_SKIP_NEXT -> {
                serviceIntent.action = ACTION_SKIP_NEXT
                startServiceSafely(context, serviceIntent)
            }
            ACTION_SKIP_PREVIOUS -> {
                serviceIntent.action = ACTION_SKIP_PREVIOUS
                startServiceSafely(context, serviceIntent)
            }
        }
    }

    private fun startServiceSafely(context: Context, intent: Intent) {
        if (!com.otium.audio.playback.PlaybackPersistence(context).hasSession()) {
            return
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {}
    }
}
