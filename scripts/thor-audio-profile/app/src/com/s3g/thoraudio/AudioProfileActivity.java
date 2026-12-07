package com.s3g.thoraudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AudioProfileActivity extends Activity {
    private static final String THOR_BUILD = "Thor_V1.0.0.377_20260206_165408_user";
    private static final int RATE = 48000;
    private static final int BACKGROUND = 0xff151916, FACE = 0xff242c26;
    private static final int LIGHT = 0xffe7ebe3, DIM = 0xffa9b6a9, ACCENT = 0xffdaf5ac;
    private static final int[][] BUTTON_STATES = {
        {-android.R.attr.state_enabled}, {android.R.attr.state_selected}, {}
    };
    private static final ColorStateList BUTTON_TEXT = new ColorStateList(BUTTON_STATES,
        new int[]{DIM, BACKGROUND, LIGHT});
    private static final ColorStateList BUTTON_FILL = new ColorStateList(BUTTON_STATES,
        new int[]{FACE, ACCENT, FACE});
    private final ExecutorService audio = Executors.newSingleThreadExecutor();
    private TextView reading, route;
    private Button bypass, factory, refresh, guide;
    private int probeId;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BACKGROUND);
        setContentView(scroll);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_VERTICAL);
        column.setPadding(dp(30), dp(16), dp(30), dp(16));
        scroll.addView(column);

        TextView title = label("Thor Audio", 32, LIGHT);
        title.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        column.addView(title);

        LinearLayout status = new LinearLayout(this);
        status.setOrientation(LinearLayout.VERTICAL);
        status.setBackgroundColor(FACE);
        status.setPadding(dp(16), dp(10), dp(16), dp(12));
        addWithGap(column, status, 14);
        reading = label("Checking the 48 kHz audio path…", 18, ACCENT);
        route = label("", 13, DIM);
        status.addView(reading);
        status.addView(route);

        LinearLayout actions = new LinearLayout(this);
        bypass = button("Bypass EQ", () -> choose(ProfileDocuments.Profile.BYPASS));
        factory = button("Factory audio", () -> choose(ProfileDocuments.Profile.FACTORY));
        actions.addView(bypass, new LinearLayout.LayoutParams(0, dp(46), 1));
        LinearLayout.LayoutParams second = new LinearLayout.LayoutParams(0, dp(46), 1);
        second.setMarginStart(dp(10));
        actions.addView(factory, second);
        addWithGap(column, actions, 13);

        boolean supported = THOR_BUILD.equals(Build.DISPLAY);
        bypass.setEnabled(supported);
        factory.setEnabled(supported);
        String hint = supported ? "Factory audio restarts the Thor." : "Profile controls require AYN Thor firmware 1.0.0.377.";
        addWithGap(column, label(hint, 13, DIM), 6);

        LinearLayout utility = new LinearLayout(this);
        refresh = button("Check audio", this::probeAudio);
        guide = button("Guided switching",
            () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        utility.addView(refresh);
        LinearLayout.LayoutParams guideLayout = new LinearLayout.LayoutParams(-2, -2);
        guideLayout.setMarginStart(dp(10));
        utility.addView(guide, guideLayout);
        addWithGap(column, utility, 12);
    }

    @Override protected void onResume() {
        super.onResume();
        ProfileNavigator.cancel();
        guide.setText(ProfileNavigator.connected() ? "Guided switching on" : "Set up guided switching");
        probeAudio();
    }

    @Override protected void onDestroy() {
        ++probeId;
        audio.shutdownNow();
        super.onDestroy();
    }

    private void choose(ProfileDocuments.Profile profile) {
        if (ProfileNavigator.connected()) {
            ProfileNavigator.begin(profile);
            openThorSettings();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle(profile == ProfileDocuments.Profile.BYPASS ? "Bypass EQ" : "Factory audio")
            .setMessage("Open Run script as Root in Thor settings. In the file picker, open the menu, "
                + "choose Thor Audio, and select " + profile.name + ". Tap Run in the AYN prompt.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Open Thor settings", (dialog, which) -> openThorSettings())
            .show();
    }

    private void openThorSettings() {
        Intent settings = new Intent().setComponent(new ComponentName(ProfileNavigator.AYN_SETTINGS,
            "com.ro.settings.activity.MainSettingsActivity"));
        try {
            startActivity(settings);
        } catch (ActivityNotFoundException | SecurityException error) {
            ProfileNavigator.cancel();
            new AlertDialog.Builder(this).setMessage("Thor settings could not open.")
                .setPositiveButton("OK", null).show();
        }
    }

    private void probeAudio() {
        int request = ++probeId;
        refresh.setEnabled(false);
        highlightProfile(null);
        reading.setText("Checking the 48 kHz audio path…");
        route.setText("");
        audio.execute(() -> {
            Reading result = checkAudio();
            runOnUiThread(() -> {
                if (request != probeId || isDestroyed()) return;
                reading.setText(result.mode);
                route.setText(result.route);
                highlightProfile(result.profile);
                refresh.setEnabled(true);
            });
        });
    }

    private void highlightProfile(ProfileDocuments.Profile profile) {
        bypass.setSelected(profile == ProfileDocuments.Profile.BYPASS);
        factory.setSelected(profile == ProfileDocuments.Profile.FACTORY);
    }

    private Reading checkAudio() {
        AudioManager manager = getSystemService(AudioManager.class);
        int burst = 192;
        try {
            int reported = Integer.parseInt(manager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER));
            if (reported > 0) burst = reported;
        } catch (NumberFormatException ignored) {}
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(burst * 6 * 4)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY).build();
            if (track.getState() != AudioTrack.STATE_INITIALIZED) return unavailable();
            boolean fast = track.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY;
            int frames = track.setBufferSizeInFrames(burst * (fast ? 2 : 5));
            if (frames < 1) frames = track.getBufferSizeInFrames();
            if (Build.VERSION.SDK_INT >= 31) track.setStartThresholdInFrames(frames);
            track.setVolume(0);
            short[] silence = new short[frames * 2];
            track.write(silence, 0, silence.length, AudioTrack.WRITE_NON_BLOCKING);
            track.play();
            AudioDeviceInfo device = null;
            for (int index = 0; index < 12 && device == null; index++) {
                track.write(silence, 0, silence.length, AudioTrack.WRITE_NON_BLOCKING);
                SystemClock.sleep(20);
                device = track.getRoutedDevice();
            }
            fast = track.getPerformanceMode() == AudioTrack.PERFORMANCE_MODE_LOW_LATENCY;
            String label = device == null ? "Route unavailable" : outputName(device);
            ProfileDocuments.Profile profile = null;
            if (device != null && THOR_BUILD.equals(Build.DISPLAY) && isHeadphoneJack(device)) {
                profile = fast ? ProfileDocuments.Profile.BYPASS : ProfileDocuments.Profile.FACTORY;
            }
            return new Reading((fast ? "FAST" : "Standard mixer") + "  ·  48 kHz  ·  "
                + track.getBufferSizeInFrames() + " frames", label, profile);
        } catch (IllegalArgumentException | IllegalStateException error) {
            return unavailable();
        } finally {
            if (track != null) track.release();
        }
    }

    private boolean isHeadphoneJack(AudioDeviceInfo device) {
        int type = device.getType();
        return type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            || type == AudioDeviceInfo.TYPE_LINE_ANALOG;
    }

    private String outputName(AudioDeviceInfo device) {
        if (isHeadphoneJack(device)) return "Headphone jack";
        if (device.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) return "Thor speakers";
        return device.getProductName().toString();
    }

    private Reading unavailable() { return new Reading("Audio check unavailable", "", null); }

    private static final class Reading {
        final String mode, route;
        final ProfileDocuments.Profile profile;

        Reading(String mode, String route, ProfileDocuments.Profile profile) {
            this.mode = mode;
            this.route = route;
            this.profile = profile;
        }
    }

    private TextView label(String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.MONOSPACE);
        return view;
    }

    private Button button(String text, Runnable handle) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTypeface(Typeface.MONOSPACE);
        button.setTextSize(15);
        button.setTextColor(BUTTON_TEXT);
        button.setBackgroundTintList(BUTTON_FILL);
        button.setOnClickListener(view -> handle.run());
        return button;
    }

    private void addWithGap(LinearLayout parent, android.view.View view, int gap) {
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(gap);
        parent.addView(view, layout);
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
