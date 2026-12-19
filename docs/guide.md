# s3g TRKR user guide

[Installation and quick start](../README.md)

## Lower-screen controls

The second tab row switches the upper display between **GRID**,
**GEOMETRY**, **WARPS**, and **METERS**. Tap a lane card to select it or the
button below that card to pause or resume its path. The footer holds
**PLAY/PAUSE**, **REWIND ALL**, **UNDO**, and **REDO**.

## Grid sheets

Each plane uses the pattern's grid size. Use **TABLE → SIZE** to choose 8 × 8, 10 × 10, 12 × 12,
14 × 14, or 16 × 16. Heads that share a letter form a group across the grid sheets. The Rhythm head triggers that
group using the values at its Velocity, Probability, Microtime, and REPEATS heads. A pinned trigger
head repeats once per beat at 1× when its cell is a hit. A pinned modifier
holds its value while other heads move.

| Plane | Cell meaning |
| --- | --- |
| Pitch / Speed / Rhythm | Shared hit mask with a stored pitch behind each cell. |
| Velocity | Strike strength 0–127. Zero makes a rest. |
| Probability | 0–100% per sequenced hit |
| Microtime | Early or late timing offsets up to 20 ms |
| REPEATS | Blank, sample reverse, two or three strikes, choke, or an editable Burst |

The recorded path fills its cells with the Thor Rainbow button colors:
A red, B yellow, X blue, and Y green. Shared path cells
split their background between the groups. Set each plane to **Bounce** or
**Cross**. A new shared cell between moving heads inverts its path colors,
labels, and markers for about 200 ms. Bounce reverses those heads on their
paths. Cross leaves their directions alone. Rest cells still participate in
collisions and use the same playback clock.

Open **BPM** on the bank mode page for the four lane Rate controls.

## Table and fills

**TABLE** edits values, hits and rests, scale, slice selection, and Cell actions.
To generate a sequence while drawing, open **FILL**, choose a recipe and
draw on the upper Grid. **APPLY** fills an existing path. **VARIATION**
changes the recipe’s result while keeping the path. Locked cells and
other lanes’ shared values are protected. **OFF** disarms the fill.

## Play and edit

- **Start** plays or pauses. **Select** cycles planes, or hold **Select** and
  press **A/B/X/Y** to choose a plane directly. **ABXY** alone selects the head
  group. Use **AUDITION** to play a hit using that head's current values.
- On Pitch, Velocity, Probability, and REPEATS, the **D-pad** selects a grid cell
  and the **left stick** edits its value. Hold a direction to repeat.
  Press the left stick to toggle the selected cell between a hit and a rest.
  Left and right adjust by one. Up and down adjust by five. In DRUM mode,
  right or up sets a hit, and left or down sets a rest.
- On **HEAD**, move the **right stick** left/right for the previous/next
  recorded visit of the selected head and plane. On Pitch, up/down goes to the
  previous/next hit and skips rests. On the other planes every visit is eligible.
  Hold a direction to repeat. The grid outlines the selected cell and the
  timeline marks the visit. Navigation wraps at the path ends.
- Drag directly on the upper value table to record up to 256 cell visits in
  order. To record a jump, keep the drawing finger down, put another finger
  on the destination cell, then lift the first finger. Continue drawing from
  the second finger. Lifting the last finger saves the full path.
  On the pitch plane, touching cells while stopped auditions them during the
  gesture. On **HEAD**, tap once to pin.
- Tap the size at the bottom of the upper screen or press the right stick to
  cycle through 8 × 8, 10 × 10, 12 × 12, 14 × 14, and 16 × 16. Heads skip visits
  outside the active area.
  A stored path wholly outside the active grid temporarily pins to the nearest active cell.
  Switch back to 16 × 16 to play the full stored paths. Each pattern saves its
  grid size in saved scenes and project archives.
- Every drag captures the time between visits and the final release.
  Use **GEOMETRY** to view the selected sheet’s path as a polygon for each lane.
  Tap a lane row or press A/B/X/Y to select it. **Hits** counts enabled trigger steps,
  and **Steps** includes rests and each return to a cell. Other sheets also list their own step counts.
  In the trigger plane the edges connect hits, and hollow beads mark rests.
  Tap a bead to select it. On the trigger plane, double-tap to toggle its
  hit. **ROTATE HITS** moves hits around the selected path.
- **REWIND** restores the saved path starts.

## Table regions

Open **TABLE → REGION**. Choose **CURRENT PLANE** or **ALL PLANES**,
then drag from one corner of the section to the other. Tap **COPY** or
**CUT**, select the top-left destination cell and tap **PASTE**. The destination
rectangle must fit inside the active grid.

Pasting appends the selected visits to each affected head in their original
order and timing. A copy appends after the existing path. A cut clears the
source cells at paste time and appends after the visits left in that path.
You can paste a copy more than once. A pitch selection carries its hits and
rests, slice assignments, and cell locks.

