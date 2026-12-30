# Serenade — Master Architecture & Engineering TODO

Сводный план архитектурных перестроек, исправлений безопасности, улучшений движка, новых функций, UI/GPU-полировки и тестирования на основе полного анализа всех 18 репозиториев в `.ref/` и текущей кодовой базы Serenade (`0.1.0-beta.46`, `minSdk 24`, `targetSdk 35`, `compileSdk 36`).

**Правило проекта:** только универсальные решения — никакого хардкода под конкретные домены/сайты.  
**Обозначения приоритета:**
- `P0` — критично (безопасность, стабильность, архитектура, потеря данных/поломка сайтов)
- `P1` — высокий приоритет (крупный качественный скачок UX/функциональности/скорости)
- `P2` — средний приоритет (расширение возможностей и доводка)
- `P3` — полировка, экспериментальные фичи, гигиена репозитория

---

## 1. Глобальная архитектура и декомпозиция

### 1.1. Разрезка God-класса `BrowserViewModel.kt`
Сейчас `BrowserViewModel.kt` (757 строк) отвечает одновременно за вкладки, историю, закладки, загрузки, adblock-обновления, пикер элементов, извлечение текста, обновления APK, диалоги, тосты, Room и `WebViewPool`.
- Источники: `.ref/duckduckgo-android/{browser-api,site-preferences,site-permissions,downloads}`, `.ref/ClintBrowser/app/src/main/java/com/jhaiian/clint/browser/delegates/`.
- Целевые файлы: `app/src/main/java/dev/purpose/serenade/ui/BrowserViewModel.kt`, новые контроллеры в `app/src/main/java/dev/purpose/serenade/ui/controllers/`.

- [x] `P0` Вынести управление жизненным циклом вкладок, переключением Normal/Private, LRU-гибернацией и сохранением `open_tabs` в `TabSessionController`. — _(источник: `duckduckgo-android/browser-api`, `ClintBrowser/.../delegates/` · аудит: `BrowserViewModel.kt`)_
- [x] `P0` Вынести загрузки, `blob:`/`data:` сохранение, тосты завершения и `DownloadOpener` в `DownloadsController`. — _(источник: `duckduckgo-android/downloads` · аудит: `BrowserViewModel.kt`)_
- [x] `P0` Вынести per-site правила (`user_element_rules`, `darkModeOverride`, `desktopMode`, `thirdPartyCookiesAllowed`, `adblockDisabled`) в `SitePolicyController`. — _(источник: `duckduckgo-android/site-preferences` · аудит: `BrowserViewModel.kt`)_
- [x] `P1` Вынести логику проверки/скачивания/установки APK (`GitHubUpdateChecker`) в `UpdateController`. — _(аудит: `BrowserViewModel.kt`, `GitHubUpdateChecker`)_
- [x] `P1` Вынести пикер элементов, `page_text_extractor`, `ImageActionHelper` в `PageToolsController`. — _(аудит: `BrowserViewModel.kt`, `ImageActionHelper`)_
- [x] `P1` Вынести `PendingPermissionPrompt`, `PendingJsDialog`, `PendingSslError`, `PendingExternalAppPrompt` в отдельный `BrowserDialogQueue` (исключить перезапись одного диалога другим). — _(аудит: `BrowserViewModel.kt`)_
- [x] `P1` Оставить `BrowserViewModel` тонким фасадом (< 300 строк), агрегирующим `StateFlow` контроллеров. — _(аудит: `BrowserViewModel.kt`)_
- [x] `P2` Устранить утечку логики в `BrowserScreen.kt` (757 строк): вынести анимации свайпа/параллакса в отдельный `BrowserMotionState` и разгрузить `BrowserScreen`. — _(аудит: `BrowserScreen.kt`)_

### 1.2. Единый **Site Policy Engine** и мульти-контейнеры (профили)
Сейчас политика защиты, куки и режимы отображения размазаны между глобальными `BrowserSettings`, `HardenedWebSettings.kt`, `SitePreferenceEntity` (частично неиспользуемой в UI) и `UserElementRuleEntity`.
- Источники: `.ref/duckduckgo-android/{site-preferences,site-permissions,cookies,app-database/.../AuthCookieAllowedDomainEntity.kt}`, `.ref/ClintBrowser/.../cookiescontrol/CookiesControlStore.kt`.
- Целевые файлы: `core-data/src/main/java/dev/purpose/serenade/data/db/`, `core-engine/src/main/java/dev/purpose/serenade/engine/HardenedWebSettings.kt`, `WebViewPool.kt`.

- [x] `P0` Спроектировать единый `SitePolicy` (пара `profileId + host`) как единственный источник правды для: `adblockEnabled`, `cosmeticFilteringEnabled`, `scriptletsEnabled`, `thirdPartyCookiesAllowed`, `darkModeOverride`, `desktopMode`, `jsEnabled`, `autoplayAllowed`, `mediaBackgroundAllowed`, `zoomLevel`. — _(источник: `duckduckgo-android/site-preferences`, `duckduckgo-android/site-permissions` · аудит: `HardenedWebSettings.kt`)_
- [x] `P0` Добавить поддержку `AuthCookieAllowedDomain` (паттерн `duckduckgo-android`): временное разрешение auth-кук для доменов OAuth/SSO при жёсткой политике 3rd-party cookies, чтобы не ломались логины. — _(источник: `duckduckgo-android/app-database/.../AuthCookieAllowedDomainEntity.kt`)_
- [x] `P1` Доделать полноценные **изолированные профили / контейнеры** поверх `androidx.webkit` `MULTI_PROFILE` (вместо единственного хардкодного `PRIVATE_PROFILE_NAME`): имя, цвет, отдельные cookies/localStorage/история/сессии. — _(аудит: `WebViewPool.kt` (`PRIVATE_PROFILE_NAME`))_
- [x] `P1` Реализовать `SiteInfoSheet` (референс `.ref/ClintBrowser/.../siteinfo/SiteInfoSheet.kt`): быстрые per-host переключатели, статус SSL/HTTPS, количество скрытых элементов и заблокированных запросов, очистка кук/данных **только этого сайта**. — _(источник: `ClintBrowser/.../siteinfo/SiteInfoSheet.kt`)_
- [x] `P1` Сохранить и применять per-site настройки из `SitePreferenceEntity` в `SerenadeWebViewClient.kt` и `SerenadeWebViewHost.kt` (сейчас часть полей таблицы не подключена к рантайму). — _(аудит: `SitePreferenceEntity`, `SerenadeWebViewClient.kt`, `SerenadeWebViewHost.kt`)_
- [x] `P2` Добавить гранулярное управление `CookiesControlStore` (референс `ClintBrowser`): allow / block / session-only per-host. — _(источник: `ClintBrowser/.../cookiescontrol/CookiesControlStore.kt`)_
- [x] `P2` Вынести хранение `SitePermissions` (камера, микрофон, геолокация, уведомления, clipboard, MIDI, DRM) в Room с возможностью «запомнить для сайта» и отзыва из `SiteInfoSheet` (референс `.ref/duckduckgo-android/site-permissions/`). — _(источник: `duckduckgo-android/site-permissions/`)_

### 1.3. Модулизация Gradle и границы слоёв
- Источники: `.ref/duckduckgo-android/{content-scope-privacy-features,web-compat,broken-site}`, `.ref/flclash/android/`.
- Целевые файлы: `settings.gradle.kts`, `build.gradle.kts`, новые модули при необходимости.

- [x] `P2` Ввести `core-site-policy` (или пакет внутри `core-data`) без зависимости от Android UI/Compose. — _(источник: `duckduckgo-android/content-scope-privacy-features`, `duckduckgo-android/web-compat`)_
- [x] `P2` Ввести `feature-media-hub` (объединить `PipController`, `BackgroundMediaService`, сканер медиа и `MediaSession` в единую подсистему). — _(аудит: `feature-media/`)_
- [x] `P3` Добавить Convention Plugins (в `build-logic/`) для устранения дублирования `compileSdk` / `minSdk` / JVM / Compose-настроек между модулями (референс `.ref/material-motion-compose/build-logic/`). — _(источник: `material-motion-compose/build-logic/`)_

---

## 2. Безопасность, JS-мост и единый `ContentScope`

### 2.1. Переход с сырых `addJavascriptInterface` на origin-aware шину
Сейчас в `SerenadeWebViewHost.kt` зарегистрированы 3 глобальных `addJavascriptInterface` (`SerenadeBlobBridge`, `SerenadePageBridge`, `SerenadeShieldBridge`), доступных **всем** фреймам и сторонним скриптам на странице.
- Источники: `.ref/compose-webview/compose-webview/src/androidMain/kotlin/com/parkwoocheol/composewebview/AndroidOriginAwareWebViewJsBridgeRuntime.kt` (888 строк), `WebViewJsBridgeContracts.kt`.
- Целевые файлы: `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt`, новый `core-engine/.../ContentBridge.kt`.

