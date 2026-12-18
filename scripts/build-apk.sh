#!/usr/bin/env bash
set -euo pipefail

root=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
if [[ $(uname -s) == Darwin ]]; then default_sdk="$HOME/Library/Android/sdk"
else default_sdk="$HOME/Android/Sdk"; fi
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$default_sdk}}"
tools="$sdk/build-tools/34.0.0"
android="$sdk/platforms/android-34/android.jar"
ndk="$sdk/ndk/${TRKR_NDK_VERSION:-30.0.16248370}"
if [[ ! -x "$tools/aapt2" || ! -f "$android" || ! -f "$ndk/build/cmake/android.toolchain.cmake" ]]; then
    printf 'Install Android Platform 34, Build Tools 34.0.0 and the selected NDK in %s.\n' "$sdk" >&2
    exit 1
fi
if [[ -z "${JAVA_HOME:-}" && $(uname -s) == Darwin ]]; then
    if jdk=$(/usr/libexec/java_home -v 17 2>/dev/null); then
        export JAVA_HOME="$jdk"
    elif command -v brew >/dev/null && jdk=$(brew --prefix openjdk@17 2>/dev/null); then
        export JAVA_HOME="$jdk/libexec/openjdk.jdk/Contents/Home"
    fi
fi
if [[ -n "${JAVA_HOME:-}" ]]; then export PATH="$JAVA_HOME/bin:$PATH"; fi
javac -version

build="$root/build"
manifest="$root/AndroidManifest.xml"
output="$build/s3g-trkr.apk"
extra_sources=()
if [[ ${1:-} == --performance ]]; then
    manifest="$root/tests/android/AndroidManifest.xml"
    output="$build/trkr-performance.apk"
    extra_sources=("$root/tests/android/PerformanceActivity.java" "$root/tests/android/PanelNavigationCheck.java")
elif [[ $# != 0 ]]; then
    printf 'Usage: %s [--performance]\n' "$0" >&2
    exit 2
fi
native="$build/android-arm64"
analysis_deps="${TRKR_ANALYSIS_DEPS:-$root/../s3g-thru/third_party}"
cmake -S "$root" -B "$native" -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release -DTRKR_ANALYSIS_DEPS="$analysis_deps"
cmake --build "$native" --parallel

work=$(mktemp -d "$build/apk.XXXXXXXX")
trap 'rm -r -- "$work"' EXIT
mkdir -p "$work/classes" "$work/dex" "$work/lib/arm64-v8a"
cp -R "$root/assets" "$work/assets"
mkdir -p "$work/assets/licenses"
cp "$root/LICENSE" "$work/assets/licenses/s3g-TRKR-LICENSE.txt"
cp "$root/THIRD_PARTY_NOTICES.md" "$work/assets/licenses/THIRD_PARTY_NOTICES.md"
if [[ -f "$ndk/NOTICE.toolchain" ]]; then
    cp "$ndk/NOTICE.toolchain" "$work/assets/licenses/Android-NDK-NOTICE.toolchain.txt"
fi
if [[ -f "$analysis_deps/flucoma-core/include/flucoma/algorithms/public/MelBands.hpp" &&
      -f "$analysis_deps/eigen/Eigen/Core" ]]; then
    cp "$analysis_deps/flucoma-core/LICENSE.md" "$work/assets/licenses/FluCoMa-LICENSE.txt"
    for license in "$analysis_deps"/eigen/COPYING.*; do cp "$license" "$work/assets/licenses/Eigen-${license##*/}"; done
fi
cache="${TRKR_SHIZUKU_CACHE:-$build/shizuku}"
bash "$root/scripts/shizuku-deps.sh" "$cache"
classpath="$android:$cache/annotation-1.3.0.jar"
libraries=()
for artifact in api provider shared aidl; do
    library="$work/$artifact.jar"
    unzip -p "$cache/$artifact-13.1.5.aar" classes.jar > "$library"
    libraries+=("$library")
    classpath="$classpath:$library"
done
mkdir -p "$work/generated"
"$tools/aidl" -o"$work/generated" "$root/src/aidl/com/s3g/trkr/IUsbMidi.aidl"
javac --release 8 -encoding UTF-8 -classpath "$classpath" \
    -d "$work/classes" "$root"/src/com/s3g/trkr/*.java "$root"/src/com/s3g/finder/*.java "$work/generated/com/s3g/trkr/IUsbMidi.java" ${extra_sources[@]+"${extra_sources[@]}"}
jar cf "$work/classes.jar" -C "$work/classes" .
"$tools/d8" --min-api 26 --lib "$android" --output "$work/dex" "$work/classes.jar" "${libraries[@]}"
"$tools/aapt2" compile --dir "$root/res" -o "$work/resources.zip"
"$tools/aapt2" link -R "$work/resources.zip" --manifest "$manifest" -I "$android" -A "$work/assets" \
    --min-sdk-version 26 --target-sdk-version 34 --version-code 76 --version-name 0.27.8-test.10 \
    -o "$work/trkr.apk"
cp "$work/dex/classes.dex" "$work/"
cp "$native/libtrkr.so" "$work/lib/arm64-v8a/"
for strip in "$ndk"/toolchains/llvm/prebuilt/*/bin/llvm-strip; do
    if [[ -x "$strip" ]]; then "$strip" --strip-unneeded "$work/lib/arm64-v8a/libtrkr.so"; break; fi
done
(cd "$work" && zip -q trkr.apk classes.dex lib/arm64-v8a/libtrkr.so)
"$tools/zipalign" -f 4 "$work/trkr.apk" "$work/aligned.apk"

key="$root/.debug/trkr.keystore"
if [[ ! -f "$key" ]]; then
    (umask 077
    mkdir -p "$root/.debug"
    keytool -genkeypair -keystore "$key" -alias trkr-debug -storepass android \
        -keypass android -dname "CN=s3g TRKR Local Debug" -keyalg RSA -keysize 2048 -validity 10000)
fi
"$tools/apksigner" sign --ks "$key" --ks-key-alias trkr-debug --ks-pass pass:android \
    --out "$work/s3g-trkr.apk" "$work/aligned.apk"
"$tools/apksigner" verify "$work/s3g-trkr.apk"
mv "$work/s3g-trkr.apk" "$output"
printf 'Built %s\n' "$output"
