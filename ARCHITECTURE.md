# Otium Audio — Architecture & Engineering Guardrails

This document captures the current repository structure, the invariants that prevent regressions of previously fixed bugs, and the exact verification commands required before releasing.

---

## 1. High-Level Structure

- **`di/AppContainer.kt`** — Lightweight manual DI container owned by `OtiumApplication`. Exposes `database`, `repository`, `gainCoordinator`, `musicController`, `equalizerController`, and `sleepTimerController`.
- **`playback/`** — Media3 playback engine, state, and DSP coordination:
  - `PlaybackService.kt` — `MediaSessionService`, `ExoPlayer`, `MediaSession`, `PlayerEventListener`, `rebuildPlayer`.
  - `PlaybackGainCoordinator.kt` — Single source of truth for `player.volume` (`crossfadeFactor * transportFadeFactor * sleepTimerFactor`).
  - `PlaybackNotificationHelper.kt` — Notification channel, `DefaultMediaNotificationProvider` builder, foreground promotion for widget starts, widget state updates.
  - `AudioEffectSessionBridge.kt` — Opens/closes internal equalizer binding and system `AudioEffect` broadcasts (`@OptIn(UnstableApi::class)`).
  - `MusicController.kt` — UI-facing MediaController client, queue management, progress ticker (`position: StateFlow<Long>`).
  - `EqualizerController.kt` — 10-band EQ state, presets, per-device profiles, and Auto-Headroom calculation (includes allowance for `clarity`, `reverb`, and `chorus`).
  - `SleepTimerController.kt` — Countdown / end-of-track timer driving `gainCoordinator.setSleepTimerFactor(...)`.
  - `PlaybackPersistence.kt` — `SharedPreferences` storage for queue, position, audio settings, visual preferences, update ETag/cooldown, and `isOnlineLyricsEnabled`.
- **`audio/dsp/`** — Pure-Kotlin DSP running inside Media3's `AudioSink`:
  - `OtiumAudioProcessor.kt` — Consistent state snapshot per `queueInput`, ~8ms parameter smoothing (prevents zipper noise), unified mono-compatible effects (`reverb`, `chorus`, `clarity`), stereo-only effects (`virtualizer`, `crossfeed`), stereo-linked peak limiter, and Float-only C1 soft saturator.
- **`data/`** — Local library, Room DB, backup, lyrics, and self-updater:
  - `library/MediaStoreScanner.kt` — Queries `MediaStore`, prioritizes `RELATIVE_PATH` + `DISPLAY_NAME` on Android 10+, keeps `DATA` as compatibility fallback.
  - `library/JunkAudioFilter.kt` — Excludes voice notes (WhatsApp/Telegram), recorders, ringtones, alarms, notifications, and tracks shorter than the configured minimum duration.
  - `library/TagWriter.kt` — Scoped Storage-safe tag editing via `jaudiotagger` + `MediaStore` sync.
  - `backup/LibraryBackupManager.kt` — Portable JSON export/import (`filePath` + legacy `path`), pure-Kotlin `matchSongId(...)` helper for JVM unit testing.
  - `local/dao/AudioDao.kt` — Uses `getAllTrackMetadataSummaries()` during scans to avoid loading bulky `waveformPeaks` CSV strings into memory.
  - `lyrics/LrclibClient.kt` — Uses `BuildConfig.VERSION_NAME` in `User-Agent` and respects `PlaybackPersistence.isOnlineLyricsEnabled()`.
  - `update/UpdateManager.kt`, `UpdateChecker.kt`, `UpdateInstaller.kt` — GitHub flavor self-updater with shared `UpdateChecker.isAllowedDownloadHost(...)` (enforced for both APKs and `SHA256SUMS.txt`), SHA-256 verification, and signing certificate matching.
