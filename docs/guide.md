# s3g TRKR user guide

[Installation and quick start](../README.md)

## Lower-screen controls

**PLAY** and **PAUSE** share the leftmost footer button. **AUDITION** is
always next to it when available. On **HEAD** it triggers the selected head
at its playhead position. In **ENGINE** and **EDIT** it previews the selected
sound, and in lock editing it previews the selected cell. The right-hand
buttons follow the page you are working in.

## Four planes

Each plane uses the pattern's grid size. Choose 8 × 8, 10 × 10, 12 × 12,
14 × 14, or 16 × 16. Heads that share a letter form a group across the four
planes. The Rhythm head triggers that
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

Tap **RATE** in **HEAD** to choose a speed from ¼× through 8× for the
selected head and plane. The menu includes dotted and triplet intervals.
1× is one sixteenth note per step with Straight timing. Drawn timing
preserves the relative spacing of visits inside the rate-scaled loop.

## Hit mask and fills

On **TABLE**, **DRUM** shows `X` on hits and `---` on rests. Choose the
assigned MIDI note in **ENGINE**. The internal engine uses its own tuning. **NOTE** displays
the stored pitch and **SPEED** displays its playback ratio. All three show
`---` on rests and use the same hit mask.

- Tap the upper grid with TABLE open to toggle hits and rests. Hold a cell to
  edit its value. In DRUM mode, holding a cell opens ENGINE. Drag to record a
  path on any page. On other pages, a single tap
  pins the head.
- **RANDOMIZE** uses the **DENSITY** and **BIAS** controls beneath it. It fills
  to **DENSITY** where locks permit. **BIAS** raises the weight
  of every fourth cell above its neighbors without raising the hit count. In
  **SLICE** mode, each unlocked hit also gets a slice from the selected head's
  active map.
- **EUCLID** spreads the chosen **PULSES** through the scope. **FILL SCOPE**
  applies to rhythm and pitch fills. **TABLE** reads left to right, top to bottom.
  **PATH** follows the selected trigger head's recorded
  order and counts a revisited cell once. Rhythm fills preserve locked cells and
  stored pitches.

In **NOTE** mode, open **TABLE → PITCH SCALE** to set the pattern's root and scale.
Use the D-pad to select a cell. The left stick moves by one scale degree left
or right and five degrees up or down. Existing pitches keep their values when you
apply a new scale. Select **CHROMATIC** for semitone steps.

**PITCH FILL** shares the root and scale with stick editing. Choose an **ORDER**,
**START OCTAVE**, and span in **OCTAVES**, then tap **FILL**. It preserves
locked cells, paths, and the hit mask. Tap **CLOSE** to discard the selections
without applying them.

Drag **DENSITY**, **BIAS**, **PULSES**, or a numeric **CELL VALUE** directly
on the lower panel. Lift your finger to set the value.

## Play and edit

- **Start** plays or pauses. **Select** cycles planes, or hold **Select** and
  press **A/B/X/Y** to choose a plane directly. **ABXY** alone selects the head
  group. Use **AUDITION** to play a hit using that head's current values.
- On Pitch, Velocity, Chance, and FX, the **D-pad** selects a grid cell
  and the **left stick** edits its value. Hold a direction to repeat.
  Press the left stick to toggle the selected cell between a hit and a rest.
  Left and right adjust by one. Up and down adjust by five. In DRUM mode,
  right or up sets a hit, and left or down sets a rest.
- On **HEAD**, move the **right stick** left/right for the previous/next
  recorded visit of the selected head and plane. On Pitch, up/down goes to the
  previous/next hit and skips rests. On the other planes every visit is eligible.
  Hold a direction to repeat. The grid outlines the selected cell and the
  timeline marks the visit. Navigation wraps at the path ends.
- Tap **L1** or **R1** to mark the recent head audio for cue 1 or 2.
  Tap **L2** or **R2** to play that cue. Customize each slot under
  **MIX → EFFECTS → CUES** with **LENGTH**, **REPEATS**, **SPEED**,
  **RE-ENTRY**, and **PRE-ROLL**. Set pre-roll before marking to start the
  loop up to 500 ms before the mark press. Triggering early waits for the
  selected loop length to finish recording. **HOLD** toggles playback with each tap. A numbered
  cue plays the full repeat count per tap. **RUNNING** keeps the sequence
  advancing, while **RESUME** holds its position until the chop ends.
  Chops continue as you switch pages and feed each head's XY FX and mixer strip.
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
  grid size, including in song rows and archives.
