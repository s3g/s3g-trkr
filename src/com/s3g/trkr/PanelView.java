package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ListPopupWindow;
import android.widget.ListView;
import android.widget.PopupWindow;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;

/** The drawing and input geometry shared by the deck and the Collision popup. */
class PanelView extends View {
    static final int BACK = 0xff131614;
    static final int PANEL = 0xff1d231e, LINE = 0xff3a453b, DIM = 0xffa4b1a5;
    static final int TEXT = 0xffeaf0e5, HIT = 0xffd8f1a6, ACTIVE_PANEL = 0xff2f3d2f;
    static final int[] COLORS = {0xffef6d66, 0xffffd166, 0xff76a9fa, 0xff70cf8e};
    static final int WIDTH = 620, WIDE_WIDTH = 960, HEIGHT = 540;
    static final int DECK_LEFT = 24, DECK_RIGHT = 600, DECK_WIDTH = DECK_RIGHT - DECK_LEFT;
    static final int CONSOLE_LEFT = 21, CONSOLE_RIGHT = 599, CONSOLE_GAP = 6;
    static final int CONSOLE_FOOT_TOP = 484, CONSOLE_ROW_HEIGHT = 49;
    // ROUT's capture/path slots precede Undo, Redo and Clipboard; its last slot is contextual.
    private static final float[] COMPACT_FOOT_EDGES = {21.5f, 158.5f, 247, 314.5f, 382, 493.5f};
    private static final int HEADER_Y = 15, HEADER_HEIGHT = 41, HEADER_BACK_WIDTH = 107;
    private static final int DECK_FOOT_TOP = 478, DECK_FOOT_BOTTOM = 535, BUTTON_GAP = 6;
    static final int FOOT_PLAY = 0, FOOT_AUDITION = 1, FOOT_LEFT = 2, FOOT_MIDDLE = 3, FOOT_RIGHT = 4;
    static final int DECK_PLOT_BG = 0xff101411;
    static final int PLOT_GUIDE = 0x703a453b, PLOT_REFERENCE = 0xff677368;
    // Field order matches the native packed envelope readout.
    static final int[] AMP_TRACE_FIELDS = {VoicePatch.ATTACK, VoicePatch.DECAY, VoicePatch.SUSTAIN,
        VoicePatch.RELEASE, VoicePatch.GATE, VoicePatch.TUNE, VoicePatch.AMP_CURVE};
    static final int[] FILTER_TRACE_FIELDS = {
        VoicePatch.F_ATTACK, VoicePatch.F_DECAY, VoicePatch.F_SUSTAIN, VoicePatch.F_RELEASE,
        VoicePatch.GATE, VoicePatch.CUTOFF, VoicePatch.RESONANCE, VoicePatch.AMOUNT, VoicePatch.PEAK_CUTOFF, VoicePatch.FILTER_CURVE
    };
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint.FontMetricsInt buttonMetrics = new Paint.FontMetricsInt();
    private final Path envelopeTrace = new Path();
    private final DashPathEffect envelopeDashes = new DashPathEffect(new float[]{5, 4}, 0);
    float scale, x0, y0;
    private int panelWidth = WIDTH;
    private ListPopupWindow choicesPopup;
    private Typeface deckMedium;
    static final int NUMBER_INSET = 10;
    private InlineNumber inlineNumber;
    private float pressStartX, pressStartY, pressX, pressY;
    private boolean contactDown;

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (scale > 0) {
                    pressStartX = pressX = (event.getX() - x0) / scale;
                    pressStartY = pressY = (event.getY() - y0) / scale;
                    contactDown = true;
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (contactDown) {
                    pressX = (event.getX() - x0) / scale;
                    pressY = (event.getY() - y0) / scale;
                    postInvalidateOnAnimation();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                contactDown = false;
                invalidate();
                break;
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean pressing(float x, float y, float w, float h) {
        return contactDown && pressStartX >= x && pressStartX < x + w && pressStartY >= y && pressStartY < y + h
                && pressX >= x && pressX < x + w && pressY >= y && pressY < y + h;
    }
    private final BoxTouch numberTaps = new BoxTouch(this);
    private int numberPointer = -1, numberValue;

    interface NumberAt { InlineNumber find(float x, float y); }

    static final class InlineNumber {
        final float y;
        final int x, width, min, max, initial;
        final IntConsumer apply;
        Object scope;
        long address;
        int defaultValue;

        InlineNumber resetTo(Object scope, long address, int value) {
            this.scope = scope;
            this.address = address;
            defaultValue = Math.max(min, Math.min(max, value));
            return this;
        }

        InlineNumber(int x, float y, int width, int min, int max, int initial, IntConsumer apply) {
            this.x = x; this.y = y; this.width = width;
            this.min = min; this.max = max; this.initial = initial;
            this.apply = apply;
        }
    }

    PanelView(Context context) {
        super(context);
        paint.setTypeface(Typeface.create("monospace", Typeface.NORMAL));
        setBackgroundColor(BACK);
    }

    final void beginPanel(Canvas canvas, int width) {
        panelWidth = width;
        scale = Math.min(getWidth() / (float) width, getHeight() / (float) HEIGHT);
        x0 = (getWidth() - width * scale) / 2;
        y0 = (getHeight() - HEIGHT * scale) / 2;
        canvas.save();
        canvas.translate(x0, y0);
        canvas.scale(scale, scale);
    }

    final void fill(Canvas c, float x, float y, float w, float h, int color) {
        paint.setColor(color);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    final void box(Canvas c, float x, float y, float w, float h, int color, float stroke) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(stroke);
        c.drawRect(x, y, x + w, y + h, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    final void text(Canvas c, String text, float x, float y, float size, int color) {
        paint.setColor(color);
        paint.setTextSize(size);
        c.drawText(text, x, y, paint);
    }

    final void centered(Canvas c, String text, float x, float y, float width, float size, int color) {
        paint.setTextSize(size);
        text(c, text, x + (width - paint.measureText(text)) / 2, y, size, color);
    }

    final void useDeckTypography() {
        paint.setTypeface(DeckStyle.regular(getContext()));
        deckMedium = DeckStyle.medium(getContext());
    }

    static String caps(String label) { return label.toUpperCase(java.util.Locale.ROOT); }

    static int columnX(int column, int count) { return DECK_LEFT + column * DECK_WIDTH / count; }
    static int columnWidth(int count) { return DECK_WIDTH / count - 6; }
    static int columnAt(float x, int count) { return (int) ((x - DECK_LEFT) * count / DECK_WIDTH); }

    final int panelRight() { return panelWidth == WIDTH ? DECK_RIGHT : panelWidth - DECK_LEFT; }

    final int panelSpan() { return panelRight() - DECK_LEFT; }

    final int panelColumnX(int column, int count) { return DECK_LEFT + column * panelSpan() / count; }
    final int panelColumnWidth(int count) { return panelSpan() / count - (panelWidth == WIDTH ? 6 : 10); }
    final int panelColumnAt(float x, int count) { return (int) ((x - DECK_LEFT) * count / panelSpan()); }


    final void drawPanelHeader(Canvas c, String title) { drawPanelHeader(c, title, "Back"); }

    final void drawPanelHeader(Canvas c, String title, String action) {
        if (panelWidth == WIDE_WIDTH) {
            wideHeader(c, title, action, null);
            return;
        }
        int back = panelRight() - HEADER_BACK_WIDTH;
        fittedText(c, title, DECK_LEFT, HEADER_Y + 27, 20, back - DECK_LEFT - 12, TEXT);
        deckAction(c, action, back, HEADER_Y, HEADER_BACK_WIDTH, HEADER_HEIGHT, false, TEXT);
        fill(c, DECK_LEFT, HEADER_Y + HEADER_HEIGHT + 2, panelSpan(), 1, LINE);
    }

    final boolean isPanelBack(float x, float y) {
        if (panelWidth == WIDE_WIDTH) return wideBack(x, y);
        return x >= panelRight() - HEADER_BACK_WIDTH && x < panelRight()
            && y >= HEADER_Y && y < HEADER_Y + HEADER_HEIGHT;
    }

    // Editors use the right slot for Back. A companion keeps its own slot on tabbed surfaces.
    static final int WIDE_LEFT = 30, WIDE_RIGHT = 930, WIDE_BACK = 780;
    static final int WIDE_HEAD_HEIGHT = 53, WIDE_GAP = 6;
    static final float WIDE_HEAD_TOP = 20.5f;

    final void wideHeader(Canvas c, String title, String back, String companion) {
        int button = WIDE_BACK;
        int width = WIDE_RIGHT - button;
        int titleEnd = companion != null ? button - width - WIDE_GAP : back != null ? button : WIDE_RIGHT;
        fittedText(c, title, WIDE_LEFT, 53, 19.5f, titleEnd - WIDE_LEFT - 10, TEXT);
        if (companion != null) deckAction(c, companion, titleEnd, WIDE_HEAD_TOP, width, WIDE_HEAD_HEIGHT, false, TEXT);
        if (back != null) deckAction(c, back, button, WIDE_HEAD_TOP, width, WIDE_HEAD_HEIGHT, false, TEXT);
        fill(c, WIDE_LEFT, 76, WIDE_RIGHT - WIDE_LEFT, 1, LINE);
    }

    private static final int SURFACE_TAB_X = 235, SURFACE_TAB_W = 116, SURFACE_TAB_Y = Math.round(WIDE_HEAD_TOP);

    private static int surfaceTabX(int index) {
        return SURFACE_TAB_X + index * (SURFACE_TAB_W + WIDE_GAP);
    }

    final void surfaceTabs(Canvas c, String[] labels, int selected) {
        for (int i = 0; i < labels.length; ++i)
            deckTab(c, labels[i], surfaceTabX(i), SURFACE_TAB_W, SURFACE_TAB_Y + 29,
                    SURFACE_TAB_Y + WIDE_HEAD_HEIGHT, selected == i);
    }

    static int surfaceTabAt(float x, float y, int count) {
        if (y < SURFACE_TAB_Y || y >= SURFACE_TAB_Y + WIDE_HEAD_HEIGHT) return -1;
        for (int i = 0; i < count; ++i)
            if (x >= surfaceTabX(i) && x < surfaceTabX(i) + SURFACE_TAB_W) return i;
        return -1;
    }

    final boolean wideBack(float x, float y) {
        return x >= WIDE_BACK && x < WIDE_RIGHT
            && y >= WIDE_HEAD_TOP && y < WIDE_HEAD_TOP + WIDE_HEAD_HEIGHT;
    }

    static int wideColumnX(int index, int count) {
        return WIDE_LEFT + index * (WIDE_RIGHT - WIDE_LEFT + WIDE_GAP) / count;
    }

    static int wideColumnWidth(int index, int count) {
        return wideColumnX(index + 1, count) - wideColumnX(index, count) - WIDE_GAP;
    }

    static int wideColumnAt(float x, int count) {
        for (int i = 0; i < count; i++)
            if (x >= wideColumnX(i, count) && x < wideColumnX(i, count) + wideColumnWidth(i, count)) return i;
        return -1;
    }

    final float footerTop() { return panelWidth == WIDTH ? CONSOLE_FOOT_TOP + .5f : DECK_FOOT_TOP; }
    final int footerBottom() { return panelWidth == WIDTH ? CONSOLE_FOOT_TOP + CONSOLE_ROW_HEIGHT : DECK_FOOT_BOTTOM; }

    // Keep Play and Audition at the same positions on every compact editor.
    // Three smaller slots on the right accommodate actions such as lock undo, bypass and clear.
    final float footerX(int slot) {
        if (panelWidth == WIDTH) return COMPACT_FOOT_EDGES[slot];
        return DECK_LEFT + Math.min(slot, FOOT_LEFT) * (panelSpan() / 4)
            + Math.max(0, slot - FOOT_LEFT) * (panelSpan() / 6);
    }

    final int footerSlot(float x, float y) {
        if (y < footerTop() || y >= footerBottom()) return -1;
        for (int slot = FOOT_PLAY; slot <= FOOT_RIGHT; ++slot)
            if (x >= footerX(slot) && x < footerX(slot + 1) - BUTTON_GAP) return slot;
        return -1;
    }

    final void footerRule(Canvas c) {
        if (panelWidth == WIDTH) fill(c, CONSOLE_LEFT, CONSOLE_FOOT_TOP - 3, CONSOLE_RIGHT - CONSOLE_LEFT, 1, LINE);
        else fill(c, DECK_LEFT, footerTop() - 3, panelSpan() - BUTTON_GAP, 1, LINE);
    }

    final void footer(Canvas c, int slot, String label, boolean primary) {
        footer(c, slot, label, primary, TEXT);
    }

    final void footer(Canvas c, int slot, String label, boolean primary, int ink) {
        float x = footerX(slot), width = footerX(slot + 1) - x - BUTTON_GAP;
        deckAction(c, label, x, footerTop(), width, footerBottom() - footerTop(), primary, ink);
    }

    static String playbackLabel(boolean playing) { return playing ? "Ⅱ Pause" : "▶ Play"; }

    final void consoleButton(Canvas c, String label, float x, float y, float width, float height, boolean active, int ink) {
        label = caps(label);
        fill(c, x, y, width, height, active || pressing(x, y, width, height) ? ACTIVE_PANEL : PANEL);
        navigationLabel(c, label, x, y, width, height, ink);
    }

    final void buttonLabel(Canvas c, String label, int x, float baseline, int width, int ink) {
        Typeface regular = paint.getTypeface();
        paint.setTypeface(deckMedium);
        paint.setTextSize(15);
        float size = Math.min(15, 15 * (width - 12) / paint.measureText(label));
        centered(c, label, x, baseline, width, size, ink);
        paint.setTypeface(regular);
    }

    final void navigationLabel(Canvas c, String label, float x, float y, float width, float height, int ink) {
        // ROUT and NOUT use single-line Android buttons with 10–14 sp type and 4 dp side padding.
        DisplayMetrics metrics = getResources().getDisplayMetrics();
        float contentWidth = width * scale - 2 * DeckStyle.dp(getContext(), 4);
        float contentHeight = height * scale - 2 * DeckStyle.dp(getContext(), 1);
        Typeface previous = paint.getTypeface();
        paint.setTypeface(deckMedium);
        for (int sp = 14; sp >= 10; --sp) {
            int pixels = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics));
            paint.setTextSize(pixels);
            if (paint.measureText(label) <= contentWidth && paint.descent() - paint.ascent() <= contentHeight) break;
        }
        if (paint.measureText(label) > contentWidth) {
            String ellipsis = "…";
            int end = paint.breakText(label, true, Math.max(0, contentWidth - paint.measureText(ellipsis)), null);
            label = label.substring(0, end) + ellipsis;
        }
        // Measure and draw at display resolution so glyph advances round like the native buttons.
        c.save();
        c.translate(x, y);
        c.scale(1f / scale, 1f / scale);
        // TextView centers a single line with integer font metrics and truncates the spare pixel.
        paint.getFontMetricsInt(buttonMetrics);
        int lineHeight = buttonMetrics.descent - buttonMetrics.ascent;
        int baseline = (Math.round(height * scale) - lineHeight) / 2 - buttonMetrics.ascent;
        centered(c, label, 0, baseline, width * scale, paint.getTextSize(), ink);
        c.restore();
        paint.setTypeface(previous);
    }

    final void deckAction(Canvas c, String label, float x, float y, float width, float height, boolean primary, int ink) {
        if (panelWidth == WIDTH) {
            consoleButton(c, label, x, y, width, height, primary, ink);
            return;
        }
        label = caps(label);
        boolean down = pressing(x, y, width, height);
        fill(c, x, y, width, height, primary ? HIT : down ? ACTIVE_PANEL : PANEL);
        if (down) box(c, x + .5f, y + .5f, width - 1, height - 1, HIT, 1);
        if (label.isEmpty()) return;
        navigationLabel(c, label, x, y, width, height, primary ? BACK : ink);
    }

    final void toggleFace(Canvas c, String label, float x, float y, float width, float height, boolean on, int accent) {
        fill(c, x, y, width, height, on || pressing(x, y, width, height) ? ACTIVE_PANEL : BACK);
        navigationLabel(c, caps(label) + (on ? " ON" : " OFF"), x, y, width, height, on ? accent : DIM);
    }

    final void deckField(Canvas c, String label, String value, int x, int y, int width, int height, int ink) {
        deckField(c, label, value, x, y, width, height, ink, false);
    }

    final void deckField(Canvas c, String label, String value, int x, int y, int width, int height, int ink, boolean focused) {
        controlSurface(c, x, y, width, height, focused, false);
        fittedText(c, caps(label), x + 8, y + 17, 13, width - 16, DIM);
        fittedText(c, value, x + 8, y + height - 12, 19, width - 16, ink);
    }

    final void controlSurface(Canvas c, int x, float y, int width, int height, boolean focused, boolean adjusting) {
        fill(c, x, y, width, height, focused ? ACTIVE_PANEL : PANEL);
        box(c, x + .5f, y + .5f, width - 1, height - 1, focused ? HIT : LINE, 1);
        if (focused && adjusting) fill(c, x, y, 3, height, HIT);
    }

    final void inlineField(Canvas c, String label, int x, float y, int width, int height,
                           int min, int max, int value, IntFunction<String> display) {
        boolean adjusting = inlineNumber != null && inlineNumber.x == x && inlineNumber.y == y;
        if (adjusting) value = numberValue;
        controlSurface(c, x, y, width, height, adjusting, adjusting);
        int track = width - NUMBER_INSET * 2;
        boolean compact = height < 50;
        String readout = caps(display.apply(value));
        if (compact) {
            fieldTextPair(c, caps(label), readout, x + NUMBER_INSET, y + 16, track, 12, 13);
        } else {
            fittedText(c, caps(label), x + NUMBER_INSET, y + 15, 13, track, DIM);
            fittedText(c, readout, x + NUMBER_INSET, y + 35, 18, track, TEXT);
        }
        slider(c, x + NUMBER_INSET, y + height - 9, track, max > min ? (value - min) / (float) (max - min) : 0f, 0, HIT);
    }

    final int shownInlineValue(int x, int y, int value) {
        return inlineNumber != null && inlineNumber.x == x && inlineNumber.y == y ? numberValue : value;
    }

    final int inlineSlider(Canvas c, int x, int y, int width, int trackY, int min, int max, int value) {
        value = shownInlineValue(x, y, value);
        slider(c, x + NUMBER_INSET, trackY, width - 2 * NUMBER_INSET, (value - min) / (float) (max - min), 0, HIT);
        return value;
    }

    final boolean touchInlineNumber(MotionEvent event, NumberAt hit) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float x = (event.getX() - x0) / scale, y = (event.getY() - y0) / scale;
            InlineNumber number = hit.find(x, y);
            if (number != null && number.scope != null) {
                numberTaps.begin(event, number.scope, number.address, () -> {
                    InlineNumber now = hit.find(x, y);
                    return isShown() && now != null && now.scope == number.scope && now.address == number.address;
                }, () -> { number.apply.accept(number.defaultValue); invalidate(); },
                    e -> editInlineNumber(e, (left, top) -> number));
                return true;
            }
            numberTaps.clear();
            if (number == null) return false;
            return editInlineNumber(event, (left, top) -> number);
        }
        return numberTaps.event(event) || editInlineNumber(event, hit);
    }

