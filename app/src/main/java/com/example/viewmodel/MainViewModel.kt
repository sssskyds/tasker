package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppContainer
import com.example.data.local.StoredAppPreferences
import com.example.data.remote.DriveFileEntry
import com.example.data.remote.GoogleApiException
import com.example.data.remote.OAuthSignInResult
import com.example.data.remote.SaveTasksOutcome
import com.example.model.CalendarDateFilter
import com.example.model.CalendarItemKind
import com.example.model.CalendarMode
import com.example.model.ChoiceLists
import com.example.model.ConflictSummary
import com.example.model.DriveSyncState
import com.example.model.FilterPreset
import com.example.model.MainSection
import com.example.model.NovaDocumentStats
import com.example.model.NovaLanguage
import com.example.model.NovaSettings
import com.example.model.NovaTab
import com.example.model.NovaTheme
import com.example.model.OAuthFlowMode
import com.example.model.SortColumn
import com.example.model.TaskDateUtils
import com.example.model.TaskFilters
import com.example.model.TaskItem
import com.example.model.TrackerViewMode
import com.example.model.TrashedTask
import com.example.model.VersionSnapshot
import com.example.util.FindMatch
import com.example.util.NovaEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class ToastKind { INFO, SUCCESS, ERROR }

data class ToastEvent(val message: String, val kind: ToastKind = ToastKind.INFO)

data class TaskKpis(
    val total: Int = 0,
    val done: Int = 0,
    val inProgress: Int = 0,
    val blocked: Int = 0,
    val percentDone: Int? = null,
    val overdue: Int = 0,
    val dueSoonCount: Int = 0,
    val dueSoonOverdueCount: Int = 0
)

data class NovaFindState(
    val isOpen: Boolean = false,
    val query: String = "",
    val replacement: String = "",
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val useRegex: Boolean = false,
    val matches: List<FindMatch> = emptyList(),
    val activeIndex: Int = -1
)

