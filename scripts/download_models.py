#!/usr/bin/env python3
"""
Download benchmark model files from TensorFlow Hub and official sources.

Usage:
    python scripts/download_models.py

Models are downloaded to models/ in the repository root.
All models are licensed under Apache 2.0.
"""

import hashlib
import os
import sys
import urllib.request
from pathlib import Path

REPO_ROOT = Path(__file__).parent.parent
MODELS_DIR = REPO_ROOT / "models"

MODELS = [
    {
        "name": "MobileNetV1 1.0 224",
        "filename": "mobilenet_v1_1.0_224.tflite",
        "url": "https://storage.googleapis.com/download.tensorflow.org/models/tflite/mobilenet_v1_1.0_224_quant_and_labels.zip",
        "is_zip": True,
        "zip_entry": "mobilenet_v1_1.0_224_quant.tflite",
        "sha256": None,  # Checksum not verified; add after first download
    },
    {
        "name": "EfficientDet Lite0",
        "filename": "efficientdet_lite0.tflite",
        "url": "https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/android/lite-model_efficientdet_lite0_detection_metadata_1.tflite",
        "is_zip": False,
        "sha256": None,
    },
]


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def download_model(model: dict) -> None:
    dest = MODELS_DIR / model["filename"]
    if dest.exists():
        print(f"  ✓ {model['filename']} already exists, skipping.")
        return

    print(f"  ↓ Downloading {model['name']}…")
    url = model["url"]

    if model.get("is_zip"):
        import io
        import zipfile

        with urllib.request.urlopen(url) as response:
            data = response.read()

        with zipfile.ZipFile(io.BytesIO(data)) as zf:
            entry = model["zip_entry"]
            if entry not in zf.namelist():
                available = zf.namelist()
                print(f"  ✗ Entry '{entry}' not found in ZIP. Available: {available}")
                return
            with zf.open(entry) as src, open(dest, "wb") as dst:
                dst.write(src.read())
    else:
        urllib.request.urlretrieve(url, dest)

    size_mb = dest.stat().st_size / 1_000_000
    checksum = sha256_file(dest)
    print(f"  ✓ {dest.name} ({size_mb:.1f} MB) sha256={checksum[:16]}…")

    if model.get("sha256") and checksum != model["sha256"]:
        print(f"  ✗ Checksum mismatch! Expected {model['sha256'][:16]}…, got {checksum[:16]}…")
        sys.exit(1)


def main():
    MODELS_DIR.mkdir(exist_ok=True)
    print(f"Downloading models to {MODELS_DIR}")
    print()

    for model in MODELS:
        try:
            download_model(model)
        except Exception as e:
            print(f"  ✗ Failed to download {model['name']}: {e}")

    print()
    print("Done. Push models to device with:")
    print(f"  adb push {MODELS_DIR}/ /sdcard/mlperflab/models/")


if __name__ == "__main__":
    main()
