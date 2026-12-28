package com.example.data

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.NovaTabEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.SnapshotEntity
import com.example.data.local.StoredAppPreferences
import com.example.data.local.TaskEntity
import com.example.data.local.TrashEntity
import com.example.data.remote.GoogleDriveSheetsApi
import com.example.data.remote.GoogleOAuthManager
import com.example.model.ChoiceLists
import com.example.model.NovaDefaults
import com.example.model.NovaLanguage
import com.example.model.NovaSettings
import com.example.model.NovaTab
import com.example.model.TaskItem
import com.example.model.TrashedTask
import com.example.model.VersionSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID

class AppContainer(context: Context) {
    val json = Json { ignoreUnknownKeys = true }
    val httpClient = OkHttpClient()
    val database = AppDatabase.getInstance(context)
    val preferences = PreferencesRepository(context, json)
    val oauthManager = GoogleOAuthManager(context, httpClient, json)
    val driveApi = GoogleDriveSheetsApi(oauthManager, httpClient, json)
    val repository = AppRepository(database, preferences, oauthManager, driveApi, json)
}

class AppRepository(
    private val db: AppDatabase,
    val prefs: PreferencesRepository,
    val oauth: GoogleOAuthManager,
    val drive: GoogleDriveSheetsApi,
    private val json: Json
) {
    private val dao = db.appDao()

    val tasksFlow: Flow<List<TaskItem>> = dao.observeTasks().map { list -> list.map { it.toModel() } }
    val trashFlow: Flow<List<TrashedTask>> = dao.observeTrash().map { list -> list.mapNotNull { it.toModel(json) } }
    val snapshotsFlow: Flow<List<VersionSnapshot>> = dao.observeSnapshots().map { list -> list.map { it.toModel() } }
    val novaTabsFlow: Flow<List<NovaTab>> = dao.observeNovaTabs().map { list -> list.map { it.toModel() } }
    val preferencesFlow: Flow<StoredAppPreferences> = prefs.preferencesFlow

    /** The tasks as stored right now (the UI state can lag behind or be empty while starting). */
    suspend fun currentTasks(): List<TaskItem> = tasksFlow.first()

    suspend fun saveTasksLocally(tasks: List<TaskItem>) {
        dao.replaceAllTasks(tasks.mapIndexed { idx, t -> TaskEntity.fromModel(t, idx) })
    }

    suspend fun moveToTrash(items: List<TaskItem>, deletedAtIso: String) {
        val entities = items.map { task ->
            TrashEntity(
                id = UUID.randomUUID().toString(),
                taskJson = json.encodeToString(task),
                deletedAtIso = deletedAtIso
            )
        }
        dao.insertAllTrash(entities)
    }

    suspend fun removeTrashItem(id: String) = dao.deleteTrashById(id)

    suspend fun emptyTrash() = dao.clearTrash()

    suspend fun createLocalSnapshot(tasks: List<TaskItem>, labelPrefix: String = "Local "): VersionSnapshot {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"))
        val entity = SnapshotEntity(
            id = UUID.randomUUID().toString(),
            title = "$labelPrefix$stamp",
            timestampLabel = stamp,
            taskCount = tasks.size,
            tasksJson = json.encodeToString(tasks),
            createdAtMs = System.currentTimeMillis()
        )
        dao.insertSnapshot(entity)
        val all = dao.getSnapshotsOnce()
        if (all.size > 5) {
            all.drop(5).forEach { dao.deleteSnapshotById(it.id) }
        }
        return entity.toModel()
    }

    suspend fun deleteLocalSnapshot(id: String) = dao.deleteSnapshotById(id)

    fun decodeSnapshotTasks(tasksJson: String): List<TaskItem> =
        runCatching { json.decodeFromString<List<TaskItem>>(tasksJson) }.getOrDefault(emptyList())

    suspend fun saveNovaTabsLocally(tabs: List<NovaTab>) {
        dao.replaceAllNovaTabs(tabs.mapIndexed { idx, t -> NovaTabEntity.fromModel(t, idx) })
    }

    suspend fun ensureDefaultNovaTabIfEmpty(): List<NovaTab> {
        val existing = dao.getNovaTabsOnce().map { it.toModel() }
        if (existing.isNotEmpty()) return existing
        val welcome = NovaTab(
            id = UUID.randomUUID().toString(),
            name = "Welcome",
            content = NovaDefaults.WELCOME_CONTENT,
            savedContent = NovaDefaults.WELCOME_CONTENT,
            langId = NovaLanguage.MARKDOWN.id,
            position = 0
        )
        saveNovaTabsLocally(listOf(welcome))
        return listOf(welcome)
    }

    suspend fun resetNovaWorkspace(): List<NovaTab> {
        prefs.resetNovaSettings()
        val welcome = NovaTab(
            id = UUID.randomUUID().toString(),
            name = "Welcome",
            content = NovaDefaults.WELCOME_CONTENT,
            savedContent = NovaDefaults.WELCOME_CONTENT,
            langId = NovaLanguage.MARKDOWN.id,
            position = 0
        )
        saveNovaTabsLocally(listOf(welcome))
        return listOf(welcome)
    }

    fun demoSampleTasks(): Pair<List<TaskItem>, ChoiceLists> {
        val demoTasks = listOf(
            TaskItem(
                id = "demo_1",
                date = "2026-07-23",
                status = "In Progress",
                customer = "Client Alpha",
                project = "Lighting Controller Rev A",
                ic = "Module-X1",
                description = "Debug **LIN communication drop** during thermal cycling — follow up with hardware team.",
                deliverables = "Test report v1\nSchematic review notes",
                priority = "High",
                followUp = "2026-07-27",
                sortOrder = 0
            ),
            TaskItem(
                id = "demo_2",
                date = "2026-07-22",
                status = "Done",
                customer = "Client Beta",
                project = "Dimming Curve Validation",
                ic = "Module-X2",
                description = "Shared updated *dimming curve* config.",
                deliverables = "Config file v2 + application note",
                priority = "Medium",
                followUp = "",
                sortOrder = 1
            ),
            TaskItem(
                id = "demo_3",
                date = "2026-07-21",
                status = "Planned",
                customer = "Client Gamma",
                project = "Sensor Evaluation Kit",
                ic = "Module-X3",
                description = "Prepare __demo board__ for customer visit.",
                deliverables = "",
                priority = "High",
                followUp = "2026-07-29",
                sortOrder = 2
            )
        )
        val demoLists = ChoiceLists(
            statuses = ChoiceLists.DEFAULT_STATUSES,
            customers = listOf("Client Alpha", "Client Beta", "Client Gamma", "Client Delta"),
            ics = listOf("Module-X1", "Module-X2", "Module-X3", "Eval Board"),
            priorities = ChoiceLists.DEFAULT_PRIORITIES
        )
        return demoTasks to demoLists
    }
}
