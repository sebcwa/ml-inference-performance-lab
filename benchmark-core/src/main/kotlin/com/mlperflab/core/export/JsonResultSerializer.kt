package com.mlperflab.core.export

import com.mlperflab.core.model.BenchmarkResult
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Serializes [BenchmarkResult] to and from JSON. */
object JsonResultSerializer {

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun toJson(result: BenchmarkResult): String = json.encodeToString(result)

    fun fromJson(jsonString: String): BenchmarkResult = json.decodeFromString(jsonString)

    fun toJsonList(results: List<BenchmarkResult>): String = json.encodeToString(results)

    fun fromJsonList(jsonString: String): List<BenchmarkResult> = json.decodeFromString(jsonString)
}
