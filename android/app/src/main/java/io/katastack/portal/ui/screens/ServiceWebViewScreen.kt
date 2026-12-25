package io.katastack.portal.ui.screens

import android.Manifest
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.WebViewSessionInfo
import io.katastack.portal.ui.components.PillTag
import io.katastack.portal.ui.components.ServiceIconTile
import io.katastack.portal.ui.components.StatusDot
import io.katastack.portal.ui.components.WeChatSwitchRow
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalTheme
import io.katastack.portal.ui.theme.findActivity
import io.katastack.portal.webview.WebViewPoolManager
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceWebViewScreen(
    visible: Boolean,
    webViewPool: WebViewPoolManager,
    activeSession: WebViewSessionInfo?,
    activeRoute: PortalRoute?,
    allSessions: List<WebViewSessionInfo>,
    allServices: List<PortalService>,
    localPrefs: ServiceLocalPrefs,
    fullscreenMode: Boolean,
    landscapeLocked: Boolean,
    onBackToList: () -> Unit,
    onSmartBack: () -> Unit,
    onReload: () -> Unit,
    onReloadCurrentRoute: (String) -> Unit,
    onDismissRouteBanner: (String) -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleLandscape: () -> Unit,
    onOpenExternal: () -> Unit,
    onCloseActiveSession: () -> Unit,
    onCloseSessionFromSwitcher: (String) -> Unit,
    onCloseAllSessions: () -> Unit,
    onSwitchToSession: (String) -> Unit,
    onOpenService: (PortalService) -> Unit,
    onUpdateLocalPrefs: (String, (ServiceLocalPrefs) -> ServiceLocalPrefs) -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val view = LocalView.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    val targetEdgeColor = if (fullscreenMode) {
        activeSession?.pageBackgroundColor?.let { Color(it) } ?: colors.surface
    } else {
        colors.surface
    }
    val animatedEdgeColor by animateColorAsState(
        targetValue = targetEdgeColor,
        animationSpec = tween(durationMillis = 220),
        label = "fullscreenEdgeColor",
    )
    val useLightStatusBarIcons = ColorUtils.calculateLuminance(targetEdgeColor.toArgb()) > 0.5

    var quickSwitcherExpanded by remember { mutableStateOf(false) }
    var overflowExpanded by remember { mutableStateOf(false) }
    var showPrefsSheet by remember { mutableStateOf(false) }

    // Close overlays whenever leaving WebView screen
    LaunchedEffect(visible) {
        if (!visible) {
            quickSwitcherExpanded = false
            overflowExpanded = false
            showPrefsSheet = false
        }
    }

    // Fullscreen system bar visibility (keyed strictly on visibility/mode/orientation so page color
    // updates never dispose and bounce navigation/system bars):
    // - Portrait fullscreen: keep system status bar visible (blended into animatedEdgeColor around camera hole),
    //   hide only navigationBars() transiently.
    // - Landscape fullscreen: hide full systemBars() transiently so horizontal/vertical space isn't wasted.
    DisposableEffect(visible, fullscreenMode, isLandscape) {
        val activity = view.context.findActivity()
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (visible && fullscreenMode) {
                if (isLandscape) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.statusBars())
                    controller.hide(WindowInsetsCompat.Type.navigationBars())
                }
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            val act = view.context.findActivity()
            if (act != null) {
                WindowCompat.getInsetsController(act.window, view)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // Adaptive status bar icon contrast (independent of bar show/hide)
    DisposableEffect(visible, fullscreenMode, useLightStatusBarIcons, colors.isDark) {
        val activity = view.context.findActivity()
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = if (visible && fullscreenMode) {
                useLightStatusBarIcons
            } else {
                !colors.isDark
            }
        }
        onDispose {
            val act = view.context.findActivity()
            if (act != null) {
                WindowCompat.getInsetsController(act.window, view)
                    .isAppearanceLightStatusBars = !colors.isDark
            }
        }
    }

    // Ensure parent KataPortalTheme's SideEffect never overwrites adaptive web-page status bar icon contrast
    if (!view.isInEditMode && visible && fullscreenMode) {
        SideEffect {
            val activity = view.context.findActivity()
            if (activity != null) {
                WindowCompat.getInsetsController(activity.window, view)
                    .isAppearanceLightStatusBars = useLightStatusBarIcons
            }
        }
    }

    // Per-service landscape lock (always restores unspecified orientation on return to Home)
    DisposableEffect(visible, landscapeLocked) {
        val activity = view.context.findActivity()
        if (activity != null) {
            activity.requestedOrientation = if (visible && landscapeLocked) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
        onDispose {
            view.context.findActivity()?.requestedOrientation =
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Smart BackHandler: prefs sheet -> dropdown -> webView.goBack() -> return to Home keeping alive
    BackHandler(enabled = visible) {
        when {
            showPrefsSheet -> showPrefsSheet = false
            quickSwitcherExpanded -> quickSwitcherExpanded = false
            else -> onSmartBack()
        }
    }

    val chevronRotation by animateFloatAsState(
        targetValue = if (quickSwitcherExpanded) 180f else 0f,
        animationSpec = tween(200),
        label = "switcherChevron",
    )

    val animatedProgress by animateFloatAsState(
        targetValue = ((activeSession?.progress ?: 100) / 100f).coerceIn(0f, 1f),
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "webProgress",
    )

    val showProgressLine = activeSession != null && (activeSession.isLoading || activeSession.progress < 100)

    val routeDisplayName = activeRoute?.let { strings.routeKindLabel(it.kind.wireName) } ?: strings.routeKindCustom

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (fullscreenMode) animatedEdgeColor else colors.surface)
            .then(
                when {
                    fullscreenMode && isLandscape -> Modifier
                        .displayCutoutPadding()
                        .imePadding()
                    fullscreenMode -> Modifier
                        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                        .imePadding()
                    else -> Modifier
                        .navigationBarsPadding()
                        .imePadding()
                },
            ),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact WeChat Topbar (~48dp) — collapses smoothly in fullscreen mode
            AnimatedVisibility(
                visible = !fullscreenMode,
                enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(160)),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bar)
                        .statusBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left: ALWAYS returns directly to Home list keeping WebView alive
                        IconButton(
                            onClick = {
                                quickSwitcherExpanded = false
                                onBackToList()
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = strings.webBack,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                        }

                        // Center: tappable title + route subtitle -> animated quick switcher
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { quickSwitcherExpanded = !quickSwitcherExpanded }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = activeSession?.serviceName ?: strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.5.sp,
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .rotate(chevronRotation),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                StatusDot(
                                    online = activeSession != null && !activeSession.needsRouteReload,
                                    size = 5.dp,
                                )
                                val subtitle = buildString {
                                    if (activeSession?.isCustomUrl == true) {
                                        append(activeSession.loadedHost)
                                    } else {
                                        append(routeDisplayName)
                                        val host = activeSession?.loadedHost.orEmpty()
                                        if (host.isNotBlank()) {
                                            append(" · ")
                                            append(host)
                                        }
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        // Right: Overflow menu
                        Box {
                            IconButton(
                                onClick = { overflowExpanded = true },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = overflowExpanded,
                                onDismissRequest = { overflowExpanded = false },
                                containerColor = colors.surface,
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.webMenuReload, color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Refresh, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onReload()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (fullscreenMode) strings.webMenuExitFullscreen else strings.webMenuFullscreen,
                                            color = colors.textPrimary,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            if (fullscreenMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                            null,
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onToggleFullscreen()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (landscapeLocked) strings.webMenuUnlockOrientation else strings.webMenuLandscape,
                                            color = colors.textPrimary,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.ScreenRotation, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onToggleLandscape()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.webMenuOpenExternal, color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onOpenExternal()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.webMenuPreferences, color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Tune, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        showPrefsSheet = true
                                    },
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                                DropdownMenuItem(
                                    text = { Text(strings.webMenuCloseSession, color = colors.offlineRed) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Close, null, tint = colors.offlineRed, modifier = Modifier.size(19.dp))
                                    },
                                    onClick = {
                                        overflowExpanded = false
                                        onCloseActiveSession()
                                    },
                                )
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                }
            }

            // Thin animated loading progress line right under topbar
            AnimatedVisibility(
                visible = showProgressLine,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(260)),
            ) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = colors.accent,
                    trackColor = Color.Transparent,
                )
            }

            // Animated collapsible route-migration banner
            AnimatedVisibility(
                visible = activeSession?.needsRouteReload == true,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(150)),
            ) {
                val sid = activeSession?.serviceId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.warningAmberSoft)
                        .clickable {
                            if (sid != null) onReloadCurrentRoute(sid)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = colors.warningAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.routeSwitchedBanner(routeDisplayName),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.warningAmber,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { if (sid != null) onReloadCurrentRoute(sid) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = strings.webRouteReloadAction,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.warningAmber,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = { if (sid != null) onDismissRouteBanner(sid) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = strings.webRouteDismissAction,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                        )
                    }
                }
            }

            // Persistent Android FrameLayout WebView container + Quick Switcher & Fullscreen Pill overlays
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                val containerWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                val containerHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
                val maxListCeiling = 540.dp.coerceAtMost((maxHeight - 88.dp).coerceAtLeast(160.dp))
                val switcherListMaxHeight = (maxHeight * 0.68f).coerceIn(160.dp, maxListCeiling)

                PersistentWebViewHost(
                    webViewPool = webViewPool,
                    visible = visible,
                    modifier = Modifier.fillMaxSize(),
                )

                // Animated Quick-Switcher dropdown overlay (all home services, running prioritized)
                androidx.compose.animation.AnimatedVisibility(
                    visible = quickSwitcherExpanded,
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(140)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.scrim)
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = { quickSwitcherExpanded = false },
                            ),
                    )
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = quickSwitcherExpanded,
                    enter = expandVertically(tween(220, easing = FastOutSlowInEasing)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    QuickSwitcherDropdown(
                        activeServiceId = activeSession?.serviceId,
                        sessions = allSessions,
                        allServices = allServices,
                        listMaxHeight = switcherListMaxHeight,
                        fullscreenMode = fullscreenMode,
                        landscapeLocked = landscapeLocked,
                        onSelectSession = { serviceId ->
                            quickSwitcherExpanded = false
                            onSwitchToSession(serviceId)
                        },
                        onSelectService = { service ->
                            quickSwitcherExpanded = false
                            onOpenService(service)
                        },
                        onCloseSession = { serviceId ->
                            onCloseSessionFromSwitcher(serviceId)
                        },
                        onCloseAll = {
                            quickSwitcherExpanded = false
                            onCloseAllSessions()
                        },
                        onBackHome = {
                            quickSwitcherExpanded = false
                            onBackToList()
                        },
                        onReload = {
                            quickSwitcherExpanded = false
                            onReload()
                        },
                        onToggleLandscape = {
                            quickSwitcherExpanded = false
                            onToggleLandscape()
                        },
                        onToggleFullscreen = {
                            quickSwitcherExpanded = false
                            onToggleFullscreen()
                        },
                    )
                }

                // Draggable semi-transparent 3-line floating button in Fullscreen Immersive mode.
                // Stays mounted while fullscreen to remember dragged position, and smoothly hides
                // while QuickSwitcherDropdown is expanded so it never overlaps switcher items.
                if (visible && fullscreenMode) {
                    FullscreenFloatingPill(
                        pillVisible = !quickSwitcherExpanded,
                        containerWidthPx = containerWidthPx,
                        containerHeightPx = containerHeightPx,
                        onClick = { quickSwitcherExpanded = !quickSwitcherExpanded },
                    )
                }
            }
        }
    }

    // Per-service preferences bottom sheet
    val currentServiceId = activeSession?.serviceId
    if (showPrefsSheet && currentServiceId != null) {
        val context = LocalContext.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val notifPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission(),
        ) { }
        ModalBottomSheet(
            onDismissRequest = { showPrefsSheet = false },
            sheetState = sheetState,
            containerColor = colors.surface,
            contentColor = colors.textPrimary,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            ) {
                Text(
                    text = "${activeSession.serviceName} · ${strings.sheetLocalPrefsHeader}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                WeChatSwitchRow(
                    title = strings.sheetPrefKeepActive,
                    subtitle = strings.sheetPrefKeepActiveDesc,
                    checked = localPrefs.keepActiveInBackground,
                    onCheckedChange = { checked ->
                        onUpdateLocalPrefs(currentServiceId) { it.copy(keepActiveInBackground = checked) }
                        if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.POST_NOTIFICATIONS,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (!granted) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                WeChatSwitchRow(
                    title = strings.sheetPrefFullscreen,
                    checked = localPrefs.preferFullscreen,
                    onCheckedChange = { checked ->
                        onUpdateLocalPrefs(currentServiceId) { it.copy(preferFullscreen = checked) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                WeChatSwitchRow(
                    title = strings.sheetPrefLandscape,
                    checked = localPrefs.preferLandscape,
                    onCheckedChange = { checked ->
                        onUpdateLocalPrefs(currentServiceId) { it.copy(preferLandscape = checked) }
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                WeChatSwitchRow(
                    title = strings.sheetPrefOpenExternal,
                    checked = localPrefs.openExternal,
                    onCheckedChange = { checked ->
                        onUpdateLocalPrefs(currentServiceId) { it.copy(openExternal = checked) }
                    },
                )
            }
        }
    }
}

@Composable
private fun PersistentWebViewHost(
    webViewPool: WebViewPoolManager,
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    var containerRef by remember { mutableStateOf<FrameLayout?>(null) }

    DisposableEffect(webViewPool) {
        onDispose {
            containerRef?.let { webViewPool.detachContainer(it) }
            containerRef = null
        }
    }

    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                containerRef = this
                webViewPool.attachContainer(this)
            }
        },
        update = { container ->
            if (containerRef !== container) {
                containerRef = container
                webViewPool.attachContainer(container)
            }
            // Use View.INVISIBLE when offscreen so xterm.js keeps exact viewport dimensions
            // while preventing hidden WebViews from intercepting touch or IME focus.
            container.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSwitcherDropdown(
    activeServiceId: String?,
    sessions: List<WebViewSessionInfo>,
    allServices: List<PortalService>,
    listMaxHeight: Dp,
    fullscreenMode: Boolean,
    landscapeLocked: Boolean,
    onSelectSession: (String) -> Unit,
    onSelectService: (PortalService) -> Unit,
    onCloseSession: (String) -> Unit,
    onCloseAll: () -> Unit,
    onBackHome: () -> Unit,
    onReload: () -> Unit,
    onToggleLandscape: () -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val sessionsById = remember(sessions) { sessions.associateBy { it.serviceId } }
    val pinnedServices = remember(allServices) { allServices.filter { it.pinned } }
    val pinnedIds = remember(pinnedServices) { pinnedServices.map { it.id }.toSet() }
    val runningIds = remember(sessions) { sessions.map { it.serviceId }.toSet() }
    val nonPinnedRunningSessions = remember(sessions, pinnedIds) {
        sessions.filterNot { it.serviceId in pinnedIds }
    }
    val otherStoppedServices = remember(allServices, pinnedIds, runningIds) {
        allServices.filter { it.id !in pinnedIds && it.id !in runningIds }
    }

    Surface(
        color = colors.surface,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = listMaxHeight)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (sessions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.webQuickSwitcherRunning} (${sessions.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textSecondary,
                            )
                            Text(
                                text = strings.quickSwitcherSwipeHint,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                color = colors.textTertiary,
                            )
                        }
                        TextButton(
                            onClick = onCloseAll,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = strings.runningCloseAll,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.offlineRed,
                            )
                        }
                    }
                }

                // Block 1: Non-pinned running sessions (swipe-left closes smoothly; returns to Block 3 if configured)
                nonPinnedRunningSessions.forEachIndexed { idx, session ->
                    key("run_${session.serviceId}") {
                        val isCurrent = session.serviceId == activeServiceId
                        QuickSwitcherSwipeRow(
                            isRunning = true,
                            remainsAfterClose = false,
                            onClose = { onCloseSession(session.serviceId) },
                        ) {
                            QuickSwitcherItemContent(
                                iconId = session.icon,
                                name = session.serviceName,
                                subtitle = session.pageTitle.takeIf {
                                    it.isNotBlank() && !it.equals(session.serviceName, ignoreCase = true)
                                },
                                isCurrent = isCurrent,
                                isRunning = true,
                                keepActiveInBackground = session.keepActiveInBackground,
                                isOnline = true,
                                onClick = { onSelectSession(session.serviceId) },
                            )
                        }
                        if (idx < nonPinnedRunningSessions.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 58.dp),
                                thickness = 0.5.dp,
                                color = colors.divider,
                            )
                        }
                    }
                }

                // Block 2: Pinned services (stay listed in stable order; live ones snap cleanly back to stopped)
                if (pinnedServices.isNotEmpty()) {
                    if (nonPinnedRunningSessions.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                    Text(
                        text = strings.webQuickSwitcherPinned,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    pinnedServices.forEachIndexed { idx, service ->
                        key("pin_${service.id}") {
                            val liveSession = sessionsById[service.id]
                            val isRunning = liveSession != null
                            val isCurrent = service.id == activeServiceId
                            QuickSwitcherSwipeRow(
                                isRunning = isRunning,
                                remainsAfterClose = true,
                                onClose = { onCloseSession(service.id) },
                            ) {
                                QuickSwitcherItemContent(
                                    iconId = service.icon,
                                    name = service.name,
                                    subtitle = liveSession?.pageTitle?.takeIf {
                                        it.isNotBlank() && !it.equals(service.name, ignoreCase = true)
                                    },
                                    portOrLinkTag = if (!isRunning) {
                                        if (service.isCustomUrl) strings.badgeExternalLink else ":${service.port}"
                                    } else {
                                        null
                                    },
                                    portTagMonospace = !service.isCustomUrl,
                                    isCurrent = isCurrent,
                                    isRunning = isRunning,
                                    keepActiveInBackground = liveSession?.keepActiveInBackground == true,
                                    isOnline = service.status.online,
                                    onClick = {
                                        if (isRunning) onSelectSession(service.id)
                                        else onSelectService(service)
                                    },
                                )
                            }
                            if (idx < pinnedServices.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 58.dp),
                                    thickness = 0.5.dp,
                                    color = colors.divider,
                                )
                            }
                        }
                    }
                }

                // Block 3: All remaining non-pinned, stopped home services in exact home-screen order
                if (otherStoppedServices.isNotEmpty()) {
                    if (nonPinnedRunningSessions.isNotEmpty() || pinnedServices.isNotEmpty()) {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                    Text(
                        text = strings.webQuickSwitcherOther,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                    )
                    otherStoppedServices.forEachIndexed { idx, service ->
                        key("other_${service.id}") {
                            QuickSwitcherItemContent(
                                iconId = service.icon,
                                name = service.name,
                                subtitle = null,
                                portOrLinkTag = if (service.isCustomUrl) strings.badgeExternalLink else ":${service.port}",
                                portTagMonospace = !service.isCustomUrl,
                                isCurrent = false,
                                isRunning = false,
                                isOnline = service.status.online,
                                onClick = { onSelectService(service) },
                            )
                            if (idx < otherStoppedServices.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 58.dp),
                                    thickness = 0.5.dp,
                                    color = colors.divider,
                                )
                            }
                        }
                    }
                }
            }

            // Pinned 4-button action toolbar (always visible without scrolling)
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.bar.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickSwitcherActionItem(
                    icon = Icons.Rounded.Home,
                    label = strings.webToolbarHome,
                    highlighted = false,
                    onClick = onBackHome,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    thickness = 0.5.dp,
                    color = colors.divider,
                )
                QuickSwitcherActionItem(
                    icon = Icons.Rounded.Refresh,
                    label = strings.webToolbarReload,
                    highlighted = false,
                    onClick = onReload,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    thickness = 0.5.dp,
                    color = colors.divider,
                )
                QuickSwitcherActionItem(
                    icon = Icons.Rounded.ScreenRotation,
                    label = if (landscapeLocked) strings.webToolbarUnlockLandscape else strings.webToolbarLandscape,
                    highlighted = landscapeLocked,
                    onClick = onToggleLandscape,
                    modifier = Modifier.weight(1f),
                )
                VerticalDivider(
                    modifier = Modifier.height(26.dp),
                    thickness = 0.5.dp,
                    color = colors.divider,
                )
                QuickSwitcherActionItem(
                    icon = if (fullscreenMode) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    label = if (fullscreenMode) strings.webToolbarExitFullscreen else strings.webToolbarFullscreen,
                    highlighted = fullscreenMode,
                    onClick = onToggleFullscreen,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun QuickSwitcherActionItem(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PortalTheme.colors
    val contentColor = if (highlighted) colors.accent else colors.textPrimary

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickSwitcherSwipeRow(
    isRunning: Boolean,
    remainsAfterClose: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val haptic = LocalHapticFeedback.current
    val currentIsRunning by rememberUpdatedState(isRunning)
    val currentRemains by rememberUpdatedState(remainsAfterClose)
    val currentOnClose by rememberUpdatedState(onClose)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && currentIsRunning) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnClose()
                // Snap cleanly back when the pinned item stays in the dropdown; dismiss smoothly when removed
                !currentRemains
            } else {
                false
            }
        },
    )

    // Guarantee smooth settle back to 0px when a pinned row transitions running -> stopped on the same frame
    LaunchedEffect(isRunning, remainsAfterClose) {
        if (!isRunning && remainsAfterClose && dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
            dismissState.reset()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = isRunning,
        gesturesEnabled = isRunning,
        backgroundContent = {
            val revealing = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val bgColor by animateColorAsState(
                targetValue = when {
                    !revealing -> Color.Transparent
                    dismissState.targetValue == SwipeToDismissBoxValue.EndToStart -> Color(0xFFFA5151)
                    else -> Color(0xFFFA5151).copy(alpha = 0.85f)
                },
                label = "switcherSwipeCloseBg",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (revealing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.swipeCloseAction,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = strings.swipeCloseAction,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
    ) {
        content()
    }
}

@Composable
private fun QuickSwitcherItemContent(
    iconId: String,
    name: String,
    subtitle: String?,
    isCurrent: Boolean,
    isRunning: Boolean,
    isOnline: Boolean,
    onClick: () -> Unit,
    keepActiveInBackground: Boolean = false,
    portOrLinkTag: String? = null,
    portTagMonospace: Boolean = true,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) colors.accentSoft else colors.surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ServiceIconTile(iconId = iconId, size = 32.dp, cornerRadius = 8.dp)
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        when {
            isCurrent -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (keepActiveInBackground) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = colors.onlineGreen,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            isRunning -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (keepActiveInBackground) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = colors.onlineGreen,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    PillTag(
                        text = strings.badgeLive,
                        containerColor = colors.onlineGreenSoft,
                        contentColor = colors.onlineGreen,
                    )
                }
            }
            else -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!portOrLinkTag.isNullOrBlank()) {
                        PillTag(
                            text = portOrLinkTag,
                            containerColor = colors.pillBg,
                            contentColor = colors.textSecondary,
                            monospace = portTagMonospace,
                        )
                    }
                    StatusDot(online = isOnline, size = 6.dp)
                }
            }
        }
    }
}

