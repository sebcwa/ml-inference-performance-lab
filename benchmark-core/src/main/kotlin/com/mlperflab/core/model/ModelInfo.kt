package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Static model characteristics captured when the model is loaded.
 *
 * checksumSha256 enables result reproducibility: if the model file changes,
 * results from different runs are incomparable without this field.
 */
@Serializable
data class ModelInfo(
    val name: String,
    val path: String,
    val sizeBytes: Long,

    /** Input tensor shapes. Each shape is an ordered list of dimensions (NHWC etc.). */
    val inputShapes: List<List<Int>> = emptyList(),

    /** Output tensor shapes. */
    val outputShapes: List<List<Int>> = emptyList(),

    /** SHA-256 of the model file for reproducibility. Null if hashing was skipped. */
    val checksumSha256: String? = null,
)
