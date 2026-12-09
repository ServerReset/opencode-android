# Getting OpenCode Drive onto a retail head unit

Android Auto validates Car App Library apps against a server-side allowlist.
A sideloaded APK is denied even with developer mode's **Unknown sources** on
(the host logs `CAR.VALIDATOR: Package DENIED; failed all other checks`). The
supported way in is an install recorded by the Play Store - an internal test
track is enough. A developer head unit (Desktop Head Unit, AAWireless in
developer mode, an AAOS developer image) also works and is how this fork was
tested.

## What is already prepared

- A Play upload keystore: `/share/tools/secrets/opencode-drive-upload.jks`
  (alias `drive-upload`), password in
  `/share/tools/secrets/opencode-drive-upload.password`.
  **Keep both.** Play App Signing keeps the real app-signing key; this is the
  upload key, and losing it means a new upload key request.
- `app/build.gradle.kts` signs the release bundle from these environment
  variables when they are set:

  ```sh
  export DRIVE_UPLOAD_STORE_FILE=/share/tools/secrets/opencode-drive-upload.jks
  export DRIVE_UPLOAD_STORE_PASSWORD="$(cat /share/tools/secrets/opencode-drive-upload.password)"
  export DRIVE_UPLOAD_KEY_ALIAS=drive-upload
  export DRIVE_UPLOAD_KEY_PASSWORD="$DRIVE_UPLOAD_STORE_PASSWORD"
  ./gradlew :app:bundleRelease
  # app/build/outputs/bundle/release/app-release.aab
  ```

## Play Console (once)

1. Create a Play Console developer account for the Google account that owns
   `ServerReset` (one-time registration fee).
2. **Create app**: name "OpenCode Drive", default language English, app
   (not game), free.
3. **App content**: fill in privacy policy, data safety, and the rest of the
   declarations. The app connects to a server the user runs; there is no
   analytics in this fork.
4. **Testing > Internal testing > Create new release**: upload
   `app-release.aab` from the build above. Let Play App Signing handle the app
   signing key (the uploaded bundle uses the upload key).
5. Add your Google account under **Testers**, save, and copy the opt-in link.
6. Open the opt-in link on the phone, install OpenCode Drive from Play, and
   open Android Auto. Android Auto now sees a Play-installed template app.

## Wear OS

`ai.opencode.drive.wear` is a separate application id, so it is a second Play
listing (or keep sideloading it with `adb install`). It is a normal Wear OS app
and does not need Android Auto's allowlist.

## Keeping versions straight

- `ai.opencode.drive` - Play/release phone app.
- `ai.opencode.drive.debug` - sideloaded debug phone app (installs beside the
  Play one, different signing key).
- `ai.opencode.drive.wear` - Wear OS app.
