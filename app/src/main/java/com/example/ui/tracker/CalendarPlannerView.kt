package com.example.ui.tracker

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CalendarDateFilter
import com.example.model.CalendarEntry
import com.example.model.CalendarItemKind
import com.example.model.CalendarMode
import com.example.model.ChoiceLists
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.StatusAmberBgDark
import com.example.ui.theme.StatusAmberBgLight
import com.example.ui.theme.StatusAmberTextDark
import com.example.ui.theme.StatusAmberTextLight
import com.example.ui.theme.StatusBlueBgDark
import com.example.ui.theme.StatusBlueBgLight
import com.example.ui.theme.StatusBlueTextDark
import com.example.ui.theme.StatusBlueTextLight
import com.example.ui.theme.StatusGreenBgDark
import com.example.ui.theme.StatusGreenBgLight
import com.example.ui.theme.StatusGreenTextDark
import com.example.ui.theme.StatusGreenTextLight
import com.example.ui.theme.StatusRedBgDark
import com.example.ui.theme.StatusRedBgLight
import com.example.ui.theme.StatusRedTextDark
import com.example.ui.theme.StatusRedTextLight

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarPlannerView(
    tasks: List<TaskItem>,
    choiceLists: ChoiceLists,
    calendarMode: CalendarMode,
    dateFilter: CalendarDateFilter,
    selectedDateIso: String,
    darkTheme: Boolean,
    onModeChange: (CalendarMode) -> Unit,
    onDateFilterChange: (CalendarDateFilter) -> Unit,
    onSelectDate: (String) -> Unit,
    onOpenDayView: (String) -> Unit,
    onNavigatePeriod: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onCreatePlanForDate: (String) -> Unit,
    onQuickAddPlan: (dateIso: String, title: String, customer: String, priority: String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRescheduleEntry: (TaskItem, CalendarItemKind, String) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit
) {
    val todayIso = remember { TaskDateUtils.todayIso() }
    val entriesByDate = remember(tasks, dateFilter, todayIso) {
        TaskDateUtils.calendarEntriesByDate(tasks, dateFilter, todayIso)
    }
    val heading = remember(selectedDateIso, calendarMode) {
        TaskDateUtils.formatCalendarHeading(selectedDateIso, calendarMode)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_planner_view"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Calendar Header Controls
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = { onNavigatePeriod(-1) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous period")
                        }
                        OutlinedButton(
                            onClick = onJumpToday,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Today", fontSize = 12.sp)
                        }
                        IconButton(
                            onClick = { onNavigatePeriod(1) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next period")
                        }
                    }

                    Button(
                        onClick = { onCreatePlanForDate(selectedDateIso) },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("calendar_create_plan_button")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Create Plan", fontSize = 12.sp)
                    }
                }

                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("calendar_heading")
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_mode_switcher")
                ) {
                    CalendarMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = calendarMode == mode,
                            onClick = { onModeChange(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, CalendarMode.entries.size)
                        ) {
                            Text(mode.label, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Show:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CalendarDateFilter.entries.forEach { f ->
                        FilterChip(
                            selected = dateFilter == f,
                            onClick = { onDateFilterChange(f) },
                            label = { Text(f.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // Body per CalendarMode
        when (calendarMode) {
            CalendarMode.MONTH -> {
                CalendarMonthSection(
                    anchorIso = selectedDateIso,
                    todayIso = todayIso,
                    entriesByDate = entriesByDate,
                    darkTheme = darkTheme,
                    onSelectDate = onSelectDate,
                    onOpenDayView = onOpenDayView,
                    onCreatePlanForDate = onCreatePlanForDate,
                    onEditTask = onEditTask,
                    onMarkDone = onMarkDone,
                    onRescheduleEntry = onRescheduleEntry
                )
            }
            CalendarMode.WEEK -> {
                CalendarWeekSection(
                    anchorIso = selectedDateIso,
                    todayIso = todayIso,
                    entriesByDate = entriesByDate,
                    darkTheme = darkTheme,
                    onOpenDayView = onOpenDayView,
                    onCreatePlanForDate = onCreatePlanForDate,
                    onEditTask = onEditTask,
                    onMarkDone = onMarkDone,
                    onRescheduleEntry = onRescheduleEntry
                )
            }
            CalendarMode.DAY -> {
                CalendarDaySection(
                    selectedDateIso = selectedDateIso,
                    todayIso = todayIso,
                    allTasks = tasks,
                    dayEntries = entriesByDate[selectedDateIso].orEmpty(),
                    choiceLists = choiceLists,
                    darkTheme = darkTheme,
                    onQuickAddPlan = onQuickAddPlan,
                    onEditTask = onEditTask,
                    onMarkDone = onMarkDone,
                    onRescheduleEntry = onRescheduleEntry,
                    onRepeatWeekly = onRepeatWeekly
                )
            }
        }
    }
}

@Composable
private fun calendarEntryColors(entry: CalendarEntry, dark: Boolean): Pair<Color, Color> = when {
    entry.done -> if (dark) StatusGreenBgDark to StatusGreenTextDark else StatusGreenBgLight to StatusGreenTextLight
    entry.overdue || TaskDateUtils.isBlockedStatus(entry.task.status) ->
        if (dark) StatusRedBgDark to StatusRedTextDark else StatusRedBgLight to StatusRedTextLight
    TaskDateUtils.isInProgressStatus(entry.task.status) ->
        if (dark) StatusAmberBgDark to StatusAmberTextDark else StatusAmberBgLight to StatusAmberTextLight
    else -> if (dark) StatusBlueBgDark to StatusBlueTextDark else StatusBlueBgLight to StatusBlueTextLight
}

private fun entryDisplayTitle(entry: CalendarEntry): String =
    entry.task.project.ifBlank { entry.task.description.ifBlank { "Untitled plan" } }
        .replace(Regex("\\*\\*|__|`|\\*"), "")
        .trim()

@Composable
private fun CalendarMonthSection(
    anchorIso: String,
    todayIso: String,
    entriesByDate: Map<String, List<CalendarEntry>>,
    darkTheme: Boolean,
    onSelectDate: (String) -> Unit,
    onOpenDayView: (String) -> Unit,
    onCreatePlanForDate: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRescheduleEntry: (TaskItem, CalendarItemKind, String) -> Unit
) {
    val cells = remember(anchorIso, todayIso) {
        TaskDateUtils.monthGridCells(anchorIso, todayIso)
    }
    val weeks = remember(cells) { cells.chunked(7) }
    val selectedEntries = entriesByDate[anchorIso].orEmpty()

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_month_grid")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Weekday headers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(vertical = 8.dp, horizontal = 4.dp)
            ) {
                TaskDateUtils.WEEKDAY_SHORT_MON_FIRST.forEach { dayName ->
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

            weeks.forEachIndexed { weekIdx, week ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    week.forEach { cell ->
                        val cellEntries = entriesByDate[cell.iso].orEmpty()
                        val isSelected = cell.iso == anchorIso
                        val bgColor = when {
                            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            !cell.inCurrentMonth -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            cell.isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 66.dp)
                                .background(bgColor)
                                .border(
                                    width = if (isSelected) 1.5.dp else 0.5.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                )
                                .clickable { onSelectDate(cell.iso) }
                                .padding(horizontal = 3.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (cell.isToday) MaterialTheme.colorScheme.primary else Color.Transparent
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = cell.dayNumber.toString(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        cell.isToday -> MaterialTheme.colorScheme.onPrimary
                                        cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                    }
                                )
                            }

                            cellEntries.take(2).forEach { entry ->
                                val (pillBg, pillFg) = calendarEntryColors(entry, darkTheme)
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = pillBg,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = (if (entry.kind == CalendarItemKind.FOLLOWUP) "Due: " else "") + entryDisplayTitle(entry),
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        color = pillFg,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None,
                                        modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            if (cellEntries.size > 2) {
                                Text(
                                    text = "+${cellEntries.size - 2} more",
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (weekIdx < weeks.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
            }
        }
    }

    // Selected Day Agenda Panel beneath Month Grid
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = TaskDateUtils.formatCalendarHeading(anchorIso, CalendarMode.DAY),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${selectedEntries.size} scheduled item(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { onOpenDayView(anchorIso) }) {
                        Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Day View", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { onCreatePlanForDate(anchorIso) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Outlined.Add, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add Plan", fontSize = 12.sp)
                    }
                }
            }

            if (selectedEntries.isEmpty()) {
                Text(
                    text = "No plans or follow-ups on this date yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                selectedEntries.forEach { entry ->
                    CompactCalendarEntryRow(
                        entry = entry,
                        darkTheme = darkTheme,
                        onEdit = { onEditTask(entry.task) },
                        onMarkDone = { onMarkDone(entry.task) },
                        onPlusOneDay = {
                            onRescheduleEntry(
                                entry.task,
                                entry.kind,
                                TaskDateUtils.addDaysIso(entry.dateIso, 1)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarWeekSection(
    anchorIso: String,
    todayIso: String,
    entriesByDate: Map<String, List<CalendarEntry>>,
    darkTheme: Boolean,
    onOpenDayView: (String) -> Unit,
    onCreatePlanForDate: (String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRescheduleEntry: (TaskItem, CalendarItemKind, String) -> Unit
) {
    val weekCells = remember(anchorIso, todayIso) {
        TaskDateUtils.weekDates(anchorIso, todayIso)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_week_view"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        weekCells.forEach { cell ->
            val dayEntries = entriesByDate[cell.iso].orEmpty()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (cell.isToday) 1.5.dp else 1.dp,
                    color = if (cell.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.clickable { onOpenDayView(cell.iso) }
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (cell.isToday) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${TaskDateUtils.formatShortDayOfWeek(cell.iso)} · ${TaskDateUtils.formatShortMonthDay(cell.iso)}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cell.isToday) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (cell.isToday) {
                                Text(
                                    text = "Today",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        TextButton(
                            onClick = { onCreatePlanForDate(cell.iso) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Outlined.Add, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Add plan", fontSize = 12.sp)
                        }
                    }

                    if (dayEntries.isEmpty()) {
                        Text(
                            text = "No scheduled tasks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        dayEntries.forEach { entry ->
                            CompactCalendarEntryRow(
                                entry = entry,
                                darkTheme = darkTheme,
                                onEdit = { onEditTask(entry.task) },
                                onMarkDone = { onMarkDone(entry.task) },
                                onPlusOneDay = {
                                    onRescheduleEntry(
                                        entry.task,
                                        entry.kind,
                                        TaskDateUtils.addDaysIso(entry.dateIso, 1)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarDaySection(
    selectedDateIso: String,
    todayIso: String,
    allTasks: List<TaskItem>,
    dayEntries: List<CalendarEntry>,
    choiceLists: ChoiceLists,
    darkTheme: Boolean,
    onQuickAddPlan: (dateIso: String, title: String, customer: String, priority: String) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRescheduleEntry: (TaskItem, CalendarItemKind, String) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit
) {
    var quickTitle by remember(selectedDateIso) { mutableStateOf("") }
    var quickCustomer by remember(selectedDateIso) { mutableStateOf("") }
    var quickPriority by remember(selectedDateIso) {
        mutableStateOf(
            if ("Medium" in choiceLists.priorities) "Medium" else choiceLists.priorities.firstOrNull() ?: "Medium"
        )
    }

    val dayTaskIds = remember(dayEntries) { dayEntries.map { it.task.id }.toSet() }
    val overdueFollowUps = remember(allTasks, dayTaskIds, todayIso) {
        allTasks.filter { TaskDateUtils.isOverdue(it, todayIso) && it.id !in dayTaskIds }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_day_view"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Quick Plan Form Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Quick Plan for ${TaskDateUtils.formatShortMonthDay(selectedDateIso)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = quickTitle,
                    onValueChange = { quickTitle = it },
                    placeholder = { Text("Add a plan for $selectedDateIso…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("calendar_quick_plan_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChoiceDropdownField(
                        label = "Customer",
                        value = quickCustomer,
                        options = choiceLists.customers,
                        onSelect = { quickCustomer = it },
                        allowCustom = true,
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceDropdownField(
                        label = "Priority",
                        value = quickPriority,
                        options = choiceLists.priorities,
                        onSelect = { quickPriority = it },
                        modifier = Modifier.weight(1f)
                    )
                }
                Button(
                    onClick = {
                        if (quickTitle.isNotBlank()) {
                            onQuickAddPlan(selectedDateIso, quickTitle, quickCustomer, quickPriority)
                            quickTitle = ""
                        }
                    },
                    enabled = quickTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Plan")
                }
            }
        }

        // Day Schedule Items
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Schedule (${dayEntries.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = selectedDateIso,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (dayEntries.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.EventAvailable,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "No plans scheduled for this day.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    dayEntries.forEach { entry ->
                        val (badgeBg, badgeFg) = calendarEntryColors(entry, darkTheme)
                        val task = entry.task
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = badgeBg.copy(alpha = if (darkTheme) 0.35f else 0.45f),
                            border = BorderStroke(1.dp, badgeFg.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditTask(task) }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = badgeBg) {
                                        Text(
                                            text = entry.kind.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Text(
                                            text = task.status.ifBlank { "Planned" },
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (task.priority.isNotBlank()) {
                                        Text(
                                            text = task.priority,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = badgeFg
                                        )
                                    }
                                    Spacer(Modifier.weight(1f))
                                    if (task.customer.isNotBlank()) {
                                        Text(
                                            text = task.customer,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Text(
                                    text = entryDisplayTitle(entry),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None
                                )

                                if (task.description.isNotBlank() && task.project.isNotBlank()) {
                                    Text(
                                        text = task.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (task.ic.isNotBlank() || task.deliverables.isNotBlank()) {
                                    Text(
                                        text = listOfNotNull(
                                            task.ic.takeIf { it.isNotBlank() }?.let { "IC: $it" },
                                            task.deliverables.takeIf { it.isNotBlank() }?.let { "Deliverables: ${it.lines().first()}" }
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    AssistChip(
                                        onClick = { onEditTask(task) },
                                        label = { Text("Edit", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(14.dp)) }
                                    )
                                    AssistChip(
                                        onClick = {
                                            onRescheduleEntry(
                                                task,
                                                entry.kind,
                                                TaskDateUtils.addDaysIso(entry.dateIso, 1)
                                            )
                                        },
                                        label = { Text("+1d", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Outlined.Schedule, null, modifier = Modifier.size(14.dp)) }
                                    )
                                    if (!entry.done) {
                                        AssistChip(
                                            onClick = { onMarkDone(task) },
                                            label = { Text("Done", fontSize = 11.sp) },
                                            leadingIcon = { Icon(Icons.Outlined.CheckCircleOutline, null, modifier = Modifier.size(14.dp)) }
                                        )
                                    }
                                    AssistChip(
                                        onClick = { onRepeatWeekly(task) },
                                        label = { Text("Repeat Weekly", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Outlined.Repeat, null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Overdue Follow-ups Card
        if (overdueFollowUps.isNotEmpty()) {
            val warnBg = if (darkTheme) StatusRedBgDark else StatusRedBgLight
            val warnFg = if (darkTheme) StatusRedTextDark else StatusRedTextLight
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = warnBg.copy(alpha = if (darkTheme) 0.55f else 0.7f),
                border = BorderStroke(1.dp, warnFg.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.WarningAmber, null, tint = warnFg, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Overdue Follow-ups (${overdueFollowUps.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = warnFg
                        )
                    }
                    overdueFollowUps.forEach { task ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditTask(task) }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = task.project.ifBlank { task.description.ifBlank { "Untitled" } },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Due ${task.followUp}" +
                                            if (task.customer.isNotBlank()) " · ${task.customer}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFamily,
                                        color = warnFg
                                    )
                                }
                                TextButton(
                                    onClick = { onRescheduleEntry(task, CalendarItemKind.FOLLOWUP, todayIso) },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("Today", fontSize = 11.sp)
                                }
                                TextButton(
                                    onClick = { onMarkDone(task) },
                                    contentPadding = PaddingValues(horizontal = 6.dp)
                                ) {
                                    Text("Done", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactCalendarEntryRow(
    entry: CalendarEntry,
    darkTheme: Boolean,
    onEdit: () -> Unit,
    onMarkDone: () -> Unit,
    onPlusOneDay: () -> Unit
) {
    val (bg, fg) = calendarEntryColors(entry, darkTheme)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg.copy(alpha = if (darkTheme) 0.45f else 0.65f),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = (if (entry.kind == CalendarItemKind.FOLLOWUP) "Due: " else "") + entryDisplayTitle(entry),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        entry.kind.label,
                        entry.task.status.takeIf { it.isNotBlank() },
                        entry.task.customer.takeIf { it.isNotBlank() }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onPlusOneDay,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("+1d", fontSize = 11.sp)
            }
            if (!entry.done) {
                IconButton(onClick = onMarkDone, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Outlined.CheckCircleOutline,
                        contentDescription = "Mark done",
                        tint = fg,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
