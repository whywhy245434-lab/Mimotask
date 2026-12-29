package com.task.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.task.ai.ai.OpenAiClient
import com.task.ai.data.AppRepository
import com.task.ai.data.AppStateSnapshot
import com.task.ai.data.GuardRuntimeState
import com.task.ai.data.MicroActivity
import com.task.ai.data.TaskItem
import com.task.ai.data.TaskStatus
import com.task.ai.guard.GuardEngine
import com.task.ai.scheduler.TaskScheduler
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TasksScreen(
    snapshot: AppStateSnapshot,
    runtime: GuardRuntimeState
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var recommendations by remember { mutableStateOf<List<MicroActivity>>(emptyList()) }
    var loadingAi by remember { mutableStateOf(false) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var scheduleHint by remember { mutableStateOf("") }
    // 0 = 近5天多日课表, 1 = 单日课表, 2 = 清单
    var viewMode by remember { mutableStateOf(0) }

    val todayKey = remember { TaskScheduler.dateKeyForOffset(0) }
    val tomorrowKey = remember { TaskScheduler.dateKeyForOffset(1) }
    // null means "长期规划" (long-term & all future tasks)
    var selectedDateKey by remember { mutableStateOf<String?>(todayKey) }

    val weekDays = remember {
        val wdNames = arrayOf("日", "一", "二", "三", "四", "五", "六")
        (0..6).map { offset ->
            val key = TaskScheduler.dateKeyForOffset(offset)
            val cal = TaskScheduler.parseDateKeyToCalendar(key)
            val label = when (offset) {
                0 -> "今"
                1 -> "明"
                else -> "周${wdNames[cal.get(Calendar.DAY_OF_WEEK) - 1]}"
            }
            val md = "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)}"
            Triple(key, label, md)
        }
    }

    val filteredTasks = remember(snapshot.tasks, selectedDateKey) {
        if (selectedDateKey == null) {
            snapshot.tasks.filter {
                it.isLongTerm || it.targetDateKey.ifBlank { todayKey } > todayKey
            }.sortedWith(
                compareBy<TaskItem>(
                    { if (it.isLongTerm) 0 else 1 },
                    { it.targetDateKey.ifBlank { todayKey } },
                    { it.priority }
                )
            )
        } else {
            snapshot.tasks.filter {
                !it.isLongTerm && it.targetDateKey.ifBlank { todayKey } == selectedDateKey
            }
        }
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val activeTask = snapshot.tasks.firstOrNull { it.status == TaskStatus.IN_PROGRESS }
    var liveNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeTask?.id) {
        while (activeTask != null) {
            liveNowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val startOfTodayMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val todayDoneCount = snapshot.tasks.count {
        it.status == TaskStatus.DONE && (it.completedAt ?: 0L) >= startOfTodayMs
    }
    val pendingCount = snapshot.tasks.count { it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED }
    val todayTotalPlan = todayDoneCount + pendingCount
    val todayRate = if (todayTotalPlan > 0) todayDoneCount.toFloat() / todayTotalPlan.toFloat() else 0f
    val totalFocusMinutes = snapshot.tasks.sumOf { t ->
        val extra = if (t.status == TaskStatus.IN_PROGRESS && t.startedAt != null) {
            ((liveNowMs - t.startedAt) / 1000L).toInt().coerceAtLeast(0)
        } else 0
        t.actualSeconds + extra
    } / 60

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // Hero Card: Discipline Score & Today Stats
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(LocalTaskStyleTokens.current.cardCornerRadius))
                    .background(LocalTaskStyleTokens.current.heroGradient)
                    .padding(20.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "今日自律分 · 专注 ${totalFocusMinutes}m",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            Text(
                                text = "${snapshot.disciplineScore}",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }

                        Button(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (runtime.monitoringEnabled) {
                                    GuardEngine.stopGuard()
                                } else {
                                    GuardEngine.startGuard()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (runtime.monitoringEnabled) Color(0x33000000) else Color.White,
                                contentColor = if (runtime.monitoringEnabled) Color.White else Color(0xFF20242B)
                            ),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = if (runtime.monitoringEnabled) "暂停守护" else "开启守护",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { todayRate },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "${runtime.statusText} · 今日完成 $todayDoneCount / $todayTotalPlan (${(todayRate * 100).toInt()}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }
        }

        // Active Focus Banner (when a task is IN_PROGRESS)
        if (activeTask != null) {
            item(key = "active_focus") {
                val runningSec = activeTask.actualSeconds +
                    (activeTask.startedAt?.let { ((liveNowMs - it) / 1000L).toInt().coerceAtLeast(0) } ?: 0)
                val mm = runningSec / 60
                val ss = runningSec % 60
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "🔥 正在专注 · ${activeTask.title}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "已专注 %02d:%02d / 预计 %d 分钟".format(mm, ss, activeTask.estimatedMinutes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    AppRepository.completeTask(activeTask.id)
                                },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) { Text("完成") }
                            OutlinedButton(
                                onClick = { AppRepository.pauseTask(activeTask.id) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("暂停") }
                            OutlinedButton(
                                onClick = { AppRepository.extendTaskEstimate(activeTask.id, 15) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("+15m") }
                        }
                    }
                }
            }
        }

        // AI Micro-Activity Recommendations
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MIMO 微活动推荐",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "结合当前时段与待办生成低阻力行动",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            enabled = !loadingAi,
                            onClick = {
                                loadingAi = true
                                aiError = null
                                scope.launch {
                                    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                                    val res = OpenAiClient.recommendMicroActivities(
                                        config = snapshot.aiConfig,
                                        tasks = snapshot.tasks,
                                        hourOfDay = hour,
                                        disciplineScore = snapshot.disciplineScore
                                    )
                                    loadingAi = false
                                    res.onSuccess { recommendations = it }
                                        .onFailure { aiError = it.message ?: "推荐失败" }
                                }
                            }
                        ) {
                            if (loadingAi) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(16.dp).width(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("获取推荐")
                            }
                        }
                    }

                    aiError?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (recommendations.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        recommendations.forEach { act ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${act.title}（${act.durationMinutes}m）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = act.reason,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            AppRepository.addTask(
                                                title = act.title,
                                                note = "MIMO 推荐 · ${act.reason}",
                                                points = 5,
                                                fromAi = true,
                                                estimatedMinutes = act.durationMinutes,
                                                priority = 2
                                            )
                                        }
                                    ) {
                                        Text("加入")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7-Day Date Strip + Long-Term Plans Selector
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(weekDays) { (key, dayLabel, md) ->
                    val selected = selectedDateKey == key
                    val hasTask = snapshot.tasks.any {
                        !it.isLongTerm && it.targetDateKey.ifBlank { todayKey } == key && !it.completed
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedDateKey = key }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = md,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            !hasTask -> Color.Transparent
                                            selected -> MaterialTheme.colorScheme.onPrimary
                                            else -> MaterialTheme.colorScheme.primary
                                        }
                                    )
                            )
                        }
                    }
                }

                item(key = "long_term_tab") {
                    val selected = selectedDateKey == null
                    val ltCount = snapshot.tasks.count {
                        (it.isLongTerm || it.targetDateKey.ifBlank { todayKey } > todayKey) && !it.completed
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.8.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedDateKey = null }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "长期",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${ltCount}项",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(3.dp))
                            Box(modifier = Modifier.size(5.dp))
                        }
                    }
                }
            }
        }

        // Today Timetable / List Header + View Switcher + One-Tap Local Scheduler
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedDateKey != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        FilterChip(
                            selected = viewMode == 0,
                            onClick = { viewMode = 0 },
                            label = { Text("5天课表") }
                        )
                        FilterChip(
                            selected = viewMode == 1,
                            onClick = { viewMode = 1 },
                            label = { Text("单日") }
                        )
                        FilterChip(
                            selected = viewMode == 2,
                            onClick = { viewMode = 2 },
                            label = { Text("清单") }
                        )
                    }
                } else {
                    Text(
                        text = "长期目标与未来日程",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedDateKey != null) {
                        OutlinedButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (viewMode == 0) {
                                    var total = 0
                                    for (off in 0..4) {
                                        total += AppRepository.planTodaySchedule(TaskScheduler.dateKeyForOffset(off)).scheduledCount
                                    }
                                    scheduleHint = "已自动排好近 5 天课表（共 $total 项）"
                                } else {
                                    val target = selectedDateKey ?: todayKey
                                    val res = AppRepository.planTodaySchedule(target)
                                    scheduleHint = "${target.substring(5)} 已排入 ${res.scheduledCount} 项（含 5m 缓冲）" +
                                        if (res.unscheduledCount > 0) "，${res.unscheduledCount} 项待安排" else ""
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text("排表") }
                    }

                    FilledTonalButton(
                        onClick = { showAddDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(Modifier.width(2.dp))
                        Text("新建")
                    }
                }
            }
            if (scheduleHint.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = scheduleHint,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (selectedDateKey != null && viewMode == 0) {
            item(key = "multi_day_wakeup") {
                MultiDayWakeUpTimetable(
                    tasks = snapshot.tasks,
                    nowMs = liveNowMs,
                    onAutoPlanAll = {
                        var total = 0
                        for (off in 0..4) {
                            total += AppRepository.planTodaySchedule(TaskScheduler.dateKeyForOffset(off)).scheduledCount
                        }
                        scheduleHint = "已自动排好近 5 天课表（共 $total 项）"
                    }
                )
            }
        } else if (selectedDateKey != null && viewMode == 1) {
            item(key = "wakeup_timetable_${selectedDateKey}") {
                val curKey = selectedDateKey ?: todayKey
                val label = when (curKey) {
                    todayKey -> "今天"
                    tomorrowKey -> "明天"
                    else -> curKey.substring(5)
                }
                WakeUpTimetableView(
                    tasks = filteredTasks,
                    nowMs = liveNowMs,
                    isToday = curKey == todayKey,
                    dateLabel = label,
                    onAutoPlan = {
                        val res = AppRepository.planTodaySchedule(curKey)
                        scheduleHint = "${curKey.substring(5)} 已排入 ${res.scheduledCount} 项（含 5m 缓冲）" +
                            if (res.unscheduledCount > 0) "，${res.unscheduledCount} 项待安排" else ""
                    }
                )
            }
        } else if (filteredTasks.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (selectedDateKey == null) {
                            "还没有长期目标或未来日程。点右上角「新建」或直接对 MIMO 说“明天上午 9 点复习高数”吧。"
                        } else {
                            "这一天还没有安排任务，点「新建」或对 MIMO 说一句就能安排。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(filteredTasks, key = { it.id }) { task ->
                TaskRow(
                    task = task,
                    timeFmt = timeFmt,
                    showDateBadge = selectedDateKey == null,
                    todayKey = todayKey,
                    tomorrowKey = tomorrowKey
                )
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        AddTaskDialog(
            defaultDateKey = selectedDateKey ?: todayKey,
            defaultLongTerm = selectedDateKey == null,
            onDismiss = { showAddDialog = false },
            onAdd = { title, note, points, estMin, prio, dateKey, isLongTerm ->
                AppRepository.addTask(
                    title = title,
                    note = note,
                    points = points,
                    estimatedMinutes = estMin,
                    priority = prio,
                    targetDateKey = dateKey,
                    isLongTerm = isLongTerm
                )
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun TaskRow(
    task: TaskItem,
    timeFmt: SimpleDateFormat,
    showDateBadge: Boolean = false,
    todayKey: String = "",
    tomorrowKey: String = ""
) {
    val haptics = LocalHapticFeedback.current
    val slotText = if (task.scheduledStartAt != null && task.scheduledEndAt != null) {
        "${timeFmt.format(Date(task.scheduledStartAt))}–${timeFmt.format(Date(task.scheduledEndAt))}"
    } else if (task.isLongTerm) {
        "长期目标"
    } else {
        "未排时段"
    }
    val datePrefix = if (showDateBadge && !task.isLongTerm && task.targetDateKey.isNotBlank()) {
        "${task.targetDateKey.substring(5)} · "
    } else ""

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            0.8.dp,
            if (task.status == TaskStatus.IN_PROGRESS) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = task.completed,
                    onCheckedChange = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        AppRepository.toggleTask(task.id)
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (task.completed) TextDecoration.LineThrough else TextDecoration.None
                    )
                    if (task.note.isNotBlank()) {
                        Text(
                            text = task.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "$datePrefix$slotText · ${task.priorityLabel}优 · 预计${task.estimatedMinutes}m" +
                            (if (task.actualSeconds > 0) " · 已专注${task.actualSeconds / 60}m" else "") +
                            " · +${task.points}分",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { AppRepository.deleteTask(task.id) }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除")
                }
            }

            if (task.status != TaskStatus.DONE && task.status != TaskStatus.SKIPPED) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 48.dp, top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (task.isLongTerm && todayKey.isNotBlank()) {
                        FilledTonalButton(
                            onClick = { AppRepository.assignTaskToDate(task.id, todayKey) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("排到今天", style = MaterialTheme.typography.labelMedium) }
                        OutlinedButton(
                            onClick = { AppRepository.assignTaskToDate(task.id, tomorrowKey) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("排到明天", style = MaterialTheme.typography.labelMedium) }
                    } else {
                        if (task.status == TaskStatus.IN_PROGRESS) {
                            FilledTonalButton(
                                onClick = { AppRepository.pauseTask(task.id) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("暂停", style = MaterialTheme.typography.labelMedium) }
                        } else {
                            FilledTonalButton(
                                onClick = { AppRepository.startTask(task.id) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("开始专注", style = MaterialTheme.typography.labelMedium) }
                        }
                        OutlinedButton(
                            onClick = { AppRepository.extendTaskEstimate(task.id, 15) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) { Text("+15m顺延", style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddTaskDialog(
    defaultDateKey: String,
    defaultLongTerm: Boolean,
    onDismiss: () -> Unit,
    onAdd: (String, String, Int, Int, Int, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var estStr by remember { mutableStateOf("25") }
    var pointsStr by remember { mutableStateOf("5") }
    var priority by remember { mutableStateOf(2) }
    var selectedDate by remember { mutableStateOf(defaultDateKey) }
    var isLongTerm by remember { mutableStateOf(defaultLongTerm) }

    val dateOptions = remember {
        listOf(
            "今天" to TaskScheduler.dateKeyForOffset(0),
            "明天" to TaskScheduler.dateKeyForOffset(1),
            "后天" to TaskScheduler.dateKeyForOffset(2),
            "3天后" to TaskScheduler.dateKeyForOffset(3)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建任务 / 长期规划") },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("任务名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(dateOptions) { (label, key) ->
                        FilterChip(
                            selected = !isLongTerm && selectedDate == key,
                            onClick = {
                                isLongTerm = false
                                selectedDate = key
                            },
                            label = { Text(label) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = isLongTerm,
                            onClick = { isLongTerm = true },
                            label = { Text("长期目标") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = estStr,
                        onValueChange = { estStr = it.filter(Char::isDigit) },
                        label = { Text("预计耗时(分)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = pointsStr,
                        onValueChange = { pointsStr = it.filter(Char::isDigit) },
                        label = { Text("奖励自律分") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "高优先级", 2 to "中", 3 to "低").forEach { (p, label) ->
                        FilterChip(
                            selected = priority == p,
                            onClick = { priority = p },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = title.isNotBlank(),
                onClick = {
                    val pts = pointsStr.toIntOrNull()?.coerceIn(1, 30) ?: 5
                    val est = estStr.toIntOrNull()?.coerceIn(5, 240) ?: 25
                    onAdd(title, note, pts, est, priority, selectedDate, isLongTerm)
                }
            ) { Text("添加") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
