# Threat Model — Serenade

This document defines what Serenade protects against, what it does **not** protect against, and key architectural trust boundaries.

## Protected Assets & Guarantees

1. **Web content isolation & request blocking:**
   - Third-party ads, trackers, and known badware blocked before network fetch via `rust/adblock-jni` (`adblock-rust`) and `ServiceWorkerController`.
   - `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, and `allowUniversalAccessFromFileURLs` are explicitly disabled in `HardenedWebSettings`.
   - SSL errors never proceed silently; user confirmation is strictly single-origin (`onProceedOnce`).
   - Downloads strip sensitive headers (`Cookie`, `Authorization`, `Referer`) on downgrade or cross-domain redirect (`DownloadRedirectInterceptor`).
2. **Private tabs:**
   - Backed by `androidx.webkit` `MULTI_PROFILE` (`serenade_private_tab`) with cookie, cache, and `WebStorage` wipe on tab close.
   - `FLAG_SECURE` is enabled while in private mode to block screenshots and recents previews.
3. **Zero telemetry:**
   - No third-party analytics, ad SDKs, or automatic crash reporting SDKs.
   - `AppExitDiagnostics` uses local `ApplicationExitInfo` (API 30+) and redacts URLs, cookies, and tokens before user-initiated export.
4. **Build & supply-chain integrity:**
   - Release APKs exclude Google's non-reproducible `dependenciesInfo` block, verify 16 KB ELF page alignment, publish `SHA256SUMS.txt`, and generate SLSA build provenance attestations in CI.

## Out of Scope / Known Limitations

- **System WebView engine vulnerabilities:** Serenade relies on Android System WebView (not a forked Chromium/Gecko engine). Keep your device's System WebView up to date.
- **Compromised OS / rooted device:** Local databases, active cookies, and process memory are not protected against root-level attackers or physical access to an unlocked device.
- **JS execution world isolation (tracked in roadmap):** Full migration of all injected scripts and remaining `addJavascriptInterface` fallbacks (`SerenadeShieldBridge`) to `WebViewCompat.WORLD_ISOLATED` is tracked in `TODO.md` and requires CI compilation against `androidx.webkit:1.18.0`.
- **Network anonymity:** Serenade is a privacy browser, not a VPN or Tor client. Your IP address remains visible to destination websites unless routed through a separate VPN.
- **Default allowlists / anti-breakage:** Built-in filter lists (`uBlock unbreak`, `quick-fixes`, auth/challenge exemptions) intentionally avoid breaking login/payment flows; review `scripts/bundle_adblock_filters.py` for exact upstream list URLs.
