# android/: the SleekTV app

The whole app: package `app.valerion.home`, plain Java with Android Views drawn on Canvas, **no libraries**, about
6,000 lines. Minimum Android 8.0, built for Android 12 (target SDK 34).

| What | Where |
|---|---|
| How it works, every class and every timer, on one page | [ARCHITECTURE.md](ARCHITECTURE.md) |
| The code | `app/src/main/java/app/valerion/home/` |
| Fonts (Onest, Inter), icons, strings | `app/src/main/res/` |
| The manifest: Home activity, Home button service, screensaver, Now playing listener | `app/src/main/AndroidManifest.xml` |
| Picture tests (Paparazzi) and test data (saved weather and warning replies) | `app/src/test/` |
| Build settings (also copies the pictures in from `../web`) | `app/build.gradle` |

## The main classes
- **`NativeHome`**: the Home activity; owns the timers, the weather requests, the apps, the inputs, Now playing.
- **`NList`**: the Home screen itself (list, hold-OK menu, notices, lights down, animations).
- **`NClock`**: clock, date and weather line (shared with the screensaver).
- **`NStage`**: the whole-screen Settings, Inputs and All apps.
- **`NForecast`** + **`Forecast`**: the weather screen and its data; **`Warnings`**: official weather warnings.
- **`HomeWatch`**: the accessibility service that makes SleekTV the Home; **`HomeClean`**: Close apps / Clear cache.
- **`HomeDream`**: the screensaver; **`NowPlaying`**: what is playing.

Build, install and test: [../docs/BUILDING.md](../docs/BUILDING.md).
