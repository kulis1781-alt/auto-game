package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.AiRunEntity
import com.example.data.model.AiBrain
import com.example.data.model.AppTab
import com.example.data.model.GameType
import com.example.data.model.SpeedPreset
import com.example.data.repository.ArcadeRepository
import com.example.games.BreakoutEngine
import com.example.games.BreakoutUiState
import com.example.games.Game2048Engine
import com.example.games.Game2048UiState
import com.example.games.GridDir
import com.example.games.GridPoint
import com.example.games.MazeSolverRuntime
import com.example.games.MazeUiState
import com.example.games.MinesweeperEngine
import com.example.games.MinesweeperUiState
import com.example.games.SnakeEngine
import com.example.games.SnakeUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ArenaControlsState(
    val activeTab: AppTab = AppTab.SCREEN_AI,
    val activeGame: GameType? = null,
    val selectedBrain: AiBrain = AiBrain.A_STAR_SAFE,
    val speed: SpeedPreset = SpeedPreset.NORMAL,
    val isRunning: Boolean = true,
    val autoPlay: Boolean = true,
    val showThoughts: Boolean = true,
    val autoRestart: Boolean = true,
    val gamesPlayedSession: Int = 0
)

data class GameBestStats(
    val bestScore: Int = 0,
    val runsCount: Int = 0,
    val winsCount: Int = 0
)

