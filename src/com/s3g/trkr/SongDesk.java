package com.s3g.trkr;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.text.InputFilter;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.json.JSONException;
import org.json.JSONObject;

final class SongDesk {
    static final int SAVE_ARCHIVE = 101, OPEN_SONG = 102, SAVE_TABLES = 104, OPEN_TABLES = 105, OPEN_PACK = 106;
    static final int VISIBLE_ROWS = 5;
    static final int MANAGE = 0, ARRANGE = 1, WARPS = 2;
    private static final String STORAGE = "song-library.v1";
    private static final int[] NO_WARP = new int[0];
    private final TrkrActivity owner;
    private final SharedPreferences store;
    private final ExecutorService files;
    private final Handler ui;
    ProjectLibrary library = new ProjectLibrary();
    int cursor, scroll;
    private int serial, token, row = -1, queued = -1;
    private boolean ended, busy;
    private int view = MANAGE, songBaseBpm;
    int warpPass;
    private String editorWarpId = SongWarps.OFF;
    private boolean patternDraft;
    private Pattern[] playingRows;
    private Export pending;
    private Pattern pendingTables;
    private WebShare share;
    private boolean shareStarting;

    private static final class Export {
        final JSONObject manifest;
        final boolean wav;
        final String[] media;
        Export(JSONObject manifest, boolean wav, String[] media) {
            this.manifest = manifest;
            this.wav = wav;
            this.media = media;
        }
    }

    SongDesk(TrkrActivity owner, SharedPreferences store, ExecutorService files, Handler ui) {
        this.owner = owner;
        this.store = store;
        this.files = files;
        this.ui = ui;
        String stored = store.getString(STORAGE, "");
        if (stored.isEmpty()) return;
        try { library = ProjectLibrary.decode(new JSONObject(stored), owner.pattern); }
        catch (IOException | JSONException | IllegalArgumentException invalid) { owner.toast("Song library could not be read"); }
    }

    void save() {
        try { store.edit().putString(STORAGE, library.encode(true, null).toString()).apply(); }
        catch (JSONException failure) { owner.toast("Could not save the song library"); }
        refreshPatternWarp();
        owner.invalidateControls();
    }

    String selectedLabel() {
        int i = library.index(library.selected);
        return i < 0 ? "WORKING GRID" : library.label(i);
    }

    boolean active() { return token != 0; }
    int view() { return view; }
    boolean arrangement() { return view == ARRANGE; }

    void selectView(int value) {
        if (value == view || active() && value == MANAGE) return;
        view = value;
        owner.invalidateControls();
    }

    void moveView(int direction) { selectView(Math.max(active() ? ARRANGE : MANAGE, Math.min(WARPS, view + direction))); }

    boolean ended() { return ended; }
    int activeRow() { return row; }
    int queuedRow() { return queued; }

    Pattern shownPattern() {
        return active() && playingRows != null ? playingRows[Math.max(0, row)] : owner.pattern;
    }

    int shownTempo() {
        return active() ? library.song.get(Math.max(0, row)).tempo(songBaseBpm) : owner.pattern.tempo();
    }

    void observe(long display) {
        if (!active() || (int) (display >>> 24) != token) return;
        int nextRow = ((int) display & 255) - 1;
        int nextQueue = (((int) display >>> 8) & 255) - 1;
        boolean finished = (display & (1 << 16)) != 0;
        if (nextRow == row && nextQueue == queued && finished == ended) return;
        row = nextRow;
        queued = nextQueue;
        ended = finished;
        if (ended) owner.audio.playing = false;
        if (row >= 0) reveal(row);
        owner.invalidateControls();
    }

    void togglePlay() {
        if (busy) return;
        if (active() && !ended) {
            owner.audio.playing = !owner.audio.playing;
            if (!owner.audio.playing) owner.audio.midi.silence();
            owner.invalidateControls();
            return;
        }
        if (library.song.isEmpty()) { owner.toast("Add a pattern to SONG"); return; }
        ArrayList<String> ids = new ArrayList<>();
        ArrayList<Pattern> bank = new ArrayList<>();
        HashMap<String, Integer> availableWarps = new HashMap<>();
        ArrayList<int[]> warps = new ArrayList<>();
        Pattern[] visuals = new Pattern[library.song.size()];
        int rowWords = 5 + Pattern.GROUPS;
        int[] rows = new int[rowWords * library.song.size()];
        int projectTempo = owner.pattern.tempo();
        for (int i = 0; i < library.song.size(); ++i) {
            ProjectLibrary.Row entry = library.song.get(i);
            int found = ids.indexOf(entry.pattern);
            if (found < 0) {
                Pattern p = new Pattern(library.patterns.get(library.index(entry.pattern)).pattern);
                p.useKit(owner.pattern);
                p.setTempo(projectTempo);
                found = ids.size();
                ids.add(entry.pattern);
                bank.add(p);
            }
            Pattern pattern = bank.get(found);
            visuals[i] = pattern;
            int start = i * rowWords;
            rows[start] = found;
            rows[start + 1] = entry.bars * entry.repeats * Pattern.PPQN * 4;
            rows[start + 2] = entry.tempo(projectTempo);
            rows[start + 3] = planIndex(resolveRowWarp(entry, pattern), pattern, availableWarps, warps);
            for (int g = 0; g < Pattern.GROUPS; ++g)
                rows[start + 4 + g] = planIndex(resolveWarp(pattern.warpRefs[g + 1]), pattern, availableWarps, warps);
            rows[start + 4 + Pattern.GROUPS] = pattern.warpBypass;
        }
        int[][] words = new int[bank.size()][];
        for (int i = 0; i < bank.size(); ++i) words[i] = bank.get(i).values;
        int nextToken = ++serial;
        if (!owner.audio.startSong(words, rows, warps.toArray(new int[0][]), nextToken, library.loop)) {
            owner.toast("Song could not be prepared");
            return;
        }
        token = nextToken;
        songBaseBpm = projectTempo;
        if (view == MANAGE) view = ARRANGE;
        playingRows = visuals;
        row = queued = -1;
        ended = false;
        reveal(0);
        owner.resetSongReadout();
    }

