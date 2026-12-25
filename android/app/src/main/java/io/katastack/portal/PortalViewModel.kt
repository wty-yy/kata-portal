package io.katastack.portal

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.katastack.portal.data.PortalRepository
import io.katastack.portal.data.PortalUrlBuilder
import io.katastack.portal.model.AppLanguage
import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.DiscoveredPort
import io.katastack.portal.model.DownloadEvent
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.RouteSelectionMode
import io.katastack.portal.model.ServiceInput
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.SslPromptRequest
import io.katastack.portal.model.SslTrustDecision
import io.katastack.portal.model.ThemeMode
import io.katastack.portal.model.TrustedCertRecord
import io.katastack.portal.model.WebNotificationPermissionRequest
import io.katastack.portal.model.WebViewSessionInfo
import io.katastack.portal.service.KeepAliveForegroundService
import io.katastack.portal.ui.i18n.PortalStrings
import io.katastack.portal.ui.i18n.resolvePortalStrings
import io.katastack.portal.update.AppUpdateManager
import io.katastack.portal.update.ReleaseUpdateInfo
import io.katastack.portal.update.UpdateCheckResult
import io.katastack.portal.update.UpdateDownloadState
import io.katastack.portal.webview.SslTrustStore
import io.katastack.portal.webview.WebNotificationHelper
import io.katastack.portal.webview.WebViewPoolManager
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeTab {
    TERMINALS,
    DISCOVER,
    ME,
}

data class PortalUiState(
    val isInitialized: Boolean = false,
    val profiles: List<PortalProfile> = emptyList(),
    val activeProfile: PortalProfile? = null,
    val activeRoute: PortalRoute? = null,
    val bootstrap: PortalBootstrapPayload? = null,
    val appSettings: AppSettings = AppSettings(),
    val servicePrefsMap: Map<String, ServiceLocalPrefs> = emptyMap(),
    val trustedCerts: List<TrustedCertRecord> = emptyList(),
    val sessions: List<WebViewSessionInfo> = emptyList(),
    val activeSession: WebViewSessionInfo? = null,
    val pendingSslPrompt: SslPromptRequest? = null,
    val selectedTab: HomeTab = HomeTab.TERMINALS,
    val inWebView: Boolean = false,
    val fullscreenMode: Boolean = false,
    val landscapeLocked: Boolean = false,
    val isRefreshing: Boolean = false,
    val isProbingRoutes: Boolean = false,
    val isOfflineError: Boolean = false,
    val isDiscovering: Boolean = false,
    val discoverAttempted: Boolean = false,
    val discoveredPorts: List<DiscoveredPort> = emptyList(),
    val discoverError: String? = null,
    val isPairing: Boolean = false,
    val pairingError: String? = null,
    val showQrScanner: Boolean = false,
    val qrScannerAddAsNewProfile: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: ReleaseUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val lastUpdateCheckResult: UpdateCheckResult? = null,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val toastMessage: String? = null,
) {
    val hasConfiguredPortal: Boolean
        get() = activeProfile != null && activeProfile.routes.isNotEmpty()

    val hasAvailableUpdate: Boolean
        get() = availableUpdate != null
}

@OptIn(FlowPreview::class)
class PortalViewModel(application: Application) : AndroidViewModel(application) {

    val repository = PortalRepository(application)
    val sslTrustStore = SslTrustStore(repository.preferencesStore)
    val webViewPool = WebViewPoolManager(application, sslTrustStore)
    val updateManager = AppUpdateManager(application)

    private val _uiState = MutableStateFlow(PortalUiState())
    val uiState: StateFlow<PortalUiState> = _uiState.asStateFlow()

    val pendingWebNotifPermissionRequest: StateFlow<WebNotificationPermissionRequest?> =
        webViewPool.pendingNotificationPermissionRequest

    private val _externalUrlEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val externalUrlEvents: SharedFlow<String> = _externalUrlEvents.asSharedFlow()

