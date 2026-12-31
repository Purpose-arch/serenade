# Serenade

Fast, private, visually cohesive Android browser built on **system Android WebView (`androidx.webkit:1.18.0`)**, **Jetpack Compose**, **Room 3.0.3**, and a native **Rust `adblock-rust` JNI engine** (16 KB ELF page-aligned).

- **Package:** `dev.purpose.serenade`
- **Current version:** `0.1.0-beta.59` (`compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`, `arm64-v8a`)
- **Localization:** English and Russian (`values/`, `values-ru/`)
- **Telemetry:** Zero analytics, crash-upload, or tracking SDKs

## Architecture

```
serenade/
├── app/                 # Compose UI, AdaptiveAddressBar, DepthStackTabSwitcher, PrismMorphMenu, thin ViewModel + controllers
├── core-design/         # Liquid Glass (AGSL RuntimeShader), SereneMotion springs, icons, haptics
├── core-data/           # Room 3.0.3 (exportSchema=true), SitePolicy, cookies/permissions, bookmarks, search
├── core-adblock/        # AdblockManager, FilterUpdateWorker, BlockedEventLog, FilterListContentValidator
├── core-engine/         # WebViewPool (LRU-4 + MULTI_PROFILE), ContentBridge, AppExitDiagnostics, 49 JS assets
├── feature-media/       # Media3 background playback, PiP, DownloadWorker, redirect sanitizer, blob saving
├── rust/adblock-jni/    # Native adblock-rust engine (arc-swap, list_preparser.rs, catch_unwind JNI guards)
└── scripts/             # Filter bundling (with fallback mirrors), 16 KB alignment, APK & repo quality checks
```

## Key Privacy & Security Properties

- **Multi-layer ad & tracker blocking:** `shouldInterceptRequest`, `ServiceWorkerController`, `list_preparser.rs`, cosmetic rules, and scriptlets — bundled offline into `engine.dat` with mirror fallback.
- **Hardened WebView defaults:** `allowFileAccess = false`, `allowContentAccess = false`, no silent `handler.proceed()` on SSL errors, origin-aware `ContentBridge` with rate-limiting and payload caps.
- **Local diagnostics only:** `AppExitDiagnostics` reads Android `ApplicationExitInfo` (API 30+) locally and redacts URLs and tokens before any user-initiated export.
- **Reproducible release pipeline:** `dependenciesInfo` excluded from APKs, 16 KB ELF alignment verification, SHA-256 checksums, and GitHub SLSA build provenance attestations.

## Local Checks & Build

```bash
# Fast zero-dependency repo quality & domain lint checks
python3 scripts/lint_no_hardcoded_domains.py
python3 scripts/check_repo_quality.py

# JS asset syntax check
for f in core-engine/src/main/assets/js/*.js; do node --check "$f"; done

# Android unit tests & Rust checks
./gradlew testDebugUnitTest --no-daemon
cd rust/adblock-jni && cargo check --all-targets && cargo test --lib
```

Release builds are automated in GitHub Actions via `.github/workflows/build.yml` and triggered with `./ship.sh <beta|patch|minor|major|release> "<message>"`.

## Documentation

- [`THREAT_MODEL.md`](THREAT_MODEL.md) — security guarantees, trust boundaries, and non-goals
- [`SECURITY.md`](SECURITY.md) — vulnerability reporting and APK verification
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — setup, conventions, and PR checklist
- [`CHANGELOG.md`](CHANGELOG.md) — release history
- [`TODO.md`](TODO.md) — completed spec checklist and active roadmap
