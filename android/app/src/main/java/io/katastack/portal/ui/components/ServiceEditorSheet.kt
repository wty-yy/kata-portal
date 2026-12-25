package io.katastack.portal.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.katastack.portal.model.DiscoveredPort
import io.katastack.portal.model.PORTAL_VALID_GROUPS
import io.katastack.portal.model.PortalService
import io.katastack.portal.model.ServiceInput
import io.katastack.portal.model.ServiceLocalPrefs
import io.katastack.portal.ui.i18n.LocalPortalStrings
import io.katastack.portal.ui.theme.PortalTheme
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServiceEditorSheet(
    editingService: PortalService?,
    prefillDiscovered: DiscoveredPort? = null,
    initialLocalPrefs: ServiceLocalPrefs = ServiceLocalPrefs(),
    onSave: (
        editingServiceId: String?,
        input: ServiceInput,
        localPrefs: ServiceLocalPrefs,
        onDone: () -> Unit,
        onError: (String) -> Unit,
    ) -> Unit,
    onDelete: ((serviceId: String, onDone: () -> Unit, onError: (String) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val strings = LocalPortalStrings.current
    val colors = PortalTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    var name by remember(editingService, prefillDiscovered) {
        mutableStateOf(
            editingService?.name
                ?: prefillDiscovered?.title?.takeIf { it.isNotBlank() }?.take(48)
                ?: prefillDiscovered?.processName?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
                ?: "",
        )
    }
    var portText by remember(editingService, prefillDiscovered) {
        mutableStateOf(
            when {
                editingService != null && !editingService.isCustomUrl -> editingService.port.toString()
                prefillDiscovered != null -> prefillDiscovered.port.toString()
                else -> ""
            },
        )
    }
    var path by remember(editingService) {
        mutableStateOf(editingService?.path?.ifBlank { "/" } ?: "/")
    }
    var group by remember(editingService) {
        mutableStateOf(editingService?.group?.takeIf { it in PORTAL_VALID_GROUPS } ?: "tools")
    }
    var description by remember(editingService, prefillDiscovered) {
        mutableStateOf(
            editingService?.description
                ?: prefillDiscovered?.let { strings.discoveredDesc(it.processName, it.port) }
                ?: "",
        )
    }
    var customUrl by remember(editingService) {
        mutableStateOf(editingService?.customUrl.orEmpty())
    }
    var selectedIcon by remember(editingService) {
        mutableStateOf(editingService?.icon?.takeIf { it in PORTAL_ICON_IDS } ?: "globe")
    }
    var pinned by remember(editingService) {
        mutableStateOf(editingService?.pinned ?: false)
    }

    var openExternal by remember(initialLocalPrefs) { mutableStateOf(initialLocalPrefs.openExternal) }
    var preferFullscreen by remember(initialLocalPrefs) { mutableStateOf(initialLocalPrefs.preferFullscreen) }
    var preferLandscape by remember(initialLocalPrefs) { mutableStateOf(initialLocalPrefs.preferLandscape) }
    var keepActiveInBackground by remember(initialLocalPrefs) { mutableStateOf(initialLocalPrefs.keepActiveInBackground) }

    var isSubmitting by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(confirmDelete) {
        if (confirmDelete) {
            delay(3000)
            confirmDelete = false
        }
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.divider,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.textSecondary,
        cursorColor = colors.accent,
    )

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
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
                    text = if (editingService == null) strings.editorAddTitle else strings.editorEditTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                )
                TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                    Text(strings.editorCancel, color = colors.textSecondary)
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        formError = null
                    },
                    label = { Text(strings.editorName) },
                    placeholder = { Text(strings.editorNamePlaceholder, color = colors.textTertiary) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { value ->
                            portText = value.filter { it.isDigit() }.take(5)
                            formError = null
                        },
                        label = { Text(strings.editorPort) },
                        placeholder = { Text(strings.editorPortPlaceholder, color = colors.textTertiary) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        modifier = Modifier.weight(0.42f),
                    )
                    OutlinedTextField(
                        value = path,
                        onValueChange = { path = it },
                        label = { Text(strings.editorPath) },
                        placeholder = { Text("/", color = colors.textTertiary) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.weight(0.58f),
                    )
                }

                // Group selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = strings.editorGroup,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PORTAL_VALID_GROUPS.forEach { g ->
                            FilterChip(
                                selected = group == g,
                                onClick = { group = g },
                                label = { Text(strings.groupTitle(g)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.accentSoft,
                                    selectedLabelColor = colors.accent,
                                    labelColor = colors.textSecondary,
                                ),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.editorDesc) },
                    placeholder = { Text(strings.editorDescPlaceholder, color = colors.textTertiary) },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = customUrl,
                    onValueChange = {
                        customUrl = it
                        formError = null
                    },
                    label = { Text(strings.editorCustomUrl) },
                    placeholder = { Text(strings.editorCustomUrlPlaceholder, color = colors.textTertiary) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                // Icon Picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.editorIcon,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PORTAL_ICON_IDS.forEach { iconId ->
                            val selected = selectedIcon == iconId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (selected) 2.dp else 0.dp,
                                        color = if (selected) colors.accent else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp),
                                    )
                                    .clickable { selectedIcon = iconId }
                                    .padding(3.dp),
                            ) {
                                ServiceIconTile(
                                    iconId = iconId,
                                    size = 38.dp,
                                    cornerRadius = 9.dp,
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)

                WeChatSwitchRow(
                    title = strings.editorPinned,
                    checked = pinned,
                    onCheckedChange = { pinned = it },
                )

                Text(
                    text = strings.sheetLocalPrefsHeader,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 4.dp),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.bg.copy(alpha = 0.55f)),
                ) {
                    WeChatSwitchRow(
                        title = strings.sheetPrefKeepActive,
                        subtitle = strings.sheetPrefKeepActiveDesc,
                        checked = keepActiveInBackground,
                        onCheckedChange = { checked ->
                            keepActiveInBackground = checked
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
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.sheetPrefOpenExternal,
                        checked = openExternal,
                        onCheckedChange = { openExternal = it },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.sheetPrefFullscreen,
                        checked = preferFullscreen,
                        onCheckedChange = { preferFullscreen = it },
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                    WeChatSwitchRow(
                        title = strings.sheetPrefLandscape,
                        checked = preferLandscape,
                        onCheckedChange = { preferLandscape = it },
                    )
                }

                if (!formError.isNullOrBlank()) {
                    Text(
                        text = formError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.offlineRed,
                    )
                }

                // Bottom action row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (editingService != null && onDelete != null) {
                        OutlinedButton(
                            onClick = {
                                if (!confirmDelete) {
                                    confirmDelete = true
                                } else {
                                    isSubmitting = true
                                    formError = null
                                    onDelete(
                                        editingService.id,
                                        {
                                            isSubmitting = false
                                            onDismiss()
                                        },
                                        { err ->
                                            isSubmitting = false
                                            formError = err
                                        },
                                    )
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = colors.offlineRed,
                            ),
                        ) {
                            Text(
                                text = if (confirmDelete) strings.editorDeleteConfirm else strings.editorDelete,
                                color = colors.offlineRed,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Button(
                        onClick = {
                            val trimmedName = name.trim()
                            val trimmedCustom = customUrl.trim()
                            val parsedPort = portText.trim().toIntOrNull()

                            when {
                                trimmedName.isEmpty() || trimmedName.length > 60 -> {
                                    formError = strings.errorNameRequired
                                    return@Button
                                }
                                trimmedCustom.isNotEmpty() -> {
                                    val lower = trimmedCustom.lowercase()
                                    if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                                        formError = strings.errorInvalidUrl
                                        return@Button
                                    }
                                }
                                parsedPort == null -> {
                                    formError = strings.errorPortOrUrlRequired
                                    return@Button
                                }
                                parsedPort !in 1..65535 -> {
                                    formError = strings.errorInvalidPort
                                    return@Button
                                }
                            }

                            val normalizedPath = path.trim().let {
                                when {
                                    it.isEmpty() -> "/"
                                    it.startsWith("/") -> it
                                    else -> "/$it"
                                }
                            }
                            val input = ServiceInput(
                                name = trimmedName,
                                description = description.trim(),
                                port = if (trimmedCustom.isNotEmpty()) null else parsedPort,
                                path = normalizedPath,
                                protocol = if (trimmedCustom.lowercase().startsWith("https://")) "https" else (editingService?.protocol ?: "http"),
                                group = group,
                                icon = selectedIcon,
                                pinned = pinned,
                                embeddable = editingService?.embeddable ?: prefillDiscovered?.embeddable ?: true,
                                customUrl = trimmedCustom.ifEmpty { null },
                            )
                            val localPrefs = ServiceLocalPrefs(
                                openExternal = openExternal,
                                preferFullscreen = preferFullscreen,
                                preferLandscape = preferLandscape,
                                keepActiveInBackground = keepActiveInBackground,
                            )
                            isSubmitting = true
                            formError = null
                            onSave(
                                editingService?.id,
                                input,
                                localPrefs,
                                {
                                    isSubmitting = false
                                    onDismiss()
                                },
                                { err ->
                                    isSubmitting = false
                                    formError = err
                                },
                            )
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(strings.editorSave, color = Color.White)
                    }
                }
            }
        }
    }
}
