package com.example.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.games.GridDir
import com.example.games.SnakeUiState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.PlasmaMagenta
import kotlin.math.abs

@Composable
fun SnakeBoard(
    state: SnakeUiState,
    showThoughts: Boolean,
    onSwipeDir: (GridDir) -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, shape)
            .pointerInput(Unit) {
                var totalX = 0f
                var totalY = 0f
                detectDragGestures(
                    onDragStart = {
                        totalX = 0f
                        totalY = 0f
                    },
                    onDrag = { _, dragAmount ->
                        totalX += dragAmount.x
                        totalY += dragAmount.y
                    },
                    onDragEnd = {
                        if (abs(totalX) > 24f || abs(totalY) > 24f) {
                            if (abs(totalX) > abs(totalY)) {
                                onSwipeDir(if (totalX > 0) GridDir.RIGHT else GridDir.LEFT)
                            } else {
                                onSwipeDir(if (totalY > 0) GridDir.DOWN else GridDir.UP)
                            }
                        }
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / state.width
            val cellH = size.height / state.height
            val gridLineColor = ObsidianBorder.copy(alpha = 0.25f)

            // Background cells grid
            drawRect(color = ObsidianBg.copy(alpha = 0.65f))
            for (i in 1 until state.width) {
                drawLine(gridLineColor, Offset(i * cellW, 0f), Offset(i * cellW, size.height), strokeWidth = 1f)
            }
            for (j in 1 until state.height) {
                drawLine(gridLineColor, Offset(0f, j * cellH), Offset(size.width, j * cellH), strokeWidth = 1f)
            }

            // AI planned path visualization
            if (showThoughts && state.plannedPath.isNotEmpty() && state.body.isNotEmpty()) {
                val head = state.body.first()
                val path = Path().apply {
                    moveTo((head.x + 0.5f) * cellW, (head.y + 0.5f) * cellH)
                    state.plannedPath.forEach { pt ->
                        lineTo((pt.x + 0.5f) * cellW, (pt.y + 0.5f) * cellH)
                    }
                }
                drawPath(
                    path = path,
                    color = CyberCyan.copy(alpha = 0.55f),
                    style = Stroke(
                        width = cellW * 0.16f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(cellW * 0.35f, cellW * 0.25f), 0f)
                    )
                )
                state.plannedPath.forEachIndexed { idx, pt ->
                    val alpha = (0.32f - idx * 0.015f).coerceAtLeast(0.08f)
                    drawCircle(
                        color = CyberCyan.copy(alpha = alpha),
                        radius = cellW * 0.16f,
                        center = Offset((pt.x + 0.5f) * cellW, (pt.y + 0.5f) * cellH)
                    )
                }
            }

            // Food glowing target
            val fx = (state.food.x + 0.5f) * cellW
            val fy = (state.food.y + 0.5f) * cellH
            drawCircle(
                color = PlasmaMagenta.copy(alpha = 0.24f),
                radius = cellW * 0.55f,
                center = Offset(fx, fy)
            )
            drawCircle(
                color = PlasmaMagenta,
                radius = cellW * 0.34f,
                center = Offset(fx, fy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.7f),
                radius = cellW * 0.1f,
                center = Offset(fx - cellW * 0.1f, fy - cellH * 0.1f)
            )

            // Snake body
            val total = state.body.size.coerceAtLeast(1)
            for (idx in state.body.indices.reversed()) {
                val pt = state.body[idx]
                val t = idx.toFloat() / total
                val pad = cellW * (if (idx == 0) 0.06f else 0.11f)
                val segColor = if (idx == 0) {
                    CyberCyan
                } else {
                    NeonEmerald.copy(alpha = (1f - t * 0.55f).coerceAtLeast(0.4f))
                }
                drawRoundRect(
                    color = segColor,
                    topLeft = Offset(pt.x * cellW + pad, pt.y * cellH + pad),
                    size = Size(cellW - pad * 2f, cellH - pad * 2f),
                    cornerRadius = CornerRadius(cellW * 0.28f, cellW * 0.28f)
                )
            }

            // Eyes on snake head
            state.body.firstOrNull()?.let { head ->
                val cx = (head.x + 0.5f) * cellW
                val cy = (head.y + 0.5f) * cellH
                val offset = cellW * 0.18f
                val eye1: Offset
                val eye2: Offset
                when (state.direction) {
                    GridDir.RIGHT -> {
                        eye1 = Offset(cx + offset, cy - offset)
                        eye2 = Offset(cx + offset, cy + offset)
                    }
                    GridDir.LEFT -> {
                        eye1 = Offset(cx - offset, cy - offset)
                        eye2 = Offset(cx - offset, cy + offset)
                    }
                    GridDir.UP -> {
                        eye1 = Offset(cx - offset, cy - offset)
                        eye2 = Offset(cx + offset, cy - offset)
                    }
                    GridDir.DOWN -> {
                        eye1 = Offset(cx - offset, cy + offset)
                        eye2 = Offset(cx + offset, cy + offset)
                    }
                }
                drawCircle(ObsidianBg, radius = cellW * 0.09f, center = eye1)
                drawCircle(ObsidianBg, radius = cellW * 0.09f, center = eye2)
            }
        }
    }
}
