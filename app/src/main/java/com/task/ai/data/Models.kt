package com.task.ai.data

import java.util.UUID

enum class TaskStatus(val label: String) {
    TODO("待开始"),
    IN_PROGRESS("专注中"),
    PAUSED("已暂停"),
    DONE("已完成"),
    SKIPPED("已跳过")
}

data class TaskItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val note: String = "",
    val status: TaskStatus = TaskStatus.TODO,
    val targetDateKey: String = "", // "yyyy-MM-dd", blank defaults to today
    val isLongTerm: Boolean = false,
    val estimatedMinutes: Int = 25,
    val priority: Int = 2, // 1=高, 2=中, 3=低
    val deadlineAt: Long? = null,
    val scheduledStartAt: Long? = null,
    val scheduledEndAt: Long? = null,
    val scheduleLocked: Boolean = false,
    val startedAt: Long? = null,
    val actualSeconds: Int = 0,
    val awardedPoints: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val points: Int = 5,
    val fromAi: Boolean = false,
    val muteFollowUpUntilMs: Long = 0L,
    val followUpAskedForEndMs: Long = 0L
) {
    val completed: Boolean
        get() = status == TaskStatus.DONE

    val priorityLabel: String
        get() = when (priority) {
            1 -> "高"
            3 -> "低"
            else -> "中"
        }

    fun recommendedReAskMinutes(): Int = when {
        priority == 1 || estimatedMinutes >= 60 -> 45
        priority == 2 || estimatedMinutes >= 30 -> 25
        else -> 15
    }
}

data class TaskEvent(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String,
    val taskTitle: String,
    val type: String, // START, PAUSE, COMPLETE, UNDO, SKIP, RESCHEDULE
    val timestamp: Long = System.currentTimeMillis(),
    val detail: String = ""
)

data class MicroActivity(
    val title: String,
    val reason: String,
    val durationMinutes: Int = 10
)

data class AppRule(
    val packageName: String,
    val appName: String,
    val enabled: Boolean = true,
    val singleSessionLimitMin: Int = 10,
    val dailyLimitMin: Int = 45,
    val checkIntervalMinMin: Int = 2,
    val checkIntervalMinMax: Int = 6,
    val allowedPurposes: String = "查找学习资料、技术教程、工具查询或工作参考",
    val nightBanEnabled: Boolean = true,
    val nightBanStartHour: Int = 23,
    val nightBanEndHour: Int = 7
)

data class AiConfig(
    val providerName: String = "智谱免费",
    val baseUrl: String = "https://open.bigmodel.cn/api/paas/v4",
    val apiKey: String = "",
    val model: String = "glm-4-flash",
    val visionEnabled: Boolean = false,
    val temperature: Double = 0.3,
    val maxTokens: Int = 512
) {
    val isConfigured: Boolean
        get() = baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()
}

data class AiProviderPreset(
    val name: String,
    val baseUrl: String,
    val defaultModel: String,
    val supportsVision: Boolean
)

val DEFAULT_AI_PRESETS = listOf(
    AiProviderPreset("智谱免费", "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash", false),
    AiProviderPreset("硅基流动", "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-7B-Instruct", false),
    AiProviderPreset("DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat", false),
    AiProviderPreset("本地 Ollama", "http://127.0.0.1:11434/v1", "qwen2.5:7b", false),
    AiProviderPreset("阿里云百炼", "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus", false),
    AiProviderPreset("OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.0-flash-001", false),
    AiProviderPreset("OpenAI 兼容", "https://api.openai.com/v1", "gpt-4o-mini", false)
)

enum class AuditEventType(val label: String) {
    SILENT_PASS("静默放行"),
    EXCUSE_APPROVED("许可通过"),
    EXCUSE_REJECTED("解释驳回"),
    SPOT_CHECK_PASS("抽查一致"),
    SPOT_CHECK_WARN("轻声提醒"),
    HARD_BLOCK("休息提醒"),
    DRILL("闭环演练")
}

enum class ActivityIntent {
    PRODUCTIVE,
    AMBIGUOUS,
    ENTERTAINMENT
}

data class PreCheckResult(
    val intent: ActivityIntent,
    val confidence: Int,
    val reason: String,
    val extendMinutes: Int
)

data class AuditRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val packageName: String,
    val appName: String,
    val eventType: AuditEventType,
    val userExcuse: String = "",
    val screenSummary: String = "",
    val usedVision: Boolean = false,
    val aiVerdict: String = "",
    val scoreDelta: Int = 0
)

data class ExcuseReviewResult(
    val approved: Boolean,
    val grantedMinutes: Int,
    val reply: String,
    val scoreDelta: Int
)

data class SpotCheckResult(
    val consistent: Boolean,
    val confidence: Int,
    val reason: String,
    val scoreDelta: Int
)

