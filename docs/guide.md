# s3g TRKR user guide

[Installation and quick start](../README.md)

## Four planes

Each plane uses the pattern's 8 × 8, 12 × 12, or 16 × 16 grid. Heads that share
a letter form a group across the four planes. The Rhythm head triggers that
group using the values at its Velocity, Chance, and FX heads. A pinned trigger
head repeats once per beat at 1× when its cell is a hit. A pinned modifier
holds its value while other heads move.

| Plane | Cell meaning |
| --- | --- |
| Pitch / Speed / Rhythm | Shared hit mask with a stored pitch behind each cell. |
| Velocity | Strike strength 0–127. Zero makes a rest. |
| Chance | Probability 0–100% per sequenced hit |
| FX | Blank, sample reverse, two or three strikes, choke, or an editable Burst |

The recorded path fills its cells with the Thor Rainbow button colors:
A red, B yellow, X blue, and Y green. Shared path cells
split their background between the groups. Set each plane to **Bounce** or
**Cross**. A new shared cell between moving heads inverts its path colors,
labels, and markers for about 200 ms. Bounce reverses those heads on their
paths. Cross leaves their directions alone. Rest cells still participate in
collisions and use the same playback clock.

## Hit mask and fills

On **TABLE**, **DRUM** shows `X` on hits and `---` on rests. Choose the
assigned MIDI note in **ENGINE**. The internal engine uses its own tuning. **NOTE** displays
the stored pitch and **SPEED** displays its playback ratio. All three show
`---` on rests and use the same hit mask.

- Tap the upper grid with TABLE open to toggle hits and rests. Hold a cell to
  edit its value. In DRUM mode, holding a cell opens ENGINE. Drag to record a
  path on any page. On other pages, a single tap
  pins the head.
- **RANDOM** fills to **DENS** where locks permit. **BIAS** raises the weight
  of every fourth cell above its neighbors without raising the hit count.
- **EUCLID** spreads **PULSES** through the scope. **TABLE** reads left to
  right, top to bottom. **PATH** follows the selected trigger head's recorded
  order and counts a revisited cell once. Both fills preserve locked cells and
  stored pitches. **PITCH FILL** edits pitches while keeping the mask.

## Play and edit

- **Start** plays or pauses. **Select** cycles planes, or hold **Select** and
  press **A/B/X/Y** to choose a plane directly. **ABXY** alone selects the head
  group. **R1 + ABXY** plays a hit using that group's current values.
- The **D-pad** moves the edit cursor. On **TABLE**, flick the left stick
  to change the selected value. Hold the stick to repeat. Hold **L1** and
  press the **D-pad** to nudge the value while keeping the cursor in place.
  Left and right adjust by one. Up and down adjust by five. In DRUM mode,
  right or up sets a hit, and left or down sets a rest. Outside TABLE,
  **L1 + left stick** also works on the grid. **L2** pins at the cursor.
- Drag directly on the upper value table to record up to 256 cell visits in
  order. To record a jump, keep the drawing finger down, put another finger
  on the destination cell, then lift the first finger. Continue drawing from
  the second finger. Lifting the last finger saves the full path.
  On the pitch plane, touching cells while stopped auditions them during the
  gesture. On **HEAD**, tap once to pin.
- Tap the size in the upper header or press the right stick to cycle
  through 8 × 8, 12 × 12, and 16 × 16. Heads skip visits outside the
  active area, A1–H8 or A1–L12 on the smaller grids.
  A head with no active visits temporarily pins to the nearest active cell.
  Switch back to 16 × 16 to play the full stored paths. Each pattern saves its
  grid size, including in song rows and archives.