- Every drag captures the time between cell visits and the final release.
  **HEAD** shows the same path on its timing timelines. At **1×**, **STRAIGHT**
  advances one cell per sixteenth note on every moving head. A four-cell
  path takes one beat and an eight-cell path takes two. **DRAWN** fits the
  finger's relative timing to that path's own loop length. Tap either
  timeline to switch timing. The bright marker follows the current visit.
  **WARP** assigns a warp to the selected head from the Warp Library.
  **Off** clears that head's assignment.
  **BYPASS** skips both warp layers for the selected head. Tap **BYPASSED**
  to restore that head's warp timing. Pattern saves keep the bypass setting.
  In **TIMING → CLOCK → PATTERN WARP**, choose **Warp draft** to audition the current composition.
  **STRAIGHT** and **DRAWN** change the authored timing and end draft audition.
- Each head's **RATE** changes its step length. Playback runs on a
  96-tick-per-quarter-note grid.
  **REWIND** restores the saved path starts.
- On **VELOCITY**, **CHANCE**, and **FX**, **RANDOMIZE** generates values and
  **DEFAULT VALUES** writes the plane's regular fill. **EUCLID** uses **PULSES** to distribute
  accents on Velocity, gates on Chance, or repeats on FX. **LOCK CELL** keeps
  the selected cell from being changed by fills.

## Table Tools

Tap **TOOLS** in the **TABLE** footer. Choose **CURRENT PLANE** or **ALL PLANES**,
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
**TOOLS** to paste an earlier copy.

**Undo** and **Redo** step back and forward through one table edit, including
drawing paths, pinning heads, fills, and clipboard edits. A held stick
adjustment is one edit. A new table edit replaces the redo. In **TOOLS**,
press **L1** to undo, **R1** to redo, or **Y** to restore the saved tables.

**Restore Saved** recalls the table data, paths, timing, and locks from the
pattern most recently saved or loaded in **PROJECT → PATTERNS**. It keeps the current
tempo, kit, and mixer. Restore is itself undoable. The three controls work
while the working pattern plays.

## Collision voices

Open **HEAD → COLLISION** for A, B, X or Y. Each sound has a separate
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
its own WAV. **ENGINE → MODE** sets how the head reads the first plane. Its
heading on **TABLE** reflects the selected mode.

**SAMPLE** plays a WAV forward, in reverse, in a loop, or back and forth.
Use the Source page to select a window and enable pitch-preserving stretch.
**SLICE** plays a region with the same direction choices and optional pre-roll.
Equal regions, detected transients, and WAV cues can supply those regions.
**HEAD MAP** follows **ENGINE → SLICE MAP** for the current head.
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
Assignments are per head and stay stored under rests. FX, chance, and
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
**ENGINE → SLICE EDIT** for the waveform and cue markers.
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

Open **ENGINE → SLICE EDIT** with a WAV loaded. Tap the large waveform to
select the slice at that point and place the amber cursor. Tap **+ CUT** to
add a marker there. Drag a handle above the waveform to move a cut. The
**−1 FRAME** and **+1 FRAME** buttons move the selected cut by one sample frame.
**MARKER** sets an exact time or names the slice. **DELETE** removes the
selected cut, and **UNDO** reverses the last marker edit.

Use **−** and **+** or pinch to zoom. Drag the waveform to pan, or tap the
overview strip to jump around the WAV. **FIT** shows the whole file.
Set **SENS.** on the toolbar and tap **DETECT** to analyse the WAV. The detector
uses FluCoMa MelBands in builds that include FluCoMa. **EQUAL SLICES** divides
the WAV into the chosen number of regions, up to 128. Both populate the draft
for further manual edits. The editor opens with the embedded cues when present.
**WAV CUES** reloads them into the draft or lets you clear the cuts.

**PRE-ROLL** adds up to 30 ms before the selected start for **AUDITION** and
sets the head's Slice playback parameter. The cue stays at its original
position. On the Thor, D-pad left and right select slices, up and down zoom,
and L1 and R1 nudge the marker. A auditions, X adds a cut, and Y undoes
the last marker edit.

