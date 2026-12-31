package com.muvocal.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val androidChecker = UpdateChecker(UpdatePlatform.ANDROID)
    private val windowsChecker = UpdateChecker(UpdatePlatform.WINDOWS)

    @Test
    fun compareVersionsHandlesSemverOrdering() {
        assertTrue(VersionCompare.isNewer("0.8.0", "0.7.0"))
        assertTrue(VersionCompare.isNewer("1.10.0", "1.9.9"))
        assertTrue(VersionCompare.isNewer("2.0", "1.9.9"))
        assertFalse(VersionCompare.isNewer("0.7.0", "0.7.0"))
        assertFalse(VersionCompare.isNewer("0.7.0", "0.8.0"))
        assertEquals(0, VersionCompare.compare("v1.0.0", "1.0.0"))
        assertEquals(0, VersionCompare.compare("0.8.0-beta.1", "0.8.0"))
        assertEquals("1.2.3", VersionCompare.normalize(" v1.2.3+build"))
    }

    @Test
    fun parsePicksHighestMatchingPlatformRelease() {
        val body = """
            [
              {
                "tag_name": "windows-v9.9.9",
                "name": "Windows",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/windows-v9.9.9",
                "published_at": "2026-12-29T00:00:00Z",
                "prerelease": false,
                "draft": false,
                "body": "windows notes",
                "assets": [
                  {"name": "MuVocal-windows-9.9.9-setup.exe", "browser_download_url": "https://example.com/win.exe"}
                ]
              },
              {
                "tag_name": "android-v0.8.0",
                "name": "MuVocal Android v0.8.0",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/android-v0.8.0",
                "published_at": "2026-12-28T00:00:00Z",
                "prerelease": false,
                "draft": false,
                "body": "## 更新内容\n- 检查更新",
                "assets": [
                  {"name": "MuVocal-android-0.8.0.apk", "browser_download_url": "https://example.com/android-0.8.0.apk"}
                ]
              },
              {
                "tag_name": "android-v0.9.0",
                "name": "MuVocal Android v0.9.0",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/android-v0.9.0",
                "published_at": "2026-12-29T00:00:00Z",
                "prerelease": true,
                "draft": false,
                "body": "prerelease",
                "assets": []
              },
              {
                "tag_name": "android-v0.7.0",
                "name": "MuVocal Android v0.7.0",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/android-v0.7.0",
                "published_at": "2026-12-27T00:00:00Z",
                "prerelease": false,
                "draft": false,
                "body": "old",
                "assets": [
                  {"name": "MuVocal-android-0.7.0.apk", "browser_download_url": "https://example.com/android-0.7.0.apk"}
                ]
              }
            ]
        """.trimIndent()

        val result = androidChecker.parseResult(body, "0.7.0")
        assertTrue(result is UpdateCheckResult.Available)
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("0.8.0", info.latestVersion)
        assertEquals("0.7.0", info.currentVersion)
        assertEquals("https://example.com/android-0.8.0.apk", info.downloadUrl)
        assertEquals("https://github.com/bailichangchuan/muvocal/releases/tag/android-v0.8.0", info.releasePageUrl)
        assertTrue(info.releaseNotes.contains("检查更新"))
    }

    @Test
    fun parseReturnsUpToDateWhenLatestEqualsOrOlder() {
        val body = """
            [
              {
                "tag_name": "windows-v1.1.0",
                "name": "MuVocal Windows v1.1.0",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/windows-v1.1.0",
                "prerelease": false,
                "draft": false,
                "body": "",
                "assets": []
              }
            ]
        """.trimIndent()

        val same = windowsChecker.parseResult(body, "1.1.0")
        assertEquals(UpdateCheckResult.UpToDate("1.1.0"), same)

        val newerLocal = windowsChecker.parseResult(body, "1.2.0")
        assertEquals(UpdateCheckResult.UpToDate("1.1.0"), newerLocal)
    }

    @Test
    fun parseFallsBackToReleasePageWhenAssetMissing() {
        val body = """
            [
              {
                "tag_name": "windows-v1.1.0",
                "name": "MuVocal Windows v1.1.0",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/windows-v1.1.0",
                "prerelease": false,
                "draft": false,
                "body": "notes",
                "assets": [{"name": "other.zip", "browser_download_url": "https://example.com/other.zip"}]
              }
            ]
        """.trimIndent()

        val result = windowsChecker.parseResult(body, "1.0.0")
        val info = (result as UpdateCheckResult.Available).info
        assertEquals("https://github.com/bailichangchuan/muvocal/releases/tag/windows-v1.1.0", info.downloadUrl)
    }

    @Test
    fun tvPlatformPicksTvAssetFromSharedAndroidTag() {
        val body = """
            [
              {
                "tag_name": "android-v0.9.1",
                "name": "MuVocal Android v0.9.1",
                "html_url": "https://github.com/bailichangchuan/muvocal/releases/tag/android-v0.9.1",
                "prerelease": false,
                "draft": false,
                "body": "notes",
                "assets": [
                  {"name": "MuVocal-android-0.9.1.apk", "browser_download_url": "https://example.com/android.apk"},
                  {"name": "MuVocal-tv-0.9.1.apk", "browser_download_url": "https://example.com/tv.apk"}
                ]
              }
            ]
        """.trimIndent()

        val tvResult = UpdateChecker(UpdatePlatform.TV).parseResult(body, "0.9.0")
        val tvInfo = (tvResult as UpdateCheckResult.Available).info
        assertEquals("https://example.com/tv.apk", tvInfo.downloadUrl)

        val phoneInfo = (androidChecker.parseResult(body, "0.9.0") as UpdateCheckResult.Available).info
        assertEquals("https://example.com/android.apk", phoneInfo.downloadUrl)
    }

    @Test
    fun parseHandlesEmptyAndInvalidJson() {
        assertEquals(UpdateCheckResult.UpToDate(null), androidChecker.parseResult("[]", "0.7.0"))
        assertTrue(androidChecker.parseResult("not json", "0.7.0") is UpdateCheckResult.Failed)
    }
}
