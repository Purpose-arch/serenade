# Serenade — актуальные правила разработки и архитектура

Этот файл задаёт рабочие правила для агентов и разработчиков в репозитории `dev.purpose.serenade`.

## 1. Приоритет документов

**`TODO.md` — главный источник истины.** Если старые ограничения или привычки конфликтуют с `TODO.md`, побеждает `TODO.md`.

## 2. Направление продукта

Serenade — быстрый, приватный и визуально цельный Android-браузер на базе `WebView` + `Rust adblock-jni` с полным набором современных возможностей:

- **Только универсальные решения.** Запрещён хардкод под конкретные домены/сайты — любые фиксы WebView, adblock, косметики, медиа и совместимости должны работать универсально для всех сайтов.
- **Сильная многоуровневая защита:** `shouldInterceptRequest`, Service Worker interception, `list_preparser.rs` (uBO `!#if`/`!#else`/`!#endif`, BOM, hosts→ABP), типизированные `BlockedResponse` (`200 OK` + 1×1 GIF), косметические правила и scriptlets в `scriptletGlobals`-замыкании, `ContentBridge` (origin-aware `WebMessageListener`), `SitePolicy`, `AuthCookieAllowedDomain`, `CookiesControlStore`, `FingerprintSeedManager`, `AutoconsentReloadLoopDetector`, `DownloadRedirectInterceptor`, `FilterListContentValidator`.
- **Полноценные возможности браузера (из `TODO.md`):**
  - Изолированные профили/контейнеры поверх `androidx.webkit` `MULTI_PROFILE`.
  - Элемент-пикер, Element Zapper, Element Unpicker и управление правилами `domain##selector`.
  - Извлечение текста (Readability + `JSON-LD` `articleBody`), Reader Mode, экспорт в Markdown/PDF.
  - Встроенный перевод страниц/абзацев (`text_node_monitor.js`), PDF-просмотрщик, озвучка (TTS).
  - `MediaHub`, `grabber_scan.js`, запрет автовоспроизведения, фоновое воспроизведение (`background_playback.js`), PiP.
  - Поиск по странице (`find_scan.js`), DevTools (`devtools_network.js` и др.) за флагом, кастомные поисковики/`!bang`, кастомизация тулбара.
  - Импорт/экспорт закладок (Netscape HTML) и правил.
  - `UserscriptMetadataParser` (`@match`, `@include`, `@exclude`, `@run-at`, `@grant`, `@require`).
- **Локализация:** поддерживаются английский (`app/src/main/res/values/strings.xml`) и русский (`app/src/main/res/values-ru/strings.xml`) с учётом `settings.appLanguage`. Существующая сдержанная типографика и единая монолинейная иконография сохраняются.
- **Настоящий Liquid Glass и плавная физика:** AGSL-шейдеры (`RuntimeShaderCache`, `LiquidGlassLens`), пружинная физика (`SereneMotion`, `PrismPopupPhysics`), обновления анимаций в `graphicsLayer` и уважение `rememberPrefersReducedMotion()`.
- **Без движка Gecko/Chromium fork:** основой остаётся системный Android `WebView` + `androidx.webkit`.

## 3. Архитектура и модули

- `app/` — Compose UI (`BrowserScreen`, `SiteInfoSheet`, `PrismMorphMenu`, `DepthStackTabSwitcher`, `SettingsScreen`, `FlagsDebugScreen`) и изолированные контроллеры в `app/.../ui/controllers/` (`TabSessionController`, `DownloadsController`, `SitePolicyController`, `PageToolsController`, `UpdateController`, `BrowserDialogQueue`). `BrowserViewModel` держится тонким фасадом.
- `core-adblock/` — `AdblockManager`, `BlockedResponse`, `BlockedEventLog`, `FilterListContentValidator`, `FilterUpdateWorker`.
- `core-data/` — Room 3.0 (`exportSchema = true`), `SitePolicy`, `CookiesControlStore`, `AutoconsentReloadLoopDetector`, `FingerprintSeedManager`, `UserElementRuleCodec`, `UrlTrackingCleaner`, `BookmarkHtmlCodec`, `SearchResolver`.
- `core-design/` — палитры, `SereneMotion`, `SereneGlass`, `RuntimeShaderCache`, `LiquidGlassLens`, иконки и тактильный отклик (`SereneHaptics`).
- `core-engine/` — `WebViewPool`, `HardenedWebSettings`, `SerenadeWebViewClient`, `SerenadeWebChromeClient`, `ContentBridge`, `ContentScopeConfig`, `LocalCrashLog`, `UserscriptInjector`, `UserscriptMetadataParser`, `EngineBootstrap` и JS-модули в `assets/js/`.
- `feature-media/` — `MediaHub`, `DownloadWorker`, `DownloadRedirectInterceptor`, `DownloadOpener`, `BlobDownloadSaver`, `ImageActionHelper`, `PipController`, `BackgroundMediaService`, `GitHubUpdateChecker`.
- `rust/adblock-jni/` — нативный движок `adblock-rust` (`arc-swap`, `list_preparser.rs`, `panic::catch_unwind` на всех JNI-входах, `scriptletGlobals`).

## 4. Правила кода и безопасности

- **Чистая декомпозиция вместо искусственного лимита строк.** Жёсткое правило `< 800` строк снято (по `TODO.md`): файлы делятся по зонам ответственности и читаемости, а не ради сжатия.
- **Никаких заглушек и скрытых багов.** Каждая интеграция доводится до рабочего состояния и подключается в рантайм, а не остаётся мёртвым файлом.
- **Безопасность WebView и сети:**
  - Никогда не вызывать `handler.proceed()` на SSL-ошибках молча.
  - Не выдавать camera/mic/geo permissions без явного подтверждения.
  - Держать `allowFileAccess = false` и `allowContentAccess = false`.
  - В `ContentBridge` проверять `isMainFrame`, лимит размера и rate-limit; в `evaluateJavascript` экранировать строки через `JSONObject.quote` / `JSONArray`.
  - При редиректах загрузок снимать чувствительные заголовки (`Cookie`, `Authorization`, `Referer`) при downgrade/смене домена (`DownloadRedirectInterceptor`).
  - В `app/proguard-rules.pro` сохранять `@JavascriptInterface`, `WebMessageListener`, `$$serializer` и системные entry points.
- **Rust / JNI:** оборачивать все `Java_*` функции в `panic::catch_unwind(AssertUnwindSafe(...))`, сохранять 16 KB ELF page alignment.
- **Kotlin Conventions:** 4 пробела, `val` по умолчанию, именованные аргументы, trailing commas.
- **Чистый репозиторий:** не коммитить ключи/keystore (`.jks`, `.keystore`, `.b64`), `.apk`, `dist/`, `.cxx/`.

## 5. Проверка, честность и релиз (`ship.sh`)

- **Честность верификации:** никогда не заявлять, что «сборка и тесты прошли», если `gradlew`, `cargo`, `node` или тест на устройстве фактически не запускались. Всегда явно перечислять, что проверено, а что нет.
- **Выпуск билдов:** `./ship.sh <beta|patch|minor|major|release> "<commit message>"` из корня репозитория. Скрипт инкрементирует версию, проверяет отсутствие запрещённых файлов, при наличии инструментов гоняет `./gradlew testDebugUnitTest --no-daemon` и `cargo check` / `cargo ndk`, коммитит, ставит тег и пушит в `origin`.
- **Контроль жестов и слоёв UI:** следить за изоляцией `pointerInput`, границами `graphicsLayer`/`clipPath`, отсутствием рывков в парных переходах и поддержкой `rememberPrefersReducedMotion()`.
