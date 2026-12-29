package com.task.ai

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.task.ai.data.AppRepository
import com.task.ai.data.AppStateSnapshot
import com.task.ai.guard.GuardEngine
import com.task.ai.guard.PermissionHelper
import com.task.ai.ui.AiChatScreen
import com.task.ai.ui.AuditScreen
import com.task.ai.ui.ConfigScreen
import com.task.ai.ui.DemoExperienceDialog
import com.task.ai.ui.FullScreenTaskSheet
import com.task.ai.ui.RulesScreen
import com.task.ai.ui.TaskPalette
import com.task.ai.ui.TaskTheme
import com.task.ai.ui.TasksScreen
import com.task.ai.ui.isDark

class MainActivity : ComponentActivity() {

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onResume() {
        super.onResume()
        GuardEngine.onTaskAppForeground()
        GuardEngine.refreshHealthStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val snapshot by AppRepository.state.collectAsState()
            TaskTheme(uiStyle = snapshot.uiStyle) {
                val lightBackground = !MaterialTheme.colorScheme.isDark
                LaunchedEffect(lightBackground) {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBackground
                        isAppearanceLightNavigationBars = lightBackground
                    }
                }
                TaskRootScreen(
                    snapshot = snapshot,
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskRootScreen(snapshot: AppStateSnapshot, onRequestNotificationPermission: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeFullScreenTaskId by remember { mutableStateOf<String?>(null) }
    var showStartupDialog by remember { mutableStateOf(true) }
    var showDemoDialog by remember { mutableStateOf(false) }
    var permRefreshTick by remember { mutableIntStateOf(0) }
    val runtime by GuardEngine.runtime.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permRefreshTick++
                GuardEngine.refreshHealthStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val tabs = listOf(
        Triple("MIMO", Icons.Default.Home, "MIMO"),
        Triple("课表", Icons.Default.DateRange, "今日课表"),
        Triple("规则", Icons.Default.Lock, "专注规则"),
        Triple("记录", Icons.AutoMirrored.Filled.List, "抽查与演练"),
        Triple("配置", Icons.Default.Settings, "偏好与权限")
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (selectedTab != 0) {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = tabs[selectedTab].third,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background
                        )
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        },
        bottomBar = {
            if (!imeVisible) {
                Column {
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        tabs.forEachIndexed { index, (label, icon, _) ->
                            NavigationBarItem(
                                selected = selectedTab == index,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedTab = index
                                },
                                icon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = label,
                                        modifier = Modifier.size(21.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .let { mod ->
                    if (selectedTab == 0) mod.statusBarsPadding() else mod
                }
                .let { mod ->
                    if (imeVisible) mod.windowInsetsPadding(WindowInsets.ime).padding(bottom = 8.dp) else mod
                }
        ) {
            Crossfade(targetState = selectedTab, animationSpec = tween(180)) { tab ->
                when (tab) {
                    0 -> AiChatScreen(
                        snapshot = snapshot,
                        runtime = runtime,
                        imeVisible = imeVisible,
                        onOpenTask = { activeFullScreenTaskId = it },
                        onOpenStartupCheck = { showStartupDialog = true },
                        onOpenDemo = { showDemoDialog = true }
                    )
                    1 -> TasksScreen(snapshot = snapshot, runtime = runtime)
                    2 -> RulesScreen(snapshot = snapshot)
                    3 -> AuditScreen(snapshot = snapshot)
                    4 -> ConfigScreen(
                        snapshot = snapshot,
                        onRequestNotificationPermission = onRequestNotificationPermission
                    )
                }
            }
        }
    }

    activeFullScreenTaskId?.let { tid ->
        FullScreenTaskSheet(
            taskId = tid,
            snapshot = snapshot,
            onDismiss = { activeFullScreenTaskId = null }
        )
    }

    if (showStartupDialog) {
        val accAlive = remember(permRefreshTick) { PermissionHelper.isAccessibilityServiceAlive() }
        val overlayOk = remember(permRefreshTick) { PermissionHelper.isOverlayEnabled(context) }
        val notifOk = remember(permRefreshTick) { PermissionHelper.isNotificationEnabled(context) }

        StartupReadinessDialog(
            guardEnabled = runtime.monitoringEnabled,
            accAlive = accAlive,
            overlayOk = overlayOk,
            notifOk = notifOk,
            onToggleGuard = {
                if (runtime.monitoringEnabled) {
                    GuardEngine.stopGuard()
                } else {
                    GuardEngine.startGuard()
                }
            },
            onOpenAccessibility = { PermissionHelper.openAccessibilitySettings(context) },
            onOpenAppDetails = { PermissionHelper.openAppDetailsSettings(context) },
            onOpenOverlay = { PermissionHelper.openOverlaySettings(context) },
            onRequestNotification = onRequestNotificationPermission,
            onOpenAutoStart = { PermissionHelper.openAutoStartSettings(context) },
            onOpenDemo = {
                showStartupDialog = false
                showDemoDialog = true
            },
            onDismiss = { showStartupDialog = false }
        )
    }

    if (showDemoDialog) {
        DemoExperienceDialog(
            onDismiss = { showDemoDialog = false },
            onGoConfigureApi = { selectedTab = 4 }
        )
    }
}

@Composable
private fun StartupReadinessDialog(
    guardEnabled: Boolean,
    accAlive: Boolean,
    overlayOk: Boolean,
    notifOk: Boolean,
    onToggleGuard: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenAppDetails: () -> Unit,
    onOpenOverlay: () -> Unit,
    onRequestNotification: () -> Unit,
    onOpenAutoStart: () -> Unit,
    onOpenDemo: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "MIMO 守护与权限自检",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "零官方服务器：守护仅在需要判断时把受监督 App 的屏幕文字发往你自己填写的 API（默认关闭截屏与 QQ 监督）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }

                FilledTonalButton(
                    onClick = onOpenDemo,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "30 秒体验核心原理（免 Key / 免权限）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                StartupCheckItem(
                    title = "开启低功耗专注守护",
                    subtitle = if (guardEnabled) "守护已开启" else "当前未开启，建议开启守护",
                    ready = guardEnabled,
                    actionLabel = if (guardEnabled) "已开启" else "去开启",
                    onClick = onToggleGuard
                )
                StartupCheckItem(
                    title = "无障碍守护服务",
                    subtitle = if (accAlive) "已实时连接" else "未连接（若已开请重开）",
                    ready = accAlive,
                    actionLabel = if (accAlive) "正常" else "去开启",
                    onClick = onOpenAccessibility,
                    extraHint = if (!accAlive) "Android 13+ 若开关灰色无法点击，请点「应用详情 → 右上角 ⋮ → 允许受限设置」" else null,
                    extraActionLabel = if (!accAlive) "应用详情" else null,
                    onExtraAction = if (!accAlive) onOpenAppDetails else null
                )
                StartupCheckItem(
                    title = "悬浮窗权限",
                    subtitle = if (overlayOk) "已授权，可弹窗与呼出悬浮球" else "未授权，提醒与悬浮球无法弹出",
                    ready = overlayOk,
                    actionLabel = if (overlayOk) "已授权" else "去授权",
                    onClick = onOpenOverlay
                )
                StartupCheckItem(
                    title = "系统通知权限",
                    subtitle = if (notifOk) "已授权，支持任务跟进与晨间提醒" else "未授权，将收不到任务询问通知",
                    ready = notifOk,
                    actionLabel = if (notifOk) "已授权" else "去开启",
                    onClick = onRequestNotification
                )
                StartupCheckItem(
                    title = "开机自启与后台保活",
                    subtitle = "允许自启与无限制耗电，防杀后台",
                    ready = false,
                    neutral = true,
                    actionLabel = "去设置",
                    onClick = onOpenAutoStart
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!guardEnabled) onToggleGuard()
                    onDismiss()
                }
            ) {
                Text(if (guardEnabled) "进入 MIMO" else "开启守护并进入")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("稍后再说")
            }
        }
    )
}

@Composable
private fun StartupCheckItem(
    title: String,
    subtitle: String,
    ready: Boolean,
    neutral: Boolean = false,
    actionLabel: String,
    onClick: () -> Unit,
    extraHint: String? = null,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null
) {
    val dotColor = when {
        ready -> TaskPalette.MintSuccess
        neutral -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(4.dp))
                TextButton(onClick = onClick) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            if (extraHint != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = extraHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (extraActionLabel != null && onExtraAction != null) {
                        Text(
                            text = extraActionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onExtraAction)
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
