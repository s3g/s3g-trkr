package com.s3g.trkr;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;

/** A timed XY path shared by the display and the audio worker. */
final class FxGesture {
    static final int MAX_MS = 30_000;
    private static final int MIN_MS = 140, STEP_MS = 8, RETURN_MS = 24;
    private static final int CAPACITY = MAX_MS / STEP_MS + 1;
    final int duration;
    private final int[] points;

    private FxGesture(int duration, int[] points) {
        this.duration = duration;
        this.points = points;
    }

    static int pack(int x, int y) { return x < 0 ? -1 : (x << 10) | y; }
    static int x(int point) { return point >> 10; }
    static int y(int point) { return point < 0 ? -1 : point & 1023; }

    enum Direction {
        FWD, REV, PALINDROME;

        private static final Direction[] OPTIONS = values();

        static Direction saved(int value) { return value >= 0 && value < OPTIONS.length ? OPTIONS[value] : FWD; }
        Direction next() { return OPTIONS[(ordinal() + 1) % OPTIONS.length]; }

        int period(int duration) { return this == PALINDROME ? 2 * duration : duration; }

        private boolean backward(int phase, int duration) {
            return this == REV || (this == PALINDROME && phase >= duration);
        }

        int pathTime(int phase, int duration) {
            return backward(phase, duration) ? period(duration) - phase : phase;
        }

        int phaseFrom(Direction previous, int phase, int duration) {
            int time = previous.pathTime(phase, duration);
            int period = period(duration);
            if (this == REV || (this == PALINDROME && previous.backward(phase, duration)))
                return (period - time) % period;
            return time % period;
        }
    }

    static final class Take {
        private final long start;
        private final int[] points = new int[CAPACITY];
        private int last;

        Take(long start, int anchor) {
            this.start = start;
            points[0] = anchor;
        }

        int elapsed(long time) { return (int) Math.max(0, Math.min(MAX_MS, time - start)); }

        void move(int point, long time) {
            if (time < start) return;
            int at = Math.max(1, elapsed(time) / STEP_MS);
            if (at < last) return;
            int previous = points[last];
            for (int i = last + 1; i < at; ++i)
                points[i] = blend(previous, point, (float) (i - last) / (at - last));
            points[at] = point;
            last = at;
        }

        void beginTouch(long time) { hold(elapsed(time - STEP_MS) / STEP_MS); }

        private void hold(int at) {
            if (at <= last) return;
            Arrays.fill(points, last + 1, at + 1, points[last]);
            last = at;
        }

        FxGesture finish(long time) {
            int duration = Math.max(MIN_MS, elapsed(time));
            int end = duration / STEP_MS;
            hold(end);
            return new FxGesture(duration, Arrays.copyOf(points, end + 1));
        }
    }

    static final class Playback {
        private final FxGesture path;
        private final Direction direction;
        private final long start;
        private final long handoffAt;
        private final int handoffPoint;

        Playback(FxGesture path, Direction direction, long time, int phase) {
            this(path, direction, time, phase, -1);
        }

        private Playback(FxGesture path, Direction direction, long time, int phase, int handoffPoint) {
            this.path = path;
            this.direction = direction;
            start = time - phase;
            handoffAt = time;
            this.handoffPoint = handoffPoint;
        }

        int phase(long time) { return (int) (Math.max(0, time - start) % direction.period(path.duration)); }

        int point(long time) {
            int point = path.at(direction, phase(time));
            if (handoffPoint < 0 || time - handoffAt >= RETURN_MS) return point;
            float t = Math.max(0, time - handoffAt) / (float) RETURN_MS;
            return blend(handoffPoint, point, smoothstep(t));
        }

        Playback redirect(Direction next, long time) {
            int phase = next.phaseFrom(direction, phase(time), path.duration);
            int current = point(time);
            // A direction change during the wrap can land off the recorded path.
            int handoff = current == path.at(next, phase) ? -1 : current;
            return new Playback(path, next, time, phase, handoff);
        }
    }

    private int at(Direction direction, int phase) {
        int point = sample(direction.pathTime(phase, duration));
        if (direction == Direction.PALINDROME) return point;
        // Close an open path over the last few milliseconds without extending its period.
        int seam = Math.min(RETURN_MS, duration / 8);
        float t = (phase - (duration - seam)) / (float) seam;
        int wrap = direction == Direction.REV ? points.length - 1 : 0;
        return t > 0 ? blend(point, points[wrap], smoothstep(t)) : point;
    }

    private int sample(int time) {
        int index = time / STEP_MS;
        int point = points[index];
        return index + 1 < points.length
            ? blend(point, points[index + 1], (time % STEP_MS) / (float) STEP_MS) : point;
    }

    private static float smoothstep(float t) { return t * t * (3 - 2 * t); }

    private static int blend(int from, int to, float t) {
        int x = Math.round(x(from) + t * (x(to) - x(from)));
        int y = Math.round(y(from) + t * (y(to) - y(from)));
        return pack(x, y);
    }

    String encode() {
        ByteBuffer bytes = ByteBuffer.allocate(Integer.BYTES * (1 + points.length));
        bytes.putInt(duration);
        for (int point : points) bytes.putInt(point);
        return Base64.getEncoder().encodeToString(bytes.array());
    }

    static FxGesture decode(String data) {
        if (data.isEmpty() || data.length() > 4 * ((Integer.BYTES * (1 + CAPACITY) + 2) / 3)) return null;
        byte[] raw;
        try { raw = Base64.getDecoder().decode(data); }
        catch (IllegalArgumentException malformed) { return null; }
        if (raw.length < Integer.BYTES) return null;
        ByteBuffer bytes = ByteBuffer.wrap(raw);
        int duration = bytes.getInt();
        int count = duration / STEP_MS + 1;
        if (duration < MIN_MS || duration > MAX_MS || bytes.remaining() != Integer.BYTES * count) return null;
        int[] points = new int[count];
        for (int i = 0; i < count; ++i) {
            int point = bytes.getInt();
            if (point < 0 || x(point) > FxZones.SIZE || y(point) > FxZones.SIZE) return null;
            points[i] = point;
        }
        return new FxGesture(duration, points);
    }
}