    private var lastObservedProfileId: String? = null
    private var lastObservedRouteUrl: String? = null
    private var startupUpdateChecked: Boolean = false
    private var updateDownloadJob: Job? = null
    private var pendingNotifTap: Pair<String, String>? = null

    init {
        val initStrings = currentStrings()
        WebNotificationHelper.ensureWebAlertsChannel(
            context = application,
            name = initStrings.webAlertsChannelName,
            description = initStrings.webAlertsChannelDesc,
        )
        sslTrustStore.startObserving(viewModelScope)
        observeRepositoryState()
        observeWebViewPoolState()
        observeNetworkChanges()
        observeDownloads()
    }

    private fun currentStrings(): PortalStrings {
        val lang = _uiState.value.appSettings.language
        val code = when (lang) {
            AppLanguage.ZH -> "zh-CN"
            AppLanguage.EN -> "en"
            AppLanguage.SYSTEM -> null
        }
        return resolvePortalStrings(code)
    }

    private fun observeRepositoryState() {
        viewModelScope.launch {
            combine(
                repository.profiles,
                repository.activeProfile,
                repository.activeCachedBootstrap,
                repository.appSettings,
                repository.servicePrefsMap,
            ) { profiles, activeProfile, cachedBootstrap, settings, prefsMap ->
                CoreSnapshot(profiles, activeProfile, cachedBootstrap, settings, prefsMap)
            }.collect { snap ->
                val resolvedRoute = repository.getActiveRoute(snap.activeProfile)
                val previousProfileId = lastObservedProfileId
                val previousRouteUrl = lastObservedRouteUrl

                lastObservedProfileId = snap.activeProfile?.id
                lastObservedRouteUrl = resolvedRoute?.url

                webViewPool.updateMaxPoolSize(snap.settings.maxKeepAliveCount)
                webViewPool.updatePauseBackgroundWebViews(snap.settings.pauseBackgroundWebViews)
                webViewPool.updateKeepAliveNotificationEnabled(snap.settings.keepAliveNotificationEnabled)
                webViewPool.syncServiceLocalPrefs(snap.prefsMap)
                snap.cachedBootstrap?.services?.let { webViewPool.syncServiceMetadata(it) }

                _uiState.update { current ->
                    current.copy(
                        isInitialized = true,
                        profiles = snap.profiles,
                        activeProfile = snap.activeProfile,
                        activeRoute = resolvedRoute,
                        bootstrap = snap.cachedBootstrap,
                        appSettings = snap.settings,
                        servicePrefsMap = snap.prefsMap,
                    )
                }

                val localizedStrings = currentStrings()
                WebNotificationHelper.ensureWebAlertsChannel(
                    context = getApplication(),
                    name = localizedStrings.webAlertsChannelName,
                    description = localizedStrings.webAlertsChannelDesc,
                )

                syncKeepAliveService(
                    enabled = snap.settings.keepAliveNotificationEnabled,
                    sessions = webViewPool.sessions.value,
                )

                // Complete any cold-start web notification tap once cached bootstrap & route are ready
                val deferredTap = pendingNotifTap
                if (deferredTap != null && resolvedRoute != null && snap.cachedBootstrap != null) {
                    pendingNotifTap = null
                    handleWebNotificationTap(deferredTap.first, deferredTap.second)
                }

                // Notify pooled WebViews when active Portal host changed
                if (resolvedRoute != null && previousRouteUrl != null && previousRouteUrl != resolvedRoute.url) {
                    val servicesById = snap.cachedBootstrap?.services?.associateBy { it.id }.orEmpty()
                    webViewPool.onActivePortalHostChanged(
                        newPortalBaseUrl = resolvedRoute.url,
                        servicesById = servicesById,
                        autoReload = snap.settings.autoReloadOnRouteSwitch,
                    )
                }

                // Automatically refresh when active profile first loads or switches
                if (snap.activeProfile != null && snap.activeProfile.id != previousProfileId) {
                    refreshServices(showToastOnSuccess = false)
                }

                // Run silent GitHub Releases update check once per app launch if due (24h interval)
                if (!startupUpdateChecked) {
                    startupUpdateChecked = true
                    if (AppUpdateManager.shouldAutoCheck(snap.settings)) {
                        checkForUpdates(manual = false)
                    }
                }
            }
        }

        viewModelScope.launch {
            repository.trustedCerts.collect { certs ->
                _uiState.update { it.copy(trustedCerts = certs) }
            }
        }

        viewModelScope.launch {
            sslTrustStore.pendingPrompt.collect { prompt ->
                _uiState.update { it.copy(pendingSslPrompt = prompt) }
            }
        }
    }

