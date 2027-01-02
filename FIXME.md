# FIXME — Полный технический аудит `dev.purpose.serenade`

Документ составлен строго по правилам `AGENTS.md` (включая **Strict Engineering v2**). Каждый пункт основан на фактическом чтении исходного кода репозитория с точными путями и номерами строк. Изменения в исходный код в рамках этого аудита не вносились.

## Формат чек-листа

Напротив каждого пункта стоит чекбокс. Допустимы **только два состояния**:
- `- [ ]` — не сделано
- `- [x]` — сделано

Изначально все пункты отмечены как `- [ ]`.

## Уровни критичности

- **P0 (Critical):** уязвимости безопасности/приватности, краши, обход ограничений недоверенных данных, потеря пользовательских данных.
- **P1 (High):** гонки данных, утечки `Activity`/ресурсов, серьёзные баги жизненного цикла, сломанные пользовательские сценарии.
- **P2 (Medium):** рекомпозиции и I/O на main-потоке, проблемы анимаций/жестов, деградация UX, нарушения `Locale.ROOT` и контрактов `AGENTS.md`.
- **P3 (Low):** мёртвое состояние, мелкие визуальные/кодовые дефекты, дублирование, некритичные улучшения.

---

## 1. Безопасность, приватность и Rust/JNI

- [x] **[P0] `FilterUpdateWorker` обходит `nativeCompileAndSaveWithTrust` — произвольные scriptlets/redirects из кастомных списков**
  - **Файлы и строки:** `core-adblock/src/main/java/dev/purpose/serenade/adblock/FilterUpdateWorker.kt:148-152`, `rust/adblock-jni/src/lib.rs:260-335`
  - **Суть проблемы:** В Rust-движке реализован `nativeCompileAndSaveWithTrust` (`lib.rs:277`), который через `strip_untrusted_directives` (`lib.rs:260-274`) вырезает `##+js(`, `#@#+js(`, `redirect=`, `redirect-rule=` из недоверенных списков. Однако `FilterUpdateWorker.kt:148` вызывает небезопасный `AdblockNativeBridge.nativeCompileAndSave(...)`, полностью игнорируя `list.isCustom`.
  - **Как исправить:** Перейти на `nativeCompileAndSaveWithTrust`, передавая `trustedFlags = downloaded.map { !it.isCustom }.toBooleanArray()` с точным совпадением индексов.

- [x] **[P0] `ContentBridge` принимает сообщения от любых origin (`setOf("*")`) и допускает DoS лимита частоты со стороны iframe**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/ContentBridge.kt:59-67`, `:85-95`, `:133-136`
  - **Суть проблемы:**
    1. `WebViewCompat.addWebMessageListener(webView, name, setOf("*"))` (`:59`) разрешает сообщения с любого origin и любого iframe. Любой новый тип без `requiresMainFrame = true` доступен из сторонних iframe.
    2. `allowRate()` (`:85-95`) использует единый счётчик `windowCount` на весь `ContentBridge` — шумный iframe может заглушить сообщения основного фрейма (`edge_color`, `element_rule_add`, `blob_download`, `pip_state`).
    3. Проверка `raw.length > MAX_PAYLOAD_BYTES` (`:62`) считает символы UTF-16, а не байты UTF-8 (65 536 4-байтных символов = ~262 КБ).
    4. `buildSafeJsCall(fnName, vararg args)` (`:133-136`) подставляет `fnName` напрямую в JS без валидации идентификатора.
  - **Как исправить:** Раздельный rate-limit по `(sourceOrigin, isMainFrame)`, проверка размера в UTF-8 байтах, валидация `fnName` по `^[A-Za-z_$][A-Za-z0-9_.$]*$`, запрет default-allow из недоверенных iframe.

- [x] **[P0] Fallback `@JavascriptInterface` мосты и `SerenadeShieldBridge` доступны всем фреймам без ограничений**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:200-251`
  - **Суть проблемы:** При `!contentBridgeInstalled` регистрируются `SerenadeBlobBridge` (`:210-226`) и `SerenadePageBridge` (`:227-237`) без лимита размера payload, без `isMainFrame` и без rate-limit. `SerenadeShieldBridge` (`:241-251`) регистрируется безусловно — любой сторонний iframe может вызывать `shouldBlockWebSocket(wsUrl, pageUrl)` как оракул для детекта блокировщика.
  - **Как исправить:** Перевести проверку WebSocket в `ContentBridge` (с `isMainFrame` и rate-limit). В fallback `SerenadeBlobBridge` добавить жёсткий лимит размера и валидацию `dataUrl`.

- [x] **[P0] Передача `Cookie` / `Referer` / `User-Agent` через `WorkManager` `Data` (незашифрованный SQLite + лимит 10 КБ)**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/DownloadWorker.kt:55-58`, `:238-252`
  - **Суть проблемы:** `Cookie` и `Referer` пишутся в `WorkManager` `inputData` (хранится в открытом `androidx.work.workdb` и падает с `IllegalStateException` при > 10 240 байт).
  - **Как исправить:** Передавать секретные заголовки через короткоживущий in-memory store по `downloadId` (с очисткой после старта/отмены) либо читать куки через `CookieManager` в момент запроса.

- [x] **[P0] `GitHubUpdateChecker`: отсутствие проверки целостности/подписи APK и возможность HTTPS → HTTP downgrade**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/update/GitHubUpdateChecker.kt:68-78`, `:93-95`, `:192-238`
  - **Суть проблемы:**
    1. `downloadApk()` (`:192-238`) не проверяет SHA-256 и подпись APK перед передачей в `installApk()`.
    2. `metaClient` и `downloadClient` (`:68-78`) используют `followSslRedirects(true)` по умолчанию — возможен редирект HTTPS → HTTP.
    3. `endpointUrl` (`:93-95`) принимает незашифрованный `http://`.
    4. `cacheKey = endpointUrl.hashCode().toString()` (`:100`) допускает коллизии ключей кэша.
  - **Как исправить:** Запретить `http://`, отключить `followSslRedirects(true)`, проверять SHA-256/подпись сертификата APK перед установкой, использовать SHA-256 от URL для `cacheKey`.

- [x] **[P1] `FilterUpdateWorker` допускает `http://` списки, SSL-downgrade при редиректах и не проверяет SHA-256**
  - **Файлы и строки:** `core-adblock/src/main/java/dev/purpose/serenade/adblock/FilterUpdateWorker.kt:53-55`, `:187-193`
  - **Суть проблемы:** `sharedClient` настроен с `followSslRedirects(true)` (`:189`), допускается `http://` (`:53`), нет проверки контрольной суммы.
  - **Как исправить:** Запретить `http://` (или требовать явного согласия для кастомных списков), отключить `followSslRedirects(true)`, проверять SHA-256 для официальных списков.

- [x] **[P1] `DownloadRedirectInterceptor` не снимает `Referer` при кросс-доменных редиректах**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/DownloadRedirectInterceptor.kt:94`
  - **Суть проблемы:** `stripReferer = isDowngrade` снимает `Referer` только при HTTPS → HTTP, но оставляет полный URL с query-токенами при кросс-доменном HTTPS → HTTPS редиректе.
  - **Как исправить:** `stripReferer = isDowngrade || !sameRegistrableDomain` (или `!sameHost`) и обновить `DownloadRedirectInterceptorTest.kt`.

- [x] **[P1] `ImageActionHelper`: `followSslRedirects(true)` без `DownloadRedirectInterceptor`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/ImageActionHelper.kt:28-34`
  - **Суть проблемы:** Клиент загрузки изображений разрешает HTTPS → HTTP downgrade и не использует политику снятия чувствительных заголовков.
  - **Как исправить:** Отключить `followSslRedirects(true)` или подключить `DownloadRedirectInterceptor`.

- [x] **[P1] `HardenedWebSettings` полностью отключает Safe Browsing, а локальный антифишинг состоит из 2 тестовых доменов**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/HardenedWebSettings.kt:79-85`, `core-adblock/src/main/java/dev/purpose/serenade/adblock/AdblockManager.kt:67-70`
  - **Суть проблемы:** `safeBrowsingEnabled = false` полностью выключает встроенную защиту WebView, при этом `PhishingDomainCache.kt` не подключён в `AdblockManager`, где жёстко заданы только `"phishing-check.invalid"` и `"malware-test.invalid"`.
  - **Как исправить:** Подключить обновляемый `PhishingDomainCache` либо оставлять Safe Browsing включённым по умолчанию.

- [x] **[P1] `strip_untrusted_directives` чувствителен к регистру, `nativeCompileAndSaveWithTrust` глотает ошибку `trusted_flags`**
  - **Файлы и строки:** `rust/adblock-jni/src/lib.rs:260-274`, `:291`, `:25`, `:225`
  - **Суть проблемы:**
    1. Поиск `"redirect="`, `"##+js("` регистрозависим и пропускает `$REDIRECT=` и пробельные вариации.
    2. `let _ = env.get_boolean_array_region(&trusted_flags, 0, &mut trust_buf);` (`:291`) игнорирует ошибку JNI (несоответствие длины или `null`).
    3. `CosmeticPayload.style_injections` (`:25`, `:225`) всегда возвращается пустым `Vec::new()`.
  - **Как исправить:** Проверять в `to_ascii_lowercase()`, возвращать `JNI_FALSE` при ошибке/несовпадении длин массивов, удалить или подключить `style_injections`.

- [x] **[P1] `gm_polyfill.js` хранит данные userscript'ов в общем `localStorage` сайта и выставляет небезопасные глобалы**
  - **Файлы и строки:** `core-engine/src/main/assets/js/gm_polyfill.js:16`, `:27`, `:58-70`, `:71-73`, `:74-96`, `:103-105`
  - **Суть проблемы:**
    1. Ключ `__serenade_gm_store` (`:16,27`) в `localStorage` доступен любому скрипту на странице — сайты могут читать и подменять значения `GM_getValue`/`GM_setValue` (при том, что в Room уже есть отдельная таблица `userscript_values` в `BrowserRepository.kt:190-191`).
    2. `GM_xmlhttpRequest` (`:74-96`) использует обычный `fetch()` (подвержен CORS, игнорирует `onloadstart`/`onreadystatechange`/`responseType`/`timeout`/cookies/binary data).
    3. `GM_openInTab` (`:58-62`), `GM_setClipboard` (`:63-70`), `GM_registerMenuCommand` (`:71-73`, заглушка возвращает `0`) и `unsafeWindow` (`:103-105`) открыты напрямую на `window` для каждого скрипта на любом origin.
  - **Как исправить:** Изолировать хранилище `GM_*` через мост в Room (`userscript_values`), не экспортировать API в глобальную область страницы.

- [x] **[P1] `BrowserRepository.addCustomFilterList` принимает незашифрованный `http://`**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/repository/BrowserRepository.kt:200-203`
  - **Суть проблемы:** Разрешено добавление кастомных списков по `http://` без предупреждения.
  - **Как исправить:** Требовать `https://` по умолчанию (либо явно предупреждать и блокировать смешанный трафик).

