package com.s3g.trkr;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;

public final class TrkrRecordService extends Service {
    static final String REQUEST = "trkrCaptureRequest", GRANT = "trkrCaptureGrant";
    private static final String CHANNEL = "trkr_recording";
    private static final int NOTIFICATION = 101;
    private TrkrTake.Session owned;

    // The recorder uses the live lower presentation in the same app process.
    static final class Request extends Binder {
        final TrkrTake.Session session;
        final TrkrDualScreenVideo.Source screens;
        final int width, height, density;

        Request(TrkrTake.Session session, TrkrDualScreenVideo.Source screens,
                int width, int height, int density) {
            this.session = session;
            this.screens = screens;
            this.width = width;
            this.height = height;
            this.density = density;
        }
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        Bundle extras = intent == null ? null : intent.getExtras();
        IBinder request = extras == null ? null : extras.getBinder(REQUEST);
        if (!(request instanceof Request)) {
            if (owned == null) stopSelf();
            return START_NOT_STICKY;
        }
        Request video = (Request) request;
        MediaProjection projection = null;
        try {
            if (owned != null) throw new IllegalStateException("A video take is already open.");
            if (video.session.finish != 0) throw new IllegalStateException("Recording stopped before it started.");
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            Intent grant = intent.getParcelableExtra(GRANT);
            projection = manager.getMediaProjection(Activity.RESULT_OK, grant);
            if (projection == null) throw new IllegalStateException("Android did not grant screen capture.");
            TrkrTake.start(video.session, projection, video.screens, video.width, video.height, video.density);
            owned = video.session;
            video.session.releaseProjectionService = () -> {
                owned = null;
                stopSelf();
            };
        } catch (RuntimeException failure) {
            if (projection != null) projection.stop();
            video.session.fail(failure.getMessage() == null ? "Could not start screen recording." : failure.getMessage());
            if (owned == null) stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification notification() {
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL, "TRKR recording", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, TrkrActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("s3g TRKR screen capture")
            .setContentIntent(open)
            .setOngoing(true)
            .build();
    }

    @Override public void onDestroy() {
        if (owned != null) owned.stop();
        super.onDestroy();
    }
}