**SAVE COPY** writes standard RIFF cues and labels, then loads the copy.
It keeps the original PCM and non-marker chunks byte for byte.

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

### Head and final mix meters

Open **MIX → METERS** to put the A, B, X and Y meters on the upper display.
Choose **ENGINE** on the upper display, then open **EDIT** on the lower
display to watch the engine while changing its controls. Tap a quadrant or
press A, B, X or Y to select that head. **GRID** returns to the table.

- **ENGINE** shows a scope for synths and the source waveform for sample
  engines. On sample engines, the colored marks follow active read
  positions and regions. In Grains and Weave, the marks move down the
  waveform area as the grains and layers age.
- **SCOPE** shows each head's left and right signals on a shared,
  automatically scaled time plot.
- **STEREO** shows an automatically scaled vectorscope. Mono draws
  vertically along the mid axis. A wider trace shows more difference between left and right.

The head views show left and right RMS bars and peak markers after head
level, pan and ducking.

Choose **MIX** on the top display to see the stereo output after shared
effects, master gain and the output limiter. **FINAL STEREO** pairs a
vectorscope with left and right levels. **SPECTRUM** overlays both channels
on a logarithmic frequency scale. **SPECTROGRAM** shows about four seconds
of frequency history, with the newest audio at the right. Its colors
track the stronger channel at each frequency.

### Sends and effects

The **MIX** tabs follow the signal path from left to right.
**XY FX → LEVELS → SENDS → EFFECTS → METERS**.
Use the **D-pad** left and right to select a MIX tab. Move down through
**MASTER** to the faders, sends, or effect tabs and their controls. **Select**
opens the focused action or enters adjustment for the focused control.
While adjusting, left and right change a value by one step and up and down
change it by ten. Controls with named choices move by one choice. Press
**Select** again to resume navigation. **Start** always plays or pauses.
**LEVELS** keeps the four head faders, pan, mute and solo.
**SENDS** has XY, Delay, Reverb and Drum Bus amounts for each head.
The shared returns follow the head's level, pan, mute and solo. Echoes
and reverb tails can continue after the head is muted.

Raise the **XY** send for at least one head under **MIX → SENDS**.
Open **MIX → XY FX** to put the five weighted regions on the upper screen
and the **RETURN**, **STUTTER**, **SPOOL**, **RERUN**, and **OVERRIDE** pages
on the lower screen. Switching the lower page keeps the pad available.
Touch or drag the pointer to mix the regions. It stays where you leave it,
including when you switch back to **GRID**. Tap **DRY** to return the pointer
to the dry point.
The affected signal goes on to the head fader and the regular effect sends.

Use the controls to the right of the pad. Tap **REC** to start a gesture at
the current pointer, then drag through
the field. Lift your finger or tap **STOP REC** to start looping the take.
**PAUSE** holds the pointer in place, and **LOOP** resumes. Touch the field
to take over by hand, or tap **DRY** to pause and reset the pointer. The loop
continues when you return to **GRID**. TRKR remembers one take across app
launches, ready to play. **CLEAR** removes it.
Tap the direction button to cycle **FWD**, **REV**, and **PALINDROME**.
Palindrome retraces the gesture from end to start after the forward pass,
so one round trip takes twice the recorded duration. TRKR remembers the direction.

- **STUTTER** gates a short window and refreshes it after the selected
  number of repeats.
- **SPOOL** slows past a stop into reverse, then accelerates back into the
  live signal.
- **RERUN** repeats a longer captured phrase and crossfades into the next
  capture.
- **OVERRIDE** uses Thru's buffer processor for variable-speed repeats,
  skips, reverse, stereo spread, crush and errors.

Tap **EDIT** and drag any zone point, including DRY, to reshape its region.
Select a point on the field or tap its name to adjust its **WEIGHT** slider.
The lower processor pages apply changes as you adjust them. The field and
send amounts save with the kit. TRKR remembers the last pointer separately.

**XY FX → RETURN** sets the wet amount for all four heads.
It scales each head's XY send from dry at 0% to the full send amount at 100%,
before the head fader and the Delay, Reverb and Drum Bus sends. The kit saves
the return level. Existing kits open at 100%.

**EFFECTS** edits the shared stereo returns and the output high-pass filter.

