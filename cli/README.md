# mlprof CLI

Host-side command-line interface for ML Inference Performance Lab.

Orchestrates Android benchmarks over ADB without requiring manual UI interaction.

## Installation

```bash
pip install -e .
```

## Usage

```bash
mlprof doctor                    # check host + device environment
mlprof devices                   # list connected ADB devices
mlprof inspect model.tflite      # show input/output tensor metadata
mlprof benchmark model.tflite    # run benchmark with default settings
mlprof compare a.json b.json     # compare two result files
mlprof recommend results/        # recommend backend from a directory of results
```

Run `mlprof <command> --help` for full options.

## Requirements

- Python 3.9+
- `adb` in PATH (from Android SDK platform-tools)
- ML Inference Performance Lab APK installed on the target device
  (`./gradlew :app:installDebug` from the repository root)
