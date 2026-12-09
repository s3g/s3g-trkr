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

public final class TrkrActivity extends Activity implements DisplayManager.DisplayListener {
    private static final int LOAD_WAV = 100, SAVE_MARKED_WAV = 103;
    private static final int STICK_REPEAT_DELAY = 280, STICK_REPEAT_INTERVAL = 115;
    static final int HEAD = 0, TABLE = 1, ENGINE = 2, EDIT = 3, MIXER = 4, TIMING = 5, PROJECT = 6;
    private SharedPreferences store;
    private final int[][] cueValues = new int[CueEffects.SLOTS][CueEffects.FIELDS.length];
    private DisplayManager displays;
    private Presentation lower;
    TrkrRecording recording;
    private TrkrView grid, fallback, deck;
    private boolean visible, selectHeld, selectChord, destroyed;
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
    private final int[] sampleGeneration = new int[Pattern.GROUPS];
    private final int[] transientRequests = new int[Pattern.GROUPS];
    private final int[] soundSelection = new int[Pattern.GROUPS];
    private final int[] sampleFrames = new int[Pattern.GROUPS];
    private final int[] sampleCueEnd = new int[Pattern.GROUPS];
    private final String[][] sampleCueNames = new String[Pattern.GROUPS][];
    private final PlaybackSource[] sampleSources = new PlaybackSource[Pattern.GROUPS];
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
    SoundLibrary sounds;
    final String[] sampleName = {"", "", "", ""};
    final long[] readout = new long[Pattern.DISPLAY_WORDS];
    private final long[] scratch = new long[Pattern.DISPLAY_WORDS];
    final long[] meterReadout = new long[HeadMeters.WORDS];
    private final long[] meterScratch = new long[HeadMeters.WORDS];
    boolean metersVisible;
    boolean fxZonesVisible;
    private int fxPosition = -1, fxLoopPhase = -1;
    private FxGesture.Direction fxDirection;
    private FxGesture fxGesture;
    private FxGesture.Take fxTake;
    private FxGesture.Playback fxLoop;
    Pattern pattern;
    TrkrAudio audio;
    SongDesk song;
    TrkrMidiMap midiMap;
    int group, plane, cell, page, editVersion;
    boolean timingWarps;
    boolean locksView, lockValueView;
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
            long visits = readout[Pattern.DISPLAY_HEADS + plane];
            long warpTick = readout[Pattern.DISPLAY_WARP];
            long collision = readout[Pattern.DISPLAY_COLLISION];
            int mode = page == EDIT ? envelopeMode() : -1;
            int envelopeIndex = Pattern.envelopeDisplay(group, mode == 1);
            long envelope = readout[envelopeIndex];
            audio.readDisplay(readout, scratch);
            audio.reclaimWavPreview();
            if (metersVisible && !grid.showingMixMeters()) audio.readMeters(meterReadout, meterScratch);
            song.observe(readout[Pattern.DISPLAY_SONG]);
            if (page == HEAD && (visits != readout[Pattern.DISPLAY_HEADS + plane]
                    || collision != readout[Pattern.DISPLAY_COLLISION])
                    || (mode == 0 || mode == 1) && envelope != readout[envelopeIndex]
                    || page == TIMING && timingWarps && warpTick != readout[Pattern.DISPLAY_WARP]) {
                if (deck != null) deck.invalidate();
                else fallback.invalidate();
            }
            long now = SystemClock.uptimeMillis();
            if (fxTake != null && fxTake.elapsed(now) == FxGesture.MAX_MS) finishFxRecording(now);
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
        for (int slot = 0; slot < cueValues.length; ++slot) {
            for (int field = CueEffects.LENGTH; field < CueEffects.FIELDS.length; ++field)
                cueValues[slot][field] = CueEffects.clamp(field, store.getInt(cueKey(slot, field),
                    CueEffects.defaultValue(slot, field)));
        }
        sounds = new SoundLibrary(getSharedPreferences("sound-presets", MODE_PRIVATE));
        pattern = new Pattern(store);
        tableHistory.reset(pattern);
        if (state != null) sampleTarget = state.getInt("sampleTarget");
        audio = new TrkrAudio(getSystemService(AudioManager.class), pattern);
        int savedFxX = store.getInt("xy.pointer.x", -1), savedFxY = store.getInt("xy.pointer.y", -1);
        if (savedFxX >= 0 && savedFxX <= FxZones.SIZE && savedFxY >= 0 && savedFxY <= FxZones.SIZE)
            positionFxZones(FxGesture.pack(savedFxX, savedFxY));
        fxGesture = FxGesture.decode(store.getString("xy.gesture", ""));
        fxDirection = FxGesture.Direction.saved(store.getInt("xy.direction", 0));
        for (TrkrAudio.Output profile : TrkrAudio.Output.values()) {
            audio.setOutputDb(profile, store.getInt("output.db." + profile.name(), profile.defaultDb));
            audio.setOutputHighPass(profile, store.getInt("output.highPass." + profile.name(), 0));
        }
        audio.setFastUsb(store.getBoolean("output.fastAudiohub", true));
        song = new SongDesk(this, store, files, ui);
        recording = new TrkrRecording(this, ui, files);
        midiMap = new TrkrMidiMap(this, ui);
        song.refreshPatternWarp();
        displays = getSystemService(DisplayManager.class);
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setBackgroundColor(TrkrView.BACK);
        grid = new TrkrView(this, this, true);
        fallback = new TrkrView(this, this, false);
        main.addView(grid, new LinearLayout.LayoutParams(0, -1, 3));
        main.addView(fallback, new LinearLayout.LayoutParams(0, -1, 2));
        setContentView(main);
        for (int g = 0; g < Pattern.GROUPS; g++) {
            String uri = store.getString("wav." + g, "");
            if (!uri.isEmpty()) load(g, Uri.parse(uri), false);
        }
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
    }

    @Override protected void onStop() {
        visible = false;
        recording.stop();
        grid.removeCallbacks(update);
        displays.unregisterDisplayListener(this);
        dismissDisplay();
        clearController();
        stopWavAudition();
        if (fxZonesVisible) grid.resetFxZoneField();
        cancelFxRecording();
        if (pauseFxLoop(SystemClock.uptimeMillis())) saveFxPosition();
        midiMap.stop();
        audio.stopResample();
        audio.foreground(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (collisionEditor != null) collisionEditor.dismiss();
        if (sliceEditor != null) sliceEditor.dismiss();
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
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    return motion(event) || super.dispatchGenericMotionEvent(event);
                }
            };
            candidate.setOnDismissListener(dialog -> {
                if (lower == candidate) {
                    lower = null;
                    deck = null;
                    fallback.setVisibility(View.VISIBLE);
                    clearController();
                }
            });
            try {
                candidate.show();
                lower = candidate;
                fallback.setVisibility(View.GONE);
                Log.i("TRKR", "Value plane controls on display " + display.getDisplayId());
                return;
            } catch (WindowManager.InvalidDisplayException unavailable) {
                candidate.dismiss();
                deck = null;
            }
        }
    }

    private void dismissDisplay() {
        Presentation old = lower;
        lower = null;
        deck = null;
        if (old != null) old.dismiss();
        fallback.setVisibility(View.VISIBLE);
    }

    void showMeters(boolean show) {
        if (metersVisible == show) return;
        if (show) showFxZones(false);
        metersVisible = show;
        java.util.Arrays.fill(meterReadout, 0);
        grid.enableMeterCapture(show);
        grid.setContentDescription(show ? "TRKR head and final mix meters. Grid returns to the value table."
            : "TRKR value table. Drag to record a path.");
        invalidateControls();
    }

    @Override public void onBackPressed() {
        if (fxZonesVisible) showFxZones(false);
        else if (metersVisible) showMeters(false);
        else super.onBackPressed();
    }

    void showFxZones(boolean show) {
        if (fxZonesVisible == show) return;
        if (show) showMeters(false);
        fxZonesVisible = show;
        grid.resetFxZoneField();
        if (!show) cancelFxRecording();
        grid.setContentDescription(show ? "XY effects field. Touch to place the pointer. Rec captures a loop. Grid returns to the value table."
            : "TRKR value table. Drag to record a path.");
        invalidateControls();
    }

    int fxPointer(long time) { return fxLoop == null ? fxPosition : fxLoop.point(time); }
    boolean recordingFx() { return fxTake != null; }
    boolean hasFxLoop() { return fxGesture != null; }
    boolean playingFxLoop() { return fxLoop != null; }
    FxGesture.Direction fxDirection() { return fxDirection; }
    int fxGestureDuration(long time) {
        return fxTake != null ? fxTake.elapsed(time) : fxGesture == null ? 0 : fxGesture.duration;
    }

    void beginFxTouch(long time) {
        if (fxTake != null) fxTake.beginTouch(time);
        else pauseFxLoop(time);
    }

    void moveFxTouch(int x, int y, long time) {
        if (fxLoop != null) return;
        int point = FxGesture.pack(x, y);
        positionFxZones(point);
        if (fxTake != null) fxTake.move(point, time);
    }

    void recordFxTouch(int x, int y, long time) {
        if (fxTake != null) fxTake.move(FxGesture.pack(x, y), time);
    }

    void endFxTouch(long time, boolean cancelled) {
        if (cancelled) cancelFxRecording();
        else if (fxTake != null) finishFxRecording(time);
        saveFxPosition();
    }

    void toggleFxRecord(long time) {
        if (fxTake != null) {
            finishFxRecording(time);
            return;
        }
        pauseFxLoop(time);
        Pattern shown = song.shownPattern();
        int anchor = fxPosition < 0 ? FxGesture.pack(shown.fxZone(0, 0), shown.fxZone(0, 1)) : fxPosition;
        fxTake = new FxGesture.Take(time, anchor);
    }

    private void finishFxRecording(long time) {
        fxGesture = fxTake.finish(time);
        fxTake = null;
        fxLoopPhase = 0;
        startFxLoop(time);
        store.edit().putString("xy.gesture", fxGesture.encode()).apply();
    }

    void cancelFxRecording() { fxTake = null; }

    void toggleFxLoop(long time) {
        if (fxGesture == null || fxTake != null) return;
        if (pauseFxLoop(time)) saveFxPosition();
        else startFxLoop(time);
    }

    void cycleFxDirection(long time) {
        FxGesture.Direction previous = fxDirection;
        fxDirection = previous.next();
        if (fxLoop != null) {
            fxLoop = fxLoop.redirect(fxDirection, time);
            audio.playFxGesture(fxLoop);
        } else if (fxGesture != null && fxLoopPhase >= 0) {
            fxLoopPhase = fxDirection.phaseFrom(previous, fxLoopPhase, fxGesture.duration);
        }
        store.edit().putInt("xy.direction", fxDirection.ordinal()).apply();
    }

    void clearFxLoop(long time) {
        if (fxGesture == null || fxTake != null) return;
        if (pauseFxLoop(time)) saveFxPosition();
        fxGesture = null;
        fxLoopPhase = -1;
        store.edit().remove("xy.gesture").apply();
    }

    void dryFx(long time) {
        cancelFxRecording();
        pauseFxLoop(time);
        positionFxZones(-1);
        saveFxPosition();
    }

    private void startFxLoop(long time) {
        fxLoop = new FxGesture.Playback(fxGesture, fxDirection, time, Math.max(0, fxLoopPhase));
        audio.playFxGesture(fxLoop);
    }

    private boolean pauseFxLoop(long time) {
        if (fxLoop == null) return false;
        fxLoopPhase = fxLoop.phase(time);
        positionFxZones(fxLoop.point(time));
        fxLoop = null;
        audio.playFxGesture(null);
        return true;
    }

    private void positionFxZones(int point) {
        fxPosition = point;
        audio.positionFxZones(point);
    }

    private void saveFxPosition() {
        store.edit().putInt("xy.pointer.x", FxGesture.x(fxPosition)).putInt("xy.pointer.y", FxGesture.y(fxPosition)).apply();
    }

    void invalidateControls() {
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
        pattern.save(store);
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
                pattern = next;
                tableHistory.reset(pattern);
                newClipboardSelection();
                cell = pattern.clipCell(cell);
                lockUndo = null;
            }
            SharedPreferences.Editor editor = store.edit();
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

    private void acceptWav(int g, ReadyWav wav) {
        sampleSources[g] = wav == null ? null : wav.source;
        sampleFrames[g] = wav == null ? 0 : wav.frames;
        sampleCueEnd[g] = wav == null ? 0 : wav.cueEnd;
        sampleCueNames[g] = wav == null ? null : wav.cueNames;
        sampleName[g] = wav == null ? "" : wav.name;
    }

    private void clearSample(int g) {
        ++sampleGeneration[g];
        acceptWav(g, null);
        audio.setSample(g, 0);
    }

    void restoreProject(Pattern next, File[] media, int fileSlices, String libraryKey, String libraryState) {
        cancelWorkingLoad();
        ++workspaceSerial;
        SharedPreferences.Editor editor = store.edit().putString(libraryKey, libraryState);
        next.writePreferences(editor);
        for (int g = 0; g < media.length; ++g) {
            if (media[g] == null) editor.remove("wav." + g);
            else editor.putString("wav." + g, Uri.fromFile(media[g]).toString());
            editor.putBoolean("wav.cues." + g, (fileSlices & (1 << g)) != 0);
        }
        editor.apply();
        audio.playing = false;
        audio.rewind();
        pattern = next;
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
        locksView = false;
        plane = next % Pattern.PLANES;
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

    void toggleClipboard() {
        if (!clipboardOpen && song.active()) return;
        if (clipboardOpen) {
            clipboardOpen = false;
            if (clipboard != null && clipboard.cut) clipboard = null;
        } else {
            if (soundBrowser != null) closeSoundBrowser();
            clearController();
            showMeters(false);
            showFxZones(false);
            clipboardOpen = true;
            locksView = false;
            clipboardPlacing = clipboard != null;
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
        int planes = clipboardAllPlanes ? GridClipboard.ALL_PLANES : 1 << plane;
        clipboard = new GridClipboard(pattern, clipboardSelection, planes, cut, editVersion);
        clipboardPlacing = true;
        clipboardSelection = null;
        clipboardTarget = -1;
        invalidateControls();
    }

    void deleteClipboardSelection() {
        if (clipboardSelection == null || song.active()) return;
        int planes = clipboardAllPlanes ? GridClipboard.ALL_PLANES : 1 << plane;
        GridClipboard.delete(pattern, clipboardSelection, planes);
        clipboardSelection = null;
        edited();
    }

    void changeTableHistory(boolean redo) {
        if (song.active()) return;
        if (redo ? tableHistory.redo(pattern) : tableHistory.undo(pattern)) finishTableRestore();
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
        if (song.active()) return;
        if (clipboardOpen) toggleClipboard();
        if (soundBrowser != null) closeSoundBrowser();
        locksView = !locksView;
        if (locksView) {
            plane = 0;
            page = EDIT;
            envelopeEditing = false;
        }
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
        int key = (plane * Pattern.GROUPS + group) * Pattern.CELLS + cell;
        boolean continuing = repeating && key == stickHistoryKey && editVersion == stickHistoryRevision;
        if (plane == 0 && pattern.slices(group)) {
            int count = sliceCount(group);
            int current = pattern.slice(group, cell);
            pattern.setSlice(group, cell, Math.min(count - 1, current + amount));
            if (pattern.slice(group, cell) == current) return;
            edited(continuing);
            stickHistoryKey = key;
            stickHistoryRevision = editVersion;
            if (!audio.playing) audio.preview(group, cell);
            return;
        }
        if (plane == 0 && pattern.group(group, 4) == 2) {
            boolean hit = amount > 0;
            if (pattern.gate(cell) == hit) return;
            pattern.setGate(cell, hit);
        } else {
            int current = pattern.value(plane, cell);
            int next = plane == 0 && pattern.group(group, 4) == 0
                ? pattern.stepPitch(current, amount) : current + amount;
            pattern.set(plane, cell, next);
            if (pattern.value(plane, cell) == current) return;
        }
        edited(continuing);
        stickHistoryKey = key;
        stickHistoryRevision = editVersion;
    }

    void toggleHit() {
        boolean open = !pattern.gate(cell);
        pattern.setGate(cell, open);
        edited();
        if (open && !audio.playing) audio.preview(group, cell);
    }

    void rhythmFill(boolean euclidean) {
        if (euclidean) pattern.euclideanRhythm(group);
        else pattern.randomizeRhythm(group, pattern.slices(group) ? sliceCount(group) : 0, random);
        edited();
        Log.i("TRKR", (euclidean ? "Euclidean" : "Weighted random") + " rhythm "
            + (pattern.pathScope ? "path" : "table") + " hits=" + pattern.rhythmHits(group)
            + " cells=" + pattern.rhythmSize(group));
    }

    void editCellValue(int p, int address, int g) {
        if (p == 0 && pattern.slices(g)) {
            chooseCellSlice(address, g);
            return;
        }
        if (p == 0 && pattern.group(g, 4) == 2) {
            page = ENGINE;
            invalidateControls();
            return;
        }
        if (p == 3) {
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
        String[] choices = new String[count];
        String[] cues = sliceNames(g);
        for (int i = 0; i < count; ++i) {
            String name = cues == null ? "" : cues[i];
            choices[i] = Pattern.sliceLabel(i) + (name.isEmpty() ? "" : "  ·  " + name);
        }
        dialog().setTitle("Slice  ·  " + Pattern.PADS[g] + " " + TrkrView.coordinate(address))
            .setSingleChoiceItems(choices, current < count ? current : -1, (d, selected) -> {
                if (pattern == target && generation == sampleGeneration[g] && target.slices(g)
                        && target.containsCell(address) && selected < sliceCount(g)) {
                    target.setSlice(g, address, selected);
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
        dialog().setTitle("Cell FX").setSingleChoiceItems(effects, current, (d, i) -> {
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
        if (dragging) {
            audio.change(pattern);
            invalidateControls();
        } else {
            edited();
        }
    }

    void togglePlay() {
        if (song.active()) return;
        audio.playing = !audio.playing;
        if (!audio.playing) audio.midi.silence();
        invalidateControls();
    }

    void loadSample() {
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

    void attachWavAudition(DeckDialog prompt, Supplier<Uri> selection) {
        stopWavAudition();
        wavAuditionDialog = prompt;
        Button audition = prompt.getButton(DeckDialog.BUTTON_NEUTRAL);
        audition.setOnClickListener(v -> {
            if (wavAuditionPlaying) { stopWavAudition(); return; }
            Uri uri = selection.get();
            if (uri == null) return;
            int request = ++wavAuditionRequest;
            wavAuditionPlaying = true;
            audition.setText("Stop");
            files.execute(() -> {
                try {
                    Wav wav = Wav.read(getContentResolver().openInputStream(uri));
                    long sample = TrkrAudio.prepareWavPreview(wav);
                    if (sample == 0) throw new IOException("Could not prepare WAV audition.");
                    long duration = wav.sourceFrames * 1000L / wav.sourceRate;
                    ui.post(() -> {
                        if (destroyed || !visible || !prompt.isShowing() || wavAuditionRequest != request) {
                            TrkrAudio.discardSample(sample);
                            return;
                        }
                        audio.previewWav(sample);
                        ui.postDelayed(() -> {
                            if (wavAuditionRequest == request) {
                                wavAuditionPlaying = false;
                                audition.setText("Audition");
                            }
                        }, duration);
                    });
                } catch (IOException | RuntimeException failure) {
                    ui.post(() -> {
                        if (destroyed || wavAuditionRequest != request) return;
                        stopWavAudition();
                        toast("Could not audition WAV. " + failure.getMessage());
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

    boolean fileSlices(int g) { return store.getBoolean("wav.cues." + g, false); }

    int fileSliceMask() {
        int mask = 0;
        for (int g = 0; g < Pattern.GROUPS; ++g) if (fileSlices(g)) mask |= 1 << g;
        return mask;
    }

    void toggleFileSlices() {
        String source = store.getString("wav." + group, "");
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
        files.execute(() -> {
            try {
                ReadyWav wav = readWav(uri, audio.sampleRate(), readCues, readCues && changeMode, g);
                boolean marked = wav.source.cuts != null;
                ui.post(() -> {
                    if (destroyed || generation != sampleGeneration[g]
                            || (ready != null && (pattern != expected || soundSelection[g] != soundChoice || song.active()))) {
                        TrkrAudio.discardSample(wav.handle);
                        deleteSharedSample(owned);
                        return;
                    }
                    audio.setSample(g, wav.handle);
                    acceptWav(g, wav);
                    matchSampleRate(g, audio.sampleRate());
                    if (selected) {
                        if (pattern.group(g, 0) < 6) pattern.setGroup(g, 0, 6);
                        store.edit().putString("wav." + g, uri.toString()).putBoolean("wav.cues." + g, marked).apply();
                        edited();
                    } else {
                        if (changeMode) store.edit().putBoolean("wav.cues." + g, marked).apply();
                        invalidateControls();
                    }
                    if (ready != null) ready.run();
                });
            } catch (IOException | SecurityException failure) {
                deleteSharedSample(owned);
                ui.post(() -> {
                    if (destroyed || generation != sampleGeneration[g]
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
        String source = store.getString("wav." + target, "");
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
        releaseValueControls();
        boolean cues = fileSlices(group);
        int engine = SoundPresets.engine(pattern, group);
        int type = sounds.active(pattern, group, engine, cues).type;
        soundBrowser = new SoundBrowser(pattern, group, cues, type,
            store.getBoolean("sound.autoplay", false), sounds::options);
        soundBrowserChanged(true);
    }

    void closeSoundBrowser() {
        soundBrowser = null;
        audio.stopPresetPreview();
        releaseValueControls();
        invalidateControls();
    }

    void soundBrowserChanged(boolean selectionChanged) {
        if (selectionChanged && soundBrowser.autoplay) auditionBrowser(false);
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

    void saveSoundPreset() {
        if (editingLocks() || song.active() || presetPrompt != null) return;
        int head = group, engine = SoundPresets.engine(pattern, head);
        int currentType = sounds.active(pattern, head, engine, fileSlices(head)).type;
        Pattern source = new Pattern(pattern);
        EditText entry = DeckStyle.input(this);
        entry.setSingleLine();
        entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(SoundLibrary.NAME_LENGTH)});
        entry.setHint("Preset name");
        String[] types = SoundPresets.types(engine);
        String engineName = SoundPresets.ENGINES[engine];
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(-1, -2);
        nameParams.bottomMargin = DeckStyle.dp(this, 10);
        fields.addView(entry, nameParams);
        DeckChoice categoryPicker = SoundPresets.hasDrumCategories(engine)
            ? tableChoice(fields, "Category", types, currentType) : null;
        String engineLabel = SoundPresets.hasDrumCategories(engine) ? engineName : engineName + "  ·  " + types[currentType];
        DeckDialog prompt = dialog().setTitle("Save preset").setMessage(engineLabel).setView(fields)
            .setPositiveButton("Save", null).setNegativeButton("Cancel", null).create();
        presetPrompt = prompt;
        prompt.setOnDismissListener(closed -> presetPrompt = null);
        prompt.show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int type = categoryPicker == null ? currentType : categoryPicker.selected();
            String category = engineName + "  ·  " + types[type];
            String name = SoundLibrary.cleanName(entry.getText().toString());
            if (name.isEmpty() || SoundLibrary.reserved(name, engine, type)) {
                entry.setError(name.isEmpty() ? "Enter a preset name" : "Choose a name for your preset");
                return;
            }
            Runnable save = () -> {
                sounds.save(name, source, head, engine, type);
                prompt.dismiss();
                toast("Saved " + name + " in " + types[type]);
                invalidateControls();
            };
            if (sounds.contains(name, engine, type))
                dialog().setTitle("Replace " + name + "?").setMessage(category)
                    .setPositiveButton("Replace", (confirmation, which) -> save.run())
                    .setNegativeButton("Cancel", null).show();
            else save.run();
        });
    }

    void useBrowserSound() {
        SoundBrowser selected = soundBrowser;
        if (selected == null || selected.pattern != pattern || song.active()) {
            closeSoundBrowser();
            return;
        }
        int head = selected.head, engine = selected.engine, type = selected.soundType();
        int choice = ++soundSelection[head];
        SoundPresets.Preset preset = selected.selected();
        Runnable apply = () -> {
            SoundPresets.apply(pattern, head, engine, type, preset);
            envelopeFocus = 0;
            envelopeEditing = false;
            edited();
        };
        if (SoundPresets.usesRegions(engine) && (type == 1) != fileSlices(head)) {
            boolean cues = type == 1;
            String source = store.getString("wav." + head, "");
            if (cues && source.isEmpty()) {
                toast("Load a WAV with cue markers first");
                return;
            }
            closeSoundBrowser();
            if (!source.isEmpty()) load(head, Uri.parse(source), false, cues, true, null, choice, apply);
            else {
                store.edit().putBoolean("wav.cues." + head, false).apply();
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

    void mixChanged() { audio.changeMix(pattern); }

    void saveWorkspace() { pattern.save(store); }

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
                pattern.save(store);
            }
        } else if (dy != 0) {
            int row = dy < 0 ? 0 : 4;
            envelopeFocus = Math.min(fields.length - 1, row + current % 4);
        } else {
            int begin = current / 4 * 4, end = Math.min(begin + 3, fields.length - 1);
            int next = current + dx;
            if ((next < begin || next > end) && changeEnginePage(dx)) return;
            envelopeFocus = Math.max(begin, Math.min(end, next));
        }
        invalidateControls();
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

    void chooseOutput() {
        boolean jack = audio.analogJack();
        TrkrAudio.Output profile = audio.outputProfile();
        String level = "Master " + outputDbLabel(audio.outputDb(profile));
        String usb = "Audiohub rate · " + (audio.fastUsb() ? "Prefer 96 kHz" : "48 kHz stereo");
        String check = "Output check · −18 dBFS";
        String[] options = jack ? new String[]{level, usb, check, "Jack mode · " + (audio.lineOut() ? "Line Out" : "Headphones")}
            : new String[]{level, usb, check};
        String fallback = profile == TrkrAudio.Output.AUDIOHUB && audio.audiohubFallback() ? " fallback" : "";
        dialog().setTitle(profile.label + " · " + outputRateLabel(audio.sampleRate()) + fallback)
            .setItems(options, (d, which) -> {
                if (which == 0) chooseMaster(profile);
                else if (which == 1) chooseAudiohubRate();
                else if (which == 2) chooseOutputCheck();
                else chooseJackMode();
            }).setNegativeButton("Close", null).show();
    }

    private void chooseMaster(TrkrAudio.Output profile) {
        String title = profile.label + " master";
        int initial = audio.outputDb(profile), min = TrkrAudio.MIN_OUTPUT_DB;
        android.widget.SeekBar bar = DeckStyle.slider(this);
        bar.setMax(TrkrAudio.MAX_OUTPUT_DB - min);
        bar.setProgress(initial - min);
        bar.setContentDescription(title);
        boolean[] applied = {false};
        DeckDialog prompt = dialog().setTitle(title + " · " + outputDbLabel(initial)).setView(bar)
            .setPositiveButton("Apply", (d, which) -> {
                applied[0] = true;
                store.edit().putInt("output.db." + profile.name(), audio.outputDb(profile)).apply();
            }).setNegativeButton("Cancel", null).create();
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int db = min + progress;
                audio.setOutputDb(profile, db);
                prompt.setTitle(title + " · " + outputDbLabel(db));
                invalidateControls();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        prompt.setOnDismissListener(d -> {
            if (!applied[0]) audio.setOutputDb(profile, initial);
            invalidateControls();
        });
        prompt.show();
    }

    private void chooseAudiohubRate() {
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

    private void chooseJackMode() {
        dialog().setTitle("Jack mode")
            .setSingleChoiceItems(new String[]{"Headphones", "Line Out"}, audio.lineOut() ? 1 : 0, (d, which) -> {
                audio.setLineOut(which == 1);
                invalidateControls();
                d.dismiss();
            }).setNegativeButton("Cancel", null).show();
    }

    private void chooseOutputCheck() {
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

    private static String cueKey(int slot, int field) { return "chop." + slot + "." + field; }

    int cueValue(int slot, int field) { return cueValues[slot][field]; }

    boolean setCueValue(int slot, int field, int value) {
        int next = CueEffects.clamp(field, value);
        if (next == cueValues[slot][field]) return false;
        cueValues[slot][field] = next;
        return true;
    }

    void saveCue(int slot) {
        SharedPreferences.Editor edit = store.edit();
        for (int field = CueEffects.LENGTH; field < CueEffects.FIELDS.length; ++field)
            edit.putInt(cueKey(slot, field), cueValues[slot][field]);
        edit.apply();
    }

    private void requestCue(int slot, TrkrAudio.CueAction action) {
        audio.requestCue(slot, action, cueValues[slot]);
    }

    private void clearController() {
        recording.controls.clear();
        selectHeld = selectChord = false;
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
        return !clipboardOpen && page != PROJECT && page != TIMING && page != EDIT && page != MIXER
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

    int selectedPathVisit() {
        if (pattern != pathPattern || pattern.head(plane, group) != pathHead
                || pathVisit < 0 || pathVisit >= pattern.length(plane, group)) return -1;
        return pattern.clipCell(pattern.pathCell(plane, group, pathVisit)) == cell ? pathVisit : -1;
    }

    private boolean stepPath() {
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
        if (collisionEditor != null) return collisionEditor.key(event);
        if (sliceEditor != null) return sliceEditor.key(event);
        if (clipboardOpen) return clipboardKey(event);
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        // Android can remap an unhandled left-stick press to D-pad center.
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBL) {
            if (first && canEditWithStick()) toggleHit();
            return true;
        }
        if (soundBrowser != null && soundBrowserKey(event, down, first)) return true;
        int g = code == KeyEvent.KEYCODE_BUTTON_A ? 0 : code == KeyEvent.KEYCODE_BUTTON_B ? 1
            : code == KeyEvent.KEYCODE_BUTTON_X ? 2 : code == KeyEvent.KEYCODE_BUTTON_Y ? 3 : -1;
        if (g >= 0) {
            if (first) {
                if (selectHeld) { selectChord = true; selectPlane(g); }
                else {
                    group = g;
                    invalidateControls();
                }
            }
            return true;
        }
        if (page == PROJECT || page == TIMING) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: if (first) moveProjectOrTiming(-1, 0, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: if (first) moveProjectOrTiming(1, 0, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_UP: if (down) moveProjectOrTiming(0, -1, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) moveProjectOrTiming(0, 1, event.getEventTime(), false); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: if (first && page == PROJECT && song.arrangement()) song.chooseRow(song.cursor); return true;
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
            }
        }
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE:
                if (first) {
                    if (page == TIMING && song.active()) song.togglePlay();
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
                        else selectPlane(plane + 1);
                    }
                    selectHeld = false;
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (first) requestCue(code == KeyEvent.KEYCODE_BUTTON_L1 ? 0 : 1, TrkrAudio.CueAction.MARK);
                return true;
            case KeyEvent.KEYCODE_BUTTON_L2:
            case KeyEvent.KEYCODE_BUTTON_R2:
                if (first) requestCue(code == KeyEvent.KEYCODE_BUTTON_L2 ? 0 : 1, TrkrAudio.CueAction.TRIGGER);
                return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: if (first) toggleGridSize(); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first && !editingLocks() && (event.getFlags() & KeyEvent.FLAG_FALLBACK) == 0) {
                    if (page == TABLE && plane == 0) toggleHit();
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

    private boolean clipboardKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        long time = event.getEventTime();
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_L1: if (first) changeTableHistory(false); break;
            case KeyEvent.KEYCODE_BUTTON_R1: if (first) changeTableHistory(true); break;
            case KeyEvent.KEYCODE_BUTTON_Y: if (first) restoreSavedTables(); break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: if (!down && !event.isCanceled()) selectPlane(plane + 1); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE: if (first) togglePlay(); break;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_BUTTON_B: if (!down) toggleClipboard(); break;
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
            if (dx != 0) timingWarps = dx > 0;
            else if (timingWarps) song.warpPass = Math.max(0, Math.min(SongWarps.PASSES - 1, song.warpPass + dy));
            invalidateControls();
        }
    }

    private TrkrView mixerDeck() { return deck != null ? deck : fallback; }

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
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first) {
                    if (soundBrowser.choosingEngine())
                        soundBrowserChanged(soundBrowser.selectEngine(soundBrowser.engineFocus()));
                    else useBrowserSound();
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
                if (!down) {
                    if (soundBrowser.choosingEngine()) {
                        soundBrowser.toggleEnginePicker();
                        invalidateControls();
                    } else closeSoundBrowser();
                }
                break;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (first && !soundBrowser.choosingEngine()) auditionBrowser(true);
                break;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (first && !soundBrowser.choosingEngine()) toggleBrowserAutoplay();
                break;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) {
                    soundBrowser.toggleEnginePicker();
                    invalidateControls();
                }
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
