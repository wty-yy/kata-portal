package io.katastack.portal.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.katastack.portal.model.DiscoveredPort
import io.katastack.portal.model.PortalBootstrapPayload
import io.katastack.portal.ui.components.PillTag
import io.katastack.portal.ui.components.WeChatSectionHeader
import io.katastack.portal.ui.components.WeChatSettingsGroup
import io.katastack.portal.ui.components.WeChatSettingsRow
import io.katastack.portal.ui.components.WeChatTopBar
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalMonoStyle
import io.katastack.portal.ui.theme.PortalTabularNumStyle
import io.katastack.portal.ui.theme.PortalTheme
import java.util.Locale

@Composable
fun DiscoverScreen(
    bootstrap: PortalBootstrapPayload?,
    isDiscovering: Boolean,
    discoverAttempted: Boolean,
    discoveredPorts: List<DiscoveredPort>,
    discoverError: String?,
    onScanPorts: () -> Unit,
    onAddDiscoveredPort: (DiscoveredPort) -> Unit,
    onAddManualService: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors

    val stats = bootstrap?.system
    val services = bootstrap?.services.orEmpty()
    val onlineCount = services.count { it.status.online }
    val configuredPorts = services.filterNot { it.isCustomUrl }.map { it.port }.toSet()

    val memRatio by animateFloatAsState(
        targetValue = ((stats?.memPercent ?: 0) / 100f).coerceIn(0f, 1f),
        animationSpec = tween(420),
        label = "memBar",
    )

    val scanRotation = if (isDiscovering) {
        val infinite = rememberInfiniteTransition(label = "scanSpin")
        val deg by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "scanDeg",
        )
        deg
    } else {
        0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        WeChatTopBar(title = strings.discoverTitle)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            // Host Telemetry section
            item(key = "telemetry_section") {
                WeChatSectionHeader(title = strings.telemetryTitle)
                WeChatSettingsGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stats?.hostname?.ifBlank { "—" } ?: "—",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (stats != null && stats.cpus > 0) {
                                PillTag(
                                    text = "${stats.cpus} vCPU",
                                    containerColor = colors.pillBg,
                                    contentColor = colors.textSecondary,
                                    monospace = true,
                                )
                            }
                        }

                        // Compact 3-column metrics strip
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            TelemetryMetricTile(
                                label = strings.telemetryOnline,
                                value = if (services.isNotEmpty()) "$onlineCount/${services.size}" else "—",
                                valueColor = if (onlineCount > 0) colors.onlineGreen else colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TelemetryMetricTile(
                                label = strings.telemetryLoad,
                                value = stats?.let { String.format(Locale.US, "%.2f", it.load1) } ?: "—",
                                valueColor = colors.textPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            TelemetryMetricTile(
                                label = strings.telemetryMemory,
                                value = stats?.let { "${it.memPercent}%" } ?: "—",
                                valueColor = when {
                                    (stats?.memPercent ?: 0) >= 85 -> colors.offlineRed
                                    (stats?.memPercent ?: 0) >= 70 -> colors.warningAmber
                                    else -> colors.textPrimary
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }

                        // Memory bar
                        if (stats != null && stats.memTotalGB > 0.0) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = strings.telemetryMemory,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textSecondary,
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.1f / %.1f GB",
                                            stats.memUsedGB,
                                            stats.memTotalGB,
                                        ),
                                        style = PortalMonoStyle.copy(fontSize = 11.sp),
                                        color = colors.textSecondary,
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { memRatio },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = when {
                                        stats.memPercent >= 85 -> colors.offlineRed
                                        stats.memPercent >= 70 -> colors.warningAmber
                                        else -> colors.accent
                                    },
                                    trackColor = colors.pillBg,
                                )
                            }
                        }
                    }
                }
            }

            // Scan Listening Ports section
            item(key = "scan_header") {
                WeChatSectionHeader(title = strings.discoverScanTitle)
                WeChatSettingsGroup {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isDiscovering, onClick = onScanPorts)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = colors.accent,
                                modifier = Modifier
                                    .size(22.dp)
                                    .rotate(scanRotation),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.discoverScanTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = strings.discoverScanSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = onScanPorts,
                            enabled = !isDiscovering,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (isDiscovering) strings.discoverScanning else strings.discoverScanButton,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                            )
                        }
                    }

                    AnimatedVisibility(visible = !discoverError.isNullOrBlank()) {
                        Column {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            Text(
                                text = discoverError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.offlineRed,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = discoverAttempted && !isDiscovering && discoverError == null && discoveredPorts.isEmpty(),
                    ) {
                        Column {
                            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                            Text(
                                text = strings.discoverEmpty,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }

            if (discoveredPorts.isNotEmpty()) {
                item(key = "disc_top_div") {
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                }
                itemsIndexed(
                    items = discoveredPorts,
                    key = { _, p -> "port_${p.port}" },
                ) { idx, discovered ->
                    val alreadyAdded = discovered.port in configuredPorts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surface)
                            .clickable(enabled = !alreadyAdded) { onAddDiscoveredPort(discovered) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PillTag(
                            text = ":${discovered.port}",
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent,
                            monospace = true,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = discovered.title?.takeIf { it.isNotBlank() }
                                    ?: discovered.processName.ifBlank { "HTTP Service" },
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val meta = buildList {
                                if (discovered.processName.isNotBlank()) add(discovered.processName)
                                discovered.statusCode?.let { add("HTTP $it") }
                                discovered.latencyMs?.let { add("${it}ms") }
                            }.joinToString(" · ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        if (alreadyAdded) {
                            PillTag(
                                text = strings.discoverAlreadyAdded,
                                containerColor = colors.pillBg,
                                contentColor = colors.textTertiary,
                            )
                        } else {
                            Button(
                                onClick = { onAddDiscoveredPort(discovered) },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.onlineGreen),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = strings.discoverAddAction,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                    if (idx < discoveredPorts.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier
                                .background(colors.surface)
                                .padding(start = 16.dp),
                            thickness = 0.5.dp,
                            color = colors.divider,
                        )
                    } else {
                        HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    }
                }
            }

            // Manual Add Service card
            item(key = "manual_add") {
                Spacer(modifier = Modifier.height(14.dp))
                WeChatSettingsGroup {
                    WeChatSettingsRow(
                        title = strings.discoverAddManual,
                        subtitle = strings.discoverAddManualSub,
                        leadingIcon = Icons.Rounded.Add,
                        leadingTint = colors.onlineGreen,
                        onClick = onAddManualService,
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = PortalTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.pillBg)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
        )
        Text(
            text = value,
            style = PortalTabularNumStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
        )
    }
}
