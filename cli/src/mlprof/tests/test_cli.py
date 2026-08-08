"""Tests for CLI commands that don't require adb or a real device."""

from __future__ import annotations

import json
from pathlib import Path

import pytest
from click.testing import CliRunner

from mlprof.cli import main
from mlprof.results import compare, load_result, check_thresholds, RegressionThreshold


# ---------------------------------------------------------------------------
# Fixtures
# ---------------------------------------------------------------------------


def _result_dict(backend: str = "CPU", p50: float = 10.0, p99: float = 15.0) -> dict:
    return {
        "schemaVersion": 1,
        "benchmarkId": f"test-{backend.lower()}",
        "timestamp": "2026-08-08T12:00:00Z",
        "backendType": backend,
        "modelInfo": {"name": "TestModel", "path": "test.tflite", "sizeBytes": 1000},
        "deviceInfo": {
            "manufacturer": "Google", "model": "Pixel 9",
            "androidVersion": "15", "apiLevel": 35, "abi": "arm64-v8a",
        },
        "config": {
            "benchmarkId": f"test-{backend.lower()}", "modelPath": "test.tflite",
            "modelName": "TestModel", "backend": backend,
        },
        "modelLoadMs": 50,
        "warmupDurationMs": 100,
        "latencyStats": {
            "samples": [p50] * 10,
            "minMs": p50, "maxMs": p99, "meanMs": p50, "medianMs": p50,
            "p50Ms": p50, "p90Ms": p99, "p95Ms": p99, "p99Ms": p99,
            "standardDeviationMs": 0.5, "coefficientOfVariation": 0.05,
            "p99ToP50Ratio": p99 / p50, "sampleCount": 10,
        },
        "throughput": {
            "inferencesPerSecond": 1000 / p50, "measuredIterations": 10,
            "totalInferenceDurationMs": int(p50 * 10),
        },
        "status": "SUCCESS",
    }


@pytest.fixture
def runner() -> CliRunner:
    return CliRunner()


@pytest.fixture
def cpu_result_file(tmp_path: Path) -> Path:
    f = tmp_path / "cpu.json"
    f.write_text(json.dumps(_result_dict("CPU", p50=12.0, p99=18.0)), encoding="utf-8")
    return f


@pytest.fixture
def nnapi_result_file(tmp_path: Path) -> Path:
    f = tmp_path / "nnapi.json"
    f.write_text(json.dumps(_result_dict("NNAPI", p50=8.0, p99=11.0)), encoding="utf-8")
    return f


# ---------------------------------------------------------------------------
# CLI version / help
# ---------------------------------------------------------------------------


def test_version(runner: CliRunner) -> None:
    r = runner.invoke(main, ["--version"])
    assert r.exit_code == 0
    assert "0.1.0" in r.output


def test_help(runner: CliRunner) -> None:
    r = runner.invoke(main, ["--help"])
    assert r.exit_code == 0
    assert "doctor" in r.output
    assert "inspect" in r.output
    assert "compare" in r.output
    assert "recommend" in r.output


# ---------------------------------------------------------------------------
# inspect
# ---------------------------------------------------------------------------


def test_inspect_non_tflite_file(runner: CliRunner, tmp_path: Path) -> None:
    bad_file = tmp_path / "not_a_model.bin"
    bad_file.write_bytes(b"\x00" * 16)
    r = runner.invoke(main, ["inspect", str(bad_file)])
    assert r.exit_code == 0
    assert "magic bytes" in r.output


def test_inspect_json_output(runner: CliRunner, tmp_path: Path) -> None:
    bad_file = tmp_path / "model.bin"
    bad_file.write_bytes(b"\x00" * 16)
    r = runner.invoke(main, ["inspect", str(bad_file), "--format", "json"])
    assert r.exit_code == 0
    parsed = json.loads(r.output)
    assert "size_bytes" in parsed
    assert "inputs" in parsed
    assert "outputs" in parsed


# ---------------------------------------------------------------------------
# compare
# ---------------------------------------------------------------------------


def test_compare_shows_deltas(runner: CliRunner, cpu_result_file: Path, nnapi_result_file: Path) -> None:
    r = runner.invoke(main, ["compare", str(cpu_result_file), str(nnapi_result_file)])
    assert r.exit_code == 0
    assert "p50_ms" in r.output
    assert "p99_ms" in r.output


def test_compare_json_output(runner: CliRunner, cpu_result_file: Path, nnapi_result_file: Path) -> None:
    r = runner.invoke(main, ["compare", str(cpu_result_file), str(nnapi_result_file), "--format", "json"])
    assert r.exit_code == 0
    parsed = json.loads(r.output)
    assert "deltas" in parsed
    assert len(parsed["deltas"]) > 0


