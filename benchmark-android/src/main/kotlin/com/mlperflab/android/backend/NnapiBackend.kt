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
 * NNAPI routes computation to available ML hardware (NPU, DSP, GPU, or CPU)
 * based on the driver's placement decisions. The public API does not expose
 * which accelerator is actually used, so results are always labelled "NNAPI".
 * Do not interpret this as NPU or Hexagon DSP execution without independent
 * evidence.
 *
 * EXECUTION_PREFERENCE_SUSTAINED_SPEED is used to reduce latency variance
 * during multi-second benchmarks, at the cost of increased power draw.
 */
class NnapiBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.NNAPI

    private var nnapiDelegate: NnApiDelegate? = null

    // NNAPI is present from API 27 but meaningful hardware acceleration typically
    // requires API 29+ and a device with an appropriate driver.
    override fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options? {
        if (!isSupported()) return null

        val nnapiOptions = NnApiDelegate.Options().apply {
            executionPreference = NnApiDelegate.Options.EXECUTION_PREFERENCE_SUSTAINED_SPEED
            allowFp16 = true
        }

        return try {
            nnapiDelegate = NnApiDelegate(nnapiOptions)
            Interpreter.Options().apply { addDelegate(nnapiDelegate!!) }
        } catch (e: Exception) {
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
