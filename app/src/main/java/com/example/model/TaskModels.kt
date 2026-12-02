package com.example.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val date: String = todayIso(),
    val status: String = "Planned",
    val customer: String = "",
    val project: String = "",
    val ic: String = "",
    val description: String = "",
    val deliverables: String = "",
    val priority: String = "Medium",
    val followUp: String = "",
    val sortOrder: Int = 0
)

@Serializable
data class TrashedTask(
    val id: String = UUID.randomUUID().toString(),
    val task: TaskItem,
    val deletedAtIso: String
)

@Serializable
data class ChoiceLists(
    val statuses: List<String> = DEFAULT_STATUSES,
    val customers: List<String> = emptyList(),
    val ics: List<String> = emptyList(),
    val priorities: List<String> = DEFAULT_PRIORITIES
) {
    companion object {
        val DEFAULT_STATUSES = listOf("Planned", "In Progress", "Blocked", "On Hold", "Done")
        val DEFAULT_PRIORITIES = listOf("High", "Medium", "Low")
    }
}

enum class SortColumn(val label: String) {
    Date("Date"),
    Status("Status"),
    Customer("Customer"),
    Project("Project / Module"),
    IC("IC / Device"),
    Description("Task Description"),
    Deliverables("Deliverables / Links"),
    Priority("Priority"),
    FollowUp("Follow-up")
}

data class TaskFilters(
    val search: String = "",
    val status: String = "",
    val customer: String = "",
    val ic: String = "",
    val priority: String = "",
    val fromDate: String = "",
    val toDate: String = "",
    val dueSoonOnly: Boolean = false,
    val sortColumn: SortColumn = SortColumn.Date,
    val sortAscending: Boolean = false
)

@Serializable
data class VersionSnapshot(
    val id: String,
    val title: String,
    val timestampLabel: String,
    val taskCount: Int = 0,
    val isLocal: Boolean = true,
    val tasksJson: String = "[]"
)

data class DriveSyncState(
    val clientId: String = "",
    val sheetId: String = "",
    val sheetTitle: String = "",
    val taskTabTitle: String = "Task Log",
    val taskSheetId: Int? = null,
    val isSignedIn: Boolean = false,
    val isSignedOutExplicitly: Boolean = false,
    val sessionExpired: Boolean = false,
    val isSyncing: Boolean = false,
    val isDirty: Boolean = false,
    val syncLabel: String = "",
    val lastSyncedLabel: String = ""
)

enum class MainSection {
    TRACKER,
    NOVAPAD
}

object TaskDateUtils {
    private val ISO_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun todayIso(): String = LocalDate.now().format(ISO_FMT)

    fun normalizeIso(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) return trimmed
        return runCatching {
            LocalDate.parse(trimmed.take(10), ISO_FMT).format(ISO_FMT)
        }.getOrDefault("")
    }

    fun addDaysIso(iso: String, days: Long): String {
        val norm = normalizeIso(iso)
        val base = if (norm.isNotEmpty()) LocalDate.parse(norm, ISO_FMT) else LocalDate.now()
        return base.plusDays(days).format(ISO_FMT)
    }

    fun isDoneStatus(status: String): Boolean =
        Regex("done|complete|finished", RegexOption.IGNORE_CASE).containsMatchIn(status)

    fun isInProgressStatus(status: String): Boolean =
        Regex("progress|ongoing|doing|active", RegexOption.IGNORE_CASE).containsMatchIn(status)

    fun isOverdue(task: TaskItem): Boolean {
        val fu = normalizeIso(task.followUp)
        return fu.isNotEmpty() && fu < todayIso() && !isDoneStatus(task.status)
    }

    fun isDueSoon(task: TaskItem): Boolean {
        val fu = normalizeIso(task.followUp)
        return fu.isNotEmpty() && fu <= addDaysIso(todayIso(), 7) && !isDoneStatus(task.status)
    }
}

fun todayIso(): String = TaskDateUtils.todayIso()
