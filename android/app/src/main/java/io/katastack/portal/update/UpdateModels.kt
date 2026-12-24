package io.katastack.portal.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val expectedSha256: String? = null,
)

sealed interface UpdateCheckResult {
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String? = null,
    ) : UpdateCheckResult

    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult

    data class NoReleasesYet(val currentVersion: String) : UpdateCheckResult

    data class Error(
        val message: String,
        val cause: Throwable? = null,
    ) : UpdateCheckResult
}

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState

    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val progress: Float?,
    ) : UpdateDownloadState

    data object Verifying : UpdateDownloadState

    data class ReadyToInstall(
        val apkFile: File,
        val sha256Verified: Boolean,
    ) : UpdateDownloadState

    data class Failed(val message: String) : UpdateDownloadState
}

@Serializable
data class GitHubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url")
    val browserDownloadUrl: String = "",
    @SerialName("content_type")
    val contentType: String = "",
)

@Serializable
data class GitHubReleasePayload(
    @SerialName("tag_name")
    val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("published_at")
    val publishedAt: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAsset> = emptyList(),
)
