package com.mlperflab.core.stats

import com.mlperflab.core.model.LatencyStats
import com.mlperflab.core.model.ThroughputMetrics
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Stateless statistics engine for benchmark result computation.
 *
 * **Percentile method — nearest rank (ceiling-based ordinal):**
 *
 * Given N sorted samples and percentile P in [0, 100]:
 * ```
 *   index = ceil(P / 100.0 * N) - 1   (0-based, clamped to [0, N-1])
 * ```
 * This always returns an observed sample value, never an interpolated one.
 * It is not equivalent to NumPy default (method='linear', which interpolates)
 * or method='lower' (which uses floor-based rank). The definition is
 * self-contained and verified by StatisticsEngineTest.
 *
 * **Throughput:**
 * IPS is computed from the sum of backend-reported per-inference durations,
 * which measure inference kernel time via System.nanoTime(). This excludes
 * inter-iteration overhead. See computeThroughput.
 */
object StatisticsEngine {

    /**
     * Returns the percentile value from an unsorted sample list.
     *
     * @param samples non-empty; values in milliseconds
     * @param percentile in [0.0, 100.0]
     */
    fun percentile(samples: List<Double>, percentile: Double): Double {
        require(samples.isNotEmpty()) { "Sample list is empty." }
        require(percentile in 0.0..100.0) { "Percentile must be in [0, 100], got $percentile." }
        return percentileFromSorted(samples.sorted(), percentile)
    }

    /**
     * Returns the percentile from an already-sorted list.
     * Avoids re-sorting when computing multiple percentiles from the same data.
     */
    fun percentileFromSorted(sorted: List<Double>, percentile: Double): Double {
        require(sorted.isNotEmpty()) { "Sample list is empty." }
        if (sorted.size == 1) return sorted[0]
        // Nearest-rank: ceiling of fractional rank, mapped to 0-based index.
        val idx = (Math.ceil(percentile / 100.0 * sorted.size).toInt() - 1)
            .coerceIn(0, sorted.size - 1)
        return sorted[idx]
    }

    /** Arithmetic mean. Returns 0.0 for an empty list. */
    fun mean(samples: List<Double>): Double {
        if (samples.isEmpty()) return 0.0
        return samples.sum() / samples.size
    }

    /**
     * Population standard deviation (divides by N, not N-1).
     *
     * The measured iterations are the complete population of interest, not
     * a sample drawn from a larger distribution, so N is the correct divisor.
     */
    fun standardDeviation(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        val m = mean(samples)
        val variance = samples.sumOf { (it - m).pow(2) } / samples.size
        return sqrt(variance)
    }

    /** Computes full LatencyStats from raw per-inference durations in milliseconds. */
    fun computeLatencyStats(samples: List<Double>): LatencyStats {
        require(samples.isNotEmpty()) { "Sample list is empty." }

        val sorted = samples.sorted()
        val p50 = percentileFromSorted(sorted, 50.0)
        val p90 = percentileFromSorted(sorted, 90.0)
        val p95 = percentileFromSorted(sorted, 95.0)
        val p99 = percentileFromSorted(sorted, 99.0)
        val avg = mean(samples)
        val stddev = standardDeviation(samples)
        val cov = if (avg > 0.0) stddev / avg else 0.0
        val p99ToP50 = if (p50 > 0.0) p99 / p50 else 0.0

        return LatencyStats(
            samples = samples,
            minMs = sorted.first(),
            maxMs = sorted.last(),
            meanMs = avg,
            medianMs = p50,
            p50Ms = p50,
            p90Ms = p90,
            p95Ms = p95,
            p99Ms = p99,
            standardDeviationMs = stddev,
            coefficientOfVariation = cov,
            p99ToP50Ratio = p99ToP50,
            sampleCount = samples.size,
        )
    }

    /**
     * Computes ThroughputMetrics from per-inference durations.
     *
     * IPS = iterations / sum(durations in seconds).
     *
     * The denominator is the sum of System.nanoTime()-derived per-inference
     * measurements, not wall-clock elapsed. This isolates inference kernel
     * throughput from inter-iteration overhead (callbacks, metric polling, etc.).
     * Wall-clock elapsed is passed separately and stored for context.
     *
     * @param samples per-inference durations in milliseconds (non-empty)
     * @param wallClockDurationMs wall-clock elapsed; may be 0 in unit tests
     */
    fun computeThroughput(
        samples: List<Double>,
        wallClockDurationMs: Long = 0L,
    ): ThroughputMetrics {
        require(samples.isNotEmpty()) { "Sample list is empty." }
        val totalInferenceMs = samples.sum()
        val ips = if (totalInferenceMs > 0.0) samples.size / (totalInferenceMs / 1000.0) else 0.0
        return ThroughputMetrics(
            inferencesPerSecond = ips,
            measuredIterations = samples.size,
            totalInferenceDurationMs = totalInferenceMs.toLong(),
            wallClockDurationMs = wallClockDurationMs,
        )
    }
}
