package com.s3g.trkr;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.hardware.display.DisplayManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Log;
import android.view.Display;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PerformanceActivity extends Activity {
    private static final String TAG = "TRKR-perf";
    private static final String[] LABELS = {"Song and kit changes", "Full settings edits", "Mixer-only edits",
        "Smaller buffer", "Smallest buffer"};
    private static final String[] ROUTES = {"system", "audiohub48", "audiohub96"};
    private static final int[] BRIGHT = {0xffef6d66, 0xffffd166, 0xff76a9fa, 0xff70cf8e};
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService files = Executors.newSingleThreadExecutor();
    private final long[] display = new long[Pattern.DISPLAY_WORDS], scratch = new long[Pattern.DISPLAY_WORDS];
    private final Button[] runButtons = new Button[3];
    private AudioManager manager;
    private TrkrAudio audio;
    private Presentation lower;
    private Grid grid, lowerGrid;
    private TextView status;
    private Pattern pattern;
    private String caseRoute;
    private JSONArray cases, windows;
    private long seconds, waitUntil, caseStart, lastStamp, lastEdit, nextCell, shownSecond;
    private int route, step, serial, edits;
    private long publishTotalNs, publishMaxNs;
    private boolean running, prepared, latency, foreground;
    private int requestedBuffer;
    private Button stop;

    private final Runnable clock = new Runnable() {
        @Override public void run() {
            if (!foreground) return;
            if (audio != null) {
                audio.readDisplay(display, scratch);
                audio.reclaimSamples();
            }
            if (running) measure();
            grid.invalidate();
            if (lowerGrid != null) lowerGrid.invalidate();
            ui.postDelayed(this, 16);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        manager = getSystemService(AudioManager.class);
        seconds = Math.max(10, Math.min(180, getIntent().getIntExtra("seconds", 25)));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 10, 24, 10);
        root.setBackgroundColor(0xff131614);
        status = new TextView(this);
        status.setTypeface(Typeface.MONOSPACE);
        status.setTextColor(0xffd8f1a6);
        status.setTextSize(16);
        status.setText("TRKR PERFORMANCE TEST");
        root.addView(status, -1, -2);
        LinearLayout buttons = new LinearLayout(this);
        root.addView(buttons, -1, -2);
        runButtons[0] = button(buttons, "System 48", () -> start(0));
        runButtons[1] = button(buttons, "Audiohub 48", () -> start(1));
        runButtons[2] = button(buttons, "Audiohub 96", () -> start(2));
        button(buttons, "Latency", this::armLatency);
        stop = button(buttons, "Stop", () -> stop("Stopped"));
        stop.setEnabled(false);
        grid = new Grid(false);
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    private Button button(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(view -> action.run());
        parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        return b;
    }

    @Override protected void onStart() {
        super.onStart();
        foreground = true;
        Display[] displays = getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if (displays.length > 0) {
            lower = new Presentation(this, displays[0]);
            lowerGrid = new Grid(true);
            lower.setContentView(lowerGrid);
            try { lower.show(); }
            catch (WindowManager.InvalidDisplayException unavailable) { lower = null; lowerGrid = null; }
        }
        ui.post(clock);
        int autorun = getIntent().getIntExtra("autorun", -1);
        if (autorun >= 0 && autorun < ROUTES.length) {
            getIntent().removeExtra("autorun");
            start(autorun);
        } else if (getIntent().getBooleanExtra("latency", false)) {
            getIntent().removeExtra("latency");
            armLatency();
        }
    }

    @Override protected void onStop() {
        foreground = false;
        ui.removeCallbacks(clock);
        if (running || latency) stop("App left the foreground");
        if (lower != null) lower.dismiss();
        lower = null;
        lowerGrid = null;
        super.onStop();
    }

    @Override protected void onDestroy() {
        files.shutdown();
        super.onDestroy();
    }

    private void closeAudio() {
        if (audio == null) return;
        audio.foreground(false);
        audio.close();
        audio = null;
    }

    private boolean hasAudiohub() {
        for (AudioDeviceInfo device : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (device.getProductName().toString().contains("Audiohub 2x4")) return true;
        return false;
    }

    private void start(int route) {
        if (running || latency) return;
        if ((route != 0) != hasAudiohub()) {
            status.setText(route == 0 ? "Disconnect the Audiohub for the system test." : "Connect the Audiohub before starting.");
            return;
        }
        this.route = route;
        cases = new JSONArray();
        step = 0;
        running = true;
        for (Button b : runButtons) b.setEnabled(false);
        stop.setEnabled(true);
        nextCase();
    }

    private void nextCase() {
        closeAudio();
        if (step == LABELS.length) { stop("Complete. Results saved on the Thor."); return; }
        windows = new JSONArray();
        lastStamp = lastEdit = nextCell = caseStart = 0;
        edits = 0;
        publishTotalNs = publishMaxNs = 0;
        caseRoute = null;
        shownSecond = -1;
        prepared = false;
        requestedBuffer = step < 3 ? 0 : route == 2 ? (step == 3 ? 1440 : 960) : (step == 3 ? 768 : 576);
        pattern = densePattern();
        audio = new TrkrAudio(manager, pattern, requestedBuffer);
        audio.setFastUsb(route == 2);
        for (TrkrAudio.Output output : TrkrAudio.Output.values()) audio.setOutputDb(output, -12);
        audio.foreground(true);
        waitUntil = System.nanoTime() + 12_000_000_000L;
        status.setText(LABELS[step] + " · waiting for output");
        ++serial;
    }

    private boolean matchesRoute(AudioTiming.Snapshot timing) {
        boolean usb = timing.route.contains("Audiohub 2x4");
        return !timing.route.equals("unconfirmed") && usb == (route != 0)
            && timing.rate == (route == 2 ? 96000 : 48000) && (route != 2 || timing.fast);
    }

    private void measure() {
        long now = System.nanoTime();
        AudioTiming.Snapshot timing = audio.timing;
        if (caseStart == 0) {
            if (now >= waitUntil) { stop("Requested route did not open. Partial report saved."); return; }
            if (prepared || timing == null || !matchesRoute(timing)) return;
            prepared = true;
            caseRoute = timing.route;
            startSignal(timing.rate);
            return;
        }
        if (timing == null || !matchesRoute(timing) || !timing.route.equals(caseRoute)) {
            stop("Output changed during the test. Partial report saved.");
            return;
        }
        if (timing.stamp != lastStamp && timing.stamp - timing.windowNs >= caseStart) {
            lastStamp = timing.stamp;
            windows.put(encode(timing));
        }
        long elapsed = (now - caseStart) / 1_000_000_000L;
        if (elapsed != shownSecond) {
            shownSecond = elapsed;
            status.setText(LABELS[step] + " · " + (step + 1) + "/" + LABELS.length + " · " + elapsed + "/" + (seconds + 5) + " s");
        }
        if (elapsed >= seconds + 5) {
            finishCase(true);
            ++step;
            nextCase();
            return;
        }
        if (step != 0 && now - lastEdit >= 16_000_000L) {
            lastEdit = now;
            int cycle = edits % 200;
            int amount = cycle < 100 ? cycle : 200 - cycle;
            pattern.setPan(1, amount - 50);
            pattern.setSend(2, MixEffects.REVERB, 15 + amount / 2);
            pattern.setEffect(MixEffects.BUS_DRIVE, 50 + amount / 2);
            boolean structural = now >= nextCell;
            if (structural) {
                pattern.set(2, edits % Pattern.CELLS, 60 + amount / 4);
                nextCell = now + 1_000_000_000L;
            }
            long start = System.nanoTime();
            if (structural || step == 1) audio.change(pattern);
            else audio.changeMix(pattern);
            long publishNs = System.nanoTime() - start;
            publishTotalNs += publishNs;
            publishMaxNs = Math.max(publishMaxNs, publishNs);
            ++edits;
        }
    }

    private void startSignal(int rate) {
        final int run = serial, scenario = step;
        final Pattern source = new Pattern(pattern);
        files.execute(() -> {
            long sample = 0, song = 0;
            try {
                if (scenario == 0) {
                    Pattern higher = new Pattern(source);
                    higher.setVoice(1, 1, VoicePatch.TUNE, 8);
                    int[][] words = {source.values, higher.values};
                    int kitWords = Pattern.GROUPS + 1, rowWords = 7 + Pattern.GROUPS;
                    int[] rows = new int[rowWords * 2], kits = new int[kitWords * 2];
                    Arrays.fill(kits, -1);
                    for (int row = 0; row < 2; ++row) {
                        int at = row * rowWords;
                        rows[at] = row;
                        rows[at + 1] = 4 * Pattern.PPQN;
                        rows[at + 2] = source.tempo();
                        Arrays.fill(rows, at + 3, at + 4 + Pattern.GROUPS, -1);
                        kits[row * kitWords] = 0;
                        kits[row * kitWords + 4] = row;
                    }
                    Wav first = wave(rate, 175), second = wave(rate, 235);
                    long a = TrkrAudio.preparePlaybackSample(first, null);
                    long b = TrkrAudio.preparePlaybackSample(second, null);
                    song = TrkrAudio.prepareSong(words, rows, new int[0][], kits, new long[]{a, b}, 1, true, rate);
                    if (song == 0) { TrkrAudio.discardSample(a); TrkrAudio.discardSample(b); }
                } else sample = TrkrAudio.preparePlaybackSample(wave(rate, 175), null);
            } catch (IOException failure) {
                Log.w(TAG, "Could not prepare the test fixture", failure);
            }
            long readySample = sample, readySong = song;
            ui.post(() -> {
                if (!running || run != serial || audio == null) {
                    TrkrAudio.discardSample(readySample);
                    TrkrAudio.releaseSong(readySong);
                    return;
                }
                if (readySample == 0 && readySong == 0) { stop("Could not prepare the audio fixture."); return; }
                if (readySong != 0) audio.startSong(readySong, true);
                else { audio.setSample(3, readySample); audio.playing = true; }
                caseStart = System.nanoTime();
            });
        });
    }

    private void finishCase(boolean completed) {
        if (cases == null || windows == null) return;
        try {
            cases.put(new JSONObject().put("name", LABELS[step]).put("completed", completed)
                .put("requestedBuffer", requestedBuffer).put("endingUnderruns", audio.underruns)
                .put("edits", edits).put("publishTotalNs", publishTotalNs)
                .put("publishMaxNs", publishMaxNs).put("windows", windows));
            saveReport();
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private JSONObject encode(AudioTiming.Snapshot s) {
        try {
            return new JSONObject().put("route", s.route).put("rate", s.rate).put("channels", s.channels)
                .put("fast", s.fast).put("fallback", s.fallback).put("buffer", s.bufferFrames)
                .put("queue", s.queueFrames).put("underruns", s.underruns)
                .put("frames", s.frames).put("windowNs", s.windowNs)
                .put("renderP99Us", s.renderP99).put("renderP999Us", s.renderP999).put("renderMaxUs", s.renderMax)
                .put("feedP99Us", s.feedP99).put("feedP999Us", s.feedP999).put("feedMaxUs", s.feedMax)
                .put("renderMisses", s.renderMisses).put("feedMisses", s.feedMisses)
                .put("writeP99Us", s.writeP99).put("writeMaxUs", s.writeMax)
                .put("fullUpdates", s.fullUpdates).put("fullMaxUs", s.fullMax).put("fullTotalNs", s.fullTotalNs)
                .put("mixUpdates", s.mixUpdates).put("mixMaxUs", s.mixMax).put("mixTotalNs", s.mixTotalNs);
        } catch (JSONException impossible) { throw new IllegalStateException(impossible); }
    }

    private void saveReport() {
        AtomicFile file = new AtomicFile(new File(getFilesDir(), "performance-" + ROUTES[route] + ".json"));
        FileOutputStream output = null;
        try {
            JSONObject json = new JSONObject().put("route", ROUTES[route]).put("seconds", seconds)
                .put("dualDisplay", lower != null).put("cases", cases);
            output = file.startWrite();
            output.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
            file.finishWrite(output);
        } catch (IOException | JSONException failure) {
            if (output != null) file.failWrite(output);
            Log.w(TAG, "Could not save performance results", failure);
        }
    }

    private void stop(String message) {
        if (running && step < LABELS.length) finishCase(false);
        running = latency = false;
        ++serial;
        closeAudio();
        for (Button b : runButtons) b.setEnabled(true);
        stop.setEnabled(false);
        status.setText(message);
    }

    private void armLatency() {
        if (running || latency) return;
        Pattern pulse = new Pattern();
        int g = 0;
        pulse.setGroup(g, 0, SoundPresets.SAMPLE_MODEL);
        pulse.setPan(g, 0);
        pulse.setVoice(g, SoundPresets.SAMPLE_MODEL, VoicePatch.ATTACK, 1);
        for (int c = 0; c < Pattern.CELLS; ++c) pulse.setGate(c, true);
        int requested = getIntent().getIntExtra("latencyBuffer", 0);
        int buffer = requested == 768 || requested == 576 ? requested : 0;
        audio = new TrkrAudio(manager, pulse, buffer);
        for (TrkrAudio.Output output : TrkrAudio.Output.values()) audio.setOutputDb(output, -12);
        audio.foreground(true);
        try {
            long sample = TrkrAudio.preparePlaybackSample(wave(48000, 2000), null);
            if (sample == 0) { stop("Could not prepare the latency pulse."); return; }
            audio.setSample(g, sample);
        } catch (IOException failure) { stop("Could not prepare the latency pulse."); return; }
        latency = true;
        stop.setEnabled(true);
        status.setText("Latency · A = pad pulse · B = output check");
        grid.setOnClickListener(v -> { if (latency) pad(System.nanoTime()); });
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (latency && event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                pad(event.getEventTime() * 1_000_000L);
            return true;
        }
        if (latency && event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                audio.checkOutput(3);
                reportOutput("Output check");
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void pad(long eventTimeNs) {
        long dispatchNs = System.nanoTime();
        audio.playPad(0);
        Log.i(TAG, "Pad eventNs=" + eventTimeNs + " dispatchNs=" + dispatchNs);
        reportOutput("Pad");
    }

    private void reportOutput(String source) {
        int run = serial;
        ui.postDelayed(() -> {
            if (latency && serial == run) Log.i(TAG, source + " PCM peak=" + display[Pattern.DISPLAY_PEAK]);
        }, 140);
    }

    private static Pattern densePattern() {
        Pattern pattern = new Pattern();
        pattern.setTempo(182);
        for (int c = 0; c < Pattern.CELLS; ++c) {
            pattern.setGate(c, true);
            pattern.set(1, c, 105 + c % 18);
            pattern.set(2, c, 100);
            pattern.set(3, c, c % 3 == 0 ? 3 : 0);
        }
        for (int g = 0; g < Pattern.GROUPS; ++g) {
            pattern.setGroup(g, 0, g == 3 ? 6 : g);
            if (g < 3) pattern.setSynth(g, g);
            pattern.setGroup(g, 2, 3);
            for (int bus = 0; bus < MixEffects.BUSSES; ++bus) pattern.setSend(g, bus, 48 + 4 * g);
            int[] path = new int[Pattern.POINTS];
            long[] times = new long[path.length];
            for (int i = 0; i < path.length; ++i) {
                path[i] = (i * (2 * g + 1) + 16 * g) % Pattern.CELLS;
                times[i] = i * 80L;
            }
            for (int plane = 0; plane < Pattern.PLANES; ++plane) {
                pattern.record(plane, g, path, times, path.length, path.length * 80L);
                pattern.setStraight(plane, g, true);
            }
        }
        pattern.setEffect(MixEffects.BUS_CIRCUIT, MixEffects.FOLD);
        pattern.setEffect(MixEffects.BUS_DRIVE, 81);
        pattern.setEffect(MixEffects.REVERB_TYPE, 0);
        pattern.setEffect(MixEffects.DUCK_KEY, 1);
        pattern.setEffect(MixEffects.DUCK_THRESHOLD, -45);
        return pattern;
    }

    private static Wav wave(int rate, int hz) throws IOException {
        int frames = rate / (hz == 2000 ? 8 : 2);
        ByteBuffer file = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN);
        file.putInt(0x46464952).putInt(36 + frames * 2).putInt(0x45564157).putInt(0x20746d66);
        file.putInt(16).putShort((short) 1).putShort((short) 1).putInt(rate).putInt(rate * 2)
            .putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(frames * 2);
        for (int i = 0; i < frames; ++i) {
            double decay = 1.0 - i / (double) frames;
            double phase = 2 * Math.PI * hz * (i + 1) / rate;
            file.putShort((short) (15000 * decay * (Math.sin(phase) + .3 * Math.sin(phase * 2))));
        }
        return Wav.read(new ByteArrayInputStream(file.array()), rate);
    }

    private final class Grid extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean deck;
        Grid(boolean deck) { super(PerformanceActivity.this); this.deck = deck; }
        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(0xff131614);
            paint.setTypeface(Typeface.MONOSPACE);
            paint.setTextSize(21);
            paint.setColor(0xffd8f1a6);
            AudioTiming.Snapshot t = audio == null ? null : audio.timing;
            String headline = t == null ? "Waiting for route" : t.route + " · " + t.rate + " Hz · buffer " + t.bufferFrames
                + " · XRUN " + t.underruns;
            canvas.drawText(headline, 24, 40, paint);
            float dx = (getWidth() - 48) / 16f, dy = Math.max(2, (getHeight() - 70) / 16f);
            int paths = (int) display[1];
            int step = (int) display[0];
            for (int cell = 0; cell < Pattern.CELLS; ++cell) {
                int g = (cell & 3);
                int moving = (paths >>> (g * 8)) & 255;
                paint.setColor(cell == moving || (deck && (cell & 15) < ((step + cell / 16) & 15))
                    ? BRIGHT[g] : 0xff2b352c);
                float x = 24 + (cell % 16) * dx, y = 56 + (cell / 16) * dy;
                canvas.drawRect(x, y, x + dx - 2, y + dy - 2, paint);
            }
        }
    }
}