- [x] **[P2] `IntentReceiverActivity` оборачивает произвольный текст поиска в `ACTION_VIEW` с `Uri.parse(target)`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/IntentReceiverActivity.kt:23-25`
  - **Суть проблемы:** При получении обычного текста из `ACTION_SEND`/`ACTION_PROCESS_TEXT` `IncomingLinkExtractor.extract` возвращает строку запроса (без `http(s)://`), а `IntentReceiverActivity` передаёт её в `data = Uri.parse(target)` под видом `ACTION_VIEW`, что может дать некорректный URI.
  - **Как исправить:** Проверять схему URL; если это поисковый запрос, пересылать через `ACTION_WEB_SEARCH` и `SearchManager.QUERY`.

- [x] **[P2] `DownloadsController.saveBlob` сохраняет префикс `dataUrl.take(128)` в БД загрузок**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/DownloadsController.kt:67`
  - **Суть проблемы:** В поле `url` записываются первые 128 символов `data:` URI (могут содержать фрагмент чувствительных данных).
  - **Как исправить:** Записывать безопасный маркер схемы (например, `"blob://local"` или `"data://local"`).

- [x] **[P2] ReDoS в `UserscriptInjector.buildPatternRegex` при сложных `@match`/`@include`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/UserscriptInjector.kt:95-122`
  - **Суть проблемы:** Шаблоны с несколькими `*` транслируются в жадные `.*`, что вызывает катастрофический бэктрекинг на длинных URL.
  - **Как исправить:** Заменить на линейный glob-матчер (алгоритм двух указателей) с ограничением длины.

- [x] **[P2] `HardenedWebSettings` включает глобальное автовоспроизведение (`mediaPlaybackRequiresUserGesture = false`)**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/HardenedWebSettings.kt:63`
  - **Суть проблемы:** Значение жёстко зафиксировано в `false`, несмотря на политику запрета автовоспроизведения.
  - **Как исправить:** Связать с настройкой пользователя / `SitePolicy` (по умолчанию `true`).

- [x] **[P2] `UserscriptInjector.installDocumentStartPolyfill` инжектирует `gm_polyfill.js` на все origin и без возможности снятия**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/UserscriptInjector.kt:34-36`, `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:132-136`
  - **Суть проблемы:** Ставится на `setOf("*")` без сохранения `ScriptHandler`. Флаг `hasEnabledScripts` считывается лишь при создании WebView, поэтому включение userscript позже не ставит polyfill на уже открытые вкладки.
  - **Как исправить:** Хранить `ScriptHandler` на уровне `WebView`/контроллера, ограничивать origin и отзывать при выключении.

---

## 2. JavaScript-ассеты (`core-engine/src/main/assets/js/`)

- [x] **[P0] `blob_download_hook.js`: лимит 48 МБ против 64 КБ в `ContentBridge` — все `blob:`/`data:` загрузки > ~48 КБ молча отбрасываются**
  - **Файлы и строки:** `core-engine/src/main/assets/js/blob_download_hook.js:12`, `:32-44`, `core-engine/src/main/java/dev/purpose/serenade/engine/ContentBridge.kt:99`
  - **Суть проблемы:** `MAX_BLOB_BYTES = 48 * 1024 * 1024` (в base64 ~64 МБ) отправляется через `SerenadeContentBridge.postMessage`, который отбрасывает всё длиннее `MAX_PAYLOAD_BYTES = 65_536` (64 КБ). Также `fetch(blobUrl)` (`:37`) не проверяет `res.ok`, а `window.__serenadeFetchBlob` является перечислимым глобалом, доступным любому скрипту страницы.
  - **Как исправить:** Перейти на чанкованную передачу с `transferId` (или отдельный безопасный механизм стриминга), проверять `res.ok`, скрывать глобал через `Object.defineProperty(..., { enumerable: false })`.

- [x] **[P1] `privacy_shield.js`: поломка `removeEventListener` для `icecandidate`, перезапись `WebSocket` и пропуск loopback/prflx**
  - **Файлы и строки:** `core-engine/src/main/assets/js/privacy_shield.js:118-129`, `:135`, `:138`, `:145`, `:158-169`
  - **Суть проблемы:**
    1. `RTCPeerConnection.prototype.addEventListener` (`:158-169`) каждый раз оборачивает `listener` в новую анонимную функцию без сохранения соответствия — `removeEventListener('icecandidate', listener)` перестаёт работать.
    2. `window.WebSocket` определён с `writable: true, configurable: true` (`:125-129`) — скрипты страницы могут его перезаписать; `WrappedWebSocket` ломает наследование (`class MyWS extends WebSocket {}`).
    3. `privateIpRe` (`:135`) пропускает loopback `127.x.x.x` / `::1`, а `isLeakingCandidate` (`:138`) проверяет только `typ host`/`typ srflx` (пропускает `typ prflx`).
    4. `proto.__serenadePatched = true` (`:145`) — перечислимое свойство на `RTCPeerConnection.prototype` (fingerprintable).
  - **Как исправить:** Кэшировать обёртки слушателей в `WeakMap`, использовать `Proxy` для `WebSocket` (с сохранением прототипа), расширить regex на loopback и `typ prflx`, сделать флаг неперечислимым.

- [x] **[P1] `pip_hook.js`: тяжёлый `querySelectorAll('*')` каждые 180 мс, утечка document-слушателей и безусловный `scrollTo`**
  - **Файлы и строки:** `core-engine/src/main/assets/js/pip_hook.js:29-68`, `:230`, `:287-289`, `:324-326`, `:556-561`
  - **Суть проблемы:**
    1. `collectVideos` (`:29-68`) вызывает `root.querySelectorAll('*')` (`:59`) по всему DOM, shadow root'ам и iframe до глубины 6 при каждом `preparePip`/`hasPlayingVideo`/`hasAnyActiveMedia` (последний запускается каждые 180 мс после любого медиа-события).
    2. Capture-слушатели на `document` (`play`, `playing`, `pause`, `ended`, `emptied`, `volumechange` на `:556-561`) не снимаются при выгрузке.
    3. `restorePip()` (`:287-289`) безусловно вызывает `window.scrollTo(state.scrollX, state.scrollY)`, даже если пользователь уже скроллил иначе или сменил маршрут в SPA.
    4. `hideSiblings` (`:230`) скрывает всех прямых потомков `body` кроме `SCRIPT`/`STYLE`, что может ломать внешние контейнеры при нештатном прерывании.
  - **Как исправить:** Троттлить/кэшировать поиск видео через `MutationObserver` вместо полного `querySelectorAll('*')`, добавлять очистку на `pagehide`, восстанавливать скролл только при неизменном URL.

- [x] **[P2] `unpicker.js`: хардкод английских строк и отсутствие валидации CSS-селектора в fallback-ветке**
  - **Файлы и строки:** `core-engine/src/main/assets/js/unpicker.js:126-140`, `:162-167`, `:187`, `:199-203`, `:234-243`
  - **Суть проблемы:** В UI захардкожены строки `"hidden blocks"`, `"no hidden blocks for this site"`, `"restore"`, `"close"`. В `applyRuleRemoval` (`:162-167`) селектор дописывается в `st.textContent` без проверки валидности в fallback-ветке.
  - **Как исправить:** Передавать локализованные строки с Kotlin-стороны и валидировать селектор перед записью в `<style>`.

- [x] **[P2] `element_picker.js`: хардкод английских строк, необратимое изменение `overflow` и `setTimeout` вместо `transitionend`**
  - **Файлы и строки:** `core-engine/src/main/assets/js/element_picker.js:187-196`, `:244`, `:264`, `:322-330`, `:458`, `:487`, `:491`, `:500`, `:506`, `:587-598`
  - **Суть проблемы:**
    1. Захардкожены строки UI (`'preview'`, `'show'`, `'tap a block to zap for this session'`, `'tap a block to hide it'`, `'close'`, `'up'`, `'down'`, `'zap'`, `'hide'`, `'select parent'`, `'select child'`).
    2. `unlockBodyScrollIfOverlay` (`:187-196`) ставит `overflow: auto !important` без сохранения и восстановления исходного значения.
    3. `animateAndRemoveElement` (`:322-330`) удаляет элемент по `setTimeout(..., 190)` вместо `transitionend`.
    4. Обработчик `hideBtn` (`:587-598`) не перепроверяет `sel` через `sanitizeSelector` перед вставкой в `USER_RULES_STYLE_ID.textContent`.
  - **Как исправить:** Локализовать подписи из Android-ресурсов, сохранять исходный `overflow`, использовать `transitionend` с fallback, повторно вызывать `sanitizeSelector`.

- [x] **[P2] `page_text_extractor.js`: `JSON.parse` на `<script type="application/ld+json">` без ограничения размера**
  - **Файлы и строки:** `core-engine/src/main/assets/js/page_text_extractor.js:393-428`
  - **Суть проблемы:** Парсинг всех `ld+json` блоков выполняется без лимита длины строки, что может притормаживать извлечение на очень тяжёлых страницах.
  - **Как исправить:** Ограничить максимальный размер `textContent` одного `ld+json` тега перед `JSON.parse`.

