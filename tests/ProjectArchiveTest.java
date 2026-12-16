package com.s3g.trkr;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONObject;

public final class ProjectArchiveTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void factoryKitsAndLegacyFx() throws Exception {
        java.util.HashSet<String> sounds = new java.util.HashSet<>();
        java.util.HashSet<Integer> engines = new java.util.HashSet<>();
        FactoryKits.Kit[] catalog = FactoryKits.catalog();
        check(catalog.length >= 8, "factory kit bank covers eight setups");
        Pattern working = new Pattern();
        ProjectLibrary library = new ProjectLibrary();
        for (FactoryKits.Kit factory : catalog) {
            ProjectLibrary.Kit kit = factory.snapshot();
            check(sounds.add(kit.state), "each kit has a distinct sound snapshot");
            for (int group = 0; group < Pattern.GROUPS; ++group) {
                check(kit.sound.group(group, 0) < VoicePatch.SYNTHS && kit.sound.group(group, 4) == 2
                    && kit.sources[group].isEmpty(), "factory kits use drum synthesis with no media references");
                engines.add(kit.sound.synth(group));
            }
            ProjectLibrary.Kit stored = library.captureKit("Test pattern kit", kit.sound, kit.sources, 0, true);
            check(stored.name.equals(factory.name) && stored.state.equals(kit.state), "saving factory sounds keeps the kit name");
        }
        check(engines.size() == 3, "factory bank uses FM, resonator and wavetable");
        working.setSend(1, MixEffects.DELAY, 83);
        working.setEffect(MixEffects.DELAY_FEEDBACK, 64);
        byte[] current = java.util.Base64.getDecoder().decode(working.snapshot());
        ByteBuffer legacy = ByteBuffer.allocate(current.length - (Pattern.WORDS - Pattern.MIX_FX) * 4);
        legacy.put(current, 0, Pattern.MIX_FX * 4);
        legacy.put(current, Pattern.WORDS * 4, current.length - Pattern.WORDS * 4);
        Pattern restored = Pattern.fromSnapshot(working, java.util.Base64.getEncoder().encodeToString(legacy.array()));
        check(restored.send(1, MixEffects.DELAY) == 0 && restored.effect(MixEffects.DELAY_FEEDBACK) == 32,
            "older patterns open dry even when the working kit has sends");
        working.setEffect(MixEffects.BUS_CIRCUIT, MixEffects.FOLD);
        working.setEffect(MixEffects.BUS_SHAPE, 86);
        working.setEffect(MixEffects.DUCK_KEY, 2);
        working.setEffect(MixEffects.DUCK_RELEASE, 460);
        Pattern advanced = Pattern.fromKit(working, working.kitSnapshot());
        check(advanced.effect(MixEffects.BUS_CIRCUIT) == MixEffects.FOLD && advanced.effect(MixEffects.BUS_SHAPE) == 86,
            "the distortion circuit and shape are part of a saved kit");
        check(advanced.effect(MixEffects.DUCK_KEY) == 2 && advanced.effect(MixEffects.DUCK_RELEASE) == 460,
            "priority key and timing survive saving a kit");
        byte[] busKit = java.util.Base64.getDecoder().decode(working.kitSnapshot());
        // Older kits ended with the mute word and did not contain envelope curves.
        int legacyKitBytes = busKit.length - (Pattern.WORDS - Pattern.ATTACK_CURVES) * Integer.BYTES;
        ByteBuffer oldBusKit = ByteBuffer.allocate(legacyKitBytes - (Pattern.TIMING_PATHS - Pattern.OLD_MIX_WORDS) * 4);
        oldBusKit.put(busKit, 0, oldBusKit.capacity() - 4).put(busKit, busKit.length - 4, 4);
        Pattern legacyBus = Pattern.fromKit(working, java.util.Base64.getEncoder().encodeToString(oldBusKit.array()));
        check(legacyBus.effect(MixEffects.BUS_CIRCUIT) == MixEffects.SOFT && legacyBus.send(1, MixEffects.DELAY) == 83,
            "existing effects kits keep their basic sound and send settings");
        ByteBuffer noDuck = ByteBuffer.allocate(legacyKitBytes - (Pattern.TIMING_PATHS - Pattern.OLD_BUS_WORDS) * 4);
        noDuck.put(busKit, 0, noDuck.capacity() - 4).put(busKit, busKit.length - 4, 4);
        Pattern beforeDuck = Pattern.fromKit(working, java.util.Base64.getEncoder().encodeToString(noDuck.array()));
        check(beforeDuck.effect(MixEffects.DUCK_KEY) == 0 && beforeDuck.effect(MixEffects.BUS_SHAPE) == 86
                && beforeDuck.send(1, MixEffects.DELAY) == 83,
            "previous kits retain distortion and sends with the sidechain disabled");
        byte[] presentKit = java.util.Base64.getDecoder().decode(working.kitSnapshot());
        ByteBuffer oldKit = ByteBuffer.allocate(legacyKitBytes - (Pattern.TIMING_PATHS - Pattern.MIX_FX) * 4);
        oldKit.put(presentKit, 0, oldKit.capacity() - 4).put(presentKit, presentKit.length - 4, 4);
        Pattern restoredKit = Pattern.fromKit(working, java.util.Base64.getEncoder().encodeToString(oldKit.array()));
        check(restoredKit.send(1, MixEffects.DELAY) == 0 && restoredKit.effect(MixEffects.DELAY_FEEDBACK) == 32,
            "older kit snapshots migrate to a dry mixer with usable return defaults");
    }

    public static void main(String[] args) throws Exception {
        factoryKitsAndLegacyFx();
        File cache = new File(args[0]);
        Pattern draft = new Pattern(GridMigrationTest.store(new HashMap<>()));
        draft.setTempo(138);
        draft.setGate(255, false);
        draft.toggleLock(0, 255);
        draft.set(3, 19, Burst.FIRST_FX + 3);
        draft.warpRefs[0] = "early";
        draft.warpRefs[2] = "late";
        draft.warpBypass = 1 << 1;
        ProjectLibrary bank = new ProjectLibrary();
        draft.setGroup(0, 1, 77);
        draft.setMutes(2);
        draft.setSend(2, MixEffects.REVERB, 57);
        draft.setEffect(MixEffects.BUS_ROOM, -36);
        ProjectLibrary.Kit pulse = bank.captureKit("Pulse kit", draft,
            new String[]{"content://example/pulse.wav", "", "", ""}, 1, true);
        String main = bank.add("Pulse α", draft, pulse.id).id;
        draft.setGate(255, true);
        draft.setGroup(0, 1, 24);
        draft.setMutes(0);
        String fill = bank.add("Fill", draft).id;
        SongWarps timing = new SongWarps();
        timing.set(0, SongWarps.SHAPE, 187);
        timing.setCycle(-4);
        bank.warps.add(new ProjectLibrary.Warp("early", "Early Rise", timing));
        bank.warps.add(new ProjectLibrary.Warp("late", "Late Rise", new SongWarps()));
        bank.warps.add(new ProjectLibrary.Warp("unused", "Unused", new SongWarps()));
        bank.defaultWarp = "early";
        bank.song.add(new ProjectLibrary.Row(main, 2, 3, 129, "early", 5, 9));
        bank.song.add(new ProjectLibrary.Row(fill, 1, 1));
        bank.selected = main;
        bank.loop = false;

        JSONObject pack = bank.encode(false, new boolean[]{true, false}, false, ref -> "").put("kind", "pack");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ProjectArchive.write(bytes, pack, false, g -> { throw new AssertionError("pattern-only pack read a WAV"); });
        ProjectArchive.Imported material = ProjectArchive.read(new ByteArrayInputStream(bytes.toByteArray()), cache);
        ProjectLibrary library = ProjectLibrary.decode(material.manifest, draft);
        check(library.patterns.size() == 1 && library.patterns.get(0).name.equals("Pulse α") && library.song.isEmpty(),
            "selected patterns round-trip without publishing a song arrangement");
        check(library.kits.isEmpty() && library.patterns.get(0).kit.isEmpty(), "patterns-only export skips kit references");
        check(!library.patterns.get(0).pattern.gate(255) && library.patterns.get(0).pattern.locked(0, 255),
            "a saved pattern is independent of later working edits");
        check(library.warps.size() == 2 && library.patterns.get(0).pattern.warpRefs[0].equals("early")
                && library.patterns.get(0).pattern.warpRefs[2].equals("late")
                && library.patterns.get(0).pattern.warpBypass == (1 << 1),
            "packs carry timing assignments, referenced warps and per-head bypass");
        ProjectLibrary destination = new ProjectLibrary();
        destination.warps.add(new ProjectLibrary.Warp("early", "Early Rise", new SongWarps()));
        destination.warps.add(new ProjectLibrary.Warp("late", "Late Rise", new SongWarps()));
        destination.mergePatterns(library);
        String imported = destination.patterns.get(0).pattern.warpRefs[0];
        check(!imported.equals("early") && destination.warps.get(destination.warpIndex(imported)).shape.sameShape(timing)
                && destination.warps.get(0).shape.cycle() == 4 && destination.warps.size() == 3
                && destination.patterns.get(0).pattern.warpRefs[2].equals("late"),
            "pack merges reuse identical warps and preserve both versions of conflicting warps");

        ByteBuffer pcm = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN);
        pcm.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(38)
            .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1)
            .putShort((short) 1).putInt(48000).putInt(96000).putShort((short) 2).putShort((short) 16)
            .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(2).putShort((short) 2560);
        ProjectLibrary local = ProjectLibrary.decode(bank.encode(true, null), draft);
        ProjectLibrary.Row section = local.song.get(0);
        check(section.loopIn == 5 && section.loopOut == 9 && section.loopStartTicks() == 96 && section.loopTicks() == 120
                && section.withTempo(165).loopIn == 5 && section.withWarp(SongWarps.OFF).loopOut == 9
                && !local.song.get(1).loops(), "row loops persist independently of BPM, warp and legacy rows");
        ProjectLibrary.Kit localKit = local.kit(local.patterns.get(0).kit);
        check(localKit.sound.level(0) == 77 && localKit.sound.mutedGroups() == 2
                && localKit.sources[0].equals("content://example/pulse.wav") && localKit.cueMask == 1
                && localKit.sound.send(2, MixEffects.REVERB) == 57 && localKit.sound.effect(MixEffects.BUS_ROOM) == -36,
            "local pattern remembers the immutable kit and its WAV references");
        Pattern recalled = new Pattern(draft);
        recalled.copyKit(localKit.sound);
        check(recalled.level(0) == 77 && recalled.gate(255) && recalled.tempo() == 138,
            "replacing a kit preserves the working grid and tempo");
        JSONObject backup = bank.encode(true, null, true, uri -> uri.isEmpty() ? "" : "@4")
            .put("kind", "song").put("kit", draft.snapshot()).put("kitSamples", 1)
            .put("draft", draft.snapshot()).put("draftWarpRefs", ProjectLibrary.encodeWarpRefs(draft))
            .put("draftWarpBypass", draft.warpBypass);
        bytes.reset();
        ProjectArchive.write(bytes, backup, true, g -> g == 2 || g == 4 ? new ByteArrayInputStream(pcm.array()) : null);
        ProjectArchive.Imported song = ProjectArchive.read(new ByteArrayInputStream(bytes.toByteArray()), cache);
        try {
            library = ProjectLibrary.decode(song.manifest, draft);
            check(!library.loop && library.song.size() == 2 && library.song.get(0).pattern.equals(main)
                && library.song.get(0).bars == 2 && library.song.get(0).repeats == 3,
                "song backup restores the arrangement through stable references");
            check(library.song.get(0).bpm == 129 && library.song.get(0).warp.equals("early")
                && library.defaultWarp.equals("early") && library.warps.get(0).name.equals("Early Rise")
                && library.warps.get(0).shape.cycle() == -4 && library.warps.get(0).shape.value(0, SongWarps.SHAPE) == 187,
                "song backup restores row tempos and named warps");
            check(library.song.get(1).tempo(138) == 138 && library.song.get(1).warp.equals(SongWarps.PATTERN),
                "new rows inherit the project tempo and their pattern's shared warp");
            Pattern working = Pattern.fromSnapshot(draft, song.manifest.getString("draft"));
            library.readWarpRefs(song.manifest.getJSONArray("draftWarpRefs"), working);
            working.warpBypass = ProjectLibrary.readWarpBypass(song.manifest, "draftWarpBypass");
            check(java.util.Arrays.equals(working.warpRefs, draft.warpRefs) && working.warpBypass == draft.warpBypass,
                "song backup restores working warp assignments and bypass");
            check(song.media[0] == null && Wav.read(new FileInputStream(song.media[2])).stereo[1] == 2560,
                "backed-up WAVs return to the correct kit slots");
            check(library.kit(library.patterns.get(0).kit).sources[0].equals("@4") && song.kitMedia.length == 1
                    && Wav.read(new FileInputStream(song.kitMedia[0])).stereo[0] == 2560,
                "song backup embeds kit WAVs without publishing private paths");
        } finally { song.discard(); }

        JSONObject legacy = bank.encode(true, null);
        legacy.remove("warps");
        legacy.remove("defaultWarp");
        legacy.remove("warpDraft");
        for (int i = 0; i < legacy.getJSONArray("patterns").length(); ++i) {
            JSONObject entry = legacy.getJSONArray("patterns").getJSONObject(i);
            entry.remove("warpRefs");
            entry.remove("warpBypass");
        }
        for (int i = 0; i < legacy.getJSONArray("song").length(); ++i) {
            legacy.getJSONArray("song").getJSONObject(i).remove("bpm");
            legacy.getJSONArray("song").getJSONObject(i).remove("warp");
        }
        ProjectLibrary old = ProjectLibrary.decode(legacy, draft);
        check(old.warps.isEmpty() && old.defaultWarp.equals(SongWarps.OFF) && old.patterns.get(0).pattern.warpBypass == 0
            && old.song.get(0).tempo(138) == 138 && old.song.get(0).warp.equals(SongWarps.GLOBAL),
            "older songs inherit the project tempo with straight song timing");

        backup.getJSONArray("song").getJSONObject(0).put("pattern", "missing");
        try {
            ProjectLibrary.decode(backup, draft);
            throw new AssertionError("missing reference accepted");
        } catch (java.io.IOException expected) {}
        bytes.reset();
        try (ZipOutputStream bad = new ZipOutputStream(bytes)) {
            bad.putNextEntry(new ZipEntry("../outside.wav"));
            bad.write(pcm.array());
        }
        try {
            ProjectArchive.read(new ByteArrayInputStream(bytes.toByteArray()), cache);
            throw new AssertionError("unexpected entry accepted");
        } catch (java.io.IOException expected) {}
        System.out.println("TRKR pack selection, WAV backup, stable song references and archive validation passed");
    }
}
