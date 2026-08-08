package com.mlperflab.android.perfetto

import android.os.Build
import android.os.Trace

/**
 * Thin wrapper around Android's system trace APIs for Perfetto integration.
 *
 * Uses two mechanisms:
 * 1. [android.os.Trace] — available from API 18; captured by `adb shell perfetto`.
 * 2. [androidx.tracing.trace] — additional custom slice support.
 *
 * Trace overhead:
 * - `Trace.beginSection` / `endSection` adds ~1-5μs overhead per call.
 * - This is not recorded inside per-iteration timing; trace calls wrap the
 *   measured window, not individual inferences, to keep measurement clean.
 *
 * How to capture traces:
 *   See docs/perfetto.md for capture commands and Perfetto UI instructions.
 *
 * Trace sections defined here:
 * ```
 * MLProfiler
 *   ├── ModelLoad
 *   ├── DelegateInit
 *   ├── Warmup
 *   ├── BenchmarkRun
 *   │   └── Inference (per-iteration, enabled only when tracing overhead is acceptable)
 *   └── MetricCollection
 * ```
 */
object PerfettoTracer {

    @PublishedApi
    internal const val TAG = "MLProfiler"
    /**
     * Whether per-iteration inference sections should be recorded.
     * Disabled by default to avoid inflating measured inference latency.
     * Enable only when diagnosing backend scheduling behavior.
     */
    var recordPerIterationSlices: Boolean = false

    /** Returns true if Trace.isEnabled() or tracing is plausibly available. */
    val isAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2

    fun beginModelLoad() = safeBegin("$TAG.ModelLoad")
    fun endModelLoad() = safeEnd()

    fun beginDelegateInit(backendName: String) = safeBegin("$TAG.DelegateInit.$backendName")
    fun endDelegateInit() = safeEnd()

    fun beginWarmup() = safeBegin("$TAG.Warmup")
    fun endWarmup() = safeEnd()

    fun beginBenchmarkRun(backendName: String) = safeBegin("$TAG.BenchmarkRun.$backendName")
    fun endBenchmarkRun() = safeEnd()

    /** Per-iteration slice — call only if [recordPerIterationSlices] is true. */
    fun beginInference(iteration: Int) {
        if (recordPerIterationSlices) {
            safeBegin("$TAG.Inference[$iteration]")
        }
    }

    fun endInference() {
        if (recordPerIterationSlices) {
            safeEnd()
        }
    }

    fun beginMetricCollection() = safeBegin("$TAG.MetricCollection")
    fun endMetricCollection() = safeEnd()

    /** Inline helper for wrapping a block with a trace section. */
    inline fun <T> section(name: String, block: () -> T): T {
        val sectionName = "$TAG.$name"
        if (isAvailable) Trace.beginSection(sectionName.take(127))
        return try {
            block()
        } finally {
            if (isAvailable) Trace.endSection()
        }
    }

    @PublishedApi
    internal fun safeBegin(section: String) {
        if (isAvailable) {
            Trace.beginSection(section.take(127))
        }
    }

    @PublishedApi
    internal fun safeEnd() {
        if (isAvailable) {
            Trace.endSection()
        }
    }
}
