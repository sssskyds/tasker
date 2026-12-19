package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.remote.GoogleOAuthManager
import com.example.model.AppReleaseNotes
import com.example.model.MainSection
import com.example.ui.nova.NovaPadScreen
import com.example.ui.theme.GlassCanvasBackground
import com.example.ui.theme.GlassPebbleCapsule
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.ResponsiveMetrics
import com.example.ui.theme.TaskTrackerTheme
import com.example.ui.tracker.ChoiceListsBottomSheet
import com.example.ui.tracker.DrivePickerDialog
import com.example.ui.tracker.TaskTrackerScreen
import com.example.ui.tracker.TrashBottomSheet
import com.example.ui.tracker.VersionsBottomSheet
import com.example.ui.tracker.WorkspaceSettingsBottomSheet
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        handleOAuthIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val windowSize = calculateWindowSizeClass(this)
            val isExpanded = windowSize.widthSizeClass == WindowWidthSizeClass.Expanded
            val systemDark = isSystemInDarkTheme()
            val resolvedDark = state.workspaceSettings.resolveDarkTheme(systemDark)

            LaunchedEffect(resolvedDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (resolvedDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (resolvedDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
            }

            TaskTrackerTheme(workspaceSettings = state.workspaceSettings) {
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

    override fun onPause() {
        super.onPause()
        viewModel.onAppPaused()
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
    val tokens = LocalGlassTokens.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showVersionsSheet by remember { mutableStateOf(false) }
    var showListsSheet by remember { mutableStateOf(false) }
    var showTrashSheet by remember { mutableStateOf(false) }

    val nativeAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        viewModel.handleNativeAuthResult(activityResult.resultCode, activityResult.data)
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { ev ->
            snackbarHostState.showSnackbar(ev.message)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.nativeAuthIntentSender.collect { sender ->
            runCatching {
                nativeAuthLauncher.launch(IntentSenderRequest.Builder(sender).build())
            }.onFailure {
                viewModel.cancelSignIn()
            }
        }
    }

    // Back handler: exit NovaPad zen mode -> return to Tracker
    BackHandler(enabled = state.novaZenMode || state.activeSection == MainSection.NOVAPAD) {
        when {
            state.novaZenMode -> viewModel.toggleNovaZenMode()
            state.activeSection == MainSection.NOVAPAD -> viewModel.switchSection(MainSection.TRACKER)
        }
    }

    val fontScale = LocalDensity.current.fontScale

    GlassCanvasBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val metrics = remember(maxWidth, maxHeight, fontScale) {
                ResponsiveMetrics.compute(maxWidth.value, maxHeight.value, fontScale)
            }
            val showSideRail = isExpandedScreen || metrics.useNavigationRail

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    if (!state.novaZenMode) {
                        AppTopHeader(
                            state = state,
                            compactHeader = metrics.compactTopHeader,
                            onPickSheet = { viewModel.openDrivePicker() },
                            onOpenVersions = {
                                viewModel.loadVersionHistory()
                                showVersionsSheet = true
                            },
                            onOpenSettings = { viewModel.openSetupSheet(true) },
                            onToggleDark = { viewModel.toggleTrackerDarkMode(tokens.isDark) }
                        )
                    }
                },
                bottomBar = {
                    if (!showSideRail && !state.novaZenMode) {
                        FloatingGlassBottomDock(
                            activeSection = state.activeSection,
                            onSelectSection = { viewModel.switchSection(it) }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (showSideRail && !state.novaZenMode) {
                        NavigationRail(
                            containerColor = tokens.headerBg
                        ) {
                            NavigationRailItem(
                                selected = state.activeSection == MainSection.TRACKER,
                                onClick = { viewModel.switchSection(MainSection.TRACKER) },
                                icon = { Icon(Icons.Outlined.TaskAlt, contentDescription = "Task Tracker") },
                                label = { Text("Tracker", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("nav_tracker_tab")
                            )
                            NavigationRailItem(
                                selected = state.activeSection == MainSection.NOVAPAD,
                                onClick = { viewModel.switchSection(MainSection.NOVAPAD) },
                                icon = { Icon(Icons.Outlined.EditNote, contentDescription = "NovaPad") },
                                label = { Text("NovaPad", maxLines = 1, softWrap = false) },
                                modifier = Modifier.testTag("nav_novapad_tab")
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
                                isExpandedScreen = isExpandedScreen || metrics.novaSplitPreview,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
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
        WorkspaceSettingsBottomSheet(
            workspaceSettings = state.workspaceSettings,
            drafts = state.drafts,
            currentClientId = state.drive.clientId,
            currentClientSecret = state.drive.clientSecret,
            currentFlowMode = state.drive.oauthFlowMode,
            currentSheetId = state.drive.sheetId,
            userEmail = state.drive.userEmail,
            isSignedIn = state.drive.isSignedIn,
            isSigningIn = state.drive.isSigningIn,
            onDismiss = { viewModel.openSetupSheet(false) },
            onUpdateWorkspaceSettings = { viewModel.updateWorkspaceSettings(it) },
            onClearAllDrafts = { viewModel.clearAllDrafts() },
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
private fun FloatingGlassBottomDock(
    activeSection: MainSection,
    onSelectSection: (MainSection) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassPebbleCapsule(
            strong = true,
            modifier = Modifier.widthIn(max = 356.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 5.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockTabItem(
                    label = "Task Tracker",
                    icon = Icons.Outlined.TaskAlt,
                    selected = activeSection == MainSection.TRACKER,
                    onClick = { onSelectSection(MainSection.TRACKER) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_tracker_tab")
                )
                DockTabItem(
                    label = "NovaPad",
                    icon = Icons.Outlined.EditNote,
                    selected = activeSection == MainSection.NOVAPAD,
                    onClick = { onSelectSection(MainSection.NOVAPAD) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("nav_novapad_tab")
                )
            }
        }
    }
}

@Composable
private fun DockTabItem(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val pillShape = RoundedCornerShape(999.dp)
    val fg = if (selected) tokens.accentSoftText else MaterialTheme.colorScheme.onSurfaceVariant
    val activeBrush = Brush.verticalGradient(
        colors = listOf(
            tokens.accentSoft.copy(alpha = (tokens.accentSoft.alpha + 0.10f).coerceAtMost(0.42f)),
            tokens.accentSoft
        )
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(pillShape)
            .then(
                if (selected) {
                    Modifier
                        .background(activeBrush, pillShape)
                        .border(
                            width = 1.1.dp,
                            brush = Brush.verticalGradient(
                                listOf(tokens.specularTop, tokens.accent.copy(alpha = 0.35f))
                            ),
                            shape = pillShape
                        )
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) tokens.accent else fg,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppTopHeader(
    state: MainUiState,
    compactHeader: Boolean,
    onPickSheet: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleDark: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val subtitleText = when {
        state.drive.sheetTitle.isNotBlank() ->
            "${state.drive.sheetTitle} → ${state.drive.taskTabTitle}"
        state.drive.isSignedIn && state.drive.userEmail.isNotBlank() ->
            "Signed in as ${state.drive.userEmail}"
        state.drive.isSignedIn ->
            "Signed in · pick or create a sheet"
        else ->
            "Local workspace · tap Settings for Drive"
    }

    val headerInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(brush = tokens.pebbleFillBrush(strong = false, overrideColor = tokens.headerBg))
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (compactHeader) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(headerInsets)
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BrandBadge()
                            Text(
                                text = "Daily Task Tracker",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            DriveConnectionChip(
                                isSignedIn = state.drive.isSignedIn,
                                onClick = onOpenSettings
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "v${AppReleaseNotes.CURRENT_VERSION} · $subtitleText",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            HeaderActionIcons(
                                isSignedIn = state.drive.isSignedIn,
                                darkMode = tokens.isDark,
                                buttonSize = 33.dp,
                                onPickSheet = onPickSheet,
                                onOpenVersions = onOpenVersions,
                                onOpenSettings = onOpenSettings,
                                onToggleDark = onToggleDark
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(headerInsets)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BrandBadge()
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Text(
                                    text = "Daily Task Tracker",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.accentSoft)
                                        .border(0.75.dp, tokens.accent.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "v${AppReleaseNotes.CURRENT_VERSION}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.accentSoftText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = subtitleText,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        DriveConnectionChip(
                            isSignedIn = state.drive.isSignedIn,
                            onClick = onOpenSettings
                        )

                        HeaderActionIcons(
                            isSignedIn = state.drive.isSignedIn,
                            darkMode = tokens.isDark,
                            buttonSize = 36.dp,
                            onPickSheet = onPickSheet,
                            onOpenVersions = onOpenVersions,
                            onOpenSettings = onOpenSettings,
                            onToggleDark = onToggleDark
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = tokens.borderColor.copy(alpha = 0.55f))
            }
        }
    }
}

@Composable
private fun BrandBadge() {
    val tokens = LocalGlassTokens.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        tokens.accentSoft.copy(alpha = (tokens.accentSoft.alpha + 0.14f).coerceAtMost(0.45f)),
                        tokens.accentSoft
                    )
                ),
                CircleShape
            )
            .border(1.dp, tokens.accent.copy(alpha = 0.32f), CircleShape)
    ) {
        Icon(
            imageVector = Icons.Outlined.TaskAlt,
            contentDescription = null,
            tint = tokens.accent,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun DriveConnectionChip(
    isSignedIn: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    GlassPebbleCapsule(
        overrideColor = tokens.controlBg,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.5.dp)
                    .clip(CircleShape)
                    .background(if (isSignedIn) Color(0xFF22C55E) else Color(0xFFEF4444))
            )
            Text(
                text = if (isSignedIn) "Drive" else "Offline",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun HeaderActionIcons(
    isSignedIn: Boolean,
    darkMode: Boolean,
    buttonSize: Dp,
    onPickSheet: () -> Unit,
    onOpenVersions: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleDark: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isSignedIn) {
            GlassHeaderIconButton(
                onClick = onPickSheet,
                buttonSize = buttonSize,
                contentDescription = "Choose sheet from Drive",
                icon = Icons.Outlined.FolderOpen
            )
        }
        GlassHeaderIconButton(
            onClick = onOpenVersions,
            buttonSize = buttonSize,
            contentDescription = "Version history",
            icon = Icons.Outlined.History
        )
        GlassHeaderIconButton(
            onClick = onOpenSettings,
            buttonSize = buttonSize,
            contentDescription = "Workspace settings and Drive sync",
            icon = Icons.Outlined.Settings,
            accentTint = tokens.accent,
            modifier = Modifier.testTag("header_settings_button")
        )
        GlassHeaderIconButton(
            onClick = onToggleDark,
            buttonSize = buttonSize,
            contentDescription = "Toggle light or dark mode",
            icon = if (darkMode) Icons.Outlined.LightMode else Icons.Outlined.DarkMode
        )
    }
}

@Composable
private fun GlassHeaderIconButton(
    onClick: () -> Unit,
    buttonSize: Dp,
    contentDescription: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentTint: Color? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    GlassPebbleCapsule(
        overrideColor = tokens.controlBg,
        modifier = modifier.size(buttonSize)
    ) {
        IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = accentTint ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}
