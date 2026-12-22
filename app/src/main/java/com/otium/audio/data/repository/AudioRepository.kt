package com.otium.audio.data.repository

import android.content.IntentSender
import com.otium.audio.data.local.entity.PlaylistEntity
import com.otium.audio.data.model.AudioFolder
import com.otium.audio.data.model.Song
import com.otium.audio.data.model.SortOrder
import kotlinx.coroutines.flow.Flow

sealed interface TagUpdateResult {
    data object Success : TagUpdateResult
    data class NeedsPermission(val intentSender: IntentSender) : TagUpdateResult
    data object Failed : TagUpdateResult
}

interface AudioRepository {
    fun getAllSongsFlow(): Flow<List<Song>>
    fun getFavoritesFlow(): Flow<List<Song>>
    fun getFoldersFlow(): Flow<List<AudioFolder>>
    suspend fun toggleFavorite(songId: Long)
    suspend fun isFavorite(songId: Long): Boolean

    fun getPlaylistsFlow(): Flow<List<PlaylistEntity>>
    suspend fun createPlaylist(name: String): Long
    suspend fun deletePlaylist(playlistId: Long)
    fun getSongsForPlaylistFlow(playlistId: Long): Flow<List<Song>>
    suspend fun addSongToPlaylist(playlistId: Long, songId: Long)
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long)

    suspend fun recordHistory(songId: Long)
    suspend fun pruneHistory(maxAgeDays: Int)
    fun getRecentlyPlayedFlow(): Flow<List<Song>>
    fun getMostPlayedFlow(limit: Int = 50): Flow<List<Song>>
    fun getRecentlyAddedFlow(): Flow<List<Song>>
    fun getWeeklyRotationFlow(limit: Int = 30): Flow<List<Song>>
    fun getForgottenGemsFlow(limit: Int = 30): Flow<List<Song>>
    fun searchSongs(query: String): Flow<List<Song>>
    suspend fun updateSongMetadata(songId: Long, title: String, artist: String, album: String): TagUpdateResult

    /** Extracts or loads cached normalized waveform peaks (0..1) for a track. */
    suspend fun getWaveformPeaks(song: Song, points: Int = 84): FloatArray?

    /** Force an immediate MediaStore re-scan without waiting for the observer debounce. */
    fun refresh()

    /** Observes whether an explicit library rescan is currently in progress. */
    fun isScanningFlow(): Flow<Boolean>

    /** Export user playlists, favorites, and settings to a portable JSON string */
    suspend fun exportBackupJson(): String

    /** Restore playlists, favorites, and settings from a JSON string (supports v1 & v2) */
    suspend fun importBackupJson(jsonString: String): Boolean

    /** Minimum duration threshold for filtering audio tracks */
    fun getMinDurationSeconds(): Int
    fun setMinDurationSeconds(seconds: Int)

    /** Folder exclusion blacklist */
    fun getBlacklistedFolders(): Set<String>
    fun setBlacklistedFolders(folders: Set<String>)

    /** Sort order persistence */
    fun getSortOrder(): SortOrder
    fun setSortOrder(order: SortOrder)

    /** Theme Preference (Dark AMOLED vs Studio Light) */
    fun isDarkMode(): Boolean
    fun setDarkMode(enabled: Boolean)

    /** Releases background observer threads and executors. */
    fun release() {}
}
