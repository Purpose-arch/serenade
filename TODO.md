# Serenade — Master Animation & Motion Architecture + TODO

> Единая хореография движения для **всего** приложения Serenade: от нажатия на кнопку до морфинга меню, переходов вкладок, синхронизации клавиатуры, Liquid Glass и JS-оверлеев внутри WebView. Цель — чтобы каждый элемент ощущался частью **одного физического объекта**, а не набором разных анимаций.
>
> **Ключевые принципы:**
> - **End-to-end реализация:** каждый пункт — законченное поведение в проде (физика + прерывание с сохранением скорости + `FULL`/`REDUCED`/`OFF` + хаптика + zero-jank).
> - **Один источник истины:** все пружины, кривые, задержки и радиусы живут в `core-design/.../design/theme/`. Сейчас в коде сосуществуют 4 несогласованные системы (`SpringPresets.kt`, `SereneMotion.kt`, `SerenePhysics.kt`, `PrismPopupPhysics.kt`) — устраняем расхождение в первую очередь.
> - **Реальный `rememberPrefersReducedMotion()`:** сейчас `SereneMotion.kt` схлопывает `REDUCED` и `OFF` в один `Boolean` и читает `ANIMATOR_DURATION_SCALE` один раз в `remember(context)` без `ContentObserver`.

---

## 0. Единая хореография (Motion Spec — чтобы всё сочеталось идеально)

### 0.1. Единая семья пружин (5 архетипов — больше не нужно)

Все пружины ниже — **единственные** допустимые значения. Любая новая анимация выбирает архетип по физической массе элемента, а не подбирает случайные числа:

| Архетип | Stiffness / Damping (`ζ`) | Время оседания (~98%) | Физический образ | Где используется |
|---|---:|---:|---|---|
| **`Touch` (палец / отклик)** | `620f` / `0.80f` | ~170 ms | Мгновенный микро-отклик без «ваты» | `press scale`, segmented pill, toggle, checkbox, slider thumb, close button |
| **`Morph` (трансформация формы)** | `440f` / `0.78f` | ~240 ms | Упругий перелив жидкого стекла | `PrismMorphMenu` open, `AdaptiveAddressBar ↔ Omnibox`, `DownloadProgressPill`, `SereneGlassToast`, `element_picker.js` morph |
| **`Spatial` (перемещение / глубина)** | `320f` / `0.86f` | ~320 ms | Уверенный вес карточки и окна | `DepthStackTabSwitcher`, `SheetNavigationHost` / `BrowserSheets`, `ArchiveSheet`, `ImageContextMenu`, `SettingsScreen` push |
| **`Settle` (закрытие / возврат)** | `480f` / `0.90f` | ~210 ms | Быстрое, спокойное и чистое завершение | **Все** обратные/закрывающие переходы, return-arc в `PrismPopupPhysics`, cancel swipe, collapse оверлеев |
| **`Ambient` (оптика / цвет)** | `300f` / `0.94f` (или `tween 280–420ms`) | ~360 ms | Мягкий свет без отскока | `ThemePreset` crossfade, `dominant_color.js` tint, `BlurGradientMask`, `LiquidGlassLens` specular |

**Правило асимметрии «Вход vs Выход»:**
- Вход (`Enter`): мягче, чуть живее (`ζ = 0.78–0.86`). Контент появляется с задержкой `12–16%` от хода оболочки (`scale 0.92 → 1.0`, `alpha 0 → 1`).
- Выход (`Exit`): быстрее на `25–30%` и спокойнее (`ζ = 0.88–0.92`, без заметного overshoot). Контент исчезает в первые `45%` хода, оболочка закрывается следом.

**Правило сохранения скорости (Interruptibility):**
- Никогда не вызывать `snapTo`/`jumpTo` при перехвате пальцем и не сбрасывать `velocity = 0f` при смене `target`.
- Для непрерывных жестов (`DockSpring` в `SerenePhysics.kt`, `Animatable` в Compose) — прямой handoff `velocity` из `VelocityTracker` в `animateTo(..., initialVelocity = v)`.

