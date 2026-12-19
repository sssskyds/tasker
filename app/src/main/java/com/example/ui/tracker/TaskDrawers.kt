package com.example.ui.tracker

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.DriveFileEntry
import com.example.data.remote.GoogleOAuthManager
import com.example.model.AppColorMode
import com.example.model.AppReleaseNotes
import com.example.model.CalendarRangeMode
import com.example.model.ChoiceLists
import com.example.model.DefaultOpeningView
import com.example.model.GlassThemeId
import com.example.model.OAuthFlowMode
import com.example.model.SurfaceStyle
import com.example.model.TrashedTask
import com.example.model.UiDensity
import com.example.model.VersionSnapshot
import com.example.model.WorkspaceDrafts
import com.example.model.WorkspaceSettings
import com.example.ui.theme.GlassPebbleCapsule
import com.example.ui.theme.GlassPebbleChip
import com.example.ui.theme.GlassPebbleSegmentedControl
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.GlassThemeCatalog
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionsBottomSheet(
    versions: List<VersionSnapshot>,
    isLoading: Boolean,
    isDriveConnected: Boolean,
    onDismiss: () -> Unit,
    onCreateLocalSnapshot: () -> Unit,
    onRestore: (VersionSnapshot) -> Unit,
    onDelete: (VersionSnapshot) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmRestore by remember { mutableStateOf<VersionSnapshot?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceStrongBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Version history (last 5)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = onCreateLocalSnapshot, shape = RoundedCornerShape(16.dp)) {
                    Text("+ Local snapshot")
                }
            }
            Text(
                text = if (isDriveConnected) {
                    "Backup tabs are snapshotted in your Google Sheet on save (max 5 kept). Local snapshots are also stored on-device."
                } else {
                    "Showing on-device snapshots (max 5 kept). Sign in and connect a sheet to sync Drive Backup tabs."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            } else if (versions.isEmpty()) {
                Text(
                    "No snapshots yet — one is created automatically when you save.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(320.dp)
                ) {
                    items(versions, key = { it.id }) { snap ->
                        GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    text = snap.timestampLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.accent
                                )
                                Text(
                                    text = if (snap.isLocal) "On-device snapshot (${snap.taskCount} tasks)" else "Drive Backup tab",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { confirmRestore = snap }) {
                                        Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Restore")
                                    }
                                    OutlinedButton(
                                        onClick = { onDelete(snap) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Delete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRestore?.let { snap ->
        AlertDialog(
            onDismissRequest = { confirmRestore = null },
            containerColor = tokens.surfaceStrongBg,
            title = { Text("Restore version?") },
            text = { Text("Restore \"${snap.title}\"? Your current Task Log will be snapshotted first, then replaced by this version.") },
            confirmButton = {
                Button(onClick = {
                    onRestore(snap)
                    confirmRestore = null
                    onDismiss()
                }) { Text("Restore") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmRestore = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceListsBottomSheet(
    choiceLists: ChoiceLists,
    isDriveConnected: Boolean,
    onDismiss: () -> Unit,
    onApplyLocal: (ChoiceLists) -> Unit,
    onSaveDrive: (ChoiceLists) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var statusesText by remember(choiceLists) { mutableStateOf(choiceLists.statuses.joinToString("\n")) }
    var customersText by remember(choiceLists) { mutableStateOf(choiceLists.customers.joinToString("\n")) }
    var icsText by remember(choiceLists) { mutableStateOf(choiceLists.ics.joinToString("\n")) }
    var prioritiesText by remember(choiceLists) { mutableStateOf(choiceLists.priorities.joinToString("\n")) }

    fun parseLines(raw: String): List<String> =
        raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun buildLists(): ChoiceLists = ChoiceLists(
        statuses = parseLines(statusesText).ifEmpty { ChoiceLists.DEFAULT_STATUSES },
        customers = parseLines(customersText),
        ics = parseLines(icsText),
        priorities = parseLines(prioritiesText).ifEmpty { ChoiceLists.DEFAULT_PRIORITIES }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceStrongBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Edit Choice Lists", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "One option per line. Save lists to Drive writes them to the sheet's Lists tab (A=Status, B=Customer, C=IC / Device, D=Priority).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = statusesText,
                onValueChange = { statusesText = it },
                label = { Text("Status options") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = customersText,
                onValueChange = { customersText = it },
                label = { Text("Customer options") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = icsText,
                onValueChange = { icsText = it },
                label = { Text("IC / Device options") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = prioritiesText,
                onValueChange = { prioritiesText = it },
                label = { Text("Priority options") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onApplyLocal(buildLists())
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Apply Locally")
                }
                Button(
                    onClick = {
                        onSaveDrive(buildLists())
                        onDismiss()
                    },
                    enabled = isDriveConnected,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save to Drive")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashBottomSheet(
    trash: List<TrashedTask>,
    onDismiss: () -> Unit,
    onRestore: (TrashedTask) -> Unit,
    onDeletePermanent: (TrashedTask) -> Unit,
    onEmptyTrash: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmEmpty by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceStrongBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Trash (${trash.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (trash.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { confirmEmpty = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Empty trash")
                    }
                }
            }
            Text(
                "Deleted tasks land here first. Restore them anytime or empty trash to delete permanently.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (trash.isEmpty()) {
                Text(
                    "Trash is empty.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(320.dp)
                ) {
                    items(trash, key = { it.id }) { item ->
                        GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    text = item.task.description.ifBlank { "(no description)" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 2
                                )
                                Text(
                                    text = listOfNotNull(
                                        item.task.customer.takeIf { it.isNotBlank() },
                                        item.task.status.takeIf { it.isNotBlank() },
                                        "deleted ${item.deletedAtIso.take(16).replace('T', ' ')}"
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onRestore(item) }) {
                                        Text("Restore")
                                    }
                                    OutlinedButton(
                                        onClick = { onDeletePermanent(item) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Text("Delete permanently")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmEmpty) {
        AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            containerColor = tokens.surfaceStrongBg,
            title = { Text("Empty trash permanently?") },
            text = { Text("Permanently delete all ${trash.size} trashed task(s)? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        onEmptyTrash()
                        confirmEmpty = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Empty") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmEmpty = false }) { Text("Cancel") }
            }
        )
    }
}

private enum class SettingsSheetTab(val label: String) {
    WORKSPACE("Workspace"),
    APPEARANCE("Themes"),
    DRIVE("Drive Sync")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkspaceSettingsBottomSheet(
    workspaceSettings: WorkspaceSettings,
    drafts: WorkspaceDrafts,
    currentClientId: String,
    currentClientSecret: String,
    currentFlowMode: OAuthFlowMode,
    currentSheetId: String,
    userEmail: String,
    isSignedIn: Boolean,
    isSigningIn: Boolean,
    onDismiss: () -> Unit,
    onUpdateWorkspaceSettings: ((WorkspaceSettings) -> WorkspaceSettings) -> Unit,
    onClearAllDrafts: () -> Unit,
    onSaveOAuthConfig: (clientId: String, clientSecret: String, mode: OAuthFlowMode) -> Unit,
    onLaunchSignIn: (clientId: String, clientSecret: String, mode: OAuthFlowMode) -> Unit,
    onCancelSignIn: () -> Unit,
    onApplyManualToken: (String) -> Unit,
    onSignOut: () -> Unit,
    onConnectSheetUrl: (String) -> Unit,
    onOpenDrivePicker: () -> Unit,
    onCreateNewSheet: (String) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalGlassTokens.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var activeTab by remember {
        mutableStateOf(
            if (!isSignedIn || currentSheetId.isBlank()) SettingsSheetTab.DRIVE else SettingsSheetTab.APPEARANCE
        )
    }
    var clientIdInput by remember(currentClientId) { mutableStateOf(currentClientId) }
    var clientSecretInput by remember(currentClientSecret) { mutableStateOf(currentClientSecret) }
    var flowMode by remember(currentFlowMode) { mutableStateOf(currentFlowMode) }
    var sheetUrlInput by remember(currentSheetId) { mutableStateOf(currentSheetId) }
    var manualTokenInput by remember { mutableStateOf("") }
    var showTokenInput by remember { mutableStateOf(false) }
    var showCreateSheetDialog by remember { mutableStateOf(false) }
    var aboutExpanded by remember { mutableStateOf(true) }
    var previousExpanded by remember { mutableStateOf(false) }

    val sha1 = remember(context) { GoogleOAuthManager.getAppSigningSha1(context) }

    fun copyValue(label: String, value: String) {
        clipboard.setText(AnnotatedString(value))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceStrongBg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 32.dp)
                .testTag("workspace_settings_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Themes, startup defaults, drafts & Google Drive",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = tokens.accentSoft,
                    border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = "v${AppReleaseNotes.CURRENT_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tokens.accentSoftText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Pixel Glassy Pebble Section Switcher
            GlassPebbleCapsule(
                overrideColor = tokens.controlBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SettingsSheetTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        val itemShape = RoundedCornerShape(999.dp)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(itemShape)
                                .background(
                                    color = if (selected) tokens.accent else Color.Transparent,
                                    shape = itemShape
                                )
                                .clickable { activeTab = tab }
                                .testTag("settings_tab_${tab.name.lowercase()}")
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) tokens.accentOnPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            )
                        }
                    }
                }
            }

            when (activeTab) {
                SettingsSheetTab.APPEARANCE -> {
                    // Color Mode (Light | Dark | System)
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Palette, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                Text("Color Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            GlassPebbleSegmentedControl(
                                items = AppColorMode.entries,
                                selectedItem = workspaceSettings.colorMode,
                                labelOf = { it.label },
                                onSelect = { mode -> onUpdateWorkspaceSettings { it.copy(colorMode = mode) } }
                            )
                        }
                    }

                    // 5 Google Glassy Themes
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Google Glassy Themes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Translucent Pixel pebble surfaces with specular rims and WCAG AA contrast.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                GlassThemeId.entries.forEach { themeId ->
                                    val selected = workspaceSettings.themeId == themeId
                                    val swatches = GlassThemeCatalog.swatchesFor(themeId, tokens.isDark)
                                    val cardShape = RoundedCornerShape(20.dp)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(cardShape)
                                            .background(
                                                brush = tokens.pebbleFillBrush(
                                                    strong = false,
                                                    overrideColor = if (selected) tokens.accentSoft else tokens.controlBg
                                                ),
                                                shape = cardShape
                                            )
                                            .border(
                                                border = if (selected) BorderStroke(1.5.dp, tokens.accent) else tokens.specularBorder(),
                                                shape = cardShape
                                            )
                                            .clickable {
                                                onUpdateWorkspaceSettings { it.copy(themeId = themeId) }
                                            }
                                            .testTag("theme_card_${themeId.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            // 3-dot swatch preview
                                            Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
                                                SwatchDot(swatches.canvas, border = tokens.borderColor)
                                                SwatchDot(swatches.card, border = tokens.borderColor)
                                                SwatchDot(swatches.accent, border = Color.White.copy(alpha = 0.7f))
                                            }
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = themeId.displayName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (selected) tokens.accentSoftText else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = themeId.tagline,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (selected) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(24.dp)
                                                        .clip(CircleShape)
                                                        .background(tokens.accent)
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.Check,
                                                        contentDescription = "Selected theme",
                                                        tint = tokens.accentOnPrimary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Surface Style & Density
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Surface Style", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                GlassPebbleSegmentedControl(
                                    items = SurfaceStyle.entries,
                                    selectedItem = workspaceSettings.surfaceStyle,
                                    labelOf = { it.label },
                                    onSelect = { style -> onUpdateWorkspaceSettings { it.copy(surfaceStyle = style) } }
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("UI Density", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                GlassPebbleSegmentedControl(
                                    items = UiDensity.entries,
                                    selectedItem = workspaceSettings.density,
                                    labelOf = { it.label },
                                    onSelect = { density -> onUpdateWorkspaceSettings { it.copy(density = density) } }
                                )
                            }
                        }
                    }
                }

                SettingsSheetTab.WORKSPACE -> {
                    // Startup Defaults
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Outlined.Tune, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                                Text("Startup Defaults", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Default Opening View", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    DefaultOpeningView.entries.forEach { view ->
                                        GlassPebbleChip(
                                            label = view.label,
                                            selected = workspaceSettings.defaultOpeningView == view,
                                            onClick = { onUpdateWorkspaceSettings { it.copy(defaultOpeningView = view) } }
                                        )
                                    }
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Default Calendar Range", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                GlassPebbleSegmentedControl(
                                    items = CalendarRangeMode.entries,
                                    selectedItem = workspaceSettings.defaultCalendarMode,
                                    labelOf = { it.label },
                                    onSelect = { mode -> onUpdateWorkspaceSettings { it.copy(defaultCalendarMode = mode) } }
                                )
                            }
                        }
                    }

                    // Auto-Saved Drafts
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.AutoAwesome, null, tint = tokens.accent, modifier = Modifier.size(17.dp))
                                        Text("Auto-save Drafts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        "Remember unfinished New Task, Create Plan, and Quick-Add entries across dismissals, tab switches, and app restarts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = workspaceSettings.autoSaveDrafts,
                                    onCheckedChange = { enabled ->
                                        onUpdateWorkspaceSettings { it.copy(autoSaveDrafts = enabled) }
                                    }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (drafts.activeDraftCount > 0) tokens.accentSoft else tokens.controlBg
                                ) {
                                    Text(
                                        text = if (drafts.activeDraftCount > 0) {
                                            "${drafts.activeDraftCount} active draft(s) stored"
                                        } else {
                                            "No pending drafts"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (drafts.activeDraftCount > 0) tokens.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                if (drafts.activeDraftCount > 0) {
                                    TextButton(
                                        onClick = onClearAllDrafts,
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear drafts")
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsSheetTab.DRIVE -> {
                    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Google Drive & Sheets Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                            if (isSignedIn) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = tokens.accentSoft,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = tokens.accentSoftText,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (userEmail.isNotBlank()) "Signed in as $userEmail" else "Signed in to Google",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.accentSoftText
                                        )
                                    }
                                }
                            }

                            Text("Sign-In Method", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GlassPebbleChip(
                                    label = "Android (Native)",
                                    selected = flowMode == OAuthFlowMode.NATIVE_PLAY_SERVICES,
                                    onClick = { flowMode = OAuthFlowMode.NATIVE_PLAY_SERVICES }
                                )
                                GlassPebbleChip(
                                    label = "Desktop",
                                    selected = flowMode == OAuthFlowMode.LOOPBACK_LOCALHOST,
                                    onClick = { flowMode = OAuthFlowMode.LOOPBACK_LOCALHOST }
                                )
                                GlassPebbleChip(
                                    label = "Browser URI",
                                    selected = flowMode == OAuthFlowMode.ANDROID_CUSTOM_URI,
                                    onClick = { flowMode = OAuthFlowMode.ANDROID_CUSTOM_URI }
                                )
                            }

                            when (flowMode) {
                                OAuthFlowMode.NATIVE_PLAY_SERVICES -> {
                                    Text(
                                        "Recommended: signs in natively via Google Play Services (no browser redirect, no Client ID paste or Client Secret needed). In Google Cloud Console → Credentials → Create OAuth client ID (Android), enter this Package Name + SHA-1 fingerprint, enable Google Sheets API & Google Drive API, and add your Google account under OAuth Consent Screen → Test Users:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    CopyableConfigRow(
                                        label = "Package Name",
                                        value = GoogleOAuthManager.APP_PACKAGE_SCHEME,
                                        onCopy = { copyValue("Package Name", GoogleOAuthManager.APP_PACKAGE_SCHEME) }
                                    )
                                    CopyableConfigRow(
                                        label = "SHA-1 Fingerprint",
                                        value = sha1,
                                        onCopy = { copyValue("SHA-1", sha1) }
                                    )
                                }
                                OAuthFlowMode.LOOPBACK_LOCALHOST -> {
                                    Text(
                                        "Use a Google Cloud Desktop OAuth Client ID + Client Secret. The app opens a temporary http://127.0.0.1 loopback listener during browser sign-in (works even without Google Play Services or SHA-1).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                OAuthFlowMode.ANDROID_CUSTOM_URI -> {
                                    Text(
                                        "Browser Custom URI mode requires enabling \"Custom URI scheme\" under Google Cloud Console → your Android OAuth Client → Advanced Settings (otherwise Google blocks sign-in with Error 401: invalid_client). Prefer Android (Native) above unless you specifically need browser redirects.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    CopyableConfigRow(
                                        label = "Package Name",
                                        value = GoogleOAuthManager.APP_PACKAGE_SCHEME,
                                        onCopy = { copyValue("Package Name", GoogleOAuthManager.APP_PACKAGE_SCHEME) }
                                    )
                                    CopyableConfigRow(
                                        label = "SHA-1 Fingerprint",
                                        value = sha1,
                                        onCopy = { copyValue("SHA-1", sha1) }
                                    )
                                    CopyableConfigRow(
                                        label = "Redirect URI (Custom URI Scheme)",
                                        value = GoogleOAuthManager.REDIRECT_URI,
                                        onCopy = { copyValue("Redirect URI", GoogleOAuthManager.REDIRECT_URI) }
                                    )
                                }
                            }

                            if (flowMode != OAuthFlowMode.NATIVE_PLAY_SERVICES) {
                                OutlinedTextField(
                                    value = clientIdInput,
                                    onValueChange = { clientIdInput = it },
                                    label = { Text("OAuth Client ID (.apps.googleusercontent.com)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("oauth_client_id_input")
                                )
                            }

                            if (flowMode == OAuthFlowMode.LOOPBACK_LOCALHOST) {
                                OutlinedTextField(
                                    value = clientSecretInput,
                                    onValueChange = { clientSecretInput = it },
                                    label = { Text("Client Secret (required for Google Desktop clients)") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("oauth_client_secret_input")
                                )
                            }

                            if (isSigningIn) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = if (flowMode == OAuthFlowMode.NATIVE_PLAY_SERVICES) {
                                            "Waiting for Google Play Services sign-in…"
                                        } else {
                                            "Waiting for Google sign-in in browser…"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onCancelSignIn) { Text("Cancel") }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onSaveOAuthConfig(clientIdInput, clientSecretInput, flowMode) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Save Config")
                                }
                                if (!isSignedIn) {
                                    Button(
                                        onClick = { onLaunchSignIn(clientIdInput, clientSecretInput, flowMode) },
                                        enabled = !isSigningIn,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Sign in with Google")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = onSignOut,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Sign out")
                                    }
                                }
                            }

                            TextButton(onClick = { showTokenInput = !showTokenInput }) {
                                Text(if (showTokenInput) "Hide manual access token option" else "Or paste an OAuth access token manually")
                            }
                            if (showTokenInput) {
                                OutlinedTextField(
                                    value = manualTokenInput,
                                    onValueChange = { manualTokenInput = it },
                                    label = { Text("Bearer access token (kept in memory only)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(onClick = { onApplyManualToken(manualTokenInput) }) {
                                    Text("Use Access Token")
                                }
                            }

                            HorizontalDivider(color = tokens.borderColor.copy(alpha = 0.6f))

                            Text("Connect or Create Spreadsheet", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            OutlinedTextField(
                                value = sheetUrlInput,
                                onValueChange = { sheetUrlInput = it },
                                label = { Text("Google Sheets link or Spreadsheet ID") },
                                placeholder = { Text("https://docs.google.com/spreadsheets/d/…") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onConnectSheetUrl(sheetUrlInput) },
                                    enabled = isSignedIn,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Connect Link")
                                }
                                OutlinedButton(
                                    onClick = onOpenDrivePicker,
                                    enabled = isSignedIn,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Browse Drive")
                                }
                            }
                            OutlinedButton(
                                onClick = { showCreateSheetDialog = true },
                                enabled = isSignedIn,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Create New Tracker Sheet in Drive")
                            }
                        }
                    }
                }
            }

            // Version Info -> About this update card (always accessible at the bottom of Settings)
            GlassSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("version_info_card")
            ) {
                val latest = AppReleaseNotes.latest
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { aboutExpanded = !aboutExpanded }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Info, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Version Info · About this update",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "v${latest.version} · Released ${latest.date}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = if (aboutExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (aboutExpanded) "Collapse release notes" else "Expand release notes",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    AnimatedVisibility(visible = aboutExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = tokens.borderColor.copy(alpha = 0.55f))
                            Text(
                                text = latest.headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accent
                            )
                            Text(
                                text = latest.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                latest.highlights.forEach { bullet ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(tokens.accent)
                                        )
                                        Text(
                                            text = bullet,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            if (AppReleaseNotes.previous.isNotEmpty()) {
                                TextButton(
                                    onClick = { previousExpanded = !previousExpanded },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        if (previousExpanded) "Hide previous updates" else "Previous updates (${AppReleaseNotes.previous.size})",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        if (previousExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                AnimatedVisibility(visible = previousExpanded) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AppReleaseNotes.previous.forEach { entry ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = tokens.controlBg,
                                                border = BorderStroke(0.75.dp, tokens.borderColor),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "v${entry.version} — ${entry.headline}",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 2,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                        Text(
                                                            text = entry.date,
                                                            fontFamily = JetBrainsMonoFamily,
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Text(
                                                        text = entry.summary,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSheetDialog) {
        CreateSheetNameDialog(
            onDismiss = { showCreateSheetDialog = false },
            onCreate = { title ->
                showCreateSheetDialog = false
                onCreateNewSheet(title)
            }
        )
    }
}

@Composable
private fun SwatchDot(color: Color, border: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.5.dp, border, CircleShape)
    )
}

@Composable
private fun CopyableConfigRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tokens.controlBg,
        border = BorderStroke(0.75.dp, tokens.borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                )
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun CreateSheetNameDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var title by remember { mutableStateOf("Daily Task Tracker") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceStrongBg,
        title = { Text("Create New Tracker Sheet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Creates a ready-to-use Google Sheet in your Drive with Task Log, Lists, and Notes tabs.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Spreadsheet title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onCreate(title) }) { Text("Create & Connect") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun DrivePickerDialog(
    files: List<DriveFileEntry>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFile: (DriveFileEntry) -> Unit,
    onCreateNewSheet: (String) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var showCreateDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceStrongBg,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Choose Sheet from Drive")
                TextButton(onClick = onRefresh) { Text("Refresh") }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Create New Tracker Sheet")
                }

                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (files.isEmpty()) {
                    Text(
                        "No Google Sheets or .xlsx files found in Drive. Tap \"Create New Tracker Sheet\" above to create one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().height(300.dp)
                    ) {
                        items(files, key = { it.id }) { f ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = tokens.controlBg,
                                border = BorderStroke(1.dp, tokens.borderColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectFile(f) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Outlined.Description, null, tint = tokens.accent)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(f.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        val isXlsx = f.mimeType.contains("spreadsheetml")
                                        Text(
                                            text = if (isXlsx) "Excel (.xlsx) — will convert on connect" else "Google Sheets",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )

    if (showCreateDialog) {
        CreateSheetNameDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { title ->
                showCreateDialog = false
                onCreateNewSheet(title)
            }
        )
    }
}
