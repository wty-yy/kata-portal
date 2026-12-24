package io.katastack.portal.update

import io.katastack.portal.model.AppSettings
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    @Test
    fun `SemVerComparator compares standard, v-prefixed, and prerelease versions accurately`() {
        assertTrue(SemVerComparator.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVerComparator.isNewer("1.2.0", "v1.1.9"))
        assertTrue(SemVerComparator.isNewer("2.0.0", "1.99.99"))
        assertFalse(SemVerComparator.isNewer("v1.0.0", "1.0.0"))
        assertFalse(SemVerComparator.isNewer("0.9.9", "1.0.0"))

        // Pre-release ordering per SemVer 2.0.0
        assertTrue(SemVerComparator.isNewer("1.2.0", "1.2.0-rc.1"))
        assertFalse(SemVerComparator.isNewer("1.2.0-rc.1", "1.2.0"))
        assertTrue(SemVerComparator.isNewer("v1.2.0-rc.2", "1.2.0-rc.1"))
        assertTrue(SemVerComparator.isNewer("1.2.0-rc.10", "1.2.0-rc.2"))
        assertTrue(SemVerComparator.isNewer("1.2.0-beta.1", "1.2.0-alpha.9"))
        assertTrue(SemVerComparator.isNewer("v1.2.0-rc.1+build.42", "1.1.9"))
    }

    @Test
    fun `applyMirrorPrefix handles blank, trailing slash, missing scheme, and double-prefix prevention`() {
        val raw = "https://github.com/wty-yy/kata-portal/releases/download/v1.1.0/kata-portal-v1.1.0.apk"

        assertEquals(raw, AppUpdateManager.applyMirrorPrefix(raw, ""))
        assertEquals(raw, AppUpdateManager.applyMirrorPrefix(raw, "   "))
        assertEquals(
            "https://gh-proxy.com/$raw",
            AppUpdateManager.applyMirrorPrefix(raw, "https://gh-proxy.com/"),
        )
        assertEquals(
            "https://gh-proxy.com/$raw",
            AppUpdateManager.applyMirrorPrefix(raw, "https://gh-proxy.com"),
        )
        assertEquals(
            "https://gh-proxy.com/$raw",
            AppUpdateManager.applyMirrorPrefix(raw, "gh-proxy.com"),
        )
        // Avoid double prefixing
        val alreadyMirrored = "https://gh-proxy.com/$raw"
        assertEquals(
            alreadyMirrored,
            AppUpdateManager.applyMirrorPrefix(alreadyMirrored, "https://gh-proxy.com/"),
        )
    }

    @Test
    fun `parseSha256Sums extracts matching digest for standard, binary-star, and bare formats`() {
        val sha1 = "a".repeat(64)
        val sha2 = "B".repeat(64)
        val multiLine = """
            # Release checksums
            $sha1  kata-portal-v1.1.0.apk
            $sha2 *dist/app-debug.apk
        """.trimIndent()

        assertEquals(sha1, AppUpdateManager.parseSha256Sums(multiLine, "kata-portal-v1.1.0.apk"))
        assertEquals("b".repeat(64), AppUpdateManager.parseSha256Sums(multiLine, "app-debug.apk"))
        assertNull(AppUpdateManager.parseSha256Sums(multiLine, "other.apk"))
        assertEquals(sha1, AppUpdateManager.parseSha256Sums(sha1, "anything.apk"))
    }

    @Test
    fun `selectBestApkAsset prefers versioned kata-portal release apk over debug apk`() {
        val assets = listOf(
            GitHubReleaseAsset(name = "SHA256SUMS.txt", browserDownloadUrl = "https://example.com/SHA256SUMS.txt"),
            GitHubReleaseAsset(name = "app-debug.apk", browserDownloadUrl = "https://example.com/app-debug.apk"),
            GitHubReleaseAsset(name = "kata-portal-v1.2.0.apk", browserDownloadUrl = "https://example.com/kata-portal-v1.2.0.apk"),
            GitHubReleaseAsset(name = "app-release.apk", browserDownloadUrl = "https://example.com/app-release.apk"),
        )
        val best = AppUpdateManager.selectBestApkAsset(assets)
        assertEquals("kata-portal-v1.2.0.apk", best?.name)
    }

    @Test
    fun `shouldAutoCheck enforces autoCheckUpdates toggle and 24h throttle window`() {
        val now = 1_700_000_000_000L
        assertFalse(AppUpdateManager.shouldAutoCheck(AppSettings(autoCheckUpdates = false, lastUpdateCheckAt = 0L), now))
        assertTrue(AppUpdateManager.shouldAutoCheck(AppSettings(autoCheckUpdates = true, lastUpdateCheckAt = 0L), now))
        assertFalse(
            AppUpdateManager.shouldAutoCheck(
                AppSettings(autoCheckUpdates = true, lastUpdateCheckAt = now - 60_000L),
                now,
            ),
        )
        assertTrue(
            AppUpdateManager.shouldAutoCheck(
                AppSettings(autoCheckUpdates = true, lastUpdateCheckAt = now - AppUpdateManager.AUTO_CHECK_INTERVAL_MS),
                now,
            ),
        )
    }

    @Test
    fun `checkForUpdate handles 404 NoReleasesYet, UpToDate, and UpdateAvailable with SHA256SUMS`() = runTest {
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("/").toString().trimEnd('/')
            val manager = AppUpdateManager(
                context = null,
                githubRepo = "wty-yy/kata-portal",
                currentVersionName = "1.0.0",
                apiBaseUrl = baseUrl,
            )

            // 1. 404 -> NoReleasesYet
            server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
            val noRelease = manager.checkForUpdate()
            assertTrue(noRelease is UpdateCheckResult.NoReleasesYet)

            // 2. Same version -> UpToDate
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "tag_name": "v1.0.0",
                      "name": "Kata Portal v1.0.0",
                      "body": "Initial release",
                      "published_at": "2026-12-24T12:00:00Z",
                      "html_url": "https://github.com/wty-yy/kata-portal/releases/tag/v1.0.0",
                      "assets": [
                        {
                          "name": "kata-portal-v1.0.0.apk",
                          "size": 2800000,
                          "browser_download_url": "$baseUrl/download/kata-portal-v1.0.0.apk"
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
            )
            val upToDate = manager.checkForUpdate()
            assertTrue(upToDate is UpdateCheckResult.UpToDate)
            assertEquals("1.0.0", (upToDate as UpdateCheckResult.UpToDate).latestVersion)

            // 3. Newer version + SHA256SUMS.txt -> UpdateAvailable with parsed expectedSha256
            val expectedHash = "0123456789abcdef".repeat(4)
            server.enqueue(
                MockResponse().setResponseCode(200).setBody(
                    """
                    {
                      "tag_name": "v1.1.0",
                      "name": "Kata Portal v1.1.0",
                      "body": "- Auto update\n- Signed release",
                      "published_at": "2026-12-25T08:00:00Z",
                      "html_url": "https://github.com/wty-yy/kata-portal/releases/tag/v1.1.0",
                      "assets": [
                        {
                          "name": "kata-portal-v1.1.0.apk",
                          "size": 2950000,
                          "browser_download_url": "$baseUrl/download/kata-portal-v1.1.0.apk"
                        },
                        {
                          "name": "SHA256SUMS.txt",
                          "size": 90,
                          "browser_download_url": "$baseUrl/download/SHA256SUMS.txt"
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
            )
            server.enqueue(
                MockResponse().setResponseCode(200).setBody("$expectedHash  kata-portal-v1.1.0.apk\n"),
            )

            val available = manager.checkForUpdate()
            assertTrue(available is UpdateCheckResult.UpdateAvailable)
            val info = (available as UpdateCheckResult.UpdateAvailable).info
            assertEquals("v1.1.0", info.tagName)
            assertEquals("1.1.0", info.versionName)
            assertEquals("kata-portal-v1.1.0.apk", info.apkFileName)
            assertEquals(2950000L, info.apkSizeBytes)
            assertNotNull(info.expectedSha256)
            assertEquals(expectedHash, info.expectedSha256)
        } finally {
            server.shutdown()
        }
    }
}
