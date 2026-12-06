# Build and test s3g TRKR

[Installation and quick start](../README.md)

## Build an APK

Install Bash, CMake, JDK 17, `zip`, Android Platform 34, Build Tools 34.0.0,
and Android NDK 30.0.16248370. Set `ANDROID_SDK_ROOT` to your SDK directory if
it lives outside the default Android SDK location. To select another installed
NDK, set `TRKR_NDK_VERSION` to its directory name under the SDK's `ndk` folder.

Build from the repository root.

```sh
bash scripts/build-apk.sh
```

The script writes `build/s3g-trkr.apk` for `arm64-v8a`. The Android minimum
SDK is 26. To install or update the build, connect the Thor over USB.

```sh
adb install -r build/s3g-trkr.apk
```

The script generates a local signing key in `.debug/` on the first build.
Keep that key private and retain it for in-place updates to builds signed
with it. Android requires the same signing identity for an in-place update
to `com.s3g.trkr`. Save a song backup before switching to an APK signed with a
different key. [Song backups](guide.md#song-files-and-pattern-packs)

### Optional FluCoMa analysis

Source builds without the optional headers use spectral flux for waveform
transient detection.
To build with FluCoMa Core MelBands, provide FluCoMa Core and Eigen headers in
the layout used by s3g Thru. The script checks the sibling `s3g-thru/third_party`
directory by default. Set `TRKR_ANALYSIS_DEPS` to use a different directory.
The dependency license notices ship inside the APK under `assets/licenses/`
when those headers are present.

## Tests

The portable C++ engine tests run on the computer.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host
ctest --test-dir build/host --output-on-failure
```

Run the Java WAV reader and cue tests with JDK 17.

```sh
javac -d build/java-test src/com/s3g/trkr/Wav.java src/com/s3g/trkr/WavCues.java \
  src/com/s3g/trkr/VoicePatch.java tests/WavTest.java tests/WavCuesTest.java
java -cp build/java-test com.s3g.trkr.WavTest
java -cp build/java-test com.s3g.trkr.WavCuesTest
```

The grid migration and recall test uses Platform 34's `android.jar`. Set
`ANDROID_JAR` to that file's path.

```sh
javac -cp "$ANDROID_JAR" -d build/pattern-test \
  src/com/s3g/trkr/Pattern.java src/com/s3g/trkr/VoicePatch.java \
  src/com/s3g/trkr/Burst.java src/com/s3g/trkr/SongWarps.java tests/GridMigrationTest.java
java -cp "build/pattern-test:$ANDROID_JAR" com.s3g.trkr.GridMigrationTest
```

## Thor diagnostics

The C++ engine renders 192-frame stereo blocks on an urgent-priority
AudioTrack worker. TRKR requests the fast track and starts with a
960-frame buffer target for the Thor's regular speaker route.
The negotiated route and buffer may vary. Use `adb logcat -s TRKR TRKR-audio`
to see display assignment, audio route, buffer, underruns, deadline misses
and the render p99 bucket. These render measurements cover processing time
on the audio worker. Physical input-to-sound latency requires its own measurement.
