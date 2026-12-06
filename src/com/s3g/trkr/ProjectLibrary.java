package com.s3g.trkr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProjectLibrary {
    static final int MAX_PATTERNS = 32, MAX_ROWS = 64, MAX_BARS = 16, MAX_REPEATS = 16, MAX_WARPS = 64;
    static final String SCHEMA = "s3g-trkr-project";
    static final int VERSION = 1;
    final ArrayList<Entry> patterns = new ArrayList<>();
    final ArrayList<Row> song = new ArrayList<>();
    final ArrayList<Warp> warps = new ArrayList<>();
    String selected = "";
    boolean loop = true;
    SongWarps warpDraft = new SongWarps();
    String defaultWarp = SongWarps.OFF;

    static final class Entry {
        final String id;
        final String name;
        final Pattern pattern;

        Entry(String id, String name, Pattern pattern) {
            this.id = id;
            this.name = name;
            this.pattern = pattern;
        }
    }

    static final class Row {
        final String pattern, warp;
        final int bars, repeats, bpm;

        Row(String pattern, int bars, int repeats) {
            this(pattern, bars, repeats, 0, SongWarps.PATTERN);
        }

        Row(String pattern, int bars, int repeats, int bpm, String warp) {
            this.pattern = pattern;
            this.bars = bars;
            this.repeats = repeats;
            this.bpm = bpm;
            this.warp = warp;
        }

        int tempo(int projectBpm) { return bpm == 0 ? projectBpm : bpm; }
    }

    static final class Warp {
        final String id, name;
        final SongWarps shape;

        Warp(String id, String name, SongWarps shape) {
            this.id = id;
            this.name = name;
            this.shape = new SongWarps(shape);
        }
    }

    int warpIndex(String id) {
        for (int i = 0; i < warps.size(); ++i) if (warps.get(i).id.equals(id)) return i;
        return -1;
    }

    int index(String id) {
        for (int i = 0; i < patterns.size(); ++i) if (patterns.get(i).id.equals(id)) return i;
        return -1;
    }

    String label(int index) {
        return String.format(java.util.Locale.ROOT, "P%02d  %s", index + 1, patterns.get(index).name);
    }

    Entry add(String name, Pattern p) {
        Entry entry = new Entry(UUID.randomUUID().toString(), cleanName(name), new Pattern(p));
        patterns.add(entry);
        return entry;
    }

    private static String cleanName(String name) {
        String label = name.trim();
        if (label.isEmpty()) return "Pattern";
        return label.substring(0, Math.min(label.length(), 36));
    }

    JSONObject encode(boolean includeSong, boolean[] include) throws JSONException {
        JSONArray bank = new JSONArray();
        Set<String> usedWarps = new HashSet<>();
        for (int i = 0; i < patterns.size(); ++i) {
            if (include != null && !include[i]) continue;
            Entry entry = patterns.get(i);
            bank.put(new JSONObject().put("id", entry.id).put("name", entry.name)
                .put("state", entry.pattern.snapshot()).put("warpRefs", encodeWarpRefs(entry.pattern))
                .put("warpBypass", entry.pattern.warpBypass));
            java.util.Collections.addAll(usedWarps, entry.pattern.warpRefs);
        }
        JSONObject result = new JSONObject().put("format", SCHEMA).put("version", VERSION).put("patterns", bank);
        JSONArray shapes = new JSONArray();
        for (Warp warp : warps)
            if (includeSong || usedWarps.contains(warp.id))
                shapes.put(new JSONObject().put("id", warp.id).put("name", warp.name).put("shape", warp.shape.encode()));
        if (includeSong || shapes.length() > 0) result.put("warps", shapes);
        if (includeSong) {
            JSONArray rows = new JSONArray();
            for (Row row : song)
                rows.put(new JSONObject().put("pattern", row.pattern).put("bars", row.bars).put("repeats", row.repeats)
                    .put("bpm", row.bpm).put("warp", row.warp));
            result.put("song", rows).put("loop", loop).put("selected", selected)
                .put("defaultWarp", defaultWarp).put("warpDraft", warpDraft.encode());
        }
        return result;
    }

    static JSONArray encodeWarpRefs(Pattern pattern) {
        JSONArray refs = new JSONArray();
        for (String ref : pattern.warpRefs) refs.put(ref);
        return refs;
    }

    void readWarpRefs(JSONArray refs, Pattern pattern) throws IOException, JSONException {
        if (refs == null) return;
        if (refs.length() != pattern.warpRefs.length) throw new IOException("Invalid pattern warp list");
        for (int i = 0; i < refs.length(); ++i) {
            String ref = refs.getString(i);
            if (!ref.equals(SongWarps.OFF) && warpIndex(ref) < 0) throw new IOException("Unknown pattern warp");
            pattern.warpRefs[i] = ref;
        }
    }

    static int readWarpBypass(JSONObject metadata, String key) throws IOException, JSONException {
        int mask = metadata.has(key) ? metadata.getInt(key) : 0;
        if (mask < 0 || mask >= (1 << Pattern.GROUPS)) throw new IOException("Invalid head warp bypass");
        return mask;
    }

    void mergePatterns(ProjectLibrary source) throws IOException {
        if (patterns.size() + source.patterns.size() > MAX_PATTERNS) throw new IOException("Pattern bank is full");
        Set<String> used = new HashSet<>();
        for (Entry entry : source.patterns) java.util.Collections.addAll(used, entry.pattern.warpRefs);
        HashMap<String, String> importedIds = new HashMap<>();
        Set<String> names = new HashSet<>();
        for (Warp warp : warps) names.add(warp.name.toLowerCase(java.util.Locale.ROOT));
        ArrayList<Warp> additions = new ArrayList<>();
        for (Warp warp : source.warps) {
            if (!used.contains(warp.id)) continue;
            int existing = warpIndex(warp.id);
            if (existing >= 0 && warp.shape.sameShape(warps.get(existing).shape)) continue;
            String id = existing < 0 ? warp.id : UUID.randomUUID().toString();
            String name = warp.name;
            for (int n = 2; !names.add(name.toLowerCase(java.util.Locale.ROOT)); ++n) {
                String suffix = " (" + n + ")";
                name = warp.name.substring(0, Math.min(warp.name.length(), 36 - suffix.length())) + suffix;
            }
            importedIds.put(warp.id, id);
            additions.add(new Warp(id, name, warp.shape));
        }
        if (warps.size() + additions.size() > MAX_WARPS) throw new IOException("Warp Library is full");
        warps.addAll(additions);
        for (Entry entry : source.patterns) {
            Pattern pattern = add(entry.name, entry.pattern).pattern;
            for (int i = 0; i < pattern.warpRefs.length; ++i)
                pattern.warpRefs[i] = importedIds.getOrDefault(pattern.warpRefs[i], pattern.warpRefs[i]);
        }
    }

    static ProjectLibrary decode(JSONObject root, Pattern template) throws IOException, JSONException {
        if (!SCHEMA.equals(root.getString("format")) || root.getInt("version") != VERSION)
            throw new IOException("Unsupported TRKR project format");
        ProjectLibrary library = new ProjectLibrary();
        JSONArray bank = root.getJSONArray("patterns");
        if (bank.length() > MAX_PATTERNS) throw new IOException("Too many patterns");
        Set<String> ids = new HashSet<>();
        JSONArray shapes = root.optJSONArray("warps");
        if (shapes != null) {
            if (shapes.length() > MAX_WARPS) throw new IOException("Too many song warps");
            for (int i = 0; i < shapes.length(); ++i) {
                JSONObject saved = shapes.getJSONObject(i);
                String id = saved.getString("id"), name = saved.getString("name").trim();
                if (id.isEmpty() || id.length() > 64 || id.equals(SongWarps.OFF) || id.equals(SongWarps.GLOBAL)
                        || id.equals(SongWarps.PATTERN)
                        || library.warpIndex(id) >= 0 || name.isEmpty() || name.length() > 36)
                    throw new IOException("Invalid song warp");
                library.warps.add(new Warp(id, name, SongWarps.decode(saved.getJSONObject("shape"))));
            }
        }
        for (int i = 0; i < bank.length(); ++i) {
            JSONObject entry = bank.getJSONObject(i);
            String id = entry.getString("id");
            if (id.isEmpty() || id.length() > 64 || !ids.add(id)) throw new IOException("Invalid pattern ID");
            Pattern pattern = Pattern.fromSnapshot(template, entry.getString("state"));
            library.readWarpRefs(entry.optJSONArray("warpRefs"), pattern);
            pattern.warpBypass = readWarpBypass(entry, "warpBypass");
            library.patterns.add(new Entry(id, cleanName(entry.getString("name")), pattern));
        }
        library.defaultWarp = root.optString("defaultWarp", SongWarps.OFF);
        if (!library.defaultWarp.equals(SongWarps.OFF) && library.warpIndex(library.defaultWarp) < 0)
            throw new IOException("Unknown global song warp");
        if (root.has("warpDraft")) library.warpDraft = SongWarps.decode(root.getJSONObject("warpDraft"));
        JSONArray rows = root.optJSONArray("song");
        if (rows != null) {
            if (rows.length() > MAX_ROWS) throw new IOException("Too many song rows");
            for (int i = 0; i < rows.length(); ++i) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.getString("pattern");
                int bars = row.getInt("bars"), repeats = row.getInt("repeats");
                int bpm = row.has("bpm") ? row.getInt("bpm") : 0;
                String warp = row.optString("warp", SongWarps.GLOBAL);
                if (!ids.contains(id) || bars < 1 || bars > MAX_BARS || repeats < 1 || repeats > MAX_REPEATS)
                    throw new IOException("Invalid song row");
                if (bpm != 0 && (bpm < Pattern.MIN_BPM || bpm > Pattern.MAX_BPM)) throw new IOException("Invalid song BPM");
                if (!warp.equals(SongWarps.OFF) && !warp.equals(SongWarps.GLOBAL)
                        && !warp.equals(SongWarps.PATTERN) && library.warpIndex(warp) < 0)
                    throw new IOException("Unknown row warp");
                library.song.add(new Row(id, bars, repeats, bpm, warp));
            }
        }
        library.loop = root.optBoolean("loop", true);
        String selected = root.optString("selected", "");
        if (ids.contains(selected)) library.selected = selected;
        return library;
    }
}