**HIGH PASS** rolls off the final stereo mix below the selected cutoff.
The slope is 12 dB per octave, and the cutoff ranges from 20 to 250 Hz.
Drag fully left for **OFF**. The filter sits after the shared returns
and before the limiter. TRKR remembers the setting for the current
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

**DUCK** uses one head's audio to briefly lower the other three
heads. Choose **KEY A**, **B**, **X**, or **Y**. The stereo-linked detector
listens after the key head's level, pan, mute and solo. **DEPTH** caps the
reduction. **THRESHOLD**, **ATTACK**, **HOLD**, **RELEASE**, **DETECTOR HPF**,
and **KNEE** shape the response. For kick-led ducking, start with **KEY A**,
**6 dB** depth and **−24 dBFS** threshold.

**ROUTE** controls whether the reduction applies to the dry heads alone or
also to new Delay, Reverb, and Drum Bus sends. Existing effect tails keep
decaying. **GAIN REDUCTION** shows the strongest current attenuation.
**KEY OFF** and zero depth bypass ducking. Duck settings are saved with the
kit and open disabled in older kits.

Each **RETURN** controls the wet level. At zero the dry signal still plays.
The returns sum into the master limiter. Send amounts and return settings
are stored with the kit, including in saved patterns and song rows. Older
kits load with their sends at zero.

### MIDI learn and resampling

Connect a MIDI controller and open **MIX → MIDI INPUT**. Choose a head,
shared effect, or XY FX parameter, then move the controller to learn its
channel and CC. **EDIT → MIDI LEARN** learns the focused engine field.
**Mappings** lists assignments and lets you relearn or clear one. Each CC
controls one target, and mappings persist across launches. Engine mappings
follow the head's selected model. Incoming CCs edit the working pattern.

Use **RESAMPLE** in **MIX** or the **SONG** transport to capture the stereo
TRKR output with its effects. Tap **STOP REC** to save the take. Captures
use the current output sample rate and can run for up to 30 seconds. TRKR
saves the WAV in **s3g TRKR → Resamples**, ready for **LOAD WAV**. Choose
the shared TRKR folder first if prompted. **SAVE TAKE** retries a copy
that could not finish.

### Performance capture

Open **CAPTURE** in the **MIX** or **PROJECT → SONG** footer for stereo WAV,
upper-screen MP4, or a 1080 × 1080 MP4 of both Thor screens and animated
controls. Approve Android’s screen capture prompt for video. Use
**STOP TAKE** to finish in either footer. TRKR saves takes in
**s3g TRKR → Recordings** when the shared folder is set. Use
**CAPTURE → SAVE A TAKE** to export a take kept in the app.

## Patterns and songs

Open **PROJECT** and use touch or the D-pad to switch among **PATTERNS**,
**KITS**, **SONG**, and **FILES**. In **PATTERNS**, **LOAD PATTERN**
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

Open **PROJECT → KITS** to save the current sound setup under a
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


In **PROJECT → SONG**, use **+ ROW** to select a pattern from the bank. Tap a row to
choose its pattern, bar span, and repeats. Tap the **BPM** or **WARP** value
to edit that row's override. Rows can set 1–999 BPM or use the project tempo.
**MOVE ↑ / ↓** reorders the selected row. Tap **SPAN / LOOP** on a row to set **IN** and **OUT** as inclusive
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
the Project page before an arrangement starts.

## Timing

Set the project tempo in **TIMING → CLOCK**. Drag the BPM number right
or up to increase it, or left or down to decrease it. Longer drags cover more
of the 1–999 BPM range. **−** and **+** change it one BPM at a time.
The Clock page shows the active row's BPM during song playback.

### Timing warps

In **TIMING → WARPS**, choose a fixed cycle of 1, 2, 4, 8, 16, or 32 beats,
or follow **Head A**, **B**, **X**, or **Y**. A head reference uses the
selected row's rhythm-path loop at that head's rate. Without a song row,
the editor previews the head in the working grid. Compose up to four passes
in order. A pass can apply a curve, steps, or Euclidean timing over its
**From** and **To** range. **Divisions** repeats the transform inside that
range, and **Mix** controls how much of it is applied. The graph shows the
result against straight timing.

