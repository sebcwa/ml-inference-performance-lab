package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Fully reproducible benchmark configuration.
 *
 * Every field that affects measurement outcomes must be captured here so that
 * a result can be re-created from the configuration alone. Validation is
 * performed by [com.mlperflab.core.config.ConfigValidator] before execution.
 */
@Serializable
data class BenchmarkConfig(
    /** Unique identifier for this configuration (e.g. "mobilenetv3_cpu_burst_01"). */
    val benchmarkId: String,

    /** Filesystem or asset path to the .tflite model file. */
    val modelPath: String,

    /** Human-readable model name used in results and reports. */
    val modelName: String,

    /** Which backend to use for this run. */
    val backend: BackendType,

    /** Backend-specific options (thread count, precision, etc.). */
    val backendOptions: Map<String, String> = emptyMap(),

    /** How the run is terminated. */
    val workloadMode: WorkloadMode = WorkloadMode.FIXED_ITERATION,

    /** Iterations executed before measurement begins. Warms JIT, shader compilation, etc. */
    val warmupIterations: Int = 25,

    /** Number of iterations to measure. Ignored in SUSTAINED_DURATION mode. */
    val measuredIterations: Int = 200,

    /** Wall-clock seconds to run for in SUSTAINED_DURATION mode. */
    val durationSeconds: Int = 60,

    /** Number of CPU threads for CPU/XNNPACK backend. */
    val cpuThreadCount: Int = 4,

    /**
     * Flat list representing a single input tensor shape, e.g. [1, 224, 224, 3].
     * For models with multiple inputs, use [additionalInputShapes].
     */
    val inputShape: List<Int> = emptyList(),

    /** Additional input tensor shapes for multi-input models. */
    val additionalInputShapes: List<List<Int>> = emptyList(),

    /**
     * Seed for deterministic input generation.
     * The same seed always produces the same input data.
     */
    val inputGenerationSeed: Long = 42L,

    /** Capture a Perfetto trace during this run. */
    val enablePerfettoTracing: Boolean = false,

    /** Poll and record Android thermal status during this run. */
    val enableThermalMonitoring: Boolean = true,

    /** Collect process memory metrics during this run. */
    val enableMemoryMonitoring: Boolean = true,

    /** Directory where JSON/CSV exports and traces are written. Null = app cache dir. */
    val outputDirectory: String? = null,

    /** Free-form annotation stored in the result for later reference. */
    val notes: String? = null,
)
