package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AiBrain
import com.example.data.model.GameType
import com.example.data.model.SpeedPreset
import com.example.games.BreakoutUiState
import com.example.games.Game2048UiState
import com.example.games.GridDir
import com.example.games.GridPoint
import com.example.games.MazeUiState
import com.example.games.MinesweeperUiState
import com.example.games.SnakeUiState
import com.example.ui.ArenaControlsState
import com.example.ui.GameBestStats
import com.example.ui.games.Board2048
import com.example.ui.games.BreakoutBoard
import com.example.ui.games.MazeBoard
import com.example.ui.games.MinesweeperBoard
import com.example.ui.games.SnakeBoard
import com.example.ui.theme.CyberCyan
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

@Composable
fun GameArenaScreen(
    game: GameType,
    controls: ArenaControlsState,
    bestStats: GameBestStats?,
    snakeState: SnakeUiState,
    mazeState: MazeUiState,
    game2048State: Game2048UiState,
    minesweeperState: MinesweeperUiState,
    breakoutState: BreakoutUiState,
    onBack: () -> Unit,
    onToggleRunning: () -> Unit,
    onStepOnce: () -> Unit,
    onReset: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onToggleThoughts: () -> Unit,
    onSelectBrain: (AiBrain) -> Unit,
    onSelectSpeed: (SpeedPreset) -> Unit,
    onManualDir: (GridDir) -> Unit,
    onManualPaddle: (Float) -> Unit,
    onToggleMazeWall: (GridPoint) -> Unit,
    onToggleMazeLoops: () -> Unit,
    onMinesweeperTap: (Int, Int, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val scoreValue = when (game) {
        GameType.SNAKE -> "${snakeState.score}"
        GameType.MAZE -> if (mazeState.path.isNotEmpty()) "${mazeState.path.size}" else "${mazeState.exploredCount}"
        GameType.GAME_2048 -> "${game2048State.score}"
        GameType.MINESWEEPER -> "${minesweeperState.progressPct}%"
        GameType.BREAKOUT -> "${breakoutState.score}/${breakoutState.totalBricks}"
    }
    val scoreLabel = when (game) {
        GameType.SNAKE -> "Счёт"
        GameType.MAZE -> if (mazeState.path.isNotEmpty()) "Путь" else "Клеток"
        GameType.GAME_2048 -> "Счёт"
        GameType.MINESWEEPER -> "Открыто"
        GameType.BREAKOUT -> "Блоки"
    }
    val stepsValue = when (game) {
        GameType.SNAKE -> snakeState.steps
        GameType.MAZE -> mazeState.exploredCount
        GameType.GAME_2048 -> game2048State.steps
        GameType.MINESWEEPER -> minesweeperState.steps
        GameType.BREAKOUT -> breakoutState.steps
    }
    val thoughtText = when (game) {
        GameType.SNAKE -> snakeState.aiThought
        GameType.MAZE -> mazeState.aiThought
        GameType.GAME_2048 -> game2048State.aiThought
        GameType.MINESWEEPER -> minesweeperState.aiThought
        GameType.BREAKOUT -> breakoutState.aiThought
    }
    val statusState: Pair<String, Color> = when (game) {
        GameType.SNAKE -> when {
            snakeState.isWon -> "Победа!" to NeonEmerald
            snakeState.isGameOver -> "Тупик" to PlasmaMagenta
            !controls.autoPlay -> "Игрок" to SolarAmber
            else -> "ИИ онлайн" to game.accent
        }
        GameType.MAZE -> when {
            mazeState.isWon -> "Пройден!" to NeonEmerald
            mazeState.isNoPath -> "Заблокирован" to PlasmaMagenta
            else -> "Поиск..." to game.accent
        }
        GameType.GAME_2048 -> when {
            game2048State.isWon -> "2048!" to SolarAmber
            game2048State.isGameOver -> "Финал" to PlasmaMagenta
            !controls.autoPlay -> "Игрок" to SolarAmber
            else -> "ИИ онлайн" to game.accent
        }
        GameType.MINESWEEPER -> when {
            minesweeperState.isWon -> "Победа!" to NeonEmerald
            minesweeperState.isGameOver -> "Мина" to PlasmaMagenta
            !controls.autoPlay -> "Игрок" to SolarAmber
            else -> "Анализ" to game.accent
        }
        GameType.BREAKOUT -> when {
            breakoutState.isWon -> "Победа!" to NeonEmerald
            breakoutState.isGameOver -> "Промах" to PlasmaMagenta
            !controls.autoPlay -> "Игрок" to SolarAmber
            else -> "Автопилот" to game.accent
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("arena_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                    tint = TextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusState.first,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusState.second
                )
            }
            IconButton(
                onClick = onToggleThoughts,
                modifier = Modifier.testTag("arena_thoughts_toggle")
            ) {
                Icon(
                    imageVector = if (controls.showThoughts) Icons.Filled.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = stringResource(R.string.action_thoughts),
                    tint = if (controls.showThoughts) CyberCyan else TextMuted
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact HUD telemetry strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HudMetricCard(label = scoreLabel, value = scoreValue, accent = game.accent, modifier = Modifier.weight(1f))
                HudMetricCard(
                    label = if (game == GameType.MAZE) "Проверено" else "Шаги",
                    value = "$stepsValue",
                    accent = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                HudMetricCard(
                    label = if (game == GameType.MINESWEEPER) "Флаги" else "Рекорд",
                    value = if (game == GameType.MINESWEEPER) {
                        "${minesweeperState.flagsCount}/${minesweeperState.totalMines}"
                    } else {
                        "${bestStats?.bestScore ?: 0}"
                    },
                    accent = SolarAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live Game Board
            when (game) {
                GameType.SNAKE -> SnakeBoard(
                    state = snakeState,
                    showThoughts = controls.showThoughts,
                    onSwipeDir = onManualDir
                )
                GameType.MAZE -> MazeBoard(
                    state = mazeState,
                    showThoughts = controls.showThoughts,
                    onToggleWall = onToggleMazeWall
                )
                GameType.GAME_2048 -> Board2048(
                    state = game2048State,
                    showThoughts = controls.showThoughts,
                    onSwipeDir = onManualDir
                )
                GameType.MINESWEEPER -> MinesweeperBoard(
                    state = minesweeperState,
                    showThoughts = controls.showThoughts,
                    onCellTap = onMinesweeperTap
                )
                GameType.BREAKOUT -> BreakoutBoard(
                    state = breakoutState,
                    showThoughts = controls.showThoughts,
                    onManualMove = onManualPaddle
                )
            }

            // Live AI thought ticker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ObsidianSurface)
                    .border(1.dp, ObsidianBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Psychology,
                    contentDescription = null,
                    tint = game.accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = thoughtText,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Brain / Algorithm selector chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_brain),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    game.defaultBrains.forEach { brain ->
                        val selected = controls.selectedBrain == brain
                        SelectorPill(
                            text = brain.label,
                            selected = selected,
                            accent = game.accent,
                            onClick = { onSelectBrain(brain) },
                            tag = "brain_${brain.id}"
                        )
                    }
                    if (game == GameType.MAZE) {
                        SelectorPill(
                            text = if (mazeState.openLoops) "С петлями" else "Классика",
                            selected = mazeState.openLoops,
                            accent = SolarAmber,
                            onClick = onToggleMazeLoops,
                            tag = "maze_loops_toggle"
                        )
                    }
                }
            }

            // Speed selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_speed),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SpeedPreset.entries.forEach { preset ->
                        val selected = controls.speed == preset
                        SelectorPill(
                            text = preset.label,
                            selected = selected,
                            accent = CyberCyan,
                            onClick = { onSelectSpeed(preset) },
                            tag = "speed_${preset.name}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Optional Manual D-Pad when user takes over Snake or 2048
            AnimatedVisibility(visible = !controls.autoPlay && (game == GameType.SNAKE || game == GameType.GAME_2048)) {
                ManualDPad(onDir = onManualDir)
            }

            Spacer(modifier = Modifier.height(6.dp))
        }

        // Bottom control dock
        Surface(
            color = ObsidianSurface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .border(1.dp, ObsidianBorder.copy(alpha = 0.7f), RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Auto AI vs Manual toggle
                Button(
                    onClick = onToggleAutoPlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (controls.autoPlay) NeonEmerald.copy(alpha = 0.18f) else SolarAmber.copy(alpha = 0.18f),
                        contentColor = if (controls.autoPlay) NeonEmerald else SolarAmber
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("arena_mode_toggle")
                ) {
                    Icon(
                        imageVector = if (controls.autoPlay) Icons.Filled.SmartToy else Icons.Filled.SportsEsports,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (controls.autoPlay) stringResource(R.string.action_auto) else stringResource(R.string.action_manual),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                // Playback controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onReset,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = ObsidianSurfaceHighest,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("arena_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.action_reset)
                        )
                    }

                    Button(
                        onClick = onToggleRunning,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = game.accent,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                        modifier = Modifier.testTag("arena_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (controls.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (controls.isRunning) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    FilledTonalIconButton(
                        onClick = onStepOnce,
                        enabled = game != GameType.BREAKOUT,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = ObsidianSurfaceHighest,
                            contentColor = TextPrimary
                        ),
                        modifier = Modifier.testTag("arena_step_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = stringResource(R.string.action_step)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HudMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianSurface)
            .border(1.dp, ObsidianBorder.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun SelectorPill(
    text: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.18f) else ObsidianSurfaceHigh)
            .border(
                width = 1.dp,
                color = if (selected) accent else ObsidianBorder,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun ManualDPad(onDir: (GridDir) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FilledTonalIconButton(
            onClick = { onDir(GridDir.UP) },
            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ObsidianSurfaceHighest)
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Вверх", tint = TextPrimary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            FilledTonalIconButton(
                onClick = { onDir(GridDir.LEFT) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ObsidianSurfaceHighest)
            ) {
                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Влево", tint = TextPrimary)
            }
            FilledTonalIconButton(
                onClick = { onDir(GridDir.DOWN) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ObsidianSurfaceHighest)
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Вниз", tint = TextPrimary)
            }
            FilledTonalIconButton(
                onClick = { onDir(GridDir.RIGHT) },
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = ObsidianSurfaceHighest)
            ) {
                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Вправо", tint = TextPrimary)
            }
        }
    }
}
