package com.otium.audio.data.repository

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.provider.MediaStore
import com.otium.audio.audio.dsp.NativeAudioDsp
import com.otium.audio.data.local.dao.AudioDao
import com.otium.audio.data.local.entity.FavoriteEntity
import com.otium.audio.data.local.entity.HistoryEntity
import com.otium.audio.data.local.entity.PlaylistEntity
import com.otium.audio.data.local.entity.PlaylistSongCrossRef
import com.otium.audio.data.local.entity.TrackMetadataEntity
import com.otium.audio.data.model.AudioFolder
import com.otium.audio.data.model.Song
import com.otium.audio.data.model.SortOrder
import com.otium.audio.playback.PlaybackPersistence
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs

@OptIn(FlowPreview::class)
class AudioRepositoryImpl(
    private val context: Context,
    private val audioDao: AudioDao,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AudioRepository {

    private val resolver = context.contentResolver
    private val collection: Uri = audioCollection()
    private val persistence by lazy { PlaybackPersistence(context) }

    private val observerThread =
        HandlerThread("otium-observer", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }

    private val scanExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "otium-scan").apply {
            priority = Thread.MIN_PRIORITY
            isDaemon = true
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + scanExecutor.asCoroutineDispatcher())

    private val songs = MutableStateFlow<List<Song>>(emptyList())
    private val favoriteIds = MutableStateFlow<Set<Long>>(emptySet())
    private val stale = MutableStateFlow(false)
    private val songDateModifiedMap = java.util.concurrent.ConcurrentHashMap<Long, Long>()

    @Volatile private var cachedSongsPair: Pair<List<Song>, Map<Long, Song>>? = null

    private fun getSongsByIdMap(list: List<Song>): Map<Long, Song> {
        val cached = cachedSongsPair
        if (cached != null && cached.first === list) {
            return cached.second
        }
        val map = list.associateBy { it.id }
        cachedSongsPair = list to map
        return map
    }

    private val observer = object : ContentObserver(Handler(observerThread.looper)) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            stale.value = true
        }
    }

    private var artExtractionJob: Job? = null
    private var searchIndexJob: Job? = null
    @Volatile private var isSearchIndexInitialized = false
    @Volatile private var lastScanTimeMs: Long = 0L

    private fun ensureSearchIndexReady(currentSongs: List<Song>) {
        if (isSearchIndexInitialized || !NativeAudioDsp.isAvailable || currentSongs.isEmpty()) return
        synchronized(this) {
            if (isSearchIndexInitialized || currentSongs.isEmpty()) return
            try {
                val count = currentSongs.size
                val ids = LongArray(count) { currentSongs[it].id }
                val titles = Array(count) { currentSongs[it].title }
                val artists = Array(count) { currentSongs[it].artist }
                val albums = Array(count) { currentSongs[it].album }
                NativeAudioDsp.searchIndexInit(ids, titles, artists, albums)
                isSearchIndexInitialized = true
            } catch (_: Throwable) {}
        }
    }

    private fun updateLibrary(newSongs: List<Song>) {
        songs.value = newSongs
        isSearchIndexInitialized = false

        searchIndexJob?.cancel()
        if (NativeAudioDsp.isAvailable && newSongs.isNotEmpty()) {
            searchIndexJob = scope.launch(Dispatchers.Default) {
                delay(4000L)
                ensureSearchIndexReady(newSongs)
            }
        }

        artExtractionJob?.cancel()
        if (newSongs.isNotEmpty() && NativeAudioDsp.isAvailable) {
            val ctx = context
            artExtractionJob = scope.launch(Dispatchers.IO) {
                delay(5000L)
                val embeddedCacheDir = File(ctx.cacheDir, "embedded_art")

                val validIds = newSongs.map { it.id }
                val validIdSet = validIds.toHashSet()
                if (embeddedCacheDir.isDirectory) {
                    embeddedCacheDir.listFiles()?.forEach { file ->
                        val id = file.name.removeSuffix(".jpg").toLongOrNull()
                        if (id != null && id !in validIdSet) {
                            file.delete()
                        }
                    }
                }
                if (validIds.isNotEmpty()) {
                    runCatching {
                        val existingIds = audioDao.getAllTrackMetadataIds()
                        val staleIds = existingIds.filter { it !in validIdSet }
                        staleIds.chunked(500).forEach { chunk ->
                            audioDao.deleteTrackMetadataByIds(chunk)
                        }
                    }
                }

                val cachedMeta = runCatching {
                    audioDao.getAllTrackMetadata().associateBy { it.songId }
                }.getOrDefault(emptyMap())

                val toScan = newSongs.filter { song ->
                    if (song.relativePath.isBlank()) return@filter false
                    val mod = songDateModifiedMap[song.id] ?: 0L
                    val entry = cachedMeta[song.id]
                    val cacheFresh = entry != null && entry.dateModified == mod && entry.sampleRate > 0
                    val artPresent = !entry?.hasEmbeddedArt.let { it == true } ||
                        File(embeddedCacheDir, "${song.id}.jpg").exists()
                    !cacheFresh || !artPresent
                }

                if (toScan.isEmpty()) return@launch

                val newArtworkMap = HashMap<Long, Uri>()
                val newMetaMap = HashMap<Long, NativeAudioDsp.AudioFileDetails>()
                val entitiesToSave = ArrayList<TrackMetadataEntity>(toScan.size.coerceAtMost(50))

                withContext(Dispatchers.IO.limitedParallelism(1)) {
                    for (song in toScan) {
                        if (!isActive) break
                        val details = runCatching {
                            NativeAudioDsp.readAudioMetadata(song.relativePath)
                        }.getOrNull()

                        val existing = cachedMeta[song.id]
                        var hasArt = details?.hasArtwork ?: existing?.hasEmbeddedArt ?: false
                        if (hasArt && !File(embeddedCacheDir, "${song.id}.jpg").exists()) {
                            val extracted = NativeAudioDsp.extractEmbeddedArtworkToFile(ctx, song.relativePath, song.id)
                            if (extracted != null) {
                                newArtworkMap[song.id] = extracted
                            } else {
                                hasArt = false
                            }
                        }
                        if (details != null) {
                            newMetaMap[song.id] = details
                        }

                        entitiesToSave.add(
                            TrackMetadataEntity(
                                songId = song.id,
                                dateModified = songDateModifiedMap[song.id] ?: 0L,
                                sampleRate = details?.sampleRate ?: existing?.sampleRate ?: song.sampleRate,
                                bitrate = details?.bitrate ?: existing?.bitrate ?: song.bitrate,
                                format = details?.format ?: existing?.format ?: "",
                                hasEmbeddedArt = hasArt,
                                replayGainDb = details?.replayGainDb ?: existing?.replayGainDb ?: song.replayGainDb,
                                waveformPeaks = existing?.waveformPeaks ?: ""
                            )
                        )
                        if (entitiesToSave.size >= 40) {
                            runCatching { audioDao.upsertTrackMetadata(entitiesToSave.toList()) }
                            entitiesToSave.clear()
                        }
                        delay(8L)
                    }
                }

                if (entitiesToSave.isNotEmpty()) {
                    runCatching { audioDao.upsertTrackMetadata(entitiesToSave) }
                }

                if (newArtworkMap.isNotEmpty() || newMetaMap.isNotEmpty()) {
                    val currentList = songs.value
                    val updatedList = currentList.map { s ->
                        val art = newArtworkMap[s.id]
                        val meta = newMetaMap[s.id]
                        if (art != null || meta != null) {
                            s.copy(
                                albumArtUri = art ?: s.albumArtUri,
                                sampleRate = meta?.sampleRate?.takeIf { it > 0 } ?: s.sampleRate,
                                bitrate = meta?.bitrate?.takeIf { it > 0 } ?: s.bitrate,
                                replayGainDb = meta?.replayGainDb ?: s.replayGainDb
                            )
                        } else s
                    }
                    songs.value = updatedList
                }
            }
        }
    }

    init {
        runCatching {
            resolver.registerContentObserver(collection, true, observer)
        }

        scope.launch {
            if (!isScanning.value) {
                isScanning.value = true
                try {
                    updateLibrary(readLibrary(songs.value))
                    lastScanTimeMs = System.currentTimeMillis()
                } finally {
                    isScanning.value = false
                }
            }
            stale.filter { it }
                .debounce(RESCAN_WINDOW_MS)
                .collect {
                    stale.value = false
                    if (!isScanning.value) {
                        isScanning.value = true
                        try {
                            updateLibrary(readLibrary(songs.value))
                            lastScanTimeMs = System.currentTimeMillis()
                        } finally {
                            isScanning.value = false
                        }
                    }
                }
        }

        scope.launch {
            audioDao.getAllFavoriteIdsFlow().collect { favoriteIds.value = it.toSet() }
        }
    }

    private val isScanning = MutableStateFlow(false)
    override fun isScanningFlow(): Flow<Boolean> = isScanning.asStateFlow()

    override fun refresh() {
        scope.launch {
            if (isScanning.value) return@launch
            val now = System.currentTimeMillis()
            if (now - lastScanTimeMs < 2500L && songs.value.isNotEmpty()) return@launch
            isScanning.value = true
            try {
                updateLibrary(readLibrary(songs.value))
                lastScanTimeMs = System.currentTimeMillis()
            } finally {
                isScanning.value = false
            }
        }
    }

    override fun getAllSongsFlow(): Flow<List<Song>> =
        combine(songs, favoriteIds) { list, favorites ->
            if (favorites.isEmpty()) list else list.map { it.withFavorite(favorites) }
        }

    override fun getFavoritesFlow(): Flow<List<Song>> =
        combine(songs, favoriteIds) { list, favorites ->
            if (favorites.isEmpty()) emptyList()
            else list.filter { favorites.contains(it.id) }.map { it.copy(isFavorite = true) }
        }

    override fun getFoldersFlow(): Flow<List<AudioFolder>> =
        songs.map { AudioFolder.extractFoldersFromSongs(it) }

    override fun getRecentlyAddedFlow(): Flow<List<Song>> =
        combine(songs, favoriteIds) { list, favorites ->
            list.asSequence()
                .sortedByDescending { it.dateAdded }
                .take(RECENT_LIMIT)
                .map { it.withFavorite(favorites) }
                .toList()
        }

    override fun searchSongs(query: String): Flow<List<Song>> =
        getAllSongsFlow().map { list ->
            val trimmed = query.trim()
            if (trimmed.isBlank()) {
                list
            } else if (NativeAudioDsp.isAvailable) {
                ensureSearchIndexReady(list)
                try {
                    val matchedIds = NativeAudioDsp.searchIndexQuery(trimmed, 100)
                    if (matchedIds != null && matchedIds.isNotEmpty()) {
                        val byId = getSongsByIdMap(list)
                        val result = ArrayList<Song>(matchedIds.size)
                        for (id in matchedIds) {
                            val song = byId[id]
                            if (song != null) result.add(song)
                        }
                        result
                    } else {
                        emptyList()
                    }
                } catch (_: Throwable) {
                    fallbackSearch(list, trimmed)
                }
            } else {
                fallbackSearch(list, trimmed)
            }
        }

    private fun fallbackSearch(list: List<Song>, query: String): List<Song> {
        val normalizedQuery = Song.normalizeForSearchFast(query)
        val queryNoSpaces = normalizedQuery.replace(" ", "")
        val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return list

        val result = ArrayList<Song>()
        for (song in list) {
            val target = song.normalizedSearchTarget
            val targetNoSpaces = target.replace(" ", "")

            if (queryNoSpaces.isNotEmpty() && targetNoSpaces.contains(queryNoSpaces)) {
                result.add(song)
                continue
            }

            if (tokens.all { tok -> target.contains(tok) || targetNoSpaces.contains(tok) }) {
                result.add(song)
            }
        }
        return result
    }

    override suspend fun toggleFavorite(songId: Long) = withContext(io) {
        if (audioDao.isFavorite(songId)) audioDao.removeFavorite(songId)
        else audioDao.insertFavorite(FavoriteEntity(songId))
    }

    override suspend fun isFavorite(songId: Long): Boolean =
        withContext(io) { audioDao.isFavorite(songId) }

    override fun getPlaylistsFlow(): Flow<List<PlaylistEntity>> = audioDao.getAllPlaylistsFlow()

    override suspend fun createPlaylist(name: String): Long =
        withContext(io) { audioDao.insertPlaylist(PlaylistEntity(name = name)) }

    override suspend fun deletePlaylist(playlistId: Long) = withContext(io) {
        audioDao.deletePlaylist(playlistId)
        audioDao.clearPlaylistSongs(playlistId)
    }

    override fun getSongsForPlaylistFlow(playlistId: Long): Flow<List<Song>> =
        combine(getAllSongsFlow(), audioDao.getSongIdsForPlaylistFlow(playlistId)) { list, ids ->
            val byId = getSongsByIdMap(list)
            ids.mapNotNull { byId[it] }
        }

    override suspend fun addSongToPlaylist(playlistId: Long, songId: Long) = withContext(io) {
        val next = audioDao.getNextOrderIndex(playlistId)
        audioDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId, songId, next))
    }

    override suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) =
        withContext(io) { audioDao.removeSongFromPlaylist(playlistId, songId) }

    override suspend fun recordHistory(songId: Long) = withContext(io) {
        audioDao.recordHistory(HistoryEntity(songId = songId, playedAt = System.currentTimeMillis()))
    }

    override suspend fun pruneHistory(maxAgeDays: Int) = withContext(io) {
        val cutoff = System.currentTimeMillis() - maxAgeDays * 24L * 60L * 60L * 1000L
        audioDao.pruneHistory(cutoff)
    }

    override fun getRecentlyPlayedFlow(): Flow<List<Song>> =
        combine(getAllSongsFlow(), audioDao.getRecentHistorySongIdsFlow()) { list, ids ->
            val byId = getSongsByIdMap(list)
            ids.mapNotNull { byId[it] }
        }

    override fun getMostPlayedFlow(limit: Int): Flow<List<Song>> =
        combine(getAllSongsFlow(), audioDao.getMostPlayedSongIdsFlow(limit)) { list, ids ->
            val byId = getSongsByIdMap(list)
            ids.mapNotNull { byId[it] }
        }

    override fun getWeeklyRotationFlow(limit: Int): Flow<List<Song>> {
        val weekAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        return combine(getAllSongsFlow(), audioDao.getWeeklyRotationSongIdsFlow(weekAgo, limit)) { list, ids ->
            val byId = getSongsByIdMap(list)
            ids.mapNotNull { byId[it] }
        }
    }

    override fun getForgottenGemsFlow(limit: Int): Flow<List<Song>> {
        val fortyDaysAgo = System.currentTimeMillis() - (40L * 24 * 60 * 60 * 1000)
        return combine(getAllSongsFlow(), audioDao.getForgottenGemsSongIdsFlow(fortyDaysAgo, limit)) { list, ids ->
            val byId = getSongsByIdMap(list)
            ids.mapNotNull { byId[it] }
        }
    }

    override suspend fun updateSongMetadata(
        songId: Long,
        title: String,
        artist: String,
        album: String
    ): TagUpdateResult = withContext(io) {
        val song = songs.value.find { it.id == songId }
        val uri = ContentUris.withAppendedId(collection, songId)
        var tagWriteSuccess = false

        // 1. Try Scoped Storage ParcelFileDescriptor ("rw") first, then direct path fallback
        if (NativeAudioDsp.isAvailable) {
            try {
                resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                    tagWriteSuccess = NativeAudioDsp.writeAudioTagsFd(pfd.fd, title, artist, album)
                }
            } catch (sec: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sender = runCatching {
                        MediaStore.createWriteRequest(resolver, listOf(uri)).intentSender
                    }.getOrNull()
                    if (sender != null) return@withContext TagUpdateResult.NeedsPermission(sender)
                } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                    return@withContext TagUpdateResult.NeedsPermission(sec.userAction.actionIntent.intentSender)
                }
            } catch (_: Throwable) {}

            if (!tagWriteSuccess && song != null && song.relativePath.isNotBlank()) {
                runCatching {
                    tagWriteSuccess = NativeAudioDsp.writeAudioTags(song.relativePath, title, artist, album)
                }
            }
        }

        // 2. Update MediaStore row
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, album)
        }
        val updatedInMediaStore = try {
            resolver.update(uri, values, null, null) > 0
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sender = runCatching {
                    MediaStore.createWriteRequest(resolver, listOf(uri)).intentSender
                }.getOrNull()
                if (sender != null) return@withContext TagUpdateResult.NeedsPermission(sender)
            } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                return@withContext TagUpdateResult.NeedsPermission(sec.userAction.actionIntent.intentSender)
            }
            false
        } catch (_: Throwable) {
            false
        }

        val overallSuccess = if (NativeAudioDsp.isAvailable) {
            tagWriteSuccess && updatedInMediaStore
        } else {
            updatedInMediaStore
        }
        if (overallSuccess) {
            runCatching {
                NativeAudioDsp.searchIndexAddOrUpdate(songId, title, artist, album)
            }
            val currentList = songs.value
            songs.value = currentList.map { s ->
                if (s.id == songId) {
                    s.copy(title = title, artist = artist, album = album)
                } else s
            }
            refresh()
            TagUpdateResult.Success
        } else {
            TagUpdateResult.Failed
        }
    }

    override suspend fun getWaveformPeaks(song: Song, points: Int): FloatArray? = withContext(io) {
        if (song.id <= 0L) return@withContext null
        val cached = runCatching { audioDao.getTrackMetadata(song.id) }.getOrNull()
        if (cached != null && cached.waveformPeaks.isNotBlank()) {
            val parsed = cached.waveformPeaks.split(',').mapNotNull { it.toFloatOrNull() }
            if (parsed.size >= 16) return@withContext parsed.toFloatArray()
        }

        val extracted = WaveformExtractor.extractPeaks(context, song.contentUri, song.durationMs, points)
            ?: return@withContext null

        val serialized = extracted.joinToString(",") { "%.3f".format(java.util.Locale.US, it) }
        val updatedEntity = (cached ?: TrackMetadataEntity(
            songId = song.id,
            dateModified = songDateModifiedMap[song.id] ?: 0L,
            sampleRate = song.sampleRate,
            bitrate = song.bitrate,
            replayGainDb = song.replayGainDb
        )).copy(waveformPeaks = serialized)
        runCatching { audioDao.upsertSingleTrackMetadata(updatedEntity) }
        extracted
    }

    override fun getMinDurationSeconds(): Int = persistence.getMinDurationSeconds()

    override fun setMinDurationSeconds(seconds: Int) {
        persistence.saveMinDurationSeconds(seconds)
        refresh()
    }

    override fun getBlacklistedFolders(): Set<String> = persistence.getBlacklistedFolders()

    override fun setBlacklistedFolders(folders: Set<String>) {
        persistence.saveBlacklistedFolders(folders)
        refresh()
    }

    override fun getSortOrder(): SortOrder = persistence.getSortOrder()

    override fun setSortOrder(order: SortOrder) {
        persistence.saveSortOrder(order)
    }

    override fun isDarkMode(): Boolean = persistence.isDarkMode()

    override fun setDarkMode(enabled: Boolean) {
        persistence.saveDarkMode(enabled)
    }

    private fun songToBackupEntry(song: Song?, fallbackId: Long): JSONObject = JSONObject().apply {
        put("songId", fallbackId)
        if (song != null) {
            put("path", song.relativePath)
            put("fileName", song.relativePath.substringAfterLast('/').substringAfterLast('\\'))
            put("title", song.title)
            put("artist", song.artist)
            put("durationMs", song.durationMs)
        }
    }

    override suspend fun exportBackupJson(): String = withContext(io) {
        val playlists = audioDao.getAllPlaylists()
        val playlistSongs = audioDao.getAllPlaylistSongs()
        val favorites = audioDao.getAllFavoriteIds()
        val byId = getSongsByIdMap(songs.value)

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
        }
        root.put("settings", settingsObj)

        root.toString(2)
    }

    override suspend fun importBackupJson(jsonString: String): Boolean = withContext(io) {
        runCatching {
            val root = JSONObject(jsonString)
            val currentSongs = songs.value
            val byId = getSongsByIdMap(currentSongs)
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
                val rawId = obj.optLong("songId", -1L)
                val path = obj.optString("path", "")
                val fileName = obj.optString("fileName", "").lowercase()
                val title = obj.optString("title", "")
                val artist = obj.optString("artist", "")
                val durationMs = obj.optLong("durationMs", 0L)

                if (rawId > 0) {
                    val direct = byId[rawId]
                    if (direct != null && (title.isBlank() || direct.title == title)) {
                        return direct.id
                    }
                }
                if (path.isNotBlank()) {
                    byPath[path.lowercase()]?.let { return it.id }
                }
                if (fileName.isNotBlank()) {
                    val candidates = byFileName[fileName].orEmpty()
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
                if (s.has("sortOrder")) {
                    runCatching { SortOrder.valueOf(s.getString("sortOrder")) }
                        .getOrNull()?.let { persistence.saveSortOrder(it) }
                }
            }
            true
        }.getOrDefault(false)
    }

    private fun readLibrary(previous: List<Song>): List<Song> {
        val byId = previous.associateBy { it.id }
        val result = ArrayList<Song>(byId.size + 32)

        val cachedMetaMap = runBlocking {
            runCatching { audioDao.getAllTrackMetadata().associateBy { it.songId } }
                .getOrDefault(emptyMap())
        }
        val blacklisted = persistence.getBlacklistedFolders()
            .map { it.lowercase().trimEnd('/', '\\') }
            .filter { it.isNotBlank() }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED
        )
        val minSec = getMinDurationSeconds()
        val effectiveMinMs = if (minSec > 0) minSec * 1000L else MIN_DURATION_MS
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf(effectiveMinMs.toString())

        val embeddedCacheDir = File(context.cacheDir, "embedded_art")
        val cachedEmbeddedArtIds: Set<Long> = if (embeddedCacheDir.isDirectory) {
            val names = embeddedCacheDir.list()
            if (names != null && names.isNotEmpty()) {
                val ids = HashSet<Long>(names.size)
                for (name in names) {
                    if (name.endsWith(".jpg")) {
                        name.removeSuffix(".jpg").toLongOrNull()?.let { ids.add(it) }
                    }
                }
                ids
            } else emptySet()
        } else emptySet()

        songDateModifiedMap.clear()

        runCatching {
            resolver.query(collection, projection, selection, args, SORT_ORDER)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val modifiedCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)

                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { c.getColumnIndex(MediaStore.Audio.Media.BITRATE) }.getOrDefault(-1)
                } else -1

                while (c.moveToNext()) {
                    val path = c.getString(pathCol) ?: ""
                    val duration = c.getLong(durationCol)
                    val title = c.getString(titleCol) ?: UNKNOWN_TITLE

                    if (isVoiceNoteOrJunkAudio(path, title, duration, effectiveMinMs)) {
                        continue
                    }
                    if (blacklisted.isNotEmpty() && path.isNotBlank()) {
                        val lowerPath = path.lowercase()
                        if (blacklisted.any { folder -> lowerPath.startsWith("$folder/") || lowerPath.startsWith("$folder\\") }) {
                            continue
                        }
                    }

                    val id = c.getLong(idCol)
                    val dateModified = if (modifiedCol >= 0) c.getLong(modifiedCol) else 0L
                    songDateModifiedMap[id] = dateModified

                    val artist = c.getString(artistCol)
                        ?.takeUnless { it == UNKNOWN_ARTIST_TAG } ?: UNKNOWN_ARTIST
                    val album = c.getString(albumCol) ?: UNKNOWN_ALBUM
                    val added = c.getLong(addedCol)
                    val albumId = c.getLong(albumIdCol)

                    val verifiedArtUri = when {
                        id in cachedEmbeddedArtIds -> Uri.fromFile(File(embeddedCacheDir, "$id.jpg"))
                        albumId > 0 -> ContentUris.withAppendedId(ALBUM_ART_URI, albumId)
                        else -> Uri.EMPTY
                    }

                    val cachedMeta = cachedMetaMap[id]
                    val rawBitrate = if (bitrateCol >= 0) runCatching { c.getInt(bitrateCol) }.getOrDefault(0) else 0
                    val effectiveSampleRate = cachedMeta?.sampleRate?.takeIf { it > 0 } ?: 0
                    val effectiveBitrate = cachedMeta?.bitrate?.takeIf { it > 0 }
                        ?: if (rawBitrate > 0) rawBitrate else 0
                    val effectiveReplayGain = cachedMeta?.replayGainDb ?: 0f

                    val old = byId[id]
                    val same = old != null &&
                        old.title == title &&
                        old.artist == artist &&
                        old.album == album &&
                        old.durationMs == duration &&
                        old.dateAdded == added &&
                        old.albumArtUri == verifiedArtUri &&
                        old.sampleRate == effectiveSampleRate &&
                        old.bitrate == effectiveBitrate &&
                        old.replayGainDb == effectiveReplayGain

                    result += (old?.takeIf { same } ?: Song(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = duration,
                        contentUri = ContentUris.withAppendedId(collection, id),
                        albumArtUri = verifiedArtUri,
                        size = c.getLong(sizeCol),
                        relativePath = path,
                        dateAdded = added,
                        isFavorite = old?.isFavorite ?: false,
                        sampleRate = old?.sampleRate?.takeIf { it > 0 } ?: effectiveSampleRate,
                        bitrate = old?.bitrate?.takeIf { it > 0 } ?: effectiveBitrate,
                        replayGainDb = effectiveReplayGain
                    ))
                }
            }
        }

        return result
    }

    private fun Song.withFavorite(favorites: Set<Long>): Song {
        val favorite = favorites.contains(id)
        return if (isFavorite == favorite) this else copy(isFavorite = favorite)
    }

    private fun audioCollection(): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

    private companion object {
        const val RESCAN_WINDOW_MS = 1_200L
        const val MIN_DURATION_MS = 1_000L
        const val RECENT_LIMIT = 50
        const val UNKNOWN_TITLE = "Unknown Title"
        const val UNKNOWN_ARTIST = "Unknown Artist"
        const val UNKNOWN_ALBUM = "Unknown Album"
        const val UNKNOWN_ARTIST_TAG = "<unknown>"
        val SORT_ORDER = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")

        fun isVoiceNoteOrJunkAudio(
            path: String,
            title: String,
            durationMs: Long,
            minDurationMs: Long = MIN_DURATION_MS
        ): Boolean {
            if (path.isEmpty()) return false
            val p = path.lowercase()
            val t = title.lowercase()

            if (p.contains("whatsapp voice notes") ||
                p.contains("whatsapp business voice notes") ||
                p.contains(".whatsapp voice notes") ||
                p.contains("whatsapp/media/whatsapp voice notes") ||
                p.contains("whatsapp business/media/whatsapp business voice notes") ||
                (p.contains("com.whatsapp") && (p.contains("voice notes") || p.contains("/ptt/") || p.contains("opus")))
            ) {
                return true
            }

            val fileName = if (p.contains('/')) p.substringAfterLast('/') else p
            if (fileName.startsWith("ptt-") || t.startsWith("ptt-")) {
                return true
            }

            if ((p.contains("whatsapp") || p.contains("com.whatsapp")) &&
                (fileName.startsWith("aud-") || fileName.startsWith("ptt-")) &&
                (fileName.endsWith(".opus") || fileName.endsWith(".ogg") || fileName.endsWith(".m4a") || p.contains("voice") || durationMs < 60_000L)
            ) {
                return true
            }

            if (p.contains("telegram") && (p.contains("voice") || fileName.endsWith(".opus") || fileName.endsWith(".oga"))) {
                return true
            }

            if (p.contains("/sound_recorder/") ||
                p.contains("/voicerecorder/") ||
                p.contains("/call_recordings/") ||
                p.contains("/callrecordings/") ||
                p.contains("/call recording/") ||
                p.contains("/notifications/") ||
                p.contains("/ringtones/") ||
                p.contains("/alarms/")
            ) {
                return true
            }

            if (durationMs < minDurationMs) {
                return true
            }

            return false
        }
    }
}
