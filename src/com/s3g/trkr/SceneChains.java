package com.s3g.trkr;

import android.content.SharedPreferences;
import android.widget.EditText;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class SceneChains {
    static final int MAX_STEPS = 128, MAX_QUARTERS = 512, MAX_REPEATS = 64;
    private static final String KEY = "scene-chains.v1";
    static final int VISIBLE_ROWS = 3;

    static final class Step {
        final String file, label;
        final int quarters, repeats;

        Step(String file, String label, int quarters, int repeats) {
            this.file = file;
            this.label = label;
            this.quarters = Math.max(1, Math.min(MAX_QUARTERS, quarters));
            this.repeats = file.isEmpty() ? 0 : Math.max(0, Math.min(MAX_REPEATS, repeats));
        }

        long duration(int phraseTicks) {
            if (repeats == 0) return quarters * (TrkrAudio.CHAIN_BEAT / 4);
            return phraseTicks * (long) repeats * TrkrAudio.CHAIN_BEAT / Pattern.PPQN;
        }

        String durationLabel() {
            if (repeats > 0) return "PHRASE ×" + repeats;
            return (quarters < 4 ? "" : Integer.toString(quarters / 4))
                + new String[]{"", "¼", "½", "¾"}[quarters % 4] + (quarters == 4 ? " BEAT" : " BEATS");
        }
    }

    private static final class Chain {
        String name;
        final ArrayList<Step> steps = new ArrayList<>();
        boolean loop;
        Chain(String name) { this.name = name; }
    }

    private final TrkrActivity owner;
    private final SharedPreferences store;
    private final ArrayList<Chain> library = new ArrayList<>();
    private int selection = -1, generation, remaining;
    private Chain draft;
    private List<Step> playing = Collections.emptyList();
    private Chain playingChain;
    private boolean playingLoop, preparing;
    private long unitStart, end;
    private final java.text.DecimalFormat beats = new java.text.DecimalFormat("0.##",
        java.text.DecimalFormatSymbols.getInstance(java.util.Locale.ROOT));
    int row = -1, cursor, scroll;

    SceneChains(TrkrActivity owner, SharedPreferences store) {
        this.owner = owner;
        this.store = store;
        try {
            JSONObject doc = new JSONObject(store.getString(KEY, "{}"));
            JSONArray chains = doc.optJSONArray("chains");
            if (chains != null) for (int i = 0; i < chains.length(); ++i) {
                JSONObject saved = chains.getJSONObject(i);
                Chain chain = new Chain(saved.getString("name"));
                chain.loop = saved.optBoolean("loop");
                JSONArray rows = saved.getJSONArray("steps");
                for (int j = 0; j < Math.min(rows.length(), MAX_STEPS); ++j) {
                    JSONArray values = rows.getJSONArray(j);
                    chain.steps.add(new Step(values.getString(0), values.getString(1), values.getInt(2), values.getInt(3)));
                }
                library.add(chain);
            }
            if (!library.isEmpty()) selection = Math.max(0, Math.min(library.size() - 1, doc.optInt("selected")));
        } catch (JSONException error) {
            library.clear();
            owner.toast("Could not read scene chains");
        }
        draft = selection < 0 ? new Chain("Chain 1") : copy(library.get(selection));
    }

    private static Chain copy(Chain original) {
        Chain copy = new Chain(original.name);
        copy.loop = original.loop;
        copy.steps.addAll(original.steps);
        return copy;
    }

    private Chain current() { return draft; }
    int chainCount() { return library.size(); }
    String chainName(int index) { return library.get(index).name; }
    String currentStep(int index) { return library.get(index).steps.size() + " STEPS"; }
    boolean saved() { return selection >= 0; }

    void newChain() {
        selection = -1;
        draft = new Chain("Chain " + (library.size() + 1));
        draft.loop = true;
        move(0);
    }

    void openChain(int index, boolean launch) {
        if (index < 0 || index >= library.size() || (index == selection && currentPlaying())) return;
        selection = index;
        draft = copy(library.get(index));
        move(0);
        if (launch && active() && !steps().isEmpty()) start(0);
    }

    void saveChain() {
        if (steps().isEmpty()) return;
        if (selection < 0) {
            selection = library.size();
            library.add(copy(draft));
        } else library.set(selection, copy(draft));
        saveLibrary();
        owner.toast("Chain saved");
    }

    void deleteChain(Runnable returnToList) {
        if (!saved()) return;
        int index = selection;
        owner.dialog().setTitle("Delete " + name() + "?").setPositiveButton("Delete", (d, which) -> {
            library.remove(index);
            newChain();
            saveLibrary();
            returnToList.run();
        }).setNegativeButton("Cancel", null).show();
    }
    List<Step> steps() { return current().steps; }
    String name() { return current().name; }
    String stepName(Step step) { return owner.banks.stepName(step.file, step.label); }
    boolean playingUses(File file) {
        for (Step step : playing) if (step.file.equals(file.getName())) return true;
        return false;
    }

    void sceneRenamed(File file, String name) {
        boolean saved = false;
        for (Chain chain : library) saved |= renameSteps(chain.steps, file.getName(), name);
        renameSteps(draft.steps, file.getName(), name);
        if (playingChain != null) renameSteps(playing, file.getName(), name);
        if (saved) saveLibrary();
    }

    private static boolean renameSteps(List<Step> steps, String file, String name) {
        boolean changed = false;
        for (int i = 0; i < steps.size(); ++i) {
            Step step = steps.get(i);
            if (!step.file.equals(file) || step.label.equals(name)) continue;
            steps.set(i, new Step(file, name, step.quarters, step.repeats));
            changed = true;
        }
        return changed;
    }
    boolean looping() { return current().loop; }
    boolean active() { return playingChain != null; }
    boolean currentPlaying() { return playingChain == current(); }
    boolean preparing() { return preparing; }
    String status() {
        if (preparing && (row < 0 || owner.audio.chainClock() >= end)) return "Loading scene";
        if (!active()) return "Stopped";
        String state = owner.audio.playing ? "Playing" : "Paused";
        if (row < 0) return state;
        Step step = playing.get(row);
        String part = step.repeats > 0 ? "  ·  Phrase " + (step.repeats - remaining) + "/" + step.repeats : "";
        double total = (end - unitStart) / (double) TrkrAudio.CHAIN_BEAT;
        double now = Math.max(0, Math.min(total, (owner.audio.chainClock() - unitStart) / (double) TrkrAudio.CHAIN_BEAT));
        String progress = beats.format(Math.floor(now * 4) / 4);
        String length = beats.format(total);
        return state + "  ·  " + (row + 1) + "/" + playing.size() + "  ·  " + stepName(step) + part
            + "  ·  " + progress + "/" + length + " beats";
    }

    private void saveLibrary() {
        try {
            JSONArray chains = new JSONArray();
            for (Chain chain : library) {
                JSONArray rows = new JSONArray();
                for (Step step : chain.steps)
                    rows.put(new JSONArray().put(step.file).put(stepName(step)).put(step.quarters).put(step.repeats));
                chains.put(new JSONObject().put("name", chain.name).put("loop", chain.loop).put("steps", rows));
            }
            store.edit().putString(KEY, new JSONObject().put("chains", chains).put("selected", selection).toString()).apply();
        } catch (JSONException failure) { owner.toast("Could not save chains"); }
        owner.invalidateControls();
    }

    void move(int index) {
        cursor = Math.max(0, Math.min(steps().size() - 1, index));
        if (cursor < scroll) scroll = cursor;
        if (cursor >= scroll + VISIBLE_ROWS) scroll = cursor - VISIBLE_ROWS + 1;
        owner.invalidateControls();
    }

    void nameChain() {
        EditText input = DeckStyle.input(owner);
        input.setSingleLine();
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        input.setText(name());
        input.selectAll();
        owner.dialog().setTitle("Chain name").setView(input).setPositiveButton("Set", (d, which) -> {
            String label = input.getText().toString().trim();
            if (!label.isEmpty()) current().name = label;
            owner.invalidateControls();
        }).setNegativeButton("Cancel", null).show();
    }

    void addScene(File scene) {
        if (steps().size() >= MAX_STEPS) return;
        steps().add(scene == null ? new Step("", "Rest", 4, 0)
            : new Step(scene.getName(), owner.banks.sceneName(scene), 16, 0));
        move(steps().size() - 1);
    }

    void edit(int index) {
        if (index < 0 || index >= steps().size()) return;
        Step step = steps().get(index);
        EditText input = DeckStyle.input(owner);
        input.setSingleLine();
        boolean[] phrase = {step.repeats > 0};
        android.widget.LinearLayout controls = new android.widget.LinearLayout(owner);
        controls.setOrientation(android.widget.LinearLayout.VERTICAL);
        if (!step.file.isEmpty()) {
            DeckChoice mode = owner.tableChoice(controls, "Length", new String[]{"Beats", "Phrase"}, phrase[0] ? 1 : 0);
            mode.onSelection(next -> {
                phrase[0] = next == 1;
                setDurationInput(input, step, phrase[0]);
            });
        }
        controls.addView(input);
        setDurationInput(input, step, phrase[0]);
        owner.dialog().setTitle(stepName(step)).setView(controls).setPositiveButton("Set", (d, which) -> {
            try {
                java.math.BigDecimal value = new java.math.BigDecimal(input.getText().toString().trim().replace(',', '.'));
                int n = (phrase[0] ? value : value.multiply(java.math.BigDecimal.valueOf(4))).intValueExact();
                if (n < 1 || n > (phrase[0] ? MAX_REPEATS : MAX_QUARTERS)) throw new IllegalArgumentException();
                steps().set(index, new Step(step.file, step.label, phrase[0] ? step.quarters : n, phrase[0] ? n : 0));
                owner.invalidateControls();
            } catch (IllegalArgumentException | ArithmeticException invalid) { owner.toast("Use ¼–128 beats or 1–64 phrases"); }
        }).setNegativeButton("Cancel", null).show();
    }

    private static void setDurationInput(EditText input, Step step, boolean phrase) {
        input.setHint(phrase ? "1–64 phrase repeats" : "0.25–128 beats");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
            | (phrase ? 0 : android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL));
        input.setText(phrase ? Integer.toString(Math.max(1, step.repeats)) : Double.toString(step.quarters / 4.0));
        input.selectAll();
    }

    void nudge(int index, int direction) {
        if (index < 0 || index >= steps().size()) return;
        Step step = steps().get(index);
        int quarters = step.repeats > 0 ? step.quarters : step.quarters + direction;
        int repeats = step.repeats > 0 ? Math.max(1, step.repeats + direction) : 0;
        steps().set(index, new Step(step.file, step.label, quarters, repeats));
        owner.invalidateControls();
    }

    void shift(int index, int direction) {
        int next = index + direction;
        if (next < 0 || next >= steps().size()) return;
        Collections.swap(steps(), index, next);
        move(next);
    }

    void remove(int index) {
        steps().remove(index);
        move(index);
    }

    void toggleLoop() {
        current().loop = !current().loop;
        if (currentPlaying()) {
            playingLoop = current().loop;
            if (row == playing.size() - 1 && remaining == 0 && owner.audio.chainClock() < end) {
                int token = ++generation;
                owner.audio.cancelChainTransition(false);
                preparing = false;
                scheduleAfter(row, token);
            }
        }
        owner.invalidateControls();
    }

    void play() {
        if (active()) {
            owner.audio.playing = true;
            owner.invalidateControls();
        } else if (!steps().isEmpty()) start(0);
    }

    void pause() {
        if (!active()) return;
        owner.audio.playing = false;
        owner.audio.midi.silence();
        owner.invalidateControls();
    }

    void stop() {
        if (!active()) return;
        owner.audio.playing = false;
        owner.audio.midi.silence();
        detach();
    }

    void rewind() {
        if (active()) launch(0, owner.audio.playing);
        else move(0);
    }

    void start(int index) {
        if (owner.sceneLoading || owner.sceneSaving || steps().isEmpty()) return;
        playingChain = current();
        playing = new ArrayList<>(steps());
        playingLoop = current().loop;
        launch(index, true);
    }

    private void launch(int index, boolean play) {
        ++generation;
        owner.audio.cancelChainTransition(true);
        if (!owner.audio.playing) owner.audio.muteForChainLoad();
        owner.audio.playing = play;
        row = -1;
        if (currentPlaying()) move(index);
        schedule(Math.max(0, Math.min(playing.size() - 1, index)), 0, generation);
    }

    void detach() {
        if (!active()) return;
        ++generation;
        owner.audio.cancelChainTransition(true);
        playingChain = null;
        playing = Collections.emptyList();
        row = -1;
        preparing = false;
        owner.invalidateControls();
    }

    private void schedule(int index, long due, int token) {
        Step step = playing.get(index);
        if (step.file.isEmpty()) {
            owner.audio.queueChainRest(due, at -> reached(index, token, at, step.duration(Pattern.PPQN)));
            return;
        }
        File file = owner.banks.sceneFile(step.file);
        if (file == null) { failed(token, "Scene missing  ·  " + stepName(step)); return; }
        preparing = true;
        owner.invalidateControls();
        owner.prepareBankScene(file, scene -> {
            if (generation != token) { owner.discardBankScene(scene); return; }
            preparing = false;
            long duration = step.duration(scene.phraseTicks()) / Math.max(1, step.repeats);
            if (!owner.recallBankScene(scene, due, at -> reached(index, token, at, duration)))
                failed(token, "Could not prepare  ·  " + stepName(step));
            owner.invalidateControls();
        }, message -> failed(token, stepName(step) + "  ·  " + message));
    }

    private void reached(int index, int token, long at, long duration) {
        if (generation != token) return;
        row = index;
        remaining = Math.max(0, playing.get(index).repeats - 1);
        if (currentPlaying()) move(index);
        schedulePhrase(index, token, at, duration);
        owner.invalidateControls();
    }

    private void schedulePhrase(int index, int token, long at, long duration) {
        unitStart = at;
        end = at + duration;
        if (remaining == 0) scheduleAfter(index, token);
        else owner.audio.queueChainRestart(end, next -> {
            if (generation != token) return;
            --remaining;
            schedulePhrase(index, token, next, duration);
        });
    }

    private void scheduleAfter(int index, int token) {
        if (index + 1 < playing.size()) schedule(index + 1, end, token);
        else if (playingLoop) schedule(0, end, token);
        else owner.audio.queueChainStop(end, ignored -> { if (generation == token) detach(); });
    }

    private void failed(int token, String message) {
        if (generation != token) return;
        detach();
        owner.toast(message);
    }
}