@Composable
private fun FullscreenFloatingPill(
    pillVisible: Boolean,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onClick: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val density = LocalDensity.current
    val pillSize = 40.dp
    val pillSizePx = with(density) { pillSize.toPx() }
    val marginPx = with(density) { 12.dp.toPx() }

    val maxOffsetX = (containerWidthPx - pillSizePx - marginPx).coerceAtLeast(marginPx)
    val maxOffsetY = (containerHeightPx - pillSizePx - marginPx).coerceAtLeast(marginPx)

    var offsetX by remember { mutableFloatStateOf(-1f) }
    var offsetY by remember { mutableFloatStateOf(-1f) }
    var dockedRight by remember { mutableStateOf(true) }
    var isDragging by remember { mutableStateOf(false) }
    var animateSnap by remember { mutableStateOf(false) }

    // Keep docked smoothly to left/right edge on initial layout and orientation changes
    LaunchedEffect(containerWidthPx, containerHeightPx) {
        if (containerWidthPx > 0f && containerHeightPx > 0f) {
            animateSnap = false
            offsetX = if (dockedRight) maxOffsetX else marginPx
            offsetY = if (offsetY < 0f) {
                (containerHeightPx * 0.16f).coerceIn(marginPx, maxOffsetY)
            } else {
                offsetY.coerceIn(marginPx, maxOffsetY)
            }
        }
    }

    val targetX = (if (offsetX < 0f) maxOffsetX else offsetX).coerceIn(marginPx, maxOffsetX)
    val animatedX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = if (isDragging || !animateSnap) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "floatingPillEdgeSnap",
    )
    val clampedY = (if (offsetY < 0f) (containerHeightPx * 0.16f) else offsetY).coerceIn(marginPx, maxOffsetY)

    Box(
        modifier = Modifier
            .offset { IntOffset(animatedX.roundToInt(), clampedY.roundToInt()) },
    ) {
        androidx.compose.animation.AnimatedVisibility(
            visible = pillVisible,
            enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.85f),
            exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.85f),
        ) {
            Box(
                modifier = Modifier
                    .size(pillSize)
                    .pointerInput(containerWidthPx, containerHeightPx) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                                animateSnap = false
                            },
                            onDragEnd = {
                                isDragging = false
                                animateSnap = true
                                dockedRight = offsetX + pillSizePx / 2f >= containerWidthPx / 2f
                                offsetX = if (dockedRight) maxOffsetX else marginPx
                            },
                            onDragCancel = {
                                isDragging = false
                                animateSnap = true
                                dockedRight = offsetX + pillSizePx / 2f >= containerWidthPx / 2f
                                offsetX = if (dockedRight) maxOffsetX else marginPx
                            },
                        ) { change, dragAmount ->
                            change.consume()
                            val baseX = if (offsetX < 0f) maxOffsetX else offsetX
                            val baseY = if (offsetY < 0f) (containerHeightPx * 0.16f) else offsetY
                            offsetX = (baseX + dragAmount.x).coerceIn(marginPx, maxOffsetX)
                            offsetY = (baseY + dragAmount.y).coerceIn(marginPx, maxOffsetY)
                        }
                    }
                    .clip(CircleShape)
                    .background(Color(0xB818181B))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = strings.webFloatingMenuDesc,
                    tint = Color.White.copy(alpha = 0.94f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
