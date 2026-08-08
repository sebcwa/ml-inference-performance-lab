package com.mlperflab.core.recommendation

import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.WorkloadMode
import kotlin.math.exp

/**
 * Scoring weights applied when computing a composite backend score.
 *
 * Weights must sum to 1.0. Adjust per workload profile using
 * [ScoringWeights.forWorkloadMode].
 */
data class ScoringWeights(
    val latency: Double = 0.30,
    val tailLatency: Double = 0.25,
    val throughput: Double = 0.15,
    val stability: Double = 0.15,
    val thermalBehavior: Double = 0.05,
    val initializationCost: Double = 0.05,
    val memoryUsage: Double = 0.05,
) {
    init {
        val sum = latency + tailLatency + throughput + stability + thermalBehavior + initializationCost + memoryUsage
        require((sum - 1.0) < 0.001) {
            "ScoringWeights must sum to 1.0; got $sum"
        }
    }

    companion object {
        /** For short burst workloads, initialization cost matters more. */
        fun forWorkloadMode(mode: WorkloadMode): ScoringWeights = when (mode) {
            WorkloadMode.BURST -> ScoringWeights(
                latency = 0.30,
                tailLatency = 0.20,
                throughput = 0.10,
                stability = 0.10,
                thermalBehavior = 0.03,
                initializationCost = 0.22,
                memoryUsage = 0.05,
            )
            WorkloadMode.FIXED_ITERATION -> ScoringWeights(
                latency = 0.30,
                tailLatency = 0.25,
                throughput = 0.15,
                stability = 0.15,
                thermalBehavior = 0.05,
                initializationCost = 0.05,
                memoryUsage = 0.05,
            )
            WorkloadMode.SUSTAINED_DURATION -> ScoringWeights(
                latency = 0.20,
                tailLatency = 0.20,
                throughput = 0.15,
                stability = 0.20,
                thermalBehavior = 0.15,
                initializationCost = 0.02,
                memoryUsage = 0.08,
            )
        }
    }
}

/**
 * Deterministic scoring engine.
 *
 * Each dimension is normalized to [0, 1] across the set of backends being
 * compared. The best backend for a dimension receives score 1.0; others are
 * scored relative to it. A weighted sum produces the final composite.
 *
 * This is explicit, transparent, and fully unit-testable. There is no ML model
 * or LLM involved.
 */
object ScoringEngine {

    private const val TIE_THRESHOLD = 0.03  // 3% difference = effectively tied

