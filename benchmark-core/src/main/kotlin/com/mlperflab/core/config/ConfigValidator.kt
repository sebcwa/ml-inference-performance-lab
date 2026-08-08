package com.mlperflab.core.config

import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.WorkloadMode

/** Result of configuration validation. */
sealed class ValidationResult {
    object Valid : ValidationResult()
    data class Invalid(val errors: List<String>) : ValidationResult() {
        override fun toString(): String = "Invalid configuration:\n" + errors.joinToString("\n") { "  • $it" }
    }
}

/**
 * Validates [BenchmarkConfig] instances before any benchmark execution begins.
 *
 * All errors are collected and returned together so the user can fix all
 * problems in one pass rather than encountering them sequentially at runtime.
 */
object ConfigValidator {

    fun validate(config: BenchmarkConfig): ValidationResult {
        val errors = mutableListOf<String>()

        if (config.benchmarkId.isBlank()) {
            errors += "benchmarkId must not be blank."
        }

        if (config.modelPath.isBlank()) {
            errors += "modelPath must not be blank."
        }

        if (config.modelName.isBlank()) {
            errors += "modelName must not be blank."
        }

        if (config.warmupIterations < 0) {
            errors += "warmupIterations must be >= 0, got ${config.warmupIterations}."
        }

        if (config.measuredIterations < 1 &&
            config.workloadMode != WorkloadMode.SUSTAINED_DURATION
        ) {
            errors += "measuredIterations must be >= 1 for ${config.workloadMode} mode, got ${config.measuredIterations}."
        }

        if (config.workloadMode == WorkloadMode.SUSTAINED_DURATION && config.durationSeconds < 1) {
            errors += "durationSeconds must be >= 1 for SUSTAINED_DURATION mode, got ${config.durationSeconds}."
        }

        if (config.cpuThreadCount < 1) {
            errors += "cpuThreadCount must be >= 1, got ${config.cpuThreadCount}."
        }
        if (config.cpuThreadCount > 64) {
            errors += "cpuThreadCount > 64 is likely a configuration error, got ${config.cpuThreadCount}."
        }

        if (config.inputShape.any { it < 1 }) {
            errors += "inputShape dimensions must all be >= 1, got ${config.inputShape}."
        }

        if (config.inputGenerationSeed < 0) {
            errors += "inputGenerationSeed must be >= 0, got ${config.inputGenerationSeed}."
        }

        return if (errors.isEmpty()) ValidationResult.Valid else ValidationResult.Invalid(errors)
    }

    /** Convenience: throw [IllegalArgumentException] if config is invalid. */
    fun validateOrThrow(config: BenchmarkConfig) {
        when (val result = validate(config)) {
            is ValidationResult.Valid -> Unit
            is ValidationResult.Invalid -> throw IllegalArgumentException(result.toString())
        }
    }
}
