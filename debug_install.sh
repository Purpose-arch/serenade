#!/usr/bin/env bash
set -euo pipefail

# Сборка debug APK с включённой отладкой WebView (chrome://inspect),
# установка на подключённый телефон и запуск приложения.
#
# Использование:
#   ./debug_install.sh              # сборка, установка поверх и запуск
#   ./debug_install.sh --reinstall  # если стоит релиз с другой подписью — переустановить
#   ./debug_install.sh --no-launch  # не запускать приложение после установки

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

REINSTALL=0
LAUNCH=1
for arg in "$@"; do
  case "$arg" in
    --reinstall) REINSTALL=1 ;;
    --no-launch) LAUNCH=0 ;;
    -h|--help)
      echo "Использование: ./debug_install.sh [--reinstall] [--no-launch]"
      exit 0
      ;;
    *)
      echo "Неизвестный флаг: $arg"
      echo "Использование: ./debug_install.sh [--reinstall] [--no-launch]"
      exit 1
      ;;
  esac
done

APP_ID="dev.purpose.serenade"
MAIN_ACTIVITY="${APP_ID}/.MainActivity"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"

# 1. Подключаем JAVA_HOME (как в ship.sh)
if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if ! command -v java >/dev/null 2>&1 && [[ -z "${JAVA_HOME:-}" ]]; then
  echo "Ошибка: Java не найдена. Установи JDK 17 (например: brew install openjdk@17)."
  exit 1
fi

# 2. Подключаем Android SDK
if [[ -z "${ANDROID_HOME:-}" ]]; then
  if [[ -n "${ANDROID_SDK_ROOT:-}" ]]; then
    export ANDROID_HOME="$ANDROID_SDK_ROOT"
  elif [[ -d "$HOME/Library/Android/sdk" ]]; then
    export ANDROID_HOME="$HOME/Library/Android/sdk"
  elif [[ -d "/opt/homebrew/share/android-commandlinetools" ]]; then
    export ANDROID_HOME="/opt/homebrew/share/android-commandlinetools"
  fi
fi

# 3. Ищем adb
ADB=""
if command -v adb >/dev/null 2>&1; then
  ADB="$(command -v adb)"
elif [[ -n "${ANDROID_HOME:-}" && -x "${ANDROID_HOME}/platform-tools/adb" ]]; then
  ADB="${ANDROID_HOME}/platform-tools/adb"
elif [[ -x "/opt/homebrew/bin/adb" ]]; then
  ADB="/opt/homebrew/bin/adb"
fi

if [[ -z "$ADB" ]]; then
  echo "Ошибка: adb не найден."
  echo "Установи platform-tools командой:"
  echo "  brew install android-platform-tools"
  exit 1
fi

# 4. Проверяем подключённое устройство
DEVICES_OUT="$("$ADB" devices | tail -n +2 | sed '/^[[:space:]]*$/d')"
ONLINE_DEVICES="$(echo "$DEVICES_OUT" | awk '$2 == "device" {print $1}')"
UNAUTH_DEVICES="$(echo "$DEVICES_OUT" | awk '$2 == "unauthorized" {print $1}')"

if [[ -n "$UNAUTH_DEVICES" && -z "$ONLINE_DEVICES" ]]; then
  echo "Телефон подключён, но не авторизован."
  echo "Разблокируй телефон и подтверди запрос «Разрешить отладку по USB»."
  exit 1
fi

if [[ -z "$ONLINE_DEVICES" ]]; then
  echo "Ошибка: не найдено ни одного подключённого Android-устройства."
  echo "1. Включи «Отладка по USB» в настройках разработчика."
  echo "2. Подключи телефон по кабелю и запусти скрипт снова."
  exit 1
fi

DEVICE_SERIAL="$(echo "$ONLINE_DEVICES" | head -n1)"
echo "Устройство найдено: ${DEVICE_SERIAL}"

# 5. Собираем нативный блокировщик рекламы libadblock_jni.so (arm64-v8a), если его ещё нет
ADBLOCK_SO="core-adblock/src/main/jniLibs/arm64-v8a/libadblock_jni.so"
if [[ ! -f "$ADBLOCK_SO" ]]; then
  echo "libadblock_jni.so не найден — пробую собрать через cargo ndk..."
  if [[ -d "$HOME/.cargo/bin" ]]; then
    export PATH="$HOME/.cargo/bin:$PATH"
  fi
  if [[ -z "${ANDROID_NDK_HOME:-}" && -n "${ANDROID_HOME:-}" && -d "${ANDROID_HOME}/ndk" ]]; then
    LATEST_NDK="$(ls -1d "${ANDROID_HOME}/ndk/"* 2>/dev/null | sort -V | tail -n1 || true)"
    if [[ -n "$LATEST_NDK" ]]; then
      export ANDROID_NDK_HOME="$LATEST_NDK"
    fi
  fi
  if command -v cargo >/dev/null 2>&1 && cargo ndk --version >/dev/null 2>&1 && [[ -n "${ANDROID_NDK_HOME:-}" ]]; then
    (cd rust/adblock-jni && cargo ndk -t arm64-v8a --platform 24 -o ../../core-adblock/src/main/jniLibs build --release)
  else
    echo "ВНИМАНИЕ: cargo-ndk или Android NDK не найдены — сборка пойдёт БЕЗ нативного адблока!"
    echo "Для включения адблока в локальной сборке:"
    echo "  rustup target add aarch64-linux-android"
    echo "  cargo install cargo-ndk --locked"
    echo "  (убедись, что установлен Android NDK в \$ANDROID_HOME/ndk)"
  fi
fi

# 6. Собираем debug APK (в debug BuildConfig.DEBUG=true, поэтому chrome://inspect включён)
echo "Собираю debug APK..."
./gradlew :app:assembleDebug

if [[ ! -f "$APK_PATH" ]]; then
  echo "Ошибка: APK не найден по пути ${APK_PATH}"
  exit 1
fi

# 6. Устанавливаем APK на телефон
if [[ "$REINSTALL" -eq 1 ]]; then
  echo "Удаляю старую версию ${APP_ID} (флаг --reinstall)..."
  "$ADB" -s "$DEVICE_SERIAL" uninstall "$APP_ID" || true
fi

echo "Устанавливаю ${APK_PATH}..."
set +e
INSTALL_OUT="$("$ADB" -s "$DEVICE_SERIAL" install -r "$APK_PATH" 2>&1)"
INSTALL_RC=$?
set -e
echo "$INSTALL_OUT"

if [[ "$INSTALL_RC" -ne 0 ]]; then
  if echo "$INSTALL_OUT" | grep -q "INSTALL_FAILED_UPDATE_INCOMPATIBLE"; then
    echo ""
    echo "Конфликт подписей: на телефоне уже установлена версия с другой подписью (например, релизная)."
    echo "Запусти с переустановкой (данные приложения будут удалены):"
    echo "  ./debug_install.sh --reinstall"
  fi
  exit "$INSTALL_RC"
fi

# 7. Запускаем приложение
if [[ "$LAUNCH" -eq 1 ]]; then
  echo "Запускаю ${MAIN_ACTIVITY}..."
  "$ADB" -s "$DEVICE_SERIAL" shell am start -n "$MAIN_ACTIVITY" >/dev/null
fi

echo ""
echo "Готово! Теперь открой в Chrome на Mac:"
echo "  chrome://inspect/#devices"
echo "и нажми «inspect» на вкладке janitorai.com внутри ${APP_ID}."
