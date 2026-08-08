# Architecture

## Module Structure

```
ML Inference Performance Lab
├── benchmark-core/          Pure Kotlin JVM — no Android deps
│   ├── model/               Serializable data models (BenchmarkConfig, BenchmarkResult, …)
│   ├── engine/              BenchmarkEngine, BenchmarkBackend interface, FakeBackend
│   ├── stats/               StatisticsEngine, SustainedPerformanceAnalyzer
│   ├── config/              ConfigValidator
│   ├── export/              JsonResultSerializer, CsvResultSerializer
│   └── recommendation/      RecommendationEngine, ScoringEngine
│
├── benchmark-android/       Android library — TFLite integration
│   ├── backend/             CpuBackend, GpuBackend, NnapiBackend, TFLiteBackend (base)
│   ├── runner/              AndroidBenchmarkRunner
│   ├── metrics/             MemoryCollector, ThermalCollector
│   ├── device/              DeviceInfoCollector
│   ├── perfetto/            PerfettoTracer
│   └── storage/             ResultRepository
│
└── app/                     Android application — Jetpack Compose UI
    ├── ui/screen/           SetupScreen, RunningScreen, ResultsScreen, ComparisonScreen, …
    ├── ui/viewmodel/        BenchmarkViewModel, ComparisonViewModel
    ├── ui/component/        StatCard, BackendComparisonCard, ThermalStatusBadge, …
    ├── ui/theme/            Material3 dark/light theme
    └── navigation/          AppNavigation
```

## Core Design Principles

### Separation of Concerns

The benchmark orchestration (`BenchmarkEngine`) is completely independent of:
- The specific execution backend
- Android APIs
- UI state

This means `BenchmarkEngine` can be tested with the `FakeBackend` on any JVM without
requiring an Android device or a real model.

### Backend Abstraction

```
                    BenchmarkBackend (interface)
                    ├── FakeBackend         (tests)
                    └── TFLiteBackend       (Android abstract base)
                        ├── CpuBackend      (XNNPACK)
                        ├── GpuBackend      (GPU delegate)
                        └── NnapiBackend    (NNAPI)
```

Adding a new backend (PyTorch, ONNX Runtime, CoreML) requires:
1. Implement `BenchmarkBackend`
2. Provide `initialize()`, `prepareInput()`, `runInference()`, `dispose()`
3. Return `BenchmarkResult` — no changes to the engine, stats, or UI required

### Data Flow

```
BenchmarkConfig
       │
       ▼
ConfigValidator ──── (throw if invalid)
       │
       ▼
BenchmarkEngine ──── (orchestrate)
       │
       ├── BenchmarkBackend.initialize()
       │       └── model load + delegate setup
       ├── BenchmarkBackend.prepareInput()
       ├── warmup loop
       └── measured loop ──── nanosecond timing
               │
               ▼
         StatisticsEngine
               │
               ├── LatencyStats (p50, p90, p95, p99, CoV, …)
               ├── ThroughputMetrics
               └── SustainedPerformanceMetrics
               │
               ▼
          BenchmarkResult (serializable, schema-versioned)
               │
               ├── JsonResultSerializer ──── .json file
               ├── CsvResultSerializer  ──── .csv row
               └── ResultRepository     ──── local storage
```

### Recommendation Engine

The recommendation engine is deterministic, transparent, and testable:

```
List<BenchmarkResult>
       │
       ▼
ScoringEngine.score(results, weights)
       │
       └── Per dimension: normalize to [0, 1] across backends
           - latency (final-window P50 for sustained)
           - tail latency (P99)
           - throughput (IPS)
           - stability (CoV + degradation%)
           - thermal behavior (event severity)
           - initialization cost (modelLoad + delegateInit)
           - memory usage (native heap)
       │
       ▼
BackendScore (per backend, per dimension + weighted total)
       │
       ▼
RecommendationEngine.recommend()
       │
       ├── Sort by totalScore
       ├── Detect ties (< 3% margin)
       ├── Build explanation (natural language, deterministic)
       └── Enumerate tradeoffs
       │
       ▼
Recommendation (backend, confidence, explanation, tradeoffs)
```

Weights are configurable per `WorkloadMode`:
- **BURST:** initialization cost weight increased (20%)
- **FIXED_ITERATION:** balanced weights
- **SUSTAINED_DURATION:** stability and thermal behavior weights increased

## Result Schema Versioning

Results include `schemaVersion: 1`. When the schema changes in a breaking way,
this version is incremented. Consumers should check the version before parsing.

## Future Extension Points

### Desktop/Server Runner

The same `BenchmarkResult` schema will be used by a future Python-based runner for:
- PyTorch + CUDA
- ONNX Runtime
- CPU x86-64

This enables cross-platform comparison using a common result format.

### Additional Android Backends

- Qualcomm QNN / HTP delegate (when QNN SDK is available)
- MediaPipe delegates
- Custom CPU backends (OpenBLAS, Arm Compute Library)

### Distributed Benchmarking

A future CLI could submit benchmark jobs to multiple devices and aggregate results,
enabling fleet-wide performance analysis. This is explicitly deferred to avoid
premature complexity.
