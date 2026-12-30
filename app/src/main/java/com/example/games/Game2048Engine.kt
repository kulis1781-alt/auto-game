package com.example.games

import com.example.data.model.AiBrain
import kotlin.math.abs
import kotlin.math.log2
import kotlin.random.Random

data class Game2048UiState(
    val board: List<Int> = List(16) { 0 },
    val score: Int = 0,
    val maxTile: Int = 0,
    val steps: Int = 0,
    val lastDir: GridDir? = null,
    val dirScores: Map<GridDir, Float> = emptyMap(),
    val isGameOver: Boolean = false,
    val isWon: Boolean = false,
    val aiThought: String = "Оценка позиции..."
)

object Game2048Engine {
    // Classic snake-gradient corner weight matrix for strong Expectimax play
    private val SNAKE_WEIGHTS = doubleArrayOf(
        15.0, 14.0, 13.0, 12.0,
        8.0,  9.0,  10.0, 11.0,
        7.0,  6.0,  5.0,  4.0,
        0.0,  1.0,  2.0,  3.0
    )

    fun newGame(rng: Random = Random.Default): Game2048UiState {
        var grid = IntArray(16)
        grid = spawnTile(grid, rng)
        grid = spawnTile(grid, rng)
        return Game2048UiState(
            board = grid.toList(),
            score = 0,
            maxTile = grid.maxOrNull() ?: 0,
            steps = 0,
            aiThought = "Новая партия: готово к расчёту ходов"
        )
    }

    fun step(
        state: Game2048UiState,
        brain: AiBrain,
        autoPlay: Boolean,
        manualDir: GridDir?,
        rng: Random = Random.Default
    ): Game2048UiState {
        if (state.isGameOver) return state
        val grid = state.board.toIntArray()

        val scores = mutableMapOf<GridDir, Float>()
        val chosenDir: GridDir?
        val reason: String

        if (autoPlay) {
            val validMoves = mutableListOf<Pair<GridDir, Double>>()
            for (dir in GridDir.entries) {
                val moved = moveGrid(grid, dir)
                if (moved.changed) {
                    val eval = when (brain) {
                        AiBrain.RANDOM -> rng.nextDouble(0.0, 100.0)
                        AiBrain.HEURISTIC -> evaluateBoard(moved.grid) + moved.gain * 0.6
                        else -> expectimaxScore(moved.grid, depth = 1, isPlayer = false)
                    }
                    validMoves.add(dir to eval)
                }
            }
            if (validMoves.isEmpty()) {
                return state.copy(isGameOver = true, aiThought = "Ходов больше нет — конец игры")
            }
            val minE = validMoves.minOf { it.second }
            val maxE = validMoves.maxOf { it.second }
            val span = (maxE - minE).takeIf { it > 0.0001 } ?: 1.0
            for ((dir, e) in validMoves) {
                scores[dir] = ((e - minE) / span).toFloat().coerceIn(0.08f, 1f)
            }
            val best = validMoves.maxBy { it.second }
            chosenDir = best.first
            reason = when (brain) {
                AiBrain.RANDOM -> "Случайный ход: ${chosenDir.label}"
                AiBrain.HEURISTIC -> "Эвристика выбирает ${chosenDir.label}"
                else -> "Expectimax выбирает ${chosenDir.label} (макс. плитка ${grid.maxOrNull() ?: 0})"
            }
        } else {
            chosenDir = manualDir
            reason = if (manualDir != null) "Ручной ход: ${manualDir.label}" else state.aiThought
        }

        if (chosenDir == null) return state
        val result = moveGrid(grid, chosenDir)
        if (!result.changed) {
            return if (!hasAnyMove(grid)) {
                state.copy(isGameOver = true, aiThought = "Ходов больше нет")
            } else {
                state
            }
        }

        val spawned = spawnTile(result.grid, rng)
        val newMax = spawned.maxOrNull() ?: 0
        val newScore = state.score + result.gain
        val noMoves = !hasAnyMove(spawned)
        val reached2048 = newMax >= 2048

        return state.copy(
            board = spawned.toList(),
            score = newScore,
            maxTile = newMax,
            steps = state.steps + 1,
            lastDir = chosenDir,
            dirScores = scores,
            isGameOver = noMoves,
            isWon = reached2048 || state.isWon,
            aiThought = when {
                noMoves -> "Нет ходов! Итог: $newScore (макс. $newMax)"
                reached2048 && !state.isWon -> "ИИ собрал плитку 2048!"
                else -> reason
            }
        )
    }

