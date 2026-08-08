# Contributing

## Architecture constraints

Before submitting a change, understand the module boundaries:

**`benchmark-core`** must not import any Android APIs (`android.*`). It is a pure
Kotlin JVM library so the statistical engine and recommendation logic can be tested
without an emulator or device.

**`benchmark-android`** implements `benchmark-core` interfaces using TFLite and
Android APIs. New execution backends go here.

**`app`** consumes `benchmark-android` and `benchmark-core`. Benchmark logic must not
live inside `@Composable` functions or ViewModels directly.

## Adding a backend

1. Extend `TFLiteBackend` (or implement `BenchmarkBackend` directly for non-TFLite runtimes)
2. Override `buildOptions`, `backendConfigurationMap`, and `isSupported`
3. Add the backend to `AndroidBenchmarkRunner.createBackend`
4. Add it to `BackendType` enum in `benchmark-core`
5. Handle `isSupported() = false` gracefully (the engine already does this)
6. Do not modify `BenchmarkEngine` — it is backend-agnostic by design

## Writing tests

All non-trivial logic needs unit tests.

- Statistics and recommendation logic: `benchmark-core/src/test/`
- Use `FakeBackend` with a controlled latency sequence to test engine behaviour
- Android-specific components: `benchmark-android/src/androidTest/` (instrumentation)

When your change can be tested with `FakeBackend`, prefer that over requiring a
real device in CI.

## Before submitting

```bash
./gradlew :benchmark-core:test          # must pass
./gradlew :benchmark-android:assembleDebug  # must build
./gradlew :app:assembleDebug            # must build
./gradlew :app:lintDebug                # resolve all errors
```

## Commit style

- One logical change per commit
- Subject line: imperative, lowercase, no trailing period
  - Good: `add regression comparison to CLI`
  - Bad: `Phase 9 complete`, `misc fixes`, `updated stuff`
- Do not commit generated build output, local device serials, or workstation paths

## File checklist before committing

Ask of every staged file: would another engineer cloning this repository benefit from it?

Do not commit:
- Generated benchmark results
- Perfetto trace files (unless deliberately chosen as sanitized fixtures)
- Local model files
- Agent progress notes
- IDE configuration that is workspace-specific