- [x] **[P3] `dominant_color.js`: перечислимый глобал и обход предков без лимита глубины**
  - **Файлы и строки:** `core-engine/src/main/assets/js/dominant_color.js:5`, `:59-68`, `:82`
  - **Суть проблемы:** `window.__serenadeColorInstalled = true` перечислим; `samplePointColor` (`:59-68`) вызывает `getComputedStyle(el)` вверх по дереву без ограничения глубины на сетке 3×5.
  - **Как исправить:** Скрыть глобал (`enumerable: false`) и ограничить глубину обхода (например, до 16 уровней).

- [x] **[P3] `spa_observer.js`: таймер `popstate`/`hashchange` не проверяет смену URL и не очищается при выгрузке**
  - **Файлы и строки:** `core-engine/src/main/assets/js/spa_observer.js:35-43`, `:52-63`
  - **Суть проблемы:** `setTimeout(notifyRoute, 220)` запускается без проверки, изменился ли `location.href`, и не сбрасывается на `pagehide`. Переопределение `history.pushState`/`replaceState` не проверяет `writable`.
  - **Как исправить:** Сравнивать с `lastUrl`, очищать таймер на `pagehide`, обернуть патч `history` в проверку дескриптора.

---

## 3. Утечки памяти и жизненного цикла

- [x] **[P0] Утечка `Activity` через замыкание `pip_state` в `SerenadeWebViewHost`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:150-169`
  - **Суть проблемы:** Лямбда `handlePageMessage` внутри `AndroidView.factory` захватывает `val act = activity` из первой композиции. После пересоздания `Activity` (смена темы, конфигурации, локали) пулированный `WebView` удерживает уничтоженную `Activity`.
  - **Как исправить:** Получать текущую `Activity` динамически через `(webView.context as? MutableContextWrapper)?.baseContext as? Activity` (либо `WeakReference<Activity>`).

- [x] **[P0] Утечка и отсутствие настроек безопасности временного `WebView` в `SerenadeWebChromeClient.onCreateWindow`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebChromeClient.kt:172`, `:178-219`
  - **Суть проблемы:**
    1. `WebView(view.context)` (`:178`) создаётся с дефолтными (неусиленными) `WebSettings` и без adblock-клиента.
    2. Используется `view.context` (может быть `Activity`), живёт до 6 сек (`destroyLater`).
    3. `view.hitTestResult.extra` (`:172`) может быть устаревшим при программном `window.open(...)`.
  - **Как исправить:** Использовать `applicationContext`, отключать `allowFileAccess`/`allowContentAccess`/JS, удалять при уничтожении родительского WebView и проверять `hitTestResult.type`.

- [x] **[P1] Неочищаемые диалоги и разрешения в `BrowserDialogQueue` при закрытии вкладки**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/BrowserDialogQueue.kt:12-47`, `app/src/main/java/dev/purpose/serenade/ui/BrowserViewModel.kt:365-389`, `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebChromeClient.kt:74-163`
  - **Суть проблемы:** У `BrowserDialogQueue.Entry` нет `tabId` и метода `dismissByTab(tabId)` / `cancelAll()`. При закрытии/краше вкладки её `JsResult`, `PermissionRequest`, `GeolocationPermissions.Callback` или `SslErrorHandler` остаются висеть поверх чужой вкладки и никогда не получают `cancel()`/`deny()`.
  - **Как исправить:** Добавить `tabId: String`, вызывать `cancel()`/`deny()` при `removeByTab(tabId)` и в `onCleared()`.

- [x] **[P1] Статическая утечка лямбды в `BackgroundMediaService.companion` и рассинхрон аудиофокуса/метаданных**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/audio/BackgroundMediaService.kt:26-39`, `:109-145`, `:173-178`
  - **Суть проблемы:**
    1. `@Volatile var onPlayStateChanged: ((Boolean) -> Unit)?` в `companion object` удерживает подписчика при забытой очистке.
    2. На `AUDIOFOCUS_LOSS` (`:32-33`) колбэк `onPlayStateChanged(false)` вызывается дважды.
    3. На `AUDIOFOCUS_GAIN` (`:35-37`) безусловно вызывается `play()`, даже если пользователь сам поставил паузу. `AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK` не обрабатывается.
    4. Нет `invalidateState()` для обновления уведомления при смене трека/вкладки.
  - **Как исправить:** Хранить флаг активности до transient loss, убрать дублирующий вызов, добавить метод обновления метаданных с `invalidateState()` и отвязывать колбэки.

- [x] **[P1] Бесконечный рост `sessions` в `SerenadeCustomTabsService`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/SerenadeCustomTabsService.kt:15-39`
  - **Суть проблемы:** `ConcurrentHashMap<CustomTabsSessionToken, Uri?>` наполняется в `newSession`/`mayLaunchUrl` и никогда не очищается.
  - **Как исправить:** Ограничить размер (LRU) и удалять сессию при отключении клиента (`cleanUpSession`).

- [x] **[P1] Неполная очистка `customVideoView` в `MainActivity.onDestroy`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/MainActivity.kt:252-261`
  - **Суть проблемы:** При уничтожении `Activity` во время полноэкранного видео `customVideoView`/`customViewCallback` не сбрасываются.
  - **Как исправить:** Вызывать `hideFullscreenVideo()` перед `super.onDestroy()`.

- [x] **[P1] Аллокация нового 96×96 `ARGB_8888` `Bitmap` на каждый вызов `PipController.buildParams`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/pip/PipController.kt:308`, `:328-341`
  - **Суть проблемы:** `createSpeedBadgeBitmap(speedLabel)` создаёт новый `Bitmap` при каждом обновлении PiP для 4 фиксированных меток.
  - **Как исправить:** Кэшировать `Icon`/`Bitmap` по `speedLabel`.

- [x] **[P1] `BlobDownloadSaver`: выделение до ~51 МБ `ByteArray` в RAM при декодировании `base64` (риск OOM)**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/BlobDownloadSaver.kt:16`, `:28`
  - **Суть проблемы:** `MAX_BASE64_CHARS = 68 * 1024 * 1024` декодируется целиком в память за один вызов `Base64.decode`. На бюджетных устройствах это приводит к `OutOfMemoryError` (и несогласовано с лимитом 64 КБ в `ContentBridge`).
  - **Как исправить:** Декодировать потоково (`Base64InputStream` → `OutputStream`).

- [x] **[P2] Неограниченный рост `ConcurrentHashMap` в `PopupGuardPolicy` и `WebViewSslPolicy`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/PopupGuardPolicy.kt:13`, `core-engine/src/main/java/dev/purpose/serenade/engine/WebViewSslPolicy.kt:17`
  - **Суть проблемы:** `timestampsByHost` и `lastPromptAtMs` накапливают все посещённые домены до смерти процесса (нет TTL-очистки / LRU-лимита).
  - **Как исправить:** Периодически удалять просроченные записи или ограничить размер кэша.

- [x] **[P2] `SitePolicyController.policyCache` не сохраняется на диск**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/SitePolicyController.kt:23`, `:76-82`
  - **Суть проблемы:** Политики сайтов, изменённые через `updatePolicy`, живут только в `ConcurrentHashMap` и теряются при перезапуске приложения.
  - **Как исправить:** Персистить изменения в `SitePreferenceDao` (`site_preferences`).

---

## 4. Гонки данных, многопоточность и корутины

- [x] **[P0] Потоконебезопасный `LinkedHashMap` (`accessOrder = true`) в `WebViewPool` и гонка в `wipePrivateProfile`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/WebViewPool.kt:27`, `:85-122`, `:158-174`
  - **Суть проблемы:**
    1. `pool` не защищён синхронизацией; любое чтение мутирует порядок списка.
    2. В `trimToLru` (`:85-100`) и `trimUnderMemoryPressure` (`:107-122`) `destroyWebViewSafely(entry)` вызывается **до** `iterator.remove()`.
    3. В `wipePrivateProfile()` (`:164-171`) асинхронный колбэк `removeAllCookies` может стереть куки новой приватной вкладки, открытой до завершения колбэка, и читает `pool` без гарантии главного потока.
  - **Как исправить:** Ограничить доступ к `pool` main-потоком (или синхронизацией), удалять запись из `pool` до уничтожения WebView, проверять ревизию/поколение приватных вкладок.

- [x] **[P0] TOCTOU-гонка `Bitmap` в `ThumbnailCache`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/ThumbnailCache.kt:71-75`, `:135-156`
  - **Суть проблемы:** Одна и та же ссылка `bitmap` одновременно попадает в `memoryCache` и уходит в `diskExecutor` для `compress(...)`. Проверка `isRecycled` (`:139`) не защищает от гонки с UI/LRU eviction.
  - **Как исправить:** Сжимать независимую копию `bitmap` и не вызывать `recycle()` вручную пока объект в `LruCache`.

- [x] **[P0] `BrowserRepository.saveOpenTabs` не обёрнут в Room-транзакцию — риск потери всех вкладок**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/repository/BrowserRepository.kt:241-244`
  - **Суть проблемы:** `clearAll()` и `insertAll(tabs)` выполняются двумя отдельными запросами. Если процесс умрёт между ними, список открытых вкладок будет пуст.
  - **Как исправить:** Обернуть в `db.withTransaction { ... }`.

- [x] **[P1] Гонка `syncSnapshotIfUpdated()` в `AdblockManager`**
  - **Файлы и строки:** `core-adblock/src/main/java/dev/purpose/serenade/adblock/AdblockManager.kt:77-96`
  - **Суть проблемы:** Неатомарная проверка `rev != lastObservedRevision` с разных потоков `shouldInterceptRequest`; при изменении ревизии вызывается `initialized.set(true)` без повторного `nativeInitFromSnapshot` с диска.
  - **Как исправить:** Использовать `AtomicLong` (`compareAndSet`) и перезагружать сниппет при смене файла/ревизии между процессами.

- [x] **[P1] Гонка `currentPageUrl` в `SerenadeWebViewClient.shouldInterceptRequest`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:97-105`
  - **Суть проблемы:** На фоновом потоке Chromium при навигации `main_frame` поле `currentPageUrl` всё ещё хранит предыдущую страницу — `isSiteRelaxed(pageHost)` и `sourceUrl` проверяются по старому домену.
  - **Как исправить:** Для `isForMainFrame == true` всегда использовать `uri.toString()` / `uri.host`; для сабресурсов учитывать `Referer`.

