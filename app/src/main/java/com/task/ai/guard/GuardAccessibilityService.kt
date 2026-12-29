package com.task.ai.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class GuardAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GuardAccessibilityService? = null
            private set

        private val screenshotExecutor = Executors.newSingleThreadExecutor()

        private val lastMeaningfulTextByPkg = ConcurrentHashMap<String, Pair<Long, String>>()
        private const val FULLSCREEN_CACHE_TTL_MS = 20L * 60_000L

        private val REGEX_VERIFY_CODE = Regex("验证码[:：\\s]*\\d{4,6}")
        private val REGEX_EMAIL = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")
        private val REGEX_ID_CARD = Regex("\\b\\d{17}[\\dXx]\\b")
        private val REGEX_BANK_CARD = Regex("(?<!\\d)\\d{16,19}(?!\\d)")
        private val REGEX_MOBILE = Regex("(?<!\\d)1[3-9]\\d{9}(?!\\d)")

        fun redactSensitiveText(raw: String): String {
            if (raw.isEmpty()) return raw
            return raw
                .replace(REGEX_VERIFY_CODE, "验证码[已脱敏]")
                .replace(REGEX_EMAIL, "[邮箱已脱敏]")
                .replace(REGEX_ID_CARD, "[证件号已脱敏]")
                .replace(REGEX_BANK_CARD, "[卡号已脱敏]")
                .replace(REGEX_MOBILE, "[手机号已脱敏]")
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        GuardEngine.onAccessibilityConnected()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString() ?: return
            GuardEngine.onForegroundAppChanged(pkg)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        if (instance === this) instance = null
        GuardEngine.onAccessibilityDisconnected()
        super.onDestroy()
    }

    fun captureScreenText(): String {
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()?.takeIf { it.isNotBlank() }
            ?: GuardEngine.runtime.value.activePackage
        val sb = StringBuilder()
        var visited = 0

        fun dfs(node: AccessibilityNodeInfo?) {
            if (node == null || visited >= 120 || sb.length >= 1800) return
            visited++
            val text = node.text?.toString()?.trim()
            if (!text.isNullOrEmpty() && text.length > 1) {
                sb.append(text).append(' ')
            }
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc != text && desc.length > 1) {
                sb.append(desc).append(' ')
            }
            val count = node.childCount
            for (i in 0 until count) {
                if (visited >= 120 || sb.length >= 1800) break
                val child = node.getChild(i)
                if (child != null) {
                    dfs(child)
                }
            }
        }

        if (root != null) {
            runCatching { dfs(root) }
        }
        val redacted = redactSensitiveText(sb.toString().trim())
        val now = System.currentTimeMillis()
        if (pkg.isNotBlank()) {
            if (redacted.length >= 20) {
                lastMeaningfulTextByPkg[pkg] = now to redacted
            } else if (redacted.length < 15) {
                val cached = lastMeaningfulTextByPkg[pkg]
                if (cached != null && now - cached.first <= FULLSCREEN_CACHE_TTL_MS) {
                    return "[全屏前页面标题参考] ${cached.second}"
                }
            }
        }
        return redacted
    }

    fun captureCompressedScreenshotBase64(onResult: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            onResult(null)
            return
        }

        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                screenshotExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        var hwBitmap: Bitmap? = null
                        var swBitmap: Bitmap? = null
                        var scaled: Bitmap? = null
                        try {
                            hwBitmap = Bitmap.wrapHardwareBuffer(
                                screenshot.hardwareBuffer,
                                screenshot.colorSpace
                            )
                            if (hwBitmap == null) {
                                onResult(null)
                                return
                            }
                            swBitmap = hwBitmap.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap.recycle()
                            hwBitmap = null

                            val maxDim = 720
                            val w = swBitmap.width
                            val h = swBitmap.height
                            val ratio = minOf(1f, maxDim.toFloat() / maxOf(w, h).toFloat())
                            val targetW = (w * ratio).toInt().coerceAtLeast(1)
                            val targetH = (h * ratio).toInt().coerceAtLeast(1)

                            scaled = if (ratio < 1f) {
                                Bitmap.createScaledBitmap(swBitmap, targetW, targetH, true)
                            } else {
                                swBitmap
                            }

                            val baos = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 58, baos)
                            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                            onResult(encoded)
                        } catch (_: Exception) {
                            onResult(null)
                        } finally {
                            runCatching {
                                if (scaled != null && scaled !== swBitmap) scaled.recycle()
                            }
                            runCatching { swBitmap?.recycle() }
                            runCatching { hwBitmap?.recycle() }
                            runCatching { screenshot.hardwareBuffer.close() }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        onResult(null)
                    }
                }
            )
        } catch (_: Exception) {
            onResult(null)
        }
    }
}
