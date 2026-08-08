# Device Testing

This document tracks what has been validated on physical Android hardware and what
still requires validation.

---

## Current status

No physical-device results have been collected yet. The test suite (92 tests) covers
all measurement logic using `FakeBackend`, but the Android backends — CPU, GPU, NNAPI —
have only been verified to compile and link against TFLite 2.16.1.

---

## What needs hardware validation

| Test | Requirement |
|---|---|
| CPU inference completes without error | Any API 27+ device |
| CPU warmup isolates early iterations | Any API 27+ device |
| GPU delegate initialises | Device with OpenCL or OpenGL ES 3.1+ |
| GPU shader compilation captured in `delegateInitMs` | Same |
| GPU unavailable on unsupported device gracefully handled | Device without GPU delegate support |
| NNAPI delegate initialises | Any API 27+ device with NNAPI driver |
| NNAPI returns results with SUSTAINED_SPEED preference | Same |
| Thermal status changes captured during 5-minute run | Any API 29+ device |
| Memory metrics non-zero | Any device |
| Result JSON written and readable | Any device |
| CSV export produces parseable file | Any device |
| Benchmark cancellation stops cleanly | Any device |
| Repeated runs on same device produce stable P50 | Any device |
| Comparison across all three backends completes | Device with GPU and NNAPI |

---

## Planned test procedure

When a physical device is available:

1. `mlprof doctor` — verify environment
2. `mlprof inspect model.tflite` — confirm input shape
3. `mlprof benchmark model.tflite --backend cpu --iterations 500` — CPU baseline
4. `mlprof benchmark model.tflite --backend gpu --iterations 500` — GPU
5. `mlprof benchmark model.tflite --backend nnapi --iterations 500` — NNAPI
6. `mlprof benchmark model.tflite --backend cpu --workload sustained --duration 5m`
7. Capture a Perfetto trace for each backend (see [tracing.md](tracing.md))
8. `mlprof compare` across all backends
9. Verify exported JSON is schema-valid against [result-format.md](result-format.md)

Record the following for each validation run:

- Device manufacturer and model
- Android version and API level
- ABI (arm64-v8a etc.)
- TFLite version (from `libs.versions.toml`)
- Model name and SHA-256
- Tool version

---

## Emulator limitations

Android emulators run on x86_64 and do not have mobile GPU or DSP hardware.
Results from emulators are not representative of device performance.

- CPU benchmarks may run on emulators but timings are not meaningful for comparison
- GPU delegate is generally unavailable on software emulators
- NNAPI is unavailable on emulators

Do not substitute emulator results for device results.
