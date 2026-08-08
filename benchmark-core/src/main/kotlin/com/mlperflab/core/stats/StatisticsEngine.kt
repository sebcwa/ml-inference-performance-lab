package com.mlperflab.core.stats

import com.mlperflab.core.model.LatencyStats
import com.mlperflab.core.model.ThroughputMetrics
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Stateless statistics engine.
 *
 * Percentile method: "nearest rank" (ceil-based ordinal rank).
 *
 * Given N sorted samples, the value at percentile P is:
 *   index = ceil(P / 100.0 * N) - 1   (0-based)
 *
 * This is the method used by numpy.percentile with interpolation='lower'
 * and is consistent with common performance-engineering tooling.
 *
 * All input latency values are expected in milliseconds.
 */
object StatisticsEngine {

    /**
     * Compute a single percentile from an unsorted sample list.
     *
     * @param samples  Raw latency samples in any order (must be non-empty).
     * @param percentile  Value in [0.0, 100.0].
     */
    fun percentile(samples: List<Double>, percentile: Double): Double {
        require(samples.isNotEmpty()) { "Cannot compute percentile of empty sample list." }
        require(percentile in 0.0..100.0) { "Percentile must be in [0, 100], got $percentile." }

        val sorted = samples.sorted()
        return percentileFromSorted(sorted, percentile)
    }

    /**
     * Compute a percentile from an already-sorted list.
     * Avoids re-sorting when computing multiple percentiles from the same data.
     */
    fun percentileFromSorted(sorted: List<Double>, percentile: Double): Double {
        require(sorted.isNotEmpty()) { "Cannot compute percentile of empty sample list." }
        if (sorted.size == 1) return sorted[0]

        val rank = (percentile / 100.0 * sorted.size).let { rawRank ->
            // Nearest-rank: use ceiling, then clamp to valid indices.
            val idx = Math.ceil(rawRank).toInt() - 1
            idx.coerceIn(0, sorted.size - 1)
        }
        return sorted[rank]
    }

    /** Arithmetic mean. Returns 0.0 for empty lists. */
    fun mean(samples: List<Double>): Double {
        if (samples.isEmpty()) return 0.0
        return samples.sum() / samples.size
    }

    /**
     * Population standard deviation.
     * Uses the population formula (divide by N) rather than sample (N-1) because
     * we consider the measured iterations to be the complete population of interest,
     * not a sample from a larger distribution.
     */
    fun standardDeviation(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        val m = mean(samples)
        val variance = samples.sumOf { (it - m).pow(2) } / samples.size
        return sqrt(variance)
    }

    /**
     * Compute the full [LatencyStats] for a list of raw latency measurements.
     *
     * @param samples  Individual inference durations in milliseconds.
     */
    fun computeLatencyStats(samples: List<Double>): LatencyStats {
        require(samples.isNotEmpty()) { "Cannot compute stats for empty sample list." }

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
     * Calculate throughput from iteration count and total elapsed duration.
     *
     * @param measuredIterations       Number of completed inference iterations.
     * @param totalMeasuredDurationMs  Wall-clock time covering those iterations (>= 0).
     *                                 If 0 (e.g. in test environments), throughput is
     *                                 reported as 0 rather than infinite.
     */
    fun computeThroughput(
        measuredIterations: Int,
        totalMeasuredDurationMs: Long,
    ): ThroughputMetrics {
        require(measuredIterations > 0) { "measuredIterations must be > 0." }
        require(totalMeasuredDurationMs >= 0) { "totalMeasuredDurationMs must be >= 0." }

        val ips = if (totalMeasuredDurationMs == 0L) {
            0.0  // Cannot compute IPS without elapsed time; caller should use latency sum
        } else {
            measuredIterations.toDouble() / (totalMeasuredDurationMs / 1000.0)
        }
        return ThroughputMetrics(
            inferencesPerSecond = ips,
            measuredIterations = measuredIterations,
            totalMeasuredDurationMs = totalMeasuredDurationMs,
        )
    }
}
