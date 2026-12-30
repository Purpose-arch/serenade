#!/usr/bin/env python3
"""
CI verification script for bundled adblock snapshot artifacts.
Checks presence and minimum sanity size of engine.dat and resources.json.
"""

from pathlib import Path
import json
import sys

ROOT = Path(__file__).resolve().parent.parent
ADBLOCK_ASSETS = ROOT / "core-adblock" / "src" / "main" / "assets" / "adblock"
ENGINE_DAT = ADBLOCK_ASSETS / "engine.dat"
RESOURCES_JSON = ADBLOCK_ASSETS / "resources.json"


def main() -> int:
    ok = True
    if not ENGINE_DAT.is_file() or ENGINE_DAT.stat().st_size == 0:
        print(f"WARN: missing or empty {ENGINE_DAT.relative_to(ROOT)}")
        ok = False
    else:
        print(f"OK: {ENGINE_DAT.relative_to(ROOT)} ({ENGINE_DAT.stat().st_size} bytes)")

    if RESOURCES_JSON.is_file():
        try:
            data = json.loads(RESOURCES_JSON.read_text(encoding="utf-8"))
            count = len(data) if isinstance(data, (list, dict)) else 0
            print(f"OK: {RESOURCES_JSON.relative_to(ROOT)} ({count} entries)")
        except Exception as exc:
            print(f"FAIL: invalid JSON in {RESOURCES_JSON.relative_to(ROOT)}: {exc}")
            ok = False
    else:
        print(f"INFO: {RESOURCES_JSON.relative_to(ROOT)} not bundled yet")

    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
