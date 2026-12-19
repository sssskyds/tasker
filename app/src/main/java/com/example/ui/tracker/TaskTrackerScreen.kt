package com.example.ui.tracker

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.ViewList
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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.outlined.ViewKanban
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.ChoiceLists
import com.example.model.QuickAddDraft
import com.example.model.SortColumn
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TrackerViewMode
import com.example.ui.theme.GlassPebbleCapsule
import com.example.ui.theme.GlassPebbleChip
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.ResponsiveMetrics
import com.example.ui.theme.StatusAmberBgDark
import com.example.ui.theme.StatusAmberBgLight
import com.example.ui.theme.StatusAmberTextDark
import com.example.ui.theme.StatusAmberTextLight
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
    val tokens = LocalGlassTokens.current
    val dark = tokens.isDark

    var editingTask by remember { mutableStateOf<TaskItem?>(null) }
    var creatingNewTask by remember { mutableStateOf(false) }
    var createStatusPreset by remember { mutableStateOf<String?>(null) }
    var showFiltersExpanded by remember { mutableStateOf(false) }
    var filterDatePickerTarget by remember { mutableStateOf<String?>(null) }
    var showSavePresetDialog by remember { mutableStateOf(false) }

    fun openCreateTaskSheet(presetStatus: String? = null) {
        createStatusPreset = presetStatus
        creatingNewTask = true
    }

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

    val listState = rememberLazyListState()
    val showFloatingAdd by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 1 }
    }
    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val metrics = remember(maxWidth, maxHeight, fontScale) {
            ResponsiveMetrics.compute(maxWidth.value, maxHeight.value, fontScale)
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = Color.Transparent,
            floatingActionButton = {
                AnimatedVisibility(
                    visible = showFloatingAdd,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    FloatingActionButton(
                        onClick = { openCreateTaskSheet() },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = tokens.accent,
                        contentColor = tokens.accentOnPrimary,
                        modifier = Modifier.testTag("add_task_fab")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add task")
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = metrics.maxContentWidthDp.dp),
                    contentPadding = PaddingValues(
                        start = metrics.horizontalPaddingDp.dp,
                        end = metrics.horizontalPaddingDp.dp,
                        top = 10.dp,
                        bottom = 96.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
                ) {
                    // Session expired banner
                    if (state.drive.sessionExpired) {
                        item {
                            GlassSurfaceCard(
                                overrideColor = (if (dark) StatusAmberBgDark else StatusAmberBgLight).copy(
                                    alpha = if (tokens.isGlass) 0.9f else 1f
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(tokens.cardPadding),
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

                    // Adaptive KPI Grid (evenly distributed 3+2 on narrow/portrait, 5-across on wide/landscape)
                    item {
                        if (metrics.kpiColumns == 5) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                KpiCard("Total", state.kpis.total.toString(), modifier = Modifier.weight(1f))
                                KpiCard("Done", state.kpis.done.toString(), modifier = Modifier.weight(1f))
                                KpiCard("In progress", state.kpis.inProgress.toString(), modifier = Modifier.weight(1f))
                                KpiCard("% done", state.kpis.percentDone?.let { "$it%" } ?: "–", modifier = Modifier.weight(1f))
                                KpiCard(
                                    "Overdue",
                                    state.kpis.overdue.toString(),
                                    isWarning = state.kpis.overdue > 0,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    KpiCard("Total", state.kpis.total.toString(), modifier = Modifier.weight(1f))
                                    KpiCard("Done", state.kpis.done.toString(), modifier = Modifier.weight(1f))
                                    KpiCard("In progress", state.kpis.inProgress.toString(), modifier = Modifier.weight(1f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    KpiCard("% done", state.kpis.percentDone?.let { "$it%" } ?: "–", modifier = Modifier.weight(1f))
                                    KpiCard(
                                        "Overdue",
                                        state.kpis.overdue.toString(),
                                        isWarning = state.kpis.overdue > 0,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Due-soon Banner
                    if (state.kpis.dueSoonCount > 0) {
                        item {
                            GlassSurfaceCard(
                                overrideColor = (if (dark) StatusAmberBgDark else StatusAmberBgLight).copy(
                                    alpha = if (tokens.isGlass) 0.88f else 1f
                                ),
                                shape = RoundedCornerShape(tokens.controlCornerRadius),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(tokens.controlCornerRadius))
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

                    // Standalone Floating Glassy Pebble View Switcher (List | Calendar | Board | Timeline)
                    item {
                        AdaptiveViewModeSwitcher(
                            selectedMode = state.trackerViewMode,
                            compact = metrics.segmentedSwitcherCompact,
                            onSelectMode = { viewModel.setTrackerViewMode(it) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tracker_view_mode_switcher")
                        )
                    }

                    // Unified Compact Pixel Glassy Pebble Command & Search Card
                    item {
                        GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = tokens.cardPadding,
                                    vertical = if (tokens.isCompact) 8.dp else 10.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Row 1: Frosted Pill Search + Filter/Sort Pebbles + Primary +Task Pill
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    GlassPebbleCapsule(
                                        overrideColor = tokens.controlBg,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Search,
                                                contentDescription = null,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Box(
                                                modifier = Modifier.weight(1f),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (state.filters.search.isEmpty()) {
                                                    Text(
                                                        text = "Search tasks…",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                BasicTextField(
                                                    value = state.filters.search,
                                                    onValueChange = { q -> viewModel.updateFilters { it.copy(search = q) } },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    ),
                                                    cursorBrush = SolidColor(tokens.accent),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("task_search_input")
                                                )
                                            }
                                            if (state.filters.search.isNotEmpty()) {
                                                Icon(
                                                    Icons.Outlined.Clear,
                                                    contentDescription = "Clear search",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier
                                                        .size(17.dp)
                                                        .clip(CircleShape)
                                                        .clickable { viewModel.updateFilters { it.copy(search = "") } }
                                                )
                                            }
                                        }
                                    }

                                    GlassPebbleCapsule(
                                        selected = showFiltersExpanded,
                                        overrideColor = if (showFiltersExpanded) tokens.accentSoft else tokens.controlBg,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        IconButton(
                                            onClick = { showFiltersExpanded = !showFiltersExpanded },
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                Icons.Outlined.FilterList,
                                                contentDescription = "Toggle filters",
                                                tint = if (showFiltersExpanded) tokens.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }

                                    SortMenuButton(
                                        currentSort = state.filters.sortColumn,
                                        ascending = state.filters.sortAscending,
                                        onSelectSort = { viewModel.setSort(it) }
                                    )

                                    Button(
                                        onClick = { openCreateTaskSheet() },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("toolbar_add_button")
                                    ) {
                                        Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            "Task",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        if (state.drafts.hasTaskCreateDraft) {
                                            Spacer(Modifier.width(5.dp))
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .background(tokens.accentOnPrimary.copy(alpha = 0.22f))
                                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                                            ) {
                                                Text(
                                                    text = "Draft",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = tokens.accentOnPrimary,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                    }
                                }

                                // Row 2: Compact scrollable Glassy Pebble actions strip
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GlassPebbleChip(
                                        label = if (state.drive.isSyncing) "Saving…" else "Save",
                                        selected = false,
                                        onClick = { viewModel.saveToDrive(manual = true) },
                                        leadingContent = {
                                            Icon(
                                                Icons.Outlined.Save,
                                                contentDescription = null,
                                                tint = tokens.accent,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("toolbar_save_button")
                                    )
                                    GlassPebbleChip(
                                        label = "Due soon",
                                        selected = state.filters.dueSoonOnly,
                                        onClick = { viewModel.toggleDueSoonOnly() },
                                        leadingContent = {
                                            Icon(
                                                Icons.Outlined.Alarm,
                                                contentDescription = null,
                                                tint = if (state.filters.dueSoonOnly) tokens.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                    GlassPebbleChip(
                                        label = "Lists",
                                        selected = false,
                                        onClick = onOpenLists,
                                        leadingContent = {
                                            Icon(
                                                Icons.AutoMirrored.Outlined.FormatListBulleted,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                    GlassPebbleChip(
                                        label = if (state.trash.isNotEmpty()) "Trash (${state.trash.size})" else "Trash",
                                        selected = false,
                                        onClick = onOpenTrash,
                                        leadingContent = {
                                            Icon(
                                                Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                    if (state.drive.isSignedIn && state.drive.sheetId.isNotBlank()) {
                                        GlassPebbleChip(
                                            label = "Sync",
                                            selected = false,
                                            onClick = { viewModel.refreshFromDrive() },
                                            leadingContent = {
                                                Icon(
                                                    Icons.Outlined.Refresh,
                                                    contentDescription = "Refresh from Drive",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                    }
                                    if (state.canUndoTask) {
                                        GlassPebbleChip(
                                            label = "Undo",
                                            selected = false,
                                            onClick = { viewModel.undoTasks() },
                                            leadingContent = {
                                                Icon(
                                                    Icons.AutoMirrored.Outlined.Undo,
                                                    contentDescription = "Undo",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                    }
                                    if (state.canRedoTask) {
                                        GlassPebbleChip(
                                            label = "Redo",
                                            selected = false,
                                            onClick = { viewModel.redoTasks() },
                                            leadingContent = {
                                                Icon(
                                                    Icons.AutoMirrored.Outlined.Redo,
                                                    contentDescription = "Redo",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                    }
                                    if (state.filteredTasks.isNotEmpty()) {
                                        GlassPebbleChip(
                                            label = "CSV",
                                            selected = false,
                                            onClick = { shareCsvExport() },
                                            leadingContent = {
                                                Icon(
                                                    Icons.Outlined.Download,
                                                    contentDescription = "Export CSV",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        )
                                    }
                                    if (state.drive.syncLabel.isNotBlank()) {
                                        GlassPebbleCapsule(overrideColor = tokens.controlBg) {
                                            Text(
                                                text = state.drive.syncLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }

                                // Bulk selection strip when tasks are checked
                                if (state.selectedTaskIds.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "${state.selectedTaskIds.size} selected",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.accent
                                        )
                                        Spacer(Modifier.weight(1f))
                                        GlassPebbleChip(
                                            label = "Duplicate",
                                            selected = false,
                                            onClick = { viewModel.duplicateSelected() },
                                            leadingContent = {
                                                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(14.dp))
                                            }
                                        )
                                        GlassPebbleChip(
                                            label = "Delete",
                                            selected = false,
                                            onClick = { viewModel.deleteSelectedToTrash() },
                                            leadingContent = {
                                                Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(14.dp))
                                            }
                                        )
                                    }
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
                                                    Text("Save preset")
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

                                // Saved Filter Presets strip
                                if (state.filterPresets.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Presets:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        state.filterPresets.forEach { preset ->
                                            AssistChip(
                                                onClick = { viewModel.applyFilterPreset(preset) },
                                                label = { Text(preset.name) },
                                                trailingIcon = {
                                                    Icon(
                                                        Icons.Outlined.Close,
                                                        contentDescription = "Delete preset ${preset.name}",
                                                        modifier = Modifier
                                                            .size(15.dp)
                                                            .clickable { viewModel.deleteFilterPreset(preset.id) }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Inline Tasks Quick-Add Bar (auto-saves unfinished entry across tab switches & restarts)
                    if (state.trackerViewMode == TrackerViewMode.LIST) {
                        item(key = "tasks_inline_quick_add") {
                            TasksQuickAddBar(
                                draft = state.drafts.tableQuickDraft,
                                autoSaveDrafts = state.workspaceSettings.autoSaveDrafts,
                                choiceLists = state.choiceLists,
                                onDraftChange = { viewModel.saveTableQuickDraft(it) },
                                onSubmit = { title, customer, priority ->
                                    viewModel.quickAddTaskFromList(title, customer, priority)
                                }
                            )
                        }
                    }

                    // Calendar Planner renders even when empty so users can browse dates & create plans directly
                    if (state.trackerViewMode == TrackerViewMode.CALENDAR) {
                        item {
                            CalendarPlannerView(
                                tasks = state.filteredTasks,
                                choiceLists = state.choiceLists,
                                darkTheme = dark,
                                defaultRangeMode = state.workspaceSettings.defaultCalendarMode,
                                autoSaveDrafts = state.workspaceSettings.autoSaveDrafts,
                                planDraft = state.drafts.planCreateDraft,
                                dayQuickDraft = state.drafts.dayQuickDraft,
                                onPlanDraftChange = { viewModel.savePlanCreateDraft(it) },
                                onDiscardPlanDraft = { viewModel.discardPlanCreateDraft() },
                                onDayQuickDraftChange = { viewModel.saveDayQuickDraft(it) },
                                onCreatePlan = { title, dateIso, followUpIso, status, priority, customer, ic, description, fromQuickBar ->
                                    viewModel.createCalendarPlan(
                                        title = title,
                                        dateIso = dateIso,
                                        followUpIso = followUpIso,
                                        status = status,
                                        priority = priority,
                                        customer = customer,
                                        ic = ic,
                                        description = description,
                                        clearModalDraft = !fromQuickBar,
                                        clearDayQuickDraft = fromQuickBar
                                    )
                                },
                                onRescheduleEntry = { taskId, kind, targetIso ->
                                    viewModel.rescheduleCalendarEntry(taskId, kind, targetIso)
                                },
                                onMarkDone = { viewModel.markTaskDone(it) },
                                onRepeatWeekly = { viewModel.completeAndRepeatWeekly(it) },
                                onEditTask = { editingTask = it }
                            )
                        }
                    } else if (state.allTasks.isEmpty()) {
                        item {
                            GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                    Text(
                                        text = "Ready to track tasks & sync with Drive",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = tokens.accent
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
                                        Button(onClick = { openCreateTaskSheet() }) {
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
                                            Text("Settings & Drive")
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.filteredTasks.isEmpty()) {
                        item {
                            GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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
                            TrackerViewMode.LIST -> {
                                if (metrics.listGridColumns <= 1) {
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
                                } else {
                                    val rows = state.filteredTasks.chunked(metrics.listGridColumns)
                                    items(
                                        items = rows,
                                        key = { row -> row.joinToString("_") { it.id } }
                                    ) { rowTasks ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            rowTasks.forEach { task ->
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
                                                    onDeleteToTrash = { viewModel.deleteTaskToTrash(task) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                            repeat(metrics.listGridColumns - rowTasks.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                            TrackerViewMode.BOARD -> {
                                item {
                                    KanbanBoardView(
                                        tasks = state.filteredTasks,
                                        statuses = state.choiceLists.statuses,
                                        darkTheme = dark,
                                        onAddTaskInStatus = { st -> openCreateTaskSheet(presetStatus = st) },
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
                            TrackerViewMode.CALENDAR -> Unit
                        }
                    }
                }
            }
        }
    }

    // Create New Task Sheet (with persistent auto-saved draft recovery)
    if (creatingNewTask) {
        val savedDraft = state.drafts.taskCreateDraft
        val restored = savedDraft?.hasContent() == true
        val defaultStatus = createStatusPreset?.takeIf { it.isNotBlank() }
            ?: savedDraft?.status?.takeIf { it.isNotBlank() }
            ?: if ("Planned" in state.choiceLists.statuses) "Planned" else state.choiceLists.statuses.firstOrNull().orEmpty()
        val defaultPriority = savedDraft?.priority?.takeIf { it.isNotBlank() }
            ?: if ("Medium" in state.choiceLists.priorities) "Medium" else state.choiceLists.priorities.firstOrNull().orEmpty()

        val initialNewTask = remember(creatingNewTask, createStatusPreset) {
            TaskItem(
                id = "new_task_draft",
                date = savedDraft?.date?.takeIf { it.isNotBlank() } ?: TaskDateUtils.todayIso(),
                status = defaultStatus,
                customer = savedDraft?.customer.orEmpty(),
                project = savedDraft?.project.orEmpty(),
                ic = savedDraft?.ic.orEmpty(),
                description = savedDraft?.description.orEmpty(),
                deliverables = savedDraft?.deliverables.orEmpty(),
                priority = defaultPriority,
                followUp = savedDraft?.followUp.orEmpty()
            )
        }

        TaskEditBottomSheet(
            task = initialNewTask,
            choiceLists = state.choiceLists,
            darkTheme = dark,
            isDriveConnected = state.drive.isSignedIn && state.drive.sheetId.isNotBlank(),
            isCreateMode = true,
            autoSaveDrafts = state.workspaceSettings.autoSaveDrafts,
            restoredFromDraft = restored,
            onDraftChange = { draft -> viewModel.saveTaskCreateDraft(draft) },
            onDiscardDraft = { viewModel.discardTaskCreateDraft() },
            onDismiss = {
                creatingNewTask = false
                createStatusPreset = null
            },
            onSave = { created ->
                viewModel.createNewTask(created)
                creatingNewTask = false
                createStatusPreset = null
            },
            onAttachFile = { id, name, mime, bytes, onUploaded ->
                viewModel.attachDriveFileToTask(id, name, mime, bytes, onUploaded)
            }
        )
    }

    editingTask?.let { taskToEdit ->
        TaskEditBottomSheet(
            task = taskToEdit,
            choiceLists = state.choiceLists,
            darkTheme = dark,
            isDriveConnected = state.drive.isSignedIn && state.drive.sheetId.isNotBlank(),
            isCreateMode = false,
            onDismiss = { editingTask = null },
            onSave = { updated -> viewModel.updateTask(updated) },
            onAttachFile = { id, name, mime, bytes, onUploaded ->
                viewModel.attachDriveFileToTask(id, name, mime, bytes, onUploaded)
            }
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
        AlertDialog(
            onDismissRequest = { viewModel.dismissConflictDialog() },
            title = { Text("Sheet changed externally") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This sheet changed in Google Drive since you loaded it (another tab, device, or person). How would you like to resolve it?"
                    )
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
                        Text("Reload from Drive (Discard local)")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasksQuickAddBar(
    draft: QuickAddDraft,
    autoSaveDrafts: Boolean,
    choiceLists: ChoiceLists,
    onDraftChange: (QuickAddDraft?) -> Unit,
    onSubmit: (title: String, customer: String, priority: String) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val defaultPriority = remember(choiceLists.priorities) {
        if ("Medium" in choiceLists.priorities) "Medium"
        else choiceLists.priorities.firstOrNull().orEmpty().ifBlank { "Medium" }
    }

    var text by remember { mutableStateOf(draft.text) }
    var customer by remember { mutableStateOf(draft.customer) }
    var priority by remember { mutableStateOf(draft.priority.ifBlank { defaultPriority }) }
    var showCustomerMenu by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }

    // Sync external draft restoration or clear (e.g. from Settings -> Clear all drafts)
    LaunchedEffect(draft.updatedAtMs) {
        if (draft.text != text && text.isBlank() && draft.text.isNotBlank()) {
            text = draft.text
        } else if (draft.updatedAtMs == 0L && draft.text.isBlank() && draft.customer.isBlank()) {
            text = ""
            customer = ""
            priority = defaultPriority
        }
        if (draft.customer != customer && customer.isBlank() && draft.customer.isNotBlank()) {
            customer = draft.customer
        }
        if (draft.priority.isNotBlank() && priority != draft.priority && text.isBlank()) {
            priority = draft.priority
        }
    }

    fun persistDraft(nextText: String, nextCustomer: String, nextPriority: String) {
        if (!autoSaveDrafts) return
        val next = QuickAddDraft(
            text = nextText,
            customer = nextCustomer,
            priority = nextPriority
        )
        onDraftChange(if (next.hasContent()) next else null)
    }

    val hasDraftContent = text.isNotBlank() || customer.isNotBlank()

    GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(tokens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        persistDraft(it, customer, priority)
                    },
                    placeholder = {
                        Text(
                            "Quick-add a task…",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    trailingIcon = if (hasDraftContent) {
                        {
                            IconButton(
                                onClick = {
                                    text = ""
                                    customer = ""
                                    priority = defaultPriority
                                    onDraftChange(null)
                                }
                            ) {
                                Icon(Icons.Outlined.Clear, contentDescription = "Clear quick-add draft")
                            }
                        }
                    } else null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = tokens.controlBg,
                        unfocusedContainerColor = tokens.controlBg,
                        focusedBorderColor = tokens.accent,
                        unfocusedBorderColor = tokens.borderColor
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tasks_quick_add_input")
                )

                Button(
                    onClick = {
                        val clean = text.trim()
                        if (clean.isNotEmpty()) {
                            onSubmit(clean, customer, priority)
                            text = ""
                            customer = ""
                            priority = defaultPriority
                        }
                    },
                    enabled = text.isNotBlank(),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("tasks_quick_add_submit")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add", maxLines = 1, softWrap = false)
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box {
                    GlassPebbleChip(
                        label = customer.ifEmpty { "Customer" },
                        selected = customer.isNotEmpty(),
                        onClick = { showCustomerMenu = true }
                    )
                    DropdownMenu(expanded = showCustomerMenu, onDismissRequest = { showCustomerMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("No Customer") },
                            onClick = {
                                customer = ""
                                persistDraft(text, "", priority)
                                showCustomerMenu = false
                            }
                        )
                        choiceLists.customers.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = {
                                    customer = c
                                    persistDraft(text, c, priority)
                                    showCustomerMenu = false
                                }
                            )
                        }
                    }
                }

                Box {
                    GlassPebbleChip(
                        label = priority.ifEmpty { "Medium" },
                        selected = true,
                        onClick = { showPriorityMenu = true }
                    )
                    DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
                        choiceLists.priorities.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p) },
                                onClick = {
                                    priority = p
                                    persistDraft(text, customer, p)
                                    showPriorityMenu = false
                                }
                            )
                        }
                    }
                }

                if (hasDraftContent && autoSaveDrafts) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterVertically)
                            .clip(RoundedCornerShape(999.dp))
                            .background(tokens.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "Draft saved",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.accentSoftText,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdaptiveViewModeSwitcher(
    selectedMode: TrackerViewMode,
    compact: Boolean,
    onSelectMode: (TrackerViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    GlassPebbleCapsule(
        strong = false,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackerViewMode.entries.forEach { mode ->
                val selected = mode == selectedMode
                val icon = when (mode) {
                    TrackerViewMode.LIST -> Icons.AutoMirrored.Outlined.ViewList
                    TrackerViewMode.CALENDAR -> Icons.Outlined.CalendarMonth
                    TrackerViewMode.BOARD -> Icons.Outlined.ViewKanban
                    TrackerViewMode.TIMELINE -> Icons.Outlined.Timeline
                }
                val itemShape = RoundedCornerShape(999.dp)
                val fg = if (selected) tokens.accentOnPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                val activeBrush = Brush.verticalGradient(
                    listOf(tokens.accent.copy(alpha = 0.93f), tokens.accent)
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(itemShape)
                        .then(
                            if (selected) {
                                Modifier
                                    .background(activeBrush, itemShape)
                                    .border(
                                        width = 1.dp,
                                        brush = Brush.verticalGradient(
                                            listOf(Color.White.copy(alpha = 0.36f), Color.Transparent)
                                        ),
                                        shape = itemShape
                                    )
                            } else {
                                Modifier
                            }
                        )
                        .clickable { onSelectMode(mode) }
                ) {
                    if (compact) {
                        Column(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
                            Text(
                                text = mode.label,
                                color = fg,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = mode.label,
                                color = fg,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SortMenuButton(
    currentSort: SortColumn,
    ascending: Boolean,
    onSelectSort: (SortColumn) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        GlassPebbleCapsule(
            overrideColor = tokens.controlBg,
            modifier = Modifier.size(40.dp)
        ) {
            IconButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    Icons.Outlined.SwapVert,
                    contentDescription = "Sort tasks",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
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
