package com.mlperflab.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.component.*
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.BenchmarkStatus

/** Displays the results of a single completed benchmark run. */
@Composable
fun ResultsScreen(
    result: BenchmarkResult,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = result.modelInfo.name,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = result.backendType.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = result.timestamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace,
                )
            }
            IconButton(onClick = onExport) {
                Icon(Icons.Default.Share, contentDescription = "Export")
            }
        }

        if (result.status != BenchmarkStatus.SUCCESS) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Text(
                    text = "Status: ${result.status}\n${result.errorMessage ?: ""}",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return
        }

        // Latency
        SectionHeader("Latency")
        LatencyStatGroup(
            p50Ms = result.latencyStats.p50Ms,
            p95Ms = result.latencyStats.p95Ms,
            p99Ms = result.latencyStats.p99Ms,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatCard(
                label = "Mean",
                value = "%.2f".format(result.latencyStats.meanMs),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Min",
                value = "%.2f".format(result.latencyStats.minMs),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Max",
                value = "%.2f".format(result.latencyStats.maxMs),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
        }

        // Stability
        SectionHeader("Stability")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatCard(
                label = "Std Dev",
                value = "%.3f".format(result.latencyStats.standardDeviationMs),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "CoV",
                value = "%.4f".format(result.latencyStats.coefficientOfVariation),
                modifier = Modifier.weight(1f),
                subtitle = "lower = more stable",
            )
            StatCard(
                label = "P99/P50",
                value = "%.2f".format(result.latencyStats.p99ToP50Ratio),
                modifier = Modifier.weight(1f),
                subtitle = "tail ratio",
            )
        }

        // Throughput
        SectionHeader("Throughput")
        StatCard(
            label = "Inferences / second",
            value = "%.1f".format(result.throughput.inferencesPerSecond),
            modifier = Modifier.fillMaxWidth(),
        )

        // Initialization
        SectionHeader("Initialization Cost")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatCard(
                label = "Model Load",
                value = result.modelLoadMs.toString(),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Delegate Init",
                value = result.delegateInitMs?.toString() ?: "N/A",
                unit = if (result.delegateInitMs != null) "ms" else "",
                modifier = Modifier.weight(1f),
            )
            StatCard(
                label = "Warmup",
                value = result.warmupDurationMs.toString(),
                unit = "ms",
                modifier = Modifier.weight(1f),
            )
        }

        // Memory
        result.memoryMetrics?.let { mem ->
            SectionHeader("Memory")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = "Native Heap",
                    value = "%.1f".format(mem.nativeHeapAllocatedBytes / 1_000_000.0),
                    unit = "MB",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Java Heap",
                    value = "%.1f".format(mem.javaHeapUsedBytes / 1_000_000.0),
                    unit = "MB",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Sustained performance
        result.sustainedPerformance?.let { sustained ->
            SectionHeader("Sustained Performance")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatCard(
                    label = "Initial P50",
                    value = "%.2f".format(sustained.initialWindowP50Ms),
                    unit = "ms",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "Final P50",
                    value = "%.2f".format(sustained.finalWindowP50Ms),
                    unit = "ms",
                    modifier = Modifier.weight(1f),
                )
                val deg = sustained.degradationPercent
                StatCard(
                    label = "Degradation",
                    value = "%.1f".format(deg),
                    unit = "%",
                    modifier = Modifier.weight(1f),
                    valueColor = if (deg > 20) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurface,
                    subtitle = if (deg > 0) "slowdown" else "improvement",
                )
            }
        }

        // Thermal
        if (result.thermalEvents.isNotEmpty()) {
            SectionHeader("Thermal Events")
            result.thermalEvents.forEach { event ->
                Text(
                    text = "+${event.elapsedMs}ms — ${event.thermalStatus}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Device
        SectionHeader("Device")
        Text(
            text = "${result.deviceInfo.manufacturer} ${result.deviceInfo.model}" +
                " · Android ${result.deviceInfo.androidVersion} (API ${result.deviceInfo.apiLevel})" +
                result.deviceInfo.socModel?.let { " · $it" }.orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}
