"""mlprof — host-side CLI for ML Inference Performance Lab."""

from __future__ import annotations

import json
import shutil
import sys
from pathlib import Path
from typing import Optional

import click
from rich.console import Console
from rich.table import Table
from rich import print as rprint

from mlprof import adb as adb_mod
from mlprof.model_inspector import inspect as inspect_model
from mlprof.results import (
    BenchmarkResult,
    ComparisonResult,
    RegressionThreshold,
    check_thresholds,
    compare,
    load_result,
    load_results_from_directory,
)

console = Console()

APP_PACKAGE = "com.mlperflab.app"
REMOTE_RESULTS_DIR = "/sdcard/Android/data/com.mlperflab.app/files/benchmark-results"


# ---------------------------------------------------------------------------
# CLI root
# ---------------------------------------------------------------------------


@click.group()
@click.version_option("0.1.0", prog_name="mlprof")
def main() -> None:
    """
    ML Inference Performance Lab — host-side CLI.

    Orchestrates Android benchmarks via ADB. Run `mlprof <command> --help`
    for options on each subcommand.
    """


# ---------------------------------------------------------------------------
# doctor
# ---------------------------------------------------------------------------


@main.command()
def doctor() -> None:
    """Check host and device environment for benchmarking."""

    ok = True

    console.rule("[bold]Host")

    # adb
    adb_path = adb_mod.find_adb()
    if adb_path:
        console.print(f"  [green]✓[/green] adb          {adb_path}")
    else:
        console.print("  [red]✗[/red] adb          not found in PATH")
        console.print("    Install Android SDK platform-tools and add to PATH.")
        ok = False

    # Python
    console.print(f"  [green]✓[/green] Python       {sys.version.split()[0]}")

    console.rule("[bold]Devices")
    devices = adb_mod.list_devices()
    if not devices:
        console.print("  No devices found.")
        if adb_path:
            console.print("  Connect a device or start an emulator, then run 'adb devices'.")
        ok = False
    else:
        for device in devices:
            state_color = "green" if device.is_available else "yellow"
            state_icon = "✓" if device.is_available else "!"
            console.print(
                f"  [{state_color}]{state_icon}[/{state_color}] "
                f"{device.serial:<20} {device.state:<12} "
                f"{device.model}"
            )
            if device.is_available:
                console.print(f"    Android {device.android_version} (API {device.api_level})  ABI: {device.abi}")

    # App installation
    available_devices = [d for d in devices if d.is_available]
    if available_devices:
        console.rule("[bold]App")
        for device in available_devices:
            installed = adb_mod.is_package_installed(device.serial, APP_PACKAGE)
            if installed:
                console.print(f"  [green]✓[/green] {APP_PACKAGE} installed on {device.serial}")
            else:
                console.print(
                    f"  [yellow]![/yellow] {APP_PACKAGE} not installed on {device.serial}"
                )
                console.print("    Run: ./gradlew :app:installDebug")
                ok = False

    console.rule()
    if ok:
        console.print("[green]Environment ready.[/green]")
    else:
        console.print("[yellow]Issues found — see above.[/yellow]")
        sys.exit(1)


# ---------------------------------------------------------------------------
# devices
# ---------------------------------------------------------------------------


@main.command()
def devices() -> None:
    """List connected ADB devices and their properties."""
    device_list = adb_mod.list_devices()
    if not device_list:
        console.print("No devices found. Run 'adb devices' to check.")
        return

    table = Table(show_header=True, header_style="bold")
    table.add_column("Serial")
    table.add_column("State")
    table.add_column("Model")
    table.add_column("Android")
    table.add_column("API")
    table.add_column("ABI")

    for d in device_list:
        state_style = "green" if d.is_available else "yellow"
        table.add_row(
            d.serial,
            f"[{state_style}]{d.state}[/{state_style}]",
            d.model,
            d.android_version,
            str(d.api_level) if d.api_level else "",
            d.abi,
        )
    console.print(table)


# ---------------------------------------------------------------------------
# inspect
# ---------------------------------------------------------------------------


