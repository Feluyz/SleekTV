# The prompt

Paste the text below the line into Claude Code (or another coding assistant with shell access) on a computer
on the same network as your TV or projector, with this repo cloned and opened. Works on Android TV / Google
TV devices. It will not work on Samsung Tizen, LG webOS or Fire TV as it is.

Before you start, on the device: Settings → System (or Device Preferences) → About → press OK on "Build"
7 times, go back → Developer options → turn on USB debugging, and Network / ADB debugging if it is there.
Keep the device on. Read [DISCLAIMER.md](DISCLAIMER.md) first: you do this at your own risk.

---

I want to clean up my Android TV / Google TV device and give it its own calm home screen, the way the
SleekTV repo in this folder did on a Valerion projector. My device is: <MODEL NAME HERE>. I live in:
<CITY, COUNTRY> (for the weather). I am not a developer: explain things simply, in <MY LANGUAGE>.

Read DISCLAIMER.md and AGENTS.md first and follow AGENTS.md's safety rules exactly. Then:

1. Connect to my device over ADB (ask me for its IP address). If adb is not installed, tell me what to
   download, from where and how big, and wait for my yes.
2. Find out what my device is: model, board, Android version, its packages, its Home and screensaver, its
   inputs. Compare it with docs/DEVICE-NOTES.md and tell me what is the same and what is different.
3. Back up everything (AGENTS.md says what), and write down how to restore it, before any change.
4. Propose a debloat list for my device, using docs/DEBLOAT.md as a guide but checked against my device's
   own packages. Show it to me with a reason for each package, and what you will keep and why. Switch them
   off only after my yes, in small batches, checking the device after each one. Never uninstall anything.
5. Adapt the app in `android/` to my device and home (docs/ADAPTING.md): the weather place, my inputs,
   package names. Show me pictures before changing how anything looks. Build it, install it, and make it
   my Home the same way (docs/TWEAKS.md), each step after my yes.
6. Test it on the device with screenshots, and tell me plainly what works and what does not.
7. At the end, when I say so: switch ADB debugging off again and check that it is closed.

Log every change you make on the device, with the command that undoes it.
