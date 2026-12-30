package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.PlasmaMagenta
import com.example.ui.theme.SolarAmber

enum class GameType(
    val id: String,
    val title: String,
    val subtitle: String,
    val shortDesc: String,
    val accent: Color,
    val defaultBrains: List<AiBrain>,
    val scoreUnit: String
) {
    SNAKE(
        id = "snake",
        title = "Змейка ИИ",
        subtitle = "A* + безопасность хвоста",
        shortDesc = "Поиск пути до яблока с проверкой выхода к хвосту, чтобы не загнать себя в тупик.",
        accent = NeonEmerald,
        defaultBrains = listOf(AiBrain.A_STAR_SAFE, AiBrain.BFS, AiBrain.GREEDY),
        scoreUnit = "очк."
    ),
    MAZE(
        id = "maze",
        title = "Лабиринт ИИ",
        subtitle = "Сравнение волн A*, BFS и DFS",
        shortDesc = "Визуализация поиска кратчайшего пути сквозь случайный лабиринт в реальном времени.",
        accent = CyberCyan,
        defaultBrains = listOf(AiBrain.A_STAR, AiBrain.BFS, AiBrain.DFS),
        scoreUnit = "шаг."
    ),
    GAME_2048(
        id = "2048",
        title = "2048 ИИ",
        subtitle = "Дерево решений Expectimax",
        shortDesc = "Прогнозирование ходов на глубину с весами угловой змейки и оценкой каждого направления.",
        accent = SolarAmber,
        defaultBrains = listOf(AiBrain.EXPECTIMAX, AiBrain.HEURISTIC, AiBrain.RANDOM),
        scoreUnit = "очк."
    ),
    MINESWEEPER(
        id = "minesweeper",
        title = "Сапёр ИИ",
        subtitle = "Логика и расчёт вероятностей",
        shortDesc = "Вывод безопасных клеток по уравнениям соседей и минимальный риск при тупике.",
        accent = PlasmaMagenta,
        defaultBrains = listOf(AiBrain.LOGIC_PROB, AiBrain.LOGIC_BASIC),
        scoreUnit = "%"
    ),
    BREAKOUT(
        id = "breakout",
        title = "Арканоид ИИ",
        subtitle = "Прогноз траектории отскока",
        shortDesc = "Физическая симуляция отскоков от стен, чтобы заранее перехватить мяч в нужной точке.",
        accent = ElectricViolet,
        defaultBrains = listOf(AiBrain.PREDICTIVE, AiBrain.TRACKER),
        scoreUnit = "бл."
    )
}

enum class AiBrain(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String,
    val speedRating: Float,
    val smartRating: Float
) {
    A_STAR_SAFE(
        id = "astar_safe",
        label = "A* + Хвост",
        shortLabel = "A* Safe",
        description = "Строит кратчайший путь A* к еде, затем проверяет достижимость хвоста. Если путь опасен — следует за хвостом или уходит в наибольшую свободную зону.",
        speedRating = 0.85f,
        smartRating = 0.98f
    ),
    A_STAR(
        id = "astar",
        label = "A* Поиск",
        shortLabel = "A*",
        description = "Комбинирует пройденное расстояние и манхэттенскую эвристику до цели, исследуя минимум лишних клеток.",
        speedRating = 0.95f,
        smartRating = 0.96f
    ),
    BFS(
        id = "bfs",
        label = "BFS Волна",
        shortLabel = "BFS",
        description = "Поиск в ширину равномерно расширяет волну во все стороны. Гарантирует кратчайший путь без учёта направления цели.",
        speedRating = 0.72f,
        smartRating = 0.88f
    ),
    DFS(
        id = "dfs",
        label = "DFS Коридор",
        shortLabel = "DFS",
        description = "Поиск в глубину уходит максимально далеко по одному коридору и откатывается только из тупиков. Путь часто не оптимален.",
        speedRating = 0.90f,
        smartRating = 0.45f
    ),
    GREEDY(
        id = "greedy",
        label = "Жадный",
        shortLabel = "Greedy",
        description = "Всегда выбирает соседнюю клетку, которая ближе к яблоку по прямой. Быстро, но легко попадает в петлю собственного тела.",
        speedRating = 1.0f,
        smartRating = 0.40f
    ),
    EXPECTIMAX(
        id = "expectimax",
        label = "Expectimax",
        shortLabel = "Expectimax",
        description = "Оценивает возможные ходы и случайное появление плиток 2 и 4, удерживая максимум в углу и строя монотонную цепочку.",
        speedRating = 0.65f,
        smartRating = 0.96f
    ),
    HEURISTIC(
        id = "heuristic",
        label = "Эвристика",
        shortLabel = "Heuristic",
        description = "Оценивает состояние доски на один ход вперёд по числу пустых клеток, плавности рядов и бонусу угла.",
        speedRating = 0.92f,
        smartRating = 0.74f
    ),
    RANDOM(
        id = "random",
        label = "Случайный",
        shortLabel = "Random",
        description = "Выбирает случайный допустимый ход. Полезен как базовый ориентир для сравнения с умными алгоритмами.",
        speedRating = 1.0f,
        smartRating = 0.15f
    ),
    LOGIC_PROB(
        id = "logic_prob",
        label = "Логика + Риск",
        shortLabel = "Logic+",
        description = "Решает ограничения одиночных клеток и подмножеств соседних чисел; при отсутствии точного хода выбирает клетку с минимальной оценкой риска.",
        speedRating = 0.80f,
        smartRating = 0.95f
    ),
    LOGIC_BASIC(
        id = "logic_basic",
        label = "Базовая логика",
        shortLabel = "Basic",
        description = "Использует только простые правила: если все закрытые соседи — мины, ставит флаг; если лимит мин закрыт, открывает остальных.",
        speedRating = 0.96f,
        smartRating = 0.62f
    ),
    PREDICTIVE(
        id = "predictive",
        label = "Прогноз отскока",
        shortLabel = "Predict",
        description = "Рассчитывает точные отражения мяча от стен до линии ракетки и смещает точку удара так, чтобы целиться в оставшиеся блоки.",
        speedRating = 0.95f,
        smartRating = 0.97f
    ),
    TRACKER(
        id = "tracker",
        label = "Слежение",
        shortLabel = "Track",
        description = "Простое реактивное следование ракетки за текущей координатой X мяча без учёта углов отскока.",
        speedRating = 1.0f,
        smartRating = 0.64f
    )
}

enum class SpeedPreset(val label: String, val multiplier: Float, val stepDelayMs: Long) {
    SLOW("0.5×", 0.5f, 320L),
    NORMAL("1×", 1.0f, 150L),
    FAST("2×", 2.0f, 70L),
    TURBO("4×", 4.0f, 28L),
    MAX("MAX", 8.0f, 10L)
}

enum class AppTab(val label: String) {
    SCREEN_AI("Экран ИИ"),
    GAMES("Аркада"),
    STATS("Статистика"),
    LAB("Модели")
}
