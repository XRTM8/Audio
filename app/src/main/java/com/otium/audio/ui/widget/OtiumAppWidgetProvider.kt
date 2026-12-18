package com.otium.audio.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.util.Size
import android.view.View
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
        const val EXTRA_OPEN_NOW_PLAYING = "com.otium.audio.EXTRA_OPEN_NOW_PLAYING"

        private const val PREFS_NAME = "otium_widget_state"
        private const val KEY_TITLE = "title"
        private const val KEY_ARTIST = "artist"
        private const val KEY_ART_URI = "art_uri"
        private const val KEY_FORMAT = "format_badge"
        private const val KEY_PROGRESS = "progress_pct"
        private const val KEY_PLAYING = "is_playing"

        private val sharedScope = kotlinx.coroutines.CoroutineScope(
            kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
        )
        private var pendingUpdateJob: kotlinx.coroutines.Job? = null

        fun updateWidget(
            context: Context,
            song: Song?,
            isPlaying: Boolean,
            progressPercent: Int = -1
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (song != null) {
                prefs.edit()
                    .putString(KEY_TITLE, song.displayTitle)
                    .putString(KEY_ARTIST, song.artist)
                    .putString(KEY_ART_URI, song.albumArtUri.toString())
                    .putString(KEY_FORMAT, song.audioFormatBadge)
                    .apply { if (progressPercent >= 0) putInt(KEY_PROGRESS, progressPercent.coerceIn(0, 100)) }
                    .putBoolean(KEY_PLAYING, isPlaying)
                    .apply()
            } else {
                prefs.edit().putBoolean(KEY_PLAYING, isPlaying).apply()
            }

            val title = song?.displayTitle ?: prefs.getString(KEY_TITLE, null)
            val artist = song?.artist ?: prefs.getString(KEY_ARTIST, null)
            val artUriStr = song?.albumArtUri?.toString() ?: prefs.getString(KEY_ART_URI, null)
            val formatBadge = song?.audioFormatBadge ?: prefs.getString(KEY_FORMAT, null)
            val progress = if (progressPercent >= 0) progressPercent.coerceIn(0, 100) else prefs.getInt(KEY_PROGRESS, 0)

            pendingUpdateJob?.cancel()
            pendingUpdateJob = sharedScope.launch {
                val rawBitmap = loadSmallArtwork(context.applicationContext, artUriStr)
                val roundedBitmap = rawBitmap?.let { createRoundedArtwork(it) }
                renderWidget(context.applicationContext, title, artist, formatBadge, roundedBitmap, isPlaying, progress)
            }
        }

        private fun createRoundedArtwork(src: Bitmap): Bitmap {
            val size = 160
            val scaled = if (src.width != size || src.height != size) {
                Bitmap.createScaledBitmap(src, size, size, true)
            } else src
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
            canvas.drawRoundRect(rect, 28f, 28f, paint)
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, 0f, 0f, paint)
            if (scaled !== src) scaled.recycle()
            return out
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
            formatBadge: String?,
            artwork: Bitmap?,
            isPlaying: Boolean,
            progressPercent: Int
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

                if (!formatBadge.isNullOrBlank()) {
                    views.setViewVisibility(R.id.widget_format_badge, View.VISIBLE)
                    views.setTextViewText(R.id.widget_format_badge, formatBadge)
                } else {
                    views.setViewVisibility(R.id.widget_format_badge, View.GONE)
                }

                views.setProgressBar(R.id.widget_progress, 100, progressPercent.coerceIn(0, 100), false)

                if (artwork != null) {
                    views.setImageViewBitmap(R.id.widget_album_art, artwork)
                } else {
                    views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_launcher_foreground)
                }

                val playPauseIcon = if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                views.setImageViewResource(R.id.widget_btn_play_pause, playPauseIcon)

                val mainIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_NOW_PLAYING, !title.isNullOrBlank())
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
                val formatBadge = prefs.getString(KEY_FORMAT, null)
                val progress = prefs.getInt(KEY_PROGRESS, 0)
                val isPlaying = prefs.getBoolean(KEY_PLAYING, false)
                val rounded = loadSmallArtwork(appContext, artUriStr)?.let { createRoundedArtwork(it) }
                renderWidget(appContext, title, artist, formatBadge, rounded, isPlaying, progress)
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
