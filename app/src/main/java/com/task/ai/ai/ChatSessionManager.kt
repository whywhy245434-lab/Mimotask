package com.task.ai.ai

import com.task.ai.data.AppRepository
import com.task.ai.data.ChatMessage
import com.task.ai.guard.GuardEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ChatSessionState(
    val isGenerating: Boolean = false,
    val streamingReply: String? = null,
    val lastFailedPrompt: String? = null
)

/**
 * Application-scoped shared chat session so switching tabs or using the floating bubble
 * NEVER cancels an in-flight AI response, and both UIs stay 100% in sync.
 */
object ChatSessionManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var activeJob: Job? = null

    private val _session = MutableStateFlow(ChatSessionState())
    val session: StateFlow<ChatSessionState> = _session.asStateFlow()

    fun send(
        userText: String,
        displayText: String = userText,
        imageBase64Jpeg: String? = null,
        attachedFileName: String? = null,
        attachedFileContent: String? = null
    ) {
        if (_session.value.isGenerating) return
        val snapshot = AppRepository.state.value
        val runtime = GuardEngine.runtime.value

        AppRepository.appendChatMessage(ChatMessage(role = "user", content = displayText))
        _session.value = ChatSessionState(isGenerating = true, streamingReply = "", lastFailedPrompt = null)

        activeJob = scope.launch {
            try {
                val res = OpenAiClient.agentChat(
                    snapshot = snapshot,
                    runtime = runtime,
                    userMessage = userText,
                    imageBase64Jpeg = imageBase64Jpeg,
                    attachedFileName = attachedFileName,
                    attachedFileContent = attachedFileContent,
                    onPartialReply = { partial ->
                        _session.value = _session.value.copy(streamingReply = partial)
                    }
                )
                res.fold(
                    onSuccess = { agentRes ->
                        val exec = AiActionExecutor.executeAllDetailed(agentRes.actions)
                        AppRepository.appendChatMessage(
                            ChatMessage(
                                role = "assistant",
                                content = agentRes.reply,
                                actionsExecuted = exec.receipts,
                                relatedTaskIds = exec.relatedTaskIds
                            )
                        )
                        _session.value = ChatSessionState(isGenerating = false, streamingReply = null)
                    },
                    onFailure = { err ->
                        AppRepository.appendChatMessage(
                            ChatMessage(
                                role = "assistant",
                                content = "刚才网络或接口有点波动（${err.message?.take(70)}），你可以点下方重试或检查配置。"
                            )
                        )
                        _session.value = ChatSessionState(
                            isGenerating = false,
                            streamingReply = null,
                            lastFailedPrompt = userText
                        )
                    }
                )
            } catch (_: CancellationException) {
                val partial = _session.value.streamingReply?.trim()
                if (!partial.isNullOrBlank()) {
                    AppRepository.appendChatMessage(
                        ChatMessage(role = "assistant", content = "$partial\n（已停止生成）")
                    )
                }
                _session.value = ChatSessionState(isGenerating = false, streamingReply = null)
            } finally {
                activeJob = null
            }
        }
    }

    fun stopGenerating() {
        activeJob?.cancel()
        activeJob = null
    }

    fun retryLastFailed() {
        val prompt = _session.value.lastFailedPrompt ?: return
        _session.value = _session.value.copy(lastFailedPrompt = null)
        send(prompt)
    }
}
