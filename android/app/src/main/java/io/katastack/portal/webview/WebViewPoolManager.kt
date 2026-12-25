package io.katastack.portal.webview

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import io.katastack.portal.data.PortalJson
import io.katastack.portal.data.PortalUrlBuilder
import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.DownloadEvent
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.WebNotificationPermissionRequest
import io.katastack.portal.model.WebViewSessionInfo
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString

/**
 * Pure LRU eviction policy for keep-alive WebView sessions (unit-testable without Android runtime).
 * Rules:
 * 1. Never evict [activeServiceId].
 * 2. Evict sessions that are NEITHER pinned NOR `keepActiveInBackground` first (oldest `lastUsedAt`).
 * 3. If still above [targetMaxSize], evict pinned-only sessions next, then `keepActiveInBackground`
 *    sessions last (always oldest `lastUsedAt` within each tier).
 */
object WebViewPoolEvictionPolicy {
    fun selectEvictionCandidates(
        sessions: List<WebViewSessionInfo>,
        activeServiceId: String?,
        targetMaxSize: Int,
    ): List<String> {
        val limit = targetMaxSize.coerceAtLeast(0)
        val excess = sessions.size - limit
        if (excess <= 0) return emptyList()

        val candidates = sessions
            .filter { it.serviceId != activeServiceId }
            .sortedWith(
                compareBy<WebViewSessionInfo>(
                    { it.isPinned || it.keepActiveInBackground },
                    { it.keepActiveInBackground },
                    { it.isPinned },
                    { it.lastUsedAt },
                    { it.serviceId },
                ),
            )

        return candidates.take(excess).map { it.serviceId }
    }
}

/**
 * Pure lifecycle pause policy for pooled WebViews (unit-testable without Android runtime).
 * - Never pauses global WebView timers while the app is in foreground (switching tabs never freezes active tab).
 * - Per-service [keepActiveInBackground] exempts that WebView from auto-pause both when hidden and when the
 *   app moves to background, and prevents global `pauseTimers()` from freezing its background alert listeners.
 * - When [pauseBackgroundWebViews] is enabled, non-exempt hidden tabs (e.g. `noVNC`) receive per-WebView
 *   `onPause()` to conserve battery & metered traffic while retaining DOM/scroll/cookies.
 */
object WebViewLifecyclePolicy {
    fun shouldPauseEntry(
        isActive: Boolean,
        pauseBackgroundWebViews: Boolean,
        appInBackground: Boolean,
        keepActiveInBackground: Boolean = false,
    ): Boolean {
        if (keepActiveInBackground) return false
        if (!pauseBackgroundWebViews) return false
        return appInBackground || !isActive
    }

    fun shouldPauseGlobalTimers(
        pauseBackgroundWebViews: Boolean,
        appInBackground: Boolean,
        keepAliveNotificationEnabled: Boolean,
        hasAnyKeepActiveSession: Boolean = false,
    ): Boolean =
        pauseBackgroundWebViews &&
            appInBackground &&
            !keepAliveNotificationEnabled &&
            !hasAnyKeepActiveSession
}

/**
 * Keep-alive LRU pool of [WebView] instances.
 *
 * Key invariants:
 * - Never calls process-global `pauseTimers()` while switching between services in the foreground.
 * - When `pauseBackgroundWebViews` is enabled (default true), hidden/background WebViews are paused via
 *   idempotent per-WebView `onPause()` / `onResume()` to save battery and network traffic while keeping
 *   DOM, scroll position, and cookies intact. Disabling `pauseBackgroundWebViews` keeps background WebSockets
 *   (xterm.js terminals, live training streams) running continuously.
 * - Pooled WebViews stay attached to a single persistent [FrameLayout] container, toggling
 *   `View.VISIBLE` / `View.INVISIBLE` (avoiding `View.GONE` 0x0 viewport collapses on xterm.js).
 * - Uses [MutableContextWrapper] so WebViews gain Activity context while attached without leaking it.
 */
