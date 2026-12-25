package io.katastack.portal.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.katastack.portal.data.PortalUrlBuilder
import io.katastack.portal.model.PORTAL_VALID_GROUPS
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.model.WebViewSessionInfo
import io.katastack.portal.ui.components.PillTag
import io.katastack.portal.ui.components.ServiceIconTile
import io.katastack.portal.ui.components.StatusDot
import io.katastack.portal.ui.components.WeChatListDivider
import io.katastack.portal.ui.components.WeChatSectionHeader
import io.katastack.portal.ui.components.WeChatSettingsRow
import io.katastack.portal.ui.components.WeChatSwitchRow
import io.katastack.portal.ui.components.WeChatTopBar
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalMonoStyle
import io.katastack.portal.ui.theme.PortalTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalsScreen(
    activeProfile: PortalProfile?,
    activeRoute: PortalRoute?,
    bootstrap: PortalBootstrapPayload?,
    sessions: List<WebViewSessionInfo>,
    servicePrefsMap: Map<String, ServiceLocalPrefs>,
    isRefreshing: Boolean,
    isOfflineError: Boolean,
    onRefresh: () -> Unit,
    onOpenRouteManager: () -> Unit,
    onOpenService: (PortalService) -> Unit,
    onAddServiceClick: () -> Unit,
    onScanPortsClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onTogglePin: (PortalService) -> Unit,
    onEditService: (PortalService) -> Unit,
    onCloseSession: (String) -> Unit,
    onCloseAllSessions: () -> Unit,
    onOpenExternal: (PortalService) -> Unit,
    onUpdateLocalPrefs: (String, (ServiceLocalPrefs) -> ServiceLocalPrefs) -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors

    var plusMenuExpanded by remember { mutableStateOf(false) }
    var actionSheetService by remember { mutableStateOf<PortalService?>(null) }

    val allServices = bootstrap?.services.orEmpty()
    val liveSessionsById = remember(sessions) { sessions.associateBy { it.serviceId } }
    val liveSessionIds = remember(liveSessionsById) { liveSessionsById.keys }
    val pinnedServices = remember(allServices) { allServices.filter { it.pinned } }
    val unpinnedByGroup = remember(allServices) {
        val unpinned = allServices.filterNot { it.pinned }
        PORTAL_VALID_GROUPS.mapNotNull { groupKey ->
            val groupItems = unpinned.filter { it.group.equals(groupKey, ignoreCase = true) }
            if (groupItems.isEmpty()) null else groupKey to groupItems
        } + run {
            val unknown = unpinned.filter { svc ->
                PORTAL_VALID_GROUPS.none { it.equals(svc.group, ignoreCase = true) }
            }
            if (unknown.isEmpty()) emptyList() else listOf("other" to unknown)
        }
    }

    val portalTitle = bootstrap?.title?.takeIf { it.isNotBlank() }
        ?: activeProfile?.name?.takeIf { it.isNotBlank() }
        ?: strings.appTitle

    val routePillLabel = remember(activeRoute, isOfflineError, strings) {
        when {
            activeRoute == null -> strings.routeDetecting
            isOfflineError -> "${strings.routeKindLabel(activeRoute.kind.wireName)} · ${strings.routeOffline}"
            else -> {
                val host = PortalUrlBuilder.extractHost(activeRoute.url)
                val kind = strings.routeKindLabel(activeRoute.kind.wireName)
                if (host != null && host.length <= 16) "$kind · $host" else kind
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        WeChatTopBar(
            title = portalTitle,
            actions = {
                // Tappable active-route pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.pillBg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenRouteManager),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        StatusDot(
                            online = activeRoute != null && !isOfflineError,
                            size = 6.dp,
                            pulse = activeRoute != null && !isOfflineError,
                        )
                        Text(
                            text = routePillLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // WeChat '+' popover menu button
                Box {
                    IconButton(
                        onClick = { plusMenuExpanded = true },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircleOutline,
                            contentDescription = strings.menuAddService,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = plusMenuExpanded,
                        onDismissRequest = { plusMenuExpanded = false },
                        containerColor = if (colors.isDark) Color(0xFF2C2C2E) else Color(0xFF3A3A3C),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        WeChatPopoverItem(
                            icon = Icons.Rounded.Add,
                            label = strings.menuAddService,
                            onClick = {
                                plusMenuExpanded = false
                                onAddServiceClick()
                            },
                        )
                        WeChatPopoverItem(
                            icon = Icons.Rounded.Radar,
                            label = strings.menuScanPorts,
                            onClick = {
                                plusMenuExpanded = false
                                onScanPortsClick()
                            },
                        )
                        WeChatPopoverItem(
                            icon = Icons.Rounded.QrCodeScanner,
                            label = strings.menuScanQr,
                            onClick = {
                                plusMenuExpanded = false
                                onScanQrClick()
                            },
                        )
                        WeChatPopoverItem(
                            icon = Icons.Rounded.Refresh,
                            label = strings.menuRefresh,
                            onClick = {
                                plusMenuExpanded = false
                                onRefresh()
                            },
                        )
                        if (sessions.isNotEmpty()) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = Color.White.copy(alpha = 0.14f),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                            )
                            WeChatPopoverItem(
                                icon = Icons.Rounded.Close,
                                label = strings.menuCloseAllRunning(sessions.size),
                                tint = Color(0xFFFF7B7B),
                                onClick = {
                                    plusMenuExpanded = false
                                    onCloseAllSessions()
                                },
                            )
                        }
                    }
                }
            },
        )

        // Offline cache notice banner
        AnimatedVisibility(
            visible = isOfflineError,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.warningAmberSoft)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = colors.warningAmber,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.offlineCacheBanner,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warningAmber,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onRefresh,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = strings.actionRetry,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.warningAmber,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (allServices.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = strings.servicesEmptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = strings.servicesEmptyHint,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    // WeChat shaded Pinned section at top
                    if (pinnedServices.isNotEmpty()) {
                        itemsIndexed(
                            items = pinnedServices,
                            key = { _, svc -> "pin_${svc.id}" },
                        ) { index, service ->
                            val liveSession = liveSessionsById[service.id]
                            SwipeableServiceListRow(
                                service = service,
                                isLive = liveSession != null,
                                keepActiveInBackground = liveSession?.keepActiveInBackground == true,
                                isPinnedSurface = true,
                                onClick = { onOpenService(service) },
                                onLongClick = { actionSheetService = service },
                                onCloseSession = onCloseSession,
                            )
                            if (index < pinnedServices.lastIndex) {
                                WeChatListDivider(
                                    modifier = Modifier.background(colors.pinnedSurface),
                                )
                            } else {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            }
                        }
                    }

                    // Compact grouped sections below
                    unpinnedByGroup.forEach { (groupKey, groupServices) ->
                        val onlineInGroup = groupServices.count { it.status.online }
                        item(key = "hdr_$groupKey") {
                            WeChatSectionHeader(
                                title = strings.groupTitle(groupKey),
                                trailing = strings.onlineCountLabel(onlineInGroup, groupServices.size),
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                        }
                        itemsIndexed(
                            items = groupServices,
                            key = { _, svc -> "svc_${svc.id}" },
                        ) { index, service ->
                            val liveSession = liveSessionsById[service.id]
                            SwipeableServiceListRow(
                                service = service,
                                isLive = liveSession != null,
                                keepActiveInBackground = liveSession?.keepActiveInBackground == true,
                                isPinnedSurface = false,
                                onClick = { onOpenService(service) },
                                onLongClick = { actionSheetService = service },
                                onCloseSession = onCloseSession,
                            )
                            if (index < groupServices.lastIndex) {
                                WeChatListDivider(
                                    modifier = Modifier.background(colors.surface),
                                )
                            } else {
                                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press WeChat-style action bottom sheet
    actionSheetService?.let { selected ->
        val freshService = allServices.firstOrNull { it.id == selected.id } ?: selected
        val isRunning = freshService.id in liveSessionIds
        val localPrefs = servicePrefsMap[freshService.id] ?: ServiceLocalPrefs()
        val resolvedUrl = activeRoute?.url?.let { base ->
            if (freshService.isCustomUrl) freshService.customUrl
            else runCatching { PortalUrlBuilder.buildServiceUrl(freshService, base) }.getOrNull()
        }

        ServiceActionBottomSheet(
            service = freshService,
            resolvedUrl = resolvedUrl,
            isRunning = isRunning,
            localPrefs = localPrefs,
            onTogglePin = {
                actionSheetService = null
                onTogglePin(freshService)
            },
            onEdit = {
                actionSheetService = null
                onEditService(freshService)
            },
            onCloseSession = {
                actionSheetService = null
                onCloseSession(freshService.id)
            },
            onOpenExternal = {
                actionSheetService = null
                onOpenExternal(freshService)
            },
            onToggleOpenExternalPref = { checked ->
                onUpdateLocalPrefs(freshService.id) { it.copy(openExternal = checked) }
            },
            onToggleFullscreenPref = { checked ->
                onUpdateLocalPrefs(freshService.id) { it.copy(preferFullscreen = checked) }
            },
            onToggleLandscapePref = { checked ->
                onUpdateLocalPrefs(freshService.id) { it.copy(preferLandscape = checked) }
            },
            onToggleKeepActivePref = { checked ->
                onUpdateLocalPrefs(freshService.id) { it.copy(keepActiveInBackground = checked) }
            },
            onDismiss = { actionSheetService = null },
        )
    }
}

@Composable
private fun WeChatPopoverItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = tint,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = 0.92f),
                modifier = Modifier.size(19.dp),
            )
        },
        onClick = onClick,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableServiceListRow(
    service: PortalService,
    isLive: Boolean,
    keepActiveInBackground: Boolean,
    isPinnedSurface: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onCloseSession: (String) -> Unit,
) {
    val strings = LocalPortalStrings.current
    val haptic = LocalHapticFeedback.current
    val currentIsLive by rememberUpdatedState(isLive)
    val currentOnClose by rememberUpdatedState(onCloseSession)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart && currentIsLive) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnClose(service.id)
                // Always return false so the row snaps cleanly back to settled position as stopped
                false
            } else {
                false
            }
        },
    )

    // Ensure row smoothly animates back to Settled even if gesturesEnabled flips to false on the same frame
    LaunchedEffect(isLive) {
        if (!isLive && dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
            dismissState.reset()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = isLive,
        gesturesEnabled = isLive,
        backgroundContent = {
            val revealing = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val bgColor by animateColorAsState(
                targetValue = when {
                    !revealing -> Color.Transparent
                    dismissState.targetValue == SwipeToDismissBoxValue.EndToStart -> Color(0xFFFA5151)
                    else -> Color(0xFFFA5151).copy(alpha = 0.85f)
                },
                label = "terminalSwipeCloseBg",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                if (revealing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.swipeCloseAction,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = strings.swipeCloseAction,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
    ) {
        ServiceListRow(
            service = service,
            isLive = isLive,
            keepActiveInBackground = keepActiveInBackground,
            isPinnedSurface = isPinnedSurface,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServiceListRow(
    service: PortalService,
    isLive: Boolean,
    keepActiveInBackground: Boolean,
    isPinnedSurface: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val rowBg = if (isPinnedSurface) colors.pinnedSurface else colors.surface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Icon tile with crisp live dot overlay when running in WebView pool
        Box {
            ServiceIconTile(
                iconId = service.icon,
                size = 44.dp,
                cornerRadius = 10.dp,
            )
            if (isLive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(colors.onlineGreen)
                        .border(2.dp, rowBg, CircleShape),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Main text column
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = service.name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.5.sp,
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                PillTag(
                    text = if (service.isCustomUrl) strings.badgeExternalLink else ":${service.port}",
                    containerColor = colors.pillBg,
                    contentColor = colors.textSecondary,
                    monospace = !service.isCustomUrl,
                )
            }

            if (service.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = service.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        // Right telemetry & Live badge column
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isLive) {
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusDot(
                    online = service.status.online,
                    size = 6.dp,
                )
                Text(
                    text = if (service.status.online) {
                        strings.onlineLatency(service.status.latencyMs)
                    } else {
                        strings.statusOffline
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (service.status.online) colors.textSecondary else colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServiceActionBottomSheet(
    service: PortalService,
    resolvedUrl: String?,
    isRunning: Boolean,
    localPrefs: ServiceLocalPrefs,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onCloseSession: () -> Unit,
    onOpenExternal: () -> Unit,
    onToggleOpenExternalPref: (Boolean) -> Unit,
    onToggleFullscreenPref: (Boolean) -> Unit,
    onToggleLandscapePref: (Boolean) -> Unit,
    onToggleKeepActivePref: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* User decision reflected automatically by system notification permission state */ }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ServiceIconTile(iconId = service.icon, size = 40.dp, cornerRadius = 9.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = service.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!resolvedUrl.isNullOrBlank()) {
                        Text(
                            text = resolvedUrl,
                            style = PortalMonoStyle.copy(fontSize = 11.5.sp),
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            // Primary actions
            WeChatSettingsRow(
                title = if (service.pinned) strings.sheetUnpin else strings.sheetPin,
                leadingIcon = Icons.Rounded.PushPin,
                leadingTint = colors.accent,
                showChevron = false,
                onClick = onTogglePin,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)

            WeChatSettingsRow(
                title = strings.sheetEditService,
                leadingIcon = Icons.Rounded.Edit,
                leadingTint = colors.textPrimary,
                showChevron = false,
                onClick = onEdit,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)

            WeChatSettingsRow(
                title = strings.sheetOpenExternalNow,
                leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                leadingTint = colors.textPrimary,
                showChevron = false,
                onClick = onOpenExternal,
            )

            if (isRunning) {
                HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                WeChatSettingsRow(
                    title = strings.sheetCloseKeepAlive,
                    leadingIcon = Icons.Rounded.Close,
                    destructive = true,
                    showChevron = false,
                    onClick = onCloseSession,
                )
            }

            // Local device preferences
            HorizontalDivider(thickness = 6.dp, color = colors.bg)
            Text(
                text = strings.sheetLocalPrefsHeader,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
            )

            WeChatSwitchRow(
                title = strings.sheetPrefKeepActive,
                subtitle = strings.sheetPrefKeepActiveDesc,
                checked = localPrefs.keepActiveInBackground,
                onCheckedChange = { checked ->
                    onToggleKeepActivePref(checked)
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
                onCheckedChange = onToggleFullscreenPref,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
            WeChatSwitchRow(
                title = strings.sheetPrefLandscape,
                checked = localPrefs.preferLandscape,
                onCheckedChange = onToggleLandscapePref,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
            WeChatSwitchRow(
                title = strings.sheetPrefOpenExternal,
                checked = localPrefs.openExternal,
                onCheckedChange = onToggleOpenExternalPref,
            )
        }
    }
}
