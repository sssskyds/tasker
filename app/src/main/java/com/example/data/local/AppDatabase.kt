package com.example.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import com.example.model.NovaTab
import com.example.model.TaskItem
import com.example.model.TrashedTask
import com.example.model.VersionSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val date: String,
    val status: String,
    val customer: String,
    val project: String,
    val ic: String,
    val description: String,
    val deliverables: String,
    val priority: String,
    val followUp: String,
    val sortOrder: Int,
    val updatedAt: String = ""
) {
    fun toModel(): TaskItem = TaskItem(
        id = id,
        date = date,
        status = status,
        customer = customer,
        project = project,
        ic = ic,
        description = description,
        deliverables = deliverables,
        priority = priority,
        followUp = followUp,
        sortOrder = sortOrder,
        updatedAt = updatedAt
    )

    companion object {
        fun fromModel(item: TaskItem, index: Int = item.sortOrder): TaskEntity = TaskEntity(
            id = item.id,
            date = item.date,
            status = item.status,
            customer = item.customer,
            project = item.project,
            ic = item.ic,
            description = item.description,
            deliverables = item.deliverables,
            priority = item.priority,
            followUp = item.followUp,
            sortOrder = index,
            updatedAt = item.updatedAt
        )
    }
}

@Entity(tableName = "trash")
data class TrashEntity(
    @PrimaryKey val id: String,
    val taskJson: String,
    val deletedAtIso: String
) {
    fun toModel(json: Json): TrashedTask? = runCatching {
        TrashedTask(
            id = id,
            task = json.decodeFromString<TaskItem>(taskJson),
            deletedAtIso = deletedAtIso
        )
    }.getOrNull()
}

@Entity(tableName = "snapshots")
data class SnapshotEntity(
    @PrimaryKey val id: String,
    val title: String,
    val timestampLabel: String,
    val taskCount: Int,
    val tasksJson: String,
    val createdAtMs: Long
) {
    fun toModel(): VersionSnapshot = VersionSnapshot(
        id = id,
        title = title,
        timestampLabel = timestampLabel,
        taskCount = taskCount,
        isLocal = true,
        tasksJson = tasksJson
    )
}

@Entity(tableName = "nova_tabs")
data class NovaTabEntity(
    @PrimaryKey val id: String,
    val name: String,
    val content: String,
    val savedContent: String,
    val langId: String,
    val position: Int,
    val updatedAt: String = "",
    val isMinimized: Boolean = false,
    val isDraft: Boolean = false
) {
    fun toModel(): NovaTab = NovaTab(
        id = id,
        name = name,
        content = content,
        savedContent = savedContent,
        langId = langId,
        position = position,
        updatedAt = updatedAt,
        isMinimized = isMinimized,
        isDraft = isDraft
    )

    companion object {
        fun fromModel(tab: NovaTab, pos: Int = tab.position): NovaTabEntity = NovaTabEntity(
            id = tab.id,
            name = tab.name,
            content = tab.content,
            savedContent = tab.savedContent,
            langId = tab.langId,
            position = pos,
            updatedAt = tab.updatedAt,
            isMinimized = tab.isMinimized,
            isDraft = tab.isDraft
        )
    }
}

@Dao
interface AppDao {
    @Query("SELECT * FROM tasks ORDER BY sortOrder ASC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY sortOrder ASC")
    suspend fun getAllTasksOnce(): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Transaction
    suspend fun replaceAllTasks(tasks: List<TaskEntity>) {
        clearTasks()
        if (tasks.isNotEmpty()) insertTasks(tasks)
    }

    @Query("SELECT * FROM trash ORDER BY deletedAtIso DESC")
    fun observeTrash(): Flow<List<TrashEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrash(item: TrashEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTrash(items: List<TrashEntity>)

    @Query("DELETE FROM trash WHERE id = :id")
    suspend fun deleteTrashById(id: String)

    @Query("DELETE FROM trash")
    suspend fun clearTrash()

    @Query("SELECT * FROM snapshots ORDER BY createdAtMs DESC")
    fun observeSnapshots(): Flow<List<SnapshotEntity>>

    @Query("SELECT * FROM snapshots ORDER BY createdAtMs DESC")
    suspend fun getSnapshotsOnce(): List<SnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: SnapshotEntity)

    @Query("DELETE FROM snapshots WHERE id = :id")
    suspend fun deleteSnapshotById(id: String)

    @Query("SELECT * FROM nova_tabs ORDER BY position ASC")
    fun observeNovaTabs(): Flow<List<NovaTabEntity>>

    @Query("SELECT * FROM nova_tabs ORDER BY position ASC")
    suspend fun getNovaTabsOnce(): List<NovaTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNovaTabs(tabs: List<NovaTabEntity>)

    @Query("DELETE FROM nova_tabs")
    suspend fun clearNovaTabs()

    @Transaction
    suspend fun replaceAllNovaTabs(tabs: List<NovaTabEntity>) {
        clearNovaTabs()
        if (tabs.isNotEmpty()) insertNovaTabs(tabs)
    }
}

@Database(
    entities = [TaskEntity::class, TrashEntity::class, SnapshotEntity::class, NovaTabEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE nova_tabs ADD COLUMN updatedAt TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE tasks ADD COLUMN updatedAt TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE nova_tabs ADD COLUMN isMinimized INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE nova_tabs ADD COLUMN isDraft INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "task_tracker_novapad.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