def test_compare_threshold_pass(runner: CliRunner, cpu_result_file: Path, nnapi_result_file: Path) -> None:
    # NNAPI is faster than CPU so p50 improves (negative change); threshold of 50% not exceeded
    r = runner.invoke(main, [
        "compare", str(cpu_result_file), str(nnapi_result_file),
        "--fail-if", "p50_ms:50",
    ])
    assert r.exit_code == 0


def test_compare_threshold_fail(runner: CliRunner, tmp_path: Path) -> None:
    # Candidate is 50% slower than baseline — exceeds the 10% threshold
    slow_result = tmp_path / "slow.json"
    slow_result.write_text(json.dumps(_result_dict("CPU", p50=18.0, p99=25.0)), encoding="utf-8")
    fast_result = tmp_path / "fast.json"
    fast_result.write_text(json.dumps(_result_dict("CPU", p50=12.0, p99=18.0)), encoding="utf-8")

    r = runner.invoke(main, [
        "compare", str(fast_result), str(slow_result),
        "--fail-if", "p50_ms:10",
    ])
    assert r.exit_code == 1
    assert "p50_ms" in r.output


# ---------------------------------------------------------------------------
# recommend
# ---------------------------------------------------------------------------


def test_recommend_requires_two_results(runner: CliRunner, tmp_path: Path, cpu_result_file: Path) -> None:
    r = runner.invoke(main, ["recommend", str(tmp_path)])
    assert r.exit_code == 1


def test_recommend_ranks_faster_backend_first(
    runner: CliRunner,
    tmp_path: Path,
    cpu_result_file: Path,
    nnapi_result_file: Path,
) -> None:
    # The fixtures already write to tmp_path; just pass that directory directly.
    r = runner.invoke(main, ["recommend", str(tmp_path)])
    assert r.exit_code == 0
    # NNAPI (p50=8ms) should rank ahead of CPU (p50=12ms)
    nnapi_pos = r.output.find("NNAPI")
    cpu_pos = r.output.find("CPU")
    assert nnapi_pos != -1 and cpu_pos != -1
    assert nnapi_pos < cpu_pos


# ---------------------------------------------------------------------------
# results module (unit tests, no CLI)
# ---------------------------------------------------------------------------


def test_compare_p50_change_direction(tmp_path: Path) -> None:
    f1 = tmp_path / "a.json"
    f2 = tmp_path / "b.json"
    f1.write_text(json.dumps(_result_dict("CPU", p50=10.0)), encoding="utf-8")
    f2.write_text(json.dumps(_result_dict("CPU", p50=12.0)), encoding="utf-8")

    r1 = load_result(f1)
    r2 = load_result(f2)
    cmp = compare(r1, r2)

    p50_delta = next(d for d in cmp.deltas if d.metric == "p50_ms")
    assert p50_delta.change_pct == pytest.approx(20.0, rel=1e-3)
    assert p50_delta.regression is True


def test_compare_improvement_not_regression(tmp_path: Path) -> None:
    f1 = tmp_path / "a.json"
    f2 = tmp_path / "b.json"
    f1.write_text(json.dumps(_result_dict("CPU", p50=12.0)), encoding="utf-8")
    f2.write_text(json.dumps(_result_dict("CPU", p50=8.0)), encoding="utf-8")

    r1 = load_result(f1)
    r2 = load_result(f2)
    cmp = compare(r1, r2)

    p50_delta = next(d for d in cmp.deltas if d.metric == "p50_ms")
    assert p50_delta.regression is False


def test_threshold_violation_detected(tmp_path: Path) -> None:
    f1 = tmp_path / "a.json"
    f2 = tmp_path / "b.json"
    f1.write_text(json.dumps(_result_dict("CPU", p50=10.0)), encoding="utf-8")
    f2.write_text(json.dumps(_result_dict("CPU", p50=20.0)), encoding="utf-8")  # +100%

    r1 = load_result(f1)
    r2 = load_result(f2)
    cmp = compare(r1, r2)

    violations = check_thresholds(cmp, [RegressionThreshold("p50_ms", max_change_pct=10.0)])
    assert len(violations) == 1
    assert "p50_ms" in violations[0]


def test_threshold_not_violated_when_within_limit(tmp_path: Path) -> None:
    f1 = tmp_path / "a.json"
    f2 = tmp_path / "b.json"
    f1.write_text(json.dumps(_result_dict("CPU", p50=10.0)), encoding="utf-8")
    f2.write_text(json.dumps(_result_dict("CPU", p50=10.5)), encoding="utf-8")  # +5%

    r1 = load_result(f1)
    r2 = load_result(f2)
    cmp = compare(r1, r2)

    violations = check_thresholds(cmp, [RegressionThreshold("p50_ms", max_change_pct=10.0)])
    assert violations == []
