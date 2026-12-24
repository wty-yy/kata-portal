package io.katastack.portal.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.katastack.portal.BuildConfig
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalMonoStyle
import io.katastack.portal.ui.theme.PortalTabularNumStyle
import io.katastack.portal.ui.theme.PortalTheme
import io.katastack.portal.update.AppUpdateManager
import io.katastack.portal.update.ReleaseUpdateInfo
import io.katastack.portal.update.UpdateDownloadState
import java.io.File
import java.util.Locale

@Composable
fun UpdateDialog(
    updateInfo: ReleaseUpdateInfo,
    downloadState: UpdateDownloadState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onSkipVersion: () -> Unit,
    onDismiss: () -> Unit,
    onInstallApk: (File) -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenReleaseInBrowser: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var canInstallPackages by remember {
        mutableStateOf(AppUpdateManager.canRequestPackageInstalls(context))
    }
    var autoLaunchedForFile by remember { mutableStateOf<String?>(null) }

    // Refresh install-unknown-apps permission whenever returning from Android system settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canInstallPackages = AppUpdateManager.canRequestPackageInstalls(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Automatically launch system installer once download & verification completes if permitted
    LaunchedEffect(downloadState, canInstallPackages) {
        if (downloadState is UpdateDownloadState.ReadyToInstall) {
            val filePath = downloadState.apkFile.absolutePath
            if (canInstallPackages && autoLaunchedForFile != filePath && downloadState.apkFile.exists()) {
                autoLaunchedForFile = filePath
                onInstallApk(downloadState.apkFile)
            }
        } else if (downloadState is UpdateDownloadState.Idle || downloadState is UpdateDownloadState.Downloading) {
            autoLaunchedForFile = null
        }
    }

    val isBusy = downloadState is UpdateDownloadState.Downloading || downloadState is UpdateDownloadState.Verifying
    val cleanCurrent = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")
    val cleanNew = updateInfo.versionName.removePrefix("v").removePrefix("V")
    val publishedDate = updateInfo.publishedAt.take(10).takeIf { it.length == 10 }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
        ),
        containerColor = colors.surface,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.updateDialogTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PillTag(
                            text = "v$cleanCurrent → v$cleanNew",
                            containerColor = colors.onlineGreenSoft,
                            contentColor = colors.onlineGreen,
                            monospace = true,
                        )
                        if (updateInfo.apkSizeBytes > 0L) {
                            Text(
                                text = formatMegabytes(updateInfo.apkSizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (publishedDate != null) {
                    Text(
                        text = publishedDate,
                        style = PortalMonoStyle.copy(fontSize = 11.sp),
                        color = colors.textTertiary,
                    )
                }

                // Release notes box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.pillBg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = strings.updateReleaseNotesLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 36.dp, max = 168.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = updateInfo.releaseNotes.ifBlank { strings.updateNoNotes },
                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                            color = colors.textPrimary,
                        )
                    }
                }

                // Dynamic state area
                when (downloadState) {
                    is UpdateDownloadState.Idle -> Unit

                    is UpdateDownloadState.Downloading -> {
                        val targetProgress = downloadState.progress
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = strings.updateDownloading,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textPrimary,
                                )
                                if (targetProgress != null) {
                                    Text(
                                        text = "${(targetProgress * 100f).toInt().coerceIn(0, 100)}%",
                                        style = PortalTabularNumStyle.copy(fontSize = 12.sp),
                                        color = colors.accent,
                                    )
                                }
                            }
                            if (targetProgress != null) {
                                val animatedProgress by animateFloatAsState(
                                    targetValue = targetProgress.coerceIn(0f, 1f),
                                    animationSpec = tween(140),
                                    label = "apkDownloadProgress",
                                )
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = colors.onlineGreen,
                                    trackColor = colors.divider,
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = colors.onlineGreen,
                                    trackColor = colors.divider,
                                )
                            }
                            val sizeSummary = if (downloadState.totalBytes > 0L) {
                                "${formatMegabytes(downloadState.bytesRead)} / ${formatMegabytes(downloadState.totalBytes)}"
                            } else {
                                formatMegabytes(downloadState.bytesRead)
                            }
                            Text(
                                text = sizeSummary,
                                style = PortalMonoStyle.copy(fontSize = 11.sp),
                                color = colors.textSecondary,
                            )
                        }
                    }

                    is UpdateDownloadState.Verifying -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = strings.updateVerifying,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = colors.accent,
                                trackColor = colors.divider,
                            )
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.onlineGreen,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = strings.updateReadyTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.onlineGreen,
                                )
                                if (downloadState.sha256Verified) {
                                    PillTag(
                                        text = strings.updateShaVerified,
                                        containerColor = colors.onlineGreenSoft,
                                        contentColor = colors.onlineGreen,
                                    )
                                }
                            }

                            if (!canInstallPackages) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(colors.warningAmberSoft)
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Security,
                                        contentDescription = null,
                                        tint = colors.warningAmber,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = strings.updatePermissionPrompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.warningAmber,
                                    )
                                }
                            }
                        }
                    }

                    is UpdateDownloadState.Failed -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.offlineRedSoft)
                                .padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = colors.offlineRed,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = downloadState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.offlineRed,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                when (downloadState) {
                    is UpdateDownloadState.Idle -> {
                        Button(
                            onClick = onStartDownload,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.onlineGreen),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(strings.updateNow, color = Color.White, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TextButton(onClick = onSkipVersion) {
                                Text(strings.updateSkipVersion, color = colors.textTertiary)
                            }
                            TextButton(onClick = onDismiss) {
                                Text(strings.updateLater, color = colors.textSecondary)
                            }
                        }
                    }

                    is UpdateDownloadState.Downloading,
                    is UpdateDownloadState.Verifying,
                    -> {
                        OutlinedButton(
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(strings.actionCancel, color = colors.textSecondary)
                        }
                    }

                    is UpdateDownloadState.ReadyToInstall -> {
                        if (!canInstallPackages) {
                            Button(
                                onClick = onOpenPermissionSettings,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(strings.updateOpenSettings, color = Color.White)
                            }
                        }
                        Button(
                            onClick = {
                                if (!downloadState.apkFile.exists()) {
                                    onStartDownload()
                                    return@Button
                                }
                                val permitted = AppUpdateManager.canRequestPackageInstalls(context)
                                canInstallPackages = permitted
                                if (permitted) {
                                    onInstallApk(downloadState.apkFile)
                                } else {
                                    onOpenPermissionSettings()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (canInstallPackages) colors.onlineGreen else colors.pillBg,
                            ),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = strings.updateInstallNow,
                                color = if (canInstallPackages) Color.White else colors.textPrimary,
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(strings.updateLater, color = colors.textSecondary)
                        }
                    }

                    is UpdateDownloadState.Failed -> {
                        Button(
                            onClick = onStartDownload,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(strings.updateRetry, color = Color.White)
                        }
                        if (updateInfo.htmlUrl.isNotBlank()) {
                            OutlinedButton(
                                onClick = onOpenReleaseInBrowser,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.updateOpenInBrowser, color = colors.textPrimary)
                            }
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(strings.updateLater, color = colors.textSecondary)
                        }
                    }
                }
            }
        },
    )
}

private fun formatMegabytes(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return if (mb >= 0.1) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = bytes.toDouble() / 1024.0
        String.format(Locale.US, "%.0f KB", kb)
    }
}
