package com.example.games

import com.example.data.model.AiBrain
import java.util.ArrayDeque
import java.util.PriorityQueue
import kotlin.random.Random

data class MazeUiState(
    val width: Int = 15,
    val height: Int = 15,
    val walls: Set<GridPoint> = emptySet(),
    val start: GridPoint = GridPoint(1, 1),
    val goal: GridPoint = GridPoint(13, 13),
    val visited: Set<GridPoint> = emptySet(),
    val frontier: Set<GridPoint> = emptySet(),
    val current: GridPoint? = null,
    val path: List<GridPoint> = emptyList(),
    val agentPos: GridPoint = GridPoint(1, 1),
    val phase: MazePhase = MazePhase.SEARCHING,
    val steps: Int = 0,
    val exploredCount: Int = 0,
    val isWon: Boolean = false,
    val isNoPath: Boolean = false,
    val openLoops: Boolean = true,
    val aiThought: String = "Готов к поиску пути"
)

enum class MazePhase { SEARCHING, WALKING, DONE }

class MazeSolverRuntime {
    private val cameFrom = HashMap<GridPoint, GridPoint>()
    private val gScore = HashMap<GridPoint, Int>()
    private val bfsQueue = ArrayDeque<GridPoint>()
    private val dfsStack = ArrayDeque<GridPoint>()
    private val pq = PriorityQueue<Pair<GridPoint, Int>>(compareBy { it.second })
    private var walkIndex = 0
    private var activeBrain: AiBrain = AiBrain.A_STAR

    fun reset(state: MazeUiState, brain: AiBrain): MazeUiState {
        cameFrom.clear()
        gScore.clear()
        bfsQueue.clear()
        dfsStack.clear()
        pq.clear()
        walkIndex = 0
        activeBrain = brain

        val start = state.start
        cameFrom[start] = start
        gScore[start] = 0
        bfsQueue.add(start)
        dfsStack.addLast(start)
        pq.add(start to start.manhattan(state.goal))

        return state.copy(
            visited = setOf(start),
            frontier = setOf(start),
            current = start,
            path = emptyList(),
            agentPos = start,
            phase = MazePhase.SEARCHING,
            steps = 0,
            exploredCount = 1,
            isWon = false,
            isNoPath = false,
            aiThought = "${brain.label}: волна запущена из старта"
        )
    }

    fun step(state: MazeUiState, brain: AiBrain): MazeUiState {
        if (brain != activeBrain) {
            return reset(state, brain)
        }
        if (state.isWon || state.isNoPath) return state

        if (state.phase == MazePhase.WALKING) {
            if (walkIndex >= state.path.size) {
                return state.copy(
                    phase = MazePhase.DONE,
                    isWon = true,
                    aiThought = "Финиш! Длина пути: ${state.path.size}, клеток: ${state.exploredCount}"
                )
            }
            val next = state.path[walkIndex]
            walkIndex++
            val finished = walkIndex >= state.path.size
            return state.copy(
                agentPos = next,
                steps = state.steps + 1,
                phase = if (finished) MazePhase.DONE else MazePhase.WALKING,
                isWon = finished,
                aiThought = if (finished) {
                    "Цель достигнута! Путь: ${state.path.size} шаг. (проверено ${state.exploredCount})"
                } else {
                    "Двигаюсь по найденному пути (${walkIndex}/${state.path.size})"
                }
            )
        }

        // SEARCHING phase
        val nextCurrent: GridPoint? = when (brain) {
            AiBrain.BFS -> if (bfsQueue.isNotEmpty()) bfsQueue.removeFirst() else null
            AiBrain.DFS -> {
                var candidate: GridPoint? = null
                while (dfsStack.isNotEmpty()) {
                    val top = dfsStack.removeLast()
                    candidate = top
                    break
                }
                candidate
            }
            else -> { // A_STAR
                var best: GridPoint? = null
                while (pq.isNotEmpty()) {
                    val item = pq.poll() ?: break
                    val expectedF = (gScore[item.first] ?: Int.MAX_VALUE) + item.first.manhattan(state.goal)
                    if (item.second <= expectedF) {
                        best = item.first
                        break
                    }
                }
                best
            }
        }

        if (nextCurrent == null) {
            return state.copy(
                phase = MazePhase.DONE,
                isNoPath = true,
                frontier = emptySet(),
                aiThought = "Выход недостижим: стены перекрыли путь"
            )
        }

        if (nextCurrent == state.goal) {
            val foundPath = reconstruct(state.start, state.goal)
            walkIndex = 0
            return state.copy(
                current = nextCurrent,
                visited = state.visited + nextCurrent,
                frontier = emptySet(),
                path = foundPath,
                phase = MazePhase.WALKING,
                steps = state.steps + 1,
                aiThought = "Путь найден (${foundPath.size} шаг.)! Иду к выходу..."
            )
        }

        val newVisited = state.visited.toMutableSet()
        val newFrontier = state.frontier.toMutableSet()
        newFrontier.remove(nextCurrent)
        newVisited.add(nextCurrent)

        val dirs = if (brain == AiBrain.DFS) GridDir.entries.reversed() else GridDir.entries
        for (dir in dirs) {
            val neighbor = nextCurrent + dir
            if (neighbor.x !in 0 until state.width || neighbor.y !in 0 until state.height) continue
            if (neighbor in state.walls) continue

            when (brain) {
                AiBrain.BFS, AiBrain.DFS -> {
                    if (neighbor !in cameFrom) {
                        cameFrom[neighbor] = nextCurrent
                        if (brain == AiBrain.BFS) {
                            bfsQueue.add(neighbor)
                        } else {
                            dfsStack.addLast(neighbor)
                        }
                        newFrontier.add(neighbor)
                    }
                }
                else -> {
                    val tentativeG = (gScore[nextCurrent] ?: 0) + 1
                    if (tentativeG < (gScore[neighbor] ?: Int.MAX_VALUE)) {
                        cameFrom[neighbor] = nextCurrent
                        gScore[neighbor] = tentativeG
                        val h = neighbor.manhattan(state.goal)
                        pq.add(neighbor to (tentativeG + h))
                        newFrontier.add(neighbor)
                    }
                }
            }
        }

        val dist = nextCurrent.manhattan(state.goal)
        val thought = when (brain) {
            AiBrain.BFS -> "BFS волна: проверено ${newVisited.size}, фронт ${newFrontier.size}"
            AiBrain.DFS -> "DFS коридор: глубина поиска, до цели $dist"
            else -> "A*: оценка клетки f=${(gScore[nextCurrent] ?: 0) + dist} (осталось ~$dist)"
        }

        return state.copy(
            current = nextCurrent,
            agentPos = nextCurrent,
            visited = newVisited,
            frontier = newFrontier,
            exploredCount = newVisited.size,
            steps = state.steps + 1,
            aiThought = thought
        )
    }

