package com.example.ui.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.CalendarDateFilter
import com.example.model.CalendarDayCell
import com.example.model.CalendarEntry
import com.example.model.CalendarEntryKind
import com.example.model.CalendarPlannerUtils
import com.example.model.CalendarRangeMode
import com.example.model.ChoiceLists
import com.example.model.PlanCreateDraft
import com.example.model.QuickAddDraft
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.ui.theme.GlassPebbleCapsule
import com.example.ui.theme.GlassPebbleChip
import com.example.ui.theme.GlassPebbleSegmentedControl
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.ResponsiveMetrics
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
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private data class CalendarChipStyle(
    val bg: Color,
    val border: Color,
    val fg: Color
)

@Composable
private fun calendarEntryStyle(entry: CalendarEntry, dark: Boolean): CalendarChipStyle = when {
    entry.done -> CalendarChipStyle(
        bg = if (dark) StatusGreenBgDark else StatusGreenBgLight,
        border = if (dark) Color(0xFF166534) else Color(0xFFA7F3D0),
        fg = if (dark) StatusGreenTextDark else StatusGreenTextLight
    )
    entry.overdue || TaskDateUtils.isBlockedStatus(entry.task.status) -> CalendarChipStyle(
        bg = if (dark) StatusRedBgDark else StatusRedBgLight,
        border = if (dark) Color(0xFF991B1B) else Color(0xFFFECACA),
        fg = if (dark) StatusRedTextDark else StatusRedTextLight
    )
    TaskDateUtils.isInProgressStatus(entry.task.status) -> CalendarChipStyle(
        bg = if (dark) StatusAmberBgDark else StatusAmberBgLight,
        border = if (dark) Color(0xFF92400E) else Color(0xFFFDE68A),
        fg = if (dark) StatusAmberTextDark else StatusAmberTextLight
    )
    else -> CalendarChipStyle(
        bg = if (dark) StatusBlueBgDark else StatusBlueBgLight,
        border = if (dark) Color(0xFF1E40AF) else Color(0xFFBFDBFE),
        fg = if (dark) StatusBlueTextDark else StatusBlueTextLight
    )
}

