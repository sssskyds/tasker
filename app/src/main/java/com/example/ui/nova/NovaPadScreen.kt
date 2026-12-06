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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.model.NovaFont
import com.example.model.NovaLanguage
import com.example.model.NovaTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NovaDarkPalette
import com.example.ui.theme.NovaLightPalette
import com.example.ui.theme.NovaNordPalette
import com.example.ui.theme.NovaPalette
import com.example.ui.theme.NovaSepiaPalette
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.util.NovaEngine
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.io.File
import kotlin.math.max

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
    val sysDark = isSystemInDarkTheme()

    val palette = remember(state.novaSettings.theme, sysDark) {
        when (state.novaSettings.theme) {
            NovaTheme.SYSTEM -> if (sysDark) NovaDarkPalette else NovaLightPalette
            NovaTheme.LIGHT -> NovaLightPalette
            NovaTheme.DARK -> NovaDarkPalette
            NovaTheme.SEPIA -> NovaSepiaPalette
            NovaTheme.NORD -> NovaNordPalette
        }
    }

    val activeTab = state.activeNovaTab
    val content = activeTab?.content.orEmpty()

    var tfv by remember(activeTab?.id) {
        mutableStateOf(TextFieldValue(content, TextRange(0)))
    }
    LaunchedEffect(content) {
        if (tfv.text != content) {
            val selEnd = tfv.selection.end.coerceIn(0, content.length)
            tfv = tfv.copy(text = content, selection = TextRange(selEnd))
        }
    }

    var openMenu by remember { mutableStateOf<String?>(null) }
    var showPalette by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showGoto by remember { mutableStateOf(false) }
    var renameTabIndex by remember { mutableStateOf<Int?>(null) }
    var closeConfirmTabIndex by remember { mutableStateOf<Int?>(null) }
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

    val commands = remember(activeTab, state.novaSettings, sysDark) {
        listOf(
            NovaCommandItem("newTab", "New tab", "File") { viewModel.newNovaTab() },
            NovaCommandItem("open", "Open file…", "File") { openFileLauncher.launch(arrayOf("text/*", "*/*")) },
            NovaCommandItem("saveAs", "Save / Export file…", "File") {
                val suggested = (activeTab?.name ?: "untitled") + (activeTab?.language?.extension ?: ".txt")
                saveAsLauncher.launch(suggested)
            },
            NovaCommandItem("exportHtml", "Export as HTML", "File") { exportHtml() },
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
            .background(palette.bg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. NovaPad Toolbar (hidden in Zen Mode)
            if (!state.novaZenMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Menus: File, Edit, Tools, View
                    NovaMenuButton("File", Icons.Outlined.Description, palette, openMenu == "file", {
                        openMenu = if (openMenu == "file") null else "file"
                    }) {
                        commands.filter { it.category == "File" }.forEach { cmd ->
                            DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                        }
                    }
                    NovaMenuButton("Edit", Icons.Outlined.Edit, palette, openMenu == "edit", {
                        openMenu = if (openMenu == "edit") null else "edit"
                    }) {
                        commands.filter { it.category == "Edit" || it.category == "Lines" }.forEach { cmd ->
                            DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                        }
                    }
                    NovaMenuButton("Tools", Icons.Outlined.Build, palette, openMenu == "tools", {
                        openMenu = if (openMenu == "tools") null else "tools"
                    }) {
                        commands.filter { it.category in setOf("Case", "Convert", "Insert") }.forEach { cmd ->
                            DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                        }
                    }
                    NovaMenuButton("View", Icons.Outlined.Visibility, palette, openMenu == "view", {
                        openMenu = if (openMenu == "view") null else "view"
                    }) {
                        commands.filter { it.category == "View" }.forEach { cmd ->
                            DropdownMenuItem(text = { Text(cmd.title) }, onClick = { openMenu = null; cmd.onRun() })
                        }
                    }

                    IconButton(onClick = { viewModel.undoNova() }, enabled = state.novaCanUndo) {
                        Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = palette.text)
                    }
                    IconButton(onClick = { viewModel.redoNova() }, enabled = state.novaCanRedo) {
                        Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo", tint = palette.text)
                    }
                    IconButton(onClick = {
                        if (state.novaFind.isOpen) viewModel.closeNovaFind() else viewModel.openNovaFind()
                    }) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = "Find & replace",
                            tint = if (state.novaFind.isOpen) palette.accent else palette.text
                        )
                    }
                    IconButton(onClick = { viewModel.toggleNovaPreview() }) {
                        Icon(
                            Icons.Outlined.VerticalSplit,
                            contentDescription = "Markdown preview",
                            tint = if (state.novaPreviewOpen) palette.accent else palette.text
                        )
                    }
                    IconButton(onClick = { viewModel.toggleNovaZenMode() }) {
                        Icon(Icons.Outlined.Fullscreen, contentDescription = "Zen mode", tint = palette.text)
                    }
                    IconButton(onClick = { showPalette = true }) {
                        Icon(Icons.Outlined.Terminal, contentDescription = "Command palette", tint = palette.text)
                    }
                    IconButton(onClick = { viewModel.cycleNovaTheme(sysDark) }) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = "Switch NovaPad theme", tint = palette.text)
                    }
                    IconButton(onClick = {
                        val (a, b) = selectionRange()
                        val body = tfv.text.substring(a, b).ifBlank { tfv.text }
                        val title = activeTab?.name ?: "NovaPad Note"
                        viewModel.createTaskFromNovaNote(title, body)
                    }) {
                        Icon(Icons.Outlined.AddTask, contentDescription = "Create task from note", tint = palette.accentText)
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "NovaPad settings", tint = palette.text)
                    }

                    // Auto-save pill
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (state.novaSaving) palette.orangeSoft else palette.greenSoft
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.novaSaving) palette.orange else palette.green)
                            )
                            Text(
                                text = state.novaSaveLabel,
                                color = if (state.novaSaving) palette.orange else palette.green,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
                HorizontalDivider(color = palette.border)

                // 2. Tab Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.novaTabs.forEachIndexed { idx, tab ->
                        val isActive = idx == state.activeNovaIndex
                        Box {
                            Surface(
                                shape = RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp),
                                color = if (isActive) palette.bg else palette.surface2.copy(alpha = 0.6f),
                                border = if (isActive) androidx.compose.foundation.BorderStroke(1.dp, palette.border) else null,
                                modifier = Modifier
                                    .testTag("nova_tab_$idx")
                                    .clickable {
                                        if (isActive) tabContextMenuIndex = idx else viewModel.switchNovaTab(idx)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (tab.isUnsaved) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                    }
                                    Text(
                                        text = tab.name,
                                        color = if (isActive) palette.text else palette.muted,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = {
                                            if (tab.isUnsaved && tab.content.isNotBlank()) {
                                                closeConfirmTabIndex = idx
                                            } else {
                                                viewModel.closeNovaTab(idx)
                                            }
                                        },
                                        modifier = Modifier.size(22.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Close tab",
                                            tint = palette.faint,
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
                                    text = { Text("Rename tab") },
                                    onClick = {
                                        tabContextMenuIndex = null
                                        renameTabIndex = idx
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
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.newNovaTab() },
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("nova_new_tab_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = "New tab", tint = palette.muted)
                    }
                }
                HorizontalDivider(color = palette.border)
            }

            // 3. Find & Replace Bar
            AnimatedVisibility(visible = state.novaFind.isOpen && !state.novaZenMode) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = state.novaFind.query,
                            onValueChange = { viewModel.updateNovaFindQuery(it) },
                            placeholder = { Text("Find…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FindOptChip("Aa", state.novaFind.matchCase, palette) { viewModel.toggleNovaFindCase() }
                        FindOptChip("W", state.novaFind.wholeWord, palette) { viewModel.toggleNovaFindWord() }
                        FindOptChip(".*", state.novaFind.useRegex, palette) { viewModel.toggleNovaFindRegex() }
                        IconButton(onClick = { viewModel.navigateNovaFind(-1) }) {
                            Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Previous match", tint = palette.text)
                        }
                        IconButton(onClick = { viewModel.navigateNovaFind(1) }) {
                            Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = "Next match", tint = palette.text)
                        }
                        IconButton(onClick = { viewModel.closeNovaFind() }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close find", tint = palette.text)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = state.novaFind.replacement,
                            onValueChange = { viewModel.updateNovaReplaceText(it) },
                            placeholder = { Text("Replace with…") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (state.novaFind.matches.isEmpty()) "0" else "${state.novaFind.activeIndex + 1}/${state.novaFind.matches.size}",
                            color = palette.muted,
                            fontSize = 12.sp
                        )
                        OutlinedButton(onClick = { viewModel.replaceCurrentMatch() }) { Text("Replace") }
                        OutlinedButton(onClick = { viewModel.replaceAllMatches() }) { Text("All") }
                    }
                    HorizontalDivider(color = palette.border)
                }
            }

            // 4. Main Editor + Markdown Preview Area
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                .background(palette.border)
                        )
                    }
                    NovaMarkdownPreview(
                        source = tfv.text,
                        palette = palette,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            // 5. Status Bar (hidden in Zen mode)
            if (!state.novaZenMode) {
                HorizontalDivider(color = palette.border)
                val beforeCursor = tfv.text.take(minOf(tfv.selection.start, tfv.text.length))
                val ln = beforeCursor.count { it == '\n' } + 1
                val col = beforeCursor.length - (beforeCursor.lastIndexOf('\n') + 1) + 1
                val stats = state.activeNovaStats

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surface)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ln $ln, Col $col",
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { showGoto = true }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                    Text(
                        text = "${stats.words} words · ${stats.characters} chars · ~${stats.readingMinutes}m",
                        color = palette.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    IconButton(onClick = { showStats = true }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Outlined.BarChart, contentDescription = "Document statistics", tint = palette.muted, modifier = Modifier.size(16.dp))
                    }
                    Box {
                        Text(
                            text = activeTab?.language?.displayName ?: "Plain text",
                            color = palette.accentText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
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

        // Zen Mode exit chip
        if (state.novaZenMode) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.raised,
                border = androidx.compose.foundation.BorderStroke(1.dp, palette.border),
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
    closeConfirmTabIndex?.let { idx ->
        val tab = state.novaTabs.getOrNull(idx)
        AlertDialog(
            onDismissRequest = { closeConfirmTabIndex = null },
            title = { Text("Close \"${tab?.name ?: ""}\"?") },
            text = { Text("This tab has unsaved changes since it was last exported to a file.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.closeNovaTab(idx)
                    closeConfirmTabIndex = null
                }) { Text("Close tab") }
            },
            dismissButton = {
                OutlinedButton(onClick = { closeConfirmTabIndex = null }) { Text("Cancel") }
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
            TransformedText(
                NovaEngine.highlightCode(
                    text = raw.text,
                    language = language,
                    palette = palette,
                    matches = matches,
                    activeMatchIndex = activeMatchIndex
                ),
                OffsetMapping.Identity
            )
        }
    }

    val lineCount = remember(tfv.text) { max(1, tfv.text.count { it == '\n' } + 1) }
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Row(
        modifier = modifier
            .background(palette.bg)
            .verticalScroll(vScroll)
            .padding(vertical = 12.dp)
    ) {
        if (showLineNumbers) {
            Column(
                modifier = Modifier
                    .width(42.dp)
                    .padding(end = 8.dp),
                horizontalAlignment = Alignment.End
            ) {
                for (lineNum in 1..lineCount) {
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
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("novapad_editor_input")
            )
        }
    }
}

@Composable
private fun NovaMenuButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    palette: NovaPalette,
    expanded: Boolean,
    onToggle: () -> Unit,
    menuContent: @Composable () -> Unit
) {
    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggle)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = label, tint = palette.muted, modifier = Modifier.size(16.dp))
            Text(label, color = palette.muted, fontSize = 12.5.sp)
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
