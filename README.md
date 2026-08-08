# ML Inference Performance Lab

A production-quality performance-engineering framework for benchmarking, profiling,
comparing, and analyzing machine-learning inference workloads across heterogeneous
compute backends.

**Current focus:** Android inference using TensorFlow Lite / LiteRT-compatible models.
Architected for extension to CUDA, PyTorch, ONNX Runtime, and other platforms.

---

## The Central Engineering Question

> *"Given a machine-learning model, workload characteristics, and available hardware,
> which inference backend provides the best performance characteristics for this
> workload, and why?"*

This project does not optimize only for minimum average latency.

It reasons about tradeoffs across:

- Median and tail latency (P50 / P95 / P99)
- Throughput (inferences per second)
- Initialization cost (model load + delegate setup)
- Sustained performance (latency over time under thermal load)
- Memory consumption
- Thermal behavior and throttling
- Performance stability (coefficient of variation)

---

## Supported Backends

| Backend | Status | Notes |
|---|---|---|
| CPU / XNNPACK | ✅ Implemented | Configurable thread count |
| GPU Delegate | ✅ Implemented | TFLite GPU delegate via OpenCL/OpenGL |
| NNAPI | ✅ Implemented | Android NNAPI hardware abstraction |
| FAKE (test) | ✅ Implemented | Deterministic test backend |
| CUDA / PyTorch | 🗓 Planned | Phase 10 — desktop/server runner |

---

## Project Structure

```
ml-inference-perf-lab/
├── benchmark-core/       Pure Kotlin JVM — statistics, engine, recommendation
├── benchmark-android/    Android library — TFLite backends, metrics, Perfetto
├── app/                  Jetpack Compose Android application
├── docs/                 Architecture, methodology, schema documentation
├── models/               Model download instructions
└── scripts/              Utility scripts (model download, analysis)
```

---

## Quick Start

### Prerequisites

- Android Studio Iguana or later
- Android SDK API 27+
- Java 17 (included with Android Studio)

### Clone and build

```bash
git clone https://github.com/your-org/ml-inference-perf-lab.git
cd ml-inference-perf-lab

# Run JVM unit tests (no device required)
./gradlew :benchmark-core:test

# Build Android debug APK
./gradlew :app:assembleDebug

# Install on connected device
./gradlew :app:installDebug
```

### Download benchmark models

```bash
python scripts/download_models.py
adb push models/ /sdcard/mlperflab/models/
```

---

## Running Benchmarks

### Android App

1. Install the APK on a physical device or emulator.
2. Open **ML Perf Lab**.
3. On the Setup tab, configure:
   - Model path and name
   - Backend (CPU / GPU / NNAPI)
   - Warmup and iteration counts
   - Workload mode (Burst / Fixed / Sustained)
4. Tap **Start Benchmark**.
5. View results on the Results tab.
6. Run "Compare all backends" for side-by-side comparison and recommendation.

### Programmatic API

```kotlin
val result = BenchmarkEngine(
    backend = CpuBackend(context),
    deviceInfo = DeviceInfoCollector.collect(context),
).run(
    BenchmarkConfig(
        benchmarkId = "mobilenetv1-cpu-001",
        modelPath = "assets/mobilenet_v1_1.0_224.tflite",
        modelName = "MobileNetV1",
        backend = BackendType.CPU,
        warmupIterations = 25,
        measuredIterations = 200,
        cpuThreadCount = 4,
    )
)

println("P50: ${result.latencyStats.p50Ms} ms")
println("P99: ${result.latencyStats.p99Ms} ms")
println("IPS: ${result.throughput.inferencesPerSecond}")
```

---

## Architecture

See [docs/architecture.md](docs/architecture.md) for the full architecture diagram
and design decisions.

Key boundaries:
- `benchmark-core` contains no Android code and is unit-testable on the JVM.
- Backends implement a single `BenchmarkBackend` interface — new backends require
  no changes to the engine, statistics, or UI.
- Results are schema-versioned JSON — suitable for long-term storage and comparison.

---

## Benchmark Methodology

See [docs/benchmark-methodology.md](docs/benchmark-methodology.md) for details on:

