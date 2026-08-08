package com.mlperflab.android.backend

import android.content.Context
import android.os.Build
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate

/**
 * GPU backend using the TFLite GPU delegate.
 *
 * Unsupported ops fall back to CPU within the delegate automatically.
 * Benchmark results reflect delegate-controlled mixed CPU+GPU execution and
 * are labelled "GPU Delegate", not "GPU", to be accurate.
 *
 * First-run shader compilation adds significant latency (measured as delegateInitMs).
 * Subsequent runs on the same device benefit from the shader cache.
 */
class GpuBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.GPU

    private var gpuDelegate: GpuDelegate? = null
    private val compatibilityList = CompatibilityList()

    override fun isSupported(): Boolean = compatibilityList.isDelegateSupportedOnThisDevice

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options? {
        if (!isSupported()) return null

        // GpuDelegate.Options extends GpuDelegateFactory.Options from a separate artifact.
        // Use the no-arg constructor to avoid that dependency chain.
        gpuDelegate = GpuDelegate()

        return Interpreter.Options().apply {
            addDelegate(gpuDelegate!!)
        }
    }

    override fun backendConfigurationMap(options: Interpreter.Options): Map<String, String> =
        mapOf(
            "delegate" to "GPU",
            "api" to if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "OpenCL/OpenGL" else "OpenGL",
            "fp16" to "true",
        )

    override fun onDispose() {
        gpuDelegate?.close()
        gpuDelegate = null
    }
}
