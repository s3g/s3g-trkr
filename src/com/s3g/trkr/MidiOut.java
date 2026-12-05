package com.s3g.trkr;

import android.media.midi.MidiDevice;
import android.media.midi.MidiInputPort;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

final class MidiOut {
    private static final int SIZE = 256;
    private static final long GATE_NS = 35_000_000;
    private static final Connection DISCONNECT = new Connection(null, null, "NO PORT");
    private final long[] times = new long[SIZE];
    private final int[] notes = new int[SIZE], strengths = new int[SIZE];
    private final int[] revisions = new int[SIZE];
    private final AtomicReference<Connection> pending = new AtomicReference<>();
    private final Thread thread;
    private volatile int head, tail, revision;
    private volatile boolean closed, connected;
    volatile String name = "NO PORT";
    volatile int dropped;

    MidiOut() {
        thread = new Thread(this::run, "trkr-midi");
        thread.start();
    }

    void connect(MidiDevice device, MidiInputPort port, String label) {
        if (closed) { release(new Connection(device, port, label)); return; }
        offer(new Connection(device, port, label));
    }

    void disconnect() { offer(DISCONNECT); }

    private void offer(Connection connection) {
        ++revision;
        if (connection == DISCONNECT) connected = false;
        release(pending.getAndSet(connection));
        LockSupport.unpark(thread);
    }

    void submit(long when, int channel, int note, int velocity) {
        if (!connected || closed) return;
        int at = head;
        int next = (at + 1) % SIZE;
        if (next == tail) { ++dropped; return; }
        times[at] = when;
        revisions[at] = revision;
        notes[at] = channel * 128 + note;
        strengths[at] = velocity;
        head = next;
        LockSupport.unpark(thread);
    }

    void silence() {
        ++revision;
        LockSupport.unpark(thread);
    }

    void close() {
        closed = true;
        LockSupport.unpark(thread);
    }

    private void run() {
        long[] off = new long[16 * 128];
        byte[] bytes = new byte[3];
        Connection active = null;
        int currentRevision = revision;
        try {
            while (!closed) {
                Connection next = pending.getAndSet(null);
                int epoch = revision;
                try {
                    if (next != null) {
                        quiet(active, off, bytes);
                        release(active);
                        active = next == DISCONNECT ? null : next;
                        next = null;
                        name = active == null ? "NO PORT" : active.name;
                        connected = active != null;
                    }
                    if (epoch != currentRevision) {
                        quiet(active, off, bytes);
                        currentRevision = epoch;
                    }
                    long now = System.nanoTime();
                    long wake = Long.MAX_VALUE;
                    for (int note = 0; note < off.length; ++note) {
                        if (off[note] == 0) continue;
                        if (off[note] <= now) {
                            send(active, bytes, note, 0);
                            off[note] = 0;
                        } else wake = Math.min(wake, off[note]);
                    }
                    while (tail != head) {
                        int at = tail;
                        if (active == null || revisions[at] != currentRevision) {
                            tail = (at + 1) % SIZE;
                            continue;
                        }
                        if (times[at] > now) {
                            wake = Math.min(wake, times[at]);
                            break;
                        }
                        int note = notes[at];
                        int velocity = strengths[at];
                        tail = (at + 1) % SIZE;
                        if (off[note] != 0) send(active, bytes, note, 0);
                        send(active, bytes, note, velocity);
                        off[note] = now + GATE_NS;
                        wake = Math.min(wake, off[note]);
                    }
                    if (wake == Long.MAX_VALUE) LockSupport.park();
                    else LockSupport.parkNanos(Math.max(1, wake - System.nanoTime()));
                } catch (IOException disconnected) {
                    release(next);
                    release(active);
                    active = null;
                    connected = false;
                    name = "PORT LOST";
                    Arrays.fill(off, 0);
                }
            }
        } finally {
            try { quiet(active, off, bytes); } catch (IOException ignored) {}
            release(active);
            release(pending.getAndSet(null));
        }
    }

    private static void quiet(Connection connection, long[] off, byte[] data) throws IOException {
        if (connection != null)
            for (int i = 0; i < off.length; i++)
                if (off[i] != 0) send(connection, data, i, 0);
        Arrays.fill(off, 0);
    }

    private static void send(Connection connection, byte[] data, int note, int velocity) throws IOException {
        data[0] = (byte) ((velocity == 0 ? 0x80 : 0x90) | note / 128);
        data[1] = (byte) (note % 128);
        data[2] = (byte) velocity;
        connection.port.send(data, 0, 3);
    }

    private static void release(Connection connection) {
        if (connection == null || connection == DISCONNECT) return;
        try { connection.port.close(); } catch (IOException ignored) {}
        try { connection.device.close(); } catch (IOException ignored) {}
    }

    private static final class Connection {
        final MidiDevice device;
        final MidiInputPort port;
        final String name;
        Connection(MidiDevice device, MidiInputPort port, String name) {
            this.device = device;
            this.port = port;
            this.name = name;
        }
    }
}
