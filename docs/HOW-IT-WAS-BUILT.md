# How it was built

Eleven working sessions with Claude Code on a Windows PC, 4–25 November 2026. The owner is not a developer
but is precise about looks: every visible change was shown as a picture first and decided by them; every change
on the projector needed their yes and was logged with its undo command.

## Tools
- **Claude Code** (Git Bash and PowerShell on Windows) did the work.
- **ADB over the network** for every command, screenshot and remote key press; small helper scripts for the
  batches (disable, record, restore) and to push APKs in checked base64 chunks.
- **Python with Pillow and numpy** to make the pictures (`tools/make-calm-scene.py`).
- **Headless Chrome** to shoot HTML mockups of designs before building them.
- **JDK 21 and the Android SDK** (platform 34) installed inside the project folder; **Gradle** offline.
- **Paparazzi** to draw the real app's screens on the PC as pictures, for the owner and for before/after checks.

## Steps
1. **Discovery (read only).** Model, board, firmware, every package and what it does, the Home and screensaver,
   inputs, the remote.
2. **Backup**, with a restore plan for three cases: with this PC, with another computer, and with no computer
   at all (Settings → Apps → Enable).
3. **Debloat** in six batches with a check after each ([DEBLOAT.md](DEBLOAT.md)); one restart. Google Assistant
   was later left on (the projector restores it itself).
4. **A first home screen as a web page** (a big glass clock behind the skyline, a glass dock of app
   icons), tuned in the browser with the owner, then run in an Android WebView app on the projector.
5. **The Home button.** `set-home-activity` did not change the Home key; an accessibility service that covers
   Google TV's home with our picture and opens ours did. Later it also listens to Android's "homekey" broadcast,
   so it never has to filter keys (which broke the Volume key).
6. **A native app** (plain Android Views on Canvas) replaced the web page: faster, sharper, no WebView. Same look.
7. **Extras the owner asked for**: Move mode, Inputs with on/off dots, Close apps and Clear cache through Android
   Settings, a screensaver, quiet UI sounds, All apps that follows installs, a check of the setup after updates.
8. **Device Assistant problems** solved: it force-stopped our app (the Home button stopped working). The app now
   switches its own service back on and has no app-row icon.
9. **A new design: the list Home** (owner, 2026-11-24): calm photo, clock top left, apps as a list with a rail,
   Inputs/Settings at the bottom, Now playing. Then full-screen Settings / Inputs / All apps, the hold-OK menu,
   and the weather line with a full forecast screen.
10. **Reviews**: code reviews, bug hunts for things that stop updating (warnings, weather retries, pictures,
    inputs), performance measured on the projector (janky frames 0–5 %, memory from 260 MB down to ~70–135 MB).
11. **Polish**: sharper text (heavier weights, thicker lines, smaller shadows: the UI is scaled 2× on the wall),
    new darker pictures, fewer grey words, glass notices, the white PlayStation mark, weather screen tested with
    made-up weather (storm, deep frost, heat, snow, fog, missing data).
12. **Final build 1.0**: a release build (not debuggable), same key, installed with the owner's yes.

## How each change went in
Mockup or Paparazzi picture → the owner's choice → code → all picture tests → build → install only when the
projector was free (never while the owner watched something) → checks over ADB → screenshots from the projector
→ a log entry with the undo → a backup of the APK and its sources.
