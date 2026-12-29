#!/usr/bin/env python3
"""Download and precompile Brave-level filter lists into APK assets.

Exits non-zero if ANY filter list fails to download, is suspiciously small,
or if compiling `core-adblock/src/main/assets/adblock/engine.dat` fails.
"""

from __future__ import annotations

import hashlib
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RUST_DIR = ROOT / "rust" / "adblock-jni"
OUT_DIR = ROOT / "core-adblock" / "src" / "main" / "assets" / "adblock"
OUT_ENGINE = OUT_DIR / "engine.dat"
OUT_RESOURCES = OUT_DIR / "resources.json"
OUT_META = OUT_DIR / "bundle_meta.json"

MIN_ENGINE_BYTES = 512 * 1024
MIN_RESOURCES_BYTES = 10 * 1024

# Each tuple: (filename, url, min_bytes, min_rules)
FILTER_LISTS = [
    ("01_easylist.txt", "https://easylist.to/easylist/easylist.txt", 200_000, 10_000),
    ("02_easyprivacy.txt", "https://easylist.to/easylist/easyprivacy.txt", 100_000, 5_000),
    ("03_ruadlist.txt", "https://easylist-downloads.adblockplus.org/advblock.txt", 50_000, 2_000),
    ("04_easylist_cookie.txt", "https://easylist-downloads.adblockplus.org/easylist-cookie.txt", 20_000, 500),
    ("05_ublock_filters.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt", 50_000, 1_000),
    ("06_ublock_privacy.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt", 5_000, 50),
    ("07_ublock_badware.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/badware.txt", 10_000, 200),
    ("08_ublock_quick_fixes.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt", 1_000, 5),
    ("09_ublock_unbreak.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/unbreak.txt", 10_000, 200),
    ("10_ublock_resource_abuse.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/resource-abuse.txt", 1_000, 5),
    ("11_ublock_annoyances.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances.txt", 50_000, 1_000),
    ("12_adguard_tracking.txt", "https://filters.adtidy.org/extension/ublock/filters/3.txt", 100_000, 5_000),
    ("13_adguard_mobile.txt", "https://filters.adtidy.org/extension/ublock/filters/11_optimized.txt", 10_000, 200),
    ("14_adguard_annoyances.txt", "https://filters.adtidy.org/extension/ublock/filters/14_optimized.txt", 50_000, 1_000),
    ("15_peter_lowe.txt", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&mimetype=plaintext", 20_000, 1_000),
]


def download_with_retry(url: str, retries: int = 3) -> bytes:
    last_err: Exception | None = None
    for attempt in range(1, retries + 1):
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "serenade-android/filter-bundler"},
            )
            with urllib.request.urlopen(req, timeout=45) as resp:
                if resp.status != 200:
                    raise RuntimeError(f"HTTP {resp.status}")
                return resp.read()
        except (urllib.error.URLError, TimeoutError, RuntimeError) as err:
            last_err = err
            if attempt < retries:
                time.sleep(2 * attempt)
    raise RuntimeError(f"failed after {retries} attempts: {last_err}")


