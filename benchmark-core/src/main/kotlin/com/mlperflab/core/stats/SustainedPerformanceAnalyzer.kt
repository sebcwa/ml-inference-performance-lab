package com.mlperflab.core.stats

import com.mlperflab.core.model.LatencyTimePoint
import com.mlperflab.core.model.SustainedPerformanceMetrics

/**
 * Analyzes how inference latency changes over a sustained benchmark run.
 *
 * The run is divided into overlapping windows; P50 and P95 are computed for
 * each window. Degradation is defined as:
 *   (finalWindowP50 - initialWindowP50) / initialWindowP50 * 100
 *
 * A positive degradation percent indicates slowdown (expected under thermal
 * throttling or CPU frequency scaling). A negative value indicates warm-up
 * improvement (common for GPU shader compilation completing mid-run).
 */
object SustainedPerformanceAnalyzer {

    /**
     * @param samples     Ordered list of per-iteration latencies in ms.
     * @param windowSize  Number of iterations per measurement window.
     *                    Clamped to min(windowSize, samples.size / 2) if needed.
     * @param startTimeMs Epoch milliseconds at which the run started,
     *                    used to compute per-point elapsed times.
     * @param iterationStartTimesMs Per-iteration start timestamps (ms since epoch).
     *                    If null, elapsed time is estimated from cumulative latency.
     */
    fun analyze(
        samples: List<Double>,
        windowSize: Int = 20,
        startTimeMs: Long = 0L,
        iterationStartTimesMs: List<Long>? = null,
    ): SustainedPerformanceMetrics {
        require(samples.isNotEmpty()) { "Cannot analyze empty sample list." }

        val effectiveWindow = windowSize.coerceAtMost(maxOf(1, samples.size / 2))

        // Build time series by sliding the window every [stride] iterations.
        val stride = maxOf(1, effectiveWindow / 2)
        val timeSeries = mutableListOf<LatencyTimePoint>()

        var cumulativeMs = 0L
        for (i in samples.indices step stride) {
            val window = samples.subList(i, minOf(i + effectiveWindow, samples.size))
            if (window.size < 2) break

            val sorted = window.sorted()
            val windowP50 = StatisticsEngine.percentileFromSorted(sorted, 50.0)
            val windowP95 = StatisticsEngine.percentileFromSorted(sorted, 95.0)

            val elapsed = if (iterationStartTimesMs != null && i < iterationStartTimesMs.size) {
                iterationStartTimesMs[i] - startTimeMs
            } else {
                cumulativeMs
            }

            timeSeries.add(
                LatencyTimePoint(
                    elapsedMs = elapsed,
                    iterationIndex = i,
                    p50Ms = windowP50,
                    p95Ms = windowP95,
                )
            )

            cumulativeMs += window.sumOf { it.toLong() }
        }

        val initialSamples = samples.take(effectiveWindow)
        val finalSamples = samples.takeLast(effectiveWindow)

        val initialP50 = StatisticsEngine.percentile(initialSamples, 50.0)
        val finalP50 = StatisticsEngine.percentile(finalSamples, 50.0)

        val degradation = if (initialP50 > 0.0) {
            (finalP50 - initialP50) / initialP50 * 100.0
        } else {
            0.0
        }

        return SustainedPerformanceMetrics(
            windowSizeIterations = effectiveWindow,
            initialWindowP50Ms = initialP50,
            finalWindowP50Ms = finalP50,
            degradationPercent = degradation,
            latencyTimeSeries = timeSeries,
        )
    }
}
