# s3g TRKR

A percussion-oriented value-grid sequencer for the AYN Thor. The upper display
shows the active plane. The lower display has head, grid, table, and sound
pages. On a single display, the controls sit beside the upper grid.

## Four planes

Each plane has a 16 × 16 table and four independent heads. Heads sharing
an ABXY letter form a group. A visit by the Pitch/Speed head triggers the group
and takes a snapshot of its current Velocity, Chance, and FX values. A pinned
pitch head repeats its value once per beat at 1×. A pinned modifier holds its
value while other heads move.

| Plane | Cell meaning |
| --- | --- |
| Pitch / Speed | MIDI note or playback ratio, with MIDI note 48 at 1× |
| Velocity | Strike strength 0–127. Zero makes a rest. |
| Chance | Probability 0–100% per sequenced hit |
| FX | Blank, sample reverse, two or three strikes, or choke before the new hit |

The recorded path fills its cells with the group's color. Shared path cells
split their background between the groups. Set each plane to **Bounce** or
**Cross**. A new shared cell between moving
heads flashes. Bounce reverses those heads on their paths. Cross leaves their
directions alone. Positions are taken from the audio clock and the flash uses
the existing cell bounds.

## Play and edit

- **Start** plays or pauses. **Select** cycles planes, or hold **Select** and
  press **A/B/X/Y** to choose a plane directly. **ABXY** alone selects the head
  group. **R1 + ABXY** plays a hit using that group's current values.
- The **D-pad** moves the edit cursor. **L1 + left stick** changes the value
  one unit horizontally or five units vertically. **L2** pins at the cursor.
  **R2** jumps to the cursor. A jump to a stored path cell resumes from that
  cell. An off-path jump reads the cell for one dwell, then rejoins the path.
- Drag directly on the upper value table to record up to 256 cell visits in
  order. The lower **GRID** page is a second touch surface for the same table.
  On the pitch plane, touching cells while stopped auditions them during the
  gesture. Tap once to pin. Press **JUMP** on HEAD to make the next tap jump
  without replacing the path.
- Tap **16 × 16** in the upper header or press the right stick for an 8 × 8
  view around the cursor. The D-pad scrolls the zoomed view at its edges.
- On **HEAD**, choose **SNAP** to space captured visits evenly, or **WARP** to
  map their original timing and release into the selected 1, 2, or 4 bars.
  Playback runs on a 96-tick-per-quarter-note grid. The selected head has a
  half, normal, or double rate. **REWIND** restores the saved path starts.
- On **TABLE**, edit values or lock cells against fills. Pitch fill and shuffle
  use the selected root and scale. The Euclidean fill visits unique cells in
  the selected head's path, or row order when the head is pinned. It distributes
  accents on Velocity, gates on Chance, repeats on FX, or octave accents on Pitch.

## Sound and MIDI

Each group can play a synthesized kick, snare, hat, metal, tom or clap. **SAMPLE**
loads one WAV per group. **SLICE** reads 2–16 equal regions from that WAV,
addressed by note relative to 48. Its Pitch mode keeps slices at their original
rate, and Speed mode applies the ratio in the cell. **LOAD WAV** accepts mono
or stereo 16-bit PCM WAV, 8–96 kHz, up to 30 seconds, through the Android file
picker.

Set each group's output to **INT**, **MIDI**, or **BOTH**. Choose a MIDI
destination and channel on SOUND. MIDI notes carry the raw pitch and velocity
from the same resolved strike used by the internal engine. A separate output
thread sends MIDI 1.0 note ons and offs. It uses the AudioTrack frame clock
for timing when available. The MIDI port is selected per session.

Patterns persist locally. The 6 × 5 tables from 0.2.0 open in the top-left of
the 16 × 16 tables with existing paths, timing and locks mapped onto the same
coordinates. New edits use a separate data key. WAV references use Android's
document permissions.

## Build and test

Use CMake, JDK 17, Android Platform and Build Tools 34, and NDK 30.0.16248370.

```sh
cmake -S . -B build/host -DCMAKE_BUILD_TYPE=Release
cmake --build build/host
ctest --test-dir build/host --output-on-failure
bash scripts/build-apk.sh
adb install -r build/s3g-trkr.apk
```

Keep the generated key in `.debug/` to sign updates to `com.s3g.trkr`.
The C++ core renders 192-frame stereo blocks on the existing urgent-priority
AudioTrack worker. TRKR requests the fast track and starts the Thor's regular
speaker mixer at the previously measured 960-frame target. Use
`adb logcat -s TRKR TRKR-audio` for display assignment, the negotiated stream,
buffer, underruns, render deadline misses, and the render p99 bucket.

The portable WAV reader check can also be run with JDK 17:

```sh
javac -d build/java-test src/com/s3g/trkr/Wav.java tests/WavTest.java
java -cp build/java-test com.s3g.trkr.WavTest
```

To check grid migration and recall off-device, point `ANDROID_JAR` at
Platform 34's `android.jar`:

```sh
javac -cp "$ANDROID_JAR" -d build/pattern-test \
  src/com/s3g/trkr/Pattern.java tests/GridMigrationTest.java
java -cp "build/pattern-test:$ANDROID_JAR" com.s3g.trkr.GridMigrationTest
```

The 0.2.1 Thor check recorded all 16 cells of an A16–P16 swipe through the
upper Android touch input, with the full row tinted in head A's color. The
8 × 8 zoom kept P16 in view, and host tests checked migration and collision
encoding at that corner.

The first 0.2.0 Thor run verified both displays and live path drawing. The
built-in speaker route at 48 kHz and 960 frames logged over 80 seconds of
playback, zero underruns, zero render deadline misses, and p99 at or below
150 µs in the reported five-second windows. Host checks cover collision
timing, independent heads, pause and jump, stereo sample reads, WAV decoding,
and the event data shared with MIDI. External MIDI timing, document-picker
import, and physical button-to-sound latency still need dedicated device tests.