    private fun expectimaxScore(grid: IntArray, depth: Int, isPlayer: Boolean): Double {
        if (depth <= 0) return evaluateBoard(grid)
        return if (isPlayer) {
            var best = Double.NEGATIVE_INFINITY
            var movedAny = false
            for (dir in GridDir.entries) {
                val res = moveGrid(grid, dir)
                if (res.changed) {
                    movedAny = true
                    val v = expectimaxScore(res.grid, depth - 1, false)
                    if (v > best) best = v
                }
            }
            if (movedAny) best else -10_000.0
        } else {
            val empties = mutableListOf<Int>()
            for (i in 0 until 16) if (grid[i] == 0) empties.add(i)
            if (empties.isEmpty()) return evaluateBoard(grid)
            // Sample up to 6 empty cells to stay super fast at MAX speed
            val sampled = if (empties.size > 6) empties.take(6) else empties
            var total = 0.0
            for (idx in sampled) {
                val c2 = grid.copyOf()
                c2[idx] = 2
                total += 0.9 * expectimaxScore(c2, depth - 1, true)
                if (depth >= 2) {
                    val c4 = grid.copyOf()
                    c4[idx] = 4
                    total += 0.1 * expectimaxScore(c4, depth - 1, true)
                } else {
                    total += 0.1 * evaluateBoard(c2)
                }
            }
            total / sampled.size
        }
    }

    private fun evaluateBoard(grid: IntArray): Double {
        var weightedSum = 0.0
        var emptyCount = 0
        var smoothness = 0.0
        var maxVal = 0
        var maxIdx = 0

        for (i in 0 until 16) {
            val v = grid[i]
            if (v == 0) {
                emptyCount++
            } else {
                weightedSum += v * SNAKE_WEIGHTS[i]
                if (v > maxVal) {
                    maxVal = v
                    maxIdx = i
                }
                val r = i / 4
                val c = i % 4
                val lv = log2(v.toDouble())
                if (c < 3 && grid[i + 1] > 0) {
                    smoothness -= abs(lv - log2(grid[i + 1].toDouble()))
                }
                if (r < 3 && grid[i + 4] > 0) {
                    smoothness -= abs(lv - log2(grid[i + 4].toDouble()))
                }
            }
        }

        // Encourage monotonic ordering along rows and columns
        var monoPenalty = 0.0
        for (r in 0 until 4) {
            for (c in 0 until 3) {
                val a = grid[r * 4 + c]
                val b = grid[r * 4 + c + 1]
                if (a > 0 && b > 0 && a < b && r % 2 == 0) monoPenalty += (b - a) * 0.4
                if (a > 0 && b > 0 && a > b && r % 2 == 1) monoPenalty += (a - b) * 0.4
            }
        }

        val cornerBonus = if (maxIdx == 0) maxVal * 6.0 else -maxVal * 2.0
        return weightedSum * 1.4 + emptyCount * 110.0 + smoothness * 28.0 + cornerBonus - monoPenalty
    }

    private data class MoveResult(val grid: IntArray, val gain: Int, val changed: Boolean)

    private fun moveGrid(source: IntArray, dir: GridDir): MoveResult {
        val out = IntArray(16)
        var gain = 0
        var changed = false

        for (lineIdx in 0 until 4) {
            val line = IntArray(4) { pos ->
                when (dir) {
                    GridDir.LEFT -> source[lineIdx * 4 + pos]
                    GridDir.RIGHT -> source[lineIdx * 4 + (3 - pos)]
                    GridDir.UP -> source[pos * 4 + lineIdx]
                    GridDir.DOWN -> source[(3 - pos) * 4 + lineIdx]
                }
            }
            val (merged, lineGain) = slideAndMerge(line)
            gain += lineGain
            for (pos in 0 until 4) {
                val targetIndex = when (dir) {
                    GridDir.LEFT -> lineIdx * 4 + pos
                    GridDir.RIGHT -> lineIdx * 4 + (3 - pos)
                    GridDir.UP -> pos * 4 + lineIdx
                    GridDir.DOWN -> (3 - pos) * 4 + lineIdx
                }
                out[targetIndex] = merged[pos]
                if (out[targetIndex] != source[targetIndex]) changed = true
            }
        }
        return MoveResult(out, gain, changed)
    }

    private fun slideAndMerge(line: IntArray): Pair<IntArray, Int> {
        val compact = line.filter { it != 0 }.toMutableList()
        val result = IntArray(4)
        var gain = 0
        var r = 0
        var i = 0
        while (i < compact.size) {
            if (i + 1 < compact.size && compact[i] == compact[i + 1]) {
                val mergedVal = compact[i] * 2
                result[r++] = mergedVal
                gain += mergedVal
                i += 2
            } else {
                result[r++] = compact[i]
                i++
            }
        }
        return result to gain
    }

    private fun spawnTile(grid: IntArray, rng: Random): IntArray {
        val copy = grid.copyOf()
        val empties = (0 until 16).filter { copy[it] == 0 }
        if (empties.isNotEmpty()) {
            val pick = empties[rng.nextInt(empties.size)]
            copy[pick] = if (rng.nextFloat() < 0.9f) 2 else 4
        }
        return copy
    }

    private fun hasAnyMove(grid: IntArray): Boolean {
        if (grid.any { it == 0 }) return true
        for (r in 0 until 4) {
            for (c in 0 until 4) {
                val v = grid[r * 4 + c]
                if (c < 3 && grid[r * 4 + c + 1] == v) return true
                if (r < 3 && grid[(r + 1) * 4 + c] == v) return true
            }
        }
        return false
    }
}
