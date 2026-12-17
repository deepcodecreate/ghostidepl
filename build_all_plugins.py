#!/usr/bin/env python3
"""Build every Ghost IDE plugin in this repository with Gradle and collect its .gpl.

Each top-level plugin folder contains one Gradle project (the directory with
settings.gradle). The script runs ``gradlew assembleRelease`` (or ``assembleDebug``)
for each plugin one by one, copies the generated APK to
``<plugin>/<name>.gpl`` (the name expected by open.json / already used in the
repository) and mirrors every produced .gpl into a single output folder.

Usage:
    python3 build_all_plugins.py                 # build all plugins (release)
    python3 build_all_plugins.py --debug         # build debug variant
    python3 build_all_plugins.py --only CodeSnap,go
    python3 build_all_plugins.py --skip jadx
    python3 build_all_plugins.py --clean
    python3 build_all_plugins.py --list
"""

from __future__ import annotations

import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
import zipfile
from dataclasses import dataclass
from pathlib import Path

def _load_rich():
    try:
        from rich.console import Console
        from rich.progress import (
            BarColumn,
            MofNCompleteColumn,
            Progress,
            SpinnerColumn,
            TextColumn,
            TimeElapsedColumn,
        )
        return Console, BarColumn, MofNCompleteColumn, Progress, SpinnerColumn, TextColumn, TimeElapsedColumn
    except ImportError:
        pass

    vendor = Path(
        os.environ.get(
            "GHOST_BUILD_PYLIBS",
            str(Path.home() / ".local" / "share" / "ghost-plugin-builder" / "pylibs"),
        )
    )
    vendor.mkdir(parents=True, exist_ok=True)
    print(f"rich not found; installing it locally into {vendor} (system packages untouched)", file=sys.stderr)
    env = os.environ.copy()
    env["PIP_DISABLE_PIP_VERSION_CHECK"] = "1"
    subprocess.run(
        [
            sys.executable,
            "-m",
            "pip",
            "install",
            "--quiet",
            "--target",
            str(vendor),
            "--break-system-packages",
            "rich",
        ],
        env=env,
        check=False,
    )
    if not (vendor / "rich").is_dir():
        raise SystemExit("rich is not available; install it locally or run: pip install rich")
    sys.path.insert(0, str(vendor))
    from rich.console import Console
    from rich.progress import (
        BarColumn,
        MofNCompleteColumn,
        Progress,
        SpinnerColumn,
        TextColumn,
        TimeElapsedColumn,
    )
    return Console, BarColumn, MofNCompleteColumn, Progress, SpinnerColumn, TextColumn, TimeElapsedColumn


(
    Console,
    BarColumn,
    MofNCompleteColumn,
    Progress,
    SpinnerColumn,
    TextColumn,
    TimeElapsedColumn,
) = _load_rich()

SKIP_DIRS = {"gpl_output", "build_logs", "__pycache__"}
IGNORED_PARTS = {".gradle", "build", ".git", ".cg", ".acside", ".idea", "__pycache__"}
DEFAULT_ANDROID_SDK = Path("/root/Android/sdk")
DEFAULT_TIMEOUT = 1800


@dataclass
class Plugin:
    folder: Path
    project: Path
    gpl_name: str

    @property
    def log_name(self) -> str:
        return re.sub(r"[^A-Za-z0-9._-]+", "_", self.folder.name).strip("_") or "plugin"


def load_gpl_names(root: Path) -> dict[str, str]:
    """Map plugin folder name -> expected .gpl file name from open.json."""
    names: dict[str, str] = {}
    open_json = root / "open.json"
    if not open_json.is_file():
        return names
    try:
        entries = json.loads(open_json.read_text(encoding="utf-8"))
    except (OSError, ValueError) as exc:
        print(f"warning: could not read open.json ({exc})", file=sys.stderr)
        return names
    if not isinstance(entries, list):
        return names
    for entry in entries:
        if not isinstance(entry, dict):
            continue
        folder = entry.get("name")
        gpl_url = entry.get("gplfile")
        if isinstance(folder, str) and isinstance(gpl_url, str) and gpl_url:
            filename = gpl_url.rstrip("/").rsplit("/", 1)[-1]
            if filename.endswith(".gpl"):
                names[folder] = filename
    return names


