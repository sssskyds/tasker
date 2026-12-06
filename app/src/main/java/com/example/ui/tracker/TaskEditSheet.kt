package com.example.ui.tracker

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.FormatUnderlined
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.model.ChoiceLists
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusBlueTextDark
import com.example.ui.theme.StatusBlueTextLight
import com.example.util.RichTextMarkdown
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditBottomSheet(
    task: TaskItem,
    choiceLists: ChoiceLists,
    darkTheme: Boolean,
    isDriveConnected: Boolean,
    onDismiss: () -> Unit,
    onSave: (TaskItem) -> Unit,
    onAttachFile: (taskId: String, fileName: String, mimeType: String, bytes: ByteArray, onUploaded: (String) -> Unit) -> Unit,
    onMarkDone: ((TaskItem) -> Unit)? = null,
    onRepeatWeekly: ((TaskItem) -> Unit)? = null,
    onDeleteToTrash: ((TaskItem) -> Unit)? = null
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var date by remember(task.id) { mutableStateOf(task.date) }
    var status by remember(task.id) { mutableStateOf(task.status) }
    var customer by remember(task.id) { mutableStateOf(task.customer) }
    var project by remember(task.id) { mutableStateOf(task.project) }
    var ic by remember(task.id) { mutableStateOf(task.ic) }
    var priority by remember(task.id) { mutableStateOf(task.priority) }
    var followUp by remember(task.id) { mutableStateOf(task.followUp) }
    var descField by remember(task.id) {
        mutableStateOf(TextFieldValue(task.description, TextRange(task.description.length)))
    }
    var delivField by remember(task.id) {
        mutableStateOf(TextFieldValue(task.deliverables, TextRange(task.deliverables.length)))
    }

    var datePickerTarget by remember { mutableStateOf<String?>(null) }
    var linkPromptTarget by remember { mutableStateOf<String?>(null) }

    val attachLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                var fileName = "attachment"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) fileName = c.getString(idx) ?: fileName
                    }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                if (bytes.isNotEmpty()) {
                    onAttachFile(task.id, fileName, mime, bytes) { entry ->
                        val nextText = if (delivField.text.isBlank()) entry else "${delivField.text}\n$entry"
                        delivField = TextFieldValue(nextText, TextRange(nextText.length))
                    }
                }
            }
        }
    }

    fun applyWrap(field: TextFieldValue, before: String, after: String): TextFieldValue {
        val text = field.text
        val start = minOf(field.selection.start, field.selection.end).coerceIn(0, text.length)
        val end = maxOf(field.selection.start, field.selection.end).coerceIn(0, text.length)
        val updated = text.substring(0, start) + before + text.substring(start, end) + after + text.substring(end)
        return TextFieldValue(
            text = updated,
            selection = TextRange(start + before.length, end + before.length)
        )
    }

    fun applyLink(field: TextFieldValue, rawUrl: String): TextFieldValue {
        val url = rawUrl.trim()
        if (url.isEmpty()) return field
        val href = if (url.startsWith("http://", true) || url.startsWith("https://", true) || "@" in url) url else "https://$url"
        val text = field.text
        val start = minOf(field.selection.start, field.selection.end).coerceIn(0, text.length)
        val end = maxOf(field.selection.start, field.selection.end).coerceIn(0, text.length)
        val sel = text.substring(start, end).ifEmpty { "link" }
        val inserted = "[$sel]($href)"
        return TextFieldValue(
            text = text.substring(0, start) + inserted + text.substring(end),
            selection = TextRange(start + inserted.length)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Edit Task",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Button(
                    onClick = {
                        onSave(
                            task.copy(
                                date = date,
                                status = status,
                                customer = customer,
                                project = project,
                                ic = ic,
                                description = descField.text,
                                deliverables = delivField.text,
                                priority = priority,
                                followUp = followUp
                            )
                        )
                        onDismiss()
                    },
                    modifier = Modifier.testTag("save_task_edit_button")
                ) {
                    Text("Apply")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { datePickerTarget = "date" }) {
                            Icon(Icons.Outlined.CalendarToday, contentDescription = "Pick date")
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = followUp,
                    onValueChange = { followUp = it },
                    label = { Text("Follow-up") },
                    singleLine = true,
                    trailingIcon = {
                        Row {
                            if (followUp.isNotEmpty()) {
                                IconButton(onClick = { followUp = "" }) {
                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear follow-up")
                                }
                            }
                            IconButton(onClick = { datePickerTarget = "followup" }) {
                                Icon(Icons.Outlined.CalendarToday, contentDescription = "Pick follow-up date")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Quick follow-up helpers (Same day / +7d / Clear)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = { followUp = TaskDateUtils.normalizeIso(date).ifEmpty { TaskDateUtils.todayIso() } },
                    label = { Text("Follow-up: Same day") }
                )
                AssistChip(
                    onClick = {
                        val base = TaskDateUtils.normalizeIso(date).ifEmpty { TaskDateUtils.todayIso() }
                        followUp = TaskDateUtils.addDaysIso(base, 7)
                    },
                    label = { Text("Follow-up: +7d") }
                )
                if (followUp.isNotEmpty()) {
                    AssistChip(
                        onClick = { followUp = "" },
                        label = { Text("Clear Follow-up") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChoiceDropdownField(
                    label = "Status",
                    value = status,
                    options = choiceLists.statuses,
                    onSelect = { status = it },
                    modifier = Modifier.weight(1f)
                )
                ChoiceDropdownField(
                    label = "Priority",
                    value = priority,
                    options = choiceLists.priorities,
                    onSelect = { priority = it },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChoiceDropdownField(
                    label = "Customer",
                    value = customer,
                    options = choiceLists.customers,
                    onSelect = { customer = it },
                    allowCustom = true,
                    modifier = Modifier.weight(1f)
                )
                ChoiceDropdownField(
                    label = "IC / Device",
                    value = ic,
                    options = choiceLists.ics,
                    onSelect = { ic = it },
                    allowCustom = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = project,
                onValueChange = { project = it },
                label = { Text("Project / Module") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Rich Description Editor
            Text(
                text = "Task Description (Markdown & links supported)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = { descField = applyWrap(descField, "**", "**") },
                    label = { Text("B") },
                    leadingIcon = { Icon(Icons.Outlined.FormatBold, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { descField = applyWrap(descField, "*", "*") },
                    label = { Text("I") },
                    leadingIcon = { Icon(Icons.Outlined.FormatItalic, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { descField = applyWrap(descField, "__", "__") },
                    label = { Text("U") },
                    leadingIcon = { Icon(Icons.Outlined.FormatUnderlined, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { descField = applyWrap(descField, "`", "`") },
                    label = { Text("Code") },
                    leadingIcon = { Icon(Icons.Outlined.Code, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { linkPromptTarget = "desc" },
                    label = { Text("Link") },
                    leadingIcon = { Icon(Icons.Outlined.Link, null, modifier = Modifier.size(16.dp)) }
                )
            }
            OutlinedTextField(
                value = descField,
                onValueChange = { descField = it },
                label = { Text("Description") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_description_input")
            )

            // Rich Deliverables Editor + Drive Attachment
            Text(
                text = "Deliverables / Links",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = { delivField = applyWrap(delivField, "**", "**") },
                    label = { Text("B") },
                    leadingIcon = { Icon(Icons.Outlined.FormatBold, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { delivField = applyWrap(delivField, "*", "*") },
                    label = { Text("I") },
                    leadingIcon = { Icon(Icons.Outlined.FormatItalic, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { delivField = applyWrap(delivField, "__", "__") },
                    label = { Text("U") },
                    leadingIcon = { Icon(Icons.Outlined.FormatUnderlined, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { linkPromptTarget = "deliv" },
                    label = { Text("Link") },
                    leadingIcon = { Icon(Icons.Outlined.Link, null, modifier = Modifier.size(16.dp)) }
                )
                AssistChip(
                    onClick = { attachLauncher.launch(arrayOf("*/*")) },
                    enabled = isDriveConnected,
                    label = { Text(if (isDriveConnected) "Attach to Drive" else "Attach (Sign in)") },
                    leadingIcon = { Icon(Icons.Outlined.AttachFile, null, modifier = Modifier.size(16.dp)) }
                )
            }
            OutlinedTextField(
                value = delivField,
                onValueChange = { delivField = it },
                label = { Text("Deliverables / Links") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_deliverables_input")
            )

            if (descField.text.isNotBlank() || delivField.text.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Formatted Preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val linkColor = if (darkTheme) StatusBlueTextDark else StatusBlueTextLight
                        val codeBg = if (darkTheme) Color(0xFF334155) else Color(0xFFEEF2F7)
                        if (descField.text.isNotBlank()) {
                            Text(
                                text = RichTextMarkdown.toAnnotatedString(descField.text, linkColor, codeBg, JetBrainsMonoFamily),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (delivField.text.isNotBlank()) {
                            Text(
                                text = RichTextMarkdown.toAnnotatedString(delivField.text, linkColor, codeBg, JetBrainsMonoFamily),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            // Quick Actions Footer (Mark Done / +7d Repeat / Trash)
            if (onMarkDone != null || onRepeatWeekly != null || onDeleteToTrash != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (onMarkDone != null && !TaskDateUtils.isDoneStatus(status)) {
                        AssistChip(
                            onClick = {
                                onMarkDone(task)
                                onDismiss()
                            },
                            label = { Text("Mark Done") },
                            leadingIcon = { Icon(Icons.Outlined.CheckCircleOutline, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (onRepeatWeekly != null) {
                        AssistChip(
                            onClick = {
                                onRepeatWeekly(task)
                                onDismiss()
                            },
                            label = { Text("+7d Repeat") },
                            leadingIcon = { Icon(Icons.Outlined.Repeat, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                    if (onDeleteToTrash != null) {
                        AssistChip(
                            onClick = {
                                onDeleteToTrash(task)
                                onDismiss()
                            },
                            label = { Text("Trash") },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }
    }

    datePickerTarget?.let { target ->
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val iso = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        if (target == "date") date = iso else followUp = iso
                    }
                    datePickerTarget = null
                }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTarget = null }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    linkPromptTarget?.let { target ->
        var urlInput by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { linkPromptTarget = null },
            title = { Text("Insert hyperlink") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("URL or email") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (target == "desc") descField = applyLink(descField, urlInput)
                    else delivField = applyLink(delivField, urlInput)
                    linkPromptTarget = null
                }) {
                    Text("Insert")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { linkPromptTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoiceDropdownField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    allowCustom: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val allOptions = remember(value, options) {
        (listOf(value).filter { it.isNotBlank() } + options).distinct()
    }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (allowCustom) onSelect(it) },
            readOnly = !allowCustom,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable, enabled = true)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            DropdownMenuItem(
                text = { Text("–") },
                onClick = {
                    onSelect("")
                    expanded = false
                }
            )
            allOptions.forEach { opt ->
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
