package com.s3g.trkr;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

public final class WavTest {
    private static byte[] fixture(int channels, int bits, short... values) {
        ByteBuffer bytes = ByteBuffer.allocate(56 + values.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        tag(bytes, "RIFF");
        bytes.putInt(bytes.capacity() - 8);
        tag(bytes, "WAVE");
        tag(bytes, "JUNK");
        bytes.putInt(3).put(new byte[]{1, 2, 3, 0});
        tag(bytes, "fmt ");
        bytes.putInt(16).putShort((short) 1).putShort((short) channels);
        bytes.putInt(48000).putInt(48000 * channels * 2).putShort((short) (channels * 2)).putShort((short) bits);
        tag(bytes, "data");
        bytes.putInt(values.length * 2);
        for (short value : values) bytes.putShort(value);
        return bytes.array();
    }

    private static void tag(ByteBuffer bytes, String tag) {
        bytes.put(tag.getBytes(StandardCharsets.US_ASCII));
    }

    private static Wav read(byte[] bytes) throws IOException {
        return Wav.read(new ByteArrayInputStream(bytes));
    }

    private static byte[] wavData(int rate, int format, int bits, int channels, byte[] pcm) {
        ByteBuffer bytes = ByteBuffer.allocate(44 + pcm.length + (pcm.length & 1)).order(ByteOrder.LITTLE_ENDIAN);
        tag(bytes, "RIFF");
        bytes.putInt(bytes.capacity() - 8);
        tag(bytes, "WAVE");
        tag(bytes, "fmt ");
        int align = channels * bits / 8;
        bytes.putInt(16).putShort((short) format).putShort((short) channels);
        bytes.putInt(rate).putInt(rate * align).putShort((short) align).putShort((short) bits);
        tag(bytes, "data");
        bytes.putInt(pcm.length).put(pcm);
        return bytes.array();
    }

    private static void importConversion() throws IOException {
        byte[] integers = {0, 0, 64, 0, 0, (byte) 192};
        byte[] source = wavData(44_100, 1, 24, 2, integers);
        Wav wave = Wav.read(new ByteArrayInputStream(source), 48_000);
        if (wave.rate != 48_000 || wave.sourceRate != 44_100 || wave.sourceFrames != 1
                || !Arrays.equals(wave.stereo, new short[]{16_384, -16_384}))
            throw new AssertionError("PCM24 conversion retains stereo and source frame coordinates");
        byte[] floats = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
            .putFloat(0.25f).putFloat(Float.NaN).putFloat(-2f).array();
        wave = read(wavData(48_000, 3, 32, 1, floats));
        if (!Arrays.equals(wave.stereo, new short[]{8192, 8192, 0, 0, -32768, -32768}))
            throw new AssertionError("Float WAV quantization");

        ByteBuffer signal = ByteBuffer.allocate(960 * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < 960; ++i) {
            signal.putShort((short) Math.round(12000 * Math.sin(2 * Math.PI * i / 48.0)));
            signal.putShort((short) Math.round(12000 * Math.sin(2 * Math.PI * i * 3 / 8.0)));
        }
        wave = Wav.read(new ByteArrayInputStream(wavData(96_000, 1, 16, 2, signal.array())), 48_000);
        if (wave.stereo.length != 960 || wave.sourceFrames != 960)
            throw new AssertionError("96-to-48 kHz conversion preserves duration");
        int low = 0, high = 0;
        for (int i = 60; i < 420; ++i) {
            low = Math.max(low, Math.abs(wave.stereo[i * 2]));
            high = Math.max(high, Math.abs(wave.stereo[i * 2 + 1]));
        }
        if (low < 11_800 || high > 24) throw new AssertionError("Conversion preserves the passband and filters aliasing");
    }

    private static void reject(byte[] bytes) throws IOException {
        try { read(bytes); }
        catch (IOException expected) { return; }
        throw new AssertionError("Invalid WAV was accepted");
    }

    public static void main(String[] args) throws IOException {
        byte[] mono = fixture(1, 16, (short) 32767, (short) -32768);
        Wav decoded = read(mono);
        if (decoded.rate != 48000 ||
            !Arrays.equals(decoded.stereo, new short[]{32767, 32767, -32768, -32768}))
            throw new AssertionError("Mono expansion");
        decoded = read(fixture(2, 16, (short) 100, (short) -50));
        if (!Arrays.equals(decoded.stereo, new short[]{100, -50}))
            throw new AssertionError("Stereo channels");
        reject(Arrays.copyOf(mono, mono.length - 1));
        reject(fixture(1, 24, (short) 0));
        reject(fixture(2, 16, (short) 0));
        importConversion();
        System.out.println("TRKR WAV decode, output-rate conversion and anti-aliasing checks passed");
    }
}
