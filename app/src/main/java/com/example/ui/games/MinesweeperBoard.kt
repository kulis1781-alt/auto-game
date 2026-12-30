package com.example.ui.games

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.games.GridPoint
import com.example.games.MinesweeperUiState
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SolarAmber

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MinesweeperBoard(
    state: MinesweeperUiState,
    showThoughts: Boolean,
    onCellTap: (x: Int, y: Int, isLongPress: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val n = state.size
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder, shape)
            .padding(8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (y in 0 until n) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    for (x in 0 until n) {
                        val cell = state.cells.getOrNull(y * n + x) ?: continue
                        val pt = GridPoint(x, y)
                        val isFocus = showThoughts && state.focusCell == pt
                        val isSafeHint = showThoughts && pt in state.deducedSafe && !cell.isRevealed
                        val isMineHint = showThoughts && pt in state.deducedMines && !cell.isRevealed

                        val bg = when {
                            cell.isRevealed && cell.isMine -> PlasmaMagenta.copy(alpha = 0.85f)
                            cell.isRevealed -> ObsidianBg
                            else -> ObsidianSurfaceHighest
                        }
                        val borderColor = when {
                            isFocus -> SolarAmber
                            isSafeHint -> NeonEmerald
                            isMineHint -> PlasmaMagenta
                            else -> Color.Transparent
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(6.dp))
                                .background(bg)
                                .border(if (borderColor != Color.Transparent) 1.5.dp else 0.dp, borderColor, RoundedCornerShape(6.dp))
                                .combinedClickable(
                                    onClick = { onCellTap(x, y, false) },
                                    onLongClick = { onCellTap(x, y, true) }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                cell.isRevealed && cell.isMine -> {
                                    Icon(
                                        imageVector = Icons.Filled.LocalFireDepartment,
                                        contentDescription = "Мина",
                                        tint = ObsidianBg,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                cell.isRevealed && cell.adjacentMines > 0 -> {
                                    Text(
                                        text = cell.adjacentMines.toString(),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = mineNumberColor(cell.adjacentMines)
                                    )
                                }
                                !cell.isRevealed && cell.isFlagged -> {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = "Флаг",
                                        tint = PlasmaMagenta,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun mineNumberColor(n: Int): Color = when (n) {
    1 -> CyberCyan
    2 -> NeonEmerald
    3 -> SolarAmber
    4 -> ElectricViolet
    else -> PlasmaMagenta
}