- [x] `P0` Заменить `SerenadePageBridge`, `SerenadeBlobBridge` и `SerenadeShieldBridge` на единый `WebViewCompat.addWebMessageListener` (с фоллбеком на старых WebView, где `WEB_MESSAGE_LISTENER` недоступен). — _(источник: `compose-webview/.../AndroidOriginAwareWebViewJsBridgeRuntime.kt`)_
- [x] `P0` Проверять `isMainFrame` и `sourceOrigin` на каждом входящем сообщении: запретить `iframe` / сторонним скриптам отправлять `element_rule_add`, `media_state`, `spa_route`, `edge_color` и `blob` downloads. — _(источник: `compose-webview/.../AndroidOriginAwareWebViewJsBridgeRuntime.kt`, `WebViewJsBridgeContracts.kt`)_
- [x] `P0` Добавить rate-limiting и валидацию схемы JSON (через `kotlinx.serialization`) на входящие сообщения моста, чтобы страница не могла заспамить Room или главный поток. — _(источник: `compose-webview/.../WebViewJsBridgeContracts.kt`)_
- [x] `P1` Реализовать Promise-based JS↔Kotlin канал (`requestId` + `JavaScriptReplyProxy`) вместо односторонних `evaluateJavascript`-строк с ручным парсингом кавычек. — _(источник: `compose-webview/.../AndroidOriginAwareWebViewJsBridgeRuntime.kt`)_
- [x] `P1` Убедиться, что `evaluateJavascript` больше нигде не принимает неэкранированные строки URL/селекторов (всё строго через `JSONObject.quote` / `JSONArray`). — _(аудит: `SerenadeWebViewHost.kt`, `core-engine/`)_

### 2.2. Единый `ContentScope` (изоляция JS-инъекций)
Сейчас 8 отдельных JS-файлов инжектятся по отдельности без общей конфигурации и защиты от детекта.
- Источники: `.ref/duckduckgo-android/content-scope-privacy-features/`, `.ref/ClintBrowser/app/src/main/assets/JavaScript/quiver_guard_cosmetic.js` (493 строки).
- Целевые файлы: `core-engine/src/main/assets/js/*`, `EngineBootstrap.kt`, `CosmeticScriptInstaller.kt`, `SerenadeWebViewClient.kt`.

- [x] `P0` Внедрить stealth-техники из `quiver_guard_cosmetic.js` — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/quiver_guard_cosmetic.js`)_:
  - определять внутренние флаги через `Object.defineProperty(window, key, { value, configurable: true, enumerable: false, writable: false })`, чтобы сайты не видели `__serenade*` в `Object.keys(window)`;
  - удалять временные ссылки на bridge после захвата в замыкании (`delete window.__bridge`);
  - использовать `location.ancestorOrigins` для корректного вычисления `topUrl` внутри `iframe`.
- [x] `P0` Добавить рандомизацию / приватные замыкания (closure-scoped) для ключей инжектированных скриптов вместо предсказуемых глобалов вроде `window.__serenadePickerState`. — _(источник: `ClintBrowser/.../QuiverGuardWebIntegration.kt`, `quiver_guard_cosmetic.js`)_
- [x] `P1` Собрать JS-модули под единый версионированный конфиг `ContentScopeConfig` (передаётся один раз на origin): флаги `gpc`, `dnt`, `webrtcProtect`, `cosmetics`, `pipHook`, `spaObserver`, `blobHook`, `elementRules`. — _(источник: `duckduckgo-android/content-scope-privacy-features/`)_
- [x] `P1` Подключить `webrtc_protection.js` (референс `ClintBrowser`) — защита от утечки локального IP через WebRTC. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/webrtc_protection.js`)_
- [x] `P1` Подключить `global_privacy_control.js` и `do_not_track.js` на уровне JS (`navigator.globalPrivacyControl = true`) в дополнение к HTTP-заголовку `Sec-GPC` в `HardenedWebSettings.kt`. — _(источник: `duckduckgo-android/content-scope-privacy-features/` · аудит: `HardenedWebSettings.kt`)_
- [x] `P1` Подключить `fullscreen_popup_guard.js` (референс `ClintBrowser`) — защита от спама fullscreen/popup-ловушек. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/fullscreen_popup_guard.js`)_
- [x] `P2` Проверить `web_clipboard_bridge.js` и `web_notification_bridge.js` (референс `ClintBrowser`) — аккуратное управление доступом сайтов к буферу обмена и уведомлениям. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/{web_clipboard_bridge.js,web_notification_bridge.js}`)_
- [x] `P2` Исследовать `fix_dsd_pending.js` и `fix_scrolling.js` (референс `einkbro`) — универсальные фиксы Declarative Shadow DOM и залипающего скролла на мобильных сайтах. — _(источник: `einkbro/app/src/main/assets/{fix_dsd_pending.js,fix_scrolling.js}`)_
- [x] `P2` Подключить `dns_prefetch.js` / `webapp_manifest_probe.js` (референс `einkbro`) для ускорения переходов и корректных иконок/цвета PWA. — _(источник: `einkbro/app/src/main/assets/{dns_prefetch.js,webapp_manifest_probe.js}`)_

### 2.3. Усиление WebView-безопасности и сетевого слоя
- Источники: `.ref/duckduckgo-android/{httpsupgrade,malicious-site-protection}`, `.ref/einkbro/.../WebViewSslHandler.kt`.
- Целевые файлы: `HardenedWebSettings.kt`, `SerenadeWebViewClient.kt`, `AndroidManifest.xml`.

- [x] `P0` Проверить `WebViewSslHandler.kt` из `einkbro`: обработка цепочки SSL-ошибок, защита от повторного промта на одном хосте, корректный отказ для подресурсов vs главного фрейма. — _(источник: `einkbro/.../WebViewSslHandler.kt`)_
- [x] `P1` Реализовать локальное кеширование/обновление списка фишинговых доменов (сейчас в `AdblockManager.kt` только 2 тестовые заглушки: `phishing-check.invalid`, `malware-test.invalid`!). — _(источник: `duckduckgo-android/malicious-site-protection/` · аудит: `AdblockManager.kt`)_
- [x] `P1` Проверить `httpsupgrade` из `duckduckgo-android`: корректный автоматический downgrade + временный кеш HTTP-only хостов, чтобы сайт без HTTPS не тормозил и не мигал каждый раз при повторном открытии. — _(источник: `duckduckgo-android/httpsupgrade/`)_
- [x] `P1` Аудит `AndroidManifest.xml`: проверить `android:usesCleartextTraffic`, `allowBackup`, `exported` у всех Activity/Service/Receiver, `network_security_config.xml`. — _(аудит: `app/src/main/AndroidManifest.xml`)_
- [x] `P2` Добавить обработку `target="_blank"` / `window.open` / `onCreateWindow` edge cases (проверка `hasGesture`, анти-popunder защита). — _(аудит: `SerenadeWebViewClient.kt`)_
- [x] `P2` Добавить `RefreshLinkTarget` (референс `.ref/ClintBrowser/.../refreshlink/RefreshLinkTarget.kt`) для умного поведения pull-to-refresh и сохранения позиции скролла. — _(источник: `ClintBrowser/.../refreshlink/RefreshLinkTarget.kt`)_

---

## 3. Adblock (`adblock-rust`) и совместимость сайтов (`web-compat`)

### 3.1. Ревизия `rust/adblock-jni` и `adblock-rust`
- Источники: `.ref/adblock-rust/Cargo.toml`, `.ref/adblock-rust/src/`.
- Целевые файлы: `rust/adblock-jni/Cargo.toml`, `rust/adblock-jni/src/lib.rs`, `rust/adblock-jni/src/bin/build_snapshot.rs`, `core-adblock/...`.

