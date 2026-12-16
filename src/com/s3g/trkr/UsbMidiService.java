package com.s3g.trkr;

import android.os.Process;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Loaded by Shizuku on demand in an ADB shell process. */
public final class UsbMidiService extends IUsbMidi.Stub {
    @Override public boolean enableMidi() {
        if (Process.myUid() != 2000) return false;
        java.lang.Process command = null;
        try {
            command = new ProcessBuilder("/system/bin/svc", "usb", "setFunctions", "midi")
                    .redirectErrorStream(true)
                    .redirectOutput(new File("/dev/null"))
                    .start();
            return command.waitFor(5, TimeUnit.SECONDS) && command.exitValue() == 0;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        } catch (IOException failure) {
            Log.w("S3GTRKR", "Could not execute the USB MIDI switch", failure);
            return false;
        } finally {
            if (command != null && command.isAlive()) command.destroyForcibly();
        }
    }

    @Override public void destroy() {
        System.exit(0);
    }
}
