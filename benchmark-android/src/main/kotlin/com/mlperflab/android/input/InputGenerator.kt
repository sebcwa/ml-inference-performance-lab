package com.mlperflab.android.input

import com.mlperflab.core.model.BenchmarkConfig
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random

/**
 * Generates deterministic model input tensors.
 *
 * The same seed always produces the same bytes, making benchmark runs reproducible
 * and ensuring input content cannot affect latency comparisons between backends.
 * Buffers are allocated once and reused across iterations to exclude allocation
 * from inference timing.
 */
object InputGenerator {

    /**
     * Float32 input in [-1.0, 1.0] from a seeded PRNG.
     *
     * @param shape tensor dimensions, e.g. [1, 224, 224, 3]
     * @param seed  same seed produces identical bytes on every call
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

    /** Uint8 input in [0, 255] for quantized models. */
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

    /** Generates float32 input from the config's inputShape and seed. Falls back to [1,224,224,3] if shape is empty. */
    fun generateForConfig(config: BenchmarkConfig): ByteBuffer {
        val shape = config.inputShape.ifEmpty { listOf(1, 224, 224, 3) }
        return generateFloat32Input(shape, config.inputGenerationSeed)
    }

    /** Total number of float elements for a given shape. */
    fun elementCount(shape: List<Int>): Int =
        if (shape.isEmpty()) 0 else shape.reduce { acc, dim -> acc * dim }
}
