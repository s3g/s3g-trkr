package com.s3g.trkr;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;

/** Edits an independent Collision patch in the same panel layout as EDIT. */
final class CollisionEditor extends PanelView {
    private static final int MATCHUP = 0, AMP = 1, FILTER = 2, ENGINE = 3;
    private static final int EMPTY = -1, MODEL = -2, SYNTH = -3, PLAYBACK = -4, WEIGHT_BASE = -8;
    private static final String[] PLAYBACK_NAMES = {"NOTE", "SPEED", "ONE SHOT"};
    private static final int TAB_TOP = 82, TAB_BOTTOM = 144;
    private static final int PAGE_Y = 164, PAGE_HEIGHT = 58, PAGE_ARROW = 58;
    private static final int FIELD_HEIGHT = 78, TRACK_INSET = 9;
    private static final String[] AMP_LABELS = {"Attack", "Decay", "Sustain", "Release", "Gate", "Tune"};
    private static final String[] FILTER_LABELS = {"Attack", "Decay", "Sustain", "Release", "Cutoff", "Resonance", "Peak Cutoff", "Env amount"};

    private final TrkrActivity owner;
    private final int head;
    private final Pattern original, draft;
    private final Dialog dialog;
    private final int[] setup = new int[7];
    private final int[] envelope = new int[FILTER_TRACE_FIELDS.length];
    private final TonePages.Selection engineSelection = new TonePages.Selection();
    private final java.util.function.IntUnaryOperator engineValues = this::read;
    private int[] fields;
    private int tab = MATCHUP, page, focus;
    private boolean adjusting;
    private int pointer = -1, dragIndex, dragField, initial, hatX, hatY;
    private float downX, downY, thumbOffset;
    private boolean dragTrack;

    CollisionEditor(TrkrActivity owner, int head) {
        super(owner);
        useDeckTypography();
        this.owner = owner;
        this.head = head;
        original = owner.pattern;
        draft = new Pattern(original);
        dialog = new Dialog(owner) {
            @Override public boolean dispatchKeyEvent(KeyEvent event) {
                return key(event) || super.dispatchKeyEvent(event);
            }
            @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                return motion(event) || super.dispatchGenericMotionEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(this);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(BACK));
        dialog.getWindow().setDimAmount(.58f);
        TrkrActivity.immersive(dialog.getWindow());
        dialog.setOnDismissListener(window -> owner.collisionEditorClosed(this));
        setContentDescription("Collision sound for head " + Pattern.PADS[head]);
        for (int other = 0, i = 0; other < Pattern.GROUPS; ++other)
            if (other != head) setup[i++] = WEIGHT_BASE + other;
        setup[3] = EMPTY;
        setup[4] = MODEL;
        updateFields();
    }

    void show() {
        dialog.show();
        int availableWidth = owner.getWindow().getDecorView().getWidth();
        int availableHeight = owner.getWindow().getDecorView().getHeight();
        int height = Math.min(Math.round(availableHeight * .91f), Math.round(availableWidth * .91f * HEIGHT / WIDTH));
        dialog.getWindow().setLayout(Math.round(height * (float) WIDTH / HEIGHT), height);
    }

    void dismiss() { dialog.dismiss(); }

    private int model() { return draft.collisionModel(head); }
    private int synth() { return draft.collisionSynth(head); }
    private boolean isDrum() { return model() < VoicePatch.SYNTHS; }
    private TonePages tone() { return VoicePatch.enginePages(model(), synth()); }

    private void updateFields() {
        if (tab == MATCHUP) {
            setup[5] = isDrum() ? SYNTH : EMPTY;
            setup[6] = Pattern.usesSample(model()) && model() != Pattern.SLICE_MODEL ? PLAYBACK : EMPTY;
            fields = setup;
        } else if (tab == AMP || tab == FILTER) {
            fields = tab == AMP ? VoicePatch.ENV_FIELDS[0] : VoicePatch.filterFields(read(VoicePatch.PEAK_CUTOFF));
        } else {
            TonePages tone = tone();
            if (tone == null) fields = Pattern.collisionToneFields(model(), synth());
            else {
                engineSelection.update(tone, engineValues);
                page = engineSelection.page(page);
                fields = engineSelection.fields(page);
            }
        }
        focus = Math.min(focus, fields.length - 1);
        if (focus < 0 || fields[focus] == EMPTY) focus = 0;
    }

