# OpenCode for Android: Android Auto

A fork of [OpenCode for Android](https://github.com/anomalyco/opencode-android)
that adds an **Android Auto / Automotive** interface to the phone app
(`:feature:auto`). It talks to the same self-hosted OpenCode server as the phone
app, through the same `:server` client.

There are two car surfaces in the same APK:

- the **template app** (`OpenCodeCarAppService`) - the full session browser,
  shown on a developer head unit or a Play-installed build;
- the **media browser** (`DriveMediaService`) - what a retail head unit shows,
  because media apps are allowed where sideloaded template apps are not (this
  is how DroidDeck appears in Android Auto).

## What you can do from the car

| Screen | What it does |
|---|---|
| Sessions | Every root session on the computer, newest first, with Working/Idle and the project. Scroll to the end for **Load more sessions**, or tap **Search sessions** and say a name. |
| Session | The newest messages, newest first. A permission the agent is blocked on becomes **Approve once** / **Reject**. After three auto-refreshes it offers a **Tap to refresh** row. |
| Reply | One-tap instructions (Continue, Fix what failed and continue, What's the status?, Run the tests) or **Speak a reply** through the car's voice input. |
| Stop | Interrupts the run (`POST /api/session/:id/interrupt`). |

The media browser shows the same sessions under the car's media app: the root
lists sessions, a session lists its recent messages, and the car's voice search
sends the spoken text as a steering reply to the last session opened (the
`Send: …` result row does it when tapped).

The car app runs inside the phone app's process, so it uses the server the
phone is already paired with - no second login in the car. A debug build allows
every car host; a release build allows the Android Auto host from our own
allowlist (`auto_hosts_allowlist`).

The session screen stops auto-refreshing after three updates and asks the
driver to tap Refresh: the car host allows five templates per task, and a run
that never settles must not spend the quota.

## The custom car UI

`CarHomeActivity` is the app's own automotive interface, built from OpenCode's components
rather than the Car App Library templates:

- **Adaptive**: at 900 dp and wider the session rail and the chat sit side by side; a
  narrower window gets one pane with the rail as a full-screen list.
- **Voice-first**: the Speak button is the primary control and starts the car's speech
  recognizer; quick actions (Continue, Status, Fix it) are one tap. While driving, the
  newest agent reply is read aloud (Android TextToSpeech), with a Mute / Read aloud
  toggle; parking stops the read-out.
- **Keyboard only while parked**: the Parked toggle reveals the Keyboard button and the
  composer; while driving the input is voice-only.
- Targets scale with the display (1.0 at the 1280x720 reference), and the chat shows only
  the agent's replies.

```sh
adb shell am start -n ai.opencode.drive.debug/ai.opencode.feature.auto.CarHomeActivity \
  -a ai.opencode.feature.auto.CAR_HOME
# on the release package, drop .debug
```

On Automotive OS the activity declares itself parked-only
(`distractionOptimized=false`) and gets a launcher entry through the
`CarHomeLauncher` activity alias, which `OpenCodeApplication` enables only on an
automotive device (phones keep one OpenCode icon). It follows the car's UX
restrictions when it can (`CarUxRestrictionsManager`, reached by reflection
because `android.car` isn't in the standard SDK); a manual Parked/Driving choice
overrides the car, and on a phone the manual toggle is the only source. Verified
on an AAOS emulator: injecting gear/speed gave Parked → Driving → Parked in
`CarRestrictionsAaosTest`.

## Visual check

`CarHomeGoldenTest` renders `CarHomeScreen` with Robolectric at 1920x720 and
compares it with `feature/auto/src/test/resources/car-home-golden.png` (2%
mean-channel tolerance). It runs with the normal unit tests, so CI checks it:

```sh
./gradlew :feature:auto:testDebugUnitTest --tests "ai.opencode.feature.auto.CarHomeGoldenTest"
```

The first run records the golden and fails on purpose; re-run to compare.
`-Dcar.golden.record=true` records again.

For a check against a real device there is also
`feature/auto/screenshots/car-home-1920x720.png` and
`tools/car-visual-check.py` (or `./gradlew carVisualCheck -PcarSerial=<serial>`),
which are manual - the Robolectric golden is the automated assertion.

It crops the status bar (the clock changes) and fails above 3% mean channel
difference. Needs Pillow.

## Layout

```
feature/drive/   shared driving logic: session rows, message flattening, server calls
feature/auto/    Android Auto / Automotive (Car App Library) screens and service
```

`feature/drive` maps `OpenCodeTranscriptItem`s to short, glanceable
`DriveMessage`s (tool calls keep their name and one-line detail; reasoning and
housekeeping rows are dropped), computes the running set for the session list,
and wraps the few `OpenCodeClient` calls the car surface needs.

## Build

Needs JDK 17 and an Android SDK with platform 37 (same as upstream).

```sh
./gradlew :app:assembleDebug          # phone app with the Android Auto service
./gradlew :feature:drive:testDebugUnitTest
./gradlew :feature:auto:testDebugUnitTest
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`.

## Install and update

The fork uses the application id `ai.opencode.drive` (debug:
`ai.opencode.drive.debug`), so it installs beside the official OpenCode app.

Builds signed with the project's stable key install **over** each other - no
uninstall between versions. The key lives outside the repo, in
`/share/tools/secrets/opencode-drive-upload.jks` (password in
`opencode-drive-upload.password`); pass it to Gradle:

```sh
export DRIVE_UPLOAD_STORE_FILE=/share/tools/secrets/opencode-drive-upload.jks
export DRIVE_UPLOAD_STORE_PASSWORD="$(cat /share/tools/secrets/opencode-drive-upload.password)"
export DRIVE_UPLOAD_KEY_ALIAS=drive-upload
export DRIVE_UPLOAD_KEY_PASSWORD="$DRIVE_UPLOAD_STORE_PASSWORD"
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Without `DRIVE_UPLOAD_*` the debug build uses the machine's debug key (fine for
CI, not for updates), and the release bundle stays unsigned.

An install signed with a different key (an older debug build, or one from
another machine) has to be uninstalled once; after that every stable-signed
build updates in place.

Prebuilt APKs are attached to the fork's releases:
<https://github.com/ServerReset/opencode-android/releases>.

Pair the phone app with your computer as usual; the car picks that server up.

If Android Auto doesn't list the app, enable Android Auto's developer mode
(tap **Version** in its settings ten times), then allow development/unknown
sources in its developer options. The car app only appears while the phone is
connected to a head unit or the Desktop Head Unit.

## Why a retail head unit may still hide it

Android Auto validates every Car App Library app against a server-side
allowlist. A sideloaded fork is denied on a retail head unit even with
developer mode's **Unknown sources** on - the host logs
`CAR.VALIDATOR: Package DENIED; failed all other checks`. It does run on a
**developer head unit**: the Desktop Head Unit (`extras;google;auto` in the
SDK), an AAWireless dongle in developer mode (the toggle lives in the AAWireless
app while the dongle is connected), or an Android Automotive OS developer image.
Publishing through Play (an internal test track is enough) is the supported way
onto a retail car - see [PLAY.md](PLAY.md).

The media browser is the retail-unit workaround: Android Auto lists media apps
when **Unknown sources** is on, and `DriveMediaService` is one. It is a smaller
UI than the template app (a browse tree and voice search), but it needs no
allowlist entry.

## Test with the Desktop Head Unit

1. Enable Android Auto developer mode and start the **head unit server**
   (overflow menu).
2. `adb forward tcp:5277 tcp:5277` from the machine running the DHU.
3. Run `desktop-head-unit` from `$ANDROID_HOME/extras/google/auto`.

## Testing

- `feature/drive` has JVM tests for relative times, running-root detection and
  the message flattening; `feature/auto` has Robolectric tests for the car
  templates (sessions, session list, reply menu, voice search, session search)
  and JVM tests for the media tree ids.
- `:app:connectedDebugAndroidTest` binds `DriveMediaService` like Android Auto
  does and walks root → session → Stop run + messages → voice search (needs a
  connected device).
- `:feature:drive:lintDebug` and `:feature:auto:lintDebug` report no issues.
- The Android Auto service is declared in the merged manifest of the phone app;
  check it with
  `adb shell dumpsys package ai.opencode.drive.debug | grep -i car`.
- The car UI was run in the Desktop Head Unit against a live server: sessions,
  a session's messages, quick replies and the voice reply screen.
- The media surface is in the phone APK (`DriveMediaService` in the merged
  manifest); checking it in Android Auto's launcher needs the phone unlocked or
  the car connected.
- `CarHomeLayoutTests` covers the car UI's pane breakpoint, display scale, parked-only
  keyboard, rail width and type caps. The UI was exercised on the Pixel at a 1920x720
  car window: two panes, live sessions, agent-only messages, Parked → Keyboard →
  typed text, and the Speak button opening the speech recognizer.
- `CarHomeScreenTest` (Compose instrumentation) covers selecting a session, the
  Parked → Keyboard composer, a fake voice result sending a prompt, approving a pending
  permission, reading the newest reply aloud, and muting it - 6/6 on the Bloo17 emulator.

## License

MIT, as upstream. See [LICENSE](LICENSE).