    private fun observeWebViewPoolState() {
        viewModelScope.launch {
            combine(
                webViewPool.sessions,
                webViewPool.activeSession,
            ) { _, _ -> Unit }.collect {
                // Read the authoritative live snapshot so transient intermediate emissions buffered
                // by combine() (e.g. closeSession -> resumeSession) never kick the user back to Home.
                val latestSessions = webViewPool.sessions.value
                val latestActive = webViewPool.activeSession.value
                _uiState.update { current ->
                    val stillInWebView = current.inWebView && latestActive != null
                    current.copy(
                        sessions = latestSessions,
                        activeSession = latestActive,
                        inWebView = stillInWebView,
                        fullscreenMode = if (stillInWebView) current.fullscreenMode else false,
                        landscapeLocked = if (stillInWebView) current.landscapeLocked else false,
                    )
                }
                syncKeepAliveService(
                    enabled = _uiState.value.appSettings.keepAliveNotificationEnabled,
                    sessions = latestSessions,
                )
            }
        }
    }

    private fun observeNetworkChanges() {
        viewModelScope.launch {
            repository.networkChanges
                .drop(1)
                .debounce(1000L)
                .distinctUntilChanged()
                .collect {
                    val profile = _uiState.value.activeProfile ?: return@collect
                    if (profile.selectionMode == RouteSelectionMode.AUTO) {
                        probeAllRoutes(showToast = false, refreshAfter = true)
                    }
                }
        }
    }

    private fun observeDownloads() {
        viewModelScope.launch {
            webViewPool.downloadEvents.collect { event ->
                val s = currentStrings()
                val msg = when (event) {
                    is DownloadEvent.Started -> if (s.isChinese) "正在下载 ${event.fileName}" else "Downloading ${event.fileName}"
                    is DownloadEvent.Failed -> event.message
                }
                showToast(msg)
            }
        }
    }

    private fun syncKeepAliveService(enabled: Boolean, sessions: List<WebViewSessionInfo>) {
        val s = currentStrings()
        val keepActiveCount = sessions.count { it.keepActiveInBackground }
        val shouldRun = (enabled && sessions.isNotEmpty()) || keepActiveCount > 0
        val content = s.runningWithNotifySummary(sessions.size, keepActiveCount)
        KeepAliveForegroundService.sync(
            context = getApplication(),
            enabled = shouldRun,
            activeSessionCount = sessions.size,
            title = s.appTitle,
            contentText = content,
        )
    }

    fun resolveWebNotificationPermission(requestId: String, granted: Boolean) {
        webViewPool.resolveNotificationPermission(requestId, granted)
    }

    fun handleWebNotificationTap(serviceId: String, notifId: String) {
        if (serviceId.isBlank()) return
        if (webViewPool.hasSession(serviceId)) {
            resumeSession(serviceId)
            if (notifId.isNotBlank()) {
                webViewPool.dispatchNotificationClick(serviceId, notifId)
            }
            return
        }

        val state = _uiState.value
        val service = state.bootstrap?.services?.firstOrNull { it.id == serviceId }
        if (service != null && state.activeRoute != null) {
            openService(service)
            if (notifId.isNotBlank()) {
                webViewPool.dispatchNotificationClick(serviceId, notifId)
            }
        } else if (!state.isInitialized) {
            // Defer until DataStore hydrates activeProfile + cachedBootstrap on cold start
            pendingNotifTap = serviceId to notifId
        }
    }

