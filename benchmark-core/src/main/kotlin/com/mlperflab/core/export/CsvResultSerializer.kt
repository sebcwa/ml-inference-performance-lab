package com.mlperflab.core.export

import com.mlperflab.core.model.BenchmarkResult

/**
 * Serializes [BenchmarkResult] to CSV for use in spreadsheet tools and
 * quick cross-run comparisons.
 *
 * One row per result. The [samples] field is omitted from CSV because it
 * would make the file impractical; use JSON export for full detail.
 */
object CsvResultSerializer {

    private val HEADER = listOf(
        "benchmarkId", "timestamp", "schemaVersion",
        "model", "modelSizeBytes",
        "device", "androidVersion", "apiLevel", "abi",
        "backend", "backendConfig",
        "warmupIterations", "measuredIterations", "workloadMode",
        "cpuThreads",
        "modelLoadMs", "delegateInitMs", "warmupDurationMs",
        "minMs", "meanMs", "medianMs", "p50Ms", "p90Ms", "p95Ms", "p99Ms",
        "stddevMs", "coefficientOfVariation", "p99ToP50Ratio",
        "inferencesPerSecond",
        "memoryNativeHeapBytes", "memoryJavaHeapBytes",
        "sustainedDegradationPct",
        "thermalEventCount",
        "status", "errorMessage",
    ).joinToString(",")

    fun toHeader(): String = HEADER

    fun toCsvRow(result: BenchmarkResult): String {
        val fields = listOf(
            result.benchmarkId.escapeCsv(),
            result.timestamp.escapeCsv(),
            result.schemaVersion.toString(),
            result.modelInfo.name.escapeCsv(),
            result.modelInfo.sizeBytes.toString(),
            "${result.deviceInfo.manufacturer} ${result.deviceInfo.model}".escapeCsv(),
            result.deviceInfo.androidVersion.escapeCsv(),
            result.deviceInfo.apiLevel.toString(),
            result.deviceInfo.abi.escapeCsv(),
            result.backendType.name,
            result.backendConfiguration.entries.joinToString(";") { "${it.key}=${it.value}" }.escapeCsv(),
            result.config.warmupIterations.toString(),
            result.config.measuredIterations.toString(),
            result.config.workloadMode.name,
            result.config.cpuThreadCount.toString(),
            result.modelLoadMs.toString(),
            result.delegateInitMs?.toString() ?: "",
            result.warmupDurationMs.toString(),
            result.latencyStats.minMs.format(),
            result.latencyStats.meanMs.format(),
            result.latencyStats.medianMs.format(),
            result.latencyStats.p50Ms.format(),
            result.latencyStats.p90Ms.format(),
            result.latencyStats.p95Ms.format(),
            result.latencyStats.p99Ms.format(),
            result.latencyStats.standardDeviationMs.format(),
            result.latencyStats.coefficientOfVariation.format(),
            result.latencyStats.p99ToP50Ratio.format(),
            result.throughput.inferencesPerSecond.format(),
            result.memoryMetrics?.nativeHeapAllocatedBytes?.toString() ?: "",
            result.memoryMetrics?.javaHeapUsedBytes?.toString() ?: "",
            result.sustainedPerformance?.degradationPercent?.format() ?: "",
            result.thermalEvents.size.toString(),
            result.status.name,
            result.errorMessage?.escapeCsv() ?: "",
        )
        return fields.joinToString(",")
    }

    fun toCsv(results: List<BenchmarkResult>): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        results.forEach { sb.appendLine(toCsvRow(it)) }
        return sb.toString()
    }

    private fun String.escapeCsv(): String {
        return if (contains(',') || contains('"') || contains('\n')) {
            "\"" + replace("\"", "\"\"") + "\""
        } else this
    }

    private fun Double.format(): String = "%.4f".format(this)
}
