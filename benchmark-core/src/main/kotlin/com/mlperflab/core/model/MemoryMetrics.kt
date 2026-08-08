package com.mlperflab.core.model

import kotlinx.serialization.Serializable

/**
 * Process memory measurements collected at a point in time.
 *
 * All values reflect the benchmark process. These are soft measurements derived
 * from /proc/meminfo and the Android Runtime — not hardware-level profiling.
 */
@Serializable
data class MemoryMetrics(
    /** Java heap currently in use by the runtime (bytes). */
    val javaHeapUsedBytes: Long,

    /** Maximum Java heap available to the process (bytes). */
    val javaHeapMaxBytes: Long,

    /** Native heap currently allocated (bytes). Includes TFLite allocations. */
    val nativeHeapAllocatedBytes: Long,

    /**
     * Proportional Set Size in KB from /proc/{pid}/smaps_rollup, if readable.
     * Null when the file is inaccessible (requires sufficient system permissions).
     */
    val totalPssKb: Long? = null,

    /**
     * Peak RSS observed during this benchmark run, if measureable.
     * Obtained from /proc/{pid}/status on Linux/Android (VmPeak).
     */
    val peakRssKb: Long? = null,
)
