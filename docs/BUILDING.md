# Building and testing

## What you need
- JDK 17 or newer (`JAVA_HOME`), the Android SDK with platform 34 and build-tools 34 (`ANDROID_HOME`).
- Network once, so Gradle can fetch the Android Gradle plugin and Paparazzi; after that `--offline` works.

## Build
```sh
cd android
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
# the final build (not debuggable); lint needs its own download, skip it when offline:
./gradlew assembleRelease -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease
```
The APKs: `android/app/build/outputs/apk/debug/app-debug.apk` and `.../release/app-release.apk`.
Use `clean` before a build whose size you care about (Gradle's incremental APK keeps dead space).

The build copies the pictures and the PlayStation mark from `web/` into the app (`copyHomeWeb` in
`android/app/build.gradle`).

## Install
```sh
adb push app-release.apk /data/local/tmp/valerion-home.apk
adb shell pm install -r /data/local/tmp/valerion-home.apk
adb shell rm /data/local/tmp/valerion-home.apk
```
Then the settings in [TWEAKS.md](TWEAKS.md) (accessibility service, permission, listener, screensaver).

## Picture tests (Paparazzi)
```sh
bash tools/test/paparazzi.sh "*Shots"
```
They draw the real screens on the computer: `ListShots` (Home, panels, live updates, pictures, hours),
`WeatherShots` (warnings, rain notes, the weather line, the forecast), `WeatherDemoShots` (made-up weather:
storm, deep frost, heat wave, snow, fog, missing data), `GlassShots` (the notices). Some tests also check
behaviour (an uninstalled app leaves the saved list; a warning shows at its start; today's rain chance).

## Speed on the device
With a **debug** build installed (the test switches are off in the release build):
```sh
TV_HOST=<projector ip> bash tools/test/list-perf.sh list     # or forecast, apps, inputs, settings, ctx, open, back, scenes, idle
```
It needs `adb` on the PATH and Network debugging on. Compare the janky-frame percentages
between builds; results are appended to `android/build/perf/report.txt`.

Debug-only switches (`am start -n app.valerion.home/.NativeHome ...`): `--ez launchDemo true` (the opening
animation without opening the app), `--ez nextScene true`, `--ei sceneSeconds 15` (picture tour),
`--es demoNotice ps5|banner|toast`.
