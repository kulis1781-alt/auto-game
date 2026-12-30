package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.ScreenshotMonitor
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.local.ArcadeDatabase
import com.example.data.model.AppTab
import com.example.data.repository.ArcadeRepository
import com.example.ui.ArcadeViewModel
import com.example.ui.screens.AlgorithmsLabScreen
import com.example.ui.screens.GameArenaScreen
import com.example.ui.screens.GamesHubScreen
import com.example.ui.screens.ScreenPilotScreen
import com.example.ui.screens.StatsScreen
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberCyanDim
import com.example.ui.theme.NeuroArcadeTheme
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val db = ArcadeDatabase.getInstance(applicationContext)
        val repository = ArcadeRepository(db.aiRunDao())

        setContent {
            NeuroArcadeTheme {
                val vm: ArcadeViewModel = viewModel(factory = ArcadeViewModel.Factory(repository))
                NeuroArcadeApp(viewModel = vm)
            }
        }
    }
}

@Composable
fun NeuroArcadeApp(viewModel: ArcadeViewModel) {
    val controls by viewModel.controls.collectAsStateWithLifecycle()
    val snakeState by viewModel.snakeState.collectAsStateWithLifecycle()
    val mazeState by viewModel.mazeState.collectAsStateWithLifecycle()
    val game2048State by viewModel.game2048State.collectAsStateWithLifecycle()
    val minesweeperState by viewModel.minesweeperState.collectAsStateWithLifecycle()
    val breakoutState by viewModel.breakoutState.collectAsStateWithLifecycle()
    val runs by viewModel.runHistory.collectAsStateWithLifecycle()
    val bestStats by viewModel.bestStatsByGame.collectAsStateWithLifecycle()

    val activeGame = controls.activeGame
    if (activeGame != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            GameArenaScreen(
                game = activeGame,
                controls = controls,
                bestStats = bestStats[activeGame.id],
                snakeState = snakeState,
                mazeState = mazeState,
                game2048State = game2048State,
                minesweeperState = minesweeperState,
                breakoutState = breakoutState,
                onBack = { viewModel.closeGame() },
                onToggleRunning = { viewModel.toggleRunning() },
                onStepOnce = { viewModel.stepOnce() },
                onReset = { viewModel.resetCurrentGame() },
                onToggleAutoPlay = { viewModel.toggleAutoPlay() },
                onToggleThoughts = { viewModel.toggleShowThoughts() },
                onSelectBrain = { viewModel.selectBrain(it) },
                onSelectSpeed = { viewModel.selectSpeed(it) },
                onManualDir = { viewModel.submitManualDirection(it) },
                onManualPaddle = { viewModel.updateManualPaddle(it) },
                onToggleMazeWall = { viewModel.toggleMazeWall(it) },
                onToggleMazeLoops = { viewModel.toggleMazeLoops() },
                onMinesweeperTap = { x, y, longPress -> viewModel.onMinesweeperCellTap(x, y, longPress) }
            )
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                NavigationRail(
                    containerColor = ObsidianSurface,
                    contentColor = TextPrimary
                ) {
                    AppTab.entries.forEach { tab ->
                        val selected = controls.activeTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { viewModel.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = CyberCyan,
                                selectedTextColor = CyberCyan,
                                indicatorColor = CyberCyanDim,
                                unselectedIconColor = TextMuted,
                                unselectedTextColor = TextMuted
                            ),
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    TabContent(
                        activeTab = controls.activeTab,
                        bestStats = bestStats,
                        runs = runs,
                        onOpenGame = { viewModel.openGame(it) },
                        onLaunchBrain = { game, brain -> viewModel.openGame(game, brain) },
                        onClearHistory = { viewModel.clearHistory() }
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = ObsidianBg,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = controls.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CyberCyan,
                                    selectedTextColor = CyberCyan,
                                    indicatorColor = CyberCyanDim,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    TabContent(
                        activeTab = controls.activeTab,
                        bestStats = bestStats,
                        runs = runs,
                        onOpenGame = { viewModel.openGame(it) },
                        onLaunchBrain = { game, brain -> viewModel.openGame(game, brain) },
                        onClearHistory = { viewModel.clearHistory() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    activeTab: AppTab,
    bestStats: Map<String, com.example.ui.GameBestStats>,
    runs: List<com.example.data.local.AiRunEntity>,
    onOpenGame: (com.example.data.model.GameType) -> Unit,
    onLaunchBrain: (com.example.data.model.GameType, com.example.data.model.AiBrain) -> Unit,
    onClearHistory: () -> Unit
) {
    when (activeTab) {
        AppTab.SCREEN_AI -> ScreenPilotScreen()
        AppTab.GAMES -> GamesHubScreen(
            bestStats = bestStats,
            totalRuns = runs.size,
            onOpenGame = onOpenGame
        )
        AppTab.STATS -> StatsScreen(
            runs = runs,
            bestStats = bestStats,
            onClearHistory = onClearHistory
        )
        AppTab.LAB -> AlgorithmsLabScreen(
            onLaunchBrain = onLaunchBrain
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean) = when (tab) {
    AppTab.SCREEN_AI -> if (selected) Icons.Filled.ScreenshotMonitor else Icons.Outlined.ScreenshotMonitor
    AppTab.GAMES -> if (selected) Icons.Filled.SportsEsports else Icons.Outlined.SportsEsports
    AppTab.STATS -> if (selected) Icons.Filled.BarChart else Icons.Outlined.BarChart
    AppTab.LAB -> if (selected) Icons.Filled.Psychology else Icons.Outlined.Psychology
}