data class MainUiState(
    val activeSection: MainSection = MainSection.TRACKER,
    val trackerViewMode: TrackerViewMode = TrackerViewMode.CALENDAR,
    val calendarMode: CalendarMode = CalendarMode.MONTH,
    val calendarDateFilter: CalendarDateFilter = CalendarDateFilter.ALL,
    val selectedCalendarDate: String = TaskDateUtils.todayIso(),
    val trackerDarkMode: Boolean = false,
    val drive: DriveSyncState = DriveSyncState(),
    val allTasks: List<TaskItem> = emptyList(),
    val filteredTasks: List<TaskItem> = emptyList(),
    val kpis: TaskKpis = TaskKpis(),
    val filters: TaskFilters = TaskFilters(),
    val filterPresets: List<FilterPreset> = FilterPreset.BUILT_IN_PRESETS,
    val activePresetId: String = FilterPreset.ID_ALL,
    val choiceLists: ChoiceLists = ChoiceLists(),
    val selectedTaskIds: Set<String> = emptySet(),
    val trash: List<TrashedTask> = emptyList(),
    val versions: List<VersionSnapshot> = emptyList(),
    val versionsLoading: Boolean = false,
    val driveFiles: List<DriveFileEntry> = emptyList(),
    val driveFilesLoading: Boolean = false,
    val canUndoTask: Boolean = false,
    val canRedoTask: Boolean = false,
    val showConflictDialog: Boolean = false,
    val conflictSummary: ConflictSummary? = null,
    val showSetupSheet: Boolean = false,
    val showDrivePickerDialog: Boolean = false,
    val xlsxConversionPromptId: String? = null,
    val pendingEditTaskId: String? = null,
    // NovaPad state
    val novaTabs: List<NovaTab> = emptyList(),
    val activeNovaIndex: Int = 0,
    val novaSettings: NovaSettings = NovaSettings(),
    val novaPreviewOpen: Boolean = false,
    val novaZenMode: Boolean = false,
    val novaSaveLabel: String = "All changes saved",
    val novaSaving: Boolean = false,
    val novaFind: NovaFindState = NovaFindState(),
    val novaCanUndo: Boolean = false,
    val novaCanRedo: Boolean = false
) {
    val activeNovaTab: NovaTab? get() = novaTabs.getOrNull(activeNovaIndex)
    val activeNovaStats: NovaDocumentStats
        get() = NovaEngine.computeStats(activeNovaTab?.content.orEmpty())
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = AppContainer(application)
    private val repo = container.repository

    private val _toastEvents = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<ToastEvent> = _toastEvents.asSharedFlow()

    private val _activeSection = MutableStateFlow(MainSection.TRACKER)
    private val _trackerViewMode = MutableStateFlow(TrackerViewMode.CALENDAR)
    private val _calendarMode = MutableStateFlow(CalendarMode.MONTH)
    private val _calendarDateFilter = MutableStateFlow(CalendarDateFilter.ALL)
    private val _selectedCalendarDate = MutableStateFlow(TaskDateUtils.todayIso())
    private val _filters = MutableStateFlow(TaskFilters())
    private val _activePresetId = MutableStateFlow(FilterPreset.ID_ALL)
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _driveRuntime = MutableStateFlow(DriveSyncState())
    private val _versions = MutableStateFlow<List<VersionSnapshot>>(emptyList())
    private val _versionsLoading = MutableStateFlow(false)
    private val _driveFiles = MutableStateFlow<List<DriveFileEntry>>(emptyList())
    private val _driveFilesLoading = MutableStateFlow(false)
    private val _showConflictDialog = MutableStateFlow(false)
    private val _conflictSummary = MutableStateFlow<ConflictSummary?>(null)
    private val _showSetupSheet = MutableStateFlow(false)
    private val _showDrivePicker = MutableStateFlow(false)
    private val _xlsxPromptId = MutableStateFlow<String?>(null)
    private val _pendingEditTaskId = MutableStateFlow<String?>(null)
    private var signInJob: Job? = null
    private var pendingConflictBaseRows: List<List<String>> = emptyList()
    private var pendingConflictRemoteRows: List<List<String>> = emptyList()

    private val _novaTabs = MutableStateFlow<List<NovaTab>>(emptyList())
    private val _activeNovaIndex = MutableStateFlow(0)
    private val _novaPreviewOpen = MutableStateFlow(false)
    private val _novaZenMode = MutableStateFlow(false)
    private val _novaSaveLabel = MutableStateFlow("All changes saved")
    private val _novaSaving = MutableStateFlow(false)
    private val _novaFind = MutableStateFlow(NovaFindState())

    private val taskUndoStack = ArrayDeque<List<TaskItem>>()
    private val taskRedoStack = ArrayDeque<List<TaskItem>>()
    private val _canUndoRedo = MutableStateFlow(false to false)

    private val novaUndoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val novaRedoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val _novaUndoRedo = MutableStateFlow(false to false)

    private var taskAutoSaveJob: Job? = null
    private var novaAutoSaveJob: Job? = null
    private var novaDrivePushJob: Job? = null
    private var lastSnapshotMs = 0L
    private var needsSnapshot = false
    private var editRev = 0
    private var untitledSeq = 1
    private var currentPrefs = StoredAppPreferences()

    private val baseDataFlow = combine(
        repo.tasksFlow,
        repo.trashFlow,
        repo.snapshotsFlow,
        repo.preferencesFlow
    ) { tasks, trash, localSnaps, prefs ->
        BaseData(tasks, trash, localSnaps, prefs)
    }

    private val calendarUiFlow = combine(
        _calendarMode,
        _calendarDateFilter,
        _selectedCalendarDate,
        _activePresetId
    ) { calMode, calFilter, calDate, presetId ->
        CalendarUiMeta(calMode, calFilter, calDate, presetId)
    }

    private val trackerUiFlow = combine(
        _activeSection,
        _trackerViewMode,
        _filters,
        _selectedIds,
        _driveRuntime,
        _canUndoRedo,
        _pendingEditTaskId,
        calendarUiFlow
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val cal = arr[7] as CalendarUiMeta
        @Suppress("UNCHECKED_CAST")
        TrackerUiMeta(
            section = arr[0] as MainSection,
            viewMode = arr[1] as TrackerViewMode,
            filters = arr[2] as TaskFilters,
            selectedIds = arr[3] as Set<String>,
            drive = arr[4] as DriveSyncState,
            undoRedo = arr[5] as Pair<Boolean, Boolean>,
            pendingEditTaskId = arr[6] as String?,
            calendarMode = cal.mode,
            calendarDateFilter = cal.dateFilter,
            selectedCalendarDate = cal.selectedDate,
            activePresetId = cal.activePresetId
        )
    }

    private val dialogsFlow = combine(
        _versions,
        _versionsLoading,
        _driveFiles,
        _driveFilesLoading,
        _showConflictDialog,
        _conflictSummary,
        _showSetupSheet,
        _showDrivePicker,
        _xlsxPromptId
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        DialogStates(
            versions = arr[0] as List<VersionSnapshot>,
            versionsLoading = arr[1] as Boolean,
            driveFiles = arr[2] as List<DriveFileEntry>,
            driveFilesLoading = arr[3] as Boolean,
            showConflict = arr[4] as Boolean,
            conflictSummary = arr[5] as ConflictSummary?,
            showSetup = arr[6] as Boolean,
            showPicker = arr[7] as Boolean,
            xlsxId = arr[8] as String?
        )
    }

    private val novaUiFlow = combine(
        _novaTabs,
        _activeNovaIndex,
        _novaPreviewOpen,
        _novaZenMode,
        _novaSaveLabel,
        _novaSaving,
        _novaFind,
        _novaUndoRedo
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        NovaUiBundle(
            tabs = arr[0] as List<NovaTab>,
            activeIndex = arr[1] as Int,
            previewOpen = arr[2] as Boolean,
            zenMode = arr[3] as Boolean,
            saveLabel = arr[4] as String,
            saving = arr[5] as Boolean,
            find = arr[6] as NovaFindState,
            undoRedo = arr[7] as Pair<Boolean, Boolean>
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseDataFlow,
        trackerUiFlow,
        dialogsFlow,
        novaUiFlow
    ) { base, meta, dialogs, nova ->
        currentPrefs = base.prefs
        val filtered = filterAndSortTasks(base.tasks, meta.filters)
        val kpis = computeKpis(base.tasks)
        val mergedVersions = if (meta.drive.isSignedIn && meta.drive.sheetId.isNotBlank() && dialogs.versions.isNotEmpty()) {
            dialogs.versions
        } else {
            base.localSnapshots
        }
        val effectiveDrive = meta.drive.copy(
            clientId = base.prefs.oauthClientId,
            clientSecret = base.prefs.oauthClientSecret,
            oauthFlowMode = base.prefs.oauthFlowMode,
            userEmail = meta.drive.userEmail.ifBlank { base.prefs.signedInEmail },
            sheetId = meta.drive.sheetId.ifBlank { base.prefs.connectedSheetId },
            sheetTitle = meta.drive.sheetTitle.ifBlank { base.prefs.connectedSheetTitle },
            taskTabTitle = meta.drive.taskTabTitle.ifBlank { base.prefs.connectedTaskTabTitle },
            isSignedOutExplicitly = base.prefs.signedOutExplicitly
        )
        MainUiState(
            activeSection = meta.section,
            trackerViewMode = meta.viewMode,
            calendarMode = meta.calendarMode,
            calendarDateFilter = meta.calendarDateFilter,
            selectedCalendarDate = meta.selectedCalendarDate,
            trackerDarkMode = base.prefs.trackerDarkMode,
            drive = effectiveDrive,
            allTasks = base.tasks,
            filteredTasks = filtered,
            kpis = kpis,
            filters = meta.filters,
            filterPresets = FilterPreset.BUILT_IN_PRESETS + base.prefs.filterPresets,
            activePresetId = meta.activePresetId,
            choiceLists = base.prefs.choiceLists,
            selectedTaskIds = meta.selectedIds,
            trash = base.trash,
            versions = mergedVersions,
            versionsLoading = dialogs.versionsLoading,
            driveFiles = dialogs.driveFiles,
            driveFilesLoading = dialogs.driveFilesLoading,
            canUndoTask = meta.undoRedo.first,
            canRedoTask = meta.undoRedo.second,
            showConflictDialog = dialogs.showConflict,
            conflictSummary = dialogs.conflictSummary,
            showSetupSheet = dialogs.showSetup,
            showDrivePickerDialog = dialogs.showPicker,
            xlsxConversionPromptId = dialogs.xlsxId,
            pendingEditTaskId = meta.pendingEditTaskId,
            novaTabs = nova.tabs,
            activeNovaIndex = nova.activeIndex.coerceIn(0, (nova.tabs.size - 1).coerceAtLeast(0)),
            novaSettings = base.prefs.novaSettings,
            novaPreviewOpen = nova.previewOpen,
            novaZenMode = nova.zenMode,
            novaSaveLabel = nova.saveLabel,
            novaSaving = nova.saving,
            novaFind = nova.find,
            novaCanUndo = nova.undoRedo.first,
            novaCanRedo = nova.undoRedo.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            currentPrefs = prefs
            val tabs = repo.ensureDefaultNovaTabIfEmpty()
            _novaTabs.value = tabs
            _activeNovaIndex.value = prefs.novaActiveTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            untitledSeq = prefs.novaUntitledSeq
            refreshNovaUndoRedoState()
            restoreSavedGoogleSession(prefs)
        }
    }

    private suspend fun restoreSavedGoogleSession(prefs: StoredAppPreferences) {
        if (prefs.signedOutExplicitly || prefs.oauthClientId.isBlank() || !repo.oauth.hasSavedRefreshToken()) {
            return
        }
        val refreshed = repo.oauth.refreshAccessTokenIfPossible(prefs.oauthClientId, prefs.oauthClientSecret)
        if (!refreshed) return
        val email = repo.oauth.fetchUserEmail().ifBlank { prefs.signedInEmail }
        if (email.isNotBlank() && email != prefs.signedInEmail) {
            repo.prefs.saveSignedInEmail(email)
        }
        _driveRuntime.update {
            it.copy(
                isSignedIn = true,
                sessionExpired = false,
                isSignedOutExplicitly = false,
                userEmail = email
            )
        }
        if (prefs.connectedSheetId.isNotBlank()) {
            connectSheetByIdOrUrl(prefs.connectedSheetId, silent = true)
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val prefs = currentPrefs
            if (prefs.signedOutExplicitly || prefs.oauthClientId.isBlank()) return@launch
            if (!repo.oauth.hasValidToken() && repo.oauth.hasSavedRefreshToken()) {
                val refreshed = repo.oauth.refreshAccessTokenIfPossible(prefs.oauthClientId, prefs.oauthClientSecret)
                if (refreshed) {
                    _driveRuntime.update {
                        it.copy(isSignedIn = true, sessionExpired = false)
                    }
                }
            }
        }
    }

    private fun emitToast(message: String, kind: ToastKind = ToastKind.INFO) {
        _toastEvents.tryEmit(ToastEvent(message, kind))
    }

    fun switchSection(section: MainSection) {
        _activeSection.value = section
    }

    fun toggleTrackerDarkMode() {
        viewModelScope.launch {
            repo.prefs.setTrackerDarkMode(!currentPrefs.trackerDarkMode)
        }
    }

    // =========================================================================
    // TASK TRACKER LOGIC
    // =========================================================================

    private fun computeKpis(tasks: List<TaskItem>): TaskKpis {
        val total = tasks.size
        val done = tasks.count { TaskDateUtils.isDoneStatus(it.status) }
        val prog = tasks.count { TaskDateUtils.isInProgressStatus(it.status) }
        val blocked = tasks.count { TaskDateUtils.isBlockedStatus(it.status) }
        val over = tasks.count { TaskDateUtils.isOverdue(it) }
        val dueSoon = tasks.filter { TaskDateUtils.isDueSoon(it) }
        val dueOver = dueSoon.count { TaskDateUtils.isOverdue(it) }
        val pct = if (total > 0) ((done.toDouble() / total) * 100.0).toInt() else null
        return TaskKpis(total, done, prog, blocked, pct, over, dueSoon.size, dueOver)
    }

    private fun filterAndSortTasks(tasks: List<TaskItem>, f: TaskFilters): List<TaskItem> {
        val q = f.search.trim().lowercase()
        val filtered = tasks.filter { t ->
            val d = TaskDateUtils.normalizeIso(t.date)
            if (f.status.isNotEmpty() && t.status != f.status) return@filter false
            if (f.customer.isNotEmpty() && t.customer != f.customer) return@filter false
            if (f.ic.isNotEmpty() && t.ic != f.ic) return@filter false
            if (f.priority.isNotEmpty() && t.priority != f.priority) return@filter false
            if (f.fromDate.isNotEmpty() && (d.isEmpty() || d < f.fromDate)) return@filter false
            if (f.toDate.isNotEmpty() && (d.isEmpty() || d > f.toDate)) return@filter false
            if (f.dueSoonOnly && !TaskDateUtils.isDueSoon(t)) return@filter false
            if (f.openOnly && TaskDateUtils.isDoneStatus(t.status)) return@filter false
            if (f.overdueOnly && !TaskDateUtils.isOverdue(t)) return@filter false
            if (q.isNotEmpty()) {
                val hay = listOf(
                    t.date, t.status, t.customer, t.project, t.ic,
                    t.description, t.deliverables, t.priority, t.followUp
                ).joinToString(" ").lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }

        val dir = if (f.sortAscending) 1 else -1
        return filtered.sortedWith { a, b ->
            val av = sortKeyValue(a, f.sortColumn)
            val bv = sortKeyValue(b, f.sortColumn)
            when {
                av.isEmpty() && bv.isEmpty() -> 0
                av.isEmpty() -> 1
                bv.isEmpty() -> -1
                else -> dir * av.compareTo(bv, ignoreCase = true)
            }
        }
    }

    private fun sortKeyValue(t: TaskItem, col: SortColumn): String = when (col) {
        SortColumn.Date -> TaskDateUtils.normalizeIso(t.date)
        SortColumn.Status -> t.status
        SortColumn.Customer -> t.customer
        SortColumn.Project -> t.project
        SortColumn.IC -> t.ic
        SortColumn.Description -> t.description
        SortColumn.Deliverables -> t.deliverables
        SortColumn.Priority -> t.priority
        SortColumn.FollowUp -> TaskDateUtils.normalizeIso(t.followUp)
    }

    fun updateFilters(transform: (TaskFilters) -> TaskFilters) {
        _activePresetId.value = ""
        _filters.update(transform)
    }

    fun clearFilters() {
        _activePresetId.value = FilterPreset.ID_ALL
        _filters.value = TaskFilters(
            sortColumn = _filters.value.sortColumn,
            sortAscending = _filters.value.sortAscending
        )
    }

    fun toggleDueSoonOnly() {
        _activePresetId.value = ""
        _filters.update { it.copy(dueSoonOnly = !it.dueSoonOnly) }
    }

    fun toggleOpenOnly() {
        _activePresetId.value = ""
        _filters.update { it.copy(openOnly = !it.openOnly) }
    }

    fun toggleOverdueOnly() {
        _activePresetId.value = ""
        _filters.update { it.copy(overdueOnly = !it.overdueOnly) }
    }

    fun setSort(col: SortColumn) {
        _filters.update { cur ->
            if (cur.sortColumn == col) cur.copy(sortAscending = !cur.sortAscending)
            else cur.copy(sortColumn = col, sortAscending = true)
        }
    }

    private fun pushTaskUndo(snapshot: List<TaskItem>) {
        if (taskUndoStack.lastOrNull() == snapshot) return
        taskUndoStack.addLast(snapshot)
        if (taskUndoStack.size > 50) taskUndoStack.removeFirst()
        taskRedoStack.clear()
        _canUndoRedo.value = taskUndoStack.isNotEmpty() to taskRedoStack.isNotEmpty()
    }

    fun undoTasks() {
        if (taskUndoStack.isEmpty()) {
            emitToast("Nothing to undo", ToastKind.INFO)
            return
        }
        val current = uiState.value.allTasks
        taskRedoStack.addLast(current)
        val prev = taskUndoStack.removeLast()
        _canUndoRedo.value = taskUndoStack.isNotEmpty() to taskRedoStack.isNotEmpty()
        _selectedIds.value = emptySet()
        commitTasksChange(prev)
        emitToast("Undone", ToastKind.SUCCESS)
    }

    fun redoTasks() {
        if (taskRedoStack.isEmpty()) {
            emitToast("Nothing to redo", ToastKind.INFO)
            return
        }
        val current = uiState.value.allTasks
        taskUndoStack.addLast(current)
        val next = taskRedoStack.removeLast()
        _canUndoRedo.value = taskUndoStack.isNotEmpty() to taskRedoStack.isNotEmpty()
        _selectedIds.value = emptySet()
        commitTasksChange(next)
        emitToast("Redone", ToastKind.SUCCESS)
    }

    fun setTrackerViewMode(mode: TrackerViewMode) {
        _trackerViewMode.value = mode
    }

    fun setCalendarMode(mode: CalendarMode) {
        _calendarMode.value = mode
    }

    fun setCalendarDateFilter(filter: CalendarDateFilter) {
        _calendarDateFilter.value = filter
    }

    fun selectCalendarDate(iso: String) {
        val norm = TaskDateUtils.normalizeIso(iso)
        if (norm.isNotEmpty()) _selectedCalendarDate.value = norm
    }

    fun openDayInCalendar(iso: String) {
        val norm = TaskDateUtils.normalizeIso(iso)
        if (norm.isNotEmpty()) _selectedCalendarDate.value = norm
        _calendarMode.value = CalendarMode.DAY
    }

    fun navigateCalendarPeriod(delta: Int) {
        _selectedCalendarDate.update { cur ->
            TaskDateUtils.shiftCalendarAnchor(cur, _calendarMode.value, delta)
        }
    }

    fun jumpCalendarToToday() {
        _selectedCalendarDate.value = TaskDateUtils.todayIso()
    }

    fun openTaskInTable(taskId: String) {
        _trackerViewMode.value = TrackerViewMode.LIST
        _pendingEditTaskId.value = taskId
    }

    fun addQuickPlanForDate(
        dateIso: String,
        title: String,
        customer: String,
        priority: String
    ): TaskItem? {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) {
            emitToast("Enter a plan title to schedule it on this day", ToastKind.ERROR)
            return null
        }
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val plannedStatus = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty()
        val effectiveDate = TaskDateUtils.normalizeIso(dateIso).ifEmpty { TaskDateUtils.todayIso() }
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = effectiveDate,
            followUp = effectiveDate,
            status = plannedStatus,
            customer = customer.trim(),
            project = cleanTitle,
            priority = priority.ifBlank { if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty() },
            sortOrder = current.size
        )
        commitTasksChange(current + newTask)
        emitToast("Plan scheduled for $effectiveDate", ToastKind.SUCCESS)
        return newTask
    }

    fun addTaskForDate(dateIso: String): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val plannedStatus = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty()
        val effectiveDate = TaskDateUtils.normalizeIso(dateIso).ifEmpty { TaskDateUtils.todayIso() }
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = effectiveDate,
            followUp = effectiveDate,
            status = plannedStatus,
            priority = if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty(),
            sortOrder = current.size
        )
        commitTasksChange(current + newTask)
        return newTask
    }

    fun rescheduleCalendarItem(task: TaskItem, kind: CalendarItemKind, newDateIso: String) {
        val norm = TaskDateUtils.normalizeIso(newDateIso)
        if (norm.isEmpty()) return
        val updated = when (kind) {
            CalendarItemKind.PLAN -> task.copy(date = norm)
            CalendarItemKind.FOLLOWUP -> task.copy(followUp = norm)
            CalendarItemKind.BOTH -> task.copy(date = norm, followUp = norm)
        }
        updateTask(updated)
        emitToast("Rescheduled to $norm", ToastKind.INFO)
    }

    fun consumePendingEditTask() {
        _pendingEditTaskId.value = null
    }

    fun saveCurrentFilterPreset(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) {
            emitToast("Enter a preset name", ToastKind.ERROR)
            return
        }
        val f = _filters.value
        val preset = FilterPreset(
            name = clean,
            search = f.search,
            status = f.status,
            customer = f.customer,
            ic = f.ic,
            priority = f.priority,
            fromDate = f.fromDate,
            toDate = f.toDate,
            dueSoonOnly = f.dueSoonOnly,
            openOnly = f.openOnly,
            overdueOnly = f.overdueOnly,
            builtIn = false
        )
        viewModelScope.launch {
            val updated = currentPrefs.filterPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + preset
            repo.prefs.saveFilterPresets(updated)
            _activePresetId.value = preset.id
            emitToast("Saved filter preset \"$clean\"", ToastKind.SUCCESS)
        }
    }

    fun applyFilterPreset(preset: FilterPreset) {
        _activePresetId.value = preset.id
        _filters.update { cur ->
            cur.copy(
                search = preset.search,
                status = preset.status,
                customer = preset.customer,
                ic = preset.ic,
                priority = preset.priority,
                fromDate = preset.fromDate,
                toDate = preset.toDate,
                dueSoonOnly = preset.dueSoonOnly,
                openOnly = preset.openOnly,
                overdueOnly = preset.overdueOnly
            )
        }
    }

    fun deleteFilterPreset(presetId: String) {
        if (FilterPreset.BUILT_IN_PRESETS.any { it.id == presetId }) return
        viewModelScope.launch {
            val updated = currentPrefs.filterPresets.filterNot { it.id == presetId }
            repo.prefs.saveFilterPresets(updated)
            if (_activePresetId.value == presetId) _activePresetId.value = ""
            emitToast("Filter preset removed", ToastKind.INFO)
        }
    }

    fun addTask(): TaskItem = addTaskWithStatus(
        status = if ("Planned" in currentPrefs.choiceLists.statuses) "Planned" else currentPrefs.choiceLists.statuses.firstOrNull().orEmpty()
    )

    fun addTaskWithStatus(status: String): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = TaskDateUtils.todayIso(),
            status = status.ifBlank { lists.statuses.firstOrNull().orEmpty() },
            priority = if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty(),
            sortOrder = current.size
        )
        clearFilters()
        commitTasksChange(current + newTask)
        return newTask
    }

    fun createTaskFromNovaNote(title: String, body: String): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = TaskDateUtils.todayIso(),
            status = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty(),
            project = title.trim(),
            description = body.trim(),
            priority = if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty(),
            sortOrder = current.size
        )
        clearFilters()
        commitTasksChange(current + newTask)
        _activeSection.value = MainSection.TRACKER
        _pendingEditTaskId.value = newTask.id
        emitToast("Task created from NovaPad note", ToastKind.SUCCESS)
        return newTask
    }

    fun markTaskDone(task: TaskItem) {
        val lists = currentPrefs.choiceLists
        val doneStatus = lists.statuses.firstOrNull { TaskDateUtils.isDoneStatus(it) } ?: "Done"
        updateTask(task.copy(status = doneStatus))
        emitToast("Marked Done", ToastKind.SUCCESS)
    }

    fun rescheduleFollowUp(task: TaskItem, newFollowUpIso: String) {
        updateTask(task.copy(followUp = newFollowUpIso))
        emitToast("Follow-up moved to $newFollowUpIso", ToastKind.INFO)
    }

    fun updateTask(updated: TaskItem, recordUndo: Boolean = true) {
        val current = uiState.value.allTasks
        if (recordUndo) pushTaskUndo(current)
        val next = current.map { if (it.id == updated.id) updated else it }
        commitTasksChange(next)
    }

    fun completeAndRepeatWeekly(task: TaskItem) {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val doneStatus = lists.statuses.firstOrNull { TaskDateUtils.isDoneStatus(it) } ?: "Done"
        val plannedStatus = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty()
        val baseDate = TaskDateUtils.normalizeIso(task.followUp)
            .ifEmpty { TaskDateUtils.normalizeIso(task.date) }
            .ifEmpty { TaskDateUtils.todayIso() }

        val updatedList = current.map {
            if (it.id == task.id) it.copy(status = doneStatus) else it
        } + task.copy(
            id = UUID.randomUUID().toString(),
            date = TaskDateUtils.todayIso(),
            status = plannedStatus,
            followUp = TaskDateUtils.addDaysIso(baseDate, 7),
            sortOrder = current.size
        )
        commitTasksChange(updatedList)
        emitToast("Original marked Done — weekly repeat created", ToastKind.SUCCESS)
    }

    fun deleteTaskToTrash(task: TaskItem) {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val next = current.filterNot { it.id == task.id }
        needsSnapshot = true
        viewModelScope.launch {
            repo.moveToTrash(listOf(task), Instant.now().toString())
        }
        _selectedIds.update { it - task.id }
        commitTasksChange(next)
        emitToast("Moved to Trash — restore from Trash or Undo", ToastKind.SUCCESS)
    }

    fun toggleSelectTask(taskId: String) {
        _selectedIds.update { set ->
            if (taskId in set) set - taskId else set + taskId
        }
    }

    fun toggleSelectAllFiltered() {
        val visibleIds = uiState.value.filteredTasks.map { it.id }.toSet()
        if (visibleIds.isEmpty()) return
        _selectedIds.update { current ->
            if (visibleIds.all { it in current }) current - visibleIds else current + visibleIds
        }
    }

    fun deleteSelectedToTrash() {
        val sel = _selectedIds.value
        if (sel.isEmpty()) {
            emitToast("Select at least one task first", ToastKind.ERROR)
            return
        }
        val current = uiState.value.allTasks
        val toTrash = current.filter { it.id in sel }
        if (toTrash.isEmpty()) return
        pushTaskUndo(current)
        needsSnapshot = true
        viewModelScope.launch {
            repo.moveToTrash(toTrash, Instant.now().toString())
        }
        _selectedIds.value = emptySet()
        commitTasksChange(current.filterNot { it.id in sel })
        emitToast("${toTrash.size} task(s) moved to Trash", ToastKind.SUCCESS)
    }

    fun duplicateSelected() {
        val sel = _selectedIds.value
        if (sel.isEmpty()) {
            emitToast("Select at least one task first", ToastKind.ERROR)
            return
        }
        val current = uiState.value.allTasks
        val toDup = current.filter { it.id in sel }
        if (toDup.isEmpty()) return
        pushTaskUndo(current)
        val copies = toDup.mapIndexed { idx, t ->
            t.copy(id = UUID.randomUUID().toString(), sortOrder = current.size + idx)
        }
        _selectedIds.value = emptySet()
        commitTasksChange(current + copies)
        emitToast("${copies.size} task(s) duplicated", ToastKind.SUCCESS)
    }

    fun restoreFromTrash(item: TrashedTask) {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        viewModelScope.launch {
            repo.removeTrashItem(item.id)
        }
        commitTasksChange(current + item.task.copy(id = UUID.randomUUID().toString()))
        emitToast("Task restored", ToastKind.SUCCESS)
    }

    fun deleteTrashPermanently(item: TrashedTask) {
        viewModelScope.launch {
            repo.removeTrashItem(item.id)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repo.emptyTrash()
            emitToast("Trash emptied", ToastKind.SUCCESS)
        }
    }

    private fun commitTasksChange(tasks: List<TaskItem>) {
        editRev++
        viewModelScope.launch {
            repo.saveTasksLocally(tasks)
        }
        _driveRuntime.update {
            it.copy(
                isDirty = true,
                syncLabel = if (it.isSignedIn && it.sheetId.isNotBlank()) "Unsaved changes" else "Saved locally"
            )
        }
        if (repo.oauth.accessToken != null && currentPrefs.connectedSheetId.isNotBlank()) {
            taskAutoSaveJob?.cancel()
            taskAutoSaveJob = viewModelScope.launch {
                delay(1000L)
                saveToDrive(manual = false)
            }
        }
    }

    fun applyChoiceListsLocally(lists: ChoiceLists, showToast: Boolean = true) {
        viewModelScope.launch {
            repo.prefs.saveChoiceLists(lists)
            if (showToast) emitToast("Choice lists updated locally", ToastKind.SUCCESS)
        }
    }

    fun saveChoiceListsToDrive(lists: ChoiceLists) {
        viewModelScope.launch {
            repo.prefs.saveChoiceLists(lists)
            val sheetId = currentPrefs.connectedSheetId
            if (repo.oauth.accessToken == null || sheetId.isBlank()) {
                emitToast("Saved locally — sign in & connect a sheet to sync Lists tab", ToastKind.INFO)
                return@launch
            }
            runCatching {
                repo.drive.saveChoiceLists(sheetId, lists, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess {
                emitToast("Choice lists saved to the sheet's Lists tab", ToastKind.SUCCESS)
            }.onFailure { err ->
                emitToast("Could not save lists: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun loadDemoData() {
        viewModelScope.launch {
            val (demoTasks, demoLists) = repo.demoSampleTasks()
            pushTaskUndo(uiState.value.allTasks)
            repo.saveTasksLocally(demoTasks)
            repo.prefs.saveChoiceLists(demoLists)
            repo.createLocalSnapshot(demoTasks, "Local ")
            _driveRuntime.update {
                it.copy(
                    sheetTitle = "Demo workspace (offline)",
                    taskTabTitle = "Task Log",
                    isDirty = false,
                    syncLabel = "Demo loaded"
                )
            }
            emitToast("Demo tasks loaded — edit freely offline or connect Drive anytime", ToastKind.SUCCESS)
        }
    }

    fun buildFilteredCsv(): String {
        val cols = listOf("Date", "Status", "Customer", "Project", "IC", "Description", "Deliverables", "Priority", "FollowUp")
        val header = cols.joinToString(",")
        val body = uiState.value.filteredTasks.joinToString("\n") { t ->
            listOf(
                t.date, t.status, t.customer, t.project, t.ic,
                t.description, t.deliverables, t.priority, t.followUp
            ).joinToString(",") { TaskDateUtils.escapeCsvCell(it) }
        }
        return "${TaskDateUtils.UTF8_BOM}$header\n$body"
    }

    // =========================================================================
    // GOOGLE OAUTH & DRIVE / SHEETS SYNC
    // =========================================================================

    fun openSetupSheet(open: Boolean) {
        _showSetupSheet.value = open
    }

    fun saveOAuthConfig(clientId: String, clientSecret: String, mode: OAuthFlowMode) {
        val cleanId = clientId.trim()
        if (cleanId.isEmpty() || !cleanId.endsWith(".apps.googleusercontent.com")) {
            emitToast("Client ID must end with .apps.googleusercontent.com", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            repo.prefs.saveOAuthConfig(cleanId, clientSecret.trim(), mode)
            emitToast("OAuth configuration saved", ToastKind.SUCCESS)
        }
    }

    fun saveOAuthClientId(clientId: String) {
        saveOAuthConfig(clientId, currentPrefs.oauthClientSecret, currentPrefs.oauthFlowMode)
    }

    fun launchGoogleSignIn(
        context: Context,
        overrideClientId: String? = null,
        overrideClientSecret: String? = null,
        overrideMode: OAuthFlowMode? = null
    ) {
        val clientId = (overrideClientId ?: currentPrefs.oauthClientId).trim()
        val clientSecret = (overrideClientSecret ?: currentPrefs.oauthClientSecret).trim()
        val mode = overrideMode ?: currentPrefs.oauthFlowMode

        if (clientId.isBlank() || !clientId.endsWith(".apps.googleusercontent.com")) {
            _showSetupSheet.value = true
            emitToast("Enter a valid Google OAuth Client ID (.apps.googleusercontent.com)", ToastKind.ERROR)
            return
        }

        viewModelScope.launch {
            repo.prefs.saveOAuthConfig(clientId, clientSecret, mode)
            repo.prefs.setSignedOutExplicitly(false)
        }

        if (mode == OAuthFlowMode.LOOPBACK_LOCALHOST) {
            signInJob?.cancel()
            signInJob = viewModelScope.launch {
                _driveRuntime.update { it.copy(isSigningIn = true) }
                val result = repo.oauth.signInWithLoopback(context, clientId, clientSecret)
                _driveRuntime.update { it.copy(isSigningIn = false) }
                result
                    .onSuccess { res -> onSignInSuccess(res) }
                    .onFailure { err -> emitToast(err.message ?: "Google sign-in failed", ToastKind.ERROR) }
            }
        } else {
            runCatching {
                _driveRuntime.update { it.copy(isSigningIn = true) }
                repo.oauth.launchOAuthSignIn(context, clientId, clientSecret)
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSigningIn = false) }
                emitToast("Could not open browser for sign-in: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun cancelSignIn() {
        signInJob?.cancel()
        signInJob = null
        repo.oauth.cancelPendingLoopback()
        _driveRuntime.update { it.copy(isSigningIn = false) }
    }

    private suspend fun onSignInSuccess(result: OAuthSignInResult) {
        repo.prefs.setSignedOutExplicitly(false)
        if (result.email.isNotBlank()) {
            repo.prefs.saveSignedInEmail(result.email)
        }
        _driveRuntime.update {
            it.copy(
                isSignedIn = true,
                isSigningIn = false,
                sessionExpired = false,
                isSignedOutExplicitly = false,
                userEmail = result.email.ifBlank { it.userEmail }
            )
        }
        val who = if (result.email.isNotBlank()) " as ${result.email}" else ""
        emitToast("Signed in to Google$who", ToastKind.SUCCESS)
        val savedId = currentPrefs.connectedSheetId
        if (savedId.isNotBlank()) {
            connectSheetByIdOrUrl(savedId)
        } else {
            _showDrivePicker.value = true
            loadDriveSpreadsheets()
        }
    }

    fun applyManualBearerToken(token: String) {
        val clean = token.trim()
        if (clean.isEmpty()) {
            emitToast("Paste an OAuth access token", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            repo.oauth.setManualAccessToken(clean)
            val email = repo.oauth.fetchUserEmail()
            onSignInSuccess(OAuthSignInResult(accessToken = clean, email = email))
        }
    }

    fun handleOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            val result = repo.oauth.handleRedirectUri(uri)
            _driveRuntime.update { it.copy(isSigningIn = false) }
            result
                .onSuccess { res -> onSignInSuccess(res) }
                .onFailure { err -> emitToast(err.message ?: "Google sign-in failed", ToastKind.ERROR) }
        }
    }

    fun signOutGoogle() {
        cancelSignIn()
        viewModelScope.launch {
            repo.oauth.signOut()
            repo.prefs.setSignedOutExplicitly(true)
            repo.prefs.saveSignedInEmail("")
            _driveRuntime.update {
                it.copy(
                    isSignedIn = false,
                    isSigningIn = false,
                    sessionExpired = false,
                    isSignedOutExplicitly = true,
                    userEmail = ""
                )
            }
            emitToast("Signed out — auto-sync paused until you sign in again", ToastKind.INFO)
        }
    }

    fun openDrivePicker() {
        if (repo.oauth.accessToken == null) {
            emitToast("Sign in with Google first", ToastKind.ERROR)
            return
        }
        _showDrivePicker.value = true
        loadDriveSpreadsheets()
    }

    fun closeDrivePicker() {
        _showDrivePicker.value = false
    }

    fun loadDriveSpreadsheets() {
        viewModelScope.launch {
            _driveFilesLoading.value = true
            runCatching {
                repo.drive.listDriveSpreadsheets(currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess { files ->
                _driveFiles.value = files
            }.onFailure { err ->
                if ((err as? GoogleApiException)?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                }
                emitToast("Could not list Drive sheets: ${err.message}", ToastKind.ERROR)
            }
            _driveFilesLoading.value = false
        }
    }

    fun createNewTrackerSheetInDrive(title: String = "Daily Task Tracker") {
        if (repo.oauth.accessToken == null) {
            emitToast("Sign in with Google first", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Creating sheet…") }
            runCatching {
                repo.drive.createNewTrackerSheet(
                    title = title,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { res ->
                repo.prefs.saveConnectedSheet(res.sheetId, res.title, res.taskTabTitle)
                repo.prefs.saveLastSheetValuesJson("[]")
                _driveRuntime.update {
                    it.copy(
                        sheetId = res.sheetId,
                        sheetTitle = res.title,
                        taskTabTitle = res.taskTabTitle,
                        taskSheetId = res.taskSheetId,
                        isSyncing = false,
                        isDirty = false,
                        syncLabel = "Created & connected"
                    )
                }
                _showDrivePicker.value = false
                _showSetupSheet.value = false
                emitToast("Created & connected: ${res.title}", ToastKind.SUCCESS)
                if (uiState.value.allTasks.isNotEmpty()) {
                    saveToDrive(manual = false, forceOverwrite = true)
                }
                scheduleNovaDrivePush(_novaTabs.value)
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "") }
                if ((err as? GoogleApiException)?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                }
                emitToast("Could not create sheet: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun connectSheetByIdOrUrl(input: String, silent: Boolean = false) {
        val sheetId = repo.drive.extractSpreadsheetId(input)
        if (sheetId == null) {
            if (!silent) emitToast("Paste a valid Google Sheets link or spreadsheet ID", ToastKind.ERROR)
            return
        }
        if (repo.oauth.accessToken == null) {
            if (!silent) emitToast("Sign in with Google first", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Connecting…") }
            runCatching {
                val res = repo.drive.connectSheet(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                val lists = repo.drive.loadChoiceLists(res.sheetId, res.allTabs, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                val (tasks, rawValuesJson) = repo.drive.loadTaskRows(res.sheetId, res.taskTabTitle, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                Triple(res, lists, tasks to rawValuesJson)
            }.onSuccess { (res, loadedLists, tasksPair) ->
                val (tasks, rawJson) = tasksPair
                val mergedLists = mergeAutoDiscoveredLists(loadedLists ?: ChoiceLists(), tasks)
                repo.prefs.saveConnectedSheet(res.sheetId, res.title, res.taskTabTitle)
                repo.prefs.saveChoiceLists(mergedLists)
                repo.prefs.saveLastSheetValuesJson(rawJson)
                repo.saveTasksLocally(tasks)
                _driveRuntime.update {
                    it.copy(
                        sheetId = res.sheetId,
                        sheetTitle = res.title,
                        taskTabTitle = res.taskTabTitle,
                        taskSheetId = res.taskSheetId,
                        isSyncing = false,
                        isDirty = false,
                        syncLabel = "Connected"
                    )
                }
                _showDrivePicker.value = false
                _showSetupSheet.value = false
                if (!silent) emitToast("Connected: ${res.title}", ToastKind.SUCCESS)
                pullNovaNotesFromDriveIfPristine(res.sheetId)
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "") }
                val msg = err.message.orEmpty()
                if (Regex("not supported for this document|Office file", RegexOption.IGNORE_CASE).containsMatchIn(msg)) {
                    _xlsxPromptId.value = sheetId
                } else {
                    if ((err as? GoogleApiException)?.httpCode == 401) {
                        _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                    }
                    if (!silent) emitToast("Could not open sheet: $msg", ToastKind.ERROR)
                }
            }
        }
    }

    fun confirmConvertXlsx() {
        val fileId = _xlsxPromptId.value ?: return
        _xlsxPromptId.value = null
        viewModelScope.launch {
            emitToast("Converting to Google Sheets format…", ToastKind.INFO)
            runCatching {
                repo.drive.convertXlsxToGoogleSheets(fileId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess { newId ->
                emitToast("Converted — connecting to new Google Sheet", ToastKind.SUCCESS)
                connectSheetByIdOrUrl(newId)
            }.onFailure { err ->
                emitToast("Automatic conversion failed: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun dismissXlsxPrompt() {
        _xlsxPromptId.value = null
    }

    private fun mergeAutoDiscoveredLists(base: ChoiceLists, tasks: List<TaskItem>): ChoiceLists {
        val seenCustomers = tasks.map { it.customer.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        val seenIcs = tasks.map { it.ic.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        return base.copy(
            customers = (base.customers + seenCustomers).distinct(),
            ics = (base.ics + seenIcs).distinct()
        )
    }

    fun refreshFromDrive() {
        val sheetId = currentPrefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null) {
            emitToast("Sign in and connect a sheet first", ToastKind.ERROR)
            return
        }
        connectSheetByIdOrUrl(sheetId)
    }

    fun saveToDrive(manual: Boolean, forceOverwrite: Boolean = false) {
        viewModelScope.launch {
            val tasks = uiState.value.allTasks
            if (manual) {
                repo.createLocalSnapshot(tasks, "Local ")
            }
            val sheetId = currentPrefs.connectedSheetId
            if (repo.oauth.accessToken == null || sheetId.isBlank()) {
                if (manual) emitToast("Saved locally (connect Google Drive to sync to Sheets)", ToastKind.SUCCESS)
                _driveRuntime.update { it.copy(isDirty = false, syncLabel = "Saved locally") }
                return@launch
            }

            val r0 = editRev
            _driveRuntime.update {
                it.copy(isSyncing = true, syncLabel = if (manual) "Saving…" else "Auto-saving…")
            }
            val createSnap = manual ||
                (System.currentTimeMillis() - lastSnapshotMs > 180_000L) ||
                needsSnapshot

            runCatching {
                repo.drive.saveTasksSafe(
                    sheetId = sheetId,
                    taskTabTitle = currentPrefs.connectedTaskTabTitle,
                    taskSheetId = _driveRuntime.value.taskSheetId,
                    tasks = tasks,
                    lastSheetValuesJson = currentPrefs.lastSyncedSheetValuesJson,
                    forceOverwrite = forceOverwrite,
                    createSnapshot = createSnap,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { outcome ->
                when (outcome) {
                    is SaveTasksOutcome.ConflictDetected -> {
                        pendingConflictBaseRows = outcome.baseRows
                        pendingConflictRemoteRows = outcome.remoteRows
                        _conflictSummary.value = TaskDateUtils.computeConflictSummary(
                            baseRows = outcome.baseRows,
                            remoteRows = outcome.remoteRows,
                            localRows = outcome.localRows
                        )
                        _showConflictDialog.value = true
                        _driveRuntime.update {
                            it.copy(isSyncing = false, syncLabel = "Paused — changed externally")
                        }
                    }
                    is SaveTasksOutcome.Success -> {
                        repo.prefs.saveLastSheetValuesJson(outcome.newLastSheetValuesJson)
                        if (outcome.snapshotCreated) {
                            needsSnapshot = false
                            lastSnapshotMs = System.currentTimeMillis()
                        }
                        val timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                        _driveRuntime.update {
                            it.copy(
                                isSyncing = false,
                                isDirty = editRev != r0,
                                syncLabel = (if (manual) "Saved " else "Auto-saved ") + timeStr,
                                lastSyncedLabel = timeStr
                            )
                        }
                        if (!outcome.warning.isNullOrBlank()) {
                            emitToast(outcome.warning, ToastKind.ERROR)
                        } else if (manual) {
                            emitToast(
                                "Saved to Google Drive" + if (outcome.snapshotCreated) " — snapshot stored" else "",
                                ToastKind.SUCCESS
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "Save failed") }
                if ((err as? GoogleApiException)?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                }
                emitToast("Save failed: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun resolveConflictReload() {
        _showConflictDialog.value = false
        _conflictSummary.value = null
        pendingConflictBaseRows = emptyList()
        pendingConflictRemoteRows = emptyList()
        refreshFromDrive()
    }

    fun resolveConflictMerge() {
        _showConflictDialog.value = false
        val sheetId = currentPrefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null) return
        val cachedBase = pendingConflictBaseRows
        val cachedRemote = pendingConflictRemoteRows
        _conflictSummary.value = null
        pendingConflictBaseRows = emptyList()
        pendingConflictRemoteRows = emptyList()
        viewModelScope.launch {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Merging…") }
            runCatching {
                val remoteRows = if (cachedRemote.isNotEmpty()) {
                    cachedRemote
                } else {
                    repo.drive.fetchRemoteTasks(
                        sheetId = sheetId,
                        taskTabTitle = currentPrefs.connectedTaskTabTitle,
                        clientId = currentPrefs.oauthClientId,
                        clientSecret = currentPrefs.oauthClientSecret
                    ).first.map { TaskDateUtils.taskToSheetRow(it) }
                }
                remoteRows
            }.onSuccess { remoteRows ->
                val localTasks = uiState.value.allTasks
                pushTaskUndo(localTasks)
                val localRows = localTasks.map { TaskDateUtils.taskToSheetRow(it) }
                val mergedRows = if (cachedBase.isNotEmpty()) {
                    TaskDateUtils.mergeRowsThreeWay(cachedBase, remoteRows, localRows)
                } else {
                    val remoteTasks = remoteRows.mapIndexed { idx, row -> TaskDateUtils.sheetRowToTask(row, idx) }
                    TaskDateUtils.mergeTasks(remoteTasks, localTasks).map { TaskDateUtils.taskToSheetRow(it) }
                }
                val merged = mergedRows.mapIndexed { idx, row -> TaskDateUtils.sheetRowToTask(row, idx) }
                repo.saveTasksLocally(merged)
                // Save merged result directly to Drive
                val outcome = runCatching {
                    repo.drive.saveTasksSafe(
                        sheetId = sheetId,
                        taskTabTitle = currentPrefs.connectedTaskTabTitle,
                        taskSheetId = _driveRuntime.value.taskSheetId,
                        tasks = merged,
                        lastSheetValuesJson = "",
                        forceOverwrite = true,
                        createSnapshot = true,
                        clientId = currentPrefs.oauthClientId,
                        clientSecret = currentPrefs.oauthClientSecret
                    )
                }.getOrNull()
                if (outcome is SaveTasksOutcome.Success) {
                    repo.prefs.saveLastSheetValuesJson(outcome.newLastSheetValuesJson)
                    val timeStr = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))
                    _driveRuntime.update {
                        it.copy(isSyncing = false, isDirty = false, syncLabel = "Merged $timeStr", lastSyncedLabel = timeStr)
                    }
                    emitToast("Merged ${merged.size} tasks & saved to Drive", ToastKind.SUCCESS)
                } else {
                    _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "Merged locally") }
                    emitToast("Merged locally — tap Save to retry Drive sync", ToastKind.INFO)
                }
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "Merge failed") }
                emitToast("Could not merge: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    fun resolveConflictOverwrite() {
        _showConflictDialog.value = false
        _conflictSummary.value = null
        pendingConflictBaseRows = emptyList()
        pendingConflictRemoteRows = emptyList()
        saveToDrive(manual = true, forceOverwrite = true)
    }

    fun dismissConflictDialog() {
        _showConflictDialog.value = false
        _conflictSummary.value = null
        pendingConflictBaseRows = emptyList()
        pendingConflictRemoteRows = emptyList()
    }

    fun attachDriveFileToTask(
        taskId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        onUploaded: (String) -> Unit = {}
    ) {
        val sheetId = currentPrefs.connectedSheetId
        if (repo.oauth.accessToken == null || sheetId.isBlank()) {
            emitToast("Sign in and connect a sheet first to upload attachments to Drive", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            emitToast("Uploading $fileName to Drive…", ToastKind.INFO)
            runCatching {
                repo.drive.uploadDeliverableAttachment(
                    sheetId = sheetId,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { link ->
                val entry = "$fileName: $link"
                onUploaded(entry)
                val task = uiState.value.allTasks.firstOrNull { it.id == taskId }
                if (task != null) {
                    val updatedDeliv = if (task.deliverables.isBlank()) entry else "${task.deliverables}\n$entry"
                    updateTask(task.copy(deliverables = updatedDeliv))
                }
                emitToast("Attached $fileName (private in your Drive)", ToastKind.SUCCESS)
            }.onFailure { err ->
                emitToast("Upload failed: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    // ---- Version Snapshots ----
    fun loadVersionHistory() {
        val sheetId = currentPrefs.connectedSheetId
        if (repo.oauth.accessToken == null || sheetId.isBlank()) return
        viewModelScope.launch {
            _versionsLoading.value = true
            runCatching {
                repo.drive.getBackupTabs(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess { list ->
                _versions.value = list
            }.onFailure { err ->
                emitToast("Could not load Drive versions: ${err.message}", ToastKind.ERROR)
            }
            _versionsLoading.value = false
        }
    }

    fun createManualLocalSnapshot() {
        viewModelScope.launch {
            repo.createLocalSnapshot(uiState.value.allTasks, "Local ")
            emitToast("Local snapshot created", ToastKind.SUCCESS)
        }
    }

    fun restoreVersion(snapshot: VersionSnapshot) {
        viewModelScope.launch {
            if (snapshot.isLocal) {
                val current = uiState.value.allTasks
                repo.createLocalSnapshot(current, "Pre-restore ")
                val restored = repo.decodeSnapshotTasks(snapshot.tasksJson)
                pushTaskUndo(current)
                repo.saveTasksLocally(restored)
                emitToast("Local version restored", ToastKind.SUCCESS)
                return@launch
            }
            val sheetId = currentPrefs.connectedSheetId
            if (repo.oauth.accessToken == null || sheetId.isBlank()) return@launch
            _versionsLoading.value = true
            runCatching {
                repo.drive.restoreBackupTab(
                    sheetId = sheetId,
                    backupTitle = snapshot.title,
                    taskTabTitle = currentPrefs.connectedTaskTabTitle,
                    taskSheetId = _driveRuntime.value.taskSheetId,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { (tasks, rawJson) ->
                repo.prefs.saveLastSheetValuesJson(rawJson)
                repo.saveTasksLocally(tasks)
                loadVersionHistory()
                emitToast("Version restored from Drive", ToastKind.SUCCESS)
            }.onFailure { err ->
                emitToast("Restore failed: ${err.message}", ToastKind.ERROR)
            }
            _versionsLoading.value = false
        }
    }

    fun deleteVersion(snapshot: VersionSnapshot) {
        viewModelScope.launch {
            if (snapshot.isLocal) {
                repo.deleteLocalSnapshot(snapshot.id)
                emitToast("Snapshot deleted", ToastKind.SUCCESS)
                return@launch
            }
            val sheetId = currentPrefs.connectedSheetId
            val idInt = snapshot.id.toIntOrNull() ?: return@launch
            runCatching {
                repo.drive.deleteBackupTab(sheetId, idInt, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess {
                loadVersionHistory()
                emitToast("Snapshot deleted", ToastKind.SUCCESS)
            }.onFailure { err ->
                emitToast("Delete failed: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    // =========================================================================
    // NOVAPAD LOGIC & DRIVE NOTES SYNC
    // =========================================================================

    private fun refreshNovaUndoRedoState() {
        val activeTab = _novaTabs.value.getOrNull(_activeNovaIndex.value)
        if (activeTab == null) {
            _novaUndoRedo.value = false to false
            return
        }
        val canU = novaUndoStacks[activeTab.id]?.isNotEmpty() == true
        val canR = novaRedoStacks[activeTab.id]?.isNotEmpty() == true
        _novaUndoRedo.value = canU to canR
    }

    fun newNovaTab(name: String? = null, content: String = "", lang: NovaLanguage = NovaLanguage.TEXT) {
        val tabName = name ?: "Untitled ${untitledSeq++}"
        val created = NovaTab(
            id = UUID.randomUUID().toString(),
            name = tabName,
            content = content,
            savedContent = content,
            langId = lang.id,
            position = _novaTabs.value.size
        )
        _novaTabs.update { it + created }
        _activeNovaIndex.value = _novaTabs.value.lastIndex
        refreshNovaUndoRedoState()
        persistNovaSoon()
    }

    fun switchNovaTab(index: Int) {
        if (index !in _novaTabs.value.indices) return
        _activeNovaIndex.value = index
        refreshNovaUndoRedoState()
        if (_novaFind.value.isOpen) recomputeNovaMatches()
        persistNovaSoon()
    }

    fun renameNovaTab(index: Int, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || index !in _novaTabs.value.indices) return
        _novaTabs.update { list ->
            list.mapIndexed { idx, t -> if (idx == index) t.copy(name = clean) else t }
        }
        persistNovaSoon()
    }

    fun moveNovaTab(index: Int, delta: Int) {
        val target = index + delta
        val current = _novaTabs.value
        if (index !in current.indices || target !in current.indices) return
        val mutable = current.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        _novaTabs.value = mutable.mapIndexed { idx, t -> t.copy(position = idx) }
        if (_activeNovaIndex.value == index) _activeNovaIndex.value = target
        else if (_activeNovaIndex.value == target) _activeNovaIndex.value = index
        persistNovaSoon()
    }

    fun closeNovaTab(index: Int) {
        val current = _novaTabs.value
        if (index !in current.indices) return
        val mutable = current.toMutableList()
        val removed = mutable.removeAt(index)
        novaUndoStacks.remove(removed.id)
        novaRedoStacks.remove(removed.id)
        if (mutable.isEmpty()) {
            untitledSeq = 1
            val fresh = NovaTab(
                id = UUID.randomUUID().toString(),
                name = "Untitled ${untitledSeq++}",
                content = "",
                savedContent = "",
                langId = NovaLanguage.TEXT.id,
                position = 0
            )
            _novaTabs.value = listOf(fresh)
            _activeNovaIndex.value = 0
        } else {
            _novaTabs.value = mutable.mapIndexed { idx, t -> t.copy(position = idx) }
            val activeIdx = _activeNovaIndex.value
            _activeNovaIndex.value = when {
                index < activeIdx -> activeIdx - 1
                activeIdx >= mutable.size -> mutable.lastIndex
                else -> activeIdx
            }
        }
        refreshNovaUndoRedoState()
        persistNovaSoon()
    }

    fun updateNovaContent(newContent: String, recordUndo: Boolean = true) {
        val idx = _activeNovaIndex.value
        val cur = _novaTabs.value.getOrNull(idx) ?: return
        if (cur.content == newContent) return
        if (recordUndo) {
            val uStack = novaUndoStacks.getOrPut(cur.id) { ArrayDeque() }
            if (uStack.lastOrNull() != cur.content) {
                uStack.addLast(cur.content)
                if (uStack.size > 60) uStack.removeFirst()
            }
            novaRedoStacks[cur.id]?.clear()
        }
        _novaTabs.update { list ->
            list.mapIndexed { i, t -> if (i == idx) t.copy(content = newContent) else t }
        }
        refreshNovaUndoRedoState()
        if (_novaFind.value.isOpen) recomputeNovaMatches()
        persistNovaSoon()
    }

    fun undoNova() {
        val cur = uiState.value.activeNovaTab ?: return
        val uStack = novaUndoStacks[cur.id] ?: return
        if (uStack.isEmpty()) return
        novaRedoStacks.getOrPut(cur.id) { ArrayDeque() }.addLast(cur.content)
        val prev = uStack.removeLast()
        updateNovaContent(prev, recordUndo = false)
    }

    fun redoNova() {
        val cur = uiState.value.activeNovaTab ?: return
        val rStack = novaRedoStacks[cur.id] ?: return
        if (rStack.isEmpty()) return
        novaUndoStacks.getOrPut(cur.id) { ArrayDeque() }.addLast(cur.content)
        val next = rStack.removeLast()
        updateNovaContent(next, recordUndo = false)
    }

    fun setNovaLanguage(lang: NovaLanguage) {
        val idx = _activeNovaIndex.value
        _novaTabs.update { list ->
            list.mapIndexed { i, t -> if (i == idx) t.copy(langId = lang.id) else t }
        }
        persistNovaSoon()
    }

    fun toggleNovaPreview() {
        _novaPreviewOpen.update { !it }
    }

    fun toggleNovaZenMode() {
        _novaZenMode.update { !it }
    }

    fun cycleNovaTheme(isSystemDark: Boolean) {
        val cur = currentPrefs.novaSettings.theme
        val resolved = if (cur == NovaTheme.SYSTEM) {
            if (isSystemDark) NovaTheme.DARK else NovaTheme.LIGHT
        } else cur
        val order = listOf(NovaTheme.LIGHT, NovaTheme.DARK, NovaTheme.SEPIA, NovaTheme.NORD)
        val next = order[(order.indexOf(resolved) + 1) % order.size]
        updateNovaSettings(currentPrefs.novaSettings.copy(theme = next))
        emitToast("Theme: ${next.label}", ToastKind.INFO)
    }

    fun updateNovaSettings(newSettings: NovaSettings) {
        viewModelScope.launch {
            repo.prefs.saveNovaState(_activeNovaIndex.value, untitledSeq, newSettings)
        }
    }

    fun resetNovaWorkspace() {
        viewModelScope.launch {
            val fresh = repo.resetNovaWorkspace()
            novaUndoStacks.clear()
            novaRedoStacks.clear()
            untitledSeq = 1
            _novaTabs.value = fresh
            _activeNovaIndex.value = 0
            refreshNovaUndoRedoState()
            emitToast("NovaPad reset to defaults", ToastKind.INFO)
        }
    }

    fun openFileIntoNova(fileName: String, content: String) {
        val lang = NovaLanguage.fromFileName(fileName)
        val cur = uiState.value.activeNovaTab
        if (cur != null && cur.content.isEmpty() && !cur.isUnsaved) {
            val idx = _activeNovaIndex.value
            _novaTabs.update { list ->
                list.mapIndexed { i, t ->
                    if (i == idx) t.copy(name = fileName, content = content, savedContent = content, langId = lang.id) else t
                }
            }
        } else {
            newNovaTab(name = fileName, content = content, lang = lang)
        }
        persistNovaSoon()
        emitToast("Opened \"$fileName\"", ToastKind.SUCCESS)
    }

    fun markActiveNovaTabSaved(savedName: String? = null) {
        val idx = _activeNovaIndex.value
        _novaTabs.update { list ->
            list.mapIndexed { i, t ->
                if (i == idx) {
                    val finalName = savedName ?: t.name
                    t.copy(
                        name = finalName,
                        savedContent = t.content,
                        langId = if (savedName != null) NovaLanguage.fromFileName(savedName).id else t.langId
                    )
                } else t
            }
        }
        persistNovaSoon()
    }

    fun buildNovaHtmlExport(): String {
        val tab = uiState.value.activeNovaTab ?: return ""
        val escaped = tab.content
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>${tab.name}</title>
              <style>body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;line-height:1.65;color:#2C2C2B;max-width:760px;margin:40px auto;padding:0 20px}pre{background:#F9F8F7;border:1px solid #E6E5E3;border-radius:8px;padding:14px;overflow-x:auto;white-space:pre-wrap}</style>
            </head>
            <body><h2>${tab.name}</h2><pre>$escaped</pre></body>
            </html>
        """.trimIndent()
    }

    // ---- NovaPad Find & Replace ----
    fun openNovaFind() {
        _novaFind.update { it.copy(isOpen = true) }
        recomputeNovaMatches()
    }

    fun closeNovaFind() {
        _novaFind.update { it.copy(isOpen = false, matches = emptyList(), activeIndex = -1) }
    }

    fun updateNovaFindQuery(query: String) {
        _novaFind.update { it.copy(query = query) }
        recomputeNovaMatches()
    }

    fun updateNovaReplaceText(replacement: String) {
        _novaFind.update { it.copy(replacement = replacement) }
    }

    fun toggleNovaFindCase() {
        _novaFind.update { it.copy(matchCase = !it.matchCase) }
        recomputeNovaMatches()
    }

    fun toggleNovaFindWord() {
        _novaFind.update { it.copy(wholeWord = !it.wholeWord) }
        recomputeNovaMatches()
    }

    fun toggleNovaFindRegex() {
        _novaFind.update { it.copy(useRegex = !it.useRegex) }
        recomputeNovaMatches()
    }

    private fun recomputeNovaMatches() {
        val text = uiState.value.activeNovaTab?.content.orEmpty()
        val f = _novaFind.value
        val matches = NovaEngine.findMatches(text, f.query, f.matchCase, f.wholeWord, f.useRegex)
        val idx = if (matches.isEmpty()) -1 else f.activeIndex.coerceIn(0, matches.lastIndex)
        _novaFind.update { it.copy(matches = matches, activeIndex = idx) }
    }

    fun navigateNovaFind(delta: Int) {
        val f = _novaFind.value
        if (f.matches.isEmpty()) return
        val next = (f.activeIndex + delta + f.matches.size) % f.matches.size
        _novaFind.update { it.copy(activeIndex = next) }
    }

    fun replaceCurrentMatch() {
        val f = _novaFind.value
        val match = f.matches.getOrNull(f.activeIndex) ?: return
        val text = uiState.value.activeNovaTab?.content ?: return
        val updated = text.substring(0, match.start) + f.replacement + text.substring(match.end)
        updateNovaContent(updated)
    }

    fun replaceAllMatches() {
        val f = _novaFind.value
        val text = uiState.value.activeNovaTab?.content ?: return
        val re = NovaEngine.buildFindRegex(f.query, f.matchCase, f.wholeWord, f.useRegex) ?: return
        val count = f.matches.size
        if (count == 0) return
        val updated = re.replace(text) { f.replacement }
        updateNovaContent(updated)
        emitToast("Replaced $count occurrence(s)", ToastKind.SUCCESS)
    }

    // ---- NovaPad Persistence & Drive Notes Sync ----
    private fun persistNovaSoon() {
        _novaSaving.value = true
        _novaSaveLabel.value = "Saving…"
        novaAutoSaveJob?.cancel()
        novaAutoSaveJob = viewModelScope.launch {
            delay(currentPrefs.novaSettings.autoSaveDelayMs)
            val tabs = _novaTabs.value
            repo.saveNovaTabsLocally(tabs)
            repo.prefs.saveNovaState(_activeNovaIndex.value, untitledSeq, currentPrefs.novaSettings)
            _novaSaving.value = false
            _novaSaveLabel.value = "All changes saved"
            scheduleNovaDrivePush(tabs)
        }
    }

    private fun scheduleNovaDrivePush(tabs: List<NovaTab>) {
        val sheetId = currentPrefs.connectedSheetId
        if (repo.oauth.accessToken == null || sheetId.isBlank()) return
        novaDrivePushJob?.cancel()
        novaDrivePushJob = viewModelScope.launch {
            delay(1000L)
            runCatching {
                repo.drive.pushNotesToSheetAndDrive(sheetId, tabs, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.onSuccess { truncated ->
                _novaSaveLabel.value = "Auto-saved · synced to Drive"
                if (truncated) {
                    emitToast("Note > 45,000 chars: Notes tab copy truncated, Drive file copy is complete", ToastKind.INFO)
                }
            }.onFailure { err ->
                emitToast("Notes sync failed: ${err.message}", ToastKind.ERROR)
            }
        }
    }

    private fun pullNovaNotesFromDriveIfPristine(sheetId: String) {
        viewModelScope.launch {
            val currentTabs = _novaTabs.value
            val isPristine = currentTabs.size == 1 && (currentTabs[0].name == "Welcome" || currentTabs[0].content.isBlank())
            if (!isPristine) {
                scheduleNovaDrivePush(currentTabs)
                return@launch
            }
            val remoteNotes = runCatching {
                repo.drive.loadNotesFromSheet(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
            }.getOrDefault(emptyList())
            if (remoteNotes.isNotEmpty()) {
                _novaTabs.value = remoteNotes
                _activeNovaIndex.value = 0
                repo.saveNovaTabsLocally(remoteNotes)
                refreshNovaUndoRedoState()
                emitToast("NovaPad notes restored from Drive", ToastKind.SUCCESS)
            }
        }
    }

    // ---- Internal combine helpers ----
    private data class BaseData(
        val tasks: List<TaskItem>,
        val trash: List<TrashedTask>,
        val localSnapshots: List<VersionSnapshot>,
        val prefs: StoredAppPreferences
    )

    private data class CalendarUiMeta(
        val mode: CalendarMode,
        val dateFilter: CalendarDateFilter,
        val selectedDate: String,
        val activePresetId: String
    )

    private data class TrackerUiMeta(
        val section: MainSection,
        val viewMode: TrackerViewMode,
        val filters: TaskFilters,
        val selectedIds: Set<String>,
        val drive: DriveSyncState,
        val undoRedo: Pair<Boolean, Boolean>,
        val pendingEditTaskId: String?,
        val calendarMode: CalendarMode,
        val calendarDateFilter: CalendarDateFilter,
        val selectedCalendarDate: String,
        val activePresetId: String
    )

    private data class DialogStates(
        val versions: List<VersionSnapshot>,
        val versionsLoading: Boolean,
        val driveFiles: List<DriveFileEntry>,
        val driveFilesLoading: Boolean,
        val showConflict: Boolean,
        val conflictSummary: ConflictSummary?,
        val showSetup: Boolean,
        val showPicker: Boolean,
        val xlsxId: String?
    )

    private data class NovaUiBundle(
        val tabs: List<NovaTab>,
        val activeIndex: Int,
        val previewOpen: Boolean,
        val zenMode: Boolean,
        val saveLabel: String,
        val saving: Boolean,
        val find: NovaFindState,
        val undoRedo: Pair<Boolean, Boolean>
    )
}
