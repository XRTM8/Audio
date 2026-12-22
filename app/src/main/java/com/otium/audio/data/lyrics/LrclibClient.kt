package com.otium.audio.data.lyrics

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LrclibClient {

    private const val API_BASE = "https://lrclib.net/api/get"
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val READ_TIMEOUT_MS = 5_000

    private val negativeCache = androidx.collection.LruCache<Long, Boolean>(128)

    suspend fun fetchLyrics(
        context: Context,
        songId: Long,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        relativePath: String = "",
        contentUri: Uri? = null
    ): TrackLyrics? = withContext(Dispatchers.IO) {
        if (songId <= 0L || title.isBlank()) return@withContext null

        // 1. Check local .lrc file in the same directory as the audio file (Offline)
        if (relativePath.isNotBlank()) {
            try {
                val audioFile = File(relativePath)
                if (audioFile.exists()) {
                    val parentDir = audioFile.parentFile
                    val baseName = audioFile.nameWithoutExtension
                    val candidateLrc1 = File(parentDir, "$baseName.lrc")
                    val candidateLrc2 = File(parentDir, "${audioFile.name}.lrc")
                    val lrcFile = when {
                        candidateLrc1.exists() && candidateLrc1.length() > 0 -> candidateLrc1
                        candidateLrc2.exists() && candidateLrc2.length() > 0 -> candidateLrc2
                        else -> null
                    }
                    if (lrcFile != null) {
                        val content = com.otium.audio.data.io.BoundedTextReader.readFile(
                            lrcFile,
                            com.otium.audio.data.io.BoundedTextReader.MAX_LYRICS_BYTES
                        )
                        val parsed = content?.let { LrcParser.parse(it) }
                        if (parsed != null && parsed.lines.isNotEmpty()) return@withContext parsed
                    }
                }
            } catch (_: Exception) {}
        }

        // 2. Check local cached .lrc or plain .txt from previous downloads
        val cacheDir = File(context.cacheDir, "lyrics").apply { if (!exists()) mkdirs() }
        val cacheFile = File(cacheDir, "$songId.lrc")
        val plainCacheFile = File(cacheDir, "$songId.txt")
        if (cacheFile.exists() && cacheFile.length() > 0) {
            try {
                val cachedText = com.otium.audio.data.io.BoundedTextReader.readFile(
                    cacheFile,
                    com.otium.audio.data.io.BoundedTextReader.MAX_LYRICS_BYTES
                )
                val parsed = cachedText?.let { LrcParser.parse(it) }
                if (parsed != null && parsed.lines.isNotEmpty()) return@withContext parsed
            } catch (_: Exception) {}
        }
        if (plainCacheFile.exists() && plainCacheFile.length() > 0) {
            try {
                val plainText = com.otium.audio.data.io.BoundedTextReader.readFile(
                    plainCacheFile,
                    com.otium.audio.data.io.BoundedTextReader.MAX_LYRICS_BYTES
                )
                val lines = plainText?.lines()
                    ?.filter { it.isNotBlank() }
                    ?.map { LyricLine(0L, it.trim()) }
                    .orEmpty()
                if (lines.isNotEmpty()) return@withContext TrackLyrics(lines = lines, isSynced = false)
            } catch (_: Exception) {}
        }

        if (negativeCache.get(songId) == true) return@withContext null
        if (!com.otium.audio.playback.PlaybackPersistence(context).isOnlineLyricsEnabled()) {
            return@withContext null
        }

        // 4. Online Fetch from LRCLIB
        var connection: HttpURLConnection? = null
        try {
            val cleanTitle = cleanTrackName(title)
            val cleanArtist = cleanArtistName(artist)
            val durationSec = (durationMs / 1000L).coerceAtLeast(1L)

            val urlBuilder = StringBuilder(API_BASE)
                .append("?track_name=").append(URLEncoder.encode(cleanTitle, "UTF-8"))
            if (cleanArtist.isNotBlank() && !cleanArtist.equals("Unknown Artist", ignoreCase = true)) {
                urlBuilder.append("&artist_name=").append(URLEncoder.encode(cleanArtist, "UTF-8"))
            }
            if (durationSec > 10) {
                urlBuilder.append("&duration=").append(durationSec)
            }

            connection = (URL(urlBuilder.toString()).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "OtiumAudio/${com.otium.audio.BuildConfig.VERSION_NAME} (Android; Audiophile Player)")
                setRequestProperty("Accept", "application/json")
            }

            val responseCode = connection.responseCode
            if (responseCode == 200) {
                val reader = BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8))
                val response = reader.use {
                    val buf = CharArray(8192)
                    val sb = StringBuilder()
                    var total = 0
                    while (true) {
                        val n = it.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 512 * 1024) break
                        sb.append(buf, 0, n)
                    }
                    sb.toString()
                }

                val json = JSONObject(response)
                val synced = json.optString("syncedLyrics", "").trim()
                val plain = json.optString("plainLyrics", "").trim()

                if (synced.isNotEmpty()) {
                    cacheFile.writeText(synced)
                    trimLyricsCache(cacheDir)
                    val parsed = LrcParser.parse(synced)
                    if (parsed.lines.isNotEmpty()) return@withContext parsed
                } else if (plain.isNotEmpty()) {
                    plainCacheFile.writeText(plain)
                    trimLyricsCache(cacheDir)
                    val lines = plain.lines().filter { it.isNotBlank() }.map { LyricLine(0L, it.trim()) }
                    if (lines.isNotEmpty()) return@withContext TrackLyrics(lines = lines, isSynced = false)
                }
                negativeCache.put(songId, true)
            } else if (responseCode == 404) {
                negativeCache.put(songId, true)
            }
        } catch (_: Exception) {
            // Graceful handling of offline/network issues (do not poison negativeCache)
        } finally {
            connection?.disconnect()
        }

        null
    }

    private fun cleanTrackName(raw: String): String {
        return raw
            .replace(Regex("(?i)\\[(official|video|audio|lyrics?|hd|4k|hq|remastered?)[^\\]]*\\]"), "")
            .replace(Regex("(?i)\\((official|video|audio|lyrics?|hd|4k|hq|remastered?)[^)]*\\)"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun cleanArtistName(raw: String): String {
        return raw
            .replace(Regex("(?i)\\s+(feat\\.?|ft\\.?|featuring).*"), "")
            .trim()
    }

    private fun trimLyricsCache(cacheDir: File, maxFiles: Int = 200) {
        runCatching {
            val files = cacheDir.listFiles() ?: return
            if (files.size <= maxFiles) return
            files.sortBy { it.lastModified() }
            val toDelete = files.size - maxFiles
            for (i in 0 until toDelete) {
                files[i].delete()
            }
        }
    }
}