**SAVE WARP** adds the composition to the Warp Library. **LIBRARY** loads a
named warp into the editor. Use **TIMING → CLOCK → PATTERN WARP** to choose
the working pattern's shared warp. Each head can use a different warp across its
four planes. The head warp runs first, then the shared pattern warp shapes
the result. Pattern saves keep all five assignments.

In **PROJECT → SONG**, a row's **WARP** setting chooses the shared layer.
**Pattern** follows the saved pattern, **Global** follows **TIMING → CLOCK → GLOBAL SONG WARP**, and a named warp sets the layer for that row. **Off** bypasses
the shared layer. The pattern's head warps still apply. Both layers restart
at the start of every row. Saved songs carry the library and assignments.

### Song files and pattern packs

**PROJECT → PATTERNS → PATTERN TOOLS → Generate rhythm variations** uses the current weighted or
Euclidean fill controls to add up to four copies to the bank with different
hit counts. It honors the scope and locked cells.

In **PROJECT → FILES**, **SAVE PROJECT** writes a `.trkr` file with the working pattern, complete bank,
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

Open **PROJECT → FILES → TRKR FOLDER**. Select **Documents** in Android
Files to create or reuse **s3g TRKR** there, or select an existing
**s3g TRKR** folder. This one-time choice gives TRKR access after restart.

Organize `.wav`, `.trkr`, `.trkrpack`, and `.xlsx` files and subfolders in
Android Files. **TRKR FOLDER** opens the same library inside TRKR.
**ENGINE → LOAD WAV** shows WAVs in the library for the selected head.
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
network. In **PROJECT → FILES**, use **OPEN SHARING** under **WEB SHARING** and
choose **Wi-Fi**. Open the address shown on the Thor in a browser and enter the
pairing code.

For USB, choose **OPEN SHARING → USB**. On your computer, install Python 3.8 or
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

In **PROJECT → FILES**, choose **IMPORT TABLES** or **EXPORT TABLES** to work
with `Tables.xlsx` through Android's file picker. The paired USB page also has
**Table spreadsheet** for download. Send a workbook back and choose
**Import tables** under **OPEN SHARING → Received files**. Edit the workbook in
Excel or Google Sheets and save or download it as Microsoft Excel (`.xlsx`).

The workbook uses the same cell addresses as the tracker. **Rhythm**
uses X for a hit and --- for a rest. **Pitch** and **Velocity** use
integers from 0 to 127, and **Chance** uses integers from 0 to 100.
**FX** uses the grid's effect labels, including B01–B08 and GLT. The four
**Slice** tabs use slice numbers 1–128. **Setup!B1** selects 8, 10, 12, 14,
or 16 as the grid size.

Enter a value to replace that cell. Blank cells and omitted tables are
skipped. Calculated formulas import their saved results. The import
updates the working pattern's tables and grid size. Paths, kit, timing,
locks and values outside the active area are preserved.

### Cell FX, Burst, and Glitch

On the FX plane, **TABLE** groups **CELL FX**, **BURST**, and **GLITCH**.
Choose **CELL FX → GLITCH** to assign **GLT** to the selected cell. Each
successful hit on that FX cell captures the first few milliseconds of
the head's sound, then repeats the capture as audio. Tap **GLITCH** beside
**BURST** to open the head's amount, capture length, repeats, and mode in
one window. Divide shortens the fragment on each pass.
Glitch starts only when that head's FX path is on **GLT** at the hit.
The next hit without GLT plays dry. A GLT cell uses full Amount when
the base is zero. An Amount lock overrides that setting, and a zero
lock bypasses the effect for the selected pitch-plane cell. The kit
saves the head's Glitch settings. Use **GLITCH LOCKS** in **LOCKS** to set
per-hit overrides.

Select a cell and tap **TABLE → BURST** on the FX plane to open its Burst editor.
A steady hold on the upper FX grid opens the editor from HEAD or the FX choices
from TABLE. Select a slot from B01 to B08 inside the Burst editor.
The first four begin as double, flam, triple and roll. Edit up to eight
events with the step ruler and the **When**, **Pitch offset** and **Velocity**
controls. Cells referencing the same Burst slot share its timing and accents
within the pattern. A Burst evaluates the parent hit's chance once, then
places its events inside the trigger head's current dwell. Its events use the
same engine and MIDI route as the parent.
