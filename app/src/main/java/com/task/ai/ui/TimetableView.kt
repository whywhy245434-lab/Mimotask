package com.task.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.task.ai.data.AppRepository
import com.task.ai.data.TaskItem
import com.task.ai.data.TaskStatus
import com.task.ai.scheduler.TaskScheduler
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private data class BlockColors(
    val fill: Color,
    val accent: Color,
    val text: Color
)

private val WakeUpLightPalette = listOf(
    BlockColors(Color(0xFFFFE4E8), Color(0xFFF25C6E), Color(0xFF7A1C2B)), // 珊瑚粉
    BlockColors(Color(0xFFE0F2FE), Color(0xFF0EA5E9), Color(0xFF0C4A6E)), // 天青蓝
    BlockColors(Color(0xFFD1FAE5), Color(0xFF10B981), Color(0xFF065F46)), // 薄荷绿
    BlockColors(Color(0xFFEDE9FE), Color(0xFF8B5CF6), Color(0xFF4C1D95)), // 薰衣草紫
    BlockColors(Color(0xFFFFEDD5), Color(0xFFF97316), Color(0xFF7C2D12)), // 蜜桃橙
    BlockColors(Color(0xFFFEF3C7), Color(0xFFEAB308), Color(0xFF713F12))  // 柠檬黄
)

private val WakeUpDarkPalette = listOf(
    BlockColors(Color(0xFF3E1C26), Color(0xFFFF7A8A), Color(0xFFFFD9DE)),
    BlockColors(Color(0xFF142E42), Color(0xFF38BDF8), Color(0xFFE0F2FE)),
    BlockColors(Color(0xFF11352B), Color(0xFF34D399), Color(0xFFD1FAE5)),
    BlockColors(Color(0xFF2B2047), Color(0xFFA78BFA), Color(0xFFEDE9FE)),
    BlockColors(Color(0xFF3D2514), Color(0xFFFB923C), Color(0xFFFFEDD5)),
    BlockColors(Color(0xFF3B3012), Color(0xFFFACC15), Color(0xFFFEF3C7))
)

