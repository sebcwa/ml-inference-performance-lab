package com.mlperflab.core.engine

import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig

/**
 * Deterministic fake backend for automated testing.
 *
 * Produces a controlled, repeatable latency sequence so that statistical
 * calculations, orchestration logic, and the recommendation engine can all be
 * tested without physical hardware or a real ML model.
 *
 * Usage:
 * ```kotlin
 * val backend = FakeBackend(
 *     latencySequenceMs = listOf(10.0, 11.0, 12.0, 10.5, 9.8),
 *     modelLoadMs = 50L,
 *     delegateInitMs = 20L,
 * )
 * ```
 *
 * When [latencySequenceMs] is exhausted, the last value is repeated indefinitely.
 */
class FakeBackend(
    private val latencySequenceMs: List<Double>,
    private val modelLoadMs: Long = 50L,
    private val delegateInitMs: Long? = null,
    private val initShouldFail: Boolean = false,
    private val inferenceShouldFailAfter: Int = Int.MAX_VALUE,
    override val type: BackendType = BackendType.FAKE,
) : BenchmarkBackend {

    private var callCount = 0

    override suspend fun initialize(config: BenchmarkConfig): InitializationResult {
        if (initShouldFail) {
            return InitializationResult(
                success = false,
                modelLoadMs = 0L,
                delegateInitMs = null,
                backendConfiguration = emptyMap(),
                errorMessage = "FakeBackend: initialization failure (simulated).",
            )
        }
        return InitializationResult(
            success = true,
            modelLoadMs = modelLoadMs,
            delegateInitMs = delegateInitMs,
            backendConfiguration = mapOf(
                "fake.latency_count" to latencySequenceMs.size.toString(),
            ),
        )
    }

    override suspend fun prepareInput(config: BenchmarkConfig): Any = Unit

    override suspend fun runInference(input: Any): InferenceResult {
        if (callCount >= inferenceShouldFailAfter) {
            return InferenceResult(success = false, durationMs = 0.0, errorMessage = "FakeBackend: inference failure (simulated).")
        }
        val latency = latencySequenceMs.getOrElse(callCount) { latencySequenceMs.last() }
        callCount++
        return InferenceResult(success = true, durationMs = latency)
    }

    override suspend fun dispose() {
        callCount = 0
    }

    override fun isSupported(): Boolean = true

    val totalCallCount: Int get() = callCount
}
