package com.example.games

import com.example.data.model.AiBrain
import java.util.ArrayDeque
import java.util.PriorityQueue
import kotlin.random.Random

data class SnakeUiState(
    val width: Int = 14,
    val height: Int = 14,
    val body: List<GridPoint> = emptyList(),
    val food: GridPoint = GridPoint(7, 7),
    val direction: GridDir = GridDir.RIGHT,
    val plannedPath: List<GridPoint> = emptyList(),
    val score: Int = 0,
    val steps: Int = 0,
    val isGameOver: Boolean = false,
    val isWon: Boolean = false,
    val aiThought: String = "Инициализация поля..."
)

object SnakeEngine {
    private const val BOARD_W = 14
    private const val BOARD_H = 14
    private const val MAX_CELLS = BOARD_W * BOARD_H

    fun newGame(seed: Int = Random.nextInt()): SnakeUiState {
        val rng = Random(seed)
        val cx = BOARD_W / 2
        val cy = BOARD_H / 2
        val body = listOf(
            GridPoint(cx, cy),
            GridPoint(cx - 1, cy),
            GridPoint(cx - 2, cy)
        )
        val food = spawnFood(body, rng)
        return SnakeUiState(
            width = BOARD_W,
            height = BOARD_H,
            body = body,
            food = food,
            direction = GridDir.RIGHT,
            plannedPath = findPathAStar(body.first(), food, body.dropLast(1).toSet(), BOARD_W, BOARD_H),
            score = 0,
            steps = 0,
            isGameOver = false,
            isWon = false,
            aiThought = "Старт: цель в (${food.x}, ${food.y})"
        )
    }

    fun step(
        state: SnakeUiState,
        brain: AiBrain,
        autoPlay: Boolean,
        manualDir: GridDir?
    ): SnakeUiState {
        if (state.isGameOver || state.isWon) return state

        val decision = if (autoPlay) {
            decideMove(state, brain)
        } else {
            val chosen = if (manualDir != null && manualDir != state.direction.opposite()) {
                manualDir
            } else {
                state.direction
            }
            SnakeDecision(chosen, emptyList(), "Ручное управление: ${chosen.label}")
        }

        val head = state.body.first()
        val nextHead = head + decision.dir
        val willEat = nextHead == state.food
        val collisionBody = if (willEat) state.body else state.body.dropLast(1)

        val outOfBounds = nextHead.x !in 0 until state.width || nextHead.y !in 0 until state.height
        val hitSelf = collisionBody.contains(nextHead)

        if (outOfBounds || hitSelf) {
            return state.copy(
                direction = decision.dir,
                plannedPath = emptyList(),
                isGameOver = true,
                aiThought = if (outOfBounds) "Столкновение со стеной" else "Столкновение с хвостом"
            )
        }

        val newBody = buildList(state.body.size + 1) {
            add(nextHead)
            addAll(if (willEat) state.body else state.body.dropLast(1))
        }
        val newScore = if (willEat) state.score + 10 else state.score

        if (newBody.size >= MAX_CELLS) {
            return state.copy(
                body = newBody,
                direction = decision.dir,
                plannedPath = emptyList(),
                score = newScore,
                steps = state.steps + 1,
                isWon = true,
                aiThought = "Идеальная победа! Всё поле заполнено!"
            )
        }

        val newFood = if (willEat) spawnFood(newBody, Random.Default) else state.food
        val remainingPlan = if (willEat && autoPlay) {
            decideMove(
                state.copy(body = newBody, food = newFood, direction = decision.dir),
                brain
            ).path
        } else {
            decision.path.dropWhile { it == nextHead }
        }

        return state.copy(
            body = newBody,
            food = newFood,
            direction = decision.dir,
            plannedPath = remainingPlan,
            score = newScore,
            steps = state.steps + 1,
            aiThought = decision.reason
        )
    }

    private data class SnakeDecision(
        val dir: GridDir,
        val path: List<GridPoint>,
        val reason: String
    )

