package com.mlperflab.core.recommendation

import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.WorkloadMode
import kotlinx.serialization.Serializable

/** Confidence level for a recommendation. */
@Serializable
enum class RecommendationConfidence {
    /** Clear winner with meaningful margin. */
    HIGH,

    /** Moderate margin; other factors may shift the decision in practice. */
    MEDIUM,

    /** Small margin; results are essentially equivalent for this workload. */
    LOW,

    /**
     * Two or more backends scored within the tie threshold.
     * The report lists both; the user should choose based on non-measured factors.
     */
    TIE,

    /** Fewer than 2 backends were benchmarked; no comparison is possible. */
    INSUFFICIENT_DATA,
}

/** A scored backend with an explanation of what drove the score. */
@Serializable
data class BackendScore(
    val backend: BackendType,
    val totalScore: Double,

    // Component scores (higher = better in each dimension)
    val latencyScore: Double,
    val tailLatencyScore: Double,
    val throughputScore: Double,
    val stabilityScore: Double,
    val thermalScore: Double,
    val initializationScore: Double,
    val memoryScore: Double,

    val scoreBreakdown: String,
)

/** A noted tradeoff between two backends. */
@Serializable
data class Tradeoff(
    val dimension: String,
    val description: String,
)

/** Full recommendation produced by [RecommendationEngine]. */
@Serializable
data class Recommendation(
    val recommendedBackend: BackendType,
    val confidence: RecommendationConfidence,
    val explanation: String,
    val tradeoffs: List<Tradeoff>,
    val scores: List<BackendScore>,
    val workloadMode: WorkloadMode,
    val alternatives: List<BackendType> = emptyList(),
)
