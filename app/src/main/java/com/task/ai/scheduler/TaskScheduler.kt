package com.task.ai.scheduler

import com.task.ai.data.TaskItem
import com.task.ai.data.TaskStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ScheduleResult(
    val updatedTasks: List<TaskItem>,
    val scheduledCount: Int,
    val unscheduledCount: Int
)

object TaskScheduler {

    private const val BUFFER_MIN = 5
    private const val DEFAULT_FUTURE_START_HOUR = 9
    private const val DAY_END_HOUR = 23

    fun dateKeyForOffset(offsetDays: Int, nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, offsetDays)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun parseDateKeyToCalendar(dateKey: String, fallbackMs: Long = System.currentTimeMillis()): Calendar {
        val cal = Calendar.getInstance().apply { timeInMillis = fallbackMs }
        val parsed = runCatching {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(dateKey)
        }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        return cal
    }

    /**
     * Pure local time-box scheduler (works 100% offline) for a specific dateKey ("yyyy-MM-dd").
     * - Only schedules tasks belonging to `targetDateKey` (tasks for other dates are untouched).
     * - For today, starts at `now` rounded up to 5-min boundary; for future dates, starts at 09:00.
     */
    fun planDay(
        tasks: List<TaskItem>,
        nowMs: Long = System.currentTimeMillis(),
        targetDateKey: String = dateKeyForOffset(0, nowMs)
    ): ScheduleResult {
        val todayKey = dateKeyForOffset(0, nowMs)
        val isToday = targetDateKey == todayKey

        val startCal = if (isToday) {
            Calendar.getInstance().apply {
                timeInMillis = nowMs
                val rem = get(Calendar.MINUTE) % 5
                if (rem != 0) add(Calendar.MINUTE, 5 - rem)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } else {
            parseDateKeyToCalendar(targetDateKey, nowMs).apply {
                set(Calendar.HOUR_OF_DAY, DEFAULT_FUTURE_START_HOUR)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        }
        val startCursor = startCal.timeInMillis

        val dayEndCal = parseDateKeyToCalendar(targetDateKey, nowMs).apply {
            set(Calendar.HOUR_OF_DAY, DAY_END_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayEndMs = maxOf(dayEndCal.timeInMillis, startCursor + 60 * 60_000L)

        fun matchesDate(t: TaskItem): Boolean {
            val k = t.targetDateKey.ifBlank { todayKey }
            return k == targetDateKey && !t.isLongTerm
        }

        val occupied = tasks
            .filter { matchesDate(it) && it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED && it.scheduleLocked && it.scheduledStartAt != null && it.scheduledEndAt != null }
            .map { it.scheduledStartAt!! to it.scheduledEndAt!! }
            .sortedBy { it.first }
            .toMutableList()

        val toSchedule = tasks
            .filter { matchesDate(it) && it.status != TaskStatus.DONE && it.status != TaskStatus.SKIPPED && !it.scheduleLocked }
            .sortedWith(
                compareBy<TaskItem>(
                    { if (it.status == TaskStatus.IN_PROGRESS) 0 else 1 },
                    { it.deadlineAt ?: Long.MAX_VALUE },
                    { it.priority.coerceIn(1, 3) },
                    { it.createdAt }
                )
            )

        val scheduledMap = mutableMapOf<String, Pair<Long?, Long?>>()
        var scheduledCount = 0
        var unscheduledCount = 0
        var cursor = startCursor

        for (task in toSchedule) {
            val durMs = task.estimatedMinutes.coerceIn(5, 180) * 60_000L
            val bufMs = BUFFER_MIN * 60_000L

            var candidateStart = cursor
            var placed = false
            while (candidateStart + durMs <= dayEndMs) {
                val candidateEnd = candidateStart + durMs
                val conflict = occupied.firstOrNull { (s, e) ->
                    candidateStart < e && candidateEnd > s
                }
                if (conflict == null) {
                    occupied.add(candidateStart to candidateEnd)
                    occupied.sortBy { it.first }
                    scheduledMap[task.id] = candidateStart to candidateEnd
                    cursor = candidateEnd + bufMs
                    scheduledCount++
                    placed = true
                    break
                } else {
                    candidateStart = conflict.second + bufMs
                }
            }

            if (!placed) {
                scheduledMap[task.id] = null to null
                unscheduledCount++
            }
        }

        val updated = tasks.map { task ->
            val pair = scheduledMap[task.id]
            if (pair != null) {
                task.copy(scheduledStartAt = pair.first, scheduledEndAt = pair.second)
            } else {
                task
            }
        }.sortedWith(
            compareBy<TaskItem>(
                {
                    when (it.status) {
                        TaskStatus.IN_PROGRESS -> 0
                        TaskStatus.PAUSED -> 1
                        TaskStatus.TODO -> 2
                        TaskStatus.DONE -> 3
                        TaskStatus.SKIPPED -> 4
                    }
                },
                { it.targetDateKey.ifBlank { todayKey } },
                { it.scheduledStartAt ?: Long.MAX_VALUE },
                { it.priority }
            )
        )

        return ScheduleResult(
            updatedTasks = updated,
            scheduledCount = scheduledCount,
            unscheduledCount = unscheduledCount
        )
    }
}
