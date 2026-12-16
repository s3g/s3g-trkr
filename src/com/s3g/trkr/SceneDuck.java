package com.s3g.trkr;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.Arrays;

/** Shared dynamics for one scene. Audio reads an immutable snapshot at the block boundary. */
final class SceneDuck {
    final int[] words;

    SceneDuck() {
        words = Arrays.copyOfRange(MixEffects.DEFAULTS, MixEffects.DUCK_KEY, MixEffects.DUCK_ROUTE + 1);
    }

    private SceneDuck(int[] words) { this.words = words; }
    boolean global() { return words[0] != 0; }

    SceneDuck with(int field, int value) {
        int index = field == MixEffects.DUCK_SCOPE ? 0 : field - MixEffects.DUCK_KEY;
        int[] next = words.clone();
        next[index] = Math.max(MixEffects.MIN[field], Math.min(MixEffects.MAX[field], value));
        return new SceneDuck(next);
    }

    JSONArray encode() {
        JSONArray array = new JSONArray();
        for (int word : words) array.put(word);
        return array;
    }

    static SceneDuck read(JSONObject scene) throws JSONException {
        SceneDuck settings = new SceneDuck();
        if (!scene.has("priorityDuck")) return settings;
        JSONArray array = scene.getJSONArray("priorityDuck");
        if (array.length() != settings.words.length) throw new JSONException("Invalid Priority Duck settings");
        for (int i = 0; i < settings.words.length; ++i) {
            int field = i == 0 ? MixEffects.DUCK_SCOPE : MixEffects.DUCK_KEY + i;
            int value = array.getInt(i);
            if (value < MixEffects.MIN[field] || value > MixEffects.MAX[field]) throw new JSONException("Invalid Priority Duck value");
            settings.words[i] = value;
        }
        return settings;
    }

    static SceneDuck restore(SharedPreferences store) {
        try { return read(new JSONObject(store.getString("scene.priorityDuck", "{}"))); }
        catch (JSONException invalid) { return new SceneDuck(); }
    }

    void persist(SharedPreferences store) {
        try { store.edit().putString("scene.priorityDuck", new JSONObject().put("priorityDuck", encode()).toString()).apply(); }
        catch (JSONException invalid) { throw new IllegalStateException(invalid); }
    }
}
