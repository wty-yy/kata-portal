package io.katastack.portal.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.katastack.portal.BuildConfig
import io.katastack.portal.model.AppLanguage
import io.katastack.portal.model.AppSettings
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteSelectionMode
import io.katastack.portal.model.ThemeMode
import io.katastack.portal.model.TrustedCertRecord
import io.katastack.portal.ui.components.PillTag
import io.katastack.portal.ui.components.StatusDot
import io.katastack.portal.ui.components.WeChatSectionHeader
import io.katastack.portal.ui.components.WeChatSettingsGroup
import io.katastack.portal.ui.components.WeChatSettingsRow
import io.katastack.portal.ui.components.WeChatSwitchRow
import io.katastack.portal.ui.components.WeChatTopBar
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalMonoStyle
import io.katastack.portal.ui.theme.PortalTheme
import io.katastack.portal.update.ReleaseUpdateInfo
import io.katastack.portal.update.UpdateCheckResult
import kotlin.math.roundToInt

@Composable
fun MeScreen(
    profiles: List<PortalProfile>,
    activeProfile: PortalProfile?,
    activeRoute: PortalRoute?,
    appSettings: AppSettings,
    trustedCerts: List<TrustedCertRecord>,
    isOfflineError: Boolean,
    isCheckingUpdate: Boolean,
    availableUpdate: ReleaseUpdateInfo?,
    lastUpdateCheckResult: UpdateCheckResult?,
    onOpenRouteManager: () -> Unit,
    onScanQrRepair: (addAsNewProfile: Boolean) -> Unit,
    onAddProfileByUrl: (String) -> Unit,
    onSwitchProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetMaxKeepAlive: (Int) -> Unit,
    onSetDefaultOpenFullscreen: (Boolean) -> Unit,
    onSetPauseBackgroundWebViews: (Boolean) -> Unit,
    onSetAutoReloadRoute: (Boolean) -> Unit,
    onSetForegroundNotif: (Boolean) -> Unit,
    onNotifPermissionDenied: () -> Unit,
    onOpenTrustedCerts: () -> Unit,
    onClearWebViewCache: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onSetUpdateMirrorPrefix: (String) -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current

    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showAddProfileDialog by remember { mutableStateOf(false) }
    var showMirrorDialog by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onSetForegroundNotif(true)
        } else {
            onSetForegroundNotif(false)
            onNotifPermissionDenied()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        WeChatTopBar(title = strings.meTitle)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            // Section 1: Portal Node & Network
            item(key = "sec_portal") {
                WeChatSectionHeader(title = strings.meSectionPortal)
                WeChatSettingsGroup {
                    // Active node summary header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenRouteManager)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = activeProfile?.name ?: strings.appTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (activeProfile != null) {
                                    PillTag(
                                        text = if (activeProfile.selectionMode == RouteSelectionMode.AUTO) {
                                            strings.routeAuto
                                        } else {
                                            activeRoute?.displayLabel() ?: strings.routeKindCustom
                                        },
                                        containerColor = colors.pillBg,
                                        contentColor = colors.textSecondary,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                StatusDot(online = activeRoute != null && !isOfflineError, size = 6.dp)
                                Text(
                                    text = activeRoute?.url ?: strings.routeOffline,
                                    style = PortalMonoStyle.copy(fontSize = 11.5.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSettingsRow(
                        title = strings.meManageRoutes,
                        leadingIcon = Icons.Rounded.Router,
                        trailingText = activeProfile?.let { "${it.routes.size}" },
                        onClick = onOpenRouteManager,
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSettingsRow(
                        title = strings.meRepairQr,
                        leadingIcon = Icons.Rounded.QrCodeScanner,
                        leadingTint = colors.onlineGreen,
                        onClick = { onScanQrRepair(false) },
                    )
                }
            }

            // Section 2: Profiles (multi-profile foundation)
            item(key = "sec_profiles") {
                WeChatSectionHeader(title = strings.meSectionProfiles)
                WeChatSettingsGroup {
                    profiles.forEachIndexed { idx, profile ->
                        val isCurrent = profile.id == activeProfile?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!isCurrent) onSwitchProfile(profile.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = if (isCurrent) FontWeight.Medium else FontWeight.Normal,
                                    ),
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = profile.resolveActiveRoute()?.url ?: "",
                                    style = PortalMonoStyle.copy(fontSize = 11.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = colors.onlineGreen,
                                    modifier = Modifier.size(20.dp),
                                )
                            } else if (profiles.size > 1) {
                                IconButton(
                                    onClick = { onDeleteProfile(profile.id) },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.editorDelete,
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                    }
                    WeChatSettingsRow(
                        title = strings.meAddProfile,
                        leadingIcon = Icons.Rounded.Add,
                        leadingTint = colors.accent,
                        onClick = { showAddProfileDialog = true },
                    )
                }
            }

            // Section 3: Appearance & Language
            item(key = "sec_appearance") {
                WeChatSectionHeader(title = strings.meSectionAppearance)
                WeChatSettingsGroup {
                    SegmentedSettingRow(
                        title = strings.meTheme,
                        icon = Icons.Rounded.Palette,
                        options = listOf(
                            ThemeMode.SYSTEM to strings.meThemeSystem,
                            ThemeMode.LIGHT to strings.meThemeLight,
                            ThemeMode.DARK to strings.meThemeDark,
                        ),
                        selected = appSettings.themeMode,
                        onSelect = onSetThemeMode,
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                    SegmentedSettingRow(
                        title = strings.meLanguage,
                        icon = Icons.Rounded.Language,
                        options = listOf(
                            AppLanguage.SYSTEM to strings.meLangSystem,
                            AppLanguage.ZH to strings.meLangZh,
                            AppLanguage.EN to strings.meLangEn,
                        ),
                        selected = appSettings.language,
                        onSelect = onSetLanguage,
                    )
                }
            }

            // Section 4: WebView Keep-Alive Engine
            item(key = "sec_engine") {
                WeChatSectionHeader(title = strings.meSectionEngine)
                WeChatSettingsGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = strings.mePoolLimit,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textPrimary,
                            )
                            PillTag(
                                text = strings.poolLimitValue(appSettings.maxKeepAliveCount),
                                containerColor = colors.accentSoft,
                                contentColor = colors.accent,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = strings.mePoolLimitDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                        Slider(
                            value = appSettings.maxKeepAliveCount.toFloat(),
                            onValueChange = { value ->
                                val rounded = value.roundToInt().coerceIn(
                                    AppSettings.MIN_KEEP_ALIVE_COUNT,
                                    AppSettings.MAX_KEEP_ALIVE_COUNT,
                                )
                                if (rounded != appSettings.maxKeepAliveCount) {
                                    onSetMaxKeepAlive(rounded)
                                }
                            },
                            valueRange = AppSettings.MIN_KEEP_ALIVE_COUNT.toFloat()..AppSettings.MAX_KEEP_ALIVE_COUNT.toFloat(),
                            steps = AppSettings.MAX_KEEP_ALIVE_COUNT - AppSettings.MIN_KEEP_ALIVE_COUNT - 1,
                            colors = SliderDefaults.colors(
                                thumbColor = colors.accent,
                                activeTrackColor = colors.accent,
                                inactiveTrackColor = colors.divider,
                            ),
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.meDefaultFullscreen,
                        subtitle = strings.meDefaultFullscreenDesc,
                        leadingIcon = Icons.Rounded.Fullscreen,
                        checked = appSettings.defaultOpenFullscreen,
                        onCheckedChange = onSetDefaultOpenFullscreen,
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.mePauseBackgroundWebViews,
                        subtitle = strings.mePauseBackgroundWebViewsDesc,
                        leadingIcon = Icons.Rounded.BatterySaver,
                        leadingTint = colors.onlineGreen,
                        checked = appSettings.pauseBackgroundWebViews,
                        onCheckedChange = onSetPauseBackgroundWebViews,
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.meAutoReloadRoute,
                        subtitle = strings.meAutoReloadRouteDesc,
                        leadingIcon = Icons.Rounded.Sync,
                        checked = appSettings.autoReloadOnRouteSwitch,
                        onCheckedChange = onSetAutoReloadRoute,
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.meForegroundNotif,
                        subtitle = strings.meForegroundNotifDesc,
                        leadingIcon = Icons.Rounded.NotificationsActive,
                        leadingTint = colors.onlineGreen,
                        checked = appSettings.keepAliveNotificationEnabled,
                        onCheckedChange = { enable ->
                            if (!enable) {
                                onSetForegroundNotif(false)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onSetForegroundNotif(true)
                                } else {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            } else {
                                onSetForegroundNotif(true)
                            }
                        },
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSettingsRow(
                        title = strings.meBatterySettings,
                        subtitle = strings.meBatterySettingsDesc,
                        leadingIcon = Icons.Rounded.BatteryStd,
                        leadingTint = colors.textSecondary,
                        onClick = {
                            runCatching {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null),
                                )
                                context.startActivity(intent)
                            }
                        },
                    )
                }
            }

            // Section 5: Security & Storage
            item(key = "sec_security") {
                WeChatSectionHeader(title = strings.meSectionSecurity)
                WeChatSettingsGroup {
                    WeChatSettingsRow(
                        title = strings.meTrustedCerts,
                        leadingIcon = Icons.Rounded.Security,
                        trailingText = strings.trustedCertCount(trustedCerts.size),
                        onClick = onOpenTrustedCerts,
                    )
                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSettingsRow(
                        title = strings.meClearCache,
                        subtitle = strings.meClearCacheDesc,
                        leadingIcon = Icons.Rounded.CleaningServices,
                        destructive = true,
                        showChevron = false,
                        onClick = { showClearCacheDialog = true },
                    )
                }
            }

            // Section 6: About & Updates
            item(key = "sec_updates") {
                WeChatSectionHeader(title = strings.meSectionUpdates)
                WeChatSettingsGroup {
                    WeChatSettingsRow(
                        title = strings.meCheckUpdates,
                        subtitle = "v${BuildConfig.VERSION_NAME}",
                        leadingIcon = Icons.Rounded.SystemUpdate,
                        leadingTint = colors.accent,
                        trailingContent = {
                            when {
                                isCheckingUpdate -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            color = colors.accent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = strings.meUpdateChecking,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary,
                                        )
                                    }
                                }
                                availableUpdate != null -> {
                                    PillTag(
                                        text = strings.meUpdateNewBadge(availableUpdate.versionName),
                                        containerColor = colors.offlineRed,
                                        contentColor = Color.White,
                                    )
                                }
                                lastUpdateCheckResult is UpdateCheckResult.UpToDate -> {
                                    Text(
                                        text = strings.meUpdateUpToDate,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onlineGreen,
                                    )
                                }
                                lastUpdateCheckResult is UpdateCheckResult.NoReleasesYet -> {
                                    Text(
                                        text = strings.meUpdateNoReleases,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary,
                                    )
                                }
                                lastUpdateCheckResult is UpdateCheckResult.Error -> {
                                    Text(
                                        text = strings.meUpdateCheckFailed,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.offlineRed,
                                    )
                                }
                                else -> {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = PortalMonoStyle.copy(fontSize = 12.sp),
                                        color = colors.textSecondary,
                                    )
                                }
                            }
                        },
                        onClick = onCheckForUpdates,
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.meAutoCheckUpdates,
                        subtitle = strings.meAutoCheckUpdatesDesc,
                        leadingIcon = Icons.Rounded.Update,
                        leadingTint = colors.onlineGreen,
                        checked = appSettings.autoCheckUpdates,
                        onCheckedChange = onSetAutoCheckUpdates,
                    )

                    HorizontalDivider(modifier = Modifier.padding(start = 48.dp), thickness = 0.5.dp, color = colors.divider)
                    WeChatSettingsRow(
                        title = strings.meUpdateMirror,
                        leadingIcon = Icons.Rounded.CloudDownload,
                        leadingTint = colors.textSecondary,
                        trailingText = appSettings.updateMirrorPrefix.ifBlank { strings.meUpdateMirrorDirect },
                        onClick = { showMirrorDialog = true },
                    )
                }
            }

            // Footer version info
            item(key = "version_footer") {
                Text(
                    text = "${strings.meVersionLabel} v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 20.dp),
                )
            }
        }
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(strings.meClearCacheConfirmTitle) },
            text = { Text(strings.meClearCacheConfirmBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showClearCacheDialog = false
                        onClearWebViewCache()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.offlineRed),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(strings.actionClear, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text(strings.actionCancel, color = colors.textSecondary)
                }
            },
        )
    }

    if (showAddProfileDialog) {
        var urlInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProfileDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(strings.meAddProfile) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = { Text(strings.onboardingUrlPlaceholder, color = colors.textTertiary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            showAddProfileDialog = false
                            onScanQrRepair(true)
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.QrCodeScanner,
                            contentDescription = null,
                            tint = colors.onlineGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.onboardingScanQr, color = colors.onlineGreen)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (urlInput.isNotBlank()) {
                            showAddProfileDialog = false
                            onAddProfileByUrl(urlInput.trim())
                        }
                    },
                    enabled = urlInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text(strings.onboardingConnect, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddProfileDialog = false }) {
                    Text(strings.actionCancel, color = colors.textSecondary)
                }
            },
        )
    }

    if (showMirrorDialog) {
        var mirrorInput by remember(appSettings.updateMirrorPrefix) {
            mutableStateOf(appSettings.updateMirrorPrefix)
        }
        AlertDialog(
            onDismissRequest = { showMirrorDialog = false },
            containerColor = colors.surface,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text(strings.meUpdateMirrorDialogTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.meUpdateMirrorDialogBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                    OutlinedTextField(
                        value = mirrorInput,
                        onValueChange = { mirrorInput = it },
                        placeholder = { Text(strings.meUpdateMirrorPlaceholder, color = colors.textTertiary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mirrorInput.isNotBlank() || appSettings.updateMirrorPrefix.isNotBlank()) {
                        TextButton(
                            onClick = {
                                showMirrorDialog = false
                                onSetUpdateMirrorPrefix("")
                            },
                        ) {
                            Text(strings.meUpdateMirrorReset, color = colors.textSecondary)
                        }
                    }
                    Button(
                        onClick = {
                            showMirrorDialog = false
                            onSetUpdateMirrorPrefix(mirrorInput.trim())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(strings.editorSave, color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMirrorDialog = false }) {
                    Text(strings.actionCancel, color = colors.textSecondary)
                }
            },
        )
    }
}

@Composable
private fun <T> SegmentedSettingRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val colors = PortalTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textPrimary,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(colors.pillBg)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) colors.surface else Color.Transparent)
                        .clickable { onSelect(value) }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = if (active) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
