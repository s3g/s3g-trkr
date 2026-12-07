package com.s3g.trkr;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

final class Wav {
    static final int PLAYBACK_RATE = 48_000;
    static final int MAX_FILE_BYTES = 32 * 1024 * 1024;
    final int rate;
    final short[] stereo;
    final int sourceRate, sourceFrames;

    private Wav(int rate, short[] stereo, int sourceRate, int sourceFrames) {
        this.rate = rate;
        this.stereo = stereo;
        this.sourceRate = sourceRate;
        this.sourceFrames = sourceFrames;
    }

    static Wav read(InputStream from) throws IOException { return read(from, 0); }

    static Wav read(InputStream from, int playbackRate) throws IOException {
        if (from == null) throw new IOException("Cannot open audio");
        try (DataInputStream input = new DataInputStream(new BufferedInputStream(from))) {
            if (input.readInt() != 0x52494646) throw new IOException("Choose a PCM WAV file");
            long remaining = Integer.toUnsignedLong(littleInt(input));
            if (remaining < 4 || input.readInt() != 0x57415645)
                throw new IOException("Choose a PCM WAV file");
            remaining -= 4;
            int rate = 0, channels = 0, bits = 0, format = 0, align = 0;
            while (remaining >= 8) {
                int id = input.readInt();
                long size = Integer.toUnsignedLong(littleInt(input));
                remaining -= 8;
                long padded = size + (size & 1);
                if (padded > remaining) throw new EOFException("Incomplete WAV");
                if (id == 0x666d7420) {
                    if (size < 16) throw new IOException("Incomplete WAV format");
                    format = littleShort(input);
                    channels = littleShort(input);
                    rate = littleInt(input);
                    littleInt(input);
                    align = littleShort(input);
                    bits = littleShort(input);
                    int consumed = 16;
                    if (format == 0xfffe && size >= 40) {
                        skip(input, 8);
                        format = littleShort(input);
                        consumed = 26;
                    }
                    boolean pcm = format == 1 && (bits == 16 || bits == 24 || bits == 32);
                    if (!(pcm || format == 3 && bits == 32) || channels < 1 || channels > 2
                        || align != channels * (bits / 8) || rate < 8000 || rate > 96000)
                        throw new IOException("Use a mono or stereo PCM or float WAV");
                    skip(input, padded - consumed);
                } else if (id == 0x64617461) {
                    if (align == 0 || size % align != 0)
                        throw new IOException("Invalid WAV sample data");
                    long frames = size / align;
                    if (frames < 1 || frames > 30L * rate)
                        throw new IOException("WAV must be at most 30 seconds");
                    int target = playbackRate == 0 ? rate : playbackRate;
                    return new Wav(target, decode(input, format, bits, channels, (int) frames, rate, target),
                        rate, (int) frames);
                } else {
                    skip(input, padded);
                }
                remaining -= padded;
            }
        }
        throw new IOException("No WAV sample data");
    }

    private static short[] decode(DataInputStream in, int format, int bits, int channels,
                                  int frames, int rate, int target) throws IOException {
        if (rate == target) {
            short[] stereo = new short[frames * 2];
            for (int i = 0; i < stereo.length; i += 2) {
                stereo[i] = quantize(readValue(in, format, bits));
                stereo[i + 1] = channels == 1 ? stereo[i] : quantize(readValue(in, format, bits));
            }
            return stereo;
        }
        // Use NOUT's band-limited import conversion, with PCM16 quantization after filtering.
        int radius = (int) Math.ceil(32 * Math.max(1, rate / (double) target));
        int taps = radius * 2 + 1;
        float[] source = new float[(frames + radius * 2) * channels];
        int offset = radius * channels, end = offset + frames * channels;
        for (int i = offset; i < end; ++i) source[i] = readValue(in, format, bits);
        for (int i = 0; i < offset; i += channels) System.arraycopy(source, offset, source, i, channels);
        for (int i = end; i < source.length; i += channels) System.arraycopy(source, end - channels, source, i, channels);
        int divisor = gcd(rate, target), inputStep = rate / divisor, outputStep = target / divisor;
        int phases = Math.min(outputStep, 1024);
        float[] weights = coefficients(radius, phases, .96 * Math.min(1, target / (double) rate));
        int outputFrames = Math.max(1, (int) (((long) frames * target + rate / 2) / rate));
        short[] stereo = new short[outputFrames * 2];
        long position = 0;
        for (int out = 0; out < stereo.length; out += 2, position += inputStep) {
            int at = (int) (position / outputStep) * channels;
            int phase = (int) ((position % outputStep * phases + outputStep / 2) / outputStep);
            float left = 0, right = 0;
            for (int tap = phase * taps, last = tap + taps; tap < last; ++tap, at += channels) {
                left += source[at] * weights[tap];
                if (channels == 2) right += source[at + 1] * weights[tap];
            }
            stereo[out] = quantize(left);
            stereo[out + 1] = channels == 1 ? stereo[out] : quantize(right);
        }
        return stereo;
    }

    private static float[] coefficients(int radius, int phases, double cutoff) {
        int taps = radius * 2 + 1;
        float[] weights = new float[(phases + 1) * taps];
        for (int phase = 0; phase <= phases; ++phase) {
            double fraction = (double) phase / phases, sum = 0;
            int row = phase * taps;
            for (int tap = 0; tap < taps; ++tap) {
                double distance = tap - radius - fraction;
                if (Math.abs(distance) >= radius) continue;
                double angle = Math.PI * distance / radius;
                double window = .42 + .5 * Math.cos(angle) + .08 * Math.cos(2 * angle);
                double sinc = distance == 0 ? cutoff : Math.sin(Math.PI * cutoff * distance) / (Math.PI * distance);
                sum += weights[row + tap] = (float) (window * sinc);
            }
            for (int tap = 0; tap < taps; ++tap) weights[row + tap] /= (float) sum;
        }
        return weights;
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int remainder = a % b;
            a = b;
            b = remainder;
        }
        return a;
    }

    private static float readValue(DataInputStream in, int format, int bits) throws IOException {
        if (bits == 16) return (short) littleShort(in);
        if (bits == 24) {
            int low = in.readUnsignedByte();
            return (short) littleShort(in) + low * (1f / 256);
        }
        int word = littleInt(in);
        if (format == 1) return word * (1f / 65536);
        float value = Float.intBitsToFloat(word);
        return Float.isNaN(value) ? 0 : Math.max(-1f, Math.min(1f, value)) * 32768f;
    }

    private static short quantize(float value) {
        return (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(value)));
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
