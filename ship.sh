#!/usr/bin/env bash
set -euo pipefail

# Использование:
#   ./ship.sh beta "краткое описание изменений"
#   ./ship.sh patch "краткое описание изменений"
#   ./ship.sh minor "краткое описание изменений"
#   ./ship.sh major "краткое описание изменений"
#   ./ship.sh release "краткое описание изменений" (алиас для patch)

CHANNEL="${1:-}"
MESSAGE="${2:-}"

if [[ -z "$CHANNEL" || -z "$MESSAGE" ]]; then
  echo "Использование: ./ship.sh <beta|patch|minor|major|release> \"<commit message>\""
  exit 1
fi

case "$CHANNEL" in
  beta|patch|minor|major|release) ;;
  *)
    echo "Неизвестный канал: $CHANNEL (ожидается beta, patch, minor, major или release)"
    exit 1
    ;;
esac

if [[ ! -f "app/build.gradle.kts" ]]; then
  echo "Запускайте ./ship.sh из корня репозитория serenade."
  exit 1
fi

# 1. Читаем текущие versionCode и versionName из app/build.gradle.kts
CUR_CODE=$(grep -E '^\s*versionCode\s*=\s*[0-9]+' app/build.gradle.kts | head -n1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CUR_NAME=$(grep -E '^\s*versionName\s*=\s*"[^"]+"' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')

if [[ -z "$CUR_CODE" || -z "$CUR_NAME" ]]; then
  echo "Не удалось прочитать versionCode/versionName из app/build.gradle.kts"
  exit 1
fi

NEW_CODE=$((CUR_CODE + 1))

# Разбор базовой версии X.Y.Z и суффикса -beta.N
BASE_VER="${CUR_NAME%%-*}"
IFS='.' read -r MAJOR MINOR PATCH <<< "$BASE_VER"
MAJOR="${MAJOR:-0}"
MINOR="${MINOR:-1}"
PATCH="${PATCH:-0}"

case "$CHANNEL" in
  beta)
    if [[ "$CUR_NAME" == *"-beta."* ]]; then
      BETA_RAW="${CUR_NAME##*-beta.}"
      if [[ "$BETA_RAW" =~ ^[0-9]+$ ]]; then
        NEW_BETA=$((BETA_RAW + 1))
      else
        NEW_BETA=1
      fi
    else
      # После стабильного релиза (если vX.Y.Z уже помечен тегом) переходим к следующему minor: X.(Y+1).0-beta.1
      if git rev-parse "v${MAJOR}.${MINOR}.${PATCH}" >/dev/null 2>&1; then
        MINOR=$((MINOR + 1))
        PATCH=0
      fi
      NEW_BETA=1
    fi
    while git rev-parse "v${MAJOR}.${MINOR}.${PATCH}-beta.${NEW_BETA}" >/dev/null 2>&1; do
      NEW_BETA=$((NEW_BETA + 1))
    done
    NEW_NAME="${MAJOR}.${MINOR}.${PATCH}-beta.${NEW_BETA}"
    ;;
  patch|release)
    if [[ "$CUR_NAME" == *"-beta."* ]]; then
      NEW_NAME="${MAJOR}.${MINOR}.${PATCH}"
    else
      NEW_NAME="${MAJOR}.${MINOR}.$((PATCH + 1))"
    fi
    ;;
  minor)
    NEW_NAME="${MAJOR}.$((MINOR + 1)).0"
    ;;
  major)
    NEW_NAME="$((MAJOR + 1)).0.0"
    ;;
esac

TAG="v${NEW_NAME}"

if git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "Тег $TAG уже существует!"
  exit 1
fi

# 2. Обновляем versionCode и versionName с откатом при ошибке
GRADLE_BAK=$(mktemp)
cp app/build.gradle.kts "$GRADLE_BAK"
COMMITTED=0
cleanup() {
  if [[ "$COMMITTED" -eq 0 && -f "$GRADLE_BAK" ]]; then
    cp "$GRADLE_BAK" app/build.gradle.kts
    echo "Откат версии в app/build.gradle.kts выполнен."
  fi
  rm -f "$GRADLE_BAK"
}
trap cleanup EXIT

perl -i -pe "s/^(\s*versionCode\s*=\s*)\d+/\${1}${NEW_CODE}/" app/build.gradle.kts
perl -i -pe "s/^(\s*versionName\s*=\s*\")[^\"]+(\")/\${1}${NEW_NAME}\${2}/" app/build.gradle.kts

echo "Версия обновлена: ${CUR_NAME} (${CUR_CODE}) -> ${NEW_NAME} (${NEW_CODE})"

