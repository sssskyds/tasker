package com.example.model

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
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
    val sortOrder: Int = 0,
    val updatedAt: String = ""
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
)

@Serializable
enum class OAuthFlowMode(val label: String) {
    NATIVE_PLAY_SERVICES("Android (Native)"),
    LOOPBACK_LOCALHOST("Desktop Client"),
    ANDROID_CUSTOM_URI("Custom URI (Browser)")
}

enum class TrackerViewMode(val label: String) {
    LIST("List"),
    CALENDAR("Calendar"),
    BOARD("Board"),
    TIMELINE("Timeline")
}

enum class CalendarRangeMode(val label: String) {
    MONTH("Month"),
    WEEK("Week"),
    DAY("Day")
}

enum class CalendarDateFilter(val label: String) {
    ALL("All"),
    PLANS("Plans"),
    FOLLOWUPS("Follow-ups")
}

enum class CalendarEntryKind {
    PLAN,
    FOLLOWUP,
    BOTH
}

data class CalendarEntry(
    val key: String,
    val task: TaskItem,
    val dateIso: String,
    val kind: CalendarEntryKind,
    val overdue: Boolean,
    val done: Boolean
)

data class CalendarDayCell(
    val iso: String,
    val dayNumber: Int,
    val inCurrentMonth: Boolean,
    val isToday: Boolean,
    val isWeekend: Boolean
)

data class IsoCalendarWeek(
    val year: Int,
    val week: Int,
    val dayOfWeek: Int,
    val code: String,
    val weekCode: String
)

