package com.example.ui.tracker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.remote.DriveFileEntry
import com.example.data.remote.GoogleOAuthManager
import com.example.model.ChoiceLists
import com.example.model.TrashedTask
import com.example.model.VersionSnapshot
import com.example.ui.theme.JetBrainsMonoFamily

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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmRestore by remember { mutableStateOf<VersionSnapshot?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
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
                Text("Version history (last 5)", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onCreateLocalSnapshot) {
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    text = snap.timestampLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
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

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Edit Choice Lists", style = MaterialTheme.typography.titleLarge)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmEmpty by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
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
                Text("Trash (${trash.size})", style = MaterialTheme.typography.titleLarge)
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            color = MaterialTheme.colorScheme.surface
                        ) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoogleSetupAndConnectSheet(
    currentClientId: String,
    currentSheetId: String,
    isSignedIn: Boolean,
    onDismiss: () -> Unit,
    onSaveClientId: (String) -> Unit,
    onLaunchSignIn: () -> Unit,
    onApplyManualToken: (String) -> Unit,
    onSignOut: () -> Unit,
    onConnectSheetUrl: (String) -> Unit,
    onOpenDrivePicker: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var clientIdInput by remember(currentClientId) { mutableStateOf(currentClientId) }
    var sheetUrlInput by remember(currentSheetId) { mutableStateOf(currentSheetId) }
    var manualTokenInput by remember { mutableStateOf("") }
    var showTokenInput by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Google Drive & Sheets Sync Setup", style = MaterialTheme.typography.titleLarge)
            Text(
                "Connect directly to your own Google Drive & Google Sheets (no backend server). Enable Google Sheets API & Google Drive API in console.cloud.google.com, create an OAuth Client ID (Android or iOS/Custom URI), and register redirect URI:",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = GoogleOAuthManager.REDIRECT_URI,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.padding(10.dp)
                )
            }

            OutlinedTextField(
                value = clientIdInput,
                onValueChange = { clientIdInput = it },
                label = { Text("OAuth Client ID (.apps.googleusercontent.com)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("oauth_client_id_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onSaveClientId(clientIdInput) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Client ID")
                }
                if (!isSignedIn) {
                    Button(
                        onClick = {
                            if (clientIdInput.trim() != currentClientId) onSaveClientId(clientIdInput)
                            onLaunchSignIn()
                        },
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

            HorizontalDivider()

            Text("Connect Spreadsheet", style = MaterialTheme.typography.titleMedium)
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
        }
    }
}

@Composable
fun DrivePickerDialog(
    files: List<DriveFileEntry>,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelectFile: (DriveFileEntry) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
            if (isLoading) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else if (files.isEmpty()) {
                Text("No Google Sheets or .xlsx files found in Drive.")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().height(320.dp)
                ) {
                    items(files, key = { it.id }) { f ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectFile(f) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.Description, null, tint = MaterialTheme.colorScheme.primary)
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
