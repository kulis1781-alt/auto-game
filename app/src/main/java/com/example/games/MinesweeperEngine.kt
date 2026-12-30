package com.example.games

import com.example.data.model.AiBrain
import java.util.ArrayDeque
import kotlin.random.Random

data class MinesweeperCell(
    val isMine: Boolean = false,
    val adjacentMines: Int = 0,
    val isRevealed: Boolean = false,
    val isFlagged: Boolean = false
)

data class MinesweeperUiState(
    val size: Int = 9,
    val totalMines: Int = 10,
    val cells: List<MinesweeperCell> = emptyList(),
    val generated: Boolean = false,
    val focusCell: GridPoint? = null,
    val deducedSafe: Set<GridPoint> = emptySet(),
    val deducedMines: Set<GridPoint> = emptySet(),
    val steps: Int = 0,
    val progressPct: Int = 0,
    val flagsCount: Int = 0,
    val isGameOver: Boolean = false,
    val isWon: Boolean = false,
    val aiThought: String = "Первый клик всегда безопасен"
)

object MinesweeperEngine {
    const val SIZE = 9
    const val MINES = 10

    fun newGame(): MinesweeperUiState {
        return MinesweeperUiState(
            size = SIZE,
            totalMines = MINES,
            cells = List(SIZE * SIZE) { MinesweeperCell() },
            generated = false,
            aiThought = "Старт: открываю центральную клетку"
        )
    }

    fun revealManual(state: MinesweeperUiState, x: Int, y: Int): MinesweeperUiState {
        if (state.isGameOver || state.isWon) return state
        val idx = y * state.size + x
        val cell = state.cells.getOrNull(idx) ?: return state
        if (cell.isRevealed || cell.isFlagged) return state
        return applyReveal(state, x, y, "Ручной ход: ($x, $y)")
    }

    fun toggleFlagManual(state: MinesweeperUiState, x: Int, y: Int): MinesweeperUiState {
        if (state.isGameOver || state.isWon) return state
        val idx = y * state.size + x
        val cell = state.cells.getOrNull(idx) ?: return state
        if (cell.isRevealed) return state
        val mutable = state.cells.toMutableList()
        mutable[idx] = cell.copy(isFlagged = !cell.isFlagged)
        return state.copy(
            cells = mutable,
            flagsCount = mutable.count { it.isFlagged },
            aiThought = if (!cell.isFlagged) "Флаг поставлен в ($x, $y)" else "Флаг снят в ($x, $y)"
        )
    }