@main.command()
@click.argument("model", type=click.Path(exists=True, dir_okay=False, path_type=Path))
@click.option("--format", "fmt", type=click.Choice(["text", "json"]), default="text")
def inspect(model: Path, fmt: str) -> None:
    """Show input/output tensor metadata for a .tflite model."""
    metadata = inspect_model(model)

    if fmt == "json":
        out = {
            "path": str(metadata.path),
            "size_bytes": metadata.size_bytes,
            "error": metadata.error,
            "inputs": [
                {
                    "name": t.name,
                    "shape": t.shape,
                    "dtype": t.dtype,
                    "quantization_scale": t.quantization_scale,
                    "quantization_zero_point": t.quantization_zero_point,
                }
                for t in metadata.input_tensors
            ],
            "outputs": [
                {
                    "name": t.name,
                    "shape": t.shape,
                    "dtype": t.dtype,
                }
                for t in metadata.output_tensors
            ],
        }
        click.echo(json.dumps(out, indent=2))
        return

    console.print(f"[bold]{metadata.path.name}[/bold]  ({metadata.size_bytes:,} bytes)")

    if metadata.error:
        console.print(f"[yellow]Note:[/yellow] {metadata.error}")

    if metadata.input_tensors:
        console.print("\n[bold]Inputs:[/bold]")
        for t in metadata.input_tensors:
            q = ""
            if t.quantization_scale != 0.0:
                q = f"  scale={t.quantization_scale:.6f} zero_point={t.quantization_zero_point}"
            console.print(f"  {t.name:<40} {t.dtype:<10} {t.shape}{q}")
    else:
        console.print("\n[dim]Input tensor details not available.[/dim]")

    if metadata.output_tensors:
        console.print("\n[bold]Outputs:[/bold]")
        for t in metadata.output_tensors:
            console.print(f"  {t.name:<40} {t.dtype:<10} {t.shape}")
    else:
        console.print("[dim]Output tensor details not available.[/dim]")


# ---------------------------------------------------------------------------
# compare
# ---------------------------------------------------------------------------


@main.command(name="compare")
@click.argument("baseline", type=click.Path(exists=True, path_type=Path))
@click.argument("candidate", type=click.Path(exists=True, path_type=Path))
@click.option(
    "--fail-if",
    "fail_thresholds",
    multiple=True,
    metavar="METRIC:PCT",
    help="Fail with exit code 1 if metric regresses by more than PCT%. "
         "Example: --fail-if p95_ms:10 --fail-if ips:5",
)
@click.option("--format", "fmt", type=click.Choice(["text", "json"]), default="text")
def compare_cmd(
    baseline: Path,
    candidate: Path,
    fail_thresholds: tuple[str, ...],
    fmt: str,
) -> None:
    """Compare two benchmark result JSON files."""

    baseline_result = load_result(baseline)
    candidate_result = load_result(candidate)
    comparison = compare(baseline_result, candidate_result)

    thresholds = _parse_thresholds(fail_thresholds)

    if fmt == "json":
        out = {
            "baseline": {"id": comparison.baseline_id, "backend": comparison.baseline_backend},
            "candidate": {"id": comparison.candidate_id, "backend": comparison.candidate_backend},
            "deltas": [
                {
                    "metric": d.metric,
                    "baseline": d.baseline,
                    "candidate": d.candidate,
                    "change_pct": round(d.change_pct, 2),
                    "regression": d.regression,
                }
                for d in comparison.deltas
            ],
        }
        click.echo(json.dumps(out, indent=2))
    else:
        _print_comparison(comparison)

    if thresholds:
        violations = check_thresholds(comparison, thresholds)
        if violations:
            console.print("\n[red]Threshold violations:[/red]")
            for v in violations:
                console.print(f"  {v}")
            sys.exit(1)


def _print_comparison(comparison: ComparisonResult) -> None:
    console.print(
        f"[bold]Baseline:[/bold]  {comparison.baseline_id} ({comparison.baseline_backend})"
    )
    console.print(
        f"[bold]Candidate:[/bold] {comparison.candidate_id} ({comparison.candidate_backend})"
    )
    console.print()

    table = Table(show_header=True, header_style="bold")
    table.add_column("Metric", min_width=28)
    table.add_column("Baseline", justify="right")
    table.add_column("Candidate", justify="right")
    table.add_column("Change", justify="right")

    for d in comparison.deltas:
        sign = "+" if d.change_pct >= 0 else ""
        change_style = "red" if d.regression else "green"
        table.add_row(
            d.metric,
            f"{d.baseline:.3f}",
            f"{d.candidate:.3f}",
            f"[{change_style}]{sign}{d.change_pct:.1f}%[/{change_style}]",
        )

    console.print(table)