    private static int planIndex(ProjectLibrary.Warp warp, Pattern pattern,
                                 HashMap<String, Integer> available, ArrayList<int[]> plans) {
        if (warp == null) return -1;
        int ticks = warp.shape.cycleTicks(pattern);
        String key = warp.id + ":" + ticks;
        Integer existing = available.get(key);
        if (existing != null) return existing;
        int[] offsets = warp.shape.offsets(ticks);
        int index = offsets.length == 0 ? -1 : plans.size();
        if (index >= 0) plans.add(offsets);
        available.put(key, index);
        return index;
    }

    void exit() {
        if (!active()) return;
        token = 0;
        playingRows = null;
        row = queued = -1;
        ended = false;
        owner.audio.leaveSong();
        owner.resetSongReadout();
    }

    void savePattern() {
        if (active() || busy) return;
        if (library.patterns.size() >= ProjectLibrary.MAX_PATTERNS) { owner.toast("Pattern bank is full"); return; }
        EditText name = new EditText(owner);
        name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        name.setHint("Pattern name");
        owner.dialog().setTitle("Save new pattern").setView(name)
            .setPositiveButton("Save", (d, w) -> {
                library.selected = library.add(name.getText().toString(), owner.pattern).id;
                save();
            }).setNegativeButton("Cancel", null).show();
    }

    void update() {
        if (active() || busy) return;
        int index = library.index(library.selected);
        if (index < 0) { owner.toast("Save or load a pattern first"); return; }
        ProjectLibrary.Entry current = library.patterns.get(index);
        owner.dialog().setTitle("Update " + library.label(index) + "?")
            .setMessage("Song rows using this slot will play the updated pattern.")
            .setPositiveButton("Update", (d, w) -> {
                library.patterns.set(index, new ProjectLibrary.Entry(current.id, current.name, new Pattern(owner.pattern)));
                save();
            }).setNegativeButton("Cancel", null).show();
    }

    private String[] labels() {
        String[] labels = new String[library.patterns.size()];
        for (int i = 0; i < labels.length; ++i) labels[i] = library.label(i);
        return labels;
    }

    void loadPattern() {
        if (active() || busy) return;
        if (library.patterns.isEmpty()) { owner.toast("No saved patterns. Use Save Pattern first."); return; }
        owner.dialog().setTitle("Load pattern").setItems(labels(), (d, i) -> {
            Pattern next = new Pattern(library.patterns.get(i).pattern);
            next.useKit(owner.pattern);
            next.setTempo(owner.pattern.tempo());
            library.selected = library.patterns.get(i).id;
            patternDraft = false;
            owner.loadPattern(next);
            save();
        }).setNegativeButton("Cancel", null).show();
    }

    void patternTools() {
        if (active() || busy) return;
        owner.dialog().setTitle("Pattern tools")
            .setItems(new String[]{"Rename or delete patterns", "Generate rhythm variations"}, (d, which) -> {
                if (which == 0) manageBank();
                else owner.dialog().setTitle("Generate rhythm variations")
                    .setItems(new String[]{"Weighted random", "Euclidean"}, (choice, method) -> generate(method == 1))
                    .setNegativeButton("Cancel", null).show();
            }).setNegativeButton("Cancel", null).show();
    }

