#!/usr/bin/env python3
"""Download and precompile Brave-level filter lists into APK assets.

Exits non-zero if ANY filter list fails to download, is suspiciously small,
returns an HTML error page, or if compiling
`core-adblock/src/main/assets/adblock/engine.dat` fails.
"""

from __future__ import annotations

import hashlib
import http.client
import json
import os
import ssl
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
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
MAX_INCLUDE_DEPTH = 4
USER_AGENT = "serenade-android/filter-bundler"

# Each tuple: (filename, url, min_bytes, min_rules)
FILTER_LISTS = [
    ("01_easylist.txt", "https://easylist.to/easylist/easylist.txt", 200_000, 10_000),
    ("02_easyprivacy.txt", "https://easylist.to/easylist/easyprivacy.txt", 100_000, 5_000),
    ("03_ruadlist.txt", "https://easylist-downloads.adblockplus.org/ruadlist.txt", 50_000, 2_000),
    ("04_easylist_cookie.txt", "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt", 20_000, 500),
    ("05_ublock_filters.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt", 50_000, 1_000),
    ("06_ublock_privacy.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt", 5_000, 50),
    ("07_ublock_badware.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/badware.txt", 10_000, 200),
    ("08_ublock_quick_fixes.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt", 1_000, 5),
    ("09_ublock_unbreak.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/unbreak.txt", 10_000, 200),
    ("10_ublock_resource_abuse.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/resource-abuse.txt", 1_000, 5),
    ("11_ublock_annoyances.txt", "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances-others.txt", 50_000, 1_000),
    ("12_adguard_tracking.txt", "https://filters.adtidy.org/extension/ublock/filters/3.txt", 100_000, 5_000),
    ("13_adguard_mobile.txt", "https://filters.adtidy.org/extension/ublock/filters/11_optimized.txt", 10_000, 200),
    ("14_adguard_annoyances.txt", "https://filters.adtidy.org/extension/ublock/filters/14_optimized.txt", 50_000, 1_000),
    ("15_peter_lowe.txt", "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&mimetype=plaintext", 20_000, 1_000),
    ("16_adguard_base.txt", "https://filters.adtidy.org/extension/ublock/filters/2_optimized.txt", 100_000, 5_000),
]


def looks_like_html(text: str) -> bool:
    head = text.lstrip()[:64].lower()
    return head.startswith("<!doctype html") or head.startswith("<html")


def download_with_retry(url: str, retries: int = 5, timeout: int = 45) -> tuple[bytes, str]:
    """Download URL with retry/backoff, returning (raw_bytes, final_url)."""
    last_err: Exception | None = None
    for attempt in range(1, retries + 1):
        try:
            req = urllib.request.Request(
                url,
                headers={
                    "User-Agent": USER_AGENT,
                    "Connection": "close",
                },
            )
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                if resp.status != 200:
                    raise RuntimeError(f"HTTP {resp.status}")
                data = resp.read()
                return data, resp.geturl()
        except urllib.error.HTTPError as err:
            last_err = err
            # Do not waste retries on permanent 404/410 responses.
            if err.code in (404, 410):
                raise RuntimeError(f"HTTP {err.code}") from err
        except (
            urllib.error.URLError,
            TimeoutError,
            RuntimeError,
            ssl.SSLError,
            http.client.HTTPException,
            OSError,
        ) as err:
            last_err = err

        if attempt < retries:
            time.sleep(min(15, 2**attempt))

    raise RuntimeError(f"failed after {retries} attempts: {last_err}")


def expand_includes(
    text: str,
    base_url: str,
    seen_urls: set[str],
    depth: int = 0,
) -> tuple[str, int, int]:
    """Expand `!#include <path>` directives with deduplication and cycle protection.

    Returns (expanded_text, expanded_count, skipped_count).
    """
    if depth >= MAX_INCLUDE_DEPTH:
        return text, 0, 0

    out_lines: list[str] = []
    expanded_count = 0
    skipped_count = 0

    for line in text.splitlines():
        stripped = line.strip()
        if not stripped.startswith("!#include"):
            out_lines.append(line)
            continue

        parts = stripped.split(None, 1)
        if len(parts) != 2 or not parts[1].strip():
            continue

        target = parts[1].strip()
        include_url = urllib.parse.urljoin(base_url, target)
        if include_url in seen_urls:
            skipped_count += 1
            continue

        parsed = urllib.parse.urlparse(include_url)
        if parsed.scheme not in ("http", "https"):
            print(f"    WARN: skipping unsupported include scheme: {include_url}", file=sys.stderr)
            skipped_count += 1
            continue

        seen_urls.add(include_url)
        try:
            inc_raw, inc_final_url = download_with_retry(include_url, retries=3, timeout=30)
            inc_text = inc_raw.decode("utf-8", errors="replace")
            if looks_like_html(inc_text):
                raise RuntimeError("response looks like HTML instead of filter list")
            seen_urls.add(inc_final_url)
            nested_text, nested_exp, nested_skip = expand_includes(
                inc_text,
                inc_final_url,
                seen_urls,
                depth=depth + 1,
            )
            out_lines.append(f"! --- begin include: {include_url} ---")
            out_lines.append(nested_text)
            out_lines.append(f"! --- end include: {include_url} ---")
            expanded_count += 1 + nested_exp
            skipped_count += nested_skip
        except Exception as err:
            print(f"    WARN: skipping optional include {include_url}: {err}", file=sys.stderr)
            skipped_count += 1

    return "\n".join(out_lines) + "\n", expanded_count, skipped_count


