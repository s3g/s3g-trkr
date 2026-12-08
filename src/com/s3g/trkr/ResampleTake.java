package com.s3g.trkr;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.function.Consumer;

/** A bounded stereo capture. The audio worker only copies PCM into its buffer. */
final class ResampleTake {
    private static final int MAX_RATE = 96_000, MAX_SECONDS = 30;
    private final short[] samples = new short[MAX_RATE * MAX_SECONDS * 2];
    final Consumer<ResampleTake> complete;
    volatile boolean stopping;
    private int rate, size;

    ResampleTake(Consumer<ResampleTake> complete) { this.complete = complete; }

    boolean append(short[] pcm, int sampleRate) {
        if (stopping || sampleRate < 8000 || sampleRate > MAX_RATE) return false;
        if (rate == 0) rate = sampleRate;
        if (rate != sampleRate) return false;
        int limit = rate * MAX_SECONDS * 2;
        int copy = Math.min(limit - size, pcm.length);
        System.arraycopy(pcm, 0, samples, size, copy);
        size += copy;
        return size < limit;
    }

    boolean empty() { return size == 0; }

    void write(File file) throws IOException {
        if (empty()) throw new IOException("No audio was captured.");
        int bytes = size * Short.BYTES;
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
            out.writeBytes("RIFF");
            out.writeInt(Integer.reverseBytes(36 + bytes));
            out.writeBytes("WAVEfmt ");
            out.writeInt(Integer.reverseBytes(16));
            out.writeShort(Short.reverseBytes((short) 1));
            out.writeShort(Short.reverseBytes((short) 2));
            out.writeInt(Integer.reverseBytes(rate));
            out.writeInt(Integer.reverseBytes(rate * 4));
            out.writeShort(Short.reverseBytes((short) 4));
            out.writeShort(Short.reverseBytes((short) 16));
            out.writeBytes("data");
            out.writeInt(Integer.reverseBytes(bytes));
            byte[] buffer = new byte[8192];
            for (int at = 0; at < size;) {
                int count = Math.min(buffer.length / 2, size - at);
                for (int i = 0; i < count; ++i) {
                    short sample = samples[at + i];
                    buffer[2 * i] = (byte) sample;
                    buffer[2 * i + 1] = (byte) (sample >> 8);
                }
                out.write(buffer, 0, count * 2);
                at += count;
            }
        }
    }
}
