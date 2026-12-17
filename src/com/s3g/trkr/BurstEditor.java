package com.s3g.trkr;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import java.util.Arrays;
import java.util.function.IntFunction;

final class BurstEditor extends PanelView {
    private static final int SLOT = 0, EVENTS = 1, EVENT = 2, WHEN = 3, PITCH = 4, VELOCITY = 5;
    private static final String[] LABELS = {"Slot", "Events", "Event", "When", "Pitch offset", "Velocity"};
    private static final int TOP = 266, HEIGHT = 83, STRIDE = 94, COLUMNS = 3;
    private static final int RULER_TOP = 92, RULER_BOTTOM = 213, RULER_INSET = 21;

    private final TrkrActivity owner;
    private final int address;
    private final Pattern pattern;
    private final Dialog dialog;
    private final int[][] drafts = new int[Burst.SLOTS][];
    private final String[] slotLabels = new String[Burst.SLOTS];
    private int slot, selected, focus = WHEN;
    private int[] draft;
    private boolean adjusting;
    private final BoxTouch taps = new BoxTouch(this);
    private static final int[] DEFAULTS = new int[Burst.SLOTS * Burst.WORDS];
    static { Burst.defaults(DEFAULTS, 0); }

    static void show(TrkrActivity owner, int address, int slot) {
        new BurstEditor(owner, address, slot).show();
    }

    private BurstEditor(TrkrActivity owner, int address, int slot) {
        super(owner);
        this.owner = owner;
        this.address = address;
        pattern = owner.pattern;
        for (int i = 0; i < slotLabels.length; ++i)
            slotLabels[i] = i < 4 ? Pattern.FX[Burst.FIRST_FX + i] + "  ·  " + Burst.NAMES[i] : Burst.NAMES[i];
        selectSlot(slot);
        useDeckTypography();
        setContentDescription("Burst editor for " + TrkrView.coordinate(address));
        dialog = new Dialog(owner) {
            @Override public boolean dispatchKeyEvent(KeyEvent event) {
                return key(event) || super.dispatchKeyEvent(event);
            }
        };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(this);
        dialog.getWindow().setBackgroundDrawable(new ColorDrawable(BACK));
    }

    private void show() {
        dialog.show();
        dialog.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        TrkrActivity.immersive(dialog.getWindow());
    }

    private void selectSlot(int next) {
        if (drafts[next] == null) {
            int first = pattern.burst(next);
            drafts[next] = Arrays.copyOfRange(pattern.values, first, first + Burst.WORDS);
        }
        slot = next;
        draft = drafts[slot];
        selected = 0;
    }

    @Override protected void onDraw(Canvas c) {
        beginPanel(c, WIDE_WIDTH);
        drawPanelHeader(c, "BURST  ·  REPEATS " + TrkrView.coordinate(address));
        drawEvents(c);
        for (int field = 0; field < LABELS.length; ++field) {
            int left = fieldX(field), top = fieldY(field), width = panelColumnWidth(COLUMNS);
            boolean numeric = field != SLOT && field != EVENT;
            controlSurface(c, left, top, width, HEIGHT, focus == field, adjusting);
            text(c, caps(LABELS[field]), left + 10, top + 19, 13, DIM);
            int value = value(field);
            if (numeric && min(field) < max(field))
                value = inlineSlider(c, left, top, width, top + HEIGHT - 13, min(field), max(field), value);
            fittedText(c, label(field, value), left + 10, top + 46, 20, width - 42, TEXT);
            if (!numeric) text(c, "▾", left + width - 26, top + 45, 20, HIT);
        }
        if (owner.showHelpers) text(c, "Tap a value to enter it, or use the D-pad to edit", DECK_LEFT, 467, 13, DIM);
        footerRule(c);
        footer(c, FOOT_RIGHT, "Apply", true);
        c.restore();
    }