- [x] **[P1] Разделяемый мутабельный `RuntimeShader` в `RuntimeShaderCache`**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/theme/RuntimeShaderCache.kt:16-27`
  - **Суть проблемы:** Один экземпляр `RuntimeShader` возвращается разным composable с одинаковым `key`, перезаписывая мутабельные uniforms друг друга.
  - **Как исправить:** Создавать отдельный `RuntimeShader` на экземпляр компонента (либо включать owner id в ключ).

- [x] **[P1] Неатомарный `updateTab` и двойной `wipePrivateProfile()` в `TabSessionController`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/TabSessionController.kt:189-193`, `:211-215`
  - **Суть проблемы:** `updateTab` (`:211-215`) делает чтение-модификацию-запись вместо `_tabs.update { ... }`. `closeAllPrivateTabs()` (`:189-193`) дважды вызывает `wipePrivateProfile()` и забывает вызвать `persistOpenTabs()` / `trimPool()`.
  - **Как исправить:** Использовать `_tabs.update`, убрать повторный `wipePrivateProfile()`, добавить `persistOpenTabs()`/`trimPool()`.

- [x] **[P1] `TabSessionController.trimUnderMemoryPressure` не защищает приватные вкладки**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/TabSessionController.kt:238-241`
  - **Суть проблемы:** В отличие от `trimPool()` (`:231`), приватные вкладки не добавляются в `protected` и выгружаются с `saveState(bundle)` в память процесса.
  - **Как исправить:** Защищать приватные вкладки либо не сохранять их `savedState` Bundle при выгрузке.

- [x] **[P2] Неатомарный check-then-put в `WebViewSslPolicy.decide`**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/WebViewSslPolicy.kt:37-41`
  - **Суть проблемы:** Два одновременных SSL-сбоя на одном хосте могут оба пройти проверку `nowMs - prev < promptCooldownMs` и вернуть `PROMPT_USER`.
  - **Как исправить:** Использовать `lastPromptAtMs.compute(key) { ... }`.

