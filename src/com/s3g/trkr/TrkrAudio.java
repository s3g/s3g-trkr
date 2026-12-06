package com.s3g.trkr;

import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

final class TrkrAudio {
    static final String TAG = "TRKR-audio";
    private static final int BLOCK = 192;
    private static final int HISTORY = 64;
    static { System.loadLibrary("trkr"); }

    private static native long create(int rate);
    private static native void destroy(long handle);
    private static native void reopen(long handle, int rate);
    private static native void configure(long handle, int[] settings);
    private static native void setMixer(long handle, int muted, int soloed);
    private static native void setPatternWarp(long handle, int group, int[] offsets);
    private static native void setWarpBypass(long handle, int mask);
    static native long prepareSample(int rate, short[] pcm, int[] cuts);
    static native int[] detectSlices(int rate, short[] pcm, int sensitivity);
    static native boolean usesFluCoMa();
    private static native void setSlicePreview(long handle, int group, int start, int end);
    private static native void setPresetPreview(long handle, int[] request);
    private static native long swapSample(long handle, int group, long sample);
    private static native void freeSample(long sample);
    private static native long prepareSong(int[][] patterns, int[] rows, int[][] warps, int token, boolean loop);
    private static native void setSong(long handle, long song);
    private static native void freeSong(long song);
    static void discardSample(long sample) { freeSample(sample); }
    private static native void render(long handle, short[] pcm, boolean playing,
                                      int pads, int jump, boolean rewind, int preview, int queue, long[] display, int[] midi);

    private final Thread worker;
    private final int systemBurst;
    private final AtomicInteger pads = new AtomicInteger();
    private final AtomicInteger jump = new AtomicInteger();
    private final AtomicInteger preview = new AtomicInteger();
    private final AtomicReference<int[]> slicePreview = new AtomicReference<>();
    private final AtomicReference<int[]> presetPreview = new AtomicReference<>();
    private final AtomicBoolean rewind = new AtomicBoolean();
    private final AtomicLong songIncoming = new AtomicLong();
    private final AtomicInteger songQueue = new AtomicInteger();
    private boolean renderingSong;
    private final AtomicLongArray incoming = new AtomicLongArray(Pattern.GROUPS);
    private final AtomicLongArray retired = new AtomicLongArray(Pattern.GROUPS);
    final MidiOut midi = new MidiOut();
    private volatile int[] pendingSettings;
    private static final class PatternWarps {
        final int[][] offsets;
        final int bypass;
        PatternWarps(int[][] offsets, int bypass) {
            this.offsets = offsets;
            this.bypass = bypass;
        }
    }
    private volatile PatternWarps pendingPatternWarps = new PatternWarps(new int[Pattern.GROUPS + 1][0], 0);
    private volatile int pendingMixer;
    private volatile boolean active, closed;
    volatile boolean playing;
    volatile int rate, bufferFrames, underruns, p99Micros, deadlineMisses;
    volatile boolean fast;
    volatile String error = "";
    private final long[] published = new long[Pattern.DISPLAY_WORDS];
    private volatile int revision;

    TrkrAudio(AudioManager manager, Pattern initial) {
        systemBurst = outputBurst(manager);
        change(initial);
        worker = new Thread(this::run, "trkr-output");
        worker.start();
    }

