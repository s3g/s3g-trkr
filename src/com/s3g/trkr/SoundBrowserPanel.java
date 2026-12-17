package com.s3g.trkr;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import static com.s3g.trkr.PanelView.*;

/** The upper-screen sound browser uses ROUT's native controls and dimensions. */
final class SoundBrowserPanel extends LinearLayout {
    private static final int VISIBLE_ROWS = SoundBrowser.VISIBLE_ROWS;
    private final TrkrActivity owner;
    private final SoundBrowser model;
    private final Button enginePicker, up, down, audition, autoButton, load;
    private final Button[] engineButtons;
    private final TextView[] rows = new TextView[VISIBLE_ROWS], details = new TextView[VISIBLE_ROWS];
    private final LinearLayout[] presetRows = new LinearLayout[VISIBLE_ROWS];
    private final LinearLayout engineChoices, browser, categoryRow;
    private final TextView count, help;
    private int categoryEngine = -1;

    SoundBrowserPanel(TrkrActivity owner, SoundBrowser model) {
        super(owner);
        this.owner = owner;
        this.model = model;
        engineButtons = new Button[model.engineCount()];
        setOrientation(VERTICAL);
        setBackgroundColor(BACK);
        // ROUT places its editor inside an 8 dp inset on the upper surface.
        int horizontal = dp(8) + dp(18), vertical = dp(8) * 2;
        setPadding(horizontal, vertical, horizontal, vertical);
        setClickable(true);
        setFocusableInTouchMode(true);
        setDefaultFocusHighlightEnabled(false);
        addHeader();
        enginePicker = button(this, "", -1, dp(44), 0, owner::toggleBrowserPicker);
        DeckStyle.choice(enginePicker);
        enginePicker.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        enginePicker.setPaddingRelative(dp(12), 0, dp(12), 0);

        browser = new LinearLayout(owner);
        browser.setOrientation(VERTICAL);
        addView(browser, new LayoutParams(-1, 0, 1));
        categoryRow = horizontal(browser, dp(44));
        count = text("", 12, DIM);
        browser.addView(count, new LayoutParams(-1, dp(24)));
        LinearLayout list = horizontal(browser, 0);
        list.setLayoutParams(new LayoutParams(-1, 0, 1));
        LinearLayout rowsArea = new PresetList();
        rowsArea.setOrientation(VERTICAL);
        list.addView(rowsArea, new LayoutParams(0, -1, 1));
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int slot = i;
            LinearLayout row = new LinearLayout(owner);
            row.setOrientation(VERTICAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(12), 0, dp(12), 0);
            row.setOnClickListener(view -> owner.soundBrowserChanged(model.selectPreset(model.scroll() + slot)));
            row.setFocusable(true);
            LayoutParams params = new LayoutParams(-1, 0, 1);
            params.bottomMargin = dp(2);
            rowsArea.addView(row, params);
            rows[i] = text("", 17, TEXT);
            details[i] = text("", 12, DIM);
            row.addView(rows[i], new LayoutParams(-1, -2));
            row.addView(details[i], new LayoutParams(-1, -2));
            presetRows[i] = row;
        }
        LinearLayout arrows = new LinearLayout(owner);
        arrows.setOrientation(VERTICAL);
        LayoutParams arrowParams = new LayoutParams(dp(44), -1);
        arrowParams.leftMargin = dp(6);
        list.addView(arrows, arrowParams);
        up = button(arrows, "↑", -1, 0, 1, () -> scrollPresets(model.scroll() - 1));
        up.setContentDescription("Scroll presets up");
        down = button(arrows, "↓", -1, 0, 1, () -> scrollPresets(model.scroll() + 1));
        down.setContentDescription("Scroll presets down");

        engineChoices = new LinearLayout(owner);
        engineChoices.setOrientation(VERTICAL);
        addView(engineChoices, new LayoutParams(-1, 0, 1));
        engineChoices.addView(text(model.bankMode.label, 12, DIM), new LayoutParams(-1, dp(26)));
        for (int row = 0; row < model.engineRows(); row++) {
            LinearLayout choices = horizontal(engineChoices, dp(42));
            for (int column = 0; column < 2; column++) {
                int option = column * model.engineRows() + row;
                if (option >= model.engineCount()) {
                    choices.addView(new android.view.View(owner), new LayoutParams(0, -1, 1));
                    continue;
                }
                Button choice = button(choices, SoundPresets.ENGINES[model.offeredEngine(option)], 0, -1, 1,
                        () -> owner.soundBrowserChanged(model.selectEngine(model.offeredEngine(option))));
                choice.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                choice.setPaddingRelative(dp(12), 0, dp(12), 0);
                engineButtons[option] = choice;
            }
        }

