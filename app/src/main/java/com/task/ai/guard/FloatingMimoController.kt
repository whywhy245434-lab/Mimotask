package com.task.ai.guard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.task.ai.MainActivity
import com.task.ai.R
import com.task.ai.ai.AiActionExecutor
import com.task.ai.ai.OpenAiClient
import com.task.ai.data.AppRepository
import com.task.ai.data.ChatMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingMimoController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var chatView: View? = null

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private var lastX = 12
    private var lastY = 420

    private val googleBlue = Color.parseColor("#4285F4")
    private val googleRed = Color.parseColor("#EA4335")
    private val googleYellow = Color.parseColor("#FBBC05")
    private val googleGreen = Color.parseColor("#34A853")
    private val coral = Color.parseColor("#E85064")
    private val inkPrimary = Color.parseColor("#141418")
    private val inkSecondary = Color.parseColor("#6C6C7A")

    private val idleFadeRunnable = Runnable {
        bubbleView?.animate()?.alpha(0.68f)?.setDuration(350)?.start()
    }

    private fun dp(v: Int): Int = (v * context.resources.displayMetrics.density).toInt()

    private fun screenWidthPx(): Int = context.resources.displayMetrics.widthPixels

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    fun showBubble(): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        _enabled.value = true
        mainHandler.post {
            dismissChatInternal()
            if (bubbleView != null) return@post
            addBubbleInternal()
        }
        return true
    }

    fun hideAll() {
        _enabled.value = false
        mainHandler.post {
            mainHandler.removeCallbacks(idleFadeRunnable)
            dismissChatInternal()
            dismissBubbleInternal()
        }
    }

    private fun dismissBubbleInternal() {
        mainHandler.removeCallbacks(idleFadeRunnable)
        bubbleView?.let { v ->
            runCatching { windowManager.removeView(v) }
            bubbleView = null
            bubbleParams = null
        }
    }

    private fun dismissChatInternal() {
        chatView?.let { v ->
            runCatching { windowManager.removeView(v) }
            chatView = null
        }
    }

    private fun scheduleIdleFade() {
        mainHandler.removeCallbacks(idleFadeRunnable)
        bubbleView?.animate()?.alpha(1f)?.setDuration(120)?.start()
        mainHandler.postDelayed(idleFadeRunnable, 3500L)
    }

    private fun snapBubbleToEdge(view: View, params: WindowManager.LayoutParams, sizePx: Int) {
        val screenW = screenWidthPx()
        val margin = dp(10)
        val targetX = if (params.x + sizePx / 2 < screenW / 2) margin else (screenW - sizePx - margin)
        val startX = params.x
        ValueAnimator.ofInt(startX, targetX).apply {
            duration = 240L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                lastX = params.x
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addBubbleInternal() {
        val sizePx = dp(54)
        val container = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.WHITE)
                setStroke(dp(2), coral)
            }
            elevation = dp(10).toFloat()
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }

        val avatar = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#F6707B"))
            }
        }
        container.addView(avatar, LinearLayout.LayoutParams(dp(46), dp(46)))

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = lastX
            y = lastY
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val touchSlop = dp(10)

        container.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    scheduleIdleFade()
                    v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90).start()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                        moved = true
                    }
                    params.x = startX + dx
                    params.y = (startY + dy).coerceIn(dp(48), context.resources.displayMetrics.heightPixels - sizePx - dp(48))
                    lastX = params.x
                    lastY = params.y
                    runCatching { windowManager.updateViewLayout(container, params) }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    if (!moved && event.action == MotionEvent.ACTION_UP) {
                        openMiniChatInternal()
                    } else {
                        snapBubbleToEdge(container, params, sizePx)
                        scheduleIdleFade()
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(container, params)
            bubbleView = container
            bubbleParams = params
            scheduleIdleFade()
        }
    }

    private fun roundedBox(bgColor: Int, strokeColor: Int, radiusDp: Int = 22): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(bgColor)
            setStroke(dp(1), strokeColor)
        }

    private fun openMiniChatInternal() {
        if (!Settings.canDrawOverlays(context)) return
        dismissBubbleInternal()
        dismissChatInternal()

        fun collapseToBubble() {
            dismissChatInternal()
            if (_enabled.value) addBubbleInternal()
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#55000000"))
            setPadding(dp(14), dp(28), dp(14), dp(20))
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setOnClickListener { collapseToBubble() }
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBox(Color.WHITE, Color.parseColor("#E2E3EA"), 26)
            elevation = dp(14).toFloat()
            setPadding(dp(16), dp(14), dp(16), dp(14))
            isClickable = true
        }

        val bar = View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(googleBlue, googleRed, googleYellow, googleGreen)
            ).apply { cornerRadius = dp(4).toFloat() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(4)
            ).apply { bottomMargin = dp(10) }
        }

        // Header
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatar = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        }

        val title = TextView(context).apply {
            text = "MIMO"
            setTextColor(inkPrimary)
            textSize = 16.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), 0, 0, 0)
        }

        val openAppBtn = TextView(context).apply {
            text = "打开主页"
            setTextColor(googleBlue)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setOnClickListener {
                collapseToBubble()
                val intent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(intent)
            }
        }

        val collapseBtn = TextView(context).apply {
            text = "收起"
            setTextColor(inkSecondary)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setPadding(dp(10), dp(6), dp(4), dp(6))
            setOnClickListener { collapseToBubble() }
        }

        header.addView(avatar, LinearLayout.LayoutParams(dp(34), dp(34)))
        header.addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(openAppBtn)
        header.addView(collapseBtn)

        // Messages area
        val messagesList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val msgScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(250)
            ).apply {
                topMargin = dp(8)
                bottomMargin = dp(10)
            }
            addView(messagesList)
        }

        var streamingBubbleView: TextView? = null

        fun renderMessages(streamingText: String? = null) {
            messagesList.removeAllViews()
            streamingBubbleView = null
            val recent = AppRepository.state.value.chatMessages.takeLast(10)
            for (m in recent) {
                val isUser = m.role == "user"
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = if (isUser) Gravity.END else Gravity.START
                    setPadding(0, dp(4), 0, dp(4))
                }
                val text = buildString {
                    append(m.content)
                    if (m.actionsExecuted.isNotEmpty()) {
                        append("\n")
                        append(m.actionsExecuted.joinToString("\n"))
                    }
                }
                val bubble = TextView(context).apply {
                    this.text = text
                    textSize = 13.5f
                    setTextColor(if (isUser) Color.WHITE else inkPrimary)
                    background = if (isUser) {
                        GradientDrawable().apply {
                            cornerRadius = dp(16).toFloat()
                            setColor(coral)
                        }
                    } else {
                        roundedBox(Color.parseColor("#F6F6F8"), Color.parseColor("#E5E7EB"), 16)
                    }
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                }
                row.addView(
                    bubble,
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                )
                messagesList.addView(row)
            }

            if (streamingText != null) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.START
                    setPadding(0, dp(4), 0, dp(4))
                }
                val liveBubble = TextView(context).apply {
                    text = streamingText.ifBlank { "MIMO 正在输入..." }
                    textSize = 13.5f
                    setTextColor(if (streamingText.isBlank()) inkSecondary else inkPrimary)
                    background = roundedBox(Color.parseColor("#F6F6F8"), Color.parseColor("#E5E7EB"), 16)
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                }
                streamingBubbleView = liveBubble
                row.addView(liveBubble)
                messagesList.addView(row)
            }
            msgScroll.post { msgScroll.fullScroll(View.FOCUS_DOWN) }
        }

        renderMessages(null)

        // Input row with IME_ACTION_SEND
        val inputRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        var isSending = false
        val input = EditText(context).apply {
            hint = "跟 MIMO 说任务、规则或聊两句..."
            setHintTextColor(Color.parseColor("#9AA0A6"))
            setTextColor(inkPrimary)
            textSize = 14f
            maxLines = 3
            imeOptions = EditorInfo.IME_ACTION_SEND
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            background = roundedBox(Color.parseColor("#F6F6F8"), Color.parseColor("#E2E3EA"), 20)
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }

        fun doSend() {
            val txt = input.text.toString().trim()
            if (txt.isEmpty() || isSending) return
            isSending = true
            input.setText("")
            val snap = AppRepository.state.value
            val rt = GuardEngine.runtime.value
            AppRepository.appendChatMessage(ChatMessage(role = "user", content = txt))
            renderMessages(streamingText = "")

            scope.launch {
                val res = OpenAiClient.agentChat(
                    snapshot = snap,
                    runtime = rt,
                    userMessage = txt,
                    onPartialReply = { partial ->
                        mainHandler.post {
                            streamingBubbleView?.setTextColor(inkPrimary)
                            streamingBubbleView?.text = partial
                            msgScroll.post { msgScroll.fullScroll(View.FOCUS_DOWN) }
                        }
                    }
                )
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
                    },
                    onFailure = { e ->
                        AppRepository.appendChatMessage(
                            ChatMessage(
                                role = "assistant",
                                content = "MIMO 刚才信号不太好（${e.message?.take(60)}），稍后再试试~"
                            )
                        )
                    }
                )
                isSending = false
                mainHandler.post { renderMessages(streamingText = null) }
            }
        }

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                doSend()
                true
            } else false
        }

        val sendBtn = Button(context).apply {
            text = "发送"
            setTextColor(Color.WHITE)
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            stateListAnimator = null
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(coral)
            }
            setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { doSend() }
        }

        inputRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        inputRow.addView(
            sendBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(8) }
        )

        card.addView(bar)
        card.addView(header)
        card.addView(msgScroll)
        card.addView(inputRow)
        root.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val scrollWrapper = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(
                root,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            0,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.FILL_HORIZONTAL
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        }

        runCatching {
            windowManager.addView(scrollWrapper, params)
            chatView = scrollWrapper
        }
    }
}