- Every drag captures the time between cell visits and the final release.
  **HEAD** shows the same path on its timing timelines. At **1×**, **STRAIGHT**
  advances one cell per sixteenth note on every moving head. A four-cell
  path takes one beat and an eight-cell path takes two. **DRAWN** fits the
  finger's relative timing to that path's own loop length. Tap either
  timeline to switch timing. The bright marker follows the current visit.
  **WARP** opens assignments for the pattern and the currently selected head.
  Both pick from the same Warp Library. **Off** clears that assignment.
  **BYPASS** skips both warp layers for the selected head. Tap **BYPASSED**
  to restore that head's warp timing. Pattern saves keep the bypass setting.
  Use **Warp draft** on the pattern to audition the current composition.
  **STRAIGHT** and **DRAWN** change the authored timing and end draft audition.
- Each head's **RATE** changes its step length to an eighth, sixteenth, or
  thirty-second note. Playback runs on a 96-tick-per-quarter-note grid.
  **REWIND** restores the saved path starts.
- On other **TABLE** planes, edit values or lock cells against fills. Euclidean
  fill distributes accents on Velocity, gates on Chance, or repeats on FX.

## Sound and MIDI

Each group can play a synthesized kick, snare, hat, metal, tom or clap. **SAMPLE**
loads one WAV per group. **SLICE** reads 2–16 equal regions from that WAV,
or up to 128 regions from WAV cue markers. Slices are addressed by note
relative to 48. Its Pitch mode keeps slices at their original
rate, and Speed mode applies the ratio in the cell. With the **SLICE** model
selected, cycle **MODE** to **SLICE** for direct per-cell addressing. Hold a
cell on the first plane, or select **TABLE → SET SLICE**, to choose `S01`
through the last slice in the current map. File maps show WAV cue labels.
Slice assignments are per head and stay stored under rests. FX, chance and
velocity still follow their heads. A slice beyond a replacement WAV's map
stays stored and is silent internally until a map includes it again. MIDI
uses note 48 for `S01`, advancing one note per slice and wrapping after 127.
**LOAD WAV** accepts mono
or stereo 16-bit PCM WAV, 8–96 kHz, up to 30 seconds, through the Android file
picker.

**CUT-UPS** advances to another region each time the head fires. Choose an
order, set how many hits repeat a region, or vary reverse, pitch, and level.
**TEXTURE** turns each hit into a phrase of scattered events, groups, motifs,
or ornaments. **GRAINS** uses short overlapping windows with adjustable density,
position spray, pitch variation, and spread. **WEAVE** uses longer overlapping
layers with adjustable fades and source phase.

These engines use the head's WAV and either equal regions or its cue map.
**SLICE** mode can address a specific region on each cell. On **EDIT**, select
the engine's tab to adjust its parameters or lock them to a cell. Two note
voices per head allow releases to overlap. A third note reuses the quieter
voice. Texture, Grains, and Weave can overlap events inside each note voice.

**NOISE** synthesizes tuned bands, dust, crackle, static, clicks, and data-like
pulses. Its browser has Hat, Snare, Clap, and Perc presets. On **EDIT → NOISE**,
the head can lock type, color, bandwidth, density, edge, and stereo width.
Noise's default MIDI note is 42. **GM NOTE** on **ENGINE** can assign another
note to the head.

**WAVESETS** finds rising zero crossings when the WAV loads. In **NOTE** mode,
the cell pitches the repeating cycles. In **SLICE** mode, the cell chooses
the equal region or cue that supplies the cycles. That region needs at least
one complete cycle. On **EDIT → WAVESETS**, adjust cycle group size, repeats,
stride, order, position, and seam fade. **POSITION** starts the read at a
different cycle within the selected source range.

In DRUM mode, **ENGINE** displays the instrument's General MIDI default:
kick 36, snare 38, closed hat 42, ride 51, low tom 45, and clap 39. WAV engines
start at 36. Tap **GM NOTE** or **MIDI NOTE** to assign a different
note for the selected group's current engine. Use the GM button in the
editor to restore its default. New groups start on MIDI channel 10.

