package com.mlperflab.android.backend

import android.content.Context
import com.mlperflab.android.input.InputGenerator
import com.mlperflab.core.engine.BenchmarkBackend
import com.mlperflab.core.engine.InferenceResult
import com.mlperflab.core.engine.InitializationResult
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * Abstract base for TFLite-backed execution backends.
 *
 * Handles model loading (memory-mapped) and output buffer management.
 * Subclasses override [buildOptions] to attach a delegate.
 *
 * Model load time and delegate init time are measured separately so the
 * recommendation engine can account for per-backend startup cost.
 */
abstract class TFLiteBackend(protected val context: Context) : BenchmarkBackend {

    protected var interpreter: Interpreter? = null
    private var outputBuffer: ByteBuffer? = null

    /**
     * Build Interpreter options for this backend. May initialize hardware resources.
     * Return null if the backend is unavailable on this device.
     */
    protected abstract suspend fun buildOptions(config: BenchmarkConfig): Interpreter.Options?

    /** Key/value pairs stored in the result's backendConfiguration field. */
    protected abstract fun backendConfigurationMap(options: Interpreter.Options): Map<String, String>

    override suspend fun initialize(config: BenchmarkConfig): InitializationResult {
        val modelLoadStart = System.nanoTime()
        val modelBuffer = try {
            loadModel(config.modelPath)
        } catch (e: Exception) {
            return InitializationResult(
                success = false,
                modelLoadMs = 0L,
                delegateInitMs = null,
                backendConfiguration = emptyMap(),
                errorMessage = "Failed to load model '${config.modelPath}': ${e.message}",
            )
        }
        val modelLoadMs = (System.nanoTime() - modelLoadStart) / 1_000_000L

        val delegateStart = System.nanoTime()
        val options = try {
            buildOptions(config)
        } catch (e: Exception) {
            return InitializationResult(
                success = false,
                modelLoadMs = modelLoadMs,
                delegateInitMs = null,
                backendConfiguration = emptyMap(),
                errorMessage = "Backend initialization failed: ${e.message}",
            )
        }

        if (options == null) {
            return InitializationResult(
                success = false,
                modelLoadMs = modelLoadMs,
                delegateInitMs = null,
                backendConfiguration = emptyMap(),
                errorMessage = "Backend ${type} is not supported on this device.",
            )
        }
        val delegateMs = (System.nanoTime() - delegateStart) / 1_000_000L

        return try {
            interpreter = Interpreter(modelBuffer, options)
            InitializationResult(
                success = true,
                modelLoadMs = modelLoadMs,
                delegateInitMs = delegateMs.takeIf { it > 0 },
                backendConfiguration = backendConfigurationMap(options),
            )
        } catch (e: Exception) {
            InitializationResult(
                success = false,
                modelLoadMs = modelLoadMs,
                delegateInitMs = delegateMs,
                backendConfiguration = emptyMap(),
                errorMessage = "Interpreter creation failed: ${e.message}",
            )
        }
    }

    override suspend fun prepareInput(config: BenchmarkConfig): Any {
        val input = InputGenerator.generateForConfig(config)
        val interp = checkNotNull(interpreter) { "prepareInput called before initialize" }
        val outputShape = interp.getOutputTensor(0).shape()
        val outputSize = outputShape.reduce { acc, dim -> acc * dim }
        outputBuffer = ByteBuffer.allocateDirect(outputSize * Float.SIZE_BYTES)
        return input
    }

    override suspend fun runInference(input: Any): InferenceResult {
        val interp = interpreter ?: return InferenceResult(
            success = false,
            durationMs = 0.0,
            errorMessage = "Interpreter not initialized.",
        )
        val inputBuffer = input as? ByteBuffer ?: return InferenceResult(
            success = false,
            durationMs = 0.0,
            errorMessage = "Invalid input type: ${input::class.simpleName}",
        )

        // Rewind before each call; the same buffers are reused across iterations.
        inputBuffer.rewind()
        outputBuffer?.rewind()

        return try {
            val startNs = System.nanoTime()
            interp.run(inputBuffer, outputBuffer)
            val durationMs = (System.nanoTime() - startNs) / 1_000_000.0
            InferenceResult(success = true, durationMs = durationMs)
        } catch (e: Exception) {
            InferenceResult(success = false, durationMs = 0.0, errorMessage = e.message)
        }
    }

    override suspend fun dispose() {
        interpreter?.close()
        interpreter = null
        outputBuffer = null
        onDispose()
    }

    /** Called from [dispose] for subclasses to release delegate resources. */
    protected open fun onDispose() {}

    /**
     * Loads a model from app assets (prefix "assets/") or the filesystem.
     * Uses memory-mapped I/O; the returned buffer is valid only while the
     * underlying file/channel remains open.
     */
    protected fun loadModel(path: String): MappedByteBuffer {
        return if (path.startsWith("assets/")) {
            loadAssetModel(path.removePrefix("assets/"))
        } else {
            loadFileModel(path)
        }
    }

    private fun loadAssetModel(assetPath: String): MappedByteBuffer {
        val fileDescriptor = context.assets.openFd(assetPath)
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val channel = inputStream.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, fileDescriptor.startOffset, fileDescriptor.declaredLength)
    }

    private fun loadFileModel(filePath: String): MappedByteBuffer {
        val file = File(filePath)
        require(file.exists()) { "Model file does not exist: $filePath" }
        val inputStream = FileInputStream(file)
        val channel = inputStream.channel
        return channel.map(FileChannel.MapMode.READ_ONLY, 0, file.length())
    }
}
