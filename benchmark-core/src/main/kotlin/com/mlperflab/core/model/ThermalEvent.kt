package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Android thermal status classifications as defined by PowerManager.THERMAL_STATUS_*.
 *
 * Raw temperature values (°C) are not reported because they are not reliably
 * accessible via public Android APIs. Thermal status is the canonical public signal.
 */
@Serializable
enum class ThermalStatus {
    /** No thermal anomaly (THERMAL_STATUS_NONE). */
    NONE,

    /** Light throttling (THERMAL_STATUS_LIGHT). */
    LIGHT,

    /** Moderate throttling (THERMAL_STATUS_MODERATE). */
    MODERATE,

    /** Severe throttling (THERMAL_STATUS_SEVERE). */
    SEVERE,

    /** Critical — device may shut down (THERMAL_STATUS_CRITICAL). */
    CRITICAL,

    /** Emergency (THERMAL_STATUS_EMERGENCY). */
    EMERGENCY,

    /** Imminent shutdown (THERMAL_STATUS_SHUTDOWN). */
    SHUTDOWN,

    /** API unavailable or poll failed. */
    UNKNOWN;

    val isThrottling: Boolean get() = this != NONE && this != UNKNOWN

    companion object {
        /** Maps PowerManager int constants to enum (API 29+). */
        fun fromApiLevel(level: Int): ThermalStatus = when (level) {
            0 -> NONE
            1 -> LIGHT
            2 -> MODERATE
            3 -> SEVERE
            4 -> CRITICAL
            5 -> EMERGENCY
            6 -> SHUTDOWN
            else -> UNKNOWN
        }
    }
}

/** A single thermal state observation captured during a benchmark run. */
@Serializable
data class ThermalEvent(
    /** Milliseconds since the benchmark started when this event was recorded. */
    val elapsedMs: Long,

    val thermalStatus: ThermalStatus,

    /** Benchmark iteration index at the time of this observation, if applicable. */
    val iterationIndex: Int? = null,
)
