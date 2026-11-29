# Debloat: what was switched off on the Valerion

Device: Valerion StreamMaster Plus 2 (model `VisionMaster`, Hisense board `hengshan` / `his9618`, MediaTek
mt5896), Google TV, Android 12, firmware 00.00.00.166. Every package on it was looked at, what it does and
whether anything the owner uses depends on it, before this list was made.

**How:** every package was **disabled** with `pm disable-user --user 0 <package>`, in the batches below, never
uninstalled. Before each batch: is it installed, is it enabled, what is it. After each batch the device was
checked (Home, laser and camera services, picture, sound, the remote, crash log); it was restarted once after
batch 2. Undo one package with `pm enable <package>`, or on the device: Settings → Apps → See all apps → Show
system apps → the app → Enable. Undo everything: `pm enable` for each package below.

**Result: 22 packages off**, plus 4 that the factory had already switched off (26 in `pm list packages -d`).

> On another device, do not copy this list blindly. Check every package on your own device first: the same
> name can do something else on another model.

## Batch 1: tracking and silent installs
| Package | What it is |
|---|---|
| `com.vt.tv.evservice` | Hisense ACR: recognises what is on the screen (automatic content recognition) |
| `com.google.android.partnersetup` | Google partner referral tracking |
| `com.google.android.feedback` | Crash and feedback uploader; reads logs |
| `android.autoinstalls.config.google.gtvpai` | Silently installs partner apps |

## Batch 2: shop, hotel and factory modes, setup walkthrough
Disabled only; none of them was ever opened (opening a factory or store mode app can change settings).

| Package | What it is |
|---|---|
| `com.vt.storemode` | Shop demo mode |
| `com.vt.tv.b2b` | Hotel / business mode |
| `com.vt.factory` | Factory test menu |
| `com.vt.fte` | First-time setup walkthrough (setup was long done) |

## Batch 3: Hisense extras and broadcast code a projector has no tuner for
| Package | What it is |
|---|---|
| `com.vt.hishow` | "Family Moment" photo app and screensaver; asks for the microphone |
| `tv.mopa.ginga` | Brazilian broadcast interactivity |
| `com.vt.tv.interactive` | US ATSC broadcast interactivity |
| `com.vt.tv.calmanconnector` | Calman professional calibration connector |

## Batch 4: not used here (the owner's choice)
| Package | What it is |
|---|---|
| `com.vt.alexa` | HiAlexa voice assistant |
| `com.google.android.play.games` | Google Play Games (games are on the console) |
| `com.android.printspooler` | Printing |
| `com.google.android.syncadapters.calendar` | Calendar sync |
| `com.android.providers.calendar` | Calendar storage |
| `com.android.providers.contacts` | Contacts storage |

## Batch 4b: off for now; easy to switch back on
| Package | What it is | Back on |
|---|---|---|
| `com.vt.tv.mediacenter` | Media Center: films and photos from USB or a home server | `pm enable com.vt.tv.mediacenter` |
| `com.vt.tv.dlna` | DLNA renderer: play from a phone or PC on the home network | `pm enable com.vt.tv.dlna` |
| `com.vt.tv.singlelisten` | "MyMusic": music from a phone over Bluetooth | `pm enable com.vt.tv.singlelisten` |
| `com.google.android.marvin.talkback` | TalkBack screen reader | `pm enable com.google.android.marvin.talkback` |

## Batch 5: Google Assistant: tried, then left ON
`com.google.android.katniss` (Google Assistant) was disabled, and **the projector switched it back on by
itself** at the next wake: Hisense's `com.vt.tv.smartsense` restores it at boot and wake (seen in its log:
`handlerForceRestoreKatniss()`). The Google Home lights panel also needs it. Decision: **leave it enabled**.
Disabling it also clears `secure voice_interaction_service` and `secure assistant`; if you ever do, note their
values first so you can put them back.

## Already off from the factory (leave them as they are)
`com.mediatek.tis`, `com.mediatek.dtv.tvinput.isdbtuner`, `com.vt.source.tuner`,
`com.mediatek.dtv.tvinput.dvbtuner` (the projector has no TV tuner). A restore must not switch these on.

## Kept on purpose
Never on the list, on this device:
- the laser engine and its menus; the camera system for auto focus and keystone (`com.vt.tv.ai_sense`);
  `smartsense` / `smartservice` / `aiot` (a related Hisense board no longer booted normally without them);
- picture, sound, the built-in sound system (`com.hgt.controller`), network control / PJLink (`com.awol.link`);
- HDMI, CEC and inputs, USB, OTA and USB OTA updates, the remote's updater, Bluetooth and the remote's pairing;
- the MediaTek platform packages;
- Google TV home (`launcherx`) and Ambient mode (`dreamx`): the remote's app buttons and the Google Home
  lights panel need them;
- Play Store and Play Services, the keyboard and voice keyboard, WebView, Chromecast, AirPlay, Miracast, the
  phone remote, the Odin browser, Device Assistant (`com.vt.tv.protector`), YouTube Music, every streaming app.

## Lesson learned the hard way
Device Assistant's "Turbo mode" (and its memory cleaner) force-stops apps. Android then drops a force-stopped
app's accessibility service, so the Home button went back to Google TV. The fix: the app switches its own
service back on whenever it runs (`WRITE_SECURE_SETTINGS`), and it has no icon in the app row, which the
memory cleaner uses to pick apps to stop. See [TWEAKS.md](TWEAKS.md).
