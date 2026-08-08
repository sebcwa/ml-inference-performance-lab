package com.mlperflab.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector

sealed class AppScreen(val route: String, val title: String, val icon: ImageVector) {
    object Setup : AppScreen("setup", "Setup", Icons.Default.Settings)
    object Running : AppScreen("running", "Running", Icons.Default.PlayArrow)
    object Results : AppScreen("results", "Results", Icons.Default.Analytics)
    object Comparison : AppScreen("comparison", "Compare", Icons.Default.Compare)
    object History : AppScreen("history", "History", Icons.Default.History)
}