        help = text("", 12, DIM);
        addView(help, new LayoutParams(-1, dp(24)));
        LinearLayout footer = horizontal(this, dp(44));
        audition = button(footer, "Audition", 0, -1, 1, () -> owner.auditionBrowser(true));
        autoButton = button(footer, "", 0, -1, 1, owner::toggleBrowserAutoplay);
        load = button(footer, "Load", 0, -1, 1, owner::useBrowserSound);
        render();
    }

    private void addHeader() {
        LinearLayout header = new LinearLayout(owner) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                View back = getChildAt(1);
                back.getLayoutParams().width = Math.max(dp(64), MeasureSpec.getSize(widthSpec) / 6);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        header.setOrientation(HORIZONTAL);
        header.setBaselineAligned(false);
        addView(header, new LayoutParams(-1, -2));
        header.setGravity(Gravity.CENTER_VERTICAL);
        String title = "SOUND BROWSER  ·  BANK " + TrkrBanks.letter(owner.banks.selected)
                + "  /  " + Pattern.PADS[model.head];
        header.addView(text(title, 17, TEXT), new LayoutParams(0, -2, 1));
        Button back = button(header, "Back", 0, dp(46), 0, () -> {
            if (model.choosingEngine()) owner.toggleBrowserPicker();
            else owner.closeSoundBrowser();
        });
        LayoutParams backLayout = (LayoutParams) back.getLayoutParams();
        backLayout.topMargin = backLayout.bottomMargin = dp(2);
        android.view.View rule = new android.view.View(owner);
        rule.setBackgroundColor(LINE);
        LayoutParams params = new LayoutParams(-1, dp(1));
        rule.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(rule, params);
    }

    void render() {
        boolean picker = model.choosingEngine();
        enginePicker.setText(SoundPresets.ENGINES[model.engine] + (picker ? "  ▴" : "  ▾"));
        browser.setVisibility(picker ? GONE : VISIBLE);
        engineChoices.setVisibility(picker ? VISIBLE : GONE);
        for (Button control : new Button[]{audition, autoButton, load})
            control.setVisibility(picker ? INVISIBLE : VISIBLE);
        autoButton.setText(model.autoplay ? "Auto on" : "Auto off");
        DeckStyle.toggle(autoButton, model.autoplay, HIT);
        if (categoryEngine != model.engine) {
            categoryEngine = model.engine;
            categoryRow.removeAllViews();
            for (String name : model.types()) {
                int index = categoryRow.getChildCount();
                button(categoryRow, name, 0, -1, 1, () -> owner.soundBrowserChanged(model.selectType(index)));
            }
        }
        for (int i = 0; i < categoryRow.getChildCount(); i++)
            DeckStyle.tab((Button)categoryRow.getChildAt(i), model.type() == i, HIT);
        for (int i = 0; i < engineButtons.length; i++) {
            int id = model.offeredEngine(i);
            DeckStyle.engineOption(engineButtons[i], SoundPresets.ENGINES[id],
                    id == model.engine, id == model.engineFocus());
        }
        String hint = owner.browserMediaHint(model);
        help.setVisibility(owner.showHelpers || !picker && !hint.isEmpty() ? VISIBLE : INVISIBLE);
        help.setText(picker ? "D-pad selects  ·  Center loads  ·  Back returns"
                : hint.isEmpty() ? "X Y A B select lane  ·  Select opens engines" : hint);
        int first = model.scroll(), end = Math.min(first + VISIBLE_ROWS, model.rows());
        count.setText("PRESETS  " + (first + 1) + "–" + end + "/" + model.rows());
        for (int i = 0; i < VISIBLE_ROWS; ++i) {
            int index = first + i;
            LinearLayout row = presetRows[i];
            row.setVisibility(index < end ? VISIBLE : INVISIBLE);
            if (index >= end) continue;
            SoundPresets.Preset preset = model.preset(index);
            boolean selected = index == model.cursor;
            rows[i].setText(preset == null ? "KEEP SETTINGS" : preset.name);
            details[i].setText(preset == null ? "Stored lane sound" : preset.detail);
            rows[i].setTextColor(selected ? HIT : TEXT);
            row.setBackground(DeckStyle.surface(owner, selected ? ACTIVE_PANEL : PANEL, selected ? HIT : LINE));
            row.setSelected(selected);
            row.setContentDescription(rows[i].getText() + ", " + details[i].getText());
        }
        up.setEnabled(first > 0);
        down.setEnabled(first < model.lastScroll());
    }

    private void scrollPresets(int first) {
        model.scrollTo(first);
        render();
    }
    private int dp(int dp) { return DeckStyle.dp(owner, dp); }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(owner);
        DeckStyle.label(view);
        view.setIncludeFontPadding(false);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setText(value);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return view;
    }

    private LinearLayout horizontal(LinearLayout parent, int height) {
        LinearLayout row = new LinearLayout(owner);
        row.setBaselineAligned(false);
        parent.addView(row, new LayoutParams(-1, height));
        return row;
    }

    private Button button(LinearLayout parent, String title, int width, int height, float weight,
                          Runnable action) {
        Button button = new Button(owner);
        DeckStyle.sceneButton(button, false);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setText(title);
        button.setOnClickListener(view -> action.run());
        LayoutParams params = new LayoutParams(width, height, weight);
        if (parent.getChildCount() > 0 && parent.getOrientation() == HORIZONTAL) params.leftMargin = dp(5);
        if (parent.getChildCount() > 0 && parent.getOrientation() == VERTICAL) params.topMargin = dp(3);
        parent.addView(button, params);
        return button;
    }

    private final class PresetList extends LinearLayout {
        private final int slop;
        private float downY;
        private int downFirst;

        PresetList() {
            super(owner);
            slop = ViewConfiguration.get(owner).getScaledTouchSlop();
        }

        @Override public boolean onInterceptTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY = event.getY();
                downFirst = model.scroll();
            }
            if (event.getActionMasked() != MotionEvent.ACTION_MOVE
                    || Math.abs(downY - event.getY()) <= slop || model.lastScroll() == 0) return false;
            scrollForTouch(event);
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE
                    || event.getActionMasked() == MotionEvent.ACTION_UP) scrollForTouch(event);
            return true;
        }

        private void scrollForTouch(MotionEvent event) {
            float rowHeight = getHeight() / (float) VISIBLE_ROWS;
            int next = Math.max(0, Math.min(model.lastScroll(), downFirst + Math.round((downY - event.getY()) / rowHeight)));
            if (next != model.scroll()) scrollPresets(next);
        }
    }
}