- **`ui/`** — Jetpack Compose screens and components:
  - `MainActivity.kt` + `DisplayRefreshRateHelper.kt`.
  - `viewmodel/MusicViewModel.kt`, `MusicViewModelFactory.kt`, `MusicUiState.kt`.
  - `screens/HomeScreen.kt`, `HomeListViews.kt`, `HomeCategoryLists.kt`, `HomePlaylistsView.kt`.
  - `screens/NowPlayingScreen.kt`, `NowPlayingOverlays.kt`.
  - `components/EqualizerSheet.kt`, `EqPresetsStrip.kt`, `EqResponseCurveCard.kt`, `EqSpatialEffectsCard.kt`.
  - `components/SettingsSheet.kt`, `SettingsPrimitives.kt`.
  - `components/MiniPlayer.kt`, `MiniPlayerProgressBar.kt`.
  - `components/TrackSlider.kt`, `TrackSliderThumb.kt`.
  - `components/SongListItem.kt`, `SongListItemDecorations.kt`.
  - `theme/TactileMotion.kt` — Thread-safe `VisualStudiosPreferences` using `@Volatile` + `synchronized(this)` and `context.applicationContext`.

---

## 2. Hard Invariants (Do Not Break)

1. **Single volume writer:** Never write `player.volume` or `mediaController.volume` directly from crossfade, sleep timer, or micro-fades when `PlaybackGainCoordinator` is active. Always update the dedicated factor on `PlaybackGainCoordinator`.
2. **Single update checker:** `UpdateManager` is the only entry point for checking GitHub releases. Do not call `UpdateChecker` directly from `MusicViewModel` or screens (bypasses ETag, cooldown, and skipped versions).
3. **Single periodic `savePosition` writer:** Only `PlaybackService` saves playback position periodically (every 15s + pause/stop/destroy). Do not add a second periodic writer in `MusicController`.
4. **NowPlaying dismiss safety:** Never call `dragY.snapTo(0f)` inside `onDragStopped` when dismissing `NowPlayingScreen` — it snaps the sheet back to `y = 0` mid-exit. Guard dismissal with `isDismissing` and reset both `isDismissing` and `dragY` only when `transition.targetState == EnterExitState.Visible`.
5. **One-shot widget intent extra:** Always call `intent?.removeExtra(EXTRA_OPEN_NOW_PLAYING)` immediately after reading it in `MainActivity` so configuration changes do not reopen the player after the user closed it.
6. **Lifecycle-aware Compose collection:** Use `collectAsStateWithLifecycle()` in UI composables — never raw `collectAsState()`.
7. **Strict update host allowlist:** All update APK and `SHA256SUMS.txt` requests must pass `UpdateChecker.isAllowedDownloadHost(url)` (HTTPS + official GitHub hosts only).
8. **No `!!` in deferred Compose callbacks:** Capture nullable sheet/dialog state into a local `val` before passing it into lambdas.
9. **Pure-Kotlin helpers for JVM tests:** Android's `org.json` is stubbed when `unitTests.isReturnDefaultValues = true`. Keep matching/parsing logic in pure Kotlin functions (like `LibraryBackupManager.matchSongId`).
10. **Keep `enableV1Signing = false`:** `minSdk` is `26` (Android 8.0+); V2/V3/V4 signing is sufficient.
11. **Media3 opt-in annotation:** Keep `@OptIn(UnstableApi::class)` on any helper referencing `C.AUDIO_SESSION_ID_UNSET` or unstable Media3 APIs so `lintGithubRelease` / `lintPlaystoreRelease` pass.

---

## 3. Mandatory Verification Before Release

CI (`.github/workflows/release.yml`) and local checks must both pass:

```bash
./gradlew testGithubDebugUnitTest testPlaystoreDebugUnitTest --no-daemon
./gradlew lintGithubRelease lintPlaystoreRelease --no-daemon
```

---

## 4. Known Technical Debt (Honest Snapshot)

- **Large files still worth splitting further:** `NowPlayingScreen.kt` (1133 lines), `HomeScreen.kt` (851), `SettingsSheet.kt` (770), `MusicController.kt` (704), `PlaybackService.kt` (562), `MusicViewModel.kt` (534).
- **State granularity:** `MusicUiState` is still a single flat data class collected at the top of `MainActivity`; splitting into smaller flows will further reduce recomposition scope.
- **Scoped Storage fallback:** `MediaStoreScanner` still includes deprecated `MediaStore.Audio.Media.DATA` as a fallback for direct-path metadata/art helpers.
- **Test gaps:** No unit tests yet for `MusicViewModel`, `MusicController`, `PlaybackService`, or `UpdateInstaller`, and no instrumented Compose UI tests.