    private fun decideMove(state: SnakeUiState, brain: AiBrain): SnakeDecision {
        val head = state.body.first()
        val tail = state.body.last()
        val solidWithoutTail = state.body.dropLast(1).toSet()

        return when (brain) {
            AiBrain.GREEDY -> {
                val safeDirs = validDirs(head, state.body, state.width, state.height)
                if (safeDirs.isEmpty()) {
                    SnakeDecision(state.direction, emptyList(), "Тупик: выходов нет")
                } else {
                    val best = safeDirs.minBy { (head + it).manhattan(state.food) }
                    SnakeDecision(
                        best,
                        listOf(head + best, state.food),
                        "Жадный шаг: ${best.label} (Δ=${(head + best).manhattan(state.food)})"
                    )
                }
            }

            AiBrain.BFS -> {
                val path = findPathBfs(head, state.food, solidWithoutTail, state.width, state.height)
                if (path.isNotEmpty()) {
                    val first = path.first()
                    val dir = dirBetween(head, first) ?: state.direction
                    SnakeDecision(dir, path, "BFS путь к еде: ${path.size} шаг.")
                } else {
                    fallbackMaxSpace(state, "BFS: путь закрыт, беру макс. зону")
                }
            }

            else -> { // A_STAR_SAFE
                val pathToFood = findPathAStar(head, state.food, solidWithoutTail, state.width, state.height)
                if (pathToFood.isNotEmpty() && isPathSafe(state, pathToFood)) {
                    val dir = dirBetween(head, pathToFood.first()) ?: state.direction
                    SnakeDecision(dir, pathToFood, "A* безопасный путь: ${pathToFood.size} шаг.")
                } else {
                    // Chase tail along longest safe option if reachable
                    val safeDirs = validDirs(head, state.body, state.width, state.height)
                    if (safeDirs.isEmpty()) {
                        SnakeDecision(state.direction, emptyList(), "Тупик: спасения нет")
                    } else {
                        var bestDir: GridDir? = null
                        var bestScore = Int.MIN_VALUE
                        var bestPath: List<GridPoint> = emptyList()
                        for (d in safeDirs) {
                            val next = head + d
                            val willEat = next == state.food
                            val virtualBody = buildList {
                                add(next)
                                addAll(if (willEat) state.body else state.body.dropLast(1))
                            }
                            val vTail = virtualBody.last()
                            val vObstacles = virtualBody.dropLast(1).toSet()
                            val tailPath = findPathAStar(next, vTail, vObstacles, state.width, state.height)
                            val freeArea = floodFillCount(next, virtualBody.toSet(), state.width, state.height)
                            val score = (if (tailPath.isNotEmpty()) 10000 else 0) +
                                freeArea * 12 -
                                (if (willEat) 0 else next.manhattan(state.food))
                            if (score > bestScore) {
                                bestScore = score
                                bestDir = d
                                bestPath = tailPath
                            }
                        }
                        val chosen = bestDir ?: safeDirs.first()
                        val msg = if (pathToFood.isNotEmpty()) {
                            "Обход: прямой путь ловушка, иду к хвосту"
                        } else {
                            "Выживание: поиск пространства (${floodFillCount(head + chosen, state.body.toSet(), state.width, state.height)})"
                        }
                        SnakeDecision(chosen, bestPath.take(10), msg)
                    }
                }
            }
        }
    }

    private fun isPathSafe(state: SnakeUiState, pathToFood: List<GridPoint>): Boolean {
        if (pathToFood.isEmpty()) return false
        val virtual = ArrayDeque<GridPoint>(state.body)
        for (pt in pathToFood) {
            virtual.addFirst(pt)
            if (pt != state.food) {
                virtual.removeLast()
            }
        }
        val vList = virtual.toList()
        if (vList.size >= MAX_CELLS) return true
        val vHead = vList.first()
        val vTail = vList.last()
        val vObstacles = vList.dropLast(1).toSet()
        val pathToTail = findPathAStar(vHead, vTail, vObstacles, state.width, state.height)
        if (pathToTail.isNotEmpty()) return true
        // Also allow if open area is large relative to body
        val open = floodFillCount(vHead, vList.toSet(), state.width, state.height)
        return open >= vList.size + 6
    }

    private fun fallbackMaxSpace(state: SnakeUiState, label: String): SnakeDecision {
        val head = state.body.first()
        val safeDirs = validDirs(head, state.body, state.width, state.height)
        if (safeDirs.isEmpty()) {
            return SnakeDecision(state.direction, emptyList(), "Тупик: выходов нет")
        }
        val best = safeDirs.maxBy { d ->
            val next = head + d
            val obstacles = state.body.dropLast(1).toSet()
            floodFillCount(next, obstacles, state.width, state.height)
        }
        return SnakeDecision(best, listOf(head + best), "$label (${best.label})")
    }

