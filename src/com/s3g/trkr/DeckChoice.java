package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.Button;
import java.util.function.IntConsumer;

/** A labeled option field that opens a deck-styled single-choice list. */
final class DeckChoice extends Button {
    private final String label;
    private final String[] options;
    private int selected;
    private IntConsumer listener;
    private final Paint arrowInk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();

    DeckChoice(TrkrActivity owner, String label, String[] options, int selected) {
        super(owner);
        this.label = label;
        this.options = options;
        DeckStyle.styleButton(this, false);
        setAllCaps(false);
        setTextSize(16);
        setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        setSingleLine(true);
        setEllipsize(TextUtils.TruncateAt.END);
        setPadding(DeckStyle.dp(owner, 12), getPaddingTop(), DeckStyle.dp(owner, 30), getPaddingBottom());
        arrowInk.setColor(PanelView.DIM);
        setId(generateViewId());
        select(selected);
        setOnClickListener(v -> owner.dialog().setTitle(label)
            .setSingleChoiceItems(options, this.selected, (dialog, index) -> {
                dialog.dismiss();
                if (index == this.selected) return;
                select(index);
                if (listener != null) listener.accept(index);
            }).setNegativeButton("Cancel", null).show());
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int halfWidth = DeckStyle.dp(getContext(), 4);
        float x = getWidth() - DeckStyle.dp(getContext(), 15), y = getHeight() / 2f;
        arrow.rewind();
        arrow.moveTo(x - halfWidth, y - halfWidth / 2f);
        arrow.lineTo(x + halfWidth, y - halfWidth / 2f);
        arrow.lineTo(x, y + halfWidth / 2f);
        arrow.close();
        canvas.drawPath(arrow, arrowInk);
    }

    private void select(int index) {
        selected = Math.max(0, Math.min(options.length - 1, index));
        String value = options.length == 0 ? "—" : options[selected];
        setText(value);
        setContentDescription(label + ", " + value);
        setEnabled(options.length > 0);
    }

    int selected() { return selected; }
    void onSelection(IntConsumer listener) { this.listener = listener; }
}