- Why warmup matters and how it's implemented
- Timing methodology (nanosecond precision, what is/isn't included)
- Percentile calculation method (nearest rank)
- Sustained performance measurement
- Thermal monitoring
- Environmental considerations

---

## Result Schema

See [docs/result-schema.md](docs/result-schema.md) for the complete JSON result schema.

Example result excerpt:

```json
{
  "schemaVersion": 1,
  "backendType": "NNAPI",
  "latencyStats": {
    "p50Ms": 8.41,
    "p95Ms": 9.87,
    "p99Ms": 10.23,
    "standardDeviationMs": 0.41,
    "coefficientOfVariation": 0.049,
    "p99ToP50Ratio": 1.22
  },
  "throughput": { "inferencesPerSecond": 118.9 },
  "sustainedPerformance": {
    "initialWindowP50Ms": 8.20,
    "finalWindowP50Ms": 8.61,
    "degradationPercent": 5.0
  }
}
```

> **Note:** The above is illustrative example data. See the repository
> for actual hardware benchmark results when available.

---

## Recommendation Engine

After running multiple backends, the recommendation engine produces an explainable,
deterministic recommendation:

```
Recommended backend: NNAPI
Confidence: MEDIUM

For a SUSTAINED_DURATION workload, NNAPI scored highest across the weighted
dimensions. GPU produced 16% lower initial median latency but degraded by
34% during sustained execution. NNAPI maintained more stable P95 latency and
showed substantially lower performance degradation.
```

No LLM or ML model is used. All logic is transparent and unit-tested.

See [docs/recommendations.md](docs/recommendations.md).

---

## Perfetto Tracing

The framework integrates with [Perfetto](https://perfetto.dev/) via Android ATrace,
providing custom trace sections:

```
MLProfiler.ModelLoad
MLProfiler.DelegateInit.GPU
MLProfiler.Warmup
MLProfiler.BenchmarkRun.GPU
```

See [docs/perfetto.md](docs/perfetto.md) for capture and analysis instructions.

---

## Testing

```bash
# Run all JVM unit tests
./gradlew :benchmark-core:test

# Run Android instrumentation tests (requires device or emulator)
./gradlew :app:connectedDebugAndroidTest
```

### Test coverage (automated)

| Module | Tests | Status |
|---|---|---|
| Statistics engine | 33 | ✅ Passing |
| Config validator | 13 | ✅ Passing |
| Benchmark engine | 13 | ✅ Passing |
| JSON serialization | 8 | ✅ Passing |
| CSV serialization | 6 | ✅ Passing |
| Recommendation engine | 11 | ✅ Passing |
| Sustained performance | 6 | ✅ Passing |
| **Total** | **90** | **✅ All passing** |

### Validation status

| Feature | Automated | Emulator | Physical Device |
|---|---|---|---|
| Statistics calculations | ✅ | — | — |
| Configuration validation | ✅ | — | — |
| Benchmark orchestration | ✅ (FakeBackend) | — | — |
| JSON/CSV export | ✅ | — | — |
| Recommendation engine | ✅ | — | — |
| CPU/XNNPACK inference | Build verified | 🗓 | Hardware required |
| GPU delegate | Build verified | 🗓 | Hardware required |
| NNAPI | Build verified | 🗓 | Hardware required |
| Thermal monitoring | Build verified | — | Hardware required |
| Perfetto tracing | Build verified | — | Hardware required |

---

## CI/CD

GitHub Actions workflow (`.github/workflows/ci.yml`) runs:

- JVM unit tests on every push/PR
- Android build (AAR + APK) on every push/PR
- Lint on every push/PR
- Android instrumentation tests on push to `main` (emulator)

---

## Device Testing Plan

For physical device validation, see `docs/device-testing.md` (planned).

Test conditions:
1. CPU benchmark: 1, 2, 4 thread configurations
2. GPU delegate: observe initialization time and shader caching behavior
3. NNAPI: compare with CPU on devices with/without dedicated ML hardware
4. Sustained 5-minute run with thermal monitoring
5. Perfetto trace capture for each backend

---

## Roadmap

| Phase | Status | Description |
|---|---|---|
| 1 | ✅ | benchmark-core: engine, stats, recommendation, tests |
| 2 | ✅ | Android CPU (XNNPACK) backend |
| 3 | ✅ | GPU delegate + NNAPI backends |
| 4 | ✅ | Memory metrics, thermal monitoring, sustained benchmarks |
| 5 | ✅ | Perfetto tracing integration |
| 6 | ✅ | Recommendation engine + JSON/CSV export |
| 7 | ✅ | Jetpack Compose dashboard |
| 8 | 🗓 | CLI tooling (`mlprof benchmark`, `mlprof compare`) |
| 9 | 🗓 | Hardening, lint, static analysis, coverage expansion |
| 10 | 🗓 | Real device benchmark study with published results |
| 11 | 🗓 | Desktop/server runner (PyTorch + CUDA) |

---

## Limitations

- **No physical device results yet.** All quantitative claims in documentation
  are illustrative examples. Real device results will be published in Phase 10.
- **NNAPI placement opacity.** The NNAPI runtime's hardware placement decisions
  are not exposed via public APIs. Results are labelled "NNAPI" — not "DSP" or "NPU."
- **GPU temperature unavailable.** Android's public API provides thermal status
  classifications, not raw Celsius temperatures.
- **Emulator limitations.** GPU delegate and NNAPI may not be available on
  software emulators. CPU benchmarks on emulators do not represent device performance.

---

## Contributing

Contributions are welcome. Please read the architecture documentation before adding
new features. Key principles:

- Keep `benchmark-core` free of Android dependencies.
- New backends must implement `BenchmarkBackend` — do not modify the engine.
- All non-trivial logic must have unit tests.
- Do not commit fabricated benchmark numbers.

---

## License

Apache License 2.0. See [LICENSE](LICENSE).

TensorFlow Lite is licensed under Apache 2.0.
Sample models: see [models/README.md](models/README.md) for individual licenses.
