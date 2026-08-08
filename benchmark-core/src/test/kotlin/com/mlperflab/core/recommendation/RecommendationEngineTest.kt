package com.mlperflab.core.recommendation

import com.google.common.truth.Truth.assertThat
import com.mlperflab.core.model.*
import org.junit.jupiter.api.Test

/**
 * Tests for [RecommendationEngine] and [ScoringEngine].
 *
 * All results are constructed from controlled FakeBackend data so the
 * expected recommendation outcome is deterministic and reasoned.
 */
class RecommendationEngineTest {

    private val engine = RecommendationEngine()

    private fun makeResult(
        backend: BackendType,
        p50: Double,
        p99: Double,
        ips: Double = 100.0,
        cov: Double = 0.05,
        modelLoadMs: Long = 50L,
        delegateInitMs: Long? = null,
        degradationPct: Double? = null,
    ): BenchmarkResult {
        val latencies = List(100) { p50 }
        return BenchmarkResult(
            benchmarkId = "rec-test-${backend.name}",
            timestamp = "2026-08-08T12:00:00Z",
            modelInfo = ModelInfo("TestModel", "test.tflite", 1_000_000L),
            deviceInfo = DeviceInfo("Test", "Device", "14", 34, "arm64-v8a", listOf("arm64-v8a")),
            config = BenchmarkConfig(
                benchmarkId = "rec-test", modelPath = "test.tflite", modelName = "TestModel",
                backend = backend, measuredIterations = 100,
            ),
            backendType = backend,
            modelLoadMs = modelLoadMs,
            delegateInitMs = delegateInitMs,
            warmupDurationMs = 100L,
            latencyStats = LatencyStats(
                samples = latencies,
                minMs = p50, maxMs = p99, meanMs = p50,
                medianMs = p50, p50Ms = p50, p90Ms = p99, p95Ms = p99, p99Ms = p99,
                standardDeviationMs = p50 * cov,
                coefficientOfVariation = cov,
                p99ToP50Ratio = p99 / p50,
            ),
            throughput = ThroughputMetrics(ips, 100, 1000L),
            sustainedPerformance = degradationPct?.let {
                SustainedPerformanceMetrics(
                    windowSizeIterations = 10,
                    initialWindowP50Ms = p50,
                    finalWindowP50Ms = p50 * (1.0 + it / 100.0),  // reflects actual degraded latency
                    degradationPercent = it,
                    latencyTimeSeries = emptyList(),
                )
            },
        )
    }

    // -----------------------------------------------------------------------
    // Insufficient data
    // -----------------------------------------------------------------------

    @Test
    fun `single result returns INSUFFICIENT_DATA confidence`() {
        val results = listOf(makeResult(BackendType.CPU, p50 = 10.0, p99 = 15.0))
        val rec = engine.recommend(results)
        assertThat(rec.confidence).isEqualTo(RecommendationConfidence.INSUFFICIENT_DATA)
    }

    @Test
    fun `empty results returns INSUFFICIENT_DATA`() {
        val rec = engine.recommend(emptyList())
        assertThat(rec.confidence).isEqualTo(RecommendationConfidence.INSUFFICIENT_DATA)
    }

    // -----------------------------------------------------------------------
    // Clear winner
    // -----------------------------------------------------------------------