    private fun validDirs(head: GridPoint, body: List<GridPoint>, w: Int, h: Int): List<GridDir> {
        val solid = body.dropLast(1).toSet()
        return GridDir.entries.filter { dir ->
            val n = head + dir
            n.x in 0 until w && n.y in 0 until h && n !in solid
        }
    }

    private fun dirBetween(from: GridPoint, to: GridPoint): GridDir? {
        return GridDir.entries.firstOrNull { from + it == to }
    }

    private fun spawnFood(body: List<GridPoint>, rng: Random): GridPoint {
        val occupied = body.toSet()
        val free = mutableListOf<GridPoint>()
        for (y in 0 until BOARD_H) {
            for (x in 0 until BOARD_W) {
                val p = GridPoint(x, y)
                if (p !in occupied) free.add(p)
            }
        }
        return if (free.isEmpty()) GridPoint(0, 0) else free[rng.nextInt(free.size)]
    }

    private fun findPathBfs(
        start: GridPoint,
        goal: GridPoint,
        blocked: Set<GridPoint>,
        w: Int,
        h: Int
    ): List<GridPoint> {
        if (start == goal) return emptyList()
        val queue = ArrayDeque<GridPoint>()
        val cameFrom = HashMap<GridPoint, GridPoint>()
        queue.add(start)
        cameFrom[start] = start

        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur == goal) break
            for (dir in GridDir.entries) {
                val next = cur + dir
                if (next.x !in 0 until w || next.y !in 0 until h) continue
                if (next != goal && next in blocked) continue
                if (next in cameFrom) continue
                cameFrom[next] = cur
                queue.add(next)
            }
        }
        return reconstruct(start, goal, cameFrom)
    }

    private data class Node(val point: GridPoint, val g: Int, val f: Int)

    private fun findPathAStar(
        start: GridPoint,
        goal: GridPoint,
        blocked: Set<GridPoint>,
        w: Int,
        h: Int
    ): List<GridPoint> {
        if (start == goal) return emptyList()
        val pq = PriorityQueue<Node>(compareBy { it.f })
        val gScore = HashMap<GridPoint, Int>()
        val cameFrom = HashMap<GridPoint, GridPoint>()
        gScore[start] = 0
        pq.add(Node(start, 0, start.manhattan(goal)))

        while (pq.isNotEmpty()) {
            val current = pq.poll() ?: break
            if (current.point == goal) break
            val curG = gScore[current.point] ?: Int.MAX_VALUE
            if (current.g > curG) continue

            for (dir in GridDir.entries) {
                val next = current.point + dir
                if (next.x !in 0 until w || next.y !in 0 until h) continue
                if (next != goal && next in blocked) continue
                val tentativeG = curG + 1
                if (tentativeG < (gScore[next] ?: Int.MAX_VALUE)) {
                    cameFrom[next] = current.point
                    gScore[next] = tentativeG
                    pq.add(Node(next, tentativeG, tentativeG + next.manhattan(goal)))
                }
            }
        }
        return reconstruct(start, goal, cameFrom)
    }

    private fun reconstruct(
        start: GridPoint,
        goal: GridPoint,
        cameFrom: Map<GridPoint, GridPoint>
    ): List<GridPoint> {
        if (goal !in cameFrom) return emptyList()
        val path = mutableListOf<GridPoint>()
        var cur = goal
        while (cur != start) {
            path.add(cur)
            cur = cameFrom[cur] ?: return emptyList()
        }
        path.reverse()
        return path
    }

    private fun floodFillCount(
        start: GridPoint,
        blocked: Set<GridPoint>,
        w: Int,
        h: Int
    ): Int {
        if (start.x !in 0 until w || start.y !in 0 until h || start in blocked) return 0
        val visited = HashSet<GridPoint>()
        val queue = ArrayDeque<GridPoint>()
        visited.add(start)
        queue.add(start)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (dir in GridDir.entries) {
                val next = cur + dir
                if (next.x !in 0 until w || next.y !in 0 until h) continue
                if (next in blocked || next in visited) continue
                visited.add(next)
                queue.add(next)
            }
        }
        return visited.size
    }
}
