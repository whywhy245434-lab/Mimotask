package com.task.ai.data

import android.content.Context
import com.task.ai.scheduler.ScheduleResult
import com.task.ai.scheduler.TaskScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppRepository {
    private lateinit var appContext: Context
    private val _state = MutableStateFlow(AppStateSnapshot())
    val state: StateFlow<AppStateSnapshot> = _state.asStateFlow()

    private val lock = Any()

    fun init(context: Context) {
        appContext = context.applicationContext
        ensureConfigFileExists()
        loadAll()
    }

    fun getAiConfigFile(): File {
        val dir = appContext.getExternalFilesDir("config") ?: File(appContext.filesDir, "config")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "ai_config.json")
    }

    fun getAiConfigDisplayPath(): String {
        return "Android/data/${appContext.packageName}/files/config/ai_config.json"
    }

    private fun stateFile(): File {
        val dir = File(appContext.filesDir, "state")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "app_state.json")
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun ensureConfigFileExists() {
        val file = getAiConfigFile()
        if (!file.exists()) {
            writeAiConfigFile(AiConfig())
        }
    }

    private fun loadAll() {
        synchronized(lock) {
            val aiConfig = readAiConfigFile()
            val today = todayKey()
            val file = stateFile()
            if (!file.exists()) {
                val initial = AppStateSnapshot(
                    disciplineScore = 80,
                    tasks = listOf(
                        TaskItem(
                            title = "完成今日最重要的 1 项核心任务",
                            note = "专注 25 分钟，完成后打勾",
                            points = 10
                        )
                    ),
                    rules = defaultAppRules(),
                    auditRecords = emptyList(),
                    chatMessages = listOf(
                        ChatMessage(
                            role = "assistant",
                            content = "嗨！我是 MIMO，你的 Task 专注伙伴。不用翻一堆按钮和配置，直接跟我说就行——比如「帮我加两个任务」「把抖音改成每天最多20分钟」「呼出悬浮球」或者随便聊两句~"
                        )
                    ),
                    aiConfig = aiConfig,
                    dailyUsageSeconds = emptyMap(),
                    usageDateKey = today
                )
                _state.value = initial
                persistState(initial)
                return
            }

            try {
                val obj = JSONObject(file.readText())
                val score = obj.optInt("disciplineScore", 80).coerceIn(0, 200)
                val savedDate = obj.optString("usageDateKey", today)

                val tasksArr = obj.optJSONArray("tasks") ?: JSONArray()
                val tasks = buildList {
                    for (i in 0 until tasksArr.length()) {
                        val t = tasksArr.getJSONObject(i)
                        val legacyCompleted = t.optBoolean("completed", false)
                        val statusStr = t.optString("status", "")
                        val status = if (statusStr.isNotBlank()) {
                            runCatching { TaskStatus.valueOf(statusStr) }.getOrDefault(
                                if (legacyCompleted) TaskStatus.DONE else TaskStatus.TODO
                            )
                        } else {
                            if (legacyCompleted) TaskStatus.DONE else TaskStatus.TODO
                        }
                        add(
                            TaskItem(
                                id = t.optString("id"),
                                title = t.optString("title"),
                                note = t.optString("note", ""),
                                status = status,
                                targetDateKey = t.optString("targetDateKey", today).ifBlank { today },
                                isLongTerm = t.optBoolean("isLongTerm", false),
                                estimatedMinutes = t.optInt("estimatedMinutes", 25).coerceIn(5, 240),
                                priority = t.optInt("priority", 2).coerceIn(1, 3),
                                deadlineAt = if (t.isNull("deadlineAt")) null else t.optLong("deadlineAt"),
                                scheduledStartAt = if (t.isNull("scheduledStartAt")) null else t.optLong("scheduledStartAt"),
                                scheduledEndAt = if (t.isNull("scheduledEndAt")) null else t.optLong("scheduledEndAt"),
                                scheduleLocked = t.optBoolean("scheduleLocked", false),
                                startedAt = if (t.isNull("startedAt")) null else t.optLong("startedAt"),
                                actualSeconds = t.optInt("actualSeconds", 0).coerceAtLeast(0),
                                awardedPoints = t.optInt("awardedPoints", if (status == TaskStatus.DONE) t.optInt("points", 5) else 0),
                                createdAt = t.optLong("createdAt", System.currentTimeMillis()),
                                completedAt = if (t.isNull("completedAt")) null else t.optLong("completedAt"),
                                points = t.optInt("points", 5),
                                fromAi = t.optBoolean("fromAi", false),
                                muteFollowUpUntilMs = t.optLong("muteFollowUpUntilMs", 0L),
                                followUpAskedForEndMs = t.optLong("followUpAskedForEndMs", 0L)
                            )
                        )
                    }
                }

                val eventsArr = obj.optJSONArray("taskEvents") ?: JSONArray()
                val taskEvents = buildList {
                    for (i in 0 until eventsArr.length()) {
                        val e = eventsArr.getJSONObject(i)
                        add(
                            TaskEvent(
                                id = e.optString("id"),
                                taskId = e.optString("taskId"),
                                taskTitle = e.optString("taskTitle"),
                                type = e.optString("type"),
                                timestamp = e.optLong("timestamp", System.currentTimeMillis()),
                                detail = e.optString("detail", "")
                            )
                        )
                    }
                }

                val rulesArr = obj.optJSONArray("rules")
                val rules = if (rulesArr == null || rulesArr.length() == 0) {
                    defaultAppRules()
                } else {
                    buildList {
                        for (i in 0 until rulesArr.length()) {
                            val r = rulesArr.getJSONObject(i)
                            add(
                                AppRule(
                                    packageName = r.optString("packageName"),
                                    appName = r.optString("appName"),
                                    enabled = r.optBoolean("enabled", true),
                                    singleSessionLimitMin = r.optInt("singleSessionLimitMin", 10),
                                    dailyLimitMin = r.optInt("dailyLimitMin", 45),
                                    checkIntervalMinMin = r.optInt("checkIntervalMinMin", 2),
                                    checkIntervalMinMax = r.optInt("checkIntervalMinMax", 6),
                                    allowedPurposes = r.optString("allowedPurposes", ""),
                                    nightBanEnabled = r.optBoolean("nightBanEnabled", true),
                                    nightBanStartHour = r.optInt("nightBanStartHour", 23),
                                    nightBanEndHour = r.optInt("nightBanEndHour", 7)
                                )
                            )
                        }
                    }
                }

                val auditsArr = obj.optJSONArray("auditRecords") ?: JSONArray()
                val audits = buildList {
                    for (i in 0 until auditsArr.length()) {
                        val a = auditsArr.getJSONObject(i)
                        val typeName = a.optString("eventType", AuditEventType.DRILL.name)
                        val type = runCatching { AuditEventType.valueOf(typeName) }
                            .getOrDefault(AuditEventType.DRILL)
                        add(
                            AuditRecord(
                                id = a.optString("id"),
                                timestamp = a.optLong("timestamp", System.currentTimeMillis()),
                                packageName = a.optString("packageName", ""),
                                appName = a.optString("appName", ""),
                                eventType = type,
                                userExcuse = a.optString("userExcuse", ""),
                                screenSummary = a.optString("screenSummary", ""),
                                usedVision = a.optBoolean("usedVision", false),
                                aiVerdict = a.optString("aiVerdict", ""),
                                scoreDelta = a.optInt("scoreDelta", 0)
                            )
                        )
                    }
                }

                val chatArr = obj.optJSONArray("chatMessages") ?: JSONArray()
                val chats = buildList {
                    for (i in 0 until chatArr.length()) {
                        val c = chatArr.getJSONObject(i)
                        val actArr = c.optJSONArray("actionsExecuted") ?: JSONArray()
                        val acts = buildList {
                            for (j in 0 until actArr.length()) {
                                add(actArr.optString(j))
                            }
                        }
                        val relArr = c.optJSONArray("relatedTaskIds") ?: JSONArray()
                        val relIds = buildList {
                            for (j in 0 until relArr.length()) {
                                val tid = relArr.optString(j).trim()
                                if (tid.isNotEmpty()) add(tid)
                            }
                        }
                        add(
                            ChatMessage(
                                id = c.optString("id"),
                                role = c.optString("role", "assistant"),
                                content = c.optString("content", ""),
                                actionsExecuted = acts,
                                relatedTaskIds = relIds,
                                timestamp = c.optLong("timestamp", System.currentTimeMillis())
                            )
                        )
                    }
                }.ifEmpty {
                    listOf(
                        ChatMessage(
                            role = "assistant",
                            content = "嗨！我是 MIMO。直接用自然语言告诉我你想安排的任务、想调整的规则或想聊的事，我帮你搞定~"
                        )
                    )
                }

                val memArr = obj.optJSONArray("longTermMemories") ?: JSONArray()
                val memories = buildList {
                    for (i in 0 until memArr.length()) {
                        val m = memArr.optString(i).trim()
                        if (m.isNotEmpty()) add(m)
                    }
                }

                val usageMap = mutableMapOf<String, Int>()
                if (savedDate == today) {
                    val usageObj = obj.optJSONObject("dailyUsageSeconds")
                    if (usageObj != null) {
                        val keys = usageObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            usageMap[k] = usageObj.optInt(k, 0)
                        }
                    }
                }

                _state.value = AppStateSnapshot(
                    disciplineScore = score,
                    tasks = tasks,
                    taskEvents = taskEvents,
                    rules = rules,
                    auditRecords = audits,
                    chatMessages = chats,
                    longTermMemories = memories,
                    aiConfig = aiConfig,
                    dailyUsageSeconds = usageMap,
                    usageDateKey = today,
                    uiStyle = AppUiStyle.entries.firstOrNull { it.name == obj.optString("uiStyle") }
                        ?: AppUiStyle.MINIMAL_GALLERY,
                    phoneBreakEnabled = obj.optBoolean("phoneBreakEnabled", true),
                    phoneBreakLimitMin = obj.optInt("phoneBreakLimitMin", 45).coerceIn(5, 240),
                    autoRecommendNotifyEnabled = obj.optBoolean("autoRecommendNotifyEnabled", true),
                    autoRecommendIntervalMin = obj.optInt("autoRecommendIntervalMin", 90).coerceIn(15, 360),
                    lastMorningRefreshDateKey = obj.optString("lastMorningRefreshDateKey", ""),
                    guardDesiredEnabled = obj.optBoolean("guardDesiredEnabled", false)
                )
            } catch (_: Exception) {
                val fallback = AppStateSnapshot(aiConfig = aiConfig, usageDateKey = today)
                _state.value = fallback
                persistState(fallback)
            }
        }
    }

    private fun readAiConfigFile(): AiConfig {
        val file = getAiConfigFile()
        return try {
            val obj = JSONObject(file.readText())
            AiConfig(
                providerName = obj.optString("providerName", "自定义"),
                baseUrl = obj.optString("baseUrl", "https://open.bigmodel.cn/api/paas/v4"),
                apiKey = obj.optString("apiKey", ""),
                model = obj.optString("model", "glm-4v-flash"),
                visionEnabled = obj.optBoolean("visionEnabled", false),
                temperature = obj.optDouble("temperature", 0.3),
                maxTokens = obj.optInt("maxTokens", 512)
            )
        } catch (_: Exception) {
            AiConfig()
        }
    }

    private fun writeAiConfigFile(config: AiConfig) {
        val obj = JSONObject().apply {
            put("providerName", config.providerName)
            put("baseUrl", config.baseUrl)
            put("apiKey", config.apiKey)
            put("model", config.model)
            put("visionEnabled", config.visionEnabled)
            put("temperature", config.temperature)
            put("maxTokens", config.maxTokens)
        }
        getAiConfigFile().writeText(obj.toString(2))
    }

    private fun persistState(snapshot: AppStateSnapshot) {
        val root = JSONObject().apply {
            put("disciplineScore", snapshot.disciplineScore)
            put("usageDateKey", snapshot.usageDateKey)

            val tasksArr = JSONArray()
            snapshot.tasks.forEach { t ->
                tasksArr.put(JSONObject().apply {
                    put("id", t.id)
                    put("title", t.title)
                    put("note", t.note)
                    put("status", t.status.name)
                    put("completed", t.completed)
                    put("targetDateKey", t.targetDateKey.ifBlank { todayKey() })
                    put("isLongTerm", t.isLongTerm)
                    put("estimatedMinutes", t.estimatedMinutes)
                    put("priority", t.priority)
                    if (t.deadlineAt != null) put("deadlineAt", t.deadlineAt)
                    if (t.scheduledStartAt != null) put("scheduledStartAt", t.scheduledStartAt)
                    if (t.scheduledEndAt != null) put("scheduledEndAt", t.scheduledEndAt)
                    put("scheduleLocked", t.scheduleLocked)
                    if (t.startedAt != null) put("startedAt", t.startedAt)
                    put("actualSeconds", t.actualSeconds)
                    put("awardedPoints", t.awardedPoints)
                    put("createdAt", t.createdAt)
                    if (t.completedAt != null) put("completedAt", t.completedAt)
                    put("points", t.points)
                    put("fromAi", t.fromAi)
                    put("muteFollowUpUntilMs", t.muteFollowUpUntilMs)
                    put("followUpAskedForEndMs", t.followUpAskedForEndMs)
                })
            }
            put("tasks", tasksArr)

            val eventsArr = JSONArray()
            snapshot.taskEvents.take(200).forEach { e ->
                eventsArr.put(JSONObject().apply {
                    put("id", e.id)
                    put("taskId", e.taskId)
                    put("taskTitle", e.taskTitle)
                    put("type", e.type)
                    put("timestamp", e.timestamp)
                    put("detail", e.detail)
                })
            }
            put("taskEvents", eventsArr)

            val rulesArr = JSONArray()
            snapshot.rules.forEach { r ->
                rulesArr.put(JSONObject().apply {
                    put("packageName", r.packageName)
                    put("appName", r.appName)
                    put("enabled", r.enabled)
                    put("singleSessionLimitMin", r.singleSessionLimitMin)
                    put("dailyLimitMin", r.dailyLimitMin)
                    put("checkIntervalMinMin", r.checkIntervalMinMin)
                    put("checkIntervalMinMax", r.checkIntervalMinMax)
                    put("allowedPurposes", r.allowedPurposes)
                    put("nightBanEnabled", r.nightBanEnabled)
                    put("nightBanStartHour", r.nightBanStartHour)
                    put("nightBanEndHour", r.nightBanEndHour)
                })
            }
            put("rules", rulesArr)

            val auditsArr = JSONArray()
            snapshot.auditRecords.take(200).forEach { a ->
                auditsArr.put(JSONObject().apply {
                    put("id", a.id)
                    put("timestamp", a.timestamp)
                    put("packageName", a.packageName)
                    put("appName", a.appName)
                    put("eventType", a.eventType.name)
                    put("userExcuse", a.userExcuse)
                    put("screenSummary", a.screenSummary)
                    put("usedVision", a.usedVision)
                    put("aiVerdict", a.aiVerdict)
                    put("scoreDelta", a.scoreDelta)
                })
            }
            put("auditRecords", auditsArr)

            val chatArr = JSONArray()
            snapshot.chatMessages.takeLast(80).forEach { c ->
                chatArr.put(JSONObject().apply {
                    put("id", c.id)
                    put("role", c.role)
                    put("content", c.content)
                    put("timestamp", c.timestamp)
                    val actArr = JSONArray()
                    c.actionsExecuted.forEach { actArr.put(it) }
                    put("actionsExecuted", actArr)
                    val relArr = JSONArray()
                    c.relatedTaskIds.forEach { relArr.put(it) }
                    put("relatedTaskIds", relArr)
                })
            }
            put("chatMessages", chatArr)

            val memArr = JSONArray()
            snapshot.longTermMemories.takeLast(30).forEach { memArr.put(it) }
            put("longTermMemories", memArr)

            val usageObj = JSONObject()
            snapshot.dailyUsageSeconds.forEach { (k, v) -> usageObj.put(k, v) }
            put("dailyUsageSeconds", usageObj)
            put("uiStyle", snapshot.uiStyle.name)
            put("phoneBreakEnabled", snapshot.phoneBreakEnabled)
            put("phoneBreakLimitMin", snapshot.phoneBreakLimitMin)
            put("autoRecommendNotifyEnabled", snapshot.autoRecommendNotifyEnabled)
            put("autoRecommendIntervalMin", snapshot.autoRecommendIntervalMin)
            put("lastMorningRefreshDateKey", snapshot.lastMorningRefreshDateKey)
            put("guardDesiredEnabled", snapshot.guardDesiredEnabled)
        }
        stateFile().writeText(root.toString(2))
    }

    private fun update(transform: (AppStateSnapshot) -> AppStateSnapshot) {
        synchronized(lock) {
            val next = transform(_state.value)
            _state.value = next
            persistState(next)
        }
    }

    fun setGuardDesiredEnabled(enabled: Boolean) {
        update { s -> s.copy(guardDesiredEnabled = enabled) }
    }

    fun addTask(
        title: String,
        note: String = "",
        points: Int = 5,
        fromAi: Boolean = false,
        estimatedMinutes: Int = 25,
        priority: Int = 2,
        scheduledStartAt: Long? = null,
        scheduledEndAt: Long? = null,
        scheduleLocked: Boolean = false,
        targetDateKey: String = todayKey(),
        isLongTerm: Boolean = false
    ): String? {
        if (title.isBlank()) return null
        val resolvedDate = targetDateKey.ifBlank { todayKey() }
        val computedEst = if (scheduledStartAt != null && scheduledEndAt != null && scheduledEndAt > scheduledStartAt) {
            ((scheduledEndAt - scheduledStartAt) / 60_000L).toInt().coerceIn(5, 360)
        } else {
            estimatedMinutes.coerceIn(5, 240)
        }
        val item = TaskItem(
            title = title.trim(),
            note = note.trim(),
            targetDateKey = resolvedDate,
            isLongTerm = isLongTerm,
            estimatedMinutes = computedEst,
            priority = priority.coerceIn(1, 3),
            scheduledStartAt = scheduledStartAt,
            scheduledEndAt = scheduledEndAt,
            scheduleLocked = scheduleLocked,
            points = points.coerceIn(1, 30),
            fromAi = fromAi
        )
        update { s ->
            s.copy(tasks = listOf(item) + s.tasks)
        }
        return item.id
    }

    fun assignTaskToDate(taskId: String, dateKey: String) {
        update { s ->
            val updated = s.tasks.map { t ->
                if (t.id == taskId) {
                    t.copy(
                        targetDateKey = dateKey,
                        isLongTerm = false,
                        scheduledStartAt = null,
                        scheduledEndAt = null,
                        scheduleLocked = false
                    )
                } else t
            }
            s.copy(tasks = updated)
        }
    }

    fun startTask(taskId: String): String? {
        var startedTitle: String? = null
        val now = System.currentTimeMillis()
        update { s ->
            val events = s.taskEvents.toMutableList()
            val updated = s.tasks.map { t ->
                when {
                    t.id == taskId && t.status != TaskStatus.DONE -> {
                        startedTitle = t.title
                        events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "START", timestamp = now))
                        t.copy(status = TaskStatus.IN_PROGRESS, startedAt = now)
                    }
                    t.status == TaskStatus.IN_PROGRESS -> {
                        val elapsed = t.startedAt?.let { ((now - it) / 1000L).toInt().coerceAtLeast(0) } ?: 0
                        events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "PAUSE", timestamp = now, detail = "+${elapsed / 60}m"))
                        t.copy(status = TaskStatus.PAUSED, startedAt = null, actualSeconds = t.actualSeconds + elapsed)
                    }
                    else -> t
                }
            }
            s.copy(tasks = updated, taskEvents = events.take(200))
        }
        return startedTitle
    }

    fun pauseTask(taskId: String): String? {
        var pausedTitle: String? = null
        val now = System.currentTimeMillis()
        update { s ->
            val events = s.taskEvents.toMutableList()
            val updated = s.tasks.map { t ->
                if (t.id == taskId && t.status == TaskStatus.IN_PROGRESS) {
                    pausedTitle = t.title
                    val elapsed = t.startedAt?.let { ((now - it) / 1000L).toInt().coerceAtLeast(0) } ?: 0
                    events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "PAUSE", timestamp = now, detail = "+${elapsed / 60}m"))
                    t.copy(status = TaskStatus.PAUSED, startedAt = null, actualSeconds = t.actualSeconds + elapsed)
                } else t
            }
            s.copy(tasks = updated, taskEvents = events.take(200))
        }
        return pausedTitle
    }

    fun completeTask(taskId: String): String? {
        var doneTitle: String? = null
        val now = System.currentTimeMillis()
        update { s ->
            var nextScore = s.disciplineScore
            val events = s.taskEvents.toMutableList()
            val updated = s.tasks.map { t ->
                if (t.id == taskId && t.status != TaskStatus.DONE) {
                    doneTitle = t.title
                    val elapsed = if (t.status == TaskStatus.IN_PROGRESS && t.startedAt != null) {
                        ((now - t.startedAt) / 1000L).toInt().coerceAtLeast(0)
                    } else 0
                    val cappedScore = (nextScore + t.points).coerceIn(0, 200)
                    val exactAwarded = cappedScore - nextScore
                    nextScore = cappedScore
                    val totalSec = t.actualSeconds + elapsed
                    events.add(
                        0,
                        TaskEvent(
                            taskId = t.id,
                            taskTitle = t.title,
                            type = "COMPLETE",
                            timestamp = now,
                            detail = "专注 ${totalSec / 60}m，+${exactAwarded}分"
                        )
                    )
                    t.copy(
                        status = TaskStatus.DONE,
                        startedAt = null,
                        actualSeconds = totalSec,
                        awardedPoints = exactAwarded,
                        completedAt = now
                    )
                } else t
            }
            s.copy(tasks = updated, disciplineScore = nextScore, taskEvents = events.take(200))
        }
        return doneTitle
    }

    fun toggleTask(taskId: String) {
        val target = _state.value.tasks.firstOrNull { it.id == taskId } ?: return
        if (target.status != TaskStatus.DONE) {
            completeTask(taskId)
        } else {
            val now = System.currentTimeMillis()
            update { s ->
                var nextScore = s.disciplineScore
                val events = s.taskEvents.toMutableList()
                val updated = s.tasks.map { t ->
                    if (t.id == taskId && t.status == TaskStatus.DONE) {
                        nextScore = (nextScore - t.awardedPoints).coerceIn(0, 200)
                        events.add(
                            0,
                            TaskEvent(taskId = t.id, taskTitle = t.title, type = "UNDO", timestamp = now, detail = "-${t.awardedPoints}分")
                        )
                        t.copy(status = TaskStatus.TODO, awardedPoints = 0)
                    } else t
                }
                s.copy(tasks = updated, disciplineScore = nextScore, taskEvents = events.take(200))
            }
        }
    }

    fun extendTaskEstimate(taskId: String, extraMinutes: Int = 15) {
        update { s ->
            val updated = s.tasks.map { t ->
                if (t.id == taskId) {
                    val newEst = (t.estimatedMinutes + extraMinutes).coerceIn(5, 240)
                    val newEnd = t.scheduledEndAt?.plus(extraMinutes * 60_000L)
                    t.copy(estimatedMinutes = newEst, scheduledEndAt = newEnd)
                } else t
            }
            val replanned = TaskScheduler.planDay(updated)
            s.copy(tasks = replanned.updatedTasks)
        }
    }

    fun toggleScheduleLock(taskId: String) {
        update { s ->
            val updated = s.tasks.map { t ->
                if (t.id == taskId) t.copy(scheduleLocked = !t.scheduleLocked) else t
            }
            s.copy(tasks = updated)
        }
    }

    fun markFollowUpAsked(taskId: String, endMs: Long) {
        update { s ->
            val updated = s.tasks.map { t ->
                if (t.id == taskId) t.copy(followUpAskedForEndMs = endMs) else t
            }
            s.copy(tasks = updated)
        }
    }

    fun muteTaskFollowUp(taskId: String, muteMinutes: Int, keepInProgress: Boolean = true) {
        val now = System.currentTimeMillis()
        val untilMs = now + muteMinutes * 60_000L
        update { s ->
            val events = s.taskEvents.toMutableList()
            val updated = s.tasks.map { t ->
                if (t.id == taskId) {
                    val label = if (muteMinutes >= 24 * 60) "${muteMinutes / (24 * 60)}天内不过问" else "${muteMinutes}分钟后再问"
                    events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "FOLLOWUP_DEFER", timestamp = now, detail = label))
                    t.copy(
                        status = if (keepInProgress && t.status != TaskStatus.DONE) TaskStatus.IN_PROGRESS else t.status,
                        startedAt = if (keepInProgress && t.startedAt == null) now else t.startedAt,
                        muteFollowUpUntilMs = untilMs,
                        followUpAskedForEndMs = t.scheduledEndAt ?: now
                    )
                } else t
            }
            s.copy(tasks = updated, taskEvents = events.take(200))
        }
    }

    fun recordTaskProcrastinationAndReschedule(taskId: String) {
        val now = System.currentTimeMillis()
        update { s ->
            val events = s.taskEvents.toMutableList()
            val targetDate = s.tasks.firstOrNull { it.id == taskId }?.targetDateKey?.ifBlank { todayKey() } ?: todayKey()
            val cleared = s.tasks.map { t ->
                if (t.id == taskId) {
                    events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "PROCRASTINATION", timestamp = now, detail = "未开始（拖延），已自动顺延重排"))
                    t.copy(
                        status = TaskStatus.TODO,
                        scheduledStartAt = null,
                        scheduledEndAt = null,
                        scheduleLocked = false,
                        muteFollowUpUntilMs = now + 20 * 60_000L,
                        followUpAskedForEndMs = 0L
                    )
                } else t
            }
            val replanned = TaskScheduler.planDay(cleared, nowMs = now, targetDateKey = targetDate)
            s.copy(tasks = replanned.updatedTasks, taskEvents = events.take(200))
        }
    }

    fun cancelTaskAsSkipped(taskId: String) {
        val now = System.currentTimeMillis()
        update { s ->
            val events = s.taskEvents.toMutableList()
            val updated = s.tasks.map { t ->
                if (t.id == taskId) {
                    events.add(0, TaskEvent(taskId = t.id, taskTitle = t.title, type = "CANCELLED", timestamp = now, detail = "安排取消"))
                    t.copy(
                        status = TaskStatus.SKIPPED,
                        startedAt = null,
                        followUpAskedForEndMs = t.scheduledEndAt ?: now
                    )
                } else t
            }
            s.copy(tasks = updated, taskEvents = events.take(200))
        }
    }

    fun planTodaySchedule(targetDateKey: String = todayKey()): ScheduleResult {
        lateinit var result: ScheduleResult
        update { s ->
            result = TaskScheduler.planDay(s.tasks, targetDateKey = targetDateKey)
            val events = (listOf(
                TaskEvent(
                    taskId = "scheduler",
                    taskTitle = "排表 $targetDateKey",
                    type = "RESCHEDULE",
                    detail = "已排入 ${result.scheduledCount} 项，待安排 ${result.unscheduledCount} 项"
                )
            ) + s.taskEvents).take(200)
            s.copy(tasks = result.updatedTasks, taskEvents = events)
        }
        return result
    }

    fun deleteTask(taskId: String) {
        update { s -> s.copy(tasks = s.tasks.filterNot { it.id == taskId }) }
    }

    fun upsertRule(rule: AppRule) {
        update { s ->
            val exists = s.rules.any { it.packageName == rule.packageName }
            val nextRules = if (exists) {
                s.rules.map { if (it.packageName == rule.packageName) rule else it }
            } else {
                listOf(rule) + s.rules
            }
            s.copy(rules = nextRules)
        }
    }

    fun deleteRule(packageName: String) {
        update { s -> s.copy(rules = s.rules.filterNot { it.packageName == packageName }) }
    }

    fun addAuditRecord(record: AuditRecord) {
        update { s ->
            s.copy(
                auditRecords = (listOf(record) + s.auditRecords).take(200),
                disciplineScore = (s.disciplineScore + record.scoreDelta).coerceIn(0, 200)
            )
        }
    }

    fun addUsageSeconds(packageName: String, deltaSec: Int) {
        if (deltaSec <= 0) return
        val today = todayKey()
        update { s ->
            val baseMap = if (s.usageDateKey == today) s.dailyUsageSeconds else emptyMap()
            val nextMap = baseMap.toMutableMap()
            nextMap[packageName] = (nextMap[packageName] ?: 0) + deltaSec
            s.copy(dailyUsageSeconds = nextMap, usageDateKey = today)
        }
    }

    fun getTodayUsageSeconds(packageName: String): Int {
        val s = _state.value
        return if (s.usageDateKey == todayKey()) s.dailyUsageSeconds[packageName] ?: 0 else 0
    }

    fun saveAiConfig(config: AiConfig) {
        synchronized(lock) {
            writeAiConfigFile(config)
            _state.value = _state.value.copy(aiConfig = config)
        }
    }

    fun reloadAiConfigFromFile(): AiConfig {
        synchronized(lock) {
            ensureConfigFileExists()
            val loaded = readAiConfigFile()
            _state.value = _state.value.copy(aiConfig = loaded)
            return loaded
        }
    }

    fun updateUiStyle(style: AppUiStyle) {
        update { it.copy(uiStyle = style) }
    }

    fun updatePhoneBreakConfig(enabled: Boolean, limitMin: Int) {
        update { s ->
            s.copy(
                phoneBreakEnabled = enabled,
                phoneBreakLimitMin = limitMin.coerceIn(5, 240)
            )
        }
    }

    fun updateAutoRecommendNotify(enabled: Boolean, intervalMin: Int) {
        update { s ->
            s.copy(
                autoRecommendNotifyEnabled = enabled,
                autoRecommendIntervalMin = intervalMin.coerceIn(15, 360)
            )
        }
    }

    fun appendChatMessage(message: ChatMessage) {
        update { s ->
            s.copy(chatMessages = (s.chatMessages + message).takeLast(80))
        }
    }

    fun clearChatMessages() {
        update { s ->
            s.copy(
                chatMessages = listOf(
                    ChatMessage(
                        role = "assistant",
                        content = "对话已清空（你的长期偏好 MIMO 还记得哦）。有什么想安排的任务或想聊的，随时跟我说~"
                    )
                )
            )
        }
    }

    fun findTaskByQuery(query: String, onlyUnfinished: Boolean = false): TaskItem? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        val pool = _state.value.tasks.filter { !onlyUnfinished || it.status != TaskStatus.DONE }
        return pool.firstOrNull { it.title.equals(clean, ignoreCase = true) }
            ?: pool.firstOrNull { it.title.contains(clean, ignoreCase = true) }
    }

    fun completeTaskByTitle(query: String): String? {
        val matched = findTaskByQuery(query, onlyUnfinished = true) ?: return null
        return completeTask(matched.id)
    }

    fun startTaskByTitle(query: String): String? {
        val matched = findTaskByQuery(query, onlyUnfinished = true) ?: return null
        return startTask(matched.id)
    }

    fun pauseTaskByTitle(query: String): String? {
        val matched = findTaskByQuery(query, onlyUnfinished = true) ?: return null
        return pauseTask(matched.id)
    }

    fun deleteTaskByTitle(query: String): String? {
        val matched = findTaskByQuery(query, onlyUnfinished = false) ?: return null
        deleteTask(matched.id)
        return matched.title
    }

    fun addLongTermMemory(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        update { s ->
            if (s.longTermMemories.any { it.equals(clean, ignoreCase = true) }) s
            else s.copy(longTermMemories = (s.longTermMemories + clean).takeLast(50))
        }
    }

    fun removeLongTermMemory(query: String): String? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        var removed: String? = null
        update { s ->
            val target = s.longTermMemories.firstOrNull { it.equals(clean, ignoreCase = true) }
                ?: s.longTermMemories.firstOrNull { it.contains(clean, ignoreCase = true) }
            if (target != null) {
                removed = target
                s.copy(longTermMemories = s.longTermMemories.filterNot { it == target })
            } else s
        }
        return removed
    }

    fun runDailyMorningRefresh(): Pair<Int, Int> {
        val today = todayKey()
        var carriedCount = 0
        var scheduledCount = 0
        update { s ->
            val carried = s.tasks.map { t ->
                val tDate = t.targetDateKey.ifBlank { today }
                if (!t.isLongTerm && t.status != TaskStatus.DONE && t.status != TaskStatus.SKIPPED && tDate < today) {
                    carriedCount++
                    t.copy(
                        targetDateKey = today,
                        scheduledStartAt = null,
                        scheduledEndAt = null,
                        scheduleLocked = false
                    )
                } else t
            }
            val res = TaskScheduler.planDay(carried, targetDateKey = today)
            scheduledCount = res.scheduledCount
            s.copy(
                tasks = res.updatedTasks,
                lastMorningRefreshDateKey = today
            )
        }
        return carriedCount to scheduledCount
    }
}
