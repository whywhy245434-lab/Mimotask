package com.task.ai.ui

import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.task.ai.data.AppRepository
import com.task.ai.data.AppRule
import com.task.ai.data.AppStateSnapshot

@Composable
fun RulesScreen(snapshot: AppStateSnapshot) {
    val context = LocalContext.current
    var editingRule by remember { mutableStateOf<AppRule?>(null) }
    var showAppPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Spacer(Modifier.height(4.dp)) }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "娱乐软件精细规则",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "点击任意规则调整阈值、抽查间隔与夜间禁看",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = { showAppPicker = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("从本机添加")
                }
            }
        }

        items(snapshot.rules, key = { it.packageName }) { rule ->
            val usedSec = snapshot.dailyUsageSeconds[rule.packageName] ?: 0
            val usedText = if (usedSec < 60 && usedSec > 0) "${usedSec}s" else "${usedSec / 60}m${usedSec % 60}s"
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { editingRule = rule }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.appName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = rule.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                AppRepository.upsertRule(rule.copy(enabled = checked))
                            }
                        )
                    }

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "单次 ${rule.singleSessionLimitMin}m · 今日已用 ${usedText}/${rule.dailyLimitMin}m · 抽查 ${rule.checkIntervalMinMin}-${rule.checkIntervalMinMax}m",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (rule.nightBanEnabled) {
                        Text(
                            text = "夜间禁看：${rule.nightBanStartHour}:00 - ${rule.nightBanEndHour}:00",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (rule.allowedPurposes.isNotBlank()) {
                        Text(
                            text = "正当用途：${rule.allowedPurposes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    editingRule?.let { rule ->
        EditRuleDialog(
            rule = rule,
            onDismiss = { editingRule = null },
            onSave = { updated ->
                AppRepository.upsertRule(updated)
                editingRule = null
            },
            onDelete = {
                AppRepository.deleteRule(rule.packageName)
                editingRule = null
            }
        )
    }

    if (showAppPicker) {
        InstalledAppPickerDialog(
            existingPackages = snapshot.rules.map { it.packageName }.toSet(),
            onDismiss = { showAppPicker = false },
            onPick = { pkg, label ->
                val newRule = AppRule(packageName = pkg, appName = label)
                AppRepository.upsertRule(newRule)
                showAppPicker = false
                editingRule = newRule
            },
            packageManager = context.packageManager,
            selfPackage = context.packageName
        )
    }
}

@Composable
private fun EditRuleDialog(
    rule: AppRule,
    onDismiss: () -> Unit,
    onSave: (AppRule) -> Unit,
    onDelete: () -> Unit
) {
    var singleMin by remember { mutableStateOf(rule.singleSessionLimitMin.toString()) }
    var dailyMin by remember { mutableStateOf(rule.dailyLimitMin.toString()) }
    var checkMin by remember { mutableStateOf(rule.checkIntervalMinMin.toString()) }
    var checkMax by remember { mutableStateOf(rule.checkIntervalMinMax.toString()) }
    var purposes by remember { mutableStateOf(rule.allowedPurposes) }
    var nightBan by remember { mutableStateOf(rule.nightBanEnabled) }
    var nightStart by remember { mutableStateOf(rule.nightBanStartHour.toString()) }
    var nightEnd by remember { mutableStateOf(rule.nightBanEndHour.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑规则 · ${rule.appName}") },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = singleMin,
                    onValueChange = { singleMin = it.filter(Char::isDigit) },
                    label = { Text("单次超时阈值（分钟）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dailyMin,
                    onValueChange = { dailyMin = it.filter(Char::isDigit) },
                    label = { Text("每日总上限（分钟）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = checkMin,
                        onValueChange = { checkMin = it.filter(Char::isDigit) },
                        label = { Text("抽查最小(分)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = checkMax,
                        onValueChange = { checkMax = it.filter(Char::isDigit) },
                        label = { Text("抽查最大(分)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = purposes,
                    onValueChange = { purposes = it },
                    label = { Text("正当用途参考") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用夜间禁看")
                    Switch(checked = nightBan, onCheckedChange = { nightBan = it })
                }
                if (nightBan) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = nightStart,
                            onValueChange = { nightStart = it.filter(Char::isDigit) },
                            label = { Text("开始小时(0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nightEnd,
                            onValueChange = { nightEnd = it.filter(Char::isDigit) },
                            label = { Text("结束小时(0-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val cMin = checkMin.toIntOrNull()?.coerceIn(1, 60) ?: rule.checkIntervalMinMin
                val cMax = checkMax.toIntOrNull()?.coerceIn(cMin, 120) ?: maxOf(cMin, rule.checkIntervalMinMax)
                onSave(
                    rule.copy(
                        singleSessionLimitMin = singleMin.toIntOrNull()?.coerceIn(1, 180) ?: rule.singleSessionLimitMin,
                        dailyLimitMin = dailyMin.toIntOrNull()?.coerceIn(5, 600) ?: rule.dailyLimitMin,
                        checkIntervalMinMin = cMin,
                        checkIntervalMinMax = cMax,
                        allowedPurposes = purposes.trim(),
                        nightBanEnabled = nightBan,
                        nightBanStartHour = nightStart.toIntOrNull()?.coerceIn(0, 23) ?: 23,
                        nightBanEndHour = nightEnd.toIntOrNull()?.coerceIn(0, 23) ?: 7
                    )
                )
            }) { Text("保存") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        }
    )
}

@Composable
private fun InstalledAppPickerDialog(
    existingPackages: Set<String>,
    onDismiss: () -> Unit,
    onPick: (String, String) -> Unit,
    packageManager: PackageManager,
    selfPackage: String
) {
    var query by remember { mutableStateOf("") }
    val installedApps = remember {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == selfPackage || pkg in existingPackages) return@mapNotNull null
                val label = info.loadLabel(packageManager)?.toString() ?: pkg
                pkg to label
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
    }

    val filtered = remember(query, installedApps) {
        if (query.isBlank()) installedApps
        else installedApps.filter { (pkg, label) ->
            label.contains(query, ignoreCase = true) || pkg.contains(query, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("从本机应用添加") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("搜索应用名或包名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.first }) { (pkg, label) ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(pkg, label) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(label, fontWeight = FontWeight.Medium)
                                Text(
                                    pkg,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
