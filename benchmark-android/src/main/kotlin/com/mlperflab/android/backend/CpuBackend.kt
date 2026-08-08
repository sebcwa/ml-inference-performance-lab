package com.mlperflab.android.backend

import android.content.Context
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import org.tensorflow.lite.Interpreter

/**
 * CPU backend using TFLite with XNNPACK.
 *
 * XNNPACK is set explicitly so behaviour is consistent across TFLite versions
 * regardless of whether the runtime enables it by default.
 * Compare results across thread counts (1, 2, 4) to observe scaling behaviour.
 */
class CpuBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.CPU

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options {
        return Interpreter.Options().apply {
            numThreads = config.cpuThreadCount.coerceIn(1, 16)
            // Explicit even though it's the default; ensures reproducibility across versions.
            useXNNPACK = true
        }
    }

    override fun backendConfigurationMap(options: Interpreter.Options): Map<String, String> =
        mapOf(
            "threads" to options.numThreads.toString(),
            "xnnpack" to "true",
        )

    override fun isSupported(): Boolean = true
}
