package com.otium.audio.data.library

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.otium.audio.audio.dsp.AudioMetadataHelper
import com.otium.audio.data.model.Song
import com.otium.audio.data.repository.TagUpdateResult

/**
 * Handles Scoped Storage-safe audio tag editing via jaudiotagger + MediaStore updates.
 */
class TagWriter(
    private val context: Context,
    private val collection: Uri
) {
    private val resolver = context.contentResolver

    fun updateMetadata(
        song: Song?,
        songId: Long,
        title: String,
        artist: String,
        album: String
    ): TagUpdateResult {
        val uri = ContentUris.withAppendedId(collection, songId)

        // 1. Verify MediaStore write access first on Android 10+ so consent is requested before mutating anything
        try {
            resolver.openFileDescriptor(uri, "rw")?.close()
        } catch (sec: SecurityException) {
            return securityExceptionToResult(uri, sec)
        } catch (_: Throwable) {
            // Fall through to path/URI write attempt if PFD check isn't supported
        }

        // 2. Write audio tags via jaudiotagger (URI first, direct path fallback)
        var tagWriteSuccess = AudioMetadataHelper.writeAudioTagsUri(
            context = context,
            uri = uri,
            fallbackPath = song?.relativePath ?: "",
            title = title,
            artist = artist,
            album = album
        )
        if (!tagWriteSuccess && song != null && song.relativePath.isNotBlank()) {
            tagWriteSuccess = AudioMetadataHelper.writeAudioTags(song.relativePath, title, artist, album)
        }
        if (!tagWriteSuccess) {
            return TagUpdateResult.Failed
        }

        // 3. Update MediaStore row only after tags succeeded so both stay in sync
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, title)
            put(MediaStore.Audio.Media.ARTIST, artist)
            put(MediaStore.Audio.Media.ALBUM, album)
        }
        return try {
            if (resolver.update(uri, values, null, null) > 0) TagUpdateResult.Success else TagUpdateResult.Failed
        } catch (sec: SecurityException) {
            securityExceptionToResult(uri, sec)
        } catch (_: Throwable) {
            TagUpdateResult.Failed
        }
    }

    private fun securityExceptionToResult(uri: Uri, sec: SecurityException): TagUpdateResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sender = runCatching {
                MediaStore.createWriteRequest(resolver, listOf(uri)).intentSender
            }.getOrNull()
            if (sender != null) return TagUpdateResult.NeedsPermission(sender)
        } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
            return TagUpdateResult.NeedsPermission(sec.userAction.actionIntent.intentSender)
        }
        return TagUpdateResult.Failed
    }
}
