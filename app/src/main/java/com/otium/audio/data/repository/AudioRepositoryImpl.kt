package com.otium.audio.data.repository

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.provider.MediaStore
import com.otium.audio.audio.dsp.AudioMetadataHelper
import com.otium.audio.data.backup.LibraryBackupManager
import com.otium.audio.data.library.MediaStoreScanner
import com.otium.audio.data.library.TagWriter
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
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

@OptIn(FlowPreview::class)
class AudioRepositoryImpl(
    private val context: Context,
    private val audioDao: AudioDao,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : AudioRepository {

    private val resolver = context.contentResolver
    private val collection: Uri = audioCollection()
    private val persistence by lazy { PlaybackPersistence(context) }
    private val backupManager by lazy { LibraryBackupManager(audioDao, persistence) }
    private val tagWriter by lazy { TagWriter(context, collection) }
    private val mediaScanner by lazy { MediaStoreScanner(context, collection) }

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
    @Volatile private var lastScanTimeMs: Long = 0L

    private fun updateLibrary(newSongs: List<Song>) {
        songs.value = newSongs

        artExtractionJob?.cancel()
        if (newSongs.isNotEmpty()) {
            val ctx = context
            artExtractionJob = scope.launch(Dispatchers.IO) {
                delay(5000L)
                val embeddedCacheDir = File(ctx.cacheDir, "embedded_art")

                val validIds = newSongs.map { it.id }
                val validIdSet = validIds.toHashSet()
                if (embeddedCacheDir.isDirectory) {
                    val files = embeddedCacheDir.listFiles()
                    var totalBytes = 0L
                    files?.forEach { file ->
                        val id = file.name.removeSuffix(".jpg").toLongOrNull()
                        if (id != null && id !in validIdSet) {
                            file.delete()
                        } else {
                            totalBytes += file.length()
                        }
                    }
                    if (totalBytes > MAX_EMBEDDED_ART_CACHE_BYTES && files != null) {
                        val remaining = files.filter { it.exists() }.sortedBy { it.lastModified() }
                        for (oldFile in remaining) {
                            if (totalBytes <= MAX_EMBEDDED_ART_CACHE_BYTES) break
                            val len = oldFile.length()
                            if (oldFile.delete()) totalBytes -= len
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
                    audioDao.getAllTrackMetadataSummaries().associateBy { it.songId }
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
                val newMetaMap = HashMap<Long, AudioMetadataHelper.AudioFileDetails>()
                val entitiesToSave = ArrayList<TrackMetadataEntity>(toScan.size.coerceAtMost(50))

                withContext(Dispatchers.IO.limitedParallelism(1)) {
                    for (song in toScan) {
                        if (!isActive) break
                        val details = runCatching {
                            AudioMetadataHelper.readAudioMetadata(song.relativePath)
                        }.getOrNull()

                        val existing = cachedMeta[song.id]
                        val existingWaveform = if (existing != null) {
                            runCatching { audioDao.getTrackMetadata(song.id)?.waveformPeaks ?: "" }.getOrDefault("")
                        } else ""
                        val artFile = File(embeddedCacheDir, "${song.id}.jpg")
                        var hasArt = existing?.hasEmbeddedArt ?: true
                        if (!artFile.exists() && hasArt) {
                            val ok = AudioMetadataHelper.extractEmbeddedArtwork(song.relativePath, artFile.absolutePath)
                            if (ok) {
                                newArtworkMap[song.id] = Uri.fromFile(artFile)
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
                                waveformPeaks = existingWaveform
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
            if (trimmed.isBlank()) list else fallbackSearch(list, trimmed)
        }

    private fun fallbackSearch(list: List<Song>, query: String): List<Song> {
        val normalizedQuery = Song.normalizeForSearchFast(query)
        val queryNoSpaces = normalizedQuery.replace(" ", "")
        val tokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return list

        val result = ArrayList<Song>()
        for (song in list) {
            val target = song.normalizedSearchTarget
            val targetNoSpaces = song.normalizedSearchTargetNoSpaces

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
        val result = tagWriter.updateMetadata(song, songId, title, artist, album)
        if (result is TagUpdateResult.Success) {
            songs.value = songs.value.map { s ->
                if (s.id == songId) s.copy(title = title, artist = artist, album = album) else s
            }
            refresh()
        }
        result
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

    override fun release() {
        artExtractionJob?.cancel()
        artExtractionJob = null
        runCatching { resolver.unregisterContentObserver(observer) }
        runCatching { observerThread.quitSafely() }
        runCatching { scanExecutor.shutdownNow() }
    }

    override suspend fun exportBackupJson(): String = withContext(io) {
        backupManager.exportJson(songs.value)
    }

    override suspend fun importBackupJson(jsonString: String): Boolean = withContext(io) {
        backupManager.importJson(jsonString, songs.value)
    }

    private suspend fun readLibrary(previous: List<Song>): List<Song> {
        val cachedMetaMap = runCatching {
            withContext(io) { audioDao.getAllTrackMetadataSummaries().associateBy { it.songId } }
        }.getOrDefault(emptyMap())
        return mediaScanner.scan(
            previous = previous,
            cachedMetaMap = cachedMetaMap,
            blacklistedFolders = persistence.getBlacklistedFolders(),
            minDurationSeconds = getMinDurationSeconds(),
            songDateModifiedMap = songDateModifiedMap
        )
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
        const val RECENT_LIMIT = 50
        const val MAX_EMBEDDED_ART_CACHE_BYTES = 32L * 1024L * 1024L
    }
}
