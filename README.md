# SleekTV

A calm, dark home screen for a Google TV projector, built for one real device: a **Valerion StreamMaster
Plus 2** (Google TV 12 / Android 12, made by Hisense). The stock Google TV home stays installed, but the
remote's Home button now opens this one. The projector was also debloated (22 packages switched off,
nothing uninstalled) and a few system settings were changed.

*Eesti keeles: [README.et.md](README.et.md).*

![Home](docs/screens/home.jpg)

**This is one person's setup, not a product.** It was built step by step with Claude Code for one
projector, one room and one owner's taste. It works there. On another device some things will need to be
redone: package names, the inputs, the weather place, maybe the Home button trick. The documents below say
what was done and why, so that you (or your coding assistant) can do the same on your own TV or projector.

> **Use at your own risk.** Changing a TV's system packages and settings over ADB can break things. Read
> [DISCLAIMER.md](DISCLAIMER.md) first. Not affiliated with Valerion, Hisense, Google or Sony.

## What it looks like

| | |
|---|---|
| ![Weather line](docs/screens/weather-line.jpg) Up from the first app: the weather line | ![Forecast](docs/screens/forecast.jpg) OK: the forecast (Open-Meteo, MeteoAlarm warnings) |
| ![Now playing](docs/screens/now-playing.jpg) Music playing: cover, title, progress | ![Hold OK](docs/screens/hold-menu.jpg) Hold OK on an app: Move, Remove, App info |
| ![All apps](docs/screens/all-apps.jpg) All apps, A to Z; a tick marks the ones on Home | ![Inputs](docs/screens/inputs.jpg) Inputs: green dot = the device is on, red = off |
| ![Settings](docs/screens/settings.jpg) Settings: Close apps, Clear cache, Google TV, All settings | ![Notices](docs/screens/notices.jpg) Glass notices: "PS5 Powered On", cleanup result |
| ![Toast](docs/screens/toast.jpg) A short confirmation | ![Lights down](docs/screens/lights-down.jpg) 45 s without the remote: lights down (the screensaver looks the same) |

All pictures are screenshots taken from the projector itself (1920 × 1080; the projector scales them to 4K).

## What it does

- **Home**: a full-screen photo (three calm, dark pictures that change every 10 minutes), a big clock with
  frosted-glass digits, the date, the weather and any weather warning; under it your apps as a plain list
  (up to 9) with a rail on the left; Inputs and Settings at the bottom; Now playing at the bottom right.
- **The remote**: arrows move, OK opens, hold OK for an app's menu, Back steps back. The chosen row steps
  right and a short bright piece lights up on the rail.
- **Forecast**: now, the next 12 hours, 10 days, and ten detail tiles (wind, feels like, humidity,
  precipitation, UV, sunrise/sunset, visibility, pressure, air quality, moon).
- **Inputs**: HDMI ports by name, the PlayStation with its own mark, a green or red dot from HDMI-CEC.
  When the console is switched on, a "PS5 Powered On" notice appears; OK switches to it.
- **Close apps / Clear cache**: done for every installed app through Android's own Settings pages, behind a
  picture of Home with a progress card (an ordinary app cannot do this itself on this device).
- **Lights down** after 45 s, **screensaver** with the same look, quiet UI sounds (quieter at night).
- **The Home button**: an accessibility service brings this Home forward whenever Google TV's home comes up,
  without filtering keys (filtering keys breaks the Volume keys on this board).

## Start here

| If you want to... | Read |
|---|---|
| Do something similar on your own TV with Claude Code | [PROMPT.md](PROMPT.md) (paste it), then [AGENTS.md](AGENTS.md) |
| Know what was switched off and why | [docs/DEBLOAT.md](docs/DEBLOAT.md) |
| Know which settings were changed (and how to undo each) | [docs/TWEAKS.md](docs/TWEAKS.md) |
| Know what is special about this projector | [docs/DEVICE-NOTES.md](docs/DEVICE-NOTES.md) |
| Change it for another device or place | [docs/ADAPTING.md](docs/ADAPTING.md) |
| See how it was built, step by step | [docs/HOW-IT-WAS-BUILT.md](docs/HOW-IT-WAS-BUILT.md) |
| See the design decisions (and what was tried and dropped) | [docs/DESIGN.md](docs/DESIGN.md) |
| Understand the code | [android/ARCHITECTURE.md](android/ARCHITECTURE.md) |
| Build and test it | [docs/BUILDING.md](docs/BUILDING.md) |

## Folders

| Folder | What |
|---|---|
| `android/` | The Android app (`app.valerion.home`): plain Java, Android Views drawn on Canvas, no libraries. Tests with Paparazzi (pictures drawn on the computer). |
| `web/` | Only what the app build copies in: the three pictures (1080p, 4K and a blurred "glass" copy) and the PlayStation mark. |
| `tools/` | `make-calm-scene.py` (turns a photo into a scene), `test/paparazzi.sh` (picture tests), `test/list-perf.sh` (speed on the device). |
| `docs/` | How and why, and the screenshots. |

## Built with

- [Claude Code](https://claude.com/claude-code) doing the work on a Windows PC, the owner deciding everything that shows.
- ADB over the network for everything on the device; [Paparazzi](https://github.com/cashapp/paparazzi) for picture tests.
- [Open-Meteo](https://open-meteo.com) (weather and air quality, no key) and [MeteoAlarm](https://meteoalarm.org) (warnings).
- The [Onest](https://fonts.google.com/specimen/Onest) typeface (SIL Open Font License).

## Photos

The three pictures are made from: Francesco Ungaro ([Pexels](https://www.pexels.com/photo/12189327/)),
Diana Rafira ([Unsplash](https://unsplash.com/photos/gSFeS7a7ZkY)) and Reed Geiger
([Unsplash](https://unsplash.com/photos/mGU0TVjsfnU)), under the Pexels and Unsplash licenses. They were
cropped, darkened and blurred for this app (`tools/make-calm-scene.py`). See [CREDITS.md](CREDITS.md).

## License

The code and documents: MIT ([LICENSE](LICENSE)). The photos keep their own licenses (above); the Onest and
Inter fonts are under the SIL Open Font License ([licenses/OFL-fonts.txt](licenses/OFL-fonts.txt)). The
PlayStation mark belongs to Sony; it is used only to label the console's input. Full list: [CREDITS.md](CREDITS.md).
No warranty: see [DISCLAIMER.md](DISCLAIMER.md).
