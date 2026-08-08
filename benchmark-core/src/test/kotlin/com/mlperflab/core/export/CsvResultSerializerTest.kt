package com.mlperflab.core.export

import com.google.common.truth.Truth.assertThat
import com.mlperflab.core.model.*
import org.junit.jupiter.api.Test

class CsvResultSerializerTest {

    private fun makeResult(
        benchmarkId: String = "csv-test-001",
        backend: BackendType = BackendType.CPU,
        p50: Double = 10.0,
    ) = BenchmarkResult(
        benchmarkId = benchmarkId,
        timestamp = "2026-08-08T12:00:00Z",
        modelInfo = ModelInfo("TestModel", "test.tflite", 1000L),
        deviceInfo = DeviceInfo("Test", "Device", "14", 34, "arm64-v8a", listOf("arm64-v8a")),
        config = BenchmarkConfig(
            benchmarkId = benchmarkId, modelPath = "test.tflite", modelName = "TestModel", backend = backend,
        ),
        backendType = backend,
        modelLoadMs = 50L,
        warmupDurationMs = 100L,
        latencyStats = LatencyStats(
            samples = listOf(p50), minMs = p50, maxMs = p50, meanMs = p50,
            medianMs = p50, p50Ms = p50, p90Ms = p50, p95Ms = p50, p99Ms = p50,
            standardDeviationMs = 0.0, coefficientOfVariation = 0.0, p99ToP50Ratio = 1.0,
        ),
        throughput = ThroughputMetrics(100.0, 1, 10L),
    )

    @Test
    fun `CSV header contains expected column names`() {
        val header = CsvResultSerializer.toHeader()
        assertThat(header).contains("benchmarkId")
        assertThat(header).contains("p50Ms")
        assertThat(header).contains("p99Ms")
        assertThat(header).contains("backend")
        assertThat(header).contains("inferencesPerSecond")
    }

    @Test
    fun `single result CSV contains benchmarkId`() {
        val csv = CsvResultSerializer.toCsv(listOf(makeResult("my-bench-id")))
        assertThat(csv).contains("my-bench-id")
    }

    @Test
    fun `multi-result CSV has header and one row per result`() {
        val results = listOf(
            makeResult("r1", BackendType.CPU),
            makeResult("r2", BackendType.GPU),
            makeResult("r3", BackendType.NNAPI),
        )
        val csv = CsvResultSerializer.toCsv(results)
        val lines = csv.trim().lines()
        assertThat(lines).hasSize(4) // header + 3 rows
    }

    @Test
    fun `CSV row contains backend name`() {
        val row = CsvResultSerializer.toCsvRow(makeResult(backend = BackendType.NNAPI))
        assertThat(row).contains("NNAPI")
    }

    @Test
    fun `string with comma is quoted in CSV`() {
        val result = makeResult().copy(
            modelInfo = ModelInfo("Model, With Comma", "test.tflite", 1000L)
        )
        val row = CsvResultSerializer.toCsvRow(result)
        assertThat(row).contains("\"Model, With Comma\"")
    }

    @Test
    fun `p50 value appears in CSV row`() {
        val row = CsvResultSerializer.toCsvRow(makeResult(p50 = 12.3456))
        assertThat(row).contains("12.3456")
    }
}
