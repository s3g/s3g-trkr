package com.s3g.trkr;

import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Debug;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;

final class TrkrAudio {
    static final String TAG = "TRKR-audio";
    static final int BLOCK = 192;
    private static final int HISTORY = 64;
    private static final int AUDIOHUB_RATE = 96_000, AUDIOHUB_FRAMES = 1920, AUDIOHUB_STARTUP = 2880;
    private static final int AUDIOHUB_STEREO_STARTUP = 576;
    private static final AudioAttributes PLAYBACK_ATTRIBUTES = new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    static final int MIN_HIGH_PASS_HZ = 20, MAX_HIGH_PASS_HZ = 250;
    static final int MIN_OUTPUT_DB = -18, MAX_OUTPUT_DB = 18;

    enum Output {
        DEVICE("Device", 0), HEADPHONES("Headphones", 0), LINE("Line Out", 12),
        AUDIOHUB("Audiohub", 12), USB("USB Audio", 0);

        final String label;
        final int defaultDb;
        Output(String label, int defaultDb) { this.label = label; this.defaultDb = defaultDb; }
    }
    static { System.loadLibrary("trkr"); }

    private static native long create(int rate);
    private static native void destroy(long handle);
    private static native void reopen(long handle, int rate);
    private static native void configure(long handle, int[] settings);
    private static native void configureMixer(long handle, int[] settings);
    private static native void setMixer(long handle, int muted, int soloed);
    private static native void setOutputGain(long handle, float gain, float trim);
    private static native void setOutputHighPass(long handle, int hz);
    private static native void checkOutput(long handle, int channels);
    private static native void setPatternWarp(long handle, int group, int[] offsets);
    private static native void setWarpBypass(long handle, int mask);
    static final int DEFAULT_TRANSIENT_SENSITIVITY = 50;
    private static final int NO_SAMPLE_ANALYSIS = -1;
    private static native long prepareSample(int rate, short[] pcm, int sourceRate, int sourceFrames, int[] cuts, int[] fileCuts,
                                             int transientSensitivity);
    static native int[] preparedTransientCuts(long sample);
    static native int[] detectSlices(int rate, short[] pcm, int sensitivity);
    static native boolean usesFluCoMa();
    private static native void setSlicePreview(long handle, int group, int start, int end);
    private static native long swapWavPreview(long handle, long sample);
    private static native long takeFinishedWavPreview(long handle);
    private static native void setPresetPreview(long handle, int[] request);
    private static native long swapSample(long handle, int group, long sample);
    private static native void freeSample(long sample);
    private static native long prepareWorkingLoad(int[] settings, int[][] warps, long[] samples,
                                                 int replacements, int mixer, int bypass, boolean restartPaths);
    private static native long queueWorkingLoad(long engine, long load);
    private static native long takeWorkingLoad(long engine);
    private static native void freeWorkingLoad(long load);
    static native long prepareSong(int[][] patterns, int[] rows, int[][] warps, int[] kits,
                                   long[] samples, int token, boolean loop, int rate);
    private static native long setSong(long handle, long song);
    private static native void configureSongLoop(long handle, boolean loop);
    private static native void freeSong(long song);
    static void discardSample(long sample) { freeSample(sample); }
    static long preparePlaybackSample(Wav wav, int[] cuts) {
        return preparePlaybackSample(wav, cuts, cuts);
    }

    static long preparePlaybackSample(Wav wav, int[] cuts, int[] fileCuts) {
        return preparePlaybackSample(wav, cuts, fileCuts, DEFAULT_TRANSIENT_SENSITIVITY);
    }

    static long preparePlaybackSample(Wav wav, int[] cuts, int[] fileCuts, int transientSensitivity) {
        return prepareSample(wav.rate, wav.stereo, wav.sourceRate, wav.sourceFrames, cuts, fileCuts, transientSensitivity);
    }
    static long prepareWavPreview(Wav wav) {
        return preparePlaybackSample(wav, null, null, NO_SAMPLE_ANALYSIS);
    }
    static final int KIT_AUDITION_MS = 2950;

