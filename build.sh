#!/usr/bin/env bash
# Build SuperDex: APK debug, APK release, dan AAB. Hasil disalin ke folder dist/.
# Prasyarat: JDK 17+, Android SDK (ANDROID_HOME atau local.properties berisi sdk.dir), koneksi internet pertama kali.
set -euo pipefail
cd "$(dirname "$0")"
chmod +x ./gradlew
./gradlew --no-daemon :app:assembleDebug :app:assembleRelease :app:bundleRelease
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/SuperDex-debug.apk
cp app/build/outputs/apk/release/app-release.apk dist/SuperDex-release.apk
cp app/build/outputs/bundle/release/app-release.aab dist/SuperDex-release.aab
echo "Selesai. Lihat folder dist/"
