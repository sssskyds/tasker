package com.example.ui.nova

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.model.NovaFont
import com.example.model.NovaLanguage
import com.example.model.NovaTheme
import com.example.ui.theme.GlassPebbleCapsule
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.NovaDarkPalette
import com.example.ui.theme.NovaLightPalette
import com.example.ui.theme.NovaNordPalette
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaSepiaPalette
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.util.NovaEngine
import com.example.util.NovaSyncMerger
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.io.File
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NovaPadScreen(
    state: MainUiState,
    viewModel: MainViewModel,
    isExpandedScreen: Boolean,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    val glassTokens = LocalGlassTokens.current
    val sysDark = glassTokens.isDark

    val palette = remember(state.novaSettings.theme, sysDark) {
        when (state.novaSettings.theme) {
            NovaTheme.SYSTEM -> if (sysDark) NovaDarkPalette else NovaLightPalette
            NovaTheme.LIGHT -> NovaLightPalette
            NovaTheme.DARK -> NovaDarkPalette
            NovaTheme.SEPIA -> NovaSepiaPalette
            NovaTheme.NORD -> NovaNordPalette
        }
    }
    val usesCustomEditorPaper = state.novaSettings.theme == NovaTheme.SEPIA ||
        state.novaSettings.theme == NovaTheme.NORD ||
        (state.novaSettings.theme == NovaTheme.DARK && !sysDark) ||
        (state.novaSettings.theme == NovaTheme.LIGHT && sysDark)
    val chromeText = if (usesCustomEditorPaper) palette.text else MaterialTheme.colorScheme.onSurface
    val chromeMuted = if (usesCustomEditorPaper) palette.muted else MaterialTheme.colorScheme.onSurfaceVariant
    val chromeAccent = if (usesCustomEditorPaper) palette.accent else glassTokens.accent

    val activeTab = state.activeNovaTab
    val content = activeTab?.content.orEmpty()

    var tfv by remember(activeTab?.id) {
        mutableStateOf(TextFieldValue(content, TextRange(0)))
    }
    // Only sync external/remote/undo/replace updates into tfv — never revert active typing (Bug A-03 fix)
    LaunchedEffect(activeTab?.id, state.novaRemoteVersion) {
        if (tfv.text != content) {
            val selEnd = tfv.selection.end.coerceIn(0, content.length)
            tfv = TextFieldValue(text = content, selection = TextRange(selEnd))
        }
    }

    var openMenu by remember { mutableStateOf<String?>(null) }
    var showPalette by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    var showAllFiles by remember { mutableStateOf(false) }
    var allFilesQuery by remember { mutableStateOf("") }
    var renameTabIndex by remember { mutableStateOf<Int?>(null) }
    var deleteConfirmTabIndex by remember { mutableStateOf<Int?>(null) }
    var tabContextMenuIndex by remember { mutableStateOf<Int?>(null) }
    var showLangMenu by remember { mutableStateOf(false) }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val resolver = context.contentResolver
                var name = "opened.txt"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) name = c.getString(idx) ?: name
                    }
                }
                val txt = resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.openFileIntoNova(name, txt)
            }.onFailure {
                onShowMessage("Could not open file")
            }
        }
    }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(content)
                }
                viewModel.markActiveNovaTabSaved()
                onShowMessage("Saved file")
            }.onFailure {
                onShowMessage("Save failed")
            }
        }
    }

    fun exportHtml() {
        val html = viewModel.buildNovaHtmlExport()
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val base = (activeTab?.name ?: "note").replace(Regex("\\.[A-Za-z0-9]+$"), "")
        val file = File(exportDir, "$base.html")
        file.writeText(html)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/html"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export HTML"))
    }

    fun selectionRange(): Pair<Int, Int> {
        val s = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
        val e = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
        return if (e > s) s to e else 0 to tfv.text.length
    }

    fun replaceTextRange(start: Int, end: Int, replacement: String) {
        val updated = tfv.text.substring(0, start) + replacement + tfv.text.substring(end)
        tfv = TextFieldValue(updated, TextRange(start + replacement.length))
        viewModel.updateNovaContent(updated)
    }

    fun transformSel(fn: (String) -> String) {
        val (a, b) = selectionRange()
        if (a == b) return
        replaceTextRange(a, b, fn(tfv.text.substring(a, b)))
    }

    fun transformLines(fn: (List<String>) -> List<String>) {
        val text = tfv.text
        val s = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, text.length)
        val e = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, text.length)
        val hasSel = e > s
        val a = if (hasSel) text.lastIndexOf('\n', max(0, s - 1)) + 1 else 0
        val b = if (hasSel) text.indexOf('\n', e).let { if (it < 0) text.length else it } else text.length
        val out = fn(text.substring(a, b).split('\n')).joinToString("\n")
        replaceTextRange(a, b, out)
    }

    fun currentLineBounds(): Pair<Int, Int> {
        val text = tfv.text
        val s = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, text.length)
        val e = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, text.length)
        val ls = if (s == 0) 0 else text.lastIndexOf('\n', s - 1) + 1
        val le = text.indexOf('\n', e).let { if (it < 0) text.length else it }
        return ls to le
    }

    val commands = remember(activeTab, state.novaTabs.size, state.activeNovaIndex, state.novaSettings, sysDark) {
        listOf(
            NovaCommandItem("newTab", "New draft tab", "File") { viewModel.newNovaTab() },
            NovaCommandItem("allFiles", "All files (${state.novaTabs.size})…", "File") {
                allFilesQuery = ""
                showAllFiles = true
            },
            NovaCommandItem("lastTab", "Last opened tab", "File") { viewModel.switchToLastNovaTab() },
            NovaCommandItem("renameFile", "Rename file…", "File") { renameTabIndex = state.activeNovaIndex },
            NovaCommandItem("saveDrive", "Save to Drive", "File") { viewModel.saveNovaTabToDrive(state.activeNovaIndex) },
            NovaCommandItem("open", "Open local file…", "File") { openFileLauncher.launch(arrayOf("text/*", "*/*")) },
            NovaCommandItem("saveAs", "Export / Download file…", "File") {
                val suggested = activeTab?.name?.takeIf { it.contains('.') }
                    ?: ((activeTab?.name ?: "untitled") + (activeTab?.language?.extension ?: ".txt"))
                saveAsLauncher.launch(suggested)
            },
            NovaCommandItem("exportHtml", "Export as HTML", "File") { exportHtml() },
            NovaCommandItem("syncSheet", "Sync with Google Sheet", "File") { viewModel.syncNovaManually() },
            NovaCommandItem("copyAll", "Copy all", "File") {
                clipboard.setText(AnnotatedString(tfv.text))
                onShowMessage("Copied to clipboard")
            },
            NovaCommandItem("createTask", "Create task from note", "File") {
                val (a, b) = selectionRange()
                val body = tfv.text.substring(a, b).ifBlank { tfv.text }
                val title = activeTab?.name ?: "NovaPad Note"
                viewModel.createTaskFromNovaNote(title, body)
            },
            NovaCommandItem("clearDoc", "Clear document", "File") {
                tfv = TextFieldValue("", TextRange(0))
                viewModel.updateNovaContent("")
            },
            NovaCommandItem("undo", "Undo", "Edit") { viewModel.undoNova() },
            NovaCommandItem("redo", "Redo", "Edit") { viewModel.redoNova() },
            NovaCommandItem("find", "Find & replace", "Edit") { viewModel.openNovaFind() },
            NovaCommandItem("goto", "Go to line", "Edit") { showGoto = true },
            NovaCommandItem("dupLine", "Duplicate line", "Lines") {
                val (ls, le) = currentLineBounds()
                val seg = tfv.text.substring(ls, le)
                replaceTextRange(ls, le, "$seg\n$seg")
            },
            NovaCommandItem("delLine", "Delete line", "Lines") {
                val (ls, le) = currentLineBounds()
                val delEnd = if (le < tfv.text.length) le + 1 else le
                val delStart = if (delEnd == le && ls > 0) ls - 1 else ls
                replaceTextRange(delStart, delEnd, "")
            },
            NovaCommandItem("comment", "Toggle comment", "Lines") {
                val lang = activeTab?.language ?: NovaLanguage.TEXT
                transformLines { lines -> NovaEngine.toggleLineComment(lines.joinToString("\n"), lang).split('\n') }
            },
            NovaCommandItem("sortAsc", "Sort lines A → Z", "Lines") {
                transformLines { it.sortedWith(String.CASE_INSENSITIVE_ORDER) }
            },
            NovaCommandItem("sortDesc", "Sort lines Z → A", "Lines") {
                transformLines { it.sortedWith(String.CASE_INSENSITIVE_ORDER).reversed() }
            },
            NovaCommandItem("dedupe", "Remove duplicate lines", "Lines") {
                transformLines { it.distinct() }
            },
            NovaCommandItem("reverse", "Reverse lines", "Lines") {
                transformLines { it.reversed() }
            },
            NovaCommandItem("joinLines", "Join lines", "Lines") {
                transformLines { lines -> listOf(lines.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")) }
            },
            NovaCommandItem("trimWs", "Trim trailing spaces", "Lines") {
                transformLines { lines -> lines.map { it.trimEnd() } }
            },
            NovaCommandItem("removeEmpty", "Remove empty lines", "Lines") {
                transformLines { lines -> lines.filter { it.isNotBlank() } }
            },
            NovaCommandItem("upper", "UPPERCASE", "Case") { transformSel { it.uppercase() } },
            NovaCommandItem("lower", "lowercase", "Case") { transformSel { it.lowercase() } },
            NovaCommandItem("title", "Title Case", "Case") { transformSel { NovaEngine.titleCase(it) } },
            NovaCommandItem("sentence", "Sentence case", "Case") { transformSel { NovaEngine.sentenceCase(it) } },
            NovaCommandItem("jsonFmt", "Format JSON", "Convert") {
                val (a, b) = selectionRange()
                NovaEngine.formatJson(tfv.text.substring(a, b), pretty = true)
                    .onSuccess { replaceTextRange(a, b, it) }
                    .onFailure { onShowMessage("Invalid JSON") }
            },
            NovaCommandItem("jsonMin", "Minify JSON", "Convert") {
                val (a, b) = selectionRange()
                NovaEngine.formatJson(tfv.text.substring(a, b), pretty = false)
                    .onSuccess { replaceTextRange(a, b, it) }
                    .onFailure { onShowMessage("Invalid JSON") }
            },
            NovaCommandItem("b64e", "Base64 encode", "Convert") { transformSel { NovaEngine.base64Encode(it) } },
            NovaCommandItem("b64d", "Base64 decode", "Convert") {
                val (a, b) = selectionRange()
                NovaEngine.base64Decode(tfv.text.substring(a, b))
                    .onSuccess { replaceTextRange(a, b, it) }
                    .onFailure { onShowMessage("Not valid Base64") }
            },
            NovaCommandItem("urle", "URL encode", "Convert") { transformSel { NovaEngine.urlEncode(it) } },
            NovaCommandItem("urld", "URL decode", "Convert") {
                val (a, b) = selectionRange()
                NovaEngine.urlDecode(tfv.text.substring(a, b))
                    .onSuccess { replaceTextRange(a, b, it) }
                    .onFailure { onShowMessage("Not valid URL encoding") }
            },
            NovaCommandItem("dateTime", "Insert date & time", "Insert") {
                val pos = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
                replaceTextRange(pos, pos, NovaEngine.currentDateTimeString())
            },
            NovaCommandItem("preview", "Markdown preview", "View") { viewModel.toggleNovaPreview() },
            NovaCommandItem("zen", "Zen mode", "View") { viewModel.toggleNovaZenMode() },
            NovaCommandItem("wrap", "Toggle word wrap", "View") {
                viewModel.updateNovaSettings(state.novaSettings.copy(wordWrap = !state.novaSettings.wordWrap))
            },
            NovaCommandItem("gutter", "Toggle line numbers", "View") {
                viewModel.updateNovaSettings(state.novaSettings.copy(showLineNumbers = !state.novaSettings.showLineNumbers))
            },
            NovaCommandItem("cycleTheme", "Switch theme", "View") { viewModel.cycleNovaTheme(sysDark) },
            NovaCommandItem("stats", "Document statistics", "View") { showStats = true },
            NovaCommandItem("settings", "Settings", "Help") { showSettings = true }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (state.novaZenMode) palette.bg else Color.Transparent)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (state.novaZenMode) Modifier
                    else Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ),
            verticalArrangement = Arrangement.spacedBy(if (state.novaZenMode) 0.dp else 8.dp)
        ) {
            // 1. Pixel Glassy Pebble Toolbar (hidden in Zen Mode)
            if (!state.novaZenMode) {
                GlassPebbleCapsule(
                    strong = false,
                    overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.92f) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // Scrollable primary tools on the left
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(onClick = { viewModel.undoNova() }, enabled = state.novaCanUndo, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.redoNova() }, enabled = state.novaCanRedo, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (state.novaFind.isOpen) viewModel.closeNovaFind() else viewModel.openNovaFind()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Search,
                                    contentDescription = "Find & replace",
                                    tint = if (state.novaFind.isOpen) chromeAccent else chromeText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(onClick = { viewModel.toggleNovaPreview() }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Outlined.VerticalSplit,
                                    contentDescription = "Markdown preview",
                                    tint = if (state.novaPreviewOpen) chromeAccent else chromeText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            NovaMenuButton("File", Icons.Outlined.Description, chromeMuted, openMenu == "file", {
                                openMenu = if (openMenu == "file") null else "file"
                            }) {
                                commands.filter { it.category == "File" }.forEach { cmd ->
                                    DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                                }
                            }
                            NovaMenuButton("Edit", Icons.Outlined.Edit, chromeMuted, openMenu == "edit", {
                                openMenu = if (openMenu == "edit") null else "edit"
                            }) {
                                commands.filter { it.category == "Edit" || it.category == "Lines" }.forEach { cmd ->
                                    DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                                }
                            }
                            NovaMenuButton("Tools", Icons.Outlined.Build, chromeMuted, openMenu == "tools", {
                                openMenu = if (openMenu == "tools") null else "tools"
                            }) {
                                commands.filter { it.category in setOf("Case", "Convert", "Insert") }.forEach { cmd ->
                                    DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                                }
                            }
                            NovaMenuButton("View", Icons.Outlined.Visibility, chromeMuted, openMenu == "view", {
                                openMenu = if (openMenu == "view") null else "view"
                            }) {
                                commands.filter { it.category == "View" }.forEach { cmd ->
                                    DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                                }
                            }
                            IconButton(onClick = { viewModel.toggleNovaZenMode() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Fullscreen, contentDescription = "Zen mode", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { showPalette = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Terminal, contentDescription = "Command palette", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.cycleNovaTheme(sysDark) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.DarkMode, contentDescription = "Switch NovaPad theme", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val (a, b) = selectionRange()
                                    val body = tfv.text.substring(a, b).ifBlank { tfv.text }
                                    val title = activeTab?.name ?: "NovaPad Note"
                                    viewModel.createTaskFromNovaNote(title, body)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Outlined.AddTask, contentDescription = "Create task from note", tint = chromeAccent, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { showSettings = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Settings, contentDescription = "NovaPad settings", tint = chromeText, modifier = Modifier.size(18.dp))
                            }
                        }

                        // Pinned Sync + Status Pill (always visible on phones without scrolling — UX 1)
                        val hasSyncError = !state.novaSyncError.isNullOrBlank()
                        val pillBg = when {
                            hasSyncError -> Color(0x26D93025)
                            state.novaSaving -> palette.orangeSoft
                            else -> palette.greenSoft
                        }
                        val pillFg = when {
                            hasSyncError -> Color(0xFFD93025)
                            state.novaSaving -> palette.orange
                            else -> palette.green
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(pillBg)
                                .clickable(enabled = !state.novaSaving && state.drive.isSignedIn && state.drive.sheetId.isNotBlank()) {
                                    viewModel.syncNovaManually()
                                }
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("nova_manual_sync_btn")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (state.drive.isSignedIn && state.drive.sheetId.isNotBlank()) {
                                    Icon(
                                        Icons.Outlined.Sync,
                                        contentDescription = "Sync with Google Sheet",
                                        tint = pillFg,
                                        modifier = Modifier.size(12.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.5.dp)
                                            .clip(CircleShape)
                                            .background(pillFg)
                                    )
                                }
                                Text(
                                    text = if (isExpandedScreen) state.novaSaveLabel else state.novaSaveLabel.take(18),
                                    color = pillFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // 2. Floating Glassy Pebble Tab Strip with pinned Last-Tab & All-Files controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        state.novaTabs.forEachIndexed { idx, tab ->
                            if (tab.isMinimized) return@forEachIndexed
                            val isActive = idx == state.activeNovaIndex
                            Box {
                                GlassPebbleCapsule(
                                    selected = isActive,
                                    strong = isActive,
                                    overrideColor = when {
                                        usesCustomEditorPaper && isActive -> palette.surface.copy(alpha = 0.96f)
                                        usesCustomEditorPaper -> palette.surface2.copy(alpha = 0.8f)
                                        isActive -> glassTokens.accentSoft
                                        else -> glassTokens.controlBg
                                    },
                                    modifier = Modifier
                                        .testTag("nova_tab_$idx")
                                        .clickable {
                                            if (isActive) tabContextMenuIndex = idx else viewModel.switchNovaTab(idx)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (tab.isUnsaved) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(chromeAccent)
                                            )
                                        }
                                        Text(
                                            text = tab.name,
                                            color = if (isActive) {
                                                if (usesCustomEditorPaper) palette.text else glassTokens.accentSoftText
                                            } else {
                                                chromeMuted
                                            },
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (tab.isDraft) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = Color(0x28F59E0B)
                                            ) {
                                                Text(
                                                    text = "Draft",
                                                    color = Color(0xFFD97706),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { viewModel.minimizeNovaTab(idx) },
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.Close,
                                                contentDescription = "Minimize tab (keeps file)",
                                                tint = chromeMuted,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = tabContextMenuIndex == idx,
                                    onDismissRequest = { tabContextMenuIndex = null }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename file…") },
                                        onClick = {
                                            tabContextMenuIndex = null
                                            renameTabIndex = idx
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Save to Drive") },
                                        onClick = {
                                            tabContextMenuIndex = null
                                            viewModel.saveNovaTabToDrive(idx)
                                        }
                                    )
                                    if (idx > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Move left") },
                                            onClick = {
                                                tabContextMenuIndex = null
                                                viewModel.moveNovaTab(idx, -1)
                                            }
                                        )
                                    }
                                    if (idx < state.novaTabs.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Move right") },
                                            onClick = {
                                                tabContextMenuIndex = null
                                                viewModel.moveNovaTab(idx, 1)
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text("Minimize tab") },
                                        onClick = {
                                            tabContextMenuIndex = null
                                            viewModel.minimizeNovaTab(idx)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete permanently…", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            tabContextMenuIndex = null
                                            deleteConfirmTabIndex = idx
                                        }
                                    )
                                }
                            }
                        }

                        GlassPebbleCapsule(
                            overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.85f) else glassTokens.controlBg,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("nova_new_tab_button")
                        ) {
                            IconButton(
                                onClick = { viewModel.newNovaTab() },
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "New draft tab", tint = chromeMuted, modifier = Modifier.size(17.dp))
                            }
                        }
                    }

                    // Pinned quick-jump: Last opened tab
                    GlassPebbleCapsule(
                        overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.88f) else glassTokens.controlBg,
                        modifier = Modifier
                            .height(32.dp)
                            .clickable { viewModel.switchToLastNovaTab() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "↩",
                                color = chromeAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isExpandedScreen) {
                                Text(
                                    text = "Last",
                                    color = chromeText,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Pinned All Files switcher (shows open + minimized + draft files)
                    GlassPebbleCapsule(
                        overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.92f) else glassTokens.accentSoft,
                        modifier = Modifier
                            .height(32.dp)
                            .clickable {
                                allFilesQuery = ""
                                showAllFiles = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Description,
                                contentDescription = "All files",
                                tint = if (usesCustomEditorPaper) palette.accentText else glassTokens.accentSoftText,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Files (${state.novaTabs.size})",
                                color = if (usesCustomEditorPaper) palette.text else glassTokens.accentSoftText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // 3. Find & Replace Bar (adaptive Glassy Pebble card)
            AnimatedVisibility(visible = state.novaFind.isOpen && !state.novaZenMode) {
                GlassSurfaceCard(
                    overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.94f) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = state.novaFind.query,
                                onValueChange = { viewModel.updateNovaFindQuery(it) },
                                placeholder = { Text("Find…", maxLines = 1, softWrap = false) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.navigateNovaFind(-1) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match", tint = chromeText)
                            }
                            IconButton(onClick = { viewModel.navigateNovaFind(1) }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match", tint = chromeText)
                            }
                            IconButton(onClick = { viewModel.closeNovaFind() }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "Close find", tint = chromeText)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = state.novaFind.replacement,
                                onValueChange = { viewModel.updateNovaReplaceText(it) },
                                placeholder = { Text("Replace…", maxLines = 1, softWrap = false) },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (state.novaFind.matches.isEmpty()) "0" else "${state.novaFind.activeIndex + 1}/${state.novaFind.matches.size}",
                                color = chromeMuted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FindOptChip("Aa", state.novaFind.matchCase, palette) { viewModel.toggleNovaFindCase() }
                            FindOptChip("W", state.novaFind.wholeWord, palette) { viewModel.toggleNovaFindWord() }
                            FindOptChip(".*", state.novaFind.useRegex, palette) { viewModel.toggleNovaFindRegex() }
                            OutlinedButton(
                                onClick = { viewModel.replaceCurrentMatch() },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("Replace", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            OutlinedButton(
                                onClick = { viewModel.replaceAllMatches() },
                                shape = RoundedCornerShape(999.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) { Text("All", fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        }
                    }
                }
            }

            // 3b. Interactive Conflict-Marker Resolver Banner (Feature 1)
            val hasConflicts = remember(tfv.text) { NovaSyncMerger.hasConflictMarkers(tfv.text) }
            AnimatedVisibility(visible = hasConflicts && !state.novaZenMode) {
                GlassSurfaceCard(
                    overrideColor = Color(0x22F59E0B),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Sync conflict",
                            color = chromeText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { viewModel.resolveNovaConflicts("mobile") },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("Keep Mobile", fontSize = 11.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = { viewModel.resolveNovaConflicts("web") },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("Keep Web", fontSize = 11.sp, maxLines = 1) }
                        OutlinedButton(
                            onClick = { viewModel.resolveNovaConflicts("both") },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) { Text("Both", fontSize = 11.sp, maxLines = 1) }
                    }
                }
            }

            // 4. Main Editor + Markdown Preview Area (framed in Pixel Glassy Pebble Card)
            val editorContent: @Composable () -> Unit = {
                Row(modifier = Modifier.fillMaxSize()) {
                    val showEditor = !state.novaPreviewOpen || isExpandedScreen
                    if (showEditor) {
                        NovaEditorPane(
                            tfv = tfv,
                            onValueChange = { next ->
                                val pastedLarge = next.text.length - tfv.text.length > 25
                                tfv = next
                                viewModel.updateNovaContent(next.text)
                                if (pastedLarge && activeTab?.language == NovaLanguage.TEXT) {
                                    val detected = NovaEngine.detectLanguageFromPaste(next.text)
                                    if (detected != null) {
                                        viewModel.setNovaLanguage(detected)
                                        onShowMessage("Code detected — switched to ${detected.displayName}")
                                    }
                                }
                            },
                            language = activeTab?.language ?: NovaLanguage.TEXT,
                            palette = palette,
                            editorBg = if (state.novaZenMode) palette.bg else Color.Transparent,
                            font = state.novaSettings.font,
                            fontSizeSp = state.novaSettings.fontSizeSp,
                            lineHeightMultiplier = state.novaSettings.lineHeightMultiplier,
                            showLineNumbers = state.novaSettings.showLineNumbers && !state.novaZenMode,
                            wordWrap = state.novaSettings.wordWrap,
                            matches = state.novaFind.matches,
                            activeMatchIndex = state.novaFind.activeIndex,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }

                    if (state.novaPreviewOpen) {
                        if (isExpandedScreen) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(if (usesCustomEditorPaper) palette.border else glassTokens.borderColor)
                            )
                        }
                        NovaMarkdownPreview(
                            source = tfv.text,
                            palette = palette,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        )
                    }
                }
            }

            if (state.novaZenMode) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    editorContent()
                }
            } else {
                GlassSurfaceCard(
                    strong = true,
                    overrideColor = if (usesCustomEditorPaper) palette.bg.copy(alpha = 0.94f) else null,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    editorContent()
                }
            }

            // 4b. Compact Mobile Formatting Bar above keyboard (UX 2)
            if (!state.novaZenMode && !state.novaPreviewOpen) {
                val quickSnippets = remember {
                    listOf(
                        "Tab" to "  ",
                        "#" to "# ",
                        "- [ ]" to "- [ ] ",
                        "**B**" to "****",
                        "`code`" to "``",
                        "[link]" to "[label](https://)"
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickSnippets.forEach { (label, snippet) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (usesCustomEditorPaper) palette.surface2 else glassTokens.controlBg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val s = minOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
                                    val e = maxOf(tfv.selection.start, tfv.selection.end).coerceIn(0, tfv.text.length)
                                    val sel = tfv.text.substring(s, e)
                                    val inserted = when (label) {
                                        "**B**" -> if (sel.isNotEmpty()) "**$sel**" else "****"
                                        "`code`" -> if (sel.isNotEmpty()) "`$sel`" else "``"
                                        else -> snippet
                                    }
                                    val cursorOffset = when {
                                        sel.isEmpty() && label == "**B**" -> s + 2
                                        sel.isEmpty() && label == "`code`" -> s + 1
                                        else -> s + inserted.length
                                    }
                                    val updated = tfv.text.substring(0, s) + inserted + tfv.text.substring(e)
                                    tfv = TextFieldValue(updated, TextRange(cursorOffset))
                                    viewModel.updateNovaContent(updated)
                                }
                        ) {
                            Text(
                                text = label,
                                color = chromeText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // 5. Pixel Glassy Pebble Status Bar (hidden in Zen mode)
            if (!state.novaZenMode) {
                val beforeCursor = tfv.text.take(minOf(tfv.selection.start, tfv.text.length))
                val ln = beforeCursor.count { it == '\n' } + 1
                val col = beforeCursor.length - (beforeCursor.lastIndexOf('\n') + 1) + 1
                val stats = state.activeNovaStats

                GlassPebbleCapsule(
                    strong = false,
                    overrideColor = if (usesCustomEditorPaper) palette.surface.copy(alpha = 0.92f) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Ln $ln, Col $col",
                            color = chromeMuted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { showGoto = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Text(
                            text = "${stats.words} words · ${stats.characters} chars · ~${stats.readingMinutes}m",
                            color = chromeMuted,
                            fontSize = 11.5.sp,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { showStats = true }, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Outlined.BarChart, contentDescription = "Document statistics", tint = chromeMuted, modifier = Modifier.size(16.dp))
                        }
                        Box {
                            Text(
                                text = activeTab?.language?.displayName ?: "Plain text",
                                color = chromeAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { showLangMenu = true }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            DropdownMenu(expanded = showLangMenu, onDismissRequest = { showLangMenu = false }) {
                                NovaLanguage.entries.forEach { lang ->
                                    DropdownMenuItem(
                                        text = { Text(lang.displayName) },
                                        onClick = {
                                            showLangMenu = false
                                            viewModel.setNovaLanguage(lang)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Zen Mode exit pebble
        if (state.novaZenMode) {
            GlassPebbleCapsule(
                overrideColor = palette.raised.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp)
                    .clickable { viewModel.toggleNovaZenMode() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Outlined.FullscreenExit, contentDescription = "Exit Zen mode", tint = palette.muted, modifier = Modifier.size(16.dp))
                    Text("Exit zen", color = palette.muted, fontSize = 12.sp)
                }
            }
        }
    }

    if (showPalette) {
        NovaCommandPaletteDialog(commands = commands, onDismiss = { showPalette = false })
    }
    if (showSettings) {
        NovaSettingsDialog(
            settings = state.novaSettings,
            onDismiss = { showSettings = false },
            onUpdate = { viewModel.updateNovaSettings(it) },
            onResetApp = { viewModel.resetNovaWorkspace() }
        )
    }
    if (showStats) {
        NovaStatsDialog(stats = state.activeNovaStats, onDismiss = { showStats = false })
    }
    if (showGoto) {
        val totalLines = max(1, tfv.text.count { it == '\n' } + 1)
        NovaGoToLineDialog(
            totalLines = totalLines,
            onDismiss = { showGoto = false },
            onGoToLine = { lineNumber ->
                val lines = tfv.text.split('\n')
                val offset = lines.take(lineNumber - 1).sumOf { it.length + 1 }.coerceIn(0, tfv.text.length)
                tfv = tfv.copy(selection = TextRange(offset))
            }
        )
    }
    if (showAllFiles) {
        val q = allFilesQuery.trim().lowercase()
        val filtered = state.novaTabs.mapIndexed { idx, tab -> idx to tab }.filter { (_, tab) ->
            q.isEmpty() || tab.name.lowercase().contains(q) || tab.content.lowercase().contains(q)
        }
        AlertDialog(
            onDismissRequest = { showAllFiles = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("All Files (${state.novaTabs.size})")
                    TextButton(onClick = {
                        showAllFiles = false
                        viewModel.newNovaTab()
                    }) { Text("+ New Draft") }
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = allFilesQuery,
                        onValueChange = { allFilesQuery = it },
                        placeholder = { Text("Search files by name or content…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp, max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (filtered.isEmpty()) {
                            Text(
                                text = "No matching files.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                        filtered.forEach { (idx, tab) ->
                            val isActive = idx == state.activeNovaIndex && !tab.isMinimized
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isActive) glassTokens.accentSoft else glassTokens.controlBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.switchNovaTab(idx)
                                        showAllFiles = false
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = tab.name,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (tab.isDraft) {
                                            Surface(shape = RoundedCornerShape(999.dp), color = Color(0x28F59E0B)) {
                                                Text(
                                                    text = "Draft",
                                                    color = Color(0xFFD97706),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (tab.isMinimized) Color(0x2264748B) else Color(0x2210B981)
                                        ) {
                                            Text(
                                                text = if (tab.isMinimized) "Minimized" else "Open",
                                                color = if (tab.isMinimized) Color(0xFF64748B) else Color(0xFF059669),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${tab.content.length} chars · ${tab.language.displayName}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(
                                                onClick = {
                                                    showAllFiles = false
                                                    renameTabIndex = idx
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) { Text("Rename", fontSize = 11.5.sp) }
                                            TextButton(
                                                onClick = { viewModel.saveNovaTabToDrive(idx) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) { Text("Save", fontSize = 11.5.sp) }
                                            TextButton(
                                                onClick = {
                                                    showAllFiles = false
                                                    deleteConfirmTabIndex = idx
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                            ) { Text("Delete", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.error) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAllFiles = false }) { Text("Close") }
            }
        )
    }
    renameTabIndex?.let { idx ->
        val tab = state.novaTabs.getOrNull(idx)
        if (tab != null) {
            NovaRenameTabDialog(
                initialName = tab.name,
                onDismiss = { renameTabIndex = null },
                onRename = { newName -> viewModel.renameNovaTab(idx, newName) }
            )
        }
    }
    deleteConfirmTabIndex?.let { idx ->
        val tab = state.novaTabs.getOrNull(idx)
        AlertDialog(
            onDismissRequest = { deleteConfirmTabIndex = null },
            title = { Text("Delete \"${tab?.name ?: ""}\" permanently?") },
            text = { Text("This removes the file from NovaPad and Google Drive sync. To just hide it from the tab bar, tap × on the tab instead.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.deleteNovaTabPermanently(idx)
                    deleteConfirmTabIndex = null
                }) { Text("Delete") }
            },
            dismissButton = {
                OutlinedButton(onClick = { deleteConfirmTabIndex = null }) { Text("Cancel") }
            }
        )
    }
    if (state.pendingNovaConflicts.isNotEmpty()) {
        val conflicts = state.pendingNovaConflicts
        AlertDialog(
            onDismissRequest = { /* User must pick which changes to keep */ },
            title = {
                Text(
                    if (conflicts.size == 1) "Both devices updated \"${conflicts.first().tabName}\""
                    else "Both devices updated ${conflicts.size} notes"
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Choose which changes to keep. Your choice will sync immediately to both devices.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    conflicts.forEach { c ->
                        Text(
                            text = "Note: ${c.tabName}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x182563EB),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("This Phone (Mobile)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2563EB))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = c.localContent.ifBlank { "(empty)" }.take(400),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0x1810B981),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Other Device (Web / Drive)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF059669))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = c.remoteContent.ifBlank { "(empty)" }.take(400),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(onClick = { viewModel.resolvePendingNovaConflicts("mobile") }) {
                        Text("Keep Phone")
                    }
                    Button(onClick = { viewModel.resolvePendingNovaConflicts("web") }) {
                        Text("Keep Web / Drive")
                    }
                    OutlinedButton(onClick = { viewModel.resolvePendingNovaConflicts("both") }) {
                        Text("Keep Both")
                    }
                }
            }
        )
    }
}

@Composable
private fun NovaEditorPane(
    tfv: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    language: NovaLanguage,
    palette: NovaPalette,
    editorBg: Color = Color.Transparent,
    font: NovaFont,
    fontSizeSp: Int,
    lineHeightMultiplier: Float,
    showLineNumbers: Boolean,
    wordWrap: Boolean,
    matches: List<com.example.util.FindMatch>,
    activeMatchIndex: Int,
    modifier: Modifier = Modifier
) {
    val fontFamily = when (font) {
        NovaFont.MONO -> JetBrainsMonoFamily
        NovaFont.SANS -> PlusJakartaSansFamily
        NovaFont.SERIF -> FontFamily.Serif
    }
    val textStyle = TextStyle(
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
        color = palette.text
    )

    val visualTransformation = remember(language, palette, matches, activeMatchIndex) {
        VisualTransformation { raw ->
            // Skip heavy synchronous regex highlighting for very large notes to prevent UI-thread lag (Bug A-15)
            val highlighted = if (raw.text.length > 15_000 && matches.isEmpty()) {
                AnnotatedString(raw.text)
            } else {
                NovaEngine.highlightCode(
                    text = raw.text,
                    language = language,
                    palette = palette,
                    matches = matches,
                    activeMatchIndex = activeMatchIndex
                )
            }
            TransformedText(highlighted, OffsetMapping.Identity)
        }
    }

    val lineStartOffsets = remember(tfv.text) {
        val offsets = mutableListOf(0)
        tfv.text.forEachIndexed { idx, ch ->
            if (ch == '\n') offsets.add(idx + 1)
        }
        offsets
    }
    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val density = LocalDensity.current

    Row(
        modifier = modifier
            .background(editorBg)
            .verticalScroll(vScroll)
            .padding(vertical = 12.dp)
    ) {
        if (showLineNumbers) {
            val layout = textLayoutResult
            if (layout != null && wordWrap) {
                val gutterHeightDp = with(density) { layout.size.height.toDp() }.coerceAtLeast(480.dp)
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(gutterHeightDp)
                        .padding(end = 8.dp)
                ) {
                    lineStartOffsets.forEachIndexed { idx, charOffset ->
                        val safeOffset = charOffset.coerceIn(0, tfv.text.length)
                        val visualLine = runCatching { layout.getLineForOffset(safeOffset) }.getOrDefault(idx)
                        val topPx = runCatching { layout.getLineTop(visualLine).toInt() }.getOrDefault(0)
                        Text(
                            text = (idx + 1).toString(),
                            color = palette.faint,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = (fontSizeSp * 0.82f).sp,
                            lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset { IntOffset(0, topPx) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .width(42.dp)
                        .padding(end = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    for (lineNum in 1..lineStartOffsets.size) {
                        Text(
                            text = lineNum.toString(),
                            color = palette.faint,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = (fontSizeSp * 0.82f).sp,
                            lineHeight = (fontSizeSp * lineHeightMultiplier).sp
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .then(if (!wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                .padding(horizontal = 12.dp)
        ) {
            if (tfv.text.isEmpty()) {
                Text(
                    text = "Start typing or open Command Palette…",
                    style = textStyle.copy(color = palette.faint)
                )
            }
            BasicTextField(
                value = tfv,
                onValueChange = onValueChange,
                textStyle = textStyle,
                cursorBrush = SolidColor(palette.accentText),
                visualTransformation = visualTransformation,
                onTextLayout = { textLayoutResult = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 480.dp)
                    .testTag("novapad_editor_input")
            )
        }
    }
}

@Composable
private fun NovaMenuButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    expanded: Boolean,
    onToggle: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, color = tint, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = onToggle) {
            menuContent()
        }
    }
}

@Composable
private fun FindOptChip(
    label: String,
    active: Boolean,
    palette: NovaPalette,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) palette.accentSoft else palette.surface2,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (active) palette.accentText else palette.muted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}
