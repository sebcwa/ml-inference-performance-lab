# Perfetto Integration

## Overview

ML Inference Performance Lab integrates with [Perfetto](https://perfetto.dev/) via
Android's `android.os.Trace` API (ATrace). This allows benchmarks to be correlated with
system-level trace events including CPU scheduling, GPU activity, memory events, and
power management.

Perfetto is a production-quality trace collection and analysis platform used internally
at Google. Using it for ML inference benchmarking enables genuinely deep performance
investigation beyond simple timing numbers.

---

## How It Works

Trace sections are inserted at key points using `android.os.Trace.beginSection()` /
`endSection()`. These become slices in a Perfetto trace, associated with the process
and visible in the Perfetto UI.

```
MLProfiler.ModelLoad
MLProfiler.DelegateInit.GPU
MLProfiler.Warmup
MLProfiler.BenchmarkRun.GPU
MLProfiler.MetricCollection
```

Per-iteration `MLProfiler.Inference[N]` slices can be enabled via
`PerfettoTracer.recordPerIterationSlices = true`, but are **disabled by default** to
avoid inflating measured inference latency.

---

## Capturing a Trace

### Prerequisites

```bash
adb devices   # Confirm device is connected
adb root      # Required for full system trace on non-production builds
```

### Capture command

```bash
adb shell perfetto \
  -c - --txt \
  -o /data/misc/perfetto-traces/mlperflab.perfetto-trace \
<<'EOF'
buffers: {
  size_kb: 63488
  fill_policy: RING_BUFFER
}
data_sources: {
  config {
    name: "linux.ftrace"
    ftrace_config {
      ftrace_events: "sched/sched_switch"
      ftrace_events: "sched/sched_waking"
      ftrace_events: "power/cpu_frequency"
      ftrace_events: "power/cpu_idle"
      atrace_categories: "view"
      atrace_categories: "am"
      atrace_apps: "com.mlperflab.app"
    }
  }
}
data_sources: {
  config {
    name: "android.gpu.memory"
  }
}
data_sources: {
  config {
    name: "android.power"
    android_power_config {
      battery_poll_ms: 1000
      collect_power_rails: true
    }
  }
}
duration_ms: 30000
EOF
```

### Pull the trace

```bash
adb pull /data/misc/perfetto-traces/mlperflab.perfetto-trace ./traces/
```

### Open in Perfetto UI

1. Go to https://ui.perfetto.dev/
2. Click **Open trace file**
3. Select the `.perfetto-trace` file

---

## Interpreting the Trace

### Key tracks to examine

| Track | What to look for |
|---|---|
| `com.mlperflab.app` slices | Custom MLProfiler sections |
| CPU frequency | Throttling under sustained load |
| GPU memory | Memory growth during inference |
| `sched_switch` | Preemption of the benchmark thread |
| Power rails | Energy consumed per inference phase |

### Correlating latency spikes

Search for `MLProfiler.BenchmarkRun` slices and look for:
- Long gaps between inference slices (scheduler preemption)
- CPU frequency drops coinciding with latency spikes (thermal throttling)
- GPU memory events during inference (allocation stalls)

---

## Trace File Naming

Generated trace files follow this convention:

```
{ModelName}_{DeviceModel}_{Backend}_{Timestamp}.perfetto-trace
```

Example:
```
MobileNetV1_Pixel9_NNAPI_2026-08-08T12-00-00.perfetto-trace
```

---

## Overhead Measurement

To measure tracing overhead, run the same benchmark configuration twice:

1. Without tracing (`enablePerfettoTracing: false`)
2. With tracing (`enablePerfettoTracing: true`)

Compare P50 and P99. If tracing adds >1% to P50, disable per-iteration slices
(`recordPerIterationSlices = false`).

---

## Resources

- [Perfetto documentation](https://perfetto.dev/docs/)
- [Android ATrace guide](https://developer.android.com/topic/performance/tracing)
- [Perfetto UI](https://ui.perfetto.dev/)
