package com.task.ai.guard

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class GuardAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GuardAccessibilityService? = null
            private set

        private val screenshotExecutor = Executors.newSingleThreadExecutor()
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
        val root = rootInActiveWindow ?: return ""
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

        runCatching { dfs(root) }
        return sb.toString().trim()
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
