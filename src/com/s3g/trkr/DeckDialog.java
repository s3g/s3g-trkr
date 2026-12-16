package com.s3g.trkr;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import static com.s3g.trkr.DeckStyle.dp;
import static com.s3g.trkr.PanelView.BACK;
import static com.s3g.trkr.PanelView.DIM;
import static com.s3g.trkr.PanelView.LINE;

/** Compact in-app window with a fixed title and actions and a scrollable body. */
final class DeckDialog extends Dialog {
    private final TextView title;
    private final boolean sceneStyle;
    private final Button[] buttons = new Button[3];
    private final ListView choices;
    private final int selected;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private DeckDialog(Builder builder) {
        super(builder.context);
        Context c = builder.context;
        sceneStyle = builder.sceneStyle;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(0));
        window.setDimAmount(.58f);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        TrkrActivity.immersive(window);
        setCanceledOnTouchOutside(true);

        LinearLayout panel = new LinearLayout(c) {
            @Override protected void onMeasure(int width, int height) {
                int limit = Math.round(getResources().getDisplayMetrics().heightPixels * .91f);
                if (MeasureSpec.getMode(height) != MeasureSpec.UNSPECIFIED)
                    limit = Math.min(limit, MeasureSpec.getSize(height));
                super.onMeasure(width, MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST));
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setFocusableInTouchMode(true);
        panel.setBackground(DeckStyle.surface(c, BACK, LINE));
        int inset = dp(c, 14);
        panel.setPadding(inset, inset, inset, inset);

        title = DeckStyle.label(c);
        title.setTypeface(DeckStyle.medium(c));
        title.setTextSize(sceneStyle ? 18 : 19);
        if (sceneStyle) {
            title.setTextColor(PanelView.HIT);
            title.setIncludeFontPadding(false);
        }
        title.setAllCaps(true);
        if (android.os.Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        title.setPadding(0, 0, 0, dp(c, sceneStyle ? 10 : 11));
        setTitle(builder.title);
        panel.addView(title, new LinearLayout.LayoutParams(MATCH, WRAP));
        rule(panel);

        selected = builder.selected;
        if (builder.labels != null) {
            choices = new ListView(c);
            DeckStyle.styleList(choices);
            choices.setChoiceMode(builder.choiceMode);
            if (builder.message != null) choices.addHeaderView(message(c, builder.message), null, false);
            choices.setAdapter(DeckStyle.choices(c, builder.labels,
                builder.choiceMode != ListView.CHOICE_MODE_NONE, 0, sceneStyle));
            final int headers = choices.getHeaderViewsCount();
            if (builder.checked != null) {
                for (int i = 0; i < builder.labels.length; ++i)
                    if (builder.checked[i]) choices.setItemChecked(i + headers, true);
            }
            choices.setOnItemClickListener((parent, row, position, id) -> {
                int index = position - headers;
                if (builder.multiple != null) {
                    boolean checked = choices.isItemChecked(position);
                    if (builder.checked != null) builder.checked[index] = checked;
                    builder.multiple.onClick(this, index, checked);
                } else {
                    builder.pick.onClick(this, index);
                    if (sceneStyle || builder.choiceMode == ListView.CHOICE_MODE_NONE) dismiss();
                }
            });
            LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(MATCH, WRAP, 1);
            if (sceneStyle) place.topMargin = dp(c, 8);
            panel.addView(choices, place);
        } else {
            choices = null;
            if (sceneStyle && builder.message != null && builder.body == null) {
                TextView message = DeckStyle.label(c);
                message.setIncludeFontPadding(false);
                message.setTextColor(DIM);
                message.setText(builder.message);
                message.setPadding(0, dp(c, 10), 0, dp(c, 10));
                ScrollView scroll = new ScrollView(c);
                scroll.addView(message, new ScrollView.LayoutParams(MATCH, WRAP));
                panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
            } else if (builder.body != null && (sceneStyle || builder.body instanceof ScrollView) && builder.message == null) {
                panel.addView(builder.body, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
            } else if (builder.body != null || builder.message != null) {
                LinearLayout fields = new LinearLayout(c);
                fields.setOrientation(LinearLayout.VERTICAL);
                fields.setPadding(0, dp(c, 8), 0, dp(c, 6));
                if (builder.message != null) fields.addView(message(c, builder.message));
                if (builder.body != null) fields.addView(builder.body, new LinearLayout.LayoutParams(MATCH, WRAP));
                ScrollView scroll = new ScrollView(c);
                scroll.addView(fields);
                panel.addView(scroll, new LinearLayout.LayoutParams(MATCH, WRAP, 1));
            }
        }

        LinearLayout actions = new LinearLayout(c);
        actions.setGravity(Gravity.END);
        for (int which : new int[]{BUTTON_NEUTRAL, BUTTON_NEGATIVE, BUTTON_POSITIVE}) {
            String label = builder.buttonLabels[-which - 1];
            if (label == null) continue;
            addButton(c, actions, label, builder.buttonClicks[-which - 1], which);
        }
        if (actions.getChildCount() != 0) {
            View separator = new View(c);
            separator.setBackgroundColor(LINE);
            LinearLayout.LayoutParams line = new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(c, 1)));
            if (sceneStyle) line.topMargin = dp(c, 8);
            panel.addView(separator, line);
            actions.setPadding(0, dp(c, sceneStyle ? 8 : 9), 0, 0);
            panel.addView(actions, new LinearLayout.LayoutParams(MATCH, WRAP));
        }
        setContentView(panel);
    }

