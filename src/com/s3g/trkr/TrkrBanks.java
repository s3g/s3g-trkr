package com.s3g.trkr;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.AtomicFile;
import android.util.JsonReader;
import java.io.InputStreamReader;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;

final class TrkrBanks {
    enum Mode {
        PERC("PERC"), SAMPLE("SAMPLE"), SYNTH("SYNTH"), MIDI_CC("MIDI CC");

        final String label;
        Mode(String label) { this.label = label; }

        boolean offers(int engine) {
            if (engine < 0 || engine >= SoundPresets.ENGINES.length) return false;
            switch (this) {
                case PERC: return engine == MembraneKickPatch.ID || engine == MediumPatch.ID || SoundPresets.isDrumEngine(engine) || engine == SoundPresets.NOISE_ENGINE
                    || engine == SoundPresets.NOISE_FULL_ENGINE;
                case SAMPLE: return SoundPresets.usesSample(engine);
                case SYNTH: return engine == ScannedPatch.ID || SoundPresets.isFullEngine(engine) || engine == SoundPresets.NOISE_FULL_ENGINE
                    || engine == SoundPresets.LOWFORM_ENGINE;
                default: return false;
            }
        }

        boolean melodicPresets(int engine) {
            return this == SYNTH && offers(engine);
        }

        String[] presetCategories(int engine) {
            return melodicPresets(engine) ? SynthPresets.CATEGORIES : SoundPresets.types(engine);
        }

        boolean accepts(Pattern pattern) {
            if (this == MIDI_CC) return true;
            for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                if (!offers(SoundPresets.engine(pattern, lane))) return false;
                if (pattern.collisionEnabled(lane) && !offers(collisionEngine(pattern, lane))) return false;
            }
            return true;
        }

        private static int collisionEngine(Pattern pattern, int lane) {
            return SoundPresets.engine(pattern.collisionModel(lane), pattern.collisionSynth(lane));
        }

        int defaultSynth() { return this == SYNTH ? VoicePatch.FULL_FM : VoicePatch.FM; }

