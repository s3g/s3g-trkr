package com.s3g.trkr;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;

/** Edits an independent Collision patch in the same panel layout as EDIT. */
final class CollisionEditor extends PanelView {
    private static final int MATCHUP = 0, AMP = 1, FILTER = 2, ENGINE = 3;
    private static final int EMPTY = -1, MODEL = -2, SYNTH = -3, PLAYBACK = -4, WEIGHT_BASE = -8;
    private static final String[] PLAYBACK_NAMES = {"NOTE", "SPEED", "ONE SHOT"};
    private static final int TAB_TOP = 82, TAB_BOTTOM = 144;
    private static final int PAGE_Y = 164, PAGE_HEIGHT = 58, PAGE_ARROW = 58;
    private static final int FIELD_HEIGHT = 78, FIELD_GAP = 8, TRACK_INSET = 13;
    private static final String[] AMP_LABELS = {"Attack", "Attack Curve", "Decay", "Sustain", "Release", "Gate", "Tune"};
    private static final String[] FILTER_LABELS = {"Attack", "Attack Curve", "Decay", "Sustain", "Release", "Cutoff", "Resonance", "Peak Cutoff", "Env amount"};

    private final TrkrActivity owner;
    private int head, visitedLanes, editedLanes;
    private final Pattern original, draft;
    private final int[] models, synths;
    private final String[] modelLabels, synthLabels;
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
        original = owner.pattern;
        draft = new Pattern(original);
        TrkrBanks.Mode mode = owner.bankMode();
        models = java.util.stream.IntStream.range(0, Pattern.MODELS.length)
            .filter(model -> mode.offers(SoundPresets.engine(model, mode.defaultSynth()))).toArray();
        synths = java.util.stream.IntStream.range(0, VoicePatch.SYNTH_NAMES.length)
            .filter(synth -> mode.offers(SoundPresets.engine(0, synth))).toArray();
        modelLabels = java.util.Arrays.stream(models).mapToObj(model -> Pattern.MODELS[model]).toArray(String[]::new);
        synthLabels = java.util.Arrays.stream(synths).mapToObj(synth -> VoicePatch.SYNTH_NAMES[synth]).toArray(String[]::new);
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
        TrkrActivity.immersive(dialog.getWindow());
        dialog.setOnDismissListener(window -> owner.collisionEditorClosed(this));
        showLane(head);
    }

    private void showLane(int lane) {
        head = lane;
        owner.selectHead(lane);
        if ((visitedLanes & (1 << lane)) == 0) {
            owner.bankMode().fitCollision(draft, lane);
            visitedLanes |= 1 << lane;
        }
        setContentDescription("Collision sound for head " + Pattern.PADS[head]);
        for (int other = 0, i = 0; other < Pattern.GROUPS; ++other)
            if (other != head) setup[i++] = WEIGHT_BASE + other;
        setup[3] = EMPTY;
        setup[4] = MODEL;
        adjusting = false;
        pointer = -1;
        updateFields();
        invalidate();
    }

    void show() {
        dialog.show();
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        TrkrActivity.immersive(dialog.getWindow());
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
        beginPanel(c, WIDE_WIDTH);
        drawPanelHeader(c, "COLLISION  ·  " + Pattern.PADS[head], "Cancel");
        fill(c, DECK_LEFT, TAB_BOTTOM - 1, panelSpan(), 1, LINE);
        drawTab(c, "Matchups", MATCHUP);
        drawTab(c, "Amp ADSR", AMP);
        drawTab(c, "Filter ADSR", FILTER);
        if (Pattern.hasEngineControls(model()))
            drawTab(c, tone() == null ? "Engine" : isDrum() ? VoicePatch.SYNTH_NAMES[synth()] : Pattern.MODELS[model()], ENGINE);
        if (tab == AMP || tab == FILTER) drawEnvelope(c);
        else drawFields(c);
        if (owner.showHelpers) text(c, adjusting ? "D-pad adjusts  ·  Select finishes" : "Drag values  ·  Select to adjust",
            DECK_LEFT, 469, 13, DIM);
        footerRule(c);
        footer(c, FOOT_PLAY, playbackLabel(owner.audio.playing), false);
        footer(c, FOOT_AUDITION, "Audition", false);
        if (tab != MATCHUP) footer(c, FOOT_LEFT, "Reset", false);
        footer(c, FOOT_RIGHT, "Apply", true);
        c.restore();
    }

    private void drawTab(Canvas c, String label, int index) {
        deckTab(c, label, panelColumnX(index, 4), panelSpan() / 4, 120, TAB_BOTTOM, tab == index);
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
                int start = panelRight() - 294;
                if (position > 0) deckAction(c, "‹", start, PAGE_Y, PAGE_ARROW, PAGE_HEIGHT, false, TEXT);
                centered(c, caps(engineSelection.name(page)) + "  " + (position + 1) + "/" + count,
                    start + PAGE_ARROW, 199, 294 - PAGE_ARROW * 2, 14, TEXT);
                if (position + 1 < count)
                    deckAction(c, "›", panelRight() - PAGE_ARROW, PAGE_Y, PAGE_ARROW, PAGE_HEIGHT, false, TEXT);
            }
        }
        for (int i = 0; i < fields.length; ++i)
            if (fields[i] != EMPTY) drawField(c, i, label(i));
        int mapField = SamplePatch.regionSourceField(model());
        if (tab == ENGINE && mapField >= 0 && fields[0] == mapField) {
            int map = read(mapField), x = panelColumnX(fields.length % 4, 4), y = fieldY(fields.length);
            if (map == SamplePatch.MAP_WAV_CUES)
                deckField(c, "Cue markers", Integer.toString(owner.embeddedCueCount(head)), x, y, panelColumnWidth(columns()), 55, COLORS[head]);
            else if (map == SamplePatch.MAP_TRANSIENTS)
                deckField(c, "Regions", owner.transientRegionCount(head, model(), engineValues), x, y, panelColumnWidth(columns()), 55, COLORS[head]);
        }
    }

    private void drawEnvelope(Canvas c) {
        boolean filter = tab == FILTER;
        int[] trace = filter ? FILTER_TRACE_FIELDS : AMP_TRACE_FIELDS;
        for (int i = 0; i < trace.length; ++i) {
            int field = trace[i];
            envelope[i] = read(field);
        }
        float timeScale = (panelSpan() - 12f) / (float) Math.sqrt(Math.max(1, envelope[3] + envelope[4]));
        float range = filter ? logOctaves(Math.max(40, .43f * owner.audio.sampleRate())) : 1f;
        int bottom = 279, height = 94;
        fill(c, DECK_LEFT, 152, panelSpan() - 6, 140, DECK_PLOT_BG);
        for (int i = 0; i <= 4; ++i)
            fill(c, DECK_LEFT + 1, bottom - i * height / 4f, panelSpan() - 11, 1, LINE);
        fill(c, envelopeX(envelope[4], timeScale), bottom - height, 1, height, DIM);
        text(c, filter ? "FILTER CUTOFF" : "AMPLITUDE", DECK_LEFT + 8, 173, 13, DIM);
        drawAdsrTrace(c, envelope, timeScale, COLORS[head], false, filter, range, bottom, height);
        for (int i = 0; i < fields.length; ++i) drawField(c, i, (filter ? FILTER_LABELS : AMP_LABELS)[i]);
    }

    private int columns() { return tab == FILTER ? 5 : 4; }

    private int fieldY(int index) {
        return (tab == AMP || tab == FILTER ? 298 : 234) + index / columns() * (fieldHeight() + FIELD_GAP);
    }

    private int fieldHeight() { return tab == ENGINE ? 108 : FIELD_HEIGHT; }

    private int trackY(int index) { return fieldY(index) + fieldHeight() - 16; }

    private float sliderPosition(int field, int value) {
        return field < 0 ? value / 100f : (float) VoicePatch.sliderPosition(field, value);
    }

    private void drawField(Canvas c, int index, String label) {
        int field = fields[index], value = read(field);
        String[] options = choices(field);
        String display = field >= 0 ? VoicePatch.display(field, value)
            : options.length == 0 ? Integer.toString(value) : options[value];
        int x = panelColumnX(index % columns(), columns()), y = fieldY(index), width = panelColumnWidth(columns());
        boolean focused = index == focus;
        controlSurface(c, x, y, width, fieldHeight(), focused, adjusting || pointer >= 0 && dragIndex == focus);
        boolean pairWeight = field >= WEIGHT_BASE && field < WEIGHT_BASE + Pattern.GROUPS;
        fittedText(c, caps(label), x + TRACK_INSET, y + 20, 14, width - 2 * TRACK_INSET,
            pairWeight ? COLORS[field - WEIGHT_BASE] : DIM);
        int baseline = y + fieldHeight() / 2 + 5;
        fittedText(c, caps(display), x + TRACK_INSET, baseline, 20, width - 2 * TRACK_INSET - 16, TEXT);
        if (options.length != 0) {
            text(c, "▾", x + width - 24, baseline, 15, HIT);
        } else {
            float origin = field >= 0 && VoicePatch.min(field) < 0 ? sliderPosition(field, 0) : 0;
            slider(c, x + TRACK_INSET, trackY(index), width - 2 * TRACK_INSET, sliderPosition(field, value), origin,
                pairWeight ? COLORS[field - WEIGHT_BASE] : HIT);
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
            case MODEL: return modelLabels;
            case SYNTH: return synthLabels;
            case PLAYBACK: return PLAYBACK_NAMES;
            default: return field < 0 ? EMPTY_CHOICES : VoicePatch.choices(field);
        }
    }
    private static final String[] EMPTY_CHOICES = {};

    private int read(int field) {
        switch (field) {
            case MODEL: return java.util.Arrays.binarySearch(models, model());
            case SYNTH: return java.util.Arrays.binarySearch(synths, synth());
            case PLAYBACK: return draft.collisionMode(head);
            default:
                if (field < 0) return draft.collisionWeight(head, field - WEIGHT_BASE);
                int value = draft.collisionVoice(head, field);
                return field >= FullNoisePatch.RATIOS && field < FullNoisePatch.LEVELS
                    ? FullNoisePatch.resolved(field, value, draft.collisionVoice(head, FullNoisePatch.STYLE)) : value;
        }
    }

    private void write(int field, int value) {
        editedLanes |= 1 << head;
        if (field == MODEL || field == SYNTH) {
            int selected = Math.max(0, Math.min(choices(field).length - 1, value));
            if (selected != read(field)) {
                draft.setCollisionEngine(head, field == MODEL ? models[selected] : model(), field == SYNTH ? synths[selected] : synth());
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
        if (x < DECK_LEFT || x >= panelRight()) return -1;
        int column = panelColumnAt(x, columns());
        if (x >= panelColumnX(column, columns()) + panelColumnWidth(columns())) return -1;
        for (int row = 0; row < 2; ++row) {
            int index = row * columns() + column, top = fieldY(index);
            if (index < fields.length && fields[index] != EMPTY && y >= top && y < top + fieldHeight()) return index;
        }
        return -1;
    }

    private int trackLeft(int index) { return panelColumnX(index % columns(), columns()) + TRACK_INSET; }

    private final BoxTouch taps = new BoxTouch(this);
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && scale > 0) {
            int index = fieldAt((event.getX() - x0) / scale, (event.getY() - y0) / scale);
            if (index >= 0) {
                int field = fields[index], lane = head, section = tab, voice = model();
                if (field >= 0 || field >= WEIGHT_BASE && field < WEIGHT_BASE + Pattern.GROUPS) {
                    focus = index;
                    taps.begin(event, draft, (long) lane * 65536 + field,
                        () -> isShown() && head == lane && tab == section && voice == model()
                            && index < fields.length && fields[index] == field,
                        () -> { write(field, field < 0 ? 0 : VoicePatch.defaultFor(voice, field)); invalidate(); },
                        this::touchEditor);
                    return true;
                }
            }
            taps.clear();
        } else if (taps.event(event)) return true;
        return touchEditor(event);
    }

    private boolean touchEditor(MotionEvent event) {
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
                dragTrack = choices(dragField).length == 0 && Math.abs((downY - y0) / scale - trackY(dragIndex)) <= 14;
                float handle = trackLeft(dragIndex) + sliderPosition(dragField, initial) * (panelColumnWidth(columns()) - 2 * TRACK_INSET);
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
                float position = ((x - x0) / scale - trackLeft(dragIndex) - thumbOffset) / (panelColumnWidth(columns()) - 2 * TRACK_INSET);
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
        showFieldChoices(panelColumnX(focus % columns(), columns()), fieldY(focus), fieldHeight(), options,
            read(field) - min, selection -> write(field, selection + min));
    }

    private void tap(float x, float y) {
        if (x < DECK_LEFT || x >= panelRight()) return;
        if (isPanelBack(x, y)) {
            dismiss();
        } else if (y >= TAB_TOP && y < TAB_BOTTOM) {
            int next = panelColumnAt(x, 4);
            if (next != ENGINE || Pattern.hasEngineControls(model())) {
                tab = next;
                focus = 0;
                adjusting = false;
                updateFields();
                invalidate();
            }
        } else if (tab == ENGINE && y >= PAGE_Y && y < PAGE_Y + PAGE_HEIGHT) {
            if (x >= panelRight() - PAGE_ARROW) changePage(1);
            else if (x >= panelRight() - 294 && x < panelRight() - 294 + PAGE_ARROW) changePage(-1);
        } else {
            int slot = footerSlot(x, y);
            if (slot == FOOT_PLAY) {
                owner.togglePlay();
                invalidate();
            } else if (slot == FOOT_AUDITION) owner.auditionCollision(draft, head);
            else if (slot == FOOT_LEFT && tab != MATCHUP) write(fields[focus], VoicePatch.defaultFor(model(), fields[focus]));
            else if (slot == FOOT_RIGHT) {
                if (owner.pattern == original && !owner.song.active()) {
                    for (int lane = 0; lane < Pattern.GROUPS; ++lane)
                        if ((editedLanes & (1 << lane)) != 0 || lane == head) original.copyCollision(lane, draft);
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
            int row = dy < 0 ? 0 : columns();
            if (row >= fields.length) return;
            int next = Math.min(fields.length - 1, row + focus % columns());
            while (next >= row && fields[next] == EMPTY) --next;
            if (next >= row) focus = next;
        } else {
            int start = focus / columns() * columns(), end = Math.min(start + columns() - 1, fields.length - 1);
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
        int lane = TrkrActivity.faceLane(event.getKeyCode());
        if (lane >= 0) {
            if (first && lane != head) showLane(lane);
            return true;
        }
        long time = event.getEventTime();
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (down) move(-1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (down) move(1, 0, time, false); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) move(0, -1, time, false); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) move(0, 1, time, false); break;
            case KeyEvent.KEYCODE_BUTTON_SELECT: if (first) { adjusting = !adjusting; invalidate(); } break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: if (first) openChoices(); break;
            case KeyEvent.KEYCODE_BUTTON_START:
            case KeyEvent.KEYCODE_SPACE:
                if (first) {
                    owner.togglePlay();
                    invalidate();
                }
                break;
            case KeyEvent.KEYCODE_BACK: if (!down && !event.isCanceled()) dismiss(); break;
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
