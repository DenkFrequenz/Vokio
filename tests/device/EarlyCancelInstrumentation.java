package de.vokio.fixture;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * A recording start that is abandoned before Android has brought up the recording service: the real start button
 * and the real cancel command, first within one main-thread turn (the cancel always wins), then racing the service
 * start. Android ends the whole app when a service requested with startForegroundService() stops without entering
 * the foreground; this run is inside Vokio's process, so such an end aborts it. Local microphone test only: no
 * provider, no network.
 */
public final class EarlyCancelInstrumentation extends TypingInstrumentation {
    Activity home; Object app;
    Object get(Object target, String name) throws Exception { Field f = target.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(target); }
    void cancel() { try { Method m = app.getClass().getDeclaredMethod("command", String.class); m.setAccessible(true); m.invoke(app, "CANCEL"); } catch (Exception e) { throw new RuntimeException(e); } }
    View view(String id) { return home.findViewById(home.getResources().getIdentifier(id, "id", home.getPackageName())); }
    String phase() throws Exception { return String.valueOf(get(app, "phase")); }
    boolean await(String phase, long ms) throws Exception { long end = SystemClock.uptimeMillis() + ms; while (SystemClock.uptimeMillis() < end) { if (phase.equals(phase())) return true; Thread.sleep(40); } return phase.equals(phase()); }
    /** The recording service's foreground notice (id 1) is currently posted. */
    boolean recordingNotice() {
        for (android.service.notification.StatusBarNotification n : getTargetContext().getSystemService(android.app.NotificationManager.class).getActiveNotifications()) if (n.getId() == 1) return true;
        return false;
    }
    String message() { try { return String.valueOf(get(app, "message")); } catch (Exception e) { return "?"; } }
    @Override public void onStart() {
        Bundle out = new Bundle(); SharedPreferences prefs = getTargetContext().getSharedPreferences("settings", 0);
        boolean existed = prefs.contains("setup_complete"), setup = prefs.getBoolean("setup_complete", false);
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; getUiAutomation().setServiceInfo(info);
            app = getTargetContext().getApplicationContext();
            prefs.edit().putBoolean("setup_complete", true).commit();
            home = startActivitySync(new Intent().setClassName(getTargetContext(), "de.sascha.voice.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); Thread.sleep(900);
            runOnMainSync(() -> view("nav_settings").performClick()); Thread.sleep(800);
            if (node("Sprache öffnen", false) != null) tap("Sprache öffnen");
            seek("Diktat & Anbieter"); tap("Diktat & Anbieter"); Thread.sleep(700);
            // The start button of the local microphone test belongs to this opened section; its listener is the production one.
            final View start = view("microphone_test");
            check(start != null && await("idle", 3000), "Microphone test is reachable and idle");
            // The cancel reaches the app before Android has delivered the start to the service.
            for (int i = 0; i < 3; i++) {
                final String[] between = new String[1];
                runOnMainSync(() -> { start.performClick(); try { between[0] = phase(); } catch (Exception e) { between[0] = "?"; } cancel(); });
                check("starting".equals(between[0]) && "idle".equals(phase()), "Start requested, then cancelled before the service exists " + i + ": " + between[0] + " -> " + phase());
                Thread.sleep(700);
                check(!recordingNotice(), "No recording notice is left 0.7 s after the abandoned start " + i);
                Thread.sleep(i == 0 ? 11300 : 3300); // Android's verdict on the abandoned start arrives within this time.
                check(await("idle", 2000), "App is alive and idle after the abandoned start " + i + ": " + message());
            }
            // The cancel races the service start: before its creation, before its first command or while it records.
            for (int i = 0; i < 8; i++) {
                runOnMainSync(start::performClick);
                if (i > 0) SystemClock.sleep(i * 6L);
                runOnMainSync(this::cancel);
                check(await("idle", 9000), "Racing cancel " + i + " (" + i * 6 + " ms) ends idle: " + message());
                Thread.sleep(1500);
            }
            Thread.sleep(11000);
            // Several starts abandoned back to back within one main-thread turn: no pause in which a service could settle.
            for (int round = 0; round < 3; round++) {
                final StringBuilder seen = new StringBuilder();
                runOnMainSync(() -> { for (int k = 0; k < 4; k++) { start.performClick(); try { seen.append(phase()).append('>'); } catch (Exception e) { seen.append("?>"); } cancel(); try { seen.append(phase()).append(' '); } catch (Exception e) { seen.append("? "); } } });
                check("starting>idle starting>idle starting>idle starting>idle".equals(seen.toString().trim()), "Four starts abandoned back to back " + round + ": " + seen);
                Thread.sleep(round == 0 ? 12000 : 4000);
                check(await("idle", 2000) && !recordingNotice(), "App is alive, idle and without a notice after four abandoned starts " + round + ": " + message());
            }
            // An abandoned start directly followed by a real one in the same turn: the real one must record.
            runOnMainSync(() -> { start.performClick(); cancel(); start.performClick(); });
            check(await("recording", 9000), "A start right after an abandoned one records: " + phase() + " / " + message());
            Thread.sleep(900); runOnMainSync(start::performClick);
            check(await("idle", 15000), "That recording stops: " + phase() + " / " + message());
            Thread.sleep(11000);
            // Afterwards the same button records and stops as usual.
            runOnMainSync(start::performClick);
            check(await("recording", 9000), "Microphone test records after the abandoned starts: " + phase() + " / " + message());
            Thread.sleep(900); runOnMainSync(start::performClick);
            check(await("idle", 15000), "Microphone test stops: " + phase() + " / " + message());
            shot("early-cancel");
            out.putString("status", failed.isEmpty() ? "passed" : "failed");
        } catch (Throwable t) {
            out.putString("status", "failed"); out.putString("failure", t.toString());
            try { shot("early-cancel-failure"); } catch (Exception ignored) {}
        } finally {
            try { runOnMainSync(this::cancel); if (home != null) runOnMainSync(() -> home.finish());
                if (existed) prefs.edit().putBoolean("setup_complete", setup).commit(); else prefs.edit().remove("setup_complete").commit();
            } catch (Throwable ignored) { out.putString("cleanup", "failed"); }
        }
        out.putString("passed_checks", String.join("; ", passed)); out.putString("failed_checks", String.join("; ", failed));
        finish("passed".equals(out.getString("status")) ? -1 : 0, out);
    }
}
