package com.s3g.trkr;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiInputPort;
import android.media.midi.MidiManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.SeekBar;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class TrkrActivity extends Activity implements DisplayManager.DisplayListener {
    private static final int LOAD_WAV = 100, SAVE_MARKED_WAV = 103;
    private static final int STICK_REPEAT_DELAY = 280, STICK_REPEAT_INTERVAL = 115;
    static final int HEAD = 0, TABLE = 1, ENGINE = 2, EDIT = 3, MIXER = 4, TIMING = 5, PROJECT = 6, SETUP = 7;
    static final int GRID = 0, GEOMETRY = 1, WARPS = 2, METERS = 3;
    int surface = GRID;
    boolean microtimeGrid, mixEditorVisible;
    final PathFill pathFill = new PathFill();
    private SharedPreferences store, bankStore;
    boolean showHelpers;
    TrkrBanks banks;
    boolean outputPanel, chainsPanel, setupFiles;
    SceneChains chains;
    boolean bankPicker, bankMixer, sceneLoading, sceneSaving, sceneLibrary = true;
    int bankPickerMode;
    File[] sceneFiles = new File[0];
    File openScene;
    private int workingScenePhrase;
    private final SceneLibraryPanel sceneMenu = new SceneLibraryPanel(this);
    private final BankMedia[] bankMedia = new BankMedia[TrkrBanks.COUNT];

    private static final class BankMedia {
        final PlaybackSource[] sources = new PlaybackSource[Pattern.GROUPS];
        final int[] frames = new int[Pattern.GROUPS], cueEnd = new int[Pattern.GROUPS], generation = new int[Pattern.GROUPS];
        final String[][] cueNames = new String[Pattern.GROUPS][];
        final String[] names = {"", "", "", ""};
        int group, plane, cell;
    }

    private static final class SceneSlot {
        Pattern pattern;
        TrkrBanks.Mode mode;
        boolean running, paired, glide, muted;
        int lanes, level;
        final int[] ccs = new int[Pattern.GROUPS];
        final String[] wavs = new String[Pattern.GROUPS];
        final boolean[] cues = new boolean[Pattern.GROUPS];
        final ReadyWav[] samples = new ReadyWav[Pattern.GROUPS];
    }
    private DisplayManager displays;
    private Presentation lower;
    TrkrRecording recording;
    private TrkrView grid, fallback, deck;
    private boolean visible, selectHeld, selectChord, gridFocusChord, destroyed;
    private int hatX, hatY, lastDx, lastDy, stickStep, sampleTarget, midiChoice;
    private boolean lastWasHat;
    private long lastMove, nextValueEdit = Long.MAX_VALUE, nextStatus;
    private int pathDirection, pathVisit = -1, pathHead;
    private long nextPathStep = Long.MAX_VALUE;
    private Pattern pathPattern;
    private final int[] pathVisits = new int[Pattern.POINTS];
    private final Random random = new Random();
    private final Handler ui = new Handler();
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private int[] sampleGeneration;
    private final int[] transientRequests = new int[Pattern.GROUPS];
    private final int[] soundSelection = new int[Pattern.GROUPS];
    private int[] sampleFrames;
    private int[] sampleCueEnd;
    private String[][] sampleCueNames;
    private PlaybackSource[] sampleSources;
    private int observedSampleRate;
    private SliceEditor sliceEditor, pendingSliceSave;
    private boolean openingSliceEditor;
    private DeckDialog presetPrompt;
    private DeckDialog wavAuditionDialog;
    private int wavAuditionRequest;
    private boolean wavAuditionPlaying;
    private CollisionEditor collisionEditor;
    boolean clipboardOpen, clipboardAllPlanes, clipboardPlacing;
    GridClipboard.Area clipboardSelection;
    GridClipboard clipboard;
    int clipboardTarget = -1;
    private int clipboardAnchor;
    SoundBrowser soundBrowser;
    private android.widget.FrameLayout upperFrame;
    private SoundBrowserPanel soundBrowserPanel;
    SoundLibrary sounds;
    String[] sampleName;
    final long[] readout = new long[Pattern.DISPLAY_WORDS];
    private final long[] scratch = new long[Pattern.DISPLAY_WORDS];
    final long[] meterReadout = new long[HeadMeters.WORDS];
    private final long[] meterScratch = new long[HeadMeters.WORDS];
    boolean metersVisible;
    final TrkrView.MixerFocus mixerFocus = new TrkrView.MixerFocus();
    Pattern pattern;
    TrkrAudio audio;
    SongDesk song;
    TrkrMidiMap midiMap;
    UsbMidiSetup usbMidi;
    int group, plane, cell, page, editVersion;
    boolean timingWarps, timingMidi, timingUpper;
    int timingPlane;
    boolean locksView, lockValueView;
    private int lockParentPage, lockParentPlane, lockParentGroup, lockParentCell;
    private int lockParentMode, lockParentFocus;
    private int browserParent = ENGINE;
    private final boolean[] soundEdit = new boolean[Pattern.GROUPS];
    int envelopePage, envelopeFocus;
    private final int[][] enginePages = new int[Pattern.GROUPS][VoicePatch.SYNTH_NAMES.length + VoicePatch.ENGINES];
    private final TonePages.Selection engineSelection = new TonePages.Selection();
    private final java.util.function.IntUnaryOperator engineValues = this::envelopeValue;
    boolean envelopeEditing;
    private LockUndo lockUndo;
    final TableHistory tableHistory = new TableHistory();
    private int stickHistoryKey = -1, stickHistoryRevision;
    private volatile int loadSerial;
    private int workspaceSerial, loadingSamples;
    String loadStatus = "";

    private static final class ReadyWav {
        final long handle;
        final PlaybackSource source;
        final int frames, cueEnd;
        final String[] cueNames;
        final String name;

        ReadyWav(long handle, PlaybackSource source, int frames, int cueEnd, String[] cueNames, String name) {
            this.handle = handle;
            this.source = source;
            this.frames = frames;
            this.cueEnd = cueEnd;
            this.cueNames = cueNames;
            this.name = name;
        }
    }

    private static final class PlaybackSource {
        final Uri uri;
        final int[] cuts, fileCuts;
        final int embeddedCueCount, transientSensitivity;
        int[] transientCuts;
        int rate;

        PlaybackSource(Uri uri, int[] cuts, int[] fileCuts, int[] transientCuts, int embeddedCueCount, int rate,
                       int transientSensitivity) {
            this.uri = uri;
            this.cuts = cuts;
            this.fileCuts = fileCuts;
            this.transientCuts = transientCuts;
            this.embeddedCueCount = embeddedCueCount;
            this.rate = rate;
            this.transientSensitivity = transientSensitivity;
        }
    }

    private static final class LockUndo {
        final Pattern pattern;
        final int group, cell, field, previous;
        final int[] cellLocks;

        LockUndo(Pattern pattern, int group, int cell, int field) {
            this.pattern = pattern;
            this.group = group;
            this.cell = cell;
            this.field = field;
            previous = field == Pattern.NO_LOCK ? Pattern.NO_LOCK : pattern.packedVoiceLock(group, cell, field);
            cellLocks = field == Pattern.NO_LOCK ? pattern.copyVoiceLocks(group, cell) : null;
        }

        boolean restore() {
            return cellLocks == null ? pattern.setPackedVoiceLock(group, cell, field, previous)
                : pattern.replaceVoiceLocks(group, cell, cellLocks);
        }
    }

    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            long visits = readout[Pattern.displayVisits(activeSheet())];
            long warpTick = readout[Pattern.DISPLAY_WARP];
            long collision = readout[Pattern.DISPLAY_COLLISION];
            int mode = page == EDIT ? envelopeMode() : -1;
            int envelopeIndex = Pattern.envelopeDisplay(group, mode == 1);
            long envelope = readout[envelopeIndex];
            audio.readDisplay(readout, scratch);
            audio.reclaimWavPreview();
            if (metersVisible && !grid.showingMixMeters()) audio.readMeters(meterReadout, meterScratch);
            song.observe(readout[Pattern.DISPLAY_SONG]);
            if (visits != readout[Pattern.displayVisits(activeSheet())]
                    || page == HEAD && collision != readout[Pattern.DISPLAY_COLLISION]
                    || (mode == 0 || mode == 1) && envelope != readout[envelopeIndex]
                    || (page == TIMING && timingWarps || surface == WARPS) && warpTick != readout[Pattern.DISPLAY_WARP]) {
                if (deck != null) deck.invalidate();
                else fallback.invalidate();
            }
            long now = SystemClock.uptimeMillis();
            if (!canEditWithStick()) nextValueEdit = Long.MAX_VALUE;
            else if (now >= nextValueEdit) {
                adjust(stickStep, true);
                nextValueEdit = now + STICK_REPEAT_INTERVAL;
            }
            if (now >= nextPathStep) {
                nextPathStep = Long.MAX_VALUE;
                if (canStepPath() && selectedPathVisit() >= 0
                        && (hasWindowFocus() || (deck != null && deck.hasWindowFocus()))
                        && stepPath()) nextPathStep = now + STICK_REPEAT_INTERVAL;
            }
            if (now >= nextStatus) {
                audio.reclaimSamples();
                int rate = audio.sampleRate();
                if (rate != observedSampleRate) {
                    observedSampleRate = rate;
                    for (int g = 0; g < Pattern.GROUPS; ++g) matchSampleRate(g, rate);
                }
                if (deck != null) deck.invalidate();
                else fallback.invalidate();
                nextStatus = now + 250;
            }
            grid.invalidate();
            grid.postDelayed(this, 16);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        immersive(getWindow());
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        // Keep the original tracker’s preferences available to its APK.
        store = getSharedPreferences("planes-v1", MODE_PRIVATE);
        showHelpers = getPreferences(MODE_PRIVATE).getBoolean("showHelpers", true);
        sounds = new SoundLibrary(getSharedPreferences("sound-presets", MODE_PRIVATE));
        banks = new TrkrBanks(this, store);
        for (int i = 0; i < bankMedia.length; ++i) bankMedia[i] = new BankMedia();
        bindBank(banks.selected);
        pattern.setTempo(banks.tempo());
        tableHistory.reset(pattern);
        if (state != null) sampleTarget = state.getInt("sampleTarget");
        audio = new TrkrAudio(getSystemService(AudioManager.class), banks.slots[0].pattern);
        lastSavedDuck = audio.sceneDuck = SceneDuck.restore(store);
        audio.setTempo(banks.tempo());
        audio.setMasterDb(store.getInt("output.masterDb", 0));
        for (TrkrAudio.Output profile : TrkrAudio.Output.values()) {
            audio.setOutputDb(profile, store.getInt("output.db." + profile.name(), profile.defaultDb));
            audio.setOutputHighPass(profile, store.getInt("output.highPass." + profile.name(), 0));
        }
        audio.setFastUsb(store.getBoolean("output.fastAudiohub", true));
        song = new SongDesk(this, store, files, ui);
        chains = new SceneChains(this, store);
        recording = new TrkrRecording(this, ui, files);
        midiMap = new TrkrMidiMap(this, ui);
        usbMidi = new UsbMidiSetup(this, ui);
        for (TrkrBanks.Slot slot : banks.slots) if (slot.configured) openBankAudio(slot);
        audio.selectBank(banks.selected);
        displays = getSystemService(DisplayManager.class);
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setBackgroundColor(TrkrView.BACK);
        grid = new TrkrView(this, this, true);
        fallback = new TrkrView(this, this, false);
        upperFrame = new android.widget.FrameLayout(this);
        upperFrame.addView(grid);
        main.addView(upperFrame, new LinearLayout.LayoutParams(0, -1, 3));
        main.addView(fallback, new LinearLayout.LayoutParams(0, -1, 2));
        setContentView(main);
        for (TrkrBanks.Slot slot : banks.slots) if (slot.configured) hydrateBank(slot);
    }

    private TrkrBanks.Slot currentBank() { return banks.slots[banks.selected]; }

    private void bindBank(int index) {
        TrkrBanks.Slot slot = banks.slots[index];
        BankMedia media = bankMedia[index];
        bankStore = slot.store;
        pattern = slot.pattern;
        sampleGeneration = media.generation;
        sampleSources = media.sources;
        sampleFrames = media.frames;
        sampleCueEnd = media.cueEnd;
        sampleCueNames = media.cueNames;
        sampleName = media.names;
        group = media.group;
        plane = Math.min(media.plane, slot.mode == TrkrBanks.Mode.MIDI_CC ? 2 : Pattern.PLANES - 1);
        cell = pattern.clipCell(media.cell);
    }

    private void openBankAudio(TrkrBanks.Slot slot) {
        audio.openBank(slot.index, slot.pattern, slot.controls());
        audio.changeBankWarps(slot.index, song.patternWarpOffsets(slot.pattern, false), slot.pattern.warpBypass);
    }

    private void hydrateBank(TrkrBanks.Slot slot) {
        BankMedia media = bankMedia[slot.index];
        for (int head = 0; head < Pattern.GROUPS; ++head) {
            String path = slot.store.getString("wav." + head, "");
            if (path.isEmpty()) continue;
            final int g = head, generation = ++media.generation[head];
            boolean cues = slot.store.getBoolean("wav.cues." + head, false);
            int sensitivity = transientSensitivity(head, path);
            files.execute(() -> {
                ReadyWav wav = null;
                try {
                    wav = readWav(Uri.parse(path), audio.sampleRate(), cues, false, g, sensitivity);
                } catch (IOException | SecurityException unreadable) {
                    Log.w("TRKR", "Bank " + TrkrBanks.letter(slot.index) + " WAV unavailable", unreadable);
                }
                ReadyWav ready = wav;
                ui.post(() -> {
                    if (destroyed || generation != media.generation[g]) {
                        if (ready != null) TrkrAudio.discardSample(ready.handle);
                        return;
                    }
                    rememberWav(media, g, ready);
                    if (ready == null) media.names[g] = "RELINK WAV";
                    else audio.setBankSample(slot.index, g, ready.handle);
                    if (banks.selected == slot.index) invalidateControls();
                });
            });
        }
    }

    TrkrBanks.Mode bankMode() { return currentBank().mode; }

    boolean midiCcBank() { return bankMode() == TrkrBanks.Mode.MIDI_CC; }

    int planeCount() { return midiCcBank() ? 3 : Pattern.PLANES; }
    int sheetCount() { return planeCount() + 1; }
    int activeSheet() { return microtimeGrid ? Pattern.MICROTIME : plane; }

    // Keep the stored FX plane ID while placing it after Microtime in the interface.
    int sheetAt(int tab) { return tab == 3 ? Pattern.MICROTIME : tab == 4 ? 3 : tab; }
    int tabFor(int sheet) { return sheet == Pattern.MICROTIME ? 3 : sheet == 3 ? 4 : sheet; }

    void selectGridSheet(int tab) {
        int sheet = sheetAt(Math.floorMod(tab, sheetCount()));
        if (sheet == Pattern.MICROTIME) openMicrotimeGrid();
        else selectPlane(sheet);
    }

    String planeName(int plane, int head) {
        if (!midiCcBank()) return pattern.role(plane, head);
        return plane == 0 ? "VALUE" : plane == 1 ? "FINE" : Pattern.ROLES[plane];
    }

    void setBankPickerOpen(boolean open) {
        if (bankPicker == open) return;
        traceNavigation(open ? "Open bank picker" : "Close bank picker");
        bankPicker = open;
        if (open) {
            closeSoundBrowser();
            bankPickerMode = currentBank().mode.ordinal();
        }
        invalidateControls();
    }

    void selectBank(int index) {
        if (index == banks.selected || sceneLoading || modalEditorOpen() || song.active() || song.startingSong()) return;
        if (!loadStatus.isEmpty()) { toast("Finish loading the current bank"); return; }
        finishMixerDrag();
        closeSoundBrowser();
        if (locksView) leaveLocks();
        clipboardOpen = false;
        TrkrBanks.Slot previous = currentBank();
        previous.pattern = pattern;
        pattern.save(bankStore);
        BankMedia old = bankMedia[previous.index];
        old.group = group;
        old.plane = plane;
        old.cell = cell;
        TrkrBanks.Slot next = banks.slots[index];
        if (!next.configured) {
            next.configure(index == 1 ? TrkrBanks.Mode.MIDI_CC : TrkrBanks.Mode.PERC, banks.tempo());
            openBankAudio(next);
        }
        traceNavigation("Select bank " + TrkrBanks.letter(index));
        banks.select(index);
        audio.selectBank(index);
        bindBank(index);
        pattern.setTempo(banks.tempo());
        audio.change(pattern);
        bankPickerMode = next.mode.ordinal();
        tableHistory.reset(pattern);
        ++workspaceSerial;
        ++editVersion;
        lockUndo = null;
        newClipboardSelection();
        if (page == EDIT) page = ENGINE;
        if (midiCcBank() && (page == MIXER || page == EDIT)) page = ENGINE;
        envelopeEditing = false;
        Arrays.fill(readout, 0);
        invalidateControls();
    }

    void setBankMode(int mode) {
        if (sceneLoading || song.active()) return;
        TrkrBanks.Slot slot = currentBank();
        slot.pattern = pattern;
        TrkrBanks.Mode next = TrkrBanks.Mode.values()[mode];
        TrkrBanks.Mode previous = slot.mode;
        slot.configure(next, banks.tempo());
        bankPickerMode = mode;
        if (next == TrkrBanks.Mode.MIDI_CC && plane == 3) selectPlane(0);
        ++editVersion;
        if (next != previous) {
            cancelWorkingLoad();
            for (int g = 0; g < Pattern.GROUPS; ++g) ++soundSelection[g];
        }
        if (next.fit(pattern)) edited();
        audio.stopPresetPreview();
        audio.controlBank(slot.index, slot.controls());
        if (page == EDIT || page == MIXER) page = ENGINE;
        invalidateControls();
    }

    void toggleLane(int lane) {
        if (song.active() || sceneLoading) return;
        TrkrBanks.Slot slot = currentBank();
        slot.lanes ^= 1 << lane;
        slot.saveControls();
        audio.controlBank(slot.index, slot.controls());
        invalidateControls();
    }

    void toggleBankMixer() {
        if (song.active() || sceneLoading) return;
        bankMixer = !bankMixer;
        if (bankMixer) grid.initBankMixer();
        else grid.finishBankMixEdit();
        invalidateControls();
    }

    void setBankLevel(int index, int level, boolean finished) {
        TrkrBanks.Slot slot = banks.slots[index];
        if (!slot.configured || slot.mode == TrkrBanks.Mode.MIDI_CC) return;
        if (slot.level != level) {
            slot.level = level;
            audio.controlBank(index, slot.controls());
        }
        if (finished) slot.saveControls();
        invalidateControls();
    }

    void toggleBankMute(int index) {
        TrkrBanks.Slot slot = banks.slots[index];
        if (!slot.configured || slot.mode == TrkrBanks.Mode.MIDI_CC) return;
        slot.muted = !slot.muted;
        slot.saveControls();
        audio.controlBank(index, slot.controls());
        invalidateControls();
    }

    void rewindCurrentBank() {
        if (!song.active() && !sceneLoading) audio.rewindBank(banks.selected);
    }

    void toggleBankRun() {
        if (song.active() || sceneLoading) return;
        TrkrBanks.Slot slot = currentBank();
        slot.running = !slot.running;
        slot.saveControls();
        audio.controlBank(slot.index, slot.controls());
        invalidateControls();
    }

    void openSettings() {
        traceNavigation("Open settings");
        TrkrBanks.Slot slot = currentBank();
        boolean cc = midiCcBank();
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        android.widget.CheckBox helpers = settingToggle(fields, "Helper text", showHelpers);
        android.widget.CheckBox paired = cc ? settingToggle(fields, "14-bit CC", slot.highResolution) : null;
        android.widget.CheckBox glide = cc ? settingToggle(fields, "Glide", slot.glide) : null;
        EditText[] assignments = new EditText[Pattern.GROUPS];
        if (cc) {
            TextView caption = new TextView(this);
            DeckStyle.label(caption);
            caption.setText("BANK " + TrkrBanks.letter(slot.index) + "  /  CH " + (slot.index * 2 + 1) + "  /  CC ASSIGNMENTS");
            fields.addView(caption);
            LinearLayout row = new LinearLayout(this);
            for (int i = 0; i < assignments.length; i++) {
                LinearLayout lane = new LinearLayout(this);
                lane.setOrientation(LinearLayout.VERTICAL);
                TextView label = new TextView(this);
                DeckStyle.label(label); label.setTextColor(PanelView.COLORS[i]);
                label.setText(Pattern.PADS[i]);
                lane.addView(label);
                EditText input = DeckStyle.input(this);
                input.setBackground(PopupInk.field(this));
                input.setSingleLine();
                input.setSelectAllOnFocus(true);
                input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
                input.setText(Integer.toString(slot.controllers[i]));
                input.setContentDescription(Pattern.PADS[i] + " CC assignment");
                lane.addView(input);
                row.addView(lane, new LinearLayout.LayoutParams(0, -2, 1));
                assignments[i] = input;
            }
            fields.addView(row);
            TextView range = new TextView(this);
            DeckStyle.label(range); range.setTextColor(PanelView.DIM);
            Runnable update = () -> range.setText((paired.isChecked() ? "CC 0–31" : "CC 0–119") + "  /  −1 turns a lane off");
            paired.setOnCheckedChangeListener((b, v) -> update.run());
            update.run();
            fields.addView(range);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(fields);
        DeckDialog settings = dialog().setTitle("Settings").setView(scroll)
                .setNegativeButton("Cancel", null).setPositiveButton("Apply", null).create();
        settings.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (cc) {
                if (slot != currentBank() || !midiCcBank()) { settings.dismiss(); return; }
                int[] next = new int[assignments.length];
                for (int i = 0; i < next.length; i++) {
                    try { next[i] = Integer.parseInt(assignments[i].getText().toString().trim()); }
                    catch (NumberFormatException invalid) { assignments[i].setError("Enter a CC number"); return; }
                }
                if (!TrkrBanks.validControllers(next, paired.isChecked())) { toast("Use unique CC numbers within the selected range"); return; }
                System.arraycopy(next, 0, slot.controllers, 0, next.length);
                slot.highResolution = paired.isChecked();
                slot.glide = glide.isChecked();
                slot.saveControls();
                audio.controlBank(slot.index, slot.controls());
            }
            showHelpers = helpers.isChecked();
            getPreferences(MODE_PRIVATE).edit().putBoolean("showHelpers", showHelpers).apply();
            invalidateControls();
            settings.dismiss();
        });
        settings.show();
    }

    private android.widget.CheckBox settingToggle(LinearLayout fields, String name, boolean checked) {
        android.widget.CheckBox toggle = new android.widget.CheckBox(this);
        DeckStyle.menuToggle(toggle);
        toggle.setText(name);
        toggle.setChecked(checked);
        fields.addView(toggle, new LinearLayout.LayoutParams(-1, DeckStyle.dp(this, 44)));
        return toggle;
    }

    void toggleCcFormat() {
        TrkrBanks.Slot slot = currentBank();
        boolean paired = !slot.highResolution;
        if (!TrkrBanks.validControllers(slot.controllers, paired)) {
            toast("Use unique CC numbers from 0 to 31 for 14-bit mode");
            return;
        }
        slot.highResolution = paired;
        slot.saveControls();
        audio.controlBank(slot.index, slot.controls());
        invalidateControls();
    }

    void toggleCcGlide() {
        TrkrBanks.Slot slot = currentBank();
        slot.glide = !slot.glide;
        slot.saveControls();
        audio.controlBank(slot.index, slot.controls());
        invalidateControls();
    }

    void chooseCcNumber(int head) {
        TrkrBanks.Slot slot = currentBank();
        EditText value = DeckStyle.input(this);
        value.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        value.setText(Integer.toString(slot.controllers[head]));
        value.selectAll();
        dialog().setTitle(Pattern.PADS[head] + "  ·  CC ASSIGNMENT").setView(value)
            .setMessage(slot.highResolution ? "0–31. Use −1 to turn off." : "0–119. Use −1 to turn off.")
            .setNegativeButton("Cancel", null).setPositiveButton("Apply", (d, which) -> {
                if (slot != currentBank()) return;
                int[] next = slot.controllers.clone();
                try { next[head] = Integer.parseInt(value.getText().toString().trim()); }
                catch (NumberFormatException invalid) { toast("Enter a CC number"); return; }
                if (!TrkrBanks.validControllers(next, slot.highResolution)) { toast("Use an available CC in range"); return; }
                slot.controllers[head] = next[head];
                slot.saveControls();
                audio.controlBank(slot.index, slot.controls());
                invalidateControls();
            }).show();
    }

    private boolean canSaveScene() {
        return !sceneLoading && !sceneSaving && !song.active() && !song.startingSong() && loadStatus.isEmpty();
    }

    boolean canUpdateScene() { return openScene != null && canSaveScene(); }

    void saveBankScene() { saveBankScene(false); }

    void saveBankScene(boolean reopen) {
        if (!canSaveScene()) return;
        sceneMenu.nameItem("Save scene", "Scene " + (sceneFiles.length + 1), "Scene name", 48,
            reopen ? this::chooseBankScene : null, name -> writeBankScene(name, null, reopen));
    }

    void updateBankScene() { updateBankScene(false); }

    void updateBankScene(boolean reopen) {
        if (canUpdateScene()) writeBankScene(null, openScene, reopen);
    }

    private void writeBankScene(String label, File current, boolean reopen) {
        if (!canSaveScene()) return;
        currentBank().pattern = pattern;
        final JSONObject snapshot;
        try {
            snapshot = banks.snapshot().put("phrase", workingScenePhrase).put("priorityDuck", audio.sceneDuck.encode());
        } catch (JSONException failure) {
            toast("Could not save Scene");
            return;
        }
        sceneSaving = true;
        invalidateControls();
        files.execute(() -> {
            try {
                File saved = current == null ? banks.saveScene(label, snapshot) : current;
                if (current != null) banks.updateScene(current, snapshot);
                File[] available = banks.scenes();
                ui.post(() -> {
                    if (destroyed) return;
                    sceneSaving = false;
                    openScene = saved;
                    sceneFiles = available;
                    toast("Saved " + banks.sceneName(saved));
                    if (reopen) chooseBankScene();
                    invalidateControls();
                });
            } catch (IOException | SecurityException failure) {
                ui.post(() -> {
                    if (destroyed) return;
                    sceneSaving = false;
                    toast("Could not save Scene  ·  " + failure.getMessage());
                    invalidateControls();
                });
            }
        });
    }

    void refreshSceneList() {
        files.execute(() -> {
            File[] available = banks.scenes();
            ui.post(() -> {
                if (destroyed) return;
                sceneFiles = available;
                invalidateControls();
            });
        });
    }

    void chooseBankScene() {
        traceNavigation("Open scene library");
        if (!canSaveScene()) return;
        files.execute(() -> {
            File[] entries = banks.scenes();
            ui.post(() -> {
                if (destroyed || !canSaveScene() || page != PROJECT) return;
                sceneFiles = entries;
                invalidateControls();
                sceneMenu.show(entries);
            });
        });
    }

    void manageScene(File file, boolean reopen) {
        if (!canSaveScene()) return;
        Runnable back = reopen ? this::chooseBankScene : null;
        String name = banks.sceneName(file);
        dialog().sceneStyle().setTitle(name).setItems(new String[]{"Duplicate", "Rename", "Delete", "Phrase Length"},
            (d, which) -> {
                switch (which) {
                    case 0:
                        copyScene(file, reopen);
                        break;
                    case 1:
                        sceneMenu.nameItem("Rename scene", name, "Scene name", 48, back,
                            value -> changeSceneLibrary(java.util.Collections.singletonList(file), value, reopen));
                        break;
                    case 2:
                        confirmSceneDeletion(java.util.Collections.singletonList(file), null, reopen);
                        break;
                    case 3:
                        chooseScenePhrase(file, reopen);
                        break;
                }
            }).setNegativeButton("Back", (d, which) -> { if (back != null) back.run(); }).show();
    }

    private void copyScene(File source, boolean reopen) {
        if (!canSaveScene()) return;
        sceneSaving = true;
        files.execute(() -> {
            try {
                String name = banks.sceneName(source);
                File copy = banks.saveScene(name.substring(0, Math.min(43, name.length())) + " copy", banks.readScene(source));
                ui.post(() -> finishSceneEdit("Saved " + banks.sceneName(copy), reopen));
            } catch (IOException | JSONException | SecurityException error) {
                ui.post(() -> finishSceneEdit("Could not duplicate scene  ·  " + error.getMessage(), reopen));
            }
        });
    }

    private void finishSceneEdit(String status, boolean reopen) {
        if (destroyed) return;
        sceneSaving = false;
        toast(status);
        if (reopen) chooseBankScene(); else refreshSceneList();
        invalidateControls();
    }

    void confirmSceneDeletion(List<File> selected, DeckDialog library, boolean reopen) {
        if (selected.isEmpty()) return;
        String title = selected.size() == 1 ? "Delete " + banks.sceneName(selected.get(0)) + "?"
            : "Delete " + selected.size() + " selected scenes?";
        dialog().sceneStyle().setTitle(title)
            .setMessage("If a chain uses any of these scenes, edit its steps before playing it again.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (d, which) -> {
                if (library != null) library.dismiss();
                changeSceneLibrary(selected, null, reopen);
            }).show();
    }

    private void changeSceneLibrary(List<File> selected, String newName, boolean reopen) {
        if (!canSaveScene()) { toast("A scene operation is in progress"); return; }
        for (File file : selected) {
            if (newName == null && chains.playingUses(file)) {
                toast("Stop the chain before deleting one of its scenes");
                if (reopen) chooseBankScene();
                return;
            }
        }
        sceneSaving = true;
        files.execute(() -> {
            List<File> changed = new ArrayList<>();
            String error = null;
            for (File file : selected) {
                try {
                    if (newName == null) banks.deleteScene(file);
                    else banks.renameScene(file, newName);
                    changed.add(file);
                } catch (IOException | SecurityException failure) { error = failure.getMessage(); break; }
            }
            File[] available = banks.scenes();
            String failure = error;
            ui.post(() -> {
                if (destroyed) return;
                sceneSaving = false;
                sceneFiles = available;
                if (newName != null && !changed.isEmpty()) chains.sceneRenamed(changed.get(0), newName);
                if (newName == null && changed.contains(openScene)) {
                    openScene = null;
                    workingScenePhrase = 0;
                }
                String status = newName == null ? "Deleted " + changed.size() + " of " + selected.size() : "Scene renamed";
                if (failure != null) status = newName == null ? status + "  ·  " + failure : "Rename failed  ·  " + failure;
                toast(status);
                invalidateControls();
                if (reopen) chooseBankScene();
            });
        });
    }

    private void loadBankScene(File file, String name) {
        traceNavigation("Recall scene");
        if (!canSaveScene()) return;
        chains.detach();
        sceneLoading = true;
        loadStatus = "OPENING  " + name;
        invalidateControls();
        prepareBankScene(file, prepared -> {
            if (!recallBankScene(prepared, 0, null)) sceneLoadFailed(file, "Could not prepare audio");
        }, message -> sceneLoadFailed(file, message));
    }

    void selectScene(File file) { loadBankScene(file, banks.sceneName(file)); }

    private void sceneLoadFailed(File file, String message) {
        sceneLoading = false;
        loadStatus = "";
        dialog().sceneStyle().setTitle("Could not open " + banks.sceneName(file))
            .setMessage(message == null ? "The scene could not be read." : message)
            .setNegativeButton("Back", null)
            .setPositiveButton("Manage", (d, which) -> manageScene(file, false)).show();
        invalidateControls();
    }

    private void chooseScenePhrase(File file, boolean reopen) {
        files.execute(() -> {
            try {
                JSONObject scene = banks.readScene(file);
                JSONArray bankData = scene.getJSONArray("banks");
                int[][] ticks = new int[TrkrBanks.COUNT][Pattern.GROUPS];
                int longest = 0;
                for (int bank = 0; bank < ticks.length; ++bank) {
                    JSONObject data = bankData.optJSONObject(bank);
                    if (data == null) continue;
                    Pattern sound = TrkrBanks.readBankPattern(data, bank);
                    boolean running = data.getBoolean("running") && (!data.optBoolean("muted") || "MIDI_CC".equals(data.getString("mode")));
                    for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                        if (sound.length(0, lane) == 0) continue;
                        ticks[bank][lane] = sound.loopTicks(0, lane);
                        if (running && (data.getInt("lanes") & (1 << lane)) != 0)
                            longest = Math.max(longest, ticks[bank][lane]);
                    }
                }
                final int autoTicks = longest;
                ui.post(() -> {
                    if (!destroyed) sceneMenu.showPhrase(file, ticks, autoTicks, scene.optInt("phrase"), reopen);
                });
            } catch (IOException | JSONException | IllegalArgumentException | SecurityException error) {
                ui.post(() -> { if (!destroyed) toast("Could not read scene phrase"); });
            }
        });
    }

    void saveScenePhrase(File file, int setting, boolean reopen) {
        if (!canSaveScene()) return;
        sceneSaving = true;
        files.execute(() -> {
            try {
                banks.updateScene(file, banks.readScene(file).put("phrase", setting));
                ui.post(() -> {
                    if (file.equals(openScene)) workingScenePhrase = setting;
                    finishSceneEdit("Saved phrase length for " + banks.sceneName(file), reopen);
                });
            } catch (IOException | JSONException | SecurityException error) {
                ui.post(() -> finishSceneEdit("Could not save phrase length", reopen));
            }
        });
    }

    static final class PreparedScene {
        final File file;
        final SceneSlot[] slots;
        final int target, tempo, sampleRate, phrase;
        final SceneDuck duck;

        PreparedScene(File file, SceneSlot[] slots, int target, int tempo, int sampleRate, int phrase, SceneDuck duck) {
            this.duck = duck;
            this.phrase = phrase; this.file = file; this.slots = slots; this.target = target; this.tempo = tempo; this.sampleRate = sampleRate;
        }

        int phraseTicks() {
            if (phrase > 0 && phrase <= 512) return phrase * Pattern.PPQN / 4;
            if (phrase < 0 && phrase >= -TrkrBanks.COUNT * Pattern.GROUPS) {
                int ref = -1 - phrase;
                SceneSlot slot = slots[ref / Pattern.GROUPS];
                int lane = ref % Pattern.GROUPS;
                if (slot != null && slot.pattern.length(0, lane) > 0) return slot.pattern.loopTicks(0, lane);
            }
            int longest = 0;
            for (SceneSlot slot : slots) {
                if (slot == null || !slot.running || slot.muted && slot.mode != TrkrBanks.Mode.MIDI_CC) continue;
                for (int lane = 0; lane < Pattern.GROUPS; ++lane)
                    if ((slot.lanes & (1 << lane)) != 0 && slot.pattern.length(0, lane) > 0)
                        longest = Math.max(longest, slot.pattern.loopTicks(0, lane));
            }
            return longest == 0 ? Pattern.PPQN : longest;
        }
    }

    void prepareBankScene(File file, java.util.function.Consumer<PreparedScene> ready,
                          java.util.function.Consumer<String> failed) {
        int rate = audio.sampleRate();
        files.execute(() -> {
            SceneSlot[] next = new SceneSlot[TrkrBanks.COUNT];
            try {
                JSONObject scene = banks.readScene(file);
                JSONArray list = scene.getJSONArray("banks");
                for (int i = 0; i < next.length; ++i) {
                    if (list.isNull(i)) continue;
                    JSONObject data = list.getJSONObject(i);
                    SceneSlot slot = new SceneSlot();
                    next[i] = slot;
                    slot.mode = TrkrBanks.Mode.valueOf(data.getString("mode"));
                    slot.pattern = TrkrBanks.readBankPattern(data, i);
                    slot.pattern.setMutes(data.optInt("mutes", 0));
                    slot.pattern.warpBypass = data.optInt("bypass", 0) & TrkrAudio.ALL_LANES;
                    JSONArray warps = data.getJSONArray("warps");
                    for (int j = 0; j < slot.pattern.warpRefs.length; ++j)
                        slot.pattern.warpRefs[j] = warps.getString(j);
                    slot.running = data.getBoolean("running");
                    slot.lanes = data.getInt("lanes") & TrkrAudio.ALL_LANES;
                    slot.paired = data.getBoolean("paired");
                    slot.glide = data.optBoolean("glide");
                    slot.level = Math.max(0, Math.min(100, data.optInt("level", 100)));
                    slot.muted = data.optBoolean("muted");
                    for (int g = 0; g < Pattern.GROUPS; ++g) slot.ccs[g] = data.getJSONArray("controllers").getInt(g);
                    if (!TrkrBanks.validControllers(slot.ccs, slot.paired)) throw new IOException("Invalid Scene CC assignments");
                    for (int g = 0; g < Pattern.GROUPS; ++g) {
                        slot.wavs[g] = data.getJSONArray("wavs").getString(g);
                        slot.cues[g] = data.getJSONArray("cues").getBoolean(g);
                        if (slot.wavs[g].isEmpty()) continue;
                        try {
                            slot.samples[g] = readWav(Uri.parse(slot.wavs[g]), rate, slot.cues[g], false,
                                g, transientSensitivity(g, slot.wavs[g]));
                        } catch (IOException | SecurityException failure) {
                            throw new IOException("Bank " + TrkrBanks.letter(i) + ", lane " + Pattern.PADS[g]
                                + ": could not open the saved WAV.", failure);
                        }
                    }
                }
                int target = scene.getInt("bank"), tempo = scene.getInt("tempo");
                if (target < 0 || target >= next.length || next[target] == null || next[0] == null
                        || tempo < Pattern.MIN_BPM || tempo > Pattern.MAX_BPM) throw new IOException("Invalid Scene bank or tempo");
                PreparedScene decoded = new PreparedScene(file, next, target, tempo, rate, scene.optInt("phrase"), SceneDuck.read(scene));
                ui.post(() -> {
                    if (destroyed) discardBankScene(decoded);
                    else ready.accept(decoded);
                });
            } catch (IOException | JSONException | IllegalArgumentException | SecurityException failure) {
                for (SceneSlot slot : next) if (slot != null) discardWavs(slot.samples);
                ui.post(() -> { if (!destroyed) failed.accept(failure.getMessage()); });
            }
        });
    }

    void discardBankScene(PreparedScene scene) {
        for (SceneSlot slot : scene.slots) if (slot != null) discardWavs(slot.samples);
    }

    boolean recallBankScene(PreparedScene scene, long due, java.util.function.LongConsumer reached) {
        SceneSlot[] next = scene.slots;
        int tempo = scene.tempo;
        if (destroyed || scene.sampleRate != audio.sampleRate()) {
            discardBankScene(scene);
            return false;
        }
        Pattern[] patterns = new Pattern[TrkrBanks.COUNT];
        TrkrAudio.BankControls[] controls = new TrkrAudio.BankControls[TrkrBanks.COUNT];
        int[][][] warps = new int[TrkrBanks.COUNT][][];
        long[][] samples = new long[TrkrBanks.COUNT][Pattern.GROUPS];
        for (int i = 0; i < next.length; ++i) {
            SceneSlot slot = next[i];
            if (slot == null) {
                controls[i] = new TrkrAudio.BankControls(-1, new int[Pattern.GROUPS], false, false, 0, false, 0, false);
                warps[i] = new int[Pattern.GROUPS + 1][0];
                continue;
            }
            patterns[i] = slot.pattern;
            slot.pattern.setTempo(tempo);
            warps[i] = song.patternWarpOffsets(slot.pattern, false);
            controls[i] = new TrkrAudio.BankControls(slot.mode == TrkrBanks.Mode.MIDI_CC ? i * 2 : -1,
                slot.ccs, slot.paired, slot.glide, slot.lanes, slot.running, slot.muted ? 0 : slot.level, slot.mode == TrkrBanks.Mode.SYNTH);
            for (int g = 0; g < Pattern.GROUPS; ++g)
                if (slot.samples[g] != null) samples[i][g] = slot.samples[g].handle;
        }
        if (!audio.queueScene(patterns, warps, samples, controls, scene.duck, tempo, due, reached, at -> {
            openScene = scene.file;
            workingScenePhrase = scene.phrase;
            saveSceneDuck();
            finishBankScene(next, scene.target, reached == null ? tempo : audio.currentTempo(), reached == null);
        })) {
            for (long[] bank : samples) for (long handle : bank)
                if (handle != 0) TrkrAudio.discardSample(handle);
            return false;
        }
        return true;
    }

    private void finishBankScene(SceneSlot[] next, int target, int tempo, boolean manual) {
        if (destroyed) return;
        layoutForScene();
        banks.setTempo(tempo);
        audio.setTempo(tempo);
        for (int i = 0; i < next.length; ++i) {
            TrkrBanks.Slot slot = banks.slots[i];
            BankMedia media = bankMedia[i];
            for (int g = 0; g < Pattern.GROUPS; ++g) ++media.generation[g];
            SceneSlot recovered = next[i];
            slot.configured = recovered != null;
            if (recovered == null) {
                slot.running = true;
                slot.lanes = TrkrAudio.ALL_LANES;
                slot.saveControls();
                for (int g = 0; g < Pattern.GROUPS; ++g) {
                    rememberWav(media, g, null);
                    slot.store.edit().remove("wav." + g).remove("wav.cues." + g).apply();
                }
                continue;
            }
            slot.pattern = recovered.pattern;
            slot.pattern.setTempo(tempo);
            slot.mode = recovered.mode;
            slot.lanes = recovered.lanes;
            slot.running = recovered.running;
            slot.highResolution = recovered.paired;
            slot.glide = recovered.glide;
            slot.level = recovered.level;
            slot.muted = recovered.muted;
            System.arraycopy(recovered.ccs, 0, slot.controllers, 0, Pattern.GROUPS);
            slot.saveControls();
            SharedPreferences.Editor save = slot.store.edit();
            for (int g = 0; g < Pattern.GROUPS; ++g)
                save.putString("wav." + g, recovered.wavs[g]).putBoolean("wav.cues." + g, recovered.cues[g]);
            slot.pattern.writePreferences(save);
            save.apply();
            for (int g = 0; g < Pattern.GROUPS; ++g) rememberWav(media, g, recovered.samples[g]);
        }
        banks.select(target);
        audio.selectBank(target);
        bindBank(target);
        tableHistory.reset(pattern);
        newClipboardSelection();
        ++workspaceSerial;
        ++editVersion;
        lockUndo = null;
        if (manual) {
            sceneLoading = false;
            loadStatus = "";
        }
        invalidateControls();
    }

    private void layoutForScene() {
        finishMixerDrag();
        closeSoundBrowser();
        if (locksView) leaveLocks();
        if (metersVisible) showMeters(false);
        if (page == EDIT) page = ENGINE;
        clipboardOpen = bankPicker = bankMixer = false;
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("sampleTarget", sampleTarget);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        displays.registerDisplayListener(this, ui);
        refreshDisplay();
        grid.post(update);
        audio.foreground(true);
        midiMap.start();
        usbMidi.start();
    }

    @Override protected void onStop() {
        grid.releaseGridHold();
        visible = false;
        recording.stop();
        grid.removeCallbacks(update);
        displays.unregisterDisplayListener(this);
        dismissDisplay();
        clearController();
        stopWavAudition();
        usbMidi.stop();
        midiMap.stop();
        audio.stopResample();
        audio.foreground(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        usbMidi.close();
        if (collisionEditor != null) collisionEditor.dismiss();
        if (sliceEditor != null) sliceEditor.dismiss();
        song.stopUsbShare();
        song.stopShare();
        files.shutdown();
        audio.close();
        super.onDestroy();
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        recording.resume();
    }

    boolean isVisible() { return visible; }
    Window lowerWindow() { return lower == null ? null : lower.getWindow(); }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) immersive(getWindow());
    }

    static void immersive(Window window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onDisplayAdded(int id) { refreshDisplay(); }
    @Override public void onDisplayChanged(int id) { refreshDisplay(); }
    @Override public void onDisplayRemoved(int id) {
        if (lower != null && lower.getDisplay().getDisplayId() == id) dismissDisplay();
        refreshDisplay();
    }

    private void refreshDisplay() {
        if (lower != null || !visible) return;
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() == Display.DEFAULT_DISPLAY || !display.isValid()) continue;
            Presentation candidate = new Presentation(this, display) {
                @Override protected void onCreate(Bundle state) {
                    super.onCreate(state);
                    immersive(getWindow());
                    deck = new TrkrView(getContext(), TrkrActivity.this, false);
                    setContentView(deck);
                }
                @Override public boolean dispatchKeyEvent(KeyEvent event) {
                    return key(event) || super.dispatchKeyEvent(event);
                }
                @Override public void onBackPressed() {
                    TrkrActivity.this.onBackPressed();
                }
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    return motion(event) || super.dispatchGenericMotionEvent(event);
                }
            };
            candidate.setOnDismissListener(dialog -> {
                if (lower == candidate) {
                    finishMixerDrag();
                    lower = null;
                    deck = null;
                    fallback.setVisibility(View.VISIBLE);
                    clearController();
                    invalidateControls();
                }
            });
            try {
                candidate.show();
                lower = candidate;
                fallback.setVisibility(View.GONE);
                finishMixerDrag();
                invalidateControls();
                Log.i("TRKR", "Value plane controls on display " + display.getDisplayId());
                return;
            } catch (WindowManager.InvalidDisplayException unavailable) {
                candidate.dismiss();
                deck = null;
            }
        }
    }

    private void dismissDisplay() {
        finishMixerDrag();
        Presentation old = lower;
        lower = null;
        deck = null;
        if (old != null) old.dismiss();
        fallback.setVisibility(View.VISIBLE);
        invalidateControls();
    }

    void selectSurface(int next) {
        if (clipboardOpen) toggleClipboard();
        if (editingLocks()) leaveLocks();
        if (soundBrowser != null) closeSoundBrowser();
        if (page == EDIT) selectSoundSection(1);
        if (mixEditorVisible) finishMixerDrag();
        mixEditorVisible = false;
        if (upperTimingPanel()) closeTimingEditor();
        if (surface == WARPS && next != WARPS) {
            grid.leaveWarpEditor();
            song.endWarpAudition();
            song.refreshPatternWarp();
        }
        surface = next;
        showMeters(next == METERS);
        invalidateControls();
    }

    void openGridEditor() {
        if (surface != GRID) selectSurface(GRID);
    }

    void openMicrotimeGrid() {
        if (editingLocks()) leaveLocks();
        if (surface != GRID) selectSurface(GRID);
        microtimeGrid = true;
        selectGridCell(cell);
        invalidateControls();
    }

    void writeCellMicrotime(int cell, int ms) {
        if (song.active()) return;
        pattern.setCellMicrotime(cell, ms);
        edited();
    }

    boolean showingWarpEditor() { return surface == WARPS; }

    boolean fillPath(int capturedPlane, int lane) {
        if (capturedPlane == Pattern.MICROTIME) return pathFill.applyMicrotime(pattern, lane);
        return pathFill.apply(pattern, capturedPlane, lane, midiCcBank(),
            capturedPlane == 0 && pattern.slices(lane) ? Math.max(1, sliceCount(lane)) : 1);
    }

    void showMeters(boolean show) {
        if (metersVisible == show) return;
        finishMixerDrag();
        metersVisible = show;
        if (!show && surface == METERS) surface = GRID;
        java.util.Arrays.fill(meterReadout, 0);
        grid.enableMeterCapture(show);
        grid.setContentDescription(show ? "TRKR head and final mix meters. Grid returns to the value table."
            : "TRKR value table. Drag to record a path.");
        invalidateControls();
    }

    @Override public void onBackPressed() {
        if (!backFromPanel(true)) super.onBackPressed();
    }

    boolean upperSoundPanel() {
        return !midiCcBank() && (soundBrowser != null || page == EDIT && !editingLocks() && !metersVisible);
    }

    boolean upperTimingPanel() { return timingUpper && page == TIMING && !timingWarps && !timingMidi && !song.active(); }

    void openTimingEditor() {
        (deck == null ? fallback : deck).openConsoleTiming();
    }

    void finishUpperTempo() { grid.finishTempo(); }

    void selectTimingPlane(int sheet) {
        timingPlane = sheetAt(Math.floorMod(sheet, sheetCount()));
        invalidateControls();
    }

    void closeTimingEditor() {
        finishUpperTempo();
        timingUpper = false;
        if (!(deck == null ? fallback : deck).backFromConsoleDetail()) selectDeckPage(HEAD);
    }

    boolean upperMixerPanel() {
        return page == MIXER && mixEditorVisible && !metersVisible && !clipboardOpen && !song.active();
    }

    void finishMixerDrag() {
        grid.finishMix();
        if (deck != null) deck.finishMix();
        fallback.finishMix();
    }

    private boolean backFromPanel(boolean leaveAdjustment) {
        if (outputPanel) {
            closeOutput();
        } else if (chainsPanel) {
            closeChains();
        } else if (clipboardOpen) {
            toggleClipboard();
        } else if (bankMixer) {
            toggleBankMixer();
        } else if (bankPicker) {
            setBankPickerOpen(false);
        } else if ((deck == null ? fallback : deck).leaveConsoleFocus()) {
            return true;
        } else if (upperTimingPanel()) {
            closeTimingEditor();
        } else if (surface != GRID) {
            selectSurface(GRID);
        } else if (soundBrowser != null) {
            if (soundBrowser.choosingEngine()) toggleBrowserPicker();
            else closeSoundBrowser();
        } else if (page == EDIT) {
            if (leaveAdjustment && envelopeEditing) {
                envelopeEditing = false;
                invalidateControls();
            } else closeSoundEditor();
        } else if (upperMixerPanel()) {
            if (!leaveAdjustment || !mixerDeck().leaveMixerAdjustment()) {
                finishMixerDrag();
                mixEditorVisible = false;
                invalidateControls();
            }
        } else if (song.startingSong()) {
            song.stop();
        } else if (song.active() && page == PROJECT && !sceneLibrary) {
            sceneLibrary = true;
            selectSurface(GRID);
        } else if ((deck != null ? deck : fallback).backFromConsoleDetail()) {
            return true;
        } else if (page == PROJECT && !sceneLibrary && song.arrangement()) {
            song.selectView(SongDesk.PATTERNS);
        } else if (microtimeGrid) {
            selectPlane(plane);
        } else return false;
        return true;
    }

    void closeSoundEditor() {
        if (editingLocks()) leaveLocks();
        else selectSoundSection(1);
    }

    void closeMixer() { backFromPanel(false); }

    void auditionSound() {
        if (editingLocks()) audio.preview(group, cell);
        else audio.auditionEngine(group);
    }

    void selectHead(int head) {
        if (page == MIXER) mixerDeck().leaveBankFader();
        if (head == group) return;
        boolean reopen = soundBrowser != null;
        int field = page == EDIT ? focusedEnvelopeField() : Pattern.NO_LOCK;
        if (reopen) closeSoundBrowser();
        releaseValueControls();
        group = head;
        envelopeEditing = false;
        if (field != Pattern.NO_LOCK) retainEnvelopeFocus(field);
        if (reopen) openSoundBrowser();
        else invalidateControls();
    }

    void traceNavigation(String action) {
        if (audio != null) audio.noteNavigation(page, surface, action);
    }

    void invalidateControls() {
        grid.validateGridHold();
        traceNavigation(null);
        grid.invalidate();
        fallback.invalidate();
        if (deck != null) deck.invalidate();
    }

    void edited() { edited(false); }

    private void edited(boolean continuingTableEdit) {
        tableHistory.record(pattern, continuingTableEdit);
        ++editVersion;
        audio.change(pattern);
        song.refreshPatternWarp();
        pattern.save(bankStore);
        invalidateControls();
    }

    void resetSongReadout() {
        Arrays.fill(readout, 0);
        ++editVersion;
        invalidateControls();
    }

    void cancelWorkingLoad() {
        ++loadSerial;
        loadingSamples = 0;
        loadStatus = "";
        audio.cancelLoad();
    }

    void loadKit(ProjectLibrary.Kit kit) {
        queueWorkingLoad(null, kit, kit.name, null);
    }

    void loadPattern(Pattern next, ProjectLibrary.Kit kit, String label, Runnable reached) {
        queueWorkingLoad(next, kit, label, reached);
    }

    private void queueWorkingLoad(Pattern sequence, ProjectLibrary.Kit kit, String label, Runnable reached) {
        if (kit != null && !bankMode().accepts(kit.sound)) {
            toast("This kit uses engines outside " + bankMode().label);
            return;
        }
        cancelWorkingLoad();
        int request = loadSerial, workspace = workspaceSerial;
        int replace = kit == null ? 0 : (1 << Pattern.GROUPS) - 1;
        loadingSamples = replace;
        boolean readWavs = false;
        if (kit != null) {
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                ++sampleGeneration[g];
                readWavs |= !kit.sources[g].isEmpty();
            }
        }
        ReadyWav[] prepared = new ReadyWav[Pattern.GROUPS];
        if (!readWavs) {
            submitWorkingLoad(request, workspace, sequence, kit, label, reached, replace, prepared);
            return;
        }
        loadStatus = "PREPARING  " + label;
        invalidateControls();
        int rate = audio.sampleRate();
        files.execute(() -> {
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if (request != loadSerial) break;
                if (kit.sources[g].isEmpty()) continue;
                try {
                    prepared[g] = readWav(Uri.parse(kit.sources[g]), rate, (kit.cueMask & (1 << g)) != 0, false, g);
                } catch (IOException | SecurityException failure) {
                    Log.w("TRKR", "Kit WAV unavailable for " + Pattern.PADS[g], failure);
                }
            }
            ui.post(() -> submitWorkingLoad(request, workspace, sequence, kit, label, reached, replace, prepared));
        });
    }

    private void submitWorkingLoad(int request, int workspace, Pattern sequence, ProjectLibrary.Kit kit, String label,
                                   Runnable reached, int replacements, ReadyWav[] prepared) {
        if (destroyed || request != loadSerial || song.active()) {
            discardWavs(prepared);
            return;
        }
        Pattern next = new Pattern(sequence == null ? pattern : sequence);
        if (kit != null) next.copyKit(kit.sound);
        else next.useKit(pattern);
        next.setTempo(pattern.tempo());
        int[][] warps = song.patternWarpOffsets(next, sequence == null);
        long[] handles = new long[Pattern.GROUPS];
        for (int g = 0; g < handles.length; ++g)
            if (prepared[g] != null) handles[g] = prepared[g].handle;
        boolean queued = audio.queueLoad(next, warps, handles, replacements, sequence != null, () -> {
            if (workspace != workspaceSerial) {
                audio.change(pattern);
                song.refreshPatternWarp();
                return;
            }
            if (sequence == null) {
                // A live kit swap leaves the current grid and path edits in place.
                pattern.copyKit(kit.sound);
            } else {
                next.setTempo(pattern.tempo());
                pattern = currentBank().pattern = next;
                tableHistory.reset(pattern);
                newClipboardSelection();
                cell = pattern.clipCell(cell);
                lockUndo = null;
            }
            SharedPreferences.Editor editor = bankStore.edit();
            boolean missing = false;
            if (request == loadSerial) loadingSamples = 0;
            if (kit != null) {
                for (int g = 0; g < Pattern.GROUPS; ++g) {
                    String uri = kit.sources[g];
                    if (uri.isEmpty()) editor.remove("wav." + g);
                    else editor.putString("wav." + g, uri);
                    editor.putBoolean("wav.cues." + g, (kit.cueMask & (1 << g)) != 0);
                    if ((replacements & (1 << g)) == 0) continue;
                    ++sampleGeneration[g];
                    acceptWav(g, prepared[g]);
                    if (prepared[g] == null && Pattern.usesSample(pattern.group(g, 0))) {
                        sampleName[g] = "RELINK WAV";
                        missing = true;
                    }
                    matchSampleRate(g, audio.sampleRate());
                }
            }
            pattern.writePreferences(editor);
            editor.apply();
            if (request == loadSerial) loadStatus = "";
            if (reached != null) reached.run();
            if (missing) toast("Some kit WAVs need to be relinked");
            ++editVersion;
            audio.change(pattern);
            song.refreshPatternWarp();
            invalidateControls();
        });
        if (queued) loadStatus = (audio.playing ? "NEXT BAR  " : "LOADING  ") + label;
        else {
            discardWavs(prepared);
            loadingSamples = 0;
            loadStatus = "";
            toast("Could not load " + label);
        }
        invalidateControls();
    }

    private static void discardWavs(ReadyWav[] wavs) {
        for (ReadyWav wav : wavs) if (wav != null) TrkrAudio.discardSample(wav.handle);
    }

    private void acceptWav(int g, ReadyWav wav) { rememberWav(bankMedia[banks.selected], g, wav); }

    private static void rememberWav(BankMedia media, int g, ReadyWav wav) {
        media.sources[g] = wav == null ? null : wav.source;
        media.frames[g] = wav == null ? 0 : wav.frames;
        media.cueEnd[g] = wav == null ? 0 : wav.cueEnd;
        media.cueNames[g] = wav == null ? null : wav.cueNames;
        media.names[g] = wav == null ? "" : wav.name;
    }

    private void clearSample(int g) {
        ++sampleGeneration[g];
        acceptWav(g, null);
        audio.setSample(g, 0);
    }

    void restoreProject(Pattern next, File[] media, int fileSlices, String libraryState) {
        if (banks.selected != 0) selectBank(0);
        cancelWorkingLoad();
        banks.setTempo(next.tempo());
        currentBank().mode = TrkrBanks.Mode.PERC;
        for (TrkrBanks.Mode mode : new TrkrBanks.Mode[] {TrkrBanks.Mode.PERC, TrkrBanks.Mode.SAMPLE, TrkrBanks.Mode.SYNTH}) {
            if (!mode.accepts(next)) continue;
            currentBank().mode = mode;
            break;
        }
        currentBank().saveControls();
        audio.controlBank(banks.selected, currentBank().controls());
        ++workspaceSerial;
        SharedPreferences.Editor editor = bankStore.edit();
        if (bankStore == store) SongDesk.writeLibrary(editor, libraryState);
        else SongDesk.writeLibrary(store.edit(), libraryState).apply();
        next.writePreferences(editor);
        for (int g = 0; g < media.length; ++g) {
            if (media[g] == null) editor.remove("wav." + g);
            else editor.putString("wav." + g, Uri.fromFile(media[g]).toString());
            editor.putBoolean("wav.cues." + g, (fileSlices & (1 << g)) != 0);
        }
        editor.apply();
        audio.playing = false;
        audio.rewind();
        pattern = currentBank().pattern = next;
        tableHistory.reset(pattern);
        newClipboardSelection();
        cell = pattern.clipCell(cell);
        lockUndo = null;
        ++editVersion;
        audio.change(pattern);
        song.refreshPatternWarp();
        for (int g = 0; g < media.length; ++g) {
            clearSample(g);
            if (media[g] == null) {
                sampleName[g] = Pattern.usesSample(pattern.group(g, 0)) ? "RELINK WAV" : "";
            } else {
                load(g, Uri.fromFile(media[g]), false);
            }
        }
        invalidateControls();
    }

    void selectPlane(int next) {
        microtimeGrid = false;
        if (locksView) leaveLocks();
        plane = Math.floorMod(next, planeCount());
        invalidateControls();
    }

    void toggleGridSize() {
        if (song.active()) return;
        int size = pattern.gridSize();
        pattern.setGridSize(size == Pattern.COLS ? 8 : size + 2);
        tablesChanged();
    }

    void tablesChanged() {
        selectGridCell(pattern.clipCell(cell));
        clipboardSelection = null;
        clipboardTarget = -1;
        edited();
    }

    void openTableRegion() {
        if (song.active()) return;
        if (!clipboardOpen) toggleClipboard();
    }

    enum ClipboardType { PATH, SOUND, BANK }

    private static final class ConsoleCopy {
        final ClipboardType type;
        final int lane, sheet;
        final String label;
        final SceneSlot source;

        ConsoleCopy(ClipboardType type, int lane, int sheet, String label, SceneSlot source) {
            this.type = type;
            this.lane = lane;
            this.sheet = sheet;
            this.label = label;
            this.source = source;
        }
    }

    private ConsoleCopy consoleCopy;
    private boolean consolePastePending;

    void openConsoleClipboard() {
        if (!canSaveScene()) return;
        int lane = group, sheet = activeSheet();
        String bank = TrkrBanks.letter(banks.selected);
        String laneLabel = Pattern.PADS[lane];
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, DeckStyle.dp(this, 3), 0, DeckStyle.dp(this, 3));
        DeckDialog panel = dialog().sceneStyle().setTitle(consoleCopy == null ? "Clipboard" : "Clipboard  /  " + consoleCopy.label)
            .setView(rows).setNegativeButton("Close", null).create();
        clipboardRow(rows, panel, ClipboardType.PATH, "path " + laneLabel, pattern.length(sheet, lane) > 0, lane, sheet);
        if (!midiCcBank()) clipboardRow(rows, panel, ClipboardType.SOUND, "sound " + laneLabel, true, lane, sheet);
        clipboardRow(rows, panel, ClipboardType.BANK, "bank " + bank, true, lane, sheet);
        panel.show();
    }

    private void clipboardRow(LinearLayout rows, DeckDialog panel, ClipboardType type, String label,
                              boolean canCopy, int lane, int sheet) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Button copy = new Button(this), paste = new Button(this);
        copy.setText("Copy " + label);
        paste.setText("Paste " + label);
        DeckStyle.styleButton(copy, false);
        DeckStyle.styleButton(paste, false);
        copy.setEnabled(canCopy);
        paste.setEnabled(canPasteConsole(type, sheet));
        DeckStyle.action(copy, PanelView.PANEL, PanelView.TEXT);
        DeckStyle.action(paste, PanelView.PANEL, PanelView.TEXT);
        copy.setOnClickListener(button -> { panel.dismiss(); copyConsole(type, lane, sheet, label); });
        paste.setOnClickListener(button -> { panel.dismiss(); pasteConsole(type, lane, sheet); });
        int fieldHeight = DeckStyle.dp(this, 42), vertical = DeckStyle.dp(this, 2);
        row.setPadding(0, DeckStyle.dp(this, 3), 0, DeckStyle.dp(this, 3));
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, fieldHeight, 1);
        left.topMargin = left.bottomMargin = vertical;
        left.rightMargin = DeckStyle.dp(this, 5);
        row.addView(copy, left);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, fieldHeight, 1);
        right.topMargin = right.bottomMargin = vertical;
        row.addView(paste, right);
        LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(-1, -2);
        line.topMargin = DeckStyle.dp(this, 4);
        rows.addView(row, line);
    }

    void copyConsole(ClipboardType type, int lane, int sheet, String label) {
        if (!canSaveScene() || (type == ClipboardType.PATH && pattern.length(sheet, lane) == 0)
                || (type == ClipboardType.SOUND && midiCcBank())) return;
        TrkrBanks.Slot bank = currentBank();
        SceneSlot copy = new SceneSlot();
        copy.pattern = new Pattern(pattern);
        copy.mode = bank.mode;
        copy.lanes = bank.lanes;
        copy.running = bank.running;
        copy.paired = bank.highResolution;
        copy.glide = bank.glide;
        copy.muted = bank.muted;
        copy.level = bank.level;
        System.arraycopy(bank.controllers, 0, copy.ccs, 0, Pattern.GROUPS);
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            copy.wavs[g] = sampleUri(g);
            copy.cues[g] = fileSlices(g);
        }
        consoleCopy = new ConsoleCopy(type, lane, sheet, label, copy);
        toast("Copied " + label);
    }

    private boolean canPasteConsole(ClipboardType type, int sheet) {
        ConsoleCopy clip = consoleCopy;
        if (clip == null || clip.type != type || chains.active()) return false;
        if (type == ClipboardType.PATH)
            return clip.sheet == sheet && midiCcBank() == (clip.source.mode == TrkrBanks.Mode.MIDI_CC)
                && pattern.canPastePath(sheet, clip.source.pattern, clip.lane);
        if (type == ClipboardType.SOUND)
            return bankMode().offers(SoundPresets.engine(clip.source.pattern, clip.lane));
        return true;
    }

    void pasteConsole(ClipboardType type, int lane, int sheet) {
        if (!canSaveScene() || !canPasteConsole(type, sheet)) return;
        ConsoleCopy clip = consoleCopy;
        if (type == ClipboardType.PATH) {
            pattern.copyPath(sheet, lane, clip.source.pattern, clip.lane);
            edited();
            return;
        }
        boolean wholeBank = type == ClipboardType.BANK;
        int mask = wholeBank ? TrkrAudio.ALL_LANES : 1 << lane;
        String[] sources = new String[Pattern.GROUPS];
        boolean[] cues = new boolean[Pattern.GROUPS];
        int[] sensitivity = new int[Pattern.GROUPS];
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            if ((mask & 1 << g) == 0) continue;
            int sourceLane = wholeBank ? g : clip.lane;
            boolean hasWav = wholeBank || Pattern.usesSample(clip.source.pattern.group(sourceLane, 0));
            sources[g] = hasWav ? clip.source.wavs[sourceLane] : "";
            cues[g] = hasWav && clip.source.cues[sourceLane];
            sensitivity[g] = transientSensitivity(sourceLane, sources[g]);
        }
        loadStatus = "PASTING  " + clip.label;
        consolePastePending = sceneLoading = true;
        loadingSamples = mask;
        releaseValueControls();
        invalidateControls();
        int rate = audio.sampleRate();
        files.execute(() -> {
            ReadyWav[] prepared = new ReadyWav[Pattern.GROUPS];
            try {
                for (int g = 0; g < Pattern.GROUPS; ++g)
                    if (sources[g] != null && !sources[g].isEmpty())
                        prepared[g] = readWav(Uri.parse(sources[g]), rate, cues[g], cues[g], g, sensitivity[g]);
                ui.post(() -> applyConsolePaste(clip, lane, wholeBank, mask, sources, cues, prepared, rate));
            } catch (IOException | SecurityException failure) {
                discardWavs(prepared);
                ui.post(() -> finishConsolePaste("Paste canceled. " + failure.getMessage()));
            }
        });
    }

    private void applyConsolePaste(ConsoleCopy clip, int lane, boolean wholeBank, int mask,
                                   String[] sources, boolean[] cues, ReadyWav[] prepared, int rate) {
        if (destroyed || rate != audio.sampleRate()) {
            discardWavs(prepared);
            finishConsolePaste("Output changed. Try pasting again.");
            return;
        }
        TrkrBanks.Slot target = currentBank();
        Pattern next = new Pattern(wholeBank ? clip.source.pattern : pattern);
        if (!wholeBank) next.copySound(lane, clip.source.pattern, clip.lane);
        next.setTempo(banks.tempo());
        long[] handles = new long[Pattern.GROUPS];
        for (int g = 0; g < handles.length; ++g) if (prepared[g] != null) handles[g] = prepared[g].handle;
        if (wholeBank) {
            // Keep the target silent while its engine switches modes. Other banks keep running.
            audio.controlBank(target.index, new TrkrAudio.BankControls(-1, target.controllers,
                target.highResolution, target.glide, 0, false, 0, target.mode == TrkrBanks.Mode.SYNTH));
        }
        boolean queued = audio.queueLoad(next, song.patternWarpOffsets(next, !wholeBank), handles, mask, wholeBank, () -> {
            if (wholeBank) {
                target.pattern = next;
                target.mode = clip.source.mode;
                target.lanes = clip.source.lanes;
                target.running = clip.source.running;
                target.highResolution = clip.source.paired;
                target.glide = clip.source.glide;
                target.muted = clip.source.muted;
                target.level = clip.source.level;
                System.arraycopy(clip.source.ccs, 0, target.controllers, 0, Pattern.GROUPS);
                target.saveControls();
                audio.controlBank(target.index, target.controls());
                BankMedia media = bankMedia[target.index];
                media.group = group;
                media.plane = plane;
                media.cell = cell;
                bindBank(target.index);
                bankPickerMode = target.mode.ordinal();
                tableHistory.reset(pattern);
                lockUndo = null;
                newClipboardSelection();
            } else pattern.copySound(lane, clip.source.pattern, clip.lane);
            loadingSamples = 0;
            SharedPreferences.Editor save = bankStore.edit();
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if ((mask & 1 << g) == 0) continue;
                ++sampleGeneration[g];
                ++soundSelection[g];
                acceptWav(g, prepared[g]);
                if (sources[g].isEmpty()) save.remove("wav." + g).remove("wav.cues." + g);
                else {
                    save.putString("wav." + g, sources[g]).putBoolean("wav.cues." + g, cues[g]);
                    store.edit().putInt(transientSensitivityKey(g, sources[g]), prepared[g].source.transientSensitivity).apply();
                }
                matchSampleRate(g, audio.sampleRate());
            }
            pattern.writePreferences(save);
            save.apply();
            ++editVersion;
            audio.change(pattern);
            song.refreshPatternWarp();
            finishConsolePaste("");
        });
        if (!queued) {
            if (wholeBank) audio.controlBank(target.index, target.controls());
            discardWavs(prepared);
            finishConsolePaste("Paste canceled. Audio is unavailable.");
        }
    }

    private void finishConsolePaste(String message) {
        if (destroyed) return;
        loadStatus = "";
        loadingSamples = 0;
        consolePastePending = sceneLoading = false;
        if (!message.isEmpty()) toast(message);
        invalidateControls();
    }

    void toggleClipboard() {
        if (!clipboardOpen && song.active()) return;
        if (!clipboardOpen && surface != GRID) openGridEditor();
        if (clipboardOpen) {
            clipboardOpen = false;
            if (clipboard != null && clipboard.cut) clipboard = null;
        } else {
            if (soundBrowser != null) closeSoundBrowser();
            clearController();
            showMeters(false);
            if (locksView) leaveLocks();
            clipboardOpen = true;
            clipboardPlacing = clipboard != null && clipboard.timingOnly() == microtimeGrid;
            clipboardTarget = -1;
            clipboardSelection = null;
        }
        invalidateControls();
    }

    void selectClipboardCell(int address, boolean start) {
        cell = address;
        if (clipboardPlacing) clipboardTarget = address;
        else {
            if (start) clipboardAnchor = address;
            clipboardSelection = new GridClipboard.Area(clipboardAnchor, address);
        }
        invalidateControls();
    }

    void captureClipboard(boolean cut) {
        if (clipboardSelection == null || song.active()) return;
        int planes = clipboardScope();
        clipboard = new GridClipboard(pattern, clipboardSelection, planes, cut, editVersion, group);
        clipboardPlacing = true;
        clipboardSelection = null;
        clipboardTarget = -1;
        invalidateControls();
    }

    void deleteClipboardSelection() {
        if (clipboardSelection == null || song.active()) return;
        if (microtimeGrid) GridClipboard.clearMicrotime(pattern, clipboardSelection);
        else GridClipboard.delete(pattern, clipboardSelection, clipboardScope());
        clipboardSelection = null;
        edited();
    }

    int clipboardScope() {
        return microtimeGrid ? GridClipboard.MICROTIME : clipboardAllPlanes ? GridClipboard.ALL_PLANES : 1 << plane;
    }

    void changeTableHistory(boolean redo) {
        if (song.active()) return;
        if (redo ? tableHistory.redo(pattern) : tableHistory.undo(pattern)) finishTableRestore();
    }

    boolean canRestoreSavedTables() {
        return !song.active() && song.selectedPattern() != null;
    }

    void restoreSavedTables() {
        if (song.active()) return;
        ProjectLibrary.Entry saved = song.selectedPattern();
        if (saved == null || pattern.sameTables(saved.pattern)) return;
        song.endWarpAudition();
        pattern.copyTables(saved.pattern);
        finishTableRestore();
    }

    private void finishTableRestore() {
        lockUndo = null;
        if (clipboard != null && clipboard.cut) newClipboardSelection();
        tablesChanged();
    }

    void newClipboardSelection() {
        // Discard any pending move. A previous copy can remain available when the panel is reopened.
        if (clipboard != null && clipboard.cut) clipboard = null;
        clipboardPlacing = false;
        clipboardSelection = null;
        clipboardTarget = -1;
        invalidateControls();
    }

    void pasteClipboard() {
        if (clipboard == null || clipboardTarget < 0 || song.active()) return;
        String error = clipboard.paste(pattern, clipboardTarget, editVersion);
        if (error != null) {
            toast(error);
            return;
        }
        if (clipboard.cut) {
            clipboard = null;
            newClipboardSelection();
        }
        edited();
    }

    void toggleLocksView() {
        if (surface != GRID) selectSurface(GRID);
        if (microtimeGrid) selectPlane(0);
        if (midiCcBank()) return;
        if (song.active()) return;
        if (locksView) {
            leaveLocks();
            return;
        }
        if (clipboardOpen) toggleClipboard();
        if (soundBrowser != null) closeSoundBrowser();
        showMeters(false);
        lockParentPage = page;
        lockParentPlane = plane;
        lockParentGroup = group;
        lockParentCell = cell;
        lockParentMode = envelopePage;
        lockParentFocus = envelopeFocus;
        locksView = true;
        plane = 0;
        page = EDIT;
        envelopeEditing = false;
        invalidateControls();
    }

    private void leaveLocks() {
        locksView = false;
        page = lockParentPage;
        plane = lockParentPlane;
        group = lockParentGroup;
        selectGridCell(pattern.clipCell(lockParentCell));
        envelopePage = lockParentMode;
        envelopeFocus = lockParentFocus;
        envelopeEditing = false;
        invalidateControls();
    }

    void selectDeckPage(int target) {
        if (outputPanel) closeOutput();
        if (chainsPanel) closeChains();
        if (target != TIMING && timingUpper) {
            grid.finishTempo();
            timingUpper = false;
        }
        bankPicker = bankMixer = false;
        if (target == PROJECT && page != PROJECT) sceneLibrary = true;
        if (song.active() && target != PROJECT && target != TIMING && target != SETUP) return;
        if (song.startingSong() && target != PROJECT) song.stop();
        if (soundBrowser != null) closeSoundBrowser();
        if (target == ENGINE && (page == ENGINE || page == EDIT)) return;
        if (locksView) leaveLocks();
        if (page == MIXER && target != MIXER) {
            finishMixerDrag();
            mixEditorVisible = false;
        }
        page = target == ENGINE && soundEdit[group] ? EDIT : target;
        envelopeEditing = false;
        invalidateControls();
    }

    void selectSoundSection(int section) {
        if (song.active()) return;
        if (section == 3) {
            closeSoundEditor();
            return;
        }
        if (locksView) return;
        if (soundBrowser != null) closeSoundBrowser();
        if (section == 0) {
            openSoundBrowser();
            return;
        }
        page = section == 2 ? EDIT : ENGINE;
        soundEdit[group] = page == EDIT;
        envelopeEditing = false;
        invalidateControls();
    }

    void selectLockCell(int address) {
        selectGridCell(address);
        envelopeEditing = false;
        invalidateControls();
    }

    boolean editingLocks() { return locksView && !song.active(); }

    void bypassLocks() {
        if (!editingLocks()) return;
        pattern.toggleLocksBypass();
        edited();
    }

    void adjust(int amount, boolean repeating) {
        if (amount == 0 || song.active() || editingLocks()) return;
        if (microtimeGrid) {
            int key = -(group * Pattern.CELLS + cell + 2);
            int before = pattern.editableCellMicrotime(group, cell);
            int next = Pattern.clampMicrotime(before + amount);
            if (before != next) {
                pattern.setCellMicrotime(cell, next);
                edited(repeating && key == stickHistoryKey && editVersion == stickHistoryRevision);
                stickHistoryKey = key;
                stickHistoryRevision = editVersion;
            }
            return;
        }
        int key = (plane * Pattern.GROUPS + group) * Pattern.CELLS + cell;
        boolean continuing = repeating && key == stickHistoryKey && editVersion == stickHistoryRevision;
        boolean wasBlank = plane == 0 && pattern.blank(group, cell);
        if (wasBlank) pattern.setBlank(group, cell, false);
        if (!midiCcBank() && plane == 0 && pattern.slices(group)) {
            int count = sliceCount(group);
            int current = pattern.slice(group, cell);
            pattern.setSlice(group, cell, Math.min(count - 1, current + amount));
            if (!wasBlank && pattern.slice(group, cell) == current) return;
            edited(continuing);
            stickHistoryKey = key;
            stickHistoryRevision = editVersion;
            if (!audio.playing) audio.preview(group, cell);
            return;
        }
        if (!midiCcBank() && plane == 0 && pattern.group(group, 4) == 2) {
            boolean hit = amount > 0;
            if (!wasBlank && pattern.gate(cell) == hit) return;
            pattern.setGate(cell, hit);
        } else {
            int current = pattern.value(plane, cell);
            int next = !midiCcBank() && plane == 0 && pattern.group(group, 4) == 0
                ? pattern.stepPitch(current, amount) : current + amount;
            pattern.set(plane, cell, next);
            if (!wasBlank && pattern.value(plane, cell) == current) return;
        }
        edited(continuing);
        stickHistoryKey = key;
        stickHistoryRevision = editVersion;
    }

    void toggleHit() {
        boolean open = pattern.toggleTriggerHit(group, cell);
        edited();
        if (open && !audio.playing) audio.preview(group, cell);
    }

    void rhythmFill(boolean euclidean) {
        if (euclidean) pattern.euclideanRhythm(group);
        else pattern.randomizeRhythm(group, !midiCcBank() && pattern.slices(group) ? sliceCount(group) : 0, random);
        edited();
        Log.i("TRKR", (euclidean ? "Euclidean" : "Weighted random") + " rhythm "
            + (pattern.pathScope ? "path" : "table") + " hits=" + pattern.rhythmHits(group)
            + " cells=" + pattern.rhythmSize(group));
    }

    private void chooseTimingOffset(int address, int lane) {
        if (song.active()) return;
        Pattern target = pattern;
        int limit = Pattern.MAX_MICROTIME_MS;
        int value = target.editableCellMicrotime(lane, address);
        TextView title = DeckStyle.label(this);
        title.setText("Offset");
        title.setTextColor(PanelView.DIM);
        EditText input = DeckStyle.input(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setSingleLine(true);
        input.setTextSize(16);
        input.setIncludeFontPadding(false);
        input.setTypeface(DeckStyle.regular(this));
        input.setSelectAllOnFocus(true);
        input.setContentDescription("Offset in milliseconds");
        input.setText(Integer.toString(value));
        input.setPadding(0, 0, 0, 0);
        input.setMinWidth(0);
        input.setMinHeight(DeckStyle.dp(this, 40));
        input.setBackground(null);
        LinearLayout entry = new LinearLayout(this);
        entry.setAddStatesFromChildren(true);
        entry.setGravity(android.view.Gravity.CENTER_VERTICAL);
        entry.addView(input, new LinearLayout.LayoutParams(-2, -2));
        TextView unit = DeckStyle.label(this);
        unit.setText(" MS");
        unit.setTextSize(16);
        entry.addView(unit);
        entry.setOnClickListener(v -> {
            input.requestFocusFromTouch();
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                    .showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        entry.setFocusable(false);
        entry.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        SeekBar slider = DeckStyle.slider(this);
        slider.setMax(2 * limit);
        slider.setKeyProgressIncrement(1);
        slider.setProgress(value + limit);
        slider.setContentDescription("Offset slider");
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
            public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (user) {
                    input.setText(Integer.toString(progress - limit));
                    input.setSelection(input.length());
                }
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            public void onTextChanged(CharSequence text, int start, int before, int count) {
                try {
                    int offset = Integer.parseInt(text.toString());
                    if (offset == Pattern.clampMicrotime(offset)) {
                        slider.setProgress(offset + limit);
                        input.setError(null);
                    }
                } catch (NumberFormatException ignored) {}
            }
            public void afterTextChanged(Editable text) {}
        });
        LinearLayout card = PopupInk.parameterBox(title, entry, slider);
        LinearLayout scale = new LinearLayout(this);
        for (int i = -1; i <= 1; i++) {
            TextView tick = DeckStyle.label(this);
            tick.setText(i == -1 ? "−" + limit : i == 0 ? "0" : "+" + limit);
            tick.setTextSize(11);
            tick.setTextColor(PanelView.DIM);
            tick.setGravity(i < 0 ? android.view.Gravity.START : i > 0 ? android.view.Gravity.END : android.view.Gravity.CENTER);
            scale.addView(tick, new LinearLayout.LayoutParams(0, -2, 1));
        }
        card.addView(scale);
        DeckDialog prompt = dialog().setTitle("Microtime  ·  " + Pattern.PADS[lane] + " " + TrkrView.coordinate(address))
            .setView(card).setNegativeButton("Cancel", null).setPositiveButton("Set", null).create();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            try {
                int offset = Integer.parseInt(input.getText().toString());
                if (offset != Pattern.clampMicrotime(offset)) throw new NumberFormatException();
                if (pattern == target) writeCellMicrotime(address, offset);
                prompt.dismiss();
            } catch (NumberFormatException invalid) {
                input.setError("Enter −" + limit + " to +" + limit + " ms");
                input.requestFocus();
            }
        });
        prompt.show();
    }

    void editCellValue(int p, int address, int g) {
        if (p == Pattern.MICROTIME) {
            chooseTimingOffset(address, g);
            return;
        }

        if (!midiCcBank() && p == 0 && pattern.slices(g)) {
            chooseCellSlice(address, g);
            return;
        }
        if (p == 3 && !midiCcBank()) {
            int fx = pattern.value(3, address);
            if (fx >= Burst.FIRST_FX && fx < Pattern.GLITCH_FX) openBurst(address);
            else chooseCellFx(address);
            return;
        }
        plane = p;
        group = g;
        cell = address;
        page = TABLE;
        invalidateControls();
    }

    boolean usesHeadMap(int head) {
        int model = pattern.group(head, 0), field = SamplePatch.regionSourceField(model);
        return Pattern.usesRegions(model) && (field < 0 || pattern.voice(head, model, field) == 0);
    }

    int sliceCount(int g) {
        int model = pattern.group(g, 0), mapField = SamplePatch.regionSourceField(model);
        int map = mapField < 0 ? 0 : pattern.voice(g, model, mapField);
        int equal = map == 0 ? pattern.group(g, 5) : pattern.voice(g, model, SamplePatch.regionCountField(model));
        int position = mapField < 0 ? 50 : pattern.voice(g, model, SamplePatch.regionPositionField(model));
        int field = mapField < 0 ? 100 : pattern.voice(g, model, SamplePatch.regionWidthField(model));
        return regionCount(g, map, equal, position, field);
    }

    private int regionCount(int g, int map, int equal, int position, int field) {
        if (sampleSources[g] == null) return equal;
        int frames = sampleFrames[g], width = Math.max(1, frames * field / 100);
        int start = Math.max(0, Math.min(frames - width, frames * position / 100 - width / 2)), end = start + width;
        int[] marks = sliceMarkers(sampleSources[g], map);
        if (marks == null) return Math.min(equal, width);

        int count = 1;
        for (int marker : marks) if (marker > start && marker < end) count++;
        return count;
    }

    private static int[] sliceMarkers(PlaybackSource source, int map) {
        if (map == 0) return source.cuts;
        if ((map == SamplePatch.MAP_WAV_CUES || map == SamplePatch.MAP_AUTO)
                && source.fileCuts != null && source.fileCuts.length > 1) return source.fileCuts;
        if ((map == SamplePatch.MAP_TRANSIENTS || map == SamplePatch.MAP_AUTO)
                && source.transientCuts != null && source.transientCuts.length > 1) return source.transientCuts;
        return null;
    }

    int embeddedCueCount(int head) {
        PlaybackSource source = sampleSources[head];
        return source == null ? 0 : source.embeddedCueCount;
    }

    String transientRegionCount(int head, int model, java.util.function.IntUnaryOperator parameters) {
        if (sampleSources[head] == null) return "—";
        int count = regionCount(head, SamplePatch.MAP_TRANSIENTS, parameters.applyAsInt(SamplePatch.regionCountField(model)),
            parameters.applyAsInt(SamplePatch.regionPositionField(model)),
            parameters.applyAsInt(SamplePatch.regionWidthField(model)));
        return Integer.toString(count);
    }

    String regionMapStatus(int head, int mapField) {
        PlaybackSource source = sampleSources[head];
        if (source == null) return "NO WAV LOADED";
        int map = pattern.voice(head, pattern.group(head, 0), mapField);
        int[] markers = sliceMarkers(source, map);
        int count = sliceCount(head);
        String regions = count + (count == 1 ? " REGION" : " REGIONS");
        if (map == SamplePatch.MAP_WAV_CUES)
            return (markers == null ? "EQUAL FALLBACK · " : "ACTIVE · ") + regions;
        if (map == SamplePatch.MAP_TRANSIENTS)
            return markers == null ? "NO ONSETS · EQUAL FALLBACK" : "TRANSIENTS";
        if (markers == null) return "EQUAL · " + regions;
        return (markers == source.transientCuts ? "TRANSIENTS · " : "WAV CUES · ") + regions;
    }

    private String[] sliceNames(int head) {
        PlaybackSource source = sampleSources[head];
        if (source == null || source.fileCuts == null) return null;
        int model = pattern.group(head, 0), field = SamplePatch.regionSourceField(model);
        int map = field < 0 ? 0 : pattern.voice(head, model, field);
        if (sliceMarkers(source, map) != source.fileCuts
                || (field >= 0 && pattern.voice(head, model, SamplePatch.regionWidthField(model)) != 100)) return null;
        return sampleCueNames[head];
    }

    void chooseCellSlice(int address, int g) {
        Pattern target = pattern;
        int count = sliceCount(g), generation = sampleGeneration[g], current = target.slice(g, address);
        String[] choices = new String[count + 1];
        choices[count] = "Rest";
        String[] cues = sliceNames(g);
        for (int i = 0; i < count; ++i) {
            String name = cues == null ? "" : cues[i];
            choices[i] = Pattern.sliceLabel(i) + (name.isEmpty() ? "" : "  ·  " + name);
        }
        dialog().setTitle("Slice  ·  " + Pattern.PADS[g] + " " + TrkrView.coordinate(address))
            .setSingleChoiceItems(choices, target.blank(g, address) ? count : current < count ? current : -1, (d, selected) -> {
                if (pattern == target && generation == sampleGeneration[g] && target.slices(g)
                        && target.containsCell(address) && count == sliceCount(g)) {
                    if (selected == count) target.setBlank(g, address, true);
                    else target.setSlice(g, address, selected);
                    edited();
                    if (!audio.playing) audio.preview(g, address);
                }
                d.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    void openBurst(int address) {
        selectPlane(3);
        int fx = pattern.value(3, address);
        BurstEditor.show(this, address, fx == Pattern.GLITCH_FX ? 0 : Math.max(0, fx - Burst.FIRST_FX));
    }

    void chooseCellFx(int address) {
        String[] effects = Arrays.copyOf(Pattern.FX, Burst.FIRST_FX + 2);
        effects[Burst.FIRST_FX] = "BURST…";
        int glitchChoice = Burst.FIRST_FX + 1;
        effects[glitchChoice] = "GLITCH";
        int value = pattern.value(3, address);
        int current = value == Pattern.GLITCH_FX ? glitchChoice : Math.min(value, Burst.FIRST_FX);
        dialog().setTitle("Cell action").setSingleChoiceItems(effects, current, (d, i) -> {
            d.dismiss();
            if (i == Burst.FIRST_FX) openBurst(address);
            else {
                pattern.set(3, address, i == glitchChoice ? Pattern.GLITCH_FX : i);
                edited();
            }
        }).setNegativeButton("Cancel", null).show();
    }

    void editGlitch() {
        if (!song.active()) EffectEditor.showGlitch(this, group);
    }

    void choosePitchTable(boolean fill) {
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        LinearLayout key = new LinearLayout(this);
        choices.addView(key);
        DeckChoice root = tableChoice(pitchChoiceColumn(key), "Root", Pattern.NOTES, pattern.root);
        DeckChoice scale = tableChoice(pitchChoiceColumn(key), "Scale", Pattern.SCALES, pattern.scale);
        DeckDialog.Builder dialog = dialog().setTitle(fill ? "Pitch fill" : "Pitch scale")
            .setView(choices).setNegativeButton("Close", null);
        if (fill) {
            LinearLayout row = new LinearLayout(this);
            choices.addView(row);
            DeckChoice order = tableChoice(pitchChoiceColumn(row), "Order",
                new String[]{"Ascending", "Descending", "Shuffle"}, 0);
            DeckChoice octave = tableChoice(pitchChoiceColumn(row), "Start octave",
                new String[]{"-1", "0", "1", "2", "3", "4", "5", "6", "7", "8"}, 3);
            DeckChoice span = tableChoice(pitchChoiceColumn(row), "Octaves",
                new String[]{"1", "2", "3", "4"}, 2);
            dialog.setMessage(pattern.pathScope ? "Scope · Selected path" : "Scope · Whole table")
                .setPositiveButton("Fill", (window, which) -> {
                    pattern.root = root.selected();
                    pattern.scale = scale.selected();
                    pattern.fillPitches(group, octave.selected() - 1, span.selected() + 1,
                        Pattern.PitchOrder.values()[order.selected()], random);
                    edited();
                });
        } else {
            DeckChoice format = tableChoice(choices, "Pitch readout",
                new String[]{"Note names", "MIDI numbers"}, pattern.noteNumbers ? 1 : 0);
            dialog.setPositiveButton("Apply", (window, which) -> {
                if (pattern.root == root.selected() && pattern.scale == scale.selected()
                    && pattern.noteNumbers == (format.selected() != 0)) return;
                pattern.root = root.selected();
                pattern.scale = scale.selected();
                pattern.noteNumbers = format.selected() != 0;
                edited();
            });
        }
        dialog.show();
    }

    private LinearLayout pitchChoiceColumn(LinearLayout row) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) space.setMarginStart(DeckStyle.dp(this, 8));
        row.addView(column, space);
        return column;
    }

    DeckChoice tableChoice(LinearLayout parent, String label, String[] items, int selection) {
        DeckChoice picker = new DeckChoice(this, label, items, selection);
        TextView title = DeckStyle.label(this);
        title.setText(PanelView.caps(label));
        title.setTextColor(PanelView.DIM);
        title.setLabelFor(picker.getId());
        parent.addView(title);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, -2);
        space.bottomMargin = DeckStyle.dp(this, 9);
        parent.addView(picker, space);
        return picker;
    }

    void fill(boolean euclid, boolean shuffle) {
        pattern.fill(plane, group, euclid, shuffle ? random : null);
        edited();
    }

    void setProjectTempo(int bpm, boolean dragging) {
        if (song.active()) return;
        int previous = pattern.tempo();
        pattern.setTempo(bpm);
        if (pattern.tempo() == previous) return;
        audio.setTempo(pattern.tempo());
        banks.setTempo(pattern.tempo());
        if (dragging) {
            audio.change(pattern);
            invalidateControls();
        } else {
            edited();
        }
    }

    void togglePlay() {
        if (song.active() || sceneLoading) return;
        if (chains.active()) {
            if (audio.playing) chains.pause();
            else chains.play();
            return;
        }
        traceNavigation(audio.playing ? "Stop" : "Play");
        audio.playing = !audio.playing;
        if (!audio.playing) audio.midi.silence();
        invalidateControls();
    }

    void loadSample() {
        if (bankMode() != TrkrBanks.Mode.SAMPLE) {
            toast("Choose a Sample bank to load WAVs");
            return;
        }
        int target = group;
        song.chooseWav(target, () -> browseSample(target));
    }

    private void browseSample(int target) {
        sampleTarget = target;
        Intent chooser = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        chooser.setType("audio/*");
        chooser.addCategory(Intent.CATEGORY_OPENABLE);
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(song.initialFolder(chooser), LOAD_WAV); }
        catch (android.content.ActivityNotFoundException unavailable) { toast("No file picker"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == TrkrRecording.SCREEN_PERMISSION) {
            recording.screenResult(result, data);
            return;
        }
        if (request == TrkrRecording.EXPORT_TAKE) {
            recording.exportResult(result == RESULT_OK && data != null ? data.getData() : null);
            return;
        }
        if (request == SongDesk.CHOOSE_TRKR_FOLDER) {
            if (result == RESULT_OK) song.folderResult(data);
            return;
        }
        if (request == SAVE_MARKED_WAV) {
            SliceEditor job = pendingSliceSave;
            pendingSliceSave = null;
            if (result == RESULT_OK && data != null && data.getData() != null) {
                if (job != null) saveMarkedWav(job, data);
                else toast("WAV export was interrupted");
            }
            return;
        }
        if (request == SongDesk.SAVE_ARCHIVE || request == SongDesk.OPEN_SONG || request == SongDesk.OPEN_PACK
                || request == SongDesk.SAVE_TABLES || request == SongDesk.OPEN_TABLES) {
            song.result(request, result == RESULT_OK && data != null ? data.getData() : null);
            return;
        }
        if (request != LOAD_WAV || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        int target = sampleTarget;
        DeckDialog prompt = dialog().setTitle(sampleTitle(uri))
            .setNeutralButton("Audition", null).setNegativeButton("Cancel", null)
            .setPositiveButton("Load", (d, w) -> loadPickedSample(target, uri)).show();
        attachWavAudition(prompt, () -> uri);
    }

    private void loadPickedSample(int target, Uri uri) {
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException temporary) {
            toast("This provider grants access for this session only");
        }
        load(target, uri, true);
    }

    private static final class Audition {
        final long sample, duration;
        Audition(long sample, long duration) { this.sample = sample; this.duration = duration; }
    }

    void attachWavAudition(DeckDialog prompt, Supplier<Uri> selection) {
        attachAudition(prompt, () -> {
            Uri uri = selection.get();
            if (uri == null) return null;
            return () -> {
                Wav wav = Wav.read(getContentResolver().openInputStream(uri));
                return new Audition(TrkrAudio.prepareWavPreview(wav), wav.sourceFrames * 1000L / wav.sourceRate);
            };
        });
    }

    void attachKitAudition(DeckDialog prompt, ProjectLibrary.Kit kit) {
        attachAudition(prompt, () -> {
            int rate = Wav.PLAYBACK_RATE;
            return () -> {
                long[] samples = new long[Pattern.GROUPS];
                try {
                    for (int lane = 0; lane < samples.length; ++lane) {
                        if (kit.sources[lane].isEmpty() || !Pattern.usesSample(kit.sound.group(lane, 0))) continue;
                        samples[lane] = readWav(Uri.parse(kit.sources[lane]), rate, (kit.cueMask & (1 << lane)) != 0,
                            false, lane).handle;
                    }
                    return new Audition(TrkrAudio.renderKitAudition(kit.sound, samples, rate), TrkrAudio.KIT_AUDITION_MS);
                } finally {
                    for (long sample : samples) if (sample != 0) TrkrAudio.discardSample(sample);
                }
            };
        });
    }

    private void attachAudition(DeckDialog prompt, Supplier<java.util.concurrent.Callable<Audition>> selection) {
        stopWavAudition();
        wavAuditionDialog = prompt;
        Button button = prompt.getButton(DeckDialog.BUTTON_NEUTRAL);
        button.setOnClickListener(v -> {
            if (wavAuditionPlaying) { stopWavAudition(); return; }
            java.util.concurrent.Callable<Audition> render = selection.get();
            if (render == null) return;
            int request = ++wavAuditionRequest;
            wavAuditionPlaying = true;
            button.setText("Stop");
            files.execute(() -> {
                try {
                    Audition take = render.call();
                    if (take.sample == 0) throw new IOException("No audible preview");
                    ui.post(() -> {
                        if (destroyed || !visible || !prompt.isShowing() || wavAuditionRequest != request) {
                            TrkrAudio.discardSample(take.sample);
                            return;
                        }
                        audio.previewWav(take.sample);
                        ui.postDelayed(() -> {
                            if (wavAuditionRequest == request) {
                                wavAuditionPlaying = false;
                                button.setText("Audition");
                            }
                        }, take.duration);
                    });
                } catch (Exception failure) {
                    ui.post(() -> {
                        if (destroyed || wavAuditionRequest != request) return;
                        stopWavAudition();
                        toast("Could not audition. " + failure.getMessage());
                    });
                }
            });
        });
        prompt.setOnDismissListener(d -> {
            if (wavAuditionDialog != prompt) return;
            stopWavAudition();
            wavAuditionDialog = null;
        });
    }

    void stopWavAudition() {
        if (wavAuditionDialog == null) return;
        if (wavAuditionPlaying) {
            ++wavAuditionRequest;
            wavAuditionPlaying = false;
            wavAuditionDialog.getButton(DeckDialog.BUTTON_NEUTRAL).setText("Audition");
        }
        audio.stopWavPreview();
    }

    private void load(int g, Uri uri, boolean selected) {
        load(g, uri, selected, selected || fileSlices(g), false);
    }

    String sampleUri(int group) { return bankStore.getString("wav." + group, ""); }

    boolean fileSlices(int g) { return bankStore.getBoolean("wav.cues." + g, false); }

    int fileSliceMask() {
        int mask = 0;
        for (int g = 0; g < Pattern.GROUPS; ++g) if (fileSlices(g)) mask |= 1 << g;
        return mask;
    }

    void toggleFileSlices() {
        String source = bankStore.getString("wav." + group, "");
        if (source.isEmpty()) { toast("Load a WAV first"); return; }
        load(group, Uri.parse(source), false, !fileSlices(group), true);
    }

    private void load(int g, Uri uri, boolean selected, boolean readCues, boolean changeMode) {
        load(g, uri, selected, readCues, changeMode, null);
    }

    void loadSharedSample(int target, Uri source, String name) {
        int generation = ++sampleGeneration[target];
        files.execute(() -> {
            File destination = null;
            try {
                File folder = java.nio.file.Files.createTempDirectory(getFilesDir().toPath(), "web-wav-").toFile();
                destination = new File(folder, name.replace('/', '_').replace('\\', '_'));
                try (java.io.InputStream input = getContentResolver().openInputStream(source);
                     java.io.OutputStream output = new java.io.FileOutputStream(destination)) {
                    if (input == null) throw new IOException("Cannot read the WAV.");
                    byte[] buffer = new byte[32768];
                    long total = 0;
                    for (int n; (n = input.read(buffer)) != -1;) {
                        if ((total += n) > Wav.MAX_FILE_BYTES) throw new IOException("WAV exceeds the sample size limit.");
                        output.write(buffer, 0, n);
                    }
                }
                File ready = destination;
                ui.post(() -> {
                    if (destroyed || sampleGeneration[target] != generation) {
                        deleteSharedSample(ready);
                        return;
                    }
                    load(target, Uri.fromFile(ready), true, true, false, ready);
                });
            } catch (IOException | SecurityException failure) {
                if (destination != null) deleteSharedSample(destination);
                ui.post(() -> { if (!destroyed) toast("Could not save WAV. " + failure.getMessage()); });
            }
        });
    }

    private static void deleteSharedSample(File owned) {
        if (owned == null) return;
        owned.delete();
        owned.getParentFile().delete();
    }

    private void load(int g, Uri uri, boolean selected, boolean readCues, boolean changeMode, File owned) {
        load(g, uri, selected, readCues, changeMode, owned, 0, null);
    }

    private void load(int g, Uri uri, boolean selected, boolean readCues, boolean changeMode, File owned,
                      int soundChoice, Runnable ready) {
        Pattern expected = pattern;
        int generation = ++sampleGeneration[g];
        int bank = banks.selected;
        files.execute(() -> {
            try {
                ReadyWav wav = readWav(uri, audio.sampleRate(), readCues, readCues && changeMode, g);
                boolean marked = wav.source.cuts != null;
                ui.post(() -> {
                    if (destroyed || bank != banks.selected || generation != sampleGeneration[g]
                            || (selected && bankMode() != TrkrBanks.Mode.SAMPLE && !Pattern.usesSample(pattern.group(g, 0)))
                            || (ready != null && (pattern != expected || soundSelection[g] != soundChoice || song.active()))) {
                        TrkrAudio.discardSample(wav.handle);
                        deleteSharedSample(owned);
                        return;
                    }
                    audio.setSample(g, wav.handle);
                    acceptWav(g, wav);
                    matchSampleRate(g, audio.sampleRate());
                    if (selected) {
                        if (bankMode() == TrkrBanks.Mode.SAMPLE && !Pattern.usesSample(pattern.group(g, 0)))
                            pattern.setGroup(g, 0, SoundPresets.SAMPLE_MODEL);
                        bankStore.edit().putString("wav." + g, uri.toString()).putBoolean("wav.cues." + g, marked).apply();
                        edited();
                    } else {
                        if (changeMode) bankStore.edit().putBoolean("wav.cues." + g, marked).apply();
                        invalidateControls();
                    }
                    if (ready != null) ready.run();
                });
            } catch (IOException | SecurityException failure) {
                deleteSharedSample(owned);
                ui.post(() -> {
                    if (destroyed || bank != banks.selected || generation != sampleGeneration[g]
                            || (ready != null && (pattern != expected || soundSelection[g] != soundChoice || song.active()))) return;
                    if (selected || changeMode) toast(failure.getMessage());
                    else {
                        sampleName[g] = "RELINK WAV";
                        invalidateControls();
                    }
                });
            }
        });
    }

    private ReadyWav readWav(Uri uri, int rate, boolean readCues, boolean requireCues, int g) throws IOException {
        return readWav(uri, rate, readCues, requireCues, g, transientSensitivity(g, uri.toString()));
    }

    private ReadyWav readWav(Uri uri, int rate, boolean readCues, boolean requireCues, int g, int transientSensitivity)
            throws IOException {
        Wav wav = Wav.read(getContentResolver().openInputStream(uri), rate);
        List<WavCues.Cue> cues;
        try {
            cues = readSampleCues(uri, wav.sourceFrames);
        } catch (IOException | SecurityException unavailable) {
            cues = java.util.Collections.emptyList();
            Log.i("TRKR", "WAV cues unavailable for " + Pattern.PADS[g], unavailable);
        }
        int[] fileCuts = cueFrames(cues), cuts = readCues ? fileCuts : null;
        String[] names = fileCuts == null ? null : cues.stream().map(cue -> cue.name).toArray(String[]::new);
        if (requireCues && cuts == null) throw new IOException("This WAV has no usable cue markers");
        int cueEnd = cues.isEmpty() ? 0 : cues.size() > 1 ? cues.get(1).frame : wav.sourceFrames;
        String name = "file".equals(uri.getScheme()) ? new File(uri.getPath()).getName() : sampleTitle(uri);
        long handle = TrkrAudio.preparePlaybackSample(wav, cuts, fileCuts, transientSensitivity);
        if (handle == 0) throw new IOException("Sample could not be prepared");
        Log.i("TRKR", "Sample " + Pattern.PADS[g] + " " + wav.sourceRate + " -> " + wav.rate + " Hz PCM16");
        PlaybackSource source = new PlaybackSource(uri, cuts, fileCuts, TrkrAudio.preparedTransientCuts(handle),
            WavCues.embeddedCount(cues), wav.rate, transientSensitivity);
        return new ReadyWav(handle, source, wav.sourceFrames, cueEnd, names, name);
    }

    private List<WavCues.Cue> readSampleCues(Uri uri, int frames) throws IOException {
        byte[] bytes = WavCues.readBytes(getContentResolver().openInputStream(uri));
        return WavCues.read(bytes, frames);
    }

    private static int[] cueFrames(List<WavCues.Cue> cues) {
        return cues.isEmpty() ? null : cues.stream().mapToInt(cue -> cue.frame).toArray();
    }

    long prepareKitSample(String source, boolean withCues, int rate, int transientSensitivity) throws IOException {
        Uri uri = Uri.parse(source);
        Wav wav = Wav.read(getContentResolver().openInputStream(uri), rate);
        int[] fileCuts = null;
        try {
            fileCuts = cueFrames(readSampleCues(uri, wav.sourceFrames));
        } catch (IOException | SecurityException unavailable) {
            if (withCues) throw unavailable;
            Log.i("TRKR", "Kit WAV cues unavailable", unavailable);
        }
        return TrkrAudio.preparePlaybackSample(wav, withCues ? fileCuts : null, fileCuts, transientSensitivity);
    }

    private void matchSampleRate(int g, int rate) {
        if ((loadingSamples & (1 << g)) != 0) return;
        PlaybackSource source = sampleSources[g];
        if (source == null || source.rate == rate) return;
        files.execute(() -> {
            if (audio.sampleRate() != rate) return;
            try {
                Wav wav = Wav.read(getContentResolver().openInputStream(source.uri), rate);
                long sample = TrkrAudio.preparePlaybackSample(wav, source.cuts, source.fileCuts, source.transientSensitivity);
                if (sample == 0) throw new IOException("Sample could not be prepared");
                int[] transients = TrkrAudio.preparedTransientCuts(sample);
                ui.post(() -> {
                    if (destroyed || (loadingSamples & (1 << g)) != 0 || sampleSources[g] != source
                            || audio.sampleRate() != rate || source.rate == rate) {
                        TrkrAudio.discardSample(sample);
                        return;
                    }
                    audio.setSample(g, sample);
                    source.transientCuts = transients;
                    source.rate = rate;
                    Log.i("TRKR", "Sample " + Pattern.PADS[g] + " prepared for " + rate + " Hz output");
                });
            } catch (IOException | SecurityException failure) {
                Log.w("TRKR", "Could not rematch sample " + Pattern.PADS[g] + " to " + rate + " Hz", failure);
            }
        });
    }

    private static String transientSensitivityKey(int head, String source) {
        return "wav.transientSensitivity." + head + "." + source;
    }

    int transientSensitivity(int head, String source) {
        return store.getInt(transientSensitivityKey(head, source), TrkrAudio.DEFAULT_TRANSIENT_SENSITIVITY);
    }

    int transientSensitivity(int head) {
        PlaybackSource source = sampleSources[head];
        return source == null ? TrkrAudio.DEFAULT_TRANSIENT_SENSITIVITY : source.transientSensitivity;
    }

    void setTransientSensitivity(int head, int value) {
        PlaybackSource source = sampleSources[head];
        if (source == null) { toast("Load a WAV first"); return; }
        int generation = sampleGeneration[head];
        if (value == source.transientSensitivity || !sameTransientSource(head, source, generation)) return;
        int request = ++transientRequests[head];
        files.execute(() -> {
            try {
                ReadyWav wav = readWav(source.uri, audio.sampleRate(), source.cuts != null, false, head, value);
                ui.post(() -> {
                    if (!sameTransientSource(head, source, generation) || request != transientRequests[head]) {
                        TrkrAudio.discardSample(wav.handle);
                        return;
                    }
                    audio.setSample(head, wav.handle);
                    acceptWav(head, wav);
                    store.edit().putInt(transientSensitivityKey(head, source.uri.toString()), value).apply();
                    matchSampleRate(head, audio.sampleRate());
                    int regions = wav.source.transientCuts.length;
                    Log.i("TRKR", "Transient map " + Pattern.PADS[head] + " sensitivity=" + value + " onsets=" + (regions - 1));
                    invalidateControls();
                });
            } catch (IOException | SecurityException failure) {
                ui.post(() -> {
                    if (sameTransientSource(head, source, generation) && request == transientRequests[head])
                        toast(failure.getMessage());
                });
            }
        });
    }

    private boolean sameTransientSource(int head, PlaybackSource source, int generation) {
        return !destroyed && !song.active() && (loadingSamples & (1 << head)) == 0
            && sampleSources[head] == source && generation == sampleGeneration[head];
    }

    void editSlices() {
        if (openingSliceEditor || modalEditorOpen()) return;
        int target = group, generation = sampleGeneration[target];
        String source = bankStore.getString("wav." + target, "");
        if (source.isEmpty()) { toast("Load a WAV first"); return; }
        Uri uri = Uri.parse(source);
        int equalCount = pattern.group(target, 5);
        int initialSlice = pattern.slices(target) ? pattern.slice(target, cell) : 0;
        openingSliceEditor = true;
        files.execute(() -> {
            try {
                byte[] bytes = WavCues.readBytes(getContentResolver().openInputStream(uri));
                Wav wav = Wav.read(new java.io.ByteArrayInputStream(bytes));
                java.util.List<WavCues.Cue> cues = WavCues.read(bytes, wav.stereo.length / 2);
                SliceEditor.Source wave = new SliceEditor.Source(target, generation, uri, bytes, wav, cues, equalCount);
                ui.post(() -> {
                    openingSliceEditor = false;
                    if (destroyed || !visible || group != target || sampleGeneration[target] != generation || modalEditorOpen()) return;
                    clearController();
                    sliceEditor = new SliceEditor(this, wave, initialSlice);
                    sliceEditor.show();
                });
            } catch (IOException | SecurityException failure) {
                ui.post(() -> {
                    openingSliceEditor = false;
                    if (!destroyed) toast(failure.getMessage());
                });
            }
        });
    }

    void switchSliceLane(SliceEditor editor, int lane) {
        if (sliceEditor != editor || openingSliceEditor || lane == group) return;
        if (bankStore.getString("wav." + lane, "").isEmpty()) {
            toast("Load a WAV for " + Pattern.PADS[lane] + " first");
            return;
        }
        // Wait for the old dialog to finish dismissing before opening the next WAV.
        editor.dismiss();
        selectHead(lane);
        ui.post(() -> { if (!destroyed && visible && group == lane) editSlices(); });
    }

    void sliceEditorClosed(SliceEditor editor) {
        if (sliceEditor != editor) return;
        sliceEditor = null;
        clearController();
        if (!destroyed) invalidateControls();
    }

    void analyseSliceDraft(SliceEditor editor, int sensitivity) {
        files.execute(() -> {
            int[] cuts = TrkrAudio.detectSlices(editor.source.wav.rate, editor.source.wav.stereo, sensitivity);
            ui.post(() -> { if (!destroyed) editor.showAnalysis(cuts); });
        });
    }

    boolean updateSlicePreRoll(SliceEditor editor, Pattern original, int ms) {
        int head = editor.source.group;
        if (sliceEditor != editor || pattern != original || sampleGeneration[head] != editor.source.generation) {
            toast("The head changed. Reopen Slice Edit.");
            return false;
        }
        int field = SamplePatch.SLICE_PREROLL;
        if (pattern.voice(head, Pattern.SLICE_MODEL, field) != ms) {
            pattern.setVoice(head, Pattern.SLICE_MODEL, field, ms);
            edited();
        }
        return true;
    }

    boolean previewSlice(SliceEditor.Source source, int start, int end) {
        if (sampleGeneration[source.group] != source.generation) {
            toast("The loaded sample changed. Reopen Slice Edit.");
            return false;
        }
        audio.previewSlice(source.group, start, end);
        return true;
    }

    void createMarkedWav(SliceEditor editor) {
        if (pendingSliceSave != null) return;
        if (sampleGeneration[editor.source.group] != editor.source.generation) {
            toast("The loaded sample changed. Reopen Slice Edit.");
            return;
        }
        pendingSliceSave = editor;
        String name = sampleName[editor.source.group].replaceFirst("(?i)\\.wav$", "");
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/wav")
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, name + " marked.wav");
        try { startActivityForResult(song.initialFolder(intent), SAVE_MARKED_WAV); }
        catch (android.content.ActivityNotFoundException failure) {
            pendingSliceSave = null;
            toast("No file picker");
        }
    }

    private void saveMarkedWav(SliceEditor editor, Intent result) {
        Uri destination = result.getData();
        SliceEditor.Source source = editor.source;
        if (source.uri.equals(destination)) { toast("Choose a new WAV copy"); return; }
        int granted = result.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
        if (granted != 0) {
            try { getContentResolver().takePersistableUriPermission(destination, granted); }
            catch (SecurityException temporary) { Log.i("TRKR", "Temporary WAV access"); }
        }
        java.util.List<WavCues.Cue> draft = editor.markerCopy();
        files.execute(() -> {
            try {
                try (java.io.OutputStream output = getContentResolver().openOutputStream(destination, "wt")) {
                    WavCues.write(source.bytes, output, draft, source.frames);
                }
                ui.post(() -> {
                    if (destroyed) return;
                    if (sampleGeneration[source.group] != source.generation) {
                        toast("Marked copy saved");
                        return;
                    }
                    editor.dismiss();
                    load(source.group, destination, true);
                    toast("Marked WAV saved");
                });
            } catch (IOException | SecurityException failure) {
                ui.post(() -> { if (!destroyed) toast(failure.getMessage()); });
            }
        });
    }

    private String sampleTitle(Uri uri) {
        String column = android.provider.OpenableColumns.DISPLAY_NAME;
        try (android.database.Cursor cursor = getContentResolver().query(uri, new String[]{column}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null) return cursor.getString(0);
        } catch (RuntimeException ignored) {}
        return "WAV LOADED";
    }

    boolean modalEditorOpen() { return collisionEditor != null || sliceEditor != null; }

    void openCollisionEditor(int head) {
        if (modalEditorOpen()) return;
        clearController();
        collisionEditor = new CollisionEditor(this, head);
        collisionEditor.show();
    }

    void collisionEditorClosed(CollisionEditor editor) {
        if (collisionEditor != editor) return;
        collisionEditor = null;
        clearController();
        if (!destroyed) audio.stopPresetPreview();
    }

    void auditionCollision(Pattern draft, int head) {
        if (Pattern.usesSample(draft.collisionModel(head)) && sampleFrames[head] == 0) {
            toast("Load a WAV for " + Pattern.PADS[head] + " in ENGINE");
            return;
        }
        audio.previewPreset(draft.collisionPreview(head, fileSlices(head) ? sampleCueEnd[head] : 0));
    }

    void openSoundBrowser() {
        if (song.active() || midiCcBank()) return;
        openGridEditor();
        if (locksView) leaveLocks();
        showMeters(false);
        browserParent = page;
        releaseValueControls();
        page = ENGINE;
        boolean cues = fileSlices(group);
        int engine = SoundPresets.engine(pattern, group);
        boolean melodic = bankMode() == TrkrBanks.Mode.SYNTH;
        int type = activeSound(pattern, group, engine, cues).type;
        soundBrowser = new SoundBrowser(pattern, group, cues, type,
            store.getBoolean("sound.autoplay", false), melodic ? sounds::melodicOptions : sounds::options, bankMode());
        if (soundBrowserPanel != null) upperFrame.removeView(soundBrowserPanel);
        soundBrowserPanel = new SoundBrowserPanel(this, soundBrowser);
        upperFrame.addView(soundBrowserPanel);
        grid.setVisibility(View.INVISIBLE);
        soundBrowserChanged(true);
    }

    void closeSoundBrowser() {
        if (soundBrowser != null) page = browserParent;
        if (soundBrowserPanel != null) {
            upperFrame.removeView(soundBrowserPanel);
            soundBrowserPanel = null;
            grid.setVisibility(View.VISIBLE);
        }
        soundBrowser = null;
        audio.stopPresetPreview();
        releaseValueControls();
        invalidateControls();
    }

    void soundBrowserChanged(boolean selectionChanged) {
        soundBrowserPanel.render();
        if (selectionChanged && soundBrowser.autoplay) auditionBrowser(false);
        invalidateControls();
    }

    void toggleBrowserPicker() {
        soundBrowser.toggleEnginePicker();
        soundBrowserPanel.render();
        if (soundBrowser.choosingEngine()) audio.stopPresetPreview();
        invalidateControls();
    }

    void toggleBrowserAutoplay() {
        soundBrowser.autoplay = !soundBrowser.autoplay;
        store.edit().putBoolean("sound.autoplay", soundBrowser.autoplay).apply();
        if (!soundBrowser.autoplay) audio.stopPresetPreview();
        soundBrowserChanged(true);
    }

    String browserMediaHint(SoundBrowser browser) {
        if (!SoundPresets.usesSample(browser.engine)) return "";
        if (sampleFrames[browser.head] == 0) return "LOAD A WAV TO AUDITION";
        if (SoundPresets.usesRegions(browser.engine) && browser.type() == 1 && sampleCueEnd[browser.head] == 0)
            return "NO CUE MARKERS IN WAV";
        return sampleName[browser.head];
    }

    void auditionBrowser(boolean manual) {
        SoundBrowser browser = soundBrowser;
        if (browser == null || browser.pattern != pattern) return;
        int head = browser.head, engine = browser.engine, type = browser.soundType();
        int cueEnd = SoundPresets.usesRegions(engine) && type == 1 ? sampleCueEnd[head] : 0;
        boolean missingWav = SoundPresets.usesSample(engine) && sampleFrames[head] == 0;
        boolean missingCues = SoundPresets.usesRegions(engine) && type == 1 && cueEnd == 0;
        if (missingWav || missingCues) {
            audio.stopPresetPreview();
            if (manual) toast(browserMediaHint(browser));
            return;
        }
        audio.previewPreset(SoundPresets.preview(pattern, head, engine, type, browser.selected(), cueEnd));
    }

    SoundLibrary.Selection activeSound(Pattern sound, int head, int engine, boolean cues) {
        return bankMode().melodicPresets(engine)
            ? sounds.activeMelodic(sound, head, engine) : sounds.active(sound, head, engine, cues);
    }

    void saveSoundPreset() {
        if (editingLocks() || song.active() || presetPrompt != null) return;
        int head = group, engine = SoundPresets.engine(pattern, head);
        boolean melodic = bankMode().melodicPresets(engine);
        int currentType = activeSound(pattern, head, engine, fileSlices(head)).type;
        Pattern source = new Pattern(pattern);
        EditText entry = DeckStyle.input(this);
        entry.setSingleLine();
        entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(SoundLibrary.NAME_LENGTH)});
        entry.setHint("Preset name");
        String[] types = bankMode().presetCategories(engine);
        String engineName = SoundPresets.ENGINES[engine];
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, -2);
        nameParams.bottomMargin = DeckStyle.dp(this, 10);
        fields.addView(entry, nameParams);
        DeckChoice categoryPicker = melodic || SoundPresets.hasDrumCategories(engine)
            ? tableChoice(fields, "Category", types, currentType) : null;
        String engineLabel = categoryPicker != null ? engineName : engineName + "  ·  " + types[currentType];
        DeckDialog prompt = dialog().setTitle("Save preset").setMessage(engineLabel).setView(fields)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        presetPrompt = prompt;
        prompt.setOnDismissListener(closed -> presetPrompt = null);
        prompt.show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int type = categoryPicker == null ? currentType : categoryPicker.selected();
            String category = engineName + "  ·  " + types[type];
            String name = SoundLibrary.cleanName(entry.getText().toString());
            if (name.isEmpty() || (melodic ? SoundLibrary.reservedMelodic(name, engine, type)
                    : SoundLibrary.reserved(name, engine, type))) {
                entry.setError(name.isEmpty() ? "Enter a preset name" : "Choose a name for your preset");
                return;
            }
            Runnable save = () -> {
                if (melodic) sounds.saveMelodic(name, source, head, engine, type);
                else sounds.save(name, source, head, engine, type);
                prompt.dismiss();
                toast("Saved " + name + " in " + types[type]);
                invalidateControls();
            };
            if (melodic ? sounds.containsMelodic(name, engine, type) : sounds.contains(name, engine, type))
                dialog().setTitle("Replace " + name + "?").setMessage(category)
                    .setPositiveButton("Replace", (confirmation, which) -> save.run())
                    .setNegativeButton("Cancel", null).show();
            else save.run();
        });
    }

    void useBrowserSound() {
        SoundBrowser selected = soundBrowser;
        if (selected == null || selected.pattern != pattern || song.active() || !bankMode().offers(selected.engine)) {
            closeSoundBrowser();
            return;
        }
        int head = selected.head, engine = selected.engine, type = selected.soundType();
        int choice = ++soundSelection[head];
        SoundPresets.Preset preset = selected.selected();
        Runnable apply = () -> {
            SoundPresets.apply(pattern, head, engine, type, preset);
            if (selected.melodic()) pattern.setGroup(head, 4, 0);
            envelopeFocus = 0;
            envelopeEditing = false;
            edited();
        };
        if (SoundPresets.usesRegions(engine) && (type == 1) != fileSlices(head)) {
            boolean cues = type == 1;
            String source = bankStore.getString("wav." + head, "");
            if (cues && source.isEmpty()) {
                toast("Load a WAV with cue markers first");
                return;
            }
            closeSoundBrowser();
            if (!source.isEmpty()) load(head, Uri.parse(source), false, cues, true, null, choice, apply);
            else {
                bankStore.edit().putBoolean("wav.cues." + head, false).apply();
                apply.run();
            }
        } else {
            closeSoundBrowser();
            apply.run();
        }
    }

    void chooseMidiPort() {
        MidiManager manager = getSystemService(MidiManager.class);
        if (manager == null) { toast("Android MIDI is unavailable"); return; }
        Iterable<MidiDeviceInfo> devices = Build.VERSION.SDK_INT >= 33
            ? manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
            : Arrays.asList(manager.getDevices());
        List<MidiDeviceInfo> targets = new ArrayList<>();
        List<Integer> ports = new ArrayList<>();
        List<String> names = new ArrayList<>();
        names.add("Disconnect");
        for (MidiDeviceInfo device : devices) {
            String name = device.getProperties().getString(MidiDeviceInfo.PROPERTY_NAME, "MIDI");
            for (MidiDeviceInfo.PortInfo port : device.getPorts()) {
                if (port.getType() != MidiDeviceInfo.PortInfo.TYPE_INPUT) continue;
                targets.add(device);
                ports.add(port.getPortNumber());
                names.add(name + " / " + (port.getName().isEmpty() ? (port.getPortNumber() + 1) : port.getName()));
            }
        }
        dialog().setTitle(targets.isEmpty() ? "No MIDI destinations" : "MIDI destination")
            .setItems(names.toArray(new String[0]), (choice, index) -> {
                int request = ++midiChoice;
                if (index == 0) { audio.midi.disconnect(); return; }
                manager.openDevice(targets.get(index - 1), device -> {
                    if (device == null) { if (!destroyed) toast("MIDI device unavailable"); return; }
                    if (!destroyed && request == midiChoice) {
                        MidiInputPort port = device.openInputPort(ports.get(index - 1));
                        if (port != null) {
                            audio.midi.connect(device, port, names.get(index));
                            return;
                        }
                        toast("MIDI port is busy");
                    }
                    try { device.close(); } catch (IOException ignored) {}
                }, ui);
            }).setNegativeButton("Cancel", null).show();
    }

    int mixValue(Pattern p, int field) {
        SceneDuck shared = audio.sceneDuck;
        if (field == MixEffects.DUCK_SCOPE) return shared.global() ? 1 : 0;
        if (shared.global() && field >= MixEffects.DUCK_DEPTH && field <= MixEffects.DUCK_ROUTE)
            return shared.words[field - MixEffects.DUCK_KEY];
        return p.effect(field);
    }

    void setMixValue(Pattern p, int field, int value) {
        SceneDuck shared = audio.sceneDuck;
        if (field == MixEffects.DUCK_SCOPE || shared.global() && field >= MixEffects.DUCK_DEPTH && field <= MixEffects.DUCK_ROUTE)
            audio.sceneDuck = shared.with(field, value);
        else p.setEffect(field, value);
    }

    void mixChanged() { audio.changeMix(pattern); }

    private SceneDuck lastSavedDuck;
    private void saveSceneDuck() {
        SceneDuck current = audio.sceneDuck;
        if (current != lastSavedDuck) {
            current.persist(store);
            lastSavedDuck = current;
        }
    }

    void saveWorkspace() { pattern.save(bankStore); saveSceneDuck(); }

    int envelopeMode() {
        int model = pattern.group(group, 0);
        if ((envelopePage == 2 && !Pattern.hasEngineControls(model)) || (envelopePage == 3 && !editingLocks())) return 0;
        return envelopePage;
    }

    int focusedEnvelopeField() {
        int[] fields = envelopeFields();
        return fields[Math.min(envelopeFocus, fields.length - 1)];
    }

    TonePages activeTonePages() {
        return envelopeMode() == 2 ? VoicePatch.enginePages(pattern.group(group, 0), pattern.synth(group)) : null;
    }

    private int enginePageSlot() {
        int model = pattern.group(group, 0);
        return model >= VoicePatch.SYNTHS ? VoicePatch.SYNTH_NAMES.length + model : pattern.synth(group);
    }

    TonePages.Selection activeEngineSelection() {
        TonePages tone = activeTonePages();
        return tone == null ? null : engineSelection.update(tone, engineValues);
    }

    int enginePage() {
        TonePages.Selection selection = activeEngineSelection();
        return selection == null ? 0 : selection.page(enginePages[group][enginePageSlot()]);
    }

    boolean changeEnginePage(int delta) {
        TonePages.Selection selection = activeEngineSelection();
        if (selection == null) return false;
        int current = selection.page(enginePages[group][enginePageSlot()]);
        int next = selection.advance(current, delta);
        if (next == current) return false;
        enginePages[group][enginePageSlot()] = next;
        envelopeFocus = delta < 0 ? 3 : 0;
        envelopeEditing = false;
        invalidateControls();
        return true;
    }

    int[] envelopeFields() {
        int mode = envelopeMode(), model = pattern.group(group, 0);
        if (mode == 3) return VoicePatch.GLITCH_FIELDS;
        if (mode == 1) return VoicePatch.filterFields(envelopeValue(VoicePatch.PEAK_CUTOFF));
        TonePages.Selection selection = activeEngineSelection();
        if (selection != null) return selection.fields(enginePages[group][enginePageSlot()]);
        if (mode == 2 && model >= Pattern.CUT_MODEL) return VoicePatch.phraseFields(model);
        return VoicePatch.ENV_FIELDS[mode == 2 ? 2 + pattern.synth(group) : mode];
    }

    int envelopeColumns() {
        if (envelopeMode() == 1) return 5;
        return upperSoundPanel() && envelopeMode() == 0 ? 7 : 4;
    }

    void selectEnvelopeMode(int mode) {
        envelopePage = mode;
        envelopeFocus = 0;
        envelopeEditing = false;
    }

    void retainEnvelopeFocus(int field) {
        int[] fields = envelopeFields();
        for (int i = 0; i < fields.length; ++i) {
            if (fields[i] != field) continue;
            envelopeFocus = i;
            return;
        }
        envelopeFocus = Math.min(envelopeFocus, fields.length - 1);
    }

    int envelopeValue(int field) {
        boolean editing = editingLocks();
        int locked = editing ? pattern.voiceLock(group, cell, field) : Pattern.NO_LOCK;
        if (locked != Pattern.NO_LOCK) return locked;
        int model = pattern.group(group, 0), value = pattern.voice(group, model, field);
        if (editing && FullTablePatch.contains(field)) return pattern.tableLockBase(group, model, cell, field, value);
        return field >= FullNoisePatch.RATIOS && field < FullNoisePatch.LEVELS
            ? FullNoisePatch.resolved(field, value, envelopeValue(FullNoisePatch.STYLE)) : value;
    }

    boolean writeVoiceLock(int g, int address, int field, int value, boolean start) {
        LockUndo undo = start ? new LockUndo(pattern, g, address, field) : null;
        if (!pattern.setVoiceLock(g, address, field, value)) {
            if (start) toast("Pattern lock limit reached");
            return false;
        }
        if (undo != null) lockUndo = undo;
        retainEnvelopeFocus(field);
        tableHistory.record(pattern, !start);
        ++editVersion;
        audio.change(pattern);
        invalidateControls();
        return true;
    }

    void togglePatternLockGlide() {
        if (!editingLocks()) return;
        pattern.toggleGlideAllLocks();
        edited();
    }

    void toggleLockGlide() {
        int field = focusedEnvelopeField();
        if (!editingLocks() || !Pattern.supportsLockGlide(field, pattern.voiceLock(group, cell, field))) return;
        lockUndo = new LockUndo(pattern, group, cell, field);
        pattern.toggleVoiceLockGlide(group, cell, field);
        edited();
    }

    boolean canClearCellLocks() { return pattern.hasVoiceLocks(group, cell); }

    void clearCellLocks() {
        if (!editingLocks() || !canClearCellLocks()) return;
        lockUndo = new LockUndo(pattern, group, cell, Pattern.NO_LOCK);
        pattern.clearVoiceLocks(group, cell);
        edited();
    }

    boolean canUndoLock() { return lockUndo != null && lockUndo.pattern == pattern; }

    void undoVoiceLock() {
        if (!editingLocks() || !canUndoLock()) return;
        if (!lockUndo.restore()) { toast("Pattern lock limit reached"); return; }
        lockUndo = null;
        edited();
    }

    private void moveEnvelope(int dx, int dy) {
        int[] fields = envelopeFields();
        int current = Math.min(envelopeFocus, fields.length - 1);
        if (envelopeEditing) {
            int field = fields[current], model = pattern.group(group, 0);
            int value = VoicePatch.adjust(field, envelopeValue(field), dx - 10 * dy);
            if (editingLocks()) {
                if (writeVoiceLock(group, cell, field, value, true)) saveWorkspace();
            } else {
                pattern.editVoice(group, model, field, value);
                retainEnvelopeFocus(field);
                audio.change(pattern);
                pattern.save(bankStore);
            }
        } else if (dy != 0) {
            int columns = envelopeColumns(), slot = current;
            int row = slot / columns + dy, closest = columns;
            for (int i = 0; i < fields.length; ++i) {
                int target = i;
                if (target / columns != row) continue;
                int distance = Math.abs(target % columns - slot % columns);
                if (distance < closest) {
                    closest = distance;
                    envelopeFocus = i;
                }
            }
        } else {
            int columns = envelopeColumns(), slot = current, distance = columns;
            for (int i = 0; i < fields.length; ++i) {
                int target = i, ahead = (target - slot) * Integer.signum(dx);
                if (target / columns == slot / columns && ahead > 0 && ahead < distance) {
                    distance = ahead;
                    envelopeFocus = i;
                }
            }
            if (distance == columns && changeEnginePage(dx)) return;
        }
        invalidateControls();
    }

    void randomizeEnvelopePage() {
        if (editingLocks()) return;
        int field = focusedEnvelopeField(), model = pattern.group(group, 0);
        if (!pattern.randomizeVoicePage(group, model, envelopeFields(), random)) return;
        retainEnvelopeFocus(field);
        edited();
    }

    void resetEnvelopeField() {
        int field = focusedEnvelopeField(), model = pattern.group(group, 0);
        if (editingLocks()) {
            if (pattern.voiceLock(group, cell, field) != Pattern.NO_LOCK
                    && writeVoiceLock(group, cell, field, Pattern.NO_LOCK, true)) saveWorkspace();
            return;
        }
        pattern.editVoice(group, model, field, VoicePatch.defaultFor(model, field));
        retainEnvelopeFocus(field);
        edited();
    }


    void toggleMixerButton(int strip, boolean solo) {
        if (solo) pattern.toggleSolo(strip);
        else pattern.toggleMute(strip);
        audio.changeMixer(pattern);
        if (!solo) saveWorkspace();
        invalidateControls();
    }

    void saveOutputHighPass(TrkrAudio.Output profile) {
        store.edit().putInt("output.highPass." + profile.name(), audio.outputHighPass(profile)).apply();
    }

    static String outputDbLabel(int db) { return (db > 0 ? "+" : "") + db + " dB"; }
    static String outputRateLabel(int rate) {
        return (rate % 1000 == 0 ? String.valueOf(rate / 1000) : String.valueOf(rate / 1000.0)) + " kHz";
    }

    void openChains() {
        traceNavigation("Open chains");
        if (sceneLoading) return;
        chainsPanel = true;
        grid.openChainList();
        if (outputPanel) closeOutput();
        refreshSceneList();
        invalidateControls();
    }

    void closeChains() {
        chainsPanel = false;
        invalidateControls();
    }

    void chooseOutput() {
        showOutput(false);
    }

    void showOutput(boolean routing) {
        traceNavigation("Open output");
        finishMixerDrag();
        grid.openOutput(routing);
        outputPanel = true;
        invalidateControls();
    }

    void closeOutput() {
        traceNavigation("Close output");
        outputPanel = false;
        invalidateControls();
    }

    void setMasterLevel(int db) {
        audio.setMasterDb(db);
        store.edit().putInt("output.masterDb", audio.masterDb()).apply();
        invalidateControls();
    }

    void setDeviceTrim(TrkrAudio.Output profile, int db) {
        audio.setOutputDb(profile, db);
        store.edit().putInt("output.db." + profile.name(), audio.outputDb(profile)).apply();
        invalidateControls();
    }

    void chooseAudiohubRate() {
        dialog().setTitle("Audiohub rate preference")
            .setSingleChoiceItems(new String[]{"48 kHz stereo", "Prefer 96 kHz fast output"},
                audio.fastUsb() ? 1 : 0, (d, which) -> {
                    boolean enabled = which == 1;
                    audio.setFastUsb(enabled);
                    store.edit().putBoolean("output.fastAudiohub", enabled).apply();
                    invalidateControls();
                    d.dismiss();
                }).setNegativeButton("Cancel", null).show();
    }

    void chooseJackMode() {
        dialog().setTitle("Jack mode")
            .setSingleChoiceItems(new String[]{"Headphones", "Line Out"}, audio.lineOut() ? 1 : 0, (d, which) -> {
                audio.setLineOut(which == 1);
                invalidateControls();
                d.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    void chooseOutputCheck() {
        dialog().setTitle("Output check · 1 kHz · −18 dBFS")
            .setItems(new String[]{"Left", "Right", "Both"}, (d, which) -> {
                if (audio.playing) {
                    if (song.active()) song.togglePlay();
                    else togglePlay();
                }
                audio.checkOutput(which + 1);
            }).setNegativeButton("Cancel", null).show();
    }

    DeckDialog.Builder dialog() {
        releaseValueControls();
        return new DeckDialog.Builder(this);
    }

    void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    private void clearController() {
        recording.controls.clear();
        selectHeld = selectChord = gridFocusChord = false;
        releaseValueControls();
        pathDirection = 0;
        hatX = hatY = 0;
    }

    private void releaseValueControls() {
        stickStep = 0;
        nextValueEdit = Long.MAX_VALUE;
        nextPathStep = Long.MAX_VALUE;
    }

    private boolean canEditWithStick() {
        return !clipboardOpen && page != PROJECT && page != SETUP && page != TIMING && page != EDIT && page != MIXER
            && soundBrowser == null && !song.active() && !editingLocks();
    }

    private void startStickEdit(long time) {
        stickHistoryKey = -1;
        adjust(stickStep, false);
        nextValueEdit = time + STICK_REPEAT_DELAY;
    }

    private void stick(float x, float y, long time) {
        float horizontal = Math.abs(x), vertical = Math.abs(y);
        int step = 0;
        if (stickEngaged(horizontal, vertical, stickStep != 0))
            step = horizontal >= vertical ? (x > 0 ? 1 : -1) : (y < 0 ? 5 : -5);
        if (step == stickStep) return;
        stickStep = step;
        nextValueEdit = Long.MAX_VALUE;
        if (step != 0 && canEditWithStick()) startStickEdit(time);
    }

    private static boolean stickEngaged(float horizontal, float vertical, boolean held) {
        // A wider threshold to start a nudge keeps small movements around center quiet.
        return Math.max(horizontal, vertical) >= (held ? .42f : .55f);
    }

    private boolean canStepPath() {
        return page == HEAD && canEditWithStick() && collisionEditor == null && sliceEditor == null
            && !grid.capturingPath();
    }

    void selectGridCell(int address) {
        cell = address;
        pathVisit = -1;
        nextPathStep = Long.MAX_VALUE;
    }

    void selectPathVisit(int p, int lane, int visit) {
        selectGridCell(pattern.clipCell(pattern.pathCell(p, lane, visit)));
        if (activeSheet() != p) return;
        pathPattern = pattern;
        pathHead = pattern.head(p, lane);
        pathVisit = visit;
    }

    void openSamplePlayback() { (deck == null ? fallback : deck).openSamplePlayback(); }

    int selectedPathVisit() {
        int plane = activeSheet();
        if (pattern != pathPattern || pattern.head(plane, group) != pathHead
                || pathVisit < 0 || pathVisit >= pattern.length(plane, group)) return -1;
        return pattern.clipCell(pattern.pathCell(plane, group, pathVisit)) == cell ? pathVisit : -1;
    }

    private boolean stepPath() {
        int plane = activeSheet();
        int current = selectedPathVisit();
        int visit = pattern.stepPathVisit(plane, group, current, cell,
            Integer.signum(pathDirection), Math.abs(pathDirection) == 2, pathVisits);
        if (visit < 0 || visit == current) return false;
        pathVisit = visit;
        pathPattern = pattern;
        pathHead = pattern.head(plane, group);
        cell = pattern.clipCell(pattern.pathCell(plane, group, visit));
        invalidateControls();
        return true;
    }

    private void pathStick(float x, float y, long time) {
        float horizontal = Math.abs(x), vertical = Math.abs(y);
        int direction = 0;
        if (stickEngaged(horizontal, vertical, pathDirection != 0))
            direction = horizontal >= vertical ? (x > 0 ? 1 : -1) : (y > 0 ? 2 : -2);
        if (direction == pathDirection) return;
        pathDirection = direction;
        nextPathStep = Long.MAX_VALUE;
        if (direction != 0 && canStepPath() && stepPath()) nextPathStep = time + STICK_REPEAT_DELAY;
    }

    boolean duplicateDirection(int dx, int dy, long time, boolean hat) {
        if (time - lastMove < 45 && dx == lastDx && dy == lastDy && hat != lastWasHat) return true;
        lastMove = time;
        lastDx = dx;
        lastDy = dy;
        lastWasHat = hat;
        return false;
    }

    private void move(int dx, int dy, long time, boolean hat) {
        if (duplicateDirection(dx, dy, time, hat)) return;
        int edge = pattern.gridSize() - 1;
        int x = Math.max(0, Math.min(edge, cell % Pattern.COLS + dx));
        int y = Math.max(0, Math.min(edge, cell / Pattern.COLS + dy));
        selectGridCell(y * Pattern.COLS + x);
        if (clipboardOpen && clipboardPlacing) clipboardTarget = cell;
        invalidateControls();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return key(event) || super.dispatchKeyEvent(event);
    }

    private boolean key(KeyEvent event) {
        recording.controls.key(event);
        int code = event.getKeyCode();
        if (sceneLoading) {
            if (consolePastePending && audio.playing && event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0 && (code == KeyEvent.KEYCODE_BUTTON_START || code == KeyEvent.KEYCODE_SPACE)) {
                audio.playing = false;
                audio.midi.silence();
                invalidateControls();
            }
            return true;
        }
        if (collisionEditor != null) return collisionEditor.key(event);
        if (sliceEditor != null) return sliceEditor.key(event);
        if (clipboardOpen) return clipboardKey(event);
        if (bankMixer && grid.bankMixerKey(event)) return true;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        int lane = faceLane(code);
        if (lane >= 0) {
            if (first) {
                if (selectHeld) { selectChord = true; selectPlane(lane); }
                else selectHead(lane);
            }
            return true;
        }
        if (outputPanel && grid.outputKey(event)) return true;
        if (chainsPanel && grid.chainKey(event)) return true;
        TrkrView consoleView = deck == null ? fallback : deck;
        if (code == KeyEvent.KEYCODE_BACK && (bankPicker || bankMixer || consoleView.hasConsoleFocus())) {
            if (!down && !event.isCanceled()) backFromPanel(false);
            return true;
        }
        if (code == KeyEvent.KEYCODE_BUTTON_L1 && (gridFocusChord || selectHeld && consoleView.hasConsoleFocus())) {
            if (first) {
                selectChord = gridFocusChord = true;
                consoleView.leaveConsoleFocus();
            } else if (!down) gridFocusChord = false;
            return true;
        }
        if (!song.active() && (code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2)) {
            int direction = code == KeyEvent.KEYCODE_BUTTON_L2 ? -1 : 1;
            if (!down && !event.isCanceled()) {
                int target = Math.floorMod(banks.selected + direction, TrkrBanks.COUNT);
                if (event.getEventTime() - event.getDownTime() >= android.view.ViewConfiguration.getLongPressTimeout()) {
                    while (!banks.slots[target].configured)
                        target = Math.floorMod(target + direction, TrkrBanks.COUNT);
                }
                selectBank(target);
            }
            return true;
        }
        if (bankPicker && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
            if (first && (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN)) {
                bankPickerMode = Math.floorMod(bankPickerMode + (code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1), TrkrBanks.Mode.values().length);
                invalidateControls();
            } else if (first) selectBank(Math.floorMod(banks.selected + (code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1), TrkrBanks.COUNT));
            return true;
        }
        // Android can remap an unhandled left-stick press to D-pad center.
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) {
            if (first && canEditWithStick()) {
                if (microtimeGrid) writeCellMicrotime(cell, 0);
                else toggleHit();
            }
            return true;
        }
        if (soundBrowser != null && soundBrowserKey(event, down, first)) return true;
        if (code == KeyEvent.KEYCODE_BACK
                && (page == EDIT || upperMixerPanel() || surface != GRID || microtimeGrid || upperTimingPanel() || song.active()
                    || page == PROJECT && !sceneLibrary && song.arrangement())) {
            if (!down && !event.isCanceled()) backFromPanel(true);
            return true;
        }
        if (page == EDIT && !editingLocks() && selectHeld && code == KeyEvent.KEYCODE_BUTTON_R1) {
            if (first) {
                selectChord = true;
                midiMap.learnFocused();
            }
            return true;
        }
        if (page == EDIT && !selectHeld) {
            if (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1) {
                if (first) {
                    int count = editingLocks() ? 4 : 3;
                    int direction = code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1;
                    int mode = Math.floorMod(envelopeMode() + direction, count);
                    if (mode == 2 && !Pattern.hasEngineControls(pattern.group(group, 0)))
                        mode = Math.floorMod(mode + direction, count);
                    selectEnvelopeMode(mode);
                    invalidateControls();
                }
                return true;
            }
        }
        if (upperTimingPanel() && (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (first) selectTimingPlane(tabFor(timingPlane) + (code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1));
            return true;
        }
        if (page == MIXER && (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (first) mixerDeck().stepMixerStrip(code == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1);
            return true;
        }
        if (page == PROJECT && !sceneLibrary && song.arrangement() && code == KeyEvent.KEYCODE_BUTTON_SELECT) {
            if (first) song.chooseRow(song.cursor);
            return true;
        }
        if (down && code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT) {
            int dx = code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
            int dy = code == KeyEvent.KEYCODE_DPAD_UP ? -1 : code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : 0;
            if (consoleView.moveConsoleFocus(dx, dy, selectHeld)) {
                if (selectHeld) selectChord = true;
                return true;
            }
        }
        if (first && (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)
                && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0 && consoleView.activateConsoleFocus()) return true;
        if ((page == PROJECT && !consoleView.showingConsoleProjectDetail()) || page == TIMING) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (first) moveProjectOrTiming(-1, 0, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (first) moveProjectOrTiming(1, 0, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) moveProjectOrTiming(0, -1, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) moveProjectOrTiming(0, 1, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: if (first && page == PROJECT && !sceneLibrary && song.arrangement()) song.chooseRow(song.cursor); return true;
            }
        }
        if (page == MIXER) {
            long time = event.getEventTime();
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (down) moveMixer(-1, 0, time, false); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) moveMixer(1, 0, time, false); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) moveMixer(0, -1, time, false); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) moveMixer(0, 1, time, false); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (first && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0) mixerDeck().activateMixerFocus();
                    return true;
            }
        }
        if (page == EDIT) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (down) moveEnvelope(-1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) moveEnvelope(1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) moveEnvelope(0, -1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) moveEnvelope(0, 1); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (first && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0) {
                        envelopeEditing = !envelopeEditing;
                        invalidateControls();
                    }
                    return true;
            }
        }
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE:
                if (first) {
                    if (song.active() || page == PROJECT && !sceneLibrary && song.arrangement()) song.togglePlay();
                    else togglePlay();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) { selectHeld = true; selectChord = false; }
                else if (!down && selectHeld) {
                    if (!selectChord && !event.isCanceled()) {
                        if (page == EDIT) {
                            envelopeEditing = !envelopeEditing;
                            invalidateControls();
                        } else if (page == MIXER) mixerDeck().activateMixerFocus();
                        else if (!consoleView.activateConsoleFocus()) selectGridSheet(tabFor(activeSheet()) + 1);
                    }
                    selectHeld = false;
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: if (first) toggleGridSize(); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first && !editingLocks() && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0) {
                    if (bankPicker) setBankMode(bankPickerMode);
                    else if (microtimeGrid) {
                        pattern.pin(Pattern.MICROTIME, group, cell, Pattern.PPQN);
                        edited();
                    }
                    else if (page == TABLE && plane == 0) toggleHit();
                    else { pattern.pin(plane, group, cell, Pattern.PPQN); edited(); }
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, event.getEventTime(), false); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, event.getEventTime(), false); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, event.getEventTime(), false); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, event.getEventTime(), false); return true;
            default: return false;
        }
    }

    static int faceLane(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return 0;
            case KeyEvent.KEYCODE_BUTTON_B: return 1;
            case KeyEvent.KEYCODE_BUTTON_X: return 2;
            case KeyEvent.KEYCODE_BUTTON_Y: return 3;
            default: return -1;
        }
    }

    private boolean clipboardKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        long time = event.getEventTime();
        int lane = faceLane(event.getKeyCode());
        if (lane >= 0) {
            if (first) selectHead(lane);
            return true;
        }
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_L1: if (first) changeTableHistory(false); break;
            case KeyEvent.KEYCODE_BUTTON_R1: if (first) changeTableHistory(true); break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: if (!down && !event.isCanceled() && !microtimeGrid) selectPlane(plane + 1); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE: if (first) togglePlay(); break;
            case KeyEvent.KEYCODE_BACK: if (!down && !event.isCanceled()) toggleClipboard(); break;
            default: break;
        }
        return true;
    }

    private void moveProjectOrTiming(int dx, int dy, long time, boolean hat) {
        if (duplicateDirection(dx, dy, time, hat)) return;
        if (page == PROJECT) {
            if (dx != 0) song.moveView(dx);
            else if (song.arrangement()) song.moveCursor(song.cursor + dy);
        } else {
            if (upperTimingPanel()) {
                if (dx != 0) setProjectTempo(pattern.tempo() + dx, false);
                else if (dy != 0) selectHead(Math.floorMod(group + dy, Pattern.GROUPS));
                return;
            }
            if (dx < 0 && !song.active()) { openTimingEditor(); return; }
            if (dx > 0) {
                timingWarps = true;
                timingMidi = false;
            } else if (timingWarps) song.warpPass = Math.max(0, Math.min(SongWarps.PASSES - 1, song.warpPass + dy));
            invalidateControls();
        }
    }

    private TrkrView mixerDeck() {
        if (upperMixerPanel()) return grid;
        return deck != null ? deck : fallback;
    }

    private void moveMixer(int dx, int dy, long time, boolean hat) {
        if (!duplicateDirection(dx, dy, time, hat)) mixerDeck().moveMixerFocus(dx, dy);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return motion(event) || super.dispatchGenericMotionEvent(event);
    }

    private void browseDirection(int dx, int dy, long time, boolean hat) {
        if (duplicateDirection(dx, dy, time, hat)) return;
        soundBrowserChanged(soundBrowser.move(dx, dy));
    }

    private boolean soundBrowserKey(KeyEvent event, boolean down, boolean first) {
        long time = event.getEventTime();
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) browseDirection(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) browseDirection(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) browseDirection(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) browseDirection(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (first) soundBrowserChanged(soundBrowser.cycleEngine(-1));
                break;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (first) soundBrowserChanged(soundBrowser.cycleEngine(1));
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first) {
                    if (soundBrowser.choosingEngine())
                        soundBrowserChanged(soundBrowser.selectEngine(soundBrowser.engineFocus()));
                    else useBrowserSound();
                }
                break;
            case KeyEvent.KEYCODE_BACK:
                if (!down && !event.isCanceled()) backFromPanel(false);
                break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) toggleBrowserPicker();
                break;
            default: return false;
        }
        return true;
    }

    private boolean motion(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.getAction() == MotionEvent.ACTION_MOVE) {
            float rx = event.getAxisValue(MotionEvent.AXIS_Z), ry = event.getAxisValue(MotionEvent.AXIS_RZ);
            recording.controls.motion(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y),
                rx, ry,
                Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X)),
                Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y)), event.getEventTime());
            pathStick(rx, ry, event.getEventTime());
        }
        if (collisionEditor != null) return collisionEditor.motion(event);
        if (sliceEditor != null) return sliceEditor.motion(event);
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE)
            return false;
        int dx = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        int dy = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (bankMixer) {
            if ((dx != 0 || dy != 0) && (dx != hatX || dy != hatY))
                grid.bankMixerMove(dx, dy, event.getEventTime(), true);
            hatX = dx;
            hatY = dy;
            return true;
        }
        if ((dx != 0 || dy != 0) && (dx != hatX || dy != hatY) && !upperTimingPanel() && !chainsPanel && !outputPanel
                && (deck == null ? fallback : deck).moveConsoleFocus(dx, dy, selectHeld)) {
            if (selectHeld) selectChord = true;
            hatX = dx;
            hatY = dy;
            return true;
        }
        if (clipboardOpen) {
            if (dx != hatX && dx != 0) move(dx, 0, event.getEventTime(), true);
            if (dy != hatY && dy != 0) move(0, dy, event.getEventTime(), true);
            hatX = dx;
            hatY = dy;
            return true;
        }
        if (soundBrowser != null) {
            releaseValueControls();
            if (dx != hatX && dx != 0) browseDirection(dx, 0, event.getEventTime(), true);
            if (dy != hatY && dy != 0) browseDirection(0, dy, event.getEventTime(), true);
            hatX = dx;
            hatY = dy;
            return true;
        }
        stick(event.getAxisValue(MotionEvent.AXIS_X), event.getAxisValue(MotionEvent.AXIS_Y), event.getEventTime());
        if (page == PROJECT || page == TIMING) {
            if (dx != hatX && dx != 0) moveProjectOrTiming(dx, 0, event.getEventTime(), true);
            if (dy != hatY && dy != 0) moveProjectOrTiming(0, dy, event.getEventTime(), true);
            hatX = dx;
            hatY = dy;
            return true;
        }
        if (page == MIXER) {
            long time = event.getEventTime();
            if (dx != hatX && dx != 0) moveMixer(dx, 0, time, true);
            if (dy != hatY && dy != 0) moveMixer(0, dy, time, true);
            hatX = dx;
            hatY = dy;
            return true;
        }
        if (page == EDIT) {
            if (dx != hatX && dx != 0) moveEnvelope(dx, 0);
            if (dy != hatY && dy != 0) moveEnvelope(0, dy);
            hatX = dx;
            hatY = dy;
            return true;
        }
        if (dx != hatX && dx != 0) move(dx, 0, event.getEventTime(), true);
        if (dy != hatY && dy != 0) move(0, dy, event.getEventTime(), true);
        hatX = dx;
        hatY = dy;
        return true;
    }
}
