package com.s3g.trkr;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TrkrActivity extends Activity implements DisplayManager.DisplayListener {
    private static final int LOAD_WAV = 100;
    static final int HEAD = 0, TABLE = 1, SOUND = 2, ENVELOPE = 3, MIXER = 4, SONG = 5;
    private SharedPreferences store;
    private DisplayManager displays;
    private Presentation lower;
    private TrkrView grid, fallback, deck;
    private boolean visible, selectHeld, selectChord, stickHeld, auditionHeld, destroyed;
    private int hatX, hatY, lastDx, lastDy, sampleTarget, midiChoice;
    private boolean lastWasHat;
    private float stickX, stickY;
    private long lastMove, nextValueEdit, nextStatus;
    private final Random random = new Random();
    private final Handler ui = new Handler();
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final int[] sampleGeneration = new int[Pattern.GROUPS];
    final String[] sampleName = {"", "", "", ""};
    final long[] readout = new long[Pattern.DISPLAY_WORDS];
    private final long[] scratch = new long[Pattern.DISPLAY_WORDS];
    Pattern pattern;
    TrkrAudio audio;
    SongDesk song;
    int group, plane, cell, page, editVersion, zoomX, zoomY;
    boolean jumpArmed, zoom;
    int envelopePage;

    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!visible) return;
            long visits = readout[Pattern.DISPLAY_HEADS + plane];
            audio.readDisplay(readout, scratch);
            song.observe(readout[Pattern.DISPLAY_SONG]);
            if (page == HEAD && visits != readout[Pattern.DISPLAY_HEADS + plane]) {
                if (deck != null) deck.invalidate();
                else fallback.invalidate();
            }
            long now = SystemClock.uptimeMillis();
            if (stickHeld && !song.active() && now >= nextValueEdit) {
                int delta = 0;
                if (Math.abs(stickX) > .48f) delta = stickX > 0 ? 1 : -1;
                else if (Math.abs(stickY) > .48f) delta = stickY < 0 ? 5 : -5;
                if (delta != 0) {
                    adjust(delta);
                    nextValueEdit = now + 115;
                }
            }
            if (now >= nextStatus) {
                audio.reclaimSamples();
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
        pattern = new Pattern(store);
        if (state != null) sampleTarget = state.getInt("sampleTarget");
        audio = new TrkrAudio(getSystemService(AudioManager.class), pattern);
        song = new SongDesk(this, store, files, ui);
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
    }

    @Override protected void onStop() {
        visible = false;
        grid.removeCallbacks(update);
        displays.unregisterDisplayListener(this);
        dismissDisplay();
        clearController();
        audio.foreground(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        files.shutdown();
        audio.close();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) immersive(getWindow());
    }

    private static void immersive(Window window) {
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

    void invalidateControls() {
        grid.invalidate();
        fallback.invalidate();
        if (deck != null) deck.invalidate();
    }

    void edited() {
        ++editVersion;
        audio.change(pattern);
        pattern.save(store);
        invalidateControls();
    }

    void resetSongReadout() {
        Arrays.fill(readout, 0);
        ++editVersion;
        invalidateControls();
    }

    void loadPattern(Pattern next) {
        audio.playing = false;
        audio.rewind();
        pattern = next;
        edited();
    }

    void restoreProject(Pattern next, File[] media, String libraryKey, String libraryState) {
        SharedPreferences.Editor editor = store.edit().putString(libraryKey, libraryState);
        next.writePreferences(editor);
        for (int g = 0; g < media.length; ++g) {
            if (media[g] == null) editor.remove("wav." + g);
            else editor.putString("wav." + g, Uri.fromFile(media[g]).toString());
        }
        editor.apply();
        audio.playing = false;
        audio.rewind();
        pattern = next;
        ++editVersion;
        audio.change(pattern);
        for (int g = 0; g < media.length; ++g) {
            ++sampleGeneration[g];
            audio.setSample(g, 0);
            if (media[g] == null) {
                sampleName[g] = pattern.group(g, 0) >= VoicePatch.SYNTHS ? "RELINK WAV" : "";
            } else {
                load(g, Uri.fromFile(media[g]), false);
            }
        }
        invalidateControls();
    }

    void selectPlane(int next) {
        plane = next % Pattern.PLANES;
        invalidateControls();
    }

    void toggleZoom() {
        zoom = !zoom;
        if (zoom) {
            zoomX = Math.max(0, Math.min(Pattern.COLS - 8, cell % Pattern.COLS - 3));
            zoomY = Math.max(0, Math.min(Pattern.ROWS - 8, cell / Pattern.COLS - 3));
        }
        invalidateControls();
    }

    void adjust(int amount) {
        if (plane == 0 && pattern.group(group, 4) == 2) pattern.setGate(cell, amount > 0);
        else pattern.set(plane, cell, pattern.value(plane, cell) + amount);
        edited();
    }

    void toggleHit() {
        boolean open = !pattern.gate(cell);
        pattern.setGate(cell, open);
        edited();
        if (open && !audio.playing) audio.preview(group, cell);
    }

    void rhythmFill(boolean euclidean) {
        if (euclidean) pattern.euclideanRhythm(group);
        else pattern.randomizeRhythm(group, random);
        edited();
        Log.i("TRKR", (euclidean ? "Euclidean" : "Weighted random") + " rhythm "
            + (pattern.pathScope ? "path" : "table") + " hits=" + pattern.rhythmHits(group)
            + " cells=" + pattern.rhythmSize(group));
    }

    void chooseDensity() {
        chooseNumber("Random density (%)", 100, pattern.density, value -> {
            pattern.density = value;
            edited();
        });
    }

    void chooseBias() {
        chooseNumber("Weight every fourth cell (%)", 100, pattern.bias, value -> {
            pattern.bias = value;
            edited();
        });
    }

    void chooseRhythmPulses() {
        int limit = pattern.rhythmSize(group);
        chooseNumber("Euclidean hits / " + limit, limit, Math.min(limit, pattern.rhythmPulses), value -> {
            pattern.rhythmPulses = value;
            edited();
        });
    }

    void chooseVoiceField(int field) {
        int g = group;
        int model = pattern.group(g, 0);
        String title = Pattern.MODELS[model] + "  ·  " + VoicePatch.LABELS[field];
        boolean note = field == VoicePatch.NOTE;
        boolean log = field == VoicePatch.CUTOFF;
        int min = note ? 0 : VoicePatch.MIN[field];
        int max = VoicePatch.MAX[field];
        boolean fine = !log && max > 500;
        int value = note ? pattern.drumNote(g) : pattern.voice(g, model, field);
        int steps = fine || log ? 1000 : max - min;
        java.util.function.IntUnaryOperator read = progress -> {
            double t = (double) progress / steps;
            if (log) return (int) Math.round(min * Math.pow((double) max / min, t));
            return min + (int) Math.round((max - min) * (fine ? t * t * t : t));
        };
        double position = (double) (value - min) / (max - min);
        if (log) position = Math.log((double) value / min) / Math.log((double) max / min);
        else if (fine) position = Math.cbrt(position);
        int initial = (int) Math.round(steps * position);
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(steps);
        bar.setProgress(initial);
        bar.setContentDescription(title);
        String defaultLabel = note ? "GM " + VoicePatch.GM[model] : "Default";
        AlertDialog d = dialog().setTitle(title + "  " + VoicePatch.display(field, value))
            .setView(bar)
            .setPositiveButton("Apply", (choice, which) -> {
                int progress = bar.getProgress();
                pattern.setVoice(g, model, field, progress == initial && !note ? value : read.applyAsInt(progress));
                edited();
            })
            .setNeutralButton(defaultLabel, (choice, which) -> {
                pattern.setVoice(g, model, field, VoicePatch.DEFAULTS[model][field]);
                edited();
            })
            .setNegativeButton("Cancel", null).create();
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                d.setTitle(title + "  " + VoicePatch.display(field, read.applyAsInt(progress)));
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        d.show();
    }

    void chooseCellValue(int p, int address, int g) {
        if (p == 0 && pattern.group(g, 4) == 2) {
            page = SOUND;
            invalidateControls();
            return;
        }
        if (p == 3) {
            if (pattern.value(3, address) >= Burst.FIRST_FX) openBurst(address);
            else chooseCellFx(address);
            return;
        }
        String title = p == 0 ? "Cell MIDI value" : Pattern.ROLES[p] + " value";
        chooseNumber(title, p == 2 ? 100 : 127, pattern.value(p, address), value -> {
            pattern.set(p, address, value);
            edited();
        });
    }

    void openBurst(int address) {
        selectPlane(3);
        int fx = pattern.value(3, address);
        BurstEditor.show(this, address, Math.max(0, fx - Burst.FIRST_FX));
    }

    void chooseCellFx(int address) {
        String[] effects = Arrays.copyOf(Pattern.FX, Burst.FIRST_FX + 1);
        effects[Burst.FIRST_FX] = "BURST…";
        int current = Math.min(pattern.value(3, address), Burst.FIRST_FX);
        dialog().setTitle("Cell FX").setSingleChoiceItems(effects, current, (d, i) -> {
            d.dismiss();
            if (i == Burst.FIRST_FX) openBurst(address);
            else {
                pattern.set(3, address, i);
                edited();
            }
        }).setNegativeButton("Cancel", null).show();
    }

    void choosePitchTable() {
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.VERTICAL);
        int margin = (int) (18 * getResources().getDisplayMetrics().density);
        choices.setPadding(margin, 0, margin, 0);
        android.widget.Spinner root = tableChoice(choices, "Root", Pattern.NOTES, pattern.root);
        android.widget.Spinner scale = tableChoice(choices, "Scale", Pattern.SCALES, pattern.scale);
        android.widget.Spinner format = tableChoice(choices, "Pitch readout",
            new String[]{"Note names", "MIDI numbers"}, pattern.noteNumbers ? 1 : 0);
        Runnable apply = () -> {
            pattern.root = root.getSelectedItemPosition();
            pattern.scale = scale.getSelectedItemPosition();
            pattern.noteNumbers = format.getSelectedItemPosition() != 0;
        };
        dialog().setTitle("Pitch values")
            .setView(choices)
            .setNeutralButton("Apply", (dialog, which) -> { apply.run(); edited(); })
            .setNegativeButton("Shuffle pitches", (dialog, which) -> {
                apply.run();
                pattern.fill(0, group, false, random);
                edited();
            })
            .setPositiveButton("Fill scale", (dialog, which) -> {
                apply.run();
                pattern.fill(0, group, false, null);
                edited();
            })
            .show();
    }

    android.widget.Spinner tableChoice(LinearLayout parent, String label, String[] items, int selection) {
        android.widget.TextView title = new android.widget.TextView(this);
        title.setText(label);
        parent.addView(title);
        android.widget.Spinner picker = new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<>(this,
            android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(adapter);
        picker.setSelection(selection);
        picker.setContentDescription(label);
        parent.addView(picker);
        return picker;
    }

    void fill(boolean euclid, boolean shuffle) {
        pattern.fill(plane, group, euclid, shuffle ? random : null);
        edited();
    }

    void togglePlay() {
        if (page == SONG || song.active()) { song.togglePlay(); return; }
        audio.playing = !audio.playing;
        if (!audio.playing) audio.midi.silence();
        invalidateControls();
    }

    void loadSample() {
        sampleTarget = group;
        Intent chooser = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        chooser.setType("audio/*");
        chooser.addCategory(Intent.CATEGORY_OPENABLE);
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(chooser, LOAD_WAV); }
        catch (android.content.ActivityNotFoundException unavailable) { toast("No file picker"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == SongDesk.SAVE_ARCHIVE || request == SongDesk.OPEN_ARCHIVE) {
            song.result(request, result == RESULT_OK && data != null ? data.getData() : null);
            return;
        }
        if (request != LOAD_WAV || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException temporary) {
            toast("This provider grants access for this session only");
        }
        load(sampleTarget, uri, true);
    }

    private void load(int g, Uri uri, boolean selected) {
        int generation = ++sampleGeneration[g];
        files.execute(() -> {
            try {
                Wav wav = Wav.read(getContentResolver().openInputStream(uri));
                long sample = TrkrAudio.prepareSample(wav.rate, wav.stereo);
                if (sample == 0) throw new IOException("Sample could not be prepared");
                String name = "file".equals(uri.getScheme()) ? new File(uri.getPath()).getName() : sampleTitle(uri);
                ui.post(() -> {
                    if (destroyed || generation != sampleGeneration[g]) {
                        TrkrAudio.discardSample(sample);
                        return;
                    }
                    audio.setSample(g, sample);
                    sampleName[g] = name;
                    if (selected) {
                        if (pattern.group(g, 0) < 6) pattern.setGroup(g, 0, 6);
                        store.edit().putString("wav." + g, uri.toString()).apply();
                        edited();
                    } else invalidateControls();
                });
            } catch (IOException | SecurityException failure) {
                ui.post(() -> {
                    if (destroyed || generation != sampleGeneration[g]) return;
                    if (selected) toast(failure.getMessage());
                    else {
                        sampleName[g] = "RELINK WAV";
                        invalidateControls();
                    }
                });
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

    void chooseEngine() {
        int g = group;
        dialog().setTitle("Engine " + Pattern.PADS[g])
            .setSingleChoiceItems(Pattern.MODELS, pattern.group(g, 0), (choice, index) -> {
                pattern.setGroup(g, 0, index);
                edited();
                choice.dismiss();
            }).setNegativeButton("Cancel", null).show();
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

    void choosePulses() {
        chooseNumber("Euclidean pulses", Pattern.CELLS, pattern.pulses, value -> {
            pattern.pulses = value;
            edited();
        });
    }

    void mixChanged() { audio.change(pattern); }

    void saveMix() { pattern.save(store); }

    void toggleMixerButton(int strip, boolean solo) {
        if (solo) pattern.toggleSolo(strip);
        else pattern.toggleMute(strip);
        audio.changeMixer(pattern);
        if (!solo) saveMix();
        invalidateControls();
    }

    private void chooseNumber(String title, int max, int value, java.util.function.IntConsumer apply) {
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setContentDescription(title);
        AlertDialog d = dialog().setTitle(title + " · " + value).setView(bar)
            .setPositiveButton("Apply", (choice, which) -> apply.accept(bar.getProgress()))
            .setNegativeButton("Cancel", null).create();
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                d.setTitle(title + " · " + progress);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        d.show();
    }

    AlertDialog.Builder dialog() { return new AlertDialog.Builder(this); }

    void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }

    private void clearController() {
        selectHeld = selectChord = stickHeld = auditionHeld = false;
        stickX = stickY = 0;
        hatX = hatY = 0;
    }

    private void move(int dx, int dy, long time, boolean hat) {
        if (time - lastMove < 45 && dx == lastDx && dy == lastDy && hat != lastWasHat) return;
        lastMove = time;
        lastDx = dx;
        lastDy = dy;
        lastWasHat = hat;
        int x = Math.max(0, Math.min(Pattern.COLS - 1, cell % Pattern.COLS + dx));
        int y = Math.max(0, Math.min(Pattern.ROWS - 1, cell / Pattern.COLS + dy));
        cell = y * Pattern.COLS + x;
        if (zoom) {
            zoomX = Math.min(x, Math.max(x - 7, zoomX));
            zoomY = Math.min(y, Math.max(y - 7, zoomY));
        }
        invalidateControls();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return key(event) || super.dispatchKeyEvent(event);
    }

    private boolean key(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        int code = event.getKeyCode();
        int g = code == KeyEvent.KEYCODE_BUTTON_A ? 0 : code == KeyEvent.KEYCODE_BUTTON_B ? 1
            : code == KeyEvent.KEYCODE_BUTTON_X ? 2 : code == KeyEvent.KEYCODE_BUTTON_Y ? 3 : -1;
        if (g >= 0) {
            if (first) {
                if (selectHeld) { selectChord = true; selectPlane(g); }
                else {
                    group = g;
                    if (auditionHeld) audio.playPad(g);
                    invalidateControls();
                }
            }
            return true;
        }
        if (page == SONG) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: if (down) song.moveCursor(song.cursor - 1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: if (down) song.moveCursor(song.cursor + 1); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: if (first) song.chooseRow(song.cursor); return true;
                case KeyEvent.KEYCODE_BUTTON_L2:
                case KeyEvent.KEYCODE_BUTTON_R2: return true;
            }
        }
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE: if (first) togglePlay(); return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) { selectHeld = true; selectChord = false; }
                else if (!down && selectHeld) {
                    if (!selectChord && !event.isCanceled()) selectPlane(plane + 1);
                    selectHeld = false;
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1: stickHeld = down; nextValueEdit = 0; return true;
            case KeyEvent.KEYCODE_BUTTON_R1: auditionHeld = down; return true;
            case KeyEvent.KEYCODE_BUTTON_THUMBR: if (first) toggleZoom(); return true;
            case KeyEvent.KEYCODE_BUTTON_R2:
                if (first) { audio.jump(plane, group, cell); invalidateControls(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_L2:
                if (first) { pattern.pin(plane, group, cell, Pattern.PPQN); edited(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first) {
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

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return motion(event) || super.dispatchGenericMotionEvent(event);
    }

    private boolean motion(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE)
            return false;
        stickX = event.getAxisValue(MotionEvent.AXIS_X);
        stickY = event.getAxisValue(MotionEvent.AXIS_Y);
        int dx = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        int dy = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (page == SONG) {
            if (dy != hatY && dy != 0) song.moveCursor(song.cursor + dy);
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
