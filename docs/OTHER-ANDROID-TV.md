# Using SleekTV on other Android TV and Google TV devices

SleekTV was built and tested on a Valerion StreamMaster Plus 2. It is an ordinary Android app (Android 8.0 or
newer, no root), so it can run on other Android TV and Google TV devices too: TVs from Sony, TCL, Hisense,
Philips, Xiaomi, projectors, Chromecast with Google TV, Nvidia Shield and similar. What differs from device to
device is **how the Home button can be taken over** and **which system packages exist**. This guide says what to
check. It does not work on Samsung (Tizen), LG (webOS), Roku or Fire TV as it is.

> Nothing here has been tested on those other devices. Go step by step, keep a backup, and read
> [DISCLAIMER.md](../DISCLAIMER.md). An AI assistant with [AGENTS.md](../AGENTS.md) can do these steps with you.

## 1. Prepare the device
1. Settings → System (or Device Preferences) → About → press OK on **Build** 7 times.
2. Developer options → **USB debugging** on; **Network debugging** (ADB over network) on if it is there.
   On some Google TV devices it is **Wireless debugging** instead: pair with the code it shows
   (`adb pair <ip>:<port>`), then `adb connect`, then `adb tcpip 5555`.
3. On the computer: install Android's platform tools (`adb`) and run `adb connect <device ip>:5555`; accept the
   prompt on the TV.

## 2. Find out what you have
```sh
adb shell getprop ro.product.model ; adb shell getprop ro.build.version.release
adb shell cmd package resolve-activity -c android.intent.category.HOME -a android.intent.action.MAIN
adb shell pm list packages -s > system-packages.txt
adb shell settings get secure screensaver_components
```
Write down the stock home's package (on Google TV usually `com.google.android.apps.tv.launcherx`, on older
Android TV `com.google.android.tvlauncher` or the maker's own) and the screensaver.

## 3. Back up
Save on the computer: the package list with states (`pm list packages -f -u`, `pm list packages -d`), all
settings (`settings list secure`, `settings list global`, `settings list system`), the Home and the screensaver.
Write down how to undo each change before you make it.

## 4. Change the app for your device and home
See [ADAPTING.md](ADAPTING.md) for every place. The ones that matter most:
- **Weather place**: `NativeHome.LAT` / `LON`, the place name in `NForecast`, the time zone in `Forecast.QUERY`
  and `Forecast.AIR`, and the warnings feed `Warnings.URL` (MeteoAlarm has one feed per European country; outside
  Europe, drop the warnings or use another source).
- **The stock home's names**: `HomeWatch.GTV`, `HomeWatch.GTV_HOME`, `HomeBridge.LAUNCHERX`. Find the activity
  name of its home screen with `adb shell dumpsys activity activities | grep -i resumed` while it is on screen.
- **Hidden apps and the keep list**: `NData.HIDDEN` (the maker's tools you never want in All apps) and
  `HomeBridge.KEEP_RUNNING` (what Close apps must never stop: add your maker's packages, e.g. `com.sony.`,
  `com.tcl.`, `com.xiaomi.`, `com.nvidia.`).
- **The setup check** `NSetup` expects this projector's debloat list, screensaver and DNS: change its lists or
  leave them empty.
- **Inputs**: a TV box without HDMI inputs simply shows none. TVs report input states differently: check what
  `HomeBridge.inputOn` sees on yours, or let Inputs show names without dots.
- **Size**: the app draws for a 1920 × 1080 interface and scales to other sizes (`NUi`). A 4K interface works
  (it then uses the 4K pictures).

## 5. Build and install
[BUILDING.md](BUILDING.md): `./gradlew assembleDebug`, then `adb install -r` (or push and `pm install -r`).
Open it once: `adb shell am start -n app.valerion.home/.HomeEntry`.

## 6. Make it the Home
Try in this order; stop at the first that works on your device.

**a) The device lets you choose a Home.** Some Android TV devices (often older Android TV, some TV boxes) show a
"choose Home" prompt or have a Settings → Apps → Default apps → Home app entry. Pick SleekTV there. Done: you do
not need the accessibility service (switch it off, `HomeSwitch --es homeButton off`).

**b) Google TV keeps opening its own home** (the usual case). Use SleekTV's Home button service, exactly as on the
Valerion ([TWEAKS.md](TWEAKS.md) §2–3):
```sh
adb shell pm grant app.valerion.home android.permission.WRITE_SECURE_SETTINGS
adb shell settings put secure enabled_accessibility_services app.valerion.home/app.valerion.home.HomeWatch
adb shell settings put secure accessibility_enabled 1
adb shell am broadcast -n app.valerion.home/.HomeSwitch --es homeButton follow
```
Then press Home from inside an app. If Google TV flashes up before SleekTV, check that the activity names in
`HomeWatch` match yours (step 4). If it **never** reacts, your device may not send the "homekey" broadcast: try
`--es homeButton direct` (catches the Home key itself), and **test the held Volume key** afterwards; if Volume
misbehaves in "direct", go back to "follow".

**c) The remote's app buttons** (Netflix, YouTube...): keep the stock home enabled and run
`adb shell appops set <stock home package> SYSTEM_ALERT_WINDOW allow` ([WORKAROUNDS.md](WORKAROUNDS.md) §3).

Optional: Now playing (`cmd notification allow_listener app.valerion.home/app.valerion.home.NowPlaying`) and the
screensaver (`settings put secure screensaver_components app.valerion.home/.HomeDream`).

## 7. Clean up (optional)
Debloat only what you understand, one small batch at a time, with `pm disable-user --user 0 <package>` (never
uninstall), checking the device after each batch. [DEBLOAT.md](DEBLOAT.md) shows what was switched off on the
Valerion and why; your maker's packages will have other names. Always keep: the stock home and Ambient mode,
Play Store and Services, the keyboard, WebView, the remote and Bluetooth, HDMI/CEC, picture and sound, network,
updates, and anything the maker uses for its own menus.

## 8. Things that may behave differently
| On the Valerion | On your device, check |
|---|---|
| The maker's cleaner force-stops apps (SleekTV repairs its service) | Is there a similar cleaner? Keep `WRITE_SECURE_SETTINGS` granted either way. |
| Close apps / Clear cache press Android Settings' buttons (`com.android.tv.settings`) | Is Settings the same package, and does App info have "Force stop" / "Clear cache" rows? If not, leave these two out of Settings in `NList.openSettings`. |
| Holding Volume breaks while keys are filtered | Test held Volume after installing. |
| Interface at 1080p | `adb shell wm size` |
| Google Assistant re-enabled by the maker | Watch `pm list packages -d` after a restart. |

## 9. Undo
Switch the service off (`settings put secure enabled_accessibility_services ""` and `accessibility_enabled 0`):
the stock home is back at once. Then `pm uninstall app.valerion.home` if you want it gone, and `pm enable` any
package you switched off.
