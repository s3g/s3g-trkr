package com.s3g.trkr;

import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Process;
import android.util.Log;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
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
    private static native void render(long handle, short[] pcm, boolean playing,
                                      int pads, int chance, int bridge, long[] display);

    private final Thread worker;
    private final int systemBurst;
    private final AtomicInteger pads = new AtomicInteger();
    private volatile int[] pendingSettings;
    private volatile boolean active, closed;
    volatile boolean playing;
    volatile int chanceOffset, bridge;
    volatile int rate, bufferFrames, underruns, p99Micros, deadlineMisses;
    volatile boolean fast;
    volatile String error = "";
    private final long[] published = new long[6];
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

    void change(Pattern pattern) { pendingSettings = pattern.values.clone(); }
    void playPad(int lane) { pads.getAndUpdate(mask -> mask | (1 << lane)); }
    void foreground(boolean enabled) {
        if (!enabled) {
            playing = false;
            pads.set(0);
            chanceOffset = 0;
            bridge = 0;
        }
        active = enabled;
        LockSupport.unpark(worker);
    }
    void close() {
        closed = true;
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
        long[][] history = new long[HISTORY][6];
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
        int[] histogram = new int[81];
        int measured = 0;
        long window = System.nanoTime();
        int lastTunedUnderruns = 0;
        long playbackEpoch = 0, previousHead = 0;
        long peakNs = 0;
        Log.i(TAG, "Started rate=" + rate + " burstHint=" + systemBurst + " buffer="
            + bufferFrames + " capacity=" + capacity + " prime=" + primed + " fast=" + fast);
        while (active && !closed) {
            int[] settings = pendingSettings;
            if (settings != applied) {
                configure(handle, settings);
                applied = settings;
            }
            long[] display = history[blocks % HISTORY];
            long then = System.nanoTime();
            render(handle, pcm, playing, pads.getAndSet(0), chanceOffset, bridge, display);
            long elapsed = System.nanoTime() - then;
            peakNs = Math.max(peakNs, elapsed);
            histogram[(int) Math.min(histogram.length - 1, elapsed / 50_000)]++;
            ++measured;
            if (elapsed > 1_000_000_000L * BLOCK / rate) ++deadlineMisses;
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
                        + " tick=" + (display[0] & 0xffffffffL) + " pending=" + display[1]);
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