- [x] **[P2] Неатомарные обновления `_playbackByTab` в `MediaHub`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/hub/MediaHub.kt:47-52`, `:58-64`
  - **Суть проблемы:** `updatePlayback` и `clearTab` делают `_playbackByTab.value.toMutableMap()` и присваивают обратно вместо атомарного `_playbackByTab.update { ... }`.
  - **Как исправить:** Заменить на `_playbackByTab.update { ... }`.

- [x] **[P2] Произвольные `delay` в логике UI/жестов/диалогов вместо синхронизации состояний**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/components/DepthStackTabSwitcher.kt:301` (`delay(16L)`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:85-89` (`delay(560L); isPullReloading = false`)
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:703-706` (`scope.launch { delay(1800L); lingeringDownloadIds -= newlyFinished }`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/BrowserDialogs.kt:247`, `:255`, `:263`, `:271` (`delay(260L)` × 4)
    - `app/src/main/java/dev/purpose/serenade/ui/components/UpdateDialog.kt:61` (`delay(260L)`)
  - **Суть проблемы:** Нарушает Strict Engineering v2 п. 3 (произвольные таймауты вместо реальных инвариантов).
  - **Как исправить:** Привязать `isPullReloading` к `activeTab.isLoading`, сбрасывать `draggingCardId` через `LaunchedEffect(tabs)`, а удержание диалогов во время анимации выхода — через `MutableTransitionState.isIdle`.

- [x] **[P2] Race condition в `EdgeSwipeNavigator` при быстром повторном свайпе**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/EdgeSwipeNavigator.kt:106-112`
  - **Суть проблемы:** Корутина возврата из `finally` может сбросить `activeEdge = 0` прямо посреди следующего жеста.
  - **Как исправить:** Отслеживать `Job`/`gestureId` и сбрасывать `activeEdge` только для актуального жеста.

- [x] **[P2] Race condition между `BrowserScreen` и `AdaptiveAddressBar` за `isAppearanceLightStatusBars`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:283-294`, `app/src/main/java/dev/purpose/serenade/ui/components/AdaptiveAddressBar.kt:139-146`
  - **Суть проблемы:** Оба composable пишут системные флаги иконок статус/нав-баров. При закрытии оверлея (`overlayOverridesBars`: `true → false`) `BrowserScreen.kt:285` делает `return@LaunchedEffect` и не восстанавливает полярность под текущий сайт.
  - **Как исправить:** Вынести управление иконками статус/нав-баров в единый `LaunchedEffect` в `BrowserScreen`.

- [x] **[P2] Стирание `darkModeOverride` и рассинхрон `darkeningActive`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:172`, `:328-338`, `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:255-261`
  - **Суть проблемы:** `BrowserScreen.kt:172` задаёт `darkeningActive = false` и при смене вкладки перезаписывает индивидуальный `darkModeOverride`. В `SerenadeWebViewHost.kt:255` наоборот игнорируется `darkeningActive`.
  - **Как исправить:** Везде вычислять `val effectiveDarkening = activeTab.darkModeOverride ?: darkeningActive`.

- [x] **[P2] `BrowserScreen`: неконтролируемые `scope.launch` для записи в БД из колбэков закрываемых шторок**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:596`, `:603`, `:614`
  - **Суть проблемы:** Операции `repository.clearClosedTabs()`, `clearHistory()`, `deleteDownload()` и `setFilterListEnabled()` запускаются в composable `scope` без обработки ошибок — при закрытии оверлея корутина отменяется.
  - **Как исправить:** Выполнять мутации БД в `viewModelScope` внутри `BrowserViewModel`.

---

## 5. Ядро WebView, Adblock и движок

- [x] **[P1] Синхронные JNI/I/O вызовы и чтение `assets/` на UI-потоке**
  - **Файлы и строки:**
    - `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:59-68` (`combinedCoreJs`)
    - `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:275-282`, `:331` (`adblockManager.getCosmeticResources(url)`)
    - `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:308` (`CookieManager.flush()`)
    - `core-engine/src/main/java/dev/purpose/serenade/engine/ThumbnailCache.kt:39-48` (`BitmapFactory.decodeFile` в `BrowserScreen.kt:412` и `DepthStackTabSwitcher.kt:398`)
    - `core-engine/src/main/java/dev/purpose/serenade/engine/EngineBootstrap.kt:27-35` (синхронное чтение 4 JS-файлов в `warmUp`)
    - `feature-media/src/main/java/dev/purpose/serenade/media/pip/PipController.kt:107-115` (`loadJsAsset(activity, "pip_hook.js")`)
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserFeatureActions.kt:173`, `app/src/main/java/dev/purpose/serenade/ui/controllers/PageToolsController.kt:80`, `:97` (`loadJsAsset` на UI-потоке)
  - **Как исправить:** Прогревать JS-ассеты на `Dispatchers.IO`, запрашивать косметику и декодировать миниатюры асинхронно, вынести `CookieManager.flush()` в фон.

- [x] **[P1] `list_preparser.rs`: `is_hosts_redirect` обрезает валидные домены по суффиксу без границы точки**
  - **Файлы и строки:** `rust/adblock-jni/src/list_preparser.rs:223-229`
  - **Суть проблемы:** `host.ends_with(*name)` отбрасывает любой хост, оканчивающийся на `"local"`/`"broadcasthost"`/`"localhost"` без проверки точки.
  - **Как исправить:** Заменить на `host == *name || host.ends_with(&format!(".{name}"))`.

- [x] **[P1] `CosmeticScriptInstaller.installForOrigin` не удаляет старый `ScriptHandler`, когда правила очищаются**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/CosmeticScriptInstaller.kt:75-77`, `:88`
  - **Суть проблемы:** При `payload.isEmpty()` возвращает `false`, не вызывая `handler.remove()`. Сравнение идёт по 32-битному `hashCode()`.
  - **Как исправить:** При пустом payload удалять `handler` из `entries`; сравнивать по длине + SHA-256.

- [x] **[P2] Двойное применение `userRules` и `cosmeticInstaller.installForOrigin` при загрузке страницы**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:278`, `:332-339`
  - **Суть проблемы:** Косметика и пользовательские правила ставятся трижды за одну навигацию (`onPageStarted`, `injectCoreScripts`, `buildUserRulesScript`).
  - **Как исправить:** Устранить дублирование инъекций.

- [x] **[P2] `HttpsUpgradeCache` ошибочно помечает HTTPS-сайты как `HTTP-only` при отсутствии сети/DNS**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:369-379`
  - **Суть проблемы:** Любой сбой `main_frame` (включая `ERROR_HOST_LOOKUP` и offline) помечает домен как HTTP-only на 6 часов.
  - **Как исправить:** Помечать только при TLS/SSL/connection-refused на 443.

- [x] **[P2] `BlockedResponse` возвращает пустое тело для `application/json`**
  - **Файлы и строки:** `core-adblock/src/main/java/dev/purpose/serenade/adblock/BlockedResponse.kt:59-67`
  - **Суть проблемы:** Пустое тело при `Content-Type: application/json` ломает `fetch().then(r => r.json())`; `Content-Type` дублируется в `BASE_HEADERS`.
  - **Как исправить:** Возвращать `"{}"` (UTF-8) и убрать дублирование заголовка.

- [x] **[P2] `AdblockManager` пропускает POST-трекеры (`sendBeacon`) и неатомарно копирует сниппет**
  - **Файлы и строки:** `core-adblock/src/main/java/dev/purpose/serenade/adblock/AdblockManager.kt:111-114`, `:258-260`, `rust/adblock-jni/src/lib.rs:195`, `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:89-92`
  - **Суть проблемы:** Проверка `method` пропускает `POST`, `nativeShouldBlock` жёстко передаёт `"GET"`. В `seedAssetAtomically` fallback `tmpFile.copyTo(target, overwrite = true)` неатомарен.
  - **Как исправить:** Передавать реальный HTTP-метод в Rust; для атомарной замены использовать `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)`.

- [x] **[P2] `SerenadeWebViewClient`: устаревающий кэш браузеров, пропуск пустого `title`, молчаливое поглощение custom-схем**
  - **Файлы и строки:** `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:115-125`, `:235-248`, `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebChromeClient.kt:42-46`
  - **Суть проблемы:** `cachedGenericBrowsers` живёт до смерти процесса; `onReceivedTitle` игнорирует пустой `title`; отсутствие приложения для `tg:`/`mailto:` молча проглатывается (`return true`).
  - **Как исправить:** Добавить TTL/пересчёт списка браузеров, сбрасывать заголовок при пустом `title`, показывать тост при отсутствии обработчика схемы.

- [x] **[P2] Несогласованность дефолтного `appLanguage` в `BrowserPreferences`**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/prefs/BrowserPreferences.kt:28`, `:74`
  - **Суть проблемы:** В `BrowserSettings` дефолт `appLanguage = "en"` (`:28`), а в `readSettings` при отсутствии ключа — `"ru"` (`:74`).
  - **Как исправить:** Выровнять значение по умолчанию (или использовать системную локаль).

---

## 6. Загрузки, медиа и Picture-in-Picture

- [x] **[P1] `MainActivity.onPictureInPictureModeChanged` восстанавливает не ту вкладку**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/MainActivity.kt:200-210`
  - **Суть проблемы:** При выходе из PiP вызывается `restorePip(activeWebView)` для текущего `activeTabId`, а не для вкладки, вошедшей в PiP.
  - **Как исправить:** Сохранять `pipTabId: String?` при входе и восстанавливать именно её.

- [x] **[P1] `MainActivity.onRequestFileChooser` игнорирует `acceptTypes` и режим single/multiple**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/MainActivity.kt:155-166`
  - **Суть проблемы:** Всегда запускается `arrayOf("*/*")` без учёта `params.acceptTypes` и `params.mode`.
  - **Как исправить:** Выбирать `OpenDocument` vs `OpenMultipleDocuments` и передавать MIME-фильтры из `params.acceptTypes`.

- [x] **[P1] `DownloadWorker`: баг RFC 5987 (`+` → пробел), лимит 1000 файлов на legacy SDK, удаление при открытом потоке, нет `setForeground`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/DownloadWorker.kt:125-129`, `:175-186`, `:189-196`, `:211-218`
  - **Суть проблемы:**
    1. `URLDecoder.decode` (`:214`) превращает `+` в пробел.
    2. `uniqueLegacyFile` (`:181`) ограничен `index < 1000` (перезаписывает файл после 1000).
    3. `resolver.delete` (`:126`) вызывается внутри `out.use { ... }` до закрытия потока.
    4. `sanitizeFileName` (`:189`) ломает имена с ведущей точкой и не обрезает хвостовые точки/пробелы.
    5. Нет `setForeground(...)` для длительных загрузок (Android 12+ останавливает через ~10 мин).
  - **Как исправить:** Заменить `+` на `%2B` до декодирования (или писать RFC 5987 парсер), убрать лимит 1000, закрывать поток до `delete`, исправить `sanitizeFileName`, добавить foreground notification.

- [x] **[P1] `BlobDownloadSaver`: лимит 1000 файлов на legacy SDK и неполный `sanitizeFileName`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/download/BlobDownloadSaver.kt:68`, `:83`
  - **Суть проблемы:** Те же проблемы, что в `DownloadWorker`: `index < 1000` в `uniqueLegacyFile` и сохранение ведущих точек/хвостовых пробелов.
  - **Как исправить:** Вынести общую проверенную утилиту сохранения/санитизации имени файла.

- [x] **[P2] `PipController.enterPip` вызывает `webView.requestLayout()` без проверки `isAttachedToWindow`**
  - **Файлы и строки:** `feature-media/src/main/java/dev/purpose/serenade/media/pip/PipController.kt:139-145`
  - **Суть проблемы:** В колбэке `evaluateJavascript` не проверяется, что `webView` всё ещё прикреплён к окну.
  - **Как исправить:** Проверять `webView.isAttachedToWindow`.

- [x] **[P2] `PageToolsController.copyImage` вводит пользователя в заблуждение при полном сбое**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/PageToolsController.kt:73`, `feature-media/src/main/java/dev/purpose/serenade/media/download/ImageActionHelper.kt:86-88`
  - **Суть проблемы:** `ImageActionHelper.copyImage` возвращает `false` как при fallback-копировании ссылки, так и при полной ошибке, а `PageToolsController` всегда показывает `"link copied"`.
  - **Как исправить:** Возвращать явный enum (`IMAGE`, `URL`, `FAILED`).

---

## 7. UI, вёрстка, Compose-производительность и локализация

- [x] **[P1] Неуправляемые рекомпозиции 60–120 Гц в `AdaptiveAddressBar`, `EdgeSwipeNavigator` и `DownloadProgressPill`**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/components/AdaptiveAddressBar.kt:149-160`, `:325-345` (`shimmerProgress.value` читается в композиции)
    - `app/src/main/java/dev/purpose/serenade/ui/components/EdgeSwipeNavigator.kt:116-119` (`dragX.value` читается в композиции)
    - `app/src/main/java/dev/purpose/serenade/ui/components/DownloadProgressPill.kt:121-129`, `:161`, `:408` (`smoothProgress` читается в композиции)
  - **Как исправить:** Перенести чтение анимированных значений в `graphicsLayer {}`, `drawWithContent {}`, `Canvas {}` или `derivedStateOf` (для целых процентов).

- [x] **[P1] `BrowserScreen`: синхронный вызов `getElementRulesForHostSync` и `recentBlockedForActiveTab` на каждой рекомпозиции**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:650-655`
  - **Суть проблемы:** Параметры `SiteInfoSheet` вычисляются даже при `state.overlay != ActiveOverlay.SITE_INFO`.
  - **Как исправить:** Вычислять только при открытой шторке `SITE_INFO` с `remember(...)`.

- [x] **[P1] `PullToReloadContainer` срабатывает внутри вложенных CSS-контейнеров (`overflow-y: auto`)**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/PullToReloadContainer.kt:38-39`
  - **Суть проблемы:** Проверяется только внешний `scrollY`/`canScrollVertically(-1)` у `WebView`, но не вложенные прокручиваемые контейнеры.
  - **Как исправить:** Учитывать overscroll/scrollTop вложенного скролла либо ужесточить порог и зону активации.

- [x] **[P1] `BottomOmniboxSheet`: автозакрытие при моргании IME, гонка `requestFocus()`, лишний триггер тоста буфера обмена**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/BottomOmniboxSheet.kt:120`, `:128-137`, `:142-153`, `:175-184`, `:193-201`
  - **Суть проблемы:** Мёртвый `retainedText`; чтение `primaryClip` при каждом открытии вызывает системный тост Android 12+; один кадр `!isImeVisible` вызывает `dismissNow()`; `requestFocus()` после `withFrameNanos` может проглотиться в `runCatching`.
  - **Как исправить:** Удалить `retainedText`, проверять `primaryClipDescription` вместо чтения текста, убрать закрытие по одному кадру, запрашивать фокус после фактической композиции `BasicTextField`.

- [x] **[P2] Избыточные `ContentObserver` и синхронные binder-вызовы настроек анимации**
  - **Файлы и строки:**
    - `core-design/src/main/java/dev/purpose/serenade/design/theme/SereneMotion.kt:230-264` (`rememberMotionMode` регистрирует отдельный `ContentObserver` на каждый composable)
    - `core-design/src/main/java/dev/purpose/serenade/design/components/SereneGlassControls.kt:268`, `:351-352` (`SereneGlassSwitch` и `SereneGlassCheckbox` вызывают и `rememberMotionMode()`, и `rememberPrefersReducedMotion()` одновременно)
    - `core-design/src/main/java/dev/purpose/serenade/design/components/SereneTactileCapsule.kt:35-48` (`readReducedMotionSetting` делает `Settings.Global.getFloat` на каждое касание)
    - `app/src/main/java/dev/purpose/serenade/ui/components/SettingsScreen.kt:362`, `:419` (`rememberMotionMode()` вызывается внутри лямбд `Crossfade`/`LazyColumn`)
  - **Как исправить:** Наблюдать `ANIMATOR_DURATION_SCALE` один раз в `SerenadeTheme` и раздавать через `CompositionLocalProvider`.

- [x] **[P2] `SereneGlassSwitch`: захардкоженные `offset(x = ...)` без учёта RTL**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/components/SereneGlassControls.kt:228`
  - **Суть проблемы:** Размеры и смещения ползунка (`33.dp`/`27.dp`/`14.dp`/`20.dp`) ориентированы только на LTR.
  - **Как исправить:** Учитывать `LayoutDirection` или использовать выравнивание в `Box`.

- [x] **[P2] `Animatable` + `LaunchedEffect` + `delay(stagger)` на каждый элемент внутри `LazyColumn`/`LazyVerticalGrid`**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/components/PageTextExtractorSheet.kt:282-292`
    - `app/src/main/java/dev/purpose/serenade/ui/components/ArchiveSheet.kt:140-156`
    - `app/src/main/java/dev/purpose/serenade/ui/components/NewTabScreen.kt:96-109`
  - **Суть проблемы:** При скролле списков создаются десятки корутин и `Animatable` для появления строк.
  - **Как исправить:** Управлять стартовым reveal общим состоянием контейнера или ограничить анимацию первыми видимыми элементами без создания таймеров на прокрутку.

- [x] **[P2] Массовый хардкод английских строк (нарушение EN/RU локализации из `AGENTS.md` §2)**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserViewModel.kt:200`, `:209`, `:332`, `:335`, `:336`, `:401`, `:421`, `:426`, `:432`
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:381`, `:439`, `:541`, `:555`, `:602-604`, `:630`
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserFeatureActions.kt:129-135`
    - `app/src/main/java/dev/purpose/serenade/ui/controllers/DownloadsController.kt:69`, `:75`
    - `app/src/main/java/dev/purpose/serenade/ui/controllers/PageToolsController.kt:55`, `:58`, `:66`, `:73`
    - `app/src/main/java/dev/purpose/serenade/ui/controllers/SitePolicyController.kt:46`, `:66`, `:95`, `:98`
    - `app/src/main/java/dev/purpose/serenade/ui/controllers/UpdateController.kt:38`, `:49-53`, `:75`, `:83`, `:90`
    - `app/src/main/java/dev/purpose/serenade/ui/components/SettingsScreen.kt` (почти все заголовки, подписи и кнопки)
    - `app/src/main/java/dev/purpose/serenade/ui/components/SiteInfoSheet.kt` (`"protection paused"`, `"trackers hidden"`, `"https connection"`, `"not encrypted (http)"`, `"hide"`, `"rules (...)"`, `"zap"`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/FlagsDebugScreen.kt` (все заголовки и подписи)
    - `app/src/main/java/dev/purpose/serenade/ui/components/BrowserSheets.kt:146`, `:255`, `:316-322` (`"delete"`, `"mb"`, `"kb"`, `"b"`, сырой `status`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/ArchiveSheet.kt:85` (`"tabs"`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/ImageContextMenu.kt:126` (`"image"`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/PageTextExtractorSheet.kt:210`, `:402` (`"clear"`, `"w"`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/DepthStackTabSwitcher.kt:518`, `:532`, `:604`, `:610`, `:720`
    - `app/src/main/java/dev/purpose/serenade/ui/components/PrismMorphMenu.kt:327`, `:376`, `:405`, `:418`, `:465`
    - `app/src/main/java/dev/purpose/serenade/ui/components/AdaptiveAddressBar.kt:541`
    - `app/src/main/java/dev/purpose/serenade/ui/components/BottomOmniboxSheet.kt:460`
    - `app/src/main/java/dev/purpose/serenade/ui/components/DownloadProgressPill.kt:159-169`, `:469-472`
    - `feature-media/src/main/java/dev/purpose/serenade/media/pip/PipController.kt:299`, `:309`
    - `feature-media/src/main/java/dev/purpose/serenade/media/update/GitHubUpdateChecker.kt:91`, `:129`, `:134`, `:142`, `:159`, `:180`, `:190`
    - `feature-media/src/main/java/dev/purpose/serenade/media/download/DownloadOpener.kt:46`
    - `feature-media/src/main/java/dev/purpose/serenade/media/download/ImageActionHelper.kt:55`, `:64`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/WebViewSslPolicy.kt:49-56`
  - **Как исправить:** Вынести все пользовательские строки и `contentDescription` в `values/strings.xml` и `values-ru/strings.xml`.

- [x] **[P2] Повсеместный вызов `.lowercase()` / `.uppercase()` без `Locale.ROOT`**
  - **Файлы и строки:**
    - `core-adblock/src/main/java/dev/purpose/serenade/adblock/AdblockManager.kt:213`
    - `core-adblock/src/main/java/dev/purpose/serenade/adblock/BlockedEventLog.kt:23`
    - `core-adblock/src/main/java/dev/purpose/serenade/adblock/FilterListContentValidator.kt:33`
    - `core-adblock/src/main/java/dev/purpose/serenade/adblock/PhishingDomainCache.kt:15`, `:24`
    - `core-adblock/src/main/java/dev/purpose/serenade/adblock/RequestTypeMapper.kt:27`, `:41`, `:56`
    - `core-data/src/main/java/dev/purpose/serenade/data/repository/BrowserRepository.kt:162`, `:165`, `:170`, `:206`, `:249`, `:252`, `:265`
    - `core-data/src/main/java/dev/purpose/serenade/data/rules/ElementRuleManager.kt:12`, `:21`, `:54`, `:56`
    - `core-data/src/main/java/dev/purpose/serenade/data/search/UrlTrackingCleaner.kt:46`
    - `core-design/src/main/java/dev/purpose/serenade/design/components/SereneGlassToast.kt:330`, `:345`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/AutofillCredentialHelper.kt:12`, `:14`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/CosmeticScriptInstaller.kt:112`, `:114`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/HardenedWebSettings.kt:198`, `:215`, `:246`, `:253`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/PopupGuardPolicy.kt:23`, `:36`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/SerenadeWebViewClient.kt:76`, `:112`, `:128`, `:146`, `:198`, `:224`, `:240`, `:353`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/WebViewSslPolicy.kt:30-31`, `:46`
    - `feature-media/src/main/java/dev/purpose/serenade/media/download/DownloadOpener.kt:76`, `:80`, `:84`
    - `feature-media/src/main/java/dev/purpose/serenade/media/download/ImageActionHelper.kt:178`
    - `feature-media/src/main/java/dev/purpose/serenade/media/update/GitHubUpdateChecker.kt:287`
    - `app/src/main/java/dev/purpose/serenade/MainActivity.kt:136`
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserViewModel.kt:357`, `:401`, `:405`, `:414`, `:423`, `:431`
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:316`, `:439`
    - `app/src/main/java/dev/purpose/serenade/ui/controllers/UpdateController.kt:50`
    - `app/src/main/java/dev/purpose/serenade/ui/components/SerenadeWebViewHost.kt:142`, `:172`, `:181`
    - `app/src/main/java/dev/purpose/serenade/ui/components/AdaptiveAddressBar.kt:471`
    - `app/src/main/java/dev/purpose/serenade/ui/components/ArchiveSheet.kt:93`, `:121`
    - `app/src/main/java/dev/purpose/serenade/ui/components/BrowserDialogs.kt:109`, `:181`
    - `app/src/main/java/dev/purpose/serenade/ui/components/BrowserSheets.kt:85`
    - `app/src/main/java/dev/purpose/serenade/ui/components/DepthStackTabSwitcher.kt:518`
    - `app/src/main/java/dev/purpose/serenade/ui/components/DownloadProgressPill.kt:369`
    - `app/src/main/java/dev/purpose/serenade/ui/components/FlagsDebugScreen.kt:154`
    - `app/src/main/java/dev/purpose/serenade/ui/components/ImageContextMenu.kt:225`, `:333`
    - `app/src/main/java/dev/purpose/serenade/ui/components/NewTabScreen.kt:94-95` (`.uppercase()`)
    - `app/src/main/java/dev/purpose/serenade/ui/components/PageTextExtractorSheet.kt:129`, `:396`, `:421`
    - `app/src/main/java/dev/purpose/serenade/ui/components/SettingsScreen.kt:449`
    - `app/src/main/java/dev/purpose/serenade/ui/components/SiteInfoSheet.kt:221`
    - `app/src/main/java/dev/purpose/serenade/ui/components/UpdateDialog.kt:95`, `:101`
  - **Как исправить:** Заменить на `.lowercase(Locale.ROOT)` / `.uppercase(Locale.ROOT)` для всех доменов, схем, идентификаторов и ключей (и `Locale.getDefault()` там, где нужен локализованный регистр UI).

- [x] **[P2] `SettingsScreen`: регистрозависимая проверка URL кастомного фильтра**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/SettingsScreen.kt:340`
  - **Суть проблемы:** `normalized.startsWith("https://") || normalized.startsWith("http://")` отклоняет `HTTPS://` и допускает `http://`.
  - **Как исправить:** Использовать `ignoreCase = true` и предпочитать `https://`.

- [x] **[P3] `SiteInfoSheet`: мёртвая ветка в `statusSubtitle`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/SiteInfoSheet.kt:131-137`
  - **Суть проблемы:** `statusSubtitle` вычисляет `"$blockedCount trackers hidden"`, но при `!relaxed && hasBlocked` используется отдельная ветка с `SereneDigitCounter`.
  - **Как исправить:** Убрать неиспользуемое вычисление.

---

## 8. Анимации, физика, жесты и AGSL-шейдеры

- [x] **[P1] `DepthStackTabSwitcher`: устаревший список `tabs` в `pointerInput(tabs.size)`, ложный дифф `closedTabIds` и `asImageBitmap()` в композиции**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/DepthStackTabSwitcher.kt:140-156`, `:238-256`, `:412-426`, `:492`, `:552`
  - **Суть проблемы:** `LaunchedEffect(tabs)` смешивает смену Normal/Private с закрытием вкладок; `pointerInput(tabs.size)` захватывает устаревший `tabs` при переключении пространства с тем же числом вкладок; `reverseIdx` использует внешний `tabs.size` вместо `spaceList.size`; `thumb.asImageBitmap()` вызывается на каждой рекомпозиции; `isInteractive` разрешает клик по скрытой карте на глубине `d <= 4.2f`.
  - **Как исправить:** Использовать `rememberUpdatedState(tabs)` / ключ `pointerInput(tabs, isPrivateMode)`, внутри `AnimatedContent` брать `spaceList.size`, кэшировать `thumb.asImageBitmap()`.

- [x] **[P1] `LiquidGlassLens`: деление на ноль (`normalize(0)`) и `NaN` в центре шейдера**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/theme/LiquidGlassLens.kt:34`, `:38`, `:68`, `:76`
  - **Суть проблемы:** `normalize(p + float2(0.0001))` даёт `NaN` в точном центре линзы/блика. Также есть мёртвая арифметика `halfSize * 0.0 +` на `:38`.
  - **Как исправить:** Безопасная нормализация через проверку `length(v) > 1e-4`.

- [x] **[P1] Стартовый скачок высоты `sheetHeightPx = 1f` в плавающих шторках**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/components/PrismMorphMenu.kt:122`, `:190`
    - `app/src/main/java/dev/purpose/serenade/ui/components/SiteInfoSheet.kt:102`
    - `app/src/main/java/dev/purpose/serenade/ui/components/ImageContextMenu.kt:87`
  - **Суть проблемы:** До первого `onSizeChanged` высота равна `1f`, поэтому на первом кадре анимации появления шторка прыгает с некорректным `hiddenOffset`.
  - **Как исправить:** Инициализировать реалистичным fallback в px либо анимировать через долю измеренной высоты.

- [x] **[P2] `EdgeSwipeNavigator`: жёсткие пиксели вместо `dp` и аллокация `Path()` в `Canvas`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/EdgeSwipeNavigator.kt:126-130`, `:140`
  - **Суть проблемы:** `-22f + progress * 30f` в сырых px; `Path()` пересоздаётся на каждом кадре.
  - **Как исправить:** Перевести в `dp.toPx()` и вынести `Path` в `remember`.

- [x] **[P2] `BrowserScreen`: не сбрасывается `outgoingTab` при открытии overlay посреди свайпа вкладок**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:269-279`
  - **Суть проблемы:** `outgoingTab` и `outgoingDelta` очищаются только в ветке `if (state.isInPipMode)`.
  - **Как исправить:** Сбрасывать их и при `state.overlay != ActiveOverlay.NONE`.

- [x] **[P2] `MainActivity`: `window.__serenadeMotionMode` обновляется только у текущей вкладки**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/MainActivity.kt:135-141`
  - **Суть проблемы:** Остальные живые вкладки в пуле остаются со старым режимом анимаций.
  - **Как исправить:** Рассылать обновление во все живые WebView в `webViewPool`.

- [x] **[P2] `BrowserScreen`: прямое обращение к `SereneMotionState.scaledStiffness` вместо `SereneMotion`**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:496-507`
  - **Суть проблемы:** Пружины `topBarInsetDp`/`bottomBarInsetDp` конструируются вручную через `SereneMotionState.scaledStiffness(...)`.
  - **Как исправить:** Переиспользовать константы/фабрику из `SereneMotion`.

- [x] **[P3] `DampedSpring` в `PrismPopupPhysics`: передемпфированная пружина использует формулу критического затухания**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/theme/PrismPopupPhysics.kt:175-182`
  - **Суть проблемы:** Ветка `else` обрабатывает `dampingRatio > 1.0` по формуле `dampingRatio == 1.0`.
  - **Как исправить:** Добавить отдельную аналитическую ветку для `dampingRatio > 1.0`.

- [x] **[P3] `FlagsDebugScreen`: мутация глобального `SereneMotionState.debugSpeedScale` без гарантированного обновления кэшированных пружин**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/components/FlagsDebugScreen.kt:106`
  - **Суть проблемы:** Прямое изменение глобального поля не триггерит рекомпозицию экранов, уже создавших `spring(...)`.
  - **Как исправить:** Хранить `debugSpeedScale` в `MutableState` или раздавать через `CompositionLocal`.

---

## 9. Сборка, R8/ProGuard и надёжность

- [x] **[P2] `app/proguard-rules.pro` не сохраняет классы `ContentBridge` явно**
  - **Файлы и строки:** `app/proguard-rules.pro:1-38`
  - **Суть проблемы:** `ContentBridge` передаёт лямбду (сгенерированный класс), а не именованную реализацию `WebMessageListener`.
  - **Как исправить:** Явно сохранить `dev.purpose.serenade.engine.ContentBridge*` и `@Serializable`-модели (`CosmeticResources`, `PipPrepareResult` и др.).

- [x] **[P2] `TabSessionController.closeTab` «undo» теряет историю и скролл закрытой вкладки**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/TabSessionController.kt:116-127`
  - **Суть проблемы:** «Undo» вызывает `openNewTab(target.url, isPrivate = false)` с новым `id` без восстановления истории/состояния `WebView`.
  - **Как исправить:** Сохранять `WebView.saveState` Bundle в короткоживущем буфере undo для последней закрытой вкладки.

- [x] **[P2] `UpdateController`: захардкоженный fallback repo slug**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/controllers/UpdateController.kt:42`
  - **Суть проблемы:** `repoSlugOrUrl.ifBlank { "Purpose-arch/serenade" }` зашивает репозиторий в код.
  - **Как исправить:** Брать slug исключительно из `BuildConfig.GITHUB_REPO_SLUG` (и показывать ошибку конфигурации, если он пуст).

- [x] **[P3] Запуск `scope.launch` / `UNDISPATCHED` на каждое событие перетаскивания (120 Гц)**
  - **Файлы и строки:**
    - `app/src/main/java/dev/purpose/serenade/ui/BrowserScreen.kt:132-135`
    - `app/src/main/java/dev/purpose/serenade/ui/components/DepthStackTabSwitcher.kt:277`
    - `app/src/main/java/dev/purpose/serenade/ui/components/PrismMorphMenu.kt:238`
    - `app/src/main/java/dev/purpose/serenade/ui/components/BottomOmniboxSheet.kt:287`
    - `app/src/main/java/dev/purpose/serenade/ui/components/DownloadProgressPill.kt:237`
    - `app/src/main/java/dev/purpose/serenade/ui/components/ArchiveSheet.kt:189`
    - `core-design/src/main/java/dev/purpose/serenade/design/components/SereneTactileCapsule.kt:238-246`
  - **Суть проблемы:** На каждый drag-сэмпл создаётся новая корутина только для вызова `snapTo(...)`.
  - **Как исправить:** Обновлять `MutableFloatState`/канал напрямую в `pointerInput` scope без `launch` на каждый кадр.

---

## 10. Дополнительный проход (оставшиеся файлы и мелочи)

- [x] **[P1] `AnimatedReloadStopIcon`: инвертированное условие `rotationZ` — иконка загрузки никогда не вращается**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/icons/SerenadeAnimatedIcons.kt:48-61`, `:79-83`
  - **Суть проблемы:** При `isLoading == true` запускается `rememberInfiniteTransition` для `spinAngle`, но на `:82` задано `rotationZ = if (loading) 0f else spinAngle`. Во время загрузки угол сбрасывается в `0f`, а при `loading == false` `spinAngle` равен `0f`. В результате бесконечная анимация зря крутится на главном потоке, а вращения нет.
  - **Как исправить:** Либо вращать иконку `Reload` во время загрузки (`if (!loading) spinAngle else 0f` при пересмотре логики Stop/Reload), либо убрать `rememberInfiniteTransition` при отображении крестика `Stop`.

- [x] **[P2] `CustomSearchEngineStore.setBang` не валидирует схему URL**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/search/CustomSearchEngineStore.kt:44-50`
  - **Суть проблемы:** В отличие от `addOrUpdateEngine()` (`:26-30`), метод `setBang()` проверяет только наличие `%s`, позволяя сохранить bang со схемой `javascript:`/`file:`/`content:`.
  - **Как исправить:** Добавить проверку `startsWith("https://", ignoreCase = true) || startsWith("http://", ignoreCase = true)` (предпочтительно только `https://`).

- [x] **[P2] `app/build.gradle.kts` и CI: молчаливый fallback release-сборки на debug keystore**
  - **Файлы и строки:** `app/build.gradle.kts:49-53`, `.github/workflows/build.yml:87-95`
  - **Суть проблемы:** При пустом `KEYSTORE_PATH` (или отсутствующем секрете `KEYSTORE_B64` в CI) `buildTypes.release` молча использует `signingConfigs.getByName("debug")`.
  - **Как исправить:** В release-сборках (и особенно в CI по тегу `v*`) падать с явной ошибкой, если keystore не настроен.

- [x] **[P2] `network_security_config.xml`: открытый `cleartextTrafficPermitted="true"` на уровне `<base-config>`**
  - **Файлы и строки:** `app/src/main/res/xml/network_security_config.xml:3-11`
  - **Суть проблемы:** Разрешён незашифрованный HTTP для всего приложения; ограничение `cleartextTrafficPermitted="false"` задано только для `github.com` и `githubusercontent.com`. Для общего браузера это может быть нужно для `http://`-сайтов в WebView, но ослабляет собственные `OkHttp`-клиенты при случайном пропуске проверки схемы.
  - **Как исправить:** Явно проверять `https://` во всех внутренних `OkHttp`-клиентах (`FilterUpdateWorker`, `GitHubUpdateChecker`, `ImageActionHelper`) и отключить `followSslRedirects`.

- [x] **[P2] `BookmarkHtmlCodec`: неполный парсинг кавычек и HTML-сущностей**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/search/BookmarkHtmlCodec.kt:11`, `:49-53`
  - **Суть проблемы:** `LINK_REGEX` (`:11`) распознаёт только двойные кавычки `HREF="..."`, игнорируя `HREF='...'` и атрибуты без кавычек. `unescapeHtml()` (`:49-53`) декодирует только `&quot;`, `&lt;`, `&gt;`, `&amp;` (пропуская `&#39;`, `&apos;` и числовые сущности).
  - **Как исправить:** Расширить регулярное выражение на одинарные кавычки и добавить декодирование `&#39;`, `&apos;` и числовых сущностей (`&#...;`, `&#x...;`).

- [x] **[P3] `BrowserUiState.activeTab`: потенциальный `NoSuchElementException` при пустом списке вкладок**
  - **Файлы и строки:** `app/src/main/java/dev/purpose/serenade/ui/BrowserUiState.kt:55-58`
  - **Суть проблемы:** Fallback `tabs.first()` бросит `NoSuchElementException`, если в промежуточном состоянии список `tabs` окажется пустым.
  - **Как исправить:** Использовать `tabs.firstOrNull() ?: BrowserTab()` (или гарантировать непустоту инвариантом в `TabSessionController`).

- [x] **[P3] `ConcurrentHashMap` без лимита размера и фоновой очистки просроченных записей**
  - **Файлы и строки:**
    - `core-engine/src/main/java/dev/purpose/serenade/engine/UserscriptDependencyCache.kt:19`, `:38-41`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/WebInterferenceDetector.kt:16`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/AdClickAllowlistPolicy.kt:12`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/AutoconsentReloadLoopDetector.kt:13`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/CookiesControlStore.kt:12`
  - **Суть проблемы:** Карты накапливают записи по каждому уникальному URL/хосту; устаревшие элементы удаляются только лениво при повторном обращении к тому же ключу.
  - **Как исправить:** Ввести верхний лимит (LRU/eviction) или периодическую очистку просроченных ключей.

- [x] **[P3] Вызовы `.lowercase()` без `Locale.ROOT` в оставшихся модулях**
  - **Файлы и строки:**
    - `core-engine/src/main/java/dev/purpose/serenade/engine/UserscriptMetadataParser.kt:44`, `:52`
    - `core-engine/src/main/java/dev/purpose/serenade/engine/WebInterferenceDetector.kt:20`, `:35`, `:49`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/BrowserProfileStore.kt:16`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/SitePolicy.kt:30`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/SitePermissionStore.kt:31`, `:45`, `:57`
    - `core-data/src/main/java/dev/purpose/serenade/data/policy/UserElementRuleCodec.kt:11`
    - `core-data/src/main/java/dev/purpose/serenade/data/search/CustomSearchEngineStore.kt:31`, `:36`, `:40`, `:42`, `:45`, `:52`, `:61`
    - `core-data/src/main/java/dev/purpose/serenade/data/search/SearchResolver.kt:23`, `:28`, `:83`, `:93`, `:103`
    - `core-data/src/main/java/dev/purpose/serenade/data/search/SuggestionCombiner.kt:23`, `:30`, `:31`
    - `core-design/src/main/java/dev/purpose/serenade/design/components/SereneExpressiveGroup.kt:124`, `:132`, `:163`, `:178`, `:274`, `:283`
  - **Суть проблемы:** Без `Locale.ROOT` возможна некорректная нормализация доменов/идентификаторов в турецкой локали (`I` → `ı`).
  - **Как исправить:** Заменить на `.lowercase(Locale.ROOT)` (для UI-текста — `Locale.getDefault()`).

- [x] **[P3] Хардкод английских `contentDescription` в `core-design`**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/icons/SerenadeAnimatedIcons.kt:79`, `:117`, `:151`, `:196`, `:245`, `:283`, `core-design/src/main/java/dev/purpose/serenade/design/components/SereneExpressiveGroup.kt:118`
  - **Суть проблемы:** Строки `"stop"`, `"reload"`, `"remove bookmark"`, `"secure connection"`, `"copy"`, `"page text"`, `"element picker"`, `"back"` захардкожены по-английски.
  - **Как исправить:** Передавать локализованный `contentDescription` параметром из строковых ресурсов.

- [x] **[P3] `SereneTheme`: прямая мутация глобального состояния внутри `@Composable`**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/theme/SereneTheme.kt:182`
  - **Суть проблемы:** `SereneMotionState.preset = animationPreset` выполняется напрямую в теле композиции (побочный эффект).
  - **Как исправить:** Обёрнуть в `SideEffect { SereneMotionState.preset = animationPreset }` либо передавать через `CompositionLocal`.

- [x] **[P3] `SereneExpressiveGroup`: устаревший комментарий про `10.dp` радиус**
  - **Файлы и строки:** `core-design/src/main/java/dev/purpose/serenade/design/components/SereneExpressiveGroup.kt:51`, `:187-190`
  - **Суть проблемы:** KDoc указывает `10.dp corner radius`, тогда как `IosGroupShape` задан как `RoundedCornerShape(24.dp)`.
  - **Как исправить:** Обновить KDoc.

- [x] **[P3] `SitePermissionStore`: решения о разрешениях сайтов не сохраняются на диск**
  - **Файлы и строки:** `core-data/src/main/java/dev/purpose/serenade/data/policy/SitePermissionStore.kt:27`
  - **Суть проблемы:** `decisions = ConcurrentHashMap<...>()` хранится только в RAM и теряется при перезапуске процесса.
  - **Как исправить:** Подключить персистенцию через Room или DataStore при использовании этого стора.

- [x] **[P3] Избыточный fallback repo slug в `UpdateController`**
  - **Файлы и строки:** `app/build.gradle.kts:23-27`, `app/src/main/java/dev/purpose/serenade/ui/controllers/UpdateController.kt:42`
  - **Суть проблемы:** `BuildConfig.GITHUB_REPO_SLUG` уже по умолчанию выставляется в `"Purpose-arch/serenade"` в Gradle, поэтому ручной fallback в `UpdateController` дублирует конфигурацию.
  - **Как исправить:** Убрать дублирующий литерал из `UpdateController.kt`.

---

## Область проверки и ограничения

- **Полностью проверенные файлы:**
  - Конфигурация, CI и Rust: `AGENTS.md`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `feature-media/src/main/AndroidManifest.xml`, `app/proguard-rules.pro`, `app/src/main/res/xml/network_security_config.xml`, `app/src/main/res/xml/file_paths.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/main/res/xml/shortcuts.xml`, `.github/workflows/build.yml`, `.github/workflows/ci.yml`, `rust/adblock-jni/src/lib.rs`, `rust/adblock-jni/src/list_preparser.rs`, `rust/adblock-jni/src/bin/build_snapshot.rs`.
  - Ресурсы: проверен паритет `app/src/main/res/values/strings.xml` и `app/src/main/res/values-ru/strings.xml` (45 EN / 45 RU, пропусков нет).
  - JS-ассеты: `blob_download_hook.js`, `dominant_color.js`, `element_picker.js`, `gm_polyfill.js`, `page_text_extractor.js`, `pip_hook.js`, `privacy_shield.js`, `spa_observer.js`, `unpicker.js` (все JS-файлы в `core-engine/src/main/assets/js/`).
  - `core-adblock`: `AdblockManager.kt`, `AdblockNativeBridge.kt`, `AdblockSnapshotLoader.kt`, `BlockedEventLog.kt`, `BlockedResponse.kt`, `FilterListContentValidator.kt`, `FilterUpdateWorker.kt`, `PhishingDomainCache.kt`, `PreloadResult.kt`, `RequestTypeMapper.kt`.
  - `core-data`: `SerenadeDatabase.kt`, `Daos.kt`, `Entities.kt`, `BrowserPreferences.kt`, `BrowserRepository.kt`, `ElementRuleManager.kt`, `UrlTrackingCleaner.kt`, `AdClickAllowlistPolicy.kt`, `AutoDataClearingPolicy.kt`, `AutoconsentReloadLoopDetector.kt`, `BrowserProfileStore.kt`, `CookiesControlStore.kt`, `SitePermissionStore.kt`, `SitePolicy.kt`, `UserAgentPolicy.kt`, `UserElementRuleCodec.kt`, `BookmarkHtmlCodec.kt`, `CustomSearchEngineStore.kt`, `SearchResolver.kt`, `SuggestionCombiner.kt`.
  - `core-design`: `RuntimeShaderCache.kt`, `LiquidGlassLens.kt`, `PrismPopupPhysics.kt`, `SereneMotion.kt`, `AdaptiveColorUtils.kt`, `SereneGlassControls.kt`, `SereneGlassToast.kt`, `SereneTactileCapsule.kt`, `SereneExpressiveGroup.kt`, `SereneMicroMotion.kt`, `SerenadeAnimatedIcons.kt`, `SerenadeIcons.kt`, `BlurGradientMask.kt`, `SereneGlass.kt`, `SereneHaptics.kt`, `SerenePhysics.kt`, `SereneTheme.kt`, `SereneTokens.kt`, `SpringPresets.kt`, `TabFanGeometry.kt`.
  - `core-engine`: `AppExitDiagnostics.kt`, `AutofillCredentialHelper.kt`, `ContentBridge.kt`, `CosmeticScriptInstaller.kt`, `EngineBootstrap.kt`, `HardenedWebSettings.kt`, `HttpsUpgradeCache.kt`, `PopupGuardPolicy.kt`, `SerenadeWebChromeClient.kt`, `SerenadeWebViewClient.kt`, `ThumbnailCache.kt`, `UserscriptInjector.kt`, `UserscriptDependencyCache.kt`, `UserscriptMetadataParser.kt`, `WebViewPool.kt`, `WebViewSslPolicy.kt`, `PipAspectRatio.kt`, `PredictiveBackCoordinator.kt`, `RefreshLinkTarget.kt`, `TabModels.kt`, `WebInterferenceDetector.kt`.
  - `feature-media`: `BackgroundMediaService.kt`, `BlobDownloadSaver.kt`, `DownloadOpener.kt`, `DownloadRedirectInterceptor.kt`, `DownloadWorker.kt`, `GitHubUpdateChecker.kt`, `ImageActionHelper.kt`, `MediaHub.kt`, `PipController.kt`, `TextFileSaver.kt`.
  - `app`: `IncomingLinkExtractor.kt`, `IntentReceiverActivity.kt`, `MainActivity.kt`, `SerenadeCustomTabsService.kt`, `BrowserFeatureActions.kt`, `BrowserScreen.kt`, `BrowserUiState.kt`, `BrowserViewModel.kt`, `BrowserDialogQueue.kt`, `DownloadsController.kt`, `PageToolsController.kt`, `PredictiveBackState.kt`, `SitePolicyController.kt`, `TabSessionController.kt`, `UpdateController.kt`, `AdaptiveAddressBar.kt`, `ArchiveSheet.kt`, `BottomOmniboxSheet.kt`, `BrowserDialogs.kt`, `BrowserSheets.kt`, `DepthStackTabSwitcher.kt`, `DownloadProgressPill.kt`, `EdgeSwipeNavigator.kt`, `FlagsDebugScreen.kt`, `ImageContextMenu.kt`, `NewTabScreen.kt`, `PageTextExtractorSheet.kt`, `PrismMorphMenu.kt`, `PullToReloadContainer.kt`, `SerenadeWebViewHost.kt`, `SettingsScreen.kt`, `SheetNavigationHost.kt`, `SiteInfoSheet.kt`, `UpdateDialog.kt`.
- **Честный статус верификации:** Сборка и тесты (`./gradlew testDebugUnitTest`, `cargo test`, `cargo ndk`, тест на устройстве) в рамках этого аудита **не запускались**, так как изменялся только файл документации `FIXME.md`.
