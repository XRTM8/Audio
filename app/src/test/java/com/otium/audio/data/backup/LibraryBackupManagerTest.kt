package com.otium.audio.data.backup

import android.net.Uri
import com.otium.audio.data.local.dao.AudioDao
import com.otium.audio.data.model.Song
import com.otium.audio.playback.PlaybackPersistence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.Mockito.mock

class LibraryBackupManagerTest {

    private val manager = LibraryBackupManager(
        mock(AudioDao::class.java),
        mock(PlaybackPersistence::class.java)
    )

    private fun song(
        id: Long,
        title: String,
        artist: String,
        path: String,
        durationMs: Long = 180_000L
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = durationMs,
        contentUri = mock(Uri::class.java),
        albumArtUri = mock(Uri::class.java),
        size = 1024L,
        relativePath = path,
        dateAdded = 10L
    )

    private fun match(
        songs: List<Song>,
        rawId: Long = -1L,
        path: String = "",
        fileName: String = "",
        title: String = "",
        artist: String = "",
        durationMs: Long = 0L
    ): Long? {
        val byId = songs.associateBy { it.id }
        val byPath = songs.filter { it.relativePath.isNotBlank() }.associateBy { it.relativePath.lowercase() }
        val byFileName = songs.groupBy {
            it.relativePath.substringAfterLast('/').substringAfterLast('\\').lowercase()
        }
        val byTitleNorm = songs.groupBy { Song.normalizeForSearchFast(it.title) }
        return manager.matchSongId(rawId, path, fileName, title, artist, durationMs, byId, byPath, byFileName, byTitleNorm)
    }

    @Test
    fun matchesByPathWhenSongIdChangesAcrossDevices() {
        val songs = listOf(song(42L, "Night Drive", "Synth", "/storage/emulated/0/Music/night.flac"))
        assertEquals(42L, match(songs, rawId = 999L, path = "/storage/emulated/0/Music/night.flac"))
    }

    @Test
    fun matchesByFileNameAndDurationTolerance() {
        val songs = listOf(song(12L, "Echoes", "Band", "/sdcard/Music/echoes.mp3", durationMs = 200_000L))
        assertEquals(12L, match(songs, fileName = "echoes.mp3", durationMs = 201_500L))
        assertNull(match(songs, fileName = "echoes.mp3", durationMs = 120_000L))
    }

    @Test
    fun matchesByNormalizedArabicTitleAndArtist() {
        val songs = listOf(song(88L, "أغنية جميلة", "فنان", "/sdcard/Music/track.mp3", durationMs = 150_000L))
        assertEquals(88L, match(songs, title = "اغنيه جميله", artist = "فنان", durationMs = 150_000L))
    }
}
