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
        ProjectLibrary bank = new ProjectLibrary();
        String main = bank.add("Pulse α", draft).id;
        draft.setGate(255, true);
        String fill = bank.add("Fill", draft).id;
        bank.song.add(new ProjectLibrary.Row(main, 2, 3));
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

        ByteBuffer pcm = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN);
        pcm.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(38)
            .put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1)
            .putShort((short) 1).putInt(48000).putInt(96000).putShort((short) 2).putShort((short) 16)
            .put("data".getBytes(StandardCharsets.US_ASCII)).putInt(2).putShort((short) 2560);
        JSONObject backup = bank.encode(true, null).put("kind", "song").put("kit", draft.snapshot())
            .put("draft", draft.snapshot());
        bytes.reset();
        ProjectArchive.write(bytes, backup, true, g -> g == 2 ? new ByteArrayInputStream(pcm.array()) : null);
        ProjectArchive.Imported song = ProjectArchive.read(new ByteArrayInputStream(bytes.toByteArray()), cache);
        try {
            library = ProjectLibrary.decode(song.manifest, draft);
            check(!library.loop && library.song.size() == 2 && library.song.get(0).pattern.equals(main)
                && library.song.get(0).bars == 2 && library.song.get(0).repeats == 3,
                "song backup restores the arrangement through stable references");
            check(song.media[0] == null && Wav.read(new FileInputStream(song.media[2])).stereo[1] == 2560,
                "backed-up WAVs return to the correct kit slots");
        } finally { song.discard(); }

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
