package com.example.ui.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.games.Game2048UiState
import com.example.games.GridDir
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.Tile1024
import com.example.ui.theme.Tile128
import com.example.ui.theme.Tile16
import com.example.ui.theme.Tile2
import com.example.ui.theme.Tile2048
import com.example.ui.theme.Tile256
import com.example.ui.theme.Tile32
import com.example.ui.theme.Tile4
import com.example.ui.theme.Tile512
import com.example.ui.theme.Tile64
import com.example.ui.theme.Tile8
import com.example.ui.theme.TileEmpty
import com.example.ui.theme.TileSuper
import kotlin.math.abs

@Composable
fun Board2048(
    state: Game2048UiState,
    showThoughts: Boolean,
    onSwipeDir: (GridDir) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val boardShape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(boardShape)
                .background(ObsidianSurface)
                .border(1.dp, ObsidianBorder, boardShape)
                .padding(10.dp)
                .pointerInput(Unit) {
                    var totalX = 0f
                    var totalY = 0f
                    detectDragGestures(
                        onDragStart = {
                            totalX = 0f
                            totalY = 0f
                        },
                        onDrag = { _, d ->
                            totalX += d.x
                            totalY += d.y
                        },
                        onDragEnd = {
                            if (abs(totalX) > 28f || abs(totalY) > 28f) {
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
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (r in 0 until 4) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (c in 0 until 4) {
                            val value = state.board.getOrElse(r * 4 + c) { 0 }
                            TileCell(value = value, modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    }
                }
            }
        }

        // Real-time Expectimax directional evaluation bars
        if (showThoughts && state.dirScores.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianSurfaceHigh)
                    .border(1.dp, ObsidianBorder.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf(
                    GridDir.UP to "↑",
                    GridDir.LEFT to "←",
                    GridDir.DOWN to "↓",
                    GridDir.RIGHT to "→"
                ).forEach { (dir, arrow) ->
                    val score = state.dirScores[dir] ?: 0f
                    val isChosen = state.lastDir == dir
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = arrow,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isChosen) NeonEmerald else TextMuted
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(ObsidianBg)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = score.coerceIn(0.05f, 1f))
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (isChosen) NeonEmerald else CyberCyan.copy(alpha = 0.5f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TileCell(value: Int, modifier: Modifier = Modifier) {
    val targetBg = when (value) {
        0 -> TileEmpty
        2 -> Tile2
        4 -> Tile4
        8 -> Tile8
        16 -> Tile16
        32 -> Tile32
        64 -> Tile64
        128 -> Tile128
        256 -> Tile256
        512 -> Tile512
        1024 -> Tile1024
        2048 -> Tile2048
        else -> TileSuper
    }
    val bg by animateColorAsState(targetBg, animationSpec = tween(120), label = "tileBg")
    val textColor = when {
        value >= 2048 -> ObsidianBg
        value == 0 -> Color.Transparent
        else -> TextPrimary
    }
    val fontSize = when {
        value >= 1024 -> 18.sp
        value >= 128 -> 22.sp
        else -> 26.sp
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (value > 0) {
            Text(
                text = value.toString(),
                fontFamily = JetBrainsMonoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                color = textColor
            )
        }
    }
}