def find_project(folder: Path) -> Path | None:
    """Return the shallowest gradle project directory inside a plugin folder."""
    if (folder / "settings.gradle").is_file():
        return folder
    try:
        children = sorted(folder.iterdir(), key=lambda p: p.name)
    except OSError:
        return None
    for child in children:
        if child.is_dir() and child.name not in IGNORED_PARTS and not child.name.startswith("."):
            if (child / "settings.gradle").is_file():
                return child
    # Fallback for a project nested deeper, while pruning build/cache folders.
    for current, dirs, files in os.walk(folder):
        current_path = Path(current)
        depth = len(current_path.relative_to(folder).parts)
        dirs[:] = sorted(
            d for d in dirs if d not in IGNORED_PARTS and not d.startswith(".")
        )
        if "settings.gradle" in files:
            return current_path
        if depth >= 3:
            dirs[:] = []
    return None


def resolve_gpl_name(folder: Path, open_names: dict[str, str]) -> str:
    expected = open_names.get(folder.name)
    if expected:
        return expected
    existing = sorted(folder.glob("*.gpl"))
    if existing:
        return existing[0].name
    clean = re.sub(r"[^A-Za-z0-9._-]+", "_", folder.name.strip()).strip("_")
    return f"{clean or 'plugin'}.gpl"


def discover_plugins(root: Path) -> list[Plugin]:
    open_names = load_gpl_names(root)
    plugins: list[Plugin] = []
    for child in sorted(root.iterdir(), key=lambda p: p.name.lower()):
        if not child.is_dir() or child.name.startswith(".") or child.name in SKIP_DIRS:
            continue
        project = find_project(child)
        if project is None:
            continue
        plugins.append(
            Plugin(
                folder=child,
                project=project,
                gpl_name=resolve_gpl_name(child, open_names),
            )
        )
    return plugins


def build_env() -> dict[str, str]:
    env = os.environ.copy()
    if not env.get("ANDROID_HOME") and not env.get("ANDROID_SDK_ROOT") and DEFAULT_ANDROID_SDK.is_dir():
        env["ANDROID_HOME"] = str(DEFAULT_ANDROID_SDK)
        env["ANDROID_SDK_ROOT"] = str(DEFAULT_ANDROID_SDK)
    return env


def gradle_command(project: Path, task: str, clean: bool) -> list[str]:
    gradlew = project / "gradlew"
    cmd = ["sh", str(gradlew), "--console=plain"]
    if clean:
        cmd.append("clean")
    cmd.append(task)
    return cmd


def find_apk(project: Path, variant: str) -> Path | None:
    apk_dir = project / "app" / "build" / "outputs" / "apk" / variant
    if not apk_dir.is_dir():
        return None
    apks = sorted(p for p in apk_dir.glob("*.apk") if p.is_file())
    if not apks:
        return None
    # Prefer the standard single APK produced by assemble<Variant>.
    preferred = [p for p in apks if "unsigned" in p.name or p.name == f"app-{variant}.apk"]
    return (preferred or apks)[0]


def validate_apk(apk: Path) -> str | None:
    try:
        with zipfile.ZipFile(apk) as zf:
            names = zf.namelist()
    except (OSError, zipfile.BadZipFile) as exc:
        return f"not a valid APK/ZIP: {exc}"
    if "assets/plugin.json" not in names:
        return "missing assets/plugin.json"
    if not any(re.fullmatch(r"classes\d*\.dex", name) for name in names):
        return "missing classes*.dex"
    return None


