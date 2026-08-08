"""TFLite model inspection without running inference."""

from __future__ import annotations

import struct
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional


@dataclass
class TensorInfo:
    name: str
    shape: list[int]
    dtype: str
    quantization_scale: float = 0.0
    quantization_zero_point: int = 0


@dataclass
class ModelMetadata:
    path: Path
    size_bytes: int
    input_tensors: list[TensorInfo] = field(default_factory=list)
    output_tensors: list[TensorInfo] = field(default_factory=list)
    error: Optional[str] = None

    def is_valid(self) -> bool:
        return self.error is None


# TFLite flatbuffer magic bytes: little-endian 0x54464c33 = "TFL3"
_TFLITE_MAGIC = b"TFL3"
# Offset 4 from the start of the file header
_MAGIC_OFFSET = 4


def inspect(model_path: Path) -> ModelMetadata:
    """
    Inspect a .tflite flatbuffer file without executing inference.

    Reads tensor metadata from the flatbuffer. Returns a ModelMetadata with
    an error string if the file cannot be parsed.

    Full flatbuffer parsing requires the `flatbuffers` library or tflite runtime.
    This implementation uses the tflite Python runtime when available, falling
    back to a header-only check otherwise.
    """
    if not model_path.exists():
        return ModelMetadata(model_path, 0, error=f"File not found: {model_path}")

    size = model_path.stat().st_size
    metadata = ModelMetadata(path=model_path, size_bytes=size)

    # Validate magic bytes
    with open(model_path, "rb") as f:
        header = f.read(8)
    if len(header) < 8 or header[4:8] != _TFLITE_MAGIC:
        metadata.error = "Not a valid .tflite file (magic bytes mismatch)"
        return metadata

    # Try to extract tensor info via tflite runtime
    try:
        import tensorflow as tf  # type: ignore
        interpreter = tf.lite.Interpreter(model_path=str(model_path))
        interpreter.allocate_tensors()
        metadata.input_tensors = [
            _tf_tensor_detail(d) for d in interpreter.get_input_details()
        ]
        metadata.output_tensors = [
            _tf_tensor_detail(d) for d in interpreter.get_output_details()
        ]
        return metadata
    except ImportError:
        pass

    # tflite_runtime fallback (lighter than full tensorflow)
    try:
        import tflite_runtime.interpreter as tflite  # type: ignore
        interpreter = tflite.Interpreter(model_path=str(model_path))
        interpreter.allocate_tensors()
        metadata.input_tensors = [
            _tf_tensor_detail(d) for d in interpreter.get_input_details()
        ]
        metadata.output_tensors = [
            _tf_tensor_detail(d) for d in interpreter.get_output_details()
        ]
        return metadata
    except ImportError:
        pass

    # Neither runtime is available; report partial metadata
    metadata.error = (
        "Tensor details unavailable: install tensorflow or tflite-runtime "
        "(`pip install tflite-runtime`) to enable full inspection."
    )
    return metadata


def _dtype_name(dtype_code: int) -> str:
    """Map TFLite dtype enum to a readable string."""
    # Enum values from tensorflow/lite/schema/schema.fbs
    _MAP = {
        0: "FLOAT32",
        1: "FLOAT16",
        2: "INT32",
        3: "UINT8",
        4: "INT64",
        5: "STRING",
        6: "BOOL",
        7: "INT16",
        8: "COMPLEX64",
        9: "INT8",
        10: "FLOAT64",
        11: "COMPLEX128",
        16: "UINT64",
        17: "RESOURCE",
        18: "VARIANT",
        19: "UINT32",
    }
    return _MAP.get(dtype_code, f"UNKNOWN({dtype_code})")


def _tf_tensor_detail(detail: dict) -> TensorInfo:
    """Convert a tflite interpreter tensor detail dict to TensorInfo."""
    import numpy as np  # type: ignore

    dtype_map = {
        "float32": "FLOAT32",
        "float16": "FLOAT16",
        "int32": "INT32",
        "uint8": "UINT8",
        "int8": "INT8",
        "int64": "INT64",
        "bool": "BOOL",
    }
    dtype_str = dtype_map.get(np.dtype(detail["dtype"]).name, str(detail["dtype"]))
    quant = detail.get("quantization", (0.0, 0))
    return TensorInfo(
        name=detail["name"],
        shape=list(detail["shape"]),
        dtype=dtype_str,
        quantization_scale=float(quant[0]),
        quantization_zero_point=int(quant[1]),
    )
