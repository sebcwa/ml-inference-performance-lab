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
 * Polls Android thermal status during a benchmark run.
 *
 * Uses PowerManager.getCurrentThermalStatus() (API 29+); reports UNKNOWN on
 * older devices. Raw temperatures (°C) are not available via public APIs.
 *
 * Run as a coroutine job alongside the benchmark and cancel it when done.
 * Only status *changes* are appended to the event list to keep it compact.
 */
class ThermalCollector(private val context: Context) {

    private val powerManager: PowerManager =
        context.getSystemService(Context.POWER_SERVICE) as PowerManager

    /**
     * Appends a [ThermalEvent] to [events] whenever thermal status changes.
     * Runs until the coroutine is cancelled.
     *
     * @param benchmarkStartMs System.currentTimeMillis() at benchmark start
     * @param iterationProvider optional; correlates events to iteration index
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
