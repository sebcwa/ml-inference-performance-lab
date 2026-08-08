package com.mlperflab.android.metrics

import android.os.Debug
import com.mlperflab.core.model.MemoryMetrics

/**
 * Collects process memory metrics using public Android/JVM APIs.
 *
 * Metrics are soft measurements derived from the JVM runtime and Android
 * Debug class — they reflect the process-level view, not hardware-level
 * memory bus or dedicated SRAM usage.
 *
 * Android does not provide reliable public APIs for GPU/NPU memory usage.
 * Those metrics are omitted rather than estimated.
 */
object MemoryCollector {

    /**
     * Collect a snapshot of current process memory.
     *
     * Safe to call from any thread. Should NOT be called inside inference
     * timing loops as it can add measurable overhead.
     */
    fun collect(): MemoryMetrics {
        val runtime = Runtime.getRuntime()
        val javaHeapUsed = runtime.totalMemory() - runtime.freeMemory()
        val javaHeapMax = runtime.maxMemory()
        val nativeHeapAllocated = Debug.getNativeHeapAllocatedSize()

        return MemoryMetrics(
            javaHeapUsedBytes = javaHeapUsed,
            javaHeapMaxBytes = javaHeapMax,
            nativeHeapAllocatedBytes = nativeHeapAllocated,
            totalPssKb = readPssFromProc(),
            peakRssKb = readPeakRssFromProc(),
        )
    }

    /**
     * Read Proportional Set Size from /proc/self/smaps_rollup.
     * Available on Android 4.4+ with sufficient permissions; null otherwise.
     */
    private fun readPssFromProc(): Long? = try {
        val smapsRollup = java.io.File("/proc/self/smaps_rollup")
        if (smapsRollup.exists()) {
            smapsRollup.readLines()
                .firstOrNull { it.startsWith("Pss:") }
                ?.split("\\s+".toRegex())
                ?.getOrNull(1)
                ?.toLongOrNull()
        } else null
    } catch (_: Exception) {
        null
    }

    /**
     * Read peak resident set size from /proc/self/status (VmPeak in kB).
     */
    private fun readPeakRssFromProc(): Long? = try {
        val statusFile = java.io.File("/proc/self/status")
        if (statusFile.exists()) {
            statusFile.readLines()
                .firstOrNull { it.startsWith("VmPeak:") }
                ?.split("\\s+".toRegex())
                ?.getOrNull(1)
                ?.toLongOrNull()
        } else null
    } catch (_: Exception) {
        null
    }
}