### 0.2. Каскад (Stagger) и ритм

- **Stagger шаг:** `22–30 ms` между соседними элементами (строки меню, ярлыки NTP, карточки архива).
- **Потолок каскада:** максимум `6` элементов (~`160 ms` суммарной задержки). Элементы 7+ появляются вместе с 6-м, чтобы список не казался «вязким».
- **Никакого stagger на выходе:** при закрытии все элементы уходят синхронно, чуть раньше оболочки.

### 0.3. Концентрическая геометрия и оптическая связность

- `R_inner = max(10.dp, R_outer - padding)` во **всех** вложенных контейнерах (Composer, `PrismMorphMenu`, `SiteInfoSheet`, `element_picker.js`, `unpicker.js`).
- Во время морфинга (`capsule → card → fullscreen`): радиус анимируется **быстрее** ширины/высоты (`cornerSpring` ≈ `stiffness × 1.12`, `ζ + 0.04`), чтобы углы не «зажёвывались» и не превращались в квадрат в середине пути.
- Точка трансформации (`TransformOrigin`) всегда привязана к центру кнопки-триггера.

### 0.4. Z-слои и глубина (чтобы слои не дрались)

| Уровень | Слой | Глубина при открытии слоя выше |
|---:|---|---|
| 0 | `SerenadeWebViewHost` / `NewTabScreen` | При шите/меню: `scale 1.0 → 0.94`, `corner 0 → 24.dp`, `dim 0 → 0.38` |
| 1 | `AdaptiveAddressBar` + `SquigglyProgressSpec` + `PullToReloadContainer` | Скрывается/уходит мягко при входе в Tab Switcher или полноэкранное видео |
| 2 | `DepthStackTabSwitcher` | Полностью перекрывает уровень 0–1 через shared-element |
| 3 | `BottomOmniboxSheet` / `SheetNavigationHost` / `BrowserSheets` | При открытии диалога поверх: `scale → 0.97`, лёгкий `dim` |
| 4 | `PrismMorphMenu` / `ImageContextMenu` | Своя мягкая подложка + локальный `TransformOrigin` |
| 5 | `BrowserDialogs` / `UpdateDialog` | Строгая очередь `BrowserDialogQueue` (никогда два сразу) |
| 6 | `DownloadProgressPill` / `SereneGlassToast` | Всегда поверх, не блокируют жесты под собой |
| 7 | WebView JS оверлеи (`element_picker.js`, `unpicker.js`, `find_scan.js`) | Зеркалят уровень 4–6 внутри DOM с тем же `R_outer = 24px / R_inner = 14px` |

### 0.5. Арбитраж жестов (чтобы свайпы никогда не конфликтовали)

- **Lock-on направление:** первые `8.dp` свайпа фиксируют ось (`|dx| > |dy| * 1.25` → горизонтальный, иначе вертикальный).
- **Горизонтальный edge-swipe назад/вперёд** имеет приоритет в полосе `0..24.dp` от левого/правого края, уступая только системному Predictive Back.
- **Pull-to-reload** активен только при `scrollY == 0` и только когда не открыт шит, меню или `element_picker.js`.
- **IME-приоритет:** во время `WindowInsetsAnimationCallback` для клавиатуры `BarHidePlan` замораживается, чтобы адресная строка не прыгала от двух контроллеров сразу.
- **Абсолютная резина (`rubberBand`):** одна функция в `SerenePhysics.kt` (`0.55f` сопротивление) для всех перетягиваний.

### 0.6. Единая матрица хаптики (`SereneHaptics.kt`)

