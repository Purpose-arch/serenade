#!/usr/bin/env python3
"""Zero-dependency repository quality gate for Serenade (local + CI)."""

from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ERRORS: list[str] = []
WARNINGS: list[str] = []


def err(msg: str) -> None:
    ERRORS.append(msg)


def warn(msg: str) -> None:
    WARNINGS.append(msg)


def check_json_files() -> int:
    count = 0
    targets = list((ROOT / "core-data" / "schemas").rglob("*.json"))
    renovate = ROOT / ".github" / "renovate.json"
    if renovate.is_file():
        targets.append(renovate)
    tsconfig = ROOT / "core-engine" / "src" / "main" / "assets" / "js" / "tsconfig.json"
    if tsconfig.is_file():
        targets.append(tsconfig)
    for path in targets:
        count += 1
        try:
            json.loads(path.read_text(encoding="utf-8"))
        except Exception as exc:
            err(f"Invalid JSON: {path.relative_to(ROOT)} ({exc})")
    return count


def check_gradle_hardening() -> None:
    app_gradle = (ROOT / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    m = re.search(r"\btargetSdk\s*=\s*(\d+)", app_gradle)
    if not m or int(m.group(1)) < 36:
        err("app/build.gradle.kts: targetSdk must be >= 36 for Android 16 / Play Store compliance")
    if "includeInApk = false" not in app_gradle:
        err("app/build.gradle.kts: dependenciesInfo.includeInApk = false is missing (breaks reproducible APKs)")
    if "isMinifyEnabled = true" not in app_gradle:
        warn("app/build.gradle.kts: R8 minification is not enabled for release")

    wrapper = (ROOT / "gradle" / "wrapper" / "gradle-wrapper.properties").read_text(encoding="utf-8")
    if "validateDistributionUrl=true" not in wrapper:
        err("gradle/wrapper/gradle-wrapper.properties: validateDistributionUrl must be true")


def check_kotlin_safety() -> int:
    kt_files = [
        p
        for p in ROOT.rglob("*.kt")
        if "/build/" not in p.as_posix() and "/.gradle/" not in p.as_posix() and "/src/test/" not in p.as_posix()
    ]
    for path in kt_files:
        text = path.read_text(encoding="utf-8", errors="replace")
        rel = path.relative_to(ROOT)
        if re.search(r"\bGlobalScope\b", text):
            err(f"{rel}: GlobalScope usage is forbidden")
        if re.search(r"\brunBlocking\b", text):
            err(f"{rel}: runBlocking usage is forbidden in production sources")
        if "handler.proceed()" in text and "onProceedOnce" not in text:
            err(f"{rel}: handler.proceed() must only execute behind explicit user confirmation (onProceedOnce)")
    return len(kt_files)


def check_docs_present() -> None:
    required = ["README.md", "SECURITY.md", "THREAT_MODEL.md", "CONTRIBUTING.md", "CHANGELOG.md", "AGENTS.md", "TODO.md"]
    for name in required:
        if not (ROOT / name).is_file():
            err(f"Missing required repository document: {name}")


def check_strings_parity() -> None:
    import xml.etree.ElementTree as ET

    en_path = ROOT / "app" / "src" / "main" / "res" / "values" / "strings.xml"
    ru_path = ROOT / "app" / "src" / "main" / "res" / "values-ru" / "strings.xml"
    if not (en_path.is_file() and ru_path.is_file()):
        warn("strings.xml EN/RU pair not found")
        return
    en = {e.attrib["name"] for e in ET.parse(en_path).findall("string") if "name" in e.attrib}
    ru = {e.attrib["name"] for e in ET.parse(ru_path).findall("string") if "name" in e.attrib}
    missing_ru = sorted(en - ru)
    extra_ru = sorted(ru - en)
    if missing_ru:
        err(f"Missing Russian translations in values-ru/strings.xml: {missing_ru[:10]}")
    if extra_ru:
        warn(f"Extra keys in values-ru/strings.xml not in English: {extra_ru[:10]}")


def main() -> int:
    json_count = check_json_files()
    check_gradle_hardening()
    kt_count = check_kotlin_safety()
    check_docs_present()
    check_strings_parity()

    for w in WARNINGS:
        print(f"WARN: {w}", file=sys.stderr)
    if ERRORS:
        for e in ERRORS:
            print(f"FAIL: {e}", file=sys.stderr)
        print(f"\nQuality gate FAILED with {len(ERRORS)} error(s).", file=sys.stderr)
        return 1

    print(
        f"OK: Quality gate passed ({kt_count} Kotlin files, {json_count} JSON files, "
        f"Gradle API 36 + reproducible APK flags, docs present, {len(WARNINGS)} warnings)."
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
