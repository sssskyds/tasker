package com.example.ui.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TaskDateUtils
import com.example.model.TaskItem
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalGlassTokens
import com.example.ui.theme.OverdueRowDark
import com.example.ui.theme.OverdueRowLight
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
import com.example.util.RichTextMarkdown

@Composable
fun statusChipColors(status: String, dark: Boolean): Pair<Color, Color> {
    val norm = status.lowercase()
    return when {
        "done" in norm || "complete" in norm || "finish" in norm ->
            if (dark) StatusGreenBgDark to StatusGreenTextDark else StatusGreenBgLight to StatusGreenTextLight
        "progress" in norm || "ongoing" in norm || "doing" in norm ->
            if (dark) StatusAmberBgDark to StatusAmberTextDark else StatusAmberBgLight to StatusAmberTextLight
        "block" in norm ->
            if (dark) StatusRedBgDark to StatusRedTextDark else StatusRedBgLight to StatusRedTextLight
        "plan" in norm ->
            if (dark) StatusBlueBgDark to StatusBlueTextDark else StatusBlueBgLight to StatusBlueTextLight
        else ->
            if (dark) StatusGreyBgDark to StatusGreyTextDark else StatusGreyBgLight to StatusGreyTextLight
    }
}

@Composable
fun KpiCard(
    label: String,
    value: String,
    isWarning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val dotColor = if (isWarning) MaterialTheme.colorScheme.error else tokens.accent
    GlassSurfaceCard(
        modifier = modifier,
        shape = RoundedCornerShape(if (tokens.isCompact) 18.dp else 22.dp),
        overrideColor = if (isWarning) {
            if (tokens.isDark) StatusRedBgDark.copy(alpha = 0.65f) else StatusRedBgLight.copy(alpha = 0.78f)
        } else {
            null
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (tokens.isCompact) 10.dp else 13.dp,
                    vertical = if (tokens.isCompact) 7.dp else 9.dp
                ),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = if (isWarning) 0.95f else 0.75f))
                )
                Text(
                    text = label.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (tokens.isCompact) 9.sp else 9.5.sp,
                        letterSpacing = 0.55.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = if (tokens.isCompact) 17.sp else 20.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TaskItemCard(
    task: TaskItem,
    isSelected: Boolean,
    darkTheme: Boolean,
    statuses: List<String>,
    onToggleSelect: () -> Unit,
    onQuickStatusChange: (String) -> Unit,
    onEdit: () -> Unit,
    onRepeatWeekly: () -> Unit,
    onDeleteToTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val overdue = TaskDateUtils.isOverdue(task)
    val cardBg = when {
        overdue -> if (darkTheme) OverdueRowDark.copy(alpha = if (tokens.isGlass) 0.72f else 1f) else OverdueRowLight.copy(alpha = if (tokens.isGlass) 0.85f else 1f)
        else -> tokens.surfaceBg
    }
    val (chipBg, chipFg) = statusChipColors(task.status, darkTheme)
    var statusMenuExpanded by remember { mutableStateOf(false) }

    val descAnnotated = remember(task.description, darkTheme) {
        RichTextMarkdown.toAnnotatedString(
            source = task.description,
            linkColor = if (darkTheme) StatusBlueTextDark else StatusBlueTextLight,
            codeBackground = if (darkTheme) Color(0xFF334155) else Color(0xFFEEF2F7),
            monoFamily = JetBrainsMonoFamily
        )
    }
    val delivAnnotated = remember(task.deliverables, darkTheme) {
        RichTextMarkdown.toAnnotatedString(
            source = task.deliverables,
            linkColor = if (darkTheme) StatusBlueTextDark else StatusBlueTextLight,
            codeBackground = if (darkTheme) Color(0xFF334155) else Color(0xFFEEF2F7),
            monoFamily = JetBrainsMonoFamily
        )
    }

    GlassSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_item_card_${task.id}")
            .clip(RoundedCornerShape(tokens.cardCornerRadius))
            .clickable(onClick = onEdit),
        selected = isSelected,
        overrideColor = cardBg
    ) {
        Column(
            modifier = Modifier.padding(tokens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(if (tokens.isCompact) 6.dp else 8.dp)
        ) {
            // Top row: selection checkbox, Date, Status dropdown pill, Priority badge, quick actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onToggleSelect,
                    modifier = Modifier
                        .size(if (tokens.isCompact) 34.dp else 38.dp)
                        .testTag("task_select_${task.id}")
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                        contentDescription = if (isSelected) "Deselect task" else "Select task",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Status chip with inline quick switcher
                Box {
                    Surface(
                        color = chipBg,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { statusMenuExpanded = true }
                    ) {
                        Text(
                            text = task.status.ifBlank { "–" },
                            color = chipFg,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = statusMenuExpanded,
                        onDismissRequest = { statusMenuExpanded = false }
                    ) {
                        val options = (listOf(task.status).filter { it.isNotBlank() } + statuses).distinct()
                        options.forEach { st ->
                            DropdownMenuItem(
                                text = { Text(st) },
                                onClick = {
                                    statusMenuExpanded = false
                                    onQuickStatusChange(st)
                                }
                            )
                        }
                    }
                }

                if (task.priority.isNotBlank()) {
                    val prioColor = when {
                        task.priority.equals("High", ignoreCase = true) ->
                            if (darkTheme) StatusRedTextDark else StatusRedTextLight
                        task.priority.equals("Low", ignoreCase = true) ->
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else -> if (darkTheme) StatusAmberTextDark else StatusAmberTextLight
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = task.priority,
                            style = MaterialTheme.typography.labelSmall,
                            color = prioColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(Modifier.weight(1f))

                if (task.date.isNotBlank()) {
                    Text(
                        text = task.date,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Metadata line: Customer · Project · IC/Device
            val metaParts = listOfNotNull(
                task.customer.takeIf { it.isNotBlank() },
                task.project.takeIf { it.isNotBlank() },
                task.ic.takeIf { it.isNotBlank() }
            )
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString("  •  "),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Description (rich text with clickable links)
            if (task.description.isNotBlank()) {
                Text(
                    text = descAnnotated,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = "Tap to add description…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Deliverables
            if (task.deliverables.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "Deliverables",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = delivAnnotated,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Bottom row: Follow-up date & row actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.followUp.isNotBlank()) {
                        Icon(
                            imageVector = Icons.Outlined.Event,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (overdue) "Due ${task.followUp} (Overdue)" else "Follow-up ${task.followUp}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (overdue) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "Edit task",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onRepeatWeekly,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Repeat,
                        contentDescription = "Complete and repeat weekly",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onDeleteToTrash,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Move task to trash",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