| Событие | Константа | Cooldown | Когда срабатывает |
|---|---|---:|---|
| Переключение тумблера / приватного режима | `TOGGLE_ON` / `TOGGLE_OFF` | `60 ms` | Ровно на середине хода бегунка (`progress = 0.5`) |
| Сегмент / блокировка узла в `element_picker` | `SEGMENT_TICK` | `45 ms` | В момент пересечения границы сегмента / смены DOM-узла |
| Порог `PullToReload` / закрытия вкладки | `GESTURE_START` / `GESTURE_END` | `120 ms` | Один раз при переходе порога (с гистерезисом `±12%`) |
| Подтверждение / удаление / сохранение | `CONFIRM` | `120 ms` | На фазе оседания (`Settle`) |
| Ошибка / отказ / пустой невалидный ввод | `REJECT` | `150 ms` | Синхронно с первым пиком `error shake` |

### 0.7. Деградация `AnimationPreset` (единая для Kotlin и JS)

| Параметр | `FULL` | `REDUCED` | `OFF` |
|---|---|---|---|
| Перемещение (`translation` / `slide`) | Пружина из таблицы 0.1 | Выключено (`0.dp`) | Мгновенно (`snap`) |
| Масштаб (`scale` / `press` / `bounce`) | Полный (`0.96–1.03`) | Выключено (`1.0`) | Мгновенно |
| Прозрачность (`alpha` / `crossfade`) | Полная | `tween 140 ms EaseOut` | Мгновенно |
| Liquid Glass blur / specular | Живой AGSL / `haze` | Статичный полупрозрачный слой | Статичный `GRAPHITE` / плотный фон |
| JS `element_picker` / `unpicker` | WAAPI + spring-bezier | `opacity 120 ms` | `transition: none` |

### 0.8. Паритет Kotlin ↔ WebView JS (`cubic-bezier`)

| Архетип Kotlin | Эквивалент CSS / WAAPI |
|---|---|
| `Touch` (`620 / 0.80`) | `cubic-bezier(0.20, 0.96, 0.30, 1.00)` · `190ms` |
| `Morph` (`440 / 0.78`) | `cubic-bezier(0.22, 1.06, 0.36, 1.00)` · `280ms` |
| `Spatial` (`320 / 0.86`) | `cubic-bezier(0.22, 1.00, 0.36, 1.00)` · `340ms` |
| `Settle` (`480 / 0.90`) | `cubic-bezier(0.28, 1.00, 0.42, 1.00)` · `210ms` |

---

## 1. Единая физика движения и motion-токены (`core-design/.../design/theme/`)

- [x] **[P0]** Объединить 4 текущие несогласованные таблицы (`SpringPresets.kt`, `SereneMotion.kt`, `SerenePhysics.kt`, `PrismPopupPhysics.kt`) вокруг 5 архетипов из раздела 0.1 (`Touch`, `Morph`, `Spatial`, `Settle`, `Ambient`). Убрать расхождение между `SpringPresets.PrismPopup` (`500/0.72`) и `PrismPopupPhysics.openSpring` (`390/0.76`).
- [x] **[P0]** Исправить `SereneMotion.kt`: разделить `AnimationPreset.REDUCED` и `AnimationPreset.OFF` (ввести `SereneMotionMode` enum + `rememberMotionMode()`) и подписаться на `Settings.Global.ANIMATOR_DURATION_SCALE` через `ContentObserver` в `DisposableEffect`, чтобы смена системной настройки применялась без перезапуска.
- [x] **[P0]** Добавить в `SerenePhysics.kt` единую утилиту `animateRetargetable` / velocity-handoff хелпер для `Animatable` и `DockSpring`, гарантирующий сохранение скорости при прерывании жеста.
- [x] **[P1]** Обновить `SereneHaptics.kt`: добавить глобальный флаг `enabled`, таблицу cooldown (из раздела 0.6), `performSereneErrorShake()` и `performSereneDownloadDone()`.
- [x] **[P1]** Вынести единую константу `StaggerStepMs = 24`, `StaggerMaxCount = 6`, `ExitFadeFraction = 0.45f`, `CornerLeadMultiplier = 1.12f` в `SereneMotion.kt` и использовать их во всех списках, меню и JS-мосте.
- [x] **[P2]** Добавить `debug`-множитель скорости анимаций (`1x` / `0.5x` / `0.25x`) в `FlagsDebugScreen.kt` для визуальной инспекции стыков, углов и оседания пружин.

