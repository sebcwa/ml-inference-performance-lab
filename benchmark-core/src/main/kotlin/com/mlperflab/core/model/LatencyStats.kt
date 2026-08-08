package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Latency statistics computed from a series of individual inference measurements.
 *
 * Percentiles use the "nearest rank" definition (see StatisticsEngine). All
 * durations are in milliseconds.
 *
 * The [samples] list is retained in the result so downstream tooling can
 * recompute statistics with different methods or window sizes.
 */
@Serializable
data class LatencyStats(
    /** Individual measured inference durations in milliseconds, in collection order. */
    val samples: List<Double>,

    val minMs: Double,
    val maxMs: Double,
    val meanMs: Double,

    /** Alias for p50 — included separately for readability. */
    val medianMs: Double,

    val p50Ms: Double,
    val p90Ms: Double,
    val p95Ms: Double,
    val p99Ms: Double,

    val standardDeviationMs: Double,

    /**
     * Coefficient of variation: stddev / mean.
     * A dimensionless measure of latency consistency.
     * Lower is more stable.
     */
    val coefficientOfVariation: Double,

    /**
     * Tail-latency ratio: p99 / p50.
     * Values near 1.0 indicate a tight, predictable distribution.
     * Values > 3.0 indicate significant jitter.
     */
    val p99ToP50Ratio: Double,

    /** Number of samples actually measured. */
    val sampleCount: Int = samples.size,
)
