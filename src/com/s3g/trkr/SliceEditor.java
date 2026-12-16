package com.s3g.trkr;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Waveform and marker draft for the WAV loaded on one head. */
final class SliceEditor extends PanelView {
    private static final int EDITOR_WIDTH = 960, LEFT = 32, RIGHT = 928, PLOT_WIDTH = RIGHT - LEFT;
    private static final int HANDLE_Y = 151, WAVE_Y = 186, WAVE_END = 321, TIME_Y = 340;
    private static final int OVERVIEW_Y = 347, OVERVIEW_END = 379;
    private static final int CONTROLS_Y = 392, CONTROL_H = 43, STATUS_Y = 459;
    private static final int FOOT_Y = 477, FOOT_H = 55, FOOT_COUNT = 6, FOOT_STEP = PLOT_WIDTH / FOOT_COUNT;
    private static final int EDGE_BUTTON_W = 58, PICKER_X = LEFT + 64, PICKER_W = 136, NEXT_X = PICKER_X + PICKER_W + 6;
    private static final int NUDGE_X = 311, NUDGE_W = 94, MARKER_X = 518, MARKER_W = 131;
    private static final int ZOOM_X = 668, ZOOM_W = 66, FIT_X = 741, FIT_W = 114, ZOOM_IN_X = 862;
    private static final int SOURCE_Y = 103, DETECT_X = 481, DETECT_W = 108, SENS_X = 595, SENS_W = 119;
    private static final int EQUAL_X = 254, EQUAL_W = 221, PRE_ROLL_X = 720, PRE_ROLL_W = 208, CUES_X = LEFT, CUES_W = 216;
    private static final int PRE_ROLL_SHADE = 0xff403424;
    private static final int MIN_SPAN = 32, PEAK_BIN = 64, CURSOR_INK = 0xffffc96c;
    private static final int SLICE_SHADE = 0xff26372a;
    private static final int NONE = 0, BUTTON = 1, PAN = 2, MARKER = 3, OVERVIEW = 4, PINCH = 5;
    private static final String[] FOOT_LABELS = {"Audition", "Stop", "+ Cut", "Delete", "Undo", "Save copy"};

    static final class Source {
        final int group, generation, frames, equalCount, peak;
        final Uri uri;
        final byte[] bytes;
        final Wav wav;
        final List<WavCues.Cue> cues;
        final short[] low, high;

        Source(int group, int generation, Uri uri, byte[] bytes, Wav wav, List<WavCues.Cue> cues, int equalCount) {
            this.group = group;
            this.generation = generation;
            this.uri = uri;
            this.bytes = bytes;
            this.wav = wav;
            this.cues = cues;
            this.equalCount = equalCount;
            frames = wav.stereo.length / 2;
            int bins = (frames + PEAK_BIN - 1) / PEAK_BIN;
            low = new short[bins];
            high = new short[bins];
            int peakValue = 512;
            for (int i = 0; i < frames; ++i) {
                int bin = i / PEAK_BIN;
                short left = wav.stereo[2 * i], right = wav.stereo[2 * i + 1];
                low[bin] = (short) Math.min(low[bin], Math.min(left, right));
                high[bin] = (short) Math.max(high[bin], Math.max(left, right));
                peakValue = Math.max(peakValue, Math.max(-low[bin], high[bin]));
            }
            peak = peakValue;
        }
    }

    private static final class Draft {
        final List<WavCues.Cue> cues;
        final int selected, cursor;

        Draft(List<WavCues.Cue> cues, int selected, int cursor) {
            this.cues = new ArrayList<>(cues);
            this.selected = selected;
            this.cursor = cursor;
        }
    }

    final Source source;
    private final TrkrActivity owner;
    private final Pattern original;
    private final ArrayDeque<Draft> undo = new ArrayDeque<>();
    private final Dialog dialog;
    private final ScaleGestureDetector pinch;
    private final int touchSlop;
    private List<WavCues.Cue> cues;
    private static final int INITIAL_SENSITIVITY = 54;
    private int selected, cursor, first, span, sensitivity = INITIAL_SENSITIVITY;
    private int revision, analysisRevision;
    private int gesture, gestureMarker = -1, downFirst, downMarkerFrame, hatX, hatY;
    private float downX, downY;
    private boolean moved, analysing;
    private long auditionStarted;
    private int auditionStart, auditionEnd;

