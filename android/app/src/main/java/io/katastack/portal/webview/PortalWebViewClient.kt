package io.katastack.portal.webview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import io.katastack.portal.data.PortalUrlBuilder
import java.net.URISyntaxException

class PortalWebViewClient(
    private val serviceId: String,
    private val context: Context,
    private val sslTrustStore: SslTrustStore,
    private val onPageStateChanged: (
        url: String?,
        title: String?,
        isLoading: Boolean?,
        canGoBack: Boolean,
        canGoForward: Boolean,
    ) -> Unit,
    private val onPageStartedHook: ((WebView) -> Unit)? = null,
    private val onPageFinishedHook: ((WebView) -> Unit)? = null,
    private val externalIntentHandlerProvider: () -> ((Intent) -> Boolean)? = { null },
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val uri = request?.url ?: return false
        return handleUri(uri)
    }

    @Deprecated("Deprecated in Java")
    override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
        val parsed = url?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return false
        return handleUri(parsed)
    }

    private fun handleUri(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme == "http" || scheme == "https" || scheme == "about" || scheme == "blob" || scheme == "data") {
            return false
        }
        // Disallow untrusted local file/content URI jumps initiated by remote pages
        if (scheme == "file" || scheme == "content" || scheme == "javascript") {
            return true
        }

        val intent = buildExternalIntent(uri) ?: return true
        val customHandler = externalIntentHandlerProvider()
        if (customHandler != null && customHandler(intent)) {
            return true
        }

        runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
        return true
    }

    private fun buildExternalIntent(uri: Uri): Intent? {
        val raw = uri.toString()
        if (uri.scheme.equals("intent", ignoreCase = true)) {
            return try {
                Intent.parseUri(raw, Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } catch (_: URISyntaxException) {
                null
            }
        }
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
    }

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (view != null && url != "about:blank") {
            onPageStartedHook?.invoke(view)
        }
        onPageStateChanged(
            url ?: view?.url,
            view?.title,
            true,
            view?.canGoBack() == true,
            view?.canGoForward() == true,
        )
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        runCatching { CookieManager.getInstance().flush() }
        onPageStateChanged(
            url ?: view?.url,
            view?.title,
            false,
            view?.canGoBack() == true,
            view?.canGoForward() == true,
        )
        if (view != null && url != "about:blank") {
            onPageFinishedHook?.invoke(view)
        }
    }

    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
        super.doUpdateVisitedHistory(view, url, isReload)
        onPageStateChanged(
            url ?: view?.url,
            view?.title,
            null,
            view?.canGoBack() == true,
            view?.canGoForward() == true,
        )
    }

    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
        if (handler == null) return
        if (error == null) {
            handler.cancel()
            return
        }
        val failingUrl = error.url ?: view?.url.orEmpty()
        val host = PortalUrlBuilder.extractHost(failingUrl).orEmpty()
        sslTrustStore.requestDecision(
            serviceId = serviceId,
            host = host,
            url = failingUrl,
            sslError = error,
            onProceed = { handler.proceed() },
            onCancel = { handler.cancel() },
        )
    }
}
