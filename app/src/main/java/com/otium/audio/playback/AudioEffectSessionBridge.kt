package com.otium.audio.playback

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.otium.audio.OtiumApplication

/**
 * Bridges ExoPlayer's audio session ID to both Otium's internal equalizer
 * and Android system AudioEffect control sessions (Dolby Atmos, Dirac, etc.).
 */
@OptIn(UnstableApi::class)
internal object AudioEffectSessionBridge {

    private const val TAG = "AudioEffectSession"

    fun open(context: Context, audioSessionId: Int): Int {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) {
            return C.AUDIO_SESSION_ID_UNSET
        }
        Log.i(TAG, "Opening AudioEffect session: $audioSessionId")

        try {
            (context.applicationContext as? OtiumApplication)?.equalizerController?.bindAudioSession(audioSessionId)
        } catch (e: Throwable) {
            Log.w(TAG, "Error binding internal equalizer session: ${e.message}")
        }

        try {
            val intent = Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            }
            context.sendBroadcast(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Error broadcasting ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
        return audioSessionId
    }

    fun close(context: Context, audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == C.AUDIO_SESSION_ID_UNSET) return
        try {
            val intent = Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            }
            context.sendBroadcast(intent)
        } catch (e: Throwable) {
            Log.w(TAG, "Error broadcasting ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION", e)
        }
    }
}
