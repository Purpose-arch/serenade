# Changelog

Notable milestones in Serenade (`dev.purpose.serenade`). Full history is available via `git log`.

## v0.2.0-beta.9 (2027-01-02)

- **Stability & clean bounds:** Completely removed address-bar island-morphing (`top_bar_clearance.js`, CSS viewport hacks, `focusin` scroll hijacking, and `ptr_state` IPC). WebView now uses honest native Compose padding, fixing clipped headers, blank screens, and stray selection handles.
- **On-demand tools & lighter adblock:** Kept aggressive adblock (`shouldInterceptRequest`, cosmetic injection, `$websocket`), scoped `MutationObserver` to `document.head` without `subtree: true`, cached generic browser package queries, added `-PskipAdblockVerify=true` for local debug UI builds, and moved periodic filter sync behind `setRequiresBatteryNotLow(true)`. PiP, element picker, zapper, unpicker, and text-block extraction now inject strictly on tap.
- **Liquid 120Hz physics:** Replaced fixed `tween` releases with `SereneMotion.SettleSpring` / `SpatialSpring`, `VelocityTracker` projection, `rubberBand` overdrag, and interruptible `drag.stop()` across `PrismMorphMenu`, `SiteInfoSheet`, `BottomOmniboxSheet`, `DownloadProgressPill`, `DepthStackTabSwitcher`, `SheetNavigationHost`, `AdaptiveAddressBar`, `EdgeSwipeNavigator`, and `SereneGlassToast`.
- **Deep cleanup:** Removed 40 unused JS assets (`78 KB`), 20 dead Kotlin files (`BarHidePlan`, `BrowserMotionState`, `ImeToolbarSync`, and stubs) plus their `baseline-prof.txt` entries, and unused `androidx.credentials` / `androidx.biometric.compose` dependencies.

## v0.1.0 (2027-01-01)

- **Top bar & scroll stability (`beta.63` – `beta.71`):** Switched top-bar clearance to discrete native Compose insets (removing JS DOM header shifting), smoothed floating glass island morph and spring collapse with liquid-glass menu peel, fixed bottom viewport clipping, and stabilized `scrollY` and touch-event offsets in `PullToReloadContainer` / `SerenadeWebViewHost` during bar collapse and expansion.
- **Updates & UI polish (`beta.61` – `beta.66`):** Added manual update check feedback and R8 keep rules for `GitHubReleaseInfo` / `GitHubReleaseAsset`, fixed pill text clipping and vertical layout jumps via subpixel `translationY`, and refined pull-to-refresh and tab-stack fling physics.
- **Android 16 & reproducible builds (`beta.60`):** Bumped `targetSdk` to `36` and added `dependenciesInfo { includeInApk = false; includeInBundle = false }` in `app/build.gradle.kts`.
- **Supply chain & CI:** Enabled `validateDistributionUrl=true` and download retries in `gradle-wrapper.properties`; added `repo-quality` job, `cargo test --lib`, and advisory `cargo clippy` in `ci.yml`; added SLSA build provenance (`actions/attest-build-provenance`) in `build.yml`; added `.github/renovate.json` with 7-day `minimumReleaseAge`.
- **Reliability & security fixes:** Fixed a concurrent race condition in `ContentBridge.allowRate()` using CAS; added modern `onTrimMemory()` handling (`TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_BACKGROUND`) in `MainActivity` and `WebViewPool.trimUnderMemoryPressure()`; added local redacted `AppExitDiagnostics` (`ApplicationExitInfo`, API 30+) with unit tests.
- **Filter resilience:** Added `SERENADE_FILTER_MIRRORS_JSON` fallback mirror support in `scripts/bundle_adblock_filters.py` to handle single-host outages cleanly.
- **Quality gates & docs:** Added `scripts/check_repo_quality.py`, `core-engine/src/main/assets/js/tsconfig.json`, `README.md`, `THREAT_MODEL.md`, `SECURITY.md`, `CONTRIBUTING.md`, and `CHANGELOG.md`.

## v0.1.0-beta.59 (2026-12-31)
- UI/UX, animations, dissolved top bar, site info sheet, and theme fixes.

## v0.1.0-beta.53 – beta.58 (2026-12-30)
- Full performance pass (Baseline Profile, R8, lazy JS loading, Rust `opt-level = 3`), configuration cache fix in `verifyBundledAdblock`, pull-to-reload tuning, and hide-blocks persistence fix.

## v0.1.0-beta.47 – beta.52 (2026-12-29 – 2026-12-30)
- Split `BrowserViewModel` into isolated controllers, added `SiteInfoSheet` and origin-aware `ContentBridge`, hardened Rust `adblock-jni` (`list_preparser.rs`, trust validation, debug mode), and completed 64/64 animation & motion tasks.
