package com.example.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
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
    val openOnly: Boolean = false,
    val overdueOnly: Boolean = false,
    val sortColumn: SortColumn = SortColumn.Date,
    val sortAscending: Boolean = false
) {
    val isActive: Boolean
        get() = search.isNotBlank() ||
            status.isNotEmpty() ||
            customer.isNotEmpty() ||
            ic.isNotEmpty() ||
            priority.isNotEmpty() ||
            fromDate.isNotEmpty() ||
            toDate.isNotEmpty() ||
            dueSoonOnly ||
            openOnly ||
            overdueOnly
}

@Serializable
enum class OAuthFlowMode(val label: String) {
    ANDROID_CUSTOM_URI("Android OAuth Client"),
    LOOPBACK_LOCALHOST("Desktop OAuth Client (Loopback)")
}

enum class TrackerViewMode(val label: String) {
    CALENDAR("Calendar"),
    LIST("Tasks"),
    BOARD("Board"),
    TIMELINE("Timeline")
}

enum class CalendarMode(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month")
}

enum class CalendarDateFilter(val label: String) {
    ALL("All"),
    PLANS("Plans"),
    FOLLOWUPS("Follow-ups")
}

enum class CalendarItemKind(val label: String) {
    PLAN("Planned Task"),
    FOLLOWUP("Follow-up Due"),
    BOTH("Plan & Follow-up")
}

data class CalendarEntry(
    val key: String,
    val task: TaskItem,
    val dateIso: String,
    val kind: CalendarItemKind,
    val overdue: Boolean,
    val done: Boolean
)

data class CalendarGridCell(
    val iso: String,
    val dayNumber: Int,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
    val isWeekend: Boolean
)

data class ConflictSummary(
    val addedRemote: List<List<String>> = emptyList(),
    val removedRemote: List<List<String>> = emptyList(),
    val modifiedLocal: List<List<String>> = emptyList()
)

enum class TimelineBucket(val title: String, val subtitle: String) {
    OVERDUE("Overdue Follow-ups", "Past follow-up date and not yet completed"),
    TODAY("Due Today", "Scheduled for follow-up today"),
    NEXT_7_DAYS("Next 7 Days", "Upcoming follow-ups this week"),
    LATER("Later", "Scheduled beyond 7 days"),
    UNSCHEDULED("No Follow-up Date", "Tasks without a follow-up deadline")
}

