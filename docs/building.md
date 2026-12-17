# Build and test s3g TRKR

For shared Thor controls, layout measurements and on-device comparison checks, see the [Thor GUI style guide](https://github.com/s3g/s3g-rout/blob/main/THOR_GUI_STYLE.md).

[Installation and quick start](../README.md)

## Build an APK

Install Bash, CMake, JDK 17, `zip`, Android Platform 34, Build Tools 34.0.0,
and Android NDK 30.0.16248370. Set `ANDROID_SDK_ROOT` to your SDK directory if
it lives outside the default Android SDK location. To select another installed
NDK, set `TRKR_NDK_VERSION` to its directory name under the SDK's `ndk` folder.

The first build downloads the pinned Shizuku libraries for the USB MIDI switch. Later builds reuse the verified files in `build/shizuku`. Set `TRKR_SHIZUKU_CACHE` to use an existing dependency cache.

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
  src/com/s3g/trkr/VoicePatch.java src/com/s3g/trkr/{TonePages,FullFmPatch,FullResonPatch,FullTablePatch,FullNoisePatch,GrainPatch,WeavePatch,SamplePatch,LowformPatch,MotionPatch}.java \
  tests/WavTest.java tests/WavCuesTest.java
java -cp build/java-test com.s3g.trkr.WavTest
java -cp build/java-test com.s3g.trkr.WavCuesTest
```

The grid migration and recall test uses Platform 34's `android.jar`. Set
`ANDROID_JAR` to that file's path.

```sh
javac -cp "$ANDROID_JAR" -d build/pattern-test \
  src/com/s3g/trkr/{Pattern,VoicePatch,TonePages,FullFmPatch,FullResonPatch,FullTablePatch,FullNoisePatch,GrainPatch,WeavePatch,SamplePatch,LowformPatch,MotionPatch}.java \
  src/com/s3g/trkr/Burst.java src/com/s3g/trkr/SongWarps.java \
  src/com/s3g/trkr/MixEffects.java src/com/s3g/trkr/{GridClipboard,TableHistory}.java tests/GridMigrationTest.java
java -cp "build/pattern-test:$ANDROID_JAR" com.s3g.trkr.GridMigrationTest
```

## Thor diagnostics

The C++ engine renders 192-frame stereo blocks on an urgent-priority
AudioTrack worker. One block is 4 ms at 48 kHz and 2 ms at 96 kHz.
Live mixer drags send a compact snapshot of levels, pans, sends and effects.
Pattern edits and kit loads still use full snapshots.

`adb logcat -s TRKR TRKR-audio` reports the route, buffer and underruns,
render time, time to prepare each block for the write, and time in the
device write. The settings counters distinguish full and compact updates.
Write timing includes time waiting for AudioTrack to make room. Measure
physical output latency separately.

### Performance test APK

```sh
bash scripts/build-apk.sh --performance
adb install -r build/trkr-performance.apk
```

Open **TRKR Performance Test** on the Thor and choose **System 48** for
the speaker or jack, or select a rate with the Audiohub attached. The test
animates the two displays with a fixed fixture and runs a short song with
WAV kit changes, full settings edits, mixer-only edits, and two smaller
buffer candidates. The candidates run at fixed sizes so underruns stay
visible. The regular app retains its adaptive buffer settings.

The test runs independently of USB debugging. When it finishes, reconnect
and use the following commands to retrieve the reports for the routes you ran.

```sh
adb shell -n run-as com.s3g.trkr.performance cat files/performance-system.json
adb shell -n run-as com.s3g.trkr.performance cat files/performance-audiohub48.json
adb shell -n run-as com.s3g.trkr.performance cat files/performance-audiohub96.json
```

For a short USB-connected run use
`adb shell am start -n com.s3g.trkr.performance/com.s3g.trkr.PerformanceActivity --ei autorun 0 --ei seconds 10`.
In **Latency** mode, **A** plays a short tone through the sample engine
and **B** plays a reference tone through the output check.
To arm it from ADB, replace the `autorun` and `seconds` extras with
`--ez latency true`. Add `--ei latencyBuffer 768` or `--ei latencyBuffer 576`
to measure a fixed buffer on the jack.
The test logs the Android input event and dispatch timestamps under
`TRKR-perf`. Use an analog capture with synchronized clocks to measure
the elapsed time from input event to output.

To diagnose an audible gap on a device with USB debugging, capture the audio log while reproducing it.

```sh
adb logcat -s TRKR-audio:I
```

An `XRUN +N` line reports the increase in Android output underruns since the previous check (every 64 audio blocks). At 48 kHz this covers about 256 ms. The line gives the page, surface and last navigation action at the slowest render in that interval. `peakRenderWallUs` and `sameBlockCpuUs` describe that same block. A large gap between them indicates time the render thread spent off CPU. `queue/buffer` gives the queued frames and buffer size when the counter was read.

Each configured bank lists its playback state and four lane engines. A stopped bank can still show `signal` during a tail or an audition. With bank-local ducking, `sampleMaxUs` gives the largest sampled render time for that bank in the interval (one block in 16 is sampled). Global ducking renders the banks together and reports the rack timing. The log gives context for the underrun, whose exact frame Android does not report.

Wake both Thor displays and run the panel navigation check with the performance APK installed.

```sh
adb shell am instrument -w com.s3g.trkr.performance/com.s3g.trkr.PanelNavigationCheck
```

The check opens the instrument under the test app’s package, exercises touch on both displays, and compares button rendering across pages. Add `-e screenshots true` before the component name to save page captures in the test app’s files directory.

To investigate audio underruns while opening windows, run the same instrumentation with
`-e audioWindows true`. It plays a four-lane pattern through the production panels and
compares Grid playback with repeated visits to Setup, its Settings, Files and Output windows,
and the Scenes library. A second pass adds a percussion bank. To test a specific number of active banks, add `-e windowBanks N` (1–8). The report lists new Android
XRUNs, DSP deadline misses and the worst observed render p99 for each phase. The test uses
the isolated package and creates its own temporary scene entries.

On Thor’s 1920 × 1080 upper display the six envelope plots are checked against ROUT. PERC and SYNTH measure 1800 × 461 pixels for Amp and 1800 × 304 for Filter. SAMPLE measures 1800 × 403 and 1800 × 249. The test checks the edges, the touch targets and the order of D-pad focus. The separate lower-screen Locks pages keep the selected cell visible above them.

For a visual comparison after changing shared controls, check the sound browser, engine tabs and footer, Mix, Sends, FX, Output, Tempo, Slice Edit and Chains. Check the lower Scenes, Patterns, Kits, Files, Setup and Record pages by opening each from its button and returning through Back. Compare with the installed ROUT build on the same display and font settings.