@Composable
fun MultiDayWakeUpTimetable(
    tasks: List<TaskItem>,
    nowMs: Long,
    onAutoPlanAll: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.isDark
    val palette = if (isDark) WakeUpDarkPalette else WakeUpLightPalette
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var selectedTask by remember { mutableStateOf<TaskItem?>(null) }

    val todayKey = remember { TaskScheduler.dateKeyForOffset(0) }
    val days = remember {
        val wdNames = arrayOf("日", "一", "二", "三", "四", "五", "六")
        (0..4).map { offset ->
            val key = TaskScheduler.dateKeyForOffset(offset)
            val cal = TaskScheduler.parseDateKeyToCalendar(key)
            val top = when (offset) {
                0 -> "今天"
                1 -> "明天"
                else -> "周${wdNames[cal.get(Calendar.DAY_OF_WEEK) - 1]}"
            }
            val md = "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)}"
            Triple(key, top, md)
        }
    }

    val startHour = 7
    val endHour = 23
    val hourHeight: Dp = 56.dp
    val totalHeight: Dp = hourHeight * (endHour - startHour)

    fun minutesFromStart(epochMs: Long): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (mins - startHour * 60).toFloat()
    }

    val anyScheduled = remember(tasks, days) {
        val dayKeys = days.map { it.first }.toSet()
        tasks.any { !it.isLongTerm && it.targetDateKey.ifBlank { todayKey } in dayKeys && it.scheduledStartAt != null && it.scheduledEndAt != null }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!anyScheduled) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("近 5 天还没有生成彩色课表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "点下方按钮，自动把近 5 天的待办按时段排进并排课表。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onAutoPlanAll, shape = RoundedCornerShape(50)) {
                        Text("一键排近 5 天课表")
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                    // Top 5-day column headers (Today highlighted!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 36.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        days.forEach { (key, top, md) ->
                            val isTodayCol = key == todayKey
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isTodayCol) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = top,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isTodayCol) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isTodayCol) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = md,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTodayCol) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    // 5-day grid body
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(totalHeight)
                    ) {
                        // Hour lines
                        for (h in startHour until endHour) {
                            val yOffset = hourHeight * (h - startHour)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .offset(y = yOffset),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = "%02d".format(h),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(34.dp)
                                )
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                    thickness = 0.6.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 7.dp)
                                )
                            }
                        }

                        // 5 Day Columns
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 36.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            days.forEach { (dayKey, _, _) ->
                                val isTodayCol = dayKey == todayKey
                                val dayTasks = tasks.filter {
                                    !it.isLongTerm &&
                                        it.targetDateKey.ifBlank { todayKey } == dayKey &&
                                        it.scheduledStartAt != null && it.scheduledEndAt != null
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(totalHeight)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isTodayCol) MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
                                            else Color.Transparent
                                        )
                                ) {
                                    dayTasks.forEach { task ->
                                        val sMin = minutesFromStart(task.scheduledStartAt!!)
                                            .coerceIn(0f, ((endHour - startHour) * 60 - 15).toFloat())
                                        val eMin = minutesFromStart(task.scheduledEndAt!!)
                                            .coerceIn(sMin + 15f, ((endHour - startHour) * 60).toFloat())
                                        val dur = (eMin - sMin).coerceAtLeast(25f)

                                        val topDp = hourHeight * (sMin / 60f)
                                        val blockH = (hourHeight * (dur / 60f)).coerceAtLeast(38.dp)
                                        val colors = palette[abs(task.id.hashCode()) % palette.size]

                                        Surface(
                                            shape = RoundedCornerShape(9.dp),
                                            color = colors.fill.copy(alpha = if (task.completed) 0.5f else 1f),
                                            border = BorderStroke(
                                                if (task.status == TaskStatus.IN_PROGRESS) 1.5.dp else 0.7.dp,
                                                colors.accent.copy(alpha = if (task.status == TaskStatus.IN_PROGRESS) 1f else 0.55f)
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .offset(y = topDp)
                                                .height(blockH)
                                                .clip(RoundedCornerShape(9.dp))
                                                .clickable { selectedTask = task }
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = task.title,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.text,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                                                )
                                                if (blockH >= 48.dp) {
                                                    Text(
                                                        text = timeFmt.format(Date(task.scheduledStartAt)),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.accent,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Live red/primary line ONLY inside Today column
                                    if (isTodayCol) {
                                        val nowMin = minutesFromStart(nowMs)
                                        if (nowMin in 0f..((endHour - startHour) * 60).toFloat()) {
                                            val nowY = hourHeight * (nowMin / 60f)
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .offset(y = nowY)
                                                    .height(2.dp)
                                                    .background(MaterialTheme.colorScheme.primary)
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

    selectedTask?.let { task ->
        TaskBlockActionDialog(
            task = task,
            timeFmt = timeFmt,
            onDismiss = { selectedTask = null }
        )
    }
}

@Composable
private fun TaskBlockActionDialog(
    task: TaskItem,
    timeFmt: SimpleDateFormat,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(task.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val slot = if (task.scheduledStartAt != null && task.scheduledEndAt != null) {
                    "${timeFmt.format(Date(task.scheduledStartAt))} – ${timeFmt.format(Date(task.scheduledEndAt))}"
                } else "未排入时段"
                Text("日期：${task.targetDateKey.ifBlank { "今天" }} · 时段：$slot")
                Text("状态：${task.status.label} · 预计 ${task.estimatedMinutes}m · +${task.points} 分")
                if (task.note.isNotBlank()) {
                    Text("备注：${task.note}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (task.status == TaskStatus.IN_PROGRESS) {
                        OutlinedButton(onClick = {
                            AppRepository.pauseTask(task.id)
                            onDismiss()
                        }) { Text("暂停") }
                    } else if (!task.completed) {
                        Button(onClick = {
                            AppRepository.startTask(task.id)
                            onDismiss()
                        }) { Text("开始专注") }
                    }
                    OutlinedButton(onClick = {
                        AppRepository.toggleTask(task.id)
                        onDismiss()
                    }) { Text(if (task.completed) "撤销完成" else "标记完成") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        AppRepository.extendTaskEstimate(task.id, 15)
                        onDismiss()
                    }) { Text("+15m 顺延") }
                    OutlinedButton(onClick = {
                        AppRepository.toggleScheduleLock(task.id)
                        onDismiss()
                    }) { Text(if (task.scheduleLocked) "解锁时段" else "锁定时段") }
                }
                OutlinedButton(
                    onClick = {
                        val nextDay = TaskScheduler.dateKeyForOffset(1)
                        AppRepository.assignTaskToDate(task.id, nextDay)
                        onDismiss()
                    }
                ) { Text("挪到明天") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
        dismissButton = {
            TextButton(onClick = {
                AppRepository.deleteTask(task.id)
                onDismiss()
            }) { Text("删除", color = MaterialTheme.colorScheme.error) }
        }
    )
}

@Composable
fun WakeUpTimetableView(
    tasks: List<TaskItem>,
    nowMs: Long,
    isToday: Boolean = true,
    dateLabel: String = "今天",
    onAutoPlan: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.isDark
    val palette = if (isDark) WakeUpDarkPalette else WakeUpLightPalette
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    var selectedTask by remember { mutableStateOf<TaskItem?>(null) }

    val startHour = 7
    val endHour = 23
    val hourHeight: Dp = 66.dp
    val totalHeight: Dp = hourHeight * (endHour - startHour)

    val scheduledTasks = remember(tasks) {
        tasks.filter { it.scheduledStartAt != null && it.scheduledEndAt != null }
            .sortedBy { it.scheduledStartAt }
    }
    val unscheduledTasks = remember(tasks) {
        tasks.filter {
            (it.scheduledStartAt == null || it.scheduledEndAt == null) &&
                it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED
        }
    }

    fun minutesFromStart(epochMs: Long): Float {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val mins = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return (mins - startHour * 60).toFloat()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (scheduledTasks.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${dateLabel}还没有生成彩色课表",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "点一下「一键排表」，${dateLabel}的待办会自动变成像 WakeUp 一样的马卡龙时间块。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onAutoPlan, shape = RoundedCornerShape(50)) {
                        Text("一键生成${dateLabel}课表")
                    }
                }
            }
        } else {
            // WakeUp-style Timetable Grid Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 14.dp)
                        .height(totalHeight)
                ) {
                    // 1. Hourly grid lines & time labels
                    for (h in startHour until endHour) {
                        val yOffset = hourHeight * (h - startHour)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .offset(y = yOffset),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "%02d:00".format(h),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(44.dp)
                            )
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                thickness = 0.8.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(top = 7.dp)
                            )
                        }
                    }

                    // 2. Proportional Pastel Task Blocks
                    scheduledTasks.forEach { task ->
                        val startMin = minutesFromStart(task.scheduledStartAt!!)
                            .coerceIn(0f, ((endHour - startHour) * 60 - 15).toFloat())
                        val endMin = minutesFromStart(task.scheduledEndAt!!)
                            .coerceIn(startMin + 15f, ((endHour - startHour) * 60).toFloat())
                        val durationMin = (endMin - startMin).coerceAtLeast(20f)

                        val topDp = hourHeight * (startMin / 60f)
                        val blockHeightDp = (hourHeight * (durationMin / 60f)).coerceAtLeast(46.dp)

                        val colorIdx = abs(task.id.hashCode()) % palette.size
                        val colors = palette[colorIdx]
                        val slotRange = "${timeFmt.format(Date(task.scheduledStartAt))}–${timeFmt.format(Date(task.scheduledEndAt))}"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.fill.copy(alpha = if (task.completed) 0.55f else 1f),
                            border = BorderStroke(
                                width = if (task.status == TaskStatus.IN_PROGRESS) 2.dp else 1.dp,
                                color = colors.accent.copy(alpha = if (task.status == TaskStatus.IN_PROGRESS) 1f else 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 48.dp, end = 4.dp)
                                .offset(y = topDp)
                                .height(blockHeightDp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedTask = task }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth()) {
                                // Left WakeUp accent stripe
                                Box(
                                    modifier = Modifier
                                        .width(5.dp)
                                        .height(blockHeightDp)
                                        .background(colors.accent)
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.text,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None,
                                            modifier = Modifier.weight(1f)
                                        )
                                        val tag = when {
                                            task.status == TaskStatus.IN_PROGRESS -> "🔥专注"
                                            task.completed -> "✓完成"
                                            task.scheduleLocked -> "🔒锁定"
                                            else -> "${task.priorityLabel}优"
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.accent
                                        )
                                    }
                                    Text(
                                        text = "$slotRange · ${task.estimatedMinutes}m" +
                                            if (task.actualSeconds > 0) "（已专注${task.actualSeconds / 60}m）" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.text.copy(alpha = 0.8f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 3. Live Current Time Line (only shown on today's timetable)
                    val nowMin = minutesFromStart(nowMs)
                    if (isToday && nowMin in 0f..((endHour - startHour) * 60).toFloat()) {
                        val nowY = hourHeight * (nowMin / 60f)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 42.dp)
                                .offset(y = nowY - 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(2.dp)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }

        // Unscheduled tasks tray
        if (unscheduledTasks.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "待排入课表（${unscheduledTasks.size} 项）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(onClick = onAutoPlan) { Text("自动排入") }
                    }
                    unscheduledTasks.forEach { t ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedTask = t }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(t.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Text(
                                    text = "${t.priorityLabel}优 · ${t.estimatedMinutes}m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedTask?.let { task ->
        AlertDialog(
            onDismissRequest = { selectedTask = null },
            title = { Text(task.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val slot = if (task.scheduledStartAt != null && task.scheduledEndAt != null) {
                        "${timeFmt.format(Date(task.scheduledStartAt))} – ${timeFmt.format(Date(task.scheduledEndAt))}"
                    } else "未排入时段"
                    Text("时段：$slot · 预计 ${task.estimatedMinutes} 分钟")
                    Text("状态：${task.status.label} · 已专注 ${task.actualSeconds / 60} 分钟 · +${task.points} 分")
                    if (task.note.isNotBlank()) {
                        Text("备注：${task.note}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (task.status == TaskStatus.IN_PROGRESS) {
                            OutlinedButton(onClick = {
                                AppRepository.pauseTask(task.id)
                                selectedTask = null
                            }) { Text("暂停") }
                        } else if (!task.completed) {
                            Button(onClick = {
                                AppRepository.startTask(task.id)
                                selectedTask = null
                            }) { Text("开始专注") }
                        }
                        OutlinedButton(onClick = {
                            AppRepository.toggleTask(task.id)
                            selectedTask = null
                        }) { Text(if (task.completed) "撤销完成" else "标记完成") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            AppRepository.extendTaskEstimate(task.id, 15)
                            selectedTask = null
                        }) { Text("+15m 顺延") }
                        OutlinedButton(onClick = {
                            AppRepository.toggleScheduleLock(task.id)
                            selectedTask = null
                        }) { Text(if (task.scheduleLocked) "解锁时段" else "锁定时段") }
                    }
                    OutlinedButton(
                        onClick = {
                            val nextDay = TaskScheduler.dateKeyForOffset(1)
                            AppRepository.assignTaskToDate(task.id, nextDay)
                            selectedTask = null
                        }
                    ) { Text("挪到明天") }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedTask = null }) { Text("关闭") }
            },
            dismissButton = {
                TextButton(onClick = {
                    AppRepository.deleteTask(task.id)
                    selectedTask = null
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}
