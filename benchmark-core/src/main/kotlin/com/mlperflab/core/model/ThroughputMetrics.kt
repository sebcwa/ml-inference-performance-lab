package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Throughput derived from measured iterations.
 *
 * [inferencesPerSecond] is computed from [totalInferenceDurationMs] (the sum of
 * per-inference System.nanoTime() measurements), not wall-clock elapsed. This
 * isolates inference kernel throughput from inter-iteration scheduling overhead.
 *
 * [wallClockDurationMs] is the actual elapsed time including all overhead; it may
 * be 0 when measured in unit-test environments that use virtual time.
 */
@Serializable
data class ThroughputMetrics(
    val inferencesPerSecond: Double,
    val measuredIterations: Int,

    /** Sum of per-inference durations (milliseconds). Denominator for IPS. */
    val totalInferenceDurationMs: Long,

    /** Wall-clock elapsed across the measured window (milliseconds). */
    val wallClockDurationMs: Long = 0L,
)