- [x] `P0` Проверить и при необходимости включить `full-regex-handling` в `rust/adblock-jni/Cargo.toml` (сейчас стоит `default-features = false` без него, из-за чего часть regex-фильтров EasyList/uBO может не работать). Замерить влияние на размер `.so` и время компиляции снапшота. — _(источник: `adblock-rust/Cargo.toml` · аудит: `rust/adblock-jni/Cargo.toml`)_
- [x] `P0` Проверить потокобезопасность `Engine` с `arc-swap` и явным отсутствием `single-thread` фичи (под нагрузкой одновременных запросов из WebView IO-потоков). — _(источник: `adblock-rust/Cargo.toml` · аудит: `rust/adblock-jni/src/lib.rs`)_
- [x] `P1` Использовать `css-validation` в `adblock-rust` / строгую валидацию селекторов в `CosmeticScriptInstaller.kt` (сейчас проверяется только наличие `{`/`}`). — _(источник: `adblock-rust/Cargo.toml` · аудит: `CosmeticScriptInstaller.kt`)_
- [x] `P1` Проверить и оптимизировать переиспользование `engine.dat` + `resources.json`: инкрементальный прогрев без двойного чтения JSON при рестарте. — _(аудит: `rust/adblock-jni/src/bin/build_snapshot.rs`)_
- [x] `P1` Проверить косметическую фильтрацию внутри `iframe` (используя `ancestorOrigins` из `quiver_guard_cosmetic.js`) и корректную передачу `generichide`. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/quiver_guard_cosmetic.js`)_
- [x] `P2` Исследовать `debug-info` фичу `adblock-rust` для debug-сборок (Flags/Debug экран): показывать, какое именно правило заблокировало конкретный запрос. — _(источник: `adblock-rust/Cargo.toml`)_
- [x] `P2` Добавить поддержку собственных текстовых списков фильтров пользователя (импорт/экспорт `.txt` правил в формате ABP/uBO). — _(аудит: `core-adblock/`)_
- [x] `P2` Реализовать **подписку на готовые региональные/анти-попап/анти-куки-баннер списки** (например, EasyList Cookie, RU AdList, Fanboy Annoyances) прямо в настройках фильтров. — _(аудит: `core-adblock/`)_
- [x] `P2` Проверить блокировку `WebSocket` в `SerenadeShieldBridge` с учётом `isAuthOrChallengeUrl` и перенести её на единый origin-aware мост. — _(аудит: `SerenadeWebViewHost.kt` (`SerenadeShieldBridge`))_

### 3.2. Наблюдаемость защиты (`privacy-dashboard` + `web-compat` + `broken-site`)
- Источники: `.ref/duckduckgo-android/{privacy-dashboard,web-compat,broken-site,web-interference-detection}`.
- Целевые файлы: `core-adblock/.../AdblockManager.kt`, `app/.../SiteInfoSheet.kt` (новый), `BrowserTab`.

- [x] `P1` Вести лёгкий кольцевой буфер сработавших блокировок **в памяти вкладки** (счётчик + последние N уникальных доменов/причин, без записи на диск). — _(источник: `duckduckgo-android/privacy-dashboard/`)_
- [x] `P1` Отображать живой статус защиты в `SiteInfoSheet`: сколько трекеров/рекламы/косметических правил/пользовательских правил сработало на текущей странице. — _(источник: `duckduckgo-android/privacy-dashboard/`, `ClintBrowser/.../siteinfo/SiteInfoSheet.kt`)_
- [x] `P1` Добавить кнопку «Сайт сломался? Временно ослабить защиту для этого домена» (отключает adblock/scriptlets/3rd-party cookie block только для текущего хоста с автоперезагрузкой). — _(источник: `duckduckgo-android/broken-site/`, `duckduckgo-android/web-compat/`)_
- [x] `P2` Автоматическая диагностика возможных конфликтов (`web-interference-detection`): если главная страница вернула 403/пустой DOM/частый редирект при включённых скриптлетах, предложить мягкий откат для домена. — _(источник: `duckduckgo-android/web-interference-detection/`)_

---

## 4. Элемент-пикер в стиле uBlock (развитие)

Текущий `element_picker.js` — базовая рабочая версия (tap → selector → `↑ parent` / `↓ child` / `hide` → Room `user_element_rules`).
- Источники: `.ref/uBlock/platform/mv3/extension/js/scripting/{picker.js,unpicker.js,zapper.js}`, `.ref/uBlock/src/js/epicker-ui.js`, `.ref/uBlock/src/js/scriptlets/epicker.js`, `.ref/uBlock/platform/mv3/extension/css/picker-ui.css`.
- Целевые файлы: `core-engine/src/main/assets/js/element_picker.js`, `core-data/...`, `app/.../SiteInfoSheet.kt` / `SettingsScreen.kt`.

- [x] `P0` Реализовать **Unpicker** (референс `uBlock/.../unpicker.js`): режим подсветки и выборочного удаления **отдельных** ранее скрытых элементов прямо на странице (сейчас можно сбросить только все правила сайта сразу). — _(источник: `uBlock/platform/mv3/extension/js/scripting/unpicker.js`)_
- [x] `P1` Реализовать **Element Zapper** (референс `uBlock/.../zapper.js`): мгновенное разовое удаление раздражающего элемента в текущей сессии **без** сохранения правила в БД. — _(источник: `uBlock/platform/mv3/extension/js/scripting/zapper.js`)_
- [x] `P1` Добавить **экран управления пользовательскими правилами** в Настройках (список по доменам, поиск, включение/выключение, редактирование селектора, удаление, импорт/экспорт в текстовом формате `domain##selector` как в uBlock!). — _(источник: `uBlock/src/js/epicker-ui.js` · аудит: `user_element_rules`)_
- [x] `P1` Улучшить генератор селекторов (`picker.js`) — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js`)_:
  - аккуратная обработка атрибутов (`attributeNameFromPart`);
  - показать пользователю 2–3 варианта специфичности (точный vs широкий, например для повторяющихся карточек/баннеров);
  - показывать живой счётчик совпадений на странице при смене селектора/родителя.
- [x] `P1` Добавить **preview-режим** (кнопка «глаз» — временно скрыть элемент до сохранения, чтобы убедиться, что не уехало пол-страницы). — _(источник: `uBlock/src/js/epicker-ui.js`, `uBlock/platform/mv3/extension/js/scripting/picker.js`)_
- [x] `P1` Поддержка перекрывающихся слоёв (`position: fixed` / `sticky` / модальные оверлеи и backdrop-затемнения) — одним тапом предлагать скрыть и сам оверлей, и `overflow: hidden` на `body`/`html`, если сайт заблокировал прокрутку! — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js`)_
- [x] `P2` Улучшить работу с `Shadow DOM` (проход через `shadowRoot` при `elementFromPoint`). — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js`)_
- [x] `P2` Поддержка свайп-жестов на мобильном экране (скрыть панель пикера, чтобы осмотреть страницу / выйти из пикера свайпом). — _(аудит: `core-engine/src/main/assets/js/element_picker.js`)_
- [x] `P2` Проверить работу пикера на сайтах с `iframe` (корректная подсветка границ и привязка правила к нужному фрейму/хосту). — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js`)_
- [x] `P2` Применять `user_element_rules` через `DOCUMENT_START_SCRIPT` (вместе с `CosmeticScriptInstaller.kt`), чтобы скрытые блоки вообще не мигали при загрузке страницы! — _(аудит: `CosmeticScriptInstaller.kt`, `user_element_rules`)_

---

## 5. Извлечение текста (`page_text_extractor.js`), Reader Mode и экспорт

- Источники: `.ref/readability/Readability.js`, `.ref/einkbro/app/src/main/assets/{smart_reader_candidates.js,jsonld_article.js,pdf_print_style.js,pdf_measure_layout.js,pdf_print_cleanup.js,extract_links.js,get_selected_text_with_context.js}`, `.ref/ClintBrowser/app/src/main/assets/JavaScript/reader_mode.js`.
- Целевые файлы: `core-engine/src/main/assets/js/page_text_extractor.js`, `app/src/main/java/dev/purpose/serenade/ui/components/PageTextExtractorSheet.kt`, `feature-media/...`.

- [x] `P1` Портировать эвристики из `readability/Readability.js` в `page_text_extractor.js` — _(источник: `readability/Readability.js`)_:
  - `_getLinkDensity(element)` (с весом `0.3` для `#hash`-ссылок);
  - `_getClassWeight(e)` (`positive`/`negative` по `className`/`id`);
  - `_isElementWithoutContent(node)` (отсев пустых контейнеров);
  - `unlikelyCandidates` / `okMaybeItsACandidate`.
- [x] `P1` Портировать правило из `einkbro/smart_reader_candidates.js`: не дробить семантический `article` / `[role="article"]` на вложенные секции при сборе кандидатов, чтобы не терялись куски статьи. — _(источник: `einkbro/app/src/main/assets/smart_reader_candidates.js`)_
- [x] `P1` Поддержка извлечения метаданных и текста из `JSON-LD` (`jsonld_article.js` из `einkbro` + `Readability.js`): автор, дата публикации, заголовок, описание, полный текст статьи если он продублирован в схеме. — _(источник: `einkbro/app/src/main/assets/jsonld_article.js`, `readability/Readability.js`)_
- [x] `P2` Исследовать `zoom-text-wrap-reflow.js` (`einkbro`) для комфортного масштабирования текста на маленьких экранах. — _(источник: `einkbro/app/src/main/assets/zoom-text-wrap-reflow.js`)_

---

## 6. Медиа, PiP, `MediaHub` и загрузчик