    private void drawEvents(Canvas c) {
        int left = DECK_LEFT + RULER_INSET, width = panelSpan() - 2 * RULER_INSET;
        fill(c, DECK_LEFT, RULER_TOP, panelSpan(), RULER_BOTTOM - RULER_TOP + 30, DECK_PLOT_BG);
        fill(c, left, RULER_BOTTOM, width, 1, LINE);
        for (int i = 0; i < draft[0]; ++i) {
            float x = left + width * draft[eventOffset(i)] / 999f;
            int h = Math.round((RULER_BOTTOM - RULER_TOP - 17) * draft[eventOffset(i) + 2] / 200f);
            int color = i == selected ? HIT : DIM;
            fill(c, x - 2, RULER_BOTTOM - h, 4, h, color);
            if (i == selected) centered(c, Integer.toString(i + 1), x - 12, RULER_BOTTOM - h - 5, 24, 13, color);
        }
        text(c, "0%", left, RULER_BOTTOM + 20, 12, DIM);
        text(c, "100%", left + width - 29, RULER_BOTTOM + 20, 12, DIM);
    }

    private int fieldX(int field) { return panelColumnX(field % COLUMNS, COLUMNS); }
    private static int fieldY(int field) { return TOP + field / COLUMNS * STRIDE; }
    private static int eventOffset(int event) { return 1 + 3 * event; }

    private int fieldAt(float x, float y) {
        for (int field = 0; field < LABELS.length; ++field) {
            int left = fieldX(field), top = fieldY(field);
            if (x >= left && x < left + panelColumnWidth(COLUMNS) && y >= top && y < top + HEIGHT) return field;
        }
        return -1;
    }

    private int value(int field) {
        switch (field) {
            case SLOT: return slot;
            case EVENTS: return draft[0];
            case EVENT: return selected + 1;
            default: return draft[eventOffset(selected) + field - WHEN];
        }
    }

    private int min(int field) {
        switch (field) {
            case EVENTS: case EVENT: case VELOCITY: return 1;
            case WHEN: return selected == 0 ? 0 : draft[eventOffset(selected - 1)];
            case PITCH: return -48;
            default: return 0;
        }
    }

    private int max(int field) {
        switch (field) {
            case SLOT: return Burst.SLOTS - 1;
            case EVENTS: return Burst.EVENTS;
            case EVENT: return draft[0];
            case WHEN: return selected + 1 == draft[0] ? 999 : draft[eventOffset(selected + 1)];
            case PITCH: return 48;
            default: return 200;
        }
    }

    private static String decimalPercent(int tenths) { return tenths / 10 + "." + tenths % 10 + "%"; }

    private String label(int field, int value) {
        switch (field) {
            case SLOT: return slotLabels[value];
            case WHEN: return decimalPercent(value) + " of visit";
            case PITCH: return (value > 0 ? "+" : "") + value + " st";
            case VELOCITY: return value + "%";
            default: return Integer.toString(value);
        }
    }

    private void edit(int field, int next) {
        next = Math.max(min(field), Math.min(max(field), next));
        switch (field) {
            case SLOT: if (slot != next) selectSlot(next); break;
            case EVENT: selected = next - 1; break;
            case EVENTS:
                for (int i = draft[0]; i < next; ++i)
                    draft[eventOffset(i)] = Math.max(draft[eventOffset(i - 1)], i * 1000 / next);
                draft[0] = next;
                selected = Math.min(selected, next - 1);
                break;
            default: draft[eventOffset(selected) + field - WHEN] = next;
        }
        invalidate();
    }

