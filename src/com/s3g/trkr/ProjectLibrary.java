package com.s3g.trkr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProjectLibrary {
    static final int MAX_PATTERNS = 32, MAX_ROWS = 64, MAX_BARS = 16, MAX_REPEATS = 16;
    static final String SCHEMA = "s3g-trkr-project";
    static final int VERSION = 1;
    final ArrayList<Entry> patterns = new ArrayList<>();
    final ArrayList<Row> song = new ArrayList<>();
    String selected = "";
    boolean loop = true;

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
        final String pattern;
        final int bars, repeats;

        Row(String pattern, int bars, int repeats) {
            this.pattern = pattern;
            this.bars = bars;
            this.repeats = repeats;
        }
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
        for (int i = 0; i < patterns.size(); ++i) {
            if (include != null && !include[i]) continue;
            Entry entry = patterns.get(i);
            bank.put(new JSONObject().put("id", entry.id).put("name", entry.name).put("state", entry.pattern.snapshot()));
        }
        JSONObject result = new JSONObject().put("format", SCHEMA).put("version", VERSION).put("patterns", bank);
        if (includeSong) {
            JSONArray rows = new JSONArray();
            for (Row row : song)
                rows.put(new JSONObject().put("pattern", row.pattern).put("bars", row.bars).put("repeats", row.repeats));
            result.put("song", rows).put("loop", loop).put("selected", selected);
        }
        return result;
    }

    static ProjectLibrary decode(JSONObject root, Pattern template) throws IOException, JSONException {
        if (!SCHEMA.equals(root.getString("format")) || root.getInt("version") != VERSION)
            throw new IOException("Unsupported TRKR project format");
        ProjectLibrary library = new ProjectLibrary();
        JSONArray bank = root.getJSONArray("patterns");
        if (bank.length() > MAX_PATTERNS) throw new IOException("Too many patterns");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < bank.length(); ++i) {
            JSONObject entry = bank.getJSONObject(i);
            String id = entry.getString("id");
            if (id.isEmpty() || id.length() > 64 || !ids.add(id)) throw new IOException("Invalid pattern ID");
            library.patterns.add(new Entry(id, cleanName(entry.getString("name")),
                Pattern.fromSnapshot(template, entry.getString("state"))));
        }
        JSONArray rows = root.optJSONArray("song");
        if (rows != null) {
            if (rows.length() > MAX_ROWS) throw new IOException("Too many song rows");
            for (int i = 0; i < rows.length(); ++i) {
                JSONObject row = rows.getJSONObject(i);
                String id = row.getString("pattern");
                int bars = row.getInt("bars"), repeats = row.getInt("repeats");
                if (!ids.contains(id) || bars < 1 || bars > MAX_BARS || repeats < 1 || repeats > MAX_REPEATS)
                    throw new IOException("Invalid song row");
                library.song.add(new Row(id, bars, repeats));
            }
        }
        library.loop = root.optBoolean("loop", true);
        String selected = root.optString("selected", "");
        if (ids.contains(selected)) library.selected = selected;
        return library;
    }
}
