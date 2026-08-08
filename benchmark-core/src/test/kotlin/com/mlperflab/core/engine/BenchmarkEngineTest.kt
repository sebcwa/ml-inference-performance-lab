package com.mlperflab.core.engine

import com.google.common.truth.Truth.assertThat
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.BenchmarkStatus
import com.mlperflab.core.model.WorkloadMode
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BenchmarkEngineTest {

    private fun defaultConfig(backend: BackendType = BackendType.FAKE) = BenchmarkConfig(
        benchmarkId = "engine-test-01",
        modelPath = "fake.tflite",
        modelName = "FakeModel",
        backend = backend,
        warmupIterations = 3,
        measuredIterations = 10,
        cpuThreadCount = 1,
    )

    private fun uniformFakeBackend(latencyMs: Double = 10.0) = FakeBackend(
        latencySequenceMs = List(1000) { latencyMs },
        modelLoadMs = 50L,
    )

    @Test
    fun `successful run returns SUCCESS status`() = runTest {
        val engine = BenchmarkEngine(uniformFakeBackend())
        val result = engine.run(defaultConfig())
        assertThat(result.status).isEqualTo(BenchmarkStatus.SUCCESS)
    }

    @Test
    fun `measured iteration count matches config`() = runTest {
        val engine = BenchmarkEngine(uniformFakeBackend())
        val result = engine.run(defaultConfig())
        assertThat(result.latencyStats.sampleCount).isEqualTo(10)
    }

    @Test
    fun `warmup iterations do not appear in measured stats`() = runTest {
        // Warmup: 3 iterations that differ from measured iterations.
        // We verify that only 10 measured latencies end up in stats.
        val latencies = List(3) { 999.0 } + List(1000) { 5.0 }
        val backend = FakeBackend(latencySequenceMs = latencies, modelLoadMs = 20L)
        val engine = BenchmarkEngine(backend)
        val result = engine.run(defaultConfig())

        // p50 should be from the measured 5.0 ms window, not 999.0
        assertThat(result.latencyStats.p50Ms).isWithin(0.01).of(5.0)
    }

    @Test
    fun `model load time is recorded in result`() = runTest {
        val engine = BenchmarkEngine(FakeBackend(listOf(10.0), modelLoadMs = 77L))
        val result = engine.run(defaultConfig())
        assertThat(result.modelLoadMs).isEqualTo(77L)
    }

    @Test
    fun `delegate init time is recorded when non-null`() = runTest {
        val engine = BenchmarkEngine(FakeBackend(listOf(10.0), modelLoadMs = 50L, delegateInitMs = 33L))
        val result = engine.run(defaultConfig())
        assertThat(result.delegateInitMs).isEqualTo(33L)
    }

    @Test
    fun `backend init failure returns FAILED_BACKEND_INIT`() = runTest {
        val backend = FakeBackend(listOf(10.0), initShouldFail = true)
        val engine = BenchmarkEngine(backend)
        val result = engine.run(defaultConfig())
        assertThat(result.status).isEqualTo(BenchmarkStatus.FAILED_BACKEND_INIT)
    }

    @Test
    fun `inference failure returns FAILED_INFERENCE`() = runTest {
        val backend = FakeBackend(listOf(10.0), inferenceShouldFailAfter = 0)
        val engine = BenchmarkEngine(backend)
        val result = engine.run(defaultConfig())
        assertThat(result.status).isEqualTo(BenchmarkStatus.FAILED_INFERENCE)
    }

    @Test
    fun `invalid config throws IllegalArgumentException`() = runTest {
        val engine = BenchmarkEngine(uniformFakeBackend())
        assertThrows<IllegalArgumentException> {
            engine.run(defaultConfig().copy(benchmarkId = ""))
        }
    }

    @Test
    fun `throughput is positive on success`() = runTest {
        val engine = BenchmarkEngine(uniformFakeBackend(10.0))
        val result = engine.run(defaultConfig())
        assertThat(result.throughput.inferencesPerSecond).isGreaterThan(0.0)
    }

    @Test
    fun `progress callbacks are invoked`() = runTest {
        val events = mutableListOf<BenchmarkProgress>()
        val engine = BenchmarkEngine(uniformFakeBackend(), onProgress = { events.add(it) })
        engine.run(defaultConfig())

        assertThat(events.any { it is BenchmarkProgress.Started }).isTrue()
        assertThat(events.any { it is BenchmarkProgress.WarmupComplete }).isTrue()
        assertThat(events.any { it is BenchmarkProgress.Complete }).isTrue()
    }

    @Test
    fun `result benchmark ID matches config`() = runTest {
        val engine = BenchmarkEngine(uniformFakeBackend())
        val config = defaultConfig().copy(benchmarkId = "unique-bench-id-99")
        val result = engine.run(config)
        assertThat(result.benchmarkId).isEqualTo("unique-bench-id-99")
    }

    @Test
    fun `latency stats are computed correctly from controlled sequence`() = runTest {
        // Controlled latency: 10 values of 5ms, then 10 of 15ms — but we only run 10 measured
        val latencies = List(3) { 5.0 } + List(10) { 10.0 } // 3 warmup then 10 measured
        val backend = FakeBackend(latencySequenceMs = latencies, modelLoadMs = 10L)
        val engine = BenchmarkEngine(backend)
        val result = engine.run(defaultConfig().copy(warmupIterations = 3, measuredIterations = 10))

        assertThat(result.latencyStats.p50Ms).isWithin(0.01).of(10.0)
        assertThat(result.latencyStats.minMs).isWithin(0.01).of(10.0)
        assertThat(result.latencyStats.maxMs).isWithin(0.01).of(10.0)
    }

    @Test
    fun `backend type is preserved in result`() = runTest {
        val backend = FakeBackend(listOf(10.0), type = BackendType.FAKE)
        val engine = BenchmarkEngine(backend)
        val result = engine.run(defaultConfig())
        assertThat(result.backendType).isEqualTo(BackendType.FAKE)
    }
}
