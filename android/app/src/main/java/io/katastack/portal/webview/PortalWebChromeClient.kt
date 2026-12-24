package io.katastack.portal.webview

import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

typealias FileChooserHandler = (
    filePathCallback: ValueCallback<Array<Uri>>,
    fileChooserParams: WebChromeClient.FileChooserParams,
) -> Boolean

class PortalWebChromeClient(
    private val onProgressChangedCallback: (Int) -> Unit,
    private val onTitleReceivedCallback: (String) -> Unit,
    private val fileChooserHandlerProvider: () -> FileChooserHandler?,
    private val onOpenNewWindowUrl: (String) -> Unit,
    private val onShowCustomViewProvider: () -> ((View, CustomViewCallback) -> Unit)? = { null },
    private val onHideCustomViewProvider: () -> (() -> Unit)? = { null },
) : WebChromeClient() {

    override fun onProgressChanged(view: WebView?, newProgress: Int) {
        super.onProgressChanged(view, newProgress)
        onProgressChangedCallback(newProgress.coerceIn(0, 100))
    }

    override fun onReceivedTitle(view: WebView?, title: String?) {
        super.onReceivedTitle(view, title)
        val clean = title?.trim().orEmpty()
        if (clean.isNotEmpty() && !clean.equals("about:blank", ignoreCase = true)) {
            onTitleReceivedCallback(clean)
        }
    }

    override fun onShowFileChooser(
        webView: WebView?,
        filePathCallback: ValueCallback<Array<Uri>>?,
        fileChooserParams: FileChooserParams?,
    ): Boolean {
        if (filePathCallback == null || fileChooserParams == null) {
            return false
        }
        val handler = fileChooserHandlerProvider()
        if (handler == null) {
            filePathCallback.onReceiveValue(null)
            return false
        }
        val handled = runCatching { handler(filePathCallback, fileChooserParams) }.getOrDefault(false)
        if (!handled) {
            filePathCallback.onReceiveValue(null)
        }
        return handled
    }

    /**
     * Handles `<a target="_blank">` and `window.open(...)` by capturing the destination URL
     * through a short-lived transport WebView and routing it directly into the active session.
     */
    override fun onCreateWindow(
        view: WebView?,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
    ): Boolean {
        val parentView = view ?: return false
        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false

        val hitUrl = parentView.hitTestResult?.extra
        if (!hitUrl.isNullOrBlank() && (hitUrl.startsWith("http://") || hitUrl.startsWith("https://"))) {
            onOpenNewWindowUrl(hitUrl)
            return false
        }

        val tempWebView = WebView(parentView.context)
        tempWebView.webViewClient = object : WebViewClient() {
            private var routed = false

            private fun routeAndDispose(targetUrl: String?) {
                if (routed) return
                routed = true
                if (!targetUrl.isNullOrBlank()) {
                    onOpenNewWindowUrl(targetUrl)
                }
                tempWebView.stopLoading()
                tempWebView.destroy()
            }

            override fun onPageStarted(v: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                routeAndDispose(url)
            }

            override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean {
                routeAndDispose(request?.url?.toString())
                return true
            }
        }
        tempWebView.postDelayed({
            runCatching {
                tempWebView.stopLoading()
                tempWebView.destroy()
            }
        }, 5000L)
        transport.webView = tempWebView
        resultMsg.sendToTarget()
        return true
    }

    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
        val handler = onShowCustomViewProvider()
        if (view != null && callback != null && handler != null) {
            handler(view, callback)
        } else {
            super.onShowCustomView(view, callback)
        }
    }

    override fun onHideCustomView() {
        val handler = onHideCustomViewProvider()
        if (handler != null) {
            handler()
        } else {
            super.onHideCustomView()
        }
    }
}