class WebViewPoolManager(
    context: Context,
    private val sslTrustStore: SslTrustStore,
    initialMaxSize: Int = AppSettings.DEFAULT_KEEP_ALIVE_COUNT,
    initialPauseBackgroundWebViews: Boolean = true,
    initialKeepAliveNotificationEnabled: Boolean = false,
) {
    private data class PooledEntry(
        val serviceId: String,
        val webView: WebView,
        val contextWrapper: MutableContextWrapper,
        var info: WebViewSessionInfo,
        var isPaused: Boolean = false,
    )

    private val appContext: Context = context.applicationContext
    private val pool = LinkedHashMap<String, PooledEntry>()

    private var maxPoolSize: Int = initialMaxSize.coerceIn(
        AppSettings.MIN_KEEP_ALIVE_COUNT,
        AppSettings.MAX_KEEP_ALIVE_COUNT,
    )
    private var pauseBackgroundWebViews: Boolean = initialPauseBackgroundWebViews
    private var keepAliveNotificationEnabled: Boolean = initialKeepAliveNotificationEnabled
    private var appInBackground: Boolean = false
    private var timersPaused: Boolean = false
    private var latestServicePrefs: Map<String, ServiceLocalPrefs> = emptyMap()

    @Volatile
    private var notificationPermissionDenied: Boolean = false
    private val pendingPermRequests = ArrayDeque<WebNotificationPermissionRequest>()
    private val pendingNotificationClicks = HashMap<String, String>()

    private var hostContainer: FrameLayout? = null
    private var fileChooserHandler: FileChooserHandler? = null
    private var externalIntentHandler: ((Intent) -> Boolean)? = null
    private var showCustomViewHandler: ((View, WebChromeClient.CustomViewCallback) -> Unit)? = null
    private var hideCustomViewHandler: (() -> Unit)? = null

    private val _sessions = MutableStateFlow<List<WebViewSessionInfo>>(emptyList())
    val sessions: StateFlow<List<WebViewSessionInfo>> = _sessions.asStateFlow()

    private val _activeServiceId = MutableStateFlow<String?>(null)
    val activeServiceId: StateFlow<String?> = _activeServiceId.asStateFlow()

    private val _activeSession = MutableStateFlow<WebViewSessionInfo?>(null)
    val activeSession: StateFlow<WebViewSessionInfo?> = _activeSession.asStateFlow()

    private val _downloadEvents = MutableSharedFlow<DownloadEvent>(extraBufferCapacity = 8)
    val downloadEvents: SharedFlow<DownloadEvent> = _downloadEvents.asSharedFlow()

    private val _pendingNotificationPermissionRequest =
        MutableStateFlow<WebNotificationPermissionRequest?>(null)
    val pendingNotificationPermissionRequest: StateFlow<WebNotificationPermissionRequest?> =
        _pendingNotificationPermissionRequest.asStateFlow()

    fun setFileChooserHandler(handler: FileChooserHandler?) {
        fileChooserHandler = handler
    }

    fun setExternalIntentHandler(handler: ((Intent) -> Boolean)?) {
        externalIntentHandler = handler
    }

    fun setFullscreenVideoHandlers(
        onShow: ((View, WebChromeClient.CustomViewCallback) -> Unit)?,
        onHide: (() -> Unit)?,
    ) {
        showCustomViewHandler = onShow
        hideCustomViewHandler = onHide
    }

    fun attachContainer(container: FrameLayout) {
        if (hostContainer === container) {
            syncContainerVisibility()
            return
        }
        detachAllFromCurrentContainer()
        hostContainer = container
        val hostContext = container.context
        pool.values.forEach { entry ->
            entry.contextWrapper.baseContext = hostContext
            attachWebViewToContainer(entry.webView, container)
        }
        syncContainerVisibility()
    }

    fun detachContainer(container: FrameLayout) {
        if (hostContainer !== container) return
        detachAllFromCurrentContainer()
        hostContainer = null
    }

    fun openOrResume(
        service: PortalService,
        targetUrl: String,
        activePortalHost: String?,
    ): WebViewSessionInfo {
        val now = System.currentTimeMillis()
        val existing = pool[service.id]
        if (existing != null) {
            val routeMismatch = !service.isCustomUrl &&
                !activePortalHost.isNullOrBlank() &&
                existing.info.loadedHost.isNotBlank() &&
                !existing.info.loadedHost.equals(activePortalHost, ignoreCase = true)

            existing.info = existing.info.copy(
                serviceName = service.name,
                icon = service.icon,
                isPinned = service.pinned,
                isCustomUrl = service.isCustomUrl,
                keepActiveInBackground = latestServicePrefs[service.id]?.keepActiveInBackground == true,
                lastUsedAt = now,
                needsRouteReload = if (routeMismatch) true else existing.info.needsRouteReload,
            )
            _activeServiceId.value = service.id
            syncContainerVisibility()
            publishState()
            return existing.info
        }

        // Evict oldest non-pinned, non-active session(s) before inserting
        evictToSize(maxPoolSize - 1, protectedServiceId = service.id)

        val contextWrapper = MutableContextWrapper(hostContainer?.context ?: appContext)
        val loadedHost = if (service.isCustomUrl) {
            PortalUrlBuilder.extractHost(targetUrl).orEmpty()
        } else {
            activePortalHost?.lowercase() ?: PortalUrlBuilder.extractHost(targetUrl).orEmpty()
        }

        val initialInfo = WebViewSessionInfo(
            serviceId = service.id,
            serviceName = service.name,
            icon = service.icon,
            loadedHost = loadedHost,
            currentUrl = targetUrl,
            pageTitle = service.name,
            progress = 10,
            canGoBack = false,
            canGoForward = false,
            isLoading = true,
            needsRouteReload = false,
            lastUsedAt = now,
            isPinned = service.pinned,
            isCustomUrl = service.isCustomUrl,
            keepActiveInBackground = latestServicePrefs[service.id]?.keepActiveInBackground == true,
        )

        val webView = createConfiguredWebView(contextWrapper, service.id)
        val entry = PooledEntry(
            serviceId = service.id,
            webView = webView,
            contextWrapper = contextWrapper,
            info = initialInfo,
        )
        pool[service.id] = entry
        hostContainer?.let { attachWebViewToContainer(webView, it) }

        _activeServiceId.value = service.id
        syncContainerVisibility()
        webView.loadUrl(targetUrl)
        publishState()
        return entry.info
    }

    /**
     * Hides the currently displayed WebView when navigating back to the Home list.
     * Applies [pauseBackgroundWebViews] policy cleanly without destroying DOM or cookies.
     */
    fun hideActive() {
        _activeServiceId.value = null
        syncContainerVisibility()
        publishState()
    }

    fun updatePauseBackgroundWebViews(enabled: Boolean) {
        if (pauseBackgroundWebViews == enabled) return
        pauseBackgroundWebViews = enabled
        syncLifecycleState()
    }

    fun updateKeepAliveNotificationEnabled(enabled: Boolean) {
        if (keepAliveNotificationEnabled == enabled) return
        keepAliveNotificationEnabled = enabled
        syncLifecycleState()
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        val nextBackground = !inForeground
        if (appInBackground == nextBackground) return
        appInBackground = nextBackground
        syncLifecycleState()
    }

    fun syncServiceLocalPrefs(prefsMap: Map<String, ServiceLocalPrefs>) {
        latestServicePrefs = prefsMap
        if (pool.isEmpty()) return
        var changed = false
        pool.values.forEach { entry ->
            val keepActive = prefsMap[entry.serviceId]?.keepActiveInBackground == true
            if (entry.info.keepActiveInBackground != keepActive) {
                entry.info = entry.info.copy(keepActiveInBackground = keepActive)
                changed = true
            }
        }
        if (changed) {
            syncLifecycleState()
            publishState()
        }
    }

    fun resolveNotificationPermission(requestId: String, granted: Boolean) {
        notificationPermissionDenied = !granted
        val perm = if (granted) "granted" else "denied"
        val resolvedRequests = mutableListOf<WebNotificationPermissionRequest>()

        val idx = pendingPermRequests.indexOfFirst { it.requestId == requestId }
        if (idx >= 0) {
            resolvedRequests.add(pendingPermRequests.removeAt(idx))
        }
        // Resolve any additional queued requests with the same freshly confirmed permission result
        while (pendingPermRequests.isNotEmpty()) {
            resolvedRequests.add(pendingPermRequests.removeFirst())
        }
        _pendingNotificationPermissionRequest.value = pendingPermRequests.firstOrNull()

        resolvedRequests.forEach { req ->
            resolveJsNotificationPermission(req.serviceId, req.requestId, perm)
        }
    }

    fun dispatchNotificationClick(serviceId: String, notifId: String) {
        val cleanId = notifId.trim()
        if (cleanId.isEmpty()) return
        val entry = pool[serviceId]
        if (entry == null || entry.info.isLoading) {
            pendingNotificationClicks[serviceId] = cleanId
            return
        }
        pendingNotificationClicks.remove(serviceId)
        evaluateNotificationClick(entry.webView, cleanId)
    }

    fun reloadSession(
        serviceId: String,
        newUrl: String? = null,
        newHost: String? = null,
    ) {
        val entry = pool[serviceId] ?: return
        if (!newUrl.isNullOrBlank()) {
            val resolvedHost = newHost?.lowercase() ?: PortalUrlBuilder.extractHost(newUrl).orEmpty()
            entry.info = entry.info.copy(
                loadedHost = resolvedHost,
                currentUrl = newUrl,
                isLoading = true,
                progress = 10,
                needsRouteReload = false,
                lastUsedAt = System.currentTimeMillis(),
            )
            entry.webView.loadUrl(newUrl)
        } else {
            entry.info = entry.info.copy(
                isLoading = true,
                progress = 10,
                needsRouteReload = false,
                lastUsedAt = System.currentTimeMillis(),
            )
            entry.webView.reload()
        }
        publishState()
    }

    fun reloadOnCurrentRoute(
        serviceId: String,
        service: PortalService?,
        activePortalBaseUrl: String,
    ) {
        val entry = pool[serviceId] ?: return
        val newHost = PortalUrlBuilder.extractHost(activePortalBaseUrl)
        val migratedUrl = computeMigratedUrl(entry.info, service, activePortalBaseUrl)
        reloadSession(serviceId, newUrl = migratedUrl, newHost = newHost)
    }

    fun dismissRouteReloadBanner(serviceId: String) {
        val entry = pool[serviceId] ?: return
        if (entry.info.needsRouteReload) {
            entry.info = entry.info.copy(needsRouteReload = false)
            publishState()
        }
    }

    fun goBack(serviceId: String): Boolean {
        val entry = pool[serviceId] ?: return false
        if (entry.webView.canGoBack()) {
            entry.webView.goBack()
            return true
        }
        return false
    }

    fun closeSession(serviceId: String) {
        val entry = pool.remove(serviceId) ?: return
        pendingNotificationClicks.remove(serviceId)
        pendingPermRequests.removeAll { it.serviceId == serviceId }
        _pendingNotificationPermissionRequest.value = pendingPermRequests.firstOrNull()
        if (_activeServiceId.value == serviceId) {
            _activeServiceId.value = null
        }
        destroyEntry(entry)
        runCatching { CookieManager.getInstance().flush() }
        syncContainerVisibility()
        publishState()
    }

    fun closeAllSessions() {
        val entries = pool.values.toList()
        pool.clear()
        pendingNotificationClicks.clear()
        pendingPermRequests.clear()
        _pendingNotificationPermissionRequest.value = null
        _activeServiceId.value = null
        entries.forEach { destroyEntry(it) }
        runCatching { CookieManager.getInstance().flush() }
        publishState()
    }

    fun updateMaxPoolSize(newMaxSize: Int) {
        maxPoolSize = newMaxSize.coerceIn(
            AppSettings.MIN_KEEP_ALIVE_COUNT,
            AppSettings.MAX_KEEP_ALIVE_COUNT,
        )
        evictToSize(maxPoolSize, protectedServiceId = _activeServiceId.value)
        publishState()
    }

    fun syncServiceMetadata(services: List<PortalService>) {
        if (pool.isEmpty()) return
        val byId = services.associateBy { it.id }
        var changed = false
        pool.values.forEach { entry ->
            val svc = byId[entry.serviceId] ?: return@forEach
            if (entry.info.serviceName != svc.name ||
                entry.info.icon != svc.icon ||
                entry.info.isPinned != svc.pinned ||
                entry.info.isCustomUrl != svc.isCustomUrl
            ) {
                entry.info = entry.info.copy(
                    serviceName = svc.name,
                    icon = svc.icon,
                    isPinned = svc.pinned,
                    isCustomUrl = svc.isCustomUrl,
                )
                changed = true
            }
        }
        if (changed) {
            publishState()
        }
    }

    fun onActivePortalHostChanged(
        newPortalBaseUrl: String,
        servicesById: Map<String, PortalService>,
        autoReload: Boolean,
    ) {
        val newHost = PortalUrlBuilder.extractHost(newPortalBaseUrl) ?: return
        if (pool.isEmpty()) return

        var changed = false
        pool.values.forEach { entry ->
            if (entry.info.isCustomUrl) return@forEach
            val sameHost = entry.info.loadedHost.equals(newHost, ignoreCase = true)
            if (sameHost) {
                if (entry.info.needsRouteReload) {
                    entry.info = entry.info.copy(needsRouteReload = false)
                    changed = true
                }
                return@forEach
            }

            if (autoReload) {
                val migratedUrl = computeMigratedUrl(
                    session = entry.info,
                    service = servicesById[entry.serviceId],
                    newPortalBaseUrl = newPortalBaseUrl,
                )
                if (migratedUrl != null) {
                    entry.info = entry.info.copy(
                        loadedHost = newHost,
                        currentUrl = migratedUrl,
                        isLoading = true,
                        progress = 10,
                        needsRouteReload = false,
                    )
                    entry.webView.loadUrl(migratedUrl)
                    changed = true
                }
            } else if (!entry.info.needsRouteReload) {
                entry.info = entry.info.copy(needsRouteReload = true)
                changed = true
            }
        }
        if (changed) {
            publishState()
        }
    }

    fun computeMigratedUrl(
        session: WebViewSessionInfo,
        service: PortalService?,
        newPortalBaseUrl: String,
    ): String? {
        if (session.isCustomUrl) return null
        val swapped = PortalUrlBuilder.replaceHost(session.currentUrl, newPortalBaseUrl)
        if (!swapped.isNullOrBlank()) return swapped
        if (service != null) {
            return runCatching { PortalUrlBuilder.buildServiceUrl(service, newPortalBaseUrl) }.getOrNull()
        }
        return null
    }

    @Suppress("DEPRECATION")
    fun onTrimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                // Under severe memory pressure, evict background sessions except active and keepActiveInBackground
                val activeId = _activeServiceId.value
                val toEvict = pool.values
                    .filter { it.serviceId != activeId && !it.info.keepActiveInBackground }
                    .map { it.serviceId }
                toEvict.forEach { id -> pool.remove(id)?.let(::destroyEntry) }
                if (toEvict.isNotEmpty()) {
                    syncLifecycleState()
                    publishState()
                }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                // Evict background non-pinned sessions, keeping at most 2 sessions alive
                val target = maxOf(2, maxPoolSize / 2)
                evictToSize(target, protectedServiceId = _activeServiceId.value)
                publishState()
            }
        }
    }

    fun clearCacheAndCookies(
        includeCookies: Boolean = true,
        onComplete: () -> Unit = {},
    ) {
        pool.values.forEach { entry ->
            runCatching { entry.webView.clearCache(true) }
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
        if (includeCookies) {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies {
                runCatching { cookieManager.flush() }
                onComplete()
            }
        } else {
            onComplete()
        }
    }

    fun getWebView(serviceId: String): WebView? = pool[serviceId]?.webView

    fun getActiveWebView(): WebView? = _activeServiceId.value?.let { pool[it]?.webView }

    fun hasSession(serviceId: String): Boolean = pool.containsKey(serviceId)

    fun destroyAll() {
        sslTrustStore.cancelAllPending()
        closeAllSessions()
        hostContainer = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createConfiguredWebView(
        contextWrapper: MutableContextWrapper,
        serviceId: String,
    ): WebView {
        return WebView(contextWrapper).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            overScrollMode = View.OVER_SCROLL_NEVER
            isFocusable = true
            isFocusableInTouchMode = true

            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                allowFileAccess = false
                allowContentAccess = true
                javaScriptCanOpenWindowsAutomatically = true
                setSupportMultipleWindows(true)
                cacheMode = WebSettings.LOAD_DEFAULT
            }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)

            addJavascriptInterface(
                KataPortalChromeBridge { argb ->
                    updateEntry(serviceId) { info ->
                        if (info.pageBackgroundColor == argb) info else info.copy(pageBackgroundColor = argb)
                    }
                },
                KataPortalChromeBridge.JS_INTERFACE_NAME,
            )

            addJavascriptInterface(
                KataPortalNotifyBridge(
                    context = appContext,
                    serviceId = serviceId,
                    serviceNameProvider = { pool[serviceId]?.info?.serviceName ?: serviceId },
                    isExplicitlyDeniedProvider = { notificationPermissionDenied },
                    onPermissionRequested = { requestId ->
                        handleWebNotificationPermissionRequest(serviceId, requestId)
                    },
                ),
                KataPortalNotifyBridge.JS_INTERFACE_NAME,
            )

            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching {
                    WebViewCompat.addDocumentStartJavaScript(
                        this,
                        WebNotificationPolyfillJs.SCRIPT,
                        setOf("*"),
                    )
                }
            }

            webViewClient = PortalWebViewClient(
                serviceId = serviceId,
                context = appContext,
                sslTrustStore = sslTrustStore,
                onPageStateChanged = { url, title, isLoading, canGoBack, canGoForward ->
                    updateEntry(serviceId) { info ->
                        val nextLoading = isLoading ?: info.isLoading
                        info.copy(
                            currentUrl = url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: info.currentUrl,
                            pageTitle = title?.takeIf { it.isNotBlank() && it != "about:blank" } ?: info.pageTitle,
                            isLoading = nextLoading,
                            progress = if (isLoading == false) 100 else info.progress,
                            canGoBack = canGoBack,
                            canGoForward = canGoForward,
                        )
                    }
                },
                onPageStartedHook = { startedView ->
                    // Idempotent fallback when DOCUMENT_START_SCRIPT is unavailable on older WebView builds
                    if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                        runCatching { startedView.evaluateJavascript(WebNotificationPolyfillJs.SCRIPT, null) }
                    }
                },
                onPageFinishedHook = { finishedView ->
                    injectEdgeColorSampler(serviceId, finishedView)
                    flushPendingNotificationClick(serviceId, finishedView)
                },
                externalIntentHandlerProvider = { externalIntentHandler },
            )

            webChromeClient = PortalWebChromeClient(
                onProgressChangedCallback = { progress ->
                    updateEntry(serviceId) { info ->
                        info.copy(
                            progress = progress,
                            isLoading = progress < 100,
                        )
                    }
                },
                onTitleReceivedCallback = { title ->
                    updateEntry(serviceId) { info ->
                        info.copy(pageTitle = title)
                    }
                },
                fileChooserHandlerProvider = { fileChooserHandler },
                onOpenNewWindowUrl = { targetUrl ->
                    loadUrl(targetUrl)
                },
                onShowCustomViewProvider = { showCustomViewHandler },
                onHideCustomViewProvider = { hideCustomViewHandler },
            )

            setDownloadListener(
                DownloadHandler(appContext) { event ->
                    _downloadEvents.tryEmit(event)
                },
            )
        }
    }

    private fun attachWebViewToContainer(webView: WebView, container: FrameLayout) {
        val currentParent = webView.parent as? ViewGroup
        if (currentParent === container) return
        currentParent?.removeView(webView)
        container.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    private fun detachAllFromCurrentContainer() {
        val container = hostContainer ?: return
        pool.values.forEach { entry ->
            if (entry.webView.parent === container) {
                container.removeView(entry.webView)
            }
            entry.contextWrapper.baseContext = appContext
        }
    }

    private fun syncContainerVisibility() {
        val activeId = _activeServiceId.value
        val container = hostContainer
        var activeView: WebView? = null
        pool.values.forEach { entry ->
            val isActive = entry.serviceId == activeId
            // Use View.INVISIBLE instead of View.GONE so background WebViews (especially xterm.js)
            // preserve layout dimensions and scroll offset without triggering 0x0 resize reflows.
            entry.webView.visibility = if (isActive) View.VISIBLE else View.INVISIBLE
            if (isActive) {
                activeView = entry.webView
            }
        }
        if (activeView != null && container != null) {
            container.bringChildToFront(activeView)
            activeView?.requestFocus()
        }
        syncLifecycleState()
    }

    private fun syncLifecycleState() {
        val activeId = _activeServiceId.value
        val hasAnyKeepActive = pool.values.any { it.info.keepActiveInBackground }
        val shouldPauseTimers = WebViewLifecyclePolicy.shouldPauseGlobalTimers(
            pauseBackgroundWebViews = pauseBackgroundWebViews,
            appInBackground = appInBackground,
            keepAliveNotificationEnabled = keepAliveNotificationEnabled,
            hasAnyKeepActiveSession = hasAnyKeepActive,
        )

        // Always resume process-global timers BEFORE resuming individual WebViews
        if (!shouldPauseTimers && timersPaused && pool.isNotEmpty()) {
            runCatching { pool.values.first().webView.resumeTimers() }
            timersPaused = false
        }

        pool.values.forEach { entry ->
            val isActive = entry.serviceId == activeId
            val shouldPause = WebViewLifecyclePolicy.shouldPauseEntry(
                isActive = isActive,
                pauseBackgroundWebViews = pauseBackgroundWebViews,
                appInBackground = appInBackground,
                keepActiveInBackground = entry.info.keepActiveInBackground,
            )
            if (shouldPause && !entry.isPaused) {
                runCatching { entry.webView.onPause() }
                entry.isPaused = true
            } else if (!shouldPause && entry.isPaused) {
                runCatching { entry.webView.onResume() }
                entry.isPaused = false
            }
        }

        // Only pause process-global timers when the ENTIRE app is backgrounded, not keeping alive,
        // and no pooled service has keepActiveInBackground enabled
        if (shouldPauseTimers && !timersPaused && pool.isNotEmpty()) {
            runCatching { pool.values.first().webView.pauseTimers() }
            timersPaused = true
        }
    }

    private fun handleWebNotificationPermissionRequest(serviceId: String, requestId: String) {
        if (WebNotificationHelper.hasNotificationPermission(appContext)) {
            notificationPermissionDenied = false
            resolveJsNotificationPermission(serviceId, requestId, "granted")
            return
        }
        val req = WebNotificationPermissionRequest(requestId = requestId, serviceId = serviceId)
        pendingPermRequests.addLast(req)
        if (_pendingNotificationPermissionRequest.value == null) {
            _pendingNotificationPermissionRequest.value = pendingPermRequests.firstOrNull()
        }
    }

    private fun resolveJsNotificationPermission(serviceId: String, requestId: String, perm: String) {
        val webView = pool[serviceId]?.webView ?: return
        val reqJson = PortalJson.encodeToString(requestId)
        val permJson = PortalJson.encodeToString(perm)
        runCatching {
            webView.evaluateJavascript(
                "window.__kataPortalNotifyResolvePerm && window.__kataPortalNotifyResolvePerm($reqJson, $permJson);",
                null,
            )
        }
    }

    private fun flushPendingNotificationClick(serviceId: String, webView: WebView) {
        val pendingId = pendingNotificationClicks.remove(serviceId) ?: return
        evaluateNotificationClick(webView, pendingId)
    }

    private fun evaluateNotificationClick(webView: WebView, notifId: String) {
        val idJson = PortalJson.encodeToString(notifId)
        runCatching {
            webView.evaluateJavascript(
                "window.__kataPortalNotifyClick && window.__kataPortalNotifyClick($idJson);",
                null,
            )
        }
    }

    private fun evictToSize(targetMaxSize: Int, protectedServiceId: String?) {
        val idsToEvict = WebViewPoolEvictionPolicy.selectEvictionCandidates(
            sessions = pool.values.map { it.info },
            activeServiceId = protectedServiceId,
            targetMaxSize = targetMaxSize,
        )
        idsToEvict.forEach { id ->
            pool.remove(id)?.let(::destroyEntry)
        }
    }

    private fun injectEdgeColorSampler(serviceId: String, webView: WebView) {
        runCatching { webView.evaluateJavascript(EdgeColorSamplerJs.SCRIPT, null) }
        // Re-sample shortly after onPageFinished to catch SPA hydration (React/Vue/xterm mounts)
        webView.postDelayed(
            {
                if (pool[serviceId]?.webView === webView) {
                    runCatching { webView.evaluateJavascript(EdgeColorSamplerJs.SCRIPT, null) }
                }
            },
            350L,
        )
    }

    private fun destroyEntry(entry: PooledEntry) {
        val webView = entry.webView
        // Never leave process-global WebView timers paused if destroying the last pooled WebView
        if (timersPaused && pool.isEmpty()) {
            runCatching { webView.resumeTimers() }
            timersPaused = false
        }
        (webView.parent as? ViewGroup)?.removeView(webView)
        entry.contextWrapper.baseContext = appContext
        runCatching {
            webView.removeJavascriptInterface(KataPortalChromeBridge.JS_INTERFACE_NAME)
            webView.removeJavascriptInterface(KataPortalNotifyBridge.JS_INTERFACE_NAME)
            webView.stopLoading()
            webView.webChromeClient = null
            webView.webViewClient = android.webkit.WebViewClient()
            webView.setDownloadListener(null)
            webView.loadUrl("about:blank")
            webView.clearHistory()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    private fun updateEntry(
        serviceId: String,
        transform: (WebViewSessionInfo) -> WebViewSessionInfo,
    ) {
        val entry = pool[serviceId] ?: return
        val updated = transform(entry.info)
        if (updated != entry.info) {
            entry.info = updated
            publishState()
        }
    }

    private fun publishState() {
        val sorted = pool.values
            .map { it.info }
            .sortedByDescending { it.lastUsedAt }
        _sessions.value = sorted
        val activeId = _activeServiceId.value
        _activeSession.value = activeId?.let { pool[it]?.info }
    }
}