    @Override protected void onDraw(Canvas c) {
        beginPanel(c, WIDTH);
        box(c, 1, 1, WIDTH - 2, HEIGHT - 2, LINE, 1);
        fill(c, DECK_LEFT, 36, 4, 24, COLORS[head]);
        text(c, "COLLISION", DECK_LEFT + 12, 57, 26, TEXT);
        centered(c, Pattern.PADS[head], DECK_RIGHT - 58, 57, 58, 22, COLORS[head]);
        fill(c, DECK_LEFT, TAB_BOTTOM - 1, DECK_WIDTH, 1, LINE);
        drawTab(c, "Matchups", MATCHUP);
        drawTab(c, "Amp ADSR", AMP);
        drawTab(c, "Filter ADSR", FILTER);
        if (Pattern.hasEngineControls(model()))
            drawTab(c, tone() == null ? "Engine" : isDrum() ? VoicePatch.SYNTH_NAMES[synth()] : Pattern.MODELS[model()], ENGINE);
        if (tab == AMP || tab == FILTER) drawEnvelope(c);
        else drawFields(c);
        text(c, adjusting ? "D-pad adjusts  ·  Select finishes" : "Drag values  ·  Select to adjust",
            DECK_LEFT, 469, 13, DIM);
        footerRule(c);
        footer(c, FOOT_PLAY, playbackLabel(owner.audio.playing), false);
        footer(c, FOOT_AUDITION, "Audition", false);
        if (tab != MATCHUP) footer(c, FOOT_LEFT, "Reset", false);
        footer(c, FOOT_MIDDLE, "Cancel", false);
        footer(c, FOOT_RIGHT, "Apply", true);
        c.restore();
    }

    private void drawTab(Canvas c, String label, int index) {
        deckTab(c, label, columnX(index, 4), DECK_WIDTH / 4, 120, TAB_BOTTOM, tab == index);
    }

    private void drawFields(Canvas c) {
        if (tab == MATCHUP) {
            text(c, "PAIR WEIGHTS", DECK_LEFT, 206, 20, COLORS[head]);
        } else {
            String title = isDrum() ? VoicePatch.SYNTH_NAMES[synth()] + "  ·  " + Pattern.MODELS[model()]
                : Pattern.MODELS[model()];
            fittedText(c, title, DECK_LEFT, 189, 19, 269, COLORS[head]);
            if (tone() != null) {
                int position = engineSelection.position(page), count = engineSelection.count();
                int start = DECK_RIGHT - 294;
                if (position > 0) deckAction(c, "‹", start, PAGE_Y, PAGE_ARROW, PAGE_HEIGHT, false, TEXT);
                centered(c, caps(engineSelection.name(page)) + "  " + (position + 1) + "/" + count,
                    start + PAGE_ARROW, 199, 294 - PAGE_ARROW * 2, 14, TEXT);
                if (position + 1 < count)
                    deckAction(c, "›", DECK_RIGHT - PAGE_ARROW, PAGE_Y, PAGE_ARROW, PAGE_HEIGHT, false, TEXT);
            }
        }
        for (int i = 0; i < fields.length; ++i)
            if (fields[i] != EMPTY) drawField(c, i, label(i));
        int mapField = SamplePatch.regionSourceField(model());
        if (tab == ENGINE && mapField >= 0 && fields[0] == mapField) {
            int map = read(mapField), x = columnX(fields.length % 4, 4), y = fieldY(fields.length);
            if (map == SamplePatch.MAP_WAV_CUES)
                deckField(c, "Cue markers", Integer.toString(owner.embeddedCueCount(head)), x, y, columnWidth(4), 55, COLORS[head]);
            else if (map == SamplePatch.MAP_TRANSIENTS)
                deckField(c, "Regions", owner.transientRegionCount(head, model(), engineValues), x, y, columnWidth(4), 55, COLORS[head]);
        }
    }

