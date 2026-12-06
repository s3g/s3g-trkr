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

    public static void main(String[] args) throws Exception {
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
        String main = bank.add("Pulse α", draft).id;
        draft.setGate(255, true);
        String fill = bank.add("Fill", draft).id;
        SongWarps timing = new SongWarps();
        timing.set(0, SongWarps.SHAPE, 187);
        timing.setCycle(-4);
        bank.warps.add(new ProjectLibrary.Warp("early", "Early Rise", timing));
        bank.warps.add(new ProjectLibrary.Warp("late", "Late Rise", new SongWarps()));
        bank.warps.add(new ProjectLibrary.Warp("unused", "Unused", new SongWarps()));
        bank.defaultWarp = "early";
        bank.song.add(new ProjectLibrary.Row(main, 2, 3, 129, "early"));
        bank.song.add(new ProjectLibrary.Row(fill, 1, 1));
        bank.selected = main;
        bank.loop = false;

        JSONObject pack = bank.encode(false, new boolean[]{true, false}).put("kind", "pack");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ProjectArchive.write(bytes, pack, false, g -> { throw new AssertionError("pattern-only pack read a WAV"); });
        ProjectArchive.Imported material = ProjectArchive.read(new ByteArrayInputStream(bytes.toByteArray()), cache);
        ProjectLibrary library = ProjectLibrary.decode(material.manifest, draft);
        check(library.patterns.size() == 1 && library.patterns.get(0).name.equals("Pulse α") && library.song.isEmpty(),
            "selected patterns round-trip without publishing a song arrangement");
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
        JSONObject backup = bank.encode(true, null).put("kind", "song").put("kit", draft.snapshot())
            .put("draft", draft.snapshot()).put("draftWarpRefs", ProjectLibrary.encodeWarpRefs(draft))
            .put("draftWarpBypass", draft.warpBypass);
        bytes.reset();
        ProjectArchive.write(bytes, backup, true, g -> g == 2 ? new ByteArrayInputStream(pcm.array()) : null);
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
