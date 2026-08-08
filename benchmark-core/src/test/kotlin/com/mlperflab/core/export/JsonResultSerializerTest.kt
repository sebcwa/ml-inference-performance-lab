package com.mlperflab.core.export

import com.google.common.truth.Truth.assertThat
import com.mlperflab.core.model.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class JsonResultSerializerTest {

    private fun sampleResult() = BenchmarkResult(
        benchmarkId = "test-001",
        timestamp = "2026-08-08T12:00:00Z",
        modelInfo = ModelInfo("MobileNetV3", "models/mn3.tflite", 4_000_000L),
        deviceInfo = DeviceInfo(
            manufacturer = "Google",
            model = "Pixel 9",
            androidVersion = "15",
            apiLevel = 35,
            abi = "arm64-v8a",
            supportedAbis = listOf("arm64-v8a"),
            socModel = "Tensor G4",
        ),
        config = BenchmarkConfig(
            benchmarkId = "test-001",
            modelPath = "models/mn3.tflite",
            modelName = "MobileNetV3",
            backend = BackendType.CPU,
        ),
        backendType = BackendType.CPU,
        modelLoadMs = 120L,
        warmupDurationMs = 250L,
        latencyStats = LatencyStats(
            samples = listOf(10.0, 11.0, 12.0),
            minMs = 10.0, maxMs = 12.0, meanMs = 11.0,
            medianMs = 11.0, p50Ms = 11.0, p90Ms = 12.0, p95Ms = 12.0, p99Ms = 12.0,
            standardDeviationMs = 0.816, coefficientOfVariation = 0.074, p99ToP50Ratio = 1.09,
        ),
        throughput = ThroughputMetrics(90.0, 3, 33L),
    )

    @Test
    fun `serialization round-trip preserves benchmarkId`() {
        val original = sampleResult()
        val json = JsonResultSerializer.toJson(original)
        val deserialized = JsonResultSerializer.fromJson(json)
        assertThat(deserialized.benchmarkId).isEqualTo(original.benchmarkId)
    }

    @Test
    fun `serialization round-trip preserves latency stats`() {
        val original = sampleResult()
        val json = JsonResultSerializer.toJson(original)
        val deserialized = JsonResultSerializer.fromJson(json)
        assertThat(deserialized.latencyStats.p50Ms).isEqualTo(original.latencyStats.p50Ms)
        assertThat(deserialized.latencyStats.p99Ms).isEqualTo(original.latencyStats.p99Ms)
        assertThat(deserialized.latencyStats.samples).isEqualTo(original.latencyStats.samples)
    }

    @Test
    fun `serialization round-trip preserves schema version`() {
        val original = sampleResult()
        val json = JsonResultSerializer.toJson(original)
        val deserialized = JsonResultSerializer.fromJson(json)
        assertThat(deserialized.schemaVersion).isEqualTo(1)
    }

    @Test
    fun `JSON output is valid JSON string (non-empty)`() {
        val json = JsonResultSerializer.toJson(sampleResult())
        assertThat(json).isNotEmpty()
        assertThat(json).startsWith("{")
    }

    @Test
    fun `JSON contains benchmarkId field`() {
        val json = JsonResultSerializer.toJson(sampleResult())
        assertThat(json).contains("\"benchmarkId\"")
        assertThat(json).contains("test-001")
    }

    @Test
    fun `list serialization round-trip works`() {
        val results = listOf(sampleResult(), sampleResult().copy(benchmarkId = "test-002"))
        val json = JsonResultSerializer.toJsonList(results)
        val deserialized = JsonResultSerializer.fromJsonList(json)
        assertThat(deserialized).hasSize(2)
        assertThat(deserialized[1].benchmarkId).isEqualTo("test-002")
    }

    @Test
    fun `deserializing malformed JSON throws exception`() {
        assertThrows<Exception> {
            JsonResultSerializer.fromJson("not valid json")
        }
    }

    @Test
    fun `null optional fields are excluded from JSON output`() {
        val result = sampleResult()  // memoryMetrics is null
        val json = JsonResultSerializer.toJson(result)
        assertThat(json).doesNotContain("\"memoryMetrics\"")
    }
}
