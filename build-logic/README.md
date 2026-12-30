# Serenade Convention Plugins Blueprint

Shared build constants targeted across all Gradle modules (`app`, `core-design`, `core-data`, `core-adblock`, `core-engine`, `feature-media`):

- `compileSdk`: `36`
- `minSdk`: `24`
- `targetSdk`: `35` (migration checklist to `36`: edge-to-edge insets, predictive back, PiP foldables)
- `jvmTarget`: `17`
- `compose`: enabled only in UI modules (`app`, `core-design`)

Planned convention plugins:
- `serenade.android.library`: applies `com.android.library`, `kotlin.android`, sets SDK & JVM defaults.
- `serenade.android.compose`: layers Compose BOM, compiler plugin, and `buildFeatures.compose = true`.
- `serenade.android.test`: standardizes JUnit/coroutines test dependencies across modules.