Tap **DELETE** to clear the selected cells and remove their visits. Each affected
head continues directly to its next surviving visit in the original order.
Deleting a whole Pitch path stops that head's automatic hits. Reopen
**TABLE → REGION** to paste an earlier copy.

**Undo** and **Redo** step back and forward through one table edit, including
drawing paths, pinning heads, fills, and clipboard edits. A held stick
adjustment is one edit. A new table edit replaces the redo. In the region editor,
press **L1** to undo or **R1** to redo.

**TABLE → RESTORE SAVED** recalls the table data, paths, timing, and locks from the
pattern most recently saved or loaded in **SCENES → PATTERNS**. It keeps the current
tempo, kit, and mixer. Restore is itself undoable. The three controls work
while the working pattern plays.

## Banks and Scenes

In **SCENES → LIBRARY**, tap a scene name to recall it, or hold its name or launcher pad for **Duplicate**, **Rename**, **Delete**, and **Phrase Length**. **Manage** opens those actions for the current scene. To remove several scenes, check the boxes beside their names, press **Delete**, then confirm. **Cancel** keeps your selection. Renaming preserves chain links.
In **SCENES**, use **UPDATE** to save the open scene in place or **SAVE AS**
to create a separate scene.

Select a bank with **BANK** or **L2 / R2**. Hold either shoulder trigger to
skip unused banks. The selected bank supplies the grid and the four editing
lanes, while the other banks keep playing. Choose **PERC**, **SAMPLE**,
**SYNTH** or **MIDI CC** in the picker. **MIX ALL** balances the audio banks.
Tap a lane’s trace to select it, or its transport button below to pause or
resume it. The Bank picker also has **PAUSE BANK**.
**REWIND** resets all banks.

In a **MIDI CC** bank, the **VALUE** grid supplies controller values. Use
**STEP** to send them on visits, or **GLIDE** to move toward a new value
during the visit. Pick the CC number, 7-bit or 14-bit format, and the MIDI
destination on the bank’s mode page. The **FINE** grid supplies LSB values
in 14-bit mode.

Use **SCENES → SAVE AS** to store the current bank setup. Recall it from
**LOAD SCENE** and press **START**. Scenes reference WAVs at their existing
locations. **SETUP → FILES** exports the selected bank’s project.

## Collision voices

Open **LANES → COLLISION** for A, B, X or Y. The editor fills the upper
display. Use **Apply** to keep the draft or **Cancel** in the header to discard
it. Each sound has a separate
weight against each of the other three heads. On **MATCHUPS**, drag the
weights and tap the model or synthesis box to choose a sound. **AMP ADSR**,
**FILTER ADSR**, and the engine tab use the same controls as **EDIT**.
**AUDITION** plays the draft. **APPLY** saves it with the pattern and kit.
WAV voices use the sample already loaded on that head.

When two or more moving Rhythm cursors enter the same cell on the same
playback frame, one Collision sound replaces their regular hits. This
also works on a shared rest. CROSS and BOUNCE still set the paths’ motion.

A can have weight 75 against B and weight 0 against X. B has its own
weight against A. If several heads arrive together, each sound’s weights
against the other arrivals are added before choosing a winner. A matchup
with no playable weighted sound leaves the regular hits in place.
Collision uses onboard audio and follows the winning head’s mixer strip.

## Sound and MIDI

Each group can play a synthesized kick, snare, hat, metal, tom or clap, or read
its own WAV. **SOUND → EDIT → ROUTING → MODE** sets how the head reads the first plane. Its
heading on **TABLE** reflects the selected mode.

**SAMPLE** plays a WAV forward, in reverse, in a loop, or back and forth.
Use the Source page to select a window and enable pitch-preserving stretch.
**SLICE** plays a region with the same direction choices and optional pre-roll.
Equal regions, detected transients, and WAV cues can supply those regions.
**HEAD MAP** follows **SOUND → EDIT → ROUTING → SLICE MAP** for the current head.
**EQUAL** there uses even divisions and **FILE** uses the WAV's embedded cues.
On the **EDIT** map page, **TRANSIENTS** shows a read-only **REGIONS** count.
Raise **SENSITIVITY** to pick up weaker attacks or lower it to reduce extra cuts. The setting is
remembered on this device for the WAV and head. **AUTO** tries WAV cues,
then detected transients, then equal regions. **REGIONS** in **SLICE** and
**SOURCE** in **CUT-UPS** and **TEXTURE** show the active region count for the
current window. In **WAV CUES**, **CUE MARKERS** shows the read-only count of
usable embedded cues in the file. **EQUAL** provides the editable **REGIONS**
control. The same map controls are available when editing a Collision sound.
Saving a marked copy in **SLICE EDIT** makes its edited cues available to the
same readers.