def tail_file(path: Path, lines: int = 30) -> str:
    try:
        content = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return ""
    return "\n".join(content[-lines:])


def human_size(num_bytes: int) -> str:
    value = float(num_bytes)
    for unit in ("B", "KB", "MB", "GB"):
        if value < 1024 or unit == "GB":
            return f"{value:.1f} {unit}" if unit != "B" else f"{int(value)} B"
        value /= 1024
    return f"{num_bytes} B"


def build_plugin(
    plugin: Plugin,
    variant: str,
    clean: bool,
    timeout: int,
    log_dir: Path,
    out_dir: Path,
    env: dict[str, str],
    verbose: bool,
) -> tuple[bool, str, Path | None]:
    task = "assembleDebug" if variant == "debug" else "assembleRelease"
    if not (plugin.project / "gradlew").is_file():
        return False, f"gradlew not found in {plugin.project}", None

    log_path = log_dir / f"{plugin.log_name}.log"
    cmd = gradle_command(plugin.project, task, clean)
    started = time.monotonic()
    proc = None
    try:
        with log_path.open("w", encoding="utf-8", errors="replace") as log_file:
            if verbose:
                proc = subprocess.Popen(
                    cmd,
                    cwd=str(plugin.project),
                    env=env,
                    stdout=subprocess.PIPE,
                    stderr=subprocess.STDOUT,
                    text=True,
                    errors="replace",
                )
                assert proc.stdout is not None
                for line in proc.stdout:
                    sys.stdout.write(f"    {line}")
                    log_file.write(line)
                returncode = proc.wait(timeout=timeout)
            else:
                proc = subprocess.run(
                    cmd,
                    cwd=str(plugin.project),
                    env=env,
                    stdout=log_file,
                    stderr=subprocess.STDOUT,
                    timeout=timeout,
                )
                returncode = proc.returncode
    except subprocess.TimeoutExpired:
        if proc is not None and proc.poll() is None:
            proc.kill()
            proc.wait()
        return False, f"timed out after {timeout}s (log: {log_path})", log_path
    except OSError as exc:
        return False, f"failed to launch gradle: {exc}", log_path

    elapsed = time.monotonic() - started
    if returncode != 0:
        return False, f"gradle exited with code {returncode} after {elapsed:.0f}s (log: {log_path})", log_path

    apk = find_apk(plugin.project, variant)
    if apk is None:
        return False, f"no .apk produced in app/build/outputs/apk/{variant} (log: {log_path})", log_path

    problem = validate_apk(apk)
    if problem:
        return False, f"invalid APK {apk.name}: {problem}", log_path

    target = plugin.folder / plugin.gpl_name
    try:
        shutil.copy2(apk, target)
        out_dir.mkdir(parents=True, exist_ok=True)
        shutil.copy2(apk, out_dir / plugin.gpl_name)
    except OSError as exc:
        return False, f"could not copy {apk.name} to {target}: {exc}", log_path

    try:
        os.chmod(target, 0o644)
        os.chmod(out_dir / plugin.gpl_name, 0o644)
    except OSError:
        pass

    size = target.stat().st_size
    return True, f"{apk.name} -> {plugin.gpl_name} ({human_size(size)}, {elapsed:.0f}s)", log_path


def parse_names(value: str) -> set[str]:
    return {part.strip().lower() for part in value.split(",") if part.strip()}


