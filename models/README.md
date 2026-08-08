# Model Files

Model `.tflite` files are **not committed** to this repository.

They are large binary files that would bloat the Git history, and their licenses may restrict redistribution. Download them separately using the script below.

## Downloading Models

Run from the repository root:

```bash
python scripts/download_models.py
```

This downloads the following models into `models/`:

| Model | Task | Input Shape | Approx Size |
|---|---|---|---|
| MobileNetV1 1.0 224 | Image classification | 1×224×224×3 | 16 MB |
| MobileNetV3 Large | Image classification | 1×224×224×3 | 22 MB |
| EfficientDet Lite0 | Object detection | 1×320×320×3 | 13 MB |

All models are sourced from [TensorFlow Hub](https://www.tensorflow.org/lite/examples) and licensed under Apache 2.0 unless noted otherwise.

## Using Models in Benchmarks

Once downloaded, models should be placed in:

```
models/
  mobilenet_v1_1.0_224.tflite
  mobilenet_v3_large.tflite
  efficientdet_lite0.tflite
```

On an Android device, push them using:

```bash
adb push models/ /sdcard/mlperflab/models/
```

Or copy them to the app's assets directory for embedding in the APK:

```
app/src/main/assets/
  mobilenet_v1_1.0_224.tflite
```

## Input Shape Reference

When configuring benchmarks, set `inputShape` to match the model:

| Model | inputShape |
|---|---|
| MobileNetV1 | [1, 224, 224, 3] |
| MobileNetV3 | [1, 224, 224, 3] |
| EfficientDet Lite0 | [1, 320, 320, 3] |

## Note on Quantized Models

Quantized (INT8) models require `uint8` input. The benchmark engine defaults to `float32`; configure `inputType: uint8` in your benchmark config when using quantized models.
