package com.otium.audio.data.library

/**
 * Filters out non-music local audio files (voice notes, call recordings, system sounds,
 * and tracks shorter than the configured minimum duration).
 */
object JunkAudioFilter {

    const val DEFAULT_MIN_DURATION_MS = 1_000L

    fun isVoiceNoteOrJunkAudio(
        path: String,
        title: String,
        durationMs: Long,
        minDurationMs: Long = DEFAULT_MIN_DURATION_MS
    ): Boolean {
        if (durationMs < minDurationMs) {
            return true
        }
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

        return false
    }
}
