#!/bin/sh
# Build the phone app (with the Android Auto service) and the Wear APK on the
# Ubuntu build VM that has JDK 17 and the Android SDK.
set -eu
VM="${VM:-vm}"
DEST="${DEST:-opencode-drive}"
rsync -a --delete --exclude '.git' --exclude 'build' --exclude '.gradle' "$(dirname "$0")/../" "$VM:$DEST/"
ssh "$VM" "cd ~/$DEST && ANDROID_HOME=\$HOME/Android/Sdk ./gradlew :app:assembleDebug :wear:assembleDebug :feature:drive:testDebugUnitTest --console=plain"
