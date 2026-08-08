# Benchmark Methodology

This document describes how benchmarks are structured, what is measured, what is
excluded, and the known limitations of each measurement. The goal is to make every
number in a benchmark result traceable to a specific implementation decision.

---

## Warmup

### Why warmup matters

Inference backends exhibit qualitatively different behavior before and after warmup:

- **CPU (XNNPACK):** JIT compilation and cache warming occur in early iterations.
- **GPU delegate:** Shader/kernel compilation happens at first inference. On Qualcomm
  Adreno GPUs, this can add 100–500ms to the first inference.
- **NNAPI:** Driver compilation and operator placement decisions occur at initialization.

If warmup is not performed, these one-time costs contaminate the measured latency
distribution and produce misleading results.

### How we implement it

```
warmupIterations: 25  (default)
```

Warmup iterations are executed before measurement begins. They are not included in
any latency statistics. The total warmup duration is recorded separately in the result
(`warmupDurationMs`).

### Warmup count selection

- Short models (<5ms): 25 warmup iterations are sufficient.
- GPU-heavy models: Increase to 50+ to ensure shader compilation completes.
- NNAPI: 25-50 iterations to stabilize operator placement.

---

## Timing Methodology

### Measurement granularity

Each inference is timed individually using `System.nanoTime()` converted to milliseconds
with double precision:

```kotlin
val startNs = System.nanoTime()
interpreter.run(input, output)
val durationMs = (System.nanoTime() - startNs) / 1_000_000.0
```

`System.nanoTime()` provides sub-microsecond resolution and is not affected by
wall-clock adjustments. It is the correct choice for performance measurement on Android.

### What is measured

- **Inference latency** = time from `interpreter.run()` call to return.
- This includes synchronization with accelerator hardware where applicable.
- This **excludes**: input preparation, output post-processing, memory allocation,
  and framework overhead between iterations.

### What is NOT in the timing

- Input buffer generation (performed once before measurement loop).
- Output buffer reading (not performed during measurement).
- Memory metric collection (polled between iterations, not inside them).

---

## Percentile Calculation

### Method: Nearest rank (ceiling-based ordinal)

Given N sorted samples and percentile P in [0, 100]:

```
index = ceil(P / 100.0 * N) - 1   (0-based, clamped to [0, N-1])
```

This always returns an observed value from the sample set — never an interpolated
one. It is **not** equivalent to NumPy's default (`method='linear'`, which
interpolates between adjacent values), nor to `method='lower'` (which uses a
floor-based rank). The definition is self-contained and verified by
`StatisticsEngineTest`.

### Why we report P99 alongside mean

Tail latency is a first-class signal for production workloads:

- A model that achieves 10ms P50 but 200ms P99 is unsuitable for real-time applications.
- Mean latency hides high-variance behavior caused by thermal throttling or GC pauses.
- P99 reveals the worst case that users experience in 1% of inferences.

**We explicitly avoid optimizing metrics around mean/average.**

---

## Throughput

Inferences per second (IPS) is computed from the sum of backend-measured
per-inference durations:

```
IPS = iterations / (sum(latency_ms) / 1000.0)
```

The denominator uses `System.nanoTime()`-derived per-inference measurements,
not wall-clock elapsed. This isolates inference kernel throughput from
inter-iteration overhead (progress callbacks, list operations, metric polling).
Wall-clock elapsed is recorded separately in the result for context.

This is a measure of **inference kernel throughput**, not end-to-end pipeline
capacity. Subtract throughput from pipeline capacity to estimate non-inference
overhead if needed.

---

## Initialization Cost

Three initialization costs are measured separately:

| Metric | Definition |
|---|---|
| `modelLoadMs` | Time to read the .tflite file and parse the flatbuffer |
| `delegateInitMs` | Time to initialize the hardware delegate (GPU/NNAPI) |
| `warmupDurationMs` | Total time for all warmup iterations |

These costs are critical for burst workloads where the model is loaded fresh
before each inference session.

---

## Sustained Performance Testing

### Rationale

A 5-second benchmark may produce results that are significantly better than
production behavior under sustained load because:

1. CPU frequency scaling increases clock speed initially, then reduces it to
   manage thermal dissipation.
2. GPU may not be thermally saturated after 5 seconds but will be after 60 seconds.
3. NNAPI driver may exhibit different scheduling after prolonged execution.

### Measurement window approach

For sustained benchmarks, latency is tracked as a time series divided into
overlapping windows. Performance degradation is calculated as:

```
degradation% = (finalWindowP50 - initialWindowP50) / initialWindowP50 * 100
```

A positive degradation indicates slowdown (thermal throttling or frequency scaling).
A negative value indicates warm-up improvement (e.g. GPU shader compilation completing).

### Configuration

```yaml
workloadMode: SUSTAINED_DURATION
durationSeconds: 300  # 5 minutes
```

---

## Thermal Monitoring

Android's `PowerManager.currentThermalStatus` (API 29+) is polled every 2 seconds
during benchmarks. Status transitions are recorded with elapsed time and iteration index.

Available thermal states: NONE, LIGHT, MODERATE, SEVERE, CRITICAL, EMERGENCY, SHUTDOWN.

**Note:** Raw temperature values in Celsius are not available through public Android APIs
without privileged access. Thermal status classifications are used instead.

---

## Environmental Considerations

For reproducible results:

1. **Charge state:** Run with the device plugged in when possible. Battery management
   can throttle performance below 20% charge.
2. **Ambient temperature:** Allow the device to reach thermal equilibrium before
   long-duration tests.
3. **Background processes:** Close other apps. Background network, sync, and location
   processes add noise.
4. **Screen:** Benchmarks run with the screen on (as is typical in production). GPU
   delegate performance can differ with screen off on some devices.
5. **Repetition:** Run each configuration at least 3 times. Report median across runs
   for headline comparisons.

---

## Tracing Overhead

Per-iteration ATrace sections (`Trace.beginSection` / `endSection`) are disabled
by default to avoid adding latency to every measured inference. They are available
via `PerfettoTracer.recordPerIterationSlices = true` for diagnostic sessions only.

The overhead of the section-level markers (model load, warmup, benchmark run) is
outside inference timing loops and does not affect latency statistics.

Actual per-call overhead of `Trace.beginSection()` on a given device has not been
measured as part of this project. Do not assume a specific value.

---

## Statistical Limitations

- Results are valid only for the specific model, device, and backend combination.
- Cross-device comparisons are informative but not controlled experiments.
- A single run of N=200 iterations may not fully represent behavior under sustained load.
- NNAPI backend accuracy depends on driver quality and hardware availability on the
  specific device; results may vary substantially across OEMs.
