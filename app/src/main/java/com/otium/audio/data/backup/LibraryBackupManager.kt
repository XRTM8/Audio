package com.otium.audio.data.backup

import com.otium.audio.data.local.dao.AudioDao
import com.otium.audio.data.local.entity.FavoriteEntity
import com.otium.audio.data.local.entity.PlaylistEntity
import com.otium.audio.data.local.entity.PlaylistSongCrossRef
import com.otium.audio.data.model.Song
import com.otium.audio.data.model.SortOrder
import com.otium.audio.playback.PlaybackPersistence
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Handles portable JSON backup export/import for playlists, favorites, and settings.
 * Supports v1 (ID-only) and v2 (metadata-matched with path/fileName/title/artist/duration) formats.
 */
class LibraryBackupManager(
    private val audioDao: AudioDao,
    private val persistence: PlaybackPersistence
) {

    internal fun songToBackupEntry(song: Song?, fallbackId: Long): JSONObject = JSONObject().apply {
        put("songId", fallbackId)
        if (song != null) {
            put("filePath", song.relativePath)
            put("path", song.relativePath) // Legacy key for older app versions
            put("fileName", song.relativePath.substringAfterLast('/').substringAfterLast('\\'))
            put("title", song.title)
            put("artist", song.artist)
            put("durationMs", song.durationMs)
        }
    }

    suspend fun exportJson(currentSongs: List<Song>): String {
        val playlists = audioDao.getAllPlaylists()
        val playlistSongs = audioDao.getAllPlaylistSongs()
        val favorites = audioDao.getAllFavoriteIds()
        val byId = currentSongs.associateBy { it.id }

        val root = JSONObject()
        root.put("version", 2)
        root.put("timestamp", System.currentTimeMillis())

        val favArr = JSONArray()
        favorites.forEach { favId -> favArr.put(songToBackupEntry(byId[favId], favId)) }
        root.put("favorites", favArr)

        val plArr = JSONArray()
        for (pl in playlists) {
            val plObj = JSONObject()
            plObj.put("name", pl.name)
            plObj.put("createdAt", pl.createdAt)
            val songsArr = JSONArray()
            playlistSongs.filter { it.playlistId == pl.playlistId }
                .sortedBy { it.orderIndex }
                .forEach { ref -> songsArr.put(songToBackupEntry(byId[ref.songId], ref.songId)) }
            plObj.put("songs", songsArr)
            plArr.put(plObj)
        }
        root.put("playlists", plArr)

        val settingsObj = JSONObject().apply {
            put("minDurationSeconds", persistence.getMinDurationSeconds())
            put("crossfadeSeconds", persistence.getCrossfadeSeconds())
            put("isSkipSilenceEnabled", persistence.isSkipSilenceEnabled())
            put("isHiResFloatEnabled", persistence.isHiResFloatOutputEnabled())
            put("isLoudnessNormalizationEnabled", persistence.isLoudnessNormalizationEnabled())
            put("isResumeOnHeadsetConnect", persistence.isResumeOnHeadsetConnectEnabled())
            put("isDarkMode", persistence.isDarkMode())
            put("sortOrder", persistence.getSortOrder().name)
            put("isOnlineLyricsEnabled", persistence.isOnlineLyricsEnabled())
        }
        root.put("settings", settingsObj)

        return root.toString(2)
    }

    internal fun matchSongId(
        rawId: Long,
        path: String,
        fileName: String,
        title: String,
        artist: String,
        durationMs: Long,
        byId: Map<Long, Song>,
        byPath: Map<String, Song>,
        byFileName: Map<String, List<Song>>,
        byTitleNorm: Map<String, List<Song>>
    ): Long? {
        if (rawId > 0) {
            val direct = byId[rawId]
            if (direct != null && (title.isBlank() || direct.title == title)) {
                return direct.id
            }
        }
        if (path.isNotBlank()) {
            byPath[path.lowercase()]?.let { return it.id }
        }
        val lowerFileName = fileName.lowercase()
        if (lowerFileName.isNotBlank()) {
            val candidates = byFileName[lowerFileName].orEmpty()
            val matched = candidates.firstOrNull { durationMs <= 0L || abs(it.durationMs - durationMs) <= 2500L }
            if (matched != null) return matched.id
        }
        if (title.isNotBlank()) {
            val normTitle = Song.normalizeForSearchFast(title)
            val normArtist = Song.normalizeForSearchFast(artist)
            val candidates = byTitleNorm[normTitle].orEmpty()
            val matched = candidates.firstOrNull { cand ->
                val artistOk = normArtist.isBlank() || Song.normalizeForSearchFast(cand.artist) == normArtist
                val durOk = durationMs <= 0L || abs(cand.durationMs - durationMs) <= 2500L
                artistOk && durOk
            }
            if (matched != null) return matched.id
        }
        return if (rawId > 0 && byId.containsKey(rawId)) rawId else null
    }

    suspend fun importJson(jsonString: String, currentSongs: List<Song>): Boolean = runCatching {
        val root = JSONObject(jsonString)
        val byId = currentSongs.associateBy { it.id }
        val byPath = currentSongs.filter { it.relativePath.isNotBlank() }
            .associateBy { it.relativePath.lowercase() }
        val byFileName = currentSongs.groupBy {
            it.relativePath.substringAfterLast('/').substringAfterLast('\\').lowercase()
        }
        val byTitleNorm = currentSongs.groupBy { Song.normalizeForSearchFast(it.title) }

        fun resolveSongId(entry: Any?): Long? {
            if (entry is Number) {
                val id = entry.toLong()
                return if (byId.containsKey(id)) id else null
            }
            val obj = entry as? JSONObject ?: return null
            return matchSongId(
                rawId = obj.optLong("songId", -1L),
                path = obj.optString("filePath", "").ifBlank { obj.optString("path", "") },
                fileName = obj.optString("fileName", ""),
                title = obj.optString("title", ""),
                artist = obj.optString("artist", ""),
                durationMs = obj.optLong("durationMs", 0L),
                byId = byId,
                byPath = byPath,
                byFileName = byFileName,
                byTitleNorm = byTitleNorm
            )
        }

        val favArr = root.optJSONArray("favorites")
        if (favArr != null) {
            val favList = mutableListOf<FavoriteEntity>()
            for (i in 0 until favArr.length()) {
                val resolved = resolveSongId(favArr.get(i)) ?: continue
                favList.add(FavoriteEntity(songId = resolved))
            }
            if (favList.isNotEmpty()) audioDao.insertFavorites(favList)
        }

        val existingPlaylists = audioDao.getAllPlaylists().associateBy { it.name.trim().lowercase() }
        val plArr = root.optJSONArray("playlists")
        if (plArr != null) {
            for (i in 0 until plArr.length()) {
                val plObj = plArr.getJSONObject(i)
                val name = plObj.getString("name").trim()
                if (name.isBlank()) continue
                val createdAt = plObj.optLong("createdAt", System.currentTimeMillis())
                val songsArr = plObj.optJSONArray("songs")

                val existing = existingPlaylists[name.lowercase()]
                val playlistId = existing?.playlistId
                    ?: audioDao.insertPlaylist(PlaylistEntity(name = name, createdAt = createdAt))

                if (songsArr != null && playlistId > 0) {
                    var nextOrder = audioDao.getNextOrderIndex(playlistId)
                    val crossRefs = mutableListOf<PlaylistSongCrossRef>()
                    for (j in 0 until songsArr.length()) {
                        val resolvedId = resolveSongId(songsArr.get(j)) ?: continue
                        crossRefs.add(
                            PlaylistSongCrossRef(
                                playlistId = playlistId,
                                songId = resolvedId,
                                orderIndex = nextOrder++
                            )
                        )
                    }
                    if (crossRefs.isNotEmpty()) audioDao.insertPlaylistSongs(crossRefs)
                }
            }
        }

        root.optJSONObject("settings")?.let { s ->
            if (s.has("minDurationSeconds")) persistence.saveMinDurationSeconds(s.getInt("minDurationSeconds"))
            if (s.has("crossfadeSeconds")) persistence.saveCrossfadeSeconds(s.getInt("crossfadeSeconds"))
            if (s.has("isSkipSilenceEnabled")) persistence.saveSkipSilence(s.getBoolean("isSkipSilenceEnabled"))
            if (s.has("isHiResFloatEnabled")) persistence.saveHiResFloatOutput(s.getBoolean("isHiResFloatEnabled"))
            if (s.has("isLoudnessNormalizationEnabled")) persistence.saveLoudnessNormalization(s.getBoolean("isLoudnessNormalizationEnabled"))
            if (s.has("isResumeOnHeadsetConnect")) persistence.saveResumeOnHeadsetConnect(s.getBoolean("isResumeOnHeadsetConnect"))
            if (s.has("isDarkMode")) persistence.saveDarkMode(s.getBoolean("isDarkMode"))
            if (s.has("isOnlineLyricsEnabled")) persistence.saveOnlineLyricsEnabled(s.getBoolean("isOnlineLyricsEnabled"))
            if (s.has("sortOrder")) {
                runCatching { SortOrder.valueOf(s.getString("sortOrder")) }
                    .getOrNull()?.let { persistence.saveSortOrder(it) }
            }
        }
        true
    }.getOrDefault(false)
}