With **SLICE** mode selected in **ENGINE**, hold a cell on the first plane,
or choose **TABLE → SET SLICE**, and assign a region. Pitch mode keeps
the original slice rate. Speed mode applies the cell's speed ratio.
Assignments are per head and stay stored under rests. REPEATS, chance, and
velocity still follow their heads. An assignment outside a replacement
WAV's map stays stored and plays again when the region becomes available.
MIDI uses note 48 for S01, advancing one note per region and wrapping after
127. **LOAD WAV** accepts mono or stereo 16-bit PCM WAV, 8–96 kHz, up to
30 seconds.

**CUT-UPS** can advance once per hit or launch a phrase on a free or tempo
clock. Choose the interval, timing variation, gate and join, then shape the
region order, repeats, pitch variation, reverse and level. Poly Path offsets
overlapping voices within the same WAV.

**TEXTURE** turns each hit into scattered events, groups, motifs, or ornaments.
Choose a sub-Hertz or regular event rate, quantize the generated pitch
intervals, and select the region source. **GRAINS** overlaps short sample grains with six windows and
a per-voice limit of 4, 8, or 16 grains. Its Edit pages control scan, freeze,
cloud and slice origins, pitch, position spray, reverse probability, size and
level variation, and a regular or scattered launch clock. On the Source page,
Position moves the active window and Field sets its width. The Process page adds
Stutter, Shrink, Doublets, and Sorter. Sorter plays regions of the head's WAV in
order of increasing energy. **WEAVE** overlaps up to four long layers per note
from the head's WAV. Choose Bell, Hann, Triangle, or Plateau and set each
layer's pitch range, reversal probability, duration and level variation.
Edge controls the short fades at either end of Plateau layers. Motion sets
the source spread and advance, while Source sets the active window and scan
rate.

These engines use the head's WAV and either equal regions or its cue map.
**SLICE** mode can address a specific region on each cell. On **EDIT**, select
the engine's tab to adjust its parameters or lock them to a cell. Two note
voices per head allow releases to overlap. A third note reuses the quieter
voice and fades its sound out over 4 ms. Texture, Grains, and Weave can overlap
events inside each note voice.

**NOISE LITE** synthesizes tuned bands, dust, crackle, static, clicks, and data-like
pulses. Its browser has Hat, Snare, Clap, and Perc presets. On **EDIT → NOISE LITE**,
the head can lock type, color, bandwidth, density, edge, and stereo width.
Noise's default MIDI note is 42. **GM NOTE** on **ENGINE** can assign another
note to the head.

**NOISE FULL** uses Thru's pitched stereo bank and six event processes.
Open **EDIT → NOISE FULL** for Main and the pages for the selected Type.
Bank shows the Bank page and eight band pages. Event types show Events.
Choose **Bank** to set up to 32 band ratios and signed levels. Editing a
band switches the grid to **Custom** and retains the current spacing.
Dust, Crackle, Static, Click, Cuts, and Data have independent event
streams per voice. The same pages are available for trig locks and
Collision sounds. NOISE FULL runs without a WAV.

**LOWFORM** is Thru's six-body synth with a sub foundation, stereo texture,
and its own filter and drive. **EDIT → LOWFORM** shows Voice, Body, Texture,
Filter and Transient pages. It also works as a Collision sound.

**MOTION** scans a WAV within a **LOCUS** and **FIELD**. **PATH** chooses how
the reader travels. **SOUND** adds packet, motor or triggered articulation
to that path. **EDIT → MOTION** shows the relevant rate, timing, overlap and
variation controls for the selected modes. In Slice mode, the window follows
the selected equal region or WAV cue.

**WAVESETS** builds cycle maps at five analysis settings when the WAV loads.
In **NOTE**, the cell pitches the cycles. In **SLICE**, the cell chooses the
region that supplies them. Set the group size, repeats, stride, order and
advance in **EDIT → WAVESETS**. The Process page covers Omit, Replace,
Envelope, Multiply, Interpolate, Fractal, Harmonic, and both reverse modes.
Source sets the window, speed, and crossing detail.

In DRUM mode, **ENGINE** displays the instrument's General MIDI default:
kick 36, snare 38, closed hat 42, ride 51, low tom 45, and clap 39. WAV engines
start at 36. Tap **GM NOTE** or **MIDI NOTE** to assign a different
note for the selected group's current engine. Use the GM button in the
editor to restore its default. New groups start on MIDI channel 10.

**EDIT** has amp and filter ADSR, plus gate length, tuning, cutoff, resonance,
and bipolar filter envelope amount. In **Filter ADSR**, set **Peak Cutoff**
to the frequency the filter reaches at full envelope level. For example,
set **Cutoff** to 100 Hz and **Peak Cutoff** to 12,000 Hz for a wide sweep.
Set **Peak Cutoff** to **Off** to use **Env amount**. Each group remembers these controls and
its MIDI note override separately for each engine. **AUDITION** plays the
current engine through its configured output, even when the selected cell
is a rest.

