package com.mlperflab.core.engine

import com.mlperflab.core.config.ConfigValidator
import com.mlperflab.core.model.*
import com.mlperflab.core.stats.StatisticsEngine
import com.mlperflab.core.stats.SustainedPerformanceAnalyzer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import java.time.Instant

/**
 * Progress events emitted by [BenchmarkEngine] during a run.
 * Consumers may use these for real-time UI updates.
 */
sealed class BenchmarkProgress {
    data class Started(val config: BenchmarkConfig) : BenchmarkProgress()
    data class WarmupIteration(val iteration: Int, val total: Int) : BenchmarkProgress()
    data class WarmupComplete(val durationMs: Long) : BenchmarkProgress()
    data class MeasuredIteration(val iteration: Int, val total: Int, val latencyMs: Double) : BenchmarkProgress()
    data class Complete(val result: BenchmarkResult) : BenchmarkProgress()
    data class Failed(val status: BenchmarkStatus, val message: String) : BenchmarkProgress()
}

/**
 * Core benchmark orchestrator.
 *
 * Responsibilities:
 *  - Validate configuration before execution.
 *  - Initialize the backend and measure startup cost.
 *  - Execute warmup iterations (not recorded in stats).
 *  - Execute measured iterations with nanosecond timing.
 *  - Calculate statistics and build a [BenchmarkResult].
 *  - Honour coroutine cancellation between iterations.
 *
 * This class contains no Android-specific code and can be unit tested on the JVM.
 *
 * @param backend         Execution backend to use.
 * @param deviceInfo      Device metadata (provided by the calling layer).
 * @param onProgress      Optional callback for real-time progress updates.
 * @param clock           Injectable clock for testability.
 */
