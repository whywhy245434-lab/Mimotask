package com.task.ai.guard

import android.content.Context
import android.os.SystemClock
import com.task.ai.ai.AiActionExecutor
import com.task.ai.ai.OpenAiClient
import com.task.ai.data.ActivityIntent
import com.task.ai.data.AppRepository
import com.task.ai.data.AppRule
import com.task.ai.data.AuditEventType
import com.task.ai.data.AuditRecord
import com.task.ai.data.ChatMessage
import com.task.ai.data.GuardRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Calendar
import kotlin.coroutines.resume
import kotlin.random.Random

object GuardEngine {
    private lateinit var appContext: Context
    private lateinit var overlay: OverlayController
    lateinit var floatingMimo: FloatingMimoController
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null
    private var phoneBreakJob: Job? = null
    private var autoRecommendJob: Job? = null
    private var morningRefreshJob: Job? = null
    private var taskFollowUpJob: Job? = null
    private var screenOnSinceMs: Long = System.currentTimeMillis()

    private val _runtime = MutableStateFlow(GuardRuntimeState())
    val runtime: StateFlow<GuardRuntimeState> = _runtime.asStateFlow()

    private var currentRule: AppRule? = null
    private var overlayShowingForSession = false
    private var sessionStartElapsedMs: Long = 0L
    private var lastFlushedElapsedMs: Long = 0L
    private var lastLeftRulePackage: String = ""
    private var lastLeftAtElapsedMs: Long = 0L
    private var carriedSessionSec: Int = 0

    private fun isTransientSystemOrImePackage(pkg: String): Boolean {
        val lower = pkg.lowercase()
        return lower == "android" ||
            lower == "com.android.systemui" ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard") ||
            lower.contains("gboard") ||
            lower.contains("ime") ||
            lower.contains("baidu.input") ||
            lower.contains("sogou") ||
            lower.contains("iflytek") ||
            lower.contains("qqpinyin") ||
            lower.contains("permissioncontroller") ||
            lower.contains("packageinstaller") ||
            lower.contains("securitycenter") ||
            lower.contains("lbe.security")
    }

