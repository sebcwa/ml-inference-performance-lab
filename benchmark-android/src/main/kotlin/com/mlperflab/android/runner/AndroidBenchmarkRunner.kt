package com.mlperflab.android.runner

import android.content.Context
import com.mlperflab.android.backend.CpuBackend
import com.mlperflab.android.backend.GpuBackend
import com.mlperflab.android.backend.NnapiBackend
import com.mlperflab.android.backend.TFLiteBackend
import com.mlperflab.android.device.DeviceInfoCollector
import com.mlperflab.android.metrics.MemoryCollector
import com.mlperflab.android.metrics.ThermalCollector
import com.mlperflab.android.perfetto.PerfettoTracer
import com.mlperflab.android.storage.ResultRepository
import com.mlperflab.core.engine.BenchmarkBackend
import com.mlperflab.core.engine.BenchmarkEngine
import com.mlperflab.core.engine.BenchmarkProgress
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.BenchmarkResult
import com.mlperflab.core.model.ModelInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Android-specific benchmark runner.
 *
 * Wraps [BenchmarkEngine] with:
 * - Correct backend instantiation for the device
 * - Android device metadata collection
 * - Thermal monitoring integration
 * - Memory snapshot collection before/after benchmark
 * - Perfetto trace region instrumentation
 * - Result persistence via [ResultRepository]
 *
 * This class must be created and called from a coroutine context.
 * It does NOT hold any UI references; the ViewModel layer connects it to Compose.
 */
class AndroidBenchmarkRunner(
    private val context: Context,
    private val repository: ResultRepository,
    private val onProgress: (BenchmarkProgress) -> Unit = {},
) {

    private val thermalCollector = ThermalCollector(context)
    private val deviceInfo = DeviceInfoCollector.collect(context)

    /**
     * Create the appropriate [BenchmarkBackend] for a given [BackendType].
     */
    fun createBackend(type: BackendType): BenchmarkBackend = when (type) {
        BackendType.CPU -> CpuBackend(context)
        BackendType.GPU -> GpuBackend(context)
        BackendType.NNAPI -> NnapiBackend(context)
        BackendType.FAKE -> throw IllegalArgumentException("FAKE backend cannot be used on Android.")
    }

    /**
     * Execute a single benchmark run for the given config.
     *
     * Automatically collects:
     * - Device metadata
     * - Pre/post memory snapshots
     * - Thermal events (if [BenchmarkConfig.enableThermalMonitoring])
     * - Perfetto trace markers (if [BenchmarkConfig.enablePerfettoTracing])
     *
     * The result is saved to [ResultRepository] automatically.
     *
     * @return The completed [BenchmarkResult] (persisted to disk).
     */
    suspend fun run(
        config: BenchmarkConfig,
        scope: CoroutineScope,
    ): BenchmarkResult {
        val backend = createBackend(config.backend)
        val thermalEvents = mutableListOf<com.mlperflab.core.model.ThermalEvent>()
        var thermalJob: Job? = null

        PerfettoTracer.section("BenchmarkSession.${config.backend.name}") {
            // Thermal monitoring runs as a background job
        }

        if (config.enableThermalMonitoring) {
            val startMs = System.currentTimeMillis()
            thermalJob = scope.launch {
                thermalCollector.startMonitoring(startMs, thermalEvents)
            }
        }

        val memoryBefore = if (config.enableMemoryMonitoring) MemoryCollector.collect() else null
        // memoryBefore reserved for future delta metrics; currently we report post-run snapshot

        val engine = BenchmarkEngine(
            backend = backend,
            deviceInfo = deviceInfo,
            onProgress = onProgress,
        )

        val result = try {
            PerfettoTracer.section("BenchmarkRun") {
                engine.run(config)
            }
        } finally {
            thermalJob?.cancel()
        }

        val memoryAfter = if (config.enableMemoryMonitoring) MemoryCollector.collect() else null

        // Augment result with Android-specific data
        val augmented = result.copy(
            modelInfo = result.modelInfo.copy(
                sizeBytes = resolveModelSize(config.modelPath),
            ),
            memoryMetrics = memoryAfter,
            thermalEvents = thermalEvents,
        )

        repository.save(augmented)
        return augmented
    }

    /**
     * Run the same config against multiple backends and return all results.
     * Useful for automated comparison runs.
     */
    suspend fun runComparison(
        baseConfig: BenchmarkConfig,
        backends: List<BackendType>,
        scope: CoroutineScope,
    ): List<BenchmarkResult> {
        return backends.map { backend ->
            val config = baseConfig.copy(backend = backend)
            run(config, scope)
        }
    }

    private fun resolveModelSize(modelPath: String): Long {
        return try {
            if (modelPath.startsWith("assets/")) {
                context.assets.openFd(modelPath.removePrefix("assets/")).use { it.declaredLength }
            } else {
                java.io.File(modelPath).length()
            }
        } catch (_: Exception) {
            0L
        }
    }
}
