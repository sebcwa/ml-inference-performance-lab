package com.mlperflab.core.recommendation

import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.WorkloadMode

/**
 * Deterministic, explainable recommendation engine.
 *
 * Given a list of benchmark results (one per backend), produces a [Recommendation]
 * explaining which backend is best for the workload and why.
 *
 * The engine never invents certainty. If results are tied, it reports that clearly.
 * If data is insufficient (< 2 backends), it reports INSUFFICIENT_DATA.
 *
 * All logic is deterministic and unit-testable using [FakeBackend]-driven results.
 */
class RecommendationEngine(
    private val scoringEngine: ScoringEngine = ScoringEngine,
) {

    /**
     * @param results   One [BenchmarkResult] per backend. Must all use the same model
     *                  and be run on the same device for results to be comparable.
     * @param workloadMode  The intended deployment workload type.
     */
    fun recommend(
        results: List<BenchmarkResult>,
        workloadMode: WorkloadMode = WorkloadMode.FIXED_ITERATION,
    ): Recommendation {
        val successfulResults = results.filter {
            it.status == com.mlperflab.core.model.BenchmarkStatus.SUCCESS &&
                it.latencyStats.sampleCount > 0
        }

        if (successfulResults.size < 2) {
            val backend = successfulResults.firstOrNull()?.backendType
                ?: results.firstOrNull()?.backendType
                ?: BackendType.CPU
            return Recommendation(
                recommendedBackend = backend,
                confidence = RecommendationConfidence.INSUFFICIENT_DATA,
                explanation = "At least two successful benchmark results are required for a meaningful " +
                    "comparison. Only ${successfulResults.size} successful result(s) available.",
                tradeoffs = emptyList(),
                scores = emptyList(),
                workloadMode = workloadMode,
            )
        }

        val weights = ScoringWeights.forWorkloadMode(workloadMode)
        val scores = scoringEngine.score(successfulResults, weights)
        val sortedScores = scores.sortedByDescending { it.totalScore }
        val topScore = sortedScores.first()

        val isTied = scoringEngine.isTied(sortedScores)
        val confidence = when {
            isTied -> RecommendationConfidence.TIE
            (topScore.totalScore - sortedScores.getOrNull(1)?.totalScore!!) > 0.10 ->
                RecommendationConfidence.HIGH
            (topScore.totalScore - sortedScores.getOrNull(1)?.totalScore!!) > 0.05 ->
                RecommendationConfidence.MEDIUM
            else -> RecommendationConfidence.LOW
        }

        val topResult = successfulResults.first { it.backendType == topScore.backend }
        val tradeoffs = buildTradeoffs(successfulResults, topResult, workloadMode)
        val explanation = buildExplanation(topResult, sortedScores, workloadMode, isTied)

        return Recommendation(
            recommendedBackend = topScore.backend,
            confidence = confidence,
            explanation = explanation,
            tradeoffs = tradeoffs,
            scores = sortedScores,
            workloadMode = workloadMode,
            alternatives = if (isTied) sortedScores.drop(1).map { it.backend } else emptyList(),
        )
    }

    private fun buildExplanation(
        winner: BenchmarkResult,
        sortedScores: List<BackendScore>,
        mode: WorkloadMode,
        isTied: Boolean,
    ): String = buildString {
        if (isTied) {
            val tiedBackends = sortedScores.map { it.backend.displayName }
            append("No clear winner for ${mode.name} workload. ")
            append("${tiedBackends.joinToString(", ")} performed within the tie threshold. ")
            append("Consider initialization cost, memory budget, or application-specific factors.")
            return@buildString
        }

        val w = winner
        append("Recommended backend: ${w.backendType.displayName}\n\n")

        append("For a ${mode.name} workload, ${w.backendType.displayName} scored highest across the ")
        append("weighted dimensions (latency, tail latency, throughput, stability")
        if (mode == WorkloadMode.SUSTAINED_DURATION) append(", thermal behavior")
        if (mode == WorkloadMode.BURST) append(", initialization cost")
        append(").\n\n")

        append("Key metrics:\n")
        append("  P50 latency:   %.2f ms\n".format(w.latencyStats.p50Ms))
        append("  P95 latency:   %.2f ms\n".format(w.latencyStats.p95Ms))
        append("  P99 latency:   %.2f ms\n".format(w.latencyStats.p99Ms))
        append("  Throughput:    %.1f inf/s\n".format(w.throughput.inferencesPerSecond))
        append("  CoV:           %.3f\n".format(w.latencyStats.coefficientOfVariation))
        if (w.sustainedPerformance != null) {
            append("  Degradation:   %.1f%%\n".format(w.sustainedPerformance.degradationPercent))
        }
        append("  Init overhead: %d ms\n".format(w.modelLoadMs + (w.delegateInitMs ?: 0L)))

        if (sortedScores.size > 1) {
            val second = sortedScores[1]
            val secondResult = null  // explanatory only
            append("\nScore margin over ${second.backend.displayName}: %.3f".format(
                sortedScores[0].totalScore - second.totalScore
            ))
        }
    }

    private fun buildTradeoffs(
        results: List<BenchmarkResult>,
        winner: BenchmarkResult,
        mode: WorkloadMode,
    ): List<Tradeoff> {
        val tradeoffs = mutableListOf<Tradeoff>()

        for (other in results) {
            if (other.backendType == winner.backendType) continue

            // Initialization cost advantage
            val winnerInit = winner.modelLoadMs + (winner.delegateInitMs ?: 0L)
            val otherInit = other.modelLoadMs + (other.delegateInitMs ?: 0L)
            if (otherInit < winnerInit * 0.8) {
                tradeoffs.add(
                    Tradeoff(
                        "Initialization",
                        "${other.backendType.displayName} initializes faster " +
                            "(${otherInit}ms vs ${winnerInit}ms). Relevant for short burst workloads.",
                    )
                )
            }

            // Tail latency tradeoff
            if (other.latencyStats.p99Ms < winner.latencyStats.p99Ms * 0.9) {
                tradeoffs.add(
                    Tradeoff(
                        "Tail latency",
                        "${other.backendType.displayName} has lower P99 " +
                            "(%.1fms vs %.1fms). Prefer it for latency-critical paths.".format(
                                other.latencyStats.p99Ms, winner.latencyStats.p99Ms
                            ),
                    )
                )
            }

            // Sustained degradation
            val winnerDeg = winner.sustainedPerformance?.degradationPercent ?: 0.0
            val otherDeg = other.sustainedPerformance?.degradationPercent ?: 0.0
            if (otherDeg < winnerDeg - 10.0) {
                tradeoffs.add(
                    Tradeoff(
                        "Thermal stability",
                        "${other.backendType.displayName} shows less sustained degradation " +
                            "(%.1f%% vs %.1f%%). Prefer it for long-running workloads.".format(
                                otherDeg, winnerDeg
                            ),
                    )
                )
            }
        }

        return tradeoffs
    }
}
