package com.s3g.trkr;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Handler;
import android.provider.DocumentsContract;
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
import java.net.Inet4Address;
import java.net.InetAddress;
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
import java.util.concurrent.Executors;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import org.json.JSONException;
import org.json.JSONObject;

final class SongDesk {
    static final int SAVE_ARCHIVE = 101, OPEN_SONG = 102, SAVE_TABLES = 104, OPEN_TABLES = 105, OPEN_PACK = 106;
    static final int CHOOSE_TRKR_FOLDER = 107;
    static final int VISIBLE_ROWS = 5;
    static final int PATTERNS = 0, KITS = 1, SONG = 2;
    private static final String STORAGE = "song-library.v1";
    private static final String DRAFT_STORAGE = "warp-drawing.v1";
    private static final String FOLDER_TREE = "trkr.folder.tree", FOLDER_ROOT = "trkr.folder.root";
    private static final ExecutorService RESAMPLE_FILES = Executors.newSingleThreadExecutor();
    private static final int[] NO_WARP = new int[0];
    private final TrkrActivity owner;
    private final SharedPreferences store;
    private final ExecutorService files;
    private final Handler ui;
    ProjectLibrary library = new ProjectLibrary();
    int cursor, scroll;
    private int serial, token, row = -1, queued = -1;
    private boolean ended, busy;
    private int songLaunch;
    private boolean startingSong, rewindingSong;
    private int view = PATTERNS, songBaseBpm;
    int warpPass;
    private String editorWarpId = SongWarps.OFF;
    private boolean patternDraft;
    private Pattern[] playingRows;
    private Export pending;
    private Pattern pendingTables;
    private WebShare share;
    private boolean shareStarting, folderOpening;
    private volatile SharedFolder folder;
    private boolean resampling, savingResample;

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
        String tree = store.getString(FOLDER_TREE, ""), root = store.getString(FOLDER_ROOT, "");
        if (!tree.isEmpty() && !root.isEmpty())
            folder = new SharedFolder(owner.getContentResolver(), Uri.parse(tree), Uri.parse(root));
        String stored = store.getString(STORAGE, "");
        if (!stored.isEmpty()) {
            try { library = ProjectLibrary.decode(new JSONObject(stored), owner.pattern); }
            catch (IOException | JSONException | IllegalArgumentException invalid) { owner.toast("Song library could not be read"); }
        }
        String drawing = store.getString(DRAFT_STORAGE, "");
        if (!drawing.isEmpty()) {
            try { library.warpDraft = SongWarps.decode(new JSONObject(drawing)); }
            catch (IOException | JSONException invalid) { owner.toast("Warp draft could not be read"); }
        }
    }

    static SharedPreferences.Editor writeLibrary(SharedPreferences.Editor editor, String state) {
        return editor.putString(STORAGE, state).remove(DRAFT_STORAGE);
    }

    void saveWarpDraft() {
        try { store.edit().putString(DRAFT_STORAGE, library.warpDraft.encode().toString()).apply(); }
        catch (JSONException failure) { owner.toast("Could not save the warp draft"); }
        if (patternDraft) refreshPatternWarp();
        owner.invalidateControls();
    }

    void save() {
        try { writeLibrary(store.edit(), library.encode(true, null).toString()).apply(); }
        catch (JSONException failure) { owner.toast("Could not save the song library"); }
        refreshPatternWarp();
        owner.invalidateControls();
    }

    String selectedLabel() {
        int i = library.index(library.selected);
        return i < 0 ? "WORKING GRID" : library.label(i);
    }

    String selectedKitLabel() {
        int i = library.index(library.selected);
        ProjectLibrary.Kit kit = i < 0 ? null : library.kit(library.patterns.get(i).kit);
        return kit == null ? "No kit assigned" : kit.name;
    }

    void chooseFactoryKit(boolean assign) {
        if (active() || busy) return;
        FactoryKits.Kit[] catalog = java.util.Arrays.stream(FactoryKits.catalog())
            .filter(kit -> owner.bankMode().accepts(kit.snapshot().sound)).toArray(FactoryKits.Kit[]::new);
        if (catalog.length == 0) { owner.toast("No factory kits for " + owner.bankMode().label); return; }
        String[] names = new String[catalog.length];
        for (int i = 0; i < names.length; ++i) names[i] = catalog[i].name;
        owner.dialog().setTitle("Factory kits").setItems(names, (d, which) -> {
            FactoryKits.Kit factory = catalog[which];
            DeckDialog detail = owner.dialog().setTitle(factory.name).setMessage(factory.details())
                .setNegativeButton("Back", (cancel, button) -> chooseFactoryKit(assign))
                .setNeutralButton("Audition", null)
                .setPositiveButton(assign ? "Assign" : "Load kit", (confirm, button) -> useFactoryKit(factory, assign)).show();
            owner.attachKitAudition(detail, factory.snapshot());
        }).setNegativeButton("Cancel", null).show();
    }

    private void useFactoryKit(FactoryKits.Kit factory, boolean assign) {
        ProjectLibrary.Kit kit = factory.snapshot();
        if (!owner.bankMode().accepts(kit.sound)) return;
        try {
            if (assign) {
                int index = library.index(library.selected);
                if (index < 0) return;
                kit = library.captureKit(kit.name, kit.sound, kit.sources, kit.cueMask, true);
                ProjectLibrary.Entry entry = library.patterns.get(index);
                library.patterns.set(index, new ProjectLibrary.Entry(entry.id, entry.name, entry.pattern, kit.id));
            }
            owner.loadKit(kit);
            save();
        } catch (IOException failure) { owner.toast(failure.getMessage()); }
    }

    void saveNamedKit() {
        if (active() || busy) return;
        EditText name = DeckStyle.input(owner);
        name.setSingleLine();
        name.setHint("Kit name");
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        owner.dialog().setTitle("Save kit").setView(name).setPositiveButton("Save", (d, w) -> {
            try {
                ProjectLibrary.Kit kit = captureKit(name.getText().toString(), false);
                save();
                owner.toast("Saved kit " + kit.name);
            } catch (IOException failure) { owner.toast(failure.getMessage()); }
        }).setNegativeButton("Cancel", null).show();
    }

    private ProjectLibrary.Kit captureKit(String name, boolean reuse) throws IOException {
        return library.captureKit(name, owner.pattern, sampleSources(), owner.fileSliceMask(), reuse);
    }

    void deleteUnusedKit() {
        if (active() || busy) return;
        ArrayList<ProjectLibrary.Kit> unused = new ArrayList<>();
        for (ProjectLibrary.Kit kit : library.kits)
            if (library.patterns.stream().noneMatch(entry -> entry.kit.equals(kit.id))) unused.add(kit);
        if (unused.isEmpty()) { owner.toast("All saved kits are assigned to patterns"); return; }
        String[] names = unused.stream().map(kit -> kit.name).toArray(String[]::new);
        owner.dialog().setTitle("Delete unused kit").setItems(names, (d, which) -> {
            ProjectLibrary.Kit kit = unused.get(which);
            owner.dialog().setTitle("Delete " + kit.name + "?").setPositiveButton("Delete", (confirm, button) -> {
                library.kits.remove(kit);
                save();
            }).setNegativeButton("Cancel", null).show();
        }).setNegativeButton("Cancel", null).show();
    }

    void chooseSavedKit(boolean assign) {
        if (active() || busy) return;
        int index = library.index(library.selected);
        if (assign && index < 0) { owner.toast("Save or load a pattern first"); return; }
        ArrayList<ProjectLibrary.Kit> compatible = new ArrayList<>();
        for (ProjectLibrary.Kit kit : library.kits)
            if (owner.bankMode().accepts(kit.sound)) compatible.add(kit);
        if (!assign && compatible.isEmpty()) { owner.toast("No saved kits for " + owner.bankMode().label); return; }
        int offset = assign ? 2 : 0;
        String[] names = new String[compatible.size() + offset];
        if (assign) {
            names[0] = "Current sound edits";
            names[1] = "Factory kits";
        }
        for (int i = 0; i < compatible.size(); ++i) names[i + offset] = compatible.get(i).name;
        owner.dialog().setTitle(assign ? "Assign kit to " + library.label(index) : "Load kit")
            .setItems(names, (dialog, which) -> {
                if (assign && which == 1) { chooseFactoryKit(true); return; }
                try {
                    boolean edited = assign && which == 0;
                    ProjectLibrary.Entry selected = assign ? library.patterns.get(index) : null;
                    ProjectLibrary.Kit kit = edited ? captureKit(selected.name + " kit", true)
                        : compatible.get(which - offset);
                    if (!edited) {
                        showKitDetail(kit, assign, () -> chooseSavedKit(assign));
                        return;
                    }
                    library.patterns.set(index, new ProjectLibrary.Entry(selected.id, selected.name, selected.pattern, kit.id));
                    save();
                } catch (IOException failure) { owner.toast(failure.getMessage()); }
            }).setNegativeButton("Cancel", null).show();
    }

    void auditionKit() {
        if (active() || busy) return;
        int index = library.index(library.selected);
        ProjectLibrary.Kit kit = index < 0 ? null : library.kit(library.patterns.get(index).kit);
        if (kit != null && owner.bankMode().accepts(kit.sound)) showKitDetail(kit, false, null);
        else owner.dialog().setTitle("Audition a kit")
            .setItems(new String[]{"Factory kits", "Saved kits"}, (d, choice) -> {
                if (choice == 0) chooseFactoryKit(false);
                else chooseSavedKit(false);
            }).setNegativeButton("Cancel", null).show();
    }

    private void showKitDetail(ProjectLibrary.Kit kit, boolean assign, Runnable back) {
        int index = library.index(library.selected);
        DeckDialog prompt = owner.dialog().setTitle(kit.name)
            .setMessage("Audition the kit with a short phrase.")
            .setNeutralButton("Audition", null)
            .setNegativeButton(back == null ? "Close" : "Back", back == null ? null : (d, button) -> back.run())
            .setPositiveButton(assign ? "Assign" : "Load kit", (d, button) -> {
                if (assign && index >= 0 && index < library.patterns.size()) {
                    ProjectLibrary.Entry entry = library.patterns.get(index);
                    library.patterns.set(index, new ProjectLibrary.Entry(entry.id, entry.name, entry.pattern, kit.id));
                }
                owner.loadKit(kit);
                save();
            }).show();
        owner.attachKitAudition(prompt, kit);
    }

    boolean active() { return token != 0; }
    int view() { return view; }
    boolean arrangement() { return view == SONG; }

    void selectView(int value) {
        if (value == view || active() && value != SONG) return;
        if (startingSong && value != SONG) stop();
        view = value;
        owner.invalidateControls();
    }

    void moveView(int direction) {
        selectView(Math.max(PATTERNS, Math.min(KITS, view + direction)));
    }

    boolean ended() { return ended; }
    boolean startingSong() { return startingSong; }
    boolean busy() { return busy; }

    void play() {
        if (active() && ended) {
            rewind();
            owner.audio.playing = true;
            owner.invalidateControls();
        } else if (!active() || !owner.audio.playing) togglePlay();
    }

    void pause() {
        if (active() && owner.audio.playing) togglePlay();
    }

    void rewind() {
        if (!active()) {
            moveCursor(0);
            return;
        }
        owner.audio.rewindSong();
        rewindingSong = true;
        row = queued = -1;
        ended = false;
        moveCursor(0);
        owner.resetSongReadout();
    }

    void stop() {
        if (startingSong) {
            songLaunch++;
            startingSong = false;
        }
        if (active()) exit();
        moveCursor(0);
    }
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
        if (rewindingSong && (finished || nextRow > 0 || nextQueue >= 0)) return;
        rewindingSong = false;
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
        if (active() && ended) {
            play();
            return;
        }
        if (active()) {
            owner.audio.playing = !owner.audio.playing;
            if (!owner.audio.playing) owner.audio.midi.silence();
            owner.invalidateControls();
            return;
        }
        if (library.song.isEmpty()) { owner.toast("Add a row in Project → Song"); return; }
        owner.cancelWorkingLoad();
        int launch = ++songLaunch;
        ArrayList<String> ids = new ArrayList<>();
        ArrayList<Pattern> bank = new ArrayList<>();
        ArrayList<ProjectLibrary.Kit> kits = new ArrayList<>();
        HashMap<String, Integer> availableWarps = new HashMap<>();
        ArrayList<int[]> warps = new ArrayList<>();
        Pattern[] visuals = new Pattern[library.song.size()];
        int rowWords = 7 + Pattern.GROUPS;
        boolean hasLoops = false;
        int[] rows = new int[rowWords * library.song.size()];
        int projectTempo = owner.pattern.tempo();
        for (int i = 0; i < library.song.size(); ++i) {
            ProjectLibrary.Row entry = library.song.get(i);
            int found = ids.indexOf(entry.pattern);
            if (found < 0) {
                ProjectLibrary.Entry saved = library.patterns.get(library.index(entry.pattern));
                Pattern p = new Pattern(saved.pattern);
                ProjectLibrary.Kit kit = library.kit(saved.kit);
                if (kit == null) p.useKit(owner.pattern);
                else {
                    if (!owner.bankMode().accepts(kit.sound)) {
                        owner.toast("Kit " + kit.name + " uses engines outside " + owner.bankMode().label);
                        return;
                    }
                    p.copyKit(kit.sound);
                }
                p.setTempo(projectTempo);
                found = ids.size();
                ids.add(entry.pattern);
                bank.add(p);
                kits.add(kit);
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
            rows[start + 5 + Pattern.GROUPS] = entry.loopStartTicks();
            rows[start + 6 + Pattern.GROUPS] = entry.loopTicks();
            hasLoops |= entry.loops();
        }
        int[][] words = new int[bank.size()][];
        for (int i = 0; i < bank.size(); ++i) words[i] = bank.get(i).values;
        int[][] warpPlans = warps.toArray(new int[0][]);
        int kitWords = Pattern.GROUPS + 1;
        int[] sampleSlots = new int[kits.size() * kitWords];
        java.util.Arrays.fill(sampleSlots, -1);
        int nextToken = ++serial;
        boolean loop = library.loop;
        if (!hasLoops && kits.stream().allMatch(kit -> kit == null)) {
            long prepared = TrkrAudio.prepareSong(words, rows, warpPlans, sampleSlots, new long[0],
                nextToken, loop, owner.audio.sampleRate());
            playPreparedSong(prepared, nextToken, visuals, projectTempo);
            return;
        }
        busy = startingSong = true;
        owner.audio.playing = false;
        owner.audio.midi.silence();
        owner.invalidateControls();
        files.execute(() -> {
            ArrayList<Long> samples = new ArrayList<>();
            HashMap<String, Integer> loaded = new HashMap<>();
            int missing = 0, rate = owner.audio.sampleRate();
            for (int p = 0; p < kits.size(); ++p) {
                ProjectLibrary.Kit kit = kits.get(p);
                if (kit == null) continue;
                sampleSlots[p * kitWords] = kit.sound.mutedGroups();
                for (int g = 0; g < Pattern.GROUPS; ++g) {
                    String source = kit.sources[g];
                    if (source.isEmpty() || !Pattern.usesSample(kit.sound.group(g, 0))) continue;
                    boolean cues = (kit.cueMask & (1 << g)) != 0;
                    int sensitivity = owner.transientSensitivity(g, source);
                    String key = (cues ? "cues:" : "plain:") + sensitivity + ":" + source;
                    Integer slot = loaded.get(key);
                    if (slot == null) {
                        slot = -1;
                        try {
                            long audio = owner.prepareKitSample(source, cues, rate, sensitivity);
                            if (audio != 0) {
                                slot = samples.size();
                                samples.add(audio);
                            }
                        } catch (IOException | SecurityException inaccessible) {
                            android.util.Log.w("TRKR", "Song kit WAV is unavailable", inaccessible);
                        }
                        if (slot == -1) ++missing;
                        loaded.put(key, slot);
                    }
                    sampleSlots[p * kitWords + 1 + g] = slot;
                }
            }
            long[] handles = new long[samples.size()];
            for (int i = 0; i < samples.size(); ++i) handles[i] = samples.get(i);
            int unavailable = missing;
            long prepared = TrkrAudio.prepareSong(words, rows, warpPlans, sampleSlots, handles, nextToken, loop, rate);
            if (prepared == 0) for (long handle : handles) TrkrAudio.discardSample(handle);
            ui.post(() -> {
                busy = false;
                startingSong = false;
                if (launch != songLaunch || owner.isDestroyed() || !owner.isVisible()) {
                    TrkrAudio.releaseSong(prepared);
                    owner.invalidateControls();
                    return;
                }
                playPreparedSong(prepared, nextToken, visuals, projectTempo);
                if (active() && unavailable > 0) owner.toast("Some kit WAVs need to be relinked");
            });
        });
    }

    private void playPreparedSong(long prepared, int nextToken, Pattern[] visuals, int tempo) {
        if (prepared == 0) { owner.toast("Song could not be prepared"); return; }
        owner.audio.startSong(prepared, library.loop);
        rewindingSong = false;
        token = nextToken;
        songBaseBpm = tempo;
        view = SONG;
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
        rewindingSong = false;
        playingRows = null;
        row = queued = -1;
        ended = false;
        owner.audio.leaveSong();
        owner.resetSongReadout();
    }

    void savePattern() {
        if (active() || busy) return;
        if (library.patterns.size() >= ProjectLibrary.MAX_PATTERNS) { owner.toast("Pattern bank is full"); return; }
        EditText name = DeckStyle.input(owner);
        name.setSingleLine();
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        name.setHint("Pattern name");
        owner.dialog().setTitle("Save new pattern").setView(name)
            .setPositiveButton("Save", (d, w) -> {
                try {
                    String label = name.getText().toString();
                    ProjectLibrary.Kit kit = captureKit(label.trim().isEmpty() ? "Pattern kit" : label + " kit", true);
                    library.selected = library.add(label, owner.pattern, kit.id).id;
                    save();
                } catch (IOException failure) { owner.toast(failure.getMessage()); }
            }).setNegativeButton("Cancel", null).show();
    }

    void update() {
        if (active() || busy) return;
        int index = library.index(library.selected);
        if (index < 0) { owner.toast("Save or load a pattern first"); return; }
        ProjectLibrary.Entry current = library.patterns.get(index);
        owner.dialog().setTitle("Update " + library.label(index) + "?")
            .setMessage("Save the working grid and current kit to this pattern.")
            .setPositiveButton("Update", (d, w) -> {
                try {
                    ProjectLibrary.Kit kit = captureKit(current.name + " kit", true);
                    library.patterns.set(index, new ProjectLibrary.Entry(current.id, current.name, new Pattern(owner.pattern), kit.id));
                    save();
                } catch (IOException failure) { owner.toast(failure.getMessage()); }
            }).setNegativeButton("Cancel", null).show();
    }

    private String[] labels() {
        String[] labels = new String[library.patterns.size()];
        for (int i = 0; i < labels.length; ++i) labels[i] = library.label(i);
        return labels;
    }

    ProjectLibrary.Entry selectedPattern() {
        int index = library.index(library.selected);
        return index < 0 ? null : library.patterns.get(index);
    }

    void loadPattern() {
        if (active() || busy) return;
        if (library.patterns.isEmpty()) { owner.toast("No saved patterns. Use Save Pattern first."); return; }
        owner.dialog().setTitle("Load pattern").setItems(labels(), (d, i) -> {
            ProjectLibrary.Entry entry = library.patterns.get(i);
            owner.loadPattern(entry.pattern, library.kit(entry.kit), entry.name, () -> {
                if (library.index(entry.id) >= 0) library.selected = entry.id;
                patternDraft = false;
                save();
            });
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
                    EditText name = DeckStyle.input(owner);
                    name.setSingleLine();
                    name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
                    name.setText(entry.name);
                    owner.dialog().setTitle("Rename pattern").setView(name).setPositiveButton("Rename", (f, w) -> {
                        String result = name.getText().toString().trim();
                        if (result.isEmpty()) return;
                        library.patterns.set(i, new ProjectLibrary.Entry(entry.id, result, entry.pattern, entry.kit));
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
        DeckChoice patterns = owner.tableChoice(fields, "Pattern", labels(), library.index(old.pattern));
        String[] bars = numbers(ProjectLibrary.MAX_BARS, " bars");
        String[] repeats = numbers(ProjectLibrary.MAX_REPEATS, " repeats");
        bars[0] = "1 bar";
        repeats[0] = "1 repeat";
        DeckChoice span = owner.tableChoice(fields, "Span", bars, old.bars - 1);
        DeckChoice repeat = owner.tableChoice(fields, "Repeats", repeats, old.repeats - 1);
        ScrollView scroll = new ScrollView(owner);
        scroll.addView(fields);
        DeckDialog prompt = owner.dialog().setTitle("Song row " + (index + 1)).setView(scroll)
            .setPositiveButton("Apply", null)
            .setNeutralButton("Remove row", (d, w) -> {
                if (!canChangeRow(index, old)) return;
                library.song.remove(index);
                moveCursor(index);
                save();
            }).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            if (!canChangeRow(index, old)) return;
            String id = library.patterns.get(patterns.selected()).id;
            int barsSelected = span.selected() + 1;
            ProjectLibrary.Row row = new ProjectLibrary.Row(id, barsSelected, repeat.selected() + 1,
                old.bpm, old.warp);
            if (id.equals(old.pattern)) row = row.withLoop(old.loopIn, old.loopOut);
            setRow(index, row);
            prompt.dismiss();
        });
    }

    void chooseRowLoop(int index) {
        if (active() || busy || index < 0 || index >= library.song.size()) return;
        moveCursor(index);
        ProjectLibrary.Row row = library.song.get(index);
        int patternIndex = library.index(row.pattern);
        Pattern source = library.patterns.get(patternIndex).pattern;
        int ticks = 0;
        for (int g = 0; g < Pattern.GROUPS; ++g) ticks = Math.max(ticks, source.loopTicks(0, g));
        int step = Pattern.PPQN / 4;
        int longest = Math.min(ProjectLibrary.MAX_LOOP_STEP, (ticks + step - 1) / step);
        int limit = Math.max(row.loopOut, Math.max(longest, row.bars * ProjectLibrary.STEPS_PER_BAR));

        LinearLayout fields = new LinearLayout(owner);
        fields.setOrientation(LinearLayout.VERTICAL);
        TextView range = DeckStyle.label(owner);
        range.setText(library.label(patternIndex) + "  ·  Steps 1–" + limit + "\n"
            + "Each step is a sixteenth note. The row still plays for " + row.bars + "B ×" + row.repeats + ".");
        fields.addView(range);
        TextView inLabel = DeckStyle.label(owner);
        TextView outLabel = DeckStyle.label(owner);
        android.widget.SeekBar in = DeckStyle.slider(owner);
        android.widget.SeekBar out = DeckStyle.slider(owner);
        in.setMax(limit - 1);
        out.setMax(limit - 1);
        in.setKeyProgressIncrement(1);
        out.setKeyProgressIncrement(1);
        in.setProgress(row.loops() ? row.loopIn - 1 : 0);
        out.setProgress(row.loops() ? row.loopOut - 1 : limit - 1);
        fields.addView(inLabel);
        fields.addView(in);
        fields.addView(outLabel);
        fields.addView(out);
        labelLoopPoint(in, inLabel, "IN");
        labelLoopPoint(out, outLabel, "OUT");
        in.setOnSeekBarChangeListener(loopPointListener(inLabel, "IN", out, true));
        out.setOnSeekBarChangeListener(loopPointListener(outLabel, "OUT", in, false));

        owner.dialog().setTitle("Row " + (index + 1) + " loop").setView(fields)
            .setPositiveButton("Set loop", (d, w) -> {
                if (canChangeRow(index, row)) setRow(index, row.withLoop(in.getProgress() + 1, out.getProgress() + 1));
            }).setNeutralButton("Loop off", (d, w) -> {
                if (canChangeRow(index, row)) setRow(index, row.withLoop(0, 0));
            }).setNegativeButton("Cancel", null).show();
    }

    private static void labelLoopPoint(android.widget.SeekBar slider, TextView label, String name) {
        int step = slider.getProgress();
        String text = name + "  " + (step + 1) + "    " + (step / 16 + 1) + "." + (step / 4 % 4 + 1) + "." + (step % 4 + 1);
        label.setText(text);
        slider.setContentDescription(text);
    }

    private static android.widget.SeekBar.OnSeekBarChangeListener loopPointListener(
            TextView label, String name, android.widget.SeekBar other, boolean start) {
        return new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar slider, int value, boolean fromUser) {
                if (fromUser && (start ? value > other.getProgress() : value < other.getProgress())) other.setProgress(value);
                labelLoopPoint(slider, label, name);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar slider) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar slider) {}
        };
    }

    private EditText tempoInput(int bpm) {
        EditText field = DeckStyle.input(owner);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setHint("Project (" + owner.pattern.tempo() + " BPM)");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        if (bpm != 0) field.setText(Integer.toString(bpm));
        return field;
    }

    private void applyTempoOnDone(EditText field, DeckDialog prompt) {
        field.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            prompt.getButton(DeckDialog.BUTTON_POSITIVE).performClick();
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
        DeckDialog prompt = owner.dialog().setTitle("Row " + (index + 1) + " BPM").setView(field)
            .setPositiveButton("Apply", null)
            .setNeutralButton("Use project BPM", (d, w) -> {
                if (canChangeRow(index, row))
                    setRow(index, row.withTempo(0));
            }).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int bpm = readTempo(field);
            if (bpm < 0 || !canChangeRow(index, row)) return;
            setRow(index, row.withTempo(bpm));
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
                    setRow(index, row.withWarp(warpRef(true, which)));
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

    int[][] patternWarpOffsets(Pattern pattern, boolean includeDraft) {
        int[][] offsets = new int[Pattern.GROUPS + 1][];
        for (int i = 0; i < offsets.length; ++i) {
            ProjectLibrary.Warp saved = resolveWarp(pattern.warpRefs[i]);
            SongWarps warp = i == 0 && includeDraft && patternDraft ? library.warpDraft
                : saved == null ? null : saved.shape;
            offsets[i] = warp == null ? NO_WARP : warp.offsets(warp.cycleTicks(pattern));
        }
        return offsets;
    }

    void refreshPatternWarp() {
        owner.audio.changePatternWarps(patternWarpOffsets(owner.pattern, true), owner.pattern.warpBypass);
    }

    boolean auditioningWarp() { return patternDraft; }

    void toggleWarpAudition() {
        if (active() || busy) return;
        patternDraft = !patternDraft;
        refreshPatternWarp();
        owner.invalidateControls();
    }

    void endWarpAudition() {
        patternDraft = false;
    }

    void chooseHeadWarp(int head) { chooseTimingWarp(head + 1, "Head " + Pattern.PADS[head], false); }

    void choosePatternWarp() { chooseTimingWarp(0, "Pattern", true); }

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
        EditText field = DeckStyle.input(owner);
        field.setSingleLine();
        field.setHint("Warp name");
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(36)});
        ProjectLibrary.Warp previous = resolveWarp(editorWarpId);
        if (previous != null) field.setText(previous.name);
        SongWarps draft = new SongWarps(library.warpDraft);
        DeckDialog prompt = owner.dialog().setTitle("Save warp").setView(field)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        prompt.show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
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
        DeckDialog prompt = owner.dialog().setTitle("Warp cycle").setView(fields)
            .setNegativeButton("Cancel", null).create();
        addCycleChoices(fields, prompt, "Follow rhythm head", 6, 4);
        addCycleChoices(fields, prompt, "Fixed cycle", 0, 3);
        addCycleChoices(fields, prompt, null, 3, 3);
        prompt.show();
    }

    private void addCycleChoices(LinearLayout fields, DeckDialog prompt, String heading, int start, int count) {
        if (heading != null) {
            TextView label = DeckStyle.label(owner);
            label.setText(PanelView.caps(heading));
            label.setTextColor(PanelView.DIM);
            label.setPadding(0, DeckStyle.dp(owner, 10), 0, DeckStyle.dp(owner, 4));
            fields.addView(label);
        }
        LinearLayout row = new LinearLayout(owner);
        for (int i = start; i < start + count; ++i) {
            int value = SongWarps.CYCLES[i];
            RadioButton choice = new RadioButton(owner);
            DeckStyle.styleButton(choice, false);
            choice.setButtonDrawable(DeckStyle.checkMark(owner));
            choice.setButtonTintList(null);
            choice.setText(SongWarps.cycleLabel(value));
            choice.setChecked(library.warpDraft.cycle() == value);
            choice.setOnClickListener(button -> {
                if (!active() && !busy) {
                    library.warpDraft.setCycle(value);
                    saveWarpDraft();
                }
                prompt.dismiss();
            });
            LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > start) space.setMarginStart(DeckStyle.dp(owner, 5));
            row.addView(choice, space);
        }
        fields.addView(row);
    }

    void chooseWarpType() {
        if (active() || busy) return;
        int pass = warpPass;
        SongWarps draft = library.warpDraft;
        owner.dialog().setTitle("Transform type").setSingleChoiceItems(SongWarps.TYPES, draft.value(pass, SongWarps.TYPE), (d, which) -> {
            updateWarpField(draft, pass, SongWarps.TYPE, which);
            d.dismiss();
        }).setNegativeButton("Cancel", null).show();
    }

    void updateWarpField(SongWarps draft, int pass, int field, int value) {
        if (active() || busy || library.warpDraft != draft) return;
        draft.set(pass, field, value);
        saveWarpDraft();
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
        if (library.song.isEmpty()) return;
        library.loop = !library.loop;
        if (active()) owner.audio.setSongLoop(library.loop);
        save();
        owner.invalidateControls();
    }

    private void generate(boolean euclidean) {
        if (active() || busy) return;
        int count = Math.min(4, ProjectLibrary.MAX_PATTERNS - library.patterns.size());
        if (count == 0) { owner.toast("Pattern bank is full"); return; }
        String kit;
        try { kit = captureKit("Variation kit", true).id; }
        catch (IOException failure) { owner.toast(failure.getMessage()); return; }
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
            library.add((euclidean ? "Euclid " : "Variation ") + (library.patterns.size() + 1), variation, kit);
        }
        save();
        owner.toast(count + " variations added to the bank");
    }

    void importPatterns() { openArchive(OPEN_PACK); }

    void openWorkbook(boolean export) {
        if (active() || busy) return;
        if (!export) {
            if (folder != null) {
                browseFolder("Import tables", entry -> entry.hasExtension(".xlsx"), entry -> importWorkbook(entry.uri),
                    () -> pickWorkbook(false));
            } else pickWorkbook(false);
            return;
        }
        pickWorkbook(true);
    }

    private void pickWorkbook(boolean export) {
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
            .setType(TableWorkbook.MIME).addCategory(Intent.CATEGORY_OPENABLE);
        if (export) {
            pendingTables = new Pattern(owner.pattern);
            intent.putExtra(Intent.EXTRA_TITLE, TableWorkbook.NAME);
        }
        try { owner.startActivityForResult(initialFolder(intent), export ? SAVE_TABLES : OPEN_TABLES); }
        catch (android.content.ActivityNotFoundException unavailable) {
            pendingTables = null;
            owner.toast("No file picker");
        }
    }

    Intent initialFolder(Intent intent) {
        SharedFolder current = folder;
        if (current != null) intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, current.root);
        return intent;
    }

    SharedFolder captureFolder() { return folder; }

    void openTrkrFolder() {
        if (active() || busy || folderOpening) return;
        if (folder == null) chooseTrkrFolder();
        else browseFolder(SharedFolder.NAME, SharedFolder.Entry::supported, this::openFolderFile, null);
    }

    private File pendingResample() { return new File(owner.getFilesDir(), "resample-pending.wav"); }

    String resampleLabel() {
        if (resampling) return "Stop rec";
        if (savingResample) return "Saving";
        return pendingResample().isFile() ? "Save take" : "Resample";
    }

    boolean resampling() { return resampling; }

    void toggleResample() {
        if (savingResample) return;
        if (resampling) {
            owner.audio.stopResample();
            return;
        }
        SharedFolder destination = folder;
        if (destination == null) {
            chooseTrkrFolder();
            return;
        }
        if (pendingResample().isFile()) {
            saveResample(destination, null);
            return;
        }
        resampling = owner.audio.beginResample(take -> {
            resampling = false;
            if (take.empty()) {
                if (!owner.isDestroyed()) owner.toast("No audio captured");
                owner.invalidateControls();
            } else saveResample(destination, take);
        });
        if (!resampling) owner.toast("Waiting for audio output");
        owner.invalidateControls();
    }

    private void saveResample(SharedFolder destination, ResampleTake take) {
        savingResample = true;
        if (!owner.isDestroyed()) owner.invalidateControls();
        File pending = pendingResample();
        RESAMPLE_FILES.execute(() -> {
            String message;
            try {
                if (take != null) {
                    File staged = File.createTempFile("resample-", ".wav", pending.getParentFile());
                    try {
                        take.write(staged);
                        java.nio.file.Files.move(staged.toPath(), pending.toPath());
                    } finally {
                        java.nio.file.Files.deleteIfExists(staged.toPath());
                    }
                }
                java.text.SimpleDateFormat clock = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT);
                String name = "Resample " + clock.format(new java.util.Date(pending.lastModified())) + ".wav";
                destination.save(pending, name, "Resamples");
                java.nio.file.Files.deleteIfExists(pending.toPath());
                message = "Saved in s3g TRKR / Resamples";
            } catch (IOException | RuntimeException failure) {
                message = pending.isFile() ? "Could not copy the WAV. Use Save take to retry." : "Could not write the resample WAV.";
            }
            String status = message;
            ui.post(() -> {
                savingResample = false;
                if (!owner.isDestroyed()) {
                    owner.toast(status);
                    owner.invalidateControls();
                }
            });
        });
    }

    private void chooseTrkrFolder() {
        if (folderOpening || shareStarting) return;
        owner.dialog().setTitle("TRKR folder")
            .setMessage("Choose Documents to create an s3g TRKR folder there, or select an existing s3g TRKR folder.")
            .setPositiveButton("Choose folder", (d, w) -> {
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                if (folder == null)
                    intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                        DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents"));
                try { owner.startActivityForResult(initialFolder(intent), CHOOSE_TRKR_FOLDER); }
                catch (android.content.ActivityNotFoundException unavailable) { owner.toast("No folder picker"); }
            }).setNegativeButton("Cancel", null).show();
    }

    void folderResult(Intent data) {
        if (data == null || data.getData() == null || folderOpening) return;
        Uri tree = data.getData();
        int access = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        if ((data.getFlags() & access) != access) {
            owner.toast("Choose a folder that TRKR can read and write");
            return;
        }
        try { owner.getContentResolver().takePersistableUriPermission(tree, access); }
        catch (SecurityException failure) {
            owner.toast("Android Files did not grant lasting access");
            return;
        }

        folderOpening = true;
        WebShare session = share;
        files.execute(() -> {
            try {
                SharedFolder selected = SharedFolder.choose(owner.getContentResolver(), tree);
                store.edit().putString(FOLDER_TREE, tree.toString()).putString(FOLDER_ROOT, selected.root.toString()).apply();
                folder = selected;
                if (session != null) session.useFolder(selected);
                boolean stillStaged = session != null && !session.received().isEmpty();
                ui.post(() -> {
                    folderOpening = false;
                    if (owner.isDestroyed()) return;
                    owner.invalidateControls();
                    if (stillStaged) owner.toast("Some files are still in Received files");
                    openTrkrFolder();
                });
            } catch (IOException | RuntimeException failure) {
                ui.post(() -> {
                    folderOpening = false;
                    if (!owner.isDestroyed()) owner.toast("Could not open the TRKR folder. " + failure.getMessage());
                });
            }
        });
    }

    private void browseFolder(String title, Predicate<SharedFolder.Entry> match,
                              Consumer<SharedFolder.Entry> open, Runnable browseDevice) {
        SharedFolder current = folder;
        if (current != null) browseFolder(current, current.root, title, match, open, browseDevice, null, false);
    }

    private void browseFolder(SharedFolder current, Uri directory, String title, Predicate<SharedFolder.Entry> match,
                              Consumer<SharedFolder.Entry> open, Runnable browseDevice, Runnable parent, boolean pickWav) {
        files.execute(() -> {
            try {
                List<SharedFolder.Entry> entries = current.list(directory);
                entries.removeIf(entry -> !entry.directory && !match.test(entry));
                ui.post(() -> {
                    if (owner.isDestroyed() || !owner.isVisible() || folder != current) return;
                    DeckDialog.Builder dialog = owner.dialog().setTitle(title)
                        .setNegativeButton(parent == null ? "Close" : "Back", (d, w) -> {
                            if (parent != null) parent.run();
                        });
                    if (browseDevice != null && (!pickWav || entries.isEmpty()))
                        dialog.setNeutralButton("Browse device", (d, w) -> browseDevice.run());
                    else if (browseDevice == null && parent == null)
                        dialog.setNeutralButton("Change folder", (d, w) -> chooseTrkrFolder());
                    if (entries.isEmpty()) {
                        dialog.setMessage("No matching files in this folder.").show();
                        return;
                    }
                    String[] names = entries.stream().map(entry -> entry.name + (entry.directory ? " /" : "")).toArray(String[]::new);
                    IntConsumer choose = which -> {
                        SharedFolder.Entry entry = entries.get(which);
                        if (entry.directory)
                            browseFolder(current, entry.uri, entry.name, match, open, browseDevice,
                                () -> browseFolder(current, directory, title, match, open, browseDevice, parent, pickWav), pickWav);
                        else open.accept(entry);
                    };
                    if (pickWav) showWavChoices(dialog, names, i -> entries.get(i).directory ? null : entries.get(i).uri,
                        choose, browseDevice);
                    else dialog.setItems(names, (d, which) -> choose.accept(which)).show();
                });
            } catch (IOException | RuntimeException failure) {
                ui.post(() -> {
                    if (owner.isDestroyed() || !owner.isVisible() || folder != current) return;
                    owner.dialog().setTitle("TRKR folder unavailable")
                        .setMessage("Choose the folder again in Android Files.")
                        .setPositiveButton("Choose folder", (d, w) -> chooseTrkrFolder())
                        .setNegativeButton("Close", null).show();
                });
            }
        });
    }

    private void openFolderFile(SharedFolder.Entry entry) {
        if (entry.hasExtension(".wav")) {
            String[] heads = new String[Pattern.GROUPS];
            for (int g = 0; g < heads.length; ++g) heads[g] = "Load into " + Pattern.PADS[g];
            DeckDialog prompt = owner.dialog().setTitle(entry.name).setItems(heads, (d, which) ->
                owner.loadSharedSample(which, entry.uri, entry.name))
                .setNeutralButton("Audition", null).setNegativeButton("Cancel", null).show();
            owner.attachWavAudition(prompt, () -> entry.uri);
        } else if (entry.hasExtension(".xlsx")) importWorkbook(entry.uri);
        else importArchive(entry.uri, entry.hasExtension(".trkr") ? "song" : "pack");
    }

    void webShareMenu() {
        if (active() || busy || shareStarting || folderOpening) return;
        if (share == null) {
            owner.dialog().setTitle("Web sharing")
                .setItems(new String[]{"Wi-Fi", "USB"}, (d, which) -> startShare(which == 0))
                .setNegativeButton("Cancel", null).show();
            return;
        }
        showShare();
    }

    private InetAddress wifiAddress() throws IOException {
        ConnectivityManager manager = owner.getSystemService(ConnectivityManager.class);
        if (manager != null) {
            for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
                if (capabilities == null || !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) continue;
                LinkProperties properties = manager.getLinkProperties(network);
                if (properties == null) continue;
                for (LinkAddress link : properties.getLinkAddresses()) {
                    InetAddress address = link.getAddress();
                    if (address instanceof Inet4Address && !address.isLinkLocalAddress() && !address.isLoopbackAddress())
                        return address;
                }
            }
        }
        throw new IOException("Connect the Thor to Wi-Fi and try again.");
    }

    private void startShare(boolean wifi) {
        shareStarting = true;
        files.execute(() -> {
            try {
                InetAddress address = wifi ? wifiAddress() : InetAddress.getByName("127.0.0.1");
                WebShare ready = new WebShare(owner.getAssets(), owner.getCacheDir(), address, this::download,
                    owner.recording::sharedTakes, folder);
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
        String instructions = share.wifi ? "Open " + share.url() + " on the same Wi-Fi network."
            : "Connect by USB and open the browser with scripts/usb-share.py.";
        int received = share.received().size();
        boolean usingFolder = folder != null;
        String destination = usingFolder ? "Uploads go to the s3g TRKR folder."
            : "Uploads go to Received files until you choose a TRKR folder.";
        owner.dialog().setTitle(share.wifi ? "Web sharing over Wi-Fi" : "Web sharing over USB")
            .setMessage(instructions + "\n\nPairing code " + share.code + "\n\n" + destination
                + (received > 0 || !usingFolder ? "\nReceived files: " + received : ""))
            .setNeutralButton("Stop sharing", (d, w) -> confirmStopShare())
            .setNegativeButton("Done", null)
            .setPositiveButton(usingFolder ? "TRKR folder" : "Files", (d, w) -> {
                if (usingFolder && received == 0) openTrkrFolder();
                else owner.dialog().setTitle("Transfer files")
                    .setItems(new String[]{usingFolder ? "TRKR folder" : "Choose TRKR folder", "Received files"},
                        (choice, i) -> { if (i == 0) openTrkrFolder(); else receivedFiles(); })
                    .setNegativeButton("Close", null).show();
            }).show();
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
        SharedFolder current = folder;
        if (current != null) {
            browseFolder(current, current.root, "Load WAV · " + Pattern.PADS[group], entry -> entry.hasExtension(".wav"),
                entry -> owner.loadSharedSample(group, entry.uri, entry.name), browseDevice, null, true);
            return;
        }
        List<WebShare.Received> wavs = new ArrayList<>();
        if (share != null) {
            for (WebShare.Received file : share.received()) if (file.wav()) wavs.add(file);
        }
        if (wavs.isEmpty()) {
            browseDevice.run();
            return;
        }
        String[] names = wavs.stream().map(WebShare.Received::label).toArray(String[]::new);
        showWavChoices(owner.dialog().setTitle("Received WAVs · " + Pattern.PADS[group])
                .setNegativeButton("Cancel", null), names, i -> Uri.fromFile(wavs.get(i).file), i -> {
            WebShare.Received received = wavs.get(i);
            owner.loadSharedSample(group, Uri.fromFile(received.file), received.name);
        }, browseDevice);
    }

    private void showWavChoices(DeckDialog.Builder builder, String[] names, IntFunction<Uri> source,
                                IntConsumer choose, Runnable browseDevice) {
        String[] labels = new String[names.length + 1];
        labels[0] = "Browse device…";
        System.arraycopy(names, 0, labels, 1, names.length);
        DeckDialog prompt = builder.setSingleChoiceItems(labels, -1, (d, which) -> {
            DeckDialog picker = (DeckDialog) d;
            owner.stopWavAudition();
            if (which == 0) {
                picker.dismiss();
                browseDevice.run();
            } else if (source.apply(which - 1) == null) {
                picker.dismiss();
                choose.accept(which - 1);
            } else {
                picker.enableButton(DeckDialog.BUTTON_NEUTRAL, true);
                picker.enableButton(DeckDialog.BUTTON_POSITIVE, true);
            }
        }).setNeutralButton("Audition", null)
            .setPositiveButton("Load", (d, w) -> choose.accept(((DeckDialog) d).checkedItem() - 1)).show();
        prompt.enableButton(DeckDialog.BUTTON_NEUTRAL, false);
        prompt.enableButton(DeckDialog.BUTTON_POSITIVE, false);
        owner.attachWavAudition(prompt, () -> {
            int index = prompt.checkedItem() - 1;
            return index < 0 ? null : source.apply(index);
        });
    }

    private void receivedFile(WebShare.Received received) {
        DeckDialog.Builder dialog = owner.dialog().setTitle(received.name)
            .setNeutralButton("Discard", (d, w) -> {
                WebShare current = share;
                files.execute(() -> current.discard(received));
            }).setNegativeButton("Cancel", null);
        if (received.wav()) {
            String[] heads = new String[Pattern.GROUPS];
            for (int g = 0; g < heads.length; ++g) heads[g] = "Load into " + Pattern.PADS[g];
            dialog.setItems(heads, (d, which) -> owner.loadSharedSample(which, Uri.fromFile(received.file), received.name));
            DeckDialog prompt = dialog.setNeutralButton("Audition", null).show();
            owner.attachWavAudition(prompt, () -> Uri.fromFile(received.file));
            return;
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

    void exportPatterns() {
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
                    new String[]{"Patterns only", "Patterns + kits", "Patterns + kits and WAVs"},
                    (choice, which) -> export(false, include, which > 0, which == 2))
                    .setNegativeButton("Cancel", null).show();
            }).setNegativeButton("Cancel", null).show();
    }

    private Export makeExport(boolean backup, boolean[] include, boolean kit, boolean wav) throws JSONException {
        ArrayList<String> sources = new ArrayList<>();
        if (wav) Collections.addAll(sources, sampleSources());
        JSONObject manifest = library.encode(backup, include, kit, uri -> {
            if (!wav || uri.isEmpty()) return "";
            int slot = sources.indexOf(uri);
            if (slot < 0) {
                slot = sources.size();
                sources.add(uri);
            }
            return "@" + slot;
        }).put("kind", backup ? "song" : "pack");
        if (kit) manifest.put("kit", owner.pattern.snapshot()).put("mutes", owner.pattern.mutedGroups())
            .put("fileSlices", owner.fileSliceMask());
        if (backup) manifest.put("draft", owner.pattern.snapshot())
            .put("draftWarpRefs", ProjectLibrary.encodeWarpRefs(owner.pattern))
            .put("draftWarpBypass", owner.pattern.warpBypass);
        if (wav && sources.size() > Pattern.GROUPS) manifest.put("kitSamples", sources.size() - Pattern.GROUPS);
        return new Export(manifest, wav, wav ? sources.toArray(new String[0]) : null);
    }

    private String[] sampleSources() {
        String[] sources = new String[Pattern.GROUPS];
        for (int g = 0; g < sources.length; ++g) sources[g] = owner.sampleUri(g);
        return sources;
    }

    private InputStream openSample(Export export, int group) throws IOException {
        String uri = export.media[group];
        return uri.isEmpty() ? null : owner.getContentResolver().openInputStream(Uri.parse(uri));
    }

    private void writeExport(OutputStream output, Export export) throws IOException {
        ProjectArchive.write(output, export.manifest, export.wav, g -> openSample(export, g));
    }

    void saveProjectFile() { export(true, null, true, true); }

    private void export(boolean backup, boolean[] include, boolean kit, boolean wav) {
        if (active() || busy || pending != null) return;
        try {
            pending = makeExport(backup, include, kit, wav);
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, backup ? "Song.trkr" : "Patterns.trkrpack");
            owner.startActivityForResult(initialFolder(intent), SAVE_ARCHIVE);
        } catch (JSONException | android.content.ActivityNotFoundException failure) {
            pending = null;
            owner.toast("Cannot open the file picker");
        }
    }

    void loadProjectFile() { openArchive(OPEN_SONG); }

    private void openArchive(int request) {
        if (active() || busy) return;
        boolean song = request == OPEN_SONG;
        String suffix = song ? ".trkr" : ".trkrpack";
        if (folder != null) {
            browseFolder(song ? "Load project" : "Import pattern pack", entry -> entry.hasExtension(suffix),
                entry -> result(request, entry.uri), () -> browseArchive(request));
            return;
        }
        List<WebShare.Received> inbox = new ArrayList<>();
        if (share != null) {
            for (WebShare.Received file : share.received())
                if (file.name.toLowerCase(Locale.ROOT).endsWith(suffix)) inbox.add(file);
        }
        if (inbox.isEmpty()) { browseArchive(request); return; }
        String[] labels = inbox.stream().map(WebShare.Received::label).toArray(String[]::new);
        owner.dialog().setTitle(song ? "Load received project" : "Import received pattern pack")
            .setItems(labels, (d, i) -> result(request, Uri.fromFile(inbox.get(i).file)))
            .setNeutralButton("Browse device", (d, w) -> browseArchive(request))
            .setNegativeButton("Cancel", null).show();
    }

    private void browseArchive(int request) {
        try {
            owner.startActivityForResult(initialFolder(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE)), request);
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
                    throw new IOException(expectedKind.equals("song") ? "Choose a TRKR project (.trkr)" : "Choose a pattern pack (.trkrpack)");
                ProjectLibrary project = ProjectLibrary.decode(archive.manifest, template);
                int slots = archive.media.length + archive.kitMedia.length;
                for (ProjectLibrary.Kit named : project.kits)
                    for (String source : named.sources) if (!source.isEmpty()) fileSlot(source, slots);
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
        DeckDialog.Builder dialog;
        boolean[] restoring = {false};
        if (draft != null) {
            dialog = owner.dialog().setTitle("Load project?")
                .setMessage("Replace the current working pattern, pattern bank, kit and arrangement.")
                .setPositiveButton("Load project", (d, w) -> {
                    restoring[0] = true;
                    installArchive(archive, project, kit, draft);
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
                .setPositiveButton("Import patterns", (d, w) -> {
                    restoring[0] = true;
                    installArchive(archive, project, null, null);
                });
            if (kit != null) dialog.setNeutralButton("Use pack kit", (d, w) -> {
                restoring[0] = true;
                installArchive(archive, project, kit, null);
            });
        }
        DeckDialog confirmation = dialog.setNegativeButton("Cancel", null).create();
        confirmation.setOnDismissListener(d -> {
            if (restoring[0]) return;
            archive.discard();
            busy = false;
        });
        confirmation.show();
    }

    private static int fileSlot(String source, int count) throws IOException {
        if (source.length() < 2 || source.charAt(0) != '@' || source.length() > 6)
            throw new IOException("Invalid archived kit WAV reference");
        int slot;
        try { slot = Integer.parseInt(source.substring(1)); }
        catch (NumberFormatException invalid) { throw new IOException("Invalid archived kit WAV reference", invalid); }
        if (slot < 0 || slot >= count) throw new IOException("Invalid archived kit WAV slot");
        return slot;
    }

    private void installArchive(ProjectArchive.Imported archive, ProjectLibrary project, Pattern kit, Pattern draft) {
        busy = true;
        files.execute(() -> {
            File[] installed = new File[archive.media.length + archive.kitMedia.length];
            try {
                boolean[] needed = new boolean[installed.length];
                if (kit != null) java.util.Arrays.fill(needed, 0, Pattern.GROUPS, true);
                for (ProjectLibrary.Kit named : project.kits)
                    for (String source : named.sources) if (!source.isEmpty()) needed[fileSlot(source, needed.length)] = true;
                for (int g = 0; g < installed.length; ++g) {
                    File media = g < Pattern.GROUPS ? archive.media[g] : archive.kitMedia[g - Pattern.GROUPS];
                    if (!needed[g] || media == null) continue;
                    File target = File.createTempFile("kit-", ".wav", owner.getFilesDir());
                    installed[g] = target;
                    java.nio.file.Files.move(media.toPath(), target.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                for (int i = 0; i < project.kits.size(); ++i) {
                    ProjectLibrary.Kit named = project.kits.get(i);
                    String[] sources = new String[Pattern.GROUPS];
                    for (int g = 0; g < sources.length; ++g) {
                        File wav = named.sources[g].isEmpty() ? null : installed[fileSlot(named.sources[g], installed.length)];
                        sources[g] = wav == null ? "" : Uri.fromFile(wav).toString();
                    }
                    project.kits.set(i, named.withSources(sources));
                }
                ui.post(() -> {
                    busy = false;
                    if (owner.isDestroyed()) {
                        for (File wav : installed) if (wav != null) wav.delete();
                        return;
                    }
                    Pattern pattern = draft == null ? new Pattern(owner.pattern) : draft;
                    if (kit != null) pattern.useKit(kit);
                    ProjectLibrary next = project;
                    if (draft == null) {
                        next = new ProjectLibrary();
                        next.patterns.addAll(library.patterns);
                        next.song.addAll(library.song);
                        next.warps.addAll(library.warps);
                        next.kits.addAll(library.kits);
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
                        if (kit != null)
                            owner.restoreProject(pattern, java.util.Arrays.copyOf(installed, Pattern.GROUPS),
                                archive.manifest.optInt("fileSlices", 0), state);
                        else {
                            writeLibrary(store.edit(), state).apply();
                            owner.invalidateControls();
                        }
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
