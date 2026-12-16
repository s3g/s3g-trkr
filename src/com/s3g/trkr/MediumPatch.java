package com.s3g.trkr;

import com.s3g.trkr.TonePages.Parameter;

/** Per-junction tuning and impact for the PERC bank's shared body. */
final class MediumPatch {
    static final int ID = 18, COUNT = 9, FIRST = MembraneKickPatch.FIRST + MembraneKickPatch.COUNT;
    static final int TUNE = FIRST + 0, DECAY = FIRST + 1, DAMP = FIRST + 2, COUPLE = FIRST + 3, HARD = FIRST + 4, FORCE = FIRST + 5, RADIATION = FIRST + 6, MODAL = FIRST + 7, MATERIAL = FIRST + 8;

    static final TonePages PAGES = new TonePages(FIRST, new String[]{"BODY", "STRIKE"},
            new int[][] {{MATERIAL, MODAL, RADIATION, COUPLE, TUNE, DECAY, DAMP}, {HARD, FORCE}}, new Parameter[] {
                new Parameter("TUNE", "TUNE", 45, 620, 124, 1, 1, "Hz", true),
                new Parameter("DECAY", "DEC", 90, 3200, 760, 10, 1, "ms", true),
                percent("DAMPING", "DAMP", 40),
                percent("COUPLING", "CPL", 65),
                percent("STRIKE HARDNESS", "HARD", 56),
                percent("STRIKE FORCE", "FORC", 76),
                percent("RADIATION", "RAD", 28),
                percent("MODAL BLEND", "MOD", 42),
                new Parameter("MATERIAL", "MAT", 0, MediumMaterial.NAMES.length - 1,
                        MediumMaterial.STEEL.ordinal(), 1, 1, "", false, MediumMaterial.NAMES)
            }, (field, values) -> field != MATERIAL || values.applyAsInt(MODAL) != 0, MODAL);

    private static Parameter percent(String label, String abbreviation, int initial) {
        return new Parameter(label, abbreviation, 0, 100, initial, 1, 1, "%", false);
    }

    private MediumPatch() {}
}
