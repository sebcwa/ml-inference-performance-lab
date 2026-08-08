package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/** How a benchmark run is terminated. */
@Serializable
enum class WorkloadMode {
    /** Run exactly [BenchmarkConfig.measuredIterations] iterations. */
    FIXED_ITERATION,

    /**
     * Run continuously for [BenchmarkConfig.durationSeconds] seconds.
     * Suitable for sustained / thermal benchmarks.
     */
    SUSTAINED_DURATION,

    /**
     * A short burst run using [BenchmarkConfig.measuredIterations] iterations.
     * Semantically the same as FIXED_ITERATION but signals intent for the
     * recommendation engine: start-up cost matters more than steady-state.
     */
    BURST;

    companion object {
        fun fromString(value: String): WorkloadMode =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                ?: throw IllegalArgumentException("Unknown workload mode: '$value'")
    }
}
