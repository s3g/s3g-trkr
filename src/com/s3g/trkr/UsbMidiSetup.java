package com.s3g.trkr;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.media.midi.MidiDeviceInfo;
import android.media.midi.MidiManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import java.util.Arrays;

/** The USB peripheral-mode switch is independent of TRKR's selected MIDI destination. */
final class UsbMidiSetup {
    private final TrkrActivity owner;
    private final Handler ui;
    private final MidiManager manager;
    private final UsbMidiSwitch usb;
    private boolean watching, ended, portAvailable, pending;
    private final Runnable expire = this::expireRequest;
    private final MidiManager.DeviceCallback devices = new MidiManager.DeviceCallback() {
        @Override public void onDeviceAdded(MidiDeviceInfo device) { if (watching) refresh(); }
        @Override public void onDeviceRemoved(MidiDeviceInfo device) { if (watching) refresh(); }
    };

    UsbMidiSetup(TrkrActivity owner, Handler ui) {
        this.owner = owner;
        this.ui = ui;
        manager = owner.getSystemService(MidiManager.class);
        usb = ShizukuUsbMidi.create(owner, ui);
    }

    @SuppressWarnings("deprecation")
    void start() {
        if (manager == null || watching) return;
        watching = true;
        if (Build.VERSION.SDK_INT >= 33)
            manager.registerDeviceCallback(MidiManager.TRANSPORT_MIDI_BYTE_STREAM, owner.getMainExecutor(), devices);
        else manager.registerDeviceCallback(devices, ui);
        refresh();
    }

    void stop() {
        if (watching) manager.unregisterDeviceCallback(devices);
        watching = false;
    }

    void close() {
        ended = true;
        stop();
        ui.removeCallbacks(expire);
        usb.close();
    }

    boolean offered() { return watching && !portAvailable; }
    String caption() { return pending ? "WAIT…" : "USB MIDI"; }
    boolean waiting() { return pending; }

    @SuppressWarnings("deprecation")
    private boolean hasUsbPort() {
        Iterable<MidiDeviceInfo> ports = Build.VERSION.SDK_INT >= 33
                ? manager.getDevicesForTransport(MidiManager.TRANSPORT_MIDI_BYTE_STREAM)
                : Arrays.asList(manager.getDevices());
        for (MidiDeviceInfo info : ports) {
            if (info.getType() == MidiDeviceInfo.TYPE_USB) return true;
            Bundle properties = info.getProperties();
            if (properties.getString(MidiDeviceInfo.PROPERTY_NAME, "").contains("USB Peripheral Port")
                    || properties.getString(MidiDeviceInfo.PROPERTY_PRODUCT, "").contains("USB Peripheral Port"))
                return true;
        }
        return false;
    }

    private void refresh() {
        boolean available = hasUsbPort();
        if (available == portAvailable && !(available && pending)) return;
        portAvailable = available;
        if (available && pending) {
            pending = false;
            ui.removeCallbacks(expire);
            usb.close();
        }
        owner.invalidateControls();
    }

    void enable() {
        if (!offered() || pending) return;
        refresh();
        if (portAvailable) return;
        pending = true;
        owner.invalidateControls();
        usb.enable(() -> !ended && !owner.isFinishing() && !hasUsbPort(), this::completed);
    }

    private void completed(UsbMidiSwitch.Result result) {
        if (ended || owner.isFinishing()) return;
        if (result == UsbMidiSwitch.Result.SENT) {
            // Android publishes the MIDI port asynchronously after re-enumerating USB.
            ui.postDelayed(expire, 8000);
            refresh();
            return;
        }
        pending = false;
        refresh();
        owner.invalidateControls();
        if (result == UsbMidiSwitch.Result.START_SHIZUKU || result == UsbMidiSwitch.Result.WRONG_BACKEND)
            help("Start Shizuku using Wireless debugging. Then return to SETUP and tap USB MIDI.");
        else if (result == UsbMidiSwitch.Result.DENIED)
            help("Allow s3g TRKR in Shizuku’s authorized applications, then tap USB MIDI again.");
        else if (result == UsbMidiSwitch.Result.FAILED)
            owner.toast("Could not enable USB MIDI. Check Shizuku and try again.");
    }

    private void expireRequest() {
        refresh();
        if (!pending) return;
        pending = false;
        owner.invalidateControls();
        if (watching) owner.toast("USB MIDI port did not appear. Check the USB data cable.");
    }

    private void help(String message) {
        owner.dialog().setTitle("Enable USB MIDI").setMessage(message).setNegativeButton("Close", null)
            .setPositiveButton("Open Shizuku", (dialog, which) -> {
                Intent open = owner.getPackageManager().getLaunchIntentForPackage(UsbMidiSwitch.SHIZUKU_PACKAGE);
                if (open == null) open = new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"));
                try { owner.startActivity(open); }
                catch (ActivityNotFoundException unavailable) { owner.toast("Open Shizuku to continue."); }
            }).show();
    }
}
