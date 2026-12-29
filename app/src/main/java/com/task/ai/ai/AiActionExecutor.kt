package com.task.ai.ai

import com.task.ai.data.AppRepository
import com.task.ai.data.AppRule
import com.task.ai.data.AppUiStyle
import com.task.ai.guard.GuardEngine
import com.task.ai.scheduler.TaskScheduler
import org.json.JSONObject
import java.util.Calendar

data class ActionExecutionSummary(
    val receipts: List<String>,
    val relatedTaskIds: List<String>
)

object AiActionExecutor {

    private fun parseDateHm(dateKey: String, hm: String): Long? {
        val parts = hm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return TaskScheduler.parseDateKeyToCalendar(dateKey).apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun resolveTargetDateKey(act: JSONObject): String {
        val explicit = act.optString("targetDate", "").trim()
        if (explicit.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return explicit
        if (act.has("dateOffsetDays")) {
            val offset = act.optInt("dateOffsetDays", 0).coerceIn(-7, 365)
            return TaskScheduler.dateKeyForOffset(offset)
        }
        return TaskScheduler.dateKeyForOffset(0)
    }

    fun executeAll(actions: List<JSONObject>): List<String> =
        executeAllDetailed(actions).receipts

    fun executeAllDetailed(actions: List<JSONObject>): ActionExecutionSummary {
        val receipts = mutableListOf<String>()
        val relatedTaskIds = linkedSetOf<String>()
        for (act in actions) {
            when (act.optString("type")) {
                "add_task" -> {
                    val title = act.optString("title").trim()
                    if (title.isNotBlank()) {
                        val note = act.optString("note", "").trim()
                        val pts = act.optInt("points", 5).coerceIn(1, 30)
                        val est = act.optInt("estimatedMinutes", 25).coerceIn(5, 240)
                        val prio = act.optInt("priority", 2).coerceIn(1, 3)
                        val isLongTerm = act.optBoolean("isLongTerm", false)
                        val targetDate = resolveTargetDateKey(act)
                        val startStr = act.optString("startTime", "").trim()
                        val endStr = act.optString("endTime", "").trim()
                        val startMs = if (!isLongTerm && startStr.isNotEmpty()) parseDateHm(targetDate, startStr) else null
                        val endMs = when {
                            !isLongTerm && endStr.isNotEmpty() -> parseDateHm(targetDate, endStr)
                            startMs != null -> startMs + est * 60_000L
                            else -> null
                        }
                        val locked = act.optBoolean("scheduleLocked", startMs != null)
                        val createdId = AppRepository.addTask(
                            title = title,
                            note = note,
                            points = pts,
                            fromAi = true,
                            estimatedMinutes = est,
                            priority = prio,
                            scheduledStartAt = startMs,
                            scheduledEndAt = endMs,
                            scheduleLocked = locked,
                            targetDateKey = targetDate,
                            isLongTerm = isLongTerm
                        )
                        if (createdId != null) relatedTaskIds.add(createdId)
                        val dateLabel = if (isLongTerm) "长期目标" else targetDate.substring(5)
                        val timeTag = if (startStr.isNotEmpty()) " $startStr${if (endStr.isNotEmpty()) "-$endStr" else ""}" else ""
                        receipts.add("✓ [$dateLabel] $title$timeTag")
                    }
                }

                "complete_task" -> {
                    val q = act.optString("titleQuery").trim()
                    if (q.isNotBlank()) {
                        val matched = AppRepository.completeTaskByTitle(q)
                        if (matched != null) {
                            AppRepository.state.value.tasks.firstOrNull { it.title == matched }?.id?.let { relatedTaskIds.add(it) }
                            receipts.add("✓ 已完成任务：$matched")
                        }
                    }
                }

                "delete_task" -> {
                    val q = act.optString("titleQuery").trim()
                    if (q.isNotBlank()) {
                        val matched = AppRepository.deleteTaskByTitle(q)
                        if (matched != null) {
                            receipts.add("✓ 已删除任务：$matched")
                        }
                    }
                }

                "update_rule" -> {
                    val appName = act.optString("appName").trim()
                    val pkgFromAi = act.optString("packageName").trim()
                    if (appName.isBlank() && pkgFromAi.isBlank()) continue
                    val existing = AppRepository.state.value.rules.firstOrNull {
                        (appName.isNotBlank() && it.appName.contains(appName, ignoreCase = true)) ||
                            (pkgFromAi.isNotEmpty() && it.packageName.equals(pkgFromAi, ignoreCase = true)) ||
                            (appName.isNotBlank() && it.packageName.equals(appName, ignoreCase = true))
                    }
                    val targetPkg = existing?.packageName ?: pkgFromAi.ifBlank {
                        when {
                            appName.equals("QQ", ignoreCase = true) -> "com.tencent.mobileqq"
                            appName.contains("微信") -> "com.tencent.mm"
                            appName.contains("贴吧") -> "com.baidu.tieba"
                            appName.contains("知乎") -> "com.zhihu.android"
                            else -> ""
                        }
                    }
                    if (existing != null) {
                        val cMin = if (act.has("checkIntervalMinMin")) {
                            act.optInt("checkIntervalMinMin", existing.checkIntervalMinMin).coerceIn(1, 60)
                        } else existing.checkIntervalMinMin
                        val cMax = if (act.has("checkIntervalMinMax")) {
                            act.optInt("checkIntervalMinMax", existing.checkIntervalMinMax).coerceIn(cMin, 120)
                        } else maxOf(cMin, existing.checkIntervalMinMax)

                        val updated = existing.copy(
                            enabled = if (act.has("enabled")) act.optBoolean("enabled", existing.enabled) else existing.enabled,
                            singleSessionLimitMin = if (act.has("singleSessionLimitMin")) {
                                act.optInt("singleSessionLimitMin", existing.singleSessionLimitMin).coerceIn(1, 180)
                            } else existing.singleSessionLimitMin,
                            dailyLimitMin = if (act.has("dailyLimitMin")) {
                                act.optInt("dailyLimitMin", existing.dailyLimitMin).coerceIn(5, 600)
                            } else existing.dailyLimitMin,
                            checkIntervalMinMin = cMin,
                            checkIntervalMinMax = cMax,
                            allowedPurposes = if (act.has("allowedPurposes")) {
                                act.optString("allowedPurposes", existing.allowedPurposes)
                            } else existing.allowedPurposes,
                            nightBanEnabled = if (act.has("nightBanEnabled")) {
                                act.optBoolean("nightBanEnabled", existing.nightBanEnabled)
                            } else existing.nightBanEnabled,
                            nightBanStartHour = if (act.has("nightBanStartHour")) {
                                act.optInt("nightBanStartHour", existing.nightBanStartHour).coerceIn(0, 23)
                            } else existing.nightBanStartHour,
                            nightBanEndHour = if (act.has("nightBanEndHour")) {
                                act.optInt("nightBanEndHour", existing.nightBanEndHour).coerceIn(0, 23)
                            } else existing.nightBanEndHour
                        )
                        AppRepository.upsertRule(updated)
                        receipts.add("✓ 已更新 ${updated.appName} 规则（单次${updated.singleSessionLimitMin}m/每日${updated.dailyLimitMin}m）")
                    } else if (targetPkg.isNotBlank() && appName.isNotBlank()) {
                        val cMin = act.optInt("checkIntervalMinMin", 3).coerceIn(1, 60)
                        val cMax = act.optInt("checkIntervalMinMax", 7).coerceIn(cMin, 120)
                        val created = AppRule(
                            packageName = targetPkg,
                            appName = appName,
                            enabled = act.optBoolean("enabled", true),
                            singleSessionLimitMin = act.optInt("singleSessionLimitMin", 10).coerceIn(1, 180),
                            dailyLimitMin = act.optInt("dailyLimitMin", 60).coerceIn(5, 600),
                            checkIntervalMinMin = cMin,
                            checkIntervalMinMax = cMax,
                            allowedPurposes = act.optString("allowedPurposes", "正常聊天交流或正当用途"),
                            nightBanEnabled = act.optBoolean("nightBanEnabled", false),
                            nightBanStartHour = act.optInt("nightBanStartHour", 23).coerceIn(0, 23),
                            nightBanEndHour = act.optInt("nightBanEndHour", 7).coerceIn(0, 23)
                        )
                        AppRepository.upsertRule(created)
                        receipts.add("✓ 已新增 ${created.appName} 规则（单次${created.singleSessionLimitMin}m/每日${created.dailyLimitMin}m）")
                    }
                }

                "set_phone_break" -> {
                    val current = AppRepository.state.value
                    val enabled = if (act.has("enabled")) act.optBoolean("enabled", current.phoneBreakEnabled) else current.phoneBreakEnabled
                    val limitMin = if (act.has("limitMin")) act.optInt("limitMin", current.phoneBreakLimitMin).coerceIn(5, 240) else current.phoneBreakLimitMin
                    AppRepository.updatePhoneBreakConfig(enabled, limitMin)
                    GuardEngine.schedulePhoneBreakReminder()
                    receipts.add(
                        if (enabled) "✓ 已设置连续用机提醒：${limitMin} 分钟"
                        else "✓ 已关闭连续用机提醒"
                    )
                }

                "set_guard" -> {
                    val enabled = act.optBoolean("enabled", true)
                    if (enabled) {
                        val healthy = GuardEngine.startGuard()
                        receipts.add(
                            if (healthy) "✓ 已开启低功耗守护"
                            else "⚠ 已开启守护，但无障碍/悬浮窗权限未就绪，请去配置页补全"
                        )
                    } else {
                        GuardEngine.stopGuard()
                        receipts.add("✓ 已暂停守护")
                    }
                }

                "remember" -> {
                    val note = act.optString("note").trim()
                    if (note.isNotBlank()) {
                        AppRepository.addLongTermMemory(note)
                        receipts.add("✓ 已记入 MIMO 记事本：$note")
                    }
                }

                "forget" -> {
                    val q = act.optString("query").trim()
                    val removed = AppRepository.removeLongTermMemory(q)
                    if (removed != null) {
                        receipts.add("✓ 已从记事本移除：$removed")
                    }
                }

                "schedule_notification" -> {
                    val title = act.optString("title", "✨ Task 温柔提醒").trim()
                    val msg = act.optString("message", "").trim()
                    val delayMin = act.optInt("delayMinutes", 0).coerceIn(0, 720)
                    if (msg.isNotBlank()) {
                        GuardEngine.scheduleCustomNotification(title, msg, delayMin)
                        receipts.add(
                            if (delayMin == 0) "✓ 已发送通知：$title"
                            else "✓ 已预约 ${delayMin} 分钟后通知：$title"
                        )
                    }
                }

                "set_auto_recommend_notify" -> {
                    val current = AppRepository.state.value
                    val enabled = if (act.has("enabled")) act.optBoolean("enabled", current.autoRecommendNotifyEnabled) else current.autoRecommendNotifyEnabled
                    val intervalMin = if (act.has("intervalMin")) act.optInt("intervalMin", current.autoRecommendIntervalMin).coerceIn(15, 360) else current.autoRecommendIntervalMin
                    AppRepository.updateAutoRecommendNotify(enabled, intervalMin)
                    GuardEngine.scheduleAutoTaskRecommendNotification()
                    receipts.add(
                        if (enabled) "✓ 已开启自动任务推荐通知（每 ${intervalMin} 分钟）"
                        else "✓ 已关闭自动任务推荐通知"
                    )
                }

                "set_floating_mimo" -> {
                    val enabled = act.optBoolean("enabled", true)
                    val ok = GuardEngine.setFloatingMimoEnabled(enabled)
                    receipts.add(
                        when {
                            !enabled -> "✓ 已收起 MIMO 悬浮球"
                            ok -> "✓ 已呼出 MIMO 悬浮球（点击可随时悬浮聊天）"
                            else -> "请先在配置页开启悬浮窗权限"
                        }
                    )
                }

                "set_ui_style" -> {
                    val requested = act.optString("style").trim()
                    val style = AppUiStyle.entries.firstOrNull {
                        it.name.equals(requested, ignoreCase = true) || it.displayName == requested
                    }
                    if (style == null) {
                        receipts.add("未识别该界面风格，已保留当前设置")
                    } else {
                        AppRepository.updateUiStyle(style)
                        receipts.add("✓ 已切换至「${style.displayName}」")
                    }
                }

                "plan_day" -> {
                    val targetDate = resolveTargetDateKey(act)
                    val res = AppRepository.planTodaySchedule(targetDate)
                    AppRepository.state.value.tasks
                        .filter { !it.isLongTerm && it.targetDateKey == targetDate && it.scheduledStartAt != null }
                        .sortedBy { it.scheduledStartAt }
                        .take(4)
                        .forEach { relatedTaskIds.add(it.id) }
                    receipts.add("✓ 已为 ${targetDate.substring(5)} 自动排表：安排 ${res.scheduledCount} 项" +
                        if (res.unscheduledCount > 0) "，${res.unscheduledCount} 项待安排" else "")
                }

                "start_task" -> {
                    val q = act.optString("titleQuery").trim()
                    val started = AppRepository.startTaskByTitle(q)
                    if (started != null) {
                        AppRepository.state.value.tasks.firstOrNull { it.title == started }?.id?.let { relatedTaskIds.add(it) }
                        receipts.add("✓ 已开始专注：$started")
                    }
                }

                "pause_task" -> {
                    val q = act.optString("titleQuery").trim()
                    val paused = AppRepository.pauseTaskByTitle(q)
                    if (paused != null) {
                        AppRepository.state.value.tasks.firstOrNull { it.title == paused }?.id?.let { relatedTaskIds.add(it) }
                        receipts.add("✓ 已暂停专注：$paused")
                    }
                }
            }
        }
        return ActionExecutionSummary(receipts, relatedTaskIds.toList())
    }
}
