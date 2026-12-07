package com.s3g.trkr;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import org.json.JSONException;
import org.json.JSONObject;

final class ProjectArchive {
    private static final int MANIFEST_LIMIT = 3 * 1024 * 1024;
    private static final String MANIFEST = "trkr.json";

    static final class Imported {
        final JSONObject manifest;
        final File[] media;
        final File[] kitMedia;

        Imported(JSONObject manifest, File[] media, File[] kitMedia) {
            this.manifest = manifest;
            this.media = media;
            this.kitMedia = kitMedia;
        }

        void discard() {
            for (File wav : media) if (wav != null) wav.delete();
            for (File wav : kitMedia) if (wav != null) wav.delete();
        }
    }

    interface OpenSample { InputStream open(int group) throws IOException; }

    static void write(OutputStream output, JSONObject manifest, boolean includeWavs, OpenSample source) throws IOException {
        if (output == null) throw new IOException("Cannot open destination");
        int extra = extraSamples(manifest);
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            if (includeWavs) {
                for (int slot = 0; slot < Pattern.GROUPS + extra; ++slot) {
                    try (InputStream sample = source.open(slot)) {
                        if (sample == null) continue;
                        zip.putNextEntry(new ZipEntry(wavName(slot)));
                        copy(sample, zip, Wav.MAX_FILE_BYTES);
                        zip.closeEntry();
                    }
                }
            }
        }
    }

    static Imported read(InputStream input, File cache) throws IOException, JSONException {
        if (input == null) throw new IOException("Cannot open archive");
        File[] media = new File[Pattern.GROUPS], kitMedia = new File[0];
        boolean complete = false;
        JSONObject manifest = null;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                if (MANIFEST.equals(entry.getName()) && manifest == null) {
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    copy(zip, text, MANIFEST_LIMIT);
                    manifest = new JSONObject(new String(text.toByteArray(), StandardCharsets.UTF_8));
                    kitMedia = new File[extraSamples(manifest)];
                } else {
                    int group = -1;
                    for (int g = 0; g < media.length; ++g) if (wavName(g).equals(entry.getName())) group = g;
                    File[] slots = media;
                    if (group < 0) {
                        slots = kitMedia;
                        for (int g = 0; g < slots.length; ++g)
                            if (wavName(Pattern.GROUPS + g).equals(entry.getName())) { group = g; break; }
                    }
                    if (group < 0 || slots[group] != null) throw new IOException("Unexpected archive entry");
                    slots[group] = File.createTempFile("trkr-wav-", ".wav", cache);
                    try (OutputStream wav = new FileOutputStream(slots[group])) { copy(zip, wav, Wav.MAX_FILE_BYTES); }
                    Wav.read(new FileInputStream(slots[group]));
                }
                zip.closeEntry();
            }
            if (manifest == null) throw new IOException("TRKR manifest is missing");
            complete = true;
            return new Imported(manifest, media, kitMedia);
        } finally {
            if (!complete) {
                for (File wav : media) if (wav != null) wav.delete();
                for (File wav : kitMedia) if (wav != null) wav.delete();
            }
        }
    }

    private static int extraSamples(JSONObject manifest) throws IOException {
        int count = manifest.optInt("kitSamples", 0);
        if (count < 0 || count > ProjectLibrary.MAX_KITS * Pattern.GROUPS) throw new IOException("Too many kit WAVs");
        return count;
    }

    private static String wavName(int slot) {
        return slot < Pattern.GROUPS ? "audio/" + (char) ('A' + slot) + ".wav"
            : "audio/k" + (slot - Pattern.GROUPS + 1) + ".wav";
    }

    private static void copy(InputStream in, OutputStream out, int limit) throws IOException {
        byte[] buffer = new byte[16384];
        int total = 0;
        for (int read; (read = in.read(buffer)) != -1;) {
            total += read;
            if (total > limit) throw new IOException("Archive entry is too large");
            out.write(buffer, 0, read);
        }
    }

    private ProjectArchive() {}
}