    private void drawEnvelope(Canvas c) {
        boolean filter = tab == FILTER;
        int count = filter ? FILTER_TRACE_FIELDS.length : 5;
        for (int i = 0; i < count; ++i) {
            int field = filter ? FILTER_TRACE_FIELDS[i] : i == 4 ? VoicePatch.GATE : VoicePatch.ATTACK + i;
            envelope[i] = read(field);
        }
        float timeScale = 564f / (float) Math.sqrt(envelope[3] + envelope[4]);
        float range = filter ? logOctaves(Math.max(40, .43f * owner.audio.sampleRate())) : 1f;
        int bottom = 279, height = 94;
        fill(c, DECK_LEFT, 152, DECK_WIDTH - 6, 140, DECK_PLOT_BG);
        for (int i = 0; i <= 4; ++i)
            fill(c, DECK_LEFT + 1, bottom - i * height / 4f, 565, 1, LINE);
        fill(c, envelopeX(envelope[4], timeScale), bottom - height, 1, height, DIM);
        text(c, filter ? "FILTER CUTOFF" : "AMPLITUDE", DECK_LEFT + 8, 173, 13, DIM);
        drawAdsrTrace(c, envelope, timeScale, COLORS[head], false, filter, range, bottom, height);
        for (int i = 0; i < fields.length; ++i) drawField(c, i, (filter ? FILTER_LABELS : AMP_LABELS)[i]);
    }

    private int fieldY(int index) {
        return (tab == AMP || tab == FILTER ? 298 : 234) + (index / 4) * 82;
    }

    private float sliderPosition(int field, int value) {
        return field < 0 ? value / 100f : (float) VoicePatch.sliderPosition(field, value);
    }

    private void drawField(Canvas c, int index, String label) {
        int field = fields[index], value = read(field);
        String[] options = choices(field);
        String display = field >= 0 ? VoicePatch.display(field, value)
            : options.length == 0 ? Integer.toString(value) : options[value];
        int x = columnX(index % 4, 4), y = fieldY(index), width = columnWidth(4);
        int accent = index == focus ? HIT : DIM;
        if (index == focus) fill(c, x, y, width, FIELD_HEIGHT, PANEL);
        deckField(c, label, caps(display), x, y, width, 55, TEXT);
        if (index == focus) fill(c, x, y, width, 2, HIT);
        if (index == focus && (adjusting || pointer >= 0 && dragIndex == focus))
            fill(c, x, y, 3, FIELD_HEIGHT, HIT);
        if (options.length != 0) {
            text(c, "▾", x + width - 18, y + 63, 14, accent);
        } else {
            float origin = field >= 0 && VoicePatch.min(field) < 0 ? sliderPosition(field, 0) : 0;
            slider(c, x + TRACK_INSET, y + 62, width - 2 * TRACK_INSET, sliderPosition(field, value), origin, accent);
        }
    }

    private String label(int index) {
        int field = fields[index];
        switch (field) {
            case MODEL: return "MODEL";
            case SYNTH: return "SYNTHESIS";
            case PLAYBACK: return "PLAYBACK";
            default:
                if (field < 0) return "VS " + Pattern.PADS[field - WEIGHT_BASE];
                TonePages tone = tone();
                if (tone != null) return VoicePatch.enginePageLabel(tone, model(), field);
                return isDrum() ? VoicePatch.HIT_LABELS[synth()][index] : VoicePatch.PHRASE_LABELS[model() - Pattern.CUT_MODEL][index];
        }
    }

    private String[] choices(int field) {
        switch (field) {
            case MODEL: return Pattern.MODELS;
            case SYNTH: return VoicePatch.SYNTH_NAMES;
            case PLAYBACK: return PLAYBACK_NAMES;
            default: return field < 0 ? EMPTY_CHOICES : VoicePatch.choices(field);
        }
    }
    private static final String[] EMPTY_CHOICES = {};