def count_rules(text: str) -> int:
    total = 0
    for line in text.splitlines():
        s = line.strip()
        if s and not s.startswith("!") and not s.startswith("["):
            total += 1
    return total


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    list_summaries: list[dict[str, object]] = []
    total_rules = 0

    with tempfile.TemporaryDirectory(prefix="serenade_filters_") as tmp_str:
        tmp_dir = Path(tmp_str)
        print(f"Downloading {len(FILTER_LISTS)} filter lists...")
        for filename, url, min_bytes, min_rules in FILTER_LISTS:
            try:
                raw = download_with_retry(url)
            except Exception as err:
                print(f"ERROR: failed downloading {filename} ({url}): {err}", file=sys.stderr)
                return 1

            if len(raw) < min_bytes:
                print(
                    f"ERROR: {filename} too small ({len(raw)} bytes < {min_bytes})",
                    file=sys.stderr,
                )
                return 1

            text = raw.decode("utf-8", errors="replace")
            rules = count_rules(text)
            if rules < min_rules:
                print(
                    f"ERROR: {filename} has too few rules ({rules} < {min_rules})",
                    file=sys.stderr,
                )
                return 1

            dest = tmp_dir / filename
            dest.write_text(text, encoding="utf-8")
            total_rules += rules
            list_summaries.append({"file": filename, "url": url, "bytes": len(raw), "rules": rules})
            print(f"  OK {filename}: {len(raw):,} bytes, {rules:,} rules")

        resources_src = (
            Path(os.environ["RESOURCES_JSON_PATH"])
            if os.environ.get("RESOURCES_JSON_PATH")
            else OUT_RESOURCES
        )
        cmd = ["cargo", "run", "--release", "--bin", "build_snapshot", "--", str(tmp_dir), str(OUT_ENGINE)]
        resources_bytes = 0
        resources_count = 0
        resources_sha256 = ""
        if resources_src.is_file():
            raw_res = resources_src.read_bytes()
            if len(raw_res) < MIN_RESOURCES_BYTES:
                print(
                    f"ERROR: {resources_src} too small ({len(raw_res)} bytes < {MIN_RESOURCES_BYTES})",
                    file=sys.stderr,
                )
                return 1
            parsed_res = json.loads(raw_res.decode("utf-8"))
            if not isinstance(parsed_res, list) or not parsed_res:
                print(f"ERROR: {resources_src} must be a non-empty JSON array", file=sys.stderr)
                return 1
            if resources_src.resolve() != OUT_RESOURCES.resolve():
                OUT_RESOURCES.write_bytes(raw_res)
            resources_bytes = len(raw_res)
            resources_count = len(parsed_res)
            resources_sha256 = hashlib.sha256(raw_res).hexdigest()
            cmd.append(str(OUT_RESOURCES))
            print(f"  OK resources.json: {resources_bytes:,} bytes, {resources_count} entries")
        else:
            print(
                f"WARN: {resources_src} not found; building engine.dat without bundled resources.json "
                "(set RESOURCES_JSON_PATH to embed scriptlets & $redirect= rules)",
                file=sys.stderr,
            )

        print("Compiling engine.dat with adblock-rust (build_snapshot)...")
        env = os.environ.copy()
        res = subprocess.run(
            cmd,
            cwd=str(RUST_DIR),
            env=env,
            check=False,
        )
        if res.returncode != 0:
            print(f"ERROR: build_snapshot exited with code {res.returncode}", file=sys.stderr)
            return 1

    if not OUT_ENGINE.is_file() or OUT_ENGINE.stat().st_size < MIN_ENGINE_BYTES:
        size = OUT_ENGINE.stat().st_size if OUT_ENGINE.is_file() else 0
        print(
            f"ERROR: {OUT_ENGINE} missing or too small ({size} bytes < {MIN_ENGINE_BYTES})",
            file=sys.stderr,
        )
        return 1

    engine_bytes = OUT_ENGINE.read_bytes()
    sha256 = hashlib.sha256(engine_bytes).hexdigest()
    meta = {
        "sha256": sha256,
        "engine_bytes": len(engine_bytes),
        "resources_sha256": resources_sha256,
        "resources_bytes": resources_bytes,
        "resources_count": resources_count,
        "list_count": len(list_summaries),
        "total_rules": total_rules,
        "built_at_epoch": int(time.time()),
        "lists": list_summaries,
    }
    OUT_META.write_text(json.dumps(meta, indent=2), encoding="utf-8")
    print(
        f"DONE: {OUT_ENGINE.name} = {len(engine_bytes):,} bytes, "
        f"{OUT_RESOURCES.name} = {resources_bytes:,} bytes ({resources_count} entries), "
        f"{len(list_summaries)} lists, {total_rules:,} rules, sha256={sha256[:12]}..."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
