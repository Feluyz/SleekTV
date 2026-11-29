# tools/

| Script | What it does |
|---|---|
| `make-calm-scene.py PHOTO ID [TOP]` | Turns a photo (3840 px or wider) into a SleekTV background: crops to 16:9 (TOP picks which part of a tall photo stays), darkens it toward an even level, softens the bright parts so nothing glares, sharpens it, and writes the 1080p, 4K and blurred "glass" files into `web/scenes/`. Needs Python with Pillow and numpy. |
| `test/paparazzi.sh [TestClass]` | Runs the picture tests: draws the app's real screens on the computer as PNG files (`"*Shots"` runs them all). Needs `JAVA_HOME` and `ANDROID_HOME`. |
| `test/list-perf.sh <step>` | Measures smoothness (late frames), opening time, memory and idle CPU on the device over ADB: `list`, `forecast`, `apps`, `inputs`, `settings`, `ctx`, `open`, `back`, `scenes`, `idle`. Needs `TV_HOST=<ip>` and a debug build installed. |

More: [../docs/BUILDING.md](../docs/BUILDING.md).
