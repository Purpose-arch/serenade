# Security Policy

## Reporting a Vulnerability

If you discover a security vulnerability in Serenade (for example, WebView bridge bypass, SSL handling issue, download redirect header leak, or Rust/JNI memory/panic bug), please **do not** open a public issue with exploit details.

Instead, report it privately via **GitHub Security Advisories** on this repository (`Security` → `Report a vulnerability`). Include:
- Affected version (`versionName` / commit SHA)
- Steps to reproduce or minimal PoC
- Android & System WebView version

## Verifying Release APKs

Release builds published from `.github/workflows/build.yml` include:
- `SHA256SUMS.txt` checksums
- GitHub Artifact Attestations (SLSA v1.0 build provenance)
- Disabled `dependenciesInfo` block for reproducible APK verification

Verify checksum and provenance locally:

```bash
sha256sum -c SHA256SUMS.txt
gh attestation verify serenade-<tag>-arm64-v8a.apk --repo Purpose-arch/serenade
```

## Security Design Baselines

- Never call `handler.proceed()` on SSL errors without explicit user confirmation.
- Never commit keystores (`.jks`, `.keystore`, `.b64`), secrets, or build outputs (`.apk`, `dist/`, `.cxx/`).
- Wrap all Rust `Java_*` JNI entry points in `panic::catch_unwind(AssertUnwindSafe(...))`.
- Keep `16 KB` ELF page alignment verified via `scripts/check_16kb_alignment.py`.
