package com.otium.audio.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks_metadata_cache")
data class TrackMetadataEntity(
    @PrimaryKey
    val songId: Long,
    val dateModified: Long = 0L,
    val sampleRate: Int = 0,
    val bitrate: Int = 0,
    val format: String = "",
    val hasEmbeddedArt: Boolean = false,
    val replayGainDb: Float = 0f,
    val waveformPeaks: String = "" // Comma-separated normalized 0..1 floats
)