    private int read(int field) {
        switch (field) {
            case MODEL: return model();
            case SYNTH: return synth();
            case PLAYBACK: return draft.collisionMode(head);
            default:
                if (field < 0) return draft.collisionWeight(head, field - WEIGHT_BASE);
                int value = draft.collisionVoice(head, field);
                return field >= FullNoisePatch.RATIOS && field < FullNoisePatch.LEVELS
                    ? FullNoisePatch.resolved(field, value, draft.collisionVoice(head, FullNoisePatch.STYLE)) : value;
        }
    }

    private void write(int field, int value) {
        if (field == MODEL || field == SYNTH) {
            int selected = Math.max(0, Math.min(choices(field).length - 1, value));
            if (selected != read(field)) {
                draft.setCollisionEngine(head, field == MODEL ? selected : model(), field == SYNTH ? selected : synth());
                page = 0;
                updateFields();
            }
        } else if (field == PLAYBACK) draft.setCollisionMode(head, value);
        else if (field < 0) draft.setCollisionWeight(head, field - WEIGHT_BASE, value);
        else {
            draft.setCollisionVoice(head, field, value);
            if (tab == ENGINE || field == VoicePatch.PEAK_CUTOFF) {
                updateFields();
                for (int i = 0; i < fields.length; ++i) {
                    if (fields[i] != field) continue;
                    focus = i;
                    break;
                }
            }
        }
        invalidate();
    }

    private int fieldAt(float x, float y) {
        if (x < DECK_LEFT || x >= DECK_RIGHT) return -1;
        int column = columnAt(x, 4);
        for (int row = 0; row < 2; ++row) {
            int index = row * 4 + column, top = fieldY(index);
            if (index < fields.length && fields[index] != EMPTY && y >= top && y < top + FIELD_HEIGHT) return index;
        }
        return -1;
    }