- Источники: `.ref/ClintBrowser/app/src/main/assets/JavaScript/{grabber_scan.js,media_scanner.js,video_takeover.js,background_playback.js,video_dimensions.js,disable_autoplay.js}`, `.ref/ClintBrowser/.../video/{VideoPlayerOverlay.kt,CanvasSeekBar.kt,VideoSubtitleCues.kt,VideoTakeover.kt}`, `.ref/einkbro/app/src/main/assets/{audio_only_mode.js,disable_video_autoplay.js,pause_media.js}`.
- Целевые файлы: `core-engine/src/main/assets/js/pip_hook.js`, `feature-media/...`, `app/.../MainActivity.kt`.

- [x] `P1` Выстроить единый **`MediaHub`** в `feature-media`: центральный реестр обнаруженных медиа-ресурсов вкладки (`video`, `audio`, `img`, `srcset`, `data-src`, `poster`, субтитры `track`). — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/{media_scanner.js,grabber_scan.js}` · аудит: `feature-media/`)_
- [x] `P1` Улучшить `pip_hook.js` — _(аудит: `core-engine/src/main/assets/js/pip_hook.js`, `PipController`)_:
  - синхронизировать реальное состояние `playing`/`paused`/`playbackRate` обратно в `PipController.updatePipActions(...)` при паузе/старте самим сайтом (а не только кнопками в PiP);
  - учитывать `videoWidth / videoHeight` и корректный `Rational` aspect ratio (защита от крэша Android при экстремальных соотношениях `< 0.418` или `> 2.39`);
  - рассмотреть кнопки `±10s` перемотки (на устройствах с поддержкой 3 `RemoteAction` в PiP).
- [x] `P1` Проверить и довести `BackgroundMediaService.kt` + `background_playback.js` (референс `ClintBrowser`): надёжное фоновое воспроизведение при сворачивании экрана и выключенном дисплее, уведомление с MediaSession-контролами. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/background_playback.js` · аудит: `BackgroundMediaService.kt`)_
- [x] `P1` Добавить опцию **Grabber (медиа-сканер страницы)** (референс `ClintBrowser/grabber_scan.js`): список всех видео/аудио/картинок/документов на странице с фильтром по типу и размером, пакетная загрузка. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/grabber_scan.js`)_
- [x] `P2` Проверить идею `audio_only_mode.js` (`einkbro`) — режим «только аудио» для экономии трафика и батареи. — _(источник: `einkbro/app/src/main/assets/audio_only_mode.js`)_
- [x] `P2` Добавить настройку **Запрет автовоспроизведения видео** (`disable_autoplay.js` из `ClintBrowser` / `einkbro`). — _(источник: `ClintBrowser/.../disable_autoplay.js`, `einkbro/.../disable_video_autoplay.js`)_
- [x] `P2` Улучшить загрузчик: пауза/возобновление (`Range` requests), очередь одновременных загрузок, выбор папки сохранения, проверка `EBDownloadListener.kt` (`einkbro`) на сложные `Content-Disposition` и кириллицу в именах файлов. — _(источник: `einkbro/.../EBDownloadListener.kt` · аудит: `DownloadWorker.kt`)_

---

## 7. Навигация, поиск, вкладки и UX-функции браузера

- Источники: `.ref/ClintBrowser/.../{find,suggestions,toolbar}`, `.ref/einkbro/.../TabManager.kt`, `.ref/safari-ios15-browser/`, `.ref/duckduckgo-android/autofill`.
- Целевые файлы: `app/src/main/java/dev/purpose/serenade/ui/components/`, `core-data/...`.

- [x] `P1` Добавить **Поиск по странице (Find in Page)** (`FindBar.kt`, `MainFindDelegate.kt`, `find_scan.js` из `ClintBrowser`): подсветка совпадений, счётчик `N / M`, переход вверх/вниз. — _(источник: `ClintBrowser/.../{FindBar.kt,MainFindDelegate.kt,find_scan.js}`)_
- [x] `P1` Улучшить **сохранение и восстановление вкладок** (`open_tabs`) — _(источник: `einkbro/.../TabManager.kt` · аудит: `open_tabs`)_:
  - сохранять и восстанавливать **stack истории (Back/Forward)** через сериализацию `WebView.saveState` на диск (сейчас сохраняется только текущий `url`/`title`/`isDesktopMode`);
  - добавить опцию «Восстанавливать вкладки при запуске» в настройках;
  - добавить авто-приостановку (гибернацию) старых вкладок по таймауту.
- [x] `P1` Проверить `WebViewPool.kt`: корректный `onSaveInstanceState` / восстановление при смерти процесса Android (low-memory kill), защита от потери активной формы/скролла. — _(аудит: `WebViewPool.kt`)_
- [x] `P1` Добавить **автоскрытие/плавную трансформацию адресной строки при скролле** (референс `ClintBrowser/.../BarHidePlan.kt` и `safari-ios15-browser/.../+AddressBarsAnimation.swift`). — _(источник: `ClintBrowser/.../BarHidePlan.kt`, `safari-ios15-browser/.../+AddressBarsAnimation.swift`)_
- [x] `P1` Исследовать `SquigglyProgress.kt` (`ClintBrowser`) и `ToolbarCustomization.kt` для более выразительного прогресс-бара загрузки и настройки кнопок панели. — _(источник: `ClintBrowser/.../{SquigglyProgress.kt,ToolbarCustomization.kt}`)_
- [x] `P2` Улучшить подсказки в Omnibox (`SuggestionFetcher.kt` из `ClintBrowser`): комбинирование локальной истории/закладок + опциональные поисковые подсказки (строго opt-in). — _(источник: `ClintBrowser/.../SuggestionFetcher.kt`)_
- [x] `P2` Добавить **кастомные поисковые движки** (выбор/добавление своего search URL template). — _(аудит: `SearchResolver.kt`)_
- [x] `P2` Исследовать `force_zoom.js` и `data_saver_media.js` (`ClintBrowser`) как переключаемые опции доступности и экономии трафика. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/{force_zoom.js,data_saver_media.js}`)_
- [x] `P3` Добавить **автоматическую очистку данных** (история/кеш/куки) при закрытии приложения или по расписанию (опция приватности). — _(источник: `duckduckgo-android/data-clearing/`)_
- [x] `P3` Добавить **импорт/экспорт закладок** (стандартный Netscape HTML формат) и настроек/правил. — _(аудит: `core-data/`)_
- [x] `P3` Добавить **нативные шорткаты лаунчера** (новая вкладка, приватная вкладка, поиск) и установку сайта как ярлык/PWA-окно на рабочий стол. — _(аудит: `app/src/main/AndroidManifest.xml`)_

---

## 8. UI, настоящий Liquid Glass, blur и анимации

- Источники: `.ref/AndroidLiquidGlass/backdrop/`, `.ref/BlurUIKit/`, `.ref/material-motion-compose/`, `.ref/motion-primitives/`, `.ref/Safari-Tab-Switching-Animation/`, `.ref/safari-ios15-browser/`.
- Целевые файлы: `core-design/src/main/java/dev/purpose/serenade/design/theme/{SereneGlass.kt,SereneMotion.kt,SerenePhysics.kt,PrismPopupPhysics.kt}`, `AdaptiveAddressBar.kt`, `PrismMorphMenu.kt`, `DepthStackTabSwitcher.kt`, `SheetNavigationHost.kt`.

- [x] `P1` Внедрить **настоящий GPU-конвейер стекла** из `.ref/AndroidLiquidGlass/backdrop/` — _(источник: `AndroidLiquidGlass/backdrop/`)_:
  - `LayerBackdrop` + `CombinedBackdrop` + `DrawBackdropModifier`;
  - кеширование AGSL-шейдеров через `RuntimeShaderCache` (`SdfShader.android.kt`);
  - эффекты преломления и света (`effects/Lens.kt`, `effects/Blur.kt`, `highlight/Highlight.kt`, `shadow/InnerShadow.kt`);
  - корректный деградационный фоллбек на API < 31 / < 33 (без потери FPS и без артефактов).
