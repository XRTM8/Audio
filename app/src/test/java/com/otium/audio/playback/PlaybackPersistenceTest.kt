package com.otium.audio.playback

import android.content.Context
import android.content.SharedPreferences
import org.junit.Test
import org.mockito.Mockito.anyBoolean
import org.mockito.Mockito.anyInt
import org.mockito.Mockito.anyLong
import org.mockito.Mockito.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`

class PlaybackPersistenceTest {

    @Test
    fun savePositionAndIndex_respectsSyncFlag() {
        val context = mock(Context::class.java)
        val prefs = mock(SharedPreferences::class.java)
        val editor = mock(SharedPreferences.Editor::class.java)

        `when`(context.getSharedPreferences(anyString(), anyInt())).thenReturn(prefs)
        `when`(prefs.edit()).thenReturn(editor)
        `when`(editor.putLong(anyString(), anyLong())).thenReturn(editor)
        `when`(editor.putInt(anyString(), anyInt())).thenReturn(editor)

        val persistence = PlaybackPersistence(context)

        persistence.savePosition(12_345L, sync = true)
        verify(editor).commit()
        verify(editor, never()).apply()

        persistence.saveIndex(3, sync = false)
        verify(editor).apply()
    }

    @Test
    fun squigglyScrubber_persistsPreference() {
        val context = mock(Context::class.java)
        val prefs = mock(SharedPreferences::class.java)
        val editor = mock(SharedPreferences.Editor::class.java)

        `when`(context.getSharedPreferences(anyString(), anyInt())).thenReturn(prefs)
        `when`(prefs.edit()).thenReturn(editor)
        `when`(editor.putBoolean(anyString(), anyBoolean())).thenReturn(editor)
        `when`(prefs.getBoolean("squiggly_scrubber", true)).thenReturn(false)

        val persistence = PlaybackPersistence(context)
        persistence.saveSquigglyScrubber(false)
        verify(editor).putBoolean("squiggly_scrubber", false)
        verify(editor).apply()
        org.junit.Assert.assertFalse(persistence.isSquigglyScrubberEnabled())
    }
}
