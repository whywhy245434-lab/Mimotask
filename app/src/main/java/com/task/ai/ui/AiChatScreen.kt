package com.task.ai.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.task.ai.R
import com.task.ai.ai.ChatSessionManager
import com.task.ai.data.AppRepository
import com.task.ai.data.AppStateSnapshot
import com.task.ai.data.ChatMessage
import com.task.ai.data.GuardRuntimeState
import com.task.ai.data.TaskItem
import com.task.ai.data.TaskStatus
import com.task.ai.guard.GuardEngine
import com.task.ai.guard.PermissionHelper
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import java.util.Locale

@Composable
fun AiChatScreen(
    snapshot: AppStateSnapshot,
    runtime: GuardRuntimeState,
    imeVisible: Boolean,
    onOpenTask: (String) -> Unit = {},
    onOpenStartupCheck: () -> Unit = {},
    onOpenDemo: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val floatingEnabled by GuardEngine.floatingMimo.enabled.collectAsState()
    val session by ChatSessionManager.session.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val streamingReply = session.streamingReply
    val sending = session.isGenerating
    var showAttachMenu by remember { mutableStateOf(false) }
    var attachedImageBase64 by remember { mutableStateOf<String?>(null) }
    var attachedImageName by remember { mutableStateOf<String?>(null) }
    var attachedFileText by remember { mutableStateOf<String?>(null) }
    var attachedFileName by remember { mutableStateOf<String?>(null) }

    fun stopReply() {
        ChatSessionManager.stopGenerating()
    }

    fun sendMessage(text: String) {
        val trimmed = text.trim()
        val hasImg = !attachedImageBase64.isNullOrBlank()
        val hasFile = !attachedFileText.isNullOrBlank()
        if ((trimmed.isEmpty() && !hasImg && !hasFile) || sending) return

        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val imgToSend = attachedImageBase64
        val imgName = attachedImageName
        val fileToSend = attachedFileText
        val fileName = attachedFileName

        inputText = ""
        attachedImageBase64 = null
        attachedImageName = null
        attachedFileText = null
        attachedFileName = null
        keyboard?.hide()
        focusManager.clearFocus()

        val prompt = trimmed.ifBlank { "请帮我识别这份课表/日程并导入到今日课表中。" }
        val displayUserMsg = buildString {
            if (hasImg) append("[图片：${imgName ?: "截图"}] ")
            if (hasFile) append("[文件：${fileName ?: "附件"}] ")
            append(prompt)
        }

        ChatSessionManager.send(
            userText = prompt,
            displayText = displayUserMsg,
            imageBase64Jpeg = imgToSend,
            attachedFileName = fileName,
            attachedFileContent = fileToSend
        )
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val encoded = encodeImageUriToBase64(context, uri)
            if (encoded != null) {
                attachedImageBase64 = encoded
                attachedImageName = queryDisplayName(context, uri) ?: "课表截图.jpg"
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = readTextUri(context, uri)
            if (!content.isNullOrBlank()) {
                attachedFileText = content
                attachedFileName = queryDisplayName(context, uri) ?: "日程文件.txt"
            }
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                sendMessage(spoken)
            }
        }
    }

    LaunchedEffect(snapshot.chatMessages.lastOrNull()?.id, sending, imeVisible) {
        val lastIndex = snapshot.chatMessages.lastIndex + if (sending) 1 else 0
        if (lastIndex < 0) return@LaunchedEffect
        listState.animateScrollToItem(lastIndex)
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.size }
            .collect {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull() ?: return@collect
                val overflow = last.offset + last.size + layout.afterContentPadding - layout.viewportEndOffset
                if (last.index == lastIndex && overflow > 0) {
                    listState.animateScrollBy(overflow.toFloat(), tween(120))
                }
            }
    }

    val pendingCount = snapshot.tasks.count { !it.completed }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Clean Minimal Header with Hairline Border
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "MIMO Avatar",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        val guardRestricted = runtime.monitoringEnabled && runtime.statusText.contains("受限")
                        val statusDotColor = when {
                            guardRestricted -> MaterialTheme.colorScheme.error
                            runtime.monitoringEnabled -> TaskPalette.MintSuccess
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "MIMO",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.width(7.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                        }
                        Text(
                            text = when {
                                guardRestricted -> "守护异常 · 点此修复"
                                runtime.monitoringEnabled -> "守护中 · 待办 $pendingCount"
                                else -> "待机 · 待办 $pendingCount"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (guardRestricted) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.clickable { onOpenStartupCheck() }
                        )
                    }

                    // Refined Floating Bubble Toggle Pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (floatingEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.8.dp,
                            if (floatingEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (floatingEnabled) {
                                    GuardEngine.setFloatingMimoEnabled(false)
                                } else {
                                    if (!GuardEngine.setFloatingMimoEnabled(true)) {
                                        PermissionHelper.openOverlaySettings(context)
                                    }
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (floatingEnabled) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    )
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "悬浮球",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (floatingEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // Minimal Score Pill
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "${snapshot.disciplineScore} 分",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    IconButton(onClick = { AppRepository.clearChatMessages() }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "清空对话",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                androidx.compose.material3.HorizontalDivider(
                    thickness = 0.6.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }

        // Compact 30-second zero-key / zero-permission demo banner when API is not configured yet
        if (!snapshot.aiConfig.isConfigured) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenDemo()
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "30 秒体验核心原理（免 Key / 免权限）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "看 B站学线代 vs 刷娱乐短视频，MIMO 如何区分放行与提醒",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = "体验",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Chat Feed (tap anywhere to dismiss keyboard smoothly)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    })
                },
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
        ) {
            items(snapshot.chatMessages, key = { it.id }) { msg ->
                ChatBubble(
                    message = msg,
                    allTasks = snapshot.tasks,
                    onOpenTask = onOpenTask
                )
            }

            streamingReply?.let { reply ->
                item(key = "typing") {
                    if (reply.isEmpty()) {
                        TypingBubble()
                    } else {
                        ChatBubble(
                            message = ChatMessage(id = "streaming", role = "assistant", content = reply),
                            allTasks = snapshot.tasks,
                            onOpenTask = onOpenTask
                        )
                    }
                }
            }
        }

        // Retry chip if last message failed
        if (session.lastFailedPrompt != null && !sending) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            ChatSessionManager.retryLastFailed()
                        }
                ) {
                    Text(
                        text = "↻ 重新发送上一条",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Attached Image / File Preview Bar
        if (attachedImageBase64 != null || attachedFileText != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (attachedImageBase64 != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🖼 ${attachedImageName ?: "图片"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "移除图片",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        attachedImageBase64 = null
                                        attachedImageName = null
                                    }
                            )
                        }
                    }
                }
                if (attachedFileText != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📄 ${attachedFileName ?: "文件"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "移除文件",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable {
                                        attachedFileText = null
                                        attachedFileName = null
                                    }
                            )
                        }
                    }
                }
            }
        }

        // Floating Pill Input Dock
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Attachment (+ Image / File) Menu Button
                Box {
                    IconButton(
                        enabled = !sending,
                        onClick = { showAttachMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "发截图或文件",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showAttachMenu,
                        onDismissRequest = { showAttachMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("📷 发图片 / 课表截图") },
                            onClick = {
                                showAttachMenu = false
                                imagePicker.launch("image/*")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("📄 发文件 (.ics / .txt / .md / .csv)") },
                            onClick = {
                                showAttachMenu = false
                                filePicker.launch(arrayOf("text/*", "application/json", "text/calendar", "*/*"))
                            }
                        )
                    }
                }

                // Voice Input Button
                IconButton(
                    enabled = !sending,
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(
                                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                            )
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.CHINA.toLanguageTag())
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "说出你想安排的任务或规则...")
                        }
                        runCatching { voiceLauncher.launch(intent) }
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Phone,
                        contentDescription = "语音输入",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Smooth Borderless Text Input with ImeAction.Send
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "发文字、课表截图或日程文件...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        singleLine = false,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = { sendMessage(inputText) }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { event ->
                                if (event.key == Key.Enter && event.type == KeyEventType.KeyUp && !event.isShiftPressed) {
                                    if (inputText.isNotBlank() || attachedImageBase64 != null || attachedFileText != null) {
                                        sendMessage(inputText)
                                        return@onPreviewKeyEvent true
                                    }
                                }
                                false
                            }
                    )
                }

                // Send button
                val enabled = sending || inputText.isNotBlank() || attachedImageBase64 != null || attachedFileText != null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (enabled) LocalTaskStyleTokens.current.userBubbleGradient
                            else SolidColor(MaterialTheme.colorScheme.surfaceVariant)
                        )
                        .clickable(enabled = enabled, onClickLabel = if (sending) "停止" else "发送") {
                            if (sending) stopReply() else sendMessage(inputText)
                        }
                ) {
                    if (sending) {
                        Box(Modifier.size(15.dp).background(Color.White, RoundedCornerShape(3.dp)))
                    } else Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "发送",
                        tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun cleanMarkdownForDisplay(raw: String): String {
    return raw
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("(?m)^#{1,4}\\s+"), "")
        .trim()
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    allTasks: List<TaskItem>,
    onOpenTask: (String) -> Unit
) {
    val isUser = message.role == "user"
    val isDark = MaterialTheme.colorScheme.isDark
    val haptics = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.id) { mutableStateOf(false) }

    val linkedTasks = remember(message.id, message.relatedTaskIds, message.content, allTasks) {
        if (isUser) {
            emptyList()
        } else {
            val byId = message.relatedTaskIds.mapNotNull { tid -> allTasks.firstOrNull { it.id == tid } }
            if (byId.isNotEmpty()) {
                byId.distinctBy { it.id }
            } else {
                // Also match tasks explicitly mentioned by title in MIMO's reply (at least 2 chars)
                allTasks.filter { t -> t.title.length >= 2 && message.content.contains(t.title, ignoreCase = true) }
                    .take(2)
            }
        }
    }

    if (isUser) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 290.dp)
                    .shadow(3.dp, RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .clip(RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp))
                    .background(LocalTaskStyleTokens.current.userBubbleGradient)
                    .padding(horizontal = 15.dp, vertical = 11.dp)
            ) {
                SelectionContainer {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White
                    )
                }
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Top
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(30.dp)
                    .clip(CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 1.dp,
                modifier = Modifier.widthIn(max = 295.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                    SelectionContainer {
                        Text(
                            text = cleanMarkdownForDisplay(message.content),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (linkedTasks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            linkedTasks.forEach { task ->
                                val statusColor = when (task.status) {
                                    TaskStatus.DONE -> TaskPalette.MintSuccess
                                    TaskStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                                    TaskStatus.PAUSED -> Color(0xFFD97706)
                                    TaskStatus.TODO, TaskStatus.SKIPPED -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(0.8.dp, statusColor.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onOpenTask(task.id)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(statusColor)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${task.status.label} · 预计 ${task.estimatedMinutes}m · 点击全屏查看",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = "查看 ↗",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (message.actionsExecuted.isNotEmpty()) {
                        Spacer(Modifier.height(9.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            message.actionsExecuted.forEach { receipt ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isDark) TaskPalette.MintBgDark else TaskPalette.MintBgLight
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = TaskPalette.MintSuccess,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = receipt.removePrefix("✓ "),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF065F46),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = if (copied) "✓ 已复制" else "复制",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (copied) TaskPalette.MintSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    clipboard.setText(AnnotatedString(message.content))
                                    copied = true
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingBubble() {
    val transition = rememberInfiniteTransition(label = "typing")
    val a1 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, delayMillis = 0), RepeatMode.Reverse),
        label = "d1"
    )
    val a2 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, delayMillis = 150), RepeatMode.Reverse),
        label = "d2"
    )
    val a3 by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(450, delayMillis = 300), RepeatMode.Reverse),
        label = "d3"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(6.dp, 18.dp, 18.dp, 18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(a1, a2, a3).forEach { alpha ->
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(alpha)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}

private fun readTextUri(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText().take(6000)
        }
    }.getOrNull()
}

private fun encodeImageUriToBase64(context: Context, uri: Uri): String? {
    var bmp: Bitmap? = null
    var scaled: Bitmap? = null
    return try {
        bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: return null
        val maxDim = 1080
        val w = bmp.width
        val h = bmp.height
        val ratio = minOf(1f, maxDim.toFloat() / maxOf(w, h).toFloat())
        scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, baos)
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    } finally {
        runCatching { if (scaled != null && scaled !== bmp) scaled.recycle() }
        runCatching { bmp?.recycle() }
    }
}
