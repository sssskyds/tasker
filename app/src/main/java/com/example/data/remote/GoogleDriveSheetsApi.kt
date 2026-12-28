package com.example.data.remote

import com.example.model.ChoiceLists
import com.example.model.NovaLanguage
import com.example.model.NovaTab
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TaskMerge
import com.example.model.VersionSnapshot
import com.example.util.NovaSyncMerger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

data class SheetTabMeta(
    val sheetId: Int,
    val title: String
)

data class SpreadsheetConnectResult(
    val sheetId: String,
    val title: String,
    val taskTabTitle: String,
    val taskSheetId: Int,
    val allTabs: List<SheetTabMeta>
)

data class DriveFileEntry(
    val id: String,
    val name: String,
    val mimeType: String,
    val modifiedTime: String
)

sealed class SaveTasksOutcome {
    data class Success(
        val newLastSheetValuesJson: String,
        val snapshotCreated: Boolean,
        val warning: String? = null
    ) : SaveTasksOutcome()

    data object ConflictDetected : SaveTasksOutcome()
}

data class RemoteNotesResult(
    val tabs: List<NovaTab>,
    val updatedAt: String?,
    val rawRowCount: Int
)

data class PushNotesResult(
    val truncated: Boolean,
    val updatedAt: String,
    val driveMirrorWarning: String? = null
)

data class NovaSheetSyncResult(
    val mergedTabs: List<NovaTab>,
    val changedLocally: Boolean,
    val pushed: Boolean,
    val truncated: Boolean,
    val updatedAt: String?,
    val conflictCount: Int,
    val remoteUpdatedCount: Int,
    val remoteAddedCount: Int,
    val remoteDeletedCount: Int,
    val driveMirrorWarning: String? = null,
    val pendingConflicts: List<com.example.util.NovaTabConflict> = emptyList()
)

class GoogleApiException(message: String, val httpCode: Int = 0) : Exception(message)

