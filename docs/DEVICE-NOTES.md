# Device notes: what was true of this projector

Valerion StreamMaster Plus 2. Reports itself as model `VisionMaster`, brand VALERION, built by Hisense
(device `hengshan`, product `hengshan_VLON`, board `his9618`, MediaTek `mt5896`, Mali GPU, 4 cores, ~4 GB RAM),
Google TV on Android 12 (SDK 31), firmware 00.00.00.166 (2026). Your device will differ: check each point.

## Screen
- The light engine is 3840 × 2160, but **Android draws its user interface at 1920 × 1080** (density 320) and the
  projector scales it up 2×. On a 100-inch picture one UI pixel is about 1.2 mm, so thin lines and thin type show
  their pixel steps. The app uses heavier type weights and thicker lines for that reason.
- A 4K user interface is **impossible here**: the read-only vendor property `ro.vendor.max_ui_width = 1920` caps
  any forced size (`wm size 3840x2160` still gives 1920 × 1080). Video apps still play 4K.

## The Home button
- Google TV's home (`com.google.android.apps.tv.launcherx`) is a system app with a higher HOME priority. The Home
  key always opens it, even after `cmd package set-home-activity`. Hence the accessibility service.
- Google TV sends its home window twice, about 150 ms apart; opening ours at the first one let Google TV come back
  on top. The watcher waits 160 ms (this also leaves the profile picker alone).
- Android's own `ACTION_CLOSE_SYSTEM_DIALOGS` broadcast with reason `homekey` arrives within 1 ms of a Home press:
  reacting to it is as fast as catching the key, without filtering keys.
- **While any accessibility service filters keys, a held Volume key steps once instead of ramping** (sometimes
  not at all). So the app never filters keys ("follow" mode).
- After a power-on Google TV's home is up before the service is bound: the service brings Home forward once per boot.
- After an update of the app the service is restarted too: Home is brought forward once afterwards.

## Things the device does by itself
- **Hisense's `smartsense` switches Google Assistant back on** at boot and wake, even when disabled.
- **Device Assistant** (`com.vt.tv.protector`): Turbo mode and the memory cleaner force-stop apps (Android then
  drops their accessibility service), and Turbo mode set the animation scales to 0 / 0 / 0.5.
- An ordinary app cannot close other apps here (`killBackgroundProcesses` only kills the caller's own package),
  cannot clear their caches (system permission), and Device Assistant skips the preinstalled apps. So Close apps
  and Clear cache press Android Settings' own "Force stop" / "Clear cache" buttons through the accessibility
  service, behind a picture of Home. Only apps installed or updated in `/data/` are touched: the projector's own
  parts (`com.vt.`, `com.hisense.`, `com.hgt.`, `com.awol.`, MediaTek, Google TV) never are. Stopping
  `com.hgt.controller` (the sound system) or `com.awol.link` (network control) once by mistake taught that rule.
- It **sleeps after 10 minutes without a remote key** (`screen_off_timeout 600000`). An injected `input keyevent`
  counts; plain ADB commands do not. From deep standby only the real power button wakes it (the network goes off).
- `pm install -r` restarts the app. After waking from the screensaver a short `com.vt.laserpoweronassistant`
  window can take the focus (harmless).
- Logging is error-level only (`persist.log.tag=E`): use `Log.e` or `setprop log.tag.<TAG> V` while debugging.
- High load average (~19) is not CPU: kernel driver threads (laser, HDMI, panel) in D state count in it.

## Inputs
- Every HDMI port reports `INPUT_STATE_CONNECTED_STANDBY`, empty or not; only a device that is on reports
  `INPUT_STATE_CONNECTED`. A device on the port is known when HDMI-CEC lists it as a child input
  (`TvInputInfo.getParentId()`, e.g. the PS5 as `HDMI100004` under HDMI 1).
- The owner's own input names come from `TvInputInfo.loadCustomLabel()` (the PS5 is named "PS5" on HDMI 1).
- Opening an input: `ACTION_VIEW` with `TvContract.buildChannelUriForPassthroughInput(id)`.

## Fonts
The Onest subset used has no U+2212 minus sign: negative temperatures use an en dash.