In **Engine**, tap **Browse sounds** and open the engine picker. The left column
lists synth engines alphabetically, including **FM LITE**, **NOISE LITE**,
**RESON LITE**, and **WT LITE** alongside their **FULL** versions. The right column lists the
sample engines alphabetically. The synth presets are filed under **KICK**, **SNARE**, **HAT**, **METAL**, **TOM**,
**CLAP**, **PERC**, and **MISC**. The next filter shows one-shot, pitched or speed
playback for SAMPLE, and equal divisions or WAV cue markers for the
region-based engines. Choose **Default** or a named preset and tap
**LOAD**. Swipe the list or use its arrows to see more presets.
**Keep settings** recalls the selected engine and type with its stored
parameter values. On the controller, **Select** opens the engine picker.
Use the D-pad to highlight an engine and press **D-pad center** to choose it.
With the picker closed, **L1/R1** cycles engines, left and right select a filter,
and up and down select a preset. Tap **AUDITION** to preview, **AUTO** to preview when
browsing, or **Back** to leave. Use the four face buttons to browse on another lane.
The browser previews through the internal audio output without applying the
preset or sending MIDI. WAV-based presets use the WAV loaded on the head.
SLICE previews the first slice of the selected map.

Loaded sounds are editable in **EDIT**. Synth families retain their HIT
controls independently for each drum type. The amp and filter envelopes
and tuning are shared across families for the same drum type. Presets leave
the head's MIDI note override, output routing, levels, paths and locks in place.

| Synthesis | HIT controls |
| --- | --- |
| FM LITE | Pitch bend and sweep, FM ratio, index and decay, impact and noise. |
| FM FULL | Thru's stereo FM engine with four algorithms, feedback, two operator envelopes, and separate Tone and Drum articulations. |
| RESON LITE | Eight Thru modal bodies, with ring time, damping, brightness, strike, position, noise and modal stretch. |
| RESON FULL | Thru's stereo modal resonator with eight bodies, Tone and Hit articulations, exciter and noise controls, coupling, and overload drive. |
| WT LITE | Eight Thru WT Drum wave families, with shape, sweep through shapes, scan decay, pitch bend and time, impact and noise. |
| WT FULL | Thru's Wave, Spline, and WT Drum generators with stereo width, dual banks, and oversampled phase modulation. |

For **FM FULL**, **EDIT → FM FULL** opens Main, Color, Hit, and Operator
Envelopes. Use the arrows beside the page name or move past the left or
right edge with the D-pad. Each head remembers its page while the app is
open. Select **PAR**, **SER**, or **RING** to use the second operator.
Use **DRUM** for the FM pitch sweep, impact, and noise body controls.
**FM FULL** starts in TRKR's Note playback mode so the Pitch plane
plays it chromatically. The head's playback mode and FM articulation are
separate controls. With Note playback and DRUM articulation you can
sequence kicks, bells, or other hits at different pitches.

For **RESON FULL**, open **EDIT → RESON FULL** for Main, Body, Hit, Drive,
and Output. Tone rings while its gate is held. Hit shapes the attack and
lets the body decay. **Density** on Output compresses overlapping RESON
FULL voices from the same head. Regular and Collision patches can each
set Density. During an overlap, the largest active setting controls that
head's compression.

For **WT FULL**, choose Wave, Spline, or WT Drum under Type on Main.
Wave and Spline each show their own parameter page. WT Drum shows Drum Osc,
Drum Hit, and Drum Color. Each page shows the controls that apply to the
current patch or cell lock. Switching type keeps the values on hidden pages.
Changing Type sets the articulation to Tone for Wave and Spline or Hit for
WT Drum. Change Articulation on Main to choose it yourself. **Drum Start**
on Drum Osc loads one of Thru's six drum recipes. You can lock a Drum Start
on a cell and override individual oscillator or hit values on that same cell.

Open **EDIT** for the selected head's sound parameters. For SLICE, open
**SOUND → EDIT → SLICE EDIT** for the waveform and cue markers.
Edits apply to the next hit. In **EDIT**, drag numeric boxes sideways or
up and down. Tap a box with a down arrow to open its choices. The D-pad
moves focus between boxes. Press **Select** to adjust the focused box with the D-pad. Left/right
move one step and up/down move ten. Press Select again to return to navigation.
**RESET** restores the focused value's factory setting. Tap **SAVE**
to name the base sound. The **Category** picker files a synth preset anywhere
within its engine and keeps the original voicing, including its General MIDI
default. SAMPLE and SLICE presets stay in their playback or slice-map filter.
Their presets save parameter settings, and equal SLICE presets also save the
slice count. The preset library is local to TRKR.

In **EDIT**, touch a slider track to set the value or grab its upright handle
to move it. Drag the label or value for relative adjustment. Tap a choice
field to open its menu. With the controller, use the D-pad to focus a field
and **Select** to enter or leave adjustment.

### Trig locks