    private void enterValue(int field) {
        if (field == SLOT || field == EVENT) {
            String[] choices = field == SLOT ? slotLabels : new String[draft[0]];
            if (field == EVENT)
                for (int i = 0; i < choices.length; ++i) choices[i] = "Event " + (i + 1);
            int first = min(field);
            showFieldChoices(fieldX(field), fieldY(field), HEIGHT, choices, value(field) - first,
                index -> edit(field, first + index));
            return;
        }
        EditText input = DeckStyle.input(owner);
        input.setSingleLine();
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
            | (field == WHEN ? android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL : 0)
            | (min(field) < 0 ? android.text.InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
        IntFunction<String> display = field == WHEN ? n -> n / 10 + "." + n % 10 : Integer::toString;
        input.setText(display.apply(value(field)));
        input.selectAll();
        owner.dialog().setTitle(LABELS[field]).setMessage(display.apply(min(field)) + "–" + display.apply(max(field)))
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Set", (d, which) -> {
                try {
                    String entered = input.getText().toString().trim().replace(',', '.');
                    int next = field == WHEN ? new java.math.BigDecimal(entered).movePointRight(1)
                        .setScale(0, java.math.RoundingMode.HALF_UP).intValueExact() : Integer.parseInt(entered);
                    edit(field, next);
                } catch (IllegalArgumentException | ArithmeticException invalid) { owner.toast("Enter a value in range"); }
            }).show();
    }

    private void apply() {
        if (owner.pattern == pattern && !owner.song.active()) {
            System.arraycopy(draft, 0, pattern.values, pattern.burst(slot), Burst.WORDS);
            pattern.set(3, address, Burst.FIRST_FX + slot);
            owner.edited();
        }
        dialog.dismiss();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            int field = fieldAt(x, y);
            if (field >= 0 && field != SLOT && field != EVENT && min(field) != max(field)) {
                int activeSlot = slot, step = selected;
                int offset = field == EVENTS ? 0 : eventOffset(step) + field - WHEN;
                focus = field;
                taps.begin(event, draft, (long) step * LABELS.length + field,
                    () -> isShown() && slot == activeSlot && selected == step && owner.pattern == pattern,
                    () -> edit(field, DEFAULTS[activeSlot * Burst.WORDS + offset]), this::touchEditor);
                return true;
            }
            taps.clear();
        } else if (taps.event(event)) return true;
        return touchEditor(event);
    }

    private boolean touchEditor(MotionEvent event) {
        if (touchInlineNumber(event, (x, y) -> {
            int field = fieldAt(x, y);
            if (field < 0 || field == SLOT || field == EVENT || y < fieldY(field) + HEIGHT - 29 || min(field) == max(field)) return null;
            focus = field;
            adjusting = true;
            return new InlineNumber(fieldX(field), fieldY(field), panelColumnWidth(COLUMNS),
                min(field), max(field), value(field), next -> edit(field, next));
        })) return true;
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            if (isPanelBack(x, y))
                dialog.dismiss();
            else if (footerSlot(x, y) == FOOT_RIGHT) apply();
            else if (x >= DECK_LEFT && x < panelRight() && y >= RULER_TOP && y < RULER_BOTTOM + 30) {
                float when = 999 * (x - DECK_LEFT - RULER_INSET) / (panelSpan() - 2 * RULER_INSET);
                int nearest = selected;
                for (int i = 0; i < draft[0]; ++i)
                    if (Math.abs(draft[eventOffset(i)] - when) < Math.abs(draft[eventOffset(nearest)] - when)) nearest = i;
                edit(EVENT, nearest + 1);
            } else {
                int field = fieldAt(x, y);
                if (field >= 0 && y < fieldY(field) + HEIGHT - 29) {
                    focus = field;
                    enterValue(field);
                }
            }
            performClick();
        }
        return true;
    }

    @Override public boolean performClick() { super.performClick(); return true; }

    private boolean key(KeyEvent event) {
        if (choosingField()) return false;
        int code = event.getKeyCode();
        int lane = TrkrActivity.faceLane(code);
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN, first = down && event.getRepeatCount() == 0;
        if (lane >= 0) {
            if (first) owner.selectHead(lane);
            return true;
        }
        if (code == KeyEvent.KEYCODE_BACK) {
            if (!down && !event.isCanceled()) dialog.dismiss();
            return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (first && (focus == SLOT || focus == EVENT)) enterValue(focus);
                else if (first) { adjusting = !adjusting; invalidate(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (first) { adjusting = !adjusting; invalidate(); }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    boolean vertical = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN;
                    int sign = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
                    if (adjusting) edit(focus, value(focus) + sign * (vertical && focus >= WHEN ? 10 : 1));
                    else {
                        int row = focus / COLUMNS, col = focus % COLUMNS;
                        row = vertical ? Math.max(0, Math.min(1, row + sign)) : row;
                        col = !vertical ? Math.max(0, Math.min(COLUMNS - 1, col + sign)) : col;
                        focus = row * COLUMNS + col;
                        invalidate();
                    }
                }
                return true;
            default: return false;
        }
    }
}
