package com.mlperflab.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.component.ThermalStatusBadge
import com.mlperflab.app.ui.viewmodel.BenchmarkRunState
import com.mlperflab.core.engine.BenchmarkProgress
import com.mlperflab.core.model.ThermalStatus

/**
 * Running benchmark screen.
 *
 * Displays live progress without triggering excessive recompositions inside
 * inference loops. The UI updates only when [BenchmarkRunState] flows produce
 * new values, not per-millisecond.
 *
 * Avoids showing sub-ms latency updates that could distort rendering timing;
 * instead shows a rolling recent average.
 */
@Composable
fun RunningScreen(
    runState: BenchmarkRunState,
    currentThermalStatus: ThermalStatus = ThermalStatus.UNKNOWN,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Text(
            text = "Benchmark Running",
            style = MaterialTheme.typography.headlineMedium,
        )

        // Backend and thermal row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            runState.currentBackend?.let { backend ->
                Text(
                    text = backend.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            ThermalStatusBadge(status = currentThermalStatus)
        }

        // Progress
        val progressText = when {
            runState.totalIterations > 0 ->
                "Iteration ${runState.currentIteration} / ${runState.totalIterations}"
            else -> "Warmup in progress…"
        }

        Text(
            text = progressText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val progress = if (runState.totalIterations > 0)
            runState.currentIteration.toFloat() / runState.totalIterations
        else 0f

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
        )

        // Elapsed time
        val elapsedStr = formatElapsed(runState.elapsedMs)
        Text(
            text = "Elapsed: $elapsedStr",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace,
        )

        // Rolling latency
        runState.rollingLatencyMs?.let { latency ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Last inference",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "%.3f ms".format(latency),
                        style = MaterialTheme.typography.headlineLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error,
            ),
        ) {
            Icon(Icons.Default.Stop, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Cancel")
        }
    }
}

private fun formatElapsed(ms: Long): String {
    val seconds = ms / 1000
    val minutes = seconds / 60
    val remainingSeconds = seconds % 60
    return if (minutes > 0) "${minutes}m ${remainingSeconds}s" else "${remainingSeconds}s"
}
