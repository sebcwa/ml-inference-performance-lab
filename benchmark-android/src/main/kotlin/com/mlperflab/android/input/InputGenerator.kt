package com.mlperflab.android.input

import com.mlperflab.core.model.BenchmarkConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Generates deterministic model input tensors.
 *
 * The same [BenchmarkConfig.inputGenerationSeed] always produces identical byte content
 * so that benchmark runs are reproducible and input generation cannot influence latency
 * comparisons across backends.
 *
 * Input is pre-allocated and reused across inference calls to avoid including
 * allocation cost in inference timing.
 */
object InputGenerator {

    /**
     * Generate a [ByteBuffer] containing the model input for a given config.
     *
     * Generates float32 values drawn from a seeded PRNG in range [-1.0, 1.0].
     * This range is appropriate for normalized image tensors and most vision models.
     *
     * @param shape  Flat tensor shape, e.g. [1, 224, 224, 3].
     * @param seed   Seed for the PRNG. Same seed = same buffer content.
     */
    fun generateFloat32Input(shape: List<Int>, seed: Long): ByteBuffer {
        require(shape.isNotEmpty()) { "Input shape must not be empty." }
        require(shape.all { it > 0 }) { "All shape dimensions must be > 0: $shape." }

        val elementCount = shape.reduce { acc, dim -> acc * dim }
        val buffer = ByteBuffer.allocateDirect(elementCount * Float.SIZE_BYTES)
        buffer.order(ByteOrder.nativeOrder())

        val rng = Random(seed)
        repeat(elementCount) {
            buffer.putFloat(rng.nextFloat() * 2f - 1f)
        }

        buffer.rewind()
        return buffer
    }

    /**
     * Generate a [ByteBuffer] containing uint8 values for quantized models.
     * Values are drawn from [0, 255] uniformly.
     */
    fun generateUInt8Input(shape: List<Int>, seed: Long): ByteBuffer {
        require(shape.isNotEmpty()) { "Input shape must not be empty." }
        val elementCount = shape.reduce { acc, dim -> acc * dim }
        val buffer = ByteBuffer.allocateDirect(elementCount)
        buffer.order(ByteOrder.nativeOrder())

        val rng = Random(seed)
        repeat(elementCount) {
            buffer.put(rng.nextInt(256).toByte())
        }

        buffer.rewind()
        return buffer
    }

    /**
     * Choose appropriate input type based on model properties.
     * Returns Float32 by default; callers can inspect the interpreter to determine dtype.
     */
    fun generateForConfig(config: BenchmarkConfig): ByteBuffer {
        val shape = config.inputShape.ifEmpty { listOf(1, 224, 224, 3) }
        return generateFloat32Input(shape, config.inputGenerationSeed)
    }

    /** Total number of float elements for a given shape. */
    fun elementCount(shape: List<Int>): Int =
        if (shape.isEmpty()) 0 else shape.reduce { acc, dim -> acc * dim }
}