---

## 2. Liquid Glass, блюр и шейдерные анимации (`core-design/.../design/theme/`)

- [x] **[P0]** Довести `BackdropPipeline.kt` и `SereneGlass.kt` до живого преломляющего стекла на Android 12+/13+ без мерцания при скролле, изменении высоты и смене темы (раздельные чистые пути для `ThemePreset.GRAPHITE` и `ThemePreset.GLASS`). *Референс: `AndroidLiquidGlass`, `BlurUIKit`, `chrisbanes/haze`, `GetStream/awesome-liquid-glass`.*
- [x] **[P1]** Анимировать блик и преломление в `LiquidGlassLens.kt` и `SdfShaderMask.kt`: плавный сдвиг specular rim при нажатии, перетягивании пальца и раскрытии `PrismMorphMenu` / `DownloadProgressPill` (кривая `Ambient`).
- [x] **[P1]** Реализовать прогрев и кэширование AGSL-шейдеров в `RuntimeShaderCache.kt` с бесшовным fallback на полупрозрачный слой + rim (`White 11%–16%` dark / `60%–72%` light) на API < 33 и при `REDUCED` / `OFF`.
- [x] **[P1]** Связать `BlurGradientMask.kt` с единым прогрессом `AdaptiveAddressBar` и `BottomOmniboxSheet`, чтобы радиус блюра и высота маски менялись синхронно в том же кадре (0 лага).
- [x] **[P2]** Анимировать смену `ThemePreset.GRAPHITE ↔ GLASS` и `ThemeAccentPreset.kt` через `Ambient` color crossfade с сохранением контраста текста на всём промежутке перехода.

---

## 3. Адресная строка, прогресс-бар и IME-хореография (`app` + `core-design`)

- [x] **[P0]** Довести `AdaptiveAddressBar.kt` и `BarHidePlan.kt`: непрерывное scroll-driven сжатие (1:1 с пальцем), изменение масштаба текста, прозрачности иконок и мягкий довод `Settle` при отпускании. На время IME-анимации `BarHidePlan` замораживается (раздел 0.5). *Референс: `safari-ios15-browser`.*
- [x] **[P0]** Синхронизировать `BottomOmniboxSheet.kt` с клавиатурой через `ImeToolbarSync.kt` (`WindowInsetsAnimationCallback`, покадровое движение без прыжка высоты и разрыва со списком подсказок). *Референс: `android/compose-samples`.*
- [x] **[P1]** Реализовать непрерывный морфинг **capsule → expanded omnibox → collapsed capsule** на `Morph` / `Settle`: `R_outer` / `R_inner` обгоняют размер (`CornerLeadMultiplier = 1.12f`), фокус ввода и перетекание иконок без скачка. *Референс: `skydoves/Orbital`, `motion-primitives`.*
- [x] **[P1]** Оживить `SquigglyProgressSpec.kt`: плавный старт амплитуды волны, ускорение к 100%, выпрямление в прямую линию и мягкий `fade` при `onPageFinished` (останавливать фазу в фоне и при `REDUCED`/`OFF`).
- [x] **[P1]** Плавно анимировать адаптивный цвет от `core-engine/src/main/assets/js/dominant_color.js` в `AdaptiveColorUtils.kt` и системные бары (status/navigation bar) на `Ambient`, с дебаунсом `120 ms` против мигания на редиректах.
- [x] **[P2]** Добавить тонкий `crossfade + 4.dp vertical slide` при смене домена/URL в свёрнутой адресной строке и `Touch` press scale (`0.96f`) на кнопках.
- [x] **[P2]** Добавить каскад (шаг `24 ms`, лимит `6`) и `animateItem` для подсказок, истории и команд внутри `BottomOmniboxSheet.kt`.

---