    private fun flushActiveUsage() {
        val rule = currentRule ?: return
        if (lastFlushedElapsedMs <= 0L) return
        val nowElapsed = SystemClock.elapsedRealtime()
        val deltaSec = ((nowElapsed - lastFlushedElapsedMs) / 1000L).toInt()
        if (deltaSec > 0) {
            AppRepository.addUsageSeconds(rule.packageName, deltaSec)
            lastFlushedElapsedMs = nowElapsed
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        overlay = OverlayController(appContext)
        floatingMimo = FloatingMimoController(appContext)
        TaskNotificationHelper.ensureChannel(appContext)
        scheduleDailyMorningRefresh()
        checkAndRunMorningRefreshIfDue()
        if (AppRepository.state.value.guardDesiredEnabled) {
            startGuard(persist = false)
        }
    }

    fun checkAndRunMorningRefreshIfDue() {
        val cal = Calendar.getInstance()
        if (cal.get(Calendar.HOUR_OF_DAY) < 6) return
        val todayKey = com.task.ai.scheduler.TaskScheduler.dateKeyForOffset(0)
        if (AppRepository.state.value.lastMorningRefreshDateKey == todayKey) return

        val (carried, scheduled) = AppRepository.runDailyMorningRefresh()
        val msg = buildString {
            append("☀️ 早上好！已为你自动刷新并排好了今天的课表")
            if (scheduled > 0) append("（共安排 $scheduled 项") else append("（今天暂时还没有待办")
            if (carried > 0) append("，顺延了昨日未完成的 $carried 项")
            append("）。今天想先从哪件事开始呀？")
        }
        AppRepository.appendChatMessage(ChatMessage(role = "assistant", content = msg))
        TaskNotificationHelper.sendNotification(appContext, "☀️ MIMO 晨间日程已刷新", msg)
    }

    private fun scheduleDailyMorningRefresh() {
        morningRefreshJob?.cancel()
        morningRefreshJob = scope.launch {
            while (true) {
                val now = Calendar.getInstance()
                val nextSix = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 6)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 5)
                    set(Calendar.MILLISECOND, 0)
                    if (!after(now)) {
                        add(Calendar.DAY_OF_YEAR, 1)
                    }
                }
                val waitMs = (nextSix.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
                delay(waitMs)
                checkAndRunMorningRefreshIfDue()
            }
        }
    }

    fun setFloatingMimoEnabled(enabled: Boolean): Boolean {
        return if (enabled) {
            floatingMimo.showBubble()
        } else {
            floatingMimo.hideAll()
            true
        }
    }

    private fun buildGuardHealthStatus(): Pair<Boolean, String> {
        val accAlive = PermissionHelper.isAccessibilityServiceAlive()
        val overlayOk = if (::appContext.isInitialized) PermissionHelper.isOverlayEnabled(appContext) else false
        return when {
            !accAlive && !overlayOk -> false to "守护受限：无障碍与悬浮窗未开启"
            !accAlive -> false to "守护受限：无障碍服务未连接"
            !overlayOk -> false to "守护受限：悬浮窗权限未开启"
            else -> true to "低功耗守护中（无障碍已连接）"
        }
    }

    fun refreshHealthStatus() {
        if (!_runtime.value.monitoringEnabled) return
        val (_, status) = buildGuardHealthStatus()
        _runtime.value = _runtime.value.copy(statusText = status)
    }

    fun onAccessibilityConnected() {
        if (!::appContext.isInitialized) return
        if (AppRepository.state.value.guardDesiredEnabled && !_runtime.value.monitoringEnabled) {
            startGuard(persist = false)
        } else {
            refreshHealthStatus()
            val currentPkg = GuardAccessibilityService.instance?.rootInActiveWindow?.packageName?.toString()
            if (!currentPkg.isNullOrBlank()) {
                onForegroundAppChanged(currentPkg)
            }
        }
    }

    fun onAccessibilityDisconnected() {
        if (_runtime.value.monitoringEnabled) {
            _runtime.value = _runtime.value.copy(statusText = "守护受限：无障碍服务已断开，请重新开启")
        }
    }

    fun startGuard(persist: Boolean = true): Boolean {
        if (persist) {
            AppRepository.setGuardDesiredEnabled(true)
        }
        GuardForegroundService.start(appContext)
        screenOnSinceMs = System.currentTimeMillis()
        schedulePhoneBreakReminder()
        scheduleAutoTaskRecommendNotification()
        scheduleTaskFollowUpWatcher()
        val (healthy, status) = buildGuardHealthStatus()
        _runtime.value = _runtime.value.copy(
            monitoringEnabled = true,
            statusText = status
        )
        // Immediately detect current foreground app if accessibility is connected
        val currentPkg = GuardAccessibilityService.instance?.rootInActiveWindow?.packageName?.toString()
        if (!currentPkg.isNullOrBlank()) {
            onForegroundAppChanged(currentPkg)
        }
        return healthy
    }

    fun stopGuard(persist: Boolean = true) {
        if (persist) {
            AppRepository.setGuardDesiredEnabled(false)
        }
        flushActiveUsage()
        monitorJob?.cancel()
        monitorJob = null
        phoneBreakJob?.cancel()
        phoneBreakJob = null
        autoRecommendJob?.cancel()
        autoRecommendJob = null
        taskFollowUpJob?.cancel()
        taskFollowUpJob = null
        currentRule = null
        sessionStartElapsedMs = 0L
        lastFlushedElapsedMs = 0L
        overlayShowingForSession = false
        overlay.dismiss()
        GuardForegroundService.stop(appContext)
        _runtime.value = GuardRuntimeState(
            monitoringEnabled = false,
            screenOn = true,
            statusText = "守护已暂停"
        )
    }

    fun onScreenStateChanged(screenOn: Boolean) {
        if (!_runtime.value.monitoringEnabled) return
        if (!screenOn) {
            flushActiveUsage()
            monitorJob?.cancel()
            monitorJob = null
            phoneBreakJob?.cancel()
            phoneBreakJob = null
            autoRecommendJob?.cancel()
            autoRecommendJob = null
            taskFollowUpJob?.cancel()
            taskFollowUpJob = null
            _runtime.value = _runtime.value.copy(
                screenOn = false,
                statusText = "息屏自动休眠中（零耗电）"
            )
        } else {
            screenOnSinceMs = System.currentTimeMillis()
            schedulePhoneBreakReminder()
            scheduleAutoTaskRecommendNotification()
            scheduleTaskFollowUpWatcher()
            _runtime.value = _runtime.value.copy(
                screenOn = true,
                statusText = "亮屏恢复，等待应用切换事件"
            )
            val rule = currentRule
            if (rule != null) {
                startActiveEntertainmentSession(rule)
            }
        }
    }

    private fun scheduleTaskFollowUpWatcher() {
        taskFollowUpJob?.cancel()
        taskFollowUpJob = scope.launch {
            while (true) {
                delay(60_000L)
                if (!_runtime.value.monitoringEnabled || !_runtime.value.screenOn) break
                if (overlayShowingForSession) continue
                val now = System.currentTimeMillis()
                val dueTask = AppRepository.state.value.tasks.firstOrNull { t ->
                    val endAt = t.scheduledEndAt ?: return@firstOrNull false
                    t.status != com.task.ai.data.TaskStatus.DONE &&
                        t.status != com.task.ai.data.TaskStatus.SKIPPED &&
                        now >= endAt &&
                        now >= t.muteFollowUpUntilMs &&
                        t.followUpAskedForEndMs != endAt
                }
                if (dueTask != null) {
                    AppRepository.markFollowUpAsked(dueTask.id, dueTask.scheduledEndAt ?: now)
                    triggerTaskFollowUp(dueTask)
                }
            }
        }
    }

    fun previewTaskFollowUpCard() {
        val sample = AppRepository.state.value.tasks.firstOrNull { !it.completed }
            ?: com.task.ai.data.TaskItem(title = "复习高数第三章", estimatedMinutes = 45, priority = 1)
        triggerTaskFollowUp(sample)
    }

    private fun triggerTaskFollowUp(task: com.task.ai.data.TaskItem) {
        val reAskMin = task.recommendedReAskMinutes()
        TaskNotificationHelper.sendNotification(
            appContext,
            "MIMO 任务回访：${task.title}",
            "计划时间已过，任务完成了吗？点开顶部卡片一键反馈~"
        )
        overlayShowingForSession = true
        overlay.showTaskFollowUpCard(
            taskTitle = task.title,
            reAskMinutes = reAskMin,
            onCompleted = {
                overlayShowingForSession = false
                AppRepository.completeTask(task.id)
                AppRepository.appendChatMessage(
                    ChatMessage(role = "assistant", content = "太棒啦！「${task.title}」已标记完成，继续保持这份节奏~")
                )
            },
            onInProgressMuteTwoDays = {
                overlayShowingForSession = false
                AppRepository.muteTaskFollowUp(task.id, 48 * 60, keepInProgress = true)
            },
            onInProgressAskLater = {
                overlayShowingForSession = false
                AppRepository.muteTaskFollowUp(task.id, reAskMin, keepInProgress = true)
            },
            onNotStartedProcrastination = {
                overlayShowingForSession = false
                AppRepository.recordTaskProcrastinationAndReschedule(task.id)
                AppRepository.appendChatMessage(
                    ChatMessage(role = "assistant", content = "没关系，偶尔拖延很正常。我已经把「${task.title}」顺延重排好了，先做最轻松的 5 分钟试试看？")
                )
            },
            onNotStartedCancelled = {
                overlayShowingForSession = false
                AppRepository.cancelTaskAsSkipped(task.id)
            },
            onDismiss = {
                overlayShowingForSession = false
            }
        )
    }

    fun scheduleAutoTaskRecommendNotification() {
        autoRecommendJob?.cancel()
        val snapshot = AppRepository.state.value
        if (!snapshot.autoRecommendNotifyEnabled) return
        val intervalMin = snapshot.autoRecommendIntervalMin.coerceAtLeast(15)
        autoRecommendJob = scope.launch {
            while (true) {
                delay(intervalMin * 60_000L)
                if (!_runtime.value.monitoringEnabled || !_runtime.value.screenOn) break
                sendAiTaskRecommendationNow()
            }
        }
    }

    fun sendAiTaskRecommendationNow() {
        scope.launch {
            val snapshot = AppRepository.state.value
            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val totalMin = hour * 60 + cal.get(Calendar.MINUTE)

            val checkIn = OpenAiClient.generateProactiveCheckIn(snapshot).getOrNull()

            val title: String
            val body: String
            if (checkIn != null) {
                title = checkIn.title
                body = checkIn.message
            } else {
                val fallback: Pair<String, String> = when {
                    totalMin in (7 * 60)..(8 * 60 + 45) ->
                        "早安问候" to "早上好，吃早饭了吗？吃点热乎的再开启今天吧~"
                    totalMin in (11 * 60 + 30)..(13 * 60 + 15) ->
                        "午饭关心" to "中午吃饭了吗？先好好吃饭歇一会儿，下午再慢慢推进计划~"
                    totalMin in (17 * 60 + 30)..(19 * 60 + 15) ->
                        "晚饭关心" to "晚饭吃了吗？忙了一天别饿着肚子呀~"
                    hour >= 23 || hour < 5 ->
                        "夜深提醒" to "夜深啦，早点洗漱休息吧，明天继续加油~"
                    else -> {
                        val firstPending = snapshot.tasks.firstOrNull { !it.completed }
                        if (firstPending != null) {
                            "进度关心" to "「${firstPending.title}」进展得怎么样啦？要不要接下来花 15 分钟推进一点？"
                        } else {
                            "MIMO 问候" to "当前待办都清空啦，接下来想做点什么呀？"
                        }
                    }
                }
                title = fallback.first
                body = fallback.second
            }

            // Append into MIMO chat stream so user can also continue in-app
            AppRepository.appendChatMessage(ChatMessage(role = "assistant", content = body))
            // Send notification
            TaskNotificationHelper.sendNotification(appContext, "✨ MIMO · $title", body)

            // Automatically pop up the interactive MIMO check-in card if no blocking overlay is active
            if (!overlayShowingForSession) {
                overlayShowingForSession = true
                overlay.showMimoCheckInCard(
                    title = title,
                    message = body,
                    onQuickReply = { userReply, setReply ->
                        scope.launch {
                            val snapNow = AppRepository.state.value
                            AppRepository.appendChatMessage(ChatMessage(role = "user", content = userReply))
                            val res = OpenAiClient.agentChat(snapNow, _runtime.value, userReply)
                            res.fold(
                                onSuccess = { agentRes ->
                                    val receipts = AiActionExecutor.executeAll(agentRes.actions)
                                    AppRepository.appendChatMessage(
                                        ChatMessage(
                                            role = "assistant",
                                            content = agentRes.reply,
                                            actionsExecuted = receipts
                                        )
                                    )
                                    val combined = buildString {
                                        append(agentRes.reply)
                                        if (receipts.isNotEmpty()) {
                                            append("\n")
                                            append(receipts.joinToString(" · "))
                                        }
                                    }
                                    setReply(combined)
                                },
                                onFailure = { e ->
                                    setReply("信号有点弱（${e.message?.take(40)}），稍后再聊~")
                                }
                            )
                        }
                    },
                    onDismiss = { overlayShowingForSession = false }
                )
            }
        }
    }

    fun scheduleCustomNotification(title: String, message: String, delayMinutes: Int) {
        scope.launch {
            if (delayMinutes > 0) {
                delay(delayMinutes * 60_000L)
            }
            TaskNotificationHelper.sendNotification(appContext, title, message)
        }
    }

    fun schedulePhoneBreakReminder(customDelayMinutes: Int? = null) {
        phoneBreakJob?.cancel()
        val snapshot = AppRepository.state.value
        if (!snapshot.phoneBreakEnabled) return
        val delayMin = (customDelayMinutes ?: snapshot.phoneBreakLimitMin).coerceAtLeast(1)
        phoneBreakJob = scope.launch {
            delay(delayMin * 60_000L)
            if (!_runtime.value.monitoringEnabled || !_runtime.value.screenOn) return@launch
            if (overlayShowingForSession) return@launch
            val elapsedMin = ((System.currentTimeMillis() - screenOnSinceMs) / 60_000L)
                .toInt()
                .coerceAtLeast(delayMin)
            triggerPhoneBreakSuggestion(elapsedMin)
        }
    }

    fun triggerPhoneBreakSuggestion(continuousMinutes: Int) {
        val pending = AppRepository.state.value.tasks.filter { !it.completed }.take(3)
        val preview = if (pending.isEmpty()) {
            "• 今天待办都清空啦，放下手机自由放松一会儿吧！"
        } else {
            pending.joinToString("\n") { "• ${it.title}" + if (it.note.isNotBlank()) "（${it.note}）" else "" }
        }
        TaskNotificationHelper.sendNotification(
            appContext,
            "💡 已连续用机 ${continuousMinutes} 分钟 · 换件事做吧",
            preview
        )
        overlay.showPhoneBreakRecommendation(
            continuousMinutes = continuousMinutes,
            recommendedTasks = preview,
            onSnooze = { schedulePhoneBreakReminder(customDelayMinutes = 15) },
            onOpenTask = { screenOnSinceMs = System.currentTimeMillis() }
        )
    }

    fun onTaskAppForeground() {
        stopActiveSession("当前在 Task 内（零轮询）")
        checkAndRunMorningRefreshIfDue()
    }

    fun onForegroundAppChanged(packageName: String) {
        if (!_runtime.value.monitoringEnabled) return
        // While an overlay (excuse / warning / break) is active, ignore window-state events
        // from the overlay itself, soft keyboards (IME), or the blocked app underneath so it never flickers.
        if (overlayShowingForSession) return
        if (packageName == appContext.packageName || isTransientSystemOrImePackage(packageName)) {
            return
        }

        val rule = AppRepository.state.value.rules.firstOrNull {
            it.enabled && it.packageName == packageName
        }

        if (rule == null) {
            stopActiveSession("非娱乐软件前台（零轮询）")
            return
        }

        if (currentRule?.packageName == rule.packageName && monitorJob?.isActive == true) {
            return
        }

        startActiveEntertainmentSession(rule)
    }

    private fun stopActiveSession(status: String) {
        flushActiveUsage()
        val leavingRule = currentRule
        if (leavingRule != null && sessionStartElapsedMs > 0L) {
            val nowElapsed = SystemClock.elapsedRealtime()
            lastLeftRulePackage = leavingRule.packageName
            lastLeftAtElapsedMs = nowElapsed
            carriedSessionSec = carriedSessionSec + ((nowElapsed - sessionStartElapsedMs) / 1000L).toInt().coerceAtLeast(0)
        }
        monitorJob?.cancel()
        monitorJob = null
        currentRule = null
        sessionStartElapsedMs = 0L
        lastFlushedElapsedMs = 0L
        overlayShowingForSession = false
        overlay.dismiss()
        _runtime.value = _runtime.value.copy(
            activePackage = "",
            activeAppName = "",
            sessionSeconds = 0,
            temporaryGrantUntilMs = 0L,
            temporaryGrantExcuse = "",
            nextSpotCheckAtMs = 0L,
            statusText = status
        )
    }

    private fun isInNightBan(rule: AppRule): Boolean {
        if (!rule.nightBanEnabled) return false
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val start = rule.nightBanStartHour
        val end = rule.nightBanEndHour
        return if (start <= end) {
            hour in start until end
        } else {
            hour >= start || hour < end
        }
    }

    private fun unfinishedTasksPreview(): String {
        val pending = AppRepository.state.value.tasks.filter { !it.completed }.take(3)
        return if (pending.isEmpty()) {
            "今日任务已清空，可先回 Task 规划下一项微活动。"
        } else {
            pending.joinToString("\n") { "• ${it.title}" }
        }
    }

    private fun startActiveEntertainmentSession(rule: AppRule) {
        monitorJob?.cancel()
        currentRule = rule
        overlayShowingForSession = false

        if (isInNightBan(rule)) {
            triggerHardBlock(rule, "现在是休息时段（${rule.nightBanStartHour}:00 - ${rule.nightBanEndHour}:00），早点照顾一下自己呀。")
            return
        }

        val usedTodaySec = AppRepository.getTodayUsageSeconds(rule.packageName)
        if (usedTodaySec >= rule.dailyLimitMin * 60) {
            triggerHardBlock(rule, "今天已经刷够 ${rule.dailyLimitMin} 分钟啦，给眼睛和大脑放个小假吧。")
            return
        }

        _runtime.value = _runtime.value.copy(
            activePackage = rule.packageName,
            activeAppName = rule.appName,
            sessionSeconds = 0,
            temporaryGrantUntilMs = 0L,
            temporaryGrantExcuse = "",
            nextSpotCheckAtMs = 0L,
            statusText = "正在监督：${rule.appName}"
        )

        val startElapsed = SystemClock.elapsedRealtime()
        // If returning to the same entertainment app within 15s, keep the accumulated session seconds
        val carrySec = if (lastLeftRulePackage == rule.packageName && (startElapsed - lastLeftAtElapsedMs) <= 15_000L) {
            carriedSessionSec
        } else {
            carriedSessionSec = 0
            0
        }
        sessionStartElapsedMs = startElapsed
        lastFlushedElapsedMs = startElapsed

        monitorJob = scope.launch {
            val baseUsageTodaySec = AppRepository.getTodayUsageSeconds(rule.packageName)
            while (true) {
                delay(1_000L)
                if (!_runtime.value.monitoringEnabled || !_runtime.value.screenOn) break

                val nowElapsed = SystemClock.elapsedRealtime()
                val elapsedSinceStartSec = ((nowElapsed - sessionStartElapsedMs) / 1000L).toInt().coerceAtLeast(0)
                val sessionSec = carrySec + elapsedSinceStartSec
                val unflushedSec = ((nowElapsed - lastFlushedElapsedMs) / 1000L).toInt().coerceAtLeast(0)

                // Checkpoint flush to disk every 30s (responsive 1s in-memory UI, low disk I/O)
                if (unflushedSec >= 30) {
                    AppRepository.addUsageSeconds(rule.packageName, unflushedSec)
                    lastFlushedElapsedMs = nowElapsed
                }

                val now = System.currentTimeMillis()
                val totalTodaySec = baseUsageTodaySec + elapsedSinceStartSec

                _runtime.value = _runtime.value.copy(
                    sessionSeconds = sessionSec,
                    statusText = "正在监督：${rule.appName}（本次 %02d:%02d）".format(sessionSec / 60, sessionSec % 60)
                )

                if (totalTodaySec >= rule.dailyLimitMin * 60) {
                    flushActiveUsage()
                    carriedSessionSec = 0
                    triggerHardBlock(rule, "今天已经刷够 ${rule.dailyLimitMin} 分钟啦，休息一会儿再继续今天的计划吧。")
                    break
                }

                val grantUntil = _runtime.value.temporaryGrantUntilMs
                val nextCheck = _runtime.value.nextSpotCheckAtMs

                if (grantUntil > 0L) {
                    if (nextCheck > 0L && now >= nextCheck) {
                        _runtime.value = _runtime.value.copy(nextSpotCheckAtMs = 0L)
                        runSpotCheck(rule, _runtime.value.temporaryGrantExcuse)
                    }
                    if (now >= grantUntil && !overlayShowingForSession) {
                        _runtime.value = _runtime.value.copy(temporaryGrantUntilMs = 0L)
                        runSilentPreCheck(rule)
                    }
                } else if (sessionSec >= rule.singleSessionLimitMin * 60 && !overlayShowingForSession) {
                    runSilentPreCheck(rule)
                }
            }
        }
    }

    private suspend fun runSilentPreCheck(rule: AppRule) {
        val service = GuardAccessibilityService.instance
        val screenText = service?.captureScreenText().orEmpty()
        val snapshot = AppRepository.state.value
        val config = snapshot.aiConfig

        val screenshotBase64: String? = if (config.visionEnabled && service != null) {
            suspendCancellableCoroutine { cont ->
                service.captureCompressedScreenshotBase64 { b64 ->
                    if (cont.isActive) cont.resume(b64)
                }
            }
        } else {
            null
        }

        val triage = OpenAiClient.classifyCurrentActivity(
            config = config,
            rule = rule,
            screenText = screenText,
            screenshotBase64Jpeg = screenshotBase64,
            unfinishedTasks = snapshot.tasks
        )

        when (triage.intent) {
            ActivityIntent.PRODUCTIVE -> {
                val now = System.currentTimeMillis()
                val extendMs = triage.extendMinutes.coerceAtLeast(5) * 60_000L
                _runtime.value = _runtime.value.copy(
                    temporaryGrantUntilMs = now + extendMs,
                    temporaryGrantExcuse = "静默识别为正当用途：${triage.reason}",
                    nextSpotCheckAtMs = 0L,
                    statusText = "${rule.appName} 静默放行 ${triage.extendMinutes} 分钟（零打扰）"
                )
                AppRepository.addAuditRecord(
                    AuditRecord(
                        packageName = rule.packageName,
                        appName = rule.appName,
                        eventType = AuditEventType.SILENT_PASS,
                        screenSummary = screenText.take(120),
                        usedVision = screenshotBase64 != null,
                        aiVerdict = "零打扰延长 ${triage.extendMinutes} 分钟：${triage.reason}",
                        scoreDelta = 1
                    )
                )
                overlay.showSilentPassPill(
                    appName = rule.appName,
                    extendMinutes = triage.extendMinutes.coerceAtLeast(5),
                    reason = triage.reason
                )
            }

            ActivityIntent.AMBIGUOUS -> {
                promptTimeoutExcuse(rule)
            }

            ActivityIntent.ENTERTAINMENT -> {
                val strikes = _runtime.value.strikeCount + 1
                _runtime.value = _runtime.value.copy(strikeCount = strikes)
                if (strikes == 1) {
                    val now = System.currentTimeMillis()
                    _runtime.value = _runtime.value.copy(
                        temporaryGrantUntilMs = now + 5 * 60_000L,
                        nextSpotCheckAtMs = 0L
                    )
                    AppRepository.addAuditRecord(
                        AuditRecord(
                            packageName = rule.packageName,
                            appName = rule.appName,
                            eventType = AuditEventType.SPOT_CHECK_WARN,
                            screenSummary = screenText.take(120),
                            usedVision = screenshotBase64 != null,
                            aiVerdict = triage.reason,
                            scoreDelta = -2
                        )
                    )
                    overlayShowingForSession = true
                    overlay.showWarningCard(
                        appName = rule.appName,
                        verdict = triage.reason,
                        scoreDelta = -2,
                        onContinue = { overlayShowingForSession = false },
                        onReturnToTask = { overlayShowingForSession = false }
                    )
                } else {
                    AppRepository.addAuditRecord(
                        AuditRecord(
                            packageName = rule.packageName,
                            appName = rule.appName,
                            eventType = AuditEventType.HARD_BLOCK,
                            screenSummary = screenText.take(120),
                            usedVision = screenshotBase64 != null,
                            aiVerdict = triage.reason,
                            scoreDelta = -4
                        )
                    )
                    triggerHardBlock(rule, "刚才看了一会儿轻松内容啦，先休息一下换换节奏吧：${triage.reason}")
                }
            }
        }
    }

    private fun promptTimeoutExcuse(rule: AppRule) {
        overlayShowingForSession = true
        val usedMin = AppRepository.getTodayUsageSeconds(rule.packageName) / 60
        overlay.showTimeoutExcuseOverlay(
            rule = rule,
            usedTodayMin = usedMin,
            onSubmitExcuse = { excuse, setFeedback ->
                scope.launch {
                    val snapshot = AppRepository.state.value
                    val review = OpenAiClient.reviewTimeoutExcuse(
                        config = snapshot.aiConfig,
                        rule = rule,
                        excuse = excuse,
                        usedTodayMin = usedMin,
                        unfinishedTasks = snapshot.tasks
                    )

                    AppRepository.addAuditRecord(
                        AuditRecord(
                            packageName = rule.packageName,
                            appName = rule.appName,
                            eventType = if (review.approved) AuditEventType.EXCUSE_APPROVED else AuditEventType.EXCUSE_REJECTED,
                            userExcuse = excuse,
                            aiVerdict = review.reply,
                            scoreDelta = review.scoreDelta
                        )
                    )

                    if (review.approved) {
                        val grantMs = review.grantedMinutes * 60_000L
                        val minCheckSec = (rule.checkIntervalMinMin.coerceAtLeast(1)) * 60
                        val maxCheckSec = (rule.checkIntervalMinMax.coerceAtLeast(rule.checkIntervalMinMin)) * 60
                        val randomDelaySec = if (maxCheckSec > minCheckSec) {
                            Random.nextInt(minCheckSec, maxCheckSec + 1)
                        } else {
                            minCheckSec
                        }
                        val now = System.currentTimeMillis()
                        _runtime.value = _runtime.value.copy(
                            temporaryGrantUntilMs = now + grantMs,
                            temporaryGrantExcuse = excuse,
                            nextSpotCheckAtMs = now + randomDelaySec * 1000L,
                            statusText = "${rule.appName} 已临时放行 ${review.grantedMinutes} 分钟"
                        )
                        overlayShowingForSession = false
                        overlay.dismiss()
                    } else {
                        setFeedback("AI 建议：${review.reply}")
                    }
                }
            },
            onReturnToTask = {
                overlayShowingForSession = false
            }
        )
    }

    private suspend fun runSpotCheck(rule: AppRule, excuse: String) {
        val service = GuardAccessibilityService.instance
        val screenText = service?.captureScreenText().orEmpty()
        val config = AppRepository.state.value.aiConfig

        val screenshotBase64: String? = if (config.visionEnabled && service != null) {
            suspendCancellableCoroutine { cont ->
                service.captureCompressedScreenshotBase64 { b64 ->
                    if (cont.isActive) cont.resume(b64)
                }
            }
        } else {
            null
        }

        val result = OpenAiClient.spotCheckContent(
            config = config,
            rule = rule,
            excuse = excuse,
            screenText = screenText,
            screenshotBase64Jpeg = screenshotBase64
        )

        if (result.consistent) {
            AppRepository.addAuditRecord(
                AuditRecord(
                    packageName = rule.packageName,
                    appName = rule.appName,
                    eventType = AuditEventType.SPOT_CHECK_PASS,
                    userExcuse = excuse,
                    screenSummary = screenText.take(120),
                    usedVision = screenshotBase64 != null,
                    aiVerdict = result.reason,
                    scoreDelta = result.scoreDelta
                )
            )
            // Schedule next random spot check if still within temporary grant
            val now = System.currentTimeMillis()
            if (_runtime.value.temporaryGrantUntilMs > now + 60_000L) {
                val minSec = (rule.checkIntervalMinMin.coerceAtLeast(1)) * 60
                val maxSec = (rule.checkIntervalMinMax.coerceAtLeast(rule.checkIntervalMinMin)) * 60
                val nextDelay = if (maxSec > minSec) Random.nextInt(minSec, maxSec + 1) else minSec
                _runtime.value = _runtime.value.copy(nextSpotCheckAtMs = now + nextDelay * 1000L)
            }
        } else {
            val strikes = _runtime.value.strikeCount + 1
            _runtime.value = _runtime.value.copy(strikeCount = strikes)
            if (strikes == 1) {
                AppRepository.addAuditRecord(
                    AuditRecord(
                        packageName = rule.packageName,
                        appName = rule.appName,
                        eventType = AuditEventType.SPOT_CHECK_WARN,
                        userExcuse = excuse,
                        screenSummary = screenText.take(120),
                        usedVision = screenshotBase64 != null,
                        aiVerdict = result.reason,
                        scoreDelta = result.scoreDelta
                    )
                )
                overlay.showWarningCard(
                    appName = rule.appName,
                    verdict = result.reason,
                    scoreDelta = result.scoreDelta,
                    onContinue = {},
                    onReturnToTask = {}
                )
            } else {
                AppRepository.addAuditRecord(
                    AuditRecord(
                        packageName = rule.packageName,
                        appName = rule.appName,
                        eventType = AuditEventType.HARD_BLOCK,
                        userExcuse = excuse,
                        screenSummary = screenText.take(120),
                        usedVision = screenshotBase64 != null,
                        aiVerdict = "连续言行不符：${result.reason}",
                        scoreDelta = (result.scoreDelta - 3).coerceAtLeast(-15)
                    )
                )
                triggerHardBlock(rule, "刚才不小心滑到别的内容啦，先休息一下换换节奏吧：${result.reason}")
            }
        }
    }

    fun previewSilentPassPill() {
        overlay.showSilentPassPill("B站", 12, "识别为学习内容")
    }

    fun previewTimeoutExcuseOverlay() {
        val rule = AppRepository.state.value.rules.firstOrNull() ?: return
        promptTimeoutExcuse(rule)
    }

    private fun triggerHardBlock(rule: AppRule, reason: String) {
        monitorJob?.cancel()
        monitorJob = null
        overlayShowingForSession = true
        _runtime.value = _runtime.value.copy(
            statusText = "正在提醒休息：${rule.appName}"
        )
        overlay.showHardBlockOverlay(
            appName = rule.appName,
            reason = reason,
            unfinishedPreview = unfinishedTasksPreview(),
            onSubmitExcuse = { excuse, setFeedback ->
                scope.launch {
                    val snapshot = AppRepository.state.value
                    val usedMin = AppRepository.getTodayUsageSeconds(rule.packageName) / 60
                    val review = OpenAiClient.reviewTimeoutExcuse(
                        config = snapshot.aiConfig,
                        rule = rule,
                        excuse = excuse,
                        usedTodayMin = usedMin,
                        unfinishedTasks = snapshot.tasks
                    )
                    AppRepository.addAuditRecord(
                        AuditRecord(
                            packageName = rule.packageName,
                            appName = rule.appName,
                            eventType = if (review.approved) AuditEventType.EXCUSE_APPROVED else AuditEventType.EXCUSE_REJECTED,
                            userExcuse = excuse,
                            aiVerdict = review.reply,
                            scoreDelta = review.scoreDelta
                        )
                    )
                    if (review.approved) {
                        val now = System.currentTimeMillis()
                        val grantMs = review.grantedMinutes * 60_000L
                        _runtime.value = _runtime.value.copy(
                            temporaryGrantUntilMs = now + grantMs,
                            temporaryGrantExcuse = excuse,
                            statusText = "${rule.appName} 已临时放行 ${review.grantedMinutes} 分钟"
                        )
                        overlayShowingForSession = false
                        overlay.dismiss()
                    } else {
                        setFeedback("AI 建议：${review.reply}")
                    }
                }
            }
        )
    }
}
