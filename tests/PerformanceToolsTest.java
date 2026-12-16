package com.s3g.trkr;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class PerformanceToolsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        List<Integer> cc = new ArrayList<>();
        TrkrMidiInput.Reader reader = new TrkrMidiInput.Reader((key, value) -> { cc.add(key); cc.add(value); });
        reader.accept(new byte[]{(byte) 0xb2, 74}, 0, 2);
        reader.accept(new byte[]{(byte) 0xf8, 127, 12, 64, 123, 0, (byte) 0x92, 51, 99}, 0, 9);
        check(cc.equals(Arrays.asList(2 * 128 + 74, 127, 2 * 128 + 12, 64)),
            "split CCs, running status and realtime bytes decode without treating notes or channel mode as controls");

        check(TrkrMidiMap.Target.decode("5:-1:-1:-1:0") == null
                && TrkrMidiMap.Target.decode("4:-1:-1:-1:26") == null
                && TrkrMidiMap.Target.decode("2:0:-1:-1:3") == null,
            "retired pad controls cannot bind to a live MIDI target");
        Pattern pattern = new Pattern();
        TrkrMidiMap.Target key = TrkrMidiMap.Target.decode("6:2:-1:-1:0");
        check(key != null && key.apply(pattern, 64) && pattern.send(2, MixEffects.KEY_SEND) == 50,
            "new MIDI key-weight binding adjusts one lane");
        TrkrMidiMap.Target level = TrkrMidiMap.Target.decode("0:0:-1:-1:0");
        check(level != null && level.apply(pattern, 64) && pattern.level(0) == 50 && !level.apply(pattern, 64),
            "a learned mixer target scales and suppresses identical repeats");
        TrkrMidiMap.Target cutoff = TrkrMidiMap.Target.decode("3:0:0:-1:" + VoicePatch.CUTOFF);
        check(cutoff != null && cutoff.apply(pattern, 0) && pattern.voice(0, 0, VoicePatch.CUTOFF) == VoicePatch.min(VoicePatch.CUTOFF),
            "a learned engine control uses the patch's actual range");
        pattern.setGroup(0, 0, LowformPatch.MODEL);
        check(!cutoff.apply(pattern, 127) && TrkrMidiMap.Target.decode("3:0:0:-1:30000") == null,
            "engine-specific mappings stay inactive for another engine and reject unknown fields");
        check(TrkrMidiMap.Target.decode("3:0:" + Pattern.GRAIN_MODEL + ":-1:" + VoicePatch.GRAIN_SIZE) != null,
            "legacy controls on expanded sample engine pages remain learnable and recallable");

        short[] pcm = {1, -2, 32767, -32768, 2048, -1024};
        ResampleTake take = new ResampleTake(done -> { });
        check(take.append(pcm, 96000) && !take.append(pcm, 48000), "a rate change ends a take at its original rate");
        File file = File.createTempFile("trkr-resample-", ".wav");
        try {
            take.write(file);
            Wav wav = Wav.read(new FileInputStream(file));
            check(wav.sourceRate == 96000 && wav.sourceFrames == 3 && Arrays.equals(wav.stereo, pcm),
                "the capture reloads as a stereo WAV with the original PCM and rate");
        } finally {
            java.nio.file.Files.delete(file.toPath());
        }
        System.out.println("TRKR MIDI CC framing, target ranges and stereo resample checks passed");
    }
}
