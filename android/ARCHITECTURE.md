# How the Home app works (one page)

Package `app.valerion.home`, plain Java Android Views drawn on Canvas, no libraries, about 6 000 lines. One Home
only: the list Home. (The dock Home and the web Home were removed on 2026-11-25; the last build with them and its
sources are in `old-home-archive/`, with a guide.)

## Who does what
| Class | Job |
|---|---|
| `HomeWatch` | Accessibility service. Makes our Home the Home: when Google TV's home comes up (or Android's "homekey" broadcast arrives) it covers it with our picture and starts our Home. Also runs Close apps / Clear cache (`HomeClean`). Switches itself back on (`ensureOn`) whenever our app runs. |
| `HomeBoot` | Boot / our own update: watcher back on, Home brought forward once. |
| `HomeEntry`, `HomeSwitch` | Open Home from ADB; set the Home-button mode (`--es homeButton follow`; DUMP permission: ADB only). |
| `NativeHome` | The activity. Owns the timers, the weather requests, the apps list, the inputs watch, Now playing, and passes it all to the screen (`NScreen`). |
| `NClock` | The clock, date and weather line, shared by Home and the screensaver. |
| `NList` | The list screen: the clock (`NClock`), app names (`Menu`), hold-OK menu (`CtxView`), Now playing (`NowView`), PS5 notice, lights-down, opening an app. |
| `NStage` | Whole-screen Settings / Inputs / All apps. |
| `NForecast` + `Forecast` | Weather screen and its data (parsed from the same Open-Meteo reply as Home's line). |
| `Warnings` | MeteoAlarm feed -> one `Alert` (word, sentence, end time) for home's point. |
| `NowPlaying` | Notification listener; only reads media sessions (title, artist, cover, position). |
| `NScene`, `NUi`, `NViews`, `NSvg`, `NSound` | Pictures (scene photo + frosted glass), sizes (mockup CSS px -> screen), view helpers, SVG icons, UI sounds. |
| `HomeBridge` | Android lookups: apps, inputs (TvInputManager), launching, Settings pages, saved order, the start picture. |
| `NCommon` | What the parts share: the `Host` calls, `Input`, `Weather`, time/date/weather words, the banner card and the glass all notices use (`glass`, `frostOf`), timings. |
| `NData` | The apps: all of them (All apps) and the owner's list in order. |
| `HomeClean` | Settings > Close apps / Clear cache, run by the watcher in Android's own Settings pages. |
| `NSetup` | After a system update only: checks the setup (watcher, screensaver, DNS) and puts back what Home may set. |
| `HomeDream` | The screensaver: Home's lights-down look (picture, shade, veil, NClock with Home's last weather). |

## Timers (all stop while Home is off screen; coming back catches up at once)
| What | When | Where |
|---|---|---|
| Clock, date, old-weather check, warning end | Android's minute tick (+ time/zone/date changes), and `onStart` | `NativeHome.checkTime` |
| Picture change | every 10 min on screen (cross-fade 2.4 s, settle 3.6 s even if the fade is cut); a picture that cannot be drawn: again in 1 min | `NativeHome.nextScene` |
| Weather + forecast + warning + air quality | 30 min after a good reading, 5 min after a failure (`weatherDue`); once at a time (`weatherBusy`); forecast screen asks for a fresh one if older than 35 min | `NativeHome.fetchWeather` |
| Weather line hidden | reading older than 3 h | `checkTime` |
| Warning word | up at the alert's own start (one read before it begins waits), gone at its end, even if the feed cannot be read | `Warnings.Alert.active`, `checkTime`, `showAlert` |
| Now playing progress | redrawn every 1 s while music plays | `NList.nowTick` |
| Lights down | 45 s without a key (not while a menu/screen is open); the weather line goes grey too (owner); first key only brings things back | `NList.idle`, `NList.wxLook` |
| Open an app | name lights, picture leans in 380 ms, then the app; Home back after 4 s if nothing opened, at once if Android says it cannot open (`openFailed`) | `NList.launch` |
| PS5 notice | input goes to CONNECTED and stays 2 s; notice 12 s | `NativeHome.inputOn` |
| Inputs screen dots | follow input changes while open (0.5 s after a change) | `NativeHome.inputsChanged` |
| All apps list | 1.5 s after a package is installed/removed/changed | `NativeHome.refreshApps` |
| Screensaver | minute tick for its clock, picture every 10 min | `HomeDream` |

## Rules the code keeps
- Every animation has a second path that puts things in place (postDelayed settle) because an end action may never run.
- Network: HTTPS only (Open-Meteo, air-quality-api.open-meteo.com, feeds.meteoalarm.org), short timeouts, never on the main thread.
- Test-only intent extras (`launchDemo`, `nextScene`, `sharpTest`, `sceneSeconds`, `veil`) work in debuggable builds only.
- Speed (2026-11-25 measurements, tools/test/list-perf.sh): no SVG parsing in onDraw (NSvg caches each icon), no
  system lookups per row, Home's views go INVISIBLE under a fully opened whole screen (homeCovered), the list Home
  keeps only a scene's glass after drawing it (NScene.keepGlassOnly: never render() such a scene again).
- Never force-stop this app (the watcher would go off), never filter keys (Volume breaks on this board): the Home
  button mode is "follow", also when none was saved (HomeWatch.mode).
- Whole screens free what they drew once they are off the screen (the forecast's 8 MB content); the next open draws it.
- Test-only notices in debug builds: `am start -n app.valerion.home/.NativeHome --es demoNotice ps5|banner|toast`.

## Builds
- Debug (`assembleDebug`): the test switches work (`demoNotice`, `launchDemo`, `nextScene`, `sceneSeconds`), `run-as` works.
- Final (`assembleRelease -x lintVitalAnalyzeRelease -x lintVitalReportRelease -x lintVitalRelease`, version 1.0):
  not debuggable, signed with the same debug key, so `pm install -r` replaces either one with the other (never
  uninstall). Lint is skipped only because its tool is not in the offline cache.
