package com.otium.audio.data.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JunkAudioFilterTest {

    @Test
    fun filtersVoiceNotesAndSystemAudio() {
        assertTrue(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Voice Notes/202648/PTT-20261201-WA0001.opus",
                "PTT-20261201-WA0001",
                15_000L
            )
        )
        assertTrue(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Telegram/Telegram Audio/voice_123.ogg",
                "voice_123",
                20_000L
            )
        )
        assertTrue(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Ringtones/ping.mp3",
                "ping",
                10_000L
            )
        )
        assertTrue(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Music/short.mp3",
                "short",
                500L,
                minDurationMs = 1_000L
            )
        )
    }

    @Test
    fun keepsRealMusicTracks() {
        assertFalse(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Music/Artist/Album/01 - Track.flac",
                "01 - Track",
                240_000L
            )
        )
        assertFalse(
            JunkAudioFilter.isVoiceNoteOrJunkAudio(
                "/storage/emulated/0/Download/song.mp3",
                "My Favorite Song",
                185_000L
            )
        )
    }
}
