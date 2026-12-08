package com.s3g.trkr;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.text.TextUtils;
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
    static final int TEXT = 0xffeaf0e5, HIT = 0xffd8f1a6;
    static final int[] COLORS = {0xffef6d66, 0xffffd166, 0xff76a9fa, 0xff70cf8e};
    static final int WIDTH = 620, HEIGHT = 540;
    static final int DECK_LEFT = 24, DECK_RIGHT = 600, DECK_WIDTH = DECK_RIGHT - DECK_LEFT;
    private static final int DECK_FOOT_TOP = 478, DECK_FOOT_BOTTOM = 535, BUTTON_GAP = 6;
    static final int FOOT_PLAY = 0, FOOT_AUDITION = 1, FOOT_LEFT = 2, FOOT_MIDDLE = 3, FOOT_RIGHT = 4;
    static final int DECK_PLOT_BG = 0xff101411;
    static final int[] FILTER_TRACE_FIELDS = {
        VoicePatch.F_ATTACK, VoicePatch.F_DECAY, VoicePatch.F_SUSTAIN, VoicePatch.F_RELEASE,
        VoicePatch.GATE, VoicePatch.CUTOFF, VoicePatch.RESONANCE, VoicePatch.AMOUNT, VoicePatch.PEAK_CUTOFF
    };
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path envelopeTrace = new Path();
    private final DashPathEffect envelopeDashes = new DashPathEffect(new float[]{5, 4}, 0);
    float scale, x0, y0;
    private ListPopupWindow choicesPopup;
    private Typeface deckMedium;
    private static final int NUMBER_INSET = 10;
    private InlineNumber inlineNumber;
    private int numberPointer = -1, numberValue;

    interface NumberAt { InlineNumber find(float x, float y); }

    static final class InlineNumber {
        final int x, y, width, min, max, initial;
        final IntConsumer apply;

        InlineNumber(int x, int y, int width, int min, int max, int initial, IntConsumer apply) {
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

    // Keep the two transport buttons at Edit's original positions.
    // Three smaller slots on the right accommodate actions such as lock undo, bypass and clear.
    private static int footerX(int slot) {
        return DECK_LEFT + Math.min(slot, FOOT_LEFT) * (DECK_WIDTH / 4)
            + Math.max(0, slot - FOOT_LEFT) * (DECK_WIDTH / 6);
    }

    static int footerSlot(float x, float y) {
        if (y < DECK_FOOT_TOP || y >= DECK_FOOT_BOTTOM) return -1;
        for (int slot = FOOT_PLAY; slot <= FOOT_RIGHT; ++slot)
            if (x >= footerX(slot) && x < footerX(slot + 1) - BUTTON_GAP) return slot;
        return -1;
    }

    final void footerRule(Canvas c) {
        fill(c, DECK_LEFT, DECK_FOOT_TOP - 3, DECK_WIDTH - BUTTON_GAP, 1, LINE);
    }

    final void footer(Canvas c, int slot, String label, boolean primary) {
        footer(c, slot, label, primary, TEXT);
    }

    final void footer(Canvas c, int slot, String label, boolean primary, int ink) {
        int x = footerX(slot), width = footerX(slot + 1) - x - BUTTON_GAP;
        deckAction(c, label, x, DECK_FOOT_TOP, width, DECK_FOOT_BOTTOM - DECK_FOOT_TOP, primary, ink);
    }

    static String playbackLabel(boolean playing) { return playing ? "Pause" : "Play"; }

    final void deckAction(Canvas c, String label, int x, int y, int width, int height, boolean primary, int ink) {
        label = caps(label);
        fill(c, x, y, width, height, primary ? HIT : PANEL);
        paint.setTextSize(16);
        float size = Math.min(16, 16 * (width - 14) / paint.measureText(label));
        centered(c, label, x, y + height * .5f + 5, width, size, primary ? BACK : ink);
    }

    final void deckField(Canvas c, String label, String value, int x, int y, int width, int height, int ink) {
        deckField(c, label, value, x, y, width, height, ink, false);
    }

    final void deckField(Canvas c, String label, String value, int x, int y, int width, int height, int ink, boolean focused) {
        controlSurface(c, x, y, width, height, focused, false);
        text(c, caps(label), x + 8, y + 17, 13, DIM);
        fittedText(c, value, x + 8, y + height - 12, 19, width - 16, ink);
    }

    final void controlSurface(Canvas c, int x, int y, int width, int height, boolean focused, boolean adjusting) {
        if (focused) fill(c, x, y, width, height, PANEL);
        fill(c, x, y, width, focused ? 2 : 1, focused ? HIT : LINE);
        if (focused && adjusting) fill(c, x, y, 3, height, HIT);
    }

    final void inlineField(Canvas c, String label, int x, int y, int width, int height,
                           int min, int max, int value, IntFunction<String> display) {
        boolean adjusting = inlineNumber != null && inlineNumber.x == x && inlineNumber.y == y;
        if (adjusting) value = numberValue;
        controlSurface(c, x, y, width, height, adjusting, adjusting);
        int track = width - NUMBER_INSET * 2;
        boolean compact = height < 50;
        String readout = caps(display.apply(value));
        if (compact) {
            text(c, caps(label), x + NUMBER_INSET, y + 16, 12, DIM);
            paint.setTextSize(13);
            text(c, readout, x + width - NUMBER_INSET - paint.measureText(readout), y + 16, 13, TEXT);
        } else {
            text(c, caps(label), x + NUMBER_INSET, y + 15, 13, DIM);
            fittedText(c, readout, x + NUMBER_INSET, y + 35, 18, track, TEXT);
        }
        slider(c, x + NUMBER_INSET, y + height - 9, track, max > min ? (value - min) / (float) (max - min) : 0f, 0, HIT);
    }

    final boolean touchInlineNumber(MotionEvent event, NumberAt hit) {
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

    final void fittedText(Canvas c, String label, int x, int y, int size, int available, int ink) {
        paint.setTextSize(size);
        float width = paint.measureText(label);
        if (width <= available) {
            text(c, label, x, y, size, ink);
        } else {
            int length = paint.breakText(label, true, available - paint.measureText("…"), null);
            text(c, label.substring(0, length) + "…", x, y, size, ink);
        }
    }

    final void primaryTab(Canvas c, String label, float x, float baseline, int size, boolean selected) {
        Typeface regular = paint.getTypeface();
        if (selected) paint.setTypeface(deckMedium);
        text(c, label, x, baseline, size, selected ? HIT : DIM);
        paint.setTypeface(regular);
    }

    final void deckTab(Canvas c, String label, int x, int width, int baseline, int bottom, boolean selected) {
        deckTab(c, label, x, width, baseline, bottom, selected, selected ? TEXT : DIM, HIT);
    }

    final void deckTab(Canvas c, String label, int x, int width, int baseline, int bottom, boolean selected,
                       int labelInk, int underlineInk) {
        label = caps(label);
        Typeface regular = paint.getTypeface();
        if (selected) paint.setTypeface(deckMedium);
        paint.setTextSize(17);
        float size = Math.min(17, 17 * (width - 10) / paint.measureText(label));
        centered(c, label, x, baseline, width, size, labelInk);
        paint.setTypeface(regular);
        if (selected) fill(c, x + 12, bottom - 3, width - 24, 3, underlineInk);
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

    static float envelopeY(float fraction, int bottom, int height) {
        return bottom - height * Math.max(0f, Math.min(1f, fraction));
    }

    final void drawAdsrTrace(Canvas c, int[] values, float timeScale, int color, boolean reference,
                             boolean filter, float range, int bottom, int height) {
        float base = filter ? logOctaves(values[5]) / range : 0f;
        float amount = 1f;
        if (filter) amount = values[8] > 0 ? Math.min(logOctaves(values[8]), range) / range - base : .04f * values[7] / range;
        int attack = values[0], decay = values[1], release = values[3], gate = values[4];
        float sustain = values[2] / 100f;
        int attackEnd = Math.min(attack, gate), decayEnd = Math.min(attack + decay, gate);
        float peak = attack == 0 ? 1 : attackEnd / (float) attack;
        envelopeTrace.rewind();
        envelopeTrace.moveTo(25, envelopeY(base, bottom, height));
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f;
            envelopePoint(attackEnd * fraction, base + amount * peak * fraction, timeScale, bottom, height);
        }
        if (gate >= attack) {
            if (decay == 0) {
                envelopePoint(attackEnd, base + amount * sustain, timeScale, bottom, height);
            } else {
                for (int i = 1; i <= 12; ++i) {
                    float elapsed = (decayEnd - attackEnd) * (i / 12f);
                    float remaining = 1 - elapsed / decay;
                    float level = sustain + (1 - sustain) * remaining * remaining;
                    envelopePoint(attackEnd + elapsed, base + amount * level, timeScale, bottom, height);
                }
            }
        }
        float remaining = decay == 0 ? 0 : Math.max(0, 1 - (gate - attack) / (float) decay);
        float tail = gate < attack ? peak : sustain + (1 - sustain) * remaining * remaining;
        envelopePoint(gate, base + amount * tail, timeScale, bottom, height);
        for (int i = 1; i <= 12; ++i) {
            float fraction = i / 12f, decayFraction = 1 - fraction;
            envelopePoint(gate + release * fraction, base + amount * tail * decayFraction * decayFraction, timeScale, bottom, height);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(reference ? 1.5f : 2.4f);
        paint.setPathEffect(reference ? envelopeDashes : null);
        paint.setColor(color);
        c.drawPath(envelopeTrace, paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
    }

    static float envelopeX(float ms, float timeScale) {
        return 25 + (float) Math.sqrt(ms) * timeScale;
    }

    private void envelopePoint(float ms, float level, float timeScale, int bottom, int height) {
        envelopeTrace.lineTo(envelopeX(ms, timeScale), envelopeY(level, bottom, height));
    }

}
