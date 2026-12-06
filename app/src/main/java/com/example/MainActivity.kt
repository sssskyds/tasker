package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.GoogleOAuthManager
import com.example.model.MainSection
import com.example.ui.nova.NovaPadScreen
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.TaskTrackerTheme
import com.example.ui.tracker.ChoiceListsBottomSheet
import com.example.ui.tracker.DrivePickerDialog
import com.example.ui.tracker.GoogleSetupAndConnectSheet
import com.example.ui.tracker.TaskTrackerScreen
import com.example.ui.tracker.TrashBottomSheet
import com.example.ui.tracker.VersionsBottomSheet
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleOAuthIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val windowSize = calculateWindowSizeClass(this)
            val isExpanded = windowSize.widthSizeClass == WindowWidthSizeClass.Expanded

            TaskTrackerTheme(darkTheme = state.trackerDarkMode) {
                DailyTaskTrackerApp(
                    state = state,
                    viewModel = viewModel,
                    isExpandedScreen = isExpanded
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onAppResumed()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val data: Uri = intent?.data ?: return
        if (GoogleOAuthManager.isOAuthRedirectUri(data)) {
            intent.data = null
            viewModel.handleOAuthRedirect(data)
        }
    }
}

@Composable
private fun DailyTaskTrackerApp(
    state: MainUiState,
    viewModel: MainViewModel,
    isExpandedScreen: Boolean
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showVersionsSheet by remember { mutableStateOf(false) }
    var showListsSheet by remember { mutableStateOf(false) }
    var showTrashSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { ev ->
            snackbarHostState.showSnackbar(ev.message)
        }
    }

    // Back handler: exit NovaPad zen mode -> return to Tracker
    BackHandler(enabled = state.novaZenMode || state.activeSection == MainSection.NOVAPAD) {
        when {
            state.novaZenMode -> viewModel.toggleNovaZenMode()
            state.activeSection == MainSection.NOVAPAD -> viewModel.switchSection(MainSection.TRACKER)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (!state.novaZenMode) {
                AppTopHeader(
                    state = state,
                    onPickSheet = { viewModel.openDrivePicker() },
                    onOpenVersions = {
                        viewModel.loadVersionHistory()
                        showVersionsSheet = true
                    },
                    onOpenSettings = { viewModel.openSetupSheet(true) },
                    onToggleDark = { viewModel.toggleTrackerDarkMode() }
                )
            }
        },
        bottomBar = {
            if (!isExpandedScreen && !state.novaZenMode) {
                NavigationBar {
                    NavigationBarItem(
                        selected = state.activeSection == MainSection.TRACKER,
                        onClick = { viewModel.switchSection(MainSection.TRACKER) },
                        icon = { Icon(Icons.Outlined.TaskAlt, contentDescription = "Task Tracker") },
                        label = { Text("Task Tracker") },
                        modifier = Modifier.testTag("nav_tracker_tab")
                    )
                    NavigationBarItem(
                        selected = state.activeSection == MainSection.NOVAPAD,
                        onClick = { viewModel.switchSection(MainSection.NOVAPAD) },
                        icon = { Icon(Icons.Outlined.EditNote, contentDescription = "NovaPad") },
                        label = { Text("NovaPad") },
                        modifier = Modifier.testTag("nav_novapad_tab")
                    )
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isExpandedScreen && !state.novaZenMode) {
                NavigationRail {
                    NavigationRailItem(
                        selected = state.activeSection == MainSection.TRACKER,
                        onClick = { viewModel.switchSection(MainSection.TRACKER) },
                        icon = { Icon(Icons.Outlined.TaskAlt, contentDescription = "Task Tracker") },
                        label = { Text("Tracker") }
                    )
                    NavigationRailItem(
                        selected = state.activeSection == MainSection.NOVAPAD,
                        onClick = { viewModel.switchSection(MainSection.NOVAPAD) },
                        icon = { Icon(Icons.Outlined.EditNote, contentDescription = "NovaPad") },
                        label = { Text("NovaPad") }
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                when (state.activeSection) {
                    MainSection.TRACKER -> TaskTrackerScreen(
                        state = state,
                        viewModel = viewModel,
                        onOpenVersions = {
                            viewModel.loadVersionHistory()
                            showVersionsSheet = true
                        },
                        onOpenLists = { showListsSheet = true },
                        onOpenTrash = { showTrashSheet = true }
                    )
                    MainSection.NOVAPAD -> NovaPadScreen(
                        state = state,
                        viewModel = viewModel,
                        isExpandedScreen = isExpandedScreen,
                        onShowMessage = { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    )
                }
            }
        }
    }

    if (showVersionsSheet) {
        VersionsBottomSheet(
            versions = state.versions,
            isLoading = state.versionsLoading,
            isDriveConnected = state.drive.isSignedIn && state.drive.sheetId.isNotBlank(),
            onDismiss = { showVersionsSheet = false },
            onCreateLocalSnapshot = { viewModel.createManualLocalSnapshot() },
            onRestore = { snap -> viewModel.restoreVersion(snap) },
            onDelete = { snap -> viewModel.deleteVersion(snap) }
        )
    }

    if (showListsSheet) {
        ChoiceListsBottomSheet(
            choiceLists = state.choiceLists,
            isDriveConnected = state.drive.isSignedIn && state.drive.sheetId.isNotBlank(),
            onDismiss = { showListsSheet = false },
            onApplyLocal = { viewModel.applyChoiceListsLocally(it) },
            onSaveDrive = { viewModel.saveChoiceListsToDrive(it) }
        )
    }

    if (showTrashSheet) {
        TrashBottomSheet(
            trash = state.trash,
            onDismiss = { showTrashSheet = false },
            onRestore = { viewModel.restoreFromTrash(it) },
            onDeletePermanent = { viewModel.deleteTrashPermanently(it) },
            onEmptyTrash = { viewModel.emptyTrash() }
        )
    }

    if (state.showSetupSheet) {
        GoogleSetupAndConnectSheet(
            currentClientId = state.drive.clientId,
            currentClientSecret = state.drive.clientSecret,
            currentFlowMode = state.drive.oauthFlowMode,
            currentSheetId = state.drive.sheetId,
            userEmail = state.drive.userEmail,
            isSignedIn = state.drive.isSignedIn,
            isSigningIn = state.drive.isSigningIn,
            onDismiss = { viewModel.openSetupSheet(false) },
            onSaveOAuthConfig = { id, secret, mode -> viewModel.saveOAuthConfig(id, secret, mode) },
            onLaunchSignIn = { id, secret, mode ->
                viewModel.launchGoogleSignIn(context, id, secret, mode)
            },
            onCancelSignIn = { viewModel.cancelSignIn() },
            onApplyManualToken = { viewModel.applyManualBearerToken(it) },
            onSignOut = { viewModel.signOutGoogle() },
            onConnectSheetUrl = { viewModel.connectSheetByIdOrUrl(it) },
            onOpenDrivePicker = { viewModel.openDrivePicker() },
            onCreateNewSheet = { title -> viewModel.createNewTrackerSheetInDrive(title) }
        )
    }

    if (state.showDrivePickerDialog) {
        DrivePickerDialog(
            files = state.driveFiles,
            isLoading = state.driveFilesLoading,
            onDismiss = { viewModel.closeDrivePicker() },
            onRefresh = { viewModel.loadDriveSpreadsheets() },
            onSelectFile = { file -> viewModel.connectSheetByIdOrUrl(file.id) },
            onCreateNewSheet = { title -> viewModel.createNewTrackerSheetInDrive(title) }
        )
    }
}

@Composable
private fun AppTopHeader(
    state: MainUiState,
    onPickSheet: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleDark: () -> Unit
) {
    Surface(
        color = NavyPrimary,
        contentColor = Color.White,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets(0, 0, 0, 0))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Daily Task Tracker",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "v2.1.0",
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = when {
                        state.drive.sheetTitle.isNotBlank() ->
                            "${state.drive.sheetTitle} → ${state.drive.taskTabTitle}"
                        state.drive.isSignedIn && state.drive.userEmail.isNotBlank() ->
                            "Signed in as ${state.drive.userEmail}"
                        state.drive.isSignedIn ->
                            "Signed in · pick or create a sheet"
                        else ->
                            "No sheet connected"
                    },
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Connection status chip
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.15f),
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onOpenSettings)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.drive.isSignedIn) Color(0xFF4ADE80) else Color(0xFFF87171))
                    )
                    Text(
                        text = if (state.drive.isSignedIn) "Drive" else "Offline",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (state.drive.isSignedIn) {
                IconButton(onClick = onPickSheet, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = "Choose sheet from Drive", tint = Color.White)
                }
            }
            IconButton(onClick = onOpenVersions, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Outlined.History, contentDescription = "Version history", tint = Color.White)
            }
            IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
                Icon(Icons.Outlined.Settings, contentDescription = "Drive setup and settings", tint = Color.White)
            }
            IconButton(onClick = onToggleDark, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = if (state.trackerDarkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                    contentDescription = "Toggle dark mode",
                    tint = Color.White
                )
            }
        }
    }
}