    private void manageBank() {
        if (active() || busy) return;
        if (library.patterns.isEmpty()) { owner.toast("No saved patterns"); return; }
        owner.dialog().setTitle("Manage pattern").setItems(labels(), (d, i) -> {
            ProjectLibrary.Entry entry = library.patterns.get(i);
            owner.dialog().setTitle(entry.name).setItems(new String[]{"Rename", "Delete"}, (choice, action) -> {
                if (action == 0) {
                    EditText name = new EditText(owner);
                    name.setSingleLine();
                    name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
                    name.setText(entry.name);
                    owner.dialog().setTitle("Rename pattern").setView(name).setPositiveButton("Rename", (f, w) -> {
                        String result = name.getText().toString().trim();
                        if (result.isEmpty()) return;
                        library.patterns.set(i, new ProjectLibrary.Entry(entry.id, result, entry.pattern));
                        save();
                    }).setNegativeButton("Cancel", null).show();
                } else {
                    for (ProjectLibrary.Row item : library.song) {
                        if (!item.pattern.equals(entry.id)) continue;
                        owner.toast("Remove this pattern's song rows first");
                        return;
                    }
                    owner.dialog().setTitle("Delete " + entry.name + "?").setPositiveButton("Delete", (f, w) -> {
                        library.patterns.remove(i);
                        if (library.selected.equals(entry.id)) library.selected = "";
                        save();
                    }).setNegativeButton("Cancel", null).show();
                }
            }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    void addRow() {
        if (active() || busy) return;
        if (library.song.size() >= ProjectLibrary.MAX_ROWS) { owner.toast("Song list is full"); return; }
        if (library.patterns.isEmpty()) { owner.toast("Save a pattern first"); return; }
        owner.dialog().setTitle("Add song row").setItems(labels(), (d, i) -> {
            library.song.add(new ProjectLibrary.Row(library.patterns.get(i).id, 1, 1));
            moveCursor(library.song.size() - 1);
            save();
        }).setNegativeButton("Cancel", null).show();
    }

    void chooseRow(int index) {
        if (index < 0 || index >= library.song.size() || busy) return;
        moveCursor(index);
        if (active()) {
            if (!ended) {
                queued = index;
                owner.audio.queueSongRow(index);
                owner.invalidateControls();
            }
            return;
        }
        ProjectLibrary.Row old = library.song.get(index);
        LinearLayout fields = new LinearLayout(owner);
        fields.setOrientation(LinearLayout.VERTICAL);
        android.widget.Spinner patterns = owner.tableChoice(fields, "Pattern", labels(), library.index(old.pattern));
        String[] bars = numbers(ProjectLibrary.MAX_BARS, " bars");
        String[] repeats = numbers(ProjectLibrary.MAX_REPEATS, " repeats");
        bars[0] = "1 bar";
        repeats[0] = "1 repeat";
        android.widget.Spinner span = owner.tableChoice(fields, "Span", bars, old.bars - 1);
        android.widget.Spinner repeat = owner.tableChoice(fields, "Repeats", repeats, old.repeats - 1);
        TextView tempoTitle = new TextView(owner);
        tempoTitle.setText("BPM");
        fields.addView(tempoTitle);
        EditText tempo = tempoInput(old.bpm);
        fields.addView(tempo);
        android.widget.Spinner warp = owner.tableChoice(fields, "Warp", warpLabels(true), warpChoice(true, old.warp));
        ScrollView scroll = new ScrollView(owner);
        scroll.addView(fields);
        AlertDialog prompt = owner.dialog().setTitle("Song row " + (index + 1)).setView(scroll)
            .setPositiveButton("Apply", null)
            .setNeutralButton("Remove row", (d, w) -> {
                if (!canChangeRow(index, old)) return;
                library.song.remove(index);
                moveCursor(index);
                save();
            }).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int bpm = readTempo(tempo);
            if (bpm < 0 || !canChangeRow(index, old)) return;
            String id = library.patterns.get(patterns.getSelectedItemPosition()).id;
            setRow(index, new ProjectLibrary.Row(id, span.getSelectedItemPosition() + 1, repeat.getSelectedItemPosition() + 1,
                bpm, warpRef(true, warp.getSelectedItemPosition())));
            prompt.dismiss();
        });
        applyTempoOnDone(tempo, prompt);
    }

    private EditText tempoInput(int bpm) {
        EditText field = new EditText(owner);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setHint("Project (" + owner.pattern.tempo() + " BPM)");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        if (bpm != 0) field.setText(Integer.toString(bpm));
        return field;
    }

    private void applyTempoOnDone(EditText field, AlertDialog prompt) {
        field.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
    }

    private int readTempo(EditText field) {
        String value = field.getText().toString().trim();
        if (value.isEmpty()) return 0;
        try {
            int bpm = Integer.parseInt(value);
            if (bpm >= Pattern.MIN_BPM && bpm <= Pattern.MAX_BPM) return bpm;
        } catch (NumberFormatException ignored) {}
        field.setError("Enter " + Pattern.MIN_BPM + "–" + Pattern.MAX_BPM + " BPM");
        return -1;
    }

    private boolean canChangeRow(int index, ProjectLibrary.Row row) {
        return !active() && !busy && index < library.song.size() && library.song.get(index) == row;
    }

    private void setRow(int index, ProjectLibrary.Row row) {
        library.song.set(index, row);
        save();
    }

    void chooseBpm(int index) {
        if (active() || busy || index >= library.song.size()) return;
        moveCursor(index);
        ProjectLibrary.Row row = library.song.get(index);
        EditText field = tempoInput(row.bpm);
        AlertDialog prompt = owner.dialog().setTitle("Row " + (index + 1) + " BPM").setView(field)
            .setPositiveButton("Apply", null)
            .setNeutralButton("Use project BPM", (d, w) -> {
                if (canChangeRow(index, row))
                    setRow(index, new ProjectLibrary.Row(row.pattern, row.bars, row.repeats, 0, row.warp));
            }).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int bpm = readTempo(field);
            if (bpm < 0 || !canChangeRow(index, row)) return;
            setRow(index, new ProjectLibrary.Row(row.pattern, row.bars, row.repeats, bpm, row.warp));
            prompt.dismiss();
        });
        applyTempoOnDone(field, prompt);
    }

    private ProjectLibrary.Warp resolveWarp(String ref) {
        int index = library.warpIndex(ref.equals(SongWarps.GLOBAL) ? library.defaultWarp : ref);
        return index < 0 ? null : library.warps.get(index);
    }

    private ProjectLibrary.Warp resolveRowWarp(ProjectLibrary.Row row, Pattern pattern) {
        return resolveWarp(row.warp.equals(SongWarps.PATTERN) ? pattern.warpRefs[0] : row.warp);
    }

    String warpLabel(String ref) {
        if (ref.equals(SongWarps.GLOBAL)) return "GLOBAL";
        if (ref.equals(SongWarps.PATTERN)) return "PATTERN";
        ProjectLibrary.Warp warp = resolveWarp(ref);
        return warp == null ? "OFF" : warp.name;
    }

    private String[] warpLabels(boolean forRow) {
        int start = forRow ? 3 : 1;
        String[] names = new String[library.warps.size() + start];
        names[0] = "Off";
        if (forRow) {
            names[1] = "Global (" + warpLabel(library.defaultWarp) + ")";
            names[2] = "Pattern";
        }
        for (int i = 0; i < library.warps.size(); ++i) names[i + start] = library.warps.get(i).name;
        return names;
    }

    private int warpChoice(boolean forRow, String ref) {
        if (forRow && ref.equals(SongWarps.GLOBAL)) return 1;
        if (forRow && ref.equals(SongWarps.PATTERN)) return 2;
        int index = library.warpIndex(ref);
        return index < 0 ? 0 : index + (forRow ? 3 : 1);
    }

    private String warpRef(boolean forRow, int choice) {
        if (choice <= 0) return SongWarps.OFF;
        if (forRow && choice == 1) return SongWarps.GLOBAL;
        if (forRow && choice == 2) return SongWarps.PATTERN;
        return library.warps.get(choice - (forRow ? 3 : 1)).id;
    }

