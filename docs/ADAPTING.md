# Adapting it to another device, home or owner

Everything below is specific to the Valerion projector in Tallinn it was built for. Paths are under
`android/app/src/main/java/app/valerion/home/` unless they say otherwise.

## The weather place
| What | Where |
|---|---|
| Latitude and longitude (Tallinn) | `NativeHome.LAT`, `NativeHome.LON` |
| The place name on the forecast screen ("Tallinn") | `NForecast.drawContent` |
| Time zone of the replies (`Europe%2FTallinn`) | `Forecast.QUERY`, `Forecast.AIR` |
| Weather warnings feed (`feeds-estonia`) | `Warnings.URL` (MeteoAlarm has one feed per country; outside Europe use another source or drop it) |
| Time zone of the warning's end time | `Warnings.sentence` |
| Units: °C, m/s, mm, hPa, km | `Forecast.QUERY` (`wind_speed_unit=ms`), words in `Forecast`, `NForecast` |

## The device
| What | Where |
|---|---|
| The maker's tools hidden from All apps (`com.vt...`, `com.hgt.controller`, `com.awol.link`) | `NData.HIDDEN` |
| The first list before the owner arranges anything | `NData.DOCK_ORDER` |
| Apps Close apps / Clear cache never touch | `HomeBridge.KEEP_RUNNING` (and the `/data/` rule in `HomeClean.targets`) |
| Android Settings' package and its button words ("Force stop", "Clear cache", OK, Cancel) | `HomeClean` (reads the words from Settings' own resources first) |
| What the setup check after a system update expects (debloat list, screensaver, DNS) | `NSetup.OFF`, `NSetup.DREAM`, `NSetup.DNS` |
| Package visibility for those checks | `AndroidManifest.xml` `<queries>` |
| Google TV's home package and activity names | `HomeWatch.GTV`, `HomeWatch.GTV_HOME`, `HomeBridge.LAUNCHERX` |
| How the board reports an input that is on | `HomeBridge.inputOn`, `inputKnown` (see DEVICE-NOTES.md) |
| How HDMI ids are made ("HW3" → `hdmi3`) | `HomeBridge.getInputs` |
| Screen size: drawn at 1920 × 1080, sizes are mockup CSS px | `NUi` (`ui.px()`); `NScene.load` uses the 4K photo only above 2560 px |

## The owner
| What | Where |
|---|---|
| The console notice ("PS5 Powered On") and which input names count as a PlayStation | `NativeHome.inputOn`, `NativeHome.inputs()` (`ps5|ps4|playstation`), `NData.build` |
| The PlayStation mark | `web/assets/playstation-logo.svg` |
| At most 9 apps on Home | `NList.MAX` |
| Lights down after 45 s | `NCommon.IDLE_MS` |
| A new picture every 10 minutes | `NativeHome.sceneMs`, `HomeDream.SCENE_MS` |
| Quieter UI sounds from 22:00 to 07:00 | `NSound.NIGHT_FROM`, `NIGHT_TO` |
| All words on screen are English | every `"..."` string in `NList`, `NStage`, `NForecast`, `Forecast`, `HomeClean`, `Warnings` |

## The pictures
1. Take a sharp, calm, dark photo, 3840 px wide or more, that you may use (check its license).
2. `python tools/make-calm-scene.py PHOTO ID [TOP]` writes `web/scenes/scene-ID.jpg`, `@2x` and `-glass`
   (TOP picks which part of a tall photo the 16:9 crop keeps).
3. Add the id to `NScene.LIST` **and** to `homeScenes` in `android/app/build.gradle`, and credit the photo.

## The package name
`app.valerion.home` is written in several places outside Java too (`NSetup.WATCHER`, `NSetup.DREAM`, the
commands in docs/TWEAKS.md, the test scripts). Rename all of them together, or keep it.

## Signing
`android/app/build.gradle` signs the release build with Android's debug key: fine for a private app on one
device, and it keeps `pm install -r` working between debug and release builds. For anything you hand out, make
your own key.
