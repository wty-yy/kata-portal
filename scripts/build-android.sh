#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
ANDROID_DIR="$PROJECT_ROOT/android"

BUILD_VARIANT="debug"
RUN_TESTS=true
INSTALL_APK=false
LAUNCH_APP=false

usage() {
  cat <<EOF
Usage: $(basename "$0") [debug|release] [options]

Builds the Kata Portal Android APK via Gradle Wrapper.

Arguments:
  debug            Build debug APK (default)
  release          Build release APK (minified)

Options:
  --skip-tests     Skip JVM unit tests before assembling APK
  --install        Install the built APK to a connected ADB device
  --launch         Launch the app after --install
  -h, --help       Show this help message
EOF
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    debug|release)
      BUILD_VARIANT="$1"
      shift
      ;;
    --skip-tests)
      RUN_TESTS=false
      shift
      ;;
    --install)
      INSTALL_APK=true
      shift
      ;;
    --launch)
      LAUNCH_APP=true
      INSTALL_APK=true
      shift
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "[build-android] Unknown argument: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

# Locate JDK 21 / 17+
if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  for candidate in \
    "$HOME/Programs/jdk-21" \
    "/usr/lib/jvm/java-21-openjdk-amd64" \
    "/usr/lib/jvm/temurin-21-jdk-amd64" \
    "/usr/lib/jvm/java-17-openjdk-amd64"; do
    if [[ -x "$candidate/bin/java" ]]; then
      export JAVA_HOME="$candidate"
      break
    fi
  done
fi

if [[ -z "${JAVA_HOME:-}" || ! -x "${JAVA_HOME}/bin/java" ]]; then
  echo "[build-android] ERROR: JAVA_HOME not found. Set JAVA_HOME to JDK 17/21." >&2
  exit 1
fi

# Locate Android SDK
if [[ -z "${ANDROID_HOME:-}" && -n "${ANDROID_SDK_ROOT:-}" ]]; then
  export ANDROID_HOME="$ANDROID_SDK_ROOT"
fi
if [[ -z "${ANDROID_HOME:-}" || ! -d "${ANDROID_HOME}" ]]; then
  for candidate in "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" "/opt/android-sdk"; do
    if [[ -d "$candidate" ]]; then
      export ANDROID_HOME="$candidate"
      break
    fi
  done
fi

if [[ -z "${ANDROID_HOME:-}" || ! -d "${ANDROID_HOME}" ]]; then
  echo "[build-android] ERROR: ANDROID_HOME not found. Set ANDROID_HOME to your Android SDK." >&2
  exit 1
fi

export ANDROID_SDK_ROOT="$ANDROID_HOME"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

if [[ ! -x "$ANDROID_DIR/gradlew" ]]; then
  chmod +x "$ANDROID_DIR/gradlew"
fi

echo "[build-android] JAVA_HOME=$JAVA_HOME"
echo "[build-android] ANDROID_HOME=$ANDROID_HOME"
echo "[build-android] Variant=$BUILD_VARIANT (runTests=$RUN_TESTS)"

GRADLE_PROPS=()
if [[ -n "${VERSION_NAME:-}" ]]; then
  GRADLE_PROPS+=("-PVERSION_NAME=${VERSION_NAME}")
fi
if [[ -n "${VERSION_CODE:-}" ]]; then
  GRADLE_PROPS+=("-PVERSION_CODE=${VERSION_CODE}")
fi
if [[ -n "${KEYSTORE_FILE:-}" && -n "${KEYSTORE_PASSWORD:-}" && -n "${KEY_ALIAS:-}" && -n "${KEY_PASSWORD:-}" ]]; then
  echo "[build-android] Release signing: custom keystore ($KEYSTORE_FILE)"
  GRADLE_PROPS+=(
    "-PKEYSTORE_FILE=${KEYSTORE_FILE}"
    "-PKEYSTORE_PASSWORD=${KEYSTORE_PASSWORD}"
    "-PKEY_ALIAS=${KEY_ALIAS}"
    "-PKEY_PASSWORD=${KEY_PASSWORD}"
  )
fi

GRADLE_TASKS=()
if [[ "$RUN_TESTS" == "true" ]]; then
  GRADLE_TASKS+=("testDebugUnitTest")
fi

if [[ "$BUILD_VARIANT" == "release" ]]; then
  GRADLE_TASKS+=("assembleRelease")
  APK_PATH="$ANDROID_DIR/app/build/outputs/apk/release/app-release.apk"
  APK_UNSIGNED_PATH="$ANDROID_DIR/app/build/outputs/apk/release/app-release-unsigned.apk"
else
  GRADLE_TASKS+=("assembleDebug")
  APK_PATH="$ANDROID_DIR/app/build/outputs/apk/debug/app-debug.apk"
  APK_UNSIGNED_PATH=""
fi

(
  cd "$ANDROID_DIR"
  ./gradlew "${GRADLE_TASKS[@]}" "${GRADLE_PROPS[@]}"
)

RESOLVED_APK="$APK_PATH"
if [[ ! -f "$RESOLVED_APK" && -n "$APK_UNSIGNED_PATH" && -f "$APK_UNSIGNED_PATH" ]]; then
  RESOLVED_APK="$APK_UNSIGNED_PATH"
fi

if [[ ! -f "$RESOLVED_APK" ]]; then
  echo "[build-android] ERROR: Expected APK not found at $APK_PATH" >&2
  exit 1
fi

APK_SIZE="$(du -h "$RESOLVED_APK" | awk '{print $1}')"
echo "[build-android] Built APK: $RESOLVED_APK ($APK_SIZE)"

if [[ "$INSTALL_APK" == "true" ]]; then
  ADB_BIN="$(command -v adb || echo "$ANDROID_HOME/platform-tools/adb")"
  if [[ ! -x "$ADB_BIN" ]]; then
    echo "[build-android] ERROR: adb not found in PATH or $ANDROID_HOME/platform-tools" >&2
    exit 1
  fi
  echo "[build-android] Installing via adb..."
  "$ADB_BIN" install -r "$RESOLVED_APK"
  if [[ "$LAUNCH_APP" == "true" ]]; then
    echo "[build-android] Launching io.katastack.portal/.MainActivity..."
    "$ADB_BIN" shell am start -n io.katastack.portal/.MainActivity
  fi
fi
