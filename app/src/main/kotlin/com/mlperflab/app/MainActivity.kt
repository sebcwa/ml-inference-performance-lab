package com.mlperflab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mlperflab.app.navigation.AppScreen
import com.mlperflab.app.ui.screen.*
import com.mlperflab.app.ui.theme.MLPerfLabTheme
import com.mlperflab.app.ui.viewmodel.BenchmarkViewModel
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig

class MainActivity : ComponentActivity() {

    private val viewModel: BenchmarkViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MLPerfLabTheme {
                MLPerfLabApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MLPerfLabApp(viewModel: BenchmarkViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Setup) }

    // Navigate to running screen when benchmark starts
    LaunchedEffect(uiState.runState.isRunning) {
        if (uiState.runState.isRunning) {
            currentScreen = AppScreen.Running
        }
    }

    // Navigate to results when done
    LaunchedEffect(uiState.latestResult) {
        if (uiState.latestResult != null && !uiState.runState.isRunning) {
            currentScreen = AppScreen.Results
        }
    }

    // Navigate to comparison when comparison results available
    LaunchedEffect(uiState.comparisonResults) {
        if (uiState.comparisonResults.isNotEmpty() && !uiState.runState.isRunning) {
            currentScreen = AppScreen.Comparison
        }
    }

    val bottomNavItems = listOf(
        AppScreen.Setup,
        AppScreen.Results,
        AppScreen.Comparison,
        AppScreen.History,
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        selected = currentScreen == screen,
                        onClick = { currentScreen = screen },
                        icon = { Icon(screen.icon, contentDescription = screen.title) },
                        label = { Text(screen.title) },
                    )
                }
            }
        },
        topBar = {
            TopAppBar(
                title = { Text(currentScreen.title) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->

        // Error snackbar
        uiState.error?.let { error ->
            LaunchedEffect(error) {
                // In a real app, show a Snackbar via SnackbarHostState
                viewModel.clearError()
            }
        }

        when (currentScreen) {
            is AppScreen.Setup -> SetupScreen(
                onStartBenchmark = { config ->
                    viewModel.updateConfig(config)
                    viewModel.startBenchmark()
                },
                onStartComparison = { config, backends ->
                    viewModel.updateConfig(config)
                    viewModel.startComparison(config, backends)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            is AppScreen.Running -> RunningScreen(
                runState = uiState.runState,
                onCancel = { viewModel.cancelBenchmark() },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            is AppScreen.Results -> {
                val result = uiState.latestResult
                if (result != null) {
                    ResultsScreen(
                        result = result,
                        onExport = { /* TODO: share intent */ },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                } else {
                    EmptyResultsPlaceholder(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    )
                }
            }

            is AppScreen.Comparison -> ComparisonScreen(
                results = uiState.comparisonResults,
                recommendation = uiState.recommendation,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            is AppScreen.History -> HistoryScreen(
                results = uiState.allResults,
                onResultSelected = { /* Navigate to result detail */ },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )

            else -> { /* no-op */ }
        }
    }
}

@Composable
private fun EmptyResultsPlaceholder(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier,
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Text(
            "No results yet. Run a benchmark on the Setup tab.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
