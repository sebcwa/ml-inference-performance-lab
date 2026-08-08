package com.mlperflab.android.backend

import android.content.Context
import android.os.Build
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.nnapi.NnApiDelegate

/**
 * NNAPI backend.
 *
 * Android's Neural Networks API (NNAPI) provides a hardware abstraction layer
 * for ML acceleration. On supported devices, NNAPI routes computation to
 * dedicated neural processing hardware (NPU/DSP) or GPU depending on the
 * runtime's placement decisions.
 *
 * Important accuracy notes:
 * - NNAPI does NOT guarantee DSP/NPU execution. The NNAPI runtime decides
 *   operator placement based on hardware availability and model compatibility.
 * - Results are always labelled "NNAPI" — we do NOT claim Hexagon DSP or
 *   NPU execution because the public API does not expose this information.
 * - On devices without dedicated ML hardware, NNAPI falls back to GPU or CPU.
 *
 * NNAPI is available from Android API 27 (our minimum) but practical
 * acceleration typically requires API 29+ with proper driver support.
 *
 * The [NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED] preference
 * is used by default to reduce latency variance in sustained benchmarks.
 */
class NnapiBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.NNAPI

    private var nnapiDelegate: NnApiDelegate? = null

    override fun isSupported(): Boolean {
        // NNAPI is available from API 27 but may not accelerate all models.
        // We report it as available and let delegate initialization surface errors.
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1
    }

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options? {
        if (!isSupported()) return null

        val nnapiOptions = NnApiDelegate.Options().apply {
            // SUSTAINED_SPEED reduces variance at the cost of power; appropriate for benchmarks.
            executionPreference = NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED
            // Allow model caching to reduce re-compilation between runs.
            allowFp16 = true
        }

        return try {
            nnapiDelegate = NnApiDelegate(nnapiOptions)
            Interpreter.Options().apply {
                addDelegate(nnapiDelegate!!)
                // Do not set numThreads; NNAPI manages its own threading.
            }
        } catch (e: Exception) {
            // NNAPI initialization can fail if hardware is not ready or driver is buggy.
            throw RuntimeException("NNAPI delegate initialization failed: ${e.message}", e)
        }
    }

    override fun backendConfigurationMap(options: Interpreter.Options): Map<String, String> =
        mapOf(
            "delegate" to "NNAPI",
            "preference" to "SUSTAINED_SPEED",
            "fp16" to "true",
            "apiLevel" to Build.VERSION.SDK_INT.toString(),
        )

    override fun onDispose() {
        nnapiDelegate?.close()
        nnapiDelegate = null
    }
}
