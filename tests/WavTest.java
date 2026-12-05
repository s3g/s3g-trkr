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
        System.out.println("TRKR WAV input checks passed");
    }
}
