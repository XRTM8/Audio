package com.otium.audio.data.lyrics

import android.content.Context
import com.otium.audio.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface LyricsLoadState {
    data object Idle : LyricsLoadState
    data object Loading : LyricsLoadState
    data class Loaded(val lyrics: TrackLyrics) : LyricsLoadState
    data object NotFound : LyricsLoadState
}

/**
 * Single source of truth for offline (.lrc/.txt/embedded tags) and online (LRCLIB) lyrics lookup.
 */
object LyricsRepository {

    suspend fun loadOffline(song: Song): TrackLyrics? = withContext(Dispatchers.IO) {
        if (song.relativePath.isBlank()) return@withContext null
        LrcParser.findLrcForAudio(song.relativePath)?.takeIf { it.lines.isNotEmpty() }
    }

    suspend fun loadFull(context: Context, song: Song): LyricsLoadState = withContext(Dispatchers.IO) {
        val offline = loadOffline(song)
        if (offline != null) {
            return@withContext LyricsLoadState.Loaded(offline)
        }
        val online = LrclibClient.fetchLyrics(
            context = context,
            songId = song.id,
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.durationMs,
            relativePath = song.relativePath,
            contentUri = song.contentUri
        )
        if (online != null && online.lines.isNotEmpty()) {
            LyricsLoadState.Loaded(online)
        } else {
            LyricsLoadState.NotFound
        }
    }
}
