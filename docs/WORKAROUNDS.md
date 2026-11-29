# Workarounds: the problems we hit and how SleekTV gets around them

Google TV is not made for a third-party home screen. These are the walls we ran into on a Valerion projector
(Google TV 12, Hisense software) and what solved each one. Most of them apply to other Google TV devices too.
Code references are under `android/app/src/main/java/app/valerion/home/`.

## 1. The Home key always opens Google TV
**Problem.** Google TV's home (`com.google.android.apps.tv.launcherx`) is a system app with a higher Home priority.
Making another app the default Home (`cmd package set-home-activity`, or the HOME intent filter) changes nothing:
the Home key still opens Google TV. Disabling Google TV's home breaks the remote's app buttons, the Google Home
panel and setup, so that is not an option.

**Workaround.** An **accessibility service** (`HomeWatch`) that does not filter keys:
- It listens for **Android's own "Home was pressed" broadcast** (`ACTION_CLOSE_SYSTEM_DIALOGS` with reason
  `homekey`, sent within 1 ms of the press) and for **Google TV's home window appearing**
  (`TYPE_WINDOW_STATE_CHANGED` from launcherx).
- At once it puts a full-screen **cover** (an accessibility overlay showing SleekTV's current picture) over
  whatever is on screen, so you never see Google TV's rows, and starts SleekTV with `CATEGORY_HOME` (which keeps
  it in Android's home task, above Google TV's).
- The cover goes away when SleekTV has drawn its first frame (`registerFrameCommitCallback`), at most after 2.5 s.
- Google TV sends its home window twice, ~150 ms apart; SleekTV waits **160 ms** after the first before taking
  over, so Google TV does not come back on top. The wait also lets Google TV's **profile picker** through.
- When you open Google TV on purpose (Settings → Google TV), the service leaves it alone until the next Home press.
- After **power-on** Google TV's home is up before the service even runs: once per boot SleekTV is brought forward.
  After an **update of the app** (which restarts the service too) the same.

Settings: [TWEAKS.md](TWEAKS.md) §2. Code: `HomeWatch`.

## 2. The Volume key fix
**Problem.** The first version caught the Home key itself (an accessibility service with
`FLAG_REQUEST_FILTER_KEY_EVENTS`). On this board, **while any service filters keys, a held Volume key steps only
once** (sometimes not at all) instead of ramping: the window policy handles volume inside the filter, and nothing
can repeat it.

**Workaround.** Never filter keys. The "homekey" broadcast (above) is just as fast as catching the key, so the
service listens to it instead ("follow" mode). `dumpsys input` then shows `InputFilterEnabled: false`, and Volume
works exactly as with Google TV. (The older "direct" mode, which filters keys, is still in the code and paused
filtering for 8 s after every volume change; it is not used.)

Code: `HomeWatch.homeKey`, `HomeWatch.applyMode`; mode set with
`am broadcast -n app.valerion.home/.HomeSwitch --es homeButton follow`.

## 3. The remote's Netflix, YouTube, Prime Video and Disney+ buttons
**Problem.** Those buttons are handled by Google TV's home (launcherx). With another app in front, Android's
limits on starting apps from the background can stop launcherx from opening the app the button asks for.

**Workaround.**
- **Keep Google TV's home and Ambient mode enabled** (never debloat `launcherx` or `dreamx`).
- Allow launcherx to draw over other apps, which also lets it start apps from the background:
  `appops set com.google.android.apps.tv.launcherx SYSTEM_ALERT_WINDOW allow`.
- SleekTV's Home button service only reacts to launcherx's **home** screens, not to the app it opens.

The app buttons, the Google Home lights panel and the settings gear then work as before. [TWEAKS.md](TWEAKS.md) §4.

## 4. The projector's cleaner switches the Home button off
**Problem.** Valerion's Device Assistant (`com.vt.tv.protector`: Turbo mode, the memory cleaner) **force-stops
apps**. Android then silently removes a force-stopped app's accessibility service from the enabled list, and the
Home key opens Google TV again.