    private void addButton(Context c, LinearLayout actions, String name, DialogInterface.OnClickListener listener, int which) {
        Button button = new Button(c);
        if (sceneStyle) DeckStyle.sceneButton(button, which == BUTTON_POSITIVE);
        else DeckStyle.styleButton(button, which == BUTTON_POSITIVE);
        button.setText(name);
        button.setMaxLines(2);
        button.setOnClickListener(view -> {
            if (listener != null) listener.onClick(this, which);
            dismiss();
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, sceneStyle ? WRAP : MATCH, 1);
        if (actions.getChildCount() != 0) params.setMarginStart(dp(c, 6));
        actions.addView(button, params);
        buttons[-which - 1] = button;
    }

    private static TextView message(Context c, String text) {
        TextView message = DeckStyle.label(c);
        message.setTextColor(DIM);
        message.setText(text);
        message.setPadding(0, dp(c, 6), 0, dp(c, 10));
        return message;
    }

    private static void rule(LinearLayout parent) {
        View line = new View(parent.getContext());
        line.setBackgroundColor(LINE);
        parent.addView(line, new LinearLayout.LayoutParams(MATCH, Math.max(1, dp(parent.getContext(), 1))));
    }

    @Override public void setTitle(CharSequence text) {
        super.setTitle(text);
        if (title != null) title.setText(text);
    }

    @Override protected void onStart() {
        super.onStart();
        Context c = getContext();
        int width = c.getResources().getDisplayMetrics().widthPixels;
        getWindow().setLayout(Math.min(dp(c, 560), width - dp(c, sceneStyle ? 26 : 30)), WRAP);
        if (choices != null && selected >= 0) {
            int index = selected + choices.getHeaderViewsCount();
            choices.setItemChecked(index, true);
            choices.setSelection(index);
        }
    }

    Button getButton(int which) { return buttons[-which - 1]; }

    void setTitleTextSize(float size) { title.setTextSize(size); }

    void enableButton(int which, boolean enabled) {
        Button button = getButton(which);
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : .45f);
    }

    int checkedItem() {
        int position = choices.getCheckedItemPosition();
        return position < 0 ? -1 : position - choices.getHeaderViewsCount();
    }

    static final class Builder {
        private final Context context;
        private final String[] buttonLabels = new String[3];
        private final DialogInterface.OnClickListener[] buttonClicks = new DialogInterface.OnClickListener[3];
        private String title, message;
        private View body;
        private String[] labels;
        private DialogInterface.OnClickListener pick;
        private DialogInterface.OnMultiChoiceClickListener multiple;
        private boolean[] checked;
        private int selected = -1, choiceMode = ListView.CHOICE_MODE_NONE;

        Builder(Context context) { this.context = context; }
        Builder setTitle(String text) { title = text; return this; }
        Builder setMessage(String text) { message = text; return this; }
        Builder setView(View view) { body = view; return this; }
        private boolean sceneStyle;
        Builder sceneStyle() { sceneStyle = true; return this; }
        Builder setItems(String[] labels, DialogInterface.OnClickListener listener) {
            this.labels = labels;
            pick = listener;
            return this;
        }
        Builder setSingleChoiceItems(String[] labels, int selected, DialogInterface.OnClickListener listener) {
            choiceMode = ListView.CHOICE_MODE_SINGLE;
            this.selected = selected;
            return setItems(labels, listener);
        }
        Builder setMultiChoiceItems(String[] labels, boolean[] checked, DialogInterface.OnMultiChoiceClickListener listener) {
            choiceMode = ListView.CHOICE_MODE_MULTIPLE;
            this.labels = labels;
            this.checked = checked;
            multiple = listener;
            return this;
        }
        Builder setPositiveButton(String text, DialogInterface.OnClickListener listener) {
            return button(BUTTON_POSITIVE, text, listener);
        }
        Builder setNegativeButton(String text, DialogInterface.OnClickListener listener) {
            return button(BUTTON_NEGATIVE, text, listener);
        }
        Builder setNeutralButton(String text, DialogInterface.OnClickListener listener) {
            return button(BUTTON_NEUTRAL, text, listener);
        }
        private Builder button(int which, String text, DialogInterface.OnClickListener listener) {
            buttonLabels[-which - 1] = text;
            buttonClicks[-which - 1] = listener;
            return this;
        }
        DeckDialog create() { return new DeckDialog(this); }
        DeckDialog show() {
            DeckDialog dialog = create();
            dialog.show();
            return dialog;
        }
    }
}