class BenchmarkEngine(
    private val backend: BenchmarkBackend,
    private val deviceInfo: DeviceInfo = DeviceInfo(
        manufacturer = "Unknown",
        model = "Unknown",
        androidVersion = "0",
        apiLevel = 0,
        abi = "unknown",
        supportedAbis = emptyList(),
    ),
    private val onProgress: (BenchmarkProgress) -> Unit = {},
    private val clock: Clock = SystemClock,
) {

    /** Minimal clock abstraction enabling deterministic testing. */
    interface Clock {
        fun currentTimeMs(): Long
        fun currentTimeNs(): Long
    }

    private object SystemClock : Clock {
        override fun currentTimeMs(): Long = System.currentTimeMillis()
        override fun currentTimeNs(): Long = System.nanoTime()
    }

    /**
     * Execute a complete benchmark run according to [config].
     *
     * The run is fully coroutine-aware: cancellation is checked between every
     * iteration. Resources are released via [BenchmarkBackend.dispose] in all
     * exit paths.
     *
     * @throws IllegalArgumentException if [config] is invalid.
     */
    suspend fun run(config: BenchmarkConfig): BenchmarkResult {
        ConfigValidator.validateOrThrow(config)

        if (!backend.isSupported()) {
            return failResult(
                config = config,
                status = BenchmarkStatus.FAILED_BACKEND_INIT,
                message = "Backend ${backend.type} is not supported on this device.",
                modelLoadMs = 0L,
            )
        }

        onProgress(BenchmarkProgress.Started(config))

        // --- Initialization ---
        val initResult = backend.initialize(config)
        if (!initResult.success) {
            return failResult(
                config = config,
                status = BenchmarkStatus.FAILED_BACKEND_INIT,
                message = initResult.errorMessage ?: "Backend initialization failed.",
                modelLoadMs = initResult.modelLoadMs,
            )
        }

        return try {
            runMeasured(config, initResult)
        } finally {
            backend.dispose()
        }
    }

    private suspend fun runMeasured(
        config: BenchmarkConfig,
        initResult: InitializationResult,
    ): BenchmarkResult {
        val input = backend.prepareInput(config)

        // --- Warmup ---
        val warmupStart = clock.currentTimeMs()
        for (i in 0 until config.warmupIterations) {
            currentCoroutineContext().ensureActive()
            val result = backend.runInference(input)
            if (!result.success) {
                return failResult(
                    config = config,
                    status = BenchmarkStatus.FAILED_INFERENCE,
                    message = "Warmup inference failed at iteration $i: ${result.errorMessage}",
                    modelLoadMs = initResult.modelLoadMs,
                )
            }
            onProgress(BenchmarkProgress.WarmupIteration(i + 1, config.warmupIterations))
        }
        val warmupDurationMs = clock.currentTimeMs() - warmupStart
        onProgress(BenchmarkProgress.WarmupComplete(warmupDurationMs))

        // --- Measured iterations ---
        val latencies = mutableListOf<Double>()
        val iterStartTimesMs = mutableListOf<Long>()
        val measureStart = clock.currentTimeMs()

        val targetIterations = config.measuredIterations
        val durationMs = config.durationSeconds * 1000L

        var i = 0
        while (true) {
            currentCoroutineContext().ensureActive()

            val elapsed = clock.currentTimeMs() - measureStart
            if (config.workloadMode == WorkloadMode.SUSTAINED_DURATION && elapsed >= durationMs) break
            if (config.workloadMode != WorkloadMode.SUSTAINED_DURATION && i >= targetIterations) break

            iterStartTimesMs.add(clock.currentTimeMs())
            val result = backend.runInference(input)

            if (!result.success) {
                return failResult(
                    config = config,
                    status = BenchmarkStatus.FAILED_INFERENCE,
                    message = "Inference failed at iteration $i: ${result.errorMessage}",
                    modelLoadMs = initResult.modelLoadMs,
                )
            }

            latencies.add(result.durationMs)
            onProgress(BenchmarkProgress.MeasuredIteration(i + 1, targetIterations, result.durationMs))
            i++
        }

        val wallClockMs = clock.currentTimeMs() - measureStart
        // Use the sum of individual measured latencies as the denominator when wall-clock
        // time is zero (common in coroutine test dispatchers). This keeps throughput valid.
        val totalMeasuredMs = if (wallClockMs > 0L) wallClockMs else latencies.sum().toLong().coerceAtLeast(1L)

        if (latencies.isEmpty()) {
            return failResult(
                config = config,
                status = BenchmarkStatus.FAILED_INFERENCE,
                message = "No measured iterations were completed.",
                modelLoadMs = initResult.modelLoadMs,
            )
        }

        val latencyStats = StatisticsEngine.computeLatencyStats(latencies)
        val throughput = StatisticsEngine.computeThroughput(latencies.size, totalMeasuredMs)

        val sustainedPerformance = if (latencies.size >= 4) {
            SustainedPerformanceAnalyzer.analyze(
                samples = latencies,
                windowSize = maxOf(10, latencies.size / 10),
                startTimeMs = measureStart,
                iterationStartTimesMs = iterStartTimesMs,
            )
        } else null

        val modelInfo = ModelInfo(
            name = config.modelName,
            path = config.modelPath,
            sizeBytes = 0L, // concrete size filled by Android runner
        )

        val result = BenchmarkResult(
            benchmarkId = config.benchmarkId,
            timestamp = Instant.now().toString(),
            modelInfo = modelInfo,
            deviceInfo = deviceInfo,
            config = config,
            backendType = backend.type,
            backendConfiguration = initResult.backendConfiguration,
            modelLoadMs = initResult.modelLoadMs,
            delegateInitMs = initResult.delegateInitMs,
            warmupDurationMs = warmupDurationMs,
            latencyStats = latencyStats,
            throughput = throughput,
            sustainedPerformance = sustainedPerformance,
            status = BenchmarkStatus.SUCCESS,
        )

        onProgress(BenchmarkProgress.Complete(result))
        return result
    }

    private fun failResult(
        config: BenchmarkConfig,
        status: BenchmarkStatus,
        message: String,
        modelLoadMs: Long = 0L,
    ): BenchmarkResult {
        val emptyStats = LatencyStats(
            samples = emptyList(),
            minMs = 0.0, maxMs = 0.0, meanMs = 0.0, medianMs = 0.0,
            p50Ms = 0.0, p90Ms = 0.0, p95Ms = 0.0, p99Ms = 0.0,
            standardDeviationMs = 0.0, coefficientOfVariation = 0.0,
            p99ToP50Ratio = 0.0, sampleCount = 0,
        )
        onProgress(BenchmarkProgress.Failed(status, message))
        return BenchmarkResult(
            benchmarkId = config.benchmarkId,
            timestamp = Instant.now().toString(),
            modelInfo = ModelInfo(config.modelName, config.modelPath, 0L),
            deviceInfo = deviceInfo,
            config = config,
            backendType = backend.type,
            modelLoadMs = modelLoadMs,
            warmupDurationMs = 0L,
            latencyStats = emptyStats,
            throughput = ThroughputMetrics(0.0, 0, 0L),
            status = status,
            errorMessage = message,
        )
    }
}