- [x] `P1` Реализовать **градиентный (variable) блюр** для краёв адресной строки и нижнего меню по математике из `.ref/BlurUIKit/` (`VariableBlur.swift`, `BlurGradientImageRenderer.swift`). — _(источник: `BlurUIKit/{VariableBlur.swift,BlurGradientImageRenderer.swift}`)_
- [x] `P1` Отладить синхронизацию **адресной строки + клавиатуры (IME)** по паттернам `.ref/safari-ios15-browser/.../+Keyboard.swift` и `+ToolbarAnimation.swift`. — _(источник: `safari-ios15-browser/.../{+Keyboard.swift,+ToolbarAnimation.swift}`)_
- [x] `P2` Сверить физику пружин в `SereneMotion.kt` / `PrismPopupPhysics.kt` с `.ref/material-motion-compose/` (`MaterialElevationScale`, `MaterialFade`, `Hold`) и `.ref/motion-primitives/` (`animated-tabs`, `segmented-control`, `animated-group`). — _(источник: `material-motion-compose/`, `motion-primitives/`)_
- [x] `P2` Улучшить веерную геометрию и инерцию скролла в `DepthStackTabSwitcher.kt` по `.ref/Safari-Tab-Switching-Animation/` (`ImageCard.swift`, `ViewController.swift`). — _(источник: `Safari-Tab-Switching-Animation/{ImageCard.swift,ViewController.swift}`)_
- [x] `P2` Добавить тактильный отклик (`SereneHaptics.kt`) на критичных точках: фиксация элемента в пикере, порог pull-to-refresh, закрытие вкладки, переключение Normal/Private. — _(аудит: `SereneHaptics.kt`)_
- [x] `P3` Добавить адаптивные иконки / выбор акцентного цвета и темы в `SettingsScreen.kt` (без перегруза UI). — _(аудит: `SettingsScreen.kt`)_

---

## 9. Производительность, надёжность, тесты и гигиена

- Целевые файлы: `app/build.gradle.kts`, `core-*/src/test/`, `.ref/`, `ship.sh`.

- [x] `P0` **Покрыть критическую логику unit-тестами** (сейчас в проекте всего **2** тест-файла: `RequestTypeMapperTest.kt` и `SearchResolverTest.kt`!) — _(аудит: `core-adblock/src/test/`, `core-data/src/test/` (только 2 файла))_:
  - тесты миграций Room (`1 -> 2` и будущих версий: проверка сохранности `history`, `bookmarks`, `open_tabs`, `user_element_rules`);
  - тесты `BrowserFeatureActions` (`buildOpenTabEntities`, `restoreBrowserTabs`, `parseExtractedBlocks`);
  - тесты `CosmeticScriptInstaller` (фильтрация опасных селекторов, LRU-вытеснение);
  - тесты генератора селекторов `element_picker.js` (стабильные ID/классы, отсев CSS-in-JS/хешей, экранирование);
  - тесты `HardenedWebSettings` (`isAuthOrChallengeUri`, `maybeUpgradeHttps`);
  - тесты `PipController` (расчёт валидного aspect ratio, переключение скоростей).
- [x] `P1` Добавить **Baseline Profile** (`androidx.baselineprofile`) для ускорения холодного старта приложения и первого кадра Compose (особенно с учётом `adblock-rust` инициализации). — _(аудит: `app/build.gradle.kts`)_
- [x] `P1` Проверить R8/ProGuard-правила (`proguard-rules.pro`) для `adblock-jni`, `kotlinx.serialization`, `room3` и `JavascriptInterface`/`WebMessageListener` на релизной минифицированной сборке. — _(аудит: `app/proguard-rules.pro`)_
- [x] `P1` Профилирование памяти (Android Profiler / LeakCanary в debug-сборке): проверить отсутствие утечек `Activity` / `WebView` при частой смене вкладок, повороте экрана и входе/выходе из PiP. — _(аудит: `WebViewPool.kt`, `MainActivity.kt`)_
- [x] `P1` Убрать жёсткое правило «максимум 800 строк» как костыль для уплотнения кода — после декомпозиции контроллеров код сам будет естественным образом компактным и читаемым (плюс проверить, не ломает ли `ship.sh` отступы). — _(аудит: `ship.sh`)_
- [x] `P2` Настроить CI (GitHub Actions): запуск unit-тестов, lint, проверка Room schema exports (`exportSchema = true` и хранение JSON-схем для тестируемых миграций!). — _(аудит: `SerenadeDatabase.kt`, корень репо)_
- [x] `P2` Включить `exportSchema = true` в `SerenadeDatabase.kt`, чтобы каждую миграцию БД можно было автоматически проверять. — _(аудит: `SerenadeDatabase.kt`)_
- [x] `P2` Очистить локальные ошибки и предупреждения сборки (`targetSdk = 35` vs `compileSdk = 36` — проверить compat-требования Android 16: edge-to-edge, predictive back, PiP). — _(аудит: `app/build.gradle.kts`)_
- [x] `P3` Удалить 2 пустых репозитория-заглушки из `.ref/` — _(аудит: `.ref/FossBrowser`, `.ref/LiquidGlassReference`)_:
  - `.ref/FossBrowser` (содержит только `README.md`)
  - `.ref/LiquidGlassReference` (содержит только `README.md`)

---

## 10. Приватность следующего уровня: `autoconsent`, Fingerprint Protection и Anti-Tracking

- Источники: `.ref/duckduckgo-android/{autoconsent,fingerprint-protection,ad-click,request-filterer,request-interception,runtime-checks,data-clearing,sqlcipher-loader,user-agent}`.
- Целевые файлы: `core-engine/src/main/assets/js/privacy_shield.js`, `HardenedWebSettings.kt`, `AdblockManager.kt`, `core-data/`.

- [x] `P1` **Автозакрытие cookie-баннеров (`autoconsent`)**: изучить архитектуру `.ref/duckduckgo-android/autoconsent/` — универсальный движок правил для автоматического отклонения («Reject all» / «Только необходимые») всплывающих окон согласия на cookies. — _(источник: `duckduckgo-android/autoconsent/`)_
- [x] `P1` **Защита от фингерпринтинга (`fingerprint-protection`)**: сверка с `.ref/duckduckgo-android/fingerprint-protection/` для `privacy_shield.js` — _(источник: `duckduckgo-android/fingerprint-protection/`)_:
  - нормализация / минимальный шум на `canvas.toDataURL` / `getImageData` (только с учётом совместимости, чтобы не ломать графику/игры);
  - защита `AudioContext`, `WebGL` (`WEBGL_debug_renderer_info`), `deviceMemory`, `hardwareConcurrency`, `screen`/`window` и списка шрифтов;
  - отключаемый per-site переключатель в `SiteInfoSheet` (если сайт ломается на проверке).
- [x] `P1` **Очистка трекинг-параметров из URL** (`utm_*`, `fbclid`, `gclid`, `yclid`, `mc_eid`, `ref_src`, и т.п.) при переходе и при копировании/шаринге ссылки (в `SearchResolver.kt` + `Share`-экшне). — _(аудит: `SearchResolver.kt`)_
- [x] `P2` **Слой `ad-click` и `request-interception`** (`duckduckgo-android`): корректный пропуск легитимных партнерских/навигационных редиректов без ложных срабатываний блокировщика. — _(источник: `duckduckgo-android/{ad-click,request-interception}/`)_
- [x] `P2` **User-Agent менеджер** (`.ref/duckduckgo-android/user-agent/`): чистый выбор UA per-site / глобально (Default Mobile, Desktop Linux/Mac, Privacy-minimized Client Hints `Sec-CH-UA`). — _(источник: `duckduckgo-android/user-agent/`)_
- [x] `P2` **Умное удаление данных (`data-clearing`)**: гранулярный экран очистки («Куки», «Кеш», «LocalStorage/IndexedDB», «История», «Загрузки», «Закрытые вкладки», «Пользовательские правила») с сохранением белого списка важных сайтов. — _(источник: `duckduckgo-android/data-clearing/`)_

---

## 11. Userscripts (`.user.js`) и полноценный менеджер скриптов

Текущий `UserscriptInjector.kt` (120 строк) + `gm_polyfill.js` (1.3 КБ) поддерживают только базовые `GM_addStyle` / `GM_getValue` / `GM_setValue`.
- Источники: `.ref/ClintBrowser/app/src/main/assets/JavaScript/userscript_runtime.js`, `.ref/einkbro/app/src/main/assets/gm_shim.js`.
- Целевые файлы: `core-engine/src/main/java/dev/purpose/serenade/engine/UserscriptInjector.kt`, `core-engine/src/main/assets/js/gm_polyfill.js`, `app/.../SettingsScreen.kt`.

