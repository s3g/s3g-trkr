package com.s3g.trkr;

/** Windowed stereo FFT over the final PCM. Used only by the UI thread. */
final class MixSpectrum {
    static final int BANDS = 144;
    static final float LOW_DB = -90;
    private static final double LOW_HZ = 20, HIGH_HZ = 20000, FREQUENCY_RATIO = HIGH_HZ / LOW_HZ;
    final float[] left = new float[BANDS], right = new float[BANDS];
    private final double[] re = new double[MixMeterFeed.MAX_WINDOW], im = new double[MixMeterFeed.MAX_WINDOW];
    private final double[] hann = new double[MixMeterFeed.MAX_WINDOW];
    private final double[] cosine = new double[MixMeterFeed.MAX_WINDOW / 2], sine = new double[cosine.length];
    private final double[] leftPower = new double[cosine.length + 1], rightPower = new double[leftPower.length];
    private final int[] reverse = new int[MixMeterFeed.MAX_WINDOW];
    private final double[] bandEdge = new double[BANDS + 1];
    private int length, rate;
    int leftPeak, rightPeak, leftRms, rightRms;

    static float frequencyPosition(double hz) {
        return (float) (Math.log(hz / LOW_HZ) / Math.log(FREQUENCY_RATIO));
    }

    private void prepare(int frames, int sampleRate) {
        if (length != frames) {
            int bits = Integer.numberOfTrailingZeros(frames);
            for (int i = 0; i < frames; ++i) {
                reverse[i] = Integer.reverse(i) >>> (32 - bits);
                hann[i] = .5 - .5 * Math.cos(2 * Math.PI * i / frames);
            }
            for (int i = 0; i < frames / 2; ++i) {
                cosine[i] = Math.cos(-2 * Math.PI * i / frames);
                sine[i] = Math.sin(-2 * Math.PI * i / frames);
            }
        }
        for (int i = 0; i <= BANDS; ++i)
            bandEdge[i] = LOW_HZ * Math.pow(FREQUENCY_RATIO, i / (double) BANDS) * frames / sampleRate;
        length = frames;
        rate = sampleRate;
    }

    void analyze(MixMeterFeed.Window input) {
        int frames = input.frames;
        if (frames != length || input.rate != rate) prepare(frames, input.rate);
        leftPeak = rightPeak = 0;
        double leftEnergy = 0, rightEnergy = 0;
        for (int i = 0; i < frames; ++i) {
            int l = input.pcm[2 * i], r = input.pcm[2 * i + 1];
            leftPeak = Math.max(leftPeak, Math.abs(l));
            rightPeak = Math.max(rightPeak, Math.abs(r));
            leftEnergy += (double) l * l;
            rightEnergy += (double) r * r;
            double scale = hann[i] / 32768.0;
            re[reverse[i]] = l * scale;
            im[reverse[i]] = r * scale;
        }
        leftRms = (int) Math.sqrt(leftEnergy / frames);
        rightRms = (int) Math.sqrt(rightEnergy / frames);

        for (int step = 2; step <= frames; step *= 2) {
            int half = step / 2, stride = frames / step;
            for (int start = 0; start < frames; start += step) {
                for (int i = 0; i < half; ++i) {
                    int a = start + i, b = a + half, twiddle = i * stride;
                    double r = cosine[twiddle] * re[b] - sine[twiddle] * im[b];
                    double j = sine[twiddle] * re[b] + cosine[twiddle] * im[b];
                    re[b] = re[a] - r;
                    im[b] = im[a] - j;
                    re[a] += r;
                    im[a] += j;
                }
            }
        }

        // One complex FFT contains the two real transforms. Unpack each
        // channel before taking magnitudes so antiphase audio stays visible.
        int nyquist = frames / 2;
        double scale = 4.0 / frames;
        leftPower[0] = square(re[0] * scale * .5);
        rightPower[0] = square(im[0] * scale * .5);
        for (int i = 1; i <= nyquist; ++i) {
            int mirror = frames - i;
            double gain = scale * (i == nyquist ? .25 : .5);
            leftPower[i] = square(gain * (re[i] + re[mirror])) + square(gain * (im[i] - im[mirror]));
            rightPower[i] = square(gain * (im[i] + im[mirror])) + square(gain * (re[mirror] - re[i]));
        }
        for (int i = 0; i < BANDS; ++i) {
            left[i] = bandDb(leftPower, i, nyquist);
            right[i] = bandDb(rightPower, i, nyquist);
        }
    }

    private float bandDb(double[] power, int band, int limit) {
        double low = bandEdge[band], high = bandEdge[band + 1];
        double peak = Math.max(powerAt(power, low, limit), powerAt(power, high, limit));
        for (int k = (int) Math.ceil(low); k < high && k <= limit; ++k)
            peak = Math.max(peak, power[k]);
        return peak <= 1e-9 ? LOW_DB : (float) Math.min(0, 10 * Math.log10(peak));
    }

    private static double powerAt(double[] power, double bin, int limit) {
        int lower = (int) bin;
        if (bin > limit) return 0;
        if (lower == limit) return power[limit];
        return power[lower] + (power[lower + 1] - power[lower]) * (bin - lower);
    }

    private static double square(double value) { return value * value; }
}
