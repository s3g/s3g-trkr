package com.s3g.trkr;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import static com.s3g.trkr.PanelView.DIM;
import static com.s3g.trkr.PanelView.HIT;

final class EffectEditor {
    private static final TonePages.Parameter[] GLITCH = {
        glitchControl(0, "%"), glitchControl(1, "ms"), glitchControl(2, "×"), glitchControl(3, "")
    };

    private final TrkrActivity owner;
    private final Pattern pattern;
    private final int glitchHead;
    private boolean dirty;

    private EffectEditor(TrkrActivity owner, int glitchHead) {
        this.owner = owner;
        this.pattern = owner.pattern;
        this.glitchHead = glitchHead;
    }

    static void showGlitch(TrkrActivity owner, int head) {
        new EffectEditor(owner, head).show();
    }

    private static TonePages.Parameter glitchControl(int index, String unit) {
        int field = VoicePatch.GLITCH_FIELDS[index];
        String label = VoicePatch.GLITCH_LABELS[index];
        return new TonePages.Parameter(label, label, VoicePatch.min(field), VoicePatch.max(field),
            VoicePatch.defaultFor(0, field), VoicePatch.step(field), 1, unit, false, VoicePatch.choices(field));
    }

    private void show() {
        final int columns = 2;
        LinearLayout contents = new LinearLayout(owner);
        contents.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < GLITCH.length; i += columns) {
            LinearLayout row = new LinearLayout(owner);
            row.setBaselineAligned(false);
            for (int col = 0; col < columns; ++col) {
                int field = i + col;
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
                if (col > 0) cell.setMarginStart(dp(5));
                row.addView(control(field, GLITCH[field]), cell);
            }
            LinearLayout.LayoutParams placement = new LinearLayout.LayoutParams(-1, -2);
            if (i + columns < GLITCH.length) placement.bottomMargin = dp(5);
            contents.addView(row, placement);
        }
        DeckDialog dialog = owner.dialog().setTitle("Glitch · " + Pattern.PADS[glitchHead]).setView(contents)
            .setPositiveButton("Done", null).create();
        dialog.setOnDismissListener(closed -> save());
        dialog.show();
    }

    private View control(int field, TonePages.Parameter parameter) {
        int initial = value(field);
        TextView label = DeckStyle.label(owner);
        label.setText(PanelView.caps(parameter.label));
        label.setTextSize(11);
        label.setTextColor(DIM);
        TextView readout = DeckStyle.label(owner);
        readout.setText(parameter.display(initial));
        readout.setTextSize(16);
        readout.setGravity(Gravity.CENTER_VERTICAL);

        if (parameter.choices.length == 0) {
            SeekBar slider = DeckStyle.slider(owner);
            LinearLayout cell = PopupInk.parameterBox(label, readout, slider);
            int steps = parameter.logarithmic ? 1000 : (parameter.max - parameter.min) / parameter.step;
            slider.setMax(steps);
            slider.setProgress((int) Math.round(steps * parameter.sliderPosition(initial)));
            slider.setContentDescription(parameter.label);
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    if (fromUser) change(field, parameter, parameter.sliderValue((double) progress / steps), readout);
                }
                @Override public void onStartTrackingTouch(SeekBar bar) {}
                @Override public void onStopTrackingTouch(SeekBar bar) { save(); }
            });
            Runnable reset = () -> {
                if (change(field, parameter, parameter.initial, readout)) {
                    slider.setProgress((int) Math.round(steps * parameter.sliderPosition(parameter.initial)));
                    save();
                }
            };
            BoxTouch.bind(cell, reset, label, readout, slider);
            return cell;
        } else {
            LinearLayout choice = new LinearLayout(owner);
            choice.setGravity(Gravity.CENTER_VERTICAL);
            choice.addView(readout, new LinearLayout.LayoutParams(0, -2, 1));
            TextView arrow = DeckStyle.label(owner);
            arrow.setText("▾");
            arrow.setTextColor(HIT);
            choice.addView(arrow);
            LinearLayout cell = PopupInk.parameterBox(label, choice, null);
            cell.setFocusable(true);
            cell.setContentDescription(parameter.label + " " + readout.getText());
            cell.setOnClickListener(view -> {
                int next = parameter.min + (value(field) - parameter.min + 1) % parameter.choices.length;
                if (change(field, parameter, next, readout)) {
                    view.setContentDescription(parameter.label + " " + readout.getText());
                    save();
                }
            });
            BoxTouch.bind(cell, () -> {
                if (change(field, parameter, parameter.initial, readout)) {
                    cell.setContentDescription(parameter.label + " " + readout.getText());
                    save();
                }
            });
            return cell;
        }
    }

    private int value(int field) {
        return pattern.voice(glitchHead, 0, VoicePatch.GLITCH_FIELDS[field]);
    }

    private boolean change(int field, TonePages.Parameter parameter, int next, TextView readout) {
        if (owner.pattern != pattern || owner.song.active() || next == value(field)) return false;
        pattern.setVoice(glitchHead, 0, VoicePatch.GLITCH_FIELDS[field], next);
        owner.audio.change(pattern);
        readout.setText(parameter.display(next));
        owner.invalidateControls();
        dirty = true;
        return true;
    }

    private void save() {
        if (dirty && owner.pattern == pattern) owner.edited();
        dirty = false;
    }

    private int dp(int value) { return DeckStyle.dp(owner, value); }
}
