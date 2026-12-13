package com.otium.audio.audio.dsp

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File

/**
 * Pure Kotlin/JVM audio metadata reader, embedded artwork extractor, and tag writer.
 * Replaces native JNI scanning/tagging with zero-native-dependency Android + jaudiotagger APIs.
 */
object AudioMetadataHelper {

    data class AudioFileDetails(
        val bitrate: Int,
        val sampleRate: Int,
        val channels: Int,
        val format: String,
        val durationMs: Long,
        val replayGainDb: Float,
        val title: String? = null,
        val artist: String? = null,
        val album: String? = null
    )

    fun readAudioMetadata(filePath: String): AudioFileDetails? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return null

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            val bitrateBps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            var sampleRate = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            } else 0
            var channels = 2
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val ext = file.extension.uppercase().ifBlank { "AUDIO" }

            if (sampleRate <= 0) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(filePath)
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/")) {
                            if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                            break
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    runCatching { extractor.release() }
                }
            }

            AudioFileDetails(
                bitrate = if (bitrateBps > 0) bitrateBps / 1000 else 0,
                sampleRate = sampleRate,
                channels = channels,
                format = ext,
                durationMs = durationMs,
                replayGainDb = 0f,
                title = title,
                artist = artist,
                album = album
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun extractEmbeddedArtwork(filePath: String, outputPath: String): Boolean {
        if (filePath.isBlank() || outputPath.isBlank()) return false
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return false

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            val artBytes = retriever.embeddedPicture ?: return false
            if (artBytes.isEmpty()) return false
            val outFile = File(outputPath)
            outFile.parentFile?.mkdirs()
            outFile.writeBytes(artBytes)
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun extractLyrics(filePath: String): String? {
        if (filePath.isBlank()) return null
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return null
        return try {
            val audioFile = AudioFileIO.read(file)
            audioFile.tag?.getFirst(FieldKey.LYRICS)?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun writeAudioTagsUri(
        context: Context,
        uri: Uri,
        fallbackPath: String,
        title: String,
        artist: String,
        album: String
    ): Boolean {
        val ext = fallbackPath.substringAfterLast('.', "").lowercase().ifBlank { "mp3" }
        val tempFile = File(context.cacheDir, "tag_edit_${System.currentTimeMillis()}.$ext")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return false

            if (!writeTagsToFile(tempFile, title, artist, album)) {
                return false
            }

            context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                tempFile.inputStream().use { input -> input.copyTo(output) }
            } ?: return false

            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    fun writeAudioTags(filePath: String, title: String, artist: String, album: String): Boolean {
        if (filePath.isBlank()) return false
        val file = File(filePath)
        if (!file.exists() || !file.canWrite()) return false
        return writeTagsToFile(file, title, artist, album)
    }

    private fun writeTagsToFile(file: File, title: String, artist: String, album: String): Boolean {
        return try {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tagOrCreateAndSetDefault
            tag.setField(FieldKey.TITLE, title)
            tag.setField(FieldKey.ARTIST, artist)
            tag.setField(FieldKey.ALBUM, album)
            audioFile.commit()
            true
        } catch (_: Throwable) {
            false
        }
    }
}
