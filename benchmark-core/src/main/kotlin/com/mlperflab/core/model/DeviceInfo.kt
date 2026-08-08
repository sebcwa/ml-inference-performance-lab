package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Static device characteristics captured at benchmark start.
 *
 * Fields that cannot be reliably determined without privileged access are nullable
 * and documented accordingly.
 */
@Serializable
data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,

    /** Primary ABI of the running process (e.g. "arm64-v8a"). */
    val abi: String,

    /** All ABIs supported by this device. */
    val supportedAbis: List<String>,

    /**
     * Total system RAM in bytes, from ActivityManager.MemoryInfo.
     * Null if the API call fails.
     */
    val totalRamBytes: Long? = null,

    /**
     * SoC model string, if readable. Typically from
     * Build.SOC_MODEL (API 31+) or system properties.
     * Null on older APIs or restricted builds.
     */
    val socModel: String? = null,

    /** Build fingerprint for precise device/firmware identification. */
    val fingerprint: String = "",

    /** Hardware string from Build.HARDWARE. */
    val hardware: String = "",
)
