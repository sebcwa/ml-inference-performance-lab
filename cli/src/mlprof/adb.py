"""ADB device management and command execution."""

from __future__ import annotations

import json
import shutil
import subprocess
from dataclasses import dataclass, field
from pathlib import Path
from typing import Optional


@dataclass
class AdbDevice:
    serial: str
    state: str
    model: str = ""
    product: str = ""
    api_level: int = 0
    abi: str = ""
    android_version: str = ""

    @property
    def is_available(self) -> bool:
        return self.state == "device"

    def short_description(self) -> str:
        parts = [self.serial, self.state]
        if self.model:
            parts.append(self.model)
        if self.android_version:
            parts.append(f"Android {self.android_version} (API {self.api_level})")
        if self.abi:
            parts.append(self.abi)
        return "  ".join(parts)


def find_adb() -> Optional[str]:
    """Return path to adb executable, or None if not found."""
    return shutil.which("adb")


def list_devices() -> list[AdbDevice]:
    """Return all devices known to adb, regardless of state."""
    adb = find_adb()
    if not adb:
        return []

    result = subprocess.run(
        [adb, "devices", "-l"],
        capture_output=True, text=True, timeout=10,
    )
    devices: list[AdbDevice] = []
    for line in result.stdout.splitlines()[1:]:
        line = line.strip()
        if not line:
            continue
        parts = line.split()
        if len(parts) < 2:
            continue
        serial, state = parts[0], parts[1]
        props: dict[str, str] = {}
        for token in parts[2:]:
            if ":" in token:
                k, _, v = token.partition(":")
                props[k] = v
        devices.append(AdbDevice(
            serial=serial,
            state=state,
            model=props.get("model", ""),
            product=props.get("product", ""),
        ))

    # Populate API level and ABI for available devices
    for device in devices:
        if device.is_available:
            device.api_level = _getprop_int(adb, device.serial, "ro.build.version.sdk")
            device.abi = _getprop(adb, device.serial, "ro.product.cpu.abi")
            device.android_version = _getprop(adb, device.serial, "ro.build.version.release")
            if not device.model:
                device.model = _getprop(adb, device.serial, "ro.product.model")

    return devices


def adb_shell(
    serial: str,
    command: str,
    timeout: int = 30,
) -> tuple[int, str, str]:
    """Run a shell command on the device. Returns (returncode, stdout, stderr)."""
    adb = find_adb()
    if not adb:
        return -1, "", "adb not found"
    result = subprocess.run(
        [adb, "-s", serial, "shell", command],
        capture_output=True, text=True, timeout=timeout,
    )
    return result.returncode, result.stdout.strip(), result.stderr.strip()


def adb_push(serial: str, local_path: Path, remote_path: str) -> bool:
    """Push a file to the device. Returns True on success."""
    adb = find_adb()
    if not adb:
        return False
    result = subprocess.run(
        [adb, "-s", serial, "push", str(local_path), remote_path],
        capture_output=True, text=True, timeout=60,
    )
    return result.returncode == 0


def adb_pull(serial: str, remote_path: str, local_path: Path) -> bool:
    """Pull a file from the device. Returns True on success."""
    adb = find_adb()
    if not adb:
        return False
    result = subprocess.run(
        [adb, "-s", serial, "pull", remote_path, str(local_path)],
        capture_output=True, text=True, timeout=60,
    )
    return result.returncode == 0


def is_package_installed(serial: str, package_name: str) -> bool:
    _, out, _ = adb_shell(serial, f"pm list packages {package_name}")
    return package_name in out


def _getprop(adb: str, serial: str, prop: str) -> str:
    result = subprocess.run(
        [adb, "-s", serial, "shell", "getprop", prop],
        capture_output=True, text=True, timeout=5,
    )
    return result.stdout.strip()


def _getprop_int(adb: str, serial: str, prop: str) -> int:
    val = _getprop(adb, serial, prop)
    try:
        return int(val)
    except (ValueError, TypeError):
        return 0