## 4. Переключатель вкладок, свайпы, архив и shared-element (`app` + `core-design`)

- [x] **[P0]** Довести `DepthStackTabSwitcher.kt` и `TabFanGeometry.kt` до 1:1 инерционного веера: глубина (`scale` + `translationY` + `alpha` + лёгкий `rotationX`), резина `rubberBand` на краях и плавный перехват карточки пальцем. *Референс: `Safari-Tab-Switching-Animation`, `nathangitter/fluid-interfaces`.*
- [x] **[P0]** Реализовать полноценный shared-element переход **активная WebView ↔ карточка в `DepthStackTabSwitcher.kt`** на `Spatial` / `Settle` с опережающим морфингом радиуса и синхронным fade панели навигации. *Референс: `skydoves/Orbital`.*
- [x] **[P1]** Физический свайп-закрытие вкладки: резина, однократный `GESTURE_END` хаптик на пороге (с гистерезисом `±12%`), вылет по вектору `velocity` и пружинная перестройка соседей (`BrowserMotionState.kt`).
- [x] **[P1]** Создание новой вкладки (вырастание из `+` через `Morph` + `TransformOrigin`) и переключение обычные ↔ приватные вкладки (сдвиг стеклянной капсулы на `Touch` + кроссфейд палитры и сетки на `Ambient`).
- [x] **[P2]** Анимировать `ArchiveSheet.kt`: появление архивных групп, свайп-восстановление, удаление с undo-возвратом и `animateItem` при очистке.
- [x] **[P2]** Связать `undo` закрытия вкладки из `SereneGlassToast.kt` с обратным прилётом карточки на своё место в стеке (а не мгновенным появлением).

---

## 5. Меню, шиты, навигация и диалоги (`app` + `core-design`)

- [x] **[P0]** Довести `PrismMorphMenu.kt` и `PrismPopupPhysics.kt`: вырастание по дуге строго из `anchor` (`TransformOrigin`), единые пружины `Morph` / `Settle` (синхронизировано с `SpringPresets`), stagger первых 6 пунктов (`24 ms`), быстрое закрытие без stagger. *Референс: `saket/cascade`.*
- [x] **[P1]** Вложенные подменю в `PrismMorphMenu.kt`: единый стеклянный корпус с плавной интерполяцией высоты и горизонтальным slide содержимого (без пересоздания окна). *Референс: `saket/cascade`.*
- [x] **[P1]** `SheetNavigationHost.kt` и `BrowserSheets.kt`: `push-back` слоя 0 (`scale 1.0 → 0.94`, `corner 0 → 24.dp`, `dim 0 → 0.38`) при открытии, магнитные detents (`peek` / `half` / `full`) и инерционный dismiss с проекцией скорости. *Референс: `emilkowalski/vaul`, `jamesblasco/modal_bottom_sheet`.*
- [x] **[P1]** `SiteInfoSheet.kt`: плавное раскрытие разрешений/защиты, переключение тумблеров политик (`Touch`), перестройка высоты при открытии деталей сертификата/трекеров (`Spatial`).
- [x] **[P2]** `ImageContextMenu.kt`: мягкий зум превью картинки, затемнение + блюр фона, stagger-кнопки действий, плавный возврат превью при отмене.
- [x] **[P2]** `PageTextExtractorSheet.kt`: мягкий shimmer при парсинге → плавный crossfade в блоки с каскадом (шаг `24 ms`, лимит `6`), плавное переключение режимов отображения.
- [x] **[P2]** `BrowserDialogs.kt` и `UpdateDialog.kt` через `BrowserDialogQueue.kt`: строгая очередь (никогда два окна одновременно), вход `scale 0.94 → 1.0 + alpha` (`Morph`), выход `scale 0.96 + alpha` (`Settle`), плавный прогресс загрузки обновления.

---

## 6. Тосты, пилюли, контроли и микроинтерактивность (`core-design` + `app`)

