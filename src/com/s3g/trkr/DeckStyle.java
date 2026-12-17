package com.s3g.trkr;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckedTextView;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;

import static com.s3g.trkr.PanelView.BACK;
import static com.s3g.trkr.PanelView.DECK_PLOT_BG;
import static com.s3g.trkr.PanelView.DIM;
import static com.s3g.trkr.PanelView.HIT;
import static com.s3g.trkr.PanelView.LINE;
import static com.s3g.trkr.PanelView.PANEL;
import static com.s3g.trkr.PanelView.TEXT;

/** Typography and controls shared by the deck and its floating windows. */
final class DeckStyle {
    private static Typeface regular, medium;
    private static final int FOCUSED = 0xff2f3d2f;

    private DeckStyle() {}

    static Typeface regular(Context c) {
        if (regular == null) regular = Typeface.createFromAsset(c.getAssets(), "fonts/IBMPlexMono-Regular.ttf");
        return regular;
    }

    static Typeface medium(Context c) {
        if (medium == null) medium = Typeface.createFromAsset(c.getAssets(), "fonts/IBMPlexMono-Medium.ttf");
        return medium;
    }

    static int dp(Context c, float value) { return Math.round(value * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable surface(Context c, int fill, int border) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setStroke(Math.max(1, dp(c, 1)), border);
        return drawable;
    }

    private static Drawable control(Context c, boolean primary) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, surface(c, primary ? 0xffbdd190 : FOCUSED, HIT));
        states.addState(new int[]{android.R.attr.state_focused}, surface(c, primary ? HIT : FOCUSED, HIT));
        states.addState(new int[0], new ColorDrawable(primary ? HIT : PANEL));
        return states;
    }

    static void label(TextView label) {
        label.setTypeface(regular(label.getContext()));
        label.setTextColor(TEXT);
        label.setTextSize(14);
    }

    static TextView label(Context context) {
        TextView label = new TextView(context);
        label(label);
        return label;
    }

    static void styleButton(Button button, boolean primary) {
        Context c = button.getContext();
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setBackground(control(c, primary));
        button.setTextColor(primary ? BACK : TEXT);
        button.setTypeface(medium(c));
        button.setTextSize(14);
        button.setAllCaps(true);
        button.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
        button.setMinimumWidth(0);
        button.setMinWidth(0);
        button.setMinimumHeight(dp(c, 48));
        button.setMinHeight(dp(c, 48));
    }

    static EditText input(Context context) {
        EditText field = new EditText(context);
        field.setTextColor(TEXT);
        field.setHintTextColor(DIM);
        field.setTypeface(regular(context));
        field.setTextSize(17);
        field.setBackgroundTintList(null);
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, surface(context, DECK_PLOT_BG, HIT));
        background.addState(new int[0], surface(context, DECK_PLOT_BG, LINE));
        field.setBackground(background);
        field.setMinimumHeight(dp(context, 48));
        field.setPadding(dp(context, 12), dp(context, 9), dp(context, 12), dp(context, 9));
        field.setImeOptions(field.getImeOptions() | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_FLAG_NO_FULLSCREEN);
        return field;
    }

    static SeekBar slider(Context context) {
        SeekBar slider = new SeekBar(context);
        int width = dp(context, 5), height = dp(context, 18);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setColor(HIT);
        thumb.setSize(width, height);
        GradientDrawable base = new GradientDrawable();
        base.setColor(LINE);
        base.setSize(dp(context, 1), dp(context, 2));
        GradientDrawable amount = new GradientDrawable();
        amount.setColor(HIT);
        amount.setSize(dp(context, 1), dp(context, 2));
        LayerDrawable track = new LayerDrawable(new Drawable[]{base,
            new ClipDrawable(amount, Gravity.START, ClipDrawable.HORIZONTAL)});
        track.setId(0, android.R.id.background);
        track.setId(1, android.R.id.progress);
        for (int i = 0; i < 2; ++i) {
            track.setLayerHeight(i, dp(context, 2));
            track.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
        }
        slider.setThumbTintList(null);
        slider.setProgressTintList(null);
        slider.setProgressBackgroundTintList(null);
        slider.setProgressDrawable(track);
        slider.setThumb(thumb);
        slider.setThumbOffset(width / 2);
        slider.setMinimumHeight(dp(context, 48));
        slider.setPadding(dp(context, 10), 0, dp(context, 10), 0);
        StateListDrawable focus = new StateListDrawable();
        focus.addState(new int[]{android.R.attr.state_focused}, surface(context, PANEL, HIT));
        focus.addState(new int[0], new ColorDrawable(DECK_PLOT_BG));
        slider.setBackground(focus);
        return slider;
    }

    static Drawable checkMark(Context c) { return checkMark(c, DECK_PLOT_BG); }

    private static Drawable checkMark(Context c, int fill) {
        StateListDrawable marks = new StateListDrawable();
        GradientDrawable active = surface(c, HIT, HIT), idle = surface(c, fill, DIM);
        active.setSize(dp(c, 12), dp(c, 12));
        idle.setSize(dp(c, 12), dp(c, 12));
        marks.addState(new int[]{android.R.attr.state_checked}, active);
        marks.addState(new int[0], idle);
        return marks;
    }

    static BaseAdapter choices(Context context, String[] labels, boolean checkable, float textPixels) {
        return choices(context, labels, checkable, textPixels, false);
    }

    static BaseAdapter choices(Context context, String[] labels, boolean checkable, float textPixels, boolean sceneStyle) {
        return new BaseAdapter() {
            @Override public int getCount() { return labels.length; }
            @Override public String getItem(int position) { return labels[position]; }
            @Override public long getItemId(int position) { return position; }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                CheckedTextView row = (CheckedTextView) convertView;
                if (row == null) {
                    row = new CheckedTextView(context);
                    label(row);
                    if (textPixels > 0) row.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPixels);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setSingleLine(true);
                    row.setEllipsize(TextUtils.TruncateAt.END);
                    row.setMinimumHeight(dp(context, 48));
                    row.setPadding(dp(context, 12), 0, dp(context, 12), 0);
                    if (checkable) row.setCheckMarkDrawable(checkMark(context, sceneStyle ? BACK : DECK_PLOT_BG));
                    StateListDrawable background = new StateListDrawable();
                    background.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(FOCUSED));
                    background.addState(new int[]{android.R.attr.state_selected}, surface(context, FOCUSED, HIT));
                    background.addState(new int[]{android.R.attr.state_checked}, new ColorDrawable(FOCUSED));
                    background.addState(new int[0], new ColorDrawable(PANEL));
                    row.setBackground(background);
                    if (sceneStyle) menuRow(row);
                }
                row.setText(labels[position]);
                return row;
            }
        };
    }

    static void menuRow(TextView row) {
        Context context = row.getContext();
        label(row);
        row.setIncludeFontPadding(false);
        row.setSingleLine(true);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 46));
        row.setPaddingRelative(dp(context, 12), 0, dp(context, 12), 0);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(FOCUSED));
        states.addState(new int[]{android.R.attr.state_selected}, surface(context, FOCUSED, HIT));
        states.addState(new int[]{android.R.attr.state_activated}, new ColorDrawable(FOCUSED));
        states.addState(new int[0], new ColorDrawable(PANEL));
        row.setBackground(states);
    }

    static void menuToggle(android.widget.CheckBox box) {
        label(box);
        box.setIncludeFontPadding(false);
        box.setButtonTintList(null);
        Context context = box.getContext();
        box.setButtonDrawable(new android.graphics.drawable.InsetDrawable(checkMark(context, BACK), dp(context, 10), 0, dp(context, 10), 0));
        box.setPadding(0, 0, 0, 0);
        box.setBackground(new ColorDrawable(PANEL));
    }

    static void action(Button button, int background, int ink) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, surface(button.getContext(), background, HIT));
        states.addState(new int[]{android.R.attr.state_focused}, surface(button.getContext(), background, HIT));
        states.addState(new int[0], new ColorDrawable(background));
        button.setBackground(states);
        button.setTextColor(colors(ink));
    }
    static void choice(Button button) {
        Context c = button.getContext();
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, surface(c, FOCUSED, HIT));
        states.addState(new int[]{android.R.attr.state_focused}, surface(c, PANEL, HIT));
        states.addState(new int[0], surface(c, PANEL, LINE));
        button.setBackground(states);
    }

    static void engineOption(Button button, String name, boolean current, boolean cursor) {
        String label = current ? "✓ " + name : name;
        if (!TextUtils.equals(label, button.getText())) button.setText(label);
        button.setContentDescription(name);
        button.setSelected(current);
        action(button, cursor ? FOCUSED : BACK, current ? HIT : TEXT);
        button.setForeground(cursor ? surface(button.getContext(), 0x00000000, HIT) : null);
    }

    static void toggle(Button button, boolean on, int accent) {
        action(button, on ? FOCUSED : BACK, on ? accent : DIM);
        button.setSelected(on);
    }

    static void tab(Button button, boolean selected, int accent) {
        StateListDrawable states = new StateListDrawable();
        int ink = selected ? accent : LINE;
        int height = Math.max(1, dp(button.getContext(), selected ? 2 : 1));
        states.addState(new int[]{android.R.attr.state_pressed}, tabSurface(FOCUSED, ink, height));
        states.addState(new int[]{android.R.attr.state_focused}, new LayerDrawable(new Drawable[]{
                tabSurface(BACK, ink, height), surface(button.getContext(), 0x00000000, accent)}));
        states.addState(new int[0], tabSurface(BACK, ink, height));
        button.setBackground(states);
        button.setTextColor(colors(selected ? accent : DIM));
        button.setSelected(selected);
    }
    private static ColorStateList colors(int ink) {
        return new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{DIM, ink});
    }
    private static Drawable tabSurface(int face, int rule, int height) {
        LayerDrawable background = new LayerDrawable(new Drawable[]{new ColorDrawable(face), new ColorDrawable(rule)});
        background.setLayerHeight(1, height);
        background.setLayerGravity(1, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        return background;
    }

    static void sceneButton(Button button, boolean primary) {
        styleButton(button, primary);
        button.setIncludeFontPadding(false);
        button.setMaxLines(2);
        button.setMinHeight(dp(button.getContext(), 46));
        button.setMinimumHeight(dp(button.getContext(), 46));
        button.setTextColor(new android.content.res.ColorStateList(
            new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{DIM, primary ? BACK : TEXT}));
    }

    static EditText sceneInput(Context context) {
        EditText input = input(context);
        input.setIncludeFontPadding(false);
        input.setTextSize(14);
        input.setMinimumHeight(dp(context, 44));
        input.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, surface(context, BACK, HIT));
        states.addState(new int[0], surface(context, BACK, LINE));
        input.setBackground(states);
        return input;
    }

    static void styleList(ListView list) {
        list.setDivider(new ColorDrawable(LINE));
        list.setDividerHeight(Math.max(1, dp(list.getContext(), 1)));
        list.setSelector(new ColorDrawable(FOCUSED));
        list.setCacheColorHint(0);
    }
}
