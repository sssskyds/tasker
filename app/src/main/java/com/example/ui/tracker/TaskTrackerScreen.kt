package com.example.ui.tracker

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.ViewKanban
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.FilterPreset
import com.example.model.SortColumn
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TrackerViewMode
import com.example.ui.theme.StatusAmberBgDark
import com.example.ui.theme.StatusAmberBgLight
import com.example.ui.theme.StatusAmberTextDark
import com.example.ui.theme.StatusAmberTextLight
import com.example.ui.theme.StatusGreenTextDark
import com.example.ui.theme.StatusGreenTextLight
import com.example.ui.theme.StatusRedTextDark
import com.example.ui.theme.StatusRedTextLight
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TaskTrackerScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    onOpenVersions: () -> Unit,
    onOpenLists: () -> Unit,
    onOpenTrash: () -> Unit
) {
    val context = LocalContext.current
    val dark = state.trackerDarkMode
    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var showFiltersExpanded by remember { mutableStateOf(false) }
    var filterDatePickerTarget by remember { mutableStateOf<String?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }

    LaunchedEffect(state.pendingEditTaskId, state.allTasks) {
        val pendingId = state.pendingEditTaskId
        if (pendingId != null) {
            val found = state.allTasks.firstOrNull { it.id == pendingId }
            if (found != null) {
                editingTask = found
                viewModel.consumePendingEditTask()
            }
        }
    }

    fun shareCsvExport() {
        val csv = viewModel.buildFilteredCsv()
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "Daily-Task-Tracker-${TaskDateUtils.todayIso()}.csv")
        file.writeText(csv)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export Tasks CSV"))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingTask = viewModel.addTask() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_task_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add task")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Session expired banner
            if (state.drive.sessionExpired) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (dark) StatusAmberBgDark else StatusAmberBgLight,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Google session expired — sign in again to keep syncing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (dark) StatusAmberTextDark else StatusAmberTextLight,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { viewModel.launchGoogleSignIn(context) }) {
                                Text("Sign in")
                            }
                        }
                    }
                }
            }

            // KPI Row (clickable, matching web v2.1.0 + Blocked card)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        label = "Total tasks",
                        value = state.kpis.total.toString(),
                        onClick = { viewModel.applyFilterPreset(FilterPreset.BUILT_IN_PRESETS[0]) },
                        modifier = Modifier.width(114.dp)
                    )
                    KpiCard(
                        label = "Done",
                        value = state.kpis.done.toString(),
                        valueColor = if (dark) StatusGreenTextDark else StatusGreenTextLight,
                        onClick = { viewModel.updateFilters { it.copy(status = "Done", openOnly = false, overdueOnly = false, dueSoonOnly = false) } },
                        modifier = Modifier.width(92.dp)
                    )
                    KpiCard(
                        label = "In progress",
                        value = state.kpis.inProgress.toString(),
                        valueColor = if (dark) StatusAmberTextDark else StatusAmberTextLight,
                        onClick = { viewModel.updateFilters { it.copy(status = "In Progress", openOnly = false, overdueOnly = false, dueSoonOnly = false) } },
                        modifier = Modifier.width(110.dp)
                    )
                    KpiCard(
                        label = "Blocked",
                        value = state.kpis.blocked.toString(),
                        isWarning = state.kpis.blocked > 0,
                        valueColor = if (state.kpis.blocked > 0) (if (dark) StatusRedTextDark else StatusRedTextLight) else null,
                        onClick = { viewModel.updateFilters { it.copy(status = "Blocked", openOnly = false, overdueOnly = false, dueSoonOnly = false) } },
                        modifier = Modifier.width(96.dp)
                    )
                    KpiCard(
                        label = "Completion",
                        value = state.kpis.percentDone?.let { "$it%" } ?: "–",
                        onClick = { viewModel.applyFilterPreset(FilterPreset.BUILT_IN_PRESETS[1]) },
                        modifier = Modifier.width(106.dp)
                    )
                    KpiCard(
                        label = "Overdue",
                        value = state.kpis.overdue.toString(),
                        isWarning = state.kpis.overdue > 0,
                        onClick = { viewModel.applyFilterPreset(FilterPreset.BUILT_IN_PRESETS[4]) },
                        modifier = Modifier.width(98.dp)
                    )
                }
            }

            // Due-soon Banner
            if (state.kpis.dueSoonCount > 0) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (dark) StatusAmberBgDark else StatusAmberBgLight,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.toggleDueSoonOnly() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Alarm,
                                contentDescription = null,
                                tint = if (dark) StatusAmberTextDark else StatusAmberTextLight,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${state.kpis.dueSoonCount} task(s) due within 7 days (${state.kpis.dueSoonOverdueCount} overdue) — tap to ${if (state.filters.dueSoonOnly) "show all" else "filter"}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dark) StatusAmberTextDark else StatusAmberTextLight
                            )
                        }
                    }
                }
            }

            // Action Toolbar
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { editingTask = viewModel.addTask() },
                                modifier = Modifier.testTag("toolbar_add_button")
                            ) {
                                Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add task")
                            }
                            OutlinedButton(
                                onClick = { viewModel.saveToDrive(manual = true) },
                                modifier = Modifier.testTag("toolbar_save_button")
                            ) {
                                Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (state.drive.isSyncing) "Saving…" else "Save")
                            }
                            IconButton(
                                onClick = { viewModel.refreshFromDrive() },
                                enabled = state.drive.isSignedIn && state.drive.sheetId.isNotBlank()
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh from Drive")
                            }
                            IconButton(onClick = onOpenLists) {
                                Icon(Icons.Outlined.FormatListBulleted, contentDescription = "Edit choice lists")
                            }
                            IconButton(
                                onClick = { viewModel.undoTasks() },
                                enabled = state.canUndoTask
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                            }
                            IconButton(
                                onClick = { viewModel.redoTasks() },
                                enabled = state.canRedoTask
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                            }
                            IconButton(
                                onClick = { shareCsvExport() },
                                enabled = state.filteredTasks.isNotEmpty()
                            ) {
                                Icon(Icons.Outlined.Download, contentDescription = "Export CSV")
                            }
                            AssistChip(
                                onClick = onOpenTrash,
                                label = { Text(if (state.trash.isNotEmpty()) "Trash (${state.trash.size})" else "Trash") },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp)) }
                            )
                            FilterChip(
                                selected = state.filters.dueSoonOnly,
                                onClick = { viewModel.toggleDueSoonOnly() },
                                label = { Text("Due soon") },
                                leadingIcon = { Icon(Icons.Outlined.Alarm, null, modifier = Modifier.size(16.dp)) }
                            )
                        }

                        // View Switcher (Calendar | Tasks | Board | Timeline)
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tracker_view_mode_switcher")
                        ) {
                            TrackerViewMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = state.trackerViewMode == mode,
                                    onClick = { viewModel.setTrackerViewMode(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(
                                        index = idx,
                                        count = TrackerViewMode.entries.size
                                    ),
                                    icon = {
                                        val ic = when (mode) {
                                            TrackerViewMode.CALENDAR -> Icons.Outlined.CalendarMonth
                                            TrackerViewMode.LIST -> Icons.Outlined.ViewList
                                            TrackerViewMode.BOARD -> Icons.Outlined.ViewKanban
                                            TrackerViewMode.TIMELINE -> Icons.Outlined.Timeline
                                        }
                                        Icon(ic, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                ) {
                                    Text(mode.label, maxLines = 1)
                                }
                            }
                        }

                        // Sync badge + Bulk actions if selected
                        if (state.drive.syncLabel.isNotBlank() || state.selectedTaskIds.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (state.drive.syncLabel.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = state.drive.syncLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (state.selectedTaskIds.isNotEmpty()) {
                                    AssistChip(
                                        onClick = { viewModel.duplicateSelected() },
                                        label = { Text("Duplicate (${state.selectedTaskIds.size})") },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(15.dp)) }
                                    )
                                    AssistChip(
                                        onClick = { viewModel.deleteSelectedToTrash() },
                                        label = { Text("Delete (${state.selectedTaskIds.size})") },
                                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(15.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Search & Filter Bar
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = state.filters.search,
                                onValueChange = { q -> viewModel.updateFilters { it.copy(search = q) } },
                                placeholder = { Text("Search all columns…") },
                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                trailingIcon = {
                                    if (state.filters.search.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.updateFilters { it.copy(search = "") } }) {
                                            Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_search_input")
                            )
                            IconButton(onClick = { showFiltersExpanded = !showFiltersExpanded }) {
                                Icon(
                                    Icons.Outlined.FilterList,
                                    contentDescription = "Toggle filters",
                                    tint = if (showFiltersExpanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            SortMenuButton(
                                currentSort = state.filters.sortColumn,
                                ascending = state.filters.sortAscending,
                                onSelectSort = { viewModel.setSort(it) }
                            )
                        }

                        AnimatedVisibility(visible = showFiltersExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterDropdownChip(
                                        label = "Status",
                                        selected = state.filters.status,
                                        options = state.choiceLists.statuses,
                                        onSelect = { v -> viewModel.updateFilters { it.copy(status = v) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterDropdownChip(
                                        label = "Priority",
                                        selected = state.filters.priority,
                                        options = state.choiceLists.priorities,
                                        onSelect = { v -> viewModel.updateFilters { it.copy(priority = v) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterDropdownChip(
                                        label = "Customer",
                                        selected = state.filters.customer,
                                        options = state.choiceLists.customers,
                                        onSelect = { v -> viewModel.updateFilters { it.copy(customer = v) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterDropdownChip(
                                        label = "IC / Device",
                                        selected = state.filters.ic,
                                        options = state.choiceLists.ics,
                                        onSelect = { v -> viewModel.updateFilters { it.copy(ic = v) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                // From / To Date range filters
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = state.filters.fromDate.isNotEmpty(),
                                        onClick = { filterDatePickerTarget = "from" },
                                        label = {
                                            Text(
                                                if (state.filters.fromDate.isNotEmpty()) "From: ${state.filters.fromDate}" else "From date",
                                                maxLines = 1
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, modifier = Modifier.size(15.dp)) },
                                        trailingIcon = if (state.filters.fromDate.isNotEmpty()) {
                                            {
                                                Icon(
                                                    Icons.Outlined.Close,
                                                    contentDescription = "Clear from date",
                                                    modifier = Modifier
                                                        .size(15.dp)
                                                        .clickable { viewModel.updateFilters { it.copy(fromDate = "") } }
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = state.filters.toDate.isNotEmpty(),
                                        onClick = { filterDatePickerTarget = "to" },
                                        label = {
                                            Text(
                                                if (state.filters.toDate.isNotEmpty()) "To: ${state.filters.toDate}" else "To date",
                                                maxLines = 1
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Outlined.CalendarToday, null, modifier = Modifier.size(15.dp)) },
                                        trailingIcon = if (state.filters.toDate.isNotEmpty()) {
                                            {
                                                Icon(
                                                    Icons.Outlined.Close,
                                                    contentDescription = "Clear to date",
                                                    modifier = Modifier
                                                        .size(15.dp)
                                                        .clickable { viewModel.updateFilters { it.copy(toDate = "") } }
                                                )
                                            }
                                        } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                // Open Only / Overdue Only quick toggles
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = state.filters.openOnly,
                                        onClick = { viewModel.toggleOpenOnly() },
                                        label = { Text("Open only") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    FilterChip(
                                        selected = state.filters.overdueOnly,
                                        onClick = { viewModel.toggleOverdueOnly() },
                                        label = { Text("Overdue only") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${state.filteredTasks.size} of ${state.allTasks.size} tasks shown",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { showSavePresetDialog = true }) {
                                            Icon(Icons.Outlined.BookmarkAdd, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Save view")
                                        }
                                        TextButton(onClick = { viewModel.toggleSelectAllFiltered() }) {
                                            Text("Select all")
                                        }
                                        TextButton(onClick = { viewModel.clearFilters() }) {
                                            Text("Reset")
                                        }
                                    }
                                }
                            }
                        }

                        // Built-in + Saved Filter Presets strip (matching web v2.1.0)
                        if (state.filterPresets.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                state.filterPresets.forEach { preset ->
                                    val isSelected = state.activePresetId == preset.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.applyFilterPreset(preset) },
                                        label = { Text(preset.name) },
                                        trailingIcon = if (!preset.builtIn) {
                                            {
                                                Icon(
                                                    Icons.Outlined.Close,
                                                    contentDescription = "Delete preset ${preset.name}",
                                                    modifier = Modifier
                                                        .size(15.dp)
                                                        .clickable { viewModel.deleteFilterPreset(preset.id) }
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Empty / Onboarding State
            if (state.allTasks.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_tasks),
                                contentDescription = "Task tracker and NovaPad sync illustration",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Text(
                                text = "Ready to track tasks & sync with Drive",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Add your own tasks right away (saved offline automatically), load sample demo tasks, or connect your Google Sheet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(onClick = { editingTask = viewModel.addTask() }) {
                                    Text("+ Add Task")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.loadDemoData() },
                                    modifier = Modifier.testTag("load_demo_button")
                                ) {
                                    Text("Load Demo Tasks")
                                }
                                OutlinedButton(onClick = { viewModel.openSetupSheet(true) }) {
                                    Icon(Icons.Outlined.Settings, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Google Drive Setup")
                                }
                            }
                        }
                    }
                }
            } else if (state.filteredTasks.isEmpty() && state.trackerViewMode != TrackerViewMode.CALENDAR) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("No tasks match your current filters.", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { viewModel.clearFilters() }) {
                                Text("Clear filters")
                            }
                        }
                    }
                }
            } else {
                when (state.trackerViewMode) {
                    TrackerViewMode.CALENDAR -> {
                        item {
                            CalendarPlannerView(
                                tasks = state.filteredTasks,
                                choiceLists = state.choiceLists,
                                calendarMode = state.calendarMode,
                                dateFilter = state.calendarDateFilter,
                                selectedDateIso = state.selectedCalendarDate,
                                darkTheme = dark,
                                onModeChange = { viewModel.setCalendarMode(it) },
                                onDateFilterChange = { viewModel.setCalendarDateFilter(it) },
                                onSelectDate = { viewModel.selectCalendarDate(it) },
                                onOpenDayView = { viewModel.openDayInCalendar(it) },
                                onNavigatePeriod = { viewModel.navigateCalendarPeriod(it) },
                                onJumpToday = { viewModel.jumpCalendarToToday() },
                                onCreatePlanForDate = { iso -> editingTask = viewModel.addTaskForDate(iso) },
                                onQuickAddPlan = { iso, title, customer, priority ->
                                    viewModel.addQuickPlanForDate(iso, title, customer, priority)
                                },
                                onEditTask = { editingTask = it },
                                onMarkDone = { viewModel.markTaskDone(it) },
                                onRescheduleEntry = { task, kind, newIso ->
                                    viewModel.rescheduleCalendarItem(task, kind, newIso)
                                },
                                onRepeatWeekly = { viewModel.completeAndRepeatWeekly(it) }
                            )
                        }
                    }
                    TrackerViewMode.LIST -> {
                        items(state.filteredTasks, key = { it.id }) { task ->
                            TaskItemCard(
                                task = task,
                                isSelected = task.id in state.selectedTaskIds,
                                darkTheme = dark,
                                statuses = state.choiceLists.statuses,
                                onToggleSelect = { viewModel.toggleSelectTask(task.id) },
                                onQuickStatusChange = { newStatus ->
                                    viewModel.updateTask(task.copy(status = newStatus))
                                },
                                onEdit = { editingTask = task },
                                onRepeatWeekly = { viewModel.completeAndRepeatWeekly(task) },
                                onDeleteToTrash = { viewModel.deleteTaskToTrash(task) }
                            )
                        }
                    }
                    TrackerViewMode.BOARD -> {
                        item {
                            KanbanBoardView(
                                tasks = state.filteredTasks,
                                statuses = state.choiceLists.statuses,
                                darkTheme = dark,
                                onAddTaskInStatus = { st -> editingTask = viewModel.addTaskWithStatus(st) },
                                onMoveStatus = { task, nextStatus ->
                                    viewModel.updateTask(task.copy(status = nextStatus))
                                },
                                onEdit = { editingTask = it },
                                onRepeatWeekly = { viewModel.completeAndRepeatWeekly(it) },
                                onDeleteToTrash = { viewModel.deleteTaskToTrash(it) }
                            )
                        }
                    }
                    TrackerViewMode.TIMELINE -> {
                        item {
                            FollowUpTimelineView(
                                tasks = state.filteredTasks,
                                darkTheme = dark,
                                onMarkDone = { viewModel.markTaskDone(it) },
                                onReschedule = { task, nextIso -> viewModel.rescheduleFollowUp(task, nextIso) },
                                onEdit = { editingTask = it },
                                onRepeatWeekly = { viewModel.completeAndRepeatWeekly(it) }
                            )
                        }
                    }
                }
            }
        }
    }

    editingTask?.let { taskToEdit ->
        TaskEditBottomSheet(
            task = taskToEdit,
            choiceLists = state.choiceLists,
            darkTheme = dark,
            isDriveConnected = state.drive.isSignedIn && state.drive.sheetId.isNotBlank(),
            onDismiss = { editingTask = null },
            onSave = { updated -> viewModel.updateTask(updated) },
            onAttachFile = { id, name, mime, bytes, onUploaded ->
                viewModel.attachDriveFileToTask(id, name, mime, bytes, onUploaded)
            },
            onMarkDone = { viewModel.markTaskDone(it) },
            onRepeatWeekly = { viewModel.completeAndRepeatWeekly(it) },
            onDeleteToTrash = { viewModel.deleteTaskToTrash(it) }
        )
    }

    filterDatePickerTarget?.let { target ->
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { filterDatePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val iso = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        viewModel.updateFilters {
                            if (target == "from") it.copy(fromDate = iso) else it.copy(toDate = iso)
                        }
                    }
                    filterDatePickerTarget = null
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { filterDatePickerTarget = null }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save Filter Preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    placeholder = { Text("e.g. High Priority Open") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveCurrentFilterPreset(presetName)
                    showSavePresetDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSavePresetDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (state.showConflictDialog) {
        val summary = state.conflictSummary
        AlertDialog(
            onDismissRequest = { viewModel.dismissConflictDialog() },
            title = { Text("External Changes Detected in Drive") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Your spreadsheet changed in Google Drive since it was loaded (another tab, device, or collaborator). Choose how to reconcile:"
                    )
                    if (summary != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Local edits: ${summary.modifiedLocal.size} changed/added",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                summary.modifiedLocal.take(3).forEach { row ->
                                    Text(
                                        text = "• ${row.getOrElse(0) { "—" }} · ${row.getOrElse(3) { row.getOrElse(5) { "(empty)" } }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "Drive changes: ${summary.addedRemote.size} added, ${summary.removedRemote.size} removed",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                                summary.addedRemote.take(3).forEach { row ->
                                    Text(
                                        text = "• ${row.getOrElse(0) { "—" }} · ${row.getOrElse(3) { row.getOrElse(5) { "(empty)" } }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = { viewModel.resolveConflictMerge() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Merge Both & Save (Recommended)")
                    }
                    OutlinedButton(
                        onClick = { viewModel.resolveConflictReload() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Load Drive Version (Discard local)")
                    }
                    OutlinedButton(
                        onClick = { viewModel.resolveConflictOverwrite() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Overwrite Drive with Local")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissConflictDialog() }) {
                    Text("Keep local & pause sync")
                }
            }
        )
    }

    if (state.xlsxConversionPromptId != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissXlsxPrompt() },
            title = { Text("Convert Excel (.xlsx) file?") },
            text = {
                Text("This file is still in Excel (.xlsx) format, which Google Sheets cannot edit remotely. Create a converted Google Sheets copy in your Drive now and connect to it?")
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmConvertXlsx() }) {
                    Text("Convert & Connect")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.dismissXlsxPrompt() }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SortMenuButton(
    currentSort: SortColumn,
    ascending: Boolean,
    onSelectSort: (SortColumn) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.SwapVert, contentDescription = "Sort tasks")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortColumn.entries.forEach { col ->
                val active = col == currentSort
                val arrow = if (active) (if (ascending) " ▲" else " ▼") else ""
                DropdownMenuItem(
                    text = {
                        Text(
                            text = col.label + arrow,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelectSort(col)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun FilterDropdownChip(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        FilterChip(
            selected = selected.isNotEmpty(),
            onClick = { expanded = true },
            label = { Text(selected.ifEmpty { "All $label" }, maxLines = 1) },
            trailingIcon = if (selected.isNotEmpty()) {
                {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Clear $label filter",
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onSelect("") }
                    )
                }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("All $label") },
                onClick = {
                    onSelect("")
                    expanded = false
                }
            )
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