**EDIT** has amp and filter ADSR, plus gate length, tuning, cutoff, resonance,
and bipolar filter envelope amount. Each group remembers these controls and
its MIDI note override separately for each engine. **AUDITION** plays the
current engine through its configured output, even when the selected cell
is a rest.

In **ENGINE**, tap **BROWSE** and open the **ENGINE** picker. Choose **FM**,
**RESON**, **WAVETABLE**, **SAMPLE**, **SLICE**, **CUT-UPS**, **TEXTURE**,
**GRAINS**, **WEAVE**, **NOISE**, or **WAVESETS**. FM, RESON, and WAVETABLE
presets are filed under **KICK**, **SNARE**, **HAT**, **METAL**, **TOM**,
**CLAP**, **PERC**, and **MISC**. The next filter shows one-shot, pitched or speed
playback for SAMPLE, and equal divisions or WAV cue markers for the
region-based engines. Choose **Default** or a named preset and tap
**Use Sound**. Swipe the list or use its arrows to see more presets.
**Keep settings** recalls the selected engine and type with its stored
parameter values. On the controller, **Select** opens the engine picker.
Use the D-pad to highlight an engine and **A** to choose it, or **B** to
return to the browser. With the picker closed, **L1/R1** cycles engines,
left/right selects the filter, up/down selects the preset, and **A/B**
applies or cancels. Press **X** or tap **AUDITION** to hear the selected
preset. **Y** toggles **AUTO**, which auditions as you browse.
The browser previews through the internal audio output without applying the
preset or sending MIDI. WAV-based presets use the WAV loaded on the head.
SLICE previews the first slice of the selected map.

Loaded sounds are editable in **EDIT**. Synth families retain their HIT
controls independently for each drum type. The amp and filter envelopes
and tuning are shared across families for the same drum type. Presets leave
the head's MIDI note override, output routing, levels, paths and locks in place.

| Synthesis | HIT controls |
| --- | --- |
| FM | Pitch bend and sweep, FM ratio, index and decay, impact and noise. |
| RESON | Eight Thru modal bodies, with ring time, damping, brightness, strike, position, noise and modal stretch. |
| WAVETABLE | Eight Thru WT Drum wave families, with shape, sweep through shapes, scan decay, pitch bend and time, impact and noise. |

**EDIT SOUND** opens the relevant **EDIT** page. For SLICE, use **EDIT** for
the sound and **SLICE EDIT** for the waveform and cue markers.
Edits apply to the next hit. On **EDIT**, drag
a parameter box sideways or up and down. The D-pad moves focus between
boxes. Press **Select** to adjust the focused box with the D-pad. Left/right
move one unit and up/down move ten. Press Select again to return to navigation.
**RESET** restores the focused value's factory setting. Tap **SAVE PRESET**
to name the base sound. The **Category** picker files a synth preset anywhere
within its engine and keeps the original voicing, including its General MIDI
default. SAMPLE and SLICE presets stay in their playback or slice-map filter.
Their presets save parameter settings, and equal SLICE presets also save the
slice count. The preset library is local to TRKR.

### Trig locks

Tap **LOCKS** on the upper screen, then hold or tap a cell and adjust a
parameter in **EDIT** below. The lock applies to the selected head when it
triggers at that cell. Amp and filter envelopes, tuning and FM, RESON and WAVETABLE HIT
parameters can be locked. A Burst keeps the lock values it started with.
The **ALL** selector switches between lock abbreviations and values for
the focused parameter. **PLAY CELL** auditions the selected hit while
stopped. In **EDIT**, a locked parameter shows its active value and the
base value beneath it. **AMP ADSR** overlays the selected cell and base
envelopes. **FILTER ADSR** plots cutoff, including the effect of **CUT**,
**ENV**, and the ADSR settings. During playback, a cursor shows the latest
hit's cutoff and its applied filter locks. **ENV 0** keeps cutoff steady.
**BYPASS** shows and plays the kit values with the saved lock values as
references. **RESTORE** re-enables the locks. **CLEAR** removes the focused
override. **UNDO** restores the previous value after a clear or a parameter
drag. The locks and bypass state are saved with the pattern.