    private fun reconstruct(start: GridPoint, goal: GridPoint): List<GridPoint> {
        val result = mutableListOf<GridPoint>()
        var cur = goal
        while (cur != start) {
            result.add(cur)
            cur = cameFrom[cur] ?: return emptyList()
        }
        result.reverse()
        return result
    }

    companion object {
        const val WIDTH = 15
        const val HEIGHT = 15

        fun generateMaze(openLoops: Boolean = true, seed: Int = Random.nextInt()): MazeUiState {
            val rng = Random(seed)
            val walls = mutableSetOf<GridPoint>()
            for (y in 0 until HEIGHT) {
                for (x in 0 until WIDTH) {
                    walls.add(GridPoint(x, y))
                }
            }

            val start = GridPoint(1, 1)
            val goal = GridPoint(WIDTH - 2, HEIGHT - 2)
            val visited = mutableSetOf(start)
            val stack = ArrayDeque<GridPoint>()
            walls.remove(start)
            stack.addLast(start)

            val jumps = listOf(0 to -2, 2 to 0, 0 to 2, -2 to 0)
            while (stack.isNotEmpty()) {
                val cur = stack.last()
                val candidates = jumps.mapNotNull { (dx, dy) ->
                    val nx = cur.x + dx
                    val ny = cur.y + dy
                    val np = GridPoint(nx, ny)
                    if (nx in 1 until WIDTH - 1 && ny in 1 until HEIGHT - 1 && np !in visited) {
                        np to GridPoint(cur.x + dx / 2, cur.y + dy / 2)
                    } else null
                }
                if (candidates.isEmpty()) {
                    stack.removeLast()
                } else {
                    val (nextCell, between) = candidates[rng.nextInt(candidates.size)]
                    visited.add(nextCell)
                    walls.remove(between)
                    walls.remove(nextCell)
                    stack.addLast(nextCell)
                }
            }

            if (openLoops) {
                // Carve extra openings so A* and BFS visibly diverge from DFS
                for (y in 2 until HEIGHT - 2) {
                    for (x in 2 until WIDTH - 2) {
                        val pt = GridPoint(x, y)
                        if (pt in walls && rng.nextFloat() < 0.22f) {
                            val horizOpen = GridPoint(x - 1, y) !in walls && GridPoint(x + 1, y) !in walls
                            val vertOpen = GridPoint(x, y - 1) !in walls && GridPoint(x, y + 1) !in walls
                            if (horizOpen || vertOpen) {
                                walls.remove(pt)
                            }
                        }
                    }
                }
            }

            walls.remove(start)
            walls.remove(goal)

            return MazeUiState(
                width = WIDTH,
                height = HEIGHT,
                walls = walls,
                start = start,
                goal = goal,
                openLoops = openLoops,
                agentPos = start,
                aiThought = "Новый лабиринт сгенерирован"
            )
        }
    }
}