private fun entryKindLabel(kind: CalendarEntryKind, compact: Boolean = false): String = when (kind) {
    CalendarEntryKind.FOLLOWUP -> if (compact) "Follow-up" else "Follow-up Due"
    CalendarEntryKind.BOTH -> if (compact) "Plan & Due" else "Plan & Follow-up"
    CalendarEntryKind.PLAN -> if (compact) "Plan" else "Planned Task"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CalendarPlannerView(
    tasks: List<TaskItem>,
    choiceLists: ChoiceLists,
    darkTheme: Boolean,
    defaultRangeMode: CalendarRangeMode = CalendarRangeMode.MONTH,
    autoSaveDrafts: Boolean = true,
    planDraft: PlanCreateDraft? = null,
    dayQuickDraft: QuickAddDraft = QuickAddDraft(),
    onPlanDraftChange: (PlanCreateDraft?) -> Unit = {},
    onDiscardPlanDraft: () -> Unit = {},
    onDayQuickDraftChange: (QuickAddDraft?) -> Unit = {},
    onCreatePlan: (
        title: String,
        dateIso: String,
        followUpIso: String,
        status: String,
        priority: String,
        customer: String,
        ic: String,
        description: String,
        fromQuickBar: Boolean
    ) -> Unit,
    onRescheduleEntry: (taskId: String, kind: CalendarEntryKind, targetIso: String) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val dark = tokens.isDark
    val todayIso = remember { TaskDateUtils.todayIso() }
    var rangeMode by remember { mutableStateOf(defaultRangeMode) }
    var dateFilter by remember { mutableStateOf(CalendarDateFilter.ALL) }
    var anchorIso by remember { mutableStateOf(todayIso) }
    var quickPlanModalDate by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(defaultRangeMode) {
        rangeMode = defaultRangeMode
    }

    val hasPlanDraft = planDraft?.hasContent() == true

    val dateIndex = remember(tasks, dateFilter, todayIso) {
        CalendarPlannerUtils.buildDateIndex(tasks, dateFilter, todayIso)
    }
    val monthCells = remember(anchorIso, todayIso) {
        CalendarPlannerUtils.buildMonthCells(anchorIso, todayIso)
    }
    val weekCells = remember(anchorIso, todayIso) {
        CalendarPlannerUtils.buildWeekCells(anchorIso, todayIso)
    }
    val heading = remember(anchorIso, rangeMode) {
        CalendarPlannerUtils.formatHeading(anchorIso, rangeMode)
    }
    val navLabel = remember(anchorIso, rangeMode, todayIso) {
        CalendarPlannerUtils.navSwitcherLabel(anchorIso, rangeMode, todayIso)
    }
    val weekCode = remember(anchorIso, rangeMode) {
        CalendarPlannerUtils.calendarWeekCode(anchorIso, rangeMode)
    }
    val selectedDayEntries = remember(dateIndex, anchorIso) {
        dateIndex[anchorIso].orEmpty()
    }
    val overdueCarryOver = remember(tasks, selectedDayEntries, todayIso) {
        CalendarPlannerUtils.overdueCarryOverTasks(tasks, selectedDayEntries, todayIso)
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val metrics = remember(maxWidth, maxHeight, fontScale) {
            ResponsiveMetrics.compute(maxWidth.value, maxHeight.value, fontScale)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calendar_planner_root"),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            // Compact Pixel Glassy Pebble Calendar Toolbar
            GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = tokens.cardPadding,
                        vertical = if (tokens.isCompact) 8.dp else 10.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Row 1: < Today / Tomorrow / This Week > Pebble + Today Jump Pill + +Plan Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassPebbleCapsule(
                            overrideColor = tokens.controlBg,
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { anchorIso = CalendarPlannerUtils.shiftAnchorDate(anchorIso, rangeMode, -1) },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("calendar_prev_btn")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                        contentDescription = "Previous ${rangeMode.label}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                TextButton(
                                    onClick = { anchorIso = todayIso },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(32.dp)
                                        .testTag("calendar_nav_label")
                                ) {
                                    Text(
                                        text = navLabel.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (navLabel.isCurrent) tokens.accent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                IconButton(
                                    onClick = { anchorIso = CalendarPlannerUtils.shiftAnchorDate(anchorIso, rangeMode, 1) },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("calendar_next_btn")
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = "Next ${rangeMode.label}",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (!navLabel.isCurrent) {
                            GlassPebbleCapsule(
                                selected = true,
                                overrideColor = tokens.accentSoft,
                                modifier = Modifier
                                    .height(34.dp)
                                    .clickable { anchorIso = todayIso }
                                    .testTag("calendar_jump_today_btn")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Today",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = tokens.accentSoftText,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Button(
                            onClick = { quickPlanModalDate = anchorIso },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("calendar_create_plan_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Plan", style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
                            if (hasPlanDraft) {
                                Spacer(Modifier.width(5.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(tokens.accentOnPrimary.copy(alpha = 0.22f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = "Draft",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.accentOnPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Row 1b: Date Heading + ISO-8601 Calendar Week Badge (e.g. CL 50.1, CL 50, CL 49–53)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .testTag("calendar_heading")
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .clip(RoundedCornerShape(999.dp))
                                .background(tokens.accentSoft)
                                .border(0.75.dp, tokens.accent.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                                .testTag("calendar_week_code")
                        ) {
                            Text(
                                text = weekCode,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accentSoftText,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Row 2: Pixel Glassy Pebble Range Switcher (Month | Week | Day)
                    GlassPebbleSegmentedControl(
                        items = CalendarRangeMode.entries,
                        selectedItem = rangeMode,
                        labelOf = { it.label },
                        onSelect = { rangeMode = it },
                        itemPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calendar_range_switcher")
                    )

                    // Row 3: All / Plans / Follow-ups Pixel Glassy Pebble Chips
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
                        CalendarDateFilter.entries.forEach { filterOption ->
                            GlassPebbleChip(
                                label = filterOption.label,
                                selected = dateFilter == filterOption,
                                onClick = { dateFilter = filterOption },
                                modifier = Modifier.testTag("calendar_filter_${filterOption.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Main Calendar Body
            when (rangeMode) {
                CalendarRangeMode.MONTH -> {
                    CalendarMonthSection(
                        cells = monthCells,
                        selectedIso = anchorIso,
                        dateIndex = dateIndex,
                        darkTheme = dark,
                        compactWeekdays = metrics.effectiveWidthDp < 340f,
                        cellMinHeightDp = when {
                            metrics.widthDp >= 720f -> 84
                            metrics.isLandscape -> 56
                            else -> 62
                        },
                        onSelectDay = { iso -> anchorIso = iso },
                        onOpenDayView = { iso ->
                            anchorIso = iso
                            rangeMode = CalendarRangeMode.DAY
                        },
                        onCreatePlanForDay = { iso -> quickPlanModalDate = iso },
                        onRescheduleEntry = onRescheduleEntry,
                        onMarkDone = onMarkDone,
                        onRepeatWeekly = onRepeatWeekly,
                        onEditTask = onEditTask
                    )
                }
                CalendarRangeMode.WEEK -> {
                    CalendarWeekSection(
                        cells = weekCells,
                        selectedIso = anchorIso,
                        dateIndex = dateIndex,
                        darkTheme = dark,
                        columns = metrics.calendarWeekColumns,
                        onOpenDayView = { iso ->
                            anchorIso = iso
                            rangeMode = CalendarRangeMode.DAY
                        },
                        onCreatePlanForDay = { iso -> quickPlanModalDate = iso },
                        onRescheduleEntry = onRescheduleEntry,
                        onMarkDone = onMarkDone,
                        onEditTask = onEditTask
                    )
                }
                CalendarRangeMode.DAY -> {
                    CalendarDaySection(
                        selectedIso = anchorIso,
                        todayIso = todayIso,
                        monthCells = monthCells,
                        dateIndex = dateIndex,
                        dayEntries = selectedDayEntries,
                        overdueCount = overdueCarryOver.size,
                        darkTheme = dark,
                        twoPane = metrics.calendarDayTwoPane,
                        onSelectDate = { iso -> anchorIso = iso },
                        onShiftMiniMonth = { delta ->
                            anchorIso = CalendarPlannerUtils.shiftAnchorDate(anchorIso, CalendarRangeMode.MONTH, delta)
                        },
                        onOpenCreateModal = { quickPlanModalDate = anchorIso },
                        onRescheduleEntry = onRescheduleEntry,
                        onMarkDone = onMarkDone,
                        onRepeatWeekly = onRepeatWeekly,
                        onEditTask = onEditTask
                    )
                }
            }

            // Overdue Follow-ups Panel
            if (overdueCarryOver.isNotEmpty()) {
                OverdueFollowUpsPanel(
                    overdueTasks = overdueCarryOver,
                    targetIso = anchorIso,
                    darkTheme = dark,
                    onMoveToTargetDay = { task ->
                        onRescheduleEntry(task.id, CalendarEntryKind.FOLLOWUP, anchorIso)
                    },
                    onPlusOneDay = { task ->
                        val base = TaskDateUtils.normalizeIso(task.followUp).ifEmpty { todayIso }
                        onRescheduleEntry(task.id, CalendarEntryKind.FOLLOWUP, TaskDateUtils.addDaysIso(base, 1))
                    },
                    onMarkDone = onMarkDone,
                    onEditTask = onEditTask
                )
            }
        }
    }

    quickPlanModalDate?.let { initialIso ->
        QuickPlanDialog(
            initialDateIso = initialIso,
            choiceLists = choiceLists,
            planDraft = planDraft,
            autoSaveDrafts = autoSaveDrafts,
            onDraftChange = onPlanDraftChange,
            onDiscardDraft = onDiscardPlanDraft,
            onDismiss = { quickPlanModalDate = null },
            onSavePlan = { title, planDate, followUpDate, status, priority, customer, ic, description ->
                onCreatePlan(title, planDate, followUpDate, status, priority, customer, ic, description, false)
                anchorIso = planDate
                quickPlanModalDate = null
            }
        )
    }
}

@Composable
private fun CalendarMonthSection(
    cells: List<CalendarDayCell>,
    selectedIso: String,
    dateIndex: Map<String, List<CalendarEntry>>,
    darkTheme: Boolean,
    compactWeekdays: Boolean,
    cellMinHeightDp: Int,
    onSelectDay: (String) -> Unit,
    onOpenDayView: (String) -> Unit,
    onCreatePlanForDay: (String) -> Unit,
    onRescheduleEntry: (taskId: String, kind: CalendarEntryKind, targetIso: String) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val rows = remember(cells) { cells.chunked(7) }
    val selectedEntries = dateIndex[selectedIso].orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Month Grid
        GlassSurfaceCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calendar_month_grid")
        ) {
            Column {
                // Weekday Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(vertical = 8.dp)
                ) {
                    CalendarPlannerUtils.WEEKDAY_LABELS.forEach { dayName ->
                        Text(
                            text = if (compactWeekdays) dayName.take(1) else dayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                // Week Rows
                rows.forEachIndexed { rowIdx, weekRow ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekRow.forEachIndexed { colIdx, cell ->
                            val entries = dateIndex[cell.iso].orEmpty()
                            val isSelected = cell.iso == selectedIso
                            val cellBg = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (darkTheme) 0.35f else 0.45f)
                                !cell.inCurrentMonth -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                cell.isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.18f)
                                else -> MaterialTheme.colorScheme.surface
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = cellMinHeightDp.dp)
                                    .background(cellBg)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            Modifier.border(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                                        }
                                    )
                                    .clickable { onSelectDay(cell.iso) }
                                    .padding(horizontal = 3.dp, vertical = 4.dp)
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    horizontalAlignment = Alignment.Start
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (cell.isToday) MaterialTheme.colorScheme.primary else Color.Transparent
                                                )
                                        ) {
                                            Text(
                                                text = cell.dayNumber.toString(),
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = when {
                                                    cell.isToday -> MaterialTheme.colorScheme.onPrimary
                                                    cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                }
                                            )
                                        }
                                        if (entries.size > 2) {
                                            Text(
                                                text = "+${entries.size - 2}",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    entries.take(2).forEach { entry ->
                                        val style = calendarEntryStyle(entry, darkTheme)
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = style.bg,
                                            border = BorderStroke(0.5.dp, style.border),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = (if (entry.kind == CalendarEntryKind.FOLLOWUP) "Due: " else "") +
                                                    CalendarPlannerUtils.displayTitle(entry.task),
                                                fontSize = 9.sp,
                                                lineHeight = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = style.fg,
                                                textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None,
                                                modifier = Modifier.padding(horizontal = 3.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (rowIdx < rows.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                }
            }
        }

        // Selected Day Quick Agenda below Month Grid
        val tokens = LocalGlassTokens.current
        val selectedDayWeekCode = remember(selectedIso) { CalendarPlannerUtils.isoCalendarWeek(selectedIso).code }
        GlassSurfaceCard(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Schedule for ${CalendarPlannerUtils.formatShortDate(selectedIso)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(tokens.accentSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = selectedDayWeekCode,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.accentSoftText,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        Text(
                            text = "${selectedEntries.size} ${if (selectedEntries.size == 1) "item" else "items"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { onOpenDayView(selectedIso) }) {
                            Text("Day View")
                        }
                        OutlinedButton(
                            onClick = { onCreatePlanForDay(selectedIso) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Plan")
                        }
                    }
                }

                if (selectedEntries.isEmpty()) {
                    Text(
                        text = "No plans or follow-ups scheduled for ${CalendarPlannerUtils.formatShortDate(selectedIso)} ($selectedDayWeekCode).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    selectedEntries.forEach { entry ->
                        CalendarDayEntryCard(
                            entry = entry,
                            selectedIso = selectedIso,
                            darkTheme = darkTheme,
                            onEdit = { onEditTask(entry.task) },
                            onPlusOneDay = {
                                onRescheduleEntry(
                                    entry.task.id,
                                    entry.kind,
                                    TaskDateUtils.addDaysIso(selectedIso, 1)
                                )
                            },
                            onMarkDone = { onMarkDone(entry.task) },
                            onRepeatWeekly = { onRepeatWeekly(entry.task) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarWeekSection(
    cells: List<CalendarDayCell>,
    selectedIso: String,
    dateIndex: Map<String, List<CalendarEntry>>,
    columns: Int,
    darkTheme: Boolean,
    onOpenDayView: (String) -> Unit,
    onCreatePlanForDay: (String) -> Unit,
    onRescheduleEntry: (taskId: String, kind: CalendarEntryKind, targetIso: String) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("calendar_week_grid"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            columns >= 7 -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    cells.forEachIndexed { idx, cell ->
                        CalendarWeekDayCard(
                            idx = idx,
                            cell = cell,
                            entries = dateIndex[cell.iso].orEmpty(),
                            isSelected = cell.iso == selectedIso,
                            compact = true,
                            darkTheme = darkTheme,
                            onOpenDayView = onOpenDayView,
                            onCreatePlanForDay = onCreatePlanForDay,
                            onRescheduleEntry = onRescheduleEntry,
                            onMarkDone = onMarkDone,
                            onEditTask = onEditTask,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            columns == 2 -> {
                val indexedRows = remember(cells) { cells.withIndex().toList().chunked(2) }
                indexedRows.forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        rowItems.forEach { (idx, cell) ->
                            CalendarWeekDayCard(
                                idx = idx,
                                cell = cell,
                                entries = dateIndex[cell.iso].orEmpty(),
                                isSelected = cell.iso == selectedIso,
                                compact = false,
                                darkTheme = darkTheme,
                                onOpenDayView = onOpenDayView,
                                onCreatePlanForDay = onCreatePlanForDay,
                                onRescheduleEntry = onRescheduleEntry,
                                onMarkDone = onMarkDone,
                                onEditTask = onEditTask,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size < 2) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            else -> {
                cells.forEachIndexed { idx, cell ->
                    CalendarWeekDayCard(
                        idx = idx,
                        cell = cell,
                        entries = dateIndex[cell.iso].orEmpty(),
                        isSelected = cell.iso == selectedIso,
                        compact = false,
                        darkTheme = darkTheme,
                        onOpenDayView = onOpenDayView,
                        onCreatePlanForDay = onCreatePlanForDay,
                        onRescheduleEntry = onRescheduleEntry,
                        onMarkDone = onMarkDone,
                        onEditTask = onEditTask,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarWeekDayCard(
    idx: Int,
    cell: CalendarDayCell,
    entries: List<CalendarEntry>,
    isSelected: Boolean,
    compact: Boolean,
    darkTheme: Boolean,
    onOpenDayView: (String) -> Unit,
    onCreatePlanForDay: (String) -> Unit,
    onRescheduleEntry: (taskId: String, kind: CalendarEntryKind, targetIso: String) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassSurfaceCard(
        selected = cell.isToday || isSelected,
        modifier = modifier
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .clickable { onOpenDayView(cell.iso) }
                    .padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
                ) {
                    Text(
                        text = if (compact) CalendarPlannerUtils.WEEKDAY_LABELS[idx].take(3) else CalendarPlannerUtils.WEEKDAY_LABELS[idx],
                        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (cell.isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
                    ) {
                        Text(
                            text = if (compact) cell.dayNumber.toString() else CalendarPlannerUtils.formatShortDate(cell.iso),
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (cell.isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = if (compact) 6.dp else 8.dp, vertical = 2.dp)
                        )
                    }
                    if (cell.isToday && !compact) {
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (entries.isNotEmpty()) {
                        Text(
                            text = "${entries.size}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    IconButton(
                        onClick = { onCreatePlanForDay(cell.iso) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = "Add plan for ${cell.iso}",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Text(
                    text = if (compact) "Open" else "No plans scheduled",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = if (compact) 8.dp else 12.dp, vertical = 10.dp)
                )
            } else {
                Column(
                    modifier = Modifier.padding(if (compact) 6.dp else 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entries.forEach { entry ->
                        val style = calendarEntryStyle(entry, darkTheme)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = style.bg,
                            border = BorderStroke(1.dp, style.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onEditTask(entry.task) }
                        ) {
                            if (compact) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "${entryKindLabel(entry.kind, compact = true)} · ${entry.task.priority.ifBlank { "Med" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = style.fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = CalendarPlannerUtils.displayTitle(entry.task),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = style.fg,
                                        textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(1.dp, style.border),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .clickable {
                                                    onRescheduleEntry(
                                                        entry.task.id,
                                                        entry.kind,
                                                        TaskDateUtils.addDaysIso(cell.iso, 1)
                                                    )
                                                }
                                        ) {
                                            Text(
                                                text = "+1d",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }
                                        if (!entry.done) {
                                            Surface(
                                                shape = RoundedCornerShape(5.dp),
                                                color = if (darkTheme) StatusGreenBgDark else StatusGreenBgLight,
                                                border = BorderStroke(1.dp, if (darkTheme) Color(0xFF166534) else Color(0xFFA7F3D0)),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .clickable { onMarkDone(entry.task) }
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Check,
                                                    contentDescription = "Mark done",
                                                    tint = if (darkTheme) StatusGreenTextDark else StatusGreenTextLight,
                                                    modifier = Modifier
                                                        .padding(4.dp)
                                                        .size(12.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = entryKindLabel(entry.kind, compact = true),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = style.fg,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Text("·", style = MaterialTheme.typography.labelSmall, color = style.fg)
                                            Text(
                                                text = entry.task.priority.ifBlank { "Medium" },
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = style.fg,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Text(
                                            text = CalendarPlannerUtils.displayTitle(entry.task),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = style.fg,
                                            textDecoration = if (entry.done) TextDecoration.LineThrough else TextDecoration.None,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = listOf(entry.task.customer, entry.task.status)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · ")
                                        if (meta.isNotEmpty()) {
                                            Text(
                                                text = meta,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = style.fg.copy(alpha = 0.85f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                                            border = BorderStroke(1.dp, style.border),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    onRescheduleEntry(
                                                        entry.task.id,
                                                        entry.kind,
                                                        TaskDateUtils.addDaysIso(cell.iso, 1)
                                                    )
                                                }
                                        ) {
                                            Text(
                                                text = "+1d",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                        if (!entry.done) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = if (darkTheme) StatusGreenBgDark else StatusGreenBgLight,
                                                border = BorderStroke(1.dp, if (darkTheme) Color(0xFF166534) else Color(0xFFA7F3D0)),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable { onMarkDone(entry.task) }
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Check,
                                                    contentDescription = "Mark done",
                                                    tint = if (darkTheme) StatusGreenTextDark else StatusGreenTextLight,
                                                    modifier = Modifier
                                                        .padding(5.dp)
                                                        .size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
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
    selectedIso: String,
    todayIso: String,
    monthCells: List<CalendarDayCell>,
    dateIndex: Map<String, List<CalendarEntry>>,
    dayEntries: List<CalendarEntry>,
    overdueCount: Int,
    twoPane: Boolean,
    darkTheme: Boolean,
    onSelectDate: (String) -> Unit,
    onShiftMiniMonth: (Int) -> Unit,
    onOpenCreateModal: () -> Unit,
    onRescheduleEntry: (taskId: String, kind: CalendarEntryKind, targetIso: String) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val tokens = LocalGlassTokens.current
    var showMiniCalendar by remember { mutableStateOf(false) }

    val shortDay = CalendarPlannerUtils.formatShortDate(selectedIso)
    val dayWeekCode = remember(selectedIso) { CalendarPlannerUtils.isoCalendarWeek(selectedIso).code }
    val dayRelLabel = remember(selectedIso, todayIso) {
        CalendarPlannerUtils.navSwitcherLabel(selectedIso, CalendarRangeMode.DAY, todayIso).label
    }
    val completedCount = dayEntries.count { it.done }

    val dayStatsAndMiniCalendarCard: @Composable () -> Unit = {
        GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(tokens.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DayStatPill("Scheduled", dayEntries.size.toString(), MaterialTheme.colorScheme.primary)
                        DayStatPill(
                            "Done",
                            completedCount.toString(),
                            if (darkTheme) StatusGreenTextDark else StatusGreenTextLight
                        )
                        DayStatPill(
                            "Overdue",
                            overdueCount.toString(),
                            if (overdueCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!twoPane) {
                        TextButton(
                            onClick = { showMiniCalendar = !showMiniCalendar },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                if (showMiniCalendar) Icons.Outlined.ExpandLess else Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (showMiniCalendar) "Hide" else "Jump", maxLines = 1, softWrap = false)
                        }
                    }
                }

                if (twoPane) {
                    MiniMonthCalendarPicker(
                        selectedIso = selectedIso,
                        cells = monthCells,
                        dateIndex = dateIndex,
                        onSelectDate = onSelectDate,
                        onPrevMonth = { onShiftMiniMonth(-1) },
                        onNextMonth = { onShiftMiniMonth(1) }
                    )
                } else {
                    AnimatedVisibility(visible = showMiniCalendar) {
                        MiniMonthCalendarPicker(
                            selectedIso = selectedIso,
                            cells = monthCells,
                            dateIndex = dateIndex,
                            onSelectDate = onSelectDate,
                            onPrevMonth = { onShiftMiniMonth(-1) },
                            onNextMonth = { onShiftMiniMonth(1) }
                        )
                    }
                }
            }
        }
    }

    val scheduleCard: @Composable () -> Unit = {
        GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(tokens.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FlowRow(
                        modifier = Modifier.weight(1f, fill = false),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Schedule for $shortDay",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.accentSoft,
                            border = BorderStroke(1.dp, tokens.borderColor)
                        ) {
                            Text(
                                text = dayWeekCode,
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accentSoftText,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (dayRelLabel == "Today" || dayRelLabel == "Tomorrow" || dayRelLabel == "Yesterday") {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (dayRelLabel == "Today") {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    tokens.controlBg
                                },
                                border = if (dayRelLabel == "Today") null else BorderStroke(1.dp, tokens.borderColor)
                            ) {
                                Text(
                                    text = dayRelLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dayRelLabel == "Today") {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        tokens.accent
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "${dayEntries.size} ${if (dayEntries.size == 1) "item" else "items"}",
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (dayEntries.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No tasks or plans scheduled for $shortDay ($dayWeekCode).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onOpenCreateModal) {
                            Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Create Plan for $shortDay", maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    dayEntries.forEach { entry ->
                        CalendarDayEntryCard(
                            entry = entry,
                            selectedIso = selectedIso,
                            darkTheme = darkTheme,
                            onEdit = { onEditTask(entry.task) },
                            onPlusOneDay = {
                                onRescheduleEntry(
                                    entry.task.id,
                                    entry.kind,
                                    TaskDateUtils.addDaysIso(selectedIso, 1)
                                )
                            },
                            onMarkDone = { onMarkDone(entry.task) },
                            onRepeatWeekly = { onRepeatWeekly(entry.task) }
                        )
                    }
                }
            }
        }
    }

    if (twoPane) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calendar_day_view"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                scheduleCard()
            }
            Column(
                modifier = Modifier.width(300.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                dayStatsAndMiniCalendarCard()
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calendar_day_view"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            dayStatsAndMiniCalendarCard()
            scheduleCard()
        }
    }
}

@Composable
private fun DayStatPill(label: String, value: String, valueColor: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MiniMonthCalendarPicker(
    selectedIso: String,
    cells: List<CalendarDayCell>,
    dateIndex: Map<String, List<CalendarEntry>>,
    onSelectDate: (String) -> Unit,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit
) {
    val rows = remember(cells) { cells.chunked(7) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = CalendarPlannerUtils.formatHeading(selectedIso, CalendarRangeMode.MONTH),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                IconButton(onClick = onNextMonth, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            CalendarPlannerUtils.WEEKDAY_LABELS.forEach { d ->
                Text(
                    text = d.take(2),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { cell ->
                    val count = dateIndex[cell.iso]?.size ?: 0
                    val isSel = cell.iso == selectedIso
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    isSel -> MaterialTheme.colorScheme.primary
                                    cell.isToday -> MaterialTheme.colorScheme.primaryContainer
                                    else -> Color.Transparent
                                }
                            )
                            .clickable { onSelectDate(cell.iso) }
                    ) {
                        Text(
                            text = cell.dayNumber.toString(),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = if (isSel || cell.isToday) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            color = when {
                                isSel -> MaterialTheme.colorScheme.onPrimary
                                cell.isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                cell.inCurrentMonth -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            }
                        )
                        if (count > 0) {
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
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
private fun CalendarDayEntryCard(
    entry: CalendarEntry,
    selectedIso: String,
    darkTheme: Boolean,
    onEdit: () -> Unit,
    onPlusOneDay: () -> Unit,
    onMarkDone: () -> Unit,
    onRepeatWeekly: () -> Unit
) {
    val task = entry.task
    val style = calendarEntryStyle(entry, darkTheme)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = style.bg.copy(alpha = if (darkTheme) 0.55f else 0.7f),
        border = BorderStroke(1.dp, style.border),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.status.ifBlank { "Planned" },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = style.fg
                )
                Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = entryKindLabel(entry.kind, compact = false),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (task.priority.isNotBlank()) {
                    Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "${task.priority} Priority",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (task.priority.equals("High", ignoreCase = true)) FontWeight.Bold else FontWeight.Medium,
                        color = if (task.priority.equals("High", ignoreCase = true)) {
                            if (darkTheme) StatusRedTextDark else StatusRedTextLight
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (task.customer.isNotBlank()) {
                    Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = task.customer,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (task.ic.isNotBlank()) {
                    Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = task.ic,
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = CalendarPlannerUtils.displayTitle(task),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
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

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onPlusOneDay,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("+1d", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                }
                if (!entry.done) {
                    Button(
                        onClick = onMarkDone,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Done", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                    }
                }
                IconButton(onClick = onRepeatWeekly, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Outlined.Repeat,
                        contentDescription = "Complete and repeat weekly",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OverdueFollowUpsPanel(
    overdueTasks: List<TaskItem>,
    targetIso: String,
    darkTheme: Boolean,
    onMoveToTargetDay: (TaskItem) -> Unit,
    onPlusOneDay: (TaskItem) -> Unit,
    onMarkDone: (TaskItem) -> Unit,
    onEditTask: (TaskItem) -> Unit
) {
    val targetLabel = CalendarPlannerUtils.formatShortDate(targetIso)
    val headerBg = if (darkTheme) StatusRedBgDark else StatusRedBgLight
    val headerFg = if (darkTheme) StatusRedTextDark else StatusRedTextLight
    val borderColor = if (darkTheme) Color(0xFF991B1B) else Color(0xFFFECACA)

    val tokens = LocalGlassTokens.current
    val panelShape = RoundedCornerShape(tokens.cardCornerRadius)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(panelShape)
            .background(brush = tokens.pebbleFillBrush(), shape = panelShape)
            .border(width = 1.2.dp, color = borderColor, shape = panelShape)
            .testTag("calendar_overdue_panel")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = headerFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Overdue Follow-ups",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = headerFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = headerFg.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = overdueTasks.size.toString(),
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = headerFg,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            overdueTasks.forEachIndexed { idx, task ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditTask(task) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Due ${TaskDateUtils.normalizeIso(task.followUp)}",
                            fontFamily = JetBrainsMonoFamily,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = headerFg,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (task.customer.isNotBlank()) {
                            Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = task.customer,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = CalendarPlannerUtils.displayTitle(task),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onMoveToTargetDay(task) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Move to $targetLabel", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = { onPlusOneDay(task) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("+1d", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        Button(
                            onClick = { onMarkDone(task) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Done", style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickPlanDialog(
    initialDateIso: String,
    choiceLists: ChoiceLists,
    planDraft: PlanCreateDraft?,
    autoSaveDrafts: Boolean,
    onDraftChange: (PlanCreateDraft?) -> Unit,
    onDiscardDraft: () -> Unit,
    onDismiss: () -> Unit,
    onSavePlan: (
        title: String,
        planDate: String,
        followUpDate: String,
        status: String,
        priority: String,
        customer: String,
        ic: String,
        description: String
    ) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val defaultStatus = remember(choiceLists.statuses) {
        if ("Planned" in choiceLists.statuses) "Planned" else choiceLists.statuses.firstOrNull().orEmpty().ifBlank { "Planned" }
    }
    val defaultPriority = remember(choiceLists.priorities) {
        if ("Medium" in choiceLists.priorities) "Medium" else choiceLists.priorities.firstOrNull().orEmpty().ifBlank { "Medium" }
    }
    val restoredInitially = remember { planDraft?.hasContent() == true }

    var title by remember { mutableStateOf(planDraft?.title.orEmpty()) }
    var planDate by remember { mutableStateOf(planDraft?.planDate?.takeIf { it.isNotBlank() } ?: initialDateIso) }
    var followUpDate by remember {
        mutableStateOf(
            if (restoredInitially) planDraft?.followUpDate.orEmpty() else initialDateIso
        )
    }
    var status by remember { mutableStateOf(planDraft?.status?.takeIf { it.isNotBlank() } ?: defaultStatus) }
    var priority by remember { mutableStateOf(planDraft?.priority?.takeIf { it.isNotBlank() } ?: defaultPriority) }
    var customer by remember { mutableStateOf(planDraft?.customer.orEmpty()) }
    var ic by remember { mutableStateOf(planDraft?.ic.orEmpty()) }
    var description by remember { mutableStateOf(planDraft?.description.orEmpty()) }
    var titleError by remember { mutableStateOf<String?>(null) }
    var datePickerTarget by remember { mutableStateOf<String?>(null) }
    var showDraftRestoredBanner by remember { mutableStateOf(restoredInitially) }

    var showStatusMenu by remember { mutableStateOf(false) }
    var showPriorityMenu by remember { mutableStateOf(false) }
    var showCustomerMenu by remember { mutableStateOf(false) }

    val currentDraft = PlanCreateDraft(
        title = title,
        planDate = planDate,
        followUpDate = followUpDate,
        status = status,
        priority = priority,
        customer = customer,
        ic = ic,
        description = description
    )
    val hasDraftContent = currentDraft.hasContent()

    LaunchedEffect(title, planDate, followUpDate, status, priority, customer, ic, description, autoSaveDrafts) {
        if (autoSaveDrafts) {
            onDraftChange(if (currentDraft.hasContent()) currentDraft else null)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.surfaceStrongBg,
        shape = RoundedCornerShape(24.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Create Plan", fontWeight = FontWeight.Bold)
                Text(
                    text = "Appears in Calendar, List, Board, and Timeline",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (autoSaveDrafts && (showDraftRestoredBanner || hasDraftContent)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.accentSoft,
                        border = BorderStroke(1.dp, tokens.accent.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.accentSoftText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (showDraftRestoredBanner) "Draft restored — auto-saved" else "Draft auto-saved",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = tokens.accentSoftText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    title = ""
                                    planDate = initialDateIso
                                    followUpDate = initialDateIso
                                    status = defaultStatus
                                    priority = defaultPriority
                                    customer = ""
                                    ic = ""
                                    description = ""
                                    titleError = null
                                    showDraftRestoredBanner = false
                                    onDiscardDraft()
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text("Discard", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (titleError != null) titleError = null
                    },
                    label = { Text("Project / Plan title *") },
                    singleLine = true,
                    isError = titleError != null,
                    supportingText = titleError?.let { msg -> { Text(msg) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_plan_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { datePickerTarget = "plan" },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Date: $planDate", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { datePickerTarget = "followup" },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.Event, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (followUpDate.isNotEmpty()) "Due: $followUpDate" else "No Follow-up",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { showStatusMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(status, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = showStatusMenu, onDismissRequest = { showStatusMenu = false }) {
                            choiceLists.statuses.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st) },
                                    onClick = {
                                        status = st
                                        showStatusMenu = false
                                    }
                                )
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { showPriorityMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(priority, maxLines = 1)
                            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = showPriorityMenu, onDismissRequest = { showPriorityMenu = false }) {
                            choiceLists.priorities.forEach { pr ->
                                DropdownMenuItem(
                                    text = { Text(pr) },
                                    onClick = {
                                        priority = pr
                                        showPriorityMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (choiceLists.customers.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showCustomerMenu = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(customer.ifEmpty { "Select Customer (optional)" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.weight(1f))
                            Icon(Icons.Outlined.ExpandMore, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(expanded = showCustomerMenu, onDismissRequest = { showCustomerMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    customer = ""
                                    showCustomerMenu = false
                                }
                            )
                            choiceLists.customers.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c) },
                                    onClick = {
                                        customer = c
                                        showCustomerMenu = false
                                    }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = customer,
                        onValueChange = { customer = it },
                        label = { Text("Customer (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = ic,
                    onValueChange = { ic = it },
                    label = { Text("IC / Device (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes / Description") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val cleanTitle = title.trim()
                if (cleanTitle.isEmpty()) {
                    titleError = "Enter a plan title"
                } else {
                    onSavePlan(cleanTitle, planDate, followUpDate, status, priority, customer, ic, description)
                }
            }) {
                Text("Save Plan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (autoSaveDrafts && hasDraftContent) "Save Draft" else "Cancel")
            }
        }
    )

    datePickerTarget?.let { target ->
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { datePickerTarget = null },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val iso = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        if (target == "plan") planDate = iso else followUpDate = iso
                    }
                    datePickerTarget = null
                }) { Text("OK") }
            },
            dismissButton = {
                if (target == "followup") {
                    TextButton(onClick = {
                        followUpDate = ""
                        datePickerTarget = null
                    }) { Text("Clear") }
                } else {
                    TextButton(onClick = { datePickerTarget = null }) { Text("Cancel") }
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