### Wave markers

Choose **SLICE** as the engine, load a PCM WAV, then open **SLICE EDIT**
from ENGINE. **START FROM** can use the file's cues, equal divisions, or
detected transients. Tap the waveform to position the cursor, **+ CUT** to
insert a marker, and drag a marker to move it. **POSITION** sets an exact
time and **LABEL** names a slice. **DELETE**, **CLEAR CUTS**, and **UNDO**
edit the draft. Use **ZOOM** and its scroll control for closely spaced cuts.

**AUDITION** plays the selected draft region once. **Save WAV copy** writes
standard RIFF cue points and labels, then loads the copy. It retains the
source PCM and the other non-marker chunks byte for byte. ENGINE lets you
switch between **MAP FILE** and **MAP EQUAL**. The equal count remains
editable in MAP EQUAL.

**MIX** gives A, B, X, and Y their own live level fader and stereo pan.
Drag the fader vertically and the pan control horizontally. The pan control
snaps to center. **MUTE** silences a group's onboard sound. **SOLO** lets you
hear only the soloed groups, and several solos can be active together. A
muted group stays silent even if soloed. Mutes save with the kit, and solos
clear when you reopen the app. The mixer leaves MIDI playback running.

Set each group's output to **INT**, **MIDI**, or **BOTH**. Choose a MIDI
destination and channel on ENGINE. MIDI notes carry the raw pitch and velocity
from the same resolved strike used by the internal engine. A separate output
thread sends MIDI 1.0 note ons and offs. It uses the AudioTrack frame clock
for timing when available. The MIDI port is selected per session.

Patterns persist locally. The 6 × 5 tables from 0.2.0 open in the top-left of
the 16 × 16 tables with existing paths, timing and locks mapped onto the same
coordinates. Earlier versions' cells open as hits, preserving their pitch
and playback mode. Saved uneven paths keep their relative timing. Older levels and
stereo placements carry forward. Custom drum remaps from 0.2.2 follow the
engine assigned to that group at the time of upgrade. WAV references use
Android's document permissions.

Grid values use IBM Plex Mono Medium, also used in s3g Tracker. The
top-screen title uses IBM Plex Mono Regular. The fonts ship with their
[SIL Open Font License](../assets/fonts/OFL.txt).

### Master output in 0.16.0

Open **MIX → MASTER** to adjust the current output's gain in dB. Gain is
saved separately for headphones, line out, the Audiohub, and other outputs.
**PEAK** reads the level after the stereo limiter in dBFS. The limiter holds
the outgoing PCM peaks near −1 dBFS.

For powered speakers connected to the Thor's jack, choose **Line Out** in
**Jack mode**. Line Out and the Audiohub start at +12 dB.
If Android reports a dedicated line output, TRKR selects Line Out
automatically. The manual Jack setting resets when you unplug the cable.

With a compatible Novation Audiohub 2x4, TRKR can request a 96 kHz fast
AudioTrack stream, with stereo on outputs 1 and 2. **MIX → MASTER** can
switch the Audiohub preference to 48 kHz. TRKR uses stereo at 48 kHz if
Android declines the fast stream.

In 0.16.1 the Audiohub rate picker shows both choices and the mixer displays
the confirmed output rate. **Output check** plays a one-second reference
at −18 dBFS peak on the selected channels. **PEAK** and **RMS** show the
signal TRKR sends to Android.

TRKR 0.16.0 accepts mono and stereo 16-, 24-, and 32-bit PCM WAV and 32-bit
float WAV. It prepares PCM16 at the active output rate on the file worker.
Slice positions follow the original file's sample positions, and project
backups retain the original WAV.

### Sends and effects

