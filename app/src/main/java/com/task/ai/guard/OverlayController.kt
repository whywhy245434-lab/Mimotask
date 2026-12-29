package com.task.ai.guard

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
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.task.ai.MainActivity
import com.task.ai.R
import com.task.ai.data.AppRule

class OverlayController(private val context: Context) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentView: View? = null
    private var pillView: View? = null
    private var pillDismissRunnable: Runnable? = null

    private val accentBlue = Color.parseColor("#2563EB")
    private val accentCoral = Color.parseColor("#F25C6E")
    private val accentAmber = Color.parseColor("#D97706")
    private val accentMint = Color.parseColor("#10B981")
    private val inkPrimary = Color.parseColor("#111827")
    private val inkSecondary = Color.parseColor("#6B7280")

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    fun dismiss() {
        mainHandler.post {
            currentView?.let { v ->
                runCatching { windowManager.removeView(v) }
                currentView = null
            }
        }
    }

    private fun showView(view: View, focusable: Boolean, fullScreen: Boolean) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            currentView?.let { old ->
                runCatching { windowManager.removeView(old) }
                currentView = null
            }

            val flags = if (focusable) {
                0
            } else {
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                if (fullScreen) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = if (fullScreen) Gravity.FILL else Gravity.TOP or Gravity.CENTER_HORIZONTAL
                if (focusable) {
                    @Suppress("DEPRECATION")
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                }
            }

            val finalView = if (focusable && fullScreen) {
                ScrollView(context).apply {
                    isFillViewport = true
                    isVerticalScrollBarEnabled = false
                    addView(
                        view,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
            } else {
                view
            }

            runCatching {
                windowManager.addView(finalView, params)
                currentView = finalView
                finalView.translationY = -dp(24).toFloat()
                finalView.alpha = 0f
                finalView.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(220L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    fun showSilentPassPill(
        appName: String,
        extendMinutes: Int,
        reason: String = "识别为学习内容"
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            pillDismissRunnable?.let { mainHandler.removeCallbacks(it) }
            pillDismissRunnable = null
            pillView?.let { old ->
                runCatching { windowManager.removeView(old) }
                pillView = null
            }

            val wrapper = FrameLayout(context).apply {
                clipChildren = false
                clipToPadding = false
                setPadding(dp(16), dp(44), dp(16), dp(12))
            }

            val pill = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(50).toFloat()
                    setColor(Color.parseColor("#E6171A21"))
                    setStroke(dp(1), Color.parseColor("#33FFFFFF"))
                }
                elevation = dp(12).toFloat()
                setPadding(dp(10), dp(8), dp(14), dp(8))
            }

            val avatar = ImageView(context).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CFE0D6"))
                }
            }

            val mintDot = View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#34D399"))
                }
            }

            val prefix = when {
                reason.isNotBlank() && reason != "识别为学习内容" && reason.length <= 10 -> reason
                else -> "识别为学习"
            }
            val labelText = "$prefix · 静默放行 +${extendMinutes}m"
            val label = TextView(context).apply {
                text = labelText
                setTextColor(Color.WHITE)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }

            pill.addView(avatar, LinearLayout.LayoutParams(dp(22), dp(22)))
            pill.addView(
                mintDot,
                LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                    marginStart = dp(8)
                    marginEnd = dp(7)
                }
            )
            pill.addView(
                label,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            wrapper.addView(
                pill,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL
                )
            )

            val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType(),
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }

            runCatching {
                windowManager.addView(wrapper, params)
                pillView = wrapper
                pill.translationY = -dp(36).toFloat()
                pill.alpha = 0f
                pill.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(240L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()

                val dismissTask = Runnable {
                    pill.animate()
                        .translationY(-dp(28).toFloat())
                        .alpha(0f)
                        .setDuration(240L)
                        .setInterpolator(DecelerateInterpolator())
                        .withEndAction {
                            if (pillView === wrapper) {
                                runCatching { windowManager.removeView(wrapper) }
                                pillView = null
                            }
                        }
                        .start()
                }
                pillDismissRunnable = dismissTask
                mainHandler.postDelayed(dismissTask, 2600L)
            }
        }
    }

    private fun roundedBox(bgColor: Int, strokeColor: Int, radiusDp: Int = 24): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(bgColor)
            setStroke(dp(1), strokeColor)
        }

    private fun accentHairline(color: Int = accentBlue): View = View(context).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(50).toFloat()
            setColor(color)
        }
        alpha = 0.22f
        layoutParams = LinearLayout.LayoutParams(
            dp(42),
            dp(4)
        ).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(12)
        }
    }

    private fun mimoAvatarHeader(
        badgeText: String,
        badgeBgColor: Int,
        badgeTextColor: Int,
        centered: Boolean = false
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = if (centered) Gravity.CENTER else Gravity.CENTER_VERTICAL
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(10)
        }

        val avatar = ImageView(context).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#CFE0D6"))
            }
        }

        val pill = TextView(context).apply {
            text = badgeText
            setTextColor(badgeTextColor)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(badgeBgColor)
            }
            setPadding(dp(11), dp(4), dp(11), dp(4))
        }

        addView(avatar, LinearLayout.LayoutParams(dp(26), dp(26)))
        addView(
            pill,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dp(8)
            }
        )
    }

    private fun badgePill(text: String, bgColor: Int, textColor: Int): TextView =
        TextView(context).apply {
            this.text = text
            setTextColor(textColor)
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(bgColor)
            }
            setPadding(dp(12), dp(5), dp(12), dp(5))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(10)
            }
        }

    private fun pillButton(text: String, bgColor: Int, textColor: Int, onClick: () -> Unit): Button =
        Button(context).apply {
            this.text = text
            setTextColor(textColor)
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            stateListAnimator = null
            background = GradientDrawable().apply {
                cornerRadius = dp(50).toFloat()
                setColor(bgColor)
            }
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setOnClickListener { onClick() }
        }

    fun openTaskApp() {
        dismiss()
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(intent)
    }

    fun showTimeoutExcuseOverlay(
        rule: AppRule,
        usedTodayMin: Int,
        onSubmitExcuse: (String, (String) -> Unit) -> Unit,
        onReturnToTask: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.parseColor("#B3E8F0FE"))
                setPadding(dp(20), dp(40), dp(20), dp(24))
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#DADCE0"), 26)
                elevation = dp(10).toFloat()
                setPadding(dp(22), dp(20), dp(22), dp(20))
            }

            val header = mimoAvatarHeader(
                "✨ MIMO 温柔提醒",
                Color.parseColor("#EFF6FF"),
                Color.parseColor("#1D4ED8")
            )

            val title = TextView(context).apply {
                text = "已经刷了一会儿 ${rule.appName} 啦"
                setTextColor(inkPrimary)
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
            }

            val subtitle = TextView(context).apply {
                text = "今天已陪伴 ${usedTodayMin}/${rule.dailyLimitMin} 分钟\n如果是查资料或忙正事：${rule.allowedPurposes}"
                setTextColor(inkSecondary)
                textSize = 13.5f
                background = roundedBox(Color.parseColor("#F8FAFF"), Color.parseColor("#D2E3FC"), 14)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(10)
                    bottomMargin = dp(12)
                }
            }

            val input = EditText(context).apply {
                hint = "如果正在查资料或有需要，跟我说一声就好~"
                setHintTextColor(Color.parseColor("#9AA0A6"))
                setTextColor(inkPrimary)
                textSize = 14f
                minLines = 2
                background = roundedBox(Color.parseColor("#F8F9FA"), Color.parseColor("#DADCE0"), 16)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            val feedback = TextView(context).apply {
                text = ""
                setTextColor(accentCoral)
                textSize = 13f
                setPadding(0, dp(8), 0, dp(10))
            }

            val btnRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }

            val backBtn = pillButton("回 MimoTask 歇会儿", Color.parseColor("#F1F3F4"), inkPrimary) {
                onReturnToTask()
                openTaskApp()
            }

            val submitBtn = pillButton("告诉 AI 继续看", accentBlue, Color.WHITE) {
                val reason = input.text.toString().trim()
                feedback.setTextColor(accentBlue)
                feedback.text = "正在听你说..."
                onSubmitExcuse(reason) { msg ->
                    mainHandler.post {
                        feedback.setTextColor(accentCoral)
                        feedback.text = msg
                    }
                }
            }

            val lpBtn = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }

            btnRow.addView(backBtn)
            btnRow.addView(submitBtn, lpBtn)

            card.addView(accentHairline(accentBlue))
            card.addView(header)
            card.addView(title)
            card.addView(subtitle)
            card.addView(input)
            card.addView(feedback)
            card.addView(btnRow)
            container.addView(card)

            showView(container, focusable = true, fullScreen = true)
        }
    }

    fun showWarningCard(
        appName: String,
        verdict: String,
        scoreDelta: Int,
        onContinue: () -> Unit,
        onReturnToTask: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val wrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(42), dp(16), dp(16))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#FDE293"), 24)
                elevation = dp(10).toFloat()
                setPadding(dp(20), dp(18), dp(20), dp(18))
            }

            val header = mimoAvatarHeader(
                "💬 MIMO 轻声提醒 · $appName",
                Color.parseColor("#FEF3C7"),
                Color.parseColor("#B45309")
            )

            val body = TextView(context).apply {
                text = "$verdict\n自律分 $scoreDelta（没关系，慢慢找回节奏就好~）"
                setTextColor(inkPrimary)
                textSize = 14f
                setPadding(0, dp(2), 0, dp(14))
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }

            val dismissBtn = pillButton("好的，我知道啦", Color.parseColor("#F1F3F4"), inkPrimary) {
                dismiss()
                onContinue()
            }
            val backBtn = pillButton("回 MimoTask 换换节奏", accentBlue, Color.WHITE) {
                onReturnToTask()
                openTaskApp()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }

            row.addView(dismissBtn)
            row.addView(backBtn, lp)

            card.addView(accentHairline(accentAmber))
            card.addView(header)
            card.addView(body)
            card.addView(row)
            wrapper.addView(card)

            showView(wrapper, focusable = true, fullScreen = false)
        }
    }

    fun showHardBlockOverlay(
        appName: String,
        reason: String,
        unfinishedPreview: String,
        onSubmitExcuse: ((String, (String) -> Unit) -> Unit)? = null
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val root = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(
                        Color.parseColor("#E8F0FE"),
                        Color.parseColor("#FFFFFF"),
                        Color.parseColor("#E6F4EA")
                    )
                )
                setPadding(dp(24), dp(40), dp(24), dp(36))
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#DADCE0"), 28)
                elevation = dp(12).toFloat()
                setPadding(dp(22), dp(22), dp(22), dp(22))
                gravity = Gravity.CENTER_HORIZONTAL
            }

            val header = mimoAvatarHeader(
                "☀️ MIMO 提醒你歇会儿",
                Color.parseColor("#EFF6FF"),
                Color.parseColor("#1D4ED8"),
                centered = true
            )

            val title = TextView(context).apply {
                text = "让眼睛离开 $appName 休息一下 🌿"
                setTextColor(inkPrimary)
                textSize = 20f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, dp(6))
            }

            val desc = TextView(context).apply {
                text = reason
                setTextColor(inkSecondary)
                textSize = 13.5f
                gravity = Gravity.CENTER
                setPadding(0, 0, 0, dp(14))
            }

            val taskBox = TextView(context).apply {
                text = "也许做点这些小事会让你更轻松：\n$unfinishedPreview"
                setTextColor(inkPrimary)
                textSize = 13.5f
                background = roundedBox(Color.parseColor("#E6F4EA"), Color.parseColor("#CEEAD6"), 16)
                setPadding(dp(14), dp(12), dp(14), dp(12))
            }

            val boxLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            card.addView(accentHairline(accentMint))
            card.addView(header)
            card.addView(title)
            card.addView(desc)
            card.addView(taskBox, boxLp)

            if (onSubmitExcuse != null) {
                val excuseInput = EditText(context).apply {
                    hint = "如果现在有正事或想查资料，告诉我一声就能继续看~"
                    setHintTextColor(Color.parseColor("#9AA0A6"))
                    setTextColor(inkPrimary)
                    textSize = 14f
                    minLines = 2
                    background = roundedBox(Color.parseColor("#F8F9FA"), Color.parseColor("#DADCE0"), 16)
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                }
                val inputLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(14) }

                val feedback = TextView(context).apply {
                    text = ""
                    setTextColor(accentCoral)
                    textSize = 13f
                    setPadding(0, dp(6), 0, dp(6))
                }

                val submitExcuseBtn = pillButton("跟 AI 说一声，多看一会儿", accentMint, Color.WHITE) {
                    val txt = excuseInput.text.toString().trim()
                    feedback.setTextColor(accentBlue)
                    feedback.text = "正在听你说..."
                    onSubmitExcuse(txt) { msg ->
                        mainHandler.post {
                            feedback.setTextColor(accentCoral)
                            feedback.text = msg
                        }
                    }
                }
                val submitLp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }

                card.addView(excuseInput, inputLp)
                card.addView(feedback)
                card.addView(submitExcuseBtn, submitLp)
            }

            val returnBtn = pillButton("好呀，回 MimoTask 看看", accentBlue, Color.WHITE) {
                openTaskApp()
            }.apply {
                textSize = 15f
            }

            val btnLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }

            card.addView(returnBtn, btnLp)

            root.addView(
                card,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )

            showView(root, focusable = true, fullScreen = true)
        }
    }

    fun showPhoneBreakRecommendation(
        continuousMinutes: Int,
        recommendedTasks: String,
        onSnooze: () -> Unit,
        onOpenTask: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val wrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(42), dp(16), dp(16))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#DADCE0"), 24)
                elevation = dp(10).toFloat()
                setPadding(dp(20), dp(18), dp(20), dp(18))
            }

            val header = mimoAvatarHeader(
                "🌟 已连续用机 ${continuousMinutes} 分钟 · 换件事做吧",
                Color.parseColor("#ECFDF5"),
                Color.parseColor("#047857")
            )

            val body = TextView(context).apply {
                text = "挑一件任务栏里的事活动一下大脑：\n\n$recommendedTasks"
                setTextColor(inkPrimary)
                textSize = 14f
                background = roundedBox(Color.parseColor("#F8FAFF"), Color.parseColor("#D2E3FC"), 14)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = dp(14)
                }
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }

            val snoozeBtn = pillButton("15 分钟后再提醒", Color.parseColor("#F1F3F4"), inkPrimary) {
                dismiss()
                onSnooze()
            }
            val goBtn = pillButton("去任务栏做这件事", accentMint, Color.WHITE) {
                onOpenTask()
                openTaskApp()
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }

            row.addView(snoozeBtn)
            row.addView(goBtn, lp)

            card.addView(accentHairline(accentMint))
            card.addView(header)
            card.addView(body)
            card.addView(row)
            wrapper.addView(card)

            showView(wrapper, focusable = true, fullScreen = false)
        }
    }

    fun showMimoCheckInCard(
        title: String,
        message: String,
        onQuickReply: (String, (String) -> Unit) -> Unit,
        onDismiss: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val wrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(36), dp(16), dp(16))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#DADCE0"), 24)
                elevation = dp(12).toFloat()
                setPadding(dp(18), dp(16), dp(18), dp(16))
            }

            val header = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 0, 0, dp(10))
            }

            val avatar = ImageView(context).apply {
                setImageResource(R.drawable.ic_launcher_foreground)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
            }

            val titleView = TextView(context).apply {
                text = "MIMO · $title"
                setTextColor(inkPrimary)
                textSize = 15.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(10), 0, 0, 0)
            }

            val closeBtn = TextView(context).apply {
                text = "稍后聊"
                setTextColor(inkSecondary)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(10), dp(4), dp(4), dp(4))
                setOnClickListener {
                    dismiss()
                    onDismiss()
                }
            }

            header.addView(avatar, LinearLayout.LayoutParams(dp(34), dp(34)))
            header.addView(titleView, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            header.addView(closeBtn)

            val msgView = TextView(context).apply {
                text = message
                setTextColor(inkPrimary)
                textSize = 14.5f
                background = roundedBox(Color.parseColor("#F8FAFF"), Color.parseColor("#D2E3FC"), 16)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            val replyStatus = TextView(context).apply {
                text = ""
                setTextColor(accentMint)
                textSize = 13f
                visibility = View.GONE
                setPadding(dp(4), 0, dp(4), dp(8))
            }

            val inputRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val input = EditText(context).apply {
                hint = "回 MIMO 一句（可直接安排或聊两句）..."
                setHintTextColor(Color.parseColor("#9AA0A6"))
                setTextColor(inkPrimary)
                textSize = 14f
                maxLines = 2
                background = roundedBox(Color.parseColor("#F8F9FA"), Color.parseColor("#DADCE0"), 20)
                setPadding(dp(14), dp(9), dp(14), dp(9))
            }

            val sendBtn = pillButton("回复", accentCoral, Color.WHITE) {
                val txt = input.text.toString().trim()
                if (txt.isEmpty()) return@pillButton
                input.setText("")
                replyStatus.visibility = View.VISIBLE
                replyStatus.setTextColor(accentBlue)
                replyStatus.text = "MIMO 正在回复..."
                onQuickReply(txt) { reply ->
                    mainHandler.post {
                        replyStatus.visibility = View.VISIBLE
                        replyStatus.setTextColor(inkPrimary)
                        replyStatus.text = "MIMO：$reply"
                    }
                }
            }

            inputRow.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            inputRow.addView(
                sendBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            )

            card.addView(accentHairline(accentCoral))
            card.addView(header)
            card.addView(msgView)
            card.addView(replyStatus)
            card.addView(inputRow)
            wrapper.addView(card)

            showView(wrapper, focusable = true, fullScreen = false)
        }
    }

    fun showTaskFollowUpCard(
        taskTitle: String,
        reAskMinutes: Int,
        onCompleted: () -> Unit,
        onInProgressMuteTwoDays: () -> Unit,
        onInProgressAskLater: () -> Unit,
        onNotStartedProcrastination: () -> Unit,
        onNotStartedCancelled: () -> Unit,
        onDismiss: () -> Unit
    ) {
        if (!Settings.canDrawOverlays(context)) return
        mainHandler.post {
            val wrapper = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(36), dp(16), dp(16))
            }

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedBox(Color.WHITE, Color.parseColor("#DADCE0"), 24)
                elevation = dp(12).toFloat()
                setPadding(dp(18), dp(16), dp(18), dp(16))
            }

            val header = mimoAvatarHeader(
                "MIMO 任务回访",
                Color.parseColor("#EFF6FF"),
                Color.parseColor("#1D4ED8")
            )

            val title = TextView(context).apply {
                text = "「$taskTitle」计划时间已过，完成得怎么样？"
                setTextColor(inkPrimary)
                textSize = 16.5f
                setTypeface(null, Typeface.BOLD)
                setPadding(0, 0, 0, dp(12))
            }

            // Dynamic sub-options container
            val subContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setPadding(0, dp(10), 0, 0)
            }

            val mainRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val doneBtn = pillButton("已完成", accentMint, Color.WHITE) {
                dismiss()
                onCompleted()
            }

            val inProgBtn = pillButton("进行中", accentBlue, Color.WHITE) {
                subContainer.removeAllViews()
                subContainer.visibility = View.VISIBLE
                val hint = TextView(context).apply {
                    text = "辛苦啦！需要 MIMO 怎么配合你？"
                    setTextColor(inkSecondary)
                    textSize = 13f
                    setPadding(0, 0, 0, dp(8))
                }
                val mute2Days = pillButton("暂时不要过问（2天内不打扰）", Color.parseColor("#F1F3F4"), inkPrimary) {
                    dismiss()
                    onInProgressMuteTwoDays()
                }
                val askLater = pillButton("过段时间再问（${reAskMinutes}分钟后）", accentBlue, Color.WHITE) {
                    dismiss()
                    onInProgressAskLater()
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
                subContainer.addView(hint)
                subContainer.addView(askLater, lp)
                subContainer.addView(mute2Days, lp)
            }

            val notStartedBtn = pillButton("未开始", Color.parseColor("#F1F3F4"), inkPrimary) {
                subContainer.removeAllViews()
                subContainer.visibility = View.VISIBLE
                val hint = TextView(context).apply {
                    text = "没关系，这次是什么原因呀？"
                    setTextColor(inkSecondary)
                    textSize = 13f
                    setPadding(0, 0, 0, dp(8))
                }
                val procBtn = pillButton("有点拖延（自动顺延重排）", Color.parseColor("#F25C6E"), Color.WHITE) {
                    dismiss()
                    onNotStartedProcrastination()
                }
                val cancelBtn = pillButton("安排取消（标记跳过）", Color.parseColor("#F1F3F4"), inkPrimary) {
                    dismiss()
                    onNotStartedCancelled()
                }
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
                subContainer.addView(hint)
                subContainer.addView(procBtn, lp)
                subContainer.addView(cancelBtn, lp)
            }

            val btnLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            val lastLp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

            mainRow.addView(doneBtn, btnLp)
            mainRow.addView(inProgBtn, btnLp)
            mainRow.addView(notStartedBtn, lastLp)

            val laterClose = TextView(context).apply {
                text = "先收起"
                setTextColor(inkSecondary)
                textSize = 12.5f
                gravity = Gravity.END
                setPadding(0, dp(10), dp(4), 0)
                setOnClickListener {
                    dismiss()
                    onDismiss()
                }
            }

            card.addView(accentHairline(accentBlue))
            card.addView(header)
            card.addView(title)
            card.addView(mainRow)
            card.addView(subContainer)
            card.addView(laterClose)
            wrapper.addView(card)

            showView(wrapper, focusable = true, fullScreen = false)
        }
    }
}