    SliceEditor(TrkrActivity owner, Source source, int initialSlice) {
        super(owner);
        this.owner = owner;
        this.source = source;
        original = owner.pattern;
        span = source.frames;
        cues = source.cues.isEmpty() ? equal(source.equalCount) : new ArrayList<>(source.cues);
        selected = Math.min(initialSlice, cues.size() - 1);
        cursor = cues.get(selected).frame;
        useDeckTypography();
        setContentDescription("Slice Editor for head " + Pattern.PADS[source.group]);
        touchSlop = ViewConfiguration.get(owner).getScaledTouchSlop();
        pinch = new ScaleGestureDetector(owner, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScaleBegin(ScaleGestureDetector detector) {
                return gesture == PINCH && insidePlot((detector.getFocusX() - x0) / scale);
            }

            @Override public boolean onScale(ScaleGestureDetector detector) {
                float x = (detector.getFocusX() - x0) / scale;
                float fraction = Math.max(0f, Math.min(1f, (x - LEFT) / PLOT_WIDTH));
                int anchor = frameAt(x);
                setViewport(Math.round(span / detector.getScaleFactor()), anchor, fraction);
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        dialog = new Dialog(owner) {
            @Override public boolean dispatchKeyEvent(KeyEvent e) {
                return key(e) || super.dispatchKeyEvent(e);
            }
            @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
                return motion(e) || super.dispatchGenericMotionEvent(e);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(this);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(BACK));
        TrkrActivity.immersive(dialog.getWindow());
        dialog.setOnDismissListener(window -> {
            stopAudition();
            owner.sliceEditorClosed(this);
        });
    }

    void show() {
        dialog.show();
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
    }

    void dismiss() { dialog.dismiss(); }
    List<WavCues.Cue> markerCopy() { return new ArrayList<>(cues); }

    @Override protected void onDraw(Canvas c) {
        beginPanel(c, EDITOR_WIDTH);
        int accent = COLORS[source.group];
        wideHeader(c, "SLICE EDIT  ·  " + Pattern.PADS[source.group], "Back", null);
        fittedText(c, owner.sampleName[source.group], LEFT, 96, 13, PLOT_WIDTH, DIM);
        deckAction(c, "Detect", DETECT_X, SOURCE_Y, DETECT_W, CONTROL_H, false, analysing ? DIM : TEXT);
        inlineField(c, "Sens.", SENS_X, SOURCE_Y, SENS_W, CONTROL_H, 0, 100, sensitivity, n -> n + "%");
        deckAction(c, "Equal slices", EQUAL_X, SOURCE_Y, EQUAL_W, CONTROL_H, false, TEXT);
        int preRoll = preRoll();
        inlineField(c, "Pre-roll", PRE_ROLL_X, SOURCE_Y, PRE_ROLL_W, CONTROL_H, 0,
            VoicePatch.max(SamplePatch.SLICE_PREROLL), preRoll, n -> n + " ms");
        deckAction(c, "WAV cues", CUES_X, SOURCE_Y, CUES_W, CONTROL_H, false, source.cues.isEmpty() ? DIM : TEXT);

        fill(c, LEFT, HANDLE_Y, PLOT_WIDTH, WAVE_END - HANDLE_Y, DECK_PLOT_BG);
        fill(c, LEFT, WAVE_Y - 1, PLOT_WIDTH, 1, LINE);
        float regionStart = plotX(cues.get(selected).frame), regionEnd = plotX(end());
        c.save();
        c.clipRect(LEFT, HANDLE_Y, RIGHT, WAVE_END);
        fill(c, regionStart, HANDLE_Y, regionEnd - regionStart, WAVE_END - HANDLE_Y, SLICE_SHADE);
        if (preRoll > 0) {
            float lead = plotX(preRollStart());
            fill(c, lead, WAVE_Y, regionStart - lead, WAVE_END - WAVE_Y, PRE_ROLL_SHADE);
        }
        drawWave(c, WAVE_Y, WAVE_END, first, span, TEXT);
        drawMarkers(c, accent);
        c.restore();
        fittedText(c, time(first), LEFT, TIME_Y, 13, 150, DIM);
        String rightTime = time(first + span);
        paint.setTextSize(13);
        text(c, rightTime, RIGHT - paint.measureText(rightTime), TIME_Y, 13, DIM);

        drawOverview(c);
        deckAction(c, "‹", LEFT, CONTROLS_Y, EDGE_BUTTON_W, CONTROL_H, false, selected > 0 ? TEXT : DIM);
        deckAction(c, Pattern.sliceLabel(selected) + " / " + cues.size(), PICKER_X, CONTROLS_Y, PICKER_W, CONTROL_H, false, HIT);
        deckAction(c, "›", NEXT_X, CONTROLS_Y, EDGE_BUTTON_W, CONTROL_H, false, selected + 1 < cues.size() ? TEXT : DIM);
        deckAction(c, "−1 Frame", NUDGE_X, CONTROLS_Y, NUDGE_W, CONTROL_H, false, selected > 0 ? TEXT : DIM);
        deckAction(c, "+1 Frame", NUDGE_X + NUDGE_W + 7, CONTROLS_Y, NUDGE_W, CONTROL_H, false, selected > 0 ? TEXT : DIM);
        deckAction(c, "Marker", MARKER_X, CONTROLS_Y, MARKER_W, CONTROL_H, false, TEXT);
        deckAction(c, "− Zoom", ZOOM_X, CONTROLS_Y, ZOOM_W, CONTROL_H, false, span < source.frames ? TEXT : DIM);
        deckAction(c, span == source.frames ? "Fit" : "Fit · " + magnification(), FIT_X, CONTROLS_Y, FIT_W, CONTROL_H, false, TEXT);
        deckAction(c, "+ Zoom", ZOOM_IN_X, CONTROLS_Y, ZOOM_W, CONTROL_H, false, span > minimumSpan() ? TEXT : DIM);

        WavCues.Cue cue = cues.get(selected);
        String range = time(cue.frame) + " – " + time(end()) + "  ·  " + time(end() - cue.frame);
        fittedText(c, analysing ? "Analysing transients…" : cue.name.isEmpty() ? range : cue.name + "  ·  " + range,
            LEFT, STATUS_Y, 15, 636, analysing ? HIT : TEXT);
        text(c, "Cursor " + time(cursor), ZOOM_X, STATUS_Y, 14, CURSOR_INK);
        fill(c, LEFT, FOOT_Y - 4, PLOT_WIDTH, 1, LINE);
        for (int i = 0; i < FOOT_COUNT; ++i)
            deckAction(c, FOOT_LABELS[i], LEFT + FOOT_STEP * i, FOOT_Y, FOOT_STEP - 6, FOOT_H, i == 5, footerInk(i));
        c.restore();
    }

    private int footerInk(int action) {
        if ((action == 1 && auditionStarted == 0) || (action == 2 && cues.size() >= WavCues.MAX_CUES)
                || (action == 3 && selected == 0) || (action == 4 && undo.isEmpty())) return DIM;
        return TEXT;
    }

    private void drawWave(Canvas c, int top, int bottom, int start, int count, int ink) {
        float middle = (top + bottom) * .5f, height = (bottom - top) * .47f / source.peak;
        fill(c, LEFT, middle, PLOT_WIDTH, 1, LINE);
        paint.setColor(ink);
        short[] pcm = source.wav.stereo;
        if (count < PLOT_WIDTH / 2) {
            float previous = middle - height * (pcm[2 * start] + pcm[2 * start + 1]) * .5f;
            float width = PLOT_WIDTH / (float) count;
            for (int i = 1; i < count; ++i) {
                int frame = start + i;
                float sample = middle - height * (pcm[2 * frame] + pcm[2 * frame + 1]) * .5f;
                c.drawLine(LEFT + (i - 1) * width, previous, LEFT + i * width, sample, paint);
                previous = sample;
            }
            c.drawLine(LEFT + (count - 1) * width, previous, RIGHT, previous, paint);
            return;
        }
        for (int x = 0; x < PLOT_WIDTH; ++x) {
            int from = start + (int) ((long) count * x / PLOT_WIDTH);
            int to = Math.max(from + 1, start + (int) ((long) count * (x + 1) / PLOT_WIDTH));
            int lo = 0, hi = 0;
            for (int frame = from; frame < to;) {
                if (frame % PEAK_BIN == 0 && to - frame >= PEAK_BIN) {
                    int bin = frame / PEAK_BIN;
                    lo = Math.min(lo, source.low[bin]);
                    hi = Math.max(hi, source.high[bin]);
                    frame += PEAK_BIN;
                } else {
                    int left = pcm[2 * frame], right = pcm[2 * frame + 1];
                    lo = Math.min(lo, Math.min(left, right));
                    hi = Math.max(hi, Math.max(left, right));
                    ++frame;
                }
            }
            c.drawLine(LEFT + x, middle - height * hi, LEFT + x, middle - height * lo, paint);
        }
    }

    private void drawMarkers(Canvas c, int accent) {
        float lastLabel = LEFT - 60;
        for (int i = 0; i < cues.size(); ++i) {
            if (i == selected) continue;
            int frame = cues.get(i).frame;
            float x = plotX(frame);
            if (x < LEFT || x >= RIGHT) continue;
            fill(c, x, HANDLE_Y + 20, 1, WAVE_END - HANDLE_Y - 20, accent);
            if (x - lastLabel >= 59 && Math.abs(x - plotX(cues.get(selected).frame)) >= 57 && x < RIGHT - 38) {
                text(c, Pattern.sliceLabel(i), x + 4, HANDLE_Y + 16, 12, DIM);
                lastLabel = x;
            }
            if (i > 0) fill(c, x - 4, WAVE_Y - 15, 9, 15, accent);
        }
        float cursorX = plotX(cursor);
        fill(c, cursorX, WAVE_Y, 1, WAVE_END - WAVE_Y, CURSOR_INK);
        float current = plotX(cues.get(selected).frame);
        if (current >= LEFT && current < RIGHT) {
            float labelX = Math.min(current + 5, RIGHT - 47);
            fill(c, current, HANDLE_Y + 19, 2, WAVE_END - HANDLE_Y - 19, HIT);
            text(c, Pattern.sliceLabel(selected), labelX, HANDLE_Y + 17, 15, HIT);
            if (selected > 0) fill(c, current - 7, WAVE_Y - 17, 16, 17, HIT);
        }
        if (auditionStarted == 0) return;
        int frame = auditionStart + (int) ((SystemClock.uptimeMillis() - auditionStarted) * source.wav.rate / 1000);
        if (frame < auditionEnd) {
            fill(c, plotX(frame), WAVE_Y, 2, WAVE_END - WAVE_Y, TEXT);
            postInvalidateDelayed(32);
        } else auditionStarted = 0;
    }

    private void drawOverview(Canvas c) {
        fill(c, LEFT, OVERVIEW_Y, PLOT_WIDTH, OVERVIEW_END - OVERVIEW_Y, DECK_PLOT_BG);
        fill(c, LEFT, (OVERVIEW_Y + OVERVIEW_END) * .5f, PLOT_WIDTH, 1, LINE);
        float x = LEFT + PLOT_WIDTH * (first / (float) source.frames);
        float width = PLOT_WIDTH * (span / (float) source.frames);
        fill(c, x, OVERVIEW_Y, width, OVERVIEW_END - OVERVIEW_Y, 0x26d8f1a6);
        box(c, x + .5f, OVERVIEW_Y + .5f, Math.max(1, width - 1), OVERVIEW_END - OVERVIEW_Y - 1, HIT, 1);
    }

    private int end() { return selected + 1 < cues.size() ? cues.get(selected + 1).frame : source.frames; }
    private String time(int frame) { return String.format(Locale.ROOT, "%.2f ms", frame * 1000.0 / source.wav.rate); }
    private int minimumSpan() { return Math.min(source.frames, MIN_SPAN); }
    private String magnification() { return Math.round(source.frames / (float) span) + "×"; }
    private float plotX(int frame) { return LEFT + (frame - first) / (float) span * PLOT_WIDTH; }
    private boolean insidePlot(float x) { return x >= LEFT && x < RIGHT; }

    private int frameAt(float x) {
        return Math.max(0, Math.min(source.frames - 1, first + Math.round((x - LEFT) * span / PLOT_WIDTH)));
    }

    private void setFirst(int start) {
        first = Math.max(0, Math.min(source.frames - span, start));
        invalidate();
    }

    private void setViewport(int nextSpan, int anchor, float fraction) {
        span = Math.max(minimumSpan(), Math.min(source.frames, nextSpan));
        setFirst(anchor - Math.round(span * fraction));
    }

    private void zoom(int direction) {
        int anchor = cursor >= first && cursor < first + span ? cursor : first + span / 2;
        setViewport(direction > 0 ? span / 2 : span * 2, anchor, .5f);
    }

    private void reveal(int frame) {
        if (frame < first || frame >= first + span) setFirst(frame - span / 2);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_CLASS_POINTER) || scale <= 0f) return false;
        if (touchInlineNumber(event, this::inlineNumberAt)) return true;
        int action = event.getActionMasked();
        float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
        if (action == MotionEvent.ACTION_POINTER_DOWN && (gesture == PAN || gesture == MARKER || gesture == PINCH))
            gesture = PINCH;
        pinch.onTouchEvent(event);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                downFirst = first;
                gestureMarker = -1;
                moved = false;
                if (insidePlot(x) && y >= HANDLE_Y && y < WAVE_Y) gestureMarker = markerNear(x);
                if (gestureMarker >= 0) {
                    gesture = MARKER;
                    select(gestureMarker);
                    downMarkerFrame = cursor;
                } else if (insidePlot(x) && y >= HANDLE_Y && y < WAVE_END) {
                    gesture = PAN;
                } else if (insidePlot(x) && y >= OVERVIEW_Y && y < OVERVIEW_END) {
                    gesture = OVERVIEW;
                    seekOverview(x);
                } else gesture = BUTTON;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (gesture == PINCH) return true;
                boolean slipped = Math.abs(x - downX) * scale > touchSlop || Math.abs(y - downY) * scale > touchSlop;
                if (gesture == OVERVIEW) seekOverview(x);
                else if (gesture == PAN && (moved || slipped)) {
                    moved = true;
                    setFirst(downFirst - Math.round((x - downX) * span / PLOT_WIDTH));
                } else if (gesture == MARKER && gestureMarker > 0 && (moved || slipped)) {
                    int frame = clampMarker(gestureMarker, downMarkerFrame + Math.round((x - downX) * span / PLOT_WIDTH));
                    if (moveMarker(gestureMarker, frame, !moved)) moved = true;
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (gesture == PAN && !moved) {
                    selectAt(frameAt(x));
                    performClick();
                } else if (gesture == BUTTON && Math.abs(x - downX) * scale <= touchSlop
                        && Math.abs(y - downY) * scale <= touchSlop) {
                    tap(x, y);
                    performClick();
                }
                gesture = NONE;
                return true;
            case MotionEvent.ACTION_CANCEL:
                gesture = NONE;
                return true;
            default: return true;
        }
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private int markerNear(float touch) {
        int found = -1;
        float distance = 17;
        for (int i = 0; i < cues.size(); ++i) {
            float x = plotX(cues.get(i).frame);
            float gap = Math.abs(x - touch);
            if (!insidePlot(x) || gap >= distance) continue;
            distance = gap;
            found = i;
        }
        return found;
    }

    private void seekOverview(float x) {
        int frame = Math.round((x - LEFT) * source.frames / PLOT_WIDTH);
        setFirst(frame - span / 2);
    }

    private void tap(float x, float y) {
        if (wideBack(x, y)) { dismiss(); return; }
        if (!insidePlot(x)) return;
        if (y >= SOURCE_Y && y < SOURCE_Y + CONTROL_H) {
            if (x >= DETECT_X && x < DETECT_X + DETECT_W) detectTransients();
            else if (x >= EQUAL_X && x < EQUAL_X + EQUAL_W) chooseEqual();
            else if (x >= CUES_X && x < CUES_X + CUES_W) chooseSource();
        } else if (y >= CONTROLS_Y && y < CONTROLS_Y + CONTROL_H) {
            if (x < LEFT + EDGE_BUTTON_W) selectRelative(-1);
            else if (x >= PICKER_X && x < PICKER_X + PICKER_W) chooseMarker();
            else if (x >= NEXT_X && x < NEXT_X + EDGE_BUTTON_W) selectRelative(1);
            else if (x >= NUDGE_X && x < NUDGE_X + NUDGE_W) nudge(-1);
            else if (x >= NUDGE_X + NUDGE_W + 7 && x < NUDGE_X + 2 * NUDGE_W + 7) nudge(1);
            else if (x >= MARKER_X && x < MARKER_X + MARKER_W) chooseMarkerAction();
            else if (x >= ZOOM_X && x < ZOOM_X + ZOOM_W) zoom(-1);
            else if (x >= FIT_X && x < FIT_X + FIT_W) setViewport(source.frames, 0, 0);
            else if (x >= ZOOM_IN_X) zoom(1);
        } else if (y >= FOOT_Y && y < FOOT_Y + FOOT_H) {
            int index = (int) (x - LEFT) / FOOT_STEP;
            if (index >= FOOT_COUNT || x - LEFT - index * FOOT_STEP >= FOOT_STEP - 6) return;
            switch (index) {
                case 0: audition(); break;
                case 1: stopAudition(); break;
                case 2: addAtCursor(); break;
                case 3: remove(); break;
                case 4: undo(); break;
                case 5: stopAudition(); owner.createMarkedWav(this); break;
                default: break;
            }
        }
    }

    private void direction(int dx, int dy, long time, boolean hat) {
        if (owner.duplicateDirection(dx, dy, time, hat)) return;
        if (dx != 0) selectRelative(dx);
        else zoom(-dy);
    }

    boolean key(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean firstPress = down && event.getRepeatCount() == 0;
        int lane = TrkrActivity.faceLane(event.getKeyCode());
        if (lane >= 0) {
            if (firstPress && lane != source.group) {
                if (analysing || !undo.isEmpty()) owner.toast("Save a copy or undo the marker edits before switching lanes");
                else owner.switchSliceLane(this, lane);
            }
            return true;
        }
        long time = event.getEventTime();
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) direction(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) direction(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) direction(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) direction(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_L1: if (down) nudge(-1); break;
            case KeyEvent.KEYCODE_BUTTON_R1: if (down) nudge(1); break;
            case KeyEvent.KEYCODE_ENTER: if (firstPress) audition(); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE: if (firstPress) owner.togglePlay(); break;
            case KeyEvent.KEYCODE_BACK: if (!down && !event.isCanceled()) dismiss(); break;
            default: return false;
        }
        return true;
    }