    void chooseRowWarp(int index) {
        if (active() || busy || index >= library.song.size()) return;
        moveCursor(index);
        ProjectLibrary.Row row = library.song.get(index);
        owner.dialog().setTitle("Row " + (index + 1) + " warp")
            .setSingleChoiceItems(warpLabels(true), warpChoice(true, row.warp), (choice, which) -> {
                if (canChangeRow(index, row))
                    setRow(index, new ProjectLibrary.Row(row.pattern, row.bars, row.repeats, row.bpm, warpRef(true, which)));
                choice.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    SongWarps shownWarp() {
        if (!active()) return library.warpDraft;
        ProjectLibrary.Warp warp = resolveRowWarp(library.song.get(Math.max(0, row)), shownPattern());
        return warp == null ? null : warp.shape;
    }

    Pattern warpReferencePattern() {
        if (active()) return shownPattern();
        if (cursor >= library.song.size()) return owner.pattern;
        return library.patterns.get(library.index(library.song.get(cursor).pattern)).pattern;
    }

    private SongWarps workingWarp(int scope) {
        if (scope == 0 && patternDraft) return library.warpDraft;
        ProjectLibrary.Warp warp = resolveWarp(owner.pattern.warpRefs[scope]);
        return warp == null ? null : warp.shape;
    }

    String workingWarpLabel(int scope) {
        return scope == 0 && patternDraft ? "Warp draft" : warpLabel(owner.pattern.warpRefs[scope]);
    }

    int[] workingWarpOffsets(int scope) {
        SongWarps warp = workingWarp(scope);
        return warp == null ? NO_WARP : warp.offsets(warp.cycleTicks(owner.pattern));
    }

    void refreshPatternWarp() {
        int[][] offsets = new int[Pattern.GROUPS + 1][];
        for (int i = 0; i < offsets.length; ++i) offsets[i] = workingWarpOffsets(i);
        owner.audio.changePatternWarps(offsets, owner.pattern.warpBypass);
    }

    void endWarpAudition() {
        patternDraft = false;
    }

    void chooseTimingWarps(int head) {
        if (active() || busy) return;
        String headName = "Head " + Pattern.PADS[head];
        owner.dialog().setTitle("Timing warps").setItems(new String[]{
            "Pattern  ·  " + workingWarpLabel(0), headName + "  ·  " + workingWarpLabel(head + 1)
        }, (dialog, which) -> chooseTimingWarp(which == 0 ? 0 : head + 1, which == 0 ? "Pattern" : headName, which == 0))
            .setNegativeButton("Cancel", null).show();
    }

    void choosePatternWarp() { chooseTimingWarp(0, "Pattern", false); }

    private void chooseTimingWarp(int scope, String title, boolean includeDraft) {
        if (active() || busy) return;
        int start = includeDraft ? 2 : 1;
        String[] names = new String[library.warps.size() + start];
        names[0] = "Off";
        if (includeDraft) names[1] = "Warp draft";
        for (int i = 0; i < library.warps.size(); ++i) names[i + start] = library.warps.get(i).name;
        int current = library.warpIndex(owner.pattern.warpRefs[scope]);
        int selected = includeDraft && patternDraft ? 1 : current < 0 ? 0 : current + start;
        owner.dialog().setTitle(title + " warp").setSingleChoiceItems(names, selected, (choice, which) -> {
            if (!active() && !busy) {
                if (scope == 0) patternDraft = includeDraft && which == 1;
                if (scope == 0 && patternDraft) {
                    refreshPatternWarp();
                    owner.invalidateControls();
                } else {
                    owner.pattern.warpRefs[scope] = which == 0 ? SongWarps.OFF : library.warps.get(which - start).id;
                    owner.edited();
                }
            }
            choice.dismiss();
        }).setNegativeButton("Cancel", null).show();
    }

    String shownWarpLabel() {
        if (active()) {
            ProjectLibrary.Warp warp = resolveRowWarp(library.song.get(Math.max(0, row)), shownPattern());
            return warp == null ? "ROW WARP  ·  OFF" : "ROW WARP  ·  " + warp.name;
        }
        ProjectLibrary.Warp warp = resolveWarp(editorWarpId);
        return warp == null ? "WARP DRAFT" : "EDITING  ·  " + warp.name;
    }

    void chooseGlobalWarp() {
        if (active() || busy) return;
        owner.dialog().setTitle("Global song warp").setSingleChoiceItems(warpLabels(false),
            warpChoice(false, library.defaultWarp), (choice, which) -> {
                if (!active() && !busy) {
                    library.defaultWarp = warpRef(false, which);
                    save();
                }
                choice.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    void openWarpLibrary() {
        if (active() || busy) return;
        if (library.warps.isEmpty()) { owner.toast("Compose and save a warp first"); return; }
        String[] names = library.warps.stream().map(warp -> warp.name).toArray(String[]::new);
        owner.dialog().setTitle("Load warp into editor").setItems(names, (choice, which) -> {
            if (active() || busy) return;
            ProjectLibrary.Warp warp = library.warps.get(which);
            library.warpDraft = new SongWarps(warp.shape);
            editorWarpId = warp.id;
            save();
        }).setNegativeButton("Cancel", null).show();
    }

    void saveWarp() {
        if (active() || busy) return;
        EditText field = new EditText(owner);
        field.setSingleLine();
        field.setHint("Warp name");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        ProjectLibrary.Warp previous = resolveWarp(editorWarpId);
        if (previous != null) field.setText(previous.name);
        SongWarps draft = new SongWarps(library.warpDraft);
        AlertDialog prompt = owner.dialog().setTitle("Save warp").setView(field)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            if (active() || busy) return;
            String name = field.getText().toString().trim();
            if (name.isEmpty()) { field.setError("Enter a warp name"); return; }
            for (int i = 0; i < library.warps.size(); ++i) {
                ProjectLibrary.Warp existing = library.warps.get(i);
                if (!existing.name.equalsIgnoreCase(name)) continue;
                int index = i;
                owner.dialog().setTitle("Replace " + existing.name + "?")
                    .setPositiveButton("Replace", (confirmation, action) -> {
                        if (active() || busy || index >= library.warps.size() || library.warps.get(index) != existing) return;
                        library.warps.set(index, new ProjectLibrary.Warp(existing.id, name, draft));
                        editorWarpId = existing.id;
                        save();
                        prompt.dismiss();
                    }).setNegativeButton("Cancel", null).show();
                return;
            }
            if (library.warps.size() >= ProjectLibrary.MAX_WARPS) { field.setError("Warp library is full"); return; }
            editorWarpId = UUID.randomUUID().toString();
            library.warps.add(new ProjectLibrary.Warp(editorWarpId, name, draft));
            save();
            prompt.dismiss();
        });
    }

    void chooseWarpCycle() {
        if (active() || busy) return;
        LinearLayout fields = new LinearLayout(owner);
        fields.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * owner.getResources().getDisplayMetrics().density);
        fields.setPadding(inset, 0, inset, 0);
        AlertDialog prompt = owner.dialog().setTitle("Warp cycle").setView(fields)
            .setNegativeButton("Cancel", null).create();
        addCycleChoices(fields, prompt, "Follow rhythm head", 6, 4);
        addCycleChoices(fields, prompt, "Fixed cycle", 0, 3);
        addCycleChoices(fields, prompt, null, 3, 3);
        prompt.show();
    }

    private void addCycleChoices(LinearLayout fields, AlertDialog prompt, String heading, int start, int count) {
        if (heading != null) {
            TextView label = new TextView(owner);
            label.setText(heading);
            fields.addView(label);
        }
        LinearLayout row = new LinearLayout(owner);
        for (int i = start; i < start + count; ++i) {
            int value = SongWarps.CYCLES[i];
            RadioButton choice = new RadioButton(owner);
            choice.setText(SongWarps.cycleLabel(value));
            choice.setChecked(library.warpDraft.cycle() == value);
            choice.setOnClickListener(button -> {
                if (!active() && !busy) {
                    library.warpDraft.setCycle(value);
                    save();
                }
                prompt.dismiss();
            });
            row.addView(choice, new LinearLayout.LayoutParams(0, -2, 1));
        }
        fields.addView(row);
    }

    void chooseWarpField(int field) {
        if (active() || busy) return;
        int pass = warpPass;
        SongWarps draft = library.warpDraft;
        if (field == SongWarps.TYPE) {
            owner.dialog().setTitle("Transform type").setSingleChoiceItems(SongWarps.TYPES, draft.value(pass, field), (d, which) -> {
                updateWarpField(draft, pass, field, which);
                d.dismiss();
            }).setNegativeButton("Cancel", null).show();
        } else owner.chooseNumber(SongWarps.FIELDS[field], draft.min(pass, field), draft.max(pass, field),
            draft.value(pass, field), value -> SongWarps.format(field, value),
            value -> updateWarpField(draft, pass, field, value));
    }

    private void updateWarpField(SongWarps draft, int pass, int field, int value) {
        if (active() || busy || library.warpDraft != draft) return;
        draft.set(pass, field, value);
        save();
    }

    private static String[] numbers(int max, String unit) {
        String[] labels = new String[max];
        for (int i = 0; i < max; ++i) labels[i] = (i + 1) + unit;
        return labels;
    }

    void moveCursor(int index) {
        cursor = Math.max(0, Math.min(library.song.size() - 1, index));
        reveal(cursor);
        owner.invalidateControls();
    }

    void reveal(int index) {
        if (index < scroll) scroll = index;
        if (index >= scroll + VISIBLE_ROWS) scroll = index - VISIBLE_ROWS + 1;
        scroll = Math.max(0, Math.min(scroll, library.song.size() - VISIBLE_ROWS));
    }

    void moveRow(int delta) {
        if (active() || busy) return;
        int target = cursor + delta;
        if (cursor >= library.song.size() || target < 0 || target >= library.song.size()) return;
        Collections.swap(library.song, cursor, target);
        moveCursor(target);
        save();
    }

    void toggleLoop() {
        if (active() || busy) return;
        library.loop = !library.loop;
        save();
    }

    private void generate(boolean euclidean) {
        if (active() || busy) return;
        int count = Math.min(4, ProjectLibrary.MAX_PATTERNS - library.patterns.size());
        if (count == 0) { owner.toast("Pattern bank is full"); return; }
        Random random = new Random();
        int density = Math.max(0, Math.min(100 - (count - 1) * 12, owner.pattern.density - 12));
        for (int i = 0; i < count; ++i) {
            Pattern variation = new Pattern(owner.pattern);
            if (euclidean) {
                int length = variation.rhythmSize(owner.group);
                int step = Math.max(1, length / 12);
                int base = Math.max(0, Math.min(length - (count - 1) * step, variation.rhythmPulses - step));
                variation.rhythmPulses = Math.min(length, base + i * step);
                variation.euclideanRhythm(owner.group);
            } else {
                variation.density = density + i * 12;
                variation.randomizeRhythm(owner.group, random);
            }
            library.add((euclidean ? "Euclid " : "Variation ") + (library.patterns.size() + 1), variation);
        }
        save();
        owner.toast(count + " variations added to the bank");
    }

    void patternPacks() {
        if (active() || busy) return;
        owner.dialog().setTitle("Pattern packs").setItems(
            new String[]{"Import pattern pack", "Export pattern pack"},
            (d, which) -> {
                if (which == 0) openArchive(OPEN_PACK);
                else exportPatterns();
            }).setNegativeButton("Cancel", null).show();
    }

    void workbookMenu() {
        if (active() || busy) return;
        owner.dialog().setTitle("Table spreadsheets").setItems(
            new String[]{"Export tables (.xlsx)", "Import tables (.xlsx)"},
            (d, which) -> {
                Intent intent = new Intent(which == 0 ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                    .setType(TableWorkbook.MIME).addCategory(Intent.CATEGORY_OPENABLE);
                if (which == 0) {
                    pendingTables = new Pattern(owner.pattern);
                    intent.putExtra(Intent.EXTRA_TITLE, TableWorkbook.NAME);
                }
                try { owner.startActivityForResult(intent, which == 0 ? SAVE_TABLES : OPEN_TABLES); }
                catch (android.content.ActivityNotFoundException unavailable) {
                    pendingTables = null;
                    owner.toast("No file picker");
                }
            }).setNegativeButton("Cancel", null).show();
    }

    void webShareMenu() {
        if (active() || busy || shareStarting) return;
        if (share == null) {
            owner.dialog().setTitle("Web sharing over USB")
                .setMessage("Pair with the browser on your USB-connected computer to send and receive TRKR files.")
                .setPositiveButton("Enable", (d, w) -> startShare())
                .setNegativeButton("Cancel", null).show();
            return;
        }
        showShare();
    }

    private void startShare() {
        shareStarting = true;
        files.execute(() -> {
            try {
                WebShare ready = new WebShare(owner.getAssets(), owner.getCacheDir(), this::download);
                ui.post(() -> {
                    shareStarting = false;
                    if (owner.isFinishing() || owner.isDestroyed()) {
                        ready.close();
                        ready.clearInbox();
                        return;
                    }
                    share = ready;
                    if (owner.isVisible()) showShare();
                });
            } catch (IOException failure) {
                ui.post(() -> {
                    shareStarting = false;
                    if (!owner.isDestroyed()) owner.toast("Could not start web sharing. " + failure.getMessage());
                });
            }
        });
    }

    private void showShare() {
        owner.dialog().setTitle("Web sharing over USB")
            .setMessage("Pairing code " + share.code + "\n\nRun scripts/usb-share.py on your computer."
                + "\n\nReceived files: " + share.received().size())
            .setNeutralButton("Stop sharing", (d, w) -> confirmStopShare())
            .setNegativeButton("Done", null)
            .setPositiveButton("Received files", (d, w) -> receivedFiles())
            .show();
    }

    private void confirmStopShare() {
        if (share.received().isEmpty()) {
            stopShare();
            owner.toast("Web sharing stopped");
            return;
        }
        owner.dialog().setTitle("Stop web sharing?")
            .setMessage("This clears the transfer inbox. Imported patterns, songs and WAVs are kept.")
            .setPositiveButton("Stop sharing", (d, w) -> {
                stopShare();
                owner.toast("Web sharing stopped");
            }).setNegativeButton("Cancel", null).show();
    }

    void stopShare() {
        WebShare stopped = share;
        share = null;
        if (stopped == null) return;
        stopped.close();
        files.execute(stopped::clearInbox);
    }

    private void receivedFiles() {
        WebShare current = share;
        List<WebShare.Received> inbox = current.received();
        if (inbox.isEmpty()) { owner.toast("No received files"); return; }
        String[] names = inbox.stream().map(WebShare.Received::label).toArray(String[]::new);
        owner.dialog().setTitle("Received files").setItems(names, (d, which) -> receivedFile(inbox.get(which)))
            .setNeutralButton("Clear inbox", (d, w) -> owner.dialog().setTitle("Clear inbox?")
                .setMessage("Remove " + inbox.size() + " received files. Imported songs, patterns and WAVs are kept.")
                .setPositiveButton("Clear inbox", (confirm, action) -> files.execute(() -> inbox.forEach(current::discard)))
                .setNegativeButton("Cancel", null).show())
            .setNegativeButton("Done", null).show();
    }

    void chooseWav(int group, Runnable browseDevice) {
        List<WebShare.Received> wavs = new ArrayList<>();
        if (share != null) {
            for (WebShare.Received file : share.received()) if (file.wav()) wavs.add(file);
        }
        if (wavs.isEmpty()) {
            browseDevice.run();
            return;
        }
        String[] names = wavs.stream().map(WebShare.Received::label).toArray(String[]::new);
        owner.dialog().setTitle("Received WAVs · " + Pattern.PADS[group])
            .setItems(names, (d, which) -> {
                WebShare.Received received = wavs.get(which);
                owner.loadSharedSample(group, received.file, received.name);
            })
            .setNeutralButton("Browse device", (d, w) -> browseDevice.run())
            .setNegativeButton("Cancel", null).show();
    }

    private void receivedFile(WebShare.Received received) {
        AlertDialog.Builder dialog = owner.dialog().setTitle(received.name)
            .setNeutralButton("Discard", (d, w) -> {
                WebShare current = share;
                files.execute(() -> current.discard(received));
            }).setNegativeButton("Cancel", null);
        if (received.wav()) {
            String[] heads = new String[Pattern.GROUPS];
            for (int g = 0; g < heads.length; ++g) heads[g] = "Load into " + Pattern.PADS[g];
            dialog.setItems(heads, (d, which) -> owner.loadSharedSample(which, received.file, received.name));
        } else if (received.workbook()) {
            dialog.setPositiveButton("Import tables", (d, w) -> importWorkbook(Uri.fromFile(received.file)));
        } else {
            dialog.setPositiveButton("Import", (d, w) -> importArchive(Uri.fromFile(received.file), null));
        }
        dialog.show();
    }

    private void download(String name, OutputStream destination) throws IOException {
        if (name.equals(TableWorkbook.NAME)) {
            Pattern snapshot = captureDownload(() -> new Pattern(shownPattern()));
            TableWorkbook.write(destination, snapshot);
            return;
        }
        boolean wav = name.endsWith(".wav"), song = name.equals("Song.trkr");
        Export snapshot = captureDownload(() -> {
            if (!wav && active()) throw new IOException("Exit song playback before downloading.");
            if (name.equals("Patterns.trkrpack") && library.patterns.isEmpty())
                throw new FileNotFoundException("Save a pattern in the bank first.");
            return wav ? new Export(null, false, sampleSources()) : makeExport(song, null, song, song);
        });
        if (wav) {
            int group = java.util.Arrays.asList(Pattern.PADS).indexOf(name.substring(0, 1));
            try (InputStream source = openSample(snapshot, group)) {
                if (source == null) throw new FileNotFoundException("Head " + Pattern.PADS[group] + " has no WAV.");
                byte[] buffer = new byte[32768];
                long total = 0;
                for (int read; (read = source.read(buffer)) != -1;) {
                    total += read;
                    if (total > WebShare.WAV_LIMIT) throw new IOException("WAV exceeds TRKR's transfer size limit.");
                    destination.write(buffer, 0, read);
                }
            }
        } else writeExport(destination, snapshot);
    }

    private <T> T captureDownload(Callable<T> read) throws IOException {
        FutureTask<T> capture = new FutureTask<>(read);
        ui.post(capture);
        try {
            return capture.get(3, TimeUnit.SECONDS);
        } catch (InterruptedException | TimeoutException interrupted) {
            capture.cancel(false);
            throw new IOException("TRKR is busy. Try again.");
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof IOException) throw (IOException) failure.getCause();
            throw new IOException("Could not prepare the download", failure.getCause());
        }
    }

    private void exportPatterns() {
        if (active() || busy) return;
        if (library.patterns.isEmpty()) { owner.toast("Save a pattern first"); return; }
        boolean[] include = new boolean[library.patterns.size()];
        int current = library.index(library.selected);
        include[Math.max(0, current)] = true;
        owner.dialog().setTitle("Patterns to export").setMultiChoiceItems(labels(), include, (d, i, checked) -> include[i] = checked)
            .setPositiveButton("Continue", (d, w) -> {
                boolean any = false;
                for (boolean selected : include) any |= selected;
                if (!any) { owner.toast("Choose at least one pattern"); return; }
                owner.dialog().setTitle("Include kit").setItems(
                    new String[]{"Patterns only", "Patterns + kit", "Patterns + kit and WAVs"},
                    (choice, which) -> export(false, include, which > 0, which == 2))
                    .setNegativeButton("Cancel", null).show();
            }).setNegativeButton("Cancel", null).show();
    }

    private Export makeExport(boolean backup, boolean[] include, boolean kit, boolean wav) throws JSONException {
        JSONObject manifest = library.encode(backup, include).put("kind", backup ? "song" : "pack");
        if (kit) manifest.put("kit", owner.pattern.snapshot()).put("mutes", owner.pattern.mutedGroups())
            .put("fileSlices", owner.fileSliceMask());
        if (backup) manifest.put("draft", owner.pattern.snapshot())
            .put("draftWarpRefs", ProjectLibrary.encodeWarpRefs(owner.pattern))
            .put("draftWarpBypass", owner.pattern.warpBypass);
        return new Export(manifest, wav, wav ? sampleSources() : null);
    }

    private String[] sampleSources() {
        String[] sources = new String[Pattern.GROUPS];
        for (int g = 0; g < sources.length; ++g) sources[g] = store.getString("wav." + g, "");
        return sources;
    }

    private InputStream openSample(Export export, int group) throws IOException {
        String uri = export.media[group];
        return uri.isEmpty() ? null : owner.getContentResolver().openInputStream(Uri.parse(uri));
    }

    private void writeExport(OutputStream output, Export export) throws IOException {
        ProjectArchive.write(output, export.manifest, export.wav, g -> openSample(export, g));
    }

    void saveSong() { export(true, null, true, true); }

    private void export(boolean backup, boolean[] include, boolean kit, boolean wav) {
        if (active() || busy || pending != null) return;
        try {
            pending = makeExport(backup, include, kit, wav);
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, backup ? "Song.trkr" : "Patterns.trkrpack");
            owner.startActivityForResult(intent, SAVE_ARCHIVE);
        } catch (JSONException | android.content.ActivityNotFoundException failure) {
            pending = null;
            owner.toast("Cannot open the file picker");
        }
    }

    void loadSong() { openArchive(OPEN_SONG); }

    private void openArchive(int request) {
        if (active() || busy) return;
        boolean song = request == OPEN_SONG;
        String suffix = song ? ".trkr" : ".trkrpack";
        List<WebShare.Received> inbox = new ArrayList<>();
        if (share != null) {
            for (WebShare.Received file : share.received())
                if (file.name.toLowerCase(Locale.ROOT).endsWith(suffix)) inbox.add(file);
        }
        if (inbox.isEmpty()) { browseArchive(request); return; }
        String[] labels = inbox.stream().map(WebShare.Received::label).toArray(String[]::new);
        owner.dialog().setTitle(song ? "Load received song" : "Import received pattern pack")
            .setItems(labels, (d, i) -> result(request, Uri.fromFile(inbox.get(i).file)))
            .setNeutralButton("Browse device", (d, w) -> browseArchive(request))
            .setNegativeButton("Cancel", null).show();
    }

    private void browseArchive(int request) {
        try {
            owner.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE), request);
        } catch (android.content.ActivityNotFoundException failure) { owner.toast("No file picker"); }
    }

