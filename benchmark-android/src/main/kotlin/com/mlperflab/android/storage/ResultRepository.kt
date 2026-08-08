package com.mlperflab.android.storage

import android.content.Context
import com.mlperflab.core.export.CsvResultSerializer
import com.mlperflab.core.export.JsonResultSerializer
import com.mlperflab.core.model.BenchmarkResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Local filesystem storage for benchmark results.
 *
 * Results are stored in the app's files directory under `benchmark-results/`.
 * Each run produces a JSON file (full detail) and is appended to a rolling CSV.
 *
 * No network access, remote database, or cloud sync is involved.
 *
 * File naming convention:
 *   {modelName}_{device}_{backend}_{timestamp}.json
 *
 * Example:
 *   mobilenetv3_Pixel9_NNAPI_2026-08-08T12-00-00.json
 */
class ResultRepository(context: Context) {

    private val resultsDir = File(context.filesDir, "benchmark-results").also { it.mkdirs() }
    private val csvFile = File(resultsDir, "all-results.csv")

    /** Save a single result as JSON and append a row to the rolling CSV. */
    suspend fun save(result: BenchmarkResult): File = withContext(Dispatchers.IO) {
        val jsonFile = File(resultsDir, buildFileName(result))
        jsonFile.writeText(JsonResultSerializer.toJson(result))

        appendToCsv(result)

        jsonFile
    }

    /** Load all previously saved results from the results directory. */
    suspend fun loadAll(): List<BenchmarkResult> = withContext(Dispatchers.IO) {
        resultsDir.listFiles { f -> f.extension == "json" }
            ?.mapNotNull { file ->
                try {
                    JsonResultSerializer.fromJson(file.readText())
                } catch (_: Exception) {
                    null  // Silently skip corrupt result files
                }
            }
            ?.sortedByDescending { it.timestamp }
            ?: emptyList()
    }

    /** Load a single result by its JSON file name. */
    suspend fun loadByFileName(fileName: String): BenchmarkResult? = withContext(Dispatchers.IO) {
        val file = File(resultsDir, fileName)
        if (!file.exists()) return@withContext null
        try {
            JsonResultSerializer.fromJson(file.readText())
        } catch (_: Exception) {
            null
        }
    }

    /** Delete all saved results. Irreversible. */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        resultsDir.listFiles()?.forEach { it.delete() }
    }

    /** Export all results as a single CSV file to the given destination. */
    suspend fun exportCsv(destination: File): File = withContext(Dispatchers.IO) {
        val results = loadAll()
        destination.writeText(CsvResultSerializer.toCsv(results))
        destination
    }

    fun getResultsDirectory(): File = resultsDir

    private fun buildFileName(result: BenchmarkResult): String {
        val timestamp = LocalDateTime.now()
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss"))
        val model = result.modelInfo.name.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val device = result.deviceInfo.model.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val backend = result.backendType.name
        return "${model}_${device}_${backend}_${timestamp}.json"
    }

    private fun appendToCsv(result: BenchmarkResult) {
        if (!csvFile.exists()) {
            csvFile.writeText(CsvResultSerializer.toHeader() + "\n")
        }
        csvFile.appendText(CsvResultSerializer.toCsvRow(result) + "\n")
    }
}
