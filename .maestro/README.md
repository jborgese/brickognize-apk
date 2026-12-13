# Flow recordings

`record.sh` films the app's main user journeys on an emulator, so you can watch how a flow looks after a change and compare it with an earlier take. It is a viewing aid, not a test suite: it doesn't run in CI, and a passing run only means the journey reached its last screen.

## Prerequisites

- A running Android emulator. The flows were written on a Pixel 8 AVD with API 35 (Google APIs, x86_64). Use the same AVD for every take you want to compare.
- [Maestro](https://maestro.dev) 2.12.1, plus `adb`, `ffmpeg`, and `git` on `PATH`.
- JDK 17, unless you pass `--no-install`. The script uses `JAVA_HOME`, or `/usr/lib/jvm/java-17-openjdk-amd64` when `JAVA_HOME` is unset.

Start a headless emulator, for example:

```bash
emulator -avd <name> -no-window -no-snapshot -no-audio
```

## Recording

```bash
.maestro/record.sh                    # every flow
.maestro/record.sh results            # every flow that passes through the Results screen
.maestro/record.sh search bins        # these two flows
.maestro/record.sh --compare search   # also put the new take next to the previous one
```

| Option or variable | Effect |
|---|---|
| `--no-install` | Skip `./gradlew :app:installDebug` and use the debug build already on the emulator. The take's name gets a `-noinstall` suffix. |
| `--compare` | After each passing take, write a side-by-side video of it (left) and the previous passing take (right) to `<flow>/compare/`. |
| `ANDROID_SERIAL` | The emulator to use. Required when more than one emulator is attached. |
| `BRICKOGNIZE_FLOW_VIDEOS` | Where takes go. Default: `~/Videos/brickognize-flows`. |
| `MAESTRO_BIN` | The Maestro binary, if `maestro` on `PATH` doesn't run. The script also tries `mise x maestro@cli-2.12.1 -- maestro`. |

Exit codes: `0` every flow passed, `1` at least one flow failed, `2` the script refused to start (unknown flow or tag, missing tool, no suitable emulator, failed install).

## Takes

Each take is saved as `<flow>/<date>_<time>_<git describe --dirty>.mp4` under the videos folder, so you can tell which code it shows.

- **Failed journey:** the take is saved with `_FAILED`, next to its Maestro log and a `-debug` folder of Maestro's screenshots. `--compare` never uses a failed take.
- **Failed setup:** nothing is filmed. The log and Maestro's debug output are saved as `_FAILED-setup.log` and `_FAILED-setup-debug/`.

Every take starts on the Home screen 0.7 s before the first tap, so takes of the same flow start together. They drift apart by a second or so later on, because Maestro's step timing varies from run to run.

Some differences between takes come from outside the app, not from your change:

- **Live API results:** scan results come from the Brickognize API, so the match, the confidence percentage, the match count, and the time spent on "Recognizing..." can differ.
- **Image loading:** part thumbnails load from BrickLink over the network, so they can appear at different moments.

## Flows

| Flow | Tags | Setup (not filmed) | Journey (filmed) |
|---|---|---|---|
| `bins` | home, bins | Import `fixtures/demo-bins.json` | Bin Locations, sort A–Z, open A1, delete Drawer 3 |
| `history` | home, history | One scan of the demo photo (calls the API) | Scan History and its entry |
| `scan-and-assign` | home, scan, results, bins | Dismiss the photo picker's first-run banner | Scan the demo photo from the gallery (calls the API), assign it to a new bin A1 |
| `search` | home, search | Import `fixtures/demo-bins.json` | Search "brick", then "2614" |

Each run wipes the app's data (`clearState`) before every flow.

## Safety and privacy

- **Emulators only:** the script refuses physical devices, and it refuses an app that isn't a debug build. The debug and release builds share an application ID, so this keeps it from wiping a real install.
- **What leaves the machine:** only the app's own scan uploads. Maestro's analytics and update check are turned off for every run, and videos are recorded and rendered locally.
- **No feedback:** flows never tap Correct or Incorrect on Results, because that sends feedback to the real Brickognize service.
- **Device settings:** while it runs, the script turns on the status-bar demo mode (fixed clock and battery, no notifications) and tap indicators. It restores both when it exits, including on Ctrl-C.

## Adding a flow

1. **Setup:** create `setup/<name>.yaml`. Start it with `runFlow: common/wipe-and-launch.yaml`, add the shared steps it needs from `setup/common/`, and end it on the Home screen.
2. **Journey:** create `flows/<name>.yaml`, and list in its `tags` every screen it passes through. Start with a wait for "Scan Brick", without `launchApp`, so the take begins on Home. End back on Home.
3. **Check it:** run `.maestro/record.sh <name>` and watch the take.