- [x] `P1` Автоматическое предложение установки при открытии ссылки на `*.user.js` (парсинг метаблока `==UserScript==`: `@name`, `@version`, `@match`, `@include`, `@exclude`, `@run-at`, `@grant`, `@require`). — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/userscript_runtime.js` · аудит: `UserscriptInjector.kt`)_
- [x] `P1` Поддержка `@run-at`: `document-start`, `document-end`, `document-idle` (сейчас все инжектятся одинаково в `onPageFinished`). — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/userscript_runtime.js` · аудит: `UserscriptInjector.kt`)_
- [x] `P1` Расширить `gm_polyfill.js`: `GM_xmlhttpRequest` (проксируется через Kotlin/OkHttp в обход CORS только для разрешённых `@connect` доменов!), `GM_openInTab`, `GM_setClipboard`, `GM_deleteValue`, `GM_listValues`, `GM_registerMenuCommand`, `GM_info`, `unsafeWindow`. — _(источник: `ClintBrowser/.../userscript_runtime.js`, `einkbro/app/src/main/assets/gm_shim.js` · аудит: `gm_polyfill.js`)_
- [x] `P2` Кеширование и загрузка `@require` / `@resource` зависимостей локально (с проверкой хеша/обновлений и защитой от подмены). — _(источник: `ClintBrowser/.../userscript_runtime.js`)_
- [x] `P2` Валидация `@exclude` и `@match` с учётом всех валидных шаблонов Tampermonkey/GreasyFork + авто-обновление скриптов по `@updateURL` / `@downloadURL`. — _(источник: `ClintBrowser/.../userscript_runtime.js`)_
- [x] `P2` Полноценный экран управления скриптами: редактор исходного кода с подсветкой, просмотр ошибок `try/catch` / логов выполнения, быстрое отключение на текущем сайте. — _(аудит: `SettingsScreen.kt`, `UserscriptInjector.kt`)_

---

## 12. Встроенные просмотрщики, перевод и работа с контентом

- Источники: `.ref/duckduckgo-android/{pdf-viewer,page-translation,voice-search}`, `.ref/einkbro/app/src/main/assets/{translate_by_paragraph.js,translate_image_overlay.js,speech_synthesis_polyfill.js,text_selection_highlight.js,select_paragraph.js,select_sentence.js}`, `.ref/einkbro/.../EpubReaderActivity.kt`, `.ref/ClintBrowser/app/src/main/assets/JavaScript/{page_translator.js,image_alt_text.js,color_filter.js}`.
- Целевые файлы: `feature-media/`, `app/src/main/java/dev/purpose/serenade/ui/components/`.

- [x] `P2` **Поиск по картинкам / просмотр `alt`-текста** (`image_alt_text.js`, `image_hit_test.js` из `ClintBrowser`) в `ImageContextMenu.kt`. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/{image_alt_text.js,image_hit_test.js}`)_
- [x] `P3` **Цветовые фильтры чтения** (`color_filter.js` из `ClintBrowser`): сепия / тёплый ночной режим / высокий контраст для комфортного чтения ночью. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/color_filter.js`)_

---

## 13. Системная интеграция Android, Custom Tabs, R8 и сборка

Найдено при прямом аудите `app/proguard-rules.pro`, `SerenadeCustomTabsService.kt`, `IntentReceiverActivity.kt`, `IncomingLinkExtractor.kt` и `res/values/`.

- [x] `P0` **КРИТИЧНО — Проверить `app/proguard-rules.pro` (сейчас всего 14 строк!)** — _(аудит: `app/proguard-rules.pro` (14 строк), `SerenadeWebViewHost.kt`)_:
  - отсутствуют явные правила `-keepclassmembers` для методов с `@JavascriptInterface` (`postMessage`, `shouldBlockWebSocket`)! В релизной сборке (`isMinifyEnabled = true`) R8 может вырезать или переименовать методы анонимных объектов в `SerenadeWebViewHost.kt`, из-за чего тихо сломаются SPA-переходы, цвет бара, скачивание `blob:`, `media_state`, `element_rule_add` и блокировка WebSocket!
  - добавить `-keepattributes JavascriptInterface` и явные правила для `WebMessageListener` / `SerenadeCustomTabsService` / `IntentReceiverActivity` / `IncomingLinkExtractor`.
- [x] `P1` **Полноценные Custom Tabs** (`SerenadeCustomTabsService.kt` сейчас 60-строчная заглушка) — _(источник: `duckduckgo-android/custom-tabs/` · аудит: `SerenadeCustomTabsService.kt`)_:
  - поддержать `CustomTabsIntent` (кастомный цвет тулбара, кнопка закрытия, share, «Открыть в Serenade»);
  - реализовать `mayLaunchUrl` с настоящим префетчингом/прогревом WebView для мгновенного открытия ссылок из Telegram и других мессенджеров (референс `.ref/duckduckgo-android/custom-tabs/`).
- [x] `P1` **Полноценная локализация (`ru` / `en`)**: сейчас в `app/src/main/res/` только `values/strings.xml` (42 строки), при этом десятки строк UI и тостов захардкожены прямо в Kotlin/JS. Вынести все пользовательские строки в `values/strings.xml` + `values-ru/strings.xml` с переключением языка приложения (`settings.appLanguage`). — _(аудит: `app/src/main/res/values/strings.xml` (42 строки, нет `values-ru/`))_
- [x] `P1` **Синхронизация `BackgroundMediaService.kt` (75 строк) с реальным воспроизведением** — _(аудит: `BackgroundMediaService.kt` (75 строк))_:
  - прокинуть play/pause/seek/stop и метаданные (`title`, `artist`/домен, `artwork`/favicon) из `MediaHub` в `BridgeMediaPlayer` и `MediaSession` уведомление;
  - корректный `AudioFocus` (пауза при входящем звонке или запуске другого плеера).
- [x] `P1` **Проверить `DownloadWorker.kt` (233 строки)** — _(аудит: `DownloadWorker.kt` (233 строки))_:
  - поддержка докачки (`Range` + `If-Range` / `ETag`);
  - корректное декодирование RFC 5987 `filename*=UTF-8''...` в `Content-Disposition`;
  - уведомление о загрузке с прогрессом и кнопками «Пауза / Отмена / Открыть»;
  - передача `Cookie` и `Referer` заголовков из активного `WebView` для защищённых файлов (сейчас передаётся только `userAgent`).
- [x] `P2` **Настраиваемые `!bang`-команды и поисковики в `SearchResolver.kt`** (сейчас 4 хардкода: `!g`, `!yt`, `!gh`, `!w` и только Google `udm=14`): дать возможность менять дефолтный поисковик (Google, DuckDuckGo, Startpage, Kagi, Brave Search, Yandex, custom URL) и добавлять свои `!bang`. — _(аудит: `SearchResolver.kt`)_
- [x] `P2` **Улучшить `ThumbnailCache.kt` (127 строк)** — _(аудит: `ThumbnailCache.kt` (127 строк))_:
  - автоочистка осиротевших `.webp`-файлов на диске, которых уже нет среди `open_tabs`;
  - не снимать скриншоты на пустых/белых кадрах и на `isPrivate` (двойная проверка перед записью на диск).
- [x] `P2` **Поддержка `Autofill` и Password Managers** (Android Credential Manager / Bitwarden / KeePassDX, референс `.ref/duckduckgo-android/autofill/` и `credential-exchange/`). — _(источник: `duckduckgo-android/{autofill,credential-exchange}/`)_
- [x] `P2` **Android Predictive Back (Android 14–16)**: плавная предиктивная анимация «Назад» для закрытия шитов, переключения назад в истории WebView и сворачивания вкладок (`BackHandler` → `PredictiveBackHandler`). — _(аудит: `app/build.gradle.kts` (`compileSdk = 36`))_

---

## 14. Стабильность, диагностика и бенчмарки

- Источники: `.ref/duckduckgo-android/{anrs,macrobenchmark,perf-benchmarks,lint-rules,runtime-checks}`.
- Целевые файлы: новые модули `macrobenchmark/`, `app/`, `build.gradle.kts`.

- [x] `P1` **Мониторинг ANR и крашей без телеметрии** (локальный кольцевой лог в `filesDir/logs/`, просмотр и экспорт в `FlagsDebugScreen.kt`, референс `.ref/duckduckgo-android/anrs/`). — _(источник: `duckduckgo-android/anrs/`)_
- [x] `P1` **Макробенчмарки и Startup Benchmark** (`.ref/duckduckgo-android/macrobenchmark/`, `perf-benchmarks/`) — _(источник: `duckduckgo-android/{macrobenchmark,perf-benchmarks}/`)_:
  - замерить холодный старт (`Time To Initial Display`);
  - замерить плавность скролла и открытия `DepthStackTabSwitcher` / `PrismMorphMenu` (frame drops / jank);
  - замерить overhead `AdblockManager.intercept()` (p50/p95 мс на запрос).
- [x] `P2` **Кастомные Lint-правила** (референс `.ref/duckduckgo-android/lint-rules/`) — _(источник: `duckduckgo-android/lint-rules/`)_:
  - автоматический запрет хардкода доменов в коде (строгое правило проекта!);
  - проверка отсутствия сырого `addJavascriptInterface` вне разрешённого класса;
  - проверка наличия `@Keep` / ProGuard для bridge-классов.
- [x] `P2` **Оптимизация `build_snapshot.rs` + CI-проверка**: автоматическая пересборка и проверка актуальности `assets/adblock/engine.dat` и `resources.json` перед релизом. — _(аудит: `rust/adblock-jni/src/bin/build_snapshot.rs`)_
- [x] `P3` **Проверка совместимости с Android 16 (`compileSdk = 36`)**: edge-to-edge без перекрытия контента, `targetSdk = 36` миграция, поведение PiP при смене ориентации и складных экранах (foldables). — _(аудит: `app/build.gradle.kts`)_