def main() -> int:
    root = Path(__file__).resolve().parent
    parser = argparse.ArgumentParser(description="Build all Ghost IDE plugins and collect .gpl files.")
    parser.add_argument("--debug", action="store_true", help="build assembleDebug instead of assembleRelease")
    parser.add_argument("--clean", action="store_true", help="run gradle clean before assembling each plugin")
    parser.add_argument("--only", default="", help="comma-separated plugin folder names to build")
    parser.add_argument("--skip", default="", help="comma-separated plugin folder names to skip")
    parser.add_argument("--list", action="store_true", help="list discovered plugins and exit")
    parser.add_argument("--fail-fast", action="store_true", help="stop at the first failed plugin")
    parser.add_argument("--verbose", action="store_true", help="stream full gradle output to the console")
    parser.add_argument("--timeout", type=int, default=DEFAULT_TIMEOUT, help="per-plugin timeout in seconds")
    parser.add_argument("--out", default=str(root / "gpl_output"), help="folder collecting all produced .gpl files")
    parser.add_argument("--logs", default=str(root / "build_logs"), help="folder for gradle logs")
    args = parser.parse_args()

    console = Console()
    variant = "debug" if args.debug else "release"
    out_dir = Path(args.out).expanduser().resolve()
    log_dir = Path(args.logs).expanduser().resolve()
    log_dir.mkdir(parents=True, exist_ok=True)

    console.print("[dim]Scanning plugin folders...[/dim]")
    plugins = discover_plugins(root)
    if args.only:
        wanted = parse_names(args.only)
        plugins = [p for p in plugins if p.folder.name.lower() in wanted]
    if args.skip:
        skipped = parse_names(args.skip)
        plugins = [p for p in plugins if p.folder.name.lower() not in skipped]

    if not plugins:
        console.print("[red]No plugins found.[/red]")
        return 1

    if args.list:
        console.print(f"[bold]Found {len(plugins)} plugin(s):[/bold]")
        for plugin in plugins:
            console.print(
                f"  [cyan]{plugin.folder.name:<24}[/cyan] "
                f"{str(plugin.project.relative_to(root)):<36} -> [green]{plugin.gpl_name}[/green]"
            )
        return 0

    env = build_env()
    if not env.get("ANDROID_HOME") and not env.get("ANDROID_SDK_ROOT"):
        console.print(
            "[yellow]warning:[/yellow] ANDROID_HOME / ANDROID_SDK_ROOT is not set "
            "and /root/Android/sdk was not found"
        )

    console.print(f"Building [bold]{len(plugins)}[/bold] plugin(s) [cyan]{variant}[/cyan] -> {out_dir}")
    succeeded: list[Plugin] = []
    failed: list[tuple[Plugin, str]] = []

    progress = Progress(
        SpinnerColumn(),
        TextColumn("[bold cyan]{task.description}"),
        BarColumn(),
        MofNCompleteColumn(),
        TimeElapsedColumn(),
        console=console,
        transient=False,
    )
    with progress:
        overall = progress.add_task("starting...", total=len(plugins))
        for index, plugin in enumerate(plugins, start=1):
            label = f"[{index}/{len(plugins)}] {plugin.folder.name} ({plugin.project.relative_to(root)}) -> {plugin.gpl_name}"
            progress.update(overall, description=label)
            progress.refresh()
            ok, message, log_path = build_plugin(
                plugin, variant, args.clean, args.timeout, log_dir, out_dir, env, args.verbose
            )
            if ok:
                succeeded.append(plugin)
                progress.console.print(f"  [green]OK[/green]   {plugin.folder.name}: {message}")
            else:
                failed.append((plugin, message))
                progress.console.print(f"  [red]FAIL[/red] {plugin.folder.name}: {message}")
                if log_path is not None and not args.verbose:
                    snippet = tail_file(log_path)
                    if snippet:
                        for line in snippet.splitlines():
                            progress.console.print(f"    [dim]{line}[/dim]")
                if args.fail_fast:
                    break
            progress.advance(overall, 1)

    console.print()
    console.print(
        f"[bold]Done:[/bold] [green]{len(succeeded)} succeeded[/green], "
        f"[red]{len(failed)} failed[/red]"
    )
    if succeeded:
        console.print(f"Collected .gpl files in: [cyan]{out_dir}[/cyan]")
    if failed:
        console.print("[red]Failed plugins:[/red]")
        for plugin, message in failed:
            console.print(f"  - {plugin.folder.name}: {message}")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
