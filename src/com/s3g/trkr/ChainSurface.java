package com.s3g.trkr;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.File;
import java.util.List;

import static com.s3g.trkr.PanelView.*;

/** Upper panel shared by the chain list, step editor and scene picker. */
final class ChainSurface {
    private static final int LIST = 0, EDIT = 1, PICK = 2;
    private static final int LEFT = 30, RIGHT = 930, ROWS = 258, STRIDE = 65, ACTIONS = 468;
    private static final float TOOLS = 87.5f, BAR = 152.5f;
    private static final int[] STEP_COLUMNS = {LEFT, 350, 435, 598, 682, 767, 851, RIGHT + 6};
    private static final String[] TRANSPORT = {"▶", "Ⅱ", "■", "↤", "↻"};
    private static final int[] INK = {0xff9be875, 0xffffcc70, 0xffff8490, 0xffd2a9ff, 0xff81c5ff};
    private final TrkrActivity owner;
    private final TrkrView panel;
    private int view, selected, first, column;
    private boolean keyFocus;
    private float downX, downY;

    ChainSurface(TrkrView panel, TrkrActivity owner) {
        this.panel = panel;
        this.owner = owner;
    }

    void openList() { setView(LIST); }

    private void setView(int next) {
        view = next;
        selected = first = column = 0;
        keyFocus = false;
        panel.invalidate();
    }

    void draw(Canvas canvas) {
        SceneChains chains = owner.chains;
        panel.wideHeader(canvas, view == EDIT ? "SCENE CHAIN" : view == PICK ? "ADD SCENE" : "CHAINS",
            view == PICK ? "Back to editor" : "Close view", null);
        if (view == EDIT) {
            panel.fittedText(canvas, chains.name(), LEFT + 5, 122, 17, 432, TEXT);
            panel.fill(canvas, LEFT + 5, 129, 432, 1, DIM);
            block(canvas, "Add scene", 477, TOOLS, 147, 48.5f, false, true);
            block(canvas, "Add rest", 630, TOOLS, 147, 48.5f, false, true);
            block(canvas, "Chain list", 783, TOOLS, 147, 48.5f, false, true);
        } else if (view == LIST) {
            block(canvas, "New chain", LEFT, TOOLS, chains.active() ? 447 : 900, 48.5f, false, true);
            if (chains.active()) block(canvas, "Stop & exit", 483, TOOLS, 447, 48.5f, false, true);
        }
        if (view != PICK) {
            drawTransport(canvas, chains);
            panel.fittedText(canvas, chains.status(), LEFT, 231, 15, RIGHT - LEFT, DIM);
        }
        int count = rowCount(), top = rowTop();
        if (count == 0) panel.text(canvas, view == EDIT ? "Add a scene or a rest" : view == LIST
            ? "No saved chains" : "Save a scene first", LEFT, top + 28, 15, DIM);
        for (int i = 0; i < SceneChains.VISIBLE_ROWS && first + i < count; ++i) {
            int index = first + i, y = top + STRIDE * i;
            if (view == EDIT) drawStep(canvas, chains.steps(), index, y);
            else {
                boolean focused = keyFocus && selected == index && column == 0;
                String title = view == LIST ? chains.chainName(index) : owner.banks.sceneName(owner.sceneFiles[index]);
                int width = view == LIST ? 744 : RIGHT - LEFT;
                if (focused) panel.box(canvas, LEFT, y, width, 48, HIT, 1);
                panel.centered(canvas, title, LEFT, y + 30, width, 15, focused ? HIT : DIM);
                panel.fill(canvas, LEFT, y + 48, width, focused ? 2 : 1, focused ? HIT : LINE);
                if (view == LIST) block(canvas, "Edit", 780, y, 150, 49, keyFocus && selected == index && column == 1, true);
            }
        }
        drawFooter(canvas, chains);
    }

    private int rowTop() { return view == PICK ? 94 : ROWS; }

    private void drawStep(Canvas canvas, List<SceneChains.Step> steps, int index, int y) {
        SceneChains chains = owner.chains;
        SceneChains.Step step = steps.get(index);
        boolean active = chains.currentPlaying() && index == chains.row;
        if (keyFocus && index == selected && column == 0) panel.box(canvas, LEFT, y, 313, 48, HIT, 1);
        panel.fittedText(canvas, (index + 1) + "  " + owner.chains.stepName(step), LEFT, y + 30, 15, 310,
            active ? TEXT : step.file.isEmpty() ? DIM : TEXT);
        String[] labels = {"−", step.durationLabel(), "+", "↑", "↓", "Remove"};
        for (int col = 1; col <= labels.length; ++col) {
            int x = STEP_COLUMNS[col];
            boolean enabled = (col != 4 || index > 0) && (col != 5 || index + 1 < steps.size());
            block(canvas, labels[col - 1], x, y, STEP_COLUMNS[col + 1] - x - 6, 49,
                keyFocus && selected == index && column == col, enabled);
        }
    }

