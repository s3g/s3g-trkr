package com.s3g.trkr;

import android.content.Context;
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
        states.addState(new int[0], surface(c, primary ? HIT : PANEL, primary ? HIT : LINE));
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

    static Drawable checkMark(Context c) {
        StateListDrawable marks = new StateListDrawable();
        GradientDrawable active = surface(c, HIT, HIT), idle = surface(c, DECK_PLOT_BG, DIM);
        active.setSize(dp(c, 12), dp(c, 12));
        idle.setSize(dp(c, 12), dp(c, 12));
        marks.addState(new int[]{android.R.attr.state_checked}, active);
        marks.addState(new int[0], idle);
        return marks;
    }

    static BaseAdapter choices(Context context, String[] labels, boolean checkable, float textPixels) {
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
                    if (checkable) row.setCheckMarkDrawable(checkMark(context));
                    StateListDrawable background = new StateListDrawable();
                    background.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(FOCUSED));
                    background.addState(new int[]{android.R.attr.state_selected}, surface(context, FOCUSED, HIT));
                    background.addState(new int[]{android.R.attr.state_checked}, new ColorDrawable(FOCUSED));
                    background.addState(new int[0], new ColorDrawable(PANEL));
                    row.setBackground(background);
                }
                row.setText(labels[position]);
                return row;
            }
        };
    }

    static void styleList(ListView list) {
        list.setDivider(new ColorDrawable(LINE));
        list.setDividerHeight(Math.max(1, dp(list.getContext(), 1)));
        list.setSelector(new ColorDrawable(FOCUSED));
        list.setCacheColorHint(0);
    }
}
