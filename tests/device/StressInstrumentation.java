package de.vokio.fixture;

import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.*;

/**
 * Long seeded sequences of real touchscreen input on the installed keyboard from the external editor process:
 * taps, overlapping fingers, held keys, swipes, glide strokes, long presses, layer and panel changes, mixed with
 * field changes, hiding, restartInput, input types, HOME and rotation. Nothing is injected into Vokio and no
 * exception is provoked; the run only watches whether the keyboard process survives, stays selected and still types.
 */
public final class StressInstrumentation extends TypingInstrumentation {
    static final String IME = "de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService", PKG = "de.denkfrequenz.vokio";
    Random rnd; long seed; final ArrayDeque<String> trail = new ArrayDeque<>(); int actions, injectFailures, restarts, selectionChanges, pickerDismissed, anrDialogs, recovered;
    final List<String> incidents = new ArrayList<>(); final Map<String,Integer> histogram = new TreeMap<>();
    String pid = ""; Rect win = new Rect(); float[] rowY = new float[4]; float keyW; boolean landscape;
    final TreeMap<Integer,float[]> fingers = new TreeMap<>(); long downTime;

    // ---- real multi-finger touch stream -------------------------------------------------------
    private void send(int action, int actionId, boolean sync) {
        int n = fingers.size(); if (n == 0) return;
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n]; MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
        int i = 0, index = 0;
        for (Map.Entry<Integer,float[]> f : fingers.entrySet()) {
            pp[i] = new MotionEvent.PointerProperties(); pp[i].id = f.getKey(); pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords(); pc[i].x = f.getValue()[0]; pc[i].y = f.getValue()[1]; pc[i].pressure = 1; pc[i].size = 1;
            if (f.getKey() == actionId) index = i; i++;
        }
        int full = action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP ? action | (index << MotionEvent.ACTION_POINTER_INDEX_SHIFT) : action;
        MotionEvent e = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), full, n, pp, pc, 0, 0, 1, 1, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0);
        if (!getUiAutomation().injectInputEvent(e, sync) && sync) injectFailures++;
        e.recycle();
    }
    void down(int id, float x, float y) { boolean first = fingers.isEmpty(); if (first) downTime = SystemClock.uptimeMillis(); fingers.put(id, new float[]{x, y}); send(first ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_POINTER_DOWN, id, true); }
    void move(int id, float x, float y, boolean sync) { float[] f = fingers.get(id); if (f == null) return; f[0] = x; f[1] = y; send(MotionEvent.ACTION_MOVE, id, sync); }
    void up(int id) { if (!fingers.containsKey(id)) return; send(fingers.size() == 1 ? MotionEvent.ACTION_UP : MotionEvent.ACTION_POINTER_UP, id, true); fingers.remove(id); }
    void cancelTouch() { if (fingers.isEmpty()) return; send(MotionEvent.ACTION_CANCEL, fingers.firstKey(), true); fingers.clear(); }
    void liftAll() { while (!fingers.isEmpty()) up(fingers.lastKey()); }
    void glideTo(int id, float x, float y, int ms, boolean flood) throws Exception {
        float[] f = fingers.get(id); if (f == null) return; float x0 = f[0], y0 = f[1]; long start = SystemClock.uptimeMillis();
        while (true) { long t = SystemClock.uptimeMillis() - start; if (t >= ms) break; float k = t / (float) ms; move(id, x0 + (x - x0) * k, y0 + (y - y0) * k, !flood); if (!flood) SystemClock.sleep(8); else SystemClock.sleep(1); }
        move(id, x, y, true);
    }

    // ---- geometry: fractions of the keyboard window; refreshed from real key bounds when the letters are shown ----
    Rect imeWindow() { getUiAutomation().clearCache(); for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) { Rect r = new Rect(); w.getBoundsInScreen(r); return r; } return null; }
    boolean refresh() {
        Rect w = imeWindow(); if (w == null || w.height() < 100) return false; win = w;
        try { Rect q = bounds("q"), a = bounds("a"), m = bounds("m"), dot = bounds("."), p = bounds("p");
            rowY[0] = q.centerY(); rowY[1] = a.centerY(); rowY[2] = m.centerY(); rowY[3] = dot.centerY(); keyW = (p.centerX() - q.centerX()) / 9f;
        } catch (Throwable other) { // another layer or panel: keep proportions of the window
            float top = w.top + w.height() * .22f, h = w.height() * .62f; for (int i = 0; i < 4; i++) rowY[i] = top + h * (i + .5f) / 4f; keyW = w.width() / 10f;
        }
        landscape = w.width() > w.height() * 2; return true;
    }
    float lx(char c) { String rows = "qwertzuiop|asdfghjkl|yxcvbnm"; int r = 0, col = 0; for (String row : rows.split("\\|")) { int at = row.indexOf(c); if (at >= 0) { col = at; break; } r++; }
        float left = win.left + (r == 0 ? keyW * .5f : r == 1 ? keyW : keyW * 2f); return left + col * keyW; }
    float ly(char c) { return "qwertzuiop".indexOf(c) >= 0 ? rowY[0] : "asdfghjkl".indexOf(c) >= 0 ? rowY[1] : rowY[2]; }
    char letter() { return "qwertzuiopasdfghjklyxcvbnm".charAt(rnd.nextInt(26)); }
    float fx(float fraction) { return win.left + win.width() * fraction; }
    float[] special(String name) {
        switch (name) { case "shift": return new float[]{fx(.07f), rowY[2]}; case "delete": return new float[]{fx(.93f), rowY[2]}; case "symbols": return new float[]{fx(.07f), rowY[3]};
            case "comma": return new float[]{fx(.21f), rowY[3]}; case "utility": return new float[]{fx(.30f), rowY[3]}; case "space": return new float[]{fx(.55f), rowY[3]}; case "dot": return new float[]{fx(.79f), rowY[3]}; default: return new float[]{fx(.92f), rowY[3]}; }
    }
    float[] anywhere() { return new float[]{fx(.04f + rnd.nextFloat() * .92f), rowY[0] - keyW * .3f + rnd.nextFloat() * (rowY[3] - rowY[0] + keyW * .6f)}; }

    // ---- environment ----------------------------------------------------------------------------
    String sh(String cmd) throws Exception { try (java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(cmd))) { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[4096]; int n; while ((n = in.read(b)) != -1) o.write(b, 0, n); return o.toString("UTF-8").trim(); } }
    void op(String op) throws Exception { sh("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op " + op); }
    String selected() { return android.provider.Settings.Secure.getString(getTargetContext().getContentResolver(), "default_input_method"); }
    void log(String what) { trail.addLast(actions + ":" + what); if (trail.size() > 45) trail.removeFirst(); String kind = what.split("[ (]")[0]; histogram.merge(kind, 1, Integer::sum); }
    /** Dialogs of the system that must not be driven by random touches: keyboard picker, "not responding". */
    void dialogs() throws Exception {
        getUiAutomation().clearCache();
        for (AccessibilityWindowInfo w : getUiAutomation().getWindows()) { AccessibilityNodeInfo root = w.getRoot(); if (root == null) continue; String pkg = String.valueOf(root.getPackageName());
            if (w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM || "android".equals(pkg) || pkg.contains("systemui")) {
                String all = dump(root, 0);
                if (all.contains("isn't responding") || all.contains("reagiert nicht")) { anrDialogs++; incidents.add("ANR dialog after " + trail); sh("input keyevent 4"); }
                else if (all.contains("Choose input method") || all.contains("Eingabemethode") || all.contains("On-screen keyboard") || all.contains("Select input method")) { pickerDismissed++; sh("input keyevent 4"); Thread.sleep(300); }
            } }
    }
    String dump(AccessibilityNodeInfo n, int depth) { if (n == null || depth > 12) return ""; StringBuilder b = new StringBuilder(); if (n.getText() != null) b.append(n.getText()).append('|'); for (int i = 0; i < n.getChildCount(); i++) b.append(dump(n.getChild(i), depth + 1)); return b.toString(); }
    void health(String when) throws Exception {
        dialogs();
        String now = sh("pidof " + PKG);
        if (!now.equals(pid)) { restarts++; incidents.add("keyboard process " + pid + " -> " + (now.isEmpty() ? "<none>" : now) + " " + when + "; last actions " + trail); pid = now; }
        String ime = selected(); if (!IME.equals(ime)) { selectionChanges++; incidents.add("selected keyboard became " + ime + " " + when + "; last actions " + trail); sh("ime enable " + IME); sh("ime set " + IME); Thread.sleep(800); }
    }
    void ensureKeyboard() throws Exception {
        for (int i = 0; i < 4; i++) { Rect w = imeWindow(); if (w != null && w.height() > 100) { refresh(); return; }
            if (i == 0) op("reopen"); else if (i == 1) { op("reset"); } else { sh("am start -n de.vokio.fixture/.EditorActivity"); recovered++; } Thread.sleep(900); }
        incidents.add("keyboard window did not come back; last actions " + trail); refresh();
    }

    // ---- actions -------------------------------------------------------------------------------
    void tapAt(float[] p, int holdMs) { down(0, p[0], p[1]); SystemClock.sleep(holdMs); up(0); }
    void act() throws Exception {
        int k = rnd.nextInt(100); actions++;
        if (k < 22) { int n = 1 + rnd.nextInt(6); StringBuilder s = new StringBuilder(); for (int i = 0; i < n; i++) { char c = letter(); s.append(c); float x = lx(c), y = ly(c); down(0, x, y); if (rnd.nextInt(3) == 0) move(0, x + keyW * (rnd.nextFloat() - .5f) * .7f, y + keyW * (rnd.nextFloat() - .5f) * .5f, true); SystemClock.sleep(15 + rnd.nextInt(60)); up(0); SystemClock.sleep(rnd.nextInt(50)); } if (rnd.nextBoolean()) tapAt(special("space"), 30); log("taps " + s); }
        else if (k < 30) { char a = letter(), b = letter(), c = letter(); down(0, lx(a), ly(a)); SystemClock.sleep(20); down(1, lx(b), ly(b)); SystemClock.sleep(15); up(0); SystemClock.sleep(10); down(0, lx(c), ly(c)); SystemClock.sleep(15); up(1); SystemClock.sleep(10); up(0); log("rolling " + a + b + c); }
        else if (k < 37) { // three fingers at once, lifted in an order that leaves stale pointer indices if indices were ever trusted
            char a = letter(), b = letter(), c = letter(), d = letter(); down(0, lx(a), ly(a)); down(1, lx(b), ly(b)); down(2, lx(c), ly(c)); SystemClock.sleep(20); int v = rnd.nextInt(3);
            if (v == 0) { up(0); up(1); down(0, lx(d), ly(d)); up(2); up(0); } else if (v == 1) { up(1); up(0); down(1, lx(d), ly(d)); move(2, lx(c) + keyW, ly(c), true); up(1); up(2); } else { up(2); up(0); up(1); }
            log("three-finger " + a + b + c + d + " v" + v); }
        else if (k < 47) { // held delete, optionally with a second finger and a change of field, visibility or session while held
            float[] del = special("delete"); int hold = 350 + rnd.nextInt(1300), v = rnd.nextInt(8); down(0, del[0], del[1]); SystemClock.sleep(hold / 2);
            String what = "";
            if (v == 0) { char c = letter(); down(1, lx(c), ly(c)); SystemClock.sleep(40); up(1); what = "+tap"; }
            else if (v == 1) { op("other-end"); what = "+other field"; } else if (v == 2) { op("hide"); what = "+hide"; } else if (v == 3) { op("restart"); what = "+restartInput"; }
            else if (v == 4) { sh("input keyevent 3"); what = "+HOME"; } else if (v == 5) { float[] sp = special("space"); down(1, sp[0], sp[1]); glideTo(1, sp[0] - keyW * 3, sp[1], 160, false); up(1); what = "+space swipe"; }
            else if (v == 6) { glideTo(0, del[0] - keyW * (2 + rnd.nextInt(5)), del[1], 250, false); what = "+swipe left"; }
            SystemClock.sleep(hold / 2); if (rnd.nextInt(6) == 0) cancelTouch(); else up(0);
            if (v == 4) { sh("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(900); }
            log("hold-delete " + hold + "ms" + what); }
        else if (k < 55) { // cursor swipe on space, optionally overlapped by a delete swipe (the gesture pair that crashed 0.20.18)
            float[] sp = special("space"), del = special("delete"); boolean both = rnd.nextBoolean(); int dir = rnd.nextBoolean() ? -1 : 1;
            down(0, sp[0], sp[1]); glideTo(0, sp[0] + dir * keyW * (1 + rnd.nextInt(4)), sp[1], 180, false);
            if (both) { down(1, del[0], del[1]); glideTo(1, del[0] - keyW * (1 + rnd.nextInt(5)), del[1], 180, false); if (rnd.nextBoolean()) { up(0); up(1); } else { up(1); up(0); } } else up(0);
            log("space-swipe" + (both ? "+delete-swipe" : "")); }
        else if (k < 68) { // glide stroke; variants end it by a second finger, a cancel, or a change underneath
            int n = 3 + rnd.nextInt(5), v = rnd.nextInt(9); StringBuilder s = new StringBuilder(); char c = letter(); s.append(c); down(0, lx(c), ly(c)); boolean flood = v == 7;
            for (int i = 1; i < n; i++) { c = letter(); s.append(c); glideTo(0, lx(c), ly(c), 60 + rnd.nextInt(160), flood);
                if (i == n / 2) { if (v == 0) { char t = letter(); down(1, lx(t), ly(t)); SystemClock.sleep(30); up(1); } else if (v == 1) op("other"); else if (v == 2) op("hide"); else if (v == 3) op("restart"); else if (v == 4) op("password"); } }
            if (v == 5) cancelTouch(); else up(0);
            log("glide " + s + " v" + v); }
        else if (k < 74) { char c = letter(); down(0, lx(c), ly(c)); SystemClock.sleep(420 + rnd.nextInt(300)); int v = rnd.nextInt(4);
            if (v == 0) glideTo(0, lx(c) + keyW * (rnd.nextFloat() - .5f) * 2, ly(c) - keyW * 1.2f, 150, false); else if (v == 1) { char t = letter(); down(1, lx(t), ly(t)); SystemClock.sleep(40); up(1); } else if (v == 2) op("other");
            up(0); log("long-press " + c + " v" + v); }
        else if (k < 80) { int v = rnd.nextInt(5); if (v == 0) tapAt(special("shift"), 30); else if (v == 1) { tapAt(special("shift"), 30); SystemClock.sleep(60); tapAt(special("shift"), 30); }
            else { tapAt(special("symbols"), 30); Thread.sleep(250); int n = 2 + rnd.nextInt(8); for (int i = 0; i < n; i++) { float[] p = anywhere(); if (p[1] > rowY[3] - keyW * .4f && p[0] > fx(.35f) && p[0] < fx(.72f)) continue; tapAt(p, 25 + rnd.nextInt(40)); } if (v != 4) { tapAt(special("symbols"), 30); Thread.sleep(200); } }
            log("layer v" + v); }
        else if (k < 86) { // emoji or clipboard view through the real shortcuts, random touches there, back to the keys
            String panel = rnd.nextBoolean() ? "Emojis" : "Zwischenablage"; AccessibilityNodeInfo n = node(panel, true); if (n == null) { log("panel missing"); return; } while (n != null && !n.isClickable()) n = n.getParent(); if (n != null) n.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(500);
            int touches = 3 + rnd.nextInt(8); for (int i = 0; i < touches; i++) { float[] p = anywhere(); down(0, p[0], p[1]); if (rnd.nextBoolean()) glideTo(0, p[0] + keyW * (rnd.nextFloat() - .5f) * 4, p[1] + keyW * (rnd.nextFloat() - .5f) * 3, 120, false); up(0); }
            AccessibilityNodeInfo back = node("Zur Tastatur", true); while (back != null && !back.isClickable()) back = back.getParent(); if (back != null) back.performAction(AccessibilityNodeInfo.ACTION_CLICK); Thread.sleep(400); log("panel " + panel); }
        else if (k < 95) { int v = rnd.nextInt(10); String what;
            if (v == 0) { op("other"); what = "other"; } else if (v == 1) { op("reset"); what = "reset"; } else if (v == 2) { op("restart"); what = "restartInput"; } else if (v == 3) { op("hide"); Thread.sleep(300); op("reopen"); what = "hide/reopen"; }
            else if (v == 4) { op("password"); what = "password"; } else if (v == 5) { int[] types = {2, 3, 33, 17, 131073, 524289, 4}; int t = types[rnd.nextInt(types.length)]; sh("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type " + t + " --es text abcdefghijklmnopqrstuvwxyz0123456789"); what = "input type " + t; }
            else if (v == 6) { sh("input keyevent 4"); Thread.sleep(250); op("reopen"); what = "BACK/reopen"; } else if (v == 7) { sh("input keyevent 3"); Thread.sleep(500); sh("am start -n de.vokio.fixture/.EditorActivity"); what = "HOME/return"; }
            else if (v == 8) { sh("am broadcast -a de.vokio.fixture.COMMAND -p de.vokio.fixture --es op typing --ei type 131073 --es text " + "langerlangerlangertext".substring(0, 6 + rnd.nextInt(16))); what = "new text"; } else { op("select-all"); what = "select all"; }
            Thread.sleep(500); log("editor " + what); }
        else { landscape = !landscape; sh("settings put system user_rotation " + (landscape ? 1 : 0)); Thread.sleep(1500); log("rotate " + (landscape ? "landscape" : "portrait")); }
        liftAll();
    }

    Bundle launch;
    @Override public void onCreate(Bundle a) { launch = a; super.onCreate(a); }
    @Override public void onStart() {
        Bundle result = new Bundle(); Bundle args = launch == null ? new Bundle() : launch;
        seed = Long.parseLong(args.getString("seed", "1")); long seconds = Long.parseLong(args.getString("seconds", "150")); rnd = new Random(seed);
        String rotationAuto = "", rotationUser = "";
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo(); info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; getUiAutomation().setServiceInfo(info);
            rotationAuto = sh("settings get system accelerometer_rotation"); rotationUser = sh("settings get system user_rotation"); sh("settings put system accelerometer_rotation 0"); sh("settings put system user_rotation 0");
            sh("am start -n de.vokio.fixture/.EditorActivity"); Thread.sleep(1800); op("reset"); Thread.sleep(700); ensureKeyboard();
            pid = sh("pidof " + PKG); check(!pid.isEmpty(), "keyboard process runs before the sequence"); check(IME.equals(selected()), "Vokio selected before the sequence"); String firstPid = pid;
            long end = SystemClock.uptimeMillis() + seconds * 1000;
            while (SystemClock.uptimeMillis() < end) {
                try { act(); } catch (AssertionError | RuntimeException harness) { liftAll(); log("harness " + harness.getClass().getSimpleName()); }
                if (actions % 4 == 0) { ensureKeyboard(); }
                if (actions % 6 == 0) health("during the sequence");
            }
            liftAll(); sh("settings put system user_rotation 0"); Thread.sleep(1200); health("at the end");
            // the keyboard must still type after everything
            op("reset"); Thread.sleep(900); ensureKeyboard(); layout(); press('q'); Thread.sleep(400); String typed = text();
            check("Before q".equalsIgnoreCase(typed), "keyboard still types after the sequence: " + typed);
            check(restarts == 0, "keyboard process never ended during " + actions + " actions (pid " + firstPid + ")");
            check(selectionChanges == 0, "Vokio stayed the selected keyboard");
            check(anrDialogs == 0, "no 'not responding' dialog");
            shot("stress-" + seed);
            result.putString("status", failed.isEmpty() ? "passed" : "failed");
        } catch (Throwable t) { result.putString("status", "failed"); result.putString("failure", t.toString()); try { shot("stress-failure-" + seed); } catch (Exception ignored) {} }
        finally { try { liftAll(); sh("settings put system user_rotation " + ("null".equals(rotationUser) || rotationUser.isEmpty() ? "0" : rotationUser)); sh("settings put system accelerometer_rotation " + ("null".equals(rotationAuto) || rotationAuto.isEmpty() ? "0" : rotationAuto)); } catch (Throwable ignored) {} }
        result.putString("seed", String.valueOf(seed)); result.putInt("actions", actions); result.putInt("process_restarts", restarts); result.putInt("selection_changes", selectionChanges); result.putInt("anr_dialogs", anrDialogs);
        result.putInt("picker_dismissed", pickerDismissed); result.putInt("inject_failures", injectFailures); result.putInt("editor_relaunches", recovered); result.putString("action_mix", histogram.toString());
        result.putString("incidents", String.join(" || ", incidents)); result.putString("passed_checks", String.join("; ", passed)); result.putString("failed_checks", String.join("; ", failed));
        finish("passed".equals(result.getString("status")) ? -1 : 0, result);
    }
}
