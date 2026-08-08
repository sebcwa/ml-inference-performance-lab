package com.mlperflab.core.config

import com.google.common.truth.Truth.assertThat
import com.mlperflab.core.model.BackendType
import com.mlperflab.core.model.BenchmarkConfig
import com.mlperflab.core.model.WorkloadMode
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ConfigValidatorTest {

    private fun validConfig() = BenchmarkConfig(
        benchmarkId = "test-001",
        modelPath = "models/test.tflite",
        modelName = "TestModel",
        backend = BackendType.CPU,
        warmupIterations = 5,
        measuredIterations = 10,
        cpuThreadCount = 2,
        inputShape = listOf(1, 224, 224, 3),
    )

    @Test
    fun `valid config passes validation`() {
        val result = ConfigValidator.validate(validConfig())
        assertThat(result).isInstanceOf(ValidationResult.Valid::class.java)
    }

    @Test
    fun `blank benchmarkId produces error`() {
        val config = validConfig().copy(benchmarkId = "")
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors).hasSize(1)
        assertThat(result.errors[0]).contains("benchmarkId")
    }

    @Test
    fun `blank modelPath produces error`() {
        val config = validConfig().copy(modelPath = "")
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("modelPath") }).isTrue()
    }

    @Test
    fun `negative warmupIterations produces error`() {
        val config = validConfig().copy(warmupIterations = -1)
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("warmupIterations") }).isTrue()
    }

    @Test
    fun `zero measuredIterations in FIXED_ITERATION mode produces error`() {
        val config = validConfig().copy(measuredIterations = 0, workloadMode = WorkloadMode.FIXED_ITERATION)
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("measuredIterations") }).isTrue()
    }

    @Test
    fun `zero durationSeconds in SUSTAINED_DURATION mode produces error`() {
        val config = validConfig().copy(workloadMode = WorkloadMode.SUSTAINED_DURATION, durationSeconds = 0)
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("durationSeconds") }).isTrue()
    }

    @Test
    fun `zero cpuThreadCount produces error`() {
        val config = validConfig().copy(cpuThreadCount = 0)
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("cpuThreadCount") }).isTrue()
    }

    @Test
    fun `inputShape with zero dimension produces error`() {
        val config = validConfig().copy(inputShape = listOf(1, 0, 224, 3))
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.any { it.contains("inputShape") }).isTrue()
    }

    @Test
    fun `multiple errors are collected together`() {
        val config = validConfig().copy(benchmarkId = "", modelPath = "", cpuThreadCount = 0)
        val result = ConfigValidator.validate(config) as ValidationResult.Invalid
        assertThat(result.errors.size).isAtLeast(3)
    }

    @Test
    fun `validateOrThrow throws IllegalArgumentException for invalid config`() {
        val config = validConfig().copy(benchmarkId = "")
        assertThrows<IllegalArgumentException> {
            ConfigValidator.validateOrThrow(config)
        }
    }

    @Test
    fun `validateOrThrow does not throw for valid config`() {
        ConfigValidator.validateOrThrow(validConfig())
    }

    @Test
    fun `warmup of zero is valid`() {
        val config = validConfig().copy(warmupIterations = 0)
        assertThat(ConfigValidator.validate(config)).isInstanceOf(ValidationResult.Valid::class.java)
    }

    @Test
    fun `SUSTAINED_DURATION with durationSeconds 1 is valid`() {
        val config = validConfig().copy(
            workloadMode = WorkloadMode.SUSTAINED_DURATION,
            durationSeconds = 1,
        )
        assertThat(ConfigValidator.validate(config)).isInstanceOf(ValidationResult.Valid::class.java)
    }
}
