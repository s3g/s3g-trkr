The FM, RESON, TABLE, NOISE, and LOWFORM cores and their dependencies come from s3g Thru at `f57f032`.
TRKR runs a fixed patch per voice. The upstream headers are kept verbatim.
The Android package includes the same BSD 3-Clause license in
`assets/licenses/Thru-Reverb-LICENSE.txt`.

The XY OVERRIDE region uses Thru's `s3g_fx/s3g_buffer_processor.h` at the
same revision, with a dry-history write path for TRKR. MOTION adapts the
single-reader trajectories and event modes from Thru's `sample_motion_app.h`.
The XY STUTTER, SPOOL, and RERUN readers follow s3g NOUT's
`native/nout_layers.cpp` at `4f058c1`.
The XY field also adapts NOUT's Night Ink palette and surface projection
from the Java layer field and drawing classes at that revision.
