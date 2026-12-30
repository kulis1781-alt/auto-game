package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "ScreenGameAgent"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class ScreenActionType(val label: String) {
    TAP("Тап"),
    DOUBLE_TAP("Двойной тап"),
    SWIPE("Свайп"),
    HOLD("Удержание"),
    WAIT("Ожидание")
}

data class ScreenGameDecision(
    val detectedGame: String,
    val action: ScreenActionType,
    val x: Float,
    val y: Float,
    val endX: Float?,
    val endY: Float?,
    val durationMs: Long,
    val waitMs: Long,
    val confidence: Float,
    val reasoning: String,
    val completed: Boolean
)

class ScreenGameAgent {

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "detectedGame" to Schema.string(description = "Короткое название игры или экрана на русском"),
            "action" to Schema.enumeration(
                values = listOf("TAP", "DOUBLE_TAP", "SWIPE", "HOLD", "WAIT"),
                description = "Следующее действие на экране"
            ),
            "x" to Schema.double(description = "Нормализованная координата X от 0.0 (левый край) до 1.0 (правый край)"),
            "y" to Schema.double(description = "Нормализованная координата Y от 0.0 (верхний край) до 1.0 (нижний край)"),
            "endX" to Schema.double(description = "Конечная X для SWIPE (0.0..1.0)", nullable = true),
            "endY" to Schema.double(description = "Конечная Y для SWIPE (0.0..1.0)", nullable = true),
            "durationMs" to Schema.integer(description = "Длительность свайпа или удержания в мс (120..900)", nullable = true),
            "waitMs" to Schema.integer(description = "Рекомендуемая пауза до следующего кадра в мс", nullable = true),
            "confidence" to Schema.double(description = "Уверенность от 0.0 до 1.0"),
            "reasoning" to Schema.string(description = "Краткое объяснение хода на русском (до 120 символов)"),
            "completed" to Schema.boolean(description = "true если уровень пройден или экран финала/меню")
        ),
        optionalProperties = listOf("endX", "endY", "durationMs", "waitMs")
    )

    private val systemPrompt = content {
        text(
            "Ты — автономный ИИ-игрок для Android. Тебе присылают скриншот экрана с игрой. " +
                "Определи игру, текущее состояние и верни СТРОГО одно следующее оптимальное действие в формате JSON. " +
                "Все координаты нормализованы от 0.0 до 1.0 (0,0 — верхний левый угол, 1,1 — нижний правый). " +
                "Если видна кнопка Play/Start/Начать/Заново/Continue/Next, нажми на неё через TAP. " +
                "Не нажимай на системную строку состояния или плавающий оверлей НейроАркады (обычно компактная капсула сбоку). " +
                "Для игр вроде 2048, Змейка, раннеров или свайп-головоломок используй SWIPE с чётким направлением. " +
                "Для пазлов, кликеров, кнопок, сапёра, карт используй TAP точно в центр цели. " +
                "Если экран загружается или идёт анимация, верни WAIT. " +
                "Объясняй reasoning кратко и понятно по-русски."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = decisionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeFrame(
        frame: Bitmap,
        userGoalHint: String,
        recentHistory: List<String>
    ): ScreenGameDecision {
        val scaled = scaleForInference(frame, maxEdge = 768)
        val contextBlock = buildString {
            append("Проанализируй этот кадр экрана и выбери следующий лучший ход.")
            if (userGoalHint.isNotBlank()) {
                append("\nПодсказка пользователя: ").append(userGoalHint.trim())
            }
            if (recentHistory.isNotEmpty()) {
                append("\nПоследние твои ходы (избегай зацикливания): ")
                append(recentHistory.takeLast(4).joinToString(" | "))
            }
        }

        val prompt = content {
            image(scaled)
            text(contextBlock)
        }

        val rawJson = try {
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Screen analysis timed out after fallback", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Screen analysis failed", e)
            throw e
        } finally {
            if (scaled !== frame && !scaled.isRecycled) {
                scaled.recycle()
            }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Нейросеть вернула пустой ответ.")
        }

        return parseDecisionJson(rawJson)
    }

    private fun parseDecisionJson(jsonString: String): ScreenGameDecision {
        val obj = JSONObject(jsonString)
        val actionStr = obj.optString("action", "WAIT").uppercase()
        val action = ScreenActionType.entries.firstOrNull { it.name == actionStr } ?: ScreenActionType.WAIT
        val x = obj.optDouble("x", 0.5).toFloat().coerceIn(0.02f, 0.98f)
        val y = obj.optDouble("y", 0.5).toFloat().coerceIn(0.04f, 0.96f)
        val endX = if (obj.has("endX") && !obj.isNull("endX")) {
            obj.optDouble("endX", x.toDouble()).toFloat().coerceIn(0.02f, 0.98f)
        } else null
        val endY = if (obj.has("endY") && !obj.isNull("endY")) {
            obj.optDouble("endY", y.toDouble()).toFloat().coerceIn(0.04f, 0.96f)
        } else null
        val duration = obj.optLong("durationMs", if (action == ScreenActionType.SWIPE) 260L else 600L)
            .coerceIn(100L, 1200L)
        val wait = obj.optLong("waitMs", 1200L).coerceIn(350L, 5000L)
        val confidence = obj.optDouble("confidence", 0.5).toFloat().coerceIn(0f, 1f)
        val reasoning = obj.optString("reasoning", "Выполняю действие").ifBlank { "Выполняю действие" }
        val game = obj.optString("detectedGame", "Игра").ifBlank { "Игра" }
        val completed = obj.optBoolean("completed", false)

        return ScreenGameDecision(
            detectedGame = game,
            action = action,
            x = x,
            y = y,
            endX = endX,
            endY = endY,
            durationMs = duration,
            waitMs = wait,
            confidence = confidence,
            reasoning = reasoning,
            completed = completed
        )
    }

    private fun scaleForInference(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longest = maxOf(w, h)
        if (longest <= maxEdge || longest <= 0) return src
        val ratio = maxEdge.toFloat() / longest
        val nw = (w * ratio).toInt().coerceAtLeast(64)
        val nh = (h * ratio).toInt().coerceAtLeast(64)
        return Bitmap.createScaledBitmap(src, nw, nh, true)
    }
}