    private static int actionStride(int count) { return (RIGHT - LEFT + 6) / count; }

    private static int actionAt(float x, int count) {
        if (count == 0 || x < LEFT || x >= RIGHT) return -1;
        int stride = actionStride(count);
        int slot = (int) ((x - LEFT) / stride);
        return slot < count && x < LEFT + (slot + 1) * stride - 6 ? slot : -1;
    }

    private void drawTransport(Canvas canvas, SceneChains chains) {
        boolean active = chains.active(), play = active && owner.audio.playing, paused = active && !play;
        boolean[] enabled = {paused || !chains.steps().isEmpty(), play, active, play, view == EDIT || active};
        boolean[] selected = {play, paused, false, false, chains.looping()};
        Typeface previous = panel.paint.getTypeface();
        panel.paint.setTypeface(Typeface.DEFAULT_BOLD);
        for (int i = 0; i < TRANSPORT.length; ++i) {
            int stride = actionStride(5), x = LEFT + stride * i, w = stride - 6;
            float strength = selected[i] ? .88f : enabled[i] ? .42f : .16f;
            panel.fill(canvas, x, BAR, w, 55.5f, blend(PANEL, INK[i], strength));
            panel.centered(canvas, TRANSPORT[i], x, BAR + 41, w, 31, selected[i] ? BACK : enabled[i] ? TEXT : INK[i]);
        }
        panel.paint.setTypeface(previous);
    }

    private static int blend(int background, int ink, float amount) {
        float rest = 1 - amount;
        return Color.rgb(Math.round(Color.red(background) * rest + Color.red(ink) * amount),
            Math.round(Color.green(background) * rest + Color.green(ink) * amount),
            Math.round(Color.blue(background) * rest + Color.blue(ink) * amount));
    }

    private void drawFooter(Canvas canvas, SceneChains chains) {
        String[] labels = new String[5];
        int count = 0;
        if (view == EDIT) {
            labels[count++] = "Save";
            if (chains.saved()) labels[count++] = "Delete chain";
            if (chains.active()) labels[count++] = "Stop & exit";
        }
        if (owner.recording.recording()) labels[count++] = "Stop take";
        if (owner.song.resampling()) labels[count++] = "Stop resample";
        int stride = count == 0 ? 0 : actionStride(count);
        for (int i = 0; i < count; ++i)
            block(canvas, labels[i], LEFT + stride * i, ACTIONS, stride - 6, 49, false,
                !"Save".equals(labels[i]) || !chains.steps().isEmpty());
    }

    private void block(Canvas canvas, String label, int x, float y, int width, float height, boolean selected, boolean enabled) {
        panel.fill(canvas, x, y, width, height, selected ? ACTIVE_PANEL : PANEL);
        if (selected) panel.box(canvas, x, y, width, height, HIT, 1);
        panel.navigationLabel(canvas, caps(label), x, y, width, height, enabled ? TEXT : DIM);
    }

    private int rowCount() {
        return view == EDIT ? owner.chains.steps().size() : view == LIST ? owner.chains.chainCount() : owner.sceneFiles.length;
    }

    private void move(int index) {
        selected = Math.max(0, Math.min(rowCount() - 1, index));
        if (selected < first) first = selected;
        if (selected >= first + SceneChains.VISIBLE_ROWS) first = selected - SceneChains.VISIBLE_ROWS + 1;
        panel.invalidate();
    }

    private void entry(int index, int action) {
        SceneChains c = owner.chains;
        if (index >= rowCount()) return;
        if (view == LIST) {
            boolean launch = action == 0 && c.active();
            c.openChain(index, launch);
            if (!launch) setView(EDIT);
        } else if (view == PICK) {
            c.addScene(owner.sceneFiles[index]);
            setView(EDIT);
            move(c.steps().size() - 1);
        } else {
            switch (action) {
                case 0: if (c.active() && owner.audio.playing) c.start(index); break;
                case 1: c.nudge(index, -1); break;
                case 2: c.edit(index); break;
                case 3: c.nudge(index, 1); break;
                case 4: c.shift(index, -1); move(index - 1); break;
                case 5: c.shift(index, 1); move(index + 1); break;
                case 6: c.remove(index); move(index); break;
            }
        }
    }

