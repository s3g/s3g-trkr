# s3g TRKR

s3g TRKR is a percussion sequencer for the AYN Thor. Draw a route across a grid
of values to make a rhythm, then draw another route for velocity, chance, or
effects. Four independent head groups can run different path lengths and rates.
Play with the onboard drum engines, trigger external gear over MIDI, or do both.

[Read the illustrated manual](https://s3g.github.io/s3g-trkr/)

![s3g TRKR on the AYN Thor. Four colored paths overlap in the Pitch grid, beside the four mixer strips.](docs/images/cover.webp)

## Install

The APK targets the AYN Thor. It requires 64-bit ARM and Android 8.0 or later.
On the Thor the value grid fills the upper screen and controls sit on the lower
screen. A single-screen layout puts them side by side.

1. Open **Releases** on this GitHub repository and download the `.apk` under the
   release's **Assets**.
2. Open the downloaded APK on the Thor and follow Android's install prompts.
3. Launch **s3g TRKR**.

For a USB install, enable USB debugging, connect the Thor, and approve the
computer on the device. From the directory containing the APK, substitute
its filename in this command.
[Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)

```sh
adb install -r downloaded-file.apk
```

If Android reports a signing mismatch with an earlier build, export a song
backup from **SETUP → FILES → SAVE PROJECT** before replacing that installation.
[Song backups and pattern packs](docs/guide.md#song-files-and-pattern-packs)

## Banks and Scenes

Choose **BANK** or use **L2 / R2** to select one of eight banks, A–H. Each bank
has four lanes and can play percussion, samples, pitched synths, or MIDI CC.
Switch banks to edit them while their sequences keep running. Use **BANK → MIX ALL**
to balance the audio banks and **SCENES → SAVE SCENE** to keep the complete setup.

## Make a pattern

1. On **LANES**, select **A** for the kick. With **RHYTHM** selected, drag
   across the upper grid. The colored cells show the path and `X` marks a hit.
2. Press **Start** to play. Select **B** for the snare and draw a path of a
   different length. Each head loops at its own length and **RATE**.
3. Switch to **VELOCITY**, **CHANCE**, or **REPEATS** at the top of the grid and
   draw a path for the same head. The Rhythm head reads the current values
   from the other three planes whenever it triggers.
4. Use **SCENES → PATTERNS → SAVE PATTERN** to keep the result. Add saved
   patterns as rows in **SCENES → SONG**.

### Record a jump

1. Start drawing with one finger.
2. Keep that finger down and place a second finger on the destination cell.
3. Lift the first finger and continue drawing with the second. Lift the last
   finger to finish recording.

The head skips the intervening cells. You can pass the path between fingers
more than once in the same take.

## Shape the rhythm and sound

- **Time.** Choose **STRAIGHT** for evenly spaced steps or **DRAWN** to keep
  the relative timing of your gesture. Compose named warps in **SETUP → WARPS**.
  Apply them to a head, the whole pattern, or a song row.
- **Grid.** Choose 8 × 8, 10 × 10, 12 × 12, 14 × 14, or 16 × 16. Use weighted
  or Euclidean fills to place hits and rests. Set heads to **BOUNCE** or **CROSS** when paths meet.
- **Sound.** Browse FM, resonator, and wavetable drum presets, or load a WAV
  as a sample or slice map. Edit envelopes and synth parameters, then lock
  individual values to cells.
- **Output.** Use **MIX** for onboard level, pan, mute, and solo. Each head can send
  onboard audio, MIDI, or both.
- **Files.** Save complete songs as `.trkr`, move patterns in `.trkrpack`
  files, or edit tables in Excel or Google Sheets via `.xlsx`. Transfer
  projects and WAVs with the Android file picker or USB sharing.

## Documentation

- [Manual in Markdown](docs/guide.md)
- [Wi-Fi and USB sharing](docs/projects.html#web-sharing-over-wi-fi-or-usb)
- [Build from source and run tests](docs/building.md)

## License

[BSD 3-Clause](LICENSE) · [Third-party notices](THIRD_PARTY_NOTICES.md)