    private static int outputBurst(AudioManager manager) {
        try {
            int frames = Integer.parseInt(manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER));
            if (frames > 0 && frames <= 2048) return frames;
        } catch (NumberFormatException ignored) {}
        return BLOCK;
    }

    void change(Pattern pattern) {
        pendingSettings = pattern.values.clone();
        changeMixer(pattern);
    }
    void changeMixer(Pattern pattern) {
        pendingMixer = (pattern.soloedGroups() << Pattern.GROUPS) | pattern.mutedGroups();
    }
    void changePatternWarps(int[][] offsets, int bypass) { pendingPatternWarps = new PatternWarps(offsets, bypass); }
    void playPad(int lane) { pads.getAndUpdate(mask -> mask | (1 << lane)); }
    boolean startSong(int[][] patterns, int[] rows, int[][] warps, int token, boolean loop) {
        long prepared = prepareSong(patterns, rows, warps, token, loop);
        if (prepared == 0) return false;
        songQueue.set(0);
        rewind.set(false);
        releaseSong(songIncoming.getAndSet(prepared));
        playing = true;
        return true;
    }
    void queueSongRow(int row) { songQueue.set(row + 1); }
    void leaveSong() {
        playing = false;
        songQueue.set(0);
        releaseSong(songIncoming.getAndSet(-1));
        midi.silence();
    }
    private static void releaseSong(long song) { if (song != 0 && song != -1) freeSong(song); }
    void preview(int group, int cell) { preview.set(1 + group * Pattern.CELLS + cell); }
    void previewSlice(int group, int start, int end) { slicePreview.set(new int[]{group, start, end}); }
    void stopSlicePreview() { previewSlice(-1, 0, 0); }
    void previewPreset(int[] request) { presetPreview.set(request); }
    void stopPresetPreview() { previewPreset(new int[0]); }
    void auditionEngine(int group) { preview.set(1 + Pattern.GROUPS * Pattern.CELLS + group); }
    void jump(int plane, int group, int cell) {
        jump.set(1 + (plane * Pattern.GROUPS + group) * Pattern.CELLS + cell);
    }
    void rewind() { rewind.set(true); midi.silence(); }
    void setSample(int group, long sample) {
        discardPendingSample(incoming.getAndSet(group, sample == 0 ? -1 : sample));
        if (closed) discardPendingSample(incoming.getAndSet(group, 0));
    }
    private static void discardPendingSample(long sample) { if (sample != 0 && sample != -1) freeSample(sample); }
    void reclaimSamples() {
        for (int g = 0; g < Pattern.GROUPS; ++g) freeSample(retired.getAndSet(g, 0));
    }
    void foreground(boolean enabled) {
        if (!enabled) {
            playing = false;
            pads.set(0);
            jump.set(0);
            preview.set(0);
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

    private void publish(long[] snapshot) {
        ++revision;
        System.arraycopy(snapshot, 0, published, 0, published.length);
        ++revision;
    }

    private void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        short[] pcm = new short[BLOCK * 2];
        long[][] history = new long[HISTORY][Pattern.DISPLAY_WORDS];
        long handle = create(48000);
        int failures = 0;
        try {
            while (!closed) {
                if (!active) {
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
                    output(handle, pcm, history);
                    failures = 0;
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    error = "AUDIO REOPENING";
                    Log.w(TAG, "Output stopped, retrying", failure);
                    ++failures;
                    LockSupport.parkNanos(140_000_000L);
                }
            }
        } finally {
            releaseSong(songIncoming.getAndSet(0));
            reclaimSamples();
            for (int g = 0; g < Pattern.GROUPS; ++g) discardPendingSample(incoming.getAndSet(g, 0));
            destroy(handle);
        }
    }

    private void output(long handle, short[] pcm, long[][] history) {
        final int channels = AudioFormat.CHANNEL_OUT_STEREO;
        final int format = AudioFormat.ENCODING_PCM_16BIT;
        int nativeRate = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
        if (nativeRate < 8000) nativeRate = 48000;
        int minimumBytes = AudioTrack.getMinBufferSize(nativeRate, channels, format);
        if (minimumBytes <= 0) throw new IllegalStateException("No PCM16 stereo output");
        int capacityFrames = systemBurst * 6;
        AudioTrack track = new AudioTrack.Builder()
            .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(nativeRate)
                .setChannelMask(channels).setEncoding(format).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(capacityFrames * 4)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build();
        try {
            runTrack(handle, track, pcm, history, minimumBytes / 4);
        } finally {
            track.release();
        }
    }

    private void runTrack(long handle, AudioTrack track, short[] pcm, long[][] history,
                          int minimumFrames) {
        if (track.getState() != AudioTrack.STATE_INITIALIZED)
            throw new IllegalStateException("AudioTrack initialization failed");
        rate = track.getSampleRate();
        reopen(handle, rate);
        fast = track.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY;
        int capacity = track.getBufferCapacityInFrames();
        // The Thor speaker mixer repeatedly underruns at 768 frames and
        // settles at 960. A granted fast track can use the shorter queue.
        int requested = Math.min(capacity, fast ? systemBurst * 2 :
            Math.min(minimumFrames, systemBurst * 5));
        resize(track, requested);
        Arrays.fill(pcm, (short) 0);
        int primed = 0;
        while (primed < bufferFrames && active && !closed) {
            int written = track.write(pcm, 0, 2 * Math.min(BLOCK, bufferFrames - primed),
                AudioTrack.WRITE_NON_BLOCKING);
            if (written < 0) throw new IllegalStateException("PCM prime error " + written);
            if (written == 0) break;
            primed += written / 2;
        }
        track.play();
        error = "";
        underruns = p99Micros = deadlineMisses = 0;
        int blocks = 0;
        int routeId = Integer.MIN_VALUE;
        int[] applied = null;
        int[][] appliedWarps = new int[Pattern.GROUPS + 1][];
        int appliedMixer = -1;
        int appliedBypass = -1;
        int[] histogram = new int[81];
        int measured = 0;
        long window = System.nanoTime();
        int lastTunedUnderruns = 0;
        long playbackEpoch = 0, previousHead = 0;
        long peakNs = 0;
        int[] events = new int[1 + 4 * 64];
        AudioTimestamp stamp = new AudioTimestamp();
        boolean timed = false;
        Log.i(TAG, "Started rate=" + rate + " burstHint=" + systemBurst + " buffer="
            + bufferFrames + " capacity=" + capacity + " prime=" + primed + " fast=" + fast);
        while (active && !closed) {
            long song = songIncoming.getAndSet(0);
            if (song != 0) {
                renderingSong = song != -1;
                setSong(handle, renderingSong ? song : 0);
                applied = null;
            }
            int mixer = pendingMixer;
            if (appliedMixer != mixer) {
                setMixer(handle, mixer & ((1 << Pattern.GROUPS) - 1), mixer >>> Pattern.GROUPS);
                appliedMixer = mixer;
            }
            int[] settings = pendingSettings;
            if (!renderingSong && settings != applied) {
                configure(handle, settings);
                applied = settings;
            }
            PatternWarps warps = pendingPatternWarps;
            for (int i = 0; i < warps.offsets.length; ++i) {
                if (warps.offsets[i] == appliedWarps[i]) continue;
                setPatternWarp(handle, i - 1, warps.offsets[i]);
                appliedWarps[i] = warps.offsets[i];
            }
            if (warps.bypass != appliedBypass) {
                setWarpBypass(handle, warps.bypass);
                appliedBypass = warps.bypass;
            }
            for (int g = 0; g < Pattern.GROUPS; ++g) {
                if (retired.get(g) != 0 || incoming.get(g) == 0) continue;
                long sample = incoming.getAndSet(g, 0);
                if (sample != 0) retired.set(g, swapSample(handle, g, sample == -1 ? 0 : sample));
            }
            int[] region = slicePreview.getAndSet(null);
            if (region != null) setSlicePreview(handle, region[0], region[1], region[2]);
            int[] preset = presetPreview.getAndSet(null);
            if (preset != null) setPresetPreview(handle, preset);
            long[] display = history[blocks % HISTORY];
            long then = System.nanoTime();
            render(handle, pcm, playing, pads.getAndSet(0), jump.getAndSet(0), rewind.getAndSet(false),
                preview.getAndSet(0), songQueue.getAndSet(0), display, events);
            long elapsed = System.nanoTime() - then;
            peakNs = Math.max(peakNs, elapsed);
            histogram[(int) Math.min(histogram.length - 1, elapsed / 50_000)]++;
            ++measured;
            if (elapsed > 1_000_000_000L * BLOCK / rate) ++deadlineMisses;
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
            while (written < pcm.length && active && !closed) {
                int result = track.write(pcm, written, pcm.length - written, AudioTrack.WRITE_BLOCKING);
                if (result <= 0) throw new IllegalStateException("PCM write error " + result);
                written += result;
            }
            ++blocks;
            long head = Integer.toUnsignedLong(track.getPlaybackHeadPosition());
            if (previousHead - head > 0x80000000L) playbackEpoch += 0x100000000L;
            previousHead = head;
            long completed = playbackEpoch + head - primed;
            int heard = (int) Math.min(blocks - 1L, completed / BLOCK - 1);
            if (completed >= BLOCK && heard >= Math.max(0, blocks - HISTORY))
                publish(history[heard % HISTORY]);
            if ((blocks & 63) == 0) {
                AudioDeviceInfo route = track.getRoutedDevice();
                int id = route == null ? -1 : route.getId();
                if (id != routeId) {
                    routeId = id;
                    Log.i(TAG, "Route id=" + id + " type=" + (route == null ? -1 : route.getType()));
                }
                underruns = track.getUnderrunCount();
                if (blocks > 256 && underruns > lastTunedUnderruns && requested < capacity) {
                    requested = Math.min(capacity, requested + systemBurst);
                    resize(track, requested);
                    lastTunedUnderruns = underruns;
                    Log.i(TAG, "Raised buffer=" + bufferFrames + " underruns=" + underruns);
                }
                long now = System.nanoTime();
                if (now - window >= 5_000_000_000L) {
                    int count = 0;
                    int bucket = 0;
                    while (bucket < histogram.length - 1) {
                        count += histogram[bucket];
                        if (count * 100L >= measured * 99L) break;
                        ++bucket;
                    }
                    p99Micros = bucket == histogram.length - 1
                        ? (int) ((peakNs + 999) / 1000) : (bucket + 1) * 50;
                    Log.i(TAG, "Stats p99BucketUs=" + p99Micros + " misses=" + deadlineMisses
                        + " underruns=" + underruns + " buffer=" + bufferFrames
                        + " tick=" + (display[0] & 0xffffffffL) + " midiDrops=" + midi.dropped);
                    window = now;
                    measured = 0;
                    peakNs = 0;
                    Arrays.fill(histogram, 0);
                }
            }
        }
    }

    private void resize(AudioTrack track, int requested) {
        int frames = track.setBufferSizeInFrames(requested);
        bufferFrames = frames > 0 ? frames : track.getBufferSizeInFrames();
        if (Build.VERSION.SDK_INT >= 31) track.setStartThresholdInFrames(bufferFrames);
    }
}
