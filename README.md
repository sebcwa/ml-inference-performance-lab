# ML Inference Performance Lab

Benchmark and profile on-device ML inference across Android execution backends.

```
$ mlprof benchmark mobilenet.tflite --backend cpu,gpu,nnapi --iterations 500

Backend    P50      P95      P99      IPS     Init    Degradation
CPU        12.4ms   14.1ms   17.3ms   80.6    45ms    +3.2%
GPU        6.8ms    8.9ms    11.2ms   147.1   312ms   +28.4%
NNAPI      8.1ms    9.4ms    10.7ms   123.5   180ms   +5.1%

Recommended: NNAPI (sustained workload)
GPU achieves 16% lower initial P50 but degrades 28% under sustained load.
NNAPI P95 remains stable and initialization cost is acceptable.
```

> The numbers above are illustrative. See [docs/device-testing.md](docs/device-testing.md)
> for the real-device validation status and how to run your own study.

---

## What it measures

| Metric | Description |
|---|---|
| P50 / P95 / P99 | Latency percentiles from `System.nanoTime()` per-inference timing |
| IPS | Inferences per second from summed inference durations (not wall-clock) |
| Init cost | Model load time + delegate init time, measured separately |
| Sustained degradation | P50 drift between first and last measurement windows |
| Memory | JVM heap + native heap snapshot; PSS from `/proc` where readable |
| Thermal | `PowerManager.currentThermalStatus` (API 29+) polled at 2s intervals |

Timing excludes input preparation, output post-processing, and inter-iteration overhead.
See [docs/benchmark-methodology.md](docs/benchmark-methodology.md) for full definitions.

---

## Supported backends

| Backend | Status | Notes |
|---|---|---|
| CPU / XNNPACK | âœ… | Configurable thread count |
| GPU Delegate | âœ… | TFLite GPU delegate; requires physical GPU |
| NNAPI | âœ… | Hardware placement is runtime-controlled and opaque |

NNAPI results are labelled "NNAPI" â€” not NPU or DSP â€” because the public API
does not expose which accelerator handles execution.

---

## Quick start

**Requirements:** Android SDK API 27+, Java 17, a connected Android device.

```bash
git clone git@github.com:sebcwa/ml-inference-performance-lab.git
cd ml-inference-performance-lab

# Run unit tests (no device needed)
./gradlew :benchmark-core:test

# Build and install the app
./gradlew :app:installDebug

# Download a sample model
python scripts/download_models.py

# Run via host CLI (see cli/ directory)
pip install -e cli/
mlprof doctor
mlprof benchmark models/mobilenet_v1_1.0_224.tflite --backend cpu,gpu,nnapi
```

---

## Modules

```
benchmark-core/        Pure Kotlin JVM â€” statistics, engine, recommendation
                       No Android deps; fully unit-tested on the JVM.

benchmark-android/     Android library â€” TFLite backends, metrics, Perfetto
                       Depends on benchmark-core.

app/                   Jetpack Compose UI
                       Provides a UI over benchmark-android.

cli/                   Host-side Python CLI (mlprof)
                       Orchestrates benchmarks via ADB without requiring
                       manual UI interaction.
```

---

## Running benchmarks

### Android app

1. Install the APK: `./gradlew :app:installDebug`
2. Open **ML Perf Lab** on the device
3. Configure model path, backend, and iteration count on the Setup tab
4. Tap **Start Benchmark** or **Run Comparison** (all backends)
5. Results appear on the Results and Compare tabs

### Host CLI

```bash
mlprof doctor                          # check environment
mlprof devices                         # list connected devices
mlprof inspect model.tflite            # show input/output tensor info
mlprof benchmark model.tflite \
  --backend cpu,gpu,nnapi \
  --warmup 25 --iterations 500
mlprof compare result-a.json result-b.json
mlprof recommend results/
```

See `mlprof --help` and [cli/README.md](cli/README.md) for full options.

---

## Sustained vs short benchmarks

A 5-second benchmark often looks better than a 5-minute one because:

