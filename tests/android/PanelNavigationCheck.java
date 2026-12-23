package com.s3g.trkr;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

/** Touch the production panels under the isolated performance APK's package. */
public final class PanelNavigationCheck extends Instrumentation {
    private TrkrActivity activity;
    private TrkrView deck, grid;
    private boolean screenshots, audioWindows;
    private int windowBanks;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        screenshots = args != null && "true".equals(args.getString("screenshots"));
        audioWindows = args != null && "true".equals(args.getString("audioWindows"));
        if (audioWindows && args.containsKey("windowBanks")) {
            windowBanks = Integer.parseInt(args.getString("windowBanks"));
            if (windowBanks < 1 || windowBanks > TrkrBanks.COUNT)
                throw new IllegalArgumentException("windowBanks must be 1–" + TrkrBanks.COUNT);
        }
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        Throwable[] failed = new Throwable[1];
        try {
            activity = (TrkrActivity) startActivitySync(new Intent(getTargetContext(), TrkrActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            boolean[] measured = {false};
            long deadline = SystemClock.uptimeMillis() + 5000;
            do {
                waitForIdleSync();
                runOnMainSync(() -> {
                    grid = panel("grid");
                    deck = panel("deck");
                    measured[0] = deck != null && grid != null && deck.getWidth() > 0 && deck.getHeight() > 0
                        && grid.getWidth() > 0 && grid.getHeight() > 0;
                });
                if (measured[0]) break;
                SystemClock.sleep(50);
            } while (SystemClock.uptimeMillis() < deadline);
            require(measured[0], "Wake both Thor displays before running the two-screen panel check");
            if (audioWindows) {
                result.putString("stream", checkAudioWindows());
                finish(Activity.RESULT_OK, result);
                return;
            }
            checkGridPerformance();
            runOnMainSync(() -> {
                try { checkPages(); }
                catch (Throwable error) { failed[0] = error; }
            });
            if (failed[0] != null) throw failed[0];
            checkSceneLibrary();
            result.putString("stream", "Passed live Grid holds, two-finger spans, dispatched hit feedback, panel rendering, Microtime Fill, scene library, transport and touch checks.\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        } finally {
            if (activity != null) runOnMainSync(activity::finish);
        }
    }

    private TrkrView panel(String name) {
        try {
            Field field = TrkrActivity.class.getDeclaredField(name);
            field.setAccessible(true);
            return (TrkrView) field.get(activity);
        } catch (ReflectiveOperationException error) { throw new AssertionError(error); }
    }

    private void press(int code) {
        activity.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        activity.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    private void checkBankMixerNavigation() {
        activity.selectBank(1);
        activity.setBankMode(TrkrBanks.Mode.SYNTH.ordinal());
        activity.selectBank(0);
        activity.setBankPickerOpen(true);
        int level = activity.banks.slots[1].level;
        boolean muted = activity.banks.slots[1].muted;
        activity.toggleBankMixer();
        press(android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
        press(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
        int delta = level == 0 ? 1 : -1;
        press(delta > 0 ? android.view.KeyEvent.KEYCODE_DPAD_RIGHT : android.view.KeyEvent.KEYCODE_DPAD_LEFT);
        press(android.view.KeyEvent.KEYCODE_BACK);
        require(activity.bankMixer && activity.banks.selected == 0 && activity.banks.slots[1].level == level + delta,
                "Mix All adjusts bank B while bank A remains selected");
        press(android.view.KeyEvent.KEYCODE_DPAD_DOWN);
        press(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
        require(activity.banks.slots[1].muted != muted, "Mix All toggles focused bank mute");
        press(android.view.KeyEvent.KEYCODE_DPAD_CENTER);
        press(android.view.KeyEvent.KEYCODE_BACK);
        require(!activity.bankMixer && activity.bankPicker, "Back returns from mixer to bank picker");
        activity.setBankLevel(1, level, true);
        activity.setBankPickerOpen(false);
        activity.selectDeckPage(TrkrActivity.HEAD);
    }

    private void checkFirstActionRows() throws Exception {
        String[] pages = {"lanes", "table", "fill", "scenes", "setup", "instrument", "bank"};
        int[] headers = {52, 142, 225, 308, 392, 475, 560};
        for (int i = 0; i < pages.length; ++i) {
            tap(deck, headers[i], 32);
            try (Frame page = frame(deck, "spacing-" + pages[i])) {
                // Filled actions and underlined tabs share the same lower edge.
                float x = 235;
                require(page.pixel(x, 233.5f) != PanelView.BACK
                    && page.pixel(x, 234) == PanelView.BACK
                    && page.pixel(x, 251) == PanelView.BACK
                    && page.pixel(x, 299.5f) != PanelView.BACK
                    && page.pixel(x, 300) == PanelView.BACK, pages[i] + " first-row or playhead bounds");
                if (i != 2 && i != 5 && i != 6)
                    require(page.pixel(x, 251.5f) != PanelView.BACK, pages[i] + " first action top");
            }
        }
        for (TrkrBanks.Mode mode : TrkrBanks.Mode.values()) {
            activity.setBankMode(mode.ordinal());
            tap(deck, 475, 32);
            try (Frame page = frame(deck, "spacing-" + mode.name().toLowerCase(java.util.Locale.ROOT))) {
                require(page.pixel(235, 299.5f) != PanelView.BACK && page.pixel(235, 300) == PanelView.BACK,
                    mode + " instrument row bounds");
            }
        }
        activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
        tap(deck, 52, 32);
    }

    private void checkGridPerformance() {
        int[][] saved = new int[2][];
        runOnMainSync(()->{
            activity.selectBank(0);
            activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
            activity.selectSurface(TrkrActivity.GRID); activity.selectDeckPage(TrkrActivity.HEAD);
            activity.selectHead(0); activity.selectPlane(0);
            Pattern p=activity.pattern;
            saved[0]=p.values.clone();
            p.setGridSize(8);
            p.record(0,0,new int[]{0,1,2,1},new long[]{0,100,200,300},4,400);
            p.setStraight(0,0,true);
            for(int cell=0;cell<3;cell++) p.setGate(cell,true);
            p.pin(2,0,0,96); p.set(2,0,100); p.pin(1,0,0,96); p.set(1,0,98); p.set(1,7,41);
            p.pin(3,0,0,96); p.set(3,0,0);
            saved[1]=p.values.clone(); activity.edited();
            if(!activity.audio.playing) activity.togglePlay();
            tap(grid,530,514);
            gridFingers(MotionEvent.ACTION_DOWN,1);
        });
        try {
            awaitGridEvent(0,1,98);
            runOnMainSync(()->gridFingers(MotionEvent.ACTION_POINTER_DOWN | (1<<8),1,2));
            awaitGridEvent(0,2,98);
            runOnMainSync(()->gridFingers(MotionEvent.ACTION_POINTER_UP,1,2)); // lift anchor first
            awaitGridEvent(0,2,98);
            runOnMainSync(()->{
                gridFingers(MotionEvent.ACTION_UP,2);
                activity.selectPlane(1);
                gridFingers(MotionEvent.ACTION_DOWN,7);
            });
            awaitGridEvent(1,7,41);
            runOnMainSync(()->gridFingers(MotionEvent.ACTION_CANCEL,7));
            awaitGridEvent(1,0,98);
            runOnMainSync(()->require(java.util.Arrays.equals(saved[1],activity.pattern.values),
                    "Perform changed the authored pattern"));
        } finally {
            runOnMainSync(()->{
                grid.releaseGridHold(); tap(grid,420,514); activity.selectPlane(0);
                if(activity.audio.playing) activity.togglePlay();
                System.arraycopy(saved[0],0,activity.pattern.values,0,saved[0].length);
                activity.edited();
            });
        }
    }

    private void awaitGridEvent(int sheet,int cell,int velocity) {
        // Wait past the visible-event history so earlier hits cannot satisfy this check.
        SystemClock.sleep(180);
        boolean[] heard={false};
        long deadline=SystemClock.uptimeMillis()+3500;
        while(!heard[0] && SystemClock.uptimeMillis()<deadline) {
            runOnMainSync(()->{
                for(int i=0;i<Pattern.GRID_HISTORY;i++) {
                    long e=activity.readout[Pattern.DISPLAY_GRID+i];
                    heard[0] |= ((e >>> (9*sheet)) & 511)==cell+1 && ((e >>> 45) & 127)==velocity;
                }
            });
            if(!heard[0]) SystemClock.sleep(12);
        }
        require(heard[0],"Grid playback missing sheet "+sheet+" cell "+cell+" velocity "+velocity);
    }

    private void gridFingers(int action,int... cells) {
        int n=cells.length;
        MotionEvent.PointerProperties[] ids=new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] xy=new MotionEvent.PointerCoords[n];
        for(int i=0;i<n;i++) {
            ids[i]=new MotionEvent.PointerProperties();
            ids[i].id=cells[i]; ids[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            xy[i]=new MotionEvent.PointerCoords();
            xy[i].x=grid.x0+grid.scale*(56+(cells[i]+.5f)*110);
            xy[i].y=grid.y0+grid.scale*100; xy[i].pressure=1;
        }
        long t=SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(t,t,action,n,ids,xy,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        grid.dispatchTouchEvent(e); e.recycle();
    }

    private void checkPages() throws Exception {
        activity.selectBank(0);
        activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
        activity.selectDeckPage(TrkrActivity.HEAD);
        activity.selectPlane(0);
        if (activity.audio.playing) activity.togglePlay();
        checkBankMixerNavigation();
        checkFirstActionRows();
        try (Frame home = frame(deck, "lanes")) {
            tap(deck, 392, 32);
            try (Frame setup = frame(deck, "setup")) {
                // A recreated presentation and the phone fallback share the active Setup page.
                TrkrView recreated = new TrkrView(deck.getContext(), activity, false);
                int exact = android.view.View.MeasureSpec.EXACTLY;
                recreated.measure(android.view.View.MeasureSpec.makeMeasureSpec(deck.getWidth(), exact),
                    android.view.View.MeasureSpec.makeMeasureSpec(deck.getHeight(), exact));
                recreated.layout(0, 0, deck.getWidth(), deck.getHeight());
                try (Frame reopened = frame(recreated, null)) {
                    require(setup.bitmap.sameAs(reopened.bitmap), "Recreated lower display must still show Setup");
                }
                require(setup.pixel(24, 250) == PanelView.BACK && setup.pixel(24, 253) == PanelView.PANEL
                    && setup.pixel(24, 299) == PanelView.PANEL && setup.pixel(24, 301) == PanelView.BACK
                    && setup.pixel(24, 315) == PanelView.BACK && setup.pixel(24, 318) == PanelView.PANEL
                    && setup.pixel(24, 364) == PanelView.PANEL && setup.pixel(24, 366) == PanelView.BACK,
                    "Setup rows must match the ROUT and SLAB reference");
                tap(deck, 80, 303);
                require(!activity.setupFiles, "Setup gutter triggered Files");
                tap(deck, 80, 277);
                require(activity.setupFiles, "Setup opens Files");
                try (Frame files = frame(deck, "files")) {
                    require(setup.sameButtonBounds(files, 21, 252, 161, 300), "Files and Back share their position");
                    home.sameTransport(files);
                }
                tap(deck, 80, 277);
                require(!activity.setupFiles, "Files returns to Setup");
                tap(deck, 590, 298);
                try (Frame record = frame(deck, "record")) {
                    require(record.pixel(40, 330) == PanelView.PANEL, "Capture row opened");
                    require(setup.sameButtonBounds(record, 459, 252, 599, 300), "Record and Back rectangles differ");
                    home.sameTransport(record);
                }
                tap(deck, 590, 298);
                try (Frame returned = frame(deck, null)) {
                    require(setup.bitmap.sameAs(returned.bitmap), "second tap did not restore Setup");
                }
            }
            tap(deck, 100, 345);
            require(activity.timingMidi, "Setup MIDI I/O");
            frame(deck, "midi-io").close();
            tap(deck, 100, 345);
            require(!activity.timingMidi, "MIDI detail still active after Back");
            tap(deck, 370, 277);
            require(activity.outputPanel, "Output");
            frame(grid, "output").close();
            tap(deck, 370, 277);
            require(!activity.outputPanel, "Output return");

            tap(deck, 308, 32);
            require(deck.moveConsoleFocus(0, 1, true), "Scenes accepts lower focus");
            for (int i = 0; i < 3; i++) deck.moveConsoleFocus(1, 0, false);
            require(deck.activateConsoleFocus() && deck.showingConsoleProjectDetail(), "Scenes D-pad opens Patterns");
            deck.moveConsoleFocus(0, -1, false);
            require(deck.activateConsoleFocus() && activity.sceneLibrary, "Patterns D-pad returns to Scenes");
            require(deck.activateConsoleFocus() && deck.showingConsoleProjectDetail(), "Scenes preserves Patterns focus");
            tap(deck, 355, 276);
            for (int view : new int[]{SongDesk.PATTERNS, SongDesk.KITS}) {
                int index = 3 + view;
                int x = 52 + index * 584 / 6;
                tap(deck, x, 296);
                require(activity.song.view() == view && deck.showingConsoleProjectDetail(), "open Scenes item " + view);
                try (Frame detail = frame(deck, new String[]{"patterns", "kits"}[view])) {
                    home.sameTransport(detail);
                    require(detail.pixel(x, 296) == PanelView.PANEL, "missing Back at Scenes opener");
                }
                tap(deck, x, 296);
                require(activity.sceneLibrary && !deck.showingConsoleProjectDetail(), "return to Scenes " + view);
            }
            tap(deck, 550, 276);
            require(activity.chainsPanel, "Chains opens");
            frame(grid, "chains").close();
            tap(deck, 550, 276);
            require(!activity.chainsPanel, "Chains returns");

            tap(deck, 142, 32);
            tap(grid, 675, 32);
            require(activity.microtimeGrid, "Microtime sheet");
            tap(grid, 666, 509);
            require(activity.microtimeGrid && !activity.editingLocks() && activity.surface == TrkrActivity.GRID,
                "retired Visits target intercepted touch");
            activity.pattern.setGridSize(8);
            int[] cells = {17, 34, 50, 67, 84, 69, 53, 38, 22};
            long[] times = {0, 50, 100, 150, 200, 250, 300, 350, 400};
            activity.pattern.record(Pattern.MICROTIME, 0, cells, times, cells.length, 450);
            for (int i = 0; i < cells.length; ++i) activity.writeCellMicrotime(cells[i], (i - 4) * 4);
            checkSharedMicrotimeFill();
            try (Frame timing = frame(grid, "microtime")) {
                require(timing.pixel(666, 500) == PanelView.BACK, "obsolete Visits button still visible");
            }
            tap(deck, 125, 406);
            require(activity.clipboardOpen, "Region opens");
            frame(deck, "region").close();
            tap(deck, 125, 406);
            require(!activity.clipboardOpen && activity.microtimeGrid, "Return from Region");
            tap(deck, 392, 32);
            tap(deck, 100, 345);
            require(activity.timingMidi, "MIDI detail opens over Microtime");
            activity.onBackPressed();
            require(activity.microtimeGrid && !activity.timingMidi, "Back must close MIDI before leaving Microtime");
            tap(deck, 142, 32);
            for (int i = 1; i <= 3; i++) {
                tap(deck, 94 + i * 145, 86);
                require(activity.surface == i, "lower tab selects surface " + i);
                if (i == TrkrActivity.GEOMETRY) {
                    tap(grid, 523, 273);
                    require(activity.group == 3, "outer geometry ring selects Y at its new position");
                    activity.selectHead(0);
                    activity.selectPlane(0);
                    checkPitchGeometry();
                    tap(grid, 280, 195);
                }
                if (i == TrkrActivity.WARPS) checkDrawnWarp();
                if (i == TrkrActivity.METERS) {
                    tap(grid, 389, 48);
                    require(grid.showingMixMeters(), "final mix meters");
                    if (screenshots) {
                        activity.togglePlay();
                        try (Frame history = frame(grid, null)) {
                            Canvas capture = new Canvas(history.bitmap);
                            for (int n = 0; n < 64; n++) {
                                if (n % 8 == 0) activity.audio.preview((n / 8) % 4, 0);
                                SystemClock.sleep(30);
                                grid.draw(capture);
                            }
                        }
                        frame(grid, "final-mix").close();
                    }
                    tap(grid, 283, 48);
                    require(!grid.showingMixMeters(), "scope and stereo lane overview");
                    if (screenshots) {
                        for (int lane = 0; lane < Pattern.GROUPS; lane++) {
                            activity.audio.preview(lane, 0);
                            SystemClock.sleep(15);
                        }
                        activity.audio.readMeters(activity.meterReadout, new long[HeadMeters.WORDS]);
                        activity.togglePlay();
                    }
                }
                try (Frame surface = frame(grid, new String[]{"", "geometry", "warps", "meters"}[i])) {
                    require(surface.pixel(784, 32) == PanelView.BACK && surface.pixel(928, 32) == PanelView.BACK,
                        "tabbed surface draws no Back button " + i);
                }
                tap(grid, 887, 36);
                require(activity.surface == i, "former Back area leaves surface selected " + i);
            }
            tap(deck, 94, 86);
            require(activity.surface == TrkrActivity.GRID, "lower Grid tab returns from Meters");

            tap(grid, 110, 32);
            tap(grid, 666, 509);
            require(activity.editingLocks(), "Locks");
            int lockedLane = activity.group, lockedCell = activity.cell;
            for (int x : new int[]{90, 235, 380}) tap(deck, x, 82);
            require(activity.editingLocks() && activity.soundBrowser == null && activity.group == lockedLane
                    && activity.cell == lockedCell, "former sound tabs cannot leave or retarget cell locks");
            try (Frame row = frame(grid, "locks")) {
                require(row.pixel(404, 500) == PanelView.PANEL && row.pixel(538, 500) == PanelView.PANEL
                    && row.pixel(666, 500) == PanelView.ACTIVE_PANEL, "Locks actions have mismatched fills");
            }
            for (int mode = 0; mode < 4; mode++) {
                tap(deck, 90 + 145 * mode, 150);
                require(activity.envelopeMode() == mode, "lower lock section " + mode);
                if (mode == 0) {
                    int slot = activity.envelopeFields()[0], engine = activity.pattern.group(activity.group, 0);
                    int base = activity.pattern.voice(activity.group, engine, slot);
                    require(activity.writeVoiceLock(activity.group, activity.cell, slot, base + 1, true), "write test lock");
                    java.lang.reflect.Method left = TrkrView.class.getDeclaredMethod("editFieldX", int.class);
                    java.lang.reflect.Method top = TrkrView.class.getDeclaredMethod("editFieldY", int.class);
                    left.setAccessible(true); top.setAccessible(true);
                    int x = (Integer)left.invoke(deck, 0) + 16, y = (Integer)top.invoke(deck, 0) + 14;
                    tap(deck, x, y); tap(deck, x, y);
                    require(activity.pattern.voiceLock(activity.group, activity.cell, slot) == Pattern.NO_LOCK
                        && activity.pattern.voice(activity.group, engine, slot) == base, "double-tap clears only the cell lock");
                }
                try (Frame lower = frame(deck, new String[]{"lock-amp", "lock-filter", "lock-engine", "glitch-locks"}[mode])) {
                    home.sameTransport(lower);
                }
            }
            tap(deck, 161, 496);
            require(!activity.audio.playing, "footer gutter started playback");
            tap(deck, 22, 496);
            require(activity.audio.playing, "left edge of lock Play missed");
            tap(deck, 22, 496);
            require(!activity.audio.playing, "lock Pause");
            tap(deck, 530, 82);
            require(!activity.editingLocks() && activity.group == lockedLane && activity.cell == lockedCell,
                    "lock editor Back preserves the originating lane and cell");

            for (TrkrBanks.Mode mode : new TrkrBanks.Mode[]{TrkrBanks.Mode.PERC, TrkrBanks.Mode.SYNTH, TrkrBanks.Mode.SAMPLE}) {
                activity.setBankMode(mode.ordinal());
                tap(deck, 475, 32);
                tap(deck, 560, 32);
                require(activity.bankPicker, "Bank tab opens from " + mode);
                tap(deck, 560, 32);
                require(activity.bankPicker, "Repeated Bank tap stays on Bank from " + mode);
                tap(deck, 475, 32);
                require(!activity.bankPicker, "Sound tab leaves Bank for " + mode);
                require(deck.moveConsoleFocus(0, 1, true), "sound mode accepts lower focus");
                deck.moveConsoleFocus(0, 1, false);
                require(deck.activateConsoleFocus(), "D-pad opens engine");
                require(activity.upperSoundPanel() && !deck.hasConsoleFocus(), "upper engine takes focus " + mode);
                checkEnvelopes(mode);
                tap(grid, 800, 101);
                require(activity.envelopeMode() == 2, "engine tab after Filter " + mode);
                frame(grid, "engine-" + mode.name()).close();
                tap(deck, 100, 405);
                require(!activity.upperSoundPanel(), "upper engine return " + mode);
                tap(deck, 560, 405);
                require(activity.soundBrowser != null, "sound browser " + mode);
                android.view.View browser = ((android.view.ViewGroup) grid.getParent()).getChildAt(1);
                require(browser instanceof SoundBrowserPanel, "ROUT native browser on the upper display");
                button(browser, "Audition");
                button(browser, "Back");
                require(activity.soundBrowser == null, "sound browser return");
                int[] physical = mode == TrkrBanks.Mode.PERC ? new int[]{MembraneKickPatch.ID, MediumPatch.ID}
                        : mode == TrkrBanks.Mode.SYNTH ? new int[]{ScannedPatch.ID} : new int[0];
                for (int engine : physical) {
                    tap(deck, 560, 405);
                    browser = ((android.view.ViewGroup) grid.getParent()).getChildAt(1);
                    activity.toggleBrowserPicker();
                    button(browser, SoundPresets.ENGINES[engine]);
                    button(browser, "Audition");
                    button(browser, "Load");
                    require(SoundPresets.engine(activity.pattern, activity.group) == engine, "loads physical engine from browser");
                    tap(deck, 100, 405);
                    tap(grid, 800, 101);
                    require(activity.activeEngineSelection() != null && activity.envelopeFields().length > 0,
                            "physical engine parameter pages are reachable");
                    tap(deck, 100, 405);
                }
                if (mode == TrkrBanks.Mode.SYNTH) {
                    int lane = activity.group;
                    activity.pattern.setGroup(lane, 0, 2);
                    activity.pattern.setSynth(lane, VoicePatch.FM);
                    tap(deck, 560, 405);
                    browser = ((android.view.ViewGroup) grid.getParent()).getChildAt(1);
                    require(activity.soundBrowser.engine == SoundPresets.FM_FULL_ENGINE && activity.soundBrowser.type() == 0,
                            "recalled percussion lane opens the melodic browser on Bass");
                    button(browser, "Pad");
                    button(browser, "Audition");
                    button(browser, "Back");
                    require(activity.pattern.group(lane, 0) == 2 && activity.pattern.synth(lane) == VoicePatch.FM,
                            "auditioning a melodic preset leaves the recalled percussion lane intact");
                }
            }
            activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
            activity.selectHead(0);
            for (int i = 0; i < 3; ++i) {
                tap(deck, 180 + i * 120, 273);
                require(activity.page == TrkrActivity.MIXER && activity.mixerFocus.view == i, "mixer view " + i);
                if (i == 0) {
                    try (Frame mix = frame(grid, "mix-opening")) {
                        checkLaneHeadings(mix);
                        require(mix.pixel(43, 519) == TrkrView.MIX_STRIP && mix.pixel(43, 523) == PanelView.BACK,
                            "channel strip bottom follows ROUT");
                        require(mix.pixel(70, 140.5f) == PanelView.LINE && mix.pixel(65, 475) == PanelView.BACK,
                            "ROUT heading divider and inactive switch face");
                    }
                    checkMixStrip();
                }
                if (i == 1) {
                    activity.pattern.setSend(0, MixEffects.KEY_SEND, 100);
                    activity.pattern.setSend(1, MixEffects.KEY_SEND, 35);
                    activity.mixChanged();
                }
                try (Frame page = frame(grid, new String[]{"mix", "sends", "fx"}[i])) {
                    if (i == 1) checkLaneHeadings(page);
                }
            }
            for (int i = 0; i < deck.consoleEffects().length; ++i) {
                deck.selectConsoleEffect(i);
                if (i == 0) checkDuckScope();
                frame(grid, "fx-" + i).close();
            }
            deck.selectConsoleEffect(2); // Delay
            activity.pattern.setEffect(MixEffects.DELAY_FEEDBACK, 77);
            tap(grid, 351, 153);
            require(activity.mixerFocus.field == 1, "second FX card focus");
            tap(grid, 351, 153);
            require(activity.pattern.effect(MixEffects.DELAY_FEEDBACK) == MixEffects.DEFAULTS[MixEffects.DELAY_FEEDBACK],
                "double-tap resets FX feedback to its own default");
            activity.pattern.setEffect(MixEffects.DELAY_FEEDBACK, 77);
            tap(grid, 720, 490);
            require(activity.pattern.effect(MixEffects.DELAY_FEEDBACK) == MixEffects.DEFAULTS[MixEffects.DELAY_FEEDBACK], "FX Reset");
            tap(grid, 245, 491);
            require(activity.audio.playing, "FX Play");
            tap(grid, 245, 491);
            require(!activity.audio.playing, "FX Pause");
            tap(grid, 784, 47);
            require(!activity.upperMixerPanel(), "FX Back uses the full reference button");
            tap(deck, 80, 273);
            activity.setBankMode(TrkrBanks.Mode.SAMPLE.ordinal());
            checkSliceEditor();
            activity.openSamplePlayback();
            try (Frame playback = frame(deck, "playback")) { home.sameTransport(playback); }
            tap(deck, 551, 90);
            tap(deck, 530, 267);
            require(activity.upperTimingPanel(), "Tempo");
            tap(deck, 530, 267);
            require(!activity.upperTimingPanel(), "Tempo return");
            tap(deck, 530, 267);
            tap(deck, 238, 86);
            require(activity.surface == TrkrActivity.GEOMETRY && !activity.upperTimingPanel()
                && activity.page == TrkrActivity.ENGINE, "Changing surface from Tempo returns to the sound bank");
            tap(deck, 392, 32);
            require(activity.page == TrkrActivity.SETUP && !activity.timingMidi, "Setup has its own route");
            tap(deck, 370, 277);
            require(activity.outputPanel, "Setup opens Output after leaving Tempo via Geometry");
            tap(deck, 370, 277);
            tap(deck, 93, 86);
        }
    }

    private void checkSharedMicrotimeFill() throws Exception {
        Pattern pattern = activity.pattern;
        tap(deck, 227, 32);
        tap(deck, 86, 267); // Fill → Swing
        // A already visits cell 34. B's timing comes from its rhythm path; X and Y have timing paths.
        for (int lane = 1; lane < 4; ++lane) {
            pattern.clearTimingPath(lane);
            int sheet = lane == 1 ? 0 : Pattern.MICROTIME;
            pattern.record(sheet, lane, new int[]{16 + lane, 34, 83 + lane}, new long[]{0, 25, 60}, 3, 100);
            activity.selectHead(lane);
            activity.pathFill.timingAmount = lane * 4;
            tap(deck, 297, 361); // Apply
            for (int reader = 0; reader < Pattern.GROUPS; ++reader)
                require(pattern.cellMicrotime(reader, 34) == lane * 4, "Newest Fill owns the crossing for every lane");
        }
        activity.edited();
        for (int size : new int[]{8, 16}) {
            pattern.setGridSize(size);
            activity.edited();
            float w = 880f / size, h = 378f / size;
            for (int selected = 0; selected < 4; ++selected) {
                activity.selectHead(selected);
                try (Frame gridFrame = frame(grid, null)) {
                    float left = 56 + 2 * w, top = 77 + 2 * h;
                    boolean centeredValue = false;
                    for (float y = top + h * .45f; y < top + h * .85f; y += .5f) {
                        for (float x = left + 2; x < left + w - 2; x += .5f) {
                            int ink = gridFrame.pixel(x, y);
                            if (ink == PanelView.TEXT && x > left + w * .4f && x < left + w * .6f)
                                centeredValue = true;
                            for (int color : PanelView.COLORS)
                                require(ink != color, "Per-lane value still drawn at crossing");
                        }
                    }
                    require(centeredValue, "Missing shared offset with lane " + selected + " selected at " + size);
                }
            }
        }
        pattern.setGridSize(8);
        activity.selectHead(0);
        activity.pathFill.timingStyle = PathFill.OFF;
        tap(deck, 142, 32); // Table
        activity.edited();
    }

    private String checkAudioWindows() throws Exception {
        StringBuilder report = new StringBuilder();
        java.util.ArrayList<File> fixtures = new java.util.ArrayList<>();
        runOnMainSync(() -> {
            activity.selectBank(0);
            activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
            activity.audio.playing = false;
            for (TrkrBanks.Slot slot : activity.banks.slots) {
                if (slot.configured) {
                    slot.running = slot.index == 0;
                    activity.audio.controlBank(slot.index, slot.controls());
                }
            }
            prepareTimingBank(false);
            activity.selectSurface(TrkrActivity.GRID);
            tap(deck, 43, 32);
        });
        try {
            org.json.JSONObject template = activity.banks.snapshot();
            String label = "XRUN check " + SystemClock.uptimeMillis() + " ";
            for (int i = 0; i < 8; i++) fixtures.add(activity.banks.saveScene(label + i, template));
            measureWindows(report, "Stopped Grid", 0);
            runOnMainSync(activity::togglePlay);
            int[] loads = windowBanks == 0 ? new int[]{1, 2} : new int[]{windowBanks};
            for (int banks : loads) {
                runOnMainSync(() -> {
                    for (int i = 1; i < banks; i++) {
                        activity.selectBank(i);
                        require(activity.banks.selected == i, "benchmark bank selection");
                        activity.setBankMode(TrkrBanks.Mode.PERC.ordinal());
                        prepareTimingBank(true);
                    }
                    activity.selectBank(0);
                });
                require(activity.audio.playing, "transport stays running across bank setup");
                measureWindows(report, banks + " bank Grid", 0);
                measureWindows(report, banks + " bank Setup", 1);
                measureWindows(report, banks + " bank Scenes", 2);
                measureWindows(report, banks + " bank Grid again", 0);
            }
        } finally {
            runOnMainSync(() -> { if (activity.audio.playing) activity.togglePlay(); });
            for (File fixture : fixtures) activity.banks.deleteScene(fixture);
        }
        return report.toString();
    }

    private void prepareTimingBank(boolean physical) {
        TrkrBanks.Slot slot = activity.banks.slots[activity.banks.selected];
        Pattern pattern = PerformanceActivity.densePattern();
        int[] engines = physical ? new int[]{MediumPatch.ID, MembraneKickPatch.ID, MediumPatch.ID, 1}
            : new int[]{0, 1, 2, 4};
        for (int lane = 0; lane < Pattern.GROUPS; lane++) pattern.setGroup(lane, 0, engines[lane]);
        slot.running = true;
        slot.muted = false;
        slot.level = 60;
        slot.lanes = TrkrAudio.ALL_LANES;
        activity.pattern = slot.pattern = pattern;
        activity.audio.controlBank(slot.index, slot.controls());
        activity.audio.change(pattern);
    }

    private void measureWindows(StringBuilder report, String name, int navigation) throws Exception {
        runOnMainSync(() -> {
            tap(deck, navigation == 1 ? 392 : navigation == 2 ? 308 : 43, 32);
            if (navigation == 0) activity.selectSurface(TrkrActivity.GRID);
        });
        int xruns = activity.audio.underruns, deadlines = activity.audio.deadlineMisses;
        long start = System.nanoTime(), lastWindow = start;
        boolean playing = activity.audio.playing;
        long[] signal = {0, -1, -1};
        int windows = 0, worstP99 = 0, worstMax = 0, action = 0;
        AudioTiming.Snapshot observed = null;
        while (System.nanoTime() - start < 16_000_000_000L) {
            if (navigation == 1) {
                int step = action % 6;
                runOnMainSync(() -> tap(deck, step < 2 ? 80 : step < 4 ? 370 : 240, 277));
                if (step >= 4) sceneDialog("Settings", root -> button(root, "Cancel"));
            } else if (navigation == 2) {
                runOnMainSync(() -> tap(deck, 255, 276));
                sceneDialog("Scenes", root -> button(root, "Close"));
            }
            action++;
            SystemClock.sleep(400);
            runOnMainSync(() -> {
                signal[0] = Math.max(signal[0], activity.readout[Pattern.DISPLAY_PEAK]);
                signal[2] = activity.readout[0] & 0xffffffffL;
                if (signal[1] == -1) signal[1] = signal[2];
            });
            AudioTiming.Snapshot s = activity.audio.timing;
            if (s != null && s.stamp > lastWindow && s.stamp - s.windowNs >= start) {
                windows++;
                lastWindow = s.stamp;
                observed = s;
                worstP99 = Math.max(worstP99, s.renderP99);
                worstMax = Math.max(worstMax, s.renderMax);
            }
        }
        require(windows >= 2, "missing complete render windows in " + name);
        require(activity.audio.playing == playing, "transport changed in " + name);
        require(!playing || signal[0] > 0 && signal[1] != signal[2], "no advancing audible fixture in " + name);
        String row = name + "  " + observed.route + " " + observed.rate + " Hz  buffer " + observed.bufferFrames
            + "  XRUN +" + (activity.audio.underruns - xruns) + "  render misses +" + (activity.audio.deadlineMisses - deadlines)
            + "  render p99/max " + worstP99 + "/" + worstMax + " us  windows " + windows + "  PCM peak " + signal[0]
            + (navigation == 0 ? "" : "  actions " + action);
        report.append(row).append('\n');
        android.util.Log.i("TRKR-perf", row);
    }

    private void checkSceneLibrary() throws Exception {
        String prefix = "Check " + SystemClock.uptimeMillis();
        String legacyName = prefix + " Original", renamed = prefix + " Renamed";
        TrkrBanks banks = activity.banks;
        org.json.JSONObject saved = banks.snapshot();
        File second = banks.saveScene(prefix + " Two", saved);
        File legacy = new File(second.getParentFile(), legacyName + ".scene.json");
        try (FileOutputStream file = new FileOutputStream(legacy)) {
            file.write(saved.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        org.json.JSONObject broken = new org.json.JSONObject(saved.toString());
        broken.getJSONArray("banks").getJSONObject(0).put("pattern", "invalid");
        try {
            banks.updateScene(second, broken);
            throw new AssertionError("unreadable update accepted");
        } catch (java.io.IOException expected) {
            require(expected.getMessage().contains("Bank A") &&
                banks.readScene(second).getJSONArray("banks").toString().equals(saved.getJSONArray("banks").toString()),
                "invalid bank is identified and the last good scene survives Update");
        }
        Pattern working = activity.pattern;
        try {
            runOnMainSync(() -> {
                activity.openScene = legacy;
                activity.chains.newChain();
                activity.chains.addScene(legacy);
                tap(deck, 308, 32);
                tap(deck, 255, 276);
            });
            sceneDialog("Scenes", root -> button(root, "Manage"));
            sceneDialog(legacyName, root -> choose(root, "Rename"));
            sceneDialog("Rename scene", root -> {
                find(root, android.widget.EditText.class, null).setText(renamed);
                button(root, "Save");
            });
            sceneDialog("Scenes", root -> {
                android.widget.TextView active = find(root, android.widget.TextView.class, renamed);
                require(active != null && active.isActivated() && active.getCurrentTextColor() == PanelView.HIT,
                    "current scene highlighted after renaming");
                require(find(root, android.widget.Button.class, "Save as") != null
                    && find(root, android.widget.Button.class, "Update").isEnabled()
                    && find(root, android.widget.Button.class, "Project") != null, "ROUT library action row");
                require(!find(root, android.widget.Button.class, "Delete").isEnabled(), "Delete requires a checked scene");
                android.widget.ListView list = find(root, android.widget.ListView.class, null);
                for (int i = 0; i < list.getCount(); ++i) if (banks.sceneName(second).equals(list.getItemAtPosition(i).toString())) {
                    require(list.getOnItemLongClickListener().onItemLongClick(list, list.getChildAt(i-list.getFirstVisiblePosition()),
                        i, list.getItemIdAtPosition(i)), "hold opens the chosen scene");
                    return;
                }
                throw new AssertionError("second scene missing");
            });
            sceneDialog(banks.sceneName(second), root -> choose(root, "Duplicate"));
            sceneDialog("Scenes", root -> button(root, "Manage"));
            require(legacy.isFile() && banks.readScene(legacy).getJSONArray("banks").toString().equals(saved.getJSONArray("banks").toString()),
                "renaming preserves the eight saved banks and the original scene identity");
            require(activity.openScene.equals(legacy) && activity.chains.steps().get(0).file.equals(legacy.getName())
                && activity.chains.stepName(activity.chains.steps().get(0)).equals(renamed), "active scene and chain follow rename");
            TrkrBanks reopened = new TrkrBanks(activity, activity.getSharedPreferences("scene-library-test", 0));
            reopened.scenes();
            require(reopened.sceneName(legacy).equals(renamed), "renamed legacy scene survives cold listing");
            try { banks.renameScene(legacy, banks.sceneName(second)); throw new AssertionError("duplicate rename accepted"); }
            catch (java.io.IOException expected) { require(banks.sceneName(legacy).equals(renamed), "duplicate leaves scene unchanged"); }
            sceneDialog(renamed, root -> choose(root, "Phrase Length"));
            sceneDialog("Phrase Length  /  " + renamed, root -> choose(root, "Set Beats"));
            sceneDialog("Phrase Beats  /  " + renamed, root -> {
                find(root, android.widget.EditText.class, null).setText("3.75");
                button(root, "Save");
            });
            sceneDialog("Scenes", root -> {
                checkSceneBox(root, renamed);
                checkSceneBox(root, banks.sceneName(second));
                checkSceneBox(root, banks.sceneName(second) + " copy");
                require(activity.openScene.equals(legacy), "checking a row never recalls it");
                button(root, "Delete 3");
            });
            require(banks.readScene(legacy).getInt("phrase") == 15, "phrase beats stored in quarter beats");
            sceneDialog("Delete 3 selected scenes?", root -> button(root, "Cancel"));
            require(legacy.isFile() && second.isFile(), "cancel keeps both scenes");
            sceneDialog("Scenes", root -> button(root, "Delete 3"));
            sceneDialog("Delete 3 selected scenes?", root -> button(root, "Delete"));
            sceneDialog("Scenes", root -> {
                require(find(root, android.widget.Button.class, "Manage") == null
                    && !find(root, android.widget.Button.class, "Update").isEnabled(), "no current scene after deletion");
                button(root, "Close");
            });
            require(!legacy.exists() && !second.exists() && activity.openScene == null && activity.pattern == working,
                "confirmed deletion only removes saved scenes");
            File replacement = banks.saveScene(legacyName, saved);
            try { require(!replacement.equals(legacy), "reusing a deleted name cannot rebind a chain"); }
            finally { banks.deleteScene(replacement); }
        } finally {
            if (legacy.exists()) banks.deleteScene(legacy);
            if (second.exists()) banks.deleteScene(second);
            for (File file : banks.scenes()) if (banks.sceneName(file).equals(prefix + " Two copy")) banks.deleteScene(file);
        }
    }

    private void sceneDialog(String title, java.util.function.Consumer<android.view.View> action) throws Exception {
        long end = SystemClock.uptimeMillis() + 4000;
        while (SystemClock.uptimeMillis() < end) {
            boolean[] done = {false};
            Throwable[] failed = {null};
            runOnMainSync(() -> {
                try {
                    for (android.view.View root : android.view.inspector.WindowInspector.getGlobalWindowViews()) {
                        if (!root.isShown() || find(root, android.widget.TextView.class, title) == null) continue;
                        android.widget.ListView list = find(root, android.widget.ListView.class, null);
                        if (list != null && list.getCount() > 0 && list.getChildCount() == 0) continue;
                        action.accept(root);
                        done[0] = true;
                        break;
                    }
                } catch (Throwable problem) { failed[0] = problem; }
            });
            if (failed[0] != null) throw new AssertionError("Scene dialog " + title, failed[0]);
            if (done[0]) return;
            SystemClock.sleep(40);
        }
        throw new AssertionError("Scene dialog did not appear: " + title);
    }

    private static <T extends android.view.View> T find(android.view.View view, Class<T> type, String text) {
        if (type.isInstance(view) && (text == null || text.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())
                || ((android.widget.TextView)view).getText().toString().equalsIgnoreCase(text)))
            return type.cast(view);
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup)view;
            for (int i = 0; i < group.getChildCount(); ++i) {
                T result = find(group.getChildAt(i), type, text);
                if (result != null) return result;
            }
        }
        return null;
    }

    private static void checkSceneBox(android.view.View root, String name) {
        android.widget.TextView title = find(root, android.widget.TextView.class, name);
        require(title != null, "visible scene row " + name);
        android.widget.CheckBox box = find((android.view.View)title.getParent(), android.widget.CheckBox.class, null);
        require(box != null && !box.isChecked(), "checkbox beside " + name);
        box.performClick();
    }

    private static void button(android.view.View root, String label) {
        android.widget.Button button = find(root, android.widget.Button.class, label);
        require(button != null && button.isEnabled(), "enabled " + label);
        button.performClick();
    }

    private static void choose(android.view.View root, String name) {
        android.widget.ListView list = find(root, android.widget.ListView.class, null);
        for (int i = 0; i < list.getCount(); ++i) {
            if (name.equals(list.getItemAtPosition(i))) {
                list.performItemClick(list.getChildAt(i - list.getFirstVisiblePosition()), i, list.getItemIdAtPosition(i));
                return;
            }
        }
        throw new AssertionError("Missing choice " + name);
    }

    private void checkDuckScope() throws Exception {
        SceneDuck original = activity.audio.sceneDuck;
        Pattern active = activity.pattern;
        int depth = active.effect(MixEffects.DUCK_DEPTH);
        activity.setMixValue(active, MixEffects.DUCK_SCOPE, 1);
        activity.setMixValue(active, MixEffects.DUCK_DEPTH, 13);
        require(activity.mixValue(new Pattern(), MixEffects.DUCK_DEPTH) == 13 && active.effect(MixEffects.DUCK_DEPTH) == depth,
            "all banks show the scene dynamics and retain their local depth");
        org.json.JSONObject scene = new org.json.JSONObject().put("priorityDuck", activity.audio.sceneDuck.encode());
        require(SceneDuck.read(scene).global() && !SceneDuck.read(new org.json.JSONObject()).global(),
            "new and older scenes restore the correct scope");
        activity.audio.preview(0, 0);
        SystemClock.sleep(100);
        frame(grid, "duck-global").close();
        require(activity.audio.error.isEmpty(), "global rack renders on Thor");
        activity.audio.sceneDuck = original;
    }

    private void checkLaneHeadings(Frame page) {
        int x = PanelView.WIDE_LEFT;
        for (int lane = 0; lane < Pattern.GROUPS; lane++) {
            boolean found = false;
            while (!found && x < PanelView.WIDE_RIGHT) {
                for (int y = 94; y <= 109 && !found; y++)
                    found = page.pixel(x, y) == PanelView.COLORS[lane];
                x++;
            }
            require(found, "strip header identifies lane " + Pattern.PADS[lane] + " in its BPM color");
        }
    }

    private void checkMixStrip() throws Exception {
        int lane = activity.group, bank = activity.banks.selected;
        int bankLevel = activity.banks.slots[bank].level, laneLevel = activity.pattern.level(lane);
        dragTo(grid, 850, 290, 850, 325);
        require(activity.banks.slots[bank].level == 50 && activity.pattern.level(lane) == laneLevel
            && activity.group == lane, "bank fader is independent of lane selection and level");
        grid.activateMixerFocus();
        grid.moveMixerFocus(1, 0);
        require(activity.banks.slots[bank].level == 51, "bank fader D-pad increment");
        grid.activateMixerFocus();
        tap(grid, 850, 325);
        tap(grid, 850, 325);
        require(activity.banks.slots[bank].level == 100 && activity.pattern.level(lane) == laneLevel,
            "double-tap resets the bank fader without changing lane level");
        activity.setBankLevel(bank, bankLevel, true);
        grid.stepMixerStrip(-1);
        require(activity.group == 3, "L1 from the bank fader selects lane Y");
        grid.stepMixerStrip(1);
        activity.selectHead(3);
        require(activity.group == 3 && activity.mixerFocus.field == 1, "face key returns to its lane level");
        activity.selectHead(lane);
        boolean mute = activity.pattern.muted(0), solo = activity.pattern.soloed(0);
        tap(grid, 70, 485);
        tap(grid, 160, 485);
        require(activity.pattern.muted(0) != mute && activity.pattern.soloed(0) != solo, "separate M and S buttons");
        try (Frame focused = frame(grid, null)) {
            require(focused.pixel(150, 459) == PanelView.HIT && focused.pixel(150, 475) != PanelView.BACK,
                "touch focuses solo with the same outline and tint as the D-pad");
        }
        tap(grid, 305, 102);
        try (Frame mixer = frame(grid, "mix-switches")) {
            checkLaneHeadings(mixer);
            require(mixer.pixel(51, 468) == (mute ? PanelView.BACK : PanelView.ACTIVE_PANEL)
                && mixer.pixel(145, 468) == (solo ? PanelView.BACK : PanelView.ACTIVE_PANEL),
                "mute and solo show the latched face after focus moves");
        }
        tap(grid, 120, 485);
        require(activity.pattern.muted(0) != mute && activity.pattern.soloed(0) != solo, "switch gap is inert");
        tap(grid, 70, 485);
        tap(grid, 160, 485);
    }

    private void checkEnvelopes(TrkrBanks.Mode bank) throws Exception {
        // Measured in the 960 x 540 upper canvas from ROUT on Thor, with its default hint visible.
        boolean sample = bank == TrkrBanks.Mode.SAMPLE;
        for (int mode = 0; mode < 2; ++mode) {
            boolean amp = mode == 0;
            tap(grid, amp ? 130 : 466, 102);
            require(activity.envelopeMode() == mode, "envelope tab " + bank);
            float top = sample ? 151.5f : 134.5f;
            float end = sample ? amp ? 353f : 276f : amp ? 367.5f : 289f;
            int cardY = Math.round(end) + 7;
            String kind = amp ? "amp" : "filter";
            try (Frame page = frame(grid, bank.name() + "-" + kind)) {
                require(page.pixel(34, top - .5f) != PanelView.PANEL && page.pixel(34, top) == PanelView.PANEL
                    && page.pixel(34, end - .5f) == PanelView.PANEL && page.pixel(34, end) != PanelView.PANEL,
                    bank + " " + kind + " plot bounds differ from ROUT");
                boolean colored = false;
                for (int y = (int) top + 21; y < end - 10 && !colored; ++y)
                    for (int x = 44; x < 899 && !colored; ++x)
                        colored = page.pixel(x, y) == PanelView.COLORS[activity.group];
                require(colored, "live trace has the lane color " + bank + " " + kind);
                require(page.pixel(33, cardY + 2) == PanelView.PANEL, "card below graph");
            }
            if (amp) {
                activity.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                activity.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
                require(activity.focusedEnvelopeField() == VoicePatch.AMP_CURVE, "D-pad reaches attack curve on " + bank);
            }
            int cols = activity.envelopeColumns();
            int[] fields = activity.envelopeFields();
            int engine = activity.pattern.group(activity.group, 0), first = fields[0];
            int initial = VoicePatch.defaultFor(engine, first);
            activity.pattern.setVoice(activity.group, engine, first, initial + 1);
            tap(grid, 48, cardY + 15);
            tap(grid, 48, cardY + 15);
            require(activity.pattern.voice(activity.group, engine, first) == initial, "double-tap restores " + bank + " " + kind);
            for (int i = 0; i < fields.length; i++) {
                int slot = i, x = 30 + (slot % cols * 906 + 30) / cols;
                tap(grid, x, cardY + 15 + slot / cols * 78);
                require(activity.focusedEnvelopeField() == fields[i], "touch target for " + VoicePatch.lockLabel(fields[i]));
            }
        }
    }

    private void checkSliceEditor() throws Exception {
        int frames = 24000;
        short[] pcm = new short[frames * 2];
        for (int i = 0; i < frames; ++i) {
            double phase = (i % 6000) / 48000.0;
            short value = (short) (28000 * Math.exp(-phase * 36) * Math.sin(2 * Math.PI * phase * (100 + 55 * (i / 6000))));
            pcm[2 * i] = pcm[2 * i + 1] = value;
        }
        ResampleTake take = new ResampleTake(null);
        take.append(pcm, 48000);
        File file = new File(activity.getCacheDir(), "Four hits.wav");
        take.write(file);
        byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
        Wav wav = Wav.read(new java.io.ByteArrayInputStream(bytes));
        SliceEditor.Source source = new SliceEditor.Source(0, 0, android.net.Uri.fromFile(file),
            bytes, wav, java.util.Collections.emptyList(), 4);
        String previous = activity.sampleName[0];
        activity.sampleName[0] = file.getName();
        try {
            SliceEditor editor = new SliceEditor(activity, source, 1);
            int exact = android.view.View.MeasureSpec.EXACTLY;
            editor.measure(android.view.View.MeasureSpec.makeMeasureSpec(grid.getWidth(), exact),
                android.view.View.MeasureSpec.makeMeasureSpec(grid.getHeight(), exact));
            editor.layout(0, 0, grid.getWidth(), grid.getHeight());
            try (Frame slice = frame(editor, "slice-editor")) {
                require(editor.markerCopy().size() == 4 && slice.pixel(885, 27) == PanelView.PANEL, "Slice editor header and cues");
            }
        } finally { activity.sampleName[0] = previous; }
    }

    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    private void checkPitchGeometry() throws Exception {
        Pattern pattern = activity.pattern;
        int[] original = pattern.values.clone();
        try {
            pattern.setGroup(0, 4, 0);
            pattern.record(0, 0, new int[]{17, 18, 19, 20}, new long[]{0, 1, 2, 3}, 4, 4);
            for (int cell = 17; cell <= 20; ++cell) {
                pattern.setGate(cell, cell != 20);
                pattern.setBlank(0, cell, cell == 18);
            }
            try (Frame geometry = frame(grid, null)) {
                require(geometry.pixel(280, 195) == PanelView.COLORS[0], "Pitch hit has a filled bead");
                require(geometry.pixel(358, 273) != PanelView.COLORS[0], "Pitch fill blank has a hollow bead");
                require(geometry.pixel(202, 273) != PanelView.COLORS[0], "Closed pitch gate has a hollow bead");
            }
            // Two returns to the same hit count individually. The off-grid step is skipped.
            pattern.record(0, 1, new int[]{17, 17, 255, 20}, new long[]{0, 1, 2, 3}, 4, 4);
            pattern.setBlank(1, 17, false);
            pattern.values[pattern.head(0, 2)] = 0;
            String[][] counts = new String[Pattern.GROUPS][2];
            grid.draw(new Canvas() {
                @Override public void drawText(String text, float x, float y, android.graphics.Paint paint) {
                    for (int lane = 0; lane < Pattern.GROUPS; lane++) {
                        if (y == 193 + lane * 46 && (x == 744 || x == 838))
                            counts[lane][x == 744 ? 0 : 1] = text;
                    }
                }
            });
            require("2".equals(counts[0][0]) && "4".equals(counts[0][1]), "A counts its blank and rest as steps");
            require("2".equals(counts[1][0]) && "3".equals(counts[1][1]), "B counts repeated hits in the active grid");
            require("0".equals(counts[2][0]) && "0".equals(counts[2][1]), "Empty lane shows both zero counts");
            int[] beforeSelection = pattern.values.clone();
            for (int lane = 0; lane < Pattern.GROUPS; lane++) {
                tap(grid, 750, 184 + lane * 46);
                require(activity.group == lane, "Geometry row selects " + Pattern.PADS[lane]);
                try (Frame geometry = frame(grid, null)) {
                    for (int row = 0; row < Pattern.GROUPS; row++)
                        require(geometry.pixel(920, 209 + row * 46) == (row == lane ? PanelView.COLORS[row] : PanelView.LINE),
                            "Geometry highlights only the selected lane");
                }
            }
            require(java.util.Arrays.equals(beforeSelection, pattern.values), "Lane rows preserve authored steps");
            tap(grid, 358, 273);
            tap(grid, 358, 273);
            require(pattern.triggerHit(0, 18), "Double-tapping a pitch blank restores a hit");
        } finally {
            System.arraycopy(original, 0, pattern.values, 0, original.length);
            activity.edited();
        }
    }

    private void checkDrawnWarp() throws Exception {
        SongWarps shape = activity.song.library.warpDraft;
        SongWarps before = new SongWarps(shape);
        long time = SystemClock.uptimeMillis();
        int oldPass = activity.song.warpPass;
        tap(grid, 370, 110);
        int pass = activity.song.warpPass;
        int[] xs = {44, 262, 480, 698, 916}, ys = {425, 403, 251, 183, 145};
        for (int i = 0; i < xs.length; i++) {
            int action = i == 0 ? MotionEvent.ACTION_DOWN : i == xs.length - 1 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
            MotionEvent e = MotionEvent.obtain(time, time + i * 12, action,
                grid.x0 + xs[i] * grid.scale, grid.y0 + ys[i] * grid.scale, 0);
            grid.dispatchTouchEvent(e);
            e.recycle();
            if (action != MotionEvent.ACTION_UP) require(shape.sameShape(before), "stroke commits on release");
        }
        require(pass == 1 && shape.value(pass, SongWarps.TYPE) == SongWarps.DRAWN
                && shape.value(pass, SongWarps.FIRST_POINT) == 8 && shape.value(pass, SongWarps.FIRST_POINT + 1) == 62,
                "stroke sets selected pass timing parameters");
        double prior = shape.localShape(pass, .375);
        tap(grid, 371, 300); // Between the old 25% and 50% controls.
        require(Math.abs(prior - shape.localShape(pass, .375)) > .002, "A single tap between quarter points edits the curve");
        require(SongWarps.decode(shape.encode()).sameShape(shape), "saved freehand and legacy passes reopen");
        SongWarps committed = new SongWarps(shape);
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_CANCEL}) {
            MotionEvent event = MotionEvent.obtain(down, down + action, action, grid.x0 + 410 * grid.scale,
                    grid.y0 + 210 * grid.scale, 0);
            grid.dispatchTouchEvent(event);
            event.recycle();
        }
        require(shape.sameShape(committed), "Interrupted strokes retain the committed curve");
        tap(grid, 177, 483);
        require(activity.song.auditioningWarp(), "audition draft from drawing");
        tap(grid, 410, 47);
        tap(grid, 410, 47);
        try (Frame params = frame(grid, null)) {
            require(params.pixel(410, 72) == PanelView.HIT && params.pixel(285, 72) != PanelView.HIT,
                    "Parameters stays selected on a second tap");
            require(params.pixel(30, 362) == PanelView.PANEL, "editable warp field has a card face");
        }
        dragTo(grid, 345, 453, 385, 453);
        require(shape.value(pass, SongWarps.FIRST_POINT) > 8 && shape.value(pass, SongWarps.FIRST_POINT) < 62,
                "drawn timing can be fine-tuned from the parameter slider");
        frame(grid, "warp-parameters").close();
        tap(grid, 285, 47);
        tap(grid, 285, 47);
        try (Frame draw = frame(grid, "warp-drawn")) {
            require(draw.pixel(285, 72) == PanelView.HIT && draw.pixel(410, 72) != PanelView.HIT,
                    "Draw stays selected on a second tap");
        }
        activity.song.library.warpDraft = before;
        activity.song.warpPass = oldPass;
        activity.song.save();
    }

    private static void dragTo(TrkrView panel, int x, int y, int endX, int endY) {
        long start = SystemClock.uptimeMillis();
        long time = start;
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(start, time++, action,
                panel.x0 + panel.scale * (action == MotionEvent.ACTION_DOWN ? x : endX),
                panel.y0 + panel.scale * (action == MotionEvent.ACTION_DOWN ? y : endY), 0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            panel.dispatchTouchEvent(e);
            e.recycle();
        }
    }

    private static void tap(TrkrView panel, int x, int y) {
        long time = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(time, time, action, panel.x0 + x * panel.scale,
                panel.y0 + y * panel.scale, 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            panel.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    private Frame frame(PanelView panel, String name) throws Exception {
        Frame result = new Frame(panel);
        if (name != null && (name.equals("mix-opening") || name.equals("slice-editor") || name.equals("chains")
                || name.equals("fx") || name.startsWith("engine-"))) {
            require(result.pixel(784, 32) == PanelView.PANEL && result.pixel(928, 32) == PanelView.PANEL
                && result.pixel(779, 32) != PanelView.PANEL && result.pixel(784, 74) != PanelView.PANEL,
                name + " header Back differs from ROUT");
            require(panel.wideBack(780, 20.5f) && panel.wideBack(929.5f, 73)
                && !panel.wideBack(779.5f, 40) && !panel.wideBack(800, 20)
                && !panel.wideBack(800, 73.5f) && !panel.wideBack(930, 32), name + " Back touch area");
        }
        if (screenshots && name != null) {
            File image = new File(activity.getFilesDir(), "panel-" + name + ".png");
            try (FileOutputStream output = new FileOutputStream(image)) {
                result.bitmap.compress(Bitmap.CompressFormat.PNG, 100, output);
            }
        }
        return result;
    }

    private static final class Frame implements AutoCloseable {
        final Bitmap bitmap;
        final PanelView panel;
        Frame(PanelView panel) {
            this.panel = panel;
            bitmap = Bitmap.createBitmap(panel.getWidth(), panel.getHeight(), Bitmap.Config.ARGB_8888);
            panel.draw(new Canvas(bitmap));
        }
        int pixel(float x, float y) {
            return bitmap.getPixel(Math.round(panel.x0 + x * panel.scale), Math.round(panel.y0 + y * panel.scale));
        }
        boolean sameButtonBounds(Frame other, int left, int top, int right, int bottom) {
            for (int y : new int[]{top - 2, top + 1, bottom - 2, bottom + 1})
                for (int x : new int[]{left - 2, left + 2, right - 2, right + 1})
                    if (pixel(x, y) != other.pixel(x, y)) return false;
            return true;
        }
        void sameTransport(Frame other) {
            for (int y = 481; y < 535; ++y)
                for (int x = 18; x < 164; ++x)
                    require(pixel(x, y) == other.pixel(x, y), "Play styling or placement differs at " + x + "," + y);
        }
        @Override public void close() { bitmap.recycle(); }
    }
}
