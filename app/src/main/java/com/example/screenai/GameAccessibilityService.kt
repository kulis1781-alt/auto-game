package com.example.screenai

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Build
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.getSystemService
import com.example.ai.ScreenActionType
import com.example.ai.ScreenGameDecision
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

class GameAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "GameAccessibilitySvc"

        @Volatile
        var instance: GameAccessibilityService? = null
            private set
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        ScreenAgentBus.refreshPermissions(this)
        Log.d(TAG, "GameAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not reading text/events; gestures & optional screenshots are triggered explicitly by user capture session.
    }

    override fun onInterrupt() {
        Log.w(TAG, "GameAccessibilityService interrupted")
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        ScreenAgentBus.refreshPermissions(this)
        super.onDestroy()
    }

    fun getScreenBounds(): Pair<Int, Int> {
        val wm = getSystemService<WindowManager>()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(1) to bounds.height().coerceAtLeast(1)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(1) to dm.heightPixels.coerceAtLeast(1)
        }
    }

    suspend fun performDecision(decision: ScreenGameDecision): Boolean {
        if (decision.action == ScreenActionType.WAIT) return false
        val (w, h) = getScreenBounds()
        val sx = (decision.x * w).coerceIn(8f, w - 8f)
        val sy = (decision.y * h).coerceIn(16f, h - 16f)

        return when (decision.action) {
            ScreenActionType.TAP -> dispatchSingleStroke(
                path = Path().apply { moveTo(sx, sy) },
                durationMs = 55L
            )

            ScreenActionType.DOUBLE_TAP -> {
                val first = dispatchSingleStroke(Path().apply { moveTo(sx, sy) }, 45L)
                if (!first) return false
                kotlinx.coroutines.delay(95L)
                dispatchSingleStroke(Path().apply { moveTo(sx, sy) }, 45L)
            }

            ScreenActionType.HOLD -> dispatchSingleStroke(
                path = Path().apply { moveTo(sx, sy) },
                durationMs = decision.durationMs.coerceIn(300L, 1200L)
            )

            ScreenActionType.SWIPE -> {
                val ex = ((decision.endX ?: decision.x) * w).coerceIn(8f, w - 8f)
                val ey = ((decision.endY ?: decision.y) * h).coerceIn(16f, h - 16f)
                val path = Path().apply {
                    moveTo(sx, sy)
                    lineTo(ex, ey)
                }
                dispatchSingleStroke(
                    path = path,
                    durationMs = decision.durationMs.coerceIn(140L, 700L)
                )
            }

            ScreenActionType.WAIT -> false
        }
    }

    suspend fun captureScreenshotApi30(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val hwBuffer = screenshot.hardwareBuffer
                        val colorSpace = screenshot.colorSpace
                        val wrapped = Bitmap.wrapHardwareBuffer(hwBuffer, colorSpace)
                        val software = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                        wrapped?.recycle()
                        hwBuffer.close()
                        if (cont.isActive) cont.resume(software)
                    }

                    override fun onFailure(errorCode: Int) {
                        Log.w(TAG, "takeScreenshot failed code=$errorCode")
                        if (cont.isActive) cont.resume(null)
                    }
                }
            )
        }
    }

    private suspend fun dispatchSingleStroke(path: Path, durationMs: Long): Boolean {
        return suspendCancellableCoroutine { cont ->
            val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            val accepted = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null
            )
            if (!accepted && cont.isActive) {
                cont.resume(false)
            }
        }
    }
}
