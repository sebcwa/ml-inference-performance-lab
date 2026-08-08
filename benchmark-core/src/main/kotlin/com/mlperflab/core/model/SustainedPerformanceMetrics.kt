package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Metrics capturing how inference performance changes over a sustained run.
 *
 * Performance is compared between an initial measurement window and a final
 * measurement window to detect thermal throttling and CPU frequency scaling
 * effects on latency.
 */
@Serializable
data class SustainedPerformanceMetrics(
    /** Number of iterations in each measurement window. */
    val windowSizeIterations: Int,

    /** P50 latency of the first [windowSizeIterations] measured iterations. */
    val initialWindowP50Ms: Double,

    /** P50 latency of the last [windowSizeIterations] measured iterations. */
    val finalWindowP50Ms: Double,

    /**
     * Performance degradation as a percentage:
     *   (finalP50 - initialP50) / initialP50 * 100
     *
     * Positive values indicate slowdown (throttling). Negative values indicate
     * the backend warmed up (e.g. shader compilation in early iterations).
     */
    val degradationPercent: Double,

    /**
     * Time-series of P50 latency sampled at regular iteration intervals.
     * Enables graphing of latency evolution over time.
     */
    val latencyTimeSeries: List<LatencyTimePoint>,
)

/** A single point in the latency time series. */
@Serializable
data class LatencyTimePoint(
    /** Milliseconds since benchmark start when this window was sampled. */
    val elapsedMs: Long,

    /** Iteration index of the first sample in this window. */
    val iterationIndex: Int,

    val p50Ms: Double,
    val p95Ms: Double,
)
