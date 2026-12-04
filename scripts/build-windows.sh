#!/usr/bin/env bash
# Peanuts Native zh - Windows workstation build entry (version-safe).
#
# Wraps the legacy E:/tmp/peanuts-hz build so that the versionCode is ALWAYS
# allocated from the shared repo counter BEFORE compiling. Never hand-type a VC.
#
# Usage (run from Git Bash):
#   bash scripts/build-windows.sh [official|antutu] [0.1.9]
#
# The number is reserved (committed+pushed to origin/main) the moment next-vc.sh
# returns it, so VM106 can never hand out the same number.
set -uo pipefail
REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="${1:-official}"
VER="${2:-0.1.9}"

# 1) Allocate + globally reserve the version number from the shared truth.
VC=$(bash "$REPO/scripts/next-vc.sh") || { echo "!!! version allocation failed"; exit 30; }
echo "=== reserved versionCode c$VC (shared counter) ==="

# 2) Compile using the reserved number. Local build env (Windows).
APP=/e/tmp/peanuts-hz/v019/android/app
export GRADLE_USER_HOME="E:\\AppData\\DevCaches\\gradle"
export JAVA_HOME="C:\\Users\\Orange\\AppData\\Local\\temurin-21\\jdk-21.0.12.1+1"
export ANDROID_HOME="D:\\Program Files\\Android-SDK\\Sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export NX_SIGN_STORE="C:\\Users\\Orange\\.android\\nx2android.keystore"
export NX_SIGN_ALIAS=nx2android
export NX_SIGN_PASS=nx2android
export PN_PREWARM_SEEDS="E:\\tmp\\peanuts-hz\\seeds019"
LOG="/e/tmp/peanuts-hz/build-shared-c${VC}.log"
EXTRA=()
[ "$MODE" = antutu ] && EXTRA+=("-PnxPackage=com.antutu.ABenchMark")

cd "$APP" || { echo "!!! build source missing: $APP"; exit 31; }
./gradlew.bat --no-daemon -PnxApp=peanuts -PnxRelease=true \
  -PnxLabel='Peanuts Native' -PnxVersion="$VER" -PnxVersionCode="$VC" \
  -PnxPackStage='E:\tmp\peanuts-hz\stage' "${EXTRA[@]}" apk > "$LOG" 2>&1
rc=$?
echo "=== gradle EXIT=$rc c$VC LOG=$LOG ==="
tail -20 "$LOG"
exit "$rc"
