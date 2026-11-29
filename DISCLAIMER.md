# Disclaimer

**Read this before you use anything in this repository on a device.**

## At your own risk
This repository is shared as is, as an example, with no
warranty of any kind (see [LICENSE](LICENSE)). Using ADB, switching system packages off, changing system
settings and installing a home screen app can make a TV or projector misbehave, lose features, need a factory
reset, or in the worst case stop starting normally. **You are responsible for your own device.** The author and
contributors accept no liability for any damage, data loss, lost warranty, lost service or other harm, however it
comes about.

## Made for Valerion projectors, tested on one
SleekTV is made for Valerion projectors with Google TV, and was built and tested on a **Valerion StreamMaster
Plus 2** (Hisense board `hengshan`, Google TV 12, firmware 00.00.00.166) in late 2026. Other Valerion models,
other firmware, or a later update may behave differently: package names, what a package does, how the Home
button works, how inputs report their state. On other Android TV devices even more may differ
([docs/OTHER-ANDROID-TV.md](docs/OTHER-ANDROID-TV.md)). Never copy the clean-up list or the commands blindly.
Check every package on your own device first and keep anything you are unsure about.

## Warranty and terms
Changing your device may affect its warranty or support. Check your maker's terms before you start. Nothing
here roots the device, unlocks the bootloader or modifies firmware, and nothing is uninstalled; all package
changes are reversible with `pm enable`. But you decide whether that is acceptable for your device.

## Security
Network ADB debugging lets any computer on your network that you authorise control the device. Switch Network
and USB debugging off again when you are done and revoke the authorisations (see [docs/TWEAKS.md](docs/TWEAKS.md)).
The app is signed with Android's debug key, which is fine for a private app on your own device but not for
distribution: make your own signing key if you hand an APK to anyone.

## Third-party services
The app reads weather from Open-Meteo and warnings from MeteoAlarm over HTTPS. It sends them only the
coordinates written in the code. Their availability and terms are theirs. AdGuard DNS (an optional tweak)
sends your device's DNS lookups to AdGuard.

## Not affiliated
This project is not affiliated with, endorsed by or connected to Valerion, Hisense, Google, Sony, AdGuard,
Open-Meteo, MeteoAlarm, Unsplash or Pexels. All product names, logos and trademarks belong to their
owners and are used here only to describe compatibility. "PlayStation" and the PlayStation mark are trademarks
of Sony Interactive Entertainment; the mark is shown only to label the console's input. "Google TV" and
"Android" are trademarks of Google LLC.