---

## 15. Дорожная карта (рекомендуемый порядок выполнения)

| Фаза | Фокус | Ключевые пункты |
|---|---|---|
| **Фаза 1 — Безопасность и надёжность** | Закрыть тихие релизные баги и дыры | ProGuard `@JavascriptInterface` (`P0`), origin-aware `WebMessageListener` (`P0`), stealth-инжект + `ancestorOrigins` (`P0`), `full-regex-handling` в `adblock-rust` (`P0`), `AuthCookieAllowedDomain` (`P0`), базовые unit-тесты миграций/хелперов (`P0`) |
| **Фаза 2 — Архитектура** | Разгрести God-класс и дать фундамент | Разрезка `BrowserViewModel` на контроллеры (`P0`), единый `SitePolicy` (`P0`), `SiteInfoSheet` (`P1`), кольцевой буфер блокировок в памяти (`P1`), `exportSchema = true` в Room (`P2`) |
| **Фаза 3 — Киллер-фичи браузера** | То, что ощущается руками каждый день | **Unpicker** + **Zapper** + экран правил `domain##selector` (`P0`–`P1`), Find in Page (`P1`), Readability + Reader Mode (`P1`), `MediaHub` + `BackgroundMediaService` синхронизация + `grabber_scan` (`P1`), сохранение Back/Forward стека вкладок (`P1`), `DownloadWorker` с `Cookie`/`Referer`/`Range` (`P1`) |
| **Фаза 4 — Визуальный апгрейд и экосистема** | Довести до идеала | Настоящий GPU-стекло `AndroidLiquidGlass/backdrop/` (`P1`), variable blur из `BlurUIKit` (`P1`), полноценные Custom Tabs + `mayLaunchUrl` (`P1`), `ru`/`en` локализация (`P1`), `autoconsent` cookie-баннеры (`P1`), Baseline Profile (`P1`) |
| **Фаза 5 — Полировка и гигиена** | Долгий хвост | PDF-просмотрщик, перевод страниц, DevTools за флагом, `@run-at` и `GM_xmlhttpRequest` для userscripts, кастомные поисковики/bangs, чистка `.ref/` от 2 пустых репо |

---

## 16. Конкретные инженерные решения из `.ref/` (код изучен построчно)

### 16.1. Почему **Quiver Guard** (`ClintBrowser`) набирает 100/100 на адблок-тестах
Источники: `.ref/ClintBrowser/native/quiverguard-jni/src/{lib.rs,list_preparser.rs,bundled_resources.rs}`, `app/src/main/assets/JavaScript/quiver_guard_cosmetic.js`, `app/src/main/java/com/jhaiian/clint/quiver/engine/BlockedResponse.kt`.

- [x] `P0` **Портировать `list_preparser.rs` (252 строки) в `rust/adblock-jni/`** — _(источник: `ClintBrowser/native/quiverguard-jni/src/list_preparser.rs`)_:
  - срезать UTF-8 BOM (`\u{feff}`);
  - вычислять препроцессорные директивы uBO **`!#if` / `!#else` / `!#endif`** для `ENV = ["ublock", "chromium", "mobile"]` — без этого `adblock-rust` теряет часть правил из uBO/EasyList;
  - конвертировать `hosts`-строки (`0.0.0.0 domain` / голые ASCII-домены) в ABP-правила `||domain^`.
- [x] `P0` **Оборачивать скриптлеты в `scriptletGlobals`-замыкание** (как `scriptlet_script()` в `quiverguard-jni/src/lib.rs:53`) — _(источник: `ClintBrowser/native/quiverguard-jni/src/lib.rs:53`)_:
  `(function() { const scriptletGlobals = {}; ... })();` — критично для uBO-скриптлетов, делящих состояние между вызовами.
- [x] `P0` **Обернуть все `pub extern "system" fn Java_*` в `panic::catch_unwind(AssertUnwindSafe(...))`** (паттерн `guard()` из `quiverguard-jni/src/lib.rs:67`): паника в Rust никогда не должна вылетать через FFI и ронять JVM. — _(источник: `ClintBrowser/native/quiverguard-jni/src/lib.rs:67`)_
- [x] `P0` **Типизированные фейковые `200 OK` ответы (`BlockedResponse.kt`)** вместо пустых/403 ответов в `AdblockManager.kt` — _(источник: `ClintBrowser/app/src/main/java/com/jhaiian/clint/quiver/engine/BlockedResponse.kt`)_:
  - `Access-Control-Allow-Origin: *`, `Cache-Control: no-store`;
  - `script` → `application/javascript` пустой JS;
  - `stylesheet` → `text/css` пустой CSS;
  - `image` → **1×1 прозрачный GIF (43 байта)** — убирает сломанные иконки картинок и не триггерит `onerror` анти-адблок детекторы.
- [x] `P0` **Портировать `PermissionMask` per filter list** (`trusted: jboolean` в `quiverguard-jni/src/lib.rs:110`): кастомные списки пользователя не должны иметь права на инъекцию произвольных скриптлетов. — _(источник: `ClintBrowser/native/quiverguard-jni/src/lib.rs:110`)_
- [x] `P0` **Портировать процедурный косметический движок из `quiver_guard_cosmetic.js` (493 строки)** — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/quiver_guard_cosmetic.js`)_:
  - поддержка операторов `:has()`, `:has-text()`, `:matches-attr()`, `:matches-css()`, `:matches-css-before()`, `:matches-css-after()`, `:min-text-length()`, `:upward()`;
  - поддержка действий `display:none!important`, `remove()`, `style`, `remove-attr`, `remove-class`;
  - самовосстановление `<style>` через `sheet.ensure()` внутри `MutationObserver` (если сайт пытается удалить стиль);
  - дебаунс `100ms` на повторный прогон процедурных правил при мутациях DOM;
  - `installWebSocketGuard()` через `new Proxy(WebSocket, { construct })`.
- [x] `P1` **Вшить `resources.json` (скриптлеты и редиректы) прямо в нативный `.so` (`bundled_resources.rs`, 562 КБ)** + скрипты обновления `tools/extract-redirects.mjs` / `tools/extract-scriptlets.mjs`: ноль повторного парсинга JSON с диска при холодном старте! — _(источник: `ClintBrowser/native/quiverguard-jni/src/bundled_resources.rs`)_
- [x] `P1` **Атомарная запись снапшота с `file.sync_all()` (`write_synced()`)** в `rust/adblock-jni/src/lib.rs`, чтобы `engine.dat` никогда не бился при внезапном убийстве процесса Android. — _(источник: `ClintBrowser/native/quiverguard-jni/src/lib.rs`)_
- [x] `P1` **Отдельный `WebsiteBlocker` (категорийные списки HaGeZi: malware/scam/gambling/porn/piracy)** по архитектуре `.ref/ClintBrowser/native/websiteblocker-cpp/` — опциональный модуль для пользователей. — _(источник: `ClintBrowser/native/websiteblocker-cpp/`)_

### 16.2. Скрытые жемчужины из JS-слоя `ClintBrowser`
- [x] `P0` **`fullscreen_popup_guard.js` (36 строк)**: при активном `document.fullscreenElement` глушит `window.open`, клики по `a[target="_blank"]` и `submit` форм в новое окно — мгновенно убивает 100% всплывающих рекламных редиректов в полноэкранном видео! — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/fullscreen_popup_guard.js`)_
- [x] `P1` **`webrtc_protection.js` (15 строк)**: оборачивает `RTCPeerConnection` и `webkitRTCPeerConnection`, выставляя `iceTransportPolicy = 'relay'` (закрывает утечку локального/реального IP). — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/webrtc_protection.js`)_
- [x] `P1` **`background_playback.js` (360 строк)**: `spoof()` переопределяет геттеры `document.hidden` / `document.visibilityState` через `Object.getOwnPropertyDescriptor`, чтобы сайты не ставили видео/аудио на паузу при сворачивании вкладки или выключении экрана. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/background_playback.js`)_
- [x] `P1` **`video_takeover.js` (448 строк)**: чистый CSS-режим перехвата видео (`fit`/`fill`/`cover`/`r169`/`r43`), `html[data-vt-solo]` и **снятие `transform`/`translate`/`scale`/`rotate` с предков**, которые в CSS ломают `position: fixed`! — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/video_takeover.js`)_
- [x] `P2` **`devtools_network.js` (40 строк)**: лёгкий `PerformanceObserver`-сборщик сетевых запросов (`initiatorType`, `responseStatus`, `transferSize`, `decodedBodySize`, `duration`, флаг кеша) для вкладки DevTools. — _(источник: `ClintBrowser/app/src/main/assets/JavaScript/devtools_network.js`)_

### 16.3. Эталонный пикер из `uBlock` (`platform/mv3/extension/js/scripting/picker.js`)
- [x] `P1` **Слайдер специфичности селекторов**: перенести схему `partsDB` + `selectorFromAddresses` + `resultSetMap` (дедупликация селекторов, дающих одинаковый набор элементов) + `sliderParts` (сортировка от самого точного к самому широкому). — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js`)_
- [x] `P1` **Предпросмотр процедурных фильтров** через `ProceduralFiltererAPI` (из `picker.js:285`). — _(источник: `uBlock/platform/mv3/extension/js/scripting/picker.js:285`)_
- [x] `P1` **Выборочный `unpicker.js` (57 строк)**: отдельное удаление одного скрытого правила прямо на странице. — _(источник: `uBlock/platform/mv3/extension/js/scripting/unpicker.js`)_