def _parse_thresholds(raw: tuple[str, ...]) -> list[RegressionThreshold]:
    thresholds = []
    for item in raw:
        try:
            metric, pct_str = item.split(":", 1)
            thresholds.append(RegressionThreshold(metric=metric, max_change_pct=float(pct_str)))
        except (ValueError, IndexError):
            console.print(
                f"[yellow]Warning:[/yellow] invalid threshold format '{item}' "
                "(expected METRIC:PCT, e.g. p95_ms:10)"
            )
    return thresholds


# ---------------------------------------------------------------------------
# recommend
# ---------------------------------------------------------------------------


@main.command()
@click.argument("results_dir", type=click.Path(exists=True, file_okay=False, path_type=Path))
@click.option(
    "--workload",
    type=click.Choice(["burst", "fixed", "sustained"], case_sensitive=False),
    default="fixed",
    show_default=True,
    help="Workload mode for recommendation scoring weights.",
)
@click.option("--format", "fmt", type=click.Choice(["text", "json"]), default="text")
def recommend(results_dir: Path, workload: str, fmt: str) -> None:
    """
    Recommend the best backend from a directory of benchmark results.

    Loads all *.json result files and applies the scoring engine.
    Requires at least two successful results.
    """
    results = load_results_from_directory(results_dir)
    if len(results) < 2:
        console.print(
            f"[red]Need at least 2 result files in {results_dir}; found {len(results)}.[/red]"
        )
        sys.exit(1)

    # Basic scoring: rank by p50 ascending (lower is better),
    # adjusted by sustained degradation for sustained workload.
    # Full weighted scoring lives in the Kotlin engine; this CLI implementation
    # provides a practical host-side approximation for quick comparisons.
    ranked = _rank_results(results, workload)

    if fmt == "json":
        click.echo(json.dumps(
            [{"backend": r.backend_type, "p50_ms": r.latency.p50_ms, "rank": i + 1}
             for i, r in enumerate(ranked)],
            indent=2,
        ))
        return

    console.print(f"[bold]Recommendation[/bold] (workload: {workload})")
    console.print()

    table = Table(show_header=True, header_style="bold")
    table.add_column("Rank")
    table.add_column("Backend")
    table.add_column("P50 ms", justify="right")
    table.add_column("P95 ms", justify="right")
    table.add_column("P99 ms", justify="right")
    table.add_column("IPS", justify="right")
    table.add_column("Degradation", justify="right")

    for i, r in enumerate(ranked):
        rank_str = "[bold green]1[/bold green]" if i == 0 else str(i + 1)
        deg = f"{r.sustained.degradation_pct:+.1f}%" if r.sustained else "n/a"
        table.add_row(
            rank_str,
            r.backend_type,
            f"{r.latency.p50_ms:.2f}",
            f"{r.latency.p95_ms:.2f}",
            f"{r.latency.p99_ms:.2f}",
            f"{r.throughput.ips:.1f}",
            deg,
        )

    console.print(table)
    console.print(
        f"\n[bold]Recommended:[/bold] {ranked[0].backend_type}"
    )
    console.print(
        "[dim]For full weighted scoring and tradeoff analysis, use the Android app "
        "comparison workflow.[/dim]"
    )


def _rank_results(results: list[BenchmarkResult], workload: str) -> list[BenchmarkResult]:
    """Sort results from best to worst for the given workload mode."""
    def score(r: BenchmarkResult) -> float:
        # Lower score = better
        base = r.latency.p50_ms
        if workload == "sustained" and r.sustained:
            # Use final-window P50 for sustained ranking
            base = r.sustained.final_p50_ms
            # Penalise instability
            base += r.latency.stddev_ms * 2
        elif workload == "burst":
            # For burst, init cost matters; approximate as 50ms model load equivalent
            # We don't have init cost in the result model here, so use p95 as proxy
            base = (r.latency.p50_ms + r.latency.p95_ms) / 2
        return base

    return sorted(results, key=score)
