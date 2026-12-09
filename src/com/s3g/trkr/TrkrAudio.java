package com.s3g.trkr;

import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReference;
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
    private static native void setFxZonePosition(long handle, int x, int y);
    private static native void bufferedCue(long handle, int slot, int action,
        int ticks, int repeats, int speed, boolean resume, int preRollMs);
    private static native void setOutputGain(long handle, float gain);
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
    private static native void render(long handle, short[] pcm, boolean playing,
                                      int pads, boolean rewind, int preview, int queue, long[] display, int[] midi, long[] meters);

    private final Thread worker;
    private final AudioManager manager;
    private final Handler ui = new Handler(Looper.getMainLooper());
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
    private volatile int[] outputDb = Arrays.stream(Output.values()).mapToInt(profile -> profile.defaultDb).toArray();
    private final int systemBurst, probeBufferFrames;
    private final AtomicInteger pads = new AtomicInteger();
    private final AtomicInteger preview = new AtomicInteger();
    private final AtomicInteger fxPosition = new AtomicInteger(-1);
    private volatile FxGesture.Playback fxLoop;
    private final AtomicInteger checkChannels = new AtomicInteger();
    private final AtomicReference<int[]> slicePreview = new AtomicReference<>();
    private final AtomicLong wavPreviewIncoming = new AtomicLong(), wavPreviewRetired = new AtomicLong();
    private final AtomicReference<int[]> presetPreview = new AtomicReference<>();
    private final AtomicBoolean rewind = new AtomicBoolean();
    enum CueAction { MARK, TRIGGER }
    private static final class CueCommand {
        final int slot;
        final CueAction action;
        final int ticks, repeats, speed, preRollMs;
        final boolean resume;

        CueCommand(int slot, CueAction action, int[] values) {
            this.slot = slot;
            this.action = action;
            ticks = CueEffects.ticks(values[CueEffects.LENGTH]);
            repeats = values[CueEffects.REPEATS];
            speed = values[CueEffects.SPEED];
            resume = values[CueEffects.REENTRY] != 0;
            preRollMs = values[CueEffects.PRE_ROLL];
        }
    }
    private final ConcurrentLinkedQueue<CueCommand> cueCommands = new ConcurrentLinkedQueue<>();
    private final AtomicReference<ResampleTake> resample = new AtomicReference<>();
    private final AtomicLong songIncoming = new AtomicLong();
    private final AtomicLong songRetired = new AtomicLong();
    private final AtomicInteger songQueue = new AtomicInteger();
    private boolean renderingSong, wavPreviewActive;
    private final AtomicLongArray incoming = new AtomicLongArray(Pattern.GROUPS);
    private final AtomicLongArray retired = new AtomicLongArray(Pattern.GROUPS);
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
        PatternWarps warps;

        Working(int id, int mixer, int[] settings, int[] mixSettings, PatternWarps warps) {
            this.id = id;
            this.mixer = mixer;
            this.settings = settings;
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
    private final AtomicReference<WorkingChange> workingIncoming = new AtomicReference<>();
    private volatile Working working;
    private Working engineWorking;
    private WorkingChange engineQueued, waitingForOutput;
    private int workingId;
    private volatile boolean active, closed;
    volatile boolean playing;
    volatile int rate, bufferFrames, underruns, p99Micros, deadlineMisses;
    volatile AudioTiming.Snapshot timing;
    volatile boolean fast;
    volatile String error = "";
    private final long[] published = new long[Pattern.DISPLAY_WORDS];
    private volatile int revision;
    private static final int METER_MODE_MASK = 3, HEAD_METERS = 1, MIX_METERS = 2;
    private volatile int meterGeneration;
    private final MixMeterFeed mixMeterFeed = new MixMeterFeed(BLOCK, 2 * HISTORY);
    private int publishedMeterGeneration;
    private final long[] publishedMeters = new long[HeadMeters.WORDS];

    TrkrAudio(AudioManager manager, Pattern initial) { this(manager, initial, 0); }

    TrkrAudio(AudioManager manager, Pattern initial, int probeBufferFrames) {
        this.manager = manager;
        this.probeBufferFrames = probeBufferFrames;
        systemBurst = outputBurst(manager);
        working = new Working(0, mixer(initial), initial.values.clone(), null, new PatternWarps(new int[Pattern.GROUPS + 1][0], 0));
        worker = new Thread(this::run, "trkr-output");
        worker.start();
    }

    static int limitOutputDb(int db) { return Math.max(MIN_OUTPUT_DB, Math.min(MAX_OUTPUT_DB, db)); }

    void setOutputDb(Output profile, int db) {
        int[] gains = outputDb.clone();
        gains[profile.ordinal()] = limitOutputDb(db);
        outputDb = gains;
    }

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

    void change(Pattern pattern) {
        Working previous = working;
        working = new Working(previous.id, mixer(pattern), pattern.values.clone(), null, previous.warps);
    }

    void changeMix(Pattern pattern) {
        Working previous = working;
        working = new Working(previous.id, mixer(pattern), previous.settings, pattern.mixerSnapshot(), previous.warps);
    }

    void changeMixer(Pattern pattern) {
        Working previous = working;
        working = new Working(previous.id, mixer(pattern), previous.settings, previous.mixSettings, previous.warps);
    }

    void changePatternWarps(int[][] offsets, int bypass) {
        Working previous = working;
        working = new Working(previous.id, previous.mixer, previous.settings, previous.mixSettings, new PatternWarps(offsets, bypass));
    }

    boolean queueLoad(Pattern pattern, int[][] offsets, long[] samples, int replacements, boolean restartPaths, Runnable reached) {
        if (closed) return false;
        Working next = new Working(++workingId, mixer(pattern), pattern.values.clone(), null,
            new PatternWarps(offsets, pattern.warpBypass));
        long handle = prepareWorkingLoad(next.settings, offsets, samples, replacements, next.mixer,
            pattern.warpBypass, restartPaths);
        if (handle == 0) return false;
        releaseWorking(workingIncoming.getAndSet(new WorkingChange(handle, next, restartPaths, reached)));
        return true;
    }

    void cancelLoad() { releaseWorking(workingIncoming.getAndSet(CANCEL_LOAD)); }

    private static void releaseWorking(WorkingChange load) {
        if (load != null && load.handle != 0) freeWorkingLoad(load.handle);
    }

    private void presentWorkingLoad() {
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
    void playPad(int lane) { pads.getAndUpdate(mask -> mask | (1 << lane)); }
    void startSong(long prepared) {
        songQueue.set(0);
        rewind.set(false);
        releaseSong(songIncoming.getAndSet(prepared));
        playing = true;
    }
    void queueSongRow(int row) { songQueue.set(row + 1); }
    void leaveSong() {
        playing = false;
        songQueue.set(0);
        releaseSong(songIncoming.getAndSet(-1));
        midi.silence();
    }
    static void releaseSong(long song) { if (song != 0 && song != -1) freeSong(song); }
    void preview(int group, int cell) { preview.set(1 + group * Pattern.CELLS + cell); }
    void positionFxZones(int point) { fxPosition.set(point); }
    void playFxGesture(FxGesture.Playback loop) { fxLoop = loop; }
    void previewSlice(int group, int start, int end) { slicePreview.set(new int[]{group, start, end}); }
    void stopSlicePreview() { previewSlice(-1, 0, 0); }
    void previewWav(long sample) {
        discardPendingSample(wavPreviewIncoming.getAndSet(sample));
        if (closed) discardPendingSample(wavPreviewIncoming.getAndSet(0));
    }
    void stopWavPreview() { previewWav(-1); }
    void previewPreset(int[] request) { presetPreview.set(request); }
    void stopPresetPreview() { previewPreset(new int[0]); }
    void auditionEngine(int group) { preview.set(1 + Pattern.GROUPS * Pattern.CELLS + group); }
    void rewind() { rewind.set(true); midi.silence(); }

    void requestCue(int slot, CueAction action, int[] values) {
        if (active && currentTrack != null && !closed) cueCommands.add(new CueCommand(slot, action, values));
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
    void setSample(int group, long sample) {
        discardPendingSample(incoming.getAndSet(group, sample == 0 ? -1 : sample));
        if (closed) discardPendingSample(incoming.getAndSet(group, 0));
    }
    private static void discardPendingSample(long sample) { if (sample != 0 && sample != -1) freeSample(sample); }
    void reclaimSamples() {
        releaseSong(songRetired.getAndSet(0));
        reclaimWavPreview();
        for (int g = 0; g < Pattern.GROUPS; ++g) freeSample(retired.getAndSet(g, 0));
    }
    void reclaimWavPreview() {
        if (wavPreviewRetired.get() != 0) freeSample(wavPreviewRetired.getAndSet(0));
    }
    void foreground(boolean enabled) {
        if (enabled) {
            refreshAudiohub();
            manager.registerAudioDeviceCallback(devices, ui);
        } else {
            manager.unregisterAudioDeviceCallback(devices);
            playing = false;
            pads.set(0);
            preview.set(0);
            checkChannels.set(0);
            slicePreview.set(null);
            presetPreview.set(null);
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
        int version = revision;
        if ((version & 1) != 0) return;
        System.arraycopy(published, 0, scratch, 0, scratch.length);
        if (version == revision) System.arraycopy(scratch, 0, target, 0, target.length);
    }

    void enableMeters(boolean visible, boolean master) {
        int mode = visible ? (master ? MIX_METERS : HEAD_METERS) : 0;
        int previous = meterGeneration;
        if ((previous & METER_MODE_MASK) != mode)
            meterGeneration = ((previous & ~METER_MODE_MASK) + METER_MODE_MASK + 1) | mode;
    }

    MixMeterFeed.Window readMixMeters() { return mixMeterFeed.poll(meterGeneration); }

    void readMeters(long[] target, long[] scratch) {
        int version = revision;
        if ((version & 1) != 0) return;
        boolean available = publishedMeterGeneration == meterGeneration;
        if (available) System.arraycopy(publishedMeters, 0, scratch, 0, scratch.length);
        if (version != revision) return;
        if (available) System.arraycopy(scratch, 0, target, 0, target.length);
        else Arrays.fill(target, 0);
    }

    private void publish(long[] snapshot, long[] meters, int generation) {
        ++revision;
        System.arraycopy(snapshot, 0, published, 0, published.length);
        publishedMeterGeneration = generation;
        if (meters != null) System.arraycopy(meters, 0, publishedMeters, 0, publishedMeters.length);
        ++revision;
    }

    private void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        short[] pcm = new short[BLOCK * 2];
        short[] quad = new short[BLOCK * 4];
        long[][] history = new long[HISTORY][Pattern.DISPLAY_WORDS];
        long[][] meterHistory = new long[HISTORY][HeadMeters.WORDS];
        long handle = create(Wav.PLAYBACK_RATE);
        int failures = 0;
        try {
            while (!closed) {
                if (!active) {
                    finishResample(resample.get());
                    cueCommands.clear();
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
                    output(handle, pcm, quad, history, meterHistory);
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
            releaseSong(songIncoming.getAndSet(0));
            releaseWorking(workingIncoming.getAndSet(null));
            presentWorkingLoad();
            reclaimSamples();
            discardPendingSample(wavPreviewIncoming.getAndSet(0));
            for (int g = 0; g < Pattern.GROUPS; ++g) discardPendingSample(incoming.getAndSet(g, 0));
            destroy(handle);
        }
    }

    private void output(long handle, short[] pcm, short[] quad, long[][] history, long[][] meterHistory) {
        AudioDeviceInfo request = requestedAudiohub();
        audiohubFallback = false;
        if (request != null) {
            AudioTrack track = openFastAudiohub(request, AUDIOHUB_FRAMES * 2);
            if (track == null) track = openFastAudiohub(request, AUDIOHUB_FRAMES);
            if (track != null) {
                try {
                    if (runTrack(handle, track, pcm, quad, history, meterHistory, AUDIOHUB_STARTUP, request)) return;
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
        runTrack(handle, track, pcm, pcm, history, meterHistory, minimumBytes / 4, request);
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

    private boolean runTrack(long handle, AudioTrack track, short[] pcm, short[] wire,
                             long[][] history, long[][] meterHistory, int minimumFrames, AudioDeviceInfo request) {
        android.media.AudioRouting.OnRoutingChangedListener listener = route -> updateRoute(track);
        try {
            currentTrack = track;
            track.addOnRoutingChangedListener(listener, ui);
            return stream(handle, track, pcm, wire, history, meterHistory, minimumFrames, request);
        } finally {
            presentWorkingLoad();
            currentTrack = null;
            finishResample(resample.get());
            track.removeOnRoutingChangedListener(listener);
            track.release();
            midi.silence();
        }
    }

    private boolean stream(long handle, AudioTrack track, short[] pcm, short[] wire, long[][] history,
                           long[][] meterHistory, int minimumFrames, AudioDeviceInfo request) {
        rate = track.getSampleRate();
        boolean quad = pcm != wire;
        int channels = track.getChannelCount();
        reopen(handle, rate);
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
        int blocks = 0, capturedGeneration = 0, firstMeterBlock = 0;
        int appliedOutputDb = Integer.MIN_VALUE, appliedHighPass = -1;
        int[] applied = null, appliedMix = null;
        int[][] appliedWarps = new int[Pattern.GROUPS + 1][];
        int appliedMixer = -1;
        int appliedBypass = -1;
        int appliedFxPosition = Integer.MIN_VALUE;
        AudioTiming profile = new AudioTiming(rate, BLOCK);
        timing = null;
        int lastTunedUnderruns = 0;
        long playbackEpoch = 0, previousHead = 0;
        int[] events = new int[1 + 4 * 64];
        AudioTimestamp stamp = new AudioTimestamp();
        boolean timed = false;
        Log.i(TAG, "Started rate=" + rate + " burstHint=" + systemBurst + " buffer="
            + bufferFrames + " capacity=" + capacity + " prime=" + primed + " fast=" + fast);
        boolean warming = quad;
        int writeMode = quad ? AudioTrack.WRITE_NON_BLOCKING : AudioTrack.WRITE_BLOCKING;
        while (active && !closed && request == requestedAudiohub()) {
            long feedStart = System.nanoTime();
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
            Working edit = working;
            if (engineWorking == null || engineWorking.id == edit.id) engineWorking = edit;
            int mixer = engineWorking.mixer;
            if (appliedMixer != mixer) {
                setMixer(handle, mixer & ((1 << Pattern.GROUPS) - 1), mixer >>> Pattern.GROUPS);
                appliedMixer = mixer;
            }
            Output routeProfile = outputProfile();
            int db = outputDb(routeProfile);
            if (db != appliedOutputDb) {
                setOutputGain(handle, (float) Math.pow(10, db / 20.0));
                appliedOutputDb = db;
            }
            int highPass = outputHighPass(routeProfile);
            if (highPass != appliedHighPass) {
                setOutputHighPass(handle, highPass);
                appliedHighPass = highPass;
            }
            if (!renderingSong) {
                int[] settings = engineWorking.settings;
                if (settings != applied) {
                    long start = System.nanoTime();
                    configure(handle, settings);
                    profile.settings(false, System.nanoTime() - start);
                    applied = settings;
                    appliedMix = null;
                }
                int[] liveMix = engineWorking.mixSettings;
                if (liveMix != null && liveMix != appliedMix) {
                    long start = System.nanoTime();
                    configureMixer(handle, liveMix);
                    profile.settings(true, System.nanoTime() - start);
                    appliedMix = liveMix;
                }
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
            FxGesture.Playback loop = fxLoop;
            int fxPoint = loop == null ? fxPosition.get() : loop.point(SystemClock.uptimeMillis());
            if (fxPoint != appliedFxPosition) {
                setFxZonePosition(handle, FxGesture.x(fxPoint), FxGesture.y(fxPoint));
                appliedFxPosition = fxPoint;
            }
            CueCommand cue;
            while ((cue = cueCommands.poll()) != null)
                bufferedCue(handle, cue.slot, cue.action.ordinal(), cue.ticks, cue.repeats, cue.speed, cue.resume, cue.preRollMs);
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if (retired.get(g) != 0 || incoming.get(g) == 0) continue;
                long sample = incoming.getAndSet(g, 0);
                if (sample != 0) retired.set(g, swapSample(handle, g, sample == -1 ? 0 : sample));
            }
            if (wavPreviewRetired.get() == 0 && (wavPreviewActive || wavPreviewIncoming.get() != 0)) {
                long sample = wavPreviewIncoming.getAndSet(0);
                // Android heap pointer tags can set the sign bit of a JNI handle.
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
            int check = checkChannels.getAndSet(0);
            if (check != 0) checkOutput(handle, check);
            int slot = blocks % HISTORY;
            long[] display = history[slot];
            int generation = meterGeneration;
            if (capturedGeneration != generation) {
                firstMeterBlock = blocks;
                capturedGeneration = generation;
            }
            int meterMode = generation & METER_MODE_MASK;
            boolean captureMeters = meterMode == HEAD_METERS;
            boolean captureMix = meterMode == MIX_METERS;
            long then = System.nanoTime();
            ResampleTake take = resample.get();
            TrkrTake recording = TrkrTake.active;
            render(handle, pcm, playing, pads.getAndSet(0), rewind.getAndSet(false),
                preview.getAndSet(0), songQueue.getAndSet(0), display, events, captureMeters ? meterHistory[slot] : null);
            long elapsed = System.nanoTime() - then;
            if (captureMix) mixMeterFeed.capture(generation, blocks, pcm);
            if (engineQueued != null) {
                long completedLoad = takeWorkingLoad(handle);
                if (completedLoad != 0) {
                    presentWorkingLoad();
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
                    finished.retired = completedLoad;
                    finished.heardFrame = ((long) blocks + 1) * BLOCK;
                    waitingForOutput = finished;
                }
            }
            if ((blocks & 31) == 0) timed = track.getTimestamp(stamp);
            if (events[0] > 0) {
                long startFrame = primed + (long) blocks * BLOCK;
                long frameOnClock = timed ? stamp.framePosition : playbackEpoch + previousHead;
                long base = timed ? stamp.nanoTime : System.nanoTime();
                for (int e = 0; e < events[0]; ++e) {
                    int index = 1 + 4 * e;
                    long time = base + (startFrame + events[index] - frameOnClock) * 1_000_000_000L / rate;
                    midi.submit(time, events[index + 1], events[index + 2], events[index + 3]);
                }
            }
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
            if (take != null && (written != wire.length || !take.append(pcm, rate))) finishResample(take);
            if (profile.block(BLOCK, elapsed, writeStart - feedStart, System.nanoTime() - writeStart))
                ++deadlineMisses;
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
                recording.audio(pcm, rate, presentationNs / 1000);
            }
            if (waitingForOutput != null && completed >= waitingForOutput.heardFrame) presentWorkingLoad();
            int heard = (int) Math.min(blocks - 1L, completed / BLOCK - 1);
            if (completed >= BLOCK && heard >= Math.max(0, blocks - HISTORY)) {
                int playedSlot = heard % HISTORY;
                boolean hasMeters = captureMeters && heard >= firstMeterBlock;
                publish(history[playedSlot], hasMeters ? meterHistory[playedSlot] : null, hasMeters ? generation : 0);
            }
            if (captureMix && completed >= BLOCK) mixMeterFeed.publish(rate, heard, blocks);
            if ((blocks & 63) == 0) {
                updateRoute(track);
                if (quad && blocks >= rate / BLOCK / 2 && (routed == null || routed.getId() != request.getId()))
                    return false;
                underruns = track.getUnderrunCount();
                AudioDeviceInfo route = routed;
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
                        + " tick=" + (display[0] & 0xffffffffL) + " midiDrops=" + midi.dropped);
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
