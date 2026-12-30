#!/usr/bin/env python3
"""
Custom static lint checker for Serenade:
1. Flags raw addJavascriptInterface calls outside SerenadeWebViewHost.kt.
2. Flags suspicious hardcoded ad/tracker domain rules in Kotlin source files.
"""

from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parent.parent
SRC_DIRS = [
    ROOT / "app" / "src" / "main",
    ROOT / "core-engine" / "src" / "main",
    ROOT / "core-adblock" / "src" / "main",
    ROOT / "core-data" / "src" / "main",
    ROOT / "core-design" / "src" / "main",
    ROOT / "feature-media" / "src" / "main",
]

ALLOWED_JS_INTERFACE_FILES = {"SerenadeWebViewHost.kt"}
JS_INTERFACE_RE = re.compile(r"\.addJavascriptInterface\s*\(")
HARDCODED_URL_FILTER_RE = re.compile(r'\|\|[a-z0-9-]+\.[a-z]{2,}\^', re.IGNORECASE)


def main() -> int:
    issues: list[str] = []
    scanned = 0
    for src_dir in SRC_DIRS:
        if not src_dir.exists():
            continue
        for kt_file in src_dir.rglob("*.kt"):
            scanned += 1
            text = kt_file.read_text(encoding="utf-8", errors="ignore")
            for idx, line in enumerate(text.splitlines(), start=1):
                stripped = line.strip()
                if stripped.startswith("//") or stripped.startswith("*"):
                    continue
                if JS_INTERFACE_RE.search(line) and kt_file.name not in ALLOWED_JS_INTERFACE_FILES:
                    issues.append(
                        f"[JS_INTERFACE] {kt_file.relative_to(ROOT)}:{idx}: raw addJavascriptInterface outside SerenadeWebViewHost.kt"
                    )
                if HARDCODED_URL_FILTER_RE.search(line):
                    issues.append(
                        f"[HARDCODED_RULE] {kt_file.relative_to(ROOT)}:{idx}: hardcoded ABP domain filter in Kotlin code"
                    )

    print(f"Lint scanned {scanned} Kotlin files.")
    if issues:
        for issue in issues:
            print(issue)
        return 1
    print("OK: 0 custom lint issues found.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
