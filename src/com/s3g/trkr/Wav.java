package com.s3g.trkr;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

final class Wav {
    final int rate;
    final short[] stereo;

    private Wav(int rate, short[] stereo) { this.rate = rate; this.stereo = stereo; }

    static Wav read(InputStream from) throws IOException {
        if (from == null) throw new IOException("Cannot open audio");
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(from))) {
            if (input.readInt() != 0x52494646) throw new IOException("Choose a PCM WAV file");
            long remaining = Integer.toUnsignedLong(littleInt(input));
            if (remaining < 4 || input.readInt() != 0x57415645)
                throw new IOException("Choose a PCM WAV file");
            remaining -= 4;
            int rate = 0, channels = 0;
            while (remaining >= 8) {
                int id = input.readInt();
                long size = Integer.toUnsignedLong(littleInt(input));
                remaining -= 8;
                long padded = size + (size & 1);
                if (padded > remaining) throw new EOFException("Incomplete WAV");
                if (id == 0x666d7420) {
                    if (size < 16) throw new IOException("Incomplete WAV format");
                    int format = littleShort(input);
                    channels = littleShort(input);
                    rate = littleInt(input);
                    littleInt(input);
                    int align = littleShort(input);
                    int bits = littleShort(input);
                    if (format != 1 || bits != 16 || channels < 1 || channels > 2
                        || align != 2 * channels || rate < 8000 || rate > 96000)
                        throw new IOException("Use a mono or stereo 16-bit PCM WAV");
                    skip(input, padded - 16);
                } else if (id == 0x64617461) {
                    if (channels == 0 || size % (2 * channels) != 0)
                        throw new IOException("Invalid WAV sample data");
                    long frames = size / (2 * channels);
                    if (frames < 1 || frames > 30L * rate)
                        throw new IOException("WAV must be at most 30 seconds");
                    short[] stereo = new short[(int) frames * 2];
                    for (int i = 0; i < stereo.length; i += 2) {
                        stereo[i] = (short) littleShort(input);
                        stereo[i + 1] = channels == 1 ? stereo[i] : (short) littleShort(input);
                    }
                    return new Wav(rate, stereo);
                } else {
                    skip(input, padded);
                }
                remaining -= padded;
            }
        }
        throw new IOException("No WAV sample data");
    }

    private static int littleShort(DataInputStream in) throws IOException {
        return Short.toUnsignedInt(Short.reverseBytes(in.readShort()));
    }

    private static int littleInt(DataInputStream in) throws IOException {
        return Integer.reverseBytes(in.readInt());
    }

    private static void skip(DataInputStream in, long bytes) throws IOException {
        while (bytes > 0) {
            long skipped = in.skip(bytes);
            if (skipped == 0) { in.readByte(); skipped = 1; }
            bytes -= skipped;
        }
    }
}
