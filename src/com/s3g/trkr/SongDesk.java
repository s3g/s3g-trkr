package com.s3g.trkr;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.text.InputFilter;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.json.JSONException;
import org.json.JSONObject;

final class SongDesk {
    static final int SAVE_ARCHIVE = 101, OPEN_ARCHIVE = 102, SAVE_TABLES = 104, OPEN_TABLES = 105, VISIBLE_ROWS = 5;
    private static final String STORAGE = "song-library.v1";
    private final TrkrActivity owner;
    private final SharedPreferences store;
    private final ExecutorService files;
    private final Handler ui;
    ProjectLibrary library = new ProjectLibrary();
    int cursor, scroll;
    private int serial, token, row = -1, queued = -1;
    private boolean ended, busy;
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
        owner.invalidateControls();
    }

    String selectedLabel() {
        int i = library.index(library.selected);
        return i < 0 ? "WORKING PATTERN" : library.label(i);
    }

    boolean active() { return token != 0; }
    boolean ended() { return ended; }
    int activeRow() { return row; }
    int queuedRow() { return queued; }

    Pattern shownPattern() {
        return active() && playingRows != null ? playingRows[Math.max(0, row)] : owner.pattern;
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
        Pattern[] visuals = new Pattern[library.song.size()];
        int[] rows = new int[2 * library.song.size()];
        for (int i = 0; i < library.song.size(); ++i) {
            ProjectLibrary.Row entry = library.song.get(i);
            int found = ids.indexOf(entry.pattern);
            if (found < 0) {
                Pattern p = new Pattern(library.patterns.get(library.index(entry.pattern)).pattern);
                p.useKit(owner.pattern);
                p.setTempo(owner.pattern.tempo());
                found = ids.size();
                ids.add(entry.pattern);
                bank.add(p);
            }
            visuals[i] = bank.get(found);
            rows[i * 2] = found;
            rows[i * 2 + 1] = entry.bars * entry.repeats * Pattern.PPQN * 4;
        }
        int[][] words = new int[bank.size()][];
        for (int i = 0; i < bank.size(); ++i) words[i] = bank.get(i).values;
        int nextToken = ++serial;
        if (!owner.audio.startSong(words, rows, nextToken, library.loop)) {
            owner.toast("Song could not be prepared");
            return;
        }
        token = nextToken;
        playingRows = visuals;
        row = queued = -1;
        ended = false;
        reveal(0);
        owner.resetSongReadout();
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

    void saveNew() {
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
        if (index < 0) { saveNew(); return; }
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

    void bank() {
        if (active() || busy) return;
        if (library.patterns.isEmpty()) { saveNew(); return; }
        owner.dialog().setTitle("Load pattern").setItems(labels(), (d, i) -> {
            Pattern next = new Pattern(library.patterns.get(i).pattern);
            next.useKit(owner.pattern);
            next.setTempo(owner.pattern.tempo());
            library.selected = library.patterns.get(i).id;
            owner.loadPattern(next);
            save();
        }).setNeutralButton("Manage", (d, w) -> manageBank()).setNegativeButton("Cancel", null).show();
    }

    private void manageBank() {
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
        owner.dialog().setTitle("Song row " + (index + 1)).setView(fields)
            .setPositiveButton("Apply", (d, w) -> {
                String id = library.patterns.get(patterns.getSelectedItemPosition()).id;
                library.song.set(index, new ProjectLibrary.Row(id, span.getSelectedItemPosition() + 1,
                    repeat.getSelectedItemPosition() + 1));
                save();
            })
            .setNeutralButton("Remove row", (d, w) -> {
                library.song.remove(index);
                moveCursor(index);
                save();
            }).setNegativeButton("Cancel", null).show();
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

    void filesMenu() {
        if (active() || busy) return;
        owner.dialog().setTitle("Song and pattern files").setItems(
            new String[]{"Web sharing", "Export pattern pack", "Import pack or song", "Back up song",
                "Table spreadsheets", "Generate rhythm variations"},
            (d, which) -> {
                if (which == 0) webShareMenu();
                else if (which == 1) exportPatterns();
                else if (which == 2) openArchive();
                else if (which == 3) export(true, null, true, true);
                else if (which == 4) workbookMenu();
                else owner.dialog().setTitle("Generate rhythm variations")
                    .setItems(new String[]{"Weighted random", "Euclidean"}, (choice, method) -> generate(method == 1))
                    .setNegativeButton("Cancel", null).show();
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

    private void webShareMenu() {
        if (shareStarting) return;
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
            dialog.setPositiveButton("Import", (d, w) -> importArchive(Uri.fromFile(received.file)));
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
        if (backup) manifest.put("draft", owner.pattern.snapshot());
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

    private void export(boolean backup, boolean[] include, boolean kit, boolean wav) {
        try {
            pending = makeExport(backup, include, kit, wav);
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, backup ? "Song.trkr" : "Patterns.trkrpack");
            owner.startActivityForResult(intent, SAVE_ARCHIVE);
        } catch (JSONException | android.content.ActivityNotFoundException failure) { owner.toast("Cannot open the file picker"); }
    }

    private void openArchive() {
        try {
            owner.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE), OPEN_ARCHIVE);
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
            if (export == null) { owner.toast("Export interrupted. Open Files to try again."); return; }
            busy = true;
            files.execute(() -> {
                try {
                    writeExport(owner.getContentResolver().openOutputStream(uri, "wt"), export);
                    complete("Archive saved");
                } catch (IOException | SecurityException failure) { complete("Export failed: " + failure.getMessage()); }
            });
            return;
        }
        if (uri != null) importArchive(uri);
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

    private void importArchive(Uri uri) {
        busy = true;
        Pattern template = new Pattern(owner.pattern);
        files.execute(() -> {
            ProjectArchive.Imported archive = null;
            try {
                archive = ProjectArchive.read(owner.getContentResolver().openInputStream(uri), owner.getCacheDir());
                ProjectLibrary project = ProjectLibrary.decode(archive.manifest, template);
                String kind = archive.manifest.getString("kind");
                if (!kind.equals("song") && !kind.equals("pack")) throw new IOException("Unknown archive type");
                Pattern kit = archive.manifest.has("kit")
                    ? Pattern.fromSnapshot(template, archive.manifest.getString("kit")) : null;
                if (kit != null) kit.setMutes(archive.manifest.optInt("mutes", 0));
                Pattern draft = kind.equals("song")
                    ? Pattern.fromSnapshot(template, archive.manifest.getString("draft")) : null;
                if (draft != null && kit == null) throw new IOException("Song kit is missing");
                ProjectArchive.Imported ready = archive;
                ui.post(() -> {
                    busy = false;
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
        if (draft != null) {
            dialog = owner.dialog().setTitle("Open song backup?")
                .setMessage("Replace the current working pattern, pattern bank, kit and arrangement.")
                .setPositiveButton("Open song", (d, w) -> installKit(archive, project, kit, draft));
        } else {
            if (project.patterns.size() + library.patterns.size() > ProjectLibrary.MAX_PATTERNS) {
                archive.discard();
                owner.toast("There are too few free pattern slots");
                return;
            }
            dialog = owner.dialog().setTitle("Import " + project.patterns.size() + " patterns")
                .setPositiveButton("Patterns only", (d, w) -> {
                    merge(project);
                    archive.discard();
                    save();
                });
            if (kit != null) dialog.setNeutralButton("Use pack kit", (d, w) -> installKit(archive, project, kit, null));
        }
        dialog.setNegativeButton("Cancel", (d, w) -> archive.discard()).setOnCancelListener(d -> archive.discard()).show();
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
                        next.loop = library.loop;
                        next.selected = library.selected;
                        for (ProjectLibrary.Entry entry : project.patterns) next.add(entry.name, entry.pattern);
                    }
                    try {
                        String state = next.encode(true, null).toString();
                        library = next;
                        if (draft != null) cursor = scroll = 0;
                        owner.restoreProject(pattern, installed, archive.manifest.optInt("fileSlices", 0), STORAGE, state);
                    } catch (JSONException invalid) {
                        for (File wav : installed) if (wav != null) wav.delete();
                        owner.toast("Could not restore the project");
                    }
                });
            } catch (IOException | SecurityException failure) {
                for (File wav : installed) if (wav != null) wav.delete();
                complete("Could not restore kit: " + failure.getMessage());
            } finally { archive.discard(); }
        });
    }

    private void merge(ProjectLibrary source) {
        for (ProjectLibrary.Entry entry : source.patterns) library.add(entry.name, entry.pattern);
    }

    private void complete(String message) {
        ui.post(() -> {
            busy = false;
            if (!owner.isDestroyed()) owner.toast(message);
        });
    }
}
