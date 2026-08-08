package com.mlperflab.android.metrics

import android.os.Debug
import com.mlperflab.core.model.MemoryMetrics

/**
 * Process memory snapshot using public Android/JVM APIs.
 *
 * These are process-level measurements. GPU/NPU memory is not accessible
 * via public APIs and is not reported.
 *
 * Do not call from inside inference timing loops; /proc reads add latency.
 */
object MemoryCollector {

    /** Returns a snapshot of current process memory. */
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

    /** /proc/self/smaps_rollup Pss field in kB; null if the file is unreadable. */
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

    /** /proc/self/status VmPeak field in kB; null if the file is unreadable. */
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
