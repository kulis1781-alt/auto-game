package com.example.screenai

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings
import android.text.TextUtils
import com.example.ai.ScreenGameDecision
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ScreenActionLogItem(
    val id: Long,
    val timestamp: Long,
    val game: String,
    val actionLabel: String,
    val coordsText: String,
    val reasoning: String,
    val executed: Boolean
)

data class ScreenAgentStatus(
    val isServiceRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isAnalyzing: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val isOverlayEnabled: Boolean = false,
    val autoExecuteGestures: Boolean = true,
    val intervalMs: Long = 1500L,
    val userGoalHint: String = "",
    val lastStatus: String = "Готов к захвату экрана",
    val lastError: String? = null,
    val lastDecision: ScreenGameDecision? = null,
    val lastFramePreview: Bitmap? = null,
    val actionsCount: Int = 0,
    val actionLog: List<ScreenActionLogItem> = emptyList()
)

object ScreenAgentBus {
    private val _status = MutableStateFlow(ScreenAgentStatus())
    val status: StateFlow<ScreenAgentStatus> = _status.asStateFlow()

    private var logIdCounter = 1L

    fun updateServiceState(running: Boolean, paused: Boolean = false, message: String? = null) {
        _status.update {
            it.copy(
                isServiceRunning = running,
                isPaused = paused,
                isAnalyzing = if (!running) false else it.isAnalyzing,
                lastStatus = message ?: it.lastStatus,
                lastError = if (running) null else it.lastError
            )
        }
    }

    fun setAnalyzing(analyzing: Boolean, statusText: String) {
        _status.update {
            it.copy(
                isAnalyzing = analyzing,
                lastStatus = statusText
            )
        }
    }

    fun setPaused(paused: Boolean) {
        _status.update {
            it.copy(
                isPaused = paused,
                lastStatus = if (paused) "Пауза — захват приостановлен" else "Анализирую экран..."
            )
        }
    }

    fun setAutoExecute(enabled: Boolean) {
        _status.update { it.copy(autoExecuteGestures = enabled) }
    }

    fun setIntervalMs(ms: Long) {
        _status.update { it.copy(intervalMs = ms.coerceIn(700L, 6000L)) }
    }

    fun setUserGoalHint(hint: String) {
        _status.update { it.copy(userGoalHint = hint) }
    }

    fun setError(message: String?) {
        _status.update {
            it.copy(
                isAnalyzing = false,
                lastError = message,
                lastStatus = message ?: it.lastStatus
            )
        }
    }

    fun setPreviewFrame(bitmap: Bitmap?) {
        _status.update { it.copy(lastFramePreview = bitmap) }
    }

    fun recordDecision(decision: ScreenGameDecision, executed: Boolean, framePreview: Bitmap?) {
        val coords = if (decision.endX != null && decision.endY != null && decision.action.name == "SWIPE") {
            "(${pct(decision.x)},${pct(decision.y)})→(${pct(decision.endX)},${pct(decision.endY)})"
        } else {
            "(${pct(decision.x)},${pct(decision.y)})"
        }
        val entry = ScreenActionLogItem(
            id = logIdCounter++,
            timestamp = System.currentTimeMillis(),
            game = decision.detectedGame,
            actionLabel = decision.action.label,
            coordsText = coords,
            reasoning = decision.reasoning,
            executed = executed
        )
        _status.update { cur ->
            cur.copy(
                isAnalyzing = false,
                lastError = null,
                lastDecision = decision,
                lastFramePreview = framePreview ?: cur.lastFramePreview,
                actionsCount = cur.actionsCount + if (executed) 1 else 0,
                lastStatus = "${decision.detectedGame}: ${decision.reasoning}",
                actionLog = (listOf(entry) + cur.actionLog).take(30)
            )
        }
    }

    fun clearLog() {
        _status.update {
            it.copy(
                actionsCount = 0,
                actionLog = emptyList(),
                lastDecision = null,
                lastError = null
            )
        }
    }

    fun refreshPermissions(context: Context) {
        val accEnabled = isAccessibilityServiceEnabled(context) || GameAccessibilityService.instance != null
        val overlayEnabled = Settings.canDrawOverlays(context)
        _status.update {
            it.copy(
                isAccessibilityEnabled = accEnabled,
                isOverlayEnabled = overlayEnabled
            )
        }
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, GameAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private fun pct(v: Float): String = "${(v * 100).toInt()}%"
}
