package com.task.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.task.ai.ai.OpenAiClient
import com.task.ai.data.AppRepository
import com.task.ai.data.AppStateSnapshot
import com.task.ai.data.AuditEventType
import com.task.ai.data.AuditRecord
import com.task.ai.data.TaskStatus
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AuditScreen(snapshot: AppStateSnapshot) {
    val scope = rememberCoroutineScope()
    val defaultRule = snapshot.rules.firstOrNull()
    var excuseInput by remember { mutableStateOf("我在 B站 看 Kotlin Jetpack Compose 教程") }
    var screenInput by remember { mutableStateOf("【搞笑合集】深夜刷到停不下来的沙雕段子 评论区 2.3万") }
    var drillBusy by remember { mutableStateOf(false) }
    var drillOutput by remember { mutableStateOf("") }
    var drillStrikes by remember { mutableIntStateOf(0) }
    var newMemoryInput by remember { mutableStateOf("") }

    val timeFmt = remember { SimpleDateFormat("MM-dd HH:mm:ss", Locale.getDefault()) }
    val tokens = LocalTaskStyleTokens.current
    val startOfTodayMs = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayRecords = remember(snapshot.auditRecords, startOfTodayMs) {
        snapshot.auditRecords.filter { it.timestamp >= startOfTodayMs }
    }
    val silentPassCount = todayRecords.count { it.eventType == AuditEventType.SILENT_PASS }
    val gentlePullBackCount = todayRecords.count {
        it.eventType == AuditEventType.HARD_BLOCK ||
            it.eventType == AuditEventType.SPOT_CHECK_WARN ||
            it.eventType == AuditEventType.EXCUSE_REJECTED
    }
    val todayFocusMinutes = remember(snapshot.tasks) {
        val nowMs = System.currentTimeMillis()
        snapshot.tasks.sumOf { t ->
            val extra = if (t.status == TaskStatus.IN_PROGRESS && t.startedAt != null) {
                ((nowMs - t.startedAt) / 1000L).toInt().coerceAtLeast(0)
            } else 0
            t.actualSeconds + extra
        } / 60
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // Today's Focus Guard Stats Card
        item {
            Surface(
                shape = RoundedCornerShape(tokens.cardCornerRadius),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(tokens.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "今日护航战绩",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "自律分 ${snapshot.disciplineScore}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GuardMetricCell(
                            value = "${silentPassCount} 次",
                            label = "学习静默放行",
                            accent = TaskPalette.MintSuccess,
                            modifier = Modifier.weight(1f)
                        )
                        GuardMetricCell(
                            value = "${gentlePullBackCount} 次",
                            label = "温柔拉回",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        GuardMetricCell(
                            value = "${todayFocusMinutes}m",
                            label = "今日专注",
                            accent = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // MIMO Notepad & Long-Term Memory Space
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "MIMO 记事本 & 长期记忆（${snapshot.longTermMemories.size}）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "MIMO 会在聊天中自动记录你的复习进度、偏好与备忘（每天早 6:00 也会结合记事本刷新今日安排），你也可以手动增删。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newMemoryInput,
                            onValueChange = { newMemoryInput = it },
                            label = { Text("手动记一笔给 MIMO...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            enabled = newMemoryInput.isNotBlank(),
                            onClick = {
                                AppRepository.addLongTermMemory(newMemoryInput)
                                newMemoryInput = ""
                            }
                        ) { Text("记下") }
                    }

                    if (snapshot.longTermMemories.isEmpty()) {
                        Text(
                            text = "记事本还是空的，聊天时告诉 MIMO 你的目标或习惯，它会自动记在这里。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        snapshot.longTermMemories.asReversed().forEach { note ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { AppRepository.removeLongTermMemory(note) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "删除记忆",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Closed-loop Drill Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "闭环演练（审核 + 抽查测试）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "随时体验「超时解释审核 → 随机抽查核验 → 警告/强拦截」完整闭环（未配置 Key 时自动用本地规则演练）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = excuseInput,
                        onValueChange = { excuseInput = it },
                        label = { Text("1. 模拟用户提交的超时理由") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = screenInput,
                        onValueChange = { screenInput = it },
                        label = { Text("2. 模拟抽查时屏幕捕获的文字") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            enabled = !drillBusy && defaultRule != null,
                            onClick = {
                                val rule = defaultRule ?: return@FilledTonalButton
                                drillBusy = true
                                drillOutput = "正在审核超时理由..."
                                scope.launch {
                                    val res = OpenAiClient.reviewTimeoutExcuse(
                                        config = snapshot.aiConfig,
                                        rule = rule,
                                        excuse = excuseInput,
                                        usedTodayMin = 12,
                                        unfinishedTasks = snapshot.tasks
                                    )
                                    AppRepository.addAuditRecord(
                                        AuditRecord(
                                            packageName = rule.packageName,
                                            appName = "${rule.appName}(演练)",
                                            eventType = if (res.approved) AuditEventType.EXCUSE_APPROVED else AuditEventType.EXCUSE_REJECTED,
                                            userExcuse = excuseInput,
                                            aiVerdict = res.reply,
                                            scoreDelta = res.scoreDelta
                                        )
                                    )
                                    drillOutput = if (res.approved) {
                                        "✅ 审核通过：临时放行 ${res.grantedMinutes} 分钟\n意见：${res.reply}"
                                    } else {
                                        "❌ 审核驳回（自律分 ${res.scoreDelta}）\n意见：${res.reply}"
                                    }
                                    drillBusy = false
                                }
                            }
                        ) {
                            Text("演练理由审核")
                        }

                        Button(
                            enabled = !drillBusy && defaultRule != null,
                            onClick = {
                                val rule = defaultRule ?: return@Button
                                drillBusy = true
                                drillOutput = "正在执行 AI 抽查核验..."
                                scope.launch {
                                    val check = OpenAiClient.spotCheckContent(
                                        config = snapshot.aiConfig,
                                        rule = rule,
                                        excuse = excuseInput,
                                        screenText = screenInput,
                                        screenshotBase64Jpeg = null
                                    )
                                    val eventType: AuditEventType
                                    val banner: String
                                    if (check.consistent) {
                                        eventType = AuditEventType.SPOT_CHECK_PASS
                                        banner = "✅ 抽查一致（置信度 ${check.confidence}%，自律分 +${check.scoreDelta}）"
                                    } else {
                                        drillStrikes++
                                        if (drillStrikes == 1) {
                                            eventType = AuditEventType.SPOT_CHECK_WARN
                                            banner = "⚠ 首次言行不符 → 触发警告卡片（自律分 ${check.scoreDelta}）"
                                        } else {
                                            eventType = AuditEventType.HARD_BLOCK
                                            banner = "🛡 连续言行不符（第 $drillStrikes 次）→ 触发全屏强拦截（自律分 ${check.scoreDelta}）"
                                        }
                                    }
                                    AppRepository.addAuditRecord(
                                        AuditRecord(
                                            packageName = rule.packageName,
                                            appName = "${rule.appName}(演练)",
                                            eventType = eventType,
                                            userExcuse = excuseInput,
                                            screenSummary = screenInput.take(100),
                                            usedVision = false,
                                            aiVerdict = check.reason,
                                            scoreDelta = check.scoreDelta
                                        )
                                    )
                                    drillOutput = "$banner\n结论：${check.reason}"
                                    drillBusy = false
                                }
                            }
                        ) {
                            if (drillBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(16.dp).width(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("演练随机抽查")
                            }
                        }
                    }

                    if (drillOutput.isNotBlank()) {
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = drillOutput,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "自律档案（共 ${snapshot.auditRecords.size} 条）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (snapshot.auditRecords.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "暂无抽查或审核记录。你可以先用上方「闭环演练」测试一次。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(snapshot.auditRecords, key = { it.id }) { record ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${record.appName} · ${record.eventType.label}" +
                                    if (record.usedVision) " · 视觉" else "",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            val deltaStr = when {
                                record.scoreDelta > 0 -> "+${record.scoreDelta}"
                                else -> "${record.scoreDelta}"
                            }
                            Text(
                                text = "自律分 $deltaStr",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (record.scoreDelta < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        if (record.userExcuse.isNotBlank()) {
                            Text(
                                text = "理由：${record.userExcuse}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (record.aiVerdict.isNotBlank()) {
                            Text(
                                text = "判定：${record.aiVerdict}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = timeFmt.format(Date(record.timestamp)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun GuardMetricCell(
    value: String,
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
