package com.example.screenai

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.getSystemService
import com.example.MainActivity
import com.example.R
import com.example.ai.ScreenGameAgent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

class ScreenAgentService : Service() {

    companion object {
        private const val TAG = "ScreenAgentService"
        private const val CHANNEL_ID = "screen_ai_capture"
        private const val NOTIFICATION_ID = 4201

        const val ACTION_START = "com.example.screenai.START"
        const val ACTION_STOP = "com.example.screenai.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.example.screenai.TOGGLE_PAUSE"
        const val ACTION_STEP_ONCE = "com.example.screenai.STEP_ONCE"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"

        fun createStartIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, ScreenAgentService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, ScreenAgentService::class.java).apply {
                action = ACTION_STOP
            }
        }

        fun createPauseIntent(context: Context): Intent {
            return Intent(context, ScreenAgentService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val agent = ScreenGameAgent()
    private val recentHistory = mutableListOf<String>()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var loopJob: Job? = null

    private var overlayView: View? = null
    private var overlayStatusText: TextView? = null
    private var overlayPauseButton: TextView? = null

    private var captureWidth = 540
    private var captureHeight = 960
    private var captureDensity = 240

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.d(TAG, "MediaProjection stopped by system")
            stopEverything()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                val nowPaused = !ScreenAgentBus.status.value.isPaused
                ScreenAgentBus.setPaused(nowPaused)
                updateOverlayText(if (nowPaused) "Пауза" else "Смотрю...", nowPaused)
                return START_STICKY
            }
            ACTION_STEP_ONCE -> {
                serviceScope.launch { runSingleCycle(forceExecute = true) }
                return START_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    ScreenAgentBus.setError("Разрешение на захват экрана не получено.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSafe()
                setupMediaProjection(resultCode, resultData)
                showOverlayIfAllowed()
                ScreenAgentBus.updateServiceState(
                    running = true,
                    paused = false,
                    message = "Захват активен — откройте любую игру!"
                )
                startAgentLoop()
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafe() {
        val notification = buildNotification("ИИ следит за экраном...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun setupMediaProjection(resultCode: Int, data: Intent) {
        releaseProjection()
        val projectionManager = getSystemService<MediaProjectionManager>() ?: run {
            ScreenAgentBus.setError("MediaProjectionManager недоступен.")
            stopEverything()
            return
        }

        val dm = resources.displayMetrics
        val rawW = dm.widthPixels.coerceAtLeast(360)
        val rawH = dm.heightPixels.coerceAtLeast(640)
        val scale = (720f / maxOf(rawW, rawH)).coerceAtMost(1f)
        captureWidth = (rawW * scale).toInt().coerceAtLeast(320)
        captureHeight = (rawH * scale).toInt().coerceAtLeast(320)
        captureDensity = dm.densityDpi

        val projection = projectionManager.getMediaProjection(resultCode, data)
        if (projection == null) {
            ScreenAgentBus.setError("Не удалось создать сессию захвата экрана.")
            stopEverything()
            return
        }
        projection.registerCallback(projectionCallback, null)
        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        val vd = projection.createVirtualDisplay(
            "NeuroArcadeCapture",
            captureWidth,
            captureHeight,
            captureDensity,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            null
        )

        mediaProjection = projection
        imageReader = reader
        virtualDisplay = vd
    }

    private fun startAgentLoop() {
        loopJob?.cancel()
        loopJob = serviceScope.launch {
            delay(800L)
            while (isActive) {
                val st = ScreenAgentBus.status.value
                if (st.isPaused) {
                    delay(350L)
                    continue
                }
                val recommendedDelay = runSingleCycle(forceExecute = false)
                val targetDelay = maxOf(ScreenAgentBus.status.value.intervalMs, recommendedDelay)
                delay(targetDelay)
            }
        }
    }

    private suspend fun runSingleCycle(forceExecute: Boolean): Long {
        val status = ScreenAgentBus.status.value
        val frame = withContext(Dispatchers.Default) { acquireLatestBitmap() }
        if (frame == null) {
            ScreenAgentBus.setAnalyzing(false, "Ожидание нового кадра...")
            return 800L
        }

        val thumb = Bitmap.createScaledBitmap(
            frame,
            270,
            (270f * frame.height / frame.width.coerceAtLeast(1)).toInt().coerceAtLeast(180),
            true
        )
        ScreenAgentBus.setPreviewFrame(thumb)
        ScreenAgentBus.setAnalyzing(true, "Нейросеть анализирует экран...")
        updateOverlayText("Думаю...", status.isPaused)

        if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) {
            val app = com.google.firebase.FirebaseApp.initializeApp(this)
            if (app == null) {
                val msg = "В этом APK нет файла Firebase (app/google-services.json). Добавьте его в репозиторий GitHub (или Secret GOOGLE_SERVICES_JSON) и пересоберите APK."
                ScreenAgentBus.setError(msg)
                updateOverlayText("Нет Firebase", true)
                ScreenAgentBus.setPaused(true)
                if (!frame.isRecycled) frame.recycle()
                return 2500L
            }
        }

        return try {
            val decision = agent.analyzeFrame(
                frame = frame,
                userGoalHint = status.userGoalHint,
                recentHistory = recentHistory.toList()
            )
            recentHistory.add("${decision.action.name}(${(decision.x * 100).toInt()}%,${(decision.y * 100).toInt()}%)")
            if (recentHistory.size > 6) recentHistory.removeAt(0)

            var executed = false
            if ((status.autoExecuteGestures || forceExecute) && decision.action.name != "WAIT") {
                val acc = GameAccessibilityService.instance
                if (acc != null) {
                    executed = acc.performDecision(decision)
                } else {
                    ScreenAgentBus.setError("Включите Службу спец. возможностей, чтобы ИИ мог нажимать на экран.")
                }
            }

            ScreenAgentBus.recordDecision(decision, executed, thumb)
            updateOverlayText(
                "${decision.action.label}: ${decision.reasoning.take(36)}",
                ScreenAgentBus.status.value.isPaused
            )
            updateNotification("${decision.detectedGame}: ${decision.action.label}")
            decision.waitMs
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI cycle timed out", e)
            ScreenAgentBus.setError("Тайм-аут ответа нейросети. Повторяю...")
            updateOverlayText("Тайм-аут ИИ", ScreenAgentBus.status.value.isPaused)
            1800L
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI cycle failed", e)
            val rawMsg = e.localizedMessage ?: "Ошибка анализа экрана"
            val msg = if (rawMsg.contains("App Check", ignoreCase = true)) {
                "Ошибка проверки App Check (403). Убедитесь, что устройство подключено к интернету и установлен свежий APK."
            } else {
                rawMsg
            }
            ScreenAgentBus.setError(msg)
            updateOverlayText("Ошибка ИИ", true)
            ScreenAgentBus.setPaused(true)
            2500L
        } finally {
            if (!frame.isRecycled) frame.recycle()
        }
    }

    private fun acquireLatestBitmap(): Bitmap? {
        val reader = imageReader ?: return null
        val image = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            Log.w(TAG, "acquireLatestImage error", e)
            null
        } ?: return null

        return try {
            val plane = image.planes.firstOrNull() ?: return null
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * image.width
            val rawBitmap = Bitmap.createBitmap(
                image.width + rowPadding / pixelStride,
                image.height,
                Bitmap.Config.ARGB_8888
            )
            rawBitmap.copyPixelsFromBuffer(buffer)
            if (rawBitmap.width != image.width || rawBitmap.height != image.height) {
                val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                rawBitmap.recycle()
                cropped
            } else {
                rawBitmap
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed converting Image to Bitmap", e)
            null
        } finally {
            image.close()
        }
    }

    private fun showOverlayIfAllowed() {
        if (overlayView != null || !Settings.canDrawOverlays(this)) return
        val wm = getSystemService<WindowManager>() ?: return

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 48
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(24, 14, 18, 14)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 48f
                setColor(Color.parseColor("#E6101624"))
                setStroke(2, Color.parseColor("#00E5FF"))
            }
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(16, 16).apply { rightMargin = 14 }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#00E676"))
            }
        }

        val statusLabel = TextView(this).apply {
            text = "ИИ активен"
            setTextColor(Color.parseColor("#F1F5FB"))
            textSize = 12f
            maxWidth = 340
            isSingleLine = true
            setPadding(0, 0, 16, 0)
        }

        val pauseBtn = TextView(this).apply {
            text = "⏸"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 15f
            setPadding(16, 6, 16, 6)
            setOnClickListener {
                val nowPaused = !ScreenAgentBus.status.value.isPaused
                ScreenAgentBus.setPaused(nowPaused)
                updateOverlayText(if (nowPaused) "Пауза" else "Смотрю...", nowPaused)
            }
        }

        val stopBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#FF3D71"))
            textSize = 15f
            setPadding(16, 6, 12, 6)
            setOnClickListener { stopEverything() }
        }

        container.addView(dot)
        container.addView(statusLabel)
        container.addView(pauseBtn)
        container.addView(stopBtn)

        // Allow dragging the floating pill anywhere
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - touchX).toInt()
                    params.y = initialY + (event.rawY - touchY).toInt()
                    try {
                        wm.updateViewLayout(container, params)
                    } catch (_: Exception) {
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(container, params)
            overlayView = container
            overlayStatusText = statusLabel
            overlayPauseButton = pauseBtn
        } catch (e: Exception) {
            Log.e(TAG, "Unable to attach overlay HUD", e)
        }
    }

    private fun updateOverlayText(text: String, paused: Boolean) {
        overlayStatusText?.post {
            overlayStatusText?.text = text
            overlayPauseButton?.text = if (paused) "▶" else "⏸"
        }
    }

    private fun removeOverlay() {
        val view = overlayView ?: return
        val wm = getSystemService<WindowManager>()
        try {
            wm?.removeView(view)
        } catch (_: Exception) {
        }
        overlayView = null
        overlayStatusText = null
        overlayPauseButton = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService<NotificationManager>() ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.capture_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(content: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            createStopIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.capture_notif_title))
            .setContentText(content)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.capture_notif_stop), stopIntent)
            .build()
    }

    private fun updateNotification(content: String) {
        val nm = getSystemService<NotificationManager>() ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(content))
    }

    private fun releaseProjection() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null
        try {
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null
        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null
    }

    private fun stopEverything() {
        loopJob?.cancel()
        loopJob = null
        removeOverlay()
        releaseProjection()
        ScreenAgentBus.updateServiceState(
            running = false,
            paused = false,
            message = "Захват остановлен"
        )
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopEverything()
        serviceScope.cancel()
        super.onDestroy()
    }
}
