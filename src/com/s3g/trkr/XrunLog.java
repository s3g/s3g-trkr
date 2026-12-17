package com.s3g.trkr;

import android.os.Handler;
import android.util.Log;
import java.util.Arrays;

/** One audio producer, one UI consumer. The producer never formats a message or waits. */
final class XrunLog implements Runnable {
    private static final int BANKS = TrkrBanks.COUNT;
    private static final String[] PAGES = {"Lanes", "Table", "Sound", "Edit", "Mix", "Timing", "Scenes", "Setup"};
    private static final String[] SURFACES = {"Grid", "Geometry", "Warps", "Meters"};

    static final class Navigation {
        final int page, surface;
        final String action;
        final long when;
        Navigation(int page, int surface, String action) {
            this.page = page;
            this.surface = surface;
            this.action = action;
            when = System.nanoTime();
        }
    }

    static final class Window {
        long wall, cpu, when;
        Navigation nav;
        int configured, playing, sounding, cc, focus;
        boolean global;
        final long[] models = new long[BANKS], sampledBankMax = new long[BANKS];

        void reset() {
            wall = 0;
            Arrays.fill(sampledBankMax, 0);
        }
    }

    private static final class Event {
        final Window peak = new Window();
        int total, delta, buffer, queue, dropped;
        CharSequence route;
    }

    private final Handler ui;
    private final Event[] queue = new Event[8];
    private volatile long published, consumed;
    private int dropped;
    private volatile boolean finished;
    volatile Navigation navigation = new Navigation(0, 0, "Startup");

    XrunLog(Handler ui) {
        this.ui = ui;
        for (int i = 0; i < queue.length; ++i) queue[i] = new Event();
        ui.post(this);
    }

    void record(Window w, int total, int delta, int buffer, int queuedFrames, CharSequence route) {
        if (published - consumed >= queue.length) { dropped += delta; return; }
        Event event = queue[(int) (published % queue.length)];
        Window dest = event.peak;
        dest.wall = w.wall;
        dest.cpu = w.cpu;
        dest.when = w.when;
        dest.nav = w.nav;
        dest.focus = w.focus;
        dest.playing = w.playing;
        dest.sounding = w.sounding;
        dest.cc = w.cc;
        dest.configured = w.configured;
        dest.global = w.global;
        System.arraycopy(w.models, 0, dest.models, 0, BANKS);
        System.arraycopy(w.sampledBankMax, 0, dest.sampledBankMax, 0, BANKS);
        event.buffer = buffer;
        event.queue = queuedFrames;
        event.total = total;
        event.delta = delta;
        event.route = route;
        event.dropped = dropped;
        dropped = 0;
        ++published;
    }

    private static String name(String[] names, int index) {
        return index >= 0 && index < names.length ? names[index] : "?";
    }

    private void log(Event event) {
        Window w = event.peak;
        StringBuilder msg = new StringBuilder("XRUN +").append(event.delta).append(" total=").append(event.total)
            .append(" route=").append(event.route).append(" queue/buffer=").append(event.queue).append('/').append(event.buffer)
            .append(" peakRenderWallUs=").append(w.wall / 1000).append(" sameBlockCpuUs=").append(w.cpu / 1000)
            .append(" page=").append(name(PAGES, w.nav.page)).append(" surface=").append(name(SURFACES, w.nav.surface))
            .append(" lastAction=").append(w.nav.action).append(" actionAgeMs=").append((w.when - w.nav.when) / 1_000_000)
            .append(" focus=").append((char)('A' + w.focus)).append(" duck=").append(w.global ? "global" : "bank");
        for (int i = 0; i < BANKS; ++i) {
            int bit = 1 << i;
            if ((w.configured & bit) == 0) continue;
            msg.append("  ").append((char)('A' + i)).append((w.playing & bit) != 0 ? "/play" : "/stop");
            if ((w.sounding & bit) != 0) msg.append("/signal");
            if (w.sampledBankMax[i] > 0) msg.append("/sampleMaxUs=").append(w.sampledBankMax[i] / 1000);
            if ((w.cc & bit) != 0) { msg.append("[MIDI CC]"); continue; }
            msg.append('[');
            for (int lane = 0; lane < Pattern.GROUPS; ++lane) {
                int code = (int)(w.models[i] >>> (16 * lane)) & 0xffff;
                if (lane > 0) msg.append(',');
                int model = code & 255;
                msg.append(name(Pattern.MODELS, model));
                if (model < VoicePatch.SYNTHS) msg.append('/').append(name(VoicePatch.SYNTH_NAMES, code >>> 8));
            }
            msg.append(']');
        }
        if (event.dropped != 0) msg.append(" unloggedUnderruns=").append(event.dropped);
        Log.i(TrkrAudio.TAG, msg.toString());
    }

    // Called by the audio producer after its last possible event.
    void finish() { finished = true; }

    @Override public void run() {
        boolean last = finished;
        while (consumed < published) {
            log(queue[(int) (consumed % queue.length)]);
            ++consumed;
        }
        if (!last) ui.postDelayed(this, 500);
    }
}
