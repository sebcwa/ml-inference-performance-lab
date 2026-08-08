# Result Format

Schema version: **1**

Results are stored as UTF-8 JSON. The `schemaVersion` field is incremented when
a field is removed or its semantics change. Adding optional fields does not
require a version bump.

---

## Top-Level Fields

```json
{
  "schemaVersion": 1,
  "benchmarkId": "a1b2c3d4",
  "timestamp": "2026-08-08T12:00:00Z",
  "modelInfo": { ... },
  "deviceInfo": { ... },
  "config": { ... },
  "backendType": "CPU",
  "backendConfiguration": {
    "threads": "4",
    "xnnpack": "true"
  },
  "modelLoadMs": 120,
  "delegateInitMs": null,
  "warmupDurationMs": 250,
  "latencyStats": { ... },
  "throughput": { ... },
  "memoryMetrics": { ... },
  "thermalEvents": [ ... ],
  "sustainedPerformance": { ... },
  "traceArtifactName": "MobileNetV1_Pixel9_CPU_2026-08-08T12-00-00.perfetto-trace",
  "status": "SUCCESS",
  "errorMessage": null
}
```

---

## modelInfo

```json
{
  "name": "MobileNetV1",
  "path": "assets/mobilenet_v1_1.0_224.tflite",
  "sizeBytes": 16900000,
  "inputShapes": [[1, 224, 224, 3]],
  "outputShapes": [[1, 1001]],
  "checksumSha256": "a3f4..."
}
```

---

## deviceInfo

```json
{
  "manufacturer": "Google",
  "model": "Pixel 9",
  "androidVersion": "15",
  "apiLevel": 35,
  "abi": "arm64-v8a",
  "supportedAbis": ["arm64-v8a"],
  "totalRamBytes": 12884901888,
  "socModel": "Tensor G4",
  "fingerprint": "google/shiba/shiba:15/...",
  "hardware": "shiba"
}
```

`socModel` is null on Android < API 31 (`Build.SOC_MODEL` requires API 31+).

---

## latencyStats

All durations in milliseconds. `samples` contains individual per-inference durations
in collection order.

```json
{
  "samples": [8.71, 8.82, 9.01, ...],
  "minMs": 8.51,
  "maxMs": 12.34,
  "meanMs": 8.93,
  "medianMs": 8.87,
  "p50Ms": 8.87,
  "p90Ms": 9.41,
  "p95Ms": 9.78,
  "p99Ms": 11.23,
  "standardDeviationMs": 0.412,
  "coefficientOfVariation": 0.046,
  "p99ToP50Ratio": 1.267,
  "sampleCount": 200
}
```

**Percentile method:** nearest rank (ceiling-based ordinal). See `docs/benchmark-methodology.md`.

---

## throughput

`inferencesPerSecond` is computed from `totalInferenceDurationMs` (sum of per-inference
`System.nanoTime()` measurements), not from wall-clock elapsed. This measures inference
kernel throughput excluding inter-iteration overhead.

```json
{
  "inferencesPerSecond": 111.9,
  "measuredIterations": 200,
  "totalInferenceDurationMs": 1787,
  "wallClockDurationMs": 1802
}
```

---

## memoryMetrics

Process-level memory snapshot taken after the benchmark completes.

```json
{
  "javaHeapUsedBytes": 48234496,
  "javaHeapMaxBytes": 536870912,
  "nativeHeapAllocatedBytes": 124456000,
  "totalPssKb": 187000,
  "peakRssKb": 220000
}
```

`totalPssKb` and `peakRssKb` may be null if `/proc/self/smaps_rollup` is not
readable on the device.

---

## thermalEvents

Thermal status changes recorded at 2-second intervals. Only changes are recorded,
not every poll.

```json
[
  {
    "elapsedMs": 0,
    "thermalStatus": "NONE",
    "iterationIndex": 0
  },
  {
    "elapsedMs": 45200,
    "thermalStatus": "LIGHT",
    "iterationIndex": 287
  }
]
```

---

## sustainedPerformance

Included for runs with ≥ 4 measured iterations.

```json
{
  "windowSizeIterations": 20,
  "initialWindowP50Ms": 8.71,
  "finalWindowP50Ms": 11.23,
  "degradationPercent": 28.9,
  "latencyTimeSeries": [
    { "elapsedMs": 0, "iterationIndex": 0, "p50Ms": 8.71, "p95Ms": 9.42 },
    { "elapsedMs": 15000, "iterationIndex": 100, "p50Ms": 9.88, "p95Ms": 11.01 },
    ...
  ]
}
```

`degradationPercent` > 0 indicates slowdown; < 0 indicates improvement (e.g. shader caching).

---

## backendType Values

| Value | Backend |
|---|---|
| `CPU` | CPU / XNNPACK |
| `GPU` | TFLite GPU Delegate |
| `NNAPI` | Android NNAPI |
| `FAKE` | Test-only fake backend |

---

## status Values

| Value | Meaning |
|---|---|
| `SUCCESS` | All measured iterations completed |
| `FAILED_MODEL_LOAD` | .tflite file could not be parsed |
| `FAILED_BACKEND_INIT` | Delegate init failed (GPU not supported, etc.) |
| `FAILED_INFERENCE` | At least one inference call threw an exception |
| `CANCELLED` | Run was cancelled before completion |

---

## Schema Evolution Policy

- New optional fields may be added without incrementing `schemaVersion`.
- Removing or renaming fields, or changing value semantics, increments `schemaVersion`.
- The JSON serializer uses `explicitNulls = false` so absent optional fields are omitted.
- Consumers should treat unknown fields as ignorable.
