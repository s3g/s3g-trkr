package com.s3g.trkr;

/** NOUT's rounded field geometry over the existing square FX coordinates. */
final class FxZoneSurface {
    private static float perimeter(float x, float y) {
        float twofold = x * x - y * y;
        float threefold = y * (3 * x * x - y * y);
        return .455f + .012f * twofold - .018f * threefold + .006f * x + .009f * y;
    }

    static void outline(float angle, float[] point) {
        float x = (float) Math.cos(angle), y = (float) Math.sin(angle);
        float radius = perimeter(x, y);
        point[0] = .5f + radius * x;
        point[1] = .5f + radius * y;
    }

    static void toSurface(float x, float y, float[] point) {
        float dx = 2 * x - 1, dy = 2 * y - 1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length == 0) {
            point[0] = point[1] = .5f;
            return;
        }
        float extent = Math.max(Math.abs(dx), Math.abs(dy));
        float scale = extent * perimeter(dx / length, dy / length) / length;
        point[0] = .5f + dx * scale;
        point[1] = .5f + dy * scale;
    }

    /** Returns distance from center as a fraction of the outline and projects outside drags onto it. */
    static float fromSurface(float x, float y, float[] point) {
        float dx = x - .5f, dy = y - .5f;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length == 0) {
            point[0] = point[1] = .5f;
            return 0;
        }
        float radial = length / perimeter(dx / length, dy / length);
        float scale = Math.min(1, radial) * .5f / Math.max(Math.abs(dx), Math.abs(dy));
        point[0] = .5f + dx * scale;
        point[1] = .5f + dy * scale;
        return radial;
    }

    private FxZoneSurface() {}
}
