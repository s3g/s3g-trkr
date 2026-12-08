package com.s3g.trkr;

final class MixSpectrumTest {
    private static final int BLOCK = 192, GENERATION = 6;

    public static void main(String[] args) {
        verifyFft(48000, 4096);
        verifyFft(96000, 8192);
        verifyPlayedWindow(48000, 4096);
        verifyPlayedWindow(96000, 8192);
        System.out.println("TRKR stereo FFT, levels, and played PCM window checks passed");
    }

    private static void verifyFft(int rate, int frames) {
        MixMeterFeed.Window signal = new MixMeterFeed.Window();
        signal.rate = rate;
        signal.frames = frames;
        MixSpectrum spectrum = new MixSpectrum();
        int leftBin = 87, rightBin = 170;
        fill(signal, leftBin, rightBin, false);
        spectrum.analyze(signal);
        checkTone(spectrum.left, leftBin * rate / (double) frames, -6.02f);
        checkTone(spectrum.right, rightBin * rate / (double) frames, -12.04f);
        check(spectrum.left[bandAt(rightBin * rate / (double) frames)] < -80
            && spectrum.right[bandAt(leftBin * rate / (double) frames)] < -80,
            "the overlaid channels stay separate");
        check(Math.abs(spectrum.leftRms - 11585) < 2 && Math.abs(spectrum.rightRms - 5792) < 2,
            "levels are measured from the unwindowed PCM");

        fill(signal, leftBin, leftBin, true);
        spectrum.analyze(signal);
        checkTone(spectrum.left, leftBin * rate / (double) frames, -6.02f);
        checkTone(spectrum.right, leftBin * rate / (double) frames, -6.02f);
        java.util.Arrays.fill(signal.pcm, (short) 0);
        spectrum.analyze(signal);
        check(spectrum.leftPeak == 0 && spectrum.rightPeak == 0, "silence clears both channel peaks");
        for (int i = 0; i < MixSpectrum.BANDS; ++i)
            check(spectrum.left[i] == MixSpectrum.LOW_DB && spectrum.right[i] == MixSpectrum.LOW_DB,
                "silence clears both spectra");
    }

    private static void fill(MixMeterFeed.Window signal, int leftBin, int rightBin, boolean antiphase) {
        for (int i = 0; i < signal.frames; ++i) {
            double phase = 2 * Math.PI * i / signal.frames;
            signal.pcm[2 * i] = (short) (16384 * Math.sin(leftBin * phase));
            signal.pcm[2 * i + 1] = antiphase ? (short) -signal.pcm[2 * i]
                : (short) (8192 * Math.sin(rightBin * phase));
        }
    }

    private static void checkTone(float[] bands, double frequency, float db) {
        int peak = 0;
        for (int i = 1; i < bands.length; ++i)
            if (bands[i] > bands[peak]) peak = i;
        check(Math.abs(peak - bandAt(frequency)) <= 1, "a known tone lands in its logarithmic frequency band");
        check(Math.abs(bands[peak] - db) < .02f, "Hann correction preserves a known amplitude in dBFS");
    }

    private static int bandAt(double hz) { return (int) (MixSpectrum.BANDS * MixSpectrum.frequencyPosition(hz)); }

    private static void verifyPlayedWindow(int rate, int frames) {
        MixMeterFeed feed = new MixMeterFeed(BLOCK, 128);
        short[] pcm = new short[2 * BLOCK];
        feed.newStream();
        int endOfPrevious = 0, snapshots = 0, stream = -1;
        for (int block = 0; block < 190; ++block) {
            for (int i = 0; i < BLOCK; ++i) {
                pcm[2 * i] = (short) (block * BLOCK + i);
                pcm[2 * i + 1] = (short) -pcm[2 * i];
            }
            feed.capture(GENERATION, block, pcm);
            int played = block - 20;
            feed.publish(rate, played, block + 1);
            MixMeterFeed.Window window = feed.poll(GENERATION);
            if (window == null) continue;
            ++snapshots;
            stream = window.stream;
            check(window.frames == frames && window.rate == rate, "the FFT window follows the output sample rate");
            int firstEndBlock = (frames + BLOCK - 1) / BLOCK - 1;
            int alignedEnd = firstEndBlock + window.column * window.hopFrames / BLOCK;
            int end = (alignedEnd + 1) * BLOCK;
            check(alignedEnd <= played && end > endOfPrevious, "only played audio is published at each hop");
            endOfPrevious = end;
            for (int i = 0; i < frames; ++i) {
                short sample = (short) (end - frames + i);
                check(window.pcm[2 * i] == sample && window.pcm[2 * i + 1] == (short) -sample,
                    "window contains contiguous interleaved PCM across ring wraparound");
            }
        }
        check(snapshots > 6, "publishes repeatedly even with 20 blocks queued to the device");
        feed.newStream();
        for (int i = 0; i < 70; ++i) feed.capture(GENERATION + 4, i, pcm);
        feed.publish(rate, 68, 70);
        MixMeterFeed.Window next = feed.poll(GENERATION + 4);
        check(next != null && next.stream != stream && next.generation == GENERATION + 4,
            "a reopened track starts a new timeline");
        check(feed.poll(GENERATION) == null, "the view never receives a snapshot from an old selection");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
