package com.s3g.trkr;

import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.MotionEvent;

import static com.s3g.trkr.PanelView.*;

final class OutputSurface {
    private static final int TAB_TOP = 78, TAB_HEIGHT = 48, FIELDS = 216, FIELD_H = 78, SECOND = 317;
    private static final int BANK = 0, MASTER = 1, JACK = 2, USB = 3, CHECK = 4, TRIM = 5;
    private final TrkrView panel;
    private final TrkrActivity owner;
    private boolean routing, adjusting;
    private int focus;
    private final BoxTouch taps;

    OutputSurface(TrkrView panel, TrkrActivity owner) {
        this.panel = panel;
        taps = new BoxTouch(panel);
        this.owner = owner;
    }

    void open(boolean routes) {
        taps.clear();
        routing = routes && !owner.midiCcBank();
        focus = 0;
        adjusting = false;
    }

    void draw(Canvas c) {
        panel.wideHeader(c, "OUTPUT  /  BANK " + TrkrBanks.letter(owner.banks.selected), "Back", null);
        int tabs = owner.midiCcBank() ? 1 : 2;
        for (int i = 0; i < tabs; ++i)
            panel.deckTab(c, i == 0 ? "AUDIO" : "LANE ROUTING", panel.panelColumnX(i, tabs),
                panel.panelColumnWidth(tabs), TAB_TOP + 30, TAB_TOP + TAB_HEIGHT, routing == (i == 1));
        if (routing) {
            for (int lane = 0; lane < Pattern.GROUPS; ++lane)
                panel.deckTab(c, Pattern.PADS[lane], panel.panelColumnX(lane, Pattern.GROUPS),
                    panel.panelColumnWidth(Pattern.GROUPS), 161, 177, owner.group == lane, COLORS[lane], COLORS[lane]);
        } else {
            TrkrAudio audio = owner.audio;
            String state = audio.error.isEmpty() ? audio.streamLive() ? "AUDIO LIVE" : "AUDIO STOPPED" : audio.error;
            String route = audio.outputProfile().label + "  ·  " + TrkrActivity.outputRateLabel(audio.sampleRate())
                + (audio.audiohubFallback() ? " FALLBACK" : "");
            panel.text(c, state + "  ·  " + route, DECK_LEFT, 151, 17, TEXT);
            panel.text(c, "BUFFER " + audio.bufferFrames + " FRAMES  ·  XRUN " + audio.underruns
                + "  ·  P99 " + audio.p99Micros + " µs", DECK_LEFT, 181, 14, DIM);
        }
        for (int field = 0; field < (routing ? 3 : 6); ++field) {
            boolean enabled = available(field);
            if (!routing && (field == BANK || field == JACK) && !enabled) continue;
            int x = fieldX(field), y = fieldY(field), w = panel.panelColumnWidth(3);
            String title = label(field);
            int n = value(field);
            if (numeric(field) && enabled) {
                panel.controlSurface(c, x, y, w, FIELD_H, focus == field, adjusting);
                panel.text(c, title, x + 10, y + 17, 13, DIM);
                int shown = panel.inlineSlider(c, x, y, w, y + FIELD_H - 13, min(field), max(field), n);
                panel.fittedText(c, readout(field, shown), x + 10, y + 46, 21, w - 20, TEXT);
            } else {
                panel.deckField(c, title, readout(field, n), x, y, w, FIELD_H, enabled ? TEXT : DIM, focus == field);
            }
        }
    }

    private int fieldX(int field) { return panel.panelColumnX(field % 3, 3); }
    private static int fieldY(int field) { return field < 3 ? FIELDS : SECOND; }

    private boolean available(int field) {
        if (routing) return field != 2 || !owner.pattern.slices(owner.group);
        return (field != BANK || !owner.midiCcBank()) && (field != JACK || owner.audio.analogJack());
    }

