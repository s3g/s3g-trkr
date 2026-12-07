#!/usr/bin/env bash
set -euo pipefail

profile=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
root="${TRKR_ROOT:-$(cd -- "$profile/../.." && pwd)}"
app="$profile/app"
if [[ $(uname -s) == Darwin ]]; then default_sdk="$HOME/Library/Android/sdk"
else default_sdk="$HOME/Android/Sdk"; fi
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$default_sdk}}"
tools="$sdk/build-tools/34.0.0"
android="$sdk/platforms/android-34/android.jar"
if [[ -z "${JAVA_HOME:-}" && $(uname -s) == Darwin ]]; then
    if jdk=$(/usr/libexec/java_home -v 17 2>/dev/null); then
        export JAVA_HOME="$jdk"
    elif command -v brew >/dev/null && jdk=$(brew --prefix openjdk@17 2>/dev/null); then
        export JAVA_HOME="$jdk/libexec/openjdk.jdk/Contents/Home"
    fi
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi

mkdir -p "$root/build"
work=$(mktemp -d "$root/build/thor-audio.XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
mkdir -p "$work/assets" "$work/generated" "$work/classes" "$work/dex"
cp "$app/assets/wired.sh" "$work/assets/wired.sh"
cp "$profile/Factory audio restart.sh" "$work/assets/factory.sh"

"$tools/aapt2" compile --dir "$app/res" -o "$work/res.zip"
"$tools/aapt2" link --manifest "$app/AndroidManifest.xml" -I "$android" "$work/res.zip" \
    -A "$work/assets" --java "$work/generated" --min-sdk-version 26 --target-sdk-version 34 \
    --version-code 2 --version-name 1.0.1 -o "$work/unsigned.apk"
javac --release 8 -encoding UTF-8 -cp "$android" -d "$work/classes" \
    "$work/generated/com/s3g/thoraudio/R.java" "$app"/src/com/s3g/thoraudio/*.java
jar cf "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --min-api 26 --lib "$android" --output "$work/dex" "$work/classes.jar"
(cd "$work/dex" && zip -q "$work/unsigned.apk" classes.dex)
"$tools/zipalign" -f 4 "$work/unsigned.apk" "$work/aligned.apk"

key="$root/.debug/trkr.keystore"
if [[ ! -f "$key" ]]; then
    (umask 077
    mkdir -p "$root/.debug"
    keytool -genkeypair -keystore "$key" -alias trkr-debug -storepass android \
        -keypass android -dname "CN=s3g TRKR Local Debug" -keyalg RSA -keysize 2048 -validity 10000)
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias trkr-debug --ks-pass pass:android \
    --out "$work/thor-audio.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$work/thor-audio.apk"
mv "$work/thor-audio.apk" "$root/build/thor-audio.apk"
printf 'Built %s\n' "$root/build/thor-audio.apk"