### 16.4. Настоящая физика стекла из `AndroidLiquidGlass/backdrop/`
- [x] `P1` **`Lens.kt` (120 строк)**: портировать `RoundedRectRefractionShaderString` и `RoundedRectRefractionWithDispersionShaderString` (настоящее преломление с опциональной хроматической аберрацией!). — _(источник: `AndroidLiquidGlass/backdrop/.../effects/Lens.kt`)_
- [x] `P1` **`RuntimeShaderCache.kt` (21 строка)**: единый кеш скомпилированных AGSL-шейдеров, чтобы не перекомпилировать их на каждой рекомпозиции. — _(источник: `AndroidLiquidGlass/backdrop/.../RuntimeShaderCache.kt`)_
- [x] `P1` **`SdfShader.android.kt` (43 строки)**: `BitmapShader` с `TileMode.CLAMP` для плавных SDF-скруглений стеклянных панелей и адресной строки. — _(источник: `AndroidLiquidGlass/backdrop/.../SdfShader.android.kt`)_

### 16.5. Продакшн-защита `autoconsent` из `duckduckgo-android`
- [x] `P1` **`AutoconsentReloadLoopDetector.kt`**: обязательная защита от бесконечных циклов перезагрузки, если автоотказ от cookies на каком-то сайте вызывает reload. — _(источник: `duckduckgo-android/autoconsent/.../AutoconsentReloadLoopDetector.kt`)_
- [x] `P1` **`AutoconsentHeuristicModeProvider.kt`** + плагинная архитектура `MessageHandlerPlugin` поверх единого `WebMessageListener`. — _(источник: `duckduckgo-android/autoconsent/.../{AutoconsentHeuristicModeProvider.kt,MessageHandlerPlugin.kt}`)_

---

## 17. Вторая волна находок из кода `.ref/` (архитектура, безопасность, алгоритмы)

### 17.1. Защита движка, загрузки и фильтров (`ClintBrowser`)
- [x] `P0` **`QuiverGuardEngine.kt` (148 строк) — `ReentrantReadWriteLock` + `PreloadResult` + кеш сбойных сигнатур** — _(источник: `ClintBrowser/.../QuiverGuardEngine.kt`)_:
  - типизированные ошибки загрузки снапшота (`LOADED`, `NO_DATABASE`, `FAILED`, `VERSION_MISMATCH`, `BAD_HEADER`, `BAD_CHECKSUM`, `FLATBUFFER_PARSING_ERROR`) с флагом `requiresRecompile`;
  - кешировать `lastFailure: Pair<String, PreloadResult>` по сигнатуре файла, чтобы битый `engine.dat` не долбил диск и CPU на каждом запросе.
- [x] `P0` **`QuiverGuardWebIntegration.kt` (230 строк) — случайный `scriptKey` на сессию** — _(источник: `ClintBrowser/.../QuiverGuardWebIntegration.kt`)_:
  - генерировать `val scriptKey = "__qg" + UUID.randomUUID().toString().replace("-", "")` и оборачивать инжектированный скрипт в `(function(__qgKey){ ... })('$scriptKey')` — анти-адблоки не могут обнаружить скрипт по фиксированному имени в `window`;
  - добавить `overrideSite` (временный обход защиты для текущего хоста без перезаписи БД).
- [x] `P0` **`DownloadRedirects.kt` (49 строк) — безопасная обработка редиректов при загрузке файлов** — _(источник: `ClintBrowser/.../DownloadRedirects.kt`)_:
  - при добавлении `Cookie` / `Authorization` / `Referer` в `DownloadWorker.kt` обязательно внедрить OkHttp-интерцептор (лимит `20` хопов):
    - удалять `Cookie` при `HTTPS -> HTTP` даунгрейде **или** переходе на другой `topPrivateDomain`;
    - удалять `Authorization` при даунгрейде или смене `host`;
    - удалять `Referer` при `HTTPS -> HTTP` даунгрейде;
    - корректно переключать `POST` → `GET` на `303` / `301` / `302` с удалением `Content-Type` / `Content-Length`.
- [x] `P1` **`FilterListContentValidator.kt` (65 строк) — защита от HTML вместо списка фильтров** — _(источник: `ClintBrowser/.../FilterListContentValidator.kt`)_:
  - перед компиляцией/импортом любого скачанного списка читать первые `512` символов и отбрасывать ответы 404/Cloudflare (`<!doctype html`, `<html`, `<head`, `<body`);
  - парсить метаданные (`! Title:`, `! Version:`, `! Expires:`) из первых `200` строк и требовать `ruleCount > 0`.

### 17.2. Детерминированный анти-фингерпринтинг и плагинный JS-слой (`duckduckgo-android`)
- [x] `P1` **`fingerprint-protection` (29 файлов) — seed-based шум вместо рандомного** — _(источник: `duckduckgo-android/fingerprint-protection/.../{FingerprintProtectionSeedManager.kt,FingerprintProtectionSeedWorker.kt}`)_:
  - портировать идею `FingerprintProtectionSeedManager.kt` + `FingerprintProtectionSeedWorker.kt`: постоянный seed на сессию/профиль (при ротации между сессиями) — ломает кросс-сайтовый фингерпринтинг Canvas/Audio/Battery, но **не** ломает саму страницу, которая перечитывает собственные пиксели!
- [x] `P1` **`js-messaging` (7 файлов) — плагинная шина** — _(источник: `duckduckgo-android/js-messaging/`)_:
  - выделить контракты `AddDocumentStartJavaScriptPlugin`, `PostMessageWrapperPlugin`, `WebMessagingPlugin`, `WebViewCompatMessaging` (плюс `ElementHidingContentScopeConfigPlugin`) для подключения новых контент-фич без правки `SerenadeWebViewHost.kt`.

### 17.3. Умная работа с текстом, переводом и PDF (`einkbro`)
- [x] `P1` **`jsonld_article.js` (134 строки) — прямое извлечение `articleBody` из `application/ld+json`** — _(источник: `einkbro/app/src/main/assets/jsonld_article.js`)_:
  - поддержка `@graph` и 10 типов Schema.org (`NewsArticle`, `Article`, `BlogPosting`, `ReportageNewsArticle`, `OpinionNewsArticle`, `ReviewArticle`, `TechArticle`, `ScholarlyArticle`, `BackgroundNewsArticle`, `AnalysisNewsArticle`) как мгновенный fallback/усилитель для `page_text_extractor.js` и Reader Mode.
- [x] `P1` **`text_node_monitor.js` (220 строк) — безопасная подмена текста для перевода и SPA** — _(источник: `einkbro/app/src/main/assets/text_node_monitor.js`)_:
  - обход только текстовых узлов через `TreeWalker(NodeFilter.SHOW_TEXT)` с пропуском whitespace-only узлов (иначе внутри `flex`-контейнеров создаются невидимые flex-элементы и ломается вёрстка!);
  - `Map`-кеш «нормализованный текст → перевод» (выживает при ререндерах SPA) + сохранение `data-original-html` для мгновенного отката к оригиналу.
- [x] `P2` **`pdf_print_style.js` (13 строк) — чистый экспорт в PDF** — _(источник: `einkbro/app/src/main/assets/{pdf_print_style.js,pdf_print_cleanup.js}`)_:
  - инъекция `@media print` с `zoom`, белым фоном, чёрным текстом и `print-color-adjust: exact` + автоматическая уборка тега через `pdf_print_cleanup.js`.

### 17.4. Плавный градиентный блюр без бандинга (`BlurUIKit`)
- [x] `P2` **`BlurGradientImageRenderer.swift` (187 строк)** — _(источник: `BlurUIKit/.../BlurGradientImageRenderer.swift`)_:
  - генерировать `1×N` / `N×1` eased-альфа маски и кешировать их — убирает резкие ступеньки и артефакты краёв (banding) на плавном блюре под адресной строкой и меню.
