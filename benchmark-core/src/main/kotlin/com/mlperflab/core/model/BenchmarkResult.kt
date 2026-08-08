package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/** Terminal status of a benchmark run. */
@Serializable
enum class BenchmarkStatus {
    SUCCESS,

    /** Model file could not be read or parsed. */
    FAILED_MODEL_LOAD,

    /** Backend/delegate could not be initialized. */
    FAILED_BACKEND_INIT,

    /** Inference threw an exception or returned an error. */
    FAILED_INFERENCE,

    /** Run was cancelled by the user or system before completion. */
    CANCELLED,
}

/**
 * Complete structured result for a single benchmark run.
 *
 * Schema version is incremented when fields are added or semantically changed
 * in a way that makes old results incompatible. Consumers should check
 * [schemaVersion] before parsing numeric fields.
 */
@Serializable
data class BenchmarkResult(
    /** Incremented when the schema changes in a breaking way. */
    val schemaVersion: Int = 1,

    val benchmarkId: String,

    /** ISO 8601 timestamp when the benchmark was executed. */
    val timestamp: String,

    val modelInfo: ModelInfo,
    val deviceInfo: DeviceInfo,
    val config: BenchmarkConfig,

    /** Actual backend used (may differ from requested if fallback occurred). */
    val backendType: BackendType,

    /** Backend-reported configuration, e.g. {"threads": "4", "xnnpack": "true"}. */
    val backendConfiguration: Map<String, String> = emptyMap(),

    /** Time spent loading the model file into memory (ms). */
    val modelLoadMs: Long,

    /** Time spent initializing the delegate/backend (ms). Null for CPU. */
    val delegateInitMs: Long? = null,

    /** Total time for all warmup iterations (ms). */
    val warmupDurationMs: Long,

    val latencyStats: LatencyStats,
    val throughput: ThroughputMetrics,

    val memoryMetrics: MemoryMetrics? = null,
    val thermalEvents: List<ThermalEvent> = emptyList(),
    val sustainedPerformance: SustainedPerformanceMetrics? = null,

    /** Filename of the Perfetto trace artifact, relative to the output directory. */
    val traceArtifactName: String? = null,

    val status: BenchmarkStatus = BenchmarkStatus.SUCCESS,
    val errorMessage: String? = null,
)
