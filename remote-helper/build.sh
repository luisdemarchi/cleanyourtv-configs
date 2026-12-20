#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
build_tools="$sdk/build-tools/34.0.0"
android_jar="$sdk/platforms/android-34/android.jar"
java_bin="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}/bin"
mkdir -p build/classes build/dex
"$build_tools/aapt" package -f -m -J build -M AndroidManifest.xml -S res -I "$android_jar"
"$java_bin/javac" --release 17 -classpath "$android_jar" -d build/classes $(find src -name '*.java')
"$java_bin/jar" cf build/classes.jar -C build/classes .
"$build_tools/d8" --lib "$android_jar" --min-api 26 --output build/dex build/classes.jar
"$build_tools/aapt" package -f -M AndroidManifest.xml -S res -I "$android_jar" -F build/unsigned.apk
(cd build/dex && zip -q -u ../unsigned.apk classes.dex)
"$build_tools/zipalign" -f 4 build/unsigned.apk build/aligned.apk
key="${TV_HELPER_KEYSTORE:-$HOME/.android/debug.keystore}"
"$build_tools/apksigner" sign --ks "$key" --ks-key-alias androiddebugkey --ks-pass pass:android \
    --key-pass pass:android --out build/casa-tv-remote.apk build/aligned.apk
"$build_tools/apksigner" verify --verbose build/casa-tv-remote.apk
