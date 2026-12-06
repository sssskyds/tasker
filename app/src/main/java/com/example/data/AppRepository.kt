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
        val today = com.example.model.TaskDateUtils.todayIso()
        val demoTasks = listOf(
            TaskItem(
                id = "demo_1",
                date = com.example.model.TaskDateUtils.addDaysIso(today, -2),
                status = "In Progress",
                customer = "Valeo",
                project = "Rear lamp RCL",
                ic = "E522.59",
                description = "Debug **LIN communication drop** during thermal cycling. Test report shared at https://drive.google.com/file/d/demo123 — follow up with hardware team.",
                deliverables = "Test report: https://drive.google.com/file/d/demo123\nSchematic review notes — mail to fae-support@elmos.com",
                priority = "High",
                followUp = com.example.model.TaskDateUtils.addDaysIso(today, -1),
                sortOrder = 0
            ),
            TaskItem(
                id = "demo_2",
                date = today,
                status = "Planned",
                customer = "Mahindra",
                project = "Ultrasonic park assist",
                ic = "E523.52",
                description = "Prepare __demo board__ and bench script for customer review.",
                deliverables = "Bench checklist + waveform captures",
                priority = "High",
                followUp = today,
                sortOrder = 1
            ),
            TaskItem(
                id = "demo_3",
                date = com.example.model.TaskDateUtils.addDaysIso(today, 1),
                status = "Blocked",
                customer = "Uno Minda",
                project = "CAN transceiver EMC",
                ic = "Pico 2W",
                description = "Waiting on updated **EMC chamber slot** and revised harness from supplier.",
                deliverables = "Pre-compliance notes — mail to emc-lab@example.com",
                priority = "High",
                followUp = com.example.model.TaskDateUtils.addDaysIso(today, 3),
                sortOrder = 2
            ),
            TaskItem(
                id = "demo_4",
                date = com.example.model.TaskDateUtils.addDaysIso(today, -3),
                status = "Done",
                customer = "Lumax",
                project = "DRL dimming",
                ic = "E524.33",
                description = "Shared updated *dimming curve* config and verified PWM stability.",
                deliverables = "Config file v2 + app note www.elmos.com/e52433-appnote",
                priority = "Medium",
                followUp = com.example.model.TaskDateUtils.addDaysIso(today, 10),
                sortOrder = 3
            ),
            TaskItem(
                id = "demo_5",
                date = com.example.model.TaskDateUtils.addDaysIso(today, 4),
                status = "On Hold",
                customer = "Varroc",
                project = "Matrix LED calibration",
                ic = "E522.59",
                description = "Paused pending optical fixture delivery from tooling vendor.",
                deliverables = "",
                priority = "Low",
                followUp = "",
                sortOrder = 4
            )
        )
        val demoLists = ChoiceLists(
            statuses = ChoiceLists.DEFAULT_STATUSES,
            customers = listOf("Valeo", "Lumax", "Mahindra", "Uno Minda", "Varroc"),
            ics = listOf("E522.59", "E524.33", "E523.52", "Pico 2W"),
            priorities = ChoiceLists.DEFAULT_PRIORITIES
        )
        return demoTasks to demoLists
    }
}
