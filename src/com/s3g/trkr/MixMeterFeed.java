package com.s3g.trkr;

import java.util.concurrent.atomic.AtomicReference;

/** Passes windows of played PCM from the audio writer to the display without waiting on it. */
final class MixMeterFeed {
    static final int MAX_WINDOW = 8192;
    static final int UPDATES_PER_SECOND = 40;

    static final class Window {
        final short[] pcm = new short[2 * MAX_WINDOW];
        int rate, frames, hopFrames, generation, stream, column;
        long serial;
    }

    private final int blockFrames;
    private final short[][] history;
    // Each thread owns one buffer. Atomic exchange transfers ownership of the third.
    private final AtomicReference<Window> ready = new AtomicReference<>(new Window());
    private Window writing = new Window(), reading = new Window();
    private long published, consumed;
    private int stream, generation, firstBlock, lastColumn;

    MixMeterFeed(int blockFrames, int historyBlocks) {
        this.blockFrames = blockFrames;
        history = new short[historyBlocks][2 * blockFrames];
    }

    void newStream() {
        ++stream;
        generation = 0;
    }

    void capture(int generation, int block, short[] pcm) {
        if (this.generation != generation) {
            this.generation = generation;
            firstBlock = block;
            lastColumn = -1;
        }
        System.arraycopy(pcm, 0, history[block % history.length], 0, 2 * blockFrames);
    }

    void publish(int rate, int heard, int rendered) {
        int frames = Math.min(MAX_WINDOW, Integer.highestOneBit(Math.max(2048, rate / 10)));
        int windowBlocks = (frames + blockFrames - 1) / blockFrames;
        int hop = Math.max(1, Math.round(rate / (float) (blockFrames * UPDATES_PER_SECOND)));
        int firstEnd = firstBlock + windowBlocks - 1;
        if (heard < firstEnd) return;
        int column = (heard - firstEnd) / hop;
        if (column <= lastColumn) return;
        int end = firstEnd + column * hop;
        int start = end + 1 - windowBlocks;
        if (start < rendered - history.length) return;

        // The first block may contain more frames than needed for the FFT.
        int source = windowBlocks * blockFrames - frames;
        int samples = 0;
        for (int block = start; block <= end; ++block) {
            int count = 2 * (blockFrames - source);
            System.arraycopy(history[block % history.length], 2 * source, writing.pcm, samples, count);
            samples += count;
            source = 0;
        }
        writing.frames = frames;
        writing.rate = rate;
        writing.hopFrames = hop * blockFrames;
        writing.generation = generation;
        writing.stream = stream;
        writing.column = column;
        writing.serial = ++published;
        lastColumn = column;
        writing = ready.getAndSet(writing);
    }

    // The returned window is owned by the UI until its next poll.
    Window poll(int expectedGeneration) {
        reading = ready.getAndSet(reading);
        if (reading.serial <= consumed) return null;
        consumed = reading.serial;
        return reading.generation == expectedGeneration ? reading : null;
    }
}