        boolean fit(Pattern pattern) {
            if (this == MIDI_CC) return false;
            boolean changed = false;
            for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                int model = this == SAMPLE ? SoundPresets.SAMPLE_MODEL : lane;
                if (!offers(SoundPresets.engine(pattern, lane))) {
                    pattern.setGroup(lane, 0, model);
                    pattern.setSynth(lane, defaultSynth());
                    pattern.setGroup(lane, 4, this == SYNTH ? 0 : 2);
                    changed = true;
                }
                changed |= fitCollision(pattern, lane);
            }
            return changed;
        }

        boolean fitCollision(Pattern pattern, int lane) {
            if (offers(collisionEngine(pattern, lane)) || this == MIDI_CC) return false;
            pattern.setCollisionEngine(lane, this == SAMPLE ? SoundPresets.SAMPLE_MODEL : lane, defaultSynth());
            if (this == SYNTH) pattern.setCollisionMode(lane, 0);
            return true;
        }
    }

    static final int COUNT = TrkrAudio.BANK_COUNT;
    private static final int SCENE_VERSION = 1;
    private static final int SCENE_BYTES = 8 * 1024 * 1024;
    private static final String SCENE_SUFFIX = ".scene.json";

    final Slot[] slots = new Slot[COUNT];
    private final SharedPreferences settings;
    private final File sceneFolder;
    private final ConcurrentHashMap<String, String> sceneNames = new ConcurrentHashMap<>();
    int selected;

    static final class Slot {
        final int index;
        final SharedPreferences store;
        Pattern pattern;
        Mode mode;
        boolean configured, running, highResolution, glide, muted;
        int lanes, level;
        final int[] controllers = new int[Pattern.GROUPS];

        Slot(int index, SharedPreferences store) {
            this.index = index;
            this.store = store;
            configured = store.getBoolean("bank.configured", index == 0);
            mode = Mode.values()[Math.max(0, Math.min(Mode.values().length - 1, store.getInt("bank.mode", 0)))];
            running = store.getBoolean("bank.run", true);
            lanes = store.getInt("bank.lanes", TrkrAudio.ALL_LANES) & TrkrAudio.ALL_LANES;
            highResolution = store.getBoolean("bank.paired", false);
            glide = store.getBoolean("bank.glide", false);
            muted = store.getBoolean("bank.mute", false);
            level = Math.max(0, Math.min(100, store.getInt("bank.level", 100)));
            for (int g = 0; g < controllers.length; ++g) controllers[g] = store.getInt("bank.cc." + g, 16 + g);
            if (!validControllers(controllers, highResolution))
                for (int g = 0; g < controllers.length; ++g) controllers[g] = 16 + g;
            if (configured) pattern = new Pattern(store);
        }

        TrkrAudio.BankControls controls() {
            return new TrkrAudio.BankControls(mode == Mode.MIDI_CC ? index * 2 : -1,
                controllers, highResolution, glide, lanes, configured && running, muted ? 0 : level, mode == Mode.SYNTH);
        }

        void saveControls() {
            SharedPreferences.Editor edit = store.edit().putBoolean("bank.configured", configured)
                .putInt("bank.mode", mode.ordinal()).putBoolean("bank.run", running)
                .putInt("bank.lanes", lanes).putBoolean("bank.paired", highResolution).putBoolean("bank.glide", glide)
                .putInt("bank.level", level).putBoolean("bank.mute", muted);
            for (int g = 0; g < controllers.length; ++g) edit.putInt("bank.cc." + g, controllers[g]);
            edit.apply();
        }

        void configure(Mode next, int tempo) {
            if (!configured) {
                pattern = new Pattern();
                pattern.setTempo(tempo);
                for (int g = 0; g < Pattern.GROUPS; ++g) pattern.setGroup(g, 3, index * 2);
                for (int p = 0; p < Pattern.PLANES; ++p)
                    for (int g = 0; g < Pattern.GROUPS; ++g) pattern.values[pattern.head(p, g)] = 0;
                next.fit(pattern);
                if (next == Mode.MIDI_CC)
                    for (int c = 0; c < Pattern.CELLS; ++c) {
                        pattern.set(0, c, 64);
                        pattern.set(1, c, 0);
                        pattern.set(2, c, 100);
                    }
                configured = true;
                pattern.save(store);
            }
            mode = next;
            saveControls();
        }
    }


    TrkrBanks(Context context, SharedPreferences legacy) {
        settings = context.getSharedPreferences("trkr-banks", Context.MODE_PRIVATE);
        sceneFolder = new File(context.getFilesDir(), "Scenes");
        for (int i = 0; i < COUNT; ++i) slots[i] = new Slot(i, i == 0 ? legacy
            : context.getSharedPreferences("trkr-bank-" + letter(i), Context.MODE_PRIVATE));
        selected = Math.max(0, Math.min(COUNT - 1, settings.getInt("selected", 0)));
        if (!slots[selected].configured) selected = 0;
    }

    int tempo() { return settings.getInt("tempo", slots[0].pattern.tempo()); }

    void setTempo(int bpm) { settings.edit().putInt("tempo", bpm).apply(); }

    void select(int index) {
        selected = index;
        settings.edit().putInt("selected", index).apply();
    }

    static String letter(int index) { return Character.toString((char) ('A' + index)); }

    static boolean validControllers(int[] numbers, boolean highResolution) {
        boolean[] used = new boolean[120];
        for (int cc : numbers) {
            if (cc == -1) continue;
            if (cc < 0 || cc >= (highResolution ? 32 : 120) || used[cc]) return false;
            used[cc] = true;
        }
        return true;
    }

    private static String shortName(File file) {
        return file.getName().substring(0, file.getName().length() - SCENE_SUFFIX.length());
    }

    File[] scenes() {
        File[] files = sceneFolder.listFiles(file -> file.isFile() && file.getName().endsWith(SCENE_SUFFIX));
        if (files == null) return new File[0];
        for (File file : files) sceneNames.computeIfAbsent(file.getName(), key -> readSceneName(file));
        Arrays.sort(files, Comparator.comparing(this::sceneName, String.CASE_INSENSITIVE_ORDER));
        return files;
    }

    String sceneName(File file) { return sceneNames.getOrDefault(file.getName(), shortName(file)); }

    File sceneFile(String id) {
        if (!id.endsWith(SCENE_SUFFIX) || !new File(id).getName().equals(id)) return null;
        return new File(sceneFolder, id);
    }

    String stepName(String file, String fallback) { return sceneNames.getOrDefault(file, fallback); }

    private static String readSceneName(File file) {
        // Named scenes put their display name first so listing does not decode the eight bank snapshots.
        try (JsonReader reader = new JsonReader(new InputStreamReader(new AtomicFile(file).openRead(), StandardCharsets.UTF_8))) {
            reader.beginObject();
            if (reader.hasNext() && reader.nextName().equals("name")) return reader.nextString();
        } catch (IOException | IllegalStateException ignored) {
            // Legacy or unreadable scenes can still be identified and managed by their filename.
        }
        return shortName(file);
    }


    JSONObject snapshot() throws JSONException {
        JSONArray banks = new JSONArray();
        for (Slot slot : slots) {
            if (!slot.configured) { banks.put(JSONObject.NULL); continue; }
            JSONObject bank = new JSONObject().put("mode", slot.mode.name()).put("pattern", slot.pattern.snapshot())
                .put("mutes", slot.pattern.mutedGroups()).put("bypass", slot.pattern.warpBypass)
                .put("warps", ProjectLibrary.encodeWarpRefs(slot.pattern)).put("running", slot.running)
                .put("lanes", slot.lanes).put("paired", slot.highResolution).put("glide", slot.glide)
                .put("level", slot.level).put("muted", slot.muted);
            JSONArray numbers = new JSONArray(), wavs = new JSONArray(), cues = new JSONArray();
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                numbers.put(slot.controllers[g]);
                wavs.put(slot.store.getString("wav." + g, ""));
                cues.put(slot.store.getBoolean("wav.cues." + g, false));
            }
            banks.put(bank.put("controllers", numbers).put("wavs", wavs).put("cues", cues));
        }
        return new JSONObject().put("version", SCENE_VERSION).put("bank", selected).put("tempo", tempo()).put("banks", banks);
    }

    static Pattern readBankPattern(JSONObject bank, int index) throws IOException, JSONException {
        try {
            return Pattern.fromSnapshot(new Pattern(), bank.getString("pattern"));
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Bank " + letter(index) + ": " + invalid.getMessage(), invalid);
        }
    }

    private static void checkScenePatterns(JSONObject snapshot) throws IOException {
        try {
            SceneDuck.read(snapshot);
            JSONArray banks = snapshot.getJSONArray("banks");
            if (banks.length() != COUNT || snapshot.getInt("version") != SCENE_VERSION)
                throw new IOException("Unsupported scene");
            for (int i = 0; i < COUNT; ++i)
                if (!banks.isNull(i)) readBankPattern(banks.getJSONObject(i), i);
        } catch (JSONException invalid) {
            throw new IOException("Incomplete scene", invalid);
        }
    }

    File saveScene(String name, JSONObject snapshot) throws IOException {
        checkScenePatterns(snapshot);
        if (!sceneFolder.isDirectory() && !sceneFolder.mkdirs()) throw new IOException("Could not create Scenes");
        String clean = name.trim().replaceAll("[^\\p{L}\\p{N} _.-]", "_");
        clean = clean.replaceFirst("^\\.+", "").trim();
        if (clean.isEmpty()) clean = "Scene";
        if (clean.length() > 48) clean = clean.substring(0, 48);
        File[] existing = scenes();
        String label = clean;
        for (int copy = 2; nameTaken(existing, label, null); ++copy) label = clean + " " + copy;
        File file = new File(sceneFolder, UUID.randomUUID() + SCENE_SUFFIX);
        writeNamedScene(file, label, snapshot);
        return file;
    }

    private boolean nameTaken(File[] existing, String name, File except) {
        for (File file : existing) if (!file.equals(except) && sceneName(file).equalsIgnoreCase(name)) return true;
        return false;
    }

    private void requireLibraryScene(File file) throws IOException {
        if (!sceneFolder.getCanonicalFile().equals(file.getCanonicalFile().getParentFile())
                || !file.getName().endsWith(SCENE_SUFFIX) || !file.isFile())
            throw new IOException("Scene is no longer in the library");
    }

    void updateScene(File file, JSONObject snapshot) throws IOException {
        requireLibraryScene(file);
        checkScenePatterns(snapshot);
        writeNamedScene(file, sceneNames.computeIfAbsent(file.getName(), key -> readSceneName(file)), snapshot);
    }

    void renameScene(File file, String requested) throws IOException {
        requireLibraryScene(file);
        String name = requested.trim();
        if (name.isEmpty() || name.length() > 48 || name.chars().anyMatch(Character::isISOControl))
            throw new IOException("Enter a scene name of 1–48 characters");
        if (nameTaken(scenes(), name, file)) throw new IOException("A scene already has that name");
        if (sceneName(file).equals(name)) return;
        try {
            writeNamedScene(file, name, readScene(file));
        } catch (JSONException error) {
            throw new IOException("Could not read the saved scene", error);
        }
    }

    void deleteScene(File file) throws IOException {
        requireLibraryScene(file);
        new AtomicFile(file).delete();
        if (file.exists() || new File(file + ".bak").exists() || new File(file + ".new").exists())
            throw new IOException("Could not delete " + sceneName(file));
        sceneNames.remove(file.getName());
    }

    private void writeNamedScene(File file, String name, JSONObject snapshot) throws IOException {
        try {
            JSONObject named = new JSONObject().put("name", name);
            java.util.Iterator<String> keys = snapshot.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (!key.equals("name")) named.put(key, snapshot.get(key));
            }
            writeScene(file, named);
            sceneNames.put(file.getName(), name);
        } catch (JSONException error) {
            throw new IOException("Could not write scene", error);
        }
    }

    private static void writeScene(File file, JSONObject snapshot) throws IOException {
        byte[] encoded = snapshot.toString().getBytes(StandardCharsets.UTF_8);
        if (encoded.length > SCENE_BYTES) throw new IOException("Scene is too large");
        AtomicFile destination = new AtomicFile(file);
        FileOutputStream stream = destination.startWrite();
        try {
            stream.write(encoded);
            destination.finishWrite(stream);
        } catch (IOException failure) {
            destination.failWrite(stream);
            throw failure;
        }
    }

    JSONObject readScene(File file) throws IOException, JSONException {
        if (file.length() > SCENE_BYTES) throw new IOException("Scene is too large");
        JSONObject scene = new JSONObject(new String(new AtomicFile(file).readFully(), StandardCharsets.UTF_8));
        if (scene.getInt("version") != SCENE_VERSION || scene.getJSONArray("banks").length() != COUNT)
            throw new IOException("Unsupported scene");
        return scene;
    }
}
