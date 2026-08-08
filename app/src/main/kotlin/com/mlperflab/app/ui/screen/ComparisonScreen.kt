package com.mlperflab.app.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mlperflab.app.ui.component.BackendResultCard
import com.mlperflab.app.ui.component.SectionHeader
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.recommendation.Recommendation
import com.mlperflab.core.recommendation.RecommendationConfidence

/**
 * Side-by-side backend comparison screen.
 *
 * Displays results for all benchmarked backends and highlights the winner.
 * Designed to give engineers a quick visual answer to
 * "which backend should I use for this workload?"
 */
@Composable
fun ComparisonScreen(
    results: List<BenchmarkResult>,
    recommendation: Recommendation?,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text("Backend Comparison", style = MaterialTheme.typography.headlineMedium)
        }

        // Recommendation summary card
        if (recommendation != null) {
            item {
                RecommendationSummaryCard(recommendation)
            }
        }

        // Per-backend cards
        item {
            SectionHeader("Detailed Results")
        }

        items(results.sortedByDescending { it.latencyStats.p50Ms }) { result ->
            BackendResultCard(
                result = result,
                isWinner = recommendation?.recommendedBackend == result.backendType,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Metric comparison table
        if (results.size >= 2) {
            item {
                Spacer(modifier = Modifier.height(8.dp))
                SectionHeader("Comparison Table")
                Spacer(modifier = Modifier.height(8.dp))
                MetricsComparisonTable(results)
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun RecommendationSummaryCard(recommendation: Recommendation) {
    val confidenceColor = when (recommendation.confidence) {
        RecommendationConfidence.HIGH -> MaterialTheme.colorScheme.primary
        RecommendationConfidence.MEDIUM -> MaterialTheme.colorScheme.secondary
        RecommendationConfidence.LOW -> MaterialTheme.colorScheme.tertiary
        RecommendationConfidence.TIE -> MaterialTheme.colorScheme.onSurfaceVariant
        RecommendationConfidence.INSUFFICIENT_DATA -> MaterialTheme.colorScheme.error
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Recommended: ${recommendation.recommendedBackend.displayName}",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Badge(containerColor = confidenceColor) {
                Text(
                    text = recommendation.confidence.name,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = recommendation.explanation,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )

            if (recommendation.tradeoffs.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "TRADEOFFS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                )
                recommendation.tradeoffs.forEach { tradeoff ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• ${tradeoff.dimension}: ${tradeoff.description}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricsComparisonTable(results: List<BenchmarkResult>) {
    val metrics = listOf("P50 (ms)", "P95 (ms)", "P99 (ms)", "IPS", "Init (ms)", "CoV")
    
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("Metric", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.5f))
                results.forEach { result ->
                    Text(
                        text = result.backendType.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Data rows
            metrics.forEachIndexed { i, metric ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                ) {
                    Text(metric, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.5f))
                    results.forEach { result ->
                        val value = when (i) {
                            0 -> "%.2f".format(result.latencyStats.p50Ms)
                            1 -> "%.2f".format(result.latencyStats.p95Ms)
                            2 -> "%.2f".format(result.latencyStats.p99Ms)
                            3 -> "%.1f".format(result.throughput.inferencesPerSecond)
                            4 -> "${result.modelLoadMs + (result.delegateInitMs ?: 0L)}"
                            5 -> "%.3f".format(result.latencyStats.coefficientOfVariation)
                            else -> "-"
                        }
                        Text(
                            text = value,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