    private int trackLeft(int index) { return columnX(index % 4, 4) + TRACK_INSET; }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) {
            pointer = -1;
            return true;
        }
        if (scale <= 0) return true;
        if (action == MotionEvent.ACTION_DOWN) {
            pointer = event.getPointerId(0);
            downX = event.getX();
            downY = event.getY();
            dragIndex = fieldAt((downX - x0) / scale, (downY - y0) / scale);
            if (dragIndex >= 0) {
                focus = dragIndex;
                adjusting = false;
                dragField = fields[dragIndex];
                initial = read(dragField);
                dragTrack = choices(dragField).length == 0 && Math.abs((downY - y0) / scale - fieldY(dragIndex) - 62) <= 14;
                float handle = trackLeft(dragIndex) + sliderPosition(dragField, initial) * (columnWidth(4) - 2 * TRACK_INSET);
                float offset = (downX - x0) / scale - handle;
                thumbOffset = Math.abs(offset) <= 12 ? offset : 0;
                invalidate();
            }
            return true;
        }
        int touch = event.findPointerIndex(pointer);
        if (touch < 0) return true;
        boolean released = action == MotionEvent.ACTION_UP
            || (action == MotionEvent.ACTION_POINTER_UP && event.getActionIndex() == touch);
        if (action != MotionEvent.ACTION_MOVE && !released) return true;
        float x = event.getX(touch), y = event.getY(touch);
        float dx = x - downX, dy = downY - y;
        float delta = Math.abs(dx) > Math.abs(dy) ? dx : dy;
        if (dragIndex >= 0 && choices(dragField).length == 0) {
            float travel = Math.abs(delta) <= 4 * scale ? 0 : delta / (280 * scale);
            int value;
            if (dragTrack) {
                float position = ((x - x0) / scale - trackLeft(dragIndex) - thumbOffset) / (columnWidth(4) - 2 * TRACK_INSET);
                value = dragField < 0 ? Math.round(100 * position) : VoicePatch.sliderValue(dragField, position);
            } else {
                value = dragField < 0 ? initial + Math.round(100 * travel) : VoicePatch.dragValue(dragField, initial, travel);
            }
            if (value != read(dragField)) write(dragField, value);
        }
        if (released) {
            pointer = -1;
            float px = (x - x0) / scale, py = (y - y0) / scale;
            if (dragIndex < 0 && Math.abs(delta) <= 4 * scale) tap(px, py);
            else if (dragIndex >= 0 && fieldAt(px, py) == dragIndex) openChoices();
            invalidate();
        }
        return true;
    }

    private void openChoices() {
        int field = fields[focus];
        String[] options = choices(field);
        if (options.length == 0) return;
        int min = field < 0 ? 0 : VoicePatch.min(field);
        showFieldChoices(columnX(focus % 4, 4), fieldY(focus), FIELD_HEIGHT, options,
            read(field) - min, selection -> write(field, selection + min));
    }

    private void tap(float x, float y) {
        if (x < DECK_LEFT || x >= DECK_RIGHT) return;
        if (y >= TAB_TOP && y < TAB_BOTTOM) {
            int next = columnAt(x, 4);
            if (next != ENGINE || Pattern.hasEngineControls(model())) {
                tab = next;
                focus = 0;
                adjusting = false;
                updateFields();
                invalidate();
            }
        } else if (tab == ENGINE && y >= PAGE_Y && y < PAGE_Y + PAGE_HEIGHT) {
            if (x >= DECK_RIGHT - PAGE_ARROW) changePage(1);
            else if (x >= DECK_RIGHT - 294 && x < DECK_RIGHT - 294 + PAGE_ARROW) changePage(-1);
        } else {
            int slot = footerSlot(x, y);
            if (slot == FOOT_PLAY) {
                owner.togglePlay();
                invalidate();
            } else if (slot == FOOT_AUDITION) owner.auditionCollision(draft, head);
            else if (slot == FOOT_LEFT && tab != MATCHUP) write(fields[focus], VoicePatch.defaultFor(model(), fields[focus]));
            else if (slot == FOOT_MIDDLE) dismiss();
            else if (slot == FOOT_RIGHT) {
                if (owner.pattern == original && !owner.song.active()) {
                    original.copyCollision(head, draft);
                    owner.edited();
                }
                dismiss();
            }
        }
    }

    private boolean changePage(int delta) {
        TonePages tone = tone();
        if (tab != ENGINE || tone == null || delta == 0) return false;
        int next = engineSelection.advance(page, delta);
        if (next == page) return false;
        page = next;
        focus = delta < 0 ? 3 : 0;
        adjusting = false;
        updateFields();
        invalidate();
        return true;
    }

    private void move(int dx, int dy, long time, boolean hat) {
        if (owner.duplicateDirection(dx, dy, time, hat)) return;
        int field = fields[focus];
        if (adjusting) {
            int direction = dx - 10 * dy;
            write(field, field < 0 ? read(field) + direction : VoicePatch.adjust(field, read(field), direction));
        } else if (dy != 0) {
            int row = dy < 0 ? 0 : 4;
            if (row >= fields.length) return;
            int next = Math.min(fields.length - 1, row + focus % 4);
            while (next >= row && fields[next] == EMPTY) --next;
            if (next >= row) focus = next;
        } else {
            int start = focus / 4 * 4, end = Math.min(start + 3, fields.length - 1);
            int next = focus + dx;
            if (next >= start && next <= end && fields[next] != EMPTY) focus = next;
            else if (changePage(dx)) return;
        }
        invalidate();
    }

    boolean key(KeyEvent event) {
        if (choosingField()) return true;
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        long time = event.getEventTime();
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: if (first) { adjusting = !adjusting; invalidate(); } break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: if (first) openChoices(); break;
            case KeyEvent.KEYCODE_BUTTON_X: if (first) owner.auditionCollision(draft, head); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE:
                if (first) {
                    owner.togglePlay();
                    invalidate();
                }
                break;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_BUTTON_B: if (!down) dismiss(); break;
            default: break;
        }
        return true;
    }

    boolean motion(MotionEvent event) {
        if (!event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK) || event.getAction() != MotionEvent.ACTION_MOVE)
            return false;
        if (choosingField()) return true;
        int x = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_X));
        int y = Math.round(event.getAxisValue(MotionEvent.AXIS_HAT_Y));
        if (x != hatX && x != 0) move(x, 0, event.getEventTime(), true);
        if (y != hatY && y != 0) move(0, y, event.getEventTime(), true);
        hatX = x;
        hatY = y;
        return true;
    }
}
