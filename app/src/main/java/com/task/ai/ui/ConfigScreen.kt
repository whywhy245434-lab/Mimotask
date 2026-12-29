package com.task.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.task.ai.ai.OpenAiClient
import com.task.ai.data.AiConfig
import com.task.ai.data.AppRepository
import com.task.ai.data.AppStateSnapshot
import com.task.ai.data.AppUiStyle
import com.task.ai.data.DEFAULT_AI_PRESETS
import com.task.ai.guard.GuardEngine
import com.task.ai.guard.PermissionHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigScreen(
    snapshot: AppStateSnapshot,
    onRequestNotificationPermission: () -> Unit
) {
    val tokens = LocalTaskStyleTokens.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var perms by remember { mutableStateOf(PermissionHelper.checkAll(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                perms = PermissionHelper.checkAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var providerName by remember(snapshot.aiConfig) { mutableStateOf(snapshot.aiConfig.providerName) }
    var baseUrl by remember(snapshot.aiConfig) { mutableStateOf(snapshot.aiConfig.baseUrl) }
    var apiKey by remember(snapshot.aiConfig) { mutableStateOf(snapshot.aiConfig.apiKey) }
    var model by remember(snapshot.aiConfig) { mutableStateOf(snapshot.aiConfig.model) }
    var visionEnabled by remember(snapshot.aiConfig) { mutableStateOf(snapshot.aiConfig.visionEnabled) }
    var phoneBreakEnabled by remember(snapshot.phoneBreakEnabled) { mutableStateOf(snapshot.phoneBreakEnabled) }
    var phoneBreakMinStr by remember(snapshot.phoneBreakLimitMin) { mutableStateOf(snapshot.phoneBreakLimitMin.toString()) }

    var testing by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        // Permissions Card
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
                    Text(
                        text = "系统权限清单",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    PermissionRow(
                        title = "无障碍服务",
                        desc = "监听应用切换、读取屏幕文字及 Android 11+ 按需截屏",
                        granted = perms.accessibility,
                        onClick = { PermissionHelper.openAccessibilitySettings(context) }
                    )
                    PermissionRow(
                        title = "悬浮窗权限",
                        desc = "超时解释框、警告卡片与全屏强拦截",
                        granted = perms.overlay,
                        onClick = { PermissionHelper.openOverlaySettings(context) }
                    )
                    PermissionRow(
                        title = "使用情况访问",
                        desc = "辅助核对娱乐软件每日使用时长",
                        granted = perms.usageStats,
                        onClick = { PermissionHelper.openUsageStatsSettings(context) }
                    )
                    PermissionRow(
                        title = "通知权限",
                        desc = "前台低功耗守护常驻状态栏",
                        granted = perms.notifications,
                        onClick = {
                            onRequestNotificationPermission()
                            PermissionHelper.openNotificationSettings(context)
                        }
                    )
                }
            }
        }

        item { StylePicker(snapshot.uiStyle) }

        // Continuous Phone Usage Task Recommendation Card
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "连续用机过长 · 任务栏推荐",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "亮屏连续使用超过阈值后，弹出推荐任务栏中的待办（息屏自动重置，零轮询）",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = phoneBreakEnabled,
                            onCheckedChange = { enabled ->
                                phoneBreakEnabled = enabled
                                val mins = phoneBreakMinStr.toIntOrNull() ?: snapshot.phoneBreakLimitMin
                                AppRepository.updatePhoneBreakConfig(enabled, mins)
                                GuardEngine.schedulePhoneBreakReminder()
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = phoneBreakMinStr,
                            onValueChange = { phoneBreakMinStr = it.filter(Char::isDigit) },
                            label = { Text("连续用机阈值（分钟）") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = {
                                val mins = phoneBreakMinStr.toIntOrNull()?.coerceIn(5, 240) ?: 45
                                phoneBreakMinStr = mins.toString()
                                AppRepository.updatePhoneBreakConfig(phoneBreakEnabled, mins)
                                GuardEngine.schedulePhoneBreakReminder()
                                statusMessage = "✅ 已保存连续用机提醒阈值：${mins} 分钟"
                            }
                        ) { Text("保存") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val mins = phoneBreakMinStr.toIntOrNull()?.coerceIn(5, 240) ?: 45
                                GuardEngine.triggerPhoneBreakSuggestion(mins)
                            }
                        ) { Text("预览「换件事做」") }

                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { GuardEngine.previewTimeoutExcuseOverlay() }
                        ) { Text("预览「解释窗口」") }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                GuardEngine.sendAiTaskRecommendationNow()
                                statusMessage = "MIMO 正在生成主动关怀弹窗..."
                            }
                        ) { Text("体验主动关怀") }

                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                GuardEngine.previewTaskFollowUpCard()
                                statusMessage = "已弹出任务完成度回访卡片"
                            }
                        ) { Text("体验任务回访") }
                    }

                    FilledTonalButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            GuardEngine.previewSilentPassPill()
                            statusMessage = "已弹出灵动岛静默放行提示（2.6 秒自动收起）"
                        }
                    ) { Text("预览灵动岛静默放行") }
                }
            }
        }

        // AI API Config Card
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
                    Text(
                        text = "AI 接口配置（OpenAI 兼容）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "没有 API Key 也能直接使用：守护会自动切换为「100% 本地离线规则模式」（零费用、零外发）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    Text(
                        text = "配置文件路径：${AppRepository.getAiConfigDisplayPath()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DEFAULT_AI_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = providerName == preset.name,
                                onClick = {
                                    providerName = preset.name
                                    baseUrl = preset.baseUrl
                                    model = preset.defaultModel
                                },
                                label = { Text(preset.name) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("模型名称（如 glm-4v-flash / qwen-vl-plus）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("开启视觉截屏双模式（Android 11+）", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "默认关闭 · 仅在抽查瞬间截屏压缩并立即回收 Bitmap",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = visionEnabled, onCheckedChange = { visionEnabled = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val cfg = AiConfig(
                                    providerName = providerName.trim(),
                                    baseUrl = baseUrl.trim(),
                                    apiKey = apiKey.trim(),
                                    model = model.trim(),
                                    visionEnabled = visionEnabled
                                )
                                AppRepository.saveAiConfig(cfg)
                                statusMessage = "✅ 已保存到 ai_config.json"
                            }
                        ) { Text("保存配置") }

                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val loaded = AppRepository.reloadAiConfigFromFile()
                                providerName = loaded.providerName
                                baseUrl = loaded.baseUrl
                                apiKey = loaded.apiKey
                                model = loaded.model
                                visionEnabled = loaded.visionEnabled
                                statusMessage = "🔄 已从 ai_config.json 重新读取"
                            }
                        ) { Text("从文件重读") }
                    }

                    FilledTonalButton(
                        enabled = !testing,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val cfg = AiConfig(
                                providerName = providerName.trim(),
                                baseUrl = baseUrl.trim(),
                                apiKey = apiKey.trim(),
                                model = model.trim(),
                                visionEnabled = visionEnabled
                            )
                            AppRepository.saveAiConfig(cfg)
                            testing = true
                            statusMessage = "正在测试连接..."
                            scope.launch {
                                val res = OpenAiClient.testConnection(cfg)
                                testing = false
                                statusMessage = res.fold(
                                    onSuccess = { "✅ 连接成功：$it" },
                                    onFailure = { "❌ 连接失败：${it.message}" }
                                )
                            }
                        }
                    ) {
                        if (testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(16.dp).width(16.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("测试连接")
                        }
                    }

                    if (statusMessage.isNotBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    desc: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (granted) TaskPalette.MintSuccess
                        else MaterialTheme.colorScheme.outline
                    )
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(onClick = onClick) {
            Text(if (granted) "已开启" else "去开启")
        }
    }
}

@Composable
private fun StylePicker(current: AppUiStyle) {
    val tokens = LocalTaskStyleTokens.current
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = colors.surface,
        border = BorderStroke(tokens.cardBorderWidth, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("界面视觉风格", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            AppUiStyle.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    pair.forEach { style ->
                        StyleOption(style, style == current, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleOption(style: AppUiStyle, selected: Boolean, modifier: Modifier) {
    val tokens = LocalTaskStyleTokens.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primaryContainer else colors.background,
        border = if (selected) BorderStroke(2.dp, tokens.accentColor)
            else BorderStroke(tokens.cardBorderWidth, colors.outlineVariant)
    ) {
        Column(
            modifier = Modifier.selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { if (!selected) AppRepository.updateUiStyle(style) }
            ).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                style.previewTokens.previewSwatches.forEach { swatch ->
                    Surface(
                        modifier = Modifier.size(15.dp),
                        shape = CircleShape,
                        color = swatch,
                        border = BorderStroke(0.6.dp, colors.outlineVariant)
                    ) {}
                }
            }
            Text(style.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(style.subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}
