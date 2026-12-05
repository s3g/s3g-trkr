# s3g TRKR

A four-lane polymetric sound tracker for the AYN Thor. The top display shows the
tracker. The lower touchscreen edits the selected lane, and the controls move
beside the grid when Android exposes a single display.

## Prototype 0.1

- **PATTERN** edits the independently looping HIT, LEVEL, and ROUTE columns.
  HIT plays a drum, LEVEL sets the accent, and ROUTE opens or closes outgoing
  routes on its current row. Each column supports 1–16 rows.
- **ROUTES** sets the chance and delay in transport steps for each destination.
  An arrival plays the destination lane at its current position and can continue
  for one more hop. Coincident arrivals coalesce, and an authored or played hit
  takes priority over an arrival on the same lane and step.
- **SOUND** selects any of six synthesized drum models per lane and sets its
  level. The pattern and lane settings persist locally.
- **Thor controls** use Start to play or pause, the D-pad to move, Select to
  toggle the selected cell, ABXY to play the lanes, and L1 to cycle columns.
  Hold R1 and press a source and a destination button to open a temporary bridge.
  L2 and R2 reduce or raise the chance of enabled routes while held.

Playback starts with a factory pattern at 124 BPM. A pad hit while stopped
auditions the drum. A pad hit while running can also travel. The upper display
shows authored hits in amber, arrivals in mint and pending arrivals in violet.

## Build and test

Use CMake, JDK 17, Android platform and build tools 34, and NDK 30.0.16248370.
There are no Gradle or runtime dependencies outside the Android platform.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host
ctest --test-dir build/host --output-on-failure
bash scripts/build-apk.sh
adb install -r build/s3g-trkr.apk
```

The APK uses the package ID `com.s3g.trkr`. Keep the generated local key in
`.debug/` to sign later updates to the same installation.

## Thor audio

The native C++ renderer owns the sample clock and processes 192-frame blocks.
An urgent-priority worker keeps PCM16 stereo AudioTrack warm while the app is
foregrounded and requests the low-latency mode at the device sample rate.
It starts at two device bursts when Android grants the fast track. The
Thor's regular speaker mixer uses a 960-frame starting target at 48 kHz
because a 768-frame target produced underruns. The worker expands the
buffer if Android reports new underruns. The tracker display follows the
AudioTrack playback position.

`adb logcat -s TRKR TRKR-audio` reports the display assignment, actual stream
configuration, route, underruns and a 50 µs-bucketed render p99. Render p99 and
buffer duration are separate from measured button-to-sound latency.

The initial Thor speaker check on Android 13 sustained 36 seconds of the factory
pattern at 48 kHz and 960 frames, with zero reported underruns, zero missed
4 ms render deadlines, and a render p99 at or below 100 µs in each logged
window. Both screens were verified, including gamepad key injection on the
upper display and touch on the lower display. Physical button-to-sound
latency and headphone and USB output still need measurement.

The first build covers synthesized drums, local playback and route performance.
Sample and slice engines, external MIDI, tempo editing and Imprint capture are
planned for subsequent builds.
