package io.katastack.portal.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.katastack.portal.model.PortalProfile
import io.katastack.portal.model.PortalRoute
import io.katastack.portal.model.RouteKind
import io.katastack.portal.model.RouteSelectionMode
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalMonoStyle
import io.katastack.portal.ui.theme.PortalTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouteManagerSheet(
    profile: PortalProfile,
    activeRoute: PortalRoute?,
    isProbing: Boolean,
    onProbeAll: () -> Unit,
    onSelectAuto: () -> Unit,
    onSelectManual: (String) -> Unit,
    onAddRoute: (url: String, label: String, onResult: (Result<Unit>) -> Unit) -> Unit,
    onRemoveRoute: (String) -> Unit,
    onScanQrRepair: () -> Unit,
    onCopied: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var newUrl by remember { mutableStateOf("") }
    var newLabel by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.divider,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        cursorColor = colors.accent,
    )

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
                .imePadding(),
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = strings.routesTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                TextButton(
                    onClick = onProbeAll,
                    enabled = !isProbing,
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.routesProbing, color = colors.accent)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.routesProbeAll, color = colors.accent)
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Auto mode card
                val isAuto = profile.selectionMode == RouteSelectionMode.AUTO
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isAuto) colors.accentSoft else colors.pillBg)
                        .clickable(onClick = onSelectAuto)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoMode,
                        contentDescription = null,
                        tint = if (isAuto) colors.accent else colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.routeAuto,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isAuto) colors.accent else colors.textPrimary,
                        )
                        Text(
                            text = strings.routeAutoDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                        )
                    }
                    if (isAuto) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Candidate routes list
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.bg.copy(alpha = 0.5f)),
                ) {
                    profile.routes.forEachIndexed { index, route ->
                        val isActive = activeRoute?.id == route.id
                        val isManualSelected = !isAuto && profile.pinnedRouteId == route.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectManual(route.id) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    PillTag(
                                        text = strings.routeKindLabel(route.kind.wireName),
                                        containerColor = routeKindPillBg(route.kind, colors.isDark),
                                        contentColor = routeKindPillFg(route.kind, colors.isDark),
                                    )
                                    Text(
                                        text = route.displayLabel(),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isActive) {
                                        PillTag(
                                            text = strings.routesActiveTag,
                                            containerColor = colors.onlineGreenSoft,
                                            contentColor = colors.onlineGreen,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = route.url,
                                        style = PortalMonoStyle.copy(fontSize = 11.5.sp),
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    when (route.reachable) {
                                        true -> {
                                            val lat = route.lastLatencyMs
                                            Text(
                                                text = if (lat != null) "${lat}ms" else strings.statusOnline,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.onlineGreen,
                                            )
                                        }
                                        false -> {
                                            Text(
                                                text = strings.routesUnreachable,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.offlineRed,
                                            )
                                        }
                                        null -> Unit
                                    }
                                }
                            }

                            if (isManualSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(18.dp),
                                )
                            }

                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Kata Portal URL", route.url))
                                    onCopied()
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = strings.routesCopyUrl,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }

                            if (profile.routes.size > 1) {
                                IconButton(
                                    onClick = { onRemoveRoute(route.id) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = strings.routesDeleteRoute,
                                        tint = colors.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                        if (index < profile.routes.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 12.dp),
                                thickness = 0.5.dp,
                                color = colors.divider,
                            )
                        }
                    }
                }

                // Add custom route inline card
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                Text(
                    text = strings.routesAddTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                )
                OutlinedTextField(
                    value = newUrl,
                    onValueChange = {
                        newUrl = it
                        addError = null
                    },
                    placeholder = { Text(strings.routesUrlHint, color = colors.textTertiary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newLabel,
                        onValueChange = { newLabel = it },
                        placeholder = { Text(strings.routesLabelHint, color = colors.textTertiary) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            if (newUrl.isBlank()) {
                                addError = strings.errorInvalidUrl
                                return@Button
                            }
                            onAddRoute(newUrl.trim(), newLabel.trim()) { res ->
                                res.onSuccess {
                                    newUrl = ""
                                    newLabel = ""
                                    addError = null
                                }.onFailure {
                                    addError = strings.errorInvalidUrl
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(54.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.routesAddButton, color = Color.White, fontWeight = FontWeight.Medium)
                    }
                }

                if (!addError.isNullOrBlank()) {
                    Text(
                        text = addError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.offlineRed,
                    )
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onScanQrRepair()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 10.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.meRepairQr, color = colors.accent)
                }
            }
        }
    }
}

private fun routeKindPillBg(kind: RouteKind, isDark: Boolean): Color = when (kind) {
    RouteKind.EASYTIER -> if (isDark) Color(0xFF0B2E1C) else Color(0xFFE7F8EE)
    RouteKind.ZEROTIER -> if (isDark) Color(0xFF332308) else Color(0xFFFEF3C7)
    RouteKind.TAILSCALE -> if (isDark) Color(0xFF172554) else Color(0xFFEFF6FF)
    RouteKind.LAN -> if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
    RouteKind.CUSTOM -> if (isDark) Color(0xFF27272A) else Color(0xFFF4F4F5)
}

private fun routeKindPillFg(kind: RouteKind, isDark: Boolean): Color = when (kind) {
    RouteKind.EASYTIER -> if (isDark) Color(0xFF34D399) else Color(0xFF059669)
    RouteKind.ZEROTIER -> if (isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    RouteKind.TAILSCALE -> if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    RouteKind.LAN -> if (isDark) Color(0xFF94A3B8) else Color(0xFF475569)
    RouteKind.CUSTOM -> if (isDark) Color(0xFFA1A1AA) else Color(0xFF52525B)
}
