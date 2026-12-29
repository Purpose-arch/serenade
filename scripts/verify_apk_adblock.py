#!/usr/bin/env python3
"""Fail CI if an APK is missing libadblock_jni.so, engine.dat, or a declared resources.json."""

from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

REQUIRED_SO = "lib/arm64-v8a/libadblock_jni.so"
REQUIRED_ENGINE = "assets/adblock/engine.dat"
REQUIRED_RESOURCES = "assets/adblock/resources.json"
REQUIRED_META = "assets/adblock/bundle_meta.json"
MIN_ENGINE_BYTES = 512 * 1024
MIN_RESOURCES_BYTES = 10 * 1024


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: verify_apk_adblock.py <path-to-apk>", file=sys.stderr)
        return 1

    apk = Path(sys.argv[1])
    if not apk.is_file():
        print(f"ERROR: APK not found: {apk}", file=sys.stderr)
        return 1

    with zipfile.ZipFile(apk, "r") as zf:
        infos = {i.filename: i.file_size for i in zf.infolist()}
        meta_raw = zf.read(REQUIRED_META) if REQUIRED_META in infos else b"{}"

    missing = [p for p in (REQUIRED_SO, REQUIRED_ENGINE, REQUIRED_META) if p not in infos]
    if missing:
        print(f"ERROR: {apk.name} is missing required adblock payloads: {', '.join(missing)}", file=sys.stderr)
        return 1

    engine_size = infos[REQUIRED_ENGINE]
    if engine_size < MIN_ENGINE_BYTES:
        print(
            f"ERROR: {REQUIRED_ENGINE} inside {apk.name} is too small ({engine_size} bytes < {MIN_ENGINE_BYTES})",
            file=sys.stderr,
        )
        return 1

    meta = json.loads(meta_raw.decode("utf-8", errors="replace") or "{}")
    expects_resources = bool(meta.get("resources_count")) or bool(meta.get("resources_sha256"))
    resources_size = infos.get(REQUIRED_RESOURCES, 0)
    if expects_resources:
        if REQUIRED_RESOURCES not in infos:
            print(
                f"ERROR: {apk.name} bundle_meta.json declares resources.json, but {REQUIRED_RESOURCES} is missing",
                file=sys.stderr,
            )
            return 1
        if resources_size < MIN_RESOURCES_BYTES:
            print(
                f"ERROR: {REQUIRED_RESOURCES} inside {apk.name} is too small ({resources_size} bytes < {MIN_RESOURCES_BYTES})",
                file=sys.stderr,
            )
            return 1
    elif REQUIRED_RESOURCES not in infos:
        print(
            f"WARN: {apk.name} does not contain {REQUIRED_RESOURCES} (scriptlets & $redirect= disabled until bundled)",
            file=sys.stderr,
        )

    print(
        f"OK: {apk.name} contains {REQUIRED_SO} ({infos[REQUIRED_SO]:,} B), "
        f"{REQUIRED_ENGINE} ({engine_size:,} B), {REQUIRED_RESOURCES} ({resources_size:,} B), "
        f"{REQUIRED_META} ({infos[REQUIRED_META]:,} B)"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
