package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/** Sustained throughput derived from measured iteration count and elapsed time. */
@Serializable
data class ThroughputMetrics(
    /** Completed inferences per second during the measured window. */
    val inferencesPerSecond: Double,

    val measuredIterations: Int,

    /** Total wall-clock time spent executing measured iterations (ms). */
    val totalMeasuredDurationMs: Long,
)
