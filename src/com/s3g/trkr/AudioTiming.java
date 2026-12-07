package com.s3g.trkr;

import java.util.Arrays;

final class AudioTiming {
    static final long WINDOW_NS = 5_000_000_000L;

    private static int micros(long nanos) { return (int) Math.min(Integer.MAX_VALUE, (nanos + 999) / 1000); }

    private static final class Histogram {
        private static final int BUCKET_NS = 50_000;
        private final int[] bins = new int[201];
        private int count;
        private long peak;

        void add(long ns) {
            bins[(int) Math.min(bins.length - 1, ns / BUCKET_NS)]++;
            ++count;
            peak = Math.max(peak, ns);
        }

        int percentile(int perThousand) {
            int accumulated = 0;
            for (int i = 0; i < bins.length - 1; ++i) {
                accumulated += bins[i];
                if (count > 0 && accumulated * 1000L >= (long) count * perThousand)
                    return (i + 1) * BUCKET_NS / 1000;
            }
            return micros(peak);
        }

        void reset() {
            Arrays.fill(bins, 0);
            count = 0;
            peak = 0;
        }
    }

    private static final class Updates {
        int count;
        long total, peak;
        void add(long ns) { ++count; total += ns; peak = Math.max(peak, ns); }
        void reset() { count = 0; total = peak = 0; }
    }

    static final class Snapshot {
        final long stamp, frames, windowNs;
        final int rate, channels, bufferFrames, queueFrames, underruns;
        final boolean fast, fallback;
        final String route;
        final int renderP99, renderP999, renderMax, feedP99, feedP999, feedMax, writeP99, writeMax;
        final int renderMisses, feedMisses, fullUpdates, mixUpdates, fullMax, mixMax;
        final long fullTotalNs, mixTotalNs;

        Snapshot(AudioTiming window, long now, int rate, int channels, int bufferFrames, int queueFrames,
                 int underruns, boolean fast, boolean fallback, String route) {
            stamp = now;
            frames = window.frames;
            windowNs = now - window.started;
            this.rate = rate;
            this.channels = channels;
            this.bufferFrames = bufferFrames;
            this.queueFrames = queueFrames;
            this.underruns = underruns;
            this.fast = fast;
            this.fallback = fallback;
            this.route = route;
            renderP99 = window.render.percentile(990);
            renderP999 = window.render.percentile(999);
            renderMax = micros(window.render.peak);
            feedP99 = window.feed.percentile(990);
            feedP999 = window.feed.percentile(999);
            feedMax = micros(window.feed.peak);
            writeP99 = window.write.percentile(990);
            writeMax = micros(window.write.peak);
            renderMisses = window.renderMisses;
            feedMisses = window.feedMisses;
            fullUpdates = window.full.count;
            mixUpdates = window.mix.count;
            fullMax = micros(window.full.peak);
            mixMax = micros(window.mix.peak);
            fullTotalNs = window.full.total;
            mixTotalNs = window.mix.total;
        }
    }

    private final Histogram render = new Histogram(), feed = new Histogram(), write = new Histogram();
    private final Updates full = new Updates(), mix = new Updates();
    private final long blockBudget;
    private long started, frames;
    private int feedMisses, renderMisses;

    AudioTiming(int rate, int blockFrames) {
        started = System.nanoTime();
        blockBudget = 1_000_000_000L * blockFrames / rate;
    }

    void settings(boolean compact, long duration) { (compact ? mix : full).add(duration); }

    boolean block(int blockFrames, long renderNs, long feedNs, long writeNs) {
        frames += blockFrames;
        render.add(renderNs);
        feed.add(feedNs);
        write.add(writeNs);
        if (feedNs > blockBudget) ++feedMisses;
        if (renderNs <= blockBudget) return false;
        ++renderMisses;
        return true;
    }

    boolean ready(long now) { return now - started >= WINDOW_NS; }

    Snapshot snapshot(long now, int rate, int channels, int bufferFrames, int queueFrames, int underruns,
                      boolean fast, boolean fallback, String route) {
        Snapshot snapshot = new Snapshot(this, now, rate, channels, bufferFrames, queueFrames, underruns, fast, fallback, route);
        started = now;
        frames = 0;
        renderMisses = feedMisses = 0;
        render.reset();
        feed.reset();
        write.reset();
        full.reset();
        mix.reset();
        return snapshot;
    }
}