Tap **LOCKS** at the bottom of the upper screen, then select a cell and adjust
a parameter in **EDIT** below. The lock applies to the selected head when it
triggers at that cell. Amp and filter envelopes, tuning, HIT controls, and
all FM FULL, RESON FULL, WT FULL, and NOISE FULL pages support locks. A Burst keeps the lock values it started with.
The **ALL** selector switches between lock abbreviations and values for
the focused parameter. **AUDITION** previews the selected hit while
stopped. In **EDIT**, a locked parameter shows its active value and the
base value beneath it. **AMP ADSR** overlays the selected cell and base
envelopes. **FILTER ADSR** plots cutoff, including the effect of **CUT**,
**Peak Cutoff** or **Env amount**, and the ADSR settings. Peak Cutoff can be
locked independently for each hit. During playback, each graph shows the latest
hit's progress and the envelope values it used.
**BYPASS** shows and plays the kit values with the saved lock values as
references. **RESTORE** re-enables the locks. **CLEAR** removes the focused
override. On the upper screen, **CLEAR CELL** next to **LOCKS** removes all
parameter locks on the selected head at that cell. **UNDO** on the lower
screen restores the last lock edit in one step. The locks and
bypass state are saved with the pattern.

In **LOCKS**, turn on **GLIDE ALL** to sweep between matching locks
throughout the pattern. Each head pairs locks for the same control on
distinct cells of its own pitch path. The sweep follows the head's
travel direction, including the return through the loop. Rest cells
count toward the timing and can carry a destination lock. A lock
without a matching destination plays as a step. Glides change voices
that are still sounding and apply to notes triggered during the sweep.

With **GLIDE ALL** off, use **CELL GLIDE** on a starting cell to enable
just that control's outgoing sweep. **GLIDE ALL** is saved with the
pattern and leaves those individual settings intact.

**CUTOFF**, **RESONANCE**, **ENV AMOUNT** and **PEAK CUTOFF** support glides.
Cutoff frequencies travel in equal octaves. A Peak Cutoff sweep needs a
frequency at both ends. Set **PEAK CUTOFF** to **OFF** if you want
**ENV AMOUNT** to control the filter envelope depth. The ↗ marks a
lock with **CELL GLIDE** enabled.

### Wave markers

Open **SOUND → EDIT → SLICE EDIT** with a WAV loaded. Tap the large waveform to
select the slice at that point and place the amber cursor. Tap **+ CUT** to
add a marker there. Drag a handle above the waveform to move a cut. The
**−1 FRAME** and **+1 FRAME** buttons move the selected cut by one sample frame.
**MARKER** sets an exact time or names the slice. **DELETE** removes the
selected cut, and **UNDO** reverses the last marker edit.

Use **− Zoom** and **+ Zoom** or pinch to zoom. Drag the waveform to pan, or tap the
position strip to jump around the WAV. **FIT** shows the whole file.
Set **SENS.** on the toolbar and tap **DETECT** to analyse the WAV. The detector
uses FluCoMa MelBands in builds that include FluCoMa. **EQUAL SLICES** divides
the WAV into the chosen number of regions, up to 128. Both populate the draft
for further manual edits. The editor opens with the embedded cues when present.
**WAV CUES** reloads them into the draft or lets you clear the cuts.

**PRE-ROLL** adds up to 30 ms before the selected start for **AUDITION** and
sets the head's Slice playback parameter. The cue stays at its original
position. On the Thor, D-pad left and right select slices, up and down zoom,
and L1 and R1 nudge the marker. Use the footer to audition, add a cut, or undo
the last marker edit.

**SAVE COPY** writes standard RIFF cues and labels, then loads the copy.
It keeps the original PCM and non-marker chunks byte for byte.

**MIX** gives A, B, X, and Y their own live level fader and stereo pan.
Drag the fader vertically. Drag the pan knob right or up to increase its value.
Pan snaps to center. **M** mutes a group’s onboard sound. **S** lets you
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

### Master and device output

In FX → OUTPUT, MASTER adjusts the level of all banks for playback, WAV and video recording, and resampling. DEVICE TRIM sets your listening level separately for each output. Your previous output gain is recalled as its device trim. PEAK shows the level sent to Android after each stereo channel is softly saturated.

For powered speakers connected to the Thor's jack, choose **Line Out** in
**Jack mode**. Line Out and the Audiohub start at +12 dB.
If Android reports a dedicated line output, TRKR selects Line Out
automatically. The manual Jack setting resets when you unplug the cable.

With a compatible Novation Audiohub 2x4, TRKR can request a 96 kHz fast
AudioTrack stream, with stereo on outputs 1 and 2. **MIX → OUTPUT** can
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

### Head and final mix meters

Open **METERS → LANES** to see all four lanes. Each quadrant pairs its waveform scope with a stereo vectorscope and left/right RMS and peak levels after pan and ducking. A vertical stereo trace means the channels match. A wider trace means they differ. Tap a quadrant to select its lane. Tap **GRID** on the lower screen to return to the sheet.

Choose **MIX** on the top display to see the stereo output after shared
effects, master gain and soft saturation. **FINAL STEREO** pairs a
vectorscope with left and right levels. **SPECTRUM** overlays both channels
on a logarithmic frequency scale. **SPECTROGRAM** shows about four seconds
of frequency history, with the newest audio at the right. Its colors
track the stronger channel at each frequency.

