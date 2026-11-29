# SleekTV

**A calm, dark home screen for Valerion projectors with Google TV.** It replaces what you see when you press
Home: no rows of ads and recommendations, just a quiet full-screen photo, a big clock, the weather, and your
apps as a short list. Everything else on the projector keeps working: Google TV, the streaming apps, the
remote's app buttons, picture and laser settings.

![SleekTV on the wall](docs/screens/home.jpg)

| | |
|---|---|
| **Works on** | Valerion projectors with Google TV (Android 12, Hisense-made software). Built and tested on the **Valerion StreamMaster Plus 2**; other Valerion Google TV models run the same kind of software and should work the same way. |
| **What it is** | An Android app (`app.valerion.home`) that becomes your Home screen and screensaver, plus a documented clean-up of the projector (22 unneeded system packages switched off, a few settings changed). |
| **What it is not** | Not a firmware change, not root, nothing is uninstalled. Google TV's own home stays installed and can come back with one setting. |
| **Status** | Finished and in daily use on one projector (version 1.0, November 2026). |

> **Use at your own risk.** You install it over ADB and it changes system settings. Read
> [DISCLAIMER.md](DISCLAIMER.md). Not affiliated with Valerion, Hisense, Google or Sony.

## Features

Every feature, with pictures: **[docs/FEATURES.md](docs/FEATURES.md)**. In short:

**Home screen**
- A full-screen photo that changes every 10 minutes (three calm, dark pictures, slow cross-fade).
- A big clock with frosted-glass digits, the date, and a weather line: temperature, sky and any weather warning.
- Your apps as a plain list (up to 9). The chosen one steps right and lights up on a thin rail.
- **Inputs** and **Settings** at the bottom, **Now playing** (cover, song, progress) at the bottom right.
- After 45 seconds without the remote the list fades and the picture dims: only the clock stays.

**Screens**
- **Weather forecast**: now, the next 12 hours, 10 days, and ten detail tiles (wind, feels like, humidity,
  rain, UV, sunrise and sunset, visibility, pressure, air quality, moon). Official weather warnings.
- **All apps** A to Z; hold OK to put an app on Home or take it off.
- **Inputs**: HDMI ports by their names, a green dot when the device on it is on, red when off.
- **Settings**: Close apps, Clear cache, Google TV's own home, the projector's full settings.
- **Hold OK on an app**: Move it, Remove it from Home, App info.

