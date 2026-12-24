package io.katastack.portal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.katastack.portal.HomeTab
import io.katastack.portal.PortalUiState
import io.katastack.portal.PortalViewModel
import io.katastack.portal.model.DiscoveredPort
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.ui.components.PortalToastBanner
import io.katastack.portal.ui.components.QrScannerOverlay
import io.katastack.portal.ui.components.RouteManagerSheet
import io.katastack.portal.ui.components.ServiceEditorSheet
import io.katastack.portal.ui.components.SslTrustPromptDialog
import io.katastack.portal.ui.components.TrustedCertsSheet
import io.katastack.portal.ui.components.UpdateDialog
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalTheme
import io.katastack.portal.update.AppUpdateManager

@Composable
fun PortalAppRoot(
    viewModel: PortalViewModel,
    uiState: PortalUiState,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current

    var showRouteManager by remember { mutableStateOf(false) }
    var showTrustedCerts by remember { mutableStateOf(false) }
    var showServiceEditor by remember { mutableStateOf(false) }
    var editingService by remember { mutableStateOf<PortalService?>(null) }
    var prefillDiscoveredPort by remember { mutableStateOf<DiscoveredPort?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        when {
            !uiState.isInitialized -> {
                // Clean themed launch canvas while DataStore hydrates
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.bg),
                )
            }

            !uiState.hasConfiguredPortal -> {
                OnboardingScreen(
                    isPairing = uiState.isPairing,
                    pairingError = uiState.pairingError,
                    onScanQrClick = { viewModel.openQrScanner(addAsNewProfile = false) },
                    onConnectUrl = { url -> viewModel.pairFromInput(url, addAsNewProfile = false) },
                    onClearError = viewModel::clearPairingError,
                    onToggleLanguage = viewModel::setAppLanguage,
                )
            }

            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
                    val webViewProgress by animateFloatAsState(
                        targetValue = if (uiState.inWebView) 1f else 0f,
                        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        label = "wechatPushTransition",
                    )

                    // Bottom layer: WeChat 3-Tab Home Shell with subtle parallax when WebView pushes in
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = -widthPx * 0.22f * webViewProgress
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        ) {
                            Crossfade(
                                targetState = uiState.selectedTab,
                                animationSpec = tween(durationMillis = 160),
                                label = "homeTabCrossfade",
                            ) { tab ->
                                when (tab) {
                                    HomeTab.TERMINALS -> TerminalsScreen(
                                        activeProfile = uiState.activeProfile,
                                        activeRoute = uiState.activeRoute,
                                        bootstrap = uiState.bootstrap,
                                        sessions = uiState.sessions,
                                        servicePrefsMap = uiState.servicePrefsMap,
                                        isRefreshing = uiState.isRefreshing,
                                        isOfflineError = uiState.isOfflineError,
                                        onRefresh = { viewModel.refreshServices(showToastOnSuccess = true) },
                                        onOpenRouteManager = { showRouteManager = true },
                                        onOpenService = viewModel::openService,
                                        onAddServiceClick = {
                                            editingService = null
                                            prefillDiscoveredPort = null
                                            showServiceEditor = true
                                        },
                                        onScanPortsClick = {
                                            viewModel.selectTab(HomeTab.DISCOVER)
                                            viewModel.scanListeningPorts()
                                        },
                                        onScanQrClick = { viewModel.openQrScanner(addAsNewProfile = false) },
                                        onTogglePin = viewModel::togglePinService,
                                        onEditService = { svc ->
                                            editingService = svc
                                            prefillDiscoveredPort = null
                                            showServiceEditor = true
                                        },
                                        onCloseSession = { id -> viewModel.closeSession(id) },
                                        onCloseAllSessions = viewModel::closeAllSessions,
                                        onOpenExternal = viewModel::openServiceInExternalBrowser,
                                        onUpdateLocalPrefs = viewModel::updateServiceLocalPrefs,
                                    )

                                    HomeTab.DISCOVER -> DiscoverScreen(
                                        bootstrap = uiState.bootstrap,
                                        isDiscovering = uiState.isDiscovering,
                                        discoverAttempted = uiState.discoverAttempted,
                                        discoveredPorts = uiState.discoveredPorts,
                                        discoverError = uiState.discoverError,
                                        onScanPorts = viewModel::scanListeningPorts,
                                        onAddDiscoveredPort = { discovered ->
                                            editingService = null
                                            prefillDiscoveredPort = discovered
                                            showServiceEditor = true
                                        },
                                        onAddManualService = {
                                            editingService = null
                                            prefillDiscoveredPort = null
                                            showServiceEditor = true
                                        },
                                    )

                                    HomeTab.ME -> MeScreen(
                                        profiles = uiState.profiles,
                                        activeProfile = uiState.activeProfile,
                                        activeRoute = uiState.activeRoute,
                                        appSettings = uiState.appSettings,
                                        trustedCerts = uiState.trustedCerts,
                                        isOfflineError = uiState.isOfflineError,
                                        isCheckingUpdate = uiState.isCheckingUpdate,
                                        availableUpdate = uiState.availableUpdate,
                                        lastUpdateCheckResult = uiState.lastUpdateCheckResult,
                                        onOpenRouteManager = { showRouteManager = true },
                                        onScanQrRepair = { addAsNew -> viewModel.openQrScanner(addAsNewProfile = addAsNew) },
                                        onAddProfileByUrl = { url -> viewModel.pairFromInput(url, addAsNewProfile = true) },
                                        onSwitchProfile = viewModel::switchProfile,
                                        onDeleteProfile = viewModel::deleteProfile,
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onSetLanguage = viewModel::setAppLanguage,
                                        onSetMaxKeepAlive = viewModel::setMaxKeepAliveCount,
                                        onSetDefaultOpenFullscreen = viewModel::setDefaultOpenFullscreen,
                                        onSetPauseBackgroundWebViews = viewModel::setPauseBackgroundWebViews,
                                        onSetAutoReloadRoute = viewModel::setAutoReloadOnRouteSwitch,
                                        onSetForegroundNotif = viewModel::setKeepAliveNotificationEnabled,
                                        onNotifPermissionDenied = { viewModel.showToast(strings.toastNotifDenied) },
                                        onOpenTrustedCerts = { showTrustedCerts = true },
                                        onClearWebViewCache = viewModel::clearWebViewCacheAndCookies,
                                        onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                                        onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                                        onSetUpdateMirrorPrefix = viewModel::setUpdateMirrorPrefix,
                                    )
                                }
                            }
                        }

                        WeChatBottomBar(
                            selectedTab = uiState.selectedTab,
                            hasUpdateDotOnMe = uiState.hasAvailableUpdate,
                            onSelectTab = viewModel::selectTab,
                        )
                    }

                    // Dim scrim over Home Shell during horizontal push transition
                    if (webViewProgress > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.24f * webViewProgress)),
                        )
                    }

                    // Top layer: Persistent ServiceWebViewScreen (never destroys FrameLayout!)
                    val pinnedServices = remember(uiState.bootstrap) {
                        uiState.bootstrap?.services?.filter { it.pinned }.orEmpty()
                    }
                    val activePrefs = uiState.activeSession?.serviceId?.let {
                        uiState.servicePrefsMap[it]
                    } ?: ServiceLocalPrefs()

                    ServiceWebViewScreen(
                        visible = uiState.inWebView,
                        webViewPool = viewModel.webViewPool,
                        activeSession = uiState.activeSession,
                        activeRoute = uiState.activeRoute,
                        allSessions = uiState.sessions,
                        pinnedServices = pinnedServices,
                        localPrefs = activePrefs,
                        fullscreenMode = uiState.fullscreenMode,
                        landscapeLocked = uiState.landscapeLocked,
                        onBackToList = viewModel::returnToHome,
                        onSmartBack = { viewModel.handleWebViewBack() },
                        onReload = viewModel::reloadActiveSession,
                        onReloadCurrentRoute = viewModel::reloadSessionOnCurrentRoute,
                        onDismissRouteBanner = viewModel::dismissRouteReloadBanner,
                        onToggleFullscreen = viewModel::toggleFullscreen,
                        onToggleLandscape = viewModel::toggleLandscape,
                        onOpenExternal = viewModel::openActiveInExternalBrowser,
                        onCloseActiveSession = {
                            uiState.activeSession?.serviceId?.let { viewModel.closeSession(it) }
                        },
                        onCloseSessionFromSwitcher = { serviceId ->
                            viewModel.closeSession(serviceId, switchToNextIfActive = true)
                        },
                        onCloseAllSessions = viewModel::closeAllSessions,
                        onSwitchToSession = viewModel::resumeSession,
                        onOpenPinnedService = viewModel::openService,
                        onUpdateLocalPrefs = viewModel::updateServiceLocalPrefs,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = widthPx * (1f - webViewProgress)
                                alpha = if (webViewProgress <= 0.001f) 0f else 1f
                            }
                            .then(
                                if (webViewProgress > 0.01f) Modifier.shadow(12.dp) else Modifier,
                            ),
                    )
                }
            }
        }

        // Route Manager bottom sheet
        if (showRouteManager && uiState.activeProfile != null) {
            RouteManagerSheet(
                profile = uiState.activeProfile,
                activeRoute = uiState.activeRoute,
                isProbing = uiState.isProbingRoutes,
                onProbeAll = { viewModel.probeAllRoutes(showToast = true, refreshAfter = true) },
                onSelectAuto = viewModel::setRouteAutoMode,
                onSelectManual = viewModel::selectManualRoute,
                onAddRoute = viewModel::addCustomRoute,
                onRemoveRoute = viewModel::removeRoute,
                onScanQrRepair = { viewModel.openQrScanner(addAsNewProfile = false) },
                onCopied = { viewModel.showToast(strings.toastCopied) },
                onDismiss = { showRouteManager = false },
            )
        }

        // Service Editor bottom sheet (Add / Edit / Pre-filled from DiscoveredPort)
        if (showServiceEditor) {
            val initialLocalPrefs = editingService?.id?.let { uiState.servicePrefsMap[it] } ?: ServiceLocalPrefs()
            ServiceEditorSheet(
                editingService = editingService,
                prefillDiscovered = prefillDiscoveredPort,
                initialLocalPrefs = initialLocalPrefs,
                onSave = { id, input, localPrefs, onDone, onError ->
                    viewModel.saveService(
                        editingServiceId = id,
                        input = input,
                        localPrefs = localPrefs,
                        onSuccess = onDone,
                        onError = onError,
                    )
                },
                onDelete = if (editingService != null) {
                    { id, onDone, onError ->
                        viewModel.deleteService(id, onSuccess = onDone, onError = onError)
                    }
                } else {
                    null
                },
                onDismiss = {
                    showServiceEditor = false
                    editingService = null
                    prefillDiscoveredPort = null
                },
            )
        }

        // Trusted Self-Signed Certificates management sheet
        if (showTrustedCerts) {
            TrustedCertsSheet(
                certs = uiState.trustedCerts,
                onRevoke = { cert -> viewModel.revokeTrustedCert(cert.host, cert.sha256Fingerprint) },
                onRevokeAll = viewModel::revokeAllTrustedCerts,
                onDismiss = { showTrustedCerts = false },
            )
        }

        // User-confirmed self-signed SSL prompt dialog (never silently proceeds)
        uiState.pendingSslPrompt?.let { sslPrompt ->
            SslTrustPromptDialog(
                request = sslPrompt,
                onDecision = { decision ->
                    viewModel.resolveSslPrompt(sslPrompt.id, decision)
                },
            )
        }

        // In-App GitHub Releases Auto-Update & APK Installer Dialog
        if (uiState.showUpdateDialog && uiState.availableUpdate != null) {
            UpdateDialog(
                updateInfo = uiState.availableUpdate,
                downloadState = uiState.updateDownloadState,
                onStartDownload = viewModel::startUpdateDownload,
                onCancelDownload = viewModel::cancelUpdateDownload,
                onSkipVersion = viewModel::ignoreCurrentUpdate,
                onDismiss = viewModel::dismissUpdateDialog,
                onInstallApk = { apkFile ->
                    runCatching {
                        context.startActivity(AppUpdateManager.createInstallApkIntent(context, apkFile))
                    }.onFailure {
                        viewModel.showToast(strings.toastInstallLaunchFailed)
                    }
                },
                onOpenPermissionSettings = {
                    runCatching {
                        context.startActivity(AppUpdateManager.createUnknownSourcesSettingsIntent(context))
                    }.onFailure {
                        viewModel.showToast(strings.toastInstallLaunchFailed)
                    }
                },
                onOpenReleaseInBrowser = viewModel::openReleaseInBrowser,
            )
        }

        // Fullscreen CameraX + ZXing QR Scanner overlay
        AnimatedVisibility(
            visible = uiState.showQrScanner,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            QrScannerOverlay(
                isPairing = uiState.isPairing,
                pairingError = uiState.pairingError,
                onQrScanned = { rawText ->
                    viewModel.pairFromInput(
                        rawInput = rawText,
                        addAsNewProfile = uiState.qrScannerAddAsNewProfile,
                    )
                },
                onDismiss = viewModel::closeQrScanner,
                onManualEntry = {
                    viewModel.closeQrScanner()
                    if (uiState.hasConfiguredPortal) {
                        showRouteManager = true
                    }
                },
            )
        }

        // Floating toast overlay
        PortalToastBanner(
            message = uiState.toastMessage,
            onDismiss = viewModel::clearToast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (uiState.inWebView || !uiState.hasConfiguredPortal) 28.dp else 74.dp)
                .padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun WeChatBottomBar(
    selectedTab: HomeTab,
    hasUpdateDotOnMe: Boolean,
    onSelectTab: (HomeTab) -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.bar)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WeChatBottomTabItem(
                label = strings.tabTerminals,
                selected = selectedTab == HomeTab.TERMINALS,
                selectedIcon = Icons.Rounded.Terminal,
                unselectedIcon = Icons.Outlined.Terminal,
                showRedDot = false,
                onClick = { onSelectTab(HomeTab.TERMINALS) },
                modifier = Modifier.weight(1f),
            )
            WeChatBottomTabItem(
                label = strings.tabDiscover,
                selected = selectedTab == HomeTab.DISCOVER,
                selectedIcon = Icons.Rounded.Explore,
                unselectedIcon = Icons.Outlined.Explore,
                showRedDot = false,
                onClick = { onSelectTab(HomeTab.DISCOVER) },
                modifier = Modifier.weight(1f),
            )
            WeChatBottomTabItem(
                label = strings.tabMe,
                selected = selectedTab == HomeTab.ME,
                selectedIcon = Icons.Rounded.Person,
                unselectedIcon = Icons.Outlined.Person,
                showRedDot = hasUpdateDotOnMe,
                onClick = { onSelectTab(HomeTab.ME) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun WeChatBottomTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    showRedDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PortalTheme.colors
    val tint = if (selected) colors.onlineGreen else colors.textSecondary

    Column(
        modifier = modifier
            .height(56.dp)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = if (selected) selectedIcon else unselectedIcon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(23.dp),
            )
            if (showRedDot) {
                Box(
                    modifier = Modifier
                        .offset(x = 4.dp, y = (-2).dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colors.offlineRed),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            ),
            color = tint,
            maxLines = 1,
        )
    }
}
