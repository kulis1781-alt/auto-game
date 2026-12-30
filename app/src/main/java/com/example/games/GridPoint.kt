package com.example.games

import kotlin.math.abs

data class GridPoint(val x: Int, val y: Int) {
    operator fun plus(dir: GridDir): GridPoint = GridPoint(x + dir.dx, y + dir.dy)
    fun manhattan(other: GridPoint): Int = abs(x - other.x) + abs(y - other.y)
}

enum class GridDir(val dx: Int, val dy: Int, val label: String) {
    UP(0, -1, "Вверх"),
    RIGHT(1, 0, "Вправо"),
    DOWN(0, 1, "Вниз"),
    LEFT(-1, 0, "Влево");

    fun opposite(): GridDir = when (this) {
        UP -> DOWN
        RIGHT -> LEFT
        DOWN -> UP
        LEFT -> RIGHT
    }
}
