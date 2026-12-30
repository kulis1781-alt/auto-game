package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ScreenActionType
import com.example.ai.ScreenGameAgent
import com.example.ai.ScreenGameDecision
import com.example.screenai.GameAccessibilityService
import com.example.screenai.ScreenActionLogItem
import com.example.screenai.ScreenAgentBus
import com.example.screenai.ScreenAgentService
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberCyanDim
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

@Composable
fun ScreenPilotScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val status by ScreenAgentBus.status.collectAsStateWithLifecycle()
    val singleShotAgent = remember { ScreenGameAgent() }

    var hasNotifPerm by remember {
        mutableStateOf(checkNotificationPermission(context))
    }

    // Refresh permission statuses whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        ScreenAgentBus.refreshPermissions(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ScreenAgentBus.refreshPermissions(context)
                hasNotifPerm = checkNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val startIntent = ScreenAgentService.createStartIntent(context, result.resultCode, data)
            ContextCompat.startForegroundService(context, startIntent)
        } else {
            ScreenAgentBus.setError("Захват экрана отменён пользователем.")
        }
    }

    fun launchCapture() {
        val mpm = context.getSystemService<MediaProjectionManager>()
        if (mpm == null) {
            ScreenAgentBus.setError("Устройство не поддерживает захват экрана MediaProjection.")
            return
        }
        ScreenAgentBus.setError(null)
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun runSingleScreenshotTest() {
        val acc = GameAccessibilityService.instance
        if (acc == null) {
            ScreenAgentBus.setError("Сначала включите Службу спец. возможностей в настройках.")
            return
        }
        if (com.google.firebase.FirebaseApp.getApps(context).isEmpty() &&
            com.google.firebase.FirebaseApp.initializeApp(context) == null
        ) {
            ScreenAgentBus.setError("В этом APK отсутствует app/google-services.json. Добавьте его в GitHub и пересоберите APK.")
            return
        }
        scope.launch {
            ScreenAgentBus.setError(null)
            ScreenAgentBus.setAnalyzing(true, "Делаю снимок экрана...")
            try {
                val shot = acc.captureScreenshotApi30()
                if (shot == null) {
                    ScreenAgentBus.setError("Не удалось сделать снимок (нужен Android 11+ и активная служба).")
                    return@launch
                }
                val thumb = Bitmap.createScaledBitmap(
                    shot,
                    270,
                    (270f * shot.height / shot.width.coerceAtLeast(1)).toInt().coerceAtLeast(180),
                    true
                )
                ScreenAgentBus.setPreviewFrame(thumb)
                ScreenAgentBus.setAnalyzing(true, "Нейросеть ищет лучший ход...")
                val decision = singleShotAgent.analyzeFrame(
                    frame = shot,
                    userGoalHint = status.userGoalHint,
                    recentHistory = status.actionLog.take(4).map { "${it.actionLabel} ${it.coordsText}" }
                )
                shot.recycle()
                val executed = if (status.autoExecuteGestures && decision.action != ScreenActionType.WAIT) {
                    acc.performDecision(decision)
                } else false
                ScreenAgentBus.recordDecision(decision, executed, thumb)
            } catch (e: TimeoutCancellationException) {
                ScreenAgentBus.setError("Тайм-аут ответа нейросети. Попробуйте снова.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val raw = e.localizedMessage ?: "Ошибка анализа кадра"
                val msg = if (raw.contains("App Check", ignoreCase = true)) {
                    "Ошибка проверки App Check (403). Проверьте интернет и переустановите свежий APK."
                } else raw
                ScreenAgentBus.setError(msg)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Primary Capture Card
        item {
            CaptureHeroCard(
                isRunning = status.isServiceRunning,
                isPaused = status.isPaused,
                isAnalyzing = status.isAnalyzing,
                actionsCount = status.actionsCount,
                lastStatus = status.lastStatus,
                onStart = { launchCapture() },
                onStop = { context.startService(ScreenAgentService.createStopIntent(context)) },
                onTogglePause = { context.startService(ScreenAgentService.createPauseIntent(context)) },
                onSingleTest = { runSingleScreenshotTest() }
            )
        }

        // Error Banner (transparent real error surfacing)
        if (!status.lastError.isNullOrBlank()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PlasmaMagenta.copy(alpha = 0.14f))
                        .border(1.dp, PlasmaMagenta.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = PlasmaMagenta,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = status.lastError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Permissions Checklist
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Доступы для автопрохождения",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    PermissionRow(
                        icon = Icons.Filled.AccessibilityNew,
                        title = "Авто-жесты (Accessibility)",
                        subtitle = "Чтобы ИИ сам нажимал и свайпал",
                        granted = status.isAccessibilityEnabled,
                        buttonLabel = "Включить",
                        tag = "perm_accessibility_button",
                        onClick = {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    PermissionRow(
                        icon = Icons.Filled.Layers,
                        title = "Поверх других окон",
                        subtitle = "Плавающая кнопка паузы поверх игры",
                        granted = status.isOverlayEnabled,
                        buttonLabel = "Разрешить",
                        tag = "perm_overlay_button",
                        onClick = {
                            val uri = Uri.parse("package:${context.packageName}")
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, uri)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionRow(
                            icon = Icons.Filled.Notifications,
                            title = "Уведомления",
                            subtitle = "Кнопка «Стоп» в шторке Android",
                            granted = hasNotifPerm,
                            buttonLabel = "Разрешить",
                            tag = "perm_notif_button",
                            onClick = {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        )
                    }
                }
            }
        }

        // Settings & Goal Hint
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = ObsidianSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Выполнять нажатия автоматически",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (status.autoExecuteGestures) {
                                    "Нейросеть сама кликает и свайпает"
                                } else {
                                    "Режим советника — только показывает точку"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = status.autoExecuteGestures,
                            onCheckedChange = { ScreenAgentBus.setAutoExecute(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ObsidianBg,
                                checkedTrackColor = NeonEmerald
                            ),
                            modifier = Modifier.testTag("auto_tap_switch")
                        )
                    }

                    // Interval selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Частота захвата экрана",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1000L to "1.0 с", 1500L to "1.5 с", 2500L to "2.5 с", 4000L to "4.0 с").forEach { (ms, label) ->
                                val selected = status.intervalMs == ms
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) CyberCyanDim else ObsidianSurfaceHigh)
                                        .border(
                                            1.dp,
                                            if (selected) CyberCyan else ObsidianBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { ScreenAgentBus.setIntervalMs(ms) }
                                        .padding(vertical = 10.dp)
                                        .testTag("interval_$ms"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CyberCyan else TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Goal Hint
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = status.userGoalHint,
                            onValueChange = { ScreenAgentBus.setUserGoalHint(it) },
                            label = { Text("Подсказка нейросети (необязательно)") },
                            placeholder = { Text("Напр.: собирай монеты, нажимай Далее") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = ObsidianBorder,
                                focusedLabelColor = CyberCyan,
                                unfocusedLabelColor = TextMuted,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("goal_hint_input")
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Проходи 2048", "Три в ряд", "Сапёр", "Кликер").forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianSurfaceHigh)
                                        .border(1.dp, ObsidianBorder, RoundedCornerShape(8.dp))
                                        .clickable { ScreenAgentBus.setUserGoalHint(preset) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(preset, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Last Captured Screen Preview with AI Target Crosshair / Swipe Vector
        if (status.lastFramePreview != null) {
            item {
                ScreenPreviewWithTargetCard(
                    bitmap = status.lastFramePreview!!,
                    decision = status.lastDecision
                )
            }
        }

        // Action Log Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Журнал ходов нейросети",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                if (status.actionLog.isNotEmpty()) {
                    TextButton(
                        onClick = { ScreenAgentBus.clearLog() },
                        modifier = Modifier.testTag("clear_screen_log_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Очистить", style = MaterialTheme.typography.labelMedium, color = TextMuted)
                    }
                }
            }
        }

        if (status.actionLog.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ObsidianSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ObsidianBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CenterFocusStrong,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Здесь появятся решения нейросети",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Нажмите «Запустить захват», сверните приложение и откройте любую игру.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(status.actionLog, key = { it.id }) { item ->
                ActionLogCard(item)
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun CaptureHeroCard(
    isRunning: Boolean,
    isPaused: Boolean,
    isAnalyzing: Boolean,
    actionsCount: Int,
    lastStatus: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onTogglePause: () -> Unit,
    onSingleTest: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val badgeColor = when {
        isRunning && !isPaused -> NeonEmerald
        isRunning && isPaused -> SolarAmber
        else -> CyberCyan
    }
    val badgeText = when {
        isRunning && isPaused -> "НА ПАУЗЕ"
        isRunning && isAnalyzing -> "АНАЛИЗ КАДРА..."
        isRunning -> "ЗАХВАТ АКТИВЕН"
        else -> "НЕЙРОСЕТЬ НА ЭКРАНЕ"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF0D2234),
                        ObsidianSurface,
                        Color(0xFF15192B)
                    )
                )
            )
            .border(1.dp, if (isRunning) badgeColor.copy(alpha = 0.65f) else ObsidianBorder, shape)
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeColor
                    )
                }
                if (isAnalyzing) {
                    CircularProgressIndicator(
                        color = CyberCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "Ходов: $actionsCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "ИИ-автопилот экрана",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = lastStatus,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isRunning) {
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("start_capture_button")
                    ) {
                        Icon(Icons.Filled.ScreenshotMonitor, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Запустить захват", style = MaterialTheme.typography.titleSmall)
                    }
                    OutlinedButton(
                        onClick = onSingleTest,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("single_shot_button")
                    ) {
                        Icon(
                            Icons.Filled.Psychology,
                            contentDescription = "Один кадр",
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = onTogglePause,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isPaused) NeonEmerald else SolarAmber,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pause_capture_button")
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPaused) "Продолжить" else "Пауза", style = MaterialTheme.typography.titleSmall)
                    }
                    Button(
                        onClick = onStop,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PlasmaMagenta,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("stop_capture_button")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Стоп", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    buttonLabel: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurfaceHigh)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (granted) NeonEmerald else SolarAmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        if (granted) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = "Включено",
                tint = NeonEmerald,
                modifier = Modifier.size(24.dp)
            )
        } else {
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = SolarAmber.copy(alpha = 0.2f),
                    contentColor = SolarAmber
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(tag)
            ) {
                Text(buttonLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ScreenPreviewWithTargetCard(
    bitmap: Bitmap,
    decision: ScreenGameDecision?
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val aspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.45f, 1.8f)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Последний захваченный кадр", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                if (decision != null) {
                    Text(
                        text = "${decision.action.label} • ${(decision.confidence * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .aspectRatio(aspect)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Превью захваченного экрана",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                if (decision != null && decision.action != ScreenActionType.WAIT) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sx = decision.x * size.width
                        val sy = decision.y * size.height
                        if (decision.action == ScreenActionType.SWIPE && decision.endX != null && decision.endY != null) {
                            val ex = decision.endX * size.width
                            val ey = decision.endY * size.height
                            drawLine(
                                color = CyberCyan,
                                start = Offset(sx, sy),
                                end = Offset(ex, ey),
                                strokeWidth = 5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            drawCircle(NeonEmerald, radius = 8.dp.toPx(), center = Offset(ex, ey))
                        }
                        drawCircle(
                            color = PlasmaMagenta.copy(alpha = 0.28f),
                            radius = 18.dp.toPx(),
                            center = Offset(sx, sy)
                        )
                        drawCircle(
                            color = PlasmaMagenta,
                            radius = 12.dp.toPx(),
                            center = Offset(sx, sy),
                            style = Stroke(width = 2.5.dp.toPx())
                        )
                        drawCircle(Color.White, radius = 3.5.dp.toPx(), center = Offset(sx, sy))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionLogCard(item: ScreenActionLogItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (item.executed) NeonEmerald.copy(alpha = 0.16f) else ElectricViolet.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (item.executed) Icons.Filled.TouchApp else Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = if (item.executed) NeonEmerald else ElectricViolet,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${item.game} • ${item.actionLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = item.reasoning,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2
            )
        }
        Text(
            text = item.coordsText,
            style = MaterialTheme.typography.labelSmall,
            color = CyberCyan
        )
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
