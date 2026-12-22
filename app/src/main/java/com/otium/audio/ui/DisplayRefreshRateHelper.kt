package com.otium.audio.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * Window refresh-rate boost and runtime audio storage permission helpers.
 */
internal object DisplayRefreshRateHelper {

    fun enableHighRefreshRate(activity: Activity) {
        try {
            val window = activity.window
            val targetDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    window.decorView.display ?: activity.display
                } catch (_: Throwable) {
                    window.decorView.display
                }
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            } ?: return

            val modes = targetDisplay.supportedModes ?: emptyArray()
            val highest = modes.maxByOrNull { it.refreshRate }
            if (highest != null && highest.refreshRate >= 85f) {
                val lp = window.attributes
                var changed = false
                if (lp.preferredDisplayModeId != highest.modeId) {
                    lp.preferredDisplayModeId = highest.modeId
                    changed = true
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (lp.preferredRefreshRate != highest.refreshRate) {
                        lp.preferredRefreshRate = highest.refreshRate
                        changed = true
                    }
                }
                if (changed) {
                    window.attributes = lp
                }
            }
        } catch (_: Throwable) {
            // Graceful fallback if device vendor locks display attributes
        }
    }

    fun hasRequiredAudioPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
