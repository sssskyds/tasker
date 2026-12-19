package com.example.ui.tracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.model.TimelineBucket
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OverdueRowDark
import com.example.ui.theme.OverdueRowLight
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
import com.example.ui.theme.StatusGreyBgDark
import com.example.ui.theme.StatusGreyBgLight
import com.example.ui.theme.StatusGreyTextDark
import com.example.ui.theme.StatusGreyTextLight
import com.example.ui.theme.StatusRedBgDark
import com.example.ui.theme.StatusRedBgLight
import com.example.ui.theme.StatusRedTextDark
import com.example.ui.theme.StatusRedTextLight

@Composable
fun KanbanBoardView(
    tasks: List<TaskItem>,
    statuses: List<String>,
    darkTheme: Boolean,
    onAddTaskInStatus: (String) -> Unit,
    onMoveStatus: (TaskItem, String) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit,
    onDeleteToTrash: (TaskItem) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val dark = tokens.isDark
    val columns = remember(statuses, tasks) {
        (statuses + tasks.map { it.status }.filter { it.isNotBlank() })
            .distinct()
            .ifEmpty { listOf("Planned", "In Progress", "Blocked", "Done") }
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val metrics = remember(maxWidth, maxHeight, fontScale) {
            ResponsiveMetrics.compute(maxWidth.value, maxHeight.value, fontScale)
        }
        val colWidth = metrics.kanbanColumnWidthDp.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("kanban_board_view"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            columns.forEachIndexed { colIndex, statusName ->
                val colTasks = tasks.filter {
                    if (colIndex == 0 && it.status.isBlank()) true else it.status == statusName
                }
                val (chipBg, chipFg) = statusChipColors(statusName, dark)

                GlassSurfaceCard(
                    overrideColor = tokens.surfaceBg.copy(alpha = if (tokens.isGlass) 0.72f else 0.92f),
                    modifier = Modifier.width(colWidth)
                ) {
                    Column(
                        modifier = Modifier.padding(tokens.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = chipBg
                            ) {
                                Text(
                                    text = statusName,
                                    color = chipFg,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = tokens.controlBg,
                                border = BorderStroke(0.75.dp, tokens.borderColor)
                            ) {
                                Text(
                                    text = colTasks.size.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = { onAddTaskInStatus(statusName) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Add,
                                    contentDescription = "Add task in $statusName",
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (colTasks.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(tokens.controlCornerRadius),
                                color = tokens.controlBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No tasks in $statusName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        } else {
                            colTasks.forEach { task ->
                                KanbanTaskCard(
                                    task = task,
                                    darkTheme = dark,
                                    prevStatus = columns.getOrNull(colIndex - 1),
                                    nextStatus = columns.getOrNull(colIndex + 1),
                                    onMoveStatus = { target -> onMoveStatus(task, target) },
                                    onEdit = { onEdit(task) },
                                    onRepeatWeekly = { onRepeatWeekly(task) },
                                    onDeleteToTrash = { onDeleteToTrash(task) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KanbanTaskCard(
    task: TaskItem,
    darkTheme: Boolean,
    prevStatus: String?,
    nextStatus: String?,
    onMoveStatus: (String) -> Unit,
    onEdit: () -> Unit,
    onRepeatWeekly: () -> Unit,
    onDeleteToTrash: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val overdue = TaskDateUtils.isOverdue(task)
    val cardBg = if (overdue) {
        (if (darkTheme) OverdueRowDark else OverdueRowLight).copy(alpha = if (tokens.isGlass) 0.90f else 1f)
    } else {
        null
    }

    GlassSurfaceCard(
        strong = true,
        overrideColor = cardBg,
        shape = RoundedCornerShape(tokens.controlCornerRadius),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(
            modifier = Modifier.padding(tokens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (task.priority.isNotBlank()) {
                    val prioColor = when {
                        task.priority.equals("High", ignoreCase = true) ->
                            if (darkTheme) StatusRedTextDark else StatusRedTextLight
                        task.priority.equals("Low", ignoreCase = true) ->
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else -> if (darkTheme) StatusAmberTextDark else StatusAmberTextLight
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.controlBg,
                        border = BorderStroke(0.75.dp, tokens.borderColor)
                    ) {
                        Text(
                            text = task.priority,
                            style = MaterialTheme.typography.labelSmall,
                            color = prioColor,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (task.date.isNotBlank()) {
                    Text(
                        text = task.date,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val metaParts = listOfNotNull(
                task.customer.takeIf { it.isNotBlank() },
                task.project.takeIf { it.isNotBlank() },
                task.ic.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = task.description.ifBlank { "Tap to add description…" },
                style = MaterialTheme.typography.bodySmall,
                color = if (task.description.isBlank()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            if (task.followUp.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Outlined.Event,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (overdue) "Follow-up ${task.followUp} (Overdue)" else "Follow-up ${task.followUp}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (overdue) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            HorizontalDivider(color = tokens.borderColor.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (prevStatus != null) {
                    IconButton(
                        onClick = { onMoveStatus(prevStatus) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Move to $prevStatus",
                            modifier = Modifier.size(16.dp),
                            tint = tokens.accent
                        )
                    }
                }
                if (nextStatus != null) {
                    IconButton(
                        onClick = { onMoveStatus(nextStatus) },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = "Move to $nextStatus",
                            modifier = Modifier.size(16.dp),
                            tint = tokens.accent
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit task", modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onRepeatWeekly, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Outlined.Repeat,
                        contentDescription = "Complete and repeat weekly",
                        modifier = Modifier.size(16.dp),
                        tint = tokens.accent
                    )
                }
                IconButton(onClick = onDeleteToTrash, modifier = Modifier.size(30.dp)) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete task",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowUpTimelineView(
    tasks: List<TaskItem>,
    darkTheme: Boolean,
    onMarkDone: (TaskItem) -> Unit,
    onReschedule: (TaskItem, String) -> Unit,
    onEdit: (TaskItem) -> Unit,
    onRepeatWeekly: (TaskItem) -> Unit
) {
    val tokens = LocalGlassTokens.current
    val dark = tokens.isDark
    val today = remember { TaskDateUtils.todayIso() }
    val grouped = remember(tasks, today) {
        val map = LinkedHashMap<TimelineBucket, MutableList<TaskItem>>()
        TimelineBucket.entries.forEach { map[it] = mutableListOf() }
        tasks.forEach { task ->
            val bucket = TaskDateUtils.timelineBucketFor(task, today)
            if (bucket != null) map[bucket]?.add(task)
        }
        map.values.forEach { list ->
            list.sortBy { TaskDateUtils.normalizeIso(it.followUp).ifEmpty { "9999-99-99" } }
        }
        map
    }
    val completedCount = remember(tasks) { tasks.count { TaskDateUtils.isDoneStatus(it.status) } }

    val expandedState = remember {
        mutableStateMapOf(
            TimelineBucket.OVERDUE to true,
            TimelineBucket.TODAY to true,
            TimelineBucket.NEXT_7_DAYS to true,
            TimelineBucket.LATER to true,
            TimelineBucket.UNSCHEDULED to false
        )
    }

    val fontScale = LocalDensity.current.fontScale

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val metrics = remember(maxWidth, maxHeight, fontScale) {
            ResponsiveMetrics.compute(maxWidth.value, maxHeight.value, fontScale)
        }
        val rowCols = if (metrics.listGridColumns >= 2) 2 else 1

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("followup_timeline_view"),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            TimelineBucket.entries.forEach { bucket ->
                val bucketTasks = grouped[bucket].orEmpty()
                val (badgeBg, badgeFg) = timelineBucketColors(bucket, dark)
                val isExpanded = expandedState[bucket] ?: true

                GlassSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(tokens.cardPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { expandedState[bucket] = !isExpanded }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(badgeFg)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bucket.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = bucket.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = bucketTasks.size.toString(),
                                    color = badgeFg,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse section" else "Expand section",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            if (bucketTasks.isEmpty()) {
                                Text(
                                    text = "Nothing in ${bucket.title.lowercase()}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                )
                            } else if (rowCols <= 1) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    bucketTasks.forEach { task ->
                                        TimelineTaskRow(
                                            task = task,
                                            today = today,
                                            darkTheme = dark,
                                            onMarkDone = { onMarkDone(task) },
                                            onReschedule = { nextIso -> onReschedule(task, nextIso) },
                                            onEdit = { onEdit(task) },
                                            onRepeatWeekly = { onRepeatWeekly(task) }
                                        )
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    bucketTasks.chunked(rowCols).forEach { pair ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            pair.forEach { task ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    TimelineTaskRow(
                                                        task = task,
                                                        today = today,
                                                        darkTheme = dark,
                                                        onMarkDone = { onMarkDone(task) },
                                                        onReschedule = { nextIso -> onReschedule(task, nextIso) },
                                                        onEdit = { onEdit(task) },
                                                        onRepeatWeekly = { onRepeatWeekly(task) }
                                                    )
                                                }
                                            }
                                            repeat(rowCols - pair.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (completedCount > 0) {
                Text(
                    text = "$completedCount completed task(s) hidden from active follow-up timeline.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineTaskRow(
    task: TaskItem,
    today: String,
    darkTheme: Boolean,
    onMarkDone: () -> Unit,
    onReschedule: (String) -> Unit,
    onEdit: () -> Unit,
    onRepeatWeekly: () -> Unit
) {
    val tokens = LocalGlassTokens.current
    val overdue = TaskDateUtils.isOverdue(task)
    val (chipBg, chipFg) = statusChipColors(task.status, darkTheme)
    val baseDate = TaskDateUtils.normalizeIso(task.followUp).ifEmpty { today }

    Surface(
        shape = RoundedCornerShape(tokens.controlCornerRadius),
        color = if (overdue) {
            (if (darkTheme) OverdueRowDark else OverdueRowLight).copy(alpha = if (tokens.isGlass) 0.88f else 1f)
        } else {
            tokens.controlBg
        },
        border = BorderStroke(1.dp, tokens.borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(shape = RoundedCornerShape(10.dp), color = chipBg) {
                    Text(
                        text = task.status.ifBlank { "–" },
                        color = chipFg,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                if (task.followUp.isNotBlank()) {
                    Text(
                        text = "Follow-up: ${task.followUp}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.weight(1f))
                if (task.priority.isNotBlank()) {
                    Text(
                        text = task.priority,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val metaParts = listOfNotNull(
                task.customer.takeIf { it.isNotBlank() },
                task.project.takeIf { it.isNotBlank() },
                task.ic.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.accent
                )
            }

            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AssistChip(
                    onClick = onMarkDone,
                    label = { Text("Done") },
                    leadingIcon = { Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(15.dp)) }
                )
                AssistChip(
                    onClick = { onReschedule(TaskDateUtils.addDaysIso(baseDate, 1)) },
                    label = { Text("+1d") }
                )
                AssistChip(
                    onClick = { onReschedule(TaskDateUtils.addDaysIso(baseDate, 7)) },
                    label = { Text("+7d") }
                )
                AssistChip(
                    onClick = onRepeatWeekly,
                    label = { Text("Repeat") },
                    leadingIcon = { Icon(Icons.Outlined.Repeat, null, modifier = Modifier.size(15.dp)) }
                )
                AssistChip(
                    onClick = onEdit,
                    label = { Text("Edit") },
                    leadingIcon = { Icon(Icons.Outlined.Edit, null, modifier = Modifier.size(15.dp)) }
                )
            }
        }
    }
}

private fun timelineBucketColors(bucket: TimelineBucket, dark: Boolean): Pair<Color, Color> = when (bucket) {
    TimelineBucket.OVERDUE ->
        if (dark) StatusRedBgDark to StatusRedTextDark else StatusRedBgLight to StatusRedTextLight
    TimelineBucket.TODAY ->
        if (dark) StatusAmberBgDark to StatusAmberTextDark else StatusAmberBgLight to StatusAmberTextLight
    TimelineBucket.NEXT_7_DAYS ->
        if (dark) StatusBlueBgDark to StatusBlueTextDark else StatusBlueBgLight to StatusBlueTextLight
    TimelineBucket.LATER ->
        if (dark) StatusGreenBgDark to StatusGreenTextDark else StatusGreenBgLight to StatusGreenTextLight
    TimelineBucket.UNSCHEDULED ->
        if (dark) StatusGreyBgDark to StatusGreyTextDark else StatusGreyBgLight to StatusGreyTextLight
}