    void result(int request, Uri uri) {
        if (request == SAVE_TABLES) {
            Pattern snapshot = pendingTables;
            pendingTables = null;
            if (uri == null) return;
            if (snapshot == null) { owner.toast("Export interrupted. Export the tables again."); return; }
            busy = true;
            files.execute(() -> {
                try {
                    TableWorkbook.write(owner.getContentResolver().openOutputStream(uri, "wt"), snapshot);
                    complete("Tables saved");
                } catch (IOException | SecurityException failure) { complete("Export failed: " + failure.getMessage()); }
            });
            return;
        }
        if (request == OPEN_TABLES) {
            if (uri != null) importWorkbook(uri);
            return;
        }
        if (request == SAVE_ARCHIVE) {
            Export export = pending;
            pending = null;
            if (uri == null) return;
            if (export == null) { owner.toast("Save interrupted. Choose the save action again."); return; }
            busy = true;
            files.execute(() -> {
                try {
                    writeExport(owner.getContentResolver().openOutputStream(uri, "wt"), export);
                    complete("song".equals(export.manifest.optString("kind")) ? "Song saved" : "Pattern pack exported");
                } catch (IOException | SecurityException failure) { complete("Export failed: " + failure.getMessage()); }
            });
            return;
        }
        if (uri != null && (request == OPEN_SONG || request == OPEN_PACK))
            importArchive(uri, request == OPEN_SONG ? "song" : "pack");
    }