**Smart touches**
- "PS5 Powered On" notice when the console is switched on; OK switches to it.
- Close apps / Clear cache really work for every installed app (done through Android's own Settings pages).
- Glass notices, soft interface sounds (quieter at night), smooth animations on a 100-inch wall.
- The same calm look as the screensaver.
- Takes over the Home button reliably and repairs itself if the projector's cleaner stops it.
- No ads, no tracking; the only internet requests are for the weather.

## What was done to the projector

| | Details |
|---|---|
| **Clean-up (debloat)**: 22 system packages **switched off** (not uninstalled): content recognition (ACR), partner tracking, silent app installs, shop/hotel/factory modes, Alexa, broadcast extras a projector has no use for. Everything that runs the projector stays on. | [docs/DEBLOAT.md](docs/DEBLOAT.md) |
| **Settings**: the Home button service, a permission so it can repair itself, the Now playing permission, the screensaver, private DNS that blocks ads (AdGuard). Each with its undo command. | [docs/TWEAKS.md](docs/TWEAKS.md) |
| **Workarounds** for Google TV's limits: taking over the Home button without breaking the Volume key, keeping the remote's Netflix / YouTube / Prime buttons working, surviving the projector's app cleaner, Close apps and Clear cache without system rights, and more. | [docs/WORKAROUNDS.md](docs/WORKAROUNDS.md) |
| **What we learned about Valerion projectors**: the interface is drawn at 1080p and scaled to 4K, the Home key always opens Google TV, held Volume breaks if keys are filtered, the projector turns Google Assistant back on by itself, and more. | [docs/DEVICE-NOTES.md](docs/DEVICE-NOTES.md) |

## How to get it on your projector

The easiest way is to let an AI coding assistant (such as Claude Code) do it with you:

1. Install [Claude Code](https://claude.com/claude-code) (or a similar assistant) on a computer on the same Wi-Fi.
2. On the projector: Settings → System → About → press OK on "Build" 7 times; then Developer options →
   turn on **USB debugging** and **Network debugging**.
3. Clone this repo, open it in the assistant, and paste the text from **[PROMPT.md](PROMPT.md)** with your model
   and your city filled in.
4. The assistant reads [AGENTS.md](AGENTS.md) (safety rules and the steps), checks your projector, backs it up,
   asks before every change, sets the weather to your city, builds the app and installs it.

Doing it by hand: [docs/BUILDING.md](docs/BUILDING.md) (build and install) and [docs/TWEAKS.md](docs/TWEAKS.md)
(the settings). Things you will want to change for your home (your city's weather, your consoles):
[docs/ADAPTING.md](docs/ADAPTING.md).

**Another Android TV or Google TV device** (Sony, TCL, Philips, Xiaomi, Chromecast with Google TV, Nvidia
Shield...): the app runs on any Android TV 8.0 or newer; how to take over the Home button and what to check is in
[docs/OTHER-ANDROID-TV.md](docs/OTHER-ANDROID-TV.md).

## Repository

| Folder / file | What is in it |
|---|---|
| [`android/`](android/) | The app's source code: plain Java, no libraries, about 6,000 lines. How it works: [android/ARCHITECTURE.md](android/ARCHITECTURE.md). |
| [`docs/`](docs/) | Every feature, the workarounds, the clean-up list, the settings, Valerion notes, other Android TV devices, adapting, building, design, how it was built; screenshots. See [docs/README.md](docs/README.md). |
| [`web/`](web/) | The three background pictures and the PlayStation mark the app build copies in. |
| [`tools/`](tools/) | A script that turns a photo into a background, and the test scripts. |
| [`licenses/`](licenses/) | The font license. |
| [AGENTS.md](AGENTS.md), [CLAUDE.md](CLAUDE.md), [PROMPT.md](PROMPT.md) | For your AI assistant: safety rules, steps, and the prompt to paste. |
| [DISCLAIMER.md](DISCLAIMER.md), [LICENSE](LICENSE), [CREDITS.md](CREDITS.md) | Use at your own risk; MIT license; photo, font and trademark credits. |

## How it was made

Step by step on a real projector in November 2026: discovery and backup of the projector, the clean-up in small
batches, a first home screen as a web page, then a native Android app, many design rounds checked with
screenshots from the projector, code reviews, bug hunts and speed tests on the device. The full story:
[docs/HOW-IT-WAS-BUILT.md](docs/HOW-IT-WAS-BUILT.md). Why it looks the way it does: [docs/DESIGN.md](docs/DESIGN.md).
How it gets around Google TV's limits: [docs/WORKAROUNDS.md](docs/WORKAROUNDS.md).

## Questions

- **Is Google TV gone?** No. It stays installed; Settings → Google TV opens it, and switching one setting off makes
  it the Home again ([docs/TWEAKS.md](docs/TWEAKS.md)).
- **Can I undo everything?** Yes. Every switched-off package comes back with `pm enable`, every setting has its
  undo command, and the app can be uninstalled.
- **Do the remote's YouTube / Netflix / Prime buttons still work?** Yes.
- **Will a projector update break it?** After a system update the app checks the setup and puts back what it can
  (the Home button service, the screensaver, DNS); it tells you if a switched-off app came back.
- **Is there a ready APK?** Not yet: the weather place is written in the code (Tallinn), so build it with your city.

## License and credits

Code and documents: MIT ([LICENSE](LICENSE)). Photos: Francesco Ungaro (Pexels), Diana Rafira and Reed Geiger
(Unsplash), under their own licenses. Fonts: Onest and Inter, SIL Open Font License
([licenses/OFL-fonts.txt](licenses/OFL-fonts.txt)). The PlayStation mark belongs to Sony and only labels the
console's input. Details: [CREDITS.md](CREDITS.md).
