package com.s3g.trkr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProjectLibrary {
    static final int MAX_PATTERNS = 32, MAX_ROWS = 64, MAX_BARS = 16, MAX_REPEATS = 16, MAX_WARPS = 64;
    static final int STEPS_PER_BAR = 16, MAX_LOOP_STEP = Pattern.MAX_LOOP_STEPS;
    static final int MAX_KITS = 128;
    static final String SCHEMA = "s3g-trkr-project";
    static final int VERSION = 1;
    final ArrayList<Entry> patterns = new ArrayList<>();
    final ArrayList<Row> song = new ArrayList<>();
    final ArrayList<Warp> warps = new ArrayList<>();
    final ArrayList<Kit> kits = new ArrayList<>();
    String selected = "";
    boolean loop = true;
    SongWarps warpDraft = new SongWarps();
    String defaultWarp = SongWarps.OFF;

    static final class Entry {
        final String id;
        final String name, kit;
        final Pattern pattern;

        Entry(String id, String name, Pattern pattern) {
            this(id, name, pattern, "");
        }

        Entry(String id, String name, Pattern pattern, String kit) {
            this.id = id;
            this.name = name;
            this.pattern = pattern;
            this.kit = kit;
        }
    }

    static final class Kit {
        final String id, name, state;
        final Pattern sound;
        final String[] sources;
        final int cueMask;

        Kit(String id, String name, String state, Pattern template, String[] sources, int cueMask) {
            this(id, name, Pattern.fromKit(template, state), sources, cueMask);
        }

        private Kit(String id, String name, Pattern sound, String[] sources, int cueMask) {
            this(id, name, sound, sound.kitSnapshot(), sources, cueMask);
        }

        private Kit(String id, String name, Pattern sound, String state, String[] sources, int cueMask) {
            this.id = id;
            this.name = name;
            this.state = state;
            this.sound = sound;
            this.sources = sources.clone();
            this.cueMask = cueMask;
        }

        Kit withSources(String[] sources) { return new Kit(id, name, sound, state, sources, cueMask); }
        Kit identifiedAs(String id, String name) { return new Kit(id, name, sound, state, sources, cueMask); }

        boolean matches(String soundState, String[] files, int cues) {
            return cueMask == cues && state.equals(soundState) && Arrays.equals(sources, files);
        }
    }

    static final class Row {
        final String pattern, warp;
        final int bars, repeats, bpm, loopIn, loopOut;

        Row(String pattern, int bars, int repeats) {
            this(pattern, bars, repeats, 0, SongWarps.PATTERN);
        }

        Row(String pattern, int bars, int repeats, int bpm, String warp) {
            this(pattern, bars, repeats, bpm, warp, 0, 0);
        }

        Row(String pattern, int bars, int repeats, int bpm, String warp, int loopIn, int loopOut) {
            this.pattern = pattern;
            this.bars = bars;
            this.repeats = repeats;
            this.bpm = bpm;
            this.warp = warp;
            this.loopIn = loopIn;
            this.loopOut = loopOut;
        }

        boolean loops() { return loopIn > 0; }
        int loopStartTicks() { return loops() ? (loopIn - 1) * Pattern.PPQN / 4 : 0; }
        int loopTicks() { return loops() ? (loopOut - loopIn + 1) * Pattern.PPQN / 4 : 0; }
        Row withLoop(int in, int out) { return new Row(pattern, bars, repeats, bpm, warp, in, out); }
        Row withTempo(int value) { return new Row(pattern, bars, repeats, value, warp, loopIn, loopOut); }
        Row withWarp(String value) { return new Row(pattern, bars, repeats, bpm, value, loopIn, loopOut); }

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

    Kit kit(String id) {
        for (Kit kit : kits) if (kit.id.equals(id)) return kit;
        return null;
    }

    Kit captureKit(String name, Pattern pattern, String[] sources, int cues, boolean reuse) throws IOException {
        String state = pattern.kitSnapshot();
        if (reuse) {
            for (Kit candidate : kits) if (candidate.matches(state, sources, cues)) return candidate;
            if (cues == 0 && Arrays.stream(sources).allMatch(String::isEmpty)) {
                for (FactoryKits.Kit factory : FactoryKits.catalog()) {
                    if (!factory.soundState().equals(state)) continue;
                    name = factory.name;
                    break;
                }
            }
        }
        if (kits.size() >= MAX_KITS) throw new IOException("Kit library is full");
        String label = name.trim();
        if (label.isEmpty()) label = "Kit";
        Set<String> names = new HashSet<>();
        for (Kit kit : kits) names.add(kit.name.toLowerCase(java.util.Locale.ROOT));
        Kit kit = new Kit(UUID.randomUUID().toString(), distinctName(label, names), state, pattern, sources, cues);
        kits.add(kit);
        return kit;
    }

    String label(int index) {
        return String.format(java.util.Locale.ROOT, "P%02d  %s", index + 1, patterns.get(index).name);
    }

    Entry add(String name, Pattern p) {
        return add(name, p, "");
    }

    Entry add(String name, Pattern p, String kit) {
        Entry entry = new Entry(UUID.randomUUID().toString(), cleanName(name), new Pattern(p), kit);
        patterns.add(entry);
        return entry;
    }

    private static String cleanName(String name) {
        String label = name.trim();
        if (label.isEmpty()) return "Pattern";
        return label.substring(0, Math.min(label.length(), 36));
    }

    private static String distinctName(String base, Set<String> names) {
        String name = base.substring(0, Math.min(base.length(), 36));
        for (int n = 2; !names.add(name.toLowerCase(java.util.Locale.ROOT)); ++n) {
            String suffix = " (" + n + ")";
            name = base.substring(0, Math.min(base.length(), 36 - suffix.length())) + suffix;
        }
        return name;
    }

    JSONObject encode(boolean includeSong, boolean[] include) throws JSONException {
        return encode(includeSong, include, true, UnaryOperator.identity());
    }

    JSONObject encode(boolean includeSong, boolean[] include, boolean includeKits,
                      UnaryOperator<String> encodeSource) throws JSONException {
        JSONArray bank = new JSONArray();
        Set<String> usedWarps = new HashSet<>();
        Set<String> usedKits = new HashSet<>();
        for (int i = 0; i < patterns.size(); ++i) {
            if (include != null && !include[i]) continue;
            Entry entry = patterns.get(i);
            JSONObject saved = new JSONObject().put("id", entry.id).put("name", entry.name)
                .put("state", entry.pattern.snapshot()).put("warpRefs", encodeWarpRefs(entry.pattern))
                .put("warpBypass", entry.pattern.warpBypass);
            if (includeKits && !entry.kit.isEmpty()) {
                saved.put("kitRef", entry.kit);
                usedKits.add(entry.kit);
            }
            bank.put(saved);
            java.util.Collections.addAll(usedWarps, entry.pattern.warpRefs);
        }
        JSONObject result = new JSONObject().put("format", SCHEMA).put("version", VERSION).put("patterns", bank);
        if (includeKits) {
            JSONArray sounds = new JSONArray();
            for (Kit kit : kits) {
                if (!includeSong && !usedKits.contains(kit.id)) continue;
                JSONArray sources = new JSONArray();
                for (String uri : kit.sources) sources.put(encodeSource.apply(uri));
                sounds.put(new JSONObject().put("id", kit.id).put("name", kit.name).put("sound", kit.state)
                    .put("sources", sources).put("fileSlices", kit.cueMask));
            }
            if (sounds.length() > 0) result.put("kits", sounds);
        }
        JSONArray shapes = new JSONArray();
        for (Warp warp : warps)
            if (includeSong || usedWarps.contains(warp.id))
                shapes.put(new JSONObject().put("id", warp.id).put("name", warp.name).put("shape", warp.shape.encode()));
        if (includeSong || shapes.length() > 0) result.put("warps", shapes);
        if (includeSong) {
            JSONArray rows = new JSONArray();
            for (Row row : song) {
                JSONObject saved = new JSONObject().put("pattern", row.pattern).put("bars", row.bars)
                    .put("repeats", row.repeats).put("bpm", row.bpm).put("warp", row.warp);
                if (row.loops()) saved.put("loopIn", row.loopIn).put("loopOut", row.loopOut);
                rows.put(saved);
            }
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
            String name = distinctName(warp.name, names);
            importedIds.put(warp.id, id);
            additions.add(new Warp(id, name, warp.shape));
        }
        if (warps.size() + additions.size() > MAX_WARPS) throw new IOException("Warp Library is full");
        HashMap<String, String> importedKits = new HashMap<>();
        ArrayList<Kit> kitAdditions = new ArrayList<>();
        Set<String> kitNames = new HashSet<>();
        for (Kit kit : kits) kitNames.add(kit.name.toLowerCase(java.util.Locale.ROOT));
        for (Kit kit : source.kits) {
            Kit existing = kit(kit.id);
            if (existing != null && existing.matches(kit.state, kit.sources, kit.cueMask)) continue;
            String id = existing == null ? kit.id : UUID.randomUUID().toString();
            importedKits.put(kit.id, id);
            kitAdditions.add(kit.identifiedAs(id, distinctName(kit.name, kitNames)));
        }
        if (kits.size() + kitAdditions.size() > MAX_KITS) throw new IOException("Kit library is full");
        warps.addAll(additions);
        kits.addAll(kitAdditions);
        for (Entry entry : source.patterns) {
            Pattern pattern = add(entry.name, entry.pattern, importedKits.getOrDefault(entry.kit, entry.kit)).pattern;
            for (int i = 0; i < pattern.warpRefs.length; ++i)
                pattern.warpRefs[i] = importedIds.getOrDefault(pattern.warpRefs[i], pattern.warpRefs[i]);
        }
    }

    static ProjectLibrary decode(JSONObject root, Pattern template) throws IOException, JSONException {
        if (!SCHEMA.equals(root.getString("format")) || root.getInt("version") != VERSION)
            throw new IOException("Unsupported TRKR project format");
        ProjectLibrary library = new ProjectLibrary();
        JSONArray sounds = root.optJSONArray("kits");
        if (sounds != null) {
            if (sounds.length() > MAX_KITS) throw new IOException("Too many kits");
            for (int i = 0; i < sounds.length(); ++i) {
                JSONObject saved = sounds.getJSONObject(i);
                String id = saved.getString("id"), name = saved.getString("name").trim();
                int cues = saved.optInt("fileSlices", 0);
                JSONArray storedSources = saved.getJSONArray("sources");
                if (id.isEmpty() || id.length() > 64 || library.kit(id) != null || name.isEmpty() || name.length() > 36
                        || cues < 0 || cues >= (1 << Pattern.GROUPS) || storedSources.length() != Pattern.GROUPS)
                    throw new IOException("Invalid kit");
                String[] sources = new String[Pattern.GROUPS];
                for (int g = 0; g < sources.length; ++g) {
                    sources[g] = storedSources.getString(g);
                    if (sources[g].length() > 4096) throw new IOException("Invalid kit source");
                }
                library.kits.add(new Kit(id, name, saved.getString("sound"), template, sources, cues));
            }
        }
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
            String kit = entry.optString("kitRef", "");
            if (!kit.isEmpty() && library.kit(kit) == null) throw new IOException("Unknown pattern kit");
            library.patterns.add(new Entry(id, cleanName(entry.getString("name")), pattern, kit));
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
                int in = row.has("loopIn") ? row.getInt("loopIn") : 0;
                int out = row.has("loopOut") ? row.getInt("loopOut") : 0;
                if ((in == 0 && out != 0) || in < 0 || out < in || out > MAX_LOOP_STEP)
                    throw new IOException("Invalid song row loop");
                library.song.add(new Row(id, bars, repeats, bpm, warp, in, out));
            }
        }
        library.loop = root.optBoolean("loop", true);
        String selected = root.optString("selected", "");
        if (ids.contains(selected)) library.selected = selected;
        return library;
    }
}