@Serializable
data class FilterPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val search: String = "",
    val status: String = "",
    val customer: String = "",
    val ic: String = "",
    val priority: String = "",
    val fromDate: String = "",
    val toDate: String = "",
    val dueSoonOnly: Boolean = false,
    val openOnly: Boolean = false,
    val overdueOnly: Boolean = false,
    val builtIn: Boolean = false
) {
    companion object {
        const val ID_ALL = "preset_all"
        const val ID_OPEN = "preset_open"
        const val ID_HIGH = "preset_high"
        const val ID_DUE_SOON = "preset_due_soon"
        const val ID_OVERDUE = "preset_overdue"

        val BUILT_IN_PRESETS: List<FilterPreset> = listOf(
            FilterPreset(id = ID_ALL, name = "All Tasks", builtIn = true),
            FilterPreset(id = ID_OPEN, name = "Open Tasks", openOnly = true, builtIn = true),
            FilterPreset(id = ID_HIGH, name = "High Priority", priority = "High", openOnly = true, builtIn = true),
            FilterPreset(id = ID_DUE_SOON, name = "Due in 7 Days", dueSoonOnly = true, builtIn = true),
            FilterPreset(id = ID_OVERDUE, name = "Overdue", overdueOnly = true, builtIn = true)
        )
    }
}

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
    val clientSecret: String = "",
    val oauthFlowMode: OAuthFlowMode = OAuthFlowMode.ANDROID_CUSTOM_URI,
    val userEmail: String = "",
    val sheetId: String = "",
    val sheetTitle: String = "",
    val taskTabTitle: String = "Task Log",
    val taskSheetId: Int? = null,
    val isSignedIn: Boolean = false,
    val isSigningIn: Boolean = false,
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
    const val UTF8_BOM: String = "\uFEFF"

    private val PRIORITY_RANK = mapOf("High" to 0, "Medium" to 1, "Low" to 2)
    val WEEKDAY_SHORT_MON_FIRST: List<String> = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun todayIso(): String = LocalDate.now().format(ISO_FMT)

    fun normalizeIso(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed)) return trimmed
        return runCatching {
            LocalDate.parse(trimmed.take(10), ISO_FMT).format(ISO_FMT)
        }.getOrDefault("")
    }

    fun parseIsoOrToday(iso: String): LocalDate {
        val norm = normalizeIso(iso)
        return if (norm.isNotEmpty()) runCatching { LocalDate.parse(norm, ISO_FMT) }.getOrElse { LocalDate.now() }
        else LocalDate.now()
    }

    fun addDaysIso(iso: String, days: Long): String {
        val base = parseIsoOrToday(iso)
        return base.plusDays(days).format(ISO_FMT)
    }

    fun isDoneStatus(status: String): Boolean =
        Regex("done|complete|finished", RegexOption.IGNORE_CASE).containsMatchIn(status)

    fun isInProgressStatus(status: String): Boolean =
        Regex("progress|ongoing|doing|active", RegexOption.IGNORE_CASE).containsMatchIn(status)

    fun isBlockedStatus(status: String): Boolean =
        Regex("blocked|stuck|waiting", RegexOption.IGNORE_CASE).containsMatchIn(status)

    fun isOverdue(task: TaskItem, today: String = todayIso()): Boolean {
        val fu = normalizeIso(task.followUp)
        return fu.isNotEmpty() && fu < today && !isDoneStatus(task.status)
    }

    fun isDueSoon(task: TaskItem, today: String = todayIso()): Boolean {
        val fu = normalizeIso(task.followUp)
        return fu.isNotEmpty() && fu <= addDaysIso(today, 7) && !isDoneStatus(task.status)
    }

    fun timelineBucketFor(task: TaskItem, today: String = todayIso()): TimelineBucket? {
        if (isDoneStatus(task.status)) return null
        val fu = normalizeIso(task.followUp)
        if (fu.isEmpty()) return TimelineBucket.UNSCHEDULED
        val weekEnd = addDaysIso(today, 7)
        return when {
            fu < today -> TimelineBucket.OVERDUE
            fu == today -> TimelineBucket.TODAY
            fu <= weekEnd -> TimelineBucket.NEXT_7_DAYS
            else -> TimelineBucket.LATER
        }
    }

    // ---- Calendar Planner helpers (matching web v2.1.0 Lr / Ir / Rr / zr / Ur / Hr) ----

    fun weekDates(anchorIso: String, todayIso: String = todayIso()): List<CalendarGridCell> {
        val anchor = parseIsoOrToday(anchorIso)
        val mondayOffset = (anchor.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong()
        val monday = anchor.minusDays(mondayOffset)
        return (0L until 7L).map { offset ->
            val d = monday.plusDays(offset)
            val iso = d.format(ISO_FMT)
            CalendarGridCell(
                iso = iso,
                dayNumber = d.dayOfMonth,
                inCurrentMonth = d.month == anchor.month && d.year == anchor.year,
                isToday = iso == todayIso,
                isWeekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            )
        }
    }

    fun monthGridCells(anchorIso: String, todayIso: String = todayIso()): List<CalendarGridCell> {
        val anchor = parseIsoOrToday(anchorIso)
        val ym = YearMonth.of(anchor.year, anchor.month)
        val firstOfMonth = ym.atDay(1)
        val leadDays = firstOfMonth.dayOfWeek.value - DayOfWeek.MONDAY.value // 0..6
        val totalCells = if (leadDays + ym.lengthOfMonth() > 35) 42 else 35
        val gridStart = firstOfMonth.minusDays(leadDays.toLong())
        return (0 until totalCells).map { idx ->
            val d = gridStart.plusDays(idx.toLong())
            val iso = d.format(ISO_FMT)
            CalendarGridCell(
                iso = iso,
                dayNumber = d.dayOfMonth,
                inCurrentMonth = d.month == anchor.month && d.year == anchor.year,
                isToday = iso == todayIso,
                isWeekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
            )
        }
    }

    fun shiftCalendarAnchor(anchorIso: String, mode: CalendarMode, delta: Int): String {
        val d = parseIsoOrToday(anchorIso)
        val shifted = when (mode) {
            CalendarMode.DAY -> d.plusDays(delta.toLong())
            CalendarMode.WEEK -> d.plusWeeks(delta.toLong())
            CalendarMode.MONTH -> d.plusMonths(delta.toLong())
        }
        return shifted.format(ISO_FMT)
    }

    fun formatCalendarHeading(anchorIso: String, mode: CalendarMode): String {
        val d = parseIsoOrToday(anchorIso)
        val locale = Locale.ENGLISH
        return when (mode) {
            CalendarMode.MONTH -> {
                val month = d.month.getDisplayName(TextStyle.FULL, locale)
                "$month ${d.year}"
            }
            CalendarMode.DAY -> {
                val dow = d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                val mon = d.month.getDisplayName(TextStyle.SHORT, locale)
                "$dow, $mon ${d.dayOfMonth}, ${d.year}"
            }
            CalendarMode.WEEK -> {
                val week = weekDates(anchorIso)
                val first = parseIsoOrToday(week.first().iso)
                val last = parseIsoOrToday(week.last().iso)
                val m1 = first.month.getDisplayName(TextStyle.SHORT, locale)
                val m2 = last.month.getDisplayName(TextStyle.SHORT, locale)
                when {
                    first.month == last.month && first.year == last.year ->
                        "$m1 ${first.dayOfMonth} – ${last.dayOfMonth}, ${first.year}"
                    first.year == last.year ->
                        "$m1 ${first.dayOfMonth} – $m2 ${last.dayOfMonth}, ${first.year}"
                    else ->
                        "$m1 ${first.dayOfMonth}, ${first.year} – $m2 ${last.dayOfMonth}, ${last.year}"
                }
            }
        }
    }

    fun formatShortMonthDay(iso: String): String {
        val d = parseIsoOrToday(iso)
        val mon = d.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
        return "$mon ${d.dayOfMonth}"
    }

    fun formatShortDayOfWeek(iso: String): String {
        val d = parseIsoOrToday(iso)
        return d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
    }

    fun calendarEntriesByDate(
        tasks: List<TaskItem>,
        filter: CalendarDateFilter = CalendarDateFilter.ALL,
        todayIso: String = todayIso()
    ): Map<String, List<CalendarEntry>> {
        val map = LinkedHashMap<String, MutableList<CalendarEntry>>()
        fun add(iso: String, entry: CalendarEntry) {
            map.getOrPut(iso) { mutableListOf() }.add(entry)
        }
        for (task in tasks) {
            val planDate = normalizeIso(task.date)
            val followDate = normalizeIso(task.followUp)
            val done = isDoneStatus(task.status)
            val overdue = isOverdue(task, todayIso)
            when (filter) {
                CalendarDateFilter.PLANS -> {
                    if (planDate.isNotEmpty()) {
                        val sameDay = followDate == planDate
                        add(
                            planDate,
                            CalendarEntry(
                                key = "${task.id}:plan",
                                task = task,
                                dateIso = planDate,
                                kind = if (sameDay) CalendarItemKind.BOTH else CalendarItemKind.PLAN,
                                overdue = sameDay && overdue,
                                done = done
                            )
                        )
                    }
                }
                CalendarDateFilter.FOLLOWUPS -> {
                    if (followDate.isNotEmpty()) {
                        add(
                            followDate,
                            CalendarEntry(
                                key = "${task.id}:followup",
                                task = task,
                                dateIso = followDate,
                                kind = CalendarItemKind.FOLLOWUP,
                                overdue = overdue,
                                done = done
                            )
                        )
                    }
                }
                CalendarDateFilter.ALL -> {
                    if (planDate.isNotEmpty() && followDate.isNotEmpty() && planDate == followDate) {
                        add(
                            planDate,
                            CalendarEntry(
                                key = "${task.id}:both",
                                task = task,
                                dateIso = planDate,
                                kind = CalendarItemKind.BOTH,
                                overdue = overdue,
                                done = done
                            )
                        )
                    } else {
                        if (planDate.isNotEmpty()) {
                            add(
                                planDate,
                                CalendarEntry(
                                    key = "${task.id}:plan",
                                    task = task,
                                    dateIso = planDate,
                                    kind = CalendarItemKind.PLAN,
                                    overdue = false,
                                    done = done
                                )
                            )
                        }
                        if (followDate.isNotEmpty()) {
                            add(
                                followDate,
                                CalendarEntry(
                                    key = "${task.id}:followup",
                                    task = task,
                                    dateIso = followDate,
                                    kind = CalendarItemKind.FOLLOWUP,
                                    overdue = overdue,
                                    done = done
                                )
                            )
                        }
                    }
                }
            }
        }
        val comparator = Comparator<CalendarEntry> { a, b ->
            if (a.done != b.done) return@Comparator if (a.done) 1 else -1
            if (a.overdue != b.overdue) return@Comparator if (a.overdue) -1 else 1
            val pa = PRIORITY_RANK[a.task.priority] ?: 1
            val pb = PRIORITY_RANK[b.task.priority] ?: 1
            if (pa != pb) return@Comparator pa - pb
            val ta = a.task.project.ifBlank { a.task.description }
            val tb = b.task.project.ifBlank { b.task.description }
            ta.compareTo(tb, ignoreCase = true)
        }
        map.values.forEach { it.sortWith(comparator) }
        return map
    }

    // ---- CSV formula-injection neutralization (matching web v2.1.0) ----

    fun escapeCsvCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        return if (neutralized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${neutralized.replace("\"", "\"\"")}\""
        } else {
            neutralized
        }
    }

    // ---- 3-way conflict diff & merge (matching web v2.1.0 Sn / Cn) ----

    fun taskToSheetRow(t: TaskItem): List<String> = listOf(
        t.date, t.status, t.customer, t.project, t.ic,
        t.description, t.deliverables, t.priority, t.followUp
    )

    fun sheetRowToTask(row: List<String>, sortOrder: Int = 0): TaskItem = TaskItem(
        id = UUID.randomUUID().toString(),
        date = row.getOrElse(0) { "" },
        status = row.getOrElse(1) { "" },
        customer = row.getOrElse(2) { "" },
        project = row.getOrElse(3) { "" },
        ic = row.getOrElse(4) { "" },
        description = row.getOrElse(5) { "" },
        deliverables = row.getOrElse(6) { "" },
        priority = row.getOrElse(7) { "" },
        followUp = row.getOrElse(8) { "" },
        sortOrder = sortOrder
    )

    private fun rowSignature(row: List<String>): String =
        (0 until 9).joinToString("\u001F") { row.getOrElse(it) { "" }.trim() }

    fun computeConflictSummary(
        baseRows: List<List<String>>,
        remoteRows: List<List<String>>,
        localRows: List<List<String>>
    ): ConflictSummary {
        val baseSigs = baseRows.map { rowSignature(it) }.toSet()
        val remoteSigs = remoteRows.map { rowSignature(it) }.toSet()
        val addedRemote = remoteRows.filter { rowSignature(it) !in baseSigs }
        val removedRemote = baseRows.filter { rowSignature(it) !in remoteSigs }
        val modifiedLocal = localRows.filter { rowSignature(it) !in baseSigs }
        return ConflictSummary(
            addedRemote = addedRemote,
            removedRemote = removedRemote,
            modifiedLocal = modifiedLocal
        )
    }

    fun mergeRowsThreeWay(
        baseRows: List<List<String>>,
        remoteRows: List<List<String>>,
        localRows: List<List<String>>
    ): List<List<String>> {
        val baseSigs = baseRows.map { rowSignature(it) }.toSet()
        val localSigs = localRows.map { rowSignature(it) }.toSet()
        val result = localRows.toMutableList()
        val seen = localSigs.toMutableSet()
        for (remoteRow in remoteRows) {
            val sig = rowSignature(remoteRow)
            // Keep remote additions/updates that weren't already present in base or local
            if (sig !in baseSigs && sig !in seen) {
                result.add(remoteRow)
                seen.add(sig)
            }
        }
        return result
    }

    fun taskDedupKey(t: TaskItem): String = listOf(
        normalizeIso(t.date),
        t.customer.trim().lowercase(),
        t.project.trim().lowercase(),
        t.ic.trim().lowercase(),
        t.description.trim().lowercase()
    ).joinToString("|")

    fun mergeTasks(remote: List<TaskItem>, local: List<TaskItem>): List<TaskItem> {
        val merged = LinkedHashMap<String, TaskItem>()
        remote.forEach { t -> merged[taskDedupKey(t)] = t }
        local.forEach { t -> merged[taskDedupKey(t)] = t }
        return merged.values.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
    }
}

fun todayIso(): String = TaskDateUtils.todayIso()