### Sends and effects

The lower **MIX** tabs are **LEVELS**, **SENDS**, **FX**, and **METERS**. On
Thor, the mixer fills the upper display with four head strips. The FX tab
shows the selected effect’s controls in the same space.
**Back** returns to the grid. Use the **D-pad** left and right to select a
MIX tab, then down through the lower controls to the editor. **Select**
opens the focused action or enters adjustment for the focused control.
While adjusting, left and right change a value by one step and up and down
change it by ten. Controls with named choices move by one choice. Press
**Select** again to resume navigation. **Start** always plays or pauses.
**LEVELS** keeps the four head faders, pan, mute and solo.
**SENDS** has Delay, Reverb and Drum Bus knobs for each head. Drag a knob
up or right to increase its level.
The shared returns follow the head's level, pan, mute and solo. Echoes
and reverb tails can continue after the head is muted.

**FX** opens **Duck**, **Drum Bus**, **Delay**, **Reverb**, and **High Pass**.
Choose the effect below. Drag on a slider to set its value, or drag the
label and value area for a relative adjustment.

**HIGH PASS** rolls off the final stereo mix below the selected cutoff.
The slope is 12 dB per octave, and the cutoff ranges from 20 to 250 Hz.
Drag fully left for **OFF**. The filter sits after the shared returns
and before master gain. TRKR remembers the setting for the current
output profile across patterns and kits.

- **Delay** follows the current BPM and the selected note division, with
  a maximum repeat interval of three seconds. Feedback controls the repeats,
  and Tone filters the repeats in the feedback loop.
- **Reverb** has Plate and Room algorithms, with decay, pre-delay and tone.
  It uses the reverb from s3g Thru.
- **Drum Bus** blends a parallel processed copy of the selected heads
  with the dry mix. Drive adds saturation. Glue applies linked dynamics.
  Negative Room contracts the body of a hit, and positive Room lifts it.
  Weight preserves low end, and Tone shifts the balance from dark to bright.
  Circuit selects **SOFT** saturation, asymmetric **CLIP** or **FOLD**.
  **SHAPE** adjusts bias and clipping in Clip and folding and stereo
  interaction in Fold. The **Scrap Metal** factory kit uses Fold.

Set **FX → Duck → Scope** once for the scene. **Bank** gives each bank its own detector and dynamics settings. **Global** uses one detector and one set of controls for all eight banks. Each scope retains its settings when you switch.

On **Sends**, set each lane’s **Duck Key** from 0–100%. A positive weight protects the lane and sets how strongly its signal drives the detector. Zero makes it a ducking target. For a kick in Bank A and a synth in Bank B, choose **Global**, set the kick to **100%** and leave the synth at **0%**. Add a snare at **35%** to let its hits contribute more gently. The key follows lane level, pan and mute/solo. Global also follows the bank fader and mute.

Start with **Depth 6 dB** and **Threshold −24 dBFS**. **Attack**, **Hold**, **Release**, **Detector HPF**, and **Knee** shape the response. **Route** selects dry lanes alone or dry lanes plus their new effect sends. Existing tails decay normally. **Gain Reduction** shows the strongest reduction in the selected scope. Older scenes open in Bank scope. Their former key lane starts at 100% and the others at zero.

Each **RETURN** controls the wet level. At zero the dry signal still plays.
The returns and dry banks sum before the master gain and soft saturation. Send amounts and return settings
are stored with the kit, including in saved patterns and song rows. Older
kits load with their sends at zero.

### MIDI learn and resampling

Connect a MIDI controller and open **SETUP → MIDI LEARN**. Choose a head,
or shared effect, then move the controller to learn its
channel and CC. In **SOUND → EDIT**, hold a parameter’s name or value, or focus it and press **Select + R1**.
**Mappings** lists assignments and lets you relearn or clear one. Each CC
controls one target, and mappings persist across launches. Engine mappings
follow the head's selected model. Incoming CCs edit the working pattern.

Use **SETUP → RECORD → RESAMPLE** to capture the stereo
TRKR output with its effects. Tap **STOP REC** to save the take. Captures
use the current output sample rate and can run for up to 30 seconds. TRKR
saves the WAV in **s3g TRKR → Resamples**, ready for **LOAD WAV**. Choose
the shared TRKR folder first if prompted. **SAVE TAKE** retries a copy
that could not finish.

### Performance capture

Open **SETUP → RECORD → CAPTURE** for stereo WAV,
upper-screen MP4, or a 1080 × 1080 MP4 of both Thor screens and animated
controls. Approve Android’s screen capture prompt for video. Use
**STOP TAKE** under **SETUP → RECORD** or in the Chains footer to finish. TRKR saves takes in
**s3g TRKR → Recordings** when the shared folder is set. Use
**CAPTURE → SAVE A TAKE** to export a take kept in the app.

## Patterns, kits and chains