    private boolean numeric(int field) { return routing ? field != 0 : field == BANK || field == MASTER || field == TRIM; }

    private int min(int field) {
        if (routing) return field == 2 ? -1 : 1;
        return field == MASTER || field == TRIM ? TrkrAudio.MIN_OUTPUT_DB : 0;
    }

    private int max(int field) {
        if (routing) return field == 1 ? 16 : 127;
        return field == MASTER || field == TRIM ? TrkrAudio.MAX_OUTPUT_DB : 100;
    }

    private String label(int field) {
        if (routing) {
            if (field == 0) return "DESTINATION";
            if (field == 1) return "MIDI CHANNEL";
            return owner.pattern.slices(owner.group) ? "MIDI SLICE" : "MIDI NOTE";
        }
        switch (field) {
            case BANK: return "BANK LEVEL";
            case MASTER: return "MASTER";
            case TRIM: return "DEVICE TRIM";
            case JACK: return "JACK MODE";
            case USB: return "AUDIOHUB RATE";
            default: return "OUTPUT CHECK";
        }
    }

    private int value(int field) {
        if (routing) {
            int lane = owner.group;
            if (field == 0) return owner.pattern.group(lane, 2) - 1;
            if (field == 1) return owner.pattern.group(lane, 3) + 1;
            return owner.pattern.voice(lane, owner.pattern.group(lane, 0), VoicePatch.NOTE);
        }
        if (field == BANK) return owner.banks.slots[owner.banks.selected].level;
        if (field == MASTER) return owner.audio.masterDb();
        if (field == TRIM) return owner.audio.outputDb(owner.audio.outputProfile());
        return 0;
    }

    private String readout(int field, int value) {
        if (routing) {
            if (field == 0) return Pattern.OUTPUTS[value];
            if (field == 1) return Integer.toString(value);
            int lane = owner.group;
            if (owner.pattern.slices(lane)) return "S01 → 48";
            return value < 0 ? "GM " + VoicePatch.GM[owner.pattern.group(lane, 0)] : Integer.toString(value);
        }
        switch (field) {
            case BANK: return value + "%";
            case MASTER: case TRIM: return TrkrActivity.outputDbLabel(value);
            case JACK: return owner.audio.lineOut() ? "LINE OUT" : "HEADPHONES";
            case USB: return owner.audio.fastUsb() ? "PREFER 96 kHz" : "48 kHz STEREO";
            default: return "1 kHz  ·  −18 dBFS";
        }
    }

    private void edit(int field, int next) {
        next = Math.max(min(field), Math.min(max(field), next));
        if (next == value(field)) return;
        if (routing) {
            int lane = owner.group;
            if (field == 1) owner.pattern.setGroup(lane, 3, next - 1);
            else owner.pattern.setVoice(lane, owner.pattern.group(lane, 0), VoicePatch.NOTE, next);
            owner.edited();
        } else if (field == BANK) owner.setBankLevel(owner.banks.selected, next, true);
        else if (field == MASTER) owner.setMasterLevel(next);
        else owner.setDeviceTrim(owner.audio.outputProfile(), next);
    }

    private void activate(int field) {
        if (!available(field)) return;
        if (numeric(field)) adjusting = !adjusting;
        else if (routing) {
            int lane = owner.group;
            owner.pattern.setGroup(lane, 2, owner.pattern.group(lane, 2) % 3 + 1);
            owner.edited();
        } else if (field == JACK) owner.chooseJackMode();
        else if (field == USB) owner.chooseAudiohubRate();
        else if (field == CHECK) owner.chooseOutputCheck();
        panel.invalidate();
    }