# 3. Мягкое предупреждение по длине Kotlin-файлов (жёсткий лимит 800 строк снят согласно TODO.md)
LARGE_KT=$(find . -name '*.kt' -not -path '*/build/*' -not -path '*/.*' -exec wc -l {} + 2>/dev/null | awk '$1 >= 800 && $2 != "total" {print}')
if [[ -n "$LARGE_KT" ]]; then
  echo "Примечание: крупные Kotlin-файлы (>= 800 строк, проверьте декомпозицию):"
  echo "$LARGE_KT"
fi

# 3.1. Запрет секретов, внутренних заметок и кэша сборки в git
FORBIDDEN_PATTERNS='(\.jks$|\.keystore$|^keystore\.properties$|\.b64$|\.apk$|^dist/|^\.cxx/|^app/\.cxx/|^TASKS\.md$|^SERENADE_MASTER_SPEC\.md$)'
TRACKED_BAD=$(git ls-files | grep -E "$FORBIDDEN_PATTERNS" || true)
UNTRACKED_BAD=$(git ls-files --others --exclude-standard | grep -E "$FORBIDDEN_PATTERNS" || true)
if [[ -n "$TRACKED_BAD" || -n "$UNTRACKED_BAD" ]]; then
  echo "Ошибка: запрещённые файлы не должны попадать в git:"
  [[ -n "$TRACKED_BAD" ]] && echo "$TRACKED_BAD"
  [[ -n "$UNTRACKED_BAD" ]] && echo "$UNTRACKED_BAD"
  exit 1
fi

# 3.2. Локальный прогон unit-тестов (если доступны Java и Android SDK)
if [[ -z "${JAVA_HOME:-}" && -d "/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home" ]]; then
  export JAVA_HOME="/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home"
fi
if command -v java >/dev/null 2>&1 && [[ -n "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" || -f "local.properties" ]]; then
  echo "Запускаю unit-тесты..."
  ./gradlew testDebugUnitTest --no-daemon
else
  echo "Предупреждение: локальный Java/Android SDK недоступен — unit-тесты выполнятся в GitHub Actions."
fi

# 3.3. Локальная проверка/сборка Rust adblock-jni (если установлен cargo)
if [[ -d "$HOME/.cargo/bin" && ":$PATH:" != *":$HOME/.cargo/bin:"* ]]; then
  export PATH="$HOME/.cargo/bin:$PATH"
fi
if [[ -d "rust/adblock-jni" ]]; then
  if command -v cargo >/dev/null 2>&1; then
    if cargo ndk --version >/dev/null 2>&1 && [[ -n "${ANDROID_NDK_HOME:-}" || -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}/ndk" ]]; then
      echo "Собираю Rust adblock-jni (arm64-v8a, 16 KB aligned)..."
      (cd rust/adblock-jni && cargo ndk -t arm64-v8a --platform 24 -o ../../core-adblock/src/main/jniLibs build --release)
      if [[ -f "scripts/check_16kb_alignment.py" ]] && command -v python3 >/dev/null 2>&1; then
        python3 scripts/check_16kb_alignment.py core-adblock/src/main/jniLibs/arm64-v8a/libadblock_jni.so
      fi
    else
      echo "Проверяю Rust adblock-jni (cargo check --lib)..."
      (cd rust/adblock-jni && cargo check --lib)
      echo "Примечание: для полной локальной сборки .so под Android нужны cargo-ndk и ANDROID_NDK_HOME."
    fi
  else
    echo "Предупреждение: cargo не найден — сборка rust/adblock-jni выполнится в GitHub Actions."
  fi
fi

# 4. Индексация, коммит, тег и push
if [[ -n "$(git status --porcelain)" ]]; then
  echo "Индексирую изменения для коммита..."
  git add -A
  STAGED_BAD=$(git diff --cached --name-only | grep -E "$FORBIDDEN_PATTERNS" || true)
  if [[ -n "$STAGED_BAD" ]]; then
    git reset --quiet
    echo "Ошибка: в индекс попали запрещённые файлы:"
    echo "$STAGED_BAD"
    exit 1
  fi
fi

git commit -m "${MESSAGE} (${TAG})"
COMMITTED=1
git tag -a "$TAG" -m "${TAG}: ${MESSAGE}"

BRANCH=$(git rev-parse --abbrev-ref HEAD)
if git remote get-url origin >/dev/null 2>&1; then
  git push origin "$BRANCH"
  git push origin "$TAG"
  echo ""
  echo "Отправлено: ${TAG} — сборка запущена в GitHub Actions."
else
  echo ""
  echo "Готово локально: коммит и тег ${TAG} созданы в ветке ${BRANCH}."
  echo "Remote 'origin' не настроен. Добавь репозиторий и отправь:"
  echo "  git remote add origin <URL>"
  echo "  git push -u origin ${BRANCH} && git push origin ${TAG}"
fi