Open **SCENES** and use touch or the D-pad to switch among **PATTERNS**,
**KITS**, and **CHAINS**. Project import and export are under **SETUP → FILES**. In **PATTERNS**, **LOAD PATTERN**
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

Open **SCENES → KITS** to save the current sound setup under a
name or load a saved kit into the working grid. Kits include the four
engines, base sound edits, playback modes, MIDI routing, mixer levels,
mutes, effect sends and returns, and each head's WAV and slice map. **SAVE PATTERN** and **UPDATE
PATTERN** save the grid with the current kit.

**Factory kits** offers eight starting points drawn from the FM, resonator
and wavetable drum presets. Each kit lists its A, B, X and Y voices before
you load it. Edit the loaded kit and use **Save kit** to name your version.

Use **ASSIGN KIT** to replace the selected pattern's kit
with a factory or saved kit. Choose **Current sound edits** to capture the
working sound setup instead. The pattern's paths, table values, locks and
warp assignments stay in the pattern. Song rows recall the kit attached
to their pattern.


Open **SCENES → CHAINS** to select or name a chain. **ADD SCENE** and **ADD REST** insert steps. Tap **SAVE** to keep the chain. Edit the step length in quarter-beat increments or
repeat the longest active trigger loop in the scene. Tap a step while
playing to jump to it. Use **PLAY**, **PAUSE**, **STOP**, **REWIND** or
**LOOP** on the lower screen. **CLOSE VIEW** closes the upper editor while the chain plays. Recalling a scene from the scene launcher keeps the current
Play or Pause state and ends any running chain.

## Timing

Tap **BPM** on the bank mode page. **AS DRAWN** keeps the relative timing of
recorded visits. Tap a sheet tab or use **L1 / R1** to edit the rate and quantization for another sheet. Your Grid view stays where you left it. **1/4**, **1/8**, **1/16** and **1/32** set the timing grid
for each lane. **RATE** scales the result.

Choose **MICROTIME** and a lane, then draw its timing path on the grid.
Each rhythm hit reads that lane’s current Microtime cell. Each cell has one offset. At a crossing, every path reads the most recent fill or cell edit. Fill follows the selected path and skips protected cells. Hold a cell or use
**TABLE → OFFSET** to choose a shift between −20 ms and +20 ms. Use
**TABLE → RESET CELL** to set it to 0 ms.
**TABLE → CLEAR PATH** removes the timing cycle so the lane reads offsets from
its rhythm cells. Microtime adds 20 ms of scheduling headroom during
sequenced playback. Manual audition stays immediate.

### Timing warps

Open **WARPS**, select a pass and tap or drag anywhere on the graph. A stroke captures up to 32 intervals across the cycle. With **AUDITION DRAFT** on, playback picks up each stroke on release. The 25%, 50% and 75% controls reshape the surrounding section in **PARAMETERS**. Drag one point vertically to adjust it. Above the diagonal means later, below means earlier. With playback running, **AUDITION DRAFT** lets you hear the warp on the current pattern until you switch audition off or leave Warps. **PARAMETERS** shows the combined curve and lets you adjust the three values individually.

In **PARAMETERS**, choose a fixed cycle of 1, 2, 4, 8, 16, or 32 beats,
or follow **Head A**, **B**, **X**, or **Y**. A head reference uses the
selected head’s rhythm-path loop at its rate.
the editor previews the head in the working grid. Compose up to four passes
in order. A pass can apply a curve, steps, or Euclidean timing over its
**From** and **To** range. **Divisions** repeats the transform inside that
range, and **Mix** controls how much of it is applied. The graph shows the
result against straight timing.

**SAVE WARP** adds the composition to the Warp Library. **LIBRARY** loads a
named warp into the editor. Use **WARPS → PARAMETERS → PATTERN WARP** to choose
the working pattern's shared warp. Each head can use a different warp across its
four planes. The head warp runs first, then the shared pattern warp shapes
the result. Pattern saves keep all five assignments.

Each chain step recalls the scene’s saved pattern and lane warps.

### Song files and pattern packs

**SCENES → PATTERNS → PATTERN TOOLS → Generate rhythm variations** uses the current weighted or
Euclidean fill controls to add up to four copies to the bank with different
hit counts. It honors the scope and locked cells.

In **SETUP → FILES**, **SAVE PROJECT** writes a `.trkr` file with the working pattern, complete bank,
arrangement, kit, and its accessible WAVs. **LOAD PROJECT** opens a saved
`.trkr` file and asks before replacing the current project. Received song
files are listed when web sharing is active. **Browse device** opens
Android's file picker.

**EXPORT PATTERN PACK** writes selected patterns and their
referenced warps to `.trkrpack`, optionally with the attached kits and WAVs. **Import pattern pack**
adds new slots with fresh IDs. A bundled kit is applied if you choose
**Use pack kit**. When restoring a kit, sample slots with no bundled WAV can
be relinked in ENGINE. Both archive formats
contain a versioned JSON manifest at `trkr.json` and optional PCM WAV files
for the working kit and the attached kits. They use TRKR's pattern data and
slot IDs. The desktop Tracker `.s3gpack` Phrase/Burst format is separate.