    private boolean editInlineNumber(MotionEvent event, NumberAt hit) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            inlineNumber = hit.find((event.getX() - x0) / scale, (event.getY() - y0) / scale);
            if (inlineNumber == null) return false;
            numberPointer = event.getPointerId(0);
        }
        InlineNumber number = inlineNumber;
        if (number == null) return false;
        int pointer = event.findPointerIndex(numberPointer);
        if (action == MotionEvent.ACTION_CANCEL || pointer < 0) {
            inlineNumber = null;
            invalidate();
            return true;
        }
        boolean released = action == MotionEvent.ACTION_UP
            || action == MotionEvent.ACTION_POINTER_UP && pointer == event.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE || released) {
            float x = (event.getX(pointer) - x0) / scale;
            float t = (x - number.x - NUMBER_INSET) / (number.width - 2 * NUMBER_INSET);
            numberValue = number.min + Math.round((number.max - number.min) * Math.max(0, Math.min(1, t)));
            if (released) {
                inlineNumber = null;
                if (numberValue != number.initial) number.apply.accept(numberValue);
                performClick();
            }
            invalidate();
        }
        return true;
    }

    final void fieldTextPair(Canvas c, String label, String value, int x, float baseline, int width,
                             int labelSize, int valueSize) {
        paint.setTextSize(valueSize);
        int valueWidth = Math.min(width, (int) Math.ceil(paint.measureText(value)));
        fittedText(c, label, x, baseline, labelSize, width - valueWidth - 6, DIM);
        fittedText(c, value, x + width - valueWidth, baseline, valueSize, valueWidth, TEXT);
    }

    final void fittedText(Canvas c, String label, int x, float y, float size, int available, int ink) {
        if (available <= 0) return;
        paint.setTextSize(size);
        float width = paint.measureText(label);
        if (width <= available) {
            text(c, label, x, y, size, ink);
        } else {
            float remaining = available - paint.measureText("…");
            if (remaining < 0) return;
            int length = paint.breakText(label, true, remaining, null);
            text(c, label.substring(0, length) + "…", x, y, size, ink);
        }
    }



    final void deckTab(Canvas c, String label, int x, int width, int baseline, int bottom, boolean selected) {
        deckTab(c, label, x, width, baseline, bottom, selected, selected ? TEXT : DIM, HIT);
    }

    final void deckTab(Canvas c, String label, int x, int width, int baseline, int bottom, boolean selected,
                       int labelInk, int underlineInk) {
        label = caps(label);
        Typeface regular = paint.getTypeface();
        paint.setTypeface(deckMedium);
        paint.setTextSize(17);
        float size = Math.min(17, 17 * (width - 10) / paint.measureText(label));
        centered(c, label, x, baseline, width, size, labelInk);
        paint.setTypeface(regular);
        int rule = selected ? 3 : 1;
        fill(c, x + 12, bottom - rule, width - 24, rule, selected ? underlineInk : LINE);
    }

    final void slider(Canvas c, float x, float y, float width, float position, float origin, int accent) {
        float handle = x + width * position, base = x + width * origin;
        fill(c, x, y - 1, width, 3, LINE);
        fill(c, Math.min(base, handle), y - 1, Math.abs(handle - base), 3, accent);
        fill(c, handle - 2.5f, y - 8, 5, 17, accent);
    }

    final void showFieldChoices(int x, int y, int height, String[] choices, int selected, IntConsumer select) {
        if (choicesPopup != null) choicesPopup.dismiss();
        ListPopupWindow menu = new ListPopupWindow(getContext());
        menu.setAnchorView(this);
        menu.setModal(true);
        menu.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        paint.setTextSize(17);
        float widest = 0;
        for (String choice : choices) widest = Math.max(widest, paint.measureText(caps(choice)));
        int width = Math.min(getWidth(), Math.round(Math.max(164, widest + 70) * scale));
        menu.setWidth(width);
        menu.setHorizontalOffset(Math.min(getWidth() - width, Math.round(x0 + x * scale)));
        menu.setBackgroundDrawable(DeckStyle.surface(getContext(), PANEL, LINE));
        int boxTop = Math.round(y0 + y * scale);
        int boxBottom = Math.round(y0 + (y + height) * scale);
        int rowHeight = Math.round(48 * getResources().getDisplayMetrics().density);
        int divider = Math.max(1, DeckStyle.dp(getContext(), 1));
        int margin = DeckStyle.dp(getContext(), 6);
        int contentHeight = rowHeight * choices.length + divider * (choices.length + 1);
        int menuHeight = Math.min(contentHeight, Math.max(1, getHeight() - 2 * margin));
        int anchorY = getHeight() - margin - boxBottom >= menuHeight ? boxBottom : boxTop - menuHeight;
        menu.setHeight(menuHeight);
        menu.setVerticalOffset(Math.max(margin, anchorY) - getHeight());
        String[] labels = new String[choices.length];
        for (int i = 0; i < labels.length; ++i) labels[i] = caps(choices[i]);
        menu.setAdapter(DeckStyle.choices(getContext(), labels, true, 17 * scale));
        menu.setOnDismissListener(() -> choicesPopup = null);
        menu.setOnItemClickListener((parent, view, position, id) -> {
            menu.dismiss();
            select.accept(position);
        });
        choicesPopup = menu;
        menu.show();
        ListView list = menu.getListView();
        if (list != null) {
            DeckStyle.styleList(list);
            list.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
            if (selected >= 0) {
                list.setItemChecked(selected, true);
                menu.setSelection(selected);
            }
        }
    }

    final boolean choosingField() { return choicesPopup != null; }

    @Override protected void onDetachedFromWindow() {
        if (choicesPopup != null) choicesPopup.dismiss();
        super.onDetachedFromWindow();
    }

    static float logOctaves(float hz) {
        return (float) (Math.log(Math.max(20, hz) / 20f) / Math.log(2.0));
    }

    static float envelopeY(float fraction, float bottom, float height) {
        return bottom - height * Math.max(0f, Math.min(1f, fraction));
    }

    final void drawAdsrTrace(Canvas c, int[] values, float timeScale, int color, boolean reference,
                             boolean filter, float range, float bottom, float height) {
        float base = filter ? logOctaves(values[5]) / range : 0f;
        float amount = 1f;
        if (filter) amount = values[8] > 0 ? Math.min(logOctaves(values[8]), range) / range - base : .04f * values[7] / range;
        int attack = values[0], decay = values[1], release = values[3], gate = values[4];
        float sustain = values[2] / 100f;
        int attackEnd = Math.min(attack, gate), decayEnd = Math.min(attack + decay, gate);
        float curve = .01f * values[filter ? 9 : 6];
        float attackFraction = attack == 0 ? 1 : attackEnd / (float) attack;
        float peak = attackProgress(attackFraction, curve);
        envelopeTrace.rewind();
        envelopeTrace.moveTo(envelopeX(0, timeScale), envelopeY(base, bottom, height));
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f;
            envelopePoint(attackEnd * fraction, base + amount * attackProgress(attackFraction * fraction, curve), timeScale, bottom, height);
        }
        if (gate >= attack) {
            if (decay == 0) {
                envelopePoint(attackEnd, base + amount * sustain, timeScale, bottom, height);
            } else {
                for (int i = 1; i <= 12; ++i) {
                    float elapsed = (decayEnd - attackEnd) * (i / 12f);
                    float remaining = 1 - elapsed / decay;
                    float level = sustain + (1 - sustain) * remaining;
                    envelopePoint(attackEnd + elapsed, base + amount * level, timeScale, bottom, height);
                }
            }
        }
        float remaining = decay == 0 ? 0 : Math.max(0, 1 - (gate - attack) / (float) decay);
        float tail = gate < attack ? peak : sustain + (1 - sustain) * remaining;
        envelopePoint(gate, base + amount * tail, timeScale, bottom, height);
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f, decayFraction = 1 - fraction;
            envelopePoint(gate + release * fraction, base + amount * tail * decayFraction, timeScale, bottom, height);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(reference ? 1.5f : 2.4f);
        paint.setPathEffect(reference ? envelopeDashes : null);
        paint.setColor(color);
        c.drawPath(envelopeTrace, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
    }

    private static float attackProgress(float t, float curve) { return t + curve * t * (1 - t); }

    static float envelopeX(float ms, float timeScale) {
        return DECK_LEFT + 13 + (float) Math.sqrt(ms) * timeScale;
    }

    private void envelopePoint(float ms, float level, float timeScale, float bottom, float height) {
        envelopeTrace.lineTo(envelopeX(ms, timeScale), envelopeY(level, bottom, height));
    }

}
