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
    private static final int MANIFEST_LIMIT = 3 * 1024 * 1024, WAV_LIMIT = 14 * 1024 * 1024;
    private static final String MANIFEST = "trkr.json";

    static final class Imported {
        final JSONObject manifest;
        final File[] media;

        Imported(JSONObject manifest, File[] media) {
            this.manifest = manifest;
            this.media = media;
        }

        void discard() {
            for (File wav : media) if (wav != null) wav.delete();
        }
    }

    interface OpenSample { InputStream open(int group) throws IOException; }

    static void write(OutputStream output, JSONObject manifest, boolean includeWavs, OpenSample source) throws IOException {
        if (output == null) throw new IOException("Cannot open destination");
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
            if (includeWavs) {
                for (int g = 0; g < Pattern.GROUPS; ++g) {
                    try (InputStream sample = source.open(g)) {
                        if (sample == null) continue;
                        zip.putNextEntry(new ZipEntry(wavName(g)));
                        copy(sample, zip, WAV_LIMIT);
                        zip.closeEntry();
                    }
                }
            }
        }
    }

    static Imported read(InputStream input, File cache) throws IOException, JSONException {
        if (input == null) throw new IOException("Cannot open archive");
        File[] media = new File[Pattern.GROUPS];
        boolean complete = false;
        JSONObject manifest = null;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null;) {
                if (MANIFEST.equals(entry.getName()) && manifest == null) {
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    copy(zip, text, MANIFEST_LIMIT);
                    manifest = new JSONObject(new String(text.toByteArray(), StandardCharsets.UTF_8));
                } else {
                    int group = -1;
                    for (int g = 0; g < media.length; ++g) if (wavName(g).equals(entry.getName())) group = g;
                    if (group < 0 || media[group] != null) throw new IOException("Unexpected archive entry");
                    media[group] = File.createTempFile("trkr-wav-", ".wav", cache);
                    try (OutputStream wav = new FileOutputStream(media[group])) { copy(zip, wav, WAV_LIMIT); }
                    Wav.read(new FileInputStream(media[group]));
                }
                zip.closeEntry();
            }
            if (manifest == null) throw new IOException("TRKR manifest is missing");
            complete = true;
            return new Imported(manifest, media);
        } finally {
            if (!complete) for (File wav : media) if (wav != null) wav.delete();
        }
    }

    private static String wavName(int group) { return "audio/" + (char) ('A' + group) + ".wav"; }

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
