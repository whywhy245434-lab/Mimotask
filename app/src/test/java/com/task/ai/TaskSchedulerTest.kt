package com.task.ai

import com.task.ai.data.TaskItem
import com.task.ai.data.TaskStatus
import com.task.ai.scheduler.TaskScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TaskSchedulerTest {

    private fun timeAt(hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 28)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun schedulesByPriorityWithBuffersAndRespectsLockedBlocks() {
        val now = timeAt(9, 2) // rounds up to 09:05
        val lockedStart = timeAt(9, 30)
        val lockedEnd = timeAt(10, 0)

        val tLow = TaskItem(id = "low", title = "低优任务", estimatedMinutes = 20, priority = 3, createdAt = 1L)
        val tHigh = TaskItem(id = "high", title = "高优任务", estimatedMinutes = 20, priority = 1, createdAt = 2L)
        val tLocked = TaskItem(
            id = "locked",
            title = "固定会议",
            estimatedMinutes = 30,
            priority = 2,
            scheduledStartAt = lockedStart,
            scheduledEndAt = lockedEnd,
            scheduleLocked = true,
            createdAt = 3L
        )
        val tDone = TaskItem(id = "done", title = "已完成", status = TaskStatus.DONE, createdAt = 4L)

        val res = TaskScheduler.planDay(listOf(tLow, tHigh, tLocked, tDone), nowMs = now)
        assertEquals(2, res.scheduledCount)
        assertEquals(0, res.unscheduledCount)

        val high = res.updatedTasks.first { it.id == "high" }
        val low = res.updatedTasks.first { it.id == "low" }
        val locked = res.updatedTasks.first { it.id == "locked" }

        assertEquals(timeAt(9, 5), high.scheduledStartAt)
        assertEquals(timeAt(9, 25), high.scheduledEndAt)

        // Locked block stays untouched
        assertEquals(lockedStart, locked.scheduledStartAt)
        assertEquals(lockedEnd, locked.scheduledEndAt)

        // Low priority skips locked block + 5 min buffer -> starts at 10:05
        assertEquals(timeAt(10, 5), low.scheduledStartAt)
        assertEquals(timeAt(10, 25), low.scheduledEndAt)
    }

    @Test
    fun marksOverflowTasksAsUnscheduledInsteadOfOverlapping() {
        val now = timeAt(22, 30)
        val t1 = TaskItem(id = "1", title = "任务1", estimatedMinutes = 40, priority = 1, createdAt = 1L)
        val t2 = TaskItem(id = "2", title = "任务2", estimatedMinutes = 40, priority = 2, createdAt = 2L)

        val res = TaskScheduler.planDay(listOf(t1, t2), nowMs = now)
        val scheduled1 = res.updatedTasks.first { it.id == "1" }
        val scheduled2 = res.updatedTasks.first { it.id == "2" }

        assertNotNull(scheduled1.scheduledStartAt)
        assertNull(scheduled2.scheduledStartAt)
        assertTrue(res.unscheduledCount >= 1)
    }

    @Test
    fun schedulesFutureDateStartingAtNineAmWithoutTouchingToday() {
        val now = timeAt(15, 0)
        val todayKey = TaskScheduler.dateKeyForOffset(0, now)
        val tomorrowKey = TaskScheduler.dateKeyForOffset(1, now)

        val todayTask = TaskItem(id = "today", title = "今天任务", targetDateKey = todayKey, estimatedMinutes = 30)
        val tomorrowTask = TaskItem(id = "tomorrow", title = "明天复习", targetDateKey = tomorrowKey, estimatedMinutes = 45)
        val longTermTask = TaskItem(id = "lt", title = "期末总复习", isLongTerm = true, estimatedMinutes = 60)

        val res = TaskScheduler.planDay(
            tasks = listOf(todayTask, tomorrowTask, longTermTask),
            nowMs = now,
            targetDateKey = tomorrowKey
        )

        assertEquals(1, res.scheduledCount)
        val tmr = res.updatedTasks.first { it.id == "tomorrow" }
        val td = res.updatedTasks.first { it.id == "today" }
        val lt = res.updatedTasks.first { it.id == "lt" }

        assertNotNull(tmr.scheduledStartAt)
        assertNull(td.scheduledStartAt)
        assertNull(lt.scheduledStartAt)
    }
}
