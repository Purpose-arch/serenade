# Contributing to Serenade

Thanks for contributing! Read [`AGENTS.md`](AGENTS.md) and [`TODO.md`](TODO.md) before starting work.

## Core Principles

- **Universal fixes only:** Do not hardcode domain-specific hacks in Kotlin, JS, or Rust. Enforced by `scripts/lint_no_hardcoded_domains.py`.
- **Clean decomposition:** Split code by responsibility and readability rather than arbitrary line caps.
- **No dead stubs:** Every new module, flag, or bridge must be wired end-to-end.
- **Honest verification:** Clearly list which checks you actually ran (`gradlew`, `cargo`, `node`, `python3`, or on-device tests) and which were skipped.

## Code Conventions

- **Kotlin:** 4-space indentation, `val` by default, named arguments, trailing commas.
- **Rust / JNI:** Wrap all `Java_*` functions in `panic::catch_unwind`, avoid `unwrap()` on untrusted input, preserve 16 KB ELF alignment.
- **Localization:** Add user-facing strings to both `app/src/main/res/values/strings.xml` and `app/src/main/res/values-ru/strings.xml`.

## Before Opening a PR

```bash
python3 scripts/lint_no_hardcoded_domains.py
python3 scripts/check_repo_quality.py
for f in core-engine/src/main/assets/js/*.js; do node --check "$f"; done
./gradlew testDebugUnitTest --no-daemon
cd rust/adblock-jni && cargo check --all-targets && cargo test --lib
```

## Releases

Releases are cut via `./ship.sh <beta|patch|minor|major|release> "<commit message>"` which bumps versions, checks repo hygiene, tags, and pushes to trigger `.github/workflows/build.yml`.
