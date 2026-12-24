package io.katastack.portal.webview

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import io.katastack.portal.model.DownloadEvent

/**
 * Bridges WebView file downloads into Android [DownloadManager], forwarding session
 * Cookies and User-Agent so authenticated self-hosted downloads succeed seamlessly.
 */
class DownloadHandler(
    private val context: Context,
    private val onEvent: (DownloadEvent) -> Unit,
) : DownloadListener {

    override fun onDownloadStart(
        url: String?,
        userAgent: String?,
        contentDisposition: String?,
        mimetype: String?,
        contentLength: Long,
    ) {
        val targetUrl = url?.trim().orEmpty()
        if (targetUrl.isEmpty()) {
            onEvent(DownloadEvent.Failed("Empty download URL"))
            return
        }

        val scheme = runCatching { Uri.parse(targetUrl).scheme?.lowercase() }.getOrNull()
        if (scheme != "http" && scheme != "https") {
            onEvent(DownloadEvent.Failed("Unsupported download scheme: ${scheme ?: "unknown"}"))
            return
        }

        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (downloadManager == null) {
            onEvent(DownloadEvent.Failed("DownloadManager unavailable"))
            return
        }

        val fileName = URLUtil.guessFileName(targetUrl, contentDisposition, mimetype)
            .ifBlank { "download" }

        runCatching {
            val request = DownloadManager.Request(Uri.parse(targetUrl)).apply {
                setTitle(fileName)
                setDescription(targetUrl)
                if (!mimetype.isNullOrBlank()) {
                    setMimeType(mimetype)
                }
                val cookies = runCatching { CookieManager.getInstance().getCookie(targetUrl) }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                if (!userAgent.isNullOrBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            downloadManager.enqueue(request)
            onEvent(DownloadEvent.Started(fileName))
        }.onFailure { err ->
            onEvent(DownloadEvent.Failed(err.message ?: "Download failed"))
        }
    }
}
