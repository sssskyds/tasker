package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppContainer
import com.example.data.local.StoredAppPreferences
import com.example.data.remote.DriveFileEntry
import com.example.data.remote.GoogleApiException
import com.example.data.remote.GoogleOAuthManager
import com.example.data.remote.NativeAuthOutcome
import com.example.data.remote.OAuthSignInResult
import com.example.data.remote.SaveTasksOutcome
import com.example.data.remote.SheetTabMeta
import com.example.model.AppColorMode
import com.example.model.CalendarEntryKind
import com.example.model.ChoiceLists
import com.example.model.DefaultOpeningView
import com.example.model.DriveSyncState
import com.example.model.FilterPreset
import com.example.model.MainSection
import com.example.model.NovaDocumentStats
import com.example.model.NovaLanguage
import com.example.model.NovaSettings
import com.example.model.NovaTab
import com.example.model.NovaTheme
import com.example.model.OAuthFlowMode
import com.example.model.PlanCreateDraft
import com.example.model.QuickAddDraft
import com.example.model.SortColumn
import com.example.model.TaskCreateDraft
import com.example.model.TaskDateUtils
import com.example.model.TaskFilters
import com.example.model.TaskItem
import com.example.model.TaskMerge
import com.example.model.TrackerViewMode
import com.example.model.TrashedTask
import com.example.model.VersionSnapshot
import com.example.model.WorkspaceDrafts
import com.example.model.WorkspaceSettings
import com.example.util.FindMatch
import com.example.util.NovaEngine
import com.example.util.NovaSyncMerger
import com.example.util.NovaSyncMeta
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    val trackerDarkMode: Boolean = false,
    val workspaceSettings: WorkspaceSettings = WorkspaceSettings(),
    val drafts: WorkspaceDrafts = WorkspaceDrafts(),
    val drive: DriveSyncState = DriveSyncState(),
    val allTasks: List<TaskItem> = emptyList(),
    val filteredTasks: List<TaskItem> = emptyList(),
    val kpis: TaskKpis = TaskKpis(),
    val filters: TaskFilters = TaskFilters(),
    val filterPresets: List<FilterPreset> = emptyList(),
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
    val novaCanRedo: Boolean = false,
    val novaRemoteVersion: Long = 0L,
    val novaSyncError: String? = null,
    val remoteTasksAvailable: Boolean = false,
    val pendingNovaConflicts: List<com.example.util.NovaTabConflict> = emptyList()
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

    private val _nativeAuthIntentSender = MutableSharedFlow<IntentSender>(extraBufferCapacity = 4)
    val nativeAuthIntentSender: SharedFlow<IntentSender> = _nativeAuthIntentSender.asSharedFlow()

    private val _activeSection = MutableStateFlow(MainSection.TRACKER)
    private val _trackerViewMode = MutableStateFlow(TrackerViewMode.CALENDAR)
    private val _filters = MutableStateFlow(TaskFilters())
    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val _driveRuntime = MutableStateFlow(DriveSyncState())
    private val _versions = MutableStateFlow<List<VersionSnapshot>>(emptyList())
    private val _versionsLoading = MutableStateFlow(false)
    private val _driveFiles = MutableStateFlow<List<DriveFileEntry>>(emptyList())
    private val _driveFilesLoading = MutableStateFlow(false)
    private val _showConflictDialog = MutableStateFlow(false)
    private val _showSetupSheet = MutableStateFlow(false)
    private val _showDrivePicker = MutableStateFlow(false)
    private val _xlsxPromptId = MutableStateFlow<String?>(null)
    private val _pendingEditTaskId = MutableStateFlow<String?>(null)
    private var signInJob: Job? = null

    private val _novaTabs = MutableStateFlow<List<NovaTab>>(emptyList())
    private val _activeNovaIndex = MutableStateFlow(0)
    private val _novaPreviewOpen = MutableStateFlow(false)
    private val _novaZenMode = MutableStateFlow(false)
    private val _novaSaveLabel = MutableStateFlow("All changes saved")
    private val _novaSaving = MutableStateFlow(false)
    private val _novaFind = MutableStateFlow(NovaFindState())
    private val _novaRemoteVersion = MutableStateFlow(0L)
    private val _novaSyncError = MutableStateFlow<String?>(null)
    private val _remoteTasksAvailable = MutableStateFlow(false)
    private val _pendingNovaConflicts = MutableStateFlow<List<com.example.util.NovaTabConflict>>(emptyList())
    private var pendingNovaConflictTabs: List<NovaTab> = emptyList()
    private var pendingNovaConflictUpdatedAt: String? = null
    private var novaPollTickCount = 0

    private val taskUndoStack = ArrayDeque<List<TaskItem>>()
    private val taskRedoStack = ArrayDeque<List<TaskItem>>()
    private val _canUndoRedo = MutableStateFlow(false to false)

    private val novaUndoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val novaRedoStacks = mutableMapOf<String, ArrayDeque<String>>()
    private val _novaUndoRedo = MutableStateFlow(false to false)
    private var lastNovaUndoRecordMs = 0L

    private enum class NovaSyncReason {
        CONNECT,
        EDIT,
        POLL,
        FOCUS,
        TAB_OPEN,
        MANUAL
    }

    private var taskAutoSaveJob: Job? = null
    private var novaAutoSaveJob: Job? = null
    private var novaSyncDebounceJob: Job? = null
    private var novaPollingJob: Job? = null
    private val novaSyncMutex = Mutex()
    @Volatile private var novaSyncInFlight = false
    @Volatile private var novaPendingSyncReason: NovaSyncReason? = null
    private var novaEditSeq = 0L
    private var novaLocalDirty = false
    private var novaBaseSheetId = ""
    private var novaBaseTabs: List<NovaTab>? = null
    private var novaBaseUpdatedAt: String? = null
    private var lastKnownSheetModifiedTime: String? = null
    private var lastActiveNovaTabId: String? = null
    private var novaConsecutiveFailures = 0
    private var lastNovaFocusSyncMs = 0L
    private var isAppForeground = true
    private var lastSnapshotMs = 0L
    private var needsSnapshot = false
    private var editRev = 0
    private var taskWriteJob: Job? = null
    private val taskSyncMutex = Mutex()
    private var untitledSeq = 1
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    private val prefsState: StateFlow<StoredAppPreferences> = repo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = StoredAppPreferences()
    )
    private val currentPrefs: StoredAppPreferences get() = prefsState.value
    /** Straight from storage: `currentPrefs` can lag behind right after a write (e.g. switching Sheets). */
    private suspend fun storedPrefs(): StoredAppPreferences = repo.preferencesFlow.first()

    private val baseDataFlow = combine(
        repo.tasksFlow,
        repo.trashFlow,
        repo.snapshotsFlow,
        repo.preferencesFlow
    ) { tasks, trash, localSnaps, prefs ->
        BaseData(tasks, trash, localSnaps, prefs)
    }

    private val trackerUiFlow = combine(
        _activeSection,
        _trackerViewMode,
        _filters,
        _selectedIds,
        _driveRuntime,
        _canUndoRedo,
        _pendingEditTaskId
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        TrackerUiMeta(
            section = arr[0] as MainSection,
            viewMode = arr[1] as TrackerViewMode,
            filters = arr[2] as TaskFilters,
            selectedIds = arr[3] as Set<String>,
            drive = arr[4] as DriveSyncState,
            undoRedo = arr[5] as Pair<Boolean, Boolean>,
            pendingEditTaskId = arr[6] as String?
        )
    }

    private val dialogsFlow = combine(
        _versions,
        _versionsLoading,
        _driveFiles,
        _driveFilesLoading,
        _showConflictDialog,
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
            showSetup = arr[5] as Boolean,
            showPicker = arr[6] as Boolean,
            xlsxId = arr[7] as String?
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
        _novaUndoRedo,
        _novaRemoteVersion,
        _novaSyncError,
        _remoteTasksAvailable,
        _pendingNovaConflicts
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
            undoRedo = arr[7] as Pair<Boolean, Boolean>,
            remoteVersion = arr[8] as Long,
            syncError = arr[9] as String?,
            remoteTasksAvailable = arr[10] as Boolean,
            pendingNovaConflicts = arr[11] as List<com.example.util.NovaTabConflict>
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        baseDataFlow,
        trackerUiFlow,
        dialogsFlow,
        novaUiFlow
    ) { base, meta, dialogs, nova ->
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
            trackerDarkMode = base.prefs.trackerDarkMode,
            workspaceSettings = base.prefs.workspaceSettings,
            drafts = base.prefs.drafts,
            drive = effectiveDrive,
            allTasks = base.tasks,
            filteredTasks = filtered,
            kpis = kpis,
            filters = meta.filters,
            filterPresets = base.prefs.filterPresets,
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
            novaCanRedo = nova.undoRedo.second,
            novaRemoteVersion = nova.remoteVersion,
            novaSyncError = nova.syncError,
            remoteTasksAvailable = nova.remoteTasksAvailable,
            pendingNovaConflicts = nova.pendingNovaConflicts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        registerNetworkReconnectCallback()
        viewModelScope.launch {
            val prefs = repo.preferencesFlow.first()
            applyOpeningView(prefs.workspaceSettings.defaultOpeningView)
            val tabs = repo.ensureDefaultNovaTabIfEmpty()
            _novaTabs.value = tabs
            _activeNovaIndex.value = prefs.novaActiveTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            _novaRemoteVersion.update { it + 1L }
            untitledSeq = prefs.novaUntitledSeq
            val savedMeta = prefs.novaSyncMeta
            if (savedMeta.sheetId.isNotBlank()) {
                novaBaseSheetId = savedMeta.sheetId
                novaBaseTabs = savedMeta.baseTabs.takeIf { it.isNotEmpty() }
                novaBaseUpdatedAt = savedMeta.baseUpdatedAt
                novaLocalDirty = savedMeta.localDirty
            }
            refreshNovaUndoRedoState()
            // Edits made offline before the app was closed still have to reach the Sheet
            if (prefs.hasUnsyncedTasks) {
                _driveRuntime.update { it.copy(isDirty = true, syncLabel = "Unsaved changes") }
            }
            restoreSavedGoogleSession(prefs)
            startNovaLivePollingLoop()
        }
    }

    private fun registerNetworkReconnectCallback() {
        runCatching {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    viewModelScope.launch {
                        val prefs = currentPrefs
                        if (prefs.signedOutExplicitly || prefs.connectedSheetId.isBlank()) return@launch
                        if (!repo.oauth.hasValidToken() && repo.oauth.hasAnyRestorableSession()) {
                            val refreshed = repo.oauth.refreshAccessTokenIfPossible(prefs.oauthClientId, prefs.oauthClientSecret)
                            if (refreshed) {
                                _driveRuntime.update { it.copy(isSignedIn = true, sessionExpired = false) }
                            }
                        }
                        if (repo.oauth.accessToken == null) return@launch
                        if (_driveRuntime.value.isDirty) {
                            saveToDrive(manual = false)
                        }
                        requestNovaSync(NovaSyncReason.FOCUS)
                    }
                }
            }
            cm.registerNetworkCallback(req, cb)
            connectivityCallback = cb
        }
    }

    override fun onCleared() {
        super.onCleared()
        connectivityCallback?.let { cb ->
            runCatching {
                val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        connectivityCallback = null
    }

    private fun applyOpeningView(openingView: DefaultOpeningView) {
        when (openingView) {
            DefaultOpeningView.CALENDAR -> {
                _activeSection.value = MainSection.TRACKER
                _trackerViewMode.value = TrackerViewMode.CALENDAR
            }
            DefaultOpeningView.LIST -> {
                _activeSection.value = MainSection.TRACKER
                _trackerViewMode.value = TrackerViewMode.LIST
            }
            DefaultOpeningView.BOARD -> {
                _activeSection.value = MainSection.TRACKER
                _trackerViewMode.value = TrackerViewMode.BOARD
            }
            DefaultOpeningView.TIMELINE -> {
                _activeSection.value = MainSection.TRACKER
                _trackerViewMode.value = TrackerViewMode.TIMELINE
            }
            DefaultOpeningView.NOVAPAD -> {
                _activeSection.value = MainSection.NOVAPAD
            }
        }
    }

    private suspend fun restoreSavedGoogleSession(prefs: StoredAppPreferences) {
        if (prefs.signedOutExplicitly || !repo.oauth.hasAnyRestorableSession()) {
            return
        }
        if (!repo.oauth.isUsingNativeAuthSession() && prefs.oauthClientId.isBlank()) {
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
        isAppForeground = true
        viewModelScope.launch {
            val prefs = currentPrefs
            if (prefs.signedOutExplicitly) return@launch
            if (!repo.oauth.isUsingNativeAuthSession() && prefs.oauthClientId.isBlank()) return@launch
            if (!repo.oauth.hasValidToken() && repo.oauth.hasAnyRestorableSession()) {
                val refreshed = repo.oauth.refreshAccessTokenIfPossible(prefs.oauthClientId, prefs.oauthClientSecret)
                if (refreshed) {
                    _driveRuntime.update {
                        it.copy(isSignedIn = true, sessionExpired = false)
                    }
                }
            }
            val now = System.currentTimeMillis()
            if (repo.oauth.accessToken != null &&
                prefs.connectedSheetId.isNotBlank() &&
                now - lastNovaFocusSyncMs > 2500L
            ) {
                lastNovaFocusSyncMs = now
                checkRemoteUpdatesAndSync(NovaSyncReason.FOCUS)
            }
        }
    }

    fun onAppPaused() {
        isAppForeground = false
        if (novaLocalDirty && repo.oauth.accessToken != null && currentPrefs.connectedSheetId.isNotBlank()) {
            novaSyncDebounceJob?.cancel()
            novaSyncDebounceJob = null
            viewModelScope.launch {
                val tabs = _novaTabs.value
                repo.saveNovaTabsLocally(tabs)
                requestNovaSync(NovaSyncReason.EDIT)
            }
        }
    }

    private fun emitToast(message: String, kind: ToastKind = ToastKind.INFO) {
        _toastEvents.tryEmit(ToastEvent(message, kind))
    }

    fun switchSection(section: MainSection) {
        _activeSection.value = section
        if (section == MainSection.NOVAPAD &&
            repo.oauth.accessToken != null &&
            currentPrefs.connectedSheetId.isNotBlank()
        ) {
            val now = System.currentTimeMillis()
            if (now - lastNovaFocusSyncMs > 1500L) {
                lastNovaFocusSyncMs = now
                requestNovaSync(NovaSyncReason.TAB_OPEN)
            }
        }
    }

    fun toggleTrackerDarkMode(currentlyDark: Boolean = currentPrefs.trackerDarkMode) {
        viewModelScope.launch {
            val nextMode = if (currentlyDark) AppColorMode.LIGHT else AppColorMode.DARK
            repo.prefs.saveWorkspaceSettings(currentPrefs.workspaceSettings.copy(colorMode = nextMode))
        }
    }

    fun updateWorkspaceSettings(transform: (WorkspaceSettings) -> WorkspaceSettings) {
        viewModelScope.launch {
            val next = transform(currentPrefs.workspaceSettings)
            repo.prefs.saveWorkspaceSettings(next)
            if (!next.autoSaveDrafts) {
                repo.prefs.clearAllDrafts()
            }
        }
    }

    fun saveTaskCreateDraft(draft: TaskCreateDraft?) {
        if (!currentPrefs.workspaceSettings.autoSaveDrafts) return
        viewModelScope.launch {
            repo.prefs.saveTaskCreateDraft(draft?.copy(updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun discardTaskCreateDraft() {
        viewModelScope.launch {
            repo.prefs.saveTaskCreateDraft(null)
        }
    }

    fun savePlanCreateDraft(draft: PlanCreateDraft?) {
        if (!currentPrefs.workspaceSettings.autoSaveDrafts) return
        viewModelScope.launch {
            repo.prefs.savePlanCreateDraft(draft?.copy(updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun discardPlanCreateDraft() {
        viewModelScope.launch {
            repo.prefs.savePlanCreateDraft(null)
        }
    }

    fun saveTableQuickDraft(draft: QuickAddDraft?) {
        if (!currentPrefs.workspaceSettings.autoSaveDrafts) return
        viewModelScope.launch {
            repo.prefs.saveTableQuickDraft(draft?.copy(updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun saveDayQuickDraft(draft: QuickAddDraft?) {
        if (!currentPrefs.workspaceSettings.autoSaveDrafts) return
        viewModelScope.launch {
            repo.prefs.saveDayQuickDraft(draft?.copy(updatedAtMs = System.currentTimeMillis()))
        }
    }

    fun clearAllDrafts() {
        viewModelScope.launch {
            repo.prefs.clearAllDrafts()
            emitToast("Saved drafts cleared", ToastKind.INFO)
        }
    }

    // =========================================================================
    // TASK TRACKER LOGIC
    // =========================================================================

    private fun computeKpis(tasks: List<TaskItem>): TaskKpis {
        val total = tasks.size
        val done = tasks.count { TaskDateUtils.isDoneStatus(it.status) }
        val prog = tasks.count { TaskDateUtils.isInProgressStatus(it.status) }
        val over = tasks.count { TaskDateUtils.isOverdue(it) }
        val dueSoon = tasks.filter { TaskDateUtils.isDueSoon(it) }
        val dueOver = dueSoon.count { TaskDateUtils.isOverdue(it) }
        val pct = if (total > 0) ((done.toDouble() / total) * 100.0).toInt() else null
        return TaskKpis(total, done, prog, pct, over, dueSoon.size, dueOver)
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
            if (f.openOnly && TaskDateUtils.isDoneStatus(t.status)) return@filter false
            if (f.overdueOnly && !TaskDateUtils.isOverdue(t)) return@filter false
            if (f.dueSoonOnly && !TaskDateUtils.isDueSoon(t)) return@filter false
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
        _filters.update(transform)
    }

    fun clearFilters() {
        _filters.value = TaskFilters(
            sortColumn = _filters.value.sortColumn,
            sortAscending = _filters.value.sortAscending
        )
    }

    fun toggleDueSoonOnly() {
        _filters.update { it.copy(dueSoonOnly = !it.dueSoonOnly) }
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
            overdueOnly = f.overdueOnly
        )
        viewModelScope.launch {
            val updated = currentPrefs.filterPresets.filterNot { it.name.equals(clean, ignoreCase = true) } + preset
            repo.prefs.saveFilterPresets(updated)
            emitToast("Saved filter preset \"$clean\"", ToastKind.SUCCESS)
        }
    }

    fun applyFilterPreset(preset: FilterPreset) {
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
        emitToast("Applied preset \"${preset.name}\"", ToastKind.INFO)
    }

    fun deleteFilterPreset(presetId: String) {
        viewModelScope.launch {
            val updated = currentPrefs.filterPresets.filterNot { it.id == presetId }
            repo.prefs.saveFilterPresets(updated)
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

    fun createNewTask(task: TaskItem): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val normalized = task.copy(
            id = UUID.randomUUID().toString(),
            date = TaskDateUtils.normalizeIso(task.date).ifEmpty { TaskDateUtils.todayIso() },
            followUp = TaskDateUtils.normalizeIso(task.followUp),
            status = task.status.ifBlank {
                if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty()
            },
            priority = task.priority.ifBlank {
                if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty()
            },
            customer = task.customer.trim(),
            project = task.project.trim(),
            ic = task.ic.trim(),
            description = task.description.trim(),
            deliverables = task.deliverables.trim(),
            sortOrder = 0
        )
        viewModelScope.launch {
            repo.prefs.saveTaskCreateDraft(null)
        }
        clearFilters()
        commitTasksChange(listOf(normalized) + current.mapIndexed { idx, item -> item.copy(sortOrder = idx + 1) })
        emitToast("Task added", ToastKind.SUCCESS)
        return normalized
    }

    fun quickAddTaskFromList(title: String, customer: String, priority: String): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val clean = title.trim()
        val lists = currentPrefs.choiceLists
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = TaskDateUtils.todayIso(),
            status = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty(),
            customer = customer.trim(),
            project = clean,
            description = clean,
            priority = priority.ifBlank {
                if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty()
            },
            sortOrder = 0
        )
        viewModelScope.launch {
            repo.prefs.saveTableQuickDraft(null)
        }
        clearFilters()
        commitTasksChange(listOf(newTask) + current.mapIndexed { idx, item -> item.copy(sortOrder = idx + 1) })
        emitToast("Task added", ToastKind.SUCCESS)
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

    fun createCalendarPlan(
        title: String,
        dateIso: String,
        followUpIso: String = dateIso,
        status: String = "",
        priority: String = "Medium",
        customer: String = "",
        ic: String = "",
        description: String = "",
        deliverables: String = "",
        clearModalDraft: Boolean = false,
        clearDayQuickDraft: Boolean = false
    ): TaskItem {
        val current = uiState.value.allTasks
        pushTaskUndo(current)
        val lists = currentPrefs.choiceLists
        val defaultStatus = if ("Planned" in lists.statuses) "Planned" else lists.statuses.firstOrNull().orEmpty()
        val defaultPriority = if ("Medium" in lists.priorities) "Medium" else lists.priorities.firstOrNull().orEmpty()
        val normalizedDate = TaskDateUtils.normalizeIso(dateIso).ifEmpty { TaskDateUtils.todayIso() }
        val normalizedFollowUp = TaskDateUtils.normalizeIso(followUpIso)
        val newTask = TaskItem(
            id = UUID.randomUUID().toString(),
            date = normalizedDate,
            status = status.ifBlank { defaultStatus },
            customer = customer.trim(),
            project = title.trim(),
            ic = ic.trim(),
            description = description.trim(),
            deliverables = deliverables.trim(),
            priority = priority.ifBlank { defaultPriority },
            followUp = normalizedFollowUp,
            sortOrder = 0
        )
        if (clearModalDraft) {
            viewModelScope.launch { repo.prefs.savePlanCreateDraft(null) }
        }
        if (clearDayQuickDraft) {
            viewModelScope.launch { repo.prefs.saveDayQuickDraft(null) }
        }
        commitTasksChange(listOf(newTask) + current.mapIndexed { idx, item -> item.copy(sortOrder = idx + 1) })
        emitToast("Plan scheduled for $normalizedDate", ToastKind.SUCCESS)
        return newTask
    }

    fun rescheduleCalendarEntry(taskId: String, kind: CalendarEntryKind, targetIso: String) {
        val cleanTarget = TaskDateUtils.normalizeIso(targetIso)
        if (cleanTarget.isEmpty()) return
        val current = uiState.value.allTasks
        val existing = current.firstOrNull { it.id == taskId } ?: return
        pushTaskUndo(current)
        val updated = when (kind) {
            CalendarEntryKind.FOLLOWUP -> existing.copy(followUp = cleanTarget)
            CalendarEntryKind.BOTH -> existing.copy(date = cleanTarget, followUp = cleanTarget)
            CalendarEntryKind.PLAN -> existing.copy(date = cleanTarget)
        }
        val next = current.map { if (it.id == taskId) updated else it }
        commitTasksChange(next)
        val msg = if (kind == CalendarEntryKind.FOLLOWUP) {
            "Follow-up moved to $cleanTarget"
        } else {
            "Plan rescheduled to $cleanTarget"
        }
        emitToast(msg, ToastKind.SUCCESS)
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
        val stamped = TaskMerge.stampEdited(uiState.value.allTasks, tasks, Instant.now().toString())
        editRev++
        val previousWrite = taskWriteJob
        taskWriteJob = viewModelScope.launch {
            previousWrite?.join()
            repo.prefs.setHasUnsyncedTasks(true)
            repo.saveTasksLocally(stamped)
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
        if (currentPrefs.connectedSheetId.isNotBlank()) {
            emitToast("Demo tasks would replace the ones in your connected Sheet, so they were not loaded", ToastKind.ERROR)
            return
        }
        viewModelScope.launch {
            val (demoTasks, demoLists) = repo.demoSampleTasks()
            val current = uiState.value.allTasks
            if (current.isNotEmpty()) repo.createLocalSnapshot(current, "Before demo ")
            pushTaskUndo(current)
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
        fun escCsv(raw: String): String {
            val safe = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) "'$raw" else raw
            return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                "\"${safe.replace("\"", "\"\"")}\""
            } else safe
        }
        val header = cols.joinToString(",")
        val body = uiState.value.filteredTasks.joinToString("\n") { t ->
            listOf(
                t.date, t.status, t.customer, t.project, t.ic,
                t.description, t.deliverables, t.priority, t.followUp
            ).joinToString(",") { escCsv(it) }
        }
        return "\uFEFF$header\n$body"
    }

    // =========================================================================
    // GOOGLE OAUTH & DRIVE / SHEETS SYNC
    // =========================================================================

    fun openSetupSheet(open: Boolean) {
        _showSetupSheet.value = open
    }

    fun saveOAuthConfig(clientId: String, clientSecret: String, mode: OAuthFlowMode) {
        val cleanId = GoogleOAuthManager.sanitizeClientId(clientId)
        if (mode != OAuthFlowMode.NATIVE_PLAY_SERVICES && !GoogleOAuthManager.isValidGoogleClientId(cleanId)) {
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
        val clientId = GoogleOAuthManager.sanitizeClientId(overrideClientId ?: currentPrefs.oauthClientId)
        val clientSecret = (overrideClientSecret ?: currentPrefs.oauthClientSecret).trim()
        val mode = overrideMode ?: currentPrefs.oauthFlowMode

        if (mode != OAuthFlowMode.NATIVE_PLAY_SERVICES && !GoogleOAuthManager.isValidGoogleClientId(clientId)) {
            _showSetupSheet.value = true
            emitToast("Enter a valid Google OAuth Client ID (.apps.googleusercontent.com)", ToastKind.ERROR)
            return
        }

        viewModelScope.launch {
            repo.prefs.saveOAuthConfig(clientId, clientSecret, mode)
            repo.prefs.setSignedOutExplicitly(false)
        }

        when (mode) {
            OAuthFlowMode.NATIVE_PLAY_SERVICES -> {
                signInJob?.cancel()
                signInJob = viewModelScope.launch {
                    _driveRuntime.update { it.copy(isSigningIn = true) }
                    val outcome = repo.oauth.startNativeGoogleSignIn(context)
                    outcome.onSuccess { nativeOutcome ->
                        when (nativeOutcome) {
                            is NativeAuthOutcome.Authorized -> {
                                _driveRuntime.update { it.copy(isSigningIn = false) }
                                onSignInSuccess(nativeOutcome.result)
                            }
                            is NativeAuthOutcome.NeedsResolution -> {
                                _nativeAuthIntentSender.emit(nativeOutcome.intentSender)
                            }
                        }
                    }.onFailure { err ->
                        _driveRuntime.update { it.copy(isSigningIn = false) }
                        emitToast(err.message ?: "Native Google sign-in failed", ToastKind.ERROR)
                    }
                }
            }
            OAuthFlowMode.LOOPBACK_LOCALHOST -> {
                signInJob?.cancel()
                signInJob = viewModelScope.launch {
                    _driveRuntime.update { it.copy(isSigningIn = true) }
                    val result = repo.oauth.signInWithLoopback(context, clientId, clientSecret)
                    _driveRuntime.update { it.copy(isSigningIn = false) }
                    result
                        .onSuccess { res -> onSignInSuccess(res) }
                        .onFailure { err -> emitToast(err.message ?: "Google sign-in failed", ToastKind.ERROR) }
                }
            }
            OAuthFlowMode.ANDROID_CUSTOM_URI -> {
                runCatching {
                    _driveRuntime.update { it.copy(isSigningIn = true) }
                    repo.oauth.launchOAuthSignIn(context, clientId, clientSecret)
                }.onFailure { err ->
                    _driveRuntime.update { it.copy(isSigningIn = false) }
                    emitToast("Could not open browser for sign-in: ${err.message}", ToastKind.ERROR)
                }
            }
        }
    }

    fun handleNativeAuthResult(resultCode: Int, data: Intent?) {
        viewModelScope.launch {
            val result = repo.oauth.handleNativeAuthorizationIntent(resultCode, data)
            _driveRuntime.update { it.copy(isSigningIn = false) }
            result
                .onSuccess { res -> onSignInSuccess(res) }
                .onFailure { err -> emitToast(err.message ?: "Google sign-in failed", ToastKind.ERROR) }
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
            repo.drive.clearSessionCaches()
            lastKnownSheetModifiedTime = null
            _novaSyncError.value = null
            _remoteTasksAvailable.value = false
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
        viewModelScope.launch { taskSyncMutex.withLock {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Creating sheet…") }
            val prevSheetId = currentPrefs.connectedSheetId
            keepUnsyncedTasksBeforeLeaving(prevSheetId)
            runCatching {
                repo.drive.createNewTrackerSheet(
                    title = title,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { res ->
                if (prevSheetId.isNotBlank() && prevSheetId != res.sheetId) {
                    repo.drive.clearSheetCaches(prevSheetId)
                    novaBaseSheetId = ""
                    novaBaseTabs = null
                    novaBaseUpdatedAt = null
                }
                lastKnownSheetModifiedTime = null
                _remoteTasksAvailable.value = false
                repo.prefs.saveConnectedSheet(res.sheetId, res.title, res.taskTabTitle)
                repo.prefs.saveLastSheetValuesJson("[]")
                val hasTasks = repo.currentTasks().isNotEmpty()
                repo.prefs.setHasUnsyncedTasks(hasTasks)
                _driveRuntime.update {
                    it.copy(
                        sheetId = res.sheetId,
                        sheetTitle = res.title,
                        taskTabTitle = res.taskTabTitle,
                        taskSheetId = res.taskSheetId,
                        isSyncing = false,
                        isDirty = hasTasks,
                        syncLabel = "Created & connected"
                    )
                }
                _showDrivePicker.value = false
                _showSetupSheet.value = false
                emitToast("Created & connected: ${res.title}", ToastKind.SUCCESS)
                if (hasTasks) {
                    saveToDrive(manual = false, forceOverwrite = true)
                }
                requestNovaSync(
                    reason = NovaSyncReason.CONNECT,
                    sheetIdOverride = res.sheetId,
                    preloadedTabs = res.allTabs
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "") }
                if ((err as? GoogleApiException)?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                }
                emitToast("Could not create sheet: ${err.message}", ToastKind.ERROR)
            }
        } }
    }

    /**
     * Before switching Sheets: sync pending edits to the old one, or keep them as a local version.
     * The caller holds [taskSyncMutex].
     */
    private suspend fun keepUnsyncedTasksBeforeLeaving(sheetId: String) {
        taskWriteJob?.join()
        if (sheetId.isBlank() || !_driveRuntime.value.isDirty) return
        val tasks = repo.currentTasks()
        val prefs = storedPrefs()
        val outcome = runCatching {
            repo.drive.saveTasksSafe(
                sheetId = sheetId,
                taskTabTitle = prefs.connectedTaskTabTitle,
                taskSheetId = _driveRuntime.value.taskSheetId,
                tasks = tasks,
                lastSheetValuesJson = prefs.lastSyncedSheetValuesJson,
                forceOverwrite = false,
                createSnapshot = false,
                clientId = prefs.oauthClientId,
                clientSecret = prefs.oauthClientSecret
            )
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
        if (outcome is SaveTasksOutcome.Success) {
            repo.prefs.saveLastSheetValuesJson(outcome.newLastSheetValuesJson)
        } else {
            repo.createLocalSnapshot(tasks, "Unsynced ")
            emitToast("Unsynced changes from the previous Sheet were kept in Version History", ToastKind.INFO)
        }
    }

    fun connectSheetByIdOrUrl(input: String, silent: Boolean = false, discardLocal: Boolean = false) {
        val sheetId = repo.drive.extractSpreadsheetId(input)
        if (sheetId == null) {
            if (!silent) emitToast("Paste a valid Google Sheets link or spreadsheet ID", ToastKind.ERROR)
            return
        }
        if (repo.oauth.accessToken == null) {
            if (!silent) emitToast("Sign in with Google first", ToastKind.ERROR)
            return
        }
        viewModelScope.launch { taskSyncMutex.withLock {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Connecting…") }
            val prevSheetId = storedPrefs().connectedSheetId
            val revBeforeLoad = editRev
            if (prevSheetId != sheetId) keepUnsyncedTasksBeforeLeaving(prevSheetId)
            runCatching {
                val res = repo.drive.connectSheet(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                val lists = repo.drive.loadChoiceLists(res.sheetId, res.allTabs, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                val (tasks, rawValuesJson) = repo.drive.loadTaskRows(res.sheetId, res.taskTabTitle, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                Triple(res, lists, tasks to rawValuesJson)
            }.onSuccess { (res, loadedLists, tasksPair) ->
                val (remoteTasks, rawJson) = tasksPair
                taskWriteJob?.join()
                // Tasks that exist only on this phone are merged in and uploaded, never replaced:
                // everything added before a Sheet was connected, or unsynced edits to this one.
                val sameSheet = prevSheetId == res.sheetId
                val keepLocal = if (discardLocal) {
                    sameSheet && editRev != revBeforeLoad
                } else {
                    prevSheetId.isBlank() || (sameSheet && _driveRuntime.value.isDirty)
                }
                val tasks = if (keepLocal) {
                    val untouchedDemo = repo.demoSampleTasks().first.associate { it.id to TaskMerge.core(it) }
                    val base = if (sameSheet) TaskMerge.parseRows(storedPrefs().lastSyncedSheetValuesJson) else emptyList()
                    val local = repo.currentTasks().filter { sameSheet || untouchedDemo[it.id] != TaskMerge.core(it) }
                    TaskMerge.merge(base, remoteTasks, local)
                } else {
                    remoteTasks
                }
                val hasLocalChanges = !TaskMerge.sameContent(tasks, remoteTasks)
                val mergedLists = mergeAutoDiscoveredLists(loadedLists ?: ChoiceLists(), tasks)
                if (prevSheetId.isNotBlank() && prevSheetId != res.sheetId) {
                    repo.drive.clearSheetCaches(prevSheetId)
                    novaBaseSheetId = ""
                    novaBaseTabs = null
                    novaBaseUpdatedAt = null
                    novaLocalDirty = false
                }
                lastKnownSheetModifiedTime = runCatching {
                    repo.drive.fetchSpreadsheetModifiedTime(res.sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                }.getOrNull()
                _remoteTasksAvailable.value = false
                repo.prefs.saveConnectedSheet(res.sheetId, res.title, res.taskTabTitle)
                repo.prefs.saveChoiceLists(mergedLists)
                repo.saveTasksLocally(tasks)
                repo.prefs.setHasUnsyncedTasks(hasLocalChanges)
                repo.prefs.saveLastSheetValuesJson(rawJson)
                _driveRuntime.update {
                    it.copy(
                        sheetId = res.sheetId,
                        sheetTitle = res.title,
                        taskTabTitle = res.taskTabTitle,
                        taskSheetId = res.taskSheetId,
                        isSyncing = false,
                        isDirty = hasLocalChanges,
                        syncLabel = "Connected"
                    )
                }
                _showDrivePicker.value = false
                _showSetupSheet.value = false
                if (!silent) emitToast("Connected: ${res.title}", ToastKind.SUCCESS)
                if (hasLocalChanges) {
                    needsSnapshot = true
                    saveToDrive(manual = false)
                }
                requestNovaSync(
                    reason = NovaSyncReason.CONNECT,
                    sheetIdOverride = res.sheetId,
                    preloadedTabs = res.allTabs
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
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
        } }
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

    fun refreshFromDrive(discardLocal: Boolean = false) {
        val sheetId = currentPrefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null) {
            emitToast("Sign in and connect a sheet first", ToastKind.ERROR)
            return
        }
        connectSheetByIdOrUrl(sheetId, discardLocal = discardLocal)
    }

    fun saveToDrive(manual: Boolean, forceOverwrite: Boolean = false) {
        viewModelScope.launch { taskSyncMutex.withLock {
            taskWriteJob?.join()
            val prefs = storedPrefs()
            val r0 = editRev
            val tasks = repo.currentTasks()
            if (manual) {
                repo.createLocalSnapshot(tasks, "Local ")
            }
            val sheetId = prefs.connectedSheetId
            if (repo.oauth.accessToken == null || sheetId.isBlank()) {
                if (manual) emitToast("Saved locally (connect Google Drive to sync to Sheets)", ToastKind.SUCCESS)
                // Still not in the Sheet, so isDirty has to stay as it is
                _driveRuntime.update { it.copy(syncLabel = "Saved locally") }
                return@withLock
            }

            _driveRuntime.update {
                it.copy(isSyncing = true, syncLabel = if (manual) "Saving…" else "Auto-saving…")
            }
            val createSnap = manual ||
                (System.currentTimeMillis() - lastSnapshotMs > 180_000L) ||
                needsSnapshot

            runCatching {
                repo.drive.saveTasksSafe(
                    sheetId = sheetId,
                    taskTabTitle = prefs.connectedTaskTabTitle,
                    taskSheetId = _driveRuntime.value.taskSheetId,
                    tasks = tasks,
                    lastSheetValuesJson = prefs.lastSyncedSheetValuesJson,
                    forceOverwrite = forceOverwrite,
                    createSnapshot = createSnap,
                    clientId = prefs.oauthClientId,
                    clientSecret = prefs.oauthClientSecret
                )
            }.onSuccess { outcome ->
                when (outcome) {
                    SaveTasksOutcome.ConflictDetected -> {
                        _showConflictDialog.value = true
                        _driveRuntime.update {
                            it.copy(isSyncing = false, syncLabel = "Paused — changed externally")
                        }
                    }
                    is SaveTasksOutcome.Success -> {
                        repo.prefs.saveLastSheetValuesJson(outcome.newLastSheetValuesJson)
                        if (editRev == r0) repo.prefs.setHasUnsyncedTasks(false)
                        _remoteTasksAvailable.value = false
                        lastKnownSheetModifiedTime = runCatching {
                            repo.drive.fetchSpreadsheetModifiedTime(sheetId, prefs.oauthClientId, prefs.oauthClientSecret)
                        }.getOrNull() ?: lastKnownSheetModifiedTime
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
                        if (manual && novaLocalDirty) {
                            requestNovaSync(NovaSyncReason.EDIT)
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
                if (err is CancellationException) throw err
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "Save failed") }
                if ((err as? GoogleApiException)?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                }
                emitToast("Save failed: ${err.message}", ToastKind.ERROR)
            }
        } }
    }

    fun resolveConflictReload() {
        _showConflictDialog.value = false
        refreshFromDrive(discardLocal = true)
    }

    fun resolveConflictMerge() {
        _showConflictDialog.value = false
        val sheetId = currentPrefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null) return
        viewModelScope.launch { taskSyncMutex.withLock {
            _driveRuntime.update { it.copy(isSyncing = true, syncLabel = "Merging…") }
            runCatching {
                repo.drive.fetchRemoteTasks(
                    sheetId = sheetId,
                    taskTabTitle = currentPrefs.connectedTaskTabTitle,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret
                )
            }.onSuccess { (remoteTasks, remoteJson) ->
                taskWriteJob?.join()
                val localTasks = repo.currentTasks()
                pushTaskUndo(localTasks)
                val base = TaskMerge.parseRows(storedPrefs().lastSyncedSheetValuesJson)
                val merged = TaskMerge.merge(base, remoteTasks, localTasks)
                editRev++
                repo.prefs.setHasUnsyncedTasks(true)
                repo.saveTasksLocally(merged)
                // These Sheet changes are now taken into account; anything newer raises a new conflict
                repo.prefs.saveLastSheetValuesJson(remoteJson)
                needsSnapshot = true
                _driveRuntime.update { it.copy(isSyncing = false, isDirty = true, syncLabel = "Merged locally") }
                emitToast("Merged ${merged.size} tasks — saving to Drive…", ToastKind.SUCCESS)
                saveToDrive(manual = false)
            }.onFailure { err ->
                _driveRuntime.update { it.copy(isSyncing = false, syncLabel = "Merge failed") }
                emitToast("Could not merge: ${err.message}", ToastKind.ERROR)
            }
        } }
    }

    fun resolveConflictOverwrite() {
        _showConflictDialog.value = false
        saveToDrive(manual = true, forceOverwrite = true)
    }

    fun dismissConflictDialog() {
        _showConflictDialog.value = false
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
        viewModelScope.launch { taskSyncMutex.withLock {
            if (snapshot.isLocal) {
                val current = uiState.value.allTasks
                repo.createLocalSnapshot(current, "Pre-restore ")
                val restored = repo.decodeSnapshotTasks(snapshot.tasksJson)
                pushTaskUndo(current)
                commitTasksChange(restored)
                emitToast("Local version restored", ToastKind.SUCCESS)
                return@launch
            }
            val sheetId = currentPrefs.connectedSheetId
            if (repo.oauth.accessToken == null || sheetId.isBlank()) return@launch
            _versionsLoading.value = true
            taskWriteJob?.join()
            val current = repo.currentTasks()
            repo.createLocalSnapshot(current, "Pre-restore ")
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
                repo.saveTasksLocally(tasks)
                repo.prefs.setHasUnsyncedTasks(false)
                repo.prefs.saveLastSheetValuesJson(rawJson)
                _driveRuntime.update { it.copy(isDirty = false) }
                pushTaskUndo(current)
                loadVersionHistory()
                emitToast("Version restored from Drive", ToastKind.SUCCESS)
            }.onFailure { err ->
                emitToast("Restore failed: ${err.message}", ToastKind.ERROR)
            }
            _versionsLoading.value = false
        } }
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

    fun newNovaTab(
        name: String? = null,
        content: String = "",
        lang: NovaLanguage = NovaLanguage.TEXT,
        isDraft: Boolean = (name == null)
    ) {
        val prevTab = _novaTabs.value.getOrNull(_activeNovaIndex.value)
        if (prevTab != null) lastActiveNovaTabId = prevTab.id
        val tabName = name ?: "Untitled ${untitledSeq++}"
        val created = NovaTab(
            id = UUID.randomUUID().toString(),
            name = tabName,
            content = content,
            savedContent = if (isDraft) "" else content,
            langId = lang.id,
            position = _novaTabs.value.size,
            isMinimized = false,
            isDraft = isDraft
        )
        _novaTabs.update { it + created }
        _activeNovaIndex.value = _novaTabs.value.lastIndex
        _novaRemoteVersion.update { it + 1L }
        refreshNovaUndoRedoState()
        persistNovaSoon()
    }

    fun switchNovaTab(index: Int) {
        val list = _novaTabs.value
        if (index !in list.indices) return
        val prev = list.getOrNull(_activeNovaIndex.value)
        if (prev != null && index != _activeNovaIndex.value) {
            lastActiveNovaTabId = prev.id
        }
        if (list[index].isMinimized) {
            _novaTabs.update { cur ->
                cur.mapIndexed { i, t -> if (i == index) t.copy(isMinimized = false) else t }
            }
            viewModelScope.launch { repo.saveNovaTabsLocally(_novaTabs.value) }
        }
        _activeNovaIndex.value = index
        _novaRemoteVersion.update { it + 1L }
        refreshNovaUndoRedoState()
        if (_novaFind.value.isOpen) recomputeNovaMatches()
        viewModelScope.launch {
            repo.prefs.saveNovaState(_activeNovaIndex.value, untitledSeq, currentPrefs.novaSettings)
        }
    }

    fun switchToLastNovaTab() {
        val list = _novaTabs.value
        val targetById = lastActiveNovaTabId?.let { id -> list.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 && it != _activeNovaIndex.value }
        val fallback = targetById
            ?: list.indices.firstOrNull { !list[it].isMinimized && it != _activeNovaIndex.value }
            ?: if (list.size > 1) (if (_activeNovaIndex.value == list.lastIndex) 0 else list.lastIndex) else -1
        if (fallback >= 0) {
            switchNovaTab(fallback)
        } else {
            emitToast("No other tab to switch to", ToastKind.INFO)
        }
    }

    fun renameNovaTab(index: Int, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty() || index !in _novaTabs.value.indices) return
        val detectedLang = NovaLanguage.fromFileName(clean)
        _novaTabs.update { list ->
            list.mapIndexed { idx, t ->
                if (idx == index) {
                    val nextLang = if (clean.contains('.') && detectedLang != NovaLanguage.TEXT) detectedLang.id else t.langId
                    t.copy(name = clean, langId = nextLang, isDraft = false)
                } else t
            }
        }
        persistNovaSoon()
        val connected = repo.oauth.accessToken != null && currentPrefs.connectedSheetId.isNotBlank()
        if (connected) {
            requestNovaSync(NovaSyncReason.EDIT)
            emitToast("Renamed to \"$clean\" & saving to Drive", ToastKind.SUCCESS)
        } else {
            emitToast("Renamed to \"$clean\"", ToastKind.SUCCESS)
        }
    }

    fun saveNovaTabToDrive(index: Int = _activeNovaIndex.value) {
        val list = _novaTabs.value
        if (index !in list.indices) return
        val target = list[index]
        _novaTabs.update { cur ->
            cur.mapIndexed { i, t -> if (i == index) t.copy(savedContent = t.content, isDraft = false) else t }
        }
        viewModelScope.launch {
            repo.saveNovaTabsLocally(_novaTabs.value)
        }
        val connected = repo.oauth.accessToken != null && currentPrefs.connectedSheetId.isNotBlank()
        if (connected) {
            syncNovaManually()
        } else {
            emitToast("Saved \"${target.name}\" locally (connect Drive to cloud-sync)", ToastKind.SUCCESS)
        }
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

    fun minimizeNovaTab(index: Int) {
        val current = _novaTabs.value
        if (index !in current.indices) return
        val target = current[index]
        val updated = current.mapIndexed { idx, t -> if (idx == index) t.copy(isMinimized = true) else t }
        _novaTabs.value = updated
        val openIndices = updated.indices.filter { !updated[it].isMinimized }
        if (openIndices.isEmpty()) {
            newNovaTab(name = null, content = "", lang = NovaLanguage.TEXT, isDraft = true)
        } else if (index == _activeNovaIndex.value) {
            val nextIdx = openIndices.firstOrNull { it > index } ?: openIndices.last()
            _activeNovaIndex.value = nextIdx
            _novaRemoteVersion.update { it + 1L }
            refreshNovaUndoRedoState()
        }
        viewModelScope.launch {
            repo.saveNovaTabsLocally(_novaTabs.value)
            repo.prefs.saveNovaState(_activeNovaIndex.value, untitledSeq, currentPrefs.novaSettings)
        }
        emitToast("Minimized \"${target.name}\" — open anytime in File → All Files", ToastKind.INFO)
    }

    fun closeNovaTab(index: Int) = minimizeNovaTab(index)

    fun deleteNovaTabPermanently(index: Int) {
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
                position = 0,
                isMinimized = false,
                isDraft = true
            )
            _novaTabs.value = listOf(fresh)
            _activeNovaIndex.value = 0
        } else {
            val reindexed = mutable.mapIndexed { idx, t -> t.copy(position = idx) }.toMutableList()
            if (reindexed.all { it.isMinimized }) {
                reindexed[0] = reindexed[0].copy(isMinimized = false)
            }
            _novaTabs.value = reindexed
            val activeIdx = _activeNovaIndex.value
            _activeNovaIndex.value = when {
                index < activeIdx -> activeIdx - 1
                activeIdx >= reindexed.size -> reindexed.lastIndex
                else -> activeIdx
            }
        }
        _novaRemoteVersion.update { it + 1L }
        refreshNovaUndoRedoState()
        persistNovaSoon()
        emitToast("Deleted \"${removed.name}\"", ToastKind.INFO)
    }

    fun updateNovaContent(newContent: String, recordUndo: Boolean = true, forceSyncEditor: Boolean = false) {
        val idx = _activeNovaIndex.value
        val cur = _novaTabs.value.getOrNull(idx) ?: return
        if (cur.content == newContent) return
        if (recordUndo) {
            val nowMs = System.currentTimeMillis()
            val deltaLen = kotlin.math.abs(newContent.length - cur.content.length)
            val hitNewline = newContent.length > cur.content.length && newContent.endsWith("\n") && !cur.content.endsWith("\n")
            val shouldSnap = (nowMs - lastNovaUndoRecordMs > 800L) || deltaLen > 12 || hitNewline
            val uStack = novaUndoStacks.getOrPut(cur.id) { ArrayDeque() }
            if (shouldSnap && uStack.lastOrNull() != cur.content) {
                uStack.addLast(cur.content)
                if (uStack.size > 60) uStack.removeFirst()
                lastNovaUndoRecordMs = nowMs
            } else if (uStack.isEmpty()) {
                uStack.addLast(cur.content)
                lastNovaUndoRecordMs = nowMs
            }
            novaRedoStacks[cur.id]?.clear()
        }
        _novaTabs.update { list ->
            list.mapIndexed { i, t -> if (i == idx) t.copy(content = newContent) else t }
        }
        if (forceSyncEditor) {
            _novaRemoteVersion.update { it + 1L }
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
        lastNovaUndoRecordMs = 0L
        updateNovaContent(prev, recordUndo = false, forceSyncEditor = true)
    }

    fun redoNova() {
        val cur = uiState.value.activeNovaTab ?: return
        val rStack = novaRedoStacks[cur.id] ?: return
        if (rStack.isEmpty()) return
        novaUndoStacks.getOrPut(cur.id) { ArrayDeque() }.addLast(cur.content)
        val next = rStack.removeLast()
        lastNovaUndoRecordMs = 0L
        updateNovaContent(next, recordUndo = false, forceSyncEditor = true)
    }

    fun resolveNovaConflicts(choice: String) {
        val cur = uiState.value.activeNovaTab ?: return
        if (!NovaSyncMerger.hasConflictMarkers(cur.content)) return
        val resolved = NovaSyncMerger.resolveConflictMarkers(cur.content, choice)
        updateNovaContent(resolved, recordUndo = true, forceSyncEditor = true)
        val label = when (choice) {
            "mobile" -> "Kept Mobile edits"
            "web" -> "Kept Web edits"
            else -> "Kept Both edits"
        }
        emitToast(label, ToastKind.SUCCESS)
    }

    fun openOrCreateNoteForTask(task: TaskItem) {
        val rawTitle = task.project.ifBlank { task.description.lineSequence().firstOrNull().orEmpty() }
            .replace(Regex("[\\\\/:*?\"<>|]"), "-")
            .trim()
            .take(48)
            .ifBlank { "Task Note" }
        val targetName = if (rawTitle.endsWith(".md", ignoreCase = true)) rawTitle else "$rawTitle.md"
        val existingIdx = _novaTabs.value.indexOfFirst {
            it.name.trim().equals(targetName, ignoreCase = true) ||
                it.name.trim().equals(rawTitle, ignoreCase = true)
        }
        if (existingIdx >= 0) {
            _activeNovaIndex.value = existingIdx
            refreshNovaUndoRedoState()
        } else {
            val header = buildString {
                append("# ").append(rawTitle).append("\n\n")
                if (task.customer.isNotBlank()) append("- **Customer:** ").append(task.customer).append("\n")
                if (task.ic.isNotBlank()) append("- **IC / Device:** ").append(task.ic).append("\n")
                if (task.date.isNotBlank()) append("- **Date:** ").append(task.date).append("\n")
                if (task.followUp.isNotBlank()) append("- **Follow-up:** ").append(task.followUp).append("\n")
                if (task.description.isNotBlank()) append("\n## Notes\n\n").append(task.description).append("\n")
            }
            newNovaTab(name = targetName, content = header, lang = NovaLanguage.MARKDOWN)
        }
        _novaRemoteVersion.update { it + 1L }
        _activeSection.value = MainSection.NOVAPAD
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
        val order = listOf(NovaTheme.LIGHT, NovaTheme.DARK, NovaTheme.AMOLED, NovaTheme.SEPIA, NovaTheme.NORD)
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
            novaSyncDebounceJob?.cancel()
            novaSyncDebounceJob = null
            val fresh = repo.resetNovaWorkspace()
            repo.prefs.clearNovaSyncMeta()
            novaBaseSheetId = ""
            novaBaseTabs = null
            novaBaseUpdatedAt = null
            novaLocalDirty = false
            _novaSyncError.value = null
            novaUndoStacks.clear()
            novaRedoStacks.clear()
            untitledSeq = 1
            _novaTabs.value = fresh
            _activeNovaIndex.value = 0
            _novaRemoteVersion.update { it + 1L }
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
        _novaRemoteVersion.update { it + 1L }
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

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun buildNovaHtmlExport(): String {
        val tab = uiState.value.activeNovaTab ?: return ""
        val safeTitle = escapeHtml(tab.name)
        val escapedBody = escapeHtml(tab.content)
        val bodyHtml = if (tab.language == NovaLanguage.MARKDOWN) {
            tab.content.split("\n").joinToString("\n") { line ->
                val trimmed = line.trimStart()
                when {
                    trimmed.startsWith("### ") -> "<h3>${escapeHtml(trimmed.drop(4))}</h3>"
                    trimmed.startsWith("## ") -> "<h2>${escapeHtml(trimmed.drop(3))}</h2>"
                    trimmed.startsWith("# ") -> "<h1>${escapeHtml(trimmed.drop(2))}</h1>"
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") -> "<p>&bull; ${escapeHtml(trimmed.drop(2))}</p>"
                    trimmed.startsWith("> ") -> "<blockquote>${escapeHtml(trimmed.drop(2))}</blockquote>"
                    trimmed.isEmpty() -> "<br>"
                    else -> "<p>${escapeHtml(line)}</p>"
                }
            }
        } else {
            "<pre>$escapedBody</pre>"
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>$safeTitle</title>
              <style>body{font-family:-apple-system,Segoe UI,Roboto,sans-serif;line-height:1.65;color:#2C2C2B;max-width:760px;margin:40px auto;padding:0 20px}pre{background:#F9F8F7;border:1px solid #E6E5E3;border-radius:8px;padding:14px;overflow-x:auto;white-space:pre-wrap}blockquote{border-left:3px solid #D0D7DE;margin:8px 0;padding-left:12px;color:#57606A}</style>
            </head>
            <body><h2>$safeTitle</h2>$bodyHtml</body>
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
        updateNovaContent(updated, forceSyncEditor = true)
    }

    fun replaceAllMatches() {
        val f = _novaFind.value
        val text = uiState.value.activeNovaTab?.content ?: return
        val re = NovaEngine.buildFindRegex(f.query, f.matchCase, f.wholeWord, f.useRegex) ?: return
        val count = f.matches.size
        if (count == 0) return
        val updated = re.replace(text) { f.replacement }
        updateNovaContent(updated, forceSyncEditor = true)
        emitToast("Replaced $count occurrence(s)", ToastKind.SUCCESS)
    }

    // ---- NovaPad Persistence & Conflict-Free Live Sheet Sync ----

    private fun startNovaLivePollingLoop() {
        novaPollingJob?.cancel()
        novaPollingJob = viewModelScope.launch {
            while (isActive) {
                val intervalMs = if (_activeSection.value == MainSection.NOVAPAD) 2_500L else 6_000L
                delay(intervalMs)
                if (!isAppForeground || novaSyncInFlight || _pendingNovaConflicts.value.isNotEmpty()) continue
                val prefs = currentPrefs
                val sheetId = prefs.connectedSheetId
                if (sheetId.isBlank() || repo.oauth.accessToken == null || prefs.signedOutExplicitly) continue
                checkRemoteUpdatesAndSync(NovaSyncReason.POLL)
            }
        }
    }

    /**
     * Live change check: inspects Drive `modifiedTime` every 2.5s (NovaPad) / 6s (Tracker)
     * with a periodic 4-tick fallback so Drive metadata lag never delays live updates.
     */
    private suspend fun checkRemoteUpdatesAndSync(reason: NovaSyncReason) {
        val prefs = currentPrefs
        val sheetId = prefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null || prefs.signedOutExplicitly) return
        if (_pendingNovaConflicts.value.isNotEmpty() && reason == NovaSyncReason.POLL) return

        val remoteMod = runCatching {
            repo.drive.fetchSpreadsheetModifiedTime(sheetId, prefs.oauthClientId, prefs.oauthClientSecret)
        }.onFailure { err ->
            if (err is CancellationException) throw err
            if ((err as? GoogleApiException)?.httpCode == 401) {
                _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
            }
        }.getOrNull()

        val modChanged = remoteMod != null && remoteMod != lastKnownSheetModifiedTime
        if (remoteMod != null) {
            lastKnownSheetModifiedTime = remoteMod
        }

        novaPollTickCount += 1
        val forcePeriodicNovaCheck = reason == NovaSyncReason.POLL && _activeSection.value == MainSection.NOVAPAD && novaPollTickCount % 4 == 0

        if (modChanged || forcePeriodicNovaCheck || novaLocalDirty || remoteMod == null) {
            requestNovaSync(reason)
        }

        if (modChanged || remoteMod == null) {
            checkRemoteTaskUpdates(sheetId, prefs)
        }
    }

    private suspend fun checkRemoteTaskUpdates(sheetId: String, prefs: StoredAppPreferences) {
        if (_driveRuntime.value.isSyncing) return
        taskSyncMutex.withLock { runCatching {
            repo.drive.loadTaskRows(sheetId, prefs.connectedTaskTabTitle, prefs.oauthClientId, prefs.oauthClientSecret)
        }.onSuccess { (remoteTasks, rawJson) ->
            // The user may have switched to another Sheet just before this read
            taskWriteJob?.join()
            val stored = storedPrefs()
            if (stored.connectedSheetId != sheetId) return@onSuccess
            val base = stored.lastSyncedSheetValuesJson
            val dirty = _driveRuntime.value.isDirty
            if (if (dirty) TaskMerge.sheetChanged(base, TaskMerge.parseRows(rawJson)) else rawJson != base) {
                if (!dirty) {
                    repo.prefs.saveLastSheetValuesJson(rawJson)
                    repo.saveTasksLocally(remoteTasks)
                    _remoteTasksAvailable.value = false
                } else {
                    _remoteTasksAvailable.value = true
                    _showConflictDialog.value = true
                }
            }
        } }
    }

    fun syncNovaManually() {
        val sheetId = currentPrefs.connectedSheetId
        if (repo.oauth.accessToken == null || sheetId.isBlank()) {
            emitToast("Connect Google Drive in Settings to sync NovaPad", ToastKind.INFO)
            return
        }
        novaSyncDebounceJob?.cancel()
        novaSyncDebounceJob = null
        viewModelScope.launch {
            val tabs = _novaTabs.value
            repo.saveNovaTabsLocally(tabs)
            requestNovaSync(NovaSyncReason.MANUAL)
        }
    }

    private fun persistNovaSoon() {
        novaEditSeq += 1L
        novaLocalDirty = true
        _novaSaving.value = true
        _novaSaveLabel.value = "Saving…"

        novaAutoSaveJob?.cancel()
        novaAutoSaveJob = viewModelScope.launch {
            val localDelay = currentPrefs.novaSettings.autoSaveDelayMs.coerceIn(250L, 600L)
            delay(localDelay)
            val tabs = _novaTabs.value
            repo.saveNovaTabsLocally(tabs)
            repo.prefs.saveNovaState(_activeNovaIndex.value, untitledSeq, currentPrefs.novaSettings)
            val sheetId = currentPrefs.connectedSheetId
            if (sheetId.isNotBlank()) {
                repo.prefs.saveNovaSyncMeta(
                    NovaSyncMeta(
                        sheetId = sheetId,
                        baseTabs = if (novaBaseSheetId == sheetId) novaBaseTabs.orEmpty() else emptyList(),
                        baseUpdatedAt = if (novaBaseSheetId == sheetId) novaBaseUpdatedAt else null,
                        localDirty = true,
                        localUpdatedAtMs = System.currentTimeMillis()
                    )
                )
            }
            if (repo.oauth.accessToken == null || sheetId.isBlank()) {
                _novaSaving.value = false
                _novaSaveLabel.value = "All changes saved"
            }
        }

        val sheetId = currentPrefs.connectedSheetId
        if (repo.oauth.accessToken != null && sheetId.isNotBlank()) {
            // Decouple debounce timer from network execution so typing never cancels an in-flight HTTP push (Bug A-02 fix)
            novaSyncDebounceJob?.cancel()
            novaSyncDebounceJob = viewModelScope.launch {
                delay(650L)
                requestNovaSync(NovaSyncReason.EDIT)
            }
        }
    }

    private fun queuePendingNovaSync(reason: NovaSyncReason) {
        val existing = novaPendingSyncReason
        novaPendingSyncReason = when {
            reason == NovaSyncReason.MANUAL -> NovaSyncReason.MANUAL
            reason == NovaSyncReason.EDIT && existing != NovaSyncReason.MANUAL -> NovaSyncReason.EDIT
            existing == null -> reason
            else -> existing
        }
    }

    private fun requestNovaSync(
        reason: NovaSyncReason,
        sheetIdOverride: String? = null,
        preloadedTabs: List<SheetTabMeta>? = null
    ) {
        if (novaSyncInFlight) {
            queuePendingNovaSync(reason)
            return
        }
        viewModelScope.launch {
            syncNovaWithSheet(
                reason = reason,
                sheetIdOverride = sheetIdOverride,
                preloadedTabs = preloadedTabs
            )
        }
    }

    private suspend fun syncNovaWithSheet(
        reason: NovaSyncReason,
        sheetIdOverride: String? = null,
        preloadedTabs: List<SheetTabMeta>? = null
    ) {
        val sheetId = sheetIdOverride?.takeIf { it.isNotBlank() } ?: currentPrefs.connectedSheetId
        if (sheetId.isBlank() || repo.oauth.accessToken == null) return
        if (novaSyncInFlight) {
            queuePendingNovaSync(reason)
            return
        }

        novaSyncMutex.withLock {
            novaSyncInFlight = true
            val seqAtStart = novaEditSeq
            val showBusyIndicator = reason == NovaSyncReason.EDIT || reason == NovaSyncReason.MANUAL
            if (showBusyIndicator) {
                _novaSaving.value = true
                _novaSaveLabel.value = if (reason == NovaSyncReason.MANUAL) "Syncing with Sheet…" else "Saving to Sheet…"
            }

            try {
                val localTabs = _novaTabs.value
                val activeTabIdBefore = localTabs.getOrNull(_activeNovaIndex.value)?.id
                val activeTabNameBefore = localTabs.getOrNull(_activeNovaIndex.value)?.name?.trim()?.lowercase()
                val baseForSheet = if (novaBaseSheetId == sheetId) novaBaseTabs else null

                val syncResult = repo.drive.syncNotesWithThreeWayMerge(
                    sheetId = sheetId,
                    localTabs = localTabs,
                    baseTabs = baseForSheet,
                    localDirty = novaLocalDirty,
                    clientId = currentPrefs.oauthClientId,
                    clientSecret = currentPrefs.oauthClientSecret,
                    knownTabs = preloadedTabs
                )

                novaConsecutiveFailures = 0
                _novaSyncError.value = null

                // If both phone and web edited the same note, ask the user which changes to keep BEFORE pushing!
                if (syncResult.pendingConflicts.isNotEmpty()) {
                    pendingNovaConflictTabs = syncResult.mergedTabs
                    pendingNovaConflictUpdatedAt = syncResult.updatedAt
                    _pendingNovaConflicts.value = syncResult.pendingConflicts
                    _novaSaving.value = false
                    _novaSaveLabel.value = "Conflict — choose version"
                    return@withLock
                }

                novaBaseSheetId = sheetId
                novaBaseTabs = syncResult.mergedTabs
                novaBaseUpdatedAt = syncResult.updatedAt

                if (syncResult.pushed) {
                    lastKnownSheetModifiedTime = runCatching {
                        repo.drive.fetchSpreadsheetModifiedTime(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                    }.getOrNull() ?: lastKnownSheetModifiedTime
                }

                // If the user kept typing while the request was in flight, never clobber their typing;
                // save the merged snapshot as the new base and schedule an immediate follow-up sync.
                if (novaEditSeq != seqAtStart) {
                    novaLocalDirty = true
                    repo.prefs.saveNovaSyncMeta(
                        NovaSyncMeta(
                            sheetId = sheetId,
                            baseTabs = syncResult.mergedTabs,
                            baseUpdatedAt = syncResult.updatedAt,
                            localDirty = true,
                            localUpdatedAtMs = System.currentTimeMillis()
                        )
                    )
                    queuePendingNovaSync(NovaSyncReason.EDIT)
                    return@withLock
                }

                novaLocalDirty = false
                val minimizedIds = localTabs.filter { it.isMinimized }.map { it.id }.toSet()
                val minimizedNames = localTabs.filter { it.isMinimized }.map { it.name.trim().lowercase() }.toSet()
                val rawFinalTabs = syncResult.mergedTabs.map { t ->
                    val keepMin = t.id in minimizedIds || t.name.trim().lowercase() in minimizedNames
                    t.copy(isMinimized = keepMin, isDraft = false)
                }
                val finalTabs = if (rawFinalTabs.isNotEmpty() && rawFinalTabs.all { it.isMinimized }) {
                    rawFinalTabs.mapIndexed { i, t -> if (i == 0) t.copy(isMinimized = false) else t }
                } else {
                    rawFinalTabs
                }
                if (syncResult.changedLocally || syncResult.pushed) {
                    _novaTabs.value = finalTabs
                    val nextActive = finalTabs.indexOfFirst { it.id == activeTabIdBefore }
                        .takeIf { it >= 0 }
                        ?: finalTabs.indexOfFirst { it.name.trim().lowercase() == activeTabNameBefore }
                            .takeIf { it >= 0 }
                        ?: _activeNovaIndex.value.coerceIn(0, (finalTabs.size - 1).coerceAtLeast(0))
                    _activeNovaIndex.value = nextActive
                    if (syncResult.changedLocally) {
                        _novaRemoteVersion.update { it + 1L }
                    }
                    refreshNovaUndoRedoState()
                    if (_novaFind.value.isOpen) recomputeNovaMatches()
                    repo.saveNovaTabsLocally(finalTabs)
                }

                repo.prefs.saveNovaSyncMeta(
                    NovaSyncMeta(
                        sheetId = sheetId,
                        baseTabs = finalTabs,
                        baseUpdatedAt = syncResult.updatedAt,
                        localDirty = false,
                        localUpdatedAtMs = System.currentTimeMillis()
                    )
                )

                _novaSaving.value = false
                when {
                    syncResult.conflictCount > 0 -> {
                        _novaSaveLabel.value = "Merged (check conflict)"
                        emitToast("Merged simultaneous mobile & web edits — review conflict banner in NovaPad", ToastKind.INFO)
                    }
                    syncResult.changedLocally -> {
                        _novaSaveLabel.value = if (syncResult.pushed) "Merged & synced" else "Updated from Sheet"
                        if (reason == NovaSyncReason.POLL || reason == NovaSyncReason.FOCUS ||
                            reason == NovaSyncReason.TAB_OPEN || reason == NovaSyncReason.MANUAL
                        ) {
                            emitToast("NovaPad updated from Google Sheet", ToastKind.SUCCESS)
                        }
                    }
                    syncResult.pushed -> {
                        _novaSaveLabel.value = "Synced to Sheet"
                        if (reason == NovaSyncReason.MANUAL) {
                            emitToast("NovaPad synced with Google Sheet", ToastKind.SUCCESS)
                        }
                    }
                    reason == NovaSyncReason.MANUAL -> {
                        _novaSaveLabel.value = "Synced with Sheet"
                        emitToast("NovaPad is already up to date with Google Sheet", ToastKind.SUCCESS)
                    }
                    reason == NovaSyncReason.CONNECT -> {
                        _novaSaveLabel.value = "Synced with Sheet"
                    }
                }
            } catch (err: CancellationException) {
                throw err
            } catch (err: Throwable) {
                _novaSaving.value = false
                novaConsecutiveFailures += 1
                val apiErr = err as? GoogleApiException
                val errMsg = err.message ?: "Network error"
                _novaSyncError.value = errMsg
                if (apiErr?.httpCode == 401) {
                    _driveRuntime.update { it.copy(isSignedIn = false, sessionExpired = true) }
                    _novaSaveLabel.value = "Session expired — sign in"
                } else if (apiErr?.httpCode == 429) {
                    _novaSaveLabel.value = "Rate limited — retrying"
                } else {
                    _novaSaveLabel.value = "Sync failed — tap Sync"
                }
                if (showBusyIndicator || reason == NovaSyncReason.CONNECT || novaConsecutiveFailures >= 2) {
                    emitToast("Notes sync failed: $errMsg", ToastKind.ERROR)
                }
            } finally {
                novaSyncInFlight = false
            }
        }

        val nextReason = novaPendingSyncReason
        novaPendingSyncReason = null
        if (nextReason != null && repo.oauth.accessToken != null && currentPrefs.connectedSheetId.isNotBlank()) {
            requestNovaSync(nextReason)
        }
    }

    // ---- Internal combine helpers ----
    private data class BaseData(
        val tasks: List<TaskItem>,
        val trash: List<TrashedTask>,
        val localSnapshots: List<VersionSnapshot>,
        val prefs: StoredAppPreferences
    )

    private data class TrackerUiMeta(
        val section: MainSection,
        val viewMode: TrackerViewMode,
        val filters: TaskFilters,
        val selectedIds: Set<String>,
        val drive: DriveSyncState,
        val undoRedo: Pair<Boolean, Boolean>,
        val pendingEditTaskId: String?
    )

    private data class DialogStates(
        val versions: List<VersionSnapshot>,
        val versionsLoading: Boolean,
        val driveFiles: List<DriveFileEntry>,
        val driveFilesLoading: Boolean,
        val showConflict: Boolean,
        val showSetup: Boolean,
        val showPicker: Boolean,
        val xlsxId: String?
    )

    fun resolvePendingNovaConflicts(choice: String) {
        val conflicts = _pendingNovaConflicts.value
        val sheetId = currentPrefs.connectedSheetId
        if (conflicts.isEmpty()) return
        val byId = conflicts.associateBy { it.tabId }
        val byName = conflicts.associateBy { it.tabName.trim().lowercase() }
        val localTabs = _novaTabs.value
        val minimizedIds = localTabs.filter { it.isMinimized }.map { it.id }.toSet()
        val minimizedNames = localTabs.filter { it.isMinimized }.map { it.name.trim().lowercase() }.toSet()
        val resolved = pendingNovaConflictTabs.mapIndexed { idx, t ->
            val c = byId[t.id] ?: byName[t.name.trim().lowercase()]
            val nextContent = when {
                c == null -> t.content
                choice == "mobile" -> c.localContent
                choice == "web" -> c.remoteContent
                else -> c.localContent + "\n\n--- (Other Device) ---\n\n" + c.remoteContent
            }
            val keepMin = t.id in minimizedIds || t.name.trim().lowercase() in minimizedNames
            t.copy(
                content = nextContent,
                savedContent = nextContent,
                position = idx,
                isMinimized = keepMin,
                isDraft = false
            )
        }
        _pendingNovaConflicts.value = emptyList()
        pendingNovaConflictTabs = emptyList()
        novaLocalDirty = false
        _novaTabs.value = resolved
        _novaRemoteVersion.update { it + 1L }
        refreshNovaUndoRedoState()
        _novaSaving.value = true
        _novaSaveLabel.value = "Saving resolved note…"

        viewModelScope.launch {
            repo.saveNovaTabsLocally(resolved)
            if (sheetId.isNotBlank() && repo.oauth.accessToken != null) {
                runCatching {
                    val push = repo.drive.pushNotesToSheetAndDrive(
                        sheetId = sheetId,
                        tabs = resolved,
                        clientId = currentPrefs.oauthClientId,
                        clientSecret = currentPrefs.oauthClientSecret
                    )
                    novaBaseSheetId = sheetId
                    novaBaseTabs = resolved
                    novaBaseUpdatedAt = push.updatedAt
                    lastKnownSheetModifiedTime = runCatching {
                        repo.drive.fetchSpreadsheetModifiedTime(sheetId, currentPrefs.oauthClientId, currentPrefs.oauthClientSecret)
                    }.getOrNull() ?: lastKnownSheetModifiedTime
                    repo.prefs.saveNovaSyncMeta(
                        NovaSyncMeta(
                            sheetId = sheetId,
                            baseTabs = resolved,
                            baseUpdatedAt = push.updatedAt,
                            localDirty = false,
                            localUpdatedAtMs = System.currentTimeMillis()
                        )
                    )
                    _novaSaving.value = false
                    _novaSaveLabel.value = "Synced to Sheet"
                    val label = when (choice) {
                        "mobile" -> "Kept phone changes & synced to Drive"
                        "web" -> "Kept Web / Drive changes"
                        else -> "Combined both changes & synced to Drive"
                    }
                    emitToast(label, ToastKind.SUCCESS)
                }.onFailure { err ->
                    _novaSaving.value = false
                    novaLocalDirty = true
                    _novaSaveLabel.value = "Retry sync"
                    emitToast(err.message ?: "Failed to sync resolved note", ToastKind.ERROR)
                }
            } else {
                _novaSaving.value = false
                _novaSaveLabel.value = "All changes saved"
            }
        }
    }

    private data class NovaUiBundle(
        val tabs: List<NovaTab>,
        val activeIndex: Int,
        val previewOpen: Boolean,
        val zenMode: Boolean,
        val saveLabel: String,
        val saving: Boolean,
        val find: NovaFindState,
        val undoRedo: Pair<Boolean, Boolean>,
        val remoteVersion: Long,
        val syncError: String?,
        val remoteTasksAvailable: Boolean,
        val pendingNovaConflicts: List<com.example.util.NovaTabConflict>
    )
}