- [x] **[P0]** `SereneGlassToast.kt`: стек до 3 видимых тостов с `depth scale` (`1.0 / 0.95 / 0.90`), раскрытие стека при тапе, свайп-удаление по оси с `velocity` и плавный таймер-прогресс (`emilkowalski/sonner`).
- [x] **[P1]** `DownloadProgressPill.kt`: морфинг из точки в капсулу на старте, плавный интерполированный прогресс без скачков, переключение `loading → done / error` с иконкой-галочкой и `performSereneDownloadDone()`, свайп для скрытия.
- [x] **[P1]** `SereneGlassControls.kt` (всё на `Touch` + хаптика из раздела 0.6):
  - segmented-переключатель с 1:1 drag стеклянной капсулы и haptic detent на пересечении;
  - switch/toggle с `squash & stretch` бегунка и `TOGGLE_ON`/`OFF` ровно на `progress = 0.5`;
  - слайдер с ростом бегунка и стеклянной меткой значения при касании;
  - круглые чекбоксы и радио-кнопки с прорисовкой через `PathMeasure`.
- [x] **[P1]** `SereneTactileCapsule.kt` и `SereneExpressiveGroup.kt`: мгновенный `press scale` (`0.97f`) без ожидания ripple, плавный пересчёт концентрических радиусов (`24.dp` outer / `6.dp` inner) при динамическом изменении состава группы.
- [x] **[P2]** Микроанимация `error shake` (короткая затухающая синусоида ±`6.dp`, `320 ms` + `REJECT` хаптика) для невалидного ввода (URL, поиск, фильтры).
- [x] **[P2]** Анимированный счётчик-барабан (`digit slide`, `Touch`) для всех числовых бейджей: вкладки, трекеры, совпадения, прогресс загрузки.

---

## 7. Жесты браузера, Pull-to-Refresh, WebView и Predictive Back (`app`)

- [x] **[P0]** `PullToReloadContainer.kt`: общая `rubberBand` из `SerenePhysics.kt`, прогресс-индикатор с натяжением, однократный `GESTURE_START` хаптик на пороге (с гистерезисом `±12%`), удержание спиннера и возврат `Settle`. *Референс: `nathangitter/fluid-interfaces`.*
- [x] **[P0]** `PredictiveBackCoordinator` в `MainActivity.kt` / `BrowserScreen.kt`: 1:1 привязка к `BackEvent` для закрытия шита, выхода из меню, закрытия вкладки и возврата по истории.
- [x] **[P1]** Edge-swipe назад/вперёд поверх `SerenadeWebViewHost.kt` (полоса `0..24.dp` с lock-on по оси): стеклянный шеврон с дугой, хаптик порога, лёгкий сдвиг/сжатие текущей страницы и отскок при отмене.
- [x] **[P1]** Устранить белую/чёрную вспышку при переключении вкладок, первой загрузке и открытии ссылок из `IntentReceiverActivity.kt` / `SerenadeCustomTabsService.kt` (плавный fade-in готового кадра WebView).
- [x] **[P2]** `NewTabScreen.kt`: каскад ярлыков (шаг `24 ms`, лимит `6`), `Morph` появление и `FULL`/`REDUCED`/`OFF` *(drag-to-reorder исключён как отдельная функция)*.
- [x] **[P2]** Полноэкранное видео и выход в PiP (`pip_hook.js` + `video_takeover.js` + `SerenadeWebViewHost.kt`): плавный переход границ и системных баров без дёрганья.

---

## 8. Настройки и служебные экраны (`app`)

- [x] **[P1]** `SettingsScreen.kt`: переходы категорий по единому `Spatial` / `Settle` shared-axis с сохранением позиции скролла (тот же ритм, что в `SheetNavigationHost`).
- [x] **[P1]** Живое интерактивное мини-превью `AnimationPreset` (`FULL` / `REDUCED` / `OFF`) прямо внутри блока настроек анимаций, чтобы разница была видна мгновенно.
- [x] **[P2]** Плавное раскрытие секций (`animateContentSize` с `Spatial`), смена `ThemePreset`, `ThemeAccentPreset`, радиусов и тумблеров приватности.
- [x] **[P2]** `FlagsDebugScreen.kt`: `animateItem` при фильтрации флагов, плавное раскрытие описаний, отклик на изменение и сброс.