    private void importWorkbook(Uri uri) {
        if (busy || active()) return;
        busy = true;
        Pattern target = owner.pattern;
        int currentSize = target.gridSize();
        files.execute(() -> {
            try {
                TableWorkbook.Edit edit = TableWorkbook.read(owner.getContentResolver().openInputStream(uri), currentSize);
                ui.post(() -> {
                    busy = false;
                    if (owner.isFinishing() || owner.isDestroyed()) return;
                    owner.dialog().setTitle("Apply spreadsheet?")
                        .setMessage(edit.count + " table values in the working pattern · " + edit.size + " × " + edit.size)
                        .setPositiveButton("Apply tables", (d, w) -> {
                            if (owner.pattern != target || active()) { owner.toast("The working pattern changed"); return; }
                            edit.apply(target);
                            owner.tablesChanged();
                            owner.toast("Tables imported");
                        }).setNegativeButton("Cancel", null).show();
                });
            } catch (IOException | SecurityException failure) { complete("Import failed: " + failure.getMessage()); }
        });
    }

    private void importArchive(Uri uri, String expectedKind) {
        if (busy || active()) return;
        busy = true;
        Pattern template = new Pattern(owner.pattern);
        files.execute(() -> {
            ProjectArchive.Imported archive = null;
            try {
                archive = ProjectArchive.read(owner.getContentResolver().openInputStream(uri), owner.getCacheDir());
                String kind = archive.manifest.getString("kind");
                if (!kind.equals("song") && !kind.equals("pack")) throw new IOException("Unknown archive type");
                if (expectedKind != null && !expectedKind.equals(kind))
                    throw new IOException(expectedKind.equals("song") ? "Choose a TRKR song (.trkr)" : "Choose a pattern pack (.trkrpack)");
                ProjectLibrary project = ProjectLibrary.decode(archive.manifest, template);
                Pattern kit = archive.manifest.has("kit")
                    ? Pattern.fromSnapshot(template, archive.manifest.getString("kit")) : null;
                if (kit != null) kit.setMutes(archive.manifest.optInt("mutes", 0));
                Pattern draft = kind.equals("song")
                    ? Pattern.fromSnapshot(template, archive.manifest.getString("draft")) : null;
                if (draft != null && kit == null) throw new IOException("Song kit is missing");
                if (draft != null) {
                    project.readWarpRefs(archive.manifest.optJSONArray("draftWarpRefs"), draft);
                    draft.warpBypass = ProjectLibrary.readWarpBypass(archive.manifest, "draftWarpBypass");
                }
                ProjectArchive.Imported ready = archive;
                ui.post(() -> {
                    if (owner.isFinishing() || owner.isDestroyed()) { ready.discard(); return; }
                    confirmImport(ready, project, kit, draft);
                });
            } catch (IOException | JSONException | IllegalArgumentException | SecurityException failure) {
                if (archive != null) archive.discard();
                complete("Import failed: " + failure.getMessage());
            }
        });
    }

