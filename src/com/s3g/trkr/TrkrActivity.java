package com.s3g.trkr;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;

public final class TrkrActivity extends Activity implements DisplayManager.DisplayListener {
    private SharedPreferences store;
    private DisplayManager displays;
    private Presentation lower;
    private LinearLayout main;
    private TrkrView grid, fallback, deck;
    private boolean shown, bridgeHeld, thinKey, bloomKey, thinAxis, bloomAxis;
    private int bridgeSource = -1;
    private int hatX, hatY;
    final long[] readout = new long[6];
    private final long[] scratch = new long[6];
    Pattern pattern;
    TrkrAudio audio;
    int lane, row, column, page;

    private final Runnable update = new Runnable() {
        @Override public void run() {
            if (!shown) return;
            audio.readDisplay(readout, scratch);
            grid.invalidate();
            grid.postDelayed(this, 16);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        hideBars(getWindow());
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        store = getSharedPreferences("pattern", MODE_PRIVATE);
        pattern = new Pattern(store);
        audio = new TrkrAudio(getSystemService(AudioManager.class), pattern);
        displays = getSystemService(DisplayManager.class);
        main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setBackgroundColor(TrkrView.BACK);
        grid = new TrkrView(this, this, true);
        fallback = new TrkrView(this, this, false);
        main.addView(grid, new LinearLayout.LayoutParams(0, -1, 3));
        main.addView(fallback, new LinearLayout.LayoutParams(0, -1, 2));
        setContentView(main);
    }

    @Override protected void onStart() {
        super.onStart();
        shown = true;
        displays.registerDisplayListener(this, null);
        refreshDisplay();
        grid.post(update);
        audio.foreground(true);
    }

    @Override protected void onStop() {
        shown = false;
        grid.removeCallbacks(update);
        displays.unregisterDisplayListener(this);
        dismissDisplay();
        resetGestures();
        audio.foreground(false);
        super.onStop();
    }

    @Override protected void onDestroy() {
        audio.close();
        super.onDestroy();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) hideBars(getWindow());
    }

    private static void hideBars(Window window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override public void onDisplayAdded(int id) { refreshDisplay(); }
    @Override public void onDisplayChanged(int id) { refreshDisplay(); }
    @Override public void onDisplayRemoved(int id) {
        if (lower != null && lower.getDisplay().getDisplayId() == id) dismissDisplay();
        refreshDisplay();
    }

    private void refreshDisplay() {
        if (!shown || lower != null) return;
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (display.getDisplayId() == Display.DEFAULT_DISPLAY || !display.isValid()) continue;
            Presentation candidate = new Presentation(this, display) {
                @Override protected void onCreate(Bundle state) {
                    super.onCreate(state);
                    hideBars(getWindow());
                    deck = new TrkrView(getContext(), TrkrActivity.this, false);
                    setContentView(deck);
                }
                @Override public boolean dispatchKeyEvent(KeyEvent event) {
                    return handleKey(event) || super.dispatchKeyEvent(event);
                }
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    return handleMotion(event) || super.dispatchGenericMotionEvent(event);
                }
            };
            candidate.setOnDismissListener(dialog -> {
                if (lower == candidate) {
                    lower = null;
                    deck = null;
                    fallback.setVisibility(View.VISIBLE);
                    resetGestures();
                }
            });
            try {
                candidate.show();
                lower = candidate;
                fallback.setVisibility(View.GONE);
                Log.i("TRKR", "Controls on display " + display.getDisplayId());
                return;
            } catch (WindowManager.InvalidDisplayException unavailable) {
                candidate.dismiss();
                deck = null;
            }
        }
    }

    private void dismissDisplay() {
        Presentation old = lower;
        lower = null;
        deck = null;
        if (old != null) old.dismiss();
        fallback.setVisibility(View.VISIBLE);
    }

    void invalidateControls() {
        grid.invalidate();
        fallback.invalidate();
        if (deck != null) deck.invalidate();
    }

    void edited() {
        audio.change(pattern);
        pattern.save(store);
        invalidateControls();
    }

    void select(int nextLane, int nextRow) {
        lane = Math.max(0, Math.min(3, nextLane));
        row = Math.max(0, Math.min(pattern.get(lane, column) - 1, nextRow));
        invalidateControls();
    }

    void selectColumn(int next) {
        column = next % 3;
        select(lane, row);
    }

    void adjust(int field, int amount) {
        pattern.adjust(lane, field, amount);
        select(lane, row);
        edited();
    }

    void toggleCell() {
        pattern.toggle(lane, column, row);
        edited();
    }

    void togglePlay() {
        audio.playing = !audio.playing;
        invalidateControls();
    }

    private void pad(int target) {
        if (bridgeHeld) {
            if (bridgeSource < 0) bridgeSource = target;
            else audio.bridge = 1 + bridgeSource * Pattern.LANES + target;
        } else {
            audio.playPad(target);
            select(target, row);
        }
        invalidateControls();
    }

    private void updateChance() {
        boolean bloom = bloomKey || bloomAxis;
        boolean thin = thinKey || thinAxis;
        audio.chanceOffset = bloom == thin ? 0 : (bloom ? 25 : -35);
        grid.invalidate();
    }

    private void resetGestures() {
        bridgeHeld = thinKey = bloomKey = thinAxis = bloomAxis = false;
        bridgeSource = -1;
        hatX = hatY = 0;
        audio.bridge = 0;
        updateChance();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return handleKey(event) || super.dispatchKeyEvent(event);
    }

    private boolean handleKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean pressed = down && event.getRepeatCount() == 0;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE: if (pressed) togglePlay(); return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: if (pressed) toggleCell(); return true;
            case KeyEvent.KEYCODE_BUTTON_A: if (pressed) pad(0); return true;
            case KeyEvent.KEYCODE_BUTTON_B: if (pressed) pad(1); return true;
            case KeyEvent.KEYCODE_BUTTON_X: if (pressed) pad(2); return true;
            case KeyEvent.KEYCODE_BUTTON_Y: if (pressed) pad(3); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) select(lane, row - 1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) select(lane, row + 1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) select(lane - 1, row); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) select(lane + 1, row); return true;
            case KeyEvent.KEYCODE_BUTTON_L1: if (pressed) selectColumn(column + 1); return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (pressed) bridgeHeld = true;
                if (!down) {
                    bridgeHeld = false;
                    bridgeSource = -1;
                    audio.bridge = 0;
                }
                grid.invalidate();
                return true;
            case KeyEvent.KEYCODE_BUTTON_L2: thinKey = down; updateChance(); return true;
            case KeyEvent.KEYCODE_BUTTON_R2: bloomKey = down; updateChance(); return true;
            default: return false;
        }
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return handleMotion(event) || super.dispatchGenericMotionEvent(event);
    }

    private boolean handleMotion(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE)
            return false;
        thinAxis = Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)) > .5f;
        bloomAxis = Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)) > .5f;
        int nextX = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        int nextY = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (nextX != 0 && nextX != hatX) select(lane + nextX, row);
        if (nextY != 0 && nextY != hatY) select(lane, row + nextY);
        hatX = nextX;
        hatY = nextY;
        updateChance();
        return true;
    }
}