    fun stepAi(state: MinesweeperUiState, brain: AiBrain, rng: Random = Random.Default): MinesweeperUiState {
        if (state.isGameOver || state.isWon) return state
        val n = state.size

        // First move: open center safely
        if (!state.generated) {
            return applyReveal(state, n / 2, n / 2, "Первый ход: центр безопасен по правилам")
        }

        val cells = state.cells
        val safeFound = mutableSetOf<GridPoint>()
        val minesFound = mutableSetOf<GridPoint>()
        var reasonSource: GridPoint? = null
        var reasonText = ""

        // Rule 1: Basic single-cell constraints
        val constraints = mutableListOf<Pair<Set<GridPoint>, Int>>()
        for (y in 0 until n) {
            for (x in 0 until n) {
                val c = cells[y * n + x]
                if (!c.isRevealed || c.adjacentMines == 0) continue
                val neighbors = neighborsOf(x, y, n)
                val flagged = neighbors.count { cells[it.y * n + it.x].isFlagged }
                val hidden = neighbors.filter { !cells[it.y * n + it.x].isRevealed && !cells[it.y * n + it.x].isFlagged }.toSet()
                if (hidden.isEmpty()) continue

                val remaining = c.adjacentMines - flagged
                if (remaining == 0) {
                    if (safeFound.isEmpty()) {
                        reasonSource = GridPoint(x, y)
                        reasonText = "Логика: вокруг (${x},${y}) уже ${c.adjacentMines} фл. — соседи безопасны"
                    }
                    safeFound.addAll(hidden)
                } else if (remaining == hidden.size) {
                    if (minesFound.isEmpty()) {
                        reasonSource = GridPoint(x, y)
                        reasonText = "Логика: все $remaining скрытых соседа (${x},${y}) — мины"
                    }
                    minesFound.addAll(hidden)
                } else if (brain == AiBrain.LOGIC_PROB) {
                    constraints.add(hidden to remaining)
                }
            }
        }

        // Rule 2: Coupled subset constraints for Logic+ solver
        if (brain == AiBrain.LOGIC_PROB && safeFound.isEmpty() && minesFound.isEmpty()) {
            outer@ for (i in constraints.indices) {
                val (setA, countA) = constraints[i]
                for (j in constraints.indices) {
                    if (i == j) continue
                    val (setB, countB) = constraints[j]
                    if (setB.size > setA.size && setB.containsAll(setA)) {
                        val diff = setB - setA
                        val diffMines = countB - countA
                        if (diffMines == 0) {
                            safeFound.addAll(diff)
                            reasonSource = diff.first()
                            reasonText = "Подмножества: ${diff.size} кл. точно безопасны!"
                            break@outer
                        } else if (diffMines == diff.size) {
                            minesFound.addAll(diff)
                            reasonSource = diff.first()
                            reasonText = "Подмножества: ${diff.size} кл. точно мины!"
                            break@outer
                        }
                    }
                }
            }
        }

        // Apply deduced flag first (one visual step at a time!)
        if (minesFound.isNotEmpty()) {
            val target = minesFound.first()
            val mutable = cells.toMutableList()
            val idx = target.y * n + target.x
            mutable[idx] = mutable[idx].copy(isFlagged = true)
            return state.copy(
                cells = mutable,
                flagsCount = mutable.count { it.isFlagged },
                focusCell = reasonSource ?: target,
                deducedMines = minesFound,
                deducedSafe = safeFound,
                steps = state.steps + 1,
                aiThought = reasonText.ifEmpty { "Флаг мины в (${target.x}, ${target.y})" }
            )
        }

        // Apply deduced safe move
        if (safeFound.isNotEmpty()) {
            val target = safeFound.first()
            return applyReveal(
                state.copy(
                    focusCell = reasonSource ?: target,
                    deducedSafe = safeFound,
                    deducedMines = minesFound
                ),
                target.x,
                target.y,
                reasonText.ifEmpty { "Безопасная клетка (${target.x}, ${target.y})" }
            )
        }

        // No deterministic deduction -> choose lowest-risk cell (Logic+) or random (Basic)
        val hiddenAll = mutableListOf<GridPoint>()
        for (y in 0 until n) {
            for (x in 0 until n) {
                val c = cells[y * n + x]
                if (!c.isRevealed && !c.isFlagged) hiddenAll.add(GridPoint(x, y))
            }
        }
        if (hiddenAll.isEmpty()) {
            return state.copy(isWon = true, progressPct = 100, aiThought = "Поле полностью разминировано!")
        }

        if (brain == AiBrain.LOGIC_PROB) {
            val totalRemainingMines = (state.totalMines - state.flagsCount).coerceAtLeast(1)
            val baseRisk = totalRemainingMines.toFloat() / hiddenAll.size
            var bestPt = hiddenAll.first()
            var bestRisk = Float.MAX_VALUE
            for (pt in hiddenAll) {
                var risk = baseRisk
                for ((set, cnt) in constraints) {
                    if (pt in set) {
                        val localRisk = cnt.toFloat() / set.size
                        risk = maxOf(risk, localRisk)
                    }
                }
                // Slight preference for corners when uninformative
                val isCorner = (pt.x == 0 || pt.x == n - 1) && (pt.y == 0 || pt.y == n - 1)
                if (isCorner) risk -= 0.02f
                if (risk < bestRisk) {
                    bestRisk = risk
                    bestPt = pt
                }
            }
            val pct = (bestRisk.coerceIn(0.01f, 0.99f) * 100).toInt()
            return applyReveal(
                state.copy(focusCell = bestPt, deducedSafe = emptySet(), deducedMines = emptySet()),
                bestPt.x,
                bestPt.y,
                "Оценка риска ~$pct%: открываю (${bestPt.x}, ${bestPt.y})"
            )
        } else {
            val pick = hiddenAll[rng.nextInt(hiddenAll.size)]
            return applyReveal(
                state.copy(focusCell = pick, deducedSafe = emptySet(), deducedMines = emptySet()),
                pick.x,
                pick.y,
                "Базовый ИИ: нет правила, наугад (${pick.x}, ${pick.y})"
            )
        }
    }

