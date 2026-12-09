package de.vokio.fixture;

import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.Rect;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Actual held keys and editor transitions; no injected crash, provider, or keyboard callback. */
public final class RepeatLifecycleInstrumentation extends TypingInstrumentation {
    long down;
    Rect held;
    void hold() throws Exception { hold('\b'); }
    void hold(char key) throws Exception {
        held = keys.get(key);
        down = SystemClock.uptimeMillis();
        motion(MotionEvent.ACTION_DOWN);
    }
    String out(String cmd) throws Exception {
        try (java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int n;
            while ((n = in.read(b)) != -1) bytes.write(b, 0, n);
            return bytes.toString("UTF-8").trim();
        }
    }
    /** Editor command sent from inside the editor process: no shell start-up between finger down and the command. */
    void now(String op) {
        getTargetContext().sendBroadcast(new android.content.Intent("de.vokio.fixture.COMMAND").setPackage("de.vokio.fixture").putExtra("op", op));
    }
    void motion(int action) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
            held.centerX(), held.centerY(), 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        getUiAutomation().injectInputEvent(e, true);
        e.recycle();
    }
    public void onStart() {
        Bundle result = new Bundle();
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            // This observer runs in the editor process; Vokio is not instrumented or restarted.
            shell("am start -n de.vokio.fixture/.EditorActivity");
            Thread.sleep(1500);
            for (int i = 0; i < 6; i++) {
                command("reset");
                shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz");
                Thread.sleep(500); layout();
                hold(); Thread.sleep(900);
                String shortened = text();
                check(shortened.length() < 52, "Held delete repeats before transition " + i);
                command("other-end"); Thread.sleep(900);
                AccessibilityNodeInfo second = node("fixture-second", false);
                String secondText = second == null ? "<missing editor>" : String.valueOf(second.getText());
                check("Other ".equals(secondText),
                    "Held key must not delete text in newly focused field " + i + ": " + secondText);
                motion(MotionEvent.ACTION_UP); held = null;
                shell("input keyevent 4"); Thread.sleep(150);
                command("reset"); Thread.sleep(400); layout(); press('q');
                expect("Before q", "Typing resumes after hide and field switch " + i);
                check("de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService".equals(
                    android.provider.Settings.Secure.getString(getTargetContext().getContentResolver(), "default_input_method")),
                    "Vokio remains selected " + i);
            }
            // An editor that restarts input on its own field while the finger is still down (as editors do after
            // changing their text or attributes) is the same field: the held key keeps working there.
            for (int i = 0; i < 3; i++) {
                command("reset");
                shell("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --es text abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz");
                Thread.sleep(500); layout();
                hold(); Thread.sleep(700);
                now("restart"); Thread.sleep(500);
                int afterRestart = text().length();
                Thread.sleep(700);
                int later = text().length();
                check(afterRestart < 52 && later < afterRestart,
                    "Held delete keeps repeating in the same field after restartInput " + i + ": " + afterRestart + " -> " + later);
                motion(MotionEvent.ACTION_UP); held = null; Thread.sleep(300);
                int released = text().length(); Thread.sleep(500);
                check(text().length() == released, "Held delete ends with the finger after restartInput " + i);
                command("reset"); Thread.sleep(400); layout();
                hold('q'); Thread.sleep(40); now("restart"); Thread.sleep(120);
                motion(MotionEvent.ACTION_UP); held = null;
                expect("Before q", "Key pressed across restartInput of the same field still types " + i);
            }
            // Android recreates the keyboard view on every configuration change. Two changes in quick succession (dark
            // theme switching on and off, a rotation right after the keyboard appeared, HOME and return from a landscape
            // app) dispose a view that has not measured its keys yet. The keyboard process must survive and type afterwards.
            String auto = out("settings get system accelerometer_rotation"), user = out("settings get system user_rotation"), night = out("cmd uimode night");
            String firstPid = out("pidof de.denkfrequenz.vokio");
            try {
                command("reset"); Thread.sleep(600); layout();
                for (int i = 0; i < 8; i++) {
                    shell("cmd uimode night yes"); if (i % 2 == 1) Thread.sleep(i * 15L); shell("cmd uimode night no");
                    if (i % 4 == 3) { shell("cmd uimode night yes"); shell("cmd uimode night no"); }
                    Thread.sleep(1200);
                }
                check(!firstPid.isEmpty() && firstPid.equals(out("pidof de.denkfrequenz.vokio")), "Keyboard process survives rapid theme changes: " + firstPid + " -> " + out("pidof de.denkfrequenz.vokio"));
                command("reset"); Thread.sleep(700); layout(); press('q');
                expect("Before q", "Typing works after rapid theme changes");
                shell("settings put system accelerometer_rotation 0"); shell("settings put system user_rotation 1"); Thread.sleep(2200);
                for (int i = 0; i < 6; i++) {
                    shell("input keyevent 3"); Thread.sleep(i % 2 == 0 ? 1500 : 700);
                    shell("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(i % 3 == 0 ? 2000 : 900);
                    if (i % 2 == 1) { shell("settings put system user_rotation 0"); shell("settings put system user_rotation 1"); Thread.sleep(1800); }
                }
                Thread.sleep(1500);
                String after = out("pidof de.denkfrequenz.vokio");
                check(firstPid.equals(after), "Keyboard process survives HOME, return and rotation around a landscape editor: " + firstPid + " -> " + after);
                command("reset"); Thread.sleep(800); layout(); press('q');
                expect("Before q", "Typing works in the landscape editor afterwards");
            } finally {
                shell("cmd uimode night " + (night.contains("yes") ? "yes" : night.contains("auto") ? "auto" : "no"));
                shell("settings put system user_rotation " + (user.isEmpty() || "null".equals(user) ? "0" : user));
                shell("settings put system accelerometer_rotation " + (auto.isEmpty() || "null".equals(auto) ? "0" : auto)); Thread.sleep(1500);
            }
            shot("repeat-lifecycle");
            result.putString("status", failed.isEmpty() ? "passed" : "failed");
        } catch (Throwable t) {
            result.putString("status", "failed"); result.putString("failure", t.toString());
            try { shot("repeat-failure"); } catch (Exception ignored) {}
        } finally {
            if (held != null) motion(MotionEvent.ACTION_CANCEL);
        }
        result.putString("passed_checks", String.join("; ", passed));
        result.putString("failed_checks", String.join("; ", failed));
        finish("passed".equals(result.getString("status")) ? -1 : 0, result);
    }
}
