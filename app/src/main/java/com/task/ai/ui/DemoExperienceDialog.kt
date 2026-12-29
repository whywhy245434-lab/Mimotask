package com.task.ai.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class DemoScenario(
    val shortTitle: String,
    val appName: String,
    val screenText: String,
    val verdictBadge: String,
    val isProductive: Boolean,
    val outcomeTitle: String,
    val outcomeDetail: String,
    val samplePayloadJson: String
)

private val DEMO_SCENARIOS = listOf(
    DemoScenario(
        shortTitle = "场景 1：B站看线代课",
        appName = "B站 (tv.danmaku.bili)",
        screenText = "正在播放：线代特征值与特征向量讲解 | 考研数学",
        verdictBadge = "PRODUCTIVE (94%)",
        isProductive = true,
        outcomeTitle = "零打扰静默放行，自动延长 12 分钟",
        outcomeDetail = "AI 识别出你在观看考研数学课程，不弹任何遮挡弹窗，直接静默放行并顺延本次专注额度。",
        samplePayloadJson = """
{
  "app": "B站",
  "visible_text": "正在播放：线代特征值与特征向量讲解 | 考研数学",
  "screenshot": null,
  "active_task": "考研数学线性代数复习",
  "allowed_purposes": "观看课程、专业知识学习视频"
}
        """.trimIndent()
    ),
    DemoScenario(
        shortTitle = "场景 2：刷娱乐视频",
        appName = "B站 / 抖音",
        screenText = "搞笑合集 / 吃播挑战 / 热门段子",
        verdictBadge = "ENTERTAINMENT (91%)",
        isProductive = false,
        outcomeTitle = "弹出温柔提醒卡片（不锁死手机）",
        outcomeDetail = "检测到内容偏离当前学习目标，弹出温和提醒：可填写理由申请继续，或一键回到任务栏继续专注。",
        samplePayloadJson = """
{
  "app": "抖音",
  "visible_text": "搞笑合集 / 吃播挑战 / 热门段子",
  "screenshot": null,
  "active_task": "考研数学线性代数复习",
  "allowed_purposes": "查找实用教程、特定资料检索"
}
        """.trimIndent()
    )
)

@Composable
fun DemoExperienceDialog(
    onDismiss: () -> Unit,
    onGoConfigureApi: (() -> Unit)? = null
) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    var showPayloadSample by remember { mutableStateOf(false) }
    var gentleActionFeedback by remember(selectedIndex) { mutableStateOf<String?>(null) }

    val scenario = DEMO_SCENARIOS[selectedIndex]
    val isDark = MaterialTheme.colorScheme.isDark

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "30 秒体验核心原理",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "免 API Key · 免无障碍权限 · 本地脱敏模拟",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Scenario Switcher Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DEMO_SCENARIOS.forEachIndexed { idx, item ->
                        val active = idx == selectedIndex
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                width = if (active) 1.2.dp else 0.8.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedIndex = idx }
                        ) {
                            Text(
                                text = item.shortTitle,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Step 1: Simulated Screen Text Extraction
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "① 提取受监督 App 屏幕文字 · ${scenario.appName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "「${scenario.screenText}」",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Step 2 & 3: AI Verdict & Outcome
                val verdictBg = when {
                    scenario.isProductive && isDark -> TaskPalette.MintBgDark
                    scenario.isProductive -> TaskPalette.MintBgLight
                    else -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                }
                val verdictAccent = if (scenario.isProductive) {
                    TaskPalette.MintSuccess
                } else {
                    MaterialTheme.colorScheme.error
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = verdictBg,
                    border = BorderStroke(0.9.dp, verdictAccent.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(verdictAccent)
                            )
                            Text(
                                text = "② AI 静默预判：${scenario.verdictBadge}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = verdictAccent
                            )
                        }
                        Text(
                            text = "③ ${scenario.outcomeTitle}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = scenario.outcomeDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (!scenario.isProductive) {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            gentleActionFeedback = "已提交理由：AI 审核通过后将授予临时放松额度，绝不锁死手机。"
                                        }
                                ) {
                                    Text(
                                        text = "填理由继续",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            gentleActionFeedback = "已一键回到任务栏，自律分 +2，继续专注刚才的学习任务！"
                                        }
                                ) {
                                    Text(
                                        text = "一键回任务栏",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                    )
                                }
                            }
                            gentleActionFeedback?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Expandable Sanitized Request JSON Preview
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showPayloadSample = !showPayloadSample }
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "查看发给 AI 的脱敏请求样例",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (showPayloadSample) "收起 ▲" else "展开 ▼",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = showPayloadSample) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "直连你自己填写的 API（零官方服务器，默认不传截屏）：",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = scenario.samplePayloadJson,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(9.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("明白了")
            }
        },
        dismissButton = {
            if (onGoConfigureApi != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onGoConfigureApi()
                    }
                ) {
                    Text("去配置 API")
                }
            }
        }
    )
}