    private fun applyReveal(
        inputState: MinesweeperUiState,
        sx: Int,
        sy: Int,
        thought: String
    ): MinesweeperUiState {
        val n = inputState.size
        val mutable = (if (!inputState.generated) {
            generateMines(n, inputState.totalMines, sx, sy)
        } else {
            inputState.cells
        }).toMutableList()

        val startIdx = sy * n + sx
        if (mutable[startIdx].isMine) {
            // Reveal all mines on loss
            for (i in mutable.indices) {
                if (mutable[i].isMine) mutable[i] = mutable[i].copy(isRevealed = true)
            }
            return inputState.copy(
                cells = mutable,
                generated = true,
                steps = inputState.steps + 1,
                isGameOver = true,
                progressPct = computeProgress(mutable, inputState.totalMines),
                aiThought = "Бум! Мина в ($sx, $sy)"
            )
        }

        // BFS flood-fill zeros
        val queue = ArrayDeque<GridPoint>()
        queue.add(GridPoint(sx, sy))
        val seen = mutableSetOf(GridPoint(sx, sy))
        while (queue.isNotEmpty()) {
            val pt = queue.removeFirst()
            val idx = pt.y * n + pt.x
            val cell = mutable[idx]
            if (cell.isFlagged) continue
            mutable[idx] = cell.copy(isRevealed = true)
            if (cell.adjacentMines == 0) {
                for (nb in neighborsOf(pt.x, pt.y, n)) {
                    if (nb !in seen && !mutable[nb.y * n + nb.x].isRevealed) {
                        seen.add(nb)
                        queue.add(nb)
                    }
                }
            }
        }

        val pct = computeProgress(mutable, inputState.totalMines)
        val won = pct >= 100
        if (won) {
            for (i in mutable.indices) {
                if (mutable[i].isMine) mutable[i] = mutable[i].copy(isFlagged = true)
            }
        }

        return inputState.copy(
            cells = mutable,
            generated = true,
            flagsCount = mutable.count { it.isFlagged },
            steps = inputState.steps + 1,
            progressPct = pct,
            isWon = won,
            aiThought = if (won) "Победа! Все ${inputState.totalMines} мин обезврежены!" else thought
        )
    }

    private fun computeProgress(cells: List<MinesweeperCell>, totalMines: Int): Int {
        val totalSafe = (cells.size - totalMines).coerceAtLeast(1)
        val revealedSafe = cells.count { it.isRevealed && !it.isMine }
        return ((revealedSafe * 100f) / totalSafe).toInt().coerceIn(0, 100)
    }

    private fun generateMines(n: Int, totalMines: Int, safeX: Int, safeY: Int): List<MinesweeperCell> {
        val candidates = mutableListOf<GridPoint>()
        for (y in 0 until n) {
            for (x in 0 until n) {
                if (kotlin.math.abs(x - safeX) <= 1 && kotlin.math.abs(y - safeY) <= 1) continue
                candidates.add(GridPoint(x, y))
            }
        }
        candidates.shuffle()
        val mineSet = candidates.take(totalMines).toSet()
        return List(n * n) { idx ->
            val x = idx % n
            val y = idx / n
            val isMine = GridPoint(x, y) in mineSet
            val adj = if (isMine) 0 else neighborsOf(x, y, n).count { it in mineSet }
            MinesweeperCell(isMine = isMine, adjacentMines = adj)
        }
    }

    private fun neighborsOf(x: Int, y: Int, n: Int): List<GridPoint> {
        val list = ArrayList<GridPoint>(8)
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val nx = x + dx
                val ny = y + dy
                if (nx in 0 until n && ny in 0 until n) list.add(GridPoint(nx, ny))
            }
        }
        return list
    }
}
