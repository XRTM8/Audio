package com.otium.audio.data.update

import android.content.Context
import com.otium.audio.BuildConfig
import com.otium.audio.R
import com.otium.audio.playback.PlaybackPersistence
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Int) : UpdateState
    data class ReadyToInstall(val info: UpdateInfo, val apkFile: File) : UpdateState
    data object UpToDate : UpdateState
    data class Error(val info: UpdateInfo?, val message: String) : UpdateState
}

/**
 * Centralized application-scoped update manager.
 * Survives UI sheet/screen dismissals and drives system notifications cleanly.
 */
object UpdateManager {

    private const val AUTO_CHECK_COOLDOWN_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _bannerUpdate = MutableStateFlow<UpdateInfo?>(null)
    val bannerUpdate: StateFlow<UpdateInfo?> = _bannerUpdate.asStateFlow()

    fun checkForUpdates(context: Context, force: Boolean = false) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        val current = _state.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return

        val appContext = context.applicationContext
        val persistence = PlaybackPersistence(appContext)
        val now = System.currentTimeMillis()
        if (!force && (now - persistence.getLastUpdateCheckMs()) < AUTO_CHECK_COOLDOWN_MS) {
            return
        }

        scope.launch {
            _state.value = UpdateState.Checking
            val cachedEtag = if (force) null else persistence.getUpdateEtag()
            val outcome = UpdateChecker.checkLatestReleaseWithEtag(
                currentVersion = BuildConfig.VERSION_NAME,
                cachedEtag = cachedEtag
            )
            persistence.saveLastUpdateCheckMs(System.currentTimeMillis())
            if (!outcome.etag.isNullOrBlank()) {
                persistence.saveUpdateEtag(outcome.etag)
            }

            val update = outcome.update
            if (update != null) {
                val skipped = persistence.getSkippedUpdateVersion()
                if (!force && skipped == update.versionName) {
                    _state.value = UpdateState.Idle
                    return@launch
                }
                _bannerUpdate.value = update
                _state.value = UpdateState.Available(update)
                if (!force) {
                    UpdateNotificationHelper.showUpdateAvailable(appContext, update)
                }
            } else {
                _state.value = if (force) UpdateState.UpToDate else UpdateState.Idle
            }
        }
    }

    fun startDownload(context: Context, info: UpdateInfo) {
        if (!BuildConfig.ENABLE_SELF_UPDATE) return
        if (_state.value is UpdateState.Downloading) return
        val appContext = context.applicationContext

        if (!info.isDirectApk) {
            UpdateChecker.openDownload(appContext, info.releasePageUrl)
            return
        }
        if (!UpdateInstaller.canInstallPackages(appContext)) {
            UpdateInstaller.requestInstallPermission(appContext)
            _state.value = UpdateState.Error(
                info = info,
                message = appContext.getString(R.string.settings_update_allow_install)
            )
            return
        }

        scope.launch {
            _state.value = UpdateState.Downloading(info, 0)
            var lastNotifiedPercent = -1
            UpdateNotificationHelper.showDownloadProgress(appContext, info.versionName, 0)

            val apk = UpdateInstaller.download(
                context = appContext,
                url = info.downloadUrl,
                expectedSha256 = info.sha256
            ) { percent ->
                _state.value = UpdateState.Downloading(info, percent)
                if (percent == 100 || percent - lastNotifiedPercent >= 3) {
                    lastNotifiedPercent = percent
                    UpdateNotificationHelper.showDownloadProgress(appContext, info.versionName, percent)
                }
            }

            if (apk == null) {
                UpdateNotificationHelper.cancel(appContext)
                _state.value = UpdateState.Error(
                    info = info,
                    message = appContext.getString(R.string.settings_update_download_failed)
                )
            } else {
                UpdateNotificationHelper.showReadyToInstall(appContext, info.versionName, apk)
                _state.value = UpdateState.ReadyToInstall(info, apk)
                if (!UpdateInstaller.install(appContext, apk)) {
                    _state.value = UpdateState.Error(
                        info = info,
                        message = appContext.getString(R.string.update_installer_failed)
                    )
                }
            }
        }
    }

    fun skipVersion(context: Context, versionName: String) {
        PlaybackPersistence(context.applicationContext).saveSkippedUpdateVersion(versionName)
        _bannerUpdate.value = null
        if (_state.value is UpdateState.Available) {
            _state.value = UpdateState.Idle
        }
        UpdateNotificationHelper.cancel(context.applicationContext)
    }

    fun dismissBanner() {
        _bannerUpdate.value = null
    }
}
