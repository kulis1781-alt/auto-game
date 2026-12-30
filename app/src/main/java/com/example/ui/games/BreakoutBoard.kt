package com.example.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.games.BreakoutUiState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SolarAmber

@Composable
fun BreakoutBoard(
    state: BreakoutUiState,
    showThoughts: Boolean,
    onManualMove: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val rowPalette = listOf(PlasmaMagenta, SolarAmber, NeonEmerald, CyberCyan, ElectricViolet)
    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.95f)
            .clip(shape)
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, shape)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    onManualMove((pos.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onManualMove((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            drawRect(color = ObsidianBg)

            // Draw bricks
            state.bricks.forEach { b ->
                if (!b.alive) return@forEach
                val col = rowPalette[b.colorIndex % rowPalette.size]
                drawRoundRect(
                    color = col,
                    topLeft = Offset(b.x * w, b.y * h),
                    size = Size(b.w * w, b.h * h),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    topLeft = Offset(b.x * w + 2f, b.y * h + 2f),
                    size = Size((b.w * w - 4f).coerceAtLeast(1f), (b.h * h * 0.35f).coerceAtLeast(1f)),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // Predicted bounce trajectory laser
            if (showThoughts && state.predictedPath.size >= 2) {
                val path = Path().apply {
                    moveTo(state.predictedPath.first().x * w, state.predictedPath.first().y * h)
                    state.predictedPath.drop(1).forEach { pt ->
                        lineTo(pt.x * w, pt.y * h)
                    }
                }
                drawPath(
                    path = path,
                    color = CyberCyan.copy(alpha = 0.55f),
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                    )
                )
                // Crosshair target on paddle rail
                val tx = state.targetPaddleX * w
                val py = (state.paddleY - 0.015f) * h
                drawCircle(
                    color = NeonEmerald.copy(alpha = 0.35f),
                    radius = 12.dp.toPx(),
                    center = Offset(tx, py)
                )
                drawCircle(
                    color = NeonEmerald,
                    radius = 4.dp.toPx(),
                    center = Offset(tx, py)
                )
            }

            // Paddle
            val pw = state.paddleWidth * w
            val ph = 0.028f * h
            val px = state.paddleX * w - pw / 2f
            val py = (state.paddleY - 0.015f) * h
            drawRoundRect(
                color = CyberCyan.copy(alpha = 0.25f),
                topLeft = Offset(px - 4f, py - 4f),
                size = Size(pw + 8f, ph + 8f),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            drawRoundRect(
                color = CyberCyan,
                topLeft = Offset(px, py),
                size = Size(pw, ph),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
            )

            // Ball with glow
            val br = state.ballRadius * minOf(w, h)
            val bc = Offset(state.ballX * w, state.ballY * h)
            drawCircle(color = SolarAmber.copy(alpha = 0.32f), radius = br * 1.9f, center = bc)
            drawCircle(color = Color.White, radius = br, center = bc)
        }
    }
}
