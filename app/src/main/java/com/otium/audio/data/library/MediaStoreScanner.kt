package com.otium.audio.data.library

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.otium.audio.data.local.dao.AudioDao
import com.otium.audio.data.model.EncodingSanitizer
import com.otium.audio.data.model.Song
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Queries Android MediaStore for local audio tracks, prioritizing Scoped Storage
 * columns (`RELATIVE_PATH` + `DISPLAY_NAME`) on Android 10+ while keeping `DATA`
 * as a compatibility fallback for legacy devices and direct-path helpers.
 */
class MediaStoreScanner(
    private val context: Context,
    private val collection: Uri
) {
    private val resolver = context.contentResolver

    fun scan(
        previous: List<Song>,
        cachedMetaMap: Map<Long, AudioDao.TrackMetadataSummary>,
        blacklistedFolders: Set<String>,
        minDurationSeconds: Int,
        songDateModifiedMap: ConcurrentHashMap<Long, Long>
    ): List<Song> {
        val byId = previous.associateBy { it.id }
        val result = ArrayList<Song>(byId.size + 32)

        val blacklisted = blacklistedFolders
            .map { it.lowercase().trimEnd('/', '\\') }
            .filter { it.isNotBlank() }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
        }.toTypedArray()

        val effectiveMinMs = if (minDurationSeconds > 0) minDurationSeconds * 1000L else JunkAudioFilter.DEFAULT_MIN_DURATION_MS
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
                val displayNameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                @Suppress("DEPRECATION")
                val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val modifiedCol = c.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)

                val bitrateCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { c.getColumnIndex(MediaStore.Audio.Media.BITRATE) }.getOrDefault(-1)
                } else -1

                while (c.moveToNext()) {
                    val rawData = if (dataCol >= 0) c.getString(dataCol) ?: "" else ""
                    val scopedRelDir = if (relPathCol >= 0) c.getString(relPathCol) ?: "" else ""
                    val displayName = if (displayNameCol >= 0) c.getString(displayNameCol) ?: "" else ""
                    val path = rawData.ifBlank {
                        if (scopedRelDir.isNotBlank() || displayName.isNotBlank()) {
                            scopedRelDir + displayName
                        } else ""
                    }
                    val filterPath = (scopedRelDir + displayName).ifBlank { path }

                    val duration = c.getLong(durationCol)
                    val rawTitle = c.getString(titleCol) ?: UNKNOWN_TITLE
                    val title = EncodingSanitizer.sanitize(rawTitle)

                    if (JunkAudioFilter.isVoiceNoteOrJunkAudio(filterPath, title, duration, effectiveMinMs) ||
                        (filterPath != path && JunkAudioFilter.isVoiceNoteOrJunkAudio(path, title, duration, effectiveMinMs))
                    ) {
                        continue
                    }
                    if (blacklisted.isNotEmpty() && (path.isNotBlank() || filterPath.isNotBlank())) {
                        val lowerPath = path.lowercase()
                        val lowerRel = filterPath.lowercase()
                        val isBlocked = blacklisted.any { folder ->
                            lowerPath.startsWith("$folder/") || lowerPath.startsWith("$folder\\") ||
                                lowerRel.startsWith("$folder/") || lowerRel.startsWith("$folder\\")
                        }
                        if (isBlocked) continue
                    }

                    val id = c.getLong(idCol)
                    val dateModified = if (modifiedCol >= 0) c.getLong(modifiedCol) else 0L
                    songDateModifiedMap[id] = dateModified

                    val rawArtist = c.getString(artistCol)
                        ?.takeUnless { it == UNKNOWN_ARTIST_TAG } ?: UNKNOWN_ARTIST
                    val artist = EncodingSanitizer.sanitize(rawArtist)
                    val rawAlbum = c.getString(albumCol) ?: UNKNOWN_ALBUM
                    val album = EncodingSanitizer.sanitize(rawAlbum)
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

    private companion object {
        const val UNKNOWN_TITLE = "Unknown Title"
        const val UNKNOWN_ARTIST = "Unknown Artist"
        const val UNKNOWN_ALBUM = "Unknown Album"
        const val UNKNOWN_ARTIST_TAG = "<unknown>"
        val SORT_ORDER = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        val ALBUM_ART_URI: Uri = Uri.parse("content://media/external/audio/albumart")
    }
}
