# TRKR engine parity with s3g Thru

Each TRKR head owns its patch, source sample, and playback state. A hit or a
Collision sound can start a voice using that state. The shared clock still
provides tempo for synced engines. A voice can read multiple regions or cycles
within its own sample.

The comparison uses TRKR `e896bf8` and Thru `f57f032`. The TRKR control counts
refer to the engine page, excluding the common amp and filter pages.

| Engine | TRKR today | Thru behavior and how it fits one head |
| --- | --- | --- |
| FM | **FM FULL** runs Thru's fixed-lane stereo core with all 32 controls. The original eight-control FM is still selectable. | Algorithms, operator envelopes, feedback, tone and drum articulation, stereo width, filter, and drive run independently per head. |
| RESON | **RESON FULL** runs Thru's fixed-lane stereo resonator with all 32 voice controls and Density. The original eight-control RESON is still selectable. | The head's summing bus adapts Thru's Density processor to compress only that head's full resonator voices. |
| TABLE | **WT FULL** runs Thru's fixed-lane core with all 40 controls. WAVETABLE still offers the original eight-control drum engine. | Wave, Spline, and Wavetable Drum run per voice, including dual banks, blend, and oversampled phase modulation. Drum Start applies Thru's complete recipe. |
| NOISE | **NOISE FULL** runs Thru’s fixed-lane stereo bank and event engine. The original six-control NOISE remains selectable. | Each voice has 24 core, bank, and event controls, 32 band ratios, and 32 signed levels. |
| SAMPLE / SLICE | Forward, Reverse, Loop and Ping Pong with source windows, stretch on Sample, and pre-roll and maps on Slice. | Each voice uses its head’s WAV. Slice maps follow the head, divide the window equally, read detected transients or WAV cues, or resolve automatically. Slice Edit writes an edited WAV copy. |
| CUT-UPS | Hit, Free or Tempo clock, region sources, repeat, timing and level variation, gate and join, with independent phrase voices. | Poly Path offsets the voices within the head’s own WAV. |
| TEXTURE | Four event patterns, 0.25–24 Hz, interval quantization, stereo spread, and region source controls. | A voice launches events from regions in the head’s WAV. |
| GRAINS | The existing model has six windows, cloud and timing variation, source motion, Stutter, Shrink, Doublets, Sorter, and a 4/8/16-grain limit per voice. | Uses the selected head’s WAV and its addressed region. The Thru Travel Envelope and live source input remain outside this pass. |
| WEAVE | One to four long layers with Bell, Hann, Triangle or Plateau windows, pitch and reverse, source spray, duration and level variation, and scan or per-layer advance. | Layer origins and the active Field stay within the head's WAV or the region addressed by its cell. |
| WAVESETS | Up to 32 cycles per group, Repeat, Stretch/Preserve/Hold advance, four orders, ten processes and five analysis detail settings. | Cycle pairing and analysis use the head’s WAV and its addressed region. |

FM FULL, RESON FULL, and WT FULL use Thru's `setPatchRange(0, 0)` for
each note, including Collision and preset auditions. NOISE FULL uses the same fixed-lane model directly, with an independent
random stream per voice. Older patterns open with their existing patches and cell locks. Verify each native core against Thru at matching
note, gate, sample rate, and patch settings. Use seeded renders for stochastic engines.
Confirm source, timing, and window behavior separately for adapted sample
engines. TRKR's existing Glitch cell effect has its own behavior and parameters.

## Lower-screen editor

Keep the head selector, Amp ADSR, Filter ADSR, Glitch, and Audition in the
existing editor. The engine tab opens a named parameter page. Use the current
four-column layout with up to two rows of controls per page and a strip for
the page name, index, and touch arrows. The D-pad moves focus across controls
and visits adjacent pages at the left or right edge when a parameter is outside
adjust mode. Select keeps its existing role of entering or leaving adjust mode.
FM FULL, RESON FULL, WT FULL, and NOISE FULL use the same page definitions in the regular,
trig-lock, and Collision editors. Numeric controls drag and enumerated
controls open a menu on tap. The lower screen remembers the
page per head during the session.

| Engine | Pages |
| --- | --- |
| FM | Main, Color, Hit, Operator Envelopes |
| RESON | Main, Body, Hit, Drive, Output |
| TABLE | Main, Wave, Spline, Drum Osc, Drum Hit, Drum Color |
| NOISE | Main, Bank, Events, then eight band pages. Each band page shows four ratios and their four levels. |
| SAMPLE / SLICE | Playback, Source, Regions (Slice) |
| CUT-UPS | Clock, Path, Reader, Source |
| TEXTURE | Events, Pattern, Source |
| GRAINS | Grain, Shape, Cloud, Variation, Process, Regions, Source |
| WEAVE | Layers, Shape, Motion, Variation, Source |
| WAVESETS | Cycles, Process, Source |

A common descriptor supplies each parameter's persistent ID, value range,
units, default, page, availability, and lock support. Use it for the regular
patch editor and cell lock editor so they expose the same controls. Reuse the
page definitions for the Collision patch editor as those engines gain controls.

## Thor render headroom

Eight voices per case, 192-frame blocks, 1,600 timed blocks per run after
warmup. Timings are native render work on the Thor in an isolated process. The
TRKR cases included mixer effects. The Thru cases rendered fixed-lane voices
with no bus effects. Their workloads differ.

| Render case | p99 at 48 kHz | p99 at 96 kHz |
| --- | ---: | ---: |
| Current TRKR engine cases with effects | 0.058–0.123 ms | 0.058–0.116 ms |
| Thru FM | 0.323 ms | 0.325 ms |
| Thru RESON | 0.321 ms | 0.321 ms |
| Thru TABLE | 0.153 ms | 0.150 ms |
| Thru NOISE, 8 bands | 0.163 ms | 0.162 ms |
| Thru NOISE, 32 bands | 0.334 ms | 0.333 ms |

The integrated FM FULL build rendered eight voices with delay, reverb, and
bus effects in 0.492 ms p99 per 192-frame block at both 48 and 96 kHz on
the Thor. The same harness measured 0.072 ms at 48 kHz and 0.071 ms at
96 kHz for the original FM. Each run timed 1,600 blocks after warmup.
Thermal status was normal before and after this isolated render test.

The integrated RESON FULL build rendered eight notes with Density at 65%
and the mixer effects active in 0.375 ms p99 per 192-frame block at both
48 and 96 kHz. The same run measured 0.498 ms p99 for eight FM FULL voices
at 96 kHz. Each run timed 1,600 blocks after warmup.

A second eight-voice test measured WT FULL with mixer effects at
0.266 ms p99 for Wave, 0.299 ms for Spline, and 0.465 ms for WT Drum at
96 kHz. The original WAVETABLE measured 0.083 ms on the same harness.
Each run timed 1,600 blocks after warmup.

With eight NOISE FULL voices and the mixer effects active, the Thor measured
0.242 ms p99 for eight moving bands per voice, 0.404 ms for 32 moving bands,
and 0.248 ms for dense DATA at 96 kHz. Each case used 1,600 timed 192-frame
blocks. The maximum in the 32-band case was 0.424 ms.

The 96 kHz block budget is 2 ms. Keep the 192-frame block through the ports
and use the measured headroom for stereo oversampling, more grain overlap, and
the full noise bank. Build FFT or region analysis and interpolation tables off
the audio thread. Measure the integrated build with active displays, regular and
Collision voices, wet mixes, and sustained runtime. The integrated checks need
render percentiles, audio underruns, thermal behavior, and listening. Output
latency requires a separate measurement across the actual audio route.
