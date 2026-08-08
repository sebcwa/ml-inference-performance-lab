package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Execution backend types supported by the benchmark engine.
 *
 * FAKE is used exclusively in automated tests to provide deterministic
 * latency sequences without requiring hardware.
 */
@Serializable
enum class BackendType(val displayName: String) {
    CPU("CPU / XNNPACK"),
    GPU("GPU Delegate"),
    NNAPI("NNAPI"),
    FAKE("Fake (Test Only)");

    companion object {
        fun fromString(value: String): BackendType =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
                ?: throw IllegalArgumentException(
                    "Unknown backend type: '$value'. Valid values: ${entries.map { it.name }}"
                )
    }
}
