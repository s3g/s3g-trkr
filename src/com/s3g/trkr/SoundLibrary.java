package com.s3g.trkr;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

final class SoundLibrary {
    static final int NAME_LENGTH = 28;
    private final SharedPreferences store;
    private final HashMap<String, List<SoundPresets.Preset>> categories = new HashMap<>();

    SoundLibrary(SharedPreferences store) { this.store = store; }

    static final class Selection {
        final int type;
        final String name;
        Selection(int type, String name) { this.type = type; this.name = name; }
    }

    private static String key(int engine, int type) { return key(engine, type, SoundPresets.expandedSamplePreset(engine) ? 3 : 2); }

    private static String key(int engine, int type, int format) {
        return "preset.v" + format + "." + engine + "." + type;
    }

    static String cleanName(String name) { return name.replaceAll("[\\p{Cntrl}]", " ").trim(); }

    private List<SoundPresets.Preset> read(int engine, int type) {
        return categories.computeIfAbsent(key(engine, type), key -> {
            ArrayList<SoundPresets.Preset> result = new ArrayList<>();
            boolean current = store.contains(key);
            String versionTwo = key(engine, type, 2);
            boolean peak = current || store.contains(versionTwo);
            boolean legacySample = SoundPresets.expandedSamplePreset(engine) && !current;
            int patchWords = legacySample ? VoicePatch.WORDS + VoicePatch.SYNTH_WORDS + (peak ? 1 : 0)
                : SoundPresets.patchSize(engine) - (peak ? 0 : 1);
            String storedKey = current ? key : peak ? versionTwo : key(engine, type, 1);
            try {
                JSONArray rows = new JSONArray(store.getString(storedKey, "[]"));
                for (int i = 0; i < rows.length(); ++i) {
                    JSONArray row = rows.optJSONArray(i);
                    if (row == null || row.length() != 2 + patchWords && row.length() != 3 + patchWords) continue;
                    String name = cleanName(row.optString(0, ""));
                    if (name.isEmpty() || name.length() > NAME_LENGTH || reserved(name, engine, type)) continue;
                    int[] words = new int[legacySample ? patchWords : SoundPresets.patchSize(engine)];
                    for (int j = 0; j < patchWords; ++j) words[j] = row.optInt(j + 2, Integer.MIN_VALUE);
                    // Older rows use the category's original voicing.
                    int model = row.length() == 2 + patchWords ? SoundPresets.model(engine, type) : row.optInt(2 + patchWords, -1);
                    if (legacySample) words = SoundPresets.migrateSamplePreset(engine, words, peak);
                    SoundPresets.Preset preset = SoundPresets.userPreset(name, engine, type, row.optInt(1, -1), model, words);
                    if (preset != null) result.add(preset);
                }
            } catch (JSONException malformed) {
                android.util.Log.w("TRKR", "Could not read preset category " + key, malformed);
            }
            return result;
        });
    }

    static boolean reserved(String name, int engine, int type) {
        if (name.equalsIgnoreCase("Keep settings")) return true;
        for (SoundPresets.Preset preset : SoundPresets.options(engine, type))
            if (preset.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    boolean contains(String name, int engine, int type) {
        for (SoundPresets.Preset preset : read(engine, type))
            if (preset.name.equalsIgnoreCase(name)) return true;
        return false;
    }

    SoundPresets.Preset[] options(int engine, int type) {
        SoundPresets.Preset[] factory = SoundPresets.options(engine, type);
        List<SoundPresets.Preset> saved = read(engine, type);
        SoundPresets.Preset[] all = new SoundPresets.Preset[factory.length + saved.size()];
        System.arraycopy(factory, 0, all, 0, factory.length);
        for (int i = 0; i < saved.size(); ++i) all[factory.length + i] = saved.get(i);
        return all;
    }

    private SoundPresets.Preset userMatch(Pattern pattern, int head, int engine, int type) {
        for (SoundPresets.Preset preset : read(engine, type))
            if (preset.matches(pattern, head, engine, preset.voicing)) return preset;
        return null;
    }

    Selection active(Pattern pattern, int head, int engine, boolean fileCues) {
        int type = SoundPresets.type(pattern, head, engine, fileCues);
        SoundPresets.Preset preset = userMatch(pattern, head, engine, type);
        if (preset != null) return new Selection(type, preset.name);
        if (SoundPresets.hasDrumCategories(engine)) {
            int categories = SoundPresets.types(engine).length;
            for (int i = 0; i < categories; ++i) {
                if (i == type) continue;
                preset = userMatch(pattern, head, engine, i);
                if (preset != null) return new Selection(i, preset.name);
            }
            int firstFactory = engine == SoundPresets.NOISE_ENGINE ? 0 : VoicePatch.SYNTHS;
            for (int i = firstFactory; i < categories; ++i) {
                preset = SoundPresets.factoryMatch(pattern, head, engine, i);
                if (preset != null) return new Selection(i, preset.name);
            }
        }
        return new Selection(type, SoundPresets.name(pattern, head, engine, type));
    }

    void save(String name, Pattern pattern, int head, int engine, int type) {
        int count = SoundPresets.usesRegions(engine) && type == 0 ? pattern.group(head, 5) : 0;
        int model = pattern.group(head, 0);
        SoundPresets.Preset current = SoundPresets.userPreset(name, engine, type, count, model,
            SoundPresets.patchWords(pattern, head, engine, model, null));
        List<SoundPresets.Preset> saved = read(engine, type);
        saved.removeIf(preset -> preset.name.equalsIgnoreCase(name));
        saved.add(0, current);
        JSONArray rows = new JSONArray();
        for (SoundPresets.Preset preset : saved) {
            JSONArray row = new JSONArray().put(preset.name).put(preset.sliceCount);
            for (int word : SoundPresets.patchWords(pattern, head, engine, preset.voicing, preset)) row.put(word);
            if (preset.voicing != SoundPresets.model(engine, type)) row.put(preset.voicing);
            rows.put(row);
        }
        store.edit().putString(key(engine, type), rows.toString()).apply();
    }
}
