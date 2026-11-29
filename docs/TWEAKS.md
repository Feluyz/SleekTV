# Tweaks: every setting changed on the Valerion, and how to undo it

All commands run in an ADB shell (`adb connect <ip>:5555`, then `adb -s <ip>:5555 shell "<command>"`).
The package of this app is `app.valerion.home`.

## 1. The app installed
```sh
pm install -r /data/local/tmp/valerion-home.apk     # after pushing the APK there; then rm it
```
Undo: install an older APK the same way (same key, same versionCode), or uninstall **this app only**:
`pm uninstall app.valerion.home` (never uninstall anything else).

## 2. The Home button (accessibility service)
Android always opens Google TV's own home on the Home key (a system app with a higher HOME priority, and
`set-home-activity` did not change what the key opens). So this app's accessibility service `HomeWatch`
watches for Google TV's home screen and Android's "Home was pressed" broadcast, covers the screen at once with
the current picture, and brings this Home forward.
```sh
settings put secure enabled_accessibility_services app.valerion.home/app.valerion.home.HomeWatch
settings put secure accessibility_enabled 1
am broadcast -n app.valerion.home/.HomeSwitch --es homeButton follow     # "follow" = no key filtering
```
Undo (Google TV is Home again at once):
```sh
settings put secure enabled_accessibility_services ""
settings put secure accessibility_enabled 0
```
or on the device: Settings → System → Accessibility → the Home button service → off.

Modes (`HomeSwitch`, ADB only, receiver protected by the DUMP permission): `follow` (used), `direct` (catches
the Home key itself; breaks held Volume on this board, not used), `off`.

## 3. Let the app switch its own service back on
```sh
pm grant app.valerion.home android.permission.WRITE_SECURE_SETTINGS
```
Why: Device Assistant's Turbo mode force-stops apps and Android then removes their accessibility service. With
this permission the app puts `HomeWatch` back whenever it starts, resumes, boots or updates, and the
screensaver does too. It is also used once after a system update to check the setup (`NSetup`).
Undo: `pm revoke app.valerion.home android.permission.WRITE_SECURE_SETTINGS`.

## 4. Google TV's overlay permission for the remote's app buttons
```sh
appops set com.google.android.apps.tv.launcherx SYSTEM_ALERT_WINDOW allow
```
Undo: `appops set com.google.android.apps.tv.launcherx SYSTEM_ALERT_WINDOW default`.

## 5. Now playing (notification listener)
The app reads only media sessions (title, artist, cover, position) to show what is playing; it reads no
notifications. Android shares other apps' media sessions only with an allowed listener:
```sh
cmd notification allow_listener app.valerion.home/app.valerion.home.NowPlaying
```
Undo: `cmd notification disallow_listener app.valerion.home/app.valerion.home.NowPlaying`.

## 6. Screensaver
```sh
settings put secure screensaver_components app.valerion.home/.HomeDream
```
Undo (Google's Ambient mode): `settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop`.

## 7. Private DNS: AdGuard (the owner chose it)
Blocks ad and tracking hosts for the whole device.
```sh
settings put global private_dns_mode hostname
settings put global private_dns_specifier dns.adguard-dns.com
```
Undo: `settings delete global private_dns_mode; settings delete global private_dns_specifier`
(or Settings → Network & Internet → Private DNS → Automatic).

## 8. No app-row icon for the app
The app's entry activity (`HomeEntry`) has no LAUNCHER intent filter, so the app has no tile in Google TV's
app row. Device Assistant's memory cleaner only stops apps that have one. To get the tile back, put a
MAIN + LAUNCHER + LEANBACK_LAUNCHER intent filter back on `HomeEntry` in `AndroidManifest.xml`.

## 9. The final build
A release build (not debuggable: no `run-as`, test switches off), signed with the same key as the debug builds,
so either can replace the other with `pm install -r`.

## Tried and put back exactly
- **4K user interface** (`wm size 3840x2160` + density): impossible, see [DEVICE-NOTES.md](DEVICE-NOTES.md).
  Undone with `wm size reset` and `settings delete global display_size_forced`.
- **`cmd package set-home-activity`** to this app: the Home key still opened Google TV. Put back to
  `com.google.android.apps.tv.launcherx/.home.HomeActivity`.

## Not changed by us (but seen)
Animation scales went to 0 / 0 / 0.5 after the owner used Device Assistant's Turbo mode once (the backup had
1.0 / 1.0 / 0.6). Put back with `settings put global window_animation_scale 1.0` (and
`transition_animation_scale`, `animator_duration_scale`) if wanted.

## Still to do at the very end (owner's decision)
The owner's own privacy toggles in Settings, then Developer options: Network debugging and USB debugging off,
"Revoke USB debugging authorisations", and a check from the computer that port 5555 is closed
(`adb connect <ip>:5555` must fail).