    // Render a short phrase on a temporary engine. It takes ownership of the supplied samples.
    static long renderKitAudition(Pattern kit, long[] samples, int rate) {
        long engine = 0;
        try {
            engine = create(rate);
            if (engine == 0) return 0;
            Pattern preview = new Pattern();
            preview.copyKit(kit);
            preview.setTempo(112);
            preview.setMutes(0);
            int[] hits = {0x1111, 0x1010, 0x5555, 0x4404};
            int[] notes = {48, 55, 60, 63};
            for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                swapSample(engine, lane, samples[lane]);
                samples[lane] = 0;
                preview.setGroup(lane, 2, 1);
                preview.setRate(0, lane, 1);
                preview.setQuantize(0, lane, 3);
                preview.set(1, lane, lane < 2 ? 108 : 92);
                preview.set(2, lane, 100);
                int[] path = new int[Pattern.COLS];
                long[] ticks = new long[path.length];
                for (int i = 0; i < path.length; ++i) {
                    path[i] = lane * Pattern.COLS + i;
                    ticks[i] = i;
                    preview.setGate(path[i], (hits[lane] & (1 << i)) != 0);
                    preview.set(0, path[i], notes[lane] + (i >= 8 && lane == 3 ? 2 : 0));
                }
                preview.record(0, lane, path, ticks, path.length, path.length);
            }
            configure(engine, preview.values);
            int frames = KIT_AUDITION_MS * rate / 1000;
            int phraseFrames = 240 * rate / 112;
            short[] result = new short[frames * 2], block = new short[BLOCK * 2];
            long[] display = new long[Pattern.DISPLAY_WORDS];
            int[] midi = new int[1 + 4 * 64];
            boolean audible = false;
            for (int start = 0; start < frames; start += BLOCK) {
                int count = Math.min(BLOCK, frames - start);
                render(engine, block, start + BLOCK <= phraseFrames, 0, false, 0, 0, display, midi, null, 0, false);
                int fadeFrames = rate / 60;
                for (int i = 0; i < count; ++i) {
                    int gain = Math.min(fadeFrames, frames - (start + i) - 1);
                    for (int ch = 0; ch < 2; ++ch) {
                        int value = block[i * 2 + ch] * gain / fadeFrames;
                        result[(start + i) * 2 + ch] = (short) value;
                        audible |= value != 0;
                    }
                }
            }
            return audible ? prepareSample(rate, result, rate, frames, null, null, NO_SAMPLE_ANALYSIS) : 0;
        } finally {
            if (engine != 0) destroy(engine);
            for (int i = 0; i < samples.length; ++i) {
                if (samples[i] != 0) freeSample(samples[i]);
                samples[i] = 0;
            }
        }
    }

    private static native void render(long handle, short[] pcm, boolean playing,
                                      int pads, boolean rewind, int preview, int queue, long[] display, int[] midi, long[] meters, long mix, boolean rackMicrotime);
    private static native void renderGlobal(long mix, long[] handles, int[] commands, int count, long[][] displays,
            int[][] events, long[] meters, int metered, int[] settings, boolean rackMicrotime);
    private static native long createBankMix();
    private static native void freeBankMix(long mix);
    private static native long finishBankMix(long master, long mix, short[] pcm, short[] capture);
    private static native void setBankControls(long handle, int channel, int[] numbers, boolean highResolution, boolean glide, int lanes, int bankLevel, boolean synthBank);
    private static native void setGridHold(long handle, int lane, int sheet, int first, int last, int direction, int timing);
    private static native void setBankTempo(long handle, int bpm);

    private final Thread worker;
    private final AudioManager manager;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final XrunLog xrunLog = new XrunLog(ui);

    void noteNavigation(int page, int surface, String action) {
        XrunLog.Navigation last = xrunLog.navigation;
        if (action != null || page != last.page || surface != last.surface)
            xrunLog.navigation = new XrunLog.Navigation(page, surface, action == null ? "Page change" : action);
    }
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] changed) { refreshAudiohub(); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] changed) {
            for (AudioDeviceInfo device : changed) if (usesJack(device)) lineOut = false;
            refreshAudiohub();
        }
    };
    private volatile AudioDeviceInfo audiohub, routed;
    private volatile AudioTrack currentTrack;
    private volatile boolean lineOut, fastUsb = true;
    private volatile boolean audiohubFallback;
    private volatile int confirmedRate = Wav.PLAYBACK_RATE;
    private volatile int[] outputHighPass = new int[Output.values().length];
    volatile SceneDuck sceneDuck = new SceneDuck();
    private volatile int masterDb;
    private volatile int[] outputDb = Arrays.stream(Output.values()).mapToInt(profile -> profile.defaultDb).toArray();
    private final int systemBurst, probeBufferFrames;
    private final AtomicInteger checkChannels = new AtomicInteger();
    private final AtomicReference<ResampleTake> resample = new AtomicReference<>();
    static final int BANK_COUNT = 8;
    static final int ALL_LANES = (1 << Pattern.GROUPS) - 1;
    private final AtomicReferenceArray<Bank> banks = new AtomicReferenceArray<>(BANK_COUNT);
    private volatile int selectedBank, songBank = -1, tempo;
    final MidiOut midi = new MidiOut();

    private static final class PatternWarps {
        final int[][] offsets;
        final int bypass;
        PatternWarps(int[][] offsets, int bypass) {
            this.offsets = offsets;
            this.bypass = bypass;
        }
    }
    private static final class Working {
        final int id, mixer;
        final int[] settings, mixSettings;
        final boolean microtime;
        PatternWarps warps;

        Working(int id, int mixer, int[] settings, int[] mixSettings, PatternWarps warps) {
            this.id = id;
            this.mixer = mixer;
            this.settings = settings;
            microtime = Pattern.hasMicrotime(settings);
            this.mixSettings = mixSettings;
            this.warps = warps;
        }
    }

    private static final class WorkingChange {
        final long handle;
        final Working state;
        final boolean restartPaths;
        final Runnable reached;
        long retired, heardFrame;

        WorkingChange(long handle, Working state, boolean restartPaths, Runnable reached) {
            this.handle = handle;
            this.state = state;
            this.restartPaths = restartPaths;
            this.reached = reached;
        }
    }

    private static final WorkingChange CANCEL_LOAD = new WorkingChange(0, null, false, null);
    private volatile boolean active, closed;
    volatile boolean playing;
    volatile int rate, bufferFrames, underruns, p99Micros, deadlineMisses;
    volatile AudioTiming.Snapshot timing;
    volatile boolean fast;
    volatile String error = "";

    private static final int METER_MODE_MASK = 3, HEAD_METERS = 1, MIX_METERS = 2;
    private volatile int meterGeneration;
    private final MixMeterFeed mixMeterFeed = new MixMeterFeed(BLOCK, 2 * HISTORY);
    static final class BankControls {
        final int channel, lanes, level;
        final int[] numbers;
        final boolean highResolution, glide, running, synthBank;

        BankControls(int channel, int[] numbers, boolean highResolution, boolean glide, int lanes, boolean running, int level, boolean synthBank) {
            this.synthBank = synthBank;
            this.channel = channel;
            this.numbers = numbers.clone();
            this.highResolution = highResolution;
            this.glide = glide;
            this.lanes = lanes;
            this.running = running;
            this.level = level;
        }
    }

    // Immutable UI gesture. Only the audio worker calls into the bank's Engine.
    static final class GridHold {
        final int lane, sheet, first, last, direction, timing;
        GridHold(int lane, int sheet, int first, int last, int direction, int timing) {
            this.lane=lane; this.sheet=sheet; this.first=first; this.last=last;
            this.direction=direction; this.timing=timing;
        }
    }
    private static final GridHold RELEASED = new GridHold(-1,-1,0,0,1,0);
    void holdGrid(int bank, GridHold hold) {
        Bank b = banks.get(bank);
        if (b != null) b.gridHold = hold == null ? RELEASED : hold;
    }

    private final class Bank {
        volatile GridHold gridHold = RELEASED;
        GridHold appliedHold;
        final long handle;
        final int index;
        final long[][] history = new long[HISTORY][Pattern.DISPLAY_WORDS];
        final long[] published = new long[Pattern.DISPLAY_WORDS];
        final long[] publishedMeters = new long[HeadMeters.WORDS];
        final int[] events = new int[1 + 4 * 64];
        int eventCursor, meterGeneration, firstMeterBlock;
        volatile int revision, audiblePeaks;
        final AtomicInteger pads = new AtomicInteger(), preview = new AtomicInteger();
        final AtomicBoolean rewind = new AtomicBoolean();
        final AtomicReference<int[]> slicePreview = new AtomicReference<>(), presetPreview = new AtomicReference<>();
        final AtomicLong wavPreviewIncoming = new AtomicLong(), wavPreviewRetired = new AtomicLong();
        final AtomicLong songIncoming = new AtomicLong(), songRetired = new AtomicLong();
        final AtomicInteger songQueue = new AtomicInteger(), songLoop = new AtomicInteger();
        boolean renderingSong, wavPreviewActive;
        final AtomicLongArray incoming = new AtomicLongArray(Pattern.GROUPS);
        final AtomicLongArray retired = new AtomicLongArray(Pattern.GROUPS);
        final AtomicReference<WorkingChange> workingIncoming = new AtomicReference<>();
        volatile Working working;
        Working engineWorking;
        WorkingChange engineQueued, waitingForOutput;
        int workingId, streamId = -1, appliedMixer = -1, appliedBypass = -1, appliedTempo = -1;
        int[] applied, appliedMix;
        final int[][] appliedWarps = new int[Pattern.GROUPS + 1][];
        volatile BankControls controls;
        BankControls appliedControls;

        Bank(int index, Pattern pattern, BankControls controls) {
            this.index = index;
            working = new Working(0, mixer(pattern), pattern.values.clone(), null,
                new PatternWarps(new int[Pattern.GROUPS + 1][0], 0));
            this.controls = controls;
            handle = create(sampleRate());
        }

        void prepare(int stream, AudioTiming profile) {
            if (streamId != stream) {
                reopen(handle, rate);
                streamId = stream;
                applied = appliedMix = null;
                Arrays.fill(appliedWarps, null);
                appliedMixer = appliedBypass = appliedTempo = -1;
                appliedControls = null;
                appliedHold = null;
            }
            BankControls control = controls;
            if (appliedControls != control) {
                setBankControls(handle, control.channel, control.numbers, control.highResolution, control.glide,
                    control.lanes, control.level, control.synthBank);
                appliedControls = control;
            }
            prepareCommands();
            Working edit = working;
            if (engineWorking == null || engineWorking.id == edit.id) engineWorking = edit;
            int mixer = engineWorking.mixer;
            if (appliedMixer != mixer) {
                setMixer(handle, mixer & ALL_LANES, mixer >>> Pattern.GROUPS);
                appliedMixer = mixer;
            }
            if (!renderingSong) {
                int[] settings = engineWorking.settings;
                if (settings != applied) {
                    long start = System.nanoTime();
                    configure(handle, settings);
                    profile.settings(false, System.nanoTime() - start);
                    applied = settings;
                    appliedMix = null;
                    appliedTempo = -1;
                }
                int[] liveMix = engineWorking.mixSettings;
                if (liveMix != null && liveMix != appliedMix) {
                    long start = System.nanoTime();
                    configureMixer(handle, liveMix);
                    profile.settings(true, System.nanoTime() - start);
                    appliedMix = liveMix;
                }
                int currentTempo = tempo;
                if (currentTempo != appliedTempo) {
                    setBankTempo(handle, currentTempo);
                    appliedTempo = currentTempo;
                }
            }
            GridHold hold = gridHold;
            if (hold != appliedHold) {
                setGridHold(handle, hold.lane, hold.sheet, hold.first, hold.last, hold.direction, hold.timing);
                appliedHold = hold;
            }
            PatternWarps warps = engineWorking.warps;
            for (int i = 0; i < warps.offsets.length; ++i) {
                if (warps.offsets[i] == appliedWarps[i]) continue;
                setPatternWarp(handle, i - 1, warps.offsets[i]);
                appliedWarps[i] = warps.offsets[i];
            }
            if (warps.bypass != appliedBypass) {
                setWarpBypass(handle, warps.bypass);
                appliedBypass = warps.bypass;
            }
        }

        private void prepareCommands() {
            WorkingChange incomingLoad = workingIncoming.getAndSet(null);
            if (incomingLoad != null) {
                long replaced = queueWorkingLoad(handle, incomingLoad.handle);
                if (replaced != 0) ui.post(() -> freeWorkingLoad(replaced));
                engineQueued = incomingLoad == CANCEL_LOAD ? null : incomingLoad;
            }
            long song = songRetired.get() == 0 ? songIncoming.getAndSet(0) : 0;
            if (song != 0) {
                renderingSong = song != -1;
                songRetired.set(setSong(handle, renderingSong ? song : 0));
                applied = null;
            }
            if (renderingSong && songIncoming.get() == 0) {
                int loop = songLoop.getAndSet(0);
                if (loop != 0) configureSongLoop(handle, loop > 0);
            }
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if (retired.get(g) != 0 || incoming.get(g) == 0) continue;
                long sample = incoming.getAndSet(g, 0);
                if (sample != 0) retired.set(g, swapSample(handle, g, sample == -1 ? 0 : sample));
            }
            if (wavPreviewRetired.get() == 0 && (wavPreviewActive || wavPreviewIncoming.get() != 0)) {
                long sample = wavPreviewIncoming.getAndSet(0);
                if (sample != 0 && sample != -1) {
                    wavPreviewRetired.set(swapWavPreview(handle, sample));
                    wavPreviewActive = true;
                } else {
                    if (sample == -1 && wavPreviewActive) setSlicePreview(handle, -1, 0, 0);
                    long finished = takeFinishedWavPreview(handle);
                    if (finished != 0) {
                        wavPreviewRetired.set(finished);
                        wavPreviewActive = false;
                    }
                }
            }
            int[] region = slicePreview.getAndSet(null);
            if (region != null) setSlicePreview(handle, region[0], region[1], region[2]);
            int[] preset = presetPreview.getAndSet(null);
            if (preset != null) setPresetPreview(handle, preset);
        }

        void acknowledgeLoad(int blocks) {
            if (engineQueued == null) return;
            long completedLoad = takeWorkingLoad(handle);
            if (completedLoad == 0) return;
            presentLoad();
            WorkingChange finished = engineQueued;
            engineQueued = null;
            if (finished.restartPaths) finished.state.settings[0] = engineWorking.settings[0];
            else {
                Pattern.keepSequence(engineWorking.settings, finished.state.settings);
                finished.state.warps = engineWorking.warps;
            }
            engineWorking = finished.state;
            applied = engineWorking.settings;
            appliedMix = null;
            appliedMixer = engineWorking.mixer;
            System.arraycopy(engineWorking.warps.offsets, 0, appliedWarps, 0, appliedWarps.length);
            appliedBypass = engineWorking.warps.bypass;
            appliedTempo = -1;
            finished.retired = completedLoad;
            finished.heardFrame = ((long) blocks + 1) * BLOCK;
            waitingForOutput = finished;
        }

        void presentLoad() {
            WorkingChange finished = waitingForOutput;
            if (finished == null) return;
            waitingForOutput = null;
            ui.post(() -> {
                freeWorkingLoad(finished.retired);
                if (closed) return;
                working = finished.state;
                finished.reached.run();
            });
        }

        void reclaim() {
            releaseSong(songRetired.getAndSet(0));
            freeSample(wavPreviewRetired.getAndSet(0));
            for (int g = 0; g < Pattern.GROUPS; ++g) freeSample(retired.getAndSet(g, 0));
        }

        void close() {
            releaseSong(songIncoming.getAndSet(0));
            releaseWorking(workingIncoming.getAndSet(null));
            presentLoad();
            reclaim();
            discardPendingSample(wavPreviewIncoming.getAndSet(0));
            for (int g = 0; g < Pattern.GROUPS; ++g) discardPendingSample(incoming.getAndSet(g, 0));
            destroy(handle);
        }

        void publish(int slot, long[] meters, int generation) {
            ++revision;
            System.arraycopy(history[slot], 0, published, 0, published.length);
            audiblePeaks = (int) history[slot][Pattern.DISPLAY_BANK_PEAK];
            meterGeneration = generation;
            if (meters != null) System.arraycopy(meters, 0, publishedMeters, 0, publishedMeters.length);
            ++revision;
        }
    }

    float bankMeter(int index, int channel) {
        Bank bank = banks.get(index);
        return bank == null ? 0 : ((bank.audiblePeaks >>> (channel * 16)) & 0xffff) / 32767f;
    }

    private static final class SceneChange {
        final WorkingChange[] loads = new WorkingChange[BANK_COUNT];
        final BankControls[] controls;
        final SceneDuck duck;
        final int tempo;
        final long due;
        final java.util.function.LongConsumer started, reached;
        final boolean rest, stop;
        long startedAt;

        SceneChange(BankControls[] controls, SceneDuck duck, int tempo, long due,
                    java.util.function.LongConsumer started, java.util.function.LongConsumer reached, boolean rest, boolean stop) {
            this.duck = duck;
            this.controls = controls == null ? null : controls.clone();
            this.tempo = tempo;
            this.due = due;
            this.started = started;
            this.reached = reached;
            this.rest = rest;
            this.stop = stop;
        }

        void discard() {
            for (WorkingChange load : loads) releaseWorking(load);
        }
    }

    private final AtomicReference<SceneChange> sceneIncoming = new AtomicReference<>();
    private int streamId;
    static final long CHAIN_BEAT = 1_000_000_000L;
    private volatile long chainClock;
    private volatile boolean chainRest;

    long chainClock() { return chainClock; }
    int currentTempo() { return tempo; }
    private final Bank[] blockBanks = new Bank[BANK_COUNT];

    TrkrAudio(AudioManager manager, Pattern initial) { this(manager, initial, 0); }

    TrkrAudio(AudioManager manager, Pattern initial, int probeBufferFrames) {
        this.manager = manager;
        this.probeBufferFrames = probeBufferFrames;
        systemBurst = outputBurst(manager);
        tempo = initial.tempo();
        banks.set(0, new Bank(0, initial, new BankControls(-1, new int[Pattern.GROUPS], false, false, ALL_LANES, true, 100, false)));
        worker = new Thread(this::run, "trkr-output");
        worker.start();
    }

    static int limitOutputDb(int db) { return Math.max(MIN_OUTPUT_DB, Math.min(MAX_OUTPUT_DB, db)); }

    void setOutputDb(Output profile, int db) {
        int[] gains = outputDb.clone();
        gains[profile.ordinal()] = limitOutputDb(db);
        outputDb = gains;
    }

    int masterDb() { return masterDb; }
    void setMasterDb(int db) { masterDb = limitOutputDb(db); }

    int outputDb(Output profile) { return outputDb[profile.ordinal()]; }

    void setOutputHighPass(Output profile, int hz) {
        int[] cutoffs = outputHighPass.clone();
        cutoffs[profile.ordinal()] = hz <= 0 ? 0 : Math.max(MIN_HIGH_PASS_HZ, Math.min(MAX_HIGH_PASS_HZ, hz));
        outputHighPass = cutoffs;
    }

    int outputHighPass(Output profile) { return outputHighPass[profile.ordinal()]; }
    boolean analogJack() { return usesJack(routed); }
    boolean lineOut() { return lineOut; }
    void setLineOut(boolean enabled) { lineOut = enabled && analogJack(); }
    boolean fastUsb() { return fastUsb; }
    void setFastUsb(boolean enabled) {
        if (fastUsb == enabled) return;
        fastUsb = enabled;
        Log.i(TAG, "Audiohub rate preference: " + (enabled ? "96 kHz preferred" : "48 kHz stereo"));
    }
    boolean audiohubFallback() { return fastUsb && audiohubFallback; }
    boolean streamLive() { return active && currentTrack != null; }
    int sampleRate() { return confirmedRate; }
    void checkOutput(int channels) { checkChannels.set(channels); }

    Output outputProfile() {
        AudioDeviceInfo device = routed;
        if (device == null) return Output.DEVICE;
        if (usesJack(device)) return lineOut ? Output.LINE : Output.HEADPHONES;
        int type = device.getType();
        if (type == AudioDeviceInfo.TYPE_LINE_ANALOG || type == AudioDeviceInfo.TYPE_AUX_LINE) return Output.LINE;
        if (isUsb(type)) return isAudiohub(device) ? Output.AUDIOHUB : Output.USB;
        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            return Output.HEADPHONES;
        return Output.DEVICE;
    }

    private static boolean usesJack(AudioDeviceInfo device) {
        if (device == null) return false;
        int type = device.getType();
        return type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET;
    }

    private static boolean isUsb(int type) {
        return type == AudioDeviceInfo.TYPE_USB_DEVICE || type == AudioDeviceInfo.TYPE_USB_HEADSET;
    }

    private static boolean isAudiohub(AudioDeviceInfo device) {
        return isUsb(device.getType()) && device.getProductName().toString().contains("Audiohub 2x4");
    }

    private void refreshAudiohub() {
        AudioDeviceInfo found = null;
        for (AudioDeviceInfo device : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (isAudiohub(device) && Arrays.stream(device.getSampleRates()).anyMatch(rate -> rate == AUDIOHUB_RATE)
                    && Arrays.stream(device.getChannelCounts()).anyMatch(count -> count == 4)) {
                found = device;
                break;
            }
        }
        AudioDeviceInfo previous = audiohub;
        if (found == null || previous == null || found.getId() != previous.getId()) audiohub = found;
    }

    private AudioDeviceInfo requestedAudiohub() { return fastUsb ? audiohub : null; }

    private void updateRoute(AudioTrack track) {
        AudioDeviceInfo next = track.getRoutedDevice();
        if (currentTrack != track) return;
        AudioDeviceInfo previous = routed;
        int channels = track.getChannelCount();
        AudioDeviceInfo request = requestedAudiohub();
        boolean confirmed = next != null && (channels != 4 || request != null && next.getId() == request.getId());
        boolean changedRate = confirmed && confirmedRate != track.getSampleRate();
        if (changedRate) confirmedRate = track.getSampleRate();
        boolean changedRoute = previous != next && (previous == null || next == null || previous.getId() != next.getId());
        if (changedRoute) {
            if (usesJack(previous)) lineOut = false;
            routed = next;
        }
        if (next != null && (changedRoute || changedRate))
            Log.i(TAG, "Route " + next.getProductName() + " type=" + next.getType()
                + " rate=" + track.getSampleRate() + " channels=" + channels
                + " fast=" + fast);
    }

    private static int outputBurst(AudioManager manager) {
        try {
            int frames = Integer.parseInt(manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER));
            if (frames > 0 && frames <= 2048) return frames;
        } catch (NumberFormatException ignored) {}
        return BLOCK;
    }

    private static int mixer(Pattern pattern) {
        return (pattern.soloedGroups() << Pattern.GROUPS) | pattern.mutedGroups();
    }

    void openBank(int index, Pattern pattern, BankControls controls) {
        if (closed) return;
        Bank bank = banks.get(index);
        if (bank == null) banks.set(index, new Bank(index, pattern, controls));
        else bank.controls = controls;
    }

    void selectBank(int index) {
        if (index != selectedBank) holdGrid(selectedBank, null);
        selectedBank = index;
    }


    private Bank selected() { return banks.get(selectedBank); }

    void setTempo(int bpm) { tempo = bpm; }

    void controlBank(int index, BankControls controls) {
        Bank bank = banks.get(index);
        if (bank != null) bank.controls = controls;
    }

    void change(Pattern pattern) {
        tempo = pattern.tempo();
        Bank bank = selected();
        Working previous = bank.working;
        bank.working = new Working(previous.id, mixer(pattern), pattern.values.clone(), null, previous.warps);
    }

    void changeMix(Pattern pattern) {
        Bank bank = selected();
        Working previous = bank.working;
        bank.working = new Working(previous.id, mixer(pattern), previous.settings, pattern.mixerSnapshot(), previous.warps);
    }

    void changeMixer(Pattern pattern) {
        Bank bank = selected();
        Working previous = bank.working;
        bank.working = new Working(previous.id, mixer(pattern), previous.settings, previous.mixSettings, previous.warps);
    }

    void changePatternWarps(int[][] offsets, int bypass) { changeBankWarps(selectedBank, offsets, bypass); }

    void changeBankWarps(int index, int[][] offsets, int bypass) {
        Bank bank = banks.get(index);
        if (bank == null) return;
        Working previous = bank.working;
        bank.working = new Working(previous.id, previous.mixer, previous.settings, previous.mixSettings, new PatternWarps(offsets, bypass));
    }

    boolean queueLoad(Pattern pattern, int[][] offsets, long[] samples, int replacements, boolean restartPaths, Runnable reached) {
        if (closed) return false;
        Bank bank = selected();
        Working next = new Working(++bank.workingId, mixer(pattern), pattern.values.clone(), null,
            new PatternWarps(offsets, pattern.warpBypass));
        long handle = prepareWorkingLoad(next.settings, offsets, samples, replacements, next.mixer,
            pattern.warpBypass, restartPaths);
        if (handle == 0) return false;
        releaseWorking(bank.workingIncoming.getAndSet(new WorkingChange(handle, next, restartPaths, reached)));
        return true;
    }

    boolean queueScene(Pattern[] patterns, int[][][] offsets, long[][] samples, BankControls[] controls, SceneDuck duck,
                       int bpm, long due, java.util.function.LongConsumer started, java.util.function.LongConsumer reached) {
        if (closed) return false;
        SceneChange scene = new SceneChange(controls, duck, bpm, due, started, reached, false, false);
        int[] outstanding = {0};
        for (int i = 0; i < BANK_COUNT; ++i) {
            Pattern pattern = patterns[i];
            if (pattern == null && banks.get(i) == null) continue;
            if (pattern == null) pattern = new Pattern();
            Bank bank = banks.get(i);
            Working next = new Working(bank == null ? 1 : ++bank.workingId, mixer(pattern), pattern.values.clone(), null,
                new PatternWarps(offsets[i], pattern.warpBypass));
            long handle = prepareWorkingLoad(next.settings, offsets[i], samples[i], ALL_LANES, next.mixer,
                pattern.warpBypass, true);
            if (handle == 0) {
                scene.discard();
                return false;
            }
            Arrays.fill(samples[i], 0);
            ++outstanding[0];
            scene.loads[i] = new WorkingChange(handle, next, true, () -> {
                if (--outstanding[0] == 0) scene.reached.accept(scene.startedAt);
            });
        }
        for (int i = 0; i < BANK_COUNT; ++i) {
            if (scene.loads[i] == null || banks.get(i) != null) continue;
            Bank bank = new Bank(i, patterns[i], new BankControls(-1, new int[Pattern.GROUPS], false, false, 0, false, 0, false));
            bank.workingId = 1;
            banks.set(i, bank);
        }
        replaceQueuedScene(scene);
        return true;
    }

    void queueChainRest(long due, java.util.function.LongConsumer reached) {
        replaceQueuedScene(new SceneChange(null, null, tempo, due, reached, null, true, false));
    }

    void queueChainStop(long due, java.util.function.LongConsumer reached) {
        replaceQueuedScene(new SceneChange(null, null, tempo, due, reached, null, false, true));
    }

    void queueChainRestart(long due, java.util.function.LongConsumer reached) {
        replaceQueuedScene(new SceneChange(null, null, tempo, due, reached, null, false, false));
    }

    void muteForChainLoad() { chainRest = true; }

    void cancelChainTransition(boolean leaveRest) {
        replaceQueuedScene(null);
        if (leaveRest) chainRest = false;
    }

    private void replaceQueuedScene(SceneChange scene) {
        SceneChange old = sceneIncoming.getAndSet(scene);
        if (old != null) old.discard();
    }

    private void applySceneAtBlock() {
        SceneChange scene = sceneIncoming.get();
        if (scene == null || scene.due > 0 && (!playing || chainClock < scene.due)
                || !sceneIncoming.compareAndSet(scene, null)) return;
        scene.startedAt = chainClock;
        chainRest = scene.rest;
        if (scene.controls == null) {
            if (scene.stop) playing = false;
            else if (!scene.rest) for (int index = 0; index < BANK_COUNT; ++index) rewindBank(index);
            midi.silence();
            ui.post(() -> scene.started.accept(scene.startedAt));
            return;
        }
        sceneDuck = scene.duck;
        if (scene.started == null) tempo = scene.tempo;
        midi.silence();
        for (int i = 0; i < BANK_COUNT; ++i) {
            if (scene.loads[i] == null) continue;
            Bank bank = banks.get(i);
            bank.gridHold = RELEASED;
            bank.controls = scene.controls[i];
            bank.rewind.set(true);
            bank.pads.set(0);
            bank.preview.set(0);
            WorkingChange previous = bank.workingIncoming.getAndSet(scene.loads[i]);
            if (previous != null) ui.post(() -> releaseWorking(previous));
        }
        if (scene.started != null) ui.post(() -> scene.started.accept(scene.startedAt));
    }

    void cancelLoad() { releaseWorking(selected().workingIncoming.getAndSet(CANCEL_LOAD)); }

    private static void releaseWorking(WorkingChange load) {
        if (load != null && load.handle != 0) freeWorkingLoad(load.handle);
    }

    void playPad(int lane) { selected().pads.getAndUpdate(mask -> mask | (1 << lane)); }
    void startSong(long prepared, boolean loop) {
        songBank = selectedBank;
        Bank bank = selected();
        bank.songQueue.set(0);
        setSongLoop(loop);
        bank.rewind.set(false);
        releaseSong(bank.songIncoming.getAndSet(prepared));
        playing = true;
    }

    void setSongLoop(boolean loop) { selected().songLoop.set(loop ? 1 : -1); }
    void rewindSong() {
        selected().songQueue.set(0);
        rewind();
    }
    void queueSongRow(int row) { selected().songQueue.set(row + 1); }
    void leaveSong() {
        playing = false;
        int index = songBank;
        songBank = -1;
        if (index >= 0) {
            Bank bank = banks.get(index);
            bank.rewind.set(false);
            bank.songQueue.set(0);
            bank.songLoop.set(0);
            releaseSong(bank.songIncoming.getAndSet(-1));
        }
        midi.silence();
    }
    static void releaseSong(long song) { if (song != 0 && song != -1) freeSong(song); }
    void preview(int group, int cell) { selected().preview.set(1 + group * Pattern.CELLS + cell); }
    void previewSlice(int group, int start, int end) { selected().slicePreview.set(new int[]{group, start, end}); }
    void stopSlicePreview() { previewSlice(-1, 0, 0); }
    void previewWav(long sample) {
        Bank bank = selected();
        discardPendingSample(bank.wavPreviewIncoming.getAndSet(sample));
        if (closed) discardPendingSample(bank.wavPreviewIncoming.getAndSet(0));
    }
    void stopWavPreview() { previewWav(-1); }
    void previewPreset(int[] request) { selected().presetPreview.set(request); }
    void stopPresetPreview() { previewPreset(new int[0]); }
    void auditionEngine(int group) { selected().preview.set(1 + Pattern.GROUPS * Pattern.CELLS + group); }
    void rewind() { selected().rewind.set(true); midi.silence(); }

    void rewindBank(int index) {
        Bank bank = banks.get(index);
        if (bank != null) bank.rewind.set(true);
    }
    void rewindBanks() {
        for (int i = 0; i < BANK_COUNT; ++i) {
            Bank bank = banks.get(i);
            if (bank != null) bank.rewind.set(true);
        }
        midi.silence();
    }

    boolean beginResample(Consumer<ResampleTake> complete) {
        if (!active || currentTrack == null || closed) return false;
        boolean started = resample.compareAndSet(null, new ResampleTake(complete));
        LockSupport.unpark(worker);
        return started;
    }

    void stopResample() {
        ResampleTake take = resample.get();
        if (take != null) take.stopping = true;
        LockSupport.unpark(worker);
    }

    private void finishResample(ResampleTake take) {
        if (take != null && resample.compareAndSet(take, null)) ui.post(() -> take.complete.accept(take));
    }
    void setSample(int group, long sample) { setBankSample(selectedBank, group, sample); }

    void setBankSample(int index, int group, long sample) {
        Bank bank = banks.get(index);
        if (bank == null || closed) { discardPendingSample(sample); return; }
        discardPendingSample(bank.incoming.getAndSet(group, sample == 0 ? -1 : sample));
        if (closed) discardPendingSample(bank.incoming.getAndSet(group, 0));
    }
    private static void discardPendingSample(long sample) { if (sample != 0 && sample != -1) freeSample(sample); }
    void reclaimSamples() {
        for (int i = 0; i < BANK_COUNT; ++i) {
            Bank bank = banks.get(i);
            if (bank != null) bank.reclaim();
        }
    }
    void reclaimWavPreview() {
        Bank bank = selected();
        freeSample(bank.wavPreviewRetired.getAndSet(0));
    }
    void foreground(boolean enabled) {
        if (enabled) {
            refreshAudiohub();
            manager.registerAudioDeviceCallback(devices, ui);
        } else {
            manager.unregisterAudioDeviceCallback(devices);
            playing = false;
            checkChannels.set(0);
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = banks.get(i);
                if (bank == null) continue;
                bank.pads.set(0);
                bank.preview.set(0);
                bank.slicePreview.set(null);
                bank.presetPreview.set(null);
                bank.gridHold = RELEASED;
            }
            midi.silence();
        }
        active = enabled;
        LockSupport.unpark(worker);
    }
    void close() {
        closed = true;
        midi.close();
        LockSupport.unpark(worker);
    }

    void readDisplay(long[] target, long[] scratch) {
        Bank bank = selected();
        int version = bank.revision;
        if ((version & 1) != 0) return;
        System.arraycopy(bank.published, 0, scratch, 0, scratch.length);
        if (version == bank.revision) System.arraycopy(scratch, 0, target, 0, target.length);
    }

    void enableMeters(boolean visible, boolean master) {
        int mode = visible ? (master ? MIX_METERS : HEAD_METERS) : 0;
        int previous = meterGeneration;
        if ((previous & METER_MODE_MASK) != mode)
            meterGeneration = ((previous & ~METER_MODE_MASK) + METER_MODE_MASK + 1) | mode;
    }

    MixMeterFeed.Window readMixMeters() { return mixMeterFeed.poll(meterGeneration); }

    void readMeters(long[] target, long[] scratch) {
        Bank bank = selected();
        int version = bank.revision;
        if ((version & 1) != 0) return;
        boolean available = bank.meterGeneration == meterGeneration;
        if (available) System.arraycopy(bank.publishedMeters, 0, scratch, 0, scratch.length);
        if (version != bank.revision) return;
        if (available) System.arraycopy(scratch, 0, target, 0, target.length);
        else Arrays.fill(target, 0);
    }

    private void sendMidi(Bank[] current, long start, long referenceFrame, long referenceNs) {
        while (true) {
            Bank next = null;
            int offset = Integer.MAX_VALUE;
            for (Bank bank : current) {
                if (bank == null || bank.eventCursor == bank.events[0]) continue;
                int at = 1 + 4 * bank.eventCursor;
                if (bank.events[at] >= offset) continue;
                next = bank;
                offset = bank.events[at];
            }
            if (next == null) return;
            int at = 1 + 4 * next.eventCursor++;
            long time = referenceNs + (start + offset - referenceFrame) * 1_000_000_000L / rate;
            midi.submit(next.index, time, next.events[at + 1], next.events[at + 2], next.events[at + 3]);
        }
    }

    private void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        short[] pcm = new short[BLOCK * 2];
        short[] quad = new short[BLOCK * 4];
        long[][] meterHistory = new long[HISTORY][HeadMeters.WORDS];
        Bank master = banks.get(0);
        long bankMix = createBankMix();
        int failures = 0;
        try {
            while (!closed) {
                if (!active) {
                    finishResample(resample.get());
                    failures = 0;
                    LockSupport.park();
                    continue;
                }
                if (failures >= 3) {
                    LockSupport.parkNanos(1_000_000_000L);
                    failures = 0;
                    continue;
                }
                try {
                    output(master.handle, bankMix, pcm, quad, meterHistory);
                    failures = 0;
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    error = "AUDIO REOPENING";
                    Log.w(TAG, "Output stopped, retrying", failure);
                    ++failures;
                    LockSupport.parkNanos(140_000_000L);
                }
            }
        } finally {
            finishResample(resample.get());
            SceneChange scene = sceneIncoming.getAndSet(null);
            if (scene != null) scene.discard();
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = banks.get(i);
                if (bank != null) bank.close();
            }
            freeBankMix(bankMix);
            xrunLog.finish();
        }
    }

    private void output(long handle, long bankMix, short[] pcm, short[] quad, long[][] meterHistory) {
        AudioDeviceInfo request = requestedAudiohub();
        audiohubFallback = false;
        if (request != null) {
            AudioTrack track = openFastAudiohub(request, AUDIOHUB_FRAMES * 2);
            if (track == null) track = openFastAudiohub(request, AUDIOHUB_FRAMES);
            if (track != null) {
                try {
                    if (runTrack(handle, bankMix, track, pcm, quad, meterHistory, AUDIOHUB_STARTUP, request)) return;
                } catch (IllegalStateException failure) {
                    Log.w(TAG, "Audiohub stream stopped", failure);
                }
            }
            if (!active || closed || request != requestedAudiohub()) return;
            audiohubFallback = true;
            Log.i(TAG, "Audiohub fast output unavailable, using stereo");
        }
        int stereo = AudioFormat.CHANNEL_OUT_STEREO;
        int rate = Wav.PLAYBACK_RATE;
        int minimumBytes = AudioTrack.getMinBufferSize(rate, stereo, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = minimumBytes > 0 ? openTrack(rate, stereo, systemBurst * 6) : null;
        if (track == null) {
            rate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
            minimumBytes = AudioTrack.getMinBufferSize(rate, stereo, AudioFormat.ENCODING_PCM_16BIT);
            if (minimumBytes > 0 && rate != Wav.PLAYBACK_RATE) track = openTrack(rate, stereo, systemBurst * 6);
        }
        if (track == null) throw new IllegalStateException("No PCM16 stereo output");
        runTrack(handle, bankMix, track, pcm, pcm, meterHistory, minimumBytes / 4, request);
    }

    private static AudioTrack openFastAudiohub(AudioDeviceInfo request, int capacity) {
        AudioTrack track = openTrack(AUDIOHUB_RATE, AudioFormat.CHANNEL_OUT_QUAD, capacity);
        if (track == null) return null;
        if (track.setPreferredDevice(request) && track.getSampleRate() == AUDIOHUB_RATE
                && track.getChannelCount() == 4
                && track.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY) return track;
        track.release();
        return null;
    }

    private static AudioTrack openTrack(int rate, int channels, int capacity) {
        AudioTrack track;
        try {
            track = new AudioTrack.Builder()
                .setAudioAttributes(PLAYBACK_ATTRIBUTES)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                    .setChannelMask(channels).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(capacity * Integer.bitCount(channels) * Short.BYTES)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build();
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            return null;
        }
        if (track.getState() == AudioTrack.STATE_INITIALIZED) return track;
        track.release();
        return null;
    }

    private boolean runTrack(long handle, long bankMix, AudioTrack track, short[] pcm, short[] wire,
                             long[][] meterHistory, int minimumFrames, AudioDeviceInfo request) {
        android.media.AudioRouting.OnRoutingChangedListener listener = route -> updateRoute(track);
        try {
            currentTrack = track;
            track.addOnRoutingChangedListener(listener, ui);
            return stream(handle, bankMix, track, pcm, wire, meterHistory, minimumFrames, request);
        } finally {
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = banks.get(i);
                if (bank != null) bank.presentLoad();
            }
            currentTrack = null;
            finishResample(resample.get());
            track.removeOnRoutingChangedListener(listener);
            track.release();
            midi.silence();
        }
    }

    private boolean stream(long handle, long bankMix, AudioTrack track, short[] pcm, short[] wire,
                           long[][] meterHistory, int minimumFrames, AudioDeviceInfo request) {
        rate = track.getSampleRate();
        boolean quad = pcm != wire;
        int channels = track.getChannelCount();
        int stream = ++streamId;
        fast = track.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY;
        int capacity = track.getBufferCapacityInFrames();
        // The Thor speaker mixer repeatedly underruns at 768 frames and
        // settles at 960. A granted fast track can use the shorter queue.
        int requested = Math.min(capacity, quad ? AUDIOHUB_STARTUP
            : fast ? systemBurst * 2 : Math.min(minimumFrames, systemBurst * 5));
        if (!quad && probeBufferFrames > 0) requested = Math.min(capacity, probeBufferFrames);
        int otherRouteFrames = requested;
        int audiohubStereoFrames = Math.min(capacity, AUDIOHUB_STEREO_STARTUP);
        boolean tuneAudiohubStereo = !quad && fast && rate == Wav.PLAYBACK_RATE && probeBufferFrames == 0;
        boolean usingAudiohubBuffer = tuneAudiohubStereo && Build.VERSION.SDK_INT >= 33
            && manager.getAudioDevicesForAttributes(PLAYBACK_ATTRIBUTES).stream().anyMatch(TrkrAudio::isAudiohub);
        if (usingAudiohubBuffer) requested = audiohubStereoFrames;
        resize(track, requested);
        Arrays.fill(wire, (short) 0);
        int primed = 0;
        while (primed < bufferFrames && active && !closed) {
            int written = track.write(wire, 0, channels * Math.min(BLOCK, bufferFrames - primed),
                AudioTrack.WRITE_NON_BLOCKING);
            if (written < 0) throw new IllegalStateException("PCM prime error " + written);
            if (written == 0) break;
            primed += written / channels;
        }
        track.play();
        updateRoute(track);
        error = "";
        underruns = p99Micros = deadlineMisses = 0;
        mixMeterFeed.newStream();
        int blocks = 0, capturedGeneration = 0, firstMeterBlock = 0, previousFocus = -1;
        short[] capturePcm = new short[BLOCK * 2];
        int appliedOutputDb = Integer.MIN_VALUE, appliedMasterDb = Integer.MIN_VALUE, appliedHighPass = -1;
        AudioTiming profile = new AudioTiming(rate, BLOCK);
        timing = null;
        XrunLog.Window xrunWindow = new XrunLog.Window();
        int lastObservedUnderruns = 0;
        int lastTunedUnderruns = 0;
        long playbackEpoch = 0, previousHead = 0;
        AudioTimestamp stamp = new AudioTimestamp();
        boolean timed = false;
        Log.i(TAG, "Started rate=" + rate + " burstHint=" + systemBurst + " buffer="
            + bufferFrames + " capacity=" + capacity + " prime=" + primed + " fast=" + fast);
        boolean warming = quad;
        int writeMode = quad ? AudioTrack.WRITE_NON_BLOCKING : AudioTrack.WRITE_BLOCKING;
        long[] rackHandles = new long[BANK_COUNT];
        int[] rackCommands = new int[BANK_COUNT * 5];
        long[][] rackDisplays = new long[BANK_COUNT][];
        int[][] rackEvents = new int[BANK_COUNT][];
        boolean rackMicrotime = false;
        while (active && !closed && request == requestedAudiohub()) {
            long feedStart = System.nanoTime();
            applySceneAtBlock();
            int focus = selectedBank, arrangement = songBank;
            boolean running = playing;
            boolean playingBanks = running && !chainRest;
            boolean nextRackMicrotime = false;
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = banks.get(i);
                blockBanks[i] = bank;
                if (bank != null) {
                    bank.prepare(stream, profile);
                    if (arrangement < 0 && bank.controls.running && bank.engineWorking != null)
                        nextRackMicrotime |= bank.engineWorking.microtime || (bank.appliedHold.sheet == Pattern.MICROTIME && bank.appliedHold.timing != 0);
                }
            }
            rackMicrotime = running && arrangement < 0 && (rackMicrotime || nextRackMicrotime);
            Output routeProfile = outputProfile();
            int db = outputDb(routeProfile);
            int mixDb = masterDb;
            if (db != appliedOutputDb || mixDb != appliedMasterDb) {
                setOutputGain(handle, (float) Math.pow(10, mixDb / 20.0), (float) Math.pow(10, db / 20.0));
                appliedMasterDb = mixDb;
                appliedOutputDb = db;
            }
            int highPass = outputHighPass(routeProfile);
            if (highPass != appliedHighPass) {
                setOutputHighPass(handle, highPass);
                appliedHighPass = highPass;
            }
            int check = checkChannels.getAndSet(0);
            if (check != 0) checkOutput(handle, check);
            int slot = blocks % HISTORY;
            int generation = meterGeneration;
            if (capturedGeneration != generation) {
                firstMeterBlock = blocks;
                capturedGeneration = generation;
            }
            if (focus != previousFocus) {
                blockBanks[focus].firstMeterBlock = blocks;
                previousFocus = focus;
            }
            int meterMode = generation & METER_MODE_MASK;
            boolean captureMeters = meterMode == HEAD_METERS;
            boolean captureMix = meterMode == MIX_METERS;
            XrunLog.Navigation navigation = xrunLog.navigation;
            long renderCpuStart = Debug.threadCpuTimeNanos();
            long then = System.nanoTime();
            ResampleTake take = resample.get();
            TrkrTake recording = TrkrTake.active;
            SceneDuck duck = sceneDuck;
            int rackCount = 0, metered = -1, playingMask = 0;
            boolean sampleBanks = (blocks & 15) == 0;
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = blockBanks[i];
                if (bank == null) continue;
                boolean bankPlaying = playingBanks && (arrangement >= 0 ? arrangement == i : bank.controls.running);
                if (bankPlaying) playingMask |= 1 << i;
                boolean rewind = bank.rewind.getAndSet(false);
                if (rewind) midi.silenceBank(i);
                int pads = bank.pads.getAndSet(0), preview = bank.preview.getAndSet(0), queue = bank.songQueue.getAndSet(0);
                if (duck.global()) {
                    int cmd = rackCount * 5;
                    rackCommands[cmd] = bankPlaying ? 1 : 0;
                    rackCommands[cmd + 1] = rewind ? 1 : 0;
                    rackCommands[cmd + 2] = pads;
                    rackCommands[cmd + 3] = preview;
                    rackCommands[cmd + 4] = queue;
                    rackHandles[rackCount] = bank.handle;
                    rackDisplays[rackCount] = bank.history[slot];
                    rackEvents[rackCount] = bank.events;
                    if (captureMeters && focus == i) metered = rackCount;
                    ++rackCount;
                } else {
                    long start = sampleBanks ? System.nanoTime() : 0;
                    render(bank.handle, pcm, bankPlaying, pads, rewind, preview, queue, bank.history[slot],
                        bank.events, captureMeters && focus == i ? meterHistory[slot] : null, bankMix, rackMicrotime);
                    if (sampleBanks) xrunWindow.sampledBankMax[i] = Math.max(xrunWindow.sampledBankMax[i], System.nanoTime() - start);
                }
            }
            if (duck.global()) renderGlobal(bankMix, rackHandles, rackCommands, rackCount, rackDisplays, rackEvents,
                    metered >= 0 ? meterHistory[slot] : null, metered, duck.words, rackMicrotime);
            for (Bank bank : blockBanks) {
                if (bank == null) continue;
                bank.eventCursor = 0;
                bank.acknowledgeLoad(blocks);
            }
            long levels = finishBankMix(handle, bankMix, pcm, take != null || recording != null ? capturePcm : null);
            for (Bank bank : blockBanks) {
                if (bank == null) continue;
                bank.history[slot][Pattern.DISPLAY_PEAK] = levels >>> 32;
                bank.history[slot][Pattern.DISPLAY_RMS] = (int) levels;
            }
            long elapsed = System.nanoTime() - then;
            if (elapsed > xrunWindow.wall) {
                xrunWindow.cpu = Debug.threadCpuTimeNanos() - renderCpuStart;
                xrunWindow.wall = elapsed;
                xrunWindow.when = then;
                xrunWindow.nav = navigation;
                xrunWindow.focus = focus;
                xrunWindow.global = duck.global();
                xrunWindow.playing = playingMask;
                xrunWindow.configured = xrunWindow.sounding = xrunWindow.cc = 0;
                for (int i = 0; i < BANK_COUNT; ++i) {
                    Bank bank = blockBanks[i];
                    if (bank == null) continue;
                    int bit = 1 << i;
                    xrunWindow.configured |= bit;
                    if (bank.appliedControls.channel >= 0) xrunWindow.cc |= bit;
                    if (bank.history[slot][Pattern.DISPLAY_BANK_PEAK] != 0) xrunWindow.sounding |= bit;
                    xrunWindow.models[i] = bank.history[slot][Pattern.DISPLAY_MODELS];
                }
            }
            if (captureMix) mixMeterFeed.capture(generation, blocks, pcm);
            if ((blocks & 31) == 0) timed = track.getTimestamp(stamp);
            long startFrame = primed + (long) blocks * BLOCK;
            long frameOnClock = timed ? stamp.framePosition : playbackEpoch + previousHead;
            long base = timed ? stamp.nanoTime : System.nanoTime();
            sendMidi(blockBanks, startFrame, frameOnClock, base);
            int written = 0;
            if (quad) {
                for (int i = 0; i < pcm.length; i += 2) {
                    wire[2 * i] = pcm[i];
                    wire[2 * i + 1] = pcm[i + 1];
                }
            }
            long writeStart = System.nanoTime();
            long writeDeadline = then + 600_000_000L;
            while (written < wire.length && active && !closed && request == requestedAudiohub()) {
                int result = track.write(wire, written, wire.length - written, writeMode);
                if (quad && result == 0) {
                    if (System.nanoTime() >= writeDeadline) return false;
                    LockSupport.parkNanos(500_000L);
                    continue;
                }
                if (result <= 0) throw new IllegalStateException("PCM write error " + result);
                written += result;
            }
            if (take != null && (written != wire.length || !take.append(capturePcm, rate))) finishResample(take);
            if (profile.block(BLOCK, elapsed, writeStart - feedStart, System.nanoTime() - writeStart))
                ++deadlineMisses;
            if (running && written == wire.length) chainClock += BLOCK * CHAIN_BEAT * tempo / (rate * 60L);
            ++blocks;
            long head = Integer.toUnsignedLong(track.getPlaybackHeadPosition());
            if (previousHead - head > 0x80000000L) playbackEpoch += 0x100000000L;
            previousHead = head;
            long completed = playbackEpoch + head - primed;
            if (recording != null && written == wire.length) {
                long firstFrame = primed + (blocks - 1L) * BLOCK;
                long referenceFrame = timed ? stamp.framePosition : playbackEpoch + head;
                long referenceNs = timed ? stamp.nanoTime : System.nanoTime();
                long presentationNs = referenceNs + (firstFrame - referenceFrame) * 1_000_000_000L / rate;
                recording.audio(capturePcm, rate, presentationNs / 1000);
            }
            int heard = (int) Math.min(blocks - 1L, completed / BLOCK - 1);
            for (int i = 0; i < BANK_COUNT; ++i) {
                Bank bank = blockBanks[i];
                if (bank == null) continue;
                if (bank.waitingForOutput != null && completed >= bank.waitingForOutput.heardFrame) bank.presentLoad();
                if (completed >= BLOCK && heard >= Math.max(0, blocks - HISTORY)) {
                    int playedSlot = heard % HISTORY;
                    boolean hasMeters = i == focus && captureMeters && heard >= firstMeterBlock
                        && heard >= bank.firstMeterBlock;
                    bank.publish(playedSlot, hasMeters ? meterHistory[playedSlot] : null, hasMeters ? generation : 0);
                }
            }
            if (captureMix && completed >= BLOCK) mixMeterFeed.publish(rate, heard, blocks);
            if ((blocks & 63) == 0) {
                updateRoute(track);
                if (quad && blocks >= rate / BLOCK / 2 && (routed == null || routed.getId() != request.getId()))
                    return false;
                underruns = track.getUnderrunCount();
                AudioDeviceInfo route = routed;
                if (underruns > lastObservedUnderruns) {
                    int queued = (int) Math.max(0L, (long) blocks * BLOCK - completed);
                    xrunLog.record(xrunWindow, underruns, underruns - lastObservedUnderruns, bufferFrames,
                        queued, route == null ? "unconfirmed" : route.getProductName());
                }
                lastObservedUnderruns = underruns;
                xrunWindow.reset();
                boolean audiohubStereo = tuneAudiohubStereo && route != null && isAudiohub(route);
                if (tuneAudiohubStereo && route != null && audiohubStereo != usingAudiohubBuffer) {
                    if (!usingAudiohubBuffer) otherRouteFrames = requested;
                    usingAudiohubBuffer = audiohubStereo;
                    requested = audiohubStereo ? audiohubStereoFrames : otherRouteFrames;
                    resize(track, requested);
                    lastTunedUnderruns = underruns;
                } else if (warming && blocks * (long) BLOCK >= rate * 5L / 4) {
                    warming = false;
                    lastTunedUnderruns = underruns;
                    if (underruns == 0 || probeBufferFrames > 0) {
                        requested = Math.min(capacity, probeBufferFrames > 0 ? probeBufferFrames : AUDIOHUB_FRAMES);
                        resize(track, requested);
                    }
                } else if (!warming && probeBufferFrames == 0
                        && blocks > 256 && underruns > lastTunedUnderruns && requested < capacity) {
                    requested = Math.min(capacity, requested + (quad ? 480 : systemBurst));
                    resize(track, requested);
                    lastTunedUnderruns = underruns;
                    Log.i(TAG, "Raised buffer=" + bufferFrames + " underruns=" + underruns);
                }
                long now = System.nanoTime();
                if (profile.ready(now)) {
                    int queuedFrames = (int) Math.max(0L, (long) blocks * BLOCK - completed);
                    AudioTiming.Snapshot snapshot = profile.snapshot(now, rate, channels, bufferFrames, queuedFrames,
                        underruns, fast, audiohubFallback, route == null ? "unconfirmed" : route.getProductName().toString());
                    timing = snapshot;
                    p99Micros = snapshot.renderP99;
                    Log.i(TAG, "Stats p99BucketUs=" + p99Micros + " renderP999Us=" + snapshot.renderP999
                        + " renderMaxUs=" + snapshot.renderMax + " feedP999Us=" + snapshot.feedP999
                        + " feedMaxUs=" + snapshot.feedMax + " feedMisses=" + snapshot.feedMisses
                        + " fullUpdates=" + snapshot.fullUpdates + " fullMaxUs=" + snapshot.fullMax
                        + " mixUpdates=" + snapshot.mixUpdates + " mixMaxUs=" + snapshot.mixMax
                        + " writeP99Us=" + snapshot.writeP99 + " underruns=" + underruns
                        + " buffer=" + bufferFrames + " queue=" + queuedFrames + " misses=" + deadlineMisses
                        + " tick=" + (blockBanks[focus].history[slot][0] & 0xffffffffL) + " midiDrops=" + midi.dropped);
                }
            }
        }
        return true;
    }

    private void resize(AudioTrack track, int requested) {
        int frames = track.setBufferSizeInFrames(requested);
        bufferFrames = frames > 0 ? frames : track.getBufferSizeInFrames();
        if (Build.VERSION.SDK_INT >= 31) track.setStartThresholdInFrames(bufferFrames);
    }
}