---

## 9. JS-оверлеи внутри WebView (`core-engine/src/main/assets/js/`)

- [x] **[P0]** Пружинные CSS/WAAPI вход и выход для `element_picker.js` и `unpicker.js` по таблице паритета 0.8 (`Morph` на вход, `Settle` на выход, `R_outer = 24px / R_inner = 14px`, плавный кросс-морф при переключении `element_picker ↔ unpicker`). *Референс: `emilkowalski/vaul`, `juliangarnier/anime`.*
- [x] **[P0]** Плавный морфинг рамки подсветки в `element_picker.js` (`up` / `down` / тап по элементу): интерполяция `top`, `left`, `width`, `height`, `border-radius` через `Touch` bezier вместо скачков; плавный `preview` (`opacity + scale`) без ломки раскладки.
- [x] **[P1]** `picker_swipe.js`: 1:1 перетягивание нижней панели пальцем с резиной, свайп-вниз для закрытия, щелчок возврата и мягкий bounce бейджа совпадений при смене селектора.
- [x] **[P1]** `unpicker.js`: плавное схлопывание строки при `restore` (`height + opacity`), сдвиг оставшихся строк вверх и мягкий crossfade в пустое состояние.
- [x] **[P1]** `find_scan.js`: плавный скролл и пульс-подсветка текущего совпадения, мягкое затухание остальных, анимация счётчика `i / N`.
- [x] **[P2]** Умное позиционирование всплывающих подсказок/анкоров по логике `floating-ui` (плавный `flip`, учёт `safe-area-inset`).
- [x] **[P2]** Прокидывать `AnimationPreset` (`FULL`/`REDUCED`/`OFF`) из Kotlin в JS и уважать `prefers-reduced-motion: reduce` (таблица 0.7).

---

## 10. Иконки и морфинг глифов (`core-design/src/main/java/dev/purpose/serenade/design/icons/SerenadeIcons.kt`)

- [x] **[P1]** `Reload ↔ Stop`: плавный разгон и завершение полного оборота при окончании загрузки, чистый `crossfade + scale` в `Stop`.
- [x] **[P1]** `Bookmark`: `Touch` pop с лёгким overshoot при добавлении, мягкий обратный отклик при удалении.
- [x] **[P1]** `Lock ↔ LockOpen` / щит безопасности в `AdaptiveAddressBar` и `SiteInfoSheet` (`AnimatedContent` + лёгкий scale).
- [x] **[P2]** Тонкие живые состояния обновлённых `SerenadeIcons.TextBlocks` (микро-сдвиг 3 полос при раскрытии `PageTextExtractorSheet`) и `SerenadeIcons.Picker` (спокойная пульсация минус-бейджа в активном режиме удаления).
- [x] **[P2]** Счётчик вкладок: вертикальный `digit slide` при изменении количества, лёгкий `bump` на `+1`, плавный морф для `PrivateTab`.
- [x] **[P2]** Иконки действий: загрузка (стрелка вниз → галочка), копирование (copy → check с автовозвратом через `1.5s`), шевроны раскрытия (`rotationZ 0° ↔ 180°`).

---

## 11. Производительность, `Reduced Motion` и верификация 60/120 Hz

