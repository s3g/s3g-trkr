package com.s3g.trkr;

import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.Uri;
import android.text.InputFilter;
import android.text.InputType;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class SliceEditor {
    static final class Source {
        final int group, generation, frames, equalCount;
        final Uri uri;
        final byte[] bytes;
        final Wav wav;
        final List<WavCues.Cue> cues;
        final float[] low, high;

        Source(int group, int generation, Uri uri, byte[] bytes, Wav wav, List<WavCues.Cue> cues, int equalCount) {
            this.group = group;
            this.generation = generation;
            this.uri = uri;
            this.bytes = bytes;
            this.wav = wav;
            this.cues = cues;
            this.equalCount = equalCount;
            frames = wav.stereo.length / 2;
            int bins = Math.min(4096, frames);
            low = new float[bins];
            high = new float[bins];
            for (int i = 0; i < frames; ++i) {
                int bin = (int) ((long) i * bins / frames);
                float left = wav.stereo[2 * i] / 32768f, right = wav.stereo[2 * i + 1] / 32768f;
                low[bin] = Math.min(low[bin], Math.min(left, right));
                high[bin] = Math.max(high[bin], Math.max(left, right));
            }
        }
    }

    final Source source;
    private final TrkrActivity owner;
    private final ArrayDeque<List<WavCues.Cue>> undo = new ArrayDeque<>();
    private List<WavCues.Cue> cues;
    private AlertDialog dialog;
    private final LinearLayout panel;
    private final Waveform waveform;
    private final TextView summary;
    private final Button markerButton, zoomButton;
    private final SeekBar scroll;
    private boolean analysing;
    private int selected, cursor, zoom = 1, first, sensitivity = 54;

    SliceEditor(TrkrActivity owner, Source source) {
        this.owner = owner;
        this.source = source;
        cues = source.cues.isEmpty() ? equal(source.equalCount) : new ArrayList<>(source.cues);
        panel = new LinearLayout(owner);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), 0, dp(16), dp(6));
        LinearLayout sourceRow = row();
        button(sourceRow, "START FROM", this::chooseSource);
        zoomButton = button(sourceRow, "ZOOM 1×", this::zoom);
        button(sourceRow, "UNDO", this::undo);
        waveform = new Waveform();
        panel.addView(waveform, new LinearLayout.LayoutParams(-1, dp(90)));
        scroll = new SeekBar(owner);
        scroll.setMax(1000);
        scroll.setContentDescription("Waveform scroll");
        scroll.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean user) {
                if (!user) return;
                first = (int) ((long) progress * (source.frames - span()) / 1000);
                waveform.invalidate();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        panel.addView(scroll);
        summary = new TextView(owner);
        panel.addView(summary);
        LinearLayout edit = row();
        markerButton = button(edit, "S01", this::chooseMarker);
        button(edit, "+ CUT", this::addAtCursor);
        button(edit, "DELETE", this::remove);
        button(edit, "POSITION", () -> editMarker(true));
        button(edit, "LABEL", () -> editMarker(false));
        LinearLayout play = row();
        button(play, "AUDITION", this::audition);
        button(play, "STOP", owner.audio::stopSlicePreview);
        button(play, "CLEAR CUTS", () -> replace(equal(1)));
        refresh();
    }

    void show() {
        ScrollView view = new ScrollView(owner);
        view.addView(panel);
        dialog = owner.dialog().setTitle("Wave markers · " + Pattern.PADS[source.group]).setView(view)
            .setNegativeButton("Close", null)
            .setPositiveButton("Save WAV copy", null).create();
        dialog.setOnDismissListener(d -> owner.audio.stopSlicePreview());
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            owner.audio.stopSlicePreview();
            owner.createMarkedWav(this);
        });
    }

    void dismiss() { if (dialog != null) dialog.dismiss(); }
    List<WavCues.Cue> markerCopy() { return new ArrayList<>(cues); }

    private int dp(int value) {
        return Math.round(value * owner.getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(owner);
        panel.addView(row);
        return row;
    }

    private Button button(LinearLayout row, String label, Runnable action) {
        Button button = new Button(owner);
        button.setText(label);
        button.setTextSize(11);
        button.setPadding(dp(2), 0, dp(2), 0);
        button.setOnClickListener(v -> action.run());
        row.addView(button, new LinearLayout.LayoutParams(0, dp(42), 1));
        return button;
    }

    private int span() { return Math.max(1, source.frames / zoom); }

    private void zoom() {
        zoom = zoom == 32 ? 1 : zoom * 2;
        first = Math.max(0, Math.min(source.frames - span(), cursor - span() / 2));
        refresh();
    }

    private void chooseSource() {
        owner.dialog().setTitle("Start from")
            .setItems(new String[]{"File markers  (" + source.cues.size() + ")", "Equal divisions", "Detect transients"},
                (d, index) -> {
                    if (index == 0) {
                        if (source.cues.isEmpty()) owner.toast("No embedded markers");
                        else replace(new ArrayList<>(source.cues));
                    } else if (index == 1) chooseEqual();
                    else chooseSensitivity();
                }).setNegativeButton("Cancel", null).show();
    }

    private void chooseEqual() {
        String[] choices = new String[16];
        for (int i = 0; i < choices.length; ++i) choices[i] = (i + 1) + (i == 0 ? " slice" : " slices");
        owner.dialog().setTitle("Equal divisions").setItems(choices, (d, i) -> replace(equal(i + 1)))
            .setNegativeButton("Cancel", null).show();
    }

    private void chooseSensitivity() {
        if (analysing) return;
        SeekBar slider = new SeekBar(owner);
        slider.setMax(100);
        slider.setProgress(sensitivity);
        slider.setContentDescription("Onset sensitivity");
        owner.dialog().setTitle(TrkrAudio.usesFluCoMa() ? "FluCoMa onset sensitivity" : "Onset sensitivity")
            .setView(slider).setPositiveButton("Analyse", (d, w) -> {
                sensitivity = slider.getProgress();
                analysing = true;
                owner.audio.stopSlicePreview();
                refresh();
                owner.analyseSliceDraft(this, sensitivity);
            }).setNegativeButton("Cancel", null).show();
    }

    void showAnalysis(int[] cuts) {
        analysing = false;
        if (dialog == null || !dialog.isShowing()) return;
        if (cuts == null || cuts.length <= 1) {
            owner.toast(cuts == null ? "Could not analyse this WAV" : "No extra onsets detected");
            refresh();
            return;
        }
        ArrayList<WavCues.Cue> result = new ArrayList<>();
        for (int cut : cuts) result.add(new WavCues.Cue(cut, ""));
        replace(result);
    }

    private List<WavCues.Cue> equal(int count) {
        ArrayList<WavCues.Cue> result = new ArrayList<>();
        count = Math.min(source.frames, count);
        for (int i = 0; i < count; ++i) result.add(new WavCues.Cue(source.frames * i / count, ""));
        return result;
    }

    private void chooseMarker() {
        String[] choices = new String[cues.size()];
        for (int i = 0; i < choices.length; ++i) {
            WavCues.Cue cue = cues.get(i);
            choices[i] = sliceName(i) + "   " + ms(cue.frame) + (cue.name.isEmpty() ? "" : "   " + cue.name);
        }
        owner.dialog().setTitle("Choose slice").setSingleChoiceItems(choices, selected, (d, i) -> {
            d.dismiss();
            select(i);
            if (cursor < first || cursor >= first + span())
                first = Math.max(0, Math.min(source.frames - span(), cursor - span() / 2));
            refresh();
        }).setNegativeButton("Cancel", null).show();
    }

    private void editMarker(boolean position) {
        int index = selected;
        if (position && index == 0) { owner.toast("The first marker starts at zero"); return; }
        WavCues.Cue cue = cues.get(index);
        EditText field = new EditText(owner);
        field.setSingleLine();
        if (position) {
            field.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            field.setText(String.format(Locale.ROOT, "%.3f", cue.frame * 1000.0 / source.wav.rate));
        } else {
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(23)});
            field.setText(cue.name);
        }
        owner.dialog().setTitle(position ? "Marker position in milliseconds" : "Slice label").setView(field)
            .setPositiveButton("Apply", (d, w) -> {
                if (position) {
                    try {
                        double ms = Double.parseDouble(field.getText().toString());
                        double frames = ms * source.wav.rate / 1000;
                        if (!Double.isFinite(frames) || frames < 0 || frames >= source.frames)
                            throw new NumberFormatException();
                        int frame = (int) Math.round(frames);
                        if (clamp(index, frame) != frame) { owner.toast("Position must fit between adjacent cuts"); return; }
                        if (frame != cue.frame) {
                            saveUndo();
                            moveMarker(index, frame);
                        }
                    } catch (NumberFormatException bad) { owner.toast("Enter a valid position in milliseconds"); }
                } else {
                    saveUndo();
                    cues.set(index, new WavCues.Cue(cue.frame, field.getText().toString()));
                }
                refresh();
            }).setNegativeButton("Cancel", null).show();
    }

    private int clamp(int index, int frame) {
        int end = index + 1 < cues.size() ? cues.get(index + 1).frame : source.frames;
        return Math.max(cues.get(index - 1).frame + 1, Math.min(end - 1, frame));
    }

    private void moveMarker(int index, int frame) {
        WavCues.Cue cue = cues.get(index);
        cues.set(index, new WavCues.Cue(frame, cue.name));
        cursor = frame;
    }

    private void select(int index) {
        owner.audio.stopSlicePreview();
        selected = index;
        cursor = cues.get(index).frame;
    }

    private void addAtCursor() {
        if (cues.size() >= WavCues.MAX_CUES) { owner.toast("128 slice starts are available"); return; }
        int index = 0;
        while (index < cues.size() && cues.get(index).frame < cursor) ++index;
        if (index < cues.size() && cues.get(index).frame == cursor) {
            select(index);
        } else {
            saveUndo();
            cues.add(index, new WavCues.Cue(cursor, ""));
            selected = index;
        }
        refresh();
    }

    private void remove() {
        if (selected == 0) { owner.toast("The first marker starts at zero"); return; }
        saveUndo();
        cues.remove(selected);
        select(Math.min(selected, cues.size() - 1));
        refresh();
    }

    private void saveUndo() {
        owner.audio.stopSlicePreview();
        if (undo.size() == 32) undo.removeLast();
        undo.push(new ArrayList<>(cues));
    }

    private void replace(List<WavCues.Cue> next) {
        saveUndo();
        cues = next;
        select(0);
        first = 0;
        refresh();
    }

    private void undo() {
        if (undo.isEmpty()) return;
        cues = undo.pop();
        select(Math.min(selected, cues.size() - 1));
        refresh();
    }

    private int end() { return selected + 1 < cues.size() ? cues.get(selected + 1).frame : source.frames; }

    private void audition() { owner.previewSlice(source, cues.get(selected).frame, end()); }

    private String ms(int frame) { return String.format(Locale.ROOT, "%.2f ms", frame * 1000.0 / source.wav.rate); }
    private static String sliceName(int i) { return String.format(Locale.ROOT, "S%02d", i + 1); }

    private void refresh() {
        WavCues.Cue cue = cues.get(selected);
        zoomButton.setText("ZOOM " + zoom + "×");
        markerButton.setText(sliceName(selected) + " / " + cues.size());
        scroll.setEnabled(zoom > 1);
        scroll.setProgress(zoom == 1 ? 0 : (int) ((long) first * 1000 / Math.max(1, source.frames - span())));
        summary.setText(analysing ? "Analysing transients…" : (cue.name.isEmpty() ? "" : cue.name + "   ")
            + ms(cue.frame) + " – " + ms(end()) + "   (" + ms(end() - cue.frame) + ")");
        waveform.invalidate();
    }

    private final class Waveform extends View {
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int dragged = -1;
        private float down;
        private boolean modified;

        Waveform() { super(owner); setContentDescription("Waveform and slice starts"); }

        private float x(int frame) { return (frame - first) * getWidth() / (float) span(); }
        private int frame(float x) {
            return Math.max(0, Math.min(source.frames - 1, first + Math.round(x * span() / Math.max(1, getWidth()))));
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(0xff131714);
            float middle = getHeight() * .5f;
            ink.setColor(0xff2c4430);
            c.drawRect(x(cues.get(selected).frame), 0, x(end()), getHeight(), ink);
            ink.setColor(0xffadb9ac);
            int bins = source.low.length;
            for (int px = 0; px < getWidth(); ++px) {
                int from = (int) ((long) frame(px) * bins / source.frames);
                int to = (int) ((long) frame(px + 1) * bins / source.frames);
                float low = source.low[from], high = source.high[from];
                for (int i = from + 1; i <= to; ++i) {
                    low = Math.min(low, source.low[i]);
                    high = Math.max(high, source.high[i]);
                }
                c.drawLine(px, middle - middle * high, px, middle - middle * low, ink);
            }
            for (int i = 0; i < cues.size(); ++i) {
                ink.setColor(i == selected ? 0xffd8f1a6 : 0xff5aaf76);
                float x = x(cues.get(i).frame);
                c.drawLine(x, 0, x, getHeight(), ink);
            }
            ink.setColor(0xffffc96c);
            float cursorX = x(cursor);
            c.drawLine(cursorX, 0, cursorX, getHeight(), ink);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float touch = e.getX();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down = touch;
                    dragged = -1;
                    modified = false;
                    float distance = dp(11);
                    for (int i = 0; i < cues.size(); ++i) {
                        float gap = Math.abs(x(cues.get(i).frame) - touch);
                        if (gap <= distance) { distance = gap; dragged = i; }
                    }
                    owner.audio.stopSlicePreview();
                    if (dragged >= 0) select(dragged);
                    else cursor = frame(touch);
                    refresh();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragged > 0 && (modified || Math.abs(touch - down) > ViewConfiguration.get(owner).getScaledTouchSlop())) {
                        if (!modified) { saveUndo(); modified = true; }
                        moveMarker(dragged, clamp(dragged, frame(touch)));
                        refresh();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    dragged = -1;
                    performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    dragged = -1;
                    return true;
                default: return true;
            }
        }

        @Override public boolean performClick() { super.performClick(); return true; }
    }
}
