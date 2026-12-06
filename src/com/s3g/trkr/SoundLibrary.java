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

    private static String key(int engine, int type) { return "preset.v1." + engine + "." + type; }

    static String cleanName(String name) { return name.replaceAll("[\\p{Cntrl}]", " ").trim(); }

    private List<SoundPresets.Preset> read(int engine, int type) {
        return categories.computeIfAbsent(key(engine, type), key -> {
            ArrayList<SoundPresets.Preset> result = new ArrayList<>();
            try {
                JSONArray rows = new JSONArray(store.getString(key, "[]"));
                for (int i = 0; i < rows.length(); ++i) {
                    JSONArray row = rows.optJSONArray(i);
                    if (row == null || row.length() != 2 + VoicePatch.WORDS + VoicePatch.SYNTH_WORDS) continue;
                    String name = cleanName(row.optString(0, ""));
                    if (name.isEmpty() || name.length() > NAME_LENGTH || reserved(name, engine, type)) continue;
                    int[] words = new int[VoicePatch.WORDS + VoicePatch.SYNTH_WORDS];
                    for (int j = 0; j < words.length; ++j) words[j] = row.optInt(j + 2, Integer.MIN_VALUE);
                    SoundPresets.Preset preset = SoundPresets.userPreset(name, engine, type, row.optInt(1, -1), words);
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

    String name(Pattern pattern, int head, int engine, int type) {
        for (SoundPresets.Preset preset : read(engine, type))
            if (preset.matches(pattern, head, engine, SoundPresets.model(engine, type))) return preset.name;
        return SoundPresets.name(pattern, head, engine, type);
    }

    void save(String name, Pattern pattern, int head, int engine, int type) {
        int count = engine == SoundPresets.SLICE && type == 0 ? pattern.group(head, 5) : 0;
        SoundPresets.Preset current = SoundPresets.userPreset(name, engine, type, count,
            SoundPresets.voiceValues(pattern, head, engine, type, null));
        List<SoundPresets.Preset> saved = read(engine, type);
        saved.removeIf(preset -> preset.name.equalsIgnoreCase(name));
        saved.add(0, current);
        JSONArray rows = new JSONArray();
        for (SoundPresets.Preset preset : saved) {
            JSONArray row = new JSONArray().put(preset.name).put(preset.sliceCount);
            for (int word : SoundPresets.voiceValues(pattern, head, engine, type, preset)) row.put(word);
            rows.put(row);
        }
        store.edit().putString(key(engine, type), rows.toString()).apply();
    }
}
