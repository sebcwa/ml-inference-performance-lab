package com.mlperflab.android.backend

import android.content.Context
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import org.tensorflow.lite.Interpreter

/**
 * CPU backend using TFLite's XNNPACK delegate.
 *
 * XNNPACK is the default high-performance CPU path in TFLite 2.x and provides
 * significant speedups for floating-point and quantized models on ARM CPUs.
 * It is enabled explicitly here to ensure consistent behavior regardless of
 * TFLite version defaults.
 *
 * Thread count is configured via [BenchmarkConfig.cpuThreadCount]. Comparing
 * results across thread counts (1, 2, 4) reveals CPU scaling behavior and
 * the point of diminishing returns on each device.
 */
class CpuBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.CPU

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options {
        return Interpreter.Options().apply {
            numThreads = config.cpuThreadCount.coerceIn(1, 16)
            // XNNPACK is the default high-performance path; enabling it explicitly
            // ensures reproducible behavior across TFLite minor versions.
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