On **MIX**, **LEVELS** keeps the four head faders, pan, mute and solo.
Drag the three sliders per head on **SENDS** to feed Delay, Reverb and Drum
Bus. Each send follows the head's level, pan, mute and solo. Echoes and
reverb tails can continue after the head is muted.

**EFFECTS** edits the shared stereo returns.

- **Delay** follows the current BPM and the selected note division. Feedback
  controls the repeats, and Tone filters the repeats in the feedback loop.
- **Reverb** has Plate and Room algorithms, with decay, pre-delay and tone.
  It uses the reverb from s3g Thru.
- **Drum Bus** blends a parallel processed copy of the selected heads
  with the dry mix. Drive adds saturation. Glue applies linked dynamics.
  Negative Room contracts the body of a hit, and positive Room lifts it.
  Weight preserves low end, and Tone shifts the balance from dark to bright.
  Circuit selects **SOFT** saturation, asymmetric **CLIP** or **FOLD**.
  **SHAPE** adjusts bias and clipping in Clip and folding and stereo
  interaction in Fold. The **Scrap Metal** factory kit uses Fold.

**Priority Duck** uses one head's audio to briefly lower the other three
heads. Choose **KEY A**, **B**, **X**, or **Y**. The stereo-linked detector
listens after the key head's level, pan, mute and solo. **DEPTH** caps the
reduction. **THRESHOLD**, **ATTACK**, **HOLD**, **RELEASE**, **DETECTOR HPF**,
and **KNEE** shape the response. For kick-led ducking, start with **KEY A**,
**6 dB** depth and **−24 dBFS** threshold.

**ROUTE** controls whether the reduction applies to the dry heads alone or
also to new Delay, Reverb, and Drum Bus sends. Existing effect tails keep
decaying. **GAIN REDUCTION** shows the strongest current attenuation.
**KEY OFF** and zero depth bypass ducking. Priority Duck is saved with the
kit and opens disabled in older kits.

Each **RETURN** controls the wet level. At zero the dry signal still plays.
The returns sum into the master limiter. Send amounts and return settings
are stored with the kit, including in saved patterns and song rows. Older
kits load with their sends at zero.

## Patterns and songs

On the **SONG** page, switch between **MANAGE**, **ARRANGE**, and **WARPS** with the
on-screen buttons or left/right on the D-pad. In **MANAGE**, **LOAD PATTERN**
recalls a saved pattern into the working grid. **SAVE PATTERN** saves the
working planes, paths, and timing as a new slot. **UPDATE PATTERN** writes changes to the selected slot,
including for song rows that use it. **PATTERN TOOLS** opens rename, delete,
and rhythm variations. The pattern bank, arrangement, and working grid
persist on the device. Patterns share the project tempo. In 0.17.0 each
new pattern also keeps a snapshot of its kit. Older patterns use the
working kit until you assign a kit or update the pattern. During playback,
pattern and kit loads wait for the next bar after their WAVs are ready.
The new pattern starts at its saved path starts on that downbeat.
A kit-only load keeps the current paths moving. With playback paused, a
ready load takes effect immediately.

### Kits

Open **SONG → MANAGE → KITS** to save the current sound setup under a
name or load a saved kit into the working grid. Kits include the four
engines, base sound edits, playback modes, MIDI routing, mixer levels,
mutes, effect sends and returns, and each head's WAV and slice map. **SAVE PATTERN** and **UPDATE
PATTERN** save the grid with the current kit.

**Factory kits** offers eight starting points drawn from the FM, resonator
and wavetable drum presets. Each kit lists its A, B, X and Y voices before
you load it. Edit the loaded kit and use **Save kit** to name your version.

Use **Assign kit to selected pattern** to replace the saved pattern's kit
with a factory or saved kit. Choose **Current sound edits** to capture the
working sound setup instead. The pattern's paths, table values, locks and
warp assignments stay in the pattern. Song rows recall the kit attached
to their pattern.


