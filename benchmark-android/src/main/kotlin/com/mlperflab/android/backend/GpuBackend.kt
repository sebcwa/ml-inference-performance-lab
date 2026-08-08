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
 * The GPU delegate offloads computation to the device's OpenCL/OpenGL ES GPU
 * subsystem. This provides significant speedups for floating-point models on
 * mobile GPUs but may not support all model operations.
 *
 * Unsupported operations fall back to CPU automatically within the delegate.
 * This means GPU benchmarks may include mixed CPU+GPU execution; this is the
 * expected behavior of the TFLite GPU delegate and is clearly labelled in results.
 *
 * Initialization time for the GPU delegate includes shader compilation which
 * can be significant (100-500ms on first run). Subsequent runs use compiled
 * shader caches. This first-run cost is captured in [delegateInitMs].
 *
 * Notes:
 * - GPU delegate requires a real GPU; emulators may not support it.
 * - FP16 precision mode is enabled by default for performance.
 * - Results are labelled "GPU Delegate" not "GPU" to accurately describe
 *   the execution model: the TFLite runtime controls operator placement.
 */
class GpuBackend(context: Context) : TFLiteBackend(context) {

    override val type: BackendType = BackendType.GPU

    private var gpuDelegate: GpuDelegate? = null
    private val compatibilityList = CompatibilityList()

    override fun isSupported(): Boolean {
        // GPU delegate requires OpenCL or OpenGL ES 3.1+
        return compatibilityList.isDelegateSupportedOnThisDevice
    }

    override suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options? {
        if (!isSupported()) return null

        // Use the default GpuDelegate constructor. Custom GpuDelegate.Options extends
        // GpuDelegateFactory.Options (from the gpu-delegate-plugin artifact), so we avoid
        // that dependency chain and rely on sensible TFLite runtime defaults.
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
