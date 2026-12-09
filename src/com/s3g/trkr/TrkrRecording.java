package com.s3g.trkr;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Point;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.view.Window;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

final class TrkrRecording implements TrkrTake.Listener {
    static final int SCREEN_PERMISSION = 108, EXPORT_TAKE = 109;
    private static final String DIRECTORY = "Recordings";
    private static final String WAV = "audio/wav", MP4 = "video/mp4";

    final TrkrThorCaptureControls.State controls = new TrkrThorCaptureControls.State();
    private final TrkrActivity owner;
    private final Handler ui;
    private final ExecutorService files;
    private final File pendingFolder;
    private TrkrTake.Session session;
    private Intent grant;
    private File exporting;
    private boolean requesting, bothScreens, ready, copying;

    TrkrRecording(TrkrActivity owner, Handler ui, ExecutorService files) {
        this.owner = owner;
        this.ui = ui;
        this.files = files;
        pendingFolder = new File(owner.getFilesDir(), "recordings");
    }

    boolean recording() { return ready && session != null && session.finish == 0; }

    String label() {
        if (copying || session != null && session.finish != 0) return "Saving";
        if (recording()) return "Stop take";
        if (session != null || requesting) return "Starting";
        return "Capture";
    }

    void open() {
        if (session != null) {
            stop();
            return;
        }
        if (requesting || copying) return;
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 29) {
            labels.add("Upper screen + stereo audio · MP4");
            actions.add(() -> requestVideo(false));
            if (owner.lowerWindow() != null) {
                labels.add("Both screens + stereo audio · 1080 × 1080 MP4");
                actions.add(() -> requestVideo(true));
            }
        }
        labels.add("Stereo audio only · WAV");
        actions.add(this::startWav);
        File[] pending = pendingTakes();
        if (pending != null && pending.length != 0) {
            labels.add("Save a take");
            actions.add(() -> choosePending(pending));
        }
        owner.dialog().setTitle("Capture").setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
            .setNegativeButton("Cancel", null).show();
    }

    private File[] pendingTakes() {
        return pendingFolder.listFiles(file -> file.isFile() && file.getName().startsWith("TRKR-")
            && (file.getName().endsWith(".wav") || file.getName().endsWith(".mp4")));
    }

    List<WebShare.Recording> sharedTakes(SharedFolder folder) throws IOException {
        Map<String, WebShare.Recording> takes = new LinkedHashMap<>();
        if (folder != null) {
            for (SharedFolder.Entry entry : folder.recordings(DIRECTORY))
                takes.put(entry.name, new WebShare.Recording(entry.name, entry.bytes,
                    () -> owner.getContentResolver().openInputStream(entry.uri)));
        }
        File[] pending = pendingTakes();
        if (pending != null) {
            for (File file : pending)
                takes.putIfAbsent(file.getName(), new WebShare.Recording(file.getName(), file.length(),
                    () -> new FileInputStream(file)));
        }
        List<WebShare.Recording> ordered = new ArrayList<>(takes.values());
        ordered.sort(Comparator.comparing((WebShare.Recording take) -> take.name).reversed());
        return ordered;
    }

    private void requestVideo(boolean both) {
        requesting = true;
        bothScreens = both;
        owner.invalidateControls();
        try {
            MediaProjectionManager manager = owner.getSystemService(MediaProjectionManager.class);
            Intent consent = Build.VERSION.SDK_INT >= 34
                ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : manager.createScreenCaptureIntent();
            owner.startActivityForResult(consent, SCREEN_PERMISSION);
        } catch (RuntimeException failure) {
            requesting = false;
            owner.invalidateControls();
            owner.toast("Screen capture is unavailable");
        }
    }

    void screenResult(int result, Intent data) {
        if (requesting && result == Activity.RESULT_OK && data != null) grant = data;
        else {
            requesting = false;
            owner.invalidateControls();
        }
    }

    void resume() {
        if (grant == null) return;
        Intent permission = grant;
        grant = null;
        requesting = false;
        session = new TrkrTake.Session(pendingFolder, ui, this);
        owner.invalidateControls();
        startGrantedVideo(permission, SystemClock.uptimeMillis() + 2500);
    }

    private void startGrantedVideo(Intent permission, long deadline) {
        if (owner.isDestroyed() || session == null) return;
        if (!owner.isVisible() || session.finish != 0) {
            finished(null, "Recording stopped before it started");
            return;
        }
        Display upper = owner.getWindow().getDecorView().getDisplay();
        Window lowerWindow = bothScreens ? owner.lowerWindow() : null;
        View lower = lowerWindow == null ? null : lowerWindow.peekDecorView();
        Point size = new Point();
        if (upper != null) upper.getRealSize(size);
        boolean lowerReady = lower != null && lower.isAttachedToWindow()
            && lower.getWidth() > 0 && lower.getHeight() > 0;
        if (size.x <= 0 || size.y <= 0 || bothScreens && !lowerReady) {
            if (SystemClock.uptimeMillis() < deadline)
                ui.postDelayed(() -> startGrantedVideo(permission, deadline), 33);
            else finished(null, "The displays are unavailable for recording");
            return;
        }
        TrkrDualScreenVideo.Source screens = bothScreens
            ? new TrkrDualScreenVideo.Source(lowerWindow, size.x, size.y, lower.getWidth(), lower.getHeight(), controls)
            : null;
        TrkrRecordService.Request request = new TrkrRecordService.Request(session, screens, size.x, size.y,
            owner.getResources().getDisplayMetrics().densityDpi);
        Bundle extras = new Bundle();
        extras.putBinder(TrkrRecordService.REQUEST, request);
        try {
            owner.startForegroundService(new Intent(owner, TrkrRecordService.class)
                .putExtra(TrkrRecordService.GRANT, permission).putExtras(extras));
        } catch (RuntimeException failure) {
            finished(null, "Could not start screen recording");
        }
    }

    private void startWav() {
        session = new TrkrTake.Session(pendingFolder, ui, this);
        try {
            TrkrTake.start(session, null, null, 0, 0, 0);
            owner.invalidateControls();
        } catch (RuntimeException failure) {
            finished(null, failure.getMessage() == null ? "Could not start audio recording" : failure.getMessage());
        }
    }

    void stop() {
        if (session == null) return;
        session.stop();
        owner.invalidateControls();
    }

    @Override public void started() {
        ready = true;
        if (!owner.isDestroyed()) owner.invalidateControls();
    }

    @Override public void finished(File saved, String error) {
        ready = false;
        session = null;
        if (owner.isDestroyed()) return;
        SharedFolder folder = owner.song.captureFolder();
        if (saved != null && folder != null) save(saved, folder, null);
        else {
            owner.invalidateControls();
            owner.toast(saved == null ? error : "Take ready. Use Capture → Save a take");
        }
    }

    private void choosePending(File[] pending) {
        Arrays.sort(pending, Comparator.comparing(File::getName).reversed());
        String[] names = Arrays.stream(pending).map(File::getName).toArray(String[]::new);
        owner.dialog().setTitle("Save a take").setItems(names, (d, which) -> chooseDestination(pending[which]))
            .setNegativeButton("Cancel", null).show();
    }

    private void chooseDestination(File file) {
        exporting = file;
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(file.getName().endsWith(".wav") ? WAV : MP4)
            .putExtra(Intent.EXTRA_TITLE, file.getName());
        try { owner.startActivityForResult(owner.song.initialFolder(save), EXPORT_TAKE); }
        catch (RuntimeException failure) {
            exporting = null;
            owner.toast("Android Files is unavailable");
        }
    }

    void exportResult(Uri destination) {
        File file = exporting;
        exporting = null;
        if (file != null && destination != null) save(file, null, destination);
    }

    private void save(File file, SharedFolder folder, Uri destination) {
        copying = true;
        owner.invalidateControls();
        files.execute(() -> {
            String message;
            try {
                if (folder != null) folder.save(file, file.getName(), DIRECTORY);
                else try (OutputStream output = owner.getContentResolver().openOutputStream(destination, "w")) {
                    if (output == null) throw new IOException("Android Files could not open the destination.");
                    Files.copy(file.toPath(), output);
                }
                message = folder == null ? "Saved " + file.getName() : "Saved in s3g TRKR / Recordings";
                if (!file.delete()) Log.w("TrkrRecording", "Could not remove an exported take");
            } catch (IOException | RuntimeException failure) {
                Log.w("TrkrRecording", "Could not export the take", failure);
                message = "Could not copy the take. Use Capture → Save a take to retry";
            }
            String result = message;
            ui.post(() -> {
                copying = false;
                if (owner.isDestroyed()) return;
                owner.invalidateControls();
                owner.toast(result);
            });
        });
    }
}
