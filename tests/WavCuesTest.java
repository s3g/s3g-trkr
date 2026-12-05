package com.s3g.trkr;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class WavCuesTest {
    private static ByteBuffer tag(ByteBuffer out, String key) {
        return out.put(key.getBytes(StandardCharsets.US_ASCII));
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        ByteBuffer wav = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        tag(wav, "RIFF").putInt(56);
        tag(wav, "WAVE");
        tag(wav, "fmt ").putInt(16).putShort((short) 1).putShort((short) 1)
            .putInt(48000).putInt(96000).putShort((short) 2).putShort((short) 16);
        tag(wav, "JUNK").putInt(3).put(new byte[]{1, 2, 3, 4});
        tag(wav, "data").putInt(8).putShort((short) -700).putShort((short) 420)
            .putShort((short) 1600).putShort((short) 77);
        byte[] source = wav.array();
        check(WavCues.read(source, 4).isEmpty(), "plain WAV has no marker map");

        List<WavCues.Cue> map = Arrays.asList(new WavCues.Cue(0, "Start"), new WavCues.Cue(2, "Snare"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        WavCues.write(source, output, map, 4);
        byte[] marked = output.toByteArray();
        check(Arrays.equals(source, Arrays.copyOf(marked, source.length)) == false, "RIFF size changes");
        check(Arrays.equals(Arrays.copyOfRange(source, 8, source.length), Arrays.copyOfRange(marked, 8, source.length)),
            "original fmt, PCM, unknown chunk and padding bytes are identical");
        check(Wav.read(new ByteArrayInputStream(marked)).stereo[5] == 1600, "marked WAV still decodes as PCM");
        List<WavCues.Cue> cues = WavCues.read(marked, 4);
        check(cues.size() == 2 && cues.get(0).name.equals("Start") && cues.get(1).frame == 2
            && cues.get(1).name.equals("Snare"), "cue and label chunks round-trip");

        output.reset();
        WavCues.write(marked, output, Arrays.asList(new WavCues.Cue(0, ""), new WavCues.Cue(3, "Hat")), 4);
        cues = WavCues.read(output.toByteArray(), 4);
        check(cues.size() == 2 && cues.get(0).name.isEmpty() && cues.get(1).frame == 3
            && cues.get(1).name.equals("Hat"), "rewriting replaces old markers and labels");
        check(VoicePatch.dragValue(VoicePatch.BEND, 30, 0) == 30
            && VoicePatch.dragValue(VoicePatch.BEND, 30, .1f) > 30
            && VoicePatch.dragValue(VoicePatch.CUTOFF, 3900, -.2f) < 3900
            && VoicePatch.dragValue(VoicePatch.FM_DECAY, 44, 5f) == 1500, "direct edits keep ranges and scale");
        System.out.println("TRKR WAV cue labels, PCM preservation and direct parameter editing checks passed");
    }
}
