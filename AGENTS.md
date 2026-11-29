# AGENTS.md: guide for a coding agent (Claude Code, Codex, Gemini...)

You are helping someone put SleekTV on **their own** Valerion projector, or adapt it to another Android TV /
Google TV device. SleekTV was built and tested on a Valerion StreamMaster Plus 2 (Hisense board `hengshan`,
Google TV 12). Read [DISCLAIMER.md](DISCLAIMER.md), then this file, then the docs it points to before touching
any device.

## What to read, in this order
1. [docs/DEVICE-NOTES.md](docs/DEVICE-NOTES.md): what was true of that projector (and may not be of theirs),
   and [docs/WORKAROUNDS.md](docs/WORKAROUNDS.md): the Google TV limits and how the app gets around them.
   Not a Valerion: [docs/OTHER-ANDROID-TV.md](docs/OTHER-ANDROID-TV.md).
2. [docs/DEBLOAT.md](docs/DEBLOAT.md) and [docs/TWEAKS.md](docs/TWEAKS.md): what was changed, with undo commands.
3. [docs/ADAPTING.md](docs/ADAPTING.md): every place in the code that is specific to that device or home.
4. [android/ARCHITECTURE.md](android/ARCHITECTURE.md): how the app works (one page).
5. [docs/HOW-IT-WAS-BUILT.md](docs/HOW-IT-WAS-BUILT.md) and [docs/DESIGN.md](docs/DESIGN.md): the order things
   were done in, and why the screen looks as it does.

## The person you work for decides; you do the work
- The person you work for may not be a developer. Write to them in their language, short and plain.
- Everything that shows on the screen is their choice. Before any visual change, show a picture (a mockup
  rendered in a headless browser, or a Paparazzi picture of the app) and ask. One or two questions at a time.
- Never take silence, or an answer to a different question, as a yes. Every change to the device needs a
  yes for that step. Downloads: say what, from where and how big, then wait for a yes.

## Safety rules for the device (non-negotiable)
These kept the Valerion working through the whole project. Keep them on any device.
- **Back up first**: save the package list with states (`pm list packages -f -u`, `pm list packages -d`),
  the settings (`settings list secure`, `global`, `system`), the Home (`cmd package resolve-activity -c
  android.intent.category.HOME -a android.intent.action.MAIN`), the screensaver and the inputs, on the computer.
  Write down how to restore before changing anything, and log every change with its undo command as you go.
- **Disable, never uninstall.** Only `pm disable-user --user 0 <package>`, in small batches from a batch file,
  after checking that each package is installed and enabled; record what you disabled so `pm enable` can undo
  it. Never `pm uninstall` a system package, never clear an app's data, never factory reset, never touch
  firmware, bootloader or recovery. Check the device after every batch.
- **An unclear package stays on.** Ask the user. Keep everything that runs the hardware: on a projector the
  laser/lamp engine, focus, keystone, the camera used for auto focus, fan, picture, sound, the remote and its
  Bluetooth pairing, HDMI/CEC, USB, network, OTA updates and the maker's menus.
- **Never start** factory or store-mode apps (here `com.vt.factory`, `com.vt.storemode`). On Hisense boards
  never disable the `smartsense` / `smartservice` / `aiot` / `ai_sense` family (a related board would no
  longer boot normally).
- **Keep the stock Google TV home and Ambient mode enabled** (here `launcherx` and `dreamx`): the remote's app
  buttons, the Google Home panel and setup flows depend on them. This app takes over the Home button without
  disabling them.
- **Never leave the device without a working Home.** After every install check that the Home screen is in
  front (`dumpsys window | grep mCurrentFocus`).
- **Don't filter keys.** On this board any accessibility service that filters keys breaks the held Volume key;
  the app's Home button mode stays "follow" (see docs/DEVICE-NOTES.md).
- **Never force-stop the app**: Android then drops its accessibility service and the Home button goes back to
  Google TV until the app runs again.
- **Scripted remote presses:** take a screenshot before every OK. An OK once landed on the console's tile and
  switched the input. Never press OK on "Close apps" or "Clear cache" in a test.
- **At the very end**, with the user's yes: switch Network and USB debugging off, revoke ADB authorisations,
  and check from the computer that port 5555 no longer answers (`adb connect <ip>:5555` must fail).
- Not without the user choosing it: ad-blocking DNS or any other extra.

## Working on the device
- Use ADB over the network: `adb connect <ip>:5555`, then `adb -s <ip>:5555 shell "<command>"`. Screenshots:
  `adb -s <ip>:5555 exec-out screencap -p > shot.png`. Remote keys: `input keyevent DPAD_DOWN` (and
  `input keyevent --longpress DPAD_CENTER` for a held OK).
- Install the app with `pm install -r` (push the APK to `/data/local/tmp`, check its md5 there, install, delete
  it; if a plain push is slow or breaks, send it in base64 chunks through the shell and check the md5). The same
  signing key and the same versionCode keep `pm install -r` working in both directions; a lower versionCode is
  refused, so never raise it unless every backup APK is raised too.
- Keep a backup of every APK you install, with its sources, so any step can be undone.
- After an install check: the Home screen in front, the accessibility service in
  `settings get secure enabled_accessibility_services`, the notification listener in
  `settings get secure enabled_notification_listeners`, the disabled count (`pm list packages -d --user 0`),
  `WRITE_SECURE_SETTINGS` granted (`dumpsys package <pkg> | grep WRITE_SECURE`), `/data/local/tmp` empty.
- The device may sleep after 10 minutes without a remote key (an `input keyevent` counts, plain ADB commands
  don't). From deep standby only the real power button wakes it.

## Working on the code
- Plain Java, Android Views drawn on Canvas, no libraries. Sizes in the code are CSS px of a 1920 × 1080
  mockup, scaled by `ui.px()`.
- Look at every change with Paparazzi before it goes near the device: `bash tools/test/paparazzi.sh "*Shots"`.
  Compare the pictures before and after; a fix that is not meant to change the look must not change a pixel.
- Performance rules that mattered here: never parse SVG or ask Android anything inside `onDraw`; hide views
  that a full-screen panel covers; free bitmaps you will not draw again; every animation needs a second
  "settle" path that does not rely on its end action.
- Code comments: short, plain English, why rather than what; design decisions with their date.
