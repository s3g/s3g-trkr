package com.s3g.thoraudio;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.function.Predicate;

public final class ProfileNavigator extends AccessibilityService {
    static final String AYN_SETTINGS = "com.odin.settings";
    private static final String FILES_GOOGLE = "com.google.android.documentsui";
    private static final String FILES_AOSP = "com.android.documentsui";
    private static ProfileNavigator navigator;

    private enum Stage { SETTINGS, SCRIPT_DIALOG, PICKER_MENU, PICKER_ROOT, SCRIPT }
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable advance = this::navigate;
    private ProfileDocuments.Profile profile;
    private Stage stage;
    private long expires;

    static boolean connected() { return navigator != null; }

    static void begin(ProfileDocuments.Profile choice) {
        if (navigator == null) return;
        navigator.profile = choice;
        navigator.stage = Stage.SETTINGS;
        navigator.expires = SystemClock.uptimeMillis() + 25_000;
        navigator.ui.removeCallbacks(navigator.advance);
        navigator.ui.postDelayed(navigator.advance, 250);
    }

    static void cancel() {
        if (navigator != null) navigator.clear();
    }

    @Override protected void onServiceConnected() { navigator = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() { clear(); }
    @Override public void onDestroy() {
        clear();
        if (navigator == this) navigator = null;
        super.onDestroy();
    }

    private void clear() {
        profile = null;
        ui.removeCallbacks(advance);
    }

    private void navigate() {
        if (profile == null || SystemClock.uptimeMillis() >= expires) {
            clear();
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        boolean moved = root != null && navigateWindow(root);
        if (profile != null) ui.postDelayed(advance, moved ? 500 : 200);
    }

    private boolean navigateWindow(AccessibilityNodeInfo root) {
        CharSequence owner = root.getPackageName();
        if (owner == null) return false;
        switch (stage) {
            case SETTINGS:
                if (!AYN_SETTINGS.contentEquals(owner)) return false;
                if (click(findText(root, "Run script as Root"))) {
                    stage = Stage.SCRIPT_DIALOG;
                    return true;
                }
                AccessibilityNodeInfo scroll = find(root, AccessibilityNodeInfo::isScrollable);
                return scroll != null && scroll.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            case SCRIPT_DIALOG:
                if (AYN_SETTINGS.contentEquals(owner) && click(findText(root, "Select a script"))) {
                    stage = Stage.PICKER_MENU;
                    return true;
                }
                return false;
            case PICKER_MENU:
                if (!isPicker(owner)) return false;
                if (findText(root, "Open from") != null) {
                    stage = Stage.PICKER_ROOT;
                    return true;
                }
                if (click(find(root, node -> matches(node.getContentDescription(), "Show roots")
                        || matches(node.getContentDescription(), "Open navigation drawer")))) {
                    stage = Stage.PICKER_ROOT;
                    return true;
                }
                return false;
            case PICKER_ROOT:
                if (!isPicker(owner)) return false;
                if (click(findText(root, "Thor Audio"))) {
                    stage = Stage.SCRIPT;
                    return true;
                }
                AccessibilityNodeInfo roots = find(root, node -> node.isScrollable()
                    && node.getViewIdResourceName() != null && node.getViewIdResourceName().endsWith("/roots_list"));
                return roots != null && roots.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            case SCRIPT:
                if (isPicker(owner) && click(findText(root, profile.name))) {
                    clear();
                    return true;
                }
                return false;
            default:
                return false;
        }
    }

    private boolean isPicker(CharSequence owner) {
        return owner != null && (FILES_AOSP.contentEquals(owner) || FILES_GOOGLE.contentEquals(owner));
    }

    private AccessibilityNodeInfo findText(AccessibilityNodeInfo node, String label) {
        return find(node, child -> matches(child.getText(), label));
    }

    private boolean matches(CharSequence candidate, String label) {
        return candidate != null && label.equalsIgnoreCase(candidate.toString().trim());
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo node, Predicate<AccessibilityNodeInfo> match) {
        if (node == null || !node.isVisibleToUser()) return null;
        if (match.test(node)) return node;
        for (int index = 0; index < node.getChildCount(); index++) {
            AccessibilityNodeInfo result = find(node.getChild(index), match);
            if (result != null) return result;
        }
        return null;
    }

    private boolean click(AccessibilityNodeInfo node) {
        while (node != null && !node.isClickable()) node = node.getParent();
        return node != null && node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}