    boolean touch(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            int field = fieldAt((event.getX() - panel.x0) / panel.scale, (event.getY() - panel.y0) / panel.scale);
            if (field >= 0 && numeric(field) && available(field)) {
                focus = field;
                int bank = owner.banks.selected, lane = owner.group;
                boolean routes = routing;
                Pattern pattern = owner.pattern;
                TrkrAudio.Output profile = owner.audio.outputProfile();
                long key = (((bank * 4 + lane) * 2 + (routes ? 1 : 0)) * 8 + field);
                taps.begin(event, pattern, key, () -> owner.outputPanel && !owner.sceneLoading && owner.pattern == pattern
                        && routing == routes && owner.banks.selected == bank && owner.group == lane
                        && owner.audio.outputProfile() == profile && available(field),
                    () -> {
                        int initial = routes ? (field == 1 ? 10 : VoicePatch.defaultFor(pattern.group(lane, 0), VoicePatch.NOTE))
                                : field == BANK ? 100 : field == TRIM ? profile.defaultDb : 0;
                        edit(field, initial);
                        panel.invalidate();
                    }, this::touchValue);
                return true;
            }
            taps.clear();
        } else if (taps.event(event)) return true;
        return touchActions(event);
    }

    private void touchValue(MotionEvent event) {
        panel.touchInlineNumber(event, (x, y) -> {
            int field = fieldAt(x, y);
            if (field < 0 || !numeric(field) || !available(field)) return null;
            focus = field;
            int bank = owner.banks.selected, lane = owner.group;
            boolean routes = routing;
            TrkrAudio.Output profile = owner.audio.outputProfile();
            return new InlineNumber(fieldX(field), fieldY(field), panel.panelColumnWidth(3), min(field), max(field),
                value(field), n -> {
                    if (owner.banks.selected == bank && owner.group == lane && routing == routes
                            && (field != MASTER || routes || owner.audio.outputProfile() == profile)) edit(field, n);
                });
        });
    }

    private boolean touchActions(MotionEvent event) {
        if (event.getActionMasked() != MotionEvent.ACTION_UP) return true;
        float x = (event.getX() - panel.x0) / panel.scale, y = (event.getY() - panel.y0) / panel.scale;
        if (panel.wideBack(x, y)) owner.closeOutput();
        else if (x >= DECK_LEFT && x < panel.panelRight()) {
            if (y >= TAB_TOP && y < TAB_TOP + TAB_HEIGHT) {
                open(!owner.midiCcBank() && panel.panelColumnAt(x, 2) == 1);
                panel.invalidate();
            } else if (routing && y >= 129 && y < 177) owner.selectHead(panel.panelColumnAt(x, Pattern.GROUPS));
            else {
                int field = fieldAt(x, y);
                if (field >= 0 && !numeric(field)) {
                    focus = field;
                    activate(field);
                }
            }
        }
        return true;
    }

    private int fieldAt(float x, float y) {
        for (int field = 0; field < (routing ? 3 : 6); ++field)
            if (x >= fieldX(field) && x < fieldX(field) + panel.panelColumnWidth(3)
                    && y >= fieldY(field) && y < fieldY(field) + FIELD_H) return field;
        return -1;
    }

    boolean key(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        int key = event.getKeyCode();
        switch (key) {
            case KeyEvent.KEYCODE_BACK:
                if (!down && !event.isCanceled()) {
                    if (adjusting) adjusting = false;
                    else owner.closeOutput();
                    panel.invalidate();
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_R1:
                if (first) { open(key == KeyEvent.KEYCODE_BUTTON_R1); panel.invalidate(); }
                return true;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER:
                if (first) activate(focus);
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    boolean vertical = key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN;
                    int direction = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1;
                    int change = adjusting ? vertical ? 10 : 1 : vertical && !routing ? 3 : 1;
                    if (adjusting) edit(focus, value(focus) + direction * change);
                    else {
                        int count = routing ? 3 : 6;
                        int next = Math.max(0, Math.min(count - 1, focus + direction * change));
                        while (!available(next) && next + direction >= 0 && next + direction < count) next += direction;
                        if (available(next)) focus = next;
                        panel.invalidate();
                    }
                }
                return true;
            default: return false;
        }
    }
}
