package com.otium.audio.data.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerAllowlistTest {

    @Test
    fun allowsOfficialGithubHttpsHostsOnly() {
        assertTrue(UpdateChecker.isAllowedDownloadHost("https://github.com/XRTM8/Audio/releases/download/v8.3.0/app.apk"))
        assertTrue(UpdateChecker.isAllowedDownloadHost("https://objects.githubusercontent.com/some/asset"))
        assertTrue(UpdateChecker.isAllowedDownloadHost("https://api.github.com/repos/XRTM8/Audio/releases/latest"))
    }

    @Test
    fun rejectsInsecureAndSpoofedHosts() {
        assertFalse(UpdateChecker.isAllowedDownloadHost("http://github.com/XRTM8/Audio/releases/download/v8.3.0/app.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadHost("https://github.com.evil.example/app.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadHost("https://evil-githubusercontent.com/app.apk"))
        assertFalse(UpdateChecker.isAllowedDownloadHost("https://example.com/SHA256SUMS.txt"))
        assertFalse(UpdateChecker.isAllowedDownloadHost(""))
    }
}
