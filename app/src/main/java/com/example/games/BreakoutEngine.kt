package com.example.games

import com.example.data.model.AiBrain
import kotlin.math.abs
import kotlin.random.Random

data class Brick(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val colorIndex: Int,
    val alive: Boolean = true
)

data class BallTrailPoint(val x: Float, val y: Float)

data class BreakoutUiState(
    val ballX: Float = 0.5f,
    val ballY: Float = 0.72f,
    val ballVx: Float = 0.42f,
    val ballVy: Float = -0.62f,
    val ballRadius: Float = 0.022f,
    val paddleX: Float = 0.5f,
    val paddleWidth: Float = 0.22f,
    val paddleY: Float = 0.90f,
    val bricks: List<Brick> = emptyList(),
    val predictedPath: List<BallTrailPoint> = emptyList(),
    val targetPaddleX: Float = 0.5f,
    val score: Int = 0,
    val bricksLeft: Int = 0,
    val totalBricks: Int = 0,
    val steps: Int = 0,
    val isWon: Boolean = false,
    val isGameOver: Boolean = false,
    val aiThought: String = "Калибровка прогноза..."
)

object BreakoutEngine {
    private const val COLS = 7
    private const val ROWS = 5

    fun newGame(rng: Random = Random.Default): BreakoutUiState {
        val marginX = 0.04f
        val gap = 0.015f
        val usableW = 1f - marginX * 2f
        val brickW = (usableW - gap * (COLS - 1)) / COLS
        val brickH = 0.048f
        val startY = 0.09f

        val bricks = mutableListOf<Brick>()
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                bricks.add(
                    Brick(
                        x = marginX + c * (brickW + gap),
                        y = startY + r * (brickH + gap),
                        w = brickW,
                        h = brickH,
                        colorIndex = r
                    )
                )
            }
        }
        val vx = if (rng.nextBoolean()) 0.44f else -0.44f
        return BreakoutUiState(
            ballX = 0.5f,
            ballY = 0.74f,
            ballVx = vx,
            ballVy = -0.64f,
            paddleX = 0.5f,
            bricks = bricks,
            bricksLeft = bricks.size,
            totalBricks = bricks.size,
            aiThought = "Запуск: ${bricks.size} блоков на поле"
        )
    }

    fun step(
        state: BreakoutUiState,
        dt: Float,
        brain: AiBrain,
        autoPlay: Boolean,
        manualTargetX: Float?
    ): BreakoutUiState {
        if (state.isGameOver || state.isWon) return state

        val clampedDt = dt.coerceIn(0.004f, 0.035f)
        var bx = state.ballX + state.ballVx * clampedDt
        var by = state.ballY + state.ballVy * clampedDt
        var vx = state.ballVx
        var vy = state.ballVy
        val r = state.ballRadius

        // Wall bounces
        if (bx - r < 0f) {
            bx = r
            vx = abs(vx)
        } else if (bx + r > 1f) {
            bx = 1f - r
            vx = -abs(vx)
        }
        if (by - r < 0f) {
            by = r
            vy = abs(vy)
        }

        // Brick collisions
        var score = state.score
        var bricks = state.bricks
        var hitBrick = false
        for (i in bricks.indices) {
            val br = bricks[i]
            if (!br.alive) continue
            val closestX = bx.coerceIn(br.x, br.x + br.w)
            val closestY = by.coerceIn(br.y, br.y + br.h)
            val dx = bx - closestX
            val dy = by - closestY
            if (dx * dx + dy * dy <= r * r) {
                val copy = bricks.toMutableList()
                copy[i] = br.copy(alive = false)
                bricks = copy
                score += 1
                hitBrick = true
                if (abs(dx) > abs(dy)) {
                    vx = -vx
                } else {
                    vy = -vy
                }
                break
            }
        }

        // Prediction & paddle AI
        val prediction = predictLanding(bx, by, vx, vy, r, state.paddleY - 0.015f)
        val halfPaddle = state.paddleWidth / 2f
        val desiredX: Float
        val thought: String

        if (autoPlay) {
            if (brain == AiBrain.PREDICTIVE) {
                // Aim slightly off-center toward a remaining brick to avoid infinite loops
                val targetBrick = bricks.firstOrNull { it.alive }
                val aimBias = if (targetBrick != null && vy > 0f) {
                    val brickCenter = targetBrick.x + targetBrick.w / 2f
                    val desiredOffset = ((prediction.landingX - brickCenter) * 0.14f)
                        .coerceIn(-halfPaddle * 0.55f, halfPaddle * 0.55f)
                    desiredOffset
                } else 0f
                desiredX = (prediction.landingX + aimBias).coerceIn(halfPaddle, 1f - halfPaddle)
                thought = if (vy > 0f) {
                    "Прогноз удара: x=${"%.2f".format(prediction.landingX)}, блоков: ${bricks.count { it.alive }}"
                } else {
                    "Мяч вверх — держу позицию для следующего отскока"
                }
            } else {
                desiredX = bx.coerceIn(halfPaddle, 1f - halfPaddle)
                thought = "Слежение: еду за координатой мяча x=${"%.2f".format(bx)}"
            }
        } else {
            desiredX = (manualTargetX ?: state.paddleX).coerceIn(halfPaddle, 1f - halfPaddle)
            thought = "Ручное управление ракеткой"
        }

        val paddleSpeed = if (brain == AiBrain.PREDICTIVE || !autoPlay) 2.2f else 1.15f
        val diff = desiredX - state.paddleX
        val maxDelta = paddleSpeed * clampedDt
        val nextPaddleX = state.paddleX + diff.coerceIn(-maxDelta, maxDelta)

        // Paddle collision
        val paddleTop = state.paddleY - 0.015f
        if (vy > 0f && by + r >= paddleTop && by - r <= paddleTop + 0.03f) {
            if (bx >= nextPaddleX - halfPaddle - r && bx <= nextPaddleX + halfPaddle + r) {
                by = paddleTop - r
                val relHit = ((bx - nextPaddleX) / halfPaddle).coerceIn(-0.95f, 0.95f)
                val speed = kotlin.math.sqrt(vx * vx + vy * vy).coerceIn(0.75f, 1.18f)
                vx = relHit * speed * 0.78f
                if (abs(vx) < 0.14f) vx = if (relHit >= 0f) 0.18f else -0.18f
                val vySq = (speed * speed - vx * vx).coerceAtLeast(0.25f)
                vy = -kotlin.math.sqrt(vySq)
            }
        }

        val leftCount = bricks.count { it.alive }
        val won = leftCount == 0
        val lost = by - r > 1.02f

        return state.copy(
            ballX = bx,
            ballY = by,
            ballVx = vx,
            ballVy = vy,
            paddleX = nextPaddleX,
            bricks = bricks,
            predictedPath = prediction.points,
            targetPaddleX = desiredX,
            score = score,
            bricksLeft = leftCount,
            steps = state.steps + if (hitBrick) 1 else 0,
            isWon = won,
            isGameOver = lost,
            aiThought = when {
                won -> "Победа! Все ${state.totalBricks} блоков разбиты!"
                lost -> "Мяч упущен! Разбито $score/${state.totalBricks}"
                else -> thought
            }
        )
    }

    private data class PredictionResult(
        val landingX: Float,
        val points: List<BallTrailPoint>
    )

    private fun predictLanding(
        startX: Float,
        startY: Float,
        startVx: Float,
        startVy: Float,
        r: Float,
        targetY: Float
    ): PredictionResult {
        val pts = mutableListOf(BallTrailPoint(startX, startY))
        if (startVy <= 0.001f) {
            // Simulate top bounce first to show preview upward line
            val tTop = (startY - r) / abs(startVy)
            val tx = reflectX(startX + startVx * tTop, r)
            pts.add(BallTrailPoint(tx, r))
            return PredictionResult(startX.coerceIn(0.15f, 0.85f), pts)
        }

        var x = startX
        var y = startY
        var vx = startVx
        var vy = startVy
        var guard = 0
        while (y < targetY && guard < 12) {
            guard++
            val tWallX = if (vx > 0f) (1f - r - x) / vx else if (vx < 0f) (r - x) / vx else Float.MAX_VALUE
            val tBottom = (targetY - y) / vy
            if (tBottom <= tWallX) {
                x += vx * tBottom
                y = targetY
                pts.add(BallTrailPoint(x.coerceIn(r, 1f - r), y))
                break
            } else {
                x += vx * tWallX
                y += vy * tWallX
                vx = -vx
                pts.add(BallTrailPoint(x.coerceIn(r, 1f - r), y))
            }
        }
        return PredictionResult(x.coerceIn(r, 1f - r), pts)
    }

    private fun reflectX(raw: Float, r: Float): Float {
        val min = r
        val max = 1f - r
        val span = max - min
        var v = (raw - min) % (2f * span)
        if (v < 0f) v += 2f * span
        return if (v <= span) min + v else max - (v - span)
    }
}
