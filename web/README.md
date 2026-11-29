# web/: pictures the app build copies in

`android/app/build.gradle` (task `copyHomeWeb`) copies these files into the app's assets at build time.

| File | What |
|---|---|
| `scenes/scene-<id>.jpg` | A background picture at 1920 × 1080 |
| `scenes/scene-<id>@2x.jpg` | The same at 3840 × 2160 (used only if the interface is wider than 2560 px) |
| `scenes/scene-<id>-glass.jpg` | A blurred copy: the clock's frosted glass, the whole-screen panels, the notices |
| `assets/playstation-logo.svg` | The PlayStation mark on the console's input and notice (a Sony trademark) |

The three pictures: `greenforest`, `darkpeak`, `snowpeak` (photographers and licenses in
[../CREDITS.md](../CREDITS.md)). To add your own: `python tools/make-calm-scene.py PHOTO ID`, then add the id to
`NScene.LIST` and to `homeScenes` in `android/app/build.gradle` ([../docs/ADAPTING.md](../docs/ADAPTING.md)).
