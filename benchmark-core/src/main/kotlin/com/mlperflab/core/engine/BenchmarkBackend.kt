package com.mlperflab.core.engine

import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig

/** Result of backend/model initialization. */
data class InitializationResult(
    val success: Boolean,
    val modelLoadMs: Long,
    val delegateInitMs: Long?,
    val backendConfiguration: Map<String, String>,
    val errorMessage: String? = null,
)

/** Result of a single inference call. */
data class InferenceResult(
    val success: Boolean,
    /** Inference duration in milliseconds. Valid only when success == true. */
    val durationMs: Double,
    val errorMessage: String? = null,
)

/**
 * Contract that every execution backend must implement.
 *
 * Lifecycle per benchmark run:
 *   1. [initialize] — load model, set up delegate.
 *   2. [prepareInput] — generate or prepare model input.
 *   3. [runInference] — execute N times (warmup + measured).
 *   4. [dispose] — release all resources.
 *
 * Implementations must be thread-safe only in the sense that [runInference]
 * is always called from the same coroutine; they do not need to support
 * concurrent inference calls.
 */
interface BenchmarkBackend {

    val type: BackendType

    /**
     * Load the model and initialize the backend.
     * This is timed as part of the startup cost metrics.
     */
    suspend fun initialize(config: BenchmarkConfig): InitializationResult

    /**
     * Prepare input data for the model.
     * Input preparation must not be included in inference timing.
     * Returns an opaque handle passed to [runInference].
     */
    suspend fun prepareInput(config: BenchmarkConfig): Any

    /**
     * Execute a single forward pass and return the duration.
     * Must NOT include input preparation or output post-processing time.
     *
     * @param input  Opaque handle from [prepareInput].
     */
    suspend fun runInference(input: Any): InferenceResult

    /** Release all native resources. Called exactly once per run. */
    suspend fun dispose()

    /**
     * Returns false if this backend cannot run on the current device/API.
     * The engine will skip initialization and report an appropriate status
     * rather than attempting to run.
     */
    fun isSupported(): Boolean = true
}
