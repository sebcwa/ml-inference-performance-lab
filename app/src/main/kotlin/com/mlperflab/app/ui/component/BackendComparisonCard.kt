package com.mlperflab.app.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.theme.*
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkResult

/** Color associated with each backend type in charts and UI. */
fun BackendType.color(): Color = when (this) {
    BackendType.CPU -> CpuColor
    BackendType.GPU -> GpuColor
    BackendType.NNAPI -> NnapiColor
    BackendType.FAKE -> Color.Gray
}

/**
 * Side-by-side backend comparison card showing key metrics for one backend.
 * Used in the comparison screen.
 */
@Composable
fun BackendResultCard(
    result: BenchmarkResult,
    isWinner: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val accentColor = result.backendType.color()

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = if (isWinner)
                MaterialTheme.colorScheme.surface
            else
                MaterialTheme.colorScheme.surfaceVariant,
        ),
        border = if (isWinner) CardDefaults.outlinedCardBorder().copy(
            width = 2.dp,
        ) else null,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Backend name header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = result.backendType.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor,
                )
                if (isWinner) {
                    Spacer(modifier = Modifier.weight(1f))
                    Badge(containerColor = accentColor) {
                        Text("BEST", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Key metrics
            MetricRow("P50", "%.2f ms".format(result.latencyStats.p50Ms))
            MetricRow("P95", "%.2f ms".format(result.latencyStats.p95Ms))
            MetricRow("P99", "%.2f ms".format(result.latencyStats.p99Ms))
            MetricRow("Throughput", "%.1f inf/s".format(result.throughput.inferencesPerSecond))

            val initMs = result.modelLoadMs + (result.delegateInitMs ?: 0L)
            MetricRow("Init cost", "${initMs}ms")

            result.latencyStats.coefficientOfVariation.let { cov ->
                MetricRow("Stability (CoV)", "%.3f".format(cov))
            }

            result.sustainedPerformance?.degradationPercent?.let { deg ->
                MetricRow(
                    "Degradation",
                    if (deg > 0) "+%.1f%%".format(deg) else "%.1f%%".format(deg),
                    valueColor = if (deg > 20) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = valueColor,
            fontFamily = FontFamily.Monospace,
        )
    }
}