- CPU frequency scaling aggressively boosts clock speed for short bursts
- GPU shader caches warm up over the first several seconds
- Thermal throttling begins after heat builds in the SoC

Use `--workload sustained --duration 5m` to observe post-throttling performance.
The result includes `sustainedPerformance.degradationPercent` â€” the P50 change
between the first and last measurement windows.

---

## Capturing a Perfetto trace

```bash
# While a benchmark is running, capture a system trace
adb shell perfetto -o /data/misc/perfetto-traces/trace.pftrace \
  -t 30s atrace:gfx,view,binder_driver,freq,sched

# Pull the trace
adb pull /data/misc/perfetto-traces/trace.pftrace .

# Open at https://ui.perfetto.dev
```

The app emits `MLProfiler.*` ATrace sections visible in the trace:
`ModelLoad`, `DelegateInit.{Backend}`, `Warmup`, `BenchmarkRun.{Backend}`.

See [docs/tracing.md](docs/tracing.md) for full capture and analysis instructions.

---

## Result format

Results are stored as JSON:

```json
{
  "schemaVersion": 1,
  "backendType": "NNAPI",
  "latencyStats": {
    "p50Ms": 8.41,
    "p95Ms": 9.87,
    "p99Ms": 10.23,
    "coefficientOfVariation": 0.049,
    "p99ToP50Ratio": 1.22
  },
  "throughput": { "inferencesPerSecond": 118.9, "totalInferenceDurationMs": 841 },
  "sustainedPerformance": {
    "initialWindowP50Ms": 8.20,
    "finalWindowP50Ms": 8.61,
    "degradationPercent": 5.0
  }
}
```

Full schema: [docs/result-format.md](docs/result-format.md).

---

## Recommendation engine

After comparing backends, the engine produces an explainable recommendation:

```
Recommended: NNAPI  [MEDIUM confidence]

GPU achieved lower initial P50 (6.8ms vs 8.1ms) but degraded 28% under
sustained load. NNAPI P95 remained within 17% of its initial value and
showed substantially lower performance degradation.

Tradeoffs:
  Tail latency: GPU P99 is 10.7ms vs 10.7ms â€” effectively equal for P99.
  Init cost:    CPU initializes fastest (45ms vs 180ms for NNAPI).
```

No ML model or LLM is used. All logic is deterministic and in
[benchmark-core/.../recommendation/](benchmark-core/src/main/kotlin/com/mlperflab/core/recommendation/).

---

## Validation status

| Feature | Unit tests | Builds | Device-validated |
|---|---|---|---|
| Statistics (percentile, stddev, CoV) | âœ… 35 tests | â€” | â€” |
| Configuration validation | âœ… 13 tests | â€” | â€” |
| Benchmark engine (FakeBackend) | âœ… 13 tests | â€” | â€” |
| Recommendation engine | âœ… 11 tests | â€” | â€” |
| JSON / CSV serialization | âœ… 14 tests | â€” | â€” |
| Sustained performance analysis | âœ… 6 tests | â€” | â€” |
| CPU / XNNPACK backend | â€” | âœ… | â¬œ |
| GPU delegate | â€” | âœ… | â¬œ |
| NNAPI backend | â€” | âœ… | â¬œ |
| Thermal monitoring | â€” | âœ… | â¬œ |
| Memory metrics | â€” | âœ… | â¬œ |
| Compose UI | â€” | âœ… | â¬œ |

Device validation requires a physical Android device and a `.tflite` model.
See [docs/device-testing.md](docs/device-testing.md).

---

## Building

```bash
# Unit tests only (no Android SDK needed beyond JDK 17)
./gradlew :benchmark-core:test

# Android debug builds
./gradlew :benchmark-android:assembleDebug
./gradlew :app:assembleDebug

# All checks
./gradlew test assembleDebug lintDebug
```

---

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and [docs/architecture.md](docs/architecture.md).

Core invariants to preserve:
- `benchmark-core` must not import Android APIs
- New backends implement `BenchmarkBackend`; no engine changes required
- Every non-trivial algorithm must have unit tests

---

## License

Apache 2.0. See [LICENSE](LICENSE).


---