class ArcadeViewModel(
    private val repository: ArcadeRepository
) : ViewModel() {

    private val _controls = MutableStateFlow(ArenaControlsState())
    val controls: StateFlow<ArenaControlsState> = _controls.asStateFlow()

    private val _snakeState = MutableStateFlow(SnakeEngine.newGame())
    val snakeState: StateFlow<SnakeUiState> = _snakeState.asStateFlow()

    private val mazeRuntime = MazeSolverRuntime()
    private val _mazeState = MutableStateFlow(
        mazeRuntime.reset(MazeSolverRuntime.generateMaze(openLoops = true), AiBrain.A_STAR)
    )
    val mazeState: StateFlow<MazeUiState> = _mazeState.asStateFlow()

    private val _game2048State = MutableStateFlow(Game2048Engine.newGame())
    val game2048State: StateFlow<Game2048UiState> = _game2048State.asStateFlow()

    private val _minesweeperState = MutableStateFlow(MinesweeperEngine.newGame())
    val minesweeperState: StateFlow<MinesweeperUiState> = _minesweeperState.asStateFlow()

    private val _breakoutState = MutableStateFlow(BreakoutEngine.newGame())
    val breakoutState: StateFlow<BreakoutUiState> = _breakoutState.asStateFlow()

    val runHistory: StateFlow<List<AiRunEntity>> = repository.allRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bestStatsByGame: StateFlow<Map<String, GameBestStats>> = repository.allRuns
        .map { runs ->
            runs.groupBy { it.gameId }.mapValues { (_, list) ->
                GameBestStats(
                    bestScore = list.maxOfOrNull { it.score } ?: 0,
                    runsCount = list.size,
                    winsCount = list.count { it.won }
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    private var loopJob: Job? = null
    private var pendingManualDir: GridDir? = null
    private var manualPaddleX: Float? = null
    private var runRecorded = false

    fun selectTab(tab: AppTab) {
        _controls.value = _controls.value.copy(activeTab = tab)
    }

    fun openGame(game: GameType, brainOverride: AiBrain? = null) {
        val brain = brainOverride?.takeIf { it in game.defaultBrains } ?: game.defaultBrains.first()
        pendingManualDir = null
        manualPaddleX = null
        runRecorded = false
        _controls.value = _controls.value.copy(
            activeGame = game,
            selectedBrain = brain,
            isRunning = true,
            autoPlay = true
        )
        resetActiveGameInternal(game, brain)
        restartLoop()
    }

    fun closeGame() {
        stopLoop()
        _controls.value = _controls.value.copy(activeGame = null)
    }

    fun toggleRunning() {
        val next = !_controls.value.isRunning
        _controls.value = _controls.value.copy(isRunning = next)
        if (next) restartLoop() else stopLoop()
    }

    fun toggleAutoPlay() {
        val nextAuto = !_controls.value.autoPlay
        _controls.value = _controls.value.copy(autoPlay = nextAuto)
        pendingManualDir = null
    }

    fun toggleShowThoughts() {
        _controls.value = _controls.value.copy(showThoughts = !_controls.value.showThoughts)
    }

    fun toggleAutoRestart() {
        _controls.value = _controls.value.copy(autoRestart = !_controls.value.autoRestart)
    }

    fun selectBrain(brain: AiBrain) {
        val game = _controls.value.activeGame ?: return
        _controls.value = _controls.value.copy(selectedBrain = brain)
        if (game == GameType.MAZE) {
            runRecorded = false
            _mazeState.value = mazeRuntime.reset(_mazeState.value, brain)
        }
    }

    fun selectSpeed(speed: SpeedPreset) {
        _controls.value = _controls.value.copy(speed = speed)
    }

    fun resetCurrentGame() {
        val game = _controls.value.activeGame ?: return
        runRecorded = false
        resetActiveGameInternal(game, _controls.value.selectedBrain)
        if (!_controls.value.isRunning) {
            _controls.value = _controls.value.copy(isRunning = true)
        }
        restartLoop()
    }

    fun stepOnce() {
        val game = _controls.value.activeGame ?: return
        _controls.value = _controls.value.copy(isRunning = false)
        stopLoop()
        executeTick(game)
    }

    fun submitManualDirection(dir: GridDir) {
        pendingManualDir = dir
        val game = _controls.value.activeGame ?: return
        if (!_controls.value.autoPlay && game == GameType.GAME_2048) {
            executeTick(game)
        } else if (!_controls.value.autoPlay && game == GameType.SNAKE && !_controls.value.isRunning) {
            executeTick(game)
        }
    }

    fun updateManualPaddle(normalizedX: Float) {
        manualPaddleX = normalizedX.coerceIn(0f, 1f)
    }

    fun toggleMazeLoops() {
        val nextLoops = !_mazeState.value.openLoops
        runRecorded = false
        _mazeState.value = mazeRuntime.reset(
            MazeSolverRuntime.generateMaze(openLoops = nextLoops),
            _controls.value.selectedBrain
        )
    }

    fun toggleMazeWall(pt: GridPoint) {
        val cur = _mazeState.value
        if (pt == cur.start || pt == cur.goal) return
        val newWalls = cur.walls.toMutableSet()
        if (pt in newWalls) newWalls.remove(pt) else newWalls.add(pt)
        runRecorded = false
        _mazeState.value = mazeRuntime.reset(
            cur.copy(walls = newWalls),
            _controls.value.selectedBrain
        )
    }

    fun onMinesweeperCellTap(x: Int, y: Int, isLongPress: Boolean) {
        if (_controls.value.activeGame != GameType.MINESWEEPER) return
        _controls.value = _controls.value.copy(autoPlay = false)
        val cur = _minesweeperState.value
        val next = if (isLongPress) {
            MinesweeperEngine.toggleFlagManual(cur, x, y)
        } else {
            MinesweeperEngine.revealManual(cur, x, y)
        }
        _minesweeperState.value = next
        maybeRecordMinesweeper(next)
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    private fun resetActiveGameInternal(game: GameType, brain: AiBrain) {
        when (game) {
            GameType.SNAKE -> _snakeState.value = SnakeEngine.newGame()
            GameType.MAZE -> _mazeState.value = mazeRuntime.reset(
                MazeSolverRuntime.generateMaze(openLoops = _mazeState.value.openLoops),
                brain
            )
            GameType.GAME_2048 -> _game2048State.value = Game2048Engine.newGame()
            GameType.MINESWEEPER -> _minesweeperState.value = MinesweeperEngine.newGame()
            GameType.BREAKOUT -> _breakoutState.value = BreakoutEngine.newGame()
        }
    }

    private fun restartLoop() {
        stopLoop()
        loopJob = viewModelScope.launch {
            while (isActive) {
                val ctrl = _controls.value
                val game = ctrl.activeGame ?: break
                if (!ctrl.isRunning) break

                if (game == GameType.BREAKOUT) {
                    val dt = 0.016f * ctrl.speed.multiplier.coerceAtMost(2.5f)
                    executeTick(game, breakoutDt = dt)
                    delay(16L)
                } else {
                    val delayMs = when (game) {
                        GameType.MAZE -> (ctrl.speed.stepDelayMs * 0.55f).toLong().coerceAtLeast(10L)
                        GameType.MINESWEEPER -> (ctrl.speed.stepDelayMs * 1.15f).toLong().coerceAtLeast(24L)
                        GameType.GAME_2048 -> (ctrl.speed.stepDelayMs * 0.9f).toLong().coerceAtLeast(16L)
                        else -> ctrl.speed.stepDelayMs
                    }
                    executeTick(game)
                    delay(delayMs)
                }

                // Auto-restart after short celebration delay if round finished
                if (isGameFinished(game) && _controls.value.autoRestart && _controls.value.autoPlay) {
                    delay(1400L)
                    if (_controls.value.activeGame == game && _controls.value.isRunning) {
                        runRecorded = false
                        resetActiveGameInternal(game, _controls.value.selectedBrain)
                    }
                }
            }
        }
    }

    private fun stopLoop() {
        loopJob?.cancel()
        loopJob = null
    }

    private fun isGameFinished(game: GameType): Boolean = when (game) {
        GameType.SNAKE -> _snakeState.value.isGameOver || _snakeState.value.isWon
        GameType.MAZE -> _mazeState.value.isWon || _mazeState.value.isNoPath
        GameType.GAME_2048 -> _game2048State.value.isGameOver
        GameType.MINESWEEPER -> _minesweeperState.value.isGameOver || _minesweeperState.value.isWon
        GameType.BREAKOUT -> _breakoutState.value.isGameOver || _breakoutState.value.isWon
    }

    private fun executeTick(game: GameType, breakoutDt: Float = 0.016f) {
        val ctrl = _controls.value
        when (game) {
            GameType.SNAKE -> {
                val next = SnakeEngine.step(_snakeState.value, ctrl.selectedBrain, ctrl.autoPlay, pendingManualDir)
                pendingManualDir = null
                _snakeState.value = next
                if ((next.isGameOver || next.isWon) && !runRecorded) {
                    recordRun(game, ctrl.selectedBrain, next.score, next.steps, next.isWon, "Длина: ${next.body.size}")
                }
            }
            GameType.MAZE -> {
                val next = mazeRuntime.step(_mazeState.value, ctrl.selectedBrain)
                _mazeState.value = next
                if ((next.isWon || next.isNoPath) && !runRecorded) {
                    val metric = if (next.isWon) next.path.size else next.exploredCount
                    recordRun(
                        game,
                        ctrl.selectedBrain,
                        metric,
                        next.exploredCount,
                        next.isWon,
                        if (next.isWon) "Путь ${next.path.size}, клеток ${next.exploredCount}" else "Нет выхода"
                    )
                }
            }
            GameType.GAME_2048 -> {
                val next = Game2048Engine.step(_game2048State.value, ctrl.selectedBrain, ctrl.autoPlay, pendingManualDir)
                pendingManualDir = null
                _game2048State.value = next
                if (next.isGameOver && !runRecorded) {
                    recordRun(
                        game,
                        ctrl.selectedBrain,
                        next.score,
                        next.steps,
                        next.maxTile >= 2048,
                        "Макс. плитка: ${next.maxTile}"
                    )
                }
            }
            GameType.MINESWEEPER -> {
                if (!ctrl.autoPlay) return
                val next = MinesweeperEngine.stepAi(_minesweeperState.value, ctrl.selectedBrain)
                _minesweeperState.value = next
                maybeRecordMinesweeper(next)
            }
            GameType.BREAKOUT -> {
                val next = BreakoutEngine.step(
                    _breakoutState.value,
                    breakoutDt,
                    ctrl.selectedBrain,
                    ctrl.autoPlay,
                    manualPaddleX
                )
                _breakoutState.value = next
                if ((next.isWon || next.isGameOver) && !runRecorded) {
                    recordRun(
                        game,
                        ctrl.selectedBrain,
                        next.score,
                        next.steps,
                        next.isWon,
                        "Разбито ${next.score}/${next.totalBricks} блоков"
                    )
                }
            }
        }
    }

    private fun maybeRecordMinesweeper(next: MinesweeperUiState) {
        if ((next.isWon || next.isGameOver) && !runRecorded) {
            recordRun(
                GameType.MINESWEEPER,
                _controls.value.selectedBrain,
                next.progressPct,
                next.steps,
                next.isWon,
                if (next.isWon) "Разминировано 100%" else "Открыто ${next.progressPct}%"
            )
        }
    }

    private fun recordRun(
        game: GameType,
        brain: AiBrain,
        score: Int,
        steps: Int,
        won: Boolean,
        summary: String
    ) {
        runRecorded = true
        _controls.value = _controls.value.copy(
            gamesPlayedSession = _controls.value.gamesPlayedSession + 1
        )
        viewModelScope.launch {
            repository.recordRun(
                gameId = game.id,
                brainId = brain.id,
                score = score,
                steps = steps,
                won = won,
                summary = summary
            )
        }
    }

    override fun onCleared() {
        stopLoop()
        super.onCleared()
    }

    class Factory(private val repository: ArcadeRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ArcadeViewModel(repository) as T
        }
    }
}
