# OpenCode for Android: the car UI

This fork adds OpenCode's own car interface in `:feature:auto`. It deliberately
uses **no Android Auto template or media components**: Google's car UI only
draws its own templates (or media/notification surfaces), while this interface
is built from OpenCode's design system instead.

## What it is

`CarHomeActivity` is an adaptive Compose screen:

- **Adaptive**: at 900 dp and wider the session rail and chat sit side by side;
  a narrower window gets one pane with the rail as a full-screen list. Sizes
  scale from a 1280x720 reference.
- **Voice-first**: the Speak pill starts the car's speech recognizer; quick
  actions (Continue, Status, Fix it) are one tap. While driving, the newest
  agent reply is read aloud (`TextToSpeech`) with a Mute / Read aloud toggle;
  parking stops the read-out.
- **Keyboard only while parked**: the Parked toggle reveals the Keyboard
  button and the composer. On Automotive OS the Parked/Driving state follows
  the car's UX restrictions (`CarUxRestrictionsManager`, reached by reflection
  because `android.car` is not in the standard SDK); a manual choice overrides
  it, and on a phone the manual toggle is the only source.
- **Agent replies only**: the chat lists just the agent's messages, flattened
  from Markdown for the car (`carPlainText`).
- **Honest startup**: until the saved server finishes loading from disk the
  pane says Connecting…, not "No server connected"; returning to the app
  re-reads the server and the open session.
- **Hands-off while driving**: with a session open and the agent running, the
  car UI refreshes it every 3 s (bounded) so the newest reply is read aloud
  without the driver touching Refresh.
- Data goes through `:feature:drive`, the same OpenCode server client the phone
  app uses.

## Where it runs

- **Phone/tablet**: a normal activity on a large screen. Open it from
  **Settings → Car mode** or the **Car mode** Quick Settings tile.
- **Automotive OS**: the `CarHomeLauncher` activity alias appears in the car
  launcher when the device reports `FEATURE_AUTOMOTIVE` (phones keep a single
  OpenCode icon). The activity is `distractionOptimized=true`: it enforces the
  driving restrictions itself (voice-only driving, the keyboard only while
  parked, read-aloud), so the car keeps it on screen while moving.
- **Not Android Auto projection**: a fully custom UI cannot be shown there -
  Android Auto only draws its own templates and media surfaces. This fork
  intentionally has none of those components.

## Build and test

Needs JDK 17 and an Android SDK with platform 37 (as upstream).

```sh
./gradlew :app:assembleDebug
./gradlew :feature:auto:testDebugUnitTest
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`.

Releases (signed with the project key, so they install over each other) are at
<https://github.com/ServerReset/opencode-android/releases>.

## Testing

- `CarHomeLayoutTests` - pane breakpoint, display scale, parked-only keyboard,
  rail width, type caps.
- `CarTextTests` - the Markdown flattening.
- `:app`'s own JVM suite (`./gradlew :app:testDebugUnitTest`) - 182 tests,
  0 failures on the 0.22.1 tree (the pairing, server-switching, notification
  and live-activity reducers included).
- The remaining module suites on the same tree - `:core` 143, `:server` 378,
  `:feature:settings` 127, `:feature:session` 877, `:feature:drawer` 553,
  `:feature:transcript` 250, `:feature:composer` 217, `:feature:voice` 760,
  `:feature:media` 13 - 3318 tests, 0 failures. One timing assertion in
  `AgentFileLoadingTests` failed once on the loaded shared VM and passed on
  rerun; it measures a JSON-formatting duration, not behaviour.
- On a foldable AVD (Fold-in, 7.6 in, API 37, 1768x2208): 0.22.1 installs,
  pairs with a live server and renders the sessions list and the session
  pane, and the 16 `CarHomeScreenTest` cases pass there too - the form
  factor a reported device failure needed.
- `CarRestrictionsTests` - restriction mapping, manual precedence, and the
  unavailable probe on phones.
- `CarHomeGoldenTest` - renders `CarHomeScreen` with Robolectric at 1920x720 and
  compares it with the golden PNGs (default, car-driven Driving, car-driven
  Parked) within a 0.5% mean-channel tolerance.
- `CarHomeScreenTest` (instrumentation, in `:app`) - session selection, the
  parked-only composer, a fake voice result that sends a prompt, approving a
  permission, read-aloud and mute, and touch-target/label assertions. All 16
  pass on the `car-emulator` VM's Android Automotive emulator:

  ```sh
  adb install -r app-debug.apk
  adb install -r app-debug-androidTest.apk
  adb shell am instrument --user 10 -w -e class ai.opencode.app.CarHomeScreenTest \
      ai.opencode.drive.debug.test/androidx.test.runner.AndroidJUnitRunner
  # OK (16 tests)
  ```

  Keep the car parked first: an injected VHAL drive event can leave
  `CarDrivingState` latched in MOVING, and the distraction-optimized overlay
  then covers the test activity mid-test (`No compose hierarchies found`).
  Check `adb shell dumpsys car_service | grep 'Current Driving State'`
  (0 = parked) and inject gear/speed changes back to park before running.

The car UI was also exercised at 1920x720 and 800x480 on a Pixel, and on an
Automotive OS emulator (launcher alias started, restriction probe observed
Parked → Driving → Parked). On the `car-emulator` VM's Android Automotive
emulator (API 36.1) it pairs with a live server, lists and opens real
sessions, and stays on screen while the VHAL reports drive (the filter row
and keyboard disappear; they return in park) - see the 0.22.1 release notes.