- [x] **[P0]** Аудит zero-recomposition: перенести все покадровые `translation`, `scale`, `alpha`, `rotation` в лямбды `graphicsLayer { ... }` и `drawBehind { ... }`.
- [x] **[P0]** Аудит жизненного цикла: остановка всех `LaunchedEffect` / `rememberInfiniteTransition` / `Choreographer` / JS `requestAnimationFrame` при `ON_STOP`, смене вкладки и уничтожении WebView.
- [x] **[P1]** Полный прогон матрицы `FULL` / `REDUCED` / `OFF` и системного `ANIMATOR_DURATION_SCALE = 0` на каждом экране, шите, диалоге, тосте, иконке и JS-оверлее (0 зависших в `alpha = 0` или сдвинутых элементов).
- [x] **[P1]** Проверка `clip = false` для теней и бликов, отсутствие артефактов на вырезах, скруглённых углах, в ландшафте и split-screen.

---

## 12. Инженерный и продуктовый план v0.2 / v1.0 (аудит 2026-12-31)

- [x] **[P0]** Поднять `targetSdk` с `35` до `36` (Android 16) и отключить `dependenciesInfo` (`includeInApk = false`, `includeInBundle = false`) в `app/build.gradle.kts` для воспроизводимых APK.
- [x] **[P0]** Включить `validateDistributionUrl=true` и `retries=3` в `gradle/wrapper/gradle-wrapper.properties`.
- [x] **[P0]** Исправить гонку потоков (CAS) в `ContentBridge.allowRate()`.
- [x] **[P0]** Усилить CI: `repo-quality` (`lint_no_hardcoded_domains.py` + `check_repo_quality.py`), `cargo test --lib`, advisory `cargo clippy` в `ci.yml`, SLSA provenance (`actions/attest-build-provenance@v2`) в `build.yml`, `.github/renovate.json` (cooldown 7 дней).
- [x] **[P1]** Добавить современный `onTrimMemory()` (`TRIM_MEMORY_UI_HIDDEN` / `TRIM_MEMORY_BACKGROUND`) в `MainActivity.kt` и `WebViewPool.trimUnderMemoryPressure()`.
- [x] **[P1]** Добавить локальную диагностику сбоев и ANR без телеметрии `AppExitDiagnostics.kt` (`ApplicationExitInfo`, API 30+) + unit-тесты `AppExitDiagnosticsTest.kt`.
- [x] **[P1]** Добавить поддержку резервных зеркал фильтров через `SERENADE_FILTER_MIRRORS_JSON` в `scripts/bundle_adblock_filters.py`.
- [x] **[P1]** Добавить `core-engine/src/main/assets/js/tsconfig.json` (`checkJs`, `noEmit`) и единый `scripts/check_repo_quality.py`.
- [x] **[P2]** Добавить корневые `README.md`, `THREAT_MODEL.md`, `SECURITY.md`, `CONTRIBUTING.md` и `CHANGELOG.md`.
- [ ] **[P0 — требуется Gradle/CI]** Перевести `ContentBridge`, `UserscriptInjector`, `CosmeticScriptInstaller` на `WebViewCompat.WORLD_ISOLATED` и сократить fallback `addJavascriptInterface` (особенно `SerenadeShieldBridge`).
- [ ] **[P0 — требуется Cargo/CI]** Обновить `rust/adblock-jni/Cargo.toml` на `jni = "0.22.4"` (`JString::mutf8_chars`, RAII) и `adblock = "0.13.9"`; добавить `cargo-audit` / `cargo-deny`.
- [ ] **[P0 — требуется CI]** Запинить все внешние GitHub Actions на 40-символьные SHA-коммиты.
- [ ] **[P1 — требуется Gradle/CI]** Подключить `WebViewCompat.startUpWebView()` для асинхронной инициализации WebView (проверить совместимость с `androidx.webkit:1.18.0` в CI).
- [ ] **[P1 — требуется Gradle/CI]** Добавить unit/UI тесты для `app`, `core-design`, `feature-media` (`Turbine`, `Compose UI`, `LeakCanary` в debug), а также `Detekt` + `Compose Rules` + `dependency-guard`.
- [ ] **[P1 — требуется Node/CI]** Прогнать `tsc --noEmit` по `core-engine/src/main/assets/js/`, внедрить `esbuild` и тесты `vitest` + Playwright (`@vitest/browser`) для пикера/PiP.