class GoogleDriveSheetsApi(
    private val oauthManager: GoogleOAuthManager,
    private val httpClient: OkHttpClient = OkHttpClient(),
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private const val SHEETS_API = "https://sheets.googleapis.com/v4/spreadsheets/"
        private const val DRIVE_FILES = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"
        const val BACKUP_PREFIX = "Backup "
        const val NOTES_TAB = "Notes"
        const val NOTES_FOLDER = "NovaPad Notes"
        const val MAX_VERSIONS = 5
        const val NOTE_CELL_LIMIT = 45_000

        fun extractSpreadsheetIdFromInput(input: String): String? {
            val trimmed = input.trim()
            val urlMatch = Regex("/spreadsheets/d/([A-Za-z0-9_-]{20,})").find(trimmed)
            if (urlMatch != null) return urlMatch.groupValues[1]
            val rawMatch = Regex("^([A-Za-z0-9_-]{20,})$").find(trimmed)
            return rawMatch?.groupValues?.get(1)
        }
    }

    private val notesTabTitleCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val driveMirroredContentCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val driveFileIdCache = java.util.concurrent.ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedNotesFolderId: String? = null

    fun clearSessionCaches() {
        notesTabTitleCache.clear()
        driveMirroredContentCache.clear()
        driveFileIdCache.clear()
        cachedNotesFolderId = null
    }

    private val sheetRowCounts = java.util.concurrent.ConcurrentHashMap<String, Int>()

    fun clearSheetCaches(sheetId: String) {
        if (sheetId.isNotBlank()) {
            notesTabTitleCache.remove(sheetId)
        }
        driveMirroredContentCache.clear()
        driveFileIdCache.clear()
    }

    private val driveMetaUnavailableSheets = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun fetchSpreadsheetModifiedTime(
        sheetId: String,
        clientId: String,
        clientSecret: String = ""
    ): String? {
        if (sheetId in driveMetaUnavailableSheets) return null
        return try {
            val resp = gFetch(
                "$DRIVE_FILES/$sheetId?fields=modifiedTime",
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
            resp["modifiedTime"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        } catch (err: GoogleApiException) {
            if (err.httpCode == 404 || err.httpCode == 403) {
                driveMetaUnavailableSheets.add(sheetId)
                null
            } else {
                throw err
            }
        }
    }

    private fun a1(title: String): String = "'" + title.replace("'", "''") + "'"

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private suspend fun gFetch(
        url: String,
        method: String = "GET",
        bodyJson: String? = null,
        clientIdForRefresh: String = "",
        clientSecretForRefresh: String = "",
        retryOn401: Boolean = true
    ): JsonObject = withContext(Dispatchers.IO) {
        val tok = oauthManager.accessToken
            ?: throw GoogleApiException("Not signed in — please sign in with Google first", 401)
        val reqBuilder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $tok")

        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post((bodyJson ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType()))
            "PUT" -> reqBuilder.put((bodyJson ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType()))
            else -> reqBuilder.method(method, bodyJson?.toRequestBody("application/json; charset=utf-8".toMediaType()))
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 401 && retryOn401) {
                val refreshed = oauthManager.refreshAccessTokenIfPossible(
                    clientId = clientIdForRefresh,
                    clientSecret = clientSecretForRefresh,
                    forceInvalidateCurrentToken = true
                )
                if (refreshed) {
                    return@withContext gFetch(
                        url = url,
                        method = method,
                        bodyJson = bodyJson,
                        clientIdForRefresh = clientIdForRefresh,
                        clientSecretForRefresh = clientSecretForRefresh,
                        retryOn401 = false
                    )
                }
                throw GoogleApiException("Your Google session expired — sign in again to continue", 401)
            }
            if (!resp.isSuccessful) {
                val msg = runCatching {
                    json.parseToJsonElement(raw).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                }.getOrNull() ?: "HTTP ${resp.code}"
                throw GoogleApiException(msg, resp.code)
            }
            if (raw.isBlank()) buildJsonObject {} else json.parseToJsonElement(raw).jsonObject
        }
    }

    fun extractSpreadsheetId(input: String): String? {
        val trimmed = input.trim()
        val urlMatch = Regex("/spreadsheets/d/([A-Za-z0-9_-]{20,})").find(trimmed)
        if (urlMatch != null) return urlMatch.groupValues[1]
        val rawMatch = Regex("^([A-Za-z0-9_-]{20,})$").find(trimmed)
        return rawMatch?.groupValues?.get(1)
    }

    suspend fun listDriveSpreadsheets(clientId: String, clientSecret: String = ""): List<DriveFileEntry> {
        val query = "(mimeType='application/vnd.google-apps.spreadsheet' or mimeType='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet') and trashed=false"
        val url = "$DRIVE_FILES?q=${enc(query)}&orderBy=modifiedTime%20desc&pageSize=30&fields=files(id,name,mimeType,modifiedTime)"
        val resp = gFetch(url, clientIdForRefresh = clientId, clientSecretForRefresh = clientSecret)
        val arr = resp["files"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.content ?: "Untitled"
            val mime = obj["mimeType"]?.jsonPrimitive?.content ?: ""
            val mod = obj["modifiedTime"]?.jsonPrimitive?.content ?: ""
            DriveFileEntry(id, name, mime, mod)
        }
    }

    suspend fun createNewTrackerSheet(
        title: String = "Daily Task Tracker",
        clientId: String,
        clientSecret: String = ""
    ): SpreadsheetConnectResult {
        val cleanTitle = title.trim().ifBlank { "Daily Task Tracker" }
        val createPayload = buildJsonObject {
            put("properties", buildJsonObject { put("title", cleanTitle) })
            put("sheets", buildJsonArray {
                listOf("Task Log", "Lists", NOTES_TAB).forEach { tabName ->
                    add(buildJsonObject {
                        put("properties", buildJsonObject {
                            put("title", tabName)
                            put("gridProperties", buildJsonObject { put("frozenRowCount", 1) })
                        })
                    })
                }
            })
        }.toString()

        val created = gFetch(
            url = "https://sheets.googleapis.com/v4/spreadsheets",
            method = "POST",
            bodyJson = createPayload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val newSheetId = created["spreadsheetId"]?.jsonPrimitive?.content
            ?: throw GoogleApiException("Google Sheets did not return a spreadsheet ID")
        val tabs = created["sheets"]?.jsonArray?.mapNotNull { s ->
            val p = s.jsonObject["properties"]?.jsonObject ?: return@mapNotNull null
            val id = p["sheetId"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val tabTitle = p["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
            SheetTabMeta(id, tabTitle)
        }.orEmpty()
        val taskTab = tabs.firstOrNull { it.title == "Task Log" } ?: SheetTabMeta(0, "Task Log")

        // Write Task Log headers (A:I + optional J: Task ID & K: Updated)
        val taskHeader = listOf(
            listOf("Date", "Status", "Customer", "Project", "IC / Device", "Description", "Deliverables", "Priority", "Follow-up", "Task ID", "Updated")
        )
        gFetch(
            url = "$SHEETS_API$newSheetId/values/${enc(a1("Task Log") + "!A1:K1")}?valueInputOption=RAW",
            method = "PUT",
            bodyJson = buildValuesPayload(taskHeader),
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )

        // Write default Choice Lists
        saveChoiceLists(newSheetId, ChoiceLists(), clientId, clientSecret)

        // Write Notes headers (A:D + optional E: Tab ID)
        val notesHeader = listOf(listOf("Tab name", "Language", "Content", "Updated", "Tab ID"))
        gFetch(
            url = "$SHEETS_API$newSheetId/values/${enc(a1(NOTES_TAB) + "!A1:E1")}?valueInputOption=RAW",
            method = "PUT",
            bodyJson = buildValuesPayload(notesHeader),
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        notesTabTitleCache[newSheetId] = NOTES_TAB

        return SpreadsheetConnectResult(
            sheetId = newSheetId,
            title = cleanTitle,
            taskTabTitle = taskTab.title,
            taskSheetId = taskTab.sheetId,
            allTabs = tabs
        )
    }

    suspend fun convertXlsxToGoogleSheets(fileId: String, clientId: String, clientSecret: String = ""): String {
        var name = "Daily Task Tracker"
        runCatching {
            val meta = gFetch("$DRIVE_FILES/$fileId?fields=name", clientIdForRefresh = clientId, clientSecretForRefresh = clientSecret)
            val rawName = meta["name"]?.jsonPrimitive?.content
            if (!rawName.isNullOrBlank()) {
                name = rawName.replace(Regex("\\.xlsx?$", RegexOption.IGNORE_CASE), "")
            }
        }
        val payload = buildJsonObject {
            put("mimeType", "application/vnd.google-apps.spreadsheet")
            put("name", name)
        }.toString()
        val copy = gFetch(
            "$DRIVE_FILES/$fileId/copy",
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        return copy["id"]?.jsonPrimitive?.content
            ?: throw GoogleApiException("Conversion did not return a spreadsheet ID")
    }

    suspend fun connectSheet(sheetId: String, clientId: String, clientSecret: String = ""): SpreadsheetConnectResult {
        val meta = gFetch(
            "$SHEETS_API$sheetId?fields=properties.title,sheets.properties",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val title = meta["properties"]?.jsonObject?.get("title")?.jsonPrimitive?.content ?: "Daily Task Tracker"
        val tabs = meta["sheets"]?.jsonArray?.mapNotNull { s ->
            val p = s.jsonObject["properties"]?.jsonObject ?: return@mapNotNull null
            val id = p["sheetId"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val tabTitle = p["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
            SheetTabMeta(id, tabTitle)
        }.orEmpty()

        val taskTab = tabs.firstOrNull { it.title == "Task Log" }
            ?: tabs.firstOrNull {
                !it.title.startsWith(BACKUP_PREFIX) &&
                    !it.title.trim().equals(NOTES_TAB, ignoreCase = true) &&
                    it.title !in setOf("Lists", "Dashboard", "How To Use")
            }
            ?: throw GoogleApiException(
                "No Task Log tab found in this sheet — create a tab named \"Task Log\" first, then reconnect."
            )

        tabs.firstOrNull { it.title.trim().equals(NOTES_TAB, ignoreCase = true) }?.let { notesMeta ->
            notesTabTitleCache[sheetId] = notesMeta.title
        }

        return SpreadsheetConnectResult(
            sheetId = sheetId,
            title = title,
            taskTabTitle = taskTab.title,
            taskSheetId = taskTab.sheetId,
            allTabs = tabs
        )
    }

    suspend fun loadChoiceLists(
        sheetId: String,
        tabs: List<SheetTabMeta>,
        clientId: String,
        clientSecret: String = ""
    ): ChoiceLists? {
        if (tabs.none { it.title == "Lists" }) return null
        val v = gFetch(
            "$SHEETS_API$sheetId/values/${enc(a1("Lists") + "!A1:D")}",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val rowsV = v["values"]?.jsonArray ?: return null
        if (rowsV.isEmpty()) return null

        val hdr = rowsV[0].jsonArray.map { it.jsonPrimitive.content.lowercase() }
        var statusCol = -1
        var customerCol = -1
        var icCol = -1
        var priorityCol = -1
        hdr.forEachIndexed { idx, h ->
            when {
                h.contains("status") -> statusCol = idx
                h.contains("customer") -> customerCol = idx
                h.contains("ic") || h.contains("device") -> icCol = idx
                h.contains("priorit") -> priorityCol = idx
            }
        }
        val hasHeader = statusCol >= 0 || customerCol >= 0 || priorityCol >= 0 || icCol >= 0
        val body = if (hasHeader) rowsV.drop(1) else rowsV
        if (!hasHeader) {
            statusCol = 0
            customerCol = 1
            icCol = -1
            priorityCol = 2
            val fourCol = body.count { row ->
                row.jsonArray.getOrNull(3)?.jsonPrimitive?.content?.trim()?.isNotEmpty() == true
            }
            if (fourCol > body.size / 2) {
                icCol = 2
                priorityCol = 3
            }
        }

        fun extractCol(idx: Int): List<String> {
            if (idx < 0) return emptyList()
            return body.mapNotNull { row ->
                row.jsonArray.getOrNull(idx)?.jsonPrimitive?.content?.trim()?.takeIf { it.isNotEmpty() }
            }.distinct()
        }

        val st = extractCol(statusCol)
        val cu = extractCol(customerCol)
        val ic = extractCol(icCol)
        val pr = extractCol(priorityCol)
        return ChoiceLists(
            statuses = st.ifEmpty { ChoiceLists.DEFAULT_STATUSES },
            customers = cu,
            ics = ic,
            priorities = pr.ifEmpty { ChoiceLists.DEFAULT_PRIORITIES }
        )
    }

    suspend fun saveChoiceLists(sheetId: String, lists: ChoiceLists, clientId: String, clientSecret: String = "") {
        ensureTab(sheetId, "Lists", clientId, clientSecret)
        val maxLen = maxOf(lists.statuses.size, lists.customers.size, lists.ics.size, lists.priorities.size)
        val rows = mutableListOf(listOf("Status", "Customer", "IC / Device", "Priority"))
        for (i in 0 until maxLen) {
            rows.add(
                listOf(
                    lists.statuses.getOrElse(i) { "" },
                    lists.customers.getOrElse(i) { "" },
                    lists.ics.getOrElse(i) { "" },
                    lists.priorities.getOrElse(i) { "" }
                )
            )
        }
        var oldLen = rows.size
        runCatching {
            val cur = gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1("Lists") + "!A1:D")}",
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
            oldLen = cur["values"]?.jsonArray?.size ?: rows.size
        }
        val body = buildValuesPayload(rows)
        gFetch(
            "$SHEETS_API$sheetId/values/${enc(a1("Lists") + "!A1:D${rows.size}")}?valueInputOption=RAW",
            method = "PUT",
            bodyJson = body,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        if (oldLen > rows.size) {
            gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1("Lists") + "!A${rows.size + 1}:D$oldLen")}:clear",
                method = "POST",
                bodyJson = "{}",
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
        }
    }

    suspend fun loadTaskRows(
        sheetId: String,
        taskTabTitle: String,
        clientId: String,
        clientSecret: String = ""
    ): Pair<List<TaskItem>, String> {
        val rawValues = fetchTaskSheetValues(sheetId, taskTabTitle, clientId, clientSecret)
        val seenIds = HashSet<String>()
        val tasks = rawValues.mapIndexed { idx, row ->
            val rawDate = row.getOrElse(0) { "" }
            val rawFollowUp = row.getOrElse(8) { "" }
            // A row copied inside the Sheet repeats its Task ID; it is still a separate task
            val stableId = row.getOrElse(9) { "" }.trim().takeIf { it.isNotEmpty() && seenIds.add(it) }
                ?: UUID.randomUUID().toString()
            val updatedAt = row.getOrElse(10) { "" }.trim()
            TaskItem(
                id = stableId,
                date = TaskDateUtils.normalizeIso(rawDate).ifEmpty { rawDate },
                status = row.getOrElse(1) { "" },
                customer = row.getOrElse(2) { "" },
                project = row.getOrElse(3) { "" },
                ic = row.getOrElse(4) { "" },
                description = row.getOrElse(5) { "" },
                deliverables = row.getOrElse(6) { "" },
                priority = row.getOrElse(7) { "" },
                followUp = TaskDateUtils.normalizeIso(rawFollowUp).ifEmpty { rawFollowUp },
                sortOrder = idx,
                updatedAt = updatedAt
            )
        }
        return tasks to json.encodeToString(rawValues)
    }

    suspend fun fetchRemoteTasks(
        sheetId: String,
        taskTabTitle: String,
        clientId: String,
        clientSecret: String = ""
    ): Pair<List<TaskItem>, String> = loadTaskRows(sheetId, taskTabTitle, clientId, clientSecret)

    private suspend fun fetchTaskSheetValues(
        sheetId: String,
        tabTitle: String,
        clientId: String,
        clientSecret: String = ""
    ): List<List<String>> {
        val v = gFetch(
            "$SHEETS_API$sheetId/values/${enc(a1(tabTitle) + "!A2:K")}?valueRenderOption=FORMATTED_VALUE",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val arr = v["values"]?.jsonArray ?: JsonArray(emptyList())
        // Blank rows are skipped below but still take up space that a save has to clear
        sheetRowCounts["$sheetId|$tabTitle"] = arr.size
        return arr.map { row ->
            (0 until 11).map { colIdx ->
                row.jsonArray.getOrNull(colIdx)?.jsonPrimitive?.content ?: ""
            }
        }.filter { row -> row.take(9).any { it.trim().isNotEmpty() } }
    }

    suspend fun saveTasksSafe(
        sheetId: String,
        taskTabTitle: String,
        taskSheetId: Int?,
        tasks: List<TaskItem>,
        lastSheetValuesJson: String,
        forceOverwrite: Boolean,
        createSnapshot: Boolean,
        clientId: String,
        clientSecret: String = ""
    ): SaveTasksOutcome {
        // Single Sheet read for both conflict guard and trailing-row clear count (Bug A-12 fix)
        // A failed read fails the save: writing without it could overwrite someone else's changes
        val currentRemote = fetchTaskSheetValues(sheetId, taskTabTitle, clientId, clientSecret)
        if (!forceOverwrite && TaskMerge.sheetChanged(lastSheetValuesJson, currentRemote)) {
            return SaveTasksOutcome.ConflictDetected
        }

        val warnings = mutableListOf<String>()
        var snapshotCreated = false
        val effectiveTaskSheetId = taskSheetId ?: runCatching {
            connectSheet(sheetId, clientId, clientSecret).taskSheetId
        }.getOrNull()

        if (createSnapshot && effectiveTaskSheetId != null) {
            runCatching {
                snapshotVersion(sheetId, effectiveTaskSheetId, clientId, clientSecret)
                snapshotCreated = true
            }.onFailure { err ->
                warnings.add("Snapshot failed (${err.message}) — saved anyway")
            }
        }

        val nowIso = Instant.now().toString()
        val sorted = tasks.sortedBy { it.date.ifBlank { "9999-99-99" } }
        val values = sorted.map { t ->
            listOf(
                TaskDateUtils.normalizeIso(t.date).ifEmpty { t.date },
                t.status,
                t.customer,
                t.project,
                t.ic,
                t.description,
                t.deliverables,
                t.priority,
                TaskDateUtils.normalizeIso(t.followUp).ifEmpty { t.followUp },
                t.id.ifBlank { UUID.randomUUID().toString() },
                t.updatedAt.ifBlank { nowIso }
            )
        }
        writeTaskValues(
            sheetId = sheetId,
            taskTabTitle = taskTabTitle,
            values = values,
            clientId = clientId,
            clientSecret = clientSecret,
            knownRemoteRowCount = sheetRowCounts["$sheetId|$taskTabTitle"]
        )

        if (snapshotCreated) {
            runCatching {
                trimVersions(sheetId, clientId, clientSecret)
            }.onFailure { err ->
                warnings.add("Could not trim old snapshots (${err.message})")
            }
        }

        return SaveTasksOutcome.Success(
            newLastSheetValuesJson = json.encodeToString(values),
            snapshotCreated = snapshotCreated,
            warning = warnings.joinToString("; ").takeIf { it.isNotBlank() }
        )
    }

    private suspend fun writeTaskValues(
        sheetId: String,
        taskTabTitle: String,
        values: List<List<String>>,
        clientId: String,
        clientSecret: String = "",
        knownRemoteRowCount: Int? = null
    ) {
        var oldLen = knownRemoteRowCount ?: values.size
        if (knownRemoteRowCount == null) {
            runCatching {
                val cur = gFetch(
                    "$SHEETS_API$sheetId/values/${enc(a1(taskTabTitle) + "!A2:K")}",
                    clientIdForRefresh = clientId,
                    clientSecretForRefresh = clientSecret
                )
                oldLen = cur["values"]?.jsonArray?.size ?: values.size
            }
        }

        if (values.isEmpty()) {
            if (oldLen > 0) {
                gFetch(
                    "$SHEETS_API$sheetId/values/${enc(a1(taskTabTitle) + "!A2:K${oldLen + 1}")}:clear",
                    method = "POST",
                    bodyJson = "{}",
                    clientIdForRefresh = clientId,
                    clientSecretForRefresh = clientSecret
                )
            }
        } else {
            gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1(taskTabTitle) + "!A2:K${values.size + 1}")}?valueInputOption=RAW",
                method = "PUT",
                bodyJson = buildValuesPayload(values),
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
            if (oldLen > values.size) {
                gFetch(
                    "$SHEETS_API$sheetId/values/${enc(a1(taskTabTitle) + "!A${values.size + 2}:K${oldLen + 1}")}:clear",
                    method = "POST",
                    bodyJson = "{}",
                    clientIdForRefresh = clientId,
                    clientSecretForRefresh = clientSecret
                )
            }
        }
    }

    suspend fun getBackupTabs(sheetId: String, clientId: String, clientSecret: String = ""): List<VersionSnapshot> {
        val meta = gFetch(
            "$SHEETS_API$sheetId?fields=sheets.properties",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val tabs = meta["sheets"]?.jsonArray?.mapNotNull { s ->
            val p = s.jsonObject["properties"]?.jsonObject ?: return@mapNotNull null
            val id = p["sheetId"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
            val title = p["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
            if (!title.startsWith(BACKUP_PREFIX)) return@mapNotNull null
            VersionSnapshot(
                id = id.toString(),
                title = title,
                timestampLabel = title.removePrefix(BACKUP_PREFIX),
                isLocal = false
            )
        }.orEmpty()
        return tabs.sortedByDescending { it.title }
    }

    private suspend fun snapshotVersion(sheetId: String, taskSheetId: Int, clientId: String, clientSecret: String = "") {
        val randSuffix = UUID.randomUUID().toString().take(4)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss.SSS")) + "-$randSuffix"
        val payload = buildJsonObject {
            put("requests", buildJsonArray {
                add(buildJsonObject {
                    put("duplicateSheet", buildJsonObject {
                        put("sourceSheetId", taskSheetId)
                        put("newSheetName", "$BACKUP_PREFIX$stamp")
                    })
                })
            })
        }.toString()
        gFetch(
            "$SHEETS_API$sheetId:batchUpdate",
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
    }

    private suspend fun trimVersions(sheetId: String, clientId: String, clientSecret: String = "") {
        val backups = getBackupTabs(sheetId, clientId, clientSecret).sortedBy { it.title }
        val excess = backups.size - MAX_VERSIONS
        if (excess <= 0) return
        val reqs = buildJsonArray {
            backups.take(excess).forEach { b ->
                add(buildJsonObject {
                    put("deleteSheet", buildJsonObject {
                        put("sheetId", b.id.toInt())
                    })
                })
            }
        }
        val payload = buildJsonObject { put("requests", reqs) }.toString()
        gFetch(
            "$SHEETS_API$sheetId:batchUpdate",
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
    }

    suspend fun restoreBackupTab(
        sheetId: String,
        backupTitle: String,
        taskTabTitle: String,
        taskSheetId: Int?,
        clientId: String,
        clientSecret: String = ""
    ): Pair<List<TaskItem>, String> {
        if (taskSheetId != null) {
            runCatching { snapshotVersion(sheetId, taskSheetId, clientId, clientSecret) }
        }
        val backupValues = fetchTaskSheetValues(sheetId, backupTitle, clientId, clientSecret)
        writeTaskValues(sheetId, taskTabTitle, backupValues, clientId, clientSecret)
        runCatching { trimVersions(sheetId, clientId, clientSecret) }
        return loadTaskRows(sheetId, taskTabTitle, clientId, clientSecret)
    }

    suspend fun deleteBackupTab(sheetId: String, backupSheetId: Int, clientId: String, clientSecret: String = "") {
        val payload = buildJsonObject {
            put("requests", buildJsonArray {
                add(buildJsonObject {
                    put("deleteSheet", buildJsonObject {
                        put("sheetId", backupSheetId)
                    })
                })
            })
        }.toString()
        gFetch(
            "$SHEETS_API$sheetId:batchUpdate",
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
    }

    suspend fun uploadDeliverableAttachment(
        sheetId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        clientId: String,
        clientSecret: String = "",
        retryOn401: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        val tok = oauthManager.accessToken
            ?: throw GoogleApiException("Sign in first to attach files to Drive", 401)
        val parents = runCatching {
            val m = gFetch("$DRIVE_FILES/$sheetId?fields=parents", clientIdForRefresh = clientId, clientSecretForRefresh = clientSecret)
            m["parents"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.content
        }.getOrNull()

        val metaJson = buildJsonObject {
            put("name", fileName)
            if (!parents.isNullOrBlank()) {
                put("parents", buildJsonArray { add(JsonPrimitive(parents)) })
            }
        }.toString()

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addPart(
                okhttp3.Headers.headersOf("Content-Type", "application/json; charset=UTF-8"),
                metaJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
            )
            .addFormDataPart(
                "file",
                fileName,
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()

        val req = Request.Builder()
            .url("$DRIVE_UPLOAD?uploadType=multipart")
            .header("Authorization", "Bearer $tok")
            .post(multipart)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 401 && retryOn401 && oauthManager.refreshAccessTokenIfPossible(clientId, clientSecret, forceInvalidateCurrentToken = true)) {
                return@withContext uploadDeliverableAttachment(
                    sheetId = sheetId,
                    fileName = fileName,
                    mimeType = mimeType,
                    bytes = bytes,
                    clientId = clientId,
                    clientSecret = clientSecret,
                    retryOn401 = false
                )
            }
            if (!resp.isSuccessful) {
                throw GoogleApiException("Drive upload failed (HTTP ${resp.code})", resp.code)
            }
            val id = json.parseToJsonElement(raw).jsonObject["id"]?.jsonPrimitive?.content
                ?: throw GoogleApiException("Upload did not return file ID")
            "https://drive.google.com/file/d/$id/view"
        }
    }

    suspend fun loadNotesFromSheet(
        sheetId: String,
        clientId: String,
        clientSecret: String = "",
        knownTabs: List<SheetTabMeta>? = null
    ): List<NovaTab> = loadNotesFromSheetWithMeta(sheetId, clientId, clientSecret, knownTabs).tabs

    suspend fun loadNotesFromSheetWithMeta(
        sheetId: String,
        clientId: String,
        clientSecret: String = "",
        knownTabs: List<SheetTabMeta>? = null
    ): RemoteNotesResult {
        val knownNotesTitle = knownTabs?.firstOrNull { it.title.trim().equals(NOTES_TAB, ignoreCase = true) }?.title
        if (knownTabs != null && knownNotesTitle == null) {
            return RemoteNotesResult(emptyList(), null, 0)
        }
        val resolvedTitle = knownNotesTitle
            ?: notesTabTitleCache[sheetId]
            ?: findTabTitleIgnoreCase(sheetId, NOTES_TAB, clientId, clientSecret)
            ?: return RemoteNotesResult(emptyList(), null, 0)
        notesTabTitleCache[sheetId] = resolvedTitle

        val v = try {
            gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1(resolvedTitle) + "!A2:E")}",
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
        } catch (err: GoogleApiException) {
            if (err.httpCode == 400) {
                notesTabTitleCache.remove(sheetId)
                val refreshedTitle = findTabTitleIgnoreCase(sheetId, NOTES_TAB, clientId, clientSecret)
                if (refreshedTitle == null) {
                    return RemoteNotesResult(emptyList(), null, 0)
                }
                notesTabTitleCache[sheetId] = refreshedTitle
                if (refreshedTitle != resolvedTitle) {
                    gFetch(
                        "$SHEETS_API$sheetId/values/${enc(a1(refreshedTitle) + "!A2:E")}",
                        clientIdForRefresh = clientId,
                        clientSecretForRefresh = clientSecret
                    )
                } else {
                    throw err
                }
            } else {
                throw err
            }
        }

        val arr = v["values"]?.jsonArray ?: return RemoteNotesResult(emptyList(), null, 0)
        val rawRows = arr.map { row ->
            (0 until 5).map { colIdx ->
                row.jsonArray.getOrNull(colIdx)?.jsonPrimitive?.content ?: ""
            }
        }
        val (tabs, maxUpdatedAt) = NovaSyncMerger.decodeNovaSheetRows(rawRows)
        return RemoteNotesResult(
            tabs = tabs,
            updatedAt = maxUpdatedAt,
            rawRowCount = arr.size
        )
    }

    suspend fun syncNotesWithThreeWayMerge(
        sheetId: String,
        localTabs: List<NovaTab>,
        baseTabs: List<NovaTab>?,
        localDirty: Boolean,
        clientId: String,
        clientSecret: String = "",
        preloadedRemote: RemoteNotesResult? = null,
        knownTabs: List<SheetTabMeta>? = null
    ): NovaSheetSyncResult {
        val remote = preloadedRemote ?: loadNotesFromSheetWithMeta(sheetId, clientId, clientSecret, knownTabs)
        val merge = NovaSyncMerger.mergeTabSets(
            base = baseTabs,
            local = localTabs,
            remote = remote.tabs,
            localDirty = localDirty
        )
        // If both devices edited the same note, pause before pushing so the user can choose which changes to keep.
        if (merge.conflicts.isNotEmpty()) {
            return NovaSheetSyncResult(
                mergedTabs = merge.mergedTabs,
                changedLocally = false,
                pushed = false,
                truncated = false,
                updatedAt = remote.updatedAt,
                conflictCount = merge.conflictCount,
                remoteUpdatedCount = merge.remoteUpdatedCount,
                remoteAddedCount = merge.remoteAddedCount,
                remoteDeletedCount = merge.remoteDeletedCount,
                pendingConflicts = merge.conflicts
            )
        }
        if (!merge.shouldPush) {
            return NovaSheetSyncResult(
                mergedTabs = merge.mergedTabs,
                changedLocally = merge.changedLocally,
                pushed = false,
                truncated = false,
                updatedAt = remote.updatedAt,
                conflictCount = merge.conflictCount,
                remoteUpdatedCount = merge.remoteUpdatedCount,
                remoteAddedCount = merge.remoteAddedCount,
                remoteDeletedCount = merge.remoteDeletedCount
            )
        }
        val push = pushNotesToSheetAndDrive(
            sheetId = sheetId,
            tabs = merge.mergedTabs,
            knownRawRowCount = remote.rawRowCount,
            clientId = clientId,
            clientSecret = clientSecret
        )
        val finalizedTabs = merge.mergedTabs.mapIndexed { idx, tab ->
            tab.copy(
                savedContent = tab.content,
                position = idx,
                updatedAt = tab.updatedAt.ifBlank { push.updatedAt }
            )
        }
        return NovaSheetSyncResult(
            mergedTabs = finalizedTabs,
            changedLocally = merge.changedLocally,
            pushed = true,
            truncated = push.truncated,
            updatedAt = push.updatedAt,
            conflictCount = merge.conflictCount,
            remoteUpdatedCount = merge.remoteUpdatedCount,
            remoteAddedCount = merge.remoteAddedCount,
            remoteDeletedCount = merge.remoteDeletedCount,
            driveMirrorWarning = push.driveMirrorWarning
        )
    }

    suspend fun pushNotesToSheetAndDrive(
        sheetId: String,
        tabs: List<NovaTab>,
        knownRawRowCount: Int? = null,
        clientId: String,
        clientSecret: String = ""
    ): PushNotesResult {
        var notesTitle = ensureTabIgnoreCase(sheetId, NOTES_TAB, clientId, clientSecret)
        notesTabTitleCache[sheetId] = notesTitle

        val now = Instant.now().toString()
        val (rows, _) = NovaSyncMerger.encodeNovaTabsToSheetRows(tabs, now, NOTE_CELL_LIMIT)

        var oldNotes = if (knownRawRowCount != null) knownRawRowCount + 1 else rows.size
        if (knownRawRowCount == null) {
            runCatching {
                val cur = gFetch(
                    "$SHEETS_API$sheetId/values/${enc(a1(notesTitle) + "!A1:E")}",
                    clientIdForRefresh = clientId,
                    clientSecretForRefresh = clientSecret
                )
                oldNotes = cur["values"]?.jsonArray?.size ?: rows.size
            }
        }

        try {
            gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1(notesTitle) + "!A1:E${rows.size}")}?valueInputOption=RAW",
                method = "PUT",
                bodyJson = buildValuesPayload(rows),
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
        } catch (err: GoogleApiException) {
            if (err.httpCode == 400) {
                notesTabTitleCache.remove(sheetId)
                notesTitle = ensureTabIgnoreCase(sheetId, NOTES_TAB, clientId, clientSecret)
                notesTabTitleCache[sheetId] = notesTitle
                gFetch(
                    "$SHEETS_API$sheetId/values/${enc(a1(notesTitle) + "!A1:E${rows.size}")}?valueInputOption=RAW",
                    method = "PUT",
                    bodyJson = buildValuesPayload(rows),
                    clientIdForRefresh = clientId,
                    clientSecretForRefresh = clientSecret
                )
            } else {
                throw err
            }
        }
        if (oldNotes > rows.size) {
            gFetch(
                "$SHEETS_API$sheetId/values/${enc(a1(notesTitle) + "!A${rows.size + 1}:E$oldNotes")}:clear",
                method = "POST",
                bodyJson = "{}",
                clientIdForRefresh = clientId,
                clientSecretForRefresh = clientSecret
            )
        }

        val driveMirrorWarning = runCatching {
            pushNoteFilesToDrive(tabs, clientId, clientSecret)
            null
        }.getOrElse { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
            err.message ?: "Drive file mirror skipped"
        }
        return PushNotesResult(
            truncated = false,
            updatedAt = now,
            driveMirrorWarning = driveMirrorWarning
        )
    }

    private suspend fun ensureNotesFolder(clientId: String, clientSecret: String = ""): String {
        cachedNotesFolderId?.let { return it }
        val q = enc("name='$NOTES_FOLDER' and mimeType='application/vnd.google-apps.folder' and trashed=false")
        val r = gFetch("$DRIVE_FILES?q=$q&fields=files(id)", clientIdForRefresh = clientId, clientSecretForRefresh = clientSecret)
        val existing = r["files"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
        if (!existing.isNullOrBlank()) {
            cachedNotesFolderId = existing
            return existing
        }

        val payload = buildJsonObject {
            put("name", NOTES_FOLDER)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val created = gFetch(
            DRIVE_FILES,
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val id = created["id"]?.jsonPrimitive?.content
            ?: throw GoogleApiException("Failed to create NovaPad Notes folder")
        cachedNotesFolderId = id
        return id
    }

    private suspend fun pushNoteFilesToDrive(
        tabs: List<NovaTab>,
        clientId: String,
        clientSecret: String = "",
        retryOn401: Boolean = true
    ): Unit = withContext(Dispatchers.IO) {
        val tok = oauthManager.accessToken ?: return@withContext
        val folderId = ensureNotesFolder(clientId, clientSecret)
        val usedNames = mutableSetOf<String>()
        for (t in tabs) {
            val cleanBase = t.name.replace(Regex("[\\\\/:*?\"<>|]"), "-").trim().ifBlank { "Untitled" }
            var fileName = if (Regex("\\.[A-Za-z0-9]{1,8}$").containsMatchIn(cleanBase)) {
                cleanBase
            } else {
                cleanBase + t.language.extension
            }
            if (fileName in usedNames) {
                val dot = fileName.lastIndexOf('.')
                val base = if (dot > 0) fileName.substring(0, dot) else fileName
                val ext = if (dot > 0) fileName.substring(dot) else ""
                var n = 2
                while ("$base-$n$ext" in usedNames) n++
                fileName = "$base-$n$ext"
            }
            usedNames.add(fileName)

            if (driveMirroredContentCache[fileName] == t.content) continue

            val existingId = driveFileIdCache[fileName] ?: run {
                val escapedName = fileName.replace("'", "\\'")
                val q = enc("name='$escapedName' and '$folderId' in parents and trashed=false")
                val search = gFetch("$DRIVE_FILES?q=$q&fields=files(id)", clientIdForRefresh = clientId, clientSecretForRefresh = clientSecret)
                search["files"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
            }

            var hit401 = false
            if (!existingId.isNullOrBlank()) {
                val req = Request.Builder()
                    .url("$DRIVE_UPLOAD/$existingId?uploadType=media")
                    .header("Authorization", "Bearer $tok")
                    .patch(t.content.toRequestBody("text/plain; charset=UTF-8".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401) hit401 = true
                    else if (resp.isSuccessful) {
                        driveFileIdCache[fileName] = existingId
                        driveMirroredContentCache[fileName] = t.content
                    }
                }
            } else {
                val metaJson = buildJsonObject {
                    put("name", fileName)
                    put("parents", buildJsonArray { add(JsonPrimitive(folderId)) })
                }.toString()
                val multipart = MultipartBody.Builder()
                    .setType("multipart/related".toMediaType())
                    .addPart(metaJson.toRequestBody("application/json; charset=UTF-8".toMediaType()))
                    .addPart(t.content.toRequestBody("text/plain; charset=UTF-8".toMediaType()))
                    .build()
                val req = Request.Builder()
                    .url("$DRIVE_UPLOAD?uploadType=multipart")
                    .header("Authorization", "Bearer $tok")
                    .post(multipart)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (resp.code == 401) hit401 = true
                    else if (resp.isSuccessful) {
                        runCatching {
                            json.parseToJsonElement(raw).jsonObject["id"]?.jsonPrimitive?.content
                        }.getOrNull()?.let { createdId ->
                            driveFileIdCache[fileName] = createdId
                        }
                        driveMirroredContentCache[fileName] = t.content
                    }
                }
            }
            if (hit401 && retryOn401 && oauthManager.refreshAccessTokenIfPossible(clientId, clientSecret, forceInvalidateCurrentToken = true)) {
                pushNoteFilesToDrive(tabs, clientId, clientSecret, retryOn401 = false)
                return@withContext
            }
        }

        val orphanNames = driveFileIdCache.keys.filter { it !in usedNames }
        for (orphan in orphanNames) {
            val fileId = driveFileIdCache.remove(orphan)
            driveMirroredContentCache.remove(orphan)
            if (!fileId.isNullOrBlank()) {
                runCatching {
                    gFetch(
                        url = "$DRIVE_FILES/$fileId",
                        method = "PATCH",
                        bodyJson = "{\"trashed\":true}",
                        clientIdForRefresh = clientId,
                        clientSecretForRefresh = clientSecret
                    )
                }
            }
        }
    }

    private suspend fun findTabTitleIgnoreCase(
        sheetId: String,
        targetTitle: String,
        clientId: String,
        clientSecret: String = ""
    ): String? {
        val meta = gFetch(
            "$SHEETS_API$sheetId?fields=sheets.properties",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        return meta["sheets"]?.jsonArray?.firstOrNull {
            it.jsonObject["properties"]?.jsonObject?.get("title")?.jsonPrimitive?.content
                ?.trim()?.equals(targetTitle.trim(), ignoreCase = true) == true
        }?.jsonObject?.get("properties")?.jsonObject?.get("title")?.jsonPrimitive?.content
    }

    private suspend fun ensureTabIgnoreCase(
        sheetId: String,
        title: String,
        clientId: String,
        clientSecret: String = ""
    ): String {
        if (title.equals(NOTES_TAB, ignoreCase = true)) {
            notesTabTitleCache[sheetId]?.let { return it }
        }
        val existingTitle = findTabTitleIgnoreCase(sheetId, title, clientId, clientSecret)
        if (!existingTitle.isNullOrBlank()) return existingTitle
        ensureTab(sheetId, title, clientId, clientSecret)
        return title
    }

    private suspend fun ensureTab(sheetId: String, title: String, clientId: String, clientSecret: String = ""): Int {
        val meta = gFetch(
            "$SHEETS_API$sheetId?fields=sheets.properties",
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        val existing = meta["sheets"]?.jsonArray?.firstOrNull {
            it.jsonObject["properties"]?.jsonObject?.get("title")?.jsonPrimitive?.content
                ?.trim()?.equals(title.trim(), ignoreCase = true) == true
        }?.jsonObject?.get("properties")?.jsonObject?.get("sheetId")?.jsonPrimitive?.intOrNull
        if (existing != null) return existing

        val payload = buildJsonObject {
            put("requests", buildJsonArray {
                add(buildJsonObject {
                    put("addSheet", buildJsonObject {
                        put("properties", buildJsonObject {
                            put("title", title)
                        })
                    })
                })
            })
        }.toString()
        val r = gFetch(
            "$SHEETS_API$sheetId:batchUpdate",
            method = "POST",
            bodyJson = payload,
            clientIdForRefresh = clientId,
            clientSecretForRefresh = clientSecret
        )
        return r["replies"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("addSheet")?.jsonObject?.get("properties")?.jsonObject
            ?.get("sheetId")?.jsonPrimitive?.intOrNull ?: 0
    }

    private fun buildValuesPayload(rows: List<List<String>>): String {
        val jsonRows: JsonArray = buildJsonArray {
            rows.forEach { row ->
                add(buildJsonArray {
                    row.forEach { cell -> add(JsonPrimitive(cell)) }
                })
            }
        }
        return buildJsonObject {
            put("values", jsonRows)
        }.toString()
    }
}
