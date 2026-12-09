package de.vokio.fixture;

import android.os.*;
import android.content.*;
import android.view.accessibility.*;

/** Real keyboard touch input and navigation. Provider quality is tested separately with real audio. */
public final class OverhaulInstrumentation extends TypingInstrumentation {
    @Override public void onStart(){
        Bundle result=new Bundle();SharedPreferences prefs=getTargetContext().getSharedPreferences("settings",0);
        try{
            android.accessibilityservice.AccessibilityServiceInfo info=getUiAutomation().getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            prefs.edit().putBoolean("keyboard_autocorrect",true).putBoolean("keyboard_learning",false)
                .putBoolean("setup_complete",true).putString("setup_input_mode","keyboard").commit();
            shell("ime enable de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("ime set de.denkfrequenz.vokio/de.sascha.voice.SparkyInputMethodService");
            shell("am start -n de.vokio.fixture/.EditorActivity");Thread.sleep(1500);
            for(String[] pair:new String[][]{{"tasatur","Tastatur"},{"nachrihct","Nachricht"},{"funktioneirt","funktioniert"},{"einfachh","einfach"},{"falschh","falsch"},{"ich wei","ich weiß"},{"ich morgen","ich morgen"},{"xqzvokio","xqzvokio"}})correction(pair[0],pair[1],' ');
            shot("overhaul-keyboard");
            correction("nachrihct","Nachricht",' ');press('\b');expect("Test nachrihct","backspace restores the original typo");
            reset(33);type("tasatur ");expect("Test tasatur ","email input does not autocorrect");
            reset(131073);check(node("Diktieren",true)!=null,"one clear dictation action is visible");
            tap("Schreibhilfen");check(node("Einstellungen",false)!=null,"settings remain reachable from the tools menu");
            shell("input keyevent 4");
            shell("am start -n de.denkfrequenz.vokio/de.sascha.voice.SettingsEntryActivity");Thread.sleep(900);
            check(seek("Sprache & KI")!=null,"dictation settings have a dedicated entry");shot("overhaul-settings");
            tap("Sprache & KI");Thread.sleep(600);
            check(seek("Text formatieren. Satzzeichen, Absätze und gesprochene Korrekturen übernehmen.")!=null,"dictation settings show the formatting control");
            shot("overhaul-voice-settings");shell("input keyevent 4");Thread.sleep(500);
            seek("Sprachen & Layouts");tap("Sprachen & Layouts");Thread.sleep(600);shot("overhaul-languages");
            shell("input keyevent 4");Thread.sleep(400);
            seek("Korrektur & Wortvorschläge");tap("Korrektur & Wortvorschläge");Thread.sleep(600);shot("overhaul-correction-settings");
            shell("settings put system font_scale 1.3");Thread.sleep(900);shot("overhaul-large-font");
            result.putString("status",failed.isEmpty()?"passed":"failed");
        }catch(Throwable failure){result.putString("status","failed");result.putString("failure",failure.toString());try{shot("overhaul-failure");}catch(Exception ignored){}}
        finally{try{shell("settings put system font_scale 1.0");}catch(Exception ignored){}}
        result.putString("passed_checks",String.join("; ",passed));result.putString("failed_checks",String.join("; ",failed));
        result.putString("separator_touch_to_visible_ms",latencies.toString());
        finish("passed".equals(result.getString("status"))?-1:0,result);
    }
}
