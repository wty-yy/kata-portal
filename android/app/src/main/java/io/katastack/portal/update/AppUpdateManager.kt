package io.katastack.portal.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import io.katastack.portal.BuildConfig
import io.katastack.portal.data.PortalJson
import io.katastack.portal.model.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

class AppUpdateManager(
    private val context: Context? = null,
    private val okHttpClient: OkHttpClient = defaultOkHttpClient(),
    private val githubRepo: String = BuildConfig.GITHUB_REPO,
    private val currentVersionName: String = BuildConfig.VERSION_NAME,
    private val apiBaseUrl: String = "https://api.github.com",
    private val json: Json = PortalJson,
) {
    companion object {
        const val AUTO_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L
        private const val UPDATES_SUBDIR = "updates"
        private val SHA256_LINE_REGEX = Regex("""^([0-9a-fA-F]{64})\s+\*?(.+)$""")
        private val SHA256_BARE_REGEX = Regex("""^[0-9a-fA-F]{64}$""")

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun shouldAutoCheck(
            settings: AppSettings,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (!settings.autoCheckUpdates) return false
            if (settings.lastUpdateCheckAt <= 0L) return true
            val elapsed = nowMs - settings.lastUpdateCheckAt
            return elapsed < 0L || elapsed >= AUTO_CHECK_INTERVAL_MS
        }

        /**
         * Prepends an optional GitHub download mirror prefix (e.g. `https://gh-proxy.com/`)
         * to [rawUrl], preventing duplicate prefixing and handling missing trailing slashes.
         */
        fun applyMirrorPrefix(rawUrl: String, mirrorPrefix: String?): String {
            val cleanUrl = rawUrl.trim()
            val rawPrefix = mirrorPrefix?.trim().orEmpty()
            if (cleanUrl.isEmpty() || rawPrefix.isEmpty()) return cleanUrl

            val withScheme = if (rawPrefix.contains("://")) rawPrefix else "https://$rawPrefix"
            val normalizedPrefix = if (withScheme.endsWith("/") || withScheme.endsWith("?") || withScheme.endsWith("=")) {
                withScheme
            } else {
                "$withScheme/"
            }
            if (cleanUrl.startsWith(normalizedPrefix, ignoreCase = true)) {
                return cleanUrl
            }
            return "$normalizedPrefix$cleanUrl"
        }

        fun selectBestApkAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? {
            val apks = assets.filter {
                it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.isNotBlank()
            }
            if (apks.isEmpty()) return null
            return apks.minByOrNull { asset ->
                val lower = asset.name.lowercase(Locale.ROOT)
                val isDebug = lower.contains("debug")
                when {
                    lower.startsWith("kata-portal-") && !isDebug -> 0
                    lower.contains("release") && !isDebug -> 1
                    !isDebug -> 2
                    else -> 3
                }
            }
        }

        fun findSha256SumsAsset(assets: List<GitHubReleaseAsset>): GitHubReleaseAsset? =
            assets.firstOrNull { asset ->
                asset.browserDownloadUrl.isNotBlank() &&
                    (asset.name.equals("SHA256SUMS.txt", ignoreCase = true) ||
                        asset.name.equals("SHA256SUMS", ignoreCase = true))
            }

        /**
         * Parses standard `sha256sum` output (`<64-hex>  <filename>`) and extracts the digest
         * matching [targetFileName]. Also accepts a single bare 64-char hex digest.
         */
        fun parseSha256Sums(content: String, targetFileName: String): String? {
            val targetBase = targetFileName.trim().substringAfterLast('/')
            val nonBlankLines = content.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .toList()

            for (line in nonBlankLines) {
                val match = SHA256_LINE_REGEX.matchEntire(line) ?: continue
                val digest = match.groupValues[1].lowercase(Locale.ROOT)
                val fileEntry = match.groupValues[2].trim().substringAfterLast('/')
                if (fileEntry.equals(targetBase, ignoreCase = true)) {
                    return digest
                }
            }

            if (nonBlankLines.size == 1 && SHA256_BARE_REGEX.matches(nonBlankLines[0])) {
                return nonBlankLines[0].lowercase(Locale.ROOT)
            }
            return null
        }

        fun sanitizeFileName(rawName: String): String {
            val base = rawName.trim()
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .trimStart('.')
            return if (base.endsWith(".apk", ignoreCase = true)) base else "kata-portal-update.apk"
        }

        fun canRequestPackageInstalls(context: Context): Boolean =
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

        fun createUnknownSourcesSettingsIntent(context: Context): Intent =
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }

        fun createInstallApkIntent(context: Context, apkFile: File): Intent {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private val userAgent: String
        get() = "KataPortal-Android/$currentVersionName"

    suspend fun checkForUpdate(mirrorPrefix: String = ""): UpdateCheckResult = withContext(Dispatchers.IO) {
        val url = "${apiBaseUrl.trimEnd('/')}/repos/$githubRepo/releases/latest"
        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", userAgent)
            .build()

        val client = okHttpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()

        val release = try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.NoReleasesYet(currentVersionName)
                }
                if (response.code == 403 && response.header("X-RateLimit-Remaining") == "0") {
                    return@withContext UpdateCheckResult.Error("GitHub API rate limit exceeded")
                }
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API returned HTTP ${response.code}")
                }
                json.decodeFromString<GitHubReleasePayload>(body)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (err: Throwable) {
            return@withContext UpdateCheckResult.Error(
                message = err.message ?: "Failed to check for updates",
                cause = err,
            )
        }

        val remoteVersion = SemVerComparator.normalize(release.tagName)
        if (remoteVersion.isBlank()) {
            return@withContext UpdateCheckResult.Error("Latest release is missing a valid tag name")
        }

        if (!SemVerComparator.isNewer(remoteVersion, currentVersionName)) {
            return@withContext UpdateCheckResult.UpToDate(
                currentVersion = currentVersionName,
                latestVersion = remoteVersion,
            )
        }

        val apkAsset = selectBestApkAsset(release.assets)
            ?: return@withContext UpdateCheckResult.Error("No APK asset attached to release ${release.tagName}")

        val expectedSha256 = findSha256SumsAsset(release.assets)?.let { sumsAsset ->
            fetchSha256BestEffort(sumsAsset.browserDownloadUrl, apkAsset.name, mirrorPrefix)
        }

        val info = ReleaseUpdateInfo(
            tagName = release.tagName,
            versionName = remoteVersion,
            title = release.name.ifBlank { release.tagName },
            releaseNotes = release.body.trim(),
            publishedAt = release.publishedAt,
            htmlUrl = release.htmlUrl,
            apkDownloadUrl = apkAsset.browserDownloadUrl,
            apkFileName = sanitizeFileName(apkAsset.name),
            apkSizeBytes = apkAsset.size,
            expectedSha256 = expectedSha256,
        )
        UpdateCheckResult.UpdateAvailable(info)
    }

    fun downloadApk(
        info: ReleaseUpdateInfo,
        mirrorPrefix: String = "",
    ): Flow<UpdateDownloadState> = flow {
        val appContext = context?.applicationContext
        if (appContext == null) {
            emit(UpdateDownloadState.Failed("Context unavailable for APK download"))
            return@flow
        }

        val updatesDir = File(appContext.cacheDir, UPDATES_SUBDIR).apply { mkdirs() }
        // Clean stale APK and partial download artifacts before starting
        updatesDir.listFiles()?.forEach { stale ->
            if (stale.isFile) runCatching { stale.delete() }
        }

        val safeName = sanitizeFileName(info.apkFileName)
        val partFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        val downloadUrl = applyMirrorPrefix(info.apkDownloadUrl, mirrorPrefix)
        val downloadClient = okHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()

        val request = Request.Builder()
            .url(downloadUrl)
            .get()
            .header("User-Agent", userAgent)
            .build()

        emit(UpdateDownloadState.Downloading(bytesRead = 0L, totalBytes = info.apkSizeBytes, progress = 0f))

        val call = downloadClient.newCall(request)
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    emit(UpdateDownloadState.Failed("Download failed (HTTP ${response.code})"))
                    return@flow
                }
                val body = response.body
                if (body == null) {
                    emit(UpdateDownloadState.Failed("Empty APK response body"))
                    return@flow
                }

                val totalBytes = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(16 * 1024)
                var bytesRead = 0L
                var lastEmitAt = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            bytesRead += count

                            val now = System.currentTimeMillis()
                            if (now - lastEmitAt >= 100L || (totalBytes > 0L && bytesRead >= totalBytes)) {
                                lastEmitAt = now
                                val progress = if (totalBytes > 0L) {
                                    (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    null
                                }
                                emit(
                                    UpdateDownloadState.Downloading(
                                        bytesRead = bytesRead,
                                        totalBytes = totalBytes,
                                        progress = progress,
                                    ),
                                )
                            }
                        }
                        output.flush()
                    }
                }

                emit(UpdateDownloadState.Verifying)

                val computedSha256 = digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it) }
                val expected = info.expectedSha256?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
                if (expected != null && computedSha256 != expected) {
                    runCatching { partFile.delete() }
                    emit(UpdateDownloadState.Failed("SHA-256 checksum mismatch; downloaded file discarded"))
                    return@flow
                }

                if (finalFile.exists()) {
                    runCatching { finalFile.delete() }
                }
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    runCatching { partFile.delete() }
                }

                emit(
                    UpdateDownloadState.ReadyToInstall(
                        apkFile = finalFile,
                        sha256Verified = expected != null,
                    ),
                )
            }
        } catch (ce: CancellationException) {
            runCatching { call.cancel() }
            runCatching { partFile.delete() }
            throw ce
        } catch (err: Throwable) {
            runCatching { partFile.delete() }
            emit(UpdateDownloadState.Failed(err.message ?: "APK download failed"))
        }
    }.flowOn(Dispatchers.IO)

    private fun fetchSha256BestEffort(
        rawUrl: String,
        apkFileName: String,
        mirrorPrefix: String,
    ): String? {
        val candidateUrls = buildList {
            val mirrored = applyMirrorPrefix(rawUrl, mirrorPrefix)
            add(mirrored)
            if (mirrored != rawUrl) add(rawUrl)
        }
        val client = okHttpClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .build()

        for (url in candidateUrls) {
            val fetched = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .get()
                    .header("User-Agent", userAgent)
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    resp.body?.string()
                }
            }.getOrNull()
            if (!fetched.isNullOrBlank()) {
                parseSha256Sums(fetched, apkFileName)?.let { return it }
            }
        }
        return null
    }
}
