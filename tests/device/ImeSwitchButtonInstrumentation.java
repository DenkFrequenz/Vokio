package de.vokio.fixture;

import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/**
 * From Android 16 on, Android draws a keyboard switch button right below the enter key; one short tap replaces the
 * keyboard without asking. Real touches from the external editor process: short taps at that place must leave Vokio
 * selected, type nothing and keep the keys where they are; holding the space bar must still open Android's keyboard
 * list (switching on purpose), and Android's back must still hide the keyboard.
 */
public final class ImeSwitchButtonInstrumentation extends TypingInstrumentation {
    static final String IME = "de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService";
    String selected() { return android.provider.Settings.Secure.getString(getTargetContext().getContentResolver(), "default_input_method"); }
    AccessibilityNodeInfo byId(AccessibilityNodeInfo n, String id) {
        if (n == null) return null;
        if (id.equals(n.getViewIdResourceName())) return n;
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo m = byId(n.getChild(i), id); if (m != null) return m; }
        return null;
    }
    Rect switchButton() {
        getUiAutomation().clearCache();
        for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) {
            AccessibilityNodeInfo n = byId(w.getRoot(), "android:id/input_method_nav_ime_switcher");
            if (n != null && n.isVisibleToUser()) { Rect r = new Rect(); n.getBoundsInScreen(r); return r; }
        }
        return null;
    }
    void touch(float x, float y, long holdMs) {
        long t = SystemClock.uptimeMillis();
        MotionEvent down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0); down.setSource(InputDevice.SOURCE_TOUCHSCREEN); getUiAutomation().injectInputEvent(down, true); down.recycle();
        SystemClock.sleep(holdMs);
        MotionEvent up = MotionEvent.obtain(t, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, x, y, 0); up.setSource(InputDevice.SOURCE_TOUCHSCREEN); getUiAutomation().injectInputEvent(up, true); up.recycle();
    }
    /** Android's keyboard menu or picker is open: a system window (neither the keyboard nor the editor) lists Vokio. */
    boolean imeListed() throws Exception {
        for (int attempt = 0; attempt < 6; attempt++) {
            getUiAutomation().clearCache();
            for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) {
                if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
                AccessibilityNodeInfo root = w.getRoot();
                if (find(root, "Vokio KI Keyboard") != null && find(root, "fixture-first") == null) return true;
            }
            Thread.sleep(400);
        }
        return false;
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; getUiAutomation().setServiceInfo(info);
            shell("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(1500);
            command("reset"); Thread.sleep(700); layout();
            check(IME.equals(selected()), "Vokio is the selected keyboard at the start");
            Rect button = switchButton();
            result.putString("switch_button", button == null ? "not shown" : button.toShortString());
            int screenH = getTargetContext().getResources().getDisplayMetrics().heightPixels, screenW = getTargetContext().getResources().getDisplayMetrics().widthPixels;
            Rect dot = keys.get('.'), q = keys.get('q');
            // Key geometry for comparison between builds: the keys must not move when Android's bar is gone.
            result.putString("q_top_px", String.valueOf(q.top)); result.putString("dot_bottom_px", String.valueOf(dot.bottom));
            Rect ime = null; getUiAutomation().clearCache();
            for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { ime = new Rect(); w.getBoundsInScreen(ime); }
            int bottom = ime == null ? screenH : Math.max(ime.bottom, dot.bottom + 2);
            float stripY = button != null ? button.centerY() : dot.bottom + (bottom - dot.bottom) * .55f;
            float rightX = button != null ? button.centerX() : screenW * .85f, leftX = screenW * .125f;
            result.putString("strip_below_keys_px", String.valueOf(bottom - dot.bottom));
            check(bottom - dot.bottom >= 40, "Space below the bottom key row is kept: " + (bottom - dot.bottom) + " px");
            // Short taps where Android puts its switch button (below enter and full stop), as a thumb produces by accident.
            for (int i = 0; i < 4; i++) {
                touch(rightX + (i - 1.5f) * 30f, stripY, 40 + i * 25); Thread.sleep(1600);
                if (node("fixture-first", false) == null) { shell("input keyevent 4"); Thread.sleep(700); } // a list or dialog opened: close it
                check(IME.equals(selected()), "Short tap " + i + " below the enter key leaves Vokio selected: " + selected());
                if (!IME.equals(selected())) { shell("ime set " + IME); Thread.sleep(1500); shell("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(1500); }
            }
            check(switchButton() == null, "Android's one-tap keyboard switch button is not shown below the keys");
            expect("Before ", "Taps below the keys type nothing");
            // Bottom left, where Android puts its hide button: the keyboard stays open.
            touch(leftX, stripY, 60); Thread.sleep(1200);
            check(node("q", true) != null, "A tap below the bottom left key leaves the keyboard open");
            if (node("q", true) == null) { command("reopen"); Thread.sleep(1200); }
            command("reset"); Thread.sleep(700); layout(); press('q');
            expect("Before q", "Vokio still types after the taps");
            // Switching on purpose stays possible: holding the space bar opens Android's keyboard list.
            Rect space = keys.get(' ');
            touch(space.centerX(), space.centerY(), 1700); Thread.sleep(1500);
            check(imeListed(), "Holding the space bar opens Android's keyboard list");
            shot("ime-switch-menu");
            shell("input keyevent 4"); Thread.sleep(900);
            check(IME.equals(selected()), "Closing the list leaves Vokio selected");
            // Android's back closes the keyboard (the hide button of Android's bar is gone with the bar).
            command("reset"); Thread.sleep(700); layout();
            shell("input keyevent 4"); Thread.sleep(1200);
            check(node("q", true) == null && node("fixture-first", false) != null, "Back hides the keyboard and stays in the editor");
            command("reopen"); Thread.sleep(1200);
            check(node("q", true) != null, "The keyboard opens again");
            shot("ime-switch-button");
            result.putString("status", failed.isEmpty() ? "passed" : "failed");
        } catch (Throwable t) {
            result.putString("status", "failed"); result.putString("failure", t.toString());
            try { shot("ime-switch-failure"); } catch (Exception ignored) {}
        } finally {
            try { if (!IME.equals(selected())) shell("ime set " + IME); } catch (Exception ignored) {}
        }
        result.putString("passed_checks", String.join("; ", passed)); result.putString("failed_checks", String.join("; ", failed));
        finish("passed".equals(result.getString("status")) ? -1 : 0, result);
    }
}