**Workaround.**
- The app holds `WRITE_SECURE_SETTINGS` (granted once over ADB) and **puts its own service back** whenever it
  starts, resumes, boots, is updated, or the screensaver runs (`HomeWatch.ensureOn`).
- The app has **no icon in the app row** (its entry activity has no LAUNCHER filter): the memory cleaner only stops
  apps that have one.

## 5. Close apps and Clear cache
**Problem.** An ordinary app cannot close other apps (`killBackgroundProcesses` only works on itself here), cannot
clear their caches (a system permission), and Device Assistant's cleaner skips the preinstalled apps (YouTube,
Netflix...) while it force-stops SleekTV.

**Workaround.** The accessibility service does what you would do by hand, for each app you installed: it opens the
app's page in Android Settings, finds the row by **Settings' own words** ("Force stop" / "Clear cache", read from
Settings' resources so another language works), presses it, then presses OK on the confirm page, and goes on.
All behind a picture of Home with a progress card, with the click sounds muted. Safety: only apps whose APK is
under `/data/` (installed or updated by you), never the projector's own parts; it presses only that row on that
app's page and only an OK on a page titled with the same words; two surprises in a row and it stops. Back stops it.

Code: `HomeClean`, `HomeBridge.keep`.

## 6. Google Assistant comes back by itself
**Problem.** We switched Google Assistant (`com.google.android.katniss`) off; the projector switched it back on at
the next wake. Hisense's `com.vt.tv.smartsense` restores it at boot and wake (`handlerForceRestoreKatniss()`),
and the Google Home lights panel needs it.

**Workaround.** Leave it on. (Don't fight it: disabling `smartsense` is dangerous on Hisense boards.)

## 7. A 4K interface is not possible
**Problem.** The projector is 4K, but Android draws its interface at 1920 × 1080 and scales it 2×; on a 100-inch
wall thin lines and type show their pixel steps. Forcing a 4K size (`wm size 3840x2160`) is capped by the
read-only `ro.vendor.max_ui_width = 1920`.

**Workaround.** Design for the scaling: heavier type weights, thicker icon lines (×1.25), small text shadows (6 px)
so edges stay crisp; pictures sharpened for 1080p. Video apps still play in 4K.

## 8. Knowing whether a console is on
**Problem.** Every HDMI port reports "connected" (standby) whether a device is there or not.

**Workaround.** "On" is `INPUT_STATE_CONNECTED` only. "A device is there" is known when HDMI-CEC lists it as a
child input of the port (`TvInputInfo.getParentId()`). The "PS5 Powered On" notice waits until the new state has
lasted 2 seconds, so a flicker does not show it. Code: `HomeBridge.inputOn`, `inputKnown`, `NativeHome.watchInputs`.

## 9. Now playing without reading notifications
**Problem.** Android only shares other apps' media sessions with an app whose **notification listener** the user
allowed; there is no screen for that on Google TV.

**Workaround.** Allow it over ADB (`cmd notification allow_listener ...`, [TWEAKS.md](TWEAKS.md) §5). SleekTV's
listener reads the active media sessions only (title, artist, cover, position), never a notification.

## 10. Smaller things
- **Logs**: the projector keeps only error-level logs (`persist.log.tag=E`); the app logs what matters at error
  level, and more only after `setprop log.tag.ValerionHome D`.
- **It sleeps after 10 minutes without a remote key**; injected `input keyevent` counts, ADB commands do not.
- **The first key after the lights went down only brings them back**, so a key meant to wake the screen never
  opens something by accident.
- **Every animation has a second "settle" path**: Android sometimes never runs an animation's end action (for
  example when the screen goes off mid-fade), which once left two clocks on screen.
- **After a projector update** the app checks its own setup once and puts back what it can (`NSetup`).