    private void back() {
        if (view == PICK) setView(EDIT);
        else owner.closeChains();
    }

    boolean touch(MotionEvent event) {
        int action = event.getActionMasked();
        float x = (event.getX() - panel.x0) / panel.scale, y = (event.getY() - panel.y0) / panel.scale;
        SceneChains c = owner.chains;
        if (action == MotionEvent.ACTION_DOWN) { downX = x; downY = y; keyFocus = false; }
        if (action != MotionEvent.ACTION_UP) return true;
        if (Math.abs(y - downY) > 30 && downY >= rowTop() && downY < rowTop() + STRIDE * SceneChains.VISIBLE_ROWS) {
            move(selected + (y < downY ? SceneChains.VISIBLE_ROWS : -SceneChains.VISIBLE_ROWS));
            return true;
        }
        if (Math.abs(x - downX) > 15 || Math.abs(y - downY) > 15 || x < LEFT || x >= RIGHT) return true;
        if (panel.wideBack(x, y)) back();
        else if (y >= TOOLS && y < TOOLS + 48.5f && view != PICK) {
            if (view == LIST) {
                if (c.active() && x >= 483) { c.stop(); owner.closeChains(); }
                else if (!c.active() || x < 477) { c.newChain(); setView(EDIT); }
            } else if (x >= LEFT + 5 && x < LEFT + 437) c.nameChain();
            else if (x >= 477 && x < 624) { owner.refreshSceneList(); setView(PICK); }
            else if (x >= 630 && x < 777) { c.addScene(null); move(c.steps().size() - 1); }
            else if (x >= 783) openList();
        } else if (view != PICK && y >= BAR && y < BAR + 55.5f) {
            switch (actionAt(x, TRANSPORT.length)) {
                case 0: c.play(); break;
                case 1: c.pause(); break;
                case 2: c.stop(); break;
                case 3: c.rewind(); break;
                case 4: c.toggleLoop(); break;
            }
        } else if (y >= rowTop() && y < rowTop() + STRIDE * SceneChains.VISIBLE_ROWS) {
            int index = first + (int) ((y - rowTop()) / STRIDE);
            if ((y - rowTop()) % STRIDE >= 49) return true;
            if (view == LIST && x >= LEFT + 744 && x < 780) return true;
            column = view == LIST && x >= 780 ? 1 : 0;
            if (view == EDIT) {
                for (int i = 1; i < STEP_COLUMNS.length - 1; ++i) if (x >= STEP_COLUMNS[i]) column = i;
                if (x >= STEP_COLUMNS[column + 1] - 6) return true;
            }
            if (index < rowCount()) { move(index); entry(index, column); }
        } else if (y >= ACTIONS && y < ACTIONS + 49) {
            int count = (view == EDIT ? 1 + (c.saved() ? 1 : 0) + (c.active() ? 1 : 0) : 0)
                + (owner.recording.recording() ? 1 : 0) + (owner.song.resampling() ? 1 : 0);
            int at = actionAt(x, count);
            if (at < 0) return true;
            if (view == EDIT && at-- == 0) c.saveChain();
            else if (view == EDIT && c.saved() && at-- == 0) c.deleteChain(this::openList);
            else if (view == EDIT && c.active() && at-- == 0) { c.stop(); owner.closeChains(); }
            else if (owner.recording.recording() && at-- == 0) owner.recording.stop();
            else if (owner.song.resampling() && at == 0) owner.song.toggleResample();
        }
        return true;
    }

    boolean key(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN, firstPress = down && event.getRepeatCount() == 0;
        SceneChains c = owner.chains;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_BACK: if (!down && !event.isCanceled()) back(); return true;
            case KeyEvent.KEYCODE_DPAD_UP: if (down) { keyFocus = true; move(selected - 1); } return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (down) { keyFocus = true; move(selected + 1); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) {
                    keyFocus = true;
                    column = Math.max(0, Math.min(view == EDIT ? 6 : view == PICK ? 0 : 1,
                        column + (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1)));
                    panel.invalidate();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_BUTTON_SELECT:
                if (firstPress) {
                    if (rowCount() == 0 && view == LIST) { c.newChain(); setView(EDIT); }
                    else if (view == EDIT && column == 0 && !owner.audio.playing) c.edit(selected);
                    else entry(selected, column);
                }
                return true;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_SPACE:
                if (firstPress) {
                    if (c.active() && owner.audio.playing) c.pause();
                    else c.play();
                }
                return true;
            default: return false;
        }
    }
}
