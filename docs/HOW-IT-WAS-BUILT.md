# How it was built

SleekTV was built in November 2026 on a real Valerion StreamMaster Plus 2, in small steps. Every visible change
was first drawn as a picture and judged on the wall; every change on the projector was logged with its undo
command, and nothing was installed while the projector was in use.

## Tools
- **ADB over the network** for every command, screenshot and remote key press; small helper scripts for the
  clean-up batches (disable, record, restore) and to push APKs in checked base64 chunks.
- **Headless Chrome** to shoot HTML mockups of designs before building them.
- **JDK 21, the Android SDK (platform 34) and Gradle**, all running offline once set up.
- **Paparazzi** to draw the real app's screens on the PC as pictures: for judging designs and for checking that a
  fix did not change a single pixel.
- **Python with Pillow and numpy** to make the background pictures (`tools/make-calm-scene.py`).

## Steps
1. **Discovery (read only).** Model, board, firmware, every system package and what it does, the Home and the
   screensaver, the inputs, the remote.
2. **Backup**, with a restore plan for three cases: with the same PC, with another computer, and with no computer
   at all (Settings → Apps → Enable).
3. **Clean-up** in six batches with a check after each ([DEBLOAT.md](DEBLOAT.md)) and one restart. Google Assistant
   was later left on: the projector restores it by itself.
4. **A first home screen as a web page** (a big glass clock behind the skyline, a glass dock of app icons), tuned in
   the browser, then run inside an Android WebView app on the projector.
5. **The Home button.** `set-home-activity` did not change what the Home key opens; an accessibility service that
   covers Google TV's home with the current picture and opens SleekTV did. Later it switched to Android's "homekey"
   signal, so it never filters keys, which had broken the held Volume key ([WORKAROUNDS.md](WORKAROUNDS.md)).
6. **A native app** (plain Android Views drawn on Canvas) replaced the web page: faster, sharper, no WebView, same look.
7. **Extras**: Move mode, Inputs with on/off dots, Close apps and Clear cache through Android Settings, the
   screensaver, soft interface sounds, All apps that follows installs, a setup check after system updates.
8. **The projector's own cleaner** force-stopped the app and the Home button stopped working. The app now switches
   its own service back on and has no icon in the app row.
9. **A new design: the list Home**: a calm photo, the clock at the top left, apps as a list with a rail, Inputs and
   Settings at the bottom, Now playing. Then whole-screen Settings / Inputs / All apps, the hold-OK menu, and the
   weather line with a full forecast screen.
10. **Reviews**: code reviews, hunts for anything that stops updating (warnings, weather retries, pictures, inputs),
    speed measured on the projector (late frames 0–5 %, memory down from 260 MB to about 70–135 MB).
11. **Polish**: sharper text for a 2× scaled interface (heavier weights, thicker lines, smaller shadows), darker
    pictures, fewer grey words, glass notices, the white PlayStation mark, and the forecast tested with made-up
    weather (storm, deep frost, heat wave, snow, fog, missing data) until every number agreed with the others.
12. **Version 1.0**: a release build (not debuggable), installed with the same signing key.

## How each change went in
A mockup or a Paparazzi picture → a decision → code → all picture tests → build → install when the projector was
free → checks over ADB → screenshots from the projector → a log entry with the undo → a backup of the APK and
its sources.
