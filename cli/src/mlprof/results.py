"""Result file loading, comparison, and regression detection."""

from __future__ import annotations

import json
from dataclasses import dataclass
from pathlib import Path
from typing import Optional


@dataclass
class LatencyStats:
    p50_ms: float
    p95_ms: float
    p99_ms: float
    mean_ms: float
    stddev_ms: float
    cov: float
    p99_to_p50: float
    sample_count: int


@dataclass
class ThroughputStats:
    ips: float
    iterations: int
    total_inference_ms: int


@dataclass
class SustainedStats:
    initial_p50_ms: float
    final_p50_ms: float
    degradation_pct: float


@dataclass
class BenchmarkResult:
    schema_version: int
    benchmark_id: str
    timestamp: str
    model_name: str
    backend_type: str
    latency: LatencyStats
    throughput: ThroughputStats
    sustained: Optional[SustainedStats]
    device_model: str
    api_level: int
    raw: dict  # the full parsed JSON for fields not modelled above


def load_result(path: Path) -> BenchmarkResult:
    """Load a single benchmark result JSON file."""
    with open(path, encoding="utf-8") as f:
        raw = json.load(f)

    lat = raw["latencyStats"]
    thr = raw["throughput"]
    sus_raw = raw.get("sustainedPerformance")
    device = raw.get("deviceInfo", {})

    sustained = None
    if sus_raw:
        sustained = SustainedStats(
            initial_p50_ms=sus_raw["initialWindowP50Ms"],
            final_p50_ms=sus_raw["finalWindowP50Ms"],
            degradation_pct=sus_raw["degradationPercent"],
        )

    return BenchmarkResult(
        schema_version=raw.get("schemaVersion", 1),
        benchmark_id=raw.get("benchmarkId", ""),
        timestamp=raw.get("timestamp", ""),
        model_name=raw.get("modelInfo", {}).get("name", ""),
        backend_type=raw.get("backendType", ""),
        latency=LatencyStats(
            p50_ms=lat["p50Ms"],
            p95_ms=lat["p95Ms"],
            p99_ms=lat["p99Ms"],
            mean_ms=lat["meanMs"],
            stddev_ms=lat["standardDeviationMs"],
            cov=lat["coefficientOfVariation"],
            p99_to_p50=lat["p99ToP50Ratio"],
            sample_count=lat["sampleCount"],
        ),
        throughput=ThroughputStats(
            ips=thr["inferencesPerSecond"],
            iterations=thr["measuredIterations"],
            total_inference_ms=thr.get("totalInferenceDurationMs", 0),
        ),
        sustained=sustained,
        device_model=f"{device.get('manufacturer', '')} {device.get('model', '')}".strip(),
        api_level=device.get("apiLevel", 0),
        raw=raw,
    )


def load_results_from_directory(directory: Path) -> list[BenchmarkResult]:
    """Load all *.json files from a directory."""
    results = []
    for path in sorted(directory.glob("*.json")):
        try:
            results.append(load_result(path))
        except (KeyError, json.JSONDecodeError) as e:
            # Skip files that don't match the result schema
            pass
    return results


@dataclass
class MetricDelta:
    metric: str
    baseline: float
    candidate: float
    change_pct: float
    regression: bool  # True if candidate is worse

    def summary(self) -> str:
        sign = "+" if self.change_pct >= 0 else ""
        flag = "  ⚠" if self.regression else ""
        return f"  {self.metric:<30} {self.baseline:>8.2f} → {self.candidate:>8.2f}  ({sign}{self.change_pct:.1f}%){flag}"


@dataclass
class ComparisonResult:
    baseline_id: str
    candidate_id: str
    baseline_backend: str
    candidate_backend: str
    deltas: list[MetricDelta]
    regressions: list[MetricDelta]


def compare(baseline: BenchmarkResult, candidate: BenchmarkResult) -> ComparisonResult:
    """Compute metric-by-metric comparison between two results."""
    deltas: list[MetricDelta] = []

    def delta(name: str, base: float, cand: float, lower_is_better: bool = True) -> MetricDelta:
        if base == 0:
            pct = 0.0
        else:
            pct = (cand - base) / abs(base) * 100.0
        # Regression: latency increase (lower_is_better=True) or throughput decrease
        regress = pct > 0 if lower_is_better else pct < 0
        return MetricDelta(name, base, cand, pct, regress)

    deltas.append(delta("p50_ms", baseline.latency.p50_ms, candidate.latency.p50_ms))
    deltas.append(delta("p95_ms", baseline.latency.p95_ms, candidate.latency.p95_ms))
    deltas.append(delta("p99_ms", baseline.latency.p99_ms, candidate.latency.p99_ms))
    deltas.append(delta("mean_ms", baseline.latency.mean_ms, candidate.latency.mean_ms))
    deltas.append(delta("stddev_ms", baseline.latency.stddev_ms, candidate.latency.stddev_ms))
    deltas.append(delta("ips", baseline.throughput.ips, candidate.throughput.ips, lower_is_better=False))

    if baseline.sustained and candidate.sustained:
        deltas.append(delta(
            "degradation_pct",
            baseline.sustained.degradation_pct,
            candidate.sustained.degradation_pct,
        ))

    regressions = [d for d in deltas if d.regression]
    return ComparisonResult(
        baseline_id=baseline.benchmark_id,
        candidate_id=candidate.benchmark_id,
        baseline_backend=baseline.backend_type,
        candidate_backend=candidate.backend_type,
        deltas=deltas,
        regressions=regressions,
    )


@dataclass
class RegressionThreshold:
    metric: str
    max_change_pct: float  # positive = allow this % of regression


def check_thresholds(
    comparison: ComparisonResult,
    thresholds: list[RegressionThreshold],
) -> list[str]:
    """Returns a list of threshold violation messages, empty if all pass."""
    violations: list[str] = []
    for threshold in thresholds:
        for delta in comparison.deltas:
            if delta.metric == threshold.metric and delta.change_pct > threshold.max_change_pct:
                violations.append(
                    f"{delta.metric}: {delta.change_pct:+.1f}% exceeds threshold of +{threshold.max_change_pct:.1f}%"
                )
    return violations