    fun score(
        results: List<BenchmarkResult>,
        weights: ScoringWeights = ScoringWeights(),
    ): List<BackendScore> {
        require(results.isNotEmpty()) { "Need at least one result to score." }

        // For latency scoring in sustained runs, prefer the final-window p50 when available
        // because it captures the actual steady-state after thermal stabilization.
        val p50Values = results.map { result ->
            result.sustainedPerformance?.finalWindowP50Ms ?: result.latencyStats.p50Ms
        }
        val p99Values       = results.map { it.latencyStats.p99Ms }
        val ipsValues       = results.map { it.throughput.inferencesPerSecond }
        val covValues       = results.map { it.latencyStats.coefficientOfVariation }
        val thermalValues   = results.map { thermalPenalty(it) }
        val initValues      = results.map { (it.modelLoadMs + (it.delegateInitMs ?: 0L)).toDouble() }
        val memValues       = results.map { memoryScore(it) }
        val degradValues    = results.map { it.sustainedPerformance?.degradationPercent ?: 0.0 }

        return results.mapIndexed { idx, result ->
            val latencyScore    = normalizeInverse(p50Values, idx)
            val tailScore       = normalizeInverse(p99Values, idx)
            val throughputScore = normalizeLinear(ipsValues, idx)
            val covScore        = normalizeInverse(covValues, idx)
            val degradScore     = normalizeInverse(degradValues.map { it.coerceAtLeast(0.0) }, idx)
            val stabilityScore  = (covScore + degradScore) / 2.0
            val thermalScore    = normalizeInverse(thermalValues, idx)
            val initScore       = normalizeInverse(initValues, idx)
            val memScore        = normalizeLinear(memValues, idx)

            val total = ((weights.latency * latencyScore) +
                (weights.tailLatency * tailScore) +
                (weights.throughput * throughputScore) +
                (weights.stability * stabilityScore) +
                (weights.thermalBehavior * thermalScore) +
                (weights.initializationCost * initScore) +
                (weights.memoryUsage * memScore)).coerceIn(0.0, 1.0)

            val breakdown = buildString {
                append("latency=%.3f(w=%.2f) ".format(latencyScore, weights.latency))
                append("tail=%.3f(w=%.2f) ".format(tailScore, weights.tailLatency))
                append("throughput=%.3f(w=%.2f) ".format(throughputScore, weights.throughput))
                append("stability=%.3f(w=%.2f) ".format(stabilityScore, weights.stability))
                append("thermal=%.3f(w=%.2f) ".format(thermalScore, weights.thermalBehavior))
                append("init=%.3f(w=%.2f) ".format(initScore, weights.initializationCost))
                append("memory=%.3f(w=%.2f)".format(memScore, weights.memoryUsage))
            }

            BackendScore(
                backend = result.backendType,
                totalScore = total,
                latencyScore = latencyScore,
                tailLatencyScore = tailScore,
                throughputScore = throughputScore,
                stabilityScore = stabilityScore,
                thermalScore = thermalScore,
                initializationScore = initScore,
                memoryScore = memScore,
                scoreBreakdown = breakdown,
            )
        }
    }

    /** Returns true if the top two scores are within [TIE_THRESHOLD]. */
    fun isTied(scores: List<BackendScore>): Boolean {
        if (scores.size < 2) return false
        val sorted = scores.sortedByDescending { it.totalScore }
        return (sorted[0].totalScore - sorted[1].totalScore) <= TIE_THRESHOLD
    }

    // --- Normalization helpers ---

    /** Score 1.0 = smallest value (best); linear scale down to 0. */
    private fun normalizeInverse(values: List<Double>, idx: Int): Double {
        if (values.all { it == 0.0 }) return 1.0
        val max = values.max()
        val min = values.filter { it > 0.0 }.minOrNull() ?: return 1.0
        if (max == min) return 1.0
        return (1.0 - ((values[idx] - min) / (max - min))).coerceIn(0.0, 1.0)
    }

    /** Score 1.0 = largest value (best); linear scale down to 0. */
    private fun normalizeLinear(values: List<Double>, idx: Int): Double {
        val max = values.max()
        val min = values.min()
        if (max == min) return 1.0
        return ((values[idx] - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    /** Convert thermal event list to a single penalty value (higher = worse). */
    private fun thermalPenalty(result: BenchmarkResult): Double {
        return result.thermalEvents.sumOf { event ->
            when (event.thermalStatus) {
                com.mlperflab.core.model.ThermalStatus.NONE -> 0.0
                com.mlperflab.core.model.ThermalStatus.LIGHT -> 1.0
                com.mlperflab.core.model.ThermalStatus.MODERATE -> 3.0
                com.mlperflab.core.model.ThermalStatus.SEVERE -> 6.0
                com.mlperflab.core.model.ThermalStatus.CRITICAL -> 10.0
                com.mlperflab.core.model.ThermalStatus.EMERGENCY -> 15.0
                com.mlperflab.core.model.ThermalStatus.SHUTDOWN -> 20.0
                com.mlperflab.core.model.ThermalStatus.UNKNOWN -> 0.0
            }
        }
    }

    /** Returns a normalized memory score; lower memory = higher score. */
    private fun memoryScore(result: BenchmarkResult): Double {
        val mem = result.memoryMetrics ?: return 0.5  // neutral if unknown
        return (mem.nativeHeapAllocatedBytes + mem.javaHeapUsedBytes).toDouble()
    }
}
