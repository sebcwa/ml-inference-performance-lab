# Benchmark Methodology

## Overview

ML Inference Performance Lab uses a controlled, reproducible benchmarking methodology
designed to produce results that are meaningful for production decision-making — not
just headline numbers.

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

### Method: Nearest Rank

We use the "nearest rank" method (ceiling-based ordinal rank):

```
index = ceil(P / 100.0 * N) - 1  (0-based)
```

This is consistent with the default behavior of `numpy.percentile` with
`method='lower'` and is commonly used in performance engineering tooling.

### Why we report P99 not just mean

Tail latency is a first-class signal for production workloads:

- A model that achieves 10ms P50 but 200ms P99 is unsuitable for real-time applications.
- Mean latency hides high-variance behavior caused by thermal throttling or GC pauses.
- P99 reveals the worst case that users experience in 1% of inferences.

**We explicitly avoid optimizing metrics around mean/average.**

---

## Throughput

Throughput (inferences per second) is computed from the number of completed iterations
divided by wall-clock elapsed time during the measured window:

```
IPS = measuredIterations / (totalMeasuredDurationMs / 1000.0)
```

This reflects sustainable real-world capacity, not peak burst throughput.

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

Perfetto/ATrace instrumentation adds overhead:

- `Trace.beginSection()` / `endSection()` adds approximately 1–5μs per call.
- Per-iteration trace slices are disabled by default.
- Benchmarks run without tracing for latency measurements; tracing is enabled for
  separate diagnostic/profiling sessions.

---

## Statistical Limitations

- Results are valid only for the specific model, device, and backend combination.
- Cross-device comparisons are informative but not controlled experiments.
- A single run of N=200 iterations may not fully represent behavior under sustained load.
- NNAPI backend accuracy depends on driver quality and hardware availability on the
  specific device; results may vary substantially across OEMs.
