package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntConsumer;

final class BurstEditor {
    private final TrkrActivity owner;
    private final int address;
    private final Pattern pattern;
    private final int[][] drafts = new int[Burst.SLOTS][];
    private int slot;
    private int[] draft;
    private final LinearLayout panel;
    private final TextView timingLabel, pitchLabel, velocityLabel, eventLabel, countLabel;
    private final SeekBar timing, pitch, velocity, event, countBar;
    private final Ruler ruler;
    private int selected;
    private boolean updating;

    static void show(TrkrActivity owner, int address, int slot) {
        new BurstEditor(owner, address, slot).show();
    }

    private BurstEditor(TrkrActivity owner, int address, int slot) {
        this.owner = owner;
        this.address = address;
        pattern = owner.pattern;
        this.slot = slot;
        draft = draftFor(slot);
        panel = new LinearLayout(owner);
        int inset = Math.round(24 * owner.getResources().getDisplayMetrics().density);
        panel.setPadding(inset, 0, inset, 0);
        panel.setOrientation(LinearLayout.VERTICAL);
        String[] names = new String[Burst.SLOTS];
        for (int i = 0; i < names.length; ++i)
            names[i] = i < 4 ? Pattern.FX[Burst.FIRST_FX + i] + " · " + Burst.NAMES[i] : Burst.NAMES[i];
        android.widget.Spinner slots = owner.tableChoice(panel, "Burst slot", names, slot);
        ruler = new Ruler();
        panel.addView(ruler, new LinearLayout.LayoutParams(-1, inset * 2));
        countLabel = label("Events");
        countBar = slider("Events", 1, Burst.EVENTS, draft[0], count -> {
            if (updating) return;
            for (int i = draft[0]; i < count; ++i) {
                int offset = 1 + i * 3;
                draft[offset] = Math.max(draft[offset - 3], i * 1000 / count);
            }
            draft[0] = count;
            selected = Math.min(selected, count - 1);
            refresh();
        });
        eventLabel = label("Event");
        event = slider("Event", 1, draft[0], 1, next -> {
            if (updating) return;
            selected = next - 1;
            refresh();
        });
        timingLabel = label("When");
        timing = slider("When", 0, 999, 0, value -> setField(0, value));
        pitchLabel = label("Pitch offset");
        pitch = slider("Pitch offset", -48, 48, 0, value -> setField(1, value));
        velocityLabel = label("Velocity");
        velocity = slider("Velocity", 1, 200, 100, value -> setField(2, value));
        slots.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (BurstEditor.this.slot == position) return;
                BurstEditor.this.slot = position;
                draft = draftFor(position);
                selected = 0;
                refresh();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        refresh();
    }

    private int[] draftFor(int slot) {
        if (drafts[slot] == null) {
            int first = pattern.burst(slot);
            drafts[slot] = Arrays.copyOfRange(pattern.values, first, first + Burst.WORDS);
        }
        return drafts[slot];
    }

    private void show() {
        ScrollView scroll = new ScrollView(owner);
        scroll.addView(panel);
        owner.dialog().setTitle("Burst · FX " + TrkrView.coordinate(address)).setView(scroll)
            .setPositiveButton("Apply", (d, w) -> {
                if (owner.pattern != pattern || owner.song.active()) return;
                System.arraycopy(draft, 0, pattern.values, pattern.burst(slot), Burst.WORDS);
                pattern.set(3, address, Burst.FIRST_FX + slot);
                owner.edited();
            }).setNegativeButton("Cancel", null).show();
    }

    private TextView label(String name) {
        TextView label = new TextView(owner);
        label.setText(name);
        panel.addView(label);
        return label;
    }

    private SeekBar slider(String name, int min, int max, int value, IntConsumer change) {
        SeekBar seek = new SeekBar(owner);
        seek.setMin(min);
        seek.setMax(max);
        seek.setProgress(value);
        seek.setContentDescription(name);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (user) change.accept(progress);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        panel.addView(seek);
        return seek;
    }

    private void setField(int field, int value) {
        if (updating) return;
        draft[1 + selected * 3 + field] = value;
        refresh();
    }

    private void refresh() {
        updating = true;
        int offset = 1 + 3 * selected;
        countLabel.setText("Events  " + draft[0]);
        countBar.setProgress(draft[0]);
        eventLabel.setText("Event  " + (selected + 1));
        event.setMax(draft[0]);
        event.setProgress(selected + 1);
        timing.setMin(0);
        timing.setMax(selected + 1 == draft[0] ? 999 : draft[offset + 3]);
        timing.setMin(selected == 0 ? 0 : draft[offset - 3]);
        timing.setProgress(draft[offset]);
        pitch.setProgress(draft[offset + 1]);
        velocity.setProgress(draft[offset + 2]);
        timingLabel.setText(String.format(Locale.ROOT, "When  %.1f%% of visit", draft[offset] / 10.0));
        pitchLabel.setText("Pitch offset  " + draft[offset + 1] + " st");
        velocityLabel.setText("Velocity  " + draft[offset + 2] + "%");
        ruler.invalidate();
        updating = false;
    }

    private final class Ruler extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Ruler() { super(owner); setContentDescription("Burst event ruler"); }

        @Override protected void onDraw(Canvas c) {
            paint.setColor(0xff505750);
            c.drawRect(0, getHeight() * .8f, getWidth(), getHeight() * .8f + 2, paint);
            for (int i = 0; i < draft[0]; ++i) {
                int offset = 1 + 3 * i;
                float x = 3 + draft[offset] * (getWidth() - 6) / 1000f;
                float bottom = getHeight() * .8f;
                paint.setColor(i == selected ? 0xffd8f1a6 : 0xffb6c0b6);
                c.drawRect(x - 2, bottom - getHeight() * .7f * draft[offset + 2] / 200f, x + 2, bottom, paint);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                float x = (e.getX() - 3) * 1000f / Math.max(1, getWidth() - 6);
                for (int i = 0; i < draft[0]; ++i) {
                    if (Math.abs(draft[1 + i * 3] - x) < Math.abs(draft[1 + selected * 3] - x)) selected = i;
                }
                performClick();
                refresh();
            }
            return true;
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