data class CalendarNavLabel(
    val label: String,
    val isCurrent: Boolean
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
    val clientSecret: String = "",
    val oauthFlowMode: OAuthFlowMode = OAuthFlowMode.NATIVE_PLAY_SERVICES,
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

    fun todayIso(): String = LocalDate.now().format(ISO_FMT)

    private fun validYmd(year: Int, month: Int, day: Int): String {
        if (year !in 1900..2100 || month !in 1..12 || day !in 1..31) return ""
        return runCatching { LocalDate.of(year, month, day).format(ISO_FMT) }.getOrDefault("")
    }

    fun normalizeIso(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val isoMatch = Regex("^(\\d{4})-(\\d{2})-(\\d{2})(?:[T\\s].*)?$").matchEntire(trimmed)
        if (isoMatch != null) {
            return validYmd(
                isoMatch.groupValues[1].toInt(),
                isoMatch.groupValues[2].toInt(),
                isoMatch.groupValues[3].toInt()
            )
        }
        val ymdSlash = Regex("^(\\d{4})[/.](\\d{1,2})[/.](\\d{1,2})$").matchEntire(trimmed)
        if (ymdSlash != null) {
            return validYmd(
                ymdSlash.groupValues[1].toInt(),
                ymdSlash.groupValues[2].toInt(),
                ymdSlash.groupValues[3].toInt()
            )
        }
        val dmy = Regex("^(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4})$").matchEntire(trimmed)
        if (dmy != null) {
            val first = dmy.groupValues[1].toInt()
            val second = dmy.groupValues[2].toInt()
            val year = dmy.groupValues[3].toInt()
            val (day, month) = when {
                first > 12 && second <= 12 -> first to second
                second > 12 && first <= 12 -> second to first
                first <= 12 && second <= 12 -> first to second
                else -> return ""
            }
            return validYmd(year, month, day)
        }
        return runCatching {
            LocalDate.parse(trimmed.take(10), ISO_FMT).format(ISO_FMT)
        }.getOrDefault("")
    }

    fun parseLocalDateOrToday(iso: String, fallbackIso: String = todayIso()): LocalDate {
        val norm = normalizeIso(iso).ifEmpty { normalizeIso(fallbackIso) }
        return if (norm.isNotEmpty()) {
            runCatching { LocalDate.parse(norm, ISO_FMT) }.getOrElse { LocalDate.now() }
        } else {
            LocalDate.now()
        }
    }

    fun addDaysIso(iso: String, days: Long): String {
        val base = parseLocalDateOrToday(iso)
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

    fun taskDedupKey(t: TaskItem): String = listOf(
        normalizeIso(t.date),
        t.customer.trim().lowercase(),
        t.project.trim().lowercase(),
        t.ic.trim().lowercase(),
        t.description.trim().lowercase()
    ).joinToString("|")

    fun mergeTasks(remote: List<TaskItem>, local: List<TaskItem>): List<TaskItem> {
        val merged = LinkedHashMap<String, TaskItem>()
        val keyById = HashMap<String, String>()
        remote.forEach { t ->
            val key = if (t.id.isNotBlank()) "id:${t.id}" else "k:${taskDedupKey(t)}"
            merged[key] = t
            if (t.id.isNotBlank()) keyById[t.id] = key
        }
        local.forEach { t ->
            val existingKey = keyById[t.id]
                ?: merged.entries.firstOrNull { taskDedupKey(it.value) == taskDedupKey(t) }?.key
            val key = existingKey ?: if (t.id.isNotBlank()) "id:${t.id}" else "k:${taskDedupKey(t)}"
            val prev = merged[key]
            merged[key] = if (prev != null && prev.updatedAt.isNotBlank() && t.updatedAt.isNotBlank() && prev.updatedAt > t.updatedAt) {
                prev
            } else {
                t
            }
            if (t.id.isNotBlank()) keyById[t.id] = key
        }
        return merged.values.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
    }
}

object CalendarPlannerUtils {
    val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val ISO_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
    private val SHORT_MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy")
    private val SHORT_MONTH_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
    private val SHORT_WEEKDAY_MONTH_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
    private val FULL_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy")

    private fun priorityRank(priority: String): Int = when {
        priority.equals("High", ignoreCase = true) -> 0
        priority.equals("Low", ignoreCase = true) -> 2
        else -> 1
    }

    fun startOfWeekMonday(anchorIso: String): LocalDate {
        val d = TaskDateUtils.parseLocalDateOrToday(anchorIso)
        // DayOfWeek.MONDAY.value == 1 ... SUNDAY.value == 7
        val offset = (d.dayOfWeek.value - 1).toLong()
        return d.minusDays(offset)
    }

    fun buildWeekCells(anchorIso: String, todayIso: String = TaskDateUtils.todayIso()): List<CalendarDayCell> {
        val anchor = TaskDateUtils.parseLocalDateOrToday(anchorIso, todayIso)
        val monday = startOfWeekMonday(anchorIso)
        return (0L until 7L).map { offset ->
            val cur = monday.plusDays(offset)
            val iso = cur.format(ISO_FMT)
            val dow = cur.dayOfWeek.value
            CalendarDayCell(
                iso = iso,
                dayNumber = cur.dayOfMonth,
                inCurrentMonth = cur.monthValue == anchor.monthValue && cur.year == anchor.year,
                isToday = iso == todayIso,
                isWeekend = dow == 6 || dow == 7
            )
        }
    }

    fun buildMonthCells(anchorIso: String, todayIso: String = TaskDateUtils.todayIso()): List<CalendarDayCell> {
        val anchor = TaskDateUtils.parseLocalDateOrToday(anchorIso, todayIso)
        val firstOfMonth = LocalDate.of(anchor.year, anchor.monthValue, 1)
        val leadingEmpty = firstOfMonth.dayOfWeek.value - 1 // Monday=0 ... Sunday=6
        val daysInMonth = firstOfMonth.lengthOfMonth()
        val totalCells = if (leadingEmpty + daysInMonth > 35) 42 else 35
        val gridStart = firstOfMonth.minusDays(leadingEmpty.toLong())

        return (0 until totalCells).map { idx ->
            val cur = gridStart.plusDays(idx.toLong())
            val iso = cur.format(ISO_FMT)
            val dow = cur.dayOfWeek.value
            CalendarDayCell(
                iso = iso,
                dayNumber = cur.dayOfMonth,
                inCurrentMonth = cur.monthValue == anchor.monthValue && cur.year == anchor.year,
                isToday = iso == todayIso,
                isWeekend = dow == 6 || dow == 7
            )
        }
    }

    fun shiftAnchorDate(anchorIso: String, mode: CalendarRangeMode, delta: Int): String {
        val base = TaskDateUtils.parseLocalDateOrToday(anchorIso)
        val shifted = when (mode) {
            CalendarRangeMode.DAY -> base.plusDays(delta.toLong())
            CalendarRangeMode.WEEK -> base.plusWeeks(delta.toLong())
            CalendarRangeMode.MONTH -> base.plusMonths(delta.toLong())
        }
        return shifted.format(ISO_FMT)
    }

    fun formatHeading(anchorIso: String, mode: CalendarRangeMode): String {
        val d = TaskDateUtils.parseLocalDateOrToday(anchorIso)
        return when (mode) {
            CalendarRangeMode.MONTH -> d.format(MONTH_YEAR_FMT)
            CalendarRangeMode.DAY -> d.format(FULL_DAY_FMT)
            CalendarRangeMode.WEEK -> {
                val mon = startOfWeekMonday(anchorIso)
                val sun = mon.plusDays(6)
                when {
                    mon.monthValue == sun.monthValue && mon.year == sun.year ->
                        "${mon.format(SHORT_MONTH_DAY_FMT)} – ${sun.dayOfMonth}, ${sun.year}"
                    mon.year == sun.year ->
                        "${mon.format(SHORT_MONTH_DAY_FMT)} – ${sun.format(SHORT_MONTH_DAY_FMT)}, ${sun.year}"
                    else ->
                        "${mon.format(SHORT_MONTH_DAY_FMT)}, ${mon.year} – ${sun.format(SHORT_MONTH_DAY_FMT)}, ${sun.year}"
                }
            }
        }
    }

    fun formatShortDate(iso: String): String =
        TaskDateUtils.parseLocalDateOrToday(iso).format(SHORT_MONTH_DAY_FMT)

    /**
     * Computes ISO-8601 calendar week and day of week (1 = Monday .. 7 = Sunday).
     * Example: Monday of ISO week 50 -> code = "CL 50.1", weekCode = "CL 50".
     */
    fun isoCalendarWeek(iso: String): IsoCalendarWeek {
        val d = TaskDateUtils.parseLocalDateOrToday(iso)
        val isoFields = WeekFields.ISO
        val week = d.get(isoFields.weekOfWeekBasedYear())
        val year = d.get(isoFields.weekBasedYear())
        val dayOfWeek = d.dayOfWeek.value // 1 = Monday .. 7 = Sunday
        val ww = week.toString().padStart(2, '0')
        return IsoCalendarWeek(
            year = year,
            week = week,
            dayOfWeek = dayOfWeek,
            code = "CL $ww.$dayOfWeek",
            weekCode = "CL $ww"
        )
    }

    /**
     * ISO calendar week range spanning the first through last day of the month (e.g. "CL 49–53").
     */
    fun monthCalendarWeekRange(iso: String): String {
        val d = TaskDateUtils.parseLocalDateOrToday(iso)
        val firstOfMonth = LocalDate.of(d.year, d.monthValue, 1).format(ISO_FMT)
        val lastOfMonth = LocalDate.of(d.year, d.monthValue, d.lengthOfMonth()).format(ISO_FMT)
        val firstWeek = isoCalendarWeek(firstOfMonth).week.toString().padStart(2, '0')
        val lastWeek = isoCalendarWeek(lastOfMonth).week.toString().padStart(2, '0')
        return if (firstWeek == lastWeek) "CL $firstWeek" else "CL $firstWeek–$lastWeek"
    }

    fun calendarWeekCode(iso: String, mode: CalendarRangeMode): String = when (mode) {
        CalendarRangeMode.DAY -> isoCalendarWeek(iso).code
        CalendarRangeMode.WEEK -> isoCalendarWeek(iso).weekCode
        CalendarRangeMode.MONTH -> monthCalendarWeekRange(iso)
    }

    /**
     * Context-aware center switcher label matching the web calendar toolbar:
     * - Day: Today / Tomorrow / Yesterday / "Mon, Dec 14"
     * - Week: This Week / Next Week / Last Week / "CL 50"
     * - Month: This Month / Next Month / Last Month / "Dec 2026"
     */
    fun navSwitcherLabel(
        anchorIso: String,
        mode: CalendarRangeMode,
        todayIso: String = TaskDateUtils.todayIso()
    ): CalendarNavLabel {
        val normAnchor = TaskDateUtils.normalizeIso(anchorIso).ifEmpty { TaskDateUtils.normalizeIso(todayIso).ifEmpty { TaskDateUtils.todayIso() } }
        val normToday = TaskDateUtils.normalizeIso(todayIso).ifEmpty { TaskDateUtils.todayIso() }
        val anchorDate = TaskDateUtils.parseLocalDateOrToday(normAnchor, normToday)
        val todayDate = TaskDateUtils.parseLocalDateOrToday(normToday)

        return when (mode) {
            CalendarRangeMode.DAY -> when (normAnchor) {
                normToday -> CalendarNavLabel("Today", isCurrent = true)
                TaskDateUtils.addDaysIso(normToday, 1) -> CalendarNavLabel("Tomorrow", isCurrent = false)
                TaskDateUtils.addDaysIso(normToday, -1) -> CalendarNavLabel("Yesterday", isCurrent = false)
                else -> CalendarNavLabel(anchorDate.format(SHORT_WEEKDAY_MONTH_DAY_FMT), isCurrent = false)
            }
            CalendarRangeMode.WEEK -> {
                val anchorMon = startOfWeekMonday(normAnchor)
                val thisMon = startOfWeekMonday(normToday)
                when (anchorMon) {
                    thisMon -> CalendarNavLabel("This Week", isCurrent = true)
                    thisMon.plusWeeks(1) -> CalendarNavLabel("Next Week", isCurrent = false)
                    thisMon.minusWeeks(1) -> CalendarNavLabel("Last Week", isCurrent = false)
                    else -> CalendarNavLabel(isoCalendarWeek(normAnchor).weekCode, isCurrent = false)
                }
            }
            CalendarRangeMode.MONTH -> {
                val monthDiff = (anchorDate.year - todayDate.year) * 12 + (anchorDate.monthValue - todayDate.monthValue)
                when (monthDiff) {
                    0 -> CalendarNavLabel("This Month", isCurrent = true)
                    1 -> CalendarNavLabel("Next Month", isCurrent = false)
                    -1 -> CalendarNavLabel("Last Month", isCurrent = false)
                    else -> CalendarNavLabel(anchorDate.format(SHORT_MONTH_YEAR_FMT), isCurrent = false)
                }
            }
        }
    }

    fun displayTitle(task: TaskItem): String {
        val raw = task.project.ifBlank { task.description }.ifBlank { "Untitled plan" }
        return raw.replace(Regex("\\*\\*|__|`"), "").trim().ifEmpty { "Untitled plan" }
    }

    fun buildDateIndex(
        tasks: List<TaskItem>,
        filter: CalendarDateFilter = CalendarDateFilter.ALL,
        todayIso: String = TaskDateUtils.todayIso()
    ): Map<String, List<CalendarEntry>> {
        val map = LinkedHashMap<String, MutableList<CalendarEntry>>()
        fun addEntry(dateIso: String, entry: CalendarEntry) {
            map.getOrPut(dateIso) { mutableListOf() }.add(entry)
        }

        for (task in tasks) {
            val planDate = TaskDateUtils.normalizeIso(task.date)
            val followDate = TaskDateUtils.normalizeIso(task.followUp)
            val done = TaskDateUtils.isDoneStatus(task.status)
            val overdue = TaskDateUtils.isOverdue(task, todayIso)

            when (filter) {
                CalendarDateFilter.PLANS -> {
                    if (planDate.isNotEmpty()) {
                        val sameDay = followDate == planDate
                        addEntry(
                            planDate,
                            CalendarEntry(
                                key = "${task.id}:plan",
                                task = task,
                                dateIso = planDate,
                                kind = if (sameDay) CalendarEntryKind.BOTH else CalendarEntryKind.PLAN,
                                overdue = sameDay && overdue,
                                done = done
                            )
                        )
                    }
                }
                CalendarDateFilter.FOLLOWUPS -> {
                    if (followDate.isNotEmpty()) {
                        addEntry(
                            followDate,
                            CalendarEntry(
                                key = "${task.id}:followup",
                                task = task,
                                dateIso = followDate,
                                kind = CalendarEntryKind.FOLLOWUP,
                                overdue = overdue,
                                done = done
                            )
                        )
                    }
                }
                CalendarDateFilter.ALL -> {
                    if (planDate.isNotEmpty() && followDate.isNotEmpty() && planDate == followDate) {
                        addEntry(
                            planDate,
                            CalendarEntry(
                                key = "${task.id}:both",
                                task = task,
                                dateIso = planDate,
                                kind = CalendarEntryKind.BOTH,
                                overdue = overdue,
                                done = done
                            )
                        )
                    } else {
                        if (planDate.isNotEmpty()) {
                            addEntry(
                                planDate,
                                CalendarEntry(
                                    key = "${task.id}:plan",
                                    task = task,
                                    dateIso = planDate,
                                    kind = CalendarEntryKind.PLAN,
                                    overdue = false,
                                    done = done
                                )
                            )
                        }
                        if (followDate.isNotEmpty()) {
                            addEntry(
                                followDate,
                                CalendarEntry(
                                    key = "${task.id}:followup",
                                    task = task,
                                    dateIso = followDate,
                                    kind = CalendarEntryKind.FOLLOWUP,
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
            val pa = priorityRank(a.task.priority)
            val pb = priorityRank(b.task.priority)
            if (pa != pb) pa - pb else displayTitle(a.task).compareTo(displayTitle(b.task), ignoreCase = true)
        }
        map.values.forEach { it.sortWith(comparator) }
        return map
    }

    fun overdueCarryOverTasks(
        tasks: List<TaskItem>,
        dayEntries: List<CalendarEntry>,
        todayIso: String = TaskDateUtils.todayIso()
    ): List<TaskItem> {
        val alreadyShownIds = dayEntries.map { it.task.id }.toSet()
        return tasks
            .filter { TaskDateUtils.isOverdue(it, todayIso) && it.id !in alreadyShownIds }
            .sortedBy { TaskDateUtils.normalizeIso(it.followUp) }
    }
}

fun todayIso(): String = TaskDateUtils.todayIso()
