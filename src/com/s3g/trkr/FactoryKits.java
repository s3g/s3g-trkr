package com.s3g.trkr;

import static com.s3g.trkr.VoicePatch.FM;
import static com.s3g.trkr.VoicePatch.RESON;
import static com.s3g.trkr.VoicePatch.TABLE;

final class FactoryKits {
    private static final int KICK = 0, SNARE = 1, HAT = 2, METAL = 3, TOM = 4, CLAP = 5, PERC = 6;
    private static final Kit[] KITS = {
        kit("Dry Circuit", "Short FM hits, dry wood accent", new int[]{90, 85, 61, 68}, new int[]{0, 3, 22, -19},
            patch(FM, KICK, "Dry Punch"), patch(FM, SNARE, "Paper Crack"), patch(FM, HAT, "Tin Tick"),
            patch(FM, PERC, "Wood Block")),
        kit("Sub Pressure", "Deep FM kick, wire snare and low tom", new int[]{95, 80, 54, 74}, new int[]{0, 0, 24, -14},
            patch(FM, KICK, "Sub Drop"), patch(FM, SNARE, "Deep Wire"), patch(FM, HAT, "Half Open"),
            patch(FM, TOM, "Low Hide"))
            .send(MixEffects.DRUM_BUS, 29, 38, 0, 14),
        kit("Felt & Foil", "Damped resonators with a tight hat", new int[]{92, 84, 58, 75}, new int[]{0, 6, 23, -22},
            patch(RESON, KICK, "Felt Beater"), patch(RESON, SNARE, "Pressed Skin"), patch(RESON, HAT, "Pinch Hat"),
            patch(RESON, TOM, "Damped Head")),
        kit("Room Shells", "Long resonant shells and room tails", new int[]{89, 77, 55, 67}, new int[]{0, 8, 29, -25},
            patch(RESON, KICK, "Floor Cavity"), patch(RESON, SNARE, "Room Wire"), patch(RESON, HAT, "Loose Foil"),
            patch(RESON, CLAP, "Slap Room"))
            .send(MixEffects.REVERB, 0, 32, 15, 43),
        kit("Glass Grid", "Bright wavetable strikes with an echo accent", new int[]{93, 82, 56, 68}, new int[]{0, 5, 26, -28},
            patch(TABLE, KICK, "Sine Thump"), patch(TABLE, SNARE, "Dry Glass"), patch(TABLE, HAT, "Glass Fleck"),
            patch(TABLE, METAL, "Fractured Glass"))
            .send(MixEffects.DELAY, 0, 8, 0, 38),
        kit("Dust Waves", "Dark wavetable kit with a coarse clap", new int[]{90, 83, 58, 71}, new int[]{0, 0, 18, -19},
            patch(TABLE, KICK, "Hollow Kick"), patch(TABLE, SNARE, "Dust Snare"), patch(TABLE, HAT, "Hollow Air"),
            patch(TABLE, CLAP, "Palm Grain"))
            .send(MixEffects.DRUM_BUS, 20, 24, 12, 30),
        kit("Hybrid Club", "Mixed-engine kick, snare, hat and clap", new int[]{96, 82, 58, 69}, new int[]{0, 0, 26, -14},
            patch(FM, KICK, "Click Sub"), patch(RESON, SNARE, "Rim Wire"), patch(TABLE, HAT, "Sharp Fleck"),
            patch(FM, CLAP, "Bright Stack"))
            .send(MixEffects.REVERB, 0, 13, 0, 24)
            .send(MixEffects.DRUM_BUS, 23, 32, 0, 12),
        kit("Scrap Metal", "Hard, mixed-engine percussion and iron", new int[]{89, 81, 54, 64}, new int[]{0, 12, 28, -29},
            patch(RESON, KICK, "Short Port"), patch(TABLE, SNARE, "Form Snap"), patch(FM, HAT, "Grain Tick"),
            patch(RESON, PERC, "Iron Block"))
            .send(MixEffects.DELAY, 0, 12, 10, 33)
            .send(MixEffects.DRUM_BUS, 15, 42, 19, 45)
            .fold()
    };

    static final class Kit {
        final String name, description;
        private final Pattern sound;
        private final Patch[] patches;

        Kit(String name, String description, int[] levels, int[] pans, Patch[] patches) {
            this.name = name;
            this.description = description;
            this.patches = patches;
            sound = new Pattern();
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                Patch patch = patches[g];
                SoundPresets.apply(sound, g, patch.engine, patch.type, patch.preset);
                sound.setGroup(g, 1, levels[g]);
                sound.setPan(g, pans[g]);
            }
        }

        private Kit send(int bus, int a, int b, int x, int y) {
            int[] levels = {a, b, x, y};
            for (int g = 0; g < Pattern.GROUPS; ++g) sound.setSend(g, bus, levels[g]);
            return this;
        }

        private Kit fold() {
            sound.setEffect(MixEffects.BUS_CIRCUIT, MixEffects.FOLD);
            sound.setEffect(MixEffects.BUS_DRIVE, 67);
            sound.setEffect(MixEffects.BUS_SHAPE, 52);
            sound.setEffect(MixEffects.BUS_RETURN, 44);
            return this;
        }

        String details() {
            StringBuilder text = new StringBuilder(description);
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                Patch patch = patches[g];
                text.append("\n").append(Pattern.PADS[g]).append("  ").append(SoundPresets.ENGINES[patch.engine])
                    .append(" · ").append(patch.preset.name);
            }
            return text.toString();
        }

        String soundState() { return sound.kitSnapshot(); }

        ProjectLibrary.Kit snapshot() {
            return new ProjectLibrary.Kit("", name, soundState(), sound, new String[]{"", "", "", ""}, 0);
        }
    }

    private static final class Patch {
        final int engine, type;
        final SoundPresets.Preset preset;

        Patch(int engine, int type, SoundPresets.Preset preset) {
            this.engine = engine;
            this.type = type;
            this.preset = preset;
        }
    }

    static Kit[] catalog() { return KITS.clone(); }

    private static Kit kit(String name, String description, int[] levels, int[] pans, Patch... patches) {
        return new Kit(name, description, levels, pans, patches);
    }

    private static Patch patch(int engine, int type, String name) {
        for (SoundPresets.Preset preset : SoundPresets.options(engine, type))
            if (preset.name.equals(name)) return new Patch(engine, type, preset);
        throw new IllegalArgumentException("Missing factory kit preset " + name);
    }

    private FactoryKits() {}
}
