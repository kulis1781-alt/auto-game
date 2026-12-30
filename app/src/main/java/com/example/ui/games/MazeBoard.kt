package com.example.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.games.GridPoint
import com.example.games.MazeUiState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SolarAmber

@Composable
fun MazeBoard(
    state: MazeUiState,
    showThoughts: Boolean,
    onToggleWall: (GridPoint) -> Unit,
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
            .pointerInput(state.width, state.height) {
                detectTapGestures { offset ->
                    val gx = ((offset.x / size.width) * state.width).toInt().coerceIn(0, state.width - 1)
                    val gy = ((offset.y / size.height) * state.height).toInt().coerceIn(0, state.height - 1)
                    onToggleWall(GridPoint(gx, gy))
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cw = size.width / state.width
            val ch = size.height / state.height
            drawRect(color = ObsidianBg)

            // Draw visited wave cells
            if (showThoughts) {
                state.visited.forEach { pt ->
                    drawRect(
                        color = ElectricViolet.copy(alpha = 0.28f),
                        topLeft = Offset(pt.x * cw + 1f, pt.y * ch + 1f),
                        size = Size(cw - 2f, ch - 2f)
                    )
                }
                state.frontier.forEach { pt ->
                    drawRect(
                        color = CyberCyan.copy(alpha = 0.45f),
                        topLeft = Offset(pt.x * cw + 2f, pt.y * ch + 2f),
                        size = Size(cw - 4f, ch - 4f)
                    )
                }
            }

            // Draw walls
            state.walls.forEach { pt ->
                drawRoundRect(
                    color = ObsidianSurfaceHighest,
                    topLeft = Offset(pt.x * cw + 1f, pt.y * ch + 1f),
                    size = Size(cw - 2f, ch - 2f),
                    cornerRadius = CornerRadius(cw * 0.16f, cw * 0.16f)
                )
            }

            // Draw shortest/found path
            if (state.path.isNotEmpty()) {
                val path = Path().apply {
                    moveTo((state.start.x + 0.5f) * cw, (state.start.y + 0.5f) * ch)
                    state.path.forEach { pt ->
                        lineTo((pt.x + 0.5f) * cw, (pt.y + 0.5f) * ch)
                    }
                }
                drawPath(
                    path = path,
                    color = NeonEmerald,
                    style = Stroke(
                        width = cw * 0.30f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Start cell
            drawRoundRect(
                color = CyberCyan.copy(alpha = 0.9f),
                topLeft = Offset(state.start.x * cw + cw * 0.16f, state.start.y * ch + ch * 0.16f),
                size = Size(cw * 0.68f, ch * 0.68f),
                cornerRadius = CornerRadius(cw * 0.22f, cw * 0.22f)
            )

            // Goal cell
            drawRoundRect(
                color = PlasmaMagenta,
                topLeft = Offset(state.goal.x * cw + cw * 0.14f, state.goal.y * ch + ch * 0.14f),
                size = Size(cw * 0.72f, ch * 0.72f),
                cornerRadius = CornerRadius(cw * 0.22f, cw * 0.22f)
            )

            // Active AI agent / search head
            drawCircle(
                color = SolarAmber.copy(alpha = 0.32f),
                radius = cw * 0.52f,
                center = Offset((state.agentPos.x + 0.5f) * cw, (state.agentPos.y + 0.5f) * ch)
            )
            drawCircle(
                color = SolarAmber,
                radius = cw * 0.29f,
                center = Offset((state.agentPos.x + 0.5f) * cw, (state.agentPos.y + 0.5f) * ch)
            )
        }
    }
}
