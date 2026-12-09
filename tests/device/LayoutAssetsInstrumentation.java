package de.vokio.fixture;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.File;
import java.io.FileOutputStream;

/** Touchscreen regression on the signed release APK, using only the synthetic editor. */
public final class LayoutAssetsInstrumentation extends TypingInstrumentation {
    private String targetPackage;

    @Override public void onCreate(Bundle args) {
        targetPackage = args.getString("keyboardPackage", "de.sascha.voice.test");
        if (!targetPackage.equals("de.sascha.voice.test") && !targetPackage.equals("de.denkfrequenz.vokio.preview")) {
            throw new IllegalArgumentException("Unexpected keyboard package");
        }
        super.onCreate(args);
    }

    private void touch(Rect r) throws Exception {
        long start = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, r.centerX(), r.centerY(), 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            getUiAutomation().injectInputEvent(event, true);
            event.recycle();
        }
        Thread.sleep(200);
    }

    private void key(String label) throws Exception { touch(bounds(label)); }

    private void require(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        passed.add(label);
        Bundle progress = new Bundle(); progress.putString("check", label); sendStatus(1, progress);
    }

    private boolean diagnostic(AccessibilityNodeInfo n) {
        if (n == null) return false;
        String text = String.valueOf(n.getText());
        if (text.contains("Last layout computation") || text.contains("FileNotFoundException") ||
                text.contains("Failed to load stylesheet") || text.contains("Clipboard overlay")) return true;
        for (int i = 0; i < n.getChildCount(); i++) if (diagnostic(n.getChild(i))) return true;
        return false;
    }

    private boolean noOverlay() {
        getUiAutomation().clearCache();
        for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) if (diagnostic(w.getRoot())) return false;
        return true;
    }

    @Override void shot(String name) throws Exception {
        File output = new File(getTargetContext().getExternalFilesDir(null), name + ".png");
        Bitmap bitmap = getUiAutomation().takeScreenshot();
        try (FileOutputStream stream = new FileOutputStream(output)) {
            if (bitmap == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) throw new AssertionError("Screenshot failed");
        } finally { if (bitmap != null) bitmap.recycle(); }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            String ime = targetPackage + "/de.sascha.voice.SparkyInputMethodService";
            shell("ime enable " + ime); shell("ime set " + ime);
            shell("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(1200);
            reset(131073);
            require(noOverlay(), "Alphabet keyboard has no diagnostic overlay");
            require(keys.get('.').bottom > getTargetContext().getResources().getDisplayMetrics().heightPixels * .8f,
                    "Keyboard remains anchored at the bottom of the screen");
            int width = getTargetContext().getResources().getDisplayMetrics().widthPixels;
            Rect bottomLeft = new Rect(0, keys.get('.').top, (int)(width * .14f), keys.get('.').bottom);
            Rect secondPage = new Rect(0, keys.get('m').top, (int)(width * .14f), keys.get('m').bottom);
            touch(bottomLeft);
            require(node("1", true) != null && node("@", true) != null, "First symbol page is complete");
            key("1"); key("@");
            touch(secondPage);
            for (String symbol : new String[]{"~", "√", "π", "©", "[", "]"}) {
                require(node(symbol, true) != null, "Second symbol page contains " + symbol);
                key(symbol);
            }
            require(noOverlay(), "Second symbol page has no diagnostic overlay");
            require("Test 1@~√π©[]".equals(text()), "Symbols reach the editor exactly: " + text());
            shot("layout-symbols-" + targetPackage);
            touch(bottomLeft); layout(); type("vokio");
            require("Test 1@~√π©[]vokio".equals(text()), "Returning to letters preserves editor and input");
            for (int i = 0; i < 12; i++) {
                touch(bottomLeft); touch(secondPage);
                require(node("√", true) != null && noOverlay(), "Symbol page survives switch " + (i + 1));
                touch(bottomLeft); layout();
            }
            for (int i = 0; i < 3; i++) {
                shell("input keyevent 4"); Thread.sleep(250);
                tap("fixture-first"); layout();
                require(noOverlay(), "Reopening keyboard has no overlay " + (i + 1));
            }
            require(failed.isEmpty(), "All layout checks passed");
            shot("layout-letters-" + targetPackage);
            result.putString("status", "passed");
        } catch (Throwable failure) {
            result.putString("status", "failed");
            result.putString("failure", failure.toString());
            try { shot("layout-failure-" + targetPackage); } catch (Exception ignored) { }
        }
        result.putString("keyboardPackage", targetPackage);
        result.putString("passed_checks", String.join("; ", passed));
        result.putString("failed_checks", String.join("; ", failed));
        finish("passed".equals(result.getString("status")) ? -1 : 0, result);
    }
}
