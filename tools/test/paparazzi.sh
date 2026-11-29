#!/usr/bin/env bash
# Runs the Paparazzi picture tests: the Home screen drawn on this computer, nothing on the projector.
#   bash tools/test/paparazzi.sh [TestClass] [--online]      e.g.  bash tools/test/paparazzi.sh "*Shots"
# Needs JDK 17+ in JAVA_HOME and the Android SDK (platform 34, build-tools 34) in ANDROID_HOME.
# Pictures land in android/app/build/paparazzi/ (and android/app/out/ on some setups).
set -u
R="$(cd "$(dirname "$0")/../.." && pwd)"
T="${1:-*}"; OFF="--offline"; [ "${2:-}" = "--online" ] && OFF=""
: "${JAVA_HOME:?set JAVA_HOME to a JDK 17 or newer}"; : "${ANDROID_HOME:?set ANDROID_HOME to the Android SDK}"
cd "$R/android"
if [ -f gradlew.bat ] && [ "${OS:-}" = "Windows_NT" ]; then G=./gradlew.bat; else G=./gradlew; fi
"$G" --no-daemon $OFF testDebugUnitTest --tests "app.valerion.home.$T" > "$R/android/gradle-test.log" 2>&1
rc=$?
if [ $rc -ne 0 ]; then grep -vE "^> Task|^$" "$R/android/gradle-test.log" | tail -40; echo "TESTS FAILED ($rc)"; exit $rc; fi
echo "ok"
find "$R/android/app/out" "$R/android/app/build/paparazzi" -name "*.png" -newer "$R/android/gradle-test.log" 2>/dev/null | head
