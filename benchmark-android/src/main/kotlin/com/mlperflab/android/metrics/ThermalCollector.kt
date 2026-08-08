package com.mlperflab.android.metrics

import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.mlperflab.core.model.ThermalEvent
import com.mlperflab.core.model.ThermalStatus
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Monitors Android thermal status during a benchmark run.
 *
 * Uses [PowerManager.getCurrentThermalStatus] (API 29+). On older devices,
 * UNKNOWN is reported for all observations.
 *
 * Raw temperature values (°C) are NOT reported. The public Android API does
 * not expose reliable per-sensor temperatures without privileged access.
 * [ThermalStatus] classifications are the canonical public thermal signal.
 *
 * Usage:
 * ```kotlin
 * val collector = ThermalCollector(context)
 * val job = launch { collector.startMonitoring(startMs, events) }
 * // ... run benchmark ...
 * job.cancel()
 * ```
 */
class ThermalCollector(private val context: Context) {

    private val powerManager: PowerManager =
        context.getSystemService(Context.POWER_SERVICE) as PowerManager

    /**
     * Continuously poll thermal status until the coroutine is cancelled.
     *
     * @param benchmarkStartMs  System.currentTimeMillis() when the benchmark began.
     * @param events            Mutable list to append events to.
     * @param pollIntervalMs    How often to poll (default: 2 seconds).
     * @param iterationProvider Optional: returns the current iteration index for correlation.
     */
    suspend fun startMonitoring(
        benchmarkStartMs: Long,
        events: MutableList<ThermalEvent>,
        pollIntervalMs: Long = 2_000L,
        iterationProvider: (() -> Int)? = null,
    ) {
        var lastStatus: ThermalStatus? = null

        while (currentCoroutineContext().isActive) {
            val currentStatus = currentThermalStatus()
            val elapsedMs = System.currentTimeMillis() - benchmarkStartMs

            // Record only when status changes (plus initial observation)
            if (currentStatus != lastStatus) {
                events.add(
                    ThermalEvent(
                        elapsedMs = elapsedMs,
                        thermalStatus = currentStatus,
                        iterationIndex = iterationProvider?.invoke(),
                    )
                )
                lastStatus = currentStatus
            }

            delay(pollIntervalMs)
        }
    }

    /** Single-shot thermal status poll. */
    fun currentThermalStatus(): ThermalStatus {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ThermalStatus.fromApiLevel(powerManager.currentThermalStatus)
        } else {
            ThermalStatus.UNKNOWN
        }
    }
}
