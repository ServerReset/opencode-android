# OpenCode Drive

A fork of [OpenCode for Android](https://github.com/anomalyco/opencode-android)
that adds two driving surfaces on top of the phone app:

- **Android Auto / Automotive** (`:feature:auto`) - the phone app projects a
  session browser into the car.
- **Wear OS** (`:wear`) - a standalone watch app with the same session browser,
  voice replies and a stop button.

Both talk to the same self-hosted OpenCode server as the phone app, through the
same `:server` client.

## What you can do from the car

| Screen | What it does |
|---|---|
| Sessions | Every root session on the computer, newest first, with Working/Idle and the project. Scroll to the end for **Load more sessions**, or tap **Search sessions** and say a name. |
| Session | The newest messages, newest first. A permission the agent is blocked on becomes **Approve once** / **Reject**. After three auto-refreshes it offers a **Tap to refresh** row. |
| Reply | One-tap instructions (Continue, Fix what failed and continue, What’s the status?, Run the tests) or **Speak a reply** through the car's voice input. |
| Stop | Interrupts the run (`POST /api/session/:id/interrupt`). |

The car app runs inside the phone app's process, so it uses the server the
phone is already paired with - no second login in the car. A debug build allows
every car host; a release build allows the Android Auto and Automotive template
hosts from the Car App Library's sample allowlist.

The session screen stops auto-refreshing after three updates and asks the
driver to tap Refresh: the car host allows five templates per task, and a run
that never settles must not spend the quota.

## What you can do from the watch

- Browse sessions, open one, read its recent messages.
- **Speak** a reply (the watch's speech recognizer), type one, or tap a
  suggestion (Continue, Fix what failed and continue, What's the status?, Run
  the tests).
- Approve or reject a pending permission.
- Stop the run (tap twice).
- Set the server URL, username and password on the watch itself, under
  **Server settings**.

The watch app is a separate APK (`ai.opencode.drive.wear`) and keeps its own
copy of the server connection, because the watch may be away from the phone.

## Layout

```
feature/drive/   shared driving logic: session rows, message flattening, server calls
feature/auto/    Android Auto / Automotive (Car App Library) screens and service
wear/            Wear OS app (Wear Compose Material 3)
```

`feature/drive` maps `OpenCodeTranscriptItem`s to short, glanceable
`DriveMessage`s (tool calls keep their name and one-line detail; reasoning and
housekeeping rows are dropped), computes the running set for the session list,
and wraps the few `OpenCodeClient` calls the two surfaces need.

## Build

Needs JDK 17 and an Android SDK with platform 37 (same as upstream).

```sh
./gradlew :app:assembleDebug     # phone app with the Android Auto service
./gradlew :wear:assembleDebug    # Wear OS APK
./gradlew :feature:drive:testDebugUnitTest
```

The phone APK is `app/build/outputs/apk/debug/app-debug.apk`; the watch APK is
`wear/build/outputs/apk/debug/wear-debug.apk`.

Prebuilt debug APKs are attached to the fork's release:
<https://github.com/ServerReset/opencode-android/releases/tag/drive-v0.1.0>.

## Install

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r wear/build/outputs/apk/debug/wear-debug.apk   # on the watch
```

The fork uses the application id `ai.opencode.drive` (debug:
`ai.opencode.drive.debug`), so it installs beside the official OpenCode app.
Debug builds are signed with the machine's debug key: uninstall the previous
debug build before installing one built elsewhere.
Pair the phone app with your computer as usual; the car picks that server up.
On the watch, open **Server settings** and enter the same server address and
credentials.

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

## Test with the Desktop Head Unit

1. Enable Android Auto developer mode and start the **head unit server**
   (overflow menu).
2. `adb forward tcp:5277 tcp:5277` from the machine running the DHU.
3. Run `desktop-head-unit` from `$ANDROID_HOME/extras/google/auto`.


## Testing

- `feature/drive` has JVM tests for relative times, running-root detection and
  the message flattening; `feature/auto` has Robolectric tests for the car
  templates (sessions, session list, reply menu, voice search, session search).
- `:feature:drive:lintDebug`, `:feature:auto:lintDebug` and `:wear:lintDebug`
  report no issues.
- The Android Auto service is declared in the merged manifest of the phone app;
  check it with
  `adb shell dumpsys package ai.opencode.drive.debug | grep -i car`.
- The car UI was run in the Desktop Head Unit against a live server: sessions,
  a session's messages, quick replies and the voice reply screen.
- The Wear APK was run on a Wear emulator against a live server: sessions, a
  session's messages, the reply screen and its voice intent.

## License

MIT, as upstream. See [LICENSE](LICENSE).