In **ARRANGE**, use **+ ROW** to select a pattern from the bank. Tap a row to
choose its pattern, bar span, repeats, BPM, and warp. Tap the **BPM** or
**WARP** value to edit that field directly. Rows can set 40–240 BPM or use
the project tempo. **MOVE ↑ / ↓** reorders the selected
row. Tap **SPAN / LOOP** on a row to set **IN** and **OUT** as inclusive
16th-note steps. For example, **5–8** repeats beat 2. The loop editor uses
the longest rhythm head and the row's span to set its available range.
**SPAN × REPEATS** sets the row's total duration independently of the loop.
With row looping off, repeats continue the heads' positions and a new row
launches its saved path starts. The **LOOP** button above the rows repeats
the entire arrangement.
During playback, a tap on another row queues it for the next bar. The upper
grid follows the sounding pattern. **PLAY SONG** on the screen starts
and pauses the arrangement. **EXIT SONG** returns to the working grid.
The hardware **START** button toggles the working pattern, including on
the Song page before an arrangement starts.

### Timing warps

In **SONG → WARPS**, choose a fixed cycle of 1, 2, 4, 8, 16, or 32 beats,
or follow **Head A**, **B**, **X**, or **Y**. A head reference uses the
selected row's rhythm-path loop at that head's rate. Without a song row,
the editor previews the head in the working grid. Compose up to four passes
in order. A pass can apply a curve, steps, or Euclidean timing over its
**From** and **To** range. **Divisions** repeats the transform inside that
range, and **Mix** controls how much of it is applied. The graph shows the
result against straight timing.

**SAVE WARP** adds the composition to the Warp Library. **LIBRARY** loads a
named warp into the editor. Use **SONG → MANAGE → PATTERN WARP** to choose
the working pattern's shared warp. Each head can use a different warp across its
four planes. The head warp runs first, then the shared pattern warp shapes
the result. Pattern saves keep all five assignments.

In **ARRANGE**, a row's **WARP** setting chooses the shared layer.
**Pattern** follows the saved pattern, **Global** follows the **GLOBAL WARP**
selection, and a named warp sets the layer for that row. **Off** bypasses
the shared layer. The pattern's head warps still apply. Both layers restart
at the start of every row. Saved songs carry the library and assignments.

### Song files and pattern packs

**PATTERN TOOLS → Generate rhythm variations** uses the current weighted or
Euclidean fill controls to add up to four copies to the bank with different
hit counts. It honors the scope and locked cells.

**SAVE SONG** writes a `.trkr` file with the working pattern, complete bank,
arrangement, kit, and its accessible WAVs. **LOAD SONG** opens a saved
`.trkr` file and asks before replacing the current project. Received song
files are listed when web sharing is active. **Browse device** opens
Android's file picker.

**PATTERN PACKS → Export pattern pack** writes selected patterns and their
referenced warps to `.trkrpack`, optionally with the attached kits and WAVs. **Import pattern pack**
adds new slots with fresh IDs. A bundled kit is applied if you choose
**Use pack kit**. When restoring a kit, sample slots with no bundled WAV can
be relinked in ENGINE. Both archive formats
contain a versioned JSON manifest at `trkr.json` and optional PCM WAV files
for the working kit and the attached kits. They use TRKR's pattern data and
slot IDs. The desktop Tracker `.s3gpack` Phrase/Burst format is separate.

### Web sharing over Wi-Fi or USB

For Wi-Fi, connect the Thor and your computer or phone to the same Wi-Fi
network. On the Thor, open **SONG → MANAGE → WEB SHARING → Wi-Fi**. Open the
address shown on the Thor in a browser and enter the pairing code. This route
uses the Wi-Fi address directly.

For USB, choose **WEB SHARING → USB**. On your computer, install Python 3.8 or
later and put `adb` on your PATH.
[Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools)

