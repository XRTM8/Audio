package com.otium.audio.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.annotation.StringRes
import com.otium.audio.R

/**
 * The kinds of output worth a separate curve. Detection is a priority list rather than a
 * query for "the active route", which Android only exposes for communication devices: the
 * highest priority device that is currently present wins.
 */
enum class OutputDevice(val key: String, @StringRes val labelResId: Int) {
    USB("usb", R.string.output_device_usb),
    BLUETOOTH("bluetooth", R.string.output_device_bluetooth),
    WIRED("wired", R.string.output_device_wired),
    SPEAKER("speaker", R.string.output_device_speaker);

    fun label(context: Context): String = context.getString(labelResId)

    companion object {
        fun detect(context: Context): OutputDevice {
            val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return SPEAKER

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                val activeDevice = runCatching {
                    manager.activePlaybackConfigurations
                        .firstOrNull { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_MEDIA }
                        ?.let { config ->
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                config.javaClass.getMethod("getAudioDeviceInfo").invoke(config) as? AudioDeviceInfo
                            } else null
                        }
                }.getOrNull()
                if (activeDevice != null) {
                    return mapDeviceType(activeDevice.type)
                }
            }

            val outputs = runCatching {
                manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            }.getOrDefault(emptyList())

            fun any(vararg types: Int) = outputs.any { it.type in types }

            return when {
                any(AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE) -> USB
                any(
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    26, // TYPE_BLE_HEADSET (API 31)
                    27  // TYPE_BLE_SPEAKER (API 31)
                ) -> BLUETOOTH
                any(
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_HEARING_AID
                ) -> WIRED
                else -> SPEAKER
            }
        }

        private fun mapDeviceType(type: Int): OutputDevice = when (type) {
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> USB
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, 26, 27 -> BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_HEARING_AID -> WIRED
            else -> SPEAKER
        }
    }
}