    private void confirmImport(ProjectArchive.Imported archive, ProjectLibrary project, Pattern kit, Pattern draft) {
        AlertDialog.Builder dialog;
        boolean[] restoring = {false};
        if (draft != null) {
            dialog = owner.dialog().setTitle("Load song?")
                .setMessage("Replace the current working pattern, pattern bank, kit and arrangement.")
                .setPositiveButton("Load song", (d, w) -> {
                    restoring[0] = true;
                    installKit(archive, project, kit, draft);
                });
        } else {
            if (project.patterns.size() + library.patterns.size() > ProjectLibrary.MAX_PATTERNS) {
                busy = false;
                archive.discard();
                owner.toast("There are too few free pattern slots");
                return;
            }
            int count = project.patterns.size();
            dialog = owner.dialog().setTitle("Import " + count + (count == 1 ? " pattern" : " patterns"))
                .setPositiveButton(kit == null ? "Import" : "Patterns only", (d, w) -> {
                    try {
                        library.mergePatterns(project);
                        save();
                    } catch (IOException failure) { owner.toast("Import failed: " + failure.getMessage()); }
                });
            if (kit != null) dialog.setNeutralButton("Use pack kit", (d, w) -> {
                restoring[0] = true;
                installKit(archive, project, kit, null);
            });
        }
        AlertDialog confirmation = dialog.setNegativeButton("Cancel", null).create();
        confirmation.setOnDismissListener(d -> {
            if (restoring[0]) return;
            archive.discard();
            busy = false;
        });
        confirmation.show();
    }