data class GuardRuntimeState(
    val monitoringEnabled: Boolean = false,
    val screenOn: Boolean = true,
    val activePackage: String = "",
    val activeAppName: String = "",
    val sessionSeconds: Int = 0,
    val temporaryGrantUntilMs: Long = 0L,
    val temporaryGrantExcuse: String = "",
    val strikeCount: Int = 0,
    val nextSpotCheckAtMs: Long = 0L,
    val statusText: String = "守护未开启"
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" or "assistant"
    val content: String,
    val actionsExecuted: List<String> = emptyList(),
    val relatedTaskIds: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

enum class AppUiStyle(val displayName: String, val subtitle: String) {
    MINIMAL_GALLERY("极简画廊", "Apple / Linear 质感 · 纯净浅灰白与细描边"),
    GOOGLE_VIBRANT("Google 炫彩", "Material You · 清爽科技蓝与明亮渐变"),
    WARM_PAPER("温润纸感", "Notion 手账风 · 暖米白纸底与陶土点缀"),
    CYBER_NOIR("暗夜极光", "沉浸深色 · 曜石黑底与青紫霓虹渐变")
}

data class AppStateSnapshot(
    val disciplineScore: Int = 80,
    val tasks: List<TaskItem> = emptyList(),
    val taskEvents: List<TaskEvent> = emptyList(),
    val rules: List<AppRule> = defaultAppRules(),
    val auditRecords: List<AuditRecord> = emptyList(),
    val chatMessages: List<ChatMessage> = emptyList(),
    val longTermMemories: List<String> = emptyList(),
    val aiConfig: AiConfig = AiConfig(),
    val dailyUsageSeconds: Map<String, Int> = emptyMap(),
    val usageDateKey: String = "",
    val phoneBreakEnabled: Boolean = true,
    val phoneBreakLimitMin: Int = 45,
    val autoRecommendNotifyEnabled: Boolean = true,
    val autoRecommendIntervalMin: Int = 90,
    val uiStyle: AppUiStyle = AppUiStyle.MINIMAL_GALLERY,
    val lastMorningRefreshDateKey: String = "",
    val guardDesiredEnabled: Boolean = false
)

fun defaultAppRules(): List<AppRule> = listOf(
    AppRule(
        packageName = "com.ss.android.ugc.aweme",
        appName = "抖音",
        singleSessionLimitMin = 8,
        dailyLimitMin = 30,
        checkIntervalMinMin = 2,
        checkIntervalMinMax = 5,
        allowedPurposes = "查找实用教程、做饭/健身指导、特定资料检索"
    ),
    AppRule(
        packageName = "tv.danmaku.bili",
        appName = "B站",
        singleSessionLimitMin = 15,
        dailyLimitMin = 60,
        checkIntervalMinMin = 3,
        checkIntervalMinMax = 8,
        allowedPurposes = "观看课程、编程/英语/专业知识学习视频、技术分享"
    ),
    AppRule(
        packageName = "com.xingin.xhs",
        appName = "小红书",
        singleSessionLimitMin = 8,
        dailyLimitMin = 30,
        checkIntervalMinMin = 2,
        checkIntervalMinMax = 5,
        allowedPurposes = "搜索攻略、学习笔记、效率工具或出行信息"
    ),
    AppRule(
        packageName = "com.google.android.youtube",
        appName = "YouTube",
        singleSessionLimitMin = 15,
        dailyLimitMin = 60,
        checkIntervalMinMin = 3,
        checkIntervalMinMax = 8,
        allowedPurposes = "观看技术讲座、外语学习、课程与文档演示"
    ),
    AppRule(
        packageName = "com.sina.weibo",
        appName = "微博",
        singleSessionLimitMin = 6,
        dailyLimitMin = 20,
        checkIntervalMinMin = 2,
        checkIntervalMinMax = 4,
        allowedPurposes = "查看行业资讯、官方公告或必要消息通知"
    ),
    AppRule(
        packageName = "com.tencent.mobileqq",
        appName = "QQ",
        enabled = false,
        singleSessionLimitMin = 10,
        dailyLimitMin = 60,
        checkIntervalMinMin = 3,
        checkIntervalMinMax = 7,
        allowedPurposes = "正常聊天交流、朋友/工作/学习沟通、查收正事通知；不包含刷水群、看搬运的垃圾段子/引战截图（搬shi）、逛QQ短视频或无意义闲逛",
        nightBanEnabled = false
    ),
    AppRule(
        packageName = "com.tencent.tmgp.sgame",
        appName = "王者荣耀",
        singleSessionLimitMin = 15,
        dailyLimitMin = 40,
        checkIntervalMinMin = 3,
        checkIntervalMinMax = 6,
        allowedPurposes = "完成当日全部核心任务后的限时放松"
    )
)