### TRKR folder

Open **SETUP → FILES → APP FOLDER**. Select **Documents** in Android
Files to create or reuse **s3g TRKR** there, or select an existing
**s3g TRKR** folder. This one-time choice gives TRKR access after restart.

Organize `.wav`, `.trkr`, `.trkrpack`, and `.xlsx` files and subfolders in
Android Files. **APP FOLDER** opens the same library inside TRKR.
**SOUND → LOAD WAV** shows WAVs in the library for the selected head.
Select a WAV and press **AUDITION** to hear it. Press **LOAD** to assign it
to the head. Choosing a different file or closing the picker stops playback.
The project, pattern pack, and spreadsheet import actions show their
matching file types. **Browse device** lets you open files elsewhere.
When exporting, the Android picker starts in the TRKR folder.

Loading a library WAV makes a working copy for the head. Its original
stays in the folder, and reorganizing the original in Android Files
keeps the working copy available to the current project.

### Web sharing over Wi-Fi or USB

For Wi-Fi, connect the Thor and your computer or phone to the same Wi-Fi
network. In **SETUP → FILES**, use **WEB TRANSFER** and
choose **Wi-Fi**. Open the address shown on the Thor in a browser and enter the
pairing code.

For USB, choose **WEB TRANSFER → USB**. On your computer, install Python 3.8 or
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

Under **Recordings**, click a finished MP4 or stereo WAV to download it.
This includes takes kept in the app and those saved in **s3g TRKR → Recordings**.
Click **Refresh recordings** after saving a new take.

Download a complete song backup, the saved pattern bank, or the original
WAV assigned to any head. WAV downloads and uploads preserve existing cue
markers. **Choose files** sends one or more `.trkr`, `.trkrpack`,
`.xlsx`, or `.wav` files. **Choose folder** keeps the source folder and
subfolder names under **s3g TRKR**. Uploads in that folder remain after
sharing stops, and duplicate filenames are saved as separate copies.

Before you choose a TRKR folder, uploads go to **Received files**. That
temporary inbox can hold up to 64 files or 256 MiB. Choosing a TRKR
folder during the session copies existing inbox files into it. **Stop
sharing** ends the session. Use `python3 scripts/usb-share.py --uninstall`
to turn off automatic forwarding on macOS, then
`python3 scripts/usb-share.py --close` to remove the current ADB rule.

### Table spreadsheets

In **SETUP → FILES**, choose **IMPORT TABLES** or **EXPORT TABLES** to work
with `Tables.xlsx` through Android's file picker. The paired USB page also has
**Table spreadsheet** for download. Send a workbook back and choose
**Import tables** under **WEB TRANSFER → Received files**. Edit the workbook in
Excel or Google Sheets and save or download it as Microsoft Excel (`.xlsx`).

The workbook uses the same cell addresses as the tracker. **Rhythm**
uses X for a hit and --- for a rest. **Pitch** and **Velocity** use
integers from 0 to 127, and **Probability** uses integers from 0 to 100.
**REPEATS** uses the grid's effect labels, including B01–B08 and GLT. The four
**Slice** tabs use slice numbers 1–128. **Setup!B1** selects 8, 10, 12, 14,
or 16 as the grid size.

Enter a value to replace that cell. Blank cells and omitted tables are
skipped. Calculated formulas import their saved results. The import
updates the working pattern's tables and grid size. Paths, kit, timing,
locks and values outside the active area are preserved.

### Cell actions, Burst, and Glitch

On the REPEATS plane, **TABLE** groups **CELL ACTION**, **BURST**, and **GLITCH**.
Choose **CELL ACTION → GLITCH** to assign **GLT** to the selected cell. Each
successful hit on that REPEATS cell captures the first few milliseconds of
the head's sound, then repeats the capture as audio. Tap **GLITCH** beside
**BURST** to open the head's amount, capture length, repeats, and mode in
one window. Divide shortens the fragment on each pass.
Glitch starts only when that head's REPEATS path is on **GLT** at the hit.
The next hit without GLT plays dry. A GLT cell uses full Amount when
the base is zero. An Amount lock overrides that setting, and a zero
lock bypasses the effect for the selected pitch-plane cell. The kit
saves the head's Glitch settings. Use **GLITCH LOCKS** in **LOCKS** to set
per-hit overrides.

Select a cell and tap **TABLE → BURST** on the REPEATS plane to open its Burst editor.
A steady hold on the upper REPEATS grid opens the editor from HEAD or the REPEATS choices
from TABLE. Select a slot from B01 to B08 inside the Burst editor.
The first four begin as double, flam, triple and roll. Edit up to eight
events with the step ruler and the **When**, **Pitch offset** and **Velocity**
controls. Cells referencing the same Burst slot share its timing and accents
within the pattern. A Burst evaluates the parent hit's chance once, then
places its events inside the trigger head's current dwell. Its events use the
same engine and MIDI route as the parent.