Connect the Thor with a USB data cable, enable USB debugging, and approve the
connection on the device. From the repository on your computer, run
`python3 scripts/usb-share.py` and enter the pairing code
shown on the Thor. The helper opens the browser at
`http://127.0.0.1:8766/`. It also accepts `--serial` to select your Thor
when multiple Android devices are attached.

On macOS, run `python3 scripts/usb-share.py --install` once with the Thor
connected. The Mac restores the USB forward automatically while you are
signed in. Enable sharing on the Thor and open the same browser address.
Allow a few seconds after reconnecting the USB cable.

Download a complete song backup, the saved pattern bank, or the original
WAV assigned to any head. WAV downloads and uploads preserve existing cue
markers. **Choose files** sends one or more `.trkr`, `.trkrpack`,
`.xlsx`, or `.wav` files. **Choose folder** sends supported files from the folder and
its subfolders. The transfer inbox shows the source folders and holds up
to 64 files or 256 MiB.

On the Thor, open **Web sharing → Received files** and choose a head for a
WAV or follow the archive import prompt. If the inbox contains WAVs,
**ENGINE → LOAD WAV** shows them for the selected head. **Browse device**
opens the Android file picker. Received files stay in the inbox until
discarded or sharing stops. **Clear inbox** frees space while keeping
loaded samples and imported projects. Use **Stop sharing** to end the
session. Use `python3 scripts/usb-share.py --uninstall` to turn off automatic
forwarding on macOS, then `python3 scripts/usb-share.py --close` to remove
the current ADB forwarding rule from your computer.

### Table spreadsheets

Open **TABLE → SPREADSHEET** to import or export `Tables.xlsx` through
Android's file picker. The paired USB page also has **Table spreadsheet**
for download. Send a workbook back and choose **Import tables** under
**Web sharing → Received files**. Edit the workbook in Excel or Google
Sheets and save or download it as Microsoft Excel (`.xlsx`).

The workbook uses the same cell addresses as the tracker. **Rhythm**
uses X for a hit and --- for a rest. **Pitch** and **Velocity** use
integers from 0 to 127, and **Chance** uses integers from 0 to 100.
**FX** uses the grid's effect labels, including B01–B08 and GLT. The four
**Slice** tabs use slice numbers 1–128. **Setup!B1** selects 8, 12, or
16 as the grid size.

Enter a value to replace that cell. Blank cells and omitted tables are
skipped. Calculated formulas import their saved results. The import
updates the working pattern's tables and grid size. Paths, kit, timing,
locks and values outside the active area are preserved.

### Bursts

For Glitch, choose **CELL FX → GLITCH** on the FX plane. The cell shows
**GLT**. Each successful hit on that FX cell captures the first few
milliseconds of the head's sound, then repeats the capture as audio.
Use **EDIT → GLITCH** to set the capture length, repeats, and Repeat,
Reverse, or Divide mode. Divide shortens the fragment on each pass.
Glitch starts only when that head's FX path is on **GLT** at the hit.
The next hit without GLT plays dry. A GLT cell uses full Amount when
the base is zero. An Amount lock overrides that setting, and a zero
lock bypasses the effect for the selected pitch-plane cell. The kit
saves the head's Glitch settings. Pattern locks save per-hit overrides.

Select a cell and tap **BURST** on **HEAD** to open its FX Burst editor.
On the FX plane, **TABLE** also has **BURST** and **CELL FX** buttons.
A steady hold on the upper FX grid opens the editor from HEAD or the FX
choices from TABLE. Select a slot from B01 to B08 inside the Burst editor.
The first four begin as double, flam, triple and roll. Edit up to eight
events with the step ruler and the **When**, **Pitch offset** and **Velocity**
controls. Cells referencing the same Burst slot share its timing and accents
within the pattern. A Burst evaluates the parent hit's chance once, then
places its events inside the trigger head's current dwell. Its events use the
same engine and MIDI route as the parent.