def count_rules(text: str) -> int:
    total = 0
    for line in text.splitlines():
        s = line.strip()
        if s and not s.startswith("!") and not s.startswith("["):
            total += 1
    return total


def load_filter_mirrors() -> dict[str, list[str]]:
    raw = os.environ.get("SERENADE_FILTER_MIRRORS_JSON", "").strip()
    if not raw:
        return {}
    try:
        parsed = json.loads(raw)
    except json.JSONDecodeError as err:
        print(f"WARN: ignoring invalid SERENADE_FILTER_MIRRORS_JSON: {err}", file=sys.stderr)
        return {}
    if not isinstance(parsed, dict):
        return {}
    return {
        str(k): [str(u) for u in v if isinstance(u, str) and u.startswith(("http://", "https://"))]
        for k, v in parsed.items()
        if isinstance(v, list)
    }


def download_with_mirrors(
    filename: str,
    primary_url: str,
    mirrors: dict[str, list[str]],
) -> tuple[bytes, str]:
    candidates = [primary_url, *mirrors.get(filename, [])]
    errors: list[str] = []
    for idx, candidate in enumerate(candidates):
        try:
            data, final_url = download_with_retry(candidate)
            if idx > 0:
                print(f"    WARN: {filename} loaded from fallback mirror: {candidate}", file=sys.stderr)
            return data, final_url
        except Exception as err:
            errors.append(f"{candidate}: {err}")
    raise RuntimeError("; ".join(errors))


def main() -> int:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    list_summaries: list[dict[str, object]] = []
    total_rules = 0
    mirrors = load_filter_mirrors()
    # Pre-seed canonical URLs so cross-list `!#include` directives do not duplicate rules.
    seen_urls: set[str] = {url for _, url, _, _ in FILTER_LISTS}

    with tempfile.TemporaryDirectory(prefix="serenade_filters_") as tmp_str:
        tmp_dir = Path(tmp_str)
        print(f"Downloading {len(FILTER_LISTS)} filter lists...")
        for filename, url, min_bytes, min_rules in FILTER_LISTS:
            try:
                raw, final_url = download_with_mirrors(filename, url, mirrors)
            except Exception as err:
                print(f"ERROR: failed downloading {filename} ({url}): {err}", file=sys.stderr)
                return 1

            raw_text = raw.decode("utf-8", errors="replace")
            if looks_like_html(raw_text):
                print(f"ERROR: {filename} ({url}) returned HTML instead of a filter list", file=sys.stderr)
                return 1

            seen_urls.add(final_url)
            text, inc_ok, inc_skip = expand_includes(raw_text, final_url, seen_urls)
            encoded = text.encode("utf-8")

            if len(encoded) < min_bytes:
                print(
                    f"ERROR: {filename} too small ({len(encoded)} bytes < {min_bytes})",
                    file=sys.stderr,
                )
                return 1

            rules = count_rules(text)
            if rules < min_rules:
                print(
                    f"ERROR: {filename} has too few rules ({rules} < {min_rules})",
                    file=sys.stderr,
                )
                return 1

            dest = tmp_dir / filename
            dest.write_bytes(encoded)
            total_rules += rules
            list_summaries.append(
                {
                    "file": filename,
                    "url": final_url,
                    "bytes": len(encoded),
                    "rules": rules,
                    "includes_expanded": inc_ok,
                    "includes_skipped": inc_skip,
                }
            )
            inc_note = f", +{inc_ok} includes" if inc_ok else ""
            print(f"  OK {filename}: {len(encoded):,} bytes, {rules:,} rules{inc_note}")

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
            try:
                parsed_res = json.loads(raw_res.decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError) as err:
                print(f"ERROR: {resources_src} is not valid UTF-8 JSON: {err}", file=sys.stderr)
                return 1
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
