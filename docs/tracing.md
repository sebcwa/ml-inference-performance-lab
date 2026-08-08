# Tracing

The app emits named ATrace sections that appear as slices in a Perfetto trace.
Capturing a system trace lets you correlate benchmark windows with CPU scheduling,
CPU frequency, and other system events.

## Trace sections emitted

| Section | When |
|---|---|
| `MLProfiler.ModelLoad` | During `TFLiteBackend.initialize()` |
| `MLProfiler.DelegateInit.{Backend}` | During delegate setup |
| `MLProfiler.Warmup` | During warmup iterations |
| `MLProfiler.BenchmarkRun.{Backend}` | During measured iterations |

Per-iteration slices (`MLProfiler.Inference[N]`) are available but disabled by
default. Enable via `PerfettoTracer.recordPerIterationSlices = true` for diagnostic
sessions only â€” the overhead affects latency measurements.

---

## Capturing a trace

While the benchmark is running on the device:

```bash
adb shell perfetto \
  -o /data/misc/perfetto-traces/mlperf.pftrace \
  -t 60s \
  atrace:gfx,view,binder_driver,freq,sched,am
```

Pull and open:

```bash
adb pull /data/misc/perfetto-traces/mlperf.pftrace .
# Open at https://ui.perfetto.dev (no upload â€” runs in-browser)
```

---

## What to look for

**Benchmark window:** Find the `MLProfiler.BenchmarkRun.*` slice. This is the
measured window. Latency statistics cover only what is inside this slice.

**Warmup vs measured:** The `MLProfiler.Warmup` slice precedes the benchmark run.
Any shader compilation or cache warming should complete within it.

**CPU frequency:** With the `freq` atrace category, the trace shows CPU clock speed.
A visible drop in frequency during the benchmark run corresponds to thermal throttling
and explains a rising latency time series.

**Scheduling delays:** With `sched`, look for gaps between the benchmark thread going
runnable and actually running. Large gaps indicate scheduler contention.

---

## Overhead

Per-iteration trace sections are disabled by default to avoid skewing measurements.
The section-level markers (model load, warmup, benchmark run) occur outside the
inference timing loop and do not affect latency statistics. The actual overhead of
`Trace.beginSection()` on a given device has not been measured as part of this project.


---
