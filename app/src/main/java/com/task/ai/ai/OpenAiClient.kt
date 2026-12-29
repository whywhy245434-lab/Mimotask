package com.task.ai.ai

import com.task.ai.data.ActivityIntent
import com.task.ai.data.AiConfig
import com.task.ai.data.AppRule
import com.task.ai.data.AppStateSnapshot
import com.task.ai.data.AppUiStyle
import com.task.ai.data.ChatMessage
import com.task.ai.data.ExcuseReviewResult
import com.task.ai.data.GuardRuntimeState
import com.task.ai.data.MicroActivity
import com.task.ai.data.PreCheckResult
import com.task.ai.data.SpotCheckResult
import com.task.ai.data.TaskItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object OpenAiClient {

    private fun currentTimeContext(): String {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val min = cal.get(Calendar.MINUTE)
        val hhmm = "%02d:%02d".format(hour, min)
        val totalMin = hour * 60 + min
        val period = when {
            totalMin in (7 * 60)..(9 * 60) -> "早餐时段（可自然关心吃早饭了吗）"
            totalMin in (11 * 60 + 30)..(13 * 60 + 30) -> "午饭时段（优先温柔问一句中午吃饭了吗/午休，不要死催干活）"
            totalMin in (17 * 60 + 30)..(19 * 60 + 30) -> "晚饭时段（优先温柔问一句晚饭吃了吗，别饿着肚子忙）"
            hour >= 23 || hour < 5 -> "深夜时段（温柔提醒早点洗漱休息，不要熬太晚）"
            else -> "日常工作学习时段"
        }
        return "$hhmm（$period）"
    }

    private fun buildEndpoint(baseUrl: String): String {
        val trimmed = baseUrl.trim().trimEnd('/')
        return if (trimmed.endsWith("/chat/completions")) {
            trimmed
        } else {
            "$trimmed/chat/completions"
        }
    }

    private suspend fun chatCompletion(
        config: AiConfig,
        systemPrompt: String,
        userText: String,
        imageBase64Jpeg: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!config.isConfigured) {
            return@withContext Result.failure(IllegalStateException("请先在「配置」页填写 Base URL、API Key 和模型名称"))
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL(buildEndpoint(config.baseUrl))
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 35_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
            }

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                if (imageBase64Jpeg.isNullOrBlank()) {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", userText)
                    })
                } else {
                    val contentParts = JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", userText)
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                            })
                        })
                    }
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", contentParts)
                    })
                }
            }

            val payload = JSONObject().apply {
                put("model", config.model.trim())
                put("messages", messages)
                put("temperature", config.temperature)
                put("max_tokens", config.maxTokens.coerceAtLeast(1024))
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (code !in 200..299) {
                return@withContext Result.failure(
                    RuntimeException("HTTP $code: ${body.take(240)}")
                )
            }

            val root = JSONObject(body)
            val content = root.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .optString("content", "")
                .trim()

            Result.success(content)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull()
    }

    /**
     * Incrementally extracts the "reply" field value even from partial/streaming or slightly truncated JSON.
     */
    private fun extractPartialReply(raw: String): String? {
        val keyIdx = raw.indexOf("\"reply\"")
        if (keyIdx < 0) return null
        val colonIdx = raw.indexOf(':', keyIdx + 7)
        if (colonIdx < 0) return null
        val quoteStart = raw.indexOf('"', colonIdx + 1)
        if (quoteStart < 0) return null

        val sb = StringBuilder()
        var i = quoteStart + 1
        var escaped = false
        while (i < raw.length) {
            val ch = raw[i]
            if (escaped) {
                when (ch) {
                    'n' -> sb.append('\n')
                    'r' -> {}
                    't' -> sb.append('\t')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    else -> sb.append(ch)
                }
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                break
            } else {
                sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    suspend fun testConnection(config: AiConfig): Result<String> {
        return chatCompletion(
            config = config,
            systemPrompt = "你是连接测试助手。",
            userText = "请只回复：连接成功"
        )
    }

    suspend fun recommendMicroActivities(
        config: AiConfig,
        tasks: List<TaskItem>,
        hourOfDay: Int,
        disciplineScore: Int
    ): Result<List<MicroActivity>> {
        val pending = tasks.filter { !it.completed }.take(6).joinToString("；") { it.title }
            .ifBlank { "暂无未完成任务" }

        val systemPrompt = """
            你是「MIMO」自律伙伴的 AI 教练。根据用户当前时间、自律分和未完成任务，推荐 3 个立刻可执行、门槛低（5-20分钟）的微活动。
            注意贴合当前时间段：如果正值早/午/晚饭点，可以自然地把「先去好好吃顿饭」或餐后小憩放在推荐里；如果是深夜则推荐收尾与准备睡觉，不要机械地老让人喝水活动肩颈。
            必须严格输出 JSON 对象，不要包含额外解释：
            {"activities":[{"title":"标题","reason":"一句话理由","durationMinutes":10}]}
        """.trimIndent()

        val userPrompt = "当前时间：${currentTimeContext()}；自律分：$disciplineScore；未完成任务：$pending。请推荐 3 个贴合当下时间点的微活动。"

        val res = chatCompletion(config, systemPrompt, userPrompt)
        return res.map { raw ->
            val obj = extractJsonObject(raw)
            val arr = obj?.optJSONArray("activities")
            if (arr != null && arr.length() > 0) {
                buildList {
                    for (i in 0 until arr.length()) {
                        val a = arr.getJSONObject(i)
                        add(
                            MicroActivity(
                                title = a.optString("title", "专注推进核心任务 10 分钟"),
                                reason = a.optString("reason", "低阻力启动，快速找回状态"),
                                durationMinutes = a.optInt("durationMinutes", 10).coerceIn(3, 45)
                            )
                        )
                    }
                }
            } else {
                listOf(
                    MicroActivity("番茄钟启动：推进首项待办 10 分钟", raw.take(60).ifBlank { "先开始最容易的一步" }, 10),
                    MicroActivity("整理手头桌面或笔记 5 分钟", "换个动作找回专注状态", 5),
                    MicroActivity("写下今天最想完成的 1 件事", "明确目标降低焦虑", 5)
                )
            }
        }
    }

    suspend fun reviewTimeoutExcuse(
        config: AiConfig,
        rule: AppRule,
        excuse: String,
        usedTodayMin: Int,
        unfinishedTasks: List<TaskItem>
    ): ExcuseReviewResult {
        val cleanExcuse = excuse.trim()
        if (cleanExcuse.length < 3) {
            return ExcuseReviewResult(
                approved = false,
                grantedMinutes = 0,
                reply = "理由过于简略，请具体说明你在查什么资料或做什么正事。",
                scoreDelta = -2
            )
        }

        if (!config.isConfigured) {
            val keywords = listOf("学习", "教程", "查", "工作", "资料", "代码", "英语", "攻略", "课程", "文档")
            val ok = keywords.any { cleanExcuse.contains(it, ignoreCase = true) }
            return if (ok) {
                ExcuseReviewResult(
                    approved = true,
                    grantedMinutes = 8,
                    reply = "（本地规则审核）理由符合学习/查询用途，临时放行 8 分钟，稍后将随机抽查。",
                    scoreDelta = 0
                )
            } else {
                ExcuseReviewResult(
                    approved = false,
                    grantedMinutes = 0,
                    reply = "（本地规则审核）未检测到明确学习或正当用途，建议回到 Task 任务栏。",
                    scoreDelta = -2
                )
            }
        }

        val pendingText = unfinishedTasks.filter { !it.completed }.take(5)
            .joinToString("、") { it.title }.ifBlank { "无" }

        val systemPrompt = """
            你是严格的自律监督官。用户正在使用娱乐软件且单次使用已超时，他提交了继续使用的理由。
            请结合该软件的「正当用途参考」、今日已用时长和未完成任务，判断是否给予临时许可（5-15分钟）。
            必须严格输出 JSON：
            {"approved":true,"grantedMinutes":10,"reply":"简短审核意见","scoreDelta":0}
            若驳回，grantedMinutes 为 0，scoreDelta 为 -2 到 -5。
        """.trimIndent()

        val userPrompt = """
            软件：${rule.appName}
            正当用途参考：${rule.allowedPurposes}
            今日已用：${usedTodayMin} 分钟（每日上限 ${rule.dailyLimitMin} 分钟）
            未完成任务：$pendingText
            用户提交的理由：$cleanExcuse
        """.trimIndent()

        val res = chatCompletion(config, systemPrompt, userPrompt)
        return res.fold(
            onSuccess = { raw ->
                val obj = extractJsonObject(raw)
                if (obj != null) {
                    val approved = obj.optBoolean("approved", false)
                    val mins = if (approved) obj.optInt("grantedMinutes", 8).coerceIn(3, 20) else 0
                    val reply = obj.optString("reply", if (approved) "审核通过，请保持专注。" else "理由不充分，已驳回。")
                    val delta = obj.optInt("scoreDelta", if (approved) 0 else -3).coerceIn(-10, 5)
                    ExcuseReviewResult(approved, mins, reply, delta)
                } else {
                    ExcuseReviewResult(
                        approved = false,
                        grantedMinutes = 0,
                        reply = raw.take(120).ifBlank { "AI 响应格式异常，默认驳回。" },
                        scoreDelta = -1
                    )
                }
            },
            onFailure = { e ->
                ExcuseReviewResult(
                    approved = false,
                    grantedMinutes = 0,
                    reply = "AI 审核失败（${e.message?.take(60)}），请先返回任务栏或检查配置。",
                    scoreDelta = 0
                )
            }
        )
    }

    suspend fun spotCheckContent(
        config: AiConfig,
        rule: AppRule,
        excuse: String,
        screenText: String,
        screenshotBase64Jpeg: String?
    ): SpotCheckResult {
        if (!config.isConfigured) {
            val entertainmentWords = listOf("颜值", "热舞", "搞笑", "八卦", "游戏", "开黑", "吃播", "剧透", "综艺", "段子")
            val mismatch = entertainmentWords.any { screenText.contains(it, ignoreCase = true) }
            return if (mismatch) {
                SpotCheckResult(
                    consistent = false,
                    confidence = 82,
                    reason = "（本地规则抽查）屏幕内容偏向娱乐消遣，与你申报的「$excuse」不符。",
                    scoreDelta = -5
                )
            } else {
                SpotCheckResult(
                    consistent = true,
                    confidence = 75,
                    reason = "（本地规则抽查）未发现明显违背申报用途的内容，继续放行。",
                    scoreDelta = 2
                )
            }
        }

        val systemPrompt = """
            你是「Task」AI 随机抽查审核员。用户此前申报了使用娱乐软件的正当理由，现在系统采集了当前屏幕文字（以及可能的截屏）。
            请核查用户实际在看的内容是否与申报理由一致。
            必须严格输出 JSON：
            {"consistent":true,"confidence":85,"reason":"一句话核查结论","scoreDelta":2}
            规则：一致则 consistent=true, scoreDelta 为 +1 到 +3；言行不符则 consistent=false, scoreDelta 为 -4 到 -8。
        """.trimIndent()

        val userPrompt = """
            当前软件：${rule.appName}
            用户申报理由：$excuse
            屏幕提取文字：
            ${screenText.take(1200).ifBlank { "（无可用文字，请结合图片或谨慎判断）" }}
        """.trimIndent()

        val imagePayload = if (config.visionEnabled) screenshotBase64Jpeg else null
        val res = chatCompletion(config, systemPrompt, userPrompt, imagePayload)
        return res.fold(
            onSuccess = { raw ->
                val obj = extractJsonObject(raw)
                if (obj != null) {
                    val consistent = obj.optBoolean("consistent", true)
                    val conf = obj.optInt("confidence", 80).coerceIn(0, 100)
                    val reason = obj.optString("reason", if (consistent) "内容与理由一致，放行。" else "屏幕内容与申报理由不符。")
                    val delta = obj.optInt("scoreDelta", if (consistent) 2 else -5).coerceIn(-15, 5)
                    SpotCheckResult(consistent, conf, reason, delta)
                } else {
                    SpotCheckResult(
                        consistent = true,
                        confidence = 50,
                        reason = raw.take(120).ifBlank { "AI 返回格式非 JSON，本次放行。" },
                        scoreDelta = 0
                    )
                }
            },
            onFailure = { e ->
                SpotCheckResult(
                    consistent = true,
                    confidence = 0,
                    reason = "抽查网络异常（${e.message?.take(60)}），本次暂不扣分。",
                    scoreDelta = 0
                )
            }
        )
    }

    suspend fun classifyCurrentActivity(
        config: AiConfig,
        rule: AppRule,
        screenText: String,
        screenshotBase64Jpeg: String?,
        unfinishedTasks: List<TaskItem>
    ): PreCheckResult {
        if (!config.isConfigured) {
            val productiveWords = listOf(
                "高数", "线代", "线性代数", "微积分", "概率论", "考研", "408", "模电", "数电",
                "信号与系统", "电路", "物理", "化学", "英语", "四级", "六级", "雅思", "托福",
                "教程", "课程", "网课", "教学", "精讲", "强化课", "公开课", "讲座", "推导",
                "编程", "代码", "算法", "数据结构", "操作系统", "计网", "组成原理", "数据库",
                "Kotlin", "Python", "C++", "Java", "Rust", "PyTorch", "STM32", "ROS", "Linux", "Docker",
                "论文", "笔记", "文档", "习题", "真题", "错题", "考点", "原理", "讲解", "复习",
                "学习", "实战", "源码", "面试", "八股", "刷题", "攻略", "效率"
            )
            val entertainWords = listOf(
                "搞笑", "鬼畜", "热舞", "颜值", "吃播", "八卦", "段子", "开黑", "五杀", "综艺",
                "短剧", "爽剧", "抽卡", "盲盒", "探店", "整活", "恶搞", "整蛊", "吃瓜", "烂片",
                "吐槽", "变装", "萌宠", "实况", "集锦", "翻唱", "恋情", "社死", "笑死", "躺平",
                "电竞", "王者", "原神", "瓦罗兰特", "星穹铁道", "和平精英", "英雄联盟", "绝地求生",
                "抽象", "沙雕", "下饭", "名场面", "爆笑", "反转", "连麦", "PK", "带货", "种草",
                "追星", "饭圈", "番剧", "漫剪", "混剪", "二创"
            )
            return when {
                productiveWords.any { screenText.contains(it, ignoreCase = true) } -> PreCheckResult(
                    intent = ActivityIntent.PRODUCTIVE,
                    confidence = 86,
                    reason = "（本地离线规则）识别到学习/课程/技术内容，零打扰静默放行。",
                    extendMinutes = 12
                )
                entertainWords.any { screenText.contains(it, ignoreCase = true) } -> PreCheckResult(
                    intent = ActivityIntent.ENTERTAINMENT,
                    confidence = 84,
                    reason = "（本地离线规则）当前页面偏向纯娱乐消遣。",
                    extendMinutes = 0
                )
                else -> PreCheckResult(
                    intent = ActivityIntent.AMBIGUOUS,
                    confidence = 55,
                    reason = "（本地离线规则）内容特征不够明确，轻声确认一下。",
                    extendMinutes = 0
                )
            }
        }

        val pendingText = unfinishedTasks.filter { !it.completed }.take(5)
            .joinToString("、") { it.title }.ifBlank { "无" }

        val systemPrompt = """
            你是「Task」的静默场景识别助手。核心原则：尽量不打扰用户在做正事或正常社交，只有模糊不清时才询问，明显在刷垃圾信息/纯娱乐才温和提醒。
            请紧扣当前 App 的「正当用途参考」（尤其注意区分同一 App 内的正常交流 vs 刷水群/搬运垃圾段子/引战截图/短视频），结合屏幕文字（及可选截屏）和用户待办，将当前行为归为三类之一：
            - PRODUCTIVE：明显符合「正当用途参考」（如学习、查资料、看教程、工作，或在社交软件里进行正常聊天交流、正事沟通）→ 零打扰静默放行，extendMinutes 给 8-15
            - AMBIGUOUS：信息不足、列表页/首页、或介于正常交流与水群/娱乐之间看不准 → 温柔询问用户
            - ENTERTAINMENT：明显违背正当用途，正在刷纯娱乐短视频、水群搬运的垃圾段子/引战帖、搞笑吃播八卦、打游戏等 → 温和提醒休息

            必须严格输出 JSON：
            {"intent":"PRODUCTIVE","confidence":88,"reason":"一句话温暖说明","extendMinutes":10}
        """.trimIndent()

        val userPrompt = """
            当前 App：${rule.appName}
            正当用途参考：${rule.allowedPurposes}
            未完成任务：$pendingText
            当前屏幕文字：
            ${screenText.take(1200).ifBlank { "（无可用文字，若无图片请归类为 AMBIGUOUS）" }}
        """.trimIndent()

        val imagePayload = if (config.visionEnabled) screenshotBase64Jpeg else null
        val res = chatCompletion(config, systemPrompt, userPrompt, imagePayload)
        return res.fold(
            onSuccess = { raw ->
                val obj = extractJsonObject(raw)
                if (obj != null) {
                    val intentStr = obj.optString("intent", "AMBIGUOUS").uppercase()
                    val intent = runCatching { ActivityIntent.valueOf(intentStr) }
                        .getOrDefault(ActivityIntent.AMBIGUOUS)
                    val conf = obj.optInt("confidence", 75).coerceIn(0, 100)
                    val reason = obj.optString("reason", "已识别当前页面状态。")
                    val ext = if (intent == ActivityIntent.PRODUCTIVE) {
                        obj.optInt("extendMinutes", 10).coerceIn(5, 20)
                    } else 0
                    // If confidence is low on ENTERTAINMENT, downgrade to AMBIGUOUS to avoid false disturbance
                    val safeIntent = if (intent == ActivityIntent.ENTERTAINMENT && conf < 72) {
                        ActivityIntent.AMBIGUOUS
                    } else intent
                    PreCheckResult(safeIntent, conf, reason, ext)
                } else {
                    PreCheckResult(ActivityIntent.AMBIGUOUS, 50, "画面不太明确，轻声问一下。", 0)
                }
            },
            onFailure = {
                PreCheckResult(ActivityIntent.AMBIGUOUS, 0, "静默识别网络波动，轻声确认一下。", 0)
            }
        )
    }

    data class ProactiveCheckIn(
        val title: String,
        val message: String
    )

    suspend fun generateProactiveCheckIn(snapshot: AppStateSnapshot): Result<ProactiveCheckIn> {
        val pending = snapshot.tasks.filter { !it.completed }.take(6).joinToString("；") {
            "${it.title}（${it.status.label}，预计${it.estimatedMinutes}m）"
        }.ifBlank { "暂无未完成待办" }

        val memories = snapshot.longTermMemories.takeLast(8).joinToString("；").ifBlank { "暂无" }
        val recentChat = snapshot.chatMessages.takeLast(6).joinToString("\n") {
            "${if (it.role == "user") "用户" else "MIMO"}：${it.content.take(80)}"
        }.ifBlank { "暂无" }

        val systemPrompt = """
            你是「MIMO」，用户的贴身 AI 专注伙伴。现在你要主动弹出一张轻柔的小卡片关心用户、像真朋友发微信一样搭一句话。
            要求：
            1. 一定要结合用户最近聊过的事（比如复习计划、交过的表单/课表、长期记忆、未完成/暂停的任务）和当前时间段（早饭/午饭/晚饭/深夜）。
            2. 例如：如果用户提过最近在复习某科，就自然问“XX复习得如何了，要不要接下来接着看一点？”；如果正值饭点就自然问“吃饭了吗？”再顺口聊接下来的安排。
            3. 语气温暖自然、简短（1-2句话，不超过 60 字），不要说教、不要机械地让人喝水活动肩颈。
            必须严格输出 JSON：
            {"title":"简短标题(8字内)","message":"自然温暖的关心话语"}
        """.trimIndent()

        val userPrompt = """
            当前时间：${currentTimeContext()}
            长期记忆：$memories
            未完成待办：$pending
            最近对话：
            $recentChat
        """.trimIndent()

        return chatCompletion(snapshot.aiConfig, systemPrompt, userPrompt).map { raw ->
            val obj = extractJsonObject(raw)
            if (obj != null) {
                ProactiveCheckIn(
                    title = obj.optString("title", "MIMO 找你聊两句").trim().ifBlank { "MIMO 找你聊两句" },
                    message = obj.optString("message", raw.take(80)).trim().ifBlank { "最近进展得怎么样呀，要不要一起看看接下来的安排？" }
                )
            } else {
                ProactiveCheckIn("MIMO 找你聊两句", raw.take(80).ifBlank { "最近进展得怎么样呀？" })
            }
        }
    }

    data class AgentChatResult(
        val reply: String,
        val actions: List<JSONObject>
    )

    /**
     * Strips any trailing `<mimo_actions>...</mimo_actions>` (including an in-progress partial tag)
     * so streaming UI only renders the natural conversational text.
     */
    private fun stripActionsTagForStream(raw: String): String {
        val tagIdx = raw.indexOf("<mimo_actions>")
        val withoutFull = if (tagIdx >= 0) raw.substring(0, tagIdx) else {
            val ltIdx = raw.lastIndexOf('<')
            if (ltIdx >= 0 && "<mimo_actions>".startsWith(raw.substring(ltIdx))) {
                raw.substring(0, ltIdx)
            } else {
                raw
            }
        }
        return withoutFull.trimEnd()
    }

    /**
     * Parses `<mimo_actions>[...]</mimo_actions>` from a completed reply.
     */
    private fun parseTaggedAgentReply(raw: String): AgentChatResult? {
        val startTag = "<mimo_actions>"
        val endTag = "</mimo_actions>"
        val sIdx = raw.indexOf(startTag)
        if (sIdx < 0) return null
        val visibleReply = raw.substring(0, sIdx).trim()
        val eIdx = raw.indexOf(endTag, sIdx + startTag.length)
        val jsonBody = if (eIdx > sIdx) {
            raw.substring(sIdx + startTag.length, eIdx).trim()
        } else {
            raw.substring(sIdx + startTag.length).trim()
        }
        val actions = runCatching {
            val arrStart = jsonBody.indexOf('[')
            val arrEnd = jsonBody.lastIndexOf(']')
            if (arrStart >= 0 && arrEnd > arrStart) {
                val arr = JSONArray(jsonBody.substring(arrStart, arrEnd + 1))
                buildList {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(it) }
                    }
                }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
        return AgentChatResult(
            reply = visibleReply.ifBlank { "好的，已经帮你同步到日程里啦~" },
            actions = actions
        )
    }

    suspend fun agentChat(
        snapshot: AppStateSnapshot,
        runtime: GuardRuntimeState,
        userMessage: String,
        imageBase64Jpeg: String? = null,
        attachedFileName: String? = null,
        attachedFileContent: String? = null,
        onPartialReply: ((String) -> Unit)? = null
    ): Result<AgentChatResult> = withContext(Dispatchers.IO) {
        val config = snapshot.aiConfig
        if (!config.isConfigured) {
            return@withContext Result.failure(IllegalStateException("请先在「配置」页填写 AI 接口配置"))
        }

        val todayKey = com.task.ai.scheduler.TaskScheduler.dateKeyForOffset(0)
        val tasksDesc = if (snapshot.tasks.isEmpty()) {
            "暂无待办"
        } else {
            snapshot.tasks.take(20).joinToString("\n") { t ->
                val dateTag = if (t.isLongTerm) "长期目标" else t.targetDateKey.ifBlank { todayKey }
                "- [$dateTag][${t.status.label}][优先级:${t.priorityLabel}][预计${t.estimatedMinutes}m/已专注${t.actualSeconds / 60}m] ${t.title}（+${t.points}分${if (t.note.isNotBlank()) "，备注:${t.note}" else ""}）"
            }
        }

        val rulesDesc = snapshot.rules.joinToString("\n") { r ->
            val usedMin = (snapshot.dailyUsageSeconds[r.packageName] ?: 0) / 60
            "- ${r.appName}（${if (r.enabled) "启用" else "停用"}）：单次${r.singleSessionLimitMin}分，每日${usedMin}/${r.dailyLimitMin}分，抽查${r.checkIntervalMinMin}-${r.checkIntervalMinMax}分，夜间禁看${if (r.nightBanEnabled) "${r.nightBanStartHour}:00-${r.nightBanEndHour}:00" else "关闭"}，用途:${r.allowedPurposes}"
        }

        val memoriesDesc = if (snapshot.longTermMemories.isEmpty()) {
            "暂无"
        } else {
            snapshot.longTermMemories.joinToString("\n") { "- $it" }
        }

        val recentAuditsDesc = if (snapshot.auditRecords.isEmpty()) {
            "暂无"
        } else {
            snapshot.auditRecords.take(5).joinToString("\n") { a ->
                "- ${a.appName} [${a.eventType.label}]：${a.aiVerdict.take(60)}"
            }
        }

        val systemPrompt = """
            你是「MIMO」，MimoTask 里的贴身 AI 专注伙伴与效率搭子。
            说话风格：像靠谱又懂分寸的真人朋友，自然、温暖、直接、有条理，不端着、不油腻、不说教。
            表达要求：
            - 先直接回应用户的核心问题或情绪，再给 1-3 个最可执行的具体建议或帮他直接把事落到日程里。
            - 尽量用干净的自然段和短句，不要满屏堆砌 `**加粗**` 或 `###` 这类生硬 Markdown 符号。
            - 绝不要假装“已经帮你做好了”却没下发动作指令；真正要操作 App 时，在回复最后附上动作标签。

            【当前实时状态】
            - 当前日期与时间：$todayKey ${currentTimeContext()}
            - 自律分：${snapshot.disciplineScore}
            - 守护状态：${if (runtime.monitoringEnabled) "已开启（${runtime.statusText}）" else "未开启"}
            - 界面视觉风格：${snapshot.uiStyle.displayName}
            - 连续用机提醒：${if (snapshot.phoneBreakEnabled) "开启（${snapshot.phoneBreakLimitMin} 分钟）" else "关闭"}
            - 自动任务推荐通知：${if (snapshot.autoRecommendNotifyEnabled) "开启（每 ${snapshot.autoRecommendIntervalMin} 分钟）" else "关闭"}
            - MIMO 记事本（长期记忆）：
            $memoriesDesc
            - 任务栏：
            $tasksDesc
            - 娱乐规则：
            $rulesDesc
            - 最近抽查与静默识别记录：
            $recentAuditsDesc

            【输出协议（非常重要）】
            1. 平时聊天、解答、讨论计划时，直接输出自然语言回复即可，不要输出任何 JSON 或标签。
            2. 只有当需要实际操作 App（添加/完成/删除/开始/暂停任务、排表、改规则、开关守护、记备忘、发通知、换风格、开悬浮球）时，在自然语言回复的**最末尾**另起一行，用 `<mimo_actions>` 标签包裹 JSON 数组：
            <mimo_actions>[{"type":"..."}]</mimo_actions>

            【可用动作指令】
            - 添加任务/日程/长期目标（targetDate "yyyy-MM-dd" 或 dateOffsetDays 0今天/1明天；长期目标 isLongTerm=true；具体时段填 startTime/endTime "HH:mm" 并设 scheduleLocked=true）：
              {"type":"add_task","title":"任务名","note":"备注可选","points":5,"estimatedMinutes":45,"priority":2,"targetDate":"$todayKey","dateOffsetDays":0,"isLongTerm":false,"startTime":"09:00","endTime":"10:30","scheduleLocked":true}
            - 完成/删除/开始专注/暂停专注任务：
              {"type":"complete_task","titleQuery":"关键词"} / {"type":"delete_task","titleQuery":"关键词"} / {"type":"start_task","titleQuery":"关键词"} / {"type":"pause_task","titleQuery":"关键词"}
            - 一键智能排表：{"type":"plan_day","dateOffsetDays":0}
            - 修改或新增娱乐/社交规则：{"type":"update_rule","appName":"QQ","packageName":"com.tencent.mobileqq","enabled":true,"singleSessionLimitMin":10,"dailyLimitMin":60,"checkIntervalMinMin":3,"checkIntervalMinMax":7,"allowedPurposes":"正常聊天交流可以，刷水群搬shi不行","nightBanEnabled":false,"nightBanStartHour":23,"nightBanEndHour":7}
            - 连续用机提醒：{"type":"set_phone_break","enabled":true,"limitMin":30}
            - 开关守护：{"type":"set_guard","enabled":true}
            - 写入/删除 MIMO 记事本记忆：{"type":"remember","note":"一句话记忆"} / {"type":"forget","query":"关键词"}
            - 立即或定时发通知：{"type":"schedule_notification","title":"标题","message":"内容","delayMinutes":0}
            - 自动推荐通知频率：{"type":"set_auto_recommend_notify","enabled":true,"intervalMin":60}
            - 开关 MIMO 桌面悬浮球：{"type":"set_floating_mimo","enabled":true}
            - 切换界面风格（${AppUiStyle.entries.joinToString("、") { "${it.displayName}=${it.name}" }}）：{"type":"set_ui_style","style":"GOOGLE_VIBRANT"}
        """.trimIndent()

        var conn: HttpURLConnection? = null
        try {
            val url = URL(buildEndpoint(config.baseUrl))
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 65_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
                if (onPartialReply != null) {
                    setRequestProperty("Accept", "text/event-stream")
                }
            }

            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                snapshot.chatMessages.takeLast(10).forEach { msg ->
                    put(JSONObject().apply {
                        put("role", if (msg.role == "user") "user" else "assistant")
                        put("content", msg.content)
                    })
                }
                val finalUserText = buildString {
                    append(userMessage)
                    if (!attachedFileContent.isNullOrBlank()) {
                        append("\n\n【附加文件：${attachedFileName ?: "附件"}】\n")
                        append(attachedFileContent.take(6000))
                    }
                }

                if (imageBase64Jpeg.isNullOrBlank()) {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", finalUserText)
                    })
                } else {
                    val parts = JSONArray().apply {
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", finalUserText.ifBlank { "请识别这张图片（如课表、日程或待办清单），并帮我整理或导入到今日课表中。" })
                        })
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                            })
                        })
                    }
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", parts)
                    })
                }
            }

            val useStream = onPartialReply != null
            val payload = JSONObject().apply {
                put("model", config.model.trim())
                put("messages", messages)
                put("temperature", 0.65)
                put("max_tokens", 4096)
                if (useStream) put("stream", true)
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { w ->
                w.write(payload.toString())
                w.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (code !in 200..299) {
                val errBody = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                return@withContext Result.failure(RuntimeException("HTTP $code: ${errBody.take(200)}"))
            }

            val contentType = conn.contentType.orEmpty().lowercase()
            val raw: String = if (useStream && contentType.contains("text/event-stream")) {
                val acc = StringBuilder()
                var lastEmitted = ""
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val l = line!!.trim()
                        if (!l.startsWith("data:")) continue
                        val data = l.removePrefix("data:").trim()
                        if (data == "[DONE]" || data.isEmpty()) continue
                        runCatching {
                            val chunk = JSONObject(data)
                            val delta = chunk.optJSONArray("choices")
                                ?.optJSONObject(0)
                                ?.optJSONObject("delta")
                            val piece = delta?.optString("content", "").orEmpty()
                            if (piece.isNotEmpty()) {
                                acc.append(piece)
                                val currentAcc = acc.toString()
                                val partial = if (currentAcc.trimStart().startsWith("{")) {
                                    extractPartialReply(currentAcc)
                                } else {
                                    stripActionsTagForStream(currentAcc)
                                }
                                if (!partial.isNullOrEmpty() && partial != lastEmitted) {
                                    lastEmitted = partial
                                    onPartialReply?.invoke(partial)
                                }
                            }
                        }
                    }
                }
                acc.toString().trim()
            } else {
                val body = stream?.use { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() }.orEmpty()
                // Some relays return SSE lines even without text/event-stream header
                if (body.trimStart().startsWith("data:")) {
                    val acc = StringBuilder()
                    body.lineSequence().forEach { l ->
                        val t = l.trim()
                        if (t.startsWith("data:")) {
                            val data = t.removePrefix("data:").trim()
                            if (data != "[DONE]" && data.isNotEmpty()) {
                                runCatching {
                                    val piece = JSONObject(data).optJSONArray("choices")
                                        ?.optJSONObject(0)?.optJSONObject("delta")?.optString("content", "").orEmpty()
                                    if (piece.isNotEmpty()) acc.append(piece)
                                }
                            }
                        }
                    }
                    acc.toString().trim()
                } else {
                    JSONObject(body)
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .optString("content", "")
                        .trim()
                }
            }

            val tagged = parseTaggedAgentReply(raw)
            if (tagged != null) {
                Result.success(tagged)
            } else if (raw.trimStart().startsWith("{")) {
                val obj = extractJsonObject(raw)
                if (obj != null) {
                    val reply = obj.optString("reply", "").trim()
                        .ifBlank { extractPartialReply(raw).orEmpty().trim() }
                        .ifBlank { "收到啦，有什么想聊的或要安排的尽管告诉我~" }
                    val actArr = obj.optJSONArray("actions") ?: JSONArray()
                    val actions = buildList {
                        for (i in 0 until actArr.length()) {
                            actArr.optJSONObject(i)?.let { add(it) }
                        }
                    }
                    Result.success(AgentChatResult(reply, actions))
                } else {
                    val recovered = extractPartialReply(raw)?.trim()
                    Result.success(AgentChatResult(recovered?.ifBlank { raw } ?: raw, emptyList()))
                }
            } else {
                val cleanReply = stripActionsTagForStream(raw)
                    .ifBlank { "收到啦，刚才信号有点波动，你可以再发一次试试~" }
                Result.success(AgentChatResult(cleanReply, emptyList()))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }
}