    private void installKit(ProjectArchive.Imported archive, ProjectLibrary project, Pattern kit, Pattern draft) {
        busy = true;
        files.execute(() -> {
            File[] installed = new File[Pattern.GROUPS];
            try {
                for (int g = 0; g < installed.length; ++g) {
                    if (archive.media[g] == null) continue;
                    File target = File.createTempFile("kit-" + Pattern.PADS[g] + "-", ".wav", owner.getFilesDir());
                    installed[g] = target;
                    try (java.io.InputStream in = new java.io.FileInputStream(archive.media[g]);
                         java.io.OutputStream out = new java.io.FileOutputStream(target)) {
                        byte[] buffer = new byte[16384];
                        for (int read; (read = in.read(buffer)) != -1;) out.write(buffer, 0, read);
                    }
                }
                ui.post(() -> {
                    busy = false;
                    if (owner.isDestroyed()) {
                        for (File wav : installed) if (wav != null) wav.delete();
                        return;
                    }
                    Pattern pattern = draft == null ? new Pattern(owner.pattern) : draft;
                    pattern.useKit(kit);
                    ProjectLibrary next = project;
                    if (draft == null) {
                        next = new ProjectLibrary();
                        next.patterns.addAll(library.patterns);
                        next.song.addAll(library.song);
                        next.warps.addAll(library.warps);
                        next.defaultWarp = library.defaultWarp;
                        next.warpDraft = library.warpDraft;
                        next.loop = library.loop;
                        next.selected = library.selected;
                    }
                    try {
                        if (draft == null) next.mergePatterns(project);
                        String state = next.encode(true, null).toString();
                        library = next;
                        if (draft != null) {
                            cursor = scroll = warpPass = 0;
                            editorWarpId = SongWarps.OFF;
                            endWarpAudition();
                        }
                        owner.restoreProject(pattern, installed, archive.manifest.optInt("fileSlices", 0), STORAGE, state);
                        if (draft != null) owner.toast("Song loaded");
                    } catch (IOException | JSONException invalid) {
                        for (File wav : installed) if (wav != null) wav.delete();
                        owner.toast("Could not restore the project: " + invalid.getMessage());
                    }
                });
            } catch (IOException | SecurityException failure) {
                for (File wav : installed) if (wav != null) wav.delete();
                complete("Could not restore kit: " + failure.getMessage());
            } finally { archive.discard(); }
        });
    }

    private void complete(String message) {
        ui.post(() -> {
            busy = false;
            if (!owner.isDestroyed()) owner.toast(message);
        });
    }
}