    boolean motion(MotionEvent event) {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE) return false;
        int x = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        int y = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (x != hatX && x != 0) direction(x, 0, event.getEventTime(), true);
        if (y != hatY && y != 0) direction(0, y, event.getEventTime(), true);
        hatX = x;
        hatY = y;
        return true;
    }

    private void chooseSource() {
        owner.dialog().setTitle("Slice markers")
            .setItems(new String[]{"Use WAV cues  (" + WavCues.embeddedCount(source.cues) + ")", "Clear cuts"}, (d, index) -> {
                if (index == 0) {
                    if (source.cues.isEmpty()) owner.toast("No embedded markers");
                    else replace(new ArrayList<>(source.cues));
                } else if (cues.size() > 1) replace(equal(1));
            }).setNegativeButton("Cancel", null).show();
    }

    private void chooseEqual() {
        int limit = Math.min(WavCues.MAX_CUES, source.frames);
        EditText count = DeckStyle.input(owner);
        count.setContentDescription("Number of equal slices");
        count.setSingleLine();
        count.setInputType(InputType.TYPE_CLASS_NUMBER);
        count.setText(Integer.toString(cues.size()));
        count.setSelectAllOnFocus(true);
        count.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        DeckDialog prompt = owner.dialog().setTitle("Equal slices")
            .setMessage("Number of slices · 1–" + limit).setView(count)
            .setPositiveButton("Apply", null).setNegativeButton("Cancel", null).show();
        prompt.getButton(DeckDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            int value;
            try { value = Integer.parseInt(count.getText().toString().trim()); }
            catch (NumberFormatException invalid) { value = 0; }
            if (value < 1 || value > limit) {
                count.setError("Enter a number from 1 to " + limit);
                return;
            }
            replace(equal(value));
            prompt.dismiss();
        });
        count.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            prompt.getButton(DeckDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
    }

    private int preRoll() {
        return original.voice(source.group, Pattern.SLICE_MODEL, SamplePatch.SLICE_PREROLL);
    }

    private int preRollStart() {
        int frames = (int) ((long) preRoll() * source.wav.rate / 1000);
        return Math.max(0, cues.get(selected).frame - frames);
    }

    private InlineNumber inlineNumberAt(float x, float y) {
        if (y < SOURCE_Y || y >= SOURCE_Y + CONTROL_H) return null;
        if (x >= SENS_X && x < SENS_X + SENS_W && !analysing)
            return new InlineNumber(SENS_X, SOURCE_Y, SENS_W, 0, 100, sensitivity, value -> sensitivity = value)
                .resetTo(source, 0, INITIAL_SENSITIVITY);
        if (x >= PRE_ROLL_X && x < PRE_ROLL_X + PRE_ROLL_W) {
            return new InlineNumber(PRE_ROLL_X, SOURCE_Y, PRE_ROLL_W, 0, VoicePatch.max(SamplePatch.SLICE_PREROLL), preRoll(), value -> {
                if (owner.updateSlicePreRoll(this, original, value)) {
                    stopAudition();
                    invalidate();
                }
            }).resetTo(source, 1, VoicePatch.defaultFor(Pattern.SLICE_MODEL, SamplePatch.SLICE_PREROLL));
        }
        return null;
    }

    private void detectTransients() {
        if (analysing) return;
        analysisRevision = revision;
        analysing = true;
        stopAudition();
        owner.analyseSliceDraft(this, sensitivity);
        invalidate();
    }

    void showAnalysis(int[] cuts) {
        analysing = false;
        if (!dialog.isShowing()) return;
        if (analysisRevision != revision) owner.toast("Analysis finished after the draft changed");
        else if (cuts == null || cuts.length <= 1) owner.toast(cuts == null ? "Could not analyse this WAV" : "No extra onsets detected");
        else {
            List<WavCues.Cue> result = new ArrayList<>();
            for (int cut : cuts) result.add(new WavCues.Cue(cut, ""));
            replace(result);
        }
        invalidate();
    }

    private List<WavCues.Cue> equal(int count) {
        List<WavCues.Cue> result = new ArrayList<>();
        count = Math.min(source.frames, count);
        for (int i = 0; i < count; ++i) result.add(new WavCues.Cue((int) ((long) source.frames * i / count), ""));
        return result;
    }

    private void chooseMarker() {
        String[] choices = new String[cues.size()];
        for (int i = 0; i < choices.length; ++i) {
            WavCues.Cue cue = cues.get(i);
            choices[i] = Pattern.sliceLabel(i) + "   " + time(cue.frame) + (cue.name.isEmpty() ? "" : "   " + cue.name);
        }
        owner.dialog().setTitle("Choose slice").setSingleChoiceItems(choices, selected, (d, i) -> {
            d.dismiss();
            select(i);
        }).setNegativeButton("Cancel", null).show();
    }

    private void chooseMarkerAction() {
        String[] choices = selected == 0 ? new String[]{"Rename slice"} : new String[]{"Set position", "Rename slice"};
        owner.dialog().setTitle(Pattern.sliceLabel(selected)).setItems(choices, (d, i) -> editMarker(selected > 0 && i == 0))
            .setNegativeButton("Cancel", null).show();
    }

    private void editMarker(boolean position) {
        int index = selected;
        WavCues.Cue cue = cues.get(index);
        EditText field = DeckStyle.input(owner);
        field.setSingleLine();
        if (position) {
            field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field.setText(String.format(Locale.ROOT, "%.3f", cue.frame * 1000.0 / source.wav.rate));
        } else {
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(23)});
            field.setText(cue.name);
        }
        field.selectAll();
        owner.dialog().setTitle(position ? "Marker position in milliseconds" : "Slice label").setView(field)
            .setPositiveButton("Apply", (d, w) -> {
                if (position) {
                    try {
                        double frames = Double.parseDouble(field.getText().toString()) * source.wav.rate / 1000;
                        if (!Double.isFinite(frames) || frames < 0 || frames >= source.frames) throw new NumberFormatException();
                        int frame = (int) Math.round(frames);
                        if (clampMarker(index, frame) != frame) owner.toast("Position must fit between adjacent cuts");
                        else if (moveMarker(index, frame, true)) reveal(frame);
                    } catch (NumberFormatException bad) { owner.toast("Enter a valid position in milliseconds"); }
                } else if (!cue.name.contentEquals(field.getText())) {
                    saveUndo();
                    cues.set(index, new WavCues.Cue(cue.frame, field.getText().toString()));
                    invalidate();
                }
            }).setNegativeButton("Cancel", null).show();
    }

    private int clampMarker(int index, int frame) {
        int end = index + 1 < cues.size() ? cues.get(index + 1).frame : source.frames;
        return Math.max(cues.get(index - 1).frame + 1, Math.min(end - 1, frame));
    }

    private boolean moveMarker(int index, int frame, boolean remember) {
        WavCues.Cue cue = cues.get(index);
        if (cue.frame == frame) return false;
        if (remember) saveUndo();
        cues.set(index, new WavCues.Cue(frame, cue.name));
        cursor = frame;
        invalidate();
        return true;
    }

    private void nudge(int frames) {
        if (selected == 0) return;
        int next = clampMarker(selected, cues.get(selected).frame + frames);
        if (moveMarker(selected, next, true)) reveal(next);
    }

    private void selectRelative(int direction) {
        int next = selected + direction;
        if (next >= 0 && next < cues.size()) select(next);
    }

    private void select(int index) {
        stopAudition();
        selected = index;
        cursor = cues.get(index).frame;
        reveal(cursor);
        invalidate();
    }

    private void selectAt(int frame) {
        stopAudition();
        cursor = frame;
        selected = 0;
        while (selected + 1 < cues.size() && cues.get(selected + 1).frame <= frame) selected++;
        invalidate();
    }

    private void addAtCursor() {
        if (cues.get(selected).frame == cursor) return;
        if (cues.size() >= WavCues.MAX_CUES) { owner.toast("128 slice starts are available"); return; }
        saveUndo();
        int index = 0;
        while (index < cues.size() && cues.get(index).frame < cursor) ++index;
        cues.add(index, new WavCues.Cue(cursor, ""));
        selected = index;
        invalidate();
    }

    private void remove() {
        if (selected == 0) return;
        saveUndo();
        cues.remove(selected);
        select(Math.min(selected, cues.size() - 1));
    }

    private void saveUndo() {
        stopAudition();
        if (undo.size() == 32) undo.removeLast();
        undo.push(new Draft(cues, selected, cursor));
        revision++;
    }

    private void replace(List<WavCues.Cue> next) {
        saveUndo();
        cues = next;
        select(0);
        setViewport(source.frames, 0, 0);
    }

    private void undo() {
        if (undo.isEmpty()) return;
        Draft last = undo.pop();
        revision++;
        stopAudition();
        cues = last.cues;
        selected = last.selected;
        cursor = last.cursor;
        reveal(cursor);
        invalidate();
    }

    private void audition() {
        auditionStart = preRollStart();
        auditionEnd = end();
        if (!owner.previewSlice(source, auditionStart, auditionEnd)) return;
        auditionStarted = SystemClock.uptimeMillis();
        invalidate();
    }

    private void stopAudition() {
        owner.audio.stopSlicePreview();
        auditionStarted = 0;
        invalidate();
    }
}
