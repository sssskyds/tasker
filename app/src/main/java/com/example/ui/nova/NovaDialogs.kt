package com.example.ui.nova

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.NovaDocumentStats
import com.example.model.NovaFont
import com.example.model.NovaSettings
import com.example.model.NovaTheme

data class NovaCommandItem(
    val id: String,
    val title: String,
    val category: String,
    val onRun: () -> Unit
)

@Composable
fun NovaCommandPaletteDialog(
    commands: List<NovaCommandItem>,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, commands) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) commands
        else commands.filter {
            it.title.lowercase().contains(q) || it.category.lowercase().contains(q)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Command Palette") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Type a command…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                    items(filtered, key = { it.id }) { cmd ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onDismiss()
                                    cmd.onRun()
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(cmd.title, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                cmd.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaSettingsDialog(
    settings: NovaSettings,
    onDismiss: () -> Unit,
    onUpdate: (NovaSettings) -> Unit,
    onResetApp: () -> Unit
) {
    var confirmReset by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NovaPad Settings") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingChoiceRow(
                    label = "Theme",
                    selected = settings.theme.label,
                    options = NovaTheme.entries.map { it.label },
                    onSelect = { label ->
                        val t = NovaTheme.entries.first { it.label == label }
                        onUpdate(settings.copy(theme = t))
                    }
                )
                SettingChoiceRow(
                    label = "Editor font",
                    selected = settings.font.label,
                    options = NovaFont.entries.map { it.label },
                    onSelect = { label ->
                        val f = NovaFont.entries.first { it.label == label }
                        onUpdate(settings.copy(font = f))
                    }
                )
                SettingChoiceRow(
                    label = "Font size",
                    selected = "${settings.fontSizeSp} sp",
                    options = listOf(12, 13, 14, 15, 16, 18, 20, 22).map { "$it sp" },
                    onSelect = { val s = it.removeSuffix(" sp").toInt(); onUpdate(settings.copy(fontSizeSp = s)) }
                )
                SettingChoiceRow(
                    label = "Line height",
                    selected = settings.lineHeightMultiplier.toString(),
                    options = listOf("1.4", "1.5", "1.65", "1.8", "2.0"),
                    onSelect = { onUpdate(settings.copy(lineHeightMultiplier = it.toFloat())) }
                )
                SettingChoiceRow(
                    label = "Tab size",
                    selected = "${settings.tabSize} spaces",
                    options = listOf(2, 4, 8).map { "$it spaces" },
                    onSelect = { onUpdate(settings.copy(tabSize = it.removeSuffix(" spaces").toInt())) }
                )
                SettingChoiceRow(
                    label = "Autosave delay",
                    selected = when (settings.autoSaveDelayMs) {
                        400L -> "Instant (400ms)"
                        3000L -> "3 seconds"
                        else -> "1 second"
                    },
                    options = listOf("Instant (400ms)", "1 second", "3 seconds"),
                    onSelect = {
                        val ms = when (it) {
                            "Instant (400ms)" -> 400L
                            "3 seconds" -> 3000L
                            else -> 1000L
                        }
                        onUpdate(settings.copy(autoSaveDelayMs = ms))
                    }
                )
                ToggleRow(
                    label = "Word wrap",
                    checked = settings.wordWrap,
                    onCheckedChange = { onUpdate(settings.copy(wordWrap = it)) }
                )
                ToggleRow(
                    label = "Line numbers",
                    checked = settings.showLineNumbers,
                    onCheckedChange = { onUpdate(settings.copy(showLineNumbers = it)) }
                )
                ToggleRow(
                    label = "Highlight active line",
                    checked = settings.highlightCurrentLine,
                    onCheckedChange = { onUpdate(settings.copy(highlightCurrentLine = it)) }
                )
                ToggleRow(
                    label = "Quick Tools bar",
                    checked = settings.showQuickBar,
                    onCheckedChange = { onUpdate(settings.copy(showQuickBar = it)) }
                )
                OutlinedButton(
                    onClick = { confirmReset = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset NovaPad")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset NovaPad?") },
            text = { Text("This permanently deletes every NovaPad tab and resets editor settings on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReset = false
                        onDismiss()
                        onResetApp()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Reset everything") }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmReset = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingChoiceRow(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovaStatsDialog(
    stats: NovaDocumentStats,
    onDismiss: () -> Unit
) {
    val entries = listOf(
        stats.words.toString() to "Words",
        stats.characters.toString() to "Characters",
        stats.charsNoSpaces.toString() to "No spaces",
        stats.lines.toString() to "Lines",
        stats.paragraphs.toString() to "Paragraphs",
        stats.sentences.toString() to "Sentences",
        stats.uniqueWords.toString() to "Unique words",
        stats.avgWordLength to "Avg word len",
        "~${stats.readingMinutes} min" to "Reading time"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Document Statistics") },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3
            ) {
                entries.forEach { (v, k) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.width(86.dp)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(v, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(k, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

@Composable
fun NovaGoToLineDialog(
    totalLines: Int,
    onDismiss: () -> Unit,
    onGoToLine: (Int) -> Unit
) {
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to line") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter { ch -> ch.isDigit() } },
                label = { Text("Line number (1–$totalLines)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                val n = input.toIntOrNull()
                if (n != null && n in 1..totalLines) {
                    onGoToLine(n)
                    onDismiss()
                }
            }) { Text("Go") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun NovaRenameTabDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename tab") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Tab name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(onClick = {
                if (name.isNotBlank()) {
                    onRename(name.trim())
                    onDismiss()
                }
            }) { Text("Rename") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