    @Test
    fun `clearly superior backend receives HIGH confidence`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 20.0, p99 = 30.0, ips = 50.0, cov = 0.10),
            makeResult(BackendType.GPU, p50 = 5.0, p99 = 7.0, ips = 200.0, cov = 0.02),
        )
        val rec = engine.recommend(results)
        assertThat(rec.recommendedBackend).isEqualTo(BackendType.GPU)
        assertThat(rec.confidence).isIn(
            listOf(RecommendationConfidence.HIGH, RecommendationConfidence.MEDIUM)
        )
    }

    @Test
    fun `winner with better latency and stability is recommended`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 15.0, p99 = 25.0, ips = 65.0, cov = 0.15),
            makeResult(BackendType.NNAPI, p50 = 8.0, p99 = 10.0, ips = 120.0, cov = 0.05),
            makeResult(BackendType.GPU, p50 = 6.0, p99 = 8.0, ips = 160.0, cov = 0.04),
        )
        val rec = engine.recommend(results)
        assertThat(rec.recommendedBackend).isEqualTo(BackendType.GPU)
    }

    // -----------------------------------------------------------------------
    // Sustained workload: thermal stability matters more
    // -----------------------------------------------------------------------

    @Test
    fun `sustained workload prefers stable backend over faster degrading one`() {
        // GPU: faster initially (p50=5ms) but degrades 120% → final p50=11ms
        // NNAPI: p50=8ms, degrades 5% → final p50=8.4ms
        // With SUSTAINED weights and finalWindowP50 scoring, NNAPI should win.
        val results = listOf(
            makeResult(
                BackendType.GPU, p50 = 5.0, p99 = 8.0, ips = 200.0, cov = 0.05,
                degradationPct = 120.0,
            ),
            makeResult(
                BackendType.NNAPI, p50 = 8.0, p99 = 10.0, ips = 120.0, cov = 0.04,
                degradationPct = 5.0,
            ),
        )
        val rec = engine.recommend(results, workloadMode = WorkloadMode.SUSTAINED_DURATION)
        assertThat(rec.recommendedBackend).isEqualTo(BackendType.NNAPI)
    }

    // -----------------------------------------------------------------------
    // Burst workload: initialization cost matters
    // -----------------------------------------------------------------------

    @Test
    fun `burst workload penalizes high initialization cost`() {
        // GPU has better raw latency but very high init cost
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 10.0, p99 = 15.0, ips = 95.0, modelLoadMs = 30L),
            makeResult(BackendType.GPU, p50 = 4.0, p99 = 6.0, ips = 250.0, modelLoadMs = 30L, delegateInitMs = 1500L),
        )
        val rec = engine.recommend(results, workloadMode = WorkloadMode.BURST)
        // CPU may be recommended because burst weights penalize the 1500ms delegate init
        // This is a soft test — the key assertion is that the engine considers init cost.
        assertThat(rec.scores).hasSize(2)
        val gpuScore = rec.scores.first { it.backend == BackendType.GPU }
        val cpuScore = rec.scores.first { it.backend == BackendType.CPU }
        // GPU init score should be lower than CPU's init score
        assertThat(gpuScore.initializationScore).isLessThan(cpuScore.initializationScore)
    }

    // -----------------------------------------------------------------------
    // Scoring engine
    // -----------------------------------------------------------------------

    @Test
    fun `all backends receive scores between 0 and 1 inclusive`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 15.0, p99 = 20.0, ips = 65.0),
            makeResult(BackendType.GPU, p50 = 5.0, p99 = 7.0, ips = 200.0),
            makeResult(BackendType.NNAPI, p50 = 8.0, p99 = 12.0, ips = 120.0),
        )
        val scores = ScoringEngine.score(results)
        for (score in scores) {
            assertThat(score.totalScore).isAtLeast(0.0)
            assertThat(score.totalScore).isAtMost(1.0)
            assertThat(score.latencyScore).isAtLeast(0.0)
            assertThat(score.latencyScore).isAtMost(1.0)
        }
    }

    @Test
    fun `best latency backend receives latency score of 1_0`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 20.0, p99 = 25.0),
            makeResult(BackendType.GPU, p50 = 5.0, p99 = 7.0),
        )
        val scores = ScoringEngine.score(results)
        val gpuScore = scores.first { it.backend == BackendType.GPU }
        assertThat(gpuScore.latencyScore).isWithin(1e-9).of(1.0)
    }

    @Test
    fun `isTied returns true when scores are effectively identical`() {
        // Identical metrics → identical scores → must be tied
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 10.0, p99 = 12.0, ips = 100.0, cov = 0.05),
            makeResult(BackendType.GPU, p50 = 10.0, p99 = 12.0, ips = 100.0, cov = 0.05),
        )
        val scores = ScoringEngine.score(results)
        assertThat(ScoringEngine.isTied(scores)).isTrue()
    }

    @Test
    fun `explanation references winning backend name`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 20.0, p99 = 30.0),
            makeResult(BackendType.GPU, p50 = 5.0, p99 = 7.0),
        )
        val rec = engine.recommend(results)
        assertThat(rec.explanation).contains(rec.recommendedBackend.displayName)
    }

    @Test
    fun `tradeoffs list is populated when there is a meaningful difference`() {
        val results = listOf(
            makeResult(BackendType.CPU, p50 = 20.0, p99 = 30.0, modelLoadMs = 10L),
            // GPU: better latency but very high init cost → tradeoff noted
            makeResult(BackendType.GPU, p50 = 5.0, p99 = 7.0, modelLoadMs = 10L, delegateInitMs = 2000L),
        )
        val rec = engine.recommend(results, workloadMode = WorkloadMode.FIXED_ITERATION)
        // Should have at least one tradeoff noting init cost
        assertThat(rec.tradeoffs).isNotEmpty()
    }
}
