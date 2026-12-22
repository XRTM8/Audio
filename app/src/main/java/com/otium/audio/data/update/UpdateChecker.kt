package com.otium.audio.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val releasePageUrl: String,
    val sha256: String? = null,
    val isDirectApk: Boolean = true
)

data class UpdateCheckOutcome(
    val update: UpdateInfo?,
    val etag: String? = null,
    val notModified: Boolean = false
)

object UpdateChecker {

    private const val GITHUB_API_URL = "https://api.github.com/repos/XRTM8/Audio/releases/latest"

    suspend fun checkLatestRelease(currentVersion: String): UpdateInfo? =
        checkLatestReleaseWithEtag(currentVersion, cachedEtag = null).update

    suspend fun checkLatestReleaseWithEtag(
        currentVersion: String,
        cachedEtag: String?
    ): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        if (!com.otium.audio.BuildConfig.ENABLE_SELF_UPDATE) {
            return@withContext UpdateCheckOutcome(update = null)
        }
        var connection: HttpURLConnection? = null
        try {
            val url = URL(GITHUB_API_URL)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github.v3+json")
                setRequestProperty("User-Agent", "Otium-Audio-App")
                if (!cachedEtag.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", cachedEtag)
                }
            }

            val code = connection.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                return@withContext UpdateCheckOutcome(update = null, etag = cachedEtag, notModified = true)
            }

            if (code == HttpURLConnection.HTTP_OK) {
                val responseEtag = connection.getHeaderField("ETag")
                val response = connection.inputStream.use { stream ->
                    com.otium.audio.data.io.BoundedTextReader.readStream(
                        stream,
                        com.otium.audio.data.io.BoundedTextReader.MAX_API_JSON_BYTES
                    )
                } ?: return@withContext UpdateCheckOutcome(update = null)
                val json = JSONObject(response)

                val tagName = json.optString("tag_name", "").removePrefix("v").trim()
                val htmlUrl = json.optString("html_url", "")
                val body = formatReleaseNotes(json.optString("body", ""))

                // Find APK asset matching device ABIs in priority order, plus SHA256SUMS.txt
                val supportedAbis = android.os.Build.SUPPORTED_ABIS.orEmpty()
                var bestAbiRank = Int.MAX_VALUE
                var downloadUrl = ""
                var chosenAssetName = ""
                var universalUrl = ""
                var universalName = ""
                var fallbackUrl = ""
                var fallbackName = ""
                var checksumsUrl = ""
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        val assetUrl = asset.optString("browser_download_url", "")
                        if (!assetUrl.startsWith("https://")) continue

                        if (name.equals("SHA256SUMS.txt", ignoreCase = true)) {
                            checksumsUrl = assetUrl
                            continue
                        }
                        if (!name.endsWith(".apk")) continue
                        if (name.contains("playstore", ignoreCase = true)) continue

                        val matchedRank = supportedAbis.indexOfFirst { abi -> name.contains(abi, ignoreCase = true) }
                        when {
                            matchedRank >= 0 && matchedRank < bestAbiRank -> {
                                bestAbiRank = matchedRank
                                downloadUrl = assetUrl
                                chosenAssetName = name
                            }
                            name.contains("universal", ignoreCase = true) -> {
                                universalUrl = assetUrl
                                universalName = name
                            }
                            fallbackUrl.isEmpty() -> {
                                fallbackUrl = assetUrl
                                fallbackName = name
                            }
                        }
                    }
                }
                if (downloadUrl.isEmpty() && universalUrl.isNotEmpty()) {
                    downloadUrl = universalUrl
                    chosenAssetName = universalName
                } else if (downloadUrl.isEmpty() && fallbackUrl.isNotEmpty()) {
                    downloadUrl = fallbackUrl
                    chosenAssetName = fallbackName
                }

                val expectedSha256 = if (checksumsUrl.isNotEmpty() && chosenAssetName.isNotEmpty()) {
                    fetchExpectedSha256(checksumsUrl, chosenAssetName)
                } else null

                if (isNewerVersion(tagName, currentVersion.removePrefix("v").trim())) {
                    val hasDirectApk = downloadUrl.startsWith("https://") &&
                        downloadUrl.endsWith(".apk") &&
                        !expectedSha256.isNullOrBlank()
                    return@withContext UpdateCheckOutcome(
                        update = UpdateInfo(
                            versionName = "v$tagName",
                            releaseNotes = body,
                            downloadUrl = if (hasDirectApk) downloadUrl else htmlUrl,
                            releasePageUrl = htmlUrl,
                            sha256 = expectedSha256,
                            isDirectApk = hasDirectApk
                        ),
                        etag = responseEtag
                    )
                }
                return@withContext UpdateCheckOutcome(update = null, etag = responseEtag)
            } else {
                // Zero-rate-limit fallback via GitHub web redirect
                val redirectConn = (URL("https://github.com/XRTM8/Audio/releases/latest").openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "HEAD"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", "Otium-Audio-App")
                }
                try {
                    val location = redirectConn.getHeaderField("Location").orEmpty()
                    val tagName = location.substringAfterLast("/tag/", "").trim()
                    if (tagName.isNotEmpty() && isNewerVersion(tagName, currentVersion)) {
                        val releaseUrl = "https://github.com/XRTM8/Audio/releases/tag/$tagName"
                        return@withContext UpdateCheckOutcome(
                            update = UpdateInfo(
                                versionName = if (tagName.startsWith("v")) tagName else "v$tagName",
                                releaseNotes = "",
                                downloadUrl = releaseUrl,
                                releasePageUrl = releaseUrl,
                                sha256 = null,
                                isDirectApk = false
                            )
                        )
                    }
                } finally {
                    runCatching { redirectConn.disconnect() }
                }
            }
        } catch (_: Exception) {
            // Silently fail if offline or network unavailable
        } finally {
            runCatching { connection?.disconnect() }
        }
        UpdateCheckOutcome(update = null)
    }

    private fun formatReleaseNotes(raw: String): String {
        return raw
            .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            .replace("**", "")
            .replace("`", "")
            .trim()
            .take(800)
    }

    internal fun isAllowedDownloadHost(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return false
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host.endsWith(".githubusercontent.com")
    }

    private fun fetchExpectedSha256(checksumsUrl: String, assetName: String): String? {
        if (!isAllowedDownloadHost(checksumsUrl)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(checksumsUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 5_000
                readTimeout = 5_000
                setRequestProperty("User-Agent", "Otium-Audio-App")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            val text = conn.inputStream.use { stream ->
                com.otium.audio.data.io.BoundedTextReader.readStream(
                    stream,
                    com.otium.audio.data.io.BoundedTextReader.MAX_CHECKSUM_BYTES
                )
            } ?: return null
            text.lineSequence()
                .map { it.trim() }
                .firstOrNull { line ->
                    val nameToken = line.split(Regex("\\s+")).lastOrNull()?.removePrefix("*")
                    nameToken == assetName
                }
                ?.substringBefore(' ')
                ?.trim()
                ?.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' } }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val cleanRemote = remote.removePrefix("v").trim().substringBefore('-')
        val cleanCurrent = current.removePrefix("v").trim().substringBefore('-')
        if (cleanRemote.isBlank() || cleanCurrent.isBlank()) return false
        val remoteParts = cleanRemote.split(".").mapNotNull { it.toIntOrNull() }
        val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

        val length = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until length) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    fun openDownload(context: Context, url: String) {
        if (!url.startsWith("https://")) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }
}