    fun selectTab(tab: HomeTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun openService(service: PortalService) {
        val state = _uiState.value
        val prefs = state.servicePrefsMap[service.id]
        val activeRouteUrl = state.activeRoute?.url
        val targetUrl = repository.resolveServiceUrl(service, activeRouteUrl)
        if (targetUrl.isNullOrBlank()) {
            showToast(currentStrings().errorConnectFailed)
            return
        }

        if (PortalUrlBuilder.shouldOpenExternal(service, prefs)) {
            _externalUrlEvents.tryEmit(targetUrl)
            return
        }

        val activeHost = PortalUrlBuilder.extractHost(activeRouteUrl)
        webViewPool.openOrResume(
            service = service,
            targetUrl = targetUrl,
            activePortalHost = activeHost,
        )
        _uiState.update {
            it.copy(
                sessions = webViewPool.sessions.value,
                activeSession = webViewPool.activeSession.value,
                inWebView = true,
                fullscreenMode = state.appSettings.defaultOpenFullscreen || prefs?.preferFullscreen == true,
                landscapeLocked = prefs?.preferLandscape == true,
            )
        }
    }

    fun resumeSession(serviceId: String) {
        val state = _uiState.value
        val service = state.bootstrap?.services?.firstOrNull { it.id == serviceId }
        val prefs = state.servicePrefsMap[serviceId]
        val existing = webViewPool.sessions.value.firstOrNull { it.serviceId == serviceId }
            ?: state.sessions.firstOrNull { it.serviceId == serviceId }
        val activeRouteUrl = state.activeRoute?.url
        val activeHost = PortalUrlBuilder.extractHost(activeRouteUrl)

        val targetService = service ?: existing?.let {
            PortalService(
                id = it.serviceId,
                name = it.serviceName,
                icon = it.icon,
                pinned = it.isPinned,
                customUrl = if (it.isCustomUrl) it.currentUrl else null,
            )
        } ?: return

        val targetUrl = existing?.currentUrl
            ?: repository.resolveServiceUrl(targetService, activeRouteUrl)
            ?: return

        webViewPool.openOrResume(
            service = targetService,
            targetUrl = targetUrl,
            activePortalHost = activeHost,
        )
        _uiState.update {
            it.copy(
                sessions = webViewPool.sessions.value,
                activeSession = webViewPool.activeSession.value,
                inWebView = true,
                fullscreenMode = state.appSettings.defaultOpenFullscreen || prefs?.preferFullscreen == true,
                landscapeLocked = prefs?.preferLandscape == true,
            )
        }
    }

    fun returnToHome() {
        webViewPool.hideActive()
        _uiState.update {
            it.copy(
                inWebView = false,
                fullscreenMode = false,
                landscapeLocked = false,
            )
        }
    }

    fun handleWebViewBack(): Boolean {
        val activeId = _uiState.value.activeSession?.serviceId
        if (activeId != null && webViewPool.goBack(activeId)) {
            return true
        }
        returnToHome()
        return true
    }

    fun toggleFullscreen() {
        val state = _uiState.value
        val activeId = state.activeSession?.serviceId
        val next = !state.fullscreenMode
        _uiState.update { it.copy(fullscreenMode = next) }
        if (activeId != null && !state.appSettings.defaultOpenFullscreen) {
            updateServiceLocalPrefs(activeId) { it.copy(preferFullscreen = next) }
        }
    }

    fun toggleLandscape() {
        val activeId = _uiState.value.activeSession?.serviceId
        val next = !_uiState.value.landscapeLocked
        _uiState.update { it.copy(landscapeLocked = next) }
        if (activeId != null) {
            updateServiceLocalPrefs(activeId) { it.copy(preferLandscape = next) }
        }
    }

    fun reloadActiveSession() {
        val session = _uiState.value.activeSession ?: return
        if (session.needsRouteReload) {
            reloadSessionOnCurrentRoute(session.serviceId)
        } else {
            webViewPool.reloadSession(session.serviceId)
        }
    }

    fun reloadSessionOnCurrentRoute(serviceId: String) {
        val baseUrl = _uiState.value.activeRoute?.url
        val service = _uiState.value.bootstrap?.services?.firstOrNull { it.id == serviceId }
        if (!baseUrl.isNullOrBlank()) {
            webViewPool.reloadOnCurrentRoute(serviceId, service, baseUrl)
        } else {
            webViewPool.reloadSession(serviceId)
        }
    }

    fun dismissRouteReloadBanner(serviceId: String) {
        webViewPool.dismissRouteReloadBanner(serviceId)
    }

    fun closeSession(serviceId: String, switchToNextIfActive: Boolean = false) {
        val state = _uiState.value
        val wasActive = (webViewPool.activeSession.value?.serviceId ?: state.activeSession?.serviceId) == serviceId
        val wasInWebView = state.inWebView
        webViewPool.closeSession(serviceId)
        if (wasActive && wasInWebView) {
            val nextSession = if (switchToNextIfActive) {
                webViewPool.sessions.value.firstOrNull()
            } else {
                null
            }
            if (nextSession != null) {
                resumeSession(nextSession.serviceId)
            } else {
                _uiState.update {
                    it.copy(
                        sessions = webViewPool.sessions.value,
                        activeSession = null,
                        inWebView = false,
                        fullscreenMode = false,
                        landscapeLocked = false,
                    )
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    sessions = webViewPool.sessions.value,
                    activeSession = webViewPool.activeSession.value,
                )
            }
        }
        showToast(currentStrings().toastSessionClosed)
    }

    fun closeAllSessions() {
        webViewPool.closeAllSessions()
        _uiState.update {
            it.copy(
                inWebView = false,
                fullscreenMode = false,
                landscapeLocked = false,
            )
        }
        showToast(currentStrings().toastAllSessionsClosed)
    }

    fun openActiveInExternalBrowser() {
        val url = _uiState.value.activeSession?.currentUrl ?: return
        _externalUrlEvents.tryEmit(url)
    }

    fun openServiceInExternalBrowser(service: PortalService) {
        val url = repository.resolveServiceUrl(service, _uiState.value.activeRoute?.url) ?: return
        _externalUrlEvents.tryEmit(url)
    }

    fun refreshServices(showToastOnSuccess: Boolean = false) {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val result = repository.refreshBootstrap(forceFresh = true, reprobeIfFailed = true)
            result.onSuccess { refresh ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        isOfflineError = false,
                        bootstrap = refresh.payload,
                        activeProfile = refresh.profile,
                        activeRoute = refresh.activeRoute,
                    )
                }
                if (refresh.routeChanged) {
                    val servicesById = refresh.payload.services.associateBy { it.id }
                    webViewPool.onActivePortalHostChanged(
                        newPortalBaseUrl = refresh.activeRoute.url,
                        servicesById = servicesById,
                        autoReload = _uiState.value.appSettings.autoReloadOnRouteSwitch,
                    )
                }
                if (showToastOnSuccess) {
                    showToast(currentStrings().toastRefreshed)
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        isOfflineError = true,
                    )
                }
                if (showToastOnSuccess) {
                    showToast(currentStrings().toastRefreshFailed)
                }
            }
        }
    }

    fun probeAllRoutes(showToast: Boolean = false, refreshAfter: Boolean = false) {
        if (_uiState.value.isProbingRoutes) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingRoutes = true) }
            val summary = repository.probeActiveProfileRoutes()
            _uiState.update { it.copy(isProbingRoutes = false) }
            if (summary != null) {
                if (summary.routeChanged && summary.activeRoute != null) {
                    val servicesById = _uiState.value.bootstrap?.services?.associateBy { it.id }.orEmpty()
                    webViewPool.onActivePortalHostChanged(
                        newPortalBaseUrl = summary.activeRoute.url,
                        servicesById = servicesById,
                        autoReload = _uiState.value.appSettings.autoReloadOnRouteSwitch,
                    )
                    if (showToast) {
                        showToast(currentStrings().toastRouteSwitched)
                    }
                }
                if (refreshAfter) {
                    refreshServices(showToastOnSuccess = false)
                }
            }
        }
    }

    fun setRouteAutoMode() {
        viewModelScope.launch {
            repository.setRouteSelectionMode(RouteSelectionMode.AUTO)
            probeAllRoutes(showToast = true, refreshAfter = true)
        }
    }

    fun selectManualRoute(routeId: String) {
        viewModelScope.launch {
            repository.selectManualRoute(routeId)
            showToast(currentStrings().toastRouteSwitched)
            refreshServices(showToastOnSuccess = false)
        }
    }

    fun addCustomRoute(url: String, label: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = repository.addRoute(url, label)
            if (res.isSuccess) {
                onResult(Result.success(Unit))
                probeAllRoutes(showToast = false, refreshAfter = false)
            } else {
                onResult(Result.failure(res.exceptionOrNull() ?: IllegalArgumentException("Invalid URL")))
            }
        }
    }

    fun removeRoute(routeId: String) {
        viewModelScope.launch {
            repository.removeRoute(routeId)
        }
    }

    fun pairFromInput(
        rawInput: String,
        addAsNewProfile: Boolean = false,
        onSuccess: () -> Unit = {},
    ) {
        if (_uiState.value.isPairing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPairing = true, pairingError = null) }
            val res = repository.pairFromInput(
                rawInput = rawInput,
                replaceActiveProfile = !addAsNewProfile,
            )
            res.onSuccess { pairResult ->
                _uiState.update {
                    it.copy(
                        isPairing = false,
                        pairingError = null,
                        showQrScanner = false,
                        isOfflineError = false,
                        bootstrap = pairResult.bootstrap,
                        activeProfile = pairResult.profile,
                        activeRoute = pairResult.activeRoute,
                    )
                }
                showToast(currentStrings().toastPairedSuccess)
                onSuccess()
            }.onFailure { err ->
                val msg = err.message?.takeIf { it.isNotBlank() } ?: currentStrings().errorConnectFailed
                _uiState.update {
                    it.copy(
                        isPairing = false,
                        pairingError = msg,
                    )
                }
            }
        }
    }

    fun handleDeepLinkUri(uriString: String) {
        if (uriString.isBlank()) return
        pairFromInput(rawInput = uriString, addAsNewProfile = false)
    }

    fun clearPairingError() {
        _uiState.update { it.copy(pairingError = null) }
    }

    fun openQrScanner(addAsNewProfile: Boolean = false) {
        _uiState.update {
            it.copy(
                showQrScanner = true,
                qrScannerAddAsNewProfile = addAsNewProfile,
                pairingError = null,
            )
        }
    }

    fun closeQrScanner() {
        _uiState.update { it.copy(showQrScanner = false) }
    }

    fun switchProfile(profileId: String) {
        viewModelScope.launch {
            repository.switchProfile(profileId)
        }
    }

    fun deleteProfile(profileId: String) {
        viewModelScope.launch {
            repository.deleteProfile(profileId)
        }
    }

    fun scanListeningPorts() {
        if (_uiState.value.isDiscovering) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDiscovering = true, discoverError = null) }
            val res = repository.discoverPorts()
            res.onSuccess { ports ->
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        discoverAttempted = true,
                        discoveredPorts = ports,
                        discoverError = null,
                    )
                }
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        discoverAttempted = true,
                        discoverError = currentStrings().discoverError,
                    )
                }
            }
        }
    }

    fun togglePinService(service: PortalService) {
        viewModelScope.launch {
            val res = repository.updateService(
                serviceId = service.id,
                input = service.toServiceInput(pinnedOverride = !service.pinned),
            )
            res.onSuccess { payload ->
                _uiState.update { it.copy(bootstrap = payload) }
                showToast(currentStrings().toastServiceUpdated)
            }.onFailure { err ->
                showToast(currentStrings().localizeError(err.message))
            }
        }
    }

    fun saveService(
        editingServiceId: String?,
        input: ServiceInput,
        localPrefs: ServiceLocalPrefs?,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val res = if (editingServiceId == null) {
                repository.createService(input)
            } else {
                repository.updateService(editingServiceId, input)
            }
            res.onSuccess { payload ->
                val targetId = editingServiceId
                    ?: payload.services.lastOrNull { it.name == input.name }?.id
                if (targetId != null && localPrefs != null) {
                    repository.updateServiceLocalPrefs(targetId) { localPrefs }
                }
                _uiState.update { it.copy(bootstrap = payload) }
                showToast(
                    if (editingServiceId == null) currentStrings().toastServiceAdded
                    else currentStrings().toastServiceUpdated,
                )
                onSuccess()
            }.onFailure { err ->
                onError(currentStrings().localizeError(err.message))
            }
        }
    }

    fun deleteService(
        serviceId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val res = repository.deleteService(serviceId)
            res.onSuccess { payload ->
                webViewPool.closeSession(serviceId)
                _uiState.update { it.copy(bootstrap = payload) }
                showToast(currentStrings().toastServiceDeleted)
                onSuccess()
            }.onFailure { err ->
                onError(currentStrings().localizeError(err.message))
            }
        }
    }

    fun updateServiceLocalPrefs(
        serviceId: String,
        transform: (ServiceLocalPrefs) -> ServiceLocalPrefs,
    ) {
        viewModelScope.launch {
            val previous = _uiState.value.servicePrefsMap[serviceId] ?: ServiceLocalPrefs()
            val updated = repository.updateServiceLocalPrefs(serviceId, transform)
            if (_uiState.value.inWebView && _uiState.value.activeSession?.serviceId == serviceId) {
                _uiState.update { current ->
                    current.copy(
                        fullscreenMode = if (updated.preferFullscreen != previous.preferFullscreen) {
                            updated.preferFullscreen
                        } else {
                            current.fullscreenMode
                        },
                        landscapeLocked = if (updated.preferLandscape != previous.preferLandscape) {
                            updated.preferLandscape
                        } else {
                            current.landscapeLocked
                        },
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(themeMode = mode) }
        }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(language = language) }
        }
    }

    fun setMaxKeepAliveCount(count: Int) {
        viewModelScope.launch {
            repository.updateAppSettings {
                it.copy(
                    maxKeepAliveCount = count.coerceIn(
                        AppSettings.MIN_KEEP_ALIVE_COUNT,
                        AppSettings.MAX_KEEP_ALIVE_COUNT,
                    ),
                )
            }
        }
    }

    fun setDefaultOpenFullscreen(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(defaultOpenFullscreen = enabled) }
        }
    }

    fun setPauseBackgroundWebViews(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(pauseBackgroundWebViews = enabled) }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        webViewPool.onAppForegroundChanged(inForeground)
    }

    fun checkForUpdates(manual: Boolean) {
        val current = _uiState.value
        if (manual && current.availableUpdate != null) {
            _uiState.update { it.copy(showUpdateDialog = true) }
            return
        }
        if (current.isCheckingUpdate) return

        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingUpdate = true) }
            val result = updateManager.checkForUpdate(
                mirrorPrefix = _uiState.value.appSettings.updateMirrorPrefix,
            )

            if (result !is UpdateCheckResult.Error) {
                repository.setLastUpdateCheckAt(System.currentTimeMillis())
            }

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    val ignored = _uiState.value.appSettings.ignoredUpdateVersion
                    val isIgnored = !manual && ignored.isNotBlank() &&
                        result.info.versionName.equals(ignored, ignoreCase = true)
                    if (isIgnored) {
                        _uiState.update {
                            it.copy(
                                isCheckingUpdate = false,
                                lastUpdateCheckResult = result,
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isCheckingUpdate = false,
                                availableUpdate = result.info,
                                showUpdateDialog = true,
                                lastUpdateCheckResult = result,
                                updateDownloadState = UpdateDownloadState.Idle,
                            )
                        }
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            lastUpdateCheckResult = result,
                        )
                    }
                    if (manual) {
                        showToast(currentStrings().toastUpdateUpToDate)
                    }
                }

                is UpdateCheckResult.NoReleasesYet -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            lastUpdateCheckResult = result,
                        )
                    }
                    if (manual) {
                        showToast(currentStrings().toastUpdateNoReleases)
                    }
                }

                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            lastUpdateCheckResult = result,
                        )
                    }
                    if (manual) {
                        showToast(currentStrings().toastUpdateCheckFailed)
                    }
                }
            }
        }
    }

    fun startUpdateDownload() {
        val info = _uiState.value.availableUpdate ?: return
        updateDownloadJob?.cancel()
        val mirrorPrefix = _uiState.value.appSettings.updateMirrorPrefix
        updateDownloadJob = viewModelScope.launch {
            updateManager.downloadApk(info, mirrorPrefix).collect { state ->
                _uiState.update { it.copy(updateDownloadState = state) }
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _uiState.update { it.copy(updateDownloadState = UpdateDownloadState.Idle) }
    }

    fun dismissUpdateDialog() {
        _uiState.update { current ->
            val resetState = if (current.updateDownloadState is UpdateDownloadState.Failed) {
                UpdateDownloadState.Idle
            } else {
                current.updateDownloadState
            }
            current.copy(
                showUpdateDialog = false,
                updateDownloadState = resetState,
            )
        }
    }

    fun ignoreCurrentUpdate() {
        val info = _uiState.value.availableUpdate ?: return
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        viewModelScope.launch {
            repository.setIgnoredUpdateVersion(info.versionName)
        }
        _uiState.update {
            it.copy(
                availableUpdate = null,
                showUpdateDialog = false,
                updateDownloadState = UpdateDownloadState.Idle,
            )
        }
        showToast(currentStrings().toastUpdateSkipped)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoCheckUpdates(enabled)
        }
    }

    fun setUpdateMirrorPrefix(prefix: String) {
        viewModelScope.launch {
            repository.setUpdateMirrorPrefix(prefix.trim())
            showToast(currentStrings().toastMirrorSaved)
        }
    }

    fun openReleaseInBrowser() {
        val url = _uiState.value.availableUpdate?.htmlUrl?.takeIf { it.isNotBlank() } ?: return
        _externalUrlEvents.tryEmit(url)
    }

    fun setAutoReloadOnRouteSwitch(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(autoReloadOnRouteSwitch = enabled) }
        }
    }

    fun setKeepAliveNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAppSettings { it.copy(keepAliveNotificationEnabled = enabled) }
        }
    }

    fun resolveSslPrompt(requestId: String, decision: SslTrustDecision) {
        viewModelScope.launch {
            sslTrustStore.resolvePrompt(requestId, decision)
        }
    }

    fun revokeTrustedCert(host: String, fingerprint: String? = null) {
        viewModelScope.launch {
            sslTrustStore.revokeTrustedCert(host, fingerprint)
            showToast(currentStrings().toastCertRevoked)
        }
    }

    fun revokeAllTrustedCerts() {
        viewModelScope.launch {
            val certs = _uiState.value.trustedCerts
            certs.forEach { sslTrustStore.revokeTrustedCert(it.host, it.sha256Fingerprint) }
            sslTrustStore.clearSessionTrust()
            showToast(currentStrings().toastCertRevoked)
        }
    }

    fun clearWebViewCacheAndCookies() {
        webViewPool.clearCacheAndCookies(includeCookies = true) {
            showToast(currentStrings().toastCacheCleared)
        }
    }

    fun onTrimMemory(level: Int) {
        webViewPool.onTrimMemory(level)
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    override fun onCleared() {
        updateDownloadJob?.cancel()
        webViewPool.destroyAll()
        KeepAliveForegroundService.stop(getApplication())
        super.onCleared()
    }

    private data class CoreSnapshot(
        val profiles: List<PortalProfile>,
        val activeProfile: PortalProfile?,
        val cachedBootstrap: PortalBootstrapPayload?,
        val settings: AppSettings,
        val prefsMap: Map<String, ServiceLocalPrefs>,
    )
}
